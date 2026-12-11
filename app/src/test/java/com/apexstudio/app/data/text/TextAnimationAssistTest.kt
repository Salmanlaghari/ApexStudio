package com.apexstudio.app.data.text

import com.apexstudio.app.domain.model.TextOverlay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Animation Assist + live-preview sampling: fixed rules only, and
 * the preview overlay must sample through [TextAnimEngine] exactly
 * like the export bake would sample the applied overlay.
 */
class TextAnimationAssistTest {

    private fun overlay(
        text: String = "Hello title",
        presetId: String? = null,
        startMs: Long = 0L,
        endMs: Long = 5_000L
    ) = TextOverlay(
        id = "t1", text = text, presetId = presetId,
        startMs = startMs, endMs = endMs
    )

    @Test
    fun `fitToSegment scales in plus out into 70 percent of segment`() {
        val candidate = TextAnimationAssist.Candidate("FADE_IN", "FADE_OUT", 2_000L, 2_000L)
        val fitted = TextAnimationAssist.fitToSegment(candidate, segmentMs = 2_000L)
        assertTrue(fitted.introDurationMs + fitted.outroDurationMs <= 1_400L + 2L)
        assertTrue(fitted.introDurationMs >= TextAnimationAssist.MIN_INTRO_MS)
        assertEquals("FADE_IN", fitted.introType)
    }

    @Test
    fun `fitToSegment leaves fitting candidate and NONE sides alone`() {
        val candidate = TextAnimationAssist.Candidate("SLIDE_UP", "NONE", 800L, 600L)
        assertEquals(candidate, TextAnimationAssist.fitToSegment(candidate, 5_000L))
        val longNone = TextAnimationAssist.Candidate("NONE", "FADE_OUT", 2_500L, 2_500L)
        val fitted = TextAnimationAssist.fitToSegment(longNone, 2_000L)
        assertEquals(2_500L, fitted.introDurationMs)
        assertTrue(fitted.outroDurationMs <= 1_400L)
    }

    @Test
    fun `suggest is deterministic and category aware`() {
        val neon = overlay(presetId = "style_neon_glow")
        val a = TextAnimationAssist.suggest(neon, 4_000L)
        val b = TextAnimationAssist.suggest(neon, 4_000L)
        assertEquals(a, b)
        assertEquals("POP_SPRING", a.candidate.introType)

        val caption = overlay(presetId = "caption_auto")
        assertEquals("FADE_IN", TextAnimationAssist.suggest(caption, 4_000L).candidate.introType)

        val shortSegment = TextAnimationAssist.suggest(overlay(), 1_000L)
        assertEquals("FADE_IN", shortSegment.candidate.introType)
        assertTrue(
            shortSegment.candidate.introDurationMs +
                shortSegment.candidate.outroDurationMs <= 700L + 2L
        )
    }

    @Test
    fun `loop period keeps historical default at 800ms duration`() {
        assertEquals(
            1_200L,
            TextAnimationAssist.loopPeriodMs(
                TextAnimationAssist.Candidate("PULSE", "NONE", 800L, 0L)
            )
        )
        assertEquals(
            900L,
            TextAnimationAssist.loopPeriodMs(
                TextAnimationAssist.Candidate("BOUNCE", "NONE", 800L, 0L)
            )
        )
        // Slider now controls loop speed in the shared engine.
        val slow = overlay().copy(animationType = "PULSE", animationDurationMs = 1_600L)
        val fast = overlay().copy(animationType = "PULSE", animationDurationMs = 400L)
        assertTrue(
            TextAnimEngine.compute(slow, 600L).scaleX !=
                TextAnimEngine.compute(fast, 600L).scaleX
        )
    }

