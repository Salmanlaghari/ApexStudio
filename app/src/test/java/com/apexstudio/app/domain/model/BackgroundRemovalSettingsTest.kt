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

    // ---- PR-C: feather / spill fields ----

    @Test
    fun `edge controls default to the legacy behaviour`() {
        val settings = BackgroundRemovalSettings()
        assertEquals(6f, settings.featherPx, 0.001f)
        assertEquals(0f, settings.spillSuppression, 0.001f)
    }

    @Test
    fun `settings with edge controls round-trip through JSON`() {
        val settings = BackgroundRemovalSettings(enabled = true, featherPx = 12f, spillSuppression = 0.75f)
        val decoded = json.decodeFromString<BackgroundRemovalSettings>(json.encodeToString(settings))
        assertEquals(settings, decoded)
    }

    @Test
    fun `settings JSON with only the enabled key decodes with edge defaults`() {
        // A settings object serialised by PR-A/PR-B: the new keys are
        // absent and the defaults must apply, not an exception.
        val decoded = json.decodeFromString<BackgroundRemovalSettings>("""{"enabled":true}""")
        assertTrue(decoded.enabled)
        assertEquals(6f, decoded.featherPx, 0.001f)
        assertEquals(0f, decoded.spillSuppression, 0.001f)
    }

    @Test
    fun `sanitized clamps edge controls into range`() {
        val clamped = BackgroundRemovalSettings(featherPx = 99f, spillSuppression = 2f).sanitized()
        assertEquals(24f, clamped.featherPx, 0.001f)
        assertEquals(1f, clamped.spillSuppression, 0.001f)
        val floored = BackgroundRemovalSettings(featherPx = -5f, spillSuppression = -1f).sanitized()
        assertEquals(0f, floored.featherPx, 0.001f)
        assertEquals(0f, floored.spillSuppression, 0.001f)
        val inRange = BackgroundRemovalSettings(featherPx = 10f, spillSuppression = 0.5f).sanitized()
        assertEquals(10f, inRange.featherPx, 0.001f)
        assertEquals(0.5f, inRange.spillSuppression, 0.001f)
    }

    @Test
    fun `sanitized replaces non-finite edge controls with the defaults`() {
        val cleaned = BackgroundRemovalSettings(
            featherPx = Float.NaN, spillSuppression = Float.POSITIVE_INFINITY
        ).sanitized()
        assertEquals(6f, cleaned.featherPx, 0.001f)
        assertEquals(0f, cleaned.spillSuppression, 0.001f)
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
