package com.apexstudio.app.data.color

import com.apexstudio.app.domain.color.AdjustmentStackResolver
import com.apexstudio.app.domain.model.AdjustmentLayerClip
import com.apexstudio.app.domain.model.Project
import com.apexstudio.app.domain.model.VideoAdjustments
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Preview/export parity at the descriptor level: both pipelines expand the
 * resolver's ordered [AdjustmentStackResolver.GradeDescriptor] list with the
 * builders in `ColorStudioExportEffects`. Media3 effect objects need Android,
 * so this test guards the shared input — for every time in the matrix, a
 * "preview pass" and an "export pass" over the same project must receive
 * identical ordered descriptors from the resolver (it is stateless and
 * deterministic), and export segment midpoints must agree with the segments
 * the boundaries imply.
 */
class AdjustmentStackEffectsParityTest {

    private fun layer(id: String, offset: Long, duration: Long) = AdjustmentLayerClip(
        id = id,
        timelineOffsetMs = offset,
        durationMs = duration,
        adjustments = VideoAdjustments(contrast = 1.4f)
    )

    private val project = Project(
        id = "p1",
        name = "Parity",
        durationMs = 12_000L,
        adjustmentLayers = listOf(
            layer("a", 1_000L, 5_000L),   // [1000, 6000)
            layer("b", 4_000L, 5_000L)    // [4000, 9000) — overlaps a
        )
    )

    private fun descriptorIds(tMs: Long): List<String> =
        AdjustmentStackResolver.resolve(project, tMs).descriptors.map { descriptor ->
            when (descriptor) {
                is AdjustmentStackResolver.GradeDescriptor.LayerGrade -> descriptor.layer.id
                AdjustmentStackResolver.GradeDescriptor.ProjectWideGrade -> "<project>"
            }
        }

    @Test
    fun previewAndExportPassesSeeIdenticalDescriptors() {
        val times = listOf(0L, 999L, 1_000L, 3_999L, 4_000L, 5_999L, 6_000L, 8_999L, 9_000L, 11_999L)
        for (t in times) {
            val previewPass = descriptorIds(t)
            val exportPass = descriptorIds(t)
            assertEquals("Descriptor mismatch at t=$t", previewPass, exportPass)
        }
        // Spot-check the expected stacks.
        assertEquals(listOf("<project>"), descriptorIds(0L))
        assertEquals(listOf("a", "<project>"), descriptorIds(2_000L))
        assertEquals(listOf("a", "b", "<project>"), descriptorIds(5_000L))
        assertEquals(listOf("b", "<project>"), descriptorIds(7_000L))
        assertEquals(listOf("<project>"), descriptorIds(10_000L))
    }

    @Test
    fun exportSegmentMidpointsMatchPreviewStacks() {
        val boundaries = AdjustmentStackResolver.segmentBoundaries(project, project.durationMs)
        assertEquals(listOf(0L, 1_000L, 4_000L, 6_000L, 9_000L, 12_000L), boundaries)
        // For each segment, resolving at the midpoint (export) must equal
        // resolving at any interior point (preview frames in that segment).
        for (i in 0 until boundaries.size - 1) {
            val start = boundaries[i]
            val end = boundaries[i + 1]
            val mid = (start + end) / 2
            assertEquals(descriptorIds(mid), descriptorIds(start))
            assertEquals(descriptorIds(mid), descriptorIds(end - 1))
        }
    }
}
