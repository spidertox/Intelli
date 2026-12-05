package acp

import (
	"encoding/json"
	"os"
	"path/filepath"
	"sort"
	"strings"
	"sync"
	"time"
)

// SessionRecord stores metadata + serialized turns for an ACP conversation so all ACP agents
// get reliable session lists, titles, rename, archive, export, and fallback message history.
type SessionRecord struct {
	ID           string            `json:"id"`
	ProfileID    string            `json:"profile_id"`
	Title        string            `json:"title"`
	WorkspaceDir string            `json:"workspace_dir,omitempty"`
	ModelID      string            `json:"model_id,omitempty"`
	ModeID       string            `json:"mode_id,omitempty"`
	Archived     bool              `json:"archived,omitempty"`
	CreatedAt    int64             `json:"created_at"`
	UpdatedAt    int64             `json:"updated_at"`
	Messages     []json.RawMessage `json:"messages,omitempty"`
}

// SessionStore persists SessionRecords under ~/.intelli/acp/sessions/<safe-id>.json.
type SessionStore struct {
	mu  sync.Mutex
	dir string
}

func NewSessionStore(homeDir string) *SessionStore {
	dir := filepath.Join(homeDir, ".intelli", "acp", "sessions")
	_ = os.MkdirAll(dir, 0755)
	return &SessionStore{dir: dir}
}

func (s *SessionStore) file(id string) string {
	safe := strings.Map(func(r rune) rune {
		if (r >= 'a' && r <= 'z') || (r >= 'A' && r <= 'Z') || (r >= '0' && r <= '9') || r == '-' || r == '_' || r == '.' {
			return r
		}
		return '_'
	}, id)
	if safe == "" {
		safe = "session"
	}
	return filepath.Join(s.dir, safe+".json")
}

func (s *SessionStore) List() []SessionRecord {
	s.mu.Lock()
	defer s.mu.Unlock()
	entries, err := os.ReadDir(s.dir)
	if err != nil {
		return nil
	}
	out := make([]SessionRecord, 0, len(entries))
	for _, e := range entries {
		if e.IsDir() || !strings.HasSuffix(e.Name(), ".json") {
			continue
		}
		data, err := os.ReadFile(filepath.Join(s.dir, e.Name()))
		if err != nil {
			continue
		}
		var rec SessionRecord
		if json.Unmarshal(data, &rec) == nil && rec.ID != "" {
			// Return lightweight metadata on list.
			rec.Messages = nil
			out = append(out, rec)
		}
	}
	sort.Slice(out, func(i, j int) bool { return out[i].UpdatedAt > out[j].UpdatedAt })
	return out
}

func (s *SessionStore) Get(id string) (SessionRecord, bool) {
	s.mu.Lock()
	defer s.mu.Unlock()
	data, err := os.ReadFile(s.file(id))
	if err != nil {
		return SessionRecord{}, false
	}
	var rec SessionRecord
	if json.Unmarshal(data, &rec) != nil || rec.ID == "" {
		return SessionRecord{}, false
	}
	return rec, true
}

func (s *SessionStore) Upsert(rec SessionRecord) error {
	if strings.TrimSpace(rec.ID) == "" {
		return os.ErrInvalid
	}
	now := time.Now().UnixMilli()
	s.mu.Lock()
	defer s.mu.Unlock()
	if existing, err := os.ReadFile(s.file(rec.ID)); err == nil {
		var prev SessionRecord
		if json.Unmarshal(existing, &prev) == nil {
			if rec.CreatedAt == 0 {
				rec.CreatedAt = prev.CreatedAt
			}
			if rec.Messages == nil {
				rec.Messages = prev.Messages
			}
			if rec.Title == "" {
				rec.Title = prev.Title
			}
			if rec.ProfileID == "" {
				rec.ProfileID = prev.ProfileID
			}
			if rec.WorkspaceDir == "" {
				rec.WorkspaceDir = prev.WorkspaceDir
			}
		}
	}
	if rec.CreatedAt == 0 {
		rec.CreatedAt = now
	}
	if rec.UpdatedAt == 0 {
		rec.UpdatedAt = now
	}
	b, err := json.Marshal(rec)
	if err != nil {
		return err
	}
	return os.WriteFile(s.file(rec.ID), b, 0644)
}

func (s *SessionStore) Delete(id string) error {
	s.mu.Lock()
	defer s.mu.Unlock()
	err := os.Remove(s.file(id))
	if os.IsNotExist(err) {
		return nil
	}
	return err
}

func (s *SessionStore) Rename(id, title string) error {
	rec, ok := s.Get(id)
	if !ok {
		return os.ErrNotExist
	}
	rec.Title = title
	return s.Upsert(rec)
}

func (s *SessionStore) SetArchived(id string, archived bool) error {
	rec, ok := s.Get(id)
	if !ok {
		return os.ErrNotExist
	}
	rec.Archived = archived
	return s.Upsert(rec)
}
