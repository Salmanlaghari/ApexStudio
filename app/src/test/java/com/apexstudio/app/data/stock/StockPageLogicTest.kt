package com.apexstudio.app.data.stock

import com.apexstudio.app.ui.screens.editor.STOCK_CATEGORIES
import com.apexstudio.app.ui.screens.editor.formatDownloadPercent
import com.apexstudio.app.ui.screens.editor.stockCacheFileName
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
class StockPageLogicTest {

    @Test
    fun parseVideos_extractsDurationDimensionsAndSize() {
        val json = """
            {
              "query": {
                "pages": {
                  "701": {
                    "pageid": 701,
                    "title": "File:Ocean_HD.webm",
                    "imageinfo": [
                      {
                        "url": "https://upload.wikimedia.org/wikipedia/commons/a/ab/Ocean_HD.webm",
                        "thumburl": "https://thumb.wikimedia.org/wikipedia/commons/thumb/a/ab/Ocean_HD.webm/400px-Ocean_HD.webm.jpg",
                        "duration": 18.7,
                        "width": 1920,
                        "height": 1080,
                        "size": 12582912
                      }
                    ]
                  },
                  "702": {
                    "pageid": 702,
                    "title": "File:Clip_SD.webm",
                    "imageinfo": [
                      {
                        "url": "https://upload.wikimedia.org/wikipedia/commons/c/cd/Clip_SD.webm",
                        "duration": 65.2,
                        "width": 640,
                        "height": 360,
                        "size": 1024000
                      }
                    ]
                  }
                }
              }
            }
        """.trimIndent()
        val byId = StockMediaApi.parseVideos(json).associateBy { it.id }
        val hd = byId.getValue("701")
        assertEquals(18.7, hd.durationSec ?: 0.0, 0.01)
        assertEquals(1920, hd.width)
        assertEquals(1080, hd.height)
        assertEquals(12582912L, hd.sizeBytes)
        assertTrue(hd.isHd)

        val sd = byId.getValue("702")
        assertEquals(65.2, sd.durationSec ?: 0.0, 0.01)
        assertEquals(640, sd.width)
        assertEquals(360, sd.height)
        assertFalse(sd.isHd)
    }

    @Test
    fun formatters_renderCleanLabels() {
        assertEquals("0:19", StockMediaApi.formatDuration(18.7))
        assertEquals("1:05", StockMediaApi.formatDuration(65.2))
        assertEquals("1:02:03", StockMediaApi.formatDuration(3723.0))
        assertNull(StockMediaApi.formatDuration(null))
        assertNull(StockMediaApi.formatDuration(0.0))

        assertEquals("1080p", StockMediaApi.formatResolution(1920, 1080))
        assertNull(StockMediaApi.formatResolution(null, null))

        assertEquals("12.0 MB", StockMediaApi.formatFileSize(12L * 1024L * 1024L))
        assertEquals("512 KB", StockMediaApi.formatFileSize(512L * 1024L))
        assertEquals("42%", formatDownloadPercent(0.42f))
        assertEquals("100%", formatDownloadPercent(1.5f))
    }

    @Test
    fun videoSearchUrl_includesSizeForRealDurationAndResolution() {
        val url = StockMediaApi.videoSearchUrl("waterfall")
        assertTrue(url.contains("prop=imageinfo"))
        assertTrue(url.contains("iiprop=url|size|extmetadata"))
        val qUrl = StockMediaApi.videoQualityUrl("701")
        assertTrue(qUrl.contains("prop=videoinfo"))
        assertTrue(qUrl.contains("viprop=url|size|derivatives"))
        assertTrue(qUrl.contains("pageids=701"))
    }

    @Test
    fun parseVideoStreamUrl_selectsHdOrSdDerivative() {
        val json = """
            {
              "query": {
                "pages": {
                  "701": {
                    "videoinfo": [
                      {
                        "url": "https://upload.wikimedia.org/wikipedia/commons/a/ab/Source.webm",
                        "height": 1080,
                        "derivatives": [
                          { "src": "https://upload.wikimedia.org/transcoded/Source_360p.webm", "height": 360, "type": "video/webm" },
                          { "src": "https://upload.wikimedia.org/transcoded/Source_480p.webm", "height": 480, "type": "video/webm" },
                          { "src": "https://upload.wikimedia.org/transcoded/Source_720p.webm", "height": 720, "type": "video/webm" }
                        ]
                      }
                    ]
                  }
                }
              }
            }
        """.trimIndent()
        assertEquals(
            "https://upload.wikimedia.org/wikipedia/commons/a/ab/Source.webm",
            StockMediaApi.parseVideoStreamUrl(json, preferHd = true)
        )
        assertEquals(
            "https://upload.wikimedia.org/transcoded/Source_480p.webm",
            StockMediaApi.parseVideoStreamUrl(json, preferHd = false)
        )
        assertNull(StockMediaApi.parseVideoStreamUrl("invalid-json", preferHd = true))
    }

    @Test
    fun stockCacheFileName_separatesHdAndSdDownloads() {
        val item = StockItem(
            id = "701",
            title = "Waterfall",
            thumbUrl = "https://example.com/t.jpg",
            downloadUrl = "https://upload.wikimedia.org/wikipedia/commons/a/ab/Waterfall.webm?download=1",
            isVideo = true,
            creator = "Creator",
            license = "CC BY 4.0",
            source = "Wikimedia Commons"
        )
        val hdName = stockCacheFileName(item, preferHd = true)
        val sdName = stockCacheFileName(item, preferHd = false)
        assertTrue(hdName.contains("-hd.webm"))
        assertTrue(sdName.contains("-sd.webm"))
        assertTrue(hdName != sdName)
        assertEquals("Trending", STOCK_CATEGORIES.first().first)
        assertTrue(StockMediaApi.COPYRIGHT_NOTICE.contains("Wikimedia Commons"))
    }

    @Test
    fun download_cleansUpPartialFileOnFailure() = runBlocking {
        val dir = Files.createTempDirectory("stock_test").toFile()
        val dest = File(dir, "broken.webm")
        dest.writeText("stale-partial")
        val result = runCatching {
            StockMediaApi.download("http://127.0.0.1:1/nonexistent.webm", dest)
        }
        assertTrue(result.isFailure)
        assertFalse("Partial file must be deleted on failure", dest.exists())
        dir.deleteRecursively()
        Unit
    }
}
