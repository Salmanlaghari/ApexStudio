package com.apexstudio.app.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TimelineViewportMathTest {
    @Test
    fun `two-finger translation pans without changing zoom`() {
        val scroll = timelineScrollForCentroid(
            currentScrollPx = 1_000,
            previousCentroidX = 200f,
            centroidX = 250f,
            oldZoom = 1f,
            newZoom = 1f,
            density = 1f
        )

        assertEquals(950, scroll)
    }

    @Test
    fun `pinch keeps the same timeline point beneath the moving centroid`() {
        val scroll = timelineScrollForCentroid(
            currentScrollPx = 200,
            previousCentroidX = 150f,
            centroidX = 180f,
            oldZoom = 1f,
            newZoom = 2f,
            density = 1f
        )

        assertEquals(520, scroll)
    }

    @Test
    fun `successive pinch samples keep the same timeline time under the centroid`() {
        val firstScroll = timelineScrollForCentroid(
            currentScrollPx = 500,
            previousCentroidX = 200f,
            centroidX = 210f,
            oldZoom = 1f,
            newZoom = 1.2f,
            density = 1f
        )
        val secondScroll = timelineScrollForCentroid(
            currentScrollPx = firstScroll,
            previousCentroidX = 210f,
            centroidX = 230f,
            oldZoom = 1.2f,
            newZoom = 1.5f,
            density = 1f
        )

        assertEquals(820, secondScroll)
        assertEquals(
            (500f + 200f) / 54f,
            (secondScroll + 230f) / (54f * 1.5f),
            0.02f
        )
    }

    @Test
    fun `minimum zoom expands ruler label interval enough to avoid overlap`() {
        val secondWidthDp = 54f * 0.01f
        val labelWidthDp = 27f
        val stepSeconds = timelineRulerLabelStepSeconds(secondWidthDp, labelWidthDp)

        assertEquals(60, stepSeconds)
        assertTrue(stepSeconds * secondWidthDp >= labelWidthDp + 2f)
    }

    @Test
    fun `ruler keeps compact cadence at normal and frame-level zoom`() {
        assertEquals(2, timelineRulerLabelStepSeconds(secondWidthDp = 54f, labelWidthDp = 27f))
        assertEquals(1, timelineRulerLabelStepSeconds(secondWidthDp = 180f, labelWidthDp = 27f))
    }

    @Test
    fun `invalid scale does not produce a negative scroll`() {
        assertEquals(0, timelineScrollForCentroid(0, 50f, 90f, 0f, 1f, 1f))
    }

    // ---- T1a playhead-centric mapping ----

    @Test
    fun `playhead mapping round-trips across zooms and viewport pads`() {
        val density = 2f
        for (zoom in listOf(0.01f, 0.1f, 0.5f, 1f, 2f, 3.7f, 10f)) {
            val msToPx = 54f * zoom / 1000f * density
            for (viewportPx in listOf(200, 360, 720, 1080)) {
                val pad = viewportPx / 2
                for (timeMs in listOf(0L, 1L, 500L, 5_000L, 61_000L, 600_000L)) {
                    val scroll = scrollPxForPlayhead(timeMs, msToPx, viewportPx, pad)
                    assertEquals(
                        "zoom=$zoom viewport=$viewportPx time=$timeMs",
                        timeMs,
                        playheadMsAtCentre(scroll, msToPx, pad)
                    )
                }
            }
        }
    }

    @Test
    fun `project start and end both reach the centre playhead`() {
        val viewportPx = 1080
        val pad = viewportPx / 2
        val msToPx = 54f / 1000f * 2f
        val durationMs = 120_000L

        // t=0: scroll 0 (pad == half viewport, so the pads cancel).
        assertEquals(0f, scrollPxForPlayhead(0L, msToPx, viewportPx, pad), 0.001f)
        // t=end: scroll equals the padded content's max scroll
        // (duration + 2*pad - viewport = duration at this scale).
        val endScroll = scrollPxForPlayhead(durationMs, msToPx, viewportPx, pad)
        assertEquals(durationMs * msToPx, endScroll, 0.01f)
        assertEquals(durationMs, playheadMsAtCentre(endScroll, msToPx, pad))
    }

    @Test
    fun `playhead mapping clamps at zero and rejects invalid input`() {
        assertEquals(0f, scrollPxForPlayhead(-5_000L, 0.054f, 720, 360), 0.001f)
        assertEquals(0L, playheadMsAtCentre(-100f, 0.054f, 360))
        assertEquals(0f, scrollPxForPlayhead(1_000L, 0f, 720, 360), 0.001f)
        assertEquals(0f, scrollPxForPlayhead(1_000L, Float.NaN, 720, 360), 0.001f)
        assertEquals(0f, scrollPxForPlayhead(1_000L, 0.054f, 0, 360), 0.001f)
        assertEquals(0L, playheadMsAtCentre(100f, 0f, 360))
        assertEquals(0L, playheadMsAtCentre(Float.NaN, 0.054f, 360))
    }

    @Test
    fun `anchored zoom keeps the playhead time invariant`() {
        val viewportDp = 360
        val pad = viewportDp / 2
        for (playheadMs in listOf(0L, 250L, 3_000L, 45_000L, 300_000L)) {
            for ((oldZoom, newZoom) in listOf(1f to 2f, 1f to 10f, 3.7f to 10f, 10f to 0.5f, 0.01f to 1f)) {
                val scroll = anchoredZoomScroll(oldZoom, newZoom, playheadMs, viewportDp, pad)
                val newMsToDp = 54f * newZoom / 1000f
                assertEquals(
                    "playhead=$playheadMs $oldZoom->$newZoom",
                    playheadMs,
                    playheadMsAtCentre(scroll, newMsToDp, pad)
                )
            }
        }
    }

    @Test
    fun `anchored zoom rejects invalid zoom values`() {
        assertEquals(0f, anchoredZoomScroll(0f, 1f, 1_000L, 360, 180), 0.001f)
        assertEquals(0f, anchoredZoomScroll(1f, Float.NaN, 1_000L, 360, 180), 0.001f)
    }

    // ---- T1b scrub unification ----

    @Test
    fun `lane scrub derives playhead time from scroll through the centre mapping`() {
        val density = 2f
        for (zoom in listOf(0.1f, 1f, 3.7f, 10f)) {
            val msToPx = 54f * zoom / 1000f * density
            val pad = 540
            val durationMs = 90_000L
            for (timeMs in listOf(0L, 250L, 7_500L, 90_000L)) {
                val scroll = scrollPxForPlayhead(timeMs, msToPx, pad * 2, pad)
                assertEquals(
                    "zoom=$zoom time=$timeMs",
                    timeMs,
                    scrubMsForScroll(scroll, msToPx, pad, durationMs)
                )
            }
        }
    }

    @Test
    fun `fling settle clamps scrub time to the project bounds`() {
        val msToPx = 54f / 1000f * 2f
        val pad = 540
        val durationMs = 60_000L
        // Overshoot past the end (fling into the trailing pad) settles
        // at the end; scroll before the start settles at 0.
        assertEquals(durationMs, scrubMsForScroll(1_000_000f, msToPx, pad, durationMs))
        assertEquals(0L, scrubMsForScroll(-250f, msToPx, pad, durationMs))
        assertEquals(0L, scrubMsForScroll(100f, 0f, pad, durationMs))
        assertEquals(0L, scrubMsForScroll(100f, msToPx, pad, 0L))
    }

    @Test
    fun `max zoom reaches the ruler frame-tick threshold`() {
        // RU-3: frame ticks draw at >= 320 dp/s; max zoom must exceed it.
        assertTrue(54f * com.apexstudio.app.presentation.state.TIMELINE_MAX_ZOOM >= 320f)
    }

    @Test
    fun `smooth scroll converges without overshoot and snaps big jumps`() {
        var current = 0
        repeat(60) {
            val next = TimelineSmoothScrollMath.smoothedScroll(current, 300, 16L)
            assertTrue(next in current..300)
            current = next
        }
        assertEquals(300, current)
        // Seek jump: glide nahi, foran snap.
        assertEquals(5000, TimelineSmoothScrollMath.smoothedScroll(0, 5000, 16L))
        // dt 0 par harkat nahi; barabar par wahi.
        assertEquals(100, TimelineSmoothScrollMath.smoothedScroll(100, 200, 0L))
        assertEquals(200, TimelineSmoothScrollMath.smoothedScroll(200, 200, 16L))
    }
}
