package com.apexstudio.app.ui.screens.editor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.domain.model.MediaClip

class PipOverlayCanvasBoundsTest {
    @Test
    fun landscapeOverlayCenterIsInsetByHalfBox() {
        val bounds = overlayCenterBounds(1000f, 600f, 400f, 200f, 0f)
        assertEquals(0.2f, bounds.first.first, 0.001f)
        assertEquals(0.8f, bounds.first.second, 0.001f)
        assertEquals(1f / 6f, bounds.second.first, 0.001f)
        assertEquals(5f / 6f, bounds.second.second, 0.001f)
    }

    @Test
    fun rotatedOverlayUsesRotatedBoundingBox() {
        val bounds = overlayCenterBounds(1000f, 1000f, 400f, 200f, 45f)
        assertTrue(bounds.first.first > 0.20f)
        assertTrue(bounds.second.first > 0.20f)
        val clamped = clampOverlayCenter(0f, 1f, 1000f, 1000f, 400f, 200f, 45f)
        assertEquals(bounds.first.first, clamped.first, 0.001f)
        assertEquals(bounds.second.second, clamped.second, 0.001f)
    }

    @Test
    fun oversizedZoomedOverlayCenterCanPanWhileCoveringFrame() {
        // Prince, 21 Dec 2026: zoom in inside the frame, overflow
        // clipped. A box taller than the frame keeps a pan range
        // instead of collapsing to the middle.
        val bounds = overlayCenterBounds(400f, 800f, 360f, 900f, 0f)
        assertEquals(0.45f, bounds.first.first, 0.001f)
        assertEquals(0.55f, bounds.first.second, 0.001f)
        assertEquals(0.4375f, bounds.second.first, 0.001f)
        assertEquals(0.5625f, bounds.second.second, 0.001f)
        val clamped = clampOverlayCenter(0f, 1f, 400f, 800f, 360f, 900f, 0f)
        assertEquals(0.45f, clamped.first, 0.001f)
        assertEquals(0.5625f, clamped.second, 0.001f)
    }

    @Test
    fun overlayZoomScaleAllowsZoomPastFrameFitUpToExportMax() {
        assertEquals(0.05f, overlayZoomScale(0.01f), 0.001f)
        assertEquals(3.5f, overlayZoomScale(3.5f), 0.001f)
        assertEquals(10.0f, overlayZoomScale(15f), 0.001f)
        assertEquals(0.5f, overlayZoomScale(0.5f), 0.001f)
    }

    @Test
    fun zoomed1000PercentOverlayAllowsFullEdgePanAndStaysFrameBounded() {
        val bounds = overlayCenterBounds(1000f, 1000f, 10000f, 10000f, 0f)
        assertEquals(-4.5f, bounds.first.first, 0.001f)
        assertEquals(5.5f, bounds.first.second, 0.001f)
        val clamped = clampOverlayCenter(-10f, 10f, 1000f, 1000f, 10000f, 10000f, 0f)
        assertEquals(-4.5f, clamped.first, 0.001f)
        assertEquals(5.5f, clamped.second, 0.001f)
    }

    @Test
    fun portraitOverlayScaleFitsInsideLandscapeFrameHeight() {
        // Prince, 17 Dec 2026: portrait overlay taller than the landscape
        // video frame drew above/below the frame. Frame-fit scale must
        // keep the whole box height inside the frame.
        val clip = MediaClip(
            id = "portrait", name = "portrait", uri = "file:///x.mp4",
            durationMs = 10_000L, trimEndMs = 10_000L,
            type = ClipType.OVERLAY, trackIndex = 2,
            overlayAspect = 9f / 16f,
        )
        val fit = maxOverlayScaleAtCenter(clip, 1600f, 900f, 0.5f, 0.5f, 0f)
        val boxH = 1600f * fit / (9f / 16f)
        assertTrue("box height $boxH must fit frame height 900", boxH <= 900.1f)
        assertEquals(0.316f, fit, 0.01f)
        // Rotated 90 degrees the same overlay may use the frame width.
        val fitRotated = maxOverlayScaleAtCenter(clip, 1600f, 900f, 0.5f, 0.5f, 90f)
        assertTrue(fitRotated > fit)
    }

    @Test
    fun frameFitScaleMayGoBelowMinimumScale() {
        assertEquals(0.316f, frameFitScale(0.5f, 0.316f), 0.001f)
    }
}
