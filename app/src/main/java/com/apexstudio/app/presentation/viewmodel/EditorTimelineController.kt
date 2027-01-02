package com.apexstudio.app.presentation.viewmodel

import android.util.Log
import androidx.lifecycle.viewModelScope
import com.apexstudio.app.domain.model.*
import com.apexstudio.app.presentation.state.*
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import com.apexstudio.app.domain.model.timeline.Curve
import com.apexstudio.app.domain.model.timeline.KeyframeRuntime
import com.apexstudio.app.domain.model.timeline.VideoAnimationProperty
import com.apexstudio.app.domain.model.timeline.addAnimationKeyframe
import com.apexstudio.app.domain.model.timeline.animationKeyframeTimes
import com.apexstudio.app.domain.model.timeline.addAnimationKeyframeAt
import com.apexstudio.app.domain.model.timeline.copyAnimationKeyframe
import com.apexstudio.app.domain.model.timeline.moveAnimationKeyframe
import com.apexstudio.app.domain.model.timeline.removeAnimationKeyframeAt
import com.apexstudio.app.domain.model.timeline.removeOpacityKeyframeAt
import com.apexstudio.app.domain.model.timeline.setAnimationCurveAt
import com.apexstudio.app.domain.model.timeline.upsertAnimationValue

import com.apexstudio.app.domain.model.timeline.clearAnimationKeyframes
import com.apexstudio.app.domain.model.timeline.replaceLegacyKeyframeAt
import com.apexstudio.app.domain.model.timeline.sharedKeyframeTrackFor
import com.apexstudio.app.domain.model.timeline.sharedTextItem
import com.apexstudio.app.domain.model.timeline.sharedVideoClip
import com.apexstudio.app.domain.model.timeline.moveVideoClipsWithKeyframes
import com.apexstudio.app.domain.model.timeline.syncSharedTimeline
import com.apexstudio.app.domain.model.timeline.updateSharedKeyframeTrack
import com.apexstudio.app.domain.model.timeline.updateSharedVideoClip
import com.apexstudio.app.domain.model.timeline.updateSharedTextItem
import com.apexstudio.app.domain.model.timeline.animationTransformAt
import com.apexstudio.app.ui.components.hasSyntheticDuration
/**
 * Minimum interval between [EditorState] position mirrors. The live
 * playhead ([EditorViewModel.playerPositionFlow]) still ticks at ~30Hz,
 * but the state copy is capped at ~10Hz so playback doesn't recompose
 * the whole editor 30x/s.
 */
private const val POSITION_STATE_SYNC_MIN_INTERVAL_MS = 100L

/** Persist the selected main-track clip's composition placement choice. */
fun EditorViewModel.setVideoFitMode(clipId: String, mode: VideoFitMode) {
    val project = _state.value.project ?: return
    val clip = project.clips.firstOrNull { it.id == clipId } ?: return
    // Main-track stills use the same Fit/Cover framing as video (the preview
    // and project export both apply clip.videoFitMode to IMAGE clips), so the
    // top-bar Fit/Cover control must reach photo clips too.
    val canChangeFit = clip.type == ClipType.VIDEO || clip.type == ClipType.IMAGE
    if (!canChangeFit || clip.videoFitMode == mode) return
    pushUndo()
    _state.update { state ->
        val current = state.project ?: return@update state
        state.copy(project = current.copy(clips = current.clips.map {
            if (it.id == clipId) it.copy(videoFitMode = mode) else it
        }))
    }
    persistProject(refreshLegacyClipFields = true)
}


fun EditorViewModel.togglePlay() = setPlaying(!_state.value.isPlaying)

fun EditorViewModel.setPlaying(v: Boolean) {
    // Replay is a project seek, not a seek to the last selected source's trim head.
    // Reset both clocks before observers start the video and placed-audio players.
    if (v && !_state.value.isPlaying && _state.value.durationMs > 0L && livePlayheadMs() >= _state.value.durationMs) {
        seekTo(0L)
    }
    _state.update { it.copy(isPlaying = v) }
    // Pausing: flush the live position into the state mirror so every
    // state reader (timecode, trim panel, split) sees the exact frame
    // playback stopped on, not a up-to-100ms-stale mirror.
    if (!v) {
        val live = livePlayheadMs().coerceIn(0L, _state.value.durationMs.coerceAtLeast(0L))
        lastPositionStateSyncAtMs = android.os.SystemClock.uptimeMillis()
        _playerPosition.value = live
        _state.update { it.copy(playerPositionMs = live, currentTimeMs = live) }
    }
}

fun EditorViewModel.seekTo(ms: Long) {
    // Seek: the live value AND the state mirror move together, so the
    // playhead, timecode and every action read the same position.
    val clamped = ms.coerceIn(0, _state.value.durationMs)
    _playerPosition.value = clamped
    lastPositionStateSyncAtMs = android.os.SystemClock.uptimeMillis()
    _state.update {
        it.copy(currentTimeMs = clamped, playerPositionMs = clamped)
    }
}

fun EditorViewModel.stepFrame(forward: Boolean) {
    // Stop playback before moving the playhead: otherwise the player loop
    // can immediately replace the frame we just stepped to.
    setPlaying(false)
    // Step from the LIVE playhead: the state mirror can lag it by up to
    // 100ms, and stepping from the stale mirror would jump backwards.
    val base = livePlayheadMs()
    val state = _state.value
    val duration = state.durationMs.coerceAtLeast(0L)
    val fps = state.project?.fps?.takeIf { it > 0 } ?: 60
    val next = TimelineFrameMath.step(base, forward, fps, duration)
    _playerPosition.value = next
    lastPositionStateSyncAtMs = android.os.SystemClock.uptimeMillis()
    _state.update { it.copy(currentTimeMs = next, playerPositionMs = next) }
}

fun EditorViewModel.setZoom(z: Float) = _state.update { it.copy(zoomLevel = z.coerceIn(0.2f, 4f)) }

fun EditorViewModel.multiplyZoom(factor: Float) = _state.update {
    val current = it.zoomLevel
    val next = (current * factor).coerceIn(0.2f, 4f)
    it.copy(zoomLevel = next)
}

fun EditorViewModel.fitTimelineToScreen(viewportPx: Float = 1000f) = _state.update {
    val totalMs = it.durationMs.coerceAtLeast(5000L)
    val target = (viewportPx / (totalMs * 0.12f)).coerceIn(0.2f, 4f)
    it.copy(zoomLevel = target)
}

fun EditorViewModel.selectTool(t: EditorTool) = _state.update { it.copy(selectedTool = t) }

fun EditorViewModel.selectClip(id: String?) = _state.update { state ->
    // Selecting a different clip ends any Mega Pack live preview
    // targeting the previous clip (its loop/render hooks key off
    // the target clip id).
    val state = if (state.megaPreview != null && state.megaPreview.clipId != id) {
        state.copy(megaPreview = null)
    } else state
    val clip = id?.let { clipId -> state.project?.clips?.firstOrNull { it.id == clipId } }
    // Universal tap-to-edit: picking a clip clears every other item
    // kind (audio, text, sticker, adjustment + grade mirror,
    // transition junction, marker) via the shared transform.
    // Deselecting (id == null) only drops the clip/canvas selection.
    val base = if (id != null) state.clearedItemSelection() else state
    base.copy(
        // Re-keep a Mega Pack preview targeting this same clip.
        megaPreview = state.megaPreview?.takeIf { it.clipId == id },
        selectedClipId = id,
        // Single selection: picking an OVERLAY clip on the timeline
        // also selects it on the preview canvas (so the transform box
        // shows); picking anything else clears the canvas selection.
        selectedOverlayClipId = if (clip?.isOverlayLayerClip == true) id else null,
        // Preserve an already-open properties panel when tapping
        // another overlay (it retargets); never auto-open it on tap.
        overlayPropsOpen = if (clip?.isOverlayLayerClip == true) state.overlayPropsOpen else false,
        activeGpuFilterConfig = clip?.gpuFilterConfig ?: com.apexstudio.app.data.filter.GpuFilterConfig(),
        chromaKeySettings = clip?.chromaKeySettings ?: clip?.backgroundReplace?.chromaKeySettings
            ?: com.apexstudio.app.domain.model.ChromaKeySettings()
    )
}

/**
 * Single source of truth for the playhead: the LIVE flow
 * ([EditorViewModel.playerPositionFlow]) IS the position (driven by
 * player.currentPosition in the EditorScreen loop). The [EditorState]
 * copy ([playerPositionMs] / [currentTimeMs]) is a ~10Hz mirror so
 * playback ticks don't recompose the whole editor — see
 * [EditorViewModel._playerPosition]. Seeks / pauses / user actions
 * force a mirror sync ([forceStateSync]).
 */
fun EditorViewModel.setPlayerPosition(ms: Long, forceStateSync: Boolean = false) {
    _playerPosition.value = ms
    val now = android.os.SystemClock.uptimeMillis()
    if (forceStateSync || now - lastPositionStateSyncAtMs >= POSITION_STATE_SYNC_MIN_INTERVAL_MS) {
        lastPositionStateSyncAtMs = now
        _state.update { it.copy(playerPositionMs = ms, currentTimeMs = ms) }
    }
}

fun EditorViewModel.setPlayerDuration(ms: Long) = _state.update { it.copy(playerDurationMs = ms) }

fun EditorViewModel.setPlayerReady(ready: Boolean) = _state.update { it.copy(isPlayerReady = ready) }

// Phase A: separate "buffering" signal from "ready". The Player.Listener
// calls this with (playbackState == Player.STATE_BUFFERING). We keep
// isPlayerReady semantically unchanged — STATE_READY is the source of
// truth for "first frame painted" so the rest of the UI (filters,
// transforms, overlays) keeps gating on isPlayerReady as before.
fun EditorViewModel.setBuffering(buffering: Boolean) = _state.update { it.copy(isBuffering = buffering) }

fun EditorViewModel.setVideoSize(width: Int, height: Int) = _state.update { it.copy(videoWidth = width, videoHeight = height) }


fun EditorViewModel.setCropMode(enabled: Boolean) = _state.update { it.copy(cropMode = enabled) }

fun EditorViewModel.setCropRect(rect: CropRect) = _state.update { it.copy(cropRect = rect) }

fun EditorViewModel.applyCropAspect(aspect: CropAspect) {
    _state.update { s ->
        val target = aspect.ratio ?: return@update s.copy(cropAspect = aspect)
        val current = s.cropRect
        val currentAspect = current.width / current.height
        val (newW, newH) = if (currentAspect > target) {
            val w = (current.height * target).coerceAtMost(1f)
            w to current.height
        } else {
            val h = (current.width / target).coerceAtMost(1f)
            current.width to h
        }
        val cx = (current.left + current.right) / 2f
        val cy = (current.top + current.bottom) / 2f
        val l = (cx - newW / 2f).coerceIn(0f, 1f - newW)
        val t = (cy - newH / 2f).coerceIn(0f, 1f - newH)
        s.copy(
            cropAspect = aspect,
            cropRect = CropRect(l, t, l + newW, t + newH)
        )
    }
}

fun EditorViewModel.resetCrop() = _state.update { it.copy(cropRect = CropRect.Full, cropAspect = CropAspect.FREE) }

fun EditorViewModel.openSpeedPanel() = _state.update { it.copy(speedPanelOpen = true) }

fun EditorViewModel.closeSpeedPanel() = _state.update { it.copy(speedPanelOpen = false) }

fun EditorViewModel.setPlaybackSpeed(speed: Float) = _state.update { it.copy(playbackSpeed = speed.coerceIn(0.1f, 10f)) }


fun EditorViewModel.setOpticalFlowMotionBlur(enabled: Boolean, intensity: Float = _state.value.opticalFlowBlurIntensity) {
    _state.update { it.copy(opticalFlowMotionBlur = enabled, opticalFlowBlurIntensity = intensity.coerceIn(0f, 1f)) }
}


fun EditorViewModel.setSpeedRampCurvePreset(preset: String) {
    _state.update { it.copy(speedRampCurvePreset = preset) }
}


fun EditorViewModel.setClipSpeed(clipId: String, multiplier: Float) {
    val clamped = multiplier.coerceIn(0.1f, 10f)
    // A constant speed supersedes any variable curve: the curve is
    // cleared so the two can never disagree about the clip's rate.
    // Recompute the timeline duration because clearing a curve
    // restores the clip's plain trimmed span.
    updateClip(clipId) { it.copy(speedMultiplier = clamped, speedPoints = emptyList()) }
    _state.update { it.copy(playbackSpeed = clamped) }
    refreshTimelineDuration()
}

/**
 * Apply a variable speed curve to a clip. [points] is sanitised
 * (sorted, clamped, endpoints pinned); an empty/sanitised-to-empty
 * list clears the curve. Also recomputes the timeline duration —
 * a curve changes the clip's output length.
 */
