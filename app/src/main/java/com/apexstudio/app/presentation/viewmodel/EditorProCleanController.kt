package com.apexstudio.app.presentation.viewmodel

import com.apexstudio.app.data.template.ProCleanRecipes
import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.domain.model.MediaClip

/* ================= Pro Clean colour-combo pack (10 Dec 2026) ================= */

/**
 * Apply a [ProCleanRecipes] combo to the captured clip in one tap:
 * the colour-combo matrix becomes the clip's `projectVideoEffectId`
 * and the detail layer (shadow lift, highlight pull-down, vibrance,
 * clarity, real unsharp sharpness) merges into its `gpuFilterConfig`,
 * preserving any filter preset/beauty already on the clip. Both ride
 * the shared preview/export paths (main clips directly, overlay clips
 * via OverlayGrade's matrix — overlays therefore get the colour combo
 * but not the detail layer, on preview and export alike). Applying
 * also enables the export sheet's "HD Video" option so a main-track
 * export applies the ESPCN x3 upscale inside its envelope; the
 * returned string states all of this honestly.
 *
 * The target is the exact clip captured when the panel opened (same
 * frozen-target discipline as Clean HD): a stale capture never edits
 * a different clip. Re-applying the same variant is a no-op (no undo
 * entry); switching variants is one undo step.
 */
fun EditorViewModel.applyProCleanRecipe(
    projectId: String,
    expectedClip: MediaClip,
    recipeId: String,
): String? {
    val recipe = ProCleanRecipes.byId(recipeId) ?: return "Unknown look"
    val snapshot = state.value
    val project = snapshot.project ?: return "Open a project first"
    if (project.id != projectId) return "Project changed — reopen the panel"
    val current = project.clips.firstOrNull { it.id == expectedClip.id }
        ?: return "That clip is no longer in the project"
    if (current.type != ClipType.VIDEO && current.type != ClipType.OVERLAY) {
        return "Pro Clean applies to video clips"
    }
    val alreadyApplied = current.projectVideoEffectId == recipe.effectId &&
        ProCleanRecipes.detailMatches(current.gpuFilterConfig, recipe)
    if (!alreadyApplied) {
        pushUndo()
        updateClip(current.id) {
            it.copy(
                projectVideoEffectId = recipe.effectId,
                gpuFilterConfig = ProCleanRecipes.applyDetail(it.gpuFilterConfig, recipe),
            )
        }
    }
    val appliedNow = state.value.project?.clips?.firstOrNull { it.id == current.id }
        ?.projectVideoEffectId == recipe.effectId
    if (!appliedNow) return "Look apply nahi hua — clip dobara select karke try karo."
    return if (current.type == ClipType.VIDEO && current.trackIndex == 0) {
        updateExport { it.copy(hdVideoEnabled = true) }
        "Applied ${recipe.label}. Export has HD Video on — low-res sources are " +
            "upscaled, larger ones get the grade. Undo removes it."
    } else {
        "Applied ${recipe.label}. Overlay clips get the colour combo in preview " +
            "and export; the detail layer and HD upscale are main-track only."
    }
}

/**
 * Remove a Pro Clean combo from the captured clip: clears the colour
 * matrix and resets exactly the detail fields the pack writes. A
 * non-Pro-Clean effect (e.g. Clean HD) is left untouched.
 */
fun EditorViewModel.clearProCleanRecipe(projectId: String, expectedClip: MediaClip): String? {
    val snapshot = state.value
    val project = snapshot.project ?: return "Open a project first"
    if (project.id != projectId) return "Project changed — reopen the panel"
    val current = project.clips.firstOrNull { it.id == expectedClip.id }
        ?: return "That clip is no longer in the project"
    if (!ProCleanRecipes.isProCleanEffect(current.projectVideoEffectId)) {
        return "No Pro Clean look on this clip"
    }
    pushUndo()
    updateClip(current.id) {
        it.copy(
            projectVideoEffectId = null,
            gpuFilterConfig = ProCleanRecipes.clearDetail(it.gpuFilterConfig),
        )
    }
    return "Pro Clean removed."
}
