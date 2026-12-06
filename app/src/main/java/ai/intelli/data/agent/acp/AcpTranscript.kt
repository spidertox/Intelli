package ai.intelli.data.agent.acp

import ai.intelli.data.agent.opencode.a
import ai.intelli.data.agent.opencode.dbl
import ai.intelli.data.agent.opencode.long
import ai.intelli.data.agent.opencode.o
import ai.intelli.data.agent.opencode.obj
import ai.intelli.data.agent.opencode.str
import ai.intelli.data.remote.SlashCommandItem
import ai.intelli.domain.model.AiModel
import ai.intelli.domain.model.ChatAttachment
import ai.intelli.domain.model.ChatMessage
import ai.intelli.domain.model.MessageRole
import ai.intelli.domain.model.TokenUsage
import ai.intelli.domain.model.ToolCall
import ai.intelli.domain.model.ToolType
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import java.util.UUID

/** Option advertised by an ACP agent for `session/set_mode` or `configOptions[category=mode]`. */
@Serializable
data class AcpModeOption(
    val id: String,
    val name: String,
    val description: String = ""
)

/** A pending ACP permission or elicitation callback awaiting user response. */
data class AcpPendingRequest(
    val key: String,
    val profileId: String,
    val sessionId: String?,
    val method: String,
    val params: JsonObject
) {
    val isPermission: Boolean get() = method == "session/request_permission"
}

/**
 * In-memory conversation transcript for one ACP session.
 * Consumes standard ACP `session/update` notifications (`agent_message_chunk`, `agent_thought_chunk`,
 * `tool_call`, `tool_call_update`, `plan`, `config_option_update`, `current_mode_update`, `usage_update`,
 * `available_commands_update`, `compaction_update`, `notice`) as well as locally persisted history turns,
 * and projects everything into Intelli's shared [ChatMessage] list.
 */
class AcpTranscript(var sessionId: String = "") {

    class TurnState(
        val id: String,
        val userMessage: ChatMessage,
        var assistantId: String = UUID.randomUUID().toString(),
        var modelId: String? = null,
        var streaming: Boolean = true,
        var startedAt: Long = System.currentTimeMillis()
    ) {
        val text = StringBuilder()
        val thought = StringBuilder()
        val orderedParts = mutableListOf<Part>()
        val tools = LinkedHashMap<String, ToolState>()
        var planText: String? = null
        var errorTitle: String? = null
        var errorBody: String? = null
        var usage: TokenUsage? = null
        var thoughtStartMs: Long = 0L
        var thoughtDurationMs: Long = 0L
        var durationMs: Long = 0L

        sealed class Part {
            data class Text(val sb: StringBuilder) : Part()
            data class Tool(val id: String) : Part()
        }
    }

    class ToolState(
        val id: String,
        var name: String,
        var kind: String,
        var title: String,
        var status: String,
        var command: String,
        var filePath: String? = null,
        val output: StringBuilder = StringBuilder()
    ) {
        fun toToolCall(): ToolCall {
            val mappedType = mapToolKind(kind, name)
            val uiStatus = when (status.lowercase()) {
                "completed", "success" -> "SUCCESS"
                "failed", "error", "cancelled" -> "FAILED"
                else -> "RUNNING"
            }
            return ToolCall(
                id = id,
                name = name.ifBlank { kind.ifBlank { "tool" } },
                toolType = mappedType,
                command = command.ifBlank { title.ifBlank { filePath ?: name } },
                status = uiStatus,
                output = output.toString(),
                filePath = filePath
            )
        }
    }

    private val turns = mutableListOf<TurnState>()
    private val storedMessages = mutableListOf<ChatMessage>()
    var activeTurn: TurnState? = null
        private set

    var reportedModels: List<AiModel> = emptyList()
    var currentModelId: String? = null
    var reportedModes: List<AcpModeOption> = emptyList()
    var currentModeId: String? = null
    var modelConfigId: String? = null
    var modeConfigId: String? = null
    var reportedCommands: List<SlashCommandItem> = emptyList()
    var lastUpdatedTitle: String? = null

    val isTurnActive: Boolean get() = activeTurn?.streaming == true

