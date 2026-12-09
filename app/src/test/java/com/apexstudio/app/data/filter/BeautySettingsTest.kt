package com.apexstudio.app.data.filter

import com.apexstudio.app.domain.model.BeautySettings
import com.apexstudio.app.domain.model.GpuFilterConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BeautySettingsTest {

    @Test
    fun defaults_areAllZero() {
        val beauty = BeautySettings()
        assertEquals(0f, beauty.skinSmooth)
        assertEquals(0f, beauty.whiten)
        assertEquals(0f, beauty.eyeSharpen)
        assertTrue(beauty.isDefault)
    }

    @Test
    fun tinyResidualValue_stillCountsAsDefault() {
        // Slider/coercion residue below the epsilon must not resurrect
        // the effect node.
        assertTrue(BeautySettings(skinSmooth = 1e-7f).isDefault)
    }

    @Test
    fun anyNonZeroValue_isNotDefault() {
        assertFalse(BeautySettings(skinSmooth = 0.1f).isDefault)
        assertFalse(BeautySettings(whiten = 0.1f).isDefault)
        assertFalse(BeautySettings(eyeSharpen = 0.1f).isDefault)
    }

    @Test
    fun gpuFilterConfig_isDefaultIncludesBeauty() {
        assertTrue(GpuFilterConfig().isDefault)
        assertFalse(GpuFilterConfig(beauty = BeautySettings(skinSmooth = 0.5f)).isDefault)
        assertTrue(GpuFilterConfig(beauty = BeautySettings()).isDefault)
    }
}
