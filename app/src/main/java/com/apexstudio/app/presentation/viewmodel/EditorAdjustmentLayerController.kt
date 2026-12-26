package com.apexstudio.app.presentation.viewmodel

import com.apexstudio.app.domain.model.AdjustmentLayerClip
import com.apexstudio.app.presentation.state.EditorState
import kotlinx.coroutines.flow.update

/**
 * Adjustment-layer editing: lane CRUD plus the grade-target retargeting that
 * lets the existing Adjust / LUT / Color Studio panels edit a layer instead
 * of the project-wide grade without any panel changes.
 *
 * Mirror contract (same pattern as project load mirroring
 * `Project.videoAdjustments` into `EditorState.adjustments`):
 * - `gradeTargetLayerId == null` -> mirrors show the project-wide grade.
 * - `gradeTargetLayerId == layerId` -> `state.adjustments`, `activeFilterId`
 *   and `filterIntensity` mirror that layer; panel writes land on the layer.
 */

private fun EditorState.mirrorForLayer(layer: AdjustmentLayerClip?): EditorState {
    val project = project ?: return this
    return if (layer == null) {
        copy(
            gradeTargetLayerId = null,
            colourTargetClipId = null,
            adjustments = project.videoAdjustments,
            activeFilterId = project.manualLutOverride?.filterId,
            filterIntensity = project.manualLutOverride?.intensity?.coerceIn(0f, 1f) ?: 1f
        )
    } else {
        copy(
            gradeTargetLayerId = layer.id,
            colourTargetClipId = null,
            adjustments = layer.adjustments,
            activeFilterId = layer.lut?.filterId,
            filterIntensity = layer.lut?.intensity?.coerceIn(0f, 1f) ?: 1f
        )
    }
}

/** Adds a neutral layer at the playhead (5s, or the selected clip's span when a clip is selected) and selects it. */
fun EditorViewModel.addAdjustmentLayer() {
    val snapshot = _state.value
    val project = snapshot.project ?: return
    pushUndo()
    val selectedClip = project.clips.firstOrNull { it.id == snapshot.selectedClipId }
    val playhead = livePlayheadMs().coerceAtLeast(0L)
    val layer = if (selectedClip != null) {
        val start = com.apexstudio.app.domain.model.SpeedCurveMath.timelineStartMsForClip(project.clips, selectedClip)
        AdjustmentLayerClip(
            name = "Adjustment ${project.adjustmentLayers.size + 1}",
            timelineOffsetMs = start,
            durationMs = selectedClip.effectiveDurationMs().coerceAtLeast(100L)
        )
    } else {
        AdjustmentLayerClip(
            name = "Adjustment ${project.adjustmentLayers.size + 1}",
            timelineOffsetMs = playhead,
            durationMs = 5_000L
        )
    }
    _state.update { state ->
        val current = state.project ?: return@update state
        state.clearedItemSelection().copy(
            project = current.copy(adjustmentLayers = current.adjustmentLayers + layer),
            selectedAdjustmentLayerId = layer.id,
            adjustmentInspectorOpen = true
        ).mirrorForLayer(layer)
    }
    persistProject()
}

/**
 * Selects an adjustment layer (or returns grade editing to the project-wide
 * grade when [id] is null) and retargets the grade panels to it.
 */
fun EditorViewModel.selectAdjustmentLayer(id: String?) {
    _state.update { state ->
        val project = state.project ?: return@update state
        val layer = id?.let { layerId -> project.adjustmentLayers.firstOrNull { it.id == layerId } }
        if (layer == null) {
            // Deselect: grade editing returns to the project-wide grade.
            state.copy(
                selectedAdjustmentLayerId = null,
                adjustmentInspectorOpen = false
            ).mirrorForLayer(null)
        } else {
            // Tap-to-edit: selecting the layer clears every other item
            // kind and opens its inspector panel.
            state.clearedItemSelection().copy(
                selectedAdjustmentLayerId = layer.id,
                adjustmentInspectorOpen = true,
                colourTargetClipId = null
            ).mirrorForLayer(layer)
        }
    }
}

/** Reopens the inspector for the selected layer (contextual bar "Properties"). */
fun EditorViewModel.openAdjustmentInspector() = _state.update {
    if (it.selectedAdjustmentLayerId != null) it.copy(adjustmentInspectorOpen = true) else it
}

/**
 * Closes the inspector sheet WITHOUT deselecting: the layer stays
 * selected, its contextual toolbar remains, and grade panels keep
 * editing the layer until another item is tapped or the bar's
 * collapse chevron clears the selection.
 */
fun EditorViewModel.closeAdjustmentInspector() = _state.update {
    it.copy(adjustmentInspectorOpen = false)
}

