package com.apexstudio.app.presentation.viewmodel

import com.apexstudio.app.data.animation.ClipAnimationCategory
import com.apexstudio.app.data.animation.ClipAnimationPresets
import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.domain.model.Project
import kotlinx.coroutines.flow.update
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AnimationIsolationTest {

    private fun video(id: String) = MediaClip(
        id = id, name = id, uri = "file:///$id.mp4", durationMs = 10_000L,
        trimEndMs = 10_000L, type = ClipType.VIDEO, trackIndex = 0
    )

    private fun editorVm(vararg clips: MediaClip) = EditorViewModel().also { vm ->
        vm._state.update {
            it.copy(
                project = Project(id = "p", name = "p", durationMs = 30_000L, clips = clips.toList()),
                durationMs = 30_000L,
                selectedClipId = clips.firstOrNull()?.id
            )
        }
    }

    @Test
    fun `apply and clear animation honour captured targetClipId even after selection changes`() {
        val presetId = ClipAnimationPresets.entriesFor(ClipAnimationCategory.IN).first().id
        val vm = editorVm(video("a"), video("b"))
        // Selection switches to "b" while panel stays bound to "a".
        vm._state.update { it.copy(selectedClipId = "b") }
        assertTrue(vm.applyClipAnimation(ClipAnimationCategory.IN, presetId, 800L, 1f, targetClipId = "a"))
        assertNotNull(vm.state.value.project!!.clips.first { it.id == "a" }.clipAnimation)
        assertNull(vm.state.value.project!!.clips.first { it.id == "b" }.clipAnimation)

        assertTrue(vm.clearClipAnimation(targetClipId = "a"))
        assertNull(vm.state.value.project!!.clips.first { it.id == "a" }.clipAnimation)
    }

    @Test
    fun `stale captured targetClipId fails instead of silently retargeting live clip`() {
        val presetId = ClipAnimationPresets.entriesFor(ClipAnimationCategory.IN).first().id
        val vm = editorVm(video("b"))
        assertFalse(vm.applyClipAnimation(ClipAnimationCategory.IN, presetId, 800L, 1f, targetClipId = "deleted"))
        assertNull(vm.state.value.project!!.clips.first { it.id == "b" }.clipAnimation)
        assertFalse(vm.clearClipAnimation(targetClipId = "deleted"))
    }
}
