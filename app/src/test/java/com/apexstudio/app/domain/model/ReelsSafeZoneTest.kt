package com.apexstudio.app.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pure-JVM tests for 9:16 platform safe-zone overlap logic. */
class ReelsSafeZoneTest {
    private fun overlay(text: String, x: Float, y: Float, align: String = "CENTER"): TextOverlay =
        TextOverlay(id = "t1", text = text, x = x, y = y, textAlign = align)

    @Test
    fun `centred short caption is clear of all zones`() {
        val bounds = ReelsSafeZone.estimateTextOverlayBounds(overlay("Hello", 0.5f, 0.5f))
        assertTrue(ReelsSafeZone.violatedKinds(bounds, ReelsSafeZonePlatform.REELS).isEmpty())
        assertTrue(ReelsSafeZone.violatedKinds(bounds, ReelsSafeZonePlatform.TIKTOK).isEmpty())
        assertTrue(ReelsSafeZone.violatedKinds(bounds, ReelsSafeZonePlatform.YOUTUBE_SHORTS).isEmpty())
    }

    @Test
    fun `caption near the bottom sits under the caption area on every platform`() {
        val bounds = ReelsSafeZone.estimateTextOverlayBounds(overlay("Follow for more", 0.5f, 0.93f))
        ReelsSafeZonePlatform.entries.forEach { platform ->
            assertTrue(
                "$platform should flag the bottom zone",
                SafeZoneKind.BOTTOM_CAPTION in ReelsSafeZone.violatedKinds(bounds, platform)
            )
        }
    }

    @Test
    fun `caption in the right column sits under the action buttons`() {
        val bounds = ReelsSafeZone.estimateTextOverlayBounds(overlay("Like share", 0.93f, 0.65f))
        assertTrue(SafeZoneKind.RIGHT_ACTIONS in ReelsSafeZone.violatedKinds(bounds, ReelsSafeZonePlatform.REELS))
        assertTrue(SafeZoneKind.RIGHT_ACTIONS in ReelsSafeZone.violatedKinds(bounds, ReelsSafeZonePlatform.TIKTOK))
        assertTrue(SafeZoneKind.RIGHT_ACTIONS in ReelsSafeZone.violatedKinds(bounds, ReelsSafeZonePlatform.YOUTUBE_SHORTS))
    }

    @Test
    fun `top text sits under the top bar`() {
        val bounds = ReelsSafeZone.estimateTextOverlayBounds(overlay("Title", 0.5f, 0.04f))
        assertTrue(SafeZoneKind.TOP_BAR in ReelsSafeZone.violatedKinds(bounds, ReelsSafeZonePlatform.REELS))
    }

    @Test
    fun `platform specs differ`() {
        val tiktokBottom = ReelsSafeZone.regions(ReelsSafeZonePlatform.TIKTOK)
            .first { it.kind == SafeZoneKind.BOTTOM_CAPTION }.bounds
        val reelsBottom = ReelsSafeZone.regions(ReelsSafeZonePlatform.REELS)
            .first { it.kind == SafeZoneKind.BOTTOM_CAPTION }.bounds
        assertTrue(tiktokBottom.top < reelsBottom.top || tiktokBottom.top != reelsBottom.top)
        assertEquals(3, ReelsSafeZone.regions(ReelsSafeZonePlatform.YOUTUBE_SHORTS).size)
    }

    @Test
    fun `text alignment affects estimated bounds`() {
        val center = ReelsSafeZone.estimateTextOverlayBounds(overlay("Hello world", 0.8f, 0.5f))
        val left = ReelsSafeZone.estimateTextOverlayBounds(overlay("Hello world", 0.8f, 0.5f, "LEFT"))
        assertTrue(left.left >= center.left)
        assertTrue(left.right > center.right || left.right == 1f)
    }

    @Test
    fun `clearOfZones moves a bottom caption above the zone and resolves the violation`() {
        val original = overlay("Follow for more", 0.5f, 0.93f)
        val moved = ReelsSafeZone.clearOfZones(original, ReelsSafeZonePlatform.REELS)
        assertNotNull(moved)
        val bounds = ReelsSafeZone.estimateTextOverlayBounds(moved!!)
        assertTrue(ReelsSafeZone.violatedKinds(bounds, ReelsSafeZonePlatform.REELS).isEmpty())
        assertTrue(moved.y < original.y)
    }

    @Test
    fun `clearOfZones moves a right-column caption left of the action buttons`() {
        val original = overlay("Like share", 0.93f, 0.65f)
        val moved = ReelsSafeZone.clearOfZones(original, ReelsSafeZonePlatform.TIKTOK)
        assertNotNull(moved)
        val bounds = ReelsSafeZone.estimateTextOverlayBounds(moved!!)
        assertTrue(ReelsSafeZone.violatedKinds(bounds, ReelsSafeZonePlatform.TIKTOK).isEmpty())
        assertTrue(moved.x < original.x)
    }

    @Test
    fun `clearOfZones returns null when the overlay is already clear`() {
        assertNull(ReelsSafeZone.clearOfZones(overlay("Hello", 0.5f, 0.5f), ReelsSafeZonePlatform.REELS))
    }

    @Test
    fun `violations list only overlays that overlap a zone`() {
        val safeTitle = overlay("Hi", 0.5f, 0.5f)
        assertTrue(
            ReelsSafeZone.violatedKinds(
                ReelsSafeZone.estimateTextOverlayBounds(safeTitle),
                ReelsSafeZonePlatform.REELS
            ).isEmpty()
        )
        val clip = MediaClip(
            id = "c1",
            name = "clip",
            uri = "file:///clip.mp4",
            durationMs = 5000L,
            trimEndMs = 5000L,
            textOverlays = listOf(
                safeTitle,
                overlay("Bottom caption", 0.5f, 0.95f).copy(id = "t2")
            )
        )
        val violations = ReelsSafeZone.violations(listOf(clip), ReelsSafeZonePlatform.REELS)
        assertEquals(1, violations.size)
        assertEquals("t2", violations.first().overlayId)
        assertFalse(violations.first().kinds.isEmpty())
    }
}
