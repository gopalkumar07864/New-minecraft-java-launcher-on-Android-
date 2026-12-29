package com.example.runtime

import android.system.Os
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.gzip.GzipCompressorInputStream
import org.apache.commons.compress.compressors.xz.XZCompressorInputStream
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream

data class ArchiveExtractStats(
    val filesExtracted: Int,
    val totalBytesExtracted: Long
)

/**
 * Low-memory (16 KB streaming buffer) archive extractor supporting `.zip`, `.tar.xz`, `.txz`,
 * `.tar.gz`, `.tgz`, and `.tar` runtime bundles from GitHub Releases (e.g. angelauramc-openjdk-build).
 * Enforces strict path traversal protection (Zip Slip / Tar Slip) and safe symlink handling.
 */
object ArchiveExtractor {

    fun isSupportedArchiveName(fileName: String): Boolean {
        val lower = fileName.lowercase()
        return lower.endsWith(".zip") ||
            lower.endsWith(".tar.xz") ||
            lower.endsWith(".txz") ||
            lower.endsWith(".tar.gz") ||
            lower.endsWith(".tgz") ||
            lower.endsWith(".tar")
    }

    fun extractArchive(
        archiveFile: File,
        archiveFileNameHint: String = archiveFile.name,
        stagingDir: File,
        onProgress: ((Float, String) -> Unit)? = null
    ): ArchiveExtractStats {
        if (!archiveFile.exists() || archiveFile.length() == 0L) {
            error("Archive file missing or empty.")
        }
        val lower = archiveFileNameHint.lowercase()
        return when {
            lower.endsWith(".zip") -> extractZip(archiveFile, stagingDir, onProgress)
            lower.endsWith(".tar.xz") || lower.endsWith(".txz") -> {
                BufferedInputStream(FileInputStream(archiveFile), 16 * 1024).use { bis ->
                    XZCompressorInputStream(bis).use { xzis ->
                        extractTarStream(xzis, stagingDir, onProgress)
                    }
                }
            }
            lower.endsWith(".tar.gz") || lower.endsWith(".tgz") -> {
                BufferedInputStream(FileInputStream(archiveFile), 16 * 1024).use { bis ->
                    GzipCompressorInputStream(bis).use { gzis ->
                        extractTarStream(gzis, stagingDir, onProgress)
                    }
                }
            }
            lower.endsWith(".tar") -> {
                BufferedInputStream(FileInputStream(archiveFile), 16 * 1024).use { bis ->
                    extractTarStream(bis, stagingDir, onProgress)
                }
            }
            else -> {
                // Magic-byte fallback if temp filename stripped original extension
                val header = ByteArray(6)
                val read = FileInputStream(archiveFile).use { it.read(header) }
                when {
                    read >= 2 && header[0] == 0x50.toByte() && header[1] == 0x4B.toByte() ->
                        extractZip(archiveFile, stagingDir, onProgress)
                    read >= 6 &&
                        header[0] == 0xFD.toByte() &&
                        header[1] == '7'.code.toByte() &&
                        header[2] == 'z'.code.toByte() &&
                        header[3] == 'X'.code.toByte() &&
                        header[4] == 'Z'.code.toByte() -> {
                        BufferedInputStream(FileInputStream(archiveFile), 16 * 1024).use { bis ->
                            XZCompressorInputStream(bis).use { extractTarStream(it, stagingDir, onProgress) }
                        }
                    }
                    read >= 2 && header[0] == 0x1F.toByte() && header[1] == 0x8B.toByte() -> {
                        BufferedInputStream(FileInputStream(archiveFile), 16 * 1024).use { bis ->
                            GzipCompressorInputStream(bis).use { extractTarStream(it, stagingDir, onProgress) }
                        }
                    }
                    else -> error("Unsupported runtime archive format: $archiveFileNameHint")
                }
            }
        }
    }

