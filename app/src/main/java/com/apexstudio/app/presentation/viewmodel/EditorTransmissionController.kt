package com.apexstudio.app.presentation.viewmodel

import android.util.Log
import com.apexstudio.app.data.export.ProjectTransitionTimeline
import com.apexstudio.app.data.gl.PackedTransitionGlEffect
import com.apexstudio.app.data.transition.TransitionApplyOptions
import com.apexstudio.app.data.transition.TransitionEngine
import com.apexstudio.app.data.transition.TransitionPresetLibrary
import com.apexstudio.app.data.template.TransmissionTemplate
import com.apexstudio.app.domain.model.*
import com.apexstudio.app.presentation.state.*
import kotlinx.coroutines.flow.update


// ---- Transmission templates ----

/**
 * Apply a transmission template to the current editor state.
 *
 * Sets:
 * - [EditorState.activeFilterId] from `template.filterId`
 * - [EditorState.filterIntensity] from `template.filterIntensity`
 * - [EditorState.activeFxId] from `template.fxPresetId`
 * - [EditorState.fxIntensity] from `template.fxIntensity`
 *
 * The preview GL pipeline re-reads these fields on its next
 * recomposition, so the change is live. Persists the chosen
 * template id into [Project.lastTransmissionTemplateId] so the
 * next time the user opens this project, [loadProject] auto-
 * applies it.
 *
 * `id == null` clears the active template (LUT + FX intensities
 * are reset to 0 so the preview shows the original colour). The
 * persisted id is cleared too.
 */
fun EditorViewModel.applyTransmissionTemplate(id: String?) {
    if (id == null) {
        activeFxSelectionRequest++
        _state.update {
            it.copy(
                activeFilterId = null,
                filterIntensity = 0f,
                activeFxId = null,
                fxIntensity = 0f,
                lastTransitionType = null,
                lastTransitionDurationMs = 500L,
                playbackSpeed = 1.0f,
                project = it.project?.copy(manualFxOverride = null, manualLutOverride = null)
            )
        }
        persistTransmissionTemplate(
            id = null,
            transitionType = null,
            transitionDurationMs = 500L,
            force = true
        )
        return
    }
    val template = _transmissionTemplates.value.firstOrNull { it.id == id }
    if (template == null) {
        Log.w("EditorViewModel", "applyTransmissionTemplate: unknown id '$id' — ignoring")
        return
    }
    applyTransmissionTemplateInternal(template, persistTemplateMetadata = true)
}


/**
 * Apply a resolved [TransmissionTemplate] without re-looking it
 * up by id. Used by [loadProject] on project open so we can
 * skip the "unknown id" warning path for the auto-apply case.
 *
 * The template's `transitionType` and `transitionDurationMs` are
 * also applied as a project-level hint (see
 * `Project.lastTransitionType`).
 */
internal fun EditorViewModel.applyTransmissionTemplateInternal(
    template: TransmissionTemplate,
    persistTemplateMetadata: Boolean = true
) {
    activeFxSelectionRequest++
    val targetSpeed = if (template.isSlowMotion && template.playbackSpeed > 0f) template.playbackSpeed else 1.0f
    _state.update {
        it.copy(
            project = if (persistTemplateMetadata) {
                it.project?.copy(manualFxOverride = null, manualLutOverride = null)
            } else it.project,
            activeFilterId = template.filterId,
            filterIntensity = template.filterIntensity.coerceIn(0f, 1f),
            activeFxId = template.fxPresetId,
            fxIntensity = template.fxIntensity.coerceIn(0f, 1f),
            lastTransitionType = template.transitionType,
            lastTransitionDurationMs = template.transitionDurationMs,
            playbackSpeed = targetSpeed
        )
    }
    // If slow motion is included, also update the active clip's playback speed
    val clipId = _state.value.selectedClipId ?: _state.value.project?.clips?.firstOrNull()?.id
    if (clipId != null && template.isSlowMotion) {
        setClipSpeed(clipId, targetSpeed)
    }
    if (template.bpm > 0) {
        setAudioBpm(template.bpm)
    }
    if (template.royaltyTrackId.isNotEmpty() && context != null) {
        val track = com.apexstudio.app.data.audio.FreeRoyaltyMusic.CATALOG.firstOrNull { it.id == template.royaltyTrackId }
        if (track != null) {
            // Kilo #563: generation failure must not crash the editor.
            val ctx = context
            runCatching {
                com.apexstudio.app.data.audio.FreeRoyaltyMusic.getTrackFile(ctx, track)
            }.onSuccess { file ->
                addRoyaltyTrack(track.title, file.absolutePath, track.durationMs)
            }.onFailure { e ->
                // Visual template still applies; music is skipped
                // loudly in log instead of crashing the editor.
                Log.w("Transmission", "Royalty music skipped: ${e.message}")
            }
        }
    }
    if (persistTemplateMetadata) {
        persistTransmissionTemplate(
            id = template.id,
            transitionType = template.transitionType,
            transitionDurationMs = template.transitionDurationMs,
            force = true
        )
    }
}


