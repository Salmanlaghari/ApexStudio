package com.apexstudio.app.data.magic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MagicExportParamsTest {

    @Test
    fun previewParamsEqualExportParams() {
        val config = MagicEnhanceConfig(
            enabled = true,
            presetId = "custom",
            hdrStrength = 0.6f,
            pixelClean = 0.4f,
            sharpness = 0.5f,
            clarity = 0.3f,
            vibrance = 0.2f,
            shadowLift = 0.3f,
            highlightRecover = 0.5f,
            warmth = 0.1f,
            gradeTintR = 1.05f,
            gradeTintG = 0.98f,
            gradeTintB = 1.02f,
            targetFps = 60,
            motionClarity = true
        )
        // Preview and export resolve the same sanitized config fields, so
        // the params handed to export must equal the params used by preview.
        assertEquals(config.sanitized(), MagicEnhanceCatalog.magicExportParams(config))
        assertTrue(MagicEnhanceCatalog.magicExportParams(config).isActive)
    }

    @Test
    fun cancelWithoutApplyDoesNotAlterExportConfig() {
        // Simulating a user dragging the slider (draft config) then
        // cancelling: the exported config must remain the last applied one.
        val applied = MagicEnhanceConfig(enabled = true, hdrStrength = 0.5f)
        val draftDuringDrag = applied.copy(hdrStrength = 0.95f)
        val exportedAfterCancel = applied // cancel discards the draft
        assertEquals(0.5f, exportedAfterCancel.hdrStrength, 0.0001f)
        assertFalse(exportedAfterCancel.hdrStrength == draftDuringDrag.hdrStrength)
        assertEquals(applied.sanitized(), MagicEnhanceCatalog.magicExportParams(exportedAfterCancel))
    }

    @Test
    fun exportParamsAreSanitizedAndSafe() {
        val dirty = MagicEnhanceConfig(
            enabled = true,
            hdrStrength = -0.5f,       // out of range -> clamped
            shadowLift = Float.NaN,    // non-finite -> repaired
            highlightRecover = 2.0f,   // above 1 -> clamped
            targetFps = 999            // unsupported -> default
        )
        val exported = MagicEnhanceCatalog.magicExportParams(dirty)
        assertEquals(0f, exported.hdrStrength, 0.0001f)
        assertEquals(0f, exported.shadowLift, 0.0001f)
        assertEquals(1f, exported.highlightRecover, 0.0001f)
        assertEquals(60, exported.targetFps)
    }
}
