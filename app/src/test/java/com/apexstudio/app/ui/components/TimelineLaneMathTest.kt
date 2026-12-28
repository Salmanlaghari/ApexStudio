package com.apexstudio.app.ui.components

import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.domain.model.MediaClip
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** T4 (LN-5/MV-7): lane-row derivation + same-lane collision clamps. */
class TimelineLaneMathTest {

    private fun overlay(id: String, track: Int, startMs: Long, durMs: Long = 2_000L) =
        MediaClip(
            id = id, name = id, uri = "file:///test/$id.mp4",
            durationMs = durMs, trimEndMs = durMs,
            type = ClipType.OVERLAY, trackIndex = track, timelineOffsetMs = startMs
        )

    // --- Lane derivation -------------------------------------------------

    @Test
    fun oneRowPerTrackIndexSortedByCompositingOrder() {
        val clips = listOf(
            overlay("v5", track = 4, startMs = 0L),
            overlay("v2a", track = 1, startMs = 5_000L),
            overlay("v2b", track = 1, startMs = 1_000L),
            overlay("v3", track = 2, startMs = 0L)
        )
        val rows = overlayLaneRows(clips)
        assertEquals(listOf(1, 2, 4), rows.map { it.trackIndex })
        assertEquals(listOf("v2b", "v2a"), rows[0].clips.map { it.id })
        assertEquals(listOf("v3"), rows[1].clips.map { it.id })
        assertEquals(listOf("v5"), rows[2].clips.map { it.id })
    }

    @Test
    fun mainTrackAndNonOverlayClipsProduceNoRows() {
        val main = MediaClip(
            id = "main", name = "main", uri = "file:///main.mp4",
            durationMs = 5_000L, trimEndMs = 5_000L, type = ClipType.VIDEO, trackIndex = 0
        )
        val layerVideo = main.copy(id = "v3video", type = ClipType.VIDEO, trackIndex = 2)
        assertEquals(emptyList<OverlayLaneRow>(), overlayLaneRows(listOf(main, layerVideo)))
        assertEquals(emptyList<OverlayLaneRow>(), overlayLaneRows(emptyList()))
    }

    @Test
    fun overlayOnMainTrackIndexOrOutOfRangeIsNotLaned() {
        val stray = overlay("stray", track = 0, startMs = 0L)
        val beyond = overlay("beyond", track = 12, startMs = 0L)
        assertEquals(emptyList<OverlayLaneRow>(), overlayLaneRows(listOf(stray, beyond)))
    }

    @Test
    fun sameStartTiesKeepOriginalListOrder() {
        val clips = listOf(
            overlay("first", track = 1, startMs = 1_000L),
            overlay("second", track = 1, startMs = 1_000L)
        )
        assertEquals(listOf("first", "second"), overlayLaneRows(clips)[0].clips.map { it.id })
    }

    // --- Move clamp ------------------------------------------------------

    private val neighbours = listOf(LaneInterval(5_000L, 7_000L), LaneInterval(12_000L, 14_000L))

    @Test
    fun moveWithinGapIsUnchanged() {
        assertEquals(1_000L, clampOverlayMove(1_000L, 0L, 2_000L, neighbours))
        assertEquals(8_000L, clampOverlayMove(8_000L, 7_500L, 2_000L, neighbours))
    }

    @Test
    fun moveRightStopsAtNeighbourEdge() {
        // Span 2000 dragged right into the 5000 neighbour: stops at 3000.
        assertEquals(3_000L, clampOverlayMove(4_500L, 0L, 2_000L, neighbours))
        // Dragged far past both neighbours: still stops at the FIRST one.
        assertEquals(3_000L, clampOverlayMove(20_000L, 0L, 2_000L, neighbours))
    }

    @Test
    fun moveLeftStopsAtNeighbourEdge() {
        // Span 2000 dragged left into the 12000..14000 neighbour from 15000.
        assertEquals(14_000L, clampOverlayMove(13_000L, 15_000L, 2_000L, neighbours))
    }

    @Test
    fun moveNeverGoesNegative() {
        assertEquals(0L, clampOverlayMove(-500L, 1_000L, 2_000L, neighbours))
    }

    // --- Trim clamp ------------------------------------------------------

    @Test
    fun trimStartStopsAtPreviousNeighbourEnd() {
        // Clip occupies 8000..10000; previous neighbour ends at 7000.
        assertEquals(
            7_000L,
            clampOverlayTrimEdge(6_000L, isStartEdge = true, 8_000L, 10_000L, neighbours)
        )
        assertEquals(
            8_500L,
            clampOverlayTrimEdge(8_500L, isStartEdge = true, 8_000L, 10_000L, neighbours)
        )
    }

    @Test
    fun trimEndStopsAtNextNeighbourStart() {
        // Clip occupies 8000..10000; next neighbour starts at 12000.
        assertEquals(
            12_000L,
            clampOverlayTrimEdge(13_000L, isStartEdge = false, 8_000L, 10_000L, neighbours)
        )
        assertEquals(
            11_000L,
            clampOverlayTrimEdge(11_000L, isStartEdge = false, 8_000L, 10_000L, neighbours)
        )
    }

    @Test
    fun trimEdgesRespectMinimumSpan() {
        assertEquals(
            9_900L,
            clampOverlayTrimEdge(9_999L, isStartEdge = true, 8_000L, 10_000L, emptyList())
        )
        assertEquals(
            8_100L,
            clampOverlayTrimEdge(8_050L, isStartEdge = false, 8_000L, 10_000L, emptyList())
        )
    }

    // --- CapCut layer stack (11 Dec 2026) -------------------------------

    @Test
    fun aboveMainStackIsFrontmostOnTop() {
        // Overlay layers 1+3 and an additional video layer 2 merge into
        // one z-order above the main strip, highest (frontmost) first.
        assertEquals(listOf(3, 2, 1), capCutAboveMainStackOrder(listOf(1, 3, 2)))
        // Duplicates collapse; main (0) and out-of-range never render.
        assertEquals(listOf(2, 1), capCutAboveMainStackOrder(listOf(1, 2, 2, 0, 10, -1)))
        assertEquals(emptyList<Int>(), capCutAboveMainStackOrder(emptyList()))
    }

    @Test
    fun belowMainOrderPlacesNewestOverlaysLowerInTimeline() {
        assertEquals(listOf(1, 2, 3), overlayTimelineBelowMainOrder(listOf(3, 1, 2)))
        assertEquals(listOf(1, 2), overlayTimelineBelowMainOrder(listOf(2, 1, 2, 0, 10, -1)))
        assertEquals(emptyList<Int>(), overlayTimelineBelowMainOrder(emptyList()))
    }

    @Test
    fun laneTimeRangeLabelShowsPlacementAndLength() {
        assertEquals("0:03–0:08 · 5.0s", laneTimeRangeLabel(3_000L, 8_000L))
        assertEquals("1:05–1:20 · 15s", laneTimeRangeLabel(65_000L, 80_000L))
        assertEquals("0:00–0:02 · 2.5s", laneTimeRangeLabel(0L, 2_500L))
    }

    @Test
    fun textAnimationLabelShowsOnSegment() {
        assertNull(textLayerAnimationLabel("NONE", "NONE"))
        assertNull(textLayerAnimationLabel(null, ""))
        assertEquals("Fade in", textLayerAnimationLabel("FADE_IN", "NONE"))
        assertEquals("Fade out", textLayerAnimationLabel("NONE", "FADE_OUT"))
        assertEquals(
            "Slide up · Fade out",
            textLayerAnimationLabel("SLIDE_UP", "FADE_OUT")
        )
    }
}
