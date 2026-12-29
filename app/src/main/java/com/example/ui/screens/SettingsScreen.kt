package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.core.AuthAccountState
import com.example.core.LauncherLogItem
import com.example.core.LauncherSettingsState
import com.example.core.ScreenRoute
import com.example.launcher.PlayerSkinProfile
import com.example.ui.components.NeonCard
import com.example.ui.components.NeonOutlineButton
import com.example.ui.components.NeonSwitch
import com.example.ui.components.ScreenHeader
import com.example.ui.theme.LocalGopalColors
import com.example.ui.theme.MonoFontFamily

@Composable
fun SettingsScreen(
    settings: LauncherSettingsState,
    authState: AuthAccountState,
    skinProfile: PlayerSkinProfile?,
    skinLoading: Boolean,
    elyByBusy: Boolean,
    logs: List<LauncherLogItem>,
    cacheSizeBytes: Long,
    onBack: () -> Unit,
    onUpdateSettings: ((LauncherSettingsState) -> LauncherSettingsState) -> Unit,
    onClearCache: () -> Unit,
    onClearLogs: () -> Unit,
    onExportSettings: (Uri) -> Unit,
    onRequestMicrosoftAuth: () -> Unit,
    onElyBySignIn: (String, String) -> Unit,
    onSaveOfflineProfile: (String) -> Unit,
    onSignOut: () -> Unit,
    onFetchSkinProfile: (String) -> Unit,
    onUploadSkinUri: (Uri, Boolean) -> Unit,
    onNavigate: (ScreenRoute) -> Unit,
    formatBytes: (Long) -> String
) {
    val c = LocalGopalColors.current
    var section by remember { mutableStateOf("General") }
    val sections = listOf("General", "Account", "Skin", "Storage", "Logs", "Backup", "About")

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri -> if (uri != null) onExportSettings(uri) }

    val skinPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri -> if (uri != null) onUploadSkinUri(uri, false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ScreenHeader(
            title = "Settings",
            subtitle = "GOPAL GAME'S Launcher Configuration",
            onBack = onBack
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            sections.forEach { s ->
                val selected = section == s
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (selected) c.accent else c.cardElevated,
                    border = BorderStroke(1.dp, if (selected) c.accent else c.border),
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .clickable {
                            if (s == "About") onNavigate(ScreenRoute.ABOUT) else section = s
                        }
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 14.dp)) {
                        Text(s, style = MaterialTheme.typography.labelLarge, color = if (selected) Color(0xFF001C07) else MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
        }

        NeonCard(contentPadding = PaddingValues(14.dp)) {
            when (section) {
                "General" -> {
                    SettingsSwitchRow("Dark Obsidian Theme", settings.darkTheme) { v -> onUpdateSettings { it.copy(darkTheme = v) } }
                    SettingsSwitchRow("Show FPS Overlay", settings.showFpsOverlay) { v -> onUpdateSettings { it.copy(showFpsOverlay = v) } }
                    SettingsSwitchRow("Enable Notifications", settings.enableNotifications) { v -> onUpdateSettings { it.copy(enableNotifications = v) } }
                    SettingsSwitchRow("Auto-Check Manifest Updates", settings.autoUpdates) { v -> onUpdateSettings { it.copy(autoUpdates = v) } }
                    SettingsSwitchRow("Debug Diagnostics Mode", settings.debugMode) { v -> onUpdateSettings { it.copy(debugMode = v) } }
                    Spacer(Modifier.height(10.dp))
                    Text("Language", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("English", "Hindi").forEach { lang ->
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (settings.language == lang) c.accent.copy(alpha = 0.2f) else c.cardElevated,
                                border = BorderStroke(1.dp, if (settings.language == lang) c.accent else c.border),
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 48.dp)
                                    .clickable { onUpdateSettings { it.copy(language = lang) } }
                            ) {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 14.dp)) {
                                    Text(lang, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface)
                                }
                            }
                        }
                    }
                }
                "Account" -> {
                    var clientId by remember(settings.azureClientId) { mutableStateOf(settings.azureClientId) }
                    var offlineName by remember(settings.offlinePlayerName) { mutableStateOf(settings.offlinePlayerName) }
                    var elyUser by remember { mutableStateOf("") }
                    var elyPass by remember { mutableStateOf("") }
                    Text(
                        text = if (authState.isSignedIn) "Signed in: ${authState.playerName} (${authState.accountType})"
                        else "Not Signed In",
                        style = MaterialTheme.typography.titleMedium,
                        color = if (authState.isSignedIn) c.accent else MaterialTheme.colorScheme.onSurface
                    )
                    if (!authState.userCode.isNullOrBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Surface(shape = RoundedCornerShape(8.dp), color = c.inputBg, border = BorderStroke(1.dp, c.accent)) {
                            Text(
                                "Visit ${authState.verificationUri} and enter code: ${authState.userCode}",
                                fontFamily = MonoFontFamily,
                                color = c.accent,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("A. Microsoft OAuth 2.0 (Device Code — official ownership)", style = MaterialTheme.typography.labelLarge, color = c.accent)
                    OutlinedTextField(
                        value = clientId,
                        onValueChange = {
                            clientId = it
                            onUpdateSettings { s -> s.copy(azureClientId = it.trim()) }
                        },
                        label = { Text("Azure App Client ID") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        NeonOutlineButton("Microsoft Sign-In", onClick = onRequestMicrosoftAuth, modifier = Modifier.weight(1f))
                        if (authState.isSignedIn) {
                            NeonOutlineButton("Logout", onClick = onSignOut, tint = c.danger)
                        }
                    }

                    Spacer(Modifier.height(14.dp))
                    Text("B. Ely.by Authentication (Official HTTPS API)", style = MaterialTheme.typography.labelLarge, color = c.accent)
                    Text(
                        "Passwords are sent only over HTTPS to authserver.ely.by and never stored. Ely.by does not grant access to official Microsoft-only servers.",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.warn
                    )
                    Spacer(Modifier.height(4.dp))
                    OutlinedTextField(
                        value = elyUser,
                        onValueChange = { elyUser = it },
                        label = { Text("Ely.by Email or Username") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(4.dp))
                    OutlinedTextField(
                        value = elyPass,
                        onValueChange = { elyPass = it },
                        label = { Text("Ely.by Password (never saved)") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(6.dp))
                    NeonOutlineButton(
                        text = if (elyByBusy) "Authenticating..." else "Sign in with Ely.by",
                        onClick = {
                            val u = elyUser
                            val p = elyPass
                            elyPass = ""
                            onElyBySignIn(u, p)
                        },
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(Modifier.height(14.dp))
                    Text("C. Local / Offline Testing Profile", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    OutlinedTextField(
                        value = offlineName,
                        onValueChange = { offlineName = it },
                        label = { Text("Player Username (3–16 chars)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(6.dp))
                    NeonOutlineButton("Save Local Profile", onClick = { onSaveOfflineProfile(offlineName) }, modifier = Modifier.fillMaxWidth())
                }
                "Skin" -> {
                    var lookupName by remember(authState.playerName) {
                        mutableStateOf(if (authState.isSignedIn) authState.playerName else "")
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Face, contentDescription = null, tint = c.accent, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Skin & Cape Manager", style = MaterialTheme.typography.titleMedium, color = c.accent)
                    }
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(
                        value = lookupName,
                        onValueChange = { lookupName = it },
                        label = { Text("Username to Preview") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        NeonOutlineButton(
                            text = if (skinLoading) "Loading..." else "Refresh Profile",
                            icon = Icons.Filled.Refresh,
                            onClick = { onFetchSkinProfile(lookupName) },
                            modifier = Modifier.weight(1f)
                        )
                        NeonOutlineButton(
                            text = "Upload PNG",
                            icon = Icons.Filled.CloudUpload,
                            onClick = {
                                skinPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    if (skinProfile != null) {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (!skinProfile.skinUrl.isNullOrBlank()) {
                                AsyncImage(
                                    model = skinProfile.skinUrl,
                                    contentDescription = "Player Skin Texture",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .size(84.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                )
                            }
                            if (!skinProfile.capeUrl.isNullOrBlank()) {
                                AsyncImage(
                                    model = skinProfile.capeUrl,
                                    contentDescription = "Player Cape Texture",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .size(84.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(skinProfile.playerName, style = MaterialTheme.typography.titleMedium, color = Color.White)
                                Text("Source: ${skinProfile.source} • Model: ${skinProfile.model}", style = MaterialTheme.typography.bodySmall, color = c.accent)
                                Text("Cape: ${if (skinProfile.capeUrl != null) "Available" else "None"}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    } else {
                        Text(
                            "Tap Refresh Profile to load official Mojang or Ely.by skin/cape textures. Uploading requires an active official Microsoft Minecraft access token.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                "Storage" -> {
                    Text("Launcher Cache: ${formatBytes(cacheSizeBytes)}", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                    Spacer(Modifier.height(8.dp))
                    NeonOutlineButton(
                        text = "Clear Cache (${formatBytes(cacheSizeBytes)})",
                        icon = Icons.Filled.DeleteSweep,
                        onClick = onClearCache,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("clear_cache_btn")
                    )
                }
                "Logs" -> {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Launcher & Crash Logs (${logs.size})", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            NeonOutlineButton("Doctor", onClick = { onNavigate(ScreenRoute.CRASH_DOCTOR) })
                            NeonOutlineButton("Clear", onClick = onClearLogs, tint = c.danger)
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = c.inputBg,
                        border = BorderStroke(1.dp, c.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            if (logs.isEmpty()) {
                                Text("No log entries recorded yet.", fontFamily = MonoFontFamily, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            } else {
                                logs.take(40).forEach { l ->
                                    Text(
                                        "[${l.level}/${l.tag}] ${l.message}",
                                        fontFamily = MonoFontFamily,
                                        fontSize = 10.sp,
                                        color = when (l.level) {
                                            "ERROR", "CRASH" -> c.danger
                                            "WARN" -> c.warn
                                            else -> MaterialTheme.colorScheme.onSurface
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
                "Backup" -> {
                    Text("Export Launcher Configuration", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                    Text("Saves your RAM limits, JVM flags, renderer choice, and performance preset to JSON.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(8.dp))
                    NeonOutlineButton(
                        text = "Export Settings JSON",
                        icon = Icons.Filled.SaveAlt,
                        onClick = { exportLauncher.launch("gopal_games_settings.json") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(14.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Warning, contentDescription = null, tint = c.warn, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Optional Google Drive APK Backup", style = MaterialTheme.typography.titleSmall, color = c.warn)
                    }
                    Text(
                        "Direct Google Drive API upload requires configuring your own OAuth 2.0 Android Client ID (drive.file scope) in Google Cloud Console and explicit user authorization. Zero credentials are hardcoded in this APK.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        Spacer(Modifier.height(10.dp))
    }
}

@Composable
private fun SettingsSwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
        NeonSwitch(checked = checked, onCheckedChange = onChange)
    }
}
