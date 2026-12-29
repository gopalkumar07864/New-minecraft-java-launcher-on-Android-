package com.example.graphics

import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.opengl.GLES20
import android.view.InputDevice
import android.view.MotionEvent
import android.view.Surface
import android.view.SurfaceHolder
import android.view.SurfaceView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.launcher.GameInputBridge
import com.example.launcher.GlfwCodes
import java.util.concurrent.Executors

enum class SurfaceLifecyclePhase {
    IDLE,
    CREATED,
    ACTIVE,
    RESIZED,
    PAUSED,
    DESTROYED,
    ERROR
}

data class SurfaceHostState(
    val phase: SurfaceLifecyclePhase = SurfaceLifecyclePhase.IDLE,
    val width: Int = 0,
    val height: Int = 0,
    val eglInitialized: Boolean = false,
    val eglVersion: String = "",
    val glVendor: String = "",
    val glRenderer: String = "",
    val glVersion: String = "",
    val errorMessage: String? = null
)

/**
 * Hardware-accelerated Android SurfaceView host with real SurfaceHolder.Callback2 lifecycle,
 * EGL14/GLES2-3 verification probe, Activity pause/resume observer, and physical keyboard/mouse
 * event forwarding to GameInputBridge.
 *
 * When a MinecraftNativeBridge is connected, raw ANativeWindow (Surface) ownership is passed
 * directly to the bridge after a lightweight non-blocking EGL capability check.
 */
