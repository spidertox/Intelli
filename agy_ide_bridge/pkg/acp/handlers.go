package acp

import (
	"context"
	"encoding/json"
	"net/http"
	"strconv"
	"strings"
	"sync"
	"time"

	"github.com/gorilla/websocket"
)

var upgrader = websocket.Upgrader{
	CheckOrigin:     func(r *http.Request) bool { return true },
	ReadBufferSize:  64 << 10,
	WriteBufferSize: 64 << 10,
}

type subscriber struct {
	conn *websocket.Conn
	ch   chan []byte
	done chan struct{}
	once sync.Once
}

func (s *subscriber) send(b []byte) {
	select {
	case s.ch <- b:
	case <-s.done:
	default:
	}
}

func (s *subscriber) close() {
	s.once.Do(func() {
		close(s.done)
		_ = s.conn.Close()
	})
}

func (s *subscriber) writeLoop() {
	ping := time.NewTicker(25 * time.Second)
	defer func() {
		ping.Stop()
		s.close()
	}()
	for {
		select {
		case msg := <-s.ch:
			if err := s.conn.WriteMessage(websocket.TextMessage, msg); err != nil {
				return
			}
		case <-ping.C:
			if err := s.conn.WriteControl(websocket.PingMessage, nil, time.Now().Add(5*time.Second)); err != nil {
				return
			}
		case <-s.done:
			return
		}
	}
}

