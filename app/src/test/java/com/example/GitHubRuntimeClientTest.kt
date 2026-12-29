package com.example

import com.example.runtime.ArchiveExtractor
import com.example.runtime.GitHubRuntimeClient
import com.example.runtime.JavaRuntimeManager
import com.example.runtime.RuntimeArchitecture
import com.example.storage.LauncherFiles
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream
import org.apache.commons.compress.compressors.gzip.GzipCompressorOutputStream
import org.apache.commons.compress.compressors.xz.XZCompressorOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest

@RunWith(RobolectricTestRunner::class)
class GitHubRuntimeClientTest {

    private fun arm64Profile() = RuntimeArchitecture.resolveProfile(
        supportedAbis = listOf("arm64-v8a", "armeabi-v7a"),
        supported64BitAbis = listOf("arm64-v8a"),
        supported32BitAbis = listOf("armeabi-v7a"),
        is64BitProcess = true
    )

    private fun writePosixTarEntry(out: java.io.OutputStream, name: String, data: ByteArray, mode: Int = 0b110_100_100) {
        val header = ByteArray(512)
        val nameBytes = name.toByteArray(Charsets.UTF_8)
        System.arraycopy(nameBytes, 0, header, 0, nameBytes.size.coerceAtMost(100))
        val modeStr = "%07o\u0000".format(mode).toByteArray(Charsets.US_ASCII)
        System.arraycopy(modeStr, 0, header, 100, 8)
        val uidStr = "0000000\u0000".toByteArray(Charsets.US_ASCII)
        System.arraycopy(uidStr, 0, header, 108, 8)
        System.arraycopy(uidStr, 0, header, 116, 8)
        val sizeStr = "%011o\u0000".format(data.size).toByteArray(Charsets.US_ASCII)
        System.arraycopy(sizeStr, 0, header, 124, 12)
        val mtimeStr = "00000000000\u0000".toByteArray(Charsets.US_ASCII)
        System.arraycopy(mtimeStr, 0, header, 136, 12)
        for (i in 148 until 156) header[i] = ' '.code.toByte()
        header[156] = '0'.code.toByte() // regular file
        val magic = "ustar\u000000".toByteArray(Charsets.US_ASCII)
        System.arraycopy(magic, 0, header, 257, 8)
        val sum = header.sumOf { it.toInt() and 0xFF }
        val chkStr = "%06o\u0000 ".format(sum).toByteArray(Charsets.US_ASCII)
        System.arraycopy(chkStr, 0, header, 148, 8)
        out.write(header)
        out.write(data)
        val rem = data.size % 512
        if (rem != 0) out.write(ByteArray(512 - rem))
    }

    private fun createTarXzBytes(
        topDir: String = "jre21-android-aarch64",
        javaVersion: String = "21.0.5",
        osArch: String = "aarch64",
        evilEntry: String? = null
    ): ByteArray {
        val baos = ByteArrayOutputStream()
        XZCompressorOutputStream(baos).use { xzos ->
            if (evilEntry != null) {
                writePosixTarEntry(xzos, evilEntry, "bad".toByteArray())
            }
            val rel = "JAVA_VERSION=\"$javaVersion\"\nOS_NAME=\"Linux\"\nOS_ARCH=\"$osArch\"\n".toByteArray()
            writePosixTarEntry(xzos, "$topDir/release", rel)
            writePosixTarEntry(xzos, "$topDir/bin/java", "#!/bin/sh\necho ok".toByteArray(), mode = 0b111_101_101)
            writePosixTarEntry(xzos, "$topDir/lib/libjli.so", "ELF_TEST_LIB".toByteArray(), mode = 0b111_101_101)
            xzos.write(ByteArray(1024)) // end-of-archive blocks
        }
        return baos.toByteArray()
    }

    private fun createTarGzFile(target: File): File {
        FileOutputStream(target).use { fos ->
            GzipCompressorOutputStream(fos).use { gzos ->
                val rel = "JAVA_VERSION=\"17.0.12\"\nOS_NAME=\"Linux\"\nOS_ARCH=\"aarch64\"\n".toByteArray()
                writePosixTarEntry(gzos, "jre17/release", rel)
                writePosixTarEntry(gzos, "jre17/bin/java", "#!/bin/sh".toByteArray(), mode = 0b111_101_101)
                gzos.write(ByteArray(1024))
            }
        }
        return target
    }

