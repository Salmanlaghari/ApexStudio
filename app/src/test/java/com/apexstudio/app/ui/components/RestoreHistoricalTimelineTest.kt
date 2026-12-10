package com.apexstudio.app.ui.components

import androidx.compose.ui.unit.dp
import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.domain.model.Project
import com.apexstudio.app.presentation.state.EditorState
import com.apexstudio.app.ui.screens.editor.editorPreviewLayoutWeight
import com.apexstudio.app.ui.screens.editor.timelineTrackLayoutWeight
import org.junit.Assert.assertEquals
import org.junit.Test

/** Guards the PR169/170 portrait-forward balance and rendered timeline geometry. */
class RestoreHistoricalTimelineTest {
    private fun clip(id: String, type: ClipType = ClipType.VIDEO, trackIndex: Int = 0) =
        MediaClip(
            id = id,
            name = id,
            uri = "file:///test/$id.mp4",
            durationMs = 30_000L,
            trimEndMs = 30_000L,
            type = type,
            trackIndex = trackIndex,
        )

    @Test
    fun normalModeKeepsThePreviewProminentAndTimelineAvailable() {
        assertEquals(2.25f, editorPreviewLayoutWeight(isTimelineFocused = false), 0f)
        assertEquals(2.25f, editorPreviewLayoutWeight(isTimelineFocused = true), 0f)
        assertEquals(0.9f, timelineTrackLayoutWeight(isTimelineFocused = false), 0f)
        assertEquals(3f, timelineTrackLayoutWeight(isTimelineFocused = true), 0f)
    }

    @Test
    fun timelineKeepsHistoricalRulerV1AndSupportingLayerHeights() {
        // 24 (was 28): preview-space rebalance ordered by Prince,
        // 10 Dec 2026 — the preview pane gets the reclaimed height.
        assertEquals(24, TIMELINE_RULER_HEIGHT_DP)
        // T4 (LN-2): lane heights slimmed to the CapCut spec feel.
        assertEquals(40, OVERLAY_LAYER_HEIGHT_DP)
        assertEquals(32, OVERLAY_FILMSTRIP_HEIGHT_DP)
        assertEquals(32, OVERLAY_CLIP_HEIGHT_DP)
        assertEquals(36, AUDIO_LANE_ROW_HEIGHT_DP)
        assertEquals(30, AUDIO_TRACK_ITEM_HEIGHT_DP)
        assertEquals(52.dp, mainVideoLaneHeight(720f, hasMainVideo = true))
        assertEquals(0.dp, mainVideoLaneHeight(720f, hasMainVideo = false))

        val empty = EditorState()
        val main = EditorState(
            project = Project(id = "p", name = "Project", durationMs = 30_000L, clips = listOf(clip("main"))),
        )
        val withOverlay = EditorState(
            project = Project(
                id = "p",
                name = "Project",
                durationMs = 30_000L,
                clips = listOf(clip("main"), clip("overlay", ClipType.OVERLAY, trackIndex = 1)),
            ),
        )
        assertEquals(24.dp, compactTimelineHeight(empty))
        assertEquals(86.dp, compactTimelineHeight(main))
        assertEquals(146.dp, compactTimelineHeight(main, includeEmptyOverlayLane = true))
        assertEquals(146.dp, compactTimelineHeight(withOverlay))
    }
}
