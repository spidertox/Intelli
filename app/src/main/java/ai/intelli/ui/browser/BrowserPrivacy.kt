package ai.intelli.ui.browser

import android.content.Context
import android.webkit.WebResourceResponse
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import ai.intelli.data.remote.core.LocalDirectProxySelector
import java.io.ByteArrayInputStream
import java.util.concurrent.ConcurrentHashMap

/**
 * Browser privacy and network hardening settings and request filters:
 * - Third-party ad and tracker domain blocker (IO-thread safe, zero WebView/Compose state access)
 * - HTTPS-First main-frame upgrade with automatic per-session HTTP fallback on load/TLS errors
 * - Opt-in Do Not Track (`DNT` + `Sec-GPC`) headers
 */
object BrowserPrivacy {
    private const val PREFS_NAME = "intelli_browser_privacy"
    private const val KEY_AD_BLOCK = "block_ads_and_trackers"
    private const val KEY_HTTPS_FIRST = "https_first"
    private const val KEY_DO_NOT_TRACK = "do_not_track"

    @Volatile
    private var initialized = false

    @Volatile
    private var blockAdsEnabled = true

    @Volatile
    private var httpsFirstEnabled = true

    @Volatile
    private var doNotTrackEnabled = false

    var isAdBlockEnabled by mutableStateOf(true)
        private set

    var isHttpsFirstEnabled by mutableStateOf(true)
        private set

    var isDoNotTrackEnabled by mutableStateOf(false)
        private set

    /** Hosts where an HTTPS-First upgrade failed during this app session and fell back to HTTP. */
    private val httpFallbackHosts = ConcurrentHashMap.newKeySet<String>()

    /** Second-level labels common under 2-letter ccTLDs (e.g. `example.co.uk`). */
    private val MULTI_LABEL_PUBLIC_SUFFIX_PREFIXES = setOf(
        "ac", "co", "com", "edu", "gov", "mil", "net", "org"
    )

    /** Curated third-party ad networks, tracking pixels, and behavioral analytics domains. */
    private val TRACKER_DOMAINS = setOf(
        "33across.com",
        "adcolony.com",
        "adform.net",
        "adjust.com",
        "adnxs.com",
        "adroll.com",
        "ads-twitter.com",
        "ads.linkedin.com",
        "ads.pinterest.com",
        "ads.tiktok.com",
        "ads.yahoo.com",
        "ads.youtube.com",
        "adsafeprotected.com",
        "adservice.google.com",
        "adsterra.com",
        "advertising.com",
        "amazon-adsystem.com",
        "amplitude.com",
        "an.facebook.com",
        "an.yandex.ru",
        "analytics.tiktok.com",
        "analytics.twitter.com",
        "applovin.com",
        "appsflyer.com",
        "bat.bing.com",
        "bidswitch.net",
        "bluekai.com",
        "branch.io",
        "casalemedia.com",
        "chartbeat.com",
        "chartboost.com",
        "clarity.ms",
        "comscore.com",
        "crazyegg.com",
        "criteo.com",
        "criteo.net",
        "ct.pinterest.com",
        "demdex.net",
        "doubleclick.net",
        "doubleverify.com",
        "exelator.com",
        "fullstory.com",
        "fyber.com",
        "google-analytics.com",
        "googleadservices.com",
        "googlesyndication.com",
        "googletagmanager.com",
        "googletagservices.com",
        "heapanalytics.com",
        "hotjar.com",
        "indexexchange.com",
        "inmobi.com",
        "ironsrc.com",
        "kochava.com",
        "krxd.net",
        "liveramp.com",
        "mc.yandex.ru",
        "media.net",
        "mgid.com",
        "mixpanel.com",
        "moatads.com",
        "mopub.com",
        "mouseflow.com",
        "omtrdc.net",
        "openx.net",
        "outbrain.com",
        "pagead2.googlesyndication.com",
        "pixel.facebook.com",
        "popads.net",
        "popcash.net",
        "propellerads.com",
        "pubmatic.com",
        "px.ads.linkedin.com",
        "quantserve.com",
        "revcontent.com",
        "rlcdn.com",
        "rubiconproject.com",
        "scorecardresearch.com",
        "segment.com",
        "segment.io",
        "sharethrough.com",
        "singular.net",
        "smaato.net",
        "smartadserver.com",
        "snap.licdn.com",
        "startappservice.com",
        "taboola.com",
        "tapad.com",
        "teads.tv",
        "triplelift.com",
        "unityads.unity3d.com",
        "vungle.com",
        "yieldmo.com",
        "zemanta.com"
    )

