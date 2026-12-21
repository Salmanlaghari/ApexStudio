package com.apexstudio.app.data.text

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Pure geometry for CapCut-style on-canvas text-box manipulation
 * (drag / pinch / corner-resize / rotate handle). Kept free of
 * Compose/Android types so every rule is unit-testable; the preview
 * composable and the ViewModel both feed on these numbers, and the
 * persisted model fields (x / y / sizeScale / rotationDeg) are the
 * same ones the export sprite renderer reads, so what the finger
 * does on screen is what bakes into the MP4.
 *
 * Coordinates: anchor x/y are normalised frame fractions (0..1),
 * centre-anchored, exactly like [com.apexstudio.app.domain.model.TextOverlay].
 */
object TextBoxTransformMath {

    /** Anchor clamp: the centre may sit anywhere on the frame, edges included. */
    const val MIN_ANCHOR = 0f
    const val MAX_ANCHOR = 1f

    /** sizeScale range the export renderer honours (TextSpriteRenderer coerces 0.3..12).
     * Prince, 21 Dec 2026: size jitna chahe increase ho — font zoom full frame tak. */
    const val MIN_SCALE = 0.3f
    const val MAX_SCALE = 12f

    /** Safe-area guide lines (fraction of frame) shown while dragging. */
    const val SAFE_LEFT = 0.05f
    const val SAFE_RIGHT = 0.95f
    const val SAFE_TOP = 0.05f
    const val SAFE_BOTTOM = 0.95f

    /** Rotation snaps to right angles within this many degrees. */
    const val ROTATION_SNAP_DEG = 4f

    data class SnapResult(
        val x: Float,
        val y: Float,
        /** True when x sits exactly on a vertical guide (centre or safe edge). */
        val snappedX: Boolean,
        /** True when y sits exactly on a horizontal guide (centre or safe edge). */
        val snappedY: Boolean
    )

    /**
     * Clamp the anchor into the frame and magnetise it to the centre
     * lines and safe-area edges when within [thresholdX]/[thresholdY]
     * (frame fractions; the caller converts a dp threshold per axis so
     * the magnet feels the same on both axes). Centre wins over safe
     * edges when both are in range.
     */
    fun snapAnchor(
        x: Float,
        y: Float,
        thresholdX: Float,
        thresholdY: Float
    ): SnapResult {
        val cx = x.coerceIn(MIN_ANCHOR, MAX_ANCHOR)
        val cy = y.coerceIn(MIN_ANCHOR, MAX_ANCHOR)
        val snappedXValue = snapAxis(cx, thresholdX, listOf(0.5f, SAFE_LEFT, SAFE_RIGHT))
        val snappedYValue = snapAxis(cy, thresholdY, listOf(0.5f, SAFE_TOP, SAFE_BOTTOM))
        return SnapResult(
            x = snappedXValue ?: cx,
            y = snappedYValue ?: cy,
            snappedX = snappedXValue != null,
            snappedY = snappedYValue != null
        )
    }

    private fun snapAxis(value: Float, threshold: Float, guides: List<Float>): Float? {
        if (threshold <= 0f) return null
        return guides.firstOrNull { kotlin.math.abs(value - it) <= threshold }
    }

    /**
     * Auto-fit width cap (fraction of frame width) shared by the
     * preview and the export sprite renderer. Prince, 21 Dec 2026:
     * "full text frame ke andar" — the whole text always stays
     * inside the frame width (98%) however far the font is zoomed;
     * short words grow to full-frame height, long lines shrink
     * only enough to fit the width, never past the edges.
     */
    fun maxTextWidthFraction(sizeScale: Float): Float = 0.98f

    fun clampScale(scale: Float): Float =
        if (scale.isFinite()) scale.coerceIn(MIN_SCALE, MAX_SCALE) else 1f

