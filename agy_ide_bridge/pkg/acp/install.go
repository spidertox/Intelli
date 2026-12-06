package acp

import (
	"archive/tar"
	"archive/zip"
	"bufio"
	"compress/bzip2"
	"compress/gzip"
	"context"
	"errors"
	"fmt"
	"io"
	"net/http"
	"os"
	"os/exec"
	"path/filepath"
	"strings"
	"sync"
	"time"
)

// InstallJob tracks one active/last ACP agent installation so Android UI can show live logs.
type InstallJob struct {
	mu        sync.Mutex
	ProfileID string    `json:"profile_id"`
	Kind      string    `json:"kind"`
	Running   bool      `json:"running"`
	ExitCode  *int      `json:"exit_code"`
	Log       string    `json:"log"`
	Started   time.Time `json:"started"`
	logBuf    strings.Builder
}

func (j *InstallJob) logf(format string, a ...interface{}) {
	j.mu.Lock()
	defer j.mu.Unlock()
	fmt.Fprintf(&j.logBuf, format+"\n", a...)
}

func (j *InstallJob) snapshot() map[string]interface{} {
	j.mu.Lock()
	defer j.mu.Unlock()
	return map[string]interface{}{
		"profile_id": j.ProfileID,
		"kind":       j.Kind,
		"running":    j.Running,
		"exit_code":  j.ExitCode,
		"log":        j.logBuf.String(),
		"started":    j.Started,
	}
}

// StartInstall starts a background install/update job for [prof] via npm or native Linux binary archive.
func (m *Manager) StartInstall(prof AgentProfile) (map[string]interface{}, error) {
	prof.ID = strings.TrimSpace(prof.ID)
	if prof.ID == "" {
		return nil, errors.New("profile_id is required")
	}
	if existing, ok := m.Profiles.Get(prof.ID); ok {
		if prof.Command == "" {
			prof.Command = existing.Command
		}
		if len(prof.Args) == 0 && len(existing.Args) > 0 {
			prof.Args = existing.Args
		}
		if prof.Name == "" {
			prof.Name = existing.Name
		}
		if prof.InstallType == "" {
			prof.InstallType = existing.InstallType
		}
		if prof.InstallPackage == "" {
			prof.InstallPackage = existing.InstallPackage
		}
		if prof.ArchiveURL == "" {
			prof.ArchiveURL = existing.ArchiveURL
		}
		if prof.ArchiveCmd == "" {
			prof.ArchiveCmd = existing.ArchiveCmd
		}
		if prof.LoginHint == "" {
			prof.LoginHint = existing.LoginHint
		}
		prof.Preset = existing.Preset
	}
	enrichFromRegistryMetadata(&prof, m.HomeDir)

	m.jobMu.Lock()
	if m.job != nil {
		m.job.mu.Lock()
		running := m.job.Running
		m.job.mu.Unlock()
		if running {
			m.jobMu.Unlock()
			return nil, errors.New("another ACP agent install is already running")
		}
	}
	kind := prof.InstallType
	if kind == "" {
		if prof.ArchiveURL != "" {
			kind = "binary"
		} else if prof.InstallPackage != "" || strings.EqualFold(filepath.Base(prof.Command), "npx") {
			kind = "npm"
		}
	}
	nj := &InstallJob{ProfileID: prof.ID, Kind: kind, Running: true, Started: time.Now()}
	m.job = nj
	m.jobMu.Unlock()

	go func() {
		ctx, cancel := context.WithTimeout(context.Background(), 15*time.Minute)
		defer cancel()
		code := 0
		if err := m.runInstallJob(ctx, nj, prof, kind); err != nil {
			nj.logf("Error: %v", err)
			code = 1
		}
		nj.mu.Lock()
		nj.Running = false
		nj.ExitCode = &code
		nj.mu.Unlock()
	}()
	return nj.snapshot(), nil
}

// InstallJobSnapshot returns the current or most recent ACP install job status.
func (m *Manager) InstallJobSnapshot() interface{} {
	m.jobMu.Lock()
	job := m.job
	m.jobMu.Unlock()
	if job == nil {
		return nil
	}
	return job.snapshot()
}

func (m *Manager) runInstallJob(ctx context.Context, j *InstallJob, prof AgentProfile, kind string) error {
	m.StopProfile(prof.ID)
	switch kind {
	case "binary":
		if prof.ArchiveURL == "" {
			// Fallback: refresh registry cache once to locate archive URL dynamically.
			_, _ = FetchRegistryAgents(ctx, m.HomeDir, prof.ID)
			enrichFromRegistryMetadata(&prof, m.HomeDir)
		}
		if prof.ArchiveURL == "" {
			return fmt.Errorf("no %s binary archive URL found for %s", prof.ID, prof.Name)
		}
		return m.installBinaryArchive(ctx, j, prof)
	case "npm":
		pkg := prof.InstallPackage
		if pkg == "" && strings.EqualFold(filepath.Base(prof.Command), "npx") {
			pkg = npxPackageOf(prof.Args)
		}
		if pkg == "" {
			return fmt.Errorf("missing npm package name for %s", prof.Name)
		}
		return m.installNpmPackage(ctx, j, prof, pkg)
	default:
		return fmt.Errorf("%s has no automatic installer configured; configure custom command in Edit", prof.Name)
	}
}

