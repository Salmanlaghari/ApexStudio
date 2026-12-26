package com.apexstudio.app.ui.components

import com.apexstudio.app.domain.model.MediaClip

/**
 * Timeline overhaul T3 (LN-6/LN-7, TB-9/TB-11): pure insert / duplicate /
 * split-guard math for the main (V1) track. No Compose, no state — every
 * function here is unit-tested in `TimelineInsertMathTest`.
 *
 * The main track is gapless and cumulative: a main clip's project start is
 * the sum of the effective durations of the main clips before it. All
 * functions take the MAIN-track clips only (track 0 VIDEO/IMAGE, in list
 * order) unless stated otherwise.
 */

/**
 * Where a main-track insert at the playhead lands.
 *
 * [mainIndex] is the insertion index into the main-track clip list (insert
 * BEFORE the main clip currently at that index; == size means append).
 * [anchorMs] is the project time of the insertion point — the boundary the
 * ripple machinery shifts downstream overlays / audio / markers from.
 */
data class MainInsertPlan(
    val mainIndex: Int,
    val anchorMs: Long
)

/**
 * Insertion plan for media imported while the playhead sits at
 * [playheadMs] (LN-6/LN-7):
 *
 * - Playhead inside a normal main clip → insert BEFORE that clip
 *   (anchor = the clip's start). The cumulative layout shifts the clip
 *   and everything after it right by the inserted duration; the import
 *   never creates a gap or an overlap.
 * - Playhead inside a compound unit → insert AFTER the whole unit
 *   (anchor = the unit's end). A compound unit is a nested (flattened)
 *   clip ([MediaClip.isNestedClip]) or a run of main clips sharing a
 *   non-null groupId; a group is never split at the insertion boundary.
 * - Playhead at/past the end → append (index = size, anchor = total).
 *
 * Freeze-frame clips are ordinary IMAGE main clips here — no special
 * case (they insert / shift like any other main clip).
 */
fun mainInsertPlanAtPlayhead(mainClips: List<MediaClip>, playheadMs: Long): MainInsertPlan {
    val playhead = playheadMs.coerceAtLeast(0L)
    var acc = 0L
    var index = 0
    while (index < mainClips.size) {
        val clip = mainClips[index]
        val duration = clip.effectiveDurationMs().coerceAtLeast(0L)
        val clipEnd = acc + duration
        if (playhead < clipEnd) {
            val groupId = clip.groupId
            val groupSize = if (groupId != null) {
                mainClips.count { it.groupId == groupId }
            } else 0
            return if (clip.isNestedClip) {
                MainInsertPlan(mainIndex = index + 1, anchorMs = clipEnd)
            } else if (groupId != null && groupSize > 1) {
                // Insert after the LAST main-track member of the group.
                var lastGroupIndex = index
                var groupEnd = clipEnd
                var cursor = clipEnd
                for (j in index + 1 until mainClips.size) {
                    val memberDuration =
                        mainClips[j].effectiveDurationMs().coerceAtLeast(0L)
                    if (mainClips[j].groupId == groupId) {
                        lastGroupIndex = j
                        groupEnd = cursor + memberDuration
                    }
                    cursor += memberDuration
                }
                MainInsertPlan(mainIndex = lastGroupIndex + 1, anchorMs = groupEnd)
            } else {
                MainInsertPlan(mainIndex = index, anchorMs = acc)
            }
        }
        acc = clipEnd
        index++
    }
    return MainInsertPlan(mainIndex = mainClips.size, anchorMs = acc)
}

/** Insertion index into the main-track list for an insert at [playheadMs]. */
fun insertionIndexAtPlayhead(mainClips: List<MediaClip>, playheadMs: Long): Int =
    mainInsertPlanAtPlayhead(mainClips, playheadMs).mainIndex

/**
 * Index at which a duplicate of the clip at [sourceIndex] is inserted so
 * the copy lands immediately after the original (TB-11). Returns -1 when
 * [sourceIndex] is out of range.
 */
fun duplicateInsertIndex(listSize: Int, sourceIndex: Int): Int =
    if (sourceIndex < 0 || sourceIndex >= listSize) -1 else sourceIndex + 1

/**
 * Split-guard predicate (TB-9/TB-14): a split at [playheadMs] is only
 * meaningful when the playhead sits inside the clip span
 * [[clipStartMs], [clipEndMs]) with at least [minSegmentMs] of clip on
 * BOTH sides — otherwise the split would silently clamp to an edge
 * sliver. Callers no-op (and the bar item disables) when this is false.
 * Used for project-time spans and, with source-time inputs, for the
 * source-domain check in `splitClip`.
 */
fun canSplitAtPlayhead(
    clipStartMs: Long,
    clipEndMs: Long,
    playheadMs: Long,
    minSegmentMs: Long = 100L
): Boolean {
    if (clipEndMs - clipStartMs < minSegmentMs * 2L) return false
    return playheadMs - clipStartMs >= minSegmentMs &&
        clipEndMs - playheadMs >= minSegmentMs
}

/**
 * Pure drop-slot computation for clip drag-reorder (split-clip reorder
 * included). The dragged clip is removed from consideration; the remaining
 * clips' centres define midpoint slots:
 *
 *   slot 0  = before the first remaining clip  (first, always resolves)
 *   slot i  = between remaining[i-1] and remaining[i]                   (middle)
 *   slot N  = after the last remaining clip   (N = remaining.size, last, always resolves)
 *
 * A drag centre beyond either end still clamps to slot 0 or slot N, so the
 * first and last drop targets always resolve even when the pointer never
 * crosses a neighbour's centre.
 *
 * @param remainingCentres the centres (in the same coordinate space as
 *                         [dragCenterX]) of the non-dragged clips, in track
 *                         order (already sorted left-to-right by layout).
 * @param dragCenterX the dragged clip's current centre: its layout-bound
 *                    centre plus the accumulated drag offset.
 * @return the insertion index in [0, remainingCentres.size] where the
 *         dragged clip should be re-inserted: 0 = first, size = last.
 */
fun computeDropSlot(remainingCentres: List<Float>, dragCenterX: Float): Int {
    var slot = 0
    for (centre in remainingCentres) {
        if (dragCenterX > centre) slot++
    }
    return slot.coerceIn(0, remainingCentres.size)
}
