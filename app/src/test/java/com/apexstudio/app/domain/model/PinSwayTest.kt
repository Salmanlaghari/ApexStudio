package com.apexstudio.app.domain.model

import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class PinSwayTest {

    // Matches ProjectRepository's serializer configuration.
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private fun settingsWith(vararg pins: SwayPin) =
        PinSwaySettings(pins = pins.toList())

    @Test
    fun stillPinNeverMoves() {
        val settings = settingsWith(
            SwayPin(id = "a", x = 0.3f, y = 0.4f, style = PinSwayStyle.STILL)
        )
        for (t in listOf(0L, 500L, 2_000L, 10_000L)) {
            val frame = PinSwayMath.framesAt(settings, t).single()
            assertEquals(0f, frame.dx, 1e-6f)
            assertEquals(0f, frame.dy, 1e-6f)
            assertEquals(0.3f, frame.x, 1e-6f)
            assertEquals(0.4f, frame.y, 1e-6f)
        }
        assertFalse(settings.hasMovement)
    }

    @Test
    fun breezeMovesGentlyAndDeterministically() {
        val settings = settingsWith(SwayPin(id = "a", x = 0.5f, y = 0.5f))
        assertTrue(settings.hasMovement)
        val first = PinSwayMath.framesAt(settings, 1_234L)
        val again = PinSwayMath.framesAt(settings, 1_234L)
        assertEquals(first, again)
        // Gentle by design: pull stays within ~5% of the frame.
        for (t in 0L..10_000L step 137L) {
            val frame = PinSwayMath.framesAt(settings, t).single()
            assertTrue(abs(frame.dx) <= 0.051f)
            assertTrue(abs(frame.dy) <= 0.051f)
        }
        // And it does actually move over time.
        val positions = (0L..4_000L step 250L).map {
            PinSwayMath.framesAt(settings, it).single().dx
        }
        assertTrue(positions.max() - positions.min() > 0.01f)
    }

    @Test
    fun amountScalesMovement() {
        val pin = SwayPin(id = "a", x = 0.5f, y = 0.5f)
        fun maxPull(amount: Float): Float =
            (0L..6_000L step 100L).maxOf {
                abs(PinSwayMath.framesAt(
                    PinSwaySettings(pins = listOf(pin), amount = amount), it
                ).single().dx)
            }
        assertTrue(maxPull(1f) > maxPull(0.5f))
        assertTrue(maxPull(0.5f) > maxPull(0f))
    }

    @Test
    fun bounceOnlyHopsUpward() {
        val settings = settingsWith(
            SwayPin(id = "a", x = 0.5f, y = 0.5f, style = PinSwayStyle.BOUNCE)
        )
        for (t in 0L..6_000L step 90L) {
            val frame = PinSwayMath.framesAt(settings, t).single()
            assertTrue("dy=${frame.dy} at $t", frame.dy <= 1e-6f)
        }
    }

    @Test
    fun rememberedSpotsGlideAndHold() {
        val pin = SwayPin(
            id = "a", x = 0.5f, y = 0.5f, style = PinSwayStyle.STILL,
            spots = listOf(
                PinSpot(timeMs = 1_000L, dx = 0f, dy = 0f),
                PinSpot(timeMs = 3_000L, dx = 0.1f, dy = -0.05f)
            )
        )
        val settings = settingsWith(pin)
        assertTrue(settings.hasMovement)
        // Holds before the first spot and after the last.
        assertEquals(0f, PinSwayMath.framesAt(settings, 0L).single().dx, 1e-6f)
        assertEquals(0.1f, PinSwayMath.framesAt(settings, 9_000L).single().dx, 1e-6f)
        // Smoothstep midpoint is exactly halfway.
        val mid = PinSwayMath.framesAt(settings, 2_000L).single()
        assertEquals(0.05f, mid.dx, 1e-6f)
        assertEquals(-0.025f, mid.dy, 1e-6f)
        // Monotonic glide between spots.
        var previous = -1f
        for (t in 1_000L..3_000L step 200L) {
            val dx = PinSwayMath.framesAt(settings, t).single().dx
            assertTrue(dx >= previous)
            previous = dx
        }
    }

    @Test
    fun sanitizedTamesStaleValues() {
        val wild = PinSwaySettings(
            pins = (1..12).map {
                SwayPin(
                    id = "p$it", x = Float.NaN, y = 2f,
                    spots = listOf(PinSpot(timeMs = -5L, dx = 9f, dy = Float.NaN))
                )
            },
            amount = 7f,
            speed = Float.NaN
        ).sanitized()
        assertEquals(PinSwaySettings.MAX_PINS, wild.pins.size)
        assertEquals(0.5f, wild.pins.first().x)
        assertEquals(1f, wild.pins.first().y)
        assertEquals(0L, wild.pins.first().spots.first().timeMs)
        assertEquals(
            PinSwaySettings.MAX_SPOT_OFFSET,
            wild.pins.first().spots.first().dx
        )
        assertEquals(0f, wild.pins.first().spots.first().dy)
        assertEquals(1f, wild.amount)
        assertEquals(PinSwaySettings.DEFAULT_SPEED, wild.speed)
    }

    @Test
    fun roundTripPreservesPinsOnClip() {
        val clip = MediaClip(
            id = "c1", name = "clip.mp4", uri = "file:///clip.mp4",
            durationMs = 10_000L, trimEndMs = 10_000L,
            pinSway = PinSwaySettings(
                pins = listOf(
                    SwayPin(
                        id = "p1", x = 0.25f, y = 0.75f,
                        style = PinSwayStyle.WAVE,
                        spots = listOf(PinSpot(timeMs = 2_000L, dx = 0.05f, dy = 0.02f))
                    ),
                    SwayPin(id = "p2", x = 0.8f, y = 0.2f, style = PinSwayStyle.STILL)
                ),
                amount = 0.7f,
                speed = 1.5f
            )
        )
        val decoded = json.decodeFromString<MediaClip>(json.encodeToString(clip))
        assertEquals(clip, decoded)
        assertEquals(2, decoded.pinSway.pins.size)
    }

    @Test
    fun legacyJsonWithoutPinSwayKeyLoadsDefaults() {
        val legacyJson = """{"id":"c1","name":"clip.mp4","uri":"file:///clip.mp4",""" +
            """"durationMs":10000,"trimEndMs":10000}"""
        val decoded = json.decodeFromString<MediaClip>(legacyJson)
        assertEquals(PinSwaySettings(), decoded.pinSway)
        assertFalse(decoded.pinSway.hasMovement)
    }
}
