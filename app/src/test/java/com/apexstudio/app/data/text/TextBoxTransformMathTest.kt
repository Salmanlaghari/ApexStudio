package com.apexstudio.app.data.text

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TextBoxTransformMathTest {

    @Test
    fun snapAnchorMagnetisesToCentreAndSafeEdges() {
        val centre = TextBoxTransformMath.snapAnchor(0.505f, 0.494f, 0.02f, 0.02f)
        assertEquals(0.5f, centre.x, 0.0001f)
        assertEquals(0.5f, centre.y, 0.0001f)
        assertTrue(centre.snappedX)
        assertTrue(centre.snappedY)

        val safe = TextBoxTransformMath.snapAnchor(0.058f, 0.941f, 0.02f, 0.02f)
        assertEquals(TextBoxTransformMath.SAFE_LEFT, safe.x, 0.0001f)
        assertEquals(TextBoxTransformMath.SAFE_BOTTOM, safe.y, 0.0001f)
        assertTrue(safe.snappedX)
        assertTrue(safe.snappedY)
    }

    @Test
    fun snapAnchorLeavesFreePositionAloneAndClampsToFrame() {
        val free = TextBoxTransformMath.snapAnchor(0.3f, 0.7f, 0.02f, 0.02f)
        assertEquals(0.3f, free.x, 0.0001f)
        assertEquals(0.7f, free.y, 0.0001f)
        assertFalse(free.snappedX)
        assertFalse(free.snappedY)

        val clamped = TextBoxTransformMath.snapAnchor(-1f, 2f, 0.001f, 0.001f)
        assertEquals(TextBoxTransformMath.MIN_ANCHOR, clamped.x, 0.0001f)
        assertEquals(TextBoxTransformMath.MAX_ANCHOR, clamped.y, 0.0001f)
    }

    @Test
    fun rotateVectorMapsLocalPanToCanvasAxes() {
        // Unrotated: identity.
        val (x0, y0) = TextBoxTransformMath.rotateVector(10f, 4f, 0f)
        assertEquals(10f, x0, 0.001f)
        assertEquals(4f, y0, 0.001f)
        // Box rotated 90° clockwise: dragging "right" in local axes
        // must move the box DOWN on canvas.
        val (x90, y90) = TextBoxTransformMath.rotateVector(10f, 0f, 90f)
        assertEquals(0f, x90, 0.001f)
        assertEquals(10f, y90, 0.001f)
    }

    @Test
    fun cornerResizeTracksFingerAtCorner() {
        // Box diagonal 200px, corner at 100px from centre. Dragging
        // the corner 50px further out along the diagonal (dx=dy=35.36)
        // must scale by exactly 1.5.
        val d = 50f / 1.4142135f
        val scale = TextBoxTransformMath.cornerResizeScale(1f, d, d, 200f)
        assertEquals(1.5f, scale, 0.001f)
        // Dragging inward past the centre clamps at the minimum scale.
        assertEquals(
            TextBoxTransformMath.MIN_SCALE,
            TextBoxTransformMath.cornerResizeScale(1f, -500f, -500f, 200f),
            0.0001f
        )
        // Huge outward drag clamps at the export maximum.
        assertEquals(
            TextBoxTransformMath.MAX_SCALE,
            TextBoxTransformMath.cornerResizeScale(1f, 5000f, 5000f, 200f),
            0.0001f
        )
    }

    @Test
    fun rotateHandleSweepsAroundCentreAndSnaps() {
        // Handle at top-centre, half-height 50px. Dragging it to the
        // right side (dx=50, dy=50) is a +90° sweep.
        assertEquals(
            90f,
            TextBoxTransformMath.rotateHandleDeg(0f, 50f, 50f, 50f),
            0.01f
        )
        // Small drag near upright snaps back to exactly 0.
        assertEquals(
            0f,
            TextBoxTransformMath.rotateHandleDeg(0f, 2f, 0f, 50f),
            0.0001f
        )
        // Starting from 170° and sweeping +20° normalises to -170°.
        val swept = TextBoxTransformMath.rotateHandleDeg(
            170f,
            // vector at +20° from straight up, length 50
            50f * kotlin.math.sin(Math.toRadians(20.0)).toFloat(),
            50f - 50f * kotlin.math.cos(Math.toRadians(20.0)).toFloat(),
            50f
        )
        assertEquals(-170f, swept, 0.5f)
    }

    @Test
    fun anchorMaySitOnFrameEdges() {
        // Prince (20 Dec 2026): "jahan chahe wahi set karo" — the
        // centre can reach the very edge of the frame.
        val edge = TextBoxTransformMath.snapAnchor(0f, 1f, 0.001f, 0.001f)
        assertEquals(0f, edge.x, 0.0001f)
        assertEquals(1f, edge.y, 0.0001f)
    }

    @Test
    fun maxTextWidthFractionGrowsWithPinchSize() {
        // Default size: long captions fit 90% of the frame.
        assertEquals(0.9f, TextBoxTransformMath.maxTextWidthFraction(1f), 0.0001f)
        assertEquals(0.9f, TextBoxTransformMath.maxTextWidthFraction(0.5f), 0.0001f)
        // Pinching bigger grows the cap so words visibly grow past
        // the frame edges instead of the fit cancelling the pinch.
        assertEquals(1.35f, TextBoxTransformMath.maxTextWidthFraction(1.5f), 0.0001f)
        assertEquals(1.8f, TextBoxTransformMath.maxTextWidthFraction(4f), 0.0001f)
        assertEquals(0.9f, TextBoxTransformMath.maxTextWidthFraction(Float.NaN), 0.0001f)
    }

    @Test
    fun normalizeAndClampAreFiniteSafe() {
        assertEquals(-170f, TextBoxTransformMath.normalizeDeg(190f), 0.0001f)
        assertEquals(170f, TextBoxTransformMath.normalizeDeg(-190f), 0.0001f)
        assertEquals(0f, TextBoxTransformMath.normalizeDeg(Float.NaN), 0.0001f)
        assertEquals(1f, TextBoxTransformMath.clampScale(Float.NaN), 0.0001f)
        assertEquals(0.3f, TextBoxTransformMath.clampScale(0.01f), 0.0001f)
        assertEquals(4f, TextBoxTransformMath.clampScale(99f), 0.0001f)
    }
}
