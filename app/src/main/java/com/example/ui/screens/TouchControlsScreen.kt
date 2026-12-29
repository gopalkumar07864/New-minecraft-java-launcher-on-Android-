package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Gamepad
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.SportsMma
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.controls.ConnectedInputDevice
import com.example.controls.GamepadConfig
import com.example.controls.HudButtonMode
import com.example.controls.HudConflict
import com.example.controls.HudControlSpec
import com.example.controls.HudLayoutEngine
import com.example.controls.HudLayoutProfile
import com.example.controls.PvpComboProfile
import com.example.core.LauncherSettingsState
import com.example.core.ScreenRoute
import com.example.ui.components.NeonCard
import com.example.ui.components.NeonOutlineButton
import com.example.ui.components.NeonSwitch
import com.example.ui.components.ScreenHeader
import com.example.ui.theme.LocalGopalColors
import com.example.ui.theme.MonoFontFamily
import kotlin.math.roundToInt

@Composable
fun TouchControlsScreen(
    settings: LauncherSettingsState,
    layouts: List<HudLayoutProfile>,
    activeLayout: HudLayoutProfile,
    conflicts: List<HudConflict>,
    combos: List<PvpComboProfile>,
    gamepadConfig: GamepadConfig,
    connectedDevices: List<ConnectedInputDevice>,
    onBack: () -> Unit,
    onSelectLayout: (String) -> Unit,
    onCreateLayout: (String) -> Unit,
    onDuplicateLayout: (String) -> Unit,
    onDeleteLayout: (String) -> Unit,
    onMoveButton: (String, Float, Float) -> Unit,
    onAddButton: (HudControlSpec) -> Unit,
    onUpdateButton: (String, (HudControlSpec) -> HudControlSpec) -> Unit,
    onDuplicateButton: (String) -> Unit,
    onRemoveButton: (String) -> Unit,
    onReset: () -> Unit,
    onExportLayout: (Uri) -> Unit,
    onImportLayout: (Uri) -> Unit,
    onUpdateGamepad: ((GamepadConfig) -> GamepadConfig) -> Unit,
    onScanDevices: () -> Unit,
    onOpenPvpStudio: () -> Unit,
    onUpdateSettings: ((LauncherSettingsState) -> LauncherSettingsState) -> Unit
) {
    val c = LocalGopalColors.current
    var selectedBtnId by remember(activeLayout.id) {
        mutableStateOf(activeLayout.buttons.firstOrNull()?.id)
    }
    var showNewLayoutDialog by remember { mutableStateOf(false) }
    var newLayoutName by remember { mutableStateOf("") }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri -> if (uri != null) onExportLayout(uri) }
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) onImportLayout(uri) }

    val selectedBtn = activeLayout.buttons.firstOrNull { it.id == selectedBtnId }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ScreenHeader(
            title = "Custom HUD & Input Editor",
            subtitle = "${activeLayout.name} • ${activeLayout.buttons.size} buttons • Persistent",
            onBack = onBack,
            trailing = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    NeonOutlineButton(
                        text = "PvP Studio",
                        icon = Icons.Filled.SportsMma,
                        onClick = onOpenPvpStudio,
                        modifier = Modifier.testTag("open_pvp_studio_btn")
                    )
                    NeonOutlineButton(text = "Reset", onClick = onReset, icon = Icons.Filled.RestartAlt)
                }
            }
        )

        // Layout switcher bar (8 presets + custom saved layouts)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            layouts.forEach { layout ->
                val isSelected = layout.id == activeLayout.id
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (isSelected) c.accent else c.cardElevated,
                    border = BorderStroke(1.dp, if (isSelected) c.accent else c.border),
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onSelectLayout(layout.id) }
                        .testTag("hud_layout_${layout.id}")
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 12.dp)) {
                        Text(
                            text = layout.name,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (isSelected) Color(0xFF001C07) else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }

        // Layout actions
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            NeonOutlineButton("New", icon = Icons.Filled.Add, onClick = { showNewLayoutDialog = true }, modifier = Modifier.weight(1f))
            NeonOutlineButton("Copy", icon = Icons.Filled.ContentCopy, onClick = { onDuplicateLayout(activeLayout.id) }, modifier = Modifier.weight(1f))
            NeonOutlineButton("Import", icon = Icons.Filled.FileDownload, onClick = { importLauncher.launch(arrayOf("application/json", "*/*")) }, modifier = Modifier.weight(1f))
            NeonOutlineButton("Export", icon = Icons.Filled.FileUpload, onClick = { exportLauncher.launch("${activeLayout.name.replace(' ', '_')}_hud.json") }, modifier = Modifier.weight(1f))
        }

        // Conflict warning banner
        if (conflicts.isNotEmpty()) {
            NeonCard(borderColor = c.warn, contentPadding = PaddingValues(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Warning, contentDescription = null, tint = c.warn, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Key conflict: " + conflicts.joinToString("; ") { "${it.binding} (${it.buttonLabels.joinToString("/")})" },
                        style = MaterialTheme.typography.bodySmall,
                        color = c.warn
                    )
                }
            }
        }

        // Live Interactive HUD Canvas
        NeonCard(contentPadding = PaddingValues(6.dp)) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(225.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .border(1.dp, c.border, RoundedCornerShape(10.dp))
                    .testTag("hud_editor_canvas")
            ) {
                val wPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
                val hPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)

                Image(
                    painter = painterResource(R.drawable.hero_voxel_clean_1798360492719),
                    contentDescription = "HUD Preview Canvas",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(modifier = Modifier.fillMaxSize().background(Color(0x88000000)))

                activeLayout.buttons.forEach { btn ->
                    val bw = btn.widthDp.coerceIn(36f, 90f) * 0.78f
                    val bh = btn.heightDp.coerceIn(36f, 90f) * 0.78f
                    val ox = (btn.xFraction * wPx).roundToInt() - (bw * 1.1f).roundToInt()
                    val oy = (btn.yFraction * hPx).roundToInt() - (bh * 1.1f).roundToInt()
                    val isSelected = btn.id == selectedBtnId
                    val borderCol = if (isSelected) Color.Yellow else parseHexColor(btn.borderColorHex, c.accent)
                    val bgCol = parseHexColor(btn.bgColorHex, Color(0xCC06140A))

                    Box(
                        modifier = Modifier
                            .offset { IntOffset(ox.coerceIn(0, (wPx - 40f).toInt()), oy.coerceIn(0, (hPx - 40f).toInt())) }
                            .size(bw.dp, bh.dp)
                            .alpha(if (btn.visible) btn.opacity.coerceIn(0.25f, 1f) else 0.2f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(bgCol.copy(alpha = 0.78f))
                            .border(if (isSelected) 2.5.dp else 1.5.dp, borderCol, RoundedCornerShape(8.dp))
                            .clickable { selectedBtnId = btn.id }
                            .pointerInput(btn.id) {
                                detectDragGestures { change, dragAmount ->
                                    change.consume()
                                    selectedBtnId = btn.id
                                    onMoveButton(btn.id, dragAmount.x / wPx, dragAmount.y / hPx)
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = btn.label,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = parseHexColor(btn.textColorHex, Color.White),
                            maxLines = 1
                        )
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                NeonOutlineButton(
                    text = "Add Button",
                    icon = Icons.Filled.Add,
                    onClick = {
                        val added = HudControlSpec(
                            label = "NEW",
                            keyBinding = "HOTBAR_1",
                            xFraction = 0.5f,
                            yFraction = 0.5f
                        )
                        onAddButton(added)
                        selectedBtnId = added.id
                    },
                    modifier = Modifier.weight(1f).testTag("hud_add_button")
                )
                if (selectedBtn != null) {
                    NeonOutlineButton(
                        text = "Dup",
                        icon = Icons.Filled.ContentCopy,
                        onClick = { onDuplicateButton(selectedBtn.id) }
                    )
                    NeonOutlineButton(
                        text = "Del",
                        icon = Icons.Filled.Delete,
                        tint = c.danger,
                        onClick = {
                            onRemoveButton(selectedBtn.id)
                            selectedBtnId = activeLayout.buttons.firstOrNull { it.id != selectedBtn.id }?.id
                        }
                    )
                }
                if (!activeLayout.isBuiltIn) {
                    NeonOutlineButton(
                        text = "Del Layout",
                        tint = c.danger,
                        onClick = { onDeleteLayout(activeLayout.id) }
                    )
                }
            }
        }

        // Selected Button Inspector
        if (selectedBtn != null) {
            NeonCard(contentPadding = PaddingValues(12.dp)) {
                Text(
                    text = "Edit Button: ${selectedBtn.label}",
                    style = MaterialTheme.typography.titleMedium,
                    color = c.accent
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = selectedBtn.label,
                        onValueChange = { v -> onUpdateButton(selectedBtn.id) { it.copy(label = v.take(10)) } },
                        label = { Text("Label") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = selectedBtn.keyBinding,
                        onValueChange = { v -> onUpdateButton(selectedBtn.id) { it.copy(keyBinding = v.uppercase()) } },
                        label = { Text("Key / Chord (+)") },
                        singleLine = true,
                        modifier = Modifier.weight(1.6f)
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text("Quick Bindings", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    HudLayoutEngine.AVAILABLE_BINDINGS.forEach { tok ->
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = if (selectedBtn.keyBinding == tok) c.accent else c.cardElevated,
                            border = BorderStroke(1.dp, c.border),
                            modifier = Modifier.defaultMinSize(minHeight = 40.dp).clickable {
                                onUpdateButton(selectedBtn.id) { it.copy(keyBinding = tok) }
                            }
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 8.dp)) {
                                Text(
                                    tok,
                                    fontFamily = MonoFontFamily,
                                    fontSize = 10.sp,
                                    color = if (selectedBtn.keyBinding == tok) Color(0xFF001C07) else Color.White
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text("Action Mode", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    HudButtonMode.entries.forEach { mode ->
                        val active = selectedBtn.mode == mode
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (active) c.accent else c.cardElevated,
                            border = BorderStroke(1.dp, if (active) c.accent else c.border),
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                                .clickable { onUpdateButton(selectedBtn.id) { it.copy(mode = mode) } }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(mode.label, style = MaterialTheme.typography.labelMedium, color = if (active) Color(0xFF001C07) else Color.White)
                            }
                        }
                    }
                }
                if (selectedBtn.mode == HudButtonMode.COMBO && combos.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    Text("Assigned PvP Combo", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        combos.forEach { combo ->
                            val active = selectedBtn.comboId == combo.id
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (active) c.accent.copy(alpha = 0.25f) else c.cardElevated,
                                border = BorderStroke(1.dp, if (active) c.accent else c.border),
                                modifier = Modifier.defaultMinSize(minHeight = 44.dp).clickable {
                                    onUpdateButton(selectedBtn.id) { it.copy(comboId = combo.id) }
                                }
                            ) {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 10.dp)) {
                                    Text(combo.name, style = MaterialTheme.typography.labelSmall, color = Color.White, maxLines = 1)
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                LabeledSlider("Width", "${selectedBtn.widthDp.toInt()} dp", selectedBtn.widthDp, 40f..100f) { v ->
                    onUpdateButton(selectedBtn.id) { it.copy(widthDp = v) }
                }
                LabeledSlider("Height", "${selectedBtn.heightDp.toInt()} dp", selectedBtn.heightDp, 40f..100f) { v ->
                    onUpdateButton(selectedBtn.id) { it.copy(heightDp = v) }
                }
                LabeledSlider("Opacity", "${(selectedBtn.opacity * 100).toInt()}%", selectedBtn.opacity, 0.25f..1f) { v ->
                    onUpdateButton(selectedBtn.id) { it.copy(opacity = v) }
                }
                Spacer(Modifier.height(4.dp))
                Text("Border Color", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("#00FF55", "#FF3D57", "#33CCFF", "#FFB000", "#C66BFF", "#FFFFFF").forEach { hex ->
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(parseHexColor(hex, c.accent))
                                .border(
                                    if (selectedBtn.borderColorHex.equals(hex, true)) 2.5.dp else 1.dp,
                                    Color.White,
                                    RoundedCornerShape(6.dp)
                                )
                                .clickable { onUpdateButton(selectedBtn.id) { it.copy(borderColorHex = hex) } }
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Visible on Game Surface", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                    NeonSwitch(checked = selectedBtn.visible, onCheckedChange = { v -> onUpdateButton(selectedBtn.id) { it.copy(visible = v) } })
                }
            }
        }

        // Global & Hardware Input / Gamepad Section
        NeonCard(contentPadding = PaddingValues(12.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Gamepad, contentDescription = null, tint = c.accent, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Gamepad, Keyboard & Mouse", style = MaterialTheme.typography.titleMedium, color = c.accent)
                }
                NeonOutlineButton("Scan", onClick = onScanDevices)
            }
            Spacer(Modifier.height(6.dp))
            if (connectedDevices.isEmpty()) {
                Text(
                    "No external Bluetooth/USB gamepad, keyboard, or mouse detected right now.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                connectedDevices.forEach { d ->
                    Text(
                        "• [${d.category}] ${d.name}",
                        fontFamily = MonoFontFamily,
                        fontSize = 11.sp,
                        color = c.accent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            LabeledSlider("Stick Deadzone", "${(gamepadConfig.deadzone * 100).toInt()}%", gamepadConfig.deadzone, 0.05f..0.40f) { v ->
                onUpdateGamepad { it.copy(deadzone = v) }
            }
            LabeledSlider("Stick Look Sensitivity", "${String.format("%.1f", gamepadConfig.stickLookSensitivity)}", gamepadConfig.stickLookSensitivity, 4f..32f) { v ->
                onUpdateGamepad { it.copy(stickLookSensitivity = v) }
            }
            LabeledSlider("Mouse Sensitivity", "${String.format("%.1f", gamepadConfig.mouseSensitivity)}x", gamepadConfig.mouseSensitivity, 0.3f..3.0f) { v ->
                onUpdateGamepad { it.copy(mouseSensitivity = v) }
            }
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Invert Y Axis", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                NeonSwitch(checked = gamepadConfig.invertY, onCheckedChange = { v -> onUpdateGamepad { it.copy(invertY = v) } })
            }
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Keyboard & Mouse Input", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                NeonSwitch(checked = settings.enableKeyboardMouse, onCheckedChange = { v -> onUpdateSettings { it.copy(enableKeyboardMouse = v) } })
            }
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Gamepad / Controller Support", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                NeonSwitch(checked = settings.enableGamepad, onCheckedChange = { v -> onUpdateSettings { it.copy(enableGamepad = v) } })
            }
        }
        Spacer(Modifier.height(10.dp))
    }

    if (showNewLayoutDialog) {
        AlertDialog(
            onDismissRequest = { showNewLayoutDialog = false },
            title = { Text("Create HUD Layout") },
            text = {
                OutlinedTextField(
                    value = newLayoutName,
                    onValueChange = { newLayoutName = it },
                    label = { Text("Layout Name") },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onCreateLayout(newLayoutName.ifBlank { "Custom Layout" })
                    newLayoutName = ""
                    showNewLayoutDialog = false
                }) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showNewLayoutDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun LabeledSlider(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit
) {
    val c = LocalGopalColors.current
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
        Text(valueText, fontFamily = MonoFontFamily, style = MaterialTheme.typography.labelSmall, color = c.accent)
    }
    Slider(
        value = value.coerceIn(range.start, range.endInclusive),
        onValueChange = onChange,
        valueRange = range,
        colors = SliderDefaults.colors(thumbColor = c.accent, activeTrackColor = c.accent)
    )
}

internal fun parseHexColor(hex: String, fallback: Color): Color {
    return runCatching {
        Color(android.graphics.Color.parseColor(hex))
    }.getOrDefault(fallback)
}
