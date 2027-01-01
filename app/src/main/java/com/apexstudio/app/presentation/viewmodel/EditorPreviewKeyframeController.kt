package com.apexstudio.app.presentation.viewmodel

import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.domain.model.Keyframe as LegacyKeyframe
import com.apexstudio.app.domain.model.KeyframeCurve
import com.apexstudio.app.domain.model.KeyframeTrack
import com.apexstudio.app.ui.screens.editor.KeyframePropertyFilter
import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.domain.model.transform.FreeClipTransform
import com.apexstudio.app.domain.model.transform.persistFreeTransformToClip
import com.apexstudio.app.domain.model.SpeedCurveMath
import com.apexstudio.app.domain.model.timeline.BeatSyncZoom
import com.apexstudio.app.domain.model.timeline.BeatZoomDirection
import com.apexstudio.app.domain.model.timeline.Curve
import com.apexstudio.app.domain.model.timeline.KeyframeRuntime
import com.apexstudio.app.domain.model.timeline.VideoAnimationProperty
import com.apexstudio.app.domain.model.timeline.addAnimationKeyframe
import com.apexstudio.app.domain.model.timeline.animationAt
import com.apexstudio.app.domain.model.timeline.animationKeyframeTimes
import com.apexstudio.app.domain.model.timeline.curveAt
import com.apexstudio.app.domain.model.timeline.sharedVideoClip
import com.apexstudio.app.domain.model.timeline.syncSharedTimeline
import com.apexstudio.app.domain.model.timeline.updateSharedKeyframeTrack
import com.apexstudio.app.domain.model.timeline.updateSharedVideoClip
import com.apexstudio.app.domain.model.timeline.upsertAnimationValue
import com.apexstudio.app.presentation.state.EditorState
import kotlinx.coroutines.flow.update
import kotlin.math.abs

/**
 * One preview auto-keyframe path for every layer type.
 *
 * Editing flow: select a clip/text, place the first keyframe with the
 * playhead diamond, move the playhead, then pinch / drag / rotate on the
 * preview. The gesture updates the existing key when the playhead is within
 * the shared 150 ms sampling window, otherwise it creates a new key at the
 * playhead. Video clips write through the canonical typed timeline
 * ([updateSharedKeyframeTrack]) so preview and export sample the same track;
 * text writes through its existing overlay keyframe track. One gesture is
 * one undo entry.
 */

/** Reset the per-gesture undo arming when a new preview gesture starts. */
fun EditorViewModel.beginPreviewTransformGesture() {
    previewTransformUndoArmed = false
}

/** Snapshot once before the first live mutation of a preview gesture. */
internal fun EditorViewModel.armPreviewTransformUndo() {
    if (!previewTransformUndoArmed) {
        pushUndo()
        previewTransformUndoArmed = true
    }
}

internal fun EditorViewModel.disarmPreviewTransformUndo() {
    previewTransformUndoArmed = false
}

/** Project-time window in which [this] clip is active on the timeline. */
internal fun MediaClip.clipActiveWindowMs(clips: List<MediaClip>): LongRange? {
    val duration = effectiveDurationMs().coerceAtLeast(0L)
    if (duration <= 0L) return null
    val start = if (isOverlayLayerClip) {
        timelineOffsetMs.coerceAtLeast(0L)
    } else {
        SpeedCurveMath.timelineStartMsForClip(clips, this).coerceAtLeast(0L)
    }
    val end = if (start > Long.MAX_VALUE - duration) Long.MAX_VALUE else start + duration
    return start until end
}

private fun MediaClip.isActiveAtProjectTime(clips: List<MediaClip>, timeMs: Long): Boolean {
    if (isOverlayLayerClip) return isOverlayActiveAt(timeMs)
    val window = clipActiveWindowMs(clips) ?: return false
    return timeMs in window
}

/** Selected visible video/photo/overlay clip when the playhead is inside it. */
internal fun selectedVisibleVideoClipForKeyframe(
    state: EditorState,
    playheadMs: Long = state.playerPositionMs
): MediaClip? {
    if (state.selectedTextOverlayId != null || state.selectedStickerId != null ||
        state.selectedAudioTrackId != null
    ) return null
    val clips = state.project?.clips.orEmpty()
    val clip = clips.firstOrNull {
        it.id == state.selectedClipId &&
            (it.type == ClipType.VIDEO || it.type == ClipType.IMAGE || it.type == ClipType.OVERLAY) &&
            it.trackIndex !in state.hiddenVideoLayers
    } ?: return null
    return clip.takeIf { it.isActiveAtProjectTime(clips, playheadMs) }
}

