package com.apexstudio.app.data.animation

import com.apexstudio.app.domain.model.timeline.Curve
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pure-JVM tests for the deterministic filter-animation templates (Wave 4 D). */
class FilterAnimationTemplatesTest {

    private fun mult(template: FilterAnimationTemplate, f: Float) =
        FilterAnimationTemplates.multiplierAt(template, f)

    @Test
    fun multiplierEndpointsAndShapes() {
        assertEquals(0f, mult(FilterAnimationTemplate.FADE_IN, 0f), 1e-4f)
        assertEquals(1f, mult(FilterAnimationTemplate.FADE_IN, 0.30f), 1e-4f)
        assertEquals(1f, mult(FilterAnimationTemplate.FADE_IN, 1f), 1e-4f)
        assertEquals(1f, mult(FilterAnimationTemplate.FADE_OUT, 0.70f), 1e-4f)
        assertEquals(0f, mult(FilterAnimationTemplate.FADE_OUT, 1f), 1e-4f)
        assertEquals(0f, mult(FilterAnimationTemplate.RAMP_UP, 0f), 1e-4f)
        assertEquals(1f, mult(FilterAnimationTemplate.RAMP_UP, 1f), 1e-4f)
        assertEquals(1f, mult(FilterAnimationTemplate.RAMP_DOWN, 0f), 1e-4f)
        assertEquals(0f, mult(FilterAnimationTemplate.RAMP_DOWN, 1f), 1e-4f)
        // Pulse hits its five control points.
        assertEquals(0.35f, mult(FilterAnimationTemplate.PULSE, 0f), 1e-4f)
        assertEquals(1f, mult(FilterAnimationTemplate.PULSE, 0.25f), 1e-4f)
        assertEquals(0.35f, mult(FilterAnimationTemplate.PULSE, 0.50f), 1e-4f)
        assertEquals(1f, mult(FilterAnimationTemplate.PULSE, 0.75f), 1e-4f)
        assertEquals(0.35f, mult(FilterAnimationTemplate.PULSE, 1f), 1e-4f)
        // Fade In is monotonic non-decreasing; out-of-range fractions clamp.
        var prev = -1f
        for (i in 0..20) {
            val v = mult(FilterAnimationTemplate.FADE_IN, i / 20f)
            assertTrue(v >= prev); prev = v
        }
        assertEquals(0f, mult(FilterAnimationTemplate.RAMP_UP, -0.5f), 1e-4f)
        assertEquals(1f, mult(FilterAnimationTemplate.RAMP_UP, 1.5f), 1e-4f)
    }

    @Test
    fun keyframesForGeneratesAbsoluteEditableKeys() {
        val keys = FilterAnimationTemplates.keyframesFor(
            FilterAnimationTemplate.FADE_IN, inMs = 1_000L, outMs = 11_000L, baseIntensity = 0.6f
        )
        assertEquals(3, keys.size)
        assertEquals(1_000L, keys.first().timeMs)
        assertEquals(0f, keys.first().value, 1e-4f)
        assertEquals(4_000L, keys[1].timeMs)
        assertEquals(0.6f, keys[1].value, 1e-4f)
        assertEquals(11_000L, keys.last().timeMs)
        assertEquals(0.6f, keys.last().value, 1e-4f)
        assertTrue(keys.all { it.curve == Curve.SMOOTH })
        assertEquals(keys.map { it.timeMs }.sorted(), keys.map { it.timeMs })
    }

    @Test
    fun keyframesForEdgeCases() {
        // NONE / FULL are constant: no keyframes.
        assertTrue(FilterAnimationTemplates.keyframesFor(FilterAnimationTemplate.NONE, 0L, 5_000L, 1f).isEmpty())
        assertTrue(FilterAnimationTemplates.keyframesFor(FilterAnimationTemplate.FULL, 0L, 5_000L, 1f).isEmpty())
        // Degenerate range.
        assertTrue(FilterAnimationTemplates.keyframesFor(FilterAnimationTemplate.PULSE, 500L, 500L, 1f).isEmpty())
        // Zero base: all-zero absolute values.
        val zero = FilterAnimationTemplates.keyframesFor(FilterAnimationTemplate.RAMP_UP, 0L, 1_000L, 0f)
        assertTrue(zero.all { it.value == 0f })
        // Short clip: pulse points dedupe, stay in range.
        val short = FilterAnimationTemplates.keyframesFor(FilterAnimationTemplate.PULSE, 0L, 200L, 1f)
        assertEquals(short.map { it.timeMs }.distinct(), short.map { it.timeMs })
        assertTrue(short.all { it.timeMs in 0L..200L })
    }

    @Test
    fun effectiveGpuIntensityUsesRatio() {
        // No keyframes / constant template: GPU base unchanged.
        assertEquals(0.8f, FilterAnimationTemplates.effectiveGpuFilterIntensity(0.8f, 0.6f, 0.6f, false), 1e-4f)
        // Mid fade-in: absolute 0.3 of base 0.6 -> ratio 0.5.
        assertEquals(0.4f, FilterAnimationTemplates.effectiveGpuFilterIntensity(0.8f, 0.6f, 0.3f, true), 1e-4f)
        // Zero base falls back to the constant GPU intensity.
        assertEquals(0.8f, FilterAnimationTemplates.effectiveGpuFilterIntensity(0.8f, 0f, 0f, true), 1e-4f)
        // Overshoot clamps the ratio at 2x (and the result at 1).
        assertEquals(1f, FilterAnimationTemplates.effectiveGpuFilterIntensity(0.8f, 0.5f, 2f, true), 1e-4f)
    }

    @Test
    fun templateIdsRoundTrip() {
        for (template in FilterAnimationTemplate.entries) {
            assertEquals(template, FilterAnimationTemplate.byId(template.id))
        }
        assertEquals(null, FilterAnimationTemplate.byId("does_not_exist"))
        assertEquals(null, FilterAnimationTemplate.byId(null))
    }
}
