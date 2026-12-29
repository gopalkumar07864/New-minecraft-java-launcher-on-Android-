package com.example.launcher

import android.view.Surface
import com.example.core.AuthAccountState
import com.example.core.DeviceTelemetry
import com.example.core.JavaRuntimeInfo
import com.example.core.LauncherSettingsState
import com.example.performance.PerformanceOptimizer
import com.example.runtime.RuntimeArchitecture
import com.example.storage.LauncherFiles
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class GameSessionPhase {
    IDLE,
    PREPARING,
    PREFLIGHT_FAILED,
    NATIVE_BRIDGE_MISSING,
    LAUNCHING_JVM,
    RUNNING,
    PAUSED,
    EXITED,
    ERROR
}

data class GameSessionState(
    val phase: GameSessionPhase = GameSessionPhase.IDLE,
    val statusHeadline: String = "Idle",
    val detailMessage: String = "",
    val exitCode: Int? = null,
    val bridgeName: String? = null,
    val launchSpec: GameLaunchSpec? = null,
    val bridgeAudit: NativeBridgeAudit? = null,
    val logFilePath: String = "",
    val liveLogs: List<String> = emptyList(),
    val versionInstalled: Boolean = false,
    val runtimeInstalled: Boolean = false,
    val missingItems: List<String> = emptyList()
)

/**
 * Orchestrates the real Minecraft Java launch pipeline:
 * 1. Validates version installation marker, classpath, assets, and installed Android OpenJDK runtime.
 * 2. Audits real native ELF bridge libraries (libpojavexec.so, renderer .so, LWJGL3/GLFW, libjli/libjvm).
 * 3. Builds exact JAVA_HOME, LD_LIBRARY_PATH, LIBGL_ES, POJAV_RENDERER, JVM args, and game args.
 * 4. Persists timestamped session diagnostics to filesDir/gopal_minecraft/logs/latest.log.
 * 5. Invokes an attached MinecraftNativeBridge when present — or surfaces exact actionable missing
 *    components when absent (never simulates or fakes gameplay).
 */
