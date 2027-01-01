package com.apexstudio.app.presentation.viewmodel

import com.apexstudio.app.data.transition.TransitionApplyOptions
import com.apexstudio.app.data.transition.TransitionEngine
import com.apexstudio.app.data.gl.TransitionCompositeMath
import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.domain.model.Project
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Custom transition presets: save, persist/reload, apply by id, and delete
 * without breaking the junctions that already used the preset.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TransitionCustomPresetTest {

    private fun twoClipViewModel(): EditorViewModel {
        val vm = EditorViewModel()
        val first = MediaClip(
            id = "v1", name = "V1", uri = "file:///v1.mp4",
            durationMs = 10_000L, trimStartMs = 0L, trimEndMs = 10_000L
        )
        val second = MediaClip(
            id = "v2", name = "V2", uri = "file:///v2.mp4",
            durationMs = 10_000L, trimStartMs = 0L, trimEndMs = 10_000L
        )
        vm._state.value = vm.state.value.copy(
            project = Project("p", "P", 20_000L, clips = listOf(first, second))
        )
        return vm
    }

    @Test
    fun customPresetPersistsReloadsAppliesAndSurvivesDeletion() {
        val vm = twoClipViewModel()
        val id = vm.saveCustomTransitionPreset(
            name = "  Fast right  ",
            basePresetId = "wipe_left",
            durationMs = 250L,
            intensity = 0.5f,
            direction = "right"
        )
        assertNotNull(id)
        val saved = vm.state.value.project!!.customTransitions.single()
        assertEquals("Fast right", saved.name)
        assertEquals("wipe_left", saved.basePresetId)
        assertEquals(250L, saved.durationMs)
        assertEquals(0.5f, saved.intensity, 0f)
        assertEquals("right", saved.direction)

        // Simulate app restart: encode the project, then load it into a fresh VM.
        val reloaded = EditorViewModel()
        reloaded._state.value = reloaded.state.value.copy(
            project = Json.decodeFromString<Project>(Json.encodeToString(Project.serializer(), vm.state.value.project!!))
        )
        val reloadedFirst = reloaded.state.value.project!!.clips.first { it.id == "v1" }
        val reloadedSecond = reloaded.state.value.project!!.clips.first { it.id == "v2" }
        reloaded.applyTransition(
            reloadedFirst.id,
            reloadedSecond.id,
            TransitionApplyOptions(
                type = id!!,
                durationMs = 9_000L,
                intensity = 1f,
                direction = null
            )
        )
        val junction = reloaded.state.value.project!!.transitions.single()
        assertEquals("wipe_left", junction.type)
        assertEquals("right", junction.direction)
        assertEquals(250L, junction.durationMs)
        assertEquals(0.5f, junction.intensity, 0f)
        assertEquals(id, junction.customPresetId)

        val resolved = TransitionEngine.resolve(
            type = junction.type,
            durationMs = junction.durationMs,
            intensity = junction.intensity,
            direction = junction.direction,
            easing = null,
            customPresets = reloaded.state.value.project!!.customTransitions
        )!!
        assertEquals("wipe_right", resolved.effectiveTypeId)
        assertEquals(250L, resolved.durationMs)
        assertEquals(0.5f, resolved.intensity, 0f)
        val previewRequest = TransitionEngine.previewRequest(resolved, 2, 2)
        val exportRequest = TransitionEngine.exportRequest(resolved, 2, 2)
        assertEquals("custom apply remains resolvable for export", previewRequest.presetId, exportRequest.presetId)
        assertEquals(previewRequest.builtinTypeIndex, exportRequest.builtinTypeIndex)
        val outgoing = IntArray(4) { 0xFFFF0000.toInt() }
        val incoming = IntArray(4) { 0xFF0000FF.toInt() }
        val exportedPixels = TransitionCompositeMath.composite(
            outgoing,
            incoming,
            2,
            2,
            exportRequest.builtinTypeIndex!!,
            progress = 0.5f,
            globalAlpha = 1f,
            intensity = exportRequest.intensity
        )
        org.junit.Assert.assertTrue(
            "applied custom junction renders an intermediate export frame",
            exportedPixels.any { it != outgoing[0] && it != incoming[0] }
        )

        // Deleting the custom preset must not break the stored junction:
        // base + overrides are enough for preview and export.
        reloaded.deleteCustomTransitionPreset(id!!)
        assertNull(reloaded.state.value.project!!.customTransitions.firstOrNull { it.id == id })
        val withoutCustom = TransitionEngine.resolve(
            type = junction.type,
            durationMs = junction.durationMs,
            intensity = junction.intensity,
            direction = junction.direction,
            easing = null
        )!!
        assertEquals("wipe_right", withoutCustom.effectiveTypeId)
        assertEquals(250L, withoutCustom.durationMs)
        assertEquals(0.5f, withoutCustom.intensity, 0f)
    }

    @Test
    fun duplicateCustomNamesAreRejected() {
        val vm = twoClipViewModel()
        val id = vm.saveCustomTransitionPreset("Dup", "cross_dissolve", 500L, 1f, null)
        assertNotNull(id)
        assertNull(vm.saveCustomTransitionPreset("  dup ", "cross_dissolve", 500L, 1f, null))
    }

    @Test
    fun invalidCustomPresetInputsAreRejected() {
        val vm = twoClipViewModel()
        assertNull(vm.saveCustomTransitionPreset("Bad base", "does_not_exist", 500L, 1f, null))
        assertNull(vm.saveCustomTransitionPreset("Bad duration", "cross_dissolve", 10L, 1f, null))
        assertNull(vm.saveCustomTransitionPreset("", "cross_dissolve", 500L, 1f, null))
        assertNull(vm.saveCustomTransitionPreset("   ", "cross_dissolve", 500L, 1f, null))
    }
}
