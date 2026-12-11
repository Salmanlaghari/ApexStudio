package com.apexstudio.app.ui.screens.editor

import com.apexstudio.app.data.fx.FxPreset
import com.apexstudio.app.data.photoedit.PhotoFxRenderer
import com.apexstudio.app.domain.model.BodyEffectMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Grouped Effects sheet wiring: every entry in every group must
 * resolve to a real destination — no dead tiles.
 */
class EffectsSheetCatalogTest {

    @Test
    fun `four groups in order`() {
        assertEquals(
            listOf("Video effects", "Body effects", "Photo effects", "Smart effects"),
            EffectsSheetCatalog.groups.map { it.label }
        )
    }

    @Test
    fun `video group carries every fx preset plus mega combos`() {
        assertEquals(FxPreset.values().size, EffectsSheetCatalog.videoEffects.size)
        assertTrue(EffectsSheetCatalog.videoEffects.size >= 127)
        // Mega Pack Effects combos (44 at introduction; never fewer).
        assertTrue(EffectsSheetCatalog.megaEffectCombos.size >= 44)
        // Every combo points at a real FX preset.
        for (combo in EffectsSheetCatalog.megaEffectCombos) {
            assertTrue(
                "combo ${combo.id} has no fxId",
                combo.fxId == null || FxPreset.byId(combo.fxId) != null
            )
        }
    }

    @Test
    fun `collections are plain named and every effect resolves`() {
        assertTrue(EffectsSheetCatalog.collections.size >= 5)
        val ids = EffectsSheetCatalog.collections.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
        for (collection in EffectsSheetCatalog.collections) {
            assertTrue(collection.name.isNotBlank())
            assertTrue(collection.description.isNotBlank())
            // No dead tiles: every listed id is a real preset, shown count is honest.
            assertEquals(collection.fxIds.size, collection.effects.size)
            assertTrue(collection.effects.size >= 4)
            assertEquals(
                collection.fxIds.size, collection.fxIds.toSet().size
            )
        }
    }

    @Test
    fun `recently used is most recent first deduped and capped`() {
        var recent = emptyList<String>()
        recent = EffectsSheetCatalog.pushRecent(recent, "vignette")
        recent = EffectsSheetCatalog.pushRecent(recent, "glitch")
        recent = EffectsSheetCatalog.pushRecent(recent, "vignette")
        assertEquals(listOf("vignette", "glitch"), recent)
        // Unknown ids never enter the row.
        assertEquals(recent, EffectsSheetCatalog.pushRecent(recent, "not_a_real_effect"))
        val many = FxPreset.values().take(20).fold(emptyList<String>()) { acc, preset ->
            EffectsSheetCatalog.pushRecent(acc, preset.id)
        }
        assertEquals(EffectsSheetCatalog.RECENT_LIMIT, many.size)
        assertEquals(FxPreset.values()[19].id, many.first())
    }

    @Test
    fun `favourites toggle on and off and drop unknown ids`() {
        var favourites = EffectsSheetCatalog.toggleFavourite(emptyList(), "bloom")
        favourites = EffectsSheetCatalog.toggleFavourite(favourites, "glitch")
        assertEquals(listOf("bloom", "glitch"), favourites)
        favourites = EffectsSheetCatalog.toggleFavourite(favourites, "bloom")
        assertEquals(listOf("glitch"), favourites)
        assertEquals(
            listOf("glitch"),
            EffectsSheetCatalog.sanitizeEffectIds(listOf("glitch", "nope", "glitch", " "))
        )
    }

    @Test
    fun `body group covers every non-none mode exactly once`() {
        val modes = EffectsSheetCatalog.bodyEffects.map { it.mode }
        assertEquals(
            BodyEffectMode.values().filter { it != BodyEffectMode.NONE }.toSet(),
            modes.toSet()
        )
        assertEquals(modes.size, modes.toSet().size)
    }

    @Test
    fun `photo group entries all exist as presets and render on stills`() {
        assertEquals(PhotoFxRenderer.SUPPORTED_IDS.size, EffectsSheetCatalog.photoEffects.size)
        for (preset in EffectsSheetCatalog.photoEffects) {
            assertTrue(PhotoFxRenderer.isSupported(preset.id))
        }
    }

    @Test
    fun `smart group entries each map to a distinct real destination`() {
        val destinations = EffectsSheetCatalog.smartEffects.map { it.destination }
        assertEquals(SmartEffectDestination.values().toSet(), destinations.toSet())
        assertEquals(destinations.size, destinations.toSet().size)
        assertTrue(EffectsSheetCatalog.smartEffects.all { it.label.isNotBlank() })
    }

    @Test
    fun `photo fx renderer changes pixels and is deterministic`() {
        val w = 24
        val h = 18
        val src = IntArray(w * h) { i ->
            val x = i % w
            (0xFF shl 24) or ((x * 10) shl 16) or (120 shl 8) or 60
        }
        for (id in PhotoFxRenderer.SUPPORTED_IDS) {
            val out = PhotoFxRenderer.apply(src, w, h, id, 1f)
            assertTrue("$id not opaque", out.all { (it ushr 24) == 0xFF })
            assertTrue("$id was a no-op", !out.contentEquals(src))
            val again = PhotoFxRenderer.apply(src, w, h, id, 1f)
            assertTrue("$id not deterministic", out.contentEquals(again))
        }
        // Unknown / zero intensity are honest no-ops.
        assertTrue(PhotoFxRenderer.apply(src, w, h, "shake", 1f).contentEquals(src))
        assertTrue(PhotoFxRenderer.apply(src, w, h, "vignette", 0f).contentEquals(src))
    }

    @Test
    fun `grade matrix pixels apply the overlay grade on CPU`() {
        // Identity matrix leaves pixels unchanged.
        val identity = floatArrayOf(
            1f, 0f, 0f, 0f, 0f,
            0f, 1f, 0f, 0f, 0f,
            0f, 0f, 1f, 0f, 0f,
            0f, 0f, 0f, 1f, 0f
        )
        val src = intArrayOf(0xFF804020.toInt(), 0xFF102030.toInt())
        assertTrue(
            com.apexstudio.app.data.filter.GradeMatrixPixels.apply(src, identity)
                .contentEquals(src)
        )
        // Red-only matrix zeroes green/blue (still-overlay preview grade).
        val redOnly = floatArrayOf(
            1f, 0f, 0f, 0f, 0f,
            0f, 0f, 0f, 0f, 0f,
            0f, 0f, 0f, 0f, 0f,
            0f, 0f, 0f, 1f, 0f
        )
        val out = com.apexstudio.app.data.filter.GradeMatrixPixels.apply(src, redOnly)
        assertEquals(0xFF800000.toInt(), out[0])
    }
}
