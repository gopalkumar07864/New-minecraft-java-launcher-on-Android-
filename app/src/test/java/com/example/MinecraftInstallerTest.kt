package com.example

import com.example.core.LoaderType
import com.example.runtime.JavaRuntimeManager
import com.example.storage.LauncherFiles
import com.example.versionmanager.MojangApiClient
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.io.File
import java.security.MessageDigest

@RunWith(RobolectricTestRunner::class)
class MinecraftInstallerTest {

    private fun makeClient(): Pair<MojangApiClient, LauncherFiles> {
        val ctx = RuntimeEnvironment.getApplication()
        val files = LauncherFiles(ctx)
        val javaMgr = JavaRuntimeManager(files)
        val client = MojangApiClient(OkHttpClient(), files, javaMgr)
        return client to files
    }

    @Test
    fun parseManifest_doesNotTruncateClassicVersions() {
        val (client, _) = makeClient()
        val sb = StringBuilder("""{"versions":[""")
        for (i in 1..150) {
            if (i > 1) sb.append(',')
            sb.append("""{"id":"1.21.$i","type":"release","url":"https://example.com/$i.json","sha1":"abc","releaseTime":"2025-01-01T00:00:00+00:00"}""")
        }
        for (legacy in listOf("1.20.1", "1.16.5", "1.12.2", "1.8.9")) {
            sb.append(""",{"id":"$legacy","type":"release","url":"https://example.com/$legacy.json","sha1":"def","releaseTime":"2015-12-03T00:00:00+00:00"}""")
        }
        sb.append("""]}""")

        val versions = client.parseVersionManifest(sb.toString())
        val ids = versions.map { it.id }.toSet()
        assertTrue(versions.size >= 154)
        assertTrue(ids.contains("1.8.9"))
        assertTrue(ids.contains("1.12.2"))
        assertTrue(ids.contains("1.16.5"))
        assertTrue(ids.contains("1.20.1"))
        assertEquals(8, versions.first { it.id == "1.8.9" }.requiredJava)
        assertEquals(8, versions.first { it.id == "1.12.2" }.requiredJava)
        assertEquals(8, versions.first { it.id == "1.16.5" }.requiredJava)
        assertEquals(17, versions.first { it.id == "1.20.1" }.requiredJava)
    }

