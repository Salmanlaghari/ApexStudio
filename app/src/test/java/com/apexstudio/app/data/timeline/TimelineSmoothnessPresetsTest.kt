package com.apexstudio.app.data.timeline

import com.apexstudio.app.data.filter.GpuColorProfiles
import com.apexstudio.app.data.gl.PackedTransitionGlEffect
import com.apexstudio.app.data.gl.TransitionEngine
import com.apexstudio.app.data.gl.TransitionGlEffect
import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.domain.model.TransitionCategory
import com.apexstudio.app.domain.model.TransitionLibrary
import com.apexstudio.app.presentation.state.EditorState
import com.apexstudio.app.ui.components.timelineTransitionBadgeLayouts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TimelineSmoothnessPresetsTest {

    private fun clip(id: String, durationMs: Long, track: Int = 0, type: ClipType = ClipType.VIDEO) =
        MediaClip(
            id = id,
            name = id,
            uri = "file:///$id.mp4",
            durationMs = durationMs,
            trimStartMs = 0L,
            trimEndMs = durationMs,
            trackIndex = track,
            type = type
        )

    @Test
    fun fixedCenterPlayhead_defaultsEnabled() {
        assertTrue(EditorState().timelinePlayheadCentric)
    }

    @Test
    fun createStaircaseEchoLayers_staggersStartsDecreasesOpacityOnSeparateTracks() {
        val base = clip("main", 5_000L)
        val echoes = TimelineSmoothnessPresets.createStaircaseEchoLayers(
            sourceClip = base,
            sourceStartMs = 1_000L,
            existingClips = listOf(base),
            layerCount = 3,
            staggerMs = 200L,
            baseOpacity = 0.72f,
            opacityStep = 0.20f
        )
        assertEquals(3, echoes.size)
        assertEquals(listOf(1, 2, 3), echoes.map { it.trackIndex })
        assertEquals(listOf(1_200L, 1_400L, 1_600L), echoes.map { it.timelineOffsetMs })
        assertTrue(echoes.all { it.type == ClipType.OVERLAY })
        assertEquals(0.72f, echoes[0].pipOpacity, 0.001f)
        assertEquals(0.52f, echoes[1].pipOpacity, 0.001f)
        assertEquals(0.32f, echoes[2].pipOpacity, 0.001f)
    }

    @Test
    fun computeBeatCutTimestamps_respectsMinSegmentAndBounds() {
        val cuts = TimelineSmoothnessPresets.computeBeatCutTimestamps(
            clipStartMs = 1_000L,
            clipEndMs = 5_000L,
            beatMarkersMs = listOf(500L, 1_100L, 2_000L, 2_100L, 3_200L, 4_900L, 6_000L),
            minSegmentMs = 250L
        )
        assertEquals(listOf(2_000L, 3_200L), cuts)
    }

    @Test
    fun snapPlayheadToNearestSeam_snapsWithinThresholdOnly() {
        val seams = TimelineSmoothnessPresets.collectClipSeamTimesMs(
            listOf(clip("a", 3_000L), clip("b", 4_000L))
        )
        assertEquals(listOf(0L, 3_000L, 7_000L), seams)
        assertEquals(3_000L, TimelineSmoothnessPresets.snapPlayheadToNearestSeam(2_910L, seams, 150L))
        assertEquals(2_500L, TimelineSmoothnessPresets.snapPlayheadToNearestSeam(2_500L, seams, 150L))
    }

    @Test
    fun transitionDurationClamp_andWarmGoldenGrade() {
        assertEquals(100L, TimelineSmoothnessPresets.clampTransitionDurationMs(10L))
        assertEquals(3_000L, TimelineSmoothnessPresets.clampTransitionDurationMs(9_000L))
        assertEquals(650L, TimelineSmoothnessPresets.clampTransitionDurationMs(650L))
        assertEquals(GpuColorProfiles.GOLDEN_HOUR.config, TimelineSmoothnessPresets.warmGoldenGradeConfig())
    }

    @Test
    fun ghostDissolveAndDiamondWipe_sharePreviewAndExportIndicesAndAreMarkedNew() {
        assertEquals(
            TransitionEngine.Companion.TransitionType.GHOST_DISSOLVE,
            TransitionGlEffect.legacyTypeForId("ghost_dissolve")
        )
        assertEquals(
            TransitionEngine.Companion.TransitionType.DIAMOND_WIPE,
            TransitionGlEffect.legacyTypeForId("tr_wip_diamond")
        )
        assertEquals(
            18,
            TransitionGlEffect.legacyShaderTypeCode(TransitionEngine.Companion.TransitionType.GHOST_DISSOLVE)
        )
        assertEquals(
            19,
            TransitionGlEffect.legacyShaderTypeCode(TransitionEngine.Companion.TransitionType.DIAMOND_WIPE)
        )
        assertEquals(18, PackedTransitionGlEffect.builtinTypeIndex("ghost_dissolve"))
        assertEquals(19, PackedTransitionGlEffect.builtinTypeIndex("diamond_wipe"))
        assertEquals(19, PackedTransitionGlEffect.builtinTypeIndex("tr_wip_diamond"))
        assertTrue(PackedTransitionGlEffect.supportsTransitionType("ghost_dissolve"))
        assertTrue(PackedTransitionGlEffect.supportsTransitionType("diamond_wipe"))
        assertEquals(
            TransitionEngine.Companion.TransitionType.GHOST_DISSOLVE,
            TransitionEngine.Companion.TransitionType.fromId("ghost_dissolve")
        )
        assertEquals(
            TransitionEngine.Companion.TransitionType.DIAMOND_WIPE,
            TransitionEngine.Companion.TransitionType.fromId("diamond_wipe")
        )

        val trending = TransitionLibrary.getByCategory(TransitionCategory.TRENDING)
        assertTrue(trending.isNotEmpty())
        assertEquals("New", trending.first().tag)
        assertEquals("New", TransitionLibrary.getById("ghost_dissolve")?.tag)
        assertEquals("New", TransitionLibrary.getById("diamond_wipe")?.tag)
    }

    @Test
    fun transitionBadges_neverDroppedOnShortMainClips() {
        val layouts = timelineTransitionBadgeLayouts(
            junctionTimesMs = listOf(400L, 800L, 1_200L),
            normalBadgeWidthsDp = listOf(34f, 34f, 34f),
            dpPerMs = 0.04f // 16dp apart — shorter than 34dp badge width
        )
        assertEquals(3, layouts.size)
        assertTrue(layouts.all { it.compact })
    }
}
