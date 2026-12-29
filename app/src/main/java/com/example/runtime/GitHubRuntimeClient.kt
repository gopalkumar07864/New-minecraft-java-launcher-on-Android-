package com.example.runtime

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import kotlin.coroutines.coroutineContext

data class RemoteRuntimeAsset(
    val releaseTag: String,
    val releaseName: String,
    val publishedAt: String,
    val assetName: String,
    val downloadUrl: String,
    val sizeBytes: Long,
    val javaMajor: Int,
    val androidAbi: String,
    val sha256: String? = null,
    val checksumAssetUrl: String? = null,
    val isAndroidVerified: Boolean = true
)

data class RuntimeDownloadProgress(
    val downloadedBytes: Long,
    val totalBytes: Long,
    val speedBytesPerSec: Long,
    val etaSeconds: Long,
    val message: String
)

/**
 * Dynamic GitHub Releases API client for:
 * https://github.com/AngelAuraMC/angelauramc-openjdk-build/releases
 *
 * Rules:
 * - Never guesses filenames or hardcodes fake download URLs.
 * - Always reads actual `browser_download_url` metadata from GitHub Releases API.
 * - Verifies SHA-256 via GitHub asset `digest` field or companion `.sha256`/SHA256SUMS asset when present.
 * - Strictly excludes Windows/macOS/iOS/desktop Linux/source/debuginfo assets.
 */