/** Selected main-track clip whose layer the preview shows when the playhead is inside it. */
private fun selectedMainPreviewClip(state: EditorState, playheadMs: Long): MediaClip? {
    if (state.selectedTextOverlayId != null || state.selectedStickerId != null ||
        state.selectedAudioTrackId != null
    ) return null
    val clips = state.project?.clips.orEmpty()
    val clip = clips.firstOrNull {
        it.id == state.selectedClipId &&
            !it.isOverlayLayerClip &&
            (it.type == ClipType.VIDEO || it.type == ClipType.IMAGE) &&
            it.trackIndex !in state.hiddenVideoLayers
    } ?: return null
    return clip.takeIf { it.isActiveAtProjectTime(clips, playheadMs) }
}

private fun normalizeRotationDeg(deg: Float): Float {
    val wrapped = ((deg % 360f) + 360f) % 360f
    return if (wrapped > 180f) wrapped - 360f else wrapped
}

/**
 * Apply one preview pan / zoom / rotation delta to the selected main clip at
 * the live playhead. [panXFraction] / [panYFraction] are frame fractions;
 * [zoom] is a multiplicative factor; [rotationDeltaDeg] is additive degrees.
 * The first keyframe stays manual: no-op until the clip has keyframes.
 * Call with persist = false on every live move and persist = true when the
 * gesture ends (same contract as the text canvas).
 */
/**
 * Apply one free-clip transform delta (pan + zoom + rotate) to the selected
 * MAIN clip at the live playhead using the unified transform model.
 *
 * Unlike [transformSelectedClipAtPlayhead] this does NOT clamp to the old
 * ±1 position / 0.1..4 scale ranges: zoom is a multiplicative factor up to
 * [ZOOM_MAX] (800%) and rotation accumulates through 360 degrees. The focal
 * point passed by the caller (finger centroid) is kept anchored, so a
 * pinch/rotate never jumps.
 *
 * @param focalFrame normalised frame point under the fingers (null = centre).
 * @param panFrame frame-space offset added to the clip centre.
 * @param zoomFactor multiplicative size factor.
 * @param rotationDeltaDeg additive degrees (screen-clockwise).
 * @param persist false while streaming, true on gesture end (writes the project).
 */
fun EditorViewModel.transformSelectedClipFree(
    panFrame: Float,
    zoomFactor: Float,
    rotationDeltaDeg: Float,
    focalFrame: FloatArray? = null,
    persist: Boolean = true
): Boolean {
    val state = _state.value
    val clipId = state.selectedClipId ?: return false
    val clip = state.project?.clips?.firstOrNull { it.id == clipId } ?: return false
    if (clip.isOverlayLayerClip) return false
    if (clip.keyframes.keyframes.isEmpty()) return false
    val playheadMs = livePlayheadMs().coerceIn(0L, (state.project?.durationMs ?: 0L))
    val base = freeTransformOfClip(clip)
    val focal = focalFrame ?: floatArrayOf(base.centerX, base.centerY)
    val next = base.applyGesture(panFrame, 0f, zoomFactor, rotationDeltaDeg, focal)
    return applyMainClipFreeTransform(next, persist = persist)
}

/**
 * Apply a fully computed free transform to the selected MAIN clip
 * (used by numeric editors and by gesture end).
 */
fun EditorViewModel.setSelectedClipFreeTransform(
    free: FreeClipTransform,
    persist: Boolean = true
): Boolean = applyMainClipFreeTransform(free, persist = persist)

/**
 * Reset the selected MAIN clip's free transform: back to 100% / 0 degrees /
 * frame centre (or keep the position when [keepPosition]).
 */
fun EditorViewModel.resetSelectedClipFreeTransform(keepPosition: Boolean = false): Boolean {
    val clipId = _state.value.selectedClipId ?: return false
    val clip = _state.value.project?.clips?.firstOrNull { it.id == clipId } ?: return false
    if (clip.isOverlayLayerClip) return false
    if (clip.keyframes.keyframes.isEmpty()) return false
    val next = freeTransformOfClip(clip).resetTransform(keepPosition = keepPosition)
    return setSelectedClipFreeTransform(next, persist = true)
}

/**
 * Reset the selected OVERLAY clip's free transform: back to its persisted
 * pipX/pipY/pipScale/pipRotationDeg.
 */
fun EditorViewModel.resetSelectedOverlayFreeTransform(): Boolean {
    val clipId = _state.value.selectedClipId ?: return false
    val clip = _state.value.project?.clips?.firstOrNull { it.id == clipId } ?: return false
    if (!clip.isOverlayLayerClip) return false
    val next = FreeClipTransform()
    return applyOverlayClipFreeTransform(clipId, next, persist = true)
}

