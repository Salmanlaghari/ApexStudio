package com.apexstudio.app.ui.screens.editor

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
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

/**
 * Prince order (2 Jan 2027): "beech Previous/Play/Next, side Keyframe icon +
 * Fullscreen, baqi kuch nahi" — the transport row must NOT render the old
 * timecode readout or the −1/+1 frame-step buttons, even when the legacy
 * parameters ask for them. The parameters stay accepted so callers compile.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w320dp-h720dp")
class PlaybackFrameStepTest {
    @get:Rule val composeRule = createComposeRule()

    @Test fun legacyFrameStepAndTimecodeParamsRenderNothingExtra() {
        composeRule.setContent {
            Column(Modifier.width(375.dp)) {
                PlaybackControlBar(
                    currentTimeMs = 1_500L,
                    durationMs = 5_000L,
                    canNavigate = true,
                    fps = 60,
                    showFrameStepButtons = true,
                    onStepFrame = {},
                )
            }
        }
        // The legacy timecode and frame-step controls are gone from the row.
        composeRule.onNodeWithTag("playback-timecode", useUnmergedTree = true).assertDoesNotExist()
        composeRule.onNodeWithTag("previous-frame").assertDoesNotExist()
        composeRule.onNodeWithTag("next-frame").assertDoesNotExist()
        // The required controls are all present.
        composeRule.onNodeWithContentDescription("Play playback").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Previous clip boundary").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Next clip boundary").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Toggle fullscreen").assertIsDisplayed()
    }

    @Test fun transportCallbacksStillFireWithoutTheLegacyControls() {
        val calls = mutableListOf<String>()
        composeRule.setContent {
            Column(Modifier.width(320.dp)) {
                PlaybackControlBar(
                    currentTimeMs = 0L,
                    durationMs = 5_000L,
                    canNavigate = true,
                    fps = 30,
                    showFrameStepButtons = false,
                    onTogglePlay = { calls += "play" },
                    onPrevious = { calls += "previous" },
                    onNext = { calls += "next" },
                    onFullscreenToggle = { calls += "fullscreen" },
                )
            }
        }
        composeRule.onNodeWithContentDescription("Previous clip boundary").performClick()
        composeRule.onNodeWithContentDescription("Play playback").performClick()
        composeRule.onNodeWithContentDescription("Next clip boundary").performClick()
        composeRule.onNodeWithContentDescription("Toggle fullscreen").performClick()
        composeRule.runOnIdle {
            assertEquals(listOf("previous", "play", "next", "fullscreen"), calls)
        }
    }

    @Test fun transportFitsANarrowPhoneWithoutOverlap() {
        composeRule.setContent {
            Box(Modifier.width(280.dp)) {
                PlaybackControlBar(
                    canNavigate = true,
                    showFrameStepButtons = true,
                    onStepFrame = {}
                )
            }
        }
        val previous = composeRule.onNodeWithContentDescription("Previous clip boundary").fetchSemanticsNode().boundsInRoot
        val play = composeRule.onNodeWithContentDescription("Play playback").fetchSemanticsNode().boundsInRoot
        val next = composeRule.onNodeWithContentDescription("Next clip boundary").fetchSemanticsNode().boundsInRoot
        val rightActions = composeRule.onNodeWithContentDescription("Toggle fullscreen").fetchSemanticsNode().boundsInRoot
        val bar = composeRule.onNodeWithTag("editor-playback-controls").fetchSemanticsNode().boundsInRoot
        assertTrue("transport stays within the 280dp bar", previous.left >= bar.left && rightActions.right <= bar.right)
        assertTrue("previous does not overlap the play control", previous.right <= play.left)
        assertTrue("play does not overlap next", play.right <= next.left)
        assertTrue("transport and right-side actions retain a visible gap", next.right < rightActions.left)
    }
}
