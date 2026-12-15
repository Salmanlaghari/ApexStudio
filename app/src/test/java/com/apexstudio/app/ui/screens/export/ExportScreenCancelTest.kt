package com.apexstudio.app.ui.screens.export

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.semantics.SemanticsActions
import org.junit.Assert.assertTrue
import org.robolectric.annotation.GraphicsMode
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.apexstudio.app.presentation.viewmodel.EditorViewModel
import com.apexstudio.app.presentation.viewmodel.setSelectedResolution
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ExportScreenCancelTest {
    @get:Rule val compose = createComposeRule()

    @Test fun runningExportOffersAWorkingCancelAction() {
        val vm = EditorViewModel()
        vm._export.value = vm.export.value.copy(isExporting = true, progress = 0f)
        compose.setContent { ExportScreen(projectId = "p1", onBack = {}, onExport = {}, vm = vm) }
        compose.onNodeWithText("Cancel • Preparing export…").performClick()
        compose.runOnIdle { assertFalse(vm.export.value.isExporting) }
    }

    @Test fun resolutionSelectionKeepsEditorAndExportSettingsInSync() {
        val vm = EditorViewModel()
        val clip = com.apexstudio.app.domain.model.MediaClip("v", "Video", "file:///v.mp4", 5000L, trimEndMs = 5000L)
        vm._state.value = vm.state.value.copy(project = com.apexstudio.app.domain.model.Project("p1", "P", 5000L, clips = listOf(clip)), selectedClipId = clip.id)
        // This test exercises settings/UI only, never starts the stubbed encoder.
        vm._export.value = vm.export.value.copy(isExportEngineReady = true)
        compose.setContent { ExportScreen(projectId = "p1", onBack = {}, onExport = {}, vm = vm) }

        compose.onNodeWithText("Export now").assertIsDisplayed()
        compose.onNodeWithText("Export Complete").assertDoesNotExist()
        compose.onNodeWithTag("export-resolution-setting").performScrollTo().performClick()
        compose.onNodeWithText("4K").performClick()
        compose.runOnIdle {
            assertEquals("4K", vm.state.value.selectedResolution)
            assertEquals("4K", vm.export.value.settings.resolution)
        }
        compose.onNodeWithText("Export now").assertIsDisplayed()
    }

    @Test fun editorHeaderResolutionSelectionUpdatesExportSettings() {
        val vm = EditorViewModel()
        vm.setSelectedResolution("1440P")
        assertEquals("1440P", vm.state.value.selectedResolution)
        assertEquals("1440P", vm.export.value.settings.resolution)
    }
    @Test fun absentBackendDoesNotOfferAnEnabledVideoExportAction() {
        val vm = EditorViewModel()
        compose.setContent { ExportScreen(projectId = "p", onBack = {}, onExport = {}, vm = vm) }
        compose.onAllNodesWithText("Export isn't ready yet")[0].assertIsNotEnabled()
        compose.onNodeWithContentDescription("Export").assertDoesNotExist()
    }

    @Test fun emptyScopeCannotEnableTheExportHeaderOrFooter() {
        val vm = EditorViewModel()
        vm._export.value = vm.export.value.copy(isExportEngineReady = true)
        compose.setContent { ExportScreen(projectId = "p", onBack = {}, onExport = {}, vm = vm) }
        compose.runOnIdle {
            vm._state.value = vm.state.value.copy(project = null, selectedClipId = null)
            vm._export.value = vm.export.value.copy(isExportEngineReady = true)
        }
        compose.onNodeWithText("Select a clip to export").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Export").assertDoesNotExist()
    }

    @Test fun headerDispatchesTheSameRealControllerAsTheFooterNotNavigationOnly() {
        val vm = EditorViewModel()
        val clip = com.apexstudio.app.domain.model.MediaClip("v", "Video", "file:///v.mp4", 5000L, trimEndMs = 5000L)
        vm._state.value = vm.state.value.copy(project = com.apexstudio.app.domain.model.Project("p", "P", 5000L, clips = listOf(clip)), selectedClipId = clip.id)
        vm._export.value = vm.export.value.copy(isExportEngineReady = true)
        var navigationOnlyCalls = 0
        compose.setContent { ExportScreen(projectId = "p", onBack = {}, onExport = { navigationOnlyCalls++ }, vm = vm) }
        compose.onNodeWithText("Export now").performClick()
        compose.runOnIdle {
            assertEquals(0, navigationOnlyCalls)
            // The real controller rejects the deliberately uninitialized test engine.
            assertTrue(!vm.export.value.error.isNullOrBlank())
        }
    }

    @Test fun embeddedWholeProjectScopeOffers90And120Fps() {
        val vm = EditorViewModel()
        val clip = com.apexstudio.app.domain.model.MediaClip("v", "Video", "file:///v.mp4", 5000L, trimEndMs = 5000L)
        vm._state.value = vm.state.value.copy(
            project = com.apexstudio.app.domain.model.Project("p", "P", 5000L, clips = listOf(clip)),
            selectedClipId = clip.id
        )
        vm._export.value = vm.export.value.copy(
            isExportEngineReady = true,
            settings = vm.export.value.settings.copy(frameRate = 120)
        )
        compose.setContent {
            ExportScreen(projectId = "p", onBack = {}, onExport = {}, vm = vm, embedded = true)
        }

        compose.onNodeWithText("Whole project", substring = false).performClick()
        // Whole-project par bhi 90/120fps (Prince, 15 Dec 2026):
        // saved 120 normalize hokar 60 nahi hota.
        compose.runOnIdle { assertEquals(120, vm.export.value.settings.frameRate) }
        compose.onNodeWithText("90", substring = false).assertExists()
        compose.onNodeWithText("120", substring = false).assertExists()
    }

}
