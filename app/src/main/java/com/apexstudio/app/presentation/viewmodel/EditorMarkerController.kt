package com.apexstudio.app.presentation.viewmodel

import com.apexstudio.app.domain.model.TimelineMarker
import com.apexstudio.app.domain.model.TimelineMarkerOps
import kotlinx.coroutines.flow.update
import java.util.UUID

/**
 * Timeline marker CRUD, owned here because markers are project data
 * ([com.apexstudio.app.domain.model.Project.markers]): every mutation
 * goes through the shared [pushUndo] history path, so undo/redo restores
 * markers together with the rest of the project snapshot. Playhead/snap
 * behaviour lives in [findMagneticSnapPoint] and [seekToMarker] below.
 *
 * All list logic delegates to the pure [TimelineMarkerOps] object.
 */

/** Apply one marker-list transform as a single undoable project mutation. */
private fun EditorViewModel.mutateMarkers(
    transform: (List<TimelineMarker>) -> List<TimelineMarker>
) {
    val project = _state.value.project ?: return
    val updated = TimelineMarkerOps.sorted(transform(project.markers))
    if (updated == project.markers) return
    pushUndo()
    _state.update { state ->
        val current = state.project ?: return@update state
        state.copy(project = current.copy(markers = updated))
    }
    persistProject()
}

/**
 * Add a marker at [timeMs] and open its edit dialog. If a marker already
 * exists at that exact time, that marker's dialog opens instead of
 * stacking a duplicate. The history entry is pushed now; cancelling the
 * dialog for a freshly created marker removes it without history
 * (see [cancelMarkerDialog]), so add-then-cancel nets to nothing.
 */
fun EditorViewModel.addMarkerAtTime(timeMs: Long) {
    val project = _state.value.project ?: return
    val clamped = timeMs.coerceAtLeast(0L)
    TimelineMarkerOps.markerAtTime(project.markers, clamped)?.let { existing ->
        openMarkerDialog(existing.id, isNew = false)
        return
    }
    val marker = TimelineMarker(
        id = UUID.randomUUID().toString(),
        timeMs = clamped,
        name = TimelineMarkerOps.nextDefaultName(project.markers)
    )
    mutateMarkers { TimelineMarkerOps.add(it, marker) }
    openMarkerDialog(marker.id, isNew = true)
}

/** Add a marker at the live playhead position. */
fun EditorViewModel.addMarkerAtPlayhead() = addMarkerAtTime(livePlayheadMs())

/** Rename/recolour a marker. Called once on dialog save = one undo step. */
fun EditorViewModel.updateMarker(id: String, name: String, colorArgb: Int) =
    mutateMarkers { TimelineMarkerOps.update(it, id, name, colorArgb) }

fun EditorViewModel.deleteMarker(id: String) {
    mutateMarkers { TimelineMarkerOps.delete(it, id) }
    _state.update { state ->
        state.copy(
            selectedMarkerId = if (state.selectedMarkerId == id) null else state.selectedMarkerId,
            markerDialogMarkerId = if (state.markerDialogMarkerId == id) null else state.markerDialogMarkerId,
            markerDialogIsNew = if (state.markerDialogMarkerId == id) false else state.markerDialogIsNew
        )
    }
}

/** Ephemeral selection only — not a project mutation, no history entry. */
fun EditorViewModel.selectMarker(id: String?) =
    _state.update { it.copy(selectedMarkerId = id) }

fun EditorViewModel.openMarkerDialog(id: String, isNew: Boolean) =
    _state.update {
        it.copy(
            selectedMarkerId = id,
            markerDialogMarkerId = id,
            markerDialogIsNew = isNew,
            markerListVisible = false
        )
    }

/** Save in the dialog: apply name/colour as one history entry and close. */
fun EditorViewModel.saveMarkerDialog(id: String, name: String, colorArgb: Int) {
    updateMarker(id, name, colorArgb)
    _state.update { it.copy(markerDialogMarkerId = null, markerDialogIsNew = false) }
}

/**
 * Dismiss the dialog without saving. For a freshly created marker this
 * removes it again via a direct (non-history) copy, so add-then-cancel
 * leaves neither the marker nor an extra undo step behind.
 */
fun EditorViewModel.cancelMarkerDialog() {
    val state = _state.value
    val dialogId = state.markerDialogMarkerId
    if (dialogId != null && state.markerDialogIsNew) {
        _state.update { current ->
            val project = current.project ?: return@update current
            current.copy(
                project = project.copy(
                    markers = TimelineMarkerOps.delete(project.markers, dialogId)
                ),
                markerDialogMarkerId = null,
                markerDialogIsNew = false,
                selectedMarkerId = if (current.selectedMarkerId == dialogId) null else current.selectedMarkerId
            )
        }
        persistProject()
    } else {
        _state.update { it.copy(markerDialogMarkerId = null, markerDialogIsNew = false) }
    }
}

fun EditorViewModel.setMarkerListVisible(visible: Boolean) =
    _state.update { it.copy(markerListVisible = visible) }

fun EditorViewModel.toggleSnapToMarkers() =
    _state.update { it.copy(snapToMarkersEnabled = !it.snapToMarkersEnabled) }

/**
 * Jump the playhead to a marker using the standard seek path. A marker
 * stored beyond the current project duration (possible after a
 * non-ripple shrink) seeks to the clamped end; its stored time is kept.
 */
fun EditorViewModel.seekToMarker(id: String) {
    val marker = _state.value.project?.markers?.firstOrNull { it.id == id } ?: return
    selectMarker(id)
    seekTo(marker.timeMs)
}