func (m *Manager) installNpmPackage(ctx context.Context, j *InstallJob, prof AgentProfile, pkgSpec string) error {
	status, reason := assessNpmCompatibility(m.HomeDir, pkgSpec, false)
	if status == "mcp_only" || status == "unsupported" {
		return errors.New(reason)
	}

	npmBin := ResolveExecutable("npm", m.HomeDir)
	if npmBin == "" {
		return errors.New("npm executable not found on PATH (install Node.js via Termux pkg install nodejs)")
	}

	prefixDir := filepath.Join(m.HomeDir, ".intelli", "acp", "npm", prof.ID)
	if err := os.MkdirAll(prefixDir, 0755); err != nil {
		return err
	}
	j.logf("Installing npm package %s into %s...", pkgSpec, prefixDir)
	args := []string{"install", "--no-save", "--no-audit", "--no-fund", "--loglevel=http", "--prefix", prefixDir, pkgSpec}
	if err := m.runLoggedInstallCmd(ctx, j, npmBin, args...); err != nil {
		return err
	}

	baseName := npmPkgBaseName(pkgSpec)
	pkgJSON := filepath.Join(prefixDir, "node_modules", baseName, "package.json")
	binDir := filepath.Join(prefixDir, "node_modules", ".bin")
	resolvedBin := findPkgBinInDir(pkgJSON, binDir)
	if resolvedBin == "" && prof.Command != "" && !strings.EqualFold(filepath.Base(prof.Command), "npx") {
		cand := filepath.Join(binDir, filepath.Base(prof.Command))
		if _, err := os.Stat(cand); err == nil {
			resolvedBin = cand
		}
	}
	if resolvedBin == "" {
		entries, _ := os.ReadDir(binDir)
		for _, e := range entries {
			if !e.IsDir() {
				resolvedBin = filepath.Join(binDir, e.Name())
				break
			}
		}
	}
	if resolvedBin == "" {
		return fmt.Errorf("installed %s, but no executable was found in %s", pkgSpec, binDir)
	}
	_ = os.Chmod(resolvedBin, 0755)
	symlinkIntoLocalBin(resolvedBin, m.HomeDir)

	updated := prof
	if strings.EqualFold(filepath.Base(updated.Command), "npx") {
		updated.Args = stripNpxArgs(updated.Args, pkgSpec)
	}
	updated.Command = resolvedBin
	updated.InstallType = "npm"
	updated.InstallPackage = pkgSpec
	updated.Enabled = true
	if _, err := m.Profiles.Upsert(updated); err != nil {
		return err
	}

	j.logf("Installed %s cleanly at %s", prof.Name, resolvedBin)
	if updated.LoginHint != "" {
		j.logf("Note: run `%s` in Terminal if this agent requires account login.", buildLoginCommand(resolvedBin, updated.LoginHint, m.HomeDir))
	}
	return nil
}

