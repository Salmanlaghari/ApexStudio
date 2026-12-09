package com.apexstudio.app.ui.components

import kotlin.math.roundToLong

/**
 * Timeline overhaul T2b (MV-5/TR-11/MS-4): the ONE snap resolver for every
 * timeline drag. Pure and unit-testable — no Compose, no state.
 *
 * A drag computes a raw candidate time, asks [resolveSnap] (or
 * [resolveMoveSnap] for a two-edged clip move), and consumes the snapped
 * value LIVE in its preview state. When the magnetic-snapping toggle is
 * off the resolver is bypassed entirely by callers (MS-4) — the only
 * exception is beat snapping, which has its own toggle and is folded in
 * by [buildSnapTargets] only when the caller asks for it.
 */

/** Snap target kinds, declared in tie-break priority order. */
enum class SnapTargetKind {
    PLAYHEAD,
    CLIP_EDGE,
    MARKER,
    BEAT,
    PROJECT_START,
    PROJECT_END
}

data class SnapTarget(
    val timeMs: Long,
    val kind: SnapTargetKind,
    val id: String = ""
) {
    /** Stable identity for haptic engagement tracking (target change). */
    val key: String get() = "${kind.name}:$timeMs:$id"
}

data class SnapResult(
    val snappedMs: Long,
    val target: SnapTarget
)

/**
 * Resolve [candidateMs] to the nearest target within [thresholdMs].
 *
 * Deterministic tie-break, in order: smallest distance, then earliest
 * target time, then kind priority (enum order), then id. Returns null
 * when nothing is within threshold (or the threshold is negative) —
 * callers then use the raw candidate and clear any guide line.
 */
fun resolveSnap(
    candidateMs: Long,
    targets: List<SnapTarget>,
    thresholdMs: Long
): SnapResult? {
    if (thresholdMs < 0L) return null
    var best: SnapTarget? = null
    var bestDistance = Long.MAX_VALUE
    for (target in targets) {
        if (target.timeMs < 0L) continue
        val distance = saturatedDistance(candidateMs, target.timeMs)
        val current = best
        val wins = when {
            current == null -> distance <= thresholdMs
            distance != bestDistance -> distance < bestDistance
            target.timeMs != current.timeMs -> target.timeMs < current.timeMs
            target.kind != current.kind -> target.kind.ordinal < current.kind.ordinal
            else -> target.id < current.id
        }
        if (wins) {
            best = target
            bestDistance = distance
        }
    }
    return best?.let { SnapResult(it.timeMs, it) }
}

/** Which edge of a moved clip produced the snap. */
enum class SnapEdge { START, END }

data class MoveSnapResult(
    /** The clip's new start time after snapping. */
    val snappedStartMs: Long,
    val target: SnapTarget,
    val edge: SnapEdge
)

/**
 * Resolve a clip MOVE: both the start edge ([rawStartMs]) and the end
 * edge ([rawStartMs] + [spanMs]) are candidates; the winning edge pins
 * the clip so that edge lands exactly on the target. Tie-break: the
 * underlying [resolveSnap] order per edge, then START before END at
 * equal distance. The returned start is never negative: start-edge
 * pins land on a (non-negative) target directly, and an end-edge pin
 * that would place the start below zero is NOT reported — the result
 * falls back to the start-edge pin when one is in range, otherwise
 * null — because the clip's end would not actually land on that
 * target, so drawing a guide line / firing a haptic for it would lie.
 */
