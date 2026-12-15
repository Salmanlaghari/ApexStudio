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
}
