package com.apexstudio.app.domain.model

/**
 * Compound clips v1 — flatten-on-nest planning (pure; performs no
 * mutation, no I/O, and no rendering).
 *
 * Nesting renders the selected main-track span to an intermediate video
 * file and replaces the selected clips with one ordinary VIDEO clip
 * referencing that file. There is deliberately no sub-timeline model:
 * a nested clip cannot be re-entered or un-nested in v1 — the original
 * clip ids are kept only as provenance ([MediaClip.nestedSourceClipIds]).
 *
 * Eligibility is fail-closed, mirroring the export preflight philosophy:
 * anything the project composition exporter cannot render exactly is
 * rejected up front rather than silently dropped from the render.
 */
sealed interface NestedClipPlan {
    data class Success(
        /** Selected main-track clips in timeline (list) order — the render list. */
        val renderClips: List<MediaClip>,
        /** Timeline start of the first selected clip (cumulative V1 layout). */
        val spanStartMs: Long,
        /** Hard-cut span length: sum of the selected clips' effective durations. */
        val spanDurationMs: Long,
        /** Index in the original clip list of the first selected clip. */
        val insertionIndex: Int
    ) : NestedClipPlan {
        val spanEndMs: Long get() = spanStartMs + spanDurationMs
        val selectedClipIds: List<String> get() = renderClips.map { it.id }
    }

    data class Rejected(val reason: String) : NestedClipPlan
}

/**
 * Validates a multi-selection for nesting and computes its span.
 *
 * Rules (v1):
 * - At least two clips must be selected.
 * - Every selected clip must be on the main track (track 0, VIDEO or a
 *   freeze-frame IMAGE). Selected overlays, audio-lane clips and plain
 *   photo clips are rejected — the composition exporter renders the
 *   main track only, so flattening them would silently drop content.
 * - The selected main-track clips must be contiguous on the main track;
 *   nesting a bounding span would otherwise absorb an unselected clip.
 *
 * Unselected overlays and independent audio tracks overlapping the span
 * are not part of the plan: they stay in the parent project untouched
 * and remain aligned because the replacement clip occupies the span.
 */
fun planNest(clips: List<MediaClip>, selectedClipIds: Set<String>): NestedClipPlan {
    if (selectedClipIds.size < 2) {
        return NestedClipPlan.Rejected("Select at least two clips to nest.")
    }
    val selected = clips.filter { it.id in selectedClipIds }
    if (selected.size != selectedClipIds.size) {
        return NestedClipPlan.Rejected("Some selected clips are no longer in this project.")
    }
    val nonMain = selected.firstOrNull { clip ->
        clip.trackIndex != 0 || (clip.type != ClipType.VIDEO && clip.type != ClipType.IMAGE)
    }
    if (nonMain != null) {
        return NestedClipPlan.Rejected(
            "Nest v1 flattens main-track clips only. '${nonMain.name}' is on another lane — " +
                "deselect it to continue. Overlay and audio lanes are not flattened."
        )
    }
    val photo = selected.firstOrNull { it.type == ClipType.IMAGE && !it.isFreezeFrame }
    if (photo != null) {
        return NestedClipPlan.Rejected(
            "Photo clip '${photo.name}' cannot be nested in v1; only video and freeze frames can."
        )
    }
    val mainClips = clips.filter {
        it.trackIndex == 0 && (it.type == ClipType.VIDEO || it.type == ClipType.IMAGE)
    }
    val mainIndices = selected.map { clip -> mainClips.indexOfFirst { it.id == clip.id } }
    if (mainIndices.any { it < 0 }) {
        return NestedClipPlan.Rejected("Some selected clips are no longer in this project.")
    }
    val ordered = selected.sortedBy { clip -> mainClips.indexOfFirst { it.id == clip.id } }
    val firstIdx = mainIndices.min()
    val lastIdx = mainIndices.max()
    if (lastIdx - firstIdx + 1 != ordered.size) {
        return NestedClipPlan.Rejected(
            "Selected clips must be next to each other on the main track to nest. " +
                "Select a continuous run of clips."
        )
    }
    val spanStartMs = SpeedCurveMath.timelineStartMsForClip(clips, ordered.first())
    val spanDurationMs = ordered.sumOf { it.effectiveDurationMs() }
    if (spanDurationMs <= 0L) {
        return NestedClipPlan.Rejected("The selected clips have no duration to nest.")
    }
    val insertionIndex = clips.indexOfFirst { it.id == ordered.first().id }
    return NestedClipPlan.Success(
        renderClips = ordered,
        spanStartMs = spanStartMs,
        spanDurationMs = spanDurationMs,
        insertionIndex = insertionIndex
    )
}

/** Result of applying a finished nest render to a clip list (pure). */
data class NestedReplacement(
    val clips: List<MediaClip>,
    val nestedClip: MediaClip
)

/**
 * Builds the replacement for a successfully rendered nest: the selected
 * clips are removed and a single ordinary VIDEO clip referencing the
 * rendered file is inserted where the span began.
 *
 * [renderedDurationMs] is the true duration of the rendered file (the
 * transition-aware plan duration the export engine validated against),
 * which can differ from the hard-cut span when transitions between the
 * selected clips were baked into the render. The nested clip carries no
 * per-clip edits of its own — speed, filters, keyframes and transitions
 * of the source clips are baked into the rendered pixels/audio.
 *
 * Returns null if the project changed since planning (a selected clip
 * vanished or was edited), so the caller can abort without mutating
 * anything.
 */
fun buildNestedReplacement(
    clips: List<MediaClip>,
    plan: NestedClipPlan.Success,
    nestedClipId: String,
    renderedUri: String,
    renderedFileName: String,
    renderedDurationMs: Long
): NestedReplacement? {
    if (renderedDurationMs <= 0L) return null
    val selectedIds = plan.selectedClipIds.toSet()
    if (clips.none { it.id in selectedIds }) return null
    if (!clips.containsAll(plan.renderClips)) return null
    val nestedClip = MediaClip(
        id = nestedClipId,
        name = "Nested Clip",
        uri = renderedUri,
        durationMs = renderedDurationMs,
        trimStartMs = 0L,
        trimEndMs = renderedDurationMs,
        trackIndex = 0,
        type = ClipType.VIDEO,
        timelineOffsetMs = plan.spanStartMs,
        nestedRenderedFileName = renderedFileName,
        nestedSourceClipIds = plan.selectedClipIds,
        nestedSourceSpanDurationMs = plan.spanDurationMs
    )
    val remaining = clips.filterNot { it.id in selectedIds }
    val insertionIndex = plan.insertionIndex.coerceIn(0, remaining.size)
    val updated = remaining.toMutableList().apply { add(insertionIndex, nestedClip) }
    return NestedReplacement(clips = updated, nestedClip = nestedClip)
}
