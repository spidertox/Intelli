package claude

import (
	"encoding/json"
	"net/http"
	"net/http/httptest"
	"os"
	"path/filepath"
	"testing"
	"time"
)

// a plan of 2 preamble lines, then 3 turns of 3 lines each (a prompt, a reply, a tool result), 100 bytes per line
func tailPlan() *historyPlan {
	p := &historyPlan{}
	for i := 0; i < 11; i++ {
		p.lines = append(p.lines, historySpan{off: int64(i * 100), n: 100})
	}
	p.prompts = []int{2, 5, 8}
	return p
}

func TestHistoryTail(t *testing.T) {
	// a budget smaller than one turn: the newest turn alone
	p := tailPlan()
	p.tail(1, -1)
	if len(p.lines) != 3 || p.firstOff() != 800 || !p.hasMore {
		t.Fatalf("newest turn: %d lines from %d, more %v", len(p.lines), p.firstOff(), p.hasMore)
	}
	// its size, and the turn before it
	if p.pageBytes != 300 || p.prevTurnBytes != 300 {
		t.Fatalf("newest turn: page %d bytes, turn before %d", p.pageBytes, p.prevTurnBytes)
	}
	// asking for page + turn before: exactly one more turn comes (a turn bigger than a fixed step never fitted)
	p = tailPlan()
	p.tail(600, -1)
	if p.firstOff() != 500 {
		t.Fatalf("one more turn: from %d", p.firstOff())
	}
	// the next page (before offset 800): one turn again
	p = tailPlan()
	p.tail(1, 800)
	if len(p.lines) != 3 || p.firstOff() != 500 || !p.hasMore {
		t.Fatalf("second page: %d lines from %d, more %v", len(p.lines), p.firstOff(), p.hasMore)
	}
	// the turn before it is the first one: it comes with the 2 lines before it
	if p.prevTurnBytes != 500 {
		t.Fatalf("second page: turn before %d bytes", p.prevTurnBytes)
	}
	// the oldest turn comes with the lines before it (the chat's start): no page of preamble alone
	p = tailPlan()
	p.tail(1, 500)
	if len(p.lines) != 5 || p.firstOff() != 0 || p.hasMore || p.prevTurnBytes != 0 {
		t.Fatalf("oldest page: %d lines from %d, more %v, turn before %d", len(p.lines), p.firstOff(), p.hasMore, p.prevTurnBytes)
	}
	// two turns fit in 600 bytes
	p = tailPlan()
	p.tail(600, -1)
	if len(p.lines) != 6 || p.firstOff() != 500 || !p.hasMore {
		t.Fatalf("600 bytes: %d lines from %d, more %v", len(p.lines), p.firstOff(), p.hasMore)
	}
	// a budget bigger than the chat: everything
	p = tailPlan()
	p.tail(1<<20, -1)
	if len(p.lines) != 11 || p.hasMore {
		t.Fatalf("all: %d lines, more %v", len(p.lines), p.hasMore)
	}
	// no prompt at all (one long reply): everything
	p = &historyPlan{lines: []historySpan{{0, 100}, {100, 100}}}
	p.tail(1, -1)
	if len(p.lines) != 2 || p.hasMore {
		t.Fatalf("no prompt: %d lines, more %v", len(p.lines), p.hasMore)
	}
}

