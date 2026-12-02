package ai.intelli.data.remote

import ai.intelli.domain.model.McpServerSpec
import ai.intelli.domain.model.McpServerState
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class McpOAuthStateTest {

    @Test
    fun remoteHttpServerWithoutStaticHeadersSupportsOAuthSignIn() {
        val state = McpServerState(
            name = "producthunt",
            spec = McpServerSpec(
                serverName = "producthunt",
                serverUrl = "https://mcp.producthunt.com/mcp"
            ),
            isEnabled = true
        )
        assertTrue(state.supportsOAuthSignIn())
    }

    @Test
    fun loopbackHttpServerDoesNotPromptOAuthUnlessAuthUrlOrTokenPresent() {
        val local = McpServerState(
            name = "browser_mcp",
            spec = McpServerSpec(
                serverName = "browser_mcp",
                serverUrl = "http://127.0.0.1:8767/browser"
            ),
            isEnabled = true
        )
        assertFalse(local.supportsOAuthSignIn())

        val localhost = McpServerState(
            name = "local",
            spec = McpServerSpec(
                serverName = "local",
                serverUrl = "http://localhost:8080/mcp"
            ),
            isEnabled = true
        )
        assertFalse(localhost.supportsOAuthSignIn())
    }

    @Test
    fun serverWithAuthUrlOrTokenOr401ErrorSupportsOAuthAction() {
        assertTrue(
            McpServerState(
                name = "oauth-pending",
                spec = McpServerSpec(serverName = "oauth-pending", command = "npx"),
                authUrl = "https://example.com/oauth/authorize",
                isEnabled = true
            ).supportsOAuthSignIn()
        )
        assertTrue(
            McpServerState(
                name = "oauth-connected",
                spec = McpServerSpec(serverName = "oauth-connected", serverUrl = "https://example.com/mcp"),
                hasAuthToken = true,
                isEnabled = false
            ).supportsOAuthSignIn()
        )
        assertTrue(
            McpServerState(
                name = "static-headers-with-401",
                spec = McpServerSpec(
                    serverName = "static-headers-with-401",
                    serverUrl = "https://example.com/mcp",
                    headers = mapOf("X-Custom" to "val")
                ),
                error = "HTTP 401 invalid_token",
                isEnabled = true
            ).supportsOAuthSignIn()
        )
    }

    @Test
    fun disabledOrStaticHeaderServerWithoutAuthErrorSkipsOAuthPrompt() {
        assertFalse(
            McpServerState(
                name = "disabled-remote",
                spec = McpServerSpec(serverName = "disabled-remote", serverUrl = "https://mcp.producthunt.com/mcp"),
                isEnabled = false
            ).supportsOAuthSignIn()
        )
        assertFalse(
            McpServerState(
                name = "stitch",
                spec = McpServerSpec(
                    serverName = "stitch",
                    serverUrl = "https://stitch.googleapis.com/mcp",
                    headers = mapOf("X-Goog-Api-Key" to "abc")
                ),
                isEnabled = true
            ).supportsOAuthSignIn()
        )
    }
}
