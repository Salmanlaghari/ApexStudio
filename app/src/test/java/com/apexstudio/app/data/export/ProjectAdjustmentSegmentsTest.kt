package com.apexstudio.app.data.export

import com.apexstudio.app.domain.color.AdjustmentStackResolver
import com.apexstudio.app.domain.model.AdjustmentLayerClip
import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.domain.model.Keyframe
import com.apexstudio.app.domain.model.KeyframeTrack
import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.domain.model.Project
import com.apexstudio.app.domain.model.StickerOverlay
import com.apexstudio.app.domain.model.TextOverlay
import com.apexstudio.app.domain.model.VideoAdjustments
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Segment-split export planning (PR-B): boundaries, per-segment stacks,
 * source re-derivation, overlay re-basing, fail-closed combinations, and
 * the legacy invariant (no layers -> fragments identical to plan entries).
 */
class ProjectAdjustmentSegmentsTest {

    private fun clip(
        id: String = "v1",
        durationMs: Long = 10_000L,
        trimStartMs: Long = 0L,
        trimEndMs: Long = 10_000L
    ) = MediaClip(
        id = id,
        name = id,
        uri = "file:///$id.mp4",
        durationMs = durationMs,
        trimStartMs = trimStartMs,
        trimEndMs = trimEndMs,
        trackIndex = 0,
        type = ClipType.VIDEO
    )

    private fun layer(id: String, offset: Long, duration: Long) = AdjustmentLayerClip(
        id = id,
        timelineOffsetMs = offset,
        durationMs = duration,
        adjustments = VideoAdjustments(contrast = 1.4f)
    )

    private fun projectWith(clips: List<MediaClip>, layers: List<AdjustmentLayerClip>) = Project(
        id = "p",
        name = "p",
        durationMs = 10_000L,
        clips = clips,
        adjustmentLayers = layers
    )

    private fun configFor(project: Project) = ExportEngine.ExportConfig(
        adjustmentLayers = project.adjustmentLayers,
        hiddenAdjustmentLayers = project.hiddenAdjustmentLayers,
        colorStudioGrade = project.colorStudioGrade
    )

    @Test
    fun `no layers yields one fragment per entry identical to the plan`() {
        val clips = listOf(clip("a", 5_000L, 0L, 5_000L), clip("b", 5_000L, 0L, 5_000L))
        val plan = ProjectTransitionTimeline.build(clips)
        val segments = ProjectAdjustmentSegments.split(plan, projectWith(clips, emptyList()))

        assertEquals(plan.entries.size, segments.size)
        segments.zip(plan.entries).forEach { (segment, entry) ->
            assertEquals(entry.timelineStartMs, segment.timelineStartMs)
            assertEquals(entry.timelineEndMs, segment.timelineEndMs)
            assertEquals(entry.sourceStartMs, segment.sourceStartMs)
            assertEquals(entry.sourceEndMs, segment.sourceEndMs)
        }
    }

    @Test
    fun `layer boundary inside a clip splits it with re-derived source bounds`() {
        val clips = listOf(clip(trimStartMs = 1_000L, trimEndMs = 9_000L)) // 8s output
        val project = projectWith(clips, listOf(layer("l1", 3_000L, 2_000L))) // [3000, 5000)
        val plan = ProjectTransitionTimeline.build(clips)
        val segments = ProjectAdjustmentSegments.split(plan, project)

        assertEquals(3, segments.size)
        assertEquals(listOf(0L, 3_000L, 5_000L), segments.map { it.timelineStartMs })
        assertEquals(listOf(3_000L, 5_000L, 8_000L), segments.map { it.timelineEndMs })
        // Source bounds follow the trim: output 3000 -> source 4000, etc.
        assertEquals(listOf(1_000L, 4_000L, 6_000L), segments.map { it.sourceStartMs })
        assertEquals(listOf(4_000L, 6_000L, 9_000L), segments.map { it.sourceEndMs })
        // Timestamps are continuous and total duration is preserved.
        assertEquals(plan.durationMs, segments.sumOf { it.durationMs })
    }

    @Test
    fun `per segment stacks match the resolver at segment midpoints`() {
        val clips = listOf(clip())
        val project = projectWith(
            clips,
            listOf(layer("a", 1_000L, 5_000L), layer("b", 4_000L, 5_000L))
        )
        val plan = ProjectTransitionTimeline.build(clips)
        val segments = ProjectAdjustmentSegments.split(plan, project)

        fun activeIds(tMs: Long) =
            AdjustmentStackResolver.resolve(project, tMs).activeLayers.map { it.id }

        assertEquals(5, segments.size)
        segments.forEach { segment ->
            assertEquals(activeIds(segment.timelineStartMs), activeIds(segment.resolveTimeMs))
            assertEquals(activeIds(segment.timelineEndMs - 1), activeIds(segment.resolveTimeMs))
        }
        assertEquals(listOf("a"), activeIds(segments[1].resolveTimeMs))
        assertEquals(listOf("a", "b"), activeIds(segments[2].resolveTimeMs))
        assertEquals(listOf("b"), activeIds(segments[3].resolveTimeMs))
        assertTrue(activeIds(segments[4].resolveTimeMs).isEmpty())
    }

