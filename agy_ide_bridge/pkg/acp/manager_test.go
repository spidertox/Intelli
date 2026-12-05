package acp

import (
	"context"
	"encoding/json"
	"os"
	"path/filepath"
	"testing"
	"time"
)

func TestMockACPProcessLifecycleAndHandlers(t *testing.T) {
	home := t.TempDir()
	ws := filepath.Join(home, "workspace")
	if err := os.MkdirAll(ws, 0755); err != nil {
		t.Fatal(err)
	}
	sampleFile := filepath.Join(ws, "hello.txt")
	if err := os.WriteFile(sampleFile, []byte("line1\nline2\nline3\n"), 0644); err != nil {
		t.Fatal(err)
	}

	// Cross-platform Python mock ACP agent speaking JSON-RPC 2.0 over stdio:
	// - rejects initialize v2, succeeds on v1 (tests v2->v1 fallback)
	// - handles session/new
	// - on session/prompt reads a file via fs/read_text_file, asks permission, streams session/update, returns stopReason
	mockScript := filepath.Join(home, "mock_acp.py")
	pyCode := `import json, sys
for line in sys.stdin:
    line = line.strip()
    if not line:
        continue
    msg = json.loads(line)
    mid = msg.get("id")
    method = msg.get("method", "")
    params = msg.get("params") or {}
    if method == "initialize":
        ver = params.get("protocolVersion")
        if ver == 2:
            sys.stdout.write(json.dumps({"jsonrpc": "2.0", "id": mid, "error": {"code": -32602, "message": "v1 only"}}) + "\n")
        else:
            sys.stdout.write(json.dumps({"jsonrpc": "2.0", "id": mid, "result": {"protocolVersion": 1, "agentInfo": {"name": "mock-acp", "version": "0.1"}}}) + "\n")
        sys.stdout.flush()
    elif method == "session/new":
        sys.stdout.write(json.dumps({
            "jsonrpc": "2.0", "id": mid,
            "result": {
                "sessionId": "ses-mock-1",
                "modes": {"currentModeId": "code", "availableModes": [{"id": "code", "name": "Code"}]}
            }
        }) + "\n")
        sys.stdout.flush()
    elif method == "session/prompt":
        sid = params.get("sessionId")
        # 1) Ask client to read file
        sys.stdout.write(json.dumps({
            "jsonrpc": "2.0", "id": 100, "method": "fs/read_text_file",
            "params": {"sessionId": sid, "path": ` + jsonStringLiteral(sampleFile) + `, "line": 2, "limit": 1}
        }) + "\n")
        sys.stdout.flush()
        fs_reply = json.loads(sys.stdin.readline())
        content = (fs_reply.get("result") or {}).get("content", "")
        # 2) Ask permission
        sys.stdout.write(json.dumps({
            "jsonrpc": "2.0", "id": 101, "method": "session/request_permission",
            "params": {"sessionId": sid, "toolCall": {"toolCallId": "tc1", "title": "Write summary", "kind": "edit"}, "options": [{"optionId": "allow_once", "name": "Allow", "kind": "allow_once"}]}
        }) + "\n")
        sys.stdout.flush()
        perm_reply = json.loads(sys.stdin.readline())
        selected = ((perm_reply.get("result") or {}).get("outcome") or {}).get("optionId", "")
        # 3) Stream agent chunk
        sys.stdout.write(json.dumps({
            "jsonrpc": "2.0", "method": "session/update",
            "params": {"sessionId": sid, "update": {"sessionUpdate": "agent_message_chunk", "content": {"type": "text", "text": f"read={content};perm={selected}"}}}
        }) + "\n")
        sys.stdout.write(json.dumps({"jsonrpc": "2.0", "id": mid, "result": {"stopReason": "end_turn"}}) + "\n")
        sys.stdout.flush()
`
	if err := os.WriteFile(mockScript, []byte(pyCode), 0644); err != nil {
		t.Fatal(err)
	}

	mgr := NewManager(home, ws)
	defer mgr.StopAll()

	prof, err := mgr.Profiles.Upsert(AgentProfile{
		ID:      "mock-py",
		Name:    "Mock ACP",
		Command: "python3",
		Args:    []string{mockScript},
		Enabled: true,
	})
	if err != nil {
		t.Fatalf("Upsert failed: %v", err)
	}

	ctx, cancel := context.WithTimeout(context.Background(), 15*time.Second)
	defer cancel()

	// Test Probe handshake with v2->v1 fallback
	probe := mgr.Probe(ctx, prof)
	if !probe.Success || probe.ProtocolVersion != 1 {
		t.Fatalf("Probe unexpected: %+v", probe)
	}

	// Test session/new
	newRes, err := mgr.Call(ctx, "mock-py", "session/new", json.RawMessage(`{"cwd":"`+ws+`","mcpServers":[]}`))
	if err != nil {
		t.Fatalf("session/new failed: %v", err)
	}
	var newParsed struct {
		SessionID string `json:"sessionId"`
	}
	if err := json.Unmarshal(newRes, &newParsed); err != nil || newParsed.SessionID != "ses-mock-1" {
		t.Fatalf("unexpected session/new result: %s", string(newRes))
	}

	// Test session/prompt + bidirectional fs/read_text_file + session/request_permission reply
	promptDone := make(chan error, 1)
	go func() {
		_, err := mgr.Call(ctx, "mock-py", "session/prompt", json.RawMessage(`{"sessionId":"ses-mock-1","prompt":[{"type":"text","text":"go"}]}`))
		promptDone <- err
	}()

	var reqKey string
	deadline := time.Now().Add(8 * time.Second)
	for time.Now().Before(deadline) {
		pending := mgr.PendingRequests()
		if len(pending) > 0 {
			reqKey = pending[0].Key
			break
		}
		time.Sleep(25 * time.Millisecond)
	}
	if reqKey == "" {
		t.Fatal("timed out waiting for pending permission request")
	}
	if err := mgr.Reply(reqKey, json.RawMessage(`{"outcome":{"outcome":"selected","optionId":"allow_once"}}`), nil); err != nil {
		t.Fatalf("Reply failed: %v", err)
	}
	if err := <-promptDone; err != nil {
		t.Fatalf("session/prompt failed: %v", err)
	}
}

func TestClientFSPathBoundary(t *testing.T) {
	home := t.TempDir()
	ws := filepath.Join(home, "repo")
	if err := os.MkdirAll(ws, 0755); err != nil {
		t.Fatal(err)
	}
	fs := &ClientFS{AllowedRoots: []string{ws}}
	if err := fs.WriteTextFile(filepath.Join(ws, "a.txt"), "ok"); err != nil {
		t.Fatalf("WriteTextFile inside root failed: %v", err)
	}
	if err := fs.WriteTextFile("/etc/passwd_escape", "bad"); err == nil {
		t.Fatal("expected WriteTextFile outside root to fail")
	}
	if _, err := fs.ReadTextFile("relative.txt", nil, nil); err == nil {
		t.Fatal("expected relative ReadTextFile to fail")
	}
}

func jsonStringLiteral(s string) string {
	b, _ := json.Marshal(s)
	return string(b)
}
