package com.apexstudio.app.data.template

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ApexTemplateCatalogTest {

    private val solidMidpoints = setOf(
        "fade_black", "dip_black", "fade_white", "flash", "dip_white"
    )

    /** Real clip in-animation presets (ClipAnimationPresets IN entries). */
    private val inPresets = setOf(
        "FADE_IN", "SLIDE_LEFT", "SLIDE_RIGHT", "SLIDE_UP",
        "BLUR_IN", "ZOOM_IN", "POP_FADE_IN"
    )

    @Test
    fun catalogLoadsAll1000PlusWithNoSkippedOrErrors() {
        val result = ApexTemplateCatalog.loadFromCode()
        assertTrue("catalog should be ok: ${result.errors.take(5)}", result.ok)
        assertTrue("catalog should have 1000+ templates, got ${result.templates.size}", result.templates.size >= 1000)
        assertEquals(0, result.skippedIds.size)
        assertEquals(0, result.errors.size)
    }

    @Test
    fun allTemplateIdsAreUnique() {
        val ids = ApexTemplateCatalog.loadFromCode().templates.map { it.id }
        assertEquals(ids.size, ids.distinct().size)
    }

    @Test
    fun categoriesHaveSubstantialCounts() {
        val templates = ApexTemplateCatalog.loadFromCode().templates
        val counts = templates.groupingBy { it.category }.eachCount()
        assertTrue("expected 23 categories, got ${counts.size}", counts.size == 23)
        counts.forEach { (category, count) ->
            assertTrue("category $category should have substantial count, got $count", count >= 35)
        }
    }

    @Test
    fun everyTemplateIsValid() {
        ApexTemplateCatalog.loadFromCode().templates.forEach { template ->
            val reasons = ApexTemplateCatalog.reasonsFor(template)
            assertTrue(
                "template ${template.id} should be valid but reasons were: $reasons",
                reasons.isEmpty()
            )
        }
    }

    @Test
    fun noSolidMidpointTransitionsAndAllTransitionsAllowed() {
        ApexTemplateCatalog.loadFromCode().templates.forEach { template ->
            template.clipSlots.forEach { slot ->
                assertFalse(
                    "template ${template.id} uses forbidden solid midpoint '${slot.transition}'",
                    slot.transition in solidMidpoints
                )
                assertTrue(
                    "template ${template.id} transition '${slot.transition}' not allowed",
                    slot.transition in ApexTemplateCatalog.ALLOWED_TRANSITIONS
                )
            }
        }
    }

    @Test
    fun slotsAreBeatAlignedWithSafeHandlesAndOpaqueBackdrop() {
        ApexTemplateCatalog.loadFromCode().templates.forEach { template ->
            assertTrue(template.beatMs > 0L)
            template.clipSlots.forEachIndexed { index, slot ->
                assertEquals(
                    "template ${template.id} slot $index beat alignment",
                    0L, slot.durationMs % template.beatMs
                )
                assertTrue(slot.transitionDurationMs > 0L)
                assertTrue(slot.transitionDurationMs <= slot.durationMs / 2L)
                val next = template.clipSlots[(index + 1) % template.clipSlots.size]
                assertTrue(slot.transitionDurationMs <= next.durationMs / 2L)
            }
            assertTrue(ApexTemplateCatalog.isOpaque(template.themeBackground.fallbackStartArgb))
            assertTrue(ApexTemplateCatalog.isOpaque(template.themeBackground.fallbackEndArgb))
            assertTrue(template.totalDurationMs <= template.musicTrack.durationMs)
        }
    }

    @Test
    fun slotWindowsAreExactAndCumulative() {
        ApexTemplateCatalog.loadFromCode().templates.forEach { template ->
            val windows = ApexTemplateMath.slotWindows(template)
            assertEquals(template.clipSlots.size, windows.size)
            var start = 0L
            template.clipSlots.forEachIndexed { index, slot ->
                assertEquals(start, windows[index].startMs)
                assertEquals(start + slot.durationMs, windows[index].endMs)
                assertEquals(slot.durationMs, windows[index].durationMs)
                assertEquals(index, ApexTemplateMath.slotIndexAt(template, windows[index].startMs))
                start += slot.durationMs
            }
            assertEquals(template.totalDurationMs, windows.last().endMs)
            assertEquals(template.totalDurationMs, start)
            assertNull(ApexTemplateMath.slotIndexAt(template, template.totalDurationMs))
            assertNull(ApexTemplateMath.slotIndexAt(template, -1L))
        }
    }

    @Test
    fun planSignatureIsStableAndDistinct() {
        val signatures = ApexTemplateCatalog.loadFromCode().templates.map { template ->
            val signature = ApexTemplateMath.planSignature(template)
            assertEquals(signature, ApexTemplateMath.planSignature(template))
            signature
        }
        assertEquals(signatures.size, signatures.distinct().size)
    }

    @Test
    fun clipAnimationPresetForMapsAllowedTransitionsToRealInPresets() {
        ApexTemplateCatalog.ALLOWED_TRANSITIONS.forEach { transition ->
            val preset = ApexTemplateMath.clipAnimationPresetFor(transition)
            assertTrue(
                "preset for '$transition' was '$preset'",
                preset in inPresets
            )
        }
    }

    @Test
    fun byIdReturnsExactTemplateOrNull() {
        val templates = ApexTemplateCatalog.loadFromCode().templates
        templates.forEach { template ->
            assertEquals(template, ApexTemplateCatalog.byId(templates, template.id))
        }
        assertNull(ApexTemplateCatalog.byId(templates, "does-not-exist"))
    }

    @Test
    fun validateEmptyAndDuplicateListsAreNotOk() {
        assertFalse(ApexTemplateCatalog.validate(emptyList()).ok)
        val one = ApexTemplateCatalog.loadFromCode().templates.first()
        val duplicated = ApexTemplateCatalog.validate(listOf(one, one))
        assertFalse(duplicated.ok)
        assertTrue(duplicated.skippedIds.contains(one.id))
    }
}
