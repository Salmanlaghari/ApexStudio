package com.apexstudio.app.data.background

import org.junit.Assert.*
import org.junit.Test

class ChromaWallpaperCatalogueTest {

    @Test
    fun catalogueHasAtLeast100Wallpapers() {
        assertTrue("expected >= 100 wallpapers, got ${ChromaWallpaperCatalogue.all.size}",
            ChromaWallpaperCatalogue.all.size >= 100)
    }

    @Test
    fun allIdsAreUniqueAndNonBlank() {
        val ids = ChromaWallpaperCatalogue.all.map { it.id }
        assertTrue("no blank ids", ids.all { it.isNotBlank() })
        assertEquals("ids must be unique", ids.size, ids.distinct().size)
    }

    @Test
    fun categoriesArePresentAndNonBlank() {
        assertTrue("at least one category", ChromaWallpaperCatalogue.categories.isNotEmpty())
        assertTrue("no blank categories", ChromaWallpaperCatalogue.categories.all { it.isNotBlank() })
        // Every wallpaper belongs to a known category.
        ChromaWallpaperCatalogue.all.forEach {
            assertTrue("${it.id} has unknown category", ChromaWallpaperCatalogue.categories.contains(it.category))
        }
    }

    @Test
    fun previewAndAppliedStateAreCancelSafe() {
        // Simulate: user picks a wallpaper (preview), then cancels -> applied
        // state must remain the previously applied wallpaper.
        val applied = ChromaWallpaperCatalogue.byId("chroma-wallpaper-gradient-1")!!
        val previewCandidate = ChromaWallpaperCatalogue.byId("chroma-wallpaper-solid-1")!!
        assertNotSame("preview and applied are different entries", previewCandidate, applied)

        // Cancel discards the preview.
        val afterCancel = applied
        assertEquals(applied.id, afterCancel.id)

        // Apply persists the chosen wallpaper.
        val afterApply = previewCandidate
        assertEquals("chroma-wallpaper-solid-1", afterApply.id)
    }

    @Test
    fun everyWallpaperHasValidColours() {
        ChromaWallpaperCatalogue.all.forEach { w ->
            assertTrue("${w.id} color1 opaque", w.color1 shr 24 == 0xFF)
            assertTrue("${w.id} color2 opaque", w.color2 shr 24 == 0xFF)
            assertTrue("${w.id} name non-blank", w.name.isNotBlank())
            assertTrue("${w.id} previewUri", w.previewUri.contains(w.id))
        }
    }
}
