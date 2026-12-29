package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.controls.ComboActionStep
import com.example.controls.ComboActionType
import com.example.controls.ComboExecutionState
import com.example.controls.HudLayoutProfile
import com.example.controls.PvpComboProfile
import com.example.controls.ServerControlProfile
import com.example.core.ServerEntry
import com.example.ui.components.NeonCard
import com.example.ui.components.NeonOutlineButton
import com.example.ui.components.NeonSwitch
import com.example.ui.components.ScreenHeader
import com.example.ui.theme.LocalGopalColors
import com.example.ui.theme.MonoFontFamily

@Composable
fun PvpStudioScreen(
    combos: List<PvpComboProfile>,
    execution: ComboExecutionState,
    serverProfiles: List<ServerControlProfile>,
    activeServerProfileId: String?,
    servers: List<ServerEntry>,
    hudLayouts: List<HudLayoutProfile>,
    onBack: () -> Unit,
    onCreateCombo: (String) -> Unit,
    onDeleteCombo: (String) -> Unit,
    onAddStep: (String, ComboActionStep) -> Unit,
    onRemoveStep: (String, String) -> Unit,
    onDuplicateStep: (String, String) -> Unit,
    onMoveStep: (String, String, Int) -> Unit,
    onRunCombo: (String) -> Unit,
    onCancelCombo: () -> Unit,
    onToggleManualMode: (Boolean) -> Unit,
    onStartRecording: () -> Unit,
    onRecordTap: (ComboActionType, String) -> Unit,
    onStopRecording: (String) -> Unit,
    onExportCombos: (Uri) -> Unit,
    onImportCombos: (Uri) -> Unit,
    onUpsertServerProfile: (ServerControlProfile) -> Unit,
    onDeleteServerProfile: (String) -> Unit,
    onActivateServerProfile: (String?) -> Unit,
    recommendTiming: (Int?) -> Pair<Float, String>
) {
    val c = LocalGopalColors.current
    var tab by remember { mutableIntStateOf(0) } // 0 = Combos, 1 = Server Profiles
    var selectedComboId by remember(combos.size) { mutableStateOf(combos.firstOrNull()?.id) }
    var showNewComboDialog by remember { mutableStateOf(false) }
    var newComboName by remember { mutableStateOf("") }
    var showNewStepDialog by remember { mutableStateOf(false) }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri -> if (uri != null) onExportCombos(uri) }
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) onImportCombos(uri) }

    val selectedCombo = combos.firstOrNull { it.id == selectedComboId } ?: combos.firstOrNull()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ScreenHeader(
            title = "PvP Combo & Profile Studio",
            subtitle = "Configurable input sequences • Manual mode supported",
            onBack = onBack,
            trailing = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (tab == 0) c.accent else c.cardElevated,
                        border = BorderStroke(1.dp, c.border),
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp).clickable { tab = 0 }
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 12.dp)) {
                            Text("Combos", color = if (tab == 0) Color(0xFF001C07) else Color.White, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (tab == 1) c.accent else c.cardElevated,
                        border = BorderStroke(1.dp, c.border),
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp).clickable { tab = 1 }
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 12.dp)) {
                            Text("Servers", color = if (tab == 1) Color(0xFF001C07) else Color.White, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        )

        // Multiplayer rules & manual mode safety banner
        NeonCard(borderColor = c.warn, contentPadding = PaddingValues(10.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Filled.Warning, contentDescription = null, tint = c.warn, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text("Manual-Input Mode (Anti-Cheat Safe)", style = MaterialTheme.typography.labelLarge, color = Color.White)
                        Text(
                            "Never bypasses anti-cheat or packet rules. Disable automated sequences on servers that forbid macros.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                NeonSwitch(checked = execution.isManualOnlyMode, onCheckedChange = onToggleManualMode)
            }
        }

        // Execution diagnostics bar
        NeonCard(borderColor = if (execution.isRunning) c.accent else c.border, contentPadding = PaddingValues(10.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (execution.isRunning) "Running: ${execution.activeComboName} (${execution.currentStepIndex + 1}/${execution.totalSteps})"
                        else "Execution Diagnostics",
                        style = MaterialTheme.typography.labelLarge,
                        color = if (execution.isRunning) c.accent else Color.White
                    )
                    Text(
                        text = execution.lastDiagnostic,
                        fontFamily = MonoFontFamily,
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (execution.isRunning) {
                    NeonOutlineButton("Stop", icon = Icons.Filled.Stop, tint = c.danger, onClick = onCancelCombo)
                }
            }
        }

        if (tab == 0) {
            // Combo selector strip
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                combos.forEach { combo ->
                    val sel = combo.id == selectedCombo?.id
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (sel) c.accent else c.cardElevated,
                        border = BorderStroke(1.dp, if (sel) c.accent else c.border),
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp).clickable { selectedComboId = combo.id }
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 12.dp)) {
                            Text(
                                combo.name,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (sel) Color(0xFF001C07) else Color.White,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                NeonOutlineButton("New", icon = Icons.Filled.Add, onClick = { showNewComboDialog = true }, modifier = Modifier.weight(1f))
                NeonOutlineButton(
                    text = if (execution.isRecording) "Save (${execution.recordedStepsCount})" else "Record",
                    icon = Icons.Filled.FiberManualRecord,
                    tint = if (execution.isRecording) c.danger else c.accent,
                    onClick = {
                        if (execution.isRecording) onStopRecording("Recorded Combo") else onStartRecording()
                    },
                    modifier = Modifier.weight(1f)
                )
                NeonOutlineButton("Import", icon = Icons.Filled.FileDownload, onClick = { importLauncher.launch(arrayOf("application/json", "*/*")) }, modifier = Modifier.weight(1f))
                NeonOutlineButton("Export", icon = Icons.Filled.FileUpload, onClick = { exportLauncher.launch("gopal_pvp_combos.json") }, modifier = Modifier.weight(1f))
            }

            if (execution.isRecording) {
                NeonCard(borderColor = c.danger, contentPadding = PaddingValues(10.dp)) {
                    Text("Tap inputs to record timestamps:", style = MaterialTheme.typography.labelMedium, color = c.danger)
                    Spacer(Modifier.height(6.dp))
                    Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("1", "2", "3", "4", "5").forEach { slot ->
                            NeonOutlineButton("Slot $slot", onClick = { onRecordTap(ComboActionType.HOTBAR_SLOT, slot) })
                        }
                        NeonOutlineButton("LMB", onClick = { onRecordTap(ComboActionType.MOUSE_CLICK, "BTN_LEFT") })
                        NeonOutlineButton("RMB", onClick = { onRecordTap(ComboActionType.MOUSE_CLICK, "BTN_RIGHT") })
                        NeonOutlineButton("W", onClick = { onRecordTap(ComboActionType.KEY_TAP, "KEY_W") })
                        NeonOutlineButton("Shift", onClick = { onRecordTap(ComboActionType.KEY_TAP, "KEY_SHIFT") })
                    }
                }
            }

            if (selectedCombo != null) {
                NeonCard(contentPadding = PaddingValues(12.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(selectedCombo.name, style = MaterialTheme.typography.titleMedium, color = c.accent)
                            Text(
                                "${selectedCombo.steps.size} steps • Est. ${selectedCombo.estimatedDurationMs()} ms total",
                                fontFamily = MonoFontFamily,
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            NeonOutlineButton(
                                text = "Test",
                                icon = Icons.Filled.PlayArrow,
                                onClick = { onRunCombo(selectedCombo.id) },
                                modifier = Modifier.testTag("run_combo_btn")
                            )
                            NeonOutlineButton(
                                text = "Del",
                                icon = Icons.Filled.Delete,
                                tint = c.danger,
                                onClick = { onDeleteCombo(selectedCombo.id) }
                            )
                        }
                    }
                    if (selectedCombo.description.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(selectedCombo.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Spacer(Modifier.height(8.dp))
                    selectedCombo.steps.forEachIndexed { idx, step ->
                        val isActiveStep = execution.activeComboId == selectedCombo.id && execution.currentStepIndex == idx
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 3.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (isActiveStep) c.accent.copy(alpha = 0.2f) else c.inputBg)
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "${idx + 1}. ${step.summary()}",
                                fontFamily = MonoFontFamily,
                                fontSize = 11.sp,
                                color = if (isActiveStep) c.accent else Color.White,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            IconButton(onClick = { onMoveStep(selectedCombo.id, step.id, -1) }) {
                                Icon(Icons.Filled.ArrowUpward, contentDescription = "Move Up", tint = Color.White, modifier = Modifier.size(16.dp))
                            }
                            IconButton(onClick = { onMoveStep(selectedCombo.id, step.id, 1) }) {
                                Icon(Icons.Filled.ArrowDownward, contentDescription = "Move Down", tint = Color.White, modifier = Modifier.size(16.dp))
                            }
                            IconButton(onClick = { onDuplicateStep(selectedCombo.id, step.id) }) {
                                Icon(Icons.Filled.ContentCopy, contentDescription = "Duplicate", tint = c.accent, modifier = Modifier.size(16.dp))
                            }
                            IconButton(onClick = { onRemoveStep(selectedCombo.id, step.id) }) {
                                Icon(Icons.Filled.Delete, contentDescription = "Delete", tint = c.danger, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    NeonOutlineButton(
                        text = "Add Action Step",
                        icon = Icons.Filled.Add,
                        onClick = { showNewStepDialog = true },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        } else {
            // Per-Server Profiles Tab
            var sName by remember { mutableStateOf(servers.firstOrNull()?.name ?: "") }
            var sAddr by remember { mutableStateOf(servers.firstOrNull()?.address ?: "") }
            NeonCard(contentPadding = PaddingValues(12.dp)) {
                Text("Create Per-Server Control Profile", style = MaterialTheme.typography.titleMedium, color = c.accent)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(value = sName, onValueChange = { sName = it }, label = { Text("Server Name") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = sAddr, onValueChange = { sAddr = it }, label = { Text("Address") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                Spacer(Modifier.height(6.dp))
                NeonOutlineButton(
                    text = "Save Server Profile",
                    icon = Icons.Filled.Add,
                    onClick = {
                        if (sAddr.isNotBlank()) {
                            val matchLatency = servers.firstOrNull { it.address.equals(sAddr.trim(), true) }?.latencyMs
                            val (recMult, recNote) = recommendTiming(matchLatency)
                            onUpsertServerProfile(
                                ServerControlProfile(
                                    serverName = sName.ifBlank { sAddr.trim() },
                                    serverAddress = sAddr.trim(),
                                    hudLayoutId = hudLayouts.firstOrNull { it.id == "preset_pvp" }?.id ?: hudLayouts.first().id,
                                    timingMultiplier = recMult,
                                    notes = recNote
                                )
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }

            serverProfiles.forEach { profile ->
                val isActive = profile.id == activeServerProfileId
                val matchServer = servers.firstOrNull { it.address.equals(profile.serverAddress, true) }
                val (_, pingTip) = recommendTiming(matchServer?.latencyMs)
                NeonCard(borderColor = if (isActive) c.accent else c.border, contentPadding = PaddingValues(12.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(profile.serverName, style = MaterialTheme.typography.titleMedium, color = if (isActive) c.accent else Color.White)
                            Text("${profile.serverAddress} • Timing ${String.format("%.2f", profile.timingMultiplier)}x", fontFamily = MonoFontFamily, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(pingTip, style = MaterialTheme.typography.bodySmall, color = c.warn)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            NeonOutlineButton(if (isActive) "Active" else "Apply", onClick = { onActivateServerProfile(profile.id) })
                            NeonOutlineButton("Del", tint = c.danger, onClick = { onDeleteServerProfile(profile.id) })
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text("Timing Multiplier (${String.format("%.2f", profile.timingMultiplier)}x)", style = MaterialTheme.typography.labelSmall, color = Color.White)
                    Slider(
                        value = profile.timingMultiplier,
                        onValueChange = { v -> onUpsertServerProfile(profile.copy(timingMultiplier = v)) },
                        valueRange = 0.7f..2.5f,
                        colors = SliderDefaults.colors(thumbColor = c.accent, activeTrackColor = c.accent)
                    )
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Manual-Input Only (Safe)", style = MaterialTheme.typography.bodySmall, color = Color.White)
                        NeonSwitch(
                            checked = profile.manualInputOnly,
                            onCheckedChange = { v -> onUpsertServerProfile(profile.copy(manualInputOnly = v)) }
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
    }

    if (showNewComboDialog) {
        AlertDialog(
            onDismissRequest = { showNewComboDialog = false },
            title = { Text("New PvP Combo") },
            text = { OutlinedTextField(value = newComboName, onValueChange = { newComboName = it }, label = { Text("Combo Name") }, singleLine = true) },
            confirmButton = {
                TextButton(onClick = {
                    onCreateCombo(newComboName.ifBlank { "My Combo" })
                    newComboName = ""
                    showNewComboDialog = false
                }) { Text("Create") }
            },
            dismissButton = { TextButton(onClick = { showNewComboDialog = false }) { Text("Cancel") } }
        )
    }

    if (showNewStepDialog && selectedCombo != null) {
        var stepType by remember { mutableStateOf(ComboActionType.HOTBAR_SLOT) }
        var target by remember { mutableStateOf("4") }
        var holdMs by remember { mutableStateOf("35") }
        var delayMs by remember { mutableStateOf("40") }
        AlertDialog(
            onDismissRequest = { showNewStepDialog = false },
            title = { Text("Add Combo Step") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ComboActionType.entries.forEach { t ->
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = if (stepType == t) c.accent else c.cardElevated,
                                modifier = Modifier.clickable { stepType = t }
                            ) {
                                Text(t.displayName, fontSize = 10.sp, color = if (stepType == t) Color(0xFF001C07) else Color.White, modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp))
                            }
                        }
                    }
                    OutlinedTextField(value = target, onValueChange = { target = it }, label = { Text("Target (1-9, KEY_W, BTN_RIGHT)") }, singleLine = true)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = holdMs, onValueChange = { holdMs = it }, label = { Text("Hold ms") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = delayMs, onValueChange = { delayMs = it }, label = { Text("Wait ms") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    onAddStep(
                        selectedCombo.id,
                        ComboActionStep(
                            type = stepType,
                            target = target.trim(),
                            holdDurationMs = holdMs.toLongOrNull()?.coerceIn(5L, 5000L) ?: 35L,
                            delayAfterMs = delayMs.toLongOrNull()?.coerceIn(0L, 5000L) ?: 35L
                        )
                    )
                    showNewStepDialog = false
                }) { Text("Add") }
            },
            dismissButton = { TextButton(onClick = { showNewStepDialog = false }) { Text("Cancel") } }
        )
    }
}