class GameProcessEngine(
    private val files: LauncherFiles,
    private val nativeLibraryDir: File?,
    private val scope: CoroutineScope,
    val inputBridge: GameInputBridge = GameInputBridge(),
    private var nativeBridge: MinecraftNativeBridge? = null,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val bundledAssetPaths: Set<String> = emptySet(),
    private val onAppLog: (String, String, String) -> Unit = { _, _, _ -> }
) {
    private val lock = Any()
    private val logLines = ArrayDeque<String>(MAX_LIVE_LOG_LINES)
    private val timeFormat = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)

    private val _state = MutableStateFlow(
        GameSessionState(logFilePath = latestLogFile().absolutePath)
    )
    val state: StateFlow<GameSessionState> = _state.asStateFlow()

    val hasActiveNativeBridge: Boolean get() = nativeBridge != null

    fun registerNativeBridge(bridge: MinecraftNativeBridge?) {
        nativeBridge = bridge
        inputBridge.attachNativeSink(bridge?.inputSink)
        _state.update { it.copy(bridgeName = bridge?.bridgeName) }
        appendLog(
            "INFO",
            "Bridge",
            if (bridge != null) "Connected native bridge: ${bridge.bridgeName}"
            else "No native bridge attached"
        )
    }

    fun latestLogFile(): File = File(files.logsDir, "latest.log")

    fun buildLaunchSpec(
        settings: LauncherSettingsState,
        telemetry: DeviceTelemetry,
        auth: AuthAccountState,
        width: Int,
        height: Int
    ): GameLaunchSpec {
        val abiProfile = RuntimeArchitecture.detectCurrentDevice()
        val javaHomeDir = files.javaRuntimeDir(settings.selectedJavaMajor, abiProfile.processAbi)
        val nativesDir = files.versionNativesDir(settings.selectedVersionId)
        val versionJar = files.versionClientJar(settings.selectedVersionId)
        val markerFile = files.versionCompleteMarker(settings.selectedVersionId)
        val markerJson = if (markerFile.exists()) {
            runCatching { JSONObject(markerFile.readText()) }.getOrNull()
        } else {
            null
        }

        val mainClass = markerJson?.optString("mainClass")
            ?.takeIf { it.isNotBlank() }
            ?: "net.minecraft.client.main.Main"
        val assetIndexId = markerJson?.optString("assetIndexId")
            ?.takeIf { it.isNotBlank() }
            ?: settings.selectedVersionId

        val classpathEntries = buildList {
            val cpArr = markerJson?.optJSONArray("classpath") ?: JSONArray()
            for (i in 0 until cpArr.length()) {
                val rel = cpArr.optString(i)
                if (rel.isNotBlank()) add(File(files.rootDir, rel).absolutePath)
            }
            if (isEmpty()) add(versionJar.absolutePath)
        }

        val jvmRaw = settings.jvmArgs.ifBlank {
            PerformanceOptimizer.buildOptimizedJvmArgs(
                settings.ramAllocationMb,
                settings.selectedJavaMajor,
                telemetry,
                settings.activePreset,
                settings.experimentalFlags
            )
        }
        val glEsMajor = if (telemetry.glEsVersion.startsWith("3")) 3 else 2
        val effectiveLibGlEs = NativeBridgeProbe.recommendedLibGlEs(settings.selectedRendererId, glEsMajor)
        val rendererEnv = NativeBridgeProbe.rendererEnvValue(settings.selectedRendererId)
        val amethystRenderer = NativeBridgeProbe.amethystRendererValue(settings.selectedRendererId)
        val resolvedRendererLib = NativeBridgeProbe.rendererLibraryCandidates(settings.selectedRendererId)
            .firstOrNull { candidate -> nativeLibraryDir?.let { File(it, candidate).exists() } == true }
            ?: NativeBridgeProbe.rendererLibraryCandidates(settings.selectedRendererId).first()
        val ldLibPath = listOfNotNull(
            File(javaHomeDir, "lib").absolutePath,
            File(javaHomeDir, "lib/server").absolutePath,
            File(javaHomeDir, "lib/jli").absolutePath,
            nativesDir.absolutePath,
            nativeLibraryDir?.absolutePath
        ).distinct().joinToString(":")

        val jvmArgs = buildList {
            addAll(jvmRaw.split(Regex("\\s+")).filter { it.isNotBlank() })
            add("-Djava.library.path=${nativesDir.absolutePath}")
            add("-Dorg.lwjgl.opengl.libname=$resolvedRendererLib")
            add("-Dorg.lwjgl.system.allocator=system")
            add("-Dorg.lwjgl.util.NoChecks=true")
            add("-Dorg.lwjgl.vulkan.libname=libvulkan.so")
            add("-Djdk.lang.Process.launchMechanism=FORK")
            add("-Dminecraft.launcher.brand=GOPAL_GAMES")
            add("-Dminecraft.launcher.version=1.0.0")
            add("-Dfml.earlyprogresswindow=false")
            add("-Dloader.disable_forked_guis=true")
            add("-Dlog4j2.formatMsgNoLookups=true")
            add("-Duser.home=${files.rootDir.absolutePath}")
            add("-Djava.home=${javaHomeDir.absolutePath}")
            add("-Djava.io.tmpdir=${files.cacheDir.absolutePath}")
        }

        val gameArgs = listOf(
            "--version", settings.selectedVersionId,
            "--gameDir", files.rootDir.absolutePath,
            "--assetsDir", files.assetsDir.absolutePath,
            "--assetIndex", assetIndexId,
            "--username", auth.playerName.takeIf { auth.isSignedIn && it.isNotBlank() } ?: "Player",
            "--uuid", auth.uuid.ifBlank { "00000000-0000-0000-0000-000000000000" },
            "--accessToken", if (auth.accountType == "microsoft") "REDACTED_MS_TOKEN" else "0",
            "--userType", if (auth.accountType == "microsoft") "msa" else "legacy",
            "--width", width.coerceAtLeast(320).toString(),
            "--height", height.coerceAtLeast(180).toString()
        )

        val envVars = linkedMapOf(
            "JAVA_HOME" to javaHomeDir.absolutePath,
            "LD_LIBRARY_PATH" to ldLibPath,
            "LIBGL_ES" to effectiveLibGlEs.toString(),
            "LIBGL_MIPMAP" to "3",
            "LIBGL_NOERROR" to "1",
            "LIBGL_NOINTOVLHACK" to "1",
            "LIBGL_NORMALIZE" to "1",
            "FORCE_VSYNC" to "false",
            "AMETHYST_RENDERER" to amethystRenderer,
            "POJAV_RENDERER" to rendererEnv,
            "POJAV_NATIVEDIR" to (nativeLibraryDir?.absolutePath ?: nativesDir.absolutePath),
            "MOD_ANDROID_RUNTIME" to javaHomeDir.absolutePath,
            "HOME" to files.rootDir.absolutePath,
            "TMPDIR" to files.cacheDir.absolutePath
        ).apply {
            when (settings.selectedRendererId.lowercase()) {
                "mobileglues" -> {
                    put("POJAVEXEC_EGL", "libmobileglues.so")
                    put("MG_DIR_PATH", File(files.rootDir, "MobileGlues").absolutePath)
                }
                "angle" -> {
                    put("LIBGL_GLES", "libGLESv2_angle.so")
                    put("POJAVEXEC_EGL", "libEGL_angle.so")
                }
                "zink" -> {
                    put("GALLIUM_DRIVER", "zink")
                    if (nativeLibraryDir?.let { File(it, "libEGL_mesa.so").exists() } == true) {
                        put("POJAVEXEC_EGL", "libEGL_mesa.so")
                    }
                }
            }
        }

        return GameLaunchSpec(
            versionId = settings.selectedVersionId,
            loaderName = settings.selectedLoader.displayName,
            mainClass = mainClass,
            javaMajor = settings.selectedJavaMajor,
            processAbi = abiProfile.processAbi,
            javaHomeDir = javaHomeDir,
            gameDir = files.rootDir,
            assetsDir = files.assetsDir,
            assetIndexId = assetIndexId,
            nativesDir = nativesDir,
            clientJar = versionJar,
            classpathEntries = classpathEntries,
            rendererId = settings.selectedRendererId,
            rendererEnvLibName = rendererEnv,
            glEsMajor = glEsMajor,
            width = width.coerceAtLeast(320),
            height = height.coerceAtLeast(180),
            ramMb = settings.ramAllocationMb,
            jvmArgs = jvmArgs,
            gameArgs = gameArgs,
            envVars = envVars
        )
    }

    fun prepareAndLaunch(
        settings: LauncherSettingsState,
        telemetry: DeviceTelemetry,
        auth: AuthAccountState,
        runtimes: List<JavaRuntimeInfo>,
        surface: Surface,
        width: Int,
        height: Int
    ) {
        scope.launch(ioDispatcher) {
            startNewLogSession(settings.selectedVersionId, settings.selectedRendererId)
            val spec = buildLaunchSpec(settings, telemetry, auth, width, height)
            val markerFile = files.versionCompleteMarker(settings.selectedVersionId)
            val markerJson = if (markerFile.exists()) {
                runCatching { JSONObject(markerFile.readText()) }.getOrNull()
            } else {
                null
            }
            val versionInstalled = markerJson?.optBoolean("complete", false) == true &&
                spec.clientJar.exists() &&
                files.assetIndexFile(spec.assetIndexId).exists()

            val rtInfo = runtimes.firstOrNull { it.majorVersion == settings.selectedJavaMajor }
            val runtimeInstalled = rtInfo?.isInstalled == true && rtInfo.isCompatible

            val audit = NativeBridgeProbe.audit(
                nativeLibraryDir = nativeLibraryDir,
                javaHomeDir = spec.javaHomeDir,
                versionNativesDir = spec.nativesDir,
                rendererId = spec.rendererId,
                bundledAssetPaths = bundledAssetPaths
            )

            appendLog("INFO", "Launch", "MC=${spec.versionId} loader=${spec.loaderName} mainClass=${spec.mainClass}")
            appendLog("INFO", "Launch", "ABI=${spec.processAbi} JAVA_HOME=${spec.javaHomeDir.absolutePath}")
            appendLog("INFO", "Launch", "Surface=${spec.width}x${spec.height} GLES=${spec.glEsMajor} LIBGL_ES=${spec.envVars["LIBGL_ES"]} AMETHYST_RENDERER=${spec.envVars["AMETHYST_RENDERER"]} POJAV_RENDERER=${spec.rendererEnvLibName} FORCE_VSYNC=${spec.envVars["FORCE_VSYNC"]}")
            appendLog("INFO", "Launch", "POJAVEXEC_EGL=${spec.envVars["POJAVEXEC_EGL"] ?: "default"} LIBGL_GLES=${spec.envVars["LIBGL_GLES"] ?: "default"} opengl.libname=${spec.jvmArgs.firstOrNull { it.startsWith("-Dorg.lwjgl.opengl.libname=") } ?: "unset"}")
            appendLog("INFO", "Launch", "Classpath entries=${spec.classpathEntries.size} versionComplete=$versionInstalled runtimeInstalled=$runtimeInstalled")

            val missing = mutableListOf<String>()
            if (!versionInstalled) {
                missing += "Minecraft ${spec.versionId} full installation (client JAR + libraries + assets)"
            }
            if (!runtimeInstalled) {
                missing += "Verified Java ${spec.javaMajor} (${spec.processAbi}) runtime"
            }
            audit.missingRequired.forEach { missing += "${it.displayName} (${it.fileName})" }

            val bridge = nativeBridge
            if (bridge == null || !audit.isReadyToRenderMinecraft) {
                val phase = if (!audit.isReadyToRenderMinecraft || bridge == null) {
                    GameSessionPhase.NATIVE_BRIDGE_MISSING
                } else {
                    GameSessionPhase.PREFLIGHT_FAILED
                }
                val headline = if (bridge == null && audit.isReadyToRenderMinecraft) {
                    "Native Bridge Not Registered"
                } else {
                    "Native Rendering Bridge Missing"
                }
                val detail = if (!audit.isReadyToRenderMinecraft) {
                    audit.summary
                } else {
                    "Shared libraries were found, but no MinecraftNativeBridge implementation is wired to launch ${spec.mainClass}."
                }
                appendLog("ERROR", "Bridge", detail)
                missing.forEach { appendLog("WARN", "Missing", it) }

                _state.update {
                    it.copy(
                        phase = phase,
                        statusHeadline = headline,
                        detailMessage = detail,
                        launchSpec = spec,
                        bridgeAudit = audit,
                        versionInstalled = versionInstalled,
                        runtimeInstalled = runtimeInstalled,
                        missingItems = missing,
                        logFilePath = latestLogFile().absolutePath
                    )
                }
                return@launch
            }

            if (!versionInstalled || !runtimeInstalled) {
                val detail = "Complete prerequisites before launching JVM: ${missing.joinToString("; ")}"
                appendLog("ERROR", "Preflight", detail)
                _state.update {
                    it.copy(
                        phase = GameSessionPhase.PREFLIGHT_FAILED,
                        statusHeadline = "Pre-Launch Requirements Missing",
                        detailMessage = detail,
                        launchSpec = spec,
                        bridgeAudit = audit,
                        versionInstalled = versionInstalled,
                        runtimeInstalled = runtimeInstalled,
                        missingItems = missing
                    )
                }
                return@launch
            }

            _state.update {
                it.copy(
                    phase = GameSessionPhase.LAUNCHING_JVM,
                    statusHeadline = "Starting Minecraft ${spec.versionId}...",
                    detailMessage = "Attaching ${bridge.bridgeName} and booting ${spec.mainClass}",
                    bridgeName = bridge.bridgeName,
                    launchSpec = spec,
                    bridgeAudit = audit,
                    versionInstalled = true,
                    runtimeInstalled = true,
                    missingItems = emptyList()
                )
            }

            try {
                bridge.attachSurface(surface, spec.width, spec.height)
                inputBridge.attachNativeSink(bridge.inputSink)
                inputBridge.updateSurfaceBounds(spec.width, spec.height)
                _state.update {
                    it.copy(
                        phase = GameSessionPhase.RUNNING,
                        statusHeadline = "Running MC ${spec.versionId}",
                        detailMessage = "${bridge.bridgeName} • ${spec.rendererId.uppercase()}"
                    )
                }
                bridge.launchJvm(
                    spec = spec,
                    onLogLine = { line -> appendLog("JVM", "Minecraft", line) },
                    onExit = { code ->
                        appendLog(if (code == 0) "INFO" else "ERROR", "JVM", "Process exited with code $code")
                        inputBridge.releaseAll()
                        inputBridge.attachNativeSink(null)
                        _state.update {
                            it.copy(
                                phase = if (code == 0) GameSessionPhase.EXITED else GameSessionPhase.ERROR,
                                statusHeadline = if (code == 0) "Game Closed" else "Minecraft Crashed (Exit $code)",
                                detailMessage = "Log saved to ${latestLogFile().absolutePath}",
                                exitCode = code
                            )
                        }
                    }
                )
            } catch (t: Throwable) {
                val msg = t.message ?: t::class.java.simpleName
                appendLog("ERROR", "JVM", "Failed to start native bridge: $msg")
                _state.update {
                    it.copy(
                        phase = GameSessionPhase.ERROR,
                        statusHeadline = "Renderer Initialization Failed",
                        detailMessage = msg
                    )
                }
            }
        }
    }

    fun onSurfaceResized(width: Int, height: Int) {
        if (width <= 0 || height <= 0) return
        nativeBridge?.resizeSurface(width, height)
    }

    fun onSurfaceDestroyed() {
        inputBridge.releaseAll()
        nativeBridge?.destroySurface()
    }

    fun onActivityPause() {
        inputBridge.releaseAll()
        nativeBridge?.onActivityPause()
        _state.update {
            if (it.phase == GameSessionPhase.RUNNING) it.copy(phase = GameSessionPhase.PAUSED) else it
        }
    }

    fun onActivityResume() {
        nativeBridge?.onActivityResume()
        _state.update {
            if (it.phase == GameSessionPhase.PAUSED) it.copy(phase = GameSessionPhase.RUNNING) else it
        }
    }

    fun stopSession() {
        inputBridge.releaseAll()
        inputBridge.attachNativeSink(null)
        runCatching { nativeBridge?.stopJvm() }
        appendLog("INFO", "Launch", "Game surface session closed")
        _state.update {
            it.copy(phase = GameSessionPhase.IDLE, statusHeadline = "Idle", detailMessage = "")
        }
    }

    fun appendLog(level: String, tag: String, message: String) {
        val ts = timeFormat.format(Date())
        val line = "[$ts] [$level/$tag]: $message"
        synchronized(lock) {
            if (logLines.size >= MAX_LIVE_LOG_LINES) {
                logLines.removeFirst()
            }
            logLines.addLast(line)
            _state.update { it.copy(liveLogs = logLines.toList()) }
        }
        runCatching {
            val file = latestLogFile()
            file.parentFile?.mkdirs()
            file.appendText(line + "\n")
        }
        onAppLog(if (level == "JVM") "INFO" else level, tag, message)
    }

    fun clearSessionLogs() {
        synchronized(lock) {
            logLines.clear()
            _state.update { it.copy(liveLogs = emptyList()) }
        }
        runCatching { latestLogFile().writeText("") }
    }

    private fun startNewLogSession(versionId: String, rendererId: String) {
        synchronized(lock) {
            logLines.clear()
            _state.update { it.copy(liveLogs = emptyList()) }
        }
        runCatching {
            val file = latestLogFile()
            file.parentFile?.mkdirs()
            file.writeText("=== GOPAL GAME'S Launch Session | MC $versionId | Renderer $rendererId ===\n")
        }
    }

    companion object {
        const val MAX_LIVE_LOG_LINES = 160
    }
}
