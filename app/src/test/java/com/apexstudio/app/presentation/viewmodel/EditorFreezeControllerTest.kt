package com.apexstudio.app.presentation.viewmodel

import android.os.Looper
import com.apexstudio.app.domain.model.AudioTrack
import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.domain.model.Project
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class EditorFreezeControllerTest {

    private fun video(id: String = "v1") = MediaClip(
        id = id, name = id, uri = "file:///$id.mp4", durationMs = 10_000L,
        trimEndMs = 10_000L, type = ClipType.VIDEO
    )

    private fun overlay(id: String = "pip", offsetMs: Long) = MediaClip(
        id = id, name = id, uri = "file:///$id.mp4", durationMs = 3_000L,
        trimEndMs = 3_000L, type = ClipType.OVERLAY, trackIndex = 1,
        timelineOffsetMs = offsetMs
    )

    private fun viewModel(project: Project, ripple: Boolean = true): EditorViewModel {
        val vm = EditorViewModel()
        vm._state.value = vm.state.value.copy(project = project, rippleEditing = ripple)
        return vm
    }

    @Test
    fun `apply inserts freeze, ripples overlays and audio, and registers one undo`() {
        val audio = AudioTrack(
            id = "music", name = "Music", uri = "file:///music.m4a",
            trimEndMs = 3_000L, startTimeMs = 8_000L
        )
        val project = Project(
            id = "p", name = "P", durationMs = 11_000L,
            clips = listOf(video(), overlay(offsetMs = 8_000L)),
            audioTracks = listOf(audio)
        )
        val vm = viewModel(project)

        val applied = vm.applyFreezeInsert("v1", 4_000L, "file:///frz1.jpg", "frz1")

        assertTrue(applied)
        val result = vm.state.value.project!!
        assertEquals(listOf("v1", "frz1", "frz1_right", "pip"), result.clips.map { it.id })
        val freeze = result.clips[1]
        assertTrue(freeze.isFreezeFrame)
        assertEquals(2_000L, freeze.effectiveDurationMs())
        // Ripple on: overlay and independent audio at/after the playhead shift +2s.
        assertEquals(10_000L, result.clips.first { it.id == "pip" }.timelineOffsetMs)
        assertEquals(10_000L, result.audioTracks.single().startTimeMs)
        // V1 is now 12s; the rippled overlay ends at 13s and sets the total.
        assertEquals(13_000L, vm.state.value.durationMs)
        assertEquals("frz1", vm.state.value.selectedClipId)
        // Exactly one undo snapshot holding the pre-freeze project.
        assertEquals(1, vm.undoStack.size)
        assertEquals(project.clips, vm.undoStack.single().project.clips)

        // Undo restores the pre-freeze clip list.
        vm.undo()
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        assertEquals(project.clips.map { it.id }, vm.state.value.project!!.clips.map { it.id })
    }

    @Test
    fun `with ripple off, overlays and audio stay in place`() {
        val audio = AudioTrack(
            id = "music", name = "Music", uri = "file:///music.m4a",
            trimEndMs = 3_000L, startTimeMs = 8_000L
        )
        val project = Project(
            id = "p", name = "P", durationMs = 11_000L,
            clips = listOf(video(), overlay(offsetMs = 8_000L)),
            audioTracks = listOf(audio)
        )
        val vm = viewModel(project, ripple = false)

        assertTrue(vm.applyFreezeInsert("v1", 4_000L, "file:///frz1.jpg", "frz1"))
        val result = vm.state.value.project!!
        assertEquals(8_000L, result.clips.first { it.id == "pip" }.timelineOffsetMs)
        assertEquals(8_000L, result.audioTracks.single().startTimeMs)
    }

    @Test
    fun `rejected plan mutates nothing and adds no undo entry`() {
        val project = Project(
            id = "p", name = "P", durationMs = 10_000L, clips = listOf(video())
        )
        val vm = viewModel(project)

        // Playhead 50ms from the start edge: rejected.
        assertFalse(vm.applyFreezeInsert("v1", 50L, "file:///frz1.jpg", "frz1"))
        assertEquals(project, vm.state.value.project)
        assertTrue(vm.undoStack.isEmpty())
        assertFalse(vm.state.value.canUndo)
    }

    @Test
    fun `apply with matching probe provenance succeeds and stamps that provenance`() {
        val project = Project(
            id = "p", name = "P", durationMs = 10_000L, clips = listOf(video())
        )
        val vm = viewModel(project)

        val applied = vm.applyFreezeInsert(
            "v1", 4_000L, "file:///frz1.jpg", "frz1",
            expectedSourceUri = "file:///v1.mp4", expectedSourceTimeMs = 4_000L
        )

        assertTrue(applied)
        val freeze = vm.state.value.project!!.clips.first { it.isFreezeFrame }
        assertEquals("file:///v1.mp4", freeze.frozenSourceUri)
        assertEquals(4_000L, freeze.frozenAtSourceTimeMs)
    }

    @Test
    fun `apply rejects when live re-plan resolves a different frame than the probe`() {
        val project = Project(
            id = "p", name = "P", durationMs = 10_000L, clips = listOf(video())
        )
        val vm = viewModel(project)

        // The extracted file holds the frame at source time 3_000, but the
        // live clip now resolves the playhead to 4_000: stamping the file
        // with the live provenance would claim a frame it does not hold.
        assertFalse(
            vm.applyFreezeInsert(
                "v1", 4_000L, "file:///frz1.jpg", "frz1",
                expectedSourceUri = "file:///v1.mp4", expectedSourceTimeMs = 3_000L
            )
        )
        // A changed source URI during extraction is likewise a mismatch.
        assertFalse(
            vm.applyFreezeInsert(
                "v1", 4_000L, "file:///frz1.jpg", "frz1",
                expectedSourceUri = "file:///other.mp4", expectedSourceTimeMs = 4_000L
            )
        )
        assertEquals(project, vm.state.value.project)
        assertTrue(vm.undoStack.isEmpty())
    }

    @Test
    fun `entry point rejects an edge playhead with a user visible message and no mutation`() {
        val project = Project(
            id = "p", name = "P", durationMs = 10_000L, clips = listOf(video())
        )
        val vm = viewModel(project)
        vm._state.value = vm.state.value.copy(selectedClipId = "v1")
        vm._playerPosition.value = 10L

        vm.freezeFrameAtPlayhead()

        assertEquals(project, vm.state.value.project)
        assertFalse(vm.state.value.freezeFrameInProgress)
        assertTrue(vm.state.value.freezeFrameMessage!!.contains("inside the clip"))
    }
}
