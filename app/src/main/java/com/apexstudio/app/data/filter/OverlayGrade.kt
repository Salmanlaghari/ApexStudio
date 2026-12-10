package com.apexstudio.app.data.filter

import com.apexstudio.app.data.export.toProjectExportAdjustments
import com.apexstudio.app.data.template.ProjectVideoPresets
import com.apexstudio.app.domain.model.MediaClip

/**
 * The per-clip grade of an OVERLAY (PiP) clip, resolved identically for
 * preview and export.
 *
 * Before this existed, an overlay's `gpuFilterConfig` (LUT filter +
 * adjustments) and `projectVideoEffectId` were written by the editing
 * panels but read by NOTHING on the overlay paths — the preview read
 * only the main clip's config and the export's PiP snapshot dropped
 * the fields entirely, so filters/effects on overlays were silent
 * no-ops (Prince's device-test report, 10 Dec 2026).
 *
 * Both overlay paths now consume exactly these three values:
 *  - [lutPresetId] + [lutIntensity]: the LUT filter, cross-faded by
 *    the config's intensity (the value the filter panel's slider
 *    persists per clip). The main path additionally multiplies by a
 *    global state slider and can keyframe the intensity; overlays
 *    have neither, so both overlay paths use the config value.
 *  - [combinedMatrix]: ONE 4x5 matrix folding the clip's
 *    project-video-effect (e.g. a Clean HD recipe) and its adjustment
 *    matrix, in the main path's order (effect first, adjustments
 *    second — matching the preview's effect list order). Only the
 *    matrix-expressible subset of adjustments is included, because
 *    the matrix comes from [FilterColorMatrix.getCombinedMatrix];
 *    non-matrix adjustments (vignette, grain, lightness lift, …)
 *    remain main-track-only — but they are excluded on BOTH overlay
 *    paths, so preview and export cannot diverge.
 */
object OverlayGrade {

    fun lutPresetId(clip: MediaClip): String? = clip.gpuFilterConfig.filterPresetId

    fun lutIntensity(clip: MediaClip): Float =
        clip.gpuFilterConfig.filterIntensity.coerceIn(0f, 1f)

    fun hasGrade(clip: MediaClip): Boolean =
        clip.projectVideoEffectId != null || !clip.gpuFilterConfig.isDefault

    /** Combined 4x5 matrix (row-major), or null when the clip is ungraded. */
    fun combinedMatrix(clip: MediaClip): FloatArray? {
        if (!hasGrade(clip)) return null
        val effectMatrix = clip.projectVideoEffectId
            ?.let { ProjectVideoPresets.effect(it)?.colorMatrix()?.array }
        val adjustmentsMatrix = FilterColorMatrix.getCombinedMatrix(
            filterId = null,
            intensity = 0f,
            adjustments = clip.gpuFilterConfig.toProjectExportAdjustments()
        )
        return when {
            effectMatrix != null -> FilterColorMatrix.compose(effectMatrix, adjustmentsMatrix)
            else -> adjustmentsMatrix
        }
    }
}
