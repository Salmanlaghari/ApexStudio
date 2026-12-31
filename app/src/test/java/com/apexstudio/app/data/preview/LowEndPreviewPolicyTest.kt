package com.apexstudio.app.data.preview

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LowEndPreviewPolicyTest {

    private fun inputs(
        tracks: Int = 1,
        gl: Boolean = false,
        thermal: Boolean = false,
        scrubbing: Boolean = false,
        w: Int = 1920,
        h: Int = 1080,
        fps: Float? = 30f,
        previewQuality: String = "Auto",
        lowEndMode: Boolean = false
    ) = PreviewPolicyInputs(
        videoTrackCount = tracks,
        hasActiveGlEffectOrTransition = gl,
        isThermalThrottling = thermal,
        isScrubbing = scrubbing,
        sourceWidth = w,
        sourceHeight = h,
        sourceFps = fps,
        previewQuality = previewQuality,
        lowEndMode = lowEndMode
    )

    @Test
    fun lowEndAutoIs540EvenForASimpleProject() {
        val size = PreviewResolutionPolicy.resolve(inputs(lowEndMode = true))
        assertEquals(PreviewTier.TIER_540, size.tier)
        assertEquals(960, size.width)
        assertEquals(540, size.height)
    }

    @Test
    fun explicit720OverridesManyTracksAndGlWork() {
        val size = PreviewResolutionPolicy.resolve(
            inputs(tracks = 3, gl = true, previewQuality = "720P")
        )
        assertEquals(PreviewTier.TIER_720, size.tier)
        assertEquals(1280, size.width)
        assertEquals(720, size.height)
    }

    @Test
    fun explicit540CapsTheTier() {
        val size = PreviewResolutionPolicy.resolve(
            inputs(tracks = 1, gl = false, previewQuality = "540P")
        )
        assertEquals(PreviewTier.TIER_540, size.tier)
        assertEquals(960, size.width)
        assertEquals(540, size.height)
    }

    @Test
    fun legacyHighAndBalancedSpellingsStillResolve() {
        assertEquals(PreviewTier.TIER_720, PreviewResolutionPolicy.resolve(inputs(previewQuality = "High")).tier)
        assertEquals(PreviewTier.TIER_540, PreviewResolutionPolicy.resolve(inputs(previewQuality = "Balanced")).tier)
    }

    @Test
    fun thermalThrottlingStillDowngradesAnExplicit720Request() {
        val size = PreviewResolutionPolicy.resolve(
            inputs(previewQuality = "720P", thermal = true)
        )
        assertEquals(PreviewTier.TIER_360, size.tier)
    }

    @Test
    fun lowEndAutoCanStepDownTo360OnDroppedFrames() {
        val size = PreviewResolutionPolicy.resolve(
            inputs(lowEndMode = true, previewQuality = "Auto"),
            downgradeSteps = 1
        )
        assertEquals(PreviewTier.TIER_360, size.tier)
    }

    @Test
    fun previewNeverUpscalesASmallSource() {
        val size = PreviewResolutionPolicy.resolve(
            inputs(w = 640, h = 480, previewQuality = "720P")
        )
        assertEquals(640, size.width)
        assertEquals(480, size.height)
    }

    @Test
    fun previewTierNeverExceedsTheManualCap() {
        val size = PreviewResolutionPolicy.resolve(
            inputs(tracks = 4, gl = true, previewQuality = "540P", w = 3840, h = 2160)
        )
        assertTrue(size.width <= 960)
        assertTrue(size.height <= 540)
    }

    @Test
    fun scrubbingKeepsAtLeast60fpsCap() {
        val size = PreviewResolutionPolicy.resolve(
            inputs(scrubbing = true, fps = null, lowEndMode = true)
        )
        assertEquals(60f, size.maxFrameRate!!, 0.01f)
    }
}