package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.NetworkPing
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Storage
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.ServerEntry
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.NeonCard
import com.example.ui.components.NeonOutlineButton
import com.example.ui.components.ScreenHeader
import com.example.ui.theme.LocalGopalColors
import com.example.ui.theme.MonoFontFamily

@Composable
fun ServerManagerScreen(
    servers: List<ServerEntry>,
    pingingIds: Set<String>,
    onBack: () -> Unit,
    onAddOrUpdate: (String?, String, String) -> Unit,
    onDelete: (ServerEntry) -> Unit,
    onPing: (ServerEntry) -> Unit,
    onPingAll: () -> Unit
) {
    val c = LocalGopalColors.current
    var showEditor by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<ServerEntry?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        ScreenHeader(
            title = "Server Manager",
            subtitle = "Real TCP Server List Ping (SLP 1.7+)",
            onBack = onBack,
            trailing = {
                NeonOutlineButton(
                    text = "Add Server",
                    icon = Icons.Filled.Add,
                    onClick = {
                        editing = null
                        showEditor = true
                    },
                    modifier = Modifier.testTag("add_server_btn")
                )
            }
        )

        // Quick-add real well-known server chips when user wants fast real ping testing
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(
                "Hypixel" to "mc.hypixel.net",
                "DonutSMP" to "donutsmp.net",
                "CubeCraft" to "play.cubecraft.net"
            ).forEach { (n, addr) ->
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = c.cardElevated,
                    border = BorderStroke(1.dp, c.border),
                    onClick = { onAddOrUpdate(null, n, addr) }
                ) {
                    Text(
                        "+ $n",
                        style = MaterialTheme.typography.labelSmall,
                        color = c.accent,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        Box(modifier = Modifier.weight(1f)) {
            if (servers.isEmpty()) {
                EmptyStatePanel(
                    icon = Icons.Filled.Storage,
                    title = "No servers saved",
                    subtitle = "Add any Minecraft Java server IP above to run a live TCP ping for real latency, player count, and MOTD.",
                    actionLabel = "Add Server",
                    onAction = {
                        editing = null
                        showEditor = true
                    }
                )
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(servers, key = { it.id }) { s ->
                        val isPinging = pingingIds.contains(s.id)
                        NeonCard(contentPadding = PaddingValues(10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(42.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(c.accent.copy(alpha = 0.14f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Filled.Storage, contentDescription = null, tint = c.accent)
                                }
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(s.name, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${s.address}:${s.port}", fontFamily = MonoFontFamily, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    if (s.motd.isNotBlank()) {
                                        Text(s.motd, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    if (s.playersOnline != null && s.playersMax != null) {
                                        Text("${s.playersOnline}/${s.playersMax} players • ${s.versionName}", style = MaterialTheme.typography.labelSmall, color = c.accent)
                                    }
                                }
                                if (isPinging) {
                                    CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp, color = c.accent)
                                } else {
                                    val pingColor = when {
                                        s.isOnline == true && (s.latencyMs ?: 999) < 120 -> c.accent
                                        s.isOnline == true -> c.warn
                                        s.isOnline == false -> c.danger
                                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        SignalBars(s.isOnline == true, s.latencyMs, pingColor)
                                        Text(
                                            when {
                                                s.isOnline == true && s.latencyMs != null -> "${s.latencyMs} ms"
                                                s.isOnline == false -> "Offline"
                                                else -> "Unpinged"
                                            },
                                            fontFamily = MonoFontFamily,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = pingColor
                                        )
                                    }
                                }
                                IconButton(onClick = { onPing(s) }) {
                                    Icon(Icons.Filled.Refresh, contentDescription = "Ping server", tint = c.accent, modifier = Modifier.size(20.dp))
                                }
                                IconButton(onClick = {
                                    editing = s
                                    showEditor = true
                                }) {
                                    Icon(Icons.Filled.Edit, contentDescription = "Edit server", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                                }
                                IconButton(onClick = { onDelete(s) }) {
                                    Icon(Icons.Filled.Delete, contentDescription = "Delete server", tint = c.danger, modifier = Modifier.size(18.dp))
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
                text = "Ping All",
                icon = Icons.Filled.NetworkPing,
                onClick = onPingAll,
                modifier = Modifier
                    .weight(1f)
                    .testTag("ping_all_btn")
            )
            NeonOutlineButton(
                text = "Direct Connect",
                icon = Icons.Filled.Add,
                onClick = {
                    editing = null
                    showEditor = true
                },
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(Modifier.height(6.dp))
    }

    if (showEditor) {
        var name by remember { mutableStateOf(editing?.name ?: "") }
        var addr by remember { mutableStateOf(editing?.let { "${it.address}:${it.port}" } ?: "") }
        AlertDialog(
            onDismissRequest = { showEditor = false },
            title = { Text(if (editing == null) "Add Server" else "Edit Server") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Server Name") }, singleLine = true)
                    OutlinedTextField(value = addr, onValueChange = { addr = it }, label = { Text("Address (host or host:port)") }, singleLine = true)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    onAddOrUpdate(editing?.id, name, addr)
                    showEditor = false
                }) { Text("Save & Ping") }
            },
            dismissButton = { TextButton(onClick = { showEditor = false }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun SignalBars(online: Boolean, latencyMs: Int?, tint: Color) {
    val activeBars = when {
        !online || latencyMs == null -> 0
        latencyMs < 75 -> 4
        latencyMs < 150 -> 3
        latencyMs < 300 -> 2
        else -> 1
    }
    Row(
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        listOf(6, 10, 14, 18).forEachIndexed { idx, h ->
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(h.dp)
                    .clip(RoundedCornerShape(1.dp))
                    .background(if (idx < activeBars) tint else tint.copy(alpha = 0.2f))
            )
        }
    }
}
