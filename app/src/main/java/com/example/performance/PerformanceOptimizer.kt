package com.example.performance

import com.example.core.DeviceTelemetry
import com.example.core.LauncherSettingsState
import com.example.core.PerformancePreset

data class OptimizationResult(
    val preset: PerformancePreset,
    val recommendedRamMb: Int,
    val recommendedJvmArgs: String,
    val summary: String,
    val tips: List<String>
)

object PerformanceOptimizer {

    /**
     * Computes a safe maximum JVM heap allocation based on REAL physical device RAM.
     * On 4GB RAM devices, allocating >1.6-1.8GB triggers Android's Low Memory Killer (LMK).
     */
    fun computeSafeMaxRamMb(totalRamMb: Long): Int {
        return when {
            totalRamMb <= 3200L -> 1024
            totalRamMb <= 4600L -> 1792
            totalRamMb <= 6500L -> 2560
            totalRamMb <= 8800L -> 4096
            else -> 6144
        }
    }

    fun computeRecommendedRamMb(telemetry: DeviceTelemetry, preset: PerformancePreset): Int {
        val total = telemetry.totalRamMb
        val safeMax = computeSafeMaxRamMb(total)
        val raw = when {
            total <= 3200L -> 896
            total <= 4600L -> when (preset) {
                PerformancePreset.LOW_RAM_4GB, PerformancePreset.BATTERY_SAVER -> 1280
                PerformancePreset.HIGH_PERFORMANCE -> 1536
                else -> 1408
            }
            total <= 6500L -> when (preset) {
                PerformancePreset.LOW_RAM_4GB, PerformancePreset.BATTERY_SAVER -> 1536
                PerformancePreset.ULTRA -> 2560
                else -> 2048
            }
            total <= 8800L -> when (preset) {
                PerformancePreset.LOW_RAM_4GB, PerformancePreset.BATTERY_SAVER -> 2048
                PerformancePreset.ULTRA -> 4096
                else -> 3072
            }
            else -> when (preset) {
                PerformancePreset.LOW_RAM_4GB, PerformancePreset.BATTERY_SAVER -> 2048
                PerformancePreset.ULTRA -> 5120
                else -> 4096
            }
        }
        return raw.coerceIn(512, safeMax)
    }

    /**
     * Generates GC-tuned JVM flags designed for low stutter and tight memory footprint on Android.
     * Specifically optimized for 4GB RAM phones to avoid OOM kills and GC freeze spikes.
     */
    fun buildOptimizedJvmArgs(
        ramMb: Int,
        javaMajor: Int,
        telemetry: DeviceTelemetry,
        preset: PerformancePreset,
        experimental: Boolean = false
    ): String {
        val isLowRam = telemetry.is4GbClassDevice || preset == PerformancePreset.LOW_RAM_4GB
        val base = mutableListOf<String>()
        base += "-Xms${(ramMb / 2).coerceAtLeast(384)}M"
        base += "-Xmx${ramMb}M"

        if (javaMajor >= 17) {
            base += "-XX:+UseG1GC"
            base += "-XX:+ParallelRefProcEnabled"
            base += "-XX:MaxGCPauseMillis=${if (isLowRam) 28 else 45}"
            base += "-XX:+UnlockExperimentalVMOptions"
            base += "-XX:+DisableExplicitGC"
            base += "-XX:G1NewSizePercent=${if (isLowRam) 20 else 30}"
            base += "-XX:G1MaxNewSizePercent=${if (isLowRam) 35 else 40}"
            base += "-XX:G1HeapRegionSize=${if (isLowRam) "4M" else "8M"}"
            base += "-XX:G1ReservePercent=${if (isLowRam) 15 else 20}"
            base += "-XX:InitiatingHeapOccupancyPercent=${if (isLowRam) 20 else 15}"
            base += "-XX:G1MixedGCLiveThresholdPercent=85"
            base += "-XX:SurvivorRatio=32"
            if (isLowRam) {
                base += "-XX:MaxDirectMemorySize=256M"
                base += "-XX:+UseStringDeduplication"
            }
            if (experimental) {
                base += "-XX:+AlwaysPreTouch"
                base += "-Dfml.ignoreInvalidMinecraftCertificates=true"
            }
        } else {
            // Java 8 tuning for older Minecraft versions (1.8.9 - 1.16.5)
            base += "-XX:+UseG1GC"
            base += "-XX:MaxGCPauseMillis=35"
            base += "-XX:+DisableExplicitGC"
            base += "-XX:G1HeapRegionSize=4M"
        }

        // Prevent LWJGL/Log4j bloat and reduce background thread contention on mobile CPUs
        base += "-Dlog4j2.formatMsgNoLookups=true"
        base += "-Dorg.lwjgl.util.NoChecks=true"
        return base.joinToString(" ")
    }

