package com.example.modmanager

import com.example.core.ModrinthProject
import com.example.core.ModrinthVersionFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder

class ModrinthApiClient(private val okHttp: OkHttpClient) {

    /**
     * Searches real Modrinth public catalog (no API key required).
     * projectType: "mod", "modpack", "resourcepack", "shader"
     */
    suspend fun searchProjects(
        query: String,
        projectType: String,
        loader: String? = null,
        gameVersion: String? = null,
        limit: Int = 20
    ): Result<List<ModrinthProject>> = withContext(Dispatchers.IO) {
        runCatching {
            val facetsList = mutableListOf<String>()
            facetsList += "[\"project_type:$projectType\"]"
            if (!loader.isNullOrBlank() && projectType == "mod" && loader != "minecraft" && loader != "optifine") {
                facetsList += "[\"categories:$loader\"]"
            }
            if (!gameVersion.isNullOrBlank() && gameVersion.matches(Regex("^1\\.\\d+.*"))) {
                facetsList += "[\"versions:$gameVersion\"]"
            }
            val encodedFacets = URLEncoder.encode("[${facetsList.joinToString(",")}]", "UTF-8")
            val encodedQuery = URLEncoder.encode(query.trim(), "UTF-8")
            val url = "https://api.modrinth.com/v2/search?query=$encodedQuery&facets=$encodedFacets&limit=$limit"
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "GOPAL-GAMES-Launcher/1.0.0 (android)")
                .build()
            okHttp.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("Modrinth search returned HTTP ${resp.code}")
                val body = resp.body?.string() ?: error("Empty Modrinth response")
                val hits = JSONObject(body).optJSONArray("hits") ?: JSONArray()
                buildList {
                    for (i in 0 until hits.length()) {
                        val obj = hits.getJSONObject(i)
                        val catArr = obj.optJSONArray("categories") ?: JSONArray()
                        val cats = List(catArr.length()) { idx -> catArr.optString(idx) }.filter { it.isNotBlank() }
                        val verArr = obj.optJSONArray("versions") ?: JSONArray()
                        val vers = List(verArr.length()) { idx -> verArr.optString(idx) }.filter { it.isNotBlank() }
                        add(
                            ModrinthProject(
                                projectId = obj.getString("project_id"),
                                slug = obj.optString("slug", ""),
                                title = obj.getString("title"),
                                description = obj.optString("description", ""),
                                author = obj.optString("author", "Unknown"),
                                projectType = obj.optString("project_type", projectType),
                                downloads = obj.optLong("downloads", 0L),
                                iconUrl = obj.optString("icon_url").takeIf { it.isNotBlank() },
                                categories = cats,
                                latestVersion = obj.optString("latest_version", ""),
                                supportedVersions = vers.takeLast(5)
                            )
                        )
                    }
                }
            }
        }
    }

    suspend fun fetchLatestFile(
        projectId: String,
        loader: String? = null,
        gameVersion: String? = null
    ): Result<ModrinthVersionFile> = withContext(Dispatchers.IO) {
        runCatching {
            val params = mutableListOf<String>()
            if (!loader.isNullOrBlank() && loader != "minecraft" && loader != "optifine") {
                params += "loaders=" + URLEncoder.encode("[\"$loader\"]", "UTF-8")
            }
            if (!gameVersion.isNullOrBlank() && gameVersion.matches(Regex("^1\\.\\d+.*"))) {
                params += "game_versions=" + URLEncoder.encode("[\"$gameVersion\"]", "UTF-8")
            }
            val qs = if (params.isNotEmpty()) "?${params.joinToString("&")}" else ""
            val req = Request.Builder()
                .url("https://api.modrinth.com/v2/project/$projectId/version$qs")
                .header("User-Agent", "GOPAL-GAMES-Launcher/1.0.0 (android)")
                .build()
            okHttp.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("Modrinth version lookup HTTP ${resp.code}")
                val arr = JSONArray(resp.body?.string() ?: "[]")
                if (arr.length() == 0 && params.isNotEmpty()) {
                    // Fallback: fetch any latest version without strict filter
                    return@withContext fetchLatestFile(projectId, null, null)
                }
                if (arr.length() == 0) error("No downloadable files found for this project.")
                val v = arr.getJSONObject(0)
                val files = v.optJSONArray("files") ?: JSONArray()
                if (files.length() == 0) error("Version has no attached files.")
                val fileObj = files.getJSONObject(0)
                val hashes = fileObj.optJSONObject("hashes")
                val loadersArr = v.optJSONArray("loaders") ?: JSONArray()
                val gvArr = v.optJSONArray("game_versions") ?: JSONArray()
                val depsArr = v.optJSONArray("dependencies") ?: JSONArray()
                val reqDeps = buildList {
                    for (i in 0 until depsArr.length()) {
                        val d = depsArr.getJSONObject(i)
                        if (d.optString("dependency_type") == "required") {
                            d.optString("project_id").takeIf { it.isNotBlank() }?.let(::add)
                        }
                    }
                }
                ModrinthVersionFile(
                    versionId = v.getString("id"),
                    versionNumber = v.optString("version_number", "1.0"),
                    fileName = fileObj.getString("filename"),
                    downloadUrl = fileObj.getString("url"),
                    sha1 = hashes?.optString("sha1", "") ?: "",
                    sizeBytes = fileObj.optLong("size", 0L),
                    loaders = List(loadersArr.length()) { loadersArr.optString(it) },
                    gameVersions = List(gvArr.length()) { gvArr.optString(it) },
                    requiredDependencies = reqDeps
                )
            }
        }
    }
}
