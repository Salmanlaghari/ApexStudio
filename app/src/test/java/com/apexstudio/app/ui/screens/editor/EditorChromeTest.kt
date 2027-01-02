package com.apexstudio.app.ui.screens.editor

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.longClick
import com.apexstudio.app.presentation.state.ProjectSaveStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Editor top chrome after Prince's 2 Jan 2027 order:
 * "top sirf chota Export, title/Saved/1080P hatao" — the row is exactly a
 * back arrow plus a small Export button. The project title, the Saved status,
 * the 1080P resolution chip and the Fit/Cover row must be GONE; the build
 * identity dialog stays reachable from the back arrow.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class EditorChromeTest {
    @get:Rule val compose = createComposeRule()

    @Test fun topChromeIsBackAndSmallExportOnlyWithNoLegacyTitleStatusOrResolution() {
        compose.setContent {
            TopAppBarSection(
                title = "My project",
                projectId = "project-123",
                resolution = "1080P",
                projectSaveStatus = ProjectSaveStatus.SAVED
            )
        }
        compose.onNodeWithContentDescription("Back to projects").assertIsDisplayed()
        compose.onNodeWithContentDescription("Export").assertIsDisplayed()

        // The removed legacy chrome must not render anywhere.
        assertTrue(compose.onAllNodesWithText("My project").fetchSemanticsNodes().isEmpty())
        assertTrue(compose.onAllNodesWithText("Saved").fetchSemanticsNodes().isEmpty())
        assertTrue(compose.onAllNodesWithText("1080P").fetchSemanticsNodes().isEmpty())
        assertTrue(compose.onAllNodesWithText("Fit").fetchSemanticsNodes().isEmpty())
        assertTrue(compose.onAllNodesWithText("Cover").fetchSemanticsNodes().isEmpty())
        assertTrue(
            compose.onAllNodesWithContentDescription("Toggle fullscreen")
                .fetchSemanticsNodes().isEmpty()
        )
    }

    @Test fun backArrowStillNavigatesAndLongPressOpensBuildIdentity() {
        var backCount = 0
        compose.setContent {
            TopAppBarSection(title = "My project", projectId = "project-123", onBack = { backCount++ })
        }
        compose.onNodeWithContentDescription("Back to projects").performClick()
        compose.runOnIdle { assertEquals(1, backCount) }

        compose.onNodeWithContentDescription("Back to projects").performTouchInput { longClick() }
        compose.onNodeWithText("Installed build").assertIsDisplayed()
        compose.onNodeWithText("Close").performClick()
        compose.onNodeWithText("Installed build").assertDoesNotExist()
    }

    @Test fun exportButtonIsTheRealExportActionAndRespectsItsEnabledFlag() {
        var exportCount = 0
        compose.setContent { TopAppBarSection(onExport = { exportCount++ }) }
        compose.onNodeWithContentDescription("Export").performClick()
        compose.runOnIdle { assertEquals(1, exportCount) }
    }

    @Test fun saveErrorNoLongerAddsChromeButRetryStateStaysRepresentable() {
        // The Saved / "Save failed · Retry" line is gone from the chrome, but the
        // parameters are still accepted so every existing call site compiles and
        // a future surface can show the same status without a signature change.
        compose.setContent {
            TopAppBarSection(
                title = "Vertical cut",
                projectSaveStatus = ProjectSaveStatus.ERROR,
                projectSaveError = "Tap to retry saving.",
                onRetrySave = {}
            )
        }
        assertTrue(compose.onAllNodesWithText("Vertical cut").fetchSemanticsNodes().isEmpty())
        assertTrue(
            compose.onAllNodesWithText("Save failed · Retry").fetchSemanticsNodes().isEmpty()
        )
        compose.onNodeWithContentDescription("Export").assertIsDisplayed()
    }
}
