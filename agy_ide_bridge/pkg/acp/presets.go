package acp

import (
	"context"
	"encoding/json"
	"errors"
	"fmt"
	"net/http"
	"net/url"
	"os"
	"os/exec"
	"path/filepath"
	"runtime"
	"strings"
	"sync"
	"time"
)

const acpRegistryURL = "https://cdn.agentclientprotocol.com/registry/v1/latest/registry.json"

// AgentProfile describes one ACP-capable coding agent CLI (either a built-in preset or user-defined command).
type AgentProfile struct {
	ID             string            `json:"id"`
	Name           string            `json:"name"`
	Command        string            `json:"command"`
	Args           []string          `json:"args"`
	Env            map[string]string `json:"env,omitempty"`
	Description    string            `json:"description,omitempty"`
	Preset         bool              `json:"preset,omitempty"`
	Enabled        bool              `json:"enabled"`
	InstallType    string            `json:"install_type,omitempty"`
	InstallPackage string            `json:"install_package,omitempty"`
	ArchiveURL     string            `json:"archive_url,omitempty"`
	ArchiveCmd     string            `json:"archive_cmd,omitempty"`
	LoginHint      string            `json:"login_hint,omitempty"`
	// Populated dynamically when listing status:
	Installed    bool   `json:"installed"`
	Binary       string `json:"binary,omitempty"`
	LoginCommand string `json:"login_command,omitempty"`
	CompatStatus string `json:"compat_status,omitempty"` // "ready" | "installable" | "unsupported" | "mcp_only"
	CompatReason string `json:"compat_reason,omitempty"`
}

// DefaultPresets lists popular ACP-compatible CLIs supported out of the box.
func DefaultPresets() []AgentProfile {
	return []AgentProfile{
		{
			ID:             "opencode",
			Name:           "OpenCode (ACP)",
			Command:        "opencode",
			Args:           []string{"acp"},
			Description:    "OpenCode coding agent over ACP using 75+ providers (opencode acp)",
			Preset:         true,
			Enabled:        true,
			InstallType:    "binary",
			ArchiveCmd:     "./opencode",
			LoginHint:      "auth login",
		},
		{
			ID:             "gemini",
			Name:           "Gemini CLI",
			Command:        "gemini",
			Args:           []string{"--acp"},
			Description:    "Google Gemini CLI over ACP (gemini --acp)",
			Preset:         true,
			Enabled:        true,
			InstallType:    "npm",
			InstallPackage: "@google/gemini-cli",
			LoginHint:      "interactive",
		},
		{
			ID:             "qwen",
			Name:           "Qwen Code",
			Command:        "qwen",
			Args:           []string{"--acp"},
			Description:    "Alibaba Qwen Code CLI over ACP (qwen --acp)",
			Preset:         true,
			Enabled:        true,
			InstallType:    "npm",
			InstallPackage: "@qwen-code/qwen-code",
			LoginHint:      "interactive",
		},
		{
			ID:             "auggie",
			Name:           "Auggie CLI",
			Command:        "auggie",
			Args:           []string{"--acp"},
			Description:    "Augment Code Auggie CLI over ACP (auggie --acp)",
			Preset:         true,
			Enabled:        true,
			InstallType:    "npm",
			InstallPackage: "@augmentcode/auggie",
			LoginHint:      "login",
		},
		{
			ID:             "claude-acp",
			Name:           "Claude Agent (ACP)",
			Command:        "claude-agent-acp",
			Args:           []string{},
			Description:    "Claude Agent SDK over ACP (claude-agent-acp)",
			Preset:         true,
			Enabled:        true,
			InstallType:    "npm",
			InstallPackage: "@agentclientprotocol/claude-agent-acp",
		},
		{
			ID:          "kimi",
			Name:        "Kimi CLI",
			Command:     "kimi",
			Args:        []string{"acp"},
			Description: "Moonshot AI Kimi CLI over ACP (kimi acp)",
			Preset:      true,
			Enabled:     true,
			InstallType: "binary",
			ArchiveCmd:  "./kimi",
			LoginHint:   "login",
		},
		{
			ID:          "goose",
			Name:        "Goose",
			Command:     "goose",
			Args:        []string{"acp"},
			Description: "Block's Goose developer agent over ACP (goose acp)",
			Preset:      true,
			Enabled:     true,
			InstallType: "binary",
			ArchiveCmd:  "./goose",
			LoginHint:   "configure",
		},
		{
			ID:          "copilot",
			Name:        "GitHub Copilot CLI",
			Command:     "copilot",
			Args:        []string{"--acp", "--stdio"},
			Description: "GitHub Copilot CLI over ACP (copilot --acp --stdio)",
			Preset:      true,
			Enabled:     true,
		},
		{
			ID:          "droid",
			Name:        "Factory Droid",
			Command:     "droid",
			Args:        []string{"exec", "--output-format", "acp"},
			Description: "Factory Droid CLI over ACP (droid exec --output-format acp)",
			Preset:      true,
			Enabled:     true,
		},
		{
			ID:          "openhands",
			Name:        "OpenHands CLI",
			Command:     "openhands",
			Args:        []string{"acp"},
			Description: "OpenHands CLI over ACP (openhands acp)",
			Preset:      true,
			Enabled:     true,
		},
	}
}

func presetMap() map[string]AgentProfile {
	list := DefaultPresets()
	out := make(map[string]AgentProfile, len(list))
	for _, p := range list {
		out[p.ID] = p
	}
	return out
}

// ProfileStore persists custom/overridden ACP agent profiles in ~/.intelli/acp/profiles.json.
type ProfileStore struct {
	mu        sync.Mutex
	path      string
	homeDir   string
	overrides map[string]AgentProfile
}

func NewProfileStore(homeDir string) *ProfileStore {
	dir := filepath.Join(homeDir, ".intelli", "acp")
	_ = os.MkdirAll(dir, 0755)
	s := &ProfileStore{
		path:      filepath.Join(dir, "profiles.json"),
		homeDir:   homeDir,
		overrides: make(map[string]AgentProfile),
	}
	s.loadLocked()
	loadCompatCache(homeDir)
	return s
}

