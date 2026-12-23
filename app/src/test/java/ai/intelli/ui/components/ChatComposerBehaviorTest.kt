package ai.intelli.ui.components

import ai.intelli.domain.model.AgentKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatComposerBehaviorTest {

    @Test
    fun midTurnSendModeMatchesBackendCapabilitiesForEveryAgent() {
        assertEquals(MidTurnSendMode.QUEUE, midTurnSendModeOf(AgentKind.AGY))
        assertEquals(MidTurnSendMode.QUEUE, midTurnSendModeOf(AgentKind.CLAUDE))
        assertEquals(MidTurnSendMode.QUEUE, midTurnSendModeOf(AgentKind.CODEX))
        assertEquals(MidTurnSendMode.QUEUE, midTurnSendModeOf(AgentKind.OPENCODE))
        assertEquals(MidTurnSendMode.QUEUE, midTurnSendModeOf(AgentKind.DSH))
        assertEquals(MidTurnSendMode.BLOCKED, midTurnSendModeOf(AgentKind.LOCAL, queueEnabled = false))
        assertEquals(MidTurnSendMode.BLOCKED, midTurnSendModeOf(AgentKind.ACP, queueEnabled = false))
        assertEquals(MidTurnSendMode.QUEUE, midTurnSendModeOf(AgentKind.LOCAL, queueEnabled = true))
        assertEquals(MidTurnSendMode.QUEUE, midTurnSendModeOf(AgentKind.ACP, queueEnabled = true))
    }

    @Test
    fun keepStopVisibleWhileStreamingEvenWhenDraftTextExists() {
        val emptyStreaming = resolveChatInputActionCluster(
            isStreaming = true,
            isBackgroundActive = false,
            midTurnSendMode = MidTurnSendMode.QUEUE,
            canSend = false,
            isAuth = true,
            isOnline = true,
            attachmentsBusy = false,
            voiceEnabled = true,
            voiceNotesEnabled = true
        )
        assertTrue(emptyStreaming.showStop)
        assertEquals(SecondaryActionKind.NONE, emptyStreaming.secondaryAction)
        assertFalse(emptyStreaming.secondaryEnabled)

        val typedQueue = resolveChatInputActionCluster(
            isStreaming = true,
            isBackgroundActive = false,
            midTurnSendMode = MidTurnSendMode.QUEUE,
            canSend = true,
            isAuth = true,
            isOnline = true,
            attachmentsBusy = false,
            voiceEnabled = true,
            voiceNotesEnabled = true
        )
        assertTrue(typedQueue.showStop)
        assertEquals(SecondaryActionKind.QUEUE_ACTIVE, typedQueue.secondaryAction)
        assertTrue(typedQueue.secondaryEnabled)

        val typedBlocked = resolveChatInputActionCluster(
            isStreaming = true,
            isBackgroundActive = false,
            midTurnSendMode = MidTurnSendMode.BLOCKED,
            canSend = true,
            isAuth = true,
            isOnline = true,
            attachmentsBusy = false,
            voiceEnabled = true,
            voiceNotesEnabled = false
        )
        assertTrue(typedBlocked.showStop)
        assertEquals(SecondaryActionKind.SEND_BLOCKED_BUSY, typedBlocked.secondaryAction)
        assertFalse(typedBlocked.secondaryEnabled)
    }

    @Test
    fun queueVisualAlsoAppliesWhenAgyBackgroundWorkRunsAfterIdle() {
        val bgQueue = resolveChatInputActionCluster(
            isStreaming = false,
            isBackgroundActive = true,
            midTurnSendMode = MidTurnSendMode.QUEUE,
            canSend = true,
            isAuth = true,
            isOnline = true,
            attachmentsBusy = false,
            voiceEnabled = true,
            voiceNotesEnabled = true
        )
        assertFalse(bgQueue.showStop)
        assertEquals(SecondaryActionKind.QUEUE_ACTIVE, bgQueue.secondaryAction)
        assertTrue(bgQueue.secondaryEnabled)

        val offlineQueue = resolveChatInputActionCluster(
            isStreaming = true,
            isBackgroundActive = false,
            midTurnSendMode = MidTurnSendMode.QUEUE,
            canSend = true,
            isAuth = true,
            isOnline = false,
            attachmentsBusy = false,
            voiceEnabled = true,
            voiceNotesEnabled = true
        )
        assertTrue(offlineQueue.showStop)
        assertEquals(SecondaryActionKind.QUEUE_ACTIVE, offlineQueue.secondaryAction)
        assertFalse(offlineQueue.secondaryEnabled)
    }

    @Test
    fun idleVoiceNoteAndDisabledSendStatesStayIntact() {
        val voice = resolveChatInputActionCluster(
            isStreaming = false,
            isBackgroundActive = false,
            midTurnSendMode = MidTurnSendMode.QUEUE,
            canSend = false,
            isAuth = true,
            isOnline = true,
            attachmentsBusy = false,
            voiceEnabled = true,
            voiceNotesEnabled = true
        )
        assertFalse(voice.showStop)
        assertEquals(SecondaryActionKind.VOICE_NOTE, voice.secondaryAction)
        assertTrue(voice.secondaryEnabled)

        val disabledSend = resolveChatInputActionCluster(
            isStreaming = false,
            isBackgroundActive = false,
            midTurnSendMode = MidTurnSendMode.BLOCKED,
            canSend = false,
            isAuth = true,
            isOnline = true,
            attachmentsBusy = false,
            voiceEnabled = true,
            voiceNotesEnabled = false
        )
        assertFalse(disabledSend.showStop)
        assertEquals(SecondaryActionKind.DISABLED_SEND, disabledSend.secondaryAction)
        assertFalse(disabledSend.secondaryEnabled)
    }

    @Test
    fun starterPromptsShowOnlyOnFreshReadyNonJarvisChat() {
        assertTrue(
            shouldShowStarterPrompts(
                isFreshNewChat = true,
                isJarvisTextChat = false,
                isReadOnlyChat = false,
                isComposerOnline = true,
                isComposerAuth = true,
                isNetworkConnected = true,
                activeAgent = AgentKind.AGY
            )
        )
        // On-device local chat remains ready even when phone network is offline
        assertTrue(
            shouldShowStarterPrompts(
                isFreshNewChat = true,
                isJarvisTextChat = false,
                isReadOnlyChat = false,
                isComposerOnline = true,
                isComposerAuth = true,
                isNetworkConnected = false,
                activeAgent = AgentKind.LOCAL
            )
        )
        // Cloud / server agents hide generic starter chips when network is disconnected
        assertFalse(
            shouldShowStarterPrompts(
                isFreshNewChat = true,
                isJarvisTextChat = false,
                isReadOnlyChat = false,
                isComposerOnline = true,
                isComposerAuth = true,
                isNetworkConnected = false,
                activeAgent = AgentKind.AGY
            )
        )
        // Jarvis uses its own welcome cards; unauthenticated/offline/read-only/started chats hide chips
        assertFalse(shouldShowStarterPrompts(true, true, false, true, true, true, AgentKind.AGY))
        assertFalse(shouldShowStarterPrompts(false, false, false, true, true, true, AgentKind.AGY))
        assertFalse(shouldShowStarterPrompts(true, false, true, true, true, true, AgentKind.AGY))
        assertFalse(shouldShowStarterPrompts(true, false, false, false, true, true, AgentKind.CLAUDE))
        assertFalse(shouldShowStarterPrompts(true, false, false, true, false, true, AgentKind.CODEX))
    }
}
