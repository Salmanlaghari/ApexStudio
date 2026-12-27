package com.apexstudio.app.presentation.viewmodel

import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.domain.model.Keyframe
import com.apexstudio.app.domain.model.KeyframeCurve
import com.apexstudio.app.domain.model.KeyframeTrack
import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.domain.model.Project
import com.apexstudio.app.domain.model.TextOverlay
import com.apexstudio.app.domain.model.timeline.BeatZoomDirection
import com.apexstudio.app.domain.model.timeline.animationAt
import com.apexstudio.app.domain.model.timeline.sharedVideoClip
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PreviewAutoKeyframeTest {
    private fun clip(
        keyframes: KeyframeTrack = KeyframeTrack(),
        textOverlays: List<TextOverlay> = emptyList()
    ) = MediaClip(
        id = "clip",
        name = "Clip",
        uri = "file:///clip.mp4",
        durationMs = 10_000L,
        trimEndMs = 10_000L,
        type = ClipType.VIDEO,
        trackIndex = 0,
        keyframes = keyframes,
        textOverlays = textOverlays
    )

    private fun editor(clip: MediaClip) = EditorViewModel().also { vm ->
        vm._state.value = vm.state.value.copy(
            project = Project("project", "Project", 10_000L, fps = 60, clips = listOf(clip)),
            durationMs = 10_000L,
            selectedClipId = clip.id,
            bpm = 120,
            beatMarkersMs = emptyList()
        )
    }

    private fun EditorViewModel.projectClip() = state.value.project!!.clips.single()

    private fun EditorViewModel.textOverlay() =
        state.value.project!!.clips.single().textOverlays.single()

    @Test
    fun `preview pinch drag rotate auto keys the selected clip smoothly and undoes once`() {
        val vm = editor(clip())

        // First keyframe stays manual: gestures are a no-op on an empty track.
        assertFalse(vm.transformSelectedClipAtPlayhead(0.1f, 0f, 1.2f, 10f, persist = true))
        assertTrue(vm.projectClip().keyframes.keyframes.isEmpty())
        assertFalse(vm.state.value.canUndo)

        vm.seekTo(0L)
        assertTrue(vm.toggleKeyframeAtPlayheadForSelection())
        assertEquals(listOf(0L), vm.projectClip().keyframes.keyframes.map { it.timeMs })

        vm.seekTo(5_000L)
        vm.beginPreviewTransformGesture()
        assertTrue(vm.transformSelectedClipAtPlayhead(0.2f, -0.1f, 1.5f, 30f, persist = false))
        assertTrue(vm.transformSelectedClipAtPlayhead(0.1f, -0.1f, 1.2f, 15f, persist = false))
        assertTrue(vm.transformSelectedClipAtPlayhead(0f, 0f, 1f, 0f, persist = true))
        assertFalse(vm.previewTransformUndoArmed)

        val keys = vm.projectClip().keyframes.keyframes
        assertEquals(listOf(0L, 5_000L), keys.map { it.timeMs })
        val key = keys.last()
        assertEquals(0.3f, key.translateX, 0.0001f)
        assertEquals(-0.2f, key.translateY, 0.0001f)
        assertEquals(1.8f, key.scale, 0.0001f)
        assertEquals(45f, key.rotationDeg, 0.0001f)
        assertEquals(1f, key.opacity, 0.0001f)

        // Eased segment: smoothstep at 25% (not linear), same value on typed
        // and legacy tracks so preview and export sample one animation.
        val legacyQuarter = vm.projectClip().keyframes.interpolateAt(1_250L)
        val sharedQuarter = vm.state.value.project!!.sharedVideoClip("clip")!!.animationAt(1_250L)
        assertEquals(0.3f * 0.15625f, legacyQuarter.translateX, 0.001f)
        assertEquals(-0.2f * 0.15625f, legacyQuarter.translateY, 0.001f)
        assertEquals(1f + 0.8f * 0.15625f, legacyQuarter.scale, 0.001f)
        assertEquals(45f * 0.15625f, legacyQuarter.rotationDeg, 0.01f)
        assertEquals(legacyQuarter.translateX, sharedQuarter.position.x, 0.001f)
        assertEquals(legacyQuarter.translateY, sharedQuarter.position.y, 0.001f)
        assertEquals(legacyQuarter.scale, sharedQuarter.scale, 0.001f)
        assertEquals(legacyQuarter.rotationDeg, sharedQuarter.rotationDeg, 0.01f)

        // One gesture, one undo step: back to the manual first key.
        vm.undo()
        val restored = vm.projectClip().keyframes.keyframes
        assertEquals(listOf(0L), restored.map { it.timeMs })
        assertEquals(1f, restored.single().scale, 0.0001f)
        assertEquals(0f, restored.single().translateX, 0.0001f)
    }

    @Test
    fun `preview transform updates a nearby existing key instead of adding another`() {
        val vm = editor(clip(KeyframeTrack(listOf(Keyframe.identity(0L, "first")))))
        vm._state.value = vm.state.value.copy(selectedClipId = "clip")
        vm.seekTo(100L)
        vm.beginPreviewTransformGesture()
        assertTrue(vm.transformSelectedClipAtPlayhead(0f, 0f, 2f, 0f, persist = true))

        val keys = vm.projectClip().keyframes.keyframes
        assertEquals(listOf(0L), keys.map { it.timeMs })
        assertEquals(2f, keys.single().scale, 0.0001f)
    }

    @Test
    fun `text canvas gestures auto key with easing and one undo entry`() {
        val overlay = TextOverlay.of(
            id = "text-1", text = "Hello", x = 0.5f, y = 0.5f, sizeScale = 1f,
            rotationDeg = 0f, opacity = 1f, startMs = 0L, endMs = 10_000L
        )
        val originalOverlay = overlay
        val vm = editor(clip(textOverlays = listOf(overlay)))
        vm._state.value = vm.state.value.copy(selectedClipId = null, selectedTextOverlayId = "text-1")

        // Base (un-keyed) text moves directly without creating keyframes;
        // one drag is still one undo entry.
        vm.seekTo(1_000L)
        vm.beginPreviewTransformGesture()
        vm.transformTextOverlayAtPlayhead("clip", "text-1", 0.6f, 0.5f, 1f, 0f, persist = false)
        vm.transformTextOverlayAtPlayhead("clip", "text-1", 0.6f, 0.5f, 1f, 0f, persist = true)
        assertFalse(vm.previewTransformUndoArmed)
        assertTrue(vm.textOverlay().keyframes.keyframes.isEmpty())
        assertEquals(0.6f, vm.textOverlay().x, 0.0001f)
        vm.undo()
        assertEquals(0.5f, vm.textOverlay().x, 0.0001f)
        assertFalse(vm.state.value.canUndo)
        vm._state.value = vm.state.value.copy(selectedClipId = null, selectedTextOverlayId = "text-1")

        vm.seekTo(0L)
        assertTrue(vm.toggleKeyframeAtPlayheadForSelection())
        assertEquals(listOf(0L), vm.textOverlay().keyframes.keyframes.map { it.timeMs })

        vm.seekTo(5_000L)
        vm.beginPreviewTransformGesture()
        vm.transformTextOverlayAtPlayhead("clip", "text-1", 0.7f, 0.4f, 1.5f, 30f, persist = false)
        vm.transformTextOverlayAtPlayhead("clip", "text-1", 0.7f, 0.4f, 1.5f, 30f, persist = true)
        assertFalse(vm.previewTransformUndoArmed)

        val keys = vm.textOverlay().keyframes.keyframes
        assertEquals(listOf(0L, 5_000L), keys.map { it.timeMs })
        val key = keys.last()
        assertEquals(0.2f, key.translateX, 0.0001f)
        assertEquals(-0.1f, key.translateY, 0.0001f)
        assertEquals(1.5f, key.scale, 0.0001f)
        assertEquals(30f, key.rotationDeg, 0.0001f)
        if (key.timeMs != 2_800L) assertEquals(KeyframeCurve.BEZIER, key.curve) // final key has no outgoing segment; adapter stores LINEAR there
        val quarter = vm.textOverlay().keyframes.interpolateAt(1_250L)
        assertEquals(0.2f * 0.15625f, quarter.translateX, 0.001f)
        assertEquals(1f + 0.5f * 0.15625f, quarter.scale, 0.001f)

        // First undo removes the gesture key; second undo removes the manual key.
        vm.undo()
        assertEquals(listOf(0L), vm.textOverlay().keyframes.keyframes.map { it.timeMs })
        vm.undo()
        assertTrue(vm.textOverlay().keyframes.keyframes.isEmpty())
        assertEquals(originalOverlay.x, vm.textOverlay().x, 0.0001f)
        assertEquals(originalOverlay.y, vm.textOverlay().y, 0.0001f)
    }

    @Test
    fun `committing a text curve edit restores the pre-drag curve in one undo step`() {
        val overlay = TextOverlay.of(
            id = "text-1", text = "Hello", x = 0.5f, y = 0.5f, sizeScale = 1f,
            rotationDeg = 0f, opacity = 1f, startMs = 0L, endMs = 10_000L
        )
        val vm = editor(clip(textOverlays = listOf(overlay)))
        vm._state.value = vm.state.value.copy(selectedClipId = null, selectedTextOverlayId = "text-1")
        vm.seekTo(0L)
        assertTrue(vm.toggleKeyframeAtPlayheadForSelection())
        vm.seekTo(5_000L)
        vm.transformTextOverlayAtPlayhead("clip", "text-1", 0.7f, 0.4f, 1.5f, 30f, persist = true)

        val original = vm.textOverlay().keyframes.keyframes.last()
        assertEquals(KeyframeCurve.BEZIER, original.curve)
        val edited = original.copy(curve = KeyframeCurve.EASE_IN)

        // Graph drag previews live without history; commit records one entry.
        vm.previewTextKeyframeCurve("clip", "text-1", edited)
        assertEquals(KeyframeCurve.EASE_IN, vm.textOverlay().keyframes.keyframes.last().curve)
        vm.commitTextKeyframeCurve("clip", "text-1", original, edited)
        assertEquals(KeyframeCurve.EASE_IN, vm.textOverlay().keyframes.keyframes.last().curve)

        vm.undo()
        assertEquals(KeyframeCurve.BEZIER, vm.textOverlay().keyframes.keyframes.last().curve)
        assertEquals(0.2f, vm.textOverlay().keyframes.keyframes.last().translateX, 0.0001f)
    }

    @Test
    fun `beat sync zoom pulses the clip scale on the bpm grid and undoes once`() {
        val start = KeyframeTrack(listOf(Keyframe.identity(0L, "first")))
        val vm = editor(clip(start))
        vm.seekTo(0L)

        assertTrue(vm.applyBeatSyncZoom(BeatZoomDirection.ZOOM_IN))
        val keys = vm.projectClip().keyframes.keyframes
        assertTrue(keys.any { it.timeMs == 0L && kotlin.math.abs(it.scale - 1.12f) < 0.0001f })
        assertTrue(keys.any { it.timeMs == 300L && kotlin.math.abs(it.scale - 1f) < 0.0001f })
        assertTrue(keys.any { it.timeMs == 500L && kotlin.math.abs(it.scale - 1.12f) < 0.0001f })
        assertTrue(keys.any { it.timeMs == 10_000L && kotlin.math.abs(it.scale - 1.12f) < 0.0001f })

        val legacy = vm.projectClip().keyframes.interpolateAt(75L)
        val shared = vm.state.value.project!!.sharedVideoClip("clip")!!.animationAt(75L)
        assertEquals(1.12f - 0.12f * 0.15625f, legacy.scale, 0.001f)
        assertEquals(legacy.scale, shared.scale, 0.001f)

        vm.undo()
        val restored = vm.projectClip().keyframes.keyframes
        assertEquals(listOf(0L), restored.map { it.timeMs })
        assertEquals(1f, restored.single().scale, 0.0001f)
        assertFalse(vm.state.value.canUndo)
    }

    @Test
    fun `beat sync zoom out works on selected text using detected beats`() {
        val overlay = TextOverlay.of(
            id = "text-1", text = "Hello", x = 0.5f, y = 0.5f, sizeScale = 2f,
            rotationDeg = 10f, opacity = 1f, startMs = 1_000L, endMs = 3_000L
        )
        val vm = editor(clip(textOverlays = listOf(overlay)))
        vm._state.value = vm.state.value.copy(
            selectedClipId = null,
            selectedTextOverlayId = "text-1",
            beatMarkersMs = listOf(1_500L, 2_500L)
        )
        vm.seekTo(1_500L)

        assertTrue(vm.applyBeatSyncZoom(BeatZoomDirection.ZOOM_OUT))
        val keys = vm.textOverlay().keyframes.keyframes
        assertEquals(listOf(1_000L, 1_500L, 2_100L, 2_500L, 2_800L), keys.map { it.timeMs })
        assertEquals(1f, keys.first { it.timeMs == 1_000L }.scale, 0.0001f)
        assertEquals(0.88f, keys.first { it.timeMs == 1_500L }.scale, 0.0001f)
        assertEquals(1f, keys.first { it.timeMs == 2_100L }.scale, 0.0001f)
        assertEquals(0.88f, keys.first { it.timeMs == 2_500L }.scale, 0.0001f)
        assertEquals(1f, keys.first { it.timeMs == 2_800L }.scale, 0.0001f)
        // Generated keys are offsets: position / rotation / opacity stay put,
        // and the base overlay fields are untouched.
        keys.forEach { key ->
            assertEquals(0f, key.translateX, 0.0001f)
            assertEquals(0f, key.translateY, 0.0001f)
            assertEquals(0f, key.rotationDeg, 0.0001f)
            assertEquals(1f, key.opacity, 0.0001f)
            if (key.timeMs != 2_800L) assertEquals(KeyframeCurve.BEZIER, key.curve) // final key has no outgoing segment; adapter stores LINEAR there
        }
        assertEquals(2f, vm.textOverlay().sizeScale, 0.0001f)
        // 200 ms into the 500 ms pulse: smoothstep(0.4) = 0.352.
        val sampled = vm.textOverlay().keyframes.interpolateAt(1_200L)
        assertEquals(1f - 0.12f * 0.352f, sampled.scale, 0.002f)

        vm.undo()
        assertTrue(vm.textOverlay().keyframes.keyframes.isEmpty())
        assertFalse(vm.state.value.canUndo)
    }
}