/** Applies [transform] to one layer; locked layers (except lock toggles themselves) ignore edits. */
fun EditorViewModel.updateAdjustmentLayer(id: String, transform: (AdjustmentLayerClip) -> AdjustmentLayerClip) {
    val project = _state.value.project ?: return
    if (id in project.lockedAdjustmentLayers) return
    pushUndo()
    _state.update { state ->
        val current = state.project ?: return@update state
        state.copy(
            project = current.copy(
                adjustmentLayers = current.adjustmentLayers.map { layer ->
                    if (layer.id == id) transform(layer) else layer
                }
            )
        )
    }
    persistProject()
}

fun EditorViewModel.deleteAdjustmentLayer(id: String) {
    val project = _state.value.project ?: return
    if (id in project.lockedAdjustmentLayers) return
    pushUndo()
    _state.update { state ->
        val current = state.project ?: return@update state
        val updated = current.copy(
            adjustmentLayers = current.adjustmentLayers.filterNot { it.id == id },
            hiddenAdjustmentLayers = current.hiddenAdjustmentLayers - id,
            lockedAdjustmentLayers = current.lockedAdjustmentLayers - id
        )
        val base = state.copy(
            project = updated,
            selectedAdjustmentLayerId = if (state.selectedAdjustmentLayerId == id) null else state.selectedAdjustmentLayerId,
            adjustmentInspectorOpen = if (state.selectedAdjustmentLayerId == id) false else state.adjustmentInspectorOpen
        )
        if (state.gradeTargetLayerId == id) base.mirrorForLayer(null) else base
    }
    persistProject()
}

fun EditorViewModel.duplicateAdjustmentLayer(id: String) {
    val project = _state.value.project ?: return
    val source = project.adjustmentLayers.firstOrNull { it.id == id } ?: return
    pushUndo()
    val copyLayer = source.copy(
        id = java.util.UUID.randomUUID().toString(),
        name = source.name + " copy",
        // Same spot as the original (stacked), so the copy is visible
        // immediately instead of landing after the layer ends.
        timelineOffsetMs = source.timelineOffsetMs
    )
    _state.update { state ->
        val current = state.project ?: return@update state
        val index = current.adjustmentLayers.indexOfFirst { it.id == id }
        val layers = current.adjustmentLayers.toMutableList()
        layers.add(if (index >= 0) index + 1 else layers.size, copyLayer)
        state.clearedItemSelection().copy(
            project = current.copy(adjustmentLayers = layers),
            selectedAdjustmentLayerId = copyLayer.id,
            adjustmentInspectorOpen = state.adjustmentInspectorOpen
        ).mirrorForLayer(copyLayer)
    }
    persistProject()
}

/** Drag-body move from the lane. */
fun EditorViewModel.moveAdjustmentLayer(id: String, newOffsetMs: Long) {
    updateAdjustmentLayer(id) { it.copy(timelineOffsetMs = newOffsetMs.coerceAtLeast(0L)) }
}

/** Edge trim from the lane/inspector: sets offset and duration together (min 100ms). */
fun EditorViewModel.setAdjustmentLayerRange(id: String, offsetMs: Long, durationMs: Long) {
    updateAdjustmentLayer(id) {
        it.copy(
            timelineOffsetMs = offsetMs.coerceAtLeast(0L),
            durationMs = durationMs.coerceAtLeast(100L)
        )
    }
}

/** Bring forward (+1) / send backward (-1) in the stacking order = list index swap. */
fun EditorViewModel.reorderAdjustmentLayer(id: String, direction: Int) {
    val project = _state.value.project ?: return
    if (id in project.lockedAdjustmentLayers) return
    val index = project.adjustmentLayers.indexOfFirst { it.id == id }
    val target = index + direction
    if (index < 0 || target !in project.adjustmentLayers.indices) return
    pushUndo()
    _state.update { state ->
        val current = state.project ?: return@update state
        val layers = current.adjustmentLayers.toMutableList()
        val moved = layers.removeAt(index)
        layers.add(target, moved)
        state.copy(project = current.copy(adjustmentLayers = layers))
    }
    persistProject()
}

fun EditorViewModel.toggleAdjustmentLayerHidden(id: String) {
    pushUndo()
    _state.update { state ->
        val current = state.project ?: return@update state
        val hidden = if (id in current.hiddenAdjustmentLayers) {
            current.hiddenAdjustmentLayers - id
        } else {
            current.hiddenAdjustmentLayers + id
        }
        state.copy(project = current.copy(hiddenAdjustmentLayers = hidden))
    }
    persistProject()
}

fun EditorViewModel.toggleAdjustmentLayerLocked(id: String) {
    pushUndo()
    _state.update { state ->
        val current = state.project ?: return@update state
        val locked = if (id in current.lockedAdjustmentLayers) {
            current.lockedAdjustmentLayers - id
        } else {
            current.lockedAdjustmentLayers + id
        }
        state.copy(project = current.copy(lockedAdjustmentLayers = locked))
    }
    persistProject()
}
