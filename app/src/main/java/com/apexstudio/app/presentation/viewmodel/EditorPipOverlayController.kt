package com.apexstudio.app.presentation.viewmodel

import com.apexstudio.app.domain.model.AnimatedTransform
import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.domain.model.Keyframe
import com.apexstudio.app.domain.model.KeyframeTrack
import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.domain.model.OverlayBlend
import kotlinx.coroutines.flow.update

private fun Float.finiteOr(fallback: Float): Float = if (isFinite()) this else fallback

/**
 * PiP / image overlay canvas editing (Prince round-4 feedback item 2a:
 * "Overlay picture lag gaya lekin EDIT nahi ho raha").
 *
 * Overlay clips (MediaClip with type == ClipType.OVERLAY) carry their own
 * transform (pipX / pipY / pipScale / pipRotationDeg / pipOpacity) on the
 * clip itself — not in transient UI state — so the live preview canvas
 * and the export GL effect always render the same thing.
 *
 * Gesture flow mirrors the sticker canvas: drag / pinch handlers call the
 * move/scale/rotate variants with persist = false for live preview, then
 * [persistOverlayClipGesture] once the gesture ends to write the project.
 *
 * Undo: every overlay mutation is undoable. Continuous gestures /
 * sliders arm ONE undo entry per interaction (see [armOverlayUndo]):
 * the first live update snapshots the pre-gesture state; the rest of
 * the interaction does not push more entries, so one Undo restores the
 * state from before the drag. Discrete actions (add / delete / keyframe
 * add / remove / track move) push their own entry via the generic
 * functions they call.
 */

/**
 * Snapshot the current clips for undo, at most once per interaction.
 * Call on the first live update of a gesture / slider drag; call
 * [disarmOverlayUndo] when the interaction ends.
 */
fun EditorViewModel.armOverlayUndo() {
    if (!overlayEditUndoArmed) {
        pushUndo()
        overlayEditUndoArmed = true
    }
}

/** Allow the next overlay interaction to push its own undo entry. */
fun EditorViewModel.disarmOverlayUndo() {
    overlayEditUndoArmed = false
}

fun EditorViewModel.selectOverlayClip(id: String?) =
    _state.update { state ->
        // Single selection: picking an overlay on the canvas also makes
        // it the timeline selection (so the clip bar + properties panel
        // target it); deselecting it clears the timeline selection only
        // if the timeline selection IS an overlay.
        val selectedClip = state.project?.clips?.firstOrNull { it.id == state.selectedClipId }
        if (id == null) {
            state.copy(
                selectedOverlayClipId = null,
                overlayPropsOpen = false,
                selectedClipId = if (selectedClip?.isOverlayLayerClip == true) null else state.selectedClipId
            )
        } else {
            // Universal tap-to-edit: canvas PiP tap clears text /
            // sticker / audio / adjustment / transition selections.
            state.clearedItemSelection().copy(
                selectedOverlayClipId = id,
                selectedClipId = id
            )
        }
    }

fun EditorViewModel.moveOverlayClip(
    clipId: String,
    dx: Float,
    dy: Float,
    persist: Boolean = true
) {
    if (_state.value.project?.clips?.firstOrNull { it.id == clipId }?.isOverlayLayerClip != true) return
    if (!persist) armOverlayUndo()
    updateClip(clipId, persist) { clip ->
        val x = clip.pipX.finiteOr(0.85f)
        val y = clip.pipY.finiteOr(0.85f)
        val centerRange = MediaClipPipScale.centerBoundsForScale(clip.pipScale)
        clip.copy(
            pipX = (x + dx.finiteOr(0f)).coerceIn(centerRange),
            pipY = (y + dy.finiteOr(0f)).coerceIn(centerRange)
        )
    }
}

fun EditorViewModel.scaleOverlayClip(
    clipId: String,
    scale: Float,
    persist: Boolean = true
) {
    if (_state.value.project?.clips?.firstOrNull { it.id == clipId }?.isOverlayLayerClip != true) return
    if (!persist) armOverlayUndo()
    updateClip(clipId, persist) { clip ->
        clip.copy(
            pipScale = scale.finiteOr(clip.pipScale.finiteOr(0.25f))
                .coerceIn(MediaClipPipScale.MIN, MediaClipPipScale.MAX)
        )
    }
}

fun EditorViewModel.rotateOverlayClip(
    clipId: String,
    deltaDeg: Float,
    persist: Boolean = true
) {
    if (_state.value.project?.clips?.firstOrNull { it.id == clipId }?.isOverlayLayerClip != true) return
    if (!persist) armOverlayUndo()
    updateClip(clipId, persist) { clip ->
        // Reduce each operand before adding: two finite Floats can overflow to infinity.
        val current = clip.pipRotationDeg.finiteOr(0f) % 360f
        val delta = deltaDeg.finiteOr(0f) % 360f
        clip.copy(pipRotationDeg = (current + delta) % 360f)
    }
}

