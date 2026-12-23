package ai.intelli.ui.components

import ai.intelli.domain.model.AgentKind

/**
 * How the active agent backend handles user messages submitted while a turn is already running
 * (or while background agent work is active).
 */
enum class MidTurnSendMode {
    /** Accepts mid-turn prompts via an internal queue or tool-boundary injection (`AGY`, `CLAUDE`, `CODEX`, `OPENCODE`). */
    QUEUE,

    /** Does not expose a mid-turn queue; sending must wait until the active turn finishes (`LOCAL`, `ACP`). */
    BLOCKED
}

enum class SecondaryActionKind {
    NONE,
    SEND_IDLE,
    QUEUE_ACTIVE,
    SEND_BLOCKED_BUSY,
    VOICE_NOTE,
    DISABLED_SEND
}

data class ChatInputActionCluster(
    val showStop: Boolean,
    val secondaryAction: SecondaryActionKind,
    val secondaryEnabled: Boolean
)

/** Maps each [AgentKind] to its mid-turn message dispatch policy. */
fun midTurnSendModeOf(agent: AgentKind, queueEnabled: Boolean = false): MidTurnSendMode = when (agent) {
    AgentKind.AGY, AgentKind.CLAUDE, AgentKind.CODEX, AgentKind.OPENCODE, AgentKind.DSH -> MidTurnSendMode.QUEUE
    AgentKind.LOCAL, AgentKind.ACP -> if (queueEnabled) MidTurnSendMode.QUEUE else MidTurnSendMode.BLOCKED
}

/**
 * Computes which trailing actions (`Stop`, `Send/Queue`, `Voice Note`) should appear in [ChatInputBar]
 * when audio recording is not active. Keeps `Stop` reachable throughout any active turn even when
 * the user has typed draft text or attached files.
 */
fun resolveChatInputActionCluster(
    isStreaming: Boolean,
    isBackgroundActive: Boolean,
    midTurnSendMode: MidTurnSendMode,
    canSend: Boolean,
    isAuth: Boolean,
    isOnline: Boolean,
    attachmentsBusy: Boolean,
    voiceEnabled: Boolean,
    voiceNotesEnabled: Boolean
): ChatInputActionCluster {
    if (!canSend) {
        return when {
            isStreaming -> ChatInputActionCluster(
                showStop = true,
                secondaryAction = SecondaryActionKind.NONE,
                secondaryEnabled = false
            )
            !voiceEnabled || !voiceNotesEnabled -> ChatInputActionCluster(
                showStop = false,
                secondaryAction = SecondaryActionKind.DISABLED_SEND,
                secondaryEnabled = false
            )
            else -> ChatInputActionCluster(
                showStop = false,
                secondaryAction = SecondaryActionKind.VOICE_NOTE,
                secondaryEnabled = true
            )
        }
    }

    if (isStreaming && midTurnSendMode == MidTurnSendMode.BLOCKED) {
        return ChatInputActionCluster(
            showStop = true,
            secondaryAction = SecondaryActionKind.SEND_BLOCKED_BUSY,
            secondaryEnabled = false
        )
    }

    val isQueueTurn = (isStreaming || isBackgroundActive) && midTurnSendMode == MidTurnSendMode.QUEUE
    val readyToSend = isAuth && isOnline && !attachmentsBusy
    return ChatInputActionCluster(
        showStop = isStreaming,
        secondaryAction = if (isQueueTurn) SecondaryActionKind.QUEUE_ACTIVE else SecondaryActionKind.SEND_IDLE,
        secondaryEnabled = readyToSend
    )
}

/**
 * Returns `true` only when a fresh non-Jarvis, non-read-only chat is ready for user input and should
 * display starter prompt chips below the empty-state heading.
 */
fun shouldShowStarterPrompts(
    isFreshNewChat: Boolean,
    isJarvisTextChat: Boolean,
    isReadOnlyChat: Boolean,
    isComposerOnline: Boolean,
    isComposerAuth: Boolean,
    isNetworkConnected: Boolean,
    activeAgent: AgentKind
): Boolean {
    if (!isFreshNewChat || isJarvisTextChat || isReadOnlyChat) return false
    if (!isComposerOnline || !isComposerAuth) return false
    return isNetworkConnected || activeAgent == AgentKind.LOCAL || activeAgent == AgentKind.ACP
}
