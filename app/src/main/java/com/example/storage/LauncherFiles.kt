package com.example.storage

import android.content.Context
import android.net.Uri
import android.os.StatFs
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

class LauncherFiles(private val context: Context) {

    val rootDir: File by lazy {
        File(context.filesDir, "gopal_minecraft").apply { mkdirs() }
    }
    val versionsDir: File get() = File(rootDir, "versions").apply { mkdirs() }
    val librariesDir: File get() = File(rootDir, "libraries").apply { mkdirs() }
    val assetsDir: File get() = File(rootDir, "assets").apply { mkdirs() }
    val assetIndexesDir: File get() = File(assetsDir, "indexes").apply { mkdirs() }
    val assetObjectsDir: File get() = File(assetsDir, "objects").apply { mkdirs() }
    val nativesDir: File get() = File(rootDir, "natives").apply { mkdirs() }
    val loggingDir: File get() = File(assetsDir, "log_configs").apply { mkdirs() }
    val modsDir: File get() = File(rootDir, "mods").apply { mkdirs() }
    val modpacksDir: File get() = File(rootDir, "modpacks").apply { mkdirs() }
    val resourcePacksDir: File get() = File(rootDir, "resourcepacks").apply { mkdirs() }
    val shaderPacksDir: File get() = File(rootDir, "shaderpacks").apply { mkdirs() }
    val savesDir: File get() = File(rootDir, "saves").apply { mkdirs() }
    val backupsDir: File get() = File(rootDir, "backups").apply { mkdirs() }
    val runtimesDir: File get() = File(rootDir, "runtimes").apply { mkdirs() } // legacy path for migration
    /**
     * Dedicated persistent application-private directory for Android Java Runtimes.
     * Kept separate from cacheDir (never evicted by OS) and from gopal_minecraft/ (preserves worlds/configs).
     */
    val javaRuntimesDir: File by lazy {
        File(context.filesDir, "java-runtimes").apply { mkdirs() }
    }
    val logsDir: File get() = File(rootDir, "logs").apply { mkdirs() }
    val cacheDir: File get() = context.cacheDir

    fun javaRuntimeDir(majorVersion: Int, abi: String): File =
        File(javaRuntimesDir, "java$majorVersion/$abi")

    fun versionDir(versionId: String): File = File(versionsDir, versionId)
    fun versionClientJar(versionId: String): File = File(versionDir(versionId), "$versionId.jar")
    fun versionJsonFile(versionId: String): File = File(versionDir(versionId), "$versionId.json")
    fun versionCompleteMarker(versionId: String): File = File(versionDir(versionId), "install_complete.json")
    fun versionNativesDir(versionId: String): File = File(nativesDir, versionId)

    fun assetIndexFile(assetIndexId: String): File = File(assetIndexesDir, "$assetIndexId.json")
    fun assetObjectFile(hash: String): File {
        val clean = hash.lowercase()
        return File(assetObjectsDir, "${clean.take(2)}/$clean")
    }

    fun getStorageTotalBytes(): Long {
        return runCatching {
            val stat = StatFs(context.filesDir.absolutePath)
            stat.totalBytes
        }.getOrDefault(0L)
    }

    fun getStorageFreeBytes(): Long {
        return runCatching {
            val stat = StatFs(context.filesDir.absolutePath)
            stat.availableBytes
        }.getOrDefault(0L)
    }

    fun directorySizeBytes(dir: File): Long {
        if (!dir.exists()) return 0L
        var total = 0L
        dir.walkTopDown().forEach { f ->
            if (f.isFile) total += f.length()
        }
        return total
    }

    suspend fun getCacheSizeBytes(): Long = withContext(Dispatchers.IO) {
        directorySizeBytes(cacheDir)
    }

    suspend fun clearCache(): Long = withContext(Dispatchers.IO) {
        val before = directorySizeBytes(cacheDir)
        cacheDir.listFiles()?.forEach { it.deleteRecursively() }
        val after = directorySizeBytes(cacheDir)
        (before - after).coerceAtLeast(0L)
    }

    /**
     * Checks if a downloaded file already exists on disk with matching size and SHA-1 hash.
     * Streaming computation keeps RAM footprint tiny (16 KB buffer) on 4GB RAM devices.
     */
    fun isFileValidSync(file: File, expectedSize: Long, expectedSha1: String): Boolean {
        if (!file.exists() || !file.isFile) return false
        val len = file.length()
        if (len <= 0L) return false
        if (expectedSize > 0L && len != expectedSize) return false
        if (expectedSha1.isBlank()) return true
        return runCatching { computeSha1Sync(file).equals(expectedSha1, ignoreCase = true) }.getOrDefault(false)
    }

