package com.apexstudio.app.presentation.viewmodel

import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.domain.model.transform.FreeClipTransform
import com.apexstudio.app.domain.model.transform.persistFreeTransformToClip
import kotlinx.coroutines.flow.update

/**
 * Free-clip transform (pinch zoom + two-finger rotate + X/Y position) for
 * the MAIN track clip, owned by the editor session so a gesture can zoom
 * beyond 100% and rotate past 180 degrees without hitting persisted ranges.
 *
 * The free transform is written back onto the clip's existing, backwards
 * compatible fields at gesture end:
 * - MAIN clip: the typed animation track at the playhead, so the preview
 *   (and export, which samples the same track) already shows the transform
 *   during the gesture; the base values become the position/scale/rotation
 *   the user started from.
 * - OVERLAY clip: pipX / pipY / pipScale / pipRotationDeg (the fields the
 *   export PiP effect already reads).
 *
 * One undo entry per gesture (armed on the first live update).
 */

/** Free transform of the currently selected main track clip, or null. */
fun EditorViewModel.mainClipFreeTransform(): FreeClipTransform? {
    val state = _state.value
    val clipId = state.selectedClipId ?: return null
    val clip = state.project?.clips?.firstOrNull { it.id == clipId } ?: return null
    if (clip.isOverlayLayerClip) return null
    return freeTransformOfClip(clip)
}

/** The persisted base transform of [clip] as a [FreeClipTransform] (zoom 1). */
internal fun EditorViewModel.freeTransformOfClip(clip: com.apexstudio.app.domain.model.MediaClip): FreeClipTransform {
    if (clip.isOverlayLayerClip) {
        val base = FreeClipTransform(
            centerX = clip.pipX,
            centerY = clip.pipY,
            zoom = 1f,
            rotationDeg = clip.pipRotationDeg,
            rawRotationDeg = clip.pipRotationDeg,
            pivotX = 0.5f,
            pivotY = 0.5f,
            positionInitialized = true
        )
        // Overlays persist absolute values: the free transform is relative to
        // them, so the identity free transform maps back to the same base.
        return base
    }
    // Main clips: base position/scale/rotation at the playhead (keeps the
    // gesture anchored to what is on screen).
    val playhead = livePlayheadMs()
    val animated = clip.keyframes.interpolateAt(playhead)
    return FreeClipTransform(
        centerX = animated.translateX,
        centerY = animated.translateY,
        zoom = animated.scale,
        rotationDeg = animated.rotationDeg,
        rawRotationDeg = animated.rotationDeg,
        pivotX = 0.5f,
        pivotY = 0.5f,
        positionInitialized = true
    )
}

/** Apply a unified free-transform delta and stream it live (persist=false). */
fun EditorViewModel.applyMainClipFreeTransform(
    free: FreeClipTransform,
    persist: Boolean = false
): Boolean {
    val state = _state.value
    val clipId = state.selectedClipId ?: return false
    val clip = state.project?.clips?.firstOrNull { it.id == clipId } ?: return false
    if (clip.isOverlayLayerClip) return false
    if (clip.keyframes.keyframes.isEmpty()) return false
    if (!persist) armPreviewTransformUndo()
    val updated = persistFreeTransformToClip(clip, free, playheadMs = livePlayheadMs())
    if (updated == clip) {
        if (persist) disarmPreviewTransformUndo()
        return false
    }
    _state.update { current ->
        if (current.project?.id == state.project?.id && current.project != null) {
            current.copy(project = current.project.copy(
                clips = current.project.clips.map { if (it.id == clip.id) updated else it }
            ))
        } else current
    }
    if (persist) {
        persistProject()
        disarmPreviewTransformUndo()
    }
    return true
}

/** Apply a unified free transform to the selected OVERLAY clip, live. */
fun EditorViewModel.applyOverlayClipFreeTransform(
    clipId: String,
    free: FreeClipTransform,
    persist: Boolean = false
): Boolean {
    val state = _state.value
    val clip = state.project?.clips?.firstOrNull { it.id == clipId } ?: return false
    if (!clip.isOverlayLayerClip) return false
    if (!persist) armOverlayUndo()
    val updated = persistFreeTransformToClip(clip, free, playheadMs = livePlayheadMs())
    if (updated == clip) {
        if (persist) disarmOverlayUndo()
        return false
    }
    _state.update { current ->
        if (current.project?.id == state.project?.id && current.project != null) {
            current.copy(project = current.project.copy(
                clips = current.project.clips.map { if (it.id == clip.id) updated else it }
            ))
        } else current
    }
    if (persist) {
        persistProject()
        disarmOverlayUndo()
    }
    return true
}
