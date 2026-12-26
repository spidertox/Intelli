package ai.intelli.ui.edith

import ai.intelli.data.edith.EdithController
import ai.intelli.data.edith.EdithPreferences as P
import ai.intelli.domain.model.AgentKind
import ai.intelli.i18n.L
import ai.intelli.ui.agents.AgentStatusEntry
import ai.intelli.ui.settings.SettingsSection
import ai.intelli.ui.settings.SettingsSection.*
import ai.intelli.ui.settings.components.*
import ai.intelli.ui.settings.home.DirectoryLinks
import ai.intelli.ui.settings.search.SearchableSetting
import ai.intelli.ui.settings.search.searchDependency
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

enum class EdithSettingsPage {
    AGENT, PERSONALITY, SETUP, WAKE, LISTEN, VOICE, TASKS, APPROVALS, SCREEN, CHAT,
    SEND, FOLLOW_UP, INTERRUPTIONS, RECOGNITION, SHORTCUTS, ENGINE, DELIVERY,
    RESULTS, ANNOUNCEMENTS, COMMAND_CENTER, CONVERSATION, OUTSIDE, AVATAR, VISIBILITY, CONTEXT, FRESH
}

@Composable
internal fun EdithSettingsScreen(section: SettingsSection, statuses: List<AgentStatusEntry>, checks: MutableMap<AgentKind, Boolean>, open: (SettingsSection) -> Unit) {
    val icons = Icons.Outlined
    val attached by EdithController.attachment.collectAsState()
    Column(Modifier.fillMaxSize().settingsScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = SettingsGap),
        verticalArrangement = Arrangement.spacedBy(SettingsGap)) {
        if (!attached) {
            EdithNote(L.edith.settings.edithIsStarting)
            return@Column
        }
        when (section.edithPage) {
            null -> Overview(checks, open)
            EdithSettingsPage.AGENT -> AgentModel(statuses, open)
            EdithSettingsPage.SETUP -> EdithSetup(checks, open)
            EdithSettingsPage.PERSONALITY -> Personality()
            EdithSettingsPage.WAKE -> WakeEdith(open)
            EdithSettingsPage.LISTEN -> {
                PausePreview()
                DirectoryLinks(EDITH_SEND to icons.Schedule, EDITH_FOLLOW_UP to icons.QuestionAnswer,
                    EDITH_INTERRUPTIONS to icons.PauseCircle, EDITH_RECOGNITION to icons.Hearing,
                    EDITH_SHORTCUTS to icons.KeyboardVoice, open = open)
            }
            EdithSettingsPage.SEND -> WhenToSend()
            EdithSettingsPage.FOLLOW_UP -> FollowUp()
            EdithSettingsPage.INTERRUPTIONS -> Interruptions(open)
            EdithSettingsPage.RECOGNITION -> Recognition()
            EdithSettingsPage.SHORTCUTS -> Shortcuts()
            EdithSettingsPage.VOICE -> VoiceOutput(open)
            EdithSettingsPage.ENGINE -> VoiceEngine()
            EdithSettingsPage.DELIVERY -> Delivery()
            EdithSettingsPage.TASKS -> DirectoryLinks(EDITH_RESULTS to icons.TaskAlt,
                EDITH_ANNOUNCEMENTS to icons.Campaign, EDITH_COMMAND_CENTER to icons.Tune,
                EDITH_APPROVALS to icons.VerifiedUser, open = open)
            EdithSettingsPage.RESULTS -> TaskResults(open)
            EdithSettingsPage.ANNOUNCEMENTS -> Announcements()
            EdithSettingsPage.COMMAND_CENTER -> CommandCenter()
            EdithSettingsPage.APPROVALS -> Approvals()
            EdithSettingsPage.SCREEN -> {
                ScreenPreview()
                DirectoryLinks(EDITH_CONVERSATION to icons.ChatBubbleOutline, EDITH_OUTSIDE to icons.Layers,
                    EDITH_AVATAR to icons.Face, open = open)
            }
            EdithSettingsPage.CONVERSATION -> ConversationDisplay()
            EdithSettingsPage.OUTSIDE -> OutsideApp()
            EdithSettingsPage.AVATAR -> EdithAvatarSection()
            EdithSettingsPage.CHAT -> DirectoryLinks(EDITH_VISIBILITY to icons.Visibility,
                EDITH_CONTEXT to icons.Psychology, EDITH_FRESH to icons.History, open = open)
            EdithSettingsPage.VISIBILITY -> Visibility()
            EdithSettingsPage.CONTEXT -> EdithContext(open)
            EdithSettingsPage.FRESH -> FreshChat()
        }
    }
}

