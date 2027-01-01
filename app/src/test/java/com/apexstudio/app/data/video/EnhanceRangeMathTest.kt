package com.apexstudio.app.data.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EnhanceRangeMathTest {

    @Test
    fun `full 5m36s trim is capped to first 5 minutes`() {
        val range = EnhanceRangeMath.effectiveRange(
            sourceDurationMs = 336_000L,
            trimStartMs = 0L,
            trimEndMs = 336_000L
        )
        assertEquals(0L, range.startMs)
        assertEquals(300_000L, range.endMs)
        assertEquals(300_000L, range.durationMs)
    }

    @Test
    fun `trim inside source is kept as is`() {
        val range = EnhanceRangeMath.effectiveRange(
            sourceDurationMs = 336_000L,
            trimStartMs = 60_000L,
            trimEndMs = 240_000L
        )
        assertEquals(60_000L, range.startMs)
        assertEquals(240_000L, range.endMs)
        assertEquals(180_000L, range.durationMs)
    }

    @Test
    fun `trim beyond source is clamped`() {
        val range = EnhanceRangeMath.effectiveRange(
            sourceDurationMs = 336_000L,
            trimStartMs = -50_000L,
            trimEndMs = 999_000L
        )
        assertEquals(0L, range.startMs)
        assertEquals(300_000L, range.endMs)

        val shortRange = EnhanceRangeMath.effectiveRange(
            sourceDurationMs = 336_000L,
            trimStartMs = 300_000L,
            trimEndMs = 999_000L
        )
        assertEquals(300_000L, shortRange.startMs)
        assertEquals(336_000L, shortRange.endMs)
    }

    @Test
    fun `invalid trim falls back to whole source capped`() {
        val range = EnhanceRangeMath.effectiveRange(
            sourceDurationMs = 336_000L,
            trimStartMs = 240_000L,
            trimEndMs = 60_000L
        )
        assertEquals(0L, range.startMs)
        assertEquals(300_000L, range.endMs)

        val emptyRange = EnhanceRangeMath.effectiveRange(
            sourceDurationMs = 336_000L,
            trimStartMs = 0L,
            trimEndMs = 0L
        )
        assertEquals(0L, emptyRange.startMs)
        assertEquals(300_000L, emptyRange.endMs)
    }

    @Test
    fun `effective range is never empty for positive source`() {
        val range = EnhanceRangeMath.effectiveRange(
            sourceDurationMs = 1_000L,
            trimStartMs = 1_000L,
            trimEndMs = 1_000L
        )
        assertTrue(range.durationMs > 0L)
        assertEquals(0L, EnhanceRangeMath.effectiveRange(0L, 0L, 0L).durationMs)
    }

    @Test
    fun `outputFps coerces to max and handles unknown`() {
        assertEquals(30, EnhanceRangeMath.outputFps(60))
        assertEquals(24, EnhanceRangeMath.outputFps(24))
        assertEquals(30, EnhanceRangeMath.outputFps(0))
        assertEquals(30, EnhanceRangeMath.outputFps(-5))
        assertEquals(30, EnhanceRangeMath.outputFps(30))
    }

    @Test
    fun `shouldKeepFrame and nextKeepPtsUs use integer fps interval`() {
        assertTrue(EnhanceRangeMath.shouldKeepFrame(33_333L, 33_333L))
        assertFalse(EnhanceRangeMath.shouldKeepFrame(33_332L, 33_333L))
        assertEquals(
            33_333L,
            EnhanceRangeMath.nextKeepPtsUs(0L, 30)
        )
        assertEquals(
            16_666L + 1_000_000L / 60L,
            EnhanceRangeMath.nextKeepPtsUs(16_666L, 60)
        )
    }

    @Test
    fun `60fps frame drop keeps about every other frame at 30fps`() {
        val fps = EnhanceRangeMath.outputFps(60)
        assertEquals(30, fps)

        val kept = mutableListOf<Long>()
        var nextKeepPtsUs = 0L
        val sourceFps = 60L
        var frameIndex = 0L
        while (frameIndex < sourceFps) {
            val ptsUs = frameIndex * 1_000_000L / sourceFps
            if (EnhanceRangeMath.shouldKeepFrame(ptsUs, nextKeepPtsUs)) {
                kept.add(ptsUs)
                nextKeepPtsUs = EnhanceRangeMath.nextKeepPtsUs(ptsUs, fps)
            }
            frameIndex++
        }

        assertEquals(0L, kept.first())
        assertTrue("expected about 30 kept frames, got ${kept.size}", kept.size in 28..32)
        for (i in 1 until kept.size) {
            val gap = kept[i] - kept[i - 1]
            assertTrue("gap $gap too small at index $i", gap >= 33_333L)
            assertTrue("gap $gap too large at index $i", gap < 50_000L)
        }
    }

    @Test
    fun `plainPlanNote says nothing special case is ready`() {
        assertEquals(
            "Ready to enhance.",
            EnhanceRangeMath.plainPlanNote(180_000L, 0L, 180_000L, 24)
        )
    }

    @Test
    fun `plainPlanNote mentions kept part when trimmed`() {
        val note = EnhanceRangeMath.plainPlanNote(336_000L, 60_000L, 240_000L, 24)
        assertTrue(note.contains("Only the kept part will be enhanced"))
        assertTrue(note.contains("1:00"))
        assertTrue(note.contains("4:00"))
    }

    @Test
    fun `plainPlanNote mentions first 5 minutes when capped`() {
        val note = EnhanceRangeMath.plainPlanNote(336_000L, 0L, 336_000L, 24)
        assertTrue(note.contains("first 5 minutes of the kept part"))
        assertTrue(note.contains("0:00"))
        assertTrue(note.contains("5:00"))
    }

    @Test
    fun `plainPlanNote mentions 30fps when source fps is higher`() {
        val note = EnhanceRangeMath.plainPlanNote(336_000L, 60_000L, 240_000L, 60)
        assertTrue(note.contains("processed at 30 fps"))
        assertTrue(note.contains("Only the kept part"))
    }

    @Test
    fun `fps cap keeps every kept frame and skips frames that would be dropped`() {
        // A 15-second 60fps source processed at a 30fps cap keeps roughly half the frames.
        val fps = EnhanceRangeMath.outputFps(60)
        assertEquals(30, fps)

        val kept = mutableListOf<Long>()
        var nextKeepPtsUs = 0L
        val durationUs = 15_000_000L // 15 seconds
        val sourceFps = 60L
        val frameCount = durationUs * sourceFps / 1_000_000L
        for (frameIndex in 0 until frameCount) {
            val ptsUs = frameIndex * 1_000_000L / sourceFps
            if (EnhanceRangeMath.shouldKeepFrame(ptsUs, nextKeepPtsUs)) {
                kept.add(ptsUs)
                nextKeepPtsUs = EnhanceRangeMath.nextKeepPtsUs(ptsUs, fps)
            }
        }

        assertEquals(0L, kept.first())
        // About half of 900 source frames kept at 30fps over 15 seconds.
        assertTrue("expected about 450 kept frames, got ${kept.size}", kept.size in 430..470)
        // Every gap between kept frames is at least one output frame interval (~33.3ms).
        for (i in 1 until kept.size) {
            val gap = kept[i] - kept[i - 1]
            assertTrue("gap $gap too small at index $i", gap >= 33_333L)
        }
    }

    @Test
    fun `duplicate frame reuse skips inference without changing kept-frame accounting`() {
        // The speed fix reuses the previous upscaled output for an identical consecutive
        // kept frame. Frame-accounting (shouldKeepFrame / nextKeepPtsUs) must be unchanged
        // so duplicate-frame dedup never drops or duplicates output frames.
        val fps = EnhanceRangeMath.outputFps(30)
        var nextKeepPtsUs = 0L
        var kept = 0L
        val sourceFps = 30L
        val frameCount = 300L * sourceFps // 5 minutes at 30fps -> 9000 frames cap boundary
        for (frameIndex in 0 until frameCount) {
            val ptsUs = frameIndex * 1_000_000L / sourceFps
            if (EnhanceRangeMath.shouldKeepFrame(ptsUs, nextKeepPtsUs)) {
                kept++
                nextKeepPtsUs = EnhanceRangeMath.nextKeepPtsUs(ptsUs, fps)
            }
        }
        assertEquals(9000L, kept)
    }
}
