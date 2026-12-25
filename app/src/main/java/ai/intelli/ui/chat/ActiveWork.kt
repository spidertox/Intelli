package ai.intelli.ui.chat

import ai.intelli.data.attention.AttentionHub
import ai.intelli.data.audio.ChatReadAloud
import ai.intelli.data.jarvis.JarvisTasks
import ai.intelli.data.teams.TeamCore
import ai.intelli.data.teams.safety.TeamNeeds
import ai.intelli.domain.model.AgentKind
import ai.intelli.domain.model.Conversation
import ai.intelli.i18n.L
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** Use stable work IDs for power and retain the chat titles for the screen-on explanation. */
internal data class ActiveWork(
    val chats: Map<String, AgentKind>,
    val titles: Map<String, String>,
    val members: Set<String>,
    val reading: String?,
    val local: Boolean,
    val tasks: Set<String>
) {
    val ids = buildSet {
        chats.forEach { (id, agent) -> add("chat:$agent:$id") }
        for (id in members) add("member:$id")
        if (reading != null) add("speech:$reading")
        if (local) add("local")
        for (id in tasks) add("task:$id")
    }

    fun reasons() = buildList {
        val t = L.chat.viewModel
        for ((agent, entries) in chats.entries.groupBy { it.value }) {
            val shown = entries.take(2).joinToString(", ") { "“${titles[it.key]?.takeIf(String::isNotBlank)?.take(40) ?: L.settings.agentHistory.untitledChat}”" }
            val names = if (entries.size > 2) t.shownAndValueMore(shown, entries.size - 2) else shown
            add(when (agent) {
                AgentKind.AGY -> t.antigravityIsWorkingInNames(names)
                AgentKind.CLAUDE -> t.claudeIsWorkingInNames(names)
                AgentKind.OPENCODE -> t.opencodeIsWorkingInNames(names)
                AgentKind.CODEX -> t.codexIsWorkingInNames(names)
                AgentKind.DSH -> t.deepseekHarnessIsWorkingInNames(names)
                AgentKind.ACP -> "${L.common.acpAgents}: $names"
                AgentKind.LOCAL -> L.settings.power.local
            })
        }
        if (members.isNotEmpty()) add(L.settings.power.teamWorking(members.size))
        if (reading != null) add(L.components.readAloud.readAloud)
        if (local) add(L.settings.power.local)
        if (tasks.isNotEmpty()) add(t.aJarvisTaskIsRunning)
    }
}

private fun turns(
    agent: AgentKind, list: Flow<List<Conversation>>, current: Flow<Conversation?>, running: Flow<Boolean>
): Flow<Map<String, Pair<AgentKind, String>>> {
    val listed = list.map { chats ->
        buildMap<String, Pair<AgentKind, String>> {
            for (chat in chats) {
                if (chat.isRunning || (agent == AgentKind.AGY && (chat.notFullyIdle || chat.hasActivity))) {
                    put(chat.id, agent to chat.title)
                }
            }
        }
    }.distinctUntilChanged()
    val selected = current.map { chat ->
        chat?.takeIf { it.agent == agent }?.let { it.id to it.title }
    }.distinctUntilChanged()
    return combine(listed, selected, running) { chats, open, active ->
        if (active && open != null) chats + (open.first to (agent to open.second)) else chats
    }.distinctUntilChanged()
}

internal fun ChatViewModel.observeActiveWork(): Flow<ActiveWork> {
    val acpRunning = turns(AgentKind.ACP, acpBackend.conversations, acpBackend.currentConversation, acpBackend.isCurrentChatActivelyRunning)
    val runningChats = combine(
        turns(AgentKind.AGY, agyBackend.conversations, agyBackend.currentConversation, agyBackend.isCurrentChatActivelyRunning),
        turns(AgentKind.CLAUDE, claudeBackend.conversations, claudeBackend.currentConversation, claudeBackend.isCurrentChatActivelyRunning),
        turns(AgentKind.OPENCODE, openCodeBackend.conversations, openCodeBackend.currentConversation, openCodeBackend.isCurrentChatActivelyRunning),
        turns(AgentKind.CODEX, codexBackend.conversations, codexBackend.currentConversation, codexBackend.isCurrentChatActivelyRunning),
        turns(AgentKind.DSH, dshBackend.conversations, dshBackend.currentConversation, dshBackend.isCurrentChatActivelyRunning),
        acpRunning
    ) { arr -> arr.fold(emptyMap<String, Pair<AgentKind, String>>()) { acc, m -> acc + m } }
    val busyInstances = agyBackend.activeInstances.map { instances ->
        instances.filter { it.isBusy }.map { it.conversationId }.toSet()
    }.distinctUntilChanged()
    // Notifications can be muted. An approval can still be marked WORKING by the bridge.
    val chats = combine(runningChats, AttentionHub.chats, busyInstances) { running, feed, busy ->
        val agents = running.mapValues { it.value.first }.toMutableMap()
        for (id in busy) agents[id] = AgentKind.AGY
        for ((id, chat) in feed) {
            if (chat.isWaiting) agents.remove(id)
            else if (chat.state == AttentionHub.WORKING) agents[id] = chat.agent
        }
        agents to running.mapValues { it.value.second }
    }.distinctUntilChanged()
    val members = combine(TeamCore.version, TeamNeeds.items) { _, needs ->
        TeamCore.working.keys.toSet() - needs.filter { it.chatId != null }.mapNotNull { it.memberId }.toSet()
    }.distinctUntilChanged()
    val reading = ChatReadAloud.state.map {
        if (!it.isPaused && !it.isFinished && (it.isPlaying || it.isLoading)) it.targetId else null
    }.distinctUntilChanged()
    val tasks = JarvisTasks.tasks.map { list ->
        list.filter { it.state == JarvisTasks.State.RUNNING || it.state == JarvisTasks.State.STARTING }
            .map { it.id }.toSet()
    }.distinctUntilChanged()
    return combine(chats, members, reading, localBackend.engineBusy, tasks) { (agents, titles), team, speech, local, jobs ->
        ActiveWork(agents, titles, team, speech, local, jobs)
    }
}
