package ai.intelli.ui.acp

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Login
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ai.intelli.data.agent.acp.AcpChatBackend
import ai.intelli.data.agent.acp.AcpProfile
import ai.intelli.data.agent.acp.AcpRegistryAgent
import ai.intelli.data.agent.opencode.o
import ai.intelli.data.agent.opencode.obj
import ai.intelli.data.agent.opencode.str
import ai.intelli.data.local.LocalTerminalManager
import ai.intelli.i18n.L
import ai.intelli.theme.QuotaGreen
import ai.intelli.ui.chat.ChatViewModelHolder
import ai.intelli.ui.components.AcpAccent
import ai.intelli.ui.components.AppToastHelper
import ai.intelli.ui.components.ChatToastType
import ai.intelli.ui.settings.SettingsSection
import ai.intelli.ui.settings.components.SettingsCardRow
import ai.intelli.ui.settings.components.SettingsSwitch
import ai.intelli.ui.settings.components.settingsCardColor
import ai.intelli.ui.settings.search.SearchableSetting
import ai.intelli.ui.settings.search.searchableSetting
import kotlinx.coroutines.launch

/** Settings -> ACP Agents: manage ACP presets, custom CLI profiles, 1-tap installers, terminal login, live handshake testing, and registry discovery. */
@Composable
fun AcpSettingsScreen(onOpenTerminal: () -> Unit = {}) {
    val context = LocalContext.current
    val backend = ChatViewModelHolder.peek()?.acpBackend ?: return
    val profiles by backend.profiles.collectAsState()
    val status by backend.status.collectAsState()
    val selectedId by backend.selectedProfileId.collectAsState()
    val autoApprove by backend.prefs.autoApprove.collectAsState()
    val installJob by backend.installJob.collectAsState()
    val profileErrors by backend.profileErrors.collectAsState()
    val scope = rememberCoroutineScope()

    var editingProfile by remember { mutableStateOf<AcpProfile?>(null) }
    var showRegistry by remember { mutableStateOf(false) }
    var probeMessages by remember { mutableStateOf<Map<String, Pair<Boolean, String>>>(emptyMap()) }
    var probingId by remember { mutableStateOf<String?>(null) }
    var restartingId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        backend.refreshInstallJob()
        backend.refreshStatus()
    }

    val runningKeys = status?.running_profiles?.keys.orEmpty()
    val jobRunning = installJob?.running == true

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SettingsCardRow {
            Column(Modifier.padding(16.dp)) {
                Row(
                    Modifier.searchableSetting(SettingsSection.ACP, L.acp.settings.title, keywords = "agent client protocol gemini qwen kimi goose custom cli"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Outlined.Hub, null, tint = AcpAccent, modifier = Modifier.size(24.dp))
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f)) {
                        Text(L.acp.settings.title, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        Text(
                            L.acp.settings.subtitle,
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = { scope.launch { backend.refreshStatus() } }) {
                        Icon(Icons.Outlined.Refresh, L.common.refresh, tint = AcpAccent)
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { editingProfile = AcpProfile(id = "", name = "", command = "", args = emptyList()) },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = AcpAccent, contentColor = Color.White),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .searchableSetting(SettingsSection.ACP, L.acp.settings.addCustomAgent, keywords = "custom cli command args env")
                    ) {
                        Icon(Icons.Outlined.Add, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text(L.acp.settings.addCustomAgent, fontSize = 12.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    OutlinedButton(
                        onClick = { showRegistry = true },
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .searchableSetting(SettingsSection.ACP, L.acp.settings.browseRegistry, keywords = "registry discover install")
                    ) {
                        Icon(Icons.Outlined.Explore, null, Modifier.size(16.dp), tint = AcpAccent)
                        Spacer(Modifier.width(5.dp))
                        Text(L.acp.settings.browseRegistry, fontSize = 12.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }

        SearchableSetting(
            SettingsSection.ACP,
            L.acp.settings.autoApprovePermissions,
            hint = L.acp.settings.autoApproveSubtitle,
            keywords = "auto approve tools permissions"
        ) {
            SettingsCardRow {
                SettingsSwitch(
                    title = L.acp.settings.autoApprovePermissions,
                    checked = autoApprove,
                    onChange = { backend.prefs.setAutoApprove(it) },
                    hint = L.acp.settings.autoApproveSubtitle
                )
            }
        }

        installJob?.let { j ->
            val jobAgentName = profiles.firstOrNull { it.id == j.profile_id }?.name ?: j.profile_id.ifBlank { L.common.acpAgents }
            val jobStatus = when {
                j.running -> L.common.installing
                j.exit_code == 0 -> L.common.done
                else -> L.agent.acpChatBackend.error
            }
            SettingsCardRow {
                Column(Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (j.running) {
                            CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = AcpAccent)
                        }
                        Text(
                            L.acp.settings.installJobStatus(jobAgentName, jobStatus),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (!j.running && j.exit_code != 0) MaterialTheme.colorScheme.error else AcpAccent
                        )
                    }
                    if (j.log.isNotBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            j.log.trim().lines().takeLast(12).joinToString("\n"),
                            fontSize = 10.5.sp,
                            fontFamily = FontFamily.Monospace,
                            lineHeight = 14.sp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f))
                                .padding(8.dp)
                        )
                    }
                }
            }
        }

        Text(
            L.acp.settings.configuredAgents,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .padding(top = 4.dp)
                .searchableSetting(SettingsSection.ACP, L.acp.settings.configuredAgents, keywords = "profiles handshake restart")
        )

        profiles.forEach { profile ->
            val isSelected = profile.id == selectedId
            val isRunning = profile.id in runningKeys
            val probeResult = probeMessages[profile.id]
            val startError = profileErrors[profile.id]
            val installingThis = jobRunning && installJob?.profile_id == profile.id
            val badgeLabel: String
            val badgeColor: Color
            when {
                profile.compat_status == "mcp_only" -> {
                    badgeLabel = L.acp.settings.mcpOnlyBadge
                    badgeColor = MaterialTheme.colorScheme.error
                }
                profile.isIncompatible -> {
                    badgeLabel = L.acp.settings.unsupportedBadge
                    badgeColor = MaterialTheme.colorScheme.error
                }
                profile.installed -> {
                    badgeLabel = L.acp.settings.installedBadge
                    badgeColor = QuotaGreen
                }
                profile.isInstallable -> {
                    badgeLabel = L.acp.settings.installableBadge
                    badgeColor = AcpAccent
                }
                else -> {
                    badgeLabel = L.acp.settings.missingBadge
                    badgeColor = MaterialTheme.colorScheme.error
                }
            }
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = settingsCardColor(),
                border = if (isSelected) BorderStroke(1.dp, AcpAccent.copy(alpha = 0.65f)) else null,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .clickable { backend.selectProfile(profile.id) }
            ) {
                Column(Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(profile.name, fontSize = 14.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                StatusTag(text = badgeLabel, color = badgeColor)
                                if (isRunning) {
                                    StatusTag(text = L.acp.settings.runningBadge, color = AcpAccent)
                                }
                            }
                            if (profile.description.isNotBlank()) {
                                Text(
                                    profile.description,
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        if (isSelected) {
                            Icon(Icons.Outlined.CheckCircle, null, tint = AcpAccent, modifier = Modifier.size(20.dp))
                        }
                    }

                    Spacer(Modifier.height(6.dp))
                    Text(
                        "${profile.command} ${profile.args.joinToString(" ")}".trim(),
                        fontSize = 11.5.sp,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f))
                            .padding(horizontal = 8.dp, vertical = 5.dp)
                    )

                    val noteMsg = startError ?: profile.compat_reason.takeIf { it.isNotBlank() && (!profile.installed || profile.isIncompatible) }
                    if (noteMsg != null) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            noteMsg,
                            fontSize = 11.5.sp,
                            lineHeight = 15.sp,
                            color = if (startError != null || profile.isIncompatible) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.68f)
                        )
                    }

                    if (probeResult != null) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            probeResult.second,
                            fontSize = 11.5.sp,
                            color = if (probeResult.first) QuotaGreen else MaterialTheme.colorScheme.error
                        )
                    }

                    Spacer(Modifier.height(8.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (!profile.installed && profile.isInstallable) {
                            Button(
                                onClick = { backend.startInstall(profile) },
                                enabled = !jobRunning,
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = AcpAccent, contentColor = Color.White),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                if (installingThis) {
                                    CircularProgressIndicator(Modifier.size(13.dp), strokeWidth = 1.5.dp, color = Color.White)
                                    Spacer(Modifier.width(5.dp))
                                } else {
                                    Icon(Icons.Outlined.Download, null, Modifier.size(14.dp))
                                    Spacer(Modifier.width(4.dp))
                                }
                                Text(
                                    when {
                                        installingThis -> L.acp.settings.installingAgent
                                        profile.compat_reason.contains("Linux binary", ignoreCase = true) -> L.acp.settings.switchToLinuxBinary
                                        else -> L.acp.settings.installAgent
                                    },
                                    fontSize = 12.sp
                                )
                            }
                        }

                        if (profile.installed && profile.login_command.isNotBlank()) {
                            OutlinedButton(
                                onClick = {
                                    LocalTerminalManager.createNewSession(
                                        context = context,
                                        initialCommand = profile.login_command,
                                        sessionTitle = profile.name
                                    )
                                    onOpenTerminal()
                                },
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Outlined.Login, null, Modifier.size(14.dp), tint = AcpAccent)
                                Spacer(Modifier.width(4.dp))
                                Text(L.acp.settings.loginInTerminal, fontSize = 12.sp)
                            }
                        }

                        OutlinedButton(
                            onClick = {
                                probingId = profile.id
                                scope.launch {
                                    val res = backend.client.probe(profile.command, profile.args, profile.env, profile.id, profile.archive_cmd)
                                    val msg = res.fold(
                                        onSuccess = { p ->
                                            if (p.success) {
                                                val info = p.init_info?.obj()?.o("agentInfo")
                                                val name = info?.str("title") ?: info?.str("name") ?: profile.name
                                                true to L.acp.settings.handshakeSuccess(name, p.protocol_version)
                                            } else {
                                                val detail = listOfNotNull(
                                                    p.error?.takeIf { it.isNotBlank() },
                                                    p.logs.lastOrNull()?.takeIf { ln -> p.error?.contains(ln) != true }
                                                ).joinToString(" · ").ifBlank { L.agent.acpChatBackend.error }
                                                false to L.acp.settings.probeFailed(detail)
                                            }
                                        },
                                        onFailure = { e -> false to L.acp.settings.probeFailed(e.message ?: L.agent.acpChatBackend.error) }
                                    )
                                    probeMessages = probeMessages + (profile.id to msg)
                                    probingId = null
                                    backend.refreshStatus()
                                }
                            },
                            enabled = probingId != profile.id,
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            if (probingId == profile.id) {
                                CircularProgressIndicator(Modifier.size(13.dp), strokeWidth = 1.5.dp, color = AcpAccent)
                                Spacer(Modifier.width(5.dp))
                            } else {
                                Icon(Icons.Outlined.PlayArrow, null, Modifier.size(14.dp))
                                Spacer(Modifier.width(4.dp))
                            }
                            Text(if (probingId == profile.id) L.acp.settings.testingHandshake else L.acp.settings.testHandshake, fontSize = 12.sp)
                        }

                        if (isRunning) {
                            OutlinedButton(
                                onClick = {
                                    restartingId = profile.id
                                    scope.launch {
                                        backend.client.restartProfile(profile.id)
                                        backend.refreshStatus()
                                        restartingId = null
                                    }
                                },
                                enabled = restartingId != profile.id,
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text(L.acp.settings.restartAgent, fontSize = 12.sp)
                            }
                        }

                        IconButton(onClick = { editingProfile = profile }, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Outlined.Edit, L.common.edit, Modifier.size(17.dp))
                        }

                        if (!profile.preset) {
                            IconButton(
                                onClick = {
                                    scope.launch {
                                        backend.deleteProfile(profile.id).onFailure { err ->
                                            AppToastHelper.showToast(err.message ?: L.agent.acpChatBackend.error, ChatToastType.ERROR)
                                        }
                                    }
                                },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(Icons.Outlined.DeleteOutline, L.common.delete, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(17.dp))
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }

    editingProfile?.let { initial ->
        AcpProfileEditDialog(
            initial = initial,
            backend = backend,
            onDismiss = { editingProfile = null },
            onSaved = { saved ->
                editingProfile = null
                backend.selectProfile(saved.id)
            }
        )
    }

    if (showRegistry) {
        AcpRegistryDialog(
            backend = backend,
            onDismiss = { showRegistry = false },
            onAdded = { added ->
                showRegistry = false
                backend.selectProfile(added.id)
            }
        )
    }
}

