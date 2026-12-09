package com.apexstudio.app.presentation.viewmodel

import android.net.Uri
import android.util.Log
import androidx.lifecycle.viewModelScope
import com.apexstudio.app.data.export.ExportEngine
import com.apexstudio.app.data.export.ProjectTransitionTimeline
import com.apexstudio.app.data.export.projectCompositionUnsupportedReason
import com.apexstudio.app.data.nested.NestedClipStorage
import com.apexstudio.app.domain.model.NestedClipPlan
import com.apexstudio.app.domain.model.buildNestedReplacement
import com.apexstudio.app.domain.model.planNest
import com.apexstudio.app.domain.model.timeline.sharedVideoClip
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.UUID

/**
 * Compound clips v1 — flatten-on-nest.
 *
 * Renders the selected main-track span to an intermediate video file
 * with the ordinary project composition exporter, then replaces the
 * selected clips with a single ordinary VIDEO clip referencing the
 * rendered file. True nested editing (re-entering a sub-timeline) is
 * intentionally not supported in v1.
 *
 * Mutation happens last, after the render succeeds — any failure or
 * cancel leaves the project untouched and surfaces a user-visible
 * message. The whole operation is exactly one undo step.
 *
 * What survives flattening is exactly what the composition exporter
 * renders for the selected clips themselves: their trims, speed,
 * per-clip filters/keyframes/text overlays and the transitions BETWEEN
 * them are baked into the file. Project-level finishing is NOT baked
 * (global filter, signature, project stickers stay active in the parent
 * project, so nothing is applied twice at final export), and unselected
 * overlays / independent audio tracks overlapping the span stay in
 * place as their own lanes — they are not flattened in v1.
 */
fun EditorViewModel.nestSelectedClips() {
    val state = _state.value
    val project = state.project ?: return
    if (state.nestInProgress) return
    if (_export.value.isExporting) {
        _state.update { it.copy(nestMessage = "Another export is in progress. Wait for it to finish before nesting.") }
        return
    }
    val engine = exportEngine ?: run {
        _state.update { it.copy(nestMessage = "Export engine is not ready.") }
        return
    }
    val ctx = context ?: run {
        _state.update { it.copy(nestMessage = "Nesting is unavailable right now.") }
        return
    }
    // Validate and plan before rendering, so a rejection never starts a
    // render or touches the project.
    val plan = when (val p = planNest(project.clips, state.selectedClipIds)) {
        is NestedClipPlan.Rejected -> {
            _state.update { it.copy(nestMessage = p.reason) }
            return
        }
        is NestedClipPlan.Success -> p
    }
    // Transitions between the selected clips are baked into the render;
    // boundary transitions are dropped by normalisation after the
    // replacement (their clips are gone).
    val selectedIds = plan.selectedClipIds.toSet()
    val internalTransitions = project.transitions.filter {
        it.fromClipId in selectedIds && it.toClipId in selectedIds
    }
    // The rendered file's true duration: the transition-aware plan the
    // engine itself validates the finished movie against.
    val transitionPlan = ProjectTransitionTimeline.build(plan.renderClips, internalTransitions)
    if (transitionPlan.entries.size != plan.renderClips.size || transitionPlan.durationMs <= 0L) {
        _state.update { it.copy(nestMessage = "The selected clips could not be prepared for nesting.") }
        return
    }
    val settings = _export.value.settings
    val config = ExportEngine.ExportConfig(
        resolution = com.apexstudio.app.domain.model.ExportResolution.canonical(settings.resolution),
        fps = settings.frameRate,
        quality = settings.quality.label.lowercase(),
        aspectRatio = settings.aspectRatio,
        bitrateMbps = settings.bitrateMbps,
        clipTransitions = internalTransitions,
        sharedVideoClips = plan.renderClips.mapNotNull { clip ->
            project.sharedVideoClip(clip.id)?.let { clip.id to it }
        }.toMap()
    )
    // Fail-closed preflight: refuse rather than render a span the
    // exporter cannot reproduce exactly (same gate as project export).
    val reason = projectCompositionUnsupportedReason(plan.renderClips, config)
    if (reason != null) {
        _state.update { it.copy(nestMessage = reason) }
        return
    }

    val nestedClipId = "clip_${UUID.randomUUID()}_nested"
    val fileName = "$nestedClipId.mp4"
    val directory = NestedClipStorage.directory(ctx.filesDir, project.id)
    val destination = NestedClipStorage.renderedFile(directory, fileName)

    _state.update { it.copy(nestInProgress = true, nestProgress = 0f, nestMessage = null) }
    viewModelScope.launch {
        var applied = false
        try {
            // Wait until the engine is idle in case its state flow is
            // still settling from a just-finished export.
            val idle = withTimeoutOrNull(5_000L) {
                engine.exportState.filter { !it.isExporting }.first()
            }
            if (idle == null) {
                _state.update { it.copy(nestMessage = "Another export is in progress. Wait for it to finish before nesting.") }
                return@launch
            }
            engine.startProjectExport(
                plan.renderClips, config,
                outputFileName = fileName,
                outputDirectory = directory
            )
            // startProjectExport refuses silently (log only) when another
            // run is active; detect that instead of waiting forever.
            val started = withTimeoutOrNull(10_000L) {
                engine.exportState.filter { it.isExporting }.first()
            }
            if (started == null) {
                _state.update { it.copy(nestMessage = "Nesting could not start because another export is active.") }
                return@launch
            }
            val result = engine.exportState
                .filter { engineState ->
                    if (engineState.isExporting) {
                        _state.update { it.copy(nestProgress = engineState.progress) }
                    }
                    !engineState.isExporting
                }
                .first()
            when {
                result.error != null -> {
                    _state.update { it.copy(nestMessage = result.error) }
                }
                result.outputUri == null || !destination.exists() -> {
                    _state.update { it.copy(nestMessage = "Nesting was cancelled or failed. The project was not changed.") }
                }
                else -> {
                    applied = applyNestedReplacement(plan, nestedClipId, destination, transitionPlan.durationMs)
                    if (!applied) {
                        _state.update {
                            it.copy(nestMessage = "The project changed while nesting rendered. The nested clip was discarded.")
                        }
                    }
                }
            }
        } finally {
            // A rendered file that never made it into the project (render
            // raced a project change, or cancel landed after publication)
            // must not linger as an unreferenced intermediate.
            if (!applied && destination.exists()) {
                destination.delete()
            }
            _state.update { it.copy(nestInProgress = false, nestProgress = 0f) }
        }
    }
}

