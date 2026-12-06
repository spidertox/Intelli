// Package acp provides a universal Agent Client Protocol (ACP) adapter for Intelli's Go bridge.
//
// Any ACP-compatible CLI agent (Gemini CLI, Qwen Code, Kimi CLI, Goose, Copilot CLI, Factory Droid, or custom
// commands) runs lazily as a stdio JSON-RPC 2.0 child process keyed by profile ID. All notifications (`session/update`)
// and interactive permission/elicitation requests (`session/request_permission`, `elicitation/create`) flow through one
// sequence-numbered WebSocket replay buffer (`/api/acp/ws?since=N`), while client-side `fs/*` and `terminal/*`
// capabilities execute safely on the bridge.
package acp

import (
	"bufio"
	"context"
	"debug/elf"
	"encoding/json"
	"errors"
	"fmt"
	"io"
	"os"
	"os/exec"
	"path/filepath"
	"runtime"
	"strings"
	"sync"
	"syscall"
	"time"
)

const (
	startTimeout      = 60 * time.Second
	probeTimeout      = 60 * time.Second
	maxBufferedEvents = 20000
	maxBufferedBytes  = 48 << 20
	clientName        = "intelli"
	clientTitle       = "Intelli"
	clientVersion     = "2.0.9"
)

var appHandledRequests = map[string]bool{
	"session/request_permission": true,
	"elicitation/create":         true,
}

type RPCError struct {
	Code    int             `json:"code"`
	Message string          `json:"message"`
	Data    json.RawMessage `json:"data,omitempty"`
}

func (e *RPCError) Error() string { return fmt.Sprintf("acp: %s (code %d)", e.Message, e.Code) }

type rpcResult struct {
	result json.RawMessage
	err    error
}

type wireMessage struct {
	JSONRPC string          `json:"jsonrpc,omitempty"`
	ID      json.RawMessage `json:"id,omitempty"`
	Method  string          `json:"method,omitempty"`
	Params  json.RawMessage `json:"params,omitempty"`
	Result  json.RawMessage `json:"result,omitempty"`
	Error   *RPCError       `json:"error,omitempty"`
}

// PendingRequest represents a bidirectional agent request (permission/elicitation) awaiting user decision.
type PendingRequest struct {
	Key       string          `json:"key"`
	ProfileID string          `json:"profile_id"`
	SessionID string          `json:"session_id,omitempty"`
	Method    string          `json:"method"`
	Params    json.RawMessage `json:"params"`
	Seq       int64           `json:"seq"`
	Received  time.Time       `json:"received"`
	rawID     json.RawMessage
	gen       int64
}

type event struct {
	seq   int64
	frame []byte
}

type profileProc struct {
	profileID string
	gen       int64
	cmd       *exec.Cmd
	stdin     io.WriteCloser
	writeMu   sync.Mutex
	exited    chan struct{}

	mu         sync.Mutex
	nextID     int64
	calls      map[int64]chan rpcResult
	initInfo   json.RawMessage
	started    time.Time
	stderrLogs []string
}

func (p *profileProc) appendStderr(line string) {
	line = strings.TrimSpace(line)
	if line == "" {
		return
	}
	p.mu.Lock()
	p.stderrLogs = append(p.stderrLogs, line)
	if len(p.stderrLogs) > 20 {
		p.stderrLogs = p.stderrLogs[len(p.stderrLogs)-20:]
	}
	p.mu.Unlock()
}

func (p *profileProc) getStderr() []string {
	p.mu.Lock()
	defer p.mu.Unlock()
	return append([]string(nil), p.stderrLogs...)
}

func (p *profileProc) alive() bool {
	select {
	case <-p.exited:
		return false
	default:
		return true
	}
}

// ProbeResult summarizes the result of testing an ACP agent's initialize handshake.
type ProbeResult struct {
	Success         bool            `json:"success"`
	Binary          string          `json:"binary,omitempty"`
	ProtocolVersion int             `json:"protocol_version,omitempty"`
	InitInfo        json.RawMessage `json:"init_info,omitempty"`
	Error           string          `json:"error,omitempty"`
	Logs            []string        `json:"logs,omitempty"`
}