@Composable
private fun StatusTag(text: String, color: Color) {
    Box(
        Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(color.copy(alpha = 0.14f))
            .border(BorderStroke(0.8.dp, color.copy(alpha = 0.4f)), RoundedCornerShape(6.dp))
            .padding(horizontal = 6.dp, vertical = 2.dp)
    ) {
        Text(text, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = color, maxLines = 1)
    }
}

@Composable
private fun AcpProfileEditDialog(
    initial: AcpProfile,
    backend: AcpChatBackend,
    onDismiss: () -> Unit,
    onSaved: (AcpProfile) -> Unit
) {
    val isNew = initial.id.isBlank()
    var idText by remember { mutableStateOf(initial.id) }
    var autoId by remember { mutableStateOf(isNew && initial.id.isBlank()) }
    var name by remember { mutableStateOf(initial.name) }
    var command by remember { mutableStateOf(initial.command) }
    var argsText by remember { mutableStateOf(initial.args.joinToString(" ")) }
    var envText by remember { mutableStateOf(initial.env.entries.joinToString("\n") { "${it.key}=${it.value}" }) }
    var saving by remember { mutableStateOf(false) }
    var probing by remember { mutableStateOf(false) }
    var statusMsg by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    val scope = rememberCoroutineScope()

    fun parsedArgs(): List<String> =
        argsText.trim().split(Regex("\\s+")).filter { it.isNotBlank() }

    fun parsedEnv(): Map<String, String> = buildMap {
        envText.lines().forEach { line ->
            val idx = line.indexOf('=')
            if (idx > 0) {
                val k = line.substring(0, idx).trim()
                val v = line.substring(idx + 1).trim()
                if (k.isNotBlank()) put(k, v)
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isNew) L.acp.settings.addCustomAgent else L.acp.settings.editProfile, fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        if (autoId) {
                            idText = it.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-')
                        }
                    },
                    label = { Text(L.acp.settings.profileName) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = idText,
                    onValueChange = {
                        if (isNew) {
                            autoId = false
                            idText = it
                        }
                    },
                    enabled = isNew,
                    label = { Text(L.acp.settings.profileIdLabel) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = command,
                    onValueChange = { command = it },
                    label = { Text(L.acp.settings.commandLabel) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = argsText,
                    onValueChange = { argsText = it },
                    label = { Text(L.acp.settings.argsLabel) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = envText,
                    onValueChange = { envText = it },
                    label = { Text(L.acp.settings.envLabel) },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(
                    onClick = {
                        probing = true
                        scope.launch {
                            val res = backend.client.probe(command.trim(), parsedArgs(), parsedEnv(), idText.trim().takeIf { !isNew })
                            statusMsg = res.fold(
                                onSuccess = { p ->
                                    if (p.success) {
                                        val info = p.init_info?.obj()?.o("agentInfo")
                                        val title = info?.str("title") ?: info?.str("name") ?: name.ifBlank { command }
                                        true to L.acp.settings.handshakeSuccess(title, p.protocol_version)
                                    } else {
                                        false to L.acp.settings.probeFailed(p.error ?: L.agent.acpChatBackend.error)
                                    }
                                },
                                onFailure = { e -> false to L.acp.settings.probeFailed(e.message ?: L.agent.acpChatBackend.error) }
                            )
                            probing = false
                        }
                    },
                    enabled = !probing && command.isNotBlank()
                ) {
                    Text(if (probing) L.acp.settings.testingHandshake else L.acp.settings.testHandshake)
                }
                statusMsg?.let { (ok, msg) ->
                    Text(msg, fontSize = 12.sp, color = if (ok) QuotaGreen else MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanId = idText.trim().ifBlank {
                        name.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-').ifBlank { "custom-acp" }
                    }
                    val profile = initial.copy(
                        id = cleanId,
                        name = name.trim().ifBlank { cleanId },
                        command = command.trim(),
                        args = parsedArgs(),
                        env = parsedEnv(),
                        enabled = true
                    )
                    saving = true
                    scope.launch {
                        val res = backend.saveProfile(profile)
                        saving = false
                        res.onSuccess { onSaved(profile) }
                            .onFailure { statusMsg = false to (it.message ?: L.agent.acpChatBackend.error) }
                    }
                },
                enabled = !saving && command.isNotBlank() && name.isNotBlank()
            ) {
                Text(L.common.save)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(L.common.cancel) }
        }
    )
}

@Composable
private fun AcpRegistryDialog(
    backend: AcpChatBackend,
    onDismiss: () -> Unit,
    onAdded: (AcpProfile) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var agents by remember { mutableStateOf<List<AcpRegistryAgent>>(emptyList()) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        loading = true
        backend.client.browseRegistry("").fold(
            onSuccess = { agents = it; error = null },
            onFailure = { error = it.message }
        )
        loading = false
    }

    val filtered = remember(agents, query) {
        val q = query.trim().lowercase()
        if (q.isBlank()) agents else agents.filter {
            it.name.lowercase().contains(q) ||
                it.id.lowercase().contains(q) ||
                it.description.lowercase().contains(q) ||
                it.install_package.lowercase().contains(q)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(L.acp.settings.browseRegistry, fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.fillMaxWidth().heightIn(max = 460.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text(L.acp.settings.registrySearch) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                when {
                    loading -> Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.Center) {
                        CircularProgressIndicator(color = AcpAccent, modifier = Modifier.size(24.dp))
                    }
                    error != null -> Text(error.orEmpty(), fontSize = 12.sp, color = MaterialTheme.colorScheme.error)
                    filtered.isEmpty() -> Text(L.acp.settings.noRegistryMatches, fontSize = 12.5.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                    else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(filtered, key = { it.id }) { item ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(
                                    1.dp,
                                    if (item.isIncompatible) MaterialTheme.colorScheme.error.copy(alpha = 0.25f)
                                    else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
                                )
                            ) {
                                Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Text(item.name, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            when {
                                                item.installed -> StatusTag(L.acp.settings.installedBadge, QuotaGreen)
                                                item.compat_status == "mcp_only" -> StatusTag(L.acp.settings.mcpOnlyBadge, MaterialTheme.colorScheme.error)
                                                item.isIncompatible -> StatusTag(L.acp.settings.unsupportedBadge, MaterialTheme.colorScheme.error)
                                                item.isInstallable -> StatusTag(L.acp.settings.installableBadge, AcpAccent)
                                            }
                                        }
                                        if (item.description.isNotBlank()) {
                                            Text(item.description, fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                                        }
                                        if (item.compat_reason.isNotBlank()) {
                                            Text(
                                                item.compat_reason,
                                                fontSize = 10.5.sp,
                                                lineHeight = 14.sp,
                                                color = if (item.isIncompatible) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        val cmdPreview = "${item.command} ${item.args.joinToString(" ")}".trim()
                                        if (cmdPreview.isNotBlank()) {
                                            Text(
                                                cmdPreview,
                                                fontSize = 10.5.sp,
                                                fontFamily = FontFamily.Monospace,
                                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    TextButton(
                                        onClick = {
                                            val profile = item.toProfile()
                                            scope.launch {
                                                backend.saveProfile(profile).onSuccess {
                                                    if (item.isInstallable && !item.installed) {
                                                        backend.startInstall(profile)
                                                    }
                                                    onAdded(profile)
                                                }.onFailure { err ->
                                                    AppToastHelper.showToast(err.message ?: L.agent.acpChatBackend.error, ChatToastType.ERROR)
                                                }
                                            }
                                        }
                                    ) {
                                        Text(
                                            if (item.isInstallable && !item.installed) L.acp.settings.addAndInstall else L.common.add,
                                            color = if (item.isIncompatible) MaterialTheme.colorScheme.error else AcpAccent
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(L.common.cancel) } }
    )
}