    fun computeSha1Sync(file: File): String {
        val md = MessageDigest.getInstance("SHA-1")
        FileInputStream(file).use { fis ->
            val buf = ByteArray(16 * 1024)
            var read = fis.read(buf)
            while (read > 0) {
                md.update(buf, 0, read)
                read = fis.read(buf)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    suspend fun computeSha1(file: File): String = withContext(Dispatchers.IO) {
        computeSha1Sync(file)
    }

    fun computeSha256Sync(file: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { fis ->
            val buf = ByteArray(16 * 1024)
            var read = fis.read(buf)
            while (read > 0) {
                md.update(buf, 0, read)
                read = fis.read(buf)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    suspend fun computeSha256(file: File): String = withContext(Dispatchers.IO) {
        computeSha256Sync(file)
    }

    /**
     * Safely extracts native shared libraries (.so / .dll / .dylib) from a jar/zip with Zip Slip protection.
     */
    fun extractNativeJarSync(jarFile: File, destDir: File): Int {
        if (!jarFile.exists()) return 0
        destDir.mkdirs()
        val canonicalRoot = destDir.canonicalPath
        var extracted = 0
        runCatching {
            ZipInputStream(FileInputStream(jarFile)).use { zis ->
                var entry: ZipEntry? = zis.nextEntry
                while (entry != null) {
                    val name = entry.name
                    val isNative = !entry.isDirectory && !name.startsWith("META-INF/") && (
                        name.endsWith(".so", true) ||
                            name.contains(".so.") ||
                            name.endsWith(".dll", true) ||
                            name.endsWith(".dylib", true) ||
                            name.endsWith(".jnilib", true)
                        )
                    if (isNative) {
                        val fileName = name.substringAfterLast('/')
                        val outFile = File(destDir, fileName)
                        if (outFile.canonicalPath.startsWith(canonicalRoot + File.separator)) {
                            FileOutputStream(outFile).use { fos ->
                                zis.copyTo(fos, bufferSize = 16 * 1024)
                            }
                            extracted++
                        }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
        }
        return extracted
    }

    fun getDisplayName(uri: Uri): String {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) return c.getString(idx) ?: "imported_file"
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "imported_file"
    }

    suspend fun copyUriToDirectory(uri: Uri, targetDir: File, fallbackName: String): File =
        withContext(Dispatchers.IO) {
            targetDir.mkdirs()
            val rawName = getDisplayName(uri).ifBlank { fallbackName }
            val safeName = rawName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
            val dest = File(targetDir, safeName)
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(dest).use { output ->
                    input.copyTo(output, bufferSize = 16 * 1024)
                }
            } ?: error("Unable to open selected file stream.")
            dest
        }

    suspend fun importWorldZip(uri: Uri): Pair<String, File> = withContext(Dispatchers.IO) {
        val fileName = getDisplayName(uri).removeSuffix(".zip").ifBlank { "World_${System.currentTimeMillis()}" }
        val safeFolder = fileName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val destDir = File(savesDir, safeFolder)
        var counter = 1
        var finalDir = destDir
        while (finalDir.exists()) {
            finalDir = File(savesDir, "${safeFolder}_$counter")
            counter++
        }
        finalDir.mkdirs()
        val canonicalRoot = finalDir.canonicalPath
        context.contentResolver.openInputStream(uri)?.use { input ->
            ZipInputStream(input).use { zis ->
                var entry: ZipEntry? = zis.nextEntry
                while (entry != null) {
                    val outFile = File(finalDir, entry.name)
                    if (!outFile.canonicalPath.startsWith(canonicalRoot + File.separator) &&
                        outFile.canonicalPath != canonicalRoot
                    ) {
                        zis.closeEntry()
                        entry = zis.nextEntry
                        continue
                    }
                    if (entry.isDirectory) {
                        outFile.mkdirs()
                    } else {
                        outFile.parentFile?.mkdirs()
                        FileOutputStream(outFile).use { fos ->
                            zis.copyTo(fos, bufferSize = 16 * 1024)
                        }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
        } ?: error("Could not read world archive.")
        Pair(fileName, finalDir)
    }

    suspend fun backupDirectoryToZip(sourceDir: File, backupPrefix: String): File =
        withContext(Dispatchers.IO) {
            backupsDir.mkdirs()
            val safe = backupPrefix.replace(Regex("[^a-zA-Z0-9._-]"), "_")
            val zipFile = File(backupsDir, "${safe}_${System.currentTimeMillis()}.zip")
            ZipOutputStream(FileOutputStream(zipFile)).use { zos ->
                sourceDir.walkTopDown().filter { it.isFile }.forEach { file ->
                    val rel = file.relativeTo(sourceDir).path.replace('\\', '/')
                    zos.putNextEntry(ZipEntry(rel))
                    FileInputStream(file).use { it.copyTo(zos, bufferSize = 16 * 1024) }
                    zos.closeEntry()
                }
            }
            zipFile
        }

    suspend fun writeOptionsTxt(content: String): File = withContext(Dispatchers.IO) {
        val file = File(rootDir, "options.txt")
        file.writeText(content)
        file
    }

    suspend fun writeExportTextToUri(uri: Uri, content: String) = withContext(Dispatchers.IO) {
        context.contentResolver.openOutputStream(uri)?.use { out ->
            out.write(content.toByteArray(Charsets.UTF_8))
        } ?: error("Unable to open output stream for export.")
    }

    fun formatBytes(bytes: Long): String {
        if (bytes < 1024L) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024.0) return String.format("%.1f KB", kb)
        val mb = kb / 1024.0
        if (mb < 1024.0) return String.format("%.1f MB", mb)
        val gb = mb / 1024.0
        return String.format("%.2f GB", gb)
    }

    fun formatEta(seconds: Long): String {
        if (seconds < 0L) return "Calculating..."
        if (seconds < 60L) return "${seconds}s left"
        val mins = seconds / 60L
        val secs = seconds % 60L
        if (mins < 60L) return "${mins}m ${secs}s left"
        val hrs = mins / 60L
        return "${hrs}h ${mins % 60L}m left"
    }
}