// ServeHTTP serves /api/acp/*.
func (m *Manager) ServeHTTP(w http.ResponseWriter, r *http.Request) {
	path := strings.TrimPrefix(r.URL.Path, "/api/acp")
	switch {
	case path == "/ws":
		m.serveWS(w, r)
	case path == "/status" && r.Method == http.MethodGet:
		m.handleStatus(w)
	case path == "/profiles" && r.Method == http.MethodGet:
		writeJSON(w, http.StatusOK, map[string]interface{}{"success": true, "profiles": m.Profiles.List()})
	case path == "/profiles" && r.Method == http.MethodPost:
		var prof AgentProfile
		if err := json.NewDecoder(http.MaxBytesReader(w, r.Body, 1<<20)).Decode(&prof); err != nil {
			writeJSON(w, http.StatusBadRequest, map[string]interface{}{"success": false, "error": err.Error()})
			return
		}
		saved, err := m.Profiles.Upsert(prof)
		if err != nil {
			writeJSON(w, http.StatusBadRequest, map[string]interface{}{"success": false, "error": err.Error()})
			return
		}
		m.StopProfile(saved.ID)
		writeJSON(w, http.StatusOK, map[string]interface{}{"success": true, "profile": saved, "profiles": m.Profiles.List()})
	case strings.HasPrefix(path, "/profiles/") && r.Method == http.MethodDelete:
		id := strings.TrimPrefix(path, "/profiles/")
		m.StopProfile(id)
		_ = m.Profiles.Delete(id)
		writeJSON(w, http.StatusOK, map[string]interface{}{"success": true, "profiles": m.Profiles.List()})
	case path == "/registry" && r.Method == http.MethodGet:
		q := r.URL.Query().Get("q")
		ctx, cancel := context.WithTimeout(r.Context(), 15*time.Second)
		defer cancel()
		items, err := FetchRegistryAgents(ctx, m.HomeDir, q)
		if err != nil {
			writeJSON(w, http.StatusOK, map[string]interface{}{"success": false, "error": err.Error(), "agents": []RegistryAgent{}})
			return
		}
		writeJSON(w, http.StatusOK, map[string]interface{}{"success": true, "agents": items})
	case path == "/install/job" && r.Method == http.MethodGet:
		writeJSON(w, http.StatusOK, map[string]interface{}{"success": true, "job": m.InstallJobSnapshot()})
	case path == "/install" && r.Method == http.MethodPost:
		var prof AgentProfile
		if err := json.NewDecoder(http.MaxBytesReader(w, r.Body, 1<<20)).Decode(&prof); err != nil {
			writeJSON(w, http.StatusBadRequest, map[string]interface{}{"success": false, "error": err.Error()})
			return
		}
		snap, err := m.StartInstall(prof)
		if err != nil {
			writeJSON(w, http.StatusOK, map[string]interface{}{"success": false, "error": err.Error()})
			return
		}
		writeJSON(w, http.StatusOK, map[string]interface{}{"success": true, "job": snap})
	case path == "/probe" && r.Method == http.MethodPost:
		var req struct {
			ProfileID   string            `json:"profile_id"`
			Command     string            `json:"command"`
			Args        []string          `json:"args"`
			Env         map[string]string `json:"env"`
			ArchiveCmd  string            `json:"archive_cmd"`
		}
		if err := json.NewDecoder(http.MaxBytesReader(w, r.Body, 1<<20)).Decode(&req); err != nil {
			writeJSON(w, http.StatusBadRequest, map[string]interface{}{"success": false, "error": err.Error()})
			return
		}
		var prof AgentProfile
		if req.ProfileID != "" && req.Command == "" {
			var ok bool
			prof, ok = m.Profiles.Get(req.ProfileID)
			if !ok {
				writeJSON(w, http.StatusNotFound, map[string]interface{}{"success": false, "error": "unknown ACP profile"})
				return
			}
		} else {
			id := req.ProfileID
			if id == "" {
				id = "probe"
			}
			prof = AgentProfile{ID: id, Name: req.Command, Command: req.Command, Args: req.Args, Env: req.Env, ArchiveCmd: req.ArchiveCmd}
		}
		res := m.Probe(r.Context(), prof)
		writeJSON(w, http.StatusOK, res)
	case path == "/start" && r.Method == http.MethodPost:
		var body struct {
			ProfileID string `json:"profile_id"`
		}
		_ = json.NewDecoder(http.MaxBytesReader(w, r.Body, 1<<20)).Decode(&body)
		if body.ProfileID == "" {
			writeJSON(w, http.StatusBadRequest, map[string]interface{}{"success": false, "error": "profile_id required"})
			return
		}
		p, err := m.Ensure(r.Context(), body.ProfileID)
		if err != nil {
			writeJSON(w, http.StatusOK, map[string]interface{}{"success": false, "error": err.Error()})
			return
		}
		writeJSON(w, http.StatusOK, map[string]interface{}{"success": true, "init_info": p.initInfo})
	case path == "/restart" && r.Method == http.MethodPost:
		var body struct {
			ProfileID string `json:"profile_id"`
		}
		_ = json.NewDecoder(http.MaxBytesReader(w, r.Body, 1<<20)).Decode(&body)
		if body.ProfileID == "" {
			m.StopAll()
			writeJSON(w, http.StatusOK, map[string]interface{}{"success": true})
			return
		}
		m.StopProfile(body.ProfileID)
		p, err := m.Ensure(r.Context(), body.ProfileID)
		if err != nil {
			writeJSON(w, http.StatusOK, map[string]interface{}{"success": false, "error": err.Error()})
			return
		}
		writeJSON(w, http.StatusOK, map[string]interface{}{"success": true, "init_info": p.initInfo})
	case path == "/rpc" && r.Method == http.MethodPost:
		m.handleRPC(w, r)
	case path == "/requests" && r.Method == http.MethodGet:
		writeJSON(w, http.StatusOK, map[string]interface{}{"success": true, "requests": m.PendingRequests()})
	case strings.HasPrefix(path, "/requests/") && strings.HasSuffix(path, "/reply") && r.Method == http.MethodPost:
		key := strings.TrimSuffix(strings.TrimPrefix(path, "/requests/"), "/reply")
		var body struct {
			Result json.RawMessage `json:"result"`
			Error  *RPCError       `json:"error"`
		}
		if err := json.NewDecoder(http.MaxBytesReader(w, r.Body, 4<<20)).Decode(&body); err != nil {
			writeJSON(w, http.StatusBadRequest, map[string]interface{}{"success": false, "error": err.Error()})
			return
		}
		if err := m.Reply(key, body.Result, body.Error); err != nil {
			writeJSON(w, http.StatusOK, map[string]interface{}{"success": false, "error": err.Error()})
			return
		}
		writeJSON(w, http.StatusOK, map[string]interface{}{"success": true})
	case path == "/sessions" && r.Method == http.MethodGet:
		writeJSON(w, http.StatusOK, map[string]interface{}{"success": true, "sessions": m.Sessions.List()})
	case path == "/sessions" && r.Method == http.MethodPost:
		var rec SessionRecord
		if err := json.NewDecoder(http.MaxBytesReader(w, r.Body, 16<<20)).Decode(&rec); err != nil {
			writeJSON(w, http.StatusBadRequest, map[string]interface{}{"success": false, "error": err.Error()})
			return
		}
		if err := m.Sessions.Upsert(rec); err != nil {
			writeJSON(w, http.StatusBadRequest, map[string]interface{}{"success": false, "error": err.Error()})
			return
		}
		writeJSON(w, http.StatusOK, map[string]interface{}{"success": true})
	case strings.HasPrefix(path, "/sessions/") && r.Method == http.MethodGet:
		id := strings.TrimPrefix(path, "/sessions/")
		rec, ok := m.Sessions.Get(id)
		if !ok {
			writeJSON(w, http.StatusNotFound, map[string]interface{}{"success": false, "error": "session not found"})
			return
		}
		writeJSON(w, http.StatusOK, map[string]interface{}{"success": true, "session": rec})
	case strings.HasPrefix(path, "/sessions/") && strings.HasSuffix(path, "/rename") && r.Method == http.MethodPost:
		id := strings.TrimSuffix(strings.TrimPrefix(path, "/sessions/"), "/rename")
		var body struct {
			Title string `json:"title"`
		}
		_ = json.NewDecoder(http.MaxBytesReader(w, r.Body, 64<<10)).Decode(&body)
		if err := m.Sessions.Rename(id, body.Title); err != nil {
			writeJSON(w, http.StatusNotFound, map[string]interface{}{"success": false, "error": err.Error()})
			return
		}
		writeJSON(w, http.StatusOK, map[string]interface{}{"success": true})
	case strings.HasPrefix(path, "/sessions/") && strings.HasSuffix(path, "/archive") && r.Method == http.MethodPost:
		id := strings.TrimSuffix(strings.TrimPrefix(path, "/sessions/"), "/archive")
		var body struct {
			Archived bool `json:"archived"`
		}
		_ = json.NewDecoder(http.MaxBytesReader(w, r.Body, 64<<10)).Decode(&body)
		if err := m.Sessions.SetArchived(id, body.Archived); err != nil {
			writeJSON(w, http.StatusNotFound, map[string]interface{}{"success": false, "error": err.Error()})
			return
		}
		writeJSON(w, http.StatusOK, map[string]interface{}{"success": true})
	case strings.HasPrefix(path, "/sessions/") && (r.Method == http.MethodDelete || strings.HasSuffix(path, "/delete") && r.Method == http.MethodPost):
		id := strings.TrimSuffix(strings.TrimPrefix(path, "/sessions/"), "/delete")
		_ = m.Sessions.Delete(id)
		writeJSON(w, http.StatusOK, map[string]interface{}{"success": true})
	default:
		writeJSON(w, http.StatusNotFound, map[string]interface{}{"success": false, "error": "unknown acp endpoint"})
	}
}