fun EditorViewModel.transformSelectedClipAtPlayhead(
    panXFraction: Float,
    panYFraction: Float,
    zoomFactor: Float,
    rotationDeltaDeg: Float,
    persist: Boolean = true
): Boolean {
    val dx = panXFraction.takeIf { it.isFinite() } ?: 0f
    val dy = panYFraction.takeIf { it.isFinite() } ?: 0f
    val zoom = zoomFactor.takeIf { it.isFinite() && it > 0f } ?: 1f
    val deltaRotation = rotationDeltaDeg.takeIf { it.isFinite() } ?: 0f
    if (dx == 0f && dy == 0f && zoom == 1f && deltaRotation == 0f) {
        if (persist) {
            // Gesture end: flush the streamed live edits to disk.
            val hadEdits = previewTransformUndoArmed; if (hadEdits) { persistProject(); disarmPreviewTransformUndo(); return true }
            disarmPreviewTransformUndo()
        }
        return false
    }
    val state = _state.value
    val original = state.project ?: return false
    val playheadMs = livePlayheadMs().coerceIn(0L, original.durationMs.coerceAtLeast(0L))
    val legacyClip = selectedMainPreviewClip(state, playheadMs) ?: return false
    if (legacyClip.keyframes.keyframes.isEmpty()) return false
    val project = original.syncSharedTimeline()
    val shared = project.sharedVideoClip(legacyClip.id) ?: return false
    val times = shared.animationKeyframeTimes()
    if (times.isEmpty()) return false
    // Same 150 ms gesture sampling window as the panel auto-key path.
    val windowTrack = KeyframeTrack(times.map { LegacyKeyframe(id = "t-$it", timeMs = it) })
    val decision = KeyframeRuntime.autoKeyDecision(windowTrack, playheadMs)
    val targetTime = KeyframeRuntime.autoKeyTargetMs(windowTrack, playheadMs) ?: return false
    val nearExisting = decision == KeyframeRuntime.AutoKeyDecision.UPDATE_NEAR
    val current = shared.animationAt(targetTime)
    val newX = (current.position.x + dx).coerceIn(-1f, 1f)
    val newY = (current.position.y + dy).coerceIn(-1f, 1f)
    val newScale = (current.scale * zoom).coerceIn(0.1f, 4f)
    val newRotation = normalizeRotationDeg(current.rotationDeg + deltaRotation)
    val changedX = newX.takeIf { dx != 0f && it != current.position.x }
    val changedY = newY.takeIf { dy != 0f && it != current.position.y }
    val changedScale = newScale.takeIf { zoom != 1f && it != current.scale }
    val changedRotation = newRotation.takeIf { deltaRotation != 0f && it != current.rotationDeg }
    if (changedX == null && changedY == null && changedScale == null && changedRotation == null) {
        if (persist) disarmPreviewTransformUndo()
        return false
    }
    val targetCurve = if (nearExisting) shared.curveAt(targetTime) else Curve.SMOOTH
    armPreviewTransformUndo()
    val updated = project.syncSharedTimeline(importLegacyAnimation = true)
        .updateSharedVideoClip(legacyClip.id) { clip ->
        var next = if (nearExisting) clip else clip.addAnimationKeyframe(targetTime, Curve.SMOOTH)
        changedX?.let {
            next = next.upsertAnimationValue(VideoAnimationProperty.POSITION_X, targetTime, it, targetCurve)
        }
        changedY?.let {
            next = next.upsertAnimationValue(VideoAnimationProperty.POSITION_Y, targetTime, it, targetCurve)
        }
        changedScale?.let {
            next = next.upsertAnimationValue(VideoAnimationProperty.SCALE, targetTime, it, targetCurve)
        }
        changedRotation?.let {
            next = next.upsertAnimationValue(VideoAnimationProperty.ROTATION, targetTime, it, targetCurve)
        }
        next
    }
    _state.update { currentState ->
        if (currentState.project?.id == original.id) currentState.copy(project = updated) else currentState
    }
    if (persist) {
        persistProject()
        disarmPreviewTransformUndo()
    }
    return true
}

