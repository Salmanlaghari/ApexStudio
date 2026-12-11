package com.apexstudio.app.ui.screens.editor

import com.apexstudio.app.domain.model.VideoAdjustments
import org.junit.Assert.assertEquals
import org.junit.Test

class UltraSmoothHdrRecipeTest {

    @Test
    fun `full strength writes the exact recipe`() {
        val result = ultraSmoothHdrAdjustments(VideoAdjustments(), 1f)
        assertEquals(0.75f, result.hdr, 0.0001f)
        assertEquals(0.35f, result.brilliance, 0.0001f)
        assertEquals(0.4f, result.clarity, 0.0001f)
        assertEquals(0.35f, result.vibrance, 0.0001f)
        assertEquals(1.22f, result.saturation, 0.0001f)
        assertEquals(1.1f, result.contrast, 0.0001f)
        assertEquals(-0.2f, result.highlights, 0.0001f)
        assertEquals(0.15f, result.shadows, 0.0001f)
        assertEquals(0.3f, result.sharpness, 0.0001f)
    }

    @Test
    fun `half strength scales every field from neutral`() {
        val result = ultraSmoothHdrAdjustments(VideoAdjustments(), 0.5f)
        assertEquals(0.375f, result.hdr, 0.0001f)
        assertEquals(0.175f, result.brilliance, 0.0001f)
        assertEquals(0.2f, result.clarity, 0.0001f)
        assertEquals(0.175f, result.vibrance, 0.0001f)
        // Saturation/contrast interpolate from neutral 1f, not from 0.
        assertEquals(1.11f, result.saturation, 0.0001f)
        assertEquals(1.05f, result.contrast, 0.0001f)
        assertEquals(-0.1f, result.highlights, 0.0001f)
        assertEquals(0.075f, result.shadows, 0.0001f)
        assertEquals(0.15f, result.sharpness, 0.0001f)
    }

    @Test
    fun `zero strength and reset return recipe fields to neutral`() {
        val graded = ultraSmoothHdrAdjustments(VideoAdjustments(), 1f)
        assertEquals(VideoAdjustments(), ultraSmoothHdrAdjustments(graded, 0f))
        assertEquals(VideoAdjustments(), ultraSmoothHdrReset(graded))
    }

    @Test
    fun `unrelated adjustments are preserved and strength is clamped`() {
        val base = VideoAdjustments(brightness = 0.2f, denoise = 0.4f, temperature = -0.1f)
        val over = ultraSmoothHdrAdjustments(base, 2f)
        assertEquals(0.75f, over.hdr, 0.0001f)
        assertEquals(0.2f, over.brightness, 0.0001f)
        assertEquals(0.4f, over.denoise, 0.0001f)
        assertEquals(-0.1f, over.temperature, 0.0001f)
        assertEquals(0f, ultraSmoothHdrAdjustments(base, -1f).hdr, 0.0001f)
        assertEquals(0f, ultraSmoothHdrAdjustments(base, Float.NaN).hdr, 0.0001f)
        // Reset keeps the unrelated fields too.
        val reset = ultraSmoothHdrReset(over)
        assertEquals(0.2f, reset.brightness, 0.0001f)
        assertEquals(0.4f, reset.denoise, 0.0001f)
    }
}
