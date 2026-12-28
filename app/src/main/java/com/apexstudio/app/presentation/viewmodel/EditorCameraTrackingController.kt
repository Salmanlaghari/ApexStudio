package com.apexstudio.app.presentation.viewmodel

import androidx.lifecycle.viewModelScope
import com.apexstudio.app.ai.AiCancellationToken
import com.apexstudio.app.ai.cameratracking.CameraTrackAnalysisStatus
import com.apexstudio.app.ai.cameratracking.LocalCameraTrackAnalyzer
import com.apexstudio.app.data.export.ProjectCompositionTimeline
import com.apexstudio.app.domain.model.CameraSubjectCandidate
import com.apexstudio.app.domain.model.CameraTrackingMath
import com.apexstudio.app.domain.model.CameraTrackingSettings
import com.apexstudio.app.domain.model.ClipTimeMapping
import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.domain.model.FaceEffectStyle
import com.apexstudio.app.domain.model.MediaClip
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Camera Tracking targets main-track VIDEO clips (preview == export GL stage). */
fun MediaClip.isCameraTrackingTarget(): Boolean = type == ClipType.VIDEO && trackIndex == 0

/**
 * Open the Camera Tracking / Face Effect sheet. Automatically selects the first main-track video
 * clip if none is selected, then scans the playhead frame for multiple people (faces, side
 * profiles, and upper bodies) so the user can pick any person — even at the edge of frame.
 */
fun EditorViewModel.openCameraTrackingPanelTopLevel() {
    val state = _state.value
    val selected = state.project?.clips?.firstOrNull { it.id == state.selectedClipId }
    if (selected?.isCameraTrackingTarget() != true) {
        state.project?.clips?.firstOrNull { it.isCameraTrackingTarget() }?.let { selectClip(it.id) }
    }
    _state.update {
        it.copy(
            cameraTrackingPanelOpen = true,
            cameraTrackingManualAdjustMode = false,
            cameraTrackingMessage = "",
        )
    }
    detectCameraTrackingSubjectsAtPlayhead()
}

fun EditorViewModel.closeCameraTrackingPanel() {
    cancelCameraTrackingAnalysis()
    _state.update {
        it.copy(
            cameraTrackingPanelOpen = false,
            cameraTrackingManualAdjustMode = false,
        )
    }
}

fun EditorViewModel.cancelCameraTrackingAnalysis() {
    cameraTrackingToken?.cancel()
    cameraTrackingToken = null
    cameraTrackingJob?.cancel()
    cameraTrackingJob = null
    _state.update {
        if (it.cameraTrackingAnalyzing) {
            it.copy(
                cameraTrackingAnalyzing = false,
                cameraTrackingProgress = 0f,
                cameraTrackingMessage = "Tracking cancelled.",
            )
        } else it
    }
}

internal fun EditorViewModel.cameraTrackingClipLocalMs(clip: MediaClip): Long =
    ClipTimeMapping.outputAtProjectTime(
        _state.value.project?.clips.orEmpty(), clip, livePlayheadMs()
    ).coerceAtLeast(0L)

private fun EditorViewModel.updateCameraTracking(
    clipId: String,
    persist: Boolean = true,
    transform: (CameraTrackingSettings) -> CameraTrackingSettings,
) {
    updateClip(clipId, persist = persist) { clip ->
        if (!clip.isCameraTrackingTarget()) clip
        else clip.copy(cameraTracking = transform(clip.cameraTracking.sanitized()).sanitized())
    }
}

private fun EditorViewModel.resolveEntryForClip(clipId: String): ProjectCompositionTimeline.Entry? {
    val clips = _state.value.project?.clips.orEmpty()
    val plan = ProjectCompositionTimeline.build(clips)
    return plan.entries.firstOrNull { it.clip.id == clipId }
}

/** Scans the playhead frame for all visible people (frontal face, side profile, or body). */
fun EditorViewModel.detectCameraTrackingSubjectsAtPlayhead() {
    val appContext = context?.applicationContext ?: return
    val clip = _state.value.project?.clips
        ?.firstOrNull { it.id == _state.value.selectedClipId }
        ?.takeIf { it.isCameraTrackingTarget() } ?: return
    val entry = resolveEntryForClip(clip.id) ?: return
    val localMs = cameraTrackingClipLocalMs(clip)

    viewModelScope.launch {
        val candidates = runCatching {
            LocalCameraTrackAnalyzer().detectSubjectsAtPlayhead(appContext, entry, localMs)
        }.getOrDefault(emptyList())
        _state.update { s ->
            val defaultId = s.cameraTrackingSelectedCandidateId
                ?.takeIf { id -> candidates.any { it.subjectId == id } }
                ?: CameraTrackingMath.pickDefaultCandidate(candidates)?.subjectId
            s.copy(
                cameraTrackingCandidates = candidates,
                cameraTrackingSelectedCandidateId = defaultId,
            )
        }
    }
}

