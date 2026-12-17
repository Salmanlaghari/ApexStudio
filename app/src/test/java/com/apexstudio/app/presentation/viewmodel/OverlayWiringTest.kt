package com.apexstudio.app.presentation.viewmodel

import com.apexstudio.app.data.animation.ClipAnimationSampling
import com.apexstudio.app.data.filter.FilterColorMatrix
import com.apexstudio.app.data.filter.FilterPreset
import com.apexstudio.app.data.filter.OverlayGrade
import com.apexstudio.app.domain.model.ClipAnimationSettings
import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.domain.model.GpuFilterConfig
import com.apexstudio.app.domain.model.MediaClip
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Overlay wiring (Prince's device-test report, 10 Dec 2026): per-clip
 * features applied to overlay/PiP clips must reach preview AND export.
 * These tests pin the shared resolution (OverlayGrade), the export
 * snapshot (buildPipOverlayExportConfigs) and the preset sampler both
 * PiP render paths use (ClipAnimationSampling).
 */
class OverlayWiringTest {

    private fun overlay(
        gpuFilterConfig: GpuFilterConfig = GpuFilterConfig(),
        projectVideoEffectId: String? = null,
        clipAnimation: ClipAnimationSettings? = null
    ) = MediaClip(
        id = "pip", name = "pip", uri = "file:///pip.mp4",
        durationMs = 5_000L, trimStartMs = 300L, trimEndMs = 4_300L,
        type = ClipType.OVERLAY, trackIndex = 1, timelineOffsetMs = 700L,
        gpuFilterConfig = gpuFilterConfig,
        projectVideoEffectId = projectVideoEffectId,
        clipAnimation = clipAnimation
    )

    @Test
    fun `ungraded overlay resolves no grade`() {
        val clip = overlay()
        assertNull(OverlayGrade.lutPresetId(clip))
        assertNull(OverlayGrade.combinedMatrix(clip))
    }

    @Test
    fun `overlay adjustments produce a non identity matrix`() {
        val clip = overlay(gpuFilterConfig = GpuFilterConfig(brightness = 0.2f, contrast = 1.3f))
        val matrix = OverlayGrade.combinedMatrix(clip)
        assertNotNull(matrix)
        val identity = FilterColorMatrix.getCombinedMatrix()
        assertTrue("graded matrix must differ from identity", !matrix!!.contentEquals(identity))
    }

    @Test
    fun `overlay lut intensity is the config intensity`() {
        val clip = overlay(
            gpuFilterConfig = GpuFilterConfig(filterPresetId = "warm", filterIntensity = 0.5f)
        )
        assertEquals("warm", OverlayGrade.lutPresetId(clip))
        assertEquals(0.5f, OverlayGrade.lutIntensity(clip), 1e-6f)
    }

    @Test
    fun `export snapshot carries grade animation span and photo edits`() {
        val preset = FilterPreset(id = "warm", name = "Warm", category = "Test", asset = "warm.cube")
        val clip = overlay(
            gpuFilterConfig = GpuFilterConfig(
                filterPresetId = "warm", filterIntensity = 0.5f, brightness = 0.1f
            ),
            clipAnimation = ClipAnimationSettings(inPreset = "ZOOM_IN", durationMs = 800L)
        )
        val configs = buildPipOverlayExportConfigs(
            listOf(clip), hiddenVideoLayers = emptySet(),
            lutPresetsById = mapOf("warm" to preset)
        )
        val config = configs.single()
        assertEquals(preset, config.lutPreset)
        assertEquals(0.5f, config.lutIntensity, 1e-6f)
        assertNotNull(config.gradeMatrix)
        assertEquals("ZOOM_IN", config.clipAnimation?.inPreset)
        // Span = trimmed duration (4300 - 300), the overlay's timeline length.
        assertEquals(4_000L, config.spanMs)
        assertEquals(clip.photoEdit, config.photoEdit)
    }

    @Test
    fun `export snapshot leaves ungraded overlay ungraded`() {
        val config = buildPipOverlayExportConfigs(
            listOf(overlay()), hiddenVideoLayers = emptySet()
        ).single()
        assertNull(config.lutPreset)
        // Intensity passes through at the config default (1f); it is
        // inert because there is no LUT preset and no grade matrix —
        // the shader's grade block stays disabled.
        assertEquals(1f, config.lutIntensity, 0f)
        assertNull(config.gradeMatrix)
        assertNull(config.clipAnimation)
    }

    @Test
    fun `compose applies first matrix then second`() {
        // First: +10 red offset. Second: red x2. Result: red = 2*(r+10).
        val first = FloatArray(20).also {
            it[0] = 1f; it[6] = 1f; it[12] = 1f; it[18] = 1f; it[4] = 10f
        }
        val second = FloatArray(20).also {
            it[0] = 2f; it[6] = 1f; it[12] = 1f; it[18] = 1f
        }
        val out = FilterColorMatrix.compose(first, second)
        assertEquals(2f, out[0], 1e-6f)
        assertEquals(20f, out[4], 1e-6f)
        // Identity is a neutral element on both sides.
        val identity = FloatArray(20).also {
            it[0] = 1f; it[6] = 1f; it[12] = 1f; it[18] = 1f
        }
        assertTrue(FilterColorMatrix.compose(identity, first).contentEquals(first))
        assertTrue(FilterColorMatrix.compose(first, identity).contentEquals(first))
    }

    @Test
    fun `clip animation sampling is null outside preset windows`() {
        val settings = ClipAnimationSettings(inPreset = "ZOOM_IN", durationMs = 1_000L)
        assertNull(ClipAnimationSampling.sample(null, 1_000L, 5_000L, 1_500L))
        assertNull(ClipAnimationSampling.sample(settings, 1_000L, 5_000L, 3_000L))
        assertNotNull(ClipAnimationSampling.sample(settings, 1_000L, 5_000L, 1_500L))
    }

    // Prince, 17 Dec 2026: "overlay video screen per nahin dekhayi de
    // rahy" — a VIDEO clip sitting on V2 showed in the timeline
    // overlay lane but preview/export filtered on type == OVERLAY.
    @Test
    fun `export configs include VIDEO clip on overlay track`() {
        val videoOnV2 = overlay().copy(type = ClipType.VIDEO)
        val configs = buildPipOverlayExportConfigs(listOf(videoOnV2), emptySet())
        assertEquals(1, configs.size)
        assertEquals("file:///pip.mp4", configs.single().uri)
        // Hidden layer still excluded; main-track video never included.
        assertTrue(buildPipOverlayExportConfigs(listOf(videoOnV2), setOf(1)).isEmpty())
        assertTrue(
            buildPipOverlayExportConfigs(
                listOf(videoOnV2.copy(trackIndex = 0)), emptySet()
            ).isEmpty()
        )
    }

    @Test
    fun `normalize promotes VIDEO on overlay track to OVERLAY`() {
        val videoOnV2 = overlay().copy(type = ClipType.VIDEO)
        val main = overlay().copy(id = "main", type = ClipType.VIDEO, trackIndex = 0)
        val out = normalizeOverlayTrackIndices(listOf(videoOnV2, main))
        assertEquals(ClipType.OVERLAY, out[0].type)
        assertEquals(1, out[0].trackIndex)
        assertEquals(ClipType.VIDEO, out[1].type)
        // Idempotent.
        assertEquals(out, normalizeOverlayTrackIndices(out))
    }
}
