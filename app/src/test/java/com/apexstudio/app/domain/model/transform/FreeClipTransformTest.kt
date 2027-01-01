package com.apexstudio.app.domain.model.transform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin

class FreeClipTransformTest {

    @Test
    fun normalizeRotationWrapsIntoZeroTo360() {
        assertEquals(0f, normalizeRotationDeg(0f), 1e-6f)
        assertEquals(90f, normalizeRotationDeg(90f), 1e-6f)
        assertEquals(180f, normalizeRotationDeg(180f), 1e-6f)
        assertEquals(270f, normalizeRotationDeg(270f), 1e-6f)
        assertEquals(0f, normalizeRotationDeg(360f), 1e-6f)
        assertEquals(0f, normalizeRotationDeg(-360f), 1e-6f)
        assertEquals(45f, normalizeRotationDeg(405f), 1e-6f)
        assertEquals(359f, normalizeRotationDeg(-1f), 1e-6f)
        assertEquals(90f, normalizeRotationDeg(90f + 720f), 1e-6f)
        assertEquals(0f, normalizeRotationDeg(Float.NaN), 1e-6f)
        assertEquals(0f, normalizeRotationDeg(Float.POSITIVE_INFINITY), 1e-6f)
    }

    @Test
    fun rotateFullTurnReturnsSameRotation() {
        val base = FreeClipTransform(centerX = 0.1f, centerY = 0.2f)
        val fullTurn = base.rotate(360f)
        assertEquals(normalizeRotationDeg(base.rotationDeg + 360f), fullTurn.rotationDeg, 1e-5f)
        assertEquals(0f, normalizeRotationDeg(fullTurn.rotationDeg), 1e-5f)
    }

    @Test
    fun applyGestureKeepsFocalPointAnchoredUnderZoom() {
        // Pinch about the clip centre: the centre must not move.
        val base = FreeClipTransform(centerX = 0.3f, centerY = 0.7f, pivotX = 0.5f, pivotY = 0.5f)
        val zoomed = base.applyGesture(0f, 0f, 2f, 0f, floatArrayOf(base.centerX, base.centerY))
        assertEquals(base.centerX, zoomed.centerX, 1e-5f)
        assertEquals(base.centerY, zoomed.centerY, 1e-5f)
        assertEquals(2f, zoomed.zoom, 1e-5f)
        assertEquals(0f, zoomed.rotationDeg, 1e-5f)
    }

    @Test
    fun applyGestureKeepsFocalPointAnchoredUnderRotate() {
        // Rotating about an off-centre focal point must not move that point.
        val base = FreeClipTransform(centerX = 0.5f, centerY = 0.5f, zoom = 2f)
        val focal = floatArrayOf(0.7f, 0.25f)
        val rotated = base.applyGesture(0f, 0f, 1f, 90f, focal)
        // The focal point expressed in the new transform's centre+rotation
        // must equal the original focal point.
        val expectedLocal = focalToBox(focal[0], focal[1], base.centerX, base.centerY, base.zoom)
        val (lx, ly) = rotateLocal(expectedLocal.first, expectedLocal.second, rotated.rotationDeg)
        // lx, ly are already Rotate(R') * F_local, so screen = centre + (lx,ly)*zoom
        val screenX = rotated.centerX + lx * rotated.zoom
        val screenY = rotated.centerY + ly * rotated.zoom
        assertEquals(focal[0], screenX, 1e-4f)
        assertEquals(focal[1], screenY, 1e-4f)
    }

    @Test
    fun applyGesturePanMovesCentreByPanFraction() {
        val base = FreeClipTransform()
        val panned = base.applyGesture(0.25f, 0f, 1f, 0f, floatArrayOf(0f, 0f))
        assertEquals(0.25f, panned.centerX, 1e-5f)
        assertEquals(0f, panned.centerY, 1e-5f)
    }

    @Test
    fun applyGesturePanWithFocalKeepsFocalUnderPan() {
        val base = FreeClipTransform()
        val focal = floatArrayOf(0.6f, 0.4f)
        val panned = base.applyGesture(0.1f, 0.1f, 1f, 0f, focal)
        // centre + focal offset (unrotated, zoom 1) == focal + pan
        assertEquals(focal[0] + 0.1f, panned.centerX + (focal[0] - base.centerX), 1e-5f)
        assertEquals(focal[1] + 0.1f, panned.centerY + (focal[1] - base.centerY), 1e-5f)
    }