func (m *Manager) handleStatus(w http.ResponseWriter) {
	profiles := m.Profiles.List()
	running := m.RunningProfiles()
	installedCount := 0
	for _, p := range profiles {
		if p.Installed && p.Enabled {
			installedCount++
		}
	}
	writeJSON(w, http.StatusOK, map[string]interface{}{
		"success":          true,
		"installed":        installedCount > 0,
		"installed_count":  installedCount,
		"running":          len(running) > 0,
		"running_profiles": running,
		"profiles":         profiles,
		"logs":             m.recentLogs(20),
	})
}

func (m *Manager) handleRPC(w http.ResponseWriter, r *http.Request) {
	var body struct {
		ProfileID string          `json:"profile_id"`
		Method    string          `json:"method"`
		Params    json.RawMessage `json:"params"`
		TimeoutMs int             `json:"timeout_ms"`
	}
	if err := json.NewDecoder(http.MaxBytesReader(w, r.Body, 64<<20)).Decode(&body); err != nil || body.ProfileID == "" || body.Method == "" {
		writeJSON(w, http.StatusBadRequest, map[string]interface{}{"success": false, "error": `expected {"profile_id", "method", "params"}`})
		return
	}
	timeout := 3 * time.Minute
	if body.TimeoutMs > 0 {
		timeout = time.Duration(body.TimeoutMs) * time.Millisecond
		if timeout > 15*time.Minute {
			timeout = 15 * time.Minute
		}
	}
	ctx, cancel := context.WithTimeout(r.Context(), timeout)
	defer cancel()

	res, err := m.Call(ctx, body.ProfileID, body.Method, body.Params)
	if err != nil {
		out := map[string]interface{}{"success": false, "error": err.Error()}
		if re, ok := err.(*RPCError); ok {
			out["code"] = re.Code
		}
		writeJSON(w, http.StatusOK, out)
		return
	}
	writeJSON(w, http.StatusOK, map[string]interface{}{"success": true, "result": res})
}

