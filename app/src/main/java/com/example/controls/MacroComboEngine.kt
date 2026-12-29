package com.example.controls

import com.example.launcher.GameInputBridge
import com.example.launcher.GlfwCodes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

enum class ComboActionType(val displayName: String) {
    HOTBAR_SLOT("Select Hotbar Slot"),
    KEY_DOWN("Key Down"),
    KEY_UP("Key Up"),
    KEY_TAP("Key Tap (Down+Up)"),
    MOUSE_DOWN("Mouse Hold"),
    MOUSE_UP("Mouse Release"),
    MOUSE_CLICK("Mouse Click"),
    SCROLL("Scroll Wheel"),
    DELAY_MS("Wait / Delay")
}

data class ComboActionStep(
    val id: String = UUID.randomUUID().toString().take(8),
    val type: ComboActionType,
    /** Key binding ID ("KEY_W", "BTN_RIGHT", etc.), hotbar slot ("1".."9"), or scroll delta ("1"/"-1"). */
    val target: String,
    val holdDurationMs: Long = 35L,
    val delayAfterMs: Long = 20L,
    val repeatCount: Int = 1
) {
    fun summary(): String = when (type) {
        ComboActionType.HOTBAR_SLOT -> "Slot $target (${delayAfterMs}ms)"
        ComboActionType.DELAY_MS -> "Wait ${holdDurationMs.coerceAtLeast(delayAfterMs)}ms"
        ComboActionType.SCROLL -> "Scroll $target (${delayAfterMs}ms)"
        ComboActionType.KEY_DOWN, ComboActionType.MOUSE_DOWN -> "${type.displayName}: $target (${delayAfterMs}ms)"
        ComboActionType.KEY_UP, ComboActionType.MOUSE_UP -> "${type.displayName}: $target (${delayAfterMs}ms)"
        else -> "${type.displayName}: $target (hold ${holdDurationMs}ms, wait ${delayAfterMs}ms${if (repeatCount > 1) ", x$repeatCount" else ""})"
    }
}

data class PvpComboProfile(
    val id: String = "combo_${UUID.randomUUID().toString().take(8)}",
    val name: String,
    val description: String = "",
    val isTemplate: Boolean = false,
    val steps: List<ComboActionStep>
) {
    fun estimatedDurationMs(): Long = steps.sumOf { step ->
        val reps = step.repeatCount.coerceIn(1, 20)
        when (step.type) {
            ComboActionType.DELAY_MS -> step.holdDurationMs.coerceAtLeast(step.delayAfterMs)
            ComboActionType.KEY_TAP, ComboActionType.MOUSE_CLICK -> (step.holdDurationMs + step.delayAfterMs) * reps
            else -> step.delayAfterMs * reps
        }
    }
}

data class ComboExecutionState(
    val isRunning: Boolean = false,
    val activeComboId: String? = null,
    val activeComboName: String = "",
    val currentStepIndex: Int = -1,
    val totalSteps: Int = 0,
    val dispatchedSteps: Int = 0,
    val isManualOnlyMode: Boolean = false,
    val isRecording: Boolean = false,
    val recordedStepsCount: Int = 0,
    val lastDiagnostic: String = "Idle • Combos dispatch client-side input events only (no server confirmation)."
)

/**
 * Configurable PvP combo & macro sequencer operating strictly through GameInputBridge.
 * - Never bypasses anti-cheat or injects packets.
 * - Enforces single active sequence (no overlapping macros).
 * - Safely cancels and releases every held key/mouse button on cancel, pause, or exit.
 * - Honestly reports dispatched step counts instead of falsely claiming server-side success.
 */
