package com.apexstudio.app.domain.model.timeline

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BeatSyncZoomTest {
    @Test
    fun `bpm grid fills the range when no beats are analysed`() {
        assertEquals(
            listOf(0L, 500L, 1_000L, 1_500L, 2_000L),
            BeatSyncZoom.beatTimes(emptyList(), bpm = 120, rangeStartMs = 0L, rangeEndMs = 2_000L)
        )
        val offset = BeatSyncZoom.beatTimes(emptyList(), bpm = 120, rangeStartMs = 1_000L, rangeEndMs = 2_600L)
        assertEquals(listOf(1_000L, 1_500L, 2_000L, 2_500L), offset)
    }

    @Test
    fun `detected beat markers win over the bpm grid`() {
        val markers = listOf(100L, 900L, 1_600L, 2_300L, 9_000L)
        assertEquals(
            listOf(900L, 1_600L, 2_300L),
            BeatSyncZoom.beatTimes(markers, bpm = 120, rangeStartMs = 500L, rangeEndMs = 2_500L)
        )
    }

    @Test
    fun `zoom in pulses peak on every beat and settle smoothly to one`() {
        val beats = BeatSyncZoom.beatTimes(emptyList(), bpm = 120, 0L, 1_000L)
        val keys = BeatSyncZoom.scaleKeyframes(0L, 1_000L, beats, BeatZoomDirection.ZOOM_IN, amount = 1.2f)

        assertEquals(listOf(0L, 300L, 500L, 800L, 1_000L), keys.map { it.timeMs })
        assertEquals(1.2f, keys.first { it.timeMs == 0L }.value, 0.0001f)
        assertEquals(1f, keys.first { it.timeMs == 300L }.value, 0.0001f)
        assertEquals(1.2f, keys.first { it.timeMs == 500L }.value, 0.0001f)
        assertEquals(1f, keys.first { it.timeMs == 800L }.value, 0.0001f)
        assertEquals(1.2f, keys.first { it.timeMs == 1_000L }.value, 0.0001f)
        assertTrue(keys.all { it.curve == Curve.SMOOTH })
        // Smoothstep quarter-way from the 1.2 peak towards the 1.0 settle.
        val quarter = Interpolator.valueAt(keys, 75L, FloatType)
        assertEquals(1.2f - 0.2f * 0.15625f, quarter, 0.0005f)
    }

    @Test
    fun `zoom out dips below one and baseline keys keep both edges steady`() {
        val beats = BeatSyncZoom.beatTimes(emptyList(), bpm = 120, 200L, 1_200L)
        assertEquals(listOf(500L, 1_000L), beats)
        val keys = BeatSyncZoom.scaleKeyframes(200L, 1_200L, beats, BeatZoomDirection.ZOOM_OUT, amount = 0.8f)

        assertEquals(200L, keys.first().timeMs)
        assertEquals(1f, keys.first().value, 0.0001f)
        assertEquals(0.8f, keys.first { it.timeMs == 500L }.value, 0.0001f)
        assertEquals(1f, keys.first { it.timeMs == 800L }.value, 0.0001f)
        assertEquals(0.8f, keys.first { it.timeMs == 1_000L }.value, 0.0001f)
        assertTrue(keys.all { it.value in 0.8f..1f })

        val lateBeats = BeatSyncZoom.beatTimes(emptyList(), bpm = 120, 0L, 1_100L)
        val lateKeys = BeatSyncZoom.scaleKeyframes(0L, 1_100L, lateBeats, BeatZoomDirection.ZOOM_IN, amount = 1.15f)
        assertEquals(1f, lateKeys.first { it.timeMs == 1_060L }.value, 0.0001f)
        assertEquals(1f, lateKeys.last().value, 0.0001f)
        assertEquals(1_060L, lateKeys.last().timeMs)
    }

    @Test
    fun `degenerate ranges and invalid amounts are bounded safely`() {
        assertTrue(BeatSyncZoom.scaleKeyframes(500L, 500L, listOf(500L), BeatZoomDirection.ZOOM_IN).isEmpty())
        assertEquals(BeatSyncZoom.DEFAULT_ZOOM_IN, BeatSyncZoom.amountFor(BeatZoomDirection.ZOOM_IN, Float.NaN), 0f)
        assertEquals(4f, BeatSyncZoom.amountFor(BeatZoomDirection.ZOOM_IN, 99f), 0f)
        assertEquals(BeatSyncZoom.DEFAULT_ZOOM_OUT, BeatSyncZoom.amountFor(BeatZoomDirection.ZOOM_OUT, -3f), 0f)
        val keys = BeatSyncZoom.scaleKeyframes(0L, 1_000L, listOf(0L), BeatZoomDirection.ZOOM_OUT)
        assertTrue(keys.all { it.value.isFinite() })
        assertEquals(0.88f, keys.first().value, 0.0001f)
        assertEquals(1f, keys.last().value, 0.0001f)
    }
}
