package ai.intelli.data.agent.acp

import ai.intelli.data.agent.opencode.a
import ai.intelli.data.agent.opencode.bool
import ai.intelli.data.agent.opencode.long
import ai.intelli.data.agent.opencode.o
import ai.intelli.data.agent.opencode.obj
import ai.intelli.data.agent.opencode.str
import ai.intelli.data.preferences.AuthPreferences
import ai.intelli.data.remote.AgyBridgeService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

val AcpJson = Json { ignoreUnknownKeys = true; explicitNulls = false; encodeDefaults = true; isLenient = true }

class AcpUnavailableException(message: String, val disabled: Boolean = false, val outdated: Boolean = false) : Exception(message)

class AcpRpcException(message: String, val code: Int? = null) : Exception(message)

@Serializable
data class AcpProfile(
    val id: String = "",
    val name: String = "",
    val command: String = "",
    val args: List<String> = emptyList(),
    val env: Map<String, String> = emptyMap(),
    val description: String = "",
    val preset: Boolean = false,
    val enabled: Boolean = true,
    val install_type: String = "",
    val install_package: String = "",
    val archive_url: String = "",
    val archive_cmd: String = "",
    val login_hint: String = "",
    val installed: Boolean = false,
    val binary: String = "",
    val login_command: String = "",
    val compat_status: String = "",
    val compat_reason: String = ""
) {
    val isIncompatible: Boolean get() = compat_status == "unsupported" || compat_status == "mcp_only"
    val isInstallable: Boolean
        get() = !isIncompatible && (
            (install_type == "npm" && install_package.isNotBlank()) ||
                (install_type == "binary" && archive_url.isNotBlank())
            )
}

@Serializable
data class AcpInstallJob(
    val profile_id: String = "",
    val kind: String = "",
    val running: Boolean = false,
    val exit_code: Int? = null,
    val log: String = "",
    val started: String = ""
)

@Serializable
data class AcpStatus(
    val success: Boolean = false,
    val installed: Boolean = false,
    val installed_count: Int = 0,
    val running: Boolean = false,
    val profiles: List<AcpProfile> = emptyList(),
    val running_profiles: Map<String, JsonElement> = emptyMap(),
    val logs: List<String> = emptyList(),
    val error: String? = null
)

@Serializable
data class AcpProbeResult(
    val success: Boolean = false,
    val binary: String? = null,
    val protocol_version: Int = 0,
    val init_info: JsonElement? = null,
    val error: String? = null,
    val logs: List<String> = emptyList()
)

@Serializable
data class AcpRegistryAgent(
    val id: String = "",
    val name: String = "",
    val description: String = "",
    val version: String = "",
    val command: String = "",
    val args: List<String> = emptyList(),
    val icon: String = "",
    val repository: String = "",
    val install_type: String = "",
    val install_package: String = "",
    val archive_url: String = "",
    val archive_cmd: String = "",
    val login_hint: String = "",
    val compat_status: String = "",
    val compat_reason: String = "",
    val installed: Boolean = false
) {
    val isIncompatible: Boolean get() = compat_status == "unsupported" || compat_status == "mcp_only"
    val isInstallable: Boolean
        get() = !isIncompatible && (
            (install_type == "npm" && install_package.isNotBlank()) ||
                (install_type == "binary" && archive_url.isNotBlank())
            )

    fun toProfile(): AcpProfile = AcpProfile(
        id = id,
        name = name.ifBlank { id },
        command = command.ifBlank { id },
        args = args,
        description = description,
        preset = false,
        enabled = true,
        install_type = install_type,
        install_package = install_package,
        archive_url = archive_url,
        archive_cmd = archive_cmd,
        login_hint = login_hint,
        compat_status = compat_status,
        compat_reason = compat_reason,
        installed = installed
    )
}

@Serializable
data class AcpSessionRecord(
    val id: String = "",
    val profile_id: String = "",
    val title: String = "ACP Chat",
    val workspace_dir: String = "",
    val model_id: String = "",
    val mode_id: String = "",
    val archived: Boolean = false,
    val created_at: Long = 0L,
    val updated_at: Long = 0L,
    val messages: List<JsonElement> = emptyList()
)

sealed class AcpSocketEvent {
    data object Opened : AcpSocketEvent()
    data class Frame(val frame: JsonObject) : AcpSocketEvent()
    data class Closed(val error: String?, val disabled: Boolean = false, val outdated: Boolean = false) : AcpSocketEvent()
}

/** HTTP + WebSocket client talking to `/api/acp/` endpoints on Intelli's Go bridge. */
class AcpBridgeClient(private val bridge: AgyBridgeService = AgyBridgeService.instance) {
    private val jsonType = "application/json".toMediaType()
    private val client by lazy { bridge.client.newBuilder().readTimeout(180, TimeUnit.SECONDS).build() }

