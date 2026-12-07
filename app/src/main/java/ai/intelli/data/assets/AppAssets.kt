package ai.intelli.data.assets

import android.content.Context
import android.os.Environment
import android.util.Log
import androidx.core.content.pm.PackageInfoCompat
import java.io.File
import java.io.FileNotFoundException
import java.io.InputStream
import java.util.TreeSet
import java.util.zip.ZipFile

/**
 * Pure JVM index over a standard APK expansion archive (`.obb` ZIP), matching Android `AssetManager`
 * path and directory-listing semantics.
 */
internal class ObbAssetIndex(entryNames: Iterable<String>) {
    val files: Set<String>
    private val childrenByDir: Map<String, List<String>>

    init {
        val fileSet = HashSet<String>()
        val childMap = HashMap<String, TreeSet<String>>()
        for (raw in entryNames) {
            if (raw.endsWith('/')) continue
            val norm = normalize(raw)
            if (norm.isEmpty()) continue
            fileSet.add(norm)
            val slash = norm.lastIndexOf('/')
            val parent = if (slash < 0) "" else norm.substring(0, slash)
            val name = if (slash < 0) norm else norm.substring(slash + 1)
            childMap.getOrPut(parent) { TreeSet() }.add(name)

            // Ensure intermediate directories appear as children of their ancestors even when the ZIP
            // omits explicit directory entries.
            var cur = parent
            while (cur.isNotEmpty()) {
                val pSlash = cur.lastIndexOf('/')
                val grand = if (pSlash < 0) "" else cur.substring(0, pSlash)
                val dirName = if (pSlash < 0) cur else cur.substring(pSlash + 1)
                val added = childMap.getOrPut(grand) { TreeSet() }.add(dirName)
                if (!added) break
                cur = grand
            }
        }
        files = fileSet
        childrenByDir = childMap.mapValues { (_, set) -> set.toList() }
    }

    fun hasFile(path: String): Boolean = normalize(path) in files

    /** Returns direct child names for a directory [path], or an empty list for leaf files / unknown paths. */
    fun list(path: String): List<String> {
        val norm = normalize(path)
        if (norm.isNotEmpty() && norm in files) return emptyList()
        return childrenByDir[norm].orEmpty()
    }

    companion object {
        fun normalize(path: String): String =
            path.trim().trim('/').replace(Regex("/+"), "/")

        fun mergeListings(apkEntries: Array<out String>?, obbIndex: ObbAssetIndex?, path: String): List<String> {
            val obbChildren = obbIndex?.list(path).orEmpty()
            val apkChildren = apkEntries.orEmpty()
            if (obbChildren.isEmpty() && apkChildren.isEmpty()) return emptyList()
            val merged = TreeSet<String>()
            apkChildren.forEach { if (it.isNotEmpty()) merged.add(it) }
            merged.addAll(obbChildren)
            return merged.toList()
        }
    }
}

/**
 * Unified asset reader for Intelli: tries the APK's bundled `assets/` first and falls back seamlessly
 * to the main expansion file (`main.<versionCode>.<packageName>.obb`) when assets were split into OBB
 * for app-store builds (e.g. Indus Appstore).
 */
object AppAssets {
    private const val TAG = "AppAssets"

    private data class MountedObb(
        val file: File,
        val length: Long,
        val lastModified: Long,
        val zip: ZipFile,
        val index: ObbAssetIndex
    )

    private val lock = Any()
    @Volatile
    private var mounted: MountedObb? = null

    private fun normalize(path: String): String = ObbAssetIndex.normalize(path)

    /** Resolves and caches the mounted OBB [ZipFile] and its [ObbAssetIndex], reloading if the file changed. */
    private fun mountObb(context: Context): MountedObb? {
        val candidate = locateObbFile(context) ?: return null
        val cur = mounted
        val len = candidate.length()
        val mtime = candidate.lastModified()
        if (cur != null && cur.file.absolutePath == candidate.absolutePath && cur.length == len && cur.lastModified == mtime) {
            return cur
        }
        synchronized(lock) {
            val again = mounted
            if (again != null && again.file.absolutePath == candidate.absolutePath && again.length == len && again.lastModified == mtime) {
                return again
            }
            return try {
                val zip = ZipFile(candidate)
                val names = ArrayList<String>(256)
                val entries = zip.entries()
                while (entries.hasMoreElements()) {
                    val e = entries.nextElement()
                    if (!e.isDirectory) names.add(e.name)
                }
                val fresh = MountedObb(candidate, len, mtime, zip, ObbAssetIndex(names))
                mounted = fresh
                Log.i(TAG, "Mounted OBB expansion archive: ${candidate.absolutePath} (${fresh.index.files.size} entries)")
                fresh
            } catch (e: Exception) {
                Log.w(TAG, "Failed to open OBB ${candidate.absolutePath}: ${e.message}")
                null
            }
        }
    }

