package com.apexstudio.app.ui.screens.editor

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.longClick
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Prince's 2 Jan 2027 chrome order removed the Fit / Cover / fullscreen row
 * from the top bar ("purana chrome (…Fit/Cover…) abhi bhi hai … title/Saved/
 * 1080P hatao"). The header must no longer render those segments, must not
 * crash when it is built with the legacy callbacks, and the fullscreen action
 * must stay reachable from the transport row's own button.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h800dp")
class PremiumViewModeBoxTest {
    @get:Rule val compose = createComposeRule()

    @Test fun headerNoLongerRendersFitCoverOrFullscreenSegments() {
        var coverToggles = 0
        var fullscreenToggles = 0
        compose.setContent {
            TopAppBarSection(
                isCoverMode = false,
                onToggleCoverMode = { coverToggles++ },
                onFullscreenToggle = { fullscreenToggles++ }
            )
        }

        listOf("Preview fit mode", "Preview cover mode", "Toggle fullscreen").forEach {
            assertTrue(
                "$it must be gone from the top chrome (Prince, 2 Jan 2027)",
                compose.onAllNodesWithContentDescription(it).fetchSemanticsNodes().isEmpty()
            )
        }
        compose.runOnIdle {
            assertEquals(0, coverToggles)
            assertEquals(0, fullscreenToggles)
        }
    }

    @Test fun fullscreenRemainsReachableFromTheTransportRow() {
        var fullscreenToggles = 0
        compose.setContent {
            PlaybackControlBar(onFullscreenToggle = { fullscreenToggles++ })
        }
        compose.onNodeWithContentDescription("Toggle fullscreen").assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(1, fullscreenToggles) }
    }

    @Test fun legacyFramingCallbacksAreStillAcceptedWithoutCrashing() {
        compose.setContent {
            TopAppBarSection(title = "Preview widths", isCoverMode = true, onToggleCoverMode = {})
        }
        compose.onNodeWithContentDescription("Back to projects").performTouchInput { longClick() }
        compose.runOnIdle { assertTrue(true) }
    }
}
