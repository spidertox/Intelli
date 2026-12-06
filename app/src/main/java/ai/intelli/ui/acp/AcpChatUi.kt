package ai.intelli.ui.acp

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.QuestionAnswer
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.outlined.TravelExplore
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ai.intelli.data.agent.acp.AcpChatBackend
import ai.intelli.data.agent.acp.AcpPendingRequest
import ai.intelli.data.agent.acp.AcpProfile
import ai.intelli.data.agent.acp.AcpState
import ai.intelli.data.agent.opencode.a
import ai.intelli.data.agent.opencode.o
import ai.intelli.data.agent.opencode.obj
import ai.intelli.data.agent.opencode.str
import ai.intelli.data.local.LocalServerManager
import ai.intelli.data.local.LocalServerStatus
import ai.intelli.data.local.LocalTerminalManager
import ai.intelli.domain.model.AgentKind
import ai.intelli.i18n.L
import ai.intelli.ui.agents.AgentSetupPrompt
import ai.intelli.ui.agents.AgentSheetHeader
import ai.intelli.ui.agents.AgentStatusEntry
import ai.intelli.ui.agents.ApprovalChoice
import ai.intelli.ui.agents.ApprovalItem
import ai.intelli.ui.agents.acpStatusEntry
import ai.intelli.ui.chat.ChatViewModelHolder
import ai.intelli.ui.claude.ClaudePickerSheet
import ai.intelli.ui.claude.ControlChip
import ai.intelli.ui.claude.PickerOption
import ai.intelli.ui.components.AcpAccent
import ai.intelli.ui.settings.SettingsSection

/** Converts pending ACP permission & elicitation requests into Intelli's shared [ApprovalItem] model. */
fun acpApprovalItems(
    pending: List<AcpPendingRequest>,
    backend: AcpChatBackend
): List<ApprovalItem> = pending.map { req ->
    val prm = req.params
    if (req.isPermission) {
        val toolCall = prm.o("toolCall")
        val subject = prm.o("subject")
        val kind = (toolCall?.str("kind") ?: subject?.str("kind")).orEmpty().lowercase()
        val toolTitle = toolCall?.str("title")
            ?: prm.str("title")
            ?: L.acp.chatUi.permissionRequest
        val subtitle = prm.str("description")
            ?: toolCall?.str("kind")
            ?: backend.profiles.value.firstOrNull { it.id == req.profileId }?.name
        val targetPath = toolCall?.a("locations")?.firstOrNull()?.obj()?.str("path")
            ?: subject?.a("locations")?.firstOrNull()?.obj()?.str("path")
        val rawInput = (toolCall?.get("rawInput") ?: subject?.get("rawInput"))?.toString()
            ?.takeIf { it.isNotBlank() && it != "null" && it != "{}" }
        val icon = when (kind) {
            "execute" -> Icons.Outlined.Terminal
            "edit", "delete", "move" -> Icons.Outlined.EditNote
            "read", "search" -> Icons.Outlined.FolderOpen
            "fetch" -> Icons.Outlined.Language
            "think" -> Icons.Outlined.TravelExplore
            else -> Icons.Outlined.Shield
        }

        val options = prm.a("options")?.mapNotNull { it.obj() }.orEmpty()
        val allowOnceOpt = options.firstOrNull { it.str("kind") == "allow_once" }
            ?: options.firstOrNull { it.str("kind")?.startsWith("allow") == true }
        val allowAlwaysOpts = options.filter { it.str("kind") == "allow_always" }
        val rejectOpt = options.firstOrNull { it.str("kind")?.startsWith("reject") == true }

        val onceId = allowOnceOpt?.str("optionId")
        val primaryLabel = allowOnceOpt?.str("name")?.takeIf { it.isNotBlank() } ?: L.acp.chatUi.allowOnce
        val alwaysList = allowAlwaysOpts.mapNotNull { opt ->
            val optId = opt.str("optionId") ?: return@mapNotNull null
            ApprovalChoice(
                label = opt.str("name")?.takeIf { it.isNotBlank() } ?: L.acp.chatUi.allowAlways
            ) { backend.approve(req.key, optId) }
        }
        ApprovalItem(
            key = req.key,
            agent = AgentKind.ACP,
            icon = icon,
            title = toolTitle,
            subtitle = subtitle,
            target = targetPath,
            preview = rawInput,
            primary = ApprovalChoice(primaryLabel) { backend.approve(req.key, onceId) },
            always = alwaysList,
            denyLabel = rejectOpt?.str("name")?.takeIf { it.isNotBlank() } ?: L.agents.agentApproval.deny,
            onDeny = { backend.reject(req.key, rejectOpt?.str("optionId")) }
        )
    } else {
        val title = prm.str("title") ?: prm.str("message") ?: L.acp.chatUi.agentQuestion
        val desc = prm.str("description") ?: prm.str("message")
        ApprovalItem(
            key = req.key,
            agent = AgentKind.ACP,
            icon = Icons.Outlined.QuestionAnswer,
            title = title,
            subtitle = backend.profiles.value.firstOrNull { it.id == req.profileId }?.name,
            preview = prm["requestedSchema"]?.toString()?.take(400),
            reason = desc,
            primary = ApprovalChoice(L.common.allow) { backend.approve(req.key, "accept") },
            onDeny = { backend.reject(req.key, null) }
        )
    }
}

