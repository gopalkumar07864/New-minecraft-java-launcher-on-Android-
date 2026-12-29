package com.example.launcher

import com.example.core.DeviceTelemetry
import com.example.core.JavaRuntimeInfo
import com.example.core.LauncherLogItem
import com.example.core.LauncherSettingsState
import com.example.core.ScreenRoute

enum class DiagnosticSeverity { CRITICAL, WARNING, OK }

data class CrashDiagnosis(
    val category: String,
    val severity: DiagnosticSeverity,
    val title: String,
    val explanation: String,
    val evidence: String,
    val suggestedFix: String,
    val targetRoute: ScreenRoute? = null
)

/**
 * Real diagnostic analyzer covering all major Android Minecraft launcher failure modes.
 * Never masks errors or reports fake success.
 */
object CrashDoctor {

    fun diagnose(
        settings: LauncherSettingsState,
        telemetry: DeviceTelemetry,
        runtimes: List<JavaRuntimeInfo>,
        session: GameSessionState,
        logs: List<LauncherLogItem>,
        safeMaxRamMb: Int,
        versionInstalled: Boolean
    ): List<CrashDiagnosis> {
        val items = mutableListOf<CrashDiagnosis>()
        val combinedLogText = (session.liveLogs + logs.take(80).map { "[${it.level}/${it.tag}] ${it.message}" })
            .joinToString("\n")
        val lowerLog = combinedLogText.lowercase()

        // 1. Native libraries / Bridge audit
        val missingLibs = session.bridgeAudit?.missingRequired.orEmpty()
        if (missingLibs.isNotEmpty() || session.phase == GameSessionPhase.NATIVE_BRIDGE_MISSING) {
            items += CrashDiagnosis(
                category = "Native Libraries",
                severity = DiagnosticSeverity.CRITICAL,
                title = "Native Execution Bridge Missing",
                explanation = "Android cannot run desktop Minecraft Java directly without a compiled JNI bridge (libpojavexec.so), Android-patched GLFW/LWJGL3, and a GL translator library.",
                evidence = missingLibs.joinToString(", ") { it.fileName }.ifBlank { "No MinecraftNativeBridge registered" },
                suggestedFix = "Integrate compiled arm64-v8a libraries from AngelAuraMC/Amethyst-Android (NDK build required).",
                targetRoute = ScreenRoute.PLAY
            )
        } else if (session.bridgeAudit != null) {
            items += CrashDiagnosis(
                category = "Native Libraries",
                severity = DiagnosticSeverity.OK,
                title = "Native Bridge Libraries Detected",
                explanation = "Required shared libraries were found on disk.",
                evidence = "${session.bridgeAudit.components.count { it.isPresent }} component(s) located",
                suggestedFix = "No action needed."
            )
        }

        // 2. Java runtime compatibility
        val rt = runtimes.firstOrNull { it.majorVersion == settings.selectedJavaMajor }
        if (rt == null || !rt.isInstalled || !rt.isCompatible) {
            items += CrashDiagnosis(
                category = "Java Runtime",
                severity = DiagnosticSeverity.CRITICAL,
                title = "Java ${settings.selectedJavaMajor} Runtime Not Ready",
                explanation = rt?.detailNote?.ifBlank { rt.statusText }
                    ?: "No verified Android OpenJDK ${settings.selectedJavaMajor} package installed.",
                evidence = "Selected MC ${settings.selectedVersionId} • Java ${settings.selectedJavaMajor}",
                suggestedFix = "Open Java Settings and run Automatic Java Setup to install a verified Android runtime.",
                targetRoute = ScreenRoute.JAVA
            )
        } else {
            items += CrashDiagnosis(
                category = "Java Runtime",
                severity = DiagnosticSeverity.OK,
                title = "Java ${rt.majorVersion} Verified (${rt.targetAbi})",
                explanation = "Installed runtime matches process architecture.",
                evidence = rt.installPath,
                suggestedFix = "No action needed."
            )
        }

        // 3. Version metadata & assets
        if (!versionInstalled) {
            items += CrashDiagnosis(
                category = "Assets & Metadata",
                severity = DiagnosticSeverity.WARNING,
                title = "Minecraft ${settings.selectedVersionId} Incomplete or Missing",
                explanation = "Official client JAR, libraries, or asset index marker (install_complete.json) is missing.",
                evidence = "Version ID: ${settings.selectedVersionId} (${settings.selectedLoader.displayName})",
                suggestedFix = "Open Version Manager and complete installation/repair.",
                targetRoute = ScreenRoute.VERSIONS
            )
        }

        // 4. Corrupted downloads / checksum failures
        if (lowerLog.contains("sha1") || lowerLog.contains("sha-256") || lowerLog.contains("checksum") || lowerLog.contains("corrupt")) {
            val match = extractLine(combinedLogText, listOf("sha", "checksum", "corrupt"))
            items += CrashDiagnosis(
                category = "Corrupted Downloads",
                severity = DiagnosticSeverity.WARNING,
                title = "Checksum / Integrity Failure Detected",
                explanation = "One or more downloaded archives or assets failed integrity verification.",
                evidence = match,
                suggestedFix = "Re-run Repair in Version Manager or Java Settings to re-download verified files.",
                targetRoute = ScreenRoute.DOWNLOADS
            )
        }

        // 5. Renderer / EGL / OpenGL runtime errors (exclude "Missing required ... OpenGL Translator" bridge warnings)
        val hasRealEglError = lowerLog.contains("eglcreatecontext") ||
            lowerLog.contains("eglinitialize") ||
            lowerLog.contains("eglgetdisplay") ||
            lowerLog.contains("eglmakecurrent") ||
            lowerLog.contains("egl surface probe failed") ||
            lowerLog.contains("pixel format not accelerated") ||
            lowerLog.contains("failed to load renderer") ||
            lowerLog.contains("could not load any compatible renderer")
        if (hasRealEglError) {
            items += CrashDiagnosis(
                category = "Renderer / EGL",
                severity = DiagnosticSeverity.CRITICAL,
                title = "Graphics Renderer Failure",
                explanation = "OpenGL ES / EGL initialization reported an error with '${settings.selectedRendererId}'.",
                evidence = extractLine(combinedLogText, listOf("egl", "renderer", "pixel format", "zink")),
                suggestedFix = "Switch renderer to GL4ES (OpenGL 2.1) for widest Android compatibility and turn shaders Off.",
                targetRoute = ScreenRoute.GRAPHICS
            )
        }

        // 6. Memory allocation / OutOfMemoryError
        if (settings.ramAllocationMb > safeMaxRamMb || lowerLog.contains("outofmemoryerror") || lowerLog.contains("oom")) {
            items += CrashDiagnosis(
                category = "Memory (RAM)",
                severity = DiagnosticSeverity.WARNING,
                title = if (lowerLog.contains("outofmemoryerror")) "OutOfMemoryError Detected" else "Heap Exceeds Safe 4GB/Device Limit",
                explanation = "Allocated ${settings.ramAllocationMb} MB heap against a safe cap of $safeMaxRamMb MB (device RAM: ${telemetry.totalRamMb} MB).",
                evidence = extractLine(combinedLogText, listOf("outofmemory", "oom", "heap")).ifBlank { "Allocated: ${settings.ramAllocationMb} MB" },
                suggestedFix = "Apply the 4GB RAM / Safe preset in Performance Center and reduce render distance.",
                targetRoute = ScreenRoute.PERFORMANCE
            )
        }

        // 7. Native crash / SIGSEGV / UnsatisfiedLinkError
        if (lowerLog.contains("sigsegv") || lowerLog.contains("sigabrt") || lowerLog.contains("unsatisfiedlinkerror")) {
            items += CrashDiagnosis(
                category = "Native Crash",
                severity = DiagnosticSeverity.CRITICAL,
                title = "Native Signal or Link Error",
                explanation = "A native shared library crashed or failed symbol lookup.",
                evidence = extractLine(combinedLogText, listOf("sigsegv", "sigabrt", "unsatisfiedlinkerror")),
                suggestedFix = "Verify matching ABI (arm64-v8a vs armeabi-v7a) and renderer compatibility."
            )
        }

        // 8. Input initialization / dropped events
        if (lowerLog.contains("input") && lowerLog.contains("fail")) {
            items += CrashDiagnosis(
                category = "Input Pipeline",
                severity = DiagnosticSeverity.WARNING,
                title = "Input Initialization Warning",
                explanation = "An input sink or controller mapping failed to initialize cleanly.",
                evidence = extractLine(combinedLogText, listOf("input")),
                suggestedFix = "Open Touch Controls / PvP Studio to verify bindings and reconnect controllers.",
                targetRoute = ScreenRoute.CONTROLS
            )
        }

        return items
    }

    private fun extractLine(text: String, keywords: List<String>): String {
        return text.lineSequence()
            .firstOrNull { line -> keywords.any { line.contains(it, ignoreCase = true) } }
            ?.trim()
            ?.take(180)
            .orEmpty()
    }
}
