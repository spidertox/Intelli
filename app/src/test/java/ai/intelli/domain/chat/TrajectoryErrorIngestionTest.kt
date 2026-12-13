package ai.intelli.domain.chat

import ai.intelli.domain.model.MessageRole
import ai.intelli.domain.model.ToolType
import ai.intelli.ui.components.MarkdownBlock
import ai.intelli.ui.components.parseMarkdownBlocks
import exa.language_server_pb.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TrajectoryErrorIngestionTest {

    @Test
    fun testErrorMessageStepIngestion() {
        val engine = TrajectoryEngine()
        engine.reset("test-conv-error")

        val steps = listOf(
            Step(
                type = CortexStepType.CORTEX_STEP_TYPE_USER_INPUT,
                status = CortexStepStatus.CORTEX_STEP_STATUS_DONE,
                user_input = CortexStepUserInput(
                    query = "Hello error test"
                )
            ),
            Step(
                type = CortexStepType.CORTEX_STEP_TYPE_ERROR_MESSAGE,
                status = CortexStepStatus.CORTEX_STEP_STATUS_DONE,
                error_message = CortexStepErrorMessage(
                    error = CortexErrorDetails(
                        user_error_message = "Agent execution terminated due to error.",
                        short_error = "failed to construct executor: unknown model key MODEL_XYZ: model not found",
                        full_error = "stack trace ... model not found",
                        error_code = 2,
                        error_id = "err-123"
                    ),
                    should_show_user = true
                )
            )
        )

        val msgs = engine.ingestStepsDirect(steps, "test-conv-error")
        val asstMsg = msgs.firstOrNull { it.role == MessageRole.ASSISTANT }
        assertNotNull(asstMsg)
        assertTrue(asstMsg!!.content.contains("<!-- error:1 -->"))

        val mdBlocks = parseMarkdownBlocks(asstMsg.content)
        val agentErr = mdBlocks.filterIsInstance<MarkdownBlock.AgentError>().firstOrNull()
        assertNotNull(agentErr)
        assertEquals("Model Configuration Error", agentErr!!.title)
        assertEquals("Agent execution terminated due to error.", agentErr.userMessage)
        assertEquals("failed to construct executor: unknown model key MODEL_XYZ: model not found", agentErr.shortError)
        assertEquals("stack trace ... model not found", agentErr.fullError)
        assertEquals(2, agentErr.errorCode)
    }

    @Test
    fun testSystemNoticeToolCallIngestion() {
        val engine = TrajectoryEngine()
        engine.reset("test-conv-sys")

        val steps = listOf(
            Step(
                type = CortexStepType.CORTEX_STEP_TYPE_USER_INPUT,
                status = CortexStepStatus.CORTEX_STEP_STATUS_DONE,
                user_input = CortexStepUserInput(query = "Schedule a timer")
            ),
            Step(
                type = CortexStepType.CORTEX_STEP_TYPE_SYSTEM_MESSAGE,
                status = CortexStepStatus.CORTEX_STEP_STATUS_DONE,
                system_message = CortexStepSystemMessage(
                    message = "Schedule timer: Timer has expired: [Message] timestamp=2026-09-25T16:02:39Z sender=task-2 content=30 seconds have passed.",
                    render_info = StepRenderInfo(title = "Schedule Timer")
                )
            )
        )

        val msgs = engine.ingestStepsDirect(steps, "test-conv-sys")
        val asstMsg = msgs.firstOrNull { it.role == MessageRole.ASSISTANT }
        assertNotNull(asstMsg)
        assertEquals(1, asstMsg!!.toolCalls.size)
        val tool = asstMsg.toolCalls.first()
        assertEquals(ToolType.SYSTEM_NOTIFICATION, tool.toolType)
        assertEquals("Schedule Timer", tool.command)
        assertTrue(tool.output.contains("30 seconds have passed"))
        assertTrue(asstMsg.content.contains("<!-- tool_call:notice_1 -->"))
    }

    @Test
    fun testWarningFallbackParsing() {
        val warningText = "⚠️ Authentication Required\nPlease log in to your account to continue.\n\nFull stack trace at line 42"
        val mdBlocks = parseMarkdownBlocks(warningText)
        val agentErr = mdBlocks.filterIsInstance<MarkdownBlock.AgentError>().firstOrNull()
        assertNotNull(agentErr)
        assertEquals("Authentication Required", agentErr!!.title)
        assertTrue(agentErr.userMessage.contains("Please log in"))
    }

    @Test
    fun testExistingStepErrorKeepsNonBlankFieldsAndFillsMissing() {
        val engine = TrajectoryEngine()
        engine.reset("test-conv-enrich")

        val steps = listOf(
            Step(
                type = CortexStepType.CORTEX_STEP_TYPE_USER_INPUT,
                status = CortexStepStatus.CORTEX_STEP_STATUS_DONE,
                user_input = CortexStepUserInput(query = "Run task")
            ),
            Step(
                type = CortexStepType.CORTEX_STEP_TYPE_ERROR_MESSAGE,
                status = CortexStepStatus.CORTEX_STEP_STATUS_DONE,
                error_message = CortexStepErrorMessage(
                    error = CortexErrorDetails(
                        user_error_message = "Primary user error",
                        short_error = "",
                        full_error = "",
                        error_code = 429,
                        error_id = ""
                    ),
                    should_show_user = true
                )
            )
        )

        engine.ingestAgentStateUpdate(
            AgentStateUpdate(
                conversation_id = "test-conv-enrich",
                status = CascadeRunStatus.CASCADE_RUN_STATUS_IDLE,
                main_trajectory_update = TrajectoryUpdate(
                    steps_update = StepsUpdate(indices = listOf(0, 1), steps = steps, total_length = 2),
                    last_step_error = CortexErrorDetails(
                        user_error_message = "Fallback user message",
                        short_error = "Fallback short",
                        full_error = "Detailed stack trace",
                        error_code = 500,
                        error_id = "err-fallback"
                    )
                )
            )
        )

        val msgs = engine.toChatMessages("test-conv-enrich")
        val asstMsg = msgs.firstOrNull { it.role == MessageRole.ASSISTANT }
        assertNotNull(asstMsg)
        val mdBlocks = parseMarkdownBlocks(asstMsg!!.content)
        val agentErr = mdBlocks.filterIsInstance<MarkdownBlock.AgentError>().firstOrNull()
        assertNotNull(agentErr)
        assertEquals("Primary user error", agentErr!!.userMessage)
        assertEquals("Fallback short", agentErr.shortError)
        assertEquals("Detailed stack trace", agentErr.fullError)
        assertEquals(429, agentErr.errorCode)
    }

    @Test
    fun testRunningStepErrorFillsZeroErrorCodeAndMissingFields() {
        val engine = TrajectoryEngine()
        engine.reset("test-conv-running-enrich")

        val steps = listOf(
            Step(
                type = CortexStepType.CORTEX_STEP_TYPE_USER_INPUT,
                status = CortexStepStatus.CORTEX_STEP_STATUS_DONE,
                user_input = CortexStepUserInput(query = "Run task")
            ),
            Step(
                type = CortexStepType.CORTEX_STEP_TYPE_ERROR_MESSAGE,
                status = CortexStepStatus.CORTEX_STEP_STATUS_DONE,
                error_message = CortexErrorMessageHolder.makeErrorStep("Primary running error")
            )
        )

        engine.ingestAgentStateUpdate(
            AgentStateUpdate(
                conversation_id = "test-conv-running-enrich",
                status = CascadeRunStatus.CASCADE_RUN_STATUS_RUNNING,
                main_trajectory_update = TrajectoryUpdate(
                    steps_update = StepsUpdate(indices = listOf(0, 1), steps = steps, total_length = 2),
                    last_step_error = CortexErrorDetails(
                        user_error_message = "Fallback running user message",
                        short_error = "Fallback running short",
                        full_error = "Running stack trace",
                        error_code = 502,
                        error_id = "err-run"
                    )
                )
            )
        )

        val msgs = engine.toChatMessages("test-conv-running-enrich")
        val asstMsg = msgs.firstOrNull { it.role == MessageRole.ASSISTANT }
        assertNotNull(asstMsg)
        val agentErr = parseMarkdownBlocks(asstMsg!!.content).filterIsInstance<MarkdownBlock.AgentError>().firstOrNull()
        assertNotNull(agentErr)
        assertEquals("Primary running error", agentErr!!.userMessage)
        assertEquals("Fallback running short", agentErr.shortError)
        assertEquals("Running stack trace", agentErr.fullError)
        assertEquals(502, agentErr.errorCode)
    }
}

private object CortexErrorMessageHolder {
    fun makeErrorStep(msg: String) = CortexStepErrorMessage(
        error = CortexErrorDetails(
            user_error_message = msg,
            short_error = "",
            full_error = "",
            error_code = 0,
            error_id = ""
        ),
        should_show_user = true
    )
}
