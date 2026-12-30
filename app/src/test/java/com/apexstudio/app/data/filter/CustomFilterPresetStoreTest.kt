package com.apexstudio.app.data.filter

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CustomFilterPresetStoreTest {
    @Test
    fun `custom filter presets save load rename delete and clamp intensity`() {
        val saved = CustomFilterPresetStore.add(
            emptyList(), "My Warm", "warm", 5f
        )
        assertTrue(saved != null)
        val preset = saved!!.single()
        assertEquals("My Warm", preset.name)
        assertEquals(1f, preset.intensity, 0.0001f)

        val decoded = CustomFilterPresetStore.decode(CustomFilterPresetStore.encode(saved))
        assertEquals(1, decoded.size)
        assertEquals(preset.id, decoded.single().id)

        val renamed = CustomFilterPresetStore.rename(decoded, preset.id, "Renamed")
        assertEquals("Renamed", renamed.single().name)
        assertTrue(CustomFilterPresetStore.remove(renamed, preset.id).isEmpty())
    }

    @Test
    fun `invalid input is rejected`() {
        assertNull(CustomFilterPresetStore.add(emptyList(), "  ", "warm", 0.5f))
        assertNull(CustomFilterPresetStore.add(emptyList(), "x", "  ", 0.5f))
        assertEquals(emptyList<CustomFilterPreset>(), CustomFilterPresetStore.decode("not json"))
        assertEquals(emptyList<CustomFilterPreset>(), CustomFilterPresetStore.decode(null))
    }
}
