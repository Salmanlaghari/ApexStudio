package com.apexstudio.app.data.drive

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.apexstudio.app.data.effect.DownloadedWorkspaceFilters
import com.apexstudio.app.data.fx.DownloadedEffectRepository
import com.apexstudio.app.data.packs.download.DownloadEngine
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.security.MessageDigest

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DriveStudioRepositoryTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Before
    fun setUp() {
        DriveStudioRepository.resetForTesting()
        ShaderSettingsStore.resetForTesting()
        context.filesDir.resolve("drive_studio").deleteRecursively()
        DriveStudioRepository.manifestIdOverride = "TestManifestFileId_123456"
    }

    @After
    fun tearDown() {
        DriveStudioRepository.resetForTesting()
        ShaderSettingsStore.resetForTesting()
        context.filesDir.resolve("drive_studio").deleteRecursively()
    }

    @Test
    fun `manifest keeps the exact item order with the new item first`() {
        val manifest = DriveStudioRepository.parseManifest(manifestJson(
            filterItem("first_new", SHADER_A) + "," + effectItem("second_new", SHADER_FX),
        ))
        assertEquals(listOf("first_new", "second_new"), manifest.items.map { it.id })
        assertEquals(DriveStudioRepository.Kind.FILTER, manifest.items[0].kind)
        assertEquals(DriveStudioRepository.Kind.EFFECT, manifest.items[1].kind)
        assertTrue(manifest.items.all { it.isNew })
        assertTrue(manifest.items[1].isAnimated)
        assertEquals("glsl_shader_v1", manifest.items[0].format)
        assertTrue(manifest.items[0].url.startsWith(RAW_BASE))
        assertTrue(manifest.items[0].url.endsWith("/first_new.frag"))
    }

    @Test
    fun `manifest rejects an item larger than one mebibyte`() {
        val oversized = filterItem("too_big", SHADER_A)
            .replace("\"sizeBytes\": ${SHADER_A.toByteArray().size}", "\"sizeBytes\": 1048577")
        val error = assertThrows(IllegalArgumentException::class.java) {
            DriveStudioRepository.parseManifest(manifestJson(oversized))
        }
        assertTrue(error.message.orEmpty().contains("1 MiB"))
    }

    @Test
    fun `manifest rejects the old numeric profile format`() {
        val legacy = filterItem("old_item", SHADER_A).replace("glsl_shader_v1", "grade_profile_v1")
        assertThrows(IllegalArgumentException::class.java) {
            DriveStudioRepository.parseManifest(manifestJson(legacy))
        }
    }

    @Test
    fun `direct file url uses the Drive uc export pattern`() {
        assertEquals(
            "https://drive.google.com/uc?export=download&id=AbCdEf123456",
            DriveStudioRepository.directDownloadUrl("AbCdEf123456"),
        )
    }

    @Test
    fun `download fetches only the tapped shader and never downloads it twice`() = kotlinx.coroutines.runBlocking {
        val fetcher = FakeFetcher(manifestJson(
            filterItem("first_new", SHADER_A) + "," + filterItem("second_new", SHADER_B),
        ))
        DriveStudioRepository.refresh(context, fetcher, forceRefresh = true)
        assertEquals(2, DriveStudioRepository.items.value.size)
        assertTrue(DriveStudioRepository.itemStates.value.values.all {
            it == DriveStudioRepository.ItemState.Available
        })

        val first = DriveStudioRepository.items.value.first()
        val state = DriveStudioRepository.downloadItem(context, first, fetcher)
        assertEquals(DriveStudioRepository.ItemState.Downloaded, state)
        assertEquals(listOf("item_first_new"), fetcher.itemRequests)
        assertNotNull(DownloadedShaderStore.find(first.filterPresetId))
        assertNotNull(DownloadedWorkspaceFilters.find(first.filterPresetId)?.shaderSource)
        assertTrue(DownloadedWorkspaceFilters.find(first.filterPresetId)!!.shaderSource!!.contains("shaderA"))
        assertNull(DownloadedShaderStore.find(DriveStudioRepository.items.value[1].filterPresetId))

        val again = DriveStudioRepository.downloadItem(context, first, fetcher)
        assertEquals(DriveStudioRepository.ItemState.Downloaded, again)
        assertEquals("A cached item must not download again", 1, fetcher.itemRequests.size)
    }

    @Test
    fun `failed download keeps the item unavailable and shows a retry state`() = kotlinx.coroutines.runBlocking {
        val fetcher = FakeFetcher(
            manifestJson(filterItem("first_new", SHADER_A)),
            failItems = true,
        )
        DriveStudioRepository.refresh(context, fetcher, forceRefresh = true)
        val item = DriveStudioRepository.items.value.single()
        val state = DriveStudioRepository.downloadItem(context, item, fetcher)
        assertTrue(state is DriveStudioRepository.ItemState.Failed)
        assertTrue((state as DriveStudioRepository.ItemState.Failed).canRetry)
        assertNull(DownloadedShaderStore.find(item.filterPresetId))
        assertNull(DownloadedWorkspaceFilters.find(item.filterPresetId))
        assertTrue(DriveStudioRepository.itemFile(context, item).let { !it.exists() })
    }

    @Test
    fun `malformed shader with a disallowed uniform is rejected and deleted`() = kotlinx.coroutines.runBlocking {
        val bad = SHADER_A.replace("uniform float u_bypass;", "uniform float u_bypass;\nuniform float u_evil;")
        val fetcher = FakeFetcher(manifestJson(filterItem("bad_one", bad)))
        DriveStudioRepository.refresh(context, fetcher, forceRefresh = true)
        val item = DriveStudioRepository.items.value.single()
        val state = DriveStudioRepository.downloadItem(context, item, fetcher)
        assertTrue(state is DriveStudioRepository.ItemState.Failed)
        assertNull(DownloadedShaderStore.find(item.filterPresetId))
        assertTrue(DriveStudioRepository.itemFile(context, item).let { !it.exists() })
    }

    @Test
    fun `manifest rejects a shader URL from another host`() {
        val foreign = filterItem("bad_host", SHADER_A, url = "https://example.com/bad_host.frag")
        assertThrows(IllegalArgumentException::class.java) {
            DriveStudioRepository.parseManifest(manifestJson(foreign))
        }
    }

    @Test
    fun `manifest rejects a URL whose file name does not match`() {
        val wrong = filterItem("wrong_name", SHADER_A, url = RAW_BASE + "other_file.frag")
        assertThrows(IllegalArgumentException::class.java) {
            DriveStudioRepository.parseManifest(manifestJson(wrong))
        }
    }

    @Test
    fun `downloaded effect is registered with its GLSL source and verifies`() = kotlinx.coroutines.runBlocking {
        val fetcher = FakeFetcher(manifestJson(effectItem("aurora_glass", SHADER_FX)))
        DriveStudioRepository.refresh(context, fetcher, forceRefresh = true)
        val item = DriveStudioRepository.items.value.single()
        val state = DriveStudioRepository.downloadItem(context, item, fetcher)
        assertEquals(DriveStudioRepository.ItemState.Downloaded, state)
        val effect = DownloadedEffectRepository.find(item.effectId)
        assertNotNull(effect)
        assertEquals("GLSL", effect!!.family)
        assertNotNull(effect.shaderSource)
        assertTrue(effect.shaderSource!!.contains("shaderFx"))
        assertNotNull(DownloadedEffectRepository.findVerified(item.effectId))
        assertEquals(1, DownloadedShaderStore.all().size)
    }

    @Test
    fun `cached verified shaders register again on rehydrate`() = kotlinx.coroutines.runBlocking {
        val fetcher = FakeFetcher(manifestJson(filterItem("first_new", SHADER_A)))
        DriveStudioRepository.refresh(context, fetcher, forceRefresh = true)
        val item = DriveStudioRepository.items.value.single()
        assertEquals(DriveStudioRepository.ItemState.Downloaded, DriveStudioRepository.downloadItem(context, item, fetcher))
        DownloadedShaderStore.resetForTesting()
        DownloadedWorkspaceFilters.resetForTesting()
        DriveStudioRepository.rehydrate(context)
        assertNotNull(DownloadedShaderStore.find(item.filterPresetId))
        assertEquals(DriveStudioRepository.ItemState.Downloaded, DriveStudioRepository.itemStates.value[item.id])
    }

    private fun manifestJson(items: String): String = """
        {
          "schema": "apexstudio_drive_v1",
          "version": 1,
          "folderId": "${DriveStudioRepository.FOLDER_ID}",
          "updatedAt": "2026-12-23",
          "items": [$items]
        }
    """.trimIndent()

    private fun filterItem(id: String, content: String, url: String = RAW_BASE + "$id.frag"): String = """
        {
          "id": "$id",
          "name": "Filter $id",
          "kind": "filter",
          "category": "Cinematic",
          "description": "Test filter",
          "url": "$url",
          "fileName": "$id.frag",
          "sizeBytes": ${content.toByteArray().size},
          "sha256": "${sha(content)}",
          "format": "glsl_shader_v1",
          "isNew": true,
          "isAnimated": false,
          "uniforms": ["u_tex", "u_texel", "u_strength", "u_brightness", "u_contrast", "u_saturation", "u_bypass"]
        }
    """.trimIndent()

    private fun effectItem(id: String, content: String): String = """
        {
          "id": "$id",
          "name": "Effect $id",
          "kind": "effect",
          "category": "animated_glow",
          "description": "Test effect",
          "url": "${RAW_BASE}$id.frag",
          "fileName": "$id.frag",
          "sizeBytes": ${content.toByteArray().size},
          "sha256": "${sha(content)}",
          "format": "glsl_shader_v1",
          "isNew": true,
          "isAnimated": true,
          "uniforms": ["u_tex", "u_texel", "u_strength", "u_time", "u_bypass"]
        }
    """.trimIndent()

    private fun sha(content: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(content.toByteArray())
            .joinToString("") { "%02x".format(it) }

    inner class FakeFetcher(
        private val manifest: String,
        private val failItems: Boolean = false,
    ) : DriveStudioRepository.FileFetcher {
        val itemRequests = mutableListOf<String>()
        override suspend fun fetch(
            url: String,
            destFile: File,
            expectedSha256: String,
            onProgress: (done: Long, total: Long) -> Unit,
        ): DownloadEngine.Result {
            if (url.contains("TestManifestFileId_123456")) {
                destFile.parentFile?.mkdirs()
                destFile.writeText(manifest)
                onProgress(manifest.length.toLong(), manifest.length.toLong())
                return DownloadEngine.Result.Success(destFile)
            }
            if (failItems) {
                return DownloadEngine.Result.Failed("Simulated offline", canRetry = true)
            }
            val item = DriveStudioRepository.items.value.first { it.url == url }
            itemRequests += "item_${item.id}"
            val content = when (item.id) {
                "first_new" -> SHADER_A
                "second_new" -> SHADER_B
                "bad_one" -> SHADER_A.replace("uniform float u_bypass;", "uniform float u_bypass;\nuniform float u_evil;")
                "aurora_glass" -> SHADER_FX
                else -> error("unexpected item ${item.id}")
            }
            destFile.parentFile?.mkdirs()
            destFile.writeText(content)
            onProgress(content.length.toLong(), content.length.toLong())
            return DownloadEngine.Result.Success(destFile)
        }
    }

    companion object {
        private const val RAW_BASE =
            "https://raw.githubusercontent.com/Salmanlaghari/ApexStudio/main/packs/drive-studio/dist/shaders/"
        private const val SHADER_HEAD = """precision mediump float;
varying vec2 v_uv;
uniform sampler2D u_tex;
uniform vec2 u_texel;
uniform float u_strength;
uniform float u_brightness;
uniform float u_contrast;
uniform float u_saturation;
uniform float u_bypass;
"""
        private val SHADER_A = SHADER_HEAD + "void main(){ gl_FragColor = vec4(texture2D(u_tex, v_uv).rgb * 1.1, 1.0); } // shaderA"
        private val SHADER_B = SHADER_HEAD + "void main(){ gl_FragColor = vec4(texture2D(u_tex, v_uv).rgb * 0.9, 1.0); } // shaderB"
        private val SHADER_FX = SHADER_HEAD + "uniform float u_time;\nvoid main(){ gl_FragColor = vec4(texture2D(u_tex, v_uv).rgb * 1.2, 1.0); } // shaderFx"
    }
}
