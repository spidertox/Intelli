package ai.intelli.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.CallSplit
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ai.intelli.data.agent.claude.ClaudeStatus
import ai.intelli.data.agent.local.LocalState
import ai.intelli.data.remote.BridgeInfo
import ai.intelli.data.remote.PromptExpansion
import ai.intelli.data.remote.SystemStatus
import ai.intelli.domain.handoff.CrossAgentHandoff
import ai.intelli.domain.model.AgentKind
import ai.intelli.domain.model.Conversation
import ai.intelli.domain.model.ModelQuota
import ai.intelli.i18n.L
import ai.intelli.ui.agents.acpStatusEntry
import ai.intelli.ui.agents.agyNotInstalled
import ai.intelli.ui.agents.agyStatusEntry
import ai.intelli.ui.agents.claudeStatusEntry
import ai.intelli.ui.agents.codexStatusEntry
import ai.intelli.ui.agents.dshStatusEntry
import ai.intelli.ui.agents.openCodeStatusEntry
import ai.intelli.ui.chat.ChatViewModel
import ai.intelli.ui.chat.HandoffRequestState
import ai.intelli.ui.models.quotaLeftColor

/** Provided inside the active chat feed so inline quota/rate-limit error cards can launch handoff. */
val LocalOnContinueInAnotherAgent = staticCompositionLocalOf<(() -> Unit)?>(defaultFactory = { null })

private data class HandoffTargetOption(
    val agent: AgentKind,
    val statusLabel: String,
    val statusColor: Color,
    val isReady: Boolean,
    val quota: ModelQuota?
)