/**
 * Save the chosen transmission template id + transition hint on
 * the current project and write it through the shared autosave path.
 * Manual template selection clears previous FX/LUT overrides;
 * project-open auto-apply skips this write to preserve saved overrides.
 */
internal fun EditorViewModel.persistTransmissionTemplate(
    id: String?,
    transitionType: String?,
    transitionDurationMs: Long,
    force: Boolean = false
) {
    val snapshot = _state.value.project ?: return
    if (!force && snapshot.lastTransmissionTemplateId == id &&
        snapshot.lastTransitionType == transitionType &&
        snapshot.lastTransitionDurationMs == transitionDurationMs &&
        snapshot.manualFxOverride == null &&
        snapshot.manualLutOverride == null
    ) return
    val updated = snapshot.copy(
        lastTransmissionTemplateId = id,
        lastTransitionType = transitionType,
        lastTransitionDurationMs = transitionDurationMs,
        manualFxOverride = null,
        manualLutOverride = null
    )
    _state.update { it.copy(project = updated) }
    persistProject()
}


/**
 * Open or close the transmission-templates bottom sheet. Mirrors
 * the open/close pattern used by [openFilterPanel] / [openFxPanel].
 */
fun EditorViewModel.openTransmissionTemplatesPanel() = _state.update { it.copy(transmissionPanelOpen = true) }


// -------------------------------------------------------------
// Clip-to-Clip Video Transitions Management
// -------------------------------------------------------------

/**
 * Open the Transition Picker bottom sheet for the junction between [fromClipId] and [toClipId].
 */
fun EditorViewModel.openTransitionPicker(fromClipId: String, toClipId: String) {
    _state.update { state ->
        // Universal tap-to-edit: the junction becomes THE selection
        // (every other item kind clears) and its editing panel — the
        // picker: type, duration, apply-to-all, remove — opens. The
        // selection survives closing the picker so the TRANSITION
        // contextual bar (Edit / Delete) stays reachable.
        state.clearedItemSelection().copy(
            transitionPickerOpen = true,
            transitionPickerFromClipId = fromClipId,
            transitionPickerToClipId = toClipId,
            selectedTransitionFromClipId = fromClipId,
            selectedTransitionToClipId = toClipId
        )
    }
}


/**
 * Close the Transition Picker bottom sheet.
 */
fun EditorViewModel.closeTransitionPicker() {
    _state.update {
        it.copy(
            transitionPickerOpen = false,
            transitionPickerFromClipId = null,
            transitionPickerToClipId = null
        )
    }
}


/**
 * Apply or update a transition between [fromClipId] and [toClipId] using
 * the unified engine. The junction's stored type is the canonical preset
 * plus direction/strength overrides; export resolves it through the same
 * engine, so preview and export cannot diverge.
 */
