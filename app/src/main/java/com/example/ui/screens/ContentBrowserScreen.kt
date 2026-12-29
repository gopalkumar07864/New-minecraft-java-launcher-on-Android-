package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.core.ModrinthProject
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.NeonCard
import com.example.ui.components.NeonOutlineButton
import com.example.ui.components.ScreenHeader
import com.example.ui.components.formatDownloadsCount
import com.example.ui.theme.LocalGopalColors
import java.io.File

@Composable
fun ContentBrowserScreen(
    title: String,
    projectType: String, // "modpack", "resourcepack", "shader"
    subtitle: String,
    localFiles: List<File>,
    onlineProjects: List<ModrinthProject>,
    selectedShaderName: String,
    isLoading: Boolean,
    error: String?,
    onBack: () -> Unit,
    onSearchOnline: (String) -> Unit,
    onDownloadOnline: (ModrinthProject) -> Unit,
    onImportUri: (Uri) -> Unit,
    onDeleteLocal: (File) -> Unit,
    onSelectShader: ((String) -> Unit)? = null,
    formatBytes: (Long) -> String
) {
    val c = LocalGopalColors.current
    var tab by remember { mutableStateOf("Online") }
    var query by remember { mutableStateOf("") }
    val icon = when (projectType) {
        "resourcepack" -> Icons.Filled.Palette
        "shader" -> Icons.Filled.AutoAwesome
        else -> Icons.Filled.Layers
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) onImportUri(uri) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        ScreenHeader(
            title = title,
            subtitle = "$subtitle • ${localFiles.size} local",
            onBack = onBack,
            trailing = {
                NeonOutlineButton(
                    text = "Import",
                    icon = Icons.Filled.UploadFile,
                    onClick = { importLauncher.launch(arrayOf("application/zip", "application/octet-stream", "*/*")) }
                )
            }
        )

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Online", "Installed").forEach { label ->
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
                            if (label == "Installed") "Installed (${localFiles.size})" else "Modrinth Online",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (selected) Color(0xFF001C07) else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        if (tab == "Online") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search $title on Modrinth...") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                NeonOutlineButton(
                    text = "Search",
                    icon = Icons.Filled.Search,
                    onClick = { onSearchOnline(query) }
                )
            }
            Spacer(Modifier.height(8.dp))

            when {
                isLoading && onlineProjects.isEmpty() -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = c.accent)
                    }
                }
                error != null && onlineProjects.isEmpty() -> {
                    EmptyStatePanel(
                        icon = icon,
                        title = "Modrinth request failed",
                        subtitle = error,
                        actionLabel = "Retry",
                        onAction = { onSearchOnline(query) }
                    )
                }
                else -> {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 14.dp)) {
                        items(onlineProjects, key = { it.projectId }) { p ->
                            NeonCard(contentPadding = PaddingValues(10.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = c.cardElevated,
                                        border = BorderStroke(1.dp, c.border),
                                        modifier = Modifier.size(48.dp)
                                    ) {
                                        if (!p.iconUrl.isNullOrBlank()) {
                                            AsyncImage(
                                                model = p.iconUrl,
                                                contentDescription = p.title,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        } else {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(icon, contentDescription = null, tint = c.accent)
                                            }
                                        }
                                    }
                                    Spacer(Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(p.title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text("${p.author} • ${formatDownloadsCount(p.downloads)} DL", style = MaterialTheme.typography.labelSmall, color = c.accent)
                                        Text(p.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = c.accent,
                                        modifier = Modifier
                                            .defaultMinSize(minHeight = 48.dp)
                                            .clickable { onDownloadOnline(p) }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(Icons.Filled.Download, contentDescription = "Download", tint = Color(0xFF001C07), modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Get", style = MaterialTheme.typography.labelLarge, color = Color(0xFF001C07))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            if (localFiles.isEmpty()) {
                EmptyStatePanel(
                    icon = icon,
                    title = "No local $title installed",
                    subtitle = "Download from Modrinth Online or import a .zip / .mrpack file from your device.",
                    actionLabel = "Browse Online",
                    onAction = { tab = "Online" }
                )
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 14.dp)) {
                    items(localFiles, key = { it.absolutePath }) { f ->
                        val isActiveShader = projectType == "shader" && selectedShaderName == f.nameWithoutExtension
                        NeonCard(borderColor = if (isActiveShader) c.accent else c.border, contentPadding = PaddingValues(10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(c.accent.copy(alpha = 0.12f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(icon, contentDescription = null, tint = c.accent)
                                }
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(f.nameWithoutExtension, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${f.extension.uppercase()} • ${formatBytes(f.length())}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                if (onSelectShader != null) {
                                    NeonOutlineButton(
                                        text = if (isActiveShader) "Active" else "Use",
                                        icon = Icons.Filled.Check,
                                        onClick = { onSelectShader(if (isActiveShader) "None" else f.nameWithoutExtension) }
                                    )
                                }
                                IconButton(onClick = { onDeleteLocal(f) }) {
                                    Icon(Icons.Filled.Delete, contentDescription = "Delete file", tint = c.danger)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
