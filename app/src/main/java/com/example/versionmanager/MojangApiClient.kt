package com.example.versionmanager

import com.example.core.DownloadArtifact
import com.example.core.LoaderType
import com.example.core.MinecraftInstallPlan
import com.example.core.VersionEntry
import com.example.core.VersionInstallStatus
import com.example.runtime.JavaRuntimeManager
import com.example.storage.LauncherFiles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class MojangApiClient(
    private val okHttp: OkHttpClient,
    private val files: LauncherFiles,
    private val javaManager: JavaRuntimeManager
) {
    /**
     * Fetches ALL official Minecraft Java Edition versions from Mojang's v2 manifest.
     * Previously hardcoded `.coerceAtMost(80)`, which hid 1.8.9, 1.12.2, 1.16.5, and 1.20.1.
     */
    suspend fun fetchOfficialVersions(includeOld: Boolean = false): Result<List<VersionEntry>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val req = Request.Builder()
                    .url(MOJANG_MANIFEST_URL)
                    .header("User-Agent", USER_AGENT)
                    .build()
                okHttp.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) error("Mojang manifest returned HTTP ${resp.code}")
                    val body = resp.body?.string() ?: error("Empty Mojang manifest response")
                    parseVersionManifest(body, includeOld).map { entry ->
                        val status = inspectVersionIntegrity(entry.id)
                        entry.copy(
                            isInstalled = status.isComplete,
                            isIncomplete = !status.isComplete && (status.hasClientJar || files.versionJsonFile(entry.id).exists()),
                            installedSizeBytes = status.totalSizeBytes,
                            installedFilesCount = status.verifiedFiles
                        )
                    }
                }
            }
        }

    fun parseVersionManifest(manifestJson: String, includeOld: Boolean = false): List<VersionEntry> {
        val json = JSONObject(manifestJson)
        val arr = json.getJSONArray("versions")
        return buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val type = obj.getString("type")
                if (!includeOld && (type == "old_alpha" || type == "old_beta")) continue
                val id = obj.getString("id")
                val url = obj.getString("url")
                val sha1 = obj.optString("sha1", "")
                val releaseTime = obj.optString("releaseTime", "").take(10)
                add(
                    VersionEntry(
                        id = id,
                        type = type,
                        loader = if (type == "snapshot") LoaderType.SNAPSHOT else LoaderType.RELEASE,
                        releaseTime = releaseTime,
                        url = url,
                        sha1 = sha1,
                        requiredJava = javaManager.requiredJavaForMinecraft(id)
                    )
                )
            }
        }
    }

    suspend fun fetchLoaderVersions(loader: LoaderType, mcVersion: String? = null): Result<List<String>> =
        withContext(Dispatchers.IO) {
            runCatching {
                when (loader) {
                    LoaderType.FABRIC -> {
                        val url = "https://meta.fabricmc.net/v2/versions/loader"
                        fetchJsonArrayVersions(url, limit = 15)
                    }
                    LoaderType.QUILT -> {
                        val url = "https://meta.quiltmc.org/v3/versions/loader"
                        fetchJsonArrayVersions(url, limit = 15)
                    }
                    LoaderType.FORGE -> {
                        if (mcVersion.isNullOrBlank()) return@runCatching emptyList()
                        val req = Request.Builder()
                            .url("https://files.minecraftforge.net/net/minecraftforge/forge/promotions_slim.json")
                            .header("User-Agent", USER_AGENT)
                            .build()
                        okHttp.newCall(req).execute().use { resp ->
                            if (!resp.isSuccessful) error("Forge promotions HTTP ${resp.code}")
                            val promos = JSONObject(resp.body?.string() ?: "{}").optJSONObject("promos") ?: return@runCatching emptyList()
                            buildList {
                                promos.optString("$mcVersion-recommended").takeIf { it.isNotBlank() }?.let { add("$mcVersion-$it") }
                                promos.optString("$mcVersion-latest").takeIf { it.isNotBlank() }?.let { v ->
                                    val full = "$mcVersion-$v"
                                    if (!contains(full)) add(full)
                                }
                            }
                        }
                    }
                    LoaderType.NEOFORGE -> {
                        val req = Request.Builder()
                            .url("https://maven.neoforged.net/api/maven/versions/releases/net/neoforged/neoforge")
                            .header("User-Agent", USER_AGENT)
                            .build()
                        okHttp.newCall(req).execute().use { resp ->
                            if (!resp.isSuccessful) error("NeoForge API HTTP ${resp.code}")
                            val arr = JSONObject(resp.body?.string() ?: "{}").optJSONArray("versions") ?: JSONArray()
                            val all = List(arr.length()) { arr.optString(it) }.filter { it.isNotBlank() }.reversed()
                            if (mcVersion.isNullOrBlank()) all.take(15)
                            else {
                                val prefix = mcVersion.removePrefix("1.")
                                all.filter { it.startsWith(prefix) }.take(15)
                            }
                        }
                    }
                    else -> emptyList()
                }
            }
        }

    private fun fetchJsonArrayVersions(url: String, limit: Int): List<String> {
        val req = Request.Builder().url(url).header("User-Agent", USER_AGENT).build()
        okHttp.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("Loader API HTTP ${resp.code}")
            val arr = JSONArray(resp.body?.string() ?: "[]")
            return buildList {
                for (i in 0 until arr.length().coerceAtMost(limit)) {
                    val v = arr.getJSONObject(i).optString("version")
                    if (v.isNotBlank()) add(v)
                }
            }
        }
    }

    suspend fun fetchRawText(url: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder().url(url).header("User-Agent", USER_AGENT).build()
            okHttp.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("HTTP ${resp.code} fetching $url")
                resp.body?.string() ?: error("Empty response from $url")
            }
        }
    }

    suspend fun fetchLoaderProfileJson(
        loader: LoaderType,
        mcVersion: String,
        loaderVersion: String
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val url = when (loader) {
                LoaderType.FABRIC -> "https://meta.fabricmc.net/v2/versions/loader/$mcVersion/$loaderVersion/profile/json"
                LoaderType.QUILT -> "https://meta.quiltmc.org/v3/versions/loader/$mcVersion/$loaderVersion/profile/json"
                else -> error("Direct JSON profile fetch is supported for Fabric & Quilt; Forge/NeoForge require installer JAR execution.")
            }
            fetchRawText(url).getOrThrow()
        }
    }

    /**
     * Parses a FULL official Mojang version JSON (plus optional Fabric/Quilt loader profile JSON)
     * into every downloadable artifact:
     *  - client JAR
     *  - Log4j config XML
     *  - every OS-applicable library JAR
     *  - every OS-applicable native classifier JAR
     *  - every loader Maven library JAR (for Fabric/Quilt)
     *  - asset index metadata
     *  - complete classpath list
     *  - game launch arguments
     */
    fun parseInstallPlan(
        baseVersionJson: String,
        loader: LoaderType = LoaderType.VANILLA,
        loaderVersion: String = "",
        loaderProfileJson: String? = null,
        targetOs: String = "linux",
        targetArch: String = "64"
    ): MinecraftInstallPlan {
        val json = JSONObject(baseVersionJson)
        val baseId = json.getString("id")
        val loaderJsonObj = loaderProfileJson?.takeIf { it.isNotBlank() }?.let { JSONObject(it) }
        val effectiveId = loaderJsonObj?.optString("id")?.takeIf { it.isNotBlank() } ?: baseId

        val javaMajor = json.optJSONObject("javaVersion")?.optInt("majorVersion")
            ?: javaManager.requiredJavaForMinecraft(baseId)
        val mainClass = loaderJsonObj?.optString("mainClass")?.takeIf { it.isNotBlank() }
            ?: json.optString("mainClass", "net.minecraft.client.main.Main")

        // 1. Client JAR
        val clientObj = json.getJSONObject("downloads").getJSONObject("client")
        val clientArtifact = DownloadArtifact(
            key = "client:$effectiveId",
            relativePath = "versions/$effectiveId/$effectiveId.jar",
            url = clientObj.getString("url"),
            sha1 = clientObj.optString("sha1", ""),
            sizeBytes = clientObj.optLong("size", 0L),
            stage = "client"
        )

        // 2. Logging XML (Log4j config)
        val logFileObj = json.optJSONObject("logging")?.optJSONObject("client")?.optJSONObject("file")
        val loggingArtifact = if (logFileObj != null && logFileObj.has("url")) {
            val id = logFileObj.optString("id", "client-logging.xml")
            DownloadArtifact(
                key = "logging:$id",
                relativePath = "assets/log_configs/$id",
                url = logFileObj.getString("url"),
                sha1 = logFileObj.optString("sha1", ""),
                sizeBytes = logFileObj.optLong("size", 0L),
                stage = "logging"
            )
        } else null

        // 3. Asset Index metadata
        val assetIndexObj = json.getJSONObject("assetIndex")
        val assetIndexId = assetIndexObj.getString("id")
        val assetIndexUrl = assetIndexObj.getString("url")
        val assetIndexSha1 = assetIndexObj.optString("sha1", "")
        val assetIndexSize = assetIndexObj.optLong("size", 0L)

        // 4. Official Mojang Libraries + Native Classifiers with Rules evaluation
        val libraries = mutableListOf<DownloadArtifact>()
        val natives = mutableListOf<DownloadArtifact>()
        val seenPaths = mutableSetOf<String>()
        val libsArr = json.optJSONArray("libraries") ?: JSONArray()
        for (i in 0 until libsArr.length()) {
            val lib = libsArr.getJSONObject(i)
            val rules = lib.optJSONArray("rules")
            if (!isRuleAllowed(rules, targetOs, targetArch)) continue

            val downloads = lib.optJSONObject("downloads")
            val artifact = downloads?.optJSONObject("artifact")
            if (artifact != null && artifact.has("url")) {
                val path = artifact.optString("path").ifBlank { mavenCoordToPath(lib.optString("name")) }
                if (path.isNotBlank() && seenPaths.add("libraries/$path")) {
                    libraries += DownloadArtifact(
                        key = "lib:$path",
                        relativePath = "libraries/$path",
                        url = artifact.getString("url"),
                        sha1 = artifact.optString("sha1", ""),
                        sizeBytes = artifact.optLong("size", 0L),
                        stage = "libraries"
                    )
                }
            } else if (downloads == null && lib.has("name")) {
                // Legacy/custom Maven artifact entry without a `downloads` block (e.g. older Forge/loader entries)
                val path = mavenCoordToPath(lib.getString("name"))
                val baseUrl = lib.optString("url", "https://libraries.minecraft.net/").trimEnd('/') + "/"
                if (path.isNotBlank() && seenPaths.add("libraries/$path")) {
                    libraries += DownloadArtifact(
                        key = "lib:$path",
                        relativePath = "libraries/$path",
                        url = baseUrl + path,
                        sha1 = "",
                        sizeBytes = 0L,
                        stage = "libraries"
                    )
                }
            }

            // Native classifiers (e.g. natives-linux, natives-linux-${arch})
            val nativesMap = lib.optJSONObject("natives")
            val classifiers = downloads?.optJSONObject("classifiers")
            if (nativesMap != null && classifiers != null) {
                val keyTemplate = nativesMap.optString(targetOs)
                if (keyTemplate.isNotBlank()) {
                    val classifierKey = keyTemplate.replace("\${arch}", targetArch)
                    val clsObj = classifiers.optJSONObject(classifierKey)
                        ?: classifiers.optJSONObject("natives-$targetOs")
                    if (clsObj != null && clsObj.has("url")) {
                        val path = clsObj.optString("path")
                        if (path.isNotBlank() && seenPaths.add("natives_jar:$path")) {
                            natives += DownloadArtifact(
                                key = "native:$path",
                                relativePath = "libraries/$path",
                                url = clsObj.getString("url"),
                                sha1 = clsObj.optString("sha1", ""),
                                sizeBytes = clsObj.optLong("size", 0L),
                                stage = "natives",
                                isNative = true
                            )
                        }
                    }
                }
            }
        }

        // 5. Loader Maven Libraries (Fabric / Quilt)
        val loaderLibraries = mutableListOf<DownloadArtifact>()
        if (loaderJsonObj != null) {
            val lArr = loaderJsonObj.optJSONArray("libraries") ?: JSONArray()
            for (i in 0 until lArr.length()) {
                val lib = lArr.getJSONObject(i)
                val name = lib.optString("name")
                val path = mavenCoordToPath(name)
                val baseUrl = lib.optString("url", "https://maven.fabricmc.net/").trimEnd('/') + "/"
                if (path.isNotBlank() && seenPaths.add("libraries/$path")) {
                    loaderLibraries += DownloadArtifact(
                        key = "loader:$path",
                        relativePath = "libraries/$path",
                        url = baseUrl + path,
                        sha1 = lib.optString("sha1", ""),
                        sizeBytes = lib.optLong("size", 0L),
                        stage = "loader"
                    )
                }
            }
        }

        // 6. Game arguments (supports both legacy `minecraftArguments` and 1.13+ `arguments.game`)
        val gameArgs = parseGameArguments(json)

        // 7. Full Classpath (loader libs + Mojang libs + client JAR)
        val classpath = buildList {
            loaderLibraries.forEach { add(it.relativePath) }
            libraries.forEach { add(it.relativePath) }
            add(clientArtifact.relativePath)
        }

        return MinecraftInstallPlan(
            versionId = effectiveId,
            baseVersionId = baseId,
            loader = loader,
            loaderVersion = loaderVersion,
            mainClass = mainClass,
            javaMajor = javaMajor,
            assetIndexId = assetIndexId,
            assetIndexUrl = assetIndexUrl,
            assetIndexSha1 = assetIndexSha1,
            assetIndexSize = assetIndexSize,
            clientArtifact = clientArtifact,
            loggingArtifact = loggingArtifact,
            libraries = libraries,
            natives = natives,
            loaderLibraries = loaderLibraries,
            classpathEntries = classpath,
            gameArguments = gameArgs,
            rawVersionJson = baseVersionJson,
            rawLoaderJson = loaderProfileJson
        )
    }

    /**
     * Parses ALL asset objects inside an official Mojang asset index JSON.
     * Every object maps to https://resources.download.minecraft.net/<first2>/<sha1>
     * and local path assets/objects/<first2>/<sha1>.
     */
    fun parseAssetObjects(assetIndexJson: String): List<DownloadArtifact> {
        val objects = JSONObject(assetIndexJson).optJSONObject("objects") ?: return emptyList()
        val seenHashes = mutableSetOf<String>()
        val result = ArrayList<DownloadArtifact>(objects.length())
        val keys = objects.keys()
        while (keys.hasNext()) {
            val logicalName = keys.next()
            val entry = objects.optJSONObject(logicalName) ?: continue
            val hash = entry.optString("hash").lowercase()
            val size = entry.optLong("size", 0L)
            if (hash.length == 40 && seenHashes.add(hash)) {
                val prefix = hash.take(2)
                result += DownloadArtifact(
                    key = "asset:$hash",
                    relativePath = "assets/objects/$prefix/$hash",
                    url = "https://resources.download.minecraft.net/$prefix/$hash",
                    sha1 = hash,
                    sizeBytes = size,
                    stage = "assets"
                )
            }
        }
        return result
    }

    private fun parseGameArguments(json: JSONObject): List<String> {
        val legacy = json.optString("minecraftArguments")
        if (legacy.isNotBlank()) {
            return legacy.split(Regex("\\s+")).filter { it.isNotBlank() }
        }
        val arr = json.optJSONObject("arguments")?.optJSONArray("game") ?: return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val item = arr.opt(i)
                if (item is String) add(item)
            }
        }
    }

    private fun isRuleAllowed(rules: JSONArray?, targetOs: String, targetArch: String): Boolean {
        if (rules == null || rules.length() == 0) return true
        var allowed = false
        for (i in 0 until rules.length()) {
            val rule = rules.getJSONObject(i)
            val action = rule.optString("action", "allow")
            val osObj = rule.optJSONObject("os")
            val matchesOs = if (osObj == null) {
                true
            } else {
                val name = osObj.optString("name")
                val arch = osObj.optString("arch")
                val nameOk = name.isBlank() || name.equals(targetOs, ignoreCase = true)
                val archOk = arch.isBlank() ||
                    (targetArch == "64" && (arch.contains("64") || arch.equals("x86_64", true) || arch.equals("arm64", true))) ||
                    (targetArch == "32" && arch.contains("86") && !arch.contains("64"))
                nameOk && archOk
            }
            val featuresObj = rule.optJSONObject("features")
            val matchesFeatures = featuresObj == null || featuresObj.length() == 0
            if (matchesOs && matchesFeatures) {
                allowed = action == "allow"
            }
        }
        return allowed
    }

    fun mavenCoordToPath(coord: String): String {
        val parts = coord.trim().split(":")
        if (parts.size < 3) return ""
        val group = parts[0].replace('.', '/')
        val artifact = parts[1]
        val version = parts[2]
        val classifier = parts.getOrNull(3)?.substringBefore('@')
        val ext = coord.substringAfter('@', "jar").ifBlank { "jar" }
        val fileName = if (!classifier.isNullOrBlank()) {
            "$artifact-$version-$classifier.$ext"
        } else {
            "$artifact-$version.$ext"
        }
        return "$group/$artifact/$version/$fileName"
    }

    /**
     * Real integrity inspection: NEVER marks a version "complete" if only the ~40 MB client JAR exists.
     */
    fun inspectVersionIntegrity(versionId: String): VersionInstallStatus {
        val dir = files.versionDir(versionId)
        val clientJar = files.versionClientJar(versionId)
        val hasClientJar = clientJar.exists() && clientJar.length() > 0L
        val markerFile = files.versionCompleteMarker(versionId)
        if (!markerFile.exists()) {
            val dirSize = if (dir.exists()) files.directorySizeBytes(dir) else 0L
            return VersionInstallStatus(
                versionId = versionId,
                isComplete = false,
                hasClientJar = hasClientJar,
                hasAssetIndex = false,
                verifiedFiles = if (hasClientJar) 1 else 0,
                totalFiles = 0,
                totalSizeBytes = dirSize,
                loader = "VANILLA",
                mainClass = "net.minecraft.client.main.Main",
                assetIndexId = ""
            )
        }
        return runCatching {
            val m = JSONObject(markerFile.readText())
            val assetIndexId = m.optString("assetIndexId", "")
            val hasAssetIndex = assetIndexId.isNotBlank() && files.assetIndexFile(assetIndexId).exists()
            val totalFiles = m.optInt("totalFiles", 0)
            val totalBytes = m.optLong("totalBytes", 0L)
            val complete = m.optBoolean("complete", false) && hasClientJar && hasAssetIndex && totalFiles > 10
            VersionInstallStatus(
                versionId = versionId,
                isComplete = complete,
                hasClientJar = hasClientJar,
                hasAssetIndex = hasAssetIndex,
                verifiedFiles = m.optInt("verifiedFiles", 0),
                totalFiles = totalFiles,
                totalSizeBytes = if (totalBytes > 0L) totalBytes else files.directorySizeBytes(dir),
                loader = m.optString("loader", "VANILLA"),
                mainClass = m.optString("mainClass", "net.minecraft.client.main.Main"),
                assetIndexId = assetIndexId
            )
        }.getOrElse {
            VersionInstallStatus(versionId, false, hasClientJar, false, 0, 0, 0L, "VANILLA", "net.minecraft.client.main.Main", "")
        }
    }

    fun scanInstalledVersionIds(): Set<String> {
        val dir = files.versionsDir
        if (!dir.exists()) return emptySet()
        return dir.listFiles()
            ?.filter { it.isDirectory && inspectVersionIntegrity(it.name).isComplete }
            ?.map { it.name }
            ?.toSet()
            ?: emptySet()
    }

    companion object {
        const val MOJANG_MANIFEST_URL = "https://piston-meta.mojang.com/mc/game/version_manifest_v2.json"
        const val USER_AGENT = "GOPAL-GAMES-Launcher/1.0.0 (Android)"
    }
}
