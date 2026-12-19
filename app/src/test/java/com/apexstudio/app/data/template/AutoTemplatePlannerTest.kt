package com.apexstudio.app.data.template

import com.apexstudio.app.domain.model.WorkspaceEffectPresets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoTemplatePlannerTest {

    private val builtinTransitions = setOf(
        "cross_dissolve", "cross", "dissolve", "wipe_left", "wipe", "zoom_blur", "zoom", "zoom_push",
        "slide_left", "slide", "glitch", "fade_black", "dip_black", "fade_white", "flash", "dip_white",
        "wipe_right", "wipe_up", "wipe_down", "clock_wipe", "radial_wipe", "circle", "slide_right",
        "slide_up", "light_leak", "cross_blur", "blur", "doorway", "pixelize", "crosswarp"
    )

    @Test
    fun catalogHasEightTemplatesWithValidSlots() {
        val templates = AutoTemplateCatalog.templates
        assertEquals("catalog size", 8, templates.size)

        val ids = templates.map { it.id }.toSet()
        assertEquals("unique ids", 8, ids.size)

        val expectedIds = setOf(
            "auto_slomo_blur", "auto_beat_cuts", "auto_zoom_pulse", "auto_fade_story",
            "auto_glitch_cut", "auto_smooth_zoom", "auto_split_blur", "auto_cinematic"
        )
        assertEquals("template ids", expectedIds, ids)

        for (template in templates) {
            for (slot in template.slots) {
                val effectOk = slot.effectId == null || slot.effectId in WorkspaceEffectPresets.all
                assertTrue("effectId ${slot.effectId} not in presets for ${template.id}", effectOk)
                val transitionOk = slot.transitionToNextType == null || slot.transitionToNextType in builtinTransitions
                assertTrue("transition ${slot.transitionToNextType} not builtin for ${template.id}", transitionOk)
                assertTrue("speed out of range for ${template.id}", slot.speed in 0.25f..4f)
            }
        }
    }

    @Test
    fun slomoPlanExpandsClips() {
        val template = AutoTemplateCatalog.byId("auto_slomo_blur")!!
        val plan = AutoTemplatePlanner.plan(template, listOf(AutoTemplateSource("src", 0, 20000)))!!
        assertNotNull(plan)
        val clips = plan.clips

        assertTrue("clips > slots", clips.size > template.slots.size)
        assertEquals("first trimStart", 0L, clips.first().trimStartMs)
        assertEquals("last trimEnd", 20000L, clips.last().trimEndMs)

        for (i in 1 until clips.size) {
            assertEquals("contiguous at $i", clips[i - 1].trimEndMs, clips[i].trimStartMs)
        }

        assertEquals("total output", clips.sumOf { it.outputDurationMs }, plan.totalOutputMs)

        val first = clips.first()
        assertEquals(0.5f, first.speed)
        assertEquals("first output duration", ((first.trimEndMs - first.trimStartMs).toDouble() / 0.5).toLong(), first.outputDurationMs)
    }

    @Test
    fun beatCutsPlan() {
        val template = AutoTemplateCatalog.byId("auto_beat_cuts")!!
        val plan = AutoTemplatePlanner.plan(template, listOf(AutoTemplateSource("src", 0, 4000)))!!
        assertNotNull(plan)

        assertEquals("beat clip count", 8, plan.clips.size)
        for (clip in plan.clips) {
            assertEquals("output duration", 500L, clip.outputDurationMs)
        }

        for (i in plan.clips.indices) {
            val hasTransition = plan.clips[i].transitionToNextType != null
            assertEquals("transition presence at $i", i < plan.clips.size - 1, hasTransition)
        }
    }

    @Test
    fun fadeStoryUsesBothSources() {
        val template = AutoTemplateCatalog.byId("auto_fade_story")!!
        val plan = AutoTemplatePlanner.plan(
            template,
            listOf(AutoTemplateSource("a", 0, 3000), AutoTemplateSource("b", 0, 3000))
        )!!
        assertNotNull(plan)

        val sourceIds = plan.clips.map { it.sourceClipId }.toSet()
        assertTrue("source a present", "a" in sourceIds)
        assertTrue("source b present", "b" in sourceIds)

        assertEquals("source span sum", 6000L, plan.clips.sumOf { it.sourceSpanMs })
    }

    @Test
    fun cinematicPlan() {
        val template = AutoTemplateCatalog.byId("auto_cinematic")!!
        val plan = AutoTemplatePlanner.plan(template, listOf(AutoTemplateSource("src", 0, 1000)))!!
        assertNotNull(plan)

        assertEquals("cinematic clip count", 1, plan.clips.size)
        val clip = plan.clips.first()
        assertEquals("trim end", 1000L, clip.trimEndMs)
        assertNull("transition null", clip.transitionToNextType)
    }

    @Test
    fun planRejectsInvalidSources() {
        val template = AutoTemplateCatalog.byId("auto_beat_cuts")!!

        assertNull("empty sources", AutoTemplatePlanner.plan(template, emptyList()))
        assertNull("short source", AutoTemplatePlanner.plan(template, listOf(AutoTemplateSource("src", 0, 100))))
    }

    @Test
    fun beatCutsLongSourceScales() {
        val template = AutoTemplateCatalog.byId("auto_beat_cuts")!!
        val plan = AutoTemplatePlanner.plan(template, listOf(AutoTemplateSource("src", 0, 600000)))!!
        assertNotNull(plan)

        assertTrue("slotScale > 1", plan.slotScale > 1)
        assertTrue("clip count <= 80", plan.clips.size <= 80)
        assertEquals("source span sum", 600000L, plan.clips.sumOf { it.sourceSpanMs })
    }

    @Test
    fun slomoMappingFormula() {
        val template = AutoTemplateCatalog.byId("auto_slomo_blur")!!
        val plan = AutoTemplatePlanner.plan(template, listOf(AutoTemplateSource("src", 0, 20000)))!!
        assertNotNull(plan)

        for (clip in plan.clips) {
            val expected = ((clip.trimEndMs - clip.trimStartMs).toDouble() / clip.speed.toDouble()).toLong().coerceAtLeast(1)
            assertEquals("output duration formula", expected, clip.outputDurationMs)
        }
    }
}
