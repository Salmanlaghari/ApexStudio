package com.apexstudio.app.data.segmentation

import org.junit.Assert.assertArrayEquals
import org.junit.Test

/** EMA sequencing for the export bake: smooth within a shot, reset across gaps. */
class MatteTemporalSequencerTest {

    private val delta = 0.0001f

    @Test
    fun `first frame passes through unsmoothed`() {
        val seq = MatteTemporalSequencer()
        val out = seq.accept(floatArrayOf(0.2f, 0.8f), sourceTimestampMs = 0L)
        assertArrayEquals(floatArrayOf(0.2f, 0.8f), out, delta)
    }

    @Test
    fun `second frame within the gap is EMA smoothed`() {
        val seq = MatteTemporalSequencer()
        seq.accept(floatArrayOf(0f, 1f), sourceTimestampMs = 0L)
        val out = seq.accept(floatArrayOf(1f, 0f), sourceTimestampMs = 100L)
        // prev + 0.35 * (current - prev)
        assertArrayEquals(floatArrayOf(0.35f, 0.65f), out, delta)
    }

    @Test
    fun `gap over 500ms resets smoothing`() {
        val seq = MatteTemporalSequencer()
        seq.accept(floatArrayOf(0f), sourceTimestampMs = 0L)
        val out = seq.accept(floatArrayOf(1f), sourceTimestampMs = 600L)
        assertArrayEquals(floatArrayOf(1f), out, delta)
    }

    @Test
    fun `backwards timestamp resets smoothing`() {
        val seq = MatteTemporalSequencer()
        seq.accept(floatArrayOf(0f), sourceTimestampMs = 1000L)
        val out = seq.accept(floatArrayOf(1f), sourceTimestampMs = 500L)
        assertArrayEquals(floatArrayOf(1f), out, delta)
    }

    @Test
    fun `mask size change resets smoothing`() {
        val seq = MatteTemporalSequencer()
        seq.accept(floatArrayOf(0f, 0f), sourceTimestampMs = 0L)
        val out = seq.accept(floatArrayOf(1f, 1f, 1f), sourceTimestampMs = 100L)
        assertArrayEquals(floatArrayOf(1f, 1f, 1f), out, delta)
    }

    @Test
    fun `explicit reset makes the next frame a first frame`() {
        val seq = MatteTemporalSequencer()
        seq.accept(floatArrayOf(0f), sourceTimestampMs = 0L)
        seq.reset()
        val out = seq.accept(floatArrayOf(1f), sourceTimestampMs = 100L)
        assertArrayEquals(floatArrayOf(1f), out, delta)
    }

    @Test
    fun `a new sequencer does not inherit another clip's state`() {
        val first = MatteTemporalSequencer()
        first.accept(floatArrayOf(0f), sourceTimestampMs = 0L)
        val second = MatteTemporalSequencer()
        val out = second.accept(floatArrayOf(1f), sourceTimestampMs = 40L)
        assertArrayEquals(floatArrayOf(1f), out, delta)
    }
}