func (m *Manager) installBinaryArchive(ctx context.Context, j *InstallJob, prof AgentProfile) error {
	destDir := filepath.Join(m.HomeDir, ".intelli", "acp", "bin", prof.ID)
	if err := os.MkdirAll(destDir, 0755); err != nil {
		return err
	}

	j.logf("Downloading %s...", prof.ArchiveURL)
	req, err := http.NewRequestWithContext(ctx, http.MethodGet, prof.ArchiveURL, nil)
	if err != nil {
		return err
	}
	req.Header.Set("User-Agent", "Intelli-ACP/2.1")
	resp, err := (&http.Client{Timeout: 10 * time.Minute}).Do(req)
	if err != nil {
		return err
	}
	defer resp.Body.Close()
	if resp.StatusCode != http.StatusOK {
		return fmt.Errorf("download failed: HTTP %s", resp.Status)
	}

	tmpDir := ""
	if p := termuxPrefix(m.HomeDir); p != "" {
		tmpDir = filepath.Join(p, "tmp")
		_ = os.MkdirAll(tmpDir, 0755)
	}
	tmpFile, err := os.CreateTemp(tmpDir, "acp-bin-*")
	if err != nil {
		return err
	}
	tmpPath := tmpFile.Name()
	defer os.Remove(tmpPath)

	n, err := io.Copy(tmpFile, resp.Body)
	_ = tmpFile.Close()
	if err != nil {
		return err
	}
	j.logf("Downloaded %.1f MB; extracting into %s...", float64(n)/(1024*1024), destDir)

	lowURL := strings.ToLower(strings.Split(prof.ArchiveURL, "?")[0])
	switch {
	case strings.HasSuffix(lowURL, ".tar.gz") || strings.HasSuffix(lowURL, ".tgz"):
		err = extractTarGz(tmpPath, destDir)
	case strings.HasSuffix(lowURL, ".tar.bz2") || strings.HasSuffix(lowURL, ".tbz2"):
		err = extractTarBz2(tmpPath, destDir)
	case strings.HasSuffix(lowURL, ".zip"):
		err = extractZip(tmpPath, destDir)
	default:
		name := filepath.Base(strings.TrimPrefix(prof.ArchiveCmd, "./"))
		if name == "" || name == "." {
			name = prof.ID
		}
		outPath := filepath.Join(destDir, name)
		err = copyFileExec(tmpPath, outPath)
	}
	if err != nil {
		return err
	}

	binPath := findExtractedBinary(destDir, prof.ArchiveCmd, prof.Command, prof.ID)
	if binPath == "" {
		return fmt.Errorf("extracted archive for %s, but binary %q was not found", prof.Name, prof.ArchiveCmd)
	}
	_ = os.Chmod(binPath, 0755)
	if msg := checkRuntimeForBinary(binPath, m.HomeDir); msg != "" {
		return errors.New(msg)
	}
	if !glibcInterp(binPath) {
		symlinkIntoLocalBin(binPath, m.HomeDir)
	}

	updated := prof
	if strings.EqualFold(filepath.Base(updated.Command), "npx") {
		updated.Args = stripNpxArgs(updated.Args, npxPackageOf(updated.Args))
	}
	updated.Command = binPath
	updated.InstallType = "binary"
	updated.Enabled = true
	if _, err := m.Profiles.Upsert(updated); err != nil {
		return err
	}
	j.logf("Installed %s at %s", prof.Name, binPath)
	if updated.LoginHint != "" {
		j.logf("Note: run `%s` in Terminal if this agent requires account login.", buildLoginCommand(binPath, updated.LoginHint, m.HomeDir))
	}
	return nil
}

func (m *Manager) runLoggedInstallCmd(ctx context.Context, j *InstallJob, bin string, args ...string) error {
	j.logf("$ %s %s", filepath.Base(bin), strings.Join(args, " "))
	cmd := exec.CommandContext(ctx, bin, args...)
	cmd.Dir = m.HomeDir
	cmd.Env = buildChildEnv(m.HomeDir, nil, false, "")
	out, err := cmd.StdoutPipe()
	if err != nil {
		return err
	}
	cmd.Stderr = cmd.Stdout
	if err := cmd.Start(); err != nil {
		return err
	}
	sc := bufio.NewScanner(out)
	sc.Buffer(make([]byte, 64<<10), 1<<20)
	for sc.Scan() {
		j.logf("%s", sc.Text())
	}
	if err := cmd.Wait(); err != nil {
		return fmt.Errorf("%s failed: %w", filepath.Base(bin), err)
	}
	return nil
}

func stripNpxArgs(args []string, pkgSpec string) []string {
	out := []string{}
	skippedPkg := false
	for i := 0; i < len(args); i++ {
		a := strings.TrimSpace(args[i])
		if !skippedPkg {
			if a == "-y" || a == "--yes" || a == "-q" || a == "--quiet" || a == "--no-install" {
				continue
			}
			if (a == "-p" || a == "--package") && i+1 < len(args) {
				i++
				skippedPkg = true
				continue
			}
			if a == pkgSpec || pkgSpec == "" {
				skippedPkg = true
				continue
			}
		}
		out = append(out, args[i])
	}
	return out
}

func symlinkIntoLocalBin(target, homeDir string) {
	if homeDir == "" || target == "" {
		return
	}
	localBin := filepath.Join(homeDir, ".local", "bin")
	_ = os.MkdirAll(localBin, 0755)
	link := filepath.Join(localBin, filepath.Base(target))
	if fi, err := os.Lstat(link); err == nil {
		if fi.Mode()&os.ModeSymlink == 0 {
			return
		}
		if dest, err := os.Readlink(link); err == nil && !strings.Contains(dest, filepath.Join(".intelli", "acp")) {
			if _, statErr := os.Stat(link); statErr == nil {
				return
			}
		}
		_ = os.Remove(link)
	}
	_ = os.Symlink(target, link)
}