    private fun url(path: String) = AuthPreferences.currentBridgeHttpUrl.trimEnd('/') + "/api/acp" + path

    private suspend fun execute(request: Request): String = withContext(Dispatchers.IO) {
        client.newCall(request).execute().use { resp ->
            val text = resp.body?.string().orEmpty()
            val isJson = text.trimStart().let { it.startsWith("{") || it.startsWith("[") }
            if (resp.code == 404 && !isJson) {
                throw AcpUnavailableException("Server update required for ACP agents.", outdated = true)
            }
            if (resp.code == 503 && text.contains("\"disabled\":true")) {
                throw AcpUnavailableException("ACP agents are turned off on the server.", disabled = true)
            }
            if (!resp.isSuccessful && !isJson) error(text.trim().take(200).ifBlank { "HTTP ${resp.code}" })
            text
        }
    }

    private fun post(path: String, body: JsonElement) =
        Request.Builder().url(url(path)).post(AcpJson.encodeToString(JsonElement.serializer(), body).toRequestBody(jsonType)).build()

    suspend fun status(): Result<AcpStatus> = runCatching {
        val raw = execute(Request.Builder().url(url("/status")).get().build())
        AcpJson.decodeFromString(AcpStatus.serializer(), raw)
    }

    suspend fun saveProfile(profile: AcpProfile): Result<List<AcpProfile>> = runCatching {
        val payload = AcpJson.encodeToJsonElement(AcpProfile.serializer(), profile)
        val o = AcpJson.parseToJsonElement(execute(post("/profiles", payload))).obj() ?: error("invalid server response")
        if (o.bool("success") != true) error(o.str("error") ?: "could not save ACP agent")
        o.a("profiles")?.mapNotNull { AcpJson.decodeFromJsonElement(AcpProfile.serializer(), it) }.orEmpty()
    }

    suspend fun deleteProfile(profileId: String): Result<List<AcpProfile>> = runCatching {
        val req = Request.Builder().url(url("/profiles/" + URLEncoder.encode(profileId, "UTF-8"))).delete().build()
        val o = AcpJson.parseToJsonElement(execute(req)).obj() ?: error("invalid server response")
        if (o.bool("success") != true) error(o.str("error") ?: "could not remove ACP agent")
        o.a("profiles")?.mapNotNull { AcpJson.decodeFromJsonElement(AcpProfile.serializer(), it) }.orEmpty()
    }

    suspend fun browseRegistry(query: String = ""): Result<List<AcpRegistryAgent>> = runCatching {
        val q = URLEncoder.encode(query, "UTF-8")
        val raw = execute(Request.Builder().url(url("/registry?q=$q")).get().build())
        val o = AcpJson.parseToJsonElement(raw).obj() ?: error("invalid registry response")
        if (o.bool("success") != true) error(o.str("error") ?: "registry unavailable")
        o.a("agents")?.mapNotNull { AcpJson.decodeFromJsonElement(AcpRegistryAgent.serializer(), it) }.orEmpty()
    }

    suspend fun probe(
        command: String,
        args: List<String>,
        env: Map<String, String>,
        profileId: String? = null,
        archiveCmd: String? = null
    ): Result<AcpProbeResult> = runCatching {
        val body = buildJsonObject {
            profileId?.takeIf { it.isNotBlank() }?.let { put("profile_id", it) }
            put("command", command)
            put("args", buildJsonArray { args.forEach { add(JsonPrimitive(it)) } })
            if (env.isNotEmpty()) {
                put("env", buildJsonObject { env.forEach { (k, v) -> put(k, v) } })
            }
            archiveCmd?.takeIf { it.isNotBlank() }?.let { put("archive_cmd", it) }
        }
        AcpJson.decodeFromString(AcpProbeResult.serializer(), execute(post("/probe", body)))
    }

    suspend fun startProfile(profileId: String): Result<JsonElement> = runCatching {
        val o = AcpJson.parseToJsonElement(execute(post("/start", buildJsonObject { put("profile_id", profileId) }))).obj()
            ?: error("invalid response")
        if (o.bool("success") != true) error(o.str("error") ?: "could not start agent")
        o["init_info"] ?: JsonNull
    }

    suspend fun restartProfile(profileId: String): Result<JsonElement> = runCatching {
        val o = AcpJson.parseToJsonElement(execute(post("/restart", buildJsonObject { put("profile_id", profileId) }))).obj()
            ?: error("invalid response")
        if (o.bool("success") != true) error(o.str("error") ?: "could not restart agent")
        o["init_info"] ?: JsonNull
    }

    suspend fun installProfile(profile: AcpProfile): Result<AcpInstallJob> = runCatching {
        val payload = AcpJson.encodeToJsonElement(AcpProfile.serializer(), profile)
        val o = AcpJson.parseToJsonElement(execute(post("/install", payload))).obj()
            ?: error("invalid response")
        if (o.bool("success") != true) error(o.str("error") ?: "could not start install")
        AcpJson.decodeFromJsonElement(AcpInstallJob.serializer(), o["job"] ?: error("missing install job"))
    }

