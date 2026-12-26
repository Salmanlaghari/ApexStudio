package com.apexstudio.app.presentation.viewmodel

import com.apexstudio.app.data.timeline.TimelineSmoothnessPresets
import com.apexstudio.app.domain.model.ClipType
import kotlinx.coroutines.flow.update

/**
 * Applies the Staircase Echo overlay preset onto the selected clip (or first
 * main-track clip). Duplicates the real clip onto staggered overlay lanes with
 * decreasing opacity so preview and export match.
 */
fun EditorViewModel.applyStaircaseEchoPreset(
    sourceClipId: String? = _state.value.selectedClipId,
    layerCount: Int = 3,
    staggerMs: Long = 180L,
    baseOpacity: Float = 0.72f,
    opacityStep: Float = 0.20f
): Int {
    val project = _state.value.project ?: return 0
    val source = project.clips.firstOrNull { it.id == sourceClipId }
        ?: project.clips.firstOrNull { it.trackIndex == 0 && it.type != ClipType.OVERLAY }
        ?: return 0
    val sourceStartMs = if (isMainTrack(source)) {
        v1StartBefore(project.clips, source.id)
    } else {
        source.timelineOffsetMs
    }
    val echoes = TimelineSmoothnessPresets.createStaircaseEchoLayers(
        sourceClip = source,
        sourceStartMs = sourceStartMs,
        existingClips = project.clips,
        layerCount = layerCount,
        staggerMs = staggerMs,
        baseOpacity = baseOpacity,
        opacityStep = opacityStep
    )
    if (echoes.isEmpty()) return 0
    pushUndo()
    val updated = project.clips + echoes
    val totalMs = computeTimelineDurationMs(updated, project.audioTracks, project.transitions)
    _state.update { st ->
        st.project?.let { p ->
            st.copy(
                project = p.copy(clips = updated, durationMs = totalMs),
                durationMs = totalMs,
                selectedOverlayClipId = echoes.first().id
            )
        } ?: st
    }
    refreshTimelineDuration()
    return echoes.size
}

/**
 * Splits a main-track clip cleanly into hard cuts at detected beat markers
 * (`state.beatMarkersMs`, produced by `AudioBeatDetector`). Splits right-to-left
 * so earlier timestamps remain accurate.
 */
fun EditorViewModel.applyBeatHardCuts(
    clipId: String? = _state.value.selectedClipId,
    minSegmentMs: Long = TimelineSmoothnessPresets.DEFAULT_MIN_BEAT_SEGMENT_MS
): Int {
    val state = _state.value
    val project = state.project ?: return 0
    val target = project.clips.firstOrNull { it.id == clipId && isMainTrack(it) }
        ?: project.clips.firstOrNull { isMainTrack(it) }
        ?: return 0
    val startMs = v1StartBefore(project.clips, target.id)
    val endMs = startMs + target.effectiveDurationMs()
    val cuts = TimelineSmoothnessPresets.computeBeatCutTimestamps(
        clipStartMs = startMs,
        clipEndMs = endMs,
        beatMarkersMs = state.beatMarkersMs,
        minSegmentMs = minSegmentMs
    )
    if (cuts.isEmpty()) return 0
    // Apply from latest beat to earliest so the left segment id stays target.id.
    for (cutMs in cuts.asReversed()) {
        splitClip(target.id, cutMs)
    }
    return cuts.size
}

/** Applies the real Warm Golden (`GOLDEN_HOUR`) GPU colour grade to the selected clip. */
fun EditorViewModel.applyWarmGoldenGrade(clipId: String? = _state.value.selectedClipId): Boolean {
    val project = _state.value.project ?: return false
    val target = project.clips.firstOrNull { it.id == clipId }
        ?: project.clips.firstOrNull { isMainTrack(it) }
        ?: return false
    val grade = TimelineSmoothnessPresets.warmGoldenGradeConfig()
    pushUndo()
    _state.update { st ->
        val p = st.project ?: return@update st
        st.copy(
            project = p.copy(
                clips = p.clips.map { clip ->
                    if (clip.id == target.id) clip.copy(gpuFilterConfig = grade) else clip
                }
            )
        )
    }
    return true
}

/** Snaps the live playhead cleanly to the nearest clip seam within [thresholdMs]. */
fun EditorViewModel.snapPlayheadToSeam(
    thresholdMs: Long = TimelineSmoothnessPresets.DEFAULT_SNAP_THRESHOLD_MS
): Long {
    val st = _state.value
    val project = st.project ?: return st.currentTimeMs
    val seams = TimelineSmoothnessPresets.collectClipSeamTimesMs(project.clips)
    val snapped = TimelineSmoothnessPresets.snapPlayheadToNearestSeam(st.currentTimeMs, seams, thresholdMs)
    if (snapped != st.currentTimeMs) {
        seekTo(snapped)
    }
    return snapped
}
