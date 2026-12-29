package com.example.core

import androidx.compose.runtime.Immutable

enum class ScreenRoute(val label: String) {
    HOME("Home"),
    PLAY("Play"),
    VERSIONS("Versions"),
    MODS("Mods"),
    MODPACKS("Modpacks"),
    RESOURCE_PACKS("Textures"),
    SHADERS("Shaders"),
    WORLDS("Worlds"),
    SERVERS("Servers"),
    PERFORMANCE("Boost"),
    GRAPHICS("Graphics"),
    JAVA("Java"),
    DOWNLOADS("Downloads"),
    CONTROLS("Controls"),
    PVP_STUDIO("PvP"),
    CRASH_DOCTOR("Doctor"),
    SETTINGS("Settings"),
    ABOUT("About")
}

enum class LoaderType(val displayName: String, val modrinthSlug: String) {
    VANILLA("Vanilla", "minecraft"),
    RELEASE("Release", "minecraft"),
    SNAPSHOT("Snapshot", "minecraft"),
    FORGE("Forge", "forge"),
    FABRIC("Fabric", "fabric"),
    NEOFORGE("NeoForge", "neoforge"),
    QUILT("Quilt", "quilt"),
    OPTIFINE("OptiFine", "optifine")
}

enum class PerformancePreset(
    val title: String,
    val badge: String,
    val renderDistance: Int,
    val simulationDistance: Int,
    val maxFps: Int,
    val resolutionScale: Int,
    val graphicsQuality: String,
    val particles: String,
    val mipmaps: String,
    val antiAliasing: String,
    val vsync: Boolean,
    val dynamicResolution: Boolean,
    val batterySaver: Boolean
) {
    LOW_RAM_4GB(
        title = "4GB RAM 100+ FPS",
        badge = "Ultra-Low Memory",
        renderDistance = 8,
        simulationDistance = 6,
        maxFps = 120,
        resolutionScale = 75,
        graphicsQuality = "Fast",
        particles = "Minimal",
        mipmaps = "Off",
        antiAliasing = "Off",
        vsync = false,
        dynamicResolution = true,
        batterySaver = false
    ),
    BATTERY_SAVER(
        title = "Battery Saver",
        badge = "Cool & Quiet",
        renderDistance = 6,
        simulationDistance = 5,
        maxFps = 60,
        resolutionScale = 70,
        graphicsQuality = "Fast",
        particles = "Minimal",
        mipmaps = "Off",
        antiAliasing = "Off",
        vsync = true,
        dynamicResolution = true,
        batterySaver = true
    ),
    BALANCED(
        title = "Balanced",
        badge = "Recommended",
        renderDistance = 12,
        simulationDistance = 8,
        maxFps = 90,
        resolutionScale = 90,
        graphicsQuality = "Fancy",
        particles = "Decreased",
        mipmaps = "2x",
        antiAliasing = "Off",
        vsync = false,
        dynamicResolution = true,
        batterySaver = false
    ),
    HIGH_PERFORMANCE(
        title = "High FPS",
        badge = "Competitive",
        renderDistance = 10,
        simulationDistance = 8,
        maxFps = 144,
        resolutionScale = 85,
        graphicsQuality = "Fast",
        particles = "Decreased",
        mipmaps = "Off",
        antiAliasing = "Off",
        vsync = false,
        dynamicResolution = true,
        batterySaver = false
    ),
    ULTRA(
        title = "Fabulous",
        badge = "6GB+ Devices",
        renderDistance = 16,
        simulationDistance = 12,
        maxFps = 120,
        resolutionScale = 100,
        graphicsQuality = "Fabulous",
        particles = "All",
        mipmaps = "4x",
        antiAliasing = "4x",
        vsync = false,
        dynamicResolution = false,
        batterySaver = false
    )
}

@Immutable
data class VersionEntry(
    val id: String,
    val type: String, // "release", "snapshot", "old_beta", "old_alpha"
    val loader: LoaderType = LoaderType.VANILLA,
    val releaseTime: String,
    val url: String,
    val sha1: String = "",
    val requiredJava: Int = 21,
    val isInstalled: Boolean = false,
    val isIncomplete: Boolean = false,
    val installedSizeBytes: Long = 0L,
    val installedFilesCount: Int = 0,
    val loaderVersion: String = ""
)

@Immutable
data class DownloadArtifact(
    val key: String,
    val relativePath: String,
    val url: String,
    val sha1: String,
    val sizeBytes: Long,
    val stage: String, // "client", "libraries", "natives", "logging", "assets", "loader"
    val isNative: Boolean = false
)