func (s *ProfileStore) loadLocked() {
	data, err := os.ReadFile(s.path)
	if err != nil {
		return
	}
	var list []AgentProfile
	if json.Unmarshal(data, &list) == nil {
		for _, p := range list {
			if strings.TrimSpace(p.ID) != "" {
				s.overrides[p.ID] = p
			}
		}
	}
}

func (s *ProfileStore) saveLocked() error {
	list := make([]AgentProfile, 0, len(s.overrides))
	for _, p := range s.overrides {
		// Store pure config without ephemeral resolved runtime status.
		p.Installed = false
		p.Binary = ""
		p.LoginCommand = ""
		p.CompatStatus = ""
		p.CompatReason = ""
		list = append(list, p)
	}
	b, err := json.MarshalIndent(list, "", "  ")
	if err != nil {
		return err
	}
	return os.WriteFile(s.path, b, 0644)
}

// List returns built-in presets merged with saved overrides and custom profiles, enriched with binary & compat info.
func (s *ProfileStore) List() []AgentProfile {
	s.mu.Lock()
	overridesCopy := make(map[string]AgentProfile, len(s.overrides))
	for k, v := range s.overrides {
		overridesCopy[k] = v
	}
	s.mu.Unlock()

	presets := DefaultPresets()
	seen := make(map[string]bool, len(presets)+len(overridesCopy))
	out := make([]AgentProfile, 0, len(presets)+len(overridesCopy))

	for _, p := range presets {
		if ov, ok := overridesCopy[p.ID]; ok {
			merged := ov
			merged.Preset = true
			if merged.Name == "" {
				merged.Name = p.Name
			}
			if merged.Command == "" {
				merged.Command = p.Command
			}
			if merged.InstallType == "" && (merged.Command == p.Command || merged.Command == "npx") {
				merged.InstallType = p.InstallType
			}
			if merged.InstallPackage == "" && merged.InstallType == "npm" {
				merged.InstallPackage = p.InstallPackage
			}
			if merged.ArchiveURL == "" && merged.InstallType == "binary" {
				merged.ArchiveURL = p.ArchiveURL
			}
			if merged.ArchiveCmd == "" {
				merged.ArchiveCmd = p.ArchiveCmd
			}
			if merged.LoginHint == "" {
				merged.LoginHint = p.LoginHint
			}
			p = merged
		}
		out = append(out, s.withResolvedBinary(p))
		seen[p.ID] = true
	}

	for id, p := range overridesCopy {
		if seen[id] {
			continue
		}
		out = append(out, s.withResolvedBinary(p))
	}
	return out
}

func (s *ProfileStore) Get(id string) (AgentProfile, bool) {
	for _, p := range s.List() {
		if p.ID == id {
			return p, true
		}
	}
	return AgentProfile{}, false
}

func (s *ProfileStore) Upsert(p AgentProfile) (AgentProfile, error) {
	p.ID = strings.TrimSpace(p.ID)
	p.Name = strings.TrimSpace(p.Name)
	p.Command = strings.TrimSpace(p.Command)
	if p.ID == "" {
		p.ID = sanitizeProfileID(p.Name)
	}
	if p.ID == "" || p.Command == "" {
		return AgentProfile{}, errors.New("profile id/name and command are required")
	}
	if p.Name == "" {
		p.Name = p.ID
	}
	presets := presetMap()
	if dp, isPreset := presets[p.ID]; isPreset {
		p.Preset = true
		if p.InstallType == "" {
			p.InstallType = dp.InstallType
		}
		if p.InstallPackage == "" {
			p.InstallPackage = dp.InstallPackage
		}
		if p.ArchiveCmd == "" {
			p.ArchiveCmd = dp.ArchiveCmd
		}
		if p.LoginHint == "" {
			p.LoginHint = dp.LoginHint
		}
	}
	s.mu.Lock()
	s.overrides[p.ID] = p
	err := s.saveLocked()
	s.mu.Unlock()
	if err != nil {
		return AgentProfile{}, err
	}
	return s.withResolvedBinary(p), nil
}

func (s *ProfileStore) Delete(id string) error {
	s.mu.Lock()
	delete(s.overrides, id)
	err := s.saveLocked()
	s.mu.Unlock()
	return err
}

