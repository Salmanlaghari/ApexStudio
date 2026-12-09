package com.apexstudio.app.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Test

/** T2b (MV-5/TR-11/MS-4): pure snap resolver, thresholds, haptics, auto-scroll. */
class TimelineSnapMathTest {

    private fun edge(timeMs: Long) = SnapTarget(timeMs, SnapTargetKind.CLIP_EDGE)
    private fun playhead(timeMs: Long) = SnapTarget(timeMs, SnapTargetKind.PLAYHEAD)

    @Test
    fun picksNearestTargetWithinThreshold() {
        val targets = listOf(edge(1_000L), edge(2_000L), playhead(5_000L))
        val result = resolveSnap(1_850L, targets, thresholdMs = 300L)
        assertEquals(2_000L, result?.snappedMs)
        assertEquals(SnapTargetKind.CLIP_EDGE, result?.target?.kind)
    }

    @Test
    fun returnsNullOutsideThreshold() {
        val targets = listOf(edge(1_000L), edge(2_000L))
        assertNull(resolveSnap(1_400L, targets, thresholdMs = 300L))
        assertNull(resolveSnap(500L, emptyList(), thresholdMs = 300L))
    }

    @Test
    fun thresholdBoundaryIsInclusive() {
        val result = resolveSnap(700L, listOf(edge(1_000L)), thresholdMs = 300L)
        assertEquals(1_000L, result?.snappedMs)
    }

    @Test
    fun negativeThresholdNeverSnaps() {
        assertNull(resolveSnap(1_000L, listOf(edge(1_000L)), thresholdMs = -1L))
    }

    @Test
    fun negativeTargetsAreIgnored() {
        assertNull(resolveSnap(0L, listOf(edge(-500L)), thresholdMs = 1_000L))
    }

    @Test
    fun tieBreakPrefersEarlierTimeAtEqualDistance() {
        // Candidate exactly between two edges: deterministic earlier win,
        // regardless of list order.
        val forward = resolveSnap(1_500L, listOf(edge(1_000L), edge(2_000L)), 600L)
        val reversed = resolveSnap(1_500L, listOf(edge(2_000L), edge(1_000L)), 600L)
        assertEquals(1_000L, forward?.snappedMs)
        assertEquals(1_000L, reversed?.snappedMs)
    }

    @Test
    fun tieBreakPrefersPlayheadOverEdgeAtSameTime() {
        val targets = listOf(edge(1_000L), playhead(1_000L))
        val result = resolveSnap(1_100L, targets, 300L)
        assertEquals(SnapTargetKind.PLAYHEAD, result?.target?.kind)
    }

    @Test
    fun moveSnapPinsStartEdgeWhenItIsNearest() {
        val targets = listOf(edge(3_000L), edge(9_000L))
        val result = resolveMoveSnap(rawStartMs = 2_900L, spanMs = 2_000L, targets, 300L)
        assertEquals(3_000L, result?.snappedStartMs)
        assertEquals(SnapEdge.START, result?.edge)
    }

    @Test
    fun moveSnapPinsEndEdgeWhenItIsNearest() {
        val targets = listOf(edge(3_000L), edge(9_000L))
        // Start 6950 (dist 3950 to 3000 / 2050 to 9000), end 8950 (dist 50).
        val result = resolveMoveSnap(rawStartMs = 6_950L, spanMs = 2_000L, targets, 300L)
        assertEquals(7_000L, result?.snappedStartMs)
        assertEquals(SnapEdge.END, result?.edge)
        assertEquals(9_000L, result?.target?.timeMs)
    }

    @Test
    fun moveSnapReturnsNullWhenBothEdgesOutsideThreshold() {
        val targets = listOf(edge(3_000L))
        assertNull(resolveMoveSnap(rawStartMs = 5_000L, spanMs = 1_000L, targets, 300L))
    }

    @Test
    fun moveSnapNeverReturnsNegativeStart() {
        // End edge (2100) is nearest the 1900 target; pinning it would put
        // the start at -100, so that pin must NOT be reported (the clip's
        // end would land at spanMs, not on the target). The start edge is
        // also within this (deliberately huge) threshold, so the honest
        // fallback is the start-edge pin onto the same target.
        val result = resolveMoveSnap(rawStartMs = 100L, spanMs = 2_000L, listOf(edge(1_900L)), 2_000L)
        assertEquals(SnapEdge.START, result?.edge)
        assertEquals(1_900L, result?.snappedStartMs)
        assertTrue((result?.snappedStartMs ?: -1L) >= 0L)
    }

    @Test
    fun moveSnapReturnsNullWhenOnlyEndPinWouldBeNegative() {
        // Only the end edge (2100) is within threshold of the 1900 target
        // (start edge is 1800 away, threshold 300); pinning it would put
        // the start at -100, so there is no honest snap at all.
        val result = resolveMoveSnap(rawStartMs = 100L, spanMs = 2_000L, listOf(edge(1_900L)), 300L)
        assertNull(result)
    }