    private fun extractZip(
        zipFile: File,
        stagingDir: File,
        onProgress: ((Float, String) -> Unit)?
    ): ArchiveExtractStats {
        stagingDir.mkdirs()
        val canonicalRoot = stagingDir.canonicalPath
        var filesCount = 0
        var totalBytes = 0L

        BufferedInputStream(FileInputStream(zipFile), 16 * 1024).use { bis ->
            ZipInputStream(bis).use { zis ->
                var entry: ZipEntry? = zis.nextEntry
                while (entry != null) {
                    val rawName = entry.name.replace('\\', '/').trimStart('/')
                    checkPathSafe(rawName)
                    val normalized = stripOptionalTopLevelDir(rawName)
                    if (normalized.isNotBlank()) {
                        val outFile = File(stagingDir, normalized)
                        ensureWithinRoot(outFile, canonicalRoot, rawName)
                        if (entry.isDirectory) {
                            outFile.mkdirs()
                        } else {
                            outFile.parentFile?.mkdirs()
                            FileOutputStream(outFile).use { fos ->
                                totalBytes += zis.copyTo(fos, bufferSize = 16 * 1024)
                            }
                            if (normalized.startsWith("bin/") || normalized.endsWith(".so") || normalized.contains(".so.")) {
                                runCatching { outFile.setExecutable(true, false) }
                            }
                            filesCount++
                            if (filesCount % 60 == 0) {
                                onProgress?.invoke(0.65f, "Extracted $filesCount runtime files...")
                            }
                        }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
        }
        if (filesCount == 0) error("Archive contained no extractable runtime files.")
        return ArchiveExtractStats(filesCount, totalBytes)
    }

    private fun extractTarStream(
        inputStream: java.io.InputStream,
        stagingDir: File,
        onProgress: ((Float, String) -> Unit)?
    ): ArchiveExtractStats {
        stagingDir.mkdirs()
        val canonicalRoot = stagingDir.canonicalPath
        var filesCount = 0
        var totalBytes = 0L

        TarArchiveInputStream(inputStream).use { tis ->
            var entry = tis.nextTarEntry
            while (entry != null) {
                val rawName = entry.name.replace('\\', '/').removePrefix("./").trimStart('/')
                checkPathSafe(rawName)
                val normalized = stripOptionalTopLevelDir(rawName)
                if (normalized.isNotBlank()) {
                    val outFile = File(stagingDir, normalized)
                    ensureWithinRoot(outFile, canonicalRoot, rawName)
                    when {
                        entry.isDirectory -> outFile.mkdirs()
                        entry.isSymbolicLink -> {
                            val linkTarget = entry.linkName
                            if (!linkTarget.isNullOrBlank() && !linkTarget.startsWith("/")) {
                                val resolved = File(outFile.parentFile ?: stagingDir, linkTarget)
                                val safeTarget = runCatching {
                                    resolved.canonicalPath.startsWith(canonicalRoot + File.separator) ||
                                        resolved.canonicalPath == canonicalRoot
                                }.getOrDefault(false)
                                if (safeTarget) {
                                    outFile.parentFile?.mkdirs()
                                    if (outFile.exists()) outFile.delete()
                                    runCatching { Os.symlink(linkTarget, outFile.absolutePath) }
                                }
                            }
                        }
                        entry.isFile -> {
                            outFile.parentFile?.mkdirs()
                            FileOutputStream(outFile).use { fos ->
                                totalBytes += tis.copyTo(fos, bufferSize = 16 * 1024)
                            }
                            val modeExec = (entry.mode and 0b001_001_001) != 0
                            if (modeExec || normalized.startsWith("bin/") || normalized.endsWith(".so") || normalized.contains(".so.")) {
                                runCatching { outFile.setExecutable(true, false) }
                            }
                            filesCount++
                            if (filesCount % 60 == 0) {
                                onProgress?.invoke(0.65f, "Extracted $filesCount runtime files...")
                            }
                        }
                    }
                }
                entry = tis.nextTarEntry
            }
        }
        if (filesCount == 0) error("Archive contained no extractable runtime files.")
        return ArchiveExtractStats(filesCount, totalBytes)
    }

    private fun checkPathSafe(rawName: String) {
        if (rawName.contains("../") || rawName == ".." || rawName.endsWith("/..")) {
            error("Blocked unsafe archive entry (path traversal detected): $rawName")
        }
    }

    private fun ensureWithinRoot(outFile: File, canonicalRoot: String, rawName: String) {
        if (!outFile.canonicalPath.startsWith(canonicalRoot + File.separator) &&
            outFile.canonicalPath != canonicalRoot
        ) {
            error("Blocked unsafe archive entry (path traversal detected): $rawName")
        }
    }

    private fun stripOptionalTopLevelDir(rawName: String): String {
        val parts = rawName.split('/').filter { it.isNotEmpty() }
        if (parts.isEmpty()) return ""
        val first = parts.first().lowercase()
        val shouldStrip = first.startsWith("jre") || first.startsWith("jdk") || first.startsWith("openjdk") || first == "runtime"
        return if (shouldStrip && parts.size > 1) {
            parts.drop(1).joinToString("/")
        } else {
            parts.joinToString("/")
        }
    }
}
