package com.apexstudio.app.presentation.viewmodel

import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.domain.model.CaptionWord
import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.domain.model.Project
import com.apexstudio.app.domain.model.TEXT_OVERLAY_PLACEHOLDER
import com.apexstudio.app.domain.model.TextOverlay
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@OptIn(ExperimentalCoroutinesApi::class)
class TextOverlayCommitTest {
    private val mainDispatcher = UnconfinedTestDispatcher()

    @Before
    fun setMainDispatcher() {
        Dispatchers.setMain(mainDispatcher)
    }

    @After
    fun resetMainDispatcher() {
        Dispatchers.resetMain()
    }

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
        assertEquals("t1", vm.state.value.selectedTextOverlayId)
    }

    @Test
    fun karaokePhraseCommitPreservesEachSliceWordTimings() {
        val firstWords = listOf(CaptionWord("First", 0L, 400L))
        val secondWords = listOf(CaptionWord("slice", 400L, 900L))
        val clip = MediaClip(
            id = "c1", name = "clip", uri = "file:///a.mp4",
            type = ClipType.VIDEO, durationMs = 10_000L, trimEndMs = 10_000L,
            textOverlays = listOf(
                TextOverlay(
                    id = "t1", text = "First", startMs = 0L, endMs = 400L,
                    karaokePhraseGroupId = "phrase", captionWords = firstWords
                ),
                TextOverlay(
                    id = "t2", text = "slice", startMs = 400L, endMs = 900L,
                    karaokePhraseGroupId = "phrase", captionWords = secondWords
                )
            )
        )
        val vm = vmWithClip(clip)

        assertTrue(vm.commitTextOverlayText("c1", "t1", "Edited phrase"))

        val updated = vm.state.value.project!!.clips.single().textOverlays
        assertEquals(listOf("Edited phrase", "Edited phrase"), updated.map { it.text })
        assertEquals(firstWords, updated[0].captionWords)
        assertEquals(secondWords, updated[1].captionWords)
    }
}
