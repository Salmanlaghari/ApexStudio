package com.apexstudio.app.data.effect

import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.domain.model.WorkspaceEffect
import com.apexstudio.app.domain.model.WorkspaceEffectPresets
import com.apexstudio.app.domain.model.WorkspaceFilterPresetAdditions
import com.apexstudio.app.domain.model.isActiveAtSourceTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkspaceEffectGlEffectTest {
    @Test fun `trimmed export source clock includes clip offset and excludes preroll`() {
        val effect = WorkspaceEffect(WorkspaceEffectPresets.MONO, 4_000L, 5_000L)
        assertEquals(4_000L, WorkspaceEffectGlEffect.sourceTimeMs(4_000_000L, 0L))
        assertEquals(4_000L, WorkspaceEffectGlEffect.sourceTimeMs(1_000_000L, 3_000L))
        assertTrue(effect.isActiveAtSourceTime(WorkspaceEffectGlEffect.sourceTimeMs(1_000_000L, 3_000L)))
        assertFalse(effect.isActiveAtSourceTime(WorkspaceEffectGlEffect.sourceTimeMs(2_000_000L, 3_000L)))
        assertEquals(-1L, WorkspaceEffectGlEffect.sourceTimeMs(-1L, 3_000L))
        assertEquals(Long.MAX_VALUE, WorkspaceEffectGlEffect.sourceTimeMs(Long.MAX_VALUE, Long.MAX_VALUE))
    }

    @Test fun typedEffectIntensityScalesEveryFrameAndDefaultsToOneWhenUnkeyed() {
        assertEquals(0.4f, WorkspaceEffectGlEffect.intensityForFrame(0.8f, 0.5f), 0f)
        assertEquals(0.8f, WorkspaceEffectGlEffect.intensityForFrame(0.8f, null), 0f)
        assertEquals(0f, WorkspaceEffectGlEffect.intensityForFrame(Float.NaN, 0.5f), 0f)
    }

    @Test
    fun sourceWindowIsInclusiveAtStartAndExclusiveAtEnd() {
        val effect = WorkspaceEffect(WorkspaceEffectPresets.MONO, startMs = 1_250L, endMs = 2_000L)

        assertFalse(effect.isActiveAtSourceTime(1_249L))
        assertTrue(effect.isActiveAtSourceTime(1_250L))
        assertTrue(effect.isActiveAtSourceTime(1_999L))
        assertFalse(effect.isActiveAtSourceTime(2_000L))
    }

    @Test
    fun invalidRangeUnknownPresetAndZeroIntensityNeverActivate() {
        assertFalse(WorkspaceEffect("unknown", 10L, 20L).isActiveAtSourceTime(15L))
        assertFalse(WorkspaceEffect(WorkspaceEffectPresets.WARM, 20L, 20L).isActiveAtSourceTime(20L))
        assertFalse(WorkspaceEffect(WorkspaceEffectPresets.WARM, -1L, 20L).isActiveAtSourceTime(10L))
        assertFalse(WorkspaceEffect(WorkspaceEffectPresets.WARM, 10L, 20L, intensity = 0f).isActiveAtSourceTime(10L))
    }

    @Test
    fun allPresetsUseTheCanonicalGlEffectFactoryAndShader() {
        val effects = WorkspaceEffectPresets.all.filter { it != "colour_adjust" }.mapIndexed { index, id ->
            WorkspaceEffect(id, startMs = index * 1_000L, endMs = index * 1_000L + 500L)
        }
        val clip = MediaClip(
            id = "clip", name = "clip", uri = "file:///clip.mp4", durationMs = 10_000L,
            trimEndMs = 10_000L, workspaceEffects = effects
        )

        assertEquals(effects.size, WorkspaceEffectGlEffect.createEffects(effects).size)
        assertEquals(effects.size, WorkspaceEffectGlEffect.forClip(clip).size)
        // Both routes instantiate WorkspaceEffectGlEffect through the same factory; the GLSL
        // contains one shared split implementation whose local UV maps each tile to source 0..1.
        val shader = WorkspaceEffectGlEffect.fragmentShaderSource()
        assertTrue(shader.contains("fract(vTextureCoord.x * count)"))
        assertTrue(shader.contains("texture2D(uTexSampler, sourceUv)"))
        assertTrue(shader.contains("uEnabled * uIntensity"))
        assertTrue(shader.contains("uniform float uElapsed"))
        assertTrue(shader.contains("float heartField(vec2 p)"))
        assertTrue(shader.contains("vec3 bubbleLook(vec2 uv)"))
        assertTrue(shader.contains("float ink = smoothstep(0.12, 0.38, edge)"))
        assertTrue(shader.contains("float phase = fract(uElapsed * 1.15)"))
        assertTrue(shader.contains("uniform float uExposure"))
        assertTrue(shader.contains("uniform float uContrast"))
        assertTrue(shader.contains("uniform float uSaturation"))
        assertTrue(shader.contains("effected * exp2(uExposure)"))
        assertTrue(WorkspaceEffectPresets.all.containsAll(WorkspaceEffectPresets.filterIds))
        assertTrue(WorkspaceEffectPresets.all.containsAll(setOf(
            WorkspaceEffectPresets.MONO,
            WorkspaceEffectPresets.WARM,
            WorkspaceEffectPresets.PIXELATE,
            WorkspaceEffectPresets.SPLIT_2,
            WorkspaceEffectPresets.SPLIT_3,
            WorkspaceEffectPresets.CARTOON,
            WorkspaceEffectPresets.BUBBLE,
            WorkspaceEffectPresets.HEARTS,
            WorkspaceEffectPresets.HEARTBEAT,
            WorkspaceEffectPresets.ICE
        )))
        assertEquals("Cartoon · posterized", WorkspaceEffectPresets.label(WorkspaceEffectPresets.CARTOON))
        assertEquals("Hearts · procedural", WorkspaceEffectPresets.label(WorkspaceEffectPresets.HEARTS))
    }

    @Test
    fun originalKindsStayStableAndAllAddedLooksAndVfxHaveShaderBranches() {
        assertEquals(113, WorkspaceFilterPresetAdditions.entries.size)
        assertTrue(WorkspaceEffectPresets.all.size >= 101)
        assertTrue(WorkspaceFilterPresetAdditions.entries.filter { it.preset.id != "filter_lakha_4k_hdr" }.all { entry ->
            entry.preset.id in WorkspaceEffectPresets.all && entry.preset.id in WorkspaceEffectPresets.filterIds &&
                WorkspaceEffectGlEffect.kindFor(entry.preset.id) == 22
        })
        assertEquals(28, WorkspaceEffectGlEffect.kindFor("filter_lakha_4k_hdr"))
        assertEquals(0, WorkspaceEffectGlEffect.kindFor(WorkspaceEffectPresets.MONO))
        assertEquals(21, WorkspaceEffectGlEffect.kindFor(WorkspaceEffectPresets.FILTER_LAVENDER))
        val vfxIds = listOf(
            "vfx_chromatic_split", "vfx_scan_glitch", "vfx_light_leak", "vfx_vignette", "vfx_edge_glow"
        )
        vfxIds.forEachIndexed { index, id -> assertEquals(23 + index, WorkspaceEffectGlEffect.kindFor(id)) }
        val shader = WorkspaceEffectGlEffect.fragmentShaderSource()
        listOf("uniform vec3 uGain", "uniform vec3 uOffset", "uniform vec3 uTone", "uKind < 22.5", "uKind < 27.5", "uKind < 28.5", "float shadowLift")
            .forEach { assertTrue("Missing shader support: $it", shader.contains(it)) }
    }

    @Test
    fun `shader source is cached once for every preview and export stage`() {
        val first = WorkspaceEffectGlEffect.fragmentShaderSource()
        val second = WorkspaceEffectGlEffect.fragmentShaderSource()
        assertTrue("Compiler GLSL must be non-empty", first.isNotBlank())
        assertTrue("Shader source must be cached, not rebuilt per stage", first === second)
    }

    @Test
    fun switchedOffStackEffectNeverActivatesAndExportDropsItsSlot() {
        val on = WorkspaceEffect(WorkspaceEffectPresets.MONO, 0L, 1_000L)
        val off = on.copy(enabled = false)
        assertTrue(on.isActiveAtSourceTime(500L))
        assertFalse(off.isActiveAtSourceTime(500L))
        // Export route: the off effect produces no shader stage at all.
        assertEquals(1, WorkspaceEffectGlEffect.createEffects(listOf(on, off)).size)
        // Preview route keeps a silent slot so live switch flips stay index-aligned;
        // the shader gates it off via isActiveAtSourceTime above.
        assertEquals(
            2,
            WorkspaceEffectGlEffect.createEffects(listOf(on, off), includeInactiveSlots = true).size
        )
        // Order is render order: the factory preserves stack order exactly.
        val warm = WorkspaceEffect(WorkspaceEffectPresets.WARM, 0L, 1_000L)
        val stages = WorkspaceEffectGlEffect.createEffects(listOf(warm, on))
            .map { (it as WorkspaceEffectGlEffect).effect.id }
        assertEquals(listOf(WorkspaceEffectPresets.WARM, WorkspaceEffectPresets.MONO), stages)
        val reversed = WorkspaceEffectGlEffect.createEffects(listOf(on, warm))
            .map { (it as WorkspaceEffectGlEffect).effect.id }
        assertEquals(listOf(WorkspaceEffectPresets.MONO, WorkspaceEffectPresets.WARM), reversed)
    }
}
