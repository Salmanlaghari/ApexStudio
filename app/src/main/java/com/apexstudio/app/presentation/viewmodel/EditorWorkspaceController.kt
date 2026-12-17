package com.apexstudio.app.presentation.viewmodel

import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.domain.model.VideoMask
import com.apexstudio.app.domain.model.WorkspaceEffect
import com.apexstudio.app.domain.model.WorkspaceEffectPresets
import com.apexstudio.app.domain.model.hasValidParameters

/** Drafts are render-only. This is the only workspace visual-effect commit boundary. */
fun EditorViewModel.applyWorkspaceEffects(
    projectId: String,
    expectedClip: MediaClip,
    effects: List<WorkspaceEffect>,
): Boolean = synchronized(this) {
    val snapshot = state.value
    val project = snapshot.project ?: return@synchronized false
    val current = project.clips.firstOrNull { it.id == expectedClip.id } ?: return@synchronized false
    if (project.id != projectId || snapshot.selectedClipId != expectedClip.id || current != expectedClip ||
        current.type != ClipType.VIDEO || current.trackIndex != 0 || current.uri.isBlank()) return@synchronized false
    // Switched-off rows render nowhere, so stale parameters on one must not
    // block saving the rest of the stack.
    if (effects.size > 16 || effects.any { it.enabled && !it.hasValidParameters(current.durationMs) }) return@synchronized false
    if (current.workspaceEffects == effects) return@synchronized true
    pushUndo()
    updateClip(current.id) { it.copy(workspaceEffects = effects.toList()) }
    true
}

/**
 * Node-graph commit boundary: the graph edits the same per-clip chain the
 * effect stack edits (workspaceEffects in list order, then the clip mask),
 * so Apply saves both together in one undo step. Preview drafts are
 * render-only until this runs. Guards mirror [applyWorkspaceEffects].
 */
fun EditorViewModel.applyNodeGraph(
    projectId: String,
    expectedClip: MediaClip,
    effects: List<WorkspaceEffect>,
    mask: VideoMask?,
): Boolean = synchronized(this) {
    val snapshot = state.value
    val project = snapshot.project ?: return@synchronized false
    val current = project.clips.firstOrNull { it.id == expectedClip.id } ?: return@synchronized false
    if (project.id != projectId || snapshot.selectedClipId != expectedClip.id || current != expectedClip ||
        current.type != ClipType.VIDEO || current.trackIndex != 0 || current.uri.isBlank()) return@synchronized false
    if (effects.size > 16 || effects.any { it.enabled && !it.hasValidParameters(current.durationMs) }) {
        return@synchronized false
    }
    if (mask != null && !mask.hasFiniteGeometry()) return@synchronized false
    if (current.workspaceEffects == effects && current.mask == mask) return@synchronized true
    pushUndo()
    updateClip(current.id) { it.copy(workspaceEffects = effects.toList(), mask = mask) }
    true
}

/** A mask with NaN geometry would poison preview and export alike; refuse it. */
private fun VideoMask.hasFiniteGeometry(): Boolean =
    centerX.isFinite() && centerY.isFinite() && sizeX.isFinite() && sizeY.isFinite() &&
        feather.isFinite() && opacity.isFinite() && rotationDeg.isFinite()
