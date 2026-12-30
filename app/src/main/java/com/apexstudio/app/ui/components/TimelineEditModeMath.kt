package com.apexstudio.app.ui.components

import com.apexstudio.app.domain.model.MediaClip

/**
 * CapCut-style main-track edit semantics:
 * - [RIPPLE]: inserts/deletes push or pull subsequent clips on the lane so no
 *   unintended gaps or overlaps appear.
 * - [OVERWRITE]: inserts keep downstream timing locked in place and trim,
 *   split, or drop only the span covered by the incoming clip.
 */
enum class TimelineEditMode { RIPPLE, OVERWRITE }

/** Pure helper returning true when [trackIndex] may be mutated. */
fun canMutateTimelineTrack(trackIndex: Int, lockedTracks: Set<Int>): Boolean =
    trackIndex !in lockedTracks

/**
 * Pure clip-lane segment used by deterministic ripple/overwrite math without
 * tying unit tests to Compose or Android runtime state.
 */
data class TimelineLaneSegment(
    val id: String,
    val startMs: Long,
    val durationMs: Long,
) {
    val endMs: Long get() = startMs + durationMs.coerceAtLeast(0L)
}

object TimelineEditModeMath {

    /** Extract ordered lane segments for [clips] on [trackIndex]. */
    fun segmentsFromClips(clips: List<MediaClip>, trackIndex: Int = 0): List<TimelineLaneSegment> =
        clips
            .filter { it.trackIndex == trackIndex }
            .sortedWith(compareBy({ it.timelineOffsetMs }, { it.id }))
            .map { clip ->
                TimelineLaneSegment(
                    id = clip.id,
                    startMs = clip.timelineOffsetMs.coerceAtLeast(0L),
                    durationMs = (clip.trimEndMs - clip.trimStartMs).coerceAtLeast(0L),
                )
            }

    /**
     * Insert [incoming] using [mode] on [existing]. Returns the new ordered
     * lane segments without mutating the input list.
     */
    fun insert(
        existing: List<TimelineLaneSegment>,
        incoming: TimelineLaneSegment,
        mode: TimelineEditMode,
        splitIdProvider: (originalId: String) -> String = { "${it}_tail" },
    ): List<TimelineLaneSegment> {
        val safeIn = incoming.copy(
            startMs = incoming.startMs.coerceAtLeast(0L),
            durationMs = incoming.durationMs.coerceAtLeast(0L),
        )
        if (safeIn.durationMs == 0L) return existing.sortedBy { it.startMs }
        return when (mode) {
            TimelineEditMode.RIPPLE -> rippleInsert(existing, safeIn)
            TimelineEditMode.OVERWRITE -> overwriteInsert(existing, safeIn, splitIdProvider)
        }
    }

    private fun rippleInsert(
        existing: List<TimelineLaneSegment>,
        incoming: TimelineLaneSegment,
    ): List<TimelineLaneSegment> {
        val sorted = existing.sortedBy { it.startMs }
        val result = ArrayList<TimelineLaneSegment>(sorted.size + 1)
        val shift = incoming.durationMs
        for (seg in sorted) {
            if (seg.startMs >= incoming.startMs) {
                result += seg.copy(startMs = seg.startMs + shift)
            } else {
                result += seg
            }
        }
        result += incoming
        return result.sortedWith(compareBy({ it.startMs }, { it.id }))
    }

    private fun overwriteInsert(
        existing: List<TimelineLaneSegment>,
        incoming: TimelineLaneSegment,
        splitIdProvider: (String) -> String,
    ): List<TimelineLaneSegment> {
        val inStart = incoming.startMs
        val inEnd = incoming.endMs
        val out = ArrayList<TimelineLaneSegment>(existing.size + 2)
        for (seg in existing) {
            val sStart = seg.startMs
            val sEnd = seg.endMs
            when {
                // No overlap at all
                sEnd <= inStart || sStart >= inEnd -> out += seg
                // Completely covered by incoming -> dropped
                sStart >= inStart && sEnd <= inEnd -> Unit
                // Incoming cuts a hole inside seg -> keep head and tail pieces
                sStart < inStart && sEnd > inEnd -> {
                    out += seg.copy(durationMs = inStart - sStart)
                    out += TimelineLaneSegment(
                        id = splitIdProvider(seg.id),
                        startMs = inEnd,
                        durationMs = sEnd - inEnd,
                    )
                }
                // Overlap on seg's tail -> trim end
                sStart < inStart -> out += seg.copy(durationMs = inStart - sStart)
                // Overlap on seg's head -> trim start
                else -> out += seg.copy(startMs = inEnd, durationMs = sEnd - inEnd)
            }
        }
        out += incoming
        return out.sortedWith(compareBy({ it.startMs }, { it.id }))
    }

    /**
     * Remove segment [targetId] from [existing]. In [TimelineEditMode.RIPPLE],
     * trailing segments pull left to close the gap; in [TimelineEditMode.OVERWRITE]
     * (lift delete), a gap remains so downstream sync is untouched.
     */
    fun delete(
        existing: List<TimelineLaneSegment>,
        targetId: String,
        mode: TimelineEditMode,
    ): List<TimelineLaneSegment> {
        val sorted = existing.sortedBy { it.startMs }
        val target = sorted.firstOrNull { it.id == targetId } ?: return sorted
        val remaining = sorted.filterNot { it.id == targetId }
        if (mode == TimelineEditMode.OVERWRITE) return remaining
        val gap = target.durationMs.coerceAtLeast(0L)
        return remaining.map { seg ->
            if (seg.startMs >= target.endMs) seg.copy(startMs = (seg.startMs - gap).coerceAtLeast(0L))
            else seg
        }
    }
}