/** Toggle the playhead keyframe for whichever layer type is currently selected. */
fun EditorViewModel.toggleKeyframeAtPlayheadForSelection(): Boolean {
    val state = _state.value
    val project = state.project ?: return false
    val playheadMs = livePlayheadMs()
    val textId = state.selectedTextOverlayId
    if (textId != null) {
        val owner = project.clips.firstOrNull { clip -> clip.textOverlays.any { it.id == textId } }
        if (owner != null) {
            toggleTextKeyframeAtPlayhead(owner.id, textId)
            return true
        }
    }
    val stickerId = state.selectedStickerId
    if (stickerId != null) {
        if (project.stickers.any { it.id == stickerId }) {
            toggleStickerKeyframeAtPlayhead(stickerId)
            return true
        }
        val owner = project.clips.firstOrNull { clip -> clip.stickers.any { it.id == stickerId } }
        if (owner != null) {
            toggleClipStickerKeyframeAtPlayhead(owner.id, stickerId)
            return true
        }
    }
    val clip = selectedVisibleVideoClipForKeyframe(state, playheadMs) ?: return false
    return toggleFrameKeyframeAtPlayheadFor(clip.id)
}

/** Single read model for the playhead keyframe pill across video, text and stickers. */
internal fun hasKeyframeAtPlayheadForSelection(state: EditorState, playheadMs: Long): Boolean {
    val project = state.project ?: return false
    val textId = state.selectedTextOverlayId
    if (textId != null) {
        val overlay = project.clips.asSequence()
            .flatMap { it.textOverlays.asSequence() }
            .firstOrNull { it.id == textId } ?: return false
        return overlay.keyframes.keyframes.any { abs(it.timeMs - playheadMs) <= 150L }
    }
    val stickerId = state.selectedStickerId
    if (stickerId != null) {
        val sticker = project.stickers.firstOrNull { it.id == stickerId }
            ?: project.clips.asSequence().flatMap { it.stickers.asSequence() }
                .firstOrNull { it.id == stickerId } ?: return false
        return sticker.keyframes.keyframes.any { abs(it.timeMs - playheadMs) <= 150L }
    }
    val clip = selectedVisibleVideoClipForKeyframe(state, playheadMs) ?: return false
    val fps = project.fps.takeIf { it > 0 } ?: 60
    val frame = TimelineFrameMath.frameIndex(playheadMs, fps)
    return clip.keyframes.keyframes.any { TimelineFrameMath.frameIndex(it.timeMs, fps) == frame }
}

/** True when the clip has any keyframe for [filter] — drives yellow dot signal in KeyframePanel. */
internal fun EditorViewModel.clipHasKeyframesForProperty(clipId: String, filter: KeyframePropertyFilter): Boolean {
    val project = _state.value.project ?: return false
    // Sync once with legacy import so legacy (MediaClip keyframe track) keys are
    // present on the shared VideoClip; caller avoids per-filter syncing by using
    // clipHasKeyframesForPropertySynced when it already has a synced project.
    val synced = project.syncSharedTimeline(importLegacyAnimation = true)
    return clipHasKeyframesForPropertySynced(synced, clipId, filter)
}

/** Same as [clipHasKeyframesForProperty] but operates on an already-synced project (no per-call sync). */
internal fun clipHasKeyframesForPropertySynced(
    project: com.apexstudio.app.domain.model.Project,
    clipId: String,
    filter: KeyframePropertyFilter
): Boolean {
    val clip = project.sharedVideoClip(clipId) ?: return false
    return when (filter) {
        KeyframePropertyFilter.POSITION -> clip.transform.positionKeyframes.isNotEmpty()
        KeyframePropertyFilter.SCALE -> clip.transform.scaleKeyframes.isNotEmpty()
        KeyframePropertyFilter.ROTATION -> clip.transform.rotationKeyframes.isNotEmpty()
        KeyframePropertyFilter.OPACITY -> clip.opacityKeyframes.isNotEmpty()
        KeyframePropertyFilter.VOLUME -> clip.volumeKeyframes.isNotEmpty()
        KeyframePropertyFilter.SATURATION -> clip.saturationKeyframes.isNotEmpty()
        KeyframePropertyFilter.EFFECT -> clip.filterKeyframes.isNotEmpty() || clip.effectIntensityKeyframes.isNotEmpty()
        KeyframePropertyFilter.ALL -> clip.transform.positionKeyframes.isNotEmpty()
            || clip.transform.scaleKeyframes.isNotEmpty()
            || clip.transform.rotationKeyframes.isNotEmpty()
            || clip.opacityKeyframes.isNotEmpty()
            || clip.volumeKeyframes.isNotEmpty()
            || clip.saturationKeyframes.isNotEmpty()
            || clip.filterKeyframes.isNotEmpty()
            || clip.effectIntensityKeyframes.isNotEmpty()
    }
}

/**
 * Beat-sync zoom: replace the selected clip's scale animation inside its
 * timeline window with smooth zoom pulses on every beat. Uses detected beat
 * markers when present, otherwise the project BPM grid. One undo entry.
 * Works for the selected video/photo/overlay clip and the selected text.
 */
