package com.apexstudio.app.ui.screens.editor

import com.apexstudio.app.domain.model.BeautySettings
import com.apexstudio.app.domain.model.GpuFilterConfig
import com.apexstudio.app.domain.model.StylisticEffectType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/**
 * Prince, 19 Dec 2026: Colour/Beauty sliders ghumate waqt live
 * preview nahi badalta tha kyunki har tick par GL chain rebuild +
 * stop/prepare hoti thi. Structural key slider values par stable
 * rehni chahiye; sirf stage appear/disappear ya look identity
 * change par badle.
 */
class GpuFilterStructuralKeyTest {

    @Test
    fun sliderValueChangesKeepStructuralKey() {
        val initial = GpuFilterConfig(temperature = 6000f, contrast = 1.1f, saturation = 1.2f)
        val dragged = initial.copy(
            temperature = 7000f, tint = 35f, exposure = 0.7f,
            contrast = 0.97f, saturation = 1.3f, brightness = 0.1f,
            vibrance = 0.4f, sharpness = 0.3f, clarity = 0.2f
        )
        assertEquals(
            gpuFilterConfigStructuralKey(initial),
            gpuFilterConfigStructuralKey(dragged)
        )
    }

    @Test
    fun beautySliderChangesKeepStructuralKey() {
        val initial = GpuFilterConfig(beauty = BeautySettings(glow = 0.2f))
        val dragged = initial.copy(
            beauty = BeautySettings(glow = 0.5f, lips = 0.19f, teeth = 0.41f)
        )
        assertEquals(
            gpuFilterConfigStructuralKey(initial),
            gpuFilterConfigStructuralKey(dragged)
        )
    }

    @Test
    fun crossingDefaultBoundaryChangesStructuralKey() {
        val initial = GpuFilterConfig()
        assertNotEquals(
            gpuFilterConfigStructuralKey(initial),
            gpuFilterConfigStructuralKey(initial.copy(contrast = 1.2f))
        )
        assertNotEquals(
            gpuFilterConfigStructuralKey(initial),
            gpuFilterConfigStructuralKey(initial.copy(beauty = BeautySettings(glow = 0.2f)))
        )
    }

    @Test
    fun lookIdentityChangesStructuralKey() {
        val initial = GpuFilterConfig(filterPresetId = "cinematic", contrast = 1.1f)
        assertNotEquals(
            gpuFilterConfigStructuralKey(initial),
            gpuFilterConfigStructuralKey(initial.copy(filterPresetId = "mono"))
        )
        assertNotEquals(
            gpuFilterConfigStructuralKey(initial),
            gpuFilterConfigStructuralKey(initial.copy(activeProfileId = "profile_x"))
        )
        assertNotEquals(
            gpuFilterConfigStructuralKey(initial),
            gpuFilterConfigStructuralKey(initial.copy(stylisticEffect = StylisticEffectType.SEPIA))
        )
        assertNotEquals(
            gpuFilterConfigStructuralKey(initial),
            gpuFilterConfigStructuralKey(initial.copy(gamma = 1.2f))
        )
    }
}
