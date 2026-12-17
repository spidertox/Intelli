package ai.intelli.crash

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import androidx.annotation.RequiresApi
import ai.intelli.BuildConfig
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Saves the system trace from Android's [ApplicationExitInfo] when the previous run ended in an ANR
 * ("Application Not Responding"), so freezes can be diagnosed without root or ADB.
 */
object AnrDiagnostics {
    private const val MAX_RAW_READ_BYTES = 512 * 1024
    private const val MAX_TRACE_CHARS = 32_000

    fun anrFile(context: Context): File = File(context.filesDir, "crash/last_anr.txt")

    private fun markerFile(context: Context): File = File(context.filesDir, "crash/last_anr.id")

    /** Checks the latest ANR exit record on a background thread (Android 11+). Never throws. */
    fun captureLatestAnrAsync(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        val app = context.applicationContext ?: context
        Thread({
            runCatching { captureLatestAnr(app) }
        }, "intelli-anr-diag").apply { isDaemon = true }.start()
    }

    /** Returns the saved ANR report text, or null if none was captured yet. */
    fun readLastAnr(context: Context): String? = runCatching {
        anrFile(context).takeIf { it.isFile }?.readText()?.takeIf { it.isNotBlank() }
    }.getOrNull()

    @RequiresApi(Build.VERSION_CODES.R)
    private fun captureLatestAnr(context: Context) {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return
        val latest = am.getHistoricalProcessExitReasons(context.packageName, 0, 10)
            .firstOrNull { it.reason == ApplicationExitInfo.REASON_ANR } ?: return
        val key = "${latest.pid}:${latest.timestamp}"
        val marker = markerFile(context)
        if (marker.isFile && runCatching { marker.readText().trim() == key }.getOrDefault(false)) return

        val rawTrace = latest.traceInputStream?.use { stream ->
            val buf = ByteArray(MAX_RAW_READ_BYTES)
            var total = 0
            while (total < buf.size) {
                val n = stream.read(buf, total, buf.size - total)
                if (n <= 0) break
                total += n
            }
            String(buf, 0, total, Charsets.UTF_8)
        }.orEmpty()

        val timeText = SimpleDateFormat("yyyy-MM-dd HH:mm:ss Z", Locale.US).format(Date(latest.timestamp))
        val report = buildString {
            appendLine("Intelli ANR report")
            appendLine("Time: $timeText")
            appendLine("App: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) ${BuildConfig.APPLICATION_ID}")
            appendLine("Process: ${latest.processName} (pid ${latest.pid}, importance ${latest.importance})")
            appendLine("Android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
            appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL}")
            latest.description?.takeIf { it.isNotBlank() }?.let { appendLine("Reason: $it") }
            appendLine()
            val extracted = extractRelevantAnrTrace(rawTrace)
            append(if (extracted.isNotBlank()) extracted else "(System provided no ANR trace stream)")
        }

        val target = anrFile(context)
        target.parentFile?.mkdirs()
        target.writeText(report)
        marker.writeText(key)
        ai.intelli.telemetry.IntelliTelemetry.captureException(
            throwable = RuntimeException("ANR detected in ${latest.processName}"),
            properties = mapOf(
                "process" to latest.processName,
                "importance" to latest.importance,
                "reason" to (latest.description ?: "ANR")
            )
        )
    }

    /**
     * Pulls the header, the `"main"` thread stack, and blocked/waiting threads out of a Dalvik ANR dump
     * so the most important stacks always fit within [maxChars].
     */
    internal fun extractRelevantAnrTrace(rawTrace: String, maxChars: Int = MAX_TRACE_CHARS): String {
        val text = rawTrace.trim()
        if (text.isEmpty() || text.length <= maxChars) return text

        val lines = text.lines()
        val blocks = mutableListOf<List<String>>()
        val header = mutableListOf<String>()
        var current = mutableListOf<String>()
        var inThreads = false

        for (line in lines) {
            val startsThread = line.startsWith("\"") && (line.contains("prio=") || line.contains("tid="))
            if (startsThread) {
                if (inThreads) blocks += current else header += current
                current = mutableListOf(line)
                inThreads = true
            } else {
                current += line
            }
        }
        if (inThreads && current.isNotEmpty()) blocks += current else if (!inThreads) header += current

        val mainIdx = blocks.indexOfFirst { block ->
            val first = block.firstOrNull().orEmpty()
            first.startsWith("\"main\"") || first.contains(" tid=1 ")
        }
        val prioritized = buildList {
            if (mainIdx >= 0) add(blocks[mainIdx])
            blocks.forEachIndexed { idx, block ->
                if (idx == mainIdx) return@forEachIndexed
                val first = block.firstOrNull().orEmpty()
                val interesting = first.contains("Blocked", ignoreCase = true) ||
                    first.contains("Waiting", ignoreCase = true) ||
                    first.contains("RenderThread", ignoreCase = true) ||
                    first.contains("Chrome", ignoreCase = true)
                if (interesting) add(block)
            }
            blocks.forEachIndexed { idx, block ->
                if (idx != mainIdx && !contains(block)) add(block)
            }
        }

        val out = StringBuilder()
        header.take(40).forEach { line ->
            if (out.length + line.length + 1 < maxChars) out.appendLine(line)
        }
        if (header.isNotEmpty() && out.isNotEmpty()) out.appendLine()
        for (block in prioritized) {
            val joined = block.joinToString("\n")
            if (out.length + joined.length + 2 > maxChars) break
            out.append(joined).append("\n\n")
        }
        val result = out.toString().trimEnd()
        if (result.isEmpty()) {
            return text.take((maxChars - 16).coerceAtLeast(0)).trimEnd() + "\n… (truncated)"
        }
        return "$result\n\n… (truncated)"
    }
}
