package ai.intelli.domain.handoff

import ai.intelli.data.remote.PromptExpansion
import ai.intelli.domain.model.AgentKind
import ai.intelli.domain.model.ChatAttachment
import ai.intelli.domain.model.ChatMessage
import ai.intelli.domain.model.MessageRole
import ai.intelli.domain.model.ToolCall
import ai.intelli.domain.model.ToolType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CrossAgentHandoffTest {

    @Test
    fun shortConversationTransfersIntactWithCollapsedUiLabel() {
        val messages = listOf(
            ChatMessage(id = "u1", conversationId = "c1", role = MessageRole.USER, content = "Fix login bug in AuthRepo.kt"),
            ChatMessage(
                id = "a1",
                conversationId = "c1",
                role = MessageRole.ASSISTANT,
                content = "<!-- thought -->Internal reasoning should not leak<!-- /thought -->\nUpdated token check.\n<!-- tool_call:t1 -->",
                toolCalls = listOf(
                    ToolCall(
                        id = "t1",
                        name = "edit_file",
                        toolType = ToolType.EDIT_FILE,
                        command = "edit",
                        filePath = "app/AuthRepo.kt",
                        status = "SUCCESS"
                    )
                ),
                modelId = "claude-sonnet"
            ),
            ChatMessage(
                id = "a2",
                conversationId = "c1",
                role = MessageRole.ASSISTANT,
                content = "<!-- error -->\n{\"title\":\"Quota Limit Exceeded\",\"userMessage\":\"HTTP 429 rate limit\",\"errorCode\":429}\n<!-- /error -->"
            )
        )

        val result = CrossAgentHandoff.buildHandoff(
            sourceAgent = AgentKind.AGY,
            targetAgent = AgentKind.CLAUDE,
            conversationId = "c1",
            conversationTitle = "Fix AuthRepo",
            sourceModelId = "gemini-pro",
            workspacePath = "/data/projects/App",
            messages = messages,
            followUpPrompt = "Finish the remaining unit tests.",
            continuedPrefix = "Continued from Antigravity"
        )

        assertEquals(3, result.selectedTurns)
        assertEquals(3, result.totalTurns)
        assertEquals(0, result.omittedTurns)
        assertEquals("Continued from Antigravity: Finish the remaining unit tests.", PromptExpansion.collapse(result.fullPrompt))
        assertTrue(result.handoffBody.contains("Workspace directory: /data/projects/App"))
        assertTrue(result.handoffBody.contains("Fix login bug in AuthRepo.kt"))
        assertTrue(result.handoffBody.contains("Updated token check."))
        assertTrue(result.handoffBody.contains("edit_file: app/AuthRepo.kt (success)"))
        assertTrue(result.handoffBody.contains("[Interrupted / Error: Quota Limit Exceeded — HTTP 429 rate limit]"))
        assertFalse(result.handoffBody.contains("Internal reasoning should not leak"))
        assertFalse(result.handoffBody.contains("<!-- tool_call:t1 -->"))
        assertTrue(result.fullPrompt.contains("<current_user_request>\nFinish the remaining unit tests.\n</current_user_request>"))
    }

    @Test
    fun longConversationPrioritizesGoalAndLatestTurnsWithinBudget() {
        val filler = "Step explanation detail ".repeat(45) // ~1080 chars each
        val messages = buildList {
            add(ChatMessage(id = "u0", conversationId = "c1", role = MessageRole.USER, content = "INITIAL_GOAL_UNIQUE: Build Rust parser"))
            for (i in 1..20) {
                add(ChatMessage(id = "u$i", conversationId = "c1", role = MessageRole.USER, content = "Middle request #$i: $filler"))
                add(ChatMessage(id = "a$i", conversationId = "c1", role = MessageRole.ASSISTANT, content = "Middle reply #$i: $filler"))
            }
            add(ChatMessage(id = "u_last", conversationId = "c1", role = MessageRole.USER, content = "LATEST_USER_REQUEST: Add benchmarks"))
            add(ChatMessage(id = "a_last", conversationId = "c1", role = MessageRole.ASSISTANT, content = "LATEST_ASSISTANT_PARTIAL: Started criterion harness"))
        }

        val budget = CrossAgentHandoff.HandoffBudgetConfig(maxTokens = 1_400, maxBytes = 5_600)
        val result = CrossAgentHandoff.buildHandoff(
            sourceAgent = AgentKind.CLAUDE,
            targetAgent = AgentKind.CODEX,
            conversationId = "c1",
            conversationTitle = "Rust Parser",
            workspacePath = "/work/parser",
            messages = messages,
            followUpPrompt = "Continue adding criterion benchmarks",
            continuedPrefix = "Continued from Claude Code",
            budget = budget
        )

        assertTrue(result.omittedTurns > 0)
        assertTrue(CrossAgentHandoff.utf8Bytes(result.handoffBody) <= budget.maxBytes + 256)
        assertTrue(result.handoffBody.contains("INITIAL_GOAL_UNIQUE: Build Rust parser"))
        assertTrue(result.handoffBody.contains("LATEST_USER_REQUEST: Add benchmarks"))
        assertTrue(result.handoffBody.contains("LATEST_ASSISTANT_PARTIAL: Started criterion harness"))
        // Chronological order: initial goal appears before latest user prompt
        assertTrue(
            result.handoffBody.indexOf("INITIAL_GOAL_UNIQUE") <
                result.handoffBody.indexOf("LATEST_USER_REQUEST")
        )
    }

    @Test
    fun chainedHandoffAvoidsRecursiveExpansionBloat() {
        val firstHandoffPrompt = CrossAgentHandoff.buildHandoff(
            sourceAgent = AgentKind.AGY,
            targetAgent = AgentKind.CLAUDE,
            conversationId = "c1",
            conversationTitle = "Task A",
            workspacePath = "/work/repo",
            messages = listOf(
                ChatMessage(id = "u1", conversationId = "c1", role = MessageRole.USER, content = "Implement OAuth callback"),
                ChatMessage(id = "a1", conversationId = "c1", role = MessageRole.ASSISTANT, content = "Added callback route")
            ),
            followUpPrompt = "Write integration tests",
            continuedPrefix = "Continued from Antigravity"
        ).fullPrompt

        val secondMessages = listOf(
            ChatMessage(id = "u_chain", conversationId = "c2", role = MessageRole.USER, content = PromptExpansion.collapse(firstHandoffPrompt), sentContent = firstHandoffPrompt),
            ChatMessage(id = "a_chain", conversationId = "c2", role = MessageRole.ASSISTANT, content = "Integration test skeleton added")
        )

        val secondResult = CrossAgentHandoff.buildHandoff(
            sourceAgent = AgentKind.CLAUDE,
            targetAgent = AgentKind.OPENCODE,
            conversationId = "c2",
            conversationTitle = "Task A continued",
            workspacePath = "/work/repo",
            messages = secondMessages,
            followUpPrompt = "Run and verify suite",
            continuedPrefix = "Continued from Claude Code"
        )

        assertFalse(secondResult.handoffBody.contains("<intelli-expansion"))
        assertTrue(secondResult.handoffBody.contains("Write integration tests"))
        assertTrue(secondResult.handoffBody.contains("Implement OAuth callback"))
        assertTrue(secondResult.handoffBody.contains("Integration test skeleton added"))
    }

    @Test
    fun localTargetUsesTighterContextBudgetAndWorkspaceResolution() {
        val localBudget = CrossAgentHandoff.budgetForTarget(AgentKind.LOCAL, localContextTokens = 2048, followUpPrompt = "Summarize bug")
        val cloudBudget = CrossAgentHandoff.budgetForTarget(AgentKind.CLAUDE, localContextTokens = null, followUpPrompt = "Summarize bug")
        assertTrue(localBudget.maxTokens < cloudBudget.maxTokens)
        assertTrue(localBudget.maxTokens in CrossAgentHandoff.LOCAL_MIN_TOKENS..1024)

        assertEquals("/data/home/proj", CrossAgentHandoff.resolveLocalWorkspacePath("file:///data/home/proj/", isCloud = false, activeProjectPath = "/fallback"))
        assertEquals("/fallback", CrossAgentHandoff.resolveLocalWorkspacePath("", isCloud = true, activeProjectPath = "/fallback"))
        assertNull(CrossAgentHandoff.resolveLocalWorkspacePath("", isCloud = false, activeProjectPath = null))
    }

    @Test
    fun detectsQuotaAndRateLimitErrorsAcrossAgents() {
        assertTrue(CrossAgentHandoff.isQuotaOrRateLimitError("Provider Error", "HTTP 429 Too Many Requests"))
        assertTrue(CrossAgentHandoff.isQuotaOrRateLimitError("Error", "Something failed", errorCode = 429))
        assertTrue(CrossAgentHandoff.isQuotaOrRateLimitError("Quota Limit Exceeded", "Out of credits"))
        assertTrue(CrossAgentHandoff.isQuotaOrRateLimitError("Codex error", "Rate limit exceeded for model"))
        assertTrue(CrossAgentHandoff.isQuotaOrRateLimitError("OpenCode", "resource_exhausted"))
        assertFalse(CrossAgentHandoff.isQuotaOrRateLimitError("File Not Found", "Could not read /tmp/foo.kt", errorCode = 404))
    }

    @Test
    fun preservesAttachmentNamesNoteAndFailedToolOutput() {
        val messages = listOf(
            ChatMessage(
                id = "u1",
                conversationId = "c1",
                role = MessageRole.USER,
                content = "Check why build failed\n\n<attached-files>\n- /data/log.txt\n</attached-files>",
                attachments = listOf(ChatAttachment(name = "screenshot.png", path = "/data/screenshot.png", isImage = true))
            ),
            ChatMessage(
                id = "a1",
                conversationId = "c1",
                role = MessageRole.ASSISTANT,
                content = "Build failed cleanly.",
                toolCalls = listOf(
                    ToolCall(
                        id = "tc1",
                        name = "bash",
                        command = "./gradlew test",
                        status = "FAILED",
                        exitCode = 1,
                        output = "Unresolved reference: foo"
                    )
                )
            )
        )

        val result = CrossAgentHandoff.buildHandoff(
            sourceAgent = AgentKind.CODEX,
            targetAgent = AgentKind.AGY,
            conversationId = "c1",
            conversationTitle = "Build fix",
            messages = messages,
            followUpPrompt = "Fix foo",
            continuedPrefix = "Continued from Codex"
        )

        assertTrue(result.handoffBody.contains("[Attachments referenced: screenshot.png]"))
        assertFalse(result.handoffBody.contains("<attached-files>"))
        assertTrue(result.handoffBody.contains("./gradlew test (failed, exit=1) -> Unresolved reference: foo"))
    }

    @Test
    fun skipsSystemAndToolRoleMessages() {
        val messages = listOf(
            ChatMessage(id = "s1", conversationId = "c1", role = MessageRole.SYSTEM, content = "hidden system prompt"),
            ChatMessage(id = "t1", conversationId = "c1", role = MessageRole.TOOL, content = "raw tool blob"),
            ChatMessage(id = "u1", conversationId = "c1", role = MessageRole.USER, content = "Keep this turn")
        )

        val result = CrossAgentHandoff.buildHandoff(
            sourceAgent = AgentKind.CLAUDE,
            targetAgent = AgentKind.CODEX,
            conversationId = "c1",
            conversationTitle = "Role filtering",
            messages = messages,
            followUpPrompt = "Next",
            continuedPrefix = "Continued from Claude"
        )

        assertEquals(1, result.selectedTurns)
        assertEquals(1, result.totalTurns)
        assertTrue(result.handoffBody.contains("Keep this turn"))
        assertFalse(result.handoffBody.contains("hidden system prompt"))
        assertFalse(result.handoffBody.contains("raw tool blob"))
    }
}
