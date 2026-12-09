package com.apexstudio.app.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** T2a (TR-4): trim readout formatting + bubble viewport anchoring. */
class TimelineTrimReadoutTest {

    @Test
    fun durationFormatsSecondsWithOneDecimal() {
        assertEquals("0.0s", formatTrimDuration(0L))
        assertEquals("3.5s", formatTrimDuration(3_500L))
        assertEquals("3.5s", formatTrimDuration(3_549L))
        assertEquals("3.6s", formatTrimDuration(3_550L))
        assertEquals("12.0s", formatTrimDuration(12_000L))
        assertEquals("0.1s", formatTrimDuration(100L))
    }

    @Test
    fun durationClampsNegativeToZero() {
        assertEquals("0.0s", formatTrimDuration(-500L))
    }

    @Test
    fun deltaFormatsSigned() {
        assertEquals("+0.5s", formatTrimDelta(500L))
        assertEquals("-0.5s", formatTrimDelta(-500L))
        assertEquals("0.0s", formatTrimDelta(0L))
        assertEquals("+3.5s", formatTrimDelta(3_500L))
    }

    @Test
    fun startEdgeBubbleAnchorsLeftOnlyInRightHalfOfWindow() {
        val window = 100 to 500 // centre = 300
        assertFalse(trimBubbleAnchorLeft(100f, window, isStartEdge = true))
        assertFalse(trimBubbleAnchorLeft(299f, window, isStartEdge = true))
        assertTrue(trimBubbleAnchorLeft(301f, window, isStartEdge = true))
        assertTrue(trimBubbleAnchorLeft(500f, window, isStartEdge = true))
    }

    @Test
    fun endEdgeBubbleAlwaysAnchorsLeft() {
        assertTrue(trimBubbleAnchorLeft(100f, 100 to 500, isStartEdge = false))
        assertTrue(trimBubbleAnchorLeft(1_000f, 0 to 0, isStartEdge = false))
    }

    @Test
    fun startEdgeBubbleFallsBackToInwardForUnknownWindow() {
        assertFalse(trimBubbleAnchorLeft(1_000f, 0 to 0, isStartEdge = true))
        assertFalse(trimBubbleAnchorLeft(1_000f, 500 to 100, isStartEdge = true))
    }
}
