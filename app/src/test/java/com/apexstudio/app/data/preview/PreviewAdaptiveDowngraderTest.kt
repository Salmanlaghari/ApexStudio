package com.apexstudio.app.data.preview

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PreviewAdaptiveDowngraderTest {

    private var now = 0L
    private fun downgrader() = PreviewAdaptiveDowngrader { now }

    @Test
    fun `three drops in the window do not downgrade`() {
        val d = downgrader()
        assertFalse(d.onDroppedFrames(3, PreviewTier.TIER_720.ordinal))
        assertEquals(0, d.downgradeSteps)
    }

    @Test
    fun `more than three drops in two seconds step down once`() {
        val d = downgrader()
        assertFalse(d.onDroppedFrames(2, PreviewTier.TIER_720.ordinal))
        now = 1_000L
        assertTrue(d.onDroppedFrames(2, PreviewTier.TIER_720.ordinal))
        assertEquals(1, d.downgradeSteps)
    }

    @Test
    fun `drops spread over more than two seconds never accumulate`() {
        val d = downgrader()
        repeat(6) {
            assertFalse(d.onDroppedFrames(1, PreviewTier.TIER_720.ordinal))
            now += 1_500L
        }
        assertEquals(0, d.downgradeSteps)
    }

    @Test
    fun `hold blocks a second step for ten seconds`() {
        val d = downgrader()
        assertTrue(d.onDroppedFrames(4, PreviewTier.TIER_720.ordinal))
        now = 9_999L
        assertFalse(d.onDroppedFrames(10, PreviewTier.TIER_540.ordinal))
        assertEquals(1, d.downgradeSteps)
        now = 10_000L
        assertTrue(d.onDroppedFrames(4, PreviewTier.TIER_540.ordinal))
        assertEquals(2, d.downgradeSteps)
    }

    @Test
    fun `no step is taken at the floor tier`() {
        val d = downgrader()
        assertFalse(d.onDroppedFrames(10, PreviewTier.TIER_360.ordinal))
        assertEquals(0, d.downgradeSteps)
    }

    @Test
    fun `reset clears steps and the window`() {
        val d = downgrader()
        assertTrue(d.onDroppedFrames(4, PreviewTier.TIER_720.ordinal))
        d.reset()
        assertEquals(0, d.downgradeSteps)
        // Window cleared too: a single small delta must not re-trigger.
        assertFalse(d.onDroppedFrames(1, PreviewTier.TIER_720.ordinal))
    }

    @Test
    fun `zero or negative deltas are ignored`() {
        val d = downgrader()
        assertFalse(d.onDroppedFrames(0, PreviewTier.TIER_720.ordinal))
        assertFalse(d.onDroppedFrames(-2, PreviewTier.TIER_720.ordinal))
    }
}
