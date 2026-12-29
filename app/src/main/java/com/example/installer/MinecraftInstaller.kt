package com.example.installer

import com.example.core.DownloadArtifact
import com.example.core.LoaderType
import com.example.storage.DownloadEntity
import com.example.storage.LauncherDao
import com.example.storage.LauncherFiles
import com.example.versionmanager.MojangApiClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/**
 * Full, streaming Minecraft Java Edition version installer.
 * Downloads and SHA-1 verifies:
 *  1) Official version JSON metadata
 *  2) Optional Fabric/Quilt loader profile JSON + Maven libraries
 *  3) Minecraft client JAR
 *  4) Log4j logging config XML
 *  5) Every required library JAR
 *  6) Every OS-applicable native library JAR (safely extracted to natives/<id>/)
 *  7) Full asset index JSON + ALL referenced asset objects (sounds, textures, lang, icons)
 *
 * Writes `versions/<id>/install_complete.json` ONLY after every required artifact succeeds.
 */
class MinecraftInstaller(
    private val okHttp: OkHttpClient,
    private val mojangApi: MojangApiClient,
    private val dao: LauncherDao,
    private val files: LauncherFiles,
    private val scope: CoroutineScope,
    private val getMaxConcurrency: () -> Int,
    private val onLog: (level: String, tag: String, message: String) -> Unit,
    private val onVersionFinished: (versionId: String) -> Unit
) {
    private val activeJobs = ConcurrentHashMap<String, Job>()
    private val cancelledIds = ConcurrentHashMap.newKeySet<String>()

    fun enqueueFullInstall(
        versionId: String,
        versionManifestUrl: String,
        loader: LoaderType = LoaderType.VANILLA,
        loaderVersion: String = ""
    ): String {
        val taskId = "install_${versionId}_${loader.name}"
        if (activeJobs.containsKey(taskId)) return taskId
        cancelledIds.remove(taskId)

        val title = if (loader == LoaderType.VANILLA || loader == LoaderType.RELEASE || loader == LoaderType.SNAPSHOT) {
            "Minecraft $versionId (Full)"
        } else {
            "Minecraft $versionId + ${loader.displayName} $loaderVersion"
        }

        val initialEntity = DownloadEntity(
            id = taskId,
            title = title,
            category = "full_version",
            url = versionManifestUrl,
            targetPath = files.versionDir(versionId).absolutePath,
            expectedSha1 = "",
            totalBytes = 0L,
            downloadedBytes = 0L,
            speedBytesPerSec = 0L,
            status = "queued",
            errorMessage = null,
            createdAtMs = System.currentTimeMillis(),
            totalFiles = 0,
            completedFiles = 0,
            etaSeconds = -1L,
            stage = "metadata",
            versionId = versionId,
            loader = loader.name,
            loaderVersion = loaderVersion
        )

        val job = scope.launch(Dispatchers.IO) {
            executeInstall(initialEntity, versionId, versionManifestUrl, loader, loaderVersion)
        }
        activeJobs[taskId] = job
        return taskId
    }

    fun resumeInstall(entity: DownloadEntity) {
        val loader = runCatching { LoaderType.valueOf(entity.loader) }.getOrDefault(LoaderType.VANILLA)
        enqueueFullInstall(
            versionId = entity.versionId.ifBlank { entity.title.substringAfter("Minecraft ").substringBefore(" ") },
            versionManifestUrl = entity.url,
            loader = loader,
            loaderVersion = entity.loaderVersion
        )
    }

    fun pause(taskId: String) {
        activeJobs.remove(taskId)?.cancel()
    }

    fun cancel(taskId: String) {
        cancelledIds.add(taskId)
        activeJobs.remove(taskId)?.cancel()
    }

    fun pauseAll() {
        activeJobs.keys.toList().forEach { pause(it) }
    }

    private suspend fun executeInstall(
        initial: DownloadEntity,
        baseVersionId: String,
        versionUrl: String,
        loader: LoaderType,
        loaderVersion: String
    ) {
        val taskId = initial.id
        var currentEntity = initial.copy(status = "downloading", stage = "metadata", errorMessage = null)
        try {
            dao.upsertDownload(currentEntity)
            onLog("INFO", "Installer", "Fetching metadata for ${initial.title}...")

            // Step 1: Fetch official Mojang version JSON
            val rawVersionJson = mojangApi.fetchRawText(versionUrl).getOrThrow()

            // Step 2: Fetch optional Fabric / Quilt loader profile JSON
            val rawLoaderJson = when (loader) {
                LoaderType.FABRIC, LoaderType.QUILT -> {
                    val chosenLoaderVer = loaderVersion.ifBlank {
                        mojangApi.fetchLoaderVersions(loader, baseVersionId).getOrThrow().firstOrNull()
                            ?: error("No compatible ${loader.displayName} loader found for $baseVersionId.")
                    }
                    onLog("INFO", "Installer", "Fetching ${loader.displayName} $chosenLoaderVer profile JSON...")
                    mojangApi.fetchLoaderProfileJson(loader, baseVersionId, chosenLoaderVer).getOrThrow()
                }
                LoaderType.FORGE, LoaderType.NEOFORGE -> {
                    error("${loader.displayName} automated installer JAR execution requires the external JVM runtime. Install Vanilla $baseVersionId first, then run ${loader.displayName} installer JAR via Amethyst/Pojav runtime.")
                }
                else -> null
            }

            val plan = mojangApi.parseInstallPlan(
                baseVersionJson = rawVersionJson,
                loader = loader,
                loaderVersion = loaderVersion,
                loaderProfileJson = rawLoaderJson
            )

            // Save version JSON + optional loader JSON
            val vDir = files.versionDir(plan.versionId).apply { mkdirs() }
            files.versionJsonFile(plan.versionId).writeText(plan.rawVersionJson)
            if (plan.rawLoaderJson != null) {
                File(vDir, "${plan.versionId}.loader.json").writeText(plan.rawLoaderJson)
            }
            // Clear stale completion marker until ALL artifacts succeed
            files.versionCompleteMarker(plan.versionId).delete()

            // Step 3: Fetch & save Asset Index JSON
            currentEntity = currentEntity.copy(stage = "asset_index", versionId = plan.versionId)
            dao.upsertDownload(currentEntity)
            val assetIndexFile = files.assetIndexFile(plan.assetIndexId)
            val assetIndexJson = if (files.isFileValidSync(assetIndexFile, plan.assetIndexSize, plan.assetIndexSha1)) {
                assetIndexFile.readText()
            } else {
                val txt = mojangApi.fetchRawText(plan.assetIndexUrl).getOrThrow()
                assetIndexFile.parentFile?.mkdirs()
                assetIndexFile.writeText(txt)
                txt
            }
            val assetObjects = mojangApi.parseAssetObjects(assetIndexJson)

            // Step 4: Build FULL list of required artifacts (client + logging + loader libs + libs + natives + ALL assets)
            val allArtifacts = buildList {
                add(plan.clientArtifact)
                plan.loggingArtifact?.let(::add)
                addAll(plan.loaderLibraries)
                addAll(plan.libraries)
                addAll(plan.natives)
                addAll(assetObjects)
            }

            val totalBytes = allArtifacts.sumOf { it.sizeBytes.coerceAtLeast(0L) }
            val totalFiles = allArtifacts.size
            val freeBytes = files.getStorageFreeBytes()
            val safetyBuffer = 64L * 1024L * 1024L
            if (totalBytes > 0L && freeBytes < totalBytes + safetyBuffer) {
                error("Insufficient storage space. Need ~${files.formatBytes(totalBytes + safetyBuffer)}, only ${files.formatBytes(freeBytes)} free.")
            }

            onLog(
                "INFO",
                "Installer",
                "${plan.versionId}: ${allArtifacts.size} total files (${plan.libraries.size} libs, ${plan.natives.size} natives, ${plan.loaderLibraries.size} loader libs, ${assetObjects.size} assets, ~${files.formatBytes(totalBytes)})"
            )

            // Step 5: Concurrent streaming downloads with Semaphore limit
            val maxParallel = getMaxConcurrency().coerceIn(1, 8)
            val semaphore = Semaphore(maxParallel)
            val completedFiles = AtomicInteger(0)
            val receivedBytes = AtomicLong(0L)
            val failedList = ConcurrentHashMap.newKeySet<String>()
            val firstError = ConcurrentHashMap<String, String>()
            val lastReportMs = AtomicLong(System.currentTimeMillis())
            val windowStartBytes = AtomicLong(0L)
            val installStartMs = System.currentTimeMillis()
            val currentStage = ConcurrentHashMap<String, String>()

            currentEntity = currentEntity.copy(
                totalBytes = totalBytes,
                totalFiles = totalFiles,
                downloadedBytes = 0L,
                completedFiles = 0,
                stage = "client",
                versionId = plan.versionId
            )
            dao.upsertDownload(currentEntity)

            suspend fun reportProgress(force: Boolean = false, stageLabel: String? = null) {
                val now = System.currentTimeMillis()
                val prev = lastReportMs.get()
                if (!force && now - prev < 350L) return
                if (!force && !lastReportMs.compareAndSet(prev, now)) return
                if (force) lastReportMs.set(now)

                val doneBytes = receivedBytes.get()
                val dt = (now - prev).coerceAtLeast(1L)
                val deltaBytes = (doneBytes - windowStartBytes.getAndSet(doneBytes)).coerceAtLeast(0L)
                val instantSpeed = if (deltaBytes > 0L) (deltaBytes * 1000L) / dt else 0L
                val elapsedSec = ((now - installStartMs) / 1000.0).coerceAtLeast(0.5)
                val avgSpeed = (doneBytes / elapsedSec).toLong().coerceAtLeast(instantSpeed)
                val remaining = (totalBytes - doneBytes).coerceAtLeast(0L)
                val eta = if (avgSpeed > 1024L && totalBytes > 0L) remaining / avgSpeed else -1L

                dao.upsertDownload(
                    currentEntity.copy(
                        status = "downloading",
                        downloadedBytes = doneBytes,
                        totalBytes = totalBytes.coerceAtLeast(doneBytes),
                        speedBytesPerSec = if (instantSpeed > 0L) instantSpeed else avgSpeed,
                        completedFiles = completedFiles.get(),
                        totalFiles = totalFiles,
                        etaSeconds = eta,
                        stage = stageLabel ?: currentStage["current"] ?: "assets"
                    )
                )
            }

            // Download in ordered stages so user sees Client -> Libraries -> Loader -> Natives -> Assets cleanly
            val orderedStages = listOf(
                "client" to listOf(plan.clientArtifact),
                "logging" to listOfNotNull(plan.loggingArtifact),
                "loader" to plan.loaderLibraries,
                "libraries" to plan.libraries,
                "natives" to plan.natives,
                "assets" to assetObjects
            )

            for ((stageName, items) in orderedStages) {
                if (items.isEmpty()) continue
                currentStage["current"] = stageName
                reportProgress(force = true, stageLabel = stageName)
                coroutineScope {
                    items.map { artifact ->
                        async(Dispatchers.IO) {
                            semaphore.withPermit {
                                val target = File(files.rootDir, artifact.relativePath)
                                if (files.isFileValidSync(target, artifact.sizeBytes, artifact.sha1)) {
                                    // Preserve valid existing file — zero re-download!
                                    receivedBytes.addAndGet(target.length())
                                    completedFiles.incrementAndGet()
                                    if (artifact.isNative) {
                                        files.extractNativeJarSync(target, files.versionNativesDir(plan.versionId))
                                    }
                                    reportProgress(stageLabel = stageName)
                                    return@withPermit
                                }
                                try {
                                    downloadArtifactStreaming(
                                        artifact = artifact,
                                        target = target,
                                        onBytes = { chunk ->
                                            receivedBytes.addAndGet(chunk)
                                        }
                                    )
                                    if (artifact.isNative) {
                                        files.extractNativeJarSync(target, files.versionNativesDir(plan.versionId))
                                    }
                                    completedFiles.incrementAndGet()
                                    reportProgress(stageLabel = stageName)
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (e: Exception) {
                                    failedList.add(artifact.relativePath)
                                    firstError.putIfAbsent("msg", "${artifact.stage}/${target.name}: ${e.message}")
                                    onLog("WARN", "Installer", "Failed ${artifact.relativePath}: ${e.message}")
                                }
                            }
                        }
                    }.awaitAll()
                }
            }

            if (failedList.isNotEmpty()) {
                val msg = "${failedList.size} of $totalFiles files failed (${firstError["msg"] ?: "network error"}). Tap Retry to resume missing files."
                dao.upsertDownload(
                    currentEntity.copy(
                        status = "failed",
                        downloadedBytes = receivedBytes.get(),
                        totalBytes = totalBytes,
                        completedFiles = completedFiles.get(),
                        totalFiles = totalFiles,
                        speedBytesPerSec = 0L,
                        etaSeconds = -1L,
                        errorMessage = msg
                    )
                )
                onLog("ERROR", "Installer", msg)
                return
            }

            // Step 6: Write completion manifest ONLY when ALL required files succeeded & verified!
            currentStage["current"] = "verifying"
            reportProgress(force = true, stageLabel = "verifying")
            val classpathJson = JSONArray()
            plan.classpathEntries.forEach { classpathJson.put(it) }
            val gameArgsJson = JSONArray()
            plan.gameArguments.forEach { gameArgsJson.put(it) }

            val marker = JSONObject()
                .put("versionId", plan.versionId)
                .put("baseVersionId", plan.baseVersionId)
                .put("loader", plan.loader.name)
                .put("loaderVersion", plan.loaderVersion)
                .put("mainClass", plan.mainClass)
                .put("javaMajor", plan.javaMajor)
                .put("assetIndexId", plan.assetIndexId)
                .put("verifiedFiles", completedFiles.get())
                .put("totalFiles", totalFiles)
                .put("totalBytes", receivedBytes.get())
                .put("classpath", classpathJson)
                .put("gameArguments", gameArgsJson)
                .put("complete", true)
                .put("completedAtMs", System.currentTimeMillis())
            files.versionCompleteMarker(plan.versionId).writeText(marker.toString(2))

            dao.upsertDownload(
                currentEntity.copy(
                    status = "completed",
                    downloadedBytes = receivedBytes.get(),
                    totalBytes = receivedBytes.get(),
                    completedFiles = completedFiles.get(),
                    totalFiles = totalFiles,
                    speedBytesPerSec = 0L,
                    etaSeconds = 0L,
                    stage = "complete",
                    errorMessage = null
                )
            )
            onLog(
                "INFO",
                "Installer",
                "COMPLETE: ${plan.versionId} — ${completedFiles.get()}/$totalFiles verified files (${files.formatBytes(receivedBytes.get())})"
            )
            onVersionFinished(plan.versionId)
        } catch (e: CancellationException) {
            val isCancel = cancelledIds.remove(taskId)
            if (isCancel) {
                // Safe cleanup of incomplete .part files while preserving already-verified files
                cleanupPartFiles(files.versionsDir)
                cleanupPartFiles(files.librariesDir)
                cleanupPartFiles(files.assetObjectsDir)
            }
            dao.upsertDownload(
                currentEntity.copy(
                    status = if (isCancel) "cancelled" else "paused",
                    speedBytesPerSec = 0L,
                    etaSeconds = -1L,
                    errorMessage = if (isCancel) "Cancelled by user (verified files preserved)." else null
                )
            )
        } catch (e: Exception) {
            dao.upsertDownload(
                currentEntity.copy(
                    status = "failed",
                    speedBytesPerSec = 0L,
                    etaSeconds = -1L,
                    errorMessage = e.message ?: "Installation failed"
                )
            )
            onLog("ERROR", "Installer", "Install ${initial.title} failed: ${e.message}")
        } finally {
            activeJobs.remove(taskId)
        }
    }

    private fun downloadArtifactStreaming(
        artifact: DownloadArtifact,
        target: File,
        onBytes: (Long) -> Unit
    ) {
        target.parentFile?.mkdirs()
        val partFile = File(target.parentFile, "${target.name}.part")
        var lastErr: Exception? = null
        repeat(2) { attempt ->
            try {
                var existing = if (partFile.exists()) partFile.length() else 0L
                val reqBuilder = Request.Builder()
                    .url(artifact.url)
                    .header("User-Agent", MojangApiClient.USER_AGENT)
                if (existing > 0L && (artifact.sizeBytes == 0L || existing < artifact.sizeBytes)) {
                    reqBuilder.header("Range", "bytes=$existing-")
                } else {
                    existing = 0L
                }
                okHttp.newCall(reqBuilder.build()).execute().use { resp ->
                    if (!resp.isSuccessful && resp.code != 206) {
                        error("HTTP ${resp.code}")
                    }
                    val append = resp.code == 206 && existing > 0L
                    if (!append) existing = 0L
                    val body = resp.body ?: error("Empty response body")
                    body.byteStream().use { input ->
                        FileOutputStream(partFile, append).use { out ->
                            val buffer = ByteArray(16 * 1024)
                            var read = input.read(buffer)
                            while (read != -1) {
                                out.write(buffer, 0, read)
                                onBytes(read.toLong())
                                read = input.read(buffer)
                            }
                        }
                    }
                }
                // Verify exact size + SHA-1 before promoting .part -> final file
                if (!files.isFileValidSync(partFile, artifact.sizeBytes, artifact.sha1)) {
                    partFile.delete()
                    error("SHA-1 or size mismatch")
                }
                if (target.exists()) target.delete()
                if (!partFile.renameTo(target)) {
                    partFile.copyTo(target, overwrite = true)
                    partFile.delete()
                }
                return
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastErr = e
                if (attempt == 1) partFile.delete()
            }
        }
        throw lastErr ?: IllegalStateException("Download failed for ${artifact.url}")
    }

    private fun cleanupPartFiles(dir: File) {
        if (!dir.exists()) return
        dir.walkTopDown().filter { it.isFile && it.name.endsWith(".part") }.forEach { it.delete() }
    }
}
