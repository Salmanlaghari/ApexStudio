package com.apexstudio.app.domain.color

import com.apexstudio.app.domain.model.AdjustmentLayerClip
import com.apexstudio.app.domain.model.Project
import com.apexstudio.app.domain.model.VideoAdjustments
import org.junit.Assert.assertEquals
import org.junit.Test

class SegmentBoundariesTest {

    private fun layer(id: String, offset: Long, duration: Long, enabled: Boolean = true) =
        AdjustmentLayerClip(
            id = id,
            timelineOffsetMs = offset,
            durationMs = duration,
            enabled = enabled,
            adjustments = VideoAdjustments(contrast = 1.5f)
        )

    private fun project(layers: List<AdjustmentLayerClip>) = Project(
        id = "p1",
        name = "Test",
        durationMs = 10_000L,
        adjustmentLayers = layers
    )

    @Test
    fun noLayersCollapsesToSingleSegment() {
        assertEquals(
            listOf(0L, 10_000L),
            AdjustmentStackResolver.segmentBoundaries(project(emptyList()), 10_000L)
        )
    }

    @Test
    fun singleLayerCuts() {
        val boundaries = AdjustmentStackResolver.segmentBoundaries(
            project(listOf(layer("a", 2_000L, 3_000L))), 10_000L
        )
        assertEquals(listOf(0L, 2_000L, 5_000L, 10_000L), boundaries)
    }

    @Test
    fun overlappingAndNestedLayers() {
        val boundaries = AdjustmentStackResolver.segmentBoundaries(
            project(
                listOf(
                    layer("a", 1_000L, 8_000L),
                    layer("b", 3_000L, 2_000L)
                )
            ),
            10_000L
        )
        assertEquals(listOf(0L, 1_000L, 3_000L, 5_000L, 9_000L, 10_000L), boundaries)
    }

    @Test
    fun cutsOutsideTimelineAreClamped() {
        val boundaries = AdjustmentStackResolver.segmentBoundaries(
            project(listOf(layer("a", -2_000L, 20_000L))), 10_000L
        )
        assertEquals(listOf(0L, 10_000L), boundaries)
    }

    @Test
    fun sharedBoundariesAreDeduplicated() {
        val boundaries = AdjustmentStackResolver.segmentBoundaries(
            project(
                listOf(
                    layer("a", 2_000L, 3_000L),
                    layer("b", 5_000L, 2_000L)
                )
            ),
            10_000L
        )
        assertEquals(listOf(0L, 2_000L, 5_000L, 7_000L, 10_000L), boundaries)
    }

    @Test
    fun disabledLayersProduceNoCuts() {
        val boundaries = AdjustmentStackResolver.segmentBoundaries(
            project(listOf(layer("a", 2_000L, 3_000L, enabled = false))), 10_000L
        )
        assertEquals(listOf(0L, 10_000L), boundaries)
    }

    @Test
    fun segmentCountGuardrail() {
        // Segments <= 2 * layerCount + 1 by construction.
        val layers = (0 until 5).map { layer("l$it", it * 1_000L, 500L) }
        val boundaries = AdjustmentStackResolver.segmentBoundaries(project(layers), 10_000L)
        assertEquals(true, boundaries.size - 1 <= 2 * layers.size + 1)
    }
}
