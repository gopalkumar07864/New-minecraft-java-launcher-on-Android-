package com.example.launcher

import android.view.KeyEvent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * GLFW3-compatible keycodes and mouse buttons matching LWJGL3 / PojavLauncher / Amethyst-Android.
 */
object GlfwCodes {
    const val KEY_UNKNOWN = -1
    const val KEY_SPACE = 32
    const val KEY_ESCAPE = 256
    const val KEY_ENTER = 257
    const val KEY_TAB = 258
    const val KEY_BACKSPACE = 259
    const val KEY_RIGHT = 262
    const val KEY_LEFT = 263
    const val KEY_DOWN = 264
    const val KEY_UP = 265
    const val KEY_F1 = 290
    const val KEY_F2 = 291
    const val KEY_F3 = 292
    const val KEY_F5 = 294
    const val KEY_F11 = 300
    const val KEY_LEFT_SHIFT = 340
    const val KEY_LEFT_CONTROL = 341
    const val KEY_LEFT_ALT = 342

    const val KEY_0 = 48
    const val KEY_1 = 49
    const val KEY_2 = 50
    const val KEY_3 = 51
    const val KEY_4 = 52
    const val KEY_5 = 53
    const val KEY_6 = 54
    const val KEY_7 = 55
    const val KEY_8 = 56
    const val KEY_9 = 57

    const val KEY_A = 65
    const val KEY_D = 68
    const val KEY_E = 69
    const val KEY_F = 70
    const val KEY_Q = 81
    const val KEY_S = 83
    const val KEY_T = 84
    const val KEY_W = 87

    const val MOUSE_BUTTON_LEFT = 0
    const val MOUSE_BUTTON_RIGHT = 1
    const val MOUSE_BUTTON_MIDDLE = 2

    fun fromControlKeyId(keyId: String): Pair<Boolean, Int> {
        return when (keyId.uppercase()) {
            "BTN_LEFT", "MOUSE_LEFT", "ATTACK" -> true to MOUSE_BUTTON_LEFT
            "BTN_RIGHT", "MOUSE_RIGHT", "USE" -> true to MOUSE_BUTTON_RIGHT
            "BTN_MIDDLE", "MOUSE_MIDDLE" -> true to MOUSE_BUTTON_MIDDLE
            "KEY_W" -> false to KEY_W
            "KEY_A" -> false to KEY_A
            "KEY_S" -> false to KEY_S
            "KEY_D" -> false to KEY_D
            "KEY_SPACE", "KEY_JMP" -> false to KEY_SPACE
            "KEY_SHIFT", "KEY_LEFT_SHIFT", "KEY_SNK" -> false to KEY_LEFT_SHIFT
            "KEY_CTRL", "KEY_LEFT_CONTROL" -> false to KEY_LEFT_CONTROL
            "KEY_E", "KEY_INV" -> false to KEY_E
            "KEY_Q" -> false to KEY_Q
            "KEY_F" -> false to KEY_F
            "KEY_T" -> false to KEY_T
            "KEY_ESC", "KEY_ESCAPE" -> false to KEY_ESCAPE
            "KEY_F3" -> false to KEY_F3
            "KEY_F5" -> false to KEY_F5
            "HOTBAR_1" -> false to KEY_1
            "HOTBAR_2" -> false to KEY_2
            "HOTBAR_3" -> false to KEY_3
            "HOTBAR_4" -> false to KEY_4
            "HOTBAR_5" -> false to KEY_5
            "HOTBAR_6" -> false to KEY_6
            "HOTBAR_7" -> false to KEY_7
            "HOTBAR_8" -> false to KEY_8
            "HOTBAR_9" -> false to KEY_9
            else -> false to KEY_UNKNOWN
        }
    }

