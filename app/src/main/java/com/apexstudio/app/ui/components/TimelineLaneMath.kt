package com.apexstudio.app.ui.components

import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.domain.model.MediaClip

/**
 * Timeline overhaul T4 (LN-5/MV-7): pure lane derivation + same-lane
 * collision clamps. No Compose, no state — unit-testable.
 *
 * Compositing order is NOT decided here: export/preview read
 * [MediaClip.trackIndex] directly (ProjectTimelineAdapter groups overlays
 * by trackIndex into a sorted map). These functions only decide how the
 * timeline DRAWS that same order — one row per trackIndex, ascending —
 * so the visual stack can never diverge from the rendered stack.
 */

/**
 * Saturating Long addition for millisecond math (Kilo review, PR #387):
 * project files are untrusted input, so start/span values near
 * [Long.MAX_VALUE] must clamp instead of wrapping negative.
 * (TimelineSnapMath's saturatedAdd is private to that file, hence a
 * local copy here.)
 */
private fun saturatedAddMs(a: Long, b: Long): Long = when {
    b > 0L && a > Long.MAX_VALUE - b -> Long.MAX_VALUE
    b < 0L && a < Long.MIN_VALUE - b -> Long.MIN_VALUE
    else -> a + b
}

/** One visual overlay lane: every clip sharing a [trackIndex]. */
data class OverlayLaneRow(
    val trackIndex: Int,
    val clips: List<MediaClip>
)

/**
 * Derive overlay lane rows from the project clip list: one row per
 * populated overlay trackIndex (1..9), rows sorted ascending by
 * trackIndex (compositing order), clips inside a row sorted by start
 * time, ties broken by original list order (stable, deterministic).
 * Non-overlay clips and the main track (0) never produce rows — empty
 * lanes collapse (LN-10) because unpopulated tracks yield no row.
 */
fun overlayLaneRows(clips: List<MediaClip>): List<OverlayLaneRow> =
    clips.withIndex()
        .filter { (_, clip) -> clip.type == ClipType.OVERLAY && clip.trackIndex in 1..9 }
        .groupBy { it.value.trackIndex }
        .toSortedMap()
        .map { (trackIndex, indexed) ->
            OverlayLaneRow(
                trackIndex = trackIndex,
                clips = indexed
                    .sortedWith(
                        compareBy<IndexedValue<MediaClip>> { it.value.timelineOffsetMs }
                            .thenBy { it.index }
                    )
                    .map { it.value }
            )
        }

/** A same-lane neighbour's occupied interval, [startMs, endMs). */
data class LaneInterval(val startMs: Long, val endMs: Long)

/**
 * Hard collision clamp for an overlay MOVE (MV-7): the moved interval
 * [proposedStartMs, proposedStartMs + spanMs) may not overlap any
 * same-lane neighbour and may not start before 0. When the proposal
 * would cross a neighbour, the clip stops AT that neighbour's edge —
 * it never passes through and never stacks. [currentStartMs] gives the
 * direction: moving right, the binding neighbour is the first one whose
 * start is at/after the current interval's end; moving left, the last
 * one whose end is at/before the current start. A proposal that does
 * not cross any neighbour is returned unchanged (gaps are legal).
 */
fun clampOverlayMove(
    proposedStartMs: Long,
    currentStartMs: Long,
    spanMs: Long,
    neighbours: List<LaneInterval>
): Long {
    if (spanMs < 0L) return proposedStartMs.coerceAtLeast(0L)
    val proposed = proposedStartMs.coerceAtLeast(0L)
    if (proposed == currentStartMs) return proposed
    // Path-aware sweep: the clip travels from its current (valid,
    // non-overlapping) interval toward the proposal, so the binding
    // neighbour is the FIRST one whose edge the travelling interval
    // would cross — even when the final interval itself would land
    // clear past the neighbour.
    return if (proposed > currentStartMs) {
        val currentEnd = saturatedAddMs(currentStartMs, spanMs)
        val stop = neighbours
            .filter { it.startMs >= currentEnd }
            .minOfOrNull { (it.startMs - spanMs).coerceAtLeast(0L) }
        if (stop != null) minOf(proposed, stop) else proposed
    } else {
        val stop = neighbours
            .filter { it.endMs <= currentStartMs }
            .maxOfOrNull { it.endMs.coerceAtLeast(0L) }
        if (stop != null) maxOf(proposed, stop) else proposed
    }
}

