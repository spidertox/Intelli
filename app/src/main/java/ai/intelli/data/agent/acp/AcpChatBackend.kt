package ai.intelli.data.agent.acp

import android.app.Application
import ai.intelli.data.agent.AgentChatBackend
import ai.intelli.data.agent.ChatSessionStore
import ai.intelli.data.agent.queue.PendingMessage
import ai.intelli.data.agent.queue.QueueDelivery
import ai.intelli.data.agent.queue.QueueTurn
import ai.intelli.data.agent.claude.isBridgeUnreachable
import ai.intelli.data.agent.opencode.bool
import ai.intelli.data.agent.opencode.long
import ai.intelli.data.agent.opencode.o
import ai.intelli.data.agent.opencode.obj
import ai.intelli.data.agent.opencode.str
import ai.intelli.data.checkpoint.ProjectCheckpoints
import ai.intelli.data.remote.PromptExpansion
import ai.intelli.data.remote.SlashCommandItem
import ai.intelli.domain.model.AgentKind
import ai.intelli.domain.model.AiModel
import ai.intelli.domain.model.ChatAttachment
import ai.intelli.domain.model.ChatMessage
import ai.intelli.domain.model.Conversation
import ai.intelli.domain.model.MessageRole
import ai.intelli.domain.model.TokenUsage
import ai.intelli.i18n.L
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.util.UUID

/** Bridge/runtime health state for the universal ACP adapter. */
enum class AcpState(private val labelText: () -> String) {
    CHECKING({ L.agent.acpChatBackend.checking }),
    READY({ L.agent.acpChatBackend.ready }),
    NOT_INSTALLED({ L.agent.acpChatBackend.notInstalled }),
    DISABLED({ L.agent.acpChatBackend.turnedOffOnTheServer }),
    OUTDATED({ L.agent.acpChatBackend.serverUpdateNeeded }),
    OFFLINE({ L.agent.acpChatBackend.serverOffline }),
    ERROR({ L.agent.acpChatBackend.error });

    val label: String get() = labelText()
    val isBlocking: Boolean
        get() = this == NOT_INSTALLED || this == DISABLED || this == OUTDATED || this == OFFLINE
}