@Immutable
data class MinecraftInstallPlan(
    val versionId: String,
    val baseVersionId: String,
    val loader: LoaderType,
    val loaderVersion: String,
    val mainClass: String,
    val javaMajor: Int,
    val assetIndexId: String,
    val assetIndexUrl: String,
    val assetIndexSha1: String,
    val assetIndexSize: Long,
    val clientArtifact: DownloadArtifact,
    val loggingArtifact: DownloadArtifact?,
    val libraries: List<DownloadArtifact>,
    val natives: List<DownloadArtifact>,
    val loaderLibraries: List<DownloadArtifact>,
    val classpathEntries: List<String>,
    val gameArguments: List<String>,
    val rawVersionJson: String,
    val rawLoaderJson: String? = null
)

@Immutable
data class VersionInstallStatus(
    val versionId: String,
    val isComplete: Boolean,
    val hasClientJar: Boolean,
    val hasAssetIndex: Boolean,
    val verifiedFiles: Int,
    val totalFiles: Int,
    val totalSizeBytes: Long,
    val loader: String,
    val mainClass: String,
    val assetIndexId: String
)

@Immutable
data class ModrinthProject(
    val projectId: String,
    val slug: String,
    val title: String,
    val description: String,
    val author: String,
    val projectType: String,
    val downloads: Long,
    val iconUrl: String?,
    val categories: List<String>,
    val latestVersion: String,
    val supportedVersions: List<String>,
    val isInstalled: Boolean = false
)

@Immutable
data class ModrinthVersionFile(
    val versionId: String,
    val versionNumber: String,
    val fileName: String,
    val downloadUrl: String,
    val sha1: String,
    val sizeBytes: Long,
    val loaders: List<String>,
    val gameVersions: List<String>,
    val requiredDependencies: List<String>
)

@Immutable
data class LocalModItem(
    val id: String,
    val fileName: String,
    val modName: String,
    val version: String,
    val loader: String,
    val enabled: Boolean,
    val sizeBytes: Long,
    val sha1: String,
    val dependencies: List<String> = emptyList(),
    val conflictWarning: String? = null,
    val isDuplicate: Boolean = false,
    val absolutePath: String
)

@Immutable
data class WorldEntry(
    val id: String,
    val name: String,
    val folderName: String,
    val gameMode: String,
    val mcVersion: String,
    val sizeBytes: Long,
    val lastPlayedMs: Long,
    val backupCount: Int = 0,
    val isImported: Boolean = false
)

@Immutable
data class ServerEntry(
    val id: String,
    val name: String,
    val address: String,
    val port: Int = 25565,
    val isOnline: Boolean? = null,
    val latencyMs: Int? = null,
    val playersOnline: Int? = null,
    val playersMax: Int? = null,
    val motd: String = "",
    val versionName: String = "",
    val lastCheckedMs: Long = 0L
)

@Immutable
data class DownloadTaskItem(
    val id: String,
    val title: String,
    val category: String, // full_version, version, mod, modpack, resourcepack, shader, runtime
    val url: String,
    val targetPath: String,
    val expectedSha1: String,
    val totalBytes: Long,
    val downloadedBytes: Long,
    val speedBytesPerSec: Long,
    val status: String, // queued, downloading, paused, completed, failed, cancelled
    val errorMessage: String? = null,
    val createdAtMs: Long = System.currentTimeMillis(),
    val totalFiles: Int = 1,
    val completedFiles: Int = 0,
    val etaSeconds: Long = -1L,
    val stage: String = "",
    val versionId: String = "",
    val loader: String = "VANILLA",
    val loaderVersion: String = ""
)

enum class RuntimeStatusKind(val exactLabel: String) {
    INSTALLED("Runtime installed"),
    VERIFICATION_FAILED("Runtime verification failed"),
    DOWNLOAD_REQUIRED("Runtime download required"),
    ARCHITECTURE_UNSUPPORTED("Architecture unsupported"),
    INSUFFICIENT_STORAGE("Insufficient storage")
}

@Immutable
data class JavaRuntimeInfo(
    val majorVersion: Int,
    val label: String,
    val recommendedFor: String,
    val supportedAbis: List<String>,
    val isCompatible: Boolean,
    val isInstalled: Boolean,
    val installPath: String,
    val statusText: String,
    val statusKind: RuntimeStatusKind = if (isInstalled) RuntimeStatusKind.INSTALLED else RuntimeStatusKind.DOWNLOAD_REQUIRED,
    val targetAbi: String = "",
    val packageVersion: String = "",
    val detectedJavaVersion: String = "",
    val detectedOsArch: String = "",
    val sha256Prefix: String = "",
    val sizeBytes: Long = 0L,
    val hasExecutable: Boolean = false,
    val hasNativeLibs: Boolean = false,
    val hasBundledAsset: Boolean = false,
    val isRecommendedForSelectedMc: Boolean = false,
    val sourceType: String = "",
    val detailNote: String = ""
)

