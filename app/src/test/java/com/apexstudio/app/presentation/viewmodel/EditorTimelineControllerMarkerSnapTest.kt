package com.apexstudio.app.presentation.viewmodel

import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.domain.model.Project
import com.apexstudio.app.domain.model.TimelineMarker
import kotlinx.coroutines.flow.update
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Snap-to-markers and jump-to-marker behaviour, mirroring the harness of
 * EditorTimelineSnappingTest.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class EditorTimelineControllerMarkerSnapTest {

    private fun editor(markers: List<TimelineMarker>) = EditorViewModel().apply {
        val clip = MediaClip(
            id = "main", name = "main", uri = "file:///main.mp4", type = ClipType.VIDEO,
            durationMs = 10_000L, trimEndMs = 10_000L
        )
        _state.update {
            it.copy(
                project = Project(
                    id = "snap", name = "Snap",
                    clips = listOf(clip), markers = markers, durationMs = 10_000L
                ),
                durationMs = 10_000L,
                magneticSnapping = true, snapToBeat = false
            )
        }
    }

    @Test
    fun playheadSnapsToMarkerWithinThreshold() {
        val vm = editor(listOf(TimelineMarker(id = "m", timeMs = 2_000L, name = "M")))
        assertEquals(2_000L, vm.findMagneticSnapPoint(2_080L))
    }

    @Test
    fun playheadDoesNotSnapToMarkerOutsideThreshold() {
        val vm = editor(listOf(TimelineMarker(id = "m", timeMs = 2_000L, name = "M")))
        assertEquals(2_400L, vm.findMagneticSnapPoint(2_400L))
    }

    @Test
    fun markersAreExcludedWhenSnapToMarkersDisabled() {
        val vm = editor(listOf(TimelineMarker(id = "m", timeMs = 2_000L, name = "M")))
        vm._state.update { it.copy(snapToMarkersEnabled = false) }
        assertEquals(2_080L, vm.findMagneticSnapPoint(2_080L))
    }

    @Test
    fun markersSnapEvenWhenMagneticSnappingIsOff() {
        val vm = editor(listOf(TimelineMarker(id = "m", timeMs = 2_000L, name = "M")))
        vm._state.update { it.copy(magneticSnapping = false) }
        assertEquals(2_000L, vm.findMagneticSnapPoint(2_080L))
        vm._state.update { it.copy(snapToMarkersEnabled = false) }
        assertEquals(2_080L, vm.findMagneticSnapPoint(2_080L))
    }

    @Test
    fun seekToMarkerMovesPlayheadAndSelects() {
        val vm = editor(listOf(TimelineMarker(id = "m", timeMs = 4_500L, name = "M")))
        vm.seekToMarker("m")
        assertEquals(4_500L, vm.playerPositionFlow.value)
        assertEquals("m", vm.state.value.selectedMarkerId)
    }

    @Test
    fun seekToMarkerBeyondDurationClampsSeekButKeepsStoredTime() {
        val vm = editor(listOf(TimelineMarker(id = "m", timeMs = 15_000L, name = "M")))
        vm.seekToMarker("m")
        assertEquals(10_000L, vm.playerPositionFlow.value)
        assertEquals(15_000L, vm.state.value.project!!.markers.single().timeMs)
    }
}
