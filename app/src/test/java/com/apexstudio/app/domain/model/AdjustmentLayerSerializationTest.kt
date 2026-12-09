package com.apexstudio.app.domain.model

import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AdjustmentLayerSerializationTest {

    // Matches ProjectRepository's serializer configuration.
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    @Test
    fun roundTripPreservesLayers() {
        val layer = AdjustmentLayerClip(
            id = "layer-1",
            name = "Warm look",
            timelineOffsetMs = 1_500L,
            durationMs = 4_000L,
            lut = ProjectLutSettings(filterId = "preset-x", intensity = 0.7f),
            adjustments = VideoAdjustments(contrast = 1.3f, saturation = 0.9f),
            colorStudioGrade = ColorStudioGrade(brightness = 0.1f, contrast = 1.1f),
            enabled = true
        )
        val project = Project(
            id = "p1",
            name = "Round trip",
            durationMs = 20_000L,
            adjustmentLayers = listOf(layer),
            hiddenAdjustmentLayers = setOf("other"),
            lockedAdjustmentLayers = setOf("layer-1")
        )
        val decoded = json.decodeFromString<Project>(json.encodeToString(project))
        assertEquals(project, decoded)
        assertEquals(listOf(layer), decoded.adjustmentLayers)
    }

    @Test
    fun legacyProjectWithoutLayersLoadsEmpty() {
        // A project saved before adjustment layers existed has no
        // adjustmentLayers field at all; it must load with an empty list.
        val legacyJson = """{"id":"old","name":"Legacy","durationMs":5000}"""
        val decoded = json.decodeFromString<Project>(legacyJson)
        assertTrue(decoded.adjustmentLayers.isEmpty())
        assertTrue(decoded.hiddenAdjustmentLayers.isEmpty())
        assertTrue(decoded.lockedAdjustmentLayers.isEmpty())
    }

    @Test
    fun legacyLayerJsonDefaultsGradeFields() {
        // A layer entry missing the grade fields decodes to neutral defaults.
        val layerJson = """{"id":"l1","name":"A","timelineOffsetMs":0,"durationMs":1000}"""
        val decoded = json.decodeFromString<AdjustmentLayerClip>(layerJson)
        assertEquals(VideoAdjustments(), decoded.adjustments)
        assertEquals(null, decoded.lut)
        assertEquals(null, decoded.colorStudioGrade)
        assertTrue(decoded.enabled)
    }
}
