package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.DeviceTelemetry
import com.example.core.JavaRuntimeInfo
import com.example.core.LauncherSettingsState
import com.example.core.RuntimeStatusKind
import com.example.performance.PerformanceOptimizer
import com.example.runtime.DeviceAbiProfile
import com.example.runtime.GitHubRuntimeClient
import com.example.runtime.RemoteRuntimeAsset
import com.example.runtime.RuntimeCompatibilityMatrix
import com.example.ui.components.NeonCard
import com.example.ui.components.NeonLaunchButton
import com.example.ui.components.NeonOutlineButton
import com.example.ui.components.NeonSwitch
import com.example.ui.components.ScreenHeader
import com.example.ui.theme.LocalGopalColors
import com.example.ui.theme.MonoFontFamily

@Composable
fun JavaSettingsScreen(
    settings: LauncherSettingsState,
    telemetry: DeviceTelemetry,
    abiProfile: DeviceAbiProfile,
    runtimes: List<JavaRuntimeInfo>,
    runtimeStorageBytes: Long,
    runtimeProgress: Float?,
    runtimeProgressText: String,
    discoveredAssets: List<RemoteRuntimeAsset>,
    discoveryLoading: Boolean,
    discoveryError: String?,
    downloadedBytes: Long,
    totalBytes: Long,
    speedBps: Long,
    etaSeconds: Long,
    isDownloading: Boolean,
    formatBytes: (Long) -> String,
    formatEta: (Long) -> String,
    onBack: () -> Unit,
    onUpdateSettings: ((LauncherSettingsState) -> LauncherSettingsState) -> Unit,
    onAutomaticJavaSetup: () -> Unit,
    onRefreshReleases: () -> Unit,
    onInstallRemoteAsset: (RemoteRuntimeAsset) -> Unit,
    onCancelDownload: () -> Unit,
    onImportJreZip: (Uri, Int, String?) -> Unit,
    onRepairJre: (Int) -> Unit,
    onDeleteJre: (Int) -> Unit,
    onRescanJre: () -> Unit
) {
    val c = LocalGopalColors.current
    val safeMax = PerformanceOptimizer.computeSafeMaxRamMb(telemetry.totalRamMb).coerceAtLeast(1024)
    var pendingImportMajor by remember(settings.selectedJavaMajor) { mutableIntStateOf(settings.selectedJavaMajor) }
    var pendingExpectedSha256 by remember { mutableStateOf("") }
    var showShaDialogForMajor by remember { mutableStateOf<Int?>(null) }
    var showGuideDialog by remember { mutableStateOf(false) }

    val jreZipPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onImportJreZip(uri, pendingImportMajor, pendingExpectedSha256.takeIf { it.isNotBlank() })
            pendingExpectedSha256 = ""
        }
    }

    val recommendedRt = runtimes.firstOrNull { it.isRecommendedForSelectedMc }

    var jvmText by remember(settings.jvmArgs) {
        mutableStateOf(
            settings.jvmArgs.ifBlank {
                PerformanceOptimizer.buildOptimizedJvmArgs(
                    settings.ramAllocationMb,
                    settings.selectedJavaMajor,
                    telemetry,
                    settings.activePreset,
                    settings.experimentalFlags
                )
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ScreenHeader(
            title = "Runtime Manager",
            subtitle = "MC ${settings.selectedVersionId} • ${abiProfile.shortLabel}",
            onBack = onBack,
            trailing = {
                IconButton(
                    onClick = { showGuideDialog = true },
                    modifier = Modifier.testTag("jre_setup_guide_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Info,
                        contentDescription = "Runtime Source & Setup Guide",
                        tint = c.accent
                    )
                }
            }
        )

        // Primary Automatic Java Setup Card (GitHub Releases API)
        NeonCard(borderColor = c.accent, contentPadding = PaddingValues(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Filled.CloudDownload, contentDescription = null, tint = c.accent, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Automatic Java Setup", style = MaterialTheme.typography.titleMedium, color = c.accent)
                }
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = c.accent.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, c.accent.copy(alpha = 0.6f))
                ) {
                    Text(
                        text = if (discoveryLoading) "SCANNING…" else "${discoveredAssets.size} FOUND",
                        fontFamily = MonoFontFamily,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = c.accent,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                "Source: github.com/${GitHubRuntimeClient.REPO_SLUG}/releases",
                fontFamily = MonoFontFamily,
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(4.dp))
            Text(
                "Dynamically discovers Android ${abiProfile.processAbi} OpenJDK packages from GitHub Releases, downloads only missing runtimes via HTTPS, checks SHA-256, extracts (.tar.xz / .tar.gz / .zip), verifies native libraries, and persists them permanently.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface
            )

            if (!discoveryError.isNullOrBlank()) {
                Spacer(Modifier.height(6.dp))
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = c.danger.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, c.danger),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = discoveryError,
                        style = MaterialTheme.typography.bodySmall,
                        color = c.danger,
                        modifier = Modifier.padding(8.dp)
                    )
                }
            }

            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                NeonLaunchButton(
                    text = if (isDownloading) "Installing…" else "Automatic Java Setup",
                    onClick = onAutomaticJavaSetup,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("automatic_java_setup_button")
                )
                NeonOutlineButton(
                    text = if (discoveryLoading) "…" else "Refresh",
                    icon = Icons.Filled.Refresh,
                    onClick = onRefreshReleases,
                    modifier = Modifier
                        .width(106.dp)
                        .testTag("refresh_github_releases_button")
                )
            }
        }

        // Live Download / Extraction Progress Card
        if (runtimeProgress != null) {
            NeonCard(borderColor = c.accent, contentPadding = PaddingValues(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = runtimeProgressText.ifBlank { "Working..." },
                        style = MaterialTheme.typography.labelMedium,
                        color = c.accent,
                        modifier = Modifier.weight(1f)
                    )
                    if (isDownloading) {
                        IconButton(
                            onClick = onCancelDownload,
                            modifier = Modifier.testTag("cancel_runtime_download_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Cancel,
                                contentDescription = "Cancel runtime download",
                                tint = c.danger
                            )
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
                LinearProgressIndicator(
                    progress = { runtimeProgress.coerceIn(0f, 1f) },
                    color = c.accent,
                    trackColor = c.cardElevated,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp))
                )
                if (downloadedBytes > 0L || speedBps > 0L) {
                    Spacer(Modifier.height(4.dp))
                    val sizeText = if (totalBytes > 0L) {
                        "${formatBytes(downloadedBytes)} / ${formatBytes(totalBytes)}"
                    } else formatBytes(downloadedBytes)
                    val speedText = if (speedBps > 0L) " • ${formatBytes(speedBps)}/s" else ""
                    val etaText = if (etaSeconds >= 0L) " • ${formatEta(etaSeconds)}" else ""
                    Text(
                        text = "$sizeText$speedText$etaText",
                        fontFamily = MonoFontFamily,
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Architecture & Persistent Storage Overview Card
        NeonCard(contentPadding = PaddingValues(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Filled.Memory, contentDescription = null, tint = c.accent, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Detected Architecture", style = MaterialTheme.typography.titleSmall, color = c.accent)
                }
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = if (abiProfile.isSupportedAndroidArm) c.accent.copy(alpha = 0.14f) else c.danger.copy(alpha = 0.18f),
                    border = BorderStroke(1.dp, if (abiProfile.isSupportedAndroidArm) c.accent else c.danger)
                ) {
                    Text(
                        text = abiProfile.processAbi,
                        fontFamily = MonoFontFamily,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (abiProfile.isSupportedAndroidArm) c.accent else c.danger,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(abiProfile.statusNote, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.height(4.dp))
            Text(
                "Supported ABIs: ${abiProfile.supportedAbis.joinToString(", ").ifBlank { "unknown" }} • 64-bit process: ${if (abiProfile.is64BitProcess) "Yes" else "No"}",
                fontFamily = MonoFontFamily,
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Filled.Storage, contentDescription = null, tint = c.accent, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(
                        "Runtime Storage: ${formatBytes(runtimeStorageBytes)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Text(
                    "Free: ${String.format("%.1f GB", telemetry.storageFreeGb)}",
                    fontFamily = MonoFontFamily,
                    fontSize = 11.sp,
                    color = if (telemetry.storageFreeGb >= 0.5) c.accent else c.danger
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                "Stored privately in filesDir/java-runtimes/ (persists across restarts/updates; removed on uninstall). Separate from cacheDir & Minecraft worlds.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // Recommended Runtime Banner for Selected MC Version
        if (recommendedRt != null) {
            val recTint = statusColor(recommendedRt.statusKind, c.accent, c.warn, c.danger)
            NeonCard(borderColor = recTint, contentPadding = PaddingValues(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Recommended for MC ${settings.selectedVersionId}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            "${recommendedRt.label} • ${recommendedRt.statusText}",
                            style = MaterialTheme.typography.titleSmall,
                            color = recTint
                        )
                    }
                    Icon(
                        imageVector = statusIcon(recommendedRt.statusKind),
                        contentDescription = recommendedRt.statusText,
                        tint = recTint,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        }

        // Compatibility Matrix & Per-Runtime Controls
        NeonCard(contentPadding = PaddingValues(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Java Runtime Matrix", style = MaterialTheme.typography.titleMedium, color = c.accent)
                Text("Download-Only-Once", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.height(6.dp))
            runtimes.forEach { rt ->
                val selected = settings.selectedJavaMajor == rt.majorVersion
                val stColor = statusColor(rt.statusKind, c.accent, c.warn, c.danger)
                val remoteAsset = discoveredAssets.firstOrNull { it.javaMajor == rt.majorVersion && it.androidAbi == abiProfile.processAbi }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (selected) c.accent.copy(alpha = 0.12f) else c.cardElevated,
                    border = BorderStroke(1.dp, if (selected) c.accent else c.border),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .testTag("jre_row_${rt.majorVersion}")
                        .clickable {
                            onUpdateSettings { it.copy(selectedJavaMajor = rt.majorVersion) }
                        }
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(rt.label, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                                    if (rt.isRecommendedForSelectedMc) {
                                        Surface(
                                            shape = RoundedCornerShape(4.dp),
                                            color = c.accent.copy(alpha = 0.18f)
                                        ) {
                                            Text(
                                                "RECOMMENDED",
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = c.accent,
                                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                                Text(
                                    "${rt.recommendedFor} • ABIs: ${rt.supportedAbis.joinToString(", ")}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Icon(
                                imageVector = statusIcon(rt.statusKind),
                                contentDescription = rt.statusText,
                                tint = stColor,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        Text(
                            text = rt.statusText,
                            style = MaterialTheme.typography.labelMedium,
                            color = stColor
                        )
                        Text(
                            text = rt.detailNote,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        // Discovered GitHub Releases asset info
                        if (remoteAsset != null) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = c.inputBg,
                                border = BorderStroke(1.dp, c.border),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)) {
                                    Text(
                                        "GitHub Asset: ${remoteAsset.assetName}",
                                        fontFamily = MonoFontFamily,
                                        fontSize = 10.sp,
                                        color = c.accent
                                    )
                                    val shaBadge = if (remoteAsset.sha256 != null || remoteAsset.checksumAssetUrl != null) " • SHA-256 available" else ""
                                    Text(
                                        "Tag: ${remoteAsset.releaseTag} • ${formatBytes(remoteAsset.sizeBytes)}$shaBadge",
                                        fontFamily = MonoFontFamily,
                                        fontSize = 9.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        if (rt.sizeBytes > 0L || rt.sha256Prefix.isNotBlank()) {
                            val metaLine = buildString {
                                if (rt.sizeBytes > 0L) append("Installed: ${formatBytes(rt.sizeBytes)}")
                                if (rt.sha256Prefix.isNotBlank()) {
                                    if (isNotEmpty()) append(" • ")
                                    append("SHA-256: ${rt.sha256Prefix}…")
                                }
                                if (rt.sourceType.isNotBlank()) {
                                    if (isNotEmpty()) append(" • ")
                                    append(rt.sourceType)
                                }
                            }
                            Text(metaLine, fontFamily = MonoFontFamily, fontSize = 10.sp, color = c.accent)
                        }

                        Spacer(Modifier.height(2.dp))
                        if (remoteAsset != null && !rt.isInstalled) {
                            NeonOutlineButton(
                                text = "Download & Install (${formatBytes(remoteAsset.sizeBytes)})",
                                icon = Icons.Filled.CloudDownload,
                                onClick = { onInstallRemoteAsset(remoteAsset) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("download_remote_jre_${rt.majorVersion}_button")
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            NeonOutlineButton(
                                text = "Import .ZIP",
                                icon = Icons.Filled.FolderOpen,
                                onClick = { showShaDialogForMajor = rt.majorVersion },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("import_jre_${rt.majorVersion}_button")
                            )
                            NeonOutlineButton(
                                text = "Repair",
                                icon = Icons.Filled.Build,
                                onClick = { onRepairJre(rt.majorVersion) },
                                modifier = Modifier
                                    .weight(0.85f)
                                    .testTag("repair_jre_${rt.majorVersion}_button")
                            )
                            if (rt.isInstalled || rt.sizeBytes > 0L) {
                                IconButton(
                                    onClick = { onDeleteJre(rt.majorVersion) },
                                    modifier = Modifier.testTag("delete_jre_${rt.majorVersion}_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Delete,
                                        contentDescription = "Remove Java ${rt.majorVersion} runtime",
                                        tint = c.danger,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                NeonOutlineButton(
                    text = "Verify All",
                    icon = Icons.Filled.Refresh,
                    onClick = onRescanJre,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("rescan_jre_button")
                )
                NeonOutlineButton(
                    text = "Setup Guide",
                    icon = Icons.Filled.VerifiedUser,
                    onClick = { showGuideDialog = true },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("open_jre_guide_button")
                )
            }
        }

        // Memory & JVM Arguments (preserved)
        NeonCard(contentPadding = PaddingValues(12.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Memory Allocation (JVM -Xmx)", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                Text("${settings.ramAllocationMb} MB / $safeMax MB safe", fontFamily = MonoFontFamily, style = MaterialTheme.typography.labelMedium, color = c.accent)
            }
            Slider(
                value = settings.ramAllocationMb.coerceIn(512, safeMax).toFloat(),
                onValueChange = { v ->
                    val mb = ((v / 128).toInt() * 128).coerceIn(512, safeMax)
                    onUpdateSettings { it.copy(ramAllocationMb = mb) }
                },
                valueRange = 512f..safeMax.toFloat(),
                colors = SliderDefaults.colors(thumbColor = c.accent, activeTrackColor = c.accent)
            )
            if (telemetry.is4GbClassDevice) {
                Text(
                    "4GB RAM Device Protection Active: Capped below system LMK threshold so Android doesn't kill the JVM during chunk generation.",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.warn
                )
            }
            Spacer(Modifier.height(10.dp))
            Text("JVM Arguments", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.height(4.dp))
            OutlinedTextField(
                value = jvmText,
                onValueChange = { jvmText = it },
                textStyle = TextStyle(fontFamily = MonoFontFamily, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface),
                minLines = 3,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                NeonOutlineButton(
                    text = "Generate 4GB Flags",
                    icon = Icons.Filled.Bolt,
                    onClick = {
                        val generated = PerformanceOptimizer.buildOptimizedJvmArgs(
                            settings.ramAllocationMb,
                            settings.selectedJavaMajor,
                            telemetry,
                            settings.activePreset,
                            settings.experimentalFlags
                        )
                        jvmText = generated
                        onUpdateSettings { it.copy(jvmArgs = generated) }
                    },
                    modifier = Modifier.weight(1f)
                )
                NeonOutlineButton(
                    text = "Save Flags",
                    onClick = { onUpdateSettings { it.copy(jvmArgs = jvmText.trim()) } },
                    modifier = Modifier.width(120.dp)
                )
            }
        }

        NeonCard(contentPadding = PaddingValues(12.dp)) {
            JavaToggleRow("Force 64-bit Runtime", settings.force64Bit) { v -> onUpdateSettings { it.copy(force64Bit = v) } }
            JavaToggleRow("Enable Native Libraries (LWJGL)", settings.enableNativeLibs) { v -> onUpdateSettings { it.copy(enableNativeLibs = v) } }
            JavaToggleRow("Experimental JVM Flags (AlwaysPreTouch)", settings.experimentalFlags) { v -> onUpdateSettings { it.copy(experimentalFlags = v) } }
        }
        Spacer(Modifier.height(10.dp))
    }

    // Optional SHA-256 verification before launching SAF file picker
    val shaTarget = showShaDialogForMajor
    if (shaTarget != null) {
        AlertDialog(
            onDismissRequest = { showShaDialogForMajor = null },
            containerColor = c.cardElevated,
            title = {
                Text("Import Java $shaTarget (${abiProfile.processAbi})", color = c.accent, style = MaterialTheme.typography.titleMedium)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Pick a local Android-compiled OpenJDK $shaTarget archive (.ZIP / .TAR.XZ / .TAR.GZ). Desktop Windows/Linux JDKs are rejected.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    OutlinedTextField(
                        value = pendingExpectedSha256,
                        onValueChange = { pendingExpectedSha256 = it },
                        label = { Text("Expected SHA-256 (optional)") },
                        singleLine = true,
                        textStyle = TextStyle(fontFamily = MonoFontFamily, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        "Archive is hashed with SHA-256, checked for Zip/Tar Slip path traversal, ABI-verified against ${abiProfile.processAbi}, and stored permanently in filesDir/java-runtimes/java$shaTarget/${abiProfile.processAbi}/.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingImportMajor = shaTarget
                        showShaDialogForMajor = null
                        jreZipPicker.launch(arrayOf("*/*"))
                    }
                ) {
                    Text("Pick Archive", color = c.accent)
                }
            },
            dismissButton = {
                TextButton(onClick = { showShaDialogForMajor = null }) {
                    Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        )
    }

    if (showGuideDialog) {
        AlertDialog(
            onDismissRequest = { showGuideDialog = false },
            containerColor = c.cardElevated,
            title = {
                Text("Runtime Source & Storage Guide", color = c.accent, style = MaterialTheme.typography.titleMedium)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Primary automatic download source:",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = c.inputBg,
                        border = BorderStroke(1.dp, c.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "${GitHubRuntimeClient.RELEASES_PAGE_URL}\n\nfilesDir/java-runtimes/\n  ├── runtime_registry.json\n  ├── java8/${abiProfile.processAbi}/\n  ├── java17/${abiProfile.processAbi}/\n  └── java21/${abiProfile.processAbi}/",
                            fontFamily = MonoFontFamily,
                            fontSize = 10.sp,
                            color = c.accent,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                    Text(
                        "GOPAL GAME'S queries the GitHub Releases API dynamically (never guessing filenames or URLs), matches your exact Android process ABI, verifies SHA-256 when provided, and extracts .tar.xz / .tar.gz / .zip archives into persistent private storage.\n\nIf the repository has no published release assets for your ABI, an honest error is shown and you can import an archive manually.\n\nSecondary reference: ${RuntimeCompatibilityMatrix.AMETHYST_REPO_URL}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showGuideDialog = false }) {
                    Text("Got it", color = c.accent)
                }
            }
        )
    }
}

private fun statusColor(
    kind: RuntimeStatusKind,
    accent: androidx.compose.ui.graphics.Color,
    warn: androidx.compose.ui.graphics.Color,
    danger: androidx.compose.ui.graphics.Color
) = when (kind) {
    RuntimeStatusKind.INSTALLED -> accent
    RuntimeStatusKind.DOWNLOAD_REQUIRED -> warn
    RuntimeStatusKind.VERIFICATION_FAILED,
    RuntimeStatusKind.ARCHITECTURE_UNSUPPORTED,
    RuntimeStatusKind.INSUFFICIENT_STORAGE -> danger
}

private fun statusIcon(kind: RuntimeStatusKind) = when (kind) {
    RuntimeStatusKind.INSTALLED -> Icons.Filled.CheckCircle
    RuntimeStatusKind.DOWNLOAD_REQUIRED -> Icons.Filled.Warning
    RuntimeStatusKind.VERIFICATION_FAILED,
    RuntimeStatusKind.ARCHITECTURE_UNSUPPORTED,
    RuntimeStatusKind.INSUFFICIENT_STORAGE -> Icons.Filled.Error
}

@Composable
private fun JavaToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
        NeonSwitch(checked = checked, onCheckedChange = onChange)
    }
}
