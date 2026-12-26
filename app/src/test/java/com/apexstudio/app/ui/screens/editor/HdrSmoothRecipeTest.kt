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
        assertEquals(VideoAdjustments(), hdrSmoothReset(neutral, HdrSmoothManual.Neutral))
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
    fun `strength scales every recipe field proportionally`() {
        val quarter = hdrSmoothAdjustments(neutral, 0.25f)
        assertEquals(0.1375f, quarter.hdr, 0.001f)
        assertEquals(0.075f, quarter.brilliance, 0.001f)
        assertEquals(1.02f, quarter.contrast, 0.001f)
        assertEquals(1.045f, quarter.saturation, 0.001f)
        assertEquals(0.075f, quarter.vibrance, 0.001f)
        assertEquals(-0.0625f, quarter.highlights, 0.001f)
        assertEquals(0.05f, quarter.shadows, 0.001f)
        assertEquals(-0.02f, quarter.blacks, 0.001f)
        assertEquals(0.0125f, quarter.whites, 0.001f)
        assertEquals(0.075f, quarter.denoise, 0.001f)
        assertEquals(0.0375f, quarter.clarity, 0.001f)
        assertEquals(0.05f, quarter.sharpness, 0.001f)
        val s = hdrSmoothStrengthOf(quarter)
        assertTrue(s != null)
        assertEquals(0.25f, s!!, 0.001f)
    }

    @Test
    fun `manual light and colour fields stay live while look is on`() {
        val manual = VideoAdjustments(
            brightness = 0.25f,
            contrast = 1.35f,
            saturation = 0.75f,
            hdr = 0.15f,
            sharpness = 0.12f,
            temperature = 0.15f,
            tint = -0.1f,
            grain = 0.2f
        )
        val on = hdrSmoothAdjustments(manual, 0.5f)
        assertEquals(0.25f, on.brightness, 0.001f)
        assertEquals(0.15f, on.temperature, 0.001f)
        assertEquals(-0.1f, on.tint, 0.001f)
        assertEquals(0.2f, on.grain, 0.001f)
        assertEquals(0.5f, hdrSmoothStrengthOf(on)!!, 0.001f)
        // Recipe writes its contrast/saturation while ON.
        assertEquals(1.04f, on.contrast, 0.001f)
        assertEquals(1.09f, on.saturation, 0.001f)
        // Manual Light & Color edits turn the look OFF instead of snapping back.
        assertNull(hdrSmoothStrengthOf(on.copy(contrast = 1.3f)))
        assertNull(hdrSmoothStrengthOf(on.copy(saturation = 1.05f)))
        // Off keeps the manual light and colour adjustments, including the
        // manual contrast, saturation, hdr and sharpness captured before ON.
        val off = hdrSmoothReset(on, HdrSmoothManual.from(manual))
        assertEquals(0.25f, off.brightness, 0.001f)
        assertEquals(1.35f, off.contrast, 0.001f)
        assertEquals(0.75f, off.saturation, 0.001f)
        assertEquals(0.15f, off.hdr, 0.001f)
        assertEquals(0.12f, off.sharpness, 0.001f)
        assertEquals(0.15f, off.temperature, 0.001f)
        assertEquals(-0.1f, off.tint, 0.001f)
        assertEquals(0.2f, off.grain, 0.001f)
        assertNull(hdrSmoothStrengthOf(off))
    }

    @Test
    fun `off restores manual contrast and saturation without hdr effect`() {
        val manual = VideoAdjustments(contrast = 0.8f, saturation = 1.4f, hdr = 0.2f, sharpness = 0.15f)
        val on = hdrSmoothAdjustments(manual, 0.75f)
        assertEquals(1.06f, on.contrast, 0.001f)
        assertEquals(1.135f, on.saturation, 0.001f)
        val off = hdrSmoothReset(on, HdrSmoothManual.from(manual))
        assertEquals(0.8f, off.contrast, 0.001f)
        assertEquals(1.4f, off.saturation, 0.001f)
        assertEquals(0.2f, off.hdr, 0.001f)
        assertEquals(0.15f, off.sharpness, 0.001f)
        assertNull(hdrSmoothStrengthOf(off))
    }

    @Test
    fun `off via recipe edit keeps pre-on manual baseline`() {
        val manual = HdrSmoothManual(contrast = 1.35f, saturation = 0.75f, hdr = 0.15f, sharpness = 0.12f)
        val base = VideoAdjustments(contrast = 1.35f, saturation = 0.75f, hdr = 0.15f, sharpness = 0.12f)
        val on = hdrSmoothAdjustments(base, 0.5f)
        assertTrue(hdrSmoothStrengthOf(on) != null)
        val edited = on.copy(contrast = 1.3f)
        assertNull(hdrSmoothStrengthOf(edited))
        // ON->OFF transition must not store recipe values as manual.
        val kept = hdrSmoothManualBaseline(manual, on, isOn = false, wasOn = true, adjustments = edited)
        assertEquals(manual, kept)
        // Explicit manual edit while OFF updates only the edited field.
        val editedOff = edited.copy(contrast = 1.4f)
        val refreshed = hdrSmoothManualBaseline(kept, edited, isOn = false, wasOn = false, adjustments = editedOff)
        assertEquals(1.4f, refreshed.contrast, 0.001f)
        assertEquals(manual.saturation, refreshed.saturation, 0.001f)
        assertEquals(manual.hdr, refreshed.hdr, 0.001f)
        assertEquals(manual.sharpness, refreshed.sharpness, 0.001f)
    }

    @Test
    fun `slider to zero restores manual baseline not recipe values`() {
        val manual = HdrSmoothManual(1.35f, 0.75f, 0.2f, 0.15f)
        val base = VideoAdjustments(contrast = 1.35f, saturation = 0.75f, hdr = 0.2f, sharpness = 0.15f)
        val on = hdrSmoothAdjustments(base, 0.5f)
        assertTrue(hdrSmoothStrengthOf(on) != null)
        val off = hdrSmoothReset(on, manual)
        assertEquals(1.35f, off.contrast, 0.001f)
        assertEquals(0.75f, off.saturation, 0.001f)
        assertEquals(0.2f, off.hdr, 0.001f)
        assertEquals(0.15f, off.sharpness, 0.001f)
        assertNull(hdrSmoothStrengthOf(off))
        // Slider-to-zero OFF transition must not refresh the baseline.
        assertEquals(manual, hdrSmoothManualBaseline(manual, on, isOn = false, wasOn = true, adjustments = off))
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
