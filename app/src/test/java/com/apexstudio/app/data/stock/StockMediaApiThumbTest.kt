package com.apexstudio.app.data.stock

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@org.junit.runner.RunWith(org.robolectric.RobolectricTestRunner::class)
@org.robolectric.annotation.Config(sdk = [34])
class StockMediaApiThumbTest {

    private fun assertNotVideoFile(url: String) {
        val clean = url.substringBefore('?').lowercase()
        assertFalse(
            "thumb must not be a video file: $url",
            clean.endsWith(".webm") || clean.endsWith(".mp4") || clean.endsWith(".ogv")
        )
    }

    @Test
    fun deriveVideoThumbUrl_webmWikimedia() {
        assertEquals(
            "https://thumb.wikimedia.org/wikipedia/commons/thumb/a/ab/File.webm/400px-File.webm.jpg",
            StockMediaApi.deriveVideoThumbUrl(
                "https://upload.wikimedia.org/wikipedia/commons/a/ab/File.webm"
            )
        )
    }

    @Test
    fun deriveVideoThumbUrl_mp4AndOgvWikimedia() {
        assertEquals(
            "https://thumb.wikimedia.org/wikipedia/commons/thumb/a/ab/Clip.mp4/400px-Clip.mp4.jpg",
            StockMediaApi.deriveVideoThumbUrl(
                "https://upload.wikimedia.org/wikipedia/commons/a/ab/Clip.mp4"
            )
        )
        assertEquals(
            "https://thumb.wikimedia.org/wikipedia/commons/thumb/c/cd/Movie.ogv/400px-Movie.ogv.jpg",
            StockMediaApi.deriveVideoThumbUrl(
                "https://upload.wikimedia.org/wikipedia/commons/c/cd/Movie.ogv"
            )
        )
    }

    @Test
    fun deriveVideoThumbUrl_stripsQueryAndFragment() {
        assertEquals(
            "https://thumb.wikimedia.org/wikipedia/commons/thumb/a/ab/File.webm/400px-File.webm.jpg",
            StockMediaApi.deriveVideoThumbUrl(
                "https://upload.wikimedia.org/wikipedia/commons/a/ab/File.webm?download=1#t=3"
            )
        )
    }

    @Test
    fun deriveVideoThumbUrl_nonWikimediaReturnedUnchanged() {
        val url = "https://example.com/videos/clip.webm"
        assertEquals(url, StockMediaApi.deriveVideoThumbUrl(url))
        val imageUrl = "https://upload.wikimedia.org/wikipedia/commons/a/ab/Photo.jpg"
        assertEquals(imageUrl, StockMediaApi.deriveVideoThumbUrl(imageUrl))
    }

    private fun videosJson(thumbUrl: String?): String {
        val thumbField = if (thumbUrl == null) "" else "\"thumburl\":\"$thumbUrl\","
        return """
        {
          "query": {
            "pages": {
              "123": {
                "pageid": 123,
                "title": "File:Example.webm",
                "imageinfo": [{
                  "url": "https://upload.wikimedia.org/wikipedia/commons/a/ab/File.webm",
                  $thumbField
                  "extmetadata": {
                    "Artist": {"value": "<a>Someone</a>"},
                    "LicenseShortName": {"value": "CC BY 4.0"}
                  }
                }]
              }
            }
          }
        }
        """.trimIndent()
    }

    @Test
    fun parseVideos_blankThumburl_derivesWikimediaThumb() {
        val items = StockMediaApi.parseVideos(videosJson(null))
        assertEquals(1, items.size)
        assertEquals(
            "https://thumb.wikimedia.org/wikipedia/commons/thumb/a/ab/File.webm/400px-File.webm.jpg",
            items[0].thumbUrl
        )
        assertNotVideoFile(items[0].thumbUrl)
        assertEquals(
            "https://upload.wikimedia.org/wikipedia/commons/a/ab/File.webm",
            items[0].downloadUrl
        )
        assertTrue(items[0].isVideo)
    }

    @Test
    fun parseVideos_thumburlIsVideoFile_derivesInsteadOfUsingIt() {
        val items = StockMediaApi.parseVideos(
            videosJson("https://upload.wikimedia.org/wikipedia/commons/a/ab/File.webm")
        )
        assertEquals(1, items.size)
        assertEquals(
            "https://thumb.wikimedia.org/wikipedia/commons/thumb/a/ab/File.webm/400px-File.webm.jpg",
            items[0].thumbUrl
        )
        assertNotVideoFile(items[0].thumbUrl)
    }

    @Test
    fun parseVideos_validImageThumburl_keptAsIs() {
        val thumb = "https://thumb.wikimedia.org/wikipedia/commons/thumb/a/ab/File.webm/400px-File.webm.jpg"
        val items = StockMediaApi.parseVideos(videosJson(thumb))
        assertEquals(1, items.size)
        assertEquals(thumb, items[0].thumbUrl)
        assertNotVideoFile(items[0].thumbUrl)
    }
}
