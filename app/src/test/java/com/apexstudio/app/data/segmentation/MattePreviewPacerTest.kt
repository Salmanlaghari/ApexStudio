package com.apexstudio.app.data.segmentation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Regression tests for the background-removal preview freeze
 * (11 Dec 2026): the matte worker must be paced so it can never
 * starve playback, and capture sizing / black-frame detection must
 * behave so the playing fast path falls back safely.
 */
class MattePreviewPacerTest {

    @Test
    fun `paused work is never paced`() {
        assertEquals(0L, MattePreviewPacer.paceDelayMs(0L, isPlaying = false))
        assertEquals(0L, MattePreviewPacer.paceDelayMs(5_000L, isPlaying = false))
    }

    @Test
    fun `playing pace has a floor so fast cycles do not spin`() {
        assertEquals(
            MattePreviewPacer.PLAYING_MIN_PACE_MS,
            MattePreviewPacer.paceDelayMs(0L, isPlaying = true)
        )
        assertEquals(
            MattePreviewPacer.PLAYING_MIN_PACE_MS,
            MattePreviewPacer.paceDelayMs(40L, isPlaying = true)
        )
    }

    @Test
    fun `playing pace grows with cycle cost`() {
        // 200 ms cycle -> 100 ms of clear air for the player.
        assertEquals(100L, MattePreviewPacer.paceDelayMs(200L, isPlaying = true))
        assertEquals(250L, MattePreviewPacer.paceDelayMs(500L, isPlaying = true))
    }

    @Test
    fun `playing pace is capped so slow devices still refresh`() {
        assertEquals(
            MattePreviewPacer.PLAYING_MAX_PACE_MS,
            MattePreviewPacer.paceDelayMs(2_000L, isPlaying = true)
        )
        assertEquals(
            MattePreviewPacer.PLAYING_MAX_PACE_MS,
            MattePreviewPacer.paceDelayMs(60_000L, isPlaying = true)
        )
    }

    @Test
    fun `negative cycle time is treated as instant`() {
        assertEquals(
            MattePreviewPacer.PLAYING_MIN_PACE_MS,
            MattePreviewPacer.paceDelayMs(-100L, isPlaying = true)
        )
    }

    @Test
    fun `capture size caps the longest side and keeps aspect`() {
        assertEquals(512 to 288, MattePreviewPacer.captureSize(1920, 1080, 512))
        assertEquals(288 to 512, MattePreviewPacer.captureSize(1080, 1920, 512))
        assertEquals(512 to 512, MattePreviewPacer.captureSize(1000, 1000, 512))
    }

    @Test
    fun `capture size never upscales`() {
        assertEquals(320 to 240, MattePreviewPacer.captureSize(320, 240, 512))
        assertEquals(512 to 288, MattePreviewPacer.captureSize(512, 288, 512))
    }

    @Test
    fun `capture size rejects unusable surfaces`() {
        assertNull(MattePreviewPacer.captureSize(0, 1080, 512))
        assertNull(MattePreviewPacer.captureSize(1920, 0, 512))
        assertNull(MattePreviewPacer.captureSize(1920, 1080, 0))
        assertNull(MattePreviewPacer.captureSize(-1, -1, 512))
    }

    @Test
    fun `all-black capture is detected`() {
        val black = IntArray(512 * 288) { 0xFF000000.toInt() }
        assertTrue(MattePreviewPacer.isMostlyBlack(black))
        assertTrue(MattePreviewPacer.isMostlyBlack(IntArray(0)))
    }

    @Test
    fun `letterboxed picture is not mostly black`() {
        // Black bars top/bottom, bright picture in the middle.
        val w = 512
        val h = 288
        val pixels = IntArray(w * h) { i ->
            val y = i / w
            if (y < 40 || y >= h - 40) 0xFF000000.toInt() else 0xFF87CEEB.toInt()
        }
        assertFalse(MattePreviewPacer.isMostlyBlack(pixels))
    }

    @Test
    fun `dark but real picture is not mostly black`() {
        val pixels = IntArray(256 * 256) { 0xFF202028.toInt() }
        assertFalse(MattePreviewPacer.isMostlyBlack(pixels))
    }
}
