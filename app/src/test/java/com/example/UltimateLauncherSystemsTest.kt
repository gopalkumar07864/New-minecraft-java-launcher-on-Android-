package com.example

import com.example.controls.ComboActionType
import com.example.controls.HudControlSpec
import com.example.controls.HudLayoutEngine
import com.example.controls.MacroComboEngine
import com.example.controls.ServerControlProfile
import com.example.controls.ServerControlProfileStore
import com.example.core.DeviceTelemetry
import com.example.core.LauncherLogItem
import com.example.core.LauncherSettingsState
import com.example.launcher.CrashDoctor
import com.example.launcher.DiagnosticSeverity
import com.example.launcher.GameInputBridge
import com.example.launcher.GameSessionPhase
import com.example.launcher.GameSessionState
import com.example.launcher.GlfwCodes
import com.example.launcher.NativeInputSink
import com.example.launcher.SkinManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Base64

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class UltimateLauncherSystemsTest {

    private class SinkRecorder : NativeInputSink {
        val log = mutableListOf<String>()
        override fun onKey(glfwKey: Int, scanCode: Int, isDown: Boolean, modifiers: Int) {
            log += "KEY:$glfwKey:$isDown"
        }
        override fun onMouseButton(button: Int, isDown: Boolean, modifiers: Int) {
            log += "MOUSE:$button:$isDown"
        }
        override fun onCursorPos(x: Double, y: Double) {}
        override fun onCursorDelta(dx: Double, dy: Double) {}
        override fun onScroll(xOffset: Double, yOffset: Double) { log += "SCROLL:$yOffset" }
        override fun onSurfaceSizeChanged(width: Int, height: Int) {}
    }

    @Test
    fun `hud layout engine persists 8 presets crud conflicts and json round trip`() {
        val dir = kotlin.io.path.createTempDirectory("hud_test").toFile()
        try {
            val engine = HudLayoutEngine(dir)
            assertEquals(8, engine.layouts.value.size)

            val custom = engine.createLayout("My Arena HUD", copyFromActive = true)
            engine.addButton(HudControlSpec("custom_atk", "ATK2", "BTN_LEFT", 0.7f, 0.5f))
            engine.moveButton("custom_atk", 0.1f, -0.1f)
            val dup = engine.duplicateButton("custom_atk")
            assertTrue(dup != null)

            // Conflict detection spots duplicate BTN_LEFT bindings
            val conflicts = engine.detectConflicts()
            assertTrue(conflicts.any { it.binding == "BTN_LEFT" })

            // JSON export/import round-trip
            val exported = engine.exportLayoutJson()
            val imported = engine.importLayoutJson(exported).getOrThrow()
            assertEquals(custom.name, imported.name)

            // Persistence across restart
            val reloaded = HudLayoutEngine(dir)
            assertTrue(reloaded.layouts.value.any { it.id == custom.id })
            assertTrue(reloaded.layouts.value.any { it.id == imported.id })
            assertTrue(reloaded.deleteLayout(imported.id))
            assertFalse(reloaded.deleteLayout("preset_standard"))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `macro combo engine dispatches mace axe template blocks manual mode and releases safely`() {
        runBlocking {
            val dir = kotlin.io.path.createTempDirectory("combo_test").toFile()
            try {
                val inputBridge = GameInputBridge()
                val sink = SinkRecorder()
                inputBridge.attachNativeSink(sink)
                val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
                val engine = MacroComboEngine(dir, inputBridge, scope)

                // Manual-input mode blocks execution honestly
                engine.setManualOnlyMode(true)
                engine.runCombo("tpl_mace_axe")
                assertTrue(engine.execution.value.lastDiagnostic.contains("Blocked"))
                assertTrue(sink.log.isEmpty())

                // Enable and run Mace + Axe template fast
                engine.setManualOnlyMode(false)
                engine.runCombo("tpl_mace_axe", timingMultiplier = 0.5f, holdOverrideMs = 5L)
                delay(400L)

                assertTrue(sink.log.any { it == "KEY:${GlfwCodes.KEY_4}:true" })
                assertTrue(sink.log.any { it == "MOUSE:${GlfwCodes.MOUSE_BUTTON_RIGHT}:true" })
                assertTrue(sink.log.any { it == "MOUSE:${GlfwCodes.MOUSE_BUTTON_RIGHT}:false" })
                assertTrue(sink.log.any { it == "KEY:${GlfwCodes.KEY_2}:true" })
                assertTrue(inputBridge.state.value.heldKeys.isEmpty())
                assertTrue(inputBridge.state.value.heldMouseButtons.isEmpty())
                assertTrue(engine.execution.value.lastDiagnostic.contains("no server confirmation"))

                // Recorder test
                engine.startRecording()
                engine.recordInputEvent(ComboActionType.HOTBAR_SLOT, "3")
                engine.recordInputEvent(ComboActionType.MOUSE_CLICK, "BTN_LEFT")
                val recorded = engine.stopRecordingAndSave("Quick Recorded")
                assertTrue(recorded != null && recorded.steps.size == 2)

                // JSON export/import round-trip
                val json = engine.exportCombosJson()
                val importedCount = engine.importCombosJson(json).getOrThrow()
                assertTrue(importedCount >= 4)
            } finally {
                dir.deleteRecursively()
            }
        }
    }

    @Test
    fun `server control profile store persists and recommends latency aware timing`() {
        val dir = kotlin.io.path.createTempDirectory("srv_prof_test").toFile()
        try {
            val store = ServerControlProfileStore(dir)
            val (low, _) = store.recommendTimingMultiplier(30)
            val (mid, _) = store.recommendTimingMultiplier(100)
            val (high, _) = store.recommendTimingMultiplier(280)
            assertTrue(low < mid && mid < high)

            store.upsert(ServerControlProfile(id = "s1", serverName = "Hypixel", serverAddress = "mc.hypixel.net", timingMultiplier = mid))
            store.setActiveProfile("s1")

            val reloaded = ServerControlProfileStore(dir)
            assertEquals("s1", reloaded.activeProfileId.value)
            assertEquals("mc.hypixel.net", reloaded.activeProfile()?.serverAddress)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `skin manager decodes base64 mojang textures securely`() {
        val texJson = JSONObject().put(
            "textures",
            JSONObject()
                .put(
                    "SKIN",
                    JSONObject()
                        .put("url", "http://textures.minecraft.net/texture/abc123")
                        .put("metadata", JSONObject().put("model", "slim"))
                )
                .put("CAPE", JSONObject().put("url", "https://textures.minecraft.net/texture/cape999"))
        )
        val b64 = Base64.getEncoder().encodeToString(texJson.toString().toByteArray(Charsets.UTF_8))
        val profile = JSONObject()
            .put("id", "uuid123")
            .put("name", "Alex")
            .put("properties", JSONArray().put(JSONObject().put("name", "textures").put("value", b64)))

        val parsed = SkinManager(OkHttpClient()).parseTexturesJson(profile, "Mojang")
        assertEquals("Alex", parsed.playerName)
        assertEquals("slim", parsed.model)
        assertEquals("https://textures.minecraft.net/texture/abc123", parsed.skinUrl)
        assertEquals("https://textures.minecraft.net/texture/cape999", parsed.capeUrl)
    }

    @Test
    fun `crash doctor detects native bridge java oom egl checksum and asset failures`() {
        val diagnoses = CrashDoctor.diagnose(
            settings = LauncherSettingsState(selectedJavaMajor = 21, ramAllocationMb = 4096, selectedRendererId = "zink"),
            telemetry = DeviceTelemetry(totalRamMb = 4096),
            runtimes = emptyList(),
            session = GameSessionState(
                phase = GameSessionPhase.NATIVE_BRIDGE_MISSING,
                liveLogs = listOf(
                    "[ERROR/EGL]: eglCreateContext failed",
                    "[ERROR/JVM]: java.lang.OutOfMemoryError: Java heap space",
                    "[ERROR/DL]: SHA1 checksum mismatch"
                )
            ),
            logs = listOf(LauncherLogItem(1L, 0L, "ERROR", "Native", "UnsatisfiedLinkError: libfoo.so")),
            safeMaxRamMb = 1792,
            versionInstalled = false
        )
        val categories = diagnoses.map { it.category }.toSet()
        assertTrue("Native Libraries" in categories)
        assertTrue("Java Runtime" in categories)
        assertTrue("Assets & Metadata" in categories)
        assertTrue("Corrupted Downloads" in categories)
        assertTrue("Renderer / EGL" in categories)
        assertTrue("Memory (RAM)" in categories)
        assertTrue("Native Crash" in categories)
        assertTrue(diagnoses.any { it.severity == DiagnosticSeverity.CRITICAL })
    }
}
