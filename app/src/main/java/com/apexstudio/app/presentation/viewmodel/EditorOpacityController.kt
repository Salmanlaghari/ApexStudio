package com.apexstudio.app.presentation.viewmodel

import com.apexstudio.app.domain.model.Keyframe
import com.apexstudio.app.domain.model.timeline.VideoAnimationProperty
import com.apexstudio.app.domain.model.timeline.opacityAtProjectTime
import com.apexstudio.app.domain.model.timeline.toProjectTimeMs

/**
 * Per-clip opacity controls for the Opacity bottom sheet.
 *
 * The sheet edits the SELECTED clip (any track, including PiP overlays)
 * at the LIVE playhead:
 *  - dragging the slider previews immediately (persist = false); once the
 *    clip already has opacity keys, the value is pinned at the playhead
 *    through the clip's own track (CapCut auto-keyframe semantics: curves
 *    are respected, other properties untouched, one undo entry per commit);
 *    with no opacity keys the drag moves the clip base value;
 *  - releasing the drag commits the streamed edit to disk once;
 *  - + pins the effective opacity at the playhead as a new key;
 *  - - removes the key at the playhead (nearest key when the playhead is
 *    not exactly on one), leaving every other property untouched.
 */
fun EditorViewModel.setClipOpacityLive(clipId: String, opacity: Float) {
    if (!opacity.isFinite()) return
    val project = _state.value.project?.syncSharedTimeline() ?: return
    val clip = project.sharedVideoClip(clipId) ?: return
    val playheadMs = livePlayheadMs().coerceIn(0L, project.durationMs.coerceAtLeast(0L))
    val hasKeys = clip.opacityKeyframes.isNotEmpty()
    // Keys are stored project-absolute on the shared track; the legacy clip
    // is untouched until commit, so preview samples through the shared model.
    val targetTimeMs = if (hasKeys) playheadMs else clip.inMs
    val value = opacity.coerceIn(0f, 1f)
    // Stream the change with persist=false so the preview follows the drag.
    // Releasing the drag commits once (commitClipOpacityLive).
    updateClip(clipId, persist = false) { current ->
        if (hasKeys) {
            // Keys live on the shared typed track; the legacy clip is only
            // the bridge. Write the sampled value back so the preview (which
            // samples the shared track) and the export stay in parity.
            val updated = current
                .upsertAnimationValue(VideoAnimationProperty.OPACITY, targetTimeMs, value, current.curveAt(targetTimeMs))
            updated
        } else {
            current.copy(opacity = value)
        }
    }
}

/** Commit the streamed opacity drag to disk (one undo entry handled by the stream). */
fun EditorViewModel.commitClipOpacityLive(clipId: String) {
    flushProject()
}

/**
 * Pin the effective opacity at [timeMs] (project-absolute when the clip is
 * on a track, clip-local for the base clip) as a new opacity key.
 * Other properties are untouched; keys keep their own curves.
 */
fun EditorViewModel.addClipOpacityKeyframeAt(clipId: String, timeMs: Long) {
    val original = _state.value.project ?: return
    val clip = original.clips.firstOrNull { it.id == clipId } ?: return
    val project = original.syncSharedTimeline()
    val shared = project.sharedVideoClip(clipId) ?: return
    val clampedTime = timeMs.coerceIn(0L, project.durationMs.coerceAtLeast(0L))
    if (shared.opacityKeyframes.any { it.timeMs == clampedTime }) return
    pushUndo()
    val effective = shared.opacityAtProjectTime(clampedTime)
    val updated = project.updateSharedVideoClip(clipId) { current ->
        current.addAnimationKeyframe(clampedTime, com.apexstudio.app.domain.model.timeline.Curve.SMOOTH)
            .upsertKeyframe(
                Keyframe(id = java.util.UUID.randomUUID().toString(), timeMs = clampedTime, opacity = effective)
            )
    }
    _state.update { state -> if (state.project?.id == original.id) state.copy(project = updated) else state }
    persistProject()
}

/**
 * Remove the opacity key at the playhead. When the playhead is not exactly
 * on a key the nearest key is removed so the - action always does
 * something; every other property key at that time is preserved.
 */
fun EditorViewModel.removeClipOpacityKeyframeAtPlayhead(clipId: String) {
    val project = _state.value.project?.syncSharedTimeline() ?: return
    val clip = project.sharedVideoClip(clipId) ?: return
    val playheadMs = livePlayheadMs()
    val exact = clip.opacityKeyframes.firstOrNull { it.timeMs == playheadMs }
        ?: clip.opacityKeyframes.minByOrNull { kotlin.math.abs(it.timeMs - playheadMs) }
        ?: return
    pushUndo()
    val updated = project.updateSharedVideoClip(clipId) { it.removeOpacityKeyframeAt(exact.timeMs) }
    _state.update { state -> if (state.project?.id == project.id) state.copy(project = updated) else state }
    persistProject()
}

/** True when the clip has any opacity key (drives the sheet's keyframe signal). */
fun EditorViewModel.clipHasOpacityKeyframe(clipId: String): Boolean =
    _state.value.project?.syncSharedTimeline()?.sharedVideoClip(clipId)
        ?.opacityKeyframes?.isNotEmpty() == true

/**
 * Effective opacity at the live playhead for a clip, sampling the typed
 * track (curves included) when keys exist, else the clip base value.
 */
fun EditorViewModel.clipOpacityAtPlayhead(clipId: String): Float {
    val project = _state.value.project?.syncSharedTimeline() ?: return 1f
    val clip = project.sharedVideoClip(clipId) ?: return 1f
    val playheadMs = livePlayheadMs()
    if (clip.opacityKeyframes.isEmpty()) return clip.opacity.coerceIn(0f, 1f)
    // The shared track is project-absolute; map the playhead into it.
    return clip.opacityAtProjectTime(clip.toProjectTimeMs((playheadMs - clip.inMs).coerceAtLeast(0L)))
}