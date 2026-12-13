package com.apexstudio.app.presentation.viewmodel

import com.apexstudio.app.data.template.CleanHdRecipes
import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.domain.model.MediaClip

/* ================= Clean HD one-tap looks (10 Dec 2026) ================= */

/**
 * Apply a [CleanHdRecipes] look to the captured clip: the recipe's
 * matrix becomes the clip's `projectVideoEffectId`, which the shared
 * preview/export colour paths render (main clips directly, overlay
 * clips via OverlayGrade). Applying also enables the export sheet's
 * "HD Video" option so the export applies the ESPCN x3 upscale when
 * the source is inside its envelope; the returned string says so
 * honestly, including that overlays and out-of-envelope sources get
 * the colour look only.
 *
 * The target is the exact clip captured when the panel opened (same
 * frozen-target discipline as the other video preset actions): a
 * stale capture never edits a different clip.
 */
fun EditorViewModel.applyCleanHdRecipe(
    projectId: String,
    expectedClip: MediaClip,
    recipeId: String,
): String? {
    val recipe = CleanHdRecipes.byId(recipeId) ?: return "Unknown look"
    val snapshot = state.value
    val project = snapshot.project ?: return "Open a project first"
    if (project.id != projectId) return "Project changed — reopen the panel"
    val current = project.clips.firstOrNull { it.id == expectedClip.id }
        ?: return "That clip is no longer in the project"
    if (current.type != ClipType.VIDEO && current.type != ClipType.OVERLAY) {
        return "Clean HD applies to video clips"
    }
    if (current.projectVideoEffectId != recipe.effectId) {
        pushUndo()
        updateClip(current.id) { it.copy(projectVideoEffectId = recipe.effectId) }
    }
    val appliedNow = state.value.project?.clips?.firstOrNull { it.id == current.id }
        ?.projectVideoEffectId == recipe.effectId
    if (!appliedNow) return "Look apply nahi hua — clip dobara select karke try karo."
    return if (recipe.hdUpscale && current.type == ClipType.VIDEO && current.trackIndex == 0) {
        updateExport { it.copy(hdVideoEnabled = true) }
        "Applied. Export has HD Video on — low-res sources are upscaled, larger ones get the colour look."
    } else {
        "Applied. The colour look is on this clip; HD upscale applies to main-track exports."
    }
}

/** Remove any project video effect (incl. Clean HD) from the captured clip. */
fun EditorViewModel.clearProjectVideoEffect(projectId: String, expectedClip: MediaClip): String? {
    val snapshot = state.value
    val project = snapshot.project ?: return "Open a project first"
    if (project.id != projectId) return "Project changed — reopen the panel"
    val current = project.clips.firstOrNull { it.id == expectedClip.id }
        ?: return "That clip is no longer in the project"
    if (current.projectVideoEffectId != null) {
        pushUndo()
        updateClip(current.id) { it.copy(projectVideoEffectId = null) }
    }
    return null
}
