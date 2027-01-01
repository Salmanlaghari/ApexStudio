package com.apexstudio.app.presentation.viewmodel

import com.apexstudio.app.data.filter.GpuFilterConfig
import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.domain.model.Project
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class EditorGpuFilterPerClipTest {

    private fun videoClip(id: String, name: String, config: GpuFilterConfig = GpuFilterConfig()) = MediaClip(
        id = id,
        name = name,
        uri = "file:///$id.mp4",
        type = ClipType.VIDEO,
        durationMs = 20_000L,
        trimEndMs = 20_000L,
        trackIndex = 0,
        gpuFilterConfig = config
    )

    private fun editor(vararg clips: MediaClip) = EditorViewModel().apply {
        _state.update {
            val duration = clips.map { it.durationMs }.maxOrNull() ?: 20_000L
            it.copy(
                project = Project(
                    id = "p",
                    name = "Project",
                    clips = clips.toList(),
                    durationMs = duration
                ),
                durationMs = duration,
                selectedClipId = clips.first().id
            )
        }
    }

    private fun filteredConfig() = GpuFilterConfig(
        filterPresetId = "cinema",
        filterIntensity = 0.8f,
        contrast = 1.2f
    )

    @Test
    fun openingGpuFilterPanelCapturesTargetClipId() {
        val a = videoClip("a", "A")
        val b = videoClip("b", "B")
        val vm = editor(a, b)

        vm.selectClip(b.id)
        vm.openGpuFilterPanel()

        assertEquals("panel must be bound to the selected clip", b.id, vm.state.value.gpuFilterTargetClipId)
        assertEquals(b.gpuFilterConfig, vm.state.value.activeGpuFilterConfig)
    }

    @Test
    fun setGpuFilterConfigWritesOnlyToCapturedTargetClip() {
        val a = videoClip("a", "A")
        val b = videoClip("b", "B")
        val vm = editor(a, b)

        // Panel opened on clip A.
        vm.openGpuFilterPanel()
        assertEquals(a.id, vm.state.value.gpuFilterTargetClipId)

        // User switches selection to B while the panel is still open on A.
        vm.selectClip(b.id)

        // Slider/config change must land on A (captured target), not B.
        vm.setGpuFilterConfig(filteredConfig())

        val updated = vm.state.value.project!!.clips.associate { it.id to it.gpuFilterConfig }
        assertEquals(filteredConfig(), updated["a"])
        assertEquals("clip B must be untouched by a filter applied to A", GpuFilterConfig(), updated["b"])
        assertEquals("panel config mirrors the captured target", filteredConfig(), vm.state.value.activeGpuFilterConfig)
    }

    @Test
    fun applyGpuFilterToSelectedClipAppliesOnlyToCapturedTarget() {
        val a = videoClip("a", "A")
        val b = videoClip("b", "B")
        val vm = editor(a, b)

        vm.openGpuFilterPanel() // target = A
        vm.selectClip(b.id) // switch selection, panel still bound to A
        vm.setGpuFilterConfig(filteredConfig())
        vm.applyGpuFilterToSelectedClip()

        val updated = vm.state.value.project!!.clips.associate { it.id to it.gpuFilterConfig }
        assertEquals(filteredConfig(), updated["a"])
        assertEquals(GpuFilterConfig(), updated["b"])
        assertFalse("panel must close after apply", vm.state.value.gpuFilterPanelOpen)
        assertNull("target binding must clear after apply", vm.state.value.gpuFilterTargetClipId)
    }

    @Test
    fun resetGpuFilterResetsOnlyCapturedTargetClip() {
        val a = videoClip("a", "A", filteredConfig())
        val b = videoClip("b", "B", filteredConfig())
        val vm = editor(a, b)

        vm.openGpuFilterPanel() // target = A
        vm.selectClip(b.id)
        vm.resetGpuFilter()

        val updated = vm.state.value.project!!.clips.associate { it.id to it.gpuFilterConfig }
        assertEquals("clip A must be reset", GpuFilterConfig(), updated["a"])
        assertEquals("clip B must keep its filter", filteredConfig(), updated["b"])
    }

    @Test
    fun applyGpuFilterProfilePresetWritesOnlyToCapturedTarget() {
        val a = videoClip("a", "A")
        val b = videoClip("b", "B")
        val vm = editor(a, b)

        vm.openGpuFilterPanel() // target = A
        vm.selectClip(b.id)
        vm.applyGpuFilterProfilePreset("profile_cinematic")

        val updated = vm.state.value.project!!.clips.associate { it.id to it.gpuFilterConfig }
        assertEquals("clip A must carry the profile", "profile_cinematic", updated["a"]!!.activeProfileId)
        assertEquals("clip B must be untouched", GpuFilterConfig(), updated["b"])
    }

    @Test
    fun undoRevertsPerClipFilter() {
        val a = videoClip("a", "A")
        val b = videoClip("b", "B")
        val vm = editor(a, b)

        vm.openGpuFilterPanel() // target = A, active config = A's default
        vm.pushUndo() // capture A = default before the grade
        vm.setGpuFilterConfig(filteredConfig())
        vm.applyGpuFilterToSelectedClip()
        assertTrue("an edit must arm undo", vm.state.value.canUndo)

        runBlocking { vm.undo().join() }

        val updated = vm.state.value.project!!.clips.associate { it.id to it.gpuFilterConfig }
        assertEquals("undo must restore A to default", GpuFilterConfig(), updated["a"])
        assertEquals("undo must not touch B", GpuFilterConfig(), updated["b"])
    }

    @Test
    fun splitClipDeepClonesFilterConfigPerHalf() {
        val source = videoClip("source", "Source", filteredConfig())
        val vm = editor(source)

        // Split the source into two halves.
        vm.splitClip(source.id, 10_000L)
        val clips = vm.state.value.project!!.clips
        assertEquals("split must produce two clips", 2, clips.size)

        val first = clips.single { it.id == source.id }
        val second = clips.single { it.id != source.id }

        // Each half must own a separate GpuFilterConfig instance.
        assertNotSame("split halves must not share the same filter config instance",
            first.gpuFilterConfig, second.gpuFilterConfig)
        // But both start with the same filter values.
        assertEquals(first.gpuFilterConfig, second.gpuFilterConfig)
        assertTrue("first half keeps the filter", first.gpuFilterConfig.filterPresetId == "cinema")
        assertTrue("second half keeps the filter", second.gpuFilterConfig.filterPresetId == "cinema")
    }

    @Test
    fun editingOneSplitHalfFilterDoesNotAffectTheOther() {
        val source = videoClip("source", "Source", filteredConfig())
        val vm = editor(source)

        vm.splitClip(source.id, 10_000L)
        val clips = vm.state.value.project!!.clips
        val first = clips.single { it.id == source.id }
        val second = clips.single { it.id != source.id }

        // Apply a different config to the first half only.
        vm.selectClip(first.id)
        vm.openGpuFilterPanel()
        vm.setGpuFilterConfig(GpuFilterConfig(filterPresetId = "mono", filterIntensity = 0.4f))

        val after = vm.state.value.project!!.clips
        val firstAfter = after.single { it.id == source.id }
        val secondAfter = after.single { it.id != source.id }

        assertEquals("mono", firstAfter.gpuFilterConfig.filterPresetId)
        assertEquals("cinema", secondAfter.gpuFilterConfig.filterPresetId)
        assertEquals(0.4f, firstAfter.gpuFilterConfig.filterIntensity, 0.001f)
        assertEquals(0.8f, secondAfter.gpuFilterConfig.filterIntensity, 0.001f)
    }

    @Test
    fun duplicateClipDeepClonesFilterConfigPerCopy() {
        val source = videoClip("source", "Source", filteredConfig())
        val vm = editor(source)

        vm.duplicateClip(source.id)
        val clips = vm.state.value.project!!.clips
        assertEquals("duplicate must produce two clips", 2, clips.size)

        val original = clips.single { it.id == source.id }
        val copy = clips.single { it.id != source.id }

        assertNotSame("duplicate and original must not share the same filter config instance",
            original.gpuFilterConfig, copy.gpuFilterConfig)
        assertEquals(original.gpuFilterConfig, copy.gpuFilterConfig)
    }

    @Test
    fun editingDuplicateFilterDoesNotAffectOriginal() {
        val source = videoClip("source", "Source", filteredConfig())
        val vm = editor(source)

        vm.duplicateClip(source.id)
        val clips = vm.state.value.project!!.clips
        val copyId = clips.single { it.id != source.id }.id

        vm.selectClip(copyId)
        vm.openGpuFilterPanel()
        vm.setGpuFilterConfig(GpuFilterConfig())

        val after = vm.state.value.project!!.clips
        val originalAfter = after.single { it.id == source.id }
        val copyAfter = after.single { it.id == copyId }

        assertEquals("cinema", originalAfter.gpuFilterConfig.filterPresetId)
        assertTrue("copy must be reset to default", copyAfter.gpuFilterConfig.isDefault)
    }

    @Test
    fun otherClipsUnchangedWhenFilterAppliedToOne() {
        val a = videoClip("a", "A")
        val b = videoClip("b", "B")
        val c = videoClip("c", "C")
        val vm = editor(a, b, c)

        vm.selectClip(b.id)
        vm.openGpuFilterPanel()
        vm.setGpuFilterConfig(filteredConfig())
        vm.applyGpuFilterToSelectedClip()

        val after = vm.state.value.project!!.clips.associate { it.id to it.gpuFilterConfig }
        assertEquals(filteredConfig(), after["b"])
        assertEquals(GpuFilterConfig(), after["a"])
        assertEquals(GpuFilterConfig(), after["c"])
    }

    @Test
    fun perClipFilterIntensityIsIndependent() {
        val a = videoClip("a", "A")
        val b = videoClip("b", "B")
        val vm = editor(a, b)

        // Panel opened on A, set a low intensity.
        vm.selectClip(a.id)
        vm.openGpuFilterPanel()
        vm.setGpuFilterConfig(GpuFilterConfig(filterPresetId = "cinema", filterIntensity = 0.3f))

        // Switch to B, panel retargets; set a high intensity.
        vm.selectClip(b.id)
        vm.openGpuFilterPanel()
        vm.setGpuFilterConfig(GpuFilterConfig(filterPresetId = "cinema", filterIntensity = 0.9f))

        val after = vm.state.value.project!!.clips.associate { it.id to it.gpuFilterConfig }
        assertEquals(0.3f, after["a"]!!.filterIntensity, 0.001f)
        assertEquals(0.9f, after["b"]!!.filterIntensity, 0.001f)
    }

    @Test
    fun setGpuFilterConfigDoesNotAffectUnselectedClipsWhenNoVideoTarget() {
        // Project with only an IMAGE clip — no video target for filter edits.
        val photo = MediaClip(
            id = "photo",
            name = "Photo",
            uri = "file:///photo.jpg",
            type = ClipType.IMAGE,
            durationMs = 20_000L,
            trimEndMs = 20_000L,
            trackIndex = 0,
            gpuFilterConfig = GpuFilterConfig()
        )
        val vm = editor(photo)

        vm.openGpuFilterPanel()
        // No video clip exists, so the panel has no target; changes are
        // reflected in the panel config but land on no clip.
        vm.setGpuFilterConfig(filteredConfig())

        val after = vm.state.value.project!!.clips.associate { it.id to it.gpuFilterConfig }
        assertEquals(GpuFilterConfig(), after["photo"])
    }
}
