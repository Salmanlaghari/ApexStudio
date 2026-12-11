package com.apexstudio.app.domain.model

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EffectStackTest {
    private fun effect(id: String) = WorkspaceEffect(id, startMs = 0L, endMs = 1_000L)

    @Test
    fun catalogCoversEveryStackableEffectWithPlainWords() {
        val catalogIds = EffectStack.catalog.map { it.id }
        assertEquals(WorkspaceEffectPresets.all, catalogIds.toSet())
        assertEquals("no duplicate catalog rows", catalogIds.size, catalogIds.toSet().size)
        assertTrue(EffectStack.catalog.all { it.label.isNotBlank() && it.description.isNotBlank() })
        assertTrue(EffectStack.describe("unknown_id").isNotBlank())
    }

    @Test
    fun addAppendsAtBottomAndRespectsCapAndUnknownIds() {
        val one = EffectStack.added(emptyList(), WorkspaceEffectPresets.MONO, 100L, 900L)
        assertEquals(1, one.size)
        assertEquals(100L, one[0].startMs)
        assertTrue(one[0].enabled)

        val two = EffectStack.added(one, WorkspaceEffectPresets.VFX_VIGNETTE, 0L, 1_000L)
        assertEquals(
            listOf(WorkspaceEffectPresets.MONO, WorkspaceEffectPresets.VFX_VIGNETTE),
            two.map { it.id }
        )

        assertEquals(two, EffectStack.added(two, "not_a_real_effect", 0L, 1_000L))
        assertEquals(two, EffectStack.added(two, WorkspaceEffectPresets.WARM, 500L, 500L))

        val full = List(EffectStack.MAX_EFFECTS_PER_CLIP) { effect(WorkspaceEffectPresets.WARM) }
        assertFalse(EffectStack.canAdd(full))
        assertEquals(full, EffectStack.added(full, WorkspaceEffectPresets.MONO, 0L, 1_000L))
    }

    @Test
    fun moveToggleIntensityAndRemoveAreOrderPreservingAndSafe() {
        val stack = listOf(
            effect(WorkspaceEffectPresets.MONO),
            effect(WorkspaceEffectPresets.WARM),
            effect(WorkspaceEffectPresets.VFX_EDGE_GLOW)
        )
        assertEquals(
            listOf(WorkspaceEffectPresets.WARM, WorkspaceEffectPresets.VFX_EDGE_GLOW, WorkspaceEffectPresets.MONO),
            EffectStack.moved(stack, 0, 2).map { it.id }
        )
        assertEquals(stack, EffectStack.moved(stack, 1, 1))
        assertEquals(stack, EffectStack.moved(stack, -1, 0))
        assertEquals(stack, EffectStack.moved(stack, 0, 99))

        val toggled = EffectStack.withEnabled(stack, 1, false)
        assertFalse(toggled[1].enabled)
        assertTrue(toggled[0].enabled && toggled[2].enabled)
        assertEquals(stack, EffectStack.withEnabled(stack, 99, false))

        assertEquals(0.25f, EffectStack.withIntensity(stack, 0, 0.25f)[0].intensity, 0f)
        assertEquals(1f, EffectStack.withIntensity(stack, 0, 4f)[0].intensity, 0f)
        assertEquals(stack, EffectStack.withIntensity(stack, 0, Float.NaN))

        assertEquals(
            listOf(WorkspaceEffectPresets.MONO, WorkspaceEffectPresets.VFX_EDGE_GLOW),
            EffectStack.removedAt(stack, 1).map { it.id }
        )
        assertEquals(stack, EffectStack.removedAt(stack, 99))
    }

    @Test
    fun oldSavedProjectsWithoutEnabledFieldLoadAsSwitchedOn() {
        val json = Json { ignoreUnknownKeys = true }
        val old = json.decodeFromString<WorkspaceEffect>(
            """{"id":"mono","startMs":0,"endMs":1000,"intensity":0.5}"""
        )
        assertTrue(old.enabled)
        val off = json.decodeFromString<WorkspaceEffect>(
            """{"id":"mono","startMs":0,"endMs":1000,"enabled":false}"""
        )
        assertFalse(off.enabled)
        // Round-trip keeps the switch and the order-bearing fields intact.
        val encoded = json.encodeToString(WorkspaceEffect.serializer(), off)
        assertEquals(off, json.decodeFromString<WorkspaceEffect>(encoded))
    }
}