// Manager coordinates multiple ACP agent profiles, stdio child processes, pending permissions, and WS subscribers.
type Manager struct {
	HomeDir      string
	WorkspaceDir string
	Profiles     *ProfileStore
	Sessions     *SessionStore

	mu        sync.Mutex
	procs     map[string]*profileProc
	starting  map[string]chan struct{}
	startErrs map[string]error
	gen       int64
	logs      []string

	evMu       sync.Mutex
	events     []event
	evBytes    int
	nextSeq    int64
	subs       map[*subscriber]struct{}
	pending    map[string]*PendingRequest
	pendingIDs map[string]string
	reqCounter int64

	fs    *ClientFS
	terms *TerminalHost

	jobMu sync.Mutex
	job   *InstallJob
}

func NewManager(homeDir, workspaceDir string) *Manager {
	roots := []string{}
	for _, r := range []string{homeDir, workspaceDir, termuxPrefix(homeDir), "/sdcard", "/storage"} {
		if strings.TrimSpace(r) != "" {
			roots = append(roots, r)
		}
	}
	return &Manager{
		HomeDir:      homeDir,
		WorkspaceDir: workspaceDir,
		Profiles:     NewProfileStore(homeDir),
		Sessions:     NewSessionStore(homeDir),
		procs:        make(map[string]*profileProc),
		starting:     make(map[string]chan struct{}),
		startErrs:    make(map[string]error),
		subs:         make(map[*subscriber]struct{}),
		pending:      make(map[string]*PendingRequest),
		pendingIDs:   make(map[string]string),
		fs:           &ClientFS{AllowedRoots: roots},
		terms:        NewTerminalHost(homeDir, workspaceDir),
	}
}

func (m *Manager) addLog(line string) {
	line = strings.TrimSpace(line)
	if line == "" {
		return
	}
	m.mu.Lock()
	defer m.mu.Unlock()
	m.logs = append(m.logs, line)
	if len(m.logs) > 250 {
		m.logs = m.logs[len(m.logs)-250:]
	}
}

func (m *Manager) recentLogs(n int) []string {
	m.mu.Lock()
	defer m.mu.Unlock()
	if len(m.logs) <= n {
		return append([]string(nil), m.logs...)
	}
	return append([]string(nil), m.logs[len(m.logs)-n:]...)
}

func (m *Manager) RunningProfiles() map[string]json.RawMessage {
	m.mu.Lock()
	defer m.mu.Unlock()
	out := make(map[string]json.RawMessage)
	for id, p := range m.procs {
		if p != nil && p.alive() && m.starting[id] == nil {
			out[id] = p.initInfo
		}
	}
	return out
}

// glibcInterp reports whether bin is a dynamically-linked ELF executable requiring ld-linux.
func glibcInterp(bin string) bool {
	f, err := elf.Open(bin)
	if err != nil {
		return false
	}
	defer f.Close()
	for _, p := range f.Progs {
		if p.Type == elf.PT_INTERP {
			buf := make([]byte, p.Filesz)
			if _, err := p.ReadAt(buf, 0); err == nil {
				return strings.Contains(string(buf), "ld-linux")
			}
		}
	}
	return false
}

