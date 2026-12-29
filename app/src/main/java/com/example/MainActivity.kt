package com.example

import android.content.pm.ActivityInfo
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.ScreenRoute
import com.example.ui.components.CircuitBackground
import com.example.ui.components.GopalBottomBar
import com.example.ui.components.GopalSidebarRail
import com.example.ui.components.GopalTopBar
import com.example.ui.screens.AboutScreen
import com.example.ui.screens.ContentBrowserScreen
import com.example.ui.screens.CrashDoctorScreen
import com.example.ui.screens.DownloadManagerScreen
import com.example.ui.screens.GameSurfaceOverlay
import com.example.ui.screens.GraphicsShadersScreen
import com.example.ui.screens.HomeDashboardScreen
import com.example.ui.screens.JavaSettingsScreen
import com.example.ui.screens.ModManagerScreen
import com.example.ui.screens.PerformanceCenterScreen
import com.example.ui.screens.PlayLauncherScreen
import com.example.ui.screens.PvpStudioScreen
import com.example.ui.screens.ServerManagerScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.TouchControlsScreen
import com.example.ui.screens.VersionManagerScreen
import com.example.ui.screens.WorldManagerScreen
import com.example.ui.theme.GopalLauncherTheme
import com.example.ui.viewmodel.LauncherViewModel

class MainActivity : ComponentActivity() {

    private val viewModel: LauncherViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            val isFullscreen by viewModel.isFullscreen.collectAsStateWithLifecycle()
            val isGameSurfaceOpen by viewModel.isGameSurfaceOpen.collectAsStateWithLifecycle()

            val initialOrientation = remember { requestedOrientation }

            LaunchedEffect(isFullscreen, isGameSurfaceOpen) {
                val controller = WindowCompat.getInsetsController(window, window.decorView)
                controller.systemBarsBehavior =
                    WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                if (isFullscreen || isGameSurfaceOpen) {
                    controller.hide(WindowInsetsCompat.Type.systemBars())
                } else {
                    controller.show(WindowInsetsCompat.Type.systemBars())
                }
                if (isGameSurfaceOpen) {
                    requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                } else {
                    requestedOrientation = initialOrientation
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
            }

            DisposableEffect(Unit) {
                onDispose {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
            }

            GopalLauncherTheme(darkTheme = settings.darkTheme) {
                GopalLauncherRoot(viewModel = viewModel)
            }
        }
    }
}

