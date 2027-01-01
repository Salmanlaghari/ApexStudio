package com.apexstudio.app.ui.screens.editor

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PhaseZeroToolbarTest {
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
    fun `Add Image and Add Video dispatch their distinct supplied callbacks`() {
        val calls = mutableMapOf<String, Int>()
        composeRule.setContent {
            testToolbar(ToolbarSelectionKind.NONE, calls)
        }

        scrollToolbarItemIntoView("More", "editor_global_toolbar")
        composeRule.onNodeWithText("More").assertIsDisplayed().performClick()
        waitForToolbar("editor_more_toolbar", "editor_global_toolbar")
        scrollToolbarItemIntoView("Add Image", "editor_more_toolbar")
        composeRule.onNodeWithText("Add Image").performClick()
        scrollToolbarItemIntoView("Add Video", "editor_more_toolbar")
        composeRule.onNodeWithText("Add Video").performClick()

        assertEquals(1, calls["add-image"] ?: 0)
        assertEquals(1, calls["add-video"] ?: 0)
    }

    @Test
    fun `video Trim and Speed dispatch their supplied callbacks`() {
        val calls = mutableMapOf<String, Int>()
        composeRule.setContent {
            testToolbar(ToolbarSelectionKind.VIDEO, calls)
        }

        scrollToolbarItemIntoView("Trim", "editor_clip_toolbar")
        composeRule.onNodeWithText("Trim").performClick()
        scrollToolbarItemIntoView("Speed", "editor_clip_toolbar")
        composeRule.onNodeWithText("Speed").performClick()

        assertEquals(1, calls["trim"] ?: 0)
        assertEquals(1, calls["speed"] ?: 0)
    }

    @Test
    fun `PHOTO selection retains functional Trim and Split controls`() {
        val calls = mutableMapOf<String, Int>()
        composeRule.setContent {
            testToolbar(ToolbarSelectionKind.PHOTO, calls)
        }

        scrollToolbarItemIntoView("Trim", "editor_clip_toolbar")
        composeRule.onNodeWithText("Trim").assertExists().performClick()
        scrollToolbarItemIntoView("Split", "editor_clip_toolbar")
        composeRule.onNodeWithText("Split").assertExists().performClick()

        assertEquals(1, calls["trim"] ?: 0)
        assertEquals(1, calls["split"] ?: 0)
    }

    @Test
    fun `mobile quick tools dispatch project tools music effects stickers captions filters and canvas through groups`() {
        val calls = mutableMapOf<String, Int>()
        composeRule.setContent {
            var kind by remember { mutableStateOf(ToolbarSelectionKind.NONE) }
            testToolbar(kind, calls, afterAction = { action ->
                // A fresh Media pick lands selected, so its clip bar
                // (which owns Filters) replaces the primary bar.
                if (action == "media") kind = ToolbarSelectionKind.VIDEO
            })
        }

        // FX / Mega Pack live on the horizontally scrollable primary bar.
        scrollToolbarItemIntoView("FX", "editor_global_toolbar")
        composeRule.onNodeWithText("FX").assertIsDisplayed().performClick()
        scrollToolbarItemIntoView("Mega Pack", "editor_global_toolbar")
        composeRule.onNodeWithText("Mega Pack").assertIsDisplayed().performClick()
        // Text opens its group sub-panel; Captions inside it is the real
        // captions route, and Canvas (Edit group) opens crop.
        scrollToolbarItemIntoView("Text", "editor_global_toolbar")
        composeRule.onNode(
            hasText("Text").and(hasAnyAncestor(hasTestTag("editor_global_toolbar")))
        ).performClick()
        waitForGroupOption("Captions")
        composeRule.onNodeWithTag("group-option-Captions").performScrollTo().performClick()
        waitForGroupOptionDismissed("Captions")
        composeRule.onNodeWithText("Edit").performClick()
        waitForGroupOption("Canvas")
        composeRule.onNodeWithTag("group-option-Canvas").performScrollTo().performClick()
        waitForGroupOptionDismissed("Canvas")
        scrollToolbarItemIntoView("More", "editor_global_toolbar")
        composeRule.onNodeWithText("More").assertIsDisplayed().performClick()
        waitForToolbar("editor_more_toolbar", "editor_global_toolbar")
        listOf("Stickers", "Music", "Project tools").forEach { label ->
            scrollToolbarItemIntoView(label, "editor_more_toolbar")
            composeRule.onNodeWithText(label).performClick()
        }
        // 17 Dec 2026 dedupe: Filters is not duplicated in More; it
        // lives on the selected clip's own bar (CapCut-style).
        composeRule.onNodeWithText("Filters").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("Back").performClick()
        scrollToolbarItemIntoView("Media", "editor_global_toolbar")
        composeRule.onNodeWithText("Media").assertIsDisplayed().performClick()
        composeRule.onNodeWithText("Filters").performScrollTo().performClick()

        listOf(
            "music", "effects", "project-tools", "crop",
            "stickers", "captions", "filters", "media"
        ).forEach { action -> assertEquals("$action callback", 1, calls[action] ?: 0) }
    }

    @Test
    fun `mobile Text group opens Captions through the actual easy-mode toolbar`() {
        val calls = mutableMapOf<String, Int>()
        composeRule.setContent {
            testToolbar(
                ToolbarSelectionKind.NONE,
                calls,
                horizontalProjectLayout = true
            )
        }

        scrollToolbarItemIntoView("Text", "mobile-editor-edit-tools")
        composeRule.onNode(
            hasText("Text").and(hasAnyAncestor(hasTestTag("mobile-editor-edit-tools")))
        ).performClick()
        waitForGroupOption("Captions")
        composeRule.onNodeWithTag("group-option-Captions").performScrollTo().performClick()
        waitForGroupOptionDismissed("Captions")
        composeRule.runOnIdle { assertEquals("Captions keeps its real callback", 1, calls["captions"] ?: 0) }
    }

    @Test fun `Project tools and video Adjust use independent callbacks in swapping dock`() {
        // T3: one bar at a time. Adjust lives in the clip bar; Project
        // tools lives behind More at the primary level — reach each in
        // its own level and verify the callbacks stay independent.
        val calls = mutableMapOf<String, Int>()
        composeRule.setContent {
            var kind by remember { mutableStateOf(ToolbarSelectionKind.VIDEO) }
            testToolbar(kind, calls, deselectAction = { kind = ToolbarSelectionKind.NONE })
        }
        composeRule.onNodeWithText("Adjust").performScrollTo().performClick()
        assertEquals(1, calls["adjust"] ?: 0)
        composeRule.onNodeWithContentDescription("Deselect").performClick()
        waitForToolbar("editor_global_toolbar")
        scrollToolbarItemIntoView("More", "editor_global_toolbar")
        composeRule.onNodeWithText("More").assertIsDisplayed().performClick()
        waitForToolbar("editor_more_toolbar", "editor_global_toolbar")
        scrollToolbarItemIntoView("Project tools", "editor_more_toolbar")
        composeRule.onNodeWithText("Project tools").performClick()
        assertEquals(1, calls["project-tools"] ?: 0)
        composeRule.onNodeWithTag("editor_more_toolbar").assertExists()
        composeRule.onNodeWithTag("editor_clip_toolbar").assertDoesNotExist()
    }

    @Test fun `editor wrapper routes Project tools separately from actual Adjust panel`() {
        val vm = com.apexstudio.app.presentation.viewmodel.EditorViewModel()
        val clip = com.apexstudio.app.domain.model.MediaClip("v", "V", "file:///v.mp4", 5000L, trimEndMs = 5000L)
        vm._state.value = vm.state.value.copy(project = com.apexstudio.app.domain.model.Project("p", "P", 5000L, clips = listOf(clip)), selectedClipId = clip.id)
        val picker = com.apexstudio.app.data.picker.MediaPickerHelper(androidx.test.core.app.ApplicationProvider.getApplicationContext())
        var projectTools = 0
        composeRule.setContent {
            val state by vm.state.collectAsState()
            EditorBottomToolbarSection(state, vm, picker, onProjectVideoTools = { projectTools++ }, onToggleTransformBox = {})
        }
        composeRule.onNodeWithText("Adjust").performScrollTo().performClick()
        composeRule.runOnIdle { assertEquals(0, projectTools); assertEquals(true, vm.state.value.adjustmentsPanelOpen) }
        composeRule.onNodeWithContentDescription("Deselect").performClick()
        waitForToolbar("editor_global_toolbar")
        scrollToolbarItemIntoView("More", "editor_global_toolbar")
        composeRule.onNodeWithText("More").assertIsDisplayed().performClick()
        waitForToolbar("editor_more_toolbar", "editor_global_toolbar")
        scrollToolbarItemIntoView("Project tools", "editor_more_toolbar")
        composeRule.onNodeWithText("Project tools").performClick()
        composeRule.runOnIdle { assertEquals(1, projectTools); assertEquals(true, vm.state.value.adjustmentsPanelOpen) }
    }

    @Test
    fun `onBeforeToolAction is retained for selected global More and secondary actions`() {
        val calls = mutableMapOf<String, Int>()
        var beforeCount = 0
        composeRule.setContent {
            var kind by remember { mutableStateOf(ToolbarSelectionKind.VIDEO) }
            testToolbar(kind, calls, beforeAction = { beforeCount++ },
                deselectAction = { kind = ToolbarSelectionKind.NONE })
        }
        composeRule.onNodeWithText("Trim").performScrollTo().performClick()
        // T3: the primary bar is hidden while a clip is selected — pop
        // back to the primary level before using its Media/More items.
        composeRule.onNodeWithContentDescription("Deselect").performClick()
        scrollToolbarItemIntoView("Media", "editor_global_toolbar")
        composeRule.onNodeWithText("Media").performClick()
        scrollToolbarItemIntoView("More", "editor_global_toolbar")
        composeRule.onNodeWithText("More").performClick()
        waitForToolbar("editor_more_toolbar", "editor_global_toolbar")
        scrollToolbarItemIntoView("Music", "editor_more_toolbar")
        composeRule.onNodeWithText("Music").performClick()
        // Trim + Deselect chevron + Media + More + Music each retain the
        // hook (the chevron's onClick also runs onBeforeToolAction).
        assertEquals(5, beforeCount)
        assertEquals(1, calls["trim"] ?: 0)
        assertEquals(1, calls["media"] ?: 0)
        assertEquals(1, calls["music"] ?: 0)
    }

    @Test
    fun `Manual HSL in More opens the existing adjustments panel without a clip selected`() {
        val vm = com.apexstudio.app.presentation.viewmodel.EditorViewModel()
        val picker = com.apexstudio.app.data.picker.MediaPickerHelper(
            androidx.test.core.app.ApplicationProvider.getApplicationContext()
        )
        composeRule.setContent {
            EditorBottomToolbarSection(
                state = vm.state.value,
                vm = vm,
                mediaPicker = picker,
                horizontalProjectLayout = true,
                onToggleTransformBox = {},
            )
        }

        scrollToolbarItemIntoView("More", "mobile-editor-edit-tools")
        composeRule.onNodeWithText("More").assertIsDisplayed().performClick()
        waitForToolbar("mobile-editor-more-tools", "mobile-editor-edit-tools")
        scrollToolbarItemIntoView("HSL", "mobile-editor-more-tools")
        composeRule.onNodeWithText("HSL").assertIsDisplayed().performClick()
        composeRule.runOnIdle {
            assertEquals(true, vm.state.value.adjustmentsPanelOpen)
        }
    }

    @Test
    fun `More replaces the primary dock and back chevron returns to it`() {
        // T3 (TB-13): More swaps the primary bar out; the back chevron
        // pops exactly one level back to the primary bar.
        val calls = mutableMapOf<String, Int>()
        composeRule.setContent { testToolbar(ToolbarSelectionKind.NONE, calls) }

        scrollToolbarItemIntoView("More", "editor_global_toolbar")
        composeRule.onNodeWithText("More").assertIsDisplayed().performClick()
        waitForToolbar("editor_more_toolbar", "editor_global_toolbar")
        composeRule.onNodeWithText("Media").assertDoesNotExist()
        scrollToolbarItemIntoView("Music", "editor_more_toolbar")
        composeRule.onNodeWithText("Music").performClick()
        assertEquals(1, calls["music"] ?: 0)
        composeRule.onNodeWithContentDescription("Back").performClick()
        waitForToolbar("editor_global_toolbar", "editor_more_toolbar")
        scrollToolbarItemIntoView("FX", "editor_global_toolbar")
        composeRule.onNodeWithText("FX").assertIsDisplayed().performClick()
        assertEquals(1, calls["effects"] ?: 0)
    }

    @Test fun approvedPrimaryDockAndOverlayChoicesDispatchRealRoutes() {
        val calls = mutableMapOf<String, Int>()
        composeRule.setContent {
            var kind by remember { mutableStateOf(ToolbarSelectionKind.NONE) }
            testToolbar(kind, calls, afterAction = { action ->
                // The added overlay clip lands selected; its clip bar
                // (which owns Filters) replaces the primary bar.
                if (action == "add-video") kind = ToolbarSelectionKind.VIDEO
            })
        }
        listOf("Media", "Audio", "FX", "Mega Pack").forEach { label ->
            scrollToolbarItemIntoView(label, "editor_global_toolbar")
            composeRule.onNodeWithText(label).assertIsDisplayed().performClick()
        }
        // 17 Dec 2026 dedupe: primary-bar tools are not repeated in More.
        scrollToolbarItemIntoView("More", "editor_global_toolbar")
        composeRule.onNodeWithText("More").assertIsDisplayed().performClick()
        waitForToolbar("editor_more_toolbar", "editor_global_toolbar")
        composeRule.onNodeWithText("Filters").assertDoesNotExist()
        composeRule.onNodeWithText("Mega Pack").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("Back").performClick()
        waitForToolbar("editor_global_toolbar", "editor_more_toolbar")
        scrollToolbarItemIntoView("Overlay", "editor_global_toolbar")
        composeRule.onNodeWithText("Overlay").assertIsDisplayed().performClick()
        composeRule.onNodeWithText("Image").performClick()
        composeRule.onNodeWithText("Overlay").assertIsDisplayed().performClick()
        composeRule.onNodeWithText("Video").performClick()
        composeRule.onNodeWithText("Filters").performScrollTo().performClick()
        listOf("media", "device-audio", "effects", "mega-pack", "filters", "add-image", "add-video").forEach {
            assertEquals(it, 1, calls[it] ?: 0)
        }
    }

    @Test
    fun `Freeze shows for main video, dispatches when enabled, hides for overlay`() {
        val calls = mutableMapOf<String, Int>()
        composeRule.setContent {
            testToolbar(ToolbarSelectionKind.VIDEO, calls, freezeEnabled = true)
        }
        composeRule.onNodeWithText("Freeze").performScrollTo().performClick()
        assertEquals(1, calls["freeze"] ?: 0)
    }

    @Test
    fun `Freeze renders disabled and does not dispatch when gate is closed`() {
        val calls = mutableMapOf<String, Int>()
        composeRule.setContent {
            testToolbar(ToolbarSelectionKind.VIDEO, calls, freezeEnabled = false)
        }
        composeRule.onNodeWithText("Freeze").performScrollTo()
            .assertIsNotEnabled().performClick()
        assertEquals(0, calls["freeze"] ?: 0)
    }

    @Test
    fun `Freeze is hidden when an overlay is selected`() {
        val calls = mutableMapOf<String, Int>()
        composeRule.setContent {
            testToolbar(
                ToolbarSelectionKind.VIDEO, calls,
                freezeEnabled = true, isOverlaySelected = true
            )
        }
        composeRule.onNodeWithText("Freeze").assertDoesNotExist()
    }

    @Test
    fun `editor wrapper enables Freeze from live playhead not stale state mirror`() {
        val vm = com.apexstudio.app.presentation.viewmodel.EditorViewModel()
        val clip = com.apexstudio.app.domain.model.MediaClip(
            "v", "V", "file:///v.mp4", 5000L, trimEndMs = 5000L
        )
        vm._state.value = vm.state.value.copy(
            project = com.apexstudio.app.domain.model.Project(
                "p", "P", 5000L, clips = listOf(clip)
            ),
            selectedClipId = clip.id,
            // Stale ~10Hz mirror at the clip edge: would disable Freeze
            // if the wrapper read it instead of the live playhead.
            playerPositionMs = 0L,
            currentTimeMs = 0L
        )
        vm._playerPosition.value = 2500L
        val picker = com.apexstudio.app.data.picker.MediaPickerHelper(
            androidx.test.core.app.ApplicationProvider.getApplicationContext()
        )
        composeRule.setContent {
            val state by vm.state.collectAsState()
            EditorBottomToolbarSection(state, vm, picker, onToggleTransformBox = {})
        }
        composeRule.onNodeWithText("Freeze").performScrollTo().performClick()
        // No Android context is attached to this VM, so the real freeze
        // route stops after validation with its unavailable message.
        // Reaching it proves both the live-playhead gate and onFreeze
        // wiring in EditorBottomToolbarSection.
        composeRule.runOnIdle {
            assertEquals(
                "Freeze frame is unavailable right now.",
                vm.state.value.freezeFrameMessage
            )
        }
    }

    @Test
    fun `editor wrapper disables Freeze from live playhead despite state mirror`() {
        val vm = com.apexstudio.app.presentation.viewmodel.EditorViewModel()
        val clip = com.apexstudio.app.domain.model.MediaClip(
            "v", "V", "file:///v.mp4", 5000L, trimEndMs = 5000L
        )
        vm._state.value = vm.state.value.copy(
            project = com.apexstudio.app.domain.model.Project(
                "p", "P", 5000L, clips = listOf(clip)
            ),
            selectedClipId = clip.id,
            playerPositionMs = 2500L,
            currentTimeMs = 2500L
        )
        vm._playerPosition.value = 10L
        val picker = com.apexstudio.app.data.picker.MediaPickerHelper(
            androidx.test.core.app.ApplicationProvider.getApplicationContext()
        )
        composeRule.setContent {
            val state by vm.state.collectAsState()
            EditorBottomToolbarSection(state, vm, picker, onToggleTransformBox = {})
        }
        composeRule.onNodeWithText("Freeze").performScrollTo()
            .assertIsNotEnabled().performClick()
        composeRule.runOnIdle {
            assertEquals(null, vm.state.value.freezeFrameMessage)
        }
    }

    /** Explicit test-only callbacks keep every production action wired and observable. */
    @Composable
    private fun testToolbar(
        selectionKind: ToolbarSelectionKind,
        calls: MutableMap<String, Int>,
        beforeAction: () -> Unit = {},
        deselectAction: () -> Unit = {},
        freezeEnabled: Boolean = false,
        isOverlaySelected: Boolean = false,
        horizontalProjectLayout: Boolean = false,
        afterAction: (String) -> Unit = {}
    ) {
        fun count(name: String) {
            calls[name] = (calls[name] ?: 0) + 1
            afterAction(name)
        }

        ContextualBottomToolbar(
            onToggleTransformBox = {},
            selectionKind = selectionKind,
            horizontalProjectLayout = horizontalProjectLayout,
            onMedia = { count("media") },
            onDeviceAudio = { count("device-audio") },
            onText = { count("text") },
            onEffects = { count("effects") },
            onStickers = { count("stickers") },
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
            onCollapse = { count("collapse"); deselectAction() },
            onSplit = { count("split") },
            onFreeze = { count("freeze") },
            freezeEnabled = freezeEnabled,
            isOverlaySelected = isOverlaySelected,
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
            onToggleTrackMute = { count("track-mute") },
            onBeforeToolAction = beforeAction
        )
    }
}
