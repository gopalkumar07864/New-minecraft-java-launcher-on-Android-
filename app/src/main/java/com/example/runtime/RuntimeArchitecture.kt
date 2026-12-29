package com.example.runtime

import android.os.Build
import android.os.Process

enum class SupportedArmAbi(val abiName: String, val jdkArchAlias: String, val is64Bit: Boolean) {
    ARM64_V8A("arm64-v8a", "aarch64", true),
    ARMEABI_V7A("armeabi-v7a", "arm", false)
}

data class DeviceAbiProfile(
    val primaryDeviceAbi: String,
    val processAbi: String,
    val supportedAbis: List<String>,
    val supported64BitAbis: List<String>,
    val supported32BitAbis: List<String>,
    val is64BitProcess: Boolean,
    val is64BitDevice: Boolean,
    val matchedArmAbi: SupportedArmAbi?,
    val isSupportedAndroidArm: Boolean,
    val statusNote: String
) {
    val shortLabel: String
        get() = buildString {
            append(processAbi)
            append(if (is64BitProcess) " (64-bit process)" else " (32-bit process)")
        }
}

object RuntimeArchitecture {

    fun detectCurrentDevice(): DeviceAbiProfile {
        val supported = Build.SUPPORTED_ABIS?.toList().orEmpty()
        val supported64 = Build.SUPPORTED_64_BIT_ABIS?.toList().orEmpty()
        val supported32 = Build.SUPPORTED_32_BIT_ABIS?.toList().orEmpty()
        val is64BitProcess = runCatching { Process.is64Bit() }.getOrDefault(
            supported.firstOrNull()?.contains("64") == true
        )
        return resolveProfile(
            supportedAbis = supported,
            supported64BitAbis = supported64,
            supported32BitAbis = supported32,
            is64BitProcess = is64BitProcess
        )
    }

    /**
     * Pure resolver (unit-testable without device globals).
     * Never assumes a 64-bit CPU means a 64-bit Android OS/process.
     */
    fun resolveProfile(
        supportedAbis: List<String>,
        supported64BitAbis: List<String>,
        supported32BitAbis: List<String>,
        is64BitProcess: Boolean
    ): DeviceAbiProfile {
        val primary = supportedAbis.firstOrNull()?.ifBlank { "unknown" } ?: "unknown"
        val is64BitDevice = supported64BitAbis.isNotEmpty()

        val processAbi = if (is64BitProcess) {
            supported64BitAbis.firstOrNull()
                ?: supportedAbis.firstOrNull { it == "arm64-v8a" || it == "x86_64" }
                ?: primary
        } else {
            supported32BitAbis.firstOrNull()
                ?: supportedAbis.firstOrNull { it == "armeabi-v7a" || it == "x86" }
                ?: primary
        }

        val matchedArm = when (processAbi) {
            "arm64-v8a" -> SupportedArmAbi.ARM64_V8A
            "armeabi-v7a" -> SupportedArmAbi.ARMEABI_V7A
            else -> null
        }

        val note = when {
            matchedArm == SupportedArmAbi.ARM64_V8A ->
                "ARM64 64-bit Android process ready for Android OpenJDK arm64-v8a runtimes."
            matchedArm == SupportedArmAbi.ARMEABI_V7A && is64BitDevice ->
                "64-bit CPU detected, but Android/app is running a 32-bit process (armeabi-v7a). Only 32-bit compatible native runtimes can load."
            matchedArm == SupportedArmAbi.ARMEABI_V7A ->
                "ARMv7 32-bit Android process detected (armeabi-v7a). Java 8 has legacy ARM32 support; Java 17/21 require ARM64."
            else ->
                "Architecture unsupported ($processAbi): GOPAL GAME'S targets Android ARM (arm64-v8a / armeabi-v7a)."
        }

        return DeviceAbiProfile(
            primaryDeviceAbi = primary,
            processAbi = processAbi,
            supportedAbis = supportedAbis,
            supported64BitAbis = supported64BitAbis,
            supported32BitAbis = supported32BitAbis,
            is64BitProcess = is64BitProcess,
            is64BitDevice = is64BitDevice,
            matchedArmAbi = matchedArm,
            isSupportedAndroidArm = matchedArm != null,
            statusNote = note
        )
    }

    /**
     * Strictly verifies that a runtime's `release` file `OS_ARCH` (and optional `OS_NAME`)
     * matches the Android process ABI and rejects desktop Windows/Linux/x86 JDKs.
     */
    fun isReleaseCompatibleWithProcessAbi(
        osName: String?,
        osArch: String?,
        profile: DeviceAbiProfile
    ): Pair<Boolean, String> {
        val cleanOs = osName.orEmpty().trim().lowercase()
        val cleanArch = osArch.orEmpty().trim().lowercase()

        if (cleanOs.contains("windows") || cleanOs.contains("mac") || cleanOs.contains("darwin")) {
            return false to "Incompatible desktop JDK ($osName). Android requires an Android-compiled OpenJDK build."
        }
        if (cleanArch.isBlank()) {
            return true to "Architecture field missing in release file; native binary verification required."
        }

        return when (profile.processAbi) {
            "arm64-v8a" -> {
                val ok = cleanArch.contains("aarch64") || cleanArch.contains("arm64")
                if (ok) true to "Matched arm64-v8a ($osArch)"
                else false to "Architecture mismatch: archive is '$osArch', device process requires 'aarch64' (arm64-v8a)."
            }
            "armeabi-v7a" -> {
                val ok = (cleanArch == "arm" || cleanArch.contains("aarch32") || cleanArch.contains("armv7") || cleanArch.contains("arm32")) &&
                    !cleanArch.contains("64")
                if (ok) true to "Matched armeabi-v7a ($osArch)"
                else false to "Architecture mismatch: archive is '$osArch', device process requires 32-bit 'arm' (armeabi-v7a)."
            }
            "x86_64" -> {
                val ok = cleanArch.contains("x86_64") || cleanArch.contains("amd64")
                if (ok) true to "Matched x86_64 ($osArch)"
                else false to "Architecture mismatch: archive is '$osArch', process is x86_64."
            }
            "x86" -> {
                val ok = (cleanArch.contains("i386") || cleanArch.contains("i686") || cleanArch == "x86") &&
                    !cleanArch.contains("64")
                if (ok) true to "Matched x86 ($osArch)"
                else false to "Architecture mismatch: archive is '$osArch', process is x86."
            }
            else -> false to "Architecture unsupported (${profile.processAbi})."
        }
    }
}
