package com.apexstudio.app.ui.screens.editor

import com.apexstudio.app.data.fx.FxPreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Plain-language taxonomy: honest counts, no double counting.
 * Every built-in effect lives in exactly one category, so the
 * numbers on the category pills add up to the real catalog size.
 */
class EffectsTaxonomyTest {

    @Test
    fun `every effect is in exactly one category and counts add up`() {
        val counted = EffectsSheetCatalog.categoriesWithCounts()
        assertTrue(counted.all { it.second > 0 })
        assertEquals(FxPreset.values().size, counted.sumOf { it.second })
        val seen = mutableSetOf<String>()
        for ((category, count) in counted) {
            val effects = EffectsSheetCatalog.effectsIn(category)
            assertEquals(count, effects.size)
            for (effect in effects) {
                assertTrue("duplicate ${effect.id}", seen.add(effect.id))
                assertEquals(category, EffectsSheetCatalog.plainCategoryFor(effect))
            }
        }
        assertEquals(FxPreset.values().map { it.id }.toSet(), seen)
    }

    @Test
    fun `categories use plain names with one line explanations`() {
        for (category in EffectCategory.values()) {
            assertTrue(category.label.isNotBlank())
            assertTrue(category.description.isNotBlank())
        }
        // Spot-check the mapping a first-time user would expect.
        fun categoryOf(id: String) =
            EffectsSheetCatalog.plainCategoryFor(FxPreset.byId(id)!!)
        assertEquals(EffectCategory.COLOUR, categoryOf("vignette"))
        assertEquals(EffectCategory.BLUR_MOVEMENT, categoryOf("soft_blur"))
        assertEquals(EffectCategory.GLOW_LIGHT, categoryOf("bloom"))
        assertEquals(EffectCategory.DISTORTION, categoryOf("creator_ripple_lagoon"))
        assertEquals(EffectCategory.STYLIZE_ART, categoryOf("sketch_lines"))
        assertEquals(EffectCategory.GLITCH, categoryOf("glitch"))
        assertEquals(EffectCategory.OLD_FILM, categoryOf("film_grain"))
        assertEquals(EffectCategory.ANIMATED, categoryOf("hue_cycle"))
        assertEquals(EffectCategory.NATURE_PORTRAIT, categoryOf("rain"))
        assertEquals(EffectCategory.PARTICLES, categoryOf("gold_dust"))
        // Creator Pack variants sit with their look, not a pack silo.
        assertEquals(EffectCategory.COLOUR, categoryOf("creator_tone_teal"))
        assertEquals(EffectCategory.GLITCH, categoryOf("creator_crt_amber"))
    }

    @Test
    fun `group counts are computed from the real catalog`() {
        assertEquals(
            EffectsSheetCatalog.videoEffects.size +
                EffectsSheetCatalog.megaEffectCombos.size,
            EffectsSheetCatalog.groupCount(EffectsGroup.VIDEO)
        )
        assertEquals(
            EffectsSheetCatalog.bodyEffects.size,
            EffectsSheetCatalog.groupCount(EffectsGroup.BODY)
        )
        assertEquals(
            EffectsSheetCatalog.photoEffects.size,
            EffectsSheetCatalog.groupCount(EffectsGroup.PHOTO)
        )
        assertEquals(
            EffectsSheetCatalog.smartEffects.size,
            EffectsSheetCatalog.groupCount(EffectsGroup.SMART)
        )
    }
}

class EffectsBrowserCountTest {
    @org.junit.Test
    fun `browser total is built-ins plus installed downloads only`() {
        assertEquals(
            FxPreset.values().size,
            EffectsSheetCatalog.browserTotal(0)
        )
        assertEquals(
            FxPreset.values().size + 3,
            EffectsSheetCatalog.browserTotal(3)
        )
        assertEquals(
            FxPreset.values().size,
            EffectsSheetCatalog.browserTotal(-5)
        )
    }
}
