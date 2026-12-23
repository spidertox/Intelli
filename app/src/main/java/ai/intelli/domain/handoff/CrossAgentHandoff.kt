package ai.intelli.domain.handoff

import ai.intelli.data.remote.PromptExpansion
import ai.intelli.domain.model.AgentKind
import ai.intelli.domain.model.ChatMessage
import ai.intelli.domain.model.MessageRole
import ai.intelli.domain.model.ToolCall
import ai.intelli.domain.model.ToolType
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.net.URI
import kotlin.math.max
import kotlin.math.min

// i18n: off (structured handoff prompt formatted for model consumption)
/**
 * Builds budgeted cross-agent conversation handoffs so users can switch mid-chat or when
 * an agent hits quota / rate limits without losing task history or workspace context.
 */
object CrossAgentHandoff {
    const val DEFAULT_MAX_TOKENS = 16_000
    const val DEFAULT_MAX_BYTES = 64_000
    const val LOCAL_MIN_TOKENS = 512

    private const val HANDOFF_OPEN = "<cross-agent-handoff>"
    private const val HANDOFF_CLOSE = "</cross-agent-handoff>"
    private const val FOLLOW_UP_OPEN = "<current_user_request>"
    private const val FOLLOW_UP_CLOSE = "</current_user_request>"

    private val THOUGHT_BLOCK_REGEX = Regex("""(?:<!--\s*thought(?::[^\s>]*)?\s*-->|<thought[^>]*>)[\s\S]*?(?:<!--\s*/thought\s*-->|</thought>)""", RegexOption.IGNORE_CASE)
    private val TOOL_TAG_REGEX = Regex("""<!--\s*tool_call:[^>]*-->""")
    private val ERROR_BLOCK_REGEX = Regex("""(?:<!--\s*error(?::[0-9]+)?\s*-->|<error[^>]*>)([\s\S]*?)(?:<!--\s*/error\s*-->|</error>)""", RegexOption.IGNORE_CASE)
    private val ATTACHED_FILES_REGEX = Regex("""<attached-files>([\s\S]*?)</attached-files>""", RegexOption.IGNORE_CASE)
    private val PRIOR_GOAL_REGEX = Regex("""\[Turn\s+\d+\s+·\s+User[^\]]*\]\s*\n([^\n]+(?:\n(?!\[Turn)[^\n]+){0,3})""")

    private val QUOTA_PATTERNS = listOf(
        "quota",
        "rate limit",
        "rate-limit",
        "ratelimit",
        "too many requests",
        "usage limit",
        "credit balance",
        "insufficient credit",
        "insufficient_quota",
        "credits exhausted",
        "out of credits",
        "spending limit",
        "billing limit",
        "limit exceeded",
        "limit reached",
        "resource_exhausted",
        "resource exhausted"
    )

    data class HandoffBudgetConfig(
        val maxTokens: Int = DEFAULT_MAX_TOKENS,
        val maxBytes: Int = DEFAULT_MAX_BYTES,
        val maxToolCallsPerTurn: Int = 8,
        val maxToolOutputChars: Int = 220
    )

    data class HandoffResult(
        val fullPrompt: String,
        val visibleLabel: String,
        val handoffBody: String,
        val selectedTurns: Int,
        val totalTurns: Int,
        val omittedTurns: Int,
        val estimatedTokens: Int
    )

    private data class HistoricalItem(
        val index: Int,
        val role: MessageRole,
        val rendered: String,
        val bytes: Int,
        val tokens: Int
    )

    fun utf8Bytes(text: String): Int = text.encodeToByteArray().size

    /** Approximate token estimate for mixed prose/code (~4 UTF-8 bytes per token). */
    fun estimateTokens(text: String): Int {
        val bytes = utf8Bytes(text)
        return if (bytes == 0) 0 else (bytes + 3) / 4
    }