func (s *ProfileStore) withResolvedBinary(p AgentProfile) AgentProfile {
	enrichFromRegistryMetadata(&p, s.homeDir)
	cmdBase := strings.ToLower(filepath.Base(strings.TrimSpace(p.Command)))

	// Handle npx launcher profiles carefully so we don't falsely report broken/uninstalled packages as Installed.
	if cmdBase == "npx" {
		pkgSpec := npxPackageOf(p.Args)
		npxBin := ResolveExecutable("npx", s.homeDir)
		p.Binary = ""
		p.Installed = false
		if pkgSpec == "" {
			p.CompatStatus = "unsupported"
			p.CompatReason = "Missing npm package argument for npx"
			return p
		}
		if strings.TrimSpace(p.InstallPackage) == "" {
			p.InstallPackage = pkgSpec
		}
		if knownLogin := knownLoginHint(p.ID, pkgSpec); p.LoginHint == "" && knownLogin != "" {
			p.LoginHint = knownLogin
		}

		// If the user previously added an npx profile whose agent also ships a Linux binary (e.g. kilo on Android),
		// prefer reporting the working native binary install path when npx is incompatible on Android.
		status, reason := assessNpmCompatibility(s.homeDir, pkgSpec, true)
		if status != "ready" && status != "installable" {
			if status == "unsupported" && p.ArchiveURL != "" {
				p.InstallType = "binary"
				p.CompatStatus = "installable"
				p.CompatReason = reason + " Tap Install to switch to its Linux binary."
				return p
			}
			p.CompatStatus = status
			p.CompatReason = reason
			return p
		}

		if p.InstallType == "" {
			p.InstallType = "npm"
		}
		if cachedBin := resolveNpxLocalOrCachedBinary(s.homeDir, p.ID, pkgSpec, p.LoginHint); cachedBin != "" && npxBin != "" {
			p.Binary = cachedBin
			p.Installed = true
			p.CompatStatus = "ready"
			p.LoginCommand = buildLoginCommand(cachedBin, p.LoginHint, s.homeDir)
			return p
		}
		if npxBin == "" {
			p.CompatStatus = "unsupported"
			p.CompatReason = "Node.js / npm (npx) is not installed on PATH"
			return p
		}
		p.CompatStatus = "installable"
		if cached, _ := isNpxCached(s.homeDir, pkgSpec); cached {
			p.Binary = npxBin
			p.Installed = true
			p.CompatStatus = "ready"
			if p.LoginHint == "interactive" {
				p.LoginCommand = fmt.Sprintf("npx -y %s", pkgSpec)
			} else if p.LoginHint != "" {
				p.LoginCommand = fmt.Sprintf("npx -y %s %s", pkgSpec, p.LoginHint)
			}
		} else {
			p.CompatReason = "Package is not installed yet. Tap Install to set it up cleanly."
		}
		return p
	}

	if cmdBase == "uvx" {
		uvxBin := ResolveExecutable("uvx", s.homeDir)
		if uvxBin == "" {
			p.Installed = false
			p.Binary = ""
			p.CompatStatus = "unsupported"
			p.CompatReason = "Python uv/uvx is not installed on this device"
			return p
		}
		p.Binary = uvxBin
		p.Installed = true
		p.CompatStatus = "ready"
		return p
	}

	bin := ResolveProfileExecutable(p, s.homeDir)
	if bin == "" {
		p.Binary = ""
		p.Installed = false
		if p.ArchiveURL != "" {
			p.InstallType = "binary"
			p.CompatStatus = "installable"
			p.CompatReason = "Not installed yet. Tap Install to download the agent binary."
		} else if p.InstallPackage != "" {
			p.InstallType = "npm"
			status, reason := assessNpmCompatibility(s.homeDir, p.InstallPackage, true)
			p.CompatStatus = status
			if status == "installable" {
				p.CompatReason = "Not installed yet. Tap Install to set it up."
			} else {
				p.CompatReason = reason
			}
		} else if p.ID == "copilot" || p.ID == "droid" || p.ID == "openhands" {
			p.CompatStatus = "unsupported"
			p.CompatReason = fmt.Sprintf("CLI %q is not installed and has no Android ARM64 auto-installer yet", p.Command)
		} else {
			p.CompatStatus = "installable"
			p.CompatReason = fmt.Sprintf("Executable %q not found on PATH", p.Command)
		}
		return p
	}

	if msg := checkRuntimeForBinary(bin, s.homeDir); msg != "" {
		p.Binary = bin
		p.Installed = false
		p.CompatStatus = "unsupported"
		p.CompatReason = msg
		return p
	}

	p.Binary = bin
	p.Installed = true
	p.CompatStatus = "ready"
	p.LoginCommand = buildLoginCommand(bin, p.LoginHint, s.homeDir)
	return p
}

// ResolveProfileExecutable locates a profile's executable checking Intelli's managed ACP directories first.
func ResolveProfileExecutable(p AgentProfile, homeDir string) string {
	cmd := strings.TrimSpace(p.Command)
	if cmd == "" {
		return ""
	}
	if homeDir != "" && p.ID != "" && !strings.ContainsRune(cmd, '/') {
		candidates := []string{
			filepath.Join(homeDir, ".intelli", "acp", "bin", p.ID, cmd),
			filepath.Join(homeDir, ".intelli", "acp", "npm", p.ID, "node_modules", ".bin", cmd),
		}
		if p.ArchiveCmd != "" {
			cleanArchive := filepath.Clean(strings.TrimPrefix(p.ArchiveCmd, "./"))
			candidates = append([]string{filepath.Join(homeDir, ".intelli", "acp", "bin", p.ID, cleanArchive)}, candidates...)
		}
		for _, c := range candidates {
			if fi, err := os.Stat(c); err == nil && !fi.IsDir() {
				return c
			}
		}
	}
	return ResolveExecutable(cmd, homeDir)
}

// ResolveExecutable locates an ACP agent binary cleanly on Android/Termux, proot, and Linux without syscall hazards.
func ResolveExecutable(cmd, homeDir string) string {
	cmd = strings.TrimSpace(cmd)
	if cmd == "" {
		return ""
	}
	if cmd == "~" || strings.HasPrefix(cmd, "~/") {
		cmd = filepath.Join(homeDir, strings.TrimPrefix(cmd, "~"))
	}
	if strings.ContainsRune(cmd, '/') {
		if fi, err := os.Stat(cmd); err == nil && !fi.IsDir() {
			return cmd
		}
		return ""
	}

	candidates := []string{}
	if homeDir != "" {
		candidates = append(candidates,
			filepath.Join(homeDir, ".opencode", "bin", cmd),
			filepath.Join(homeDir, ".local", "bin", cmd),
			filepath.Join(homeDir, ".npm-global", "bin", cmd),
			filepath.Join(homeDir, ".cargo", "bin", cmd),
			filepath.Join(homeDir, ".bun", "bin", cmd),
		)
	}
	if prefix := termuxPrefix(homeDir); prefix != "" {
		candidates = append(candidates, filepath.Join(prefix, "bin", cmd))
	}
	if p, err := exec.LookPath(cmd); err == nil {
		candidates = append(candidates, p)
	}
	candidates = append(candidates, "/usr/local/bin/"+cmd, "/usr/bin/"+cmd)
	for _, c := range candidates {
		if fi, err := os.Stat(c); err == nil && !fi.IsDir() {
			return c
		}
	}
	return ""
}

func termuxPrefix(homeDir string) string {
	if p := os.Getenv("PREFIX"); p != "" {
		return p
	}
	if runtime.GOOS == "android" && homeDir != "" {
		return filepath.Join(filepath.Dir(homeDir), "usr")
	}
	return ""
}