    @Test
    fun zoomIsClampedToBounds() {
        val base = FreeClipTransform()
        val maxed = base.applyGesture(0f, 0f, 1000f, 0f)
        assertEquals(ZOOM_MAX, maxed.zoom, 1e-5f)
        val minned = base.applyGesture(0f, 0f, 0.001f, 0f)
        assertEquals(ZOOM_MIN, minned.zoom, 1e-5f)
    }

    @Test
    fun nonFiniteGestureIsIgnoredNotCrash() {
        val base = FreeClipTransform(centerX = 0.2f, zoom = 1.5f)
        val result = base.applyGesture(Float.NaN, Float.NaN, Float.POSITIVE_INFINITY, Float.NaN)
        assertEquals(base.centerX, result.centerX, 1e-5f)
        assertEquals(base.centerY, result.centerY, 1e-5f)
        assertTrue(result.centerX.isFinite() && result.centerY.isFinite())
        assertEquals(1.5f, result.zoom, 1e-5f)
        assertEquals(0f, result.rotationDeg, 1e-5f)
    }

    @Test
    fun rotationFieldsStayCoherentWhileRawRotationRemainsUnwrapped() {
        val rotated = FreeClipTransform(rotationDeg = 359f).rotate(2f)
        assertEquals(1f, rotated.rotationDeg, 1e-5f)
        assertEquals(361f, rotated.rawRotationDeg, 1e-5f)
        val sanitized = FreeClipTransform(rotationDeg = 90f).sanitized()
        assertEquals(90f, sanitized.rotationDeg, 1e-5f)
        assertEquals(90f, sanitized.rawRotationDeg, 1e-5f)
    }

    @Test
    fun zoomExceeds100PercentAndBelow100Percent() {
        val base = FreeClipTransform()
        assertEquals(400f, zoomToPercent(base.applyGesture(0f, 0f, 4f, 0f).zoom), 1e-4f)
        assertEquals(25f, zoomToPercent(base.applyGesture(0f, 0f, 0.25f, 0f).zoom), 1e-4f)
        assertEquals(1f, percentToZoom(100f), 1e-6f)
        assertEquals(2f, percentToZoom(200f), 1e-6f)
        assertEquals(ZOOM_MIN, percentToZoom(0f), 1e-6f)
    }

    @Test
    fun fullRotationIs360DegreesWrapped() {
        val base = FreeClipTransform(rotationDeg = 359f)
        val result = base.rotate(2f)
        assertEquals(1f, normalizeRotationDeg(result.rotationDeg), 1e-5f)
        assertEquals(1f, result.rotationDeg, 1e-5f)
    }

    @Test
    fun resetTransformReturnsToBaseButKeepsPositionWhenAsked() {
        val moved = FreeClipTransform(centerX = 0.3f, centerY = 0.4f, zoom = 3f, rotationDeg = 120f)
        val full = moved.fullReset()
        assertEquals(0f, full.centerX, 1e-6f)
        assertEquals(0f, full.centerY, 1e-6f)
        assertEquals(1f, full.zoom, 1e-6f)
        assertEquals(0f, full.rotationDeg, 1e-6f)
        val centred = moved.resetTransform(keepPosition = false)
        assertEquals(0.5f, centred.centerX, 1e-6f)
        assertEquals(0.5f, centred.centerY, 1e-6f)
        assertEquals(1f, centred.zoom, 1e-6f)
        assertEquals(0f, centred.rotationDeg, 1e-6f)
        val kept = moved.resetTransform(keepPosition = true)
        assertEquals(0.3f, kept.centerX, 1e-6f)
        assertEquals(0.4f, kept.centerY, 1e-6f)
        assertEquals(1f, kept.zoom, 1e-6f)
        assertEquals(0f, kept.rotationDeg, 1e-6f)
    }

    @Test
    fun isIdentityForBaseTransform() {
        assertTrue(FreeClipTransform().isIdentity())
        assertFalse(FreeClipTransform(zoom = 1.001f).isIdentity())
        assertFalse(FreeClipTransform(centerX = 0.01f).isIdentity())
        assertFalse(
            "an explicitly chosen frame origin is a position edit, not the unset identity",
            FreeClipTransform(centerX = 0f, centerY = 0f, positionInitialized = true).isIdentity()
        )
    }

    @Test
    fun freeToPersistedOverlayIsIdentityAtBase() {
        val p = freeToPersistedOverlay(
            FreeClipTransform(),
            pipX = 0.85f, pipY = 0.85f, pipScale = 0.25f, pipRotationDeg = 0f
        )
        assertEquals(0.85f, p.x!!, 1e-6f)
        assertEquals(0.85f, p.y!!, 1e-6f)
        assertEquals(0.25f, p.scale!!, 1e-6f)
        assertEquals(0f, p.rotationDeg!!, 1e-6f)
        assertTrue(overlayFreeTransformEqualsBase(
            FreeClipTransform(), 0.85f, 0.85f, 0.25f, 0f
        ))
    }

