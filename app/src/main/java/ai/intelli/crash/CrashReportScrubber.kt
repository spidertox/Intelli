package ai.intelli.crash

import android.content.Context

/**
 * Takes private details out of a crash report before it is shown and can leave the phone (a public GitHub issue, a
 * copy, a share): the app's folders, IP addresses, the hosts in URLs, e-mail and user@host names, and anything that
 * looks like a token or key. The stack trace (classes, methods, lines) stays as it is.
 */
object CrashReportScrubber {
    fun scrub(context: Context, report: String): String = scrub(context.packageName, report)

    internal fun scrub(packageName: String, report: String): String =
        TextScrubber.scrub(report, packageName)
}