fun EditorViewModel.setClipSpeedPoints(clipId: String, points: List<SpeedPoint>) {
    val clean = SpeedCurveMath.sanitize(points)
    updateClip(clipId) {
        it.copy(
            speedPoints = clean,
            speedCurve = if (clean.isNotEmpty()) SpeedCurve.RAMP else it.speedCurve
        )
    }
    if (clean.isEmpty()) {
        _state.update { it.copy(speedRampCurvePreset = "CUSTOM") }
    }
    refreshTimelineDuration()
}

/** One-tap curve presets (Slow-mo / Fast / Ramp In / Ramp Out / Bullet Time). */
fun EditorViewModel.applySpeedCurvePreset(clipId: String, preset: SpeedCurveMath.CurvePreset) {
    setClipSpeedPoints(clipId, preset.points)
    _state.update { it.copy(speedRampCurvePreset = preset.name) }
}

/**
 * Recompute [EditorState.durationMs] from the current clips after a
 * change that can alter a clip's output length (curve edit / clear,
 * trim, add/remove). Mirrors [trimClip]: the playhead is clamped
 * into the new total so it can never strand past the end.
 */
fun EditorViewModel.refreshTimelineDuration() {
    // Clamp from the LIVE playhead (the state mirror can lag it by up
    // to 100ms) for the STATE mirror. The LIVE flow is clamped
    // separately below from its CURRENT value (atomic update) — NOT
    // from the stale liveBefore snapshot: the 33ms playback loop keeps
    // advancing live while _state.update runs, so writing liveBefore
    // back would clobber the loop's newer tick and snap the playhead
    // backward during playback.
    val liveBefore = livePlayheadMs()
    var newDurationMs: Long? = null
    _state.update { s ->
        val clips = s.project?.clips ?: return@update s
        val newDuration = computeTimelineDurationMs(clips, s.project?.audioTracks ?: emptyList(), s.project?.transitions ?: emptyList())
        newDurationMs = newDuration
        val newPlayhead = liveBefore.coerceIn(0L, newDuration)
        s.copy(
            project = s.project?.copy(clips = clips, durationMs = newDuration),
            durationMs = newDuration,
            playerPositionMs = newPlayhead,
            currentTimeMs = newPlayhead
        )
    }
    // Live clamp: only ever pulls live DOWN to the new duration bound
    // (when the duration shrank below the current position); if live
    // is already within bounds this is a no-op, never a backward snap.
    newDurationMs?.let { d -> _playerPosition.update { it.coerceIn(0L, d) } }
    // updateClip() already persisted once with the pre-refresh
    // duration; persist again so disk state matches.
    persistProject()
}


fun EditorViewModel.setClipSpeedCurve(clipId: String, curve: SpeedCurve) =
    updateClip(clipId) { it.copy(speedCurve = curve) }


fun EditorViewModel.setClipSpeedRamp(clipId: String, start: Float, end: Float) {
    val s = start.coerceIn(0.1f, 10f)
    val e = end.coerceIn(0.1f, 10f)
    updateClip(clipId) { it.copy(rampStartSpeed = s, rampEndSpeed = e, speedCurve = SpeedCurve.RAMP) }
}


fun EditorViewModel.applySpeedPreset(clipId: String, preset: SpeedPreset) {
    setClipSpeed(clipId, preset.multiplier)
}


internal fun EditorViewModel.updateClip(
    clipId: String,
    persist: Boolean = true,
    transform: (MediaClip) -> MediaClip
) {
    _state.update { s ->
        val proj = s.project ?: return@update s
        val newClips = proj.clips.map { original ->
            if (original.id != clipId) original else {
                val changed = transform(original)
                if (changed.uri != original.uri) changed.copy(faceCropTrack = null) else changed
            }
        }
        val legacyAnimationChanged = newClips.any { changed ->
            proj.clips.firstOrNull { it.id == changed.id }?.keyframes != changed.keyframes
        }
        s.copy(project = proj.copy(clips = newClips).syncSharedTimeline(
            refreshLegacyAnimation = legacyAnimationChanged,
            refreshLegacyClipFields = true
        ))
    }
    if (persist) persistProject()
}


fun EditorViewModel.addKeyframe(clipId: String, timeMs: Long, transform: AnimatedTransform = AnimatedTransform.Identity) {
    val project = _state.value.project ?: return
    if (project.clips.none { it.id == clipId }) return
    // Add samples all typed properties first, then records the preview values at this time.
    pushUndo()
    val targetTime = timeMs.coerceIn(0L, project.durationMs.coerceAtLeast(0L))
    val keyframe = Keyframe(
        id = java.util.UUID.randomUUID().toString(),
        timeMs = targetTime,
        translateX = transform.translateX,
        translateY = transform.translateY,
        scale = transform.scale,
        rotationDeg = transform.rotationDeg,
        opacity = transform.opacity,
        volume = transform.volume,
        effectIntensity = transform.effectIntensity,
        filterIntensity = transform.filterIntensity,
        saturation = transform.saturation ?: 1f,
        curve = KeyframeCurve.BEZIER
    )
    val synced = project.syncSharedTimeline(importLegacyAnimation = true)
    val updated = synced.updateSharedVideoClip(clipId) { clip ->
        clip.addAnimationKeyframe(targetTime, Curve.SMOOTH).replaceLegacyKeyframeAt(keyframe)
    }
    _state.update { current -> if (current.project?.id == project.id) current.copy(project = updated) else current }
    persistProject()
}

/**
 * CapCut-style auto-keyframe: change one keyframeable parameter at
 * [timeMs] (Key-frame Studio slider, V1 pinch-to-zoom, ).
 *
 * - A keyframe within 150ms of [timeMs] is UPDATED in place — only
 *   the changed parameter moves (all other fields, including the
 *   saturation pin, are preserved). No new keyframe, no undo entry
 *   (drag streams call this repeatedly). This is an intentional gesture
 *   sampling window (not a frame-duration estimate): pinch-while-playing
 *   relies on it to avoid creating a keyframe on every playback frame.
 *   Keep it separate from frame stepping unless the gesture sampling policy
 *   is changed as well.
 * - Otherwise, if the track is non-empty, a NEW keyframe is inserted
 *   at [timeMs] (other fields = interpolated values at [timeMs],
 *   saturation pins the current effective factor) with one undo entry.
 * - If the track is EMPTY this is a no-op returning false: the first
 *   keyframe stays manual (the "+" button), exactly like CapCut.
 */
/**
 * Apply a single parameter change to a Keyframe.
 * Maps KeyframeParam enum to the corresponding Keyframe field.
 */
private fun Keyframe.withParam(param: KeyframeParam, value: Float): Keyframe = when (param) {
    KeyframeParam.TRANSLATE_X -> copy(translateX = value)
    KeyframeParam.TRANSLATE_Y -> copy(translateY = value)
    KeyframeParam.SCALE -> copy(scale = value)
    KeyframeParam.ROTATION -> copy(rotationDeg = value)
    KeyframeParam.OPACITY -> copy(opacity = value)
    KeyframeParam.VOLUME -> copy(volume = value)
    KeyframeParam.EFFECT_INTENSITY -> copy(effectIntensity = value)
    KeyframeParam.FILTER_INTENSITY -> copy(filterIntensity = value)
    KeyframeParam.SATURATION -> copy(saturation = value)
}

private fun KeyframeCurve.toTimelineCurve(): Curve = when (this) {
    KeyframeCurve.LINEAR -> Curve.LINEAR
    KeyframeCurve.EASE_IN -> Curve.EASE_IN
    KeyframeCurve.EASE_OUT -> Curve.EASE_OUT
    KeyframeCurve.BEZIER, KeyframeCurve.EASE_IN_OUT, KeyframeCurve.SPRING, KeyframeCurve.OVERSHOOT,
    KeyframeCurve.BOUNCE, KeyframeCurve.ELASTIC, KeyframeCurve.CUBE_IN, KeyframeCurve.CUBE_OUT,
    KeyframeCurve.CUBE_IN_OUT -> Curve.SMOOTH
    KeyframeCurve.HOLD -> Curve.LINEAR
}

fun EditorViewModel.upsertKeyframeParam(
    clipId: String,
    timeMs: Long,
    param: KeyframeParam,
    value: Float
): Boolean {
    if (!value.isFinite()) return false
    val original = _state.value.project ?: return false
    val project = original.syncSharedTimeline()
    val clip = project.sharedVideoClip(clipId) ?: return false
    val times = clip.animationKeyframeTimes()
    if (times.isEmpty()) return false
    val property = when (param) {
        KeyframeParam.TRANSLATE_X -> VideoAnimationProperty.POSITION_X
        KeyframeParam.TRANSLATE_Y -> VideoAnimationProperty.POSITION_Y
        KeyframeParam.SCALE -> VideoAnimationProperty.SCALE
        KeyframeParam.ROTATION -> VideoAnimationProperty.ROTATION
        KeyframeParam.OPACITY -> VideoAnimationProperty.OPACITY
        KeyframeParam.VOLUME -> VideoAnimationProperty.VOLUME
        KeyframeParam.EFFECT_INTENSITY -> VideoAnimationProperty.EFFECT_INTENSITY
        KeyframeParam.FILTER_INTENSITY -> VideoAnimationProperty.FILTER_INTENSITY
        KeyframeParam.SATURATION -> VideoAnimationProperty.SATURATION
    }
    // Keyframe Fix Pack: auto-key decision/target from KeyframeRuntime
    // (first key manual, near key updates, elsewhere inserts at playhead).
    val legacyTrack = KeyframeTrack(times.map { Keyframe(id = "t-$it", timeMs = it) })
    val autoTarget = KeyframeRuntime.autoKeyTargetMs(legacyTrack, timeMs) ?: return false
    val nearEnough = KeyframeRuntime.autoKeyDecision(legacyTrack, timeMs) ==
        KeyframeRuntime.AutoKeyDecision.UPDATE_NEAR
    val targetTime = autoTarget.coerceIn(0L, project.durationMs.coerceAtLeast(0L))
    if (!nearEnough) pushUndo()
    val updated = project.syncSharedTimeline(importLegacyAnimation = true)
        .updateSharedVideoClip(clipId) { current ->
        val seeded = if (nearEnough) current else current.addAnimationKeyframe(targetTime, Curve.SMOOTH)
        seeded.upsertAnimationValue(property, targetTime, value)
    }
    _state.update { current -> if (current.project?.id == original.id) current.copy(project = updated) else current }
    persistProject()
    return true
}

/**
 * V1 pinch-to-zoom (CapCut "Smooth Zoom In"): a two-finger pinch on
 * the video preview multiplies the selected VIDEO/IMAGE clip's scale
 * at the live playhead. No-op when no clip is selected, the clip is
 * an overlay (overlays have their own canvas gestures), or the clip
 * has no keyframes yet (first keyframe stays manual — use "+").
 * During playback the playhead moves between zoom events; the
 * 150ms snap window collapses near-duplicates into one keyframe,
 * so a long pinch-while-playing samples roughly one keyframe per
 * 150ms instead of spraying one per frame.
 */
fun EditorViewModel.pinchZoomSelectedClip(zoomFactor: Float) {
    if (zoomFactor == 1f || !zoomFactor.isFinite()) return
    // Same preview auto-key path as drag / rotate: no fallback to an
    // unselected clip and the first keyframe stays manual.
    transformSelectedClipAtPlayhead(0f, 0f, zoomFactor, 0f, persist = true)
}

/** Copy a keyframe with a single [KeyframeParam] replaced. */
private fun Keyframe.copy(param: KeyframeParam, value: Float): Keyframe = when (param) {
    KeyframeParam.TRANSLATE_X -> copy(translateX = value)
    KeyframeParam.TRANSLATE_Y -> copy(translateY = value)
    KeyframeParam.SCALE -> copy(scale = value)
    KeyframeParam.ROTATION -> copy(rotationDeg = value)
    KeyframeParam.OPACITY -> copy(opacity = value)
    KeyframeParam.VOLUME -> copy(volume = value)
    KeyframeParam.EFFECT_INTENSITY -> copy(effectIntensity = value)
    KeyframeParam.FILTER_INTENSITY -> copy(filterIntensity = value)
    KeyframeParam.SATURATION -> copy(saturation = value)
}


/**
 * Keyframe Fix Pack: one undo entry per diamond-drag gesture. Time drags
 * stream through [updateKeyframe] with no undo entry of their own, so the
 * panel calls this on drag start — otherwise a drag could not be undone.
 */
fun EditorViewModel.beginKeyframeDrag(clipId: String) {
    val project = _state.value.project ?: return
    if (project.clips.none { it.id == clipId }) return
    pushUndo()
}

