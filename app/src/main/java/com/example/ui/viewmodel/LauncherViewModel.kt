package com.example.ui.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.AppContainer
import com.example.core.AuthAccountState
import com.example.core.DeviceTelemetry
import com.example.core.DownloadTaskItem
import com.example.core.GameProfile
import com.example.core.JavaRuntimeInfo
import com.example.core.LauncherLogItem
import com.example.core.LauncherSettingsState
import com.example.core.LoaderType
import com.example.core.LocalModItem
import com.example.core.ModrinthProject
import com.example.core.PerformancePreset
import com.example.core.RendererOption
import com.example.core.ScreenRoute
import com.example.core.ServerEntry
import com.example.core.TouchControlButton
import com.example.core.VersionEntry
import com.example.core.WorldEntry
import com.example.graphics.RendererManager
import com.example.launcher.LaunchPlan
import com.example.launcher.PreLaunchValidator
import com.example.launcher.ServerPingClient
import com.example.performance.PerformanceOptimizer
import com.example.storage.GameProfileEntity
import com.example.storage.LauncherLogEntity
import com.example.storage.ServerEntity
import com.example.storage.WorldEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.File
import java.util.UUID

data class LauncherToast(
    val message: String,
    val isError: Boolean = false
)

class LauncherViewModel(application: Application) : AndroidViewModel(application) {

    private val _toast = MutableStateFlow<LauncherToast?>(null)
    val toast: StateFlow<LauncherToast?> = _toast.asStateFlow()

    val container: AppContainer = AppContainer(
        context = application,
        getMaxConcurrency = { settings.value.maxConcurrentDownloads },
        onLog = { level, tag, message -> log(level, tag, message) },
        onDownloadComplete = { category, _ ->
            when (category) {
                "version", "full_version" -> refreshInstalledVersions()
                "mod" -> refreshLocalMods()
                "modpack" -> refreshLocalPacks()
                "resourcepack" -> refreshLocalPacks()
                "shader" -> refreshLocalPacks()
            }
            refreshCacheSize()
        },
        onVersionInstalled = { versionId ->
            refreshInstalledVersions()
            showToast("Installed complete Minecraft $versionId!")
        }
    )

    private val _currentRoute = MutableStateFlow(ScreenRoute.HOME)
    val currentRoute: StateFlow<ScreenRoute> = _currentRoute.asStateFlow()

    private val routeBackStack = mutableListOf<ScreenRoute>()

    private val _isFullscreen = MutableStateFlow(false)
    val isFullscreen: StateFlow<Boolean> = _isFullscreen.asStateFlow()

    private val _isGameSurfaceOpen = MutableStateFlow(false)
    val isGameSurfaceOpen: StateFlow<Boolean> = _isGameSurfaceOpen.asStateFlow()

    private val _versions = MutableStateFlow<List<VersionEntry>>(emptyList())
    val versions: StateFlow<List<VersionEntry>> = _versions.asStateFlow()

    private val _versionsLoading = MutableStateFlow(false)
    val versionsLoading: StateFlow<Boolean> = _versionsLoading.asStateFlow()

    private val _versionsError = MutableStateFlow<String?>(null)
    val versionsError: StateFlow<String?> = _versionsError.asStateFlow()

    private val _loaderVersions = MutableStateFlow<List<String>>(emptyList())
    val loaderVersions: StateFlow<List<String>> = _loaderVersions.asStateFlow()

    private val _onlineMods = MutableStateFlow<List<ModrinthProject>>(emptyList())
    val onlineMods: StateFlow<List<ModrinthProject>> = _onlineMods.asStateFlow()

    private val _onlineModpacks = MutableStateFlow<List<ModrinthProject>>(emptyList())
    val onlineModpacks: StateFlow<List<ModrinthProject>> = _onlineModpacks.asStateFlow()

    private val _onlineResourcePacks = MutableStateFlow<List<ModrinthProject>>(emptyList())
    val onlineResourcePacks: StateFlow<List<ModrinthProject>> = _onlineResourcePacks.asStateFlow()

    private val _onlineShaders = MutableStateFlow<List<ModrinthProject>>(emptyList())
    val onlineShaders: StateFlow<List<ModrinthProject>> = _onlineShaders.asStateFlow()

    private val _modrinthLoading = MutableStateFlow(false)
    val modrinthLoading: StateFlow<Boolean> = _modrinthLoading.asStateFlow()

    private val _modrinthError = MutableStateFlow<String?>(null)
    val modrinthError: StateFlow<String?> = _modrinthError.asStateFlow()

    private val _localMods = MutableStateFlow<List<LocalModItem>>(emptyList())
    val localMods: StateFlow<List<LocalModItem>> = _localMods.asStateFlow()

    private val _localModpacks = MutableStateFlow<List<File>>(emptyList())
    val localModpacks: StateFlow<List<File>> = _localModpacks.asStateFlow()

    private val _localResourcePacks = MutableStateFlow<List<File>>(emptyList())
    val localResourcePacks: StateFlow<List<File>> = _localResourcePacks.asStateFlow()

    private val _localShaders = MutableStateFlow<List<File>>(emptyList())
    val localShaders: StateFlow<List<File>> = _localShaders.asStateFlow()

    private val _cacheSizeBytes = MutableStateFlow(0L)
    val cacheSizeBytes: StateFlow<Long> = _cacheSizeBytes.asStateFlow()

    private val _touchButtons = MutableStateFlow(defaultTouchLayout())
    val touchButtons: StateFlow<List<TouchControlButton>> = _touchButtons.asStateFlow()

    private val _pingingServerIds = MutableStateFlow<Set<String>>(emptySet())
    val pingingServerIds: StateFlow<Set<String>> = _pingingServerIds.asStateFlow()

    private val _authRuntimeState = MutableStateFlow<AuthAccountState?>(null)
    private val _runtimeRefreshTick = MutableStateFlow(0)
    private val _runtimeProgress = MutableStateFlow<Float?>(null)
    val runtimeProgress: StateFlow<Float?> = _runtimeProgress.asStateFlow()
    private val _runtimeProgressText = MutableStateFlow("")
    val runtimeProgressText: StateFlow<String> = _runtimeProgressText.asStateFlow()
    private val _runtimeStorageBytes = MutableStateFlow(0L)
    val runtimeStorageBytes: StateFlow<Long> = _runtimeStorageBytes.asStateFlow()
    private val _discoveredRuntimeAssets = MutableStateFlow<List<com.example.runtime.RemoteRuntimeAsset>>(emptyList())
    val discoveredRuntimeAssets: StateFlow<List<com.example.runtime.RemoteRuntimeAsset>> = _discoveredRuntimeAssets.asStateFlow()
    private val _runtimeDiscoveryLoading = MutableStateFlow(false)
    val runtimeDiscoveryLoading: StateFlow<Boolean> = _runtimeDiscoveryLoading.asStateFlow()
    private val _runtimeDiscoveryError = MutableStateFlow<String?>(null)
    val runtimeDiscoveryError: StateFlow<String?> = _runtimeDiscoveryError.asStateFlow()
    private val _runtimeDownloadedBytes = MutableStateFlow(0L)
    val runtimeDownloadedBytes: StateFlow<Long> = _runtimeDownloadedBytes.asStateFlow()
    private val _runtimeTotalBytes = MutableStateFlow(0L)
    val runtimeTotalBytes: StateFlow<Long> = _runtimeTotalBytes.asStateFlow()
    private val _runtimeSpeedBps = MutableStateFlow(0L)
    val runtimeSpeedBps: StateFlow<Long> = _runtimeSpeedBps.asStateFlow()
    private val _runtimeEtaSec = MutableStateFlow(-1L)
    val runtimeEtaSec: StateFlow<Long> = _runtimeEtaSec.asStateFlow()
    private val _isRuntimeDownloading = MutableStateFlow(false)
    val isRuntimeDownloading: StateFlow<Boolean> = _isRuntimeDownloading.asStateFlow()
    private var activeRuntimeJob: kotlinx.coroutines.Job? = null
    val abiProfile = com.example.runtime.RuntimeArchitecture.detectCurrentDevice()

