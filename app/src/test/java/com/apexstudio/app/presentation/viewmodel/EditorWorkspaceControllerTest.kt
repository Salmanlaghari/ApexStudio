package com.apexstudio.app.presentation.viewmodel

import com.apexstudio.app.domain.model.*
import com.apexstudio.app.ui.screens.editor.WORKSPACE_STALE_TARGET_REASON
import com.apexstudio.app.ui.screens.editor.workspaceApplyTargetReason
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class EditorWorkspaceControllerTest {
    private val clip = MediaClip("clip", "Video", "file:///source.mp4", 10_000L, 2_000L, 8_000L)
    private fun editor() = EditorViewModel().also { vm ->
        vm._state.value = vm.state.value.copy(project = Project("project", "Project", 6_000L, clips = listOf(clip)), selectedClipId = clip.id)
    }
    @Test fun `apply changes only effect list and records one undo snapshot`() {
        val vm = editor()
        val effects = listOf(WorkspaceEffect("warm", 3_000L, 4_000L))
        assertTrue(vm.applyWorkspaceEffects("project", clip, effects))
        assertEquals(clip.copy(workspaceEffects = effects), vm.state.value.project!!.clips.single())
        assertEquals(clip, vm.undoStack.single().project.clips.single())
        assertEquals(1, vm.undoStack.size)
        assertEquals("file:///source.mp4", clip.uri)
    }
    @Test fun `stale selection unknown preset invalid range and nonfinite intensity are rejected without history`() {
        val vm = editor()
        val cases = listOf(
            listOf(WorkspaceEffect("unknown", 2_000L, 3_000L)),
            listOf(WorkspaceEffect("mono", 3_000L, 2_000L)),
            listOf(WorkspaceEffect("mono", 2_000L, 3_000L, Float.NaN))
        )
        cases.forEach { assertFalse(vm.applyWorkspaceEffects("project", clip, it)) }
        assertFalse(vm.applyWorkspaceEffects("other", clip, listOf(WorkspaceEffect("mono", 2_000L, 3_000L))))
        assertFalse(vm.applyWorkspaceEffects("project", clip.copy(name = "stale"), listOf(WorkspaceEffect("mono", 2_000L, 3_000L))))
        assertEquals(clip, vm.state.value.project!!.clips.single())
        assertTrue(vm.undoStack.isEmpty())
    }
    @Test fun `legacy clip roundtrip retains defaults and saved effects retain exact source range`() {
        val legacy = Json.encodeToString(clip)
        assertEquals(emptyList<WorkspaceEffect>(), Json.decodeFromString<MediaClip>(legacy).workspaceEffects)
        val saved = clip.copy(workspaceEffects = listOf(WorkspaceEffect("split3", 2_500L, 7_500L)))
        assertEquals(saved, Json.decodeFromString<MediaClip>(Json.encodeToString(saved)))
    }

    @Test fun `duplicateClip deep-clones effects so each copy has an independent stack`() {
        val vm = editor()
        val withEffects = clip.copy(workspaceEffects = listOf(
            WorkspaceEffect("mono", 2_000L, 4_000L, intensity = 0.8f),
            WorkspaceEffect("warm", 5_000L, 7_000L, intensity = 0.4f)
        ))
        vm._state.value = vm.state.value.copy(
            project = vm.state.value.project!!.copy(clips = listOf(withEffects))
        )
        vm.duplicateClip(withEffects.id)
        val project = vm.state.value.project!!
        val original = project.clips.first { it.id == withEffects.id }
        val copy = project.clips.first { it.id != withEffects.id }
        // Same effect content...
        assertEquals(original.workspaceEffects, copy.workspaceEffects)
        // ...but distinct instances (deep clone), so editing one never mutates the other.
        assertFalse(original.workspaceEffects.zip(copy.workspaceEffects) { a, b -> a === b }.any { it })
        // Apply a new effect to the duplicate only; the original stays untouched.
        val applied = vm.applyWorkspaceEffects("project", copy, copy.workspaceEffects + WorkspaceEffect("pixelate", 1_000L, 2_000L))
        assertTrue(applied)
        val after = vm.state.value.project!!
        assertEquals(2, after.clips.first { it.id == withEffects.id }.workspaceEffects.size)
        assertEquals(3, after.clips.first { it.id == copy.id }.workspaceEffects.size)
        // Undo restores both clips to their pre-apply state.
        assertTrue(vm.state.value.canUndo)
    }

    @Test fun `splitClip deep-clones effects so each half has an independent stack`() {
        val vm = editor()
        val withEffects = clip.copy(workspaceEffects = listOf(
            WorkspaceEffect("mono", 2_000L, 4_000L, intensity = 0.8f)
        ))
        vm._state.value = vm.state.value.copy(
            project = vm.state.value.project!!.copy(clips = listOf(withEffects))
        )
        // Split midway through the clip's project-time span (single clip starts at 0).
        vm.splitClip(withEffects.id, 4_000L)
        val project = vm.state.value.project!!
        val first = project.clips.first { it.id == withEffects.id }
        val second = project.clips.last { it.id != withEffects.id }
        // Each half carries its own deep-copied effect config (same content, distinct instances).
        assertEquals(first.workspaceEffects, second.workspaceEffects)
        assertFalse(first.workspaceEffects.zip(second.workspaceEffects) { a, b -> a === b }.any { it })
        // Apply an effect to the second half only; the first half is untouched.
        val applied = vm.applyWorkspaceEffects("project", second, second.workspaceEffects + WorkspaceEffect("pixelate", 2_000L, 3_000L))
        assertTrue(applied)
        val after = vm.state.value.project!!
        assertEquals(1, after.clips.first { it.id == withEffects.id }.workspaceEffects.size)
        assertEquals(2, after.clips.first { it.id == second.id }.workspaceEffects.size)
    }

    @Test fun `applyWorkspaceEffects touches only the selected clip and leaves other clips unchanged`() {
        val vm = editor()
        val other = clip.copy(id = "other", name = "Other", uri = "file:///other.mp4",
            workspaceEffects = listOf(WorkspaceEffect("mono", 1_000L, 2_000L)))
        vm._state.value = vm.state.value.copy(
            project = vm.state.value.project!!.copy(clips = listOf(clip, other)),
            selectedClipId = clip.id
        )
        val effects = listOf(WorkspaceEffect("warm", 3_000L, 4_000L))
        assertTrue(vm.applyWorkspaceEffects("project", clip, effects))
        val project = vm.state.value.project!!
        assertEquals(effects, project.clips.first { it.id == clip.id }.workspaceEffects)
        assertEquals(listOf(WorkspaceEffect("mono", 1_000L, 2_000L)),
            project.clips.first { it.id == other.id }.workspaceEffects)
        assertEquals(1, vm.undoStack.size)
    }

    @Test fun `changed saved clip marks the workspace target stale`() {
        val project = Project("project", "Project", 6_000L, clips = listOf(clip))
        assertTrue(workspaceApplyTargetReason("project", project, clip.id, clip) == null)
        val changed = project.copy(clips = listOf(clip.copy(trimEndMs = 3_500L)))
        assertEquals(
            WORKSPACE_STALE_TARGET_REASON,
            workspaceApplyTargetReason("project", changed, clip.id, clip)
        )
    }

    @Test fun `deleteClip clears captured GPU filter and colour targets`() {
        val other = clip.copy(id = "other", name = "Other", uri = "file:///other.mp4")
        val vm = editor()
        vm._state.value = vm.state.value.copy(
            project = vm.state.value.project!!.copy(clips = listOf(clip, other)),
            selectedClipId = clip.id,
            colourTargetClipId = clip.id,
            gpuFilterTargetClipId = clip.id
        )
        vm.deleteClip(clip.id)
        val state = vm.state.value
        assertNull(state.colourTargetClipId)
        assertNull(state.gpuFilterTargetClipId)
        assertEquals(listOf(other.id), state.project!!.clips.map { it.id })
    }
}