func buildChildEnv(homeDir string, extraEnv map[string]string, stripPreload bool, ldAudit string) []string {
	prefix := termuxPrefix(homeDir)
	env := make([]string, 0, len(os.Environ())+len(extraEnv)+4)
	hasTmp := false
	pathVal := ""
	for _, e := range os.Environ() {
		if stripPreload && prefix != "" && strings.HasPrefix(e, "LD_PRELOAD=") {
			continue
		}
		if ldAudit != "" && strings.HasPrefix(e, "LD_AUDIT=") {
			continue
		}
		if strings.HasPrefix(e, "TMPDIR=") && len(e) > len("TMPDIR=") {
			hasTmp = true
		}
		if strings.HasPrefix(e, "PATH=") {
			pathVal = strings.TrimPrefix(e, "PATH=")
			continue
		}
		env = append(env, e)
	}
	for k, v := range extraEnv {
		if strings.TrimSpace(k) == "" {
			continue
		}
		if k == "PATH" {
			pathVal = v + string(os.PathListSeparator) + pathVal
			continue
		}
		env = append(env, k+"="+v)
	}
	extraPaths := []string{}
	if homeDir != "" {
		extraPaths = append(extraPaths,
			filepath.Join(homeDir, ".opencode", "bin"),
			filepath.Join(homeDir, ".local", "bin"),
			filepath.Join(homeDir, ".npm-global", "bin"),
			filepath.Join(homeDir, ".cargo", "bin"),
			filepath.Join(homeDir, ".bun", "bin"),
		)
	}
	if prefix != "" {
		extraPaths = append(extraPaths, filepath.Join(prefix, "bin"))
		if !hasTmp {
			env = append(env, "TMPDIR="+filepath.Join(prefix, "tmp"))
		}
	}
	if len(extraPaths) > 0 || pathVal != "" {
		merged := pathVal
		for i := len(extraPaths) - 1; i >= 0; i-- {
			p := extraPaths[i]
			if p != "" && !strings.Contains(merged, p) {
				if merged != "" {
					merged = p + string(os.PathListSeparator) + merged
				} else {
					merged = p
				}
			}
		}
		env = append(env, "PATH="+merged)
	}
	if ldAudit != "" {
		env = append(env, "LD_AUDIT="+ldAudit)
	}
	return env
}

func (m *Manager) buildCommand(ctx context.Context, prof AgentProfile) (*exec.Cmd, string, error) {
	bin := ResolveProfileExecutable(prof, m.HomeDir)
	if bin == "" {
		return nil, "", fmt.Errorf("ACP executable %q not found on PATH", prof.Command)
	}
	var cmd *exec.Cmd
	stripPreload := false
	ldAudit := ""
	prefix := termuxPrefix(m.HomeDir)
	if prefix != "" && glibcInterp(bin) {
		lib := filepath.Join(prefix, "glibc", "lib")
		loader := filepath.Join(lib, "ld-linux-aarch64.so.1")
		if runtime.GOARCH == "amd64" {
			loader = filepath.Join(lib, "ld-linux-x86-64.so.2")
			shim := filepath.Join(lib, "libantigem_sigsys.so")
			if _, err := os.Stat(shim); err != nil {
				return nil, bin, fmt.Errorf("%s needs the bundled x86_64 glibc shim (%s): reopen Intelli to restore it", prof.Name, shim)
			}
			ldAudit = shim
		}
		if _, err := os.Stat(loader); err != nil {
			return nil, bin, fmt.Errorf("%s needs glibc, but the bundled runtime is missing (%s): reopen Intelli to restore it", prof.Name, loader)
		}
		stripPreload = true
		cmd = exec.CommandContext(ctx, loader, append([]string{"--library-path", lib, bin}, prof.Args...)...)
	} else {
		cmd = exec.CommandContext(ctx, bin, prof.Args...)
	}
	dir := m.WorkspaceDir
	if fi, err := os.Stat(dir); dir == "" || err != nil || !fi.IsDir() {
		dir = m.HomeDir
	}
	cmd.Dir = dir
	cmd.SysProcAttr = &syscall.SysProcAttr{Setpgid: true}
	cmd.Env = buildChildEnv(m.HomeDir, prof.Env, stripPreload, ldAudit)
	return cmd, bin, nil
}

// Ensure starts the child process for [profileID] if needed and waits for ACP initialize completion.
func (m *Manager) Ensure(ctx context.Context, profileID string) (*profileProc, error) {
	prof, ok := m.Profiles.Get(profileID)
	if !ok {
		return nil, fmt.Errorf("unknown ACP profile %q", profileID)
	}
	for {
		m.mu.Lock()
		if wait := m.starting[profileID]; wait != nil {
			m.mu.Unlock()
			select {
			case <-wait:
			case <-ctx.Done():
				return nil, ctx.Err()
			}
			m.mu.Lock()
			p, err := m.procs[profileID], m.startErrs[profileID]
			m.mu.Unlock()
			if p != nil && p.alive() {
				return p, nil
			}
			if err != nil {
				return nil, err
			}
			continue
		}
		if p := m.procs[profileID]; p != nil && p.alive() {
			m.mu.Unlock()
			return p, nil
		}
		done := make(chan struct{})
		m.starting[profileID] = done
		m.mu.Unlock()

		p, err := m.startProfile(prof)

		m.mu.Lock()
		m.startErrs[profileID] = err
		delete(m.starting, profileID)
		m.mu.Unlock()
		close(done)
		if err != nil {
			return nil, err
		}
		m.broadcastState("spawned", profileID, "")
		return p, nil
	}
}

