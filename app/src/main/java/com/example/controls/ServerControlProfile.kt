package com.example.controls

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

data class ServerControlProfile(
    val id: String = "srv_${UUID.randomUUID().toString().take(8)}",
    val serverName: String,
    val serverAddress: String,
    val hudLayoutId: String = "preset_pvp",
    val activeComboIds: List<String> = emptyList(),
    val timingMultiplier: Float = 1.0f,
    val holdDurationOverrideMs: Long? = null,
    val macrosAllowedByServer: Boolean = false,
    val manualInputOnly: Boolean = true,
    val notes: String = "Verify server rules before enabling any combo sequence."
)

/**
 * Stores per-server HUD, keybind, combo, and timing preferences.
 * Never bypasses anti-cheat or claims universal server permission for macros.
 */
class ServerControlProfileStore(private val configDir: File) {

    private val storeFile: File get() = File(configDir, "server_profiles.json")

    private val _profiles = MutableStateFlow<List<ServerControlProfile>>(emptyList())
    val profiles: StateFlow<List<ServerControlProfile>> = _profiles.asStateFlow()

    private val _activeProfileId = MutableStateFlow<String?>(null)
    val activeProfileId: StateFlow<String?> = _activeProfileId.asStateFlow()

    init {
        load()
    }

    fun activeProfile(): ServerControlProfile? =
        _profiles.value.firstOrNull { it.id == _activeProfileId.value }

    fun setActiveProfile(id: String?) {
        _activeProfileId.value = id
        persist()
    }

    fun upsert(profile: ServerControlProfile) {
        val exists = _profiles.value.any { it.id == profile.id }
        _profiles.value = if (exists) {
            _profiles.value.map { if (it.id == profile.id) profile else it }
        } else {
            _profiles.value + profile
        }
        persist()
    }

    fun delete(id: String) {
        _profiles.value = _profiles.value.filterNot { it.id == id }
        if (_activeProfileId.value == id) _activeProfileId.value = null
        persist()
    }

    /**
     * Suggests a conservative action timing multiplier from measured TCP ping latency.
     */
    fun recommendTimingMultiplier(latencyMs: Int?): Pair<Float, String> = when {
        latencyMs == null -> 1.15f to "Latency unknown — using conservative 1.15x spacing."
        latencyMs <= 50 -> 1.0f to "Low ping (${latencyMs}ms) — standard 1.0x timing recommended."
        latencyMs <= 120 -> 1.25f to "Moderate ping (${latencyMs}ms) — 1.25x spacing helps avoid dropped swaps."
        latencyMs <= 220 -> 1.5f to "High ping (${latencyMs}ms) — 1.5x spacing recommended."
        else -> 1.8f to "Very high ping (${latencyMs}ms) — 1.8x spacing + prefer manual input."
    }

    private fun load() {
        if (!storeFile.exists()) return
        runCatching {
            val root = JSONObject(storeFile.readText())
            _activeProfileId.value = root.optString("activeProfileId").takeIf { it.isNotBlank() }
            val arr = root.optJSONArray("profiles") ?: JSONArray()
            _profiles.value = buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val combos = o.optJSONArray("activeComboIds") ?: JSONArray()
                    val comboList = (0 until combos.length()).map { combos.optString(it) }.filter { it.isNotBlank() }
                    add(
                        ServerControlProfile(
                            id = o.optString("id"),
                            serverName = o.optString("serverName", "Server"),
                            serverAddress = o.optString("serverAddress", ""),
                            hudLayoutId = o.optString("hudLayoutId", "preset_pvp"),
                            activeComboIds = comboList,
                            timingMultiplier = o.optDouble("timingMultiplier", 1.0).toFloat().coerceIn(0.5f, 3.0f),
                            holdDurationOverrideMs = if (o.has("holdDurationOverrideMs") && !o.isNull("holdDurationOverrideMs"))
                                o.optLong("holdDurationOverrideMs") else null,
                            macrosAllowedByServer = o.optBoolean("macrosAllowedByServer", false),
                            manualInputOnly = o.optBoolean("manualInputOnly", true),
                            notes = o.optString("notes", "")
                        )
                    )
                }
            }
        }
    }

    private fun persist() {
        runCatching {
            configDir.mkdirs()
            val arr = JSONArray()
            _profiles.value.forEach { p ->
                arr.put(
                    JSONObject().apply {
                        put("id", p.id)
                        put("serverName", p.serverName)
                        put("serverAddress", p.serverAddress)
                        put("hudLayoutId", p.hudLayoutId)
                        put("activeComboIds", JSONArray(p.activeComboIds))
                        put("timingMultiplier", p.timingMultiplier.toDouble())
                        if (p.holdDurationOverrideMs != null) put("holdDurationOverrideMs", p.holdDurationOverrideMs)
                        put("macrosAllowedByServer", p.macrosAllowedByServer)
                        put("manualInputOnly", p.manualInputOnly)
                        put("notes", p.notes)
                    }
                )
            }
            storeFile.writeText(
                JSONObject()
                    .put("activeProfileId", _activeProfileId.value ?: "")
                    .put("profiles", arr)
                    .toString()
            )
        }
    }
}