    fun reset(id: String) {
        sessionId = id
        turns.clear()
        storedMessages.clear()
        activeTurn = null
        lastUpdatedTitle = null
    }

    fun loadStoredMessages(msgs: List<ChatMessage>) {
        storedMessages.clear()
        storedMessages.addAll(msgs)
        turns.clear()
        activeTurn = null
    }

    /** Begins an optimistic turn when the user sends [promptText]. */
    fun beginUserTurn(promptText: String, attachments: List<ChatAttachment>, modelId: String?): TurnState {
        val userMsg = ChatMessage(
            id = "acp-u-" + UUID.randomUUID(),
            conversationId = sessionId,
            role = MessageRole.USER,
            content = promptText,
            attachments = attachments,
            createdAt = System.currentTimeMillis()
        )
        val t = TurnState(
            id = "turn-" + UUID.randomUUID(),
            userMessage = userMsg,
            modelId = modelId
        )
        turns.add(t)
        activeTurn = t
        return t
    }

    /** Applies any ACP `session/new` / `session/load` setup payload (`models`, `modes`, `configOptions`). */
    fun applySessionSetup(res: JsonObject) {
        res.o("models")?.let { m ->
            m.str("currentModelId")?.takeIf { it.isNotBlank() }?.let { currentModelId = it }
            val list = m.a("availableModels").orEmpty().mapNotNull { el ->
                val obj = el.obj() ?: return@mapNotNull null
                val id = obj.str("modelId") ?: obj.str("id") ?: return@mapNotNull null
                AiModel.fromApi(id, obj.str("name"), obj.str("description"))
            }
            if (list.isNotEmpty()) reportedModels = list
        }
        res.o("modes")?.let { ms ->
            ms.str("currentModeId")?.takeIf { it.isNotBlank() }?.let { currentModeId = it }
            val list = ms.a("availableModes").orEmpty().mapNotNull { el ->
                val obj = el.obj() ?: return@mapNotNull null
                val id = obj.str("id") ?: return@mapNotNull null
                AcpModeOption(id, obj.str("name") ?: id, obj.str("description").orEmpty())
            }
            if (list.isNotEmpty()) reportedModes = list
        }
        res.a("configOptions")?.let { applyConfigOptions(it) }
    }

    private fun applyConfigOptions(options: JsonArray) {
        options.mapNotNull { it.obj() }.forEach { opt ->
            val category = opt.str("category").orEmpty().lowercase()
            val configId = opt.str("id") ?: return@forEach
            val currentVal = opt.str("currentValue")
            val choices = extractConfigChoices(opt["options"])
            when {
                category == "model" || configId.equals("model", ignoreCase = true) -> {
                    modelConfigId = configId
                    if (!currentVal.isNullOrBlank()) currentModelId = currentVal
                    if (choices.isNotEmpty()) {
                        reportedModels = choices.map { (v, n, d) -> AiModel.fromApi(v, n, d) }
                    }
                }
                category == "mode" || configId.equals("mode", ignoreCase = true) -> {
                    modeConfigId = configId
                    if (!currentVal.isNullOrBlank()) currentModeId = currentVal
                    if (choices.isNotEmpty()) {
                        reportedModes = choices.map { (v, n, d) -> AcpModeOption(v, n, d) }
                    }
                }
            }
        }
    }

    private fun extractConfigChoices(el: JsonElement?): List<Triple<String, String, String>> {
        val arr = el as? JsonArray ?: return emptyList()
        val out = mutableListOf<Triple<String, String, String>>()
        for (item in arr) {
            val o = item.obj() ?: continue
            val groupOpts = o.a("options")
            if (groupOpts != null) {
                out.addAll(extractConfigChoices(groupOpts))
            } else {
                val value = o.str("value") ?: o.str("id") ?: continue
                val name = o.str("name") ?: value
                val desc = o.str("description").orEmpty()
                out.add(Triple(value, name, desc))
            }
        }
        return out
    }

