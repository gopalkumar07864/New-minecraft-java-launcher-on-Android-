package com.example.controls

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

enum class HudButtonMode(val label: String) {
    HOLD("Hold"),
    TOGGLE("Toggle"),
    TAP("Tap"),
    COMBO("PvP Combo")
}

data class HudControlSpec(
    val id: String = UUID.randomUUID().toString().take(8),
    val label: String,
    /** Primary key/mouse IDs separated by '+' for chords (e.g. "KEY_W", "KEY_SHIFT+KEY_W", "HOTBAR_4", "BTN_LEFT"). */
    val keyBinding: String,
    val xFraction: Float,
    val yFraction: Float,
    val widthDp: Float = 54f,
    val heightDp: Float = 54f,
    val opacity: Float = 0.88f,
    val bgColorHex: String = "#0A160D",
    val borderColorHex: String = "#00FF55",
    val textColorHex: String = "#FFFFFF",
    val visible: Boolean = true,
    val mode: HudButtonMode = HudButtonMode.HOLD,
    val comboId: String? = null
) {
    fun bindingTokens(): List<String> = keyBinding
        .split('+')
        .map { it.trim().uppercase() }
        .filter { it.isNotBlank() }
}

data class HudLayoutProfile(
    val id: String,
    val name: String,
    val isBuiltIn: Boolean = false,
    val buttons: List<HudControlSpec>
)

data class HudConflict(
    val binding: String,
    val buttonLabels: List<String>
)

/**
 * Persistent multi-layout custom HUD editor store.
 * Saves to filesDir/gopal_configs/hud_layouts.json so layouts survive app restarts.
 */
class HudLayoutEngine(private val configDir: File) {

    private val storeFile: File get() = File(configDir, "hud_layouts.json")

    private val _layouts = MutableStateFlow<List<HudLayoutProfile>>(emptyList())
    val layouts: StateFlow<List<HudLayoutProfile>> = _layouts.asStateFlow()

    private val _activeLayoutId = MutableStateFlow("preset_standard")
    val activeLayoutId: StateFlow<String> = _activeLayoutId.asStateFlow()

    init {
        loadOrSeed()
    }

    fun activeLayout(): HudLayoutProfile {
        val id = _activeLayoutId.value
        return _layouts.value.firstOrNull { it.id == id }
            ?: _layouts.value.firstOrNull()
            ?: builtInLayouts().first()
    }

    fun setActiveLayout(layoutId: String) {
        if (_layouts.value.any { it.id == layoutId }) {
            _activeLayoutId.value = layoutId
            persist()
        }
    }

    fun createLayout(name: String, copyFromActive: Boolean = true): HudLayoutProfile {
        val base = if (copyFromActive) activeLayout().buttons.map { it.copy(id = newId()) } else defaultStandardButtons()
        val created = HudLayoutProfile(
            id = "custom_${newId()}",
            name = name.trim().ifBlank { "Custom ${_layouts.value.size + 1}" },
            isBuiltIn = false,
            buttons = base
        )
        _layouts.value = _layouts.value + created
        _activeLayoutId.value = created.id
        persist()
        return created
    }

    fun duplicateLayout(layoutId: String): HudLayoutProfile? {
        val src = _layouts.value.firstOrNull { it.id == layoutId } ?: return null
        val dup = HudLayoutProfile(
            id = "custom_${newId()}",
            name = "${src.name} Copy",
            isBuiltIn = false,
            buttons = src.buttons.map { it.copy(id = newId()) }
        )
        _layouts.value = _layouts.value + dup
        _activeLayoutId.value = dup.id
        persist()
        return dup
    }

    fun deleteLayout(layoutId: String): Boolean {
        val target = _layouts.value.firstOrNull { it.id == layoutId } ?: return false
        if (target.isBuiltIn) return false
        val remaining = _layouts.value.filterNot { it.id == layoutId }
        _layouts.value = remaining
        if (_activeLayoutId.value == layoutId) {
            _activeLayoutId.value = remaining.firstOrNull()?.id ?: "preset_standard"
        }
        persist()
        return true
    }

    fun renameLayout(layoutId: String, newName: String) {
        val clean = newName.trim()
        if (clean.isBlank()) return
        _layouts.value = _layouts.value.map {
            if (it.id == layoutId) it.copy(name = clean) else it
        }
        persist()
    }