fun EditorViewModel.applyTransition(
    fromClipId: String,
    toClipId: String,
    options: TransitionApplyOptions
) {
    if (options.type.equals("none", ignoreCase = true)) {
        removeTransition(fromClipId, toClipId)
        return
    }
    val proj = _state.value.project ?: return
    val resolved = TransitionEngine.resolve(
        type = options.type,
        durationMs = options.durationMs,
        intensity = options.intensity,
        direction = options.direction,
        easing = null,
        customPresets = proj.customTransitions
    ) ?: return
    if (resolved.durationMs <= 0L) return
    if (!PackedTransitionGlEffect.supportsTransitionType(resolved.exportTypeId)) return
    val (basePresetId, storedDirection) = TransitionEngine.canonicalBaseAndDirection(
        resolved.basePresetId, resolved.direction
    )
    val mainClips = proj.clips.filter {
        it.trackIndex == 0 && (it.type == com.apexstudio.app.domain.model.ClipType.VIDEO ||
            it.type == com.apexstudio.app.domain.model.ClipType.IMAGE)
    }
    val fromIndex = mainClips.indexOfFirst { it.id == fromClipId }
    val toIndex = mainClips.indexOfFirst { it.id == toClipId }
    if (fromIndex < 0 || toIndex != fromIndex + 1 ||
        mainClips[fromIndex].type != com.apexstudio.app.domain.model.ClipType.VIDEO ||
        mainClips[toIndex].type != com.apexstudio.app.domain.model.ClipType.VIDEO
    ) return
    val newTransition = ClipTransition(
        fromClipId = fromClipId,
        toClipId = toClipId,
        // Store the canonical base preset plus the direction override;
        // PackedTransitionGlEffect resolves the real variant through the
        // same engine as the picker, so preview/export stay identical.
        type = basePresetId,
        durationMs = resolved.durationMs,
        intensity = resolved.intensity,
        direction = storedDirection?.takeIf { resolved.preset.supportsDirection },
        customPresetId = options.customPresetId ?: resolved.customPresetId
    )
    if (ProjectTransitionTimeline.plannedDurationMs(proj.clips, newTransition) <= 0L) return
    val existing = proj.transitions.filterNot {
        it.fromClipId == fromClipId && it.toClipId == toClipId
    }
    val updatedTransitions = existing + newTransition
    val newDuration = computeTimelineDurationMs(proj.clips, proj.audioTracks, updatedTransitions)
    val updatedProject = proj.copy(
        durationMs = newDuration,
        transitions = updatedTransitions,
        lastTransitionType = basePresetId,
        lastTransitionDurationMs = resolved.durationMs
    )
    _state.update {
        it.copy(
            project = updatedProject,
            durationMs = newDuration,
            lastTransitionType = basePresetId,
            lastTransitionDurationMs = resolved.durationMs
        )
    }
    persistProject()
}

/** Convenience overload for callers that only have a type and duration. */
fun EditorViewModel.applyTransition(
    fromClipId: String,
    toClipId: String,
    type: String,
    durationMs: Long = 500L
) {
    applyTransition(
        fromClipId,
        toClipId,
        TransitionApplyOptions(type = type, durationMs = durationMs, intensity = 1f, direction = null)
    )
}


/**
 * Apply the specified transition (or custom preset) across all clip
 * junctions in the timeline, resolving through the unified engine.
 */
fun EditorViewModel.applyTransitionToAll(options: TransitionApplyOptions) {
    val proj = _state.value.project ?: return
    if (options.type.equals("none", ignoreCase = true)) {
        if (proj.transitions.isNotEmpty()) {
            pushUndo()
            val newDuration = computeTimelineDurationMs(proj.clips, proj.audioTracks, emptyList())
            _state.update {
                it.copy(
                    project = proj.copy(durationMs = newDuration, transitions = emptyList()),
                    durationMs = newDuration
                )
            }
            persistProject()
        }
        return
    }
    val resolved = TransitionEngine.resolve(
        type = options.type,
        durationMs = options.durationMs,
        intensity = options.intensity,
        direction = options.direction,
        easing = null,
        customPresets = proj.customTransitions
    ) ?: return
    if (resolved.durationMs <= 0L) return
    if (!PackedTransitionGlEffect.supportsTransitionType(resolved.exportTypeId)) return
    val (basePresetId, storedDirection) = TransitionEngine.canonicalBaseAndDirection(
        resolved.basePresetId, resolved.direction
    )
    val clips = proj.clips.filter {
        it.trackIndex == 0 && (it.type == com.apexstudio.app.domain.model.ClipType.VIDEO ||
            it.type == com.apexstudio.app.domain.model.ClipType.IMAGE)
    }
    if (clips.size < 2) return

    val newTransitions = mutableListOf<ClipTransition>()
    for (i in 0 until clips.size - 1) {
        if (clips[i].type != com.apexstudio.app.domain.model.ClipType.VIDEO ||
            clips[i + 1].type != com.apexstudio.app.domain.model.ClipType.VIDEO
        ) continue
        newTransitions.add(
            ClipTransition(
                fromClipId = clips[i].id,
                toClipId = clips[i + 1].id,
                type = basePresetId,
                durationMs = resolved.durationMs,
                intensity = resolved.intensity,
                direction = storedDirection?.takeIf { resolved.preset.supportsDirection },
                customPresetId = options.customPresetId ?: resolved.customPresetId
            )
        )
    }
    val plannedTransitions = ProjectTransitionTimeline.build(proj.clips, newTransitions)
        .transitions.map { it.transition }
    if (plannedTransitions.isEmpty()) return
    pushUndo()
    val newDuration = computeTimelineDurationMs(proj.clips, proj.audioTracks, plannedTransitions)
    val updatedProject = proj.copy(
        durationMs = newDuration,
        transitions = plannedTransitions,
        lastTransitionType = basePresetId,
        lastTransitionDurationMs = resolved.durationMs
    )
    _state.update {
        it.copy(
            project = updatedProject,
            durationMs = newDuration,
            lastTransitionType = basePresetId,
            lastTransitionDurationMs = resolved.durationMs
        )
    }
    persistProject()
}

