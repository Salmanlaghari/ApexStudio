package com.apexstudio.app.ui.screens.editor

import com.apexstudio.app.domain.model.BeautySettings
import com.apexstudio.app.domain.model.GpuFilterConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EditorPreviewFilterStageKeyTest {
    @Test
    fun `strength-only edits keep Media3 stage key stable`() {
        val initial = GpuFilterConfig(filterPresetId = "cinematic", filterIntensity = 0.2f)
        assertEquals(
            gpuFilterConfigPreviewKey(initial),
            gpuFilterConfigPreviewKey(initial.copy(filterIntensity = 0.9f)),
        )
    }

    @Test
    fun `grade slider ticks keep stage key stable`() {
        // Prince, 19 Dec 2026: Temperature/Tint/Exposure/Contrast/
        // Saturation drags reinstalled the GL chain per tick and the
        // preview never showed the grade live.
        val a = GpuFilterConfig(temperature = 6500f, tint = 20f, exposure = 0.4f)
        val b = GpuFilterConfig(
            temperature = 3200f, tint = -60f, exposure = -1.2f,
            contrast = 1.4f, saturation = 0.6f, brightness = 0.2f,
            vibrance = 0.5f
        )
        assertEquals(gpuFilterConfigPreviewKey(a), gpuFilterConfigPreviewKey(b))
    }

    @Test
    fun `grade stage appears and disappears with slider defaults`() {
        assertFalse(gpuFilterGradeStageActive(GpuFilterConfig()))
        assertTrue(gpuFilterGradeStageActive(GpuFilterConfig(temperature = 6500f)))
        assertTrue(gpuFilterGradeStageActive(GpuFilterConfig(saturation = 1.4f)))
        assertTrue(gpuFilterGradeStageActive(GpuFilterConfig(contrast = 0.8f)))
        // Profile configs carry grade fields; stage must stay active
        // (the old activeProfileId gate killed slider preview).
        assertTrue(
            gpuFilterGradeStageActive(
                GpuFilterConfig(activeProfileId = "film", temperature = 6000f)
            )
        )
        assertNotEquals(
            gpuFilterConfigPreviewKey(GpuFilterConfig()),
            gpuFilterConfigPreviewKey(GpuFilterConfig(temperature = 6500f))
        )
    }

    @Test
    fun `beauty marker survives grade normalization`() {
        val beautyOn = GpuFilterConfig(
            temperature = 6500f,
            beauty = BeautySettings(glow = 0.7f)
        )
        val beautyOff = GpuFilterConfig(temperature = 3200f)
        assertNotEquals(
            gpuFilterConfigPreviewKey(beautyOn),
            gpuFilterConfigPreviewKey(beautyOff)
        )
        assertEquals(
            gpuFilterConfigPreviewKey(beautyOn),
            gpuFilterConfigPreviewKey(
                beautyOn.copy(temperature = 4000f, beauty = BeautySettings(glow = 0.2f))
            )
        )
    }

    @Test
    fun `changing the look keeps a structural stage change`() {
        val initial = GpuFilterConfig(filterPresetId = "cinematic", filterIntensity = 0.2f)
        assertNotEquals(
            gpuFilterConfigPreviewKey(initial),
            gpuFilterConfigPreviewKey(initial.copy(filterPresetId = "mono")),
        )
    }
}
