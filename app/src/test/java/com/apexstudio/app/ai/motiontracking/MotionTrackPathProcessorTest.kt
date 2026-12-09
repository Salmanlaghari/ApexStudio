package com.apexstudio.app.ai.motiontracking

import com.apexstudio.app.domain.model.timeline.Keyframe
import com.apexstudio.app.domain.model.timeline.XY
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MotionTrackPathProcessorTest {

    private fun sample(timeMs: Long, cx: Float, cy: Float = 0.5f, w: Float = 0.2f, h: Float = 0.2f, source: SampleSource = SampleSource.MLKIT) =
        TrackSample(timeMs, TrackBoxF(cx, cy, w, h), source)

    private fun miss(timeMs: Long) = TrackSample(timeMs, null, SampleSource.MISS)

    @Test
    fun `smoothing reduces jitter around a stationary target`() {
        val samples = (0 until 20).map { i ->
            sample(i * 150L, 0.5f + if (i % 2 == 0) 0.01f else -0.01f)
        }
        val smoothed = MotionTrackPathProcessor.smooth(samples)
        assertEquals(20, smoothed.size)
        // The first samples carry the EMA warm-up transient (first point is unsmoothed);
        // after warm-up the residual jitter must be well under the raw ±0.01 input.
        for (point in smoothed) {
            assertTrue("cx ${point.box.cx} should be within 0.012 of 0.5", kotlin.math.abs(point.box.cx - 0.5f) < 0.012f)
        }
        for (point in smoothed.drop(2)) {
            assertTrue("cx ${point.box.cx} should be within 0.008 of 0.5", kotlin.math.abs(point.box.cx - 0.5f) < 0.008f)
        }
    }

    @Test
    fun `stationary object thins to first and last`() {
        val points = (0 until 10).map { i -> SmoothedPoint(i * 150L, TrackBoxF(0.5f, 0.5f, 0.2f, 0.2f), true) }
        val thinned = MotionTrackPathProcessor.thin(points)
        assertEquals(2, thinned.size)
        assertEquals(0L, thinned.first().outputTimeMs)
        assertEquals(1350L, thinned.last().outputTimeMs)
    }

    @Test
    fun `fast mover emits by the distance rule`() {
        val points = (0 until 10).map { i ->
            SmoothedPoint(i * 150L, TrackBoxF(0.1f + i * 0.05f, 0.5f, 0.2f, 0.2f), true)
        }
        val thinned = MotionTrackPathProcessor.thin(points)
        assertTrue(thinned.size >= 8)
    }

    @Test
    fun `slow drift emits by the one-second rule`() {
        // 0.002 per sample: never crosses the distance rule, must still emit every ~1s.
        val points = (0 until 30).map { i ->
            SmoothedPoint(i * 150L, TrackBoxF(0.3f + i * 0.002f, 0.5f, 0.2f, 0.2f), true)
        }
        val thinned = MotionTrackPathProcessor.thin(points)
        assertTrue("expected >= 4 keyframes, got ${thinned.size}", thinned.size >= 4)
        for ((a, b) in thinned.zipWithNext()) {
            assertTrue(b.outputTimeMs - a.outputTimeMs <= 1_200L)
        }
    }

    @Test
    fun `missed samples produce no points but bracketing points remain`() {
        val samples = listOf(
            sample(0L, 0.4f),
            miss(150L),
            miss(300L),
            sample(450L, 0.46f),
        )
        val smoothed = MotionTrackPathProcessor.smooth(samples)
        assertEquals(2, smoothed.size)
        assertEquals(0L, smoothed.first().outputTimeMs)
        assertEquals(450L, smoothed.last().outputTimeMs)
    }

    @Test
    fun `template-only run emits no scale keyframes`() {
        val points = (0 until 6).map { i ->
            SmoothedPoint(i * 150L, TrackBoxF(0.3f + i * 0.03f, 0.5f, 0.2f + i * 0.02f, 0.2f + i * 0.02f), false)
        }
        val emitted = MotionTrackPathProcessor.emit(points, baseScale = 1f, stickerClockOffsetMs = 0L)
        assertTrue(emitted.scale.isEmpty())
        assertTrue(emitted.position.isNotEmpty())
    }

    @Test
    fun `detection run emits clamped scale keyframes when the box grows`() {
        val points = (0 until 6).map { i ->
            val size = 0.2f * (1f + i * 0.2f)
            SmoothedPoint(i * 150L, TrackBoxF(0.5f, 0.5f, size, size), true)
        }
        val emitted = MotionTrackPathProcessor.emit(points, baseScale = 1f, stickerClockOffsetMs = 1_000L)
        assertTrue(emitted.scale.size >= 2)
        for (key in emitted.scale) {
            assertTrue(key.value in 0.4f..2.5f)
            assertEquals(key.timeMs >= 1_000L, true)
        }
    }

    @Test
    fun `constant scale detection run emits no scale keyframes`() {
        val points = (0 until 6).map { i ->
            SmoothedPoint(i * 150L, TrackBoxF(0.3f + i * 0.03f, 0.5f, 0.2f, 0.2f), true)
        }
        val emitted = MotionTrackPathProcessor.emit(points, baseScale = 1f, stickerClockOffsetMs = 0L)
        assertTrue(emitted.scale.isEmpty())
    }

    @Test
    fun `merge replaces only the tracked range`() {
        val existing = listOf(
            Keyframe(0L, XY(0.1f, 0.1f)),
            Keyframe(500L, XY(0.2f, 0.2f)),
            Keyframe(2_000L, XY(0.9f, 0.9f)),
        )
        val incoming = listOf(Keyframe(600L, XY(0.3f, 0.3f)), Keyframe(900L, XY(0.4f, 0.4f)))
        val merged = MotionTrackPathProcessor.mergeKeyframesInRange(existing, incoming, 400L, 1_000L)
        assertEquals(listOf(0L, 600L, 900L, 2_000L), merged.map { it.timeMs })
    }

    @Test
    fun `config stretches interval instead of truncating long ranges`() {
        val config = MotionTrackConfig(sampleIntervalMs = 150L, maxSamples = 360)
        assertEquals(150L, config.resolveInterval(10_000L))
        val stretched = config.resolveInterval(600_000L)
        assertTrue(stretched > 150L)
        val count = (600_000L - 1L) / stretched + 1L
        assertTrue("count $count must fit cap", count <= 360L)
    }

    @Test
    fun `seed selector prefers the smallest containing object box`() {
        val tap = XY(0.5f, 0.5f)
        val big = TrackBoxF(0.5f, 0.5f, 0.8f, 0.8f)
        val small = TrackBoxF(0.5f, 0.5f, 0.2f, 0.2f)
        val seed = MotionSeedSelector.select(tap, listOf(big, small), emptyList())
        assertEquals(MotionSeedSelector.Seed.Detected(small, TrackSeedKind.MLKIT_BOX), seed)
    }

    @Test
    fun `seed selector falls back to an expanded face box`() {
        val tap = XY(0.5f, 0.3f)
        val face = TrackBoxF(0.5f, 0.3f, 0.2f, 0.25f)
        val seed = MotionSeedSelector.select(tap, emptyList(), listOf(face))
        val detected = seed as MotionSeedSelector.Seed.Detected
        assertEquals(TrackSeedKind.FACE_BOX, detected.kind)
        assertTrue(detected.box.h > face.h)
        assertEquals(face.top, detected.box.top, 0.001f)
    }

    @Test
    fun `seed selector falls back to template only when nothing contains the tap`() {
        val seed = MotionSeedSelector.select(XY(0.9f, 0.9f), listOf(TrackBoxF(0.2f, 0.2f, 0.1f, 0.1f)), emptyList())
        assertEquals(MotionSeedSelector.Seed.TemplateOnly, seed)
    }
}