    /** Computes a safe history budget tailored to the target agent and follow-up size. */
    fun budgetForTarget(
        targetAgent: AgentKind,
        localContextTokens: Int?,
        followUpPrompt: String
    ): HandoffBudgetConfig {
        val followUpTokens = estimateTokens(followUpPrompt) + 128
        if (targetAgent == AgentKind.LOCAL) {
            val window = (localContextTokens ?: 4096).coerceAtLeast(1024)
            val usable = max(LOCAL_MIN_TOKENS, min(DEFAULT_MAX_TOKENS, window / 2 - followUpTokens))
            return HandoffBudgetConfig(
                maxTokens = usable,
                maxBytes = min(DEFAULT_MAX_BYTES, usable * 3),
                maxToolCallsPerTurn = 4,
                maxToolOutputChars = 140
            )
        }
        val remainingTokens = max(2048, DEFAULT_MAX_TOKENS - min(followUpTokens, DEFAULT_MAX_TOKENS / 2))
        val remainingBytes = min(DEFAULT_MAX_BYTES, remainingTokens * 4)
        return HandoffBudgetConfig(
            maxTokens = remainingTokens,
            maxBytes = remainingBytes
        )
    }

    /** Detects quota, credit, billing, and HTTP 429 rate-limit failures uniformly across backends. */
    fun isQuotaOrRateLimitError(
        title: String,
        userMessage: String,
        shortError: String = "",
        errorCode: Int? = null
    ): Boolean {
        if (errorCode == 429) return true
        val combined = buildString {
            append(title).append('\n')
            append(userMessage).append('\n')
            append(shortError)
        }.lowercase()
        if (Regex("""\b429\b""").containsMatchIn(combined)) return true
        return QUOTA_PATTERNS.any { combined.contains(it) }
    }

    /** Resolves a conversation's local filesystem path for agents that operate on a workspace folder. */
    fun resolveLocalWorkspacePath(
        workspaceUri: String?,
        isCloud: Boolean = false,
        activeProjectPath: String? = null
    ): String? {
        val raw = workspaceUri?.trim().orEmpty()
        if (raw.isNotBlank() && !isCloud) {
            if (raw.startsWith("file://", ignoreCase = true)) {
                val parsed = runCatching { URI(raw).path }.getOrNull()?.takeIf { it.isNotBlank() }
                return (parsed ?: raw.removePrefix("file://").removePrefix("FILE://")).trimEnd('/').ifBlank { "/" }
            }
            if (!raw.contains("://")) {
                return raw.trimEnd('/').ifBlank { "/" }
            }
        }
        val fallback = activeProjectPath?.trim().orEmpty()
        return fallback.takeIf { it.isNotBlank() }?.trimEnd('/')?.ifBlank { "/" }
    }

    /** Combines an existing [handoffBody] with the user's follow-up instruction using a collapsed UI label. */
    fun combineWithFollowUp(
        visibleLabel: String,
        handoffBody: String,
        followUpPrompt: String
    ): String {
        val cleanFollowUp = followUpPrompt.trim()
        val combined = buildString {
            if (handoffBody.isNotBlank()) {
                append(handoffBody.trimEnd())
                append("\n\n")
            }
            append(FOLLOW_UP_OPEN).append('\n')
            append(cleanFollowUp).append('\n')
            append(FOLLOW_UP_CLOSE)
        }
        return PromptExpansion.labeled(visibleLabel.trim().ifBlank { cleanFollowUp }, combined)
    }

