package com.apexstudio.app.presentation.viewmodel

import com.apexstudio.app.domain.model.MaskShape
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OverlayGradeControllerTest {

    @Test
    fun `scan mask is an enabled full-opacity LINEAR wipe`() {
        val mask = buildBeforeAfterScanMask(5000L)

        assertEquals(MaskShape.LINEAR, mask.shape)
        assertTrue(mask.enabled)
        assertFalse(mask.invert)
        assertEquals(1f, mask.opacity, 0f)
        assertEquals(0.5f, mask.centerY, 0f)
        assertEquals(1f, mask.sizeY, 0f)
        assertEquals(0.25f, mask.feather, 0f)
        assertEquals("before_after_scan", mask.presetId)
    }

    @Test
    fun `scan mask keyframes start at zero and sweep left to right`() {
        val mask = buildBeforeAfterScanMask(2000L)
        assertEquals(2, mask.maskKeyframes.size)

        val first = mask.maskKeyframes[0]
        val last = mask.maskKeyframes[1]

        assertEquals(0L, first.timeMs)
        assertEquals(0f, first.centerX, 0f)
        assertEquals(1f, first.sizeX, 0f)
        assertEquals(0.25f, first.feather, 0f)

        assertEquals(2000L, last.timeMs)
        assertEquals(1f, last.centerX, 0f)
        assertEquals(0.6f, last.sizeX, 0f)
        assertEquals(0f, last.feather, 0f)

        assertTrue(first.timeMs < last.timeMs)
        assertTrue(first.centerX < last.centerX)
        assertTrue(first.sizeX > last.sizeX)
        assertTrue(first.feather > last.feather)
    }

    @Test
    fun `sweep duration is capped at 3000ms`() {
        val mask = buildBeforeAfterScanMask(10_000L)

        assertEquals(3000L, mask.maskKeyframes.last().timeMs)
        assertEquals(0L, mask.maskKeyframes.first().timeMs)
    }

    @Test
    fun `sweep duration has a 500ms floor`() {
        assertEquals(500L, buildBeforeAfterScanMask(0L).maskKeyframes.last().timeMs)
        assertEquals(500L, buildBeforeAfterScanMask(120L).maskKeyframes.last().timeMs)
        assertEquals(500L, buildBeforeAfterScanMask(-400L).maskKeyframes.last().timeMs)
    }

    @Test
    fun `sweep duration passes through between floor and cap`() {
        assertEquals(1500L, buildBeforeAfterScanMask(1500L).maskKeyframes.last().timeMs)
        assertEquals(500L, buildBeforeAfterScanMask(500L).maskKeyframes.last().timeMs)
        assertEquals(3000L, buildBeforeAfterScanMask(3000L).maskKeyframes.last().timeMs)
    }
}
