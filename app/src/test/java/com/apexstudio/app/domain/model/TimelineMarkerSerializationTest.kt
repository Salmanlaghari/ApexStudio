package com.apexstudio.app.domain.model

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Serialization/back-compat tests for [TimelineMarker] on [Project],
 * using the same Json configuration as ProjectRepository.
 */
class TimelineMarkerSerializationTest {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = false
    }

    @Test
    fun `project with markers round-trips through JSON`() {
        val marker = TimelineMarker(
            id = "m1",
            timeMs = 12_345L,
            name = "Beat drop",
            colorArgb = 0xFFFFC107.toInt()
        )
        val project = Project(
            id = "p1",
            name = "Markers",
            durationMs = 60_000L,
            markers = listOf(marker)
        )
        val encoded = json.encodeToString(Project.serializer(), project)
        assertTrue(encoded.contains("\"markers\""))
        val restored = json.decodeFromString(Project.serializer(), encoded)
        assertEquals(listOf(marker), restored.markers)
    }

    @Test
    fun `amber colour survives signed int encoding`() {
        val amber = 0xFFFFC107.toInt()
        assertTrue(amber < 0) // ARGB values above 0x7FFFFFFF are negative ints
        val project = Project(
            id = "p1",
            name = "Amber",
            durationMs = 1_000L,
            markers = listOf(TimelineMarker(id = "m", timeMs = 0L, name = "Start", colorArgb = amber))
        )
        val restored = json.decodeFromString(
            Project.serializer(),
            json.encodeToString(Project.serializer(), project)
        )
        assertEquals(amber, restored.markers.single().colorArgb)
    }

    @Test
    fun `legacy project JSON without markers key decodes to empty list`() {
        // Exact pre-markers project shape: no "markers" key at all.
        val legacyJson = """{"id":"old","name":"Legacy","durationMs":5000}"""
        val restored = json.decodeFromString(Project.serializer(), legacyJson)
        assertEquals(emptyList<TimelineMarker>(), restored.markers)
        assertEquals("old", restored.id)
        assertEquals(5_000L, restored.durationMs)
    }
}
