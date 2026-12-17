package ai.intelli.telemetry

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IntelliTelemetryConfigPolicyTest {
    @Test
    fun `debug build stays disabled when debug token is blank even if release token exists`() {
        val resolved = TelemetryConfigPolicy.resolveConfig(
            isDebug = true,
            provenanceMatched = true,
            releaseCertConfigured = true,
            isOfficialRelease = false,
            releaseToken = "phc_prod_123",
            debugToken = "   ",
            host = "https://us.i.posthog.com",
            applicationId = "ai.intldev",
            apkSuffix = "",
            targetSdk = 28,
            versionName = "2.0.10",
            versionCode = 155
        )
        assertNull(resolved)
    }

    @Test
    fun `debug build uses debug token when explicitly configured`() {
        val resolved = TelemetryConfigPolicy.resolveConfig(
            isDebug = true,
            provenanceMatched = true,
            releaseCertConfigured = true,
            isOfficialRelease = false,
            releaseToken = "phc_prod_123",
            debugToken = " phc_stage_456 ",
            host = "https://us.i.posthog.com",
            applicationId = "ai.intldev",
            apkSuffix = "",
            targetSdk = 28,
            versionName = "2.0.10",
            versionCode = 155
        )
        assertEquals("phc_stage_456", resolved?.projectToken)
        assertEquals("https://us.i.posthog.com", resolved?.host)
        assertEquals("ai.intldev@2.0.10+155", resolved?.releaseIdentifier)
        assertTrue(resolved?.isDebugBuild == true)
    }

    @Test
    fun `unofficial release build stays disabled even when release token exists`() {
        assertNull(
            TelemetryConfigPolicy.resolveConfig(
                isDebug = false,
                provenanceMatched = true,
                releaseCertConfigured = true,
                isOfficialRelease = false,
                releaseToken = "phc_prod_123",
                debugToken = "",
                host = "https://us.i.posthog.com",
                applicationId = "ai.intelli",
                apkSuffix = "",
                targetSdk = 28,
                versionName = "2.0.10",
                versionCode = 155
            )
        )
        assertNull(
            TelemetryConfigPolicy.resolveConfig(
                isDebug = false,
                provenanceMatched = false,
                releaseCertConfigured = true,
                isOfficialRelease = true,
                releaseToken = "phc_prod_123",
                debugToken = "",
                host = "https://us.i.posthog.com",
                applicationId = "ai.intelli",
                apkSuffix = "",
                targetSdk = 28,
                versionName = "2.0.10",
                versionCode = 155
            )
        )
        assertNull(
            TelemetryConfigPolicy.resolveConfig(
                isDebug = false,
                provenanceMatched = true,
                releaseCertConfigured = false,
                isOfficialRelease = true,
                releaseToken = "phc_prod_123",
                debugToken = "",
                host = "https://us.i.posthog.com",
                applicationId = "ai.intelli",
                apkSuffix = "",
                targetSdk = 28,
                versionName = "2.0.10",
                versionCode = 155
            )
        )
    }

    @Test
    fun `official release resolves trimmed token and blocks blank host or blank release token`() {
        val resolved = TelemetryConfigPolicy.resolveConfig(
            isDebug = false,
            provenanceMatched = true,
            releaseCertConfigured = true,
            isOfficialRelease = true,
            releaseToken = " phc_prod_123 ",
            debugToken = "",
            host = " https://us.i.posthog.com ",
            applicationId = "ai.intelli",
            apkSuffix = "-chroot",
            targetSdk = 28,
            versionName = "2.0.10",
            versionCode = 155
        )
        assertEquals("phc_prod_123", resolved?.projectToken)
        assertEquals("https://us.i.posthog.com", resolved?.host)
        assertEquals("ai.intelli-chroot@2.0.10+155", resolved?.releaseIdentifier)
        assertFalse(resolved?.isDebugBuild ?: true)

        assertNull(
            TelemetryConfigPolicy.resolveConfig(
                isDebug = false,
                provenanceMatched = true,
                releaseCertConfigured = true,
                isOfficialRelease = true,
                releaseToken = "",
                debugToken = "",
                host = "https://us.i.posthog.com",
                applicationId = "ai.intelli",
                apkSuffix = "",
                targetSdk = 28,
                versionName = "2.0.10",
                versionCode = 155
            )
        )
        assertNull(
            TelemetryConfigPolicy.resolveConfig(
                isDebug = false,
                provenanceMatched = true,
                releaseCertConfigured = true,
                isOfficialRelease = true,
                releaseToken = "phc_prod_123",
                debugToken = "",
                host = " ",
                applicationId = "ai.intelli",
                apkSuffix = "",
                targetSdk = 28,
                versionName = "2.0.10",
                versionCode = 155
            )
        )
    }

    @Test
    fun `official release formats variant-specific releaseIdentifier values without collisions`() {
        val normal = TelemetryConfigPolicy.formatReleaseIdentifier("ai.intelli", "", 28, "2.0.10", 155)
        val chroot = TelemetryConfigPolicy.formatReleaseIdentifier("ai.intelli", "-chroot", 28, "2.0.10", 155)
        val x86 = TelemetryConfigPolicy.formatReleaseIdentifier("ai.intelli", "-x86_64", 28, "2.0.10", 155)
        val sdk35 = TelemetryConfigPolicy.formatReleaseIdentifier("ai.intelli", "", 35, "2.0.10", 155)
        assertEquals("ai.intelli@2.0.10+155", normal)
        assertEquals("ai.intelli-chroot@2.0.10+155", chroot)
        assertEquals("ai.intelli-x86_64@2.0.10+155", x86)
        assertEquals("ai.intelli-sdk35@2.0.10+155", sdk35)
    }
}
