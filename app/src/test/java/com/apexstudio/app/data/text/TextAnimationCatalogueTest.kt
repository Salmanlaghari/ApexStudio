package com.apexstudio.app.data.text

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TextAnimationCatalogueTest {

    @Test
    fun presetsCountIs184() {
        assertEquals(184, TextAnimationCatalogue.presets.size)
    }

    @Test
    fun categoriesAre17() {
        assertEquals(17, TextAnimationCatalogue.categories.size)
        assertEquals(17, TextAnimationCatalogue.countsByCategory().size)
    }

    @Test
    fun idsAreUnique() {
        val ids = TextAnimationCatalogue.presets.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
        assertTrue(ids.all { it.isNotBlank() })
    }

    @Test
    fun namesAreUnique() {
        val names = TextAnimationCatalogue.presets.map { it.name }
        assertEquals(names.size, names.toSet().size)
        assertTrue(names.all { it.isNotBlank() })
    }

    @Test
    fun perCategoryCounts() {
        val counts = TextAnimationCatalogue.countsByCategory()
        for (category in TextAnimationCatalogue.categories) {
            val expected = if (category.startsWith("AE ")) 8 else 12
            assertEquals(category, expected, counts[category])
            assertEquals(category, expected, TextAnimationCatalogue.byCategory(category).size)
        }
    }

    @Test
    fun aePresetAnimationIdsAreEngineSupported() {
        val supportedIntroIds = setOf("POP_SPRING", "DROP_IN", "SLIDE_LEFT", "SLIDE_RIGHT", "SLIDE_UP", "BOUNCE", "ZOOM_IN", "BLUR_IN", "FADE_IN", "PULSE", "TYPEWRITER", "3D_FLIP_X", "3D_ROTATE_Y", "3D_TUMBLE", "3D_SWING", "3D_ISOMETRIC", "3D_DEPTH_WARP", "NONE")
        val supportedOutroIds = setOf("FADE_OUT", "SLIDE_DOWN", "SHRINK", "SLIDE_UP", "SLIDE_LEFT_OUT", "ZOOM_OUT", "BLUR_OUT", "NONE")
        for (preset in TextAnimationCatalogue.presets.filter { it.id.startsWith("ae-") }) {
            assertTrue("AE preset ${preset.id} intro animation ${preset.intro} is not engine supported", preset.intro in supportedIntroIds)
            assertTrue("AE preset ${preset.id} outro animation ${preset.outro} is not engine supported", preset.outro in supportedOutroIds)
        }
    }

    @Test
    fun choiceMatchesPresetFields() {
        val preset = TextAnimationCatalogue.presets.first()
        val choice = preset.choice()
        assertEquals(preset.intro, choice.intro)
        assertEquals(preset.introMs, choice.introMs)
        assertEquals(preset.outro, choice.outro)
        assertEquals(preset.outroMs, choice.outroMs)
        assertEquals(preset.stagger, choice.staggerMode)
        assertEquals(preset.staggerAmount, choice.staggerAmount, 0f)
        assertEquals(choice, preset.applyTo())
    }

    @Test
    fun staggerAmountInRange() {
        for (preset in TextAnimationCatalogue.presets) {
            assertTrue(preset.staggerAmount in 0f..1f)
            assertTrue(preset.introMs > 0L)
        }
    }

    @Test
    fun searchFindsByNameCategoryTagAndHint() {
        assertTrue(TextAnimationCatalogue.search("Velvet").isNotEmpty())
        assertTrue(TextAnimationCatalogue.search("velvet").isNotEmpty())
        assertTrue(TextAnimationCatalogue.search("Bounce").isNotEmpty())
        assertTrue(TextAnimationCatalogue.search("bounce").isNotEmpty())
        assertTrue(TextAnimationCatalogue.search("Pop & Bounce").size == 12)
        assertTrue(TextAnimationCatalogue.search("typewriter").isNotEmpty())
        assertTrue(TextAnimationCatalogue.search("whisper").isNotEmpty())
        assertEquals(184, TextAnimationCatalogue.search("").size)
        assertEquals(184, TextAnimationCatalogue.search("   ").size)
    }

    @Test
    fun findByIdWorks() {
        val first = TextAnimationCatalogue.presets.first()
        assertNotNull(TextAnimationCatalogue.find(first.id))
        assertEquals(first, TextAnimationCatalogue.find(first.id))
        assertEquals(first, TextAnimationCatalogue.find(first.id.uppercase()))
        assertEquals(null, TextAnimationCatalogue.find("does-not-exist-12345"))
    }

    @Test
    fun staggerEndpointsZero() {
        val count = 6
        for (index in 0 until count) {
            assertEquals(0f, TextStaggerMath.unitProgress(0f, index, count, 0.5f), 0.0001f)
            assertEquals(0f, TextStaggerMath.unitProgress(0f, index, count, 0f), 0.0001f)
            assertEquals(0f, TextStaggerMath.unitProgress(0f, index, count, 1f), 0.0001f)
        }
    }

    @Test
    fun staggerEndpointsOne() {
        val count = 6
        for (index in 0 until count) {
            assertEquals(1f, TextStaggerMath.unitProgress(1f, index, count, 0.5f), 0.0001f)
            assertEquals(1f, TextStaggerMath.unitProgress(1f, index, count, 0f), 0.0001f)
            assertEquals(1f, TextStaggerMath.unitProgress(1f, index, count, 1f), 0.0001f)
        }
    }

    @Test
    fun staggerMiddleUnitBetween() {
        val middle = TextStaggerMath.unitProgress(0.5f, 2, 5, 0.5f)
        assertTrue(middle > 0f)
        assertTrue(middle < 1f)
        val first = TextStaggerMath.unitProgress(0.5f, 0, 5, 0.5f)
        val last = TextStaggerMath.unitProgress(0.5f, 4, 5, 0.5f)
        assertTrue(first >= middle)
        assertTrue(middle >= last)
        assertTrue(first > last)
    }

    @Test
    fun staggerHandlesSingleAndZeroAmountAndClamping() {
        assertEquals(0f, TextStaggerMath.unitProgress(0f, 0, 1, 0.8f), 0.0001f)
        assertEquals(1f, TextStaggerMath.unitProgress(1f, 0, 1, 0.8f), 0.0001f)
        val singleMiddle = TextStaggerMath.unitProgress(0.5f, 0, 1, 0.8f)
        assertTrue(singleMiddle > 0f && singleMiddle < 1f)
        val zeroAmount = TextStaggerMath.unitProgress(0.5f, 3, 5, 0f)
        assertTrue(zeroAmount > 0f && zeroAmount < 1f)
        assertEquals(1f, TextStaggerMath.unitProgress(2f, 0, 4, 0.5f), 0.0001f)
        assertEquals(0f, TextStaggerMath.unitProgress(-1f, 0, 4, 0.5f), 0.0001f)
        assertEquals(0f, TextStaggerMath.unitProgress(0.5f, 0, 0, 0.5f), 0.0001f)
    }

    @Test
    fun wordRangesEnglish() {
        val ranges = TextStaggerMath.wordRanges("hello brave world")
        assertEquals(3, ranges.size)
        assertEquals(0..4, ranges[0])
        assertEquals(6..10, ranges[1])
        assertEquals(12..16, ranges[2])
        assertEquals("hello", "hello brave world".substring(ranges[0].first, ranges[0].last + 1))
        assertEquals("brave", "hello brave world".substring(ranges[1].first, ranges[1].last + 1))
        assertEquals("world", "hello brave world".substring(ranges[2].first, ranges[2].last + 1))
    }

    @Test
    fun wordRangesUrduWithSpaces() {
        val text = "محبت ہمیشہ زندہ رہتی ہے"
        val ranges = TextStaggerMath.wordRanges(text)
        assertEquals(5, ranges.size)
        assertEquals(0, ranges[0].first)
        for (range in ranges) {
            val word = text.substring(range.first, range.last + 1)
            assertTrue(word.isNotBlank())
            assertTrue(word.none { it.isWhitespace() })
        }
        assertEquals("محبت", text.substring(ranges[0].first, ranges[0].last + 1))
        assertEquals("ہمیشہ", text.substring(ranges[1].first, ranges[1].last + 1))
    }

    @Test
    fun wordRangesEdgeCases() {
        assertTrue(TextStaggerMath.wordRanges("").isEmpty())
        assertTrue(TextStaggerMath.wordRanges("   ").isEmpty())
        val single = TextStaggerMath.wordRanges("hello")
        assertEquals(listOf(0..4), single)
        val spaced = TextStaggerMath.wordRanges("  hello   brave  ")
        assertEquals(2, spaced.size)
        assertEquals(2..6, spaced[0])
        assertEquals(10..14, spaced[1])
        val tabbed = TextStaggerMath.wordRanges("one\ttwo\nthree")
        assertEquals(3, tabbed.size)
    }

    @Test
    fun visibleUnitsMonotonicAndEndpoints() {
        val count = 8
        assertEquals(0, TextStaggerMath.visibleUnits(0f, count, 0.6f))
        assertEquals(count, TextStaggerMath.visibleUnits(1f, count, 0.6f))
        var previous = 0
        var step = 0
        while (step <= 20) {
            val p = step / 20f
            val visible = TextStaggerMath.visibleUnits(p, count, 0.6f)
            assertTrue("visibleUnits decreased at p=$p", visible >= previous)
            assertTrue(visible in 0..count)
            previous = visible
            step++
        }
        assertEquals(count, previous)
    }

    @Test
    fun visibleUnitsHandlesEdgeCases() {
        assertEquals(0, TextStaggerMath.visibleUnits(0.5f, 0, 0.5f))
        assertEquals(0, TextStaggerMath.visibleUnits(0f, 1, 0.5f))
        assertEquals(1, TextStaggerMath.visibleUnits(1f, 1, 0.5f))
        assertEquals(5, TextStaggerMath.visibleUnits(1f, 5, 0f))
        assertEquals(0, TextStaggerMath.visibleUnits(0f, 5, 0f))
    }
}