func (m *Manager) appendLocked(profileID string, message json.RawMessage, requestKey string) int64 {
	m.nextSeq++
	seq := m.nextSeq
	frame, _ := json.Marshal(struct {
		Type       string          `json:"type"`
		Seq        int64           `json:"seq"`
		ProfileID  string          `json:"profile_id"`
		RequestKey string          `json:"request_key,omitempty"`
		Message    json.RawMessage `json:"message"`
	}{"bridge_line", seq, profileID, requestKey, message})

	m.events = append(m.events, event{seq: seq, frame: frame})
	m.evBytes += len(frame)
	drop := 0
	for len(m.events)-drop > maxBufferedEvents || m.evBytes > maxBufferedBytes {
		m.evBytes -= len(m.events[drop].frame)
		drop++
	}
	if drop > 0 {
		m.events = append([]event(nil), m.events[drop:]...)
	}
	for sub := range m.subs {
		sub.send(frame)
	}
	return seq
}

type BridgeState struct {
	RunningProfiles []string          `json:"running_profiles"`
	BufferStart     int64             `json:"buffer_start"`
	NextSeq         int64             `json:"next_seq"`
	Pending         []*PendingRequest `json:"pending"`
}

func (m *Manager) stateFrame(eventName, profileID, errText string) []byte {
	runningMap := m.RunningProfiles()
	runningIDs := make([]string, 0, len(runningMap))
	for id := range runningMap {
		if eventName == "exited" && id == profileID {
			continue
		}
		runningIDs = append(runningIDs, id)
	}
	m.evMu.Lock()
	st := BridgeState{RunningProfiles: runningIDs, NextSeq: m.nextSeq, Pending: m.pendingLocked()}
	st.BufferStart = m.nextSeq
	if len(m.events) > 0 {
		st.BufferStart = m.events[0].seq
	}
	m.evMu.Unlock()
	b, _ := json.Marshal(struct {
		Type      string      `json:"type"`
		Event     string      `json:"event"`
		ProfileID string      `json:"profile_id,omitempty"`
		State     BridgeState `json:"state"`
		Error     string      `json:"error,omitempty"`
	}{"bridge_state", eventName, profileID, st, errText})
	return b
}

func (m *Manager) broadcastState(eventName, profileID, errText string) {
	frame := m.stateFrame(eventName, profileID, errText)
	m.evMu.Lock()
	for sub := range m.subs {
		sub.send(frame)
	}
	m.evMu.Unlock()
}

func (m *Manager) serveWS(w http.ResponseWriter, r *http.Request) {
	since, err := strconv.ParseInt(r.URL.Query().Get("since"), 10, 64)
	if err != nil {
		since = -1
	}
	conn, err := upgrader.Upgrade(w, r, nil)
	if err != nil {
		return
	}
	_ = conn.UnderlyingConn().SetDeadline(time.Time{})
	conn.SetReadLimit(1 << 20)

	sub := &subscriber{conn: conn, ch: make(chan []byte, maxBufferedEvents+1024), done: make(chan struct{})}
	attached := m.stateFrame("attached", "", "")
	m.evMu.Lock()
	sub.send(attached)
	if since >= 0 {
		for _, ev := range m.events {
			if ev.seq >= since {
				sub.send(ev.frame)
			}
		}
	}
	m.subs[sub] = struct{}{}
	m.evMu.Unlock()

	go sub.writeLoop()
	defer func() {
		m.evMu.Lock()
		delete(m.subs, sub)
		m.evMu.Unlock()
		sub.close()
	}()
	for {
		if _, _, err := conn.ReadMessage(); err != nil {
			return
		}
	}
}

func writeJSON(w http.ResponseWriter, code int, v interface{}) {
	w.Header().Set("Content-Type", "application/json")
	w.WriteHeader(code)
	_ = json.NewEncoder(w).Encode(v)
}
