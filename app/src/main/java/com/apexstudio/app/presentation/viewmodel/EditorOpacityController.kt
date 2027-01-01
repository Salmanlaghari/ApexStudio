package com.apexstudio.app.presentation.viewmodel

import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.domain.model.KeyframeParam
import com.apexstudio.app.domain.model.timeline.Curve
import com.apexstudio.app.domain.model.timeline.VideoAnimationProperty
import com.apexstudio.app.domain.model.timeline.removeOpacityKeyframeAt
import com.apexstudio.app.domain.model.timeline.sharedVideoClip
import com.apexstudio.app.domain.model.timeline.syncSharedTimeline
import com.apexstudio.app.domain.model.timeline.updateSharedVideoClip
import com.apexstudio.app.domain.model.timeline.upsertAnimationValue
import kotlinx.coroutines.flow.update

/**
 * Per-clip opacity controls for the Opacity bottom sheet.
 *
 * Mirrors the proven [EditorViewModel.addKeyframe] / [EditorViewModel.removeKeyframe]
 * pattern: sync the shared timeline, apply a single [updateSharedVideoClip]
 * transform, mirror back into [_state], persist.
 */
fun EditorViewModel.setClipOpacityLive(clipId: String, opacity: Float) {
    if (!opacity.isFinite()) return
    val original = _state.value.project ?: return
    val synced = original.syncSharedTimeline()
    val clip = synced.sharedVideoClip(clipId) ?: return
    val value = opacity.coerceIn(0f, 1f)
    val updated = synced.updateSharedVideoClip(clipId) { current ->
        current.copy(opacity = value)
    }
    _state.update { current -> if (current.project?.id == original.id) current.copy(project = updated) else current }
}

/** Commit the streamed opacity drag to disk (one undo entry handled by the stream). */
fun EditorViewModel.commitClipOpacityLive(clipId: String) {
    flushProject()
}

/**
 * Pin the effective opacity at [timeMs] as a new opacity key via the canonical
 * [VideoClip.upsertAnimationValue] OPACITY path (used by [EditorViewModel.addKeyframe]).
 * Other properties are untouched.
 */
fun EditorViewModel.addClipOpacityKeyframeAt(clipId: String, timeMs: Long) {
    val original = _state.value.project ?: return
    val targetTime = timeMs.coerceIn(0L, original.durationMs.coerceAtLeast(0L))
    val synced = original.syncSharedTimeline(importLegacyAnimation = true)
    val shared = synced.sharedVideoClip(clipId) ?: return
    // Idempotent: do not add a second key at an existing time.
    if (shared.opacityKeyframes.any { it.timeMs == targetTime }) return
    // Sample effective opacity AFTER syncSharedTimeline(importLegacyAnimation = true)
    // so legacy (MediaClip keyframe track) opacity keys are counted.
    val effective = if (shared.opacityKeyframes.isEmpty()) shared.opacity else shared.opacityAt(targetTime)
    pushUndo()
    val updated = synced.updateSharedVideoClip(clipId) { current ->
        current.upsertAnimationValue(
            VideoAnimationProperty.OPACITY, targetTime, effective, curve = Curve.SMOOTH
        )
    }
    _state.update { current -> if (current.project?.id == original.id) current.copy(project = updated) else current }
    persistProject()
}

/**
 * Remove the opacity key at the playhead via the canonical
 * [VideoClip.removeOpacityKeyframeAt] extension used by [EditorTimelineController].
 */
fun EditorViewModel.removeClipOpacityKeyframeAtPlayhead(clipId: String) {
    val original = _state.value.project ?: return
    val project = original.syncSharedTimeline()
    val clip = project.sharedVideoClip(clipId) ?: return
    val playheadMs = livePlayheadMs()
    val exact = clip.opacityKeyframes.firstOrNull { it.timeMs == playheadMs }
        ?: clip.opacityKeyframes.minByOrNull { kotlin.math.abs(it.timeMs - playheadMs) }
        ?: return
    pushUndo()
    val synced = project.syncSharedTimeline(importLegacyAnimation = true)
    val updated = synced.updateSharedVideoClip(clipId) { current ->
        current.removeOpacityKeyframeAt(exact.timeMs)
    }
    _state.update { current -> if (current.project?.id == original.id) current.copy(project = updated) else current }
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

/**
 * Set the selected main-track photo clip's scale (zoom) at the live
 * playhead. First use seeds an identity keyframe so subsequent slider
 * moves edit that key (scale is always keyframe-backed by design; a
 * keyframe-less clip has no transform field to write).
 */
fun EditorViewModel.setPhotoClipScaleAtPlayhead(clipId: String, scale: Float) {
    val original = _state.value.project ?: return
    val clip = original.clips.firstOrNull { it.id == clipId } ?: return
    if (clip.isOverlayLayerClip) return
    val targetTime = livePlayheadMs().coerceIn(0L, original.durationMs.coerceAtLeast(0L))
    if (clip.keyframes.keyframes.isEmpty()) {
        // Seed an identity keyframe at the playhead, then set the scale.
        addKeyframe(clipId, targetTime)
        upsertKeyframeParam(clipId, targetTime, KeyframeParam.SCALE, scale.coerceIn(0.1f, 8f))
        return
    }
    upsertKeyframeParam(clipId, targetTime, KeyframeParam.SCALE, scale.coerceIn(0.1f, 8f))
}

/** Open / close the Photo Properties side panel. */
fun EditorViewModel.openPhotoPropertiesPanel() {
    val clipId = _state.value.selectedClipId
    val clip = _state.value.project?.clips?.firstOrNull { it.id == clipId }
    // Only image/photo clips (or video-only overlays that are stills).
    val isPhoto = clip != null && (
        clip.type == ClipType.IMAGE ||
            (clip.type == ClipType.OVERLAY && !clip.isOverlayLayerClip)
        )
    if (!isPhoto) return
    _state.update { it.copy(photoPropertiesPanelOpen = true) }
}

fun EditorViewModel.closePhotoPropertiesPanel() {
    _state.update { it.copy(photoPropertiesPanelOpen = false) }
}