func findExtractedBinary(destDir, archiveCmd, fallbackCmd, id string) string {
	candidates := []string{}
	if archiveCmd != "" {
		clean := filepath.Clean(strings.TrimPrefix(archiveCmd, "./"))
		candidates = append(candidates, filepath.Join(destDir, clean))
		candidates = append(candidates, filepath.Join(destDir, filepath.Base(clean)))
	}
	if fallbackCmd != "" && fallbackCmd != "npx" {
		candidates = append(candidates, filepath.Join(destDir, filepath.Base(fallbackCmd)))
	}
	candidates = append(candidates, filepath.Join(destDir, id))
	for _, c := range candidates {
		if fi, err := os.Stat(c); err == nil && !fi.IsDir() {
			return c
		}
	}
	// Walk extracted tree up to depth 3 in case tarball wrapped a top-level folder.
	wantBase := filepath.Base(strings.TrimPrefix(archiveCmd, "./"))
	var found string
	_ = filepath.WalkDir(destDir, func(path string, d os.DirEntry, err error) error {
		if err != nil || d.IsDir() {
			return nil
		}
		if wantBase != "" && wantBase != "." && d.Name() == wantBase {
			found = path
			return io.EOF
		}
		if found == "" && !strings.Contains(d.Name(), ".") {
			if info, err := d.Info(); err == nil && info.Mode()&0111 != 0 {
				found = path
			}
		}
		return nil
	})
	return found
}

func extractTarGz(src, dest string) error {
	f, err := os.Open(src)
	if err != nil {
		return err
	}
	defer f.Close()
	gz, err := gzip.NewReader(f)
	if err != nil {
		return err
	}
	defer gz.Close()
	return extractTarReader(gz, dest)
}

func extractTarBz2(src, dest string) error {
	f, err := os.Open(src)
	if err != nil {
		return err
	}
	defer f.Close()
	return extractTarReader(bzip2.NewReader(f), dest)
}

func extractTarReader(r io.Reader, dest string) error {
	tr := tar.NewReader(r)
	absDest, err := filepath.Abs(dest)
	if err != nil {
		return err
	}
	for {
		hdr, err := tr.Next()
		if err == io.EOF {
			return nil
		}
		if err != nil {
			return err
		}
		target := filepath.Join(absDest, filepath.Clean("/"+hdr.Name))
		if target != absDest && !strings.HasPrefix(target, absDest+string(os.PathSeparator)) {
			continue
		}
		switch hdr.Typeflag {
		case tar.TypeDir:
			if err := os.MkdirAll(target, 0755); err != nil {
				return err
			}
		case tar.TypeReg, tar.TypeRegA:
			if err := os.MkdirAll(filepath.Dir(target), 0755); err != nil {
				return err
			}
			mode := os.FileMode(hdr.Mode) & 0777
			if mode == 0 {
				mode = 0755
			}
			out, err := os.OpenFile(target, os.O_CREATE|os.O_WRONLY|os.O_TRUNC, mode)
			if err != nil {
				return err
			}
			_, copyErr := io.Copy(out, tr)
			closeErr := out.Close()
			if copyErr != nil {
				return copyErr
			}
			if closeErr != nil {
				return closeErr
			}
		case tar.TypeSymlink:
			_ = os.Remove(target)
			_ = os.Symlink(hdr.Linkname, target)
		}
	}
}

func extractZip(src, dest string) error {
	zr, err := zip.OpenReader(src)
	if err != nil {
		return err
	}
	defer zr.Close()
	absDest, err := filepath.Abs(dest)
	if err != nil {
		return err
	}
	for _, f := range zr.File {
		target := filepath.Join(absDest, filepath.Clean("/"+f.Name))
		if target != absDest && !strings.HasPrefix(target, absDest+string(os.PathSeparator)) {
			continue
		}
		if f.FileInfo().IsDir() {
			if err := os.MkdirAll(target, 0755); err != nil {
				return err
			}
			continue
		}
		if err := os.MkdirAll(filepath.Dir(target), 0755); err != nil {
			return err
		}
		rc, err := f.Open()
		if err != nil {
			return err
		}
		mode := f.Mode() & 0777
		if mode == 0 {
			mode = 0755
		}
		out, err := os.OpenFile(target, os.O_CREATE|os.O_WRONLY|os.O_TRUNC, mode)
		if err != nil {
			_ = rc.Close()
			return err
		}
		_, copyErr := io.Copy(out, rc)
		closeErr := out.Close()
		_ = rc.Close()
		if copyErr != nil {
			return copyErr
		}
		if closeErr != nil {
			return closeErr
		}
	}
	return nil
}

func copyFileExec(src, dst string) error {
	if err := os.MkdirAll(filepath.Dir(dst), 0755); err != nil {
		return err
	}
	in, err := os.Open(src)
	if err != nil {
		return err
	}
	defer in.Close()
	out, err := os.OpenFile(dst, os.O_CREATE|os.O_WRONLY|os.O_TRUNC, 0755)
	if err != nil {
		return err
	}
	if _, err := io.Copy(out, in); err != nil {
		_ = out.Close()
		return err
	}
	return out.Close()
}