fun EditorViewModel.setOverlayClipOpacity(clipId: String, opacity: Float) {
    val clip = _state.value.project?.clips?.firstOrNull { it.id == clipId }
    if (clip?.isOverlayLayerClip != true) return
    if (clip.keyframes.keyframes.isNotEmpty()) {
        // CapCut-style auto-keyframe: once the overlay has keyframes,
        // the Opacity slider pins opacity at the playhead (snapping to
        // the nearest keyframe within 1s, like canvas gestures) instead
        // of moving the base value. With no keyframes the slider keeps
        // its existing meaning: edit the base pipOpacity.
        val t = clip.keyframes.interpolateAt(livePlayheadMs())
        upsertOverlayKeyframe(
            clipId,
            livePlayheadMs(),
            t.translateX,
            t.translateY,
            t.scale,
            t.rotationDeg,
            opacity
        )
        return
    }
    armOverlayUndo()
    updateClip(clipId) { clip ->
        clip.copy(pipOpacity = opacity.finiteOr(clip.pipOpacity.finiteOr(1f)).coerceIn(0f, 1f))
    }
}

/** Flush the project after a gesture that streamed persist = false updates. */
fun EditorViewModel.persistOverlayClipGesture(clipId: String) {
    disarmOverlayUndo()
    updateClip(clipId, persist = true) { it }
}

fun EditorViewModel.removeOverlayClip(clipId: String) {
    deleteClip(clipId)
    if (_state.value.selectedOverlayClipId == clipId) {
        _state.update { it.copy(selectedOverlayClipId = null) }
    }
}

/**
 * Duplicate an overlay onto its own new overlay track while preserving its
 * timeline position, transform (size/pos/rotation/opacity), and keyframes.
 * The new layer gets the next free track index so it renders on top of the
 * original in both preview and export.
 */
