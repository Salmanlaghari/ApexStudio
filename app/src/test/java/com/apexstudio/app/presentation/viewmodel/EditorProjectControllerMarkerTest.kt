package com.apexstudio.app.presentation.viewmodel

import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.domain.model.Project
import com.apexstudio.app.domain.model.TimelineMarker
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Marker CRUD + history + ripple behaviour through the real controller
 * surface, using the same Robolectric harness as the other controller
 * tests in this package.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class EditorProjectControllerMarkerTest {

    private fun clip(id: String, durationMs: Long) = MediaClip(
        id = id, name = id, uri = "file:///$id.mp4", type = ClipType.VIDEO,
        durationMs = durationMs, trimEndMs = durationMs
    )

    private fun editor(
        clips: List<MediaClip> = listOf(clip("main", 20_000L)),
        markers: List<TimelineMarker> = emptyList(),
        durationMs: Long = 20_000L
    ) = EditorViewModel().apply {
        _state.update {
            it.copy(
                project = Project(
                    id = "markers", name = "Markers",
                    clips = clips, markers = markers, durationMs = durationMs
                ),
                durationMs = durationMs
            )
        }
    }

    private fun EditorViewModel.projectMarkers() = state.value.project!!.markers

    @Test
    fun addMarkerAtTimeCreatesMarkerAndOpensDialog() {
        val vm = editor()
        vm.addMarkerAtTime(3_000L)
        val marker = vm.projectMarkers().single()
        assertEquals(3_000L, marker.timeMs)
        assertEquals("Marker 1", marker.name)
        assertEquals(TimelineMarker.DEFAULT_COLOR_ARGB, marker.colorArgb)
        assertEquals(marker.id, vm.state.value.markerDialogMarkerId)
        assertTrue(vm.state.value.markerDialogIsNew)
        assertEquals(marker.id, vm.state.value.selectedMarkerId)
    }

    @Test
    fun addMarkerAtExistingTimeOpensThatMarkerInsteadOfDuplicating() {
        val existing = TimelineMarker(id = "m1", timeMs = 3_000L, name = "Here")
        val vm = editor(markers = listOf(existing))
        vm.addMarkerAtTime(3_000L)
        assertEquals(listOf(existing), vm.projectMarkers())
        assertEquals("m1", vm.state.value.markerDialogMarkerId)
    }

    @Test
    fun cancelDialogForNewMarkerNetsToNothing() {
        val vm = editor()
        vm.addMarkerAtTime(3_000L)
        assertEquals(1, vm.projectMarkers().size)
        vm.cancelMarkerDialog()
        assertTrue(vm.projectMarkers().isEmpty())
        assertNull(vm.state.value.markerDialogMarkerId)
    }

    @Test
    fun saveDialogRenamesAndRecoloursAsOneStep() {
        val vm = editor()
        vm.addMarkerAtTime(3_000L)
        val id = vm.projectMarkers().single().id
        vm.saveMarkerDialog(id, "Chorus", 0xFF2196F3.toInt())
        val marker = vm.projectMarkers().single()
        assertEquals("Chorus", marker.name)
        assertEquals(0xFF2196F3.toInt(), marker.colorArgb)
        assertNull(vm.state.value.markerDialogMarkerId)
    }

    @Test
    fun updateMarkerWithBlankNameKeepsOldName() {
        val vm = editor()
        vm.addMarkerAtTime(1_000L)
        val id = vm.projectMarkers().single().id
        vm.updateMarker(id, "  ", 42)
        assertEquals("Marker 1", vm.projectMarkers().single().name)
        assertEquals(42, vm.projectMarkers().single().colorArgb)
    }

    @Test
    fun deleteMarkerRemovesItAndUndoRestoresIt() {
        val vm = editor()
        vm.addMarkerAtTime(2_000L)
        val id = vm.projectMarkers().single().id
        vm.saveMarkerDialog(id, "Kept", TimelineMarker.DEFAULT_COLOR_ARGB)
        vm.deleteMarker(id)
        assertTrue(vm.projectMarkers().isEmpty())
        runBlocking { vm.undo().join() }
        assertEquals(listOf(id), vm.projectMarkers().map { it.id })
        runBlocking { vm.redo().join() }
        assertTrue(vm.projectMarkers().isEmpty())
    }

    @Test
    fun rippleDeleteShiftsMarkersInTheSameHistoryStep() {
        val markers = listOf(
            TimelineMarker(id = "before", timeMs = 5_000L, name = "Before"),
            TimelineMarker(id = "after", timeMs = 15_000L, name = "After")
        )
        val vm = editor(
            clips = listOf(clip("first", 10_000L), clip("second", 10_000L)),
            markers = markers,
            durationMs = 20_000L
        )
        vm.deleteClip("first")
        // Ripple-delete edit point is the deleted clip's start (0): every
        // marker after it shifts 10s earlier, clamped at 0.
        assertEquals(0L, vm.projectMarkers().first { it.id == "before" }.timeMs)
        assertEquals(5_000L, vm.projectMarkers().first { it.id == "after" }.timeMs)
        // One undo reverts clip and marker positions atomically.
        runBlocking { vm.undo().join() }
        assertEquals(2, vm.state.value.project!!.clips.size)
        assertEquals(15_000L, vm.projectMarkers().first { it.id == "after" }.timeMs)
    }

    @Test
    fun rippleTrimShiftsMarkersAfterTheTrimAnchor() {
        val markers = listOf(
            TimelineMarker(id = "inside", timeMs = 3_000L, name = "Inside"),
            TimelineMarker(id = "after", timeMs = 15_000L, name = "After")
        )
        val vm = editor(
            clips = listOf(clip("first", 10_000L), clip("second", 10_000L)),
            markers = markers,
            durationMs = 20_000L
        )
        vm.trimClip("first", 0L, 5_000L)
        assertEquals(3_000L, vm.projectMarkers().first { it.id == "inside" }.timeMs)
        assertEquals(10_000L, vm.projectMarkers().first { it.id == "after" }.timeMs)
    }

    @Test
    fun nonRippleDeleteLeavesMarkersUntouched() {
        val markers = listOf(TimelineMarker(id = "after", timeMs = 15_000L, name = "After"))
        val vm = editor(
            clips = listOf(clip("first", 10_000L), clip("second", 10_000L)),
            markers = markers,
            durationMs = 20_000L
        )
        vm._state.update { it.copy(rippleEditing = false) }
        vm.deleteClip("first")
        assertNotNull(vm.projectMarkers().single())
        assertEquals(15_000L, vm.projectMarkers().single().timeMs)
    }

    @Test
    fun markersStaySortedAfterAdds() {
        val vm = editor()
        vm.addMarkerAtTime(9_000L)
        val firstId = vm.projectMarkers().single().id
        vm.saveMarkerDialog(firstId, "Late", TimelineMarker.DEFAULT_COLOR_ARGB)
        vm.addMarkerAtTime(1_000L)
        assertEquals(listOf(1_000L, 9_000L), vm.projectMarkers().map { it.timeMs })
    }
}
