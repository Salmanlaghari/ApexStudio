package com.apexstudio.app.data.filter

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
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
        assertEquals(emptyList<CustomFilterPreset>(), CustomFilterPresetStore.decode(""))
    }

    @Test
    fun `decode clamps intensity and drops invalid entries`() {
        val raw = """
            [
              {"id":"a","name":"A","filterId":"warm","intensity":9},
              {"id":"b","name":"B","filterId":"cool","intensity":-3},
              {"id":"","name":"No Id","filterId":"warm","intensity":0.5},
              {"id":"c","name":"","filterId":"warm","intensity":0.5},
              {"id":"d","name":"D","filterId":"","intensity":0.5},
              "not an object"
            ]
        """.trimIndent()
        val decoded = CustomFilterPresetStore.decode(raw)
        assertEquals(listOf("a", "b"), decoded.map { it.id })
        assertEquals(1f, decoded[0].intensity, 0.0001f)
        assertEquals(0f, decoded[1].intensity, 0.0001f)
    }

    @Test
    fun `decode handles non-numeric intensity with default`() {
        val raw = """[{"id":"a","name":"A","filterId":"warm","intensity":"oops"}]"""
        val decoded = CustomFilterPresetStore.decode(raw)
        assertEquals(1, decoded.size)
        assertEquals(0.85f, decoded.single().intensity, 0.0001f)
    }
}
