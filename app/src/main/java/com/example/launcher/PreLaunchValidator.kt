package com.example.launcher

import com.example.core.AuthAccountState
import com.example.core.DeviceTelemetry
import com.example.core.JavaRuntimeInfo
import com.example.core.LauncherSettingsState
import com.example.core.LocalModItem
import com.example.core.PreLaunchCheckItem
import com.example.graphics.RendererManager
import com.example.performance.PerformanceOptimizer
import com.example.storage.LauncherFiles
import org.json.JSONArray
import org.json.JSONObject

data class LaunchPlan(
    val isReady: Boolean,
    val checks: List<PreLaunchCheckItem>,
    val commandPreview: String
)

object PreLaunchValidator {

    fun buildLaunchPlan(
        settings: LauncherSettingsState,
        telemetry: DeviceTelemetry,
        auth: AuthAccountState,
        runtimes: List<JavaRuntimeInfo>,
        mods: List<LocalModItem>,
        files: LauncherFiles
    ): LaunchPlan {
        val checks = mutableListOf<PreLaunchCheckItem>()

        // 1. RAM headroom check (critical for 4GB RAM phones)
        val safeMax = PerformanceOptimizer.computeSafeMaxRamMb(telemetry.totalRamMb)
        val ramOk = settings.ramAllocationMb <= safeMax
        checks += PreLaunchCheckItem(
            title = "Memory Allocation",
            detail = if (ramOk) {
                "${settings.ramAllocationMb} MB heap safe for ${telemetry.totalRamMb} MB RAM (${safeMax} MB max)."
            } else {
                "${settings.ramAllocationMb} MB exceeds safe ${safeMax} MB cap for this device — lower RAM to prevent crashes."
            },
            passed = ramOk,
            isWarning = !ramOk
        )

        // 2. Storage availability
        val freeBytes = files.getStorageFreeBytes()
        val storageOk = freeBytes >= 512L * 1024L * 1024L
        checks += PreLaunchCheckItem(
            title = "Storage Space",
            detail = "${files.formatBytes(freeBytes)} available in app storage.",
            passed = storageOk
        )

        // 3. Full Minecraft installation verification (NOT just client JAR!)
        val versionJar = files.versionClientJar(settings.selectedVersionId)
        val markerFile = files.versionCompleteMarker(settings.selectedVersionId)
        val markerJson = if (markerFile.exists()) runCatching { JSONObject(markerFile.readText()) }.getOrNull() else null
        val completeFlag = markerJson?.optBoolean("complete", false) == true
        val verifiedFiles = markerJson?.optInt("verifiedFiles", 0) ?: 0
        val totalFiles = markerJson?.optInt("totalFiles", 0) ?: 0
        val totalInstalledBytes = markerJson?.optLong("totalBytes", 0L) ?: 0L
        val assetIndexId = markerJson?.optString("assetIndexId", "") ?: ""
        val mainClass = markerJson?.optString("mainClass", "net.minecraft.client.main.Main")
            ?: "net.minecraft.client.main.Main"
        val hasAssetIndex = assetIndexId.isNotBlank() && files.assetIndexFile(assetIndexId).exists()
        val classpathList = buildList {
            val cpArr = markerJson?.optJSONArray("classpath") ?: JSONArray()
            for (i in 0 until cpArr.length()) {
                add(cpArr.optString(i))
            }
            if (isEmpty()) add("versions/${settings.selectedVersionId}/${settings.selectedVersionId}.jar")
        }
        val versionFullyInstalled = completeFlag && versionJar.exists() && hasAssetIndex && totalFiles > 10

        checks += PreLaunchCheckItem(
            title = "Minecraft ${settings.selectedVersionId} (Full Installation)",
            detail = when {
                versionFullyInstalled ->
                    "Complete: $verifiedFiles/$totalFiles verified files (${files.formatBytes(totalInstalledBytes)}), asset index '$assetIndexId', ${classpathList.size} classpath entries."
                versionJar.exists() ->
                    "INCOMPLETE: Client JAR found (${files.formatBytes(versionJar.length())}), missing libraries/assets. Re-run Install in Version Manager."
                else ->
                    "Not installed. Open Version Manager to download full client, libraries, natives, and assets."
            },
            passed = versionFullyInstalled,
            isWarning = !versionFullyInstalled
        )

        // 4. Java Runtime & Process ABI (never assumes 64-bit CPU means 64-bit process)
        val abiProfile = com.example.runtime.RuntimeArchitecture.detectCurrentDevice()
        val rt = runtimes.firstOrNull { it.majorVersion == settings.selectedJavaMajor }
        val rtReady = rt?.isInstalled == true && rt.isCompatible
        val rtDetail = when {
            rt == null -> "Runtime download required — open Java Runtime Manager."
            rt.detailNote.isNotBlank() -> "${rt.statusText} • ${rt.detailNote}"
            else -> rt.statusText
        }
        checks += PreLaunchCheckItem(
            title = "Java ${settings.selectedJavaMajor} Runtime (${abiProfile.processAbi})",
            detail = rtDetail,
            passed = rtReady,
            isWarning = !rtReady
        )

        // 5. Renderer & Shader check
        val shaderMsg = RendererManager.checkShaderCompatibility(
            settings.selectedRendererId,
            settings.selectedShaderName,
            telemetry
        )
        val rendererSupported = RendererManager.getRenderers(telemetry)
            .firstOrNull { it.id == settings.selectedRendererId }?.isHardwareSupported == true
        checks += PreLaunchCheckItem(
            title = "Renderer & Shader Check",
            detail = shaderMsg,
            passed = rendererSupported,
            isWarning = shaderMsg.startsWith("Warning") || shaderMsg.startsWith("Notice")
        )

        // 6. Mod conflicts
        val conflicts = mods.count { it.enabled && it.conflictWarning != null }
        checks += PreLaunchCheckItem(
            title = "Mod Compatibility",
            detail = if (conflicts == 0) "${mods.count { it.enabled }} active mods, 0 conflicts detected."
            else "$conflicts active mod warning(s) found. Check Mod Manager.",
            passed = conflicts == 0,
            isWarning = conflicts > 0
        )

        // 7. Account check
        checks += PreLaunchCheckItem(
            title = "Player Account",
            detail = if (auth.isSignedIn) "${auth.playerName} (${auth.accountType})"
            else "No account signed in — configure Microsoft OAuth or local profile in Settings.",
            passed = auth.isSignedIn,
            isWarning = !auth.isSignedIn
        )

        val jvm = settings.jvmArgs.ifBlank {
            PerformanceOptimizer.buildOptimizedJvmArgs(
                settings.ramAllocationMb,
                settings.selectedJavaMajor,
                telemetry,
                settings.activePreset,
                settings.experimentalFlags
            )
        }
        val javaHomeDir = files.javaRuntimeDir(settings.selectedJavaMajor, abiProfile.processAbi)
        val nativesPath = files.versionNativesDir(settings.selectedVersionId).absolutePath
        val cpPreview = if (classpathList.size > 4) {
            classpathList.take(3).joinToString(":") + ":...(${classpathList.size - 4} more libs)...:" + classpathList.last()
        } else {
            classpathList.joinToString(":")
        }
        val cmd = buildString {
            append("export JAVA_HOME=${javaHomeDir.absolutePath}\n")
            append("export LD_LIBRARY_PATH=${javaHomeDir.absolutePath}/lib:$nativesPath\n")
            append("export LIBGL_ES=${if (telemetry.glEsVersion.startsWith("3")) "3" else "2"}\n\n")
            append("\$JAVA_HOME/bin/java \\\n")
            append("  ").append(jvm).append(" \\\n")
            append("  -Djava.library.path=$nativesPath \\\n")
            append("  -Dorg.lwjgl.opengl.libname=${settings.selectedRendererId} \\\n")
            append("  -Dminecraft.launcher.brand=GOPAL_GAMES \\\n")
            append("  -cp $cpPreview \\\n")
            append("  $mainClass \\\n")
            append("  --version ${settings.selectedVersionId} \\\n")
            append("  --gameDir ${files.rootDir.absolutePath} \\\n")
            append("  --assetsDir ${files.assetsDir.absolutePath} \\\n")
            append("  --assetIndex ${assetIndexId.ifBlank { settings.selectedVersionId }} \\\n")
            append("  --username ${auth.playerName.ifBlank { "Player" }} \\\n")
            append("  --uuid ${auth.uuid.ifBlank { "00000000-0000-0000-0000-000000000000" }} \\\n")
            append("  --width 1280 --height 720")
        }

        val ready = versionFullyInstalled && rtReady && ramOk && storageOk && rendererSupported
        return LaunchPlan(ready, checks, cmd)
    }
}