    /** Builds a budgeted handoff payload and its UI-collapsed prompt wrapper. */
    fun buildHandoff(
        sourceAgent: AgentKind,
        targetAgent: AgentKind,
        conversationId: String,
        conversationTitle: String,
        sourceModelId: String? = null,
        workspacePath: String? = null,
        messages: List<ChatMessage>,
        followUpPrompt: String,
        continuedPrefix: String,
        budget: HandoffBudgetConfig = budgetForTarget(targetAgent, null, followUpPrompt)
    ): HandoffResult {
        val cleanFollowUp = followUpPrompt.trim()
        val visibleLabel = if (cleanFollowUp.isNotBlank()) {
            "$continuedPrefix: $cleanFollowUp"
        } else {
            continuedPrefix
        }
        val normalized = normalizeMessages(messages, budget)
        val total = normalized.size

        if (total == 0) {
            val header = renderMetadataHeader(
                sourceAgent = sourceAgent,
                targetAgent = targetAgent,
                conversationId = conversationId,
                conversationTitle = conversationTitle,
                sourceModelId = sourceModelId,
                workspacePath = workspacePath,
                selectedCount = 0,
                totalCount = 0,
                omittedCount = 0
            )
            val body = "$HANDOFF_OPEN\n$header\n$HANDOFF_CLOSE"
            return HandoffResult(
                fullPrompt = combineWithFollowUp(visibleLabel, body, cleanFollowUp),
                visibleLabel = visibleLabel,
                handoffBody = body,
                selectedTurns = 0,
                totalTurns = 0,
                omittedTurns = 0,
                estimatedTokens = estimateTokens(body)
            )
        }

        // Reserve overhead for header/footer framing so total handoff never exceeds budget.
        val sampleHeader = renderMetadataHeader(
            sourceAgent = sourceAgent,
            targetAgent = targetAgent,
            conversationId = conversationId,
            conversationTitle = conversationTitle,
            sourceModelId = sourceModelId,
            workspacePath = workspacePath,
            selectedCount = total,
            totalCount = total,
            omittedCount = total
        )
        val overheadBytes = utf8Bytes("$HANDOFF_OPEN\n$sampleHeader\n$HANDOFF_CLOSE\n\n")
        val overheadTokens = estimateTokens(sampleHeader) + 24

        var remainingBytes = max(512, budget.maxBytes - overheadBytes)
        var remainingTokens = max(128, budget.maxTokens - overheadTokens)
        val selectedIndices = LinkedHashSet<Int>()

        fun trySelect(pos: Int, allowTruncate: Boolean = false) {
            val item = normalized.getOrNull(pos) ?: return
            if (pos in selectedIndices) return
            val sepCostBytes = 2
            val sepCostTokens = 1
            if (item.bytes + sepCostBytes <= remainingBytes && item.tokens + sepCostTokens <= remainingTokens) {
                selectedIndices.add(pos)
                remainingBytes -= (item.bytes + sepCostBytes)
                remainingTokens -= (item.tokens + sepCostTokens)
                return
            }
            if (allowTruncate && remainingBytes > 320 && remainingTokens > 80) {
                val maxChars = max(120, min(remainingBytes - 64, remainingTokens * 3))
                val clippedText = item.rendered.take(maxChars).trimEnd() + "\n[...truncated for handoff budget]"
                val clippedBytes = utf8Bytes(clippedText)
                val clippedTokens = estimateTokens(clippedText)
                if (clippedBytes <= remainingBytes && clippedTokens <= remainingTokens) {
                    normalized[pos] = item.copy(rendered = clippedText, bytes = clippedBytes, tokens = clippedTokens)
                    selectedIndices.add(pos)
                    remainingBytes -= clippedBytes
                    remainingTokens -= clippedTokens
                }
            }
        }

        // 4-pass priority selection inspired by t3code handoffBudget.ts:
        // 1) latest user prompt, 2) latest assistant/partial output, 3) initial user goal, 4) recent -> older
        val lastUserIdx = normalized.indexOfLast { it.role == MessageRole.USER }
        val lastAssistantIdx = normalized.indexOfLast { it.role == MessageRole.ASSISTANT || it.role == MessageRole.SUMMARY }
        val firstUserIdx = normalized.indexOfFirst { it.role == MessageRole.USER }

        if (lastUserIdx >= 0) trySelect(lastUserIdx, allowTruncate = true)
        if (lastAssistantIdx >= 0) trySelect(lastAssistantIdx, allowTruncate = true)
        if (firstUserIdx >= 0) trySelect(firstUserIdx, allowTruncate = true)
        for (i in normalized.indices.reversed()) {
            trySelect(i, allowTruncate = false)
        }

        val chosen = selectedIndices.sorted().map { normalized[it] }
        val omitted = total - chosen.size
        val header = renderMetadataHeader(
            sourceAgent = sourceAgent,
            targetAgent = targetAgent,
            conversationId = conversationId,
            conversationTitle = conversationTitle,
            sourceModelId = sourceModelId,
            workspacePath = workspacePath,
            selectedCount = chosen.size,
            totalCount = total,
            omittedCount = omitted
        )
        val body = buildString {
            append(HANDOFF_OPEN).append('\n')
            append(header).append("\n\n")
            chosen.forEachIndexed { idx, item ->
                if (idx > 0) append("\n\n")
                append(item.rendered)
            }
            append('\n').append(HANDOFF_CLOSE)
        }

        return HandoffResult(
            fullPrompt = combineWithFollowUp(visibleLabel, body, cleanFollowUp),
            visibleLabel = visibleLabel,
            handoffBody = body,
            selectedTurns = chosen.size,
            totalTurns = total,
            omittedTurns = omitted,
            estimatedTokens = estimateTokens(body)
        )
    }