    @Test
    fun freeToPersistedOverlayDistinguishesUnsetPositionFromExplicitOrigin() {
        val unset = freeToPersistedOverlay(
            FreeClipTransform(),
            pipX = 0.72f, pipY = 0.81f, pipScale = 0.25f, pipRotationDeg = 0f
        )
        assertEquals("unset X preserves the overlay base", 0.72f, unset.x!!, 1e-6f)
        assertEquals("unset Y preserves the overlay base", 0.81f, unset.y!!, 1e-6f)

        val explicitlyAtOrigin = freeToPersistedOverlay(
            FreeClipTransform(centerX = 0f, centerY = 0f, positionInitialized = true),
            pipX = 0.72f, pipY = 0.81f, pipScale = 0.25f, pipRotationDeg = 0f
        )
        assertEquals("an explicit origin is persisted", 0f, explicitlyAtOrigin.x!!, 1e-6f)
        assertEquals("an explicit origin is persisted", 0f, explicitlyAtOrigin.y!!, 1e-6f)
    }

    @Test
    fun freeToPersistedOverlayScalesAndRotatesAdditively() {
        val p = freeToPersistedOverlay(
            FreeClipTransform(zoom = 2f, rawRotationDeg = 30f),
            pipX = 0.5f, pipY = 0.5f, pipScale = 0.25f, pipRotationDeg = 10f
        )
        assertEquals(0.5f, p.x!!, 1e-6f)
        assertEquals(0.5f, p.y!!, 1e-6f)
        assertEquals(0.5f, p.scale!!, 1e-6f)
        assertEquals(40f, p.rotationDeg!!, 1e-6f)
    }

    @Test
    fun freeToPersistedOverlayWrapsRotationIntoZeroTo360() {
        val p = freeToPersistedOverlay(
            FreeClipTransform(rawRotationDeg = 400f),
            pipX = 0.5f, pipY = 0.5f, pipScale = 0.25f, pipRotationDeg = 0f
        )
        assertEquals(40f, p.rotationDeg!!, 1e-6f)
    }

    @Test
    fun freeToPersistedOverlayClampsScaleToExportBounds() {
        val p = freeToPersistedOverlay(
            FreeClipTransform(zoom = 100f),
            pipX = 0.5f, pipY = 0.5f, pipScale = 0.25f, pipRotationDeg = 0f
        )
        assertEquals(MediaClipPipScaleConstants.MAX, p.scale!!, 1e-6f)
        val small = freeToPersistedOverlay(
            FreeClipTransform(zoom = 0.001f),
            pipX = 0.5f, pipY = 0.5f, pipScale = 0.05f, pipRotationDeg = 0f
        )
        assertEquals(MediaClipPipScaleConstants.MIN, small.scale!!, 1e-6f)
    }

    @Test
    fun snapDetectsCentreProximity() {
        assertTrue(isSnap(0.5f, 0.5f, SNAP_TOLERANCE))
        assertTrue(isSnap(0.5f + SNAP_TOLERANCE - 1e-5f, 0.5f, SNAP_TOLERANCE))
        assertFalse(isSnap(0.5f + SNAP_TOLERANCE + 1e-3f, 0.5f, SNAP_TOLERANCE))
        assertFalse(isSnap(0.4f, 0.5f, SNAP_TOLERANCE))
    }

    @Test
    fun evaluateSnapsReportsBothAxes() {
        val state = evaluateSnaps(FreeClipTransform(centerX = 0.5f, centerY = 0.51f))
        assertTrue(state.snapX)
        assertTrue(state.snapY)
        assertTrue(state.anySnap)
        val none = evaluateSnaps(FreeClipTransform(centerX = 0.2f, centerY = 0.9f))
        assertFalse(none.snapX)
        assertFalse(none.snapY)
        assertFalse(none.anySnap)
    }

    @Test
    fun snapIsEscapableByContinuingDrag() {
        // Once dragged past the tolerance the snap must clear.
        val snapped = evaluateSnaps(FreeClipTransform(centerX = 0.5f))
        assertTrue(snapped.snapX)
        val moved = evaluateSnaps(FreeClipTransform(centerX = 0.5f + 0.1f))
        assertFalse(moved.snapX)
    }

