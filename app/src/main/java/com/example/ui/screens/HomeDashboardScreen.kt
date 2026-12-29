package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Coffee
import androidx.compose.material.icons.filled.Construction
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Grass
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.core.DeviceTelemetry
import com.example.core.DownloadTaskItem
import com.example.core.LauncherSettingsState
import com.example.core.LoaderType
import com.example.core.LocalModItem
import com.example.core.ModrinthProject
import com.example.core.ScreenRoute
import com.example.core.WorldEntry
import com.example.performance.PerformanceOptimizer
import com.example.ui.components.BrandFooterBanner
import com.example.ui.components.CircularGaugeRing
import com.example.ui.components.NeonCard
import com.example.ui.components.NeonLaunchButton
import com.example.ui.components.NeonOutlineButton
import com.example.ui.components.NeonSwitch
import com.example.ui.components.QuickAccessIconBadge
import com.example.ui.theme.BlueUtil
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.GoldPremium
import com.example.ui.theme.LocalGopalColors
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.PurpleMod

@Composable
fun HomeDashboardScreen(
    settings: LauncherSettingsState,
    telemetry: DeviceTelemetry,
    worlds: List<WorldEntry>,
    localMods: List<LocalModItem>,
    onlineMods: List<ModrinthProject>,
    downloads: List<DownloadTaskItem>,
    onNavigate: (ScreenRoute) -> Unit,
    onSelectQuickLoader: (LoaderType) -> Unit,
    onLaunchGame: () -> Unit,
    onAutoOptimize: () -> Unit,
    onToggleBooster: (Boolean) -> Unit,
    onToggleJavaEnabled: (Boolean) -> Unit,
    onChangeRamMb: (Int) -> Unit,
    formatBytes: (Long) -> String
) {
    val activeDownload = downloads.firstOrNull { it.status == "downloading" || it.status == "queued" }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWide = maxWidth >= 600.dp

        if (isWide) {
            // Exact Reference Screenshot 2 2-column landscape layout
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(
                    modifier = Modifier.weight(0.67f),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    HeroBannerCard(
                        settings = settings,
                        telemetry = telemetry,
                        onLaunchGame = onLaunchGame,
                        heightDp = 196
                    )
                    if (activeDownload != null) {
                        LiveDownloadStrip(activeDownload, formatBytes) { onNavigate(ScreenRoute.DOWNLOADS) }
                    }
                    QuickAccessCard(
                        selectedVersion = settings.selectedVersionId,
                        onSelectQuickLoader = onSelectQuickLoader,
                        onNavigate = onNavigate
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        YourWorldsCompactCard(
                            worlds = worlds,
                            formatBytes = formatBytes,
                            onSeeAll = { onNavigate(ScreenRoute.WORLDS) },
                            onLaunchWorld = onLaunchGame,
                            modifier = Modifier.weight(1.2f)
                        )
                        ModManagerCompactCard(
                            localMods = localMods,
                            onlineMods = onlineMods,
                            onManage = { onNavigate(ScreenRoute.MODS) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(0.33f),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    PerformanceBoosterCard(
                        settings = settings,
                        telemetry = telemetry,
                        onToggleBooster = onToggleBooster,
                        onAutoOptimize = onAutoOptimize,
                        onOpenCenter = { onNavigate(ScreenRoute.PERFORMANCE) }
                    )
                    JavaSettingsCompactCard(
                        settings = settings,
                        telemetry = telemetry,
                        onToggleEnabled = onToggleJavaEnabled,
                        onChangeRam = onChangeRamMb,
                        onOpenJava = { onNavigate(ScreenRoute.JAVA) }
                    )
                    BrandFooterBanner(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(104.dp),
                        onClick = { onNavigate(ScreenRoute.ABOUT) }
                    )
                }
            }
        } else {
            // Clean Portrait mobile layout
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                HeroBannerCard(
                    settings = settings,
                    telemetry = telemetry,
                    onLaunchGame = onLaunchGame,
                    heightDp = 190
                )
                if (activeDownload != null) {
                    LiveDownloadStrip(activeDownload, formatBytes) { onNavigate(ScreenRoute.DOWNLOADS) }
                }
                PerformanceBoosterCard(
                    settings = settings,
                    telemetry = telemetry,
                    onToggleBooster = onToggleBooster,
                    onAutoOptimize = onAutoOptimize,
                    onOpenCenter = { onNavigate(ScreenRoute.PERFORMANCE) }
                )
                QuickAccessCard(
                    selectedVersion = settings.selectedVersionId,
                    onSelectQuickLoader = onSelectQuickLoader,
                    onNavigate = onNavigate
                )
                JavaSettingsCompactCard(
                    settings = settings,
                    telemetry = telemetry,
                    onToggleEnabled = onToggleJavaEnabled,
                    onChangeRam = onChangeRamMb,
                    onOpenJava = { onNavigate(ScreenRoute.JAVA) }
                )
                YourWorldsCompactCard(
                    worlds = worlds,
                    formatBytes = formatBytes,
                    onSeeAll = { onNavigate(ScreenRoute.WORLDS) },
                    onLaunchWorld = onLaunchGame,
                    modifier = Modifier.fillMaxWidth()
                )
                ModManagerCompactCard(
                    localMods = localMods,
                    onlineMods = onlineMods,
                    onManage = { onNavigate(ScreenRoute.MODS) },
                    modifier = Modifier.fillMaxWidth()
                )
                BrandFooterBanner(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(110.dp),
                    onClick = { onNavigate(ScreenRoute.ABOUT) }
                )
                Spacer(Modifier.height(12.dp))
            }
        }
    }
}