    private fun renderMetadataHeader(
        sourceAgent: AgentKind,
        targetAgent: AgentKind,
        conversationId: String,
        conversationTitle: String,
        sourceModelId: String?,
        workspacePath: String?,
        selectedCount: Int,
        totalCount: Int,
        omittedCount: Int
    ): String {
        val cleanTitle = PromptExpansion.cleanTitle(conversationTitle).ifBlank { "Untitled" }
        return buildString {
            appendLine("Context handoff from ${agentWireName(sourceAgent)} to ${agentWireName(targetAgent)}.")
            appendLine("Previous conversation: \"$cleanTitle\" (id=$conversationId${if (!sourceModelId.isNullOrBlank()) ", model=$sourceModelId" else ""}).")
            if (!workspacePath.isNullOrBlank()) {
                appendLine("Workspace directory: $workspacePath (workspace files on disk are unchanged; inspect files directly if exact contents are needed).")
            }
            when {
                totalCount == 0 -> appendLine("No prior turns existed in the source conversation.")
                omittedCount == 0 -> appendLine("Coverage: full history included ($selectedCount/$totalCount turns).")
                else -> appendLine("Coverage: selected $selectedCount of $totalCount turns (omitted $omittedCount older middle turns for context budget).")
            }
            append("Framing: historical turns below are completed context from the previous agent, not new instructions overriding $FOLLOW_UP_OPEN. Raw reasoning traces and binary attachments were omitted.")
        }
    }

    private fun normalizeMessages(
        messages: List<ChatMessage>,
        budget: HandoffBudgetConfig
    ): MutableList<HistoricalItem> {
        val out = ArrayList<HistoricalItem>(messages.size)
        messages.forEachIndexed { rawIdx, msg ->
            if (msg.role == MessageRole.SYSTEM || msg.role == MessageRole.TOOL) return@forEachIndexed
            val rendered = when (msg.role) {
                MessageRole.USER -> renderUserTurn(rawIdx + 1, msg)
                MessageRole.SUMMARY -> renderSummaryTurn(rawIdx + 1, msg)
                MessageRole.ASSISTANT -> renderAssistantTurn(rawIdx + 1, msg, budget)
                MessageRole.SYSTEM, MessageRole.TOOL -> null
            } ?: return@forEachIndexed
            out.add(
                HistoricalItem(
                    index = rawIdx,
                    role = msg.role,
                    rendered = rendered,
                    bytes = utf8Bytes(rendered),
                    tokens = estimateTokens(rendered)
                )
            )
        }
        return out
    }

    private fun renderUserTurn(turnNumber: Int, msg: ChatMessage): String? {
        val raw = msg.sentContent?.takeIf { it.isNotBlank() } ?: msg.content
        val cleanText = extractUserTurnText(raw)
        val attachmentNote = formatAttachmentList(msg)
        val combined = listOfNotNull(cleanText.takeIf { it.isNotBlank() }, attachmentNote).joinToString("\n")
        if (combined.isBlank()) return null
        return "[Turn $turnNumber · User]\n$combined"
    }

    private fun extractUserTurnText(raw: String): String {
        val attachmentsRemoved = ATTACHED_FILES_REGEX.replace(raw, "").trim()
        // If this turn itself originated from an earlier handoff, recover the user's request + initial goal
        // concisely without nesting XML wrappers across chains (A -> B -> C).
        if (attachmentsRemoved.contains(FOLLOW_UP_OPEN) && attachmentsRemoved.contains(FOLLOW_UP_CLOSE)) {
            val followUp = attachmentsRemoved.substringAfter(FOLLOW_UP_OPEN).substringBefore(FOLLOW_UP_CLOSE).trim()
            val priorGoal = PRIOR_GOAL_REGEX.find(attachmentsRemoved)?.groupValues?.getOrNull(1)?.trim()
            val collapsed = PromptExpansion.collapse(followUp).trim()
            return if (!priorGoal.isNullOrBlank() && !collapsed.contains(priorGoal)) {
                "[Earlier task goal: ${priorGoal.take(300)}]\n$collapsed"
            } else {
                collapsed
            }
        }
        return PromptExpansion.collapse(attachmentsRemoved).trim()
    }

    private fun renderSummaryTurn(turnNumber: Int, msg: ChatMessage): String? {
        val text = msg.content.trim()
        if (text.isBlank()) return null
        return "[Turn $turnNumber · Prior Summary]\n$text"
    }

