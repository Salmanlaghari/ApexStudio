package com.apexstudio.app.data.export

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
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

class TransitionStallTrackerTest {
    @Test
    fun `frozen while playing gives RESEEK at 1250ms then FAILOVER at 2500ms`() {
        val tracker = TransitionStallTracker()
        // First sample at t=0, pos=1000
        assertEquals(TransitionStallRecovery.NONE, tracker.onSample(1000, 0, true, false))
        // Frozen, 250ms increments, threshold 1200ms
        assertEquals(TransitionStallRecovery.NONE, tracker.onSample(1000, 250, true, false))
        assertEquals(TransitionStallRecovery.NONE, tracker.onSample(1000, 500, true, false))
        assertEquals(TransitionStallRecovery.NONE, tracker.onSample(1000, 750, true, false))
        assertEquals(TransitionStallRecovery.NONE, tracker.onSample(1000, 1000, true, false))
        // At 1250ms elapsed, first stall = RESEEK (maxReseeks=1)
        assertEquals(TransitionStallRecovery.RESEEK, tracker.onSample(1000, 1250, true, false))
        // Window resets after RESEEK; elapsed < 1200 -> NONE
        assertEquals(TransitionStallRecovery.NONE, tracker.onSample(1000, 1500, true, false))
        assertEquals(TransitionStallRecovery.NONE, tracker.onSample(1000, 1750, true, false))
        assertEquals(TransitionStallRecovery.NONE, tracker.onSample(1000, 2000, true, false))
        assertEquals(TransitionStallRecovery.NONE, tracker.onSample(1000, 2250, true, false))
        // At 2500ms (1250 since reset) -> FAILOVER (consecutiveStalls=1 not < maxReseeks)
        assertEquals(TransitionStallRecovery.FAILOVER, tracker.onSample(1000, 2500, true, false))
    }

    @Test
    fun `creep 1ms per 250ms for 10s gives FAILOVER bounded by 2500ms`() {
        val tracker = TransitionStallTracker()
        var pos = 1000L
        var now = 0L
        var failoverAt = -1L
        // First sample
        tracker.onSample(pos, now, true, false)
        for (i in 1..40) { // 10s / 250ms = 40 steps
            now += 250
            pos += 1 // creep 1ms per poll
            val r = tracker.onSample(pos, now, true, false)
            if (r == TransitionStallRecovery.FAILOVER && failoverAt == -1L) {
                failoverAt = now
            }
        }
        assertTrue("FAILOVER must occur", failoverAt != -1L)
        assertTrue("FAILOVER must be bounded (≤2500ms)", failoverAt <= 2500)
    }

    @Test
    fun `bounded reseek maxReseeks 1 stall reseeks then tiny advance frozen fails over`() {
        val tracker = TransitionStallTracker(maxReseeks = 1)
        // First sample
        assertEquals(TransitionStallRecovery.NONE, tracker.onSample(1000, 0, true, false))
        // Frozen, threshold 1200ms -> first stall = RESEEK at 1250ms
        assertEquals(TransitionStallRecovery.NONE, tracker.onSample(1000, 250, true, false))
        assertEquals(TransitionStallRecovery.NONE, tracker.onSample(1000, 500, true, false))
        assertEquals(TransitionStallRecovery.NONE, tracker.onSample(1000, 750, true, false))
        assertEquals(TransitionStallRecovery.NONE, tracker.onSample(1000, 1000, true, false))
        assertEquals(TransitionStallRecovery.RESEEK, tracker.onSample(1000, 1250, true, false))
        // Tiny advance +10ms, then frozen again; window resets at 1250
        assertEquals(TransitionStallRecovery.NONE, tracker.onSample(1010, 1500, true, false))
        assertEquals(TransitionStallRecovery.NONE, tracker.onSample(1010, 1750, true, false))
        assertEquals(TransitionStallRecovery.NONE, tracker.onSample(1010, 2000, true, false))
        assertEquals(TransitionStallRecovery.NONE, tracker.onSample(1010, 2250, true, false))
        // At now=2500, elapsed=1250 (since window reset at 1250), advance=0 -> FAILOVER
        assertEquals(TransitionStallRecovery.FAILOVER, tracker.onSample(1010, 2500, true, false))
    }