func (m *Manager) failPendingCalls(p *profileProc, err error) {
	p.mu.Lock()
	calls := p.calls
	p.calls = map[int64]chan rpcResult{}
	p.mu.Unlock()
	for _, ch := range calls {
		ch <- rpcResult{err: err}
	}
}

func (m *Manager) startProcessIO(p *profileProc, stdout, stderr io.ReadCloser, emitEvents bool, onDone func()) {
	stderrDone := make(chan struct{})
	go func() {
		defer close(stderrDone)
		sc := bufio.NewScanner(stderr)
		sc.Buffer(make([]byte, 64<<10), 1<<20)
		for sc.Scan() {
			line := sc.Text()
			p.appendStderr(line)
			if emitEvents {
				m.addLog("[" + p.profileID + "] " + line)
			}
		}
	}()
	readerDone := make(chan struct{})
	go func() {
		defer close(readerDone)
		m.readLoop(p, stdout, emitEvents)
	}()
	go func() {
		<-readerDone
		<-stderrDone
		_ = p.cmd.Wait()
		m.failPendingCalls(p, fmt.Errorf("ACP process %q exited", p.profileID))
		close(p.exited)
		if onDone != nil {
			onDone()
		}
	}()
}

func (m *Manager) startProfile(prof AgentProfile) (*profileProc, error) {
	cmd, _, err := m.buildCommand(context.Background(), prof)
	if err != nil {
		return nil, err
	}
	stdin, err := cmd.StdinPipe()
	if err != nil {
		return nil, err
	}
	stdout, err := cmd.StdoutPipe()
	if err != nil {
		return nil, err
	}
	stderr, err := cmd.StderrPipe()
	if err != nil {
		return nil, err
	}
	if err := cmd.Start(); err != nil {
		return nil, fmt.Errorf("starting %s: %w", prof.Name, err)
	}

	m.mu.Lock()
	m.gen++
	p := &profileProc{
		profileID: prof.ID,
		gen:       m.gen,
		cmd:       cmd,
		stdin:     stdin,
		exited:    make(chan struct{}),
		calls:     make(map[int64]chan rpcResult),
		started:   time.Now(),
	}
	m.procs[prof.ID] = p
	m.mu.Unlock()

	m.startProcessIO(p, stdout, stderr, true, func() { m.onExit(p) })

	ctx, cancel := context.WithTimeout(context.Background(), startTimeout)
	defer cancel()
	initInfo, err := m.handshake(ctx, p)
	if err != nil {
		m.stopProcess(p)
		if logs := p.getStderr(); len(logs) > 0 {
			return nil, fmt.Errorf("%s initialize failed: %v (%s)", prof.Name, err, strings.Join(logs, " | "))
		}
		return nil, fmt.Errorf("%s initialize failed: %w", prof.Name, err)
	}
	p.mu.Lock()
	p.initInfo = initInfo
	p.mu.Unlock()
	return p, nil
}

// handshake negotiates ACP v2 and cleanly falls back to ACP v1 for v1-only agents.
func (m *Manager) handshake(ctx context.Context, p *profileProc) (json.RawMessage, error) {
	makePayload := func(ver int) map[string]interface{} {
		return map[string]interface{}{
			"protocolVersion": ver,
			"clientInfo": map[string]interface{}{
				"name":    clientName,
				"title":   clientTitle,
				"version": clientVersion,
			},
			"clientCapabilities": map[string]interface{}{
				"fs": map[string]interface{}{
					"readTextFile":  true,
					"writeTextFile": true,
				},
				"terminal": true,
				"session": map[string]interface{}{
					"notices":    map[string]interface{}{},
					"compaction": map[string]interface{}{},
				},
			},
		}
	}
	res, err := m.call(ctx, p, "initialize", makePayload(2))
	if err == nil {
		return res, nil
	}
	// If v2 handshake was refused cleanly (not timed out / exited), fall back to v1 cleanly.
	if ctx.Err() == nil && p.alive() {
		res1, err1 := m.call(ctx, p, "initialize", makePayload(1))
		if err1 == nil {
			return res1, nil
		}
		if ctx.Err() == nil {
			err = err1
		}
	}
	return nil, err
}

