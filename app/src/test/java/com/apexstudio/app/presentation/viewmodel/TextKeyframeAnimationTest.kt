package com.apexstudio.app.presentation.viewmodel

import com.apexstudio.app.domain.model.Keyframe
import com.apexstudio.app.domain.model.KeyframeParam
import com.apexstudio.app.domain.model.KeyframeTrack
import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.domain.model.Project
import com.apexstudio.app.domain.model.TextOverlay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Proves the unified text keyframe system:
 *
 * text select -> keyframe at playhead -> playhead forward ->
 * drag/pinch/rotate text (auto-keyframe) -> play: text moves smoothly,
 * font size/scale, rotation and opacity animate.
 *
 * All writes target the single [TextOverlay.keyframes] track
 * (position/scale/rotation/opacity, clip-local values, project clock)
 * which the preview/export evaluator ([TextAnimEngine.keyframeState] /
 * [AnimatedTextOverlayView]) samples — so preview == export. */
class TextKeyframeAnimationTest {

    private fun clipWithText() = MediaClip(
        id = "c", name = "c", uri = "file:///c.mp4", durationMs = 20_000L,
        type = ClipType.VIDEO, trackIndex = 0, timelineOffsetMs = 0L,
        trimEndMs = 20_000L,
        textOverlays = listOf(textOverlay())
    )

    private fun textOverlay() = TextOverlay.of(
        id = "t", text = "Hi", x = 0.5f, y = 0.5f, sizeScale = 1f,
        rotationDeg = 0f, opacity = 1f, startMs = 0L, endMs = 20_000L
    )

    private fun editorVm() = EditorViewModel().also { vm ->
        vm._state.update {
            it.copy(project = Project(id = "p", name = "p", durationMs = 20_000L,
                clips = listOf(clipWithText())), durationMs = 20_000L)
        }
    }

    private fun overlayOf(vm: EditorViewModel) = vm.state.value.project!!
        .clips.single().textOverlays.single { it.id == "t" }

    @Test
    fun addKeyframeThenUpsertAtLaterPlayheadAnimatesPosition() {
        val vm = editorVm()
        // First keyframe is manual: add at t=0 sampling the current transform.
        vm.addTextKeyframeAt("c", "t", 0L)
        val kf0 = overlayOf(vm).keyframes.keyframes.single()
        assertEquals(0L, kf0.timeMs)
        assertEquals(0f, kf0.translateX, 0.001f)

        // Move playhead forward and nudge position -> auto-keyframe inserted.
        vm.upsertTextKeyframeParam("c", "t", 10_000L, KeyframeParam.TRANSLATE_X, 0.3f)

        val overlay = overlayOf(vm)
        val times = overlay.keyframes.keyframes.map { it.timeMs }.sorted()
        assertEquals(listOf(0L, 10_000L), times)

        // Midway between the two keyframes the text is half-way -> animates.
        val mid = overlay.keyframes.interpolateAt(5_000L)
        assertEquals(0.15f, mid.translateX, 0.001f)
        assertEquals(0.5f + 0.15f, overlay.x + mid.translateX, 0.001f)
    }

    @Test
    fun upsertKeyframeAnimsScaleRotationAndOpacity() {
        val vm = editorVm()
        vm.addTextKeyframeAt("c", "t", 0L)
        vm.upsertTextKeyframeParam("c", "t", 10_000L, KeyframeParam.SCALE, 1.8f)
        vm.upsertTextKeyframeParam("c", "t", 10_000L, KeyframeParam.ROTATION, 45f)
        vm.upsertTextKeyframeParam("c", "t", 10_000L, KeyframeParam.OPACITY, 0.2f)

        val overlay = overlayOf(vm)
        val last = overlay.keyframes.keyframes.last { it.timeMs == 10_000L }
        assertEquals(1.8f, last.scale, 0.001f)
        assertEquals(45f, last.rotationDeg, 0.001f)
        assertEquals(0.2f, last.opacity, 0.001f)

        // Midway: scale and rotation and opacity all interpolate.
        val mid = overlay.keyframes.interpolateAt(5_000L)
        assertEquals(1.4f, mid.scale, 0.001f)
        assertEquals(22.5f, mid.rotationDeg, 0.001f)
        assertEquals(0.6f, mid.opacity, 0.001f)
    }

    @Test
    fun firstKeyframeManualWhenTrackEmpty() {
        val vm = editorVm()
        // No keyframes yet -> upsert is a no-op (first key stays manual).
        vm.upsertTextKeyframeParam("c", "t", 5_000L, KeyframeParam.SCALE, 2f)
        assertTrue(overlayOf(vm).keyframes.keyframes.isEmpty())
    }

    @Test
    fun removingLastKeyframeLeavesStaticValue() {
        val vm = editorVm()
        vm.addTextKeyframeAt("c", "t", 0L)
        vm.upsertTextKeyframeParam("c", "t", 10_000L, KeyframeParam.TRANSLATE_X, 0.3f)
        assertEquals(2, overlayOf(vm).keyframes.keyframes.size)

        val firstId = overlayOf(vm).keyframes.keyframes.first { it.timeMs == 0L }.id
        val lastId = overlayOf(vm).keyframes.keyframes.first { it.timeMs == 10_000L }.id
        vm.removeTextKeyframe("c", "t", lastId)

        // Only one keyframe remains: sampling holds at that endpoint (static).
        val overlay = overlayOf(vm)
        assertEquals(1, overlay.keyframes.keyframes.size)
        assertEquals(0f, overlay.keyframes.interpolateAt(5_000L).translateX, 0.001f)
        assertEquals(0f, overlay.keyframes.interpolateAt(19_999L).translateX, 0.001f)
    }

    @Test
    fun clearingKeyframesLeavesStaticBaseFields() {
        val vm = editorVm()
        vm.addTextKeyframeAt("c", "t", 0L)
        vm.upsertTextKeyframeParam("c", "t", 10_000L, KeyframeParam.TRANSLATE_X, 0.3f)
        vm.clearTextKeyframes("c", "t")

        val overlay = overlayOf(vm)
        assertTrue(overlay.keyframes.keyframes.isEmpty())
        // No keyframes -> identity, static base values drive the render.
        assertEquals(0f, overlay.keyframes.interpolateAt(5_000L).translateX, 0.001f)
        assertEquals(1f, overlay.keyframes.interpolateAt(5_000L).scale, 0.001f)
        assertEquals(1f, overlay.keyframes.interpolateAt(5_000L).opacity, 0.001f)
    }
}