/** Convenience overload for callers that only have a type and duration. */
fun EditorViewModel.applyTransitionToAll(type: String, durationMs: Long = 500L) {
    applyTransitionToAll(
        TransitionApplyOptions(type = type, durationMs = durationMs, intensity = 1f, direction = null)
    )
}


/**
 * Remove the transition between [fromClipId] and [toClipId].
 */
fun EditorViewModel.removeTransition(fromClipId: String, toClipId: String) {
    val proj = _state.value.project ?: return
    val updatedTransitions = proj.transitions.filterNot { it.fromClipId == fromClipId && it.toClipId == toClipId }
    if (updatedTransitions.size == proj.transitions.size) return
    pushUndo()
    val newDuration = computeTimelineDurationMs(proj.clips, proj.audioTracks, updatedTransitions)
    val updatedProject = proj.copy(durationMs = newDuration, transitions = updatedTransitions)
    _state.update { it.copy(project = updatedProject, durationMs = newDuration) }
    persistProject()
}

/**
 * Save the current base preset + duration/strength/direction as a named
 * custom preset. Persisted on the project; returns the new id, or null when
 * the input is invalid (the caller shows no confirmation).
 */
fun EditorViewModel.saveCustomTransitionPreset(
    name: String,
    basePresetId: String,
    durationMs: Long,
    intensity: Float,
    direction: String?
): String? {
    val proj = _state.value.project ?: return null
    val cleanName = name.trim().ifEmpty { null } ?: return null
    if (proj.customTransitions.any { it.normalizedName().equals(cleanName, ignoreCase = true) }) return null
    val base = TransitionPresetLibrary.byIdOrNull(basePresetId) ?: return null
    val clampedDuration = TransitionEngine.clampDurationMs(durationMs)
    if (clampedDuration <= 0L) return null
    val clampedIntensity = if (base.supportsIntensity) {
        TransitionEngine.clampIntensity(intensity)
    } else {
        1f
    }
    val cleanDirection = if (base.supportsDirection) {
        direction?.lowercase()?.takeIf { it in base.directionVariants }
    } else {
        null
    }
    val custom = CustomTransitionPreset(
        name = cleanName,
        basePresetId = base.id,
        durationMs = clampedDuration,
        intensity = clampedIntensity,
        direction = cleanDirection,
        createdAtMs = System.currentTimeMillis()
    )
    val updated = proj.copy(
        customTransitions = proj.customTransitions + custom,
        lastEditedMs = System.currentTimeMillis()
    )
    _state.update { it.copy(project = updated) }
    persistProject()
    return custom.id
}

/** Delete a custom preset. Existing junctions keep their stored base/params. */
fun EditorViewModel.deleteCustomTransitionPreset(id: String) {
    val proj = _state.value.project ?: return
    if (proj.customTransitions.none { it.id == id }) return
    pushUndo()
    val updated = proj.copy(
        customTransitions = proj.customTransitions.filterNot { it.id == id },
        lastEditedMs = System.currentTimeMillis()
    )
    _state.update { it.copy(project = updated) }
    persistProject()
}


/**
 * Query transition between two clips if one exists.
 */
fun EditorViewModel.getTransitionBetween(fromClipId: String, toClipId: String): ClipTransition? {
    return _state.value.project?.transitions?.firstOrNull { it.fromClipId == fromClipId && it.toClipId == toClipId }
}

fun EditorViewModel.closeTransmissionTemplatesPanel() = _state.update { it.copy(transmissionPanelOpen = false) }