// Probe spawns [prof] temporarily, runs ACP initialize, captures capabilities/authMethods, and terminates it.
func (m *Manager) Probe(ctx context.Context, prof AgentProfile) ProbeResult {
	cmd, bin, err := m.buildCommand(ctx, prof)
	if err != nil {
		return ProbeResult{Success: false, Error: err.Error()}
	}
	stdin, err := cmd.StdinPipe()
	if err != nil {
		return ProbeResult{Success: false, Binary: bin, Error: err.Error()}
	}
	stdout, err := cmd.StdoutPipe()
	if err != nil {
		return ProbeResult{Success: false, Binary: bin, Error: err.Error()}
	}
	stderr, err := cmd.StderrPipe()
	if err != nil {
		return ProbeResult{Success: false, Binary: bin, Error: err.Error()}
	}
	if err := cmd.Start(); err != nil {
		return ProbeResult{Success: false, Binary: bin, Error: err.Error()}
	}

	p := &profileProc{
		profileID: prof.ID,
		gen:       -1,
		cmd:       cmd,
		stdin:     stdin,
		exited:    make(chan struct{}),
		calls:     make(map[int64]chan rpcResult),
		started:   time.Now(),
	}
	m.startProcessIO(p, stdout, stderr, false, nil)

	hCtx, cancel := context.WithTimeout(ctx, probeTimeout)
	defer cancel()
	info, err := m.handshake(hCtx, p)
	// Stop child process before reading final stderr so logs are guaranteed flushed even on hang/exit.
	m.stopProcess(p)
	logsCopy := p.getStderr()
	if err != nil {
		errMsg := err.Error()
		if len(logsCopy) > 0 && !strings.Contains(errMsg, logsCopy[0]) {
			errMsg = fmt.Sprintf("%s (%s)", errMsg, strings.Join(logsCopy, " | "))
		}
		return ProbeResult{Success: false, Binary: bin, Error: errMsg, Logs: logsCopy}
	}
	var head struct {
		ProtocolVersion int `json:"protocolVersion"`
	}
	_ = json.Unmarshal(info, &head)
	return ProbeResult{
		Success:         true,
		Binary:          bin,
		ProtocolVersion: head.ProtocolVersion,
		InitInfo:        info,
		Logs:            logsCopy,
	}
}

func (m *Manager) onExit(p *profileProc) {
	m.failPendingCalls(p, fmt.Errorf("ACP process %q exited", p.profileID))

	m.mu.Lock()
	if m.procs[p.profileID] == p {
		delete(m.procs, p.profileID)
	}
	m.mu.Unlock()

	m.evMu.Lock()
	for k, r := range m.pending {
		if r.gen == p.gen {
			delete(m.pending, k)
		}
	}
	prefix := fmt.Sprintf("%d:", p.gen)
	for k := range m.pendingIDs {
		if strings.HasPrefix(k, prefix) {
			delete(m.pendingIDs, k)
		}
	}
	m.evMu.Unlock()

	errText := ""
	if code := p.cmd.ProcessState; code != nil && !code.Success() {
		errText = code.String()
	}
	m.broadcastState("exited", p.profileID, errText)
}

func (m *Manager) stopProcess(p *profileProc) {
	if p == nil || p.cmd == nil || p.cmd.Process == nil {
		return
	}
	_ = p.stdin.Close()
	select {
	case <-p.exited:
		return
	case <-time.After(1200 * time.Millisecond):
	}
	pgid := p.cmd.Process.Pid
	_ = syscall.Kill(-pgid, syscall.SIGTERM)
	select {
	case <-p.exited:
	case <-time.After(2500 * time.Millisecond):
		_ = syscall.Kill(-pgid, syscall.SIGKILL)
		<-p.exited
	}
}