@Composable
private fun GopalLauncherRoot(viewModel: LauncherViewModel) {
    val currentRoute by viewModel.currentRoute.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val telemetry by viewModel.telemetry.collectAsStateWithLifecycle()
    val versions by viewModel.versions.collectAsStateWithLifecycle()
    val versionsLoading by viewModel.versionsLoading.collectAsStateWithLifecycle()
    val versionsError by viewModel.versionsError.collectAsStateWithLifecycle()
    val loaderVersions by viewModel.loaderVersions.collectAsStateWithLifecycle()
    val profiles by viewModel.profiles.collectAsStateWithLifecycle()
    val localMods by viewModel.localMods.collectAsStateWithLifecycle()
    val onlineMods by viewModel.onlineMods.collectAsStateWithLifecycle()
    val onlineModpacks by viewModel.onlineModpacks.collectAsStateWithLifecycle()
    val onlineResourcePacks by viewModel.onlineResourcePacks.collectAsStateWithLifecycle()
    val onlineShaders by viewModel.onlineShaders.collectAsStateWithLifecycle()
    val localModpacks by viewModel.localModpacks.collectAsStateWithLifecycle()
    val localResourcePacks by viewModel.localResourcePacks.collectAsStateWithLifecycle()
    val localShaders by viewModel.localShaders.collectAsStateWithLifecycle()
    val modrinthLoading by viewModel.modrinthLoading.collectAsStateWithLifecycle()
    val modrinthError by viewModel.modrinthError.collectAsStateWithLifecycle()
    val worlds by viewModel.worlds.collectAsStateWithLifecycle()
    val servers by viewModel.servers.collectAsStateWithLifecycle()
    val pingingServerIds by viewModel.pingingServerIds.collectAsStateWithLifecycle()
    val downloads by viewModel.downloads.collectAsStateWithLifecycle()
    val logs by viewModel.logs.collectAsStateWithLifecycle()
    val runtimes by viewModel.javaRuntimes.collectAsStateWithLifecycle()
    val renderers by viewModel.renderers.collectAsStateWithLifecycle()
    val launchPlan by viewModel.launchPlan.collectAsStateWithLifecycle()
    val authState by viewModel.authState.collectAsStateWithLifecycle()
    val cacheSizeBytes by viewModel.cacheSizeBytes.collectAsStateWithLifecycle()
    val touchButtons by viewModel.touchButtons.collectAsStateWithLifecycle()
    val runtimeProgress by viewModel.runtimeProgress.collectAsStateWithLifecycle()
    val runtimeProgressText by viewModel.runtimeProgressText.collectAsStateWithLifecycle()
    val runtimeStorageBytes by viewModel.runtimeStorageBytes.collectAsStateWithLifecycle()
    val discoveredRuntimeAssets by viewModel.discoveredRuntimeAssets.collectAsStateWithLifecycle()
    val runtimeDiscoveryLoading by viewModel.runtimeDiscoveryLoading.collectAsStateWithLifecycle()
    val runtimeDiscoveryError by viewModel.runtimeDiscoveryError.collectAsStateWithLifecycle()
    val runtimeDownloadedBytes by viewModel.runtimeDownloadedBytes.collectAsStateWithLifecycle()
    val runtimeTotalBytes by viewModel.runtimeTotalBytes.collectAsStateWithLifecycle()
    val runtimeSpeedBps by viewModel.runtimeSpeedBps.collectAsStateWithLifecycle()
    val runtimeEtaSec by viewModel.runtimeEtaSec.collectAsStateWithLifecycle()
    val isRuntimeDownloading by viewModel.isRuntimeDownloading.collectAsStateWithLifecycle()
    val isFullscreen by viewModel.isFullscreen.collectAsStateWithLifecycle()
    val isGameSurfaceOpen by viewModel.isGameSurfaceOpen.collectAsStateWithLifecycle()
    val toast by viewModel.toast.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(toast) {
        toast?.let {
            snackbarHostState.showSnackbar(it.message)
            viewModel.dismissToast()
        }
    }

    BackHandler(enabled = currentRoute != ScreenRoute.HOME || isGameSurfaceOpen) {
        viewModel.navigateBack()
    }

    val activeDownloadCount = downloads.count { it.status == "downloading" || it.status == "queued" }
    val formatBytes: (Long) -> String = remember { { b -> viewModel.container.files.formatBytes(b) } }

    val gameSessionState by viewModel.gameSessionState.collectAsStateWithLifecycle()
    val inputBridgeState by viewModel.inputBridgeState.collectAsStateWithLifecycle()
    val hudLayouts by viewModel.hudLayouts.collectAsStateWithLifecycle()
    val activeHudLayoutId by viewModel.activeHudLayoutId.collectAsStateWithLifecycle()
    val activeHudLayout = remember(hudLayouts, activeHudLayoutId) {
        hudLayouts.firstOrNull { it.id == activeHudLayoutId } ?: hudLayouts.firstOrNull()
    }
    val pvpCombos by viewModel.pvpCombos.collectAsStateWithLifecycle()
    val comboExecution by viewModel.comboExecution.collectAsStateWithLifecycle()
    val serverProfiles by viewModel.serverProfiles.collectAsStateWithLifecycle()
    val activeServerProfileId by viewModel.activeServerProfileId.collectAsStateWithLifecycle()
    val gamepadConfig by viewModel.gamepadConfig.collectAsStateWithLifecycle()
    val connectedInputDevices by viewModel.connectedInputDevices.collectAsStateWithLifecycle()
    val skinProfile by viewModel.skinProfile.collectAsStateWithLifecycle()
    val skinLoading by viewModel.skinLoading.collectAsStateWithLifecycle()
    val elyByBusy by viewModel.elyByBusy.collectAsStateWithLifecycle()

    if (isGameSurfaceOpen) {
        GameSurfaceOverlay(
            settings = settings,
            telemetry = telemetry,
            hudButtons = activeHudLayout?.buttons ?: emptyList(),
            sessionState = gameSessionState,
            inputState = inputBridgeState,
            inputBridge = viewModel.container.gameProcessEngine.inputBridge,
            hasActiveNativeBridge = viewModel.container.gameProcessEngine.hasActiveNativeBridge,
            onTriggerCombo = viewModel::triggerPvpCombo,
            onCancelCombos = viewModel::cancelPvpCombos,
            onSurfaceReady = viewModel::onGameSurfaceReady,
            onSurfaceResized = viewModel.container.gameProcessEngine::onSurfaceResized,
            onSurfaceDestroyed = viewModel.container.gameProcessEngine::onSurfaceDestroyed,
            onActivityPause = viewModel.container.gameProcessEngine::onActivityPause,
            onActivityResume = viewModel.container.gameProcessEngine::onActivityResume,
            onLog = viewModel::log,
            onNavigateToSetup = { route -> viewModel.navigateTo(route) },
            onClose = {
                viewModel.cancelPvpCombos()
                viewModel.closeGameSurface()
            }
        )
        return
    }

    CircuitBackground {
        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            containerColor = androidx.compose.ui.graphics.Color.Transparent,
            contentWindowInsets = WindowInsets.safeDrawing
        ) { innerPadding ->
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                val isWide = maxWidth >= 600.dp

                val screenContent: @Composable () -> Unit = {
                    Crossfade(targetState = currentRoute, label = "route") { route ->
                        when (route) {
                            ScreenRoute.HOME -> HomeDashboardScreen(
                                settings = settings,
                                telemetry = telemetry,
                                worlds = worlds,
                                localMods = localMods,
                                onlineMods = onlineMods,
                                downloads = downloads,
                                onNavigate = viewModel::navigateTo,
                                onSelectQuickLoader = { loader ->
                                    viewModel.updateSettings { it.copy(selectedLoader = loader) }
                                    viewModel.fetchLoaderVersions(loader)
                                },
                                onLaunchGame = { viewModel.navigateTo(ScreenRoute.PLAY) },
                                onAutoOptimize = viewModel::autoOptimizeDevice,
                                onToggleBooster = { v -> viewModel.updateSettings { it.copy(performanceBoosterEnabled = v) } },
                                onToggleJavaEnabled = { v -> viewModel.updateSettings { it.copy(javaSettingsEnabled = v) } },
                                onChangeRamMb = { mb -> viewModel.updateSettings { it.copy(ramAllocationMb = mb) } },
                                formatBytes = formatBytes
                            )
                            ScreenRoute.PLAY -> PlayLauncherScreen(
                                settings = settings,
                                telemetry = telemetry,
                                launchPlan = launchPlan,
                                onNavigate = viewModel::navigateTo,
                                onLaunchSurface = viewModel::openGameSurface,
                                onAutoOptimize = viewModel::autoOptimizeDevice
                            )
                            ScreenRoute.VERSIONS -> VersionManagerScreen(
                                settings = settings,
                                versions = versions,
                                profiles = profiles,
                                loaderVersions = loaderVersions,
                                isLoading = versionsLoading,
                                error = versionsError,
                                onBack = { viewModel.navigateBack() },
                                onRefresh = viewModel::fetchOfficialVersions,
                                onFilterLoader = { loader -> viewModel.fetchLoaderVersions(loader) },
                                onInstallVersion = { v, loader, lv -> viewModel.installVersion(v, loader, lv) },
                                onSelectVersion = viewModel::selectVersion,
                                onRemoveVersion = viewModel::removeInstalledVersion,
                                onCreateProfile = viewModel::createProfile,
                                onDeleteProfile = viewModel::deleteProfile,
                                onNavigate = viewModel::navigateTo,
                                formatBytes = formatBytes
                            )
                            ScreenRoute.MODS -> ModManagerScreen(
                                settings = settings,
                                localMods = localMods,
                                onlineMods = onlineMods,
                                isLoading = modrinthLoading,
                                error = modrinthError,
                                onBack = { viewModel.navigateBack() },
                                onSearchOnline = { q -> viewModel.searchModrinth(q, "mod", settings.selectedLoader.modrinthSlug) },
                                onDownloadOnline = viewModel::downloadModrinthProject,
                                onToggleLocal = viewModel::toggleLocalMod,
                                onDeleteLocal = viewModel::deleteLocalMod,
                                onImportModUri = { uri -> viewModel.importFileFromSaf(uri, "mod") },
                                formatBytes = formatBytes
                            )
                            ScreenRoute.MODPACKS -> ContentBrowserScreen(
                                title = "Modpack Manager",
                                projectType = "modpack",
                                subtitle = "Live Modrinth Modpacks",
                                localFiles = localModpacks,
                                onlineProjects = onlineModpacks,
                                selectedShaderName = settings.selectedShaderName,
                                isLoading = modrinthLoading,
                                error = modrinthError,
                                onBack = { viewModel.navigateBack() },
                                onSearchOnline = { q -> viewModel.searchModrinth(q.ifBlank { "optimization" }, "modpack") },
                                onDownloadOnline = viewModel::downloadModrinthProject,
                                onImportUri = { uri -> viewModel.importFileFromSaf(uri, "modpack") },
                                onDeleteLocal = { f -> viewModel.deleteLocalFile(f, "modpack") },
                                formatBytes = formatBytes
                            )
                            ScreenRoute.RESOURCE_PACKS -> ContentBrowserScreen(
                                title = "Resource Packs",
                                projectType = "resourcepack",
                                subtitle = "Textures & 3D Packs",
                                localFiles = localResourcePacks,
                                onlineProjects = onlineResourcePacks,
                                selectedShaderName = settings.selectedShaderName,
                                isLoading = modrinthLoading,
                                error = modrinthError,
                                onBack = { viewModel.navigateBack() },
                                onSearchOnline = { q -> viewModel.searchModrinth(q.ifBlank { "faithful" }, "resourcepack") },
                                onDownloadOnline = viewModel::downloadModrinthProject,
                                onImportUri = { uri -> viewModel.importFileFromSaf(uri, "resourcepack") },
                                onDeleteLocal = { f -> viewModel.deleteLocalFile(f, "resourcepack") },
                                formatBytes = formatBytes
                            )
                            ScreenRoute.SHADERS -> ContentBrowserScreen(
                                title = "Shader Packs",
                                projectType = "shader",
                                subtitle = "Iris & OptiFine Shaders",
                                localFiles = localShaders,
                                onlineProjects = onlineShaders,
                                selectedShaderName = settings.selectedShaderName,
                                isLoading = modrinthLoading,
                                error = modrinthError,
                                onBack = { viewModel.navigateBack() },
                                onSearchOnline = { q -> viewModel.searchModrinth(q.ifBlank { "complementary" }, "shader") },
                                onDownloadOnline = viewModel::downloadModrinthProject,
                                onImportUri = { uri -> viewModel.importFileFromSaf(uri, "shader") },
                                onDeleteLocal = { f -> viewModel.deleteLocalFile(f, "shader") },
                                onSelectShader = { name -> viewModel.updateSettings { it.copy(selectedShaderName = name) } },
                                formatBytes = formatBytes
                            )
                            ScreenRoute.WORLDS -> WorldManagerScreen(
                                worlds = worlds,
                                onBack = { viewModel.navigateBack() },
                                onCreateWorld = viewModel::createWorldProfile,
                                onImportWorldZip = { uri -> viewModel.importFileFromSaf(uri, "world") },
                                onBackupWorld = viewModel::backupWorld,
                                onRenameWorld = viewModel::renameWorld,
                                onDeleteWorld = viewModel::deleteWorld,
                                formatBytes = formatBytes
                            )
                            ScreenRoute.SERVERS -> ServerManagerScreen(
                                servers = servers,
                                pingingIds = pingingServerIds,
                                onBack = { viewModel.navigateBack() },
                                onAddOrUpdate = viewModel::addOrUpdateServer,
                                onDelete = viewModel::deleteServer,
                                onPing = viewModel::pingServer,
                                onPingAll = viewModel::pingAllServers
                            )
                            ScreenRoute.PERFORMANCE -> PerformanceCenterScreen(
                                settings = settings,
                                telemetry = telemetry,
                                onBack = { viewModel.navigateBack() },
                                onAutoOptimize = viewModel::autoOptimizeDevice,
                                onApplyPreset = viewModel::applyPreset,
                                onUpdateSettings = viewModel::updateSettings,
                                onNavigate = viewModel::navigateTo
                            )
                            ScreenRoute.GRAPHICS -> GraphicsShadersScreen(
                                settings = settings,
                                telemetry = telemetry,
                                renderers = renderers,
                                onBack = { viewModel.navigateBack() },
                                onUpdateSettings = viewModel::updateSettings,
                                onNavigate = viewModel::navigateTo
                            )
                            ScreenRoute.JAVA -> JavaSettingsScreen(
                                settings = settings,
                                telemetry = telemetry,
                                abiProfile = viewModel.abiProfile,
                                runtimes = runtimes,
                                runtimeStorageBytes = runtimeStorageBytes,
                                runtimeProgress = runtimeProgress,
                                runtimeProgressText = runtimeProgressText,
                                discoveredAssets = discoveredRuntimeAssets,
                                discoveryLoading = runtimeDiscoveryLoading,
                                discoveryError = runtimeDiscoveryError,
                                downloadedBytes = runtimeDownloadedBytes,
                                totalBytes = runtimeTotalBytes,
                                speedBps = runtimeSpeedBps,
                                etaSeconds = runtimeEtaSec,
                                isDownloading = isRuntimeDownloading,
                                formatBytes = formatBytes,
                                formatEta = { sec -> viewModel.container.files.formatEta(sec) },
                                onBack = { viewModel.navigateBack() },
                                onUpdateSettings = viewModel::updateSettings,
                                onAutomaticJavaSetup = viewModel::runAutomaticJavaSetup,
                                onRefreshReleases = viewModel::fetchGitHubRuntimeReleases,
                                onInstallRemoteAsset = viewModel::installRemoteRuntime,
                                onCancelDownload = viewModel::cancelRuntimeDownload,
                                onImportJreZip = viewModel::importJreZip,
                                onRepairJre = viewModel::repairJreRuntime,
                                onDeleteJre = viewModel::deleteJreRuntime,
                                onRescanJre = viewModel::rescanJreRuntimes
                            )
                            ScreenRoute.DOWNLOADS -> DownloadManagerScreen(
                                downloads = downloads,
                                telemetry = telemetry,
                                maxConcurrency = settings.maxConcurrentDownloads,
                                onChangeConcurrency = { n -> viewModel.updateSettings { it.copy(maxConcurrentDownloads = n) } },
                                onBack = { viewModel.navigateBack() },
                                onPause = viewModel::pauseDownload,
                                onCancel = viewModel::cancelDownload,
                                onResumeOrRetry = viewModel::resumeOrRetryDownload,
                                onRemove = viewModel::removeDownload,
                                onPauseAll = viewModel::pauseAllDownloads,
                                onClearFinished = viewModel::clearFinishedDownloads,
                                formatBytes = formatBytes,
                                formatEta = { sec -> viewModel.container.files.formatEta(sec) }
                            )
                            ScreenRoute.CONTROLS -> {
                                val resolved = activeHudLayout ?: viewModel.activeHudLayout()
                                TouchControlsScreen(
                                    settings = settings,
                                    layouts = hudLayouts,
                                    activeLayout = resolved,
                                    conflicts = viewModel.container.hudLayoutEngine.detectConflicts(resolved),
                                    combos = pvpCombos,
                                    gamepadConfig = gamepadConfig,
                                    connectedDevices = connectedInputDevices,
                                    onBack = { viewModel.navigateBack() },
                                    onSelectLayout = viewModel::selectHudLayout,
                                    onCreateLayout = viewModel::createHudLayout,
                                    onDuplicateLayout = viewModel::duplicateHudLayout,
                                    onDeleteLayout = viewModel::deleteHudLayout,
                                    onMoveButton = viewModel::moveHudButton,
                                    onAddButton = viewModel::addHudButton,
                                    onUpdateButton = viewModel::updateHudButton,
                                    onDuplicateButton = viewModel::duplicateHudButton,
                                    onRemoveButton = viewModel::removeHudButton,
                                    onReset = viewModel::resetHudLayout,
                                    onExportLayout = viewModel::exportHudLayout,
                                    onImportLayout = viewModel::importHudLayout,
                                    onUpdateGamepad = viewModel::updateGamepadConfig,
                                    onScanDevices = viewModel::scanInputDevices,
                                    onOpenPvpStudio = { viewModel.navigateTo(ScreenRoute.PVP_STUDIO) },
                                    onUpdateSettings = viewModel::updateSettings
                                )
                            }
                            ScreenRoute.PVP_STUDIO -> PvpStudioScreen(
                                combos = pvpCombos,
                                execution = comboExecution,
                                serverProfiles = serverProfiles,
                                activeServerProfileId = activeServerProfileId,
                                servers = servers,
                                hudLayouts = hudLayouts,
                                onBack = { viewModel.navigateBack() },
                                onCreateCombo = viewModel::createPvpCombo,
                                onDeleteCombo = viewModel::deletePvpCombo,
                                onAddStep = viewModel::addComboStep,
                                onRemoveStep = viewModel::removeComboStep,
                                onDuplicateStep = viewModel::duplicateComboStep,
                                onMoveStep = viewModel::moveComboStep,
                                onRunCombo = viewModel::triggerPvpCombo,
                                onCancelCombo = viewModel::cancelPvpCombos,
                                onToggleManualMode = viewModel::toggleManualOnlyMode,
                                onStartRecording = viewModel::startComboRecording,
                                onRecordTap = viewModel::recordComboTap,
                                onStopRecording = viewModel::stopComboRecording,
                                onExportCombos = viewModel::exportPvpCombos,
                                onImportCombos = viewModel::importPvpCombos,
                                onUpsertServerProfile = viewModel::upsertServerProfile,
                                onDeleteServerProfile = viewModel::deleteServerProfile,
                                onActivateServerProfile = viewModel::activateServerProfile,
                                recommendTiming = viewModel.container.serverProfileStore::recommendTimingMultiplier
                            )
                            ScreenRoute.CRASH_DOCTOR -> CrashDoctorScreen(
                                diagnoses = viewModel.buildCrashDiagnoses(),
                                liveLogs = gameSessionState.liveLogs,
                                onBack = { viewModel.navigateBack() },
                                onNavigate = viewModel::navigateTo,
                                onClearLogs = {
                                    viewModel.clearLogs()
                                    viewModel.container.gameProcessEngine.clearSessionLogs()
                                }
                            )
                            ScreenRoute.SETTINGS -> SettingsScreen(
                                settings = settings,
                                authState = authState,
                                skinProfile = skinProfile,
                                skinLoading = skinLoading,
                                elyByBusy = elyByBusy,
                                logs = logs,
                                cacheSizeBytes = cacheSizeBytes,
                                onBack = { viewModel.navigateBack() },
                                onUpdateSettings = viewModel::updateSettings,
                                onClearCache = viewModel::clearCache,
                                onClearLogs = viewModel::clearLogs,
                                onExportSettings = viewModel::exportSettingsJson,
                                onRequestMicrosoftAuth = viewModel::requestMicrosoftSignIn,
                                onElyBySignIn = viewModel::signInWithElyBy,
                                onSaveOfflineProfile = viewModel::saveOfflineProfile,
                                onSignOut = viewModel::signOutAccount,
                                onFetchSkinProfile = viewModel::fetchSkinProfile,
                                onUploadSkinUri = viewModel::uploadSkinFromUri,
                                onNavigate = viewModel::navigateTo,
                                formatBytes = formatBytes
                            )
                            ScreenRoute.ABOUT -> AboutScreen(
                                telemetry = telemetry,
                                onBack = { viewModel.navigateBack() }
                            )
                        }
                    }
                }

                if (isWide) {
                    Row(modifier = Modifier.fillMaxSize()) {
                        GopalSidebarRail(
                            currentRoute = currentRoute,
                            onSelect = viewModel::navigateTo,
                            modifier = Modifier.fillMaxHeight()
                        )
                        Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                            GopalTopBar(
                                isFullscreen = isFullscreen,
                                activeDownloadCount = activeDownloadCount,
                                onNavigate = viewModel::navigateTo,
                                onToggleFullscreen = viewModel::toggleFullscreen,
                                compact = false
                            )
                            Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                                screenContent()
                            }
                        }
                    }
                } else {
                    Column(modifier = Modifier.fillMaxSize()) {
                        GopalTopBar(
                            isFullscreen = isFullscreen,
                            activeDownloadCount = activeDownloadCount,
                            onNavigate = viewModel::navigateTo,
                            onToggleFullscreen = viewModel::toggleFullscreen,
                            compact = true
                        )
                        Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                            screenContent()
                        }
                        GopalBottomBar(
                            currentRoute = currentRoute,
                            onSelect = viewModel::navigateTo,
                            modifier = Modifier.navigationBarsPadding()
                        )
                    }
                }
            }
        }
    }
}
