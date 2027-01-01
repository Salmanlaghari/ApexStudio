package com.apexstudio.app.ui.screens.export

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.apexstudio.app.presentation.viewmodel.EditorViewModel
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w375dp-h830dp")
class StandaloneExportScreenTest {
    @get:Rule val compose = createComposeRule()

    @Test fun defaultStandaloneRouteInitializesTheRealExportEngine() {
        compose.setContent {
            ExportScreen(
                projectId = "export-engine-context-regression",
                onBack = {},
                onExport = {}
            )
        }

        compose.onNodeWithText("Engine unavailable").assertDoesNotExist()
        compose.onNodeWithText("Export isn't ready yet").assertDoesNotExist()
    }

    @Test fun standaloneExportKeepsTheVerticalSettingsPage() {
        var backCalls = 0
        compose.setContent {
            ExportScreen(
                projectId = "standalone-test",
                onBack = { backCalls++ },
                onExport = {},
                vm = EditorViewModel()
            )
        }

        compose.onNodeWithText("Ready to Export").assertIsDisplayed()
        compose.onNodeWithTag("export-ready-top-action").assertIsDisplayed()
        compose.onNodeWithTag("export-ready-back").assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(1, backCalls) }
        compose.onNodeWithText("EXPORT SETTINGS").assertIsDisplayed()
        compose.onNodeWithText("More export settings").performScrollTo().performClick()
        compose.onNodeWithText("Hide advanced settings").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("VIDEO SCOPE").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("EXPORT SCOPE").assertDoesNotExist()
    }

    @Test fun embeddedExportStacksItsSettingsCardsOnPortraitPhones() {
        compose.setContent {
            ExportScreen(
                projectId = "embedded-portrait-test",
                onBack = {},
                onExport = {},
                vm = EditorViewModel(),
                embedded = true
            )
        }

        compose.onNodeWithText("EXPORT SCOPE").assertIsDisplayed()
        compose.onNodeWithText("VIDEO OUTPUT").assertIsDisplayed()
        compose.onNodeWithText("ENCODING").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("EXPORT & SHARE").performScrollTo().assertIsDisplayed()
    }

    @Test fun standaloneAdvancedOutputChoicesExposeWrappedGroupsOnPortraitPhones() {
        compose.setContent {
            ExportScreen(
                projectId = "standalone-portrait-options-test",
                onBack = {},
                onExport = {},
                vm = EditorViewModel()
            )
        }

        compose.onNodeWithText("More export settings").performScrollTo().performClick()
        compose.onNodeWithTag("export-aspect-options").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("export-frame-rate-options").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("export-bitrate-options").performScrollTo().assertIsDisplayed()
    }
}
