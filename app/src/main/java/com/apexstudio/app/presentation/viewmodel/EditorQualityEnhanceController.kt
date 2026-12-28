package com.apexstudio.app.presentation.viewmodel

import com.apexstudio.app.data.magic.MagicEnhanceCatalog
import com.apexstudio.app.data.video.EnhanceOptions
import com.apexstudio.app.data.video.EnhanceRangeMode
import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.domain.model.VideoAdjustments
import com.apexstudio.app.domain.quality.QUALITY_HD_MAGIC_PRESET_ID
import com.apexstudio.app.domain.quality.QualityAdjustField
import com.apexstudio.app.domain.quality.QualityEnhanceMode
import com.apexstudio.app.domain.quality.QualityExportSelection
import com.apexstudio.app.domain.quality.qualityPortraitBeautySettings
import kotlinx.coroutines.flow.update

/**
 * Controller for the unified Koloro + Wink Quality Enhance bottom sheet.
 * Every action delegates to an existing real GPU/Media3 pipeline so preview
 * and export match pixel-for-pixel.
 */
fun EditorViewModel.openQualityEnhancePanel() {
    _state.update { it.copy(qualityEnhancePanelOpen = true) }
    if (_state.value.filterThumbnails.isEmpty()) {
        refreshFilterThumbnailsFromVideo(force = false)
    }
}

fun EditorViewModel.closeQualityEnhancePanel() {
    _state.update { s ->
        // Never leave a live split-compare line active after leaving the sheet.
        val cleanedAdj = if (s.adjustments.splitMode != 0) {
            s.adjustments.copy(splitMode = 0, splitPosition = 0.5f)
        } else {
            s.adjustments
        }
        val updatedProject = if (s.adjustments.splitMode != 0) {
            s.project?.copy(adjustments = cleanedAdj)
        } else {
            s.project
        }
        s.copy(
            qualityEnhancePanelOpen = false,
            adjustments = cleanedAdj,
            project = updatedProject
        )
    }
}

/**
 * Live Before/After split compare rendered directly inside `AdjustmentsGlEffect`
 * using `splitMode = 1` (vertical split line at [position]). Preview-only;
 * cleared when the Quality Enhance sheet closes so exports are never half-split.
 */
fun EditorViewModel.setQualitySplitCompare(enabled: Boolean, position: Float = 0.5f) {
    val safePos = position.coerceIn(0.05f, 0.95f)
    _state.update { s ->
        val next = s.adjustments.copy(
            splitMode = if (enabled) 1 else 0,
            splitPosition = safePos
        )
        val project = s.project?.copy(adjustments = next)
        s.copy(adjustments = next, project = project)
    }
}

/**
 * Applies a Wink-style Quality Enhancer card to real rendering pipelines.
 * Returns an honest status message if a clip requirement is missing.
 */
fun EditorViewModel.applyQualityEnhanceMode(
    mode: QualityEnhanceMode,
    upscaleFpsCap: Int = 30,
    upscale4k: Boolean = true
): String? {
    val s = _state.value
    val project = s.project ?: return "Open a project first."
    val selectedMainVideo = s.selectedClipId
        ?.let { id -> project.clips.firstOrNull { it.id == id } }
        ?.takeIf { it.type == ClipType.VIDEO && it.trackIndex == 0 }
        ?: project.clips.firstOrNull { it.type == ClipType.VIDEO && it.trackIndex == 0 }

    return when (mode) {
        QualityEnhanceMode.ORIGINAL -> {
            resetMagicConfig()
            selectedMainVideo?.let { resetBeauty(it.id) }
            "Original restored"
        }
        QualityEnhanceMode.HD -> {
            val preset = MagicEnhanceCatalog.byId(QUALITY_HD_MAGIC_PRESET_ID)
                ?: return "HD preset is unavailable."
            applyMagicPreset(preset)
            "HD enhance applied"
        }
        QualityEnhanceMode.ULTRA_HD -> {
            if (selectedMainVideo == null) {
                _videoUpscaleUi.value = VideoUpscaleUiState(
                    message = "Add or select a video clip on the main track first."
                )
                return "Add or select a video clip on the main track first."
            }
            if (s.selectedClipId != selectedMainVideo.id) {
                _state.update { it.copy(selectedClipId = selectedMainVideo.id) }
            }
            applyExistingVideoUpscale(
                projectId = project.id,
                expectedClip = selectedMainVideo,
                options = EnhanceOptions(
                    rangeMode = EnhanceRangeMode.TRIM,
                    fpsCap = if (upscaleFpsCap == 60) 60 else 30,
                    output4k = upscale4k
                )
            )
            null
        }
        QualityEnhanceMode.PORTRAIT -> {
            val target = selectedMainVideo
                ?: s.selectedClipId?.let { id -> project.clips.firstOrNull { it.id == id } }
                ?: return "Select a clip first for Portrait enhance."
            updateBeauty(target.id, qualityPortraitBeautySettings())
            "Portrait enhance applied"
        }
    }
}

fun EditorViewModel.resetQualityAdjustField(field: QualityAdjustField) {
    updateColourAdjustments { field.resetField(it) }
}

/** Applies a pre-computed [VideoAdjustments] snapshot (used by slider Cancel/✕). */
fun EditorViewModel.restoreQualityAdjustments(snapshot: VideoAdjustments) {
    updateColourAdjustments { snapshot }
}

/**
 * Applies the user's explicit resolution and/or fps choice to export settings
 * without forcing defaults when the user leaves an option unselected.
 */
fun EditorViewModel.applyQualityExportSelection(selection: QualityExportSelection) {
    if (!selection.isValid) return
    val res = selection.resolution
    val fps = selection.fps
    if (res == null && fps == null) return
    updateExport { current ->
        current.copy(
            resolution = res ?: current.resolution,
            frameRate = fps ?: current.frameRate
        )
    }
}
