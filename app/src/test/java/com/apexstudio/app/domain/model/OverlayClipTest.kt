package com.apexstudio.app.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Bug 3 tests for [OverlayClip] — the overlay's edit surface (layout,
 * trim, own track).
 *
 * The load-bearing property here is losslessness: an overlay carries
 * many more settings than layout (mask, blend, facility-free keyframes,
 * photo edits), so every write through this model must touch only the
 * fields it claims. A silent overwrite in `writeTo` would eat a user's
 * mask without ever mentioning it.
 */
class OverlayClipTest {

    private fun overlay(clipId: String = "ov1") = MediaClip(
        id = clipId,
        name = "pip.mp4",
        uri = "content://media/pip",
        durationMs = 30_000L,
        trimStartMs = 2_000L,
        trimEndMs = 10_000L,
        type = ClipType.OVERLAY,
        trackIndex = 3,
        pipX = 0.4f,
        pipY = 0.6f,
        pipScale = 0.35f,
        pipRotationDeg = 12f,
        pipOpacity = 0.8f,
        mask = VideoMask(shape = MaskShape.HEART, feather = 0.4f),
        overlayBlend = OverlayBlend.SCREEN,
        textOverlays = listOf(
            TextOverlay(id = "t1", text = "", startMs = 0L, endMs = 0L)
        )
    )

    @Test
    fun `from mirrors every editable field`() {
        val view = OverlayClip.from(overlay())
        assertEquals("ov1", view.id)
        assertEquals(30_000L, view.sourceDurationMs)
        assertEquals(2_000L, view.startMs)
        assertEquals(10_000L, view.endMs)
        assertEquals(0.4f, view.x, 0.0001f)
        assertEquals(0.6f, view.y, 0.0001f)
        assertEquals(0.35f, view.scale, 0.0001f)
        assertEquals(12f, view.rotationDeg, 0.0001f)
        assertEquals(0.8f, view.opacity, 0.0001f)
        assertEquals(3, view.layer)
    }

    @Test
    fun `from clamps values from older projects instead of failing to load`() {
        val jagged = overlay().copy(
            trimStartMs = -5_000L,   // below source zero
            trimEndMs = 999_999L,    // past the end of the media
            pipScale = 15.0f,        // past 1000% max zoom
            pipX = -20f,
            pipOpacity = 4f
        )
        val view = OverlayClip.from(jagged)
        assertEquals(0L, view.startMs)
        assertEquals(30_000L, view.endMs)
        assertEquals(OverlayClip.MAX_SCALE, view.scale, 0.0001f)
        assertEquals(-4.0f, view.x, 0.0001f)
        assertEquals(1f, view.opacity, 0.0001f)
        assertTrue("window must never invert", view.endMs > view.startMs)

        // Unzoomed overlay (<= 100%) keeps centre inside 0..1.
        val unzoomed = OverlayClip.from(overlay().copy(pipScale = 0.5f, pipX = -2f))
        assertEquals(0f, unzoomed.x, 0.0001f)
        // 350% zoom is preserved within the 1000% cap.
        val zoomed = OverlayClip.from(overlay().copy(pipScale = 3.5f, pipX = -1.0f))
        assertEquals(3.5f, zoomed.scale, 0.0001f)
        assertEquals(-1.0f, zoomed.x, 0.0001f)
    }

    @Test
    fun `non-finite transform values are repaired before editing and writing`() {
        val malformed = overlay().copy(
            pipX = Float.NaN,
            pipY = Float.POSITIVE_INFINITY,
            pipScale = Float.NaN,
            pipRotationDeg = Float.NEGATIVE_INFINITY,
            pipOpacity = Float.NaN
        )

        val repaired = OverlayClip.from(malformed)
        assertEquals(0.85f, repaired.x, 0.0001f)
        assertEquals(0.85f, repaired.y, 0.0001f)
        assertEquals(0.25f, repaired.scale, 0.0001f)
        assertEquals(0f, repaired.rotationDeg, 0.0001f)
        assertEquals(1f, repaired.opacity, 0.0001f)

        val written = repaired.copy(x = Float.NaN, scale = Float.POSITIVE_INFINITY).writeTo(overlay())
        assertEquals(0.4f, written.pipX, 0.0001f)
        assertEquals(0.35f, written.pipScale, 0.0001f)
    }

