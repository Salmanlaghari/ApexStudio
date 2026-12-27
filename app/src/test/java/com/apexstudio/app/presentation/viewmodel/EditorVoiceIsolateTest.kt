package com.apexstudio.app.presentation.viewmodel

import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.domain.model.Project
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class EditorVoiceIsolateTest {

    private fun videoClip(id: String, isolate: Float = 0f) = MediaClip(
        id = id,
        name = "Clip $id",
        uri = "file:///$id.mp4",
        type = ClipType.VIDEO,
        durationMs = 20_000L,
        trimEndMs = 20_000L,
        trackIndex = 0,
        voiceIsolateStrength = isolate
    )

    private fun editor(vararg clips: MediaClip) = EditorViewModel().apply {
        _state.update {
            it.copy(
                project = Project(
                    id = "p",
                    name = "Project",
                    clips = clips.toList(),
                    durationMs = 20_000L
                ),
                durationMs = 20_000L,
                selectedClipId = clips.first().id
            )
        }
    }

    @Test
    fun applyWritesOnlyToCapturedClipEvenAfterSelectionChanges() {
        val vm = editor(videoClip("a"), videoClip("b"))
        vm.openVoiceIsolatePanel()
        assertEquals("a", vm.state.value.voiceIsolateTargetClipId)

        vm.selectClip("b")
        vm.setVoiceIsolateDraftStrength(0.8f)
        vm.applyVoiceIsolate()

        val clips = vm.state.value.project!!.clips.associateBy { it.id }
        assertEquals(0.8f, clips["a"]!!.voiceIsolateStrength, 0.0001f)
        assertEquals("clip b must be untouched", 0f, clips["b"]!!.voiceIsolateStrength, 0.0001f)
        assertFalse(vm.state.value.voiceIsolatePanelOpen)
        assertNull(vm.state.value.voiceIsolateTargetClipId)
    }

    @Test
    fun undoRestoresPreviousIsolateStrengthOnly() {
        val vm = editor(videoClip("a"), videoClip("b", isolate = 0.4f))
        vm.openVoiceIsolatePanel()
        vm.setVoiceIsolateDraftStrength(0.9f)
        vm.applyVoiceIsolate()
        assertTrue(vm.state.value.canUndo)

        runBlocking { vm.undo().join() }

        val clips = vm.state.value.project!!.clips.associateBy { it.id }
        assertEquals(0f, clips["a"]!!.voiceIsolateStrength, 0.0001f)
        assertEquals(0.4f, clips["b"]!!.voiceIsolateStrength, 0.0001f)
    }

    @Test
    fun draftAndCompareDoNotMutateClipUntilApply() {
        val vm = editor(videoClip("a"))
        vm.openVoiceIsolatePanel()
        vm.setVoiceIsolateDraftStrength(0.3f)
        vm.setVoiceIsolateCompareOriginal(true)
        assertEquals(0f, vm.state.value.project!!.clips.single().voiceIsolateStrength, 0.0001f)
        assertTrue(vm.state.value.voiceIsolateCompareOriginal)
        assertFalse(vm.state.value.canUndo)
    }

    @Test
    fun removeResetsIsolateStrengthUndoably() {
        val vm = editor(videoClip("a", isolate = 0.7f))
        vm.openVoiceIsolatePanel()
        vm.removeVoiceIsolate()
        assertEquals(0f, vm.state.value.project!!.clips.single().voiceIsolateStrength, 0.0001f)
        runBlocking { vm.undo().join() }
        assertEquals(0.7f, vm.state.value.project!!.clips.single().voiceIsolateStrength, 0.0001f)
    }
}