func sanitizeProfileID(name string) string {
	var b strings.Builder
	for _, r := range strings.ToLower(name) {
		switch {
		case r >= 'a' && r <= 'z', r >= '0' && r <= '9':
			b.WriteRune(r)
		case r == '-' || r == '_' || r == ' ':
			b.WriteRune('-')
		}
	}
	return strings.Trim(b.String(), "-")
}

// RegistryAgent is a lightweight projection of entries from the official ACP Registry.
type RegistryAgent struct {
	ID             string   `json:"id"`
	Name           string   `json:"name"`
	Description    string   `json:"description,omitempty"`
	Version        string   `json:"version,omitempty"`
	Command        string   `json:"command,omitempty"`
	Args           []string `json:"args,omitempty"`
	Icon           string   `json:"icon,omitempty"`
	Repository     string   `json:"repository,omitempty"`
	InstallType    string   `json:"install_type,omitempty"`
	InstallPackage string   `json:"install_package,omitempty"`
	ArchiveURL     string   `json:"archive_url,omitempty"`
	ArchiveCmd     string   `json:"archive_cmd,omitempty"`
	LoginHint      string   `json:"login_hint,omitempty"`
	CompatStatus   string   `json:"compat_status,omitempty"`
	CompatReason   string   `json:"compat_reason,omitempty"`
	Installed      bool     `json:"installed"`
}

type registryBinaryDist struct {
	Archive string   `json:"archive"`
	Cmd     string   `json:"cmd"`
	Args    []string `json:"args"`
}

var (
	regMu       sync.Mutex
	regCache    []RegistryAgent
	regCachedAt time.Time
)

func platformBinaryKeys(goos, goarch string) []string {
	var osKey string
	switch goos {
	case "android", "linux":
		osKey = "linux"
	case "darwin":
		osKey = "darwin"
	case "windows":
		osKey = "windows"
	default:
		return nil
	}
	switch goarch {
	case "arm64":
		// Prefer glibc build first because Intelli bundles glibc ld-linux on Android, falling back to musl/arm64 aliases.
		return []string{
			osKey + "-aarch64",
			osKey + "-arm64",
			osKey + "-aarch64-musl",
			osKey + "-arm64-musl",
		}
	case "amd64":
		return []string{
			osKey + "-x86_64",
			osKey + "-amd64",
			osKey + "-x86_64-musl",
			osKey + "-amd64-musl",
		}
	}
	return nil
}

func selectPlatformBinary(bins map[string]registryBinaryDist, goos, goarch string) (registryBinaryDist, bool) {
	if len(bins) == 0 {
		return registryBinaryDist{}, false
	}
	for _, key := range platformBinaryKeys(goos, goarch) {
		if b, ok := bins[key]; ok && b.Cmd != "" {
			return b, true
		}
	}
	return registryBinaryDist{}, false
}

// FetchRegistryAgents retrieves and searches agents from the official ACP Registry (cached 5m).
func FetchRegistryAgents(ctx context.Context, homeDir, query string) ([]RegistryAgent, error) {
	regMu.Lock()
	fresh := len(regCache) > 0 && time.Since(regCachedAt) < 5*time.Minute
	cached := regCache
	regMu.Unlock()

	if !fresh {
		req, err := http.NewRequestWithContext(ctx, http.MethodGet, acpRegistryURL, nil)
		if err != nil {
			return nil, err
		}
		resp, err := (&http.Client{Timeout: 15 * time.Second}).Do(req)
		if err != nil {
			if len(cached) > 0 {
				return filterRegistry(cached, homeDir, query), nil
			}
			return nil, err
		}
		defer resp.Body.Close()

		var raw struct {
			Agents []struct {
				ID           string `json:"id"`
				Name         string `json:"name"`
				Description  string `json:"description"`
				Version      string `json:"version"`
				Icon         string `json:"icon"`
				Repository   string `json:"repository"`
				Distribution *struct {
					Npx *struct {
						Package string   `json:"package"`
						Args    []string `json:"args"`
					} `json:"npx"`
					Uvx *struct {
						Package string   `json:"package"`
						Args    []string `json:"args"`
					} `json:"uvx"`
					Binary map[string]registryBinaryDist `json:"binary"`
				} `json:"distribution"`
			} `json:"agents"`
		}
		if err := json.NewDecoder(resp.Body).Decode(&raw); err != nil {
			return nil, err
		}

		// Warm npm metadata cache concurrently for any npx entries we haven't checked yet (bounded 4s).
		var toProbe []string
		for _, a := range raw.Agents {
			if a.Distribution != nil && a.Distribution.Npx != nil && a.Distribution.Npx.Package != "" {
				if _, ok := selectPlatformBinary(a.Distribution.Binary, runtime.GOOS, runtime.GOARCH); !ok || runtime.GOOS != "android" {
					toProbe = append(toProbe, a.Distribution.Npx.Package)
				}
			}
		}
		prefetchNpmMetadata(homeDir, toProbe, 4*time.Second)

		parsed := make([]RegistryAgent, 0, len(raw.Agents))
		for _, a := range raw.Agents {
			item := RegistryAgent{
				ID:          a.ID,
				Name:        a.Name,
				Description: a.Description,
				Version:     a.Version,
				Icon:        a.Icon,
				Repository:  a.Repository,
				LoginHint:   knownLoginHint(a.ID, ""),
			}
			if a.Distribution != nil {
				binDist, hasPlatBin := selectPlatformBinary(a.Distribution.Binary, runtime.GOOS, runtime.GOARCH)
				npxPkg := ""
				var npxArgs []string
				if a.Distribution.Npx != nil {
					npxPkg = a.Distribution.Npx.Package
					npxArgs = a.Distribution.Npx.Args
				}
				uvxPkg := ""
				var uvxArgs []string
				if a.Distribution.Uvx != nil {
					uvxPkg = a.Distribution.Uvx.Package
					uvxArgs = a.Distribution.Uvx.Args
				}

				npxStatus := ""
				npxReason := ""
				if npxPkg != "" {
					npxStatus, npxReason = assessNpmCompatibility(homeDir, npxPkg, true)
					if item.LoginHint == "" {
						item.LoginHint = knownLoginHint(a.ID, npxPkg)
					}
				}

				switch {
				// On Android, prefer a native linux-aarch64/x86_64 binary over npx if npx is blocked (e.g. kilo)
				// or when the agent primarily ships a binary (e.g. opencode, goose, kimi).
				case hasPlatBin && (npxPkg == "" || npxStatus == "unsupported" || (runtime.GOOS == "android" && a.ID != "claude-acp")):
					item.InstallType = "binary"
					item.ArchiveURL = binDist.Archive
					item.ArchiveCmd = binDist.Cmd
					item.Command = strings.TrimPrefix(filepath.Base(binDist.Cmd), "./")
					item.Args = binDist.Args
					item.CompatStatus = "installable"
					item.CompatReason = fmt.Sprintf("Native %s/%s binary archive", runtime.GOOS, runtime.GOARCH)
				case npxPkg != "":
					item.InstallType = "npm"
					item.InstallPackage = npxPkg
					item.Command = "npx"
					item.Args = append([]string{"-y", npxPkg}, npxArgs...)
					item.CompatStatus = npxStatus
					item.CompatReason = npxReason
				case uvxPkg != "":
					item.Command = "uvx"
					item.Args = append([]string{uvxPkg}, uvxArgs...)
					if ResolveExecutable("uvx", homeDir) == "" {
						item.CompatStatus = "unsupported"
						item.CompatReason = "Requires Python uv/uvx (not installed on Termux by default)"
					} else {
						item.CompatStatus = "installable"
					}
				case len(a.Distribution.Binary) > 0:
					item.CompatStatus = "unsupported"
					item.CompatReason = fmt.Sprintf("No binary build for %s/%s (available: %s)", runtime.GOOS, runtime.GOARCH, availableBinaryTargets(a.Distribution.Binary))
				}
			}
			parsed = append(parsed, item)
		}
		regMu.Lock()
		regCache = parsed
		regCachedAt = time.Now()
		regMu.Unlock()
		cached = parsed
	}
	return filterRegistry(cached, homeDir, query), nil
}

