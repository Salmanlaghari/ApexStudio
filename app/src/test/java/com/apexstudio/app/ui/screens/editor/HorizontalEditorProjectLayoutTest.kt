package com.apexstudio.app.ui.screens.editor

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.unit.dp
import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.domain.model.Project
import com.apexstudio.app.presentation.viewmodel.EditorViewModel
import com.apexstudio.app.presentation.viewmodel.selectClip
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w375dp-h830dp")
class HorizontalEditorProjectLayoutTest {
    @get:Rule val compose = createComposeRule()

    private fun editor(
        aspectRatio: Float,
        clipType: ClipType = ClipType.VIDEO,
        hasDecodedVideoSize: Boolean = true,
        exportAspectRatio: String = if (aspectRatio > 1f) "16:9" else "9:16",
        overlayTrackCount: Int = 0,
    ): EditorViewModel {
        val clip = MediaClip(
            id = "main-video",
            name = "Project video",
            uri = "file:///missing-horizontal-layout-test.mp4",
            durationMs = 12_000L,
            trimEndMs = 12_000L,
            type = clipType,
        )
        val projectClips = listOf(clip) + (1..overlayTrackCount).map { layer ->
            clip.copy(
                id = "overlay-$layer",
                name = "Overlay $layer",
                uri = "file:///missing-overlay-layer-$layer.mp4",
                type = ClipType.OVERLAY,
                trackIndex = layer,
            )
        }
        return EditorViewModel().also { vm ->
            vm._export.value = vm.export.value.copy(
                settings = vm.export.value.settings.copy(
                    aspectRatio = exportAspectRatio
                )
            )
            vm._state.value = vm.state.value.copy(
                project = Project(
                    id = "layout-project",
                    name = "Layout project",
                    durationMs = 12_000L,
                    clips = projectClips,
                    videoAspectRatio = aspectRatio,
                ),
                durationMs = 12_000L,
                videoWidth = if (!hasDecodedVideoSize) 0 else if (aspectRatio > 1f) 1920 else 1080,
                videoHeight = if (!hasDecodedVideoSize) 0 else if (aspectRatio > 1f) 1080 else 1920,
                audioWaveform = floatArrayOf(0.1f, 0.7f, 0.3f, 0.8f, 0.2f),
            )
        }
    }

    private fun show(vm: EditorViewModel, entryWorkspace: String = "edit") {
        compose.setContent {
            EditorScreen(
                projectId = "layout-project",
                onBack = {},
                onExport = {},
                onColor = {},
                onAudio = {},
                vm = vm,
                entryWorkspace = entryWorkspace,
            )
        }
        compose.waitForIdle()
    }

    private fun showNarrowPhone(vm: EditorViewModel, entryWorkspace: String = "edit") {
        compose.setContent {
            Box(Modifier.requiredSize(320.dp, 640.dp).testTag("narrow-phone-root")) {
                EditorScreen(
                    projectId = "layout-project",
                    onBack = {},
                    onExport = {},
                    onColor = {},
                    onAudio = {},
                    vm = vm,
                    entryWorkspace = entryWorkspace,
                )
            }
        }
        compose.waitForIdle()
    }

    private fun closeFilterWorkspaceThroughAccessibility() {
        compose.onNodeWithTag("filter-close")
            .performSemanticsAction(SemanticsActions.OnClick) { action ->
                assertTrue("Close Filters exposes a successful accessibility action", action())
            }
    }

    private fun waitForFilterWorkspaceDismissed() {
        compose.waitUntil(timeoutMillis = 5_000L) {
            val nodes = compose.onAllNodesWithTag("filter-workspace-panel").fetchSemanticsNodes()
            nodes.isEmpty() || nodes.all { !it.layoutInfo.isPlaced }
        }
    }

    private fun assertPortraitShellFromSavedProjectAspect() {
        compose.onNodeWithTag("horizontal-project-workspace").assertDoesNotExist()
        compose.onNodeWithTag("portrait-preview-pane").assertIsDisplayed()
        compose.onNodeWithTag("portrait-timeline-pane").assertIsDisplayed()
        val preview = compose.onNodeWithTag("editor-preview-frame").fetchSemanticsNode().boundsInRoot
        assertTrue("A portrait still uses its saved display aspect: $preview", preview.height > preview.width)
    }

