package com.apexstudio.app.ui.components

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import androidx.compose.ui.test.swipe
import androidx.compose.ui.geometry.Offset
import com.apexstudio.app.domain.model.AudioTrack
import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.domain.model.TextOverlay
import com.apexstudio.app.domain.model.Project
import com.apexstudio.app.presentation.state.EditorState
import com.apexstudio.app.ui.theme.ApexThemeOption
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Layout and workspace-action coverage against the production timeline. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h720dp-mdpi")
class TimelineWorkspaceLayoutTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun crowdedTransitionBadgesCompactAndUseSeparateRows() {
        val crowded = timelineTransitionBadgeLayouts(
            junctionTimesMs = listOf(1_000L, 1_040L, 1_080L),
            normalBadgeWidthsDp = listOf(38f, 38f, 38f),
            dpPerMs = 0.3f,
        )
        assertTrue(crowded.all { it.compact })
        assertEquals(3, crowded.map { it.verticalLane }.distinct().size)
        assertTrue(crowded.all { it.verticalLane in 0..2 })

        val spaced = timelineTransitionBadgeLayouts(
            junctionTimesMs = listOf(1_000L, 4_000L),
            normalBadgeWidthsDp = listOf(38f, 38f),
            dpPerMs = 0.054f,
        )
        assertTrue(spaced.none { it.compact })
        assertEquals(listOf(1, 1), spaced.map { it.verticalLane })
    }

    @Test
    fun lightTimelineUsesThemeRulerCanvasLaneClipAndTrimTokens() {
        val light = ApexThemeOption.LIGHT.palette

        // Ruler and its labels are the light-theme surfaces, not the old
        // near-black reference constants.
        assertEquals(Color(0xFFF1F5F9), light.timelineRuler)
        assertEquals(Color(0xFF334155), light.timelineRulerText)
        assertEquals(Color(0xFFFFFFFF), light.timelineCanvas)
        assertEquals(Color(0xFFFFF7ED), light.timelineTextLane)
        assertEquals(Color(0xFFC2410C), light.timelineChip)
        assertEquals(Color(0xFFECFDF5), light.timelineAudioLane)

        // Selected trim gradient: chip accent into the light grip end.
        assertEquals(Color(0xFFC2410C), light.timelineChip)
        assertEquals(Color(0xFFE2E8F0), light.timelineTrimGripEnd)

        // Readability: ruler labels and trim-chip text meet 4.5:1.
        assertTrue(
            "ruler label contrast",
            contrastRatio(light.timelineRulerText, light.timelineRuler) >= 4.5
        )
        assertTrue(
            "trim chip text contrast",
            contrastRatio(light.timelineChipText, light.timelineChip) >= 4.5
        )

        // The light ruler must not regress to the legacy dark reference
        // surface or the legacy pure-white canvas.
        assertTrue("light ruler must not regress to the dark reference surface", light.timelineRuler != Color(0xFF16161C))
        assertTrue("light ruler must not be the legacy pure-white canvas", light.timelineRuler != Color.White)
        assertTrue("light ruler must be a light surface", light.timelineRuler.luminance() > 0.5f)
    }

    @Test
    fun selectedMainClipExposesBothTrimHandlesForCompactEditing() {
        composeRule.setContent { workspace(widthDp = 375, selectedClipId = "main") }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("timeline-trim-start-main", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithTag("timeline-trim-end-main", useUnmergedTree = true).assertExists()
        // Round-2 (SEL-2): no selection accent bar any more.
        composeRule.onNodeWithTag("timeline-selection-accent-main", useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun fixedCenterPlayheadUsesOneBoundedScrollTargetForAllTimelineLanes() {
        assertEquals(600, centeredTimelineScrollTarget(playheadPx = 800, viewportWidthPx = 400, maxScrollPx = 2_000))
        assertEquals(0, centeredTimelineScrollTarget(playheadPx = 120, viewportWidthPx = 400, maxScrollPx = 2_000))
        assertEquals(2_000, centeredTimelineScrollTarget(playheadPx = 2_900, viewportWidthPx = 400, maxScrollPx = 2_000))
        assertEquals(0, centeredTimelineScrollTarget(playheadPx = 800, viewportWidthPx = 0, maxScrollPx = 2_000))
    }

    private fun clip(
        id: String,
        type: ClipType = ClipType.VIDEO,
        trackIndex: Int = 0,
        offsetMs: Long = 0L,
        durationMs: Long = 30_000L,
    ) = MediaClip(
        id = id,
        name = id,
        uri = "file:///test/$id.mp4",
        durationMs = durationMs,
        trimEndMs = durationMs,
        type = type,
        trackIndex = trackIndex,
        timelineOffsetMs = offsetMs,
    )

    @androidx.compose.runtime.Composable
    private fun workspace(
        widthDp: Int = 360,
        heightDp: Int = 500,
        vScrollState: ScrollState = androidx.compose.foundation.rememberScrollState(),
        onScrub: (Long) -> Unit = {},
        onDeselect: () -> Unit = {},
        clips: List<MediaClip> = listOf(clip("main")),
        audioTracks: List<AudioTrack> = emptyList(),
        audioWaveform: FloatArray = FloatArray(0),
        selectedAudioTrackId: String? = null,
        selectedClipId: String? = null,
        startMultiSelectMode: Boolean = false,
        startSelectedClipIds: Set<String> = emptySet(),
        playheadMs: Long = 0L,
        scrollState: ScrollState = androidx.compose.foundation.rememberScrollState(),
        textOverlays: List<TextOverlay> = emptyList(),
        onAddMedia: (ClipType) -> Unit = {},
        onDeleteClips: (Set<String>) -> Unit = {},
        onSelectAudioTrack: (String) -> Unit = {},
    ) {
        val multiSelectMode = remember { mutableStateOf(startMultiSelectMode) }
        val selectedClipIds = remember { mutableStateOf(startSelectedClipIds) }
        Box(Modifier.requiredSize(widthDp.dp, heightDp.dp).testTag("timeline-test-root")) {
            VideoTimeline(
                clips = clips,
                audioTracks = audioTracks,
                selectedClipId = selectedClipId,
                selectedAudioTrackId = selectedAudioTrackId,
                textOverlays = textOverlays,
                audioWaveform = audioWaveform,
                totalDurationMs = 120_000L,
                playheadMs = playheadMs,
                multiSelectMode = multiSelectMode.value,
                selectedClipIds = selectedClipIds.value,
                onToggleMultiSelect = {
                    multiSelectMode.value = !multiSelectMode.value
                    if (!multiSelectMode.value) selectedClipIds.value = emptySet()
                },
                onToggleSelectedClip = { id ->
                    selectedClipIds.value = if (id in selectedClipIds.value) selectedClipIds.value - id
                    else selectedClipIds.value + id
                },
                onClearMultiSelection = {
                    multiSelectMode.value = false
                    selectedClipIds.value = emptySet()
                },
                onOpenSpeed = {},
                onOpenTrim = {},
                onAddMedia = onAddMedia,
                onDeleteClips = onDeleteClips,
                onSelectAudioTrack = onSelectAudioTrack,
                scrollState = scrollState,
                vScrollState = vScrollState,
                onScrub = onScrub,
                onDeselect = onDeselect,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }

    @Test
    fun mainVideoLaneStaysFixedAt52DpRegardlessOfViewportAndSupportingRows() {
        assertEquals(76.dp, mainVideoLaneHeight(720f, hasMainVideo = true))
        assertEquals(76.dp, mainVideoLaneHeight(720f, hasMainVideo = true, supportingLanesHeightDp = 720f))
        assertEquals(76.dp, mainVideoLaneHeight(720f, hasMainVideo = true, hasWaveformStrip = true))
        assertEquals(76.dp, mainVideoLaneHeight(400f, hasMainVideo = true, hasWaveformStrip = true))
        assertEquals(76.dp, mainVideoLaneHeight(300f, hasMainVideo = true, hasWaveformStrip = true))
        assertEquals(76.dp, mainVideoLaneHeight(400f, hasMainVideo = true, supportingLanesHeightDp = 70f, hasWaveformStrip = true))
        assertEquals(76.dp, mainVideoLaneHeight(200f, hasMainVideo = true))
        assertEquals(0.dp, mainVideoLaneHeight(720f, hasMainVideo = false))
    }

    @Test
    fun compactHeightCountsOnlyPopulatedRowsForTheParentEditorLayout() {
        val empty = EditorState()
        val singleMain = EditorState(
            project = Project(id = "p", name = "Project", durationMs = 30_000L, clips = listOf(clip("main"))),
        )
        val mainAndOverlay = EditorState(
            project = Project(
                id = "p", name = "Project", durationMs = 30_000L,
                clips = listOf(clip("main"), clip("overlay", type = ClipType.OVERLAY, trackIndex = 1)),
            ),
        )

        // Reference layout: + slim Add audio/text/overlay rows.
        assertEquals(210.dp, compactTimelineHeight(empty))
        assertEquals(210.dp, compactTimelineHeight(singleMain))
        assertEquals(220.dp, compactTimelineHeight(mainAndOverlay))
    }

    @Test
    fun timelineUsesFullWidthAndClipsScrollWithTheirContent() {
        val scrollState = ScrollState(0)
        composeRule.setContent {
            workspace(
                widthDp = 360,
                heightDp = 300,
                clips = listOf(
                    clip("main", durationMs = 2_000L),
                    clip("second", offsetMs = 2_000L, durationMs = 2_000L),
                ),
                scrollState = scrollState,
            )
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("timeline-identity-rail", useUnmergedTree = true).assertDoesNotExist()
        val rulerBounds = composeRule.onNodeWithTag("timeline-ruler", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val firstClipBounds = composeRule.onNodeWithTag("timeline-clip-main", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        assertEquals("Ruler and first clip share the full-width time origin", rulerBounds.left, firstClipBounds.left, 1f)

        // T4 (LN-4): floating lane identity chips are deleted — identity
        // is conveyed by lane order and clip content alone.
        composeRule.onNodeWithText("Main video · V1", useUnmergedTree = true).assertDoesNotExist()
        // A short clip fully inside the window: semantics bounds of a
        // clip wider than the viewport are window-clipped and cannot
        // track scroll (same pattern as the passing
        // mainVideoTrackScrollsWithItsClipDuringHorizontalScroll).
        val clipNode = composeRule.onNodeWithTag("timeline-clip-second", useUnmergedTree = true)
        val clipBefore = clipNode.fetchSemanticsNode().boundsInRoot
        val rulerTick = composeRule.onNodeWithTag("timeline-ruler-label-2", useUnmergedTree = true)
        val rulerTickBefore = rulerTick.fetchSemanticsNode().boundsInRoot.left

        // Ruler drags intentionally scrub; drive the shared state directly to
        // verify that the ruler and the clips stay synchronized.
        composeRule.runOnIdle { scrollState.dispatchRawDelta(40f) }
        composeRule.waitForIdle()
        assertTrue("The shared horizontal scroll state advances", scrollState.value > 0)
        // Same centre-delta pattern as
        // mainVideoTrackScrollsWithItsClipDuringHorizontalScroll: the
        // clip's centre tracks the shared scroll state exactly.
        assertEquals(
            "Clips scroll with their lane content",
            clipBefore.center.x - 40f,
            clipNode.fetchSemanticsNode().boundsInRoot.center.x,
            3f
        )
        assertTrue("Ruler labels move with the same timeline scroll", rulerTick.fetchSemanticsNode().boundsInRoot.left < rulerTickBefore)
    }

    @Test
    fun pinnedHeaderSwipeAdvancesTheSameSharedHorizontalScrollState() {
        val scrollState = ScrollState(0)
        composeRule.setContent {
            workspace(
                widthDp = 360,
                heightDp = 300,
                clips = listOf(clip("main", durationMs = 120_000L)),
                scrollState = scrollState,
            )
        }
        composeRule.waitForIdle()
        composeRule.runOnIdle { assertTrue("Fixture must have horizontal overflow", scrollState.maxValue > 0) }

        val gapBounds = composeRule.onNodeWithTag("timeline-header-scroll-gap", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot
        val expectedGapHeightPx = with(composeRule.density) { 4.dp.toPx() }
        assertEquals("The visual gap stays compact", expectedGapHeightPx, gapBounds.height, 1f)
        val panTargetBounds = composeRule.onNodeWithTag("timeline-header-pan-target", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot
        val minimumPanTargetHeightPx = with(composeRule.density) { 48.dp.toPx() }
        assertTrue(
            "The existing V1 row should provide a larger native pan target: $panTargetBounds",
            panTargetBounds.height >= minimumPanTargetHeightPx
        )
        val timelineRoot = composeRule.onNodeWithTag("timeline-test-root", useUnmergedTree = true)
        val rootBounds = timelineRoot.fetchSemanticsNode().boundsInRoot
        val panYInRoot = panTargetBounds.center.y - rootBounds.top
        assertTrue(
            "The V1 pan target should be inside the visible timeline viewport",
            panYInRoot in 0f..rootBounds.height
        )
        timelineRoot.performTouchInput {
            val y = panYInRoot
            swipe(
                start = Offset(width * 0.85f, y),
                end = Offset(width * 0.15f, y),
                durationMillis = 200
            )
        }
        composeRule.waitForIdle()
        assertTrue(
            "A leftward header swipe advances the shared timeline; value=${scrollState.value}, max=${scrollState.maxValue}",
            scrollState.value > 0
        )
    }

    @Test
    fun waveformDoesNotExpandTheFixedHeightMainLane() {
        composeRule.setContent {
            workspace(heightDp = 400, audioWaveform = floatArrayOf(0.1f, 0.7f, 0.3f))
        }
        composeRule.waitForIdle()

        val root = composeRule.onNodeWithTag("timeline-test-root").fetchSemanticsNode().boundsInRoot
        val main = composeRule.onNodeWithContentDescription("Main video track")
            .fetchSemanticsNode().boundsInRoot
        val waveform = composeRule.onNodeWithContentDescription("Source audio waveform").fetchSemanticsNode().boundsInRoot

        assertTrue("The source waveform should remain visible: $waveform", waveform.height > 0f)
        // T4: the waveform strip itself is KEPT under V1 (wave feature);
        // only its floating identity chip was removed (LN-4).
        composeRule.onNodeWithText("V1 · Audio", useUnmergedTree = true).assertDoesNotExist()
        assertEquals("V1 remains the fixed-height 76dp filmstrip lane", 76f, main.height, 1f)
        assertEquals("The separate source-audio lane is a readable 36dp waveform", 36f, waveform.height, 1f)
        assertTrue("The compact timeline leaves unused viewport space below its lanes", root.bottom - waveform.bottom > 150f)
    }

    @Test
    fun populatedSupportingLaneIsAccountedForBeforeMainVideoUsesRemainingSpace() {
        composeRule.setContent {
            workspace(
                heightDp = 400,
                clips = listOf(clip("main"), clip("overlay", type = ClipType.OVERLAY, trackIndex = 1)),
                audioWaveform = floatArrayOf(0.1f, 0.7f, 0.3f),
            )
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithContentDescription("Main video track").assertExists()
        val main = composeRule.onNodeWithTag("timeline-clip-main", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot
        composeRule.onNodeWithContentDescription("Source audio waveform").assertExists()
        composeRule.onNodeWithContentDescription("V2 overlay").assertExists()
        assertEquals("V1 retains its fixed 76dp filmstrip height beside its supporting row", 76f, main.height, 1f)
        val overlay = composeRule.onNodeWithTag("timeline-overlay-clip-overlay", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot
        assertEquals("Grouped overlays retain the touchable 40dp clip height", OVERLAY_CLIP_HEIGHT_DP.toFloat(), overlay.height, 1f)
        composeRule.onNodeWithTag("timeline-overlay-clip-overlay", useUnmergedTree = true).assertExists()
    }

    @Test
    fun cleanTimelineHasNoDuplicateHeaderOrInlineAddControl() {
        composeRule.setContent { workspace() }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Timeline").assertDoesNotExist()
        composeRule.onNodeWithTag("timeline-header").assertDoesNotExist()
        composeRule.onNodeWithTag("timeline-header-add-media").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("Add media").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("Add video media").assertDoesNotExist()
        composeRule.onNodeWithTag("timeline-add-media").assertDoesNotExist()
        composeRule.onNodeWithTag("timeline-add-at-end").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("Add Clip").assertDoesNotExist()
        composeRule.onNodeWithTag("timeline-overflow").assertDoesNotExist()
        composeRule.onNodeWithTag("timeline-ruler", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithContentDescription("Main video track").assertExists()
    }

    @Test
    fun selectedClipStillLeavesTimelineFreeOfPlusAndOverflowButtons() {
        composeRule.setContent { workspace(widthDp = 320, selectedClipId = "main") }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("timeline-header").assertDoesNotExist()
        composeRule.onNodeWithTag("timeline-add-media").assertDoesNotExist()
        composeRule.onNodeWithTag("timeline-add-at-end").assertDoesNotExist()
        composeRule.onNodeWithTag("timeline-overflow").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("Main video track").assertExists()
        composeRule.onNodeWithTag("timeline-ruler", useUnmergedTree = true).assertExists()
    }

    @Test
    fun bulkDeleteStillReceivesSelectedClipIdsInMultiSelectMode() {
        val deleted = mutableStateOf<Set<String>?>(null)
        composeRule.setContent {
            workspace(
                clips = listOf(
                    clip("main-a", durationMs = 2_000L),
                    clip("main-b", offsetMs = 2_000L, durationMs = 2_000L),
                ),
                startMultiSelectMode = true,
                onDeleteClips = { deleted.value = it },
            )
        }

        composeRule.onNodeWithText("0 selected").assertExists()
        composeRule.onNodeWithTag("timeline-clip-main-a", useUnmergedTree = true).performTouchInput { click() }
        composeRule.onNodeWithTag("timeline-clip-main-b", useUnmergedTree = true).performTouchInput { click() }
        composeRule.onNodeWithText("2 selected").assertExists()
        composeRule.onNodeWithTag("timeline-multiselect-actions").performClick()
        composeRule.onNodeWithText("Delete selected").performClick()

        composeRule.runOnIdle { assertEquals(setOf("main-a", "main-b"), deleted.value) }
    }

    @Test
    fun timelineNoLongerExposesOrphanedOverflowMenuActions() {
        composeRule.setContent { workspace() }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("timeline-overflow").assertDoesNotExist()
        composeRule.onNodeWithTag("timeline-reveal-playhead").assertDoesNotExist()
        composeRule.onNodeWithText("Reveal playhead").assertDoesNotExist()
        composeRule.onNodeWithText("Select multiple clips").assertDoesNotExist()
        composeRule.onNodeWithText("Magnetic snapping").assertDoesNotExist()
        composeRule.onNodeWithText("Snap to beat").assertDoesNotExist()
        composeRule.onNodeWithText("Ripple edit").assertDoesNotExist()
    }

    @Test
    fun mainVideoTrackScrollsWithItsClipDuringHorizontalScroll() {
        val scrollState = ScrollState(0)
        composeRule.setContent {
            workspace(
                clips = listOf(
                    clip("earlier", durationMs = 2_000L),
                    clip("main", offsetMs = 2_000L, durationMs = 2_000L),
                ),
                scrollState = scrollState,
            )
        }
        composeRule.waitForIdle()
        val rail = composeRule.onNodeWithContentDescription("Main video track")
        val mainClip = composeRule.onNodeWithTag("timeline-clip-main", useUnmergedTree = true)
        val railBefore = rail.fetchSemanticsNode().boundsInRoot
        val clipBefore = mainClip.fetchSemanticsNode().boundsInRoot

        composeRule.runOnIdle { scrollState.dispatchRawDelta(30f) }
        composeRule.waitForIdle()
        val railAfter = rail.fetchSemanticsNode().boundsInRoot
        val clipAfter = mainClip.fetchSemanticsNode().boundsInRoot

        // The accessible lane spans the complete timeline content width and
        // is clipped by the viewport, so its reported horizontal center is
        // not a scrolling position. The clip tag is the actual content item.
        assertEquals(clipBefore.center.x - 30f, clipAfter.center.x, 3f)
        assertEquals("V1 semantics stay bounded to the fixed 76dp filmstrip row", 76f, railAfter.height, 1f)
        assertTrue(
            "Accessible V1 row should contain its actual clip: row=$railAfter clip=$clipAfter",
            clipAfter.center.y in railAfter.top..railAfter.bottom,
        )
    }

    @Test
    fun onlyOccupiedOverlayAndTextLanesAppearWithoutEmptyFakeTracks() {
        composeRule.setContent {
            workspace(
                clips = listOf(
                    clip("main"),
                    clip("overlay", type = ClipType.OVERLAY, trackIndex = 1),
                ),
                textOverlays = listOf(TextOverlay(id = "title", text = "Hello")),
            )
        }

        composeRule.onNodeWithContentDescription("Main video track").assertExists()
        composeRule.onNodeWithText("V1").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("V2 overlay").assertExists()
        composeRule.onNodeWithContentDescription("Text").assertExists()
        composeRule.onNodeWithContentDescription("V3 overlay").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("Stickers").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("Effects and filters").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("Music").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("Voice and sound effects").assertDoesNotExist()
    }

    @Test
    fun emptyMainLaneIsHiddenButOverlayGapAndPlacementRemainInCompactWorkspace() {
        val overlay = clip("overlay", type = ClipType.OVERLAY, trackIndex = 1, offsetMs = 3_000L)
        composeRule.setContent {
            workspace(heightDp = 180, clips = listOf(overlay))
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithContentDescription("Main video track").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("V2 overlay").assertExists()
        val chip = composeRule.onNodeWithTag("timeline-overlay-clip-overlay", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot
        // There is no identity gutter: V2 remains at its original 3s
        // project offset from the shared timeline origin (54dp/s).
        assertTrue("Overlay's intentional 3s gap should remain visible: $chip", chip.left >= 3_000f * 0.054f - 2f)
        assertTrue("Overlay chip should remain touchable in the compact viewport", chip.width > 0f && chip.height > 0f)
    }

    @Test
    fun emptyMainLaneAndSupportingLayerStayAlignedInFullHeightWorkspace() {
        composeRule.setContent {
            workspace(
                heightDp = 500,
                clips = listOf(clip("overlay", type = ClipType.OVERLAY, trackIndex = 1, offsetMs = 3_000L)),
            )
        }
        composeRule.onNodeWithContentDescription("Main video track").assertDoesNotExist()
        val rail = composeRule.onNodeWithContentDescription("V2 overlay").fetchSemanticsNode().boundsInRoot
        val chip = composeRule.onNodeWithTag("timeline-overlay-clip-overlay", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot
        assertTrue("V2 label must align with its visible layer: rail=$rail chip=$chip", kotlin.math.abs(rail.center.y - chip.center.y) < 12f)
    }

    @Test
    fun audioSelectionStartsEmptyAndSelectingAnyLaneCallsTheRealSelectionAction() {
        val selectedId = mutableStateOf<String?>(null)
        composeRule.setContent {
            workspace(
                clips = emptyList(),
                selectedAudioTrackId = selectedId.value,
                audioTracks = listOf(
                    AudioTrack("music-a", "Music A", "file:///music-a.wav", trimEndMs = 4_000L),
                    AudioTrack("music-b", "Music B", "file:///music-b.wav", trimEndMs = 4_000L),
                ),
                onSelectAudioTrack = { selectedId.value = it },
            )
        }
        val secondTrack = composeRule.onNodeWithTag("timeline-audio-track-music-b", useUnmergedTree = true)
        secondTrack.assertIsNotSelected()
        secondTrack
            .performClick()
        composeRule.runOnIdle { assertEquals("music-b", selectedId.value) }
        secondTrack.assertIsSelected()
    }

    @Test
    fun tappingEmptyViewportStillDeselects() {
        val deselected = AtomicBoolean(false)
        composeRule.setContent {
            workspace(onDeselect = { deselected.set(true) })
        }
        val timelineRoot = composeRule.onNodeWithTag("timeline-test-root", useUnmergedTree = true)
        val rootBounds = timelineRoot.fetchSemanticsNode().boundsInRoot
        val insetPx = with(composeRule.density) { 8.dp.toPx() }
        val emptyViewportPoint = Offset(rootBounds.width - insetPx, rootBounds.height - insetPx)
        timelineRoot.performTouchInput { click(emptyViewportPoint) }
        composeRule.runOnIdle {
            assertTrue("A tap on empty timeline space should deselect", deselected.get())
        }
    }

    @Test
    fun rulerSeekUsesTimeCanvasOriginNotPinnedRailWidth() {
        val scrubbedMs = AtomicLong(-1L)
        val deselected = AtomicBoolean(false)
        composeRule.setContent {
            workspace(
                onScrub = scrubbedMs::set,
                onDeselect = { deselected.set(true) }
            )
        }
        val ruler = composeRule.onNodeWithTag("timeline-ruler", useUnmergedTree = true)
        val rulerBounds = ruler.fetchSemanticsNode().boundsInRoot
        val gapBounds = composeRule.onNodeWithTag("timeline-header-scroll-gap", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot
        assertTrue(
            "The scroll gap must begin below the ruler; ruler=$rulerBounds, gap=$gapBounds",
            gapBounds.top >= rulerBounds.bottom - 1f
        )
        val timelineRoot = composeRule.onNodeWithTag("timeline-test-root", useUnmergedTree = true)
        val rootBounds = timelineRoot.fetchSemanticsNode().boundsInRoot
        val tapInRoot = Offset(
            rulerBounds.left + 108f * composeRule.density.density,
            rulerBounds.center.y
        )
        assertTrue(
            "The 2s ruler tap must be inside the visible ruler and timeline root; " +
                "point=$tapInRoot, ruler=$rulerBounds, root=$rootBounds",
            tapInRoot.x in rulerBounds.left..rulerBounds.right &&
                tapInRoot.y in rulerBounds.top..rulerBounds.bottom &&
                tapInRoot.x in rootBounds.left..rootBounds.right &&
                tapInRoot.y in rootBounds.top..rootBounds.bottom
        )
        timelineRoot.performTouchInput {
            click(Offset(tapInRoot.x - rootBounds.left, tapInRoot.y - rootBounds.top))
        }
        // Single-tap seek is delayed to distinguish it from double-tap-to-fit.
        // Advance the Compose clock through that timeout for a deterministic callback.
        composeRule.mainClock.advanceTimeBy(600L)
        composeRule.waitForIdle()
        composeRule.runOnIdle {
            val actualScrubbedMs = scrubbedMs.get()
            assertTrue(
                "108dp at 54dp/s must seek 2s without deselecting: scrubbed=$actualScrubbedMs, " +
                    "deselected=${deselected.get()}, " +
                    "ruler=$rulerBounds, gap=$gapBounds",
                !deselected.get() && kotlin.math.abs(actualScrubbedMs - 2_000L) <= 2L
            )
        }
    }

    @Test
    fun compactRulerHasNoSecGutterAndStartsAtTheSameOriginAsTheVideoLane() {
        composeRule.setContent { workspace() }
        composeRule.onNodeWithText("SEC").assertDoesNotExist()

        val ruler = composeRule.onNodeWithTag("timeline-ruler", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot
        val main = composeRule.onNodeWithContentDescription("Main video track")
            .fetchSemanticsNode().boundsInRoot
        assertEquals("Ruler uses the compact 24dp height", 24f, ruler.height, 1f)
        assertEquals("Ruler and V1 share the same 00:00 origin", ruler.left, main.left, 0.5f)
    }

    @Test
    fun compactHeightLetsSupportingLanesScrollIntoViewWithTheirRail() {
        val vertical = ScrollState(0)
        composeRule.setContent {
            workspace(heightDp = 180, vScrollState = vertical,
                clips = listOf(clip("main")) + (1..4).map { layer ->
                    clip("overlay-$layer", ClipType.OVERLAY, layer, durationMs = 2_000L)
                })
        }
        composeRule.waitForIdle()
        // Overlay rows scroll in their own area BELOW the pinned Main
        // lane (V2 directly below Main; V5 lowest in timeline = frontmost
        // in preview/export). Main stays visible at all times.
        val mainBounds = composeRule.onNodeWithContentDescription("Main video track")
            .assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val rail = composeRule.onNodeWithContentDescription("V2 overlay").fetchSemanticsNode().boundsInRoot
        val chip = composeRule.onNodeWithTag("timeline-overlay-clip-overlay-1", useUnmergedTree = true)
            .assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertTrue("V2 overlay row must sit below Main: main=$mainBounds chip=$chip", chip.top >= mainBounds.bottom - 2f)
        assertTrue("Lane identity follows its clip: rail=$rail chip=$chip", kotlin.math.abs(rail.center.y - chip.center.y) < 12f * composeRule.density.density)
        composeRule.runOnIdle {
            assertTrue("Compact timeline must retain a vertical scroll range", vertical.maxValue > 0)
            vertical.dispatchRawDelta(vertical.maxValue.toFloat())
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("Main video track").assertIsDisplayed()
        composeRule.onNodeWithTag("timeline-overlay-clip-overlay-4", useUnmergedTree = true)
            .assertIsDisplayed()
    }

    private fun contrastRatio(foreground: Color, background: Color): Double {
        val foregroundLuminance = foreground.luminance().toDouble()
        val backgroundLuminance = background.luminance().toDouble()
        return (maxOf(foregroundLuminance, backgroundLuminance) + 0.05) /
            (minOf(foregroundLuminance, backgroundLuminance) + 0.05)
    }
}
