package ai.intelli.crash

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AnrDiagnosticsTest {

    @Test
    fun shortTraceReturnedUnchanged() {
        val sample = """
            ----- pid 20919 at 2026-12-11 14:02:18 -----
            "main" prio=5 tid=1 Runnable
              at android.webkit.WebView.<init>(WebView.java:400)
        """.trimIndent()
        assertEquals(sample, AnrDiagnostics.extractRelevantAnrTrace(sample, maxChars = 1000))
    }

    @Test
    fun prioritizesMainAndInterestingThreadsWhenTruncated() {
        val boringPool = (2..30).joinToString("\n\n") { idx ->
            """
            "pool-worker-$idx" prio=5 tid=$idx Native
              at sun.misc.Unsafe.park(Native Method)
              at java.util.concurrent.locks.LockSupport.park(LockSupport.java:190)
            """.trimIndent()
        }
        val trace = buildString {
            appendLine("----- pid 1234 at 2026-12-12 07:00:00 -----")
            appendLine("Cmd line: ai.intelli")
            appendLine()
            appendLine(boringPool)
            appendLine()
            appendLine(
                """
                "RenderThread" prio=5 tid=40 Blocked
                  at android.view.ThreadedRenderer.nSyncAndDrawFrame(Native Method)
                """.trimIndent()
            )
            appendLine()
            appendLine(
                """
                "main" prio=5 tid=1 Blocked
                  at android.webkit.WebViewChromiumFactoryProvider.initialize(WebViewChromiumFactoryProvider.java:100)
                """.trimIndent()
            )
        }

        val extracted = AnrDiagnostics.extractRelevantAnrTrace(trace, maxChars = 900)
        assertTrue(extracted.contains("----- pid 1234"))
        assertTrue(extracted.contains("\"main\" prio=5 tid=1"))
        assertTrue(extracted.contains("\"RenderThread\" prio=5 tid=40"))
        assertTrue(extracted.contains("… (truncated)"))
        assertFalse(extracted.contains("\"pool-worker-30\""))
    }

    @Test
    fun unstructuredLongTraceStillFitsBudget() {
        val hugeLine = "x".repeat(500)
        val extracted = AnrDiagnostics.extractRelevantAnrTrace(hugeLine, maxChars = 120)
        assertTrue(extracted.length <= 125)
        assertTrue(extracted.contains("… (truncated)"))
    }
}
