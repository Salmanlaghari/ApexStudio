package com.apexstudio.app.ui.screens.editor

import com.apexstudio.app.domain.model.GpuFilterConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ManualFilterMakerTest {
    private fun close(a: Float, b: Float, eps: Float = 1e-4f) = assertTrue("$a != $b", kotlin.math.abs(a - b) < eps)

    @Test fun defaultIsIdentity() {
        val (r, g, b) = CubeExporter.transform(GpuFilterConfig(), 0.25f, 0.5f, 0.75f)
        close(r, 0.25f); close(g, 0.5f); close(b, 0.75f)
    }

    @Test fun exposureBrightensAndClamps() {
        val (r, _, _) = CubeExporter.transform(GpuFilterConfig(exposure = 1f), 0.25f, 0.5f, 0.75f)
        close(r, 0.5f)
        val (cr, _, _) = CubeExporter.transform(GpuFilterConfig(exposure = 3f), 0.9f, 0f, 0f)
        assertEquals(1f, cr, 1e-6f)
    }

    @Test fun contrastPushesAwayFromMidGrey() {
        val (r, _, _) = CubeExporter.transform(GpuFilterConfig(contrast = 1.5f), 0.75f, 0.5f, 0f)
        close(r, 0.875f)
    }

    @Test fun zeroSaturationIsGrey() {
        val (r, g, b) = CubeExporter.transform(GpuFilterConfig(saturation = 0f), 1f, 0f, 0f)
        close(r, g); close(g, b); close(r, 0.2126f, 1e-3f)
    }

    @Test fun warmTemperatureRaisesRedLowersBlue() {
        val warm = CubeExporter.transform(GpuFilterConfig(temperature = 8000f), 0.5f, 0.5f, 0.5f)
        assertTrue(warm.first > 0.5f); assertTrue(warm.third < 0.5f)
        val cool = CubeExporter.transform(GpuFilterConfig(temperature = 2500f), 0.5f, 0.5f, 0.5f)
        assertTrue(cool.first < 0.5f); assertTrue(cool.third > 0.5f)
    }

    @Test fun grainAndVignetteDoNotAffectCubeTransform() {
        val base = CubeExporter.transform(GpuFilterConfig(), 0.3f, 0.6f, 0.9f)
        val spatial = CubeExporter.transform(GpuFilterConfig(grain = 1f, vignette = 1f, sharpness = 1f, clarity = 1f), 0.3f, 0.6f, 0.9f)
        assertEquals(base, spatial)
    }

    @Test fun cubeTextHas17CubedRowsAndHeader() {
        val text = CubeExporter.cubeText(GpuFilterConfig())
        assertTrue(text.contains("LUT_3D_SIZE 17"))
        assertTrue(text.contains("DOMAIN_MIN 0.0 0.0 0.0"))
        assertTrue(text.contains("DOMAIN_MAX 1.0 1.0 1.0"))
        val rows = text.lines().filter { it.length > 5 && it[0].isDigit() }
        assertEquals(17 * 17 * 17, rows.size)
        assertEquals("0.000000 0.000000 0.000000", rows.first())
        assertEquals("1.000000 1.000000 1.000000", rows.last())
    }
}
