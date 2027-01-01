package com.apexstudio.app.presentation.viewmodel

import com.apexstudio.app.domain.model.timeline.Curve
import com.apexstudio.app.domain.model.timeline.VideoAnimationProperty
import com.apexstudio.app.domain.model.timeline.removeOpacityKeyframeAt
import com.apexstudio.app.domain.model.timeline.sharedVideoClip
import com.apexstudio.app.domain.model.timeline.syncSharedTimeline
import com.apexstudio.app.domain.model.timeline.updateSharedVideoClip
import com.apexstudio.app.domain.model.timeline.upsertAnimationValue
import com.apexstudio.app.domain.model.isPhotoClip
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
 * Live (non-persisting) speed update for streamed drags: mutates the clip
 * and refreshes the timeline duration but does not write to disk until
 * [commitClipSpeedLive]. Mirrors [setClipSpeed] without the per-tick persist.
 */
fun EditorViewModel.setClipSpeedLive(clipId: String, multiplier: Float) {
    val clamped = multiplier.coerceIn(0.1f, 10f)
    // Non-persisting: no refreshTimelineDuration() (that persists) and no
    // disk write per tick. Duration refreshes on commit.
    updateClip(clipId, persist = false) { it.copy(speedMultiplier = clamped, speedPoints = emptyList()) }
    _state.update { it.copy(playbackSpeed = clamped) }
}

/** Commit a streamed speed drag (called from onValueChangeFinished). */
fun EditorViewModel.commitClipSpeedLive(clipId: String) {
    persistProject()
    refreshTimelineDuration()
}

/**
 * Live (non-persisting) volume update for streamed drags; commit with
 * [commitClipVolumeLive] on drag finish.
 */
fun EditorViewModel.setClipVolumeLive(clipId: String, volume: Float) {
    val safe = volume.coerceIn(0f, 2f)
    updateClip(clipId, persist = false) { it.copy(volume = safe) }
}

/** Commit a streamed volume drag (called from onValueChangeFinished). */
fun EditorViewModel.commitClipVolumeLive(clipId: String) {
    persistProject()
}

/**
 * Live (non-persisting) opacity **keyframe** at [playheadMs] on the shared
 * typed track: streams per drag tick without a disk write, seeding the key
 * with the clip's current effective opacity when none exists. Commit with
 * [commitClipOpacityLive] on drag finish. Reads and writes the same source
 * (shared typed opacity keyframes) so the slider and the key never diverge.
 */
fun EditorViewModel.setClipOpacityKeyframeLive(clipId: String, opacity: Float, playheadMs: Long) {
    if (!opacity.isFinite()) return
    val original = _state.value.project ?: return
    val targetTime = playheadMs.coerceIn(0L, original.durationMs.coerceAtLeast(0L))
    val synced = original.syncSharedTimeline(importLegacyAnimation = true)
    val shared = synced.sharedVideoClip(clipId) ?: return
    val clamped = opacity.coerceIn(0f, 1f)
    val updated = synced.updateSharedVideoClip(clipId) { current ->
        current.upsertAnimationValue(
            VideoAnimationProperty.OPACITY, targetTime, clamped, curve = Curve.SMOOTH
        )
    }
    _state.update { current -> if (current.project?.id == original.id) current.copy(project = updated) else current }
}

/** Commit a streamed scale drag (called from onValueChangeFinished). */
fun EditorViewModel.commitClipScaleLive(clipId: String) {
    persistProject()
}

/**
 * Live (non-persisting) scale at [playheadMs]: writes ONLY a SCALE key on
 * the shared typed track via [VideoClip.upsertAnimationValue] SCALE, so it
 * never writes OPACITY/VOLUME keys (which would override base values and
 * conflict with clip-wide writes). Commit with [commitClipScaleLive].
 */
fun EditorViewModel.setClipScaleAtPlayheadLive(clipId: String, scale: Float, playheadMs: Long) {
    val original = _state.value.project ?: return
    val targetTime = playheadMs.coerceIn(0L, original.durationMs.coerceAtLeast(0L))
    val clamped = scale.coerceIn(0.1f, 8f)
    val synced = original.syncSharedTimeline(importLegacyAnimation = true)
    val updated = synced.updateSharedVideoClip(clipId) { current ->
        // Scale-only upsert: leaves opacity/volume/other tracks untouched.
        current.upsertAnimationValue(
            VideoAnimationProperty.SCALE, targetTime, clamped, curve = Curve.SMOOTH
        )
    }
    _state.update { current -> if (current.project?.id == original.id) current.copy(project = updated) else current }
}

/** Commit a streamed scale drag (called from onValueChangeFinished). */
fun EditorViewModel.commitClipScaleLive(clipId: String) {
    persistProject()
}

/**
 * Set the selected photo clip's scale (zoom) at [playheadMs].
 *
 * Writes ONLY a SCALE key via [VideoClip.upsertAnimationValue] SCALE — never
 * a full-keyframe seed, so it does not create/override OPACITY or VOLUME
 * keys that would shadow the clip base values. A keyframe-less clip gets a
 * scale-only key directly (no identity seed). Overlay layer clips store an
 * absolute overlay transform on the shared track, so the same path scales
 * them; there is no separate pipScale field to write from a slider.
 */
/** Open / close the Photo Properties side panel. */
fun EditorViewModel.openPhotoPropertiesPanel(overlayIsVideo: Map<String, Boolean> = emptyMap()) {
    val clipId = _state.value.selectedClipId
    val clip = _state.value.project?.clips?.firstOrNull { it.id == clipId } ?: return
    // One shared predicate (domain MediaClip.isPhotoClip) — the same one the
    // EditorScreen render uses — so open and render can never disagree.
    // NOTE: isOverlayLayerClip is true for EVERY ClipType.OVERLAY, so it is
    // deliberately not used here.
    if (!clip.isPhotoClip(overlayIsVideo)) return
    _state.update { it.copy(photoPropertiesPanelOpen = true) }
}

fun EditorViewModel.closePhotoPropertiesPanel() {
    _state.update { it.copy(photoPropertiesPanelOpen = false) }
}