    /** Applies one ACP `session/update` notification `params` object. Returns true if visible state changed. */
    fun applyUpdate(params: JsonObject): Boolean {
        val upd = params.o("update") ?: params
        val kind = upd.str("sessionUpdate") ?: return false
        when (kind) {
            "config_option_update", "config_options_update" -> {
                upd.a("configOptions")?.let { applyConfigOptions(it) }
                return true
            }
            "current_mode_update" -> {
                upd.str("currentModeId")?.takeIf { it.isNotBlank() }?.let { currentModeId = it }
                return true
            }
            "available_commands_update" -> {
                val cmds = upd.a("availableCommands").orEmpty().mapNotNull { c ->
                    val o = c.obj() ?: return@mapNotNull null
                    val n = o.str("name")?.trim()?.removePrefix("/") ?: return@mapNotNull null
                    val hint = o.o("input")?.str("hint").orEmpty()
                    SlashCommandItem(
                        name = n,
                        command = "/$n",
                        description = o.str("description").orEmpty(),
                        type = "command",
                        argumentHint = hint
                    )
                }
                reportedCommands = cmds
                return true
            }
            "session_info_update" -> {
                upd.str("title")?.trim()?.takeIf { it.isNotBlank() }?.let { lastUpdatedTitle = it }
                return true
            }
        }

        val t = ensureTurnForStream()
        when (kind) {
            "agent_message_chunk", "agent_message" -> {
                val chunk = extractBlockText(upd["content"])
                if (!chunk.isNullOrEmpty()) {
                    appendProse(t, chunk)
                    return true
                }
            }
            "agent_thought_chunk", "agent_thought" -> {
                val chunk = extractBlockText(upd["content"])
                if (!chunk.isNullOrEmpty()) {
                    if (t.thoughtStartMs == 0L) t.thoughtStartMs = System.currentTimeMillis()
                    t.thought.append(chunk)
                    t.thoughtDurationMs = (System.currentTimeMillis() - t.thoughtStartMs).coerceAtLeast(0L)
                    return true
                }
            }
            "tool_call", "tool_call_update" -> {
                val id = upd.str("toolCallId") ?: ("tc-" + (t.tools.size + 1))
                val existing = t.tools[id]
                val title = upd.str("title") ?: existing?.title ?: upd.str("name") ?: "Tool"
                val toolKind = upd.str("kind") ?: existing?.kind ?: "other"
                val name = upd.str("name") ?: existing?.name ?: toolKind
                val status = upd.str("status") ?: existing?.status ?: if (kind == "tool_call") "pending" else "in_progress"
                val locPath = upd.a("locations")?.firstOrNull()?.obj()?.str("path") ?: existing?.filePath
                val rawCmd = extractCommandFromInput(upd["rawInput"]) ?: existing?.command ?: locPath ?: title

                val state = existing ?: ToolState(id, name, toolKind, title, status, rawCmd, locPath).also {
                    t.tools[id] = it
                    t.orderedParts.add(TurnState.Part.Tool(id))
                }
                state.title = title
                if (!upd.str("name").isNullOrBlank()) state.name = upd.str("name")!!
                if (!upd.str("kind").isNullOrBlank()) state.kind = upd.str("kind")!!
                state.status = status
                if (!locPath.isNullOrBlank()) state.filePath = locPath
                if (rawCmd.isNotBlank()) state.command = rawCmd

                val extra = extractToolContent(upd)
                if (extra.isNotBlank()) {
                    if (kind == "tool_call_update" && state.output.isNotEmpty() && !extra.startsWith("---")) {
                        // Replace snapshot content when full rawOutput arrives, else append delta cleanly.
                        if (upd["rawOutput"] != null) {
                            state.output.clear()
                        } else if (!state.output.endsWith("\n")) {
                            state.output.append('\n')
                        }
                    }
                    state.output.append(extra)
                }
                return true
            }
            "plan", "plan_update" -> {
                val entries = upd.a("entries").orEmpty().mapNotNull { it.obj() }
                if (entries.isNotEmpty()) {
                    t.planText = entries.joinToString("\n") { e ->
                        val mark = if (e.str("status") == "completed") "x" else " "
                        "- [$mark] ${e.str("content").orEmpty()}"
                    }
                    return true
                }
            }
            "usage_update" -> {
                val used = (upd.long("used") ?: 0L).toInt()
                val size = (upd.long("size") ?: 0L).toInt()
                val cost = upd.o("cost")?.dbl("amount")
                t.usage = TokenUsage(
                    promptTokens = used,
                    totalTokens = size.takeIf { it > 0 } ?: used,
                    costUsd = cost,
                    model = t.modelId
                )
                return true
            }
            "notice" -> {
                val title = upd.str("title")?.trim().orEmpty()
                val desc = upd.str("description")?.trim().orEmpty()
                if (title.isNotBlank()) {
                    val notice = if (desc.isNotBlank()) "> **$title**: $desc\n\n" else "> **$title**\n\n"
                    appendProse(t, notice)
                    return true
                }
            }
            "compaction_summary_chunk" -> {
                val chunk = extractBlockText(upd["content"])
                if (!chunk.isNullOrEmpty()) {
                    appendProse(t, chunk)
                    return true
                }
            }
        }
        return false
    }

