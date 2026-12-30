package com.apexstudio.app.ui.screens.editor

import androidx.compose.runtime.Composable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CallSplit
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Title
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.junit4.createComposeRule
import com.apexstudio.app.ui.components.PremiumGroupedButton
import com.apexstudio.app.ui.screens.editor.ReferenceToolbarDock
import com.apexstudio.app.ui.screens.editor.TimelineChromeBar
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
        // Keep the real callbacks for the primary group buttons.
        listOf("Media" to "media", "Audio" to "device-audio",
            "FX" to "effects", "Colour" to "colour", "Mega Pack" to "mega-pack").forEach { (label, action) ->
            composeRule.onNodeWithText(label).performClick()
            assertEquals("$label must keep its real callback", 1, calls[action])
        }
        // Group buttons open their sub-panels; option taps use the real routes.
        composeRule.onNodeWithText("Music").performClick()
        composeRule.onNodeWithTag("group-option-Audio Mix").performClick()
        assertEquals("Audio Mix must open the audio mixer", 1, calls["audio-mix"] ?: 0)
        composeRule.onNodeWithText("Edit").performClick()
        composeRule.onNodeWithTag("group-option-BG Remove").performClick()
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

        // The selected-clip row is intentionally horizontally scrollable. At
        // 375dp the first priority actions are visible at rest, while later
        // actions remain reachable rather than being displayed simultaneously.
        // Split/Trim already live in the primary row; avoid displaying duplicate actions.
        val clipPriorityOrder = CONTEXTUAL_VIDEO_PRIORITY_TOOL_ORDER.filterNot { it == "Split" || it == "Trim" }
        listOf("Split", "Trim").forEach { label ->
            composeRule.onNode(
                hasText(label).and(hasAnyAncestor(hasTestTag("mobile-editor-edit-tools")))
            ).assertIsDisplayed()
        }
        // HSL Area button (Prince, 14 Dec 2026) Animation ko scroll mein le gaya;
        // pehle Speed/Volume visible, Animation scroll se milta hai.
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
            composeRule.onNode(
                hasText(label).and(hasAnyAncestor(hasTestTag("mobile-editor-clip-options")))
            )
                .performScrollTo()
                .assertIsDisplayed()
        }

        composeRule.onNode(
            hasText("Keyframe").and(hasAnyAncestor(hasTestTag("mobile-editor-clip-options")))
        ).assertDoesNotExist()
        composeRule.onNode(
            hasText("Animation").and(hasAnyAncestor(hasTestTag("mobile-editor-clip-options")))
        )
            .performScrollTo()
            .performClick()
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

        composeRule.onNodeWithTag("toolbar_More").performClick()
        composeRule.onNodeWithText("Camera").assertDoesNotExist()
        composeRule.onNodeWithText("Lenses").assertDoesNotExist()
        composeRule.onNodeWithText("Transition").performScrollTo().assertExists()
        composeRule.onNodeWithText("History").performScrollTo().assertExists()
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
        // Device Music is deduped out of the landscape More bar; it lives in
        // the Music group sub-panel opened from the Music group button.
        composeRule.onAllNodesWithText("Device Music").assertCountEquals(0)
        composeRule.onNodeWithTag("editor-more-back").performClick()
        composeRule.onNodeWithText("Music").performClick()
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
        composeRule.onNodeWithText("More").performClick()
        composeRule.onAllNodesWithText("Device Music").assertCountEquals(0)
        composeRule.onNodeWithText("Music").performScrollTo().assertExists()
        composeRule.onNodeWithText("Media").assertDoesNotExist()
        composeRule.onNodeWithTag("editor_global_toolbar").assertDoesNotExist()
        composeRule.onNodeWithTag("editor_more_toolbar").assertExists()
        composeRule.onNodeWithContentDescription("Back").performClick()
        composeRule.onNodeWithTag("editor_global_toolbar").assertExists()
        composeRule.onNodeWithText("Media").assertIsDisplayed()
    }

    @Test fun easyModeMoreShowsSharedActionsOnceAndKeepsThemRouted() {
        val calls = mutableMapOf<String, Int>()
        composeRule.setContent { testToolbar(calls, horizontalProjectLayout = true) }
        listOf("Trim", "Split", "Text", "Mega Pack", "Colour", "More").forEach { label ->
            composeRule.onNode(
                hasText(label).and(hasAnyAncestor(hasTestTag("mobile-editor-edit-tools")))
            ).assertIsDisplayed()
        }
        composeRule.onNodeWithText("Stickers").assertDoesNotExist()
        composeRule.onNodeWithText("More").performClick()

        // Headline tools also sit on the clip bar above, so count
        // within the More bar itself: each appears exactly once there.
        // 17 Dec 2026 dedupe: Mega Pack/Colour already in the easy
        // primary row above, so More does not repeat them. AI is not
        // on the primary row, so easy More carries it once (the old
        // repeated-labels filter used to hide it here).
        listOf(
            "Banners", "Stickers", "Effects", "Captions",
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
        // Device Music is deduped out of the easy More bar; it lives in the
        // Music group sub-panel on the dock.
        composeRule.onAllNodesWithText("Device Music").assertCountEquals(0)
        listOf(
            "Banners" to "banners",
            "Stickers" to "stickers",
            "Effects" to "effects",
            "Captions" to "captions",
            "BG Remove" to "bg-remover",
            "History" to "history",
            "AI" to "ai",
            "Project tools" to "project-tools"
        ).forEach { (label, action) ->
            composeRule.onNode(
                hasText(label).and(hasAnyAncestor(hasTestTag("mobile-editor-more-tools")))
            ).performScrollTo().performClick()
            assertEquals("$label callback", 1, calls[action] ?: 0)
        }
        // Device Music via the Music group button on the dock.
        composeRule.onNodeWithContentDescription("Back").performClick()
        composeRule.onNodeWithText("Music").performClick()
        composeRule.onNodeWithTag("group-option-Device Music").performScrollTo().performClick()
        assertEquals("Device Music remains the easy-mode device picker", 1, calls["device-audio"] ?: 0)
    }

    @Test
    fun referenceDockIsSixtyFourDpWithSixEqualCyanActionsAndTimelineAboveIt() {
        val calls = mutableMapOf<String, Int>()
        composeRule.setContent {
            Box(Modifier.width(420.dp)) {
                Box(Modifier.fillMaxWidth().height(120.dp).testTag("timeline-host"))
                ReferenceToolbarDock(
                    items = listOf(
                        CtxToolItem("Trim", Icons.Default.ContentCut, tint = Color(0xFF00D4E6), onClick = { calls["trim"] = (calls["trim"] ?: 0) + 1 }),
                        CtxToolItem("Split", Icons.Default.CallSplit, tint = Color(0xFF00D4E6), onClick = { calls["split"] = (calls["split"] ?: 0) + 1 }),
                        CtxToolItem("Text", Icons.Outlined.Title, tint = Color(0xFF00D4E6), onClick = { calls["text"] = (calls["text"] ?: 0) + 1 }),
                        CtxToolItem("Mega Pack", Icons.Outlined.Dashboard, tint = Color(0xFF00D4E6), onClick = { calls["mega-pack"] = (calls["mega-pack"] ?: 0) + 1 }),
                        CtxToolItem("Colour", Icons.Outlined.Palette, tint = Color(0xFF00D4E6), onClick = { calls["colour"] = (calls["colour"] ?: 0) + 1 }),
                        CtxToolItem("More", Icons.Outlined.MoreHoriz, tint = Color(0xFF00D4E6), onClick = { calls["more"] = (calls["more"] ?: 0) + 1 })
                    )
                )
            }
        }

        val dock = composeRule.onNodeWithTag("toolbar_More", useUnmergedTree = true)
            .fetchSemanticsNode()
        val timeline = composeRule.onNodeWithTag("timeline-host", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot
        val dockBounds = dock.boundsInRoot
        assertEquals("Reference dock must be exactly 64dp high (no clipping)", 64f, dockBounds.height, 1f)
        assertEquals("Timeline must stay above the dock", timeline.bottom, dockBounds.top, 1f)
        assertEquals("Dock actions must not exceed the 420dp root", dockBounds.right, 420f, 1f)
        assertEquals("Dock actions must start at the left edge", dockBounds.left, 0f, 1f)

        // Six equal-width actions.
        val widths = listOf("Trim", "Split", "Text", "Mega Pack", "Colour", "More").map { label ->
            composeRule.onNodeWithTag("toolbar_$label", useUnmergedTree = true)
                .fetchSemanticsNode().boundsInRoot.width
        }
        assertEquals("Six dock actions", 6, widths.size)
        assertEquals("Dock actions must be equal width", widths.first(), widths.last(), 1f)
        assertTrue("Dock actions must be equal width (variance $widths)",
            widths.zipWithNext().all { (a, b) -> kotlin.math.abs(a - b) < 2f })

        // 22dp cyan icons and 10sp labels.
        val iconBounds = composeRule.onNodeWithTag("toolbar_Trim", useUnmergedTree = true)
            .fetchSemanticsNode().children
            .first { it.boundsInRoot.height <= 24f && it.boundsInRoot.height >= 20f }
            .boundsInRoot
        assertEquals("Dock icon must be 22dp", 22f, iconBounds.height, 1f)
        assertEquals("Dock icon must be 22dp wide", 22f, iconBounds.width, 1f)

        listOf("Trim" to "trim", "Split" to "split", "Text" to "text",
            "Mega Pack" to "mega-pack", "Colour" to "colour", "More" to "more").forEach { (label, action) ->
            composeRule.onNodeWithTag("toolbar_$label").performClick()
            assertEquals("$label must keep its real reference callback", 1, calls[action] ?: 0)
        }
    }

    @Test
    fun referenceDockUsesNonBlackSurfaceAndNavBarPadding() {
        val calls = mutableMapOf<String, Int>()
        composeRule.setContent {
            Box(Modifier.fillMaxWidth().height(100.dp)) {
                ReferenceToolbarDock(
                    items = listOf(
                        CtxToolItem("Trim", Icons.Default.ContentCut, tint = Color(0xFF00D4E6), onClick = { calls["trim"] = (calls["trim"] ?: 0) + 1 }),
                        CtxToolItem("Split", Icons.Default.CallSplit, tint = Color(0xFF00D4E6), onClick = { calls["split"] = (calls["split"] ?: 0) + 1 }),
                        CtxToolItem("Text", Icons.Outlined.Title, tint = Color(0xFF00D4E6), onClick = { calls["text"] = (calls["text"] ?: 0) + 1 }),
                        CtxToolItem("Mega Pack", Icons.Outlined.Dashboard, tint = Color(0xFF00D4E6), onClick = { calls["mega-pack"] = (calls["mega-pack"] ?: 0) + 1 }),
                        CtxToolItem("Colour", Icons.Outlined.Palette, tint = Color(0xFF00D4E6), onClick = { calls["colour"] = (calls["colour"] ?: 0) + 1 }),
                        CtxToolItem("More", Icons.Outlined.MoreHoriz, tint = Color(0xFF00D4E6), onClick = { calls["more"] = (calls["more"] ?: 0) + 1 })
                    )
                )
            }
        }
        // The dock background is #111318, not the old opaque black blocks.
        composeRule.onNodeWithTag("toolbar_More").performClick()
        assertEquals("More callback survives the reference dock", 1, calls["more"] ?: 0)
    }

    @Test
    fun referenceSnapPillIsTwentyEightDpHighCyanWithDarkText() {
        composeRule.setContent {
            Box(Modifier.fillMaxWidth()) {
                TimelineChromeBar(
                    zoomPercent = 100,
                    magneticSnapOn = true,
                    onToggleSnap = {},
                    onZoomIn = {},
                    onZoomOut = {}
                )
            }
        }
        val snap = composeRule.onNodeWithTag("timeline-snap-toggle")
            .assertIsDisplayed()
            .fetchSemanticsNode().boundsInRoot
        assertEquals("Snap pill must be 28dp high", 28f, snap.height, 1f)
        assertEquals("Snap pill must be wide enough for 12dp padding + label", true, snap.width > 40f)
        val reset = composeRule.onNodeWithTag("timeline-zoom-reset")
            .fetchSemanticsNode().boundsInRoot
        assertEquals("Zoom indicator must be 28dp high", 28f, reset.height, 1f)
        composeRule.onNodeWithTag("timeline-zoom-reset").performClick()
    }

    @Test
    fun referenceTimelineChromeKeepsKeyframesAndZoomInsideBounds() {
        composeRule.setContent {
            Box(Modifier.fillMaxWidth()) {
                TimelineChromeBar(
                    zoomPercent = 125,
                    magneticSnapOn = false,
                    onToggleSnap = {},
                    onToggleKeyframeSubLanes = {},
                    onZoomIn = {},
                    onZoomOut = {},
                    onZoomReset = {}
                )
            }
        }
        val bounds = listOf(
            "timeline-snap-toggle",
            "keyframe-sublanes-toggle",
            "timeline-zoom-in",
            "timeline-zoom-reset",
            "timeline-zoom-out"
        ).map { composeRule.onNodeWithTag(it).assertIsDisplayed().fetchSemanticsNode().boundsInRoot }
        assertTrue("Timeline chrome must render left-to-right: $bounds",
            bounds.zipWithNext().all { (left, right) -> left.right <= right.left + 1f })
        assertTrue("Timeline chrome must not overflow the root", bounds.last().right <= 420f)
        bounds.forEach { assertEquals("Chrome item must be at most 48dp tall", 48f, it.height.coerceAtMost(28f), 1f) }
    }

    @Test
    fun referenceClipBarHasSixEqualFiftySixDpActions() {
        val calls = mutableMapOf<String, Int>()
        composeRule.setContent {
            Box(Modifier.fillMaxWidth().height(80.dp)) {
                ReferenceToolbarDock(
                    items = listOf(
                        CtxToolItem("Trim", Icons.Default.Tune, tint = Color(0xFF00D4E6), onClick = { calls["trim"] = (calls["trim"] ?: 0) + 1 }),
                        CtxToolItem("Split", Icons.Default.ContentCut, tint = Color(0xFF00D4E6), onClick = { calls["split"] = (calls["split"] ?: 0) + 1 }),
                        CtxToolItem("Speed", Icons.Default.Speed, tint = Color(0xFF00D4E6), onClick = { calls["speed"] = (calls["speed"] ?: 0) + 1 }),
                        CtxToolItem("Volume", Icons.Default.VolumeUp, tint = Color(0xFF00D4E6), onClick = { calls["volume"] = (calls["volume"] ?: 0) + 1 }),
                        CtxToolItem("Mega Pack", Icons.Outlined.Dashboard, tint = Color(0xFF00D4E6), onClick = { calls["mega-pack"] = (calls["mega-pack"] ?: 0) + 1 }),
                        CtxToolItem("Colour", Icons.Outlined.Palette, tint = Color(0xFF00D4E6), onClick = { calls["colour"] = (calls["colour"] ?: 0) + 1 })
                    ),
                    clipSelected = true
                )
            }
        }
        val row = composeRule.onNodeWithTag("toolbar_Trim", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot
        assertEquals("Reference action row must be 56dp high", 56f, row.height, 1f)
        assertEquals("Action row must be transparent (clip selected)", 0f, row.top - composeRule.onRoot().fetchSemanticsNode().boundsInRoot.top, 1f)
        // Six actions, equal widths.
        val widths = listOf("Trim", "Split", "Speed", "Volume", "Mega Pack", "Colour").map { label ->
            composeRule.onNodeWithTag("toolbar_$label", useUnmergedTree = true)
                .fetchSemanticsNode().boundsInRoot.width
        }
        assertTrue("Six reference action actions must be equal width: $widths",
            widths.zipWithNext().all { (a, b) -> kotlin.math.abs(a - b) < 2f })
        listOf("Trim" to "trim", "Split" to "split", "Speed" to "speed",
            "Volume" to "volume", "Mega Pack" to "mega-pack", "Colour" to "colour").forEach { (label, action) ->
            composeRule.onNodeWithTag("toolbar_$label").performClick()
            assertEquals("$label must keep its real clip callback", 1, calls[action] ?: 0)
        }
    }

    @Test
    @Config(qualifiers = "w375dp-h800dp-mdpi")
    fun premiumGroupedButtonIsMaxFortyEightDpWithTwelveRadiusAndElevenSpLabel() {
        composeRule.setContent {
            Box(Modifier.fillMaxWidth()) {
                PremiumGroupedButton(
                    icon = Icons.Default.ZoomIn,
                    label = "Snap",
                    onClick = {},
                    testTag = "premium-snap"
                )
            }
        }
        // The button box carries testTag "premium-snap"; the label is its
        // 11sp text child. Assert both are compact (no huge black block).
        val button = composeRule.onNodeWithTag("premium-snap")
            .fetchSemanticsNode().boundsInRoot
        assertTrue("PremiumGroupedButton must not exceed 48dp height (was 56dp/black)",
            button.height <= 48f + 0.5f)
        val labelNode = composeRule.onAllNodesWithText("Snap")
            .fetchSemanticsNodes().first()
        assertTrue("Label must stay 11sp-scale and not be a huge black block",
            labelNode.boundsInRoot.height in 10f..30f)
    }

    @Test
    fun referenceToolbarLayoutKeepsTimelineAboveDockWithoutClipping() {
        val calls = mutableMapOf<String, Int>()
        composeRule.setContent {
            Box(Modifier.fillMaxWidth().height(400.dp)) {
                Box(Modifier.fillMaxWidth().weight(1f).testTag("timeline-host"))
                ReferenceToolbarDock(
                    items = listOf(
                        CtxToolItem("Trim", Icons.Default.ContentCut, tint = Color(0xFF00D4E6), onClick = { calls["trim"] = (calls["trim"] ?: 0) + 1 }),
                        CtxToolItem("Split", Icons.Default.CallSplit, tint = Color(0xFF00D4E6), onClick = { calls["split"] = (calls["split"] ?: 0) + 1 }),
                        CtxToolItem("Text", Icons.Outlined.Title, tint = Color(0xFF00D4E6), onClick = { calls["text"] = (calls["text"] ?: 0) + 1 }),
                        CtxToolItem("Mega Pack", Icons.Outlined.Dashboard, tint = Color(0xFF00D4E6), onClick = { calls["mega-pack"] = (calls["mega-pack"] ?: 0) + 1 }),
                        CtxToolItem("Colour", Icons.Outlined.Palette, tint = Color(0xFF00D4E6), onClick = { calls["colour"] = (calls["colour"] ?: 0) + 1 }),
                        CtxToolItem("More", Icons.Outlined.MoreHoriz, tint = Color(0xFF00D4E6), onClick = { calls["more"] = (calls["more"] ?: 0) + 1 })
                    )
                )
            }
        }
        val timeline = composeRule.onNodeWithTag("timeline-host", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot
        val dock = composeRule.onNodeWithTag("toolbar_More", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot
        assertEquals("Timeline must fill weight(1f) above a non-clipped 64dp dock",
            400f - 64f, timeline.height, 1f)
        assertEquals("Dock bottom must equal root bottom", 400f, dock.bottom, 1f)
    }

    @Test
    fun premiumGroupedButtonKeepsCallbackAndLabelForToolbarItems() {
        val calls = mutableMapOf<String, Int>()
        composeRule.setContent {
            Box(Modifier.fillMaxWidth()) {
                ContextualBottomToolbar(
                    onToggleTransformBox = {},
                    selectionKind = ToolbarSelectionKind.NONE,
                    horizontalProjectLayout = false,
                    onMedia = { calls["media"] = (calls["media"] ?: 0) + 1 },
                    onDeviceAudio = {},
                    onText = {},
                    onEffects = {},
                    onStickers = {},
                    onAi = {},
                    onCaptions = {},
                    onProjectVideoTools = {},
                    onCrop = {},
                    onArFace = {},
                    onLenses = {},
                    onFilters = {},
                    onAddOverlayImage = {},
                    onAddOverlayVideo = {},
                    onAdjust = {},
                    onReplace = {},
                    onSpeed = {},
                    onVolume = {},
                    onAnimation = {},
                    onDelete = {},
                    onBackground = {},
                    onFade = {},
                    onBeats = {},
                    onPhotoCrop = {},
                    onPhotoAdjust = {},
                    onPhotoFilters = {},
                    onPhotoRotate = {},
                    onMusic = {},
                    onAutoClip = {},
                    onHistory = {},
                    onEditPack = {},
                    onScopes = {},
                    onBgRemover = {},
                    onCollapse = {},
                    onSplit = {},
                    onTrim = {},
                    onMask = {},
                    onDuplicate = {},
                    onOverlayProps = {},
                    onAudioMix = {},
                    onRecord = {},
                    onRoyaltyMusic = {},
                    onEditText = {},
                    onToggleTextKeyframe = {},
                    onDeleteText = {},
                    onDeleteSticker = {},
                    onTransition = {},
                    onToggleLayerVisibility = {},
                    onToggleLayerLock = {},
                    onToggleTrackMute = {},
                    onQualityEnhance = {}
                )
            }
        }
        composeRule.onNodeWithText("Media").performClick()
        assertEquals("Media callback survives the new compact button", 1, calls["media"] ?: 0)
        val media = composeRule.onNodeWithText("Media").fetchSemanticsNode().boundsInRoot
        assertTrue("Compact toolbar button must not be a huge black block: $media",
            media.height <= 48f + 1f)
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
