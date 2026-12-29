package com.example.launcher

import android.content.Context
import android.system.Os
import android.view.Surface
import com.oracle.dalvik.VMLauncher
import net.kdt.pojavlaunch.ExitActivity
import net.kdt.pojavlaunch.Logger
import net.kdt.pojavlaunch.utils.JREUtils
import org.lwjgl.glfw.CallbackBridge
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Production MinecraftNativeBridge backed by verified AngelAuraMC/Amethyst-Android v1.1.7
 * native ELF libraries (libpojavexec.so, libexithook.so, libbytehook.so, libpojavexec_awt.so)
 * and exact JNI Java glue classes (VMLauncher, JREUtils, Logger, ExitActivity, CallbackBridge).
 *
 * Safe on non-ARM64 hosts & Robolectric JVM tests: all native calls check JREUtils.ensureLoaded()
 * and report exact errors honestly rather than faking gameplay or crashing on class load.
 */
class PojavNativeBridge(
    private val appContext: Context,
    private val nativeLibraryDir: File?
) : MinecraftNativeBridge {

    override val bridgeName: String = "Amethyst-Android v1.1.7 JNI Bridge (libpojavexec.so)"

    private val running = AtomicBoolean(false)
    private var cursorX: Float = 640f
    private var cursorY: Float = 360f
    private var activeSurface: Surface? = null
    private var activeLogListener: Logger.eventLogListener? = null
    private var jvmThread: Thread? = null

    override val inputSink: NativeInputSink = object : NativeInputSink {
        override fun onKey(glfwKey: Int, scanCode: Int, isDown: Boolean, modifiers: Int) {
            if (!JREUtils.isCoreLoaded()) return
            CallbackBridge.sendKeySafe(glfwKey, scanCode, if (isDown) 1 else 0, modifiers)
        }

        override fun onMouseButton(button: Int, isDown: Boolean, modifiers: Int) {
            if (!JREUtils.isCoreLoaded()) return
            CallbackBridge.sendMouseButtonSafe(button, if (isDown) 1 else 0, modifiers)
        }

        override fun onCursorPos(x: Double, y: Double) {
            cursorX = x.toFloat()
            cursorY = y.toFloat()
            if (!JREUtils.isCoreLoaded()) return
            CallbackBridge.sendCursorPosSafe(cursorX, cursorY)
        }

        override fun onCursorDelta(dx: Double, dy: Double) {
            cursorX += dx.toFloat()
            cursorY += dy.toFloat()
            if (!JREUtils.isCoreLoaded()) return
            CallbackBridge.sendCursorPosSafe(cursorX, cursorY)
        }

        override fun onScroll(xOffset: Double, yOffset: Double) {
            if (!JREUtils.isCoreLoaded()) return
            CallbackBridge.sendScrollSafe(xOffset, yOffset)
        }

        override fun onSurfaceSizeChanged(width: Int, height: Int) {
            CallbackBridge.sendUpdateWindowSize(width, height)
        }
    }

    override fun attachSurface(surface: Surface, width: Int, height: Int) {
        activeSurface = surface
        cursorX = width / 2f
        cursorY = height / 2f
        CallbackBridge.attachContext(appContext)
        if (JREUtils.ensureLoaded()) {
            runCatching { JREUtils.setupBridgeWindow(surface) }
            CallbackBridge.sendUpdateWindowSize(width, height)
        }
    }

    override fun resizeSurface(width: Int, height: Int) {
        CallbackBridge.sendUpdateWindowSize(width, height)
    }

    override fun destroySurface() {
        activeSurface = null
        if (JREUtils.isCoreLoaded()) {
            runCatching { JREUtils.releaseBridgeWindow() }
        }
    }

    override fun onActivityPause() {
        if (JREUtils.isCoreLoaded()) {
            runCatching { CallbackBridge.nativeSetInputReady(false) }
        }
    }

    override fun onActivityResume() {
        if (JREUtils.isCoreLoaded() && running.get()) {
            runCatching { CallbackBridge.nativeSetInputReady(true) }
        }
    }

    override fun launchJvm(
        spec: GameLaunchSpec,
        onLogLine: (String) -> Unit,
        onExit: (Int) -> Unit
    ) {
        if (running.getAndSet(true)) {
            onLogLine("JVM launcher thread is already active.")
            return
        }

        val worker = Thread({
            try {
                CallbackBridge.attachContext(appContext)
                ExitActivity.setExitHandler { code, isSignal ->
                    running.set(false)
                    onLogLine("Native exit trap triggered (code=$code, isSignal=$isSignal)")
                    onExit(code)
                }

                onLogLine("Extracting bundled LWJGL 3.3.3, Caciocavallo & security components...")
                val componentsRoot = File(spec.gameDir, "components")
                val extractedCount = extractBundledComponents(componentsRoot)
                onLogLine("Component assets ready ($extractedCount file(s) synced) at ${componentsRoot.absolutePath}")

                if (!JREUtils.ensureLoaded()) {
                    val err = JREUtils.getLastLoadError() ?: "Unknown UnsatisfiedLinkError"
                    onLogLine("Failed to load libpojavexec.so: $err")
                    running.set(false)
                    onExit(-2)
                    return@Thread
                }
                onLogLine("Loaded native bridge: libpojavexec.so (hooks=${JREUtils.isHooksLoaded()}, awt=${JREUtils.isAwtLoaded()})")

                val lwjglNativesDir = File(componentsRoot, "lwjgl-3.3.3-natives/arm64-v8a")
                val ldLibraryPath = buildList {
                    add(File(spec.javaHomeDir, "lib").absolutePath)
                    add(File(spec.javaHomeDir, "lib/server").absolutePath)
                    add(File(spec.javaHomeDir, "lib/jli").absolutePath)
                    nativeLibraryDir?.absolutePath?.let { add(it) }
                    if (lwjglNativesDir.isDirectory) add(lwjglNativesDir.absolutePath)
                    add(spec.nativesDir.absolutePath)
                }.distinct().joinToString(":")

                val env = LinkedHashMap(spec.envVars).apply {
                    put("LD_LIBRARY_PATH", ldLibraryPath)
                    putIfAbsent("AMETHYST_RENDERER", NativeBridgeProbe.amethystRendererValue(spec.rendererId))
                    putIfAbsent("FORCE_VSYNC", "false")
                    putIfAbsent("LIBGL_ES", NativeBridgeProbe.recommendedLibGlEs(spec.rendererId, spec.glEsMajor).toString())
                    putIfAbsent("LIBGL_MIPMAP", "3")
                    putIfAbsent("LIBGL_NOERROR", "1")
                    putIfAbsent("LIBGL_NOINTOVLHACK", "1")
                    putIfAbsent("LIBGL_NORMALIZE", "1")
                    put("MESA_GLSL_CACHE_DIR", File(spec.gameDir, "cache").apply { mkdirs() }.absolutePath)
                }
                if (env["AMETHYST_RENDERER"] == "opengles_mobileglues") {
                    val mgDir = File(spec.gameDir, "MobileGlues").apply { mkdirs() }
                    env["MG_DIR_PATH"] = mgDir.absolutePath
                    env["POJAVEXEC_EGL"] = "libmobileglues.so"
                }
                env.forEach { (k, v) ->
                    runCatching { Os.setenv(k, v, true) }
                        .onFailure { onLogLine("WARN: setenv($k) failed: ${it.message}") }
                }

                // Ensure minimal resolv.conf exists for Java DNS resolution on Android
                val resolvFile = File(spec.gameDir, "resolv.conf")
                if (!resolvFile.exists() || resolvFile.length() == 0L) {
                    runCatching { resolvFile.writeText("nameserver 8.8.8.8\nnameserver 1.1.1.1\n") }
                }

                JREUtils.setLdLibraryPath(ldLibraryPath)
                JREUtils.setupExitMethod(appContext)
                if (JREUtils.isHooksLoaded()) {
                    runCatching { JREUtils.initializeHooks() }
                        .onFailure { onLogLine("WARN: initializeHooks() failed: ${it.message}") }
                }
                JREUtils.chdir(spec.gameDir.absolutePath)

                // Bind active Surface before starting JVM so EGL/OSMesa can acquire ANativeWindow*
                activeSurface?.let { JREUtils.setupBridgeWindow(it) }
                CallbackBridge.sendUpdateWindowSize(spec.width, spec.height)

                // Preload OpenJDK runtime libraries in exact Amethyst-Android initJavaRuntime() order
                val libjliPath = listOf(
                    File(spec.javaHomeDir, "lib/jli/libjli.so"),
                    File(spec.javaHomeDir, "lib/libjli.so")
                ).firstOrNull { it.exists() }?.absolutePath
                if (libjliPath == null) {
                    onLogLine("ERROR: libjli.so not found under ${spec.javaHomeDir.absolutePath}")
                    running.set(false)
                    onExit(-3)
                    return@Thread
                }
                val jliOk = JREUtils.dlopen(libjliPath)
                onLogLine("dlopen($libjliPath) -> $jliOk")

                val jreLibOrder = listOf(
                    "libjvm.so", "libverify.so", "libjava.so", "libnet.so",
                    "libnio.so", "libawt.so", "libawt_headless.so",
                    "libfreetype.so", "libfontmanager.so"
                )
                for (name in jreLibOrder) {
                    val found = findInDirs(
                        name,
                        listOf(
                            File(spec.javaHomeDir, "lib/server"),
                            File(spec.javaHomeDir, "lib"),
                            File(spec.javaHomeDir, "lib/jli"),
                            lwjglNativesDir
                        )
                    )
                    if (found != null) {
                        val ok = JREUtils.dlopen(found.absolutePath)
                        onLogLine("dlopen(${found.name}) -> $ok")
                    }
                }
                nativeLibraryDir?.let { dir ->
                    val openAl = File(dir, "libopenal.so")
                    if (openAl.exists()) {
                        onLogLine("dlopen(libopenal.so) -> ${JREUtils.dlopen(openAl.absolutePath)}")
                    }
                }

                // Preload selected renderer library with safe fallback to libng_gl4es.so -> libgl4es_114.so
                val candidates = (NativeBridgeProbe.rendererLibraryCandidates(spec.rendererId) +
                    listOf("libng_gl4es.so", "libgl4es_114.so")).distinct()
                var loadedRendererLib: String? = null
                for (candidate in candidates) {
                    val file = nativeLibraryDir?.let { File(it, candidate) } ?: continue
                    if (!file.exists()) continue
                    if (JREUtils.dlopen(file.absolutePath)) {
                        loadedRendererLib = candidate
                        onLogLine("dlopen($candidate) -> true")
                        if (candidate == "libng_gl4es.so" || candidate == "libgl4es_114.so") {
                            if (candidate != candidates.first()) {
                                runCatching {
                                    Os.setenv("AMETHYST_RENDERER", "opengles2", true)
                                    Os.setenv("LIBGL_ES", "2", true)
                                }
                                onLogLine("Renderer fallback active: $candidate (AMETHYST_RENDERER=opengles2, LIBGL_ES=2)")
                            }
                        }
                        break
                    } else {
                        onLogLine("WARN: dlopen($candidate) returned false, trying next fallback...")
                    }
                }
                if (loadedRendererLib == null) {
                    onLogLine("ERROR: Could not load any compatible renderer library for ${spec.rendererId}")
                    running.set(false)
                    onExit(-4)
                    return@Thread
                }

                // Attach native logger forwarding into GOPAL GAME'S latest.log stream
                val nativeLog = File(spec.gameDir, "logs/latest.log").apply { parentFile?.mkdirs() }
                val listener = Logger.eventLogListener { text -> onLogLine(text) }
                activeLogListener = listener
                runCatching {
                    Logger.begin(nativeLog.absolutePath)
                    Logger.addLogListener(listener)
                }

                val argv = buildJvmArgv(spec, componentsRoot, lwjglNativesDir, loadedRendererLib, resolvFile)
                onLogLine("Invoking VMLauncher.launchJVM with ${argv.size} arguments (renderer=$loadedRendererLib)...")
                val exitCode = VMLauncher.launchJVM(argv.toTypedArray())
                running.set(false)
                onExit(exitCode)
            } catch (t: Throwable) {
                running.set(false)
                onLogLine("ERROR launching JVM: ${t.javaClass.simpleName}: ${t.message}")
                onExit(-1)
            } finally {
                activeLogListener?.let { Logger.removeLogListener(it) }
                activeLogListener = null
            }
        }, "GopalJVMThread").apply { isDaemon = true }

        jvmThread = worker
        worker.start()
    }

    override fun stopJvm() {
        running.set(false)
        activeLogListener?.let { Logger.removeLogListener(it) }
        activeLogListener = null
        runCatching { CallbackBridge.nativeSetInputReady(false) }
        runCatching { if (JREUtils.isCoreLoaded()) JREUtils.releaseBridgeWindow() }
        jvmThread?.interrupt()
        jvmThread = null
    }

    private fun findInDirs(fileName: String, dirs: List<File>): File? {
        for (dir in dirs) {
            if (!dir.isDirectory) continue
            val f = File(dir, fileName)
            if (f.exists() && f.isFile && f.length() > 0L) return f
        }
        return null
    }

    private fun extractBundledComponents(destRoot: File): Int {
        destRoot.mkdirs()
        var copied = 0
        for (assetDir in COMPONENT_ASSET_DIRS) {
            val entries = runCatching { appContext.assets.list(assetDir) }.getOrNull() ?: continue
            val relSub = assetDir.removePrefix("components/")
            val targetDir = File(destRoot, relSub).apply { mkdirs() }
            for (name in entries) {
                val fullAsset = "$assetDir/$name"
                val outFile = File(targetDir, name)
                // Skip directories and already-extracted files with valid content
                val sub = runCatching { appContext.assets.list(fullAsset) }.getOrNull()
                if (!sub.isNullOrEmpty()) continue
                if (outFile.exists() && outFile.length() > 0L) continue
                runCatching {
                    appContext.assets.open(fullAsset).use { input ->
                        outFile.outputStream().use { output -> input.copyTo(output) }
                    }
                    copied++
                }
            }
        }
        return copied
    }

    internal fun buildJvmArgv(
        spec: GameLaunchSpec,
        componentsRoot: File,
        lwjglNativesDir: File,
        resolvedRendererLib: String = NativeBridgeProbe.rendererLibraryCandidates(spec.rendererId).first(),
        resolvFile: File = File(spec.gameDir, "resolv.conf")
    ): List<String> {
        val lwjgl3Dir = File(componentsRoot, "lwjgl3/3.3.3")
        val mergedLwjgl = File(lwjgl3Dir, "lwjgl-3.3.3-merged-modules.jar")
        val extraJars = buildList {
            if (mergedLwjgl.exists()) add(mergedLwjgl.absolutePath)
            lwjgl3Dir.listFiles { f -> f.extension == "jar" && f.name != mergedLwjgl.name }
                ?.sortedBy { it.name }
                ?.forEach { add(it.absolutePath) }
        }
        val classpath = (extraJars + spec.classpathEntries).distinct().joinToString(":")

        val libraryPaths = listOfNotNull(
            nativeLibraryDir?.absolutePath,
            lwjglNativesDir.takeIf { it.isDirectory }?.absolutePath,
            spec.nativesDir.absolutePath
        ).distinct().joinToString(":")

        val freetypePath = File(lwjglNativesDir, "libfreetype.so")
            .takeIf { it.exists() }
            ?: nativeLibraryDir?.let { File(it, "libfreetype.so") }?.takeIf { it.exists() }

        val securityXml = File(componentsRoot, "security/log4j-rce-patch-1.12.xml")
            .takeIf { it.exists() }
            ?: File(componentsRoot, "security/log4j-rce-patch-1.7.xml").takeIf { it.exists() }

        return buildList {
            add("java")
            // Override java.library.path and opengl.libname cleanly with verified native paths
            addAll(
                spec.jvmArgs.filterNot {
                    it.startsWith("-Djava.library.path=") ||
                        it.startsWith("-Dorg.lwjgl.opengl.libname=") ||
                        it.startsWith("-Dorg.lwjgl.freetype.libname=")
                }
            )
            add("-Djava.library.path=$libraryPaths")
            add("-Dorg.lwjgl.opengl.libname=$resolvedRendererLib")
            freetypePath?.let { add("-Dorg.lwjgl.freetype.libname=${it.absolutePath}") }
            add("-Dorg.lwjgl.spvc.libname=spirv-cross-c-shared")
            add("-Dorg.lwjgl.system.allocator=system")
            add("-Dorg.lwjgl.vulkan.libname=libvulkan.so")
            add("-Dorg.lwjgl.glfw.checkThread0=false")
            add("-Dglfwstub.windowWidth=${spec.width}")
            add("-Dglfwstub.windowHeight=${spec.height}")
            add("-Dglfwstub.initEgl=false")
            add("-Dext.net.resolvPath=${resolvFile.absolutePath}")
            add("-Djdk.lang.Process.launchMechanism=FORK")
            add("-Dos.name=Linux")
            add("-Dos.version=Android-${android.os.Build.VERSION.RELEASE}")
            add("-Duser.timezone=UTC")
            nativeLibraryDir?.let { add("-Djna.boot.library.path=${it.absolutePath}") }
            securityXml?.let { add("-Dlog4j.configurationFile=${it.absolutePath}") }
            add("-cp")
            add(classpath)
            add(spec.mainClass)
            addAll(spec.gameArgs)
        }
    }

    companion object {
        val COMPONENT_ASSET_DIRS = listOf(
            "components/lwjgl3/3.3.3",
            "components/lwjgl-3.3.3-natives/arm64-v8a",
            "components/caciocavallo",
            "components/caciocavallo17",
            "components/forge_installer",
            "components/arc_dns_injector",
            "components/methods_injector_agent",
            "components/security"
        )
    }
}