    private fun ensureTurnForStream(): TurnState {
        activeTurn?.let { return it }
        val syntheticUser = ChatMessage(
            id = "acp-u-" + UUID.randomUUID(),
            conversationId = sessionId,
            role = MessageRole.USER,
            content = "",
            createdAt = System.currentTimeMillis()
        )
        return TurnState("turn-" + UUID.randomUUID(), syntheticUser, modelId = currentModelId).also {
            turns.add(it)
            activeTurn = it
        }
    }

    private fun appendProse(t: TurnState, chunk: String) {
        t.text.append(chunk)
        val last = t.orderedParts.lastOrNull()
        if (last is TurnState.Part.Text) {
            last.sb.append(chunk)
        } else {
            t.orderedParts.add(TurnState.Part.Text(StringBuilder(chunk)))
        }
    }

    fun finishActiveTurn(errorTitle: String? = null, errorMessage: String? = null, usageOverride: TokenUsage? = null) {
        val t = activeTurn ?: return
        t.streaming = false
        t.durationMs = (System.currentTimeMillis() - t.startedAt).coerceAtLeast(0L)
        if (!errorMessage.isNullOrBlank()) {
            t.errorTitle = errorTitle ?: "ACP Error"
            t.errorBody = errorMessage
        }
        if (usageOverride != null) t.usage = usageOverride
        t.tools.values.forEach { tc ->
            if (tc.status.equals("pending", true) || tc.status.equals("in_progress", true) || tc.status.equals("inProgress", true)) {
                tc.status = if (errorMessage != null) "failed" else "completed"
            }
        }
        activeTurn = null
    }

    fun toChatMessages(): List<ChatMessage> {
        val out = mutableListOf<ChatMessage>()
        out.addAll(storedMessages)
        for (t in turns) {
            if (t.userMessage.content.isNotBlank() || t.userMessage.attachments.isNotEmpty()) {
                out.add(t.userMessage)
            }
            val body = buildString {
                if (t.thought.isNotEmpty()) {
                    val tag = if (t.thoughtDurationMs > 0) ":${t.thoughtDurationMs}" else ""
                    append("<!-- thought$tag -->\n").append(t.thought).append("\n<!-- /thought -->\n")
                }
                for (part in t.orderedParts) {
                    when (part) {
                        is TurnState.Part.Text -> append(part.sb)
                        is TurnState.Part.Tool -> {
                            if (isNotEmpty() && !endsWith("\n")) append('\n')
                            append("<!-- tool_call:${part.id} -->\n")
                        }
                    }
                }
                t.planText?.takeIf { it.isNotBlank() }?.let { plan ->
                    if (isNotEmpty() && !endsWith("\n")) append("\n\n")
                    append(plan)
                }
                t.errorBody?.takeIf { it.isNotBlank() }?.let { err ->
                    val errJson = buildJsonObject {
                        put("title", t.errorTitle ?: "ACP Error")
                        put("userMessage", err)
                        put("shortError", err)
                    }.toString()
                    if (isNotEmpty() && !endsWith("\n")) append("\n\n")
                    append("<!-- error -->\n").append(errJson).append("\n<!-- /error -->")
                }
            }.trim()

            val tools = t.tools.values.map { it.toToolCall() }
            if (body.isNotEmpty() || tools.isNotEmpty() || t.streaming) {
                out.add(
                    ChatMessage(
                        id = t.assistantId,
                        conversationId = sessionId,
                        role = MessageRole.ASSISTANT,
                        content = body,
                        thoughtText = t.thought.toString().takeIf { it.isNotBlank() },
                        thoughtDurationMs = t.thoughtDurationMs.takeIf { it > 0L },
                        toolCalls = tools,
                        isStreaming = t.streaming,
                        tokenUsage = t.usage,
                        createdAt = t.startedAt,
                        modelId = t.modelId
                    )
                )
            }
        }
        return out
    }