fun EditorViewModel.updateKeyframe(clipId: String, keyframeId: String, transform: (Keyframe) -> Keyframe) {
    val original = _state.value.project ?: return
    val project = original.syncSharedTimeline()
    val legacy = project.clips.firstOrNull { it.id == clipId } ?: return
    val prior = project.sharedKeyframeTrackFor(clipId, legacy.keyframes).keyframes.firstOrNull { it.id == keyframeId } ?: return
    val changed = transform(prior)
    val targetTime = changed.timeMs.coerceIn(0L, project.durationMs.coerceAtLeast(0L))
    if (targetTime == prior.timeMs && changed == prior) return
    // Time drags are continuous gestures; changing values or the curve is a discrete edit.
    if (targetTime == prior.timeMs && changed != prior) pushUndo()
    val sharedUpdated = project.syncSharedTimeline(importLegacyAnimation = true)
        .updateSharedVideoClip(clipId) { current ->
        val moved = if (targetTime == prior.timeMs) current else current.moveAnimationKeyframe(prior.timeMs, targetTime)
        moved.setAnimationCurveAt(targetTime, changed.curve.toTimelineCurve())
            .replaceLegacyKeyframeAt(changed.copy(timeMs = targetTime))
    }
    val updated = sharedUpdated.withExactLegacyKeyframe(clipId, changed.copy(timeMs = targetTime))
    _state.update { state -> if (state.project?.id == original.id) state.copy(project = updated) else state }
    persistProject()
}


/** Apply transient curve-editor state to the live preview without saving or creating undo entries. */
fun EditorViewModel.previewKeyframeCurve(clipId: String, keyframe: Keyframe) {
    val original = _state.value.project ?: return
    val updated = original.syncSharedTimeline(importLegacyAnimation = true)
        .updateSharedVideoClip(clipId) { current ->
        current.setAnimationCurveAt(keyframe.timeMs, keyframe.curve.toTimelineCurve())
            .replaceLegacyKeyframeAt(keyframe)
    }.withExactLegacyKeyframe(clipId, keyframe)
    if (updated == original) return
    _state.update { state -> if (state.project?.id == original.id) state.copy(project = updated) else state }
}

/** Commit a curve-editor gesture as one undoable edit, using its pre-drag model as the undo snapshot. */
fun EditorViewModel.commitKeyframeCurve(clipId: String, originalKeyframe: Keyframe, editedKeyframe: Keyframe) {
    if (originalKeyframe == editedKeyframe) return
    val currentProject = _state.value.project ?: return
    val restoredProject = currentProject.syncSharedTimeline(importLegacyAnimation = true)
        .updateSharedVideoClip(clipId) { current ->
        current.setAnimationCurveAt(originalKeyframe.timeMs, originalKeyframe.curve.toTimelineCurve())
            .replaceLegacyKeyframeAt(originalKeyframe)
    }.withExactLegacyKeyframe(clipId, originalKeyframe)
    _state.update { state ->
        if (state.project?.id == currentProject.id) state.copy(project = restoredProject) else state
    }
    updateKeyframe(clipId, originalKeyframe.id) { editedKeyframe }
}

/** Keep the legacy UI/render adapter's exact curve identity and Bezier controls across a shared update. */
private fun Project.withExactLegacyKeyframe(clipId: String, keyframe: Keyframe): Project {
    val clipIndex = clips.indexOfFirst { it.id == clipId }
    if (clipIndex < 0) return this
    val clip = clips[clipIndex]
    val priorKeys = clip.keyframes.keyframes
    val targetIndex = priorKeys.indexOfFirst { it.id == keyframe.id }
        .takeIf { it >= 0 }
        ?: priorKeys.indexOfFirst { it.timeMs == keyframe.timeMs }
    val updatedKeys = if (targetIndex < 0) {
        priorKeys + keyframe
    } else {
        priorKeys.mapIndexed { index, prior -> if (index == targetIndex) keyframe else prior }
    }
    val updatedClips = clips.toMutableList()
    updatedClips[clipIndex] = clip.copy(keyframes = KeyframeTrack(updatedKeys))
    return copy(clips = updatedClips)
}


fun EditorViewModel.removeKeyframe(clipId: String, keyframeId: String) {
    val original = _state.value.project ?: return
    val project = original.syncSharedTimeline()
    val legacy = project.clips.firstOrNull { it.id == clipId } ?: return
    val selected = project.sharedKeyframeTrackFor(clipId, legacy.keyframes).keyframes.firstOrNull { it.id == keyframeId } ?: return
    pushUndo()
    val updated = project.syncSharedTimeline(importLegacyAnimation = true)
        .updateSharedVideoClip(clipId) { it.removeAnimationKeyframeAt(selected.timeMs) }
    _state.update { state -> if (state.project?.id == original.id) state.copy(project = updated) else state }
    persistProject()
}


fun EditorViewModel.clearKeyframes(clipId: String) {
    val original = _state.value.project ?: return
    val project = original.syncSharedTimeline()
    if (project.sharedVideoClip(clipId)?.animationKeyframeTimes().isNullOrEmpty()) return
    pushUndo()
    val updated = project.syncSharedTimeline(importLegacyAnimation = true)
        .updateSharedVideoClip(clipId) { it.clearAnimationKeyframes() }
    _state.update { state -> if (state.project?.id == original.id) state.copy(project = updated) else state }
    persistProject()
}

/** Paste a pin as a single undoable edit, replacing only an exact-time collision. */
fun EditorViewModel.pasteKeyframe(clipId: String, source: Keyframe, timeMs: Long) {
    val original = _state.value.project ?: return
    val project = original.syncSharedTimeline()
    if (project.clips.none { it.id == clipId }) return
    val targetTime = timeMs.coerceIn(0L, project.durationMs.coerceAtLeast(0L))
    pushUndo()
    val updated = project.syncSharedTimeline(importLegacyAnimation = true)
        .updateSharedVideoClip(clipId) { clip ->
        clip.copyAnimationKeyframe(source.timeMs, targetTime)
            .setAnimationCurveAt(targetTime, source.curve.toTimelineCurve())
            .replaceLegacyKeyframeAt(source.copy(timeMs = targetTime))
    }
    _state.update { state -> if (state.project?.id == original.id) state.copy(project = updated) else state }
    persistProject()
}


fun EditorViewModel.setKeyframePanelOpen(open: Boolean) =
    _state.update {
        it.copy(
            keyframePanelOpen = open,
            keyframePropertyFilter = if (open) it.keyframePropertyFilter else null,
            keyframeSelectedTimeMs = if (open) it.keyframeSelectedTimeMs else null,
            keyframeCurveEditorOpen = if (open) it.keyframeCurveEditorOpen else false
        )
    }

fun EditorViewModel.setOpacityPanelOpen(open: Boolean) =
    _state.update { it.copy(opacityPanelOpen = open) }

/** Live-preview opacity on the selected clip's shared video track (no persist). */
fun EditorViewModel.setClipOpacityPreview(clipId: String, opacity: Float) {
    val project = _state.value.project?.syncSharedTimeline(importLegacyAnimation = true) ?: return
    val updated = project.updateSharedVideoClip(clipId) { it.copy(opacity = opacity.coerceIn(0f, 1f)) }
    _state.update { s -> if (s.project?.id == project.id) s.copy(project = updated) else s }
}

/** Commit opacity and persist the project (preview = export sampling reads the same track). */
fun EditorViewModel.setClipOpacity(clipId: String, opacity: Float) {
    setClipOpacityPreview(clipId, opacity)
    persistProject()
}

/** Remove only the opacity keyframe at [timeMs] on the clip's shared video track. */
fun EditorViewModel.removeClipOpacityKeyframeAt(clipId: String, timeMs: Long) {
    val project = _state.value.project?.syncSharedTimeline(importLegacyAnimation = true) ?: return
    val updated = project.updateSharedVideoClip(clipId) { clip ->
        clip.removeOpacityKeyframeAt(timeMs)
    }
    _state.update { s -> if (s.project?.id == project.id) s.copy(project = updated) else s }
    persistProject()
}

/** Opens the actual horizontally-scrolling manual keyframe editor on one property. */
fun EditorViewModel.openKeyframePropertyPanel(property: String) {
    require(property in setOf("POSITION", "SCALE", "ROTATION", "OPACITY"))
    _state.update { it.copy(keyframePanelOpen = true, keyframePropertyFilter = property) }
}

fun EditorViewModel.openKeyframeAnimationPanel() =
    _state.update { it.copy(keyframePanelOpen = true, keyframePropertyFilter = null, keyframeSelectedTimeMs = null, keyframeCurveEditorOpen = false) }

fun EditorViewModel.openKeyframeCurveEditor(clipId: String, timeMs: Long) {
    if (_state.value.project?.clips?.none { it.id == clipId } != false) return
    _state.update {
        it.copy(
            selectedClipId = clipId,
            keyframePanelOpen = true,
            keyframePropertyFilter = "ALL",
            keyframeSelectedTimeMs = timeMs,
            keyframeCurveEditorOpen = true
        )
    }
}

fun EditorViewModel.dismissKeyframeCurveEditor() =
    _state.update { it.copy(keyframeCurveEditorOpen = false) }


fun EditorViewModel.toggleKeyframeAtPlayhead() {
    if (toggleKeyframeAtPlayheadForSelection()) return
    val clipId = _state.value.selectedClipId ?: _state.value.project?.clips?.firstOrNull()?.id ?: return
    toggleKeyframeAtPlayheadFor(clipId)
}

/** Project-frame identity for APIs used by the frame-precise inspector. */
private fun EditorViewModel.projectFrameIndex(timeMs: Long): Long {
    val fps = _state.value.project?.fps?.takeIf { it > 0 } ?: 60
    return TimelineFrameMath.frameIndex(timeMs, fps)
}

private fun EditorViewModel.projectFrameTimeMs(frameIndex: Long): Long {
    val state = _state.value
    val fps = state.project?.fps?.takeIf { it > 0 } ?: 60
    return TimelineFrameMath.frameTimeMs(frameIndex.coerceAtLeast(0L), fps)
        .coerceAtMost(state.durationMs.coerceAtLeast(0L))
}

/**
 * Toggle a keyframe at the live playhead using project-frame identity.
 * Unlike [toggleKeyframeAtPlayhead], this deliberately does not use the
 * legacy 150ms touch-gesture tolerance.
 */
fun EditorViewModel.toggleFrameKeyframeAtPlayheadFor(clipId: String): Boolean {
    val clip = _state.value.project?.clips?.firstOrNull { it.id == clipId } ?: return false
    val playheadMs = livePlayheadMs()
    val frame = projectFrameIndex(playheadMs)
    val existing = clip.keyframes.keyframes.firstOrNull { projectFrameIndex(it.timeMs) == frame }
    if (existing != null) {
        removeKeyframe(clipId, existing.id)
    } else {
        val frameTimeMs = projectFrameTimeMs(frame)
        addKeyframe(clipId, frameTimeMs, clip.keyframes.interpolateAt(frameTimeMs))
    }
    return true
}

/**
 * Set one parameter on the keyframe for [timeMs]'s project frame, or add
 * one sampled from the current transform when that frame has no keyframe.
 * This frame-exact path is separate from the legacy 150ms gesture upsert.
 */
fun EditorViewModel.upsertFrameKeyframeParam(
    clipId: String,
    timeMs: Long,
    param: KeyframeParam,
    value: Float
): Boolean {
    val clip = _state.value.project?.clips?.firstOrNull { it.id == clipId } ?: return false
    val frame = projectFrameIndex(timeMs)
    val existing = clip.keyframes.keyframes.firstOrNull { projectFrameIndex(it.timeMs) == frame }
    if (existing != null) {
        if (existing.withParam(param, value) != existing) {
            pushUndo()
            updateKeyframe(clipId, existing.id) { it.withParam(param, value) }
        }
        return true
    }

    // addKeyframe owns the discrete undo entry and samples/pins every other
    // transform value; updateKeyframe then changes only the requested field.
    val frameTimeMs = projectFrameTimeMs(frame)
    val sampled = clip.keyframes.interpolateAt(frameTimeMs)
    addKeyframe(clipId, frameTimeMs, sampled)
    val inserted = _state.value.project?.clips?.firstOrNull { it.id == clipId }
        ?.keyframes?.keyframes?.firstOrNull { it.timeMs == frameTimeMs }
        ?: return false
    updateKeyframe(clipId, inserted.id) { it.withParam(param, value) }
    return true
}


fun EditorViewModel.jumpToNextKeyframe() {
    val clip = _state.value.project?.clips?.firstOrNull { it.id == _state.value.selectedClipId }
        ?: _state.value.project?.clips?.firstOrNull() ?: return
    val currentMs = livePlayheadMs()
    val next = clip.keyframes.keyframes.filter { it.timeMs > currentMs + 50L }.minByOrNull { it.timeMs }
    if (next != null) {
        seekTo(next.timeMs)
    }
}


fun EditorViewModel.jumpToPrevKeyframe() {
    val clip = _state.value.project?.clips?.firstOrNull { it.id == _state.value.selectedClipId }
        ?: _state.value.project?.clips?.firstOrNull() ?: return
    val currentMs = livePlayheadMs()
    val prev = clip.keyframes.keyframes.filter { it.timeMs < currentMs - 50L }.maxByOrNull { it.timeMs }
    if (prev != null) {
        seekTo(prev.timeMs)
    }
}