    private fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    @Test
    fun parseReleasesJson_filtersAndroidAbiVersionsAndExcludesDesktopOrIos() {
        val sampleJson = """
            [
              {
                "tag_name": "jre-2025.01",
                "name": "Android OpenJDK 2025.01",
                "published_at": "2025-01-15T12:00:00Z",
                "draft": false,
                "assets": [
                  {
                    "name": "jre21-android-aarch64.tar.xz",
                    "browser_download_url": "https://github.com/AngelAuraMC/angelauramc-openjdk-build/releases/download/jre-2025.01/jre21-android-aarch64.tar.xz",
                    "size": 45000000,
                    "digest": "sha256:0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef"
                  },
                  {
                    "name": "jre17-android-aarch64.tar.xz",
                    "browser_download_url": "https://github.com/AngelAuraMC/angelauramc-openjdk-build/releases/download/jre-2025.01/jre17-android-aarch64.tar.xz",
                    "size": 41000000
                  },
                  {
                    "name": "jre8-android-arm.tar.xz",
                    "browser_download_url": "https://github.com/AngelAuraMC/angelauramc-openjdk-build/releases/download/jre-2025.01/jre8-android-arm.tar.xz",
                    "size": 32000000
                  },
                  {
                    "name": "jre21-ios-arm64.tar.xz",
                    "browser_download_url": "https://example.com/ios.tar.xz",
                    "size": 50000000
                  },
                  {
                    "name": "jre21-windows-x64.zip",
                    "browser_download_url": "https://example.com/win.zip",
                    "size": 60000000
                  },
                  {
                    "name": "jre21-linux-aarch64.tar.gz",
                    "browser_download_url": "https://example.com/desktop-linux.tar.gz",
                    "size": 60000000
                  },
                  {
                    "name": "jre21-android-aarch64-debuginfo.tar.xz",
                    "browser_download_url": "https://example.com/dbg.tar.xz",
                    "size": 90000000
                  },
                  {
                    "name": "SHA256SUMS.txt",
                    "browser_download_url": "https://example.com/SHA256SUMS.txt",
                    "size": 500
                  }
                ]
              }
            ]
        """.trimIndent()

        val client = GitHubRuntimeClient(OkHttpClient())
        val arm64Assets = client.parseReleasesJson(sampleJson, targetAbi = "arm64-v8a")
        assertEquals(2, arm64Assets.size)
        assertEquals(17, arm64Assets[0].javaMajor)
        assertEquals(21, arm64Assets[1].javaMajor)
        assertEquals("0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef", arm64Assets[1].sha256)
        assertNotNull(arm64Assets[0].checksumAssetUrl)

        val arm32Assets = client.parseReleasesJson(sampleJson, targetAbi = "armeabi-v7a")
        assertEquals(1, arm32Assets.size)
        assertEquals(8, arm32Assets[0].javaMajor)
        assertEquals("armeabi-v7a", arm32Assets[0].androidAbi)
    }

    @Test
    fun parseSha256FromChecksumText_matchesSpecificFilename() {
        val client = GitHubRuntimeClient(OkHttpClient())
        val h1 = "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"
        val h2 = "bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb"
        val text = "$h1  jre17-android-aarch64.tar.xz\n$h2 *jre21-android-aarch64.tar.xz\n"
        assertEquals(h2, client.parseSha256FromChecksumText(text, "jre21-android-aarch64.tar.xz"))
    }