    fun init(context: Context) {
        if (initialized) return
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val ads = prefs.getBoolean(KEY_AD_BLOCK, true)
        val httpsFirst = prefs.getBoolean(KEY_HTTPS_FIRST, true)
        val dnt = prefs.getBoolean(KEY_DO_NOT_TRACK, false)
        blockAdsEnabled = ads
        isAdBlockEnabled = ads
        httpsFirstEnabled = httpsFirst
        isHttpsFirstEnabled = httpsFirst
        doNotTrackEnabled = dnt
        isDoNotTrackEnabled = dnt
        initialized = true
    }

    fun setAdBlockEnabled(context: Context?, enabled: Boolean) {
        blockAdsEnabled = enabled
        isAdBlockEnabled = enabled
        context?.applicationContext?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            ?.edit()?.putBoolean(KEY_AD_BLOCK, enabled)?.apply()
    }

    fun setHttpsFirstEnabled(context: Context?, enabled: Boolean) {
        httpsFirstEnabled = enabled
        isHttpsFirstEnabled = enabled
        context?.applicationContext?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            ?.edit()?.putBoolean(KEY_HTTPS_FIRST, enabled)?.apply()
    }

    fun setDoNotTrackEnabled(context: Context?, enabled: Boolean) {
        doNotTrackEnabled = enabled
        isDoNotTrackEnabled = enabled
        context?.applicationContext?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            ?.edit()?.putBoolean(KEY_DO_NOT_TRACK, enabled)?.apply()
    }

    /** Clears per-session HTTP fallback exclusions (called on "Clear all browsing data"). */
    fun clearSessionState() {
        httpFallbackHosts.clear()
    }

    /**
     * Returns true when [requestUrl] is a third-party ad/tracker subresource that should be blocked.
     * Safe to invoke from Chromium's IO thread; never touches WebView methods or Compose snapshots.
     */
    fun shouldBlockRequest(requestUrl: String?, pageUrl: String?, isMainFrame: Boolean): Boolean {
        if (!blockAdsEnabled || isMainFrame || requestUrl.isNullOrBlank()) return false
        val scheme = parseScheme(requestUrl) ?: return false
        if (scheme != "http" && scheme != "https" && scheme != "ws" && scheme != "wss") return false

        val reqHost = parseHost(requestUrl) ?: return false
        if (LocalDirectProxySelector.isLocalAddress(reqHost)) return false
        if (BrowserIdentity.isGoogleSignInUrl(pageUrl) || BrowserIdentity.isGoogleSignInUrl(requestUrl)) return false

        val pageHost = parseHost(pageUrl)
        if (pageHost != null && isSameSite(reqHost, pageHost)) return false

        return matchesTrackerDomain(reqHost)
    }