    suspend fun installJob(): Result<AcpInstallJob?> = runCatching {
        val o = AcpJson.parseToJsonElement(execute(Request.Builder().url(url("/install/job")).get().build())).obj()
            ?: error("invalid response")
        val j = o["job"]
        if (j == null || j is JsonNull) null else AcpJson.decodeFromJsonElement(AcpInstallJob.serializer(), j)
    }

    suspend fun rpc(profileId: String, method: String, params: JsonElement? = null, timeoutMs: Long? = null): Result<JsonElement> = runCatching {
        val body = buildJsonObject {
            put("profile_id", profileId)
            put("method", method)
            put("params", params ?: JsonObject(emptyMap()))
            timeoutMs?.let { put("timeout_ms", it) }
        }
        val o = AcpJson.parseToJsonElement(execute(post("/rpc", body))).obj() ?: error("bad response")
        if (o.bool("success") != true) {
            throw AcpRpcException(o.str("error")?.take(400) ?: "ACP agent error", code = o.long("code")?.toInt())
        }
        o["result"] ?: JsonNull
    }

    suspend fun reply(key: String, result: JsonElement): Result<Unit> = runCatching {
        val o = AcpJson.parseToJsonElement(
            execute(post("/requests/$key/reply", buildJsonObject { put("result", result) }))
        ).obj() ?: error("invalid response")
        if (o.bool("success") != true) error(o.str("error") ?: "could not deliver reply")
    }

    suspend fun listSessions(): Result<List<AcpSessionRecord>> = runCatching {
        val o = AcpJson.parseToJsonElement(execute(Request.Builder().url(url("/sessions")).get().build())).obj()
            ?: error("invalid sessions response")
        if (o.bool("success") != true) error(o.str("error") ?: "could not list ACP sessions")
        o.a("sessions")?.mapNotNull { AcpJson.decodeFromJsonElement(AcpSessionRecord.serializer(), it) }.orEmpty()
    }

    suspend fun getSession(id: String): Result<AcpSessionRecord> = runCatching {
        val req = Request.Builder().url(url("/sessions/" + URLEncoder.encode(id, "UTF-8"))).get().build()
        val o = AcpJson.parseToJsonElement(execute(req)).obj() ?: error("invalid session response")
        if (o.bool("success") != true) error(o.str("error") ?: "session not found")
        AcpJson.decodeFromJsonElement(AcpSessionRecord.serializer(), o["session"] ?: error("missing session"))
    }

    suspend fun saveSession(record: AcpSessionRecord): Result<Unit> = runCatching {
        val payload = AcpJson.encodeToJsonElement(AcpSessionRecord.serializer(), record)
        val o = AcpJson.parseToJsonElement(execute(post("/sessions", payload))).obj() ?: error("invalid response")
        if (o.bool("success") != true) error(o.str("error") ?: "could not save session")
    }

    suspend fun deleteSession(id: String): Result<Unit> = runCatching {
        val req = Request.Builder().url(url("/sessions/" + URLEncoder.encode(id, "UTF-8"))).delete().build()
        execute(req)
        Unit
    }

    suspend fun renameSession(id: String, title: String): Result<Unit> = runCatching {
        execute(post("/sessions/${URLEncoder.encode(id, "UTF-8")}/rename", buildJsonObject { put("title", title) }))
        Unit
    }

    suspend fun archiveSession(id: String, archived: Boolean): Result<Unit> = runCatching {
        execute(post("/sessions/${URLEncoder.encode(id, "UTF-8")}/archive", buildJsonObject { put("archived", archived) }))
        Unit
    }

    fun events(since: Long): Flow<AcpSocketEvent> = callbackFlow {
        val wsUrl = url("/ws?since=$since").replaceFirst("http", "ws")
        val listener = object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                trySend(AcpSocketEvent.Opened)
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                runCatching { AcpJson.parseToJsonElement(text).obj() }.getOrNull()?.let { trySend(AcpSocketEvent.Frame(it)) }
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                trySend(AcpSocketEvent.Closed(null))
                close()
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                val body = runCatching { response?.peekBody(4096)?.string() }.getOrNull().orEmpty()
                trySend(
                    AcpSocketEvent.Closed(
                        t.message ?: "connection failed",
                        disabled = response?.code == 503 && body.contains("\"disabled\":true"),
                        outdated = response?.code == 404
                    )
                )
                close()
            }
        }
        val ws = bridge.wsClient.newWebSocket(Request.Builder().url(wsUrl).build(), listener)
        awaitClose { ws.close(1000, null) }
    }.buffer(Channel.UNLIMITED)
}
