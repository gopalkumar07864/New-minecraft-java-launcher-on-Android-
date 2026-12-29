package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.DeviceTelemetry
import com.example.core.LauncherSettingsState
import com.example.core.RendererOption
import com.example.core.ScreenRoute
import com.example.graphics.RendererManager
import com.example.ui.components.NeonCard
import com.example.ui.components.NeonOutlineButton
import com.example.ui.components.ScreenHeader
import com.example.ui.theme.LocalGopalColors
import com.example.ui.theme.MonoFontFamily

@Composable
fun GraphicsShadersScreen(
    settings: LauncherSettingsState,
    telemetry: DeviceTelemetry,
    renderers: List<RendererOption>,
    onBack: () -> Unit,
    onUpdateSettings: ((LauncherSettingsState) -> LauncherSettingsState) -> Unit,
    onNavigate: (ScreenRoute) -> Unit
) {
    val c = LocalGopalColors.current
    var tab by remember { mutableStateOf("Renderer") }
    val compatNote = RendererManager.checkShaderCompatibility(
        settings.selectedRendererId,
        settings.selectedShaderName,
        telemetry
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ScreenHeader(
            title = "Graphics & Shaders",
            subtitle = "GLES ${telemetry.glEsVersion} • Vulkan: ${if (telemetry.supportsVulkan) telemetry.vulkanVersion else "Unavailable"}",
            onBack = onBack
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf("Renderer", "Shaders", "Textures", "Quality").forEach { label ->
                val selected = tab == label
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (selected) c.accent else c.cardElevated,
                    border = BorderStroke(1.dp, if (selected) c.accent else c.border),
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .clickable { tab = label }
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 16.dp)) {
                        Text(label, style = MaterialTheme.typography.labelLarge, color = if (selected) Color(0xFF001C07) else MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
        }

        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val isWide = maxWidth >= 600.dp
            if (isWide) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    Image(
                        painter = painterResource(R.drawable.shader_preview_art_1798360471252),
                        contentDescription = "Shader Vista Preview",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .weight(0.36f)
                            .height(276.dp)
                            .clip(RoundedCornerShape(14.dp))
                    )
                    GraphicsOptionsBody(tab, settings, renderers, compatNote, onUpdateSettings, onNavigate, Modifier.weight(0.64f))
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Image(
                        painter = painterResource(R.drawable.shader_preview_art_1798360471252),
                        contentDescription = "Shader Vista Preview",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(150.dp)
                            .clip(RoundedCornerShape(14.dp))
                    )
                    GraphicsOptionsBody(tab, settings, renderers, compatNote, onUpdateSettings, onNavigate, Modifier.fillMaxWidth())
                }
            }
        }
    }
}

@Composable
private fun GraphicsOptionsBody(
    tab: String,
    settings: LauncherSettingsState,
    renderers: List<RendererOption>,
    compatNote: String,
    onUpdateSettings: ((LauncherSettingsState) -> LauncherSettingsState) -> Unit,
    onNavigate: (ScreenRoute) -> Unit,
    modifier: Modifier = Modifier
) {
    val c = LocalGopalColors.current
    NeonCard(modifier = modifier, contentPadding = PaddingValues(12.dp)) {
        when (tab) {
            "Renderer" -> {
                Text("Select Rendering Backend", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                Spacer(Modifier.height(6.dp))
                renderers.forEach { r ->
                    val selected = settings.selectedRendererId == r.id
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (selected) c.accent.copy(alpha = 0.14f) else c.cardElevated,
                        border = BorderStroke(1.dp, if (selected) c.accent else if (r.isHardwareSupported) c.border else c.danger.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 3.dp)
                            .clickable(enabled = r.isHardwareSupported) {
                                onUpdateSettings { it.copy(selectedRendererId = r.id) }
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(r.displayName, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                                Text(r.compatibilityNote, style = MaterialTheme.typography.bodySmall, color = if (r.isHardwareSupported) c.accent else c.danger)
                            }
                            Icon(
                                if (r.isHardwareSupported) Icons.Filled.CheckCircle else Icons.Filled.Warning,
                                contentDescription = null,
                                tint = if (selected) c.accent else if (r.isHardwareSupported) c.mutedText else c.danger
                            )
                        }
                    }
                }
            }
            "Shaders" -> {
                Text("Shader Pack: ${settings.selectedShaderName}", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                Spacer(Modifier.height(6.dp))
                Text(compatNote, style = MaterialTheme.typography.bodySmall, color = c.warn)
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NeonOutlineButton("Disable Shaders", onClick = { onUpdateSettings { it.copy(selectedShaderName = "None") } }, modifier = Modifier.weight(1f))
                    NeonOutlineButton("Browse Modrinth", onClick = { onNavigate(ScreenRoute.SHADERS) }, modifier = Modifier.weight(1f))
                }
            }
            "Textures" -> {
                OptionChipGroup("Mipmap Levels", listOf("Off", "1x", "2x", "4x"), settings.mipmaps) { v ->
                    onUpdateSettings { it.copy(mipmaps = v) }
                }
                Spacer(Modifier.height(8.dp))
                OptionChipGroup("Particles", listOf("Minimal", "Decreased", "All"), settings.particles) { v ->
                    onUpdateSettings { it.copy(particles = v) }
                }
                Spacer(Modifier.height(8.dp))
                NeonOutlineButton("Open Resource Packs", onClick = { onNavigate(ScreenRoute.RESOURCE_PACKS) }, modifier = Modifier.fillMaxWidth())
            }
            else -> {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Resolution Scale", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                    Text("${settings.resolutionScale}%", fontFamily = MonoFontFamily, style = MaterialTheme.typography.labelMedium, color = c.accent)
                }
                Slider(
                    value = settings.resolutionScale.toFloat(),
                    onValueChange = { v -> onUpdateSettings { it.copy(resolutionScale = ((v / 5).toInt() * 5).coerceIn(50, 100)) } },
                    valueRange = 50f..100f,
                    colors = SliderDefaults.colors(thumbColor = c.accent, activeTrackColor = c.accent)
                )
                OptionChipGroup("Graphics Quality", listOf("Fast", "Fancy", "Fabulous"), settings.graphicsQuality) { v ->
                    onUpdateSettings { it.copy(graphicsQuality = v) }
                }
                Spacer(Modifier.height(8.dp))
                OptionChipGroup("Anti-Aliasing", listOf("Off", "2x", "4x", "8x"), settings.antiAliasing) { v ->
                    onUpdateSettings { it.copy(antiAliasing = v) }
                }
            }
        }
    }
}

@Composable
private fun OptionChipGroup(title: String, options: List<String>, selected: String, onSelect: (String) -> Unit) {
    val c = LocalGopalColors.current
    Column {
        Text(title, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            options.forEach { opt ->
                val isSel = selected == opt
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (isSel) c.accent else c.cardElevated,
                    border = BorderStroke(1.dp, if (isSel) c.accent else c.border),
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .clickable { onSelect(opt) }
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 12.dp)) {
                        Text(opt, style = MaterialTheme.typography.labelMedium, color = if (isSel) Color(0xFF001C07) else MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
        }
    }
}