    /** Allocates a lightweight empty response returned when a tracker request is blocked. */
    fun emptyBlockedResponse(): WebResourceResponse =
        WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))

    /**
     * Upgrades a main-frame `http://` URL to `https://` when HTTPS-First is enabled, unless the target
     * host is local, an IP literal, specifies a non-standard port, or already fell back to HTTP.
     * Returns the upgraded URL, or null when no upgrade should be attempted.
     */
    fun maybeUpgradeUrlToHttps(url: String?): String? {
        if (!httpsFirstEnabled || url.isNullOrBlank()) return null
        val trimmed = url.trim()
        if (!trimmed.startsWith("http://", ignoreCase = true)) return null
        val parsed = parseAuthority(trimmed) ?: return null
        val host = parsed.host
        if (host.isBlank()) return null
        if (parsed.port != null && parsed.port != 80) return null
        if (isIpLiteral(host) || LocalDirectProxySelector.isLocalAddress(host)) return null
        if (host in httpFallbackHosts) return null

        val afterScheme = trimmed.substring(7)
        val remainderIdx = afterScheme.indexOfAny(charArrayOf('/', '?', '#'))
        val authority = if (remainderIdx >= 0) afterScheme.substring(0, remainderIdx) else afterScheme
        val rest = if (remainderIdx >= 0) afterScheme.substring(remainderIdx) else ""
        // Strip an explicit :80 so the upgraded HTTPS request uses standard port 443.
        val cleanAuthority = if (authority.endsWith(":80")) authority.dropLast(3) else authority
        return "https://$cleanAuthority$rest"
    }

    /** Records [url]'s host as HTTP-only for the current session after an HTTPS-First load fails. */
    fun markHttpFallbackHost(url: String?) {
        val host = parseHost(url) ?: return
        httpFallbackHosts.add(host)
    }

    /** Returns `DNT`/`Sec-GPC` headers when enabled, except on Google Sign-In pages. */
    fun extraHeadersForNavigation(url: String?): Map<String, String> {
        if (!doNotTrackEnabled || BrowserIdentity.isGoogleSignInUrl(url)) return emptyMap()
        return mapOf("DNT" to "1", "Sec-GPC" to "1")
    }

    internal fun matchesTrackerDomain(host: String): Boolean {
        var candidate = host.trim().lowercase().removeSuffix(".")
        while (candidate.isNotEmpty()) {
            if (candidate in TRACKER_DOMAINS) return true
            val dot = candidate.indexOf('.')
            if (dot < 0) break
            candidate = candidate.substring(dot + 1)
        }
        return false
    }

    internal fun isSameSite(hostA: String, hostB: String): Boolean {
        val a = hostA.trim().lowercase().removeSuffix(".")
        val b = hostB.trim().lowercase().removeSuffix(".")
        if (a.isEmpty() || b.isEmpty()) return false
        if (a == b) return true
        if (isIpLiteral(a) || isIpLiteral(b)) return false
        return registrableSite(a) == registrableSite(b)
    }

    internal fun registrableSite(host: String): String {
        val parts = host.split('.').filter { it.isNotEmpty() }
        if (parts.size <= 2) return parts.joinToString(".")
        val last = parts.last()
        val secondLast = parts[parts.size - 2]
        val takeLabels = if (last.length == 2 && secondLast in MULTI_LABEL_PUBLIC_SUFFIX_PREFIXES && parts.size >= 3) 3 else 2
        return parts.takeLast(takeLabels).joinToString(".")
    }

    internal fun parseScheme(url: String?): String? {
        if (url.isNullOrBlank()) return null
        val trimmed = url.trim()
        val colon = trimmed.indexOf(':')
        if (colon <= 0) return null
        val scheme = trimmed.substring(0, colon)
        if (!scheme.all { it.isLetterOrDigit() || it == '+' || it == '-' || it == '.' }) return null
        return scheme.lowercase()
    }

    internal fun parseHost(url: String?): String? = parseAuthority(url)?.host

    private data class ParsedAuthority(val host: String, val port: Int?)

    private fun parseAuthority(url: String?): ParsedAuthority? {
        if (url.isNullOrBlank()) return null
        val trimmed = url.trim()
        val schemeSep = trimmed.indexOf("://")
        if (schemeSep <= 0) return null
        val afterScheme = trimmed.substring(schemeSep + 3)
        val endIdx = afterScheme.indexOfAny(charArrayOf('/', '?', '#'))
        val rawAuthority = (if (endIdx >= 0) afterScheme.substring(0, endIdx) else afterScheme)
            .substringAfterLast('@')
            .trim()
        if (rawAuthority.isEmpty()) return null

        return if (rawAuthority.startsWith("[")) {
            val closeBracket = rawAuthority.indexOf(']')
            if (closeBracket <= 1) return null
            val host = rawAuthority.substring(1, closeBracket).lowercase().removeSuffix(".")
            val portStr = rawAuthority.substring(closeBracket + 1).removePrefix(":")
            val port = portStr.toIntOrNull()?.takeIf { portStr.isNotEmpty() }
            ParsedAuthority(host, port)
        } else {
            val lastColon = rawAuthority.lastIndexOf(':')
            if (lastColon > 0) {
                val maybePort = rawAuthority.substring(lastColon + 1).toIntOrNull()
                if (maybePort != null) {
                    ParsedAuthority(rawAuthority.substring(0, lastColon).lowercase().removeSuffix("."), maybePort)
                } else {
                    ParsedAuthority(rawAuthority.lowercase().removeSuffix("."), null)
                }
            } else {
                ParsedAuthority(rawAuthority.lowercase().removeSuffix("."), null)
            }
        }
    }

    private fun isIpLiteral(host: String): Boolean {
        val h = host.trim().lowercase().removePrefix("[").removeSuffix("]")
        if (h.isEmpty()) return false
        if (':' in h) return true
        val parts = h.split('.')
        return parts.size == 4 && parts.all { part ->
            part.toIntOrNull()?.let { it in 0..255 } == true
        }
    }
}