    @Test
    fun `healthy resets episode maxReseeks 1 stall reseeks healthy advance reseeks again not failover`() {
        val tracker = TransitionStallTracker(maxReseeks = 1)
        // First sample
        assertEquals(TransitionStallRecovery.NONE, tracker.onSample(1000, 0, true, false))
        // Frozen, threshold 1200ms -> NONE until 1000ms
        for (t in 250..1000 step 250) {
            assertEquals(TransitionStallRecovery.NONE, tracker.onSample(1000, t.toLong(), true, false))
        }
        // At 1250ms elapsed -> RESEEK
        assertEquals(TransitionStallRecovery.RESEEK, tracker.onSample(1000, 1250, true, false))
        // Healthy realtime advance: 16 steps of +250ms/+250pos (pos 1000->5000, now 1250->5250)
        var pos = 1000L
        var now = 1250L
        for (i in 1..16) { // 16 * 250ms = 4000ms
            now += 250
            pos += 250 // realtime advance
            assertEquals(TransitionStallRecovery.NONE, tracker.onSample(pos, now, true, false))
        }
        // Now at pos=5000, now=5250. Episode cleared. Freeze again -> RESEEK (not FAILOVER)
        for (t in 5500..7000 step 250) {
            val r = tracker.onSample(5000, t.toLong(), true, false)
            if (r != TransitionStallRecovery.NONE) {
                assertEquals(TransitionStallRecovery.RESEEK, r)
                return
            }
        }
        fail("Expected RESEEK after healthy reset")
    }

    @Test
    fun `resetWindow preserves consecutive stalls so second stall fails over`() {
        val tracker = TransitionStallTracker(maxReseeks = 1)
        assertEquals(TransitionStallRecovery.NONE, tracker.onSample(1000, 0, true, false))
        assertEquals(TransitionStallRecovery.NONE, tracker.onSample(1000, 1000, true, false))
        assertEquals(TransitionStallRecovery.RESEEK, tracker.onSample(1000, 1250, true, false))
        tracker.resetWindow()
        // Fresh window; consecutive stalls preserved (1)
        assertEquals(TransitionStallRecovery.NONE, tracker.onSample(1250, 1500, true, false))
        assertEquals(TransitionStallRecovery.NONE, tracker.onSample(1250, 2500, true, false))
        // Elapsed 1250 >= threshold; consecutiveStalls=1 not < maxReseeks -> FAILOVER
        assertEquals(TransitionStallRecovery.FAILOVER, tracker.onSample(1250, 2750, true, false))
    }

    @Test
    fun `healthy realtime playback always NONE, paused NONE, ended NONE`() {
        val tracker = TransitionStallTracker()
        // Realtime playing
        assertEquals(TransitionStallRecovery.NONE, tracker.onSample(1000, 0, true, false))
        for (i in 1..20) {
            val now = i * 250L
            val pos = 1000 + now
            assertEquals(TransitionStallRecovery.NONE, tracker.onSample(pos, now, true, false))
        }
        // Paused
        assertEquals(TransitionStallRecovery.NONE, tracker.onSample(5000, 5000, false, false))
        assertEquals(TransitionStallRecovery.NONE, tracker.onSample(5000, 5250, false, false))
        // Resume (tracker recreated in watchdog, but test here: ended=true)
        val tracker2 = TransitionStallTracker()
        assertEquals(TransitionStallRecovery.NONE, tracker2.onSample(1000, 0, true, true))
        assertEquals(TransitionStallRecovery.NONE, tracker2.onSample(1000, 250, true, true))
    }

    @Test
    fun `termination loop maxReseeks 2 frozen 60s reseeks at most twice then fails over`() {
        val tracker = TransitionStallTracker(maxReseeks = 2)
        assertEquals(TransitionStallRecovery.NONE, tracker.onSample(1000, 0, true, false))
        var reseekCount = 0
        var failoverSeen = false
        // 60s at 250ms = 240 samples after first
        for (i in 1..240) {
            val now = i * 250L
            val r = tracker.onSample(1000, now, true, false)
            if (r == TransitionStallRecovery.RESEEK) reseekCount++
            if (r == TransitionStallRecovery.FAILOVER) {
                failoverSeen = true
                break
            }
        }
        assertTrue("RESEEK decisions ≤ 2", reseekCount <= 2)
        assertTrue("FAILOVER eventually returned", failoverSeen)
    }
}
