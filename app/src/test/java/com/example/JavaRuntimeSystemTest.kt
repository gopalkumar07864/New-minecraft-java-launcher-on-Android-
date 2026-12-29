package com.example

import com.example.core.RuntimeStatusKind
import com.example.runtime.JavaRuntimeManager
import com.example.runtime.RuntimeArchitecture
import com.example.storage.LauncherFiles
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
class JavaRuntimeSystemTest {

    private fun arm64Profile() = RuntimeArchitecture.resolveProfile(
        supportedAbis = listOf("arm64-v8a", "armeabi-v7a"),
        supported64BitAbis = listOf("arm64-v8a"),
        supported32BitAbis = listOf("armeabi-v7a"),
        is64BitProcess = true
    )

    private fun arm32On64CpuProfile() = RuntimeArchitecture.resolveProfile(
        supportedAbis = listOf("arm64-v8a", "armeabi-v7a"),
        supported64BitAbis = listOf("arm64-v8a"),
        supported32BitAbis = listOf("armeabi-v7a"),
        is64BitProcess = false
    )

    private fun createSyntheticRuntimeZip(
        targetFile: File,
        javaVersion: String = "21.0.4",
        osName: String = "Linux",
        osArch: String = "aarch64",
        includeExecutable: Boolean = true,
        includeNativeSo: Boolean = true,
        topFolder: String = "jre-21",
        zipSlipEntry: String? = null
    ): File {
        targetFile.parentFile?.mkdirs()
        ZipOutputStream(FileOutputStream(targetFile)).use { zos ->
            if (zipSlipEntry != null) {
                zos.putNextEntry(ZipEntry(zipSlipEntry))
                zos.write("malicious".toByteArray())
                zos.closeEntry()
            }
            zos.putNextEntry(ZipEntry("$topFolder/release"))
            zos.write("JAVA_VERSION=\"$javaVersion\"\nOS_NAME=\"$osName\"\nOS_ARCH=\"$osArch\"\n".toByteArray())
            zos.closeEntry()

            if (includeExecutable) {
                zos.putNextEntry(ZipEntry("$topFolder/bin/java"))
                zos.write("#!/bin/sh\necho java".toByteArray())
                zos.closeEntry()
            }
            if (includeNativeSo) {
                zos.putNextEntry(ZipEntry("$topFolder/lib/libjli.so"))
                zos.write("ELF_STUB_TEST_BYTES".toByteArray())
                zos.closeEntry()
            }
        }
        return targetFile
    }

    @Test
    fun architectureDetection_distinguishes32BitProcessOn64BitCpu() {
        val p64 = arm64Profile()
        assertEquals("arm64-v8a", p64.processAbi)
        assertTrue(p64.is64BitProcess)
        assertTrue(p64.isSupportedAndroidArm)

        val p32 = arm32On64CpuProfile()
        assertEquals("armeabi-v7a", p32.processAbi)
        assertFalse(p32.is64BitProcess)
        assertTrue(p32.is64BitDevice)
        assertTrue(p32.statusNote.contains("32-bit process"))

        val unsupported = RuntimeArchitecture.resolveProfile(
            supportedAbis = listOf("mips64"),
            supported64BitAbis = listOf("mips64"),
            supported32BitAbis = emptyList(),
            is64BitProcess = true
        )
        assertFalse(unsupported.isSupportedAndroidArm)
        assertTrue(unsupported.statusNote.contains("Architecture unsupported"))
    }

    @Test
    fun requiredJava_prefersOfficialMojangMetadataOverHeuristic() {
        val ctx = RuntimeEnvironment.getApplication()
        val files = LauncherFiles(ctx)
        val mgr = JavaRuntimeManager(files, ctx)

        assertEquals(8, mgr.requiredJavaForMinecraft("1.8.9"))
        assertEquals(8, mgr.requiredJavaForMinecraft("1.16.5"))
        assertEquals(17, mgr.requiredJavaForMinecraft("1.20.1"))
        assertEquals(21, mgr.requiredJavaForMinecraft("1.21.4"))

        val jsonFile = files.versionJsonFile("1.99.0")
        jsonFile.parentFile?.mkdirs()
        jsonFile.writeText("""{"id":"1.99.0","javaVersion":{"majorVersion":21}}""")
        assertEquals(21, mgr.requiredJavaForMinecraft("1.99.0"))
        jsonFile.delete()
    }

