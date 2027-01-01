package com.apexstudio.app.ui.screens.editor

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.apexstudio.app.presentation.viewmodel.EditorPanelKey
import com.apexstudio.app.presentation.viewmodel.EditorViewModel
import com.apexstudio.app.presentation.viewmodel.openEditorPanelKeys
import com.apexstudio.app.presentation.viewmodel.openQualityEnhancePanel
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * UI contract for the Quality button in the mobile bottom toolbar row
 * (Text / Music / Effects / Edit / Mega Pack / Colour / Quality / More).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class QualityToolbarButtonTest {
    @get:Rule
    val composeRule = createComposeRule()

    private fun qualityNode() = composeRule.onNode(
        hasText("Quality").and(hasAnyAncestor(hasTestTag("mobile-editor-edit-tools")))
    )

    private fun setToolbar(widthDp: Int, vm: EditorViewModel) {
        composeRule.setContent {
            Box(Modifier.width(widthDp.dp)) {
                ContextualBottomToolbar(
                    onToggleTransformBox = {},
                    selectionKind = ToolbarSelectionKind.NONE,
                    horizontalProjectLayout = true,
                    onText = {}, onEffects = {}, onStickers = {}, onArFace = {},
                    onLenses = {}, onFilters = {}, onAddOverlayImage = {},
                    onAddOverlayVideo = {}, onAdjust = {}, onReplace = {},
                    onSpeed = {}, onVolume = {}, onAnimation = {}, onDelete = {},
                    onBackground = {}, onFade = {}, onBeats = {}, onPhotoCrop = {},
                    onPhotoAdjust = {}, onPhotoFilters = {}, onPhotoRotate = {},
                    onMusic = {}, onAutoClip = {}, onHistory = {}, onEditPack = {},
                    onScopes = {}, onBgRemover = {}, onCollapse = {}, onSplit = {},
                    onTrim = {}, onMask = {}, onDuplicate = {}, onOverlayProps = {},
                    onAudioMix = {}, onRecord = {}, onRoyaltyMusic = {},
                    onEditText = {}, onToggleTextKeyframe = {}, onDeleteText = {},
                    onDeleteSticker = {}, onTransition = {},
                    onToggleLayerVisibility = {}, onToggleLayerLock = {},
                    onToggleTrackMute = {},
                    onQualityEnhance = { vm.openQualityEnhancePanel() }
                )
            }
        }
    }

    @Test
    @Config(qualifiers = "w320dp-h640dp-mdpi")
    fun qualityButtonIsVisibleAtRestAndOpensRealQualityPanelAt320dp() {
        val vm = EditorViewModel()
        setToolbar(320, vm)

        val labels = listOf("Text", "Mega Pack", "Colour", "Quality", "More")
        val bounds = labels.map { label ->
            composeRule.onNode(
                hasText(label).and(hasAnyAncestor(hasTestTag("mobile-editor-edit-tools")))
            ).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        }
        assertTrue("Bottom toolbar buttons do not overlap",
            bounds.zipWithNext().all { (left, right) -> left.right <= right.left })
        assertTrue("Bottom toolbar buttons fit inside 320dp", bounds.last().right <= 320f)
        composeRule.onNodeWithTag("mobile-editor-clip-options").assertDoesNotExist()

        qualityNode().performClick()
        assertTrue("Quality opens the real Quality panel",
            vm.state.value.qualityEnhancePanelOpen)
        assertTrue("Quality panel key is active",
            EditorPanelKey.QUALITY_ENHANCE in vm.state.value.openEditorPanelKeys())
        composeRule.onNode(
            hasText("More").and(hasAnyAncestor(hasTestTag("mobile-editor-edit-tools")))
        ).performClick()
        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithTag("mobile-editor-more-tools")
                .fetchSemanticsNodes().any { it.layoutInfo.isPlaced }
        }
    }

    @Test
    @Config(qualifiers = "w360dp-h800dp-mdpi")
    fun qualityButtonStaysVisibleOnStandardPhoneWidth() {
        setToolbar(360, EditorViewModel())
        qualityNode().assertIsDisplayed()
        composeRule.onNode(
            hasText("More").and(hasAnyAncestor(hasTestTag("mobile-editor-edit-tools")))
        ).assertIsDisplayed()
    }
}