@Immutable
data class RendererOption(
    val id: String,
    val displayName: String,
    val backend: String,
    val description: String,
    val supportsShaders: Boolean,
    val isHardwareSupported: Boolean,
    val compatibilityNote: String
)

@Immutable
data class DeviceTelemetry(
    val totalRamMb: Long = 0L,
    val availableRamMb: Long = 0L,
    val usedRamMb: Long = 0L,
    val appHeapUsedMb: Long = 0L,
    val appHeapMaxMb: Long = 0L,
    val isLowRamDevice: Boolean = false,
    val is4GbClassDevice: Boolean = false,
    val cpuCores: Int = 0,
    val cpuModel: String = "",
    val cpuMaxFreqMhz: Int = 0,
    val primaryAbi: String = "",
    val supportedAbis: List<String> = emptyList(),
    val glEsVersion: String = "",
    val supportsVulkan: Boolean = false,
    val vulkanVersion: String = "",
    val storageTotalGb: Double = 0.0,
    val storageFreeGb: Double = 0.0,
    val refreshRateHz: Int = 60,
    val measuredFps: Int = 0,
    val fpsHistory: List<Int> = emptyList(),
    val thermalStatusLabel: String = "Nominal",
    val isBatterySaverOn: Boolean = false,
    val androidVersionLabel: String = "",
    val deviceModel: String = ""
)

@Immutable
data class GameProfile(
    val id: String,
    val name: String,
    val mcVersion: String,
    val loader: String,
    val javaVersion: Int,
    val gameDirName: String,
    val ramMb: Int,
    val rendererId: String,
    val jvmArgs: String,
    val lastPlayedMs: Long
)

@Immutable
data class TouchControlButton(
    val id: String,
    val label: String,
    val keyCode: String,
    val xFraction: Float,
    val yFraction: Float,
    val scale: Float = 1f
)

@Immutable
data class PreLaunchCheckItem(
    val title: String,
    val detail: String,
    val passed: Boolean,
    val isWarning: Boolean = false
)

@Immutable
data class AuthAccountState(
    val isSignedIn: Boolean = false,
    val playerName: String = "Not Signed In",
    val uuid: String = "",
    val accountType: String = "none", // microsoft | offline
    val userCode: String? = null,
    val verificationUri: String? = null,
    val authStatusMessage: String = "Configure Azure Client ID in Account settings for Microsoft OAuth Device Code sign-in."
)

@Immutable
data class LauncherLogItem(
    val id: Long,
    val timestampMs: Long,
    val level: String, // INFO, WARN, ERROR, CRASH
    val tag: String,
    val message: String
)

@Immutable
data class LauncherSettingsState(
    val darkTheme: Boolean = true,
    val language: String = "English",
    val showFpsOverlay: Boolean = true,
    val enableNotifications: Boolean = true,
    val autoUpdates: Boolean = true,
    val debugMode: Boolean = false,
    val performanceBoosterEnabled: Boolean = true,
    val javaSettingsEnabled: Boolean = true,
    val selectedVersionId: String = "1.21.4",
    val selectedLoader: LoaderType = LoaderType.VANILLA,
    val selectedJavaMajor: Int = 21,
    val ramAllocationMb: Int = 1536,
    val jvmArgs: String = "",
    val selectedRendererId: String = "gl4es",
    val selectedShaderName: String = "None",
    val activePreset: PerformancePreset = PerformancePreset.LOW_RAM_4GB,
    val renderDistance: Int = 8,
    val simulationDistance: Int = 6,
    val maxFramerate: Int = 120,
    val resolutionScale: Int = 75,
    val graphicsQuality: String = "Fast",
    val particles: String = "Minimal",
    val mipmaps: String = "Off",
    val antiAliasing: String = "Off",
    val vsync: Boolean = false,
    val dynamicResolution: Boolean = true,
    val batterySaver: Boolean = false,
    val force64Bit: Boolean = true,
    val enableNativeLibs: Boolean = true,
    val experimentalFlags: Boolean = false,
    val touchButtonSize: Int = 100,
    val touchOpacity: Int = 88,
    val touchLayoutName: String = "Custom",
    val enableKeyboardMouse: Boolean = true,
    val enableGamepad: Boolean = true,
    val azureClientId: String = "",
    val offlinePlayerName: String = "",
    val activeProfileId: String = "default",
    val maxConcurrentDownloads: Int = 4
)
