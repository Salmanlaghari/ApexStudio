package com.apexstudio.app.data.stock

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@org.junit.runner.RunWith(org.robolectric.RobolectricTestRunner::class)
@org.robolectric.annotation.Config(sdk = [34])
class StockMediaApiTest {

    // ---------- imageSearchUrl ----------

    @Test
    fun imageSearchUrl_encodesQueryAndUsesPage() {
        val url = StockMediaApi.imageSearchUrl("hello world & cats", page = 2)
        assertEquals(
            "https://api.openverse.org/v1/images/?q=hello+world+%26+cats&page=2&page_size=20&license=cc0,pdm,by,by-sa&filter_dead=false",
            url
        )
    }

    @Test
    fun imageSearchUrl_blankQueryDefaultsToNature() {
        val url = StockMediaApi.imageSearchUrl("   ")
        assertTrue(url.contains("q=nature"))
        assertTrue(url.contains("page=1"))
        assertTrue(url.contains("page_size=20"))
        assertFalse(url.contains("page_size=24"))
        assertTrue(url.contains("license=cc0,pdm,by,by-sa"))
        assertFalse(url.contains("license_type=all"))
        assertTrue(url.contains("filter_dead=false"))
        assertTrue(url.startsWith("https://api.openverse.org/v1/images/?"))
    }

    @Test
    fun imageSearchUrl_emptyQueryDefaultsToNature() {
        val url = StockMediaApi.imageSearchUrl("")
        assertTrue(url.contains("q=nature&"))
    }

    @Test
    fun imageSearchUrl_pageSizeIsAtMostTwenty() {
        val url = StockMediaApi.imageSearchUrl("nature")
        assertTrue(url.contains("page_size=20"))
        assertTrue(url.contains("license=cc0,pdm,by,by-sa"))
    }

    // ---------- FALLBACK_ITEMS ----------

    @Test
    fun fallbackItems_nonEmptyWithBothKindsAndIds() {
        val items = StockMediaApi.FALLBACK_ITEMS
        assertTrue(items.isNotEmpty())
        assertEquals(20, items.size)
        assertTrue(items.any { it.isVideo })
        assertTrue(items.any { !it.isVideo })
        assertEquals(
            (1..20).map { "fallback-$it" },
            items.map { it.id }
        )
        assertEquals(20, items.map { it.id }.toSet().size)
        assertEquals(12, items.count { it.isVideo })
        assertEquals(8, items.count { !it.isVideo })
        val videoExts = listOf(".webm", ".mp4", ".ogv", ".ogg", ".mov")
        assertTrue(items.filter { it.isVideo }.all { item ->
            videoExts.any { item.downloadUrl.endsWith(it, ignoreCase = true) }
        })
        assertTrue(items.filter { !it.isVideo }.none { item ->
            videoExts.any { item.downloadUrl.endsWith(it, ignoreCase = true) }
        })
        assertTrue(items.all { it.source == "Wikimedia Commons" })
    }

    @Test
    fun fallbackItems_allHttpsThumbAndDownloadWithLicenses() {
        val items = StockMediaApi.FALLBACK_ITEMS
        assertTrue(items.all { it.thumbUrl.startsWith("https://") })
        assertTrue(items.all { it.downloadUrl.startsWith("https://") })
        assertTrue(items.all { it.license.isNotBlank() })
        assertTrue(items.all { it.creator.isNotBlank() })
        assertTrue(items.all { it.title.isNotBlank() })
    }

    // ---------- videoSearchUrl (category members; search API too-busy) ----------

    @Test
    fun videoSearchUrl_oceanUsesBeachesCategory() {
        val url = StockMediaApi.videoSearchUrl("ocean waves")
        assertTrue(url.contains("generator=categorymembers"))
        assertTrue(url.contains("gcmtitle=Category%3AVideos+of+beaches"))
        assertTrue(url.contains("gcmnamespace=6"))
        assertTrue(url.contains("gcmlimit=50"))
        assertTrue(url.contains("prop=imageinfo"))
        assertTrue(url.contains("format=json"))
    }

    @Test
    fun videoSearchUrl_blankQueryDefaultsToNatureCategory() {
        assertTrue(StockMediaApi.videoSearchUrl("  ").contains("Category%3AVideos+of+nature"))
        assertTrue(StockMediaApi.videoSearchUrl("").contains("Category%3AVideos+of+nature"))
    }

    @Test
    fun videoSearchUrl_unknownQueryUsesGeneralVideosCategory() {
        assertTrue(StockMediaApi.videoSearchUrl("cats & dogs?").contains("Category%3AVideos+of+animals"))
        assertTrue(StockMediaApi.videoSearchUrl("xyzzy").contains("gcmtitle=Category%3AVideos&"))
    }