fun EditorViewModel.setTimelineZoom(zoom: Float) {
    _state.update { it.copy(timelineZoom = zoom.coerceIn(TIMELINE_MIN_ZOOM, TIMELINE_MAX_ZOOM)) }
}


fun EditorViewModel.zoomInTimeline() {
    val current = _state.value.timelineZoom
    setTimelineZoom((current + 0.5f).coerceAtMost(TIMELINE_MAX_ZOOM))
}


fun EditorViewModel.zoomOutTimeline() {
    val current = _state.value.timelineZoom
    setTimelineZoom((current - 0.5f).coerceAtLeast(TIMELINE_MIN_ZOOM))
}


fun EditorViewModel.moveClipLeft(clipId: String) {
    pushUndo()
    _state.update { s ->
        val p = s.project ?: return@update s
        val index = p.clips.indexOfFirst { it.id == clipId }
        if (index <= 0) return@update s
        val updated = p.clips.toMutableList()
        val item = updated.removeAt(index)
        updated.add(index - 1, item)
        val transitions = com.apexstudio.app.data.export.ProjectTransitionTimeline
            .normalizeTransitions(updated, p.transitions)
        val duration = computeTimelineDurationMs(updated, p.audioTracks, transitions)
        s.copy(project = p.copy(clips = updated, transitions = transitions, durationMs = duration), durationMs = duration)
    }
    persistProject(refreshLegacyClipFields = true)
}


fun EditorViewModel.moveClipRight(clipId: String) {
    pushUndo()
    _state.update { s ->
        val p = s.project ?: return@update s
        val index = p.clips.indexOfFirst { it.id == clipId }
        if (index < 0 || index >= p.clips.size - 1) return@update s
        val updated = p.clips.toMutableList()
        val item = updated.removeAt(index)
        updated.add(index + 1, item)
        val transitions = com.apexstudio.app.data.export.ProjectTransitionTimeline
            .normalizeTransitions(updated, p.transitions)
        val duration = computeTimelineDurationMs(updated, p.audioTracks, transitions)
        s.copy(project = p.copy(clips = updated, transitions = transitions, durationMs = duration), durationMs = duration)
    }
    persistProject(refreshLegacyClipFields = true)
}


fun EditorViewModel.reorderMainVideoClips(orderedIds: List<String>) {
    val main = _state.value.project?.clips?.filter(::isMainTrack).orEmpty()
    if (orderedIds.size != main.size || orderedIds.toSet() != main.map { it.id }.toSet()) return
    if (orderedIds == main.map { it.id }) return
    pushUndo()
    _state.update { s ->
        val p = s.project ?: return@update s
        val mainClips = p.clips.filter(::isMainTrack)
        val byId = mainClips.associateBy { it.id }
        val requested = orderedIds.map { byId.getValue(it) }
        val grouped = requested.groupBy { it.groupId }.filter { (key, value) -> key != null && value.size > 1 }
        val normalized = requested.toMutableList()
        grouped.forEach { (groupId, members) ->
            val positions = normalized.mapIndexedNotNull { i, clip -> if (clip.groupId == groupId) i else null }
            if (positions.last() - positions.first() + 1 != positions.size) {
                normalized.removeAll { it.groupId == groupId }
                normalized.addAll(positions.last().coerceAtMost(normalized.size), members)
            }
        }
        var index = 0
        val reorderedClips = p.clips.map { if (isMainTrack(it)) normalized[index++] else it }
        val updatedClips = com.apexstudio.app.ui.components.ClipReorderMath
            .recomputeMainTrackOffsets(reorderedClips, ::isMainTrack)
        val transitions = com.apexstudio.app.data.export.ProjectTransitionTimeline
            .normalizeTransitions(updatedClips, p.transitions)
        val duration = computeTimelineDurationMs(updatedClips, p.audioTracks, transitions)
        s.copy(
            project = p.copy(clips = updatedClips, transitions = transitions, durationMs = duration),
            durationMs = duration
        )
    }
    persistProject(refreshLegacyClipFields = true)
}

/** toSlot is an insertion slot in 0..main.size (0=first, size=last), not an index. */fun EditorViewModel.reorderClips(fromIndex: Int, toSlot: Int) {
    val main = _state.value.project?.clips?.filter(::isMainTrack).orEmpty()
    if (fromIndex !in main.indices || toSlot !in 0..main.size) return
    val source = main[fromIndex]
    val groupIndices = source.groupId?.let { gid ->
        main.mapIndexedNotNull { i, clip -> if (clip.groupId == gid) i else null }
    } ?: listOf(fromIndex)
    val reordered = com.apexstudio.app.ui.components.ClipReorderMath
        .moveRangeToSlot(main, groupIndices, toSlot)
    if (reordered.map { it.id } == main.map { it.id }) return
    reorderMainVideoClips(reordered.map { it.id })
}
fun EditorViewModel.applyConfiguredAnimationPreset(
    preset: com.apexstudio.app.data.animation.AnimationPresetType,
    mode: com.apexstudio.app.data.animation.AnimationPresetMode,
    durationMs: Long,
    intensity: Float
): Boolean {
    val state = _state.value
    val project = state.project ?: return false
    val clip = state.keyframeAnchor() ?: return false
    val span = clip.effectiveDurationMs().coerceAtLeast(1L)
    val requested = durationMs.coerceIn(
        com.apexstudio.app.data.animation.AnimationPresetOptions.MIN_DURATION_MS,
        com.apexstudio.app.data.animation.AnimationPresetOptions.MAX_DURATION_MS)
    val actualDuration = minOf(requested, span)
    val clipStart = SpeedCurveMath.timelineStartMsForClip(project.clips, clip)
    val start = if (mode == com.apexstudio.app.data.animation.AnimationPresetMode.OUT)
        clipStart + span - actualDuration else clipStart
    val generated = com.apexstudio.app.data.animation.AnimationPresetOptions.createTrack(
        preset, mode, requested, intensity.takeIf { it.isFinite() } ?: 1f)
    val track = KeyframeTrack(generated.keyframes.map { pin ->
        pin.copy(timeMs = start + (pin.timeMs.toDouble() / requested * actualDuration).toLong())
    }).sorted()
    pushUndo()
    updateClip(clip.id) { it.copy(keyframes = track) }
    return true
}

/**
 * Wave 4C: apply a fixed-preset clip animation (In / Out / Combo).
 *
 * Writes ONLY the clip's [com.apexstudio.app.domain.model.ClipAnimationSettings]
 * — the user's keyframe track is never touched — and the render path
 * materialises the preset per frame from this selection. Exactly one
 * category slot is set: choosing Combo clears In/Out and vice versa.
 */
fun EditorViewModel.applyClipAnimation(
    category: com.apexstudio.app.data.animation.ClipAnimationCategory,
    presetId: String,
    durationMs: Long,
    intensity: Float,
    targetClipId: String? = null
): Boolean {
    // Defense-in-depth: the panel only ever offers ids from
    // ClipAnimationPresets.entriesFor(category), but a wrong-category,
    // mistyped or stale id would otherwise be persisted and then
    // silently materialise as "no animation" at render time.
    if (com.apexstudio.app.data.animation.ClipAnimationPresets.entriesFor(category)
            .none { it.id == presetId }
    ) {
        Log.w(
            "EditorViewModel",
            "applyClipAnimation: unknown presetId '$presetId' for category $category; ignoring"
        )
        return false
    }
    // Bound to the captured targetClipId (the clip under selection when the
    // Animation panel opened) — never retargeted to a different clip if the
    // timeline selection changes while the panel is open. When a target was
    // captured but it no longer resolves, no-op rather than retargeting to
    // the live selection. Only fall back to the live anchor when no target
    // was captured at all.
    val clip = if (targetClipId == null) {
        _state.value.keyframeAnchor() ?: return false
    } else {
        _state.value.project?.clips?.firstOrNull { it.id == targetClipId }
            ?.takeIf { it.isKeyframeTarget() } ?: return false
    }
    val settings = com.apexstudio.app.domain.model.ClipAnimationSettings(
        inPreset = presetId.takeIf { category == com.apexstudio.app.data.animation.ClipAnimationCategory.IN },
        outPreset = presetId.takeIf { category == com.apexstudio.app.data.animation.ClipAnimationCategory.OUT },
        comboPreset = presetId.takeIf { category == com.apexstudio.app.data.animation.ClipAnimationCategory.COMBO },
        durationMs = durationMs.coerceIn(
            com.apexstudio.app.data.animation.AnimationPresetOptions.MIN_DURATION_MS,
            com.apexstudio.app.data.animation.AnimationPresetOptions.MAX_DURATION_MS
        ),
        intensity = (intensity.takeIf { it.isFinite() } ?: 1f).coerceIn(
            com.apexstudio.app.data.animation.AnimationPresetOptions.MIN_INTENSITY,
            com.apexstudio.app.data.animation.AnimationPresetOptions.MAX_INTENSITY
        )
    )
    pushUndo()
    updateClip(clip.id) { it.copy(clipAnimation = settings) }
    return true
}

/** Wave 4C: remove the clip's preset animation, keeping its keyframes. */
fun EditorViewModel.clearClipAnimation(targetClipId: String? = null): Boolean {
    // Never retarget to the live selection when the captured clip no longer
    // resolves — no-op instead. Only fall back to the live anchor when no
    // target was captured at all.
    val clip = if (targetClipId == null) {
        _state.value.keyframeAnchor() ?: return false
    } else {
        _state.value.project?.clips?.firstOrNull { it.id == targetClipId }
            ?.takeIf { it.isKeyframeTarget() } ?: return false
    }
    if (clip.clipAnimation == null) return false
    pushUndo()
    updateClip(clip.id) { it.copy(clipAnimation = null) }
    return true
}

fun EditorViewModel.applyAnimationPreset(
    preset: com.apexstudio.app.data.animation.AnimationPresetType,
    targetClipId: String? = null
) {
    val clipId = targetClipId.takeIf { it?.isNotEmpty() == true }
        ?: _state.value.selectedClipId
        ?: _state.value.project?.clips?.firstOrNull()?.id
        ?: return
    val clip = _state.value.project?.clips?.firstOrNull { it.id == clipId } ?: return
    pushUndo()
    val playhead = livePlayheadMs()
    val clipDuration = (clip.trimEndMs - clip.trimStartMs).coerceAtLeast(600L)
    val animDuration = minOf(1200L, clipDuration)
    val startMs = if (playhead >= clip.timelineOffsetMs && playhead < clip.timelineOffsetMs + clipDuration) {
        playhead
    } else {
        clip.timelineOffsetMs
    }
    val track = com.apexstudio.app.data.animation.AnimationPresets.createTrack(preset, startMs, animDuration)
    updateClip(clipId) { it.copy(keyframes = track) }
    // The clip the preset landed on STAYS selected: Edit Pack (and every
    // other tool) says "applies to the selected clip", so an Animation
    // apply must never leave the user with no selection.
    _state.update { it.copy(selectedClipId = clipId) }
}


private fun EditorViewModel.undoSnapshot(captureAudioMute: Boolean = false): EditorUndoSnapshot? = _state.value.let { s ->
    s.project?.let {
        EditorUndoSnapshot(
            it, s.hiddenVideoLayers, s.lockedVideoLayers, s.extraVideoLayers,
            s.lutCompareMode,
            audioMuteState = if (captureAudioMute) _audio.value.isMuted else null
        )
    }
}