class MacroComboEngine(
    private val configDir: File,
    private val inputBridge: GameInputBridge,
    private val scope: CoroutineScope
) {
    private val storeFile: File get() = File(configDir, "pvp_combos.json")
    private var activeJob: Job? = null
    private var lastRecordTsMs: Long = 0L
    private val recordedBuffer = mutableListOf<ComboActionStep>()

    private val _combos = MutableStateFlow<List<PvpComboProfile>>(emptyList())
    val combos: StateFlow<List<PvpComboProfile>> = _combos.asStateFlow()

    private val _execution = MutableStateFlow(ComboExecutionState())
    val execution: StateFlow<ComboExecutionState> = _execution.asStateFlow()

    init {
        loadOrSeed()
    }

    fun setManualOnlyMode(enabled: Boolean) {
        if (enabled) cancelActiveCombo("Manual-input mode enabled")
        _execution.update {
            it.copy(
                isManualOnlyMode = enabled,
                lastDiagnostic = if (enabled) "Manual-input mode ON — automated combos disabled."
                else "Combos enabled (verify server rules before use on multiplayer)."
            )
        }
    }

    fun createCombo(name: String, description: String = "", steps: List<ComboActionStep> = emptyList()): PvpComboProfile {
        val created = PvpComboProfile(
            name = name.trim().ifBlank { "Custom Combo ${_combos.value.size + 1}" },
            description = description.trim(),
            isTemplate = false,
            steps = steps
        )
        _combos.value = _combos.value + created
        persist()
        return created
    }

    fun updateCombo(comboId: String, transform: (PvpComboProfile) -> PvpComboProfile) {
        _combos.value = _combos.value.map { if (it.id == comboId) transform(it) else it }
        persist()
    }

    fun deleteCombo(comboId: String) {
        if (_execution.value.activeComboId == comboId) cancelActiveCombo("Combo deleted")
        _combos.value = _combos.value.filterNot { it.id == comboId }
        persist()
    }

    fun addStep(comboId: String, step: ComboActionStep) {
        updateCombo(comboId) { it.copy(steps = it.steps + step) }
    }

    fun removeStep(comboId: String, stepId: String) {
        updateCombo(comboId) { it.copy(steps = it.steps.filterNot { s -> s.id == stepId }) }
    }

    fun duplicateStep(comboId: String, stepId: String) {
        updateCombo(comboId) { combo ->
            val idx = combo.steps.indexOfFirst { it.id == stepId }
            if (idx < 0) combo
            else {
                val copy = combo.steps[idx].copy(id = UUID.randomUUID().toString().take(8))
                val mutable = combo.steps.toMutableList()
                mutable.add(idx + 1, copy)
                combo.copy(steps = mutable)
            }
        }
    }

    fun moveStep(comboId: String, stepId: String, direction: Int) {
        updateCombo(comboId) { combo ->
            val idx = combo.steps.indexOfFirst { it.id == stepId }
            val next = idx + direction
            if (idx < 0 || next !in combo.steps.indices) combo
            else {
                val mutable = combo.steps.toMutableList()
                val item = mutable.removeAt(idx)
                mutable.add(next, item)
                combo.copy(steps = mutable)
            }
        }
    }

    fun startRecording() {
        recordedBuffer.clear()
        lastRecordTsMs = System.currentTimeMillis()
        _execution.update {
            it.copy(
                isRecording = true,
                recordedStepsCount = 0,
                lastDiagnostic = "Recording live inputs — tap keys/actions, then stop to save."
            )
        }
    }

    fun recordInputEvent(type: ComboActionType, target: String, holdMs: Long = 35L) {
        if (!_execution.value.isRecording) return
        val now = System.currentTimeMillis()
        val gap = (now - lastRecordTsMs).coerceIn(10L, 1000L)
        lastRecordTsMs = now
        recordedBuffer += ComboActionStep(
            type = type,
            target = target,
            holdDurationMs = holdMs.coerceIn(10L, 1500L),
            delayAfterMs = gap
        )
        _execution.update { it.copy(recordedStepsCount = recordedBuffer.size) }
    }

    fun stopRecordingAndSave(name: String): PvpComboProfile? {
        if (!_execution.value.isRecording) return null
        val steps = recordedBuffer.toList()
        recordedBuffer.clear()
        _execution.update {
            it.copy(
                isRecording = false,
                recordedStepsCount = 0,
                lastDiagnostic = if (steps.isEmpty()) "Recording stopped (no inputs captured)."
                else "Saved ${steps.size} recorded step(s) to '$name'."
            )
        }
        if (steps.isEmpty()) return null
        return createCombo(name, "Recorded sequence (${steps.size} steps)", steps)
    }

    fun runCombo(
        comboId: String,
        timingMultiplier: Float = 1.0f,
        holdOverrideMs: Long? = null
    ) {
        if (_execution.value.isManualOnlyMode) {
            _execution.update {
                it.copy(lastDiagnostic = "Blocked: Manual-input mode is ON for this profile.")
            }
            return
        }
        if (activeJob?.isActive == true) {
            _execution.update {
                it.copy(lastDiagnostic = "Skipped: '${it.activeComboName}' is already running (overlap blocked).")
            }
            return
        }
        val combo = _combos.value.firstOrNull { it.id == comboId } ?: return
        if (combo.steps.isEmpty()) return

        val mult = timingMultiplier.coerceIn(0.5f, 3.0f)
        val pressedKeysByMacro = mutableSetOf<Int>()
        val pressedMouseByMacro = mutableSetOf<Int>()

        activeJob = scope.launch {
            var dispatched = 0
            _execution.update {
                it.copy(
                    isRunning = true,
                    activeComboId = combo.id,
                    activeComboName = combo.name,
                    currentStepIndex = 0,
                    totalSteps = combo.steps.size,
                    dispatchedSteps = 0,
                    lastDiagnostic = "Running '${combo.name}' (${combo.steps.size} steps)..."
                )
            }
            try {
                for ((idx, step) in combo.steps.withIndex()) {
                    if (!isActive) break
                    val reps = step.repeatCount.coerceIn(1, 20)
                    val holdMs = ((holdOverrideMs ?: step.holdDurationMs) * mult).toLong().coerceIn(5L, 5000L)
                    val waitMs = (step.delayAfterMs * mult).toLong().coerceIn(0L, 5000L)

                    _execution.update { it.copy(currentStepIndex = idx) }
                    repeat(reps) {
                        if (!isActive) return@repeat
                        when (step.type) {
                            ComboActionType.HOTBAR_SLOT -> {
                                val slotNum = step.target.toIntOrNull()?.coerceIn(1, 9) ?: 1
                                val code = GlfwCodes.KEY_0 + slotNum
                                inputBridge.sendKey(code, true, source = "combo")
                                delay(20L)
                                inputBridge.sendKey(code, false, source = "combo")
                            }
                            ComboActionType.KEY_DOWN -> {
                                val code = resolveKeyCode(step.target)
                                if (code != GlfwCodes.KEY_UNKNOWN) {
                                    pressedKeysByMacro += code
                                    inputBridge.sendKey(code, true, source = "combo")
                                }
                            }
                            ComboActionType.KEY_UP -> {
                                val code = resolveKeyCode(step.target)
                                if (code != GlfwCodes.KEY_UNKNOWN) {
                                    pressedKeysByMacro -= code
                                    inputBridge.sendKey(code, false, source = "combo")
                                }
                            }
                            ComboActionType.KEY_TAP -> {
                                val code = resolveKeyCode(step.target)
                                if (code != GlfwCodes.KEY_UNKNOWN) {
                                    pressedKeysByMacro += code
                                    inputBridge.sendKey(code, true, source = "combo")
                                    delay(holdMs)
                                    pressedKeysByMacro -= code
                                    inputBridge.sendKey(code, false, source = "combo")
                                }
                            }
                            ComboActionType.MOUSE_DOWN -> {
                                val btn = resolveMouseButton(step.target)
                                pressedMouseByMacro += btn
                                inputBridge.sendMouseButton(btn, true, source = "combo")
                            }
                            ComboActionType.MOUSE_UP -> {
                                val btn = resolveMouseButton(step.target)
                                pressedMouseByMacro -= btn
                                inputBridge.sendMouseButton(btn, false, source = "combo")
                            }
                            ComboActionType.MOUSE_CLICK -> {
                                val btn = resolveMouseButton(step.target)
                                pressedMouseByMacro += btn
                                inputBridge.sendMouseButton(btn, true, source = "combo")
                                delay(holdMs)
                                pressedMouseByMacro -= btn
                                inputBridge.sendMouseButton(btn, false, source = "combo")
                            }
                            ComboActionType.SCROLL -> {
                                val delta = step.target.toDoubleOrNull() ?: 1.0
                                inputBridge.sendScroll(0.0, delta)
                            }
                            ComboActionType.DELAY_MS -> {
                                delay(holdMs.coerceAtLeast(waitMs))
                            }
                        }
                        dispatched++
                        _execution.update { it.copy(dispatchedSteps = dispatched) }
                        if (waitMs > 0L && step.type != ComboActionType.DELAY_MS) {
                            delay(waitMs)
                        }
                    }
                }
                val delivered = inputBridge.state.value.isNativeSinkAttached
                _execution.update {
                    it.copy(
                        isRunning = false,
                        activeComboId = null,
                        currentStepIndex = -1,
                        dispatchedSteps = dispatched,
                        lastDiagnostic = if (delivered) {
                            "Dispatched $dispatched event(s) to native sink (no server confirmation)."
                        } else {
                            "Dispatched $dispatched event(s) to input bridge (no native sink attached)."
                        }
                    )
                }
            } finally {
                // Guarantee no stuck keys or mouse buttons even when cancelled mid-combo.
                pressedKeysByMacro.toList().forEach { inputBridge.sendKey(it, false, source = "combo_cleanup") }
                pressedMouseByMacro.toList().forEach { inputBridge.sendMouseButton(it, false, source = "combo_cleanup") }
                if (_execution.value.isRunning) {
                    _execution.update {
                        it.copy(isRunning = false, activeComboId = null, currentStepIndex = -1)
                    }
                }
            }
        }
    }

    fun cancelActiveCombo(reason: String = "Cancelled by user") {
        activeJob?.cancel()
        activeJob = null
        inputBridge.releaseAll()
        _execution.update {
            it.copy(
                isRunning = false,
                activeComboId = null,
                currentStepIndex = -1,
                lastDiagnostic = "Stopped ($reason) • All held inputs safely released."
            )
        }
    }

    fun exportCombosJson(): String {
        val arr = JSONArray()
        _combos.value.forEach { arr.put(comboToJson(it)) }
        return JSONObject().put("combos", arr).toString(2)
    }

    fun importCombosJson(rawJson: String): Result<Int> = runCatching {
        val root = JSONObject(rawJson)
        val arr = root.optJSONArray("combos") ?: JSONArray().put(root)
        var added = 0
        val current = _combos.value.toMutableList()
        for (i in 0 until arr.length()) {
            val c = jsonToCombo(arr.getJSONObject(i)).copy(
                id = "combo_${UUID.randomUUID().toString().take(8)}",
                isTemplate = false
            )
            current += c
            added++
        }
        _combos.value = current
        persist()
        added
    }

    private fun resolveKeyCode(target: String): Int {
        val clean = target.trim().uppercase()
        if (clean.startsWith("HOTBAR_")) {
            val slot = clean.removePrefix("HOTBAR_").toIntOrNull()?.coerceIn(1, 9) ?: return GlfwCodes.KEY_UNKNOWN
            return GlfwCodes.KEY_0 + slot
        }
        val (isMouse, code) = GlfwCodes.fromControlKeyId(clean)
        return if (!isMouse) code else GlfwCodes.KEY_UNKNOWN
    }

    private fun resolveMouseButton(target: String): Int {
        val (isMouse, code) = GlfwCodes.fromControlKeyId(target)
        return if (isMouse) code else GlfwCodes.MOUSE_BUTTON_RIGHT
    }

    private fun loadOrSeed() {
        val templates = defaultTemplates()
        if (!storeFile.exists()) {
            _combos.value = templates
            return
        }
        val loaded = runCatching {
            val root = JSONObject(storeFile.readText())
            val arr = root.optJSONArray("combos") ?: JSONArray()
            buildList {
                for (i in 0 until arr.length()) {
                    add(jsonToCombo(arr.getJSONObject(i)))
                }
            }
        }.getOrNull()
        _combos.value = if (loaded.isNullOrEmpty()) templates else loaded
    }

    private fun persist() {
        runCatching {
            configDir.mkdirs()
            val arr = JSONArray()
            _combos.value.forEach { arr.put(comboToJson(it)) }
            storeFile.writeText(JSONObject().put("combos", arr).toString())
        }
    }

    private fun comboToJson(c: PvpComboProfile): JSONObject {
        val stepsArr = JSONArray()
        c.steps.forEach { s ->
            stepsArr.put(
                JSONObject().apply {
                    put("id", s.id)
                    put("type", s.type.name)
                    put("target", s.target)
                    put("holdDurationMs", s.holdDurationMs)
                    put("delayAfterMs", s.delayAfterMs)
                    put("repeatCount", s.repeatCount)
                }
            )
        }
        return JSONObject().apply {
            put("id", c.id)
            put("name", c.name)
            put("description", c.description)
            put("isTemplate", c.isTemplate)
            put("steps", stepsArr)
        }
    }

    private fun jsonToCombo(obj: JSONObject): PvpComboProfile {
        val stepsArr = obj.optJSONArray("steps") ?: JSONArray()
        val steps = buildList {
            for (i in 0 until stepsArr.length()) {
                val s = stepsArr.getJSONObject(i)
                add(
                    ComboActionStep(
                        id = s.optString("id", UUID.randomUUID().toString().take(8)),
                        type = runCatching { ComboActionType.valueOf(s.optString("type", "KEY_TAP")) }
                            .getOrDefault(ComboActionType.KEY_TAP),
                        target = s.optString("target", "KEY_W"),
                        holdDurationMs = s.optLong("holdDurationMs", 35L).coerceIn(5L, 5000L),
                        delayAfterMs = s.optLong("delayAfterMs", 20L).coerceIn(0L, 5000L),
                        repeatCount = s.optInt("repeatCount", 1).coerceIn(1, 20)
                    )
                )
            }
        }
        return PvpComboProfile(
            id = obj.optString("id", "combo_${UUID.randomUUID().toString().take(8)}"),
            name = obj.optString("name", "Imported Combo"),
            description = obj.optString("description", ""),
            isTemplate = obj.optBoolean("isTemplate", false),
            steps = steps
        )
    }

    companion object {
        fun defaultTemplates(): List<PvpComboProfile> = listOf(
            PvpComboProfile(
                id = "tpl_mace_axe",
                name = "Mace + Axe Swap (Template)",
                description = "Editable example: Slot 4 -> Right Click -> Release -> Slot 2 -> Right Click -> Release -> Slot 4.",
                isTemplate = true,
                steps = listOf(
                    ComboActionStep("s1", ComboActionType.HOTBAR_SLOT, "4", 20, 40),
                    ComboActionStep("s2", ComboActionType.MOUSE_DOWN, "BTN_RIGHT", 0, 45),
                    ComboActionStep("s3", ComboActionType.MOUSE_UP, "BTN_RIGHT", 0, 30),
                    ComboActionStep("s4", ComboActionType.HOTBAR_SLOT, "2", 20, 40),
                    ComboActionStep("s5", ComboActionType.MOUSE_DOWN, "BTN_RIGHT", 0, 45),
                    ComboActionStep("s6", ComboActionType.MOUSE_UP, "BTN_RIGHT", 0, 30),
                    ComboActionStep("s7", ComboActionType.HOTBAR_SLOT, "4", 20, 20)
                )
            ),
            PvpComboProfile(
                id = "tpl_shield_break",
                name = "Axe Shield Break (Template)",
                description = "Editable swap to axe slot, attack click, return to sword slot.",
                isTemplate = true,
                steps = listOf(
                    ComboActionStep("sb1", ComboActionType.HOTBAR_SLOT, "2", 20, 35),
                    ComboActionStep("sb2", ComboActionType.MOUSE_CLICK, "BTN_LEFT", 40, 40),
                    ComboActionStep("sb3", ComboActionType.HOTBAR_SLOT, "1", 20, 20)
                )
            ),
            PvpComboProfile(
                id = "tpl_wtap",
                name = "W-Tap Sprint Reset (Template)",
                description = "Releases W briefly after attack to reset knockback momentum.",
                isTemplate = true,
                steps = listOf(
                    ComboActionStep("wt1", ComboActionType.MOUSE_CLICK, "BTN_LEFT", 30, 15),
                    ComboActionStep("wt2", ComboActionType.KEY_UP, "KEY_W", 0, 45),
                    ComboActionStep("wt3", ComboActionType.KEY_DOWN, "KEY_W", 0, 20)
                )
            ),
            PvpComboProfile(
                id = "tpl_pearl_block",
                name = "Pearl + Use Template",
                description = "Editable hotbar pearl slot trigger and return.",
                isTemplate = true,
                steps = listOf(
                    ComboActionStep("pr1", ComboActionType.HOTBAR_SLOT, "5", 20, 35),
                    ComboActionStep("pr2", ComboActionType.MOUSE_CLICK, "BTN_RIGHT", 35, 35),
                    ComboActionStep("pr3", ComboActionType.HOTBAR_SLOT, "1", 20, 20)
                )
            )
        )
    }
}
