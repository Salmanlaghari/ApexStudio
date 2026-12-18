package com.apexstudio.app.data.preview

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PreviewResolutionPolicyTest {

    private fun inputs(
        tracks: Int = 1,
        gl: Boolean = false,
        thermal: Boolean = false,
        scrubbing: Boolean = false,
        w: Int = 3840,
        h: Int = 2160,
        fps: Float? = 60f,
    ) = PreviewPolicyInputs(tracks, gl, thermal, scrubbing, w, h, fps)

    @Test
    fun `single track no effects is 720p`() {
        val size = PreviewResolutionPolicy.resolve(inputs())
        assertEquals(PreviewTier.TIER_720, size.tier)
        assertEquals(1280, size.width)
        assertEquals(720, size.height)
    }

    @Test
    fun `two tracks drop to 540p`() {
        val size = PreviewResolutionPolicy.resolve(inputs(tracks = 2))
        assertEquals(PreviewTier.TIER_540, size.tier)
        assertEquals(960, size.width)
        assertEquals(540, size.height)
    }

    @Test
    fun `gl effect drops single track to 540p`() {
        assertEquals(PreviewTier.TIER_540, PreviewResolutionPolicy.resolve(inputs(gl = true)).tier)
    }

    @Test
    fun `thermal throttling forces 360p over everything`() {
        val size = PreviewResolutionPolicy.resolve(inputs(tracks = 3, gl = true, thermal = true))
        assertEquals(PreviewTier.TIER_360, size.tier)
        assertEquals(640, size.width)
        assertEquals(360, size.height)
    }

    @Test
    fun `portrait source keeps aspect`() {
        val size = PreviewResolutionPolicy.resolve(inputs(w = 2160, h = 3840))
        assertEquals(720, size.width)
        assertEquals(1280, size.height)
    }

    @Test
    fun `never upscales a small source`() {
        val size = PreviewResolutionPolicy.resolve(inputs(w = 320, h = 240, fps = 24f))
        assertEquals(320, size.width)
        assertEquals(240, size.height)
    }

    @Test
    fun `odd source dimensions are forced even`() {
        val size = PreviewResolutionPolicy.resolve(inputs(w = 853, h = 479, fps = 30f))
        assertEquals(0, size.width % 2)
        assertEquals(0, size.height % 2)
        assertTrue(size.width <= 853 && size.height <= 479)
    }

    @Test
    fun `unknown source size falls back to the tier cap`() {
        val size = PreviewResolutionPolicy.resolve(inputs(w = 0, h = 0))
        assertEquals(1280, size.width)
        assertEquals(720, size.height)
    }

    @Test
    fun `fps passes through when not scrubbing and caps at 60 while scrubbing`() {
        assertEquals(60f, PreviewResolutionPolicy.resolve(inputs()).maxFrameRate)
        assertEquals(60f, PreviewResolutionPolicy.resolve(inputs(scrubbing = true)).maxFrameRate)
        assertEquals(24f, PreviewResolutionPolicy.resolve(inputs(scrubbing = true, fps = 24f)).maxFrameRate)
    }

    @Test
    fun `unknown fps is uncapped unless scrubbing`() {
        assertNull(PreviewResolutionPolicy.resolve(inputs(fps = null)).maxFrameRate)
        assertEquals(60f, PreviewResolutionPolicy.resolve(inputs(fps = null, scrubbing = true)).maxFrameRate)
    }

    @Test
    fun `downgrade steps lower the tier and floor at 360p`() {
        assertEquals(PreviewTier.TIER_540, PreviewResolutionPolicy.resolve(inputs(), downgradeSteps = 1).tier)
        assertEquals(PreviewTier.TIER_360, PreviewResolutionPolicy.resolve(inputs(), downgradeSteps = 2).tier)
        assertEquals(PreviewTier.TIER_360, PreviewResolutionPolicy.resolve(inputs(), downgradeSteps = 9).tier)
        // Steps are relative to the base tier.
        assertEquals(PreviewTier.TIER_360, PreviewResolutionPolicy.resolve(inputs(tracks = 2), downgradeSteps = 1).tier)
    }

    @Test
    fun `previewPresentationSize returns tier when source larger`() {
        val size = previewPresentationSize(960, 540, 1920, 1080)
        assertEquals(960, size?.first)
        assertEquals(540, size?.second)
    }

    @Test
    fun `previewPresentationSize returns null when source fits tier`() {
        assertNull(previewPresentationSize(960, 540, 800, 450))
        assertNull(previewPresentationSize(960, 540, 960, 540))
    }

    @Test
    fun `previewPresentationSize returns null for zero dims`() {
        assertNull(previewPresentationSize(0, 540, 1920, 1080))
        assertNull(previewPresentationSize(960, 0, 1920, 1080))
        assertNull(previewPresentationSize(960, 540, 0, 1080))
        assertNull(previewPresentationSize(960, 540, 1920, 0))
    }

    @Test
    fun `previewPresentationSize forces even dims min 2`() {
        val size = previewPresentationSize(961, 541, 1920, 1080)
        assertEquals(960, size?.first)
        assertEquals(540, size?.second)
        val minSize = previewPresentationSize(1, 1, 1920, 1080)
        assertEquals(2, minSize?.first)
        assertEquals(2, minSize?.second)
    }
}