private fun EditorViewModel.restoreUndoSnapshot(snapshot: EditorUndoSnapshot) {
    val duration = snapshot.project.durationMs.coerceAtLeast(0L)
    val position = livePlayheadMs().coerceIn(0L, duration)
    _playerPosition.value = position
    _audio.update { audio ->
        audio.copy(
            tracks = snapshot.project.audioTracks,
            isMuted = snapshot.audioMuteState ?: audio.isMuted
        )
    }
    _state.update { state ->
        val activeClip = snapshot.project.clips.firstOrNull { it.id == state.selectedClipId }
            ?: snapshot.project.clips.firstOrNull {
                it.trackIndex == 0 && it.type == ClipType.VIDEO
            }
        val restoredFilter = activeClip?.gpuFilterConfig ?: com.apexstudio.app.data.filter.GpuFilterConfig()
        val manualLut = snapshot.project.manualLutOverride
        val templateLut = snapshot.project.lastTransmissionTemplateId?.let { templateId ->
            _transmissionTemplates.value.firstOrNull { it.id == templateId }
        }
        val restoreGlobalLut = state.project?.manualLutOverride != snapshot.project.manualLutOverride ||
            state.project?.lastTransmissionTemplateId != snapshot.project.lastTransmissionTemplateId
        val restoredGlobalFilterId = if (!restoreGlobalLut) {
            state.activeFilterId
        } else if (manualLut != null) {
            manualLut.filterId
        } else {
            templateLut?.filterId
        }
        val restoredGlobalFilterIntensity = if (!restoreGlobalLut) {
            state.filterIntensity
        } else if (manualLut != null) {
            manualLut.intensity.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 1f
        } else {
            templateLut?.filterIntensity?.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 1f
        }
        state.copy(
            project = snapshot.project,
            activeGpuFilterConfig = restoredFilter,
            activeFilterId = restoredGlobalFilterId,
            filterIntensity = restoredGlobalFilterIntensity,
            lutCompareMode = snapshot.lutCompareMode,
            durationMs = duration,
            playerPositionMs = position,
            currentTimeMs = position,
            hiddenVideoLayers = snapshot.hiddenVideoLayers,
            lockedVideoLayers = snapshot.lockedVideoLayers,
            extraVideoLayers = snapshot.extraVideoLayers,
            selectedClipId = state.selectedClipId?.takeIf { id ->
                snapshot.project.clips.any { it.id == id }
            },
            selectedOverlayClipId = state.selectedOverlayClipId?.takeIf { id ->
                snapshot.project.clips.any { it.id == id && it.type == ClipType.OVERLAY }
            },
            selectedTextOverlayId = state.selectedTextOverlayId?.takeIf { id ->
                snapshot.project.clips.any { clip -> clip.textOverlays.any { it.id == id } }
            },
            selectedStickerId = state.selectedStickerId?.takeIf { id ->
                snapshot.project.stickers.any { it.id == id }
            },
            selectedAudioTrackId = state.selectedAudioTrackId?.takeIf { id ->
                snapshot.project.audioTracks.any { it.id == id }
            },
            canUndo = undoStack.isNotEmpty(),
            canRedo = redoStack.isNotEmpty(),
        )
    }
    persistProject()
}

fun EditorViewModel.undo() = viewModelScope.launch {
    val previous = undoStack.lastOrNull() ?: return@launch
    val current = undoSnapshot(captureAudioMute = previous.audioMuteState != null) ?: return@launch
    activeFxSelectionRequest++
    redoStack.addLast(current)
    val prev = undoStack.removeLast()
    restoreUndoSnapshot(prev)
}


fun EditorViewModel.redo() = viewModelScope.launch {
    val next = redoStack.lastOrNull() ?: return@launch
    val current = undoSnapshot(captureAudioMute = next.audioMuteState != null) ?: return@launch
    activeFxSelectionRequest++
    undoStack.addLast(current)
    restoreUndoSnapshot(redoStack.removeLast())
}


/**
 * CapCut magnet / ripple rule for the main track.
 *
 * Any edit that CHANGES V1's length (trim, duplicate — and delete below)
 * must carry every overlay layer and independent audio track that starts at
 * or after the edit boundary by the same delta, otherwise layers drift away
 * from the picture and sound they were placed against.
 * Anchor is the timeline boundary where the change begins; anything
 * starting earlier is untouched. Track 0 itself never moves here — its
 * own layout is derived cumulatively.
 */
internal fun isMainTrack(c: MediaClip): Boolean =
    c.trackIndex == 0 &&
        (c.type == ClipType.VIDEO || c.type == ClipType.IMAGE)

/** Timeline ms where [clipId] starts on the main track (cumulative V1). */
internal fun v1StartBefore(clips: List<MediaClip>, clipId: String): Long {
    var acc = 0L
    for (c in clips) {
        if (c.id == clipId) return acc
        if (isMainTrack(c)) acc += c.effectiveDurationMs()
    }
    return acc
}

/**
 * Timeline ms where [clipId] starts on V1 using the TRANSITION-AWARE plan —
 * the same authority the filmstrip draws and the preview/export play
 * ([com.apexstudio.app.data.export.ProjectTransitionTimeline.build]).
 * With an active overlap transition, a clip really starts `overlap` ms earlier
 * than the naive cumulative sum, so ripple anchors computed from the naive sum
 * used to land late by the accumulated overlap and silently skipped layers in
 * that window. Falls back to [v1StartBefore] when the clip is not on V1 or the
 * plan has no entry for it (e.g. transition list still normalising).
 */
internal fun v1TimelineStartMs(
    clips: List<MediaClip>,
    transitions: List<ClipTransition>,
    clipId: String
): Long {
    val isOnV1 = clips.any { it.id == clipId && isMainTrack(it) }
    if (isOnV1 && transitions.isNotEmpty()) {
        val plan = com.apexstudio.app.data.export.ProjectTransitionTimeline.build(clips, transitions)
        plan.entries.firstOrNull { it.clip.id == clipId }?.let { return it.timelineStartMs }
    }
    return v1StartBefore(clips, clipId)
}

/** Shift every non-main-track item at/after [anchorMs] by [deltaMs]. */
internal fun rippleOverlays(
    clips: List<MediaClip>,
    anchorMs: Long,
    deltaMs: Long
): List<MediaClip> {
    if (deltaMs == 0L) return clips
    return clips.map { c ->
        if (c.trackIndex == 0 || c.timelineOffsetMs < anchorMs) c
        else c.copy(
            timelineOffsetMs = (c.timelineOffsetMs + deltaMs).coerceAtLeast(0L)
        )
    }
}

/** Shift independent audio placements with the same boundary rule as visual overlays. */
internal fun rippleAudioTracks(
    tracks: List<AudioTrack>,
    anchorMs: Long,
    deltaMs: Long
): List<AudioTrack> {
    if (deltaMs == 0L) return tracks
    return tracks.map { track ->
        if (track.startTimeMs < anchorMs) track
        else track.copy(startTimeMs = shiftProjectTime(track.startTimeMs, deltaMs))
    }
}

/**
 * Shift project-time sticker windows with the same boundary rule as visual
 * overlays. Stickers placed at/after the edit boundary ride the ripple;
 * "to project end" stickers (endMs == Long.MAX_VALUE) stay open-ended.
 */
internal fun rippleStickers(
    stickers: List<StickerOverlay>,
    anchorMs: Long,
    deltaMs: Long
): List<StickerOverlay> {
    if (deltaMs == 0L) return stickers
    return stickers.map { sticker ->
        if (sticker.startMs < anchorMs) sticker
        else sticker.copy(
            startMs = shiftProjectTime(sticker.startMs, deltaMs),
            endMs = if (sticker.endMs == Long.MAX_VALUE) Long.MAX_VALUE
            else shiftProjectTime(sticker.endMs, deltaMs)
        )
    }
}

/**
 * Shift project-time adjustment layers (colour grade lane) with the same
 * boundary rule as visual overlays, so grades stay glued to the scene they
 * were placed against when V1 ripple-trims/duplicates/deletes.
 */
internal fun rippleAdjustmentLayers(
    layers: List<AdjustmentLayerClip>,
    anchorMs: Long,
    deltaMs: Long
): List<AdjustmentLayerClip> {
    if (deltaMs == 0L) return layers
    return layers.map { layer ->
        if (layer.timelineOffsetMs < anchorMs) layer
        else layer.copy(timelineOffsetMs = shiftProjectTime(layer.timelineOffsetMs, deltaMs))
    }
}

private fun shiftProjectTime(startMs: Long, deltaMs: Long): Long {
    val start = startMs.coerceAtLeast(0L)
    if (deltaMs == Long.MIN_VALUE) return 0L
    if (deltaMs < 0L && start < -deltaMs) return 0L
    if (deltaMs > 0L && start > Long.MAX_VALUE - deltaMs) return Long.MAX_VALUE
    return (start + deltaMs).coerceAtLeast(0L)
}

fun EditorViewModel.trimClip(clipId: String, startMs: Long, endMs: Long) {
    val source = _state.value.project?.clips?.firstOrNull { it.id == clipId } ?: return
    if (source.durationMs <= 0L) return
    // Round-2 (TR-6): still-image clips have a synthetic duration and
    // may extend past their imported length (CapCut behaviour). A
    // head extension arrives as a negative start (see
    // timelineTrimStartForOutputDeltaMs); normalize it into a longer
    // span here so persisted trimStartMs stays >= 0, and grow
    // durationMs with the span so the trimEndMs <= durationMs
    // invariant every other consumer relies on is preserved. Video
    // clips keep the hard source bounds.
    val synthetic = source.hasSyntheticDuration()
    var rawStart = startMs
    var rawEnd = endMs
    if (synthetic) {
        if (rawStart < 0L) {
            rawEnd -= rawStart
            rawStart = 0L
        }
        val maxSpan = com.apexstudio.app.ui.components.MAX_SYNTHETIC_CLIP_SPAN_MS
        if (rawEnd - rawStart > maxSpan) rawEnd = rawStart + maxSpan
    }
    val boundMs = if (synthetic) maxOf(source.durationMs, rawEnd) else source.durationMs
    val requestedStart = rawStart.coerceIn(0L, (boundMs - 1L).coerceAtLeast(0L))
    var requestedEnd = rawEnd.coerceIn(
        requestedStart + minOf(100L, boundMs - requestedStart),
        boundMs
    )
    // Kilo (PR #402): guarantee the synthetic span cap on the final
    // persisted span even if a restored/imported photo already carries
    // durationMs beyond the cap (boundMs alone would not enforce it).
    if (synthetic) {
        val maxSpan = com.apexstudio.app.ui.components.MAX_SYNTHETIC_CLIP_SPAN_MS
        if (requestedEnd - requestedStart > maxSpan) {
            requestedEnd = requestedStart + maxSpan
        }
    }
    if (requestedStart == source.trimStartMs && requestedEnd == source.trimEndMs) return
    // Wave 3: invalidate ONLY this clip's filmstrip tiles on trim —
    // every other clip keeps its warm cache (gap report §3).
    context?.let { com.apexstudio.app.data.media.TimelineThumbnailCache.invalidateClip(it, clipId) }
    pushUndo()
    // Clamp from the LIVE playhead (the state mirror can lag it by up
    // to 100ms) for the STATE mirror. The LIVE flow is clamped
    // separately below from its CURRENT value (atomic update) — NOT
    // from the stale liveBefore snapshot: the 33ms playback loop keeps
    // advancing live while _state.update runs, so writing liveBefore
    // back would clobber the loop's newer tick and snap the playhead
    // backward during playback.
    val liveBefore = livePlayheadMs()
    var newDurationMs: Long? = null
    var changedAudioTracks: List<AudioTrack>? = null
    _state.update { s ->
        val proj = s.project ?: return@update s
        // With Ripple on, a main-track trim carries overlays and audio at/after
        // the edit boundary with V1 (CapCut magnet).
        val trimTarget = proj.clips.firstOrNull { it.id == clipId }
        var rippled = proj.clips
        var audioTracks = proj.audioTracks
        var markers = proj.markers
        var stickers = proj.stickers
        var adjustmentLayers = proj.adjustmentLayers
        if (s.rippleEditing && trimTarget != null && isMainTrack(trimTarget)) {
            val safeStart = requestedStart
            val safeEnd = requestedEnd
            val oldDur = trimTarget.effectiveDurationMs()
            val newDur = trimTarget.copy(trimStartMs = safeStart, trimEndMs = safeEnd).effectiveDurationMs()
            val anchor = v1TimelineStartMs(proj.clips, proj.transitions, clipId) + minOf(oldDur, newDur)
            rippled = rippleOverlays(proj.clips, anchor, newDur - oldDur)
            audioTracks = rippleAudioTracks(proj.audioTracks, anchor, newDur - oldDur)
            // Project-time sticker windows and adjustment layers ride the same
            // ripple as overlays/audio, otherwise trimming V1 silently leaves
            // stickers and colour grades behind at stale timeline positions.
            stickers = rippleStickers(proj.stickers, anchor, newDur - oldDur)
            adjustmentLayers = rippleAdjustmentLayers(proj.adjustmentLayers, anchor, newDur - oldDur)
            // Markers annotate content moments: they ride the same ripple
            // in the same history snapshot, so one undo reverts both.
            markers = TimelineMarkerOps.shiftForRipple(proj.markers, anchor, newDur - oldDur)
            if (audioTracks != proj.audioTracks) changedAudioTracks = audioTracks
        }
        val updatedClips = rippled.map { c ->
            if (c.id == clipId) {
                // Preserve a valid requested source in-point even when less than 100 ms
                // remains. Pulling the opposite handle backward makes a tail trim jump.
                val safeStart = requestedStart
                val safeEnd = requestedEnd
                // Overlays use absolute timeline placement, so moving the
                // source head either way also moves the left edge. V1 is
                // laid out cumulatively and does not use this adjustment.
                val overlayStartShift = overlayTimelineStartShift(c, safeStart, safeEnd)
                c.copy(
                    // TR-6: synthetic extension grows the stored
                    // duration with the span (see boundMs above).
                    durationMs = if (synthetic) maxOf(c.durationMs, safeEnd) else c.durationMs,
                    trimStartMs = safeStart,
                    trimEndMs = safeEnd,
                    timelineOffsetMs = if (c.type == ClipType.OVERLAY) {
                        (c.timelineOffsetMs + overlayStartShift).coerceAtLeast(0L)
                    } else c.timelineOffsetMs
                )
            } else c
        }
        // Trimming can make an existing overlap impossible (for example, a
        // short clip can clamp a 1s transition to zero). Keep the stored
        // junction list in the same adjacent-video shape used by the picker;
        // otherwise the boundary badge may show stale transition metadata.
        val transitions = com.apexstudio.app.data.export.ProjectTransitionTimeline
            .normalizeTransitions(updatedClips, proj.transitions)
        val newDuration = computeTimelineDurationMs(updatedClips, audioTracks, transitions)
        newDurationMs = newDuration
        val newPlayhead = liveBefore.coerceIn(0L, newDuration)
        s.copy(
            project = proj.copy(
                clips = updatedClips,
                audioTracks = audioTracks,
                transitions = transitions,
                markers = markers,
                stickers = stickers,
                adjustmentLayers = adjustmentLayers,
                durationMs = newDuration
            ),
            durationMs = newDuration,
            playerPositionMs = newPlayhead,
            currentTimeMs = newPlayhead,
            canUndo = true,
            canRedo = redoStack.isNotEmpty()
        )
    }
    // Live clamp: only ever pulls live DOWN to the new duration bound
    // (when the trim shrank the timeline below the current position);
    // otherwise a no-op, never a backward snap.
    newDurationMs?.let { d -> _playerPosition.update { it.coerceIn(0L, d) } }
    changedAudioTracks?.let { tracks -> _audio.update { it.copy(tracks = tracks) } }
    persistProject(refreshLegacyClipFields = true, refreshLegacyAudioFields = changedAudioTracks != null)
}


