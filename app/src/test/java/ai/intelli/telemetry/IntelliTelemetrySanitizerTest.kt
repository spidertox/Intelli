package ai.intelli.telemetry

import ai.intelli.crash.TextScrubber
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class IntelliTelemetrySanitizerTest {
    @Test
    fun `stripUrlSecrets removes userinfo, query params, fragments, and trims whitespace`() {
        assertEquals(
            "intelli://oauth",
            TextScrubber.stripUrlSecrets("intelli://oauth?code=secret123&state=xyz#access_token=abc")
        )
        assertEquals(
            "https://example.com/callback",
            TextScrubber.stripUrlSecrets("  https://alice:hunter2@example.com/callback?token=phc_123  ")
        )
        assertEquals(
            "https://example.com:8443/done",
            TextScrubber.stripUrlSecrets("https://u:p@example.com:8443/done#code=abc?x=1")
        )
    }

    @Test
    fun `sanitizeProperties strips url keys, scrubs private IPs and paths, and preserves R8 map_id and long frame symbols`() {
        val props = mutableMapOf<String, Any>(
            "\$current_url" to "intelli://auth?code=super_secret",
            "\$deeplink_url" to "https://user:pw@app.example.com/open?session=xyz",
            "url" to "http://192.168.1.44:8080/data/user/0/ai.intelli/files/home/proj?token=abc",
            "\$exception_list" to listOf(
                mapOf(
                    "type" to "java.util.InvalidPropertiesFormatException",
                    "value" to "Bearer eyJhbGciOiJIUzI1NiJ9.payload_123 at /data/user/0/ai.intelli/files/home/secret.txt user@example.com 192.168.1.44",
                    "stacktrace" to mapOf(
                        "frames" to listOf(
                            mapOf(
                                "platform" to "java",
                                "map_id" to "ai.intelli@2.0.10+155",
                                "module" to "ai.intelli.ui.components.TerminalLauncherOnboardingDialog",
                                "function" to "launchTerminalLauncherOnboardingDialogSessionSafely",
                                "filename" to "TerminalLauncherOnboardingDialog.kt",
                                "abs_path" to "/storage/emulated/0/Download/TerminalLauncherOnboardingDialog.kt"
                            ),
                            mapOf(
                                "platform" to "java",
                                "map_id" to "ai.intelli-chroot@2.0.10+155",
                                "module" to "ai.intelli.data.remote.VeryLongRemoteBridgeClientName",
                                "function" to "connectWithVeryLongKotlinSyntheticHelperName"
                            )
                        )
                    )
                )
            ),
            "custom_note" to "api_key=sk_live_secret_value_123456",
            "agent_kind" to "ACP",
            "attachment_count" to 2
        )

        IntelliTelemetrySanitizer.sanitizeProperties(props, packageName = "ai.intelli")

        assertEquals("intelli://auth", props["\$current_url"])
        assertEquals("https://app.example.com/open", props["\$deeplink_url"])
        val scrubbedUrl = props["url"] as String
        assertFalse(scrubbedUrl.contains("192.168.1.44"))
        assertFalse(scrubbedUrl.contains("ai.intelli"))
        assertFalse(scrubbedUrl.contains("token=abc"))
        assertTrue(scrubbedUrl.contains("<ip>:8080"))
        assertTrue(scrubbedUrl.contains("~/proj"))
        assertEquals("ACP", props["agent_kind"])
        assertEquals(2, props["attachment_count"])

        val custom = props["custom_note"] as String
        assertFalse(custom.contains("sk_live_secret_value"))

        @Suppress("UNCHECKED_CAST")
        val excList = props["\$exception_list"] as List<Map<String, Any?>>
        val exc = excList.first()
        assertEquals("java.util.InvalidPropertiesFormatException", exc["type"])
        val value = exc["value"] as String
        assertFalse(value.contains("eyJhbGciOi"))
        assertFalse(value.contains("ai.intelli"))
        assertFalse(value.contains("user@example.com"))
        assertFalse(value.contains("192.168.1.44"))
        assertTrue(value.contains("~/secret.txt"))

        @Suppress("UNCHECKED_CAST")
        val frames = (exc["stacktrace"] as Map<String, Any?>)["frames"] as List<Map<String, Any?>>
        assertEquals("ai.intelli@2.0.10+155", frames[0]["map_id"])
        assertEquals("ai.intelli.ui.components.TerminalLauncherOnboardingDialog", frames[0]["module"])
        assertEquals("launchTerminalLauncherOnboardingDialogSessionSafely", frames[0]["function"])
        assertEquals("TerminalLauncherOnboardingDialog.kt", frames[0]["filename"])
        assertEquals("/sdcard/Download/TerminalLauncherOnboardingDialog.kt", frames[0]["abs_path"])
        assertEquals("ai.intelli-chroot@2.0.10+155", frames[1]["map_id"])
    }
}