@Composable
private fun HeroBannerCard(
    settings: LauncherSettingsState,
    telemetry: DeviceTelemetry,
    onLaunchGame: () -> Unit,
    heightDp: Int
) {
    val c = LocalGopalColors.current
    var slideIndex by remember { mutableIntStateOf(0) }
    val slideCount = 3
    val slideSubtitles = listOf(
        "Build. Explore. Survive.\nin the Ultimate Experience!",
        "${settings.activePreset.title} Ready\n${settings.ramAllocationMb} MB Heap • ${settings.renderDistance} Chunks",
        "Java ${settings.selectedJavaMajor} • ${settings.selectedLoader.displayName}\n${telemetry.primaryAbi} • GLES ${telemetry.glEsVersion}"
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(heightDp.dp)
            .clip(RoundedCornerShape(16.dp))
            .border(1.5.dp, c.borderGlow.copy(alpha = 0.75f), RoundedCornerShape(16.dp))
    ) {
        Image(
            painter = painterResource(
                when (slideIndex) {
                    1 -> R.drawable.shader_preview_art_1798360471252
                    2 -> R.drawable.brand_creeper_bg_1798360470604
                    else -> R.drawable.hero_voxel_clean_1798360492719
                }
            ),
            contentDescription = "Minecraft Java Edition Hero Banner",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        listOf(Color(0xD9050A06), Color(0x88050A06), Color(0x33050A06))
                    )
                )
        )

        // Left & right carousel arrows
        IconButton(
            onClick = { slideIndex = (slideIndex + slideCount - 1) % slideCount },
            modifier = Modifier
                .align(Alignment.CenterStart)
                .testTag("hero_prev_slide")
        ) {
            Icon(Icons.Filled.ChevronLeft, contentDescription = "Previous slide", tint = Color.White.copy(alpha = 0.85f))
        }
        IconButton(
            onClick = { slideIndex = (slideIndex + 1) % slideCount },
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .testTag("hero_next_slide")
        ) {
            Icon(Icons.Filled.ChevronRight, contentDescription = "Next slide", tint = Color.White.copy(alpha = 0.85f))
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 42.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Minecraft Java Edition stylized header
            Column {
                Text(
                    text = "MINECRAFT",
                    style = MaterialTheme.typography.displayMedium.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 2.sp,
                        fontSize = 30.sp
                    ),
                    color = Color.White,
                    maxLines = 1
                )
                Surface(
                    shape = RoundedCornerShape(4.dp),
                    color = Color(0xCC061108),
                    border = BorderStroke(1.dp, c.accent.copy(alpha = 0.7f))
                ) {
                    Text(
                        text = "JAVA EDITION  •  ${settings.selectedVersionId}",
                        style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 1.2.sp),
                        color = c.accent,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = slideSubtitles[slideIndex],
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = Color.White.copy(alpha = 0.94f),
                    maxLines = 2,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(10.dp))
                NeonLaunchButton(
                    text = "Launch Game",
                    onClick = onLaunchGame
                )
            }
        }

        // Slide dots
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            repeat(slideCount) { i ->
                Box(
                    modifier = Modifier
                        .size(if (i == slideIndex) 8.dp else 6.dp)
                        .clip(CircleShape)
                        .background(if (i == slideIndex) Color.White else Color.White.copy(alpha = 0.4f))
                )
            }
        }
    }
}