fun resolveMoveSnap(
    rawStartMs: Long,
    spanMs: Long,
    targets: List<SnapTarget>,
    thresholdMs: Long
): MoveSnapResult? {
    if (thresholdMs < 0L || spanMs < 0L) return null
    val startResult = resolveSnap(rawStartMs, targets, thresholdMs)
    val endResult = resolveSnap(saturatedAdd(rawStartMs, spanMs), targets, thresholdMs)
    val startDistance = startResult?.let { saturatedDistance(rawStartMs, it.snappedMs) }
    val endDistance = endResult?.let {
        saturatedDistance(saturatedAdd(rawStartMs, spanMs), it.snappedMs)
    }
    // An end-edge pin is only honest when the pinned start stays >= 0:
    // snappedMs >= 0 and spanMs >= 0, so this subtraction cannot
    // overflow, and a negative result means the clip's end would land
    // at spanMs rather than on the target.
    val endPinnedStartMs = endResult?.let { it.snappedMs - spanMs }
    val endPinHonest = endPinnedStartMs != null && endPinnedStartMs >= 0L
    return when {
        startResult != null && (endResult == null || !endPinHonest || (startDistance ?: Long.MAX_VALUE) <= (endDistance ?: Long.MAX_VALUE)) ->
            MoveSnapResult(startResult.snappedMs.coerceAtLeast(0L), startResult.target, SnapEdge.START)
        endResult != null && endPinHonest ->
            MoveSnapResult(endPinnedStartMs!!, endResult.target, SnapEdge.END)
        else -> null
    }
}

/**
 * Assemble the target list for a drag from the project's snap sources.
 * [edges] are clip start/end times on the interacting lanes; duplicates
 * at the same time collapse to the highest-priority kind. Callers filter
 * out the dragged clip's own edges before calling.
 */
fun buildSnapTargets(
    edges: Collection<Long>,
    playheadMs: Long,
    markersMs: Collection<Long>,
    beatsMs: Collection<Long>,
    includeBeats: Boolean,
    durationMs: Long,
    includePlayhead: Boolean = true,
    includeProjectBounds: Boolean = true
): List<SnapTarget> {
    val byTime = LinkedHashMap<Long, SnapTarget>()
    fun offer(target: SnapTarget) {
        if (target.timeMs < 0L) return
        val existing = byTime[target.timeMs]
        if (existing == null || target.kind.ordinal < existing.kind.ordinal) {
            byTime[target.timeMs] = target
        }
    }
    edges.forEach { offer(SnapTarget(it, SnapTargetKind.CLIP_EDGE)) }
    markersMs.forEach { offer(SnapTarget(it, SnapTargetKind.MARKER)) }
    if (includeBeats) beatsMs.forEach { offer(SnapTarget(it, SnapTargetKind.BEAT)) }
    if (includeProjectBounds) {
        if (durationMs > 0L) offer(SnapTarget(durationMs, SnapTargetKind.PROJECT_END))
        offer(SnapTarget(0L, SnapTargetKind.PROJECT_START))
    }
    // Trim drags exclude the playhead: a trim seek moves the playhead to
    // the dragged edge on every event, so the playhead target would be
    // permanently coincident with the candidate (degenerate self-snap).
    // Move drags never seek, so the playhead is a real target there.
    if (includePlayhead) {
        offer(SnapTarget(playheadMs.coerceAtLeast(0L), SnapTargetKind.PLAYHEAD))
    }
    return byTime.values.toList()
}

/**
 * Zoom-scaled snap threshold: a fixed on-screen distance ([thresholdDp],
 * default 12dp) expressed in milliseconds at the current scale, so the
 * magnetic feel is constant in pixels at every zoom. Invalid scales fall
 * back to 1ms (effectively no snap) rather than a huge threshold.
 */
fun snapThresholdMsFromDp(
    msToDp: Float,
    thresholdDp: Float = DEFAULT_SNAP_THRESHOLD_DP
): Long {
    if (!msToDp.isFinite() || !thresholdDp.isFinite() || msToDp <= 0f || thresholdDp <= 0f) {
        return 1L
    }
    return (thresholdDp / msToDp).roundToLong().coerceIn(1L, MAX_SNAP_THRESHOLD_MS)
}

const val DEFAULT_SNAP_THRESHOLD_DP: Float = 12f
private const val MAX_SNAP_THRESHOLD_MS: Long = 5_000L

// ---------------------------------------------------------------------
// Haptic engagement tracking (MV-6): a tick fires when the snap target
// ENGAGES (none -> target), CHANGES (target A -> target B), or
// DISENGAGES (target -> none). Holding on one target does not re-tick.
// ---------------------------------------------------------------------

