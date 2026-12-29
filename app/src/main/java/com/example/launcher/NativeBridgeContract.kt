package com.example.launcher

import android.view.Surface
import java.io.File

/**
 * Complete launch specification matching PojavLauncher / Amethyst-Android runtime conventions.
 */
data class GameLaunchSpec(
    val versionId: String,
    val loaderName: String,
    val mainClass: String,
    val javaMajor: Int,
    val processAbi: String,
    val javaHomeDir: File,
    val gameDir: File,
    val assetsDir: File,
    val assetIndexId: String,
    val nativesDir: File,
    val clientJar: File,
    val classpathEntries: List<String>,
    val rendererId: String,
    val rendererEnvLibName: String,
    val glEsMajor: Int,
    val width: Int,
    val height: Int,
    val ramMb: Int,
    val jvmArgs: List<String>,
    val gameArgs: List<String>,
    val envVars: Map<String, String>
)

/**
 * Contract for an upstream native JNI execution bridge (e.g., Amethyst-Android / PojavLauncher).
 * Must be backed by compiled native ELF libraries (libpojavexec.so + renderer .so + patched LWJGL3/GLFW).
 */
interface MinecraftNativeBridge {
    val bridgeName: String
    val inputSink: NativeInputSink

    fun attachSurface(surface: Surface, width: Int, height: Int)
    fun resizeSurface(width: Int, height: Int)
    fun destroySurface()
    fun onActivityPause()
    fun onActivityResume()
    fun launchJvm(spec: GameLaunchSpec, onLogLine: (String) -> Unit, onExit: (Int) -> Unit)
    fun stopJvm()
}

data class NativeComponentStatus(
    val id: String,
    val displayName: String,
    val fileName: String,
    val foundPath: String?,
    val required: Boolean,
    val purpose: String
) {
    val isPresent: Boolean get() = foundPath != null
}

data class NativeBridgeAudit(
    val isReadyToRenderMinecraft: Boolean,
    val searchDirectories: List<String>,
    val components: List<NativeComponentStatus>,
    val missingRequired: List<NativeComponentStatus>,
    val summary: String
)

/**
 * Inspects actual on-disk native library directories for PojavLauncher / Amethyst-Android
 * native bridge artifacts. Never fakes presence or stubs missing .so binaries.
 */
object NativeBridgeProbe {

    const val UPSTREAM_REFERENCE = "https://github.com/AngelAuraMC/Amethyst-Android"

    fun rendererLibraryCandidates(rendererId: String): List<String> = when (rendererId.lowercase()) {
        "mobileglues" -> listOf("libmobileglues.so", "libng_gl4es.so", "libgl4es_114.so")
        "zink" -> listOf("libzink_dri.so", "libOSMesa.so", "libOSMesa_8.so", "libEGL_mesa.so")
        "angle" -> listOf("libEGL_angle.so", "libGLESv2_angle.so")
        else -> listOf("libng_gl4es.so", "libgl4es_114.so", "libgl4es.so")
    }

    fun rendererEnvValue(rendererId: String): String = when (rendererId.lowercase()) {
        "mobileglues" -> "opengles3_mobileglues"
        "zink" -> "vulkan_zink"
        "angle" -> "opengles3_angle"
        else -> "opengles2"
    }

    /**
     * Exact AMETHYST_RENDERER string read by AngelAuraMC/Amethyst-Android v1.1.7
     * egl_bridge.c (MUST never be null — egl_bridge.c calls strncmp() directly).
     */
    fun amethystRendererValue(rendererId: String): String = when (rendererId.lowercase()) {
        "mobileglues" -> "opengles_mobileglues"
        "zink" -> "vulkan_zink"
        "angle" -> "opengles3"
        else -> "opengles2"
    }

    /**
     * Exact LIBGL_ES value passed to EGL_CONTEXT_CLIENT_VERSION by gl_bridge.c.
     * Matches Amethyst-Android JREUtils.java: gl4es/opengles2 uses GLES 2 for widest driver safety.
     */
    fun recommendedLibGlEs(rendererId: String, deviceGlEsMajor: Int): Int = when (rendererId.lowercase()) {
        "gl4es", "opengles2" -> 2
        "mobileglues", "angle" -> if (deviceGlEsMajor >= 3) 3 else 2
        "zink" -> if (deviceGlEsMajor >= 3) 3 else 2
        else -> 2
    }

