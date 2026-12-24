package com.apexstudio.app.ui.components

import com.apexstudio.app.data.text.TextAnimEngine
import com.apexstudio.app.domain.model.TextOverlay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pure logic mirrored from the timeline text handle drag. */
private class TextTrimHarness(
    val baseStartMs: Long,
    val baseEndMs: Long,
    val timelineEndMs: Long,
    val msToDp: Float = 1f,
    val density: Float = 1f
) {
    var startMs = baseStartMs
    var endMs = baseEndMs
    val base = Pair(baseStartMs, baseEndMs)

    /** Mirrors handle.applyTextDrag for [isStart]. */
    fun drag(isStart: Boolean, deltaPx: Float, snapTargets: List<SnapTarget> = emptyList(), thresholdMs: Long = 100L) {
        val deltaMs = sourceTrimDeltaToMs(deltaPx, msToDp, density)
        if (isStart) startMs = (base.first + deltaMs).coerceIn(0L, base.second - 1L)
        else endMs = (base.second + deltaMs).coerceIn(base.first + 1L, timelineEndMs)
        val candidate = if (isStart) startMs else endMs
        val snap = resolveSnap(candidate, snapTargets, thresholdMs)
        if (snap != null) {
            if (isStart) startMs = snap.snappedMs.coerceIn(0L, base.second - 1L)
            else endMs = snap.snappedMs.coerceIn(base.first + 1L, timelineEndMs)
        }
    }

    fun commit(): Pair<Long, Long> {
        val s = startMs.coerceIn(0L, timelineEndMs - 1L)
        val e = endMs.coerceIn(s + 1L, timelineEndMs)
        return s to e
    }
}

class TextTrimDragTest {
    private val targets = listOf(
        SnapTarget(1_000L, SnapTargetKind.PLAYHEAD, "playhead"),
        SnapTarget(3_000L, SnapTargetKind.PLAYHEAD, "playhead2"),
    )

    @Test fun dragStartEdgeLengthenMovesStartEarlier() {
        val h = TextTrimHarness(baseStartMs = 1_000L, baseEndMs = 5_000L, timelineEndMs = 10_000L)
        // Pull start earlier by 500ms.
        h.drag(isStart = true, deltaPx = -500f)
        val (s, e) = h.commit()
        assertEquals(500L, s)
        assertEquals(5_000L, e)
        assertEquals(4_500L, e - s)
    }

    @Test fun dragEndEdgeLengthenMovesEndLater() {
        val h = TextTrimHarness(baseStartMs = 1_000L, baseEndMs = 5_000L, timelineEndMs = 10_000L)
        h.drag(isStart = false, deltaPx = 500f)
        val (s, e) = h.commit()
        assertEquals(1_000L, s)
        assertEquals(5_500L, e)
        assertEquals(4_500L, e - s)
    }

    @Test fun startEdgeClampsNotBeforeZero() {
        val h = TextTrimHarness(baseStartMs = 100L, baseEndMs = 5_000L, timelineEndMs = 10_000L)
        h.drag(isStart = true, deltaPx = -10_000f)
        val (s, _) = h.commit()
        assertEquals(0L, s)
        assertTrue(h.commit().first >= 0L)
    }

    @Test fun endEdgeClampsNotPastTimeline() {
        val h = TextTrimHarness(baseStartMs = 1_000L, baseEndMs = 9_900L, timelineEndMs = 10_000L)
        h.drag(isStart = false, deltaPx = 10_000f)
        val (_, e) = h.commit()
        assertEquals(10_000L, e)
    }

    @Test fun snapToPlayheadOnStartEdge() {
        val h = TextTrimHarness(baseStartMs = 1_000L, baseEndMs = 5_000L, timelineEndMs = 10_000L)
        h.drag(isStart = true, deltaPx = -300f, snapTargets = targets, thresholdMs = 100L)
        val (s, _) = h.commit()
        // Drag to ~700ms; snap to 1000ms playhead within 100ms? 300ms off, so no snap.
        assertTrue(s == 700L)
    }

    @Test fun snapPlayheadWithinThreshold() {
        val h = TextTrimHarness(baseStartMs = 1_000L, baseEndMs = 5_000L, timelineEndMs = 10_000L)
        h.drag(isStart = true, deltaPx = -100f, snapTargets = targets, thresholdMs = 150L)
        // start = 900ms, 100ms from 1000ms playhead -> snaps to 1000ms.
        val (s, _) = h.commit()
        assertEquals(1_000L, s)
    }

    @Test fun minDurationKeepsNonEmpty() {
        val h = TextTrimHarness(baseStartMs = 2_000L, baseEndMs = 2_001L, timelineEndMs = 10_000L)
        h.drag(isStart = false, deltaPx = 1_000f)
        val (s, e) = h.commit()
        assertTrue("end must stay > start", e > s)
    }
}

class TextAnimExactValuesTest {
    private fun overlay(animationType: String, endMs: Long = 5000L, outro: String = "NONE", outroDur: Long = 600L) =
        TextOverlay(id = "t", text = "Hi", animationType = animationType, animationDurationMs = 800L,
            startMs = 0L, endMs = endMs, outroAnimationType = outro, outroAnimationDurationMs = outroDur)

    @Test fun popSpringExactAtEndSettlesToOne() {
        val o = overlay("POP_SPRING")
        val s = TextAnimEngine.compute(o, 800L)
        assertEquals(1f, s.scaleX, 0.001f)
        assertEquals(1f, s.scaleY, 0.001f)
        assertEquals(1f, s.alpha, 0.001f)
    }

    @Test fun popSpringOvershootsBetweenStartAndEnd() {
        val o = overlay("POP_SPRING")
        val start = TextAnimEngine.compute(o, 0L)
        val mid = TextAnimEngine.compute(o, 230L)
        val end = TextAnimEngine.compute(o, 800L)
        assertTrue("overshoot > 1", mid.scaleX > 1f)
        assertTrue("starts small", start.scaleX < mid.scaleX)
        assertTrue("ends at 1", end.scaleX == 1f)
    }

    @Test fun fadeOutAlphaRampsDownNearEnd() {
        val o = overlay("NONE", outro = "FADE_OUT", outroDur = 600L)
        assertEquals(1f, TextAnimEngine.compute(o, 4000L).alpha, 0.001f)
        val mid = TextAnimEngine.compute(o, 4700L).alpha
        assertTrue("mid fade", mid > 0f && mid < 1f)
        assertEquals(0f, TextAnimEngine.compute(o, 5000L).alpha, 0.01f)
    }
}