    @Test
    fun `writeTo touches only the fields OverlayClip owns`() {
        val clip = overlay()
        val edited = OverlayClip.from(clip).copy(x = 0.9f, startMs = 5_000L)
        val written = edited.writeTo(clip)

        // Owned fields moved:
        assertEquals(0.9f, written.pipX, 0.0001f)
        assertEquals(5_000L, written.trimStartMs)

        // Everything else must be byte-identical:
        assertEquals(clip.mask, written.mask)
        assertEquals(clip.overlayBlend, written.overlayBlend)
        assertEquals(clip.keyframes, written.keyframes)
        assertEquals(clip.photoEdit, written.photoEdit)
        assertEquals(clip.textOverlays, written.textOverlays)
        assertEquals(clip.volume, written.volume, 0.0001f)
        assertEquals(clip.id, written.id)
        assertEquals(clip.name, written.name)
        assertEquals(clip.uri, written.uri)
        assertEquals(clip.durationMs, written.durationMs)
        assertEquals(3, written.trackIndex)
    }

    @Test
    fun `writeTo refuses to write onto a different clip`() {
        val other = overlay("other")
        try {
            OverlayClip.from(overlay()).copy(x = 0.1f).writeTo(other)
            throw AssertionError("expected a mismatched target to be rejected")
        } catch (expected: IllegalArgumentException) {
            assertTrue(expected.message!!.contains("ov1"))
        }
    }

    @Test
    fun `start handle can never empty the overlay`() {
        val view = OverlayClip.from(overlay())
        val tooFar = view.withStart(25_000L)
        assertTrue("start must stay strictly below end", tooFar.startMs < tooFar.endMs)
        assertEquals(view.endMs - 1L, tooFar.startMs)
        assertEquals(view.endMs, tooFar.endMs)
        val negative = view.withStart(-9_999L)
        assertEquals(0L, negative.startMs)
        assertTrue(negative.startMs < negative.endMs)
    }

    @Test
    fun `end handle stops at the source and one millisecond after start`() {
        val view = OverlayClip.from(overlay())
        val pastEnd = view.withEnd(90_000_000L)
        assertEquals(30_000L, pastEnd.endMs)
        val tooSoon = view.withEnd(0L)
        assertEquals(view.startMs + 1L, tooSoon.endMs)
        assertTrue(tooSoon.endMs > tooSoon.startMs)
        assertEquals(view.startMs, tooSoon.startMs)
    }

    @Test
    fun `trimmed survives a reversed drag and stays inside the source`() {
        val view = OverlayClip.from(overlay())
        val reversed = view.trimmed(15_000L, 4_000L)
        assertEquals("crossed range endpoints must be sorted", 4_000L, reversed.startMs)
        assertEquals(15_000L, reversed.endMs)
        assertEquals(11_000L, reversed.durationMs)
        val outside = view.trimmed(-100L, 40_000L)
        assertEquals(0L, outside.startMs)
        assertEquals(30_000L, outside.endMs)
        assertEquals(30_000L, outside.durationMs)
    }

    @Test
    fun `moving either trim handle past the other keeps the opposite endpoint fixed`() {
        val view = OverlayClip.from(overlay())

        val movedStartPastEnd = view.withStart(15_000L)
        assertEquals(9_999L, movedStartPastEnd.startMs)
        assertEquals(view.endMs, movedStartPastEnd.endMs)

        val movedEndBeforeStart = view.withEnd(1_000L)
        assertEquals(view.startMs, movedEndBeforeStart.startMs)
        assertEquals(2_001L, movedEndBeforeStart.endMs)
    }

