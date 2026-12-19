package com.apexstudio.app.data.stabilization

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.random.Random

class MotionStabilizationTest {

    /** Deterministic textured frame; content shifted by (shiftX, shiftY). */
    private fun texturedFrame(width: Int, height: Int, shiftX: Int, shiftY: Int): GrayFrame {
        val random = Random(42)
        val base = ByteArray(width * height) { random.nextInt(256).toByte() }
        val pixels = ByteArray(width * height)
        for (y in 0 until height) {
            for (x in 0 until width) {
                val sx = (x - shiftX).coerceIn(0, width - 1)
                val sy = (y - shiftY).coerceIn(0, height - 1)
                pixels[y * width + x] = base[sy * width + sx]
            }
        }
        return GrayFrame(width, height, pixels)
    }

    @Test
    fun estimateShiftFindsContentDisplacement() {
        val prev = texturedFrame(128, 72, 0, 0)
        val cur = texturedFrame(128, 72, 3, -2)
        val shift = FrameMotionEstimator.estimateShift(prev, cur)
        assertNotNull(shift)
        assertEquals(3f, shift!!.dxPx, 1f)
        assertEquals(-2f, shift.dyPx, 1f)
        assertTrue(shift.confidence >= 0.34f)
    }

    @Test
    fun estimateShiftStillFrameIsZero() {
        val frame = texturedFrame(128, 72, 0, 0)
        val shift = FrameMotionEstimator.estimateShift(frame, frame)
        assertNotNull(shift)
        assertEquals(0f, shift!!.dxPx, 0.01f)
        assertEquals(0f, shift.dyPx, 0.01f)
    }

    @Test
    fun estimateShiftFlatFrameRejected() {
        val flat = GrayFrame(128, 72, ByteArray(128 * 72) { 128.toByte() })
        assertEquals(null, FrameMotionEstimator.estimateShift(flat, flat))
    }

    @Test
    fun stillPathProducesIdentityTrack() {
        val samples = (0 until 20).map { i ->
            (i * 100L) to FrameMotionEstimator.Shift(0f, 0f, 1f)
        }
        val path = MotionStabilizationAnalyzer.buildPath(samples, 128, 72)
        val track = MotionStabilizationAnalyzer.trackFromPath(path, 0.5f)
        assertNotNull(track)
        assertTrue(track!!.isIdentity)
        assertEquals(1f, track.zoom, 0.001f)
    }

    @Test
    fun jitterPathCorrectionsOpposeJitterAndZoomBounded() {
        // Camera path oscillates ±0.04 frame fractions every 100ms.
        val path = (0 until 41).map { i ->
            MotionPathPoint(i * 100L, if (i % 2 == 0) 0.04f else -0.04f, 0f)
        }
        val track = MotionStabilizationAnalyzer.trackFromPath(path, 0.5f)
        assertNotNull(track)
        assertTrue(track!!.zoom >= CorrectionComputer.MIN_ZOOM)
        assertTrue(track.zoom <= CorrectionComputer.MAX_ZOOM)
        // Correction at a +0.04 point must pull back (negative), and
        // at a -0.04 point push forward (positive).
        val atPositive = track.transformAt(1000L).translateX
        val atNegative = track.transformAt(1100L).translateX
        assertTrue("expected negative correction, got $atPositive", atPositive < 0f)
        assertTrue("expected positive correction, got $atNegative", atNegative > 0f)
        assertTrue(track.keyframes.all { abs(it.translateX) <= CorrectionComputer.MAX_TRANSLATION })
    }

    @Test
    fun sampleIntervalBounded() {
        assertEquals(100L, MotionStabilizationAnalyzer.sampleIntervalMs(30_000L))
        assertEquals(200L, MotionStabilizationAnalyzer.sampleIntervalMs(300_000L))
        val fiveHours = MotionStabilizationAnalyzer.sampleIntervalMs(5L * 60 * 60 * 1000)
        assertTrue(fiveHours >= 100L)
        assertTrue(5L * 60 * 60 * 1000 / fiveHours <= 1500L)
    }

    @Test
    fun lowConfidenceShiftsHoldPosition() {
        val samples = listOf(
            0L to null,
            100L to FrameMotionEstimator.Shift(10f, 0f, 0.1f),
            200L to FrameMotionEstimator.Shift(10f, 0f, 0.1f)
        )
        val path = MotionStabilizationAnalyzer.buildPath(samples, 128, 72)
        assertTrue(path.all { it.x == 0f && it.y == 0f })
    }
}