    // ---------- parseImages ----------

    @Test
    fun parseImages_parsesValidItems() {
        val json = """
            {
              "result_count": 3,
              "results": [
                {
                  "id": "img-1",
                  "title": "Mountain Lake",
                  "thumbnail": "https://example.com/mountain-thumb.jpg",
                  "url": "https://example.com/mountain.jpg",
                  "creator": "Alice Photographer",
                  "license": "CC BY",
                  "foreign_landing_url": "https://openverse.org/image/img-1"
                },
                {
                  "id": "img-2",
                  "title": "Ocean Sunset",
                  "thumbnail": "https://example.com/ocean-thumb.jpg",
                  "url": "https://example.com/ocean.jpg",
                  "license": "CC0",
                  "foreign_landing_url": "https://openverse.org/image/img-2"
                },
                {
                  "id": "img-3",
                  "thumbnail": "https://example.com/forest-thumb.jpg",
                  "url": "https://example.com/forest.jpg"
                }
              ]
            }
        """.trimIndent()

        val items = StockMediaApi.parseImages(json)

        assertEquals(3, items.size)

        val first = items[0]
        assertEquals("img-1", first.id)
        assertEquals("Mountain Lake", first.title)
        assertEquals("https://example.com/mountain-thumb.jpg", first.thumbUrl)
        assertEquals("https://example.com/mountain.jpg", first.downloadUrl)
        assertFalse(first.isVideo)
        assertEquals("Alice Photographer", first.creator)
        assertEquals("CC BY", first.license)
        assertEquals("https://openverse.org/image/img-1", first.source)

        assertEquals("Unknown", items[1].creator)
        assertEquals("CC0", items[1].license)

        assertEquals("Untitled", items[2].title)
        assertEquals("Unknown", items[2].creator)
        assertEquals("See source", items[2].license)
        assertEquals("Openverse", items[2].source)
    }

    @Test
    fun parseImages_skipsItemsMissingUrlOrThumbnail() {
        val json = """
            {
              "results": [
                {
                  "id": "good",
                  "title": "Good",
                  "thumbnail": "https://example.com/good-thumb.jpg",
                  "url": "https://example.com/good.jpg",
                  "creator": "Bob",
                  "license": "CC BY",
                  "foreign_landing_url": "https://example.com/good"
                },
                {
                  "id": "no-thumb",
                  "title": "No thumbnail",
                  "url": "https://example.com/no-thumb.jpg",
                  "creator": "Bob",
                  "license": "CC BY"
                },
                {
                  "id": "no-url",
                  "title": "No url",
                  "thumbnail": "https://example.com/no-url-thumb.jpg",
                  "creator": "Bob",
                  "license": "CC BY"
                },
                {
                  "id": "blank-thumb",
                  "title": "Blank thumbnail",
                  "thumbnail": "  ",
                  "url": "https://example.com/blank.jpg"
                },
                {
                  "id": "blank-url",
                  "title": "Blank url",
                  "thumbnail": "https://example.com/blank-thumb.jpg",
                  "url": ""
                }
              ]
            }
        """.trimIndent()

        val items = StockMediaApi.parseImages(json)

        assertEquals(1, items.size)
        assertEquals("good", items[0].id)
    }

    @Test
    fun parseImages_emptyOrMissingResultsReturnsEmpty() {
        assertTrue(StockMediaApi.parseImages("""{"results": []}""").isEmpty())
        assertTrue(StockMediaApi.parseImages("""{}""").isEmpty())
    }

    // ---------- parseVideos ----------

