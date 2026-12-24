package acp

import (
	"archive/tar"
	"bytes"
	"compress/gzip"
	"context"
	"encoding/json"
	"net/http"
	"net/http/httptest"
	"os"
	"path/filepath"
	"runtime"
	"strings"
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
	// - realistic v1-only agent: exits on any non-v1 initialize, rejects a
	//   second initialize, and rejects draft v2 session capabilities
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
        caps = params.get("clientCapabilities") or {}
        if ver != 1 or "session" in caps:
            sys.exit(1)
        if globals().get("initialized"):
            sys.stdout.write(json.dumps({"jsonrpc": "2.0", "id": mid, "error": {"code": -32600, "message": "already initialized"}}) + "\n")
        else:
            globals()["initialized"] = True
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

	// Test Probe handshake: single v1 initialize against a v1-only agent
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

func TestProbeExitsFastOnProcessCrash(t *testing.T) {
	home := t.TempDir()
	ws := t.TempDir()
	mgr := NewManager(home, ws)
	defer mgr.StopAll()

	start := time.Now()
	res := mgr.Probe(context.Background(), AgentProfile{
		ID:      "crash-fast",
		Name:    "Crash Fast",
		Command: "sh",
		Args:    []string{"-c", "echo 'EBADPLATFORM boom' >&2; exit 1"},
	})
	elapsed := time.Since(start)
	if res.Success {
		t.Fatalf("expected Probe to fail on crashed process")
	}
	if elapsed > 5*time.Second {
		t.Fatalf("Probe hung too long on process crash: %v", elapsed)
	}
	joined := strings.Join(res.Logs, "\n")
	if !strings.Contains(joined, "EBADPLATFORM boom") {
		t.Fatalf("expected stderr log in ProbeResult, got error=%q logs=%v", res.Error, res.Logs)
	}
}

func TestCompatAndRegistryHelpers(t *testing.T) {
	home := t.TempDir()
	opencodeDir := filepath.Join(home, ".opencode", "bin")
	if err := os.MkdirAll(opencodeDir, 0755); err != nil {
		t.Fatal(err)
	}
	fakeOC := filepath.Join(opencodeDir, "opencode")
	if err := os.WriteFile(fakeOC, []byte("#!/bin/sh\necho ok\n"), 0755); err != nil {
		t.Fatal(err)
	}
	if got := ResolveExecutable("opencode", home); got != fakeOC {
		t.Fatalf("expected %s, got %q", fakeOC, got)
	}

	bins := map[string]registryBinaryDist{
		"darwin-aarch64": {Cmd: "./mac-bin", Archive: "https://example.com/mac.tar.gz"},
		"linux-aarch64":  {Cmd: "./linux-arm", Archive: "https://example.com/arm64.tar.gz"},
		"linux-x86_64":   {Cmd: "./linux-x64", Archive: "https://example.com/x64.tar.gz"},
	}
	if b, ok := selectPlatformBinary(bins, "android", "arm64"); !ok || b.Cmd != "./linux-arm" {
		t.Fatalf("expected linux-aarch64 match on android/arm64, got %+v ok=%v", b, ok)
	}
	if _, ok := selectPlatformBinary(map[string]registryBinaryDist{"linux-x86_64": {Cmd: "./x64"}}, "android", "arm64"); ok {
		t.Fatalf("expected x86_64-only binary to not match android/arm64")
	}

	st, _ := assessNpmCompatibility(home, "agoragentic-mcp@1.3.0", false)
	if st != "mcp_only" {
		t.Fatalf("expected agoragentic-mcp to be mcp_only, got %s", st)
	}
	st2, _ := assessNpmCompatibility(home, "@google/gemini-cli@0.72.0", false)
	if st2 != "installable" {
		t.Fatalf("expected gemini-cli to be installable, got %s", st2)
	}
	if runtime.GOOS == "android" {
		st3, _ := assessNpmCompatibility(home, "@xai-official/grok@1.0.105", false)
		if st3 != "unsupported" {
			t.Fatalf("expected grok to be unsupported on android, got %s", st3)
		}
	}
	if stAndroid, _ := assessNpmCompatibilityFor("android", "arm64", home, "@xai-official/grok@1.0.105", false); stAndroid != "unsupported" {
		t.Fatalf("expected grok to be unsupported on android/arm64, got %s", stAndroid)
	}
	if stKilo, _ := assessNpmCompatibilityFor("android", "arm64", home, "@kilocode/cli@7.8.32", false); stKilo != "unsupported" {
		t.Fatalf("expected kilo npx to be unsupported on android/arm64, got %s", stKilo)
	}

	stripped := stripNpxArgs([]string{"-y", "@kilocode/cli@7.8.32", "acp"}, "@kilocode/cli@7.8.32")
	if len(stripped) != 1 || stripped[0] != "acp" {
		t.Fatalf("unexpected stripNpxArgs result: %v", stripped)
	}
}

func TestInstallBinaryArchiveTarGz(t *testing.T) {
	scriptBody := []byte("#!/usr/bin/env python3\nimport json, sys\nfor l in sys.stdin:\n    m=json.loads(l)\n    if m.get('method')=='initialize':\n        print(json.dumps({'jsonrpc':'2.0','id':m['id'],'result':{'protocolVersion':1,'agentInfo':{'name':'tar-mock','version':'1.0'}}}), flush=True)\n")
	var buf bytes.Buffer
	gw := gzip.NewWriter(&buf)
	tw := tar.NewWriter(gw)
	if err := tw.WriteHeader(&tar.Header{Name: "mock-acp", Mode: 0755, Size: int64(len(scriptBody))}); err != nil {
		t.Fatal(err)
	}
	if _, err := tw.Write(scriptBody); err != nil {
		t.Fatal(err)
	}
	_ = tw.Close()
	_ = gw.Close()
	tarBytes := buf.Bytes()

	srv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		w.Header().Set("Content-Type", "application/gzip")
		_, _ = w.Write(tarBytes)
	}))
	defer srv.Close()

	home := t.TempDir()
	ws := t.TempDir()
	mgr := NewManager(home, ws)
	defer mgr.StopAll()

	_, err := mgr.StartInstall(AgentProfile{
		ID:          "mock-tar",
		Name:        "Mock Tar ACP",
		Command:     "npx",
		Args:        []string{"-y", "@example/mock-tar@1.0.0", "acp"},
		InstallType: "binary",
		ArchiveURL:  srv.URL + "/mock-tar-linux-arm64.tar.gz",
		ArchiveCmd:  "./mock-acp",
		Enabled:     true,
	})
	if err != nil {
		t.Fatalf("StartInstall failed: %v", err)
	}

	deadline := time.Now().Add(10 * time.Second)
	for time.Now().Before(deadline) {
		snap, ok := mgr.InstallJobSnapshot().(map[string]interface{})
		if ok && snap["running"] == false {
			if ec, ok := snap["exit_code"].(*int); ok && ec != nil && *ec != 0 {
				t.Fatalf("install failed: %v", snap["log"])
			}
			break
		}
		time.Sleep(50 * time.Millisecond)
	}

	prof, ok := mgr.Profiles.Get("mock-tar")
	if !ok || !prof.Installed {
		t.Fatalf("expected mock-tar installed after StartInstall, got %+v", prof)
	}
	if len(prof.Args) != 1 || prof.Args[0] != "acp" {
		t.Fatalf("expected stripped args [acp], got %v", prof.Args)
	}
	probe := mgr.Probe(context.Background(), prof)
	if !probe.Success || probe.ProtocolVersion != 1 {
		t.Fatalf("Probe on installed archive failed: %+v", probe)
	}
}
