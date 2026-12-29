package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.WorldEntry
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.NeonCard
import com.example.ui.components.NeonOutlineButton
import com.example.ui.components.ScreenHeader
import com.example.ui.theme.LocalGopalColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun WorldManagerScreen(
    worlds: List<WorldEntry>,
    onBack: () -> Unit,
    onCreateWorld: (String, String) -> Unit,
    onImportWorldZip: (Uri) -> Unit,
    onBackupWorld: (WorldEntry) -> Unit,
    onRenameWorld: (WorldEntry, String) -> Unit,
    onDeleteWorld: (WorldEntry) -> Unit,
    formatBytes: (Long) -> String
) {
    val c = LocalGopalColors.current
    var search by remember { mutableStateOf("") }
    var showCreate by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<WorldEntry?>(null) }
    var deleteTarget by remember { mutableStateOf<WorldEntry?>(null) }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) onImportWorldZip(uri) }

    val filtered = remember(worlds, search) {
        worlds.filter { search.isBlank() || it.name.contains(search, ignoreCase = true) }
    }
    val df = remember { SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        ScreenHeader(
            title = "World Manager",
            subtitle = "${worlds.size} saved world(s) in local saves/",
            onBack = onBack
        )

        OutlinedTextField(
            value = search,
            onValueChange = { search = it },
            placeholder = { Text("Search worlds...") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(Modifier.height(8.dp))

        BoxWeightList(modifier = Modifier.weight(1f)) {
            if (filtered.isEmpty()) {
                EmptyStatePanel(
                    icon = Icons.Filled.Public,
                    title = "No local worlds found",
                    subtitle = "Create a new world directory or import an existing Minecraft Java .zip world backup.",
                    actionLabel = "New World",
                    onAction = { showCreate = true }
                )
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(filtered, key = { it.id }) { w ->
                        NeonCard(contentPadding = PaddingValues(10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Image(
                                    painter = painterResource(
                                        if (w.gameMode == "Creative") R.drawable.shader_preview_art_1798360471252
                                        else R.drawable.hero_voxel_clean_1798360492719
                                    ),
                                    contentDescription = w.name,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(width = 76.dp, height = 52.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(w.name, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        "${w.gameMode} • ${formatBytes(w.sizeBytes)} • ${df.format(Date(w.lastPlayedMs))}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (w.backupCount > 0) {
                                        Text("${w.backupCount} backup(s)", style = MaterialTheme.typography.labelSmall, color = c.accent)
                                    }
                                }
                                IconButton(onClick = { onBackupWorld(w) }) {
                                    Icon(Icons.Filled.Archive, contentDescription = "Backup world", tint = c.accent, modifier = Modifier.size(20.dp))
                                }
                                IconButton(onClick = { renameTarget = w }) {
                                    Icon(Icons.Filled.Edit, contentDescription = "Rename world", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                                }
                                IconButton(onClick = { deleteTarget = w }) {
                                    Icon(Icons.Filled.Delete, contentDescription = "Delete world", tint = c.danger, modifier = Modifier.size(20.dp))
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
                text = "Import ZIP",
                icon = Icons.Filled.UploadFile,
                onClick = { importLauncher.launch(arrayOf("application/zip", "*/*")) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("import_world_btn")
            )
            NeonOutlineButton(
                text = "Backup All",
                icon = Icons.Filled.Archive,
                onClick = { worlds.forEach(onBackupWorld) },
                modifier = Modifier.weight(1f)
            )
            NeonOutlineButton(
                text = "New World",
                icon = Icons.Filled.Add,
                onClick = { showCreate = true },
                modifier = Modifier
                    .weight(1f)
                    .testTag("new_world_btn")
            )
        }
        Spacer(Modifier.height(6.dp))
    }

    if (showCreate) {
        var name by remember { mutableStateOf("") }
        var mode by remember { mutableStateOf("Survival") }
        AlertDialog(
            onDismissRequest = { showCreate = false },
            title = { Text("Create World Profile") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("World Name") }, singleLine = true)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("Survival", "Creative", "Hardcore").forEach { m ->
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (mode == m) c.accent.copy(alpha = 0.2f) else c.cardElevated,
                                border = BorderStroke(1.dp, if (mode == m) c.accent else c.border),
                                onClick = { mode = m }
                            ) {
                                Text(m, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp))
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    onCreateWorld(name, mode)
                    showCreate = false
                }) { Text("Create") }
            },
            dismissButton = { TextButton(onClick = { showCreate = false }) { Text("Cancel") } }
        )
    }

    renameTarget?.let { target ->
        var newName by remember { mutableStateOf(target.name) }
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Rename World") },
            text = { OutlinedTextField(value = newName, onValueChange = { newName = it }, singleLine = true) },
            confirmButton = {
                TextButton(onClick = {
                    onRenameWorld(target, newName)
                    renameTarget = null
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { renameTarget = null }) { Text("Cancel") } }
        )
    }

    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Delete World?") },
            text = { Text("Permanently remove '${target.name}' from disk?") },
            confirmButton = {
                TextButton(onClick = {
                    onDeleteWorld(target)
                    deleteTarget = null
                }) { Text("Delete", color = c.danger) }
            },
            dismissButton = { TextButton(onClick = { deleteTarget = null }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun BoxWeightList(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Column(modifier = modifier) { content() }
}
