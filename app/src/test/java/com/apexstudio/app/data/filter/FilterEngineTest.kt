package com.apexstudio.app.data.filter

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FilterEngineTest {
    private fun presets() = listOf(
        FilterPreset(id = "warm", name = "Warm", category = "Warm", asset = "luts/warm.cube"),
        FilterPreset(id = "cool", name = "Cool", category = "Cool", asset = "luts/cool.cube"),
        FilterPreset(id = "dl", name = "Downloaded", category = "Cinematic", asset = "downloaded-lut://x")
    )

    @Test
    fun `registry ids are unique`() {
        val defs = FilterEngine.definitions(presets())
        val ids = defs.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
    }

    @Test
    fun `duplicate preset ids are deduped`() {
        val duplicated = presets() + FilterPreset(id = "warm", name = "Warm copy", category = "Warm", asset = "luts/warm2.cube")
        val defs = FilterEngine.definitions(duplicated)
        assertEquals(3, defs.size)
        assertEquals("Warm", defs.first { it.id == "warm" }.name)
    }

    @Test
    fun `every listed filter has a renderer and valid intensity range`() {
        val defs = FilterEngine.definitions(presets())
        assertTrue(defs.isNotEmpty())
        defs.forEach { def ->
            assertTrue(def.rendersInPreviewAndExport)
            assertTrue(def.renderer.id.isNotBlank())
            assertTrue(def.parameters.isNotEmpty())
            def.parameters.forEach { p ->
                assertTrue(p.isValid)
                assertEquals(p.max, p.clamp(p.max + 5f), 0.0001f)
                assertEquals(p.min, p.clamp(p.min - 5f), 0.0001f)
            }
            assertNotNull(FilterEngine.byId(def.id, presets()))
        }
    }

    @Test
    fun `search and category filter use the registry`() {
        assertTrue(FilterEngine.search("warm", presets()).any { it.id == "warm" })
        assertTrue(FilterEngine.byCategory(FilterEngineCategory.WARM, presets()).all { it.category == FilterEngineCategory.WARM })
        assertFalse(FilterEngine.canApply("nope", presets(), emptySet()))
    }

    @Test
    fun `search accepts null and blank query without crash`() {
        assertEquals(3, FilterEngine.search(null, presets()).size)
        assertEquals(3, FilterEngine.search("   ", presets()).size)
    }

    @Test
    fun `downloaded filters are gated until available`() {
        val downloaded = FilterEngine.definitions(presets()).first { it.pack == FilterPack.DOWNLOADED }
        assertTrue(FilterEngine.requiresDownload(downloaded, emptySet()))
        assertFalse(FilterEngine.canApply(downloaded.id, presets(), emptySet()))
        assertTrue(FilterEngine.canApply(downloaded.id, presets(), setOf(downloaded.id)))
    }

    @Test
    fun `intensity is clamped`() {
        val def = FilterEngine.definitions(presets()).first()
        assertEquals(1f, FilterEngine.normalizedIntensity(def, 5f), 0.0001f)
        assertEquals(0f, FilterEngine.normalizedIntensity(def, -1f), 0.0001f)
    }

    @Test
    fun `normalized intensity falls back when parameter is missing`() {
        val def = FilterEngine.definitions(presets()).first().copy(parameters = emptyList())
        assertEquals(1f, FilterEngine.normalizedIntensity(def, 5f), 0.0001f)
        assertEquals(0f, FilterEngine.normalizedIntensity(def, -1f), 0.0001f)
    }
}