@Composable
private fun LiveDownloadStrip(
    download: DownloadTaskItem,
    formatBytes: (Long) -> String,
    onClick: () -> Unit
) {
    val c = LocalGopalColors.current
    val progress = if (download.totalBytes > 0L) {
        (download.downloadedBytes.toFloat() / download.totalBytes).coerceIn(0f, 1f)
    } else 0f
    NeonCard(
        borderColor = c.accent.copy(alpha = 0.7f),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Downloading: ${download.title}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = "${formatBytes(download.speedBytesPerSec)}/s  •  ${(progress * 100).toInt()}%",
                style = MaterialTheme.typography.labelSmall,
                color = c.accent
            )
        }
        Spacer(Modifier.height(4.dp))
        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier
                .fillMaxWidth()
                .height(5.dp)
                .clip(RoundedCornerShape(4.dp)),
            color = c.accent,
            trackColor = c.inputBg
        )
    }
}

@Composable
private fun QuickAccessCard(
    selectedVersion: String,
    onSelectQuickLoader: (LoaderType) -> Unit,
    onNavigate: (ScreenRoute) -> Unit
) {
    val c = LocalGopalColors.current
    NeonCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Bolt, contentDescription = null, tint = c.accent, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Quick Access", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            }
            Row(
                modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .clickable { onNavigate(ScreenRoute.VERSIONS) }
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("See All", style = MaterialTheme.typography.labelMedium, color = c.accent)
                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, tint = c.accent, modifier = Modifier.size(14.dp))
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            QuickAccessIconBadge(Icons.Filled.Grass, c.accent, "Vanilla", selectedVersion, {
                onSelectQuickLoader(LoaderType.VANILLA)
                onNavigate(ScreenRoute.VERSIONS)
            })
            QuickAccessIconBadge(Icons.Filled.Construction, Color(0xFFB0BEC5), "Forge", selectedVersion, {
                onSelectQuickLoader(LoaderType.FORGE)
                onNavigate(ScreenRoute.VERSIONS)
            })
            QuickAccessIconBadge(Icons.Filled.Layers, Color(0xFFE0C088), "Fabric", selectedVersion, {
                onSelectQuickLoader(LoaderType.FABRIC)
                onNavigate(ScreenRoute.VERSIONS)
            })
            QuickAccessIconBadge(Icons.Filled.Speed, Color(0xFFFF5252), "OptiFine", selectedVersion, {
                onSelectQuickLoader(LoaderType.OPTIFINE)
                onNavigate(ScreenRoute.VERSIONS)
            })
            QuickAccessIconBadge(Icons.Filled.Widgets, BlueUtil, "Quilt", selectedVersion, {
                onSelectQuickLoader(LoaderType.QUILT)
                onNavigate(ScreenRoute.VERSIONS)
            })
            QuickAccessIconBadge(Icons.Filled.Extension, PurpleMod, "Mods", "Live", {
                onNavigate(ScreenRoute.MODS)
            })
            QuickAccessIconBadge(Icons.Filled.Tune, GoldPremium, "Graphics", "GL/VK", {
                onNavigate(ScreenRoute.GRAPHICS)
            })
            QuickAccessIconBadge(Icons.Filled.Storage, CyanAccent, "Servers", "Ping", {
                onNavigate(ScreenRoute.SERVERS)
            })
        }
    }
}

