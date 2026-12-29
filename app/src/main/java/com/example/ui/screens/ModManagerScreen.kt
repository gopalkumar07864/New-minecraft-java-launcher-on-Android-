package com.example.ui.screens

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
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.core.LauncherSettingsState
import com.example.core.LocalModItem
import com.example.core.ModrinthProject
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.NeonCard
import com.example.ui.components.NeonOutlineButton
import com.example.ui.components.NeonSwitch
import com.example.ui.components.ScreenHeader
import com.example.ui.components.formatDownloadsCount
import com.example.ui.theme.LocalGopalColors

@Composable
fun ModManagerScreen(
    settings: LauncherSettingsState,
    localMods: List<LocalModItem>,
    onlineMods: List<ModrinthProject>,
    isLoading: Boolean,
    error: String?,
    onBack: () -> Unit,
    onSearchOnline: (String) -> Unit,
    onDownloadOnline: (ModrinthProject) -> Unit,
    onToggleLocal: (LocalModItem) -> Unit,
    onDeleteLocal: (LocalModItem) -> Unit,
    onImportModUri: (android.net.Uri) -> Unit,
    formatBytes: (Long) -> String
) {
    val c = LocalGopalColors.current
    var tab by remember { mutableStateOf("Installed") }
    var search by remember { mutableStateOf("") }
    var pendingDelete by remember { mutableStateOf<LocalModItem?>(null) }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onImportModUri(uri)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        ScreenHeader(
            title = "Mod Manager",
            subtitle = "${localMods.size} local • Live Modrinth API v2",
            onBack = onBack
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf("Installed", "Online", "Local").forEach { label ->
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
                            label,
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
                    value = search,
                    onValueChange = { search = it },
                    placeholder = { Text("Search Sodium, Lithium, Iris, JEI...") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                NeonOutlineButton(
                    text = "Search",
                    icon = Icons.Filled.Search,
                    onClick = { onSearchOnline(search.ifBlank { "optimization" }) }
                )
            }
            Spacer(Modifier.height(8.dp))
        }

        Box(modifier = Modifier.weight(1f)) {
            when (tab) {
                "Online" -> {
                    when {
                        isLoading && onlineMods.isEmpty() -> {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(color = c.accent)
                            }
                        }
                        error != null && onlineMods.isEmpty() -> {
                            EmptyStatePanel(
                                icon = Icons.Filled.Extension,
                                title = "Modrinth unavailable",
                                subtitle = error,
                                actionLabel = "Retry",
                                onAction = { onSearchOnline(search.ifBlank { "optimization" }) }
                            )
                        }
                        else -> {
                            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(onlineMods, key = { it.projectId }) { p ->
                                    NeonCard(contentPadding = PaddingValues(10.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Surface(
                                                shape = RoundedCornerShape(10.dp),
                                                color = c.cardElevated,
                                                border = BorderStroke(1.dp, c.border),
                                                modifier = Modifier.size(44.dp)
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
                                                        Icon(Icons.Filled.Extension, contentDescription = null, tint = c.purple)
                                                    }
                                                }
                                            }
                                            Spacer(Modifier.width(10.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(p.title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                Text(
                                                    "${p.author} • ${formatDownloadsCount(p.downloads)} downloads",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = c.accent
                                                )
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
                                                    Icon(Icons.Filled.Download, contentDescription = "Install mod", tint = Color(0xFF001C07), modifier = Modifier.size(16.dp))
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
                }
                else -> {
                    if (localMods.isEmpty()) {
                        EmptyStatePanel(
                            icon = Icons.Filled.Extension,
                            title = "No mods installed yet",
                            subtitle = "Import a .jar mod from your device or browse Modrinth Online for 4GB RAM optimization mods (Sodium, Lithium, FerriteCore).",
                            actionLabel = "Browse Online",
                            onAction = { tab = "Online" }
                        )
                    } else {
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(localMods, key = { it.absolutePath }) { m ->
                                NeonCard(
                                    borderColor = if (m.conflictWarning != null) c.warn else c.border,
                                    contentPadding = PaddingValues(10.dp)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(
                                            modifier = Modifier
                                                .size(40.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(c.purple.copy(alpha = 0.16f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(Icons.Filled.Extension, contentDescription = null, tint = c.purple)
                                        }
                                        Spacer(Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(m.modName, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text("${m.version} • ${m.loader} • ${formatBytes(m.sizeBytes)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            if (m.conflictWarning != null) {
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    Icon(Icons.Filled.Warning, contentDescription = null, tint = c.warn, modifier = Modifier.size(13.dp))
                                                    Spacer(Modifier.width(4.dp))
                                                    Text(m.conflictWarning, style = MaterialTheme.typography.labelSmall, color = c.warn, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                }
                                            }
                                        }
                                        NeonSwitch(checked = m.enabled, onCheckedChange = { onToggleLocal(m) })
                                        IconButton(onClick = { pendingDelete = m }) {
                                            Icon(Icons.Filled.Delete, contentDescription = "Remove mod", tint = c.danger, modifier = Modifier.size(20.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NeonOutlineButton(
                text = "Import .JAR",
                icon = Icons.Filled.UploadFile,
                onClick = { importLauncher.launch(arrayOf("application/java-archive", "application/octet-stream", "*/*")) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("import_mod_btn")
            )
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = c.accent,
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 48.dp)
                    .clickable {
                        tab = "Online"
                        onSearchOnline("sodium lithium ferritecore")
                    }
            ) {
                Row(
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 12.dp)
                ) {
                    Icon(Icons.Filled.Download, contentDescription = null, tint = Color(0xFF001C07), modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("4GB Boost Mods", style = MaterialTheme.typography.labelLarge, color = Color(0xFF001C07))
                }
            }
        }
        Spacer(Modifier.height(6.dp))
    }

    pendingDelete?.let { mod ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Delete Mod?") },
            text = { Text("Remove '${mod.modName}' (${mod.fileName}) from disk? This cannot be undone.") },
            confirmButton = {
                TextButton(onClick = {
                    onDeleteLocal(mod)
                    pendingDelete = null
                }) { Text("Delete", color = c.danger) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text("Cancel") }
            }
        )
    }
}
