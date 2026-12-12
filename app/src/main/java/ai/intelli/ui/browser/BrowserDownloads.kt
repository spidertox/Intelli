package ai.intelli.ui.browser

import android.app.DownloadManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Base64
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.URLDecoder
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

/**
 * Pending browser download metadata surfaced from `WebView.setDownloadListener` before
 * prompting the user and delegating to [BrowserDownloads].
 */
data class BrowserDownloadRequest(
    val url: String,
    val userAgent: String,
    val contentDisposition: String,
    val mimeType: String,
    val contentLength: Long,
    val filename: String,
    val isDataUrl: Boolean
)

/**
 * Handles file downloads requested by WebView pages: filename derivation, Android DownloadManager
 * handoff for HTTP/HTTPS resources, and direct MediaStore/Downloads saving for `data:` URLs.
 */
object BrowserDownloads {
    private const val TAG = "BrowserDownloads"
    private const val SUBFOLDER = "Intelli AI"

    private val MIME_TO_EXTENSION = mapOf(
        "application/pdf" to "pdf",
        "application/zip" to "zip",
        "application/x-zip-compressed" to "zip",
        "application/gzip" to "gz",
        "application/x-tar" to "tar",
        "application/json" to "json",
        "application/vnd.android.package-archive" to "apk",
        "application/msword" to "doc",
        "application/vnd.openxmlformats-officedocument.wordprocessingml.document" to "docx",
        "application/vnd.ms-excel" to "xls",
        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet" to "xlsx",
        "text/plain" to "txt",
        "text/html" to "html",
        "text/csv" to "csv",
        "text/markdown" to "md",
        "image/png" to "png",
        "image/jpeg" to "jpg",
        "image/webp" to "webp",
        "image/gif" to "gif",
        "image/svg+xml" to "svg",
        "audio/mpeg" to "mp3",
        "audio/ogg" to "ogg",
        "video/mp4" to "mp4",
        "video/webm" to "webm"
    )

    fun createRequest(
        url: String,
        userAgent: String,
        contentDisposition: String?,
        mimeType: String?,
        contentLength: Long
    ): BrowserDownloadRequest {
        val cleanUrl = url.trim()
        val isDataUrl = cleanUrl.startsWith("data:", ignoreCase = true)
        val effectiveMime = if (isDataUrl && mimeType.isNullOrBlank()) {
            parseDataUrlHeader(cleanUrl)?.first.orEmpty()
        } else {
            mimeType.orEmpty().substringBefore(';').trim()
        }
        val filename = resolveFilename(cleanUrl, contentDisposition, effectiveMime)
        return BrowserDownloadRequest(
            url = cleanUrl,
            userAgent = userAgent,
            contentDisposition = contentDisposition.orEmpty(),
            mimeType = effectiveMime,
            contentLength = contentLength,
            filename = filename,
            isDataUrl = isDataUrl
        )
    }