    fun audit(
        nativeLibraryDir: File?,
        javaHomeDir: File,
        versionNativesDir: File,
        rendererId: String,
        extraBridgeDirs: List<File> = emptyList(),
        bundledAssetPaths: Set<String> = emptySet()
    ): NativeBridgeAudit {
        val searchDirs = buildList {
            if (nativeLibraryDir != null) add(nativeLibraryDir)
            addAll(extraBridgeDirs)
            add(versionNativesDir)
            add(File(javaHomeDir, "lib"))
            add(File(javaHomeDir, "lib/server"))
            add(File(javaHomeDir, "lib/jli"))
        }.distinctBy { it.absolutePath }

        fun findAny(candidates: List<String>): File? {
            for (dir in searchDirs) {
                if (!dir.exists() || !dir.isDirectory) continue
                for (name in candidates) {
                    val file = File(dir, name)
                    if (file.exists() && file.isFile && file.length() > 0L) return file
                }
            }
            return null
        }

        fun findAsset(suffixes: List<String>): String? {
            val match = bundledAssetPaths.firstOrNull { path ->
                suffixes.any { path.endsWith(it) }
            }
            return match?.let { "assets/$it" }
        }

        val rendererCandidates = rendererLibraryCandidates(rendererId)
        val components = listOf(
            NativeComponentStatus(
                id = "pojav_exec",
                displayName = "JNI JVM Bootstrap (includes stdio_is)",
                fileName = "libpojavexec.so",
                foundPath = findAny(listOf("libpojavexec.so", "libjre_launcher.so"))?.absolutePath,
                required = true,
                purpose = "Amethyst-Android v1.1.7 JNI bridge (also compiles stdio_is.c; libistdio.so is not a separate upstream library)."
            ),
            NativeComponentStatus(
                id = "lwjgl_glfw",
                displayName = "Android GLFW / LWJGL3 Bridge",
                fileName = "libglfw.so / lwjgl-3.3.3-merged-modules.jar",
                foundPath = findAny(listOf("libglfw.so", "lwjgl-glfw-classes.jar", "jre_lwjgl3glfw.jar", "lwjgl-3.3.3-merged-modules.jar"))?.absolutePath
                    ?: findAsset(listOf("lwjgl-3.3.3-merged-modules.jar", "lwjgl-3.4.1-merged-modules.jar", "lwjgl-glfw-classes.jar")),
                required = true,
                purpose = "Provides org.lwjgl.glfw.GLFW & CallbackBridge replacing desktop X11/Wayland GLFW."
            ),
            NativeComponentStatus(
                id = "exithook",
                displayName = "Exit & Hook Native Library",
                fileName = "libexithook.so",
                foundPath = findAny(listOf("libexithook.so"))?.absolutePath,
                required = false,
                purpose = "Hooks JVM exit/chmod/dlopen/SDL calls cleanly via ByteHook."
            ),
            NativeComponentStatus(
                id = "bytehook",
                displayName = "ByteHook Runtime",
                fileName = "libbytehook.so",
                foundPath = findAny(listOf("libbytehook.so"))?.absolutePath,
                required = false,
                purpose = "Required DT_NEEDED runtime dependency of libexithook.so (ByteDance ByteHook 1.0.9)."
            ),
            NativeComponentStatus(
                id = "caciocavallo",
                displayName = "Caciocavallo AWT Toolkit (Java 8/17+)",
                fileName = "cacio-androidnw / cacio-tta",
                foundPath = findAsset(listOf("cacio-androidnw-1.10-SNAPSHOT.jar", "cacio-tta-1.18-SNAPSHOT.jar")),
                required = false,
                purpose = "Headless AWT/Swing toolkit JARs for Forge/NeoForge installers and dialogs."
            ),
            NativeComponentStatus(
                id = "lwjgl_native",
                displayName = "LWJGL3 Core Native",
                fileName = "liblwjgl.so",
                foundPath = findAny(listOf("liblwjgl.so"))?.absolutePath,
                required = false,
                purpose = "Prebuilt Android LWJGL3 native core library."
            ),
            NativeComponentStatus(
                id = "openal_native",
                displayName = "OpenAL Audio Native",
                fileName = "libopenal.so",
                foundPath = findAny(listOf("libopenal.so"))?.absolutePath,
                required = false,
                purpose = "Prebuilt Android OpenAL spatial audio library for Minecraft sounds."
            ),
            NativeComponentStatus(
                id = "renderer_so",
                displayName = "OpenGL Translator (${rendererId.uppercase()})",
                fileName = rendererCandidates.joinToString(" / "),
                foundPath = findAny(rendererCandidates)?.absolutePath,
                required = true,
                purpose = "Translates desktop OpenGL calls from Minecraft to Android EGL/GLES or Vulkan."
            ),
            NativeComponentStatus(
                id = "libjli",
                displayName = "OpenJDK Launcher (libjli.so)",
                fileName = "libjli.so",
                foundPath = findAny(listOf("libjli.so"))?.absolutePath,
                required = true,
                purpose = "Installed Android OpenJDK runtime launcher shared library."
            ),
            NativeComponentStatus(
                id = "libjvm",
                displayName = "OpenJDK VM (libjvm.so)",
                fileName = "libjvm.so",
                foundPath = findAny(listOf("libjvm.so"))?.absolutePath,
                required = true,
                purpose = "Installed Android OpenJDK HotSpot virtual machine."
            ),
            NativeComponentStatus(
                id = "pojav_awt",
                displayName = "AWT/Swing Headless Bridge",
                fileName = "libpojavexec_awt.so",
                foundPath = findAny(listOf("libpojavexec_awt.so"))?.absolutePath,
                required = false,
                purpose = "Optional AWT support for Forge/NeoForge mod installer dialogs."
            ),
            NativeComponentStatus(
                id = "awt_xawt",
                displayName = "Headless X11-Free AWT Shim",
                fileName = "libawt_xawt.so",
                foundPath = findAny(listOf("libawt_xawt.so"))?.absolutePath,
                required = false,
                purpose = "Fake libawt_xawt.so required by Caciocavallo without X11."
            )
        )

        val missing = components.filter { it.required && !it.isPresent }
        val ready = missing.isEmpty()
        val summary = if (ready) {
            "All required native bridge & JRE libraries located."
        } else {
            "Missing ${missing.size} required native component(s): ${missing.joinToString { it.fileName }}. " +
                "Verify app/src/main/jniLibs/arm64-v8a/ and install Android OpenJDK (libjli.so/libjvm.so) from Runtime Manager."
        }
        return NativeBridgeAudit(
            isReadyToRenderMinecraft = ready,
            searchDirectories = searchDirs.map { it.absolutePath },
            components = components,
            missingRequired = missing,
            summary = summary
        )
    }
}
