package com.apexstudio.app.data.filter

import com.apexstudio.app.domain.model.BeautySettings
import com.apexstudio.app.domain.model.DEFAULT_FILTER_STRENGTH
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PrincePortraitTest {

    @Test
    fun identityIsExactAndBesideExistingLooks() {
        assertEquals("prince_portrait", PrincePortrait.ID)
        assertEquals("ff_prince_portrait", PrincePortrait.FILTER_PRESET_ID)
        assertEquals("Prince Portrait", PrincePortrait.PROFILE.name)
        assertEquals(PrincePortrait.PROFILE, OneTapLooks.PRINCE_PORTRAIT)
        assertTrue(OneTapLooks.ALL.contains(PrincePortrait.PROFILE))
        assertTrue(OneTapLooks.isOneTapId(PrincePortrait.ID))
        // Existing looks untouched.
        assertTrue(OneTapLooks.ALL.contains(OneTapLooks.SOFT_GEL_PINK_HD))
        assertTrue(OneTapLooks.ALL.contains(OneTapLooks.VIVID_HDR_POP))
        assertEquals(PrincePortrait.PROFILE, GpuColorProfiles.findById(PrincePortrait.ID))
    }

    @Test
    fun defaultStrengthIsHalfAndScalesGradeBeautyAndBlur() {
        assertEquals(0.5f, DEFAULT_FILTER_STRENGTH, 0f)
        val half = PrincePortrait.PROFILE.applyWithIntensity(DEFAULT_FILTER_STRENGTH)
        assertEquals(0.5f, half.profileIntensity, 0.0001f)
        assertEquals(0.45f, half.beauty.portraitBlur, 0.0001f)
        assertEquals(0.275f, half.beauty.skinSmooth, 0.0001f)
        assertTrue(half.saturation > 1f && half.saturation < 1.32f)
        assertTrue(half.temperature > 5000f && half.temperature < 5350f)
        val full = PrincePortrait.PROFILE.applyWithIntensity(1f)
        assertEquals(PrincePortrait.PROFILE.config, full)
        assertEquals(0.9f, full.beauty.portraitBlur, 0.0001f)
        val zero = PrincePortrait.PROFILE.applyWithIntensity(0f)
        assertTrue(zero.beauty.isDefault)
        assertEquals(1f, zero.saturation, 0.0001f)
    }

    @Test
    fun validAtEveryManualStrengthAndRejectsForeign() {
        for (s in listOf(0f, 0.25f, 0.5f, 0.75f, 1f)) {
            val config = PrincePortrait.PROFILE.applyWithIntensity(s)
            assertTrue("strength $s", PrincePortrait.isValidConfig(config))
            assertTrue("strength $s", OneTapLooks.isValidRenderConfig(config))
        }
        val full = PrincePortrait.PROFILE.applyWithIntensity(1f)
        assertFalse(PrincePortrait.isValidConfig(full.copy(filterPresetId = "ff_beauty_glow")))
        assertFalse(PrincePortrait.isValidConfig(full.copy(saturation = Float.NaN)))
        assertFalse(
            PrincePortrait.isValidConfig(
                full.copy(beauty = full.beauty.copy(portraitBlur = 1.5f))
            )
        )
    }

    @Test
    fun nanIntensityRejectedAndInfinityClamps() {
        val nan = PrincePortrait.PROFILE.applyWithIntensity(Float.NaN)
        assertFalse(PrincePortrait.isValidConfig(nan))
        assertFalse(OneTapLooks.isValidRenderConfig(nan))
        val inf = PrincePortrait.PROFILE.applyWithIntensity(Float.POSITIVE_INFINITY)
        assertEquals(1f, inf.profileIntensity, 0.0001f)
        assertTrue(PrincePortrait.isValidConfig(inf))
    }

    @Test
    fun portraitBlurAloneIsNonDefaultBeauty() {
        assertTrue(BeautySettings().isDefault)
        assertFalse(BeautySettings(portraitBlur = 0.5f).isDefault)
        val shader = BeautyGlEffect.FRAGMENT_SHADER
        assertTrue(shader.contains("uniform float uPortraitBlur"))
        assertTrue(shader.contains("subjectMask"))
        // No inverted smoothstep (undefined in GLSL ES).
        assertFalse(shader.contains("smoothstep(1.12, 0.82"))
    }
}