func availableBinaryTargets(bins map[string]registryBinaryDist) string {
	keys := make([]string, 0, len(bins))
	for k := range bins {
		keys = append(keys, k)
	}
	if len(keys) > 4 {
		return strings.Join(keys[:4], ", ") + ", ..."
	}
	return strings.Join(keys, ", ")
}

func filterRegistry(items []RegistryAgent, homeDir, query string) []RegistryAgent {
	q := strings.ToLower(strings.TrimSpace(query))
	out := make([]RegistryAgent, 0, len(items))
	for _, it := range items {
		if q != "" && !strings.Contains(strings.ToLower(it.ID+" "+it.Name+" "+it.Description+" "+it.InstallPackage), q) {
			continue
		}
		if it.Command != "" && it.Command != "npx" && it.Command != "uvx" {
			// Check whether agent binary is already installed in ACP dir or PATH.
			prof := AgentProfile{ID: it.ID, Command: it.Command, ArchiveCmd: it.ArchiveCmd}
			if bin := ResolveProfileExecutable(prof, homeDir); bin != "" && checkRuntimeForBinary(bin, homeDir) == "" {
				it.Installed = true
				it.CompatStatus = "ready"
			}
		} else if it.InstallPackage != "" && it.CompatStatus != "unsupported" && it.CompatStatus != "mcp_only" {
			if cachedBin := resolveNpxLocalOrCachedBinary(homeDir, it.ID, it.InstallPackage, it.LoginHint); cachedBin != "" {
				it.Installed = true
				it.CompatStatus = "ready"
			} else if ok, _ := isNpxCached(homeDir, it.InstallPackage); ok {
				it.Installed = true
				it.CompatStatus = "ready"
			}
		}
		out = append(out, it)
	}
	return out
}

func enrichFromRegistryMetadata(p *AgentProfile, homeDir string) {
	regMu.Lock()
	cached := regCache
	regMu.Unlock()
	pkgSpec := npxPackageOf(p.Args)
	for _, r := range cached {
		if r.ID == p.ID || (pkgSpec != "" && r.InstallPackage != "" && npmPkgBaseName(r.InstallPackage) == npmPkgBaseName(pkgSpec)) {
			if p.ArchiveURL == "" && r.ArchiveURL != "" {
				p.ArchiveURL = r.ArchiveURL
				p.ArchiveCmd = r.ArchiveCmd
			}
			if p.InstallPackage == "" && r.InstallPackage != "" {
				p.InstallPackage = r.InstallPackage
			}
			if p.LoginHint == "" && r.LoginHint != "" {
				p.LoginHint = r.LoginHint
			}
			break
		}
	}
	// Static fallback archive metadata for kilo on Android when registry cache hasn't been fetched yet.
	if p.ID == "kilo" && p.ArchiveURL == "" && runtime.GOARCH == "arm64" && (runtime.GOOS == "android" || runtime.GOOS == "linux") {
		p.ArchiveURL = "https://github.com/Kilo-Org/kilocode/releases/download/v7.8.32/kilo-linux-arm64.tar.gz"
		p.ArchiveCmd = "./kilo"
	}
	if p.ID == "opencode" && p.ArchiveURL == "" && (runtime.GOOS == "android" || runtime.GOOS == "linux") {
		if runtime.GOARCH == "arm64" {
			p.ArchiveURL = "https://github.com/anomalyco/opencode/releases/download/v2.4.5/opencode-linux-arm64.tar.gz"
			p.ArchiveCmd = "./opencode"
		} else if runtime.GOARCH == "amd64" {
			p.ArchiveURL = "https://github.com/anomalyco/opencode/releases/download/v2.4.5/opencode-linux-x64.tar.gz"
			p.ArchiveCmd = "./opencode"
		}
	}
	if p.ID == "goose" && p.ArchiveURL == "" && runtime.GOARCH == "arm64" && (runtime.GOOS == "android" || runtime.GOOS == "linux") {
		p.ArchiveURL = "https://github.com/block/goose/releases/download/v1.61.1/goose-aarch64-unknown-linux-gnu.tar.bz2"
		p.ArchiveCmd = "./goose"
	}
	if p.ID == "kimi" && p.ArchiveURL == "" && runtime.GOARCH == "arm64" && (runtime.GOOS == "android" || runtime.GOOS == "linux") {
		p.ArchiveURL = "https://github.com/MoonshotAI/kimi-cli/releases/download/1.52.0/kimi-1.52.0-aarch64-unknown-linux-gnu.tar.gz"
		p.ArchiveCmd = "./kimi"
	}
}