/** Chat controls row above the composer for universal ACP sessions: profile selector, mode selector, and prompts. */
@Composable
fun AcpControlsStrip(backend: AcpChatBackend, onOpenSettings: () -> Unit) {
    val profiles by backend.profiles.collectAsState()
    val selectedProfileId by backend.selectedProfileId.collectAsState()
    val modes by backend.modes.collectAsState()
    val selectedModeId by backend.selectedModeId.collectAsState()
    var showProfileSheet by remember { mutableStateOf(false) }
    var showModeSheet by remember { mutableStateOf(false) }

    val activeProfile = profiles.firstOrNull { it.id == selectedProfileId }
        ?: profiles.firstOrNull { it.installed && it.enabled }
    val activeMode = modes.firstOrNull { it.id == selectedModeId }

    Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp)) {
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ControlChip(
                text = activeProfile?.name ?: L.acp.chatUi.acpNotConfigured,
                icon = Icons.Outlined.Hub,
                color = AcpAccent,
                highlighted = activeProfile?.installed == true,
                onClick = { showProfileSheet = true }
            )
            if (modes.isNotEmpty()) {
                ControlChip(
                    text = activeMode?.name ?: L.acp.chatUi.mode,
                    icon = Icons.Outlined.Tune,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.78f),
                    onClick = { showModeSheet = true }
                )
            }
            ai.intelli.ui.chat.PromptsChip()
        }
    }

    if (showProfileSheet) {
        ClaudePickerSheet(
            title = L.acp.chatUi.selectAcpAgent,
            detail = L.acp.chatUi.acpProfile,
            onDismiss = { showProfileSheet = false },
            agent = AgentKind.ACP
        ) {
            profiles.filter { it.enabled }.forEach { profile ->
                val statusTag = when {
                    profile.compat_status == "mcp_only" -> L.acp.settings.mcpOnlyBadge
                    profile.isIncompatible -> L.acp.settings.unsupportedBadge
                    profile.installed -> L.acp.settings.installedBadge
                    profile.isInstallable -> L.acp.settings.installableBadge
                    else -> L.acp.settings.missingBadge
                }
                val detail = buildString {
                    append(profile.command)
                    if (profile.args.isNotEmpty()) append(" ${profile.args.joinToString(" ")}")
                    append(" · $statusTag")
                }
                PickerOption(
                    title = profile.name,
                    description = detail,
                    color = when {
                        profile.isIncompatible -> MaterialTheme.colorScheme.error
                        profile.installed -> AcpAccent
                        else -> MaterialTheme.colorScheme.outline
                    },
                    selected = profile.id == selectedProfileId,
                    icon = Icons.Outlined.Hub,
                    onClick = {
                        backend.selectProfile(profile.id)
                        showProfileSheet = false
                    }
                )
            }
            TextButton(onClick = { showProfileSheet = false; onOpenSettings() }) {
                Icon(Icons.Outlined.Settings, null, Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(L.acp.chatUi.openAcpSettings)
            }
        }
    }

    if (showModeSheet) {
        ClaudePickerSheet(
            title = L.acp.chatUi.selectMode,
            detail = activeProfile?.name ?: L.common.acpAgents,
            onDismiss = { showModeSheet = false },
            agent = AgentKind.ACP
        ) {
            modes.forEach { m ->
                PickerOption(
                    title = m.name,
                    description = m.description.ifBlank { m.id },
                    color = AcpAccent,
                    selected = m.id == selectedModeId,
                    icon = Icons.Outlined.Tune,
                    onClick = {
                        backend.selectMode(m.id)
                        showModeSheet = false
                    }
                )
            }
        }
    }
}