    @Test
    fun `trim handles at source end never create an out of source frame`() {
        val view = OverlayClip.from(overlay())
        val atEnd = view.trimmed(30_000L, 30_000L)
        assertEquals(29_999L, atEnd.startMs)
        assertEquals(30_000L, atEnd.endMs)
        assertEquals(1L, atEnd.durationMs)

        val emptySource = view.copy(sourceDurationMs = 0L).trimmed(0L, 0L)
        assertEquals(0L, emptySource.startMs)
        assertEquals(0L, emptySource.endMs)
        assertEquals(0L, emptySource.durationMs)
        assertEquals(emptySource, emptySource.withEnd(10_000L))
    }

    @Test
    fun `duration tracks the trimmed window`() {
        val view = OverlayClip.from(overlay())
        assertEquals(8_000L, view.durationMs)
        assertEquals(0L, view.copy(startMs = 5_000L, endMs = 5_000L).durationMs)
    }

    @Test
    fun `lane rules keep overlays off the main track`() {
        val own = OverlayClip.from(overlay())
        assertTrue(own.isOnOwnTrack)
        val mainLane = own.copy(layer = 0)
        assertFalse("lane 0 is the video lane, overlays need their own", mainLane.isOnOwnTrack)
        val valid = own.copy(layer = 9)
        assertTrue(valid.isOnOwnTrack)
    }

    @Test
    fun `end handle extends overlay to full source duration but not beyond`() {
        val view = OverlayClip.from(overlay()) // source 30s, window 2s..10s
        val full = view.withEnd(view.sourceDurationMs)
        assertEquals(view.sourceDurationMs, full.endMs)
        assertEquals(view.startMs, full.startMs)
        // Extending past the source is clamped to the source end.
        val beyond = view.withEnd(view.sourceDurationMs + 1_000_000L)
        assertEquals(view.sourceDurationMs, beyond.endMs)
        // Minimum duration is 1 ms: end cannot go to/before start.
        val min = view.withEnd(view.startMs)
        assertEquals(view.startMs + 1L, min.endMs)
        assertTrue(min.endMs > min.startMs)
    }

    @Test
    fun `trimmed extends to full duration and never beyond or below minimum`() {
        val view = OverlayClip.from(overlay())
        // Full-span request clamps exactly to the source (full duration).
        val full = view.trimmed(0L, view.sourceDurationMs)
        assertEquals(0L, full.startMs)
        assertEquals(view.sourceDurationMs, full.endMs)
        assertEquals(view.sourceDurationMs, full.durationMs)
        // Requested end beyond source clamps to source end.
        val beyond = view.trimmed(0L, Long.MAX_VALUE)
        assertEquals(view.sourceDurationMs, beyond.endMs)
        // Zero-length request collapses to the minimum 1 ms span.
        val min = view.trimmed(5_000L, 5_000L)
        assertEquals(5_000L, min.startMs)
        assertEquals(5_001L, min.endMs)
        assertEquals(1L, min.durationMs)
    }

    @Test
    fun `preferredLayer prefers a free lane`() {
        assertEquals(1, OverlayClip.preferredLayer(emptyList()))
        assertEquals(2, OverlayClip.preferredLayer(listOf(1)))
        // Lane 3 is the first free lane; expecting 4 skipped an available lane.
        assertEquals(3, OverlayClip.preferredLayer(listOf(1, 2, 5)))
        // All taken: fall back to the first legal lane rather than 0.
        val all = (1..9).toList()
        assertEquals(1, OverlayClip.preferredLayer(all))
    }

    @Test
    fun `identical overlay has zero drift`() {
        val a = OverlayClip.from(overlay())
        assertEquals(0f, a.transformDrift(OverlayClip.from(overlay())), 0.0001f)
        assertTrue(a.sameGeometryAs(OverlayClip.from(overlay())))
    }

    @Test
    fun `round trip is stable`() {
        val clip = overlay()
        val once = OverlayClip.from(clip).writeTo(clip)
        val twice = OverlayClip.from(once).writeTo(once)
        assertEquals(once, twice)
        assertEquals(OverlayClip.from(clip), OverlayClip.from(twice))
    }
}
