package com.apexstudio.app.presentation.viewmodel

import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.data.filter.OneTapLooks
import com.apexstudio.app.presentation.state.EditorState

/**
 * The basic sequence route must not silently discard editor-wide visuals.
 * Per-source capability checks live beside the composition engine.
 */
/**
 * Selected-clip export renders one source clip, so it cannot represent
 * adjustment layers (they grade the composite). Block it — never silently
 * drop a layer and ship a mismatched export. Whole-project export renders
 * layers via the segment split (PR-B) and is gated separately by
 * `adjustmentLayerExportUnsupportedReason`.
 */
internal fun activeAdjustmentLayerExportBlockReason(
    project: com.apexstudio.app.domain.model.Project
): String? {
    if (!com.apexstudio.app.domain.color.AdjustmentStackResolver.hasActiveLayers(project)) return null
    return "This project has colour layers, which exporting one clip can't include. " +
        "Export the whole project to include them."
}

internal fun projectVisualScopeUnsupportedReason(state: EditorState): String? {
    val project = state.project ?: return "No project is open."
    if (0 in state.hiddenVideoLayers) return "The main timeline is hidden. Show it first, then export the whole project."
    val unsupportedAudioClip = project.clips.firstOrNull { it.type == ClipType.AUDIO || it.type == ClipType.SFX }
    if (unsupportedAudioClip != null) {
        val kind = if (unsupportedAudioClip.type == ClipType.SFX) "sound-effect" else "audio"
        return "Exporting the whole project can't include the old $kind clip '${unsupportedAudioClip.name}' yet. Remove it, or add the sound again as a music or voice track."
    }
    if (state.activeArFilterId != null) {
        return "Exporting the whole project can't include the AR filter yet. Export the selected clip instead to keep it."
    }
    val gpuFilterSupported = state.activeGpuFilterConfig.isDefault ||
        (OneTapLooks.isValidRenderConfig(state.activeGpuFilterConfig) &&
            project.clips.any { it.gpuFilterConfig == state.activeGpuFilterConfig })
    if (!state.cropRect.isFullFrame() || !gpuFilterSupported) {
        return "Exporting the whole project can't include this filter or crop yet. Export the selected clip instead to keep them."
    }
    if (project.clips.any {
            it.type == ClipType.OVERLAY && it.trackIndex !in state.hiddenVideoLayers
        }) {
        return "Exporting the whole project can't include overlay videos yet, so export stopped instead of leaving them out. " +
            "Hide or remove the overlays in the editor, then export again."
    }
    if (project.clips.any {
            (it.type == ClipType.VIDEO || it.type == ClipType.IMAGE) &&
                it.trackIndex != 0 && it.trackIndex !in state.hiddenVideoLayers
        }) {
        return "Exporting the whole project only includes the main timeline. Videos or photos on other rows would be left out, so export stopped. Hide or remove them first."
    }
    return null
}
