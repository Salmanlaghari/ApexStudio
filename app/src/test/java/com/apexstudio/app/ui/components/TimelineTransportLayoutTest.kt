package com.apexstudio.app.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.apexstudio.app.ui.screens.editor.BottomTimelineActionRow
import com.apexstudio.app.ui.screens.editor.PlaybackControlBar
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w320dp-h720dp")
class TimelineTransportLayoutTest {
    @get:Rule val composeRule = createComposeRule()

    @Test fun compactTransportPreservesEveryCallbackOnNarrowScreens() {
        val calls = mutableListOf<String>()
        composeRule.setContent {
            Column(Modifier.width(320.dp)) {
                PlaybackControlBar(
                    onTogglePlay = { calls += "play" },
                    onToggleKeyframe = { calls += "keyframe" },
                    onFullscreenToggle = { calls += "fullscreen" },
                )
            }
        }
        composeRule.onAllNodesWithContentDescription("Undo").assertCountEquals(0)
        composeRule.onAllNodesWithContentDescription("Redo").assertCountEquals(0)
        listOf("Play playback", "Add keyframe", "Toggle fullscreen").forEach {
            composeRule.onNodeWithContentDescription(it).assertIsDisplayed().performClick()
        }
        composeRule.runOnIdle { assertEquals(listOf("play", "keyframe", "fullscreen"), calls) }
    }

    @Test fun removedUndoRedoStayAbsentAndKeyframeIsDisabledWhenUnavailable() {
        composeRule.setContent {
            PlaybackControlBar(canUndo = false, canRedo = false, canEditKeyframe = false)
        }
        composeRule.onAllNodesWithContentDescription("Undo").assertCountEquals(0)
        composeRule.onAllNodesWithContentDescription("Redo").assertCountEquals(0)
        composeRule.onNodeWithContentDescription("Keyframe editing unavailable").assertIsNotEnabled()
    }

    @Test fun selectedClipKeepsKeyframeVisibleButDisabledOutsideItsActiveRange() {
        var toggles = 0
        val reason = "Move the playhead inside the selected clip to add a keyframe"
        composeRule.setContent {
            Column(Modifier.width(320.dp)) {
                PlaybackControlBar(
                    canEditKeyframe = false,
                    onToggleKeyframe = { toggles += 1 },
                    showInlineKeyframe = true,
                    keyframeUnavailableDescription = reason,
                )
            }
        }

        composeRule.onNodeWithTag("playback-keyframe-button").assertIsDisplayed()
        composeRule.onNodeWithContentDescription(reason).assertIsNotEnabled()
        composeRule.runOnIdle { assertEquals(0, toggles) }
    }

    @Test fun noTimecodeChromeAndPlayStaysVisuallyCenteredAt320dp() {
        composeRule.setContent {
            Column(Modifier.width(320.dp)) {
                PlaybackControlBar(currentTimeMs = 1_000L, durationMs = 5_000L)
            }
        }
        composeRule.waitForIdle()
        // Prince order (2 Jan 2027): the transport row is Previous/Play/Next
        // plus side Keyframe + Fullscreen — the timecode readout is gone.
        composeRule.onNodeWithTag("playback-timecode").assertDoesNotExist()

        val bar = composeRule.onNodeWithTag("editor-playback-controls").fetchSemanticsNode().boundsInRoot
        val play = composeRule.onNodeWithContentDescription("Play playback").fetchSemanticsNode().boundsInRoot
        assertEquals("Play remains centered on a narrow phone", bar.center.x, play.center.x, 4f)
    }

    @Test fun precisionStripFits320dpAndPreservesNavigationAndZoom() {
        val calls = mutableListOf<String>()
        composeRule.setContent {
            Column(Modifier.width(320.dp)) {
                BottomTimelineActionRow(
                    hasKeyframeAtPlayhead = false, timelineZoom = 1f,
                    onToggleKeyframe = { calls += "add" }, onPrevKeyframe = { calls += "prev" },
                    onNextKeyframe = { calls += "next" }, onZoomIn = { calls += "in" },
                    onZoomOut = { calls += "out" },
                )
            }
        }
        listOf("Previous keyframe", "Add keyframe at playhead", "Next keyframe", "Zoom timeline out", "Zoom timeline in").forEach {
            composeRule.onNodeWithContentDescription(it).assertIsDisplayed().performClick()
        }
        composeRule.runOnIdle { assertEquals(listOf("prev", "add", "next", "out", "in"), calls) }
    }
}
