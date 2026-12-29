package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.DeviceTelemetry
import com.example.core.LauncherSettingsState
import com.example.core.PerformancePreset
import com.example.core.ScreenRoute
import com.example.performance.PerformanceOptimizer
import com.example.ui.components.CircularGaugeRing
import com.example.ui.components.FpsSparklineGraph
import com.example.ui.components.NeonCard
import com.example.ui.components.NeonOutlineButton
import com.example.ui.components.NeonSwitch
import com.example.ui.components.ScreenHeader
import com.example.ui.theme.LocalGopalColors
import com.example.ui.theme.MonoFontFamily

@Composable
fun PerformanceCenterScreen(
    settings: LauncherSettingsState,
    telemetry: DeviceTelemetry,
    onBack: () -> Unit,
    onAutoOptimize: () -> Unit,
    onApplyPreset: (PerformancePreset) -> Unit,
    onUpdateSettings: ((LauncherSettingsState) -> LauncherSettingsState) -> Unit,
    onNavigate: (ScreenRoute) -> Unit
) {
    val c = LocalGopalColors.current
    val safeMaxRam = PerformanceOptimizer.computeSafeMaxRamMb(telemetry.totalRamMb).coerceAtLeast(1024)
    val ramRatio = if (telemetry.totalRamMb > 0L) telemetry.usedRamMb.toFloat() / telemetry.totalRamMb else 0.5f
    val fpsRatio = (telemetry.measuredFps.toFloat() / telemetry.refreshRateHz.coerceAtLeast(60)).coerceIn(0.1f, 1f)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ScreenHeader(
            title = "Performance Center",
            subtitle = "${telemetry.deviceModel} • ${telemetry.totalRamMb} MB RAM (${if (telemetry.is4GbClassDevice) "4GB Class Detected" else "High-RAM"})",
            onBack = onBack,
            trailing = {
                NeonOutlineButton(
                    text = "Auto Optimize",
                    icon = Icons.Filled.Bolt,
                    onClick = onAutoOptimize,
                    modifier = Modifier.testTag("perf_auto_optimize_btn")
                )
            }
        )

        // Preset selector strip (4GB RAM 100+ FPS, Battery Saver, Balanced, High FPS, Fabulous)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            PerformancePreset.entries.forEach { preset ->
                val selected = settings.activePreset == preset
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (selected) c.accent else c.cardElevated,
                    border = BorderStroke(1.dp, if (selected) c.accent else c.border),
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .clickable { onApplyPreset(preset) }
                ) {
                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                        Text(
                            preset.title,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (selected) Color(0xFF001C07) else MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            preset.badge,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (selected) Color(0xFF00320E) else c.accent
                        )
                    }
                }
            }
        }

        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val isWide = maxWidth >= 620.dp
            if (isWide) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TelemetryGaugeCard(telemetry, fpsRatio, ramRatio, settings.activePreset.title, Modifier.weight(0.48f))
                    TuningControlsCard(settings, safeMaxRam, onUpdateSettings, onNavigate, Modifier.weight(0.52f))
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    TelemetryGaugeCard(telemetry, fpsRatio, ramRatio, settings.activePreset.title, Modifier.fillMaxWidth())
                    TuningControlsCard(settings, safeMaxRam, onUpdateSettings, onNavigate, Modifier.fillMaxWidth())
                }
            }
        }

        // Real Hardware Diagnostics Card
        NeonCard(modifier = Modifier.fillMaxWidth()) {
            Text("Real Device Capability Probe", style = MaterialTheme.typography.titleMedium, color = c.accent)
            Spacer(Modifier.height(6.dp))
            HardwareRow("SoC / CPU", "${telemetry.cpuModel} (${telemetry.cpuCores} cores @ ${telemetry.cpuMaxFreqMhz} MHz)")
            HardwareRow("Primary ABI", "${telemetry.primaryAbi} (${telemetry.supportedAbis.joinToString(", ")})")
            HardwareRow("Physical RAM", "${telemetry.usedRamMb} MB used / ${telemetry.totalRamMb} MB total (Safe Heap Cap: ${safeMaxRam} MB)")
            HardwareRow("Launcher Heap", "${telemetry.appHeapUsedMb} MB / ${telemetry.appHeapMaxMb} MB max")
            HardwareRow("OpenGL ES / Vulkan", "GLES ${telemetry.glEsVersion} • Vulkan: ${if (telemetry.supportsVulkan) telemetry.vulkanVersion else "Unsupported"}")
            HardwareRow("Display / Thermal", "${telemetry.refreshRateHz} Hz • Thermal: ${telemetry.thermalStatusLabel} • Saver: ${if (telemetry.isBatterySaverOn) "ON" else "OFF"}")
            HardwareRow("Storage Free", String.format("%.2f GB / %.2f GB", telemetry.storageFreeGb, telemetry.storageTotalGb))
            Spacer(Modifier.height(4.dp))
            Text(
                "Note: Performance gains come from real GC pause tuning, safe heap caps (avoiding Android LMK kills on 4GB RAM devices), lower resolution scale, and optimization mods (Sodium/Lithium/FerriteCore). No fake GPU overclocking or killing unrelated system apps.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.height(10.dp))
    }
}