    @Test
    fun archiveExtractor_handlesTarGzAndBlocksTarSlip() {
        val ctx = RuntimeEnvironment.getApplication()
        val gzFile = createTarGzFile(File(ctx.cacheDir, "test_jre17.tar.gz"))
        val outDir = File(ctx.cacheDir, "extract_gz").apply { deleteRecursively() }
        val stats = ArchiveExtractor.extractArchive(gzFile, "test_jre17.tar.gz", outDir)
        assertEquals(2, stats.filesExtracted)
        assertTrue(File(outDir, "release").exists())
        assertTrue(File(outDir, "bin/java").exists())

        val evilFile = File(ctx.cacheDir, "evil.tar.xz").apply {
            writeBytes(createTarXzBytes(evilEntry = "../../pwned.txt"))
        }
        val evilOut = File(ctx.cacheDir, "extract_evil").apply { deleteRecursively() }
        val blocked = runCatching { ArchiveExtractor.extractArchive(evilFile, "evil.tar.xz", evilOut) }.isFailure
        assertTrue("Tar Slip path traversal must be blocked", blocked)
        gzFile.delete()
        evilFile.delete()
        outDir.deleteRecursively()
        evilOut.deleteRecursively()
    }

    @Test
    fun endToEndDownloadVerifyExtractInstallAndReuse() {
        runBlocking {
            val ctx = RuntimeEnvironment.getApplication()
            val files = LauncherFiles(ctx)
            val mgr = JavaRuntimeManager(files, ctx)
            val abi = arm64Profile()

            val archiveBytes = createTarXzBytes(javaVersion = "21.0.5", osArch = "aarch64")
            val expectedSha = sha256Hex(archiveBytes)
            val fakeApiJson = """
                [{
                  "tag_name": "openjdk-21-test",
                  "name": "Test OpenJDK 21",
                  "published_at": "2025-02-01T00:00:00Z",
                  "draft": false,
                  "assets": [{
                    "name": "jre21-android-aarch64.tar.xz",
                    "browser_download_url": "https://github.com/AngelAuraMC/angelauramc-openjdk-build/releases/download/openjdk-21-test/jre21-android-aarch64.tar.xz",
                    "size": ${archiveBytes.size},
                    "digest": "sha256:$expectedSha"
                  }]
                }]
            """.trimIndent()

            var downloadCalls = 0
            val mockHttp = OkHttpClient.Builder()
                .addInterceptor { chain ->
                    val url = chain.request().url.toString()
                    when {
                        url.contains("/releases") && !url.contains("/download/") -> {
                            Response.Builder()
                                .request(chain.request())
                                .protocol(Protocol.HTTP_1_1)
                                .code(200)
                                .message("OK")
                                .body(fakeApiJson.toResponseBody("application/json".toMediaType()))
                                .build()
                        }
                        url.endsWith("jre21-android-aarch64.tar.xz") -> {
                            downloadCalls++
                            Response.Builder()
                                .request(chain.request())
                                .protocol(Protocol.HTTP_1_1)
                                .code(200)
                                .message("OK")
                                .body(archiveBytes.toResponseBody("application/octet-stream".toMediaType()))
                                .build()
                        }
                        else -> Response.Builder()
                            .request(chain.request())
                            .protocol(Protocol.HTTP_1_1)
                            .code(404)
                            .message("Not Found")
                            .body("".toResponseBody(null))
                            .build()
                    }
                }
                .build()

            val client = GitHubRuntimeClient(mockHttp)
            val discovered = client.fetchAvailableReleases("arm64-v8a").getOrThrow()
            assertEquals(1, discovered.size)
            val asset = discovered.first()

            val tempArchive = File(files.javaRuntimesDir, asset.assetName)
            val actualSha = client.downloadAssetToFile(asset, tempArchive, asset.sha256) { }.getOrThrow()
            assertEquals(expectedSha, actualSha)
            assertEquals(1, downloadCalls)

            val installed = mgr.installFromLocalZipFile(
                zipFile = tempArchive,
                targetMajor = asset.javaMajor,
                abiProfile = abi,
                sourceType = "github_release",
                archiveSha256 = actualSha,
                packageVersion = asset.releaseTag,
                archiveFileNameHint = asset.assetName
            )
            assertEquals(21, installed.majorVersion)
            assertTrue(mgr.isRuntimeAlreadyValid(21, abi))
            assertFalse("Cleanup temp archive after install", !tempArchive.delete())
            // Clean up test runtime
            mgr.deleteRuntime(21, "arm64-v8a")
        }
    }
}