    internal fun candidateObbDirs(context: Context): List<File> {
        val pkg = context.packageName
        val dirs = LinkedHashSet<File>()
        runCatching { context.obbDir }.getOrNull()?.let { dirs.add(it) }
        runCatching { context.obbDirs }.getOrNull()?.filterNotNull()?.forEach { dirs.add(it) }
        @Suppress("DEPRECATION")
        runCatching { File(Environment.getExternalStorageDirectory(), "Android/obb/$pkg") }.getOrNull()?.let { dirs.add(it) }
        dirs.add(File(context.filesDir, "obb"))
        @Suppress("DEPRECATION")
        runCatching {
            val downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            dirs.add(File(downloads, "Intelli-Indus"))
            dirs.add(downloads)
        }
        return dirs.toList()
    }

    internal fun locateObbFile(context: Context): File? {
        val pkg = context.packageName
        val versionCode = runCatching {
            PackageInfoCompat.getLongVersionCode(context.packageManager.getPackageInfo(pkg, 0))
        }.getOrNull()
        val expectedName = versionCode?.let { "main.$it.$pkg.obb" }

        val dirs = candidateObbDirs(context)
        if (expectedName != null) {
            for (dir in dirs) {
                val f = File(dir, expectedName)
                if (f.isFile && f.canRead() && f.length() > 0L) return f
            }
        }

        // Fallback: accept any readable `main.<vc>.<pkg>.obb` in candidate directories, picking highest versionCode.
        val regex = Regex("^main\\.(\\d+)\\.${Regex.escape(pkg)}\\.obb$")
        return dirs.asSequence()
            .filter { it.isDirectory }
            .flatMap { dir -> dir.listFiles()?.asSequence() ?: emptySequence() }
            .mapNotNull { file ->
                val match = regex.matchEntire(file.name) ?: return@mapNotNull null
                val vc = match.groupValues[1].toLongOrNull() ?: return@mapNotNull null
                if (file.isFile && file.canRead() && file.length() > 0L) vc to file else null
            }
            .sortedByDescending { it.first }
            .firstOrNull()?.second
    }

    /** Opens an asset stream from APK `assets/` or falls back to the mounted `.obb` file. */
    fun open(context: Context, path: String): InputStream {
        val norm = normalize(path)
        try {
            return context.assets.open(norm)
        } catch (_: FileNotFoundException) {
            // Fall through to mounted OBB expansion file.
        }
        val obb = mountObb(context)
        if (obb != null) {
            val entry = obb.zip.getEntry(norm)
            if (entry != null && !entry.isDirectory) {
                return obb.zip.getInputStream(entry)
            }
        }
        throw FileNotFoundException("Asset not found in APK or OBB: $norm")
    }

    fun readText(context: Context, path: String): String =
        open(context, path).bufferedReader().use { it.readText() }

    fun readBytes(context: Context, path: String): ByteArray =
        open(context, path).use { it.readBytes() }

    /** Returns direct child names under [path] across APK `assets/` and `.obb`, or empty for files/missing paths. */
    fun list(context: Context, path: String): List<String> {
        val norm = normalize(path)
        val apkChildren = runCatching { context.assets.list(norm) }.getOrNull()
        val obb = mountObb(context)
        return ObbAssetIndex.mergeListings(apkChildren, obb?.index, norm)
    }

    /** Returns true if [path] exists as a file in either APK `assets/` or the mounted `.obb`. */
    fun exists(context: Context, path: String): Boolean {
        val norm = normalize(path)
        if (norm.isEmpty()) return false
        val inApk = runCatching { context.assets.open(norm).use { true } }.getOrDefault(false)
        if (inApk) return true
        return mountObb(context)?.index?.hasFile(norm) == true
    }

    /** Recursively copies a file or folder from APK/OBB assets into [destination]. */
    fun copyTree(context: Context, path: String, destination: File, onlyIfChanged: Boolean = false) {
        val norm = normalize(path)
        val children = list(context, norm)
        if (children.isEmpty()) {
            if (onlyIfChanged) {
                val bytes = readBytes(context, norm)
                if (!destination.isFile || !destination.readBytes().contentEquals(bytes)) {
                    destination.parentFile?.mkdirs()
                    destination.writeBytes(bytes)
                }
            } else {
                destination.parentFile?.mkdirs()
                open(context, norm).use { input ->
                    destination.outputStream().use { input.copyTo(it) }
                }
            }
            return
        }
        destination.mkdirs()
        children.forEach { child ->
            val childPath = if (norm.isEmpty()) child else "$norm/$child"
            copyTree(context, childPath, File(destination, child), onlyIfChanged = onlyIfChanged)
        }
    }
}