func (m *Manager) StopProfile(profileID string) {
	m.mu.Lock()
	p := m.procs[profileID]
	delete(m.startErrs, profileID)
	m.mu.Unlock()
	m.stopProcess(p)
}

func (m *Manager) StopAll() {
	m.mu.Lock()
	list := make([]*profileProc, 0, len(m.procs))
	for _, p := range m.procs {
		list = append(list, p)
	}
	m.mu.Unlock()
	for _, p := range list {
		m.stopProcess(p)
	}
	if m.terms != nil {
		m.terms.StopAll()
	}
}

// --- JSON-RPC Transport ------------------------------------------------------------------------

func (m *Manager) write(p *profileProc, v interface{}) error {
	b, err := json.Marshal(v)
	if err != nil {
		return err
	}
	p.writeMu.Lock()
	defer p.writeMu.Unlock()
	if !p.alive() {
		return fmt.Errorf("ACP agent %q is not running", p.profileID)
	}
	_, err = p.stdin.Write(append(b, '\n'))
	return err
}

func (m *Manager) call(ctx context.Context, p *profileProc, method string, params interface{}) (json.RawMessage, error) {
	ch := make(chan rpcResult, 1)
	p.mu.Lock()
	p.nextID++
	id := p.nextID
	p.calls[id] = ch
	p.mu.Unlock()
	defer func() {
		p.mu.Lock()
		delete(p.calls, id)
		p.mu.Unlock()
	}()
	msg := map[string]interface{}{
		"jsonrpc": "2.0",
		"id":      id,
		"method":  method,
	}
	if params != nil {
		msg["params"] = params
	}
	if err := m.write(p, msg); err != nil {
		return nil, err
	}
	select {
	case r := <-ch:
		return r.result, r.err
	case <-ctx.Done():
		return nil, ctx.Err()
	}
}

func (m *Manager) notify(p *profileProc, method string, params interface{}) error {
	msg := map[string]interface{}{
		"jsonrpc": "2.0",
		"method":  method,
	}
	if params != nil {
		msg["params"] = params
	}
	return m.write(p, msg)
}

// Call sends an ACP RPC request (e.g. `session/new`, `session/prompt`, `session/set_model`, `session/load`) to [profileID].
func (m *Manager) Call(ctx context.Context, profileID, method string, params json.RawMessage) (json.RawMessage, error) {
	if method == "initialize" {
		return nil, errors.New("initialize is managed automatically by the bridge")
	}
	p, err := m.Ensure(ctx, profileID)
	if err != nil {
		return nil, err
	}
	if method == "session/cancel" {
		var prm interface{}
		if len(params) > 0 && string(params) != "null" {
			prm = params
		}
		if err := m.notify(p, method, prm); err == nil {
			return json.RawMessage(`{}`), nil
		}
		// Some agents also accept session/cancel as request; fall through only on failure.
	}
	var prm interface{}
	if len(params) > 0 && string(params) != "null" {
		prm = params
	}
	return m.call(ctx, p, method, prm)
}

func (m *Manager) readLoop(p *profileProc, r io.Reader, emitEvents bool) {
	rd := bufio.NewReaderSize(r, 1<<20)
	for {
		line, err := rd.ReadBytes('\n')
		if len(line) > 0 {
			m.handleLine(p, line, emitEvents)
		}
		if err != nil {
			return
		}
	}
}

func (m *Manager) handleLine(p *profileProc, line []byte, emitEvents bool) {
	line = []byte(strings.TrimSpace(string(line)))
	if len(line) == 0 {
		return
	}
	var msg wireMessage
	if err := json.Unmarshal(line, &msg); err != nil {
		m.addLog("[" + p.profileID + "] non-JSON: " + truncate(string(line), 260))
		return
	}
	hasID := len(msg.ID) > 0 && string(msg.ID) != "null"
	switch {
	case msg.Method != "" && hasID:
		if emitEvents {
			go m.handleAgentRequest(p, msg, line)
		} else {
			_ = m.writeRPCError(p, msg.ID, -32601, "probing only")
		}
	case msg.Method != "":
		if emitEvents {
			m.onNotification(p, line)
		}
	case hasID:
		var id int64
		if json.Unmarshal(msg.ID, &id) != nil {
			return
		}
		p.mu.Lock()
		ch := p.calls[id]
		p.mu.Unlock()
		if ch == nil {
			return
		}
		if msg.Error != nil {
			ch <- rpcResult{err: msg.Error}
		} else {
			ch <- rpcResult{result: msg.Result}
		}
	}
}