fun EditorViewModel.openTrimPanel() = _state.update { it.copy(trimPanelOpen = true) }

fun EditorViewModel.closeTrimPanel() = _state.update { it.copy(trimPanelOpen = false) }


fun EditorViewModel.setTrimStartAtPlayhead(clipId: String) {
    val clips = _state.value.project?.clips ?: return
    val clip = clips.firstOrNull { it.id == clipId } ?: return
    if (clip.durationMs <= 0L) return
    val playhead = ClipTimeMapping.sourceAtProjectTime(clips, clip, livePlayheadMs())
    val newStart = playhead.coerceIn(0L, (clip.trimEndMs - 100L).coerceAtLeast(0L))
    trimClip(clipId, newStart, clip.trimEndMs)
}


fun EditorViewModel.setTrimEndAtPlayhead(clipId: String) {
    val clips = _state.value.project?.clips ?: return
    val clip = clips.firstOrNull { it.id == clipId } ?: return
    if (clip.durationMs <= 0L) return
    val playhead = ClipTimeMapping.sourceAtProjectTime(clips, clip, livePlayheadMs())
    // A valid short clip (or a restored in-point close to the source end) may have
    // less than 100 ms remaining. Never construct a reversed coerceIn range.
    val start = clip.trimStartMs.coerceIn(0L, clip.durationMs)
    val minimumEnd = start + minOf(100L, clip.durationMs - start)
    val newEnd = playhead.coerceIn(minimumEnd, clip.durationMs)
    trimClip(clipId, clip.trimStartMs, newEnd)
}


fun EditorViewModel.resetTrim(clipId: String) {
    val clip = _state.value.project?.clips?.firstOrNull { it.id == clipId } ?: return
    trimClip(clipId, 0L, clip.durationMs)
}


/**
 * Executes real hardware-accelerated video trimming on the selected clip using AndroidX Media3 Transformer.
 * Uses MediaItem.ClippingConfiguration with the requested start and end timestamps.
 */
fun EditorViewModel.trimClipWithMedia3Transformer(
    clipId: String,
    startMs: Long,
    endMs: Long,
    replaceInTimeline: Boolean = true,
    onComplete: ((String) -> Unit)? = null
) {
    val trimmer = media3VideoTrimmer ?: return
    val clip = _state.value.project?.clips?.firstOrNull { it.id == clipId } ?: return

    _state.update {
        it.copy(
            isTransformerTrimming = true,
            transformerTrimProgress = 0f,
            transformerTrimMessage = "Preparing Media3 Transformer cut",
            transformerTrimError = null
        )
    }

    viewModelScope.launch {
        val request = com.apexstudio.app.data.trim.Media3VideoTrimmer.TrimRequest(
            inputUri = clip.uri,
            startMs = startMs,
            endMs = endMs,
            clipId = clipId
        )
        trimmer.trimVideo(request).collect { result ->
            when (result) {
                is com.apexstudio.app.data.trim.Media3VideoTrimmer.TrimResult.Progress -> {
                    _state.update {
                        it.copy(
                            isTransformerTrimming = true,
                            transformerTrimProgress = result.progress,
                            transformerTrimMessage = "Trimming clip via Media3 Transformer (${(result.progress * 100).toInt()}%)"
                        )
                    }
                }
                is com.apexstudio.app.data.trim.Media3VideoTrimmer.TrimResult.Success -> {
                    pushUndo()
                    if (replaceInTimeline) {
                        // Update the existing clip with the newly trimmed file and reset trim offsets to 0..duration
                        updateClip(clipId) { c ->
                            c.copy(
                                uri = result.outputUri,
                                durationMs = result.durationMs,
                                trimStartMs = 0L,
                                trimEndMs = result.durationMs
                            )
                        }
                    } else {
                        // Add as new trimmed clip to timeline
                        val newClip = clip.copy(
                            id = "clip_${System.currentTimeMillis()}_trimmed",
                            uri = result.outputUri,
                            durationMs = result.durationMs,
                            trimStartMs = 0L,
                            trimEndMs = result.durationMs,
                            faceCropTrack = null,
                        )
                        _state.update { s ->
                            val p = s.project ?: return@update s
                            val updatedClips = p.clips + newClip
                            val newDuration = computeTimelineDurationMs(updatedClips, s.project?.audioTracks ?: emptyList(), s.project?.transitions ?: emptyList())
                            s.copy(
                            project = p.copy(clips = updatedClips, durationMs = newDuration),
                            durationMs = newDuration
                        )
                    }
                    persistProject(importLegacyAnimation = true, refreshLegacyClipFields = true)
                    }
                    _state.update {
                        it.copy(
                            isTransformerTrimming = false,
                            transformerTrimProgress = 1f,
                            transformerTrimMessage = "Clip trimmed successfully with Media3 Transformer!"
                        )
                    }
                    onComplete?.invoke(result.outputUri)
                }
                is com.apexstudio.app.data.trim.Media3VideoTrimmer.TrimResult.Error -> {
                    _state.update {
                        it.copy(
                            isTransformerTrimming = false,
                            transformerTrimError = result.message
                        )
                    }
                }
            }
        }
    }
}


fun EditorViewModel.cancelMedia3Trim() {
    media3VideoTrimmer?.cancelActiveTrim()
    _state.update {
        it.copy(
            isTransformerTrimming = false,
            transformerTrimProgress = 0f,
            transformerTrimMessage = null
        )
    }
}


fun EditorViewModel.clearTransformerTrimStatus() {
    _state.update {
        it.copy(
            transformerTrimMessage = null,
            transformerTrimError = null
        )
    }
}


fun EditorViewModel.splitClip(clipId: String, atMs: Long) {
    // Overlay no-op guard BEFORE pushUndo: splitting with the playhead
    // outside the overlay's span must not burn an undo entry.
    val preProject = _state.value.project
    val preClip = preProject?.clips?.firstOrNull { it.id == clipId }
    if (preClip != null && preClip.type == com.apexstudio.app.domain.model.ClipType.OVERLAY) {
        val span = preClip.trimEndMs - preClip.trimStartMs
        if (atMs < preClip.timelineOffsetMs || atMs > preClip.timelineOffsetMs + span) return
    }
    // T3 (TB-9): main-track split guard, also BEFORE pushUndo. When the
    // playhead is outside the selected main clip — or so close to an edge
    // that the split point would have to clamp into a sliver — the split
    // no-ops instead of silently splitting at the clamped edge (the old
    // `coerceIn(trimStart+100, trimEnd-100)` behaviour). The predicate is
    // checked in BOTH domains: project time (playhead vs the clip's
    // cumulative span) and source time (the mapped split point vs the
    // trim bounds), because speed curves make the two differ.
    if (preClip != null && preProject != null && isMainTrack(preClip)) {
        val clipStart = v1StartBefore(preProject.clips, clipId)
        val clipEnd = clipStart + preClip.effectiveDurationMs()
        if (!com.apexstudio.app.ui.components.canSplitAtPlayhead(clipStart, clipEnd, atMs)) return
        val sourceSplit = ClipTimeMapping.sourceAtProjectTime(preProject.clips, preClip, atMs)
        if (!com.apexstudio.app.ui.components.canSplitAtPlayhead(
                preClip.trimStartMs, preClip.trimEndMs, sourceSplit
            )
        ) return
    }
    // Wave 3: invalidate ONLY this clip's filmstrip tiles on split.
    context?.let { com.apexstudio.app.data.media.TimelineThumbnailCache.invalidateClip(it, clipId) }
    pushUndo()
    _state.update { s ->
        val p = s.project ?: return@update s
        val c = p.clips.firstOrNull { it.id == clipId } ?: return@update s
        // OVERLAY clips are positioned by timelineOffsetMs, so the
        // playhead (timeline time) must be converted to a SOURCE time:
        // sourceSplit = trimStart + (playhead - offset). The old code
        // fed the timeline time straight into trimStartMs/trimEndMs,
        // which splits at the wrong source frame whenever the overlay
        // does not start at 00:00. The second half also starts at
        // offset + (sourceSplit - trimStart) — the old code kept the
        // original offset, so both halves overlapped exactly.
        val isOverlay = c.type == com.apexstudio.app.domain.model.ClipType.OVERLAY
        // T3: freeze frames and photo clips are main-track clips too —
        // their split point maps through the same project→source mapping
        // as video (previously only VIDEO was mapped and IMAGE splits fed
        // the raw project time in as a source time).
        val isMainVideo = isMainTrack(c)
        val sourceSplit = if (isOverlay) {
            c.trimStartMs + (atMs - c.timelineOffsetMs)
        } else if (isMainVideo) {
            ClipTimeMapping.sourceAtProjectTime(p.clips, c, atMs)
        } else atMs
        // Main-track splits were guarded above, so the mapped split point
        // is already inside the trim bounds — no silent edge-clamp. Other
        // clip kinds keep the historical clamp.
        val safeSplit = if (isMainVideo) sourceSplit else sourceSplit.coerceIn(
            c.trimStartMs + 100L, (c.trimEndMs - 100L).coerceAtLeast(c.trimStartMs + 100L)
        )

        // Deep-clone the per-clip effect config so each split half owns an
        // independent stack: applying/removing an effect on one half never
        // touches the other half (per-clip effects isolation). Each half gets
        // its own fresh copy (not a shared list/instance).
        val firstHalfEffects = c.workspaceEffects.map { it.copy() }
        val secondHalfEffects = c.workspaceEffects.map { it.copy() }
        val originalEnd = c.trimEndMs
        val newClip = com.apexstudio.app.domain.model.ClipCategoryIsolation.deepCloneForBranch(
            c,
            newId = "clip_${System.currentTimeMillis()}_split"
        ).copy(
            trimStartMs = safeSplit,
            trimEndMs = originalEnd,
            // Overlay and V1 trim bounds remain in source-time coordinates;
            // retain the original source-duration ceiling for later trim edits.
            durationMs = if (isOverlay || isMainVideo) c.durationMs else originalEnd - safeSplit,
            // Second half starts where the first half ends.
            timelineOffsetMs = if (isOverlay) {
                c.timelineOffsetMs + (safeSplit - c.trimStartMs)
            } else c.timelineOffsetMs,
            workspaceEffects = secondHalfEffects
        )
        val updatedClips = mutableListOf<com.apexstudio.app.domain.model.MediaClip>()
        for (clip in p.clips) {
            if (clip.id == clipId) {
                updatedClips.add(
                    clip.copy(
                        trimEndMs = safeSplit,
                        durationMs = if (isOverlay || isMainVideo) clip.durationMs else safeSplit - clip.trimStartMs,
                        workspaceEffects = firstHalfEffects,
                        // First half also owns its own filter config.
                        gpuFilterConfig = clip.gpuFilterConfig.copy()
                    )
                )
                updatedClips.add(newClip)
            } else {
                updatedClips.add(clip)
            }
        }
        val transitions = com.apexstudio.app.data.export.ProjectTransitionTimeline
            .normalizeTransitions(updatedClips, p.transitions)
        val newDur = computeTimelineDurationMs(updatedClips, p.audioTracks, transitions)
        s.copy(
            project = p.copy(clips = updatedClips, transitions = transitions, durationMs = newDur),
            durationMs = newDur,
            selectedClipId = newClip.id,
            selectedOverlayClipId = if (isOverlay) newClip.id else s.selectedOverlayClipId,
            canUndo = true,
            canRedo = redoStack.isNotEmpty()
        )
    }
    persistProject(
        importLegacyAnimation = true,
        refreshLegacyClipFields = true,
        refreshLegacyTextStickerFields = true
    )
}

