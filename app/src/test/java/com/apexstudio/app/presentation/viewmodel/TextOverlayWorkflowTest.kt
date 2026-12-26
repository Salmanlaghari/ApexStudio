package com.apexstudio.app.presentation.viewmodel

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.domain.model.Keyframe
import com.apexstudio.app.domain.model.KeyframeTrack
import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.domain.model.Project
import com.apexstudio.app.domain.model.TextKeyframe
import com.apexstudio.app.domain.model.TextOverlay
import com.apexstudio.app.ui.components.mapProjectTextLayers
import com.apexstudio.app.ui.screens.editor.AnimatedTextOverlayView
import com.apexstudio.app.ui.screens.editor.ScreenWordingObjects
import kotlinx.coroutines.flow.update
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TextOverlayWorkflowTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun newTextDefaultsToShortWindowNotFullVideo() {
        // Prince (11 Dec): new text spanned 0:00-5:36 by default.
        val clip = MediaClip(
            id = "main", name = "Main video", uri = "file:///main.mp4",
            durationMs = 336_000L, trimEndMs = 336_000L, type = ClipType.VIDEO
        )
        val vm = EditorViewModel().apply {
            _state.update { it.copy(
                project = Project("p", "P", 336_000L, clips = listOf(clip)),
                selectedClipId = clip.id, durationMs = 336_000L
            ) }
        }
        vm.addTextOverlay(clip.id, text = "Mentioned")
        var overlay = vm.state.value.project!!.clips.single().textOverlays.single()
        assertEquals(0L, overlay.startMs)
        assertEquals(4_000L, overlay.endMs)

        vm.setSelectedTextOverlayDuration(10_000L)
        overlay = vm.state.value.project!!.clips.single().textOverlays.single()
        assertEquals(10_000L, overlay.endMs - overlay.startMs)

        // Full video only as an explicit choice.
        vm.setSelectedTextOverlayDuration(null)
        overlay = vm.state.value.project!!.clips.single().textOverlays.single()
        assertEquals(0L, overlay.startMs)
        assertEquals(336_000L, overlay.endMs)
    }

    @Test
    fun createEditStyleMoveFeedsPreviewAndTimelineFromTheSameOverlay() {
        val clip = MediaClip(
            id = "main",
            name = "Main video",
            uri = "file:///main.mp4",
            durationMs = 10_000L,
            trimEndMs = 10_000L,
            type = ClipType.VIDEO
        )
        val vm = EditorViewModel().apply {
            _state.update { it.copy(
                project = Project("text-workflow", "Text workflow", 10_000L, clips = listOf(clip)),
                selectedClipId = clip.id,
                durationMs = 10_000L
            ) }
        }

        vm.addTextOverlay(clip.id, text = "First draft")
        val textId = vm.state.value.selectedTextOverlayId!!
        vm.setTextOverlayText(clip.id, textId, "Edited caption")
        vm.setTextOverlayStyle(clip.id, textId, isBold = true, isItalic = true)
        vm.setTextOverlaySize(clip.id, textId, 1.4f)
        vm.moveTextOverlay(clip.id, textId, dx = 0.15f, dy = 0.2f)

        val savedClip = vm.state.value.project!!.clips.single()
        val overlay = savedClip.textOverlays.single()
        assertEquals("Edited caption", overlay.text)
        assertTrue(overlay.isBold && overlay.isItalic)
        assertEquals(1.4f, overlay.sizeScale, 0.001f)
        assertEquals(0.65f, overlay.x, 0.001f)
        assertEquals(0.55f, overlay.y, 0.001f)
        assertEquals(textId, vm.state.value.selectedTextOverlayId)

        val timelineLayers = mapProjectTextLayers(
            clips = vm.state.value.project!!.clips,
            overlays = vm.state.value.project!!.clips.flatMap { it.textOverlays },
            ownerByOverlayId = mapOf(overlay.id to clip.id)
        )
        assertEquals(1, timelineLayers.size)
        assertEquals(clip.id, timelineLayers.single().ownerClipId)
        assertEquals("Edited caption", timelineLayers.single().overlay.text)

        compose.setContent {
            Box(Modifier.size(360.dp, 640.dp)) {
                ScreenWordingObjects(
                    stickers = emptyList(),
                    textOverlays = listOf(overlay),
                    coverText = null,
                    coverTextStyle = null,
                    selectedTextOverlayId = overlay.id,
                    currentTimeMs = 0L,
                    isPlaying = false,
                    onTransformTextOverlay = { _, _, _, _, _, _ -> },
                    onTextOverlayTextChange = { _, _ -> },
                    onDeleteTextOverlay = {},
                    modifier = Modifier.size(360.dp, 640.dp)
                )
            }
        }
        compose.onNodeWithText("Edited caption").assertIsDisplayed()
        // CapCut-style selection handles (Prince device feedback
        // 11 Dec 2026): delete / edit / rotate / resize on the box.
        compose.onAllNodesWithContentDescription("Delete text").assertCountEquals(1)
        compose.onAllNodesWithContentDescription("Edit text").assertCountEquals(1)
        compose.onAllNodesWithContentDescription("Rotate text").assertCountEquals(1)
        compose.onAllNodesWithContentDescription("Resize text").assertCountEquals(1)
    }

    @Test
    fun firstTapOnWordsSelectsAndOpensInlineKeyboardEditing() {
        // Prince (20 Dec 2026), CapCut flow: ONE tap on the text
        // selects it AND opens inline keyboard editing — no big
        // panel first, no second tap. Rotate/resize handles stay
        // live while typing; delete/edit handles hide.
        val selected = mutableStateOf(false)
        var selectCalls = 0
        compose.setContent {
            Box(Modifier.size(360.dp, 640.dp)) {
                AnimatedTextOverlayView(
                    overlay = TextOverlay(id = "tap-edit", text = "Tap me"),
                    isSelected = selected.value,
                    containerWidth = 360.dp,
                    containerHeight = 640.dp,
                    currentTimeMs = 0L,
                    isPlaying = false,
                    onSelect = {
                        selectCalls++
                        selected.value = true
                    },
                    onTextChange = {},
                    onDelete = {}
                )
            }
        }

        compose.onNodeWithText("Tap me").performClick()
        compose.waitForIdle()

        assertEquals(1, selectCalls)
        // Inline editor is up (words still shown, now editable) and
        // the finger handles for size/angle remain available.
        compose.onNodeWithText("Tap me").assertIsDisplayed()
        compose.onAllNodesWithContentDescription("Rotate text").assertCountEquals(1)
        compose.onAllNodesWithContentDescription("Resize text").assertCountEquals(1)
        compose.onAllNodesWithContentDescription("Edit text").assertCountEquals(0)
        compose.onAllNodesWithContentDescription("Delete text").assertCountEquals(0)
    }

    @Test
    fun largeTitleAutoFitsOnOneLineInNarrowPreview() {
        val titleLayouts = mutableListOf<TextLayoutResult>()
        compose.setContent {
            Box(Modifier.size(160.dp, 320.dp)) {
                AnimatedTextOverlayView(
                    overlay = TextOverlay(id = "mum-title", text = "Mum", sizeScale = 4f),
                    isSelected = false,
                    containerWidth = 160.dp,
                    containerHeight = 320.dp,
                    currentTimeMs = 0L,
                    isPlaying = false,
                    onSelect = {},
                )
            }
        }

        compose.onNodeWithText("Mum").performSemanticsAction(SemanticsActions.GetTextLayoutResult) { getResult ->
            assertTrue(getResult(titleLayouts))
        }

        assertEquals(1, titleLayouts.size)
        assertEquals(1, titleLayouts.single().lineCount)
        assertFalse(titleLayouts.single().didOverflowWidth)
    }

    @Test
    fun userSizeScaleUpdatesPreviewTextSizeLinearly() {
        val sizeScale = mutableStateOf(1f)
        compose.setContent {
            Box(Modifier.size(640.dp, 320.dp)) {
                key(sizeScale.value) {
                    AnimatedTextOverlayView(
                        overlay = TextOverlay(id = "scaled-title", text = "Mum", sizeScale = sizeScale.value),
                        isSelected = false,
                        containerWidth = 640.dp,
                        containerHeight = 320.dp,
                        currentTimeMs = 0L,
                        isPlaying = false,
                        onSelect = {},
                        )
                }
            }
        }

        fun measuredFontSizeSp(): Float {
            val layouts = mutableListOf<TextLayoutResult>()
            compose.onNodeWithText("Mum").performSemanticsAction(SemanticsActions.GetTextLayoutResult) { getResult ->
                assertTrue(getResult(layouts))
            }
            return layouts.single().layoutInput.style.fontSize.value
        }

        val baseFontSize = measuredFontSizeSp()
        compose.runOnIdle { sizeScale.value = 2f }
        compose.waitForIdle()
        val doubledFontSize = measuredFontSizeSp()

        assertEquals(2f, doubledFontSize / baseFontSize, 0.01f)
    }

    @Test
    fun addedAndDuplicatedTextTitlesUseDistinctAnchors() {
        val clip = MediaClip(
            id = "main",
            name = "Main video",
            uri = "file:///main.mp4",
            durationMs = 10_000L,
            trimEndMs = 10_000L,
            type = ClipType.VIDEO
        )
        val vm = EditorViewModel().apply {
            _state.update { it.copy(
                project = Project("text-placement", "Text placement", 10_000L, clips = listOf(clip)),
                selectedClipId = clip.id,
                durationMs = 10_000L
            ) }
        }

        vm.addTextOverlay(clip.id, text = "First")
        val first = vm.state.value.project!!.clips.single().textOverlays.single()
        vm.addTextOverlay(clip.id, text = "Second")
        val second = vm.state.value.project!!.clips.single().textOverlays.last()
        vm.duplicateTextOverlay(clip.id, first.id)
        val duplicate = vm.state.value.project!!.clips.single().textOverlays.last()

        fun distanceSquared(a: TextOverlay, b: TextOverlay): Float {
            val dx = a.x - b.x
            val dy = a.y - b.y
            return dx * dx + dy * dy
        }
        assertTrue("second title should not start directly on top of the first", distanceSquared(first, second) >= 0.09f)
        assertTrue("duplicated title should be visibly separated from the first", distanceSquared(first, duplicate) >= 0.09f)
        assertTrue("duplicated title should be visibly separated from the second", distanceSquared(second, duplicate) >= 0.09f)
    }
    @Test
    fun canvasTransformWritesEffectiveValuesToBaseAndKeyframes() {
        val clip = MediaClip(
            id = "main",
            name = "Main video",
            uri = "file:///main.mp4",
            durationMs = 10_000L,
            trimEndMs = 10_000L,
            type = ClipType.VIDEO,
            textOverlays = listOf(
                TextOverlay(id = "plain", text = "Plain", x = 0.5f, y = 0.5f),
                TextOverlay(
                    id = "keyed", text = "Keyed", x = 0.5f, y = 0.5f, sizeScale = 2f,
                    keyframes = KeyframeTrack(listOf(
                        Keyframe(id = "k1", timeMs = 0L, translateX = 0.1f, scale = 1.5f, opacity = 0.8f)
                    ))
                )
            )
        )
        val vm = EditorViewModel().apply {
            _state.update { it.copy(
                project = Project("text-transform", "Text transform", 10_000L, clips = listOf(clip)),
                selectedClipId = clip.id,
                durationMs = 10_000L
            ) }
        }

        // No keyframes: base fields take the effective transform,
        // clamped/normalised to the export-honoured ranges.
        vm.transformTextOverlayAtPlayhead(clip.id, "plain", 0.2f, 0.8f, 99f, 370f, persist = false)
        val plain = vm.state.value.project!!.clips.single().textOverlays.first { it.id == "plain" }
        assertEquals(0.2f, plain.x, 0.0001f)
        assertEquals(0.8f, plain.y, 0.0001f)
        assertEquals(12f, plain.sizeScale, 0.0001f)
        assertEquals(10f, plain.rotationDeg, 0.0001f)

        // Keyframed: base fields stay, the playhead keyframe offsets
        // compose back to exactly the effective values, and opacity
        // is preserved (no visibility pop on release).
        vm.transformTextOverlayAtPlayhead(clip.id, "keyed", 0.7f, 0.3f, 3f, 45f, persist = true)
        val keyed = vm.state.value.project!!.clips.single().textOverlays.first { it.id == "keyed" }
        assertEquals(0.5f, keyed.x, 0.0001f)
        assertEquals(2f, keyed.sizeScale, 0.0001f)
        val kf = keyed.keyframes.keyframes.single()
        assertEquals(0.7f, keyed.x + kf.translateX, 0.0001f)
        assertEquals(0.3f, keyed.y + kf.translateY, 0.0001f)
        assertEquals(3f, keyed.sizeScale * kf.scale, 0.0001f)
        assertEquals(45f, keyed.rotationDeg + kf.rotationDeg, 0.0001f)
        assertEquals(0.8f, kf.opacity, 0.0001f)
    }

    @Test
    fun canvasTransformUpdatesClipLocalTextKeyframeInsteadOfIgnoredBaseValues() {
        val original = TextOverlay(
            id = "text-keyed",
            text = "Keyed",
            x = 0.4f,
            y = 0.5f,
            sizeScale = 1.5f,
            rotationDeg = 15f,
            textKeyframes = listOf(
                TextKeyframe(
                    id = "text-k1",
                    timeMs = 0L,
                    x = 0.4f,
                    y = 0.5f,
                    sizeScale = 1.5f,
                    rotationDeg = 15f,
                    opacity = 0.6f
                )
            )
        )
        val clip = MediaClip(
            id = "main", name = "Main video", uri = "file:///main.mp4",
            durationMs = 10_000L, trimEndMs = 10_000L, type = ClipType.VIDEO,
            textOverlays = listOf(original)
        )
        val vm = EditorViewModel().apply {
            _state.update { it.copy(
                project = Project("text-keyframe-transform", "Text keyframe transform", 10_000L, clips = listOf(clip)),
                selectedClipId = clip.id,
                durationMs = 10_000L
            ) }
        }

        vm.transformTextOverlayAtPlayhead(
            clip.id, original.id, 0.7f, 0.3f, 2.5f, 45f, persist = false
        )

        val updated = vm.state.value.project!!.clips.single().textOverlays.single()
        assertEquals(original.x, updated.x, 0.0001f)
        assertEquals(original.y, updated.y, 0.0001f)
        assertEquals(original.sizeScale, updated.sizeScale, 0.0001f)
        assertEquals(original.rotationDeg, updated.rotationDeg, 0.0001f)
        val keyframe = updated.textKeyframes.single()
        assertEquals(0.7f, keyframe.x, 0.0001f)
        assertEquals(0.3f, keyframe.y, 0.0001f)
        assertEquals(2.5f, keyframe.sizeScale, 0.0001f)
        assertEquals(45f, keyframe.rotationDeg, 0.0001f)
        assertEquals(0.6f, keyframe.opacity, 0.0001f)
    }

    @Test
    fun inlineTextEditSavesOnDeselectAndDone() {
        val textChanges = mutableListOf<String>()
        val isSelected = mutableStateOf(true)
        compose.setContent {
            Box(Modifier.size(360.dp, 640.dp)) {
                AnimatedTextOverlayView(
                    overlay = TextOverlay(id = "text-1", text = "Text"),
                    isSelected = isSelected.value,
                    containerWidth = 360.dp,
                    containerHeight = 640.dp,
                    currentTimeMs = 0L,
                    isPlaying = false,
                    onSelect = {},
                    onTextChange = { textChanges.add(it) },
                    onDelete = {}
                )
            }
        }
        compose.waitForIdle()
        compose.onNodeWithText("Text").performTextReplacement("BEWAFAI SANAM")
        compose.waitForIdle()
        compose.onNodeWithText("BEWAFAI SANAM").performImeAction()
        compose.waitForIdle()
        isSelected.value = false
        compose.waitForIdle()
        assertTrue(textChanges.contains("BEWAFAI SANAM"))
    }
}