@Composable
private fun PerformanceBoosterCard(
    settings: LauncherSettingsState,
    telemetry: DeviceTelemetry,
    onToggleBooster: (Boolean) -> Unit,
    onAutoOptimize: () -> Unit,
    onOpenCenter: () -> Unit
) {
    val c = LocalGopalColors.current
    val ramGbUsed = telemetry.usedRamMb / 1024.0
    val ramRatio = if (telemetry.totalRamMb > 0L) telemetry.usedRamMb.toFloat() / telemetry.totalRamMb else 0.5f
    val fpsRatio = (telemetry.measuredFps.toFloat() / telemetry.refreshRateHz.coerceAtLeast(60)).coerceIn(0.1f, 1f)

    NeonCard(
        modifier = Modifier.fillMaxWidth(),
        borderColor = c.borderGlow.copy(alpha = 0.7f),
        contentPadding = PaddingValues(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Filled.RocketLaunch, contentDescription = null, tint = c.purple, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text("Performance Booster", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
                Text(
                    if (telemetry.is4GbClassDevice) "4GB RAM Low-Lag Mode" else "Real-Time Device Telemetry",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
            NeonSwitch(
                checked = settings.performanceBoosterEnabled,
                onCheckedChange = onToggleBooster,
                modifier = Modifier.testTag("booster_toggle")
            )
        }
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onOpenCenter),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            CircularGaugeRing(
                valueText = telemetry.measuredFps.toString(),
                label = "FPS",
                progress = fpsRatio,
                color = c.accent,
                size = 64.dp
            )
            CircularGaugeRing(
                valueText = String.format("%.1f", ramGbUsed),
                label = "RAM GB",
                progress = ramRatio,
                color = if (ramRatio > 0.85f) c.warn else c.accent,
                size = 64.dp
            )
            CircularGaugeRing(
                valueText = "",
                label = if (settings.performanceBoosterEnabled) "Optimized" else "Default",
                progress = if (settings.performanceBoosterEnabled) 1f else 0.35f,
                color = if (settings.performanceBoosterEnabled) c.accent else c.warn,
                size = 54.dp,
                checkIcon = true
            )
        }
        Spacer(Modifier.height(10.dp))
        CheckMetricRow("Render Distance: ${settings.renderDistance} chunks")
        CheckMetricRow("Graphics: ${settings.graphicsQuality}  •  Scale: ${settings.resolutionScale}%")
        CheckMetricRow("Simulation Distance: ${settings.simulationDistance} chunks")
        CheckMetricRow("Max Framerate: ${settings.maxFramerate} FPS")
        Spacer(Modifier.height(10.dp))
        NeonOutlineButton(
            text = "Auto Optimize",
            icon = Icons.Filled.Bolt,
            onClick = onAutoOptimize,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("auto_optimize_button")
        )
    }
}

