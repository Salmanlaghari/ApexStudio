package com.apexstudio.app.domain.model

import com.apexstudio.app.presentation.state.KeyframeCommand
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * CapCut-style keyframes: easing per segment, constant hold before the first
 * and after the last keyframe, add/remove/move safety, and project JSON
 * persistence that stays readable for old projects without keyframes.
 *
 * Preview and export both sample [KeyframeTrack.interpolateAt], so these tests
 * pin the shared evaluation path.
 */
class CapCutKeyframeTest {

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private fun key(
        id: String,
        timeMs: Long,
        curve: KeyframeCurve = KeyframeCurve.LINEAR,
        x: Float = 0f,
        y: Float = 0f,
        scale: Float = 1f,
        rotation: Float = 0f,
        opacity: Float = 1f
    ) = Keyframe(
        id = id,
        timeMs = timeMs,
        translateX = x,
        translateY = y,
        scale = scale,
        rotationDeg = rotation,
        opacity = opacity,
        curve = curve
    )

    @Test
    fun `each required easing curve shapes position scale rotation and opacity`() {
        val expectedEased = mapOf(
            KeyframeCurve.LINEAR to 0.25f,
            KeyframeCurve.EASE_IN to 0.0625f,
            KeyframeCurve.EASE_OUT to 0.4375f,
            KeyframeCurve.EASE_IN_OUT to 0.125f
        )
        for ((curve, eased) in expectedEased) {
            val track = KeyframeTrack(
                listOf(
                    key("start", 0L, KeyframeCurve.LINEAR, x = 0f, y = 0f, scale = 1f, rotation = 0f, opacity = 1f),
                    key("end", 1_000L, curve, x = 100f, y = -50f, scale = 2f, rotation = 90f, opacity = 0.5f)
                )
            )
            val t = track.interpolateAt(250L)
            assertEquals("$curve x", 100f * eased, t.translateX, 0.0005f)
            assertEquals("$curve y", -50f * eased, t.translateY, 0.0005f)
            assertEquals("$curve scale", 1f + 1f * eased, t.scale, 0.0005f)
            assertEquals("$curve rotation", 90f * eased, t.rotationDeg, 0.0005f)
            assertEquals("$curve opacity", 1f - 0.5f * eased, t.opacity, 0.0005f)
        }
    }

    @Test
    fun `adjacent segments use their own incoming curve`() {
        val track = KeyframeTrack(
            listOf(
                key("a", 0L, x = 0f),
                key("b", 1_000L, KeyframeCurve.EASE_IN, x = 100f),
                key("c", 2_000L, KeyframeCurve.EASE_OUT, x = 200f)
            )
        )
        // First segment (incoming key b, EASE_IN): 0.5^2 = 0.25 -> 25.
        assertEquals(25f, track.interpolateAt(500L).translateX, 0.001f)
        // Second segment (incoming key c, EASE_OUT): 1 - 0.5^2 = 0.75 -> 100 + 100 * 0.75.
        assertEquals(175f, track.interpolateAt(1_500L).translateX, 0.001f)
    }

    @Test
    fun `values hold constant before the first and after the last keyframe`() {
        val track = KeyframeTrack(
            listOf(
                key("a", 1_000L, x = 10f, y = -5f, scale = 1.5f, rotation = 20f, opacity = 0.8f),
                key("b", 3_000L, KeyframeCurve.EASE_IN_OUT, x = 30f, y = 5f, scale = 2.5f, rotation = 60f, opacity = 0.2f)
            )
        )
        val before = track.interpolateAt(0L)
        assertEquals(10f, before.translateX, 0f)
        assertEquals(-5f, before.translateY, 0f)
        assertEquals(1.5f, before.scale, 0f)
        assertEquals(20f, before.rotationDeg, 0f)
        assertEquals(0.8f, before.opacity, 0f)

        val after = track.interpolateAt(99_000L)
        assertEquals(30f, after.translateX, 0f)
        assertEquals(5f, after.translateY, 0f)
        assertEquals(2.5f, after.scale, 0f)
        assertEquals(60f, after.rotationDeg, 0f)
        assertEquals(0.2f, after.opacity, 0f)
    }