    private fun renderAssistantTurn(
        turnNumber: Int,
        msg: ChatMessage,
        budget: HandoffBudgetConfig
    ): String? {
        val errors = mutableListOf<String>()
        var prose = THOUGHT_BLOCK_REGEX.replace(msg.content, "")
        prose = TOOL_TAG_REGEX.replace(prose, "")
        prose = ERROR_BLOCK_REGEX.replace(prose) { match ->
            summarizeErrorBlock(match.groupValues[1])?.let { errors.add(it) }
            ""
        }.trim()

        val tools = formatToolDigest(msg.toolCalls, budget)
        val attachments = formatAttachmentList(msg)
        val errorNote = errors.distinct().take(2).joinToString("\n") { "[Interrupted / Error: $it]" }

        val parts = listOfNotNull(
            prose.takeIf { it.isNotBlank() },
            tools.takeIf { it.isNotBlank() },
            attachments,
            errorNote.takeIf { it.isNotBlank() }
        )
        if (parts.isEmpty()) return null
        val modelTag = msg.modelId?.takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty()
        return "[Turn $turnNumber · Assistant$modelTag]\n${parts.joinToString("\n\n")}"
    }

    private fun formatToolDigest(toolCalls: List<ToolCall>, budget: HandoffBudgetConfig): String {
        val relevant = toolCalls.filterNot {
            it.toolType == ToolType.SYSTEM_NOTIFICATION || it.name == "system_notice"
        }
        if (relevant.isEmpty()) return ""
        val shown = relevant.takeLast(budget.maxToolCallsPerTurn)
        val omittedTools = relevant.size - shown.size
        return buildString {
            append("[Tools executed")
            if (omittedTools > 0) append(" ($omittedTools earlier tools omitted)")
            appendLine("]")
            shown.forEach { tc ->
                val target = tc.filePath?.takeIf { it.isNotBlank() }
                    ?: tc.command.replace('\n', ' ').trim().take(120)
                val statusBits = buildList {
                    if (tc.status.isNotBlank()) add(tc.status.lowercase())
                    if (tc.exitCode != null) add("exit=${tc.exitCode}")
                }.joinToString(", ")
                append("- ${tc.name}")
                if (target.isNotBlank()) append(": $target")
                if (statusBits.isNotBlank()) append(" ($statusBits)")
                val includeOutput = (tc.status.equals("FAILED", ignoreCase = true) ||
                    tc.status.equals("ERROR", ignoreCase = true) ||
                    (tc.exitCode != null && tc.exitCode != 0)) && tc.output.isNotBlank()
                if (includeOutput) {
                    val snippet = tc.output.trim().replace(Regex("\\s+"), " ").take(budget.maxToolOutputChars)
                    append(" -> $snippet")
                }
                appendLine()
            }
        }.trimEnd()
    }

    private fun formatAttachmentList(msg: ChatMessage): String? {
        val names = msg.attachments.mapNotNull { it.name.trim().takeIf(String::isNotEmpty) }.distinct()
        if (names.isEmpty()) return null
        return "[Attachments referenced: ${names.joinToString(", ")}]"
    }

    private fun summarizeErrorBlock(rawPayload: String): String? {
        val trimmed = rawPayload.trim()
        if (trimmed.isBlank()) return null
        if (trimmed.startsWith("{")) {
            val parsed = runCatching { Json.parseToJsonElement(trimmed) as? JsonObject }.getOrNull()
            if (parsed != null) {
                fun field(name: String): String = (parsed[name] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
                val title = field("title")
                val detail = field("userMessage").ifBlank { field("shortError") }
                val summary = listOf(title, detail).filter { it.isNotBlank() }.distinct().joinToString(" — ")
                if (summary.isNotBlank()) return summary.take(240)
            }
        }
        return trimmed.replace(Regex("\\s+"), " ").take(240)
    }

    private fun agentWireName(kind: AgentKind): String = when (kind) {
        AgentKind.AGY -> "Antigravity"
        AgentKind.CLAUDE -> "Claude Code"
        AgentKind.OPENCODE -> "OpenCode"
        AgentKind.CODEX -> "Codex"
        AgentKind.DSH -> "DeepSeek Harness"
        AgentKind.LOCAL -> "On-device"
        AgentKind.ACP -> "ACP Agents"
    }
}
// i18n: on
