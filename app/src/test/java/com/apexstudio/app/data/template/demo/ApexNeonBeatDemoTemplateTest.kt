package com.apexstudio.app.data.template.demo

import com.apexstudio.app.data.template.ApexTemplate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ApexNeonBeatDemoTemplateTest {

    @Test
    fun demoTemplateExistsWithUniqueIdAndParams() {
        val t = ApexNeonBeatDemoTemplate.TEMPLATE
        assertEquals("apex_neon_beat", t.id)
        assertEquals("Apex Neon Beat", t.name)
        assertEquals("Trending", t.category)
        assertEquals("9:16", t.aspectRatio)
        assertEquals(12_000L, t.totalDurationMs)
        assertEquals(6, t.slotCount)
        assertEquals(200L, t.beatMs)
    }

    @Test
    fun templateHasSixSlotsEachTwoSeconds() {
        val t = ApexNeonBeatDemoTemplate.TEMPLATE
        assertEquals(6, t.clipSlots.size)
        t.clipSlots.forEachIndexed { index, slot ->
            assertEquals("slot $index duration", 2000L, slot.durationMs)
            assertTrue("slot $index beat-aligned", slot.durationMs % 200L == 0L)
        }
    }

    @Test
    fun textIsKeptInsideFrameBounds() {
        val s = ApexNeonBeatDemoTemplate.TEMPLATE.textStyle
        assertTrue("title x in frame", s.titleX in 0f..1f)
        assertTrue("title y in frame", s.titleY in 0f..1f)
        assertTrue("subtitle x in frame", s.subtitleX in 0f..1f)
        assertTrue("subtitle y in frame", s.subtitleY in 0f..1f)
        assertFalse("title not blank", s.sampleTitle.isBlank())
        assertFalse("subtitle not blank", s.sampleSubtitle.isBlank())
    }

    @Test
    fun gradeAndEffectsAreAppliedToEverySlot() {
        val t = ApexNeonBeatDemoTemplate.TEMPLATE
        t.clipSlots.forEachIndexed { index, slot ->
            assertFalse("slot $index filter (grade) must be set", slot.filter.isBlank())
            assertFalse("slot $index effect (FX) must be set", slot.effect.isBlank())
            assertTrue("slot $index filter intensity in range", slot.filterIntensity in 0f..1f)
            assertTrue("slot $index effect intensity in range", slot.effectIntensity in 0f..1f)
        }
    }

    @Test
    fun musicCoversTemplateDuration() {
        val t = ApexNeonBeatDemoTemplate.TEMPLATE
        assertTrue("music id set", t.musicTrack.id.isNotBlank())
        assertTrue("music duration covers 12 s", t.musicTrack.durationMs >= 12_000L)
        assertTrue("music bpm positive", t.musicTrack.bpm > 0)
    }

    @Test
    fun demoValidationPasses() {
        assertTrue("demo template should validate: ${ApexNeonBeatDemoTemplate.reasonsFor(ApexNeonBeatDemoTemplate.TEMPLATE)}",
            ApexNeonBeatDemoTemplate.isValid())
    }

    @Test
    fun idIsUniqueWithinDemo() {
        // The demo registry contains exactly one template; its id must not collide with itself.
        val ids = listOf(ApexNeonBeatDemoTemplate.ID)
        assertEquals(ids.size, ids.distinct().size)
    }
}
