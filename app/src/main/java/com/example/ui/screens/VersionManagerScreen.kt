package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Grass
import androidx.compose.material.icons.filled.Refresh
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.GameProfile
import com.example.core.LauncherSettingsState
import com.example.core.LoaderType
import com.example.core.ScreenRoute
import com.example.core.VersionEntry
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.NeonCard
import com.example.ui.components.NeonOutlineButton
import com.example.ui.components.ScreenHeader
import com.example.ui.theme.LocalGopalColors

@Composable
fun VersionManagerScreen(
    settings: LauncherSettingsState,
    versions: List<VersionEntry>,
    profiles: List<GameProfile>,
    loaderVersions: List<String>,
    isLoading: Boolean,
    error: String?,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onFilterLoader: (LoaderType) -> Unit,
    onInstallVersion: (VersionEntry, LoaderType, String) -> Unit,
    onSelectVersion: (String, LoaderType) -> Unit,
    onRemoveVersion: (VersionEntry) -> Unit,
    onCreateProfile: (String, String, LoaderType) -> Unit,
    onDeleteProfile: (String) -> Unit,
    onNavigate: (ScreenRoute) -> Unit,
    formatBytes: (Long) -> String
) {
    val c = LocalGopalColors.current
    var activeTab by remember { mutableStateOf("All") }
    var search by remember { mutableStateOf("") }
    var showNewProfileDialog by remember { mutableStateOf(false) }

    val selectedLoaderForInstall = when (activeTab) {
        "Fabric" -> LoaderType.FABRIC
        "Quilt" -> LoaderType.QUILT
        "Forge" -> LoaderType.FORGE
        "NeoForge" -> LoaderType.NEOFORGE
        else -> LoaderType.VANILLA
    }

    val tabs = listOf("All", "Release", "Snapshot", "Fabric", "Quilt", "Forge", "NeoForge")
    val filtered = remember(versions, activeTab, search) {
        versions.filter { v ->
            val matchTab = when (activeTab) {
                "Release", "Fabric", "Quilt", "Forge", "NeoForge" -> v.type == "release"
                "Snapshot" -> v.type == "snapshot"
                else -> true
            }
            val matchSearch = search.isBlank() || v.id.contains(search, ignoreCase = true)
            matchTab && matchSearch
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        ScreenHeader(
            title = "Version Manager",
            subtitle = "Full Mojang Manifest (${versions.size} versions) • Client + Libs + Natives + Assets",
            onBack = onBack,
            trailing = {
                Row {
                    IconButton(onClick = { showNewProfileDialog = true }, modifier = Modifier.testTag("add_profile_btn")) {
                        Icon(Icons.Filled.Add, contentDescription = "Create game profile", tint = c.accent)
                    }
                    IconButton(onClick = onRefresh, modifier = Modifier.testTag("refresh_versions_btn")) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Refresh Mojang manifest", tint = c.accent)
                    }
                }
            }
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            tabs.forEach { tab ->
                val selected = activeTab == tab
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (selected) c.accent else c.cardElevated,
                    border = BorderStroke(1.dp, if (selected) c.accent else c.border),
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .clickable {
                            activeTab = tab
                            when (tab) {
                                "Fabric" -> onFilterLoader(LoaderType.FABRIC)
                                "Quilt" -> onFilterLoader(LoaderType.QUILT)
                                "Forge" -> onFilterLoader(LoaderType.FORGE)
                                "NeoForge" -> onFilterLoader(LoaderType.NEOFORGE)
                            }
                        }
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 14.dp)) {
                        Text(
                            tab,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (selected) Color(0xFF001C07) else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(6.dp))

        // Quick-jump chips for major versions requested in testing
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf("1.21.4", "1.20.1", "1.16.5", "1.12.2", "1.8.9").forEach { ver ->
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = c.cardBg,
                    border = BorderStroke(1.dp, c.border.copy(alpha = 0.7f)),
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .clickable { search = if (search == ver) "" else ver }
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 10.dp)) {
                        Text(ver, style = MaterialTheme.typography.labelSmall, color = c.accent)
                    }
                }
            }
        }

        Spacer(Modifier.height(6.dp))

        OutlinedTextField(
            value = search,
            onValueChange = { search = it },
            placeholder = { Text("Search version (e.g. 1.21.4, 1.20.1, 1.16.5, 1.12.2, 1.8.9)...") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        if (activeTab in listOf("Fabric", "Quilt", "Forge", "NeoForge") && loaderVersions.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            NeonCard(contentPadding = PaddingValues(10.dp)) {
                Text(
                    "$activeTab Official Loaders: ${loaderVersions.take(4).joinToString(" • ")}",
                    style = MaterialTheme.typography.labelSmall,
                    color = c.accent
                )
            }
        }

        if (profiles.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                profiles.forEach { p ->
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (settings.activeProfileId == p.id) c.accent.copy(alpha = 0.16f) else c.cardBg,
                        border = BorderStroke(1.dp, if (settings.activeProfileId == p.id) c.accent else c.border),
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .clickable { onSelectVersion(p.mcVersion, LoaderType.VANILLA) }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("${p.name} (${p.mcVersion})", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface)
                            IconButton(onClick = { onDeleteProfile(p.id) }) {
                                Icon(Icons.Filled.Delete, contentDescription = "Delete profile", tint = c.danger, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        when {
            isLoading && versions.isEmpty() -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = c.accent)
                        Spacer(Modifier.height(8.dp))
                        Text("Fetching full Mojang version manifest...", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            error != null && versions.isEmpty() -> {
                EmptyStatePanel(
                    icon = Icons.Filled.Refresh,
                    title = "Could not reach Mojang API",
                    subtitle = error,
                    actionLabel = "Retry",
                    onAction = onRefresh
                )
            }
            else -> {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 16.dp)
                ) {
                    items(filtered, key = { it.id }) { v ->
                        val isSelected = settings.selectedVersionId == v.id
                        NeonCard(
                            borderColor = when {
                                v.isIncomplete -> c.warn
                                isSelected -> c.accent
                                else -> c.border
                            },
                            contentPadding = PaddingValues(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (v.isIncomplete) c.warn.copy(alpha = 0.14f) else c.accent.copy(alpha = 0.14f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        if (v.isIncomplete) Icons.Filled.Warning else Icons.Filled.Grass,
                                        contentDescription = null,
                                        tint = if (v.isIncomplete) c.warn else c.accent,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(v.id, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                                        Spacer(Modifier.width(6.dp))
                                        Surface(
                                            shape = RoundedCornerShape(4.dp),
                                            color = if (v.type == "release") c.accent.copy(alpha = 0.18f) else c.warn.copy(alpha = 0.18f)
                                        ) {
                                            Text(
                                                if (v.type == "release") "Release" else "Snapshot",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (v.type == "release") c.accent else c.warn,
                                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                            )
                                        }
                                        if (v.isIncomplete) {
                                            Spacer(Modifier.width(4.dp))
                                            Surface(shape = RoundedCornerShape(4.dp), color = c.warn.copy(alpha = 0.22f)) {
                                                Text(
                                                    "Incomplete",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = c.warn,
                                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                    }
                                    Text(
                                        buildString {
                                            append("Java ${v.requiredJava} • ${v.releaseTime}")
                                            if (v.isInstalled) {
                                                append(" • Complete (${v.installedFilesCount} files, ${formatBytes(v.installedSizeBytes)})")
                                            } else if (v.isIncomplete) {
                                                append(" • Missing libs/assets — tap Repair")
                                            }
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (v.isIncomplete) c.warn else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (v.isInstalled) {
                                    IconButton(onClick = { onRemoveVersion(v) }) {
                                        Icon(Icons.Filled.Delete, contentDescription = "Remove version", tint = c.danger, modifier = Modifier.size(20.dp))
                                    }
                                    NeonOutlineButton(
                                        text = if (isSelected) "Active" else "Use",
                                        icon = Icons.Filled.Check,
                                        onClick = { onSelectVersion(v.id, selectedLoaderForInstall) }
                                    )
                                } else {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = if (v.isIncomplete) c.warn else c.accent,
                                        modifier = Modifier
                                            .defaultMinSize(minHeight = 48.dp)
                                            .clickable {
                                                val chosenLoaderVer = loaderVersions.firstOrNull().orEmpty()
                                                onInstallVersion(v, selectedLoaderForInstall, chosenLoaderVer)
                                                onNavigate(ScreenRoute.DOWNLOADS)
                                            }
                                            .testTag("install_version_${v.id}")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 14.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(Icons.Filled.Download, contentDescription = null, tint = Color(0xFF001C07), modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text(
                                                text = if (v.isIncomplete) "Repair"
                                                else if (selectedLoaderForInstall != LoaderType.VANILLA) "+${selectedLoaderForInstall.displayName}"
                                                else "Install Full",
                                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                                color = Color(0xFF001C07)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showNewProfileDialog) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showNewProfileDialog = false },
            title = { Text("New Game Profile") },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Profile Name") },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onCreateProfile(name, settings.selectedVersionId, settings.selectedLoader)
                    showNewProfileDialog = false
                }) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showNewProfileDialog = false }) { Text("Cancel") }
            }
        )
    }
}