    @Test
    fun snapGuideLinesAreCentred() {
        val state = evaluateSnaps(FreeClipTransform(centerX = 0.5f, centerY = 0.25f))
        val lines = state.guideLinesFor(1080f, 1920f)
        assertEquals(1, lines.size)
        assertTrue(lines.single() is ClipGuideLine.Vertical)
        assertEquals(540f, (lines.single() as ClipGuideLine.Vertical).xPx, 1e-3f)
        val both = evaluateSnaps(FreeClipTransform(centerX = 0.5f, centerY = 0.5f))
        assertEquals(2, both.guideLinesFor(1080f, 1920f).size)
    }

    @Test
    fun clampKeepsRotatedBoundingBoxInsideFrame() {
        // A half-scale square at 45 degrees fits; larger geometry is covered
        // by the oversized fallback test below.
        val zoomed = FreeClipTransform(centerX = 0.5f, centerY = 0.5f, zoom = 0.5f, rotationDeg = 45f)
        val clamped = clampFreeTransform(zoomed, 1080f, 1920f, baseAspect = 1f)
        val rad = Math.toRadians(clamped.rotationDeg.toDouble())
        val cosAbs = kotlin.math.abs(cos(rad).toFloat())
        val sinAbs = kotlin.math.abs(sin(rad).toFloat())
        val halfW = 0.5f * clamped.zoom * 1f
        val halfH = 0.5f * clamped.zoom
        val rotHalfW = halfW * cosAbs + halfH * sinAbs
        val rotHalfH = halfW * sinAbs + halfH * cosAbs
        assertTrue(clamped.centerX >= rotHalfW - 1e-5f)
        assertTrue(clamped.centerX <= 1f - rotHalfW + 1e-5f)
        assertTrue(clamped.centerY >= rotHalfH - 1e-5f)
        assertTrue(clamped.centerY <= 1f - rotHalfH + 1e-5f)
    }

    @Test
    fun clampKeepsZoomedInClipReachableWhenOverflowing() {
        val zoomed = FreeClipTransform(centerX = 0.5f, centerY = 0.5f, zoom = 4f, rotationDeg = 0f)
        val clamped = clampFreeTransform(zoomed, 1080f, 1920f, baseAspect = 9f / 16f)
        assertTrue(clamped.centerX.isFinite())
        assertTrue(clamped.centerY.isFinite())
        assertTrue(clamped.zoom == 4f)
    }

    @Test
    fun clampKeepsOversizedRotatedExtentReachableWithoutInvertedBounds() {
        val oversized = FreeClipTransform(centerX = 1.4f, centerY = -0.2f, zoom = 2f, rotationDeg = 45f)
        val clamped = clampFreeTransform(oversized, 1080f, 1920f, baseAspect = 1f)
        assertEquals(1f, clamped.centerX, 1e-5f)
        assertEquals(0f, clamped.centerY, 1e-5f)
        assertEquals(2f, clamped.zoom, 1e-5f)
    }

    @Test
    fun pointerHelpersComputeAngleAndDistance() {
        assertEquals(90f, pointerAngleDeg(0f, 0f, 0f, 10f), 1e-4f)
        assertEquals(0f, pointerAngleDeg(0f, 0f, 10f, 0f), 1e-4f)
        assertEquals(10f, pointerDistancePx(0f, 0f, 6f, 8f), 1e-4f)
    }

    @Test
    fun wrapDeltaRotationKeepsSmallDeltasAndWrapsLargeOnes() {
        assertEquals(30f, wrapDeltaRotation(30f), 1e-6f)
        assertEquals(-30f, wrapDeltaRotation(-30f), 1e-6f)
        assertEquals(0f, wrapDeltaRotation(360f), 1e-6f)
        assertEquals(180f, wrapDeltaRotation(180f), 1e-6f)
        assertEquals(180f, wrapDeltaRotation(-180f), 1e-6f)
        assertEquals(0f, wrapDeltaRotation(Float.NaN), 1e-6f)
    }

    @Test
    fun pointerAngleIsContinuousAcrossHalfTurn() {
        val a = pointerAngleDeg(0f, 0f, 10f, 0f)
        val b = pointerAngleDeg(0f, 0f, -10f, 0f)
        // 0 and 180 differ by a half turn, the pinch resolver wraps deltas itself.
        assertEquals(180f, b - a, 1e-4f)
    }

    @Test
    fun focalToBoxAndBackIsIdentityForUnrotatedZoomOne() {
        val (lx, ly) = focalToBox(0.7f, 0.3f, 0.5f, 0.5f, 1f)
        assertEquals(0.2f, lx, 1e-6f)
        assertEquals(-0.2f, ly, 1e-6f)
        assertEquals(0.5f + lx, 0.7f, 1e-6f)
        assertEquals(0.5f + ly, 0.3f, 1e-6f)
    }
}