    fun updateButton(buttonId: String, transform: (HudControlSpec) -> HudControlSpec) {
        updateActiveButtons { list -> list.map { if (it.id == buttonId) transform(it) else it } }
    }

    fun moveButton(buttonId: String, dxFraction: Float, dyFraction: Float) {
        updateButton(buttonId) {
            it.copy(
                xFraction = (it.xFraction + dxFraction).coerceIn(0.03f, 0.97f),
                yFraction = (it.yFraction + dyFraction).coerceIn(0.06f, 0.94f)
            )
        }
    }

    fun addButton(spec: HudControlSpec) {
        updateActiveButtons { it + spec }
    }

    fun duplicateButton(buttonId: String): HudControlSpec? {
        val src = activeLayout().buttons.firstOrNull { it.id == buttonId } ?: return null
        val dup = src.copy(
            id = newId(),
            label = src.label,
            xFraction = (src.xFraction + 0.06f).coerceIn(0.05f, 0.95f),
            yFraction = (src.yFraction + 0.06f).coerceIn(0.08f, 0.92f)
        )
        addButton(dup)
        return dup
    }

    fun removeButton(buttonId: String) {
        updateActiveButtons { list -> list.filterNot { it.id == buttonId } }
    }

    fun resetActiveLayoutToBuiltIn() {
        val active = activeLayout()
        val builtIn = builtInLayouts().firstOrNull { it.id == active.id }
        val replacement = builtIn?.buttons ?: defaultStandardButtons()
        updateActiveButtons { replacement }
    }

    fun detectConflicts(layout: HudLayoutProfile = activeLayout()): List<HudConflict> {
        val map = linkedMapOf<String, MutableList<String>>()
        layout.buttons.filter { it.visible && it.mode != HudButtonMode.COMBO }.forEach { btn ->
            val key = btn.keyBinding.trim().uppercase()
            if (key.isNotBlank()) {
                map.getOrPut(key) { mutableListOf() }.add(btn.label)
            }
        }
        return map.filter { it.value.size > 1 }.map { HudConflict(it.key, it.value) }
    }

    fun exportLayoutJson(layout: HudLayoutProfile = activeLayout()): String {
        return layoutToJson(layout).toString(2)
    }

    fun importLayoutJson(rawJson: String): Result<HudLayoutProfile> = runCatching {
        val obj = JSONObject(rawJson)
        val parsed = jsonToLayout(obj)
        val imported = parsed.copy(id = "custom_${newId()}", isBuiltIn = false)
        _layouts.value = _layouts.value + imported
        _activeLayoutId.value = imported.id
        persist()
        imported
    }

    private fun updateActiveButtons(transform: (List<HudControlSpec>) -> List<HudControlSpec>) {
        val id = activeLayout().id
        _layouts.value = _layouts.value.map { profile ->
            if (profile.id == id) profile.copy(buttons = transform(profile.buttons)) else profile
        }
        persist()
    }

    private fun loadOrSeed() {
        val defaults = builtInLayouts()
        if (!storeFile.exists()) {
            _layouts.value = defaults
            _activeLayoutId.value = defaults.first().id
            return
        }
        val parsed = runCatching {
            val root = JSONObject(storeFile.readText())
            val activeId = root.optString("activeLayoutId", "preset_standard")
            val arr = root.optJSONArray("layouts") ?: JSONArray()
            val list = buildList {
                for (i in 0 until arr.length()) {
                    add(jsonToLayout(arr.getJSONObject(i)))
                }
            }
            activeId to list
        }.getOrNull()

        if (parsed == null || parsed.second.isEmpty()) {
            _layouts.value = defaults
            _activeLayoutId.value = "preset_standard"
        } else {
            val existingIds = parsed.second.map { it.id }.toSet()
            val merged = parsed.second + defaults.filterNot { it.id in existingIds }
            _layouts.value = merged
            _activeLayoutId.value = if (merged.any { it.id == parsed.first }) parsed.first else merged.first().id
        }
    }

    private fun persist() {
        runCatching {
            configDir.mkdirs()
            val root = JSONObject()
            root.put("activeLayoutId", _activeLayoutId.value)
            val arr = JSONArray()
            _layouts.value.forEach { arr.put(layoutToJson(it)) }
            root.put("layouts", arr)
            storeFile.writeText(root.toString())
        }
    }