    @Test
    fun buildTargetsDedupesByTimeKeepingHighestPriorityKind() {
        val targets = buildSnapTargets(
            edges = listOf(0L, 1_000L, 2_000L),
            playheadMs = 1_000L,
            markersMs = listOf(2_000L, 3_000L),
            beatsMs = listOf(4_000L),
            includeBeats = true,
            durationMs = 8_000L
        )
        val byTime = targets.associateBy { it.timeMs }
        assertEquals(SnapTargetKind.PLAYHEAD, byTime[1_000L]?.kind)
        assertEquals(SnapTargetKind.CLIP_EDGE, byTime[2_000L]?.kind)
        assertEquals(SnapTargetKind.MARKER, byTime[3_000L]?.kind)
        assertEquals(SnapTargetKind.BEAT, byTime[4_000L]?.kind)
        // t=0 is also a clip edge here, and CLIP_EDGE outranks
        // PROJECT_START at the same time.
        assertEquals(SnapTargetKind.CLIP_EDGE, byTime[0L]?.kind)
        assertEquals(SnapTargetKind.PROJECT_END, byTime[8_000L]?.kind)
        assertEquals(6, targets.size)
        // Without an edge at t=0, the project start is offered as itself.
        val noEdgeAtZero = buildSnapTargets(
            edges = listOf(500L), playheadMs = 9_999L, markersMs = emptyList(),
            beatsMs = emptyList(), includeBeats = false, durationMs = 8_000L
        )
        assertEquals(
            SnapTargetKind.PROJECT_START,
            noEdgeAtZero.associateBy { it.timeMs }[0L]?.kind
        )
    }

    @Test
    fun buildTargetsSkipsBeatsWhenNotIncluded() {
        val targets = buildSnapTargets(
            edges = emptyList(), playheadMs = 500L, markersMs = emptyList(),
            beatsMs = listOf(4_000L), includeBeats = false, durationMs = 8_000L
        )
        assertTrue(targets.none { it.kind == SnapTargetKind.BEAT })
    }

    @Test
    fun thresholdScalesWithZoom() {
        // 54 dp/s (zoom 1): 12dp = ~222ms. 540 dp/s (zoom 10): ~22ms.
        assertEquals(222L, snapThresholdMsFromDp(msToDp = 0.054f))
        assertEquals(22L, snapThresholdMsFromDp(msToDp = 0.54f))
        assertEquals(1L, snapThresholdMsFromDp(msToDp = 0f))
        assertEquals(1L, snapThresholdMsFromDp(msToDp = Float.NaN))
    }

    @Test
    fun hapticEventsFireOnEngageChangeAndDisengageOnly() {
        assertEquals(SnapHapticEvent.ENGAGE, snapHapticEvent(null, "a"))
        assertEquals(SnapHapticEvent.CHANGE, snapHapticEvent("a", "b"))
        assertEquals(SnapHapticEvent.DISENGAGE, snapHapticEvent("a", null))
        assertEquals(SnapHapticEvent.NONE, snapHapticEvent("a", "a"))
        assertEquals(SnapHapticEvent.NONE, snapHapticEvent(null, null))
    }

    @Test
    fun hapticTrackerDoesNotRetickWhileHoldingOneTarget() {
        val tracker = SnapHapticTracker()
        val target = SnapResult(1_000L, edge(1_000L))
        assertTrue(tracker.onSnapResult(target))
        assertFalse(tracker.onSnapResult(target))
        assertTrue(tracker.onSnapResult(null))
        assertFalse(tracker.onSnapResult(null))
        tracker.reset()
        assertTrue(tracker.onSnapResult(target))
    }

    @Test
    fun autoScrollIsZeroOutsideHotZones() {
        assertEquals(0f, edgeAutoScrollVelocityPxPerSec(500f, 1_000, 100f, 600f), 0.001f)
        assertEquals(0f, edgeAutoScrollVelocityPxPerSec(100f, 1_000, 100f, 600f), 0.001f)
        assertEquals(0f, edgeAutoScrollVelocityPxPerSec(900f, 1_000, 100f, 600f), 0.001f)
    }

    @Test
    fun autoScrollRampsWithProximity() {
        // Halfway into the left zone: half speed, toward the start.
        assertEquals(-300f, edgeAutoScrollVelocityPxPerSec(50f, 1_000, 100f, 600f), 0.001f)
        // At the very edge: full speed.
        assertEquals(-600f, edgeAutoScrollVelocityPxPerSec(0f, 1_000, 100f, 600f), 0.001f)
        assertEquals(600f, edgeAutoScrollVelocityPxPerSec(1_000f, 1_000, 100f, 600f), 0.001f)
        assertEquals(300f, edgeAutoScrollVelocityPxPerSec(950f, 1_000, 100f, 600f), 0.001f)
    }

    @Test
    fun autoScrollVelocityCapsBeyondViewportEdges() {
        // Pointer events keep tracking outside the viewport during a
        // drag: overshoot past either edge must cap at the peak speed,
        // never exceed it (the left branch already coerced its input;
        // the right branch must clamp its fraction to 1.0).
        assertEquals(600f, edgeAutoScrollVelocityPxPerSec(1_200f, 1_000, 100f, 600f), 0.001f)
        assertEquals(600f, edgeAutoScrollVelocityPxPerSec(5_000f, 1_000, 100f, 600f), 0.001f)
        assertEquals(-600f, edgeAutoScrollVelocityPxPerSec(-200f, 1_000, 100f, 600f), 0.001f)
    }

    @Test
    fun autoScrollHandlesInvalidGeometry() {
        assertEquals(0f, edgeAutoScrollVelocityPxPerSec(0f, 0, 100f, 600f), 0.001f)
        assertEquals(0f, edgeAutoScrollVelocityPxPerSec(Float.NaN, 1_000, 100f, 600f), 0.001f)
        assertEquals(0f, edgeAutoScrollVelocityPxPerSec(0f, 1_000, 0f, 600f), 0.001f)
    }

    @Test
    fun dragOffsetBookkeepingAddsConsumedScroll() {
        assertEquals(150f, dragOffsetAfterAutoScroll(100f, 50f), 0.001f)
        assertEquals(50f, dragOffsetAfterAutoScroll(100f, -50f), 0.001f)
        assertEquals(100f, dragOffsetAfterAutoScroll(100f, 0f), 0.001f)
    }
}
