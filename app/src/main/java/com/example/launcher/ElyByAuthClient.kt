package com.example.launcher

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.UUID

data class ElyByAuthResult(
    val accessToken: String,
    val clientToken: String,
    val playerName: String,
    val uuid: String
)

/**
 * Official Ely.by Yggdrasil-compatible authentication client.
 * - Uses HTTPS exclusively against https://authserver.ely.by.
 * - Never persists raw passwords on disk or in logs.
 * - Note: Ely.by accounts are separate from official Microsoft/Mojang ownership
 *   and do not grant access to official Microsoft-authenticated servers.
 */
class ElyByAuthClient(private val okHttp: OkHttpClient) {

    private val jsonType = "application/json; charset=utf-8".toMediaType()

    suspend fun authenticate(usernameOrEmail: String, password: String): Result<ElyByAuthResult> =
        withContext(Dispatchers.IO) {
            runCatching {
                val user = usernameOrEmail.trim()
                require(user.isNotBlank()) { "Enter your Ely.by email or username." }
                require(password.isNotBlank()) { "Enter your Ely.by password." }
                val clientToken = UUID.randomUUID().toString()
                val payload = JSONObject().apply {
                    put("username", user)
                    put("password", password)
                    put("clientToken", clientToken)
                    put("requestUser", false)
                }
                val req = Request.Builder()
                    .url("$BASE_URL/auth/authenticate")
                    .post(payload.toString().toRequestBody(jsonType))
                    .build()
                okHttp.newCall(req).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    val json = if (body.isNotBlank()) runCatching { JSONObject(body) }.getOrNull() else null
                    if (!resp.isSuccessful) {
                        val msg = json?.optString("errorMessage")?.takeIf { it.isNotBlank() }
                            ?: "Ely.by login failed (HTTP ${resp.code})"
                        error(msg)
                    }
                    requireNotNull(json) { "Empty response from Ely.by authserver." }
                    val profile = json.getJSONObject("selectedProfile")
                    ElyByAuthResult(
                        accessToken = json.getString("accessToken"),
                        clientToken = json.optString("clientToken", clientToken),
                        playerName = profile.getString("name"),
                        uuid = profile.getString("id")
                    )
                }
            }
        }

    suspend fun refresh(accessToken: String, clientToken: String): Result<ElyByAuthResult> =
        withContext(Dispatchers.IO) {
            runCatching {
                val payload = JSONObject().apply {
                    put("accessToken", accessToken)
                    put("clientToken", clientToken)
                }
                val req = Request.Builder()
                    .url("$BASE_URL/auth/refresh")
                    .post(payload.toString().toRequestBody(jsonType))
                    .build()
                okHttp.newCall(req).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    val json = if (body.isNotBlank()) runCatching { JSONObject(body) }.getOrNull() else null
                    if (!resp.isSuccessful || json == null) {
                        error(json?.optString("errorMessage", "Refresh failed") ?: "HTTP ${resp.code}")
                    }
                    val profile = json.getJSONObject("selectedProfile")
                    ElyByAuthResult(
                        accessToken = json.getString("accessToken"),
                        clientToken = json.optString("clientToken", clientToken),
                        playerName = profile.getString("name"),
                        uuid = profile.getString("id")
                    )
                }
            }
        }

    suspend fun signOut(accessToken: String, clientToken: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val payload = JSONObject().apply {
                    put("accessToken", accessToken)
                    put("clientToken", clientToken)
                }
                val req = Request.Builder()
                    .url("$BASE_URL/auth/invalidate")
                    .post(payload.toString().toRequestBody(jsonType))
                    .build()
                okHttp.newCall(req).execute().use { }
            }
        }

    companion object {
        const val BASE_URL = "https://authserver.ely.by"
    }
}
