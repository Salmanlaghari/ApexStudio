package com.apexstudio.app.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ClipCategoryIsolationTest {

    private fun sampleClip() = MediaClip(
        id = "c1",
        name = "clip",
        uri = "file:///c1.mp4",
        durationMs = 5_000L,
        trimStartMs = 0L,
        trimEndMs = 5_000L,
        type = ClipType.VIDEO,
        gpuFilterConfig = GpuFilterConfig(
            brightness = 0.2f,
            contrast = 1.3f,
            filterPresetId = "cinematic_warm",
            filterIntensity = 0.8f,
            stylisticEffect = StylisticEffectType.VIGNETTE,
            stylisticIntensity = 0.7f
        ),
        workspaceEffects = listOf(WorkspaceEffect(id = "blur", startMs = 0L, endMs = 1_000L)),
        clipAnimation = ClipAnimationSettings(inPreset = "fade_in", durationMs = 500L),
        textOverlays = listOf(TextOverlay(id = "ov1", text = "Hello", projectTextLayerId = "grp1")),
        stickers = listOf(StickerOverlay(id = "st1", symbolOrUri = "star", category = "basic", name = "Star"))
    )

    @Test
    fun clearingOneCategoryLeavesOtherThreeUnchanged() {
        val base = sampleClip()

        val noColor = ClipCategoryIsolation.clearColorAdjustments(base)
        assertEquals(0f, noColor.gpuFilterConfig.brightness, 0.0001f)
        assertEquals("cinematic_warm", noColor.gpuFilterConfig.filterPresetId)
        assertEquals(StylisticEffectType.VIGNETTE, noColor.gpuFilterConfig.stylisticEffect)
        assertEquals("fade_in", noColor.clipAnimation?.inPreset)

        val noFilter = ClipCategoryIsolation.clearFilter(base)
        assertNull(noFilter.gpuFilterConfig.filterPresetId)
        assertEquals(0.2f, noFilter.gpuFilterConfig.brightness, 0.0001f)
        assertEquals(StylisticEffectType.VIGNETTE, noFilter.gpuFilterConfig.stylisticEffect)
        assertEquals("fade_in", noFilter.clipAnimation?.inPreset)

        val noEffects = ClipCategoryIsolation.clearEffects(base)
        assertEquals(StylisticEffectType.NONE, noEffects.gpuFilterConfig.stylisticEffect)
        assertEquals(0, noEffects.workspaceEffects.size)
        assertEquals(0.2f, noEffects.gpuFilterConfig.brightness, 0.0001f)
        assertEquals("cinematic_warm", noEffects.gpuFilterConfig.filterPresetId)
        assertEquals("fade_in", noEffects.clipAnimation?.inPreset)

        val noAnim = ClipCategoryIsolation.clearAnimation(base)
        assertNull(noAnim.clipAnimation)
        assertEquals(0.2f, noAnim.gpuFilterConfig.brightness, 0.0001f)
        assertEquals("cinematic_warm", noAnim.gpuFilterConfig.filterPresetId)
        assertEquals(StylisticEffectType.VIGNETTE, noAnim.gpuFilterConfig.stylisticEffect)
    }

    @Test
    fun deepClonePreservesWorkspaceEffectPresetIdAndIsolatesOverlayIds() {
        val original = sampleClip()
        val clone = ClipCategoryIsolation.deepCloneForBranch(original, newId = "c2")
        assertEquals("c2", clone.id)
        assertEquals("blur", clone.workspaceEffects.single().id)
        assertNotEquals(original.textOverlays.single().id, clone.textOverlays.single().id)
        assertNull(clone.textOverlays.single().projectTextLayerId)
        assertNotEquals(original.stickers.single().id, clone.stickers.single().id)
    }
}
