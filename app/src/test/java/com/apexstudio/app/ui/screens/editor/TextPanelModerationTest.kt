package com.apexstudio.app.ui.screens.editor

import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.hasText
import androidx.compose.ui.semantics.SemanticsActions
import com.apexstudio.app.domain.model.TextOverlay
import com.apexstudio.app.presentation.viewmodel.CaptionUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TextPanelModerationTest {
    @get:Rule val compose = createComposeRule()

    @Test fun captionEntryStartsOnActualControlsWithoutRunningRecognition() {
        var starts = 0
        compose.setContent {
            TextPanel(overlays = emptyList(), selectedId = null, onAdd = {}, onSelect = {},
                onTextChange = {}, onColorChange = {}, onBgChange = {}, onSizeChange = {},
                onDelete = {}, onClose = {}, initialTab = TextPanelTab.CAPTIONS,
                onAutoCaptions = { starts++ })
        }
        compose.onNodeWithText("Generate Auto Captions").assertIsEnabled()
        compose.runOnIdle { assertEquals(0, starts) }
    }

    @Test
    fun existingVideoCaptionActionIsEnabledWithoutClassifierApprovalAndClearingRemainsAvailable() {
        var clearCalls = 0
        var generateCalls = 0
        compose.setContent {
            TextPanel(
                overlays = listOf(TextOverlay(id = "existing-caption", text = "Manual caption")),
                selectedId = "existing-caption",
                onAdd = {},
                onSelect = {},
                onTextChange = {},
                onColorChange = {},
                onBgChange = {},
                onSizeChange = {},
                onDelete = {},
                onClose = {},
                onAutoCaptions = { generateCalls++ },
                captionUiState = CaptionUiState(),
                onClearCaptions = { clearCalls++ },
                hasAutoCaptions = true,
            )
        }

        compose.onNodeWithText("Auto captions").performSemanticsAction(SemanticsActions.OnClick) { it() }
        compose.onNodeWithText("Generate Auto Captions")
            .assertIsEnabled()
            .performSemanticsAction(SemanticsActions.OnClick) { it() }
        compose.onNodeWithText("Clear Auto Captions")
            .assertIsEnabled()
            .performSemanticsAction(SemanticsActions.OnClick) { it() }

        compose.runOnIdle {
            assertEquals(1, generateCalls)
            assertEquals(1, clearCalls)
        }
    }

    @Test
    fun addTextAndEditFieldInvokeTheirActualCallbacks() {
        var addCalls = 0
        val edits = mutableListOf<String>()
        compose.setContent {
            TextPanel(
                overlays = listOf(TextOverlay(id = "title", text = "Editable title")),
                selectedId = "title",
                onAdd = { addCalls++ },
                onSelect = {},
                onTextChange = { edits += it },
                onColorChange = {},
                onBgChange = {},
                onSizeChange = {},
                onDelete = {},
                onClose = {}
            )
        }

        compose.onNodeWithTag("text-add-overlay").assertIsDisplayed()
            .performSemanticsAction(SemanticsActions.OnClick) { it() }
        compose.onNodeWithTag("text-content-field").performTextInput(" revised")
        compose.runOnIdle {
            assertEquals(1, addCalls)
            org.junit.Assert.assertTrue(edits.last().contains("revised"))
        }
    }

    @Test
    fun committedTextDraftAcceptsLineBreaksAndSavesWhenFocusLeaves() {
        var committed: String? = null
        compose.setContent {
            TextPanel(
                overlays = listOf(TextOverlay(id = "title", text = "First line")),
                selectedId = "title",
                onAdd = {},
                onSelect = {},
                onTextChange = {},
                onCommitText = { _, text -> committed = text },
                onColorChange = {},
                onBgChange = {},
                onSizeChange = {},
                onDelete = {},
                onClose = {}
            )
        }

        compose.onNodeWithTag("text-content-field").performTextInput("\nSecond line")
        compose.onNodeWithTag("text-add-overlay").performScrollTo()
            .performSemanticsAction(SemanticsActions.OnClick) { it() }

        compose.runOnIdle {
            assertEquals("First line\nSecond line", committed)
        }
    }

    @Test
    fun emptyTextFlowExplainsHowToStartAndAddsAnEditableLayer() {
        var addCalls = 0
        compose.setContent {
            TextPanel(overlays = emptyList(), selectedId = null, onAdd = { addCalls++ }, onSelect = {},
                onTextChange = {}, onColorChange = {}, onBgChange = {}, onSizeChange = {},
                onDelete = {}, onClose = {})
        }

        compose.onNodeWithTag("text-quick-guide").assertIsDisplayed()
        compose.onNodeWithText("2 · Add your words").assertIsDisplayed()
        compose.onNodeWithTag("text-empty-add").performScrollTo().assertIsDisplayed()
            .performSemanticsAction(SemanticsActions.OnClick) { it() }
        compose.runOnIdle { assertEquals(1, addCalls) }
    }

    @Test
    fun editTabKeepsTextEditingSeparateFromStylesAndPresetsRemainAvailableThere() {
        val starter = com.apexstudio.app.data.text.TextPresetEngine.getPresetsForCategory("Cinematic").first()
        var applied: com.apexstudio.app.data.text.TextPreset? = null
        compose.setContent {
            TextPanel(overlays = listOf(TextOverlay(id = "title", text = "My words")), selectedId = "title",
                onAdd = {}, onSelect = {}, onTextChange = {}, onColorChange = {}, onBgChange = {}, onSizeChange = {},
                onDelete = {}, onClose = {}, onApplyPreset = { applied = it })
        }

        compose.onAllNodesWithTag("text-content-field").assertCountEquals(1)
        compose.onAllNodesWithTag("text-style-tab-hint").assertCountEquals(1)
        compose.onAllNodesWithTag("text-starter-gallery").assertCountEquals(0)
        compose.onAllNodesWithTag("text-card-swipe-hint").assertCountEquals(0)

        compose.onNodeWithTag("text-tab-presets")
            .performSemanticsAction(SemanticsActions.OnClick) { it() }
        compose.onAllNodesWithTag("text-preset-${starter.id}").assertCountEquals(1)
        compose.onNodeWithTag("text-preset-${starter.id}")
            .performSemanticsAction(SemanticsActions.OnClick) { it() }
        compose.runOnIdle { assertEquals(starter.id, applied?.id) }
    }

    @Test
    fun stylesTabShowsSampleTextOnDesignAndMotionCards() {
        val preset = com.apexstudio.app.data.text.TextDesignMotionPack.presets.first()
        compose.setContent {
            TextPanel(overlays = listOf(TextOverlay(id = "title", text = "My words")), selectedId = "title",
                onAdd = {}, onSelect = {}, onTextChange = {}, onColorChange = {}, onBgChange = {}, onSizeChange = {},
                onDelete = {}, onClose = {})
        }

        // Design+motion combos live in the Effects tab of the
        // unified editor (Templates holds the template grid).
        compose.onNodeWithTag("text-tab-effects").performSemanticsAction(SemanticsActions.OnClick) { it() }
        compose.onAllNodesWithTag("text-design-motion-${preset.id}").assertCountEquals(1)
        org.junit.Assert.assertTrue(compose.onAllNodesWithText("Your title").fetchSemanticsNodes().isNotEmpty())
    }


    @Test
    fun contextualTabsKeepTextFontsStylesAndEffectsInHonestCategories() {
        val overlay = TextOverlay(id = "title", text = "My words")
        compose.setContent {
            TextPanel(
                overlays = listOf(overlay), selectedId = overlay.id,
                onAdd = {}, onSelect = {}, onTextChange = {}, onColorChange = {},
                onBgChange = {}, onSizeChange = {}, onDelete = {}, onClose = {},
                enableAnimationPreview = false
            )
        }

        compose.onNodeWithTag("text-tab-edit").assertIsDisplayed()
        // Fonts tab: the Enter-text field stays on top and the font
        // browser card is below it.
        compose.onAllNodesWithTag("text-content-field").assertCountEquals(1)
        // Prince, 14 Dec 2026: Edit khulte hi Style/Colour/Animation
        // quick card pehle, Font card usi row mein side par.
        compose.onNodeWithTag("text-panel-content-scroll")
            .performScrollToNode(hasText("Style · Colour · Animation"))
        compose.onNodeWithText("Style · Colour · Animation").assertIsDisplayed()
        compose.onNodeWithTag("text-tab-styles")
            .performSemanticsAction(SemanticsActions.OnClick) { it() }
        compose.onNodeWithTag("text-panel-content-scroll")
            .performScrollToNode(hasText("Style & Color"))
        compose.onNodeWithText("Style & Color").assertIsDisplayed()
        // Enter text stays pinned above every tab in the unified panel.
        compose.onAllNodesWithTag("text-content-field").assertCountEquals(1)

        compose.onNodeWithTag("text-tab-animation")
            .performSemanticsAction(SemanticsActions.OnClick) { it() }
        compose.onNodeWithTag("text-panel-content-scroll")
            .performScrollToNode(hasText("Preview & Intro"))
        compose.onNodeWithText("Preview & Intro").assertIsDisplayed()
        compose.onNodeWithText("Mask").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun selectedTextLayerKeyframeActionInvokesExistingCallback() {
        var keyframeToggles = 0
        val overlay = TextOverlay(id = "title", text = "My words")
        compose.setContent {
            TextPanel(
                overlays = listOf(overlay), selectedId = overlay.id,
                onAdd = {}, onSelect = {}, onTextChange = {}, onColorChange = {},
                onBgChange = {}, onSizeChange = {}, onDelete = {}, onClose = {},
                onToggleTextKeyframe = { keyframeToggles++ }
            )
        }

        compose.onNodeWithTag("text-keyframe-action")
            .performSemanticsAction(SemanticsActions.OnClick) { it() }
        compose.runOnIdle { assertEquals(1, keyframeToggles) }
    }

}
