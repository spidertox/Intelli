package ai.intelli.data.remote.services

import ai.intelli.data.preferences.AuthPreferences
import ai.intelli.domain.model.McpOAuthSignInSession
import ai.intelli.domain.model.McpServerSpec
import ai.intelli.domain.model.McpServerState
import ai.intelli.domain.model.McpToolInfo
import exa.language_server_pb.CompleteMcpOAuthRequest
import exa.language_server_pb.DisconnectMcpOAuthRequest
import exa.language_server_pb.GetMcpServerStatesRequest
import exa.language_server_pb.PluginAuthSignInMode
import exa.language_server_pb.RefreshMcpServersRequest
import exa.language_server_pb.StartMcpOAuthSignInRequest
import exa.language_server_pb.ToggleMcpServerRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Dedicated RPC service for Model Context Protocol (MCP) server states, refreshing, and toggling.
 * Uses typed Square Wire AgyLanguageService gRPC client.
 */
class AgyMcpService {
    companion object {
        private const val TAG = "AgyMcpService"
        val instance by lazy { AgyMcpService() }
    }

    suspend fun getMcpServerStates(hubUrl: String = AuthPreferences.currentHubUrl): Result<List<McpServerState>> = withContext(Dispatchers.IO) {
        val req = GetMcpServerStatesRequest()
        AgyLanguageService.GetMcpServerStates().executeSafely(req).map { res ->
            res.states.map { state ->
                val spec = state.spec
                val name = spec?.server_name?.takeIf { it.isNotBlank() } ?: "mcp_server"
                val envMap = spec?.env ?: emptyMap()
                val headersMap = spec?.headers ?: emptyMap()
                val disabled = spec?.disabled ?: false

                val domainSpec = McpServerSpec(
                    serverName = name,
                    command = spec?.command ?: "",
                    args = spec?.args ?: emptyList(),
                    env = envMap,
                    serverUrl = spec?.server_url ?: "",
                    headers = headersMap,
                    disabled = disabled,
                    cwd = spec?.cwd ?: ""
                )

                val toolsList = state.tools.map { t ->
                    McpToolInfo(
                        name = t.name,
                        description = t.description,
                        inputSchema = t.json_schema_string
                    )
                }

                McpServerState(
                    name = name,
                    spec = domainSpec,
                    status = state.status.name,
                    error = state.error.takeIf { it.isNotBlank() },
                    tools = toolsList,
                    instructions = state.instructions.takeIf { it.isNotBlank() },
                    isEnabled = !disabled,
                    authUrl = state.auth_url.takeIf { it.isNotBlank() },
                    hasAuthToken = state.has_auth_token
                )
            }
        }
    }

    suspend fun refreshMcpServers(hubUrl: String = AuthPreferences.currentHubUrl): Result<Unit> = withContext(Dispatchers.IO) {
        val req = RefreshMcpServersRequest()
        AgyLanguageService.RefreshMcpServers().executeSafely(req).map { }
    }

    suspend fun toggleMcpServer(serverName: String, enabled: Boolean, hubUrl: String = AuthPreferences.currentHubUrl): Result<Unit> = withContext(Dispatchers.IO) {
        val req = ToggleMcpServerRequest(
            server_name = serverName,
            enabled = enabled
        )
        AgyLanguageService.ToggleMcpServer().executeSafely(req).map { }
    }

    suspend fun startMcpOAuthSignIn(
        serverName: String,
        pasteMode: Boolean = false,
        hubUrl: String = AuthPreferences.currentHubUrl
    ): Result<McpOAuthSignInSession> = withContext(Dispatchers.IO) {
        val mode = if (pasteMode) {
            PluginAuthSignInMode.PLUGIN_AUTH_SIGN_IN_MODE_PASTE
        } else {
            PluginAuthSignInMode.PLUGIN_AUTH_SIGN_IN_MODE_REDIRECT
        }
        val req = StartMcpOAuthSignInRequest(server_name = serverName, mode = mode)
        AgyLanguageService.StartMcpOAuthSignIn().executeSafely(req).map { res ->
            McpOAuthSignInSession(
                serverName = serverName,
                authUrl = res.auth_url,
                isPasteMode = res.mode == PluginAuthSignInMode.PLUGIN_AUTH_SIGN_IN_MODE_PASTE ||
                    (res.mode == PluginAuthSignInMode.PLUGIN_AUTH_SIGN_IN_MODE_UNSPECIFIED && pasteMode)
            )
        }
    }

    suspend fun completeMcpOAuth(
        serverName: String,
        authorizationCode: String,
        hubUrl: String = AuthPreferences.currentHubUrl
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val req = CompleteMcpOAuthRequest(
            server_name = serverName,
            authorization_code = authorizationCode
        )
        AgyLanguageService.CompleteMcpOAuth().executeSafely(req).map { }
    }

    suspend fun disconnectMcpOAuth(
        serverName: String,
        account: String = "",
        hubUrl: String = AuthPreferences.currentHubUrl
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val req = DisconnectMcpOAuthRequest(
            server_name = serverName,
            account = account
        )
        AgyLanguageService.DisconnectMcpOAuth().executeSafely(req).map { }
    }
}