fun EditorViewModel.duplicateOverlayClip(clipId: String) {
    val project = _state.value.project ?: return
    val target = project.clips.firstOrNull { it.id == clipId }
        ?.takeIf { it.isOverlayLayerClip } ?: return
    pushUndo()
    disarmOverlayUndo()
    val occupied = project.clips
        .filter { it.isOverlayLayerClip }
        .map { it.trackIndex }
    val newLayer = nextOverlayTrackIndex(occupied)
    val newId = "clip_${System.currentTimeMillis()}_ovdup"
    val cloned = com.apexstudio.app.domain.model.ClipCategoryIsolation.deepCloneForBranch(
        target,
        newId = newId
    ).copy(
        type = ClipType.OVERLAY,
        trackIndex = newLayer,
        timelineOffsetMs = target.timelineOffsetMs
    )
    _state.update { s ->
        val p = s.project ?: return@update s
        val updated = p.clips + cloned
        val newDur = computeTimelineDurationMs(updated, p.audioTracks, p.transitions)
        s.clearedItemSelection().copy(
            project = p.copy(clips = updated, durationMs = newDur),
            durationMs = newDur,
            selectedClipId = cloned.id,
            selectedOverlayClipId = cloned.id,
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


/** Default overlay size: 60% of frame width, centred (CapCut-style). */
internal const val DEFAULT_OVERLAY_SCALE = 0.6f

/** One-tap rescue for a tiny corner overlay: centre, readable size, no rotation. */
internal fun centeredOverlayClip(clip: MediaClip): MediaClip =
    if (!clip.isOverlayLayerClip) clip else clip.copy(
        type = ClipType.OVERLAY,
        pipX = 0.5f,
        pipY = 0.5f,
        pipScale = DEFAULT_OVERLAY_SCALE,
        pipRotationDeg = 0f
    )

fun EditorViewModel.centerSelectedOverlay() {
    val id = _state.value.selectedClipId ?: return
    val clip = _state.value.project?.clips?.firstOrNull { it.id == id } ?: return
    if (!clip.isOverlayLayerClip) return
    pushUndo()
    disarmOverlayUndo()
    updateClip(id) { centeredOverlayClip(it) }
}

// ---- Properties panel setters (all undoable, one entry per drag) ----

private inline fun EditorViewModel.updateOverlayProperties(
    clipId: String,
    transform: (MediaClip) -> MediaClip
) {
    val clip = _state.value.project?.clips?.firstOrNull { it.id == clipId }
        ?.takeIf { it.isOverlayLayerClip } ?: return
    val updated = transform(clip)
    if (updated == clip) return
    armOverlayUndo()
    updateClip(clipId) { updated }
}

fun EditorViewModel.setOverlayBlend(clipId: String, blend: OverlayBlend) {
    updateOverlayProperties(clipId) { it.copy(overlayBlend = blend) }
}

fun EditorViewModel.setOverlayBorder(
    clipId: String,
    widthFraction: Float,
    colorArgb: Int
) {
    updateOverlayProperties(clipId) {
        it.copy(
            overlayBorderWidth = widthFraction.finiteOr(it.overlayBorderWidth.finiteOr(0f))
                .coerceIn(0f, 0.05f),
            overlayBorderColor = colorArgb
        )
    }
}

fun EditorViewModel.setOverlayShadow(clipId: String, strength: Float) {
    updateOverlayProperties(clipId) {
        it.copy(overlayShadow = strength.finiteOr(it.overlayShadow.finiteOr(0f)).coerceIn(0f, 1f))
    }
}

fun EditorViewModel.setOverlayFlip(
    clipId: String,
    flipH: Boolean,
    flipV: Boolean
) {
    updateOverlayProperties(clipId) { it.copy(overlayFlipH = flipH, overlayFlipV = flipV) }
}

fun EditorViewModel.setOverlayVolume(clipId: String, volume: Float) {
    updateOverlayProperties(clipId) {
        it.copy(overlayVolume = volume.finiteOr(it.overlayVolume.finiteOr(0f)).coerceIn(0f, 2f))
    }
}

// ---- Overlay keyframes ----

/**
 * Insert or replace a keyframe at [timeMs] with the given ABSOLUTE
 * overlay transform (translateX = pipX, translateY = pipY,
 * scale = pipScale, rotationDeg, opacity). Called by canvas gestures
 * while the clip has keyframes, and by the properties panel's
 * "Add keyframe" button.
 *
 * The upsert snaps to the nearest existing keyframe within 1s (so a
 * drag during playback edits that keyframe instead of spraying one
 * per frame); otherwise it creates a new keyframe at [timeMs].
 */
fun EditorViewModel.upsertOverlayKeyframe(
    clipId: String,
    timeMs: Long,
    x: Float,
    y: Float,
    scale: Float,
    rotationDeg: Float,
    opacity: Float,
    persist: Boolean = true
) {
    if (_state.value.project?.clips?.firstOrNull { it.id == clipId }?.isOverlayLayerClip != true) return
    armOverlayUndo()
    updateClip(clipId, persist = persist) { clip ->
        val kfs = clip.keyframes.keyframes
        val nearest = kfs.minByOrNull { kotlin.math.abs(it.timeMs - timeMs) }
        val previous = nearest?.takeIf { kotlin.math.abs(it.timeMs - timeMs) <= 1000L }
        val safeScale = scale.finiteOr(previous?.scale?.finiteOr(clip.pipScale.finiteOr(0.25f)) ?: clip.pipScale.finiteOr(0.25f))
            .coerceIn(MediaClipPipScale.MIN, MediaClipPipScale.MAX)
        val centerRange = MediaClipPipScale.centerBoundsForScale(safeScale)
        val safeX = x.finiteOr(previous?.translateX?.finiteOr(clip.pipX.finiteOr(0.85f)) ?: clip.pipX.finiteOr(0.85f)).coerceIn(centerRange)
        val safeY = y.finiteOr(previous?.translateY?.finiteOr(clip.pipY.finiteOr(0.85f)) ?: clip.pipY.finiteOr(0.85f)).coerceIn(centerRange)
        val safeRotation = rotationDeg.finiteOr(previous?.rotationDeg?.finiteOr(clip.pipRotationDeg.finiteOr(0f)) ?: clip.pipRotationDeg.finiteOr(0f))
        val safeOpacity = opacity.finiteOr(previous?.opacity?.finiteOr(clip.pipOpacity.finiteOr(1f)) ?: clip.pipOpacity.finiteOr(1f)).coerceIn(0f, 1f)
        val newKf = if (nearest != null && kotlin.math.abs(nearest.timeMs - timeMs) <= 1000L) {
            nearest.copy(
                translateX = safeX,
                translateY = safeY,
                scale = safeScale,
                rotationDeg = safeRotation,
                opacity = safeOpacity
            )
        } else {
            Keyframe(
                id = java.util.UUID.randomUUID().toString(),
                timeMs = timeMs,
                translateX = safeX,
                translateY = safeY,
                scale = safeScale,
                rotationDeg = safeRotation,
                opacity = safeOpacity
            )
        }
        val updated = if (nearest != null && kotlin.math.abs(nearest.timeMs - timeMs) <= 1000L) {
            kfs.map { if (it.id == nearest.id) newKf else it }
        } else {
            (kfs + newKf).sortedBy { it.timeMs }
        }
        clip.copy(keyframes = KeyframeTrack(updated))
    }
}

/**
 * Capture the overlay's CURRENT effective transform (keyframe-aware) as
 * a keyframe at [timeMs]. "Add keyframe" in the properties panel.
 */
fun EditorViewModel.captureOverlayKeyframe(clipId: String, timeMs: Long) {
    val clip = _state.value.project?.clips?.firstOrNull { it.id == clipId } ?: return
    // Capture the current transform as an AnimatedTransform (NOT a
    // Keyframe — upsertOverlayKeyframe owns id assignment, so no
    // placeholder/empty id is ever created here).
    val at = if (clip.keyframes.keyframes.isEmpty()) {
        // No keyframes yet: the current transform is the pip base values.
        AnimatedTransform(
            translateX = clip.pipX,
            translateY = clip.pipY,
            scale = clip.pipScale,
            rotationDeg = clip.pipRotationDeg,
            opacity = clip.pipOpacity
        )
    } else {
        clip.keyframes.interpolateAt(timeMs)
    }
    upsertOverlayKeyframe(
        clipId, timeMs, at.translateX, at.translateY, at.scale, at.rotationDeg, at.opacity
    )
}

/** Delete one overlay keyframe. */
fun EditorViewModel.removeOverlayKeyframe(clipId: String, keyframeId: String) {
    val clip = _state.value.project?.clips?.firstOrNull { it.id == clipId }
        ?.takeIf { it.isOverlayLayerClip } ?: return
    if (clip.keyframes.keyframes.none { it.id == keyframeId }) return
    pushUndo()
    updateClip(clipId) { clip ->
        clip.copy(
            keyframes = KeyframeTrack(
                clip.keyframes.keyframes.filter { it.id != keyframeId }
            )
        )
    }
}

// ---- Properties panel open/close ----

fun EditorViewModel.openOverlayPropsPanel() {
    _state.update { it.copy(overlayPropsOpen = true) }
}

fun EditorViewModel.closeOverlayPropsPanel() {
    disarmOverlayUndo()
    _state.update { it.copy(overlayPropsOpen = false) }
}

// ---- Opacity bottom sheet open/close ----

fun EditorViewModel.openOpacityPanel() {
    val clipId = _state.value.selectedClipId
    if (clipId == null) return
    _state.update { it.copy(opacityPanelOpen = true) }
}

fun EditorViewModel.closeOpacityPanel() {
    _state.update { it.copy(opacityPanelOpen = false) }
}

// ---- Free transform panel open/close ----

fun EditorViewModel.openFreeTransformPanel() {
    _state.update { it.copy(freeTransformOpen = true) }
}

fun EditorViewModel.closeFreeTransformPanel() {
    _state.update { it.copy(freeTransformOpen = false) }
}

/** PiP overlay scale limits shared by the canvas and the export config. */
fun EditorViewModel.resetOverlayTransform(clipId: String) {
    updateOverlayProperties(clipId) { clip ->
        clip.copy(
            pipX = 0.5f,
            pipY = 0.5f,
            pipScale = 0.35f,
            pipRotationDeg = 0f,
            pipOpacity = 1f
        )
    }
}

object MediaClipPipScale {
    const val MIN: Float = 0.05f
    /** 1000% zoom cap shared by preview, keyframe editor, importer, and GL export. */
    const val MAX: Float = 10.0f

    /**
     * Normalized center pan range for an overlay at [scale].
     * At scale <= 1.0 the center stays within 0..1; when zoomed past full
     * frame (up to 1000%) the center may pan outside 0..1 so any cropped edge
     * of the zoomed media can be framed while staying clipped to the canvas.
     */
    fun centerBoundsForScale(scale: Float): ClosedFloatingPointRange<Float> {
        val safe = if (scale.isFinite()) scale.coerceIn(MIN, MAX) else 1f
        if (safe <= 1f) return 0f..1f
        val half = safe * 0.5f
        return (1f - half)..half
    }
}

// ---- Manual background replace (brush cutout) ----

/** Confirm: uri becomes baked cutout PNG; settings keep original+strokes. */
fun EditorViewModel.applyManualCutout(
    clipId: String,
    cutoutUri: String,
    settings: com.apexstudio.app.domain.model.ManualCutoutSettings
) {
    if (cutoutUri.isBlank()) return
    pushUndo()
    updateClip(clipId) { clip ->
        clip.copy(
            uri = cutoutUri,
            manualCutout = com.apexstudio.app.domain.model.ManualCutoutMath.sanitized(settings)
        )
    }
}

/** Replace overlay photo; clears previous cutout (new photo, fresh start). */
fun EditorViewModel.replaceOverlayPhoto(clipId: String, newUri: String) {
    if (newUri.isBlank()) return
    pushUndo()
    updateClip(clipId) { it.copy(uri = newUri, manualCutout = null) }
}

fun EditorViewModel.setOverlayRotation(clipId: String, rotationDeg: Float) {
    updateOverlayProperties(clipId) {
        it.copy(pipRotationDeg = rotationDeg.finiteOr(it.pipRotationDeg.finiteOr(0f)) % 360f)
    }
}