class GitHubRuntimeClient(
    private val okHttp: OkHttpClient,
    private val apiBaseUrl: String = GITHUB_RELEASES_API_URL
) {

    @Volatile
    private var activeCall: okhttp3.Call? = null

    fun cancelActiveDownload() {
        runCatching { activeCall?.cancel() }
        activeCall = null
    }

    suspend fun fetchAvailableReleases(
        targetAbi: String
    ): Result<List<RemoteRuntimeAsset>> = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder()
                .url("$apiBaseUrl?per_page=30")
                .header("Accept", "application/vnd.github+json")
                .header("X-GitHub-Api-Version", "2022-11-28")
                .header("User-Agent", USER_AGENT)
                .build()

            okHttp.newCall(req).execute().use { resp ->
                if (resp.code == 403 || resp.code == 429) {
                    error("GitHub API rate limit reached (HTTP ${resp.code}). Please wait a minute and retry.")
                }
                if (resp.code == 404) {
                    error("Repository releases endpoint not found (HTTP 404): $apiBaseUrl")
                }
                if (!resp.isSuccessful) {
                    error("GitHub Releases API returned HTTP ${resp.code}.")
                }
                val body = resp.body?.string() ?: error("Empty response from GitHub Releases API.")
                val assets = parseReleasesJson(body, targetAbi)
                if (assets.isEmpty()) {
                    val totalReleases = runCatching { JSONArray(body).length() }.getOrDefault(0)
                    if (totalReleases == 0) {
                        error("No published releases found on AngelAuraMC/angelauramc-openjdk-build/releases yet (repository may publish CI workflow artifacts instead of GitHub Releases).")
                    }
                }
                assets
            }
        }
    }

    /**
     * Pure parser (fully unit-testable) that extracts genuine Android-compatible Java runtime assets
     * from the GitHub Releases API JSON response.
     */
    fun parseReleasesJson(
        releasesJson: String,
        targetAbi: String? = null
    ): List<RemoteRuntimeAsset> {
        val releases = JSONArray(releasesJson)
        val found = mutableListOf<RemoteRuntimeAsset>()

        for (i in 0 until releases.length()) {
            val rel = releases.optJSONObject(i) ?: continue
            if (rel.optBoolean("draft", false)) continue
            val tag = rel.optString("tag_name", "")
            val relName = rel.optString("name", tag).ifBlank { tag }
            val publishedAt = rel.optString("published_at", "").take(10)
            val assetsArr = rel.optJSONArray("assets") ?: continue

            // Index companion checksum files inside the same release
            val checksumUrls = mutableMapOf<String, String>()
            var sumsFileUrl: String? = null
            for (j in 0 until assetsArr.length()) {
                val a = assetsArr.optJSONObject(j) ?: continue
                val n = a.optString("name")
                val url = a.optString("browser_download_url")
                if (n.isBlank() || url.isBlank()) continue
                val ln = n.lowercase()
                when {
                    ln == "sha256sums" || ln == "sha256sums.txt" || ln.endsWith("checksums.txt") -> {
                        sumsFileUrl = url
                    }
                    ln.endsWith(".sha256") || ln.endsWith(".sha256sum") -> {
                        val base = n.substringBeforeLast('.')
                        checksumUrls[base.lowercase()] = url
                    }
                }
            }

            for (j in 0 until assetsArr.length()) {
                val a = assetsArr.optJSONObject(j) ?: continue
                val name = a.optString("name")
                val url = a.optString("browser_download_url")
                val size = a.optLong("size", 0L)
                if (name.isBlank() || url.isBlank() || !url.startsWith("https://")) continue
                if (!ArchiveExtractor.isSupportedArchiveName(name)) continue
                if (isExcludedAsset(name)) continue

                val abi = detectAndroidAbi(name, tag) ?: continue
                if (targetAbi != null && abi != targetAbi) continue

                val javaMajor = detectJavaMajor(name, tag) ?: continue

                val digestRaw = a.optString("digest", "").trim()
                val sha256FromDigest = if (digestRaw.startsWith("sha256:", ignoreCase = true)) {
                    digestRaw.substringAfter(':').trim().lowercase().takeIf { it.length == 64 }
                } else null

                val companionChecksumUrl = checksumUrls[name.lowercase()] ?: sumsFileUrl

                found += RemoteRuntimeAsset(
                    releaseTag = tag,
                    releaseName = relName,
                    publishedAt = publishedAt,
                    assetName = name,
                    downloadUrl = url,
                    sizeBytes = size,
                    javaMajor = javaMajor,
                    androidAbi = abi,
                    sha256 = sha256FromDigest,
                    checksumAssetUrl = companionChecksumUrl,
                    isAndroidVerified = true
                )
            }
        }

        // Deduplicate: keep newest release entry per (javaMajor, androidAbi)
        return found
            .groupBy { it.javaMajor to it.androidAbi }
            .values
            .map { candidates ->
                candidates.maxWithOrNull(
                    compareBy<RemoteRuntimeAsset> { it.publishedAt }
                        .thenBy { if (it.assetName.contains("jre", ignoreCase = true)) 1 else 0 }
                        .thenBy { if (it.sha256 != null || it.checksumAssetUrl != null) 1 else 0 }
                ) ?: candidates.first()
            }
            .sortedWith(compareBy({ it.javaMajor }, { it.androidAbi }))
    }

    private fun isExcludedAsset(fileName: String): Boolean {
        val ln = fileName.lowercase()
        val banned = listOf(
            "windows", "win32", "win64", "-win-", ".msi", ".exe",
            "darwin", "macos", "osx", "apple",
            "ios", "iphoneos", "iphonesimulator", "catalyst",
            "debuginfo", "debugsymbols", "dbgsym", "-src", "-sources", "javadoc",
            "sha256", "sha1", "md5", ".sig", ".asc", ".txt", ".json"
        )
        return banned.any { ln.contains(it) }
    }

    private fun detectAndroidAbi(assetName: String, tag: String): String? {
        val ln = assetName.lowercase()
        val ltag = tag.lowercase()
        val combined = "$ln $ltag"

        // Strictly require an Android/Pojav/Amethyst indicator to prevent desktop Linux JDKs
        val isAndroidTarget = combined.contains("android") ||
            combined.contains("pojav") ||
            combined.contains("amethyst") ||
            combined.contains("aarch64-linux-android") ||
            combined.contains("arm-linux-androideabi")
        if (!isAndroidTarget) return null

        return when {
            ln.contains("aarch64") || ln.contains("arm64") || ln.contains("arm64-v8a") -> "arm64-v8a"
            ln.contains("x86_64") || ln.contains("amd64") -> "x86_64"
            ln.contains("i386") || ln.contains("i686") || Regex("(^|[_.-])x86([_.-]|$)").containsMatchIn(ln) -> "x86"
            ln.contains("armeabi") || ln.contains("armv7") || ln.contains("arm32") ||
                ln.contains("aarch32") || Regex("(^|[_.-])arm([_.-]|$)").containsMatchIn(ln) -> "armeabi-v7a"
            else -> null
        }
    }

    private fun detectJavaMajor(assetName: String, tag: String): Int? {
        val patterns = listOf(
            Regex("(?:jre|jdk|java|openjdk)[_.-]?([0-9]{1,2})(?![0-9])", RegexOption.IGNORE_CASE),
            Regex("(?:^|[_.-])(8|11|17|21|25)(?:u[0-9]+|\\.[0-9]+|[_.-]|$)", RegexOption.IGNORE_CASE)
        )
        for (source in listOf(assetName, tag)) {
            for (re in patterns) {
                val m = re.find(source) ?: continue
                val n = m.groupValues[1].toIntOrNull() ?: continue
                if (n in setOf(8, 11, 17, 21, 25)) return n
            }
        }
        return null
    }

    suspend fun fetchExpectedSha256IfAvailable(asset: RemoteRuntimeAsset): String? =
        withContext(Dispatchers.IO) {
            if (!asset.sha256.isNullOrBlank()) return@withContext asset.sha256.lowercase()
            val url = asset.checksumAssetUrl ?: return@withContext null
            runCatching {
                val req = Request.Builder()
                    .url(url)
                    .header("User-Agent", USER_AGENT)
                    .build()
                okHttp.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use null
                    val text = resp.body?.string().orEmpty()
                    parseSha256FromChecksumText(text, asset.assetName)
                }
            }.getOrNull()
        }

    fun parseSha256FromChecksumText(text: String, assetFileName: String): String? {
        val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val hashRegex = Regex("^([a-fA-F0-9]{64})(?:\\s+\\*?(.+))?$")
        for (line in lines) {
            val m = hashRegex.find(line) ?: continue
            val hash = m.groupValues[1].lowercase()
            val fileRef = m.groupValues[2].trim()
            if (fileRef.isBlank() || fileRef.equals(assetFileName, ignoreCase = true) ||
                fileRef.endsWith("/$assetFileName", ignoreCase = true)
            ) {
                return hash
            }
        }
        return null
    }

    /**
     * Streams a runtime archive via HTTPS with HTTP Range resume, up to 3 automatic retries,
     * live speed/ETA reporting, clean cancellation, and SHA-256 verification.
     */
    suspend fun downloadAssetToFile(
        asset: RemoteRuntimeAsset,
        destFile: File,
        expectedSha256: String?,
        maxRetries: Int = 3,
        onProgress: (RuntimeDownloadProgress) -> Unit
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            destFile.parentFile?.mkdirs()
            val partFile = File(destFile.parentFile, "${destFile.name}.part")
            var attempt = 0
            var lastError: Throwable? = null
            var retriedFreshAfterResumeMismatch = false

            while (attempt < maxRetries) {
                attempt++
                var usedResumeThisAttempt = false
                try {
                    if (partFile.exists() && asset.sizeBytes > 0L && partFile.length() > asset.sizeBytes) {
                        // Discard oversized/corrupted partial file from an earlier aborted download
                        partFile.delete()
                    }
                    val resumeOffset = if (partFile.exists()) partFile.length() else 0L
                    val reqBuilder = Request.Builder()
                        .url(asset.downloadUrl)
                        .header("User-Agent", USER_AGENT)
                    if (resumeOffset > 0L) {
                        reqBuilder.header("Range", "bytes=$resumeOffset-")
                    }

                    val call = okHttp.newCall(reqBuilder.build())
                    activeCall = call
                    call.execute().use { resp ->
                        if (resp.code == 416 && resumeOffset > 0L) {
                            // Partial file already complete or stale offset -> reset and retry
                            partFile.delete()
                            error("Stale partial offset (HTTP 416); restarting download.")
                        }
                        if (!resp.isSuccessful) {
                            error("Download failed with HTTP ${resp.code} for ${asset.assetName}")
                        }

                        val isResumed = resp.code == 206 && resumeOffset > 0L
                        usedResumeThisAttempt = isResumed
                        val body = resp.body ?: error("Empty download stream for ${asset.assetName}")
                        val contentLen = body.contentLength()
                        val totalBytes = when {
                            isResumed && contentLen > 0L -> resumeOffset + contentLen
                            contentLen > 0L -> contentLen
                            asset.sizeBytes > 0L -> asset.sizeBytes
                            else -> -1L
                        }

                        var downloaded = if (isResumed) resumeOffset else 0L
                        val startMs = System.currentTimeMillis()
                        var lastEmitMs = 0L

                        FileOutputStream(partFile, isResumed).use { fos ->
                            body.byteStream().use { input ->
                                val buf = ByteArray(16 * 1024)
                                var read = input.read(buf)
                                while (read > 0) {
                                    if (!coroutineContext.isActive) {
                                        call.cancel()
                                        error("Download cancelled.")
                                    }
                                    fos.write(buf, 0, read)
                                    downloaded += read
                                    val now = System.currentTimeMillis()
                                    if (now - lastEmitMs >= 150L) {
                                        val elapsedSec = ((now - startMs) / 1000.0).coerceAtLeast(0.05)
                                        val sessionBytes = (downloaded - (if (isResumed) resumeOffset else 0L)).coerceAtLeast(0L)
                                        val speed = (sessionBytes / elapsedSec).toLong()
                                        val eta = if (totalBytes > 0L && speed > 0L) {
                                            ((totalBytes - downloaded).coerceAtLeast(0L) / speed)
                                        } else -1L
                                        onProgress(
                                            RuntimeDownloadProgress(
                                                downloadedBytes = downloaded,
                                                totalBytes = totalBytes,
                                                speedBytesPerSec = speed,
                                                etaSeconds = eta,
                                                message = "Downloading ${asset.assetName}..."
                                            )
                                        )
                                        lastEmitMs = now
                                    }
                                    read = input.read(buf)
                                }
                            }
                        }
                    }
                    activeCall = null

                    if (!partFile.exists() || partFile.length() <= 0L) {
                        error("Downloaded file is empty.")
                    }

                    onProgress(
                        RuntimeDownloadProgress(
                            downloadedBytes = partFile.length(),
                            totalBytes = partFile.length(),
                            speedBytesPerSec = 0L,
                            etaSeconds = 0L,
                            message = "Verifying SHA-256 checksum..."
                        )
                    )
                    val actualSha256 = computeSha256(partFile)
                    val cleanExpected = expectedSha256?.trim()?.lowercase().orEmpty()
                    if (cleanExpected.isNotBlank() && actualSha256 != cleanExpected) {
                        partFile.delete()
                        if (usedResumeThisAttempt && !retriedFreshAfterResumeMismatch) {
                            retriedFreshAfterResumeMismatch = true
                            attempt-- // Grant one clean fresh retry from byte 0
                            error("Resumed partial archive failed SHA-256 check; retrying fresh from byte 0.")
                        }
                        error("SHA-256 checksum mismatch for ${asset.assetName}: expected ${cleanExpected.take(12)}…, got ${actualSha256.take(12)}…")
                    }

                    if (destFile.exists()) destFile.delete()
                    if (!partFile.renameTo(destFile)) {
                        partFile.copyTo(destFile, overwrite = true)
                        partFile.delete()
                    }
                    return@runCatching actualSha256
                } catch (t: Throwable) {
                    activeCall = null
                    lastError = t
                    if (!coroutineContext.isActive || t.message?.contains("cancelled", true) == true) {
                        partFile.delete()
                        throw t
                    }
                    if (t.message?.contains("checksum mismatch", true) == true) {
                        throw t
                    }
                    if (attempt < maxRetries) {
                        delay(800L * attempt)
                    }
                }
            }
            throw (lastError ?: IllegalStateException("Download failed after $maxRetries attempts."))
        }
    }

    private fun computeSha256(file: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { fis ->
            val buf = ByteArray(16 * 1024)
            var n = fis.read(buf)
            while (n > 0) {
                md.update(buf, 0, n)
                n = fis.read(buf)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    companion object {
        const val REPO_SLUG = "AngelAuraMC/angelauramc-openjdk-build"
        const val RELEASES_PAGE_URL = "https://github.com/AngelAuraMC/angelauramc-openjdk-build/releases"
        const val GITHUB_RELEASES_API_URL = "https://api.github.com/repos/AngelAuraMC/angelauramc-openjdk-build/releases"
        const val USER_AGENT = "GOPAL-GAMES-Launcher/1.0.0 (Android)"
    }
}
