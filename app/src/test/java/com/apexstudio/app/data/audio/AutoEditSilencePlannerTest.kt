package com.apexstudio.app.data.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pure-JVM tests for the AI Auto Edit dead-pause suggestion planner. */
class AutoEditSilencePlannerTest {
    private companion object {
        const val RATE = 16_000
    }

    private fun tone(durationMs: Long, amplitude: Float = 0.5f): FloatArray =
        FloatArray((RATE * durationMs / 1000L).toInt()) { i ->
            if (i % 2 == 0) amplitude else -amplitude
        }

    private fun silence(durationMs: Long): FloatArray = FloatArray((RATE * durationMs / 1000L).toInt())

    private fun concat(vararg parts: FloatArray): FloatArray {
        val out = FloatArray(parts.sumOf { it.size })
        var at = 0
        for (part in parts) {
            part.copyInto(out, at)
            at += part.size
        }
        return out
    }

    @Test
    fun `medium sensitivity finds a long dead pause and ignores a short tail`() {
        val pcm = concat(tone(1000), silence(800), tone(1000), silence(400))
        val cuts = AutoEditSilencePlanner.plan(
            pcm, RATE, 0, 3200, AutoEditSilenceSettings(sensitivity = AutoEditSensitivity.MEDIUM)
        )
        assertEquals(1, cuts.size)
        // 80 ms edge keep on each side of the surrounding speech.
        assertTrue(cuts[0].startMs in 1000L..1150L)
        assertTrue(cuts[0].endMs in 1600L..1750L)
    }

    @Test
    fun `high sensitivity finds more pauses than low`() {
        val pcm = concat(tone(1000), silence(800), tone(1000), silence(400))
        val high = AutoEditSilencePlanner.plan(
            pcm, RATE, 0, 3200, AutoEditSilenceSettings(sensitivity = AutoEditSensitivity.HIGH)
        )
        val low = AutoEditSilencePlanner.plan(
            pcm, RATE, 0, 3200, AutoEditSilenceSettings(sensitivity = AutoEditSensitivity.LOW)
        )
        assertEquals(2, high.size)
        assertTrue(low.isEmpty())
    }

    @Test
    fun `threshold control changes whether quiet background counts as silence`() {
        // Quiet 0.01 amplitude (~ -40 dBFS) block between two loud blocks.
        val pcm = concat(tone(900), tone(600, amplitude = 0.01f), tone(900))
        val medium = AutoEditSilencePlanner.plan(
            pcm, RATE, 0, 2400, AutoEditSilenceSettings(sensitivity = AutoEditSensitivity.MEDIUM)
        )
        val high = AutoEditSilencePlanner.plan(
            pcm, RATE, 0, 2400, AutoEditSilenceSettings(sensitivity = AutoEditSensitivity.HIGH)
        )
        assertTrue("quiet block should be active at -45 dB", medium.none { it.startMs in 800L..1500L })
        assertTrue("quiet block should be silence at -38 dB", high.any { it.startMs in 800L..1050L })
    }

    @Test
    fun `manual minimum pause overrides the preset`() {
        val pcm = concat(tone(900), silence(700), tone(900))
        val defaultCut = AutoEditSilencePlanner.plan(
            pcm, RATE, 0, 2500, AutoEditSilenceSettings(sensitivity = AutoEditSensitivity.MEDIUM)
        )
        val strict = AutoEditSilencePlanner.plan(
            pcm, RATE, 0, 2500,
            AutoEditSilenceSettings(sensitivity = AutoEditSensitivity.MEDIUM, minPauseMs = 700L)
        )
        assertEquals(1, defaultCut.size)
        assertTrue(strict.isEmpty())
    }

    @Test
    fun `manual threshold overrides the preset`() {
        val pcm = concat(tone(900), silence(700), tone(900))
        val cuts = AutoEditSilencePlanner.plan(
            pcm, RATE, 0, 2500,
            AutoEditSilenceSettings(sensitivity = AutoEditSensitivity.LOW, thresholdDb = -30f, minPauseMs = 300L)
        )
        assertEquals(1, cuts.size)
    }

    @Test
    fun `pauses separated by a short sound blip merge with a larger merge gap`() {
        val pcm = concat(tone(800), silence(600), tone(50), silence(600), tone(800))
        val separate = AutoEditSilencePlanner.plan(
            pcm, RATE, 0, 2850,
            AutoEditSilenceSettings(
                sensitivity = AutoEditSensitivity.HIGH,
                minPauseMs = 300L,
                mergeGapMs = 140L
            )
        )
        val merged = AutoEditSilencePlanner.plan(
            pcm, RATE, 0, 2850,
            AutoEditSilenceSettings(
                sensitivity = AutoEditSensitivity.HIGH,
                minPauseMs = 300L,
                mergeGapMs = 250L
            )
        )
        assertEquals(2, separate.size)
        assertEquals(1, merged.size)
        assertTrue(merged[0].startMs < 900L && merged[0].endMs > 1900L)
    }

    @Test
    fun `all silence returns no cuts instead of deleting the whole clip`() {
        val cuts = AutoEditSilencePlanner.plan(
            silence(2000), RATE, 0, 2000, AutoEditSilenceSettings(sensitivity = AutoEditSensitivity.HIGH)
        )
        assertTrue(cuts.isEmpty())
    }

    @Test
    fun `empty pcm, invalid rate and empty window return no cuts`() {
        assertTrue(AutoEditSilencePlanner.plan(FloatArray(0), RATE, 0, 1000).isEmpty())
        assertTrue(AutoEditSilencePlanner.plan(tone(500), 0, 0, 500).isEmpty())
        assertTrue(AutoEditSilencePlanner.plan(tone(500), RATE, 500, 500).isEmpty())
        assertTrue(AutoEditSilencePlanner.plan(tone(500), RATE, 600, 400).isEmpty())
    }

    @Test
    fun `cuts stay inside the analysed trim window and are clip relative`() {
        // Loud + silence + loud + silence + loud, analyse only the middle 2 seconds.
        val pcm = concat(tone(1000), silence(900), tone(1000), silence(900), tone(1000))
        val cuts = AutoEditSilencePlanner.plan(
            pcm, RATE, windowStartMs = 0L, windowEndMs = 4800L,
            settings = AutoEditSilenceSettings(sensitivity = AutoEditSensitivity.MEDIUM)
        )
        assertTrue(cuts.isNotEmpty())
        assertTrue(cuts.all { it.startMs >= 0L && it.endMs <= 4800L && it.endMs > it.startMs })
        assertFalse(cuts.any { it.startMs == 0L && it.endMs >= 4700L })
    }
}
