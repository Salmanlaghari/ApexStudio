package com.apexstudio.app.presentation.viewmodel

import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.domain.model.Project
import com.apexstudio.app.domain.model.TEXT_OVERLAY_PLACEHOLDER
import com.apexstudio.app.domain.model.TextOverlay
import kotlinx.coroutines.flow.update
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TextOverlayCommitTest {

    private fun vmWithClip(clip: MediaClip, durationMs: Long = 10_000L): EditorViewModel =
        EditorViewModel().apply {
            _state.update {
                it.copy(
                    project = Project("proj-text", "Text Commit", durationMs, clips = listOf(clip)),
                    selectedClipId = clip.id,
                    durationMs = durationMs
                )
            }
        }

    @Test
    fun newOverlayStoresEmptyTextNeverPlaceholder() {
        val clip = MediaClip(id = "c1", name = "clip", uri = "file:///a.mp4", type = ClipType.VIDEO, durationMs = 10_000L, trimEndMs = 10_000L)
        val vm = vmWithClip(clip)
        vm.addTextOverlay(clip.id)
        val overlay = vm.state.value.project!!.clips.first().textOverlays.single()
        assertEquals("", overlay.text)
        assertTrue(overlay.text != TEXT_OVERLAY_PLACEHOLDER)
    }

    @Test
    fun commitTextOverlayTextSavesAtomicallyAndSupportsUndoRedo() {
        val overlay = TextOverlay(id = "t1", text = "", startMs = 0L, endMs = 4_000L)
        val clip = MediaClip(
            id = "c1", name = "clip", uri = "file:///a.mp4",
            type = ClipType.VIDEO, durationMs = 10_000L, trimEndMs = 10_000L, textOverlays = listOf(overlay)
        )
        val vm = vmWithClip(clip)

        assertTrue(vm.commitTextOverlayText("c1", "t1", "Hello World"))
        assertEquals("Hello World", vm.state.value.project!!.clips.first().textOverlays.single().text)

        // No-op commit returns false and does not push an extra undo step.
        assertFalse(vm.commitTextOverlayText("c1", "t1", "Hello World"))

        // Single undo restores empty stored string (not placeholder).
        vm.undo()
        assertEquals("", vm.state.value.project!!.clips.first().textOverlays.single().text)

        // Redo restores committed string.
        vm.redo()
        assertEquals("Hello World", vm.state.value.project!!.clips.first().textOverlays.single().text)
    }

    @Test
    fun commitAllowsClearingTextToEmptyWithoutReintroducingPlaceholder() {
        val overlay = TextOverlay(id = "t1", text = "Title", startMs = 0L, endMs = 4_000L)
        val clip = MediaClip(
            id = "c1", name = "clip", uri = "file:///a.mp4",
            type = ClipType.VIDEO, durationMs = 10_000L, trimEndMs = 10_000L, textOverlays = listOf(overlay)
        )
        val vm = vmWithClip(clip)
        assertTrue(vm.commitTextOverlayText("c1", "t1", ""))
        assertEquals("", vm.state.value.project!!.clips.first().textOverlays.single().text)
    }
}