/** Model picker sheet for ACP sessions, showing models dynamically advertised by the connected agent. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AcpModelSheet(
    backend: AcpChatBackend,
    onOpenSettings: () -> Unit,
    onDismiss: () -> Unit
) {
    val models by backend.availableModels.collectAsState()
    val selected by backend.selectedModelId.collectAsState()
    val profiles by backend.profiles.collectAsState()
    val selectedProfileId by backend.selectedProfileId.collectAsState()
    val profileName = profiles.firstOrNull { it.id == selectedProfileId }?.name

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.background,
        tonalElevation = 0.dp,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp).padding(bottom = 16.dp).navigationBarsPadding()) {
            AgentSheetHeader(
                agent = AgentKind.ACP,
                title = L.common.selectModel,
                detail = profileName
            )
            Spacer(Modifier.height(10.dp))
            if (models.isEmpty()) {
                Text(
                    text = L.acp.chatUi.noModelsReported,
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                    modifier = Modifier.padding(vertical = 10.dp)
                )
            } else {
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = 460.dp)) {
                    items(models, key = { it.id }) { m ->
                        val isOn = m.id == selected
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (isOn) AcpAccent.copy(alpha = 0.1f) else MaterialTheme.colorScheme.surface,
                            border = BorderStroke(
                                1.dp,
                                if (isOn) AcpAccent.copy(alpha = 0.6f) else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 3.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .selectable(selected = isOn, role = Role.RadioButton) {
                                    backend.selectModel(m.id)
                                    onDismiss()
                                }
                        ) {
                            Row(Modifier.padding(horizontal = 14.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(m.displayName, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    if (m.description.isNotBlank()) {
                                        Text(m.description, fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                                if (isOn) Icon(Icons.Outlined.Check, null, tint = AcpAccent, modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            TextButton(onClick = { onDismiss(); onOpenSettings() }) {
                Icon(Icons.Outlined.Settings, null, Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(L.acp.chatUi.openAcpSettings)
            }
        }
    }
}

// Zero-capture entrypoints for ChatScreen (stays safely under the JVM 255-capture lambda limit).

/** True when the active conversation on screen belongs to the universal ACP adapter. */
@Composable
fun isAcpChatOnScreen(): Boolean =
    ChatViewModelHolder.peek()?.activeAgent?.collectAsState()?.value == AgentKind.ACP

/** Current [AcpState] read directly from the holder without adding locals to ChatScreen. */
@Composable
fun acpStateOnScreen(): AcpState =
    ChatViewModelHolder.peek()?.acpBackend?.state?.collectAsState()?.value ?: AcpState.CHECKING

/** Opens Settings -> ACP Agents. */
fun openAcpSettings() {
    ChatViewModelHolder.peek()?.requestSettingsSection(SettingsSection.ACP.name)
}

/** Zero-capture ACP chat controls strip. */
@Composable
fun AcpControlsStripOnScreen() {
    ChatViewModelHolder.peek()?.acpBackend?.let {
        AcpControlsStrip(it, onOpenSettings = ::openAcpSettings)
    }
}

/** Zero-capture slash commands selector merging ACP agent-advertised commands seamlessly. */
@Composable
fun acpEffectiveSlashCommands(base: List<ai.intelli.data.remote.SlashCommandItem>): List<ai.intelli.data.remote.SlashCommandItem> {
    val active = isAcpChatOnScreen()
    val acpCmds = ChatViewModelHolder.peek()?.acpBackend?.slashCommands?.collectAsState()?.value ?: emptyList()
    return if (active) acpCmds else base
}

/** True when ACP has at least one pending permission or elicitation request. */
@Composable
fun acpHasPendingApprovalsOnScreen(): Boolean =
    ChatViewModelHolder.peek()?.acpBackend?.pendingApprovals?.collectAsState()?.value?.isNotEmpty() == true

/** Currently active ACP profile on screen, matching [AcpChatBackend.selectedProfileId]. */
@Composable
fun acpSelectedProfileOnScreen(): AcpProfile? {
    val backend = ChatViewModelHolder.peek()?.acpBackend ?: return null
    val profiles by backend.profiles.collectAsState()
    val selectedId by backend.selectedProfileId.collectAsState()
    return profiles.firstOrNull { it.id == selectedId }
        ?: profiles.firstOrNull { it.installed && it.enabled }
        ?: profiles.firstOrNull { it.enabled }
}

/** True when ACP agent can send prompts immediately (bridge up and selected profile is installed and compatible). */
@Composable
fun acpCanSendOnScreen(): Boolean {
    if (acpStateOnScreen().isBlocking) return false
    val selected = acpSelectedProfileOnScreen() ?: return false
    return selected.installed && !selected.isIncompatible
}