    val telemetry: StateFlow<DeviceTelemetry> = container.telemetryMonitor.telemetry

    val settings: StateFlow<LauncherSettingsState> = container.preferences.settingsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, LauncherSettingsState())

    val authState: StateFlow<AuthAccountState> = combine(
        container.preferences.authFlow,
        _authRuntimeState
    ) { persisted, transient ->
        transient ?: persisted
    }.stateIn(viewModelScope, SharingStarted.Eagerly, AuthAccountState())

    val profiles: StateFlow<List<GameProfile>> = container.dao.observeProfiles()
        .map { list ->
            list.map {
                GameProfile(
                    it.id, it.name, it.mcVersion, it.loader, it.javaVersion,
                    it.gameDirName, it.ramMb, it.rendererId, it.jvmArgs, it.lastPlayedMs
                )
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val worlds: StateFlow<List<WorldEntry>> = container.dao.observeWorlds()
        .map { list ->
            list.map {
                WorldEntry(
                    it.id, it.name, it.folderName, it.gameMode, it.mcVersion,
                    it.sizeBytes, it.lastPlayedMs, it.backupCount, it.isImported
                )
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val servers: StateFlow<List<ServerEntry>> = container.dao.observeServers()
        .map { list ->
            list.map {
                ServerEntry(
                    id = it.id,
                    name = it.name,
                    address = it.address,
                    port = it.port,
                    isOnline = it.lastOnline,
                    latencyMs = it.lastLatencyMs,
                    playersOnline = it.lastPlayersOnline,
                    playersMax = it.lastPlayersMax,
                    motd = it.lastMotd,
                    versionName = it.lastVersionName,
                    lastCheckedMs = it.lastCheckedMs
                )
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val downloads: StateFlow<List<DownloadTaskItem>> = container.dao.observeDownloads()
        .map { list ->
            list.map {
                DownloadTaskItem(
                    id = it.id,
                    title = it.title,
                    category = it.category,
                    url = it.url,
                    targetPath = it.targetPath,
                    expectedSha1 = it.expectedSha1,
                    totalBytes = it.totalBytes,
                    downloadedBytes = it.downloadedBytes,
                    speedBytesPerSec = it.speedBytesPerSec,
                    status = it.status,
                    errorMessage = it.errorMessage,
                    createdAtMs = it.createdAtMs,
                    totalFiles = it.totalFiles,
                    completedFiles = it.completedFiles,
                    etaSeconds = it.etaSeconds,
                    stage = it.stage,
                    versionId = it.versionId,
                    loader = it.loader,
                    loaderVersion = it.loaderVersion
                )
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val logs: StateFlow<List<LauncherLogItem>> = container.dao.observeLogs()
        .map { list -> list.map { LauncherLogItem(it.id, it.timestampMs, it.level, it.tag, it.message) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val javaRuntimes: StateFlow<List<JavaRuntimeInfo>> = combine(
        telemetry,
        settings,
        _runtimeRefreshTick
    ) { t, s, _ ->
        container.javaRuntimeManager.getAvailableRuntimes(t, s.selectedVersionId)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val renderers: StateFlow<List<RendererOption>> = telemetry
        .map { RendererManager.getRenderers(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val launchPlan: StateFlow<LaunchPlan> = combine(
        settings, telemetry, authState, javaRuntimes, localMods
    ) { s, t, a, r, m ->
        PreLaunchValidator.buildLaunchPlan(s, t, a, r, m, container.files)
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        PreLaunchValidator.buildLaunchPlan(
            LauncherSettingsState(), DeviceTelemetry(), AuthAccountState(),
            emptyList(), emptyList(), container.files
        )
    )

    init {
        container.telemetryMonitor.start()
        container.downloadEngine.recoverInterruptedDownloads()
        unpackBundledRuntimes()
        fetchGitHubRuntimeReleases()
        refreshLocalMods()
        refreshLocalPacks()
        refreshCacheSize()
        fetchOfficialVersions()
        searchModrinth("optimization", "mod", "fabric")
        searchModrinth("optimization", "modpack", null)
        searchModrinth("faithful", "resourcepack", null)
        searchModrinth("complementary", "shader", null)
        log("INFO", "Launcher", "GOPAL GAME'S initialized (${container.telemetryMonitor.telemetry.value.deviceModel})")
    }

    private fun unpackBundledRuntimes() {
        viewModelScope.launch {
            val migrated = runCatching { container.javaRuntimeManager.migrateLegacyRuntimesIfPresent() }
                .getOrDefault(emptyList())
            if (migrated.isNotEmpty()) {
                log("INFO", "JRE", "Migrated legacy runtimes to filesDir/java-runtimes/: ${migrated.joinToString { "Java $it" }}")
            }
            runCatching { container.javaRuntimeManager.unpackBundledRuntimesIfPresent(abiProfile) }
                .onSuccess { unpacked ->
                    if (unpacked.isNotEmpty()) {
                        log("INFO", "JRE", "Auto-unpacked bundled runtimes: ${unpacked.joinToString { "Java $it" }}")
                    }
                }
                .onFailure { e ->
                    log("ERROR", "JRE", "Bundled JRE unpack failed: ${e.message}")
                }
            _runtimeStorageBytes.value = container.javaRuntimeManager.getTotalRuntimeStorageBytes()
            _runtimeRefreshTick.update { it + 1 }
        }
    }

    fun rescanJreRuntimes() {
        viewModelScope.launch {
            _runtimeProgress.value = 0.25f
            _runtimeProgressText.value = "Verifying persistent runtimes..."
            val unpacked = runCatching { container.javaRuntimeManager.unpackBundledRuntimesIfPresent(abiProfile) }
                .getOrDefault(emptyList())
            _runtimeStorageBytes.value = container.javaRuntimeManager.getTotalRuntimeStorageBytes()
            _runtimeRefreshTick.update { it + 1 }
            val ready = container.javaRuntimeManager.getAvailableRuntimes(telemetry.value, settings.value.selectedVersionId)
                .filter { it.isInstalled }
            _runtimeProgress.value = null
            _runtimeProgressText.value = ""
            val msg = when {
                unpacked.isNotEmpty() -> "Runtime installed: ${unpacked.joinToString { "Java $it" }}"
                ready.isNotEmpty() -> "Runtime installed (${ready.size}): ${ready.joinToString { "Java ${it.majorVersion}" }}"
                else -> "Runtime download required — import an Android OpenJDK .ZIP bundle."
            }
            showToast(msg)
        }
    }

    fun repairJreRuntime(major: Int) {
        viewModelScope.launch {
            _runtimeProgress.value = 0.3f
            _runtimeProgressText.value = "Repairing Java $major runtime..."
            val res = container.javaRuntimeManager.repairRuntime(major, abiProfile)
            _runtimeStorageBytes.value = container.javaRuntimeManager.getTotalRuntimeStorageBytes()
            _runtimeRefreshTick.update { it + 1 }
            _runtimeProgress.value = null
            _runtimeProgressText.value = ""
            if (res.isValid) {
                log("INFO", "JRE", "Repaired & verified Java $major (${res.detectedOsArch})")
                showToast("Runtime installed (Java $major verified)")
            } else {
                log("WARN", "JRE", "Repair Java $major: ${res.message}")
                showToast("${res.statusKind.exactLabel}: ${res.message}", isError = true)
            }
        }
    }

    fun importJreZip(uri: Uri, targetMajor: Int, expectedSha256: String? = null) {
        viewModelScope.launch {
            _runtimeProgress.value = 0.05f
            _runtimeProgressText.value = "Preparing Java $targetMajor import..."
            container.javaRuntimeManager.importJreZip(
                uri = uri,
                targetMajor = targetMajor,
                expectedSha256 = expectedSha256,
                abiProfile = abiProfile,
                onProgress = { p, msg ->
                    _runtimeProgress.value = p
                    _runtimeProgressText.value = msg
                }
            ).onSuccess { res ->
                _runtimeStorageBytes.value = container.javaRuntimeManager.getTotalRuntimeStorageBytes()
                _runtimeRefreshTick.update { it + 1 }
                _runtimeProgress.value = null
                _runtimeProgressText.value = ""
                updateSettings { it.copy(selectedJavaMajor = res.majorVersion) }
                val msg = "Runtime installed: Java ${res.majorVersion} (${res.detectedArch} • ${container.files.formatBytes(res.totalSizeBytes)})"
                log("INFO", "JRE", "$msg SHA-256=${res.archiveSha256.take(12)}")
                showToast(msg)
            }.onFailure { e ->
                _runtimeProgress.value = null
                _runtimeProgressText.value = ""
                val err = "Runtime verification failed: ${e.message}"
                log("ERROR", "JRE", err)
                showToast(err, isError = true)
            }
        }
    }

    fun deleteJreRuntime(major: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            val removed = container.javaRuntimeManager.deleteRuntime(major, abiProfile.processAbi)
            _runtimeStorageBytes.value = container.javaRuntimeManager.getTotalRuntimeStorageBytes()
            _runtimeRefreshTick.update { it + 1 }
            if (removed) {
                log("INFO", "JRE", "Removed Java $major runtime (game worlds preserved)")
                showToast("Removed Java $major runtime")
            } else {
                showToast("Java $major runtime is not installed locally")
            }
        }
    }

    fun fetchGitHubRuntimeReleases() {
        viewModelScope.launch {
            _runtimeDiscoveryLoading.value = true
            _runtimeDiscoveryError.value = null
            container.gitHubRuntimeClient.fetchAvailableReleases(abiProfile.processAbi)
                .onSuccess { assets ->
                    _discoveredRuntimeAssets.value = assets
                    if (assets.isEmpty()) {
                        val msg = "No compatible ${abiProfile.processAbi} Android runtime assets found in ${com.example.runtime.GitHubRuntimeClient.REPO_SLUG} releases."
                        _runtimeDiscoveryError.value = msg
                        log("WARN", "JRE-GH", msg)
                    } else {
                        log("INFO", "JRE-GH", "Discovered ${assets.size} runtime asset(s) for ${abiProfile.processAbi}: ${assets.joinToString { "Java ${it.javaMajor} (${it.releaseTag})" }}")
                    }
                }
                .onFailure { e ->
                    val err = e.message ?: "Failed to query GitHub Releases API."
                    _runtimeDiscoveryError.value = err
                    log("ERROR", "JRE-GH", err)
                }
            _runtimeDiscoveryLoading.value = false
        }
    }

    fun cancelRuntimeDownload() {
        container.gitHubRuntimeClient.cancelActiveDownload()
        activeRuntimeJob?.cancel()
        activeRuntimeJob = null
        _isRuntimeDownloading.value = false
        _runtimeProgress.value = null
        _runtimeProgressText.value = ""
        _runtimeDownloadedBytes.value = 0L
        _runtimeTotalBytes.value = 0L
        _runtimeSpeedBps.value = 0L
        _runtimeEtaSec.value = -1L
        showToast("Runtime download cancelled.")
    }

    fun runAutomaticJavaSetup() {
        if (_isRuntimeDownloading.value) {
            showToast("Runtime setup is already running.")
            return
        }
        activeRuntimeJob = viewModelScope.launch {
            _isRuntimeDownloading.value = true
            _runtimeDiscoveryError.value = null
            _runtimeProgress.value = 0.04f
            _runtimeProgressText.value = "Connecting to AngelAuraMC/angelauramc-openjdk-build Releases API..."

            val fetchResult = container.gitHubRuntimeClient.fetchAvailableReleases(abiProfile.processAbi)
            val assets = fetchResult.getOrElse { e ->
                val err = e.message ?: "Unable to fetch GitHub Releases."
                _runtimeDiscoveryError.value = err
                resetRuntimeProgress()
                showToast(err, isError = true)
                return@launch
            }
            _discoveredRuntimeAssets.value = assets

            if (assets.isEmpty()) {
                val msg = "No compatible ${abiProfile.processAbi} runtime packages published in AngelAuraMC/angelauramc-openjdk-build/releases."
                _runtimeDiscoveryError.value = msg
                resetRuntimeProgress()
                showToast(msg, isError = true)
                return@launch
            }

            // Prioritize the required Java major for the currently selected Minecraft version first
            val neededMajor = container.javaRuntimeManager.requiredJavaForMinecraft(settings.value.selectedVersionId)
            val missingAssets = assets
                .filter { !container.javaRuntimeManager.isRuntimeAlreadyValid(it.javaMajor, abiProfile) }
                .sortedBy { if (it.javaMajor == neededMajor) 0 else 1 }

            if (missingAssets.isEmpty()) {
                resetRuntimeProgress()
                val msg = "All compatible runtimes are already installed & verified!"
                log("INFO", "JRE-AUTO", msg)
                showToast(msg)
                return@launch
            }

            var installedCount = 0
            val errors = mutableListOf<String>()
            for ((idx, asset) in missingAssets.withIndex()) {
                val stepLabel = "(${idx + 1}/${missingAssets.size}) Java ${asset.javaMajor}"
                val ok = downloadAndInstallSingleAsset(asset, stepLabel)
                if (ok) installedCount++ else errors += "Java ${asset.javaMajor}"
            }

            _runtimeStorageBytes.value = container.javaRuntimeManager.getTotalRuntimeStorageBytes()
            _runtimeRefreshTick.update { it + 1 }
            resetRuntimeProgress()

            if (container.javaRuntimeManager.isRuntimeAlreadyValid(neededMajor, abiProfile)) {
                updateSettings { it.copy(selectedJavaMajor = neededMajor) }
            }

            if (errors.isEmpty()) {
                val msg = "Automatic Java Setup complete: installed $installedCount runtime(s)!"
                log("INFO", "JRE-AUTO", msg)
                showToast(msg)
            } else {
                val msg = "Installed $installedCount/${missingAssets.size}; failed: ${errors.joinToString(", ")}"
                _runtimeDiscoveryError.value = msg
                log("ERROR", "JRE-AUTO", msg)
                showToast(msg, isError = true)
            }
        }
    }

    fun installRemoteRuntime(asset: com.example.runtime.RemoteRuntimeAsset) {
        if (_isRuntimeDownloading.value) {
            showToast("Another runtime download is in progress.")
            return
        }
        if (container.javaRuntimeManager.isRuntimeAlreadyValid(asset.javaMajor, abiProfile)) {
            updateSettings { it.copy(selectedJavaMajor = asset.javaMajor) }
            showToast("Runtime installed (Java ${asset.javaMajor} already verified — reused!)")
            return
        }
        activeRuntimeJob = viewModelScope.launch {
            _isRuntimeDownloading.value = true
            val ok = downloadAndInstallSingleAsset(asset, "Java ${asset.javaMajor}")
            _runtimeStorageBytes.value = container.javaRuntimeManager.getTotalRuntimeStorageBytes()
            _runtimeRefreshTick.update { it + 1 }
            resetRuntimeProgress()
            if (ok) {
                updateSettings { it.copy(selectedJavaMajor = asset.javaMajor) }
                showToast("Runtime installed: Java ${asset.javaMajor} (${asset.androidAbi})")
            }
        }
    }

    fun installAllCompatibleRuntimes() {
        runAutomaticJavaSetup()
    }

    private suspend fun downloadAndInstallSingleAsset(
        asset: com.example.runtime.RemoteRuntimeAsset,
        label: String
    ): Boolean {
        val requiredSpace = (asset.sizeBytes * 2L).coerceAtLeast(64L * 1024L * 1024L)
        if (container.files.getStorageFreeBytes() < requiredSpace) {
            val err = "Insufficient storage for $label (need ${container.files.formatBytes(requiredSpace)} free)."
            _runtimeDiscoveryError.value = err
            log("ERROR", "JRE-GH", err)
            showToast(err, isError = true)
            return false
        }

        val tempArchive = File(container.files.javaRuntimesDir, asset.assetName)
        try {
            _runtimeProgress.value = 0.05f
            _runtimeProgressText.value = "$label • Checking SHA-256 metadata..."
            val expectedSha = container.gitHubRuntimeClient.fetchExpectedSha256IfAvailable(asset)

            val dlResult = container.gitHubRuntimeClient.downloadAssetToFile(
                asset = asset,
                destFile = tempArchive,
                expectedSha256 = expectedSha,
                onProgress = { p ->
                    _runtimeDownloadedBytes.value = p.downloadedBytes
                    _runtimeTotalBytes.value = p.totalBytes
                    _runtimeSpeedBps.value = p.speedBytesPerSec
                    _runtimeEtaSec.value = p.etaSeconds
                    val frac = if (p.totalBytes > 0L) {
                        (p.downloadedBytes.toFloat() / p.totalBytes.toFloat()).coerceIn(0f, 1f) * 0.72f
                    } else 0.35f
                    _runtimeProgress.value = frac
                    _runtimeProgressText.value = "$label • ${p.message}"
                }
            )
            val actualSha256 = dlResult.getOrElse { e ->
                val err = "$label download failed: ${e.message}"
                _runtimeDiscoveryError.value = err
                log("ERROR", "JRE-GH", err)
                showToast(err, isError = true)
                return false
            }

            _runtimeProgress.value = 0.74f
            _runtimeProgressText.value = "$label • Extracting archive..."
            _runtimeSpeedBps.value = 0L
            _runtimeEtaSec.value = -1L

            val installResult = kotlinx.coroutines.withContext(Dispatchers.IO) {
                runCatching {
                    container.javaRuntimeManager.installFromLocalZipFile(
                        zipFile = tempArchive,
                        targetMajor = asset.javaMajor,
                        abiProfile = abiProfile,
                        sourceType = "github_release",
                        archiveSha256 = actualSha256,
                        packageVersion = asset.releaseTag.ifBlank { "openjdk-${asset.javaMajor}" },
                        archiveFileNameHint = asset.assetName,
                        onProgress = { p, msg ->
                            _runtimeProgress.value = p
                            _runtimeProgressText.value = "$label • $msg"
                        }
                    )
                }
            }

            return installResult.fold(
                onSuccess = { res ->
                    log("INFO", "JRE-GH", "Installed Java ${res.majorVersion} from ${asset.releaseTag} (${res.detectedArch}, ${res.filesExtracted} files, SHA-256=${res.archiveSha256.take(12)})")
                    true
                },
                onFailure = { e ->
                    val err = "$label verification failed: ${e.message}"
                    _runtimeDiscoveryError.value = err
                    log("ERROR", "JRE-GH", err)
                    showToast(err, isError = true)
                    false
                }
            )
        } finally {
            if (tempArchive.exists()) tempArchive.delete()
        }
    }

    private fun resetRuntimeProgress() {
        _isRuntimeDownloading.value = false
        _runtimeProgress.value = null
        _runtimeProgressText.value = ""
        _runtimeDownloadedBytes.value = 0L
        _runtimeTotalBytes.value = 0L
        _runtimeSpeedBps.value = 0L
        _runtimeEtaSec.value = -1L
        activeRuntimeJob = null
    }

    override fun onCleared() {
        container.telemetryMonitor.stop()
        super.onCleared()
    }

    fun navigateTo(route: ScreenRoute) {
        if (_currentRoute.value == route) return
        routeBackStack.add(_currentRoute.value)
        _currentRoute.value = route
    }

    fun navigateBack(): Boolean {
        if (_isGameSurfaceOpen.value) {
            closeGameSurface()
            return true
        }
        val prev = routeBackStack.removeLastOrNull() ?: return false
        _currentRoute.value = prev
        return true
    }

    fun toggleFullscreen() {
        _isFullscreen.update { !it }
    }

    val gameSessionState = container.gameProcessEngine.state
    val inputBridgeState = container.gameProcessEngine.inputBridge.state

    fun openGameSurface() {
        _isGameSurfaceOpen.value = true
        log("INFO", "Engine", "Opened landscape game launch surface for MC ${settings.value.selectedVersionId}")
    }

    fun onGameSurfaceReady(surface: android.view.Surface, width: Int, height: Int) {
        container.gameProcessEngine.prepareAndLaunch(
            settings = settings.value,
            telemetry = telemetry.value,
            auth = authState.value,
            runtimes = javaRuntimes.value,
            surface = surface,
            width = width,
            height = height
        )
    }

    fun closeGameSurface() {
        container.gameProcessEngine.stopSession()
        _isGameSurfaceOpen.value = false
    }

    fun dismissToast() {
        _toast.value = null
    }

    private fun showToast(message: String, isError: Boolean = false) {
        _toast.value = LauncherToast(message, isError)
    }

    fun log(level: String, tag: String, message: String) {
        viewModelScope.launch(Dispatchers.IO) {
            container.dao.insertLog(
                LauncherLogEntity(
                    timestampMs = System.currentTimeMillis(),
                    level = level,
                    tag = tag,
                    message = message
                )
            )
        }
    }

    fun clearLogs() {
        viewModelScope.launch(Dispatchers.IO) {
            container.dao.clearLogs()
            showToast("Logs cleared.")
        }
    }

    fun updateSettings(transform: (LauncherSettingsState) -> LauncherSettingsState) {
        viewModelScope.launch {
            container.preferences.update(transform)
            val current = settings.value
            val optionsContent = PerformanceOptimizer.generateMinecraftOptionsTxt(transform(current))
            container.files.writeOptionsTxt(optionsContent)
        }
    }

    fun applyPreset(preset: PerformancePreset) {
        val t = telemetry.value
        val s = settings.value
        val ram = PerformanceOptimizer.computeRecommendedRamMb(t, preset)
        val jvm = PerformanceOptimizer.buildOptimizedJvmArgs(ram, s.selectedJavaMajor, t, preset, s.experimentalFlags)
        updateSettings {
            it.copy(
                activePreset = preset,
                renderDistance = preset.renderDistance,
                simulationDistance = preset.simulationDistance,
                maxFramerate = preset.maxFps,
                resolutionScale = preset.resolutionScale,
                graphicsQuality = preset.graphicsQuality,
                particles = preset.particles,
                mipmaps = preset.mipmaps,
                antiAliasing = preset.antiAliasing,
                vsync = preset.vsync,
                dynamicResolution = preset.dynamicResolution,
                batterySaver = preset.batterySaver,
                ramAllocationMb = ram,
                jvmArgs = jvm
            )
        }
        log("INFO", "Optimizer", "Applied preset ${preset.title} (${ram} MB heap)")
        showToast("Applied ${preset.title} (${ram} MB heap)")
    }

    fun autoOptimizeDevice() {
        val t = telemetry.value
        val s = settings.value
        container.telemetryMonitor.trimLauncherMemory()
        val result = PerformanceOptimizer.autoOptimize(t, s.selectedJavaMajor, s.experimentalFlags)
        updateSettings {
            it.copy(
                activePreset = result.preset,
                renderDistance = result.preset.renderDistance,
                simulationDistance = result.preset.simulationDistance,
                maxFramerate = result.preset.maxFps,
                resolutionScale = result.preset.resolutionScale,
                graphicsQuality = result.preset.graphicsQuality,
                particles = result.preset.particles,
                mipmaps = result.preset.mipmaps,
                antiAliasing = result.preset.antiAliasing,
                vsync = result.preset.vsync,
                dynamicResolution = result.preset.dynamicResolution,
                batterySaver = result.preset.batterySaver,
                ramAllocationMb = result.recommendedRamMb,
                jvmArgs = result.recommendedJvmArgs,
                performanceBoosterEnabled = true
            )
        }
        log("INFO", "Optimizer", result.summary)
        showToast(result.summary)
    }

    fun fetchOfficialVersions() {
        viewModelScope.launch {
            _versionsLoading.value = true
            _versionsError.value = null
            container.mojangApi.fetchOfficialVersions()
                .onSuccess { list ->
                    _versions.value = list
                    log("INFO", "Versions", "Loaded ${list.size} official Mojang versions.")
                }
                .onFailure { e ->
                    _versionsError.value = e.message ?: "Failed to load Mojang manifest."
                    log("ERROR", "Versions", "Manifest fetch failed: ${e.message}")
                }
            _versionsLoading.value = false
        }
    }

    fun fetchLoaderVersions(loader: LoaderType, mcVersion: String? = null) {
        viewModelScope.launch {
            container.mojangApi.fetchLoaderVersions(loader, mcVersion ?: settings.value.selectedVersionId)
                .onSuccess { _loaderVersions.value = it }
                .onFailure { _loaderVersions.value = emptyList() }
        }
    }

    fun installVersion(version: VersionEntry, loader: LoaderType = LoaderType.VANILLA, loaderVersion: String = "") {
        val effectiveLoader = if (loader == LoaderType.RELEASE || loader == LoaderType.SNAPSHOT) LoaderType.VANILLA else loader
        val reqJava = container.javaRuntimeManager.requiredJavaForMinecraft(version.id)
        container.minecraftInstaller.enqueueFullInstall(
            versionId = version.id,
            versionManifestUrl = version.url,
            loader = effectiveLoader,
            loaderVersion = loaderVersion
        )
        updateSettings {
            it.copy(
                selectedVersionId = version.id,
                selectedLoader = effectiveLoader,
                selectedJavaMajor = reqJava
            )
        }
        showToast("Started full install: MC ${version.id} (client + libraries + assets)")
    }

    fun removeInstalledVersion(version: VersionEntry) {
        viewModelScope.launch(Dispatchers.IO) {
            val dir = File(container.files.versionsDir, version.id)
            if (dir.exists()) dir.deleteRecursively()
            refreshInstalledVersions()
            showToast("Removed Minecraft ${version.id}")
        }
    }

    fun selectVersion(versionId: String, loader: LoaderType? = null) {
        val reqJava = container.javaRuntimeManager.requiredJavaForMinecraft(versionId)
        updateSettings {
            it.copy(
                selectedVersionId = versionId,
                selectedLoader = loader ?: it.selectedLoader,
                selectedJavaMajor = reqJava
            )
        }
        showToast("Selected MC $versionId (Java $reqJava)")
    }

    private fun refreshInstalledVersions() {
        _versions.update { list ->
            list.map { v ->
                val status = container.mojangApi.inspectVersionIntegrity(v.id)
                v.copy(
                    isInstalled = status.isComplete,
                    isIncomplete = !status.isComplete && (status.hasClientJar || container.files.versionJsonFile(v.id).exists()),
                    installedSizeBytes = status.totalSizeBytes,
                    installedFilesCount = status.verifiedFiles
                )
            }
        }
    }

    fun createProfile(name: String, mcVersion: String, loader: LoaderType) {
        if (name.isBlank()) return
        viewModelScope.launch(Dispatchers.IO) {
            val id = UUID.randomUUID().toString()
            val reqJava = container.javaRuntimeManager.requiredJavaForMinecraft(mcVersion)
            val safeDir = name.lowercase().replace(Regex("[^a-z0-9_-]"), "_")
            File(container.files.rootDir, "profiles/$safeDir").mkdirs()
            container.dao.upsertProfile(
                GameProfileEntity(
                    id = id,
                    name = name.trim(),
                    mcVersion = mcVersion,
                    loader = loader.displayName,
                    javaVersion = reqJava,
                    gameDirName = safeDir,
                    ramMb = settings.value.ramAllocationMb,
                    rendererId = settings.value.selectedRendererId,
                    jvmArgs = settings.value.jvmArgs,
                    lastPlayedMs = System.currentTimeMillis()
                )
            )
            updateSettings { it.copy(activeProfileId = id, selectedVersionId = mcVersion, selectedLoader = loader, selectedJavaMajor = reqJava) }
            showToast("Created profile '$name'")
        }
    }

    fun deleteProfile(id: String) {
        viewModelScope.launch(Dispatchers.IO) {
            container.dao.deleteProfile(id)
            showToast("Deleted profile")
        }
    }

    fun searchModrinth(query: String, projectType: String, loader: String? = null) {
        viewModelScope.launch {
            _modrinthLoading.value = true
            _modrinthError.value = null
            container.modrinthApi.searchProjects(query, projectType, loader, null, 20)
                .onSuccess { hits ->
                    when (projectType) {
                        "mod" -> _onlineMods.value = hits
                        "modpack" -> _onlineModpacks.value = hits
                        "resourcepack" -> _onlineResourcePacks.value = hits
                        "shader" -> _onlineShaders.value = hits
                    }
                }
                .onFailure { e ->
                    _modrinthError.value = e.message ?: "Modrinth API error"
                    log("ERROR", "Modrinth", "$projectType search failed: ${e.message}")
                }
            _modrinthLoading.value = false
        }
    }

    fun downloadModrinthProject(project: ModrinthProject) {
        viewModelScope.launch {
            showToast("Resolving ${project.title}...")
            val loaderSlug = if (project.projectType == "mod") {
                settings.value.selectedLoader.modrinthSlug
            } else null
            container.modrinthApi.fetchLatestFile(project.projectId, loaderSlug, null)
                .onSuccess { fileSpec ->
                    val targetDir = when (project.projectType) {
                        "modpack" -> container.files.modpacksDir
                        "resourcepack" -> container.files.resourcePacksDir
                        "shader" -> container.files.shaderPacksDir
                        else -> container.files.modsDir
                    }
                    val targetFile = File(targetDir, fileSpec.fileName)
                    container.downloadEngine.enqueue(
                        title = "${project.title} ${fileSpec.versionNumber}",
                        category = project.projectType,
                        url = fileSpec.downloadUrl,
                        targetFile = targetFile,
                        expectedSha1 = fileSpec.sha1,
                        totalBytesHint = fileSpec.sizeBytes
                    )
                    showToast("Downloading ${project.title}...")
                }
                .onFailure { e ->
                    showToast("Failed: ${e.message}", isError = true)
                }
        }
    }

    fun refreshLocalMods() {
        viewModelScope.launch {
            _localMods.value = container.modScanner.scanInstalledMods()
        }
    }

    fun refreshLocalPacks() {
        viewModelScope.launch(Dispatchers.IO) {
            _localModpacks.value = container.files.modpacksDir.listFiles()?.filter { it.isFile }?.sortedBy { it.name } ?: emptyList()
            _localResourcePacks.value = container.files.resourcePacksDir.listFiles()?.filter { it.isFile }?.sortedBy { it.name } ?: emptyList()
            _localShaders.value = container.files.shaderPacksDir.listFiles()?.filter { it.isFile }?.sortedBy { it.name } ?: emptyList()
        }
    }

    fun toggleLocalMod(item: LocalModItem) {
        viewModelScope.launch {
            container.modScanner.toggleMod(item)
            refreshLocalMods()
        }
    }

    fun deleteLocalMod(item: LocalModItem) {
        viewModelScope.launch {
            container.modScanner.deleteMod(item)
            refreshLocalMods()
            showToast("Removed ${item.modName}")
        }
    }

    fun importFileFromSaf(uri: Uri, category: String) {
        viewModelScope.launch {
            runCatching {
                when (category) {
                    "mod" -> {
                        container.files.copyUriToDirectory(uri, container.files.modsDir, "mod.jar")
                        refreshLocalMods()
                        showToast("Imported mod to mods/")
                    }
                    "resourcepack" -> {
                        container.files.copyUriToDirectory(uri, container.files.resourcePacksDir, "pack.zip")
                        refreshLocalPacks()
                        showToast("Imported resource pack")
                    }
                    "shader" -> {
                        val f = container.files.copyUriToDirectory(uri, container.files.shaderPacksDir, "shader.zip")
                        refreshLocalPacks()
                        updateSettings { it.copy(selectedShaderName = f.nameWithoutExtension) }
                        showToast("Imported shader ${f.nameWithoutExtension}")
                    }
                    "modpack" -> {
                        container.files.copyUriToDirectory(uri, container.files.modpacksDir, "modpack.mrpack")
                        refreshLocalPacks()
                        showToast("Imported modpack")
                    }
                    "world" -> {
                        val (name, folder) = container.files.importWorldZip(uri)
                        val size = container.files.directorySizeBytes(folder)
                        container.dao.upsertWorld(
                            WorldEntity(
                                id = UUID.randomUUID().toString(),
                                name = name,
                                folderName = folder.name,
                                gameMode = "Survival",
                                mcVersion = settings.value.selectedVersionId,
                                sizeBytes = size,
                                lastPlayedMs = System.currentTimeMillis(),
                                backupCount = 0,
                                isImported = true
                            )
                        )
                        showToast("Imported world '$name'")
                    }
                }
            }.onFailure { e ->
                showToast("Import failed: ${e.message}", isError = true)
                log("ERROR", "Import", "SAF import ($category) failed: ${e.message}")
            }
        }
    }

    fun deleteLocalFile(file: File, category: String) {
        viewModelScope.launch(Dispatchers.IO) {
            file.delete()
            refreshLocalPacks()
            showToast("Deleted ${file.name}")
        }
    }

    fun createWorldProfile(name: String, gameMode: String) {
        if (name.isBlank()) return
        viewModelScope.launch(Dispatchers.IO) {
            val safe = name.trim().replace(Regex("[^a-zA-Z0-9._-]"), "_")
            val folder = File(container.files.savesDir, safe).apply { mkdirs() }
            File(folder, "world_meta.json").writeText(
                JSONObject()
                    .put("name", name.trim())
                    .put("gameMode", gameMode)
                    .put("mcVersion", settings.value.selectedVersionId)
                    .toString(2)
            )
            val size = container.files.directorySizeBytes(folder)
            container.dao.upsertWorld(
                WorldEntity(
                    id = UUID.randomUUID().toString(),
                    name = name.trim(),
                    folderName = folder.name,
                    gameMode = gameMode,
                    mcVersion = settings.value.selectedVersionId,
                    sizeBytes = size,
                    lastPlayedMs = System.currentTimeMillis(),
                    backupCount = 0,
                    isImported = false
                )
            )
            showToast("Created world '${name.trim()}'")
        }
    }

    fun renameWorld(world: WorldEntry, newName: String) {
        if (newName.isBlank()) return
        viewModelScope.launch(Dispatchers.IO) {
            container.dao.upsertWorld(
                WorldEntity(
                    id = world.id,
                    name = newName.trim(),
                    folderName = world.folderName,
                    gameMode = world.gameMode,
                    mcVersion = world.mcVersion,
                    sizeBytes = world.sizeBytes,
                    lastPlayedMs = world.lastPlayedMs,
                    backupCount = world.backupCount,
                    isImported = world.isImported
                )
            )
            showToast("Renamed world to '${newName.trim()}'")
        }
    }

    fun backupWorld(world: WorldEntry) {
        viewModelScope.launch(Dispatchers.IO) {
            val dir = File(container.files.savesDir, world.folderName)
            if (!dir.exists()) {
                showToast("World directory not found on disk.", isError = true)
                return@launch
            }
            runCatching {
                val zip = container.files.backupDirectoryToZip(dir, world.folderName)
                container.dao.upsertWorld(
                    WorldEntity(
                        id = world.id,
                        name = world.name,
                        folderName = world.folderName,
                        gameMode = world.gameMode,
                        mcVersion = world.mcVersion,
                        sizeBytes = container.files.directorySizeBytes(dir),
                        lastPlayedMs = world.lastPlayedMs,
                        backupCount = world.backupCount + 1,
                        isImported = world.isImported
                    )
                )
                log("INFO", "Worlds", "Backed up ${world.name} -> ${zip.name}")
                showToast("Backup created (${container.files.formatBytes(zip.length())})")
            }.onFailure { e ->
                showToast("Backup failed: ${e.message}", isError = true)
            }
        }
    }

    fun deleteWorld(world: WorldEntry) {
        viewModelScope.launch(Dispatchers.IO) {
            val dir = File(container.files.savesDir, world.folderName)
            if (dir.exists()) dir.deleteRecursively()
            container.dao.deleteWorld(world.id)
            showToast("Deleted '${world.name}'")
        }
    }

    fun addOrUpdateServer(id: String?, name: String, rawAddress: String) {
        val trimmed = rawAddress.trim()
        if (name.isBlank() || trimmed.isBlank()) return
        val host = trimmed.substringBefore(':')
        val port = trimmed.substringAfter(':', "25565").toIntOrNull()?.coerceIn(1, 65535) ?: 25565
        val entityId = id ?: UUID.randomUUID().toString()
        val entity = ServerEntity(
            id = entityId,
            name = name.trim(),
            address = host,
            port = port,
            lastLatencyMs = null,
            lastOnline = null,
            lastPlayersOnline = null,
            lastPlayersMax = null,
            lastMotd = "",
            lastVersionName = "",
            lastCheckedMs = 0L
        )
        viewModelScope.launch(Dispatchers.IO) {
            container.dao.upsertServer(entity)
            pingServer(
                ServerEntry(
                    id = entity.id,
                    name = entity.name,
                    address = entity.address,
                    port = entity.port
                )
            )
        }
    }

    fun deleteServer(server: ServerEntry) {
        viewModelScope.launch(Dispatchers.IO) {
            container.dao.deleteServer(server.id)
            showToast("Removed ${server.name}")
        }
    }

    fun pingServer(server: ServerEntry) {
        viewModelScope.launch {
            _pingingServerIds.update { it + server.id }
            val result = ServerPingClient.ping(server.address, server.port)
            container.dao.upsertServer(
                ServerEntity(
                    id = server.id,
                    name = server.name,
                    address = server.address,
                    port = server.port,
                    lastLatencyMs = result.latencyMs,
                    lastOnline = result.isOnline,
                    lastPlayersOnline = result.playersOnline,
                    lastPlayersMax = result.playersMax,
                    lastMotd = result.motd,
                    lastVersionName = result.versionName,
                    lastCheckedMs = System.currentTimeMillis()
                )
            )
            _pingingServerIds.update { it - server.id }
        }
    }

    fun pingAllServers() {
        servers.value.forEach { pingServer(it) }
    }

    fun requestMicrosoftSignIn() {
        val clientId = settings.value.azureClientId.trim()
        viewModelScope.launch {
            container.authClient.requestDeviceCode(clientId)
                .onSuccess { res ->
                    _authRuntimeState.value = AuthAccountState(
                        isSignedIn = false,
                        playerName = "Waiting for browser...",
                        userCode = res.userCode,
                        verificationUri = res.verificationUri,
                        authStatusMessage = res.message.ifBlank { "Open ${res.verificationUri} and enter ${res.userCode}" }
                    )
                    log("INFO", "Auth", "Issued Microsoft OAuth device code.")
                }
                .onFailure { e ->
                    _authRuntimeState.value = AuthAccountState(
                        isSignedIn = false,
                        authStatusMessage = e.message ?: "OAuth request failed."
                    )
                    showToast(e.message ?: "OAuth failed", isError = true)
                }
        }
    }

    fun saveOfflineProfile(playerName: String) {
        val clean = playerName.trim().replace(Regex("[^a-zA-Z0-9_]"), "").take(16)
        if (clean.length < 3) {
            showToast("Player name must be 3–16 alphanumeric characters.", isError = true)
            return
        }
        viewModelScope.launch {
            val uuid = UUID.nameUUIDFromBytes("OfflinePlayer:$clean".toByteArray()).toString()
            container.preferences.saveAccount(clean, uuid, "offline")
            container.preferences.update { it.copy(offlinePlayerName = clean) }
            _authRuntimeState.value = null
            showToast("Saved local profile '$clean'")
        }
    }

    fun signOutAccount() {
        viewModelScope.launch {
            container.preferences.signOut()
            _authRuntimeState.value = null
            showToast("Signed out.")
        }
    }

    fun refreshCacheSize() {
        viewModelScope.launch {
            _cacheSizeBytes.value = container.files.getCacheSizeBytes()
        }
    }

    fun clearCache() {
        viewModelScope.launch {
            val freed = container.files.clearCache()
            refreshCacheSize()
            showToast("Cleared ${container.files.formatBytes(freed)} cache.")
        }
    }

    fun exportSettingsJson(uri: Uri) {
        viewModelScope.launch {
            runCatching {
                val s = settings.value
                val json = JSONObject()
                    .put("brand", "GOPAL GAME'S")
                    .put("version", "1.0.0")
                    .put("selectedVersionId", s.selectedVersionId)
                    .put("selectedLoader", s.selectedLoader.name)
                    .put("selectedJavaMajor", s.selectedJavaMajor)
                    .put("ramAllocationMb", s.ramAllocationMb)
                    .put("jvmArgs", s.jvmArgs)
                    .put("selectedRendererId", s.selectedRendererId)
                    .put("activePreset", s.activePreset.name)
                    .put("renderDistance", s.renderDistance)
                    .put("simulationDistance", s.simulationDistance)
                    .put("maxFramerate", s.maxFramerate)
                    .put("resolutionScale", s.resolutionScale)
                    .toString(2)
                container.files.writeExportTextToUri(uri, json)
                showToast("Exported launcher settings.")
            }.onFailure { e ->
                showToast("Export failed: ${e.message}", isError = true)
            }
        }
    }

    fun pauseDownload(id: String) {
        container.downloadEngine.pause(id)
        container.minecraftInstaller.pause(id)
    }

    fun cancelDownload(id: String) {
        container.downloadEngine.cancel(id)
        container.minecraftInstaller.cancel(id)
    }

    fun pauseAllDownloads() {
        container.downloadEngine.pauseAll()
        container.minecraftInstaller.pauseAll()
    }

    fun clearFinishedDownloads() = container.downloadEngine.clearFinished()

    fun removeDownload(id: String) {
        container.minecraftInstaller.cancel(id)
        container.downloadEngine.remove(id)
    }

    fun resumeOrRetryDownload(item: DownloadTaskItem) {
        val entity = com.example.storage.DownloadEntity(
            id = item.id,
            title = item.title,
            category = item.category,
            url = item.url,
            targetPath = item.targetPath,
            expectedSha1 = item.expectedSha1,
            totalBytes = item.totalBytes,
            downloadedBytes = item.downloadedBytes,
            speedBytesPerSec = item.speedBytesPerSec,
            status = item.status,
            errorMessage = item.errorMessage,
            createdAtMs = item.createdAtMs,
            totalFiles = item.totalFiles,
            completedFiles = item.completedFiles,
            etaSeconds = item.etaSeconds,
            stage = item.stage,
            versionId = item.versionId,
            loader = item.loader,
            loaderVersion = item.loaderVersion
        )
        if (item.category == "full_version") {
            container.minecraftInstaller.resumeInstall(entity)
        } else {
            container.downloadEngine.resumeOrRetry(entity)
        }
    }

    fun moveTouchButton(id: String, dxFraction: Float, dyFraction: Float) {
        _touchButtons.update { list ->
            list.map { btn ->
                if (btn.id == id) {
                    btn.copy(
                        xFraction = (btn.xFraction + dxFraction).coerceIn(0.06f, 0.94f),
                        yFraction = (btn.yFraction + dyFraction).coerceIn(0.12f, 0.88f)
                    )
                } else btn
            }
        }
    }

    fun applyTouchLayout(layoutName: String) {
        _touchButtons.value = when (layoutName) {
            "Claw" -> clawTouchLayout()
            "Compact" -> compactTouchLayout()
            else -> defaultTouchLayout()
        }
        updateSettings { it.copy(touchLayoutName = layoutName) }
    }

    fun resetTouchLayout() {
        _touchButtons.value = defaultTouchLayout()
        updateSettings { it.copy(touchButtonSize = 100, touchOpacity = 88, touchLayoutName = "Default") }
    }

    private fun defaultTouchLayout() = listOf(
        TouchControlButton("up", "W", "KEY_W", 0.14f, 0.50f),
        TouchControlButton("left", "A", "KEY_A", 0.08f, 0.68f),
        TouchControlButton("down", "S", "KEY_S", 0.14f, 0.82f),
        TouchControlButton("right", "D", "KEY_D", 0.21f, 0.68f),
        TouchControlButton("jump", "JMP", "KEY_SPACE", 0.88f, 0.72f),
        TouchControlButton("attack", "ATK", "BTN_LEFT", 0.78f, 0.56f),
        TouchControlButton("use", "USE", "BTN_RIGHT", 0.88f, 0.44f),
        TouchControlButton("inv", "INV", "KEY_E", 0.76f, 0.82f),
        TouchControlButton("sneak", "SNK", "KEY_SHIFT", 0.28f, 0.82f)
    )

    private fun clawTouchLayout() = listOf(
        TouchControlButton("up", "W", "KEY_W", 0.14f, 0.46f),
        TouchControlButton("left", "A", "KEY_A", 0.08f, 0.64f),
        TouchControlButton("down", "S", "KEY_S", 0.14f, 0.80f),
        TouchControlButton("right", "D", "KEY_D", 0.21f, 0.64f),
        TouchControlButton("attack", "ATK", "BTN_LEFT", 0.80f, 0.28f),
        TouchControlButton("use", "USE", "BTN_RIGHT", 0.90f, 0.40f),
        TouchControlButton("jump", "JMP", "KEY_SPACE", 0.88f, 0.74f),
        TouchControlButton("inv", "INV", "KEY_E", 0.74f, 0.82f),
        TouchControlButton("sneak", "SNK", "KEY_SHIFT", 0.14f, 0.26f)
    )

    private fun compactTouchLayout() = listOf(
        TouchControlButton("up", "W", "KEY_W", 0.13f, 0.56f, 0.9f),
        TouchControlButton("left", "A", "KEY_A", 0.07f, 0.70f, 0.9f),
        TouchControlButton("down", "S", "KEY_S", 0.13f, 0.84f, 0.9f),
        TouchControlButton("right", "D", "KEY_D", 0.19f, 0.70f, 0.9f),
        TouchControlButton("jump", "JMP", "KEY_SPACE", 0.90f, 0.76f, 0.9f),
        TouchControlButton("attack", "ATK", "BTN_LEFT", 0.80f, 0.66f, 0.9f),
        TouchControlButton("use", "USE", "BTN_RIGHT", 0.90f, 0.52f, 0.9f),
        TouchControlButton("inv", "INV", "KEY_E", 0.79f, 0.84f, 0.85f),
        TouchControlButton("sneak", "SNK", "KEY_SHIFT", 0.27f, 0.84f, 0.85f)
    )

    // ===== NEW ULTIMATE UPGRADE FLOWS & HANDLERS =====

    val hudLayouts = container.hudLayoutEngine.layouts
    val activeHudLayoutId = container.hudLayoutEngine.activeLayoutId
    val pvpCombos = container.macroComboEngine.combos
    val comboExecution = container.macroComboEngine.execution
    val serverProfiles = container.serverProfileStore.profiles
    val activeServerProfileId = container.serverProfileStore.activeProfileId
    val gamepadConfig = container.gamepadConfigStore.config

    private val _connectedInputDevices = MutableStateFlow(container.gamepadConfigStore.scanConnectedDevices())
    val connectedInputDevices: StateFlow<List<com.example.controls.ConnectedInputDevice>> = _connectedInputDevices.asStateFlow()

    private val _skinProfile = MutableStateFlow<com.example.launcher.PlayerSkinProfile?>(null)
    val skinProfile: StateFlow<com.example.launcher.PlayerSkinProfile?> = _skinProfile.asStateFlow()
    private val _skinLoading = MutableStateFlow(false)
    val skinLoading: StateFlow<Boolean> = _skinLoading.asStateFlow()
    private val _elyByBusy = MutableStateFlow(false)
    val elyByBusy: StateFlow<Boolean> = _elyByBusy.asStateFlow()
    private var activeMinecraftAccessToken: String = ""
    private var activeElyByAccessToken: String = ""
    private var activeElyByClientToken: String = ""

    fun activeHudLayout(): com.example.controls.HudLayoutProfile = container.hudLayoutEngine.activeLayout()
    fun hudConflicts(): List<com.example.controls.HudConflict> = container.hudLayoutEngine.detectConflicts()

    fun selectHudLayout(id: String) {
        container.hudLayoutEngine.setActiveLayout(id)
        val name = container.hudLayoutEngine.activeLayout().name
        updateSettings { it.copy(touchLayoutName = name) }
        showToast("HUD layout switched to $name")
    }

    fun createHudLayout(name: String) {
        val created = container.hudLayoutEngine.createLayout(name)
        updateSettings { it.copy(touchLayoutName = created.name) }
        showToast("Created HUD layout '${created.name}'")
    }

    fun duplicateHudLayout(id: String) {
        val dup = container.hudLayoutEngine.duplicateLayout(id) ?: return
        updateSettings { it.copy(touchLayoutName = dup.name) }
        showToast("Duplicated HUD layout '${dup.name}'")
    }

    fun deleteHudLayout(id: String) {
        if (container.hudLayoutEngine.deleteLayout(id)) showToast("Deleted custom HUD layout")
    }

    fun moveHudButton(id: String, dx: Float, dy: Float) = container.hudLayoutEngine.moveButton(id, dx, dy)
    fun addHudButton(spec: com.example.controls.HudControlSpec) = container.hudLayoutEngine.addButton(spec)
    fun updateHudButton(id: String, transform: (com.example.controls.HudControlSpec) -> com.example.controls.HudControlSpec) =
        container.hudLayoutEngine.updateButton(id, transform)
    fun duplicateHudButton(id: String) { container.hudLayoutEngine.duplicateButton(id) }
    fun removeHudButton(id: String) = container.hudLayoutEngine.removeButton(id)
    fun resetHudLayout() {
        container.hudLayoutEngine.resetActiveLayoutToBuiltIn()
        showToast("HUD layout reset to default")
    }

    fun exportHudLayout(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                container.files.writeExportTextToUri(uri, container.hudLayoutEngine.exportLayoutJson())
            }.onSuccess { showToast("Exported HUD layout JSON") }
                .onFailure { showToast("Export failed: ${it.message}", isError = true) }
        }
    }

    fun importHudLayout(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val text = getApplication<Application>().contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                    ?: error("Unable to read selected JSON file.")
                container.hudLayoutEngine.importLayoutJson(text).getOrThrow()
            }.onSuccess { showToast("Imported HUD layout '${it.name}'") }
                .onFailure { showToast("Import failed: ${it.message}", isError = true) }
        }
    }

    fun scanInputDevices() {
        _connectedInputDevices.value = container.gamepadConfigStore.scanConnectedDevices()
        showToast("Found ${_connectedInputDevices.value.size} connected input device(s)")
    }

    fun updateGamepadConfig(transform: (com.example.controls.GamepadConfig) -> com.example.controls.GamepadConfig) {
        container.gamepadConfigStore.update(transform)
    }

    fun createPvpCombo(name: String) { container.macroComboEngine.createCombo(name) }
    fun deletePvpCombo(id: String) { container.macroComboEngine.deleteCombo(id) }
    fun addComboStep(comboId: String, step: com.example.controls.ComboActionStep) { container.macroComboEngine.addStep(comboId, step) }
    fun removeComboStep(comboId: String, stepId: String) { container.macroComboEngine.removeStep(comboId, stepId) }
    fun duplicateComboStep(comboId: String, stepId: String) { container.macroComboEngine.duplicateStep(comboId, stepId) }
    fun moveComboStep(comboId: String, stepId: String, dir: Int) { container.macroComboEngine.moveStep(comboId, stepId, dir) }
    fun triggerPvpCombo(comboId: String) {
        val srv = container.serverProfileStore.activeProfile()
        if (srv?.manualInputOnly == true && !srv.macrosAllowedByServer) {
            showToast("Blocked: Active server profile is in Manual-Input Only mode.", isError = true)
            return
        }
        container.macroComboEngine.runCombo(
            comboId = comboId,
            timingMultiplier = srv?.timingMultiplier ?: 1.0f,
            holdOverrideMs = srv?.holdDurationOverrideMs
        )
    }
    fun cancelPvpCombos() { container.macroComboEngine.cancelActiveCombo() }
    fun toggleManualOnlyMode(enabled: Boolean) { container.macroComboEngine.setManualOnlyMode(enabled) }
    fun startComboRecording() { container.macroComboEngine.startRecording() }
    fun recordComboTap(type: com.example.controls.ComboActionType, target: String) { container.macroComboEngine.recordInputEvent(type, target) }
    fun stopComboRecording(name: String) { container.macroComboEngine.stopRecordingAndSave(name) }

    fun exportPvpCombos(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { container.files.writeExportTextToUri(uri, container.macroComboEngine.exportCombosJson()) }
                .onSuccess { showToast("Exported PvP combos JSON") }
                .onFailure { showToast("Export failed: ${it.message}", isError = true) }
        }
    }

    fun importPvpCombos(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val text = getApplication<Application>().contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                    ?: error("Unable to read combo JSON file.")
                container.macroComboEngine.importCombosJson(text).getOrThrow()
            }.onSuccess { count -> showToast("Imported $count PvP combo(s)") }
                .onFailure { showToast("Import failed: ${it.message}", isError = true) }
        }
    }

    fun upsertServerProfile(profile: com.example.controls.ServerControlProfile) { container.serverProfileStore.upsert(profile) }
    fun deleteServerProfile(id: String) { container.serverProfileStore.delete(id) }
    fun activateServerProfile(id: String?) {
        container.serverProfileStore.setActiveProfile(id)
        val p = container.serverProfileStore.activeProfile()
        if (p != null) {
            container.hudLayoutEngine.setActiveLayout(p.hudLayoutId)
            container.macroComboEngine.setManualOnlyMode(p.manualInputOnly)
            showToast("Applied profile '${p.serverName}' (manualOnly=${p.manualInputOnly})")
        }
    }

    fun signInWithElyBy(usernameOrEmail: String, password: String) {
        viewModelScope.launch {
            _elyByBusy.value = true
            val res = container.elyByAuthClient.authenticate(usernameOrEmail, password)
            _elyByBusy.value = false
            res.onSuccess { auth ->
                activeElyByAccessToken = auth.accessToken
                activeElyByClientToken = auth.clientToken
                container.preferences.saveAccount(auth.playerName, auth.uuid, "elyby")
                _authRuntimeState.value = AuthAccountState(
                    isSignedIn = true,
                    playerName = auth.playerName,
                    uuid = auth.uuid,
                    accountType = "elyby",
                    authStatusMessage = "Signed in via Ely.by (non-Microsoft account)."
                )
                log("INFO", "Auth", "Signed in via Ely.by as ${auth.playerName}")
                showToast("Signed in via Ely.by as ${auth.playerName}")
            }.onFailure { err ->
                log("ERROR", "Auth", "Ely.by login failed: ${err.message}")
                showToast(err.message ?: "Ely.by login failed", isError = true)
            }
        }
    }

    fun fetchSkinProfile(username: String) {
        viewModelScope.launch {
            _skinLoading.value = true
            val currentAuth = authState.value
            val type = if (currentAuth.accountType == "elyby") "elyby" else "mojang"
            val uuid = if (username.equals(currentAuth.playerName, true)) currentAuth.uuid else ""
            val res = container.skinManager.fetchProfile(username, uuid, type)
            _skinLoading.value = false
            res.onSuccess { _skinProfile.value = it }
                .onFailure { showToast(it.message ?: "Skin lookup failed", isError = true) }
        }
    }

    fun uploadSkinFromUri(uri: Uri, slimModel: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            if (activeMinecraftAccessToken.isBlank()) {
                showToast("Skin upload requires an active official Microsoft Minecraft access token.", isError = true)
                return@launch
            }
            runCatching {
                val bytes = getApplication<Application>().contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: error("Could not read selected image.")
                container.skinManager.uploadMojangSkin(activeMinecraftAccessToken, bytes, slimModel).getOrThrow()
            }.onSuccess { showToast("Skin uploaded to Mojang!") }
                .onFailure { showToast(it.message ?: "Upload failed", isError = true) }
        }
    }

    fun buildCrashDiagnoses(): List<com.example.launcher.CrashDiagnosis> {
        val safeMax = PerformanceOptimizer.computeSafeMaxRamMb(telemetry.value.totalRamMb)
        val versionInstalled = container.files.versionCompleteMarker(settings.value.selectedVersionId).exists()
        return com.example.launcher.CrashDoctor.diagnose(
            settings = settings.value,
            telemetry = telemetry.value,
            runtimes = javaRuntimes.value,
            session = gameSessionState.value,
            logs = logs.value,
            safeMaxRamMb = safeMax,
            versionInstalled = versionInstalled
        )
    }
}

