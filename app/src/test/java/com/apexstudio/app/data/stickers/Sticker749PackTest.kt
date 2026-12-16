package com.apexstudio.app.data.stickers

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class Sticker749PackTest {

    @get:Rule
    val tmp: TemporaryFolder = TemporaryFolder()

    private fun sampleItems(): List<Sticker749Pack.Item> = listOf(
        Sticker749Pack.Item(
            id = "cat-1",
            name = "Happy Cat",
            category = "animals",
            file = "stickers/cat.png",
            tags = listOf("cat", "happy", "cute"),
            kind = "vector"
        ),
        Sticker749Pack.Item(
            id = "dog-1",
            name = "Cool Dog",
            category = "animals",
            file = "stickers/dog.png",
            tags = listOf("dog", "cool"),
            kind = "vector"
        ),
        Sticker749Pack.Item(
            id = "ai-1",
            name = "Dream Castle",
            category = "premium",
            file = "stickers/castle.png",
            tags = listOf("castle", "dream"),
            kind = "premium"
        )
    )

    private fun makeItems(
        count: Int = Sticker749Pack.EXPECTED_COUNT,
        fileFor: (Int) -> String = { i -> "stickers/item$i.png" }
    ): List<Sticker749Pack.Item> = (0 until count).map { i ->
        Sticker749Pack.Item(
            id = "item-$i",
            name = "Item $i",
            category = "category-${i % 3}",
            file = fileFor(i),
            tags = listOf("tag$i"),
            kind = "vector"
        )
    }

    private fun writeTinyFiles(dir: File, items: List<Sticker749Pack.Item>, skipIndex: Int = -1) {
        items.forEachIndexed { index, item ->
            if (index == skipIndex) return@forEachIndexed
            if (item.file.contains("..")) return@forEachIndexed
            val f = File(dir, item.file)
            f.parentFile?.mkdirs()
            f.writeBytes(byteArrayOf(1))
        }
    }

    @Test
    fun parsePackJson_vectorAndPremium() {
        val text = """
            {
              "pack": "apex-stickers-749",
              "version": 2,
              "size": 26263977,
              "format": "png",
              "count": 2,
              "items": [
                {"id":"cat-1","name":"Happy Cat","category":"animals","file":"stickers/cat.png","tags":["cat","happy"],"kind":"vector"},
                {"id":"ai-1","name":"Dream Castle","category":"premium","file":"stickers/castle.png","tags":["castle"],"kind":"premium","extra":"ignored"}
              ]
            }
        """.trimIndent()

        val items = Sticker749Pack.parsePackJson(text)

        assertEquals(2, items.size)
        assertEquals("cat-1", items[0].id)
        assertEquals("vector", items[0].kind)
        assertEquals(listOf("cat", "happy"), items[0].tags)
        assertEquals("ai-1", items[1].id)
        assertEquals("premium", items[1].kind)
        assertEquals("premium", items[1].category)
    }

    @Test
    fun search_byTagCategoryAndPremium() {
        val items = sampleItems()

        assertEquals(items, Sticker749Pack.search(items, ""))
        assertEquals(items, Sticker749Pack.search(items, "   "))
        assertEquals(listOf(items[0]), Sticker749Pack.search(items, "cute"))
        assertEquals(listOf(items[0]), Sticker749Pack.search(items, "CAT happy"))
        assertEquals(listOf(items[0], items[1]), Sticker749Pack.search(items, "animals"))
        assertEquals(listOf(items[2]), Sticker749Pack.search(items, "premium"))
        assertEquals(listOf(items[2]), Sticker749Pack.search(items, "PREMIUM dream"))
        assertTrue(Sticker749Pack.search(items, "cat dog").isEmpty())
    }

    @Test
    fun categories_firstSeenOrder() {
        val items = listOf(
            Sticker749Pack.Item("1", "A", "animals", "stickers/a.png"),
            Sticker749Pack.Item("2", "B", "food", "stickers/b.png"),
            Sticker749Pack.Item("3", "C", "animals", "stickers/c.png"),
            Sticker749Pack.Item("4", "D", "premium", "stickers/d.png"),
            Sticker749Pack.Item("5", "E", "food", "stickers/e.png")
        )

        assertEquals(
            listOf("animals", "food", "premium"),
            Sticker749Pack.categories(items)
        )
        assertEquals(emptyList<String>(), Sticker749Pack.categories(emptyList()))
    }

    @Test
    fun verify_okWith749TinyFiles() {
        val dir = tmp.newFolder()
        val items = makeItems()
        writeTinyFiles(dir, items)

        assertNull(Sticker749Pack.verify(dir, items))
    }

    @Test
    fun verify_rejectsWrongCount() {
        val dir = tmp.newFolder()
        val items = makeItems(count = 2)
        writeTinyFiles(dir, items)

        val error = Sticker749Pack.verify(dir, items)
        assertNotNull(error)
        assertTrue(error!!.contains("749"))
    }

    @Test
    fun verify_rejectsMissingFile() {
        val dir = tmp.newFolder()
        val items = makeItems()
        writeTinyFiles(dir, items, skipIndex = 10)

        val error = Sticker749Pack.verify(dir, items)
        assertNotNull(error)
        assertTrue(error!!.contains("Missing"))
    }

    @Test
    fun verify_rejectsUnsafeParentPath() {
        val dir = tmp.newFolder()
        val items = makeItems(fileFor = { i ->
            if (i == 0) "../evil.png" else "stickers/item$i.png"
        })
        writeTinyFiles(dir, items)

        val error = Sticker749Pack.verify(dir, items)
        assertNotNull(error)
        assertTrue(error!!.contains("Unsafe"))
    }

    @Test
    fun verify_rejectsDuplicateIds() {
        val dir = tmp.newFolder()
        val items = makeItems().toMutableList()
        items[1] = items[1].copy(id = items[0].id)
        writeTinyFiles(dir, items)

        assertNotNull(Sticker749Pack.verify(dir, items))
    }

    @Test
    fun configConstantsPinned() {
        assertEquals("apex-stickers-749", Sticker749Pack.PACK_ID)
        assertEquals(26263977L, Sticker749Pack.PACK_SIZE_BYTES)
        assertEquals(
            "cc44aee3ab9d1d6d82090b5d69907f2ae98af6b91895ce947e97762d4d7a2ee1",
            Sticker749Pack.PACK_SHA256
        )
        assertEquals(749, Sticker749Pack.EXPECTED_COUNT)
        assertEquals(2, Sticker749Pack.PACK_VERSION)
        assertTrue(Sticker749Pack.PACK_URL.contains("1JmkDH2hF-Atr3giiiaApO-aCBVOWeCQr"))
        assertTrue(Sticker749Pack.PACK_URL.contains("drive.usercontent.google.com"))
    }

    @Test
    fun assetPath_usesStickerPackUri() {
        val item = Sticker749Pack.Item(
            id = "x",
            name = "X",
            category = "animals",
            file = "stickers/x.png"
        )

        assertEquals(
            "stickerpack://apex-stickers-749/stickers/x.png",
            Sticker749Pack.assetPath(item)
        )
    }

    @Test
    fun remotePack_matchesConfig() {
        val pack = Sticker749Pack.remotePack()

        assertEquals(Sticker749Pack.PACK_ID, pack.id)
        assertEquals("749 Stickers", pack.name)
        assertEquals("stickers", pack.category)
        assertEquals(Sticker749Pack.PACK_VERSION, pack.version)
        assertEquals(Sticker749Pack.PACK_SIZE_BYTES, pack.sizeBytes)
        assertEquals(Sticker749Pack.PACK_URL, pack.url)
        assertEquals(Sticker749Pack.PACK_SHA256, pack.sha256)
        assertEquals("pack.json", pack.entry)
        assertEquals(Sticker749Pack.EXPECTED_COUNT, pack.itemCount)
        assertEquals("sticker_png_pack_v1", pack.payloadType)
        assertTrue(pack.description.contains("740 vector"))
        assertTrue(pack.description.contains("9 Premium AI"))
    }
}
