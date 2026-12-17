package com.apexstudio.app.data.export

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TransitionPlaybackStallTest {
    @Test
    fun `frozen position while playing is a stall`() {
        assertTrue(
            transitionPlaybackStalled(
                lastPositionMs = 3_010L, positionMs = 3_010L,
                lastAdvanceAtMs = 0L, nowMs = 2_500L,
                isPlaying = true, ended = false
            )
        )
    }

    @Test
    fun `advancing paused or ended is not a stall`() {
        assertFalse(
            transitionPlaybackStalled(3_010L, 3_510L, 0L, 10_000L, isPlaying = true, ended = false)
        )
        assertFalse(
            transitionPlaybackStalled(3_010L, 3_010L, 0L, 10_000L, isPlaying = false, ended = false)
        )
        assertFalse(
            transitionPlaybackStalled(3_010L, 3_010L, 0L, 10_000L, isPlaying = true, ended = true)
        )
        assertFalse(
            transitionPlaybackStalled(3_010L, 3_010L, 0L, 1_000L, isPlaying = true, ended = false)
        )
    }
}
