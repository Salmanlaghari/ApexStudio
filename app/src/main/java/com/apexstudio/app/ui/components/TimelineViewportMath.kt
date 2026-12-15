package com.apexstudio.app.ui.components

import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/** Base timeline scale at 1x zoom, in dp per second. */
internal const val TIMELINE_BASE_SECOND_WIDTH_DP: Float = 54f

private val TIMELINE_RULER_LABEL_STEPS_SECONDS = intArrayOf(
    1, 2, 5, 10, 15, 30, 60, 120, 300, 600, 900, 1_800, 3_600, 7_200,
    14_400, 28_800, 43_200, 86_400
)

/** Pick a readable ruler interval while preserving the current cadence at normal/high zoom. */
internal fun timelineRulerLabelStepSeconds(
    secondWidthDp: Float,
    labelWidthDp: Float,
    labelGapDp: Float = 2f
): Int {
    val baselineStep = if (secondWidthDp >= 180f) 1 else 2
    if (!secondWidthDp.isFinite() || secondWidthDp <= 0f || !labelWidthDp.isFinite()) {
        return baselineStep
    }

    val gap = labelGapDp.takeIf { it.isFinite() && it > 0f } ?: 0f
    val requiredStep = ceil((labelWidthDp.coerceAtLeast(0f) + gap) / secondWidthDp)
        .toInt()
        .coerceAtLeast(baselineStep)
    return TIMELINE_RULER_LABEL_STEPS_SECONDS.firstOrNull { it >= requiredStep } ?: requiredStep
}

/**
 * Playhead-centric mapping (timeline overhaul T1a) — the ONE time↔scroll
 * mapping for the timeline. Content layout is:
 *
 *   [ leading pad ][ t=0 … t=duration ][ trailing pad ]
 *
 * where each pad is half the viewport width, so the viewport centre sits
 * exactly [leadingPadPx] into the content when scrolled to t=0. All
 * lengths share one unit space chosen by the caller (px at the Compose
 * call sites); [msToDp] is the time scale in that same unit per ms.
 *
 * Scroll for a playhead time: `leadingPadPx + playheadMs × msToDp −
 * viewportPx/2`, clamped to ≥ 0 (PH-6: no negative time). With the pad
 * equal to half the viewport this is exactly `playheadMs × msToDp`, and
 * at t=duration it equals the maximum scroll of the padded content, so
 * both ends of the project can sit under the fixed centre playhead
 * (PH-7/PH-8).
 */
internal fun scrollPxForPlayhead(
    playheadMs: Long,
    msToDp: Float,
    viewportPx: Int,
    leadingPadPx: Int
): Float {
    if (!msToDp.isFinite() || msToDp <= 0f || viewportPx <= 0 || leadingPadPx < 0) return 0f
    val scroll = leadingPadPx + playheadMs.coerceAtLeast(0L) * msToDp - viewportPx / 2f
    return scroll.coerceAtLeast(0f)
}

/**
 * Inverse of [scrollPxForPlayhead]: the time under the fixed centre
 * playhead for a given scroll offset. The centre sits [leadingPadPx]
 * into the content (the pad IS half the viewport by construction), so
 * the pad cancels: centre content position = scroll + pad, minus the
 * pad that precedes t=0. Result is coerced to ≥ 0 (PH-6).
 */
internal fun playheadMsAtCentre(
    scrollPx: Float,
    msToDp: Float,
    leadingPadPx: Int
): Long {
    if (!scrollPx.isFinite() || !msToDp.isFinite() || msToDp <= 0f || leadingPadPx < 0) return 0L
    // The pad appears on both sides and cancels: centre content
    // position is scroll + pad (pad == half the viewport), and the
    // time axis starts pad into the content — so centre time is
    // exactly scroll / msToDp. Written in full so the geometry is
    // explicit rather than assumed.
    val centreContentPx = scrollPx + leadingPadPx
    val timePx = centreContentPx - leadingPadPx
    return (timePx / msToDp).roundToLong().coerceAtLeast(0L)
}