@Composable
private fun CheckMetricRow(text: String) {
    val c = LocalGopalColors.current
    Row(
        modifier = Modifier.padding(vertical = 1.5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = c.accent, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(6.dp))
        Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun JavaSettingsCompactCard(
    settings: LauncherSettingsState,
    telemetry: DeviceTelemetry,
    onToggleEnabled: (Boolean) -> Unit,
    onChangeRam: (Int) -> Unit,
    onOpenJava: () -> Unit
) {
    val c = LocalGopalColors.current
    val safeMax = PerformanceOptimizer.computeSafeMaxRamMb(telemetry.totalRamMb).coerceAtLeast(1024)
    NeonCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Filled.Coffee, contentDescription = null, tint = Color(0xFFFFB74D), modifier = Modifier.size(19.dp))
            Spacer(Modifier.width(6.dp))
            Text("Java Settings", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
            NeonSwitch(checked = settings.javaSettingsEnabled, onCheckedChange = onToggleEnabled)
        }
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("Java Path", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = c.inputBg,
                border = BorderStroke(1.dp, c.border),
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    "Java ${settings.selectedJavaMajor} (${telemetry.primaryAbi})",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                )
            }
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = c.cardElevated,
                border = BorderStroke(1.dp, c.border),
                modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .clickable(onClick = onOpenJava)
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 10.dp)) {
                    Text("Change", style = MaterialTheme.typography.labelSmall, color = c.accent)
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Memory Allocation", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                "${settings.ramAllocationMb} MB / ${safeMax} MB safe",
                style = MaterialTheme.typography.labelSmall,
                color = c.accent
            )
        }
        Slider(
            value = settings.ramAllocationMb.coerceIn(512, safeMax).toFloat(),
            onValueChange = { onChangeRam((it / 128).toInt() * 128) },
            valueRange = 512f..safeMax.toFloat(),
            colors = SliderDefaults.colors(
                thumbColor = c.accent,
                activeTrackColor = c.accent,
                inactiveTrackColor = c.inputBg
            ),
            modifier = Modifier.fillMaxWidth()
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onOpenJava),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = c.inputBg,
                border = BorderStroke(1.dp, c.border),
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = settings.jvmArgs.ifBlank { "-XX:+UseG1GC -Xmx${settings.ramAllocationMb}M" },
                    fontFamily = MonoFontFamily,
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                )
            }
            IconButton(onClick = onOpenJava) {
                Icon(Icons.Filled.Edit, contentDescription = "Edit JVM arguments", tint = c.accent, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun YourWorldsCompactCard(
    worlds: List<WorldEntry>,
    formatBytes: (Long) -> String,
    onSeeAll: () -> Unit,
    onLaunchWorld: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = LocalGopalColors.current
    NeonCard(modifier = modifier, contentPadding = PaddingValues(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Public, contentDescription = null, tint = c.accent, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Your Worlds", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            }
            Row(
                modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .clickable(onClick = onSeeAll)
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("See All", style = MaterialTheme.typography.labelMedium, color = c.accent)
                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, tint = c.accent, modifier = Modifier.size(14.dp))
            }
        }
        if (worlds.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = c.cardElevated,
                border = BorderStroke(1.dp, c.border.copy(alpha = 0.6f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onSeeAll)
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.Grass, contentDescription = null, tint = c.accent, modifier = Modifier.size(28.dp))
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text("No worlds yet", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                        Text("Tap to create or import a real .zip world.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                worlds.take(3).forEachIndexed { idx, w ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = c.cardElevated,
                        border = BorderStroke(1.dp, c.border),
                        modifier = Modifier
                            .width(126.dp)
                            .clickable(onClick = onLaunchWorld)
                    ) {
                        Column {
                            Image(
                                painter = painterResource(
                                    if (idx % 2 == 0) R.drawable.hero_voxel_clean_1798360492719
                                    else R.drawable.shader_preview_art_1798360471252
                                ),
                                contentDescription = w.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(54.dp)
                            )
                            Column(modifier = Modifier.padding(6.dp)) {
                                Text(w.name, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    "${w.gameMode} • ${formatBytes(w.sizeBytes)}",
                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ModManagerCompactCard(
    localMods: List<LocalModItem>,
    onlineMods: List<ModrinthProject>,
    onManage: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = LocalGopalColors.current
    NeonCard(modifier = modifier, contentPadding = PaddingValues(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Extension, contentDescription = null, tint = c.purple, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Mod Manager", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            }
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = c.accent.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, c.accent.copy(alpha = 0.7f)),
                modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .clickable(onClick = onManage)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Manage", style = MaterialTheme.typography.labelMedium, color = c.accent)
                    Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, tint = c.accent, modifier = Modifier.size(14.dp))
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        val preview = if (localMods.isNotEmpty()) {
            localMods.take(4).map { Triple(it.modName, null as String?, it.enabled) }
        } else {
            onlineMods.take(4).map { Triple(it.title, it.iconUrl, false) }
        }
        if (preview.isEmpty()) {
            Text(
                "Browse live Modrinth optimization mods or import local .jar files.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 8.dp)
            )
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                preview.forEach { (title, iconUrl, _) ->
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clickable(onClick = onManage),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = c.cardElevated,
                            border = BorderStroke(1.dp, c.border),
                            modifier = Modifier.size(38.dp)
                        ) {
                            if (!iconUrl.isNullOrBlank()) {
                                AsyncImage(
                                    model = iconUrl,
                                    contentDescription = title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Filled.Extension, contentDescription = null, tint = c.purple, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = title,
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}
