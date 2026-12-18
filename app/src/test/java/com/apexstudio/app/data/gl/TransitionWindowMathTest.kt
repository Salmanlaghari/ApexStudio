package com.apexstudio.app.data.gl

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Export black-screen regression (Prince, 15 Dec 2026): pehla
 * frame, phir fade-to-black aur poori video black. Transition
 * sirf apni window mein active ho; bahar frame untouched.
 */
class TransitionWindowMathTest {

    @Test
    fun activeOnlyInsideWindow() {
        val start = 0L
        val duration = 500_000L
        assertTrue(TransitionWindowMath.isActive(0L, start, duration))
        assertTrue(TransitionWindowMath.isActive(250_000L, start, duration))
        assertFalse(TransitionWindowMath.isActive(500_000L, start, duration))
        assertFalse(TransitionWindowMath.isActive(8_000_000L, start, duration))
        assertFalse(TransitionWindowMath.isActive(-1L, start, duration))
    }

    @Test
    fun outroWindowAtClipEnd() {
        // Template outro: window clip ke aakhir mein.
        val start = 4_500_000L
        val duration = 500_000L
        assertFalse(TransitionWindowMath.isActive(1_000_000L, start, duration))
        assertTrue(TransitionWindowMath.isActive(4_750_000L, start, duration))
        assertFalse(TransitionWindowMath.isActive(5_000_000L, start, duration))
    }

    @Test
    fun progressClampsAndZeroDurationInactive() {
        assertEquals(0f, TransitionWindowMath.progress(-5L, 0L, 500_000L), 0f)
        assertEquals(0.5f, TransitionWindowMath.progress(250_000L, 0L, 500_000L), 0.001f)
        assertEquals(1f, TransitionWindowMath.progress(9_000_000L, 0L, 500_000L), 0f)
        assertFalse(TransitionWindowMath.isActive(0L, 0L, 0L))
    }

    // Transition Fix pack contract (Prince, 18 Dec 2026).

    @Test
    fun resolveDurationHardCutBelowMinHandle() {
        // 100ms clip handle -> 50ms overlap < 80ms: hard cut, never black.
        assertEquals(0L, TransitionWindowMath.resolveDurationMs(1_000L, 300L, 100L))
        assertEquals(0L, TransitionWindowMath.resolveDurationMs(79L, 10_000L, 10_000L))
        assertEquals(0L, TransitionWindowMath.resolveDurationMs(0L, 10_000L, 10_000L))
        assertEquals(0L, TransitionWindowMath.resolveDurationMs(500L, 0L, 10_000L))
    }

    @Test
    fun resolveDurationClampsToHandlesAndMax() {
        assertEquals(150L, TransitionWindowMath.resolveDurationMs(500L, 300L, 1_000L))
        assertEquals(400L, TransitionWindowMath.resolveDurationMs(1_000L, 800L, 900L))
        assertEquals(3_000L, TransitionWindowMath.resolveDurationMs(5_000L, 10_000L, 10_000L))
        assertEquals(80L, TransitionWindowMath.resolveDurationMs(80L, 10_000L, 10_000L))
    }

    @Test
    fun solidKindOnlyFadeAndFlashDesigns() {
        assertEquals(
            TransitionWindowMath.SolidKind.BLACK,
            TransitionWindowMath.solidKind("fade_black")
        )
        assertEquals(
            TransitionWindowMath.SolidKind.BLACK,
            TransitionWindowMath.solidKind("dip_black")
        )
        assertEquals(
            TransitionWindowMath.SolidKind.BLACK,
            TransitionWindowMath.solidKind("glpro_fadecolor")
        )
        assertEquals(
            TransitionWindowMath.SolidKind.WHITE,
            TransitionWindowMath.solidKind("fade_white")
        )
        assertEquals(
            TransitionWindowMath.SolidKind.WHITE,
            TransitionWindowMath.solidKind("flash")
        )
        assertEquals(
            TransitionWindowMath.SolidKind.WHITE,
            TransitionWindowMath.solidKind("dip_white")
        )
        for (id in listOf("cross_dissolve", "wipe_left", "slide_left", "zoom_blur",
            "glpro_dissolve", "glpro_lk_wipe_000", "none")) {
            assertEquals(id, TransitionWindowMath.SolidKind.NONE,
                TransitionWindowMath.solidKind(id))
        }
    }

    @Test
    fun solidWeightTriangleAndZeroForNonSolid() {
        assertEquals(0f, TransitionWindowMath.solidWeight("fade_black", 0f), 0.001f)
        assertEquals(1f, TransitionWindowMath.solidWeight("fade_black", 0.5f), 0.001f)
        assertEquals(0f, TransitionWindowMath.solidWeight("fade_black", 1f), 0.001f)
        assertEquals(0.5f, TransitionWindowMath.solidWeight("flash", 0.25f), 0.001f)
        for (p in listOf(0f, 0.25f, 0.5f, 0.75f, 1f)) {
            assertEquals(0f, TransitionWindowMath.solidWeight("cross_dissolve", p), 0.001f)
        }
    }

    @Test
    fun intentionalSolidFrameOnlyMidpointOfSolidDesigns() {
        assertTrue(TransitionWindowMath.isIntentionalSolidFrame("fade_black", 0.5f))
        assertTrue(TransitionWindowMath.isIntentionalSolidFrame("glpro_fadecolor", 0.5f))
        assertFalse(TransitionWindowMath.isIntentionalSolidFrame("fade_black", 0.25f))
        assertFalse(TransitionWindowMath.isIntentionalSolidFrame("fade_black", 0.9f))
        assertFalse(TransitionWindowMath.isIntentionalSolidFrame("cross_dissolve", 0.5f))
    }

    @Test
    fun textureZeroIsNeverSampleable() {
        assertFalse(TransitionWindowMath.isSampleableTexture(0))
        assertTrue(TransitionWindowMath.isSampleableTexture(1))
    }
}
