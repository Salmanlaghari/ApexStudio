package com.apexstudio.app.data.animation

import android.net.Uri
import com.apexstudio.app.domain.model.AnimatedTransform
import com.apexstudio.app.domain.model.ClipAnimationSettings
import com.apexstudio.app.domain.model.Keyframe
import com.apexstudio.app.domain.model.KeyframeCurve
import com.apexstudio.app.domain.model.KeyframeTrack
import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.domain.model.Project
import com.apexstudio.app.domain.model.timeline.VideoClip as SharedVideoClip
import com.apexstudio.app.domain.model.timeline.sharedVideoClip
import com.apexstudio.app.domain.model.timeline.syncSharedTimeline
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Wave 4C: fixed-preset clip animations are evaluated from the stored
 * [ClipAnimationSettings] at render time. These tests pin the window
 * behaviour, the composition math, preview/export branch parity and
 * the model plumbing (serialization + legacy -> shared propagation).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ClipAnimationCompositionTest {

    private fun sharedClip(
        inMs: Long = 1_000L,
        outMs: Long = 5_000L,
        settings: ClipAnimationSettings?
    ) = SharedVideoClip(
        uri = Uri.parse("file:///tmp/clip.mp4"),
        inMs = inMs,
        outMs = outMs,
        clipAnimation = settings
    )

    @Test
    fun `in preset is active only inside its head window`() {
        val clip = sharedClip(settings = ClipAnimationSettings(inPreset = "ZOOM_IN", durationMs = 1_000L))

        // First frame of the window: the preset's opening pose.
        val start = KeyframeAnimationEffect.sampleClipAnimation(clip, 1_000L)!!
        assertEquals(0.4f, start.scale, 0.001f)
        assertEquals(0.5f, start.opacity, 0.001f)

        // Mid-window: somewhere between the opening pose and identity.
        val mid = KeyframeAnimationEffect.sampleClipAnimation(clip, 1_500L)!!
        assertTrue(mid.scale > 0.4f && mid.scale < 1f)
        assertTrue(mid.opacity > 0.5f && mid.opacity < 1f)

        // Outside the window the preset contributes nothing (null),
        // never a clamped end pose frozen over the rest of the clip.
        assertNull(KeyframeAnimationEffect.sampleClipAnimation(clip, 999L))
        assertNull(KeyframeAnimationEffect.sampleClipAnimation(clip, 2_001L))
        assertNull(KeyframeAnimationEffect.sampleClipAnimation(clip, 4_000L))
    }

    @Test
    fun `out preset fades to zero at the clip end and is inactive before its window`() {
        val clip = sharedClip(settings = ClipAnimationSettings(outPreset = "FADE_IN", durationMs = 1_000L))

        assertNull(KeyframeAnimationEffect.sampleClipAnimation(clip, 3_999L))
        val mid = KeyframeAnimationEffect.sampleClipAnimation(clip, 4_500L)!!
        assertTrue(mid.opacity < 1f && mid.opacity > 0f)
        val end = KeyframeAnimationEffect.sampleClipAnimation(clip, 5_000L)!!
        assertEquals(0f, end.opacity, 0.001f)
    }

    @Test
    fun `combo pair animates head and tail but leaves the middle alone`() {
        val clip = sharedClip(
            inMs = 0L,
            outMs = 4_000L,
            settings = ClipAnimationSettings(comboPreset = ClipAnimationPresets.COMBO_ZOOM_FADE, durationMs = 1_000L)
        )

        val head = KeyframeAnimationEffect.sampleClipAnimation(clip, 0L)!!
        assertEquals(0f, head.opacity, 0.001f)
        assertNull(KeyframeAnimationEffect.sampleClipAnimation(clip, 2_000L))
        val tail = KeyframeAnimationEffect.sampleClipAnimation(clip, 4_000L)!!
        assertEquals(0f, tail.opacity, 0.001f)
    }

    @Test
    fun `combo loop tiles across the clip and ends on identity`() {
        val clip = sharedClip(
            inMs = 0L,
            outMs = 3_000L,
            settings = ClipAnimationSettings(comboPreset = ClipAnimationPresets.COMBO_PULSE_LOOP, durationMs = 1_000L)
        )

        // Middle of the first cycle: Pulse peaks at scale 1.18.
        val peak = KeyframeAnimationEffect.sampleClipAnimation(clip, 500L)!!
        assertEquals(1.18f, peak.scale, 0.001f)
        // Middle of the second cycle peaks identically (tiled).
        val peak2 = KeyframeAnimationEffect.sampleClipAnimation(clip, 1_500L)!!
        assertEquals(1.18f, peak2.scale, 0.001f)
        // The final frame is pinned to identity, not a frozen pose.
        val end = KeyframeAnimationEffect.sampleClipAnimation(clip, 3_000L)!!
        assertEquals(1f, end.scale, 0.001f)
        assertEquals(1f, end.opacity, 0.001f)
    }

    @Test
    fun `corrupt preset id renders nothing and never crashes`() {
        val clip = sharedClip(settings = ClipAnimationSettings(inPreset = "NOT_A_PRESET"))
        assertNull(KeyframeAnimationEffect.sampleClipAnimation(clip, 1_000L))
        assertTrue(
            ClipAnimationPresets.createSubTracks(
                ClipAnimationSettings(comboPreset = "bogus"), 0L, 4_000L
            ).isEmpty()
        )
    }

    @Test
    fun `normalized keeps only the highest priority slot`() {
        val all = ClipAnimationSettings(
            inPreset = "ZOOM_IN",
            outPreset = "ZOOM_OUT",
            comboPreset = ClipAnimationPresets.COMBO_ZOOM_FADE
        ).normalized()
        assertEquals("ZOOM_IN", all.inPreset)
        assertNull(all.outPreset)
        assertNull(all.comboPreset)

        val outCombo = ClipAnimationSettings(
            outPreset = "ZOOM_OUT",
            comboPreset = ClipAnimationPresets.COMBO_ZOOM_FADE
        ).normalized()
        assertEquals("ZOOM_OUT", outCombo.outPreset)
        assertNull(outCombo.comboPreset)

        val single = ClipAnimationSettings(comboPreset = ClipAnimationPresets.COMBO_ZOOM_FADE)
        assertEquals(single, single.normalized())
    }

    @Test
    fun `multiple stored slots materialise only the in preset`() {
        // Hand-edited/legacy JSON with several slots set: the render
        // path must honour the In slot alone (In > Out > Combo), which
        // is also the tab the preset panel opens on.
        val tracks = ClipAnimationPresets.createSubTracks(
            ClipAnimationSettings(
                inPreset = "ZOOM_IN",
                outPreset = "ZOOM_OUT",
                comboPreset = ClipAnimationPresets.COMBO_ZOOM_FADE,
                durationMs = 1_000L
            ),
            clipStartMs = 1_000L,
            clipEndMs = 5_000L
        )
        assertEquals(1, tracks.size)
        assertEquals(1_000L..2_000L, tracks.single().second)
    }

    @Test
    fun `composition adds offsets and multiplies factors around identity`() {
        val base = KeyframeAnimationSample(
            timeMs = 0L,
            transform = AnimatedTransform(
                translateX = 0.1f, translateY = 0.2f, scale = 2f,
                rotationDeg = 10f, opacity = 0.8f, volume = 0.5f
            ),
            saturation = 0.7f
        )
        val preset = AnimatedTransform(
            translateX = 0.3f, translateY = -0.1f, scale = 0.5f,
            rotationDeg = 5f, opacity = 0.5f, volume = 1f
        )
        val out = KeyframeAnimationEffect.composeClipAnimation(base, preset)
        assertEquals(0.4f, out.transform.translateX, 0.001f)
        assertEquals(0.1f, out.transform.translateY, 0.001f)
        assertEquals(1f, out.transform.scale, 0.001f)
        assertEquals(15f, out.transform.rotationDeg, 0.001f)
        assertEquals(0.4f, out.transform.opacity, 0.001f)
        assertEquals(0.5f, out.transform.volume, 0.001f)
        // Saturation is authoritative from the base sample.
        assertEquals(0.7f, out.saturation, 0.001f)
    }

    @Test
    fun `preset composition is identical on the shared and legacy sample branches`() {
        val clip = sharedClip(settings = ClipAnimationSettings(inPreset = "ZOOM_IN", durationMs = 1_000L))
        val identityKeys = listOf(
            Keyframe("a", 1_000L),
            Keyframe("b", 5_000L)
        )
        // Simple curves -> shared branch.
        val sharedBranch = KeyframeAnimationEffect.sampleForPlayback(
            KeyframeTrack(identityKeys), clip, 1_500_000L
        ) { it / 1_000L }
        // A legacy-only curve on the track -> legacy branch, same values.
        val legacyBranch = KeyframeAnimationEffect.sampleForPlayback(
            KeyframeTrack(identityKeys.map { it.copy(curve = KeyframeCurve.OVERSHOOT) }),
            clip, 1_500_000L
        ) { it / 1_000L }

        assertEquals(sharedBranch.transform.scale, legacyBranch.transform.scale, 0.001f)
        assertEquals(sharedBranch.transform.opacity, legacyBranch.transform.opacity, 0.001f)
        assertEquals(sharedBranch.transform.translateX, legacyBranch.transform.translateX, 0.001f)
        // And the preset really was applied on both (not silently dropped).
        assertTrue(sharedBranch.transform.scale < 1f)
    }

    @Test
    fun `settings round trip through media clip json and old json loads as null`() {
        val settings = ClipAnimationSettings(outPreset = "ZOOM_IN", durationMs = 1_500L, intensity = 1.2f)
        val clip = MediaClip(
            id = "c1", name = "clip", uri = "file:///v.mp4",
            durationMs = 4_000L, trimEndMs = 4_000L, clipAnimation = settings
        )
        val decoded = Json.decodeFromString<MediaClip>(Json.encodeToString(clip))
        assertEquals(settings, decoded.clipAnimation)

        val oldJson = """{"id":"c1","name":"clip","uri":"file:///v.mp4","durationMs":4000,"trimEndMs":4000}"""
        val legacy = Json.decodeFromString<MediaClip>(oldJson)
        assertNull(legacy.clipAnimation)
    }

    @Test
    fun `settings propagate from legacy clip to the shared timeline clip`() {
        val settings = ClipAnimationSettings(inPreset = "FADE_IN", durationMs = 800L)
        val legacy = MediaClip(
            id = "c1", name = "clip", uri = "file:///v.mp4",
            durationMs = 4_000L, trimEndMs = 4_000L, clipAnimation = settings
        )
        val project = Project("p", "p", 4_000L, clips = listOf(legacy)).syncSharedTimeline()
        assertEquals(settings, project.sharedVideoClip("c1")?.clipAnimation)

        // The updateClip write path syncs with refreshLegacyClipFields.
        val refreshed = Project("p", "p", 4_000L, clips = listOf(legacy))
            .syncSharedTimeline(refreshLegacyClipFields = true)
        assertEquals(settings, refreshed.sharedVideoClip("c1")?.clipAnimation)
        assertEquals(settings, refreshed.clips.first().clipAnimation)
    }
}