@Composable
fun MinecraftSurfaceHost(
    inputBridge: GameInputBridge,
    renderScalePercent: Int,
    hasActiveNativeBridge: Boolean,
    onSurfaceReady: (Surface, Int, Int) -> Unit,
    onSurfaceResized: (Int, Int) -> Unit,
    onSurfaceDestroyed: () -> Unit,
    onActivityPause: () -> Unit,
    onActivityResume: () -> Unit,
    onSurfaceStateChanged: (SurfaceHostState) -> Unit,
    onLog: (String, String, String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val probeExecutor = remember { Executors.newSingleThreadExecutor() }

    DisposableEffect(probeExecutor) {
        onDispose {
            probeExecutor.shutdownNow()
        }
    }

    val surfaceView = remember(context) {
        SurfaceView(context).apply {
            isFocusable = true
            isFocusableInTouchMode = true
            keepScreenOn = true
            setZOrderOnTop(false)
            setOnKeyListener { _, _, event ->
                inputBridge.sendAndroidKeyEvent(event)
            }
            setOnGenericMotionListener { _, event ->
                handleGenericMotionEvent(event, inputBridge)
            }
        }
    }

    DisposableEffect(surfaceView, renderScalePercent, hasActiveNativeBridge) {
        var currentState = SurfaceHostState()
        var lastWidth = 0
        var lastHeight = 0

        fun emit(next: SurfaceHostState) {
            currentState = next
            onSurfaceStateChanged(next)
        }

        val callback = object : SurfaceHolder.Callback2 {
            override fun surfaceCreated(holder: SurfaceHolder) {
                val frame = holder.surfaceFrame
                val w = frame.width().coerceAtLeast(1)
                val h = frame.height().coerceAtLeast(1)
                lastWidth = w
                lastHeight = h
                onLog("INFO", "Surface", "Surface created (${w}x${h}), scale=$renderScalePercent%")
                emit(
                    currentState.copy(
                        phase = SurfaceLifecyclePhase.CREATED,
                        width = w,
                        height = h,
                        errorMessage = null
                    )
                )
                surfaceView.requestFocus()

                if (hasActiveNativeBridge) {
                    // Hand direct ANativeWindow ownership to the native renderer bridge.
                    emit(
                        currentState.copy(
                            phase = SurfaceLifecyclePhase.ACTIVE,
                            width = w,
                            height = h
                        )
                    )
                    inputBridge.updateSurfaceBounds(w, h)
                    onSurfaceReady(holder.surface, w, h)
                } else {
                    // Run a real EGL14/GLES capability probe on this actual SurfaceView surface
                    // and immediately release the EGL context so no dangling context leaks.
                    probeExecutor.execute {
                        val probed = probeSurfaceEgl(holder.surface, w, h, onLog)
                        surfaceView.post {
                            emit(probed)
                            if (probed.errorMessage == null && holder.surface.isValid) {
                                inputBridge.updateSurfaceBounds(w, h)
                                onSurfaceReady(holder.surface, w, h)
                            }
                        }
                    }
                }
            }

            override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
                if (width <= 0 || height <= 0) return
                lastWidth = width
                lastHeight = height
                inputBridge.updateSurfaceBounds(width, height)
                onSurfaceResized(width, height)
                emit(
                    currentState.copy(
                        phase = if (currentState.eglInitialized || hasActiveNativeBridge) {
                            SurfaceLifecyclePhase.ACTIVE
                        } else {
                            SurfaceLifecyclePhase.RESIZED
                        },
                        width = width,
                        height = height
                    )
                )
                onLog("INFO", "Surface", "Surface resized to ${width}x${height} (format=$format)")
            }

            override fun surfaceDestroyed(holder: SurfaceHolder) {
                onLog("INFO", "Surface", "Surface destroyed (was ${lastWidth}x${lastHeight})")
                inputBridge.releaseAll()
                onSurfaceDestroyed()
                emit(
                    currentState.copy(
                        phase = SurfaceLifecyclePhase.DESTROYED,
                        eglInitialized = false
                    )
                )
            }

            override fun surfaceRedrawNeeded(holder: SurfaceHolder) {
                // Handled by native renderer when attached; nothing to fake when disconnected.
            }
        }

        surfaceView.holder.addCallback(callback)
        if (renderScalePercent in 50..99 && lastWidth > 0 && lastHeight > 0) {
            val scaledW = (lastWidth * (renderScalePercent / 100f)).toInt().coerceAtLeast(320)
            val scaledH = (lastHeight * (renderScalePercent / 100f)).toInt().coerceAtLeast(180)
            runCatching { surfaceView.holder.setFixedSize(scaledW, scaledH) }
        } else {
            runCatching { surfaceView.holder.setSizeFromLayout() }
        }

        val lifecycleObserver = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> {
                    onLog("INFO", "Surface", "Activity ON_PAUSE — releasing held keys and pausing surface")
                    inputBridge.releaseAll()
                    onActivityPause()
                    emit(currentState.copy(phase = SurfaceLifecyclePhase.PAUSED))
                }
                Lifecycle.Event.ON_RESUME -> {
                    onLog("INFO", "Surface", "Activity ON_RESUME — restoring surface focus")
                    surfaceView.requestFocus()
                    onActivityResume()
                    if (surfaceView.holder.surface.isValid) {
                        val f = surfaceView.holder.surfaceFrame
                        emit(
                            currentState.copy(
                                phase = SurfaceLifecyclePhase.ACTIVE,
                                width = f.width().coerceAtLeast(currentState.width),
                                height = f.height().coerceAtLeast(currentState.height)
                            )
                        )
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(lifecycleObserver)

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(lifecycleObserver)
            surfaceView.holder.removeCallback(callback)
            inputBridge.releaseAll()
        }
    }

    AndroidView(
        factory = { surfaceView },
        modifier = modifier.testTag("minecraft_surface_view")
    )
}

private fun handleGenericMotionEvent(event: MotionEvent, inputBridge: GameInputBridge): Boolean {
    val isJoystick = (event.source and InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK
    if (isJoystick && event.actionMasked == MotionEvent.ACTION_MOVE) {
        val deadzone = 0.15f
        val moveX = event.getAxisValue(MotionEvent.AXIS_X)
        val moveY = event.getAxisValue(MotionEvent.AXIS_Y)
        inputBridge.sendKey(GlfwCodes.KEY_A, moveX < -deadzone, source = "gamepad")
        inputBridge.sendKey(GlfwCodes.KEY_D, moveX > deadzone, source = "gamepad")
        inputBridge.sendKey(GlfwCodes.KEY_W, moveY < -deadzone, source = "gamepad")
        inputBridge.sendKey(GlfwCodes.KEY_S, moveY > deadzone, source = "gamepad")

        val lookX = event.getAxisValue(MotionEvent.AXIS_Z)
        val lookY = event.getAxisValue(MotionEvent.AXIS_RZ)
        val dx = if (kotlin.math.abs(lookX) > deadzone) lookX * 14f else 0f
        val dy = if (kotlin.math.abs(lookY) > deadzone) lookY * 14f else 0f
        if (dx != 0f || dy != 0f) {
            inputBridge.sendCameraDelta(dx, dy, sensitivity = 1.0f)
        }
        return true
    }

    val isMouseOrPointer = (event.source and InputDevice.SOURCE_MOUSE) == InputDevice.SOURCE_MOUSE ||
        (event.source and InputDevice.SOURCE_MOUSE_RELATIVE) == InputDevice.SOURCE_MOUSE_RELATIVE
    if (!isMouseOrPointer) return false

    return when (event.actionMasked) {
        MotionEvent.ACTION_SCROLL -> {
            val vScroll = event.getAxisValue(MotionEvent.AXIS_VSCROLL).toDouble()
            val hScroll = event.getAxisValue(MotionEvent.AXIS_HSCROLL).toDouble()
            inputBridge.sendScroll(hScroll, vScroll)
            true
        }
        MotionEvent.ACTION_HOVER_MOVE -> {
            inputBridge.sendCursorAbsolute(event.x, event.y)
            true
        }
        MotionEvent.ACTION_BUTTON_PRESS -> {
            val btn = when (event.actionButton) {
                MotionEvent.BUTTON_PRIMARY -> GlfwCodes.MOUSE_BUTTON_LEFT
                MotionEvent.BUTTON_SECONDARY -> GlfwCodes.MOUSE_BUTTON_RIGHT
                MotionEvent.BUTTON_TERTIARY -> GlfwCodes.MOUSE_BUTTON_MIDDLE
                else -> return false
            }
            inputBridge.sendMouseButton(btn, true, source = "hw_mouse")
            true
        }
        MotionEvent.ACTION_BUTTON_RELEASE -> {
            val btn = when (event.actionButton) {
                MotionEvent.BUTTON_PRIMARY -> GlfwCodes.MOUSE_BUTTON_LEFT
                MotionEvent.BUTTON_SECONDARY -> GlfwCodes.MOUSE_BUTTON_RIGHT
                MotionEvent.BUTTON_TERTIARY -> GlfwCodes.MOUSE_BUTTON_MIDDLE
                else -> return false
            }
            inputBridge.sendMouseButton(btn, false, source = "hw_mouse")
            true
        }
        else -> false
    }
}

/**
 * Performs a real EGL14 + OpenGL ES 3/2 context creation test against the provided ANativeWindow
 * Surface, reads hardware GL_VENDOR/GL_RENDERER/GL_VERSION, clears once to deep obsidian black,
 * swaps buffers, and cleanly tears down the temporary probe context.
 */
private fun probeSurfaceEgl(
    surface: Surface,
    width: Int,
    height: Int,
    onLog: (String, String, String) -> Unit
): SurfaceHostState {
    if (!surface.isValid) {
        return SurfaceHostState(
            phase = SurfaceLifecyclePhase.ERROR,
            width = width,
            height = height,
            errorMessage = "Surface is invalid before EGL initialization."
        )
    }

    var display: EGLDisplay = EGL14.EGL_NO_DISPLAY
    var eglContext: EGLContext = EGL14.EGL_NO_CONTEXT
    var eglSurface: EGLSurface = EGL14.EGL_NO_SURFACE
    return try {
        display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        if (display == EGL14.EGL_NO_DISPLAY) {
            error("eglGetDisplay returned EGL_NO_DISPLAY")
        }
        val version = IntArray(2)
        if (!EGL14.eglInitialize(display, version, 0, version, 1)) {
            error("eglInitialize failed (err=0x${Integer.toHexString(EGL14.eglGetError())})")
        }
        val eglVersion = "${version[0]}.${version[1]}"

        val configAttribs = intArrayOf(
            EGL14.EGL_RED_SIZE, 8,
            EGL14.EGL_GREEN_SIZE, 8,
            EGL14.EGL_BLUE_SIZE, 8,
            EGL14.EGL_ALPHA_SIZE, 8,
            EGL14.EGL_DEPTH_SIZE, 24,
            EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
            EGL14.EGL_NONE
        )
        val configs = arrayOfNulls<EGLConfig>(1)
        val numConfigs = IntArray(1)
        if (!EGL14.eglChooseConfig(display, configAttribs, 0, configs, 0, 1, numConfigs, 0) || numConfigs[0] <= 0) {
            error("eglChooseConfig found no RGBA8/D24 GLES2 config (err=0x${Integer.toHexString(EGL14.eglGetError())})")
        }
        val config = configs[0] ?: error("EGLConfig was null")

        val ctxAttribs3 = intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 3, EGL14.EGL_NONE)
        eglContext = EGL14.eglCreateContext(display, config, EGL14.EGL_NO_CONTEXT, ctxAttribs3, 0)
        if (eglContext == EGL14.EGL_NO_CONTEXT) {
            val ctxAttribs2 = intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE)
            eglContext = EGL14.eglCreateContext(display, config, EGL14.EGL_NO_CONTEXT, ctxAttribs2, 0)
        }
        if (eglContext == EGL14.EGL_NO_CONTEXT) {
            error("eglCreateContext failed (err=0x${Integer.toHexString(EGL14.eglGetError())})")
        }

        val surfaceAttribs = intArrayOf(EGL14.EGL_NONE)
        eglSurface = EGL14.eglCreateWindowSurface(display, config, surface, surfaceAttribs, 0)
        if (eglSurface == EGL14.EGL_NO_SURFACE) {
            error("eglCreateWindowSurface failed (err=0x${Integer.toHexString(EGL14.eglGetError())})")
        }
        if (!EGL14.eglMakeCurrent(display, eglSurface, eglSurface, eglContext)) {
            error("eglMakeCurrent failed (err=0x${Integer.toHexString(EGL14.eglGetError())})")
        }

        val glVendor = GLES20.glGetString(GLES20.GL_VENDOR) ?: "Unknown"
        val glRenderer = GLES20.glGetString(GLES20.GL_RENDERER) ?: "Unknown"
        val glVersion = GLES20.glGetString(GLES20.GL_VERSION) ?: "Unknown"

        GLES20.glViewport(0, 0, width, height)
        GLES20.glClearColor(0.015f, 0.03f, 0.02f, 1.0f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
        EGL14.eglSwapBuffers(display, eglSurface)

        onLog("INFO", "EGL", "EGL $eglVersion OK • $glVendor / $glRenderer / $glVersion")

        SurfaceHostState(
            phase = SurfaceLifecyclePhase.ACTIVE,
            width = width,
            height = height,
            eglInitialized = true,
            eglVersion = eglVersion,
            glVendor = glVendor,
            glRenderer = glRenderer,
            glVersion = glVersion,
            errorMessage = null
        )
    } catch (t: Throwable) {
        val msg = t.message ?: t::class.java.simpleName
        onLog("ERROR", "EGL", "EGL surface probe failed: $msg")
        SurfaceHostState(
            phase = SurfaceLifecyclePhase.ERROR,
            width = width,
            height = height,
            eglInitialized = false,
            errorMessage = msg
        )
    } finally {
        if (display != EGL14.EGL_NO_DISPLAY) {
            EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
            if (eglSurface != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(display, eglSurface)
            if (eglContext != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(display, eglContext)
            EGL14.eglTerminate(display)
        }
    }
}