    private fun layoutToJson(profile: HudLayoutProfile): JSONObject {
        val obj = JSONObject()
        obj.put("id", profile.id)
        obj.put("name", profile.name)
        obj.put("isBuiltIn", profile.isBuiltIn)
        val arr = JSONArray()
        profile.buttons.forEach { b ->
            arr.put(
                JSONObject().apply {
                    put("id", b.id)
                    put("label", b.label)
                    put("keyBinding", b.keyBinding)
                    put("xFraction", b.xFraction.toDouble())
                    put("yFraction", b.yFraction.toDouble())
                    put("widthDp", b.widthDp.toDouble())
                    put("heightDp", b.heightDp.toDouble())
                    put("opacity", b.opacity.toDouble())
                    put("bgColorHex", b.bgColorHex)
                    put("borderColorHex", b.borderColorHex)
                    put("textColorHex", b.textColorHex)
                    put("visible", b.visible)
                    put("mode", b.mode.name)
                    if (b.comboId != null) put("comboId", b.comboId)
                }
            )
        }
        obj.put("buttons", arr)
        return obj
    }

    private fun jsonToLayout(obj: JSONObject): HudLayoutProfile {
        val arr = obj.optJSONArray("buttons") ?: JSONArray()
        val buttons = buildList {
            for (i in 0 until arr.length()) {
                val b = arr.getJSONObject(i)
                add(
                    HudControlSpec(
                        id = b.optString("id", newId()),
                        label = b.optString("label", "BTN").take(12),
                        keyBinding = b.optString("keyBinding", "KEY_SPACE"),
                        xFraction = b.optDouble("xFraction", 0.5).toFloat().coerceIn(0.03f, 0.97f),
                        yFraction = b.optDouble("yFraction", 0.5).toFloat().coerceIn(0.06f, 0.94f),
                        widthDp = b.optDouble("widthDp", 54.0).toFloat().coerceIn(36f, 120f),
                        heightDp = b.optDouble("heightDp", 54.0).toFloat().coerceIn(36f, 120f),
                        opacity = b.optDouble("opacity", 0.88).toFloat().coerceIn(0.2f, 1f),
                        bgColorHex = b.optString("bgColorHex", "#0A160D"),
                        borderColorHex = b.optString("borderColorHex", "#00FF55"),
                        textColorHex = b.optString("textColorHex", "#FFFFFF"),
                        visible = b.optBoolean("visible", true),
                        mode = runCatching { HudButtonMode.valueOf(b.optString("mode", "HOLD")) }
                            .getOrDefault(HudButtonMode.HOLD),
                        comboId = b.optString("comboId").takeIf { it.isNotBlank() }
                    )
                )
            }
        }
        return HudLayoutProfile(
            id = obj.optString("id", "custom_${newId()}"),
            name = obj.optString("name", "Imported Layout"),
            isBuiltIn = obj.optBoolean("isBuiltIn", false),
            buttons = buttons
        )
    }

    private fun newId(): String = UUID.randomUUID().toString().take(8)

