package com.apexstudio.app.data.effects

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class EffectsEngineTest {
    @Test
    fun `registry ids are unique`() {
        val ids = EffectsEngine.definitions.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
    }

    @Test
    fun `every listed effect has a real renderer and valid parameter ranges`() {
        assertTrue(EffectsEngine.definitions.isNotEmpty())
        EffectsEngine.definitions.forEach { def ->
            assertTrue("${def.id} must render in preview and export", def.rendersInPreviewAndExport)
            assertTrue("${def.id} has no renderer", def.renderer.id.isNotBlank())
            assertTrue("${def.id} has no params", def.parameters.isNotEmpty())
            def.parameters.forEach { p ->
                assertTrue("${def.id}.${p.key} range invalid", p.isValid)
                assertTrue(p.clamp(p.max + 10f) == p.max)
                assertTrue(p.clamp(p.min - 10f) == p.min)
            }
            assertNotNull(EffectsEngine.byId(def.id))
        }
    }

    @Test
    fun `every fx preset migrated so count matches real shader presets`() {
        assertEquals(com.apexstudio.app.data.fx.FxPreset.values().size, EffectsEngine.migratedCount)
        assertEquals(EffectsEngine.definitions.size, EffectsEngine.definitions.map { it.id }.toSet().size)
    }

    @Test
    fun `search and category filter use the registry`() {
        val vignette = EffectsEngine.byId("vignette")
        assertNotNull(vignette)
        assertTrue(EffectsEngine.search("vignette").any { it.id == "vignette" })
        assertTrue(EffectsEngine.byCategory(vignette!!.category).all { it.category == vignette.category })
        assertFalse(EffectsEngine.canApply("does_not_exist", emptySet()))
    }

    @Test
    fun `pack effects are gated until downloaded`() {
        val creator = EffectsEngine.definitions.first { it.pack == EffectPack.CREATOR }
        assertTrue(EffectsEngine.requiresDownload(creator, emptySet()))
        assertFalse(EffectsEngine.canApply(creator.id, emptySet()))
        assertTrue(EffectsEngine.canApply(creator.id, setOf(EffectPack.CREATOR.id)))
    }

    @Test
    fun `custom presets save load rename delete and clamp parameters`() {
        val saved = CustomEffectPresetStore.add(
            emptyList(), "My Vignette", "vignette", mapOf("intensity" to 5f, "speed" to -1f)
        )
        assertNotNull(saved)
        val preset = saved!!.single()
        assertEquals("My Vignette", preset.name)
        assertEquals(1f, preset.parameters["intensity"]!!, 0.0001f)
        assertEquals(0.25f, preset.parameters["speed"]!!, 0.0001f)

        val decoded = CustomEffectPresetStore.decode(CustomEffectPresetStore.encode(saved))
        assertEquals(1, decoded.size)
        assertEquals(preset.id, decoded.single().id)
        assertEquals(preset.parameters, decoded.single().parameters)

        val renamed = CustomEffectPresetStore.rename(decoded, preset.id, "Renamed")
        assertEquals("Renamed", renamed.single().name)
        assertTrue(CustomEffectPresetStore.remove(renamed, preset.id).isEmpty())
    }

    @Test
    fun `invalid custom preset input is rejected`() {
        assertTrue(CustomEffectPresetStore.add(emptyList(), "  ", "vignette", emptyMap()) == null)
        assertTrue(CustomEffectPresetStore.add(emptyList(), "x", "nope", emptyMap()) == null)
        assertEquals(emptyList<CustomEffectPreset>(), CustomEffectPresetStore.decode("not json"))
        assertEquals(emptyList<CustomEffectPreset>(), CustomEffectPresetStore.decode(null))
    }
}
