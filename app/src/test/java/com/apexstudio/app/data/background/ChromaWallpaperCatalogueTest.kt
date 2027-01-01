package com.apexstudio.app.data.background

import org.junit.Assert.*
import org.junit.Test

class ChromaWallpaperCatalogueTest {

    // The real Apply lifecycle and persisted project reopen are exercised by
    // WallpaperChromaProjectIntegrationTest; this class is catalogue-only.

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
    fun everyWallpaperHasValidColours() {
        ChromaWallpaperCatalogue.all.forEach { w ->
            assertEquals("${w.id} color1 opaque", 0xFF, w.color1 ushr 24)
            assertEquals("${w.id} color2 opaque", 0xFF, w.color2 ushr 24)
            assertTrue("${w.id} name non-blank", w.name.isNotBlank())
            assertTrue("${w.id} previewUri", w.previewUri.contains(w.id))
        }
    }
}