    @Test
    fun installVerifyReuseAndRemove_persistsAndPreservesWorlds() {
        runBlocking {
        val ctx = RuntimeEnvironment.getApplication()
        val files = LauncherFiles(ctx)
        val mgr = JavaRuntimeManager(files, ctx)
        val abi = arm64Profile()

        // Create a dummy world save to prove runtime removal never touches game data
        val worldDir = File(files.savesDir, "MySurvivalWorld").apply { mkdirs() }
        val levelDat = File(worldDir, "level.dat").apply { writeText("WORLD_DATA") }

        val zip = createSyntheticRuntimeZip(
            targetFile = File(ctx.cacheDir, "test_jre21.zip"),
            javaVersion = "21.0.4",
            osName = "Linux",
            osArch = "aarch64"
        )
        val result = mgr.installFromLocalZipFile(zip, targetMajor = 21, abiProfile = abi, sourceType = "test_zip")
        assertEquals(21, result.majorVersion)
        assertEquals("arm64-v8a", result.abi)
        assertTrue(result.installPath.contains("java-runtimes/java21/arm64-v8a"))
        assertEquals(64, result.archiveSha256.length)

        // Simulate app restart with a brand new manager instance
        val restartedMgr = JavaRuntimeManager(LauncherFiles(ctx), ctx)
        val record = restartedMgr.registry.find(21, "arm64-v8a")
        assertNotNull(record)
        assertTrue(record!!.isVerified)

        val check = restartedMgr.verifyRuntimeDir(File(record.installPath), 21, abi)
        assertTrue(check.isValid)
        assertEquals(RuntimeStatusKind.INSTALLED, check.statusKind)
        assertEquals("Runtime installed", check.message)

        // Corrupt executable -> verification must fail honestly
        File(record.installPath, "bin/java").delete()
        val corruptCheck = restartedMgr.verifyRuntimeDir(File(record.installPath), 21, abi)
        assertFalse(corruptCheck.isValid)
        assertEquals(RuntimeStatusKind.VERIFICATION_FAILED, corruptCheck.statusKind)

        // Repair returns honest failure when no bundled APK asset exists
        val repairCheck = restartedMgr.repairRuntime(21, abi)
        assertFalse(repairCheck.isValid)

        // Remove runtime -> worlds directory MUST remain untouched
        assertTrue(restartedMgr.deleteRuntime(21, "arm64-v8a"))
        assertTrue(levelDat.exists())
        assertEquals("WORLD_DATA", levelDat.readText())
        zip.delete()
        }
    }

    @Test
    fun installRejectsZipSlipDesktopJdkAndArchOrVersionMismatch() {
        val ctx = RuntimeEnvironment.getApplication()
        val files = LauncherFiles(ctx)
        val mgr = JavaRuntimeManager(files, ctx)
        val abi64 = arm64Profile()

        // 1. Zip Slip path traversal
        val slipZip = createSyntheticRuntimeZip(
            targetFile = File(ctx.cacheDir, "slip.zip"),
            zipSlipEntry = "../../escaped.txt"
        )
        val slipFailed = runCatching { mgr.installFromLocalZipFile(slipZip, 21, abi64) }.isFailure
        assertTrue("Zip Slip must be rejected", slipFailed)
        slipZip.delete()

        // 2. Desktop Windows JDK
        val winZip = createSyntheticRuntimeZip(
            targetFile = File(ctx.cacheDir, "win_jdk.zip"),
            osName = "Windows",
            osArch = "amd64"
        )
        val winRes = runCatching { mgr.installFromLocalZipFile(winZip, 21, abi64) }
        assertTrue("Desktop Windows JDK must be rejected", winRes.isFailure)
        winZip.delete()

        // 3. ARM32 archive on ARM64 process
        val archMismatchZip = createSyntheticRuntimeZip(
            targetFile = File(ctx.cacheDir, "arm32_jdk.zip"),
            osName = "Linux",
            osArch = "arm"
        )
        val archRes = runCatching { mgr.installFromLocalZipFile(archMismatchZip, 21, abi64) }
        assertTrue("ARM32 archive on ARM64 process must be rejected", archRes.isFailure)
        archMismatchZip.delete()

        // 4. Java 17 archive installed into Java 21 slot
        val verMismatchZip = createSyntheticRuntimeZip(
            targetFile = File(ctx.cacheDir, "jre17_wrong_slot.zip"),
            javaVersion = "17.0.12",
            osArch = "aarch64"
        )
        val verRes = runCatching { mgr.installFromLocalZipFile(verMismatchZip, 21, abi64) }
        assertTrue("Java major version mismatch must be rejected", verRes.isFailure)
        verMismatchZip.delete()
    }
}