/**
 * One-click Camera Tracking: detects & tracks either the user-selected person (including side
 * profiles or edge-of-frame subjects) or the best prominent subject across the full clip.
 */
fun EditorViewModel.startOneClickCameraTracking(overrideCandidate: CameraSubjectCandidate? = null) {
    val appContext = context?.applicationContext
    if (appContext == null) {
        _state.update { it.copy(cameraTrackingMessage = "Editor context unavailable.") }
        return
    }
    val clip = _state.value.project?.clips
        ?.firstOrNull { it.id == _state.value.selectedClipId }
        ?.takeIf { it.isCameraTrackingTarget() }
    if (clip == null) {
        _state.update { it.copy(cameraTrackingMessage = "Select a main-track video clip first.") }
        return
    }
    val entry = resolveEntryForClip(clip.id)
    if (entry == null) {
        _state.update { it.copy(cameraTrackingMessage = "Could not map clip timeline range.") }
        return
    }

    cancelCameraTrackingAnalysis()
    val seedCandidate = overrideCandidate ?: _state.value.cameraTrackingCandidates.firstOrNull {
        it.subjectId == _state.value.cameraTrackingSelectedCandidateId
    }
    val seedMs = seedCandidate?.frameTimeMs ?: cameraTrackingClipLocalMs(clip)
    val smoothing = clip.cameraTracking.smoothing

    val token = AiCancellationToken()
    cameraTrackingToken = token
    _state.update {
        it.copy(
            cameraTrackingAnalyzing = true,
            cameraTrackingProgress = 0f,
            cameraTrackingMessage = "Detecting & tracking subject…",
            cameraTrackingSelectedCandidateId = seedCandidate?.subjectId ?: it.cameraTrackingSelectedCandidateId,
        )
    }

    cameraTrackingJob = viewModelScope.launch {
        val result = LocalCameraTrackAnalyzer().analyzeClip(
            context = appContext,
            entry = entry,
            seedOutputMs = seedMs,
            seedCandidate = seedCandidate,
            smoothing = smoothing,
            cancellation = token,
            onProgress = { progress ->
                if (cameraTrackingToken === token) {
                    _state.update { it.copy(cameraTrackingProgress = progress) }
                }
            },
        )
        if (cameraTrackingToken !== token) return@launch
        cameraTrackingToken = null
        cameraTrackingJob = null

        when (result.status) {
            CameraTrackAnalysisStatus.SUCCESS -> {
                pushUndo()
                updateCameraTracking(clip.id, persist = true) { current ->
                    current.copy(
                        enabled = true,
                        selectedSubjectId = result.selectedSubjectId,
                        keyframes = result.keyframes,
                        subjectFound = true,
                        usedPoseFallback = result.usedPoseFallback,
                        usedTemplateFallback = result.usedTemplateFallback,
                        sourceWidth = result.sourceWidth,
                        sourceHeight = result.sourceHeight,
                        primarySource = result.primarySource,
                    )
                }
                _state.update {
                    it.copy(
                        cameraTrackingAnalyzing = false,
                        cameraTrackingProgress = 1f,
                        cameraTrackingMessage = result.message,
                        cameraTrackingCandidates = if (result.candidatesAtSeed.isNotEmpty()) {
                            result.candidatesAtSeed
                        } else it.cameraTrackingCandidates,
                        cameraTrackingSelectedCandidateId = result.selectedSubjectId,
                    )
                }
            }
            CameraTrackAnalysisStatus.NO_SUBJECT_FOUND -> {
                _state.update {
                    it.copy(
                        cameraTrackingAnalyzing = false,
                        cameraTrackingProgress = 0f,
                        cameraTrackingMessage = result.message,
                    )
                }
            }
            CameraTrackAnalysisStatus.CANCELLED -> {
                _state.update {
                    it.copy(
                        cameraTrackingAnalyzing = false,
                        cameraTrackingProgress = 0f,
                        cameraTrackingMessage = "Tracking cancelled.",
                    )
                }
            }
            CameraTrackAnalysisStatus.FAILED -> {
                _state.update {
                    it.copy(
                        cameraTrackingAnalyzing = false,
                        cameraTrackingProgress = 0f,
                        cameraTrackingMessage = result.message,
                    )
                }
            }
        }
    }
}