    fun fromAndroidKeyCode(keyCode: Int): Int {
        return when (keyCode) {
            KeyEvent.KEYCODE_W -> KEY_W
            KeyEvent.KEYCODE_A -> KEY_A
            KeyEvent.KEYCODE_S -> KEY_S
            KeyEvent.KEYCODE_D -> KEY_D
            KeyEvent.KEYCODE_E -> KEY_E
            KeyEvent.KEYCODE_Q -> KEY_Q
            KeyEvent.KEYCODE_F -> KEY_F
            KeyEvent.KEYCODE_T -> KEY_T
            KeyEvent.KEYCODE_SPACE -> KEY_SPACE
            KeyEvent.KEYCODE_ESCAPE, KeyEvent.KEYCODE_BACK -> KEY_ESCAPE
            KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> KEY_ENTER
            KeyEvent.KEYCODE_TAB -> KEY_TAB
            KeyEvent.KEYCODE_DEL -> KEY_BACKSPACE
            KeyEvent.KEYCODE_SHIFT_LEFT, KeyEvent.KEYCODE_SHIFT_RIGHT -> KEY_LEFT_SHIFT
            KeyEvent.KEYCODE_CTRL_LEFT, KeyEvent.KEYCODE_CTRL_RIGHT -> KEY_LEFT_CONTROL
            KeyEvent.KEYCODE_ALT_LEFT, KeyEvent.KEYCODE_ALT_RIGHT -> KEY_LEFT_ALT
            KeyEvent.KEYCODE_DPAD_UP -> KEY_UP
            KeyEvent.KEYCODE_DPAD_DOWN -> KEY_DOWN
            KeyEvent.KEYCODE_DPAD_LEFT -> KEY_LEFT
            KeyEvent.KEYCODE_DPAD_RIGHT -> KEY_RIGHT
            KeyEvent.KEYCODE_F1 -> KEY_F1
            KeyEvent.KEYCODE_F2 -> KEY_F2
            KeyEvent.KEYCODE_F3 -> KEY_F3
            KeyEvent.KEYCODE_F5 -> KEY_F5
            KeyEvent.KEYCODE_F11 -> KEY_F11
            in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9 -> KEY_0 + (keyCode - KeyEvent.KEYCODE_0)
            else -> KEY_UNKNOWN
        }
    }

    fun labelForGlfwKey(glfwKey: Int): String = when (glfwKey) {
        KEY_W -> "W"
        KEY_A -> "A"
        KEY_S -> "S"
        KEY_D -> "D"
        KEY_SPACE -> "SPACE"
        KEY_LEFT_SHIFT -> "LSHIFT"
        KEY_LEFT_CONTROL -> "LCTRL"
        KEY_E -> "E"
        KEY_Q -> "Q"
        KEY_F -> "F"
        KEY_T -> "T"
        KEY_ESCAPE -> "ESC"
        KEY_F3 -> "F3"
        KEY_F5 -> "F5"
        else -> "KEY_$glfwKey"
    }
}

/**
 * Callback sink implemented by a connected PojavLauncher / Amethyst-Android native JNI bridge.
 */
interface NativeInputSink {
    fun onKey(glfwKey: Int, scanCode: Int, isDown: Boolean, modifiers: Int = 0)
    fun onMouseButton(button: Int, isDown: Boolean, modifiers: Int = 0)
    fun onCursorPos(x: Double, y: Double)
    fun onCursorDelta(dx: Double, dy: Double)
    fun onScroll(xOffset: Double, yOffset: Double)
    fun onSurfaceSizeChanged(width: Int, height: Int)
}

data class InputEventRecord(
    val timestampMs: Long,
    val type: String, // KEY, MOUSE, CURSOR, SCROLL
    val detail: String,
    val deliveredToNative: Boolean
)

data class InputBridgeState(
    val isNativeSinkAttached: Boolean = false,
    val heldKeys: Set<Int> = emptySet(),
    val heldMouseButtons: Set<Int> = emptySet(),
    val isSneakLatched: Boolean = false,
    val cursorX: Double = 0.0,
    val cursorY: Double = 0.0,
    val totalCameraDeltaX: Double = 0.0,
    val totalCameraDeltaY: Double = 0.0,
    val deliveredEventCount: Long = 0L,
    val droppedEventCount: Long = 0L,
    val recentEvents: List<InputEventRecord> = emptyList()
)

/**
 * Real press/release input router connecting Android touch controls, physical keyboards,
 * and pointer/camera drags to an attached native GLFW/LWJGL input sink.
 */
class GameInputBridge {

    private val lock = Any()
    private var sink: NativeInputSink? = null
    private var surfaceWidth: Int = 1280
    private var surfaceHeight: Int = 720
    private var cursorX: Double = 640.0
    private var cursorY: Double = 360.0
    private val heldKeys = mutableSetOf<Int>()
    private val heldMouseButtons = mutableSetOf<Int>()
    private val eventLog = ArrayDeque<InputEventRecord>(MAX_RECENT_EVENTS)

    private val _state = MutableStateFlow(InputBridgeState())
    val state: StateFlow<InputBridgeState> = _state.asStateFlow()