    @Test
    fun parseVideos_parsesValidItemsWithMetadata() {
        val json = """
            {
              "query": {
                "pages": {
                  "123": {
                    "pageid": 123,
                    "title": "File:Ocean waves.webm",
                    "imageinfo": [
                      {
                        "url": "https://upload.wikimedia.org/wikipedia/commons/ocean.webm",
                        "thumburl": "https://upload.wikimedia.org/thumb/ocean.webm.jpg",
                        "extmetadata": {
                          "Artist": { "value": "<a href=\"https://example.com\">Jane Doe</a>" },
                          "LicenseShortName": { "value": "CC BY-SA 4.0" }
                        }
                      }
                    ]
                  },
                  "125": {
                    "pageid": 125,
                    "title": "File:Forest.mp4",
                    "imageinfo": [
                      {
                        "url": "https://upload.wikimedia.org/wikipedia/commons/forest.mp4?download=1",
                        "thumburl": "https://upload.wikimedia.org/thumb/forest.mp4.jpg"
                      }
                    ]
                  },
                  "126": {
                    "pageid": 126,
                    "title": "File:River.ogv",
                    "imageinfo": [
                      {
                        "url": "https://upload.wikimedia.org/wikipedia/commons/river.OGV",
                        "thumburl": ""
                      }
                    ]
                  }
                }
              }
            }
        """.trimIndent()

        val items = StockMediaApi.parseVideos(json)
        val byId = items.associateBy { it.id }

        assertEquals(3, items.size)

        val first = byId.getValue("123")
        assertEquals("File:Ocean waves.webm", first.title)
        assertEquals("https://upload.wikimedia.org/wikipedia/commons/ocean.webm", first.downloadUrl)
        assertEquals("https://upload.wikimedia.org/thumb/ocean.webm.jpg", first.thumbUrl)
        assertTrue(first.isVideo)
        assertEquals("Jane Doe", first.creator)
        assertEquals("CC BY-SA 4.0", first.license)
        assertEquals("Wikimedia Commons", first.source)

        val second = byId.getValue("125")
        assertEquals("Wikimedia Commons", second.creator)
        assertEquals("Free license — see source", second.license)
        assertTrue(second.isVideo)

        val third = byId.getValue("126")
        assertEquals("", third.thumbUrl) // no hash path: blank tile, never video file as thumb
        assertEquals("Wikimedia Commons", third.creator)
    }

    @Test
    fun parseVideos_skipsNonVideoAndMalformedItems() {
        val json = """
            {
              "query": {
                "pages": {
                  "200": {
                    "pageid": 200,
                    "title": "File:Photo.jpg",
                    "imageinfo": [
                      {
                        "url": "https://upload.wikimedia.org/wikipedia/commons/photo.jpg",
                        "thumburl": "https://upload.wikimedia.org/thumb/photo.jpg"
                      }
                    ]
                  },
                  "201": {
                    "pageid": 201,
                    "title": "File:NoInfo.webm"
                  },
                  "202": {
                    "pageid": 202,
                    "title": "File:EmptyInfo.webm",
                    "imageinfo": []
                  },
                  "203": {
                    "pageid": 203,
                    "title": "File:BlankUrl.webm",
                    "imageinfo": [
                      { "url": "", "thumburl": "https://example.com/thumb.jpg" }
                    ]
                  },
                  "204": {
                    "pageid": 204,
                    "title": "File:Good.webm",
                    "imageinfo": [
                      {
                        "url": "https://upload.wikimedia.org/wikipedia/commons/good.webm",
                        "thumburl": "https://upload.wikimedia.org/thumb/good.webm.jpg",
                        "extmetadata": {
                          "Artist": { "value": "John Smith" },
                          "LicenseShortName": { "value": "CC0" }
                        }
                      }
                    ]
                  }
                }
              }
            }
        """.trimIndent()

        val items = StockMediaApi.parseVideos(json)

        assertEquals(1, items.size)
        assertEquals("204", items[0].id)
        assertEquals("John Smith", items[0].creator)
        assertEquals("CC0", items[0].license)
    }

    @Test
    fun parseVideos_emptyOrMissingPagesReturnsEmpty() {
        assertTrue(StockMediaApi.parseVideos("""{"query": {"pages": {}}}""").isEmpty())
        assertTrue(StockMediaApi.parseVideos("""{}""").isEmpty())
        assertTrue(StockMediaApi.parseVideos("""{"query": {}}""").isEmpty())
    }

    // ---------- stock dates / newest-first ordering ----------

    private fun stockItem(
        id: String,
        dateAddedSec: Long?,
        isVideo: Boolean = true
    ) = StockItem(
        id = id,
        title = "title_$id",
        thumbUrl = "https://example.com/$id.jpg",
        downloadUrl = "https://example.com/$id.mp4",
        isVideo = isVideo,
        creator = "creator",
        license = "CC0",
        source = "Wikimedia Commons",
        dateAddedSec = dateAddedSec
    )

    @Test
    fun parseVideos_readsDateTimeOriginalAsEpochSeconds() {
        val json = """
            {
              "query": {
                "pages": {
                  "301": {
                    "pageid": 301,
                    "title": "File:Recent.webm",
                    "imageinfo": [
                      {
                        "url": "https://upload.wikimedia.org/wikipedia/commons/recent.webm",
                        "thumburl": "https://upload.wikimedia.org/thumb/recent.webm.jpg",
                        "extmetadata": {
                          "DateTimeOriginal": { "value": "2024-05-01T12:34:56Z" }
                        }
                      }
                    ]
                  }
                }
              }
            }
        """.trimIndent()

        val item = StockMediaApi.parseVideos(json).single()
        assertEquals(
            java.time.Instant.parse("2024-05-01T12:34:56Z").epochSecond,
            item.dateAddedSec
        )
    }

