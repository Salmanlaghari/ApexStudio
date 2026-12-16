package com.apexstudio.app.data.filter

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Laghari078Test {

    @Test
    fun namesAreExactAndNoneContainsForbiddenWord() {
        assertEquals("Laghari 078 HD", Laghari078Hd.PROFILE.name)
        assertEquals("Laghari 078 Red Lips", Laghari078RedLips.PROFILE.name)
        assertEquals("Laghari 078 Soft", Laghari078Soft.PROFILE.name)
        Laghari078.ALL.forEach { profile ->
            assertFalse(profile.name.contains("Lakha"))
            assertFalse(profile.description.contains("Lakha"))
            assertFalse(profile.id.contains("Lakha"))
        }
    }

    @Test
    fun idsAndPresetIdsAreExact() {
        assertEquals("laghari078_hd", Laghari078Hd.ID)
        assertEquals("laghari078_hd", Laghari078Hd.PROFILE.id)
        assertEquals("ff_laghari078_hd", Laghari078Hd.FILTER_PRESET_ID)
        assertEquals("ff_laghari078_hd", Laghari078Hd.PROFILE.config.filterPresetId)
        assertEquals("laghari078_hd", Laghari078Hd.PROFILE.config.activeProfileId)

        assertEquals("laghari078_red_lips", Laghari078RedLips.ID)
        assertEquals("laghari078_red_lips", Laghari078RedLips.PROFILE.id)
        assertEquals("ff_laghari078_redlips", Laghari078RedLips.FILTER_PRESET_ID)
        assertEquals("ff_laghari078_redlips", Laghari078RedLips.PROFILE.config.filterPresetId)
        assertEquals("laghari078_red_lips", Laghari078RedLips.PROFILE.config.activeProfileId)

        assertEquals("laghari078_soft", Laghari078Soft.ID)
        assertEquals("laghari078_soft", Laghari078Soft.PROFILE.id)
        assertEquals("ff_laghari078_soft", Laghari078Soft.FILTER_PRESET_ID)
        assertEquals("ff_laghari078_soft", Laghari078Soft.PROFILE.config.filterPresetId)
        assertEquals("laghari078_soft", Laghari078Soft.PROFILE.config.activeProfileId)

        assertEquals("One-Tap Looks", Laghari078Hd.PROFILE.category)
        assertEquals("One-Tap Looks", Laghari078RedLips.PROFILE.category)
        assertEquals("One-Tap Looks", Laghari078Soft.PROFILE.category)
    }

    @Test
    fun allContainsThreeProfiles() {
        assertEquals(3, Laghari078.ALL.size)
        assertTrue(Laghari078.ALL.contains(Laghari078Hd.PROFILE))
        assertTrue(Laghari078.ALL.contains(Laghari078RedLips.PROFILE))
        assertTrue(Laghari078.ALL.contains(Laghari078Soft.PROFILE))
        assertTrue(Laghari078.isId("laghari078_hd"))
        assertTrue(Laghari078.isId("laghari078_red_lips"))
        assertTrue(Laghari078.isId("laghari078_soft"))
        assertFalse(Laghari078.isId("unknown_id"))
    }

    @Test
    fun applyWithIntensityHalvesIntensityAndMovesSaturationTowardOne() {
        Laghari078.ALL.forEach { profile ->
            val original = profile.config
            val scaled = profile.applyWithIntensity(0.5f).config
            assertEquals(0.5f, scaled.filterIntensity, 0.001f)
            assertTrue(scaled.saturation < original.saturation)
            assertTrue(scaled.saturation > 1f)
        }
        val hdOriginal = Laghari078Hd.PROFILE.config
        val hdScaled = Laghari078Hd.PROFILE.applyWithIntensity(0.5f).config
        assertEquals(1f, hdOriginal.filterIntensity, 0.001f)
        assertEquals(0.5f, hdScaled.filterIntensity, 0.001f)
        assertEquals(1.19f, hdScaled.saturation, 0.01f)
    }

    @Test
    fun isValidConfigTrueForOwnConfigAndFalseForWrongPreset() {
        assertTrue(Laghari078Hd.isValidConfig(Laghari078Hd.PROFILE.config))
        assertTrue(Laghari078RedLips.isValidConfig(Laghari078RedLips.PROFILE.config))
        assertTrue(Laghari078Soft.isValidConfig(Laghari078Soft.PROFILE.config))

        assertFalse(
            Laghari078Hd.isValidConfig(
                Laghari078Hd.PROFILE.config.copy(filterPresetId = "wrong_preset")
            )
        )
        assertFalse(
            Laghari078RedLips.isValidConfig(
                Laghari078RedLips.PROFILE.config.copy(filterPresetId = Laghari078Hd.FILTER_PRESET_ID)
            )
        )
        assertFalse(
            Laghari078Soft.isValidConfig(
                Laghari078Soft.PROFILE.config.copy(filterPresetId = "ff_laghari078_hd")
            )
        )

        assertTrue(Laghari078.isValidRenderConfig(Laghari078Hd.PROFILE.config))
        assertTrue(Laghari078.isValidRenderConfig(Laghari078RedLips.PROFILE.config))
        assertTrue(Laghari078.isValidRenderConfig(Laghari078Soft.PROFILE.config))
        assertFalse(
            Laghari078.isValidRenderConfig(
                Laghari078Hd.PROFILE.config.copy(activeProfileId = "unknown_id")
            )
        )
    }
}
