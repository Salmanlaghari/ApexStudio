package com.apexstudio.app.ui.screens.editor

import com.apexstudio.app.domain.model.BeautySettings
import com.apexstudio.app.domain.model.GpuFilterConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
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

    @Test
    fun `stylistic intensity and param drags keep the stage key stable`() {
        // The preview GpuStylisticGlEffect reads intensity/param/gamma
        // through live providers, so drags must NOT reinstall the GL chain.
        val a = GpuFilterConfig(
            stylisticEffect = com.apexstudio.app.domain.model.StylisticEffectType.SWIRL,
            stylisticIntensity = 0.2f,
            effectParam = 0.3f,
            gamma = 1.2f
        )
        val b = a.copy(stylisticIntensity = 0.9f, effectParam = 0.8f, gamma = 1.7f)
        assertEquals(gpuFilterConfigPreviewKey(a), gpuFilterConfigPreviewKey(b))
    }

    @Test
    fun `stylistic kind and on-off flips stay structural`() {
        val off = GpuFilterConfig()
        val on = GpuFilterConfig(
            stylisticEffect = com.apexstudio.app.domain.model.StylisticEffectType.PIXELATION,
            stylisticIntensity = 0.6f
        )
        assertNotEquals(gpuFilterConfigPreviewKey(off), gpuFilterConfigPreviewKey(on))
        // Intensity back to zero = stage disappears (structural off).
        assertNotEquals(
            gpuFilterConfigPreviewKey(on),
            gpuFilterConfigPreviewKey(on.copy(stylisticIntensity = 0f))
        )
        // Kind change = new shader branch (structural).
        assertNotEquals(
            gpuFilterConfigPreviewKey(on),
            gpuFilterConfigPreviewKey(on.copy(
                stylisticEffect = com.apexstudio.app.domain.model.StylisticEffectType.TOON
            ))
        )
        // Gamma on/off is structural; its value is not.
        assertNotEquals(
            gpuFilterConfigPreviewKey(GpuFilterConfig()),
            gpuFilterConfigPreviewKey(GpuFilterConfig(gamma = 1.3f))
        )
    }

    @Test
    fun `baked stylistic kinds reduce to gamma-only for the shared stage`() {
        // VIGNETTE/SEPIA/SHARPEN already ride the adjustments mapping;
        // effectiveConfig must not let them render a second time.
        com.apexstudio.app.domain.model.StylisticEffectType.entries.forEach { kind ->
            val config = GpuFilterConfig(stylisticEffect = kind, stylisticIntensity = 0.8f)
            val effective = com.apexstudio.app.data.filter.GpuStylisticGlEffect.effectiveConfig(config)
            if (kind in com.apexstudio.app.data.filter.GpuStylisticGlEffect.BAKED_INTO_ADJUSTMENT_KINDS) {
                assertNull("baked $kind must not render the stylistic stage", effective)
            } else if (kind == com.apexstudio.app.domain.model.StylisticEffectType.NONE) {
                assertNull(effective)
            } else {
                assertEquals(config, effective)
            }
        }
        // A baked kind WITH gamma still renders a gamma-only stage.
        val bakedWithGamma = GpuFilterConfig(
            stylisticEffect = com.apexstudio.app.domain.model.StylisticEffectType.SEPIA,
            stylisticIntensity = 0.8f,
            gamma = 1.4f
        )
        val effective = com.apexstudio.app.data.filter.GpuStylisticGlEffect.effectiveConfig(bakedWithGamma)
        assertEquals(
            bakedWithGamma.copy(stylisticEffect = com.apexstudio.app.domain.model.StylisticEffectType.NONE),
            effective
        )
    }
}
