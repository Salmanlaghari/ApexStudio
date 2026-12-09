package com.apexstudio.app.data.export

import com.apexstudio.app.data.color.hasValidRenderParameters
import com.apexstudio.app.domain.color.AdjustmentStackResolver
import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.domain.model.Project
import com.apexstudio.app.domain.model.SpeedCurveMath
import com.apexstudio.app.domain.model.StickerOverlay
import com.apexstudio.app.domain.model.TextOverlay
import com.apexstudio.app.domain.model.timeline.animationKeyframeTimes

/**
 * Segment-split planning for adjustment-layer export (PR-B).
 *
 * The timeline is partitioned at [AdjustmentStackResolver.segmentBoundaries];
 * inside one segment the resolved grade stack is constant, so a segment can
 * be rendered by the ordinary per-item export path with that segment's stack
 * substituted for the project-wide Color Studio grade stage. This file is
 * pure (no Android/Media3 types beyond the pure timeline plan) so the split
 * math is JVM-testable.
 *
 * A [ProjectAdjustmentSegment] is one fragment of one plan entry: the entry's timeline range
 * intersected with one grade segment. Source bounds are derived through the
 * entry's own time mapping, so trims and constant playback speed stay exact.
 */
internal data class ProjectAdjustmentSegment(
    val entry: ProjectTransitionTimeline.Entry,
    val timelineStartMs: Long,
    val timelineEndMs: Long,
    val sourceStartMs: Long,
    val sourceEndMs: Long
) {
    val durationMs: Long get() = timelineEndMs - timelineStartMs

    /** Output-clock offset of this fragment inside its owning clip. */
    val clipOutputOffsetMs: Long get() = timelineStartMs - entry.timelineStartMs

    /** Resolve-at-midpoint time; the stack is constant across the fragment. */
    val resolveTimeMs: Long get() = timelineStartMs + durationMs / 2L
}

internal object ProjectAdjustmentSegments {

    /**
     * Split every plan entry at the project's grade-segment boundaries.
     * With no contributing layers the result is exactly one fragment per
     * entry, identical to the entry — the legacy path.
     */
    fun split(
        plan: ProjectTransitionTimeline.Plan,
        project: Project
    ): List<ProjectAdjustmentSegment> {
        val boundaries = AdjustmentStackResolver.segmentBoundaries(project, plan.durationMs)
        if (boundaries.size <= 2) {
            return plan.entries.map { entry ->
                ProjectAdjustmentSegment(
                    entry, entry.timelineStartMs, entry.timelineEndMs,
                    entry.sourceStartMs, entry.sourceEndMs
                )
            }
        }
        val segments = mutableListOf<ProjectAdjustmentSegment>()
        for (entry in plan.entries) {
            val cuts = buildList {
                add(entry.timelineStartMs)
                boundaries.forEach { boundary ->
                    if (boundary > entry.timelineStartMs && boundary < entry.timelineEndMs) add(boundary)
                }
                add(entry.timelineEndMs)
            }.distinct().sorted()
            for (index in 0 until cuts.size - 1) {
                val start = cuts[index]
                val end = cuts[index + 1]
                if (end <= start) continue
                val sourceStart: Long
                val sourceEnd: Long
                if (entry.clip.type == ClipType.IMAGE) {
                    // A still has no source motion: slice its source span
                    // proportionally so each fragment keeps the right share
                    // of the entry's output duration.
                    val span = entry.sourceEndMs - entry.sourceStartMs
                    sourceStart = entry.sourceStartMs + span * (start - entry.timelineStartMs) / entry.durationMs
                    sourceEnd = entry.sourceStartMs + span * (end - entry.timelineStartMs) / entry.durationMs
                    if (sourceEnd <= sourceStart) continue
                } else {
                    sourceStart = entry.sourceTimeAtOutputOffset(start - entry.timelineStartMs)
                    sourceEnd = entry.sourceTimeAtOutputOffset(end - entry.timelineStartMs)
                    if (sourceEnd <= sourceStart) continue
                }
                segments += ProjectAdjustmentSegment(entry, start, end, sourceStart, sourceEnd)
            }
        }
        return segments
    }

    fun hasVariableSpeedCurve(clipSpeedPoints: List<com.apexstudio.app.domain.model.SpeedPoint>): Boolean =
        SpeedCurveMath.sanitize(clipSpeedPoints).size >= 2

    /**
     * Clip-attached captions re-based onto a fragment's output clock
     * (fragment start = 0). Overlays wholly inside the fragment are shifted
     * exactly; overlays spanning a fragment edge are clipped to the fragment.
     * Returns null when a spanning overlay carries manual transform/mask
     * keyframes, whose continuous timing cannot be re-based — the caller
     * must fail closed rather than render it at the wrong time.
     */
    fun captionsForSegment(
        overlays: List<TextOverlay>,
        clipOutputOffsetMs: Long,
        segmentDurationMs: Long
    ): List<TextOverlay>? {
        val segmentEndMs = clipOutputOffsetMs + segmentDurationMs
        return buildList {
            for (overlay in overlays) {
                val overlapStart = maxOf(overlay.startMs, clipOutputOffsetMs)
                val overlapEnd = minOf(overlay.endMs, segmentEndMs)
                if (overlapEnd <= overlapStart) continue
                val spansEdge = overlay.startMs < clipOutputOffsetMs || overlay.endMs > segmentEndMs
                if (spansEdge &&
                    (overlay.keyframes.keyframes.isNotEmpty() || overlay.maskKeyframes.isNotEmpty())
                ) {
                    return null
                }
                add(
                    overlay.copy(
                        startMs = overlapStart - clipOutputOffsetMs,
                        endMs = overlapEnd - clipOutputOffsetMs,
                        animationWindowStartMs = overlay.animationWindowStartMs?.let {
                            maxOf(it, overlapStart) - clipOutputOffsetMs
                        },
                        animationWindowEndMs = overlay.animationWindowEndMs?.let {
                            minOf(it, overlapEnd) - clipOutputOffsetMs
                        }
                    )
                )
            }
        }
    }

