package com.apexstudio.app.data.segmentation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit tests for the pure matte math (Workstream E, PR-A).
 * No Android dependencies — arrays in, arrays out.
 */
class MattePostProcessorTest {

    @Test
    fun `alpha is 0 at and below the low edge and 1 at and above the high edge`() {
        assertEquals(0f, MattePostProcessor.alphaForConfidence(0f), 0.001f)
        assertEquals(0f, MattePostProcessor.alphaForConfidence(MattePostProcessor.ALPHA_LOW), 0.001f)
        assertEquals(1f, MattePostProcessor.alphaForConfidence(MattePostProcessor.ALPHA_HIGH), 0.001f)
        assertEquals(1f, MattePostProcessor.alphaForConfidence(1f), 0.001f)
    }

    @Test
    fun `alpha is one half at the band midpoint`() {
        val mid = (MattePostProcessor.ALPHA_LOW + MattePostProcessor.ALPHA_HIGH) / 2f
        assertEquals(0.5f, MattePostProcessor.alphaForConfidence(mid), 0.001f)
    }

    @Test
    fun `alpha clamps out-of-range confidence`() {
        assertEquals(0f, MattePostProcessor.alphaForConfidence(-1f), 0.001f)
        assertEquals(1f, MattePostProcessor.alphaForConfidence(2f), 0.001f)
    }

    @Test
    fun `EMA blends previous and current by K`() {
        val previous = floatArrayOf(0f, 1f)
        val current = floatArrayOf(1f, 1f)
        val out = MattePostProcessor.smoothTemporal(previous, current, k = 0.5f)
        assertEquals(0.5f, out[0], 0.001f)
        assertEquals(1f, out[1], 0.001f)
        // Inputs are never mutated.
        assertEquals(0f, previous[0], 0.001f)
    }

    @Test
    fun `EMA passes current through when there is no usable previous`() {
        val current = floatArrayOf(0.25f, 0.75f)
        val fromNull = MattePostProcessor.smoothTemporal(null, current)
        val fromWrongSize = MattePostProcessor.smoothTemporal(floatArrayOf(0f), current)
        assertTrue(current.contentEquals(fromNull))
        assertTrue(current.contentEquals(fromWrongSize))
        // Results are copies, not the caller's array.
        assertFalse(current === fromNull)
    }

    @Test
    fun `temporal reset fires on first frame, seeks, and backwards jumps`() {
        assertTrue(MatPostProcessorResetHelper.reset(null, 1000L))
        assertFalse(MatPostProcessorResetHelper.reset(1000L, 1000L + MattePostProcessor.TEMPORAL_RESET_GAP_MS))
        assertTrue(MatPostProcessorResetHelper.reset(1000L, 1000L + MattePostProcessor.TEMPORAL_RESET_GAP_MS + 1))
        assertTrue(MatPostProcessorResetHelper.reset(2000L, 1000L))
    }

    @Test
    fun `bilinear sample returns corners and centre of a 2x2 mask`() {
        val mask = floatArrayOf(0f, 1f, 1f, 0f) // row-major 2x2
        assertEquals(0f, MattePostProcessor.sampleBilinear(mask, 2, 2, 0f, 0f), 0.001f)
        assertEquals(1f, MattePostProcessor.sampleBilinear(mask, 2, 2, 1f, 0f), 0.001f)
        assertEquals(1f, MattePostProcessor.sampleBilinear(mask, 2, 2, 0f, 1f), 0.001f)
        assertEquals(0f, MattePostProcessor.sampleBilinear(mask, 2, 2, 1f, 1f), 0.001f)
        assertEquals(0.5f, MattePostProcessor.sampleBilinear(mask, 2, 2, 0.5f, 0.5f), 0.001f)
    }

    @Test
    fun `applyMatte writes matte alpha and keeps RGB`() {
        // 2x1 frame: left pixel person (mask 1), right pixel background (mask 0).
        val red = 0xFFFF0000.toInt()
        val green = 0xFF00FF00.toInt()
        val out = MattePostProcessor.applyMatteToPixels(
            argbPixels = intArrayOf(red, green),
            width = 2, height = 1,
            confidence = floatArrayOf(1f, 0f),
            maskWidth = 2, maskHeight = 1
        )
        assertEquals(0xFF, (out[0] ushr 24) and 0xFF)
        assertEquals(0xFF0000, out[0] and 0x00FFFFFF)
        assertEquals(0x00, (out[1] ushr 24) and 0xFF)
        assertEquals(0x00FF00, out[1] and 0x00FFFFFF)
    }
}

/** Small indirection so the reset assertions read plainly. */
private object MatPostProcessorResetHelper {
    fun reset(previous: Long?, current: Long): Boolean =
        MattePostProcessor.shouldResetTemporal(previous, current)
}
