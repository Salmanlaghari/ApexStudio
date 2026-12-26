package com.apexstudio.app.presentation.viewmodel

import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.domain.model.KeyframeParam
import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.domain.model.Project
import com.apexstudio.app.domain.model.TextOverlay
import kotlinx.coroutines.flow.update
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TextKeyframeAnimationTest {

    private fun clipWithText() = MediaClip(
        id = "c", name = "c", uri = "file:///c.mp4", durationMs = 20_000L,
        type = ClipType.VIDEO, trackIndex = 0, timelineOffsetMs = 0L,
        trimEndMs = 20_000L,
        textOverlays = listOf(
            TextOverlay.of(
                id = "t", text = "Hi", x = 0.5f, y = 0.5f, sizeScale = 1f,
                rotationDeg = 0f, opacity = 1f, startMs = 2_000L, endMs = 12_000L
            )
        )
    )

    private fun editorVm() = EditorViewModel().also { vm ->
        vm._state.update {
            it.copy(
                project = Project(
                    id = "p", name = "p", durationMs = 20_000L,
                    clips = listOf(clipWithText())
                ),
                durationMs = 20_000L
            )
        }
    }

    private fun overlayOf(vm: EditorViewModel) =
        vm.state.value.project!!.clips.single().textOverlays.single { it.id == "t" }

    @Test
    fun addKeyframeThenUpsertAtLaterPlayheadAnimatesPosition() {
        val vm = editorVm()
        vm.addTextKeyframeAt("c", "t", 2_000L)
        vm.upsertTextKeyframeParam("c", "t", 12_000L, KeyframeParam.TRANSLATE_X, 0.3f)
        val overlay = overlayOf(vm)
        assertEquals(listOf(2_000L, 12_000L), overlay.keyframes.keyframes.map { it.timeMs })
        val mid = overlay.keyframes.interpolateAt(7_000L)
        assertEquals(0.15f, mid.translateX, 0.001f)
    }

    @Test
    fun upsertKeyframeAnimsScaleRotationAndOpacity() {
        val vm = editorVm()
        vm.addTextKeyframeAt("c", "t", 2_000L)
        vm.upsertTextKeyframeParam("c", "t", 12_000L, KeyframeParam.SCALE, 1.8f)
        vm.upsertTextKeyframeParam("c", "t", 12_000L, KeyframeParam.ROTATION, 45f)
        vm.upsertTextKeyframeParam("c", "t", 12_000L, KeyframeParam.OPACITY, 0.2f)
        val mid = overlayOf(vm).keyframes.interpolateAt(7_000L)
        assertEquals(1.4f, mid.scale, 0.001f)
        assertEquals(22.5f, mid.rotationDeg, 0.001f)
        assertEquals(0.6f, mid.opacity, 0.001f)
    }

    @Test
    fun updateTextKeyframeClampsTimeWithoutOverwritingSiblings() {
        val vm = editorVm()
        vm.addTextKeyframeAt("c", "t", 2_000L)
        vm.upsertTextKeyframeParam("c", "t", 8_000L, KeyframeParam.TRANSLATE_X, 0.4f)
        val firstId = overlayOf(vm).keyframes.keyframes.first().id
        // Attempt to drag past overlay end (12_000ms) -> clamped to 12_000ms, sibling preserved.
        vm.updateTextKeyframe("c", "t", firstId) { it.copy(timeMs = 99_000L) }
        val kfs = overlayOf(vm).keyframes.keyframes
        assertEquals(2, kfs.size)
        assertEquals(listOf(8_000L, 12_000L), kfs.map { it.timeMs })
    }

    @Test
    fun updateTextKeyframeRejectsDuplicateTimestamp() {
        val vm = editorVm()
        vm.addTextKeyframeAt("c", "t", 2_000L)
        vm.upsertTextKeyframeParam("c", "t", 8_000L, KeyframeParam.TRANSLATE_X, 0.4f)
        val before = overlayOf(vm).keyframes.keyframes
        val firstId = before.first().id

        vm.updateTextKeyframe("c", "t", firstId) { it.copy(timeMs = 8_000L) }

        val after = overlayOf(vm).keyframes.keyframes
        assertEquals(before.map { it.timeMs }, after.map { it.timeMs })
        assertEquals(before.map { it.translateX }, after.map { it.translateX })
    }

    @Test
    fun firstKeyframeManualWhenTrackEmpty() {
        val vm = editorVm()
        vm.upsertTextKeyframeParam("c", "t", 5_000L, KeyframeParam.SCALE, 2f)
        assertTrue(overlayOf(vm).keyframes.keyframes.isEmpty())
    }

    @Test
    fun removingLastOrClearingKeyframesLeavesStaticValue() {
        val vm = editorVm()
        vm.addTextKeyframeAt("c", "t", 2_000L)
        vm.upsertTextKeyframeParam("c", "t", 12_000L, KeyframeParam.TRANSLATE_X, 0.3f)
        val lastId = overlayOf(vm).keyframes.keyframes.last().id
        vm.removeTextKeyframe("c", "t", lastId)
        assertEquals(1, overlayOf(vm).keyframes.keyframes.size)
        assertEquals(0f, overlayOf(vm).keyframes.interpolateAt(7_000L).translateX, 0.001f)
        vm.clearTextKeyframes("c", "t")
        assertTrue(overlayOf(vm).keyframes.keyframes.isEmpty())
        assertEquals(1f, overlayOf(vm).keyframes.interpolateAt(7_000L).scale, 0.001f)
    }
}
