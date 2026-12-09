package com.apexstudio.app.presentation.viewmodel

import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.data.filter.OneTapLooks
import com.apexstudio.app.presentation.state.EditorState

/**
 * The basic sequence route must not silently discard editor-wide visuals.
 * Per-source capability checks live beside the composition engine.
 */
/**
 * Adjustment layers are not exportable yet: the export composition applies
 * grades per item, and time-gating a grade inside an item needs the
 * segment-split composition refactor. Fail closed — never silently drop a
 * layer and ship a mismatched export.
 */
internal fun activeAdjustmentLayerExportBlockReason(
    project: com.apexstudio.app.domain.model.Project
): String? {
    if (!com.apexstudio.app.domain.color.AdjustmentStackResolver.hasActiveLayers(project)) return null
    return "This project has adjustment layers, which aren't exportable yet. " +
        "Disable or delete the adjustment layers on the timeline to export; nothing was rendered without them."
}

/**
 * Background removal is preview-only (Workstream E, PR-A): the matte
 * exists only in the preview compositor, so an export would silently
 * restore the original background. Fail closed while any visible
 * main-track clip has the toggle on — PR-B lifts this when export
 * renders the matte.
 */
internal fun backgroundRemovalExportBlockReason(
    project: com.apexstudio.app.domain.model.Project,
    hiddenVideoLayers: Set<Int> = emptySet()
): String? {
    val clip = project.clips.firstOrNull {
        it.backgroundRemoval.enabled &&
            it.type == ClipType.VIDEO &&
            it.trackIndex == 0 &&
            it.trackIndex !in hiddenVideoLayers
    } ?: return null
    return "Background removal is preview-only and can't be exported yet. " +
        "Turn off Background Removal for '${clip.name}' to export; nothing was rendered with the background kept."
}

internal fun projectVisualScopeUnsupportedReason(state: EditorState): String? {
    val project = state.project ?: return "No project is open."
    activeAdjustmentLayerExportBlockReason(project)?.let { return it }
    backgroundRemovalExportBlockReason(project, state.hiddenVideoLayers)?.let { return it }
    if (0 in state.hiddenVideoLayers) return "The main video track is hidden. Show it before whole-project export."
    val unsupportedAudioClip = project.clips.firstOrNull { it.type == ClipType.AUDIO || it.type == ClipType.SFX }
    if (unsupportedAudioClip != null) {
        val kind = if (unsupportedAudioClip.type == ClipType.SFX) "sound-effect" else "audio"
        return "Whole-project export does not yet include legacy $kind clip '${unsupportedAudioClip.name}'. Use the supported project audio-track controls or remove that clip."
    }
    if (state.activeArFilterId != null) {
        return "Whole-project export does not yet render AR filters. Use selected-clip export to keep that edit."
    }
    val gpuFilterSupported = state.activeGpuFilterConfig.isDefault ||
        (OneTapLooks.isValidRenderConfig(state.activeGpuFilterConfig) &&
            project.clips.any { it.gpuFilterConfig == state.activeGpuFilterConfig })
    if (!state.cropRect.isFullFrame() || !gpuFilterSupported) {
        return "Whole-project export does not yet render GPU filters or crop. Use selected-clip export to keep those edits."
    }
    if (project.clips.any {
            it.type == ClipType.OVERLAY && it.trackIndex !in state.hiddenVideoLayers
        }) {
        return "Whole-project export cannot render visible PiP layers, so it is blocked; nothing is skipped. " +
            "To export the main track only, return to the editor and explicitly hide/remove PiP. " +
            "Selected source compares/exports one original source, not the PiP composition."
    }
    if (project.clips.any {
            (it.type == ClipType.VIDEO || it.type == ClipType.IMAGE) &&
                it.trackIndex != 0 && it.trackIndex !in state.hiddenVideoLayers
        }) {
        return "Whole-project export supports only the main video track. Visible video or photo clips on other tracks cannot be omitted."
    }
    return null
}