fun EditorViewModel.selectCameraTrackingSubject(candidate: CameraSubjectCandidate) {
    _state.update {
        it.copy(
            cameraTrackingSelectedCandidateId = candidate.subjectId,
            cameraTrackingMessage = "Selected ${candidate.label}",
        )
    }
    startOneClickCameraTracking(overrideCandidate = candidate)
}

fun EditorViewModel.setCameraTrackingEnabled(clipId: String, enabled: Boolean) {
    pushUndo()
    updateCameraTracking(clipId, persist = true) { it.copy(enabled = enabled) }
}

fun EditorViewModel.setCameraTrackingSmoothing(clipId: String, smoothing: Float, persist: Boolean = true) {
    val clamped = smoothing.coerceIn(0f, 1f)
    updateCameraTracking(clipId, persist = persist) { current ->
        val resmoothed = if (current.keyframes.isNotEmpty()) {
            CameraTrackingMath.mergeAndSmooth(current.keyframes, emptyList(), clamped)
        } else current.keyframes
        current.copy(smoothing = clamped, keyframes = resmoothed)
    }
}

fun EditorViewModel.setCameraTrackingZoom(clipId: String, zoomAmount: Float, persist: Boolean = true) {
    updateCameraTracking(clipId, persist = persist) { it.copy(zoomAmount = zoomAmount.coerceIn(0f, 1f)) }
}

fun EditorViewModel.setCameraTrackingEffectStyle(clipId: String, style: FaceEffectStyle) {
    pushUndo()
    updateCameraTracking(clipId, persist = true) {
        it.copy(effectStyle = style, enabled = if (it.hasTrackData) true else it.enabled)
    }
}

fun EditorViewModel.setCameraTrackingEffectIntensity(clipId: String, intensity: Float, persist: Boolean = true) {
    updateCameraTracking(clipId, persist = persist) {
        it.copy(effectIntensity = intensity.coerceIn(0f, 1f))
    }
}

fun EditorViewModel.toggleCameraTrackingManualAdjust() {
    _state.update { it.copy(cameraTrackingManualAdjustMode = !it.cameraTrackingManualAdjustMode) }
}

/**
 * Adds or updates a manual correction keyframe at the current playhead. Keeps the user's
 * manual position authoritative even if smoothing changes or the subject turns completely away.
 */
fun EditorViewModel.setCameraTrackingManualKeyframeAtPlayhead(
    clipId: String,
    centerX: Float,
    centerY: Float,
) {
    val clip = _state.value.project?.clips?.firstOrNull { it.id == clipId } ?: return
    if (!clip.isCameraTrackingTarget()) return
    val localMs = cameraTrackingClipLocalMs(clip)
    val eval = CameraTrackingMath.interpolateAt(clip.cameraTracking, localMs)
    pushUndo()
    updateCameraTracking(clipId, persist = true) { current ->
        val updatedManual = CameraTrackingMath.upsertManualKeyframe(
            existing = current.manualKeyframes,
            clipLocalMs = localMs,
            centerX = centerX.coerceIn(0f, 1f),
            centerY = centerY.coerceIn(0f, 1f),
            width = eval.subjectWidth.coerceIn(0.10f, 0.70f),
            height = eval.subjectHeight.coerceIn(0.12f, 0.75f),
            subjectId = current.selectedSubjectId.coerceAtLeast(1),
        )
        current.copy(
            enabled = true,
            subjectFound = true,
            manualKeyframes = updatedManual,
        )
    }
    _state.update {
        it.copy(cameraTrackingMessage = "Manual keyframe saved at ${localMs / 1000f}s")
    }
}

fun EditorViewModel.resetCameraTracking(clipId: String) {
    cancelCameraTrackingAnalysis()
    pushUndo()
    updateCameraTracking(clipId, persist = true) { CameraTrackingSettings() }
    _state.update {
        it.copy(
            cameraTrackingManualAdjustMode = false,
            cameraTrackingMessage = "Camera tracking reset.",
        )
    }
}
