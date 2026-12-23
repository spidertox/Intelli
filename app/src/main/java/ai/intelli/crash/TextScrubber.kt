package ai.intelli.crash

/**
 * Pure-Kotlin redaction utilities shared by [CrashReportScrubber] and PostHog's before-send filter:
 * strips app folders, storage prefixes, IPs, URL hosts, e-mail addresses, and secret/token strings.
 */
object TextScrubber {
    private val ipv4 = Regex("""\b(?:\d{1,3}\.){3}\d{1,3}\b""")
    private val ipv6 = Regex("""\b(?:[0-9a-fA-F]{1,4}:){3,7}[0-9a-fA-F]{1,4}\b""")
    private val urlHost = Regex("""\b([a-zA-Z][a-zA-Z0-9+.-]*://)(?:[^/\s@]+@)?[^/\s:"'?#]+""")
    private val urlUserinfo = Regex("""^([a-zA-Z][a-zA-Z0-9+.-]*://)[^/@\s]+@""")
    private val email = Regex("""\b[\w.+-]+@[\w-]+(?:\.[\w-]+)+\b""")
    private val quotedHost = Regex("""(?i)(\bhost\s+")([^"]+)(")""")
    private val keyValue = Regex("""(?i)\b(token|access_token|refresh_token|key|apikey|api_key|secret|password|passwd|pass|auth|sig|signature|code|session|cookie|csrf)(\s*[=:]\s*)([^\s&,;"']+)""")
    private val bearer = Regex("""(?i)\b(bearer|basic)\s+[A-Za-z0-9._~+/=-]{8,}""")
    private val longSecret = Regex("""\b[A-Za-z0-9_\-+/=]{32,}\b""")
    private val secretHeader = Regex("""x-ag[a-z0-9 ]{12}_9qx""", RegexOption.IGNORE_CASE)

    /** Strips credentials (`user:pass@`), `?query`, `#fragment`, and outer whitespace from a URL. */
    fun stripUrlSecrets(rawUrl: String): String =
        rawUrl.trim()
            .substringBefore('#')
            .substringBefore('?')
            .replace(urlUserinfo, "$1")

    /**
     * Strips URL secrets and additionally redacts private paths, IPs, emails, and long tokens
     * while preserving public hostnames for deep-link analytics.
     */
    fun scrubUrl(rawUrl: String, packageName: String? = null): String {
        var s = scrubPaths(stripUrlSecrets(rawUrl), packageName)
        s = s.replace(email, "<user@host>")
        s = s.replace(ipv4, "<ip>")
        s = s.replace(ipv6, "<ip>")
        s = s.replace(longSecret, "<hidden>")
        return s
    }

    /** Redacts local filesystem prefixes and IPs without mangling long Kotlin class/file names. */
    fun scrubPath(text: String, packageName: String? = null): String {
        var s = scrubPaths(text, packageName)
        s = s.replace(email, "<user@host>")
        s = s.replace(ipv4, "<ip>")
        s = s.replace(ipv6, "<ip>")
        return s
    }

    private fun scrubPaths(text: String, packageName: String?): String {
        var s = text
        val pkg = packageName?.takeIf { it.isNotBlank() }?.let(Regex::escape)
        if (pkg != null) {
            // the app's home first (the common case), then the rest of its data folder
            s = s.replace(Regex("""/data/(?:data|user/\d+)/$pkg/files/home"""), "~")
            s = s.replace(Regex("""/data/(?:data|user/\d+|user_de/\d+)/$pkg"""), "<app>")
        }
        return s.replace(Regex("""/storage/emulated/\d+"""), "/sdcard")
    }

    fun scrub(text: String, packageName: String? = null): String {
        var s = scrubPaths(text, packageName)
        s = s.replace(secretHeader, "<secret header>")
        s = s.replace(bearer) { "${it.groupValues[1]} <hidden>" }
        s = s.replace(keyValue) { "${it.groupValues[1]}${it.groupValues[2]}<hidden>" }
        s = s.replace(urlHost) { "${it.groupValues[1]}<host>" }
        s = s.replace(email, "<user@host>")
        s = s.replace(quotedHost) { "${it.groupValues[1]}<host>${it.groupValues[3]}" }
        s = s.replace(ipv4, "<ip>")
        s = s.replace(ipv6, "<ip>")
        s = s.replace(longSecret) { match ->
            if (match.value == ForegroundServiceCrash.EXCEPTION) match.value else "<hidden>"
        }
        return s
    }
}
