package com.example.downloads

import com.example.storage.DownloadEntity
import com.example.storage.LauncherDao
import com.example.storage.LauncherFiles
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

class DownloadEngine(
    private val okHttp: OkHttpClient,
    private val dao: LauncherDao,
    private val files: LauncherFiles,
    private val scope: CoroutineScope,
    private val onLog: (level: String, tag: String, message: String) -> Unit,
    private val onCategoryComplete: (category: String, file: File) -> Unit
) {
    private val activeJobs = ConcurrentHashMap<String, Job>()
    private val cancelledIds = ConcurrentHashMap.newKeySet<String>()

    /**
     * Recovers any downloads that were left in 'downloading' or 'queued' state when the app restarted.
     */
    fun recoverInterruptedDownloads() {
        scope.launch(Dispatchers.IO) {
            dao.getActiveDownloadsSync().forEach { d ->
                dao.upsertDownload(
                    d.copy(
                        status = "paused",
                        speedBytesPerSec = 0L,
                        etaSeconds = -1L,
                        errorMessage = "Paused after app restart — tap Resume to continue."
                    )
                )
            }
        }
    }

    fun enqueue(
        title: String,
        category: String,
        url: String,
        targetFile: File,
        expectedSha1: String = "",
        totalBytesHint: Long = 0L
    ): String {
        val id = UUID.randomUUID().toString()
        val entity = DownloadEntity(
            id = id,
            title = title,
            category = category,
            url = url,
            targetPath = targetFile.absolutePath,
            expectedSha1 = expectedSha1,
            totalBytes = totalBytesHint,
            downloadedBytes = 0L,
            speedBytesPerSec = 0L,
            status = "queued",
            errorMessage = null,
            createdAtMs = System.currentTimeMillis(),
            totalFiles = 1,
            completedFiles = 0,
            etaSeconds = -1L,
            stage = category
        )
        scope.launch(Dispatchers.IO) {
            dao.upsertDownload(entity)
            startDownload(entity)
        }
        return id
    }

    fun pause(id: String) {
        activeJobs.remove(id)?.cancel()
    }

    fun cancel(id: String) {
        cancelledIds.add(id)
        activeJobs.remove(id)?.cancel()
    }

    fun resumeOrRetry(entity: DownloadEntity) {
        if (activeJobs.containsKey(entity.id)) return
        cancelledIds.remove(entity.id)
        scope.launch(Dispatchers.IO) {
            startDownload(entity.copy(status = "queued", errorMessage = null))
        }
    }

    fun pauseAll() {
        val keys = activeJobs.keys.toList()
        keys.forEach { pause(it) }
    }

    fun clearFinished() {
        scope.launch(Dispatchers.IO) { dao.clearFinishedDownloads() }
    }

    fun remove(id: String) {
        cancel(id)
        scope.launch(Dispatchers.IO) { dao.deleteDownload(id) }
    }

    private suspend fun startDownload(initial: DownloadEntity) {
        val target = File(initial.targetPath)
        if (files.isFileValidSync(target, initial.totalBytes, initial.expectedSha1)) {
            dao.upsertDownload(
                initial.copy(
                    status = "completed",
                    totalBytes = target.length(),
                    downloadedBytes = target.length(),
                    speedBytesPerSec = 0L,
                    completedFiles = 1,
                    totalFiles = 1,
                    etaSeconds = 0L,
                    stage = "complete",
                    errorMessage = null
                )
            )
            onCategoryComplete(initial.category, target)
            return
        }

        val freeBytes = files.getStorageFreeBytes()
        if (initial.totalBytes > 0L && freeBytes < initial.totalBytes + (16L * 1024L * 1024L)) {
            dao.upsertDownload(
                initial.copy(
                    status = "failed",
                    speedBytesPerSec = 0L,
                    etaSeconds = -1L,
                    errorMessage = "Insufficient storage space (${files.formatBytes(freeBytes)} free)."
                )
            )
            onLog("ERROR", "Downloader", "Insufficient space for ${initial.title}")
            return
        }

        val job = scope.launch(Dispatchers.IO) {
            val partFile = File(target.parentFile, "${target.name}.part")
            target.parentFile?.mkdirs()
            var downloaded = if (partFile.exists()) partFile.length() else 0L
            try {
                val reqBuilder = Request.Builder()
                    .url(initial.url)
                    .header("User-Agent", "GOPAL-GAMES-Launcher/1.0.0")
                if (downloaded > 0L) {
                    reqBuilder.header("Range", "bytes=$downloaded-")
                }
                dao.upsertDownload(initial.copy(status = "downloading", downloadedBytes = downloaded, errorMessage = null))
                okHttp.newCall(reqBuilder.build()).execute().use { resp ->
                    if (!resp.isSuccessful && resp.code != 206) {
                        error("HTTP ${resp.code} ${resp.message}")
                    }
                    val append = resp.code == 206 && downloaded > 0L
                    if (!append) downloaded = 0L
                    val body = resp.body ?: error("Empty download stream")
                    val contentLen = body.contentLength()
                    val total = when {
                        contentLen > 0L && append -> downloaded + contentLen
                        contentLen > 0L -> contentLen
                        else -> initial.totalBytes
                    }

                    body.byteStream().use { input ->
                        FileOutputStream(partFile, append).use { out ->
                            val buffer = ByteArray(16 * 1024)
                            var lastReportMs = System.currentTimeMillis()
                            var bytesSinceReport = 0L
                            var read = input.read(buffer)
                            while (read != -1) {
                                out.write(buffer, 0, read)
                                downloaded += read
                                bytesSinceReport += read
                                val now = System.currentTimeMillis()
                                val dt = now - lastReportMs
                                if (dt >= 400L) {
                                    val speed = (bytesSinceReport * 1000L) / dt.coerceAtLeast(1L)
                                    val eta = if (speed > 1024L && total > downloaded) (total - downloaded) / speed else -1L
                                    dao.upsertDownload(
                                        initial.copy(
                                            status = "downloading",
                                            totalBytes = total,
                                            downloadedBytes = downloaded,
                                            speedBytesPerSec = speed,
                                            etaSeconds = eta
                                        )
                                    )
                                    lastReportMs = now
                                    bytesSinceReport = 0L
                                }
                                read = input.read(buffer)
                            }
                        }
                    }

                    if (initial.expectedSha1.isNotBlank()) {
                        val actualSha1 = files.computeSha1(partFile)
                        if (!actualSha1.equals(initial.expectedSha1, ignoreCase = true)) {
                            partFile.delete()
                            error("SHA-1 verification failed (corrupted download).")
                        }
                    }
                    if (target.exists()) target.delete()
                    if (!partFile.renameTo(target)) {
                        partFile.copyTo(target, overwrite = true)
                        partFile.delete()
                    }
                    dao.upsertDownload(
                        initial.copy(
                            status = "completed",
                            totalBytes = downloaded,
                            downloadedBytes = downloaded,
                            speedBytesPerSec = 0L,
                            completedFiles = 1,
                            totalFiles = 1,
                            etaSeconds = 0L,
                            stage = "complete",
                            errorMessage = null
                        )
                    )
                    onLog("INFO", "Downloader", "Completed ${initial.title} (${files.formatBytes(downloaded)})")
                    onCategoryComplete(initial.category, target)
                }
            } catch (e: CancellationException) {
                val wasCancelled = cancelledIds.remove(initial.id)
                if (wasCancelled) partFile.delete()
                dao.upsertDownload(
                    initial.copy(
                        status = if (wasCancelled) "cancelled" else "paused",
                        downloadedBytes = if (!wasCancelled && partFile.exists()) partFile.length() else 0L,
                        speedBytesPerSec = 0L,
                        etaSeconds = -1L
                    )
                )
            } catch (e: Exception) {
                dao.upsertDownload(
                    initial.copy(
                        status = "failed",
                        downloadedBytes = if (partFile.exists()) partFile.length() else downloaded,
                        speedBytesPerSec = 0L,
                        etaSeconds = -1L,
                        errorMessage = e.message ?: "Download failed"
                    )
                )
                onLog("ERROR", "Downloader", "Failed ${initial.title}: ${e.message}")
            } finally {
                activeJobs.remove(initial.id)
            }
        }
        activeJobs[initial.id] = job
    }
}
