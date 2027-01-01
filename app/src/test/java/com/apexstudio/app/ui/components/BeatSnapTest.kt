package com.apexstudio.app.ui.components

import com.apexstudio.app.domain.model.MediaClip
import org.junit.Assert.assertEquals
import org.junit.Test

class BeatSnapTest {

    @Test
    fun `snaps to the nearest beat within threshold`() {
        val beats = listOf(1_000L, 2_000L, 3_000L)
        // 1_400 is closest to 1_000 (400ms) vs 2_000 (600ms), within 500ms threshold.
        assertEquals(1_000L, snapToBeatTime(1_400L, beats, enabled = true, thresholdMs = 500L))
        // 2_400 is closest to 2_000 (400ms).
        assertEquals(2_000L, snapToBeatTime(2_400L, beats, enabled = true, thresholdMs = 500L))
    }

    @Test
    fun `does not snap when outside threshold`() {
        val beats = listOf(1_000L, 2_000L)
        // 1_600 is 600ms from 1_000 and 400ms from 2_000 -> snaps to 2_000 at 500 threshold.
        assertEquals(2_000L, snapToBeatTime(1_600L, beats, enabled = true, thresholdMs = 500L))
        // 1_700 is 700ms from 1_000 and 300ms from 2_000 -> snaps to 2_000.
        assertEquals(2_000L, snapToBeatTime(1_700L, beats, enabled = true, thresholdMs = 500L))
        // 1_400 is 400ms from 1_000 and 600ms from 2_000 -> at 300ms threshold, no snap.
        assertEquals(1_400L, snapToBeatTime(1_400L, beats, enabled = true, thresholdMs = 300L))
    }

    @Test
    fun `disabled returns the original time unchanged`() {
        val beats = listOf(1_000L, 2_000L)
        assertEquals(1_500L, snapToBeatTime(1_500L, beats, enabled = false, thresholdMs = 500L))
    }

    @Test
    fun `empty beat list returns the original time`() {
        assertEquals(1_500L, snapToBeatTime(1_500L, emptyList(), enabled = true, thresholdMs = 500L))
    }

    @Test
    fun `exact beat returns itself`() {
        val beats = listOf(1_000L, 2_000L)
        assertEquals(1_000L, snapToBeatTime(1_000L, beats, enabled = true, thresholdMs = 500L))
    }

    @Test
    fun `negative beat times are ignored`() {
        val beats = listOf(-100L, 1_000L)
        assertEquals(1_000L, snapToBeatTime(1_100L, beats, enabled = true, thresholdMs = 500L))
    }

    @Test
    fun `ties pick the earlier beat`() {
        val beats = listOf(1_000L, 2_000L)
        // 1_500 is exactly 500ms from both; threshold 500 -> picks earlier (1_000).
        assertEquals(1_000L, snapToBeatTime(1_500L, beats, enabled = true, thresholdMs = 500L))
    }
}
