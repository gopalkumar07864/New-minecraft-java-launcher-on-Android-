package com.example

import android.content.Context
import android.view.KeyEvent
import android.view.Surface
import androidx.test.core.app.ApplicationProvider
import com.example.core.AuthAccountState
import com.example.core.DeviceTelemetry
import com.example.core.JavaRuntimeInfo
import com.example.core.LauncherSettingsState
import com.example.core.LoaderType
import com.example.core.RuntimeStatusKind
import com.example.launcher.GameInputBridge
import com.example.launcher.GameLaunchSpec
import com.example.launcher.GameProcessEngine
import com.example.launcher.GameSessionPhase
import com.example.launcher.GlfwCodes
import com.example.launcher.MinecraftNativeBridge
import com.example.launcher.NativeBridgeProbe
import com.example.launcher.NativeInputSink
import com.example.storage.LauncherFiles
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class GameLaunchPipelineTest {

    private class RecordingInputSink : NativeInputSink {
        val events = mutableListOf<String>()
        override fun onKey(glfwKey: Int, scanCode: Int, isDown: Boolean, modifiers: Int) {
            events += "KEY:$glfwKey:$isDown:mod=$modifiers"
        }
        override fun onMouseButton(button: Int, isDown: Boolean, modifiers: Int) {
            events += "MOUSE:$button:$isDown:mod=$modifiers"
        }
        override fun onCursorPos(x: Double, y: Double) {
            events += "POS:${x.toInt()},${y.toInt()}"
        }
        override fun onCursorDelta(dx: Double, dy: Double) {
            events += "DELTA:${dx.toInt()},${dy.toInt()}"
        }
        override fun onScroll(xOffset: Double, yOffset: Double) {
            events += "SCROLL:${xOffset.toInt()},${yOffset.toInt()}"
        }
        override fun onSurfaceSizeChanged(width: Int, height: Int) {
            events += "RESIZE:${width}x$height"
        }
    }

    @Test
    fun `input bridge dispatches real key down up mouse buttons camera deltas and sneak latch`() {
        val bridge = GameInputBridge()
        val sink = RecordingInputSink()

        // Without native sink attached, events are counted as dropped (never falsely delivered)
        bridge.sendControlAction("KEY_W", isDown = true)
        assertTrue(GlfwCodes.KEY_W in bridge.state.value.heldKeys)
        assertEquals(0L, bridge.state.value.deliveredEventCount)
        assertEquals(1L, bridge.state.value.droppedEventCount)
        bridge.sendControlAction("KEY_W", isDown = false)
        assertFalse(GlfwCodes.KEY_W in bridge.state.value.heldKeys)

        // Attach real native sink
        bridge.attachNativeSink(sink)
        bridge.updateSurfaceBounds(1920, 1080)

        // Press & hold W, Space, Attack (LMB), Use (RMB), Inventory (E)
        bridge.sendControlAction("KEY_W", isDown = true)
        bridge.sendControlAction("KEY_SPACE", isDown = true)
        bridge.sendControlAction("BTN_LEFT", isDown = true)
        bridge.sendControlAction("BTN_RIGHT", isDown = true)
        bridge.sendControlAction("KEY_E", isDown = true)
        bridge.sendCameraDelta(24f, -12f)
        bridge.toggleSneakLatch()
        assertTrue(bridge.state.value.isSneakLatched)
        assertTrue(GlfwCodes.KEY_LEFT_SHIFT in bridge.state.value.heldKeys)

        // Android hardware KeyEvent forwarding
        val downA = KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_A)
        val upA = KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_A)
        assertTrue(bridge.sendAndroidKeyEvent(downA))
        assertTrue(bridge.sendAndroidKeyEvent(upA))

        assertTrue(sink.events.any { it == "KEY:${GlfwCodes.KEY_W}:true:mod=0" })
        assertTrue(sink.events.any { it == "KEY:${GlfwCodes.KEY_SPACE}:true:mod=0" })
        assertTrue(sink.events.any { it == "MOUSE:${GlfwCodes.MOUSE_BUTTON_LEFT}:true:mod=0" })
        assertTrue(sink.events.any { it == "MOUSE:${GlfwCodes.MOUSE_BUTTON_RIGHT}:true:mod=0" })
        assertTrue(sink.events.any { it == "KEY:${GlfwCodes.KEY_E}:true:mod=0" })
        assertTrue(sink.events.any { it == "DELTA:24,-12" })
        assertTrue(sink.events.any { it == "KEY:${GlfwCodes.KEY_LEFT_SHIFT}:true:mod=1" })
        assertTrue(sink.events.any { it == "KEY:${GlfwCodes.KEY_A}:true:mod=1" })
        assertTrue(sink.events.any { it == "KEY:${GlfwCodes.KEY_A}:false:mod=1" })

        // releaseAll clears every held key and mouse button
        bridge.releaseAll()
        assertTrue(bridge.state.value.heldKeys.isEmpty())
        assertTrue(bridge.state.value.heldMouseButtons.isEmpty())
        assertFalse(bridge.state.value.isSneakLatched)
    }

    @Test
    fun `native bridge probe reports exact missing libs and detects present libs`() {
        val tempRoot = kotlin.io.path.createTempDirectory("gopal_bridge_probe").toFile()
        try {
            val nativeLibDir = File(tempRoot, "nativeLibs").apply { mkdirs() }
            val javaHome = File(tempRoot, "java21").apply { mkdirs() }
            val natives = File(tempRoot, "mcNatives").apply { mkdirs() }

            val missingAudit = NativeBridgeProbe.audit(
                nativeLibraryDir = nativeLibDir,
                javaHomeDir = javaHome,
                versionNativesDir = natives,
                rendererId = "gl4es"
            )
            assertFalse(missingAudit.isReadyToRenderMinecraft)
            assertEquals(5, missingAudit.missingRequired.size)
            assertTrue(missingAudit.summary.contains("libpojavexec.so"))

            // Populate real non-empty placeholder files to verify detection logic
            File(nativeLibDir, "libpojavexec.so").writeBytes(ByteArray(32) { 1 })
            File(nativeLibDir, "libglfw.so").writeBytes(ByteArray(32) { 2 })
            File(nativeLibDir, "libgl4es_114.so").writeBytes(ByteArray(32) { 3 })
            File(javaHome, "lib").mkdirs()
            File(javaHome, "lib/libjli.so").writeBytes(ByteArray(32) { 4 })
            File(javaHome, "lib/server").mkdirs()
            File(javaHome, "lib/server/libjvm.so").writeBytes(ByteArray(32) { 5 })

            val readyAudit = NativeBridgeProbe.audit(
                nativeLibraryDir = nativeLibDir,
                javaHomeDir = javaHome,
                versionNativesDir = natives,
                rendererId = "gl4es"
            )
            assertTrue(readyAudit.isReadyToRenderMinecraft)
            assertTrue(readyAudit.missingRequired.isEmpty())
        } finally {
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun `game process engine builds valid spec writes latest log and reports missing bridge honestly`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val files = LauncherFiles(context)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val emptyNativeDir = File(context.cacheDir, "test_empty_native_libs_${System.nanoTime()}").apply { mkdirs() }

        val engine = GameProcessEngine(
            files = files,
            nativeLibraryDir = emptyNativeDir,
            scope = scope,
            ioDispatcher = Dispatchers.Unconfined
        )

        val settings = LauncherSettingsState(
            selectedVersionId = "1.21.4",
            selectedLoader = LoaderType.VANILLA,
            selectedJavaMajor = 21,
            ramAllocationMb = 1536,
            selectedRendererId = "mobileglues"
        )
        val telemetry = DeviceTelemetry(
            totalRamMb = 4096,
            glEsVersion = "3.2",
            supportsVulkan = true
        )
        val auth = AuthAccountState(isSignedIn = true, playerName = "Steve", uuid = "1234", accountType = "offline")

        val spec = engine.buildLaunchSpec(settings, telemetry, auth, 1280, 720)
        assertEquals("net.minecraft.client.main.Main", spec.mainClass)
        assertEquals("opengles3_mobileglues", spec.envVars["POJAV_RENDERER"])
        assertEquals("3", spec.envVars["LIBGL_ES"])
        assertTrue(spec.envVars["JAVA_HOME"]!!.contains("java21"))
        assertTrue(spec.gameArgs.contains("--username"))
        assertTrue(spec.gameArgs.contains("Steve"))

        // Without native bridge libraries, engine must report NATIVE_BRIDGE_MISSING (not RUNNING!)
        val dummySurface = org.robolectric.Shadows.shadowOf(android.graphics.SurfaceTexture(0))
        assertNotNull(dummySurface)
        val rtList = listOf(
            JavaRuntimeInfo(
                majorVersion = 21,
                label = "Java 21",
                recommendedFor = "MC 1.20.5+",
                supportedAbis = listOf("arm64-v8a"),
                isCompatible = true,
                isInstalled = false,
                installPath = spec.javaHomeDir.absolutePath,
                statusText = "Runtime download required",
                statusKind = RuntimeStatusKind.DOWNLOAD_REQUIRED
            )
        )

        val realSurface = Surface(android.graphics.SurfaceTexture(1))
        try {
            engine.prepareAndLaunch(settings, telemetry, auth, rtList, realSurface, 1280, 720)
            val state = engine.state.value
            assertEquals(GameSessionPhase.NATIVE_BRIDGE_MISSING, state.phase)
            assertTrue(state.missingItems.isNotEmpty())
            assertTrue(engine.latestLogFile().exists())
            val logContent = engine.latestLogFile().readText()
            assertTrue(logContent.contains("MC 1.21.4"))
            assertTrue(logContent.contains("POJAV_RENDERER=opengles3_mobileglues"))
        } finally {
            realSurface.release()
            emptyNativeDir.deleteRecursively()
        }
    }

    @Test
    fun `game process engine launches attached native bridge when prereqs and libs exist`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val files = LauncherFiles(context)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val fakeNativeDir = File(context.cacheDir, "test_full_native_libs_${System.nanoTime()}").apply { mkdirs() }
        val abi = com.example.runtime.RuntimeArchitecture.detectCurrentDevice().processAbi
        val javaHome = files.javaRuntimeDir(21, abi).apply { mkdirs() }
        val versionId = "1.21.4-test"

        var launchedSpec: GameLaunchSpec? = null
        var surfaceAttached = false
        val recordingSink = RecordingInputSink()

        val fakeBridge = object : MinecraftNativeBridge {
            override val bridgeName = "TestAmethystBridge"
            override val inputSink = recordingSink
            override fun attachSurface(surface: Surface, width: Int, height: Int) {
                surfaceAttached = true
            }
            override fun resizeSurface(width: Int, height: Int) {}
            override fun destroySurface() {}
            override fun onActivityPause() {}
            override fun onActivityResume() {}
            override fun launchJvm(spec: GameLaunchSpec, onLogLine: (String) -> Unit, onExit: (Int) -> Unit) {
                launchedSpec = spec
                onLogLine("Setting user: Steve")
            }
            override fun stopJvm() {}
        }

        val realSurface = Surface(android.graphics.SurfaceTexture(2))
        try {
            // Setup minimal valid fake files for unit test
            File(fakeNativeDir, "libpojavexec.so").writeBytes(ByteArray(16) { 1 })
            File(fakeNativeDir, "libglfw.so").writeBytes(ByteArray(16) { 2 })
            File(fakeNativeDir, "libgl4es_114.so").writeBytes(ByteArray(16) { 3 })
            File(javaHome, "lib/server").mkdirs()
            File(javaHome, "lib/libjli.so").writeBytes(ByteArray(16) { 4 })
            File(javaHome, "lib/server/libjvm.so").writeBytes(ByteArray(16) { 5 })

            files.versionDir(versionId).mkdirs()
            files.versionClientJar(versionId).writeBytes(ByteArray(16) { 6 })
            files.assetIndexFile("19").apply { parentFile?.mkdirs(); writeText("{}") }
            files.versionCompleteMarker(versionId).writeText(
                """{"complete":true,"assetIndexId":"19","mainClass":"net.minecraft.client.main.Main","classpath":["versions/$versionId/$versionId.jar"]}"""
            )

            val engine = GameProcessEngine(
                files = files,
                nativeLibraryDir = fakeNativeDir,
                scope = scope,
                nativeBridge = fakeBridge,
                ioDispatcher = Dispatchers.Unconfined
            )
            val rtList = listOf(
                JavaRuntimeInfo(
                    majorVersion = 21,
                    label = "Java 21",
                    recommendedFor = "MC 1.20.5+",
                    supportedAbis = listOf(abi),
                    isCompatible = true,
                    isInstalled = true,
                    installPath = javaHome.absolutePath,
                    statusText = "Runtime installed",
                    statusKind = RuntimeStatusKind.INSTALLED
                )
            )
            engine.prepareAndLaunch(
                settings = LauncherSettingsState(selectedVersionId = versionId, selectedRendererId = "gl4es"),
                telemetry = DeviceTelemetry(totalRamMb = 4096, glEsVersion = "3.2"),
                auth = AuthAccountState(isSignedIn = true, playerName = "Steve", uuid = "u1", accountType = "offline"),
                runtimes = rtList,
                surface = realSurface,
                width = 1600,
                height = 720
            )
            assertTrue(surfaceAttached)
            assertNotNull(launchedSpec)
            assertEquals(GameSessionPhase.RUNNING, engine.state.value.phase)
            assertTrue(engine.state.value.liveLogs.any { it.contains("Setting user: Steve") })
        } finally {
            realSurface.release()
            fakeNativeDir.deleteRecursively()
            files.versionDir(versionId).deleteRecursively()
            files.assetIndexFile("19").delete()
            javaHome.deleteRecursively()
        }
    }

    @Test
    fun `pojav jni glue classes expose exact upstream signatures and build valid jvm argv`() {
        // Verify exact class/method signatures referenced by libpojavexec.so, libexithook.so & libpojavexec_awt.so
        val vmLaunch = Class.forName("com.oracle.dalvik.VMLauncher")
            .getMethod("launchJVM", Array<String>::class.java)
        assertEquals(Int::class.javaPrimitiveType, vmLaunch.returnType)

        val jreUtils = Class.forName("net.kdt.pojavlaunch.utils.JREUtils")
        assertNotNull(jreUtils.getMethod("chdir", String::class.java))
        assertNotNull(jreUtils.getMethod("dlopen", String::class.java))
        assertNotNull(jreUtils.getMethod("setLdLibraryPath", String::class.java))
        assertNotNull(jreUtils.getMethod("setupBridgeWindow", Any::class.java))
        assertNotNull(jreUtils.getMethod("releaseBridgeWindow"))
        assertNotNull(jreUtils.getMethod("initializeHooks"))
        assertNotNull(jreUtils.getMethod("setupExitMethod", Context::class.java))
        assertNotNull(jreUtils.getMethod("renderAWTScreenFrame"))

        val critical = Class.forName("net.kdt.pojavlaunch.CriticalNativeTest")
        assertNotNull(critical.getMethod("testCriticalNative", Int::class.javaPrimitiveType, Int::class.javaPrimitiveType))
        assertNotNull(critical.getMethod("invokeTest"))

        val logger = Class.forName("net.kdt.pojavlaunch.Logger")
        assertNotNull(logger.getMethod("begin", String::class.java))
        assertNotNull(logger.getMethod("appendToLog", String::class.java))

        val exitAct = Class.forName("net.kdt.pojavlaunch.ExitActivity")
        assertNotNull(exitAct.getMethod("showExitMessage", Context::class.java, Int::class.javaPrimitiveType, Boolean::class.javaPrimitiveType))

        val cb = Class.forName("org.lwjgl.glfw.CallbackBridge")
        assertNotNull(cb.getMethod("accessAndroidClipboard", Int::class.javaPrimitiveType, String::class.java))
        assertNotNull(cb.getDeclaredMethod("onGrabStateChanged", Boolean::class.javaPrimitiveType))
        assertNotNull(cb.getDeclaredMethod("onDirectInputEnable"))
        assertNotNull(cb.getDeclaredMethod("getAndroidDPI"))
        assertNotNull(cb.getDeclaredMethod("notifyLauncher", Int::class.javaPrimitiveType, IntArray::class.java))
        assertNotNull(cb.getMethod("nativeSendKey", Int::class.javaPrimitiveType, Int::class.javaPrimitiveType, Int::class.javaPrimitiveType, Int::class.javaPrimitiveType))
        assertNotNull(cb.getMethod("nativeSendMouseButton", Int::class.javaPrimitiveType, Int::class.javaPrimitiveType, Int::class.javaPrimitiveType))
        assertNotNull(cb.getMethod("nativeSendCursorPos", Float::class.javaPrimitiveType, Float::class.javaPrimitiveType))
        assertNotNull(cb.getMethod("nativeSendScroll", Double::class.javaPrimitiveType, Double::class.javaPrimitiveType))
        assertNotNull(cb.getMethod("nativeSendScreenSize", Int::class.javaPrimitiveType, Int::class.javaPrimitiveType))

        // Verify PojavNativeBridge.buildJvmArgv prepends lwjgl-3.3.3-merged-modules.jar & log4j patch
        val context = ApplicationProvider.getApplicationContext<Context>()
        val tempRoot = kotlin.io.path.createTempDirectory("gopal_pojav_argv").toFile()
        try {
            val lwjglDir = File(tempRoot, "lwjgl3/3.3.3").apply { mkdirs() }
            val merged = File(lwjglDir, "lwjgl-3.3.3-merged-modules.jar").apply { writeBytes(ByteArray(8) { 1 }) }
            val secXml = File(tempRoot, "security/log4j-rce-patch-1.12.xml").apply {
                parentFile?.mkdirs(); writeText("<Configuration/>")
            }
            val nativesDir = File(tempRoot, "lwjgl-3.3.3-natives/arm64-v8a").apply { mkdirs() }
            val bridge = com.example.launcher.PojavNativeBridge(context, File(tempRoot, "nativeLibs"))
            val spec = GameLaunchSpec(
                versionId = "1.21.4",
                loaderName = "Vanilla",
                mainClass = "net.minecraft.client.main.Main",
                javaMajor = 21,
                processAbi = "arm64-v8a",
                javaHomeDir = File(tempRoot, "jre21"),
                gameDir = tempRoot,
                assetsDir = File(tempRoot, "assets"),
                assetIndexId = "19",
                nativesDir = File(tempRoot, "mcNatives"),
                clientJar = File(tempRoot, "client.jar"),
                classpathEntries = listOf(File(tempRoot, "client.jar").absolutePath),
                rendererId = "mobileglues",
                rendererEnvLibName = "opengles3_mobileglues",
                glEsMajor = 3,
                width = 1280,
                height = 720,
                ramMb = 1536,
                jvmArgs = listOf("-Xmx1536M", "-Djava.library.path=/old"),
                gameArgs = listOf("--username", "Steve"),
                envVars = emptyMap()
            )
            val argv = bridge.buildJvmArgv(spec, tempRoot, nativesDir, resolvedRendererLib = "libmobileglues.so")
            assertEquals("java", argv.first())
            assertTrue(argv.contains("-Dorg.lwjgl.opengl.libname=libmobileglues.so"))
            assertTrue(argv.contains("-Dorg.lwjgl.system.allocator=system"))
            assertTrue(argv.contains("-Djdk.lang.Process.launchMechanism=FORK"))
            assertTrue(argv.contains("-Dglfwstub.initEgl=false"))
            assertTrue(argv.any { it.startsWith("-Dext.net.resolvPath=") })
            assertTrue(argv.contains("-Dorg.lwjgl.glfw.checkThread0=false"))
            assertTrue(argv.contains("-Dlog4j.configurationFile=${secXml.absolutePath}"))
            assertFalse(argv.contains("-Djava.library.path=/old"))
            val cpIdx = argv.indexOf("-cp")
            assertTrue(cpIdx >= 0 && argv[cpIdx + 1].startsWith(merged.absolutePath))
            assertTrue(argv.contains("net.minecraft.client.main.Main"))
            assertTrue(argv.contains("Steve"))

            // Verify Amethyst 1.1.7 egl_bridge.c non-null env safety invariants
            assertEquals("opengles2", NativeBridgeProbe.amethystRendererValue("gl4es"))
            assertEquals("opengles_mobileglues", NativeBridgeProbe.amethystRendererValue("mobileglues"))
            assertEquals("vulkan_zink", NativeBridgeProbe.amethystRendererValue("zink"))
            assertEquals("opengles3", NativeBridgeProbe.amethystRendererValue("angle"))
            assertEquals(2, NativeBridgeProbe.recommendedLibGlEs("gl4es", 3))
            assertEquals(3, NativeBridgeProbe.recommendedLibGlEs("mobileglues", 3))

            // Verify CrashDoctor doesn't falsely report EGL failure on a missing-bridge warning
            val report = com.example.launcher.CrashDoctor.diagnose(
                settings = LauncherSettingsState(selectedRendererId = "gl4es"),
                telemetry = DeviceTelemetry(totalRamMb = 4096, glEsVersion = "3.2"),
                runtimes = emptyList(),
                session = com.example.launcher.GameSessionState(
                    liveLogs = listOf("[ERROR/Bridge]: Missing required native components: OpenGL Translator (GL4ES)")
                ),
                logs = emptyList(),
                safeMaxRamMb = 2048,
                versionInstalled = true
            )
            assertFalse(report.any { it.category == "Renderer / EGL" })
        } finally {
            tempRoot.deleteRecursively()
        }
    }
}
