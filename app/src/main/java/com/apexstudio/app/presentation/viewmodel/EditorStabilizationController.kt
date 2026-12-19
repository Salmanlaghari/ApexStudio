package com.apexstudio.app.presentation.viewmodel

import androidx.lifecycle.viewModelScope
import com.apexstudio.app.data.stabilization.AndroidStabilizationSource
import com.apexstudio.app.data.stabilization.SoftwareStabilizationAnalyzer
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
 * [StabilizationCache]. Gyro metadata na mile to software
 * frame-motion analysis chalti hai (Prince, 19 Dec 2026), is liye
 * enabling kabhi refuse nahi hoti — analysis fail ho jaye to panel
 * saaf status + Retry dikhata hai aur effect node nahi banta.
 */

/** Sets the stabilization settings of one clip, keeping everything else. */
fun EditorViewModel.updateStabilization(
    clipId: String,
    settings: StabilizationSettings
) {
    val targetClip = _state.value.project?.clips?.firstOrNull { it.id == clipId } ?: return
    val clean = settings.sanitized()
    if (targetClip.stabilization == clean) return
    _state.update { state ->
        val updatedClips = state.project?.clips?.map { clip ->
            if (clip.id == clipId) clip.copy(stabilization = clean) else clip
        } ?: emptyList()
        state.copy(project = state.project?.copy(clips = updatedClips))
    }
    if (clean.enabled) prepareStabilizationAnalysis(targetClip)
    persistProject(refreshLegacyClipFields = true)
}

/** Kicks off (or resumes) gyro analysis for [clip] if not already terminal. */
fun EditorViewModel.prepareStabilizationAnalysis(clip: MediaClip) {
    val ctx = context ?: return
    if (StabilizationCache.isPrepared(clip.id, clip.uri)) return
    if (StabilizationCache.availability(clip.id, clip.uri) == StabilizationAvailability.ANALYZING) return
    viewModelScope.launch {
        StabilizationCache.prepare(
            clip.id, clip.uri,
            sourceProvider = { AndroidStabilizationSource.open(ctx, clip.uri) },
            softwareFallback = {
                SoftwareStabilizationAnalyzer.analyze(
                    ctx, clip.uri, clip.trimStartMs, clip.trimEndMs
                )
            }
        )
    }
}

/** Clears a failed analysis and runs it again (panel Retry). */
fun EditorViewModel.retryStabilizationAnalysis(clip: MediaClip) {
    StabilizationCache.invalidate(clip.id)
    prepareStabilizationAnalysis(clip)
}
