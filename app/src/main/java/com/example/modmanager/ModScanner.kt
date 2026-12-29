package com.example.modmanager

import com.example.core.LocalModItem
import com.example.storage.LauncherFiles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.util.zip.ZipFile

class ModScanner(private val files: LauncherFiles) {

    suspend fun scanInstalledMods(): List<LocalModItem> = withContext(Dispatchers.IO) {
        val dir = files.modsDir
        if (!dir.exists()) return@withContext emptyList()
        val modFiles = dir.listFiles()?.filter {
            it.isFile && (it.name.endsWith(".jar", true) || it.name.endsWith(".jar.disabled", true))
        }?.sortedBy { it.name.lowercase() } ?: emptyList()

        val seenIds = mutableMapOf<String, Int>()
        val raw = modFiles.map { file ->
            val enabled = !file.name.endsWith(".disabled", true)
            val meta = runCatching { inspectJarMetadata(file) }.getOrNull()
            val modId = meta?.id ?: file.name.substringBefore(".jar").lowercase()
            seenIds[modId] = (seenIds[modId] ?: 0) + 1
            val sha1 = runCatching { files.computeSha1(file) }.getOrDefault("")
            LocalModItem(
                id = modId,
                fileName = file.name,
                modName = meta?.name ?: file.name.removeSuffix(".disabled").removeSuffix(".jar"),
                version = meta?.version ?: "Unknown",
                loader = meta?.loader ?: "Unknown",
                enabled = enabled,
                sizeBytes = file.length(),
                sha1 = sha1,
                dependencies = meta?.dependencies ?: emptyList(),
                absolutePath = file.absolutePath
            )
        }

        val installedIdSet = raw.filter { it.enabled }.map { it.id.lowercase() }.toSet()
        raw.map { item ->
            val duplicate = (seenIds[item.id] ?: 0) > 1
            val missingDeps = if (item.enabled) {
                item.dependencies.filterNot { dep ->
                    dep in setOf("fabricloader", "minecraft", "java", "forge", "neoforge") ||
                        installedIdSet.contains(dep.lowercase())
                }
            } else emptyList()
            val warning = when {
                duplicate -> "Duplicate mod ID detected: ${item.id}"
                missingDeps.isNotEmpty() -> "Missing dependency: ${missingDeps.joinToString(", ")}"
                else -> null
            }
            item.copy(isDuplicate = duplicate, conflictWarning = warning)
        }
    }

    suspend fun toggleMod(item: LocalModItem): Boolean = withContext(Dispatchers.IO) {
        val current = File(item.absolutePath)
        if (!current.exists()) return@withContext false
        val target = if (item.enabled) {
            File(current.parentFile, "${current.name}.disabled")
        } else {
            File(current.parentFile, current.name.removeSuffix(".disabled"))
        }
        current.renameTo(target)
    }

    suspend fun deleteMod(item: LocalModItem): Boolean = withContext(Dispatchers.IO) {
        File(item.absolutePath).delete()
    }

    private data class JarMeta(
        val id: String,
        val name: String,
        val version: String,
        val loader: String,
        val dependencies: List<String>
    )

    private fun inspectJarMetadata(file: File): JarMeta? {
        ZipFile(file).use { zip ->
            val fabricEntry = zip.getEntry("fabric.mod.json")
            if (fabricEntry != null) {
                val txt = zip.getInputStream(fabricEntry).bufferedReader().readText()
                val json = JSONObject(txt)
                val dependsObj = json.optJSONObject("depends")
                val deps = dependsObj?.keys()?.asSequence()?.toList() ?: emptyList()
                return JarMeta(
                    id = json.optString("id", file.nameWithoutExtension),
                    name = json.optString("name", json.optString("id", file.nameWithoutExtension)),
                    version = json.optString("version", "1.0"),
                    loader = "Fabric",
                    dependencies = deps
                )
            }
            val quiltEntry = zip.getEntry("quilt.mod.json")
            if (quiltEntry != null) {
                val txt = zip.getInputStream(quiltEntry).bufferedReader().readText()
                val ql = JSONObject(txt).optJSONObject("quilt_loader")
                return JarMeta(
                    id = ql?.optString("id", file.nameWithoutExtension) ?: file.nameWithoutExtension,
                    name = ql?.optJSONObject("metadata")?.optString("name") ?: file.nameWithoutExtension,
                    version = ql?.optString("version", "1.0") ?: "1.0",
                    loader = "Quilt",
                    dependencies = emptyList()
                )
            }
            val forgeEntry = zip.getEntry("META-INF/neoforge.mods.toml") ?: zip.getEntry("META-INF/mods.toml")
            if (forgeEntry != null) {
                val txt = zip.getInputStream(forgeEntry).bufferedReader().readText()
                val id = Regex("modId\\s*=\\s*\"([^\"]+)\"").find(txt)?.groupValues?.getOrNull(1)
                    ?: file.nameWithoutExtension
                val name = Regex("displayName\\s*=\\s*\"([^\"]+)\"").find(txt)?.groupValues?.getOrNull(1) ?: id
                val version = Regex("version\\s*=\\s*\"([^\"]+)\"").find(txt)?.groupValues?.getOrNull(1) ?: "1.0"
                val loader = if (forgeEntry.name.contains("neoforge")) "NeoForge" else "Forge"
                return JarMeta(id, name, version, loader, emptyList())
            }
        }
        return null
    }
}
