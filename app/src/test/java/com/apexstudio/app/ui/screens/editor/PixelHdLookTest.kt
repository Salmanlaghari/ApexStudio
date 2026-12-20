package com.apexstudio.app.ui.screens.editor

import com.apexstudio.app.domain.model.ExportSettings
import com.apexstudio.app.domain.model.VideoAdjustments
import com.apexstudio.app.ui.screens.export.isTikTokExportPreset
import com.apexstudio.app.ui.screens.export.tiktokExportPreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PixelHdLookTest {

    private val neutral = VideoAdjustments()

    private fun fullRecipe() = VideoAdjustments(
        hdr = 0.35f,
        brilliance = 0.22f,
        contrast = 1.05f,
        saturation = 1.10f,
        vibrance = 0.22f,
        highlights = -0.18f,
        shadows = 0.12f,
        blacks = -0.05f,
        whites = 0.04f,
        denoise = 0.18f,
        clarity = 0.28f,
        sharpness = 0.35f
    )

    @Test
    fun `full strength exact`() {
        val result = pixelHdAdjustments(neutral, 1f)
        val expected = fullRecipe()
        // Per-field delta: 1f + 0.05f / 1f + 0.10f are not bit-equal to the
        // literals, so whole-object equality would be wrong here.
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
        val result = pixelHdAdjustments(neutral, 0.5f)
        assertEquals(1.05f, result.saturation, 0.001f)
        assertEquals(1.025f, result.contrast, 0.001f)
        assertEquals(0.175f, result.hdr, 0.001f)
        assertEquals(0.09f, result.denoise, 0.001f)
        assertEquals(-0.09f, result.highlights, 0.001f)
    }

    @Test
    fun `zero plus reset neutral equals VideoAdjustments`() {
        assertEquals(VideoAdjustments(), pixelHdAdjustments(neutral, 0f))
        assertEquals(VideoAdjustments(), pixelHdReset(neutral))
    }

    @Test
    fun `unrelated preserved`() {
        val base = VideoAdjustments(
            brightness = 0.2f,
            temperature = -0.1f,
            tint = 0.05f,
            grain = 0.1f
        )
        val result = pixelHdAdjustments(base, 1f)
        assertEquals(0.2f, result.brightness, 0.001f)
        assertEquals(-0.1f, result.temperature, 0.001f)
        assertEquals(0.05f, result.tint, 0.001f)
        assertEquals(0.1f, result.grain, 0.001f)
    }

    @Test
    fun `clamp 2f and -1f and NaN to zero`() {
        assertEquals(0.35f, pixelHdAdjustments(neutral, 2f).hdr, 0.001f)
        assertEquals(VideoAdjustments(), pixelHdAdjustments(neutral, -1f))
        assertEquals(VideoAdjustments(), pixelHdAdjustments(neutral, Float.NaN))
    }

    @Test
    fun `strength of round trip neutral tampered`() {
        val applied = pixelHdAdjustments(neutral, 0.6f)
        val s = pixelHdStrengthOf(applied)
        assertTrue(s != null)
        assertEquals(0.6f, s!!, 0.001f)
        assertNull(pixelHdStrengthOf(neutral))
        assertNull(pixelHdStrengthOf(applied.copy(vibrance = 0.99f)))
    }

    @Test
    fun `strengthOf round trip keeps unrelated fields`() {
        val base = VideoAdjustments(brightness = 0.2f, temperature = -0.1f)
        val s = pixelHdStrengthOf(pixelHdAdjustments(base, 0.6f))
        assertTrue(s != null)
        assertEquals(0.6f, s!!, 0.001f)
    }

    @Test
    fun `low strength threshold pinned`() {
        // ~2% se neeche look effectively off hai: strengthOf null.
        assertNull(pixelHdStrengthOf(pixelHdAdjustments(neutral, 0.005f)))
        val s = pixelHdStrengthOf(pixelHdAdjustments(neutral, 0.05f))
        assertTrue(s != null)
        assertEquals(0.05f, s!!, 0.001f)

        val low = pixelHdStrengthOf(pixelHdAdjustments(neutral, 0.02f))
        assertTrue(low != null)
        assertEquals(0.02f, low!!, 0.001f)
    }

    @Test
    fun `pixel hd and hdr smooth are distinct looks`() {
        val hd = pixelHdAdjustments(neutral, 1f)
        val smooth = hdrSmoothAdjustments(neutral, 1f)

        assertEquals(0.35f, hd.hdr, 0.001f)
        assertEquals(0.55f, smooth.hdr, 0.001f)

        assertNull(hdrSmoothStrengthOf(hd))
        assertNull(pixelHdStrengthOf(smooth))
        assertNull(hdrSmoothStrengthOf(pixelHdAdjustments(neutral, 0.5f)))
        assertNull(pixelHdStrengthOf(hdrSmoothAdjustments(neutral, 0.5f)))
    }

    @Test
    fun `tiktok preset sets resolution aspect bitrate and preserves frameRate`() {
        val base = ExportSettings().copy(frameRate = 60)
        val preset = tiktokExportPreset(base)

        assertEquals("1080P", preset.resolution)
        assertEquals("9:16", preset.aspectRatio)
        assertEquals(16, preset.bitrateMbps)
        assertEquals(60, preset.frameRate)
        assertTrue(isTikTokExportPreset(preset))
    }

    @Test
    fun `tiktok preset detection false cases`() {
        assertFalse(isTikTokExportPreset(ExportSettings()))
        assertFalse(isTikTokExportPreset(ExportSettings().copy(resolution = "1080P", aspectRatio = "16:9", bitrateMbps = 16)))
        assertFalse(isTikTokExportPreset(ExportSettings().copy(resolution = "4K", aspectRatio = "9:16", bitrateMbps = 16)))
        assertFalse(isTikTokExportPreset(ExportSettings().copy(resolution = "1080P", aspectRatio = "9:16", bitrateMbps = 8)))
    }
}