func TestWriteHistoryPrefersPlanPathMetadata(t *testing.T) {
	home := t.TempDir()
	m := &Manager{HomeDir: home}
	parentID := "11111111-2222-3333-4444-555555555555"
	agentID := "sub1"
	projectDir := filepath.Join(home, ".claude", "projects", "-p")
	subDir := filepath.Join(projectDir, parentID, "subagents")
	if err := os.MkdirAll(subDir, 0o755); err != nil {
		t.Fatal(err)
	}
	parentPath := filepath.Join(projectDir, parentID+".jsonl")
	subPath := filepath.Join(subDir, "agent-"+agentID+".jsonl")
	parentData := `{"type":"user","uuid":"p1","message":{"role":"user","content":"parent prompt with extra padding text"}}` + "\n" +
		`{"type":"assistant","uuid":"p2","parentUuid":"p1","message":{"role":"assistant","content":"parent reply"}}` + "\n"
	subData := `{"type":"user","uuid":"s1","isSidechain":true,"message":{"role":"user","content":"sub"}}` + "\n"
	if err := os.WriteFile(parentPath, []byte(parentData), 0o644); err != nil {
		t.Fatal(err)
	}
	if err := os.WriteFile(subPath, []byte(subData), 0o644); err != nil {
		t.Fatal(err)
	}
	parentTime := time.Unix(1700000100, 0)
	subTime := time.Unix(1700000900, 0)
	if err := os.Chtimes(parentPath, parentTime, parentTime); err != nil {
		t.Fatal(err)
	}
	if err := os.Chtimes(subPath, subTime, subTime); err != nil {
		t.Fatal(err)
	}
	parentFi, err := os.Stat(parentPath)
	if err != nil {
		t.Fatal(err)
	}
	subFi, err := os.Stat(subPath)
	if err != nil {
		t.Fatal(err)
	}
	if parentFi.ModTime().UnixMilli() == subFi.ModTime().UnixMilli() || parentFi.Size() == subFi.Size() {
		t.Fatal("test fixture requires distinct parent and subagent metadata")
	}

	type historyMetaResp struct {
		Success   bool   `json:"success"`
		UpdatedAt *int64 `json:"updated_at"`
		SizeBytes *int64 `json:"size_bytes"`
	}
	checkMeta := func(name string, body []byte, want os.FileInfo) {
		t.Helper()
		var got historyMetaResp
		if err := json.Unmarshal(body, &got); err != nil {
			t.Fatalf("%s: unmarshal %q: %v", name, body, err)
		}
		if !got.Success {
			t.Fatalf("%s: expected success=true, body=%s", name, body)
		}
		if got.UpdatedAt == nil || *got.UpdatedAt != want.ModTime().UnixMilli() {
			t.Fatalf("%s: updated_at=%v, want %d", name, got.UpdatedAt, want.ModTime().UnixMilli())
		}
		if got.SizeBytes == nil || *got.SizeBytes != want.Size() {
			t.Fatalf("%s: size_bytes=%v, want %d", name, got.SizeBytes, want.Size())
		}
	}

	// Subagent history page uses plan.path (subagent transcript), not parent id.
	req := httptest.NewRequest(http.MethodGet, "/api/claude/sessions/"+parentID+"/subagents/"+agentID+"/history?tail_bytes=1024", nil)
	rec := httptest.NewRecorder()
	m.ServeHTTP(rec, req)
	if rec.Code != http.StatusOK {
		t.Fatalf("subagent page: status %d, body=%s", rec.Code, rec.Body.String())
	}
	checkMeta("subagent page", rec.Body.Bytes(), subFi)

	// Direct subagent read emits subagent metadata even though FindTranscript("agent-...") returns "".
	req = httptest.NewRequest(http.MethodGet, "/api/claude/sessions/agent-"+agentID+"/history?tail_bytes=1024", nil)
	rec = httptest.NewRecorder()
	m.ServeHTTP(rec, req)
	if rec.Code != http.StatusOK {
		t.Fatalf("direct subagent read: status %d, body=%s", rec.Code, rec.Body.String())
	}
	checkMeta("direct subagent read", rec.Body.Bytes(), subFi)

	// Empty plan.path falls back to FindTranscript(id).
	rec = httptest.NewRecorder()
	m.writeHistory(rec, parentID, &historyPlan{}, SessionState{}, false, false, false)
	if rec.Code != http.StatusOK {
		t.Fatalf("empty plan fallback: status %d, body=%s", rec.Code, rec.Body.String())
	}
	checkMeta("empty plan fallback", rec.Body.Bytes(), parentFi)
}
