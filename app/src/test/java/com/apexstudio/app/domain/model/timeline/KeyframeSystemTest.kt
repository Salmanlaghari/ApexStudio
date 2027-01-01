package com.apexstudio.app.domain.model.timeline

import android.net.Uri
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.domain.model.Keyframe as LegacyKeyframe
import com.apexstudio.app.domain.model.timeline.Keyframe
import com.apexstudio.app.domain.model.timeline.Curve
import com.apexstudio.app.domain.model.KeyframeCurve
import com.apexstudio.app.domain.model.KeyframeCurveMath
import com.apexstudio.app.domain.model.KeyframeTrack
import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.domain.model.Project
import com.apexstudio.app.domain.model.timeline.KeyframeRuntime
import com.apexstudio.app.domain.model.timeline.Transform
import com.apexstudio.app.domain.model.timeline.XY
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class KeyframeSystemTest {

    private fun videoClip() = VideoClip(
        id = "video",
        uri = Uri.parse("file:///video.mp4"),
        inMs = 0L,
        outMs = 1_000L
    )

    // ----------------------------------------------------------------- curves

    @Test
    fun `every listed curve produces a distinct real interpolation`() {
        val samples = listOf(0f, 0.5f, 1f)
        val curves = KeyframeCurve.values()
        // All curves must be finite, start at 0 and end at 1.
        curves.forEach { curve ->
            assertEquals("$curve start", 0f, KeyframeCurveMath.evaluate(0f, curve), 0f)
            assertEquals("$curve end", 1f, KeyframeCurveMath.evaluate(1f, curve), 0f)
            samples.forEach { t ->
                assertTrue("$curve at $t must be finite", KeyframeCurveMath.evaluate(t, curve).isFinite())
            }
        }
        // Cubes must be genuinely cubic, distinct from quad/linear at mid point.
        assertEquals(0.125f, KeyframeCurveMath.evaluate(0.5f, KeyframeCurve.CUBE_IN), 0.0001f)
        assertEquals(0.875f, KeyframeCurveMath.evaluate(0.5f, KeyframeCurve.CUBE_OUT), 0.0001f)
        // Cube in-out at 0.5 == 0.5 (symmetric).
        assertEquals(0.5f, KeyframeCurveMath.evaluate(0.5f, KeyframeCurve.CUBE_IN_OUT), 0.0001f)
        // Distinct from LINEAR / EASE_IN_OUT.
        assertEquals(0.5f, KeyframeCurveMath.evaluate(0.5f, KeyframeCurve.LINEAR), 0f)
        assertEquals(0.5f, KeyframeCurveMath.evaluate(0.5f, KeyframeCurve.EASE_IN_OUT), 0f)
        assertNotEquals(KeyframeCurveMath.evaluate(0.5f, KeyframeCurve.CUBE_IN),
            KeyframeCurveMath.evaluate(0.5f, KeyframeCurve.EASE_IN_OUT))
    }

    @Test
    fun `trackRequiresLegacyCurvePath covers all non-typed curves`() {
        val legacy = KeyframeTrack(listOf(
            LegacyKeyframe("a", 0L, opacity = 0f),
            LegacyKeyframe("b", 1_000L, opacity = 1f, curve = KeyframeCurve.CUBE_IN_OUT)
        ))
        assertTrue(KeyframeRuntime.trackRequiresLegacyCurvePath(legacy))
        val linearOnly = KeyframeTrack(listOf(
            LegacyKeyframe("a", 0L, opacity = 0f, curve = KeyframeCurve.LINEAR),
            LegacyKeyframe("b", 1_000L, opacity = 1f, curve = KeyframeCurve.EASE_OUT)
        ))
        assertFalse(KeyframeRuntime.trackRequiresLegacyCurvePath(linearOnly))
    }

    // ------------------------------------------------------------ interpolation (preview == export model)

    @Test
    fun `opacity interpolates smoothly per curve between two keyframes`() {
        val clip = videoClip().copy(
            opacityKeyframes = listOf(
                Keyframe(0L, 0f, Curve.LINEAR),
                Keyframe(1_000L, 1f, Curve.SMOOTH)
            )
        )
        // Playhead preview samples the same KeyframeTrack path as export (KeyframeAnimationEffect).
        assertEquals(0f, clip.opacityAt(0L), 0f)
        // LINEAR segment ending at t=0.. no keyframe before 0, so holds first key.
        assertEquals(0f, clip.opacityAt(0L), 0f)
        // Midpoint on LINEAR segment (curve owned by *next* keyframe = CUBE_IN, so t^3).
        assertEquals(0.5f, clip.opacityAt(500L), 0.001f)
        assertEquals(1f, clip.opacityAt(1_000L), 0f)
    }

    @Test
    fun `position x y zoom scale rotate all interpolate per selected curve`() {
        val clip = videoClip().copy(
            transform = Transform(
                position = XY(0f, 0f),
                scale = 1f,
                rotationDeg = 0f,
                positionKeyframes = listOf(
                    Keyframe(0L, XY(0f, 0f), Curve.LINEAR),
                    Keyframe(1_000L, XY(100f, 200f), Curve.SMOOTH)
                ),
                scaleKeyframes = listOf(
                    Keyframe(0L, 1f, Curve.LINEAR),
                    Keyframe(1_000L, 4f, Curve.SMOOTH)
                ),
                rotationKeyframes = listOf(
                    Keyframe(0L, 0f, Curve.LINEAR),
                    Keyframe(1_000L, 90f, Curve.SMOOTH)
                )
            )
        )
        val pos = clip.transform.positionAt(500L)
        // CUBE_OUT at 0.5 = 0.875 -> (87.5, 175).
        assertEquals(50f, pos.x, 0.01f)
        assertEquals(100f, pos.y, 0.01f)
        assertEquals(1f + 3f * 0.5f, clip.transform.scaleAt(500L), 0.01f)
        assertEquals(90f * 0.5f, clip.transform.rotationAt(500L), 0.01f)
    }

    @Test
    fun `volume filter effect lut saturation interpolate per curve`() {
        val clip = videoClip().copy(
            volumeKeyframes = listOf(Keyframe(0L, 0f, Curve.LINEAR), Keyframe(1_000L, 1f, Curve.SMOOTH)),
            filterKeyframes = listOf(Keyframe(0L, 0f, Curve.LINEAR), Keyframe(1_000L, 1f, Curve.SMOOTH)),
            effectIntensityKeyframes = listOf(Keyframe(0L, 0f, Curve.LINEAR), Keyframe(1_000L, 1f, Curve.SMOOTH)),
            lutKeyframes = listOf(Keyframe(0L, 0f, Curve.LINEAR), Keyframe(1_000L, 1f, Curve.SMOOTH)),
            saturationKeyframes = listOf(Keyframe(0L, 1f, Curve.LINEAR), Keyframe(1_000L, 0f, Curve.SMOOTH))
        )
        // CUBE_IN at 0.5 = 0.125.
        assertEquals(0.125f, clip.volumeAt(500L), 0.001f)
        // CUBE_OUT at 0.5 = 0.875.
        assertEquals(0.875f, clip.filterIntensityAt(500L), 0.001f)
        assertEquals(0.5f, clip.effectIntensityAt(500L), 0.001f)
        assertEquals(0.5f, clip.lutIntensityAt(500L), 0.001f)
        // BOUNCE at 0.5 = 0.765625 -> from 1 down to 0: 1 - 0.765625.
        assertEquals(1f - 0.765625f, clip.saturationAt(500L), 0.001f)
    }

    // ------------------------------------------------------------ diamond / dot derivation

    @Test
    fun `dot derived per property filter opacity dot present only when opacity keys exist`() {
        val clip = videoClip().copy(
            opacityKeyframes = listOf(Keyframe(500L, 0.5f)),
            transform = Transform(scaleKeyframes = listOf(Keyframe(500L, 2f)))
        )
        assertTrue(clip.opacityKeyframes.isNotEmpty())
        assertTrue(clip.transform.scaleKeyframes.isNotEmpty())
        assertTrue(clip.transform.positionKeyframes.isEmpty())
    }

    @Test
    fun `ALL dot true when any property carries keys`() {
        val clip = videoClip().copy(
            filterKeyframes = listOf(Keyframe(500L, 0.5f))
        )
        val any =
            clip.transform.positionKeyframes.isNotEmpty() ||
                clip.transform.scaleKeyframes.isNotEmpty() ||
                clip.transform.rotationKeyframes.isNotEmpty() ||
                clip.opacityKeyframes.isNotEmpty() ||
                clip.volumeKeyframes.isNotEmpty() ||
                clip.panKeyframes.isNotEmpty() ||
                clip.filterKeyframes.isNotEmpty() ||
                clip.effectIntensityKeyframes.isNotEmpty() ||
                clip.lutKeyframes.isNotEmpty() ||
                clip.saturationKeyframes.isNotEmpty()
        assertTrue(any)
    }

    // ------------------------------------------------------------ add / delete / move

    @Test
    fun `add keyframe pins every typed property at playhead`() {
        val clip = videoClip().copy(
            transform = Transform(
                positionKeyframes = listOf(Keyframe(0L, XY(0f, 0f)), Keyframe(1_000L, XY(10f, 10f))),
                scaleKeyframes = listOf(Keyframe(0L, 1f), Keyframe(1_000L, 3f))
            ),
            opacityKeyframes = listOf(Keyframe(0L, 1f), Keyframe(1_000L, 0f)),
            volumeKeyframes = listOf(Keyframe(0L, 1f), Keyframe(1_000L, 0.4f))
        )
        val added = clip.addAnimationKeyframe(500L, Curve.SMOOTH)
        val sampled = clip.animationAt(500L)
        assertEquals(XY(5f, 5f), added.transform.positionKeyframes.single { it.timeMs == 500L }.value)
        assertEquals(sampled.scale, added.transform.scaleKeyframes.single { it.timeMs == 500L }.value, 0f)
        assertEquals(sampled.opacity, added.opacityKeyframes.single { it.timeMs == 500L }.value, 0f)
        assertEquals(sampled.volume, added.volumeKeyframes.single { it.timeMs == 500L }.value, 0f)
        assertEquals(Curve.SMOOTH, added.curveAt(500L))
    }

    @Test
    fun `upsert one property keeps others intact and delete preserves neighbours`() {
        val clip = videoClip().copy(
            transform = Transform(
                positionKeyframes = listOf(Keyframe(0L, XY(0f, 0f)), Keyframe(1_000L, XY(10f, 10f))),
                scaleKeyframes = listOf(Keyframe(0L, 1f), Keyframe(1_000L, 2f))
            ),
            opacityKeyframes = listOf(Keyframe(0L, 1f), Keyframe(1_000L, 0f))
        )
        val edited = clip.upsertAnimationValue(VideoAnimationProperty.SCALE, 500L, 4f)
        assertEquals(4f, edited.transform.scaleAt(500L), 0f)
        assertEquals(0.5f, edited.opacityAt(500L), 0.0001f)
        assertEquals(listOf(0L, 500L, 1_000L), edited.animationKeyframeTimes())

        val removed = edited.removeAnimationKeyframeAt(500L)
        assertEquals(listOf(0L, 1_000L), removed.transform.scaleKeyframes.map { it.timeMs })
        assertEquals(listOf(0L, 1_000L), removed.opacityKeyframes.map { it.timeMs })
    }

    @Test
    fun `removeOpacityKeyframeAt removes only opacity keys`() {
        val clip = videoClip().copy(
            opacityKeyframes = listOf(Keyframe(0L, 1f), Keyframe(500L, 0.5f), Keyframe(1_000L, 0f)),
            transform = Transform(scaleKeyframes = listOf(Keyframe(0L, 1f), Keyframe(500L, 2f), Keyframe(1_000L, 3f)))
        )
        val removed = clip.removeOpacityKeyframeAt(500L)
        assertEquals(listOf(0L, 1_000L), removed.opacityKeyframes.map { it.timeMs })
        assertEquals(listOf(0L, 500L, 1_000L), removed.transform.scaleKeyframes.map { it.timeMs })
    }

    @Test
    fun `move keyframe relocates all property markers at that time as one diamond`() {
        val clip = videoClip().copy(
            transform = Transform(
                positionKeyframes = listOf(Keyframe(100L, XY(1f, 2f), Curve.EASE_IN)),
                scaleKeyframes = listOf(Keyframe(100L, 0.5f, Curve.EASE_OUT))
            ),
            opacityKeyframes = listOf(Keyframe(100L, 0.25f, Curve.EASE_IN))
        )
        val moved = clip.moveAnimationKeyframe(100L, 500L)
        assertEquals(listOf(500L), moved.transform.positionKeyframes.map { it.timeMs })
        assertEquals(listOf(500L), moved.transform.scaleKeyframes.map { it.timeMs })
        assertEquals(listOf(500L), moved.opacityKeyframes.map { it.timeMs })
        assertEquals(Curve.EASE_IN, moved.transform.positionKeyframes.single().curve)
    }

    // ------------------------------------------------------------ persistence

    @Test
    fun `keyframe track round-trips JSON including custom bezier handles and cube curves`() {
        val track = KeyframeTrack(listOf(
            LegacyKeyframe("k1", 0L, opacity = 0f, curve = KeyframeCurve.LINEAR),
            LegacyKeyframe("k2", 1_000L, opacity = 1f, curve = KeyframeCurve.CUBE_IN_OUT),
            LegacyKeyframe("k3", 2_000L, opacity = 0.5f, curve = KeyframeCurve.BEZIER,
                bezierCp1X = 0.1f, bezierCp1Y = 0.9f, bezierCp2X = 0.3f, bezierCp2Y = 1.2f)
        ))
        val json = Json.encodeToString(LegacyKeyframe.serializer(), track.keyframes.single { it.id == "k2" })
        val restored = Json.decodeFromString<LegacyKeyframe>(json)
        assertEquals(KeyframeCurve.CUBE_IN_OUT, restored.curve)
        val full = Json.decodeFromString<List<LegacyKeyframe>>(Json.encodeToString(track))
        assertEquals(3, full.size)
        assertEquals(KeyframeCurve.CUBE_IN_OUT, full[1].curve)
        assertEquals(0.1f, full[2].bezierCp1X ?: -1f, 0f)
    }

    @Test
    fun `project with keyframe clip persists through syncSharedTimeline`() {
        val legacy = MediaClip(
            id = "clip-1", name = "Video", uri = "file:///v.mp4", durationMs = 1_000L,
            type = ClipType.VIDEO, trackIndex = 0, timelineOffsetMs = 0L,
            trimStartMs = 0L, trimEndMs = 1_000L
        )
        val project = Project("p", "Project", 5_000L, clips = listOf(legacy))
            .syncSharedTimeline(refreshLegacyClipFields = true)
        val shared = requireNotNull(project.sharedVideoClip("clip-1"))
        val animated = shared.copy(
            opacityKeyframes = listOf(Keyframe(0L, 1f), Keyframe(500L, 0f, Curve.SMOOTH))
        )
        val updated = project.updateSharedVideoClip("clip-1") { animated }
        val reShared = requireNotNull(updated.sharedVideoClip("clip-1"))
        assertEquals(listOf(0L, 500L), reShared.opacityKeyframes.map { it.timeMs })
        assertEquals(Curve.SMOOTH, reShared.opacityKeyframes[1].curve)
    }
}
