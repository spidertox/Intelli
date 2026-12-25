package ai.intelli.data.agent.codex

import android.app.Application
import android.util.Log
import ai.intelli.data.agent.AgentTeamLinks
import ai.intelli.data.agent.ChatSessionStore
import ai.intelli.data.agent.claude.BridgeStartup
import ai.intelli.data.checkpoint.ProjectCheckpoints
import ai.intelli.data.context.GlobalContext
import ai.intelli.data.daemon.IdeDaemonManager
import ai.intelli.data.files.AttachedFiles
import ai.intelli.data.files.FileExplorerApi
import ai.intelli.data.jarvis.JarvisManagers
import ai.intelli.data.media.InlineMediaStore
import ai.intelli.data.preferences.AuthPreferences
import ai.intelli.data.remote.AgyBridgeService
import ai.intelli.data.remote.McpDeviceId
import ai.intelli.data.remote.PromptExpansion
import ai.intelli.domain.model.AgentKind
import ai.intelli.domain.model.ChatAttachment
import ai.intelli.ui.chat.ChatPerf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient

/** Android-owned bridge transport binding for [CodexBridgeClient]. */
class AndroidCodexBridgeTransport(
    private val bridge: AgyBridgeService = AgyBridgeService.instance
) : CodexBridgeTransport {
    override val httpClient: OkHttpClient get() = bridge.client
    override val wsClient: OkHttpClient get() = bridge.wsClient
    override fun baseHttpUrl(): String = AuthPreferences.currentBridgeHttpUrl
    override val perfEnabled: Boolean get() = ChatPerf.on
    override fun perfNet(what: String, size: Long, fetchMs: Long, decodeMs: Long) {
        ChatPerf.net(what, size, fetchMs, decodeMs)
    }
}

fun androidCodexBridgeClient(bridge: AgyBridgeService = AgyBridgeService.instance): CodexBridgeClient =
    CodexBridgeClient(AndroidCodexBridgeTransport(bridge))

/** Android-owned host callbacks for [CodexChatBackend], retaining all phone behaviors. */
class AndroidCodexBackendHost(private val application: Application) : CodexBackendHost {
    override val supportsAsyncQuestions: Boolean get() = true
    override fun storeDataUri(dataUri: String): String = InlineMediaStore.storedDataUri(dataUri)
    override fun rawFileUrl(path: String): String = FileExplorerApi.rawUrl(path)
    override fun mimeOf(path: String): String = AttachedFiles.mimeOf(path)
    override fun logWarn(tag: String, message: String) { Log.w(tag, message) }
    override fun isBridgeStartingUp(): Boolean = BridgeStartup.isStartingUp()
    override fun markBridgeReached() { BridgeStartup.markReached() }
    override fun defaultWorkspacePath(): String? = IdeDaemonManager.activeProject.value?.path
    override fun base64Of(attachment: ChatAttachment): String? = InlineMediaStore.base64Of(attachment)

    override fun onThreadAdopted(oldId: String, newId: String, isProviderMove: Boolean) {
        val gc = GlobalContext
        if (isProviderMove) {
            gc.markSent(newId, gc.fingerprint())
        } else if (gc.firstMessageBody() != null) {
            gc.markSent(newId, gc.fingerprint())
            gc.forget(oldId)
        }
        AttachedFiles.moveCopies(application, oldId, newId)
    }

    override suspend fun publishDraft(draftId: String, threadId: String, publish: () -> Unit) {
        if (!JarvisManagers.isTextManager(draftId)) return publish()
        // Keep screen sends from seeing a new ID with the old manager, or vice versa.
        withContext(Dispatchers.Main.immediate) {
            JarvisManagers.adoptCodexDraft(draftId, threadId)
            publish()
        }
    }

    // Jarvis composed its manager_id before thread/start. Use the same real id for MCP and Codex.
    override fun promptForThread(draftId: String, threadId: String, prompt: String): String =
        if (draftId.startsWith("codex-new-") && JarvisManagers.isTextManager(threadId)) {
            PromptExpansion.replaceInHiddenPrefix(prompt, draftId, threadId)
        } else prompt

    override fun beforeTurnInBackground(threadId: String, workspaceUri: String, clientId: String, text: String) {
        ProjectCheckpoints.beforeTurnInBackground(AgentKind.CODEX, threadId, workspaceUri, clientId, text)
    }

    override suspend fun beforePromptCheckpoint(
        threadId: String,
        workspaceUri: String,
        clientId: String,
        text: String,
        immediate: Boolean
    ): (suspend (turnId: String) -> Unit)? {
        val deferred = ProjectCheckpoints.beforePrompt(AgentKind.CODEX, threadId, workspaceUri, clientId, text, immediate)
            ?: return null
        return { turnId -> deferred.await()?.let { ProjectCheckpoints.bind(workspaceUri, it, turnId) } }
    }

    override fun teamThreadSetup(threadId: String): CodexChatBackend.TeamThreadSetup? =
        AgentTeamLinks.codex?.invoke(threadId)

    override fun isLocalAppMcpEndpoint(url: String?): Boolean = McpDeviceId.isAppEndpoint(url)
    override fun isMcpDeviceIdHeader(name: String): Boolean = McpDeviceId.isHeader(name)
    override val perfEnabled: Boolean get() = ChatPerf.on
    override fun perfMark(stage: String, detail: String, id: String?) { ChatPerf.mark(stage, detail, id) }
    override fun perfEmitted(ns: Long, count: Int) { ChatPerf.emitted(ns, count) }
}

fun androidCodexBackend(
    application: Application,
    backendScope: CoroutineScope,
    store: ChatSessionStore,
    prefs: CodexPreferences,
    client: CodexBridgeClient = androidCodexBridgeClient(),
    rememberChoices: Boolean = true,
    skipQuestions: Boolean = false,
    toolPreviews: Boolean = false
): CodexChatBackend = CodexChatBackend(
    backendScope = backendScope,
    store = store,
    prefs = prefs,
    client = client,
    host = AndroidCodexBackendHost(application),
    rememberChoices = rememberChoices,
    skipQuestions = skipQuestions,
    toolPreviews = toolPreviews
)
