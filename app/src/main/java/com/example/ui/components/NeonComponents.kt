package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CloseFullscreen
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.ScreenRoute
import com.example.ui.theme.LocalGopalColors

@Composable
fun CircuitBackground(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val c = LocalGopalColors.current
    val bg = MaterialTheme.colorScheme.background
    val glow = c.accent
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(bg)
            .drawBehind {
                // Soft emerald radial halo at top
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(glow.copy(alpha = if (c.isDark) 0.14f else 0.08f), Color.Transparent),
                        center = Offset(size.width * 0.42f, 0f),
                        radius = size.maxDimension * 0.55f
                    ),
                    radius = size.maxDimension * 0.55f,
                    center = Offset(size.width * 0.42f, 0f)
                )
                // Crisp subtle circuit traces matching the reference header glow
                val lineColor = glow.copy(alpha = if (c.isDark) 0.12f else 0.09f)
                val stroke = 1.5.dp.toPx()
                val p1 = Path().apply {
                    moveTo(size.width * 0.12f, 0f)
                    lineTo(size.width * 0.18f, 44.dp.toPx())
                    lineTo(size.width * 0.34f, 44.dp.toPx())
                }
                val p2 = Path().apply {
                    moveTo(size.width * 0.88f, 0f)
                    lineTo(size.width * 0.80f, 52.dp.toPx())
                    lineTo(size.width * 0.64f, 52.dp.toPx())
                }
                drawPath(p1, lineColor, style = Stroke(stroke))
                drawPath(p2, lineColor, style = Stroke(stroke))
            }
    ) {
        content()
    }
}

@Composable
fun NeonCard(
    modifier: Modifier = Modifier,
    borderColor: Color = LocalGopalColors.current.border,
    backgroundColor: Color = LocalGopalColors.current.cardBg,
    cornerRadius: Dp = 14.dp,
    borderWidth: Dp = 1.dp,
    contentPadding: PaddingValues = PaddingValues(12.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(cornerRadius),
        color = backgroundColor,
        border = BorderStroke(borderWidth, borderColor)
    ) {
        Column(modifier = Modifier.padding(contentPadding), content = content)
    }
}

