package com.example.launcher

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject

data class DeviceCodeResponse(
    val deviceCode: String,
    val userCode: String,
    val verificationUri: String,
    val expiresInSec: Int,
    val intervalSec: Int,
    val message: String
)

/**
 * Real Microsoft OAuth 2.0 Device Code flow.
 * Never collects or stores user passwords and contains zero hardcoded client secrets.
 * Requires the user to provide their own Azure Entra App Registration Client ID.
 */
class MicrosoftAuthClient(private val okHttp: OkHttpClient) {

    suspend fun requestDeviceCode(clientId: String): Result<DeviceCodeResponse> =
        withContext(Dispatchers.IO) {
            runCatching {
                val trimmed = clientId.trim()
                require(trimmed.length >= 8) { "Enter a valid Azure App Client ID first." }
                val form = FormBody.Builder()
                    .add("client_id", trimmed)
                    .add("scope", "XboxLive.signin offline_access")
                    .build()
                val req = Request.Builder()
                    .url("https://login.microsoftonline.com/consumers/oauth2/v2.0/devicecode")
                    .post(form)
                    .build()
                okHttp.newCall(req).execute().use { resp ->
                    val body = resp.body?.string() ?: error("Empty Microsoft OAuth response")
                    val json = JSONObject(body)
                    if (!resp.isSuccessful) {
                        error(json.optString("error_description", "HTTP ${resp.code}"))
                    }
                    DeviceCodeResponse(
                        deviceCode = json.getString("device_code"),
                        userCode = json.getString("user_code"),
                        verificationUri = json.optString("verification_uri", "https://microsoft.com/link"),
                        expiresInSec = json.optInt("expires_in", 900),
                        intervalSec = json.optInt("interval", 5),
                        message = json.optString("message", "")
                    )
                }
            }
        }
}
