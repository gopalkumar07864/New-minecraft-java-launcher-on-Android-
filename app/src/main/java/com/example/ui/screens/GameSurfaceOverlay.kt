package com.example.ui.screens

import android.view.Surface
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.controls.HudButtonMode
import com.example.controls.HudControlSpec
import com.example.core.DeviceTelemetry
import com.example.core.LauncherSettingsState
import com.example.core.ScreenRoute
import com.example.graphics.MinecraftSurfaceHost
import com.example.graphics.SurfaceHostState
import com.example.graphics.SurfaceLifecyclePhase
import com.example.launcher.GameInputBridge
import com.example.launcher.GameSessionPhase
import com.example.launcher.GameSessionState
import com.example.launcher.GlfwCodes
import com.example.launcher.InputBridgeState
import com.example.ui.theme.LocalGopalColors
import com.example.ui.theme.MonoFontFamily
import kotlin.math.roundToInt

/**
 * Fullscreen landscape game host backed by a real hardware-accelerated Android SurfaceView
 * and EGL14 lifecycle probe.
 *
 * - Never shows fake gameplay backgrounds or simulated Minecraft frames.
 * - Sends real press/release (KEY DOWN / KEY UP / MOUSE DOWN / MOUSE UP / chords / camera delta)
 *   events through GameInputBridge to an attached native GLFW/LWJGL sink.
 * - Triggers live custom HUD layouts & PvP combos directly from HudLayoutEngine / MacroComboEngine.
 * - When a native bridge is running, diagnostic chrome stays hidden unless developer mode is on.
 * - When required native ELF bridge libraries are missing or preflight fails, displays an honest,
 *   actionable engineering error panel with live logs.
 */
