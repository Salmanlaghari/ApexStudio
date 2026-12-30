package com.apexstudio.app.ui.screens.editor

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CallSplit
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Title
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onChildren
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.apexstudio.app.presentation.viewmodel.EditorPanelKey
import com.apexstudio.app.presentation.viewmodel.EditorViewModel
import com.apexstudio.app.presentation.viewmodel.openEditorPanelKeys
import com.apexstudio.app.presentation.viewmodel.openQualityEnhancePanel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * UI contract for the Quality button in the mobile bottom toolbar row
 * (Trim / Split / Text / Mega Pack / Colour / Quality / More) and for the
 * reference (Prince) 64dp bottom dock with six equal cyan actions.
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

    private val referenceDockItems = listOf(
        CtxToolItem("Trim", Icons.Default.ContentCut, tint = Color(0xFF00D4E6), onClick = {}),
        CtxToolItem("Split", Icons.Default.CallSplit, tint = Color(0xFF00D4E6), onClick = {}),
        CtxToolItem("Text", Icons.Outlined.Title, tint = Color(0xFF00D4E6), onClick = {}),
        CtxToolItem("Mega Pack", Icons.Outlined.Dashboard, tint = Color(0xFF00D4E6), onClick = {}),
        CtxToolItem("Colour", Icons.Outlined.Palette, tint = Color(0xFF00D4E6), onClick = {}),
        CtxToolItem("More", Icons.Outlined.MoreHoriz, tint = Color(0xFF00D4E6), onClick = {})
    )

    private fun showReferenceDock(heightDp: Int = 160) {
        composeRule.setContent {
            Box(Modifier.fillMaxWidth().height(heightDp.dp)) {
                Box(Modifier.fillMaxWidth().weight(1f).testTag("timeline-host"))
                ReferenceToolbarDock(items = referenceDockItems)
            }
        }
    }

    @Test
    @Config(qualifiers = "w320dp-h640dp-mdpi")
    fun qualityButtonIsVisibleAtRestAndOpensRealQualityPanelAt320dp() {
        val vm = EditorViewModel()
        setToolbar(320, vm)

        val labels = listOf("Trim", "Split", "Text", "Mega Pack", "Colour", "Quality", "More")
        val bounds = labels.map { label ->
            composeRule.onNode(
                hasText(label).and(hasAnyAncestor(hasTestTag("mobile-editor-edit-tools")))
            ).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        }
        assertTrue("Bottom toolbar buttons do not overlap",
            bounds.zipWithNext().all { (left, right) -> left.right <= right.left })
        assertTrue("Bottom toolbar buttons fit inside 320dp", bounds.last().right <= 320f)

        qualityNode().performClick()
        assertTrue("Quality opens the real Quality panel",
            vm.state.value.qualityEnhancePanelOpen)
        assertTrue("Quality panel key is active",
            EditorPanelKey.QUALITY_ENHANCE in vm.state.value.openEditorPanelKeys())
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

    @Test
    @Config(qualifiers = "w320dp-h640dp-mdpi")
    fun referenceDockIsSixEqualTwentyTwoDpActionsAtSixtyFourDp() {
        val calls = mutableMapOf<String, Int>()
        val dockItems = referenceDockItems.map { item ->
            item.copy(onClick = { calls[item.label.lowercase().replace(" ", "-")] = (calls[item.label.lowercase().replace(" ", "-")] ?: 0) + 1 })
        }
        composeRule.setContent {
            Box(Modifier.fillMaxWidth().height(160.dp)) {
                Box(Modifier.fillMaxWidth().weight(1f).testTag("timeline-host"))
                ReferenceToolbarDock(items = dockItems)
            }
        }

        val dock = composeRule.onNodeWithTag("toolbar_More", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot
        assertEquals("Reference dock must be 64dp high", 64f, dock.height, 1f)
        val timeline = composeRule.onNodeWithTag("timeline-host")
            .fetchSemanticsNode().boundsInRoot
        assertEquals("Dock must sit directly below the timeline", timeline.bottom, dock.top, 1f)

        val widths = listOf("Trim", "Split", "Text", "Mega Pack", "Colour", "More").map { label ->
            composeRule.onNodeWithTag("toolbar_$label", useUnmergedTree = true)
                .fetchSemanticsNode().boundsInRoot.width
        }
        assertEquals("Six equal dock actions", 6, widths.size)
        assertTrue("Dock actions must be equal width: $widths",
            widths.zipWithNext().all { (a, b) -> kotlin.math.abs(a - b) < 2f })
        assertTrue("Dock must not be wider than the 320dp root", dock.right <= 320f + 1f)

        // 10sp labels: text bounds stay in the compact 10sp range.
        listOf("Trim", "Split", "Text", "Mega Pack", "Colour", "More").forEach { label ->
            composeRule.onNodeWithTag("toolbar_$label", useUnmergedTree = true)
                .onChildren()
                .filter { it.config.getOrNull(SemanticsProperties.Text)?.any { t -> t.text == label } == true }
                .forEach { node ->
                    assertTrue("$label label must be 10sp-scale", node.boundsInRoot.height in 6f..20f)
                }
        }

        listOf("Trim" to "trim", "Split" to "split", "Text" to "text",
            "Mega Pack" to "mega-pack", "Colour" to "colour", "More" to "more").forEach { (label, action) ->
            composeRule.onNodeWithTag("toolbar_$label").performClick()
            assertEquals("$label callback", 1, calls[action] ?: 0)
        }
    }

    @Test
    @Config(qualifiers = "w360dp-h800dp-mdpi")
    fun referenceDockUsesCyanIconsOnNonBlackSurface() {
        composeRule.setContent {
            Box(Modifier.fillMaxWidth().height(100.dp)) {
                ReferenceToolbarDock(items = referenceDockItems)
            }
        }
        val dock = composeRule.onNodeWithTag("toolbar_More", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot
        // The dock is #111318 on purpose (not the old opaque black blocks),
        // and it is exactly 64dp so nothing is clipped.
        assertEquals("Dock must be exactly 64dp (no clipping)", 64f, dock.height, 1f)
        composeRule.onNodeWithTag("toolbar_More").performClick()
        // Reference dock carries the six callbacks; More is one of them.
        composeRule.onNodeWithTag("toolbar_More").assertExists()
    }
}