func sessionIDOf(params json.RawMessage) string {
	var head struct {
		SessionID string `json:"sessionId"`
	}
	if json.Unmarshal(params, &head) == nil {
		return head.SessionID
	}
	return ""
}

func (m *Manager) writeRPCResult(p *profileProc, rawID json.RawMessage, result interface{}) error {
	return m.write(p, map[string]interface{}{
		"jsonrpc": "2.0",
		"id":      rawID,
		"result":  result,
	})
}

func (m *Manager) writeRPCError(p *profileProc, rawID json.RawMessage, code int, message string) error {
	return m.write(p, map[string]interface{}{
		"jsonrpc": "2.0",
		"id":      rawID,
		"error": map[string]interface{}{
			"code":    code,
			"message": message,
		},
	})
}

func (m *Manager) handleAgentRequest(p *profileProc, msg wireMessage, line []byte) {
	switch msg.Method {
	case "fs/read_text_file":
		var req struct {
			Path  string `json:"path"`
			Line  *int   `json:"line"`
			Limit *int   `json:"limit"`
		}
		if err := json.Unmarshal(msg.Params, &req); err != nil {
			_ = m.writeRPCError(p, msg.ID, -32602, err.Error())
			return
		}
		content, err := m.fs.ReadTextFile(req.Path, req.Line, req.Limit)
		if err != nil {
			_ = m.writeRPCError(p, msg.ID, -32000, err.Error())
			return
		}
		_ = m.writeRPCResult(p, msg.ID, map[string]interface{}{"content": content})

	case "fs/write_text_file":
		var req struct {
			Path    string `json:"path"`
			Content string `json:"content"`
		}
		if err := json.Unmarshal(msg.Params, &req); err != nil {
			_ = m.writeRPCError(p, msg.ID, -32602, err.Error())
			return
		}
		if err := m.fs.WriteTextFile(req.Path, req.Content); err != nil {
			_ = m.writeRPCError(p, msg.ID, -32000, err.Error())
			return
		}
		_ = m.writeRPCResult(p, msg.ID, map[string]interface{}{})

	case "terminal/create":
		var req struct {
			Command         string   `json:"command"`
			Args            []string `json:"args"`
			Cwd             string   `json:"cwd"`
			OutputByteLimit int      `json:"outputByteLimit"`
			Env             []struct {
				Name  string `json:"name"`
				Value string `json:"value"`
			} `json:"env"`
		}
		if err := json.Unmarshal(msg.Params, &req); err != nil {
			_ = m.writeRPCError(p, msg.ID, -32602, err.Error())
			return
		}
		envMap := make(map[string]string, len(req.Env))
		for _, e := range req.Env {
			if e.Name != "" {
				envMap[e.Name] = e.Value
			}
		}
		id, err := m.terms.Create(req.Command, req.Args, envMap, req.Cwd, req.OutputByteLimit)
		if err != nil {
			_ = m.writeRPCError(p, msg.ID, -32000, err.Error())
			return
		}
		_ = m.writeRPCResult(p, msg.ID, map[string]interface{}{"terminalId": id})

	case "terminal/output":
		var req struct {
			TerminalID string `json:"terminalId"`
		}
		_ = json.Unmarshal(msg.Params, &req)
		out, truncated, exited, code, err := m.terms.Output(req.TerminalID)
		if err != nil {
			_ = m.writeRPCError(p, msg.ID, -32000, err.Error())
			return
		}
		res := map[string]interface{}{"output": out, "truncated": truncated}
		if exited {
			exitObj := map[string]interface{}{}
			if code != nil {
				exitObj["exitCode"] = *code
			}
			res["exitStatus"] = exitObj
		}
		_ = m.writeRPCResult(p, msg.ID, res)

	case "terminal/wait_for_exit":
		var req struct {
			TerminalID string `json:"terminalId"`
		}
		_ = json.Unmarshal(msg.Params, &req)
		ctx, cancel := context.WithTimeout(context.Background(), 10*time.Minute)
		defer cancel()
		code, err := m.terms.WaitForExit(ctx, req.TerminalID)
		if err != nil {
			_ = m.writeRPCError(p, msg.ID, -32000, err.Error())
			return
		}
		res := map[string]interface{}{}
		if code != nil {
			res["exitCode"] = *code
		}
		_ = m.writeRPCResult(p, msg.ID, res)

	case "terminal/kill":
		var req struct {
			TerminalID string `json:"terminalId"`
		}
		_ = json.Unmarshal(msg.Params, &req)
		if err := m.terms.Kill(req.TerminalID); err != nil {
			_ = m.writeRPCError(p, msg.ID, -32000, err.Error())
			return
		}
		_ = m.writeRPCResult(p, msg.ID, map[string]interface{}{})

	case "terminal/release":
		var req struct {
			TerminalID string `json:"terminalId"`
		}
		_ = json.Unmarshal(msg.Params, &req)
		m.terms.Release(req.TerminalID)
		_ = m.writeRPCResult(p, msg.ID, map[string]interface{}{})

	default:
		if !appHandledRequests[msg.Method] {
			_ = m.writeRPCError(p, msg.ID, -32601, "unsupported ACP client method: "+msg.Method)
			return
		}
		sid := sessionIDOf(msg.Params)
		m.evMu.Lock()
		m.reqCounter++
		key := fmt.Sprintf("r%d", m.reqCounter)
		req := &PendingRequest{
			Key:       key,
			ProfileID: p.profileID,
			SessionID: sid,
			Method:    msg.Method,
			Params:    msg.Params,
			Received:  time.Now(),
			rawID:     msg.ID,
			gen:       p.gen,
		}
		m.pending[key] = req
		m.pendingIDs[fmt.Sprintf("%d:%s", p.gen, string(msg.ID))] = key
		req.Seq = m.appendLocked(p.profileID, line, key)
		m.evMu.Unlock()
	}
}