enum class SnapHapticEvent { NONE, ENGAGE, CHANGE, DISENGAGE }

fun snapHapticEvent(previousKey: String?, newKey: String?): SnapHapticEvent = when {
    previousKey == newKey -> SnapHapticEvent.NONE
    previousKey == null -> SnapHapticEvent.ENGAGE
    newKey == null -> SnapHapticEvent.DISENGAGE
    else -> SnapHapticEvent.CHANGE
}

/** Stateful per-drag tracker built on [snapHapticEvent]. */
class SnapHapticTracker {
    private var currentKey: String? = null

    /** Feed the latest snap result; returns true when a tick should fire. */
    fun onSnapResult(result: SnapResult?): Boolean {
        val newKey = result?.target?.key
        val event = snapHapticEvent(currentKey, newKey)
        currentKey = newKey
        return event != SnapHapticEvent.NONE
    }

    fun onMoveSnapResult(result: MoveSnapResult?): Boolean {
        val newKey = result?.target?.key
        val event = snapHapticEvent(currentKey, newKey)
        currentKey = newKey
        return event != SnapHapticEvent.NONE
    }

    fun reset() {
        currentKey = null
    }
}

// ---------------------------------------------------------------------
// Edge auto-scroll (MV-11): pure velocity + offset bookkeeping.
// ---------------------------------------------------------------------

/** Width of the auto-scroll hot zone at each viewport edge. */
const val EDGE_AUTO_SCROLL_ZONE_DP: Float = 48f

/** Peak auto-scroll speed at the very edge, dp per second. */
const val EDGE_AUTO_SCROLL_MAX_DP_PER_SEC: Float = 720f

/**
 * Auto-scroll velocity in px/sec for a pointer at [pointerXPx] inside a
 * viewport [viewportWidthPx] wide. Zero outside the [edgeZonePx] hot
 * zones; inside, the magnitude ramps linearly with proximity to the
 * edge (0 at the zone boundary, [maxVelocityPxPerSec] at the edge).
 * Negative scrolls toward the project start, positive toward the end.
 */
fun edgeAutoScrollVelocityPxPerSec(
    pointerXPx: Float,
    viewportWidthPx: Int,
    edgeZonePx: Float,
    maxVelocityPxPerSec: Float
): Float {
    if (!pointerXPx.isFinite() || viewportWidthPx <= 0 ||
        !edgeZonePx.isFinite() || edgeZonePx <= 0f ||
        !maxVelocityPxPerSec.isFinite() || maxVelocityPxPerSec <= 0f
    ) return 0f
    val width = viewportWidthPx.toFloat()
    val zone = edgeZonePx.coerceAtMost(width / 2f)
    return when {
        pointerXPx < zone -> -maxVelocityPxPerSec * (zone - pointerXPx.coerceAtLeast(0f)) / zone
        pointerXPx > width - zone -> maxVelocityPxPerSec * ((pointerXPx - (width - zone)) / zone).coerceAtMost(1f)
        else -> 0f
    }
}

/**
 * Bookkeeping for a drag whose content auto-scrolled by [scrolledPx]
 * (the delta a scroll state actually consumed): the finger did not
 * move, but the content under it did, so the drag's effective
 * content-space offset grows by exactly the scrolled amount. Lanes add
 * this to their finger-accumulated offset before resolving times.
 */
fun dragOffsetAfterAutoScroll(accumulatedOffsetPx: Float, scrolledPx: Float): Float =
    accumulatedOffsetPx + scrolledPx

private fun saturatedDistance(a: Long, b: Long): Long {
    val distance = if (a >= b) a - b else b - a
    return if (distance < 0L) Long.MAX_VALUE else distance
}

private fun saturatedAdd(a: Long, b: Long): Long = when {
    b > 0L && a > Long.MAX_VALUE - b -> Long.MAX_VALUE
    b < 0L && a < Long.MIN_VALUE - b -> Long.MIN_VALUE
    else -> a + b
}
