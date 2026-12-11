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

    // ---- PR-C: feather band ----

    @Test
    fun `default feather band is exactly the legacy band`() {
        val (low, high) = MattePostProcessor.featherBand(MattePostProcessor.DEFAULT_FEATHER_PX)
        assertEquals(MattePostProcessor.ALPHA_LOW, low)
        assertEquals(MattePostProcessor.ALPHA_HIGH, high)
    }

    @Test
    fun `near-default feather within tolerance still returns the exact legacy band`() {
        val (low, high) = MattePostProcessor.featherBand(5.9999995f)
        assertEquals(MattePostProcessor.ALPHA_LOW, low)
        assertEquals(MattePostProcessor.ALPHA_HIGH, high)
    }

    @Test
    fun `featherBand defends against negative and non-finite direct input`() {
        // Callers sanitize first, but a direct call must never produce
        // a degenerate band: negative clamps to the narrowest band,
        // NaN falls back to the default band.
        val (nLow, nHigh) = MattePostProcessor.featherBand(-3f)
        assertEquals(0.49f, nLow, 0.001f)
        assertEquals(0.51f, nHigh, 0.001f)
        val (dLow, dHigh) = MattePostProcessor.featherBand(Float.NaN)
        assertEquals(MattePostProcessor.ALPHA_LOW, dLow, 0.001f)
        assertEquals(MattePostProcessor.ALPHA_HIGH, dHigh, 0.001f)
    }

    @Test
    fun `zero feather narrows the band to a near-hard edge`() {
        val (low, high) = MattePostProcessor.featherBand(0f)
        assertEquals(0.49f, low, 0.001f)
        assertEquals(0.51f, high, 0.001f)
        assertEquals(0f, MattePostProcessor.alphaForConfidence(0.49f, low, high), 0.001f)
        assertEquals(0.5f, MattePostProcessor.alphaForConfidence(0.5f, low, high), 0.001f)
        assertEquals(1f, MattePostProcessor.alphaForConfidence(0.51f, low, high), 0.001f)
    }

    @Test
    fun `max feather widens the band but keeps the extremes`() {
        val (low, high) = MattePostProcessor.featherBand(MattePostProcessor.MAX_FEATHER_PX)
        assertEquals(0.02f, low, 0.001f)
        assertEquals(0.98f, high, 0.001f)
        assertEquals(0f, MattePostProcessor.alphaForConfidence(0f, low, high), 0.001f)
        assertEquals(0.5f, MattePostProcessor.alphaForConfidence(0.5f, low, high), 0.001f)
        assertEquals(1f, MattePostProcessor.alphaForConfidence(1f, low, high), 0.001f)
    }

    @Test
    fun `wider feather lowers alpha above the band centre and raises it below`() {
        val (dLow, dHigh) = MattePostProcessor.featherBand(MattePostProcessor.DEFAULT_FEATHER_PX)
        val (wLow, wHigh) = MattePostProcessor.featherBand(MattePostProcessor.MAX_FEATHER_PX)
        // Above the old high edge: default is fully opaque, wide feather is not.
        assertEquals(1f, MattePostProcessor.alphaForConfidence(0.8f, dLow, dHigh), 0.001f)
        assertTrue(MattePostProcessor.alphaForConfidence(0.8f, wLow, wHigh) < 1f)
        // Below the old low edge: narrow feather is fully transparent sooner.
        val (nLow, nHigh) = MattePostProcessor.featherBand(0f)
        assertEquals(0f, MattePostProcessor.alphaForConfidence(0.4f, nLow, nHigh), 0.001f)
        assertTrue(MattePostProcessor.alphaForConfidence(0.4f, dLow, dHigh) > 0f)
    }

    @Test
    fun `applyMatte with defaulted edge params matches the legacy call byte for byte`() {
        val pixels = intArrayOf(0xFFFF0000.toInt(), 0xFF00FF00.toInt(), 0xFF0000FF.toInt(), 0xFFFFFFFF.toInt())
        val confidence = floatArrayOf(1f, 0.5f, 0.5f, 0f)
        val legacy = MattePostProcessor.applyMatteToPixels(pixels, 4, 1, confidence, 4, 1)
        val defaulted = MattePostProcessor.applyMatteToPixels(
            pixels, 4, 1, confidence, 4, 1,
            featherPx = MattePostProcessor.DEFAULT_FEATHER_PX, spillSuppression = 0f
        )
        assertTrue(legacy.contentEquals(defaulted))
    }

    // ---- PR-C: spill suppression ----

    /** One-pixel frame whose matte alpha is driven by [confidence] (1x1 mask). */
    private fun singlePixel(pixel: Int, confidence: Float, spill: Float): Int =
        MattePostProcessor.applyMatteToPixels(
            intArrayOf(pixel), 1, 1, floatArrayOf(confidence), 1, 1,
            spillSuppression = spill
        )[0]

    @Test
    fun `spill pulls a mid-alpha red pixel toward its luminance by the expected amount`() {
        // Confidence 0.5 -> alpha 0.5 at the default band, edgeFactor 1,
        // s = 0.85, luma(255,0,0) = 54.2 -> (84, 46, 46).
        val out = singlePixel(0xFFFF0000.toInt(), confidence = 0.5f, spill = 1f)
        assertEquals(127, (out ushr 24) and 0xFF)
        assertEquals(84, (out ushr 16) and 0xFF)
        assertEquals(46, (out ushr 8) and 0xFF)
        assertEquals(46, out and 0xFF)
    }

    @Test
    fun `spill leaves opaque and transparent pixels untouched`() {
        val red = 0xFFFF0000.toInt()
        assertEquals(0xFF0000, singlePixel(red, confidence = 1f, spill = 1f) and 0x00FFFFFF)
        assertEquals(0xFF0000, singlePixel(red, confidence = 0f, spill = 1f) and 0x00FFFFFF)
    }

    @Test
    fun `zero spill is the identity on edge pixels`() {
        val red = 0xFFFF0000.toInt()
        assertEquals(0xFF0000, singlePixel(red, confidence = 0.5f, spill = 0f) and 0x00FFFFFF)
    }

    @Test
    fun `spill effect peaks at alpha one half`() {
        val red = 0xFFFF0000.toInt()
        val atHalf = 255 - ((singlePixel(red, confidence = 0.5f, spill = 1f) ushr 16) and 0xFF)
        val nearEdge = 255 - ((singlePixel(red, confidence = 0.41f, spill = 1f) ushr 16) and 0xFF)
        assertTrue("delta at alpha 0.5 ($atHalf) should exceed delta at alpha ~0.1 ($nearEdge)", atHalf > nearEdge)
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

    @Test
    fun `applyMatte matches per-pixel bilinear reference exactly`() {
        // Guards the hoisted column-mapping optimisation: output must
        // stay bit-identical to sampling sampleBilinear per pixel,
        // including feather and spill paths, at a non-integer
        // mask-to-frame scale.
        val width = 37
        val height = 23
        val maskWidth = 16
        val maskHeight = 16
        val confidence = FloatArray(maskWidth * maskHeight) { i ->
            ((i * 37) % 101) / 100f
        }
        val pixels = IntArray(width * height) { i ->
            val r = (i * 13) % 256
            val g = (i * 29) % 256
            val b = (i * 53) % 256
            (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        }
        for ((feather, spill) in listOf(6f to 0f, 12f to 0.7f, 0f to 1f)) {
            val out = MattePostProcessor.applyMatteToPixels(
                pixels, width, height, confidence, maskWidth, maskHeight,
                featherPx = feather, spillSuppression = spill
            )
            val (low, high) = MattePostProcessor.featherBand(feather)
            for (y in 0 until height) {
                for (x in 0 until width) {
                    val alpha = MattePostProcessor.alphaForConfidence(
                        MattePostProcessor.sampleBilinear(
                            confidence, maskWidth, maskHeight,
                            (x + 0.5f) / width, (y + 0.5f) / height
                        ),
                        low, high
                    )
                    val expectedAlpha = (alpha * 255f).toInt().coerceIn(0, 255)
                    assertEquals(
                        "alpha at $x,$y feather=$feather spill=$spill",
                        expectedAlpha, (out[y * width + x] ushr 24) and 0xFF
                    )
                    if (spill == 0f) {
                        assertEquals(
                            pixels[y * width + x] and 0x00FFFFFF,
                            out[y * width + x] and 0x00FFFFFF
                        )
                    }
                }
            }
        }
    }
}

/** Small indirection so the reset assertions read plainly. */
private object MatPostProcessorResetHelper {
    fun reset(previous: Long?, current: Long): Boolean =
        MattePostProcessor.shouldResetTemporal(previous, current)
}
