package com.apexstudio.app.domain.model

/** Constants for the true freeze-frame feature. */
object FreezeFrameDefaults {
    /** How long a newly inserted freeze frame holds, before the user trims it. */
    const val DEFAULT_DURATION_MS: Long = 2_000L

    /**
     * The playhead must be at least this far (in both timeline/output time
     * and source time) from either edge of the source clip. Mirrors the
     * 100 ms guard the existing split logic applies; at an edge there is
     * no meaningful left or right half, so the operation is rejected
     * rather than clamped onto a different frame than the user sees.
     */
    const val MIN_EDGE_MARGIN_MS: Long = 100L
}

/** Outcome of planning a freeze-frame insert (pure; performs no mutation). */
sealed interface FreezeInsertPlan {
    data class Success(
        /** Clip list with the source clip replaced by [left, freeze, right]. */
        val clips: List<MediaClip>,
        val leftClip: MediaClip,
        val freezeClip: MediaClip,
        val rightClip: MediaClip,
        /** Timeline time where the source clip starts. */
        val clipStartMs: Long,
        /** Exact source timestamp displayed at the playhead — the held frame. */
        val sourceTimeMs: Long
    ) : FreezeInsertPlan

    data class Rejected(val reason: String) : FreezeInsertPlan
}

/**
 * Plans a true freeze frame: split the main-track VIDEO clip
 * [sourceClipId] at [playheadMs] and insert an IMAGE clip holding the
 * exact frame displayed at that instant for [freezeDurationMs].
 *
 * The frame is resolved through [ClipTimeMapping], so for a speed-ramped
 * clip the held frame is the frame actually displayed at that timeline
 * instant (the mapping integrates the clip's speed points). The split
 * itself reuses the same trim arithmetic as the editor's split: the left
 * half keeps the original id and ends at the split source time; the right
 * half is a copy starting there. No new split math is introduced.
 *
 * This function is pure: on [FreezeInsertPlan.Rejected] nothing about the
 * input has changed, and callers must not mutate the project either.
 */
/**
 * Shared Freeze gate (Kilo, PR #403): the clip bar's enabled state and
 * [planFreezeInsert]'s rejection must be the SAME predicate — both the
 * timeline/output edge margin and the source-time edge margin (they
 * diverge on slow-mo clips, where 150ms of timeline is only 75ms of
 * source at 0.5x).
 */
fun canFreezeAtPlayhead(clips: List<MediaClip>, source: MediaClip, playheadMs: Long): Boolean {
    if (source.type != ClipType.VIDEO || source.trackIndex != 0) return false
    val clipStartMs = SpeedCurveMath.timelineStartMsForClip(clips, source)
    val localMs = playheadMs - clipStartMs
    if (localMs < FreezeFrameDefaults.MIN_EDGE_MARGIN_MS ||
        source.effectiveDurationMs() - localMs < FreezeFrameDefaults.MIN_EDGE_MARGIN_MS
    ) return false
    val sourceTimeMs = ClipTimeMapping.sourceAtProjectTime(clips, source, playheadMs)
    return sourceTimeMs >= source.trimStartMs + FreezeFrameDefaults.MIN_EDGE_MARGIN_MS &&
        sourceTimeMs <= source.trimEndMs - FreezeFrameDefaults.MIN_EDGE_MARGIN_MS
}

fun planFreezeInsert(
    clips: List<MediaClip>,
    sourceClipId: String,
    playheadMs: Long,
    freezeClipId: String,
    frameUri: String,
    freezeDurationMs: Long = FreezeFrameDefaults.DEFAULT_DURATION_MS
): FreezeInsertPlan {
    if (freezeDurationMs <= 0L) {
        return FreezeInsertPlan.Rejected("Freeze duration must be positive.")
    }
    val source = clips.firstOrNull { it.id == sourceClipId }
        ?: return FreezeInsertPlan.Rejected("Select a clip on the timeline first.")
    if (source.type != ClipType.VIDEO || source.trackIndex != 0) {
        return FreezeInsertPlan.Rejected("Freeze frame needs a video clip on the main track.")
    }
    val clipStartMs = SpeedCurveMath.timelineStartMsForClip(clips, source)
    if (!canFreezeAtPlayhead(clips, source, playheadMs)) {
        return FreezeInsertPlan.Rejected(
            "Move the playhead inside the clip to freeze a frame."
        )
    }
    val sourceTimeMs = ClipTimeMapping.sourceAtProjectTime(clips, source, playheadMs)

    val leftClip = source.copy(trimEndMs = sourceTimeMs)
    val rightClip = source.copy(
        id = "${freezeClipId}_right",
        trimStartMs = sourceTimeMs
    )
    val freezeClip = MediaClip(
        id = freezeClipId,
        name = "Freeze Frame",
        uri = frameUri,
        durationMs = freezeDurationMs,
        trimStartMs = 0L,
        trimEndMs = freezeDurationMs,
        thumbnail = frameUri,
        trackIndex = 0,
        type = ClipType.IMAGE,
        timelineOffsetMs = playheadMs,
        frozenSourceUri = source.uri,
        frozenAtSourceTimeMs = sourceTimeMs
    )
    val updated = clips.flatMap { clip ->
        if (clip.id == sourceClipId) listOf(leftClip, freezeClip, rightClip) else listOf(clip)
    }
    return FreezeInsertPlan.Success(
        clips = updated,
        leftClip = leftClip,
        freezeClip = freezeClip,
        rightClip = rightClip,
        clipStartMs = clipStartMs,
        sourceTimeMs = sourceTimeMs
    )
}
