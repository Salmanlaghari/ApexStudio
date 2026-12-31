package com.apexstudio.app.presentation.viewmodel

import com.apexstudio.app.domain.model.ClipType
import kotlinx.coroutines.flow.update

/**
 * Isolate Voice (per-clip voice isolation). Same target-capture pattern as
 * the Colour panel: the clip selected when the panel opens is captured, so
 * Apply always writes only that clip. Preview and export both read the
 * clip's [com.apexstudio.app.domain.model.MediaClip.voiceIsolateStrength]
 * through the same DenoiseAudioProcessor, so preview == export.
 */

/** The clip Isolate Voice can process: a selected main-track VIDEO clip. */
internal fun EditorViewModel.voiceIsolateTargetOrNull(): String? {
    val s = _state.value
    val clip = s.project?.clips?.firstOrNull { it.id == s.selectedClipId } ?: return null
    return clip.takeIf { it.type == ClipType.VIDEO }?.id
}

fun EditorViewModel.openVoiceIsolatePanel() {
    val targetId = voiceIsolateTargetOrNull() ?: return
    val clip = _state.value.project?.clips?.firstOrNull { it.id == targetId } ?: return
    val draft = clip.voiceIsolateStrength.takeIf { it > 0f }?.coerceIn(0f, 1f) ?: 0.6f
    _state.update {
        it.copy(
            voiceIsolatePanelOpen = true,
            voiceIsolateTargetClipId = targetId,
            voiceIsolateDraftStrength = draft,
            voiceIsolateCompareOriginal = false
        )
    }
}

/** Live slider change: state only (no project write, no undo entry). */
fun EditorViewModel.setVoiceIsolateDraftStrength(strength: Float) {
    val safe = if (strength.isFinite()) strength.coerceIn(0f, 1f) else 0f
    _state.update { it.copy(voiceIsolateDraftStrength = safe) }
}

/** Before/after preview toggle: true plays the original audio. */
fun EditorViewModel.setVoiceIsolateCompareOriginal(original: Boolean) {
    _state.update { it.copy(voiceIsolateCompareOriginal = original) }
}

/** Apply the draft strength to the captured clip only, as one undo step. */
fun EditorViewModel.applyVoiceIsolate() {
    val s = _state.value
    val targetId = s.voiceIsolateTargetClipId ?: return
    val clip = s.project?.clips?.firstOrNull { it.id == targetId } ?: return
    val strength = if (s.voiceIsolateDraftStrength.isFinite()) {
        s.voiceIsolateDraftStrength.coerceIn(0f, 1f)
    } else 0f
    if (clip.voiceIsolateStrength != strength) {
        pushUndo()
        updateClip(targetId, persist = true) { it.copy(voiceIsolateStrength = strength) }
    }
    closeVoiceIsolatePanel()
}

/** Remove Isolate Voice from the captured clip, as one undo step. */
fun EditorViewModel.removeVoiceIsolate() {
    val s = _state.value
    val targetId = s.voiceIsolateTargetClipId ?: return
    val clip = s.project?.clips?.firstOrNull { it.id == targetId } ?: return
    if (clip.voiceIsolateStrength != 0f) {
        pushUndo()
        updateClip(targetId, persist = true) { it.copy(voiceIsolateStrength = 0f) }
    }
    closeVoiceIsolatePanel()
}

fun EditorViewModel.closeVoiceIsolatePanel() {
    _state.update {
        it.copy(
            voiceIsolatePanelOpen = false,
            voiceIsolateTargetClipId = null,
            voiceIsolateCompareOriginal = false
        )
    }
    flushProject()
}