// --- Compatibility & npm package inspection helpers ----------------------------------------------

type npmMetaCacheEntry struct {
	OS        []string `json:"os,omitempty"`
	CPU       []string `json:"cpu,omitempty"`
	OptDeps   []string `json:"opt_deps,omitempty"`
	Deps      []string `json:"deps,omitempty"`
	FetchedAt int64    `json:"fetched_at"`
}

var (
	npmCacheMu   sync.Mutex
	npmMetaCache = map[string]npmMetaCacheEntry{}
)

// Seed known incompatible / MCP npm packages for instant offline accuracy on first boot.
var knownNpmMetaSeeds = map[string]npmMetaCacheEntry{
	"@xai-official/grok": {
		OS:      []string{"darwin", "linux", "win32"},
		OptDeps: []string{"@xai-official/grok-linux-x64", "@xai-official/grok-win32-x64", "@xai-official/grok-darwin-x64"},
	},
	"@kilocode/cli": {
		OS:      []string{"darwin", "linux", "win32"},
		OptDeps: []string{"@kilocode/cli-linux-x64", "@kilocode/cli-linux-arm64"},
	},
	"dirac-cli": {
		OS: []string{"darwin", "linux", "win32", "freebsd", "openbsd"},
	},
	"@qoder-ai/qodercli": {
		OS:      []string{"darwin", "linux", "win32"},
		OptDeps: []string{"@qoder-ai/qodercli-ripgrep-linux-x64"},
	},
	"@github/copilot": {
		OptDeps: []string{"@github/copilot-linux-x64", "@github/copilot-win32-x64", "@github/copilot-darwin-x64"},
	},
	"droid": {
		OptDeps: []string{"@factory/cli-linux-x64", "@factory/cli-win32-x64", "@factory/cli-darwin-x64"},
	},
}

func compatCachePath(homeDir string) string {
	return filepath.Join(homeDir, ".intelli", "acp", "npm_compat.json")
}

func loadCompatCache(homeDir string) {
	if homeDir == "" {
		return
	}
	data, err := os.ReadFile(compatCachePath(homeDir))
	if err != nil {
		return
	}
	var m map[string]npmMetaCacheEntry
	if json.Unmarshal(data, &m) == nil {
		npmCacheMu.Lock()
		for k, v := range m {
			npmMetaCache[k] = v
		}
		npmCacheMu.Unlock()
	}
}

func saveCompatCache(homeDir string) {
	if homeDir == "" {
		return
	}
	npmCacheMu.Lock()
	b, err := json.MarshalIndent(npmMetaCache, "", "  ")
	npmCacheMu.Unlock()
	if err == nil {
		_ = os.MkdirAll(filepath.Dir(compatCachePath(homeDir)), 0755)
		_ = os.WriteFile(compatCachePath(homeDir), b, 0644)
	}
}

func npxPackageOf(args []string) string {
	for i := 0; i < len(args); i++ {
		a := strings.TrimSpace(args[i])
		if a == "" {
			continue
		}
		if a == "-y" || a == "--yes" || a == "-q" || a == "--quiet" || a == "--no-install" {
			continue
		}
		if strings.HasPrefix(a, "-") {
			if (a == "-p" || a == "--package") && i+1 < len(args) {
				return strings.TrimSpace(args[i+1])
			}
			continue
		}
		return a
	}
	return ""
}

func npmPkgBaseName(spec string) string {
	spec = strings.TrimSpace(spec)
	if spec == "" {
		return ""
	}
	if strings.HasPrefix(spec, "@") {
		if idx := strings.Index(spec[1:], "@"); idx > 0 {
			return spec[:idx+1]
		}
		return spec
	}
	if idx := strings.Index(spec, "@"); idx > 0 {
		return spec[:idx]
	}
	return spec
}

func splitNpmSpec(spec string) (name, version string) {
	spec = strings.TrimSpace(spec)
	if strings.HasPrefix(spec, "@") {
		if idx := strings.Index(spec[1:], "@"); idx > 0 {
			return spec[:idx+1], spec[idx+2:]
		}
		return spec, "latest"
	}
	if idx := strings.Index(spec, "@"); idx > 0 {
		return spec[:idx], spec[idx+1:]
	}
	return spec, "latest"
}

func isMcpOnlyPackage(pkgName string) bool {
	low := strings.ToLower(pkgName)
	return strings.HasSuffix(low, "-mcp") || strings.Contains(low, "agoragentic-mcp")
}

func knownLoginHint(profileID, pkgSpec string) string {
	base := npmPkgBaseName(pkgSpec)
	switch {
	case profileID == "auggie" || base == "@augmentcode/auggie":
		return "login"
	case profileID == "opencode":
		return "auth login"
	case profileID == "goose":
		return "configure"
	case profileID == "kimi":
		return "login"
	case profileID == "gemini" || base == "@google/gemini-cli" || profileID == "qwen" || profileID == "qwen-code" || base == "@qwen-code/qwen-code":
		return "interactive"
	}
	return ""
}

func assessNpmCompatibility(homeDir, pkgSpec string, allowLocalDisk bool) (status, reason string) {
	return assessNpmCompatibilityFor(runtime.GOOS, runtime.GOARCH, homeDir, pkgSpec, allowLocalDisk)
}

