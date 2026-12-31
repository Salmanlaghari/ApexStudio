package com.apexstudio.app.data.text

import com.apexstudio.app.domain.model.TextOverlay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Unit tests for the user-saved text animation preset store (save/load/delete/validation). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class UserTextAnimPresetStoreTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val presetDirectory by lazy { tempFolder.newFolder("presets") }

    private fun newStore() = UserTextAnimPresetStore(presetDirectory)

    @Test
    fun `save then load round trips a custom preset`() {
        val store = newStore()
        val preset = UserTextAnimPreset(
            id = "custom_1",
            name = "My Bounce",
            basePresetId = "ae-kinetic-pop-burst",
            durationMs = 1_500L,
            intensity = 0.8f,
            direction = "LEFT"
        )
        val saved = store.save(preset)
        assertNotNull(saved)
        assertTrue(saved!!.any { it.id == "custom_1" })
        assertEquals(1, store.load().size)

        val loaded = store.load().first { it.id == "custom_1" }
        assertEquals("My Bounce", loaded.name)
        assertEquals("ae-kinetic-pop-burst", loaded.basePresetId)
        assertEquals(1_500L, loaded.durationMs)
        assertEquals(0.8f, loaded.intensity, 0.001f)
        assertEquals("LEFT", loaded.direction)
    }

    @Test
    fun `save replaces by name and dedupes case-insensitively`() {
        val store = newStore()
        store.save(UserTextAnimPreset("custom_1", "My Bounce", "ae-kinetic-pop-burst"))
        store.save(UserTextAnimPreset("custom_2", "my BOUNCE", "ae-kinetic-pop-burst", 1_000L, 0.5f, null))
        val loaded = store.load()
        // One entry (dedupe by name, case-insensitive), and it is the newest.
        assertEquals(1, loaded.size)
        assertEquals("my BOUNCE", loaded[0].name)
        assertEquals(1_000L, loaded[0].durationMs)
    }

    @Test
    fun `delete removes only the targeted preset and persists`() {
        val store = newStore()
        store.save(UserTextAnimPreset("custom_1", "One", "ae-kinetic-pop-burst"))
        store.save(UserTextAnimPreset("custom_2", "Two", "ae-kinetic-zoom-punch"))
        assertEquals(2, store.load().size)

        store.delete("custom_1")
        val after = store.load()
        assertEquals(1, after.size)
        assertTrue(after.none { it.id == "custom_1" })
        assertTrue(after.any { it.id == "custom_2" })

        // Reload from disk (fresh store) still shows the deletion.
        val fresh = UserTextAnimPresetStore(presetDirectory)
        assertEquals(1, fresh.load().size)
    }

    @Test
    fun `custom presets list with built-ins and are applicable and deleteable`() {
        val store = newStore()
        store.save(
            UserTextAnimPreset("custom_1", "My Custom", "ae-kinetic-pop-burst", 1_200L, 0.9f, "RIGHT")
        )
        val builtIns = TextAnimPresetRegistry.presets
        val custom = store.load()

        // Listed together: built-ins are the catalogue, custom are user presets.
        assertTrue(builtIns.isNotEmpty())
        assertEquals(1, custom.size)

        // Applicable: base preset exists and custom params render.
        val base = TextAnimPresetRegistry.find(custom[0].basePresetId)
        assertNotNull(base)
        val params = TextAnimPresetRegistry.Params(
            durationMs = custom[0].durationMs,
            intensity = custom[0].intensity,
            direction = custom[0].direction
        )
        val frame = TextAnimPresetRegistry.render(base!!, params, TextOverlay(id = "x", text = "Hi", startMs = 0L, endMs = 2_000L), 400L)
        assertTrue(frame.alpha in 0f..1f)

        // Deletable.
        val afterDelete = store.delete(custom[0].id)
        assertTrue(afterDelete?.isEmpty() == true)
        assertTrue(store.load().isEmpty())
    }

    @Test
    fun `custom preset parameters are clamped on save and load`() {
        val store = newStore()
        store.save(
            UserTextAnimPreset("custom_1", "Extreme", "ae-kinetic-pop-burst", 999_999L, 5f, null)
        )
        val loaded = store.load().first()
        assertEquals(MAX_DURATION_MS, loaded.durationMs)
        assertEquals(1f, loaded.intensity, 0.001f)
    }

    @Test
    fun `custom preset with blank id or name is rejected`() {
        val store = newStore()
        assertEquals(null, store.save(UserTextAnimPreset("", "NoId", "ae-kinetic-pop-burst")))
        assertEquals(null, store.save(UserTextAnimPreset("custom_x", "   ", "ae-kinetic-pop-burst")))
        assertTrue(store.load().isEmpty())
    }

    @Test
    fun `corrupt store is not silently emptied (read returns null semantics)`() {
        val store = newStore()
        val file = java.io.File(presetDirectory, "user_text_anim_presets.json")
        file.parentFile?.mkdirs()
        file.writeText("{ this is not json ][")

        // read() must return null so mutations refuse to write instead of
        // destroying the store. load() surfaces empty but save() must refuse.
        val loaded = store.load()
        assertTrue(loaded.isEmpty())
        // save must not succeed (returns null) on an unreadable store.
        val result = store.save(UserTextAnimPreset("custom_1", "New", "ae-kinetic-pop-burst"))
        assertEquals(null, result)
        // And the original corrupt file is left untouched.
        assertTrue(file.exists())
    }

}