    companion object {
        val AVAILABLE_BINDINGS: List<String> = listOf(
            "KEY_W", "KEY_A", "KEY_S", "KEY_D", "KEY_SPACE",
            "KEY_SHIFT", "KEY_CTRL", "KEY_ALT",
            "KEY_E", "KEY_Q", "KEY_F", "KEY_T", "KEY_ESC", "KEY_F3", "KEY_F5",
            "BTN_LEFT", "BTN_RIGHT", "BTN_MIDDLE",
            "HOTBAR_1", "HOTBAR_2", "HOTBAR_3", "HOTBAR_4", "HOTBAR_5",
            "HOTBAR_6", "HOTBAR_7", "HOTBAR_8", "HOTBAR_9"
        )

        private fun defaultStandardButtons() = listOf(
            HudControlSpec("up", "W", "KEY_W", 0.14f, 0.50f),
            HudControlSpec("left", "A", "KEY_A", 0.08f, 0.67f),
            HudControlSpec("down", "S", "KEY_S", 0.14f, 0.83f),
            HudControlSpec("right", "D", "KEY_D", 0.20f, 0.67f),
            HudControlSpec("sprint", "SPR", "KEY_CTRL", 0.08f, 0.34f, 48f, 48f, mode = HudButtonMode.TOGGLE),
            HudControlSpec("sneak", "SNK", "KEY_SHIFT", 0.28f, 0.83f, 50f, 50f, mode = HudButtonMode.TOGGLE),
            HudControlSpec("jump", "JMP", "KEY_SPACE", 0.89f, 0.72f, 58f, 58f),
            HudControlSpec("attack", "ATK", "BTN_LEFT", 0.78f, 0.56f, 58f, 58f, borderColorHex = "#FF4D4D"),
            HudControlSpec("use", "USE", "BTN_RIGHT", 0.89f, 0.44f, 56f, 56f, borderColorHex = "#44DDFF"),
            HudControlSpec("inv", "INV", "KEY_E", 0.76f, 0.84f, 48f, 48f, mode = HudButtonMode.TAP),
            HudControlSpec("drop", "Q", "KEY_Q", 0.66f, 0.84f, 48f, 48f, mode = HudButtonMode.TAP),
            HudControlSpec("swap", "F", "KEY_F", 0.89f, 0.26f, 48f, 48f, mode = HudButtonMode.TAP)
        )

        private fun pvpButtons(competitive: Boolean) = listOf(
            HudControlSpec("up", "W", "KEY_W", 0.14f, 0.47f, 56f, 56f),
            HudControlSpec("left", "A", "KEY_A", 0.07f, 0.63f, 54f, 54f),
            HudControlSpec("down", "S", "KEY_S", 0.14f, 0.80f, 54f, 54f),
            HudControlSpec("right", "D", "KEY_D", 0.21f, 0.63f, 54f, 54f),
            HudControlSpec("sprint", "SPR", "KEY_CTRL", 0.14f, 0.28f, 50f, 48f, mode = HudButtonMode.TOGGLE),
            HudControlSpec("sneak", "SNK", "KEY_SHIFT", 0.28f, 0.80f, 48f, 48f, mode = HudButtonMode.HOLD),
            HudControlSpec("attack", "ATK", "BTN_LEFT", 0.80f, 0.30f, 62f, 62f, borderColorHex = "#FF3D57"),
            HudControlSpec("use", "USE", "BTN_RIGHT", 0.90f, 0.46f, 58f, 58f, borderColorHex = "#33CCFF"),
            HudControlSpec("jump", "JMP", "KEY_SPACE", 0.88f, 0.72f, 58f, 58f),
            HudControlSpec("combo_1", "C1", "HOTBAR_4", 0.73f, 0.56f, 52f, 52f, borderColorHex = "#FFB000", mode = HudButtonMode.COMBO, comboId = "tpl_mace_axe"),
            HudControlSpec("combo_2", "C2", "KEY_SHIFT", 0.73f, 0.74f, 50f, 50f, borderColorHex = "#C66BFF", mode = HudButtonMode.COMBO, comboId = "tpl_wtap"),
            HudControlSpec("hb1", "1", "HOTBAR_1", 0.36f, 0.90f, 48f, 48f, mode = HudButtonMode.TAP),
            HudControlSpec("hb2", "2", "HOTBAR_2", 0.44f, 0.90f, 48f, 48f, mode = HudButtonMode.TAP),
            HudControlSpec("hb3", "3", "HOTBAR_3", 0.52f, 0.90f, 48f, 48f, mode = HudButtonMode.TAP),
            HudControlSpec("hb4", "4", "HOTBAR_4", 0.60f, 0.90f, 48f, 48f, mode = HudButtonMode.TAP),
            HudControlSpec("inv", "INV", "KEY_E", 0.90f, 0.16f, 48f, 48f, mode = HudButtonMode.TAP)
        ) + if (competitive) {
            listOf(
                HudControlSpec("hb5", "5", "HOTBAR_5", 0.68f, 0.90f, 48f, 48f, mode = HudButtonMode.TAP),
                HudControlSpec("f3", "F3", "KEY_F3", 0.28f, 0.18f, 48f, 48f, mode = HudButtonMode.TAP),
                HudControlSpec("swap", "F", "KEY_F", 0.80f, 0.16f, 48f, 48f, mode = HudButtonMode.TAP)
            )
        } else {
            emptyList()
        }

        fun builtInLayouts(): List<HudLayoutProfile> = listOf(
            HudLayoutProfile(
                id = "preset_beginner",
                name = "Beginner",
                isBuiltIn = true,
                buttons = listOf(
                    HudControlSpec("up", "W", "KEY_W", 0.15f, 0.54f, 60f, 60f),
                    HudControlSpec("left", "A", "KEY_A", 0.08f, 0.72f, 60f, 60f),
                    HudControlSpec("down", "S", "KEY_S", 0.15f, 0.86f, 60f, 60f),
                    HudControlSpec("right", "D", "KEY_D", 0.22f, 0.72f, 60f, 60f),
                    HudControlSpec("jump", "JMP", "KEY_SPACE", 0.88f, 0.75f, 64f, 64f),
                    HudControlSpec("attack", "ATK", "BTN_LEFT", 0.76f, 0.58f, 60f, 60f, borderColorHex = "#FF4D4D"),
                    HudControlSpec("use", "USE", "BTN_RIGHT", 0.88f, 0.46f, 60f, 60f, borderColorHex = "#44DDFF"),
                    HudControlSpec("inv", "INV", "KEY_E", 0.76f, 0.84f, 52f, 52f, mode = HudButtonMode.TAP)
                )
            ),
            HudLayoutProfile("preset_standard", "Standard", true, defaultStandardButtons()),
            HudLayoutProfile(
                id = "preset_survival",
                name = "Survival",
                isBuiltIn = true,
                buttons = defaultStandardButtons() + listOf(
                    HudControlSpec("chat", "T", "KEY_T", 0.50f, 0.14f, 48f, 48f, mode = HudButtonMode.TAP),
                    HudControlSpec("persp", "F5", "KEY_F5", 0.60f, 0.14f, 48f, 48f, mode = HudButtonMode.TAP)
                )
            ),
            HudLayoutProfile(
                id = "preset_creative",
                name = "Creative",
                isBuiltIn = true,
                buttons = defaultStandardButtons() + listOf(
                    HudControlSpec("fly_down", "DN", "KEY_SHIFT", 0.89f, 0.86f, 52f, 48f, borderColorHex = "#FFB000"),
                    HudControlSpec("pick", "MID", "BTN_MIDDLE", 0.66f, 0.68f, 48f, 48f, borderColorHex = "#C66BFF", mode = HudButtonMode.TAP)
                )
            ),
            HudLayoutProfile("preset_pvp", "PvP", true, pvpButtons(competitive = false)),
            HudLayoutProfile("preset_competitive_pvp", "Competitive PvP", true, pvpButtons(competitive = true)),
            HudLayoutProfile(
                id = "preset_minimal",
                name = "Minimal",
                isBuiltIn = true,
                buttons = listOf(
                    HudControlSpec("up", "W", "KEY_W", 0.13f, 0.56f, 48f, 48f, opacity = 0.55f),
                    HudControlSpec("left", "A", "KEY_A", 0.07f, 0.72f, 48f, 48f, opacity = 0.55f),
                    HudControlSpec("down", "S", "KEY_S", 0.13f, 0.86f, 48f, 48f, opacity = 0.55f),
                    HudControlSpec("right", "D", "KEY_D", 0.19f, 0.72f, 48f, 48f, opacity = 0.55f),
                    HudControlSpec("jump", "JMP", "KEY_SPACE", 0.90f, 0.76f, 50f, 50f, opacity = 0.6f),
                    HudControlSpec("attack", "ATK", "BTN_LEFT", 0.80f, 0.62f, 50f, 50f, opacity = 0.6f),
                    HudControlSpec("use", "USE", "BTN_RIGHT", 0.90f, 0.48f, 50f, 50f, opacity = 0.6f)
                )
            ),
            HudLayoutProfile(
                id = "preset_controller",
                name = "Controller",
                isBuiltIn = true,
                buttons = listOf(
                    HudControlSpec("inv", "INV", "KEY_E", 0.86f, 0.86f, 48f, 48f, opacity = 0.5f, mode = HudButtonMode.TAP),
                    HudControlSpec("chat", "T", "KEY_T", 0.74f, 0.86f, 48f, 48f, opacity = 0.5f, mode = HudButtonMode.TAP),
                    HudControlSpec("f3", "F3", "KEY_F3", 0.14f, 0.86f, 48f, 48f, opacity = 0.5f, mode = HudButtonMode.TAP)
                )
            )
        )
    }
}