    fun recommendPreset(telemetry: DeviceTelemetry): PerformancePreset {
        return when {
            telemetry.isBatterySaverOn -> PerformancePreset.BATTERY_SAVER
            telemetry.is4GbClassDevice -> PerformancePreset.LOW_RAM_4GB
            telemetry.totalRamMb <= 6500L -> PerformancePreset.BALANCED
            telemetry.totalRamMb <= 9000L -> PerformancePreset.HIGH_PERFORMANCE
            else -> PerformancePreset.ULTRA
        }
    }

    fun autoOptimize(telemetry: DeviceTelemetry, javaMajor: Int, experimental: Boolean): OptimizationResult {
        val preset = recommendPreset(telemetry)
        val ramMb = computeRecommendedRamMb(telemetry, preset)
        val jvmArgs = buildOptimizedJvmArgs(ramMb, javaMajor, telemetry, preset, experimental)
        val tips = buildList {
            if (telemetry.is4GbClassDevice) {
                add("Detected ${telemetry.totalRamMb / 1024.0} GB RAM class: capped JVM heap at ${ramMb} MB to keep Android LMK from killing the game.")
                add("Install Fabric + Sodium + Lithium + FerriteCore + EntityCulling from Mod Manager for maximum real FPS gain.")
                add("Resolution scale set to ${preset.resolutionScale}% with GL4ES for lower GPU fill-rate pressure.")
            } else {
                add("Configured ${ramMb} MB heap (${telemetry.totalRamMb / 1024.0} GB total detected) with low-pause G1GC.")
                add("Use ${if (telemetry.supportsVulkan) "Zink/Vulkan or GL4ES" else "GL4ES"} based on hardware driver stability.")
            }
            if (telemetry.thermalStatusLabel != "Nominal") {
                add("Device thermal status is ${telemetry.thermalStatusLabel}; lower framerate cap helps avoid throttling.")
            }
        }
        return OptimizationResult(
            preset = preset,
            recommendedRamMb = ramMb,
            recommendedJvmArgs = jvmArgs,
            summary = "Applied ${preset.title} (${ramMb} MB heap, ${preset.renderDistance} chunks, ${preset.resolutionScale}% scale)",
            tips = tips
        )
    }

    fun generateMinecraftOptionsTxt(settings: LauncherSettingsState): String {
        val gfxId = when (settings.graphicsQuality) {
            "Fast" -> 0
            "Fancy" -> 1
            "Fabulous" -> 2
            else -> 0
        }
        val particleId = when (settings.particles) {
            "All" -> 0
            "Decreased" -> 1
            "Minimal" -> 2
            else -> 2
        }
        val mipmapVal = when (settings.mipmaps) {
            "Off" -> 0
            "1x" -> 1
            "2x" -> 2
            "4x" -> 4
            "On" -> 2
            else -> 0
        }
        return """
            # Generated by GOPAL GAME'S Launcher Optimizer
            renderDistance:${settings.renderDistance}
            simulationDistance:${settings.simulationDistance}
            maxFps:${settings.maxFramerate}
            enableVsync:${settings.vsync}
            graphicsMode:$gfxId
            particles:$particleId
            mipmapLevels:$mipmapVal
            ao:${settings.graphicsQuality != "Fast"}
            entityShadows:${settings.graphicsQuality == "Fabulous"}
            biomeBlendRadius:${if (settings.activePreset == PerformancePreset.LOW_RAM_4GB) 0 else 2}
            cloudRenderMode:${if (settings.graphicsQuality == "Fast") "\"false\"" else "\"fancy\""}
        """.trimIndent()
    }
}
