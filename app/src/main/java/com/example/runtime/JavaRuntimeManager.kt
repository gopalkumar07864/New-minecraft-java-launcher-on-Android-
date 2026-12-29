package com.example.runtime

import android.content.Context
import android.net.Uri
import com.example.core.DeviceTelemetry
import com.example.core.JavaRuntimeInfo
import com.example.core.RuntimeStatusKind
import com.example.storage.LauncherFiles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest

data class JreImportResult(
    val majorVersion: Int,
    val abi: String,
    val filesExtracted: Int,
    val totalSizeBytes: Long,
    val detectedVersion: String,
    val detectedArch: String,
    val archiveSha256: String,
    val installPath: String
)

data class RuntimeVerificationResult(
    val isValid: Boolean,
    val statusKind: RuntimeStatusKind,
    val message: String,
    val detectedJavaVersion: String = "",
    val detectedOsArch: String = "",
    val hasExecutable: Boolean = false,
    val hasNativeLibs: Boolean = false,
    val fileCount: Int = 0,
    val totalSizeBytes: Long = 0L
)

class JavaRuntimeManager(
    private val files: LauncherFiles,
    private val context: Context? = null
) {
    val registry = RuntimeRegistry(files.javaRuntimesDir)

    /**
     * Resolves required Java major version using official Mojang `<version>.json` `javaVersion.majorVersion`
     * whenever installed on disk, falling back to version-number mapping.
     */
    fun requiredJavaForMinecraft(versionId: String): Int {
        val officialMajor = readOfficialJavaVersionFromMetadata(versionId)
        if (officialMajor != null && officialMajor >= 8) {
            return officialMajor
        }
        val parts = versionId.substringBefore('-').split('.').mapNotNull { it.toIntOrNull() }
        if (parts.size < 2) return 21
        val major = parts[0]
        val minor = parts[1]
        val patch = parts.getOrElse(2) { 0 }
        return when {
            major > 1 -> 25
            minor >= 21 -> 21
            minor == 20 && patch >= 5 -> 21
            minor >= 17 -> 17
            else -> 8
        }
    }

    private fun readOfficialJavaVersionFromMetadata(versionId: String): Int? {
        if (versionId.isBlank()) return null
        val jsonFile = files.versionJsonFile(versionId)
        if (!jsonFile.exists()) return null
        return runCatching {
            val root = JSONObject(jsonFile.readText())
            val obj = root.optJSONObject("javaVersion") ?: return null
            obj.optInt("majorVersion").takeIf { it > 0 }
        }.getOrNull()
    }

    fun getDeviceAbiProfile(telemetry: DeviceTelemetry? = null): DeviceAbiProfile {
        return if (telemetry != null && telemetry.supportedAbis.isNotEmpty()) {
            val is64 = RuntimeArchitecture.detectCurrentDevice().is64BitProcess
            val s64 = telemetry.supportedAbis.filter { it.contains("64") }
            val s32 = telemetry.supportedAbis.filterNot { it.contains("64") }
            RuntimeArchitecture.resolveProfile(
                supportedAbis = telemetry.supportedAbis,
                supported64BitAbis = s64,
                supported32BitAbis = s32,
                is64BitProcess = is64
            )
        } else {
            RuntimeArchitecture.detectCurrentDevice()
        }
    }

    /**
     * One-time migration from legacy `filesDir/gopal_minecraft/runtimes/jre-<major>/`
     * into persistent `filesDir/java-runtimes/java<major>/<abi>/`.
     */
    suspend fun migrateLegacyRuntimesIfPresent(): List<Int> = withContext(Dispatchers.IO) {
        val abi = RuntimeArchitecture.detectCurrentDevice().processAbi
        val migrated = mutableListOf<Int>()
        for (major in listOf(8, 17, 21)) {
            val legacyDir = File(files.runtimesDir, "jre-$major")
            if (!legacyDir.exists() || !legacyDir.isDirectory) continue
            val newDir = files.javaRuntimeDir(major, abi)
            if (newDir.exists() && File(newDir, "release").exists()) continue
            runCatching {
                newDir.parentFile?.mkdirs()
                legacyDir.copyRecursively(newDir, overwrite = true)
                setExecutableBits(newDir)
                val check = verifyRuntimeDir(newDir, major, RuntimeArchitecture.detectCurrentDevice())
                if (check.isValid) {
                    val now = System.currentTimeMillis()
                    registry.upsert(
                        InstalledRuntimeRecord(
                            majorVersion = major,
                            abi = abi,
                            packageVersion = RuntimeCompatibilityMatrix.entryForMajor(major)?.packageVersion ?: "openjdk-$major",
                            detectedJavaVersion = check.detectedJavaVersion,
                            detectedOsArch = check.detectedOsArch,
                            sourceType = "migrated_legacy",
                            archiveSha256 = "",
                            fileCount = check.fileCount,
                            totalSizeBytes = check.totalSizeBytes,
                            installedAtMs = now,
                            lastVerifiedMs = now,
                            installPath = newDir.absolutePath,
                            hasExecutable = check.hasExecutable,
                            hasNativeLibs = check.hasNativeLibs,
                            isVerified = true,
                            verificationStatus = check.message
                        )
                    )
                    migrated += major
                } else {
                    newDir.deleteRecursively()
                }
            }
        }
        migrated
    }

    /**
     * Automatically detects & unpacks any JRE folders bundled inside APK assets:
     *  - `assets/components/jre/java<major>/<abi>/`
     *  - `assets/components/jre/jre-<major>/` (Amethyst-Android layout)
     * Download/unpack happens ONLY ONCE: skips if an already-verified runtime exists.
     */
    suspend fun unpackBundledRuntimesIfPresent(abiProfile: DeviceAbiProfile = RuntimeArchitecture.detectCurrentDevice()): List<Int> =
        withContext(Dispatchers.IO) {
            val ctx = context ?: return@withContext emptyList()
            val assetManager = ctx.assets
            val abi = abiProfile.processAbi
            val unpacked = mutableListOf<Int>()

            for (major in listOf(8, 17, 21)) {
                val targetDir = files.javaRuntimeDir(major, abi)
                val existingCheck = verifyRuntimeDir(targetDir, major, abiProfile)
                if (existingCheck.isValid) {
                    // Already installed and verified — reuse without re-extracting!
                    continue
                }

                val candidateAssetRoots = listOf(
                    "components/jre/java$major/$abi",
                    "components/jre/jre-$major"
                )
                val matchedAssetRoot = candidateAssetRoots.firstOrNull { root ->
                    !runCatching { assetManager.list(root) }.getOrNull().isNullOrEmpty()
                } ?: continue

                val requiredBytes = RuntimeCompatibilityMatrix.entryForMajor(major)?.expectedArchiveMinBytes ?: (64L * 1024L * 1024L)
                if (files.getStorageFreeBytes() < requiredBytes) continue

                val stagingDir = File(files.javaRuntimesDir, ".staging_java${major}_$abi")
                runCatching {
                    if (stagingDir.exists()) stagingDir.deleteRecursively()
                    stagingDir.mkdirs()
                    copyAssetDirRecursive(ctx, matchedAssetRoot, stagingDir)
                    setExecutableBits(stagingDir)

                    val verify = verifyRuntimeDir(stagingDir, major, abiProfile)
                    if (!verify.isValid) {
                        stagingDir.deleteRecursively()
                        return@runCatching
                    }

                    targetDir.parentFile?.mkdirs()
                    if (targetDir.exists()) targetDir.deleteRecursively()
                    if (!stagingDir.renameTo(targetDir)) {
                        stagingDir.copyRecursively(targetDir, overwrite = true)
                        stagingDir.deleteRecursively()
                    }
                    setExecutableBits(targetDir)

                    val now = System.currentTimeMillis()
                    registry.upsert(
                        InstalledRuntimeRecord(
                            majorVersion = major,
                            abi = abi,
                            packageVersion = RuntimeCompatibilityMatrix.entryForMajor(major)?.packageVersion ?: "openjdk-$major",
                            detectedJavaVersion = verify.detectedJavaVersion,
                            detectedOsArch = verify.detectedOsArch,
                            sourceType = "bundled_asset",
                            archiveSha256 = "",
                            fileCount = verify.fileCount,
                            totalSizeBytes = verify.totalSizeBytes,
                            installedAtMs = now,
                            lastVerifiedMs = now,
                            installPath = targetDir.absolutePath,
                            hasExecutable = verify.hasExecutable,
                            hasNativeLibs = verify.hasNativeLibs,
                            isVerified = true,
                            verificationStatus = verify.message
                        )
                    )
                    unpacked += major
                }.onFailure {
                    if (stagingDir.exists()) stagingDir.deleteRecursively()
                }
            }
            unpacked
        }

    private fun copyAssetDirRecursive(ctx: Context, assetPath: String, destDir: File) {
        val list = runCatching { ctx.assets.list(assetPath) }.getOrNull() ?: return
        if (list.isEmpty()) {
            destDir.parentFile?.mkdirs()
            ctx.assets.open(assetPath).use { input ->
                FileOutputStream(destDir).use { out ->
                    input.copyTo(out, bufferSize = 16 * 1024)
                }
            }
        } else {
            destDir.mkdirs()
            list.forEach { name ->
                copyAssetDirRecursive(ctx, "$assetPath/$name", File(destDir, name))
            }
        }
    }

    /**
     * Imports a user-selected Android OpenJDK `.zip` archive via zero-permission SAF stream.
     * Enforces:
     *  - Insufficient storage pre-check
     *  - Streaming SHA-256 computation + optional expected checksum match
     *  - Zip Slip path traversal protection
     *  - Staging extraction + rollback/cleanup on failure
     *  - Release metadata Java major version & process ABI verification (rejects desktop JDKs)
     *  - Executable permissions on `bin/` and `.so`
     */
    suspend fun importJreZip(
        uri: Uri,
        targetMajor: Int,
        expectedSha256: String? = null,
        abiProfile: DeviceAbiProfile = RuntimeArchitecture.detectCurrentDevice(),
        onProgress: ((Float, String) -> Unit)? = null
    ): Result<JreImportResult> = withContext(Dispatchers.IO) {
        runCatching {
            val ctx = context ?: error("Application context unavailable.")
            val entry = RuntimeCompatibilityMatrix.entryForMajor(targetMajor)
            val minSpace = entry?.expectedArchiveMinBytes ?: (64L * 1024L * 1024L)
            if (files.getStorageFreeBytes() < minSpace) {
                error("Insufficient storage: need at least ${files.formatBytes(minSpace)} free space.")
            }

            val abi = abiProfile.processAbi
            val tempZip = File(files.javaRuntimesDir, ".import_java${targetMajor}_$abi.zip.part")
            val stagingDir = File(files.javaRuntimesDir, ".staging_java${targetMajor}_$abi")
            try {
                onProgress?.invoke(0.05f, "Reading & hashing archive (SHA-256)...")
                val digest = MessageDigest.getInstance("SHA-256")
                var copiedBytes = 0L
                ctx.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(tempZip).use { out ->
                        val buf = ByteArray(16 * 1024)
                        var n = input.read(buf)
                        while (n > 0) {
                            digest.update(buf, 0, n)
                            out.write(buf, 0, n)
                            copiedBytes += n
                            n = input.read(buf)
                        }
                    }
                } ?: error("Unable to open selected JRE archive.")

                if (copiedBytes <= 0L) error("Selected archive is empty.")
                val actualSha256 = digest.digest().joinToString("") { "%02x".format(it) }
                val cleanExpected = expectedSha256?.trim()?.lowercase().orEmpty()
                if (cleanExpected.isNotBlank() && actualSha256 != cleanExpected) {
                    error("SHA-256 mismatch! Expected ${cleanExpected.take(12)}..., got ${actualSha256.take(12)}...")
                }

                onProgress?.invoke(0.35f, "Extracting runtime safely...")
                val result = installFromLocalZipFile(
                    zipFile = tempZip,
                    targetMajor = targetMajor,
                    abiProfile = abiProfile,
                    sourceType = "saf_zip",
                    archiveSha256 = actualSha256,
                    stagingDir = stagingDir,
                    onProgress = onProgress
                )
                onProgress?.invoke(1.0f, "Runtime installed")
                result
            } finally {
                if (tempZip.exists()) tempZip.delete()
                if (stagingDir.exists()) stagingDir.deleteRecursively()
            }
        }
    }

    fun isRuntimeAlreadyValid(
        major: Int,
        abiProfile: DeviceAbiProfile = RuntimeArchitecture.detectCurrentDevice()
    ): Boolean {
        val targetDir = files.javaRuntimeDir(major, abiProfile.processAbi)
        return verifyRuntimeDir(targetDir, major, abiProfile).isValid
    }

    /**
     * Extracts and verifies a local archive (`.zip`, `.tar.xz`, `.tar.gz`, `.tgz`) into
     * `filesDir/java-runtimes/java<major>/<abi>/`. Pure JVM-testable.
     */
    fun installFromLocalZipFile(
        zipFile: File,
        targetMajor: Int,
        abiProfile: DeviceAbiProfile,
        sourceType: String = "saf_zip",
        archiveSha256: String = "",
        packageVersion: String? = null,
        archiveFileNameHint: String = zipFile.name,
        stagingDir: File = File(files.javaRuntimesDir, ".staging_java${targetMajor}_${abiProfile.processAbi}"),
        onProgress: ((Float, String) -> Unit)? = null
    ): JreImportResult {
        if (!zipFile.exists() || zipFile.length() == 0L) {
            error("Archive file missing or empty.")
        }
        val sha256 = archiveSha256.ifBlank { files.computeSha256Sync(zipFile) }
        val abi = abiProfile.processAbi
        val targetDir = files.javaRuntimeDir(targetMajor, abi)

        if (stagingDir.exists()) stagingDir.deleteRecursively()
        stagingDir.mkdirs()

        try {
            val stats = ArchiveExtractor.extractArchive(
                archiveFile = zipFile,
                archiveFileNameHint = archiveFileNameHint,
                stagingDir = stagingDir,
                onProgress = onProgress
            )

            onProgress?.invoke(0.78f, "Verifying executable, native libs & ABI...")
            setExecutableBits(stagingDir)

            val check = verifyRuntimeDir(stagingDir, targetMajor, abiProfile)
            if (!check.isValid) {
                error("Runtime verification failed: ${check.message}")
            }

            onProgress?.invoke(0.92f, "Registering permanent runtime...")
            targetDir.parentFile?.mkdirs()
            if (targetDir.exists()) targetDir.deleteRecursively()
            if (!stagingDir.renameTo(targetDir)) {
                stagingDir.copyRecursively(targetDir, overwrite = true)
                stagingDir.deleteRecursively()
            }
            setExecutableBits(targetDir)

            val now = System.currentTimeMillis()
            val pkgVer = packageVersion?.takeIf { it.isNotBlank() }
                ?: RuntimeCompatibilityMatrix.entryForMajor(targetMajor)?.packageVersion
                ?: "openjdk-$targetMajor"
            registry.upsert(
                InstalledRuntimeRecord(
                    majorVersion = targetMajor,
                    abi = abi,
                    packageVersion = pkgVer,
                    detectedJavaVersion = check.detectedJavaVersion,
                    detectedOsArch = check.detectedOsArch,
                    sourceType = sourceType,
                    archiveSha256 = sha256,
                    fileCount = stats.filesExtracted,
                    totalSizeBytes = stats.totalBytesExtracted,
                    installedAtMs = now,
                    lastVerifiedMs = now,
                    installPath = targetDir.absolutePath,
                    hasExecutable = check.hasExecutable,
                    hasNativeLibs = check.hasNativeLibs,
                    isVerified = true,
                    verificationStatus = check.message
                )
            )

            return JreImportResult(
                majorVersion = targetMajor,
                abi = abi,
                filesExtracted = stats.filesExtracted,
                totalSizeBytes = stats.totalBytesExtracted,
                detectedVersion = check.detectedJavaVersion,
                detectedArch = check.detectedOsArch,
                archiveSha256 = sha256,
                installPath = targetDir.absolutePath
            )
        } catch (t: Throwable) {
            if (stagingDir.exists()) stagingDir.deleteRecursively()
            throw t
        }
    }

    private fun setExecutableBits(rootDir: File) {
        File(rootDir, "bin").takeIf { it.exists() && it.isDirectory }?.listFiles()?.forEach { f ->
            if (f.isFile) runCatching { f.setExecutable(true, false) }
        }
        rootDir.walkTopDown().filter { it.isFile && (it.name.endsWith(".so") || it.name.contains(".so.")) }.forEach { f ->
            runCatching { f.setExecutable(true, false) }
        }
    }

    /**
     * Strict runtime integrity verifier:
     * Checks `release`, `JAVA_VERSION` major match, `OS_ARCH` process ABI match, `bin/java`, and `.so` native libraries.
     */
    fun verifyRuntimeDir(
        dir: File,
        expectedMajor: Int,
        abiProfile: DeviceAbiProfile
    ): RuntimeVerificationResult {
        if (!dir.exists() || !dir.isDirectory) {
            return RuntimeVerificationResult(
                isValid = false,
                statusKind = RuntimeStatusKind.DOWNLOAD_REQUIRED,
                message = "Runtime download required"
            )
        }

        val releaseFile = File(dir, "release")
        val binJava = File(dir, "bin/java")
        val hasExecutable = binJava.exists() && binJava.isFile && binJava.length() > 0L
        val hasNativeLibs = dir.walkTopDown().any { it.isFile && (it.name.endsWith(".so") || it.name.contains(".so.")) }
        var fileCount = 0
        var totalSize = 0L
        dir.walkTopDown().forEach { f ->
            if (f.isFile) {
                fileCount++
                totalSize += f.length()
            }
        }

        if (!releaseFile.exists() && !hasExecutable) {
            return RuntimeVerificationResult(
                isValid = false,
                statusKind = RuntimeStatusKind.VERIFICATION_FAILED,
                message = "Missing release metadata and bin/java executable",
                fileCount = fileCount,
                totalSizeBytes = totalSize
            )
        }

        val info = if (releaseFile.exists()) parseReleaseFile(releaseFile) else emptyMap()
        val javaVer = info["JAVA_VERSION"].orEmpty()
        val osArch = info["OS_ARCH"].orEmpty()
        val osName = info["OS_NAME"].orEmpty()

        // Verify Java major version matches expected slot (handles "1.8.0_xxx" -> 8, "17.0.x" -> 17, "21.0.x" -> 21)
        if (javaVer.isNotBlank()) {
            val detectedMajor = parseJavaMajorVersion(javaVer)
            if (detectedMajor != null && detectedMajor != expectedMajor) {
                return RuntimeVerificationResult(
                    isValid = false,
                    statusKind = RuntimeStatusKind.VERIFICATION_FAILED,
                    message = "Java version mismatch: archive is Java $detectedMajor ($javaVer), expected Java $expectedMajor",
                    detectedJavaVersion = javaVer,
                    detectedOsArch = osArch,
                    hasExecutable = hasExecutable,
                    hasNativeLibs = hasNativeLibs,
                    fileCount = fileCount,
                    totalSizeBytes = totalSize
                )
            }
        }

        // Verify ABI and reject desktop JDKs
        val (abiOk, abiMsg) = RuntimeArchitecture.isReleaseCompatibleWithProcessAbi(osName, osArch, abiProfile)
        if (!abiOk) {
            return RuntimeVerificationResult(
                isValid = false,
                statusKind = RuntimeStatusKind.VERIFICATION_FAILED,
                message = abiMsg,
                detectedJavaVersion = javaVer,
                detectedOsArch = osArch,
                hasExecutable = hasExecutable,
                hasNativeLibs = hasNativeLibs,
                fileCount = fileCount,
                totalSizeBytes = totalSize
            )
        }

        if (!hasExecutable) {
            return RuntimeVerificationResult(
                isValid = false,
                statusKind = RuntimeStatusKind.VERIFICATION_FAILED,
                message = "Missing executable: bin/java",
                detectedJavaVersion = javaVer,
                detectedOsArch = osArch,
                hasExecutable = false,
                hasNativeLibs = hasNativeLibs,
                fileCount = fileCount,
                totalSizeBytes = totalSize
            )
        }

        if (!hasNativeLibs) {
            return RuntimeVerificationResult(
                isValid = false,
                statusKind = RuntimeStatusKind.VERIFICATION_FAILED,
                message = "Missing Android native libraries (.so)",
                detectedJavaVersion = javaVer,
                detectedOsArch = osArch,
                hasExecutable = true,
                hasNativeLibs = false,
                fileCount = fileCount,
                totalSizeBytes = totalSize
            )
        }

        return RuntimeVerificationResult(
            isValid = true,
            statusKind = RuntimeStatusKind.INSTALLED,
            message = "Runtime installed",
            detectedJavaVersion = javaVer.ifBlank { "$expectedMajor" },
            detectedOsArch = osArch.ifBlank { abiProfile.processAbi },
            hasExecutable = true,
            hasNativeLibs = true,
            fileCount = fileCount,
            totalSizeBytes = totalSize
        )
    }

    fun parseJavaMajorVersion(versionString: String): Int? {
        val clean = versionString.trim().trim('"')
        if (clean.startsWith("1.")) {
            return clean.removePrefix("1.").substringBefore('.').toIntOrNull()
        }
        return clean.substringBefore('.').substringBefore('-').substringBefore('_').toIntOrNull()
    }

    private fun parseReleaseFile(file: File): Map<String, String> {
        if (!file.exists()) return emptyMap()
        return runCatching {
            file.readLines()
                .filter { it.contains('=') }
                .associate {
                    val k = it.substringBefore('=').trim()
                    val v = it.substringAfter('=').trim().trim('"')
                    k to v
                }
        }.getOrDefault(emptyMap())
    }

    /**
     * Repairs a runtime:
     * 1. Cleans stray staging/partial files.
     * 2. Re-verifies existing directory and sets executable bits.
     * 3. Re-unpacks from bundled APK assets if available and local copy is corrupted.
     */
    suspend fun repairRuntime(
        major: Int,
        abiProfile: DeviceAbiProfile = RuntimeArchitecture.detectCurrentDevice()
    ): RuntimeVerificationResult = withContext(Dispatchers.IO) {
        val abi = abiProfile.processAbi
        val targetDir = files.javaRuntimeDir(major, abi)
        File(files.javaRuntimesDir, ".staging_java${major}_$abi").takeIf { it.exists() }?.deleteRecursively()
        File(files.javaRuntimesDir, ".import_java${major}_$abi.zip.part").takeIf { it.exists() }?.delete()

        if (targetDir.exists()) {
            setExecutableBits(targetDir)
            val check = verifyRuntimeDir(targetDir, major, abiProfile)
            if (check.isValid) {
                val prev = registry.find(major, abi)
                registry.upsert(
                    InstalledRuntimeRecord(
                        majorVersion = major,
                        abi = abi,
                        packageVersion = prev?.packageVersion ?: RuntimeCompatibilityMatrix.entryForMajor(major)?.packageVersion ?: "openjdk-$major",
                        detectedJavaVersion = check.detectedJavaVersion,
                        detectedOsArch = check.detectedOsArch,
                        sourceType = prev?.sourceType ?: "saf_zip",
                        archiveSha256 = prev?.archiveSha256 ?: "",
                        fileCount = check.fileCount,
                        totalSizeBytes = check.totalSizeBytes,
                        installedAtMs = prev?.installedAtMs ?: System.currentTimeMillis(),
                        lastVerifiedMs = System.currentTimeMillis(),
                        installPath = targetDir.absolutePath,
                        hasExecutable = check.hasExecutable,
                        hasNativeLibs = check.hasNativeLibs,
                        isVerified = true,
                        verificationStatus = check.message
                    )
                )
                return@withContext check
            }
        }

        // Try restoring from bundled APK assets if present
        unpackBundledRuntimesIfPresent(abiProfile)
        verifyRuntimeDir(targetDir, major, abiProfile)
    }

    fun getTotalRuntimeStorageBytes(): Long =
        files.directorySizeBytes(files.javaRuntimesDir)

    fun hasBundledAssetFor(major: Int, abi: String): Boolean {
        val ctx = context ?: return false
        return listOf("components/jre/java$major/$abi", "components/jre/jre-$major").any { root ->
            !runCatching { ctx.assets.list(root) }.getOrNull().isNullOrEmpty()
        }
    }

    fun getAvailableRuntimes(
        telemetry: DeviceTelemetry,
        selectedMcVersion: String = ""
    ): List<JavaRuntimeInfo> {
        val abiProfile = getDeviceAbiProfile(telemetry)
        val abi = abiProfile.processAbi
        val recommendedMajor = if (selectedMcVersion.isNotBlank()) requiredJavaForMinecraft(selectedMcVersion) else 21
        val freeBytes = files.getStorageFreeBytes()

        return RuntimeCompatibilityMatrix.entries.map { entry ->
            val targetDir = files.javaRuntimeDir(entry.majorVersion, abi)
            val record = registry.find(entry.majorVersion, abi)
            val abiSupported = entry.supportsAbi(abi)
            val hasBundled = hasBundledAssetFor(entry.majorVersion, abi)
            val dirCheck = if (targetDir.exists()) verifyRuntimeDir(targetDir, entry.majorVersion, abiProfile) else null
            val hasEnoughSpace = freeBytes >= entry.expectedArchiveMinBytes

            val (statusKind, isInstalled, statusText, detail) = when {
                !abiSupported && (dirCheck == null || !dirCheck.isValid) -> Quad(
                    RuntimeStatusKind.ARCHITECTURE_UNSUPPORTED,
                    false,
                    RuntimeStatusKind.ARCHITECTURE_UNSUPPORTED.exactLabel,
                    entry.abiNotes[abi] ?: "No verified Android runtime for $abi."
                )
                dirCheck != null && dirCheck.isValid -> Quad(
                    RuntimeStatusKind.INSTALLED,
                    true,
                    RuntimeStatusKind.INSTALLED.exactLabel,
                    "Verified JDK ${dirCheck.detectedJavaVersion} (${dirCheck.detectedOsArch}) • ${dirCheck.fileCount} files"
                )
                dirCheck != null && !dirCheck.isValid -> Quad(
                    RuntimeStatusKind.VERIFICATION_FAILED,
                    false,
                    RuntimeStatusKind.VERIFICATION_FAILED.exactLabel,
                    dirCheck.message
                )
                !hasEnoughSpace -> Quad(
                    RuntimeStatusKind.INSUFFICIENT_STORAGE,
                    false,
                    RuntimeStatusKind.INSUFFICIENT_STORAGE.exactLabel,
                    "Need at least ${files.formatBytes(entry.expectedArchiveMinBytes)} free space."
                )
                hasBundled -> Quad(
                    RuntimeStatusKind.DOWNLOAD_REQUIRED,
                    false,
                    "Bundled in APK (tap Verify to unpack)",
                    "Ready to unpack into filesDir/java-runtimes/${entry.installSubdir}/$abi/"
                )
                else -> Quad(
                    RuntimeStatusKind.DOWNLOAD_REQUIRED,
                    false,
                    RuntimeStatusKind.DOWNLOAD_REQUIRED.exactLabel,
                    entry.abiNotes[abi] ?: "Import an Android-compiled OpenJDK ${entry.majorVersion} .ZIP ($abi) from Amethyst-Android / android-openjdk-build-multiarch."
                )
            }

            JavaRuntimeInfo(
                majorVersion = entry.majorVersion,
                label = entry.label,
                recommendedFor = entry.mcVersionRange,
                supportedAbis = entry.supportedAbis,
                isCompatible = abiSupported,
                isInstalled = isInstalled,
                installPath = targetDir.absolutePath,
                statusText = statusText,
                statusKind = statusKind,
                targetAbi = abi,
                packageVersion = record?.packageVersion?.ifBlank { entry.packageVersion } ?: entry.packageVersion,
                detectedJavaVersion = dirCheck?.detectedJavaVersion ?: record?.detectedJavaVersion.orEmpty(),
                detectedOsArch = dirCheck?.detectedOsArch ?: record?.detectedOsArch.orEmpty(),
                sha256Prefix = record?.archiveSha256?.take(12).orEmpty(),
                sizeBytes = dirCheck?.totalSizeBytes ?: record?.totalSizeBytes ?: 0L,
                hasExecutable = dirCheck?.hasExecutable ?: false,
                hasNativeLibs = dirCheck?.hasNativeLibs ?: false,
                hasBundledAsset = hasBundled,
                isRecommendedForSelectedMc = entry.majorVersion == recommendedMajor,
                sourceType = record?.sourceType.orEmpty(),
                detailNote = detail
            )
        }
    }

    /**
     * Deletes ONLY the specified runtime directory and its registry entry.
     * Never touches Minecraft worlds, mods, servers, or launcher configs.
     */
    fun deleteRuntime(major: Int, abi: String = RuntimeArchitecture.detectCurrentDevice().processAbi): Boolean {
        val dir = files.javaRuntimeDir(major, abi)
        val removedDir = if (dir.exists()) dir.deleteRecursively() else false
        // Also remove any legacy copy if present so user sees clean removal.
        val legacyDir = File(files.runtimesDir, "jre-$major")
        val removedLegacy = if (legacyDir.exists()) legacyDir.deleteRecursively() else false
        registry.remove(major, abi)
        return removedDir || removedLegacy
    }

    private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
}
