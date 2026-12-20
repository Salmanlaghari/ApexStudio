package com.apexstudio.app.presentation.viewmodel

import com.apexstudio.app.data.template.AutoTemplateCatalog
import com.apexstudio.app.data.template.AutoTemplatePlanner
import com.apexstudio.app.data.template.AutoTemplateSource
import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.domain.model.Project
import com.apexstudio.app.domain.model.WorkspaceEffectPresets
import com.apexstudio.app.domain.model.hasValidParameters
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlinx.coroutines.flow.update

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AutoTemplateViewModelTest {

    private fun video(id: String, durationMs: Long): MediaClip =
        MediaClip(id = id, name = id, uri = "file:///$id.mp4", durationMs = durationMs, trimEndMs = durationMs)

    private fun project(clips: List<MediaClip>, durationMs: Long): Project =
        Project(id = "project", name = "Test", durationMs = durationMs, clips = clips)

    @Test
    fun previewBeatCuts() {
        val vm = EditorViewModel()
        val original = project(listOf(video("v1", 8000)), 8000)
        vm._state.update { it.copy(project = original, durationMs = 8000, selectedClipId = "v1") }

        assertTrue(vm.previewAutoTemplate("auto_beat_cuts"))

        val state = vm.state.value
        val proj = state.project!!
        assertEquals("clip count", 16, proj.clips.size)
        for (clip in proj.clips) {
            assertEquals("track index", 0, clip.trackIndex)
            assertEquals("clip type", ClipType.VIDEO, clip.type)
            assertEquals("effective duration", 500L, clip.effectiveDurationMs())
            assertEquals("effect count", 1, clip.workspaceEffects.size)
            val effect = clip.workspaceEffects.first()
            assertTrue("effect id in presets", effect.id in WorkspaceEffectPresets.all)
            assertTrue("effect parameters valid", effect.hasValidParameters(clip.durationMs))
        }

        assertEquals("transition count", 15, proj.transitions.size)
        for (i in 0 until proj.transitions.size) {
            val t = proj.transitions[i]
            assertEquals("from at $i", proj.clips[i].id, t.fromClipId)
            assertEquals("to at $i", proj.clips[i + 1].id, t.toClipId)
        }

        assertFalse("can undo after preview", state.canUndo)
        // Live preview actually plays from the start (black still fix).
        assertTrue("preview playing", state.isPlaying)
        assertEquals("preview at start", 0L, state.playerPositionMs)
    }

    @Test
    fun previewFadeAfterBeatReplansFromOriginal() {
        val vm = EditorViewModel()
        val original = project(listOf(video("v1", 8000)), 8000)
        vm._state.update { it.copy(project = original, durationMs = 8000, selectedClipId = "v1") }

        assertTrue(vm.previewAutoTemplate("auto_beat_cuts"))
        assertTrue(vm.previewAutoTemplate("auto_fade_story"))

        val proj = vm.state.value.project!!
        val expectedPlan = AutoTemplatePlanner.plan(
            AutoTemplateCatalog.byId("auto_fade_story")!!,
            listOf(AutoTemplateSource("v1", 0, 8000))
        )!!
        assertEquals("fade clip count matches planner", expectedPlan.clips.size, proj.clips.size)
        assertTrue("fade clip count != beat clip count", proj.clips.size != 16)
    }

    @Test
    fun cancelRestoresOriginal() {
        val vm = EditorViewModel()
        val original = project(listOf(video("v1", 8000)), 8000)
        vm._state.update {
            it.copy(project = original, durationMs = 8000, selectedClipId = "v1", playerPositionMs = 3000)
        }

        assertTrue(vm.previewAutoTemplate("auto_beat_cuts"))
        vm.cancelAutoTemplatePreview()

        assertEquals("project restored", original, vm.state.value.project)
        assertFalse("panel closed", vm.state.value.autoTemplatePanelOpen)
        assertEquals("playhead restored", 3000L, vm.state.value.playerPositionMs)
        assertFalse("playing state restored", vm.state.value.isPlaying)
    }

    @Test
    fun commitThenUndo() {
        val vm = EditorViewModel()
        val original = project(listOf(video("v1", 8000)), 8000)
        vm._state.update { it.copy(project = original, durationMs = 8000, selectedClipId = "v1") }

        assertTrue(vm.previewAutoTemplate("auto_beat_cuts"))
        assertTrue(vm.commitAutoTemplate())
        assertTrue("can undo after commit", vm.state.value.canUndo)

        vm.undo()
        assertEquals("project restored after undo", original, vm.state.value.project)
    }

    @Test
    fun selectedOnlyPreview() {
        val vm = EditorViewModel()
        val clipA = video("a", 4000)
        val clipB = video("b", 4000)
        val original = project(listOf(clipA, clipB), 8000)
        vm._state.update { it.copy(project = original, durationMs = 8000, selectedClipId = "b") }

        assertTrue(vm.previewAutoTemplate("auto_beat_cuts"))

        val proj = vm.state.value.project!!
        assertEquals("first clip unchanged", clipA, proj.clips.first())
        assertEquals("total clips", 1 + 8, proj.clips.size)
        for (clip in proj.clips.drop(1)) {
            assertEquals("uri from selected", "file:///b.mp4", clip.uri)
        }
    }

    @Test
    fun noVideoPreviewFails() {
        val vm = EditorViewModel()
        val original = project(emptyList(), 0)
        vm._state.update { it.copy(project = original, durationMs = 0, selectedClipId = null) }

        assertFalse(vm.previewAutoTemplate("auto_beat_cuts"))
        assertEquals("project unchanged", original, vm.state.value.project)
    }

    @Test
    fun summaryBeatCuts() {
        val vm = EditorViewModel()
        vm._state.update { it.copy(project = project(listOf(video("v1", 8000)), 8000), durationMs = 8000, selectedClipId = "v1") }

        val summary = vm.autoTemplateSummary("auto_beat_cuts")!!
        assertNotNull(summary)
        assertEquals("clip count", 16, summary.clipCount)
        assertEquals("total output", 8000L, summary.totalOutputMs)
        assertEquals("transition count", 15, summary.transitionCount)
        assertEquals("source clip count", 1, summary.sourceClipCount)
    }

    @Test
    fun previewPlaysFromSelectedClipBlockAndClampsTransitions() {
        val vm = EditorViewModel()
        val original = project(listOf(video("intro", 4000), video("v1", 8000)), 12000)
        vm._state.update { it.copy(project = original, durationMs = 12000, selectedClipId = "v1") }

        assertTrue(vm.previewAutoTemplate("auto_slomo_blur"))

        val state = vm.state.value
        // Preview starts at the templated block (after the 4s intro),
        // not at project 0.
        assertEquals("preview anchor", 4000L, state.playerPositionMs)
        // 400ms transitions on 800ms slots clamp to 40% = 320ms.
        assertTrue(state.project!!.transitions.isNotEmpty())
        assertTrue(state.project!!.transitions.all { it.durationMs <= 320L })
    }
}
