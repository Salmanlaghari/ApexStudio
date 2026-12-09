package com.apexstudio.app.presentation.viewmodel

import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.domain.model.MediaClip
import kotlinx.coroutines.flow.update

// ---------------------------------------------------------------------------
// Background Removal — preview matte (PR-A).
//
// The toggle is stored per-clip on [MediaClip.backgroundRemoval] and
// every mutation goes through [updateClip] so the project
// auto-persists, exactly like the photo-edit tools. The live matte
// itself is rendered by BackgroundRemovalMatteOverlay in the preview;
// this controller owns the setting, the panel flag, and the
// preview-error line the panel displays.
//
// PR-A is preview-only: export does not render the matte yet, and
// ProjectExportPreflight fails closed while any visible main-track
// clip has the toggle on (see backgroundRemovalExportBlockReason).
// ---------------------------------------------------------------------------

fun EditorViewModel.openBackgroundRemovalPanel() =
    _state.update { it.copy(backgroundRemovalPanelOpen = true, backgroundRemovalPreviewError = null) }

fun EditorViewModel.closeBackgroundRemovalPanel() =
    _state.update { it.copy(backgroundRemovalPanelOpen = false) }

/** The clip the Background Removal panel acts on: the exact selection, never a fallback. */
fun EditorViewModel.selectedBackgroundRemovalClip(): MediaClip? {
    val s = _state.value
    return s.project?.clips?.firstOrNull { it.id == s.selectedClipId }
}

/** True when [clip] is in PR-A scope: a main-track VIDEO clip. */
fun MediaClip.isBackgroundRemovalSupported(): Boolean =
    type == ClipType.VIDEO && trackIndex == 0

fun EditorViewModel.setBackgroundRemovalEnabled(clipId: String, enabled: Boolean) {
    _state.update { it.copy(backgroundRemovalPreviewError = null) }
    updateClip(clipId) { clip -> clip.copy(backgroundRemoval = clip.backgroundRemoval.copy(enabled = enabled)) }
}

/** Records a preview-matte failure so the panel can explain the fallback to raw video. */
fun EditorViewModel.setBackgroundRemovalPreviewError(message: String?) =
    _state.update { it.copy(backgroundRemovalPreviewError = message) }
