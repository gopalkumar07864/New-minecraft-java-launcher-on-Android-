package com.example.performance

import android.app.ActivityManager
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.PowerManager
import android.view.Choreographer
import android.view.Display
import com.example.core.DeviceTelemetry
import com.example.storage.LauncherFiles
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.io.File

class DeviceTelemetryMonitor(
    private val context: Context,
    private val files: LauncherFiles
) {
    private val _telemetry = MutableStateFlow(snapshotTelemetry(0, emptyList()))
    val telemetry: StateFlow<DeviceTelemetry> = _telemetry.asStateFlow()

    private var lastFrameNs = 0L
    private var frameCount = 0
    private var sampling = false
    private val fpsHistory = ArrayDeque<Int>(36)

    private val frameCallback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (!sampling) return
            if (lastFrameNs == 0L) {
                lastFrameNs = frameTimeNanos
            } else {
                frameCount++
                val elapsedNs = frameTimeNanos - lastFrameNs
                if (elapsedNs >= 1_000_000_000L) {
                    val fps = ((frameCount * 1_000_000_000.0) / elapsedNs).toInt().coerceIn(1, 240)
                    fpsHistory.addLast(fps)
                    if (fpsHistory.size > 32) fpsHistory.removeFirst()
                    _telemetry.value = snapshotTelemetry(fps, fpsHistory.toList())
                    frameCount = 0
                    lastFrameNs = frameTimeNanos
                }
            }
            Choreographer.getInstance().postFrameCallback(this)
        }
    }

    fun start() {
        if (sampling) return
        sampling = true
        lastFrameNs = 0L
        frameCount = 0
        refreshNow()
        Choreographer.getInstance().postFrameCallback(frameCallback)
    }

    fun stop() {
        sampling = false
        Choreographer.getInstance().removeFrameCallback(frameCallback)
    }

    fun refreshNow() {
        val currentFps = _telemetry.value.measuredFps
        _telemetry.value = snapshotTelemetry(currentFps, fpsHistory.toList())
    }

    fun trimLauncherMemory() {
        System.gc()
        refreshNow()
    }

    private fun snapshotTelemetry(measuredFps: Int, history: List<Int>): DeviceTelemetry {
        val am = context.getSystemService(ActivityManager::class.java)
        val memInfo = ActivityManager.MemoryInfo()
        am?.getMemoryInfo(memInfo)

        val totalMb = (memInfo.totalMem / (1024L * 1024L)).coerceAtLeast(1L)
        val availMb = (memInfo.availMem / (1024L * 1024L)).coerceAtLeast(0L)
        val usedMb = (totalMb - availMb).coerceAtLeast(0L)

        val rt = Runtime.getRuntime()
        val heapUsedMb = (rt.totalMemory() - rt.freeMemory()) / (1024L * 1024L)
        val heapMaxMb = rt.maxMemory() / (1024L * 1024L)

        val is4GbClass = totalMb <= 4600L
        val glEsVersion = am?.deviceConfigurationInfo?.glEsVersion ?: "3.0"

        val pm = context.packageManager
        val hasVulkan = pm.hasSystemFeature(PackageManager.FEATURE_VULKAN_HARDWARE_LEVEL)
        val vulkanVersion = readVulkanVersion(pm, hasVulkan)

        val displayManager = context.getSystemService(DisplayManager::class.java)
        val refreshRate = displayManager?.getDisplay(Display.DEFAULT_DISPLAY)?.refreshRate?.toInt() ?: 60

        val powerManager = context.getSystemService(PowerManager::class.java)
        val batterySaverOn = powerManager?.isPowerSaveMode == true
        val thermalLabel = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            when (powerManager?.currentThermalStatus) {
                PowerManager.THERMAL_STATUS_NONE -> "Nominal"
                PowerManager.THERMAL_STATUS_LIGHT -> "Warm"
                PowerManager.THERMAL_STATUS_MODERATE -> "Moderate"
                PowerManager.THERMAL_STATUS_SEVERE -> "Hot"
                PowerManager.THERMAL_STATUS_CRITICAL,
                PowerManager.THERMAL_STATUS_EMERGENCY,
                PowerManager.THERMAL_STATUS_SHUTDOWN -> "Throttling"
                else -> "Nominal"
            }
        } else {
            "Nominal"
        }

        val storageTotalGb = files.getStorageTotalBytes() / (1024.0 * 1024.0 * 1024.0)
        val storageFreeGb = files.getStorageFreeBytes() / (1024.0 * 1024.0 * 1024.0)

        return DeviceTelemetry(
            totalRamMb = totalMb,
            availableRamMb = availMb,
            usedRamMb = usedMb,
            appHeapUsedMb = heapUsedMb,
            appHeapMaxMb = heapMaxMb,
            isLowRamDevice = am?.isLowRamDevice == true || is4GbClass,
            is4GbClassDevice = is4GbClass,
            cpuCores = Runtime.getRuntime().availableProcessors(),
            cpuModel = readCpuModel(),
            cpuMaxFreqMhz = readMaxCpuFreqMhz(),
            primaryAbi = Build.SUPPORTED_ABIS.firstOrNull() ?: "unknown",
            supportedAbis = Build.SUPPORTED_ABIS.toList(),
            glEsVersion = glEsVersion,
            supportsVulkan = hasVulkan,
            vulkanVersion = vulkanVersion,
            storageTotalGb = storageTotalGb,
            storageFreeGb = storageFreeGb,
            refreshRateHz = refreshRate,
            measuredFps = if (measuredFps > 0) measuredFps else refreshRate,
            fpsHistory = if (history.isNotEmpty()) history else listOf(refreshRate),
            thermalStatusLabel = thermalLabel,
            isBatterySaverOn = batterySaverOn,
            androidVersionLabel = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
            deviceModel = "${Build.MANUFACTURER} ${Build.MODEL}".trim()
        )
    }

    private fun readVulkanVersion(pm: PackageManager, hasVulkan: Boolean): String {
        if (!hasVulkan) return "Unsupported"
        return runCatching {
            val features = pm.systemAvailableFeatures
            val vk = features.firstOrNull { it.name == PackageManager.FEATURE_VULKAN_HARDWARE_VERSION }
            val v = vk?.version ?: return@runCatching "1.0+"
            val major = (v shr 22) and 0x3FF
            val minor = (v shr 12) and 0x3FF
            "$major.$minor"
        }.getOrDefault("1.0+")
    }

    private fun readCpuModel(): String {
        return runCatching {
            val soc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) Build.SOC_MODEL else ""
            if (soc.isNotBlank() && soc != Build.UNKNOWN) return soc
            val lines = File("/proc/cpuinfo").readLines()
            val hw = lines.firstOrNull { it.startsWith("Hardware") }?.substringAfter(":")?.trim()
            val model = lines.firstOrNull { it.startsWith("model name") }?.substringAfter(":")?.trim()
            hw?.takeIf { it.isNotBlank() } ?: model?.takeIf { it.isNotBlank() } ?: Build.HARDWARE
        }.getOrDefault(Build.HARDWARE)
    }

    private fun readMaxCpuFreqMhz(): Int {
        return runCatching {
            val f = File("/sys/devices/system/cpu/cpu0/cpufreq/cpuinfo_max_freq")
            if (f.exists()) (f.readText().trim().toLong() / 1000L).toInt() else 0
        }.getOrDefault(0)
    }

    fun updateFpsOverride(fps: Int) {
        _telemetry.update { it.copy(measuredFps = fps) }
    }
}