/**
 * Hard collision clamp for an overlay TRIM edge (MV-7): a start edge may
 * not cross the previous same-lane neighbour's end (nor 0, nor leave
 * less than [minSpanMs] before [clipEndMs]); an end edge may not cross
 * the next neighbour's start (nor leave less than [minSpanMs] after
 * [clipStartMs]). Non-crossing proposals pass through unchanged.
 */
fun clampOverlayTrimEdge(
    proposedEdgeMs: Long,
    isStartEdge: Boolean,
    clipStartMs: Long,
    clipEndMs: Long,
    neighbours: List<LaneInterval>,
    minSpanMs: Long = 100L
): Long {
    val minSpan = minSpanMs.coerceAtLeast(0L)
    return if (isStartEdge) {
        val floor = (neighbours
            .filter { it.endMs <= clipStartMs }
            .maxOfOrNull { it.endMs } ?: 0L).coerceAtLeast(0L)
        val ceiling = (clipEndMs - minSpan).coerceAtLeast(0L)
        // Degenerate legacy state (sub-minimum span): never throw.
        if (floor > ceiling) ceiling else proposedEdgeMs.coerceIn(floor, ceiling)
    } else {
        val floor = (clipStartMs + minSpan).coerceAtMost(Long.MAX_VALUE)
        val ceiling = neighbours
            .filter { it.startMs >= clipEndMs }
            .minOfOrNull { it.startMs } ?: Long.MAX_VALUE
        if (floor > ceiling) floor else proposedEdgeMs.coerceIn(floor, ceiling)
    }
}

/**
 * Descending overlay stack order (highest trackIndex first). NOTE: the
 * production timeline does NOT currently use this helper — it renders
 * below-main rows via [overlayTimelineBelowMainOrder] (ascending), so the
 * topmost timeline row is the LOWEST overlay layer while the frontmost
 * layer paints last in preview/export. Kept (with its test) as the
 * documented descending alternative if the row order spec changes; do not
 * cite it as the current behaviour.
 */
fun capCutAboveMainStackOrder(trackIndices: List<Int>): List<Int> =
    trackIndices.filter { it in 1..9 }.distinct().sortedDescending()

/**
 * Below-main overlay row order (top-to-bottom: ascending trackIndex).
 * V2 sits directly below the main video track; newer overlays (V3, V4...)
 * sit further down the timeline and render on top in preview & export.
 */
fun overlayTimelineBelowMainOrder(trackIndices: List<Int>): List<Int> =
    trackIndices.filter { it in 1..9 }.distinct().sorted()

/**
 * Animation badge for a text segment (CapCut shows the animation on
 * the layer itself): prettified intro name, plus outro when both are
 * set ("Fade in · Fade out"). Null when neither animation is active,
 * so a plain text segment stays clean.
 */
fun textLayerAnimationLabel(animationType: String?, outroAnimationType: String?): String? {
    fun pretty(raw: String?): String? {
        val value = raw?.trim().orEmpty()
        if (value.isEmpty() || value.equals("NONE", ignoreCase = true)) return null
        return value.lowercase().replace('_', ' ')
            .replaceFirstChar { it.uppercase() }
    }
    val intro = pretty(animationType)
    val outro = pretty(outroAnimationType)
    return when {
        intro != null && outro != null -> "$intro · $outro"
        else -> intro ?: outro
    }
}

/**
 * Start/end + duration label shown on a lane segment (Prince,
 * 11 Dec 2026: "kis part par title hai, length kitni hai — uljhan
 * hai"). Format "0:03–0:08 · 5.0s" so placement and length read at a
 * glance; updates live while dragging/trimming because callers pass
 * the preview range.
 */
fun laneTimeRangeLabel(startMs: Long, endMs: Long): String {
    fun clock(ms: Long): String {
        val totalSec = (ms.coerceAtLeast(0L)) / 1000L
        val minutes = totalSec / 60L
        val seconds = totalSec % 60L
        return "$minutes:${seconds.toString().padStart(2, '0')}"
    }
    val durationSec = (endMs - startMs).coerceAtLeast(0L) / 1000f
    val duration = if (durationSec >= 10f) {
        "${durationSec.toInt()}s"
    } else {
        String.format(java.util.Locale.US, "%.1fs", durationSec)
    }
    return "${clock(startMs)}–${clock(endMs)} · $duration"
}
