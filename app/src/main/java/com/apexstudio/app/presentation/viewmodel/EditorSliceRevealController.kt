package com.apexstudio.app.presentation.viewmodel

import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.domain.model.SliceRevealSettings
import com.apexstudio.app.domain.model.SpeedCurveMath
import kotlinx.coroutines.flow.update

// Slice Reveal intro + overlay splice/blend strength. Settings live on
// the clip, so they persist, autosave and undo like other clip edits.

fun MediaClip.isSliceRevealTarget(): Boolean = type == ClipType.VIDEO && trackIndex == 0

fun EditorViewModel.openSliceRevealPanelTopLevel() {
    val state = _state.value
    val selected = state.project?.clips?.firstOrNull { it.id == state.selectedClipId }
    if (selected?.isSliceRevealTarget() != true) {
        state.project?.clips?.firstOrNull { it.isSliceRevealTarget() }?.let { selectClip(it.id) }
    }
    val clips = _state.value.project?.clips.orEmpty()
    val target = clips.firstOrNull { it.id == _state.value.selectedClipId }
        ?.takeIf { it.isSliceRevealTarget() }
    if (target != null) {
        // Start of the clip, so the reveal is visible right away.
        seekTo(SpeedCurveMath.timelineStartMsForClip(clips, target))
    }
    _state.update { it.copy(sliceRevealPanelOpen = true) }
}

fun EditorViewModel.closeSliceRevealPanel() =
    _state.update { it.copy(sliceRevealPanelOpen = false) }

fun EditorViewModel.setSliceReveal(clipId: String, settings: SliceRevealSettings) {
    val clip = _state.value.project?.clips?.firstOrNull { it.id == clipId } ?: return
    val sanitized = settings.sanitized()
    if (clip.sliceReveal == sanitized) return
    pushUndo()
    updateClip(clipId) { it.copy(sliceReveal = sanitized) }
}

fun EditorViewModel.setOverlayBlendStrength(clipId: String, strength: Float) {
    val clip = _state.value.project?.clips?.firstOrNull { it.id == clipId }
        ?.takeIf { it.type == ClipType.OVERLAY } ?: return
    val value = strength.coerceIn(0f, 1f)
    if (clip.overlayBlendStrength == value) return
    armOverlayUndo()
    updateClip(clipId) { it.copy(overlayBlendStrength = value) }
}
