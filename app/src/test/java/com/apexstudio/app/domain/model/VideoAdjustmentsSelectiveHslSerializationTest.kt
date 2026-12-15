package com.apexstudio.app.domain.model

import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoAdjustmentsSelectiveHslSerializationTest {
    @Test
    fun selectiveHslRoundTripsAndTriggersTheShaderAdjustmentPath() {
        val grade = VideoAdjustments(
            selectiveHsl = SelectiveHslAdjustments(
                blue = HslBandAdjustment(hueShift = -24f, saturation = 0.3f, lightness = -0.12f),
                magenta = HslBandAdjustment(saturation = -0.4f)
            )
        )

        val decoded = Json.decodeFromString<VideoAdjustments>(Json.encodeToString(grade))

        assertEquals(grade, decoded)
        assertFalse(decoded.isDefault)
        assertTrue(decoded.hasNonMatrixAdjustments)
    }

    @Test
    fun adjustmentsJsonWrittenBeforeHslDefaultsToNoSelectiveGrade() {
        val legacy = Json.decodeFromString<VideoAdjustments>("""{"brightness":0.27,"contrast":1.1}""")

        assertEquals(SelectiveHslAdjustments(), legacy.selectiveHsl)
        assertTrue(legacy.selectiveHsl.isDefault)
    }

    @Test
    fun hslAreaDefaultsToHalkaLowLevelStrength() {
        // Prince, 15 Dec 2026: area rang ulta heavy tha — default
        // strength halka, feather soft, purani JSON bhi gentle.
        assertEquals(0.35f, HslAreaMask().strength, 0.0001f)
        assertEquals(0.25f, HslAreaMask().feather, 0.0001f)
        val legacy = Json.decodeFromString<HslAreaMask>(
            """{"enabled":true,"centerX":0.5,"centerY":0.5}"""
        )
        assertEquals(0.35f, legacy.strength, 0.0001f)
        assertEquals(1f, HslAreaMask(strength = 4f).sanitized().strength, 0.0001f)
        assertEquals(0.35f, HslAreaMask(strength = Float.NaN).sanitized().strength, 0.0001f)
    }
}