    @Test
    fun parseInstallPlan_extractsLibrariesNativesAssetIndexAndFabricMerge() {
        val (client, _) = makeClient()
        val baseJson = """
            {
              "id": "1.21.4",
              "mainClass": "net.minecraft.client.main.Main",
              "javaVersion": {"majorVersion": 21},
              "assetIndex": {"id": "19", "sha1": "0123456789abcdef0123456789abcdef01234567", "size": 450000, "url": "https://piston-meta.mojang.com/19.json"},
              "downloads": {
                "client": {"sha1": "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa", "size": 27000000, "url": "https://piston-data.mojang.com/client.jar"}
              },
              "logging": {
                "client": {
                  "file": {"id": "client-1.21.2.xml", "sha1": "bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb", "size": 1000, "url": "https://piston-data.mojang.com/log4j.xml"}
                }
              },
              "libraries": [
                {
                  "name": "com.mojang:brigadier:1.3.10",
                  "downloads": {
                    "artifact": {"path": "com/mojang/brigadier/1.3.10/brigadier-1.3.10.jar", "sha1": "cccccccccccccccccccccccccccccccccccccccc", "size": 80000, "url": "https://libraries.minecraft.net/com/mojang/brigadier/1.3.10/brigadier-1.3.10.jar"}
                  }
                },
                {
                  "name": "org.lwjgl:lwjgl-windows-only:3.3.3",
                  "rules": [{"action": "allow", "os": {"name": "windows"}}],
                  "downloads": {
                    "artifact": {"path": "org/lwjgl/win.jar", "sha1": "dddddddddddddddddddddddddddddddddddddddd", "size": 50000, "url": "https://libraries.minecraft.net/win.jar"}
                  }
                },
                {
                  "name": "org.lwjgl:lwjgl-platform:3.3.3",
                  "rules": [{"action": "allow", "os": {"name": "linux"}}],
                  "natives": {"linux": "natives-linux"},
                  "downloads": {
                    "classifiers": {
                      "natives-linux": {"path": "org/lwjgl/lwjgl-platform-3.3.3-natives-linux.jar", "sha1": "eeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeee", "size": 120000, "url": "https://libraries.minecraft.net/natives-linux.jar"}
                    }
                  }
                }
              ],
              "arguments": {"game": ["--username", "${'$'}{auth_player_name}", "--version", "${'$'}{version_name}"]}
            }
        """.trimIndent()

        val fabricJson = """
            {
              "id": "fabric-loader-0.16.9-1.21.4",
              "mainClass": "net.fabricmc.loader.impl.launch.knot.KnotClient",
              "libraries": [
                {"name": "net.fabricmc:fabric-loader:0.16.9", "url": "https://maven.fabricmc.net/", "sha1": "", "size": 0}
              ]
            }
        """.trimIndent()

        val plan = client.parseInstallPlan(baseJson, LoaderType.FABRIC, "0.16.9", fabricJson)
        assertEquals("fabric-loader-0.16.9-1.21.4", plan.versionId)
        assertEquals("net.fabricmc.loader.impl.launch.knot.KnotClient", plan.mainClass)
        assertEquals(21, plan.javaMajor)
        assertEquals("19", plan.assetIndexId)
        assertNotNull(plan.loggingArtifact)
        assertEquals(1, plan.libraries.size) // Windows-only library filtered out!
        assertEquals(1, plan.natives.size)
        assertEquals(1, plan.loaderLibraries.size)
        assertEquals(3, plan.classpathEntries.size) // loader lib + brigadier + client jar
    }

    @Test
    fun parseAssetObjects_generatesOfficialResourceUrlsAndPaths() {
        val (client, _) = makeClient()
        val hash = "abcdef0123456789abcdef0123456789abcdef01"
        val json = """{"objects":{"minecraft/sounds/ambient/cave.ogg":{"hash":"$hash","size":12345}}}"""
        val assets = client.parseAssetObjects(json)
        assertEquals(1, assets.size)
        assertEquals("assets/objects/ab/$hash", assets[0].relativePath)
        assertEquals("https://resources.download.minecraft.net/ab/$hash", assets[0].url)
        assertEquals(12345L, assets[0].sizeBytes)
    }

    @Test
    fun inspectVersionIntegrity_neverMarksJarOnlyAsComplete() {
        val (client, files) = makeClient()
        val vDir = files.versionDir("1.21.4").apply { mkdirs() }
        val jar = File(vDir, "1.21.4.jar")
        jar.writeBytes(ByteArray(1024) { 1 })

        val status = client.inspectVersionIntegrity("1.21.4")
        assertTrue(status.hasClientJar)
        assertFalse(status.isComplete)
        assertFalse(client.scanInstalledVersionIds().contains("1.21.4"))
        jar.delete()
    }

    @Test
    fun sha1Verification_detectsCorruptedAndValidFiles() {
        val (_, files) = makeClient()
        val tmp = File(files.cacheDir, "sha_test.bin")
        val content = "GOPAL GAME'S Minecraft Integrity Check".toByteArray()
        tmp.writeBytes(content)
        val expectedSha1 = MessageDigest.getInstance("SHA-1").digest(content)
            .joinToString("") { "%02x".format(it) }

        assertTrue(files.isFileValidSync(tmp, content.size.toLong(), expectedSha1))
        assertFalse(files.isFileValidSync(tmp, content.size.toLong() + 1, expectedSha1))
        assertFalse(files.isFileValidSync(tmp, content.size.toLong(), "0000000000000000000000000000000000000000"))
        tmp.delete()
    }
}
