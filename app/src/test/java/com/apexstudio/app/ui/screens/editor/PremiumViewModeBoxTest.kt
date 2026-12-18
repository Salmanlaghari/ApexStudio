package com.apexstudio.app.ui.screens.editor

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h800dp")
class PremiumViewModeBoxTest {
    @get:Rule val compose = createComposeRule()

    @Test fun fitTapWhenAlreadyFitDoesNotToggleAndCoverTapWhenFitTogglesOnce() {
        var coverToggles = 0
        var fullscreenToggles = 0
        compose.setContent {
            TopAppBarSection(
                isCoverMode = false,
                onToggleCoverMode = { coverToggles++ },
                onFullscreenToggle = { fullscreenToggles++ }
            )
        }

        compose.onNodeWithContentDescription("Preview fit mode").performClick()
        compose.runOnIdle { assertEquals(0, coverToggles) }

        compose.onNodeWithContentDescription("Preview cover mode").performClick()
        compose.runOnIdle { assertEquals(1, coverToggles) }

        compose.onNodeWithContentDescription("Toggle fullscreen").performClick()
        compose.runOnIdle { assertEquals(1, fullscreenToggles) }
    }

    @Test fun coverTapWhenAlreadyCoverDoesNotToggleAndFitTapWhenCoverTogglesOnce() {
        var coverToggles = 0
        compose.setContent {
            TopAppBarSection(
                isCoverMode = true,
                onToggleCoverMode = { coverToggles++ }
            )
        }

        compose.onNodeWithContentDescription("Preview cover mode").performClick()
        compose.runOnIdle { assertEquals(0, coverToggles) }

        compose.onNodeWithContentDescription("Preview fit mode").performClick()
        compose.runOnIdle { assertEquals(1, coverToggles) }
    }

    @Test fun viewModeBoxSegmentsAreDisplayedInDefaultHeader() {
        compose.setContent {
            TopAppBarSection(title = "Preview widths")
        }

        compose.onNodeWithContentDescription("Preview fit mode").assertIsDisplayed()
        compose.onNodeWithContentDescription("Preview cover mode").assertIsDisplayed()
        compose.onNodeWithContentDescription("Toggle fullscreen").assertIsDisplayed()
    }

    @Test fun longClickingFitSegmentIsNotAHandlerCrash() {
        compose.setContent {
            TopAppBarSection(
                isCoverMode = false,
                onToggleCoverMode = { }
            )
        }

        compose.onNodeWithContentDescription("Preview fit mode").performTouchInput { longClick() }
        compose.runOnIdle { assertTrue(true) }
    }
}
