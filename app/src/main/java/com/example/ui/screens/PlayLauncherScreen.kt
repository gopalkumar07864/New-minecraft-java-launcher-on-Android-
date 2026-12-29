package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Gamepad
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.DeviceTelemetry
import com.example.core.LauncherSettingsState
import com.example.core.ScreenRoute
import com.example.launcher.LaunchPlan
import com.example.ui.components.NeonCard
import com.example.ui.components.NeonLaunchButton
import com.example.ui.components.NeonOutlineButton
import com.example.ui.components.ScreenHeader
import com.example.ui.theme.LocalGopalColors
import com.example.ui.theme.MonoFontFamily

@Composable
fun PlayLauncherScreen(
    settings: LauncherSettingsState,
    telemetry: DeviceTelemetry,
    launchPlan: LaunchPlan,
    onNavigate: (ScreenRoute) -> Unit,
    onLaunchSurface: () -> Unit,
    onAutoOptimize: () -> Unit
) {
    val c = LocalGopalColors.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ScreenHeader(
            title = "Game Launcher",
            subtitle = "MC ${settings.selectedVersionId} • ${settings.selectedLoader.displayName} • Java ${settings.selectedJavaMajor}",
            onBack = { onNavigate(ScreenRoute.HOME) },
            trailing = {
                NeonLaunchButton(
                    text = "Open Surface",
                    onClick = onLaunchSurface
                )
            }
        )

        NeonCard(borderColor = if (launchPlan.isReady) c.accent else c.warn) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (launchPlan.isReady) "Ready to Launch" else "Pre-Launch Setup Needed",
                        style = MaterialTheme.typography.titleLarge,
                        color = if (launchPlan.isReady) c.accent else c.warn
                    )
                    Text(
                        text = "Target: ${settings.ramAllocationMb} MB heap • ${settings.selectedRendererId.uppercase()} • ${settings.resolutionScale}% scale",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                NeonOutlineButton(
                    text = "Auto Tune",
                    icon = Icons.Filled.Speed,
                    onClick = onAutoOptimize
                )
            }
            Spacer(Modifier.height(10.dp))
            launchPlan.checks.forEach { check ->
                val icon = when {
                    check.passed -> Icons.Filled.CheckCircle
                    check.isWarning -> Icons.Filled.Warning
                    else -> Icons.Filled.Error
                }
                val tint = when {
                    check.passed -> c.accent
                    check.isWarning -> c.warn
                    else -> c.danger
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(check.title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                        Text(check.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }

        // Quick navigation actions to satisfy any missing prerequisite
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NeonOutlineButton(
                text = "Versions",
                icon = Icons.Filled.Layers,
                onClick = { onNavigate(ScreenRoute.VERSIONS) },
                modifier = Modifier.weight(1f)
            )
            NeonOutlineButton(
                text = "Controls",
                icon = Icons.Filled.Gamepad,
                onClick = { onNavigate(ScreenRoute.CONTROLS) },
                modifier = Modifier.weight(1f)
            )
            NeonOutlineButton(
                text = "Java",
                icon = Icons.Filled.PlayArrow,
                onClick = { onNavigate(ScreenRoute.JAVA) },
                modifier = Modifier.weight(1f)
            )
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NeonOutlineButton(
                text = "PvP Studio",
                icon = Icons.Filled.Gamepad,
                onClick = { onNavigate(ScreenRoute.PVP_STUDIO) },
                modifier = Modifier.weight(1f)
            )
            NeonOutlineButton(
                text = "Crash Doctor",
                icon = Icons.Filled.Warning,
                onClick = { onNavigate(ScreenRoute.CRASH_DOCTOR) },
                modifier = Modifier.weight(1f)
            )
        }

        NeonCard {
            Text(
                text = "Generated JVM Command Line (Amethyst/Pojav Compatible)",
                style = MaterialTheme.typography.titleSmall,
                color = c.accent
            )
            Spacer(Modifier.height(6.dp))
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = c.inputBg,
                border = BorderStroke(1.dp, c.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = launchPlan.commandPreview,
                    fontFamily = MonoFontFamily,
                    fontSize = 11.sp,
                    lineHeight = 16.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(10.dp)
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Engine note: Open Surface initializes a real Android SurfaceView + EGL14 context and press/release GLFW input router, then audits native ELF libraries (libpojavexec.so, renderer .so, LWJGL3/GLFW, libjli.so, libjvm.so). Until those native binaries are compiled from AngelAuraMC/Amethyst-Android and attached, the host reports the exact missing components and live launch log instead of faking gameplay.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.height(10.dp))
    }
}

