package com.apexstudio.app.presentation.viewmodel

import com.apexstudio.app.domain.model.ColorMatchProfile
import com.apexstudio.app.domain.model.GpuFilterConfig
import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.domain.model.VideoAdjustments
import com.apexstudio.app.presentation.state.EditorState
import kotlinx.coroutines.flow.update

/**
 * Colour Match write path.
 *
 * A match is stored as a normal, non-destructive clip grade
 * ([GpuFilterConfig.colorMatch]) so it survives project save/reopen and
 * is rendered by the same AdjustmentsGlEffect chain in preview and
 * export. The user can also apply it to the whole timeline, where it
 * lives in the project-wide [VideoAdjustments].
 */

/** The clip this panel grades: the selected video/photo clip, else the first main-track visual clip. */
fun EditorState.colorMatchTargetClip(): MediaClip? {
    val visual = setOf(
        com.apexstudio.app.domain.model.ClipType.VIDEO,
        com.apexstudio.app.domain.model.ClipType.IMAGE
    )
    return project?.clips?.firstOrNull { it.id == selectedClipId && it.type in visual }
        ?: project?.clips?.firstOrNull { it.trackIndex == 0 && it.type in visual }
        ?: project?.clips?.firstOrNull {
            it.id == selectedClipId && it.type == com.apexstudio.app.domain.model.ClipType.VIDEO
        }
        ?: project?.clips?.firstOrNull { it.id == selectedClipId }
}

private fun EditorViewModel.writeClipColorMatch(
    clipId: String,
    transform: (GpuFilterConfig) -> GpuFilterConfig,
    persist: Boolean
) {
    updateClip(clipId, persist = false) { clip ->
        clip.copy(gpuFilterConfig = transform(clip.gpuFilterConfig))
    }
    // The open colour panel previews activeGpuFilterConfig, so keep it
    // in sync with the clip we just wrote (live preview, no reopen).
    _state.update { s ->
        val config = s.project?.clips?.firstOrNull { it.id == clipId }?.gpuFilterConfig
        if (config == null) s else s.copy(activeGpuFilterConfig = config)
    }
    if (persist) persistProject(refreshLegacyClipFields = true)
}

/** Apply a built profile to the selected clip as one undoable transaction. */
fun EditorViewModel.applyColorMatchToSelectedClip(
    profile: ColorMatchProfile,
    intensity: Float
): Boolean {
    val target = _state.value.colorMatchTargetClip() ?: return false
    pushUndo()
    val safe = profile.sanitized()
    val strength = if (intensity.isFinite()) intensity.coerceIn(0f, 1f) else 1f
    writeClipColorMatch(target.id, { config ->
        config.copy(colorMatch = safe, colorMatchIntensity = strength)
    }, persist = true)
    return true
}

/** Apply a built profile to every clip through the project-wide grade. */
fun EditorViewModel.applyColorMatchToTimeline(
    profile: ColorMatchProfile,
    intensity: Float
): Boolean {
    if (_state.value.project == null) return false
    pushUndo()
    val safe = profile.sanitized()
    val strength = if (intensity.isFinite()) intensity.coerceIn(0f, 1f) else 1f
    _state.update { state ->
        val project = state.project ?: return@update state
        val updated = state.adjustments.copy(colorMatch = safe, colorMatchIntensity = strength)
        state.copy(adjustments = updated, project = project.copy(videoAdjustments = updated))
    }
    persistProject(refreshLegacyClipFields = true)
    return true
}

/** Live intensity change on the selected clip (no disk write per drag tick). */
fun EditorViewModel.setColorMatchIntensityOnClip(intensity: Float, persist: Boolean = false) {
    val target = _state.value.colorMatchTargetClip() ?: return
    val strength = if (intensity.isFinite()) intensity.coerceIn(0f, 1f) else 0f
    writeClipColorMatch(target.id, { config ->
        if (config.colorMatch == null) config else config.copy(colorMatchIntensity = strength)
    }, persist = persist)
}

/** Live intensity change for the project-wide match. */
fun EditorViewModel.setColorMatchIntensityTimeline(intensity: Float, persist: Boolean = false) {
    val strength = if (intensity.isFinite()) intensity.coerceIn(0f, 1f) else 0f
    _state.update { state ->
        if (state.adjustments.colorMatch == null) return@update state
        val updated = state.adjustments.copy(colorMatchIntensity = strength)
        state.copy(adjustments = updated, project = state.project?.copy(videoAdjustments = updated))
    }
    if (persist) persistProject(refreshLegacyClipFields = true)
}

/** Remove the match from the selected clip (original colours return). */
fun EditorViewModel.removeColorMatchFromClip() {
    val target = _state.value.colorMatchTargetClip() ?: return
    if (target.gpuFilterConfig.colorMatch == null) return
    pushUndo()
    writeClipColorMatch(target.id, { config ->
        config.copy(colorMatch = null, colorMatchIntensity = 1f)
    }, persist = true)
}

/** Remove the project-wide match. */
fun EditorViewModel.removeColorMatchFromTimeline() {
    if (_state.value.adjustments.colorMatch == null) return
    pushUndo()
    _state.update { state ->
        val updated = state.adjustments.copy(colorMatch = null, colorMatchIntensity = 1f)
        state.copy(adjustments = updated, project = state.project?.copy(videoAdjustments = updated))
    }
    persistProject(refreshLegacyClipFields = true)
}

/** Persist the current live state once, after a slider drag ends. */
fun EditorViewModel.flushColorMatchEdit() {
    persistProject(refreshLegacyClipFields = true)
}

/** True when the panel should read the project-wide grade instead of one clip. */
internal fun EditorState.colourMatchIsTimelineWide(): Boolean =
    gradeTargetLayerId == null && adjustments.colorMatch != null &&
        colorMatchTargetClip()?.gpuFilterConfig?.colorMatch == null

/** Construction helper kept here so the composable stays small. */
internal fun colorMatchAdjustments(
    base: VideoAdjustments,
    profile: ColorMatchProfile?,
    intensity: Float
): VideoAdjustments = base.copy(colorMatch = profile, colorMatchIntensity = intensity)
