package com.example.launcher

import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

data class PlayerSkinProfile(
    val playerName: String,
    val uuid: String,
    val source: String, // "Mojang", "Ely.by"
    val skinUrl: String?,
    val capeUrl: String?,
    val model: String = "classic", // "classic" | "slim"
    val error: String? = null
)

/**
 * Fetches real Minecraft skin & cape metadata from official Mojang / Ely.by profile APIs
 * and supports skin upload via Mojang Services API when a valid Microsoft access token is active.
 */
class SkinManager(private val okHttp: OkHttpClient) {

    suspend fun fetchProfile(
        playerName: String,
        uuid: String,
        accountType: String
    ): Result<PlayerSkinProfile> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanName = playerName.trim()
            require(cleanName.isNotBlank() && cleanName != "Not Signed In") {
                "Sign in or enter a username to inspect skin/cape."
            }
            val url = when {
                accountType == "elyby" ->
                    "https://skinsystem.ely.by/profile/${encodeSegment(cleanName)}"
                uuid.isNotBlank() ->
                    "https://sessionserver.mojang.com/session/minecraft/profile/${uuid.replace("-", "")}"
                else -> {
                    val lookupUuid = lookupMojangUuid(cleanName)
                        ?: error("No official Mojang profile found for '$cleanName'.")
                    "https://sessionserver.mojang.com/session/minecraft/profile/$lookupUuid"
                }
            }
            val req = Request.Builder().url(url).get().build()
            okHttp.newCall(req).execute().use { resp ->
                if (resp.code == 204 || resp.code == 404) {
                    error("No skin profile found for '$cleanName' on ${if (accountType == "elyby") "Ely.by" else "Mojang"}.")
                }
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful || body.isBlank()) {
                    error("Profile fetch failed (HTTP ${resp.code}).")
                }
                parseTexturesJson(
                    profileJson = JSONObject(body),
                    source = if (accountType == "elyby") "Ely.by" else "Mojang"
                )
            }
        }
    }

    /**
     * Uploads a PNG skin file via official Mojang Services API (requires a real Microsoft MC access token).
     */
    suspend fun uploadMojangSkin(
        minecraftAccessToken: String,
        pngBytes: ByteArray,
        slimModel: Boolean
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            require(minecraftAccessToken.isNotBlank()) {
                "Skin upload requires a valid official Microsoft Minecraft access token."
            }
            require(pngBytes.size in 100..(2 * 1024 * 1024)) {
                "Skin PNG must be between 100 B and 2 MB."
            }
            // Verify PNG magic signature before uploading
            val isPng = pngBytes.size >= 8 &&
                pngBytes[0] == 0x89.toByte() && pngBytes[1] == 0x50.toByte() &&
                pngBytes[2] == 0x4E.toByte() && pngBytes[3] == 0x47.toByte()
            require(isPng) { "Selected file is not a valid PNG image." }

            val multipart = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart("variant", if (slimModel) "slim" else "classic")
                .addFormDataPart(
                    "file",
                    "skin.png",
                    pngBytes.toRequestBody("image/png".toMediaType())
                )
                .build()

            val req = Request.Builder()
                .url("https://api.minecraftservices.com/minecraft/profile/skins")
                .addHeader("Authorization", "Bearer $minecraftAccessToken")
                .post(multipart)
                .build()

            okHttp.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    error("Mojang rejected skin upload (HTTP ${resp.code}).")
                }
            }
        }
    }

    private fun lookupMojangUuid(username: String): String? {
        val req = Request.Builder()
            .url("https://api.mojang.com/users/profiles/minecraft/${encodeSegment(username)}")
            .get()
            .build()
        return okHttp.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@use null
            val body = resp.body?.string().orEmpty()
            if (body.isBlank()) return@use null
            JSONObject(body).optString("id").takeIf { it.isNotBlank() }
        }
    }

    internal fun parseTexturesJson(profileJson: JSONObject, source: String): PlayerSkinProfile {
        val name = profileJson.optString("name", "Player")
        val id = profileJson.optString("id", "")
        var skinUrl: String? = null
        var capeUrl: String? = null
        var model = "classic"
        val props = profileJson.optJSONArray("properties")
        if (props != null) {
            for (i in 0 until props.length()) {
                val p = props.optJSONObject(i) ?: continue
                if (p.optString("name") != "textures") continue
                val rawB64 = p.optString("value")
                if (rawB64.isBlank()) continue
                val decoded = String(Base64.decode(rawB64, Base64.DEFAULT), Charsets.UTF_8)
                val texObj = JSONObject(decoded).optJSONObject("textures") ?: continue
                val skinObj = texObj.optJSONObject("SKIN")
                if (skinObj != null) {
                    skinUrl = validateHttpsUrl(skinObj.optString("url"))
                    model = skinObj.optJSONObject("metadata")?.optString("model", "classic") ?: "classic"
                }
                val capeObj = texObj.optJSONObject("CAPE")
                if (capeObj != null) {
                    capeUrl = validateHttpsUrl(capeObj.optString("url"))
                }
            }
        }
        return PlayerSkinProfile(
            playerName = name,
            uuid = id,
            source = source,
            skinUrl = skinUrl,
            capeUrl = capeUrl,
            model = model
        )
    }

    private fun validateHttpsUrl(url: String): String? {
        val trimmed = url.trim()
        return when {
            trimmed.startsWith("https://", ignoreCase = true) -> trimmed
            trimmed.startsWith("http://textures.minecraft.net/", ignoreCase = true) ->
                "https://" + trimmed.removePrefix("http://")
            else -> null
        }
    }

    private fun encodeSegment(value: String): String =
        java.net.URLEncoder.encode(value, "UTF-8").replace("+", "%20")
}
