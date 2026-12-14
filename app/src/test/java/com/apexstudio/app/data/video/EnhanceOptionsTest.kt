package com.apexstudio.app.data.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EnhanceOptionsTest {

    @Test
    fun normalize_onlyAllows30Or60Fps() {
        assertEquals(30, EnhanceOptions(fpsCap = 30).normalized().fpsCap)
        assertEquals(60, EnhanceOptions(fpsCap = 60).normalized().fpsCap)
        assertEquals(30, EnhanceOptions(fpsCap = 24).normalized().fpsCap)
        assertEquals(30, EnhanceOptions(fpsCap = 0).normalized().fpsCap)
        assertEquals(30, EnhanceOptions(fpsCap = 120).normalized().fpsCap)
        assertEquals(30, EnhanceOptions().normalized().fpsCap)
    }

    @Test
    fun chosenRange_trimUsesKeptPart() {
        val range = EnhanceRangeMath.chosenRange(
            sourceDurationMs = 600_000L,
            trimStartMs = 60_000L,
            trimEndMs = 180_000L,
            options = EnhanceOptions(rangeMode = EnhanceRangeMode.TRIM),
            maxMs = 300_000L
        )
        assertEquals(60_000L, range.startMs)
        assertEquals(180_000L, range.endMs)
        assertEquals(120_000L, range.durationMs)
    }

    @Test
    fun chosenRange_fullIgnoresTrimAndCapsAtMax() {
        val range = EnhanceRangeMath.chosenRange(
            sourceDurationMs = 600_000L,
            trimStartMs = 60_000L,
            trimEndMs = 180_000L,
            options = EnhanceOptions(rangeMode = EnhanceRangeMode.FULL),
            maxMs = 300_000L
        )
        assertEquals(0L, range.startMs)
        assertEquals(300_000L, range.endMs)
    }

    @Test
    fun chosenRange_fullShorterThanMaxUsesWholeSource() {
        val range = EnhanceRangeMath.chosenRange(
            sourceDurationMs = 90_000L,
            trimStartMs = 10_000L,
            trimEndMs = 20_000L,
            options = EnhanceOptions(rangeMode = EnhanceRangeMode.FULL),
            maxMs = 300_000L
        )
        assertEquals(0L, range.startMs)
        assertEquals(90_000L, range.endMs)
    }

    @Test
    fun chosenRange_defaultsToTrim() {
        val range = EnhanceRangeMath.chosenRange(
            sourceDurationMs = 120_000L,
            trimStartMs = 30_000L,
            trimEndMs = 90_000L
        )
        assertEquals(30_000L, range.startMs)
        assertEquals(90_000L, range.endMs)
    }

    @Test
    fun etaSeconds_nullWithoutSignal() {
        assertNull(EnhanceRangeMath.etaSeconds(0L, 0.5f))
        assertNull(EnhanceRangeMath.etaSeconds(5_000L, 0f))
        assertNull(EnhanceRangeMath.etaSeconds(5_000L, 1f))
    }

    @Test
    fun etaSeconds_scalesLinearlyWithProgress() {
        // 10s elapsed at 50% => 10s remaining.
        assertEquals(10L, EnhanceRangeMath.etaSeconds(10_000L, 0.5f))
        // 10s elapsed at 25% => 30s remaining.
        assertEquals(30L, EnhanceRangeMath.etaSeconds(10_000L, 0.25f))
        // 60s elapsed at 90% => ~7s remaining (ceil).
        assertEquals(7L, EnhanceRangeMath.etaSeconds(60_000L, 0.9f))
    }

    @Test
    fun plainPlanNote_withOptions_describesEveryChoice() {
        val full60_4k = EnhanceRangeMath.plainPlanNote(
            sourceDurationMs = 120_000L,
            trimStartMs = 10_000L,
            trimEndMs = 60_000L,
            sourceFps = 60,
            options = EnhanceOptions(EnhanceRangeMode.FULL, fpsCap = 60, output4k = true)
        )
        assertTrue(full60_4k.contains("full video"))
        assertTrue(full60_4k.contains("60 fps"))
        assertTrue(full60_4k.contains("4K"))

        val trim30Hd = EnhanceRangeMath.plainPlanNote(
            sourceDurationMs = 120_000L,
            trimStartMs = 10_000L,
            trimEndMs = 60_000L,
            sourceFps = 60,
            options = EnhanceOptions(EnhanceRangeMode.TRIM, fpsCap = 30, output4k = false)
        )
        assertTrue(trim30Hd.contains("kept part"))
        assertTrue(trim30Hd.contains("30 fps"))
        assertTrue(trim30Hd.contains("HD"))
    }

    @Test
    fun validateSource_defaultsMatchLegacyHd30Behavior() {
        val info = VideoUpscaleEngine.validateSource(640, 360, 60_000L, 0, 30)
        assertEquals(640, info.processWidth)
        assertEquals(360, info.processHeight)
        assertEquals(1920, info.outputWidth)
        assertEquals(1080, info.outputHeight)
    }

    @Test
    fun validateSource_4kWidensProcessBoxAndOutput() {
        val info = VideoUpscaleEngine.validateSource(
            width = 1920, height = 1080, durationMs = 60_000L, rotation = 0, frameRate = 30,
            options = EnhanceOptions(output4k = true)
        )
        assertEquals(1280, info.processWidth)
        assertEquals(720, info.processHeight)
        assertEquals(3840, info.outputWidth)
        assertEquals(2160, info.outputHeight)
    }

    @Test
    fun validateSource_60fpsAllowsDoubleFrameBudget() {
        // 5 minutes at 60 fps = 18,000 frames: allowed at 60, rejected at 30 cap logic's budget.
        VideoUpscaleEngine.validateSource(
            width = 640, height = 360, durationMs = 300_000L, rotation = 0, frameRate = 60,
            options = EnhanceOptions(fpsCap = 60)
        )
        assertEquals(18_000L, VideoUpscaleEngine.maxFramesFor(60))
        assertEquals(9_000L, VideoUpscaleEngine.maxFramesFor(30))
    }
}
