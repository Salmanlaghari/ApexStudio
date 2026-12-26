package com.apexstudio.app.presentation.viewmodel

import com.apexstudio.app.presentation.state.EditorTool
import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.domain.model.GpuFilterConfig
import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.domain.model.Project
import com.apexstudio.app.domain.model.ProjectFxSettings
import com.apexstudio.app.data.fx.FxPreset
import com.apexstudio.app.presentation.state.EditorState
import com.apexstudio.app.domain.model.timeline.syncSharedTimeline
import com.apexstudio.app.data.template.ShortsTemplateCatalog
import androidx.lifecycle.SavedStateHandle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Regression tests for the EditorViewModel controller split.
 *
 * The god-class `EditorViewModel` was divided into cohesive controller
 * files holding extension functions (`EditorProjectController`,
 * `EditorTimelineController`, `EditorFilterController`, …). These tests
 * drive the public API of the extracted controllers through
 * [EditorViewModel] to prove the pure code-move preserved behavior.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class EditorViewModelTest {

    private fun viewModel() = EditorViewModel()

    @Test
    fun `application context initializes the real export engine`() {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val store = androidx.lifecycle.ViewModelStore()
        val vm = EditorViewModel(context = context)
        store.put("context-export-engine", vm)

        try {
            assertTrue(vm.export.value.isExportEngineReady)
            assertEquals(null, vm.export.value.error)
        } finally {
            store.clear()
        }
    }

    @Test
    fun `multi-select toggles ids and rejects ids absent from project`() {
        val clip = MediaClip("clip", "Clip", "file:///clip.mp4", 10_000L, trimEndMs = 10_000L)
        val vm = viewModel().also {
            it._state.value = it.state.value.copy(
                project = Project("project", "Project", 10_000L, clips = listOf(clip))
            )
        }
        vm.toggleMultiSelectMode()
        vm.toggleSelectedClip(clip.id)
        vm.toggleSelectedClip("missing")
        assertTrue(vm.state.value.multiSelectMode)
        assertEquals(setOf(clip.id), vm.state.value.selectedClipIds)
        vm.toggleMultiSelectMode()
        assertTrue(vm.state.value.selectedClipIds.isEmpty())
    }

    @Test
    fun `multi-select restores from SavedStateHandle`() {
        val handle = SavedStateHandle(
            mapOf(
                "editor.selectedClipIds" to arrayListOf("valid", "stale"),
                "editor.multiSelectMode" to true,
            )
        )
        val vm = EditorViewModel(savedStateHandle = handle)
        assertEquals(setOf("valid", "stale"), vm.state.value.selectedClipIds)
        assertTrue(vm.state.value.multiSelectMode)
    }

    @Test
    fun `togglePlay flips isPlaying`() {
        val vm = viewModel()
        assertFalse(vm.state.value.isPlaying)
        vm.togglePlay()
        assertTrue(vm.state.value.isPlaying)
        vm.togglePlay()
        assertFalse(vm.state.value.isPlaying)
    }

    @Test
    fun `setZoom coerces into allowed range`() {
        val vm = viewModel()
        vm.setZoom(10f)
        assertEquals(4f, vm.state.value.zoomLevel, 0.001f)
        vm.setZoom(0.01f)
        assertEquals(0.2f, vm.state.value.zoomLevel, 0.001f)
        vm.setZoom(2.5f)
        assertEquals(2.5f, vm.state.value.zoomLevel, 0.001f)
    }

    @Test
    fun `selectTool updates selectedTool`() {
        val vm = viewModel()
        vm.selectTool(EditorTool.AUDIO)
        assertEquals(EditorTool.AUDIO, vm.state.value.selectedTool)
    }

    @Test
    fun `openFilterPanel opens the colour panel on the Filters tab`() {
        // Round-2 colour panel: the Filters entry lands on the one
        // colour panel's Filters tab; the GPU panel keeps its own
        // entry for beauty/stabilisation.
        val vm = viewModel()
        assertFalse(vm.state.value.adjustmentsPanelOpen)
        vm.openFilterPanel()
        assertTrue(vm.state.value.adjustmentsPanelOpen)
        assertEquals(COLOUR_TAB_FILTERS, vm.state.value.colourPanelTab)
        vm.closeAdjustmentsPanel()
        assertFalse(vm.state.value.adjustmentsPanelOpen)
    }

    @Test
    fun `opening colour panel on a main clip captures targetClipId and does not retarget on selection change`() {
        val first = MediaClip("first", "First", "file:///first.mp4", 10_000L, trimEndMs = 10_000L, trackIndex = 0)
        val second = MediaClip("second", "Second", "file:///second.mp4", 10_000L, trimEndMs = 10_000L, trackIndex = 0)
        val vm = viewModel().also {
            it._state.value = it.state.value.copy(
                project = Project("project", "Project", 20_000L, clips = listOf(first, second)),
                selectedClipId = first.id
            )
        }
        vm.openColourPanel(COLOUR_TAB_ADJUST)
        assertEquals(first.id, vm.state.value.colourTargetClipId)

        // Selection changes mid-panel must NOT retarget the captured clip.
        vm._state.value = vm.state.value.copy(selectedClipId = second.id)
        assertEquals(first.id, vm.state.value.colourTargetClipId)

        // Closing the panel clears the captured target.
        vm.closeAdjustmentsPanel()
        assertNull(vm.state.value.colourTargetClipId)
    }

    @Test
    fun `per-clip colour applies only to the captured target clip, other clips unchanged`() {
        val first = MediaClip("first", "First", "file:///first.mp4", 10_000L, trimEndMs = 10_000L, trackIndex = 0)
        val second = MediaClip("second", "Second", "file:///second.mp4", 10_000L, trimEndMs = 10_000L, trackIndex = 0)
        val vm = viewModel().also {
            it._state.value = it.state.value.copy(
                project = Project("project", "Project", 20_000L, clips = listOf(first, second)),
                selectedClipId = first.id
            )
        }
        vm.openColourPanel(COLOUR_TAB_ADJUST)

        // Apply a grade to the captured target clip.
        vm.updateColourAdjustments { it.copy(brightness = 0.3f, contrast = 1.4f) }

        val updatedFirst = vm.state.value.project!!.clips.first { it.id == "first" }
        val updatedSecond = vm.state.value.project!!.clips.first { it.id == "second" }
        assertEquals(0.3f, updatedFirst.gpuFilterConfig.brightness, 0.001f)
        assertEquals(1.4f, updatedFirst.gpuFilterConfig.contrast, 0.001f)
        // Other clip must be untouched.
        assertEquals(0f, updatedSecond.gpuFilterConfig.brightness, 0.001f)
        assertEquals(1f, updatedSecond.gpuFilterConfig.contrast, 0.001f)
    }

    @Test
    fun `colour panel reads the captured target clip's grade (effectiveColourAdjustments)`() {
        val first = MediaClip("first", "First", "file:///first.mp4", 10_000L, trimEndMs = 10_000L, trackIndex = 0)
            .copy(gpuFilterConfig = GpuFilterConfig(brightness = 0.5f))
        val second = MediaClip("second", "Second", "file:///second.mp4", 10_000L, trimEndMs = 10_000L, trackIndex = 0)
        val vm = viewModel().also {
            it._state.value = it.state.value.copy(
                project = Project("project", "Project", 20_000L, clips = listOf(first, second)),
                selectedClipId = first.id
            )
        }
        vm.openColourPanel(COLOUR_TAB_ADJUST)
        assertEquals(0.5f, vm.state.value.effectiveColourAdjustments().brightness, 0.001f)
    }

    @Test
    fun `split duplicates colour config to both halves (deep-clone isolation)`() {
        val first = MediaClip("first", "First", "file:///first.mp4", 10_000L, trimEndMs = 10_000L, trackIndex = 0)
            .copy(gpuFilterConfig = GpuFilterConfig(brightness = 0.7f))
        val vm = viewModel().also {
            it._state.value = it.state.value.copy(
                project = Project("project", "Project", 10_000L, clips = listOf(first)),
                selectedClipId = first.id
            )
        }
        // Split at the middle; both halves should carry the colour config.
        vm.splitClip(first.id, 5_000L)
        val halves = vm.state.value.project!!.clips.filter { it.name == "First" }
        assertEquals(2, halves.size)
        assertTrue(halves.all { it.gpuFilterConfig.brightness == 0.7f })
    }

    @Test
    fun `duplicate deep-clones colour config and the copy is independent`() {
        val first = MediaClip("first", "First", "file:///first.mp4", 10_000L, trimEndMs = 10_000L, trackIndex = 0)
            .copy(gpuFilterConfig = GpuFilterConfig(saturation = 1.6f))
        val vm = viewModel().also {
            it._state.value = it.state.value.copy(
                project = Project("project", "Project", 10_000L, clips = listOf(first)),
                selectedClipId = first.id
            )
        }
        vm.duplicateClip(first.id)
        val clips = vm.state.value.project!!.clips
        val copy = clips.first { it.id != first.id }
        assertEquals(1.6f, copy.gpuFilterConfig.saturation, 0.001f)
        // Mutating the original must not affect the copy.
        vm.updateClip(first.id) { it.copy(gpuFilterConfig = it.gpuFilterConfig.copy(saturation = 0.2f)) }
        assertEquals(0.2f, vm.state.value.project!!.clips.first { it.id == first.id }.gpuFilterConfig.saturation, 0.001f)
        assertEquals(1.6f, vm.state.value.project!!.clips.first { it.id != first.id }.gpuFilterConfig.saturation, 0.001f)
    }

    @Test
    fun `colour panel on an overlay clip does not set colourTargetClipId (existing overlay path)`() {
        val overlay = MediaClip("ovl", "Overlay", "file:///ovl.mp4", 10_000L, trimEndMs = 10_000L, trackIndex = 1, type = ClipType.OVERLAY)
        val vm = viewModel().also {
            it._state.value = it.state.value.copy(
                project = Project("project", "Project", 10_000L, clips = listOf(overlay)),
                selectedClipId = overlay.id
            )
        }
        vm.openColourPanel(COLOUR_TAB_ADJUST)
        assertNull(vm.state.value.colourTargetClipId)
    }

    @Test
    fun `saved Shorts template id resolves to its filter and effect`() {
        val recipe = ShortsTemplateCatalog.templates.first()
        val vm = viewModel()
        vm.loadTransmissionTemplates()
        vm._state.value = vm.state.value.copy(
            project = Project(
                id = "shorts-project",
                name = "Shorts project",
                durationMs = recipe.targetDurationMs,
                lastTransmissionTemplateId = recipe.visualPresetId
            )
        )

        val savedTemplateId = checkNotNull(vm.state.value.project?.lastTransmissionTemplateId)
        val savedLook = checkNotNull(vm.transmissionTemplates.value.firstOrNull { it.id == savedTemplateId })
        vm.applyTransmissionTemplateInternal(savedLook, persistTemplateMetadata = false)

        assertEquals(recipe.filterId, vm.state.value.activeFilterId)
        assertEquals(recipe.filterIntensity, vm.state.value.filterIntensity, 0.0001f)
        assertEquals(recipe.fxPresetId, vm.state.value.activeFxId)
        assertEquals(recipe.fxIntensity, vm.state.value.fxIntensity, 0.0001f)
    }

    @Test
    fun `manual FX selection and sliders update the explicit project override`() {
        val vm = viewModel().also {
            it._state.value = it.state.value.copy(
                project = Project("fx-project", "FX project", 10_000L)
            )
        }

        vm.setActiveFx(FxPreset.HUE_CYCLE.id)
        vm.setFxIntensity(0.42f)
        vm.setFxSpeed(1.75f)

        assertEquals(FxPreset.HUE_CYCLE.id, vm.state.value.activeFxId)
        assertEquals(
            ProjectFxSettings(FxPreset.HUE_CYCLE.id, 0.42f, 1.75f),
            vm.state.value.project?.manualFxOverride
        )

        vm.selectFx(null, intensity = 0f)
        assertEquals(null, vm.state.value.project?.manualFxOverride?.effectId)
        assertEquals(0f, vm.state.value.project?.manualFxOverride?.intensity ?: -1f, 0f)

        vm.loadTransmissionTemplates()
        val template = vm.transmissionTemplates.value.first()
        vm.applyTransmissionTemplate(template.id)
        assertEquals(template.fxPresetId, vm.state.value.activeFxId)
        assertNull(vm.state.value.project?.manualFxOverride)
        assertEquals(template.id, vm.state.value.project?.lastTransmissionTemplateId)
    }

    @Test
    fun `setPlaybackSpeed coerces into allowed range`() {
        val vm = viewModel()
        vm.setPlaybackSpeed(100f)
        assertEquals(10f, vm.state.value.playbackSpeed, 0.001f)
        vm.setPlaybackSpeed(0.001f)
        assertEquals(0.1f, vm.state.value.playbackSpeed, 0.001f)
        vm.setPlaybackSpeed(1.5f)
        assertEquals(1.5f, vm.state.value.playbackSpeed, 0.001f)
    }

    @Test
    fun `audio track add undo and redo restore the full project and mixer state`() {
        val vm = viewModel()
        val clip = MediaClip("clip", "Clip", "file:///clip.mp4", 10_000L, trimEndMs = 10_000L)
        vm._state.value = vm.state.value.copy(
            project = Project("project", "Project", 10_000L, clips = listOf(clip)),
            durationMs = 10_000L
        )

        vm.addAudioTrack("Music", "file:///music.mp3", sourceDurationMs = 5_000L)
        val addedTrack = vm.state.value.project!!.audioTracks.single()
        assertEquals(listOf(addedTrack), vm.audio.value.tracks)

        vm.undo()
        assertTrue(vm.state.value.project!!.audioTracks.isEmpty())
        assertTrue(vm.audio.value.tracks.isEmpty())
        vm.redo()
        assertEquals(listOf(addedTrack), vm.state.value.project!!.audioTracks)
        assertEquals(listOf(addedTrack), vm.audio.value.tracks)
    }

    @Test
    fun `layer visibility undo and redo restore editor-only layer state`() {
        val vm = viewModel()
        val clip = MediaClip("clip", "Clip", "file:///clip.mp4", 10_000L, trimEndMs = 10_000L)
        vm._state.value = vm.state.value.copy(
            project = Project("project", "Project", 10_000L, clips = listOf(clip)),
            durationMs = 10_000L
        )

        vm.toggleVideoLayerVisibility(2)
        assertEquals(setOf(2), vm.state.value.hiddenVideoLayers)
        vm.undo()
        assertTrue(vm.state.value.hiddenVideoLayers.isEmpty())
        vm.redo()
        assertEquals(setOf(2), vm.state.value.hiddenVideoLayers)
    }

    @Test
    fun `text overlay add undo and redo restore the selected clip content`() {
        val vm = viewModel()
        val clip = MediaClip("clip", "Clip", "file:///clip.mp4", 10_000L, trimEndMs = 10_000L)
        vm._state.value = vm.state.value.copy(
            project = Project("project", "Project", 10_000L, clips = listOf(clip)),
            durationMs = 10_000L
        )

        vm.addTextOverlay("clip", text = "Title")
        assertEquals("Title", vm.state.value.project!!.clips.single().textOverlays.single().text)
        vm.undo()
        assertTrue(vm.state.value.project!!.clips.single().textOverlays.isEmpty())
        vm.redo()
        assertEquals("Title", vm.state.value.project!!.clips.single().textOverlays.single().text)
    }

    @Test
    fun `updateColorBrightness writes through to color state`() {
        val vm = viewModel()
        vm.updateColorBrightness(0.5f)
        assertEquals(0.5f, vm.color.value.brightness, 0.001f)
    }

    @Test
    fun `selectLut updates the selected LUT`() {
        val vm = viewModel()
        vm.selectLut("hollywood")
        assertEquals("hollywood", vm.color.value.selectedLut)
    }

    @Test
    fun `setFilterCategory and setActiveFilter update filter state`() {
        val vm = viewModel()
        vm.setFilterCategory("Cinematic")
        assertEquals("Cinematic", vm.state.value.filterCategory)
        vm.setActiveFilter("hollywood")
        assertEquals("hollywood", vm.state.value.activeFilterId)
    }

    @Test
    fun `filter category defaults to creator category and accepts legacy cinematic id`() {
        val vm = viewModel()
        assertEquals(EditorState.DEFAULT_FILTER_CATEGORY_ID, vm.state.value.filterCategory)

        vm.setFilterCategory("cinematic")
        assertEquals("cinematic", vm.state.value.filterCategory)
    }

    @Test
    fun `findNearestBeat returns timeMs when snapToBeat is disabled`() {
        val vm = viewModel()
        assertFalse(vm.state.value.snapToBeat)
        assertEquals(12345L, vm.findNearestBeat(12345L))
    }

    @Test
    fun `curve preview stays live and Done commits one undo step`() {
        val originalKeyframe = com.apexstudio.app.domain.model.Keyframe(
            id = "end", timeMs = 1_000L, scale = 1f,
            curve = com.apexstudio.app.domain.model.KeyframeCurve.BEZIER
        )
        val clip = MediaClip(
            "clip", "Clip", "file:///clip.mp4", 2_000L, trimEndMs = 2_000L,
            keyframes = com.apexstudio.app.domain.model.KeyframeTrack(listOf(
                com.apexstudio.app.domain.model.Keyframe("start", 0L, scale = 0f),
                originalKeyframe
            ))
        )
        val vm = viewModel().also {
            it._state.value = it.state.value.copy(
                project = Project("project", "Project", 2_000L, clips = listOf(clip)),
                durationMs = 2_000L
            )
        }
        val editedKeyframe = originalKeyframe.copy(
            bezierCp1X = 0.1f, bezierCp1Y = 0.9f,
            bezierCp2X = 0.3f, bezierCp2Y = 1.2f
        )

        vm.previewKeyframeCurve("clip", editedKeyframe.copy(bezierCp1X = 0.2f))
        assertTrue(vm.undoStack.isEmpty())
        assertEquals(0.2f, vm.state.value.project!!.clips.single().keyframes.keyframes.last().bezierCp1X!!, 0f)
        vm.previewKeyframeCurve("clip", editedKeyframe)
        vm.commitKeyframeCurve("clip", originalKeyframe, editedKeyframe)

        assertEquals(1, vm.undoStack.size)
        assertEquals(editedKeyframe, vm.state.value.project!!.clips.single().keyframes.keyframes.last())
        assertEquals(originalKeyframe, vm.undoStack.single().project.clips.single().keyframes.keyframes.last())
        val movedKeyframe = editedKeyframe.copy(timeMs = 1_200L)
        vm.moveKeyframe("clip", editedKeyframe.id, movedKeyframe.timeMs)
        assertEquals(movedKeyframe, vm.state.value.project!!.clips.single().keyframes.keyframes.last())
        assertEquals(movedKeyframe, vm.state.value.project!!.syncSharedTimeline().clips.single().keyframes.keyframes.last())
        assertEquals(2, vm.undoStack.size)
        vm.undo()
        assertEquals(editedKeyframe, vm.state.value.project!!.clips.single().keyframes.keyframes.last())
        assertEquals(1, vm.undoStack.size)
        vm.undo()
        assertEquals(originalKeyframe, vm.state.value.project!!.clips.single().keyframes.keyframes.last())
    }

    @Test
    fun `moving a video keyframe is undoable once and an unchanged move adds no history`() {
        val keyframe = com.apexstudio.app.domain.model.Keyframe(id = "end", timeMs = 1_000L, scale = 1f)
        val clip = MediaClip(
            "clip", "Clip", "file:///clip.mp4", 2_000L, trimEndMs = 2_000L,
            keyframes = com.apexstudio.app.domain.model.KeyframeTrack(listOf(keyframe))
        )
        val vm = viewModel().also {
            it._state.value = it.state.value.copy(
                project = Project("project", "Project", 2_000L, clips = listOf(clip)),
                durationMs = 2_000L
            )
        }

        vm.moveKeyframe("clip", keyframe.id, keyframe.timeMs)
        assertTrue(vm.undoStack.isEmpty())

        vm.moveKeyframe("clip", keyframe.id, 1_200L)
        assertEquals(1, vm.undoStack.size)
        assertTrue(vm.state.value.canUndo)
        assertEquals(1_200L, vm.state.value.project!!.clips.single().keyframes.keyframes.single().timeMs)

        vm.undo()
        assertEquals(keyframe, vm.state.value.project!!.clips.single().keyframes.keyframes.single())
        assertTrue(vm.undoStack.isEmpty())
    }

    @Test
    fun `transition application refuses a boundary whose overlap is clamped to zero`() {
        val first = MediaClip(
            "tiny-a", "Tiny A", "file:///tiny-a.mp4", 1L, trimStartMs = 0L, trimEndMs = 1L
        )
        val second = MediaClip(
            "tiny-b", "Tiny B", "file:///tiny-b.mp4", 1L, trimStartMs = 0L, trimEndMs = 1L
        )
        val vm = viewModel().also {
            it._state.value = it.state.value.copy(
                project = Project("project", "Project", 2L, clips = listOf(first, second)),
                durationMs = 2L
            )
        }

        vm.applyTransition(first.id, second.id, "cross_dissolve", 500L)

        assertTrue(vm.state.value.project!!.transitions.isEmpty())
        assertTrue(vm.undoStack.isEmpty())
    }
}
