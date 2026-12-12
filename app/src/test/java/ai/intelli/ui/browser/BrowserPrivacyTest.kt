package ai.intelli.ui.browser

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class BrowserPrivacyTest {

    @Before
    fun resetDefaults() {
        BrowserPrivacy.setAdBlockEnabled(null, true)
        BrowserPrivacy.setHttpsFirstEnabled(null, true)
        BrowserPrivacy.setDoNotTrackEnabled(null, false)
        BrowserPrivacy.clearSessionState()
    }

    @After
    fun cleanUp() {
        resetDefaults()
    }

    @Test
    fun blocksKnownThirdPartyTrackersAndSubdomains() {
        assertTrue(
            BrowserPrivacy.shouldBlockRequest(
                requestUrl = "https://securepubads.g.doubleclick.net/gampad/ads?sz=300x250&v={1}",
                pageUrl = "https://example.org/news/story",
                isMainFrame = false
            )
        )
        assertTrue(
            BrowserPrivacy.shouldBlockRequest(
                requestUrl = "https://www.google-analytics.com/analytics.js",
                pageUrl = "https://news.ycombinator.com/",
                isMainFrame = false
            )
        )
    }

    @Test
    fun doesNotMatchSuffixWithoutDomainBoundary() {
        assertFalse(
            BrowserPrivacy.shouldBlockRequest(
                requestUrl = "https://notdoubleclick.net/script.js",
                pageUrl = "https://example.org/",
                isMainFrame = false
            )
        )
    }

    @Test
    fun exemptsMainFrameSameSiteLocalhostAndGoogleSignIn() {
        assertFalse(
            BrowserPrivacy.shouldBlockRequest(
                requestUrl = "https://doubleclick.net/",
                pageUrl = "https://example.org/",
                isMainFrame = true
            )
        )
        assertFalse(
            BrowserPrivacy.shouldBlockRequest(
                requestUrl = "https://analytics.example.co.uk/beacon",
                pageUrl = "https://www.example.co.uk/home",
                isMainFrame = false
            )
        )
        assertFalse(
            BrowserPrivacy.shouldBlockRequest(
                requestUrl = "https://doubleclick.net/localhost-test",
                pageUrl = "http://localhost:8080/",
                isMainFrame = true
            )
        )
        assertFalse(
            BrowserPrivacy.shouldBlockRequest(
                requestUrl = "http://localhost:3000/telemetry",
                pageUrl = "https://example.org/",
                isMainFrame = false
            )
        )
        assertFalse(
            BrowserPrivacy.shouldBlockRequest(
                requestUrl = "https://www.googletagmanager.com/gtag/js",
                pageUrl = "https://accounts.google.com/v3/signin",
                isMainFrame = false
            )
        )
    }

    @Test
    fun respectsAdBlockToggle() {
        BrowserPrivacy.setAdBlockEnabled(null, false)
        assertFalse(
            BrowserPrivacy.shouldBlockRequest(
                requestUrl = "https://doubleclick.net/pixel",
                pageUrl = "https://example.org/",
                isMainFrame = false
            )
        )
    }

    @Test
    fun upgradesPublicHttpToHttpsAndHonorsFallbackAndPorts() {
        assertEquals(
            "https://example.com/docs?q=1#top",
            BrowserPrivacy.maybeUpgradeUrlToHttps("http://example.com/docs?q=1#top")
        )
        assertEquals(
            "https://example.com/path",
            BrowserPrivacy.maybeUpgradeUrlToHttps("http://example.com:80/path")
        )
        assertNull(BrowserPrivacy.maybeUpgradeUrlToHttps("https://example.com/already"))
        assertNull(BrowserPrivacy.maybeUpgradeUrlToHttps("http://localhost:8080/"))
        assertNull(BrowserPrivacy.maybeUpgradeUrlToHttps("http://192.168.1.50/admin"))
        assertNull(BrowserPrivacy.maybeUpgradeUrlToHttps("http://1.1.1.1/"))
        assertNull(BrowserPrivacy.maybeUpgradeUrlToHttps("http://example.com:8080/custom"))

        BrowserPrivacy.markHttpFallbackHost("https://example.com/docs")
        assertNull(BrowserPrivacy.maybeUpgradeUrlToHttps("http://example.com/other"))
        BrowserPrivacy.clearSessionState()
        assertEquals("https://example.com/other", BrowserPrivacy.maybeUpgradeUrlToHttps("http://example.com/other"))
    }

    @Test
    fun addsDoNotTrackHeadersUnlessDisabledOrGoogleSignIn() {
        assertTrue(BrowserPrivacy.extraHeadersForNavigation("https://example.org").isEmpty())

        BrowserPrivacy.setDoNotTrackEnabled(null, true)
        assertEquals(
            mapOf("DNT" to "1", "Sec-GPC" to "1"),
            BrowserPrivacy.extraHeadersForNavigation("https://example.org/article")
        )
        assertTrue(
            BrowserPrivacy.extraHeadersForNavigation("https://accounts.google.com/ServiceLogin").isEmpty()
        )
    }
}
