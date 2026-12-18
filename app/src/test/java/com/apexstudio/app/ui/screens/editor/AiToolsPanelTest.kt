package com.apexstudio.app.ui.screens.editor

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.apexstudio.app.data.aireport.AiContentReportReason
import com.apexstudio.app.data.aireport.AiContentReportTarget
import com.apexstudio.app.presentation.viewmodel.AiContentReportUiState
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AiToolsPanelTest {
    @get:Rule val compose = createComposeRule()

    // Deterministic clock: these panels contain infinite/shimmer
    // animations, so auto-advancing waitForIdle in setContent never
    // idles (AppNotIdleException, 60s per test). Freeze the main clock;
    // assertions and gestures still run, time only moves explicitly.
    @Before fun freezeMainClock() { compose.mainClock.autoAdvance = false }

    private val inventory = listOf(
        card("SMART_TRIM", "Smart trim suggestions"),
        card("SCENE_ANALYSIS", "Scene detection"),
        card("SUBTITLES", "Auto captions"),
        card("WORD_TIMED_SUBTITLES", "Word-timed captions"),
        card("ONNX_UPSCALING", "Video enhancement"),
        card("FACE_BLUR", "Face blur"),
        card("ONNX_STYLE_TRANSFER", "Artistic style transfer")
    )

    @Test
    fun showsOneCurrentVideoTargetAndOnlyFourDistinctSupportedActions() {
        var reviewOpens = 0
        var captionsOpens = 0
        var backgroundOpens = 0
        var upscaleOpens = 0
        compose.setContent { MaterialTheme {
            AiToolsPanel(
                tools = inventory,
                message = "Availability checked",
                targetVideoName = "interview-take-02.mp4",
                onClose = {},
                onOpenLocalAnalysis = { reviewOpens++ },
                onOpenCaptions = { captionsOpens++ },
                onOpenBackgroundReplace = { backgroundOpens++ },
                onOpenVideoUpscale = { upscaleOpens++ },
                reportTarget = null,
                reportState = AiContentReportUiState(),
                onSubmitReport = { _, _ -> },
                onClearReportFeedback = {}
            )
        } }

        compose.onNodeWithText("AI video tools").assertExists()
        compose.onNodeWithText("Target video").assertExists()
        compose.onNodeWithText("interview-take-02.mp4").assertExists()
        compose.onNodeWithTag("ai_action_review").assertIsEnabled()
        compose.onNodeWithTag("ai_action_captions").assertIsEnabled()
        compose.onNodeWithTag("ai_action_background").assertIsEnabled()
        compose.onNodeWithTag("ai_action_upscale").assertIsEnabled()
        compose.onAllNodesWithText("Review suggestions").assertCountEquals(1)
        compose.onAllNodesWithText("Captions").assertCountEquals(1)
        compose.onAllNodesWithText("Background replace").assertCountEquals(1)
        compose.onAllNodesWithText("Upscale video").assertCountEquals(1)
        compose.onNodeWithText("Video effects & titles").assertDoesNotExist()
        compose.onNodeWithText("Smart trim suggestions").assertDoesNotExist()
        compose.onNodeWithText("Word-timed captions").assertDoesNotExist()
        compose.onNodeWithText("Artistic style transfer").assertDoesNotExist()

        compose.onNodeWithTag("ai_action_review").activateVisibleControl()
        compose.onNodeWithTag("ai_action_captions").activateVisibleControl()
        compose.onNodeWithTag("ai_action_background").activateVisibleControl()
        compose.onNodeWithTag("ai_action_upscale").activateVisibleControl()
        compose.runOnIdle {
            assertEquals(1, reviewOpens)
            assertEquals(1, captionsOpens)
            assertEquals(1, backgroundOpens)
            assertEquals(1, upscaleOpens)
        }
    }

    @Test
    fun actionsStayDisabledUntilAProjectMainTrackVideoIsSelected() {
        compose.setContent { MaterialTheme {
            AiToolsPanel(
                tools = inventory,
                message = "",
                targetVideoName = null,
                onClose = {},
                onOpenLocalAnalysis = {},
                onOpenCaptions = {},
                onOpenBackgroundReplace = {},
                onOpenVideoUpscale = {},
                reportTarget = null,
                reportState = AiContentReportUiState(),
                onSubmitReport = { _, _ -> },
                onClearReportFeedback = {}
            )
        } }

        compose.onNodeWithText("Select a main-track video on the timeline").assertExists()
        compose.onNodeWithText("Photos and overlays are not supported here; actions stay disabled until a main-track video is selected.").assertExists()
        compose.onNodeWithTag("ai_action_review").assertIsNotEnabled()
        compose.onNodeWithTag("ai_action_review").assert(
            SemanticsMatcher.expectValue(
                SemanticsProperties.StateDescription,
                "Select a main-track video to enable this action"
            )
        )
        compose.onNodeWithTag("ai_action_captions").assertIsNotEnabled()
        compose.onNodeWithTag("ai_action_background").assertIsNotEnabled()
        compose.onNodeWithTag("ai_action_upscale").assertIsNotEnabled()
    }

    @Test
    fun missingRouteIsNotRenderedAsAnAction() {
        compose.setContent { MaterialTheme {
            AiToolsPanel(
                tools = inventory,
                message = "",
                targetVideoName = "main.mp4",
                onClose = {},
                onOpenLocalAnalysis = {},
                reportTarget = null,
                reportState = AiContentReportUiState(),
                onSubmitReport = { _, _ -> },
                onClearReportFeedback = {}
            )
        } }

        compose.onNodeWithText("Review suggestions").assertExists()
        compose.onNodeWithText("Captions").assertDoesNotExist()
        compose.onNodeWithText("Background replace").assertDoesNotExist()
        compose.onNodeWithText("Upscale video").assertDoesNotExist()
    }

    @Test
    fun availabilityDetailsFocusOnProjectRoutesWithoutListingFutureFeatures() {
        compose.setContent { MaterialTheme {
            AiToolsPanel(
                tools = inventory,
                message = "Availability checked",
                targetVideoName = "main.mp4",
                onClose = {},
                reportTarget = null,
                reportState = AiContentReportUiState(),
                onSubmitReport = { _, _ -> },
                onClearReportFeedback = {}
            )
        } }
        compose.onNodeWithContentDescription("AI availability details").activateVisibleControl()
        compose.onNodeWithText("AI processing availability").assertExists()
        compose.onNodeWithText(AI_PROTECTED_BLOCKER).assertExists()
        compose.onNodeWithText("Only actions shown above have complete routes into the current project video. Model availability alone does not make an editing feature ready.").assertExists()
        compose.onNodeWithText("Availability checked").assertExists()
        compose.onNodeWithText("catalog/model entries", substring = true).assertDoesNotExist()
        compose.onNodeWithText("Artistic style transfer", substring = true).assertDoesNotExist()
        compose.onNodeWithText("pose overlay", substring = true).assertDoesNotExist()
    }

    @Test
    fun downloadIconOpensExplicitModelChooserWithoutEnablingAI() {
        var requests = 0
        compose.setContent { MaterialTheme {
            AiToolsPanel(
                tools = inventory,
                message = "",
                targetVideoName = null,
                onClose = {},
                onOpenLocalAnalysis = {},
                onOpenDownloads = { requests++ },
                reportTarget = null,
                reportState = AiContentReportUiState(),
                onSubmitReport = { _, _ -> },
                onClearReportFeedback = {}
            )
        } }
        compose.onNodeWithContentDescription("Optional AI features").activateVisibleControl()
        compose.runOnIdle { assertEquals(1, requests) }
        compose.onNodeWithTag("ai_action_review").assertIsNotEnabled()
    }

    @Test
    fun unavailableEmailUsesReportStateForLocalSaveConfirmation() {
        var submitted: AiContentReportReason? = null
        val reportState = mutableStateOf(AiContentReportUiState())
        val target = AiContentReportTarget("project", "clip", "VIDEO")
        compose.setContent { MaterialTheme {
            AiToolsPanel(
                tools = inventory, message = "", onClose = {}, reportTarget = target,
                reportState = reportState.value, onSubmitReport = { _, reason ->
                    submitted = reason
                    reportState.value = AiContentReportUiState(isSaving = true, message = "Saving report on this device…")
                },
                onClearReportFeedback = {}, onComposeReport = { _, _ -> false }
            )
        } }
        compose.onNodeWithText("Flag AI content").activateVisibleControl()
        compose.onNodeWithText("Hateful content").activateVisibleControl()
        compose.onNodeWithText("Open email draft").activateVisibleControl()
        compose.runOnIdle { assertEquals(AiContentReportReason.HATEFUL, submitted) }
        compose.onNodeWithText("Saving report on this device…").assertExists()
        compose.onNodeWithText("Saving local flag…").assertExists()
        compose.onNodeWithText("Saved locally — not sent").assertDoesNotExist()

        compose.runOnIdle {
            reportState.value = AiContentReportUiState(
                message = "Saved on this device. It was not sent to the developer.",
                saved = true
            )
        }
        compose.onNodeWithText("Saved on this device. It was not sent to the developer.").assertExists()
        compose.onNodeWithText("Saved locally — not sent").assertExists()
        compose.onNodeWithText("Cancel").activateVisibleControl()
        compose.onNodeWithText("Saved on this device. It was not sent to the developer.").assertExists()
    }

    @Test
    fun emailDraftIsNotClaimedAsSubmittedAndDoesNotSaveLocalFlag() {
        var drafts = 0
        var localFlags = 0
        val target = AiContentReportTarget("project", "clip", "VIDEO")
        compose.setContent { MaterialTheme {
            AiToolsPanel(
                tools = inventory, message = "", onClose = {}, reportTarget = target,
                reportState = AiContentReportUiState(), onSubmitReport = { _, _ -> localFlags++ },
                onClearReportFeedback = {}, onComposeReport = { receivedTarget, reason ->
                    assertEquals(target, receivedTarget)
                    assertEquals(AiContentReportReason.VIOLENT, reason)
                    drafts++
                    true
                }
            )
        } }
        compose.onNodeWithText("Flag AI content").activateVisibleControl()
        compose.onNodeWithText("Violent content").activateVisibleControl()
        compose.onNodeWithText("Open email draft").activateVisibleControl()
        compose.runOnIdle { assertEquals(1, drafts); assertEquals(0, localFlags) }
        compose.onNodeWithText("delivery has not been confirmed", substring = true).assertExists()
        compose.onNodeWithText("Report / Suggestions: laghariprince2@gmail.com", substring = true).assertExists()
    }

    @Test
    fun staleReportTargetDoesNotOpenEmailOrRetargetLocalFlag() {
        var drafts = 0
        var localFlags = 0
        val target = AiContentReportTarget("project", "clip", "VIDEO")
        compose.setContent { MaterialTheme {
            AiToolsPanel(
                tools = inventory, message = "", onClose = {}, reportTarget = target,
                reportState = AiContentReportUiState(),
                onSubmitReport = { _, _ -> localFlags++ },
                onClearReportFeedback = {},
                isReportTargetCurrent = { false },
                onComposeReport = { _, _ -> drafts++; true }
            )
        } }
        compose.onNodeWithText("Flag AI content").activateVisibleControl()
        compose.onNodeWithText("Hateful content").activateVisibleControl()
        compose.onNodeWithText("Open email draft").activateVisibleControl()

        compose.runOnIdle { assertEquals(0, drafts); assertEquals(0, localFlags) }
        compose.onNodeWithText("This report target is no longer in the current project. Nothing was submitted; reopen the report for a current clip.").assertExists()
    }

    @Test
    fun reportModalKeepsTheTargetCapturedWhenItWasOpened() {
        val originalTarget = AiContentReportTarget("project", "clip-a", "VIDEO")
        val newSelection = AiContentReportTarget("project", "clip-b", "VIDEO")
        val activeTarget = mutableStateOf(originalTarget)
        var emailTarget: AiContentReportTarget? = null
        compose.setContent { MaterialTheme {
            AiToolsPanel(
                tools = inventory, message = "", onClose = {}, reportTarget = activeTarget.value,
                reportState = AiContentReportUiState(), onSubmitReport = { _, _ -> },
                onClearReportFeedback = {}, isReportTargetCurrent = { it == originalTarget },
                onComposeReport = { target, _ -> emailTarget = target; true }
            )
        } }
        compose.onNodeWithText("Flag AI content").activateVisibleControl()
        compose.runOnIdle { activeTarget.value = newSelection }
        compose.onNodeWithText("Hateful content").activateVisibleControl()
        compose.onNodeWithText("Open email draft").activateVisibleControl()

        compose.runOnIdle { assertEquals(originalTarget, emailTarget) }
    }

    @Test
    fun reportStateFailureIsShownWithoutClaimingTheTargetChanged() {
        val reportState = mutableStateOf(AiContentReportUiState())
        val target = AiContentReportTarget("project", "clip", "VIDEO")
        compose.setContent { MaterialTheme {
            AiToolsPanel(
                tools = inventory, message = "", onClose = {}, reportTarget = target,
                reportState = reportState.value,
                onSubmitReport = { _, _ ->
                    reportState.value = AiContentReportUiState(message = "Could not save the report on this device.")
                },
                onClearReportFeedback = {}, onComposeReport = { _, _ -> false }
            )
        } }
        compose.onNodeWithText("Flag AI content").activateVisibleControl()
        compose.onNodeWithText("Hateful content").activateVisibleControl()
        compose.onNodeWithText("Open email draft").activateVisibleControl()

        compose.onNodeWithText("Could not save the report on this device.").assertExists()
        compose.onNodeWithText("The report target changed before it could be saved.").assertDoesNotExist()
        compose.onNodeWithText("Saved locally — not sent").assertDoesNotExist()
    }

    @Test
    fun submissionCallbackExceptionShowsFailureWithoutClaimingStaleOrSaved() {
        val target = AiContentReportTarget("project", "clip", "VIDEO")
        compose.setContent { MaterialTheme {
            AiToolsPanel(
                tools = inventory, message = "", onClose = {}, reportTarget = target,
                reportState = AiContentReportUiState(),
                onSubmitReport = { _, _ -> throw IllegalStateException("test failure") },
                onClearReportFeedback = {}, onComposeReport = { _, _ -> false }
            )
        } }
        compose.onNodeWithText("Flag AI content").activateVisibleControl()
        compose.onNodeWithText("Hateful content").activateVisibleControl()
        compose.onNodeWithText("Open email draft").activateVisibleControl()

        compose.onNodeWithText("Could not start saving the report. Nothing was submitted.").assertExists()
        compose.onNodeWithText("The report target changed before it could be saved.").assertDoesNotExist()
        compose.onNodeWithText("Saved locally — not sent").assertDoesNotExist()
        compose.onNodeWithText("Cancel").assertExists()
    }

    @Test
    fun emailComposerExceptionDoesNotClaimDraftOpenedOrStartLocalSave() {
        var localSaves = 0
        val target = AiContentReportTarget("project", "clip", "VIDEO")
        compose.setContent { MaterialTheme {
            AiToolsPanel(
                tools = inventory, message = "", onClose = {}, reportTarget = target,
                reportState = AiContentReportUiState(), onSubmitReport = { _, _ -> localSaves++ },
                onClearReportFeedback = {}, onComposeReport = { _, _ -> throw IllegalStateException("test failure") }
            )
        } }
        compose.onNodeWithText("Flag AI content").activateVisibleControl()
        compose.onNodeWithText("Hateful content").activateVisibleControl()
        compose.onNodeWithText("Open email draft").activateVisibleControl()

        compose.runOnIdle { assertEquals(0, localSaves) }
        compose.onNodeWithText("Could not open an email draft. Nothing was submitted.").assertExists()
        compose.onNodeWithText("Email draft opened", substring = true).assertDoesNotExist()
        compose.onNodeWithText("Saved locally — not sent").assertDoesNotExist()
    }

    private fun SemanticsNodeInteraction.activateVisibleControl() {
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
        try {
            assertIsDisplayed()
        } catch (_: AssertionError) {
            performScrollTo()
            compose.waitForIdle()
        }
        assertIsDisplayed()
        performSemanticsAction(SemanticsActions.OnClick) { action -> action() }
        compose.waitForIdle()
    }

    private fun card(id: String, title: String) = AiToolCard(
        id = id,
        title = title,
        detail = "Backend available",
        group = "Inventory",
        statusLabel = AI_PROTECTED_STATUS_LABEL,
        unavailableReason = AI_PROTECTED_BLOCKER
    )
}
