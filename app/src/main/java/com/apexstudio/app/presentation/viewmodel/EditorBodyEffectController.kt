package com.apexstudio.app.presentation.viewmodel

import com.apexstudio.app.domain.model.BodyEffectSettings
import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.domain.model.sanitized

// ---------------------------------------------------------------------------
// Body effects + photo effects (grouped Effects sheet).
//
// Body effects are stored per-clip on [MediaClip.bodyEffect] and
// rendered by the person-matte pipeline (preview overlay + export
// bake share BodyEffectCompositor). Photo effects are stored on
// [MediaClip.photoEdit] and rendered inside PhotoEditRenderer's
// shared preview/export pipeline. All mutations go through
// [updateClip] so the project auto-persists and undo snapshots work.
// ---------------------------------------------------------------------------

/** The clip body effects act on: exact selection, main-track VIDEO only. */
fun EditorViewModel.selectedBodyEffectClip(): MediaClip? {
    val s = _state.value
    val clip = s.project?.clips?.firstOrNull { it.id == s.selectedClipId } ?: return null
    return clip.takeIf { it.type == ClipType.VIDEO && it.trackIndex == 0 }
}

fun EditorViewModel.setBodyEffect(clipId: String, settings: BodyEffectSettings) {
    updateClip(clipId) { clip -> clip.copy(bodyEffect = settings.sanitized()) }
}

fun EditorViewModel.updateBodyEffect(
    clipId: String,
    transform: (BodyEffectSettings) -> BodyEffectSettings
) {
    updateClip(clipId) { clip ->
        clip.copy(bodyEffect = transform(clip.bodyEffect).sanitized())
    }
}

/** Set/clear the still-photo effect on an IMAGE or still-overlay clip. */
fun EditorViewModel.setPhotoEffect(clipId: String, fxId: String?, intensity: Float? = null) {
    updatePhotoEdit(clipId) { edit ->
        edit.copy(
            fxId = fxId,
            fxIntensity = (intensity ?: edit.fxIntensity)
                .takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 1f
        )
    }
}

fun EditorViewModel.setPhotoEffectIntensity(clipId: String, intensity: Float) {
    updatePhotoEdit(clipId) { edit ->
        edit.copy(
            fxIntensity = intensity.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 1f
        )
    }
}
