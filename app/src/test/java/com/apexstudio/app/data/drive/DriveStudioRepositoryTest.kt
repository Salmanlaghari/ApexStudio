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
        context.filesDir.resolve("drive_studio").deleteRecursively()
        DriveStudioRepository.manifestIdOverride = "TestManifestFileId_123456"
    }

    @After
    fun tearDown() {
        DriveStudioRepository.resetForTesting()
        context.filesDir.resolve("drive_studio").deleteRecursively()
    }

    @Test
    fun `manifest keeps the exact item order with the new item first`() {
        val manifest = DriveStudioRepository.parseManifest(manifestJson(
            filterItem("first_new", CONTENT_A) + "," + effectItem("second_new", EFFECT_CONTENT),
        ))
        assertEquals(listOf("first_new", "second_new"), manifest.items.map { it.id })
        assertEquals(DriveStudioRepository.Kind.FILTER, manifest.items[0].kind)
        assertEquals(DriveStudioRepository.Kind.EFFECT, manifest.items[1].kind)
        assertTrue(manifest.items.all { it.isNew })
        assertNotNull(manifest.items[0].filterPreview)
        assertNotNull(manifest.items[1].effectPreview)
    }

    @Test
    fun `manifest rejects an item larger than one mebibyte`() {
        val oversized = filterItem("too_big", CONTENT_A)
            .replace("\"sizeBytes\": ${CONTENT_A.toByteArray().size}", "\"sizeBytes\": 1048577")
        val error = assertThrows(IllegalArgumentException::class.java) {
            DriveStudioRepository.parseManifest(manifestJson(oversized))
        }
        assertTrue(error.message.orEmpty().contains("1 MiB"))
    }

    @Test
    fun `direct file url uses the Drive uc export pattern`() {
        assertEquals(
            "https://drive.google.com/uc?export=download&id=AbCdEf123456",
            DriveStudioRepository.directDownloadUrl("AbCdEf123456"),
        )
    }

    @Test
    fun `download fetches only the tapped item and never downloads it twice`() = kotlinx.coroutines.runBlocking {
        val fetcher = FakeFetcher(manifestJson(
            filterItem("first_new", CONTENT_A) + "," + filterItem("second_new", CONTENT_B),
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
        assertNotNull(DownloadedWorkspaceFilters.find(first.filterPresetId))
        assertNull(DownloadedWorkspaceFilters.find(DriveStudioRepository.items.value[1].filterPresetId))

        val again = DriveStudioRepository.downloadItem(context, first, fetcher)
        assertEquals(DriveStudioRepository.ItemState.Downloaded, again)
        assertEquals("A cached item must not download again", 1, fetcher.itemRequests.size)
    }

    @Test
    fun `failed download keeps the item unavailable and shows a retry state`() = kotlinx.coroutines.runBlocking {
        val fetcher = FakeFetcher(
            manifestJson(filterItem("first_new", CONTENT_A)),
            failItems = true,
        )
        DriveStudioRepository.refresh(context, fetcher, forceRefresh = true)
        val item = DriveStudioRepository.items.value.single()
        val state = DriveStudioRepository.downloadItem(context, item, fetcher)
        assertTrue(state is DriveStudioRepository.ItemState.Failed)
        assertTrue((state as DriveStudioRepository.ItemState.Failed).canRetry)
        assertNull(DownloadedWorkspaceFilters.find(item.filterPresetId))
        assertTrue(DriveStudioRepository.itemFile(context, item).let { !it.exists() })
    }

    @Test
    fun `downloaded effect is registered and its cached file verifies`() = kotlinx.coroutines.runBlocking {
        val content = EFFECT_CONTENT
        val fetcher = FakeFetcher(manifestJson(effectItem("aurora_glass", content)))
        DriveStudioRepository.refresh(context, fetcher, forceRefresh = true)
        val item = DriveStudioRepository.items.value.single()
        val state = DriveStudioRepository.downloadItem(context, item, fetcher)
        assertEquals(DriveStudioRepository.ItemState.Downloaded, state)
        val effect = DownloadedEffectRepository.find(item.effectId)
        assertNotNull(effect)
        assertEquals("PRISM", effect!!.family)
        assertNotNull(DownloadedEffectRepository.findVerified(item.effectId))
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

    private fun filterItem(id: String, content: String, fileId: String = "FileId_${id}_123456"): String = """
        {
          "id": "$id",
          "name": "Filter $id",
          "kind": "filter",
          "category": "Cinematic",
          "description": "Test filter",
          "fileId": "$fileId",
          "fileName": "drive_filter_$id.json",
          "sizeBytes": ${content.toByteArray().size},
          "sha256": "${sha(content)}",
          "format": "grade_profile_v1",
          "isNew": true,
          "preview": {
            "swatchArgb": -9810298,
            "parameters": {
              "gainR": 1.06, "gainG": 0.97, "gainB": 1.12,
              "offsetR": 0.012, "offsetG": -0.004, "offsetB": 0.022,
              "contrast": 1.18, "saturation": 0.82, "gamma": 1.06
            }
          }
        }
    """.trimIndent()

    private fun effectItem(id: String, content: String): String = """
        {
          "id": "$id",
          "name": "Effect $id",
          "kind": "effect",
          "category": "Light & Color",
          "description": "Test effect",
          "fileId": "FileId_${id}_123456",
          "fileName": "drive_effect_$id.json",
          "sizeBytes": ${content.toByteArray().size},
          "sha256": "${sha(content)}",
          "format": "fx_profile_v1",
          "isNew": true,
          "preview": {
            "family": "PRISM", "a": 2.0, "b": 0.18, "c": 0.42,
            "tint": [0.18, 0.92, 0.78], "animated": true, "speed": 0.8
          }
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
            val id = url.substringAfter("id=").substringBefore('&')
            if (failItems) {
                return DownloadEngine.Result.Failed("Simulated offline", canRetry = true)
            }
            val item = DriveStudioRepository.items.value.first { it.fileId == id }
            itemRequests += "item_${item.id}"
            val content = when (item.id) {
                "first_new" -> CONTENT_A
                "second_new" -> CONTENT_B
                "aurora_glass" -> EFFECT_CONTENT
                else -> error("unexpected item ${item.id}")
            }
            destFile.parentFile?.mkdirs()
            destFile.writeText(content)
            onProgress(content.length.toLong(), content.length.toLong())
            return DownloadEngine.Result.Success(destFile)
        }
    }

    companion object {
        private const val CONTENT_A = """{"schema":"apexstudio_grade_v1","version":1,"id":"first_new","name":"First","description":"One","swatchArgb":-9810298,"parameters":{"gainR":1.06,"gainG":0.97,"gainB":1.12,"offsetR":0.012,"offsetG":-0.004,"offsetB":0.022,"contrast":1.18,"saturation":0.82,"gamma":1.06}}"""
        private const val CONTENT_B = """{"schema":"apexstudio_grade_v1","version":1,"id":"second_new","name":"Second","description":"Two","swatchArgb":-9810298,"parameters":{"gainR":0.94,"gainG":1.04,"gainB":1.08,"offsetR":0.035,"offsetG":0.045,"offsetB":0.052,"contrast":0.86,"saturation":0.72,"gamma":0.98}}"""
        private const val EFFECT_CONTENT = """{"schema":"apexstudio_fx_v1","version":1,"id":"aurora_glass","name":"Aurora Glass","category":"Light & Color","family":"PRISM","a":2.0,"b":0.18,"c":0.42,"tint":[0.18,0.92,0.78],"animated":true,"speed":0.8}"""
    }
}