/**
 * Universal Agent Client Protocol (ACP) backend implementing [AgentChatBackend].
 * Connects via [AcpBridgeClient] to `/api/acp/` endpoints on the Go bridge so any ACP stdio CLI
 * (Gemini CLI, Qwen Code, Kimi CLI, Goose, Copilot, Factory Droid, custom commands) works natively.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class AcpChatBackend(
    private val application: Application,
    private val backendScope: CoroutineScope,
    private val store: ChatSessionStore,
    val prefs: AcpPreferences,
    val client: AcpBridgeClient = AcpBridgeClient()
) : AgentChatBackend {

    override val kind = AgentKind.ACP

    private val _conversations = MutableStateFlow<List<Conversation>>(emptyList())
    override val conversations: StateFlow<List<Conversation>> = _conversations.asStateFlow()
    override val currentConversation: StateFlow<Conversation?> = store.currentConversation.asStateFlow()

    private val _messages = MutableStateFlow<List<ChatMessage>>(emptyList())
    override val messages: StateFlow<List<ChatMessage>> = _messages.asStateFlow()

    private val _isStreaming = MutableStateFlow(false)
    override val isStreaming: StateFlow<Boolean> = _isStreaming.asStateFlow()

    private val _isLoadingConversation = MutableStateFlow(false)
    override val isLoadingConversation: StateFlow<Boolean> = _isLoadingConversation.asStateFlow()

    private val _conversationError = MutableStateFlow<String?>(null)
    override val conversationError: StateFlow<String?> = _conversationError.asStateFlow()

    val isCurrentChatActivelyRunning: StateFlow<Boolean> = _isStreaming.asStateFlow()

    private val _state = MutableStateFlow(AcpState.CHECKING)
    val state: StateFlow<AcpState> = _state.asStateFlow()

    private val _status = MutableStateFlow<AcpStatus?>(null)
    val status: StateFlow<AcpStatus?> = _status.asStateFlow()

    private val _profiles = MutableStateFlow<List<AcpProfile>>(emptyList())
    val profiles: StateFlow<List<AcpProfile>> = _profiles.asStateFlow()

    private val _selectedProfileId = MutableStateFlow(prefs.selectedProfileId.value)
    val selectedProfileId: StateFlow<String> = _selectedProfileId.asStateFlow()

    private val _availableModels = MutableStateFlow<List<AiModel>>(emptyList())
    val availableModels: StateFlow<List<AiModel>> = _availableModels.asStateFlow()

    private val _selectedModelId = MutableStateFlow("")
    val selectedModelId: StateFlow<String> = _selectedModelId.asStateFlow()

    private val _isRefreshingModels = MutableStateFlow(false)
    val isRefreshingModels: StateFlow<Boolean> = _isRefreshingModels.asStateFlow()

    private val _modes = MutableStateFlow<List<AcpModeOption>>(emptyList())
    val modes: StateFlow<List<AcpModeOption>> = _modes.asStateFlow()

    private val _selectedModeId = MutableStateFlow("")
    val selectedModeId: StateFlow<String> = _selectedModeId.asStateFlow()

    private val _slashCommands = MutableStateFlow<List<SlashCommandItem>>(emptyList())
    val slashCommands: StateFlow<List<SlashCommandItem>> = _slashCommands.asStateFlow()

    private val _pendingApprovals = MutableStateFlow<List<AcpPendingRequest>>(emptyList())
    val pendingApprovals: StateFlow<List<AcpPendingRequest>> = _pendingApprovals.asStateFlow()

    private val _profileErrors = MutableStateFlow<Map<String, String>>(emptyMap())
    val profileErrors: StateFlow<Map<String, String>> = _profileErrors.asStateFlow()

    private val _installJob = MutableStateFlow<AcpInstallJob?>(null)
    val installJob: StateFlow<AcpInstallJob?> = _installJob.asStateFlow()

    private val _toasts = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val toasts: SharedFlow<String> = _toasts

    var onTurnFinished: () -> Unit = {}

    private val worker = Dispatchers.Default.limitedParallelism(1)
    private var transcript = AcpTranscript()
    private val shadows = HashMap<String, AcpTranscript>()
    private val loadedInRuntime = HashSet<String>()
    private val runtimeSessionIds = HashMap<String, String>()
    private val runningSessions = HashSet<String>()
    private val localSessions = LinkedHashMap<String, Conversation>()
    private var lastServerList: List<Conversation> = emptyList()
    private val pendingAll = LinkedHashMap<String, AcpPendingRequest>()
    private var attachedId: String? = null
    @Volatile private var wantedId: String? = null
    private var lastSeq = -1L
    private var loopJob: Job? = null
    private var eventsJob: Job? = null
    private var emitJob: Job? = null
    private var installPollJob: Job? = null

    // ------------------------------------------------------------------ lifecycle

    fun start() {
        if (loopJob?.isActive == true) return
        loopJob = backendScope.launch {
            refreshStatus()
            while (isActive) {
                if (_state.value == AcpState.READY || _state.value == AcpState.NOT_INSTALLED) {
                    refreshSessions()
                }
                delay(if (_state.value == AcpState.READY) 20_000L else 5_000L)
                // The bridge takes a few seconds to come up after app start / restart; without
                // re-checking, a first OFFLINE (or DISABLED/ERROR) result stuck forever even
                // after the server was online. Same pattern as Codex/DSH backends.
                if (_state.value != AcpState.READY) refreshStatus()
            }
        }
        startEvents()
    }

    fun stop() {
        loopJob?.cancel()
        loopJob = null
        eventsJob?.cancel()
        eventsJob = null
    }

    fun detach() {
        backendScope.launch(worker) {
            attachedId = null
            _pendingApprovals.value = emptyList()
            _isStreaming.value = false
        }
    }

    override fun retryConnections() {
        _profileErrors.value = emptyMap()
        backendScope.launch {
            refreshStatus()
            refreshSessions()
            if (eventsJob?.isActive != true) startEvents()
        }
    }

    override fun onAppForegrounded() {
        _profileErrors.value = emptyMap()
        backendScope.launch {
            refreshStatus()
            refreshSessions()
        }
    }

    fun clearProfileError(profileId: String) {
        _profileErrors.value = _profileErrors.value - profileId
    }

    suspend fun refreshStatus() {
        client.status().onSuccess { s ->
            _status.value = s
            _profiles.value = s.profiles
            // Drop any stale profile error once that profile becomes healthy or disappears.
            val byId = s.profiles.associateBy { it.id }
            _profileErrors.value = _profileErrors.value.filterKeys { pid -> pid in byId }
            val chosen = _selectedProfileId.value.takeIf { id ->
                id.isNotBlank() && s.profiles.any { it.id == id && it.enabled }
            } ?: s.profiles.firstOrNull { it.installed && it.enabled }?.id
                ?: s.profiles.firstOrNull { it.enabled }?.id
                ?: ""
            if (chosen != _selectedProfileId.value) {
                _selectedProfileId.value = chosen
                if (chosen.isNotBlank()) prefs.setProfileId(chosen)
            }
            if (chosen.isNotBlank() && _selectedModelId.value.isBlank()) {
                _selectedModelId.value = prefs.modelFor(chosen)
            }
            if (chosen.isNotBlank() && _selectedModeId.value.isBlank()) {
                _selectedModeId.value = prefs.modeFor(chosen)
            }
            val anyReady = s.profiles.any { it.installed && it.enabled }
            _state.value = if (anyReady) AcpState.READY else AcpState.NOT_INSTALLED
        }.onFailure { err ->
            _state.value = when {
                err is AcpUnavailableException && err.outdated -> AcpState.OUTDATED
                err is AcpUnavailableException && err.disabled -> AcpState.DISABLED
                err.isBridgeUnreachable() -> AcpState.OFFLINE
                else -> AcpState.ERROR
            }
        }
    }

    fun refreshInstallJob() {
        backendScope.launch {
            client.installJob().onSuccess { job ->
                _installJob.value = job
                if (job?.running == true && installPollJob?.isActive != true) {
                    pollInstallJob()
                }
            }
        }
    }

    fun startInstall(profile: AcpProfile) {
        backendScope.launch {
            _profileErrors.value = _profileErrors.value - profile.id
            client.installProfile(profile).onSuccess { job ->
                _installJob.value = job
                pollInstallJob()
            }.onFailure { err ->
                val msg = err.message ?: "Could not start install"
                _profileErrors.value = _profileErrors.value + (profile.id to msg)
                _toasts.tryEmit(msg)
                ai.intelli.telemetry.IntelliTelemetry.capture(
                    "acp_agent_install_result",
                    mapOf("preset_id" to profile.id, "success" to false)
                )
            }
        }
    }

    private fun pollInstallJob() {
        installPollJob?.cancel()
        installPollJob = backendScope.launch {
            while (isActive) {
                delay(900)
                val job = client.installJob().getOrNull() ?: break
                _installJob.value = job
                if (!job.running) {
                    refreshStatus()
                    if (job.exit_code == 0 && job.profile_id.isNotBlank()) {
                        _profileErrors.value = _profileErrors.value - job.profile_id
                        _toasts.tryEmit("${job.profile_id} installed")
                        ai.intelli.telemetry.IntelliTelemetry.capture(
                            "acp_agent_install_result",
                            mapOf("preset_id" to job.profile_id, "success" to true)
                        )
                    } else if (job.exit_code != null && job.exit_code != 0) {
                        val lastErr = job.log.lines().lastOrNull { it.isNotBlank() } ?: "Install failed"
                        if (job.profile_id.isNotBlank()) {
                            _profileErrors.value = _profileErrors.value + (job.profile_id to lastErr)
                            ai.intelli.telemetry.IntelliTelemetry.capture(
                                "acp_agent_install_result",
                                mapOf("preset_id" to job.profile_id, "success" to false)
                            )
                        }
                    }
                    break
                }
            }
        }
    }

    suspend fun refreshSessions() {
        client.listSessions().onSuccess { list ->
            val mapped = list.map { it.toConversation() }
            backendScope.launch(worker) {
                lastServerList = mapped
                publishConversations()
            }
        }
    }

    private fun startEvents() {
        eventsJob?.cancel()
        eventsJob = backendScope.launch {
            var backoff = 1_000L
            while (isActive) {
                var hadOpen = false
                client.events(lastSeq + 1).collect { ev ->
                    when (ev) {
                        is AcpSocketEvent.Opened -> {
                            hadOpen = true
                            backoff = 1_000L
                        }
                        is AcpSocketEvent.Frame -> onFrame(ev.frame)
                        is AcpSocketEvent.Closed -> {
                            if (ev.disabled) _state.value = AcpState.DISABLED
                            else if (ev.outdated) _state.value = AcpState.OUTDATED
                        }
                    }
                }
                delay(if (hadOpen) 1_000L else backoff)
                backoff = (backoff * 2).coerceAtMost(15_000L)
            }
        }
    }

    private fun onFrame(frame: JsonObject) {
        backendScope.launch(worker) {
            when (frame.str("type")) {
                "bridge_state" -> {
                    val st = frame.o("state")
                    pendingAll.clear()
                    st?.get("pending")?.let { arr ->
                        (arr as? JsonArray)?.forEach { el ->
                            val o = el.obj() ?: return@forEach
                            val key = o.str("key") ?: return@forEach
                            pendingAll[key] = AcpPendingRequest(
                                key = key,
                                profileId = o.str("profile_id").orEmpty(),
                                sessionId = o.str("session_id"),
                                method = o.str("method").orEmpty(),
                                params = o.o("params") ?: JsonObject(emptyMap())
                            )
                        }
                    }
                    val next = st?.long("next_seq") ?: 0L
                    lastSeq = maxOf(lastSeq, next - 1)
                    if (frame.str("event") == "exited") {
                        val profileId = frame.str("profile_id").orEmpty()
                        transcript.activeTurn?.let {
                            transcript.finishActiveTurn(
                                errorTitle = L.agent.acpChatBackend.error,
                                errorMessage = L.agent.acpChatBackend.agentExitedUnexpectedly
                            )
                            persistTranscript(attachedId, profileId)
                            attachedId?.let { id ->
                                runningSessions.remove(id)
                                store.onTurnEnded(kind, id, true, false)
                            }
                        }
                    }
                    emitNow()
                }
                "bridge_line" -> {
                    frame.long("seq")?.let { if (it > lastSeq) lastSeq = it }
                    val profileId = frame.str("profile_id").orEmpty()
                    val msg = frame.o("message") ?: return@launch
                    val method = msg.str("method") ?: return@launch
                    val params = msg.o("params") ?: JsonObject(emptyMap())
                    val key = frame.str("request_key")
                    val sid = params.str("sessionId")

                    if (key != null && msg.containsKey("id")) {
                        val req = AcpPendingRequest(key, profileId, sid, method, params)
                        if (prefs.autoApprove.value && req.isPermission) {
                            val optId = pickApproveOptionId(params, preferAlways = false)
                            if (optId != null) {
                                backendScope.launch { approve(key, optId) }
                                return@launch
                            }
                        }
                        pendingAll[key] = req
                        if (sid == attachedId || sid.isNullOrBlank()) emitNow()
                    } else if (method == "session/update") {
                        handleSessionUpdate(sid, params)
                    }
                }
            }
        }
    }

    private fun handleSessionUpdate(sid: String?, params: JsonObject) {
        val canonicalSid = if (sid == null) {
            null
        } else {
            runtimeSessionIds.entries.firstOrNull { it.value == sid }?.key ?: sid
        }
        if (canonicalSid != null && canonicalSid != attachedId) {
            shadows[canonicalSid]?.applyUpdate(params)
            return
        }
        val changed = transcript.applyUpdate(params)
        if (changed) {
            syncMetaFromTranscript()
            emitSoon()
        }
    }

    private fun syncMetaFromTranscript() {
        val conv = store.currentConversation.value?.takeIf { it.agent == AgentKind.ACP }
        val profileId = conv?.acpProfileId ?: _selectedProfileId.value
        if (transcript.reportedModels.isNotEmpty()) {
            _availableModels.value = transcript.reportedModels
        }
        transcript.currentModelId?.let { mid ->
            if (_selectedModelId.value != mid) _selectedModelId.value = mid
        }
        if (transcript.reportedModes.isNotEmpty()) {
            _modes.value = transcript.reportedModes
        }
        transcript.currentModeId?.let { mode ->
            if (_selectedModeId.value != mode) _selectedModeId.value = mode
        }
        if (transcript.reportedCommands.isNotEmpty()) {
            _slashCommands.value = transcript.reportedCommands
        }
        transcript.lastUpdatedTitle?.let { t ->
            if (conv != null && conv.id == attachedId && t.isNotBlank() && conv.title != t) {
                val updated = conv.copy(title = t)
                store.currentConversation.value = updated
                localSessions[updated.id] = updated
                publishConversations()
                if (profileId.isNotBlank()) backendScope.launch { client.renameSession(updated.id, t) }
            }
        }
    }

    // ------------------------------------------------------------------ AgentChatBackend

    override val queueTurn: StateFlow<QueueTurn?> = MutableStateFlow(null)

    override suspend fun interruptForQueue(turn: QueueTurn, message: PendingMessage): Boolean = false

    override fun startNewChat(draft: Conversation?) {
        if (draft != null && draft.agent == AgentKind.ACP) {
            val profId = draft.acpProfileId ?: _selectedProfileId.value
            if (profId.isNotBlank() && _selectedProfileId.value != profId) {
                _selectedProfileId.value = profId
            }
            if (draft.modelId.isNotBlank()) _selectedModelId.value = draft.modelId
            _selectedModeId.value = prefs.modeFor(profId)
            store.currentConversation.value = draft
            wantedId = draft.id
            _conversationError.value = null
            _isLoadingConversation.value = false
            _isStreaming.value = false
            _pendingApprovals.value = emptyList()
            _messages.value = emptyList()
            backendScope.launch(worker) {
                attachedId = draft.id
                transcript.reset(draft.id)
                emitNow()
            }
            return
        }
        val id = NEW_PREFIX + UUID.randomUUID()
        val profId = _selectedProfileId.value.ifBlank {
            _profiles.value.firstOrNull { it.installed && it.enabled }?.id
                ?: _profiles.value.firstOrNull { it.enabled }?.id
                ?: ""
        }
        if (profId.isNotBlank() && _selectedProfileId.value != profId) {
            _selectedProfileId.value = profId
        }
        val modelId = prefs.modelFor(profId).takeIf { it.isNotBlank() } ?: _selectedModelId.value
        _selectedModelId.value = modelId
        _selectedModeId.value = prefs.modeFor(profId)

        val conv = Conversation(
            id = id,
            title = "New Chat",
            modelId = modelId,
            sessionId = id,
            workspaceUri = defaultWorkspaceUri(),
            agent = AgentKind.ACP,
            acpProfileId = profId.ifBlank { null }
        )
        store.currentConversation.value = conv
        wantedId = id
        _conversationError.value = null
        _isLoadingConversation.value = false
        _isStreaming.value = false
        _pendingApprovals.value = emptyList()
        _messages.value = emptyList()
        backendScope.launch(worker) {
            attachedId = id
            transcript.reset(id)
            emitNow()
        }
    }

    fun setWorkspaceOfNewChat(path: String) {
        val conv = store.currentConversation.value ?: return
        if (conv.agent != AgentKind.ACP || !conv.id.startsWith(NEW_PREFIX) || path.isBlank()) return
        val uri = if (path.startsWith("file://")) path else "file://$path"
        store.currentConversation.value = conv.copy(workspaceUri = uri)
    }

    override fun selectConversation(id: String) {
        val conv = _conversations.value.find { it.id == id }
            ?: Conversation(id = id, title = L.agent.acpChatBackend.acpChat, sessionId = id, agent = AgentKind.ACP)
        store.currentConversation.value = conv
        conv.acpProfileId?.takeIf { it.isNotBlank() }?.let { _selectedProfileId.value = it }
        if (conv.modelId.isNotBlank()) _selectedModelId.value = conv.modelId
        wantedId = id
        _conversationError.value = null
        _isLoadingConversation.value = true
        _pendingApprovals.value = emptyList()
        _messages.value = emptyList()

        backendScope.launch(worker) {
            if (wantedId != id) return@launch
            attachedId = id
            transcript.reset(id)
            if (id.startsWith(NEW_PREFIX)) {
                _isLoadingConversation.value = false
                emitNow()
                return@launch
            }
            val rec = client.getSession(id).getOrNull()
            if (wantedId != id) return@launch
            if (rec != null) {
                val restored = rec.toConversation()
                if (store.currentConversation.value?.id == id) {
                    store.currentConversation.value = restored
                }
                if (rec.profile_id.isNotBlank()) _selectedProfileId.value = rec.profile_id
                if (rec.model_id.isNotBlank()) _selectedModelId.value = rec.model_id
                if (rec.mode_id.isNotBlank()) _selectedModeId.value = rec.mode_id
                val msgs = rec.messages.mapNotNull { el ->
                    runCatching { AcpJson.decodeFromJsonElement(ChatMessage.serializer(), el) }.getOrNull()
                }
                transcript.loadStoredMessages(msgs)
            }
            _isLoadingConversation.value = false
            emitNow()
        }
    }

    override fun sendMessage(content: String, delivery: QueueDelivery?) {
        trySendMessage(content, delivery)
    }

    override fun trySendMessage(content: String, delivery: QueueDelivery?): Boolean {
        val atts = delivery?.message?.attachments ?: store.attachments.value
        if (content.isBlank() && atts.isEmpty()) {
            delivery?.rejected()
            return false
        }
        val conv = store.currentConversation.value ?: run {
            delivery?.rejected()
            return false
        }
        if (conv.agent != AgentKind.ACP) {
            delivery?.rejected()
            return false
        }
        if (_isStreaming.value) {
            delivery?.rejected()
            _toasts.tryEmit(L.components.chatInputBar.finishOrStopTheCurrentReply)
            return false
        }

        val profileId = (conv.acpProfileId ?: _selectedProfileId.value).ifBlank {
            _profiles.value.firstOrNull { it.installed && it.enabled }?.id.orEmpty()
        }
        val profile = _profiles.value.find { it.id == profileId }
        if (profileId.isBlank() || profile == null || !profile.installed ||
            profile.compat_status == "unsupported" || profile.compat_status == "mcp_only"
        ) {
            val hint = profile?.compat_reason?.takeIf { it.isNotBlank() }
                ?: L.agent.acpChatBackend.noInstalledProfileHint
            if (profileId.isNotBlank()) {
                _profileErrors.value = _profileErrors.value + (profileId to hint)
            }
            if (!conv.id.startsWith(NEW_PREFIX)) _conversationError.value = hint
            delivery?.rejected()
            _toasts.tryEmit(hint)
            return false
        }
        _profileErrors.value = _profileErrors.value - profileId
        if (delivery == null) store.attachments.value = emptyList()
        val text = content.trim()
        val cleanTitle = if (conv.title == "New Chat" || conv.title.isBlank()) {
            val first = PromptExpansion.collapse(text.ifBlank { L.agent.acpChatBackend.attachment })
                .lines().firstOrNull { it.isNotBlank() } ?: L.agent.acpChatBackend.chat
            first.take(44) + if (first.length > 44) "..." else ""
        } else conv.title

        _conversationError.value = null
        _isStreaming.value = true

        backendScope.launch(worker) {
            val wsPath = workspacePath(conv) ?: defaultWorkspaceDir()
            var workingConv = conv.copy(
                title = cleanTitle,
                updatedAt = System.currentTimeMillis(),
                modelId = _selectedModelId.value,
                acpProfileId = profileId
            )

            // Create ACP session on the first message of a new chat.
            var rpcSessionId = runtimeSessionIds[workingConv.id] ?: workingConv.id
            if (workingConv.id.startsWith(NEW_PREFIX)) {
                val initRes = client.rpc(
                    profileId,
                    "session/new",
                    buildJsonObject {
                        put("cwd", wsPath)
                        put("mcpServers", JsonArray(emptyList()))
                    }
                )
                if (initRes.isFailure) {
                    _isStreaming.value = false
                    val err = initRes.exceptionOrNull()?.message ?: L.agent.acpChatBackend.failedToStartSession
                    _profileErrors.value = _profileErrors.value + (profileId to err)
                    delivery?.rejected()
                    store.onTurnEnded(kind, conv.id, true, false)
                    _toasts.tryEmit(err)
                    return@launch
                }
                val newObj = initRes.getOrNull()?.obj() ?: JsonObject(emptyMap())
                val realId = newObj.str("sessionId")?.takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString()
                rpcSessionId = realId
                workingConv = workingConv.copy(id = realId, sessionId = realId)
                attachedId = realId
                wantedId = realId
                transcript.reset(realId)
                transcript.applySessionSetup(newObj)
                loadedInRuntime.add(realId)
                syncMetaFromTranscript()

                applyPendingSessionChoices(profileId, realId)
                if (store.currentConversation.value?.id == conv.id) {
                    store.currentConversation.value = workingConv
                }
                store.onThreadMoved(kind, conv.id, realId)
            } else if (workingConv.id !in loadedInRuntime) {
                if (attachedId != workingConv.id) {
                    attachedId = workingConv.id
                }
                // Warm up native session state after process restart; fall back to a fresh runtime session if the agent
                // doesn't support `session/load` or forgot its in-memory sessions.
                val loadRes = client.rpc(
                    profileId,
                    "session/load",
                    buildJsonObject {
                        put("sessionId", rpcSessionId)
                        put("cwd", wsPath)
                        put("mcpServers", JsonArray(emptyList()))
                    }
                )
                if (loadRes.isSuccess) {
                    loadRes.getOrNull()?.obj()?.let { transcript.applySessionSetup(it) }
                    syncMetaFromTranscript()
                    loadedInRuntime.add(workingConv.id)
                } else {
                    val loadErr = loadRes.exceptionOrNull()
                    val code = (loadErr as? AcpRpcException)?.code
                    val msgLow = (loadErr?.message ?: "").lowercase()
                    val missingSession = code == -32601 || code == -32001 || code == -32004 ||
                        msgLow.contains("method not found") || msgLow.contains("not found") || msgLow.contains("unknown session")
                    if (missingSession) {
                        val fallbackRes = client.rpc(
                            profileId,
                            "session/new",
                            buildJsonObject {
                                put("cwd", wsPath)
                                put("mcpServers", JsonArray(emptyList()))
                            }
                        )
                        if (fallbackRes.isFailure) {
                            _isStreaming.value = false
                            val err = fallbackRes.exceptionOrNull()?.message ?: L.agent.acpChatBackend.failedToStartSession
                            _profileErrors.value = _profileErrors.value + (profileId to err)
                            delivery?.rejected()
                            store.onTurnEnded(kind, workingConv.id, true, false)
                            _toasts.tryEmit(err)
                            return@launch
                        }
                        val newObj = fallbackRes.getOrNull()?.obj() ?: JsonObject(emptyMap())
                        val freshSid = newObj.str("sessionId")?.takeIf { it.isNotBlank() } ?: workingConv.id
                        runtimeSessionIds[workingConv.id] = freshSid
                        rpcSessionId = freshSid
                        transcript.applySessionSetup(newObj)
                        syncMetaFromTranscript()
                        applyPendingSessionChoices(profileId, freshSid)
                        loadedInRuntime.add(workingConv.id)
                    } else {
                        _isStreaming.value = false
                        val err = loadErr?.message ?: L.agent.acpChatBackend.failedToStartSession
                        _profileErrors.value = _profileErrors.value + (profileId to err)
                        delivery?.rejected()
                        store.onTurnEnded(kind, workingConv.id, true, false)
                        _toasts.tryEmit(err)
                        return@launch
                    }
                }
            }

            localSessions[workingConv.id] = workingConv
            runningSessions.add(workingConv.id)
            publishConversations()

            val displayText = text.ifBlank { L.agent.acpChatBackend.attachment }
            val turn = transcript.beginUserTurn(displayText, atts, _selectedModelId.value.ifBlank { null })
            emitNow()

            ProjectCheckpoints.beforeTurn(AgentKind.ACP, workingConv.id, workingConv.workspaceUri, turn.id, cleanTitle)

            val promptBlocks = buildJsonArray {
                add(buildJsonObject {
                    put("type", "text")
                    put("text", text.ifBlank { "See attached media." })
                })
                atts.filter { it.isImage }.forEach { img ->
                    val rawBase64 = img.base64?.takeIf { it.isNotBlank() } ?: return@forEach
                    val b64 = rawBase64.substringAfter("base64,", rawBase64)
                    add(buildJsonObject {
                        put("type", "image")
                        put("mimeType", img.mimeType ?: "image/png")
                        put("data", b64)
                    })
                }
            }

            delivery?.accepted()
            val promptRes = client.rpc(
                profileId = profileId,
                method = "session/prompt",
                params = buildJsonObject {
                    put("sessionId", rpcSessionId)
                    put("prompt", promptBlocks)
                },
                timeoutMs = 15 * 60_000L
            )

            runningSessions.remove(workingConv.id)
            val failed: Boolean
            val stopped: Boolean
            if (promptRes.isSuccess) {
                val resObj = promptRes.getOrNull()?.obj()
                stopped = resObj?.str("stopReason") == "cancelled"
                failed = false
                val usageObj = resObj?.o("usage")
                val usage = usageObj?.let { u ->
                    TokenUsage(
                        promptTokens = (u.long("inputTokens") ?: u.long("input_tokens") ?: 0L).toInt(),
                        outputTokens = (u.long("outputTokens") ?: u.long("output_tokens") ?: 0L).toInt(),
                        totalTokens = (u.long("totalTokens") ?: u.long("total_tokens") ?: 0L).toInt(),
                        durationMs = System.currentTimeMillis() - turn.startedAt,
                        model = _selectedModelId.value.ifBlank { null }
                    )
                }
                transcript.finishActiveTurn(usageOverride = usage)
            } else {
                failed = true
                stopped = false
                val errMsg = promptRes.exceptionOrNull()?.message ?: "ACP prompt failed"
                transcript.finishActiveTurn(errorTitle = profile.name, errorMessage = errMsg)
            }

            persistTranscript(workingConv.id, profileId)
            if (attachedId == workingConv.id) {
                _isStreaming.value = false
                emitNow()
            }
            publishConversations()
            store.onTurnEnded(kind, workingConv.id, failed, stopped)
            onTurnFinished()
        }
        return true
    }

    private suspend fun applyPendingSessionChoices(profileId: String, sessionId: String) {
        val wantedModel = _selectedModelId.value.takeIf { it.isNotBlank() && it != transcript.currentModelId }
        if (wantedModel != null) {
            val cfgId = transcript.modelConfigId
            if (cfgId != null) {
                client.rpc(profileId, "session/set_config_option", buildJsonObject {
                    put("sessionId", sessionId); put("configId", cfgId); put("value", wantedModel)
                })
            } else {
                client.rpc(profileId, "session/set_model", buildJsonObject {
                    put("sessionId", sessionId); put("modelId", wantedModel)
                })
            }
        }
        val wantedMode = _selectedModeId.value.takeIf { it.isNotBlank() && it != transcript.currentModeId }
        if (wantedMode != null) {
            val cfgId = transcript.modeConfigId
            if (cfgId != null) {
                client.rpc(profileId, "session/set_config_option", buildJsonObject {
                    put("sessionId", sessionId); put("configId", cfgId); put("value", wantedMode)
                })
            } else {
                client.rpc(profileId, "session/set_mode", buildJsonObject {
                    put("sessionId", sessionId); put("modeId", wantedMode)
                })
            }
        }
    }

    private suspend fun persistTranscript(sessionId: String?, profileId: String) {
        if (sessionId.isNullOrBlank() || sessionId.startsWith(NEW_PREFIX)) return
        val conv = localSessions[sessionId] ?: store.currentConversation.value?.takeIf { it.id == sessionId } ?: return
        val msgs = if (sessionId == attachedId) transcript.toChatMessages() else return
        val serialized = msgs.map { AcpJson.encodeToJsonElement(ChatMessage.serializer(), it) }
        val rec = AcpSessionRecord(
            id = conv.id,
            profile_id = profileId.ifBlank { conv.acpProfileId.orEmpty() },
            title = conv.title,
            workspace_dir = workspacePath(conv).orEmpty(),
            model_id = conv.modelId,
            mode_id = _selectedModeId.value,
            archived = conv.archived,
            created_at = conv.createdAt,
            updated_at = System.currentTimeMillis(),
            messages = serialized
        )
        client.saveSession(rec)
    }

    override fun stopStreaming() {
        val conv = store.currentConversation.value?.takeIf { it.agent == AgentKind.ACP } ?: return
        val profileId = conv.acpProfileId ?: _selectedProfileId.value
        if (profileId.isBlank() || conv.id.startsWith(NEW_PREFIX)) return
        val sid = runtimeSessionIds[conv.id] ?: conv.id
        backendScope.launch {
            client.rpc(profileId, "session/cancel", buildJsonObject { put("sessionId", sid) })
        }
    }

    override fun deleteConversation(id: String) {
        backendScope.launch(worker) {
            localSessions.remove(id)
            lastServerList = lastServerList.filter { it.id != id }
            runningSessions.remove(id)
            loadedInRuntime.remove(id)
            publishConversations()
        }
        backendScope.launch { client.deleteSession(id) }
        if (store.currentConversation.value?.id == id) startNewChat()
    }

    override fun forkConversation(id: String) {
        backendScope.launch {
            val rec = client.getSession(id).getOrNull() ?: return@launch
            val forkedId = "acp-fork-" + UUID.randomUUID()
            val copy = rec.copy(
                id = forkedId,
                title = rec.title + " (fork)",
                created_at = System.currentTimeMillis(),
                updated_at = System.currentTimeMillis()
            )
            client.saveSession(copy).onSuccess {
                refreshSessions()
                selectConversation(forkedId)
            }
        }
    }

    fun renameConversation(id: String, title: String) {
        backendScope.launch {
            if (!id.startsWith(NEW_PREFIX)) client.renameSession(id, title)
            backendScope.launch(worker) {
                localSessions[id]?.let { localSessions[id] = it.copy(title = title) }
                lastServerList = lastServerList.map { if (it.id == id) it.copy(title = title) else it }
                publishConversations()
            }
            store.currentConversation.value?.takeIf { it.id == id }?.let {
                store.currentConversation.value = it.copy(title = title)
            }
        }
    }

    fun setArchived(id: String, archived: Boolean) {
        backendScope.launch {
            if (!id.startsWith(NEW_PREFIX)) {
                client.archiveSession(id, archived).onSuccess { refreshSessions() }
            }
        }
    }

    suspend fun loadMessages(id: String): List<ChatMessage> {
        if (id.startsWith(NEW_PREFIX)) return emptyList()
        if (id == attachedId && transcript.toChatMessages().isNotEmpty()) return transcript.toChatMessages()
        val rec = client.getSession(id).getOrNull() ?: return emptyList()
        return rec.messages.mapNotNull { el ->
            runCatching { AcpJson.decodeFromJsonElement(ChatMessage.serializer(), el) }.getOrNull()
        }
    }

    // ------------------------------------------------------------------ approvals & controls

    fun approve(key: String, optionId: String? = null) {
        backendScope.launch(worker) {
            val req = pendingAll.remove(key)
            val chosen = optionId ?: req?.let { pickApproveOptionId(it.params, preferAlways = false) } ?: "allow_once"
            emitNow()
            client.reply(
                key,
                buildJsonObject {
                    put("outcome", buildJsonObject {
                        put("outcome", "selected")
                        put("optionId", chosen)
                    })
                }
            )
        }
    }

    fun reject(key: String, optionId: String? = null) {
        backendScope.launch(worker) {
            pendingAll.remove(key)
            emitNow()
            val payload = if (!optionId.isNullOrBlank()) {
                buildJsonObject {
                    put("outcome", buildJsonObject {
                        put("outcome", "selected")
                        put("optionId", optionId)
                    })
                }
            } else {
                buildJsonObject { put("outcome", buildJsonObject { put("outcome", "cancelled") }) }
            }
            client.reply(key, payload)
        }
    }

    fun pickApproveOptionId(params: JsonObject, preferAlways: Boolean): String? {
        val opts = params["options"] as? JsonArray ?: return null
        val parsed = opts.mapNotNull { it.obj() }
        val preferred = if (preferAlways) {
            parsed.firstOrNull { it.str("kind") == "allow_always" } ?: parsed.firstOrNull { it.str("kind") == "allow_once" }
        } else {
            parsed.firstOrNull { it.str("kind") == "allow_once" } ?: parsed.firstOrNull { it.str("kind") == "allow_always" }
        }
        return (preferred ?: parsed.firstOrNull())?.str("optionId")
    }

    fun selectProfile(profileId: String) {
        _selectedProfileId.value = profileId
        prefs.setProfileId(profileId)
        _conversationError.value = null
        _profileErrors.value = _profileErrors.value - profileId
        _availableModels.value = emptyList()
        _modes.value = emptyList()
        _selectedModelId.value = prefs.modelFor(profileId)
        _selectedModeId.value = prefs.modeFor(profileId)
        val conv = store.currentConversation.value?.takeIf { it.agent == AgentKind.ACP } ?: return
        if (conv.id.startsWith(NEW_PREFIX)) {
            store.currentConversation.value = conv.copy(acpProfileId = profileId, modelId = _selectedModelId.value)
            val prof = _profiles.value.find { it.id == profileId }
            if (prof?.installed == true && prof.compat_status !in setOf("unsupported", "mcp_only")) {
                backendScope.launch {
                    client.startProfile(profileId).onFailure { err ->
                        val msg = err.message ?: L.agent.acpChatBackend.failedToStartSession
                        _profileErrors.value = _profileErrors.value + (profileId to msg)
                    }
                }
            }
        }
    }

    fun selectModel(modelId: String) {
        _selectedModelId.value = modelId
        val profId = _selectedProfileId.value
        if (profId.isNotBlank()) prefs.setModelFor(profId, modelId)
        val conv = store.currentConversation.value?.takeIf { it.agent == AgentKind.ACP } ?: return
        store.currentConversation.value = conv.copy(modelId = modelId)
        if (!conv.id.startsWith(NEW_PREFIX) && profId.isNotBlank()) {
            val sid = runtimeSessionIds[conv.id] ?: conv.id
            backendScope.launch {
                val cfgId = transcript.modelConfigId
                if (cfgId != null) {
                    client.rpc(profId, "session/set_config_option", buildJsonObject {
                        put("sessionId", sid); put("configId", cfgId); put("value", modelId)
                    })
                } else {
                    client.rpc(profId, "session/set_model", buildJsonObject {
                        put("sessionId", sid); put("modelId", modelId)
                    })
                }
            }
        }
    }

    fun selectMode(modeId: String) {
        _selectedModeId.value = modeId
        val profId = _selectedProfileId.value
        if (profId.isNotBlank()) prefs.setModeFor(profId, modeId)
        val conv = store.currentConversation.value?.takeIf { it.agent == AgentKind.ACP } ?: return
        if (!conv.id.startsWith(NEW_PREFIX) && profId.isNotBlank()) {
            val sid = runtimeSessionIds[conv.id] ?: conv.id
            backendScope.launch {
                val cfgId = transcript.modeConfigId
                if (cfgId != null) {
                    client.rpc(profId, "session/set_config_option", buildJsonObject {
                        put("sessionId", sid); put("configId", cfgId); put("value", modeId)
                    })
                } else {
                    client.rpc(profId, "session/set_mode", buildJsonObject {
                        put("sessionId", sid); put("modeId", modeId)
                    })
                }
            }
        }
    }

    fun refreshModels() {
        val profId = _selectedProfileId.value
        backendScope.launch {
            refreshStatus()
            val prof = _profiles.value.find { it.id == profId }
            if (profId.isNotBlank() && prof?.installed == true) {
                client.startProfile(profId).onFailure { err ->
                    val msg = err.message ?: L.agent.acpChatBackend.failedToStartSession
                    _profileErrors.value = _profileErrors.value + (profId to msg)
                }
            }
        }
    }

    fun regenerate(messageId: String) {
        val list = _messages.value
        val idx = list.indexOfFirst { it.id == messageId }
        val userMsg = if (idx >= 0) {
            list.subList(0, idx + 1).lastOrNull { it.role == MessageRole.USER }
        } else {
            list.lastOrNull { it.role == MessageRole.USER }
        } ?: return
        if (userMsg.content.isNotBlank()) sendMessage(userMsg.content)
    }

    suspend fun saveProfile(profile: AcpProfile): Result<List<AcpProfile>> {
        val res = client.saveProfile(profile)
        // Apply the profiles the bridge returned right away: relying only on a follow-up
        // refreshStatus() made Add look like it did nothing (configured list stayed empty,
        // state stuck offline) whenever that status call failed or raced bridge startup.
        res.onSuccess { list ->
            if (list.isNotEmpty()) {
                _profiles.value = list
                _state.value = if (list.any { it.installed && it.enabled }) AcpState.READY else AcpState.NOT_INSTALLED
            }
            refreshStatus()
        }
        return res
    }

    suspend fun deleteProfile(profileId: String): Result<List<AcpProfile>> {
        val res = client.deleteProfile(profileId)
        res.onSuccess { list ->
            if (list.isNotEmpty()) _profiles.value = list
            refreshStatus()
        }
        return res
    }

    // ------------------------------------------------------------------ internals

    private fun emitSoon() {
        if (emitJob?.isActive == true) return
        emitJob = backendScope.launch(worker) {
            delay(45)
            emitNow()
        }
    }

    private fun emitNow() {
        val id = attachedId ?: return
        if (id != store.currentConversation.value?.id && id != wantedId) return
        _messages.value = transcript.toChatMessages()
        _pendingApprovals.value = pendingAll.values.filter { it.sessionId == null || it.sessionId == id }
        val active = transcript.isTurnActive || id in runningSessions
        if (_isStreaming.value != active) _isStreaming.value = active
    }

    private fun publishConversations() {
        val byId = LinkedHashMap<String, Conversation>()
        lastServerList.forEach { byId[it.id] = it }
        localSessions.values.forEach { lc ->
            if (!lc.id.startsWith(NEW_PREFIX)) byId[lc.id] = lc
        }
        _conversations.value = byId.values
            .map { c -> c.copy(isRunning = c.id in runningSessions) }
            .sortedByDescending { it.updatedAt }
    }

    private fun AcpSessionRecord.toConversation(): Conversation = Conversation(
        id = id,
        title = title.ifBlank { L.agent.acpChatBackend.acpChat },
        modelId = model_id,
        sessionId = id,
        createdAt = created_at,
        updatedAt = updated_at,
        isRunning = id in runningSessions,
        workspaceUri = workspace_dir.takeIf { it.isNotBlank() }?.let { "file://$it" }.orEmpty(),
        agent = AgentKind.ACP,
        archived = archived,
        acpProfileId = profile_id.ifBlank { null }
    )

    private fun defaultWorkspaceDir(): String =
        ai.intelli.data.daemon.IdeDaemonManager.activeProject.value?.path
            ?.removePrefix("file://")?.takeIf { it.isNotBlank() }
            ?: application.filesDir.parentFile?.resolve("home")?.absolutePath
            ?: System.getenv("HOME")
            ?: application.filesDir.absolutePath

    private fun defaultWorkspaceUri(): String =
        ai.intelli.data.daemon.IdeDaemonManager.activeProject.value?.path
            ?.let { if (it.startsWith("file://")) it else "file://$it" }.orEmpty()

    private fun workspacePath(conv: Conversation): String? {
        val raw = conv.workspaceUri.trim()
        if (raw.isBlank()) return null
        return raw.removePrefix("file://").ifBlank { null }
    }

    companion object {
        const val NEW_PREFIX = "acp-new-"
    }
}


