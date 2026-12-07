package ai.intelli.data.assets

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

/** Unit tests for [ObbAssetIndex] and stored `.obb` archive reading. */
class AppAssetsObbTest {

    @get:Rule
    val tmp = TemporaryFolder()

    @Test
    fun listsNestedDirectoriesAndLeafFilesLikeAssetManager() {
        val index = ObbAssetIndex(
            listOf(
                "glibc-min-arm64.tar.xz",
                "bin/agy_ide_bridge.xz",
                "bin/netcap.xz",
                "eruda/",
                "eruda/eruda.js",
                "extension-docs/README.md",
                "extension-docs/examples/hello-mcp/manifest.json",
                "extension-docs/examples/hello-mcp/worker.js"
            )
        )

        assertTrue(index.hasFile("glibc-min-arm64.tar.xz"))
        assertTrue(index.hasFile("/bin//netcap.xz"))
        assertFalse(index.hasFile("eruda"))
        assertFalse(index.hasFile("extension-docs/examples"))

        assertEquals(
            listOf("bin", "eruda", "extension-docs", "glibc-min-arm64.tar.xz"),
            index.list("")
        )
        assertEquals(listOf("agy_ide_bridge.xz", "netcap.xz"), index.list("bin"))
        assertEquals(listOf("README.md", "examples"), index.list("extension-docs/"))
        assertEquals(listOf("hello-mcp"), index.list("extension-docs/examples"))
        assertEquals(
            listOf("manifest.json", "worker.js"),
            index.list("extension-docs/examples/hello-mcp")
        )
        // Leaf files and missing paths must return empty lists so callers distinguish files vs dirs.
        assertEquals(emptyList<String>(), index.list("extension-docs/README.md"))
        assertEquals(emptyList<String>(), index.list("does-not-exist"))
    }

    @Test
    fun mergeListingsCombinesApkAndObbEntriesWithoutDuplicates() {
        val index = ObbAssetIndex(listOf("bin/agy_ide_bridge.xz", "bin/netcap.xz", "render/GUIDE.md"))
        assertEquals(
            listOf("agy_ide_bridge.xz", "am.apk", "git_clone", "netcap.xz"),
            ObbAssetIndex.mergeListings(arrayOf("am.apk", "git_clone", "netcap.xz"), index, "bin")
        )
        assertEquals(
            listOf("GUIDE.md"),
            ObbAssetIndex.mergeListings(null, index, "render")
        )
    }

    @Test
    fun readsEntriesFromStoredObbArchiveAccurately() {
        val obbFile = tmp.newFile("main.154.ai.intelli.obb")
        val payloads = linkedMapOf(
            "bin/netcap.xz" to byteArrayOf(0xFD.toByte(), 0x37, 0x7A, 0x58, 0x5A, 0x00, 1, 2, 3),
            "render/GUIDE.md" to "# Render Guide\nHello OBB\n".toByteArray(Charsets.UTF_8)
        )

        ZipOutputStream(obbFile.outputStream()).use { zip ->
            for ((name, bytes) in payloads) {
                val crc = CRC32().apply { update(bytes) }
                val entry = ZipEntry(name).apply {
                    method = ZipEntry.STORED
                    size = bytes.size.toLong()
                    compressedSize = bytes.size.toLong()
                    this.crc = crc.value
                }
                zip.putNextEntry(entry)
                zip.write(bytes)
                zip.closeEntry()
            }
        }

        ZipFile(obbFile).use { zip ->
            val names = zip.entries().asSequence().filter { !it.isDirectory }.map { it.name }.toList()
            val index = ObbAssetIndex(names)
            assertEquals(listOf("bin", "render"), index.list(""))
            for ((name, expected) in payloads) {
                val actual = zip.getInputStream(zip.getEntry(name)).use { it.readBytes() }
                assertArrayEquals(expected, actual)
            }
        }
    }
}
