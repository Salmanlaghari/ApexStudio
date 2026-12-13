package com.apexstudio.app.data.video

import org.junit.Assert.*
import org.junit.Test

class HdVideoPlannerTest {

    private fun probe(
        width: Int = 640,
        height: Int = 360,
        rotation: Int = 0,
        durationMs: Long = 30_000L,
        frameRate: Int = 30,
        audioMime: String? = "audio/mp4a-latm",
        audioTrackCount: Int = 1
    ) = HdSourceProbe(width, height, rotation, durationMs, frameRate, audioMime, audioTrackCount)

    @Test fun maxLandscapeSourceUpscalesTimesThreeTo1080p() {
        val plan = HdVideoPlanner.planFor(probe())
        assertEquals(HdVideoMode.UPSCALE_AND_COLOR, plan.mode)
        assertEquals(1920, plan.outputWidth)
        assertEquals(1080, plan.outputHeight)
    }

    @Test fun maxPortraitSourceUpscalesInPortrait() {
        val plan = HdVideoPlanner.planFor(probe(width = 360, height = 640))
        assertEquals(HdVideoMode.UPSCALE_AND_COLOR, plan.mode)
        assertEquals(1080, plan.outputWidth)
        assertEquals(1920, plan.outputHeight)
    }

    @Test fun rotatedSourceReportsDisplayOrientedOutput() {
        val plan = HdVideoPlanner.planFor(probe(width = 640, height = 360, rotation = 90))
        assertEquals(HdVideoMode.UPSCALE_AND_COLOR, plan.mode)
        assertEquals(1080, plan.outputWidth)
        assertEquals(1920, plan.outputHeight)
    }

    @Test fun oversizedSourceGetsColourOnlyWithTheReasonStated() {
        val plan = HdVideoPlanner.planFor(probe(width = 1280, height = 720))
        assertEquals(HdVideoMode.COLOR_ONLY, plan.mode)
        assertTrue(plan.note.contains("1280×720"))
        assertTrue(plan.note.contains("colour enhance only", ignoreCase = true))
    }

    @Test fun oddDimensionsAreOutsideTheEnvelope() {
        assertEquals(HdVideoMode.COLOR_ONLY, HdVideoPlanner.planFor(probe(width = 639, height = 359)).mode)
    }

    @Test fun durationBoundaryIsFiveMinutesInclusive() {
        assertEquals(HdVideoMode.UPSCALE_AND_COLOR, HdVideoPlanner.planFor(probe(durationMs = 300_000L)).mode)
        val over = HdVideoPlanner.planFor(probe(durationMs = 300_001L))
        assertEquals(HdVideoMode.COLOR_ONLY, over.mode)
        assertTrue(over.note.contains("5 minutes"))
    }

    @Test fun highFrameRateUpscalesProcessedAt30Fps() {
        val plan = HdVideoPlanner.planFor(probe(frameRate = 60))
        assertEquals(HdVideoMode.UPSCALE_AND_COLOR, plan.mode)
        assertTrue(plan.note.contains("30 fps"))
    }

    @Test fun unknownFrameRateStaysEligibleForTheEnginesOwnValidation() {
        assertEquals(HdVideoMode.UPSCALE_AND_COLOR, HdVideoPlanner.planFor(probe(frameRate = 0)).mode)
    }

    @Test fun nonAacOrMultiTrackAudioGetsColourOnly() {
        assertEquals(HdVideoMode.COLOR_ONLY, HdVideoPlanner.planFor(probe(audioMime = "audio/mpeg")).mode)
        assertEquals(HdVideoMode.COLOR_ONLY, HdVideoPlanner.planFor(probe(audioTrackCount = 2)).mode)
        assertEquals(HdVideoMode.UPSCALE_AND_COLOR, HdVideoPlanner.planFor(probe(audioMime = null, audioTrackCount = 0)).mode)
    }

    @Test fun unreadableSourceGetsColourOnly() {
        assertEquals(HdVideoMode.COLOR_ONLY, HdVideoPlanner.planFor(probe(width = 0, height = 0, durationMs = 0L)).mode)
    }

    @Test fun resolutionIsCappedAt1080pButLowerChoicesSurvive() {
        assertEquals("720P", HdVideoPlanner.capResolutionAt1080("720P"))
        assertEquals("1080P", HdVideoPlanner.capResolutionAt1080("1080P"))
        assertEquals("1080P", HdVideoPlanner.capResolutionAt1080("1440P"))
        assertEquals("1080P", HdVideoPlanner.capResolutionAt1080("4K"))
        assertEquals("1080P", HdVideoPlanner.capResolutionAt1080("8K"))
    }

    @Test fun envelopeCheckMatchesEngineBoundaries() {
        assertTrue(HdVideoPlanner.isWithinUpscaleEnvelope(640, 360, 300_000L))
        assertTrue(HdVideoPlanner.isWithinUpscaleEnvelope(360, 640, 300_000L))
        assertFalse(HdVideoPlanner.isWithinUpscaleEnvelope(642, 360, 30_000L))
        assertFalse(HdVideoPlanner.isWithinUpscaleEnvelope(640, 360, 300_001L))
        assertFalse(HdVideoPlanner.isWithinUpscaleEnvelope(640, 360, 0L))
    }
}
