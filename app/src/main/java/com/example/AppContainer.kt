package com.example

import android.content.Context
import com.example.downloads.DownloadEngine
import com.example.installer.MinecraftInstaller
import com.example.launcher.MicrosoftAuthClient
import com.example.modmanager.ModScanner
import com.example.modmanager.ModrinthApiClient
import com.example.performance.DeviceTelemetryMonitor
import com.example.runtime.JavaRuntimeManager
import com.example.storage.LauncherDatabase
import com.example.storage.LauncherFiles
import com.example.storage.LauncherPreferences
import com.example.versionmanager.MojangApiClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import okhttp3.OkHttpClient
import java.io.File
import java.util.concurrent.TimeUnit

class AppContainer(
    context: Context,
    getMaxConcurrency: () -> Int,
    onLog: (String, String, String) -> Unit,
    onDownloadComplete: (String, File) -> Unit,
    onVersionInstalled: (String) -> Unit
) {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val okHttp: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    val files = LauncherFiles(context)
    val database = LauncherDatabase.getInstance(context)
    val dao = database.dao()
    val preferences = LauncherPreferences(context)
    val telemetryMonitor = DeviceTelemetryMonitor(context, files)
    val javaRuntimeManager = JavaRuntimeManager(files, context)
    val gitHubRuntimeClient = com.example.runtime.GitHubRuntimeClient(okHttp)
    val mojangApi = MojangApiClient(okHttp, files, javaRuntimeManager)
    val modrinthApi = ModrinthApiClient(okHttp)
    val modScanner = ModScanner(files)
    val authClient = MicrosoftAuthClient(okHttp)
    val elyByAuthClient = com.example.launcher.ElyByAuthClient(okHttp)
    val skinManager = com.example.launcher.SkinManager(okHttp)
    val configsDir: File = File(context.filesDir, "gopal_configs").apply { mkdirs() }
    val bundledComponentAssets: Set<String> = buildSet {
        val dirs = listOf(
            "components/lwjgl3/3.3.3",
            "components/lwjgl3/3.4.1",
            "components/caciocavallo",
            "components/caciocavallo17",
            "components/forge_installer",
            "components/arc_dns_injector",
            "components/methods_injector_agent",
            "components/security"
        )
        dirs.forEach { dir ->
            runCatching {
                context.assets.list(dir)?.forEach { entry -> add("$dir/$entry") }
            }
        }
    }
    val pojavNativeBridge = com.example.launcher.PojavNativeBridge(
        appContext = context.applicationContext,
        nativeLibraryDir = context.applicationInfo.nativeLibraryDir?.let { File(it) }
    )
    val gameProcessEngine = com.example.launcher.GameProcessEngine(
        files = files,
        nativeLibraryDir = context.applicationInfo.nativeLibraryDir?.let { File(it) },
        scope = appScope,
        nativeBridge = pojavNativeBridge,
        bundledAssetPaths = bundledComponentAssets,
        onAppLog = onLog
    )
    val hudLayoutEngine = com.example.controls.HudLayoutEngine(configsDir)
    val macroComboEngine = com.example.controls.MacroComboEngine(
        configDir = configsDir,
        inputBridge = gameProcessEngine.inputBridge,
        scope = appScope
    )
    val serverProfileStore = com.example.controls.ServerControlProfileStore(configsDir)
    val gamepadConfigStore = com.example.controls.GamepadConfigStore(configsDir)
    val downloadEngine = DownloadEngine(
        okHttp = okHttp,
        dao = dao,
        files = files,
        scope = appScope,
        onLog = onLog,
        onCategoryComplete = onDownloadComplete
    )
    val minecraftInstaller = MinecraftInstaller(
        okHttp = okHttp,
        mojangApi = mojangApi,
        dao = dao,
        files = files,
        scope = appScope,
        getMaxConcurrency = getMaxConcurrency,
        onLog = onLog,
        onVersionFinished = onVersionInstalled
    )
}
