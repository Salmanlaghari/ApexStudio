package com.apexstudio.app.domain.model

import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NestedClipSerializationTest {

    // Matches ProjectRepository's serializer configuration.
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    @Test
    fun legacyClipJsonWithoutNestedFieldsDecodesWithDefaults() {
        val legacy = """
            {"id":"v1","name":"v1","uri":"file:///v1.mp4","durationMs":10000,"trimEndMs":10000}
        """.trimIndent()
        val clip = json.decodeFromString<MediaClip>(legacy)
        assertFalse(clip.isNestedClip)
        assertNull(clip.nestedRenderedFileName)
        assertTrue(clip.nestedSourceClipIds.isEmpty())
        assertNull(clip.nestedSourceSpanDurationMs)
    }

    @Test
    fun nestedClipRoundTrips() {
        val clip = MediaClip(
            id = "n1", name = "Nested Clip", uri = "file:///nested_x.mp4",
            durationMs = 8_000L, trimEndMs = 8_000L, type = ClipType.VIDEO,
            nestedRenderedFileName = "nested_x.mp4",
            nestedSourceClipIds = listOf("a", "b"),
            nestedSourceSpanDurationMs = 8_500L
        )
        val decoded = json.decodeFromString<MediaClip>(json.encodeToString(clip))
        assertEquals(clip, decoded)
        assertTrue(decoded.isNestedClip)
    }
}
