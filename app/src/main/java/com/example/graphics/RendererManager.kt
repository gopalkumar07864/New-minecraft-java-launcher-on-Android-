package com.example.graphics

import com.example.core.DeviceTelemetry
import com.example.core.RendererOption

object RendererManager {

    fun getRenderers(telemetry: DeviceTelemetry): List<RendererOption> {
        val glesMajor = telemetry.glEsVersion.substringBefore('.').toIntOrNull() ?: 3
        val hasGl3 = glesMajor >= 3
        val hasVulkan = telemetry.supportsVulkan
        return listOf(
            RendererOption(
                id = "gl4es",
                displayName = "GL4ES (OpenGL 2.1)",
                backend = "OpenGL ES $glesMajor",
                description = "Best stability and lowest RAM footprint for 4GB phones and vanilla/Sodium.",
                supportsShaders = false,
                isHardwareSupported = true,
                compatibilityNote = "Supported on all Android GLES ${telemetry.glEsVersion} GPUs."
            ),
            RendererOption(
                id = "mobileglues",
                displayName = "MobileGlues (GLES 3.2+)",
                backend = "OpenGL 4.x Translator",
                description = "Modern OpenGL translation supporting Iris/OptiFine shaders with high efficiency.",
                supportsShaders = true,
                isHardwareSupported = hasGl3,
                compatibilityNote = if (hasGl3) "GLES ${telemetry.glEsVersion} detected — shader ready." else "Requires OpenGL ES 3.0+."
            ),
            RendererOption(
                id = "zink",
                displayName = "Zink (Vulkan)",
                backend = "Vulkan ${telemetry.vulkanVersion}",
                description = "Desktop OpenGL 4.6 over Vulkan driver; best on Snapdragon Adreno / Turnip.",
                supportsShaders = true,
                isHardwareSupported = hasVulkan,
                compatibilityNote = if (hasVulkan) "Vulkan ${telemetry.vulkanVersion} supported by device." else "Vulkan hardware feature not detected."
            ),
            RendererOption(
                id = "angle",
                displayName = "ANGLE (Vulkan/GLES)",
                backend = "OpenGL ES Bridge",
                description = "Low-overhead translator recommended for Mali / PowerVR GPUs.",
                supportsShaders = false,
                isHardwareSupported = hasGl3,
                compatibilityNote = if (hasGl3) "Compatible with GLES ${telemetry.glEsVersion}." else "Requires GLES 3.0+."
            )
        )
    }

    fun checkShaderCompatibility(rendererId: String, shaderName: String, telemetry: DeviceTelemetry): String {
        if (shaderName == "None" || shaderName.isBlank()) return "No shader pack selected (fastest FPS)."
        val renderer = getRenderers(telemetry).firstOrNull { it.id == rendererId }
        return when {
            renderer == null -> "Unknown renderer selected."
            !renderer.isHardwareSupported -> "${renderer.displayName} is not supported on this hardware."
            !renderer.supportsShaders -> "Warning: ${renderer.displayName} has limited shader support. Switch to MobileGlues or Zink for $shaderName."
            telemetry.is4GbClassDevice -> "Notice: Running shaders on a 4GB RAM device may drop FPS below 40. Use lightweight shaders or turn Off."
            else -> "Ready: ${renderer.displayName} supports $shaderName."
        }
    }
}