/**
 * Time a lane scrub/fling settles at for a given scroll offset (T1b,
 * SC-1/SC-3): the playhead time is DERIVED from the scroll through the
 * same centre mapping — never stored independently — and clamped to
 * the project duration so a fling past the end settles at the end
 * (PH-6/PH-8), never beyond it.
 *
 * [leadingPadPx] is accepted for symmetry with the rest of the
 * mapping API even though it cancels inside [playheadMsAtCentre]
 * (the pad IS half the viewport, so centre time = scroll ÷ scale);
 * keeping it in the signature makes every call site state the full
 * mapping inputs and guards against a future pad ≠ ½-viewport change
 * silently breaking the derivation.
 */
internal fun scrubMsForScroll(
    scrollPx: Float,
    msToDp: Float,
    leadingPadPx: Int,
    durationMs: Long
): Long {
    if (durationMs <= 0L) return 0L
    return playheadMsAtCentre(scrollPx, msToDp, leadingPadPx)
        .coerceIn(0L, durationMs)
}

/**
 * Scroll after a pinch zoom that keeps the PLAYHEAD time invariant
 * (ZM-2): zoom is anchored on the playhead, never on the pinch centroid,
 * so [oldZoom] does not enter the result — it is part of the signature
 * so the pinch path (and its tests) state the before/after pair
 * explicitly. Operates in dp space (the 54 dp/s base scale); callers
 * convert the result to px with the display density. [viewportPx] and
 * [leadingPadPx] are dp-valued here for the same reason.
 */
internal fun anchoredZoomScroll(
    oldZoom: Float,
    newZoom: Float,
    playheadMs: Long,
    viewportPx: Int,
    leadingPadPx: Int
): Float {
    if (!oldZoom.isFinite() || !newZoom.isFinite() || oldZoom <= 0f || newZoom <= 0f) return 0f
    val newMsToDp = TIMELINE_BASE_SECOND_WIDTH_DP * newZoom / 1000f
    return scrollPxForPlayhead(playheadMs, newMsToDp, viewportPx, leadingPadPx)
}

/**
 * Return the horizontal scroll that keeps the timeline time under a moving pinch centroid fixed.
 * If [oldZoom] and [newZoom] are equal, this is pure two-finger panning; otherwise it anchors zoom.
 */
internal fun timelineScrollForCentroid(
    currentScrollPx: Int,
    previousCentroidX: Float,
    centroidX: Float,
    oldZoom: Float,
    newZoom: Float,
    density: Float
): Int {
    if (!oldZoom.isFinite() || !newZoom.isFinite() || !density.isFinite() ||
        oldZoom <= 0f || newZoom <= 0f || density <= 0f
    ) return currentScrollPx.coerceAtLeast(0)

    val oldMsToPx = (54f * oldZoom / 1000f) * density
    val newMsToPx = (54f * newZoom / 1000f) * density
    if (oldMsToPx <= 0f || newMsToPx <= 0f) return currentScrollPx.coerceAtLeast(0)
    val timeAtPreviousCentroidMs = (currentScrollPx + previousCentroidX) / oldMsToPx
    return (timeAtPreviousCentroidMs * newMsToPx - centroidX).roundToInt().coerceAtLeast(0)
}

/**
 * Frame-smoothed playback scroll (Prince, 15 Dec 2026: timeline
 * premium smooth, CapCut jaisi). Position flow ~30Hz par aata hai;
 * har emission par instant scrollTo se tracks step-step chalte thay
 * 60/120Hz screen par. Ab har display frame par current scroll
 * target ki taraf critically-damped lerp se badhta hai — kabhi
 * overshoot nahi, bara jump (seek) foran snap.
 */
internal object TimelineSmoothScrollMath {
    /** Smoothing time constant; chhota = target ke qareeb. */
    const val TAU_MS: Float = 50f
    /** Is se bara farq seek/jump hai — snap, glide nahi. */
    const val SNAP_PX: Int = 600

    fun smoothedScroll(currentPx: Int, targetPx: Int, dtMs: Long): Int {
        val delta = targetPx - currentPx
        if (delta == 0) return targetPx
        if (kotlin.math.abs(delta) >= SNAP_PX) return targetPx
        if (dtMs <= 0L) return currentPx
        val factor = 1f - kotlin.math.exp(-dtMs.toFloat() / TAU_MS)
        val step = (delta * factor).roundToInt()
        // Kam se kam 1px aage taake chhota farq atak na jaye.
        val moved = if (step == 0) currentPx + if (delta > 0) 1 else -1
        else currentPx + step
        return if (delta > 0) minOf(moved, targetPx) else maxOf(moved, targetPx)
    }
}
