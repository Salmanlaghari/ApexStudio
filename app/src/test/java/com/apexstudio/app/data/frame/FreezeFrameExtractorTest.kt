package com.apexstudio.app.data.frame

import android.graphics.Bitmap
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.nio.file.Files

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FreezeFrameExtractorTest {

    private fun tempDir(): File = Files.createTempDirectory("freeze-test").toFile()

    @Test
    fun `extracts at the requested timestamp and publishes the final file atomically`() {
        val dir = tempDir()
        var requestedUri: String? = null
        var requestedTime: Long? = null
        val decoder = FreezeFrameDecoder { uri, timeMs ->
            requestedUri = uri
            requestedTime = timeMs
            Bitmap.createBitmap(4, 3, Bitmap.Config.ARGB_8888)
        }
        val extractor = FreezeFrameExtractor(dir, decoder)

        val file = extractor.extract("file:///source.mp4", 4_321L, "frz1")

        assertNotNull(file)
        assertEquals("frz1.jpg", file!!.name)
        assertTrue(file.exists() && file.length() > 0L)
        assertEquals("file:///source.mp4", requestedUri)
        assertEquals(4_321L, requestedTime)
        // The temp file must never be left behind under any name.
        assertFalse(File(dir, "frz1.jpg.tmp").exists())
        assertEquals(listOf("frz1.jpg"), dir.listFiles()!!.map { it.name })
    }

    @Test
    fun `decoder failure writes nothing and returns null`() {
        val dir = tempDir()
        val extractor = FreezeFrameExtractor(dir, FreezeFrameDecoder { _, _ -> null })

        assertNull(extractor.extract("file:///source.mp4", 1_000L, "frz1"))
        assertEquals(0, dir.listFiles()!!.size)
    }

    @Test
    fun `storage directory is project scoped internal layout`() {
        val dir = FreezeFrameStorage.directory(File("/data/files"), "proj1")
        assertEquals("/data/files/projects/proj1/freeze_frames", dir.path)
        assertEquals("frz1.jpg", FreezeFrameStorage.frameFile(dir, "frz1").name)
    }

    @Test
    fun `orphan collection deletes unreferenced frames and keeps referenced ones`() {
        val dir = tempDir()
        File(dir, "keep.jpg").writeBytes(byteArrayOf(1))
        File(dir, "orphan.jpg").writeBytes(byteArrayOf(2))

        val deleted = FreezeFrameStorage.collectOrphans(dir, setOf("keep.jpg"))

        assertEquals(listOf("orphan.jpg"), deleted)
        assertTrue(File(dir, "keep.jpg").exists())
        assertFalse(File(dir, "orphan.jpg").exists())
    }
}