fun EditorViewModel.applyBeatSyncZoom(
    direction: BeatZoomDirection,
    amount: Float? = null
): Boolean {
    val state = _state.value
    val project = state.project ?: return false
    val playheadMs = livePlayheadMs().coerceIn(0L, project.durationMs.coerceAtLeast(0L))
    val textId = state.selectedTextOverlayId
    if (textId != null) {
        val owner = project.clips.firstOrNull { clip -> clip.textOverlays.any { it.id == textId } }
            ?: return false
        val overlay = owner.textOverlays.firstOrNull { it.id == textId } ?: return false
        val start = overlay.startMs.coerceAtLeast(0L)
        val overlayEnd = overlay.endMs.takeIf { it > start && it != Long.MAX_VALUE }
            ?: project.durationMs.coerceAtLeast(start)
        val end = overlayEnd.coerceAtMost(project.durationMs.coerceAtLeast(start))
        if (end <= start) return false
        val beats = BeatSyncZoom.beatTimes(state.beatMarkersMs, state.bpm, start, end)
        val pulses = BeatSyncZoom.scaleKeyframes(start, end, beats, direction, amount)
        if (pulses.isEmpty()) return false
        pushUndo()
        // Text preview and export both read the legacy overlay keyframe track.
        // Generated keys sample the current position/rotation/opacity there, so
        // a beat zoom only changes the scale curve.
        updateTextOverlay(owner.id, overlay.id) { ov ->
            val existing = ov.keyframes
            val outside = existing.keyframes.filterNot { it.timeMs in start..end }
            val generated = pulses.map { key ->
                val sampled = existing.interpolateAt(key.timeMs)
                LegacyKeyframe(
                    id = existing.keyframes.firstOrNull { it.timeMs == key.timeMs }?.id
                        ?: "beat-${ov.id}-${key.timeMs}",
                    timeMs = key.timeMs,
                    translateX = sampled.translateX,
                    translateY = sampled.translateY,
                    scale = key.value,
                    rotationDeg = sampled.rotationDeg,
                    opacity = if (sampled.opacity > 0f) sampled.opacity else ov.opacity,
                    curve = KeyframeCurve.BEZIER
                )
            }
            ov.copy(keyframes = KeyframeTrack((outside + generated).sortedBy(LegacyKeyframe::timeMs)))
        }
        return true
    }
    val clip = selectedVisibleVideoClipForKeyframe(state, playheadMs) ?: return false
    return applyBeatZoomToClipWindow(clip.id, direction, amount)
}

/**
 * Applies the shared BeatSyncZoom pulse track to ONE clip's active timeline
 * window. Preview and export sample the same keyframes, and AI Auto Edit
 * reuses this exact path for its beat zoom punch option.
 */
internal fun EditorViewModel.applyBeatZoomToClipWindow(
    clipId: String,
    direction: BeatZoomDirection,
    amount: Float? = null,
    pushUndo: Boolean = true,
    persist: Boolean = true
): Boolean {
    val state = _state.value
    val project = state.project ?: return false
    val clip = project.clips.firstOrNull { it.id == clipId } ?: return false
    val window = clip.clipActiveWindowMs(project.clips) ?: return false
    val start = window.first.coerceAtLeast(0L)
    val end = (window.last + 1L).coerceAtMost(project.durationMs.coerceAtLeast(start))
    if (end <= start) return false
    val beats = BeatSyncZoom.beatTimes(state.beatMarkersMs, state.bpm, start, end)
    val pulses = BeatSyncZoom.scaleKeyframes(start, end, beats, direction, amount)
    if (pulses.isEmpty()) return false
    if (pushUndo) pushUndo()
    val synced = project.syncSharedTimeline()
    val updated = synced.updateSharedKeyframeTrack(clipId) { current ->
        // Replace the scale animation inside the clip window; pin every
        // property at the pulse times so the legacy mirror and the typed
        // timeline interpolate the same smooth segments (preview = export).
        var next = current.copy(
            transform = current.transform.copy(
                scaleKeyframes = current.transform.scaleKeyframes
                    .filterNot { it.timeMs in start..end }
            )
        )
        pulses.forEach { key -> next = next.addAnimationKeyframe(key.timeMs, Curve.SMOOTH) }
        pulses.forEach { key ->
            next = next.upsertAnimationValue(
                VideoAnimationProperty.SCALE, key.timeMs, key.value, Curve.SMOOTH
            )
        }
        next
    }
    _state.update { current -> if (current.project?.id == project.id) current.copy(project = updated) else current }
    if (persist) persistProject()
    return true
}
