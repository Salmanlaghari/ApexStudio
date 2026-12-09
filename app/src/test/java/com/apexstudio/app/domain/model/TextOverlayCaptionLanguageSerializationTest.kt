package com.apexstudio.app.domain.model

import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Pins the caption-translation model contract: `captionLanguage` must
 * round-trip, and project JSON saved before the field existed (no key at
 * all) must load with a null language — same precedent as
 * [BeautySerializationTest].
 */
class TextOverlayCaptionLanguageSerializationTest {

    // Matches ProjectRepository's serializer configuration.
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    @Test
    fun roundTripPreservesCaptionLanguage() {
        val overlay = TextOverlay.of(text = "ہیلو").copy(
            presetId = "caption_translated",
            captionLanguage = "ur"
        )
        val decoded = json.decodeFromString<TextOverlay>(json.encodeToString(overlay))
        assertEquals(overlay, decoded)
        assertEquals("ur", decoded.captionLanguage)
    }

    @Test
    fun legacyJsonWithoutCaptionLanguageKeyLoadsNull() {
        val legacyJson = """{"id":"ov1","text":"Hello","presetId":"caption_auto"}"""
        val decoded = json.decodeFromString<TextOverlay>(legacyJson)
        assertEquals("Hello", decoded.text)
        assertEquals("caption_auto", decoded.presetId)
        assertNull(decoded.captionLanguage)
    }
}