/** True when the empty ACP chat screen should show a setup, install, login, or compatibility prompt card. */
@Composable
fun acpNeedsEmptyPromptOnScreen(): Boolean {
    val backend = ChatViewModelHolder.peek()?.acpBackend ?: return true
    val state by backend.state.collectAsState()
    if (state != AcpState.READY) return true
    val selected = acpSelectedProfileOnScreen() ?: return true
    if (!selected.installed || selected.isIncompatible) return true
    val errors by backend.profileErrors.collectAsState()
    return errors[selected.id] != null
}

/** Offline / blocked hint string for ACP in ChatInputBar. */
@Composable
fun acpOfflineMessageOnScreen(): String = when (acpStateOnScreen()) {
    AcpState.NOT_INSTALLED -> {
        val selected = acpSelectedProfileOnScreen()
        when {
            selected != null && selected.isIncompatible -> selected.compat_reason.ifBlank { L.acp.chatUi.selectedUnsupported(selected.name, selected.compat_status) }
            selected != null -> L.acp.chatUi.selectedNotInstalled(selected.name)
            else -> L.agent.acpChatBackend.noInstalledProfileHint
        }
    }
    AcpState.DISABLED -> L.agent.acpChatBackend.turnedOffOnTheServer
    AcpState.OUTDATED -> L.agent.acpChatBackend.serverUpdateNeeded
    AcpState.READY -> {
        val selected = acpSelectedProfileOnScreen()
        when {
            selected == null -> L.agent.acpChatBackend.noInstalledProfileHint
            selected.isIncompatible -> selected.compat_reason.ifBlank { L.acp.chatUi.selectedUnsupported(selected.name, selected.compat_status) }
            !selected.installed -> L.acp.chatUi.selectedNotInstalled(selected.name)
            else -> L.agent.acpChatBackend.serverOffline
        }
    }
    else -> L.agent.acpChatBackend.serverOffline
}

/** Approves all queued ACP permission prompts once. */
fun approveAllAcpOnScreen() {
    val b = ChatViewModelHolder.peek()?.acpBackend ?: return
    b.pendingApprovals.value.forEach { b.approve(it.key) }
}

/** Rejects all queued ACP permission prompts. */
fun rejectAllAcpOnScreen() {
    val b = ChatViewModelHolder.peek()?.acpBackend ?: return
    b.pendingApprovals.value.forEach { b.reject(it.key) }
}

/** Zero-capture ACP approval item collector for ChatScreen's PendingApprovalPanel. */
@Composable
fun acpApprovalItemsOnScreen(): List<ApprovalItem> {
    val backend = ChatViewModelHolder.peek()?.acpBackend ?: return emptyList()
    val pending by backend.pendingApprovals.collectAsState()
    if (pending.isEmpty()) return emptyList()
    return remember(pending, backend) { acpApprovalItems(pending, backend) }
}

/** Zero-capture status entry for accounts popup & setup cards. */
@Composable
fun acpStatusEntryOnScreen(onShowLogs: () -> Unit = {}): AgentStatusEntry? {
    val vm = ChatViewModelHolder.peek() ?: return null
    val backend = vm.acpBackend
    val state by backend.state.collectAsState()
    val status by backend.status.collectAsState()
    val profiles by backend.profiles.collectAsState()
    val selectedProfileId by backend.selectedProfileId.collectAsState()
    val serverStatus by LocalServerManager.status.collectAsState()
    val restarting = serverStatus is LocalServerStatus.Starting
    val context = androidx.compose.ui.platform.LocalContext.current
    val selected = profiles.firstOrNull { it.id == selectedProfileId }
        ?: profiles.firstOrNull { it.installed && it.enabled }
    return acpStatusEntry(
        state = state,
        status = status,
        selectedProfile = selected,
        serverRestarting = restarting,
        onSetup = ::openAcpSettings,
        onRestartServer = { LocalServerManager.restartServer(context) },
        onRetry = { backend.retryConnections() }
    )
}