func assessNpmCompatibilityFor(goos, goarch, homeDir, pkgSpec string, allowLocalDisk bool) (status, reason string) {
	base := npmPkgBaseName(pkgSpec)
	if base == "" {
		return "unsupported", "Invalid npm package name"
	}
	if isMcpOnlyPackage(base) {
		return "mcp_only", fmt.Sprintf("%s is an MCP server, not a standalone ACP coding agent (lacks session/new)", base)
	}

	var meta *npmMetaCacheEntry
	if allowLocalDisk && homeDir != "" {
		if diskMeta := readLocalPkgJsonMeta(homeDir, base); diskMeta != nil {
			meta = diskMeta
		}
	}
	if meta == nil {
		npmCacheMu.Lock()
		if c, ok := npmMetaCache[pkgSpec]; ok && time.Since(time.Unix(c.FetchedAt, 0)) < 30*time.Minute {
			cp := c
			meta = &cp
		} else if seed, ok := knownNpmMetaSeeds[base]; ok {
			cp := seed
			meta = &cp
		}
		npmCacheMu.Unlock()
	}

	if meta != nil {
		if goos == "android" && len(meta.OS) > 0 && !containsString(meta.OS, "android") {
			return "unsupported", fmt.Sprintf("Unsupported platform on Android (%s restricts os to %s -> EBADPLATFORM)", base, strings.Join(meta.OS, ","))
		}
		if len(meta.CPU) > 0 {
			wantCPU := goarch
			if wantCPU == "amd64" {
				wantCPU = "x64"
			}
			if !containsString(meta.CPU, wantCPU) && !containsString(meta.CPU, goarch) {
				return "unsupported", fmt.Sprintf("Unsupported CPU %s (%s supports %s)", goarch, base, strings.Join(meta.CPU, ","))
			}
		}
		if hasX64OnlyNativeOptDeps(meta.OptDeps) && goarch == "arm64" {
			return "unsupported", fmt.Sprintf("%s ships native x64 binaries only (no Linux ARM64 support)", base)
		}
		if goos == "android" && hasPlatformBinaryOptDeps(meta.OptDeps) {
			return "unsupported", fmt.Sprintf("%s expects desktop Linux/macOS/Windows native binaries (%s unsupported on Android bionic)", base, strings.Join(meta.OptDeps[:minInt(2, len(meta.OptDeps))], ", "))
		}
	}
	return "installable", ""
}

func hasX64OnlyNativeOptDeps(opt []string) bool {
	hasX64 := false
	hasArm64 := false
	for _, dep := range opt {
		low := strings.ToLower(dep)
		if strings.Contains(low, "linux-x64") || strings.Contains(low, "linux-x86_64") {
			hasX64 = true
		}
		if strings.Contains(low, "linux-arm64") || strings.Contains(low, "linux-aarch64") {
			hasArm64 = true
		}
	}
	return hasX64 && !hasArm64
}

func hasPlatformBinaryOptDeps(opt []string) bool {
	for _, dep := range opt {
		low := strings.ToLower(dep)
		if strings.Contains(low, "-linux-arm64") || strings.Contains(low, "-linux-x64") {
			// Packages like @google/gemini-cli and @qwen-code/qwen-code only use optional node-pty or @oven/bun, not CLI bins.
			if strings.Contains(low, "node-pty") || strings.Contains(low, "bun") {
				continue
			}
			return true
		}
	}
	return false
}

func readLocalPkgJsonMeta(homeDir, pkgName string) *npmMetaCacheEntry {
	matches, _ := filepath.Glob(filepath.Join(homeDir, ".npm", "_npx", "*", "node_modules", pkgName, "package.json"))
	if customMatches, _ := filepath.Glob(filepath.Join(homeDir, ".intelli", "acp", "npm", "*", "node_modules", pkgName, "package.json")); len(customMatches) > 0 {
		matches = append(customMatches, matches...)
	}
	for _, p := range matches {
		data, err := os.ReadFile(p)
		if err != nil {
			continue
		}
		var parsed struct {
			OS           []string          `json:"os"`
			CPU          []string          `json:"cpu"`
			OptionalDeps map[string]string `json:"optionalDependencies"`
			Dependencies map[string]string `json:"dependencies"`
		}
		if json.Unmarshal(data, &parsed) != nil {
			continue
		}
		return &npmMetaCacheEntry{
			OS:        parsed.OS,
			CPU:       parsed.CPU,
			OptDeps:   mapKeys(parsed.OptionalDeps),
			Deps:      mapKeys(parsed.Dependencies),
			FetchedAt: time.Now().Unix(),
		}
	}
	return nil
}

func prefetchNpmMetadata(homeDir string, specs []string, maxWait time.Duration) {
	var missing []string
	npmCacheMu.Lock()
	for _, sp := range specs {
		if sp == "" {
			continue
		}
		if c, ok := npmMetaCache[sp]; ok && time.Since(time.Unix(c.FetchedAt, 0)) < 30*time.Minute {
			continue
		}
		missing = append(missing, sp)
	}
	npmCacheMu.Unlock()
	if len(missing) == 0 {
		return
	}

	ctx, cancel := context.WithTimeout(context.Background(), maxWait)
	defer cancel()
	client := &http.Client{Timeout: 3500 * time.Millisecond}
	sem := make(chan struct{}, 8)
	var wg sync.WaitGroup
	changed := false
	var chMu sync.Mutex

	for _, sp := range missing {
		wg.Add(1)
		go func(spec string) {
			defer wg.Done()
			select {
			case sem <- struct{}{}:
				defer func() { <-sem }()
			case <-ctx.Done():
				return
			}
			name, ver := splitNpmSpec(spec)
			u := fmt.Sprintf("https://registry.npmjs.org/%s/%s", url.PathEscape(name), url.PathEscape(ver))
			req, err := http.NewRequestWithContext(ctx, http.MethodGet, u, nil)
			if err != nil {
				return
			}
			req.Header.Set("User-Agent", "Intelli-ACP/2.1")
			resp, err := client.Do(req)
			if err != nil {
				return
			}
			defer resp.Body.Close()
			if resp.StatusCode != http.StatusOK {
				return
			}
			var parsed struct {
				OS           []string          `json:"os"`
				CPU          []string          `json:"cpu"`
				OptionalDeps map[string]string `json:"optionalDependencies"`
				Dependencies map[string]string `json:"dependencies"`
			}
			if json.NewDecoder(resp.Body).Decode(&parsed) != nil {
				return
			}
			entry := npmMetaCacheEntry{
				OS:        parsed.OS,
				CPU:       parsed.CPU,
				OptDeps:   mapKeys(parsed.OptionalDeps),
				Deps:      mapKeys(parsed.Dependencies),
				FetchedAt: time.Now().Unix(),
			}
			npmCacheMu.Lock()
			npmMetaCache[spec] = entry
			npmCacheMu.Unlock()
			chMu.Lock()
			changed = true
			chMu.Unlock()
		}(sp)
	}
	wg.Wait()
	if changed {
		saveCompatCache(homeDir)
	}
}

