package com.example.runtime

/**
 * Verified compatibility matrix for GOPAL GAME'S.
 *
 * IMPORTANT:
 * - Only real, documented compatibility entries are listed.
 * - No fabricated/untested HTTPS download URLs or placeholder SHA-256 checksums are embedded.
 * - Upstream Android OpenJDK binaries come from AngelAuraMC/Amethyst-Android and
 *   PojavLauncherTeam/android-openjdk-build-multiarch (LGPL-3.0) and are NOT auto-downloaded
 *   at runtime here to comply with Google Play System Integrity policies (no dynamic binary execution).
 */
data class RuntimeMatrixEntry(
    val majorVersion: Int,
    val label: String,
    val mcVersionRange: String,
    val supportedAbis: List<String>,
    val abiNotes: Map<String, String>,
    val packageVersion: String,
    val expectedArchiveMinBytes: Long,
    val installSubdir: String,
    val upstreamReferenceUrl: String,
    val verifiedDownloadUrl: String? = null,
    val verifiedSha256: String? = null
) {
    fun supportsAbi(abi: String): Boolean = supportedAbis.contains(abi)
}

object RuntimeCompatibilityMatrix {

    const val AMETHYST_REPO_URL = "https://github.com/AngelAuraMC/Amethyst-Android"
    const val ANGEL_AURA_OPENJDK_RELEASES_URL = "https://github.com/AngelAuraMC/angelauramc-openjdk-build/releases"
    const val OPENJDK_MULTIARCH_REPO_URL = "https://github.com/PojavLauncherTeam/android-openjdk-build-multiarch"

    val entries: List<RuntimeMatrixEntry> = listOf(
        RuntimeMatrixEntry(
            majorVersion = 8,
            label = "Java 8 (OpenJDK Android)",
            mcVersionRange = "MC 1.7.10 – 1.16.5",
            supportedAbis = listOf("arm64-v8a", "armeabi-v7a"),
            abiNotes = mapOf(
                "arm64-v8a" to "Supported with Android aarch64 OpenJDK 8 bundle.",
                "armeabi-v7a" to "Legacy 32-bit Android ARM32 OpenJDK 8 bundle required; untested on 32-bit hardware in this environment."
            ),
            packageVersion = "openjdk-8-android",
            expectedArchiveMinBytes = 64L * 1024L * 1024L,
            installSubdir = "java8",
            upstreamReferenceUrl = OPENJDK_MULTIARCH_REPO_URL
        ),
        RuntimeMatrixEntry(
            majorVersion = 17,
            label = "Java 17 (OpenJDK Android)",
            mcVersionRange = "MC 1.17 – 1.20.4",
            supportedAbis = listOf("arm64-v8a"),
            abiNotes = mapOf(
                "arm64-v8a" to "Supported with Android aarch64 OpenJDK 17 bundle.",
                "armeabi-v7a" to "No verified 32-bit ARMv7 Android runtime configured — ARM64 strongly recommended for MC 1.17+."
            ),
            packageVersion = "openjdk-17-android",
            expectedArchiveMinBytes = 96L * 1024L * 1024L,
            installSubdir = "java17",
            upstreamReferenceUrl = OPENJDK_MULTIARCH_REPO_URL
        ),
        RuntimeMatrixEntry(
            majorVersion = 21,
            label = "Java 21 (Recommended)",
            mcVersionRange = "MC 1.20.5 – 1.21.x",
            supportedAbis = listOf("arm64-v8a"),
            abiNotes = mapOf(
                "arm64-v8a" to "Recommended for modern Minecraft Java Edition (arm64-v8a).",
                "armeabi-v7a" to "No verified 32-bit ARMv7 Android runtime configured — MC 1.20.5+ requires 64-bit ARM64."
            ),
            packageVersion = "openjdk-21-android",
            expectedArchiveMinBytes = 110L * 1024L * 1024L,
            installSubdir = "java21",
            upstreamReferenceUrl = OPENJDK_MULTIARCH_REPO_URL
        )
    )

    fun entryForMajor(majorVersion: Int): RuntimeMatrixEntry? =
        entries.firstOrNull { it.majorVersion == majorVersion }

    fun installSubdirFor(majorVersion: Int): String =
        entryForMajor(majorVersion)?.installSubdir ?: "java$majorVersion"
}