/** Cancels the in-flight nest render. The project is left untouched. */
fun EditorViewModel.cancelNest() {
    if (!_state.value.nestInProgress) return
    exportEngine?.cancelExport()
}

/** Dismisses the nest status message (panel close / user tap). */
fun EditorViewModel.clearNestMessage() =
    _state.update { it.copy(nestMessage = null) }

/**
 * Applies a finished nest render. Returns false (without mutating
 * anything) if the project changed since planning. Exactly one
 * pushUndo + one persist, so the whole nest is a single undo step and
 * undo restores the original clips exactly.
 */
internal fun EditorViewModel.applyNestedReplacement(
    plan: NestedClipPlan.Success,
    nestedClipId: String,
    renderedFile: File,
    renderedDurationMs: Long
): Boolean {
    val project = _state.value.project ?: return false
    val replacement = buildNestedReplacement(
        project.clips, plan, nestedClipId,
        renderedUri = Uri.fromFile(renderedFile).toString(),
        renderedFileName = renderedFile.name,
        renderedDurationMs = renderedDurationMs
    ) ?: return false

    pushUndo()
    _state.update { s ->
        val p = s.project ?: return@update s
        val transitions = ProjectTransitionTimeline.normalizeTransitions(replacement.clips, p.transitions)
        val duration = computeTimelineDurationMs(replacement.clips, p.audioTracks, transitions)
        s.copy(
            project = p.copy(clips = replacement.clips, transitions = transitions, durationMs = duration),
            durationMs = duration,
            selectedClipId = replacement.nestedClip.id,
            selectedClipIds = emptySet(),
            multiSelectMode = false,
            selectedOverlayClipId = null,
            nestMessage = "Nested clip created — the selected clips were flattened into one clip.",
            canUndo = true,
            canRedo = redoStack.isNotEmpty()
        )
    }
    persistProject(
        importLegacyAnimation = true,
        refreshLegacyClipFields = true,
        refreshLegacyTextStickerFields = true
    )
    return true
}

/**
 * Deletes rendered nested files in this project's storage that no clip
 * references. Runs on project save; undo/redo snapshots count as
 * references so a redo can still restore its nested clip. Mirrors
 * [collectFreezeFrameOrphans].
 */
internal fun EditorViewModel.collectNestedClipOrphans(project: com.apexstudio.app.domain.model.Project) {
    val ctx = context ?: return
    if (_state.value.nestInProgress) return
    try {
        val referenced = mutableSetOf<String>()
        fun collect(clips: List<com.apexstudio.app.domain.model.MediaClip>) {
            clips.filter { it.isNestedClip }.forEach { clip ->
                clip.nestedRenderedFileName?.let { referenced += it }
            }
        }
        collect(project.clips)
        undoStack.forEach { collect(it.project.clips) }
        redoStack.forEach { collect(it.project.clips) }
        val directory = NestedClipStorage.directory(ctx.filesDir, project.id)
        val deleted = NestedClipStorage.collectOrphans(directory, referenced)
        if (deleted.isNotEmpty()) {
            Log.i("NestedClip", "Collected orphan nested renders: $deleted")
        }
    } catch (e: Exception) {
        Log.w("NestedClip", "Orphan collection failed", e)
    }
}
