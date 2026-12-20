package com.apexstudio.app.data.stabilization

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.random.Random

class SoftwareStabilizationTest {

    private fun texturedFrame(
        timeMs: Long,
        shiftX: Int,
        shiftY: Int,
        w: Int = 96,
        h: Int = 54
    ): GrayFrame {
        // Deterministic pseudo-random texture larger than the frame,
        // windowed at (shiftX, shiftY): content appears shifted by
        // (-shiftX, -shiftY) relative to the unshifted window.
        val random = Random(42)
        val bigW = w + 40
        val bigH = h + 40
        val big = FloatArray(bigW * bigH) { random.nextFloat() * 255f }
        val pixels = FloatArray(w * h)
        for (y in 0 until h) {
            for (x in 0 until w) {
                pixels[y * w + x] = big[(y + 20 + shiftY) * bigW + (x + 20 + shiftX)]
            }
        }
        return GrayFrame(timeMs, w, h, pixels)
    }

    @Test
    fun `estimateTranslation detects known content shift`() {
        val prev = texturedFrame(0L, 0, 0)
        // Window moves right 3 / up 2 => content moves left 3 / down 2.
        val curr = texturedFrame(100L, 3, -2)
        val shift = SoftwareStabilization.estimateTranslation(prev, curr)
        assertNotNull(shift)
        assertEquals(-3f, shift!!.dxPx, 0.01f)
        assertEquals(2f, shift.dyPx, 0.01f)
    }

    @Test
    fun `estimateTranslation rejects flat frames`() {
        val flat = GrayFrame(0L, 96, 54, FloatArray(96 * 54) { 128f })
        val textured = texturedFrame(100L, 0, 0)
        assertNull(SoftwareStabilization.estimateTranslation(flat, textured))
        assertNull(SoftwareStabilization.estimateTranslation(textured, flat))
    }

    @Test
    fun `estimateTranslation still camera votes zero shift`() {
        val prev = texturedFrame(0L, 0, 0)
        val curr = texturedFrame(100L, 0, 0)
        val shift = SoftwareStabilization.estimateTranslation(prev, curr)
        assertNotNull(shift)
        assertEquals(0f, shift!!.dxPx, 0.01f)
        assertEquals(0f, shift.dyPx, 0.01f)
    }

    @Test
    fun `estimateTranslation median vote ignores moving subject blocks`() {
        // Background content moves left 3 / down 2; a textured patch
        // in one corner moves the opposite way (moving subject).
        // Full-frame SAD could be biased by the patch; the median
        // block vote must still report the background shift.
        val prev = texturedFrame(0L, 0, 0)
        val curr = texturedFrame(100L, 3, -2)
        val random = Random(7)
        for (y in 0 until 24) {
            for (x in 0 until 24) {
                curr.pixels[y * curr.width + x] = random.nextFloat() * 255f
            }
        }
        val shift = SoftwareStabilization.estimateTranslation(prev, curr)
        assertNotNull(shift)
        assertEquals(-3f, shift!!.dxPx, 0.01f)
        assertEquals(2f, shift.dyPx, 0.01f)
    }

    @Test
    fun `path accumulates and correction opposes jitter`() {
        // Camera jitter: content oscillates left/right every frame.
        val frames = (0 until 21).map { i ->
            texturedFrame(i * 100L, if (i % 2 == 0) 0 else 4, 0)
        }
        val path = SoftwareStabilization.pathFromFrames(frames)
        assertEquals(frames.size, path.size)
        val track = SoftwareStabilization.trackFromPath(path, smoothness = 0.8f)
        assertNotNull(track)
        // Real correction exists and zoom follows the crop contract.
        assertTrue(track!!.keyframes.any { abs(it.translateX) > 0.005f })
        assertTrue(track.zoom in 1.10f..1.15f)
        // Correction sign: where content sits left of the smoothed
        // path, the frame must translate right (positive).
        val smoothed = SoftwareStabilization.smoothPath(path, 0.8f)
        for (i in path.indices) {
            val expected = smoothed[i].x - path[i].x
            val actual = track.keyframes[i].translateX
            if (abs(expected) > 0.01f) {
                assertEquals(
                    "sign at $i",
                    expected > 0f,
                    actual > 0f
                )
            }
        }
    }

    @Test
    fun `steady camera yields identity track without crop`() {
        val frames = (0 until 10).map { texturedFrame(it * 100L, 0, 0) }
        val path = SoftwareStabilization.pathFromFrames(frames)
        val track = SoftwareStabilization.trackFromPath(path, smoothness = 0.5f)
        assertNotNull(track)
        assertTrue(track!!.isIdentity)
        assertEquals(1f, track.zoom, 0.001f)
    }

    @Test
    fun `sampleTimesMs caps frames and covers range`() {
        val times = SoftwareStabilization.sampleTimesMs(0L, 600_000L)
        assertTrue(times.size <= SoftwareStabilization.MAX_FRAMES)
        assertEquals(0L, times.first())
        val short = SoftwareStabilization.sampleTimesMs(1_000L, 3_000L)
        assertEquals(1_000L, short.first())
        assertEquals(3_000L, short.last())
        assertTrue(short.zipWithNext().all { (a, b) -> b - a >= 100L })
    }
}