@Composable
private fun TelemetryGaugeCard(
    telemetry: DeviceTelemetry,
    fpsRatio: Float,
    ramRatio: Float,
    presetTitle: String,
    modifier: Modifier = Modifier
) {
    val c = LocalGopalColors.current
    NeonCard(modifier = modifier, contentPadding = PaddingValues(14.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            CircularGaugeRing(telemetry.measuredFps.toString(), "FPS", fpsRatio, c.accent, 84.dp)
            CircularGaugeRing(
                String.format("%.1f", telemetry.usedRamMb / 1024.0),
                "RAM GB",
                ramRatio,
                if (ramRatio > 0.85f) c.warn else c.accent,
                84.dp
            )
        }
        Spacer(Modifier.height(10.dp))
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = c.accent.copy(alpha = 0.14f),
            border = BorderStroke(1.dp, c.accent),
            modifier = Modifier.align(Alignment.CenterHorizontally)
        ) {
            Text(
                text = "Active Profile: $presetTitle",
                style = MaterialTheme.typography.labelLarge,
                color = c.accent,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
            )
        }
        Spacer(Modifier.height(12.dp))
        Text("Live Frame Rate History (${telemetry.refreshRateHz} Hz panel)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(4.dp))
        FpsSparklineGraph(
            values = telemetry.fpsHistory,
            modifier = Modifier
                .fillMaxWidth()
                .height(92.dp)
        )
    }
}

@Composable
private fun TuningControlsCard(
    settings: LauncherSettingsState,
    safeMaxRam: Int,
    onUpdateSettings: ((LauncherSettingsState) -> LauncherSettingsState) -> Unit,
    onNavigate: (ScreenRoute) -> Unit,
    modifier: Modifier = Modifier
) {
    val c = LocalGopalColors.current
    NeonCard(modifier = modifier, contentPadding = PaddingValues(14.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Render Distance", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
            Text("${settings.renderDistance} Chunks", fontFamily = MonoFontFamily, style = MaterialTheme.typography.labelMedium, color = c.accent)
        }
        Slider(
            value = settings.renderDistance.toFloat(),
            onValueChange = { v -> onUpdateSettings { it.copy(renderDistance = v.toInt()) } },
            valueRange = 4f..24f,
            colors = SliderDefaults.colors(thumbColor = c.accent, activeTrackColor = c.accent)
        )

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Simulation Distance", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
            Text("${settings.simulationDistance} Chunks", fontFamily = MonoFontFamily, style = MaterialTheme.typography.labelMedium, color = c.accent)
        }
        Slider(
            value = settings.simulationDistance.toFloat(),
            onValueChange = { v -> onUpdateSettings { it.copy(simulationDistance = v.toInt()) } },
            valueRange = 4f..16f,
            colors = SliderDefaults.colors(thumbColor = c.accent, activeTrackColor = c.accent)
        )

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Max Framerate Cap", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
            Text("${settings.maxFramerate} FPS", fontFamily = MonoFontFamily, style = MaterialTheme.typography.labelMedium, color = c.accent)
        }
        Slider(
            value = settings.maxFramerate.toFloat(),
            onValueChange = { v -> onUpdateSettings { it.copy(maxFramerate = ((v / 10).toInt() * 10).coerceAtLeast(30)) } },
            valueRange = 30f..180f,
            colors = SliderDefaults.colors(thumbColor = c.accent, activeTrackColor = c.accent)
        )

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("JVM Heap Allocation", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
            Text("${settings.ramAllocationMb} / $safeMaxRam MB", fontFamily = MonoFontFamily, style = MaterialTheme.typography.labelMedium, color = c.accent)
        }
        Slider(
            value = settings.ramAllocationMb.coerceIn(512, safeMaxRam).toFloat(),
            onValueChange = { v -> onUpdateSettings { it.copy(ramAllocationMb = ((v / 128).toInt() * 128).coerceIn(512, safeMaxRam)) } },
            valueRange = 512f..safeMaxRam.toFloat(),
            colors = SliderDefaults.colors(thumbColor = c.accent, activeTrackColor = c.accent)
        )

        ToggleRow("VSync", settings.vsync) { v -> onUpdateSettings { it.copy(vsync = v) } }
        ToggleRow("Dynamic Resolution", settings.dynamicResolution) { v -> onUpdateSettings { it.copy(dynamicResolution = v) } }
        ToggleRow("Battery Saver Mode", settings.batterySaver) { v -> onUpdateSettings { it.copy(batterySaver = v) } }
        Spacer(Modifier.height(6.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NeonOutlineButton(text = "Graphics", onClick = { onNavigate(ScreenRoute.GRAPHICS) }, icon = Icons.Filled.Tune, modifier = Modifier.weight(1f))
            NeonOutlineButton(text = "Java JVM", onClick = { onNavigate(ScreenRoute.JAVA) }, icon = Icons.Filled.Memory, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
        NeonSwitch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun HardwareRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(128.dp))
        Text(value, fontFamily = MonoFontFamily, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
    }
}
