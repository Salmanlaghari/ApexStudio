package com.apexstudio.app.ui.screens.editor

import androidx.compose.runtime.Composable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ScreenshotClipToolbarTest {
    @get:Rule
    val composeRule = createComposeRule()

    private fun waitForToolbar(tag: String, hiddenTag: String? = null) {
        composeRule.waitUntil(5_000L) {
            val shown = composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().any { it.layoutInfo.isPlaced }
            val hidden = hiddenTag == null || composeRule.onAllNodesWithTag(hiddenTag)
                .fetchSemanticsNodes().none { it.layoutInfo.isPlaced }
            shown && hidden
        }
    }

    private fun scrollToolbarItemIntoView(label: String, toolbarTag: String) {
        val target = composeRule.onNode(
            hasText(label).and(hasAnyAncestor(hasTestTag(toolbarTag)))
        )
        target.performScrollTo()
        composeRule.waitUntil(5_000L) {
            val itemBounds = target.fetchSemanticsNode().boundsInRoot
            val viewport = composeRule.onNodeWithTag(toolbarTag).fetchSemanticsNode().boundsInRoot
            itemBounds.left >= viewport.left && itemBounds.right <= viewport.right
        }
    }

    private fun waitForGroupOption(label: String) {
        val tag = "group-option-$label"
        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().any { it.layoutInfo.isPlaced }
        }
    }

    private fun waitForGroupOptionDismissed(label: String) {
        val tag = "group-option-$label"
        composeRule.waitUntil(5_000L) {
            val optionGone = composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes()
                .none { it.layoutInfo.isPlaced }
            val sheetGone = composeRule.onAllNodesWithTag("group-tools-sheet").fetchSemanticsNodes()
                .none { it.layoutInfo.isPlaced }
            optionGone && sheetGone
        }
    }

    @Test
    @Config(qualifiers = "w420dp-h800dp-mdpi")
    fun primaryBarFitsAllGroupAndToolButtonsWithoutHorizontalClippingAt420dp() {
        val calls = mutableMapOf<String, Int>()
        composeRule.setContent {
            Box(Modifier.width(420.dp)) { testToolbar(calls, selectionKind = ToolbarSelectionKind.NONE) }
        }
        val bounds = CONTEXTUAL_PRIMARY_TOOL_ORDER.map { label ->
            composeRule.onNodeWithText(label).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        }
        assertTrue(bounds.zipWithNext().all { (left, right) -> left.right <= right.left })
        assertTrue("More must not be clipped at the right edge", bounds.last().right <= 420f)
        listOf("Media" to "media", "Audio" to "device-audio",
            "FX" to "effects", "Colour" to "colour", "Mega Pack" to "mega-pack").forEach { (label, action) ->
            composeRule.onNodeWithText(label).performClick()
            assertEquals("$label must keep its real callback", 1, calls[action])
        }
        // Group buttons open their sub-panels; option taps use the real routes.
        composeRule.onNodeWithText("Music").performClick()
        waitForGroupOption("Audio Mix")
        composeRule.onNodeWithTag("group-option-Audio Mix").performScrollTo().performClick()
        waitForGroupOptionDismissed("Audio Mix")
        assertEquals("Audio Mix must open the audio mixer", 1, calls["audio-mix"] ?: 0)
        composeRule.onNodeWithText("Edit").performClick()
        waitForGroupOption("BG Remove")
        composeRule.onNodeWithTag("group-option-BG Remove").performScrollTo().performClick()
        assertEquals("BG Remove must open bg removal", 1, calls["bg-remover"] ?: 0)
    }

    @Test
    fun `selected video shows the screenshot priority tools instead of primary navigation`() {
        val calls = mutableMapOf<String, Int>()
        composeRule.setContent { testToolbar(calls) }

        CONTEXTUAL_VIDEO_PRIORITY_TOOL_ORDER.forEach { label ->
            composeRule.onNodeWithText(label).assertExists()
        }
        val renderedLeftEdges = CONTEXTUAL_VIDEO_PRIORITY_TOOL_ORDER.take(4).map { label ->
            composeRule.onNodeWithText(label).fetchSemanticsNode().boundsInRoot.left
        }
        assertTrue(
            "Screenshot-priority tools must render left-to-right in the approved order: $renderedLeftEdges",
            renderedLeftEdges.zipWithNext().all { (left, right) -> left < right }
        )
        // Animation remains reachable after the primary clip actions.
        composeRule.onNodeWithText("Animation").performScrollTo()
        assertTrue(composeRule.onNodeWithText("Volume").fetchSemanticsNode().boundsInRoot.left <
            composeRule.onNodeWithText("Animation").fetchSemanticsNode().boundsInRoot.left)
        // T3 (TB-1/13, SEL-6): exactly one bar — while a clip is selected
        // the global dock is hidden, not stacked below the clip bar.
        // ("Filters" is excluded: the video clip bar has its own Filters
        // item, so the label legitimately exists at this level.)
        listOf("Media", "Audio", "Text", "Overlay", "FX", "More")
            .forEach { label ->
                assertTrue("Global dock hidden while a clip is selected: $label",
                    composeRule.onAllNodesWithText(label).fetchSemanticsNodes().isEmpty())
            }

        listOf(
            "Split" to "split",
            "Trim" to "trim",
            "Speed" to "speed",
            "Volume" to "volume"
        ).forEach { (label, action) ->
            composeRule.onNodeWithText(label).performScrollTo().performClick()
            assertEquals("$label callback", 1, calls[action] ?: 0)
        }
    }

    @Test
    fun selectedPhotoDoesNotDuplicateThePlaybackKeyframeControlInItsClipRow() {
        val calls = mutableMapOf<String, Int>()
        composeRule.setContent { testToolbar(calls, selectionKind = ToolbarSelectionKind.PHOTO) }

        composeRule.onNodeWithText("Crop").assertIsDisplayed()
        composeRule.onNodeWithText("Keyframe").assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "w375dp-h800dp-mdpi")
    fun allFiveSelectedVideoActionsFitAtStandardPhoneWidth() {
        val calls = mutableMapOf<String, Int>()
        composeRule.setContent { Box(Modifier.width(375.dp)) { testToolbar(calls) } }

        val bounds = CONTEXTUAL_VIDEO_PRIORITY_TOOL_ORDER.map { label ->
            composeRule.onNodeWithText(label).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        }
        assertTrue("All six primary actions fit inside 375dp", bounds.last().right <= 375f)
        assertTrue("Primary action items do not overlap", bounds.zipWithNext().all { (left, right) ->
            left.right <= right.left
        })
    }

    @Test
    @Config(qualifiers = "w375dp-h800dp-mdpi")
    fun horizontalProjectVideoSelectionKeepsAnimationWithoutDuplicateKeyframeAction() {
        val calls = mutableMapOf<String, Int>()
        composeRule.setContent {
            Box(Modifier.width(375.dp)) {
                testToolbar(calls, horizontalProjectLayout = true)
            }
        }

        // The selected-clip row is intentionally horizontally scrollable.
        // Trim/Split stay available there, not on the clean primary dock.
        val clipPriorityOrder = CONTEXTUAL_VIDEO_PRIORITY_TOOL_ORDER.filterNot { it == "Split" || it == "Trim" }
        listOf("Split", "Trim").forEach { label ->
            scrollToolbarItemIntoView(label, "mobile-editor-clip-options")
            composeRule.onNode(
                hasText(label).and(hasAnyAncestor(hasTestTag("mobile-editor-clip-options")))
            ).assertIsDisplayed()
        }
        scrollToolbarItemIntoView("Speed", "mobile-editor-clip-options")
        val initiallyVisiblePriorityBounds = clipPriorityOrder.take(2).map { label ->
            composeRule.onNode(
                hasText(label).and(hasAnyAncestor(hasTestTag("mobile-editor-clip-options")))
            )
                .assertIsDisplayed()
                .fetchSemanticsNode()
                .boundsInRoot
        }
        assertTrue(
            "Horizontal selected-video actions keep the visible approved priority order",
            initiallyVisiblePriorityBounds.zipWithNext().all { (left, right) -> left.right <= right.left }
        )
        clipPriorityOrder.drop(2).forEach { label ->
            scrollToolbarItemIntoView(label, "mobile-editor-clip-options")
            composeRule.onNode(
                hasText(label).and(hasAnyAncestor(hasTestTag("mobile-editor-clip-options")))
            )
                .assertIsDisplayed()
        }

        composeRule.onNode(
            hasText("Keyframe").and(hasAnyAncestor(hasTestTag("mobile-editor-clip-options")))
        ).assertDoesNotExist()
        scrollToolbarItemIntoView("Animation", "mobile-editor-clip-options")
        composeRule.onNode(
            hasText("Animation").and(hasAnyAncestor(hasTestTag("mobile-editor-clip-options")))
        ).performClick()
        assertEquals("Animation opens the keyframe editor", 1, calls["animation"] ?: 0)
    }

    @Test
    fun `video-specific extras remain scrollable and More retains global tools`() {
        val calls = mutableMapOf<String, Int>()
        composeRule.setContent { testToolbar(calls) }

        listOf("Animation" to "animation", "Replace" to "replace", "Duplicate" to "duplicate")
            .forEach { (label, action) ->
                composeRule.onNodeWithText(label).performScrollTo().performClick()
                assertEquals("$label callback", 1, calls[action] ?: 0)
            }

    }

    @Test
    fun `More retains global tools without camera entries`() {
        val calls = mutableMapOf<String, Int>()
        composeRule.setContent { testToolbar(calls, selectionKind = ToolbarSelectionKind.NONE) }

        scrollToolbarItemIntoView("More", "editor_global_toolbar")
        composeRule.onNodeWithTag("toolbar_More").performClick()
        waitForToolbar("editor_more_toolbar", "editor_global_toolbar")
        composeRule.onNodeWithText("Camera").assertDoesNotExist()
        composeRule.onNodeWithText("Lenses").assertDoesNotExist()
        scrollToolbarItemIntoView("Transition", "editor_more_toolbar")
        composeRule.onNodeWithText("Transition").assertExists()
        scrollToolbarItemIntoView("History", "editor_more_toolbar")
        composeRule.onNodeWithText("History").assertExists()
    }

    @Test
    fun `overlay volume opens overlay properties and unsupported speed is not advertised`() {
        val calls = mutableMapOf<String, Int>()
        composeRule.setContent {
            testToolbar(calls, isOverlaySelected = true)
        }

        composeRule.onNodeWithText("Speed").assertDoesNotExist()
        composeRule.onNodeWithText("Volume").performScrollTo().performClick()
        assertEquals(1, calls["overlay-props"] ?: 0)
        assertEquals(0, calls["volume"] ?: 0)
    }

    @Test
    fun `overlay properties is visible in the mobile clip row`() {
        val calls = mutableMapOf<String, Int>()
        composeRule.setContent {
            testToolbar(calls, isOverlaySelected = true, horizontalProjectLayout = true)
        }

        composeRule.onNode(
            hasText("Properties").and(hasAnyAncestor(hasTestTag("mobile-editor-clip-options")))
        ).performScrollTo().performClick()
        assertEquals("Properties opens the real overlay editor", 1, calls["overlay-props"] ?: 0)
        composeRule.onNodeWithText("Speed").assertDoesNotExist()
    }

    @Test
    fun `legacy audio keeps clip actions but omits track-only actions with an explanation`() {
        val calls = mutableMapOf<String, Int>()
        composeRule.setContent {
            testToolbar(calls, selectionKind = ToolbarSelectionKind.AUDIO, isLegacyAudioClipSelected = true)
        }

        listOf("Fade", "Beats", "Volume", "Mute").forEach { label ->
            composeRule.onNodeWithText(label).assertDoesNotExist()
        }
        listOf("Trim" to "trim", "Replace" to "replace", "Delete" to "delete").forEach { (label, action) ->
            composeRule.onNodeWithText(label).performScrollTo().performClick()
            assertEquals("$label remains a real clip action", 1, calls[action] ?: 0)
        }
        assertEquals(0, calls["fade"] ?: 0)
        assertEquals(0, calls["beats"] ?: 0)
        assertEquals(0, calls["volume"] ?: 0)
        assertEquals(0, calls["track-mute"] ?: 0)
    }

    @Test
    fun selectedAudioRowDoesNotRepeatDevicePicker() {
        // T3: no global dock co-exists with the audio bar, and the audio
        // bar itself carries no duplicate device-picker entry.
        val calls = mutableMapOf<String, Int>()
        composeRule.setContent {
            testToolbar(calls, selectionKind = ToolbarSelectionKind.AUDIO)
        }

        composeRule.onAllNodesWithText("Audio").assertCountEquals(0)
        composeRule.onAllNodesWithText("Device Music").assertCountEquals(0)
    }

    @Test
    fun selectedAudioModeKeepsDevicePickerInLandscapeMoreMenu() {
        val calls = mutableMapOf<String, Int>()
        composeRule.setContent {
            testToolbar(
                calls,
                selectionKind = ToolbarSelectionKind.AUDIO,
                horizontalProjectLayout = true
            )
        }

        composeRule.onNodeWithText("Audio").assertDoesNotExist()
        composeRule.onNodeWithText("More").performClick()
        waitForToolbar("mobile-editor-more-tools", "mobile-editor-edit-tools")
        // Device Music is deduped out of the landscape More bar; it lives in
        // the Music group sub-panel opened from the Music group button.
        composeRule.onAllNodesWithText("Device Music").assertCountEquals(0)
        composeRule.onNodeWithTag("editor-more-back").performClick()
        waitForToolbar("mobile-editor-edit-tools", "mobile-editor-more-tools")
        composeRule.onNode(
            hasText("Music").and(hasAnyAncestor(hasTestTag("mobile-editor-edit-tools")))
        ).performScrollTo().assertIsDisplayed().performClick()
        waitForGroupOption("Device Music")
        composeRule.onNodeWithTag("group-option-Device Music").performScrollTo().performClick()
        assertEquals("Device Music remains the landscape device-picker import route", 1, calls["device-audio"] ?: 0)
    }

    @Test fun selectedClipBarReplacesGlobalDockWithoutTabs() {
        // T3 (TB-1/13, SEL-6): exactly one bar at a time — with a clip
        // selected the clip bar shows and the global dock is hidden.
        val calls = mutableMapOf<String, Int>()
        composeRule.setContent { testToolbar(calls, showSelectionToolsInitially = false) }
        composeRule.onNodeWithText("Split").assertIsDisplayed()
        composeRule.onNodeWithText("Media").assertDoesNotExist()
        composeRule.onNodeWithTag("editor_global_toolbar").assertDoesNotExist()
        composeRule.onNodeWithText("Split").performScrollTo().performClick()
        assertEquals(1, calls["split"])
        composeRule.onNodeWithText("Clip").assertDoesNotExist()
        composeRule.onNodeWithText("Tools").assertDoesNotExist()
        // Back chevron (Deselect) pops back to the primary bar.
        composeRule.onNodeWithContentDescription("Deselect").performClick()
        assertEquals(1, calls["collapse"])
    }

    @Test fun MoreReplacesPrimaryBarAndBackChevronPopsOneLevel() {
        // T3 (TB-1/8): More swaps the primary bar out; the back chevron
        // returns to primary (one level), it does not stack rows.
        val calls = mutableMapOf<String, Int>()
        composeRule.setContent { testToolbar(calls, selectionKind = ToolbarSelectionKind.NONE) }
        composeRule.onNodeWithText("Audio").assertIsDisplayed()
        scrollToolbarItemIntoView("More", "editor_global_toolbar")
        composeRule.onNodeWithText("More").performClick()
        composeRule.onAllNodesWithText("Device Music").assertCountEquals(0)
        composeRule.onNodeWithText("Music").performScrollTo().assertExists()
        composeRule.onNodeWithText("Media").assertDoesNotExist()
        composeRule.onNodeWithTag("editor_global_toolbar").assertDoesNotExist()
        composeRule.onNodeWithTag("editor_more_toolbar").assertExists()
        composeRule.onNodeWithContentDescription("Back").performClick()
        waitForToolbar("editor_global_toolbar", "editor_more_toolbar")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("editor_global_toolbar").assertExists()
        composeRule.onNodeWithText("Media").assertIsDisplayed()
    }

    @Test fun easyModeMoreShowsSharedActionsOnceAndKeepsThemRouted() {
        val calls = mutableMapOf<String, Int>()
        composeRule.setContent { testToolbar(calls, horizontalProjectLayout = true) }
        listOf("Text", "Mega Pack", "Colour", "Quality", "More").forEach { label ->
            composeRule.onNode(
                hasText(label).and(hasAnyAncestor(hasTestTag("mobile-editor-edit-tools")))
            ).assertIsDisplayed()
        }
        listOf("Trim", "Split").forEach { label ->
            composeRule.onNode(
                hasText(label).and(hasAnyAncestor(hasTestTag("mobile-editor-clip-options")))
            ).assertIsDisplayed()
        }
        composeRule.onNodeWithText("Stickers").assertDoesNotExist()
        composeRule.onNodeWithText("More").performClick()
        waitForToolbar("mobile-editor-more-tools", "mobile-editor-edit-tools")

        // Headline tools also sit on the clip bar above, so count
        // within the More bar itself: each appears exactly once there.
        // 17 Dec 2026 dedupe: Mega Pack/Colour already in the easy
        // primary row above, so More does not repeat them. AI is not
        // on the primary row, so easy More carries it once (the old
        // repeated-labels filter used to hide it here).
        listOf(
            "Stickers", "Effects", "Captions",
            "BG Remove", "Project tools", "History", "AI"
        ).forEach {
            composeRule.onAllNodes(
                hasText(it).and(hasAnyAncestor(hasTestTag("mobile-editor-more-tools")))
            ).assertCountEquals(1)
        }
        listOf("Subtitles", "Enhance", "Templates").forEach {
            composeRule.onNodeWithText(it).assertDoesNotExist()
        }
        composeRule.onNodeWithText("Audio").assertDoesNotExist()
        composeRule.onAllNodes(
            hasText("Banners").and(hasAnyAncestor(hasTestTag("mobile-editor-more-tools")))
        ).assertCountEquals(0)
        // Device Music is deduped out of the easy More bar; it lives in the
        // Music group sub-panel on the dock.
        composeRule.onAllNodesWithText("Device Music").assertCountEquals(0)
        listOf(
            "Stickers" to "stickers",
            "Effects" to "effects",
            "Captions" to "captions",
            "BG Remove" to "bg-remover",
            "History" to "history",
            "AI" to "ai",
            "Project tools" to "project-tools"
        ).forEach { (label, action) ->
            scrollToolbarItemIntoView(label, "mobile-editor-more-tools")
            composeRule.onNode(
                hasText(label).and(hasAnyAncestor(hasTestTag("mobile-editor-more-tools")))
            ).performClick()
            assertEquals("$label callback", 1, calls[action] ?: 0)
        }
        // Device Music via the Music group button on the dock.
        composeRule.onNodeWithTag("editor-more-back").performClick()
        waitForToolbar("mobile-editor-edit-tools")
        val musicGroup = composeRule.onNode(
            hasText("Music").and(hasAnyAncestor(hasTestTag("mobile-editor-edit-tools")))
        )
        musicGroup.performScrollTo().assertIsDisplayed().performClick()
        waitForGroupOption("Device Music")
        composeRule.onNodeWithTag("group-option-Device Music").performScrollTo().performClick()
        waitForGroupOptionDismissed("Device Music")
        assertEquals("Device Music remains the easy-mode device picker", 1, calls["device-audio"] ?: 0)
        composeRule.onNodeWithText("Text").performScrollTo().performClick()
        waitForGroupOption("Banners")
        composeRule.onNodeWithTag("group-option-Banners").performScrollTo().performClick()
        assertEquals("Banners remains available in its Text group", 1, calls["banners"] ?: 0)
    }

    @Composable
    private fun testToolbar(
        calls: MutableMap<String, Int>,
        selectionKind: ToolbarSelectionKind = ToolbarSelectionKind.VIDEO,
        isOverlaySelected: Boolean = false,
        isLegacyAudioClipSelected: Boolean = false,
        showSelectionToolsInitially: Boolean = true,
        horizontalProjectLayout: Boolean = false
    ) {
        fun count(action: String) {
            calls[action] = (calls[action] ?: 0) + 1
        }

        ContextualBottomToolbar(
            onToggleTransformBox = {},
            selectionKind = selectionKind,
            isOverlaySelected = isOverlaySelected,
            isLegacyAudioClipSelected = isLegacyAudioClipSelected,
            showSelectionToolsInitially = showSelectionToolsInitially,
            horizontalProjectLayout = horizontalProjectLayout,
            onMedia = { count("media") },
            onDeviceAudio = { count("device-audio") },
            onText = { count("text") },
            onEffects = { count("effects") },
            onStickers = { count("stickers") },
            onAi = { count("ai") },
            onCaptions = { count("captions") },
            onProjectVideoTools = { count("project-tools") },
            onCrop = { count("crop") },
            onArFace = { count("ar-face") },
            onLenses = { count("lenses") },
            onFilters = { count("filters") },
            onAddOverlayImage = { count("add-image") },
            onAddOverlayVideo = { count("add-video") },
            onAdjust = { count("adjust") },
            onReplace = { count("replace") },
            onSpeed = { count("speed") },
            onVolume = { count("volume") },
            onAnimation = { count("animation") },
            onDelete = { count("delete") },
            onBackground = { count("background") },
            onFade = { count("fade") },
            onBeats = { count("beats") },
            onPhotoCrop = { count("photo-crop") },
            onPhotoAdjust = { count("photo-adjust") },
            onPhotoFilters = { count("photo-filters") },
            onPhotoRotate = { count("photo-rotate") },
            onMusic = { count("music") },
            onAutoClip = { count("auto-clip") },
            onHistory = { count("history") },
            onEditPack = { count("edit-pack") },
            onMegaPack = { count("mega-pack") },
            onBanners = { count("banners") },
            onColorWorkspace = { count("colour") },
            onScopes = { count("scopes") },
            onBgRemover = { count("bg-remover") },
            onCollapse = { count("collapse") },
            onSplit = { count("split") },
            onTrim = { count("trim") },
            onMask = { count("mask") },
            onDuplicate = { count("duplicate") },
            onOverlayProps = { count("overlay-props") },
            onAudioMix = { count("audio-mix") },
            onRecord = { count("record") },
            onRoyaltyMusic = { count("royalty-music") },
            onEditText = { count("edit-text") },
            onToggleTextKeyframe = { count("text-keyframe") },
            onDeleteText = { count("delete-text") },
            onDeleteSticker = { count("delete-sticker") },
            onTransition = { count("transition") },
            onToggleLayerVisibility = { count("layer-visibility") },
            onToggleLayerLock = { count("layer-lock") },
            onToggleTrackMute = { count("track-mute") }
        )
    }
}