    fun attachNativeSink(nativeSink: NativeInputSink?) {
        synchronized(lock) {
            sink = nativeSink
            if (nativeSink != null) {
                nativeSink.onSurfaceSizeChanged(surfaceWidth, surfaceHeight)
                nativeSink.onCursorPos(cursorX, cursorY)
            }
            _state.update {
                it.copy(
                    isNativeSinkAttached = nativeSink != null,
                    cursorX = cursorX,
                    cursorY = cursorY
                )
            }
        }
    }

    fun updateSurfaceBounds(width: Int, height: Int) {
        if (width <= 0 || height <= 0) return
        val target: NativeInputSink?
        synchronized(lock) {
            surfaceWidth = width
            surfaceHeight = height
            cursorX = cursorX.coerceIn(0.0, width.toDouble())
            cursorY = cursorY.coerceIn(0.0, height.toDouble())
            target = sink
            _state.update { it.copy(cursorX = cursorX, cursorY = cursorY) }
        }
        target?.onSurfaceSizeChanged(width, height)
    }

    fun sendControlAction(keyId: String, isDown: Boolean, source: String = "touch") {
        val (isMouse, code) = GlfwCodes.fromControlKeyId(keyId)
        if (code == GlfwCodes.KEY_UNKNOWN) return
        if (isMouse) {
            sendMouseButton(code, isDown, source)
        } else {
            sendKey(code, isDown, source = source)
        }
    }

    fun toggleSneakLatch() {
        val shouldHold: Boolean
        synchronized(lock) {
            shouldHold = !_state.value.isSneakLatched
            _state.update { it.copy(isSneakLatched = shouldHold) }
        }
        sendKey(GlfwCodes.KEY_LEFT_SHIFT, shouldHold, source = "sneak_latch")
    }

    fun sendKey(glfwKey: Int, isDown: Boolean, scanCode: Int = 0, source: String = "key") {
        if (glfwKey == GlfwCodes.KEY_UNKNOWN) return
        val target: NativeInputSink?
        val shouldDispatch: Boolean
        synchronized(lock) {
            shouldDispatch = if (isDown) heldKeys.add(glfwKey) else heldKeys.remove(glfwKey)
            target = sink
            if (shouldDispatch) {
                val delivered = target != null
                val action = if (isDown) "DOWN" else "UP"
                recordLocked("KEY", "${GlfwCodes.labelForGlfwKey(glfwKey)}($glfwKey) $action [$source]", delivered)
                _state.update {
                    it.copy(
                        heldKeys = heldKeys.toSet(),
                        deliveredEventCount = it.deliveredEventCount + if (delivered) 1L else 0L,
                        droppedEventCount = it.droppedEventCount + if (!delivered) 1L else 0L,
                        recentEvents = eventLog.toList()
                    )
                }
            }
        }
        if (shouldDispatch) {
            target?.onKey(glfwKey, scanCode, isDown, computeModifiers())
        }
    }

    fun sendAndroidKeyEvent(event: KeyEvent): Boolean {
        val glfwKey = GlfwCodes.fromAndroidKeyCode(event.keyCode)
        if (glfwKey == GlfwCodes.KEY_UNKNOWN) return false
        return when (event.action) {
            KeyEvent.ACTION_DOWN -> {
                if (event.repeatCount == 0) {
                    sendKey(glfwKey, true, event.scanCode, source = "hw_kbd")
                }
                true
            }
            KeyEvent.ACTION_UP -> {
                sendKey(glfwKey, false, event.scanCode, source = "hw_kbd")
                true
            }
            else -> false
        }
    }

    fun sendMouseButton(button: Int, isDown: Boolean, source: String = "mouse") {
        val target: NativeInputSink?
        val shouldDispatch: Boolean
        synchronized(lock) {
            shouldDispatch = if (isDown) heldMouseButtons.add(button) else heldMouseButtons.remove(button)
            target = sink
            if (shouldDispatch) {
                val delivered = target != null
                val label = when (button) {
                    GlfwCodes.MOUSE_BUTTON_LEFT -> "LMB"
                    GlfwCodes.MOUSE_BUTTON_RIGHT -> "RMB"
                    GlfwCodes.MOUSE_BUTTON_MIDDLE -> "MMB"
                    else -> "BTN$button"
                }
                recordLocked("MOUSE", "$label ${if (isDown) "DOWN" else "UP"} [$source]", delivered)
                _state.update {
                    it.copy(
                        heldMouseButtons = heldMouseButtons.toSet(),
                        deliveredEventCount = it.deliveredEventCount + if (delivered) 1L else 0L,
                        droppedEventCount = it.droppedEventCount + if (!delivered) 1L else 0L,
                        recentEvents = eventLog.toList()
                    )
                }
            }
        }
        if (shouldDispatch) {
            target?.onMouseButton(button, isDown, computeModifiers())
        }
    }

    fun sendCameraDelta(dx: Float, dy: Float, sensitivity: Float = 1.0f) {
        if (dx == 0f && dy == 0f) return
        val scaledDx = (dx * sensitivity).toDouble()
        val scaledDy = (dy * sensitivity).toDouble()
        val target: NativeInputSink?
        val newX: Double
        val newY: Double
        synchronized(lock) {
            cursorX = (cursorX + scaledDx).coerceIn(0.0, surfaceWidth.toDouble())
            cursorY = (cursorY + scaledDy).coerceIn(0.0, surfaceHeight.toDouble())
            newX = cursorX
            newY = cursorY
            target = sink
            val delivered = target != null
            recordLocked(
                "CURSOR",
                "Δ(${String.format("%.1f", scaledDx)}, ${String.format("%.1f", scaledDy)})",
                delivered
            )
            _state.update {
                it.copy(
                    cursorX = newX,
                    cursorY = newY,
                    totalCameraDeltaX = it.totalCameraDeltaX + scaledDx,
                    totalCameraDeltaY = it.totalCameraDeltaY + scaledDy,
                    deliveredEventCount = it.deliveredEventCount + if (delivered) 1L else 0L,
                    droppedEventCount = it.droppedEventCount + if (!delivered) 1L else 0L,
                    recentEvents = eventLog.toList()
                )
            }
        }
        target?.onCursorDelta(scaledDx, scaledDy)
        target?.onCursorPos(newX, newY)
    }

    fun sendCursorAbsolute(x: Float, y: Float) {
        val target: NativeInputSink?
        val clampedX: Double
        val clampedY: Double
        synchronized(lock) {
            clampedX = x.toDouble().coerceIn(0.0, surfaceWidth.toDouble())
            clampedY = y.toDouble().coerceIn(0.0, surfaceHeight.toDouble())
            cursorX = clampedX
            cursorY = clampedY
            target = sink
            _state.update { it.copy(cursorX = clampedX, cursorY = clampedY) }
        }
        target?.onCursorPos(clampedX, clampedY)
    }

    fun sendScroll(xOffset: Double, yOffset: Double) {
        val target: NativeInputSink?
        synchronized(lock) {
            target = sink
            val delivered = target != null
            recordLocked("SCROLL", "scroll(${String.format("%.1f", xOffset)}, ${String.format("%.1f", yOffset)})", delivered)
            _state.update {
                it.copy(
                    deliveredEventCount = it.deliveredEventCount + if (delivered) 1L else 0L,
                    droppedEventCount = it.droppedEventCount + if (!delivered) 1L else 0L,
                    recentEvents = eventLog.toList()
                )
            }
        }
        target?.onScroll(xOffset, yOffset)
    }

    fun releaseAll() {
        val keysToRelease: List<Int>
        val btnsToRelease: List<Int>
        val target: NativeInputSink?
        synchronized(lock) {
            keysToRelease = heldKeys.toList()
            btnsToRelease = heldMouseButtons.toList()
            heldKeys.clear()
            heldMouseButtons.clear()
            target = sink
            _state.update {
                it.copy(
                    heldKeys = emptySet(),
                    heldMouseButtons = emptySet(),
                    isSneakLatched = false
                )
            }
        }
        keysToRelease.forEach { target?.onKey(it, 0, false, 0) }
        btnsToRelease.forEach { target?.onMouseButton(it, false, 0) }
    }

    private fun computeModifiers(): Int {
        var mods = 0
        if (GlfwCodes.KEY_LEFT_SHIFT in heldKeys) mods = mods or GLFW_MOD_SHIFT
        if (GlfwCodes.KEY_LEFT_CONTROL in heldKeys) mods = mods or GLFW_MOD_CONTROL
        if (GlfwCodes.KEY_LEFT_ALT in heldKeys) mods = mods or GLFW_MOD_ALT
        return mods
    }

    private fun recordLocked(type: String, detail: String, delivered: Boolean) {
        if (eventLog.size >= MAX_RECENT_EVENTS) {
            eventLog.removeFirst()
        }
        eventLog.addLast(
            InputEventRecord(
                timestampMs = System.currentTimeMillis(),
                type = type,
                detail = detail,
                deliveredToNative = delivered
            )
        )
    }

    companion object {
        const val MAX_RECENT_EVENTS = 40
        const val GLFW_MOD_SHIFT = 0x0001
        const val GLFW_MOD_CONTROL = 0x0002
        const val GLFW_MOD_ALT = 0x0004
    }
}
