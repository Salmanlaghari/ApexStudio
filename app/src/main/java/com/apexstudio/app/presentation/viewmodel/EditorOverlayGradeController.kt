package com.apexstudio.app.presentation.viewmodel

import com.apexstudio.app.data.filter.HdrSmoothScan
import com.apexstudio.app.domain.model.MaskKeyframe
import com.apexstudio.app.domain.model.MaskShape
import com.apexstudio.app.domain.model.OverlayBlend
import com.apexstudio.app.domain.model.VideoMask
import kotlinx.coroutines.flow.update

/**
 * Before/After scan mask: a horizontal (LINEAR) wipe that sweeps
 * left-to-right over the clip. Mirrors the TemplateEngine mask
 * semantics — preview and export sample the same
 * [VideoMask.maskKeyframes], so the graded "after" layer is revealed
 * by the moving feathered edge exactly as seen on screen.
 *
 * Sweep duration is the clip duration capped at 3000ms, with a
 * 500ms floor so very short clips still show a readable scan.
 */
fun buildBeforeAfterScanMask(durationMs: Long): VideoMask {
    val sweepMs = durationMs.coerceIn(500L, 3000L)
    return VideoMask(
        shape = MaskShape.LINEAR,
        centerX = 0f,
        centerY = 0.5f,
        sizeX = 1f,
        sizeY = 1f,
        feather = 0.25f,
        invert = false,
        opacity = 1f,
        enabled = true,
        presetId = "before_after_scan",
        maskKeyframes = listOf(
            MaskKeyframe(
                id = "before-after-scan-0",
                timeMs = 0L,
                centerX = 0f,
                centerY = 0.5f,
                sizeX = 1f,
                sizeY = 1f,
                feather = 0.25f,
                invert = false,
                opacity = 1f,
                rotationDeg = 0f
            ),
            MaskKeyframe(
                id = "before-after-scan-1",
                timeMs = sweepMs,
                centerX = 1f,
                centerY = 0.5f,
                sizeX = 0.6f,
                sizeY = 1f,
                feather = 0f,
                invert = false,
                opacity = 1f,
                rotationDeg = 0f
            )
        )
    )
}

/**
 * One-tap HDR grade overlay: applies the HDR Smooth Scan profile to
 * the overlay clip and blends it over the video below with the
 * OVERLAY blend at 85% strength / 60% opacity. Preview and export
 * both consume the existing gpuFilterConfig + overlayBlend +
 * overlayBlendStrength + pipOpacity paths, so no new render path
 * is introduced.
 */
fun EditorViewModel.applyHdrSmoothGradeOverlay(clipId: String) {
    val project = _state.value.project ?: return
    val clip = project.clips.firstOrNull { it.id == clipId } ?: return
    pushUndo()
    updateClip(clipId) { current ->
        current.copy(
            gpuFilterConfig = HdrSmoothScan.PROFILE.config,
            overlayBlend = OverlayBlend.OVERLAY,
            overlayBlendStrength = 0.85f,
            pipOpacity = 0.6f,
            name = if (current.name.contains(" · HDR overlay")) {
                current.name
            } else {
                current.name + " · HDR overlay"
            }
        )
    }
    _state.update { it.copy(selectedClipId = clipId) }
    persistProject()
}

/**
 * Before/After scan: the same HDR grade, but revealed by the
 * animated LINEAR scan mask in NORMAL blend at full opacity, so
 * the viewer sees the original on one side of the wipe and the
 * graded result on the other.
 */
fun EditorViewModel.applyBeforeAfterScanOverlay(clipId: String) {
    val project = _state.value.project ?: return
    val clip = project.clips.firstOrNull { it.id == clipId } ?: return
    val mask = buildBeforeAfterScanMask(clip.effectiveDurationMs())
    pushUndo()
    updateClip(clipId) { current ->
        current.copy(
            gpuFilterConfig = HdrSmoothScan.PROFILE.config,
            overlayBlend = OverlayBlend.NORMAL,
            pipOpacity = 1f,
            mask = mask,
            name = if (current.name.contains(" · Before/After scan")) {
                current.name
            } else {
                current.name + " · Before/After scan"
            }
        )
    }
    _state.update { it.copy(selectedClipId = clipId) }
    persistProject()
}