func resolveNpxLocalOrCachedBinary(homeDir, profileID, pkgSpec, loginHint string) string {
	base := npmPkgBaseName(pkgSpec)
	if homeDir == "" || base == "" {
		return ""
	}
	// 1. Dedicated prefix install under ~/.intelli/acp/npm/<id>
	if profileID != "" {
		binDir := filepath.Join(homeDir, ".intelli", "acp", "npm", profileID, "node_modules", ".bin")
		if b := findPkgBinInDir(filepath.Join(homeDir, ".intelli", "acp", "npm", profileID, "node_modules", base, "package.json"), binDir); b != "" {
			return b
		}
	}
	// 2. Global PATH bin matching the package's bin name (e.g. auggie / gemini / qwen)
	short := strings.TrimPrefix(base[strings.LastIndex(base, "/")+1:], "@")
	candidates := []string{profileID, short, strings.TrimSuffix(short, "-cli"), strings.TrimSuffix(short, "-code")}
	for _, cand := range candidates {
		if cand != "" && cand != "npx" {
			if b := ResolveExecutable(cand, homeDir); b != "" {
				return b
			}
		}
	}
	_ = loginHint
	return ""
}

func isNpxCached(homeDir, pkgSpec string) (bool, string) {
	base := npmPkgBaseName(pkgSpec)
	if homeDir == "" || base == "" {
		return false, ""
	}
	matches, _ := filepath.Glob(filepath.Join(homeDir, ".npm", "_npx", "*", "node_modules", base, "package.json"))
	for _, m := range matches {
		npxRoot := filepath.Dir(filepath.Dir(filepath.Dir(m)))
		if strings.HasPrefix(base, "@") {
			npxRoot = filepath.Dir(npxRoot)
		}
		if b := findPkgBinInDir(m, filepath.Join(npxRoot, ".bin")); b != "" {
			return true, b
		}
		return true, m
	}
	return false, ""
}

func findPkgBinInDir(pkgJsonPath, binDir string) string {
	data, err := os.ReadFile(pkgJsonPath)
	if err != nil {
		return ""
	}
	var parsed struct {
		Name string          `json:"name"`
		Bin  json.RawMessage `json:"bin"`
	}
	if json.Unmarshal(data, &parsed) != nil {
		return ""
	}
	var binMap map[string]string
	if json.Unmarshal(parsed.Bin, &binMap) == nil {
		for k := range binMap {
			cand := filepath.Join(binDir, k)
			if fi, err := os.Stat(cand); err == nil && !fi.IsDir() {
				return cand
			}
		}
	} else {
		var single string
		if json.Unmarshal(parsed.Bin, &single) == nil && parsed.Name != "" {
			short := parsed.Name
			if idx := strings.LastIndex(short, "/"); idx >= 0 {
				short = short[idx+1:]
			}
			cand := filepath.Join(binDir, short)
			if fi, err := os.Stat(cand); err == nil && !fi.IsDir() {
				return cand
			}
		}
	}
	return ""
}

func checkRuntimeForBinary(bin, homeDir string) string {
	prefix := termuxPrefix(homeDir)
	if prefix == "" || !glibcInterp(bin) {
		return ""
	}
	lib := filepath.Join(prefix, "glibc", "lib")
	loader := filepath.Join(lib, "ld-linux-aarch64.so.1")
	if runtime.GOARCH == "amd64" {
		loader = filepath.Join(lib, "ld-linux-x86-64.so.2")
		shim := filepath.Join(lib, "libantigem_sigsys.so")
		if _, err := os.Stat(shim); err != nil {
			return fmt.Sprintf("Bundled x86_64 glibc shim missing (%s); reopen Intelli to restore", shim)
		}
	}
	if _, err := os.Stat(loader); err != nil {
		return fmt.Sprintf("Bundled glibc runtime missing (%s); reopen Intelli to restore", loader)
	}
	return ""
}

func buildLoginCommand(bin, hint, homeDir string) string {
	if bin == "" || hint == "" {
		return ""
	}
	suffix := ""
	if hint != "interactive" {
		suffix = " " + hint
	}
	prefix := termuxPrefix(homeDir)
	quotedBin := shellQuote(bin)
	if prefix != "" && glibcInterp(bin) {
		lib := filepath.Join(prefix, "glibc", "lib")
		loader := filepath.Join(lib, "ld-linux-aarch64.so.1")
		extraEnv := ""
		if runtime.GOARCH == "amd64" {
			loader = filepath.Join(lib, "ld-linux-x86-64.so.2")
			extraEnv = fmt.Sprintf("LD_AUDIT=%s ", shellQuote(filepath.Join(lib, "libantigem_sigsys.so")))
		}
		return fmt.Sprintf("env -u LD_PRELOAD %s%s --library-path %s %s%s", extraEnv, shellQuote(loader), shellQuote(lib), quotedBin, suffix)
	}
	return quotedBin + suffix
}

func shellQuote(s string) string {
	return "'" + strings.ReplaceAll(s, "'", `'\''`) + "'"
}

func containsString(list []string, target string) bool {
	for _, s := range list {
		if strings.EqualFold(strings.TrimSpace(s), target) {
			return true
		}
	}
	return false
}

func mapKeys(m map[string]string) []string {
	out := make([]string, 0, len(m))
	for k := range m {
		out = append(out, k)
	}
	return out
}

func minInt(a, b int) int {
	if a < b {
		return a
	}
	return b
}