    /**
     * Clamp the text-box centre anchor so the ENTIRE text box (measured
     * size, scaled and rotated) stays inside the video frame. A plain
     * [0,1] anchor clamp keeps only the centre in frame; a large or
     * rotated box can still spill past an edge.
     *
     * @param cx,cy normalised centre anchor (0..1), centre-anchored.
     * @param boxWidthPx,boxHeightPx measured box size in pixels (unscaled,
     *        before rotation).
     * @param rotationDeg current z-rotation in degrees.
     * @param frameWidthPx,frameHeightPx video frame size in pixels.
     * @return clamped centre anchor (0..1) guaranteeing the rotated box's
     *         axis-aligned bounding box stays within the frame.
     */
    fun clampCenterToFrame(
        cx: Float,
        cy: Float,
        boxWidthPx: Float,
        boxHeightPx: Float,
        rotationDeg: Float,
        frameWidthPx: Float,
        frameHeightPx: Float
    ): Pair<Float, Float> {
        if (boxWidthPx <= 0f || boxHeightPx <= 0f || frameWidthPx <= 0f || frameHeightPx <= 0f) {
            return cx to cy
        }
        val rad = Math.toRadians(rotationDeg.toDouble())
        val c = cos(rad).toFloat().absoluteValue
        val s = sin(rad).toFloat().absoluteValue
        // Axis-aligned bounding box of the rotated box.
        val rotW = boxWidthPx * c + boxHeightPx * s
        val rotH = boxWidthPx * s + boxHeightPx * c
        var minX = (rotW / 2f) / frameWidthPx
        var maxX = 1f - minX
        var minY = (rotH / 2f) / frameHeightPx
        var maxY = 1f - minY
        // A box larger than the frame can only sit centred at 0.5.
        minX = minX.coerceAtMost(0.5f)
        maxX = maxX.coerceAtLeast(0.5f)
        minY = minY.coerceAtMost(0.5f)
        maxY = maxY.coerceAtLeast(0.5f)
        return cx.coerceIn(minX, maxX) to cy.coerceIn(minY, maxY)
    }

    /** Normalise to (-180, 180] so the model never accumulates whole turns. */
    fun normalizeDeg(deg: Float): Float {
        if (!deg.isFinite()) return 0f
        var d = deg % 360f
        if (d > 180f) d -= 360f
        if (d <= -180f) d += 360f
        return d
    }

    /** Magnetise rotation to 0/±90/180 when close, then normalise. */
    fun snapRotationDeg(deg: Float): Float {
        val d = normalizeDeg(deg)
        for (target in listOf(0f, 90f, -90f, 180f)) {
            if (kotlin.math.abs(normalizeDeg(d - target)) <= ROTATION_SNAP_DEG) {
                return normalizeDeg(target)
            }
        }
        return d
    }

    /**
     * Rotate a pan delta measured in the (rotated) box's local space
     * into canvas space. Pointer input inside a graphicsLayer reports
     * deltas in local axes; without this, dragging a 90°-rotated title
     * sideways would move it vertically on screen.
     */
    fun rotateVector(dx: Float, dy: Float, rotationDeg: Float): Pair<Float, Float> {
        if (rotationDeg == 0f) return dx to dy
        val rad = Math.toRadians(rotationDeg.toDouble())
        val c = cos(rad).toFloat()
        val s = sin(rad).toFloat()
        return (dx * c - dy * s) to (dx * s + dy * c)
    }

    /**
     * Corner-handle resize: [accumulatedDx]/[accumulatedDy] are the
     * total drag in box-local px since the gesture started,
     * [startDiagonalPx] the box diagonal at gesture start. Moving the
     * corner outward along the diagonal by d grows the box by
     * 2d/diagonal (the corner sits at diagonal/2 from the centre),
     * so the scale tracks the finger 1:1 at the corner.
     */
    fun cornerResizeScale(
        startScale: Float,
        accumulatedDx: Float,
        accumulatedDy: Float,
        startDiagonalPx: Float
    ): Float {
        if (startDiagonalPx <= 0f) return clampScale(startScale)
        val alongDiagonal = (accumulatedDx + accumulatedDy) / sqrt2
        val factor = 1f + 2f * alongDiagonal / startDiagonalPx
        return clampScale(startScale * factor)
    }

    /**
     * Rotate-handle drag: the handle starts at the top-centre of the
     * box, i.e. at vector (0, -halfHeightPx) from the centre in
     * box-local space. [accumulatedDx]/[accumulatedDy] move that
     * vector; the signed angle swept around the centre is added to
     * [startRotationDeg] and snapped to right angles.
     */
    fun rotateHandleDeg(
        startRotationDeg: Float,
        accumulatedDx: Float,
        accumulatedDy: Float,
        halfHeightPx: Float
    ): Float {
        val startAngle = atan2(-halfHeightPx.toDouble(), 0.0)
        val currentAngle = atan2(
            (-halfHeightPx + accumulatedDy).toDouble(),
            accumulatedDx.toDouble()
        )
        val deltaDeg = Math.toDegrees(currentAngle - startAngle).toFloat()
        return snapRotationDeg(startRotationDeg + deltaDeg)
    }

    fun diagonalPx(widthPx: Float, heightPx: Float): Float = hypot(widthPx, heightPx)

    private const val sqrt2 = 1.4142135f
}