/** Host modal sheet for Cross-Agent Handoff, scoped independently of ChatScreen lambdas. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CrossAgentHandoffSheetHost(viewModel: ChatViewModel) {
    val request by viewModel.handoffRequest.collectAsState()
    val currentRequest = request ?: return

    val enabledAgents by viewModel.enabledAgents.collectAsState()
    val agyState by viewModel.systemConnectionState.collectAsState()
    val agyAuth by viewModel.agyAuthInfo.collectAsState()
    val agyBusy by viewModel.isAuthBusy.collectAsState()
    val agyCli by BridgeInfo.agyCli.collectAsState()
    val agyQuotas by viewModel.agyBackend.quotas.collectAsState()
    val agyModelId by viewModel.agyBackend.selectedModelId.collectAsState()
    val claudeState by viewModel.claudeAccount.state.collectAsState()
    val claudeStatus by viewModel.claudeAccount.status.collectAsState()
    val claudeQuotas by viewModel.claudeQuotas.collectAsState()
    val claudeProviders by viewModel.claudeBackend.providers.collectAsState()
    val claudeHasCustomModels = claudeProviders.any { it.models.isNotEmpty() }
    val openCodeState by viewModel.openCodeBackend.state.collectAsState()
    val openCodeStatus by viewModel.openCodeBackend.status.collectAsState()
    val codexState by viewModel.codexBackend.state.collectAsState()
    val codexStatus by viewModel.codexBackend.status.collectAsState()
    val codexAccount by viewModel.codexBackend.account.collectAsState()
    val codexQuotas by viewModel.codexQuotas.collectAsState()
    val codexProviders by viewModel.codexBackend.providers.collectAsState()
    val codexHasCustomModels = codexProviders.any { it.models.isNotEmpty() }
    val dshState by viewModel.dshBackend.state.collectAsState()
    val dshStatus by viewModel.dshBackend.status.collectAsState()
    val localState by viewModel.localBackend.state.collectAsState()
    val acpState by viewModel.acpBackend.state.collectAsState()
    val acpStatus by viewModel.acpBackend.status.collectAsState()
    val acpProfiles by viewModel.acpBackend.profiles.collectAsState()
    val acpProfileId by viewModel.acpBackend.selectedProfileId.collectAsState()
    val acpSelectedProfile = remember(acpProfiles, acpProfileId) {
        acpProfiles.firstOrNull { it.id == acpProfileId } ?: acpProfiles.firstOrNull { it.installed && it.enabled }
    }

    val targets = remember(
        currentRequest.sourceConversation.agent,
        enabledAgents,
        agyState,
        agyAuth,
        agyBusy,
        agyCli,
        agyQuotas,
        agyModelId,
        claudeState,
        claudeStatus,
        claudeQuotas,
        claudeHasCustomModels,
        openCodeState,
        openCodeStatus,
        codexState,
        codexStatus,
        codexAccount,
        codexQuotas,
        codexHasCustomModels,
        dshState,
        dshStatus,
        localState,
        acpState,
        acpStatus,
        acpSelectedProfile
    ) {
        buildTargetOptions(
            sourceAgent = currentRequest.sourceConversation.agent,
            enabledAgents = enabledAgents,
            agyEntry = agyStatusEntry(
                state = agyState,
                authInfo = agyAuth,
                isAuthBusy = agyBusy,
                inStartupGrace = false,
                serverRestarting = false,
                onSignIn = {},
                onCheckAuth = {},
                onRetry = {},
                onRestartServer = {},
                notInstalled = agyNotInstalled(agyState, agyCli)
            ),
            agyQuota = agyQuotas.firstOrNull { it.modelId == agyModelId } ?: agyQuotas.firstOrNull(),
            claudeEntry = claudeStatusEntry(
                state = claudeState,
                status = claudeStatus,
                hasCustomModels = claudeHasCustomModels,
                error = null,
                serverRestarting = false,
                onSignIn = {},
                onSetup = {},
                onRestartServer = {},
                onRetry = {}
            ),
            claudeQuota = claudeQuotas.firstOrNull(),
            openCodeEntry = openCodeStatusEntry(
                state = openCodeState,
                status = openCodeStatus,
                serverRestarting = false,
                onSetup = {},
                onRestartServer = {},
                onRetry = {}
            ),
            codexEntry = codexStatusEntry(
                state = codexState,
                status = codexStatus,
                account = codexAccount,
                hasCustomModels = codexHasCustomModels,
                serverRestarting = false,
                onSetup = {},
                onSignIn = {},
                onRestartServer = {},
                onRetry = {}
            ),
            codexQuota = codexQuotas.firstOrNull(),
            dshEntry = dshStatusEntry(
                state = dshState,
                status = dshStatus,
                serverRestarting = false,
                onSetup = {},
                onRestartServer = {},
                onRetry = {}
            ),
            localState = localState,
            acpEntry = acpStatusEntry(
                state = acpState,
                status = acpStatus,
                selectedProfile = acpSelectedProfile,
                serverRestarting = false,
                onSetup = {},
                onRestartServer = {},
                onRetry = {}
            )
        )
    }

    CrossAgentHandoffSheet(
        request = currentRequest,
        workspacePath = remember(currentRequest.sourceConversation) {
            viewModel.resolveWorkspaceForHandoff(currentRequest.sourceConversation)
        },
        targets = targets,
        onPreview = { target, followUp ->
            viewModel.previewHandoff(
                source = currentRequest.sourceConversation,
                targetAgent = target,
                history = currentRequest.messages,
                followUpPrompt = followUp
            )
        },
        onExecute = { target, followUp, sendNow ->
            viewModel.executeHandoff(target, followUp, sendNow)
        },
        onDismiss = { viewModel.dismissHandoff() }
    )
}

/** Dismissible chip above ChatInputBar showing pending handoff context when reviewing in composer. */
@Composable
fun PendingHandoffChip(
    viewModel: ChatViewModel,
    modifier: Modifier = Modifier
) {
    val pending by viewModel.pendingHandoff.collectAsState()
    val current by viewModel.currentConversation.collectAsState()
    val conversationError by viewModel.conversationError.collectAsState()
    val enabledAgents by viewModel.enabledAgents.collectAsState()
    val messages by viewModel.messages.collectAsState()
    val active = pending?.takeIf { it.targetConversationId == current?.id }
    val showQuotaStrip = active == null &&
        current != null &&
        messages.isNotEmpty() &&
        enabledAgents.any { it != current?.agent } &&
        CrossAgentHandoff.isQuotaOrRateLimitError("", conversationError.orEmpty())

    AnimatedVisibility(
        visible = active != null || showQuotaStrip,
        enter = expandVertically() + fadeIn(),
        exit = shrinkVertically() + fadeOut(),
        modifier = modifier
    ) {
        if (active != null) {
            val handoff = active
            val accent = handoff.sourceAgent.accent()
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                shape = RoundedCornerShape(12.dp),
                color = accent.copy(alpha = 0.1f),
                border = BorderStroke(1.dp, accent.copy(alpha = 0.35f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 10.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.CallSplit,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = L.components.crossAgentHandoff.handoffAttached(
                                handoff.sourceAgent.label(),
                                handoff.selectedTurns
                            ),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        handoff.workspacePath?.let { ws ->
                            Text(
                                text = shortenWorkspacePath(ws),
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    IconButton(
                        onClick = { viewModel.clearPendingHandoff() },
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = L.components.crossAgentHandoff.removeHandoffContext,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }
        } else if (showQuotaStrip) {
            Surface(
                onClick = { viewModel.requestHandoff(current) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.35f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.CallSplit,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = conversationError.orEmpty(),
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = L.common.continueInAnotherAgent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

/** Shown on full-screen error states when another enabled agent can pick up the chat. */
@Composable
fun QuotaErrorHandoffButton(
    viewModel: ChatViewModel,
    errorMessage: String?,
    currentConv: Conversation?
) {
    val enabledAgents by viewModel.enabledAgents.collectAsState()
    val conv = currentConv ?: return
    val canSwitch = enabledAgents.any { it != conv.agent } &&
        CrossAgentHandoff.isQuotaOrRateLimitError("", errorMessage.orEmpty())
    if (!canSwitch) return

    Spacer(modifier = Modifier.height(10.dp))
    OutlinedButton(
        onClick = { viewModel.requestHandoff(conv) },
        shape = RoundedCornerShape(10.dp)
    ) {
        Icon(
            imageVector = Icons.AutoMirrored.Filled.CallSplit,
            contentDescription = null,
            modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(L.common.continueInAnotherAgent, fontSize = 13.5.sp)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CrossAgentHandoffSheet(
    request: HandoffRequestState,
    workspacePath: String?,
    targets: List<HandoffTargetOption>,
    onPreview: (AgentKind, String) -> CrossAgentHandoff.HandoffResult,
    onExecute: (AgentKind, String, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val source = request.sourceConversation
    val sheetState = rememberExpandedSheetState()
    var selectedTarget by remember(source.id, targets.map { it.agent }) {
        mutableStateOf(targets.firstOrNull()?.agent)
    }
    var followUpText by remember(source.id) {
        mutableStateOf(request.initialFollowUp)
    }
    val preview = remember(source.id, selectedTarget, request.messages, followUpText) {
        selectedTarget?.let { target ->
            onPreview(target, followUpText.ifBlank { L.components.crossAgentHandoff.defaultFollowUp })
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(bottom = 22.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                    modifier = Modifier.size(34.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.CallSplit,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = L.common.continueInAnotherAgent,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = L.components.crossAgentHandoff.pickAgentSubtitle,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        lineHeight = 16.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Source context + workspace + token budget card
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = source.agent.accent().copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = L.components.crossAgentHandoff.fromAgent(source.agent.label()),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = source.agent.accent(),
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                        if (preview != null && !request.isLoadingMessages) {
                            val budgetLabel = when {
                                preview.totalTurns == 0 -> null
                                preview.omittedTurns > 0 -> L.components.crossAgentHandoff.contextBudgetSummary(
                                    preview.selectedTurns,
                                    preview.totalTurns,
                                    formatTokenCount(preview.estimatedTokens)
                                )
                                else -> L.components.crossAgentHandoff.fullContextSummary(
                                    preview.totalTurns,
                                    formatTokenCount(preview.estimatedTokens)
                                )
                            }
                            if (budgetLabel != null) {
                                Text(
                                    text = budgetLabel,
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = PromptExpansion.cleanTitle(source.title).ifBlank { L.common.untitled },
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    Spacer(modifier = Modifier.height(5.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Outlined.FolderOpen,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (!workspacePath.isNullOrBlank()) {
                                L.components.crossAgentHandoff.workspacePath(shortenWorkspacePath(workspacePath))
                            } else {
                                L.components.crossAgentHandoff.noWorkspaceNote
                            },
                            fontSize = 11.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    if (request.isLoadingMessages) {
                        Spacer(modifier = Modifier.height(8.dp))
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = L.components.crossAgentHandoff.loadingHistory,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else if (!request.loadError.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = request.loadError,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.error
                        )
                    } else if (preview?.totalTurns == 0) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = L.components.crossAgentHandoff.emptyHistoryNote,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = L.components.crossAgentHandoff.targetAgent,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(8.dp))

            if (targets.isEmpty()) {
                Text(
                    text = L.components.crossAgentHandoff.noOtherEnabledAgents,
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    targets.forEach { target ->
                        TargetAgentRow(
                            option = target,
                            selected = target.agent == selectedTarget,
                            onClick = { selectedTarget = target.agent }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            OutlinedTextField(
                value = followUpText,
                onValueChange = { followUpText = it },
                label = { Text(L.components.crossAgentHandoff.instructionForAgent, fontSize = 12.sp) },
                placeholder = { Text(L.components.crossAgentHandoff.defaultFollowUp, fontSize = 13.sp) },
                maxLines = 4,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(14.dp))
            val canProceed = selectedTarget != null && !request.isLoadingMessages
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = { selectedTarget?.let { onExecute(it, followUpText, false) } },
                    enabled = canProceed,
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Outlined.EditNote, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(L.components.crossAgentHandoff.reviewInComposer, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Button(
                    onClick = { selectedTarget?.let { onExecute(it, followUpText, true) } },
                    enabled = canProceed,
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(L.components.crossAgentHandoff.handOffAndSend, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

@Composable
private fun TargetAgentRow(
    option: HandoffTargetOption,
    selected: Boolean,
    onClick: () -> Unit
) {
    val accent = option.agent.accent()
    val borderColor = if (selected) accent else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
    val bgColor = if (selected) accent.copy(alpha = 0.1f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f)

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = bgColor,
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(modifier = Modifier.size(36.dp)) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(if (selected) accent else accent.copy(alpha = 0.15f))
                ) {
                    val letters = option.agent.badgeLetters()
                    val tint = if (selected) Color.White else accent
                    if (letters != null) {
                        Text(text = letters, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = tint, maxLines = 1)
                    } else {
                        Icon(Icons.Outlined.PhoneAndroid, contentDescription = null, tint = tint, modifier = Modifier.size(17.dp))
                    }
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(1.5.dp)
                        .clip(CircleShape)
                        .background(option.statusColor)
                )
            }

            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = option.agent.label(),
                    fontSize = 14.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = option.statusLabel,
                    fontSize = 11.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            val quota = option.quota
            val left = quota?.pillRemaining
            val pctText = quota?.pillText
            if (quota != null && left != null && pctText != null) {
                val qColor = quotaLeftColor(left)
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = qColor.copy(alpha = 0.14f)
                ) {
                    Text(
                        text = if (left <= 0.0001f) {
                            L.components.crossAgentHandoff.quotaReached
                        } else {
                            L.components.crossAgentHandoff.quotaLeftValue(
                                if (quota.pillIsWeekly) "7d $pctText" else pctText
                            )
                        },
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = qColor,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
            }

            if (selected) {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = L.common.selected,
                    tint = accent,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

private fun buildTargetOptions(
    sourceAgent: AgentKind,
    enabledAgents: Set<AgentKind>,
    agyEntry: ai.intelli.ui.agents.AgentStatusEntry,
    agyQuota: ModelQuota?,
    claudeEntry: ai.intelli.ui.agents.AgentStatusEntry,
    claudeQuota: ModelQuota?,
    openCodeEntry: ai.intelli.ui.agents.AgentStatusEntry,
    codexEntry: ai.intelli.ui.agents.AgentStatusEntry,
    codexQuota: ModelQuota?,
    dshEntry: ai.intelli.ui.agents.AgentStatusEntry,
    localState: LocalState,
    acpEntry: ai.intelli.ui.agents.AgentStatusEntry
): List<HandoffTargetOption> {
    val localColor = when (localState) {
        LocalState.READY -> SystemStatus.READY.dotColor
        LocalState.CHECKING -> SystemStatus.STARTING.dotColor
        LocalState.OFFLINE, LocalState.UNAVAILABLE -> SystemStatus.OFFLINE.dotColor
        else -> ClaudeStatus.ERROR.dotColor
    }
    return AgentKind.entries
        .filter { it != sourceAgent && it in enabledAgents }
        .map { agent ->
            when (agent) {
                AgentKind.AGY -> HandoffTargetOption(agent, agyEntry.label, agyEntry.color, agyEntry.isReady, agyQuota)
                AgentKind.CLAUDE -> HandoffTargetOption(agent, claudeEntry.label, claudeEntry.color, claudeEntry.isReady, claudeQuota)
                AgentKind.OPENCODE -> HandoffTargetOption(agent, openCodeEntry.label, openCodeEntry.color, openCodeEntry.isReady, null)
                AgentKind.CODEX -> HandoffTargetOption(agent, codexEntry.label, codexEntry.color, codexEntry.isReady, codexQuota)
                AgentKind.DSH -> HandoffTargetOption(agent, dshEntry.label, dshEntry.color, dshEntry.isReady, null)
                AgentKind.LOCAL -> HandoffTargetOption(agent, localState.label, localColor, localState == LocalState.READY, null)
                AgentKind.ACP -> HandoffTargetOption(agent, acpEntry.label, acpEntry.color, acpEntry.isReady, null)
            }
        }
        .sortedWith(
            compareByDescending<HandoffTargetOption> { it.isReady }
                .thenByDescending { (it.quota?.pillRemaining ?: 1f) > 0.0001f }
                .thenBy { it.agent.ordinal }
        )
}

private fun shortenWorkspacePath(path: String): String {
    val clean = path.trimEnd('/')
    val parts = clean.split('/').filter { it.isNotBlank() }
    return if (parts.size <= 2) clean else "…/${parts.takeLast(2).joinToString("/")}"
}

private fun formatTokenCount(tokens: Int): String =
    if (tokens >= 1000) String.format(java.util.Locale.US, "%.1fK", tokens / 1000f) else tokens.toString()