func (m *Manager) onNotification(p *profileProc, line []byte) {
	m.evMu.Lock()
	defer m.evMu.Unlock()
	m.appendLocked(p.profileID, line, "")
}

// Reply sends the app's answer back to an awaiting permission or elicitation request.
func (m *Manager) Reply(key string, result json.RawMessage, rpcErr *RPCError) error {
	m.evMu.Lock()
	req := m.pending[key]
	if req != nil {
		delete(m.pending, key)
		delete(m.pendingIDs, fmt.Sprintf("%d:%s", req.gen, string(req.rawID)))
	}
	m.evMu.Unlock()
	if req == nil {
		return errors.New("pending ACP request no longer waiting")
	}

	m.mu.Lock()
	p := m.procs[req.ProfileID]
	m.mu.Unlock()
	if p == nil || p.gen != req.gen || !p.alive() {
		return errors.New("ACP process restarted before reply")
	}

	var err error
	if rpcErr != nil {
		err = m.write(p, map[string]interface{}{"jsonrpc": "2.0", "id": req.rawID, "error": rpcErr})
	} else {
		var r interface{} = map[string]interface{}{}
		if len(result) > 0 && string(result) != "null" {
			r = result
		}
		err = m.write(p, map[string]interface{}{"jsonrpc": "2.0", "id": req.rawID, "result": r})
	}
	if err == nil {
		m.broadcastState("replied", req.ProfileID, "")
	}
	return err
}

func (m *Manager) PendingRequests() []*PendingRequest {
	m.evMu.Lock()
	defer m.evMu.Unlock()
	return m.pendingLocked()
}

func (m *Manager) pendingLocked() []*PendingRequest {
	out := make([]*PendingRequest, 0, len(m.pending))
	for _, r := range m.pending {
		out = append(out, r)
	}
	return out
}

func truncate(s string, max int) string {
	if len(s) <= max {
		return s
	}
	return s[:max] + "…"
}