    @Test
    fun `diamond add toggle removes only the matching keyframe and keeps neighbors animating`() {
        var track = KeyframeTrack()
        // Tap 1: add a keyframe at the playhead.
        track = KeyframeCommand.Add(key("k1", 1_000L, x = 10f)).apply(track)
        assertEquals(listOf(1_000L), track.keyframes.map { it.timeMs })

        // Tap 2 at the same time with another id is rejected: no duplicate diamonds.
        track = KeyframeCommand.Add(key("dup", 1_000L, x = 99f)).apply(track)
        assertEquals(1, track.keyframes.size)
        assertEquals(10f, track.keyframes.single().translateX, 0f)

        // Add neighbors, then remove the middle key (tap again on its diamond).
        track = KeyframeCommand.Add(key("k0", 0L, x = 0f)).apply(track)
        track = KeyframeCommand.Add(key("k2", 2_000L, x = 30f)).apply(track)
        assertEquals(listOf(0L, 1_000L, 2_000L), track.keyframes.map { it.timeMs })

        val removed = KeyframeCommand.Remove("k1").apply(track)
        assertEquals(listOf(0L, 2_000L), removed.keyframes.map { it.timeMs })
        // Still animates linearly between the surviving neighbors.
        assertEquals(15f, removed.interpolateAt(1_000L).translateX, 0.001f)
        assertEquals(0f, removed.interpolateAt(-100L).translateX, 0f)
        assertEquals(30f, removed.interpolateAt(5_000L).translateX, 0f)

        // Removing every key returns the identity transform, never a broken clip.
        val empty = KeyframeCommand.Remove("k0").apply(KeyframeCommand.Remove("k2").apply(removed))
        assertTrue(empty.keyframes.isEmpty())
        assertEquals(AnimatedTransform.Identity, empty.interpolateAt(1_000L))
    }

    @Test
    fun `moving a keyframe keeps its values and the clip interpolates safely`() {
        val original = KeyframeTrack(
            listOf(
                key("a", 0L, x = 0f),
                key("b", 1_000L, KeyframeCurve.EASE_IN, x = 100f),
                key("c", 2_000L, x = 200f)
            )
        )
        val moved = KeyframeCommand.Move("b", 1_500L).apply(original)
        assertEquals(listOf(0L, 1_500L, 2_000L), moved.keyframes.map { it.timeMs })
        assertEquals(100f, moved.interpolateAt(1_500L).translateX, 0f)
        // Values still hold outside the keyed range after the move.
        assertEquals(0f, moved.interpolateAt(0L).translateX, 0f)
        assertEquals(200f, moved.interpolateAt(9_000L).translateX, 0f)
        // Moving onto another keyframe is rejected, so no duplicate timestamps appear.
        assertEquals(original, KeyframeCommand.Move("b", 2_000L).apply(original))
    }

    @Test
    fun `keyframes persist in clip JSON with curves and controls`() {
        val clip = MediaClip(
            id = "clip",
            name = "Clip",
            uri = "file:///clip.mp4",
            durationMs = 5_000L,
            trimEndMs = 5_000L,
            keyframes = KeyframeTrack(
                listOf(
                    key("start", 0L, KeyframeCurve.LINEAR, x = 0f, scale = 1f, opacity = 1f),
                    key("mid", 1_000L, KeyframeCurve.EASE_IN_OUT, x = 100f, scale = 2f, rotation = 45f, opacity = 0.5f),
                    key("end", 2_000L, KeyframeCurve.BEZIER, x = 0f, scale = 1.25f).copy(
                        bezierCp1X = 0.2f,
                        bezierCp1Y = 0.9f,
                        bezierCp2X = 0.8f,
                        bezierCp2Y = 1.1f
                    )
                )
            )
        )
        val encoded = json.encodeToString(clip)
        val restored = json.decodeFromString<MediaClip>(encoded)
        assertEquals(clip.keyframes, restored.keyframes)
        assertEquals(100f, restored.keyframes.interpolateAt(1_000L).translateX, 0f)
    }

    @Test
    fun `old project JSON without keyframes still loads with an empty track`() {
        val clip = MediaClip(
            id = "old",
            name = "Old clip",
            uri = "file:///old.mp4",
            durationMs = 5_000L,
            trimEndMs = 5_000L
        )
        val root = json.parseToJsonElement(json.encodeToString(clip)).jsonObject
        // Simulate an older saved project: the keyframes field is absent.
        val legacyJson = JsonObject(root - "keyframes").toString()
        val legacy = json.decodeFromString<MediaClip>(legacyJson)
        assertTrue(legacy.keyframes.keyframes.isEmpty())
        assertEquals(AnimatedTransform.Identity, legacy.keyframes.interpolateAt(1_000L))

        // A minimal track JSON with no keyframes list also decodes to an empty track.
        assertTrue(json.decodeFromString<KeyframeTrack>("{}").keyframes.isEmpty())
    }
}