    @Test
    fun horizontalCompositionKeepsPreviewAndOnlyAccessiblePrimaryToolsOnCleanTimeline() {
        val vm = editor(16f / 9f)
        show(vm)

        compose.onNodeWithTag("horizontal-project-workspace").assertIsDisplayed()
        compose.onNodeWithTag("horizontal-project-preview-pane").assertIsDisplayed()
        compose.onNodeWithTag("horizontal-project-timeline-pane").assertIsDisplayed()
        compose.onNodeWithTag("portrait-preview-pane").assertDoesNotExist()
        compose.onNodeWithTag("editor-playback-controls").assertIsDisplayed()
        compose.onNodeWithTag("centered-timeline-workspace").assertIsDisplayed()
        compose.onNodeWithTag("timeline-header").assertDoesNotExist()
        compose.onNodeWithContentDescription("Add media").assertDoesNotExist()
        compose.onNodeWithContentDescription("Add video media").assertDoesNotExist()
        compose.onNodeWithTag("timeline-add-media").assertDoesNotExist()
        compose.onNodeWithTag("timeline-add-at-end").assertDoesNotExist()
        compose.onNodeWithTag("timeline-overflow").assertDoesNotExist()
        compose.onNodeWithContentDescription("Add Clip").assertDoesNotExist()
        compose.onNodeWithTag("timeline-ruler", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithContentDescription("Main video track").assertIsDisplayed()
        compose.onNodeWithContentDescription("Source audio waveform").assertIsDisplayed()
        compose.onNodeWithTag("timeline-resize-handle").assertIsDisplayed()

        val preview = compose.onNodeWithTag("editor-preview-frame").fetchSemanticsNode().boundsInRoot
        val playback = compose.onNodeWithTag("editor-playback-controls").fetchSemanticsNode().boundsInRoot
        val timeline = compose.onNodeWithTag("centered-timeline-workspace").fetchSemanticsNode().boundsInRoot
        val editTools = compose.onNodeWithTag("mobile-editor-edit-tools").fetchSemanticsNode().boundsInRoot
        val root = compose.onRoot().fetchSemanticsNode().boundsInRoot
        assertTrue("Landscape preview should be full-width and 16:9, not stretched: $preview",
            preview.width >= root.width * 0.88f && kotlin.math.abs(preview.width / preview.height - 16f / 9f) < 0.12f)
        // Prince (14 Dec, supersedes 11 Dec compact-pane assertion): dead space
        // must not sit below the clip; timeline rows stay compact while the
        // viewport fills the reclaimed height, with no dead gap around the frame.
        assertTrue("Playback follows the preview pane: preview=$preview playback=$playback",
            playback.top >= preview.bottom)
        assertTrue("No dead gap below preview pane: preview=$preview playback=$playback",
            playback.top - preview.bottom < 80f)
        assertTrue("Timeline follows playback: playback=$playback timeline=$timeline",
            timeline.top >= playback.bottom)
        assertTrue("Timeline ends at or above edit tools: timeline=$timeline editTools=$editTools",
            timeline.bottom <= editTools.top + 1f)
        assertTrue("Timeline card must follow playback: playback=$playback timeline=$timeline", timeline.top >= playback.bottom)
        assertTrue("The primary tool row must stay inside the screen: edit=$editTools root=$root",
            editTools.bottom <= root.bottom)

        // Primary dock on a clean timeline: group buttons (Text, Music, Effects,
        // Edit) and standalone tools. Trim and Split live on the clip bar, not
        // the primary dock — they only appear once a clip is selected.
        listOf("Text", "Mega Pack", "Colour", "More").forEach { label ->
            compose.onNodeWithText(label).assertIsDisplayed()
            compose.onNodeWithContentDescription(label).assertIsDisplayed()
        }
        compose.onNodeWithText("Trim").assertDoesNotExist()
        compose.onNodeWithText("Split").assertDoesNotExist()
        compose.onNodeWithTag("mobile-editor-clip-options").assertDoesNotExist()

        // Selecting a clip reveals the clip bar with Trim and Split.
        compose.runOnIdle { vm.selectClip("main-video") }
        compose.waitForIdle()
        compose.onNodeWithTag("mobile-editor-clip-options").assertIsDisplayed()
        listOf("Trim", "Split").forEach { label ->
            compose.onNodeWithText(label).assertIsDisplayed()
            compose.onNodeWithContentDescription(label).assertIsDisplayed()
        }
    }

    @Test
    fun referenceDockUsesSixEqualCyanActionsAtSixtyFourDpWithTimelineAbove() {
        val vm = editor(9f / 16f)
        show(vm)
        compose.waitForIdle()

        val root = compose.onRoot().fetchSemanticsNode().boundsInRoot
        val timeline = compose.onNodeWithTag("centered-timeline-workspace")
            .fetchSemanticsNode().boundsInRoot
        val dock = compose.onNodeWithTag("toolbar_More", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot

        // The reference 64dp dock is the last column child and never clips.
        assertEquals("Dock must be exactly 64dp high", 64f, dock.height, 1f)
        assertTrue("Dock must sit inside the screen root: dock=$dock root=$root",
            dock.bottom <= root.bottom + 1f && dock.top >= root.top - 1f)
        assertTrue("Timeline must remain above the dock: timeline=$timeline dock=$dock",
            timeline.bottom <= dock.top + 1f)

        // Six equal actions: Trim / Split / Text / Mega Pack / Colour / More.
        val labels = listOf("Trim", "Split", "Text", "Mega Pack", "Colour", "More")
        val bounds = labels.map { label ->
            compose.onNodeWithTag("toolbar_$label", useUnmergedTree = true)
                .fetchSemanticsNode().boundsInRoot
        }
        assertEquals("Six reference dock actions", 6, bounds.size)
        assertTrue("Dock actions must be equal width: $bounds",
            bounds.zipWithNext().all { (left, right) -> kotlin.math.abs((left.right - left.left) - (right.right - right.left)) < 2f })
        assertEquals("Dock actions must fill the root width", bounds.last().right, root.right, 1f)
        // Each action icon is 22dp cyan, labels 10sp.
        labels.forEach { label ->
            compose.onNodeWithTag("toolbar_$label", useUnmergedTree = true)
                .onChildren()
                .filter { it.config.getOrNull(SemanticsProperties.Text)?.any { t -> t.text == label } == true }
                .forEach { node ->
                    assertTrue("$label label must be 10sp-scale", node.boundsInRoot.height in 6f..20f)
                }
        }
        val trimIcon = compose.onNodeWithTag("toolbar_Trim", useUnmergedTree = true)
            .fetchSemanticsNode().children
            .first { it.boundsInRoot.height in 20f..24f }
            .boundsInRoot
        assertEquals("Reference dock icon must be 22dp", 22f, trimIcon.height, 1f)
    }

    @Test
    fun referenceToolbarKeepsTimelineWeightAboveDockOnPortrait() {
        val vm = editor(9f / 16f)
        show(vm)
        compose.waitForIdle()

        val root = compose.onRoot().fetchSemanticsNode().boundsInRoot
        val timeline = compose.onNodeWithTag("centered-timeline-workspace")
            .fetchSemanticsNode().boundsInRoot
        val dock = compose.onNodeWithTag("toolbar_More", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot
        assertEquals("Reference dock must be 64dp high", 64f, dock.height, 1f)
        assertEquals("Dock must pin to the screen bottom", root.bottom, dock.bottom, 1f)
        assertTrue("Timeline must keep weight above the dock: timeline=$timeline dock=$dock",
            timeline.bottom <= dock.top + 1f)
        assertTrue("Timeline must not be squeezed to zero: timeline=$timeline",
            timeline.height > 100f)
    }

    @Test
    fun openingLandscapeFiltersKeepsPreviewLockedAndSharedActionsUnique() {
        val vm = editor(16f / 9f)
        show(vm)
        compose.runOnIdle { vm.selectClip("main-video") }
        compose.waitForIdle()

        val before = compose.onNodeWithTag("editor-preview-frame").fetchSemanticsNode().boundsInRoot
        compose.onAllNodesWithText("Trim").assertCountEquals(1)
        compose.onAllNodesWithText("Split").assertCountEquals(1)
        compose.onNodeWithTag("mobile-editor-clip-options").assertIsDisplayed()

        compose.onNodeWithText("Filters")
            .performSemanticsAction(SemanticsActions.OnClick) { action ->
                assertTrue("Filters action exposes a successful accessibility action", action())
            }
        compose.onNodeWithTag("filter-workspace-panel").assertIsDisplayed()
        val open = compose.onNodeWithTag("editor-preview-frame").fetchSemanticsNode().boundsInRoot
        val panel = compose.onNodeWithTag("filter-workspace-panel").fetchSemanticsNode().boundsInRoot
        assertEquals("Filters must not move the preview horizontally", before.left, open.left, 1f)
        assertEquals("Filters must not move the preview vertically", before.top, open.top, 1f)
        assertEquals("Filters must not resize the preview width", before.width, open.width, 1f)
        assertEquals("Filters must not resize the preview height", before.height, open.height, 1f)
        assertTrue("The panel stays below and does not cover the locked preview: preview=$open panel=$panel",
            panel.top >= open.bottom - 1f)

        closeFilterWorkspaceThroughAccessibility()
        waitForFilterWorkspaceDismissed()
        val closed = compose.onNodeWithTag("editor-preview-frame").fetchSemanticsNode().boundsInRoot
        assertEquals("Closing Filters preserves the original preview frame", before, closed)
    }

    @Test
    fun openingPortraitFiltersKeepsPreviewLocked() {
        val vm = editor(9f / 16f)
        show(vm)
        // Normal portrait edit entry opens the reference Filters workspace once;
        // close it before exercising the real Filters dock action below.
        closeFilterWorkspaceThroughAccessibility()
        waitForFilterWorkspaceDismissed()
        compose.runOnIdle { vm.selectClip("main-video") }
        compose.waitForIdle()

        val before = compose.onNodeWithTag("editor-preview-frame").fetchSemanticsNode().boundsInRoot
        compose.onAllNodesWithText("Filters").assertCountEquals(1)
        compose.onNodeWithText("Filters")
            .performSemanticsAction(SemanticsActions.OnClick) { action ->
                assertTrue("Filters action exposes a successful accessibility action", action())
            }
        compose.waitForIdle()
        compose.onNodeWithTag("filter-workspace-panel").assertIsDisplayed()
        val open = compose.onNodeWithTag("editor-preview-frame").fetchSemanticsNode().boundsInRoot
        val panel = compose.onNodeWithTag("filter-workspace-panel").fetchSemanticsNode().boundsInRoot
        assertEquals("Portrait Filters must not move the preview horizontally", before.left, open.left, 1f)
        assertEquals("Portrait Filters must not move the preview vertically", before.top, open.top, 1f)
        assertEquals("Portrait Filters must not resize the preview width", before.width, open.width, 1f)
        assertEquals("Portrait Filters must not resize the preview height", before.height, open.height, 1f)
        assertTrue("The portrait panel stays below the preview: preview=$open panel=$panel",
            panel.top >= open.bottom - 1f)
        val toolbar = compose.onNodeWithTag("editor_global_toolbar").fetchSemanticsNode().boundsInRoot
        assertTrue("The portrait workspace stays above the reference toolbar: panel=$panel toolbar=$toolbar",
            panel.bottom <= toolbar.top + 1f)

        closeFilterWorkspaceThroughAccessibility()
        waitForFilterWorkspaceDismissed()
        val closed = compose.onNodeWithTag("editor-preview-frame").fetchSemanticsNode().boundsInRoot
        assertEquals("Closing portrait Filters preserves the preview horizontally", before.left, closed.left, 1f)
        assertEquals("Closing portrait Filters preserves the preview vertically", before.top, closed.top, 1f)
        assertEquals("Closing portrait Filters preserves the preview width", before.width, closed.width, 1f)
        assertEquals("Closing portrait Filters preserves the preview height", before.height, closed.height, 1f)
    }

    @Test
    fun narrowLandscapePhoneKeepsProminentPreviewAndUsableLayerTimeline() {
        showNarrowPhone(editor(16f / 9f, overlayTrackCount = 7))

        compose.onNodeWithTag("horizontal-project-workspace").assertIsDisplayed()
        compose.onNodeWithTag("horizontal-project-preview-pane").assertIsDisplayed()
        compose.onNodeWithTag("horizontal-project-timeline-pane").assertIsDisplayed()
        compose.onNodeWithTag("timeline-header").assertDoesNotExist()
        compose.onNodeWithTag("timeline-options-button").assertIsDisplayed()
        compose.onNodeWithTag("timeline-layer-controls").assertDoesNotExist()
        compose.onNodeWithTag("timeline-video-canvas").assertIsDisplayed()
        compose.onNodeWithContentDescription("Main video track").assertIsDisplayed()

        val root = compose.onNodeWithTag("narrow-phone-root").fetchSemanticsNode().boundsInRoot
        val preview = compose.onNodeWithTag("editor-preview-frame").fetchSemanticsNode().boundsInRoot
        val timeline = compose.onNodeWithTag("horizontal-project-timeline-pane").fetchSemanticsNode().boundsInRoot
        val controls = compose.onNodeWithTag("timeline-options-button").fetchSemanticsNode().boundsInRoot
        val canvas = compose.onNodeWithTag("timeline-video-canvas").fetchSemanticsNode().boundsInRoot
        val mainTrack = compose.onNodeWithContentDescription("Main video track").fetchSemanticsNode().boundsInRoot
        val minPreviewHeightPx = with(compose.density) { MIN_STABLE_PHONE_PREVIEW_HEIGHT_DP.dp.toPx() }
        val touchTargetPx = with(compose.density) { 44.dp.toPx() }
        val minCanvasHeightPx = with(compose.density) { 64.dp.toPx() }

        assertTrue(
            "Preview keeps its 180dp minimum on a 320x640dp phone: $preview",
            preview.height >= minPreviewHeightPx - 1f,
        )
        assertTrue(
            "Landscape preview uses nearly the full phone width: root=$root preview=$preview",
            preview.width >= root.width * 0.9f,
        )
        assertTrue(
            "Video source aspect remains 16:9: $preview",
            kotlin.math.abs(preview.width / preview.height - 16f / 9f) < 0.03f,
        )
        assertTrue(
            "Preview stays inside the phone viewport: root=$root preview=$preview",
            preview.left >= root.left - 1f && preview.right <= root.right + 1f && preview.bottom <= root.bottom + 1f,
        )
        assertTrue(
            "Timeline begins below the stable preview: preview=$preview timeline=$timeline",
            timeline.top >= preview.bottom - 1f,
        )
        assertTrue(
            "Timeline stays inside the phone viewport: root=$root timeline=$timeline",
            timeline.bottom <= root.bottom + 1f,
        )
        assertTrue(
            "Options menu button sits cleanly above the track area without covering ruler: controls=$controls canvas=$canvas",
            controls.bottom <= canvas.top + 1f && controls.height <= touchTargetPx,
        )
        assertTrue("Video-track viewport remains visible: $canvas", canvas.height >= minCanvasHeightPx)
        assertTrue(
            "Main video lane remains in the timeline viewport: canvas=$canvas track=$mainTrack",
            mainTrack.height > 0f && mainTrack.top >= timeline.top - 1f && mainTrack.bottom <= timeline.bottom + 1f,
        )
    }

    @Test
    fun portraitCompositionKeepsAspectAwarePortraitWorkspace() {
        show(editor(9f / 16f))

        compose.onNodeWithTag("horizontal-project-workspace").assertDoesNotExist()
        compose.onNodeWithTag("portrait-preview-pane").assertIsDisplayed()
        compose.onNodeWithTag("portrait-timeline-pane").assertIsDisplayed()
        val preview = compose.onNodeWithTag("editor-preview-frame").fetchSemanticsNode().boundsInRoot
        assertTrue("Portrait video keeps its tall preview frame: $preview", preview.height > preview.width)
    }

    @Test
    fun resizingPortraitTimelineKeepsTheResolvedPreviewAspectRatio() {
        show(editor(9f / 16f))

        val before = compose.onNodeWithTag("editor-preview-frame").fetchSemanticsNode().boundsInRoot
        val compactTimeline = compose.onNodeWithTag("portrait-timeline-pane").fetchSemanticsNode().boundsInRoot
        val compactWaveform = compose.onNodeWithContentDescription("Source audio waveform")
            .fetchSemanticsNode().boundsInRoot
        assertEquals("Collapsed timeline keeps a visible compact waveform", 20f, compactWaveform.height, 1f)
        compose.onNodeWithTag("timeline-resize-handle").assertIsDisplayed().performTouchInput {
            val start = center
            down(start)
            moveTo(start.copy(y = start.y - 100f), delayMillis = 120)
            up()
        }
        compose.waitForIdle()

        val after = compose.onNodeWithTag("editor-preview-frame").fetchSemanticsNode().boundsInRoot
        val resizedTimeline = compose.onNodeWithTag("portrait-timeline-pane").fetchSemanticsNode().boundsInRoot
        val expandedWaveform = compose.onNodeWithContentDescription("Source audio waveform")
            .fetchSemanticsNode().boundsInRoot
        assertEquals("Expanded timeline restores the full-height waveform", 36f, expandedWaveform.height, 1f)
        val previewMinimumPx = with(compose.density) { 180.dp.toPx() }
        val availablePreviewShrink = (before.height - previewMinimumPx).coerceAtLeast(0f)
        val expectedGrowth = minOf(100f, availablePreviewShrink)
        val actualGrowth = resizedTimeline.height - compactTimeline.height
        assertTrue(
            "A 100px upward drag consumes available resize headroom: compact=${compactTimeline.height}px, " +
                "resized=${resizedTimeline.height}px, expectedGrowth=$expectedGrowth, actualGrowth=$actualGrowth",
            actualGrowth >= expectedGrowth - 2f
        )
        assertTrue("Preview respects its minimum height: $after", after.height >= previewMinimumPx - 1f)
        assertEquals("Timeline growth equals the height surrendered by preview", actualGrowth,
            before.height - after.height, 2f)
        assertTrue("The portrait frame remains tall after resizing: $after", after.height > after.width)
        assertEquals("Resizing changes available size, not source geometry", before.width / before.height,
            after.width / after.height, 0.02f)
        assertTrue("The fitted source-ratio preview uses the newly available height", after.height < before.height)
    }

    @Test
    fun decodedLandscapeSourceWinsOverSavedPortraitAspectOnNormalEditorEntry() {
        val vm = editor(9f / 16f)
        show(vm)
        compose.waitForIdle()
        compose.runOnIdle { vm._state.value = vm.state.value.copy(videoWidth = 1920, videoHeight = 1080) }
        compose.waitForIdle()

        compose.onNodeWithTag("horizontal-project-workspace").assertIsDisplayed()
        compose.onNodeWithTag("timeline-options-button").assertIsDisplayed()
        val preview = compose.onNodeWithTag("editor-preview-frame").fetchSemanticsNode().boundsInRoot
        assertTrue("Decoded landscape source keeps a wide preview despite saved portrait output: $preview",
            preview.width > preview.height)
    }

    @Test
    fun decodedPortraitSourceWinsOverSavedLandscapeAspectOnAiWorkspaceEntry() {
        val vm = editor(16f / 9f)
        show(vm, entryWorkspace = "ai")
        compose.waitForIdle()
        compose.runOnIdle { vm._state.value = vm.state.value.copy(videoWidth = 1080, videoHeight = 1920) }
        compose.waitForIdle()

        compose.onNodeWithTag("horizontal-project-workspace").assertDoesNotExist()
        compose.onNodeWithTag("portrait-preview-pane").assertIsDisplayed()
        compose.onNodeWithTag("timeline-options-button").assertIsDisplayed()
        val preview = compose.onNodeWithTag("editor-preview-frame").fetchSemanticsNode().boundsInRoot
        assertTrue("Decoded portrait source keeps a tall preview despite saved landscape output: $preview",
            preview.height > preview.width)
    }

    @Test
    fun portraitStillUsesSavedSourceAspectOnNormalEntryWithoutVideoDimensions() {
        show(editor(
            aspectRatio = 9f / 16f,
            clipType = ClipType.IMAGE,
            hasDecodedVideoSize = false,
            exportAspectRatio = "16:9"
        ))

        assertPortraitShellFromSavedProjectAspect()
    }

    @Test
    fun portraitStillUsesSavedSourceAspectOnAiEntryWithoutVideoDimensions() {
        show(
            editor(
                aspectRatio = 9f / 16f,
                clipType = ClipType.IMAGE,
                hasDecodedVideoSize = false,
                exportAspectRatio = "16:9"
            ),
            entryWorkspace = "ai"
        )

        assertPortraitShellFromSavedProjectAspect()
    }
}
