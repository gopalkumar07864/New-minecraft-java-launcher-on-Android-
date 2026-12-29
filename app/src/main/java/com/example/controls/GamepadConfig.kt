package com.example.controls

import android.view.InputDevice
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import java.io.File

data class ConnectedInputDevice(
    val id: Int,
    val name: String,
    val category: String // "Gamepad", "Keyboard", "Mouse", "Other"
)

data class GamepadConfig(
    val deadzone: Float = 0.15f,
    val stickLookSensitivity: Float = 14.0f,
    val mouseSensitivity: Float = 1.0f,
    val scrollSensitivity: Float = 1.0f,
    val invertY: Boolean = false,
    val buttonJumpKey: String = "KEY_SPACE",
    val buttonAttackKey: String = "BTN_LEFT",
    val buttonUseKey: String = "BTN_RIGHT",
    val buttonSneakKey: String = "KEY_SHIFT",
    val buttonInventoryKey: String = "KEY_E"
)

/**
 * Manages real Android InputDevice discovery and persistent gamepad/keyboard/mouse tuning.
 */
class GamepadConfigStore(private val configDir: File) {

    private val storeFile: File get() = File(configDir, "gamepad_config.json")

    private val _config = MutableStateFlow(GamepadConfig())
    val config: StateFlow<GamepadConfig> = _config.asStateFlow()

    init {
        load()
    }

    fun update(transform: (GamepadConfig) -> GamepadConfig) {
        _config.value = transform(_config.value)
        persist()
    }

    fun scanConnectedDevices(): List<ConnectedInputDevice> {
        return runCatching {
            InputDevice.getDeviceIds().toList().mapNotNull { id ->
                val dev = InputDevice.getDevice(id) ?: return@mapNotNull null
                if (dev.isVirtual) return@mapNotNull null
                val sources = dev.sources
                val category = when {
                    (sources and InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD ||
                        (sources and InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK -> "Gamepad"
                    (sources and InputDevice.SOURCE_MOUSE) == InputDevice.SOURCE_MOUSE -> "Mouse"
                    (sources and InputDevice.SOURCE_KEYBOARD) == InputDevice.SOURCE_KEYBOARD &&
                        dev.keyboardType == InputDevice.KEYBOARD_TYPE_ALPHABETIC -> "Keyboard"
                    else -> return@mapNotNull null
                }
                ConnectedInputDevice(id = id, name = dev.name.ifBlank { category }, category = category)
            }
        }.getOrDefault(emptyList())
    }

    private fun load() {
        if (!storeFile.exists()) return
        runCatching {
            val o = JSONObject(storeFile.readText())
            _config.value = GamepadConfig(
                deadzone = o.optDouble("deadzone", 0.15).toFloat().coerceIn(0.05f, 0.45f),
                stickLookSensitivity = o.optDouble("stickLookSensitivity", 14.0).toFloat().coerceIn(2f, 40f),
                mouseSensitivity = o.optDouble("mouseSensitivity", 1.0).toFloat().coerceIn(0.2f, 4f),
                scrollSensitivity = o.optDouble("scrollSensitivity", 1.0).toFloat().coerceIn(0.2f, 4f),
                invertY = o.optBoolean("invertY", false),
                buttonJumpKey = o.optString("buttonJumpKey", "KEY_SPACE"),
                buttonAttackKey = o.optString("buttonAttackKey", "BTN_LEFT"),
                buttonUseKey = o.optString("buttonUseKey", "BTN_RIGHT"),
                buttonSneakKey = o.optString("buttonSneakKey", "KEY_SHIFT"),
                buttonInventoryKey = o.optString("buttonInventoryKey", "KEY_E")
            )
        }
    }

    private fun persist() {
        runCatching {
            configDir.mkdirs()
            val c = _config.value
            storeFile.writeText(
                JSONObject().apply {
                    put("deadzone", c.deadzone.toDouble())
                    put("stickLookSensitivity", c.stickLookSensitivity.toDouble())
                    put("mouseSensitivity", c.mouseSensitivity.toDouble())
                    put("scrollSensitivity", c.scrollSensitivity.toDouble())
                    put("invertY", c.invertY)
                    put("buttonJumpKey", c.buttonJumpKey)
                    put("buttonAttackKey", c.buttonAttackKey)
                    put("buttonUseKey", c.buttonUseKey)
                    put("buttonSneakKey", c.buttonSneakKey)
                    put("buttonInventoryKey", c.buttonInventoryKey)
                }.toString()
            )
        }
    }
}
