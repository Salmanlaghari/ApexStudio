package com.apexstudio.app.ui.screens.editor

import androidx.media3.common.Effect
import com.apexstudio.app.domain.model.GpuFilterConfig
import com.apexstudio.app.domain.model.StylisticEffectType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class EditorPreviewEffectsTest {
    @Test
    fun `player graph keeps geometry and workspace before editor grades`() {
        val crop = object : Effect {}
        val workspace = object : Effect {}
        val lut = object : Effect {}
        val adjustment = object : Effect {}
        val fx = object : Effect {}

        val merged = mergeEditorPreviewEffects(
            geometryAndWorkspaceEffects = listOf(crop, workspace),
            editorGradeEffects = listOf(lut, adjustment, fx),
        )

        assertEquals(5, merged.size)
        assertSame(crop, merged[0])
        assertSame(workspace, merged[1])
        assertSame(lut, merged[2])
        assertSame(adjustment, merged[3])
        assertSame(fx, merged[4])
    }

    @Test
    fun `compose grade and fx fallbacks are limited to photos and explicit compare`() {
        assertTrue(shouldRenderComposeGrade(isPhotoClip = true, lutCompareMode = false))
        assertTrue(shouldRenderComposeGrade(isPhotoClip = false, lutCompareMode = true))
        assertFalse(shouldRenderComposeGrade(isPhotoClip = false, lutCompareMode = false))
        // Video + active global filter renders the REAL LUT once through
        // the Media3 chain; the old extra Compose wash double-applied it
        // and made the preview stronger than the export.
        assertFalse(shouldRenderComposeGrade(isPhotoClip = false, lutCompareMode = false, hasActiveFilter = true))
        assertTrue(shouldRenderComposeFx(isPhotoClip = true))
        assertFalse(shouldRenderComposeFx(isPhotoClip = false))
    }

    @Test
    fun `every resolvable GPU config renders in media3 on video`() {
        val supported = GpuFilterConfig(brightness = 0.2f, saturation = 1.3f)
        assertTrue(gpuFilterConfigUsesMedia3(supported))
        // Gamma, all stylistic kinds and profile configs now render through
        // GpuStylisticGlEffect / the adjustments stage in the preview GL
        // chain — the same shaders export uses — so none of them forces
        // the fake Compose canvas overlay on video anymore.
        assertTrue(gpuFilterConfigUsesMedia3(GpuFilterConfig(gamma = 1.2f)))
        StylisticEffectType.entries.forEach { kind ->
            assertTrue(
                "stylistic $kind must be Media3-representable now",
                gpuFilterConfigUsesMedia3(GpuFilterConfig(stylisticEffect = kind))
            )
        }
        assertTrue(gpuFilterConfigUsesMedia3(GpuFilterConfig(activeProfileId = "film")))
        // Only an unresolvable preset id still falls back to Compose.
        assertFalse(gpuFilterConfigUsesMedia3(GpuFilterConfig(filterPresetId = "missing-preset")))

        assertFalse(shouldRenderComposeGpuFilter(false, false, supported))
        assertFalse(shouldRenderComposeGpuFilter(false, false, GpuFilterConfig(gamma = 1.2f)))
        assertTrue(shouldRenderComposeGpuFilter(false, true, supported))
        assertTrue(shouldRenderComposeGpuFilter(true, false, supported))
        assertTrue(shouldRenderComposeGpuFilter(false, false, GpuFilterConfig(filterPresetId = "missing-preset")))
    }

    @Test
    fun `dynamic timeline height cannot consume the phone preview budget`() {
        val budget = previewStageHeightBudget(320f, reservedHeight = 900f)
        assertEquals(320f, budget, 0.001f)
        val stage = fittedPreviewStageSize(maxWidth = 320f, maxHeight = budget, aspectRatio = 16f / 9f)
        assertEquals(320f, stage?.width ?: -1f, 0.01f)
        assertEquals(MIN_STABLE_PHONE_PREVIEW_HEIGHT_DP, stage?.height ?: -1f, 0.01f)
        assertEquals(
            MIN_STABLE_PHONE_PREVIEW_HEIGHT_DP,
            previewStageHeightBudget(Float.POSITIVE_INFINITY, reservedHeight = 900f),
            0.001f,
        )
        assertEquals(0f, previewStageHeightBudget(Float.NaN, reservedHeight = 900f), 0.001f)
    }

    @Test
    fun `preview frame follows decoded source ratio`() {
        val fallback = 16f / 9f
        assertEquals(9f / 16f, editorPreviewStageAspectRatio(9f / 16f, fallback), 0.0001f)
        assertEquals(fallback, editorPreviewStageAspectRatio(Float.NaN, fallback), 0.0001f)
    }

    @Test
    fun `paused refresh seek covers ended player at clip end`() {
        // Player.STATE_ENDED=4: filter tap with playhead parked at the
        // end must step back so a graded frame can present.
        assertEquals(14_800L, pausedPreviewRefreshPositionMs(4, 15_050L, 15_050L))
        assertEquals(14_800L, pausedPreviewRefreshPositionMs(4, 15_050L, -9_223_372_036_854_775_807L))
        // READY/BUFFERING keep the exact position mid-clip...
        assertEquals(5_000L, pausedPreviewRefreshPositionMs(3, 5_000L, 15_050L))
        assertEquals(5_000L, pausedPreviewRefreshPositionMs(2, 5_000L, 15_050L))
        // ...but not at/past duration, where no frame would present.
        assertEquals(14_800L, pausedPreviewRefreshPositionMs(3, 15_050L, 15_050L))
        // IDLE and unknown states never seek.
        assertNull(pausedPreviewRefreshPositionMs(1, 0L, 15_050L))
        assertNull(pausedPreviewRefreshPositionMs(99, 0L, 15_050L))
        // Short clips clamp at zero instead of going negative.
        assertEquals(0L, pausedPreviewRefreshPositionMs(4, 100L, 100L))
    }

    @Test
    fun `magic preview stage installs only while magic is active`() {
        val off = com.apexstudio.app.data.magic.MagicEnhanceConfig()
        assertFalse(magicPreviewStageActive(off))
        // Sliders high but not enabled: still off.
        assertFalse(magicPreviewStageActive(off.copy(hdrStrength = 0.83f)))
        // Prince's screenshot values, enabled: stage must install.
        val prince = off.copy(
            enabled = true, hdrStrength = 0.83f, pixelClean = 0.74f,
            sharpness = 0.84f, clarity = 0.92f, vibrance = 0.86f
        )
        assertTrue(magicPreviewStageActive(prince))
        // Compare split: off unless compare mode, clamped in-frame.
        assertEquals(0f, sanitizedMagicCompareSplit(false, 0.5f), 0.001f)
        assertEquals(0.5f, sanitizedMagicCompareSplit(true, 0.5f), 0.001f)
        assertEquals(0.08f, sanitizedMagicCompareSplit(true, -1f), 0.001f)
        assertEquals(0.92f, sanitizedMagicCompareSplit(true, 2f), 0.001f)
        assertEquals(0f, sanitizedMagicCompareSplit(true, Float.NaN), 0.001f)
        // Bridge fingerprint: micro-ticks stable, real change differs.
        assertEquals(
            magicBridgeFingerprint(prince),
            magicBridgeFingerprint(prince.copy(hdrStrength = 0.835f))
        )
        assertTrue(
            magicBridgeFingerprint(prince) !=
                magicBridgeFingerprint(prince.copy(hdrStrength = 0.4f))
        )
    }
}