@Composable
fun GameSurfaceOverlay(
    settings: LauncherSettingsState,
    telemetry: DeviceTelemetry,
    hudButtons: List<HudControlSpec>,
    sessionState: GameSessionState,
    inputState: InputBridgeState,
    inputBridge: GameInputBridge,
    hasActiveNativeBridge: Boolean,
    onTriggerCombo: (String) -> Unit,
    onCancelCombos: () -> Unit,
    onSurfaceReady: (Surface, Int, Int) -> Unit,
    onSurfaceResized: (Int, Int) -> Unit,
    onSurfaceDestroyed: () -> Unit,
    onActivityPause: () -> Unit,
    onActivityResume: () -> Unit,
    onLog: (String, String, String) -> Unit,
    onNavigateToSetup: (ScreenRoute) -> Unit,
    onClose: () -> Unit
) {
    val c = LocalGopalColors.current
    var surfaceState by remember { mutableStateOf(SurfaceHostState()) }
    var showDiagnostics by remember(settings.debugMode) { mutableStateOf(settings.debugMode) }
    var activeTab by remember { mutableStateOf(0) } // 0 = Status, 1 = Log

    val isActivelyRendering = sessionState.phase == GameSessionPhase.RUNNING ||
        sessionState.phase == GameSessionPhase.LAUNCHING_JVM
    val hasBlockingError = sessionState.phase == GameSessionPhase.NATIVE_BRIDGE_MISSING ||
        sessionState.phase == GameSessionPhase.PREFLIGHT_FAILED ||
        sessionState.phase == GameSessionPhase.ERROR ||
        surfaceState.phase == SurfaceLifecyclePhase.ERROR

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        val wPx = constraints.maxWidth.toFloat()
        val hPx = constraints.maxHeight.toFloat()

        // 1. Real hardware-accelerated Android SurfaceView + EGL14/GLES2-3 host
        MinecraftSurfaceHost(
            inputBridge = inputBridge,
            renderScalePercent = settings.resolutionScale,
            hasActiveNativeBridge = hasActiveNativeBridge,
            onSurfaceReady = onSurfaceReady,
            onSurfaceResized = onSurfaceResized,
            onSurfaceDestroyed = {
                onCancelCombos()
                onSurfaceDestroyed()
            },
            onActivityPause = {
                onCancelCombos()
                onActivityPause()
            },
            onActivityResume = onActivityResume,
            onSurfaceStateChanged = { surfaceState = it },
            onLog = onLog,
            modifier = Modifier.fillMaxSize()
        )

        // 2. Camera look drag surface behind buttons (dispatches real dx/dy deltas)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .testTag("camera_look_area")
                .pointerInput(inputBridge) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        inputBridge.sendCameraDelta(dragAmount.x, dragAmount.y, sensitivity = 1.0f)
                    }
                }
        )

        // 3. Real blocking error / native bridge audit panel (never hidden; never faked!)
        if (hasBlockingError && !isActivelyRendering) {
            NativeBridgeDiagnosticsPanel(
                sessionState = sessionState,
                surfaceState = surfaceState,
                inputState = inputState,
                selectedTab = activeTab,
                onSelectTab = { activeTab = it },
                onOpenVersions = {
                    onClose()
                    onNavigateToSetup(ScreenRoute.VERSIONS)
                },
                onOpenJava = {
                    onClose()
                    onNavigateToSetup(ScreenRoute.JAVA)
                },
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 64.dp, vertical = 56.dp)
            )
        }

        // 4. Optional live Developer Diagnostics Drawer (only when debugMode is enabled or toggled)
        AnimatedVisibility(
            visible = showDiagnostics && isActivelyRendering,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = 16.dp, top = 60.dp)
        ) {
            DeveloperHudDrawer(
                sessionState = sessionState,
                surfaceState = surfaceState,
                inputState = inputState
            )
        }

        // 5. Top HUD strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 8.dp)
                .align(Alignment.TopCenter),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color(0xD9050E07),
                    border = BorderStroke(
                        1.dp,
                        when {
                            isActivelyRendering -> c.accent
                            hasBlockingError -> c.danger
                            else -> c.warn
                        }
                    )
                ) {
                    val statusTag = when (sessionState.phase) {
                        GameSessionPhase.RUNNING -> "LIVE"
                        GameSessionPhase.LAUNCHING_JVM -> "BOOT"
                        GameSessionPhase.PAUSED -> "PAUSE"
                        GameSessionPhase.NATIVE_BRIDGE_MISSING -> "NO BRIDGE"
                        GameSessionPhase.PREFLIGHT_FAILED -> "SETUP"
                        GameSessionPhase.ERROR -> "ERROR"
                        else -> surfaceState.phase.name
                    }
                    Text(
                        text = if (settings.showFpsOverlay) {
                            "$statusTag  •  ${telemetry.measuredFps} FPS  •  ${telemetry.usedRamMb}/${telemetry.totalRamMb} MB  •  ${settings.selectedRendererId.uppercase()}  •  ${surfaceState.width}x${surfaceState.height}"
                        } else {
                            "$statusTag  •  MC ${settings.selectedVersionId}  •  ${settings.selectedRendererId.uppercase()}"
                        },
                        fontFamily = MonoFontFamily,
                        fontSize = 11.sp,
                        color = if (hasBlockingError) c.danger else c.accent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }

                // ESC key (press/release) for real Minecraft pause menu
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color(0xD9050E07),
                    border = BorderStroke(1.dp, c.border),
                    modifier = Modifier
                        .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .testTag("game_esc_button")
                        .pointerInput(inputBridge) {
                            awaitEachGesture {
                                awaitFirstDown(requireUnconsumed = false)
                                inputBridge.sendKey(GlfwCodes.KEY_ESCAPE, true, source = "touch_hud")
                                waitForUpOrCancellation()
                                inputBridge.sendKey(GlfwCodes.KEY_ESCAPE, false, source = "touch_hud")
                            }
                        }
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 12.dp)) {
                        Text(
                            text = "ESC",
                            fontFamily = MonoFontFamily,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                if (isActivelyRendering) {
                    IconButton(
                        onClick = { showDiagnostics = !showDiagnostics },
                        modifier = Modifier.testTag("toggle_dev_hud_button")
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = if (showDiagnostics) c.accent.copy(alpha = 0.22f) else Color(0xD9050E07),
                            border = BorderStroke(1.dp, if (showDiagnostics) c.accent else c.border),
                            modifier = Modifier.size(38.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Filled.BugReport,
                                    contentDescription = "Toggle Developer Diagnostics",
                                    tint = if (showDiagnostics) c.accent else Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                IconButton(
                    onClick = onClose,
                    modifier = Modifier.testTag("exit_game_surface_button")
                ) {
                    Surface(
                        shape = CircleShape,
                        color = Color(0xD9050E07),
                        border = BorderStroke(1.dp, c.border),
                        modifier = Modifier.size(38.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Filled.Close,
                                contentDescription = "Exit Game Surface",
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }

        // 6. Real Press-and-Release Touch Controls from active custom HUD layout
        val density = LocalDensity.current
        val globalScale = (settings.touchButtonSize / 100f).coerceIn(0.75f, 1.4f)
        val globalAlpha = (settings.touchOpacity / 100f).coerceIn(0.25f, 1f)

        hudButtons.filter { it.visible }.forEach { btn ->
            val bwDp = (btn.widthDp * globalScale).coerceIn(48f, 110f).dp
            val bhDp = (btn.heightDp * globalScale).coerceIn(48f, 110f).dp
            val bwPx = with(density) { bwDp.toPx() }
            val bhPx = with(density) { bhDp.toPx() }
            val maxX = (wPx - bwPx).coerceAtLeast(0f)
            val maxY = (hPx - bhPx).coerceAtLeast(0f)
            val x = (btn.xFraction * wPx - bwPx / 2f).coerceIn(0f, maxX).roundToInt()
            val y = (btn.yFraction * hPx - bhPx / 2f).coerceIn(0f, maxY).roundToInt()

            val tokens = remember(btn.keyBinding) { btn.bindingTokens() }
            val primaryCode = remember(tokens) {
                tokens.firstOrNull()?.let { GlfwCodes.fromControlKeyId(it) } ?: (false to GlfwCodes.KEY_UNKNOWN)
            }
            val isPressed = if (primaryCode.first) {
                primaryCode.second in inputState.heldMouseButtons
            } else {
                primaryCode.second in inputState.heldKeys
            }
            val borderCol = parseHexColor(btn.borderColorHex, c.accent)
            val bgCol = parseHexColor(btn.bgColorHex, Color(0xAA0A160D))
            val textCol = parseHexColor(btn.textColorHex, Color.White)
            val alphaVal = (btn.opacity * globalAlpha).coerceIn(0.22f, 1f)

            Box(
                modifier = Modifier
                    .offset { IntOffset(x, y) }
                    .size(bwDp, bhDp)
                    .defaultMinSize(48.dp, 48.dp)
                    .alpha(if (isPressed) 1f else alphaVal)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (isPressed) borderCol.copy(alpha = 0.35f) else bgCol.copy(alpha = 0.72f))
                    .border(
                        width = if (isPressed) 2.2.dp else 1.5.dp,
                        color = if (isPressed) borderCol else borderCol.copy(alpha = 0.85f),
                        shape = RoundedCornerShape(10.dp)
                    )
                    .testTag("touch_btn_${btn.id}")
                    .pointerInput(btn.id, btn.keyBinding, btn.mode, btn.comboId, inputBridge) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false)
                            when (btn.mode) {
                                HudButtonMode.COMBO -> {
                                    val cid = btn.comboId
                                    if (!cid.isNullOrBlank()) onTriggerCombo(cid)
                                    waitForUpOrCancellation()
                                }
                                HudButtonMode.TOGGLE -> {
                                    if (tokens.size == 1 && tokens[0].equals("KEY_SHIFT", true)) {
                                        inputBridge.toggleSneakLatch()
                                    } else {
                                        val nextDown = !isPressed
                                        tokens.forEach { t -> inputBridge.sendControlAction(t, nextDown, source = "touch_toggle") }
                                    }
                                    waitForUpOrCancellation()
                                }
                                HudButtonMode.TAP -> {
                                    tokens.forEach { t -> inputBridge.sendControlAction(t, true, source = "touch_tap") }
                                    waitForUpOrCancellation()
                                    tokens.forEach { t -> inputBridge.sendControlAction(t, false, source = "touch_tap") }
                                }
                                HudButtonMode.HOLD -> {
                                    tokens.forEach { t -> inputBridge.sendControlAction(t, true, source = "touch") }
                                    waitForUpOrCancellation()
                                    tokens.forEach { t -> inputBridge.sendControlAction(t, false, source = "touch") }
                                }
                            }
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = btn.label,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = if (isPressed) borderCol else textCol
                )
            }
        }
    }
}

@Composable
private fun NativeBridgeDiagnosticsPanel(
    sessionState: GameSessionState,
    surfaceState: SurfaceHostState,
    inputState: InputBridgeState,
    selectedTab: Int,
    onSelectTab: (Int) -> Unit,
    onOpenVersions: () -> Unit,
    onOpenJava: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = LocalGopalColors.current
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color(0xEC061008),
        border = BorderStroke(1.dp, c.danger.copy(alpha = 0.85f)),
        modifier = modifier
            .widthIn(max = 580.dp)
            .fillMaxWidth()
            .fillMaxHeight(0.84f)
            .testTag("native_bridge_diagnostics_panel")
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Filled.Error, contentDescription = null, tint = c.danger, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text(
                            text = sessionState.statusHeadline,
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Real EGL Surface: ${surfaceState.phase.name} • ${surfaceState.width}x${surfaceState.height} • Input sink: ${if (inputState.isNativeSinkAttached) "CONNECTED" else "UNCONNECTED"}",
                            fontFamily = MonoFontFamily,
                            fontSize = 10.sp,
                            color = if (surfaceState.eglInitialized) c.accent else c.warn,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    DiagTabChip(label = "Status", selected = selectedTab == 0, onClick = { onSelectTab(0) })
                    DiagTabChip(label = "Log (${sessionState.liveLogs.size})", selected = selectedTab == 1, onClick = { onSelectTab(1) })
                }
            }

            Spacer(Modifier.height(8.dp))

            if (selectedTab == 0) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = sessionState.detailMessage.ifBlank {
                            surfaceState.errorMessage ?: "Waiting for surface initialization..."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFDDDDDD)
                    )

                    if (surfaceState.eglInitialized) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Color(0xFF0A170D),
                            border = BorderStroke(1.dp, c.accent.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "EGL ${surfaceState.eglVersion} ACTIVE  •  ${surfaceState.glVendor} / ${surfaceState.glRenderer} (${surfaceState.glVersion})",
                                fontFamily = MonoFontFamily,
                                fontSize = 10.sp,
                                color = c.accent,
                                modifier = Modifier.padding(8.dp)
                            )
                        }
                    }

                    val audit = sessionState.bridgeAudit
                    if (audit != null) {
                        audit.components.forEach { comp ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color(0xFF0B140D))
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (comp.isPresent) Icons.Filled.CheckCircle else Icons.Filled.Error,
                                    contentDescription = null,
                                    tint = if (comp.isPresent) c.accent else if (comp.required) c.danger else c.warn,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${comp.displayName} (${comp.fileName})",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = comp.foundPath ?: if (comp.required) "MISSING — ${comp.purpose}" else "Optional — ${comp.purpose}",
                                        fontFamily = MonoFontFamily,
                                        fontSize = 9.sp,
                                        color = if (comp.isPresent) c.accent else Color(0xFFAAAAAA),
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color(0xFF040905),
                    border = BorderStroke(1.dp, c.border),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(8.dp)
                    ) {
                        Text(
                            text = "File: ${sessionState.logFilePath}",
                            fontFamily = MonoFontFamily,
                            fontSize = 9.sp,
                            color = c.accent
                        )
                        Spacer(Modifier.height(4.dp))
                        val lines = if (sessionState.liveLogs.isEmpty()) {
                            listOf("No launch log entries recorded yet.")
                        } else {
                            sessionState.liveLogs
                        }
                        lines.forEach { line ->
                            Text(
                                text = line,
                                fontFamily = MonoFontFamily,
                                fontSize = 9.sp,
                                lineHeight = 13.sp,
                                color = when {
                                    line.contains("[ERROR/") -> c.danger
                                    line.contains("[WARN/") -> c.warn
                                    else -> Color(0xFFD0DDD2)
                                }
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color(0xFF0D1D11),
                    border = BorderStroke(1.dp, c.border),
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 48.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onOpenVersions)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(Icons.Filled.Layers, contentDescription = null, tint = c.accent, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Versions", style = MaterialTheme.typography.labelLarge, color = Color.White)
                    }
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color(0xFF0D1D11),
                    border = BorderStroke(1.dp, c.border),
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 48.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onOpenJava)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(Icons.Filled.Memory, contentDescription = null, tint = c.accent, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Java Runtime", style = MaterialTheme.typography.labelLarge, color = Color.White)
                    }
                }
            }
        }
    }
}