@Composable
fun GopalTopBar(
    isFullscreen: Boolean,
    activeDownloadCount: Int,
    onNavigate: (ScreenRoute) -> Unit,
    onToggleFullscreen: () -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    val c = LocalGopalColors.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = if (compact) 12.dp else 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Image(
            painter = painterResource(R.drawable.ic_gopal_logo_1798360469085),
            contentDescription = "GOPAL GAME'S Logo",
            modifier = Modifier
                .size(if (compact) 38.dp else 44.dp)
                .clip(RoundedCornerShape(10.dp))
                .border(1.5.dp, c.accent.copy(alpha = 0.7f), RoundedCornerShape(10.dp)),
            contentScale = ContentScale.Crop
        )
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "GOPAL GAME'S",
                style = MaterialTheme.typography.titleLarge.copy(
                    fontSize = if (compact) 17.sp else 20.sp,
                    letterSpacing = 0.8.sp
                ),
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "Play • Optimize • Enjoy",
                style = MaterialTheme.typography.bodySmall,
                color = c.accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (!compact) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = c.goldBg,
                border = BorderStroke(1.dp, c.gold.copy(alpha = 0.85f)),
                modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .clickable { onNavigate(ScreenRoute.PERFORMANCE) }
                    .testTag("top_turbo_badge")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.WorkspacePremium, contentDescription = null, tint = c.gold, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("4GB Turbo", style = MaterialTheme.typography.labelMedium, color = c.gold)
                }
            }
            Spacer(Modifier.width(6.dp))
        }

        // Downloads / Notifications button with real active count badge
        Box {
            IconButton(
                onClick = { onNavigate(ScreenRoute.DOWNLOADS) },
                modifier = Modifier.testTag("top_downloads_btn")
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = c.cardElevated,
                    border = BorderStroke(1.dp, c.border),
                    modifier = Modifier.size(38.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            if (activeDownloadCount > 0) Icons.Filled.Download else Icons.Filled.Notifications,
                            contentDescription = "Downloads and notifications",
                            tint = if (activeDownloadCount > 0) c.accent else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
            if (activeDownloadCount > 0) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 6.dp, end = 6.dp)
                        .size(16.dp)
                        .background(c.danger, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = activeDownloadCount.coerceAtMost(9).toString(),
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
            }
        }

        IconButton(
            onClick = { onNavigate(ScreenRoute.SETTINGS) },
            modifier = Modifier.testTag("top_settings_btn")
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = c.cardElevated,
                border = BorderStroke(1.dp, c.border),
                modifier = Modifier.size(38.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.Settings, contentDescription = "Settings", tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(20.dp))
                }
            }
        }

        if (!compact) {
            IconButton(
                onClick = onToggleFullscreen,
                modifier = Modifier.testTag("top_fullscreen_btn")
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = c.cardElevated,
                    border = BorderStroke(1.dp, c.border),
                    modifier = Modifier.size(38.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            if (isFullscreen) Icons.Filled.CloseFullscreen else Icons.Filled.Fullscreen,
                            contentDescription = "Toggle fullscreen",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

private data class SidebarEntry(
    val route: ScreenRoute,
    val label: String,
    val iconActive: ImageVector,
    val iconInactive: ImageVector
)

private val sidebarEntries = listOf(
    SidebarEntry(ScreenRoute.HOME, "Home", Icons.Filled.Home, Icons.Outlined.Home),
    SidebarEntry(ScreenRoute.PLAY, "Play", Icons.Filled.SportsEsports, Icons.Outlined.SportsEsports),
    SidebarEntry(ScreenRoute.MODPACKS, "Modpacks", Icons.Filled.Layers, Icons.Outlined.Layers),
    SidebarEntry(ScreenRoute.SERVERS, "Servers", Icons.Filled.Storage, Icons.Outlined.Storage),
    SidebarEntry(ScreenRoute.PERFORMANCE, "Boost", Icons.Filled.Speed, Icons.Outlined.Speed),
    SidebarEntry(ScreenRoute.SETTINGS, "Settings", Icons.Filled.Settings, Icons.Outlined.Settings),
    SidebarEntry(ScreenRoute.ABOUT, "About", Icons.Filled.Info, Icons.Outlined.Info)
)

@Composable
fun GopalSidebarRail(
    currentRoute: ScreenRoute,
    onSelect: (ScreenRoute) -> Unit,
    modifier: Modifier = Modifier
) {
    val c = LocalGopalColors.current
    Column(
        modifier = modifier
            .width(86.dp)
            .background(
                Brush.verticalGradient(
                    listOf(c.sidebarBg, c.sidebarBg.copy(alpha = 0.96f), c.accent.copy(alpha = 0.14f))
                )
            )
            .border(width = 1.dp, color = c.border.copy(alpha = 0.55f))
            .padding(vertical = 8.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        sidebarEntries.forEach { entry ->
            val selected = currentRoute == entry.route ||
                (entry.route == ScreenRoute.PLAY && currentRoute in listOf(ScreenRoute.VERSIONS, ScreenRoute.CONTROLS)) ||
                (entry.route == ScreenRoute.MODPACKS && currentRoute in listOf(ScreenRoute.MODS, ScreenRoute.RESOURCE_PACKS, ScreenRoute.SHADERS)) ||
                (entry.route == ScreenRoute.PERFORMANCE && currentRoute in listOf(ScreenRoute.GRAPHICS, ScreenRoute.JAVA))
            val bg = if (selected) {
                Brush.horizontalGradient(listOf(c.accentDeep, c.accent.copy(alpha = 0.85f)))
            } else {
                Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent))
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(bg)
                    .then(
                        if (selected) Modifier.border(1.dp, c.accent, RoundedCornerShape(12.dp))
                        else Modifier
                    )
                    .clickable { onSelect(entry.route) }
                    .testTag("nav_${entry.route.name.lowercase()}")
                    .padding(vertical = 6.dp, horizontal = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = if (selected) entry.iconActive else entry.iconInactive,
                        contentDescription = entry.label,
                        tint = if (selected) Color(0xFF001E07) else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(21.dp)
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = entry.label,
                        style = MaterialTheme.typography.labelMedium.copy(fontSize = 11.sp),
                        color = if (selected) Color(0xFF001E07) else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        Spacer(Modifier.weight(1f))
        Box(
            modifier = Modifier
                .fillMaxWidth(0.75f)
                .height(3.dp)
                .clip(RoundedCornerShape(50))
                .background(c.accent.copy(alpha = 0.7f))
        )
    }
}

@Composable
fun GopalBottomBar(
    currentRoute: ScreenRoute,
    onSelect: (ScreenRoute) -> Unit,
    modifier: Modifier = Modifier
) {
    val c = LocalGopalColors.current
    val compactTabs = listOf(
        SidebarEntry(ScreenRoute.HOME, "Home", Icons.Filled.Home, Icons.Outlined.Home),
        SidebarEntry(ScreenRoute.PLAY, "Play", Icons.Filled.SportsEsports, Icons.Outlined.SportsEsports),
        SidebarEntry(ScreenRoute.VERSIONS, "Versions", Icons.Filled.Layers, Icons.Outlined.Layers),
        SidebarEntry(ScreenRoute.MODS, "Mods", Icons.Filled.Extension, Icons.Filled.Extension),
        SidebarEntry(ScreenRoute.PERFORMANCE, "Boost", Icons.Filled.Speed, Icons.Outlined.Speed)
    )
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = c.sidebarBg,
        border = BorderStroke(1.dp, c.border.copy(alpha = 0.6f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceAround,
            verticalAlignment = Alignment.CenterVertically
        ) {
            compactTabs.forEach { entry ->
                val selected = currentRoute == entry.route
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (selected) c.accent.copy(alpha = 0.16f) else Color.Transparent)
                        .then(
                            if (selected) Modifier.border(1.dp, c.accent.copy(alpha = 0.75f), RoundedCornerShape(10.dp))
                            else Modifier
                        )
                        .clickable { onSelect(entry.route) }
                        .testTag("bottom_nav_${entry.route.name.lowercase()}")
                        .padding(vertical = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = if (selected) entry.iconActive else entry.iconInactive,
                            contentDescription = entry.label,
                            tint = if (selected) c.accent else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = entry.label,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (selected) c.accent else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun NeonLaunchButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector = Icons.Filled.PlayArrow
) {
    val c = LocalGopalColors.current
    Box(
        modifier = modifier
            .defaultMinSize(minHeight = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(Brush.horizontalGradient(listOf(c.accent, c.accentDeep)))
            .border(1.5.dp, Color(0xFF9BFFB8), RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .testTag("launch_game_button")
            .padding(horizontal = 20.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = Color(0xFF001C07), modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(6.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = Color(0xFF001C07),
                maxLines = 1
            )
        }
    }
}

@Composable
fun NeonOutlineButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    tint: Color = LocalGopalColors.current.accent
) {
    Surface(
        modifier = modifier
            .defaultMinSize(minHeight = 48.dp)
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(10.dp),
        color = tint.copy(alpha = 0.08f),
        border = BorderStroke(1.dp, tint.copy(alpha = 0.75f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (icon != null) {
                Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
            }
            Text(text, style = MaterialTheme.typography.labelLarge, color = tint, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
fun CircularGaugeRing(
    valueText: String,
    label: String,
    progress: Float,
    color: Color = LocalGopalColors.current.accent,
    size: Dp = 68.dp,
    checkIcon: Boolean = false
) {
    val animProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = spring(stiffness = 260f),
        label = "gauge"
    )
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(modifier = Modifier.size(size), contentAlignment = Alignment.Center) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val stroke = 5.5.dp.toPx()
                val pad = stroke / 2f
                val arcSize = Size(this.size.width - stroke, this.size.height - stroke)
                drawArc(
                    color = color.copy(alpha = 0.2f),
                    startAngle = 135f,
                    sweepAngle = 270f,
                    useCenter = false,
                    topLeft = Offset(pad, pad),
                    size = arcSize,
                    style = Stroke(stroke, cap = StrokeCap.Round)
                )
                drawArc(
                    color = color,
                    startAngle = 135f,
                    sweepAngle = 270f * animProgress,
                    useCenter = false,
                    topLeft = Offset(pad, pad),
                    size = arcSize,
                    style = Stroke(stroke, cap = StrokeCap.Round)
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (checkIcon) {
                    Icon(Icons.Filled.Check, contentDescription = label, tint = color, modifier = Modifier.size(26.dp))
                } else {
                    Text(
                        text = valueText,
                        style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp, fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1
                    )
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }
        }
        if (checkIcon) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

@Composable
fun FpsSparklineGraph(
    values: List<Int>,
    modifier: Modifier = Modifier,
    lineColor: Color = LocalGopalColors.current.accent
) {
    Canvas(modifier = modifier) {
        val data = if (values.size >= 2) values else listOf(60, 60)
        val maxVal = (data.maxOrNull() ?: 60).coerceAtLeast(30).toFloat()
        val minVal = 0f
        val range = (maxVal - minVal).coerceAtLeast(1f)
        val stepX = size.width / (data.size - 1).coerceAtLeast(1)

        // Grid lines
        for (i in 0..3) {
            val y = size.height * (i / 3f)
            drawLine(
                color = lineColor.copy(alpha = 0.14f),
                start = Offset(0f, y),
                end = Offset(size.width, y),
                strokeWidth = 1.dp.toPx()
            )
        }

        val linePath = Path()
        val fillPath = Path()
        data.forEachIndexed { idx, v ->
            val x = idx * stepX
            val y = size.height - ((v - minVal) / range) * (size.height - 6.dp.toPx()) - 3.dp.toPx()
            if (idx == 0) {
                linePath.moveTo(x, y)
                fillPath.moveTo(x, size.height)
                fillPath.lineTo(x, y)
            } else {
                linePath.lineTo(x, y)
                fillPath.lineTo(x, y)
            }
        }
        fillPath.lineTo(size.width, size.height)
        fillPath.close()

        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(listOf(lineColor.copy(alpha = 0.30f), Color.Transparent))
        )
        drawPath(
            path = linePath,
            color = lineColor,
            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
        )
    }
}

@Composable
fun ScreenHeader(
    title: String,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    trailing: @Composable (() -> Unit)? = null
) {
    val c = LocalGopalColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (onBack != null) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("screen_back_button")) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = c.accent)
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        trailing?.invoke()
    }
}

@Composable
fun NeonSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val c = LocalGopalColors.current
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        modifier = modifier,
        colors = SwitchDefaults.colors(
            checkedThumbColor = Color.White,
            checkedTrackColor = c.accentDeep,
            checkedBorderColor = c.accent,
            uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
            uncheckedTrackColor = c.inputBg,
            uncheckedBorderColor = c.border
        )
    )
}

@Composable
fun BrandFooterBanner(
    modifier: Modifier = Modifier,
    onClick: () -> Unit = {}
) {
    val c = LocalGopalColors.current
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .border(1.dp, c.border, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
    ) {
        Image(
            painter = painterResource(R.drawable.brand_creeper_bg_1798360470604),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(listOf(Color.Transparent, Color(0xCC030804)))
                )
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "GOPAL GAME'S",
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                ),
                color = Color.White
            )
            Text(
                text = "— Play Beyond Limits —",
                style = MaterialTheme.typography.bodySmall,
                color = c.accent
            )
        }
    }
}

@Composable
fun EmptyStatePanel(
    icon: ImageVector,
    title: String,
    subtitle: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    val c = LocalGopalColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Surface(
            shape = CircleShape,
            color = c.accent.copy(alpha = 0.1f),
            border = BorderStroke(1.dp, c.border),
            modifier = Modifier.size(56.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = null, tint = c.accent, modifier = Modifier.size(28.dp))
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        Spacer(Modifier.height(4.dp))
        Text(
            subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(12.dp))
            NeonOutlineButton(text = actionLabel, onClick = onAction, icon = Icons.Filled.Bolt)
        }
    }
}

@Composable
fun QuickAccessIconBadge(icon: ImageVector, tint: Color, label: String, version: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = LocalGopalColors.current
    Surface(
        modifier = modifier
            .defaultMinSize(minWidth = 74.dp, minHeight = 84.dp)
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = c.cardElevated,
        border = BorderStroke(1.dp, c.border.copy(alpha = 0.8f))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(tint.copy(alpha = 0.18f))
                    .border(1.dp, tint.copy(alpha = 0.65f), RoundedCornerShape(8.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (version.isNotBlank()) {
                Text(
                    text = version,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }
    }
}

fun formatDownloadsCount(count: Long): String = when {
    count >= 1_000_000L -> String.format("%.1fM", count / 1_000_000.0)
    count >= 1_000L -> String.format("%.1fK", count / 1_000.0)
    else -> count.toString()
}
