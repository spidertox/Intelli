package ai.intelli.data.agent.acp

import ai.intelli.domain.model.MessageRole
import ai.intelli.domain.model.ToolType
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AcpTranscriptTest {

    private fun obj(raw: String) = Json.parseToJsonElement(raw).jsonObject

    @Test
    fun appliesV1ModelsModesAndV2ConfigOptions() {
        val transcript = AcpTranscript("sess-1")
        transcript.applySessionSetup(
            obj(
                """
                {
                  "sessionId": "sess-1",
                  "models": {
                    "currentModelId": "gemini-2.5-pro",
                    "availableModels": [
                      {"modelId": "gemini-2.5-pro", "name": "Gemini 2.5 Pro", "description": "Flagship"},
                      {"modelId": "gemini-2.5-flash", "name": "Gemini 2.5 Flash", "description": "Fast"}
                    ]
                  },
                  "modes": {
                    "currentModeId": "default",
                    "availableModes": [
                      {"id": "default", "name": "Default", "description": "Ask before edits"},
                      {"id": "auto_edit", "name": "Auto Edit", "description": "Edit freely"}
                    ]
                  }
                }
                """.trimIndent()
            )
        )

        assertEquals("gemini-2.5-pro", transcript.currentModelId)
        assertEquals(2, transcript.reportedModels.size)
        assertEquals("default", transcript.currentModeId)
        assertEquals(2, transcript.reportedModes.size)

        val changed = transcript.applyUpdate(
            obj(
                """
                {
                  "sessionId": "sess-1",
                  "update": {
                    "sessionUpdate": "config_option_update",
                    "configOptions": [
                      {
                        "id": "cfg-mode",
                        "category": "mode",
                        "currentValue": "yolo",
                        "options": [
                          {
                            "group": "Modes",
                            "options": [
                              {"value": "ask", "name": "Ask"},
                              {"value": "yolo", "name": "YOLO", "description": "Full auto"}
                            ]
                          }
                        ]
                      }
                    ]
                  }
                }
                """.trimIndent()
            )
        )
        assertTrue(changed)
        assertEquals("cfg-mode", transcript.modeConfigId)
        assertEquals("yolo", transcript.currentModeId)
        assertEquals(listOf("ask", "yolo"), transcript.reportedModes.map { it.id })
    }

    @Test
    fun streamsThoughtsProseToolsDiffsPlanUsageAndCompletesCleanly() {
        val transcript = AcpTranscript("sess-2")
        transcript.beginUserTurn("Inspect Main.kt", emptyList(), "qwen3-coder")

        assertTrue(
            transcript.applyUpdate(
                obj("""{"update":{"sessionUpdate":"agent_thought_chunk","content":{"type":"text","text":"Reading file first..."}}}""")
            )
        )
        assertTrue(
            transcript.applyUpdate(
                obj("""{"update":{"sessionUpdate":"agent_message_chunk","content":{"type":"text","text":"Let me check the entry point.\n"}}}""")
            )
        )
        assertTrue(
            transcript.applyUpdate(
                obj(
                    """
                    {
                      "update": {
                        "sessionUpdate": "tool_call",
                        "toolCallId": "tc-exec",
                        "kind": "execute",
                        "name": "run_shell",
                        "title": "List files",
                        "status": "in_progress",
                        "rawInput": {"command": "ls -la src"}
                      }
                    }
                    """.trimIndent()
                )
            )
        )
        assertTrue(
            transcript.applyUpdate(
                obj(
                    """
                    {
                      "update": {
                        "sessionUpdate": "tool_call_update",
                        "toolCallId": "tc-exec",
                        "status": "completed",
                        "rawOutput": {"stdout": "Main.kt\nHelper.kt"}
                      }
                    }
                    """.trimIndent()
                )
            )
        )
        assertTrue(
            transcript.applyUpdate(
                obj(
                    """
                    {
                      "update": {
                        "sessionUpdate": "tool_call",
                        "toolCallId": "tc-edit",
                        "kind": "edit",
                        "title": "Update Main.kt",
                        "status": "completed",
                        "locations": [{"path": "src/Main.kt"}],
                        "content": [{"type": "diff", "path": "src/Main.kt", "oldText": "val x = 1", "newText": "val x = 2"}]
                      }
                    }
                    """.trimIndent()
                )
            )
        )
        assertTrue(
            transcript.applyUpdate(
                obj(
                    """
                    {
                      "update": {
                        "sessionUpdate": "plan",
                        "entries": [
                          {"content": "Inspect source", "status": "completed"},
                          {"content": "Run tests", "status": "pending"}
                        ]
                      }
                    }
                    """.trimIndent()
                )
            )
        )
        assertTrue(
            transcript.applyUpdate(
                obj("""{"update":{"sessionUpdate":"usage_update","used":420,"size":1024,"cost":{"amount":0.015}}}""")
            )
        )

        transcript.finishActiveTurn()
        assertFalse(transcript.isTurnActive)

        val msgs = transcript.toChatMessages()
        assertEquals(2, msgs.size)
        assertEquals(MessageRole.USER, msgs[0].role)
        assertEquals("Inspect Main.kt", msgs[0].content)

        val assistant = msgs[1]
        assertEquals(MessageRole.ASSISTANT, assistant.role)
        assertFalse(assistant.isStreaming)
        assertTrue(assistant.content.contains("<!-- thought"))
        assertTrue(assistant.content.contains("Reading file first..."))
        assertTrue(assistant.content.contains("<!-- tool_call:tc-exec -->"))
        assertTrue(assistant.content.contains("<!-- tool_call:tc-edit -->"))
        assertTrue(assistant.content.contains("- [x] Inspect source"))
        assertTrue(assistant.content.contains("- [ ] Run tests"))

        assertEquals(2, assistant.toolCalls.size)
        val execTool = assistant.toolCalls[0]
        assertEquals(ToolType.BASH, execTool.toolType)
        assertEquals("SUCCESS", execTool.status)
        assertEquals("ls -la src", execTool.command)
        assertTrue(execTool.output.contains("Main.kt"))

        val editTool = assistant.toolCalls[1]
        assertEquals(ToolType.EDIT_FILE, editTool.toolType)
        assertEquals("src/Main.kt", editTool.filePath)
        assertTrue(editTool.output.contains("--- a/src/Main.kt"))
        assertTrue(editTool.output.contains("+ val x = 2"))

        val usage = assistant.tokenUsage
        assertNotNull(usage)
        assertEquals(420, usage!!.promptTokens)
        assertEquals(1024, usage.totalTokens)
        assertEquals(0.015, usage.costUsd!!, 1e-6)
    }

    @Test
    fun parsesCommandsTitleNoticeAndMarksPendingToolsFailedOnError() {
        val transcript = AcpTranscript("sess-3")
        transcript.beginUserTurn("Run /check", emptyList(), null)

        transcript.applyUpdate(
            obj(
                """
                {
                  "update": {
                    "sessionUpdate": "available_commands_update",
                    "availableCommands": [
                      {"name": "review", "description": "Review changes", "input": {"hint": "<file>"}}
                    ]
                  }
                }
                """.trimIndent()
            )
        )
        transcript.applyUpdate(obj("""{"update":{"sessionUpdate":"session_info_update","title":"Repository Review"}}"""))
        transcript.applyUpdate(obj("""{"update":{"sessionUpdate":"notice","title":"Rate limit","description":"Retrying soon"}}"""))
        transcript.applyUpdate(
            obj("""{"update":{"sessionUpdate":"tool_call","toolCallId":"tc-pending","kind":"search","title":"Find refs","status":"in_progress"}}""")
        )

        transcript.finishActiveTurn(errorTitle = "Gemini CLI", errorMessage = "Process exited with code 1")

        assertEquals(1, transcript.reportedCommands.size)
        assertEquals("/review", transcript.reportedCommands[0].command)
        assertEquals("<file>", transcript.reportedCommands[0].argumentHint)
        assertEquals("Repository Review", transcript.lastUpdatedTitle)

        val msgs = transcript.toChatMessages()
        val assistant = msgs.last()
        assertEquals("FAILED", assistant.toolCalls.single().status)
        assertEquals(ToolType.GREP_SEARCH, assistant.toolCalls.single().toolType)
        assertTrue(assistant.content.contains("> **Rate limit**: Retrying soon"))
        assertTrue(assistant.content.contains("<!-- error -->"))
        assertTrue(assistant.content.contains("Process exited with code 1"))
    }

    @Test
    fun parsesArrayAndPrimitiveContentBlocksAndCompatibilityHelpers() {
        val transcript = AcpTranscript("sess-4")
        transcript.beginUserTurn("Hi", emptyList(), null)
        assertTrue(
            transcript.applyUpdate(
                obj("""{"update":{"sessionUpdate":"agent_message_chunk","content":[{"type":"text","text":"Hello "},{"type":"text","text":"world"}]}}""")
            )
        )
        assertTrue(
            transcript.applyUpdate(
                obj("""{"update":{"sessionUpdate":"agent_message_chunk","content":"!"}}""")
            )
        )
        transcript.finishActiveTurn()
        assertEquals("Hello world!", transcript.toChatMessages().last().content)

        val regInstallable = AcpRegistryAgent(
            id = "gemini",
            name = "Gemini CLI",
            command = "npx",
            args = listOf("-y", "@google/gemini-cli", "--acp"),
            install_type = "npm",
            install_package = "@google/gemini-cli",
            compat_status = "installable"
        )
        assertTrue(regInstallable.isInstallable)
        assertFalse(regInstallable.isIncompatible)
        assertTrue(regInstallable.toProfile().isInstallable)

        val regMcp = AcpRegistryAgent(
            id = "agoragentic-acp",
            name = "Agoragentic",
            command = "npx",
            install_type = "npm",
            install_package = "agoragentic-mcp",
            compat_status = "mcp_only"
        )
        assertTrue(regMcp.isIncompatible)
        assertFalse(regMcp.isInstallable)
    }
}