    private fun extractBlockText(el: JsonElement?): String? {
        if (el is JsonPrimitive) return el.contentOrNull
        if (el is JsonArray) {
            return el.mapNotNull { extractBlockText(it) }.joinToString("").takeIf { it.isNotEmpty() }
        }
        val o = el as? JsonObject ?: return null
        return when (o.str("type")) {
            "text" -> o.str("text")
            "resource_link" -> o.str("uri") ?: o.str("name")
            "resource" -> o.o("resource")?.str("text")
            else -> o.str("text")
        }
    }

    private fun extractCommandFromInput(el: JsonElement?): String? {
        val o = el as? JsonObject ?: return (el as? JsonPrimitive)?.contentOrNull
        return o.str("command")
            ?: o.str("cmd")
            ?: o.str("path")
            ?: o.str("file_path")
            ?: o.str("query")
            ?: o.str("pattern")
            ?: o.str("url")
    }

    private fun extractToolContent(upd: JsonObject): String {
        val parts = mutableListOf<String>()
        upd.a("content")?.forEach { c ->
            val o = c.obj() ?: return@forEach
            when (o.str("type")) {
                "content" -> extractBlockText(o["content"])?.let { parts.add(it) }
                "diff" -> {
                    val path = o.str("path").orEmpty()
                    val oldText = o.str("oldText").orEmpty()
                    val newText = o.str("newText").orEmpty()
                    parts.add(buildSimpleDiff(path, oldText, newText))
                }
                "terminal" -> o.str("terminalId")?.let { parts.add("[terminal: $it]") }
                "text" -> o.str("text")?.let { parts.add(it) }
            }
        }
        val rawOut = upd["rawOutput"]
        if (rawOut is JsonPrimitive && rawOut.isString && rawOut.content.isNotBlank()) {
            parts.add(rawOut.content)
        } else if (rawOut is JsonObject) {
            val stdout = rawOut.str("stdout").orEmpty()
            val stderr = rawOut.str("stderr").orEmpty()
            val text = rawOut.str("output").orEmpty().ifBlank { rawOut.str("text").orEmpty() }
            listOf(text, stdout, stderr).filter { it.isNotBlank() }.forEach { parts.add(it) }
        }
        return parts.filter { it.isNotBlank() }.joinToString("\n")
    }

    private fun buildSimpleDiff(path: String, oldText: String, newText: String): String = buildString {
        if (path.isNotBlank()) append("--- a/").appendLine(path).append("+++ b/").appendLine(path)
        if (oldText.isNotEmpty()) oldText.lines().take(60).forEach { append("- ").appendLine(it) }
        if (newText.isNotEmpty()) newText.lines().take(60).forEach { append("+ ").appendLine(it) }
    }.trimEnd()

    companion object {
        fun mapToolKind(kind: String, name: String): ToolType = when (kind.lowercase()) {
            "read" -> ToolType.VIEW_FILE
            "edit", "delete", "move" -> ToolType.EDIT_FILE
            "search" -> ToolType.GREP_SEARCH
            "execute" -> ToolType.BASH
            "fetch" -> ToolType.READ_URL
            else -> when {
                name.contains("bash", true) || name.contains("shell", true) || name.contains("exec", true) -> ToolType.BASH
                name.contains("read", true) || name.contains("view", true) -> ToolType.VIEW_FILE
                name.contains("edit", true) || name.contains("write", true) || name.contains("patch", true) -> ToolType.EDIT_FILE
                name.contains("grep", true) || name.contains("search", true) -> ToolType.GREP_SEARCH
                name.contains("find", true) || name.contains("glob", true) -> ToolType.FIND
                else -> ToolType.UNKNOWN
            }
        }
    }
}