/** Zero-capture empty-chat setup, install, terminal sign-in, and error prompt for ACP sessions. */
@Composable
fun AcpEmptyPromptOnScreen(onShowLogs: () -> Unit, onOpenTerminal: () -> Unit = {}) {
    val vm = ChatViewModelHolder.peek() ?: return
    val backend = vm.acpBackend
    val entry = acpStatusEntryOnScreen(onShowLogs) ?: return
    val state = acpStateOnScreen()
    val selected = acpSelectedProfileOnScreen()
    val profileErrors by backend.profileErrors.collectAsState()
    val installJob by backend.installJob.collectAsState()
    val context = androidx.compose.ui.platform.LocalContext.current

    if (state != AcpState.READY && state != AcpState.NOT_INSTALLED) {
        AgentSetupPrompt(
            agent = AgentKind.ACP,
            title = entry.label,
            message = entry.detail ?: L.agent.acpChatBackend.noInstalledProfileHint,
            statusColor = entry.color,
            actionLabel = entry.action?.label ?: L.common.setUp,
            onAction = { entry.action?.onClick?.invoke() ?: openAcpSettings() },
            secondaryLabel = if (state == AcpState.CHECKING) null else L.common.serverLogs,
            onSecondary = onShowLogs
        )
        return
    }

    if (selected == null) {
        AgentSetupPrompt(
            agent = AgentKind.ACP,
            title = entry.label,
            message = entry.detail ?: L.agent.acpChatBackend.noInstalledProfileHint,
            statusColor = entry.color,
            actionLabel = L.acp.chatUi.openAcpSettings,
            onAction = ::openAcpSettings,
            secondaryLabel = L.common.serverLogs,
            onSecondary = onShowLogs
        )
        return
    }

    val startErr = profileErrors[selected.id]
    if (startErr != null) {
        val needsAuth = startErr.contains("login", ignoreCase = true) ||
            startErr.contains("auth", ignoreCase = true) ||
            startErr.contains("-32000")
        AgentSetupPrompt(
            agent = AgentKind.ACP,
            title = L.acp.chatUi.startupErrorTitle(selected.name),
            message = startErr,
            statusColor = MaterialTheme.colorScheme.error,
            actionLabel = if (needsAuth && selected.login_command.isNotBlank()) L.acp.chatUi.loginRequiredAction else L.acp.chatUi.openAcpSettings,
            onAction = {
                if (needsAuth && selected.login_command.isNotBlank()) {
                    backend.clearProfileError(selected.id)
                    LocalTerminalManager.createNewSession(context, initialCommand = selected.login_command, sessionTitle = selected.name)
                    onOpenTerminal()
                } else {
                    openAcpSettings()
                }
            },
            secondaryLabel = if (needsAuth && selected.login_command.isNotBlank()) L.acp.chatUi.openAcpSettings else L.common.serverLogs,
            onSecondary = {
                if (needsAuth && selected.login_command.isNotBlank()) openAcpSettings() else onShowLogs()
            }
        )
        return
    }

    if (installJob?.running == true && installJob?.profile_id == selected.id) {
        val tail = installJob?.log.orEmpty().trim().lines().takeLast(4).joinToString("\n").ifBlank { L.common.installing }
        AgentSetupPrompt(
            agent = AgentKind.ACP,
            title = L.acp.settings.installJobStatus(selected.name, L.common.installing),
            message = tail,
            statusColor = AcpAccent,
            actionLabel = L.acp.chatUi.openAcpSettings,
            onAction = ::openAcpSettings
        )
        return
    }

    if (selected.isIncompatible) {
        AgentSetupPrompt(
            agent = AgentKind.ACP,
            title = L.acp.chatUi.selectedNotInstalled(selected.name),
            message = L.acp.chatUi.selectedUnsupported(selected.name, selected.compat_reason.ifBlank { selected.compat_status }),
            statusColor = MaterialTheme.colorScheme.error,
            actionLabel = L.acp.chatUi.openAcpSettings,
            onAction = ::openAcpSettings,
            secondaryLabel = L.common.serverLogs,
            onSecondary = onShowLogs
        )
        return
    }

    if (!selected.installed && selected.isInstallable) {
        AgentSetupPrompt(
            agent = AgentKind.ACP,
            title = L.acp.chatUi.selectedNotInstalled(selected.name),
            message = selected.compat_reason.ifBlank { L.acp.chatUi.switchOrConfigureHint },
            statusColor = AcpAccent,
            actionLabel = L.acp.chatUi.installNow(selected.name),
            onAction = { backend.startInstall(selected) },
            secondaryLabel = L.acp.chatUi.openAcpSettings,
            onSecondary = ::openAcpSettings
        )
        return
    }

    AgentSetupPrompt(
        agent = AgentKind.ACP,
        title = L.acp.chatUi.selectedNotInstalled(selected.name),
        message = selected.compat_reason.ifBlank { L.agent.acpChatBackend.noInstalledProfileHint },
        statusColor = entry.color,
        actionLabel = L.acp.chatUi.openAcpSettings,
        onAction = ::openAcpSettings,
        secondaryLabel = L.common.serverLogs,
        onSecondary = onShowLogs
    )
}
