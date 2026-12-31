package com.apexstudio.app.presentation.viewmodel

import com.apexstudio.app.domain.model.timeline.Keyframe
import com.apexstudio.app.domain.model.timeline.VideoAnimationProperty
import com.apexstudio.app.domain.model.timeline.syncSharedTimeline
import com.apexstudio.app.domain.model.timeline.updateSharedVideoClip
import com.apexstudio.app.domain.model.timeline.Curve

/**
 * Per-clip opacity controls for the Opacity bottom sheet.
 *
 * The sheet edits the SELECTED clip (any track, including PiP overlays)
 * at the LIVE playhead:
 *  - dragging the slider previews immediately (persist = false);
 *  - releasing the drag commits the streamed edit to disk once;
 *  - + pins the effective opacity at the playhead as a new key;
 *  - - removes the key at the playhead (nearest key when the playhead is
 *    not exactly on one), leaving every other property untouched.
 */
fun EditorViewModel.setClipOpacityLive(clipId: String, opacity: Float) {
    if (!opacity.isFinite()) return
    val project = _state.value.project ?: return
    val clip = project.sharedVideoClip(clipId) ?: return
    val playheadMs = livePlayheadMs().coerceIn(0L, project.durationMs.coerceAtLeast(0L))
    val value = opacity.coerceIn(0f, 1f)
    val synced = project.syncSharedTimeline()
    val updated = synced.updateSharedVideoClip(clipId) { current ->
        current.copy(opacity = value)
    }
    _state.update { state -> if (state.project?.id == project.id) state.copy(project = updated) else state }
}

/** Commit the streamed opacity drag to disk (one undo entry handled by the stream). */
fun EditorViewModel.commitClipOpacityLive(clipId: String) {
    flushProject()
}

/**
 * Pin the effective opacity at [timeMs] as a new opacity key.
 * Other properties are untouched.
 */
fun EditorViewModel.addClipOpacityKeyframeAt(clipId: String, timeMs: Long) {
    val project = _state.value.project ?: return
    val clip = project.clips.firstOrNull { it.id == clipId } ?: return
    val clampedTime = timeMs.coerceIn(0L, project.durationMs.coerceAtLeast(0L))
    val synced = project.syncSharedTimeline()
    val shared = synced.sharedVideoClip(clipId) ?: return
    if (shared.opacityKeyframes.any { it.timeMs == clampedTime }) return
    pushUndo()
    val effective = shared.opacityAt(clampedTime)
    val updated = synced.updateSharedVideoClip(clipId) { current ->
        current.copy(
            opacityKeyframes = current.opacityKeyframes + Keyframe(
                timeMs = clampedTime,
                value = effective,
                curve = Curve.SMOOTH
            )
        )
    }
    _state.update { state -> if (state.project?.id == project.id) state.copy(project = updated) else state }
    persistProject()
}

/**
 * Remove the opacity key at the playhead. When the playhead is not exactly
 * on a key the nearest key is removed.
 */
fun EditorViewModel.removeClipOpacityKeyframeAtPlayhead(clipId: String) {
    val project = _state.value.project?.syncSharedTimeline() ?: return
    val clip = project.sharedVideoClip(clipId) ?: return
    val playheadMs = livePlayheadMs()
    val exact = clip.opacityKeyframes.firstOrNull { it.timeMs == playheadMs }
        ?: clip.opacityKeyframes.minByOrNull { kotlin.math.abs(it.timeMs - playheadMs) }
        ?: return
    pushUndo()
    val updated = project.updateSharedVideoClip(clipId) { current ->
        current.copy(
            opacityKeyframes = current.opacityKeyframes.filterNot { it.timeMs == exact.timeMs }
        )
    }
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
    val project = _state.value.project ?: return 1f
    val clip = project.sharedVideoClip(clipId) ?: return 1f
    val playheadMs = livePlayheadMs()
    if (clip.opacityKeyframes.isEmpty()) return clip.opacity.coerceIn(0f, 1f)
    return clip.opacityAt(playheadMs)
}

fun EditorViewModel.openOpacityPanel() {
    val clipId = _state.value.selectedClipId
    if (clipId == null) return
    _state.update { it.copy(opacityPanelOpen = true) }
}

fun EditorViewModel.closeOpacityPanel() {
    _state.update { it.copy(opacityPanelOpen = false) }
}