/**
 * Auto-cut the selected clip at every detected beat inside its timeline span.
 * Segments shorter than [minSegmentMs] are never produced: beats too close to
 * an edge or to another cut are skipped. Splits run from the tail toward the
 * head so each split point stays inside the shrinking original clip. One undo
 * entry per cut (matching splitClip), so the whole auto-cut is undoable step
 * by step. Does nothing when there are no beat markers or no usable cut point.
 */
fun EditorViewModel.splitClipAtBeats(
    clipId: String,
    minSegmentMs: Long = 600L
) {
    val project = _state.value.project ?: return
    val clip = project.clips.firstOrNull { it.id == clipId } ?: return
    val beats = _state.value.beatMarkersMs
    if (beats.isEmpty()) return
    val clips = project.clips
    val isMain = isMainTrack(clip)
    val spanStart = if (isMain) v1StartBefore(clips, clipId) else clip.timelineOffsetMs
    val span = if (isMain) clip.effectiveDurationMs() else clip.overlayTimelineDurationMs()
    val spanEnd = spanStart + span
    val lo = spanStart + minSegmentMs
    val hi = spanEnd - minSegmentMs
    if (hi <= lo) return
    // Candidate cut points strictly inside, spaced at least minSegmentMs apart
    // (greedy from the head), then applied tail-to-head.
    val candidates = beats.filter { it > lo && it < hi }
        .sorted()
    val selected = mutableListOf<Long>()
    var lastCut = spanStart - minSegmentMs
    for (b in candidates) {
        if (b - lastCut >= minSegmentMs) {
            selected += b
            lastCut = b
        }
    }
    if (selected.isEmpty()) return
    for (b in selected.reversed()) {
        splitClip(clipId, b)
    }
}

fun EditorViewModel.duplicateClip(clipId: String) {
    pushUndo()
    var changedAudioTracks: List<AudioTrack>? = null
    _state.update { s ->
        val p = s.project ?: return@update s
        val target = p.clips.firstOrNull { it.id == clipId } ?: return@update s
        val isOverlay = target.type == com.apexstudio.app.domain.model.ClipType.OVERLAY
        // Overlays are positioned by timelineOffsetMs: an exact copy
        // would land precisely on top of the original (invisible,
        // unselectable underneath). CapCut-style: place the duplicate
        // right after the original on the same track.
        // Deep-clone the per-clip effect/filter/animation/keyframe config so
        // the duplicate owns an independent stack (per-clip effects isolation).
        val newClip = com.apexstudio.app.domain.model.ClipCategoryIsolation.deepCloneForBranch(
            target,
            newId = "clip_${System.currentTimeMillis()}_dup"
        ).copy(
            timelineOffsetMs = if (isOverlay) {
                target.timelineOffsetMs + (target.trimEndMs - target.trimStartMs)
            } else target.timelineOffsetMs
        )
        // With Ripple on, duplicating a main-track clip shifts downstream
        // overlays and audio right so layers stay glued to their scene.
        // T3 (TB-11): the copy lands immediately after the original, so
        // the ripple anchor is the END of the original (not the end of
        // the project, where the copy used to be appended).
        val duplicateAnchor = v1TimelineStartMs(p.clips, p.transitions, target.id) + target.effectiveDurationMs()
        val extra = if (isMainTrack(target)) target.effectiveDurationMs() else 0L
        val rippled = if (s.rippleEditing && extra > 0L) {
            rippleOverlays(p.clips, duplicateAnchor, extra)
        } else p.clips
        val audioTracks = if (s.rippleEditing && extra > 0L) {
            rippleAudioTracks(p.audioTracks, duplicateAnchor, extra)
        } else p.audioTracks
        if (audioTracks != p.audioTracks) changedAudioTracks = audioTracks
        val markers = if (s.rippleEditing && extra > 0L) {
            TimelineMarkerOps.shiftForRipple(p.markers, duplicateAnchor, extra)
        } else p.markers
        val stickers = if (s.rippleEditing && extra > 0L) {
            rippleStickers(p.stickers, duplicateAnchor, extra)
        } else p.stickers
        val adjustmentLayers = if (s.rippleEditing && extra > 0L) {
            rippleAdjustmentLayers(p.adjustmentLayers, duplicateAnchor, extra)
        } else p.adjustmentLayers
        // Insert the copy right after the original in the (rippled) list
        // for every clip kind — overlay copies additionally carry the
        // after-original timeline offset computed above.
        val insertIndex = com.apexstudio.app.ui.components.duplicateInsertIndex(
            rippled.size, rippled.indexOfFirst { it.id == target.id }
        )
        val updated = if (insertIndex >= 0) {
            rippled.toMutableList().apply { add(insertIndex, newClip) }
        } else rippled + newClip
        val newDur = computeTimelineDurationMs(updated, audioTracks, p.transitions)
        s.copy(
            project = p.copy(
                clips = updated,
                audioTracks = audioTracks,
                markers = markers,
                stickers = stickers,
                adjustmentLayers = adjustmentLayers,
                durationMs = newDur
            ),
            durationMs = newDur,
            selectedClipId = newClip.id,
            selectedOverlayClipId = if (isOverlay) newClip.id else s.selectedOverlayClipId,
            canUndo = true,
            canRedo = redoStack.isNotEmpty()
        )
    }
    changedAudioTracks?.let { tracks -> _audio.update { it.copy(tracks = tracks) } }
    persistProject(
        importLegacyAnimation = true,
        refreshLegacyClipFields = true,
        refreshLegacyAudioFields = changedAudioTracks != null,
        refreshLegacyTextStickerFields = true
    )
}


fun EditorViewModel.deleteClip(clipId: String) {
    pushUndo()
    var changedAudioTracks: List<AudioTrack>? = null
    _state.update { s ->
        val p = s.project ?: return@update s
        // With Ripple on, deleting a main-track clip pulls overlays and audio
        // after its start left; V1 clips always use cumulative layout.
        val gone = p.clips.firstOrNull { it.id == clipId }
        val mainTrackDeletion = gone?.takeIf(::isMainTrack)
        val anchor = mainTrackDeletion?.let { v1TimelineStartMs(p.clips, p.transitions, it.id) } ?: 0L
        val delta = mainTrackDeletion?.let { -it.effectiveDurationMs() } ?: 0L
        val rippled = if (s.rippleEditing && mainTrackDeletion != null) {
            rippleOverlays(p.clips, anchor, delta)
        } else p.clips
        val audioTracks = if (s.rippleEditing && mainTrackDeletion != null) {
            rippleAudioTracks(p.audioTracks, anchor, delta)
        } else p.audioTracks
        if (audioTracks != p.audioTracks) changedAudioTracks = audioTracks
        val markers = if (s.rippleEditing && mainTrackDeletion != null) {
            TimelineMarkerOps.shiftForRipple(p.markers, anchor, delta)
        } else p.markers
        val stickers = if (s.rippleEditing && mainTrackDeletion != null) {
            rippleStickers(p.stickers, anchor, delta)
        } else p.stickers
        val adjustmentLayers = if (s.rippleEditing && mainTrackDeletion != null) {
            rippleAdjustmentLayers(p.adjustmentLayers, anchor, delta)
        } else p.adjustmentLayers
        val updated = rippled.filterNot { it.id == clipId }
        val newSelected = if (s.selectedClipId == clipId) updated.firstOrNull()?.id else s.selectedClipId
        val transitions = com.apexstudio.app.data.export.ProjectTransitionTimeline
            .normalizeTransitions(updated, p.transitions)
        val newDur = computeTimelineDurationMs(updated, audioTracks, transitions)
        s.copy(
            project = p.copy(
                clips = updated,
                audioTracks = audioTracks,
                transitions = transitions,
                markers = markers,
                stickers = stickers,
                adjustmentLayers = adjustmentLayers,
                durationMs = newDur
            ),
            durationMs = newDur,
            selectedClipId = newSelected,
            // Phase D: deleting the active overlay clip clears the
            // transform too, otherwise the preview layer would keep
            // trying to render a non-existent overlay's PlayerView.
            overlayClipId = if (s.overlayClipId == clipId) null else s.overlayClipId,
            overlayTransform = if (s.overlayClipId == clipId) com.apexstudio.app.presentation.state.OverlayTransform.Identity else s.overlayTransform,
            // PiP canvas selection must follow the clip: a deleted
            // overlay cannot stay selected.
            selectedOverlayClipId = if (s.selectedOverlayClipId == clipId) null else s.selectedOverlayClipId,
            colourTargetClipId = if (s.colourTargetClipId == clipId) null else s.colourTargetClipId,
            gpuFilterTargetClipId = if (s.gpuFilterTargetClipId == clipId) null else s.gpuFilterTargetClipId
        )
    }
    changedAudioTracks?.let { tracks -> _audio.update { it.copy(tracks = tracks) } }
    persistProject(
        refreshLegacyClipFields = true,
        refreshLegacyAudioFields = changedAudioTracks != null,
        refreshLegacyTextStickerFields = true
    )
}


/**
 * Deletes multiple clips in a single operation: one undo entry, one state
 * update, one project persist. Prefer this over calling [deleteClip] in a
 * loop for multi-select bulk delete.
 */
fun EditorViewModel.deleteClips(clipIds: Set<String>) {
    // Keep this legacy UI route on the same ripple-aware implementation as
    // the multi-select action. Selection setup is transient; the action still
    // records exactly one undo snapshot and performs one persistence.
    val valid = _state.value.project?.clips.orEmpty().map { it.id }.toSet().intersect(clipIds)
    if (valid.isEmpty()) return
    _state.update { it.copy(selectedClipIds = valid, multiSelectMode = true) }
    deleteSelectedClips()
}


fun EditorViewModel.moveClipToTrack(clipId: String, newType: ClipType, newTrackIndex: Int) {
    pushUndo()
    _state.update { s ->
        val p = s.project ?: return@update s
        val updated = p.clips.map {
            if (it.id == clipId) it.copy(type = newType, trackIndex = newTrackIndex)
            else it
        }
        val transitions = com.apexstudio.app.data.export.ProjectTransitionTimeline
            .normalizeTransitions(updated, p.transitions)
        val duration = computeTimelineDurationMs(updated, p.audioTracks, transitions)
        s.copy(
            project = p.copy(clips = updated, transitions = transitions, durationMs = duration),
            durationMs = duration
        )
    }
    persistProject(importLegacyAnimation = true, refreshLegacyClipFields = true)
}


fun EditorViewModel.setClipTimelineOffset(clipId: String, offsetMs: Long) {
    val before = _state.value
    val source = before.project?.clips?.firstOrNull { it.id == clipId } ?: return
    val zoom = before.timelineZoom.coerceIn(TIMELINE_MIN_ZOOM, TIMELINE_MAX_ZOOM)
    val thresholdMs = (8_000f / (54f * zoom)).toLong().coerceAtLeast(1L)
    val snappedOffset = findMagneticSnapPoint(
        offsetMs.coerceAtLeast(0L), thresholdMs, excludeClipId = clipId
    ).coerceAtLeast(0L)
    if (source.timelineOffsetMs == snappedOffset) return
    val delta = snappedOffset - source.timelineOffsetMs
    val groupId = source.groupId
    val members = before.project?.clips.orEmpty().filter { groupId != null && it.groupId == groupId }
    val movedClipIds = (setOf(clipId) + members.map { it.id }).toSet()
    val effectiveDelta = if (members.isEmpty()) delta else delta.coerceAtLeast(-members.minOf { it.timelineOffsetMs })
    if (effectiveDelta == 0L) return
    pushUndo()
    _state.update { s ->
        val p = s.project ?: return@update s
        s.copy(project = p.moveVideoClipsWithKeyframes(movedClipIds, effectiveDelta))
    }
    persistProject(refreshLegacyClipFields = true)
}


fun EditorViewModel.shiftClipTimelineOffset(clipId: String, deltaMs: Long) {
    if (deltaMs == 0L) return
    val before = _state.value.project ?: return
    val source = before.clips.firstOrNull { it.id == clipId } ?: return
    val members = before.clips.filter { source.groupId != null && it.groupId == source.groupId }
    val movedClipIds = (setOf(clipId) + members.map { it.id }).toSet()
    val effectiveDelta = if (members.isEmpty()) deltaMs else deltaMs.coerceAtLeast(-members.minOf { it.timelineOffsetMs })
    if (effectiveDelta == 0L) return
    pushUndo()
    _state.update { s ->
        val p = s.project ?: return@update s
        s.copy(project = p.moveVideoClipsWithKeyframes(movedClipIds, effectiveDelta))
    }
    persistProject(refreshLegacyClipFields = true)
}
internal fun EditorViewModel.pushUndo(
    state: EditorState = _state.value,
    captureAudioMute: Boolean = false
) {
    val project = state.project ?: return
    val current = EditorUndoSnapshot(
        project, state.hiddenVideoLayers, state.lockedVideoLayers, state.extraVideoLayers,
        state.lutCompareMode,
        audioMuteState = if (captureAudioMute) _audio.value.isMuted else null
    )
    undoStack.addLast(current)
    if (undoStack.size > 50) undoStack.removeFirst()
    redoStack.clear()
    _state.update { it.copy(canUndo = true, canRedo = false) }
}


