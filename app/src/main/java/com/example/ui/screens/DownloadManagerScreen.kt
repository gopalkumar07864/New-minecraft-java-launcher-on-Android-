package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.ClearAll
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.DeviceTelemetry
import com.example.core.DownloadTaskItem
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.NeonCard
import com.example.ui.components.NeonOutlineButton
import com.example.ui.components.ScreenHeader
import com.example.ui.theme.LocalGopalColors
import com.example.ui.theme.MonoFontFamily

@Composable
fun DownloadManagerScreen(
    downloads: List<DownloadTaskItem>,
    telemetry: DeviceTelemetry,
    maxConcurrency: Int,
    onChangeConcurrency: (Int) -> Unit,
    onBack: () -> Unit,
    onPause: (String) -> Unit,
    onCancel: (String) -> Unit,
    onResumeOrRetry: (DownloadTaskItem) -> Unit,
    onRemove: (String) -> Unit,
    onPauseAll: () -> Unit,
    onClearFinished: () -> Unit,
    formatBytes: (Long) -> String,
    formatEta: (Long) -> String
) {
    val c = LocalGopalColors.current
    var tab by remember { mutableStateOf("Active") }
    val active = downloads.filter { it.status in listOf("queued", "downloading", "paused") }
    val completed = downloads.filter { it.status == "completed" }
    val failed = downloads.filter { it.status in listOf("failed", "cancelled") }
    val shown = when (tab) {
        "Completed" -> completed
        "Failed" -> failed
        else -> active
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        ScreenHeader(
            title = "Download Manager",
            subtitle = String.format("Free Storage: %.2f GB / %.2f GB", telemetry.storageFreeGb, telemetry.storageTotalGb),
            onBack = onBack
        )

        NeonCard(contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Concurrent Downloads", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("$maxConcurrency parallel stream(s)", fontFamily = MonoFontFamily, style = MaterialTheme.typography.labelSmall, color = c.accent)
            }
            Slider(
                value = maxConcurrency.toFloat(),
                onValueChange = { onChangeConcurrency(it.toInt().coerceIn(1, 8)) },
                valueRange = 1f..8f,
                steps = 6,
                colors = SliderDefaults.colors(thumbColor = c.accent, activeTrackColor = c.accent)
            )
        }

        Spacer(Modifier.height(8.dp))

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(
                "Active" to active.size,
                "Completed" to completed.size,
                "Failed" to failed.size
            ).forEach { (label, count) ->
                val selected = tab == label
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (selected) c.accent else c.cardElevated,
                    border = BorderStroke(1.dp, if (selected) c.accent else c.border),
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 48.dp)
                        .clickable { tab = label }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            "$label ($count)",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (selected) Color(0xFF001C07) else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        Box(modifier = Modifier.weight(1f)) {
            if (shown.isEmpty()) {
                EmptyStatePanel(
                    icon = Icons.Filled.Download,
                    title = "No $tab downloads",
                    subtitle = "Install a Minecraft version to stream client JAR, libraries, natives, and all asset objects with SHA-1 verification."
                )
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(shown, key = { it.id }) { d ->
                        val ratio = when {
                            d.totalBytes > 0L -> (d.downloadedBytes.toFloat() / d.totalBytes).coerceIn(0f, 1f)
                            d.totalFiles > 0 -> (d.completedFiles.toFloat() / d.totalFiles).coerceIn(0f, 1f)
                            else -> 0f
                        }
                        NeonCard(
                            borderColor = when (d.status) {
                                "failed" -> c.danger
                                "cancelled" -> c.warn
                                "completed" -> c.accent
                                else -> c.border
                            },
                            contentPadding = PaddingValues(10.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(d.title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                                        if (d.stage.isNotBlank()) {
                                            Surface(shape = RoundedCornerShape(4.dp), color = c.accent.copy(alpha = 0.16f)) {
                                                Text(d.stage.uppercase(), style = MaterialTheme.typography.labelSmall, color = c.accent, modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp))
                                            }
                                        }
                                    }
                                    if (d.totalFiles > 1) {
                                        Text(
                                            "Files: ${d.completedFiles} / ${d.totalFiles}  •  ${formatBytes(d.downloadedBytes)} / ${formatBytes(d.totalBytes)}",
                                            fontFamily = MonoFontFamily,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                    Text(
                                        when (d.status) {
                                            "downloading" -> "${(ratio * 100).toInt()}% • ${formatBytes(d.speedBytesPerSec)}/s • ${formatEta(d.etaSeconds)}"
                                            "completed" -> "Verified • ${d.completedFiles}/${d.totalFiles} files • ${formatBytes(d.downloadedBytes)}"
                                            "failed", "cancelled" -> d.errorMessage ?: d.status.uppercase()
                                            else -> "${d.status.uppercase()} • ${formatBytes(d.downloadedBytes)}"
                                        },
                                        fontFamily = MonoFontFamily,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (d.status == "failed") c.danger else if (d.status == "cancelled") c.warn else c.accent,
                                        maxLines = 2
                                    )
                                }
                                if (d.status == "downloading") {
                                    IconButton(onClick = { onPause(d.id) }) {
                                        Icon(Icons.Filled.Pause, contentDescription = "Pause", tint = c.warn, modifier = Modifier.size(22.dp))
                                    }
                                    IconButton(onClick = { onCancel(d.id) }) {
                                        Icon(Icons.Filled.Cancel, contentDescription = "Cancel", tint = c.danger, modifier = Modifier.size(20.dp))
                                    }
                                } else if (d.status in listOf("paused", "failed", "cancelled")) {
                                    IconButton(onClick = { onResumeOrRetry(d) }) {
                                        Icon(
                                            if (d.status == "paused") Icons.Filled.PlayArrow else Icons.Filled.Refresh,
                                            contentDescription = "Resume or retry",
                                            tint = c.accent,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                }
                                IconButton(onClick = { onRemove(d.id) }) {
                                    Icon(Icons.Filled.Delete, contentDescription = "Remove task", tint = c.danger, modifier = Modifier.size(20.dp))
                                }
                            }
                            if (d.status in listOf("downloading", "paused", "queued")) {
                                Spacer(Modifier.height(6.dp))
                                LinearProgressIndicator(
                                    progress = { ratio },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(4.dp)),
                                    color = c.accent,
                                    trackColor = c.inputBg
                                )
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NeonOutlineButton(text = "Clear Finished", onClick = onClearFinished, icon = Icons.Filled.ClearAll, modifier = Modifier.weight(1f))
            NeonOutlineButton(text = "Pause All", onClick = onPauseAll, icon = Icons.Filled.Pause, modifier = Modifier.weight(1f))
        }
        Spacer(Modifier.height(6.dp))
    }
}