    @Test
    fun `preview overlay samples like applied overlay at same phase`() {
        val base = overlay(startMs = 10_000L, endMs = 15_000L)
        val candidate = TextAnimationAssist.Candidate("SLIDE_UP", "FADE_OUT", 800L, 600L)
        val anchor = 42_000L
        // Reference: candidate applied to a plain 0-based window whose
        // outro ends where the preview cycle's outro ends.
        val cycle = TextAnimationAssist.cycleMs(candidate)
        val reference = TextAnimationAssist.appliedTo(base, candidate).copy(
            startMs = 0L,
            endMs = cycle,
            animationWindowStartMs = 0L,
            animationWindowEndMs = cycle - TextAnimationAssist.GAP_MS
        )
        for (phase in listOf(0L, 200L, 800L, 1_200L, cycle - TextAnimationAssist.GAP_MS - 300L)) {
            val preview = TextAnimationAssist.previewOverlayAt(base, candidate, phase, anchor)
            assertTrue(preview.isActiveAt(anchor))
            assertEquals(
                TextAnimEngine.compute(reference, phase),
                TextAnimEngine.compute(preview, anchor)
            )
            // Export sampling of the same preview copy agrees too.
            assertEquals(
                TextAnimEngine.compute(reference, phase, forExport = true),
                TextAnimEngine.compute(preview, anchor, forExport = true)
            )
        }
        // The saved overlay is untouched by previewing.
        assertEquals("NONE", base.animationType)
        assertEquals(10_000L, base.startMs)
    }

    @Test
    fun `fitToSegment drops to minimums on segments too short to fit`() {
        val candidate = TextAnimationAssist.Candidate("FADE_IN", "FADE_OUT", 800L, 600L)
        val fitted = TextAnimationAssist.fitToSegment(candidate, segmentMs = 300L)
        assertEquals(TextAnimationAssist.MIN_INTRO_MS, fitted.introDurationMs)
        assertEquals(TextAnimationAssist.MIN_OUTRO_MS, fitted.outroDurationMs)
    }

    @Test
    fun `fitToSegment never rescales a loop period`() {
        // Loop intro has no span; only the outro counts. A long
        // outro on a short segment shrinks, period stays put.
        val candidate = TextAnimationAssist.Candidate("PULSE", "FADE_OUT", 2_500L, 2_000L)
        val fitted = TextAnimationAssist.fitToSegment(candidate, segmentMs = 2_000L)
        assertEquals(2_500L, fitted.introDurationMs)
        assertTrue(fitted.outroDurationMs <= 1_400L)
    }

    @Test
    fun `preview with no outro samples exactly what apply writes`() {
        val base = overlay()
        val candidate = TextAnimationAssist.Candidate("FADE_IN", "NONE", 800L, 600L)
        val cycle = TextAnimationAssist.cycleMs(candidate)
        val anchor = 9_000L
        // No synthesized outro: mid-gap the text rests at full
        // alpha, exactly as the applied overlay would render.
        val gapPhase = cycle - TextAnimationAssist.GAP_MS / 2L
        val preview = TextAnimationAssist.previewOverlayAt(base, candidate, gapPhase, anchor)
        assertEquals("NONE", preview.outroAnimationType)
        assertEquals(1f, TextAnimEngine.compute(preview, anchor).alpha, 0.001f)
    }

    @Test
    fun `fitToSegment total never exceeds budget when one side clamps`() {
        // Kilo case: segment 600 (budget 420), intro 2500, outro 150.
        val candidate = TextAnimationAssist.Candidate("FADE_IN", "FADE_OUT", 2_500L, 150L)
        val fitted = TextAnimationAssist.fitToSegment(candidate, segmentMs = 600L)
        assertTrue(fitted.introDurationMs + fitted.outroDurationMs <= 420L)
        assertTrue(fitted.introDurationMs >= TextAnimationAssist.MIN_INTRO_MS)
        assertTrue(fitted.outroDurationMs >= TextAnimationAssist.MIN_OUTRO_MS)
    }

    @Test
    fun `loop preview samples like applied loop at same phase`() {
        val base = overlay()
        val candidate = TextAnimationAssist.Candidate("PULSE", "FADE_OUT", 800L, 600L)
        val cycle = TextAnimationAssist.cycleMs(candidate)
        assertTrue(cycle >= 2_400L) // at least two 1200ms pulse periods + hold/outro/gap
        val reference = TextAnimationAssist.appliedTo(base, candidate).copy(
            startMs = 0L, endMs = cycle,
            animationWindowStartMs = 0L,
            animationWindowEndMs = cycle - TextAnimationAssist.GAP_MS
        )
        for (phase in listOf(0L, 300L, 900L, 1_800L, cycle - TextAnimationAssist.GAP_MS - 300L)) {
            val preview = TextAnimationAssist.previewOverlayAt(base, candidate, phase, 9_000L)
            assertEquals(
                TextAnimEngine.compute(reference, phase),
                TextAnimEngine.compute(preview, 9_000L)
            )
        }
    }
}
