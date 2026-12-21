package com.apexstudio.app.data.magic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MagicEnhanceCatalogTest {

    @Test
    fun magicCatalogHasUniquePresetsWithinSafeBounds() {
        assertTrue("Expected at least 14 Magic presets", MagicEnhanceCatalog.presets.size >= 14)
        val ids = MagicEnhanceCatalog.presets.map { it.id }
        assertEquals("Preset IDs must be unique", ids.size, ids.toSet().size)

        for (preset in MagicEnhanceCatalog.presets) {
            val clean = preset.config.sanitized()
            assertTrue("${preset.id} must be active", clean.isActive)
            assertTrue(clean.hdrStrength in 0f..1f)
            assertTrue(clean.pixelClean in 0f..1f)
            assertTrue(clean.sharpness in 0f..1f)
            assertTrue(clean.clarity in 0f..1f)
            assertTrue(clean.vibrance in 0f..1f)
            assertTrue(clean.shadowLift in 0f..1f)
            assertTrue(clean.highlightRecover in 0f..1f)
            assertTrue(clean.warmth in -1f..1f)
            assertTrue(clean.gradeTintR in 0.75f..1.25f)
            assertTrue(clean.gradeTintG in 0.75f..1.25f)
            assertTrue(clean.gradeTintB in 0.75f..1.25f)
            assertTrue(clean.targetFps in MagicEnhanceCatalog.SUPPORTED_FPS)
        }
    }

    @Test
    fun magicConfigSanitizedClampsInvalidAndNonFiniteValues() {
        val raw = MagicEnhanceConfig(
            enabled = true,
            hdrStrength = Float.NaN,
            pixelClean = 5.0f,
            sharpness = -1.0f,
            warmth = 9.0f,
            gradeTintR = 0.1f,
            gradeTintB = 4.0f,
            targetFps = 999
        )
        val clean = raw.sanitized()
        assertEquals(0f, clean.hdrStrength, 0.0001f)
        assertEquals(1f, clean.pixelClean, 0.0001f)
        assertEquals(0f, clean.sharpness, 0.0001f)
        assertEquals(1f, clean.warmth, 0.0001f)
        assertEquals(0.75f, clean.gradeTintR, 0.0001f)
        assertEquals(1.25f, clean.gradeTintB, 0.0001f)
        assertEquals(60, clean.targetFps)
        assertFalse(MagicEnhanceConfig().isActive)
    }

    @Test
    fun `enabled preset with all knobs at default is still active`() {
        // Selecting a real preset must activate the grade even if every
        // knob happens to be at its default value (previously isActive
        // returned false and the grade was skipped in preview/export).
        val cfg = MagicEnhanceConfig(
            enabled = true,
            presetId = "real_hdr_pro",
            hdrStrength = 0f, pixelClean = 0f, sharpness = 0f,
            clarity = 0f, vibrance = 0f, shadowLift = 0f,
            highlightRecover = 0f, warmth = 0f
        )
        assertTrue(cfg.isActive)
        assertEquals("real_hdr_pro", cfg.presetId)
    }

    @Test
    fun `enabled with presetId off is inactive`() {
        val cfg = MagicEnhanceConfig(enabled = true, presetId = "off")
        assertFalse(cfg.isActive)
    }

    @Test
    fun `disabled config is inactive even when a preset id is set`() {
        val cfg = MagicEnhanceConfig(
            enabled = false,
            presetId = "real_hdr_pro",
            hdrStrength = 0.83f
        )
        assertFalse(cfg.isActive)
    }
}
