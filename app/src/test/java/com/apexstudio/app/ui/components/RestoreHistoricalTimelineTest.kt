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
        // The compact ruler preserves preview space.
        assertEquals(24, TIMELINE_RULER_HEIGHT_DP)
        // T4 (LN-2): lane heights slimmed to the CapCut spec feel.
        // Current compact lane dimensions: overlay row/filmstrip/clip.
        assertEquals(40, OVERLAY_LAYER_HEIGHT_DP)
        assertEquals(40, OVERLAY_FILMSTRIP_HEIGHT_DP)
        assertEquals(40, OVERLAY_CLIP_HEIGHT_DP) // full height, Prince 15 Dec 2026
        assertEquals(46, AUDIO_LANE_ROW_HEIGHT_DP)
        assertEquals(40, AUDIO_TRACK_ITEM_HEIGHT_DP)
        assertEquals(36, TEXT_LANE_ROW_HEIGHT_DP) // full height, Prince 15 Dec 2026
        assertEquals(36, STICKER_LANE_ROW_HEIGHT_DP)
        assertEquals(36, FX_LANE_HEIGHT_DP)
        assertEquals(4, TIMELINE_LANE_GAP_DP)
        assertEquals(76.dp, mainVideoLaneHeight(720f, hasMainVideo = true))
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
        // Ruler (24) + pan gap (4) + main row (76), then the top
        // support gap (4) and two empty add rows (30+4 each): 210dp.
        // A populated overlay replaces its empty add row with one 40dp row,
        // so total height is 220dp.
        assertEquals(210.dp, compactTimelineHeight(empty))
        assertEquals(210.dp, compactTimelineHeight(main))
        assertEquals(220.dp, compactTimelineHeight(withOverlay))
    }
}
