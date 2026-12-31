package com.apexstudio.app.data.filter

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FilterUsageStoreTest {

    private fun preset(id: String, category: String = "cinematic") = FilterPreset(
        id = id,
        name = id.replaceFirstChar { it.uppercase() },
        category = category,
        asset = "",
    )

    private fun sampleManifest(): FilterManifest = FilterManifest(
        filters = listOf(
            preset("warm", "cinematic"),
            preset("noir", "mono"),
            preset("teal", "cinematic"),
        ),
        categories = listOf(
            FilterCategory(id = "cinematic", name = "Cinematic", filters = listOf(preset("warm", "cinematic"), preset("teal", "cinematic"))),
            FilterCategory(id = "mono", name = "Mono", filters = listOf(preset("noir", "mono"))),
        ),
    )

    @Test
    fun `toggleFavourite adds and removes IDs and ignores blanks`() {
        val afterAdd = FilterUsageStore.toggleFavourite(emptySet(), "warm")
        assertTrue("warm" in afterAdd)
        val afterBlank = FilterUsageStore.toggleFavourite(afterAdd, "  ")
        assertEquals(afterAdd, afterBlank)
        val afterRemove = FilterUsageStore.toggleFavourite(afterAdd, "warm")
        assertFalse("warm" in afterRemove)
    }

    @Test
    fun `recordRecent deduplicates moves to front and caps length`() {
        var list = emptyList<String>()
        list = FilterUsageStore.recordRecent(list, "a", maxItems = 3)
        list = FilterUsageStore.recordRecent(list, "b", maxItems = 3)
        list = FilterUsageStore.recordRecent(list, "c", maxItems = 3)
        list = FilterUsageStore.recordRecent(list, "a", maxItems = 3)
        assertEquals(listOf("a", "c", "b"), list)

        list = FilterUsageStore.recordRecent(list, "d", maxItems = 3)
        assertEquals(listOf("d", "a", "c"), list)
    }

    @Test
    fun `resolvePresetsForTab handles All Favourites Recent and category tabs`() {
        val m = sampleManifest()
        assertEquals(3, FilterUsageStore.resolvePresetsForTab(m, FilterUsageStore.TAB_ALL, emptySet(), emptyList()).size)
        assertEquals(
            listOf("noir", "warm"),
            FilterUsageStore.resolvePresetsForTab(m, FilterUsageStore.TAB_RECENT, emptySet(), listOf("noir", "missing", "warm")).map { it.id },
        )
        assertEquals(
            listOf("warm", "teal"),
            FilterUsageStore.resolvePresetsForTab(m, FilterUsageStore.TAB_FAVOURITES, setOf("warm", "teal"), emptyList()).map { it.id },
        )
        assertEquals(
            listOf("noir"),
            FilterUsageStore.resolvePresetsForTab(m, "mono", emptySet(), emptyList()).map { it.id },
        )
    }

    @Test
    fun `csv encode and decode round-trips cleanly`() {
        val encoded = FilterUsageStore.encodeList(listOf("warm", "noir", "warm", "  "))
        assertEquals("warm,noir", encoded)
        assertEquals(listOf("warm", "noir"), FilterUsageStore.decodeList(encoded))
        assertEquals(setOf("warm", "noir"), FilterUsageStore.decodeSet(encoded))
    }
}
