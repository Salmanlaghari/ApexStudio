package com.apexstudio.app.ui.screens.editor

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.domain.model.Project
import com.apexstudio.app.presentation.viewmodel.EditorViewModel
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Uses the production transport/timeline wiring, not a drawn approval mockup. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w375dp-h830dp-mdpi")
class ScreenshotEditorCompositionTest {
    @get:Rule val compose = createComposeRule()
    private val clip = MediaClip("main", "42085.mp4", "file:///missing-test-video.mp4", 179_000L, 0L, 179_000L)

    private fun editor() = EditorViewModel().also { vm ->
        vm._state.value = vm.state.value.copy(
            project = Project("42085", "ApexStudio", 179_000L, clips = listOf(clip)),
            selectedClipId = clip.id,
            durationMs = 179_000L,
        )
    }

    private fun waitForToolbar(tag: String, hiddenTag: String? = null) {
        compose.waitUntil(5_000L) {
            val shown = compose.onAllNodesWithTag(tag).fetchSemanticsNodes().any { it.layoutInfo.isPlaced }
            val hidden = hiddenTag == null || compose.onAllNodesWithTag(hiddenTag)
                .fetchSemanticsNodes().none { it.layoutInfo.isPlaced }
            shown && hidden
        }
    }

    @Test fun playbackKeyframeToggleAndSelectedAnimationActionEditTheRealClip() {
        val vm = editor()
        val original = vm.state.value.project
        val picker = com.apexstudio.app.data.picker.MediaPickerHelper(androidx.test.core.app.ApplicationProvider.getApplicationContext())
        compose.setContent {
            val state by vm.state.collectAsState()
            Column(Modifier.requiredSize(375.dp, 830.dp)) {
                EditorTransportSection(state, vm, seekPlayerAndState = {}, onOpenAddMediaMenu = {})
                EditorBottomToolbarSection(state, vm, picker, onToggleTransformBox = {})
            }
        }
        compose.onNodeWithContentDescription("Add keyframe").assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(1, vm.state.value.project!!.clips.single().keyframes.keyframes.size) }
        compose.onNodeWithText("Animation").performScrollTo().performClick()
        compose.runOnIdle {
            assertTrue(vm.state.value.keyframePanelOpen)
            assertEquals(original!!.clips.single().uri, vm.state.value.project!!.clips.single().uri)
        }
    }

    @Test fun selectedVideoKeepsCleanTimelineAndNoPropertiesStrip() {
        val vm = editor()
        compose.setContent {
            val state by vm.state.collectAsState()
            Column(Modifier.requiredSize(375.dp, 400.dp)) {
                EditorTransportSection(state, vm, seekPlayerAndState = {}, onOpenAddMediaMenu = {})
            }
        }
        // Prince order (2 Jan 2027): the transport timecode readout is gone.
        compose.onNodeWithText("00:00:00 / 02:59:00").assertDoesNotExist()
        listOf("Animation", "Position", "Scale", "Rotation", "Opacity").forEach { compose.onNodeWithText(it).assertDoesNotExist() }
        compose.onNodeWithTag("timeline-header").assertDoesNotExist()
        compose.onNodeWithContentDescription("Add media").assertDoesNotExist()
        compose.onNodeWithContentDescription("Add video media").assertDoesNotExist()
        compose.onNodeWithTag("timeline-add-media").assertDoesNotExist()
        compose.onNodeWithTag("timeline-add-at-end").assertDoesNotExist()
        compose.onNodeWithTag("timeline-overflow").assertDoesNotExist()
        compose.onNodeWithContentDescription("Add Clip").assertDoesNotExist()
        compose.onNodeWithContentDescription("Add keyframe").assertIsDisplayed()
        val playback = compose.onNodeWithTag("editor-playback-controls", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val keyframe = compose.onNodeWithTag("playback-keyframe-button", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        assertTrue("Keyframe toggle is inside the fixed playback row", keyframe.top >= playback.top && keyframe.bottom <= playback.bottom)
        assertTrue("Keyframe action keeps a 44dp-tall touch target", keyframe.height >= 44f)
        val play = compose.onNodeWithContentDescription("Play playback").fetchSemanticsNode().boundsInRoot
        assertTrue("Play action keeps a comfortable phone touch target", play.width >= 44f && play.height >= 44f)
        val ruler = compose.onNodeWithTag("timeline-ruler", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val track = compose.onNodeWithContentDescription("Main video track").fetchSemanticsNode().boundsInRoot
        assertTrue("The ruler stays directly above the video track", ruler.bottom <= track.top && track.top - ruler.bottom < 12f)
        compose.onNodeWithTag("timeline-identity-rail", useUnmergedTree = true).assertDoesNotExist()
        assertEquals("The ruler and V1 track use the same full-width time origin", ruler.left, track.left, 1f)
        assertEquals("V1 filmstrip uses the reference visual height", 76f, track.height, 1f)
    }

    @Test fun mainToolbarMediaFlowRemainsAvailableAfterRemovingTimelineAddAction() {
        val vm = editor()
        var mediaRequested = 0
        val picker = com.apexstudio.app.data.picker.MediaPickerHelper(androidx.test.core.app.ApplicationProvider.getApplicationContext())
        compose.setContent {
            val state by vm.state.collectAsState()
            EditorBottomToolbarSection(state, vm, picker, onMedia = { mediaRequested++ }, onToggleTransformBox = {})
        }
        // T3: the clip bar owns the slot while a clip is selected; the
        // Media route is one back-step away on the primary bar.
        compose.onNodeWithContentDescription("Deselect").performClick()
        compose.onNodeWithText("Media").assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(1, mediaRequested) }
    }

    @Test fun mainToolbarMoreFlowRemainsAvailableForAdditionalTools() {
        val vm = editor()
        val picker = com.apexstudio.app.data.picker.MediaPickerHelper(androidx.test.core.app.ApplicationProvider.getApplicationContext())
        compose.setContent {
            val state by vm.state.collectAsState()
            EditorBottomToolbarSection(state, vm, picker, onToggleTransformBox = {})
        }

        // T3: More sits on the primary bar — back out of the clip bar first.
        compose.onNodeWithContentDescription("Deselect").performClick()
        waitForToolbar("editor_global_toolbar", "editor_clip_toolbar")
        compose.onNodeWithText("More").performScrollTo()
        compose.onNodeWithText("More").assertIsDisplayed().performClick()
        waitForToolbar("editor_more_toolbar", "editor_global_toolbar")
        // 17 Dec 2026 dedupe: Mega Pack already sits on the primary
        // bar, so More does not repeat it.
        compose.onNodeWithText("Mega Pack").assertDoesNotExist()
        // SFX no longer lives on the More bar; it is inside the Music
        // group sub-panel opened from the Music group button.
        compose.onNodeWithContentDescription("Back").performClick()
        waitForToolbar("editor_global_toolbar", "editor_more_toolbar")
        compose.onNodeWithText("Music").performClick()
        compose.onNodeWithTag("group-option-SFX").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("group-option-SFX").performScrollTo().performClick()
        // Back one level: Mega Pack dispatches from the primary bar.
        compose.onNodeWithText("Mega Pack").performScrollTo().performClick()
        compose.runOnIdle { assertTrue(vm.state.value.megaPackPanelOpen) }
    }
}
