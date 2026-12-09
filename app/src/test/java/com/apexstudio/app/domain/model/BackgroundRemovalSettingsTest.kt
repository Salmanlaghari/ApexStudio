package com.apexstudio.app.domain.model

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit tests for the background-removal settings model
 * (Workstream E, PR-A). Pure Kotlin — no Android dependencies.
 */
class BackgroundRemovalSettingsTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `defaults to disabled`() {
        assertFalse(BackgroundRemovalSettings().enabled)
        assertFalse(MediaClip(
            id = "c1", name = "Clip", uri = "file:///v.mp4",
            durationMs = 1000L, trimEndMs = 1000L
        ).backgroundRemoval.enabled)
    }

    @Test
    fun `settings round-trip through JSON`() {
        val settings = BackgroundRemovalSettings(enabled = true)
        val decoded = json.decodeFromString<BackgroundRemovalSettings>(json.encodeToString(settings))
        assertEquals(settings, decoded)
    }

    @Test
    fun `clip JSON without the backgroundRemoval key decodes as disabled`() {
        // A clip serialised before this feature existed: the key is
        // absent and the default must apply, not an exception.
        val legacyJson = """
            {"id":"c1","name":"Clip","uri":"file:///v.mp4","durationMs":1000,"trimEndMs":1000}
        """.trimIndent()
        val clip = json.decodeFromString<MediaClip>(legacyJson)
        assertFalse(clip.backgroundRemoval.enabled)
    }

    @Test
    fun `clip with removal enabled round-trips`() {
        val clip = MediaClip(
            id = "c1", name = "Clip", uri = "file:///v.mp4",
            durationMs = 1000L, trimEndMs = 1000L,
            backgroundRemoval = BackgroundRemovalSettings(enabled = true)
        )
        val decoded = json.decodeFromString<MediaClip>(json.encodeToString(clip))
        assertTrue(decoded.backgroundRemoval.enabled)
        assertEquals(clip.id, decoded.id)
    }
}
