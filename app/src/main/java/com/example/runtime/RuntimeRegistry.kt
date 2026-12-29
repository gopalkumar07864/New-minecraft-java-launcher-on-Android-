package com.example.runtime

import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class InstalledRuntimeRecord(
    val majorVersion: Int,
    val abi: String,
    val packageVersion: String,
    val detectedJavaVersion: String,
    val detectedOsArch: String,
    val sourceType: String, // "bundled_asset" | "saf_zip" | "migrated_legacy"
    val archiveSha256: String,
    val fileCount: Int,
    val totalSizeBytes: Long,
    val installedAtMs: Long,
    val lastVerifiedMs: Long,
    val installPath: String,
    val hasExecutable: Boolean,
    val hasNativeLibs: Boolean,
    val isVerified: Boolean,
    val verificationStatus: String
)

/**
 * Persistent local runtime registry stored at `filesDir/java-runtimes/runtime_registry.json`.
 * Ensures a valid, verified runtime is reused across restarts and app updates without re-extracting.
 */
class RuntimeRegistry(private val runtimesRootDir: File) {

    private val registryFile: File
        get() = File(runtimesRootDir, "runtime_registry.json")

    @Synchronized
    fun loadAll(): List<InstalledRuntimeRecord> {
        if (!registryFile.exists()) return emptyList()
        return runCatching {
            val root = JSONObject(registryFile.readText())
            val arr = root.optJSONArray("runtimes") ?: JSONArray()
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    add(
                        InstalledRuntimeRecord(
                            majorVersion = o.optInt("majorVersion"),
                            abi = o.optString("abi"),
                            packageVersion = o.optString("packageVersion"),
                            detectedJavaVersion = o.optString("detectedJavaVersion"),
                            detectedOsArch = o.optString("detectedOsArch"),
                            sourceType = o.optString("sourceType"),
                            archiveSha256 = o.optString("archiveSha256"),
                            fileCount = o.optInt("fileCount"),
                            totalSizeBytes = o.optLong("totalSizeBytes"),
                            installedAtMs = o.optLong("installedAtMs"),
                            lastVerifiedMs = o.optLong("lastVerifiedMs"),
                            installPath = o.optString("installPath"),
                            hasExecutable = o.optBoolean("hasExecutable"),
                            hasNativeLibs = o.optBoolean("hasNativeLibs"),
                            isVerified = o.optBoolean("isVerified"),
                            verificationStatus = o.optString("verificationStatus")
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    @Synchronized
    fun find(majorVersion: Int, abi: String): InstalledRuntimeRecord? =
        loadAll().firstOrNull { it.majorVersion == majorVersion && it.abi == abi }

    @Synchronized
    fun upsert(record: InstalledRuntimeRecord) {
        val current = loadAll().filterNot {
            it.majorVersion == record.majorVersion && it.abi == record.abi
        } + record
        saveAll(current)
        // Also persist per-runtime metadata inside its own folder for self-contained verification.
        val metaFile = File(record.installPath, "runtime_metadata.json")
        runCatching {
            metaFile.parentFile?.mkdirs()
            metaFile.writeText(recordToJson(record).toString(2))
        }
    }

    @Synchronized
    fun remove(majorVersion: Int, abi: String) {
        val current = loadAll().filterNot {
            it.majorVersion == majorVersion && it.abi == abi
        }
        saveAll(current)
    }

    private fun saveAll(records: List<InstalledRuntimeRecord>) {
        runCatching {
            runtimesRootDir.mkdirs()
            val arr = JSONArray()
            records.sortedWith(compareBy({ it.majorVersion }, { it.abi })).forEach {
                arr.put(recordToJson(it))
            }
            val root = JSONObject()
                .put("schemaVersion", 1)
                .put("updatedAtMs", System.currentTimeMillis())
                .put("runtimes", arr)
            registryFile.writeText(root.toString(2))
        }
    }

    private fun recordToJson(r: InstalledRuntimeRecord): JSONObject = JSONObject()
        .put("majorVersion", r.majorVersion)
        .put("abi", r.abi)
        .put("packageVersion", r.packageVersion)
        .put("detectedJavaVersion", r.detectedJavaVersion)
        .put("detectedOsArch", r.detectedOsArch)
        .put("sourceType", r.sourceType)
        .put("archiveSha256", r.archiveSha256)
        .put("fileCount", r.fileCount)
        .put("totalSizeBytes", r.totalSizeBytes)
        .put("installedAtMs", r.installedAtMs)
        .put("lastVerifiedMs", r.lastVerifiedMs)
        .put("installPath", r.installPath)
        .put("hasExecutable", r.hasExecutable)
        .put("hasNativeLibs", r.hasNativeLibs)
        .put("isVerified", r.isVerified)
        .put("verificationStatus", r.verificationStatus)
}
