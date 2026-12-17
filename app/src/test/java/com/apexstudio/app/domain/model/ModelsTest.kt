package com.apexstudio.app.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit tests for domain models.
 *
 * These are pure Kotlin data classes — no Android dependencies needed.
 */
class ModelsTest {

    @Test
    fun `MediaClip has sensible defaults`() {
        val clip = MediaClip(
            id = "clip1",
            name = "Test Clip",
            uri = "file:///test.mp4",
            durationMs = 10000L,
            trimEndMs = 10000L
        )

        assertEquals("clip1", clip.id)
        assertEquals(0L, clip.trimStartMs)
        assertEquals(0, clip.trackIndex)
        assertEquals(ClipType.VIDEO, clip.type)
        assertEquals(0L, clip.timelineOffsetMs)
        assertEquals(1f, clip.speedMultiplier, 0.001f)
    }

    @Test
    fun `MediaClip trimmed duration is correct`() {
        val clip = MediaClip(
            id = "clip1",
            name = "Test",
            uri = "file:///test.mp4",
            durationMs = 10000L,
            trimStartMs = 2000L,
            trimEndMs = 8000L
        )

        val trimmedDuration = clip.trimEndMs - clip.trimStartMs
        assertEquals(6000L, trimmedDuration)
    }

    @Test
    fun `overlay activity end saturates instead of wrapping near Long maximum`() {
        val overlay = MediaClip(
            id = "late-overlay",
            name = "Late overlay",
            uri = "file:///overlay.mp4",
            durationMs = 10L,
            trimEndMs = 10L,
            type = ClipType.OVERLAY,
            timelineOffsetMs = Long.MAX_VALUE - 5L
        )

        assertTrue(overlay.isOverlayActiveAt(Long.MAX_VALUE - 5L))
        assertTrue(overlay.isOverlayActiveAt(Long.MAX_VALUE - 1L))
        assertFalse(overlay.isOverlayActiveAt(Long.MAX_VALUE))
    }

    @Test
    fun `ChromaKeySettings has sensible defaults`() {
        val settings = ChromaKeySettings()

        assertFalse(settings.enabled)
        assertEquals(0.40f, settings.similarity, 0.001f)
        assertEquals(0.15f, settings.smoothness, 0.001f)
        assertEquals(0.50f, settings.spillSuppression, 0.001f)
    }

    @Test
    fun `ChromaKeySettings copy works`() {
        val settings = ChromaKeySettings()
        val enabled = settings.copy(enabled = true)

        assertFalse(settings.enabled)
        assertTrue(enabled.enabled)
        // Other fields preserved
        assertEquals(settings.similarity, enabled.similarity, 0.001f)
    }

    @Test
    fun `MediaClip persists chroma settings independently per clip`() {
        val settings = ChromaKeySettings(enabled = true, keyColorArgb = 0xFF0000FF)
        val clip = MediaClip("keyed", "Keyed", "file:///keyed.mp4", 1_000L, trimEndMs = 1_000L,
            chromaKeySettings = settings)
        assertEquals(settings, clip.chromaKeySettings)
        assertEquals(null, MediaClip("plain", "Plain", "file:///plain.mp4", 1_000L, trimEndMs = 1_000L).chromaKeySettings)
    }

    @Test
    fun `ClipTransition defaults are valid`() {
        val transition = ClipTransition(
            fromClipId = "clip1",
            toClipId = "clip2"
        )

        assertEquals("clip1", transition.fromClipId)
        assertEquals("clip2", transition.toClipId)
        assertEquals("cross_dissolve", transition.type)
        assertEquals(500L, transition.durationMs)
        assertTrue("ID should be auto-generated", transition.id.isNotBlank())
    }

    // Prince, 17 Dec 2026: overlay lane clip invisible in preview/export.
    @Test
    fun `overlay layer identity covers VIDEO and IMAGE clips on V2 plus`() {
        fun clip(type: ClipType, track: Int) = MediaClip(
            id = "c", name = "c", uri = "file:///c.mp4", durationMs = 5_000L,
            trimEndMs = 5_000L, type = type, trackIndex = track
        )
        assertTrue(clip(ClipType.OVERLAY, 1).isOverlayLayerClip)
        assertTrue(clip(ClipType.VIDEO, 1).isOverlayLayerClip)
        assertTrue(clip(ClipType.IMAGE, 9).isOverlayLayerClip)
        assertFalse(clip(ClipType.VIDEO, 0).isOverlayLayerClip)
        assertFalse(clip(ClipType.IMAGE, 0).isOverlayLayerClip)
        assertFalse(clip(ClipType.AUDIO, 1).isOverlayLayerClip)
        assertFalse(clip(ClipType.VIDEO, 10).isOverlayLayerClip)
    }

    @Test
    fun `VIDEO clip on V2 is overlay-active inside its span`() {
        val clip = MediaClip(
            id = "ov", name = "102119.mp4", uri = "file:///102119.mp4",
            durationMs = 10_000L, trimStartMs = 0L, trimEndMs = 10_000L,
            type = ClipType.VIDEO, trackIndex = 1, timelineOffsetMs = 0L
        )
        assertTrue(clip.isOverlayActiveAt(1_510L))
        assertFalse(clip.isOverlayActiveAt(10_000L))
    }
}