@Composable
private fun DiagTabChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val c = LocalGopalColors.current
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (selected) c.accent.copy(alpha = 0.2f) else Color(0xFF0B140D),
        border = BorderStroke(1.dp, if (selected) c.accent else c.border),
        modifier = Modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 10.dp)) {
            Text(
                text = label,
                fontFamily = MonoFontFamily,
                fontSize = 10.sp,
                color = if (selected) c.accent else Color.White
            )
        }
    }
}

@Composable
private fun DeveloperHudDrawer(
    sessionState: GameSessionState,
    surfaceState: SurfaceHostState,
    inputState: InputBridgeState
) {
    val c = LocalGopalColors.current
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = Color(0xD9050E07),
        border = BorderStroke(1.dp, c.border),
        modifier = Modifier.width(290.dp)
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Terminal, contentDescription = null, tint = c.accent, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(6.dp))
                Text("Developer Diagnostics", fontFamily = MonoFontFamily, fontSize = 10.sp, color = c.accent)
            }
            Text(
                text = "Surface: ${surfaceState.phase.name} (${surfaceState.width}x${surfaceState.height})",
                fontFamily = MonoFontFamily,
                fontSize = 9.sp,
                color = Color.White
            )
            Text(
                text = "Held Keys: ${inputState.heldKeys.joinToString { GlfwCodes.labelForGlfwKey(it) }.ifEmpty { "none" }}",
                fontFamily = MonoFontFamily,
                fontSize = 9.sp,
                color = Color.White
            )
            Text(
                text = "Input: ${inputState.deliveredEventCount} delivered / ${inputState.droppedEventCount} dropped",
                fontFamily = MonoFontFamily,
                fontSize = 9.sp,
                color = Color(0xFFBBD1BE)
            )
            Text(
                text = "Camera Δ: (${String.format("%.0f", inputState.totalCameraDeltaX)}, ${String.format("%.0f", inputState.totalCameraDeltaY)})",
                fontFamily = MonoFontFamily,
                fontSize = 9.sp,
                color = Color(0xFFBBD1BE)
            )
            sessionState.liveLogs.takeLast(3).forEach { line ->
                Text(
                    text = line,
                    fontFamily = MonoFontFamily,
                    fontSize = 8.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = Color(0xFF9FB8A3)
                )
            }
        }
    }
}
