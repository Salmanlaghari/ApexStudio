// app/src/test/java/com/apexstudio/app/data/stickers/TextPackTest.kt
package com.apexstudio.app.data.stickers

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class TextPackTest {

    private val sampleJson = """
        {
          "pack": "apex-text-pack",
          "version": 1,
          "size": 51151258,
          "format": "text_png_pack_v1",
          "count": 3,
          "items": [
            {"id":"b1","name":"Neon Badge","category":"Text Badges","file":"badges/neon.png","tags":["neon","glow"],"kind":"badges"},
            {"id":"f1","name":"Chrome 3D Font","category":"3D Fonts","file":"font3d/chrome.png","tags":["chrome"],"kind":"font3d"},
            {"id":"s1","name":"Gold 3D Sticker","category":"3D Stickers","file":"stickers3d/gold.png","kind":"stickers3d"}
          ]
        }
    """.trimIndent()

    @Test
    fun parseSample() {
        val items = TextPack.parsePackJson(sampleJson)
        assertEquals(3, items.size)
        assertEquals("b1", items[0].id)
        assertEquals("badges", items[0].kind)
        assertEquals(listOf("neon", "glow"), items[0].tags)
        assertEquals("font3d", items[1].kind)
        assertEquals("stickers3d", items[2].kind)
        assertTrue(items[2].tags.isEmpty())
    }

    @Test
    fun searchMatchesAllTokens() {
        val items = TextPack.parsePackJson(sampleJson)
        assertEquals(listOf("b1"), TextPack.search(items, "neon badge").map { it.id })
        assertEquals(listOf("f1"), TextPack.search(items, "CHROME 3d").map { it.id })
        assertEquals(listOf("s1"), TextPack.search(items, "stickers3d").map { it.id })
        assertEquals(items, TextPack.search(items, "  "))
        assertTrue(TextPack.search(items, "neon missing").isEmpty())
    }

    @Test
    fun categoriesFirstSeenOrder() {
        val items = TextPack.parsePackJson(sampleJson) + TextPack.Item("b2", "Other", "Text Badges", "badges/other.png")
        assertEquals(listOf("Text Badges", "3D Fonts", "3D Stickers"), TextPack.categories(items))
    }

    @Test
    fun verifyWrongCount() {
        val dir = Files.createTempDirectory("textpack-test").toFile()
        try {
            val items = TextPack.parsePackJson(sampleJson)
            val error = TextPack.verify(dir, items)
            assertNotNull(error)
            assertTrue(error!!.contains("1878"))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun verifyUnsafePath() {
        val dir = Files.createTempDirectory("textpack-test").toFile()
        try {
            val items = listOf(
                TextPack.Item("x1", "Bad", "Text Badges", "../badges/x.png"),
                TextPack.Item("x2", "Bad2", "Text Badges", "/abs/x.png"),
                TextPack.Item("x3", "Bad3", "Text Badges", "badges\\x.png"),
                TextPack.Item("x4", "Bad4", "Text Badges", "badges/./x.png")
            )
            for (item in items) {
                val error = TextPack.verify(dir, listOf(item))
                assertNotNull("Expected unsafe rejection for ${item.file}", error)
            }
            val dup = TextPack.verify(dir, listOf(items[0].copy(file = "badges/x.png"), items[0].copy(file = "badges/y.png")))
            assertNotNull(dup)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun verifyOkWithFullCount() {
        val dir = Files.createTempDirectory("textpack-test").toFile()
        try {
            val items = (0 until TextPack.EXPECTED_COUNT).map {
                val item = TextPack.Item("id$it", "Item $it", "Text Badges", "badges/x$it.png")
                val f = File(dir, item.file)
                f.parentFile.mkdirs()
                f.writeBytes(byteArrayOf(1))
                item
            }
            assertNull(TextPack.verify(dir, items))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun configConstantsPinned() {
        assertEquals("apex-text-pack", TextPack.PACK_ID)
        assertEquals("https://drive.usercontent.google.com/download?id=1hv3sF5HdgPmmznwysbO-SaDVFn3ehelH&export=download&confirm=t", TextPack.PACK_URL)
        assertEquals(51151258L, TextPack.PACK_SIZE_BYTES)
        assertEquals("46b0f18ce31ad96531fae57349b0e17a5f91580b12ccaa7b5c044cedb245a4b4", TextPack.PACK_SHA256)
        assertEquals(1878, TextPack.EXPECTED_COUNT)
        assertEquals(1, TextPack.PACK_VERSION)
    }

    @Test
    fun assetPathFormat() {
        val item = TextPack.Item("b1", "Badge", "Text Badges", "badges/x.png", kind = "badges")
        assertEquals("stickerpack://apex-text-pack/badges/x.png", TextPack.assetPath(item))
    }

    @Test
    fun remotePackMatches() {
        val pack = TextPack.remotePack()
        assertEquals(TextPack.PACK_ID, pack.id)
        assertEquals("Text Pack", pack.name)
        assertEquals("1878 text graphics: 960 Text Badges, 864 3D Fonts, 54 3D Stickers.", pack.description)
        assertEquals("stickers", pack.category)
        assertEquals(TextPack.PACK_VERSION, pack.version)
        assertEquals(TextPack.PACK_SIZE_BYTES, pack.sizeBytes)
        assertEquals(TextPack.PACK_URL, pack.url)
        assertEquals(TextPack.PACK_SHA256, pack.sha256)
        assertEquals("pack.json", pack.entry)
        assertEquals(1878, pack.itemCount)
        assertEquals("text_png_pack_v1", pack.payloadType)
    }
}
