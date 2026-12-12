package ai.intelli.ui.browser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BrowserDownloadsTest {

    @Test
    fun extractsContentDispositionFilenamePrefersUtf8AndSanitizes() {
        assertEquals(
            "release notes.pdf",
            BrowserDownloads.resolveFilename(
                url = "https://example.com/dl?id=42",
                contentDisposition = "attachment; filename=\"fallback.txt\"; filename*=UTF-8''release%20notes.pdf",
                mimeType = "application/pdf"
            )
        )
        assertEquals(
            "bar.zip",
            BrowserDownloads.resolveFilename(
                url = "https://example.com/dl",
                contentDisposition = "attachment; filename=\"../foo/bar.zip\"",
                mimeType = "application/zip"
            )
        )
    }

    @Test
    fun appendsExtensionFromMimeWhenMissingAndHandlesDataUrls() {
        assertEquals(
            "report.pdf",
            BrowserDownloads.resolveFilename(
                url = "https://example.com/files/report?token=abc",
                contentDisposition = null,
                mimeType = "application/pdf"
            )
        )

        val dataReq = BrowserDownloads.createRequest(
            url = "data:image/png;base64,iVBORw0KGgo=",
            userAgent = "UA",
            contentDisposition = null,
            mimeType = null,
            contentLength = -1L
        )
        assertTrue(dataReq.isDataUrl)
        assertEquals("image/png", dataReq.mimeType)
        assertEquals("download.png", dataReq.filename)

        val httpReq = BrowserDownloads.createRequest(
            url = "https://cdn.example.com/archive.tar.gz?download=1",
            userAgent = "UA",
            contentDisposition = null,
            mimeType = "application/gzip",
            contentLength = 2048L
        )
        assertFalse(httpReq.isDataUrl)
        assertEquals("archive.tar.gz", httpReq.filename)
    }

    @Test
    fun formatsByteSizesHumanReadably() {
        assertEquals("", BrowserDownloads.formatByteSize(-1L))
        assertEquals("", BrowserDownloads.formatByteSize(0L))
        assertEquals("512 B", BrowserDownloads.formatByteSize(512L))
        assertEquals("1.5 KB", BrowserDownloads.formatByteSize(1536L))
        assertEquals("2.5 MB", BrowserDownloads.formatByteSize(2_621_440L))
    }
}