    /** Executes [request], delegating HTTP(S) downloads to DownloadManager and saving `data:` payloads on IO. */
    suspend fun execute(
        context: Context,
        request: BrowserDownloadRequest,
        cookies: String? = null,
        referer: String? = null
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val lower = request.url.lowercase()
            when {
                lower.startsWith("http://") || lower.startsWith("https://") -> {
                    enqueueHttpDownload(context, request, cookies, referer)
                    request.filename
                }
                lower.startsWith("data:") -> {
                    saveDataUrl(context, request)
                    request.filename
                }
                lower.startsWith("blob:") -> {
                    throw IllegalStateException("In-memory blob downloads are not supported directly")
                }
                else -> {
                    throw IllegalArgumentException("Unsupported download scheme")
                }
            }
        }
    }

    /** Opens the system Downloads UI, returning false if no handler activity exists. */
    fun openSystemDownloads(context: Context): Boolean {
        val candidates = listOf(
            Intent(DownloadManager.ACTION_VIEW_DOWNLOADS),
            Intent(Intent.ACTION_VIEW).apply {
                type = "vnd.android.document/directory"
            }
        )
        for (intent in candidates) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (runCatching { context.startActivity(intent) }.isSuccess) {
                return true
            }
        }
        return false
    }

    internal fun resolveFilename(url: String, contentDisposition: String?, mimeType: String?): String {
        val fromDisposition = extractDispositionFilename(contentDisposition)
        val rawCandidate = when {
            !fromDisposition.isNullOrBlank() -> fromDisposition
            url.startsWith("data:", ignoreCase = true) -> "download"
            else -> extractUrlFilename(url)
        }
        val sanitized = sanitizeFilename(rawCandidate ?: "download")
        val normalizedMime = mimeType?.substringBefore(';')?.trim()?.lowercase().orEmpty()
        val ext = MIME_TO_EXTENSION[normalizedMime]
        if (ext != null && !sanitized.contains('.')) {
            return "$sanitized.$ext"
        }
        return if (sanitized == "download" && !sanitized.contains('.')) {
            "download.bin"
        } else {
            sanitized
        }
    }

    internal fun formatByteSize(bytes: Long): String {
        if (bytes <= 0L) return ""
        val units = arrayOf("B", "KB", "MB", "GB")
        var value = bytes.toDouble()
        var unitIndex = 0
        while (value >= 1024.0 && unitIndex < units.lastIndex) {
            value /= 1024.0
            unitIndex++
        }
        val formatted = if (unitIndex == 0) {
            value.toInt().toString()
        } else {
            DecimalFormat("#.#", DecimalFormatSymbols.getInstance(Locale.US)).format(value)
        }
        return "$formatted ${units[unitIndex]}"
    }

    private fun enqueueHttpDownload(
        context: Context,
        request: BrowserDownloadRequest,
        cookies: String?,
        referer: String?
    ) {
        val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        val dmReq = DownloadManager.Request(Uri.parse(request.url)).apply {
            setTitle(request.filename)
            setDescription(SUBFOLDER)
            if (request.mimeType.isNotBlank()) setMimeType(request.mimeType)
            if (request.userAgent.isNotBlank()) addRequestHeader("User-Agent", request.userAgent)
            if (!cookies.isNullOrBlank()) addRequestHeader("Cookie", cookies)
            if (!referer.isNullOrBlank()) addRequestHeader("Referer", referer)
            setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            try {
                setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, "$SUBFOLDER/${request.filename}")
            } catch (e: Exception) {
                Log.w(TAG, "Public Downloads destination unavailable, using app external dir", e)
                setDestinationInExternalFilesDir(context, Environment.DIRECTORY_DOWNLOADS, request.filename)
            }
        }
        dm.enqueue(dmReq)
    }

    private fun saveDataUrl(context: Context, request: BrowserDownloadRequest) {
        val headerAndBody = request.url.substring(5)
        val comma = headerAndBody.indexOf(',')
        if (comma < 0) throw IllegalArgumentException("Invalid data URL")
        val header = headerAndBody.substring(0, comma)
        val body = headerAndBody.substring(comma + 1)
        val isBase64 = header.split(';').any { it.trim().equals("base64", ignoreCase = true) }
        val bytes = if (isBase64) {
            Base64.decode(body, Base64.DEFAULT)
        } else {
            URLDecoder.decode(body, "UTF-8").toByteArray(Charsets.UTF_8)
        }
        val mime = request.mimeType.ifBlank {
            parseDataUrlHeader(request.url)?.first ?: "application/octet-stream"
        }
        writeBytesToDownloads(context, request.filename, mime, bytes)
    }

    private fun writeBytesToDownloads(context: Context, filename: String, mimeType: String, bytes: ByteArray) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, filename)
                put(MediaStore.Downloads.MIME_TYPE, mimeType)
                put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/$SUBFOLDER")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("MediaStore rejected download insert")
            try {
                resolver.openOutputStream(uri)?.use { out ->
                    out.write(bytes)
                    out.flush()
                } ?: throw IllegalStateException("Cannot open download output stream")
                values.clear()
                values.put(MediaStore.Downloads.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                return
            } catch (e: Throwable) {
                runCatching { resolver.delete(uri, null, null) }
                throw e
            }
        }

        val dir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir
        if (!dir.exists()) dir.mkdirs()
        File(dir, uniqueFileName(dir, filename)).writeBytes(bytes)
    }

    private fun uniqueFileName(dir: File, filename: String): String {
        if (!File(dir, filename).exists()) return filename
        val dot = filename.lastIndexOf('.')
        val stem = if (dot > 0) filename.substring(0, dot) else filename
        val ext = if (dot > 0) filename.substring(dot) else ""
        var idx = 1
        while (File(dir, "$stem ($idx)$ext").exists()) idx++
        return "$stem ($idx)$ext"
    }

    private fun parseDataUrlHeader(url: String): Pair<String, Boolean>? {
        if (!url.startsWith("data:", ignoreCase = true)) return null
        val comma = url.indexOf(',', 5)
        if (comma < 0) return null
        val meta = url.substring(5, comma)
        val parts = meta.split(';').map { it.trim() }.filter { it.isNotEmpty() }
        val isBase64 = parts.any { it.equals("base64", ignoreCase = true) }
        val mime = parts.firstOrNull { !it.equals("base64", ignoreCase = true) && '/' in it }.orEmpty()
        return mime to isBase64
    }

    private fun extractDispositionFilename(disposition: String?): String? {
        if (disposition.isNullOrBlank()) return null
        val utf8Match = Regex("""filename\*\s*=\s*(?:UTF-8''|utf-8'')([^;]+)""")
            .find(disposition)?.groupValues?.getOrNull(1)?.trim()?.trim('"')
        if (!utf8Match.isNullOrBlank()) {
            return runCatching { URLDecoder.decode(utf8Match, "UTF-8") }.getOrDefault(utf8Match)
        }
        val quotedMatch = Regex("filename\\s*=\\s*\"([^\"]+)\"", RegexOption.IGNORE_CASE)
            .find(disposition)?.groupValues?.getOrNull(1)?.trim()
        if (!quotedMatch.isNullOrBlank()) return quotedMatch
        val bareMatch = Regex("filename\\s*=\\s*([^;\\s\"]+)", RegexOption.IGNORE_CASE)
            .find(disposition)?.groupValues?.getOrNull(1)?.trim()
        return bareMatch?.takeIf { it.isNotBlank() }
    }

    private fun extractUrlFilename(url: String): String? {
        val schemeSep = url.indexOf("://")
        val pathStart = if (schemeSep >= 0) url.indexOf('/', schemeSep + 3) else url.indexOf('/')
        if (pathStart < 0) return null
        val rawPath = url.substring(pathStart)
            .substringBefore('?')
            .substringBefore('#')
        val segment = rawPath.substringAfterLast('/')
        if (segment.isBlank()) return null
        return runCatching { URLDecoder.decode(segment, "UTF-8") }.getOrDefault(segment)
    }

    private fun sanitizeFilename(raw: String): String {
        val base = raw.substringAfterLast('/').substringAfterLast('\\')
        val cleaned = base
            .replace(Regex("""[/\\:*?"<>|\u0000-\u001F]"""), "_")
            .trim()
            .trimStart('.')
        if (cleaned.isBlank() || cleaned == "." || cleaned == "..") return "download"
        return if (cleaned.length > 120) cleaned.take(120) else cleaned
    }
}