@Composable
private fun Overview(checks: Map<AgentKind, Boolean>, open: (SettingsSection) -> Unit) {
    val enabled by P.enabled.state.collectAsState()
    val voice by P.voiceAssistant.state.collectAsState()
    val icons = Icons.Outlined
    searchDependency(!enabled, "edith.settings.turnOnEdith", L.edith.settings.turnOnEdith) {
        it == "edith.settings.floatingButtonVoice"
    }
    SettingsCardRow {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            IdleOrb(40.dp, 0, false)
            Column {
                Text(when {
                    !enabled -> L.common.off
                    voice -> L.settings.assistants.voiceAndChat
                    else -> L.settings.assistants.chatOnly
                }, style = MaterialTheme.typography.titleMedium)
                if (enabled) SetupNextStep(voice, checks)
            }
        }
        SettingsRule()
        SearchableSetting(SettingsSection.EDITH, L.edith.settings.turnOnEdith, hint = L.edith.settings.aHandsFreeAssistantForThe,
            keywords = "enable assistant voice") {
            SettingsSwitch(L.edith.settings.turnOnEdith, enabled, EdithController::setEnabled)
        }
        if (enabled) {
            SettingsRule()
            SearchableSetting(SettingsSection.EDITH, L.edith.settings.floatingButtonVoice, hint = L.edith.settings.offChatOnlyNoFloatingButton,
                keywords = "orb chat only") {
                SettingsSwitch(L.edith.settings.floatingButtonVoice, voice, EdithController::setVoiceAssistant,
                    hint = if (!voice) L.settings.assistants.chatOnlyHint else null)
            }
        }
    }
    Column {
        SettingsGroupLabel(L.settings.assistants.start)
        val links = listOfNotNull(EDITH_AGENT to icons.SmartToy,
            if (enabled) EDITH_SETUP to icons.Checklist else null, EDITH_PERSONALITY to icons.Face)
        DirectoryLinks(*links.toTypedArray(), open = open)
    }
    if (voice) Column {
        SettingsGroupLabel(L.settings.assistants.talk)
        DirectoryLinks(EDITH_WAKE to icons.Hearing, EDITH_LISTEN to icons.Mic, EDITH_VOICE to icons.RecordVoiceOver, open = open)
    }
    Column {
        SettingsGroupLabel(L.settings.assistants.work)
        DirectoryLinks(EDITH_TASKS to icons.TaskAlt, EDITH_APPROVALS to icons.VerifiedUser, open = open)
    }
    Column {
        SettingsGroupLabel(L.settings.assistants.experience)
        DirectoryLinks(EDITH_SCREEN to icons.Visibility, EDITH_CHAT to icons.ChatBubbleOutline, open = open)
    }
}

@Composable
private fun AgentModel(statuses: List<AgentStatusEntry>, open: (SettingsSection) -> Unit) {
    val vm = EdithController.vm
    val enabled by vm.enabledAgents.collectAsState()
    val name by P.agent.state.collectAsState()
    val agent = AgentKind.entries.firstOrNull { it.name == name && it != AgentKind.LOCAL }
    val options = listOf(AgentKind.CLAUDE to L.common.claudeCode, AgentKind.AGY to L.common.antigravity,
        AgentKind.OPENCODE to L.drawer.chatHistoryDrawer.opencode, AgentKind.CODEX to L.common.codex,
        AgentKind.DSH to L.common.deepseekHarness)
    SettingsCardRow {
        SearchableSetting(SettingsSection.EDITH_AGENT, L.settings.assistants.agent, edith = "edith_agent") {
            SettingsChoice(L.settings.assistants.agent, name, options.map { it.first.name to it.second }, L.edith.settings.notSet) {
                if (it != name) {
                    P.agent.set(it)
                    P.modelId.set("")
                }
            }
        }
        EdithHint(L.settings.assistants.agentChange)
        when {
            agent == null -> EdithHint(L.edith.settings.pickTheAgentEdithTalksTo)
            agent !in enabled -> EdithHint(L.edith.settings.agenttitleIsTurnedOffInSettings(options.first { it.first == agent }.second))
            else -> {
                val status = statuses.firstOrNull { it.agent == agent }
                EdithHint(status?.let { listOfNotNull(it.label, it.detail).joinToString(" · ") } ?: L.claude.settings.unknown)
            }
        }
    }
    searchDependency(agent == null, "settings.assistants.agent", L.settings.assistants.agent) { it == "settings.assistants.model" }
    if (agent != null && agent !in enabled) DirectoryLinks(AGENT_SELECTION to Icons.Outlined.Tune, open = open)
    if (agent != null) {
        val models by (when (agent) {
            AgentKind.CLAUDE -> vm.claudeBackend.availableModels
            AgentKind.OPENCODE -> vm.openCodeBackend.availableModels
            AgentKind.CODEX -> vm.codexBackend.availableModels
            AgentKind.DSH -> vm.dshBackend.availableModels
            else -> vm.agyBackend.enabledModels
        }).collectAsState()
        val model by P.modelId.state.collectAsState()
        SettingsCardRow {
            SearchableSetting(SettingsSection.EDITH_AGENT, L.settings.assistants.model, edith = "edith_model") {
                SettingsChoice(L.settings.assistants.model, model,
                    listOf("" to L.edith.settings.defaultModel) + models.map { it.id to it.displayName.ifBlank { it.id } },
                    model, P.modelId::set)
            }
            if (model.isNotBlank() && models.none { it.id == model }) EdithHint(L.settings.assistants.modelMissing)
        }
    }
}

@Composable
internal fun EdithHint(text: String) {
    Text(text, Modifier.padding(horizontal = 16.dp, vertical = 8.dp), style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
internal fun EdithNote(text: String) = SettingsCardRow { EdithHint(text) }

@Composable
internal fun EdithInset(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
}
