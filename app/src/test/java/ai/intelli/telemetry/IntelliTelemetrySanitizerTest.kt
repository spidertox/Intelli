package ai.intelli.telemetry

import ai.intelli.crash.TextScrubber
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class IntelliTelemetrySanitizerTest {
    @Test
    fun `stripUrlSecrets removes userinfo, query params, and fragments`() {
        assertEquals(
            "intelli://oauth",
            TextScrubber.stripUrlSecrets("intelli://oauth?code=secret123&state=xyz#access_token=abc")
        )
        assertEquals(
            "https://example.com/callback",
            TextScrubber.stripUrlSecrets("https://alice:hunter2@example.com/callback?token=phc_123")
        )
        assertEquals(
            "https://example.com:8443/done",
            TextScrubber.stripUrlSecrets("https://u:p@example.com:8443/done#code=abc?x=1")
        )
    }

    @Test
    fun `sanitizeProperties strips url keys and scrubs tokens, emails, and app paths in strings and exception maps`() {
        val props = mutableMapOf<String, Any>(
            "\$current_url" to "intelli://auth?code=super_secret",
            "\$deeplink_url" to "https://user:pw@app.example.com/open?session=xyz",
            "\$exception_list" to listOf(
                mapOf(
                    "type" to "IllegalStateException",
                    "value" to "Bearer eyJhbGciOiJIUzI1NiJ9.payload_123 at /data/user/0/ai.intelli/files/home/secret.txt user@example.com 192.168.1.44"
                )
            ),
            "custom_note" to "api_key=sk_live_secret_value_123456",
            "agent_kind" to "ACP",
            "attachment_count" to 2
        )

        IntelliTelemetrySanitizer.sanitizeProperties(props, packageName = "ai.intelli")

        assertEquals("intelli://auth", props["\$current_url"])
        assertEquals("https://app.example.com/open", props["\$deeplink_url"])
        assertEquals("ACP", props["agent_kind"])
        assertEquals(2, props["attachment_count"])

        val custom = props["custom_note"] as String
        assertFalse(custom.contains("sk_live_secret_value"))

        @Suppress("UNCHECKED_CAST")
        val excList = props["\$exception_list"] as List<Map<String, Any?>>
        val value = excList.first()["value"] as String
        assertFalse(value.contains("eyJhbGciOi"))
        assertFalse(value.contains("ai.intelli"))
        assertFalse(value.contains("user@example.com"))
        assertFalse(value.contains("192.168.1.44"))
        assertTrue(value.contains("~/secret.txt"))
    }
}