    @Test
    fun `layer covering the whole timeline does not split anything`() {
        val clips = listOf(clip())
        val project = projectWith(clips, listOf(layer("full", 0L, 10_000L)))
        val plan = ProjectTransitionTimeline.build(clips)
        val segments = ProjectAdjustmentSegments.split(plan, project)

        assertEquals(1, segments.size)
        assertEquals(listOf("full"), AdjustmentStackResolver.resolve(project, segments[0].resolveTimeMs)
            .activeLayers.map { it.id })
    }

    @Test
    fun `captions are re-based onto fragment clocks`() {
        val inside = TextOverlay(id = "t1", text = "inside", startMs = 3_500L, endMs = 4_500L)
        val spanning = TextOverlay(id = "t2", text = "span", startMs = 2_000L, endMs = 6_000L)
        val outside = TextOverlay(id = "t3", text = "out", startMs = 7_000L, endMs = 8_000L)

        val result = ProjectAdjustmentSegments.captionsForSegment(
            listOf(inside, spanning, outside), clipOutputOffsetMs = 3_000L, segmentDurationMs = 2_000L
        )

        assertNotNull(result)
        assertEquals(listOf("t1", "t2"), result!!.map { it.id })
        assertEquals(500L, result[0].startMs)
        assertEquals(1_500L, result[0].endMs)
        // Spanning caption is clipped to the fragment.
        assertEquals(0L, result[1].startMs)
        assertEquals(2_000L, result[1].endMs)
    }

    @Test
    fun `keyframed caption spanning a boundary fails closed`() {
        val keyframed = TextOverlay(
            id = "tk",
            text = "kf",
            startMs = 2_000L,
            endMs = 6_000L,
            keyframes = KeyframeTrack(listOf(Keyframe(id = "k1", timeMs = 3_000L)))
        )
        assertNull(
            ProjectAdjustmentSegments.captionsForSegment(
                listOf(keyframed), clipOutputOffsetMs = 3_000L, segmentDurationMs = 2_000L
            )
        )
    }

    @Test
    fun `stickers are re-based and keyframed spanning stickers fail closed`() {
        val sticker = StickerOverlay(id = "s1", startMs = 3_500L, endMs = 4_500L)
        val result = ProjectAdjustmentSegments.stickersForSegment(
            listOf(sticker), clipOutputOffsetMs = 3_000L, segmentDurationMs = 2_000L
        )
        assertEquals(500L, result!![0].startMs)
        assertEquals(1_500L, result[0].endMs)

        val keyframed = sticker.copy(
            id = "s2",
            startMs = 2_000L,
            endMs = 6_000L,
            keyframes = KeyframeTrack(listOf(Keyframe(id = "k1", timeMs = 3_000L)))
        )
        assertNull(
            ProjectAdjustmentSegments.stickersForSegment(
                listOf(keyframed), clipOutputOffsetMs = 3_000L, segmentDurationMs = 2_000L
            )
        )
    }

    @Test
    fun `gate allows a plain layered project and legacy projects`() {
        val clips = listOf(clip())
        val layered = projectWith(clips, listOf(layer("l1", 2_000L, 3_000L)))
        assertNull(adjustmentLayerExportUnsupportedReason(clips, configFor(layered)))
        assertNull(adjustmentLayerExportUnsupportedReason(clips, ExportEngine.ExportConfig()))
    }

    @Test
    fun `gate blocks layers combined with transitions`() {
        val clips = listOf(clip("a", 5_000L, 0L, 5_000L), clip("b", 5_000L, 0L, 5_000L))
        val layered = projectWith(clips, listOf(layer("l1", 2_000L, 3_000L)))
        val config = configFor(layered).copy(
            clipTransitions = listOf(
                com.apexstudio.app.domain.model.ClipTransition(
                    id = "tr1", fromClipId = "a", toClipId = "b", durationMs = 500L
                )
            )
        )
        val plan = ProjectTransitionTimeline.build(clips, config.clipTransitions)
        assertTrue(plan.transitions.isNotEmpty())
        assertNotNull(adjustmentLayerExportUnsupportedReason(clips, config))
    }

    @Test
    fun `whole project preflight no longer blocks active layers`() {
        val layered = projectWith(listOf(clip()), listOf(layer("l1", 0L, 5_000L)))
        val state = com.apexstudio.app.presentation.state.EditorState(project = layered)
        assertNull(
            com.apexstudio.app.presentation.viewmodel.projectVisualScopeUnsupportedReason(state)
        )
        // ...while the single-clip block still fires.
        assertNotNull(
            com.apexstudio.app.presentation.viewmodel.activeAdjustmentLayerExportBlockReason(layered)
        )
    }
}
