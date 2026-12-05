package acp

import (
	"bytes"
	"context"
	"errors"
	"fmt"
	"os"
	"os/exec"
	"path/filepath"
	"strings"
	"sync"
	"syscall"
)

const maxTerminalOutputBytes = 512 * 1024

// ClientFS provides safe filesystem operations requested by ACP agents (fs/read_text_file, fs/write_text_file).
type ClientFS struct {
	AllowedRoots []string
}

func (fs *ClientFS) resolveSafePath(target string) (string, error) {
	if strings.TrimSpace(target) == "" {
		return "", errors.New("path is required")
	}
	clean := filepath.Clean(target)
	if !filepath.IsAbs(clean) {
		return "", errors.New("ACP path must be absolute")
	}
	if len(fs.AllowedRoots) == 0 {
		return clean, nil
	}
	for _, root := range fs.AllowedRoots {
		if root == "" {
			continue
		}
		absRoot := filepath.Clean(root)
		if clean == absRoot || strings.HasPrefix(clean, absRoot+string(os.PathSeparator)) {
			return clean, nil
		}
	}
	return "", fmt.Errorf("path %q is outside allowed workspace roots", clean)
}

func (fs *ClientFS) ReadTextFile(path string, line, limit *int) (string, error) {
	safePath, err := fs.resolveSafePath(path)
	if err != nil {
		return "", err
	}
	data, err := os.ReadFile(safePath)
	if err != nil {
		return "", err
	}
	text := string(data)
	if line == nil && limit == nil {
		return text, nil
	}
	lines := strings.Split(text, "\n")
	startIdx := 0
	if line != nil && *line > 1 {
		startIdx = *line - 1
	}
	if startIdx >= len(lines) {
		return "", nil
	}
	endIdx := len(lines)
	if limit != nil && *limit > 0 && startIdx+*limit < endIdx {
		endIdx = startIdx + *limit
	}
	return strings.Join(lines[startIdx:endIdx], "\n"), nil
}

func (fs *ClientFS) WriteTextFile(path, content string) error {
	safePath, err := fs.resolveSafePath(path)
	if err != nil {
		return err
	}
	if err := os.MkdirAll(filepath.Dir(safePath), 0755); err != nil {
		return err
	}
	return os.WriteFile(safePath, []byte(content), 0644)
}

// TerminalHost manages client-side terminals created by ACP agents (terminal/create, output, wait_for_exit, kill, release).
type TerminalHost struct {
	mu      sync.Mutex
	counter int64
	terms   map[string]*termEntry
	homeDir string
	workDir string
}

type termEntry struct {
	id          string
	cmd         *exec.Cmd
	mu          sync.Mutex
	buf         bytes.Buffer
	truncated   bool
	outputLimit int
	done        chan struct{}
	exitCode    *int
	signalName  string
}

func NewTerminalHost(homeDir, workDir string) *TerminalHost {
	return &TerminalHost{
		terms:   make(map[string]*termEntry),
		homeDir: homeDir,
		workDir: workDir,
	}
}

func (h *TerminalHost) Create(command string, args []string, envVars map[string]string, cwd string, outputLimit int) (string, error) {
	if strings.TrimSpace(command) == "" {
		return "", errors.New("terminal command is required")
	}
	if outputLimit <= 0 || outputLimit > maxTerminalOutputBytes {
		outputLimit = maxTerminalOutputBytes
	}
	resolved := ResolveExecutable(command, h.homeDir)
	if resolved == "" {
		resolved = command
	}
	c := exec.Command(resolved, args...)
	dir := strings.TrimSpace(cwd)
	if dir == "" {
		dir = h.workDir
	}
	if fi, err := os.Stat(dir); err == nil && fi.IsDir() {
		c.Dir = dir
	} else if fi, err := os.Stat(h.homeDir); err == nil && fi.IsDir() {
		c.Dir = h.homeDir
	}
	env := os.Environ()
	for k, v := range envVars {
		env = append(env, k+"="+v)
	}
	if prefix := termuxPrefix(h.homeDir); prefix != "" {
		hasTmp := false
		for _, e := range env {
			if strings.HasPrefix(e, "TMPDIR=") {
				hasTmp = true
				break
			}
		}
		if !hasTmp {
			env = append(env, "TMPDIR="+filepath.Join(prefix, "tmp"))
		}
	}
	c.Env = env
	c.SysProcAttr = &syscall.SysProcAttr{Setpgid: true}

	h.mu.Lock()
	h.counter++
	id := fmt.Sprintf("term_%d", h.counter)
	entry := &termEntry{
		id:          id,
		cmd:         c,
		outputLimit: outputLimit,
		done:        make(chan struct{}),
	}
	h.terms[id] = entry
	h.mu.Unlock()

	c.Stdout = entry
	c.Stderr = entry
	if err := c.Start(); err != nil {
		h.mu.Lock()
		delete(h.terms, id)
		h.mu.Unlock()
		return "", err
	}
	go func() {
		err := c.Wait()
		code := 0
		if err != nil {
			var exitErr *exec.ExitError
			if errors.As(err, &exitErr) {
				code = exitErr.ExitCode()
			} else {
				code = 1
			}
		}
		entry.mu.Lock()
		entry.exitCode = &code
		entry.mu.Unlock()
		close(entry.done)
	}()
	return id, nil
}

func (e *termEntry) Write(p []byte) (int, error) {
	e.mu.Lock()
	defer e.mu.Unlock()
	e.buf.Write(p)
	if e.buf.Len() > e.outputLimit {
		excess := e.buf.Len() - e.outputLimit
		_ = e.buf.Next(excess)
		e.truncated = true
	}
	return len(p), nil
}

func (h *TerminalHost) Output(id string) (output string, truncated bool, exited bool, exitCode *int, err error) {
	h.mu.Lock()
	e := h.terms[id]
	h.mu.Unlock()
	if e == nil {
		return "", false, false, nil, fmt.Errorf("unknown terminal %q", id)
	}
	select {
	case <-e.done:
		exited = true
	default:
	}
	e.mu.Lock()
	defer e.mu.Unlock()
	return e.buf.String(), e.truncated, exited, e.exitCode, nil
}

func (h *TerminalHost) WaitForExit(ctx context.Context, id string) (*int, error) {
	h.mu.Lock()
	e := h.terms[id]
	h.mu.Unlock()
	if e == nil {
		return nil, fmt.Errorf("unknown terminal %q", id)
	}
	select {
	case <-e.done:
		e.mu.Lock()
		code := e.exitCode
		e.mu.Unlock()
		return code, nil
	case <-ctx.Done():
		return nil, ctx.Err()
	}
}

func (h *TerminalHost) Kill(id string) error {
	h.mu.Lock()
	e := h.terms[id]
	h.mu.Unlock()
	if e == nil {
		return fmt.Errorf("unknown terminal %q", id)
	}
	if e.cmd.Process != nil {
		_ = syscall.Kill(-e.cmd.Process.Pid, syscall.SIGTERM)
	}
	return nil
}

func (h *TerminalHost) Release(id string) {
	h.mu.Lock()
	e := h.terms[id]
	delete(h.terms, id)
	h.mu.Unlock()
	if e != nil && e.cmd.Process != nil {
		select {
		case <-e.done:
		default:
			_ = syscall.Kill(-e.cmd.Process.Pid, syscall.SIGKILL)
		}
	}
}

func (h *TerminalHost) StopAll() {
	h.mu.Lock()
	ids := make([]string, 0, len(h.terms))
	for id := range h.terms {
		ids = append(ids, id)
	}
	h.mu.Unlock()
	for _, id := range ids {
		h.Release(id)
	}
}