/**
 * Toggles a keyframe at the current playhead position for the given clip.
 * If a keyframe exists within 150ms of the playhead it is removed, otherwise
 * one is added using the interpolated transform at the playhead.
 */
fun EditorViewModel.toggleKeyframeAtPlayheadFor(clipId: String) {
    val original = _state.value.project ?: return
    val project = original.syncSharedTimeline()
    val legacy = project.clips.firstOrNull { it.id == clipId } ?: return
    val shared = project.sharedVideoClip(clipId) ?: return
    val playheadMs = livePlayheadMs()
    val existingTime = shared.animationKeyframeTimes()
        .minByOrNull { kotlin.math.abs(it - playheadMs) }
        ?.takeIf { kotlin.math.abs(it - playheadMs) <= 150L }
    if (existingTime != null) {
        val marker = project.sharedKeyframeTrackFor(clipId, legacy.keyframes).keyframes
            .firstOrNull { it.timeMs == existingTime } ?: return
        removeKeyframe(clipId, marker.id)
    } else {
        addKeyframe(clipId, playheadMs, shared.animationTransformAt(playheadMs))
    }
}


/**
 * Moves a clip keyframe to a new timeline position (from diamond drag on the timeline).
 */
fun EditorViewModel.moveKeyframe(clipId: String, keyframeId: String, newTimeMs: Long) {
    val project = _state.value.project?.syncSharedTimeline() ?: return
    val clip = project.clips.firstOrNull { it.id == clipId } ?: return
    val prior = project.sharedKeyframeTrackFor(clipId, clip.keyframes).keyframes
        .firstOrNull { it.id == keyframeId } ?: return
    val targetTime = newTimeMs.coerceIn(0L, project.durationMs.coerceAtLeast(0L))
    if (targetTime == prior.timeMs) return

    // The timeline commits one time-move callback on drag release; make that edit undoable once.
    pushUndo()
    updateKeyframe(clipId, keyframeId) { it.copy(timeMs = targetTime) }
}


/**
 * Toggles a text-overlay keyframe at the current playhead position.
 */
fun EditorViewModel.toggleTextKeyframeAtPlayhead(clipId: String, overlayId: String) {
    val original = _state.value.project ?: return
    val project = original.syncSharedTimeline(importLegacyAnimation = true)
    val item = project.sharedTextItem(clipId, overlayId) ?: return
    val playheadMs = livePlayheadMs()
    val existingTime = item.animationKeyframeTimes().firstOrNull { time ->
        val delta = time - playheadMs
        delta in -150L..150L
    }
    val updatedItem = if (existingTime != null) item.removeAnimationKeyframeAt(existingTime)
        else {
            // Prince, 21 Dec 2026: "text keyframe add kiya lekin font
            // idhar se udhar move nahi hua" — one lone keyframe can
            // never animate. The FIRST keyframe also pins the text
            // start position, so dragging the text at the playhead
            // keyframe makes it travel start -> playhead on playback.
            val withPlayhead = item.addAnimationKeyframeAt(playheadMs)
            if (item.animationKeyframeTimes().isEmpty() &&
                playheadMs > item.startMs + 150L
            ) {
                withPlayhead.addAnimationKeyframeAt(item.startMs)
            } else withPlayhead
        }
    pushUndo()
    val updatedProject = project.updateSharedTextItem(clipId, overlayId) { updatedItem }
    _state.update { state -> if (state.project?.id == original.id) state.copy(project = updatedProject) else state }
    persistProject()
}


/**
 * Moves a text-overlay keyframe to a new timeline position (from diamond drag).
 */
fun EditorViewModel.moveTextKeyframe(clipId: String, overlayId: String, keyframeId: String, newTimeMs: Long) {
    val original = _state.value.project ?: return
    val project = original.syncSharedTimeline(importLegacyAnimation = true)
    val oldTime = project.clips.firstOrNull { it.id == clipId }?.textOverlays
        ?.firstOrNull { it.id == overlayId }?.keyframes?.keyframes
        ?.firstOrNull { it.id == keyframeId }?.timeMs ?: return
    pushUndo()
    val updatedProject = project.updateSharedTextItem(clipId, overlayId) {
        it.moveAnimationKeyframe(oldTime, newTimeMs.coerceAtLeast(0L))
    }
    _state.update { state -> if (state.project?.id == original.id) state.copy(project = updatedProject) else state }
    persistProject()
}


// ---------------------------------------------------------------------------
// Multi-layer video tracks (CapCut-style, up to 10 layers).
// Layer 0 = main video (V1). Layers 1..9 = overlay layers (V2..V10),
// composited picture-in-picture above the main layer.
// A clip's layer is its MediaClip.trackIndex (0..9).
// ---------------------------------------------------------------------------

/** Maximum number of video layers (V1..V10). */
const val MAX_VIDEO_LAYERS = 10

/** Toggle a video layer's visibility (eye). Hidden layers are skipped in preview, export and timeline. */
fun EditorViewModel.toggleVideoLayerVisibility(layer: Int) {
    val l = layer.coerceIn(0, MAX_VIDEO_LAYERS - 1)
    pushUndo()
    _state.update { s ->
        val hidden = s.hiddenVideoLayers.toMutableSet()
        if (l in hidden) hidden.remove(l) else hidden.add(l)
        s.copy(
            project = s.project?.copy(hiddenVideoLayers = hidden),
            hiddenVideoLayers = hidden
        )
    }
    persistProject()
}

/** Toggle a video layer's lock. Locked layers can't be edited until unlocked. */
fun EditorViewModel.toggleVideoLayerLock(layer: Int) {
    val l = layer.coerceIn(0, MAX_VIDEO_LAYERS - 1)
    pushUndo()
    _state.update { s ->
        val locked = s.lockedVideoLayers.toMutableSet()
        if (l in locked) locked.remove(l) else locked.add(l)
        s.copy(
            project = s.project?.copy(lockedVideoLayers = locked),
            lockedVideoLayers = locked
        )
    }
    persistProject()
}

/**
 * Delete a video layer: removes every clip on it. Layer 0 (main) can never
 * be deleted. Returns true when a layer was actually removed.
 */
fun EditorViewModel.deleteVideoLayer(layer: Int): Boolean {
    val l = layer.coerceIn(0, MAX_VIDEO_LAYERS - 1)
    if (l == 0) return false
    pushUndo()
    var removed = false
    _state.update { s ->
        val p = s.project ?: return@update s
        val remaining = p.clips.filter { clip ->
            val onLayer = clip.trackIndex == l &&
                (clip.type == com.apexstudio.app.domain.model.ClipType.VIDEO ||
                 clip.type == com.apexstudio.app.domain.model.ClipType.IMAGE ||
                 clip.type == com.apexstudio.app.domain.model.ClipType.OVERLAY)
            if (onLayer) removed = true
            !onLayer
        }
        val hidden = s.hiddenVideoLayers - l
        val locked = s.lockedVideoLayers - l
        val extras = s.extraVideoLayers - l
        s.copy(
            project = p.copy(
                clips = remaining,
                hiddenVideoLayers = hidden,
                lockedVideoLayers = locked
            ),
            hiddenVideoLayers = hidden,
            lockedVideoLayers = locked,
            extraVideoLayers = extras,
            selectedClipId = if (s.selectedClipId?.let { id -> remaining.none { it.id == id } } == true) null else s.selectedClipId
        )
    }
    persistProject()
    return removed
}

/**
 * Find the next free overlay layer (1..9). A layer is free when no video
 * clip uses that trackIndex. Returns -1 when all 10 layers are occupied.
 */
fun EditorViewModel.nextFreeVideoLayer(): Int {
    val used = _state.value.project?.clips
        ?.filter {
            it.type == com.apexstudio.app.domain.model.ClipType.VIDEO ||
            it.type == com.apexstudio.app.domain.model.ClipType.IMAGE ||
            it.type == com.apexstudio.app.domain.model.ClipType.OVERLAY
        }
        ?.map { it.trackIndex.coerceIn(0, MAX_VIDEO_LAYERS - 1) }
        ?.toSet() ?: setOf(0)
    return (1 until MAX_VIDEO_LAYERS).firstOrNull { it !in used } ?: -1
}

/**
 * Move a clip to a video layer. Layer 0 keeps VIDEO/IMAGE types (full-frame
 * main). Layers 1..9 force OVERLAY so preview + export composite the clip
 * picture-in-picture above the main layer — matching the timeline's V2..V10
 * rows and the PiP canvas hit-testing.
 */
fun EditorViewModel.moveClipToVideoLayer(clipId: String, layer: Int) {
    val l = layer.coerceIn(0, MAX_VIDEO_LAYERS - 1)
    pushUndo()
    _state.update { s ->
        val p = s.project ?: return@update s
        val updated = p.clips.map { clip ->
            if (clip.id != clipId) return@map clip
            val newType = when {
                l == 0 && clip.type == com.apexstudio.app.domain.model.ClipType.OVERLAY ->
                    com.apexstudio.app.domain.model.ClipType.VIDEO
                l > 0 && (clip.type == com.apexstudio.app.domain.model.ClipType.VIDEO ||
                          clip.type == com.apexstudio.app.domain.model.ClipType.IMAGE) ->
                    com.apexstudio.app.domain.model.ClipType.OVERLAY
                else -> clip.type
            }
            clip.copy(trackIndex = l, type = newType)
        }
        val transitions = com.apexstudio.app.data.export.ProjectTransitionTimeline
            .normalizeTransitions(updated, p.transitions)
        val duration = computeTimelineDurationMs(updated, p.audioTracks, transitions)
        s.copy(
            project = p.copy(clips = updated, transitions = transitions, durationMs = duration),
            durationMs = duration
        )
    }
    persistProject()
}

/**
 * Explicitly add an empty overlay layer (V2..V10). The layer row appears
 * immediately so the user can drop clips onto it; the layer is forgotten
 * again once it holds clips (trackIndex becomes the source of truth).
 * Returns the new layer index, or -1 when all 10 layers exist.
 */
fun EditorViewModel.addEmptyVideoLayer(): Int {
    val used = _state.value.project?.clips
        ?.filter {
            it.type == com.apexstudio.app.domain.model.ClipType.VIDEO ||
            it.type == com.apexstudio.app.domain.model.ClipType.IMAGE ||
            it.type == com.apexstudio.app.domain.model.ClipType.OVERLAY
        }
        ?.map { it.trackIndex.coerceIn(0, MAX_VIDEO_LAYERS - 1) }
        ?.toSet() ?: emptySet()
    val extras = _state.value.extraVideoLayers
    val layer = (1 until MAX_VIDEO_LAYERS).firstOrNull { it !in used && it !in extras } ?: return -1
    _state.update { it.copy(extraVideoLayers = it.extraVideoLayers + layer) }
    return layer
}

/**
 * Single source of truth for the project timeline's total duration.
 *
 * ROOT-CAUSE FIX (Prince: "video add karne ke baad timeline bahut fast ho jati hai"):
 * V1 (trackIndex 0) lays clips SEQUENTIALLY, so its span is the SUM of trimmed
 * durations — but onMediaPicked/deleteClip used MAX. With 2+ clips the ruler,
 * playhead and loop point only covered MAX while the clips visually spanned
 * SUM, so the playhead raced across the timeline (2x fast with 2 clips, and
 * the track content even overflowed the timeline width). Overlay layers
 * (1..9) are absolutely positioned by timelineOffsetMs, so their contribution
 * is MAX(offset + trimmed). Audio tracks may legitimately extend the timeline
 * (music longer than the video), so their max end is included too.
 */
fun computeTimelineDurationMs(
    clips: List<com.apexstudio.app.domain.model.MediaClip>,
    audioTracks: List<com.apexstudio.app.domain.model.AudioTrack> = emptyList(),
    transitions: List<com.apexstudio.app.domain.model.ClipTransition> = emptyList()
): Long {
    val v1SequentialMs = com.apexstudio.app.data.export.ProjectTransitionTimeline
        .build(clips, transitions).durationMs
    val overlayMaxEndMs = clips
        .filter { it.trackIndex != 0 }
        .maxOfOrNull { it.timelineOffsetMs + it.effectiveDurationMs() }
        ?: 0L
    // Audio trim bounds are source coordinates. Its project end is the
    // persisted placement plus the playable source span.
    val audioMaxEndMs = audioTracks.maxOfOrNull {
        it.startTimeMs.coerceAtLeast(0L) + (it.trimEndMs - it.trimStartMs).coerceAtLeast(0L)
    } ?: 0L
    return maxOf(v1SequentialMs, overlayMaxEndMs, audioMaxEndMs).coerceAtLeast(1000L)
}
