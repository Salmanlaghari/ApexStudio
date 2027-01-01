package com.apexstudio.app.ui.screens.editor

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w320dp-h720dp")
class PlaybackFrameStepTest {
    @get:Rule val composeRule = createComposeRule()

    @Test fun frameStepButtonsReportDirectionAndTimecodeShowsFrames() {
        val steps = mutableListOf<Boolean>()
        composeRule.setContent {
            Column(Modifier.width(375.dp)) {
                PlaybackControlBar(
                    currentTimeMs = 1_500L,
                    durationMs = 5_000L,
                    canNavigate = true,
                    fps = 60,
                    showFrameStepButtons = true,
                    onStepFrame = { steps += it },
                )
            }
        }
        // 1.5s at 60fps is frame 30 of second 1; duration is exact.
        composeRule.onNodeWithTag("playback-timecode", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("00:01:30 / 00:05:00", substring = true).assertExists()
        composeRule.onNodeWithTag("previous-frame").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("next-frame").assertIsDisplayed().performClick()
        composeRule.runOnIdle { assertEquals(listOf(false, true), steps) }
    }

    @Test fun frameStepButtonsHiddenWhenSettingIsOff() {
        composeRule.setContent {
            Column(Modifier.width(320.dp)) {
                PlaybackControlBar(
                    currentTimeMs = 0L,
                    durationMs = 5_000L,
                    canNavigate = true,
                    fps = 30,
                    showFrameStepButtons = false,
                )
            }
        }
        composeRule.onNodeWithTag("previous-frame").assertDoesNotExist()
        composeRule.onNodeWithTag("next-frame").assertDoesNotExist()
        // The frame timecode still shows even with the buttons hidden.
        composeRule.onNodeWithTag("playback-timecode").assertIsDisplayed()
            .assertTextContains("00:00:00", substring = true)
    }

    @Test fun compactFrameStepControlsKeepAGapAt280Dp() {
        composeRule.setContent {
            Box(Modifier.width(280.dp)) {
                PlaybackControlBar(
                    canNavigate = true,
                    showFrameStepButtons = true,
                    onStepFrame = {}
                )
            }
        }
        val previous = composeRule.onNodeWithTag("previous-frame").fetchSemanticsNode().boundsInRoot
        val play = composeRule.onNodeWithContentDescription("Play playback").fetchSemanticsNode().boundsInRoot
        val next = composeRule.onNodeWithTag("next-frame").fetchSemanticsNode().boundsInRoot
        val nextClip = composeRule.onNodeWithContentDescription("Next clip boundary").fetchSemanticsNode().boundsInRoot
        val rightActions = composeRule.onNodeWithContentDescription("Toggle fullscreen").fetchSemanticsNode().boundsInRoot
        val bar = composeRule.onNodeWithTag("editor-playback-controls").fetchSemanticsNode().boundsInRoot
        assertTrue("frame-step controls stay within the 280dp bar", previous.left >= bar.left && rightActions.right <= bar.right)
        assertTrue("previous frame does not overlap the play control", previous.right <= play.left)
        assertTrue("next frame does not overlap the play control", play.right <= next.left)
        assertTrue("transport and right-side actions retain a visible gap", nextClip.right < rightActions.left)
    }
}
