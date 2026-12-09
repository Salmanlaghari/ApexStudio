package com.apexstudio.app.domain.color

import com.apexstudio.app.domain.model.AdjustmentLayerClip
import com.apexstudio.app.domain.model.Project
import com.apexstudio.app.domain.model.ProjectLutSettings
import com.apexstudio.app.domain.model.VideoAdjustments
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdjustmentStackResolverTest {

    private fun layer(
        id: String,
        offset: Long,
        duration: Long,
        enabled: Boolean = true,
        contrast: Float = 1.5f
    ) = AdjustmentLayerClip(
        id = id,
        name = id,
        timelineOffsetMs = offset,
        durationMs = duration,
        enabled = enabled,
        adjustments = VideoAdjustments(contrast = contrast)
    )

    private fun project(
        layers: List<AdjustmentLayerClip>,
        hidden: Set<String> = emptySet()
    ) = Project(
        id = "p1",
        name = "Test",
        durationMs = 60_000L,
        adjustmentLayers = layers,
        hiddenAdjustmentLayers = hidden
    )

    @Test
    fun emptyProjectIsLegacyPath() {
        val stack = AdjustmentStackResolver.resolve(project(emptyList()), 1_000L)
        assertTrue(stack.isLegacyPath)
        assertTrue(stack.activeLayers.isEmpty())
        // Only the project-wide grade descriptor remains.
        assertEquals(
            listOf(AdjustmentStackResolver.GradeDescriptor.ProjectWideGrade),
            stack.descriptors
        )
    }

    @Test
    fun halfOpenBoundaries() {
        val layer = layer("a", offset = 2_000L, duration = 3_000L) // [2000, 5000)
        val project = project(listOf(layer))
        assertTrue(AdjustmentStackResolver.resolve(project, 1_999L).isLegacyPath)
        assertFalse(AdjustmentStackResolver.resolve(project, 2_000L).isLegacyPath)
        assertFalse(AdjustmentStackResolver.resolve(project, 4_999L).isLegacyPath)
        assertTrue(AdjustmentStackResolver.resolve(project, 5_000L).isLegacyPath)
    }

    @Test
    fun stackingOrderIsListOrderBottomToTop() {
        // Non-commutative grades: order must be list order so nobody
        // "optimizes" resolution into a merge later.
        val bottom = layer("bottom", 0L, 10_000L, contrast = 1.2f)
        val top = layer("top", 0L, 10_000L, contrast = 1.8f)
        val stack = AdjustmentStackResolver.resolve(project(listOf(bottom, top)), 5_000L)
        assertEquals(listOf("bottom", "top"), stack.activeLayers.map { it.id })
        val descriptors = stack.descriptors
        assertEquals("bottom", (descriptors[0] as AdjustmentStackResolver.GradeDescriptor.LayerGrade).layer.id)
        assertEquals("top", (descriptors[1] as AdjustmentStackResolver.GradeDescriptor.LayerGrade).layer.id)
        // Project-wide grade is always last.
        assertEquals(AdjustmentStackResolver.GradeDescriptor.ProjectWideGrade, descriptors[2])
    }

    @Test
    fun disabledAndHiddenLayersAreSkipped() {
        val disabled = layer("off", 0L, 10_000L, enabled = false)
        val hidden = layer("hidden", 0L, 10_000L)
        val visible = layer("visible", 0L, 10_000L)
        val project = project(listOf(disabled, hidden, visible), hidden = setOf("hidden"))
        val stack = AdjustmentStackResolver.resolve(project, 5_000L)
        assertEquals(listOf("visible"), stack.activeLayers.map { it.id })
    }

    @Test
    fun gradelessAndZeroDurationLayersNeverActivate() {
        val noGrade = AdjustmentLayerClip(id = "empty", timelineOffsetMs = 0L, durationMs = 10_000L)
        val zeroDuration = layer("zero", 0L, 0L)
        val negativeDuration = layer("neg", 0L, -500L)
        val project = project(listOf(noGrade, zeroDuration, negativeDuration))
        assertTrue(AdjustmentStackResolver.resolve(project, 5_000L).isLegacyPath)
        assertFalse(AdjustmentStackResolver.hasActiveLayers(project))
    }

    @Test
    fun layerWithOnlyLutContributes() {
        val lutOnly = AdjustmentLayerClip(
            id = "lut",
            timelineOffsetMs = 0L,
            durationMs = 10_000L,
            lut = ProjectLutSettings(filterId = "some-preset", intensity = 0.8f)
        )
        val stack = AdjustmentStackResolver.resolve(project(listOf(lutOnly)), 100L)
        assertEquals(listOf("lut"), stack.activeLayers.map { it.id })
    }

    @Test
    fun overlappingPartialCoverage() {
        val a = layer("a", 0L, 4_000L)
        val b = layer("b", 3_000L, 4_000L)
        val project = project(listOf(a, b))
        assertEquals(listOf("a"), AdjustmentStackResolver.resolve(project, 1_000L).activeLayers.map { it.id })
        assertEquals(listOf("a", "b"), AdjustmentStackResolver.resolve(project, 3_500L).activeLayers.map { it.id })
        assertEquals(listOf("b"), AdjustmentStackResolver.resolve(project, 5_000L).activeLayers.map { it.id })
    }

    @Test
    fun stackKeyReflectsActiveLayers() {
        val a = layer("a", 0L, 4_000L)
        val b = layer("b", 3_000L, 4_000L)
        val project = project(listOf(a, b))
        assertEquals("", AdjustmentStackResolver.resolve(project, 8_000L).stackKey)
        assertEquals("a,b", AdjustmentStackResolver.resolve(project, 3_500L).stackKey)
    }
}