    /** Stickers re-based like [captionsForSegment]; same fail-closed rule. */
    fun stickersForSegment(
        stickers: List<StickerOverlay>,
        clipOutputOffsetMs: Long,
        segmentDurationMs: Long
    ): List<StickerOverlay>? {
        val segmentEndMs = clipOutputOffsetMs + segmentDurationMs
        return buildList {
            for (sticker in stickers) {
                val overlapStart = maxOf(sticker.startMs, clipOutputOffsetMs)
                val overlapEnd = minOf(sticker.endMs, segmentEndMs)
                if (overlapEnd <= overlapStart) continue
                val spansEdge = sticker.startMs < clipOutputOffsetMs || sticker.endMs > segmentEndMs
                if (spansEdge && sticker.keyframes.keyframes.isNotEmpty()) return null
                add(
                    sticker.copy(
                        startMs = overlapStart - clipOutputOffsetMs,
                        endMs = overlapEnd - clipOutputOffsetMs
                    )
                )
            }
        }
    }
}

/** The resolver's view of a project, rebuilt from an export config. */
internal fun adjustmentProjectFromConfig(
    config: ExportEngine.ExportConfig,
    totalDurationMs: Long
): Project = Project(
    id = "export",
    name = "export",
    durationMs = totalDurationMs,
    adjustmentLayers = config.adjustmentLayers,
    hiddenAdjustmentLayers = config.hiddenAdjustmentLayers,
    colorStudioGrade = config.colorStudioGrade
)

/**
 * Fail-closed gate for adjustment-layer export combinations the segment
 * split cannot reproduce exactly (PR-B). Returns null when the project has
 * no contributing layers (legacy path) or the split is fully supported.
 * Anything returned here must also be returned before a render starts, so
 * this is wired into `projectCompositionUnsupportedReason`.
 */
internal fun adjustmentLayerExportUnsupportedReason(
    clips: List<com.apexstudio.app.domain.model.MediaClip>,
    config: ExportEngine.ExportConfig
): String? {
    if (config.adjustmentLayers.isEmpty()) return null
    val project = adjustmentProjectFromConfig(config, 0L)
    if (!AdjustmentStackResolver.hasActiveLayers(project)) return null

    val invalidLayer = AdjustmentStackResolver.contributingLayers(project)
        .firstOrNull { it.colorStudioGrade?.hasValidRenderParameters() == false }
    if (invalidLayer != null) {
        return "Adjustment layer '${invalidLayer.name}' has an invalid Color Studio grade; reset or adjust it before exporting."
    }

    val plan = ProjectTransitionTimeline.build(clips, config.clipTransitions)
    if (plan.entries.size != clips.size) return null // the caller's own gate reports this
    if (plan.transitions.isNotEmpty()) {
        return "This project combines adjustment layers with clip transitions, which segment-split export cannot render yet. " +
            "Remove the transitions or disable the adjustment layers to export; nothing was rendered without them."
    }
    val segments = ProjectAdjustmentSegments.split(plan, project)
    val segmentsByEntry = segments.groupBy { it.entry }
    for ((entry, entrySegments) in segmentsByEntry) {
        if (entrySegments.size <= 1) continue
        val clip = entry.clip
        if (ProjectAdjustmentSegments.hasVariableSpeedCurve(clip.speedPoints)) {
            val sharedClip = config.sharedVideoClips[clip.id]
            val hasTimedFeatures = clip.keyframes.keyframes.isNotEmpty() ||
                clip.mask?.maskKeyframes?.isNotEmpty() == true ||
                clip.faceCropTrack != null ||
                (sharedClip != null &&
                    (sharedClip.animationKeyframeTimes().isNotEmpty() ||
                        sharedClip.effectIntensityKeyframes.isNotEmpty() ||
                        sharedClip.filterKeyframes.isNotEmpty() ||
                        sharedClip.lutKeyframes.isNotEmpty()))
            if (clip.type == ClipType.IMAGE || hasTimedFeatures) {
                return "Video clip '${clip.name}' combines a variable speed curve with timed effects where an adjustment layer starts or ends. " +
                    "Segment-split export cannot reproduce that timing exactly yet; simplify the speed curve or move the layer boundary to a clip edge to export."
            }
        }
        for (segment in entrySegments) {
            if (ProjectAdjustmentSegments.captionsForSegment(
                    clip.textOverlays, segment.clipOutputOffsetMs, segment.durationMs
                ) == null ||
                ProjectAdjustmentSegments.stickersForSegment(
                    clip.stickers, segment.clipOutputOffsetMs, segment.durationMs
                ) == null
            ) {
                return "Video clip '${clip.name}' has a caption or sticker with manual keyframes spanning an adjustment-layer boundary. " +
                    "Keep it inside one adjustment segment or remove its keyframes to export; nothing was dropped."
            }
        }
    }
    return null
}
