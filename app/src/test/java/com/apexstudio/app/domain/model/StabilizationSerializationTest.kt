package com.apexstudio.app.domain.model

import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StabilizationSerializationTest {

    // Matches ProjectRepository's serializer configuration.
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    @Test
    fun roundTripPreservesStabilization() {
        val clip = MediaClip(
            id = "c1", name = "clip.mp4", uri = "file:///clip.mp4",
            durationMs = 10_000L, trimEndMs = 10_000L,
            stabilization = StabilizationSettings(enabled = true, smoothness = 0.8f)
        )
        val decoded = json.decodeFromString<MediaClip>(json.encodeToString(clip))
        assertEquals(clip, decoded)
        assertTrue(decoded.stabilization.enabled)
        assertEquals(0.8f, decoded.stabilization.smoothness)
    }

    @Test
    fun legacyJsonWithoutStabilizationKeyLoadsDefaults() {
        // A clip saved before Wave 3 has no stabilization key at all.
        val legacyJson = """{"id":"c1","name":"clip.mp4","uri":"file:///clip.mp4",""" +
            """"durationMs":10000,"trimEndMs":10000}"""
        val decoded = json.decodeFromString<MediaClip>(legacyJson)
        assertEquals(StabilizationSettings(), decoded.stabilization)
        assertTrue(decoded.stabilization.isDefault)
    }

    @Test
    fun legacyJsonWithoutModeLoadsGyroDefault() {
        val legacyJson = """{"id":"c1","name":"clip.mp4","uri":"file:///clip.mp4",""" +
            """"durationMs":10000,"trimEndMs":10000,""" +
            """"stabilization":{"enabled":true,"smoothness":0.7}}"""
        val decoded = json.decodeFromString<MediaClip>(legacyJson)
        assertEquals(StabilizationMode.GYRO, decoded.stabilization.mode)
        assertTrue(decoded.stabilization.enabled)
    }

    @Test
    fun softwareModeRoundTripsAndSanitizes() {
        val settings = StabilizationSettings(
            enabled = true,
            smoothness = 0.6f,
            mode = StabilizationMode.SOFTWARE
        )
        val decoded = json.decodeFromString<StabilizationSettings>(
            json.encodeToString(settings)
        )
        assertEquals(settings, decoded)
        assertEquals(
            StabilizationMode.SOFTWARE,
            settings.copy(smoothness = 2f).sanitized().mode
        )
        assertEquals(StabilizationSettings(), StabilizationSettings().sanitized())
    }

    @Test
    fun sanitizedClampsAndRepairs() {
        assertEquals(1f, StabilizationSettings(smoothness = 1.5f).sanitized().smoothness)
        assertEquals(0f, StabilizationSettings(smoothness = -1f).sanitized().smoothness)
        assertEquals(0.5f, StabilizationSettings(smoothness = Float.NaN).sanitized().smoothness)
        assertEquals(
            StabilizationSettings(),
            StabilizationSettings(enabled = false, smoothness = 0.5f).sanitized()
        )
    }
}
