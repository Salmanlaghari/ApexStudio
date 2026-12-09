package com.apexstudio.app.domain.model

import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BeautySerializationTest {

    // Matches ProjectRepository's serializer configuration.
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    @Test
    fun roundTripPreservesBeauty() {
        val config = GpuFilterConfig(
            beauty = BeautySettings(skinSmooth = 0.6f, whiten = 0.3f, eyeSharpen = 0.45f)
        )
        val decoded = json.decodeFromString<GpuFilterConfig>(json.encodeToString(config))
        assertEquals(config, decoded)
        assertEquals(0.6f, decoded.beauty.skinSmooth)
        assertEquals(0.3f, decoded.beauty.whiten)
        assertEquals(0.45f, decoded.beauty.eyeSharpen)
    }

    @Test
    fun legacyJsonWithoutBeautyKeyLoadsDefaults() {
        // A filter config saved before the Beauty Panel existed has no
        // beauty key at all; it must load with all-zero beauty settings.
        val legacyJson = """{"filterPresetId":"preset-x","filterIntensity":0.8}"""
        val decoded = json.decodeFromString<GpuFilterConfig>(legacyJson)
        assertEquals("preset-x", decoded.filterPresetId)
        assertTrue(decoded.beauty.isDefault)
        assertEquals(BeautySettings(), decoded.beauty)
    }
}
