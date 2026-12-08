package com.apexstudio.app.presentation.viewmodel

import com.apexstudio.app.data.color.hasValidRenderParameters
import com.apexstudio.app.domain.model.ColorStudioGrade
import com.apexstudio.app.presentation.state.EditorState
import kotlinx.coroutines.flow.MutableStateFlow

/** Bounds small synchronous UI work while tolerating short playhead/autosave/analysis update bursts. */
private const val MAX_PROJECT_COLOR_GRADE_COMMIT_ATTEMPTS = 8

internal sealed class ProjectColorGradeCommitResult {
    object InvalidGrade : ProjectColorGradeCommitResult()
    object NoActiveProject : ProjectColorGradeCommitResult()
    data class ProjectChanged(val expectedProjectId: String, val actualProjectId: String?) : ProjectColorGradeCommitResult()
    object ContentionExhausted : ProjectColorGradeCommitResult()
    data class Unchanged(val projectId: String) : ProjectColorGradeCommitResult()
    data class Applied(val projectId: String, val previousState: EditorState) : ProjectColorGradeCommitResult()

    val failureMessage: String?
        get() = when (this) {
            InvalidGrade -> "Color grade has unsupported values. Reset or adjust it, then try again."
            NoActiveProject -> "No project is open. Reopen the project and try again."
            is ProjectChanged -> "The project changed while Color was being applied. Reopen Color and try again."
            ContentionExhausted -> "The project kept changing while Color was being applied. Try again."
            is Unchanged, is Applied -> null
        }
}

/**
 * Merge only the project grade into the latest editor snapshot. Eight immediate CAS attempts keep
 * UI-thread work bounded and fail closed on sustained contention without scheduling a thread yield.
 */
internal fun commitProjectColorStudioGrade(
    state: MutableStateFlow<EditorState>,
    grade: ColorStudioGrade
): ProjectColorGradeCommitResult {
    if (!grade.hasValidRenderParameters()) return ProjectColorGradeCommitResult.InvalidGrade
    val targetProjectId = state.value.project?.id ?: return ProjectColorGradeCommitResult.NoActiveProject
    val persistedGrade = grade.takeUnless { it == ColorStudioGrade() }

    repeat(MAX_PROJECT_COLOR_GRADE_COMMIT_ATTEMPTS) {
        val before = state.value
        val project = before.project
            ?: return ProjectColorGradeCommitResult.NoActiveProject
        if (project.id != targetProjectId) {
            return ProjectColorGradeCommitResult.ProjectChanged(targetProjectId, project.id)
        }
        if (project.colorStudioGrade == persistedGrade) {
            return ProjectColorGradeCommitResult.Unchanged(targetProjectId)
        }

        val updated = before.copy(project = project.copy(colorStudioGrade = persistedGrade))
        if (state.compareAndSet(before, updated)) {
            return ProjectColorGradeCommitResult.Applied(targetProjectId, before)
        }
    }
    return ProjectColorGradeCommitResult.ContentionExhausted
}

/**
 * Commit a Color Studio draft to the targeted adjustment layer. Mirrors the
 * project-wide commit semantics (invalid grades fail closed, a default grade
 * persists as null) scoped to the layer's own grade slot.
 */
internal fun EditorViewModel.applyLayerColorStudioGrade(
    layerId: String,
    grade: ColorStudioGrade
): ProjectColorGradeCommitResult {
    if (!grade.hasValidRenderParameters()) return ProjectColorGradeCommitResult.InvalidGrade
    val before = _state.value
    val project = before.project ?: return ProjectColorGradeCommitResult.NoActiveProject
    val layer = project.adjustmentLayers.firstOrNull { it.id == layerId }
        ?: return ProjectColorGradeCommitResult.NoActiveProject
    val persistedGrade = grade.takeUnless { it == ColorStudioGrade() }
    if (layer.colorStudioGrade == persistedGrade) {
        return ProjectColorGradeCommitResult.Unchanged(project.id)
    }
    val updated = before.copy(
        project = project.copy(
            adjustmentLayers = project.adjustmentLayers.map { existing ->
                if (existing.id == layerId) existing.copy(colorStudioGrade = persistedGrade) else existing
            }
        )
    )
    if (!_state.compareAndSet(before, updated)) return ProjectColorGradeCommitResult.ContentionExhausted
    pushUndo(before)
    persistProject()
    return ProjectColorGradeCommitResult.Applied(project.id, before)
}

/** Commit a Color Studio draft as the project-wide grade used by preview and the normal final export. */
internal fun EditorViewModel.applyProjectColorStudioGrade(
    grade: ColorStudioGrade
): ProjectColorGradeCommitResult = synchronized(projectColorGradeCommitLock) {
    // Grade target: when an adjustment layer is targeted, the same screen
    // edits that layer's grade instead of the project-wide grade.
    _state.value.gradeTargetLayerId?.let { layerId ->
        return@synchronized applyLayerColorStudioGrade(layerId, grade)
    }
    when (val commit = commitProjectColorStudioGrade(_state, grade)) {
        is ProjectColorGradeCommitResult.Applied -> {
            pushUndo(commit.previousState)
            persistProject()
            // The successful CAS is the commit point. Later playhead, autosave, or project changes
            // must not turn a committed edit into a false failure after its undo snapshot was added.
            commit
        }
        else -> commit
    }
}
