package com.apexstudio.app.data.timeline

import com.apexstudio.app.data.filter.GpuColorProfiles
import com.apexstudio.app.data.filter.GpuFilterConfig
import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.domain.model.MediaClip
import java.util.UUID
import kotlin.math.abs

/**
 * Pure, deterministic CapCut-style timeline smoothness helpers shared by
 * live preview, gestures, and export (`preview == export`).
 */
object TimelineSmoothnessPresets {

    const val MIN_TRANSITION_DURATION_MS = 100L
    const val MAX_TRANSITION_DURATION_MS = 3_000L
    const val DEFAULT_SNAP_THRESHOLD_MS = 150L
    const val DEFAULT_MIN_BEAT_SEGMENT_MS = 250L

    /**
     * Creates real stacked overlay echo layers from [sourceClip] in a
     * staircase pattern: each duplicate lands on its own overlay track, starts
     * [staggerMs] later than the previous layer, and steps opacity down so
     * preview and export render the exact same ghost/echo effect.
     */
    fun createStaircaseEchoLayers(
        sourceClip: MediaClip,
        sourceStartMs: Long,
        existingClips: List<MediaClip>,
        layerCount: Int = 3,
        staggerMs: Long = 180L,
        baseOpacity: Float = 0.72f,
        opacityStep: Float = 0.20f
    ): List<MediaClip> {
        val count = layerCount.coerceIn(1, 6)
        val safeStagger = staggerMs.coerceIn(40L, 1_500L)
        val nextTrackBase = (existingClips.maxOfOrNull { it.trackIndex } ?: 0) + 1
        return (1..count).map { idx ->
            val layerOpacity = (baseOpacity - (idx - 1) * opacityStep).coerceIn(0.15f, 1.0f)
            val offsetMs = (sourceStartMs + idx * safeStagger).coerceAtLeast(0L)
            sourceClip.copy(
                id = UUID.randomUUID().toString(),
                name = "${sourceClip.name} · Echo $idx",
                trackIndex = nextTrackBase + (idx - 1),
                type = ClipType.OVERLAY,
                timelineOffsetMs = offsetMs,
                pipX = 0.5f,
                pipY = 0.5f,
                pipScale = 1.0f,
                pipOpacity = layerOpacity,
                isMuted = true,
                volume = 0f
            )
        }
    }

    /**
     * Returns sorted, strictly-interior beat split timestamps inside
     * `[clipStartMs + minSegmentMs, clipEndMs - minSegmentMs]` while enforcing
     * [minSegmentMs] between consecutive hard cuts so no slivers are produced.
     */
    fun computeBeatCutTimestamps(
        clipStartMs: Long,
        clipEndMs: Long,
        beatMarkersMs: List<Long>,
        minSegmentMs: Long = DEFAULT_MIN_BEAT_SEGMENT_MS
    ): List<Long> {
        val safeMin = minSegmentMs.coerceAtLeast(100L)
        if (clipEndMs - clipStartMs < safeMin * 2L) return emptyList()
        val lower = clipStartMs + safeMin
        val upper = clipEndMs - safeMin
        val result = mutableListOf<Long>()
        var lastAccepted = clipStartMs
        beatMarkersMs.sorted().distinct().forEach { beat ->
            if (beat in lower..upper && beat - lastAccepted >= safeMin && clipEndMs - beat >= safeMin) {
                result.add(beat)
                lastAccepted = beat
            }
        }
        return result
    }

    /** Collects all main-track cumulative seam edges and overlay start/end seams. */
    fun collectClipSeamTimesMs(clips: List<MediaClip>): List<Long> {
        val seams = mutableSetOf<Long>()
        var mainCursor = 0L
        seams.add(0L)
        clips.filter { it.trackIndex == 0 && it.type != ClipType.OVERLAY }.forEach { clip ->
            mainCursor += clip.effectiveDurationMs()
            seams.add(mainCursor)
        }
        clips.filter { it.type == ClipType.OVERLAY }.forEach { ov ->
            seams.add(ov.timelineOffsetMs.coerceAtLeast(0L))
            seams.add((ov.timelineOffsetMs + ov.effectiveDurationMs()).coerceAtLeast(0L))
        }
        return seams.sorted()
    }

    /** Snaps [timeMs] to the nearest seam within [thresholdMs], else leaves unchanged. */
    fun snapPlayheadToNearestSeam(
        timeMs: Long,
        seamTimesMs: List<Long>,
        thresholdMs: Long = DEFAULT_SNAP_THRESHOLD_MS
    ): Long {
        if (seamTimesMs.isEmpty() || thresholdMs <= 0L) return timeMs
        val nearest = seamTimesMs.minByOrNull { abs(it - timeMs) } ?: return timeMs
        return if (abs(nearest - timeMs) <= thresholdMs) nearest else timeMs
    }

    /** Manual transition duration clamp (`0.1s` .. `3.0s`). */
    fun clampTransitionDurationMs(durationMs: Long): Long =
        durationMs.coerceIn(MIN_TRANSITION_DURATION_MS, MAX_TRANSITION_DURATION_MS)

    /** Real Warm Golden Grade config backed by [GpuColorProfiles.GOLDEN_HOUR]. */
    fun warmGoldenGradeConfig(): GpuFilterConfig = GpuColorProfiles.GOLDEN_HOUR.config
}
