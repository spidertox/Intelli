package acp

import (
	"context"
	"encoding/json"
	"errors"
	"net/http"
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
	ID          string            `json:"id"`
	Name        string            `json:"name"`
	Command     string            `json:"command"`
	Args        []string          `json:"args"`
	Env         map[string]string `json:"env,omitempty"`
	Description string            `json:"description,omitempty"`
	Preset      bool              `json:"preset,omitempty"`
	Enabled     bool              `json:"enabled"`
	// Populated dynamically when listing status:
	Installed bool   `json:"installed"`
	Binary    string `json:"binary,omitempty"`
}

// DefaultPresets lists popular ACP-compatible CLIs supported out of the box.
func DefaultPresets() []AgentProfile {
	return []AgentProfile{
		{
			ID:          "gemini",
			Name:        "Gemini CLI",
			Command:     "gemini",
			Args:        []string{"--experimental-acp"},
			Description: "Google Gemini CLI over ACP (gemini --experimental-acp)",
			Preset:      true,
			Enabled:     true,
		},
		{
			ID:          "qwen",
			Name:        "Qwen Code",
			Command:     "qwen",
			Args:        []string{"--acp"},
			Description: "Alibaba Qwen Code CLI over ACP (qwen --acp)",
			Preset:      true,
			Enabled:     true,
		},
		{
			ID:          "kimi",
			Name:        "Kimi CLI",
			Command:     "kimi",
			Args:        []string{"acp"},
			Description: "Moonshot AI Kimi CLI over ACP (kimi acp)",
			Preset:      true,
			Enabled:     true,
		},
		{
			ID:          "goose",
			Name:        "Goose",
			Command:     "goose",
			Args:        []string{"acp"},
			Description: "Block's Goose developer agent over ACP (goose acp)",
			Preset:      true,
			Enabled:     true,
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

// ProfileStore persists custom/overridden ACP agent profiles in ~/.intelli/acp/profiles.json.
type ProfileStore struct {
	mu       sync.Mutex
	path     string
	homeDir  string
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
		// Store pure config without ephemeral resolved flags.
		p.Installed = false
		p.Binary = ""
		list = append(list, p)
	}
	b, err := json.MarshalIndent(list, "", "  ")
	if err != nil {
		return err
	}
	return os.WriteFile(s.path, b, 0644)
}

// List returns built-in presets merged with saved overrides and custom profiles, enriched with binary resolution.
func (s *ProfileStore) List() []AgentProfile {
	s.mu.Lock()
	defer s.mu.Unlock()

	presets := DefaultPresets()
	seen := make(map[string]bool, len(presets)+len(s.overrides))
	out := make([]AgentProfile, 0, len(presets)+len(s.overrides))

	for _, p := range presets {
		if ov, ok := s.overrides[p.ID]; ok {
			merged := ov
			merged.Preset = true
			if merged.Name == "" {
				merged.Name = p.Name
			}
			if merged.Command == "" {
				merged.Command = p.Command
			}
			p = merged
		}
		out = append(out, s.withResolvedBinary(p))
		seen[p.ID] = true
	}

	for id, p := range s.overrides {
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
	// Mark whether it overrides a known built-in preset.
	isPreset := false
	for _, dp := range DefaultPresets() {
		if dp.ID == p.ID {
			isPreset = true
			break
		}
	}
	p.Preset = isPreset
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
	bin := ResolveExecutable(p.Command, s.homeDir)
	p.Binary = bin
	p.Installed = bin != ""
	return p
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
	if p, err := exec.LookPath(cmd); err == nil {
		candidates = append(candidates, p)
	}
	if prefix := termuxPrefix(homeDir); prefix != "" {
		candidates = append(candidates, filepath.Join(prefix, "bin", cmd))
	}
	if homeDir != "" {
		candidates = append(candidates,
			filepath.Join(homeDir, ".local", "bin", cmd),
			filepath.Join(homeDir, ".npm-global", "bin", cmd),
			filepath.Join(homeDir, ".cargo", "bin", cmd),
			filepath.Join(homeDir, ".bun", "bin", cmd),
		)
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

// RegistryAgent is a lightweight projection of entries from the official ACP Registry.
type RegistryAgent struct {
	ID          string   `json:"id"`
	Name        string   `json:"name"`
	Description string   `json:"description,omitempty"`
	Version     string   `json:"version,omitempty"`
	Command     string   `json:"command,omitempty"`
	Args        []string `json:"args,omitempty"`
	Icon        string   `json:"icon,omitempty"`
	Repository  string   `json:"repository,omitempty"`
	Installed   bool     `json:"installed"`
}

var (
	regMu       sync.Mutex
	regCache    []RegistryAgent
	regCachedAt time.Time
)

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
					Binary map[string]struct {
						Cmd  string   `json:"cmd"`
						Args []string `json:"args"`
					} `json:"binary"`
				} `json:"distribution"`
			} `json:"agents"`
		}
		if err := json.NewDecoder(resp.Body).Decode(&raw); err != nil {
			return nil, err
		}
		parsed := make([]RegistryAgent, 0, len(raw.Agents))
		for _, a := range raw.Agents {
			item := RegistryAgent{
				ID:          a.ID,
				Name:        a.Name,
				Description: a.Description,
				Version:     a.Version,
				Icon:        a.Icon,
				Repository:  a.Repository,
			}
			if a.Distribution != nil {
				switch {
				case a.Distribution.Uvx != nil && a.Distribution.Uvx.Package != "":
					item.Command = "uvx"
					item.Args = append([]string{a.Distribution.Uvx.Package}, a.Distribution.Uvx.Args...)
				case a.Distribution.Npx != nil && a.Distribution.Npx.Package != "":
					item.Command = "npx"
					item.Args = append([]string{"-y", a.Distribution.Npx.Package}, a.Distribution.Npx.Args...)
				default:
					for _, b := range a.Distribution.Binary {
						if b.Cmd != "" {
							item.Command = strings.TrimPrefix(b.Cmd, "./")
							item.Args = b.Args
							break
						}
					}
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

func filterRegistry(items []RegistryAgent, homeDir, query string) []RegistryAgent {
	q := strings.ToLower(strings.TrimSpace(query))
	out := make([]RegistryAgent, 0, len(items))
	for _, it := range items {
		if q != "" && !strings.Contains(strings.ToLower(it.ID+" "+it.Name+" "+it.Description), q) {
			continue
		}
		it.Installed = ResolveExecutable(it.Command, homeDir) != ""
		out = append(out, it)
		if len(out) >= 30 {
			break
		}
	}
	return out
}
