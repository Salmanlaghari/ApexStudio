package com.apexstudio.app.presentation.viewmodel

import androidx.lifecycle.viewModelScope
import com.apexstudio.app.data.stabilization.AndroidSoftwareStabilization
import com.apexstudio.app.data.stabilization.AndroidStabilizationSource
import com.apexstudio.app.data.stabilization.StabilizationAvailability
import com.apexstudio.app.data.stabilization.StabilizationCache
import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.domain.model.StabilizationSettings
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Wave 3 stabilization wiring on the editor view model (the
 * EditorBackgroundRemovalController / updateBeauty pattern).
 *
 * Settings live on the clip; analysis results live in
 * [StabilizationCache]. Enabling stabilization on a clip whose gyro
 * availability is NO_GYRO is refused here as well as in the UI, so a
 * persisted enabled flag can never survive onto a gyro-less clip.
 */

/** Sets the stabilization settings of one clip, keeping everything else. */
fun EditorViewModel.updateStabilization(
    clipId: String,
    settings: StabilizationSettings
) {
    val targetClip = _state.value.project?.clips?.firstOrNull { it.id == clipId } ?: return
    val clean = settings.sanitized()
    // Gyro mode still refuses gyro-less clips; SOFTWARE mode is the
    // frame-analysis path that works on every video (Prince,
    // 19 Dec 2026).
    if (clean.enabled &&
        clean.mode == com.apexstudio.app.domain.model.StabilizationMode.GYRO &&
        StabilizationCache.availability(clipId, targetClip.uri) == StabilizationAvailability.NO_GYRO
    ) return
    if (targetClip.stabilization == clean) return
    _state.update { state ->
        val updatedClips = state.project?.clips?.map { clip ->
            if (clip.id == clipId) clip.copy(stabilization = clean) else clip
        } ?: emptyList()
        state.copy(project = state.project?.copy(clips = updatedClips))
    }
    if (clean.enabled) {
        if (clean.mode == com.apexstudio.app.domain.model.StabilizationMode.SOFTWARE) {
            prepareSoftwareStabilizationAnalysis(targetClip)
        } else {
            prepareStabilizationAnalysis(targetClip)
        }
    }
    persistProject(refreshLegacyClipFields = true)
}

/** Kicks off (or resumes) gyro analysis for [clip] if not already terminal. */
fun EditorViewModel.prepareStabilizationAnalysis(clip: MediaClip) {
    val ctx = context ?: return
    if (StabilizationCache.isPrepared(clip.id, clip.uri)) return
    if (StabilizationCache.availability(clip.id, clip.uri) == StabilizationAvailability.ANALYZING) return
    viewModelScope.launch {
        StabilizationCache.prepare(clip.id, clip.uri) {
            AndroidStabilizationSource.open(ctx, clip.uri)
        }
    }
}

/** Kicks off software frame analysis for [clip] if not already terminal. */
fun EditorViewModel.prepareSoftwareStabilizationAnalysis(clip: MediaClip) {
    val ctx = context ?: return
    if (StabilizationCache.isSoftwarePrepared(clip.id, clip.uri)) return
    if (StabilizationCache.softwareAvailability(clip.id, clip.uri) ==
        StabilizationAvailability.ANALYZING
    ) return
    viewModelScope.launch {
        StabilizationCache.prepareSoftware(clip.id, clip.uri) {
            AndroidSoftwareStabilization.analyzePath(
                ctx, clip.uri, clip.trimStartMs, clip.trimEndMs
            )
        }
    }
}

/**
 * Clears a failed analysis and runs it again (panel Retry, PR #545).
 * Software retry resets only the software entry; gyro retry clears
 * the whole entry because gyro availability itself is terminal.
 */
fun EditorViewModel.retryStabilizationAnalysis(clip: MediaClip) {
    if (clip.stabilization.mode ==
        com.apexstudio.app.domain.model.StabilizationMode.SOFTWARE
    ) {
        StabilizationCache.invalidateSoftware(clip.id, clip.uri)
        prepareSoftwareStabilizationAnalysis(clip)
    } else {
        StabilizationCache.invalidate(clip.id)
        prepareStabilizationAnalysis(clip)
    }
}
