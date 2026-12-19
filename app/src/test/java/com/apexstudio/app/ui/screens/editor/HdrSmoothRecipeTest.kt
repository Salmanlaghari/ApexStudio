package com.apexstudio.app.ui.screens.editor

import com.apexstudio.app.domain.model.VideoAdjustments
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HdrSmoothRecipeTest {

    private val neutral = VideoAdjustments()

    private fun fullRecipe() = VideoAdjustments(
        hdr = 0.55f,
        brilliance = 0.30f,
        contrast = 1.08f,
        saturation = 1.18f,
        vibrance = 0.30f,
        highlights = -0.25f,
        shadows = 0.20f,
        blacks = -0.08f,
        whites = 0.05f,
        denoise = 0.30f,
        clarity = 0.15f,
        sharpness = 0.20f
    )

    @Test
    fun `full strength exact`() {
        val result = hdrSmoothAdjustments(neutral, 1f)
        val expected = fullRecipe()
        // Per-field delta: 1f + 0.18f is not bit-equal to the 1.18f
        // literal, so whole-object equality would be wrong here.
        assertEquals(expected.hdr, result.hdr, 0.001f)
        assertEquals(expected.brilliance, result.brilliance, 0.001f)
        assertEquals(expected.contrast, result.contrast, 0.001f)
        assertEquals(expected.saturation, result.saturation, 0.001f)
        assertEquals(expected.vibrance, result.vibrance, 0.001f)
        assertEquals(expected.highlights, result.highlights, 0.001f)
        assertEquals(expected.shadows, result.shadows, 0.001f)
        assertEquals(expected.blacks, result.blacks, 0.001f)
        assertEquals(expected.whites, result.whites, 0.001f)
        assertEquals(expected.denoise, result.denoise, 0.001f)
        assertEquals(expected.clarity, result.clarity, 0.001f)
        assertEquals(expected.sharpness, result.sharpness, 0.001f)
    }

    @Test
    fun `half strength scales from neutral`() {
        val result = hdrSmoothAdjustments(neutral, 0.5f)
        assertEquals(1.09f, result.saturation, 0.001f)
        assertEquals(1.04f, result.contrast, 0.001f)
        assertEquals(0.275f, result.hdr, 0.001f)
        assertEquals(0.15f, result.denoise, 0.001f)
    }

    @Test
    fun `zero plus reset neutral equals VideoAdjustments`() {
        assertEquals(VideoAdjustments(), hdrSmoothAdjustments(neutral, 0f))
        assertEquals(VideoAdjustments(), hdrSmoothReset(neutral))
    }

    @Test
    fun `unrelated preserved`() {
        val base = VideoAdjustments(
            brightness = 0.2f,
            temperature = -0.1f,
            tint = 0.05f,
            grain = 0.1f
        )
        val result = hdrSmoothAdjustments(base, 1f)
        assertEquals(0.2f, result.brightness, 0.001f)
        assertEquals(-0.1f, result.temperature, 0.001f)
        assertEquals(0.05f, result.tint, 0.001f)
        assertEquals(0.1f, result.grain, 0.001f)
    }

    @Test
    fun `clamp 2f and -1f and NaN to zero`() {
        assertEquals(0.55f, hdrSmoothAdjustments(neutral, 2f).hdr, 0.001f)
        assertEquals(VideoAdjustments(), hdrSmoothAdjustments(neutral, -1f))
        assertEquals(VideoAdjustments(), hdrSmoothAdjustments(neutral, Float.NaN))
    }

    @Test
    fun `strength of round trip neutral tampered`() {
        val applied = hdrSmoothAdjustments(neutral, 0.6f)
        val s = hdrSmoothStrengthOf(applied)
        assertTrue(s != null)
        assertEquals(0.6f, s!!, 0.001f)
        assertNull(hdrSmoothStrengthOf(neutral))
        assertNull(hdrSmoothStrengthOf(applied.copy(vibrance = 0.99f)))
    }

    @Test
    fun `strengthOf round trip keeps unrelated fields`() {
        val base = VideoAdjustments(brightness = 0.2f, temperature = -0.1f)
        val s = hdrSmoothStrengthOf(hdrSmoothAdjustments(base, 0.6f))
        assertTrue(s != null)
        assertEquals(0.6f, s!!, 0.001f)
    }

    @Test
    fun `low strength threshold pinned`() {
        // ~2% se neeche look effectively off hai: strengthOf null.
        assertNull(hdrSmoothStrengthOf(hdrSmoothAdjustments(neutral, 0.005f)))
        val s = hdrSmoothStrengthOf(hdrSmoothAdjustments(neutral, 0.05f))
        assertTrue(s != null)
        assertEquals(0.05f, s!!, 0.001f)
    }
}