    @Test
    fun parseVideos_stripsHtmlAndFallsBackToDateTime() {
        val json = """
            {
              "query": {
                "pages": {
                  "311": {
                    "pageid": 311,
                    "title": "File:WithHtml.webm",
                    "imageinfo": [
                      {
                        "url": "https://upload.wikimedia.org/wikipedia/commons/html.webm",
                        "thumburl": "https://upload.wikimedia.org/thumb/html.webm.jpg",
                        "extmetadata": {
                          "DateTimeOriginal": { "value": "<i>2023-01-02T03:04:05Z</i>" }
                        }
                      }
                    ]
                  },
                  "312": {
                    "pageid": 312,
                    "title": "File:FallbackDateTime.webm",
                    "imageinfo": [
                      {
                        "url": "https://upload.wikimedia.org/wikipedia/commons/fallback.webm",
                        "thumburl": "https://upload.wikimedia.org/thumb/fallback.webm.jpg",
                        "extmetadata": {
                          "DateTime": { "value": "2022-06-07T08:09:10Z" }
                        }
                      }
                    ]
                  }
                }
              }
            }
        """.trimIndent()

        val byId = StockMediaApi.parseVideos(json).associateBy { it.id }
        assertEquals(
            java.time.Instant.parse("2023-01-02T03:04:05Z").epochSecond,
            byId.getValue("311").dateAddedSec
        )
        assertEquals(
            java.time.Instant.parse("2022-06-07T08:09:10Z").epochSecond,
            byId.getValue("312").dateAddedSec
        )
    }

    @Test
    fun parseWikimediaDate_handlesNumericOffsetTrailingTextAndHtml() {
        assertEquals(
            java.time.Instant.parse("2024-05-01T12:34:56Z").epochSecond,
            StockMediaApi.parseWikimediaDate("<i>2024-05-01T12:34:56Z</i> uploaded")
        )
        // +0530 == 12:34:56Z
        assertEquals(
            java.time.Instant.parse("2024-05-01T12:34:56Z").epochSecond,
            StockMediaApi.parseWikimediaDate("2024-05-01T18:04:56+0530")
        )
        assertNull(StockMediaApi.parseWikimediaDate(null))
        assertNull(StockMediaApi.parseWikimediaDate(""))
        assertNull(StockMediaApi.parseWikimediaDate("no date here"))
    }

    @Test
    fun parseVideos_missingDateLeavesNullAndKeepsApiOrder() {
        val json = """
            {
              "query": {
                "pages": {
                  "401": {
                    "pageid": 401,
                    "title": "File:NoDate.webm",
                    "imageinfo": [
                      { "url": "https://upload.wikimedia.org/wikipedia/commons/nodate.webm" }
                    ]
                  },
                  "402": {
                    "pageid": 402,
                    "title": "File:EmptyExtMetadata.webm",
                    "imageinfo": [
                      {
                        "url": "https://upload.wikimedia.org/wikipedia/commons/empty.webm",
                        "extmetadata": {}
                      }
                    ]
                  }
                }
              }
            }
        """.trimIndent()

        val items = StockMediaApi.parseVideos(json)
        assertEquals(2, items.size)
        assertTrue(items.all { it.dateAddedSec == null })
        assertEquals(setOf("401", "402"), items.map { it.id }.toSet())
        // No dates -> API order preserved exactly.
        assertEquals(items, StockMediaApi.sortStockNewestFirst(items))
    }

    @Test
    fun parseImages_hasNoDateSoApiOrderIsKept() {
        val json = """
            {
              "results": [
                { "id": "1", "title": "Older", "url": "https://example.com/1.jpg", "thumbnail": "https://example.com/1t.jpg" },
                { "id": "2", "title": "Newer", "url": "https://example.com/2.jpg", "thumbnail": "https://example.com/2t.jpg" }
              ]
            }
        """.trimIndent()

        val items = StockMediaApi.parseImages(json)
        assertEquals(2, items.size)
        assertTrue(items.all { it.dateAddedSec == null })
        assertEquals(listOf("1", "2"), items.map { it.id })
        assertEquals(items, StockMediaApi.sortStockNewestFirst(items))
    }

    @Test
    fun sortStockNewestFirstPutsDatedFirstAndKeepsUndatedInApiOrder() {
        val items = listOf(
            stockItem("undated-1", null),
            stockItem("new", 2_000L),
            stockItem("old", 1_000L),
            stockItem("undated-2", null)
        )

        val sorted = StockMediaApi.sortStockNewestFirst(items)

        assertEquals(listOf("new", "old", "undated-1", "undated-2"), sorted.map { it.id })
    }
}
