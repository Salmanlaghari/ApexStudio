package com.apexstudio.app.data.stickers

import org.junit.Assert.*
import org.junit.Test

class StickerCatalogueTest {

    @Test
    fun catalogueHasLargeFreeStockSet() {
        assertTrue("expected a large sticker set, got ${StickerCatalogue.all.size}",
            StickerCatalogue.all.size >= 100)
    }

    @Test
    fun allIdsAreUniqueAndNonBlank() {
        val ids = StickerCatalogue.all.map { it.id }
        assertTrue("no blank ids", ids.all { it.isNotBlank() })
        assertEquals("ids must be unique", ids.size, ids.distinct().size)
    }

    @Test
    fun everyStickerHasSearchableMetadata() {
        StickerCatalogue.all.forEach { s ->
            assertTrue("${s.id} name non-blank", s.name.isNotBlank())
            assertTrue("${s.id} category non-blank", s.category.isNotBlank())
            assertTrue("${s.id} has tags", s.tags.isNotEmpty())
            assertTrue("${s.id} tags non-blank", s.tags.all { it.isNotBlank() })
            assertTrue("${s.id} previewUri", s.previewUri.contains(s.id))
        }
    }

    @Test
    fun categoriesArePresent() {
        assertTrue("at least one category", StickerCatalogue.categories.isNotEmpty())
        StickerCatalogue.all.forEach {
            assertTrue("${it.id} category known", StickerCatalogue.categories.contains(it.category))
        }
    }

    @Test
    fun searchByNameIsCaseInsensitive() {
        assertEquals(1, StickerCatalogue.search("love").size) // "Love" text sticker
        assertEquals(1, StickerCatalogue.search("LOVE").size)
        assertEquals(1, StickerCatalogue.search("Love").size)
    }

    @Test
    fun searchByTagMatches() {
        val hearts = StickerCatalogue.search("heart")
        assertTrue("heart tag matches at least the Heart shape", hearts.any { it.name == "Heart" })
        val faces = StickerCatalogue.search("face")
        assertTrue("face tag matches emoji faces", faces.any { it.kind == StickerKind.Emoji })
    }

    @Test
    fun searchByCategoryMatches() {
        val shapes = StickerCatalogue.search("shapes")
        assertTrue("category search returns shape stickers",
            shapes.all { it.category == "Shapes" } && shapes.isNotEmpty())
    }

    @Test
    fun emptyQueryReturnsAll() {
        assertEquals(StickerCatalogue.all.size, StickerCatalogue.search("").size)
        assertEquals(StickerCatalogue.all.size, StickerCatalogue.search("   ").size)
    }

    @Test
    fun noMatchReturnsEmpty() {
        assertTrue(StickerCatalogue.search("zzz-no-such-sticker").isEmpty())
        assertTrue(StickerCatalogue.search("qw x y z nope").isEmpty())
    }

    @Test
    fun multiTokenSearchRequiresAllTokens() {
        val both = StickerCatalogue.search("emoji face")
        assertTrue("multi-token requires all tokens", both.all { it.kind == StickerKind.Emoji })
    }

    @Test
    fun byIdLookup() {
        val first = checkNotNull(StickerCatalogue.all.firstOrNull()) { "catalogue empty" }
        assertEquals(first.id, StickerCatalogue.byId(first.id)?.id)
        assertNull(StickerCatalogue.byId("does-not-exist"))
    }
}
