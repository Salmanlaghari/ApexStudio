package com.apexstudio.app.domain.model

/**
 * Dash Magnifier segment math: the pure, JVM-testable rules behind the
 * purple timeline segment.
 *
 * The effect itself is an ordinary ranged [WorkspaceEffect] row
 * ([WorkspaceEffectPresets.DASH_MAGNIFIER]) on a main-track clip, rendered
 * by the one shared preview/export shader — there is no second effect
 * model. This file only answers:
 * - where a newly added segment lands (at the playhead, a few seconds,
 *   never a forced full-clip default; the user trims it freely),
 * - where that source-time range sits on the project timeline (the lane),
 * - how lane trim/move drags clamp inside the clip's trimmed span.
 */
object DashMagnifier {
    /** Default segment length when the effect is added at the playhead. */
    const val DEFAULT_SEGMENT_MS = 3_000L

    /** Shortest segment the lane trim allows (matches other lanes). */
    const val MIN_SEGMENT_MS = 100L

    /** Manual-control defaults (0..1), mirrored by the Reset button. */
    const val DEFAULT_FACTOR = 0.5f
    const val DEFAULT_VERTICAL = 0.5f
    const val DEFAULT_HORIZONTAL = 0.5f
    const val DEFAULT_BLUR = 0.35f

    fun isDash(effect: WorkspaceEffect): Boolean =
        effect.id == WorkspaceEffectPresets.DASH_MAGNIFIER

    /** Effective trim end: the Long.MAX_VALUE sentinel means "to source end". */
    fun effectiveTrimEndMs(clip: MediaClip): Long =
        if (clip.trimEndMs == Long.MAX_VALUE) clip.durationMs else clip.trimEndMs

    /**
     * Source-time range for a new segment starting at the playhead.
     * [playheadSourceMs] is the playhead in this clip's source clock.
     * The segment is [DEFAULT_SEGMENT_MS] long, clamped inside the trim;
     * near the clip end it slides back so it keeps its length when the
     * clip allows, and a very short clip yields its whole trimmed span.
     */
    fun rangeAtPlayhead(clip: MediaClip, playheadSourceMs: Long): Pair<Long, Long> {
        val trimStart = clip.trimStartMs.coerceAtLeast(0L)
        val trimEnd = effectiveTrimEndMs(clip).coerceAtLeast(trimStart)
        val span = trimEnd - trimStart
        if (span <= MIN_SEGMENT_MS) return trimStart to trimEnd.coerceAtLeast(trimStart + 1L)
        val length = minOf(DEFAULT_SEGMENT_MS, span)
        val start = playheadSourceMs.coerceIn(trimStart, trimEnd - length)
        return start to start + length
    }

    /** A fresh enabled Dash Magnifier row at the playhead with default controls. */
    fun newEffectAtPlayhead(clip: MediaClip, playheadSourceMs: Long): WorkspaceEffect {
        val (startMs, endMs) = rangeAtPlayhead(clip, playheadSourceMs)
        return WorkspaceEffect(
            id = WorkspaceEffectPresets.DASH_MAGNIFIER,
            startMs = startMs,
            endMs = endMs,
            intensity = 1f,
            dashFactor = DEFAULT_FACTOR,
            dashVertical = DEFAULT_VERTICAL,
            dashHorizontal = DEFAULT_HORIZONTAL,
            dashBlur = DEFAULT_BLUR
        )
    }

    /** One lane segment: a dash row projected onto project-timeline time. */
    data class Segment(
        val clipId: String,
        /** Index into the owning clip's workspaceEffects list. */
        val effectIndex: Int,
        val effect: WorkspaceEffect,
        val projectStartMs: Long,
        val projectEndMs: Long
    )

    /**
     * Every dash segment on the main track, in clip order. Ranges are
     * intersected with each clip's trim (a segment trimmed out of the
     * clip shows nothing, exactly like it renders nothing), then mapped
     * through the same speed-aware [ClipTimeMapping] the filmstrip uses,
     * so the purple block sits over the frames it actually affects.
     */
    fun segments(clips: List<MediaClip>): List<Segment> {
        val mainClips = clips.filter {
            it.trackIndex == 0 && it.type == ClipType.VIDEO
        }
        return mainClips.flatMap { clip ->
            val trimStart = clip.trimStartMs.coerceAtLeast(0L)
            val trimEnd = effectiveTrimEndMs(clip)
            clip.workspaceEffects.mapIndexedNotNull { index, effect ->
                if (!isDash(effect)) return@mapIndexedNotNull null
                val visibleStart = maxOf(effect.startMs, trimStart)
                val visibleEnd = minOf(effect.endMs, trimEnd)
                if (visibleEnd <= visibleStart) return@mapIndexedNotNull null
                Segment(
                    clipId = clip.id,
                    effectIndex = index,
                    effect = effect,
                    projectStartMs = ClipTimeMapping.projectAtSourceTime(
                        clips, clip, visibleStart
                    ),
                    projectEndMs = ClipTimeMapping.projectAtSourceTime(
                        clips, clip, visibleEnd
                    )
                )
            }
        }
    }

    /**
     * Clamp a lane trim/move result (source clock) inside the clip trim
     * with at least [MIN_SEGMENT_MS] of segment. Returns the clamped
     * (startMs, endMs); callers store exactly this.
     */
    fun clampRange(clip: MediaClip, startMs: Long, endMs: Long): Pair<Long, Long> {
        val trimStart = clip.trimStartMs.coerceAtLeast(0L)
        val trimEnd = effectiveTrimEndMs(clip).coerceAtLeast(trimStart + 1L)
        val span = trimEnd - trimStart
        val minimum = minOf(MIN_SEGMENT_MS, span)
        val start = startMs.coerceIn(trimStart, trimEnd - minimum)
        val end = endMs.coerceIn(start + minimum, trimEnd)
        return start to end
    }

    /** Move a segment by [deltaSourceMs], keeping its length, clamped to the trim. */
    fun movedRange(clip: MediaClip, effect: WorkspaceEffect, deltaSourceMs: Long): Pair<Long, Long> {
        val length = (effect.endMs - effect.startMs).coerceAtLeast(1L)
        val trimStart = clip.trimStartMs.coerceAtLeast(0L)
        val trimEnd = effectiveTrimEndMs(clip).coerceAtLeast(trimStart + 1L)
        val start = (effect.startMs + deltaSourceMs)
            .coerceIn(trimStart, maxOf(trimStart, trimEnd - length))
        return clampRange(clip, start, start + length)
    }

    /** Reset the four manual controls; range/enabled/strength are untouched. */
    fun withDefaults(effect: WorkspaceEffect): WorkspaceEffect = effect.copy(
        dashFactor = DEFAULT_FACTOR,
        dashVertical = DEFAULT_VERTICAL,
        dashHorizontal = DEFAULT_HORIZONTAL,
        dashBlur = DEFAULT_BLUR
    )
}
