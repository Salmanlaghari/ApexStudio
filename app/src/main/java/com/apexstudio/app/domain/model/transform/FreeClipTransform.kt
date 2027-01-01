package com.apexstudio.app.domain.model.transform

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.tan

/**
 * One mutable free transform per clip, owned by the editor session (not by
 * the MediaClip JSON), so a pinch gesture can interpolate freely up to
 * [ZOOM_MAX] and rotate through 360 degrees without breaking the persisted
 * pip* / animation range.
 *
 * All three transforms live in this single state: a gesture updates zoom,
 * rotation and centre together through [applyGesture], so they cannot
 * desync and preview/export share one matrix.
 *
 * Coordinate contract (normalised, left/top origin, frame space):
 * - [centerX], [centerY] — frame-space centre of the clip's unrotated box;
 * - [zoom] — MULTIPLICATIVE on the clip's base size (1 = base), so 0.05..8
 *   is expressible and maps to an absolute persisted scale;
 * - [rotationDeg] — clockwise in screen space, persisted wrapped to [0, 360);
 *   [rawRotationDeg] keeps an un-wrapped value during a drag so passing 180
 *   never jumps;
 * - [pivotX], [pivotY] — where the user grabbed the clip inside its own
 *   unrotated box (0..1). This is what anchors a pinch/rotate at the focal
 *   point under the fingers instead of the clip centre.
 *
 * [BaseGeometry] supplies the clip's base aspect so the model can convert
 * between frame-space pan and box-local units without source resolution.
 */
data class FreeClipTransform(
    val centerX: Float = 0f,
    val centerY: Float = 0f,
    val zoom: Float = 1f,
    val rotationDeg: Float = 0f,
    val pivotX: Float = 0.5f,
    val pivotY: Float = 0.5f,
    /** Un-wrapped rotation kept during a gesture (persisted value uses [rotationDeg]). */
    val rawRotationDeg: Float = 0f,
    /** Distinguishes a valid explicit frame origin from the legacy unset position. */
    val positionInitialized: Boolean = false
) {
    /** Rotation folded to [0, 360), the value persisted on the clip. */
    val rotationWrappedDeg: Float get() = normalizeRotationDeg(rotationDeg)

    val hasCustomPivot: Boolean
        get() = abs(pivotX - 0.5f) > 1e-4f || abs(pivotY - 0.5f) > 1e-4f

    fun isIdentity(): Boolean {
        val current = sanitized()
        return abs(current.zoom - 1f) < 1e-5f && abs(current.rawRotationDeg) < 1e-4f &&
            !current.positionInitialized && abs(current.centerX) < 1e-5f &&
            abs(current.centerY) < 1e-5f && !current.hasCustomPivot
    }

    /** Clamps the scale and finite-normalises every field. */
    fun sanitized(): FreeClipTransform {
        val safeRawRotation = rawRotationDeg.takeIf { it.isFinite() }
            ?: rotationDeg.takeIf { it.isFinite() }
            ?: 0f
        // Older callers may set only rotationDeg; retain that value when the
        // raw field is still at its default, otherwise raw is authoritative.
        val effectiveRawRotation = if (safeRawRotation == 0f && rotationDeg.isFinite() &&
            normalizeRotationDeg(rotationDeg) != 0f
        ) rotationDeg else safeRawRotation
        return copy(
            centerX = centerX.takeIf { it.isFinite() } ?: 0f,
            centerY = centerY.takeIf { it.isFinite() } ?: 0f,
            zoom = zoom.takeIf { it.isFinite() && it > 0f } ?: 1f,
            rotationDeg = normalizeRotationDeg(effectiveRawRotation),
            pivotX = pivotX.takeIf { it.isFinite() } ?: 0.5f,
            pivotY = pivotY.takeIf { it.isFinite() } ?: 0.5f,
            rawRotationDeg = effectiveRawRotation
        )
    }

    /**
     * Integrate ONE unified gesture delta (pan + zoom + rotate) and return
     * the new transform. The clip is transformed by the single matrix
     *  T = Translate(center) * Rotate(rotation) * Scale(zoom)
     * with the focal point held under [focalFrame], so a two-finger gesture
     * never jumps when the focal point is re-pinned (finger add / lift).
     *
     * @param panX frame-space X offset added to the clip centre.
     * @param panY frame-space Y offset added to the clip centre.
     * @param zoomFactor multiplicative size factor (1 = unchanged).
     * @param deltaRotationDeg degrees added (screen-clockwise, y-down).
     * @param focalFrame normalised frame point under the fingers; defaults to
     *   the clip centre, which is equivalent to a pivot at the centre.
     */
    fun applyGesture(
        panX: Float,
        panY: Float,
        zoomFactor: Float,
        deltaRotationDeg: Float,
        focalFrame: FloatArray? = null
    ): FreeClipTransform {
        val current = sanitized()
        val focal = focalFrame ?: floatArrayOf(current.centerX, current.centerY)
        val fx = focal[0].takeIf { it.isFinite() } ?: current.centerX
        val fy = focal[1].takeIf { it.isFinite() } ?: current.centerY
        val rotationDelta = deltaRotationDeg.takeIf { it.isFinite() } ?: 0f
        val newRawRotation = (current.rawRotationDeg + rotationDelta)
            .takeIf { it.isFinite() } ?: current.rawRotationDeg
        val newRotation = normalizeRotationDeg(newRawRotation)
        val newZoom = (current.zoom * (zoomFactor.takeIf { it.isFinite() && it > 0f } ?: 1f))
            .coerceIn(ZOOM_MIN, ZOOM_MAX)

        // Focal point in box-local units at the CURRENT transform:
        //   F_local = Rotate(-R) * (F - C) / Z
        val rad = Math.toRadians(current.rotationDeg.toDouble())
        val c = cos(rad).toFloat()
        val s = sin(rad).toFloat()
        val dx = fx - current.centerX
        val dy = fy - current.centerY
        val localFX = dx * c + dy * s
        val localFY = -dx * s + dy * c
        val boxLocalX = localFX / current.zoom
        val boxLocalY = localFY / current.zoom

        // New centre so the focal point stays fixed on screen:
        //   center' = focal - Rotate(R') * (boxLocal * newZoom) + pan
        val newRad = Math.toRadians(newRotation.toDouble())
        val nc = cos(newRad).toFloat()
        val ns = sin(newRad).toFloat()
        val rotatedX = boxLocalX * nc - boxLocalY * ns
        val rotatedY = boxLocalX * ns + boxLocalY * nc

        val newCenterX = (fx - rotatedX * newZoom + (panX.takeIf { it.isFinite() } ?: 0f))
            .takeIf { it.isFinite() } ?: current.centerX
        val newCenterY = (fy - rotatedY * newZoom + (panY.takeIf { it.isFinite() } ?: 0f))
            .takeIf { it.isFinite() } ?: current.centerY

        return copy(
            centerX = newCenterX,
            centerY = newCenterY,
            zoom = newZoom,
            rotationDeg = newRotation,
            rawRotationDeg = newRawRotation,
            positionInitialized = true
        )
    }

    /** Same as [applyGesture] with a pan-only delta (focal = clip centre). */
    fun pan(dx: Float, dy: Float): FreeClipTransform =
        applyGesture(dx, dy, 1f, 0f, floatArrayOf(centerX, centerY))

    /** Same as [applyGesture] with a scale-only delta (focal = clip centre). */
    fun scale(factor: Float): FreeClipTransform =
        applyGesture(0f, 0f, factor, 0f, floatArrayOf(centerX, centerY))

    /** Same as [applyGesture] with a rotation-only delta (focal = clip centre). */
    fun rotate(deltaDeg: Float): FreeClipTransform =
        applyGesture(0f, 0f, 1f, deltaDeg, floatArrayOf(centerX, centerY))

    /** Absolute values with a fresh pivot at the clip centre (reset pivot). */
    fun withPivotAtCenter(): FreeClipTransform = copy(pivotX = 0.5f, pivotY = 0.5f)

    /** Reset zoom/rotation to base; optionally return the centre to frame centre. */
    fun resetTransform(keepPosition: Boolean = false): FreeClipTransform =
        if (keepPosition) copy(zoom = 1f, rotationDeg = 0f, rawRotationDeg = 0f)
        else copy(centerX = 0.5f, centerY = 0.5f, zoom = 1f, rotationDeg = 0f, rawRotationDeg = 0f,
            positionInitialized = true,
            pivotX = 0.5f, pivotY = 0.5f)

    /** Explicit reset of everything, including position (used by the button). */
    fun fullReset(): FreeClipTransform = FreeClipTransform()
}

/** Persisted / user-facing rotation wrapped into [0, 360). */
fun normalizeRotationDeg(degrees: Float): Float {
    if (!degrees.isFinite()) return 0f
    val wrapped = ((degrees % 360f) + 360f) % 360f
    return if (wrapped >= 360f) 0f else wrapped
}

/** Zoom bounds: below frame-fit is pointless, well beyond 100% is requested. */
const val ZOOM_MIN = 0.05f
const val ZOOM_MAX = 8f

/** Snap tolerance in normalised frame units (about 2.5% of the frame). */
const val SNAP_TOLERANCE = 0.025f

/** Snap labels shown by the UI when the guide is visible. */
object ClipSnapLabel {
    const val X_POSITION_CENTRE = "X position Centre"
    const val Y_POSITION_CENTRE = "Y position Centre"
}

/** Guide state for one axis, reported per frame while editing. */
data class ClipSnapState(
    val snapX: Boolean = false,
    val snapY: Boolean = false,
    val threshold: Float = SNAP_TOLERANCE,
    val centerX: Float = 0.5f,
    val centerY: Float = 0.5f
) {
    val anySnap: Boolean get() = snapX || snapY

    fun guideLinesFor(widthPx: Float, heightPx: Float): List<ClipGuideLine> = buildList {
        if (snapX) add(ClipGuideLine.Vertical(widthPx * centerX))
        if (snapY) add(ClipGuideLine.Horizontal(heightPx * centerY))
    }
}

/** A single guide line inside the preview, in pixels, top-left origin. */
sealed interface ClipGuideLine {
    val xPx: Float
    val yPx: Float
    val horizontal: Boolean

    data class Vertical(override val xPx: Float) : ClipGuideLine {
        override val yPx: Float get() = 0f
        override val horizontal: Boolean get() = false
    }

    data class Horizontal(override val yPx: Float) : ClipGuideLine {
        override val xPx: Float get() = 0f
        override val horizontal: Boolean get() = true
    }

    companion object {
        fun vertical(xPx: Float) = Vertical(xPx)
        fun horizontal(yPx: Float) = Horizontal(yPx)
    }
}

/** Clamp a free transform so the clip's rotated bounding box stays inside the frame. */
fun clampFreeTransform(
    transform: FreeClipTransform,
    canvasWidthPx: Float,
    canvasHeightPx: Float,
    baseAspect: Float,
    /** When > 0 the clip must stay fully inside; 0 = may overflow (clipped). */
    keepInsideFrame: Boolean = true,
    /** Extra inset (fraction of frame) applied to all sides. */
    insetPx: Float = 0f
): FreeClipTransform {
    if (!canvasWidthPx.isFinite() || !canvasHeightPx.isFinite() || !baseAspect.isFinite() ||
        canvasWidthPx <= 0f || canvasHeightPx <= 0f || baseAspect <= 0f
    ) return transform.sanitized()
    val current = transform.sanitized()
    val rad = Math.toRadians(current.rotationDeg.toDouble())
    val cosAbs = kotlin.math.abs(cos(rad).toFloat())
    val sinAbs = kotlin.math.abs(sin(rad).toFloat())
    // Base box is 100% of frame width and frame-width/baseAspect in height;
    // rotated bbox half extents in FRAME units.
    val halfW = 0.5f * current.zoom * baseAspect
    val halfH = 0.5f * current.zoom
    val rotHalfW = halfW * cosAbs + halfH * sinAbs
    val rotHalfH = halfW * sinAbs + halfH * cosAbs
    val rx = rotHalfW
    val ry = rotHalfH
    val minX = rx
    val maxX = 1f - rx
    val minY = ry
    val maxY = 1f - ry
    if (keepInsideFrame && maxX > minX && maxY > minY) {
        return current.copy(
            centerX = current.centerX.coerceIn(minX, maxX),
            centerY = current.centerY.coerceIn(minY, maxY)
        )
    }
    // If the rotated extent is larger than the frame (or inside clamping is
    // disabled), keep its centre reachable without constructing inverted
    // coerceIn bounds.
    return current.copy(
        centerX = current.centerX.coerceIn(0f, 1f),
        centerY = current.centerY.coerceIn(0f, 1f)
    )
}

/** True when [value] is within [threshold] of [center] on one axis. */
fun isSnap(value: Float, center: Float = 0.5f, threshold: Float = SNAP_TOLERANCE): Boolean =
    abs(value - center) <= threshold

/** Per-axis snap decision for the current free transform. */
fun evaluateSnaps(
    transform: FreeClipTransform,
    centerX: Float = 0.5f,
    centerY: Float = 0.5f,
    threshold: Float = SNAP_TOLERANCE
): ClipSnapState = ClipSnapState(
    snapX = isSnap(transform.centerX, centerX, threshold),
    snapY = isSnap(transform.centerY, centerY, threshold),
    threshold = threshold,
    centerX = centerX,
    centerY = centerY
)

/**
 * Convert a free transform onto the clip's persisted, backwards-compatible
 * fields (pipX/pipY/pipScale/pipRotationDeg for overlays).
 *
 * Contract: with zoom == 1 and no rotation the result equals the base values
 * exactly (round-trip identity). Overlays persist absolute degrees, so the
 * free rotation is added to the base.
 */
data class PersistedTransform(
    val x: Float? = null,
    val y: Float? = null,
    val scale: Float? = null,
    val rotationDeg: Float? = null
) {
    fun isEmpty(): Boolean = x == null && y == null && scale == null && rotationDeg == null
}

/** Scale bounds shared by the model, UI and export PiP (0.05..0.9 of frame width). */
object MediaClipPipScaleConstants {
    const val MIN: Float = 0.05f
    const val MAX: Float = 0.9f
}

fun freeToPersistedOverlay(
    free: FreeClipTransform,
    pipX: Float,
    pipY: Float,
    pipScale: Float,
    pipRotationDeg: Float
): PersistedTransform {
    val sanitized = free.sanitized()
    val isExplicitOrigin = sanitized.positionInitialized &&
        abs(sanitized.centerX) < 1e-5f && abs(sanitized.centerY) < 1e-5f
    val clamped = when {
        !sanitized.positionInitialized || isExplicitOrigin -> sanitized
        else -> clampFreeTransform(sanitized, 1f, 1f, 1f)
    }
    val baseScale = (pipScale.takeIf { it.isFinite() && it > 0f }
        ?: MediaClipPipScaleConstants.MIN)
        .coerceIn(MediaClipPipScaleConstants.MIN, MediaClipPipScaleConstants.MAX)
    val absScale = (baseScale * clamped.zoom)
        .coerceIn(MediaClipPipScaleConstants.MIN, MediaClipPipScaleConstants.MAX)
    val absRotation = normalizeRotationDeg(pipRotationDeg + clamped.rawRotationDeg)
    // A zeroed transform is the identity delta for overlays; keep the
    // persisted base position. Live overlay transforms otherwise carry the
    // absolute frame-space centre initialized from pipX/pipY.
    val persistedX = if (!clamped.positionInitialized) pipX else clamped.centerX
    val persistedY = if (!clamped.positionInitialized) pipY else clamped.centerY
    return PersistedTransform(
        x = (persistedX.takeIf { it.isFinite() } ?: 0.5f).coerceIn(0f, 1f),
        y = (persistedY.takeIf { it.isFinite() } ?: 0.5f).coerceIn(0f, 1f),
        scale = absScale,
        rotationDeg = absRotation
    )
}

/** Overlay free transform -> absolute base values when zoom == 1 / rot == 0 (identity). */
fun overlayFreeTransformEqualsBase(
    free: FreeClipTransform,
    pipX: Float,
    pipY: Float,
    pipScale: Float,
    pipRotationDeg: Float
): Boolean {
    val p = freeToPersistedOverlay(free, pipX, pipY, pipScale, pipRotationDeg)
    return p.x == pipX && p.y == pipY &&
        abs((p.scale ?: pipScale) - pipScale) < 1e-5f &&
        abs((p.rotationDeg ?: pipRotationDeg) - pipRotationDeg) < 1e-5f
}

/**
 * Focal point of a gesture expressed in normalised frame coordinates.
 * @param focalFrameX frame-space x of the finger centroid.
 * @param focalFrameY frame-space y of the finger centroid.
 */
fun focalPoint(focalFrameX: Float, focalFrameY: Float): FloatArray = floatArrayOf(focalFrameX, focalFrameY)

/** Angle between two pointers in degrees (screen space, y-down). */
fun pointerAngleDeg(x0: Float, y0: Float, x1: Float, y1: Float): Float =
    atan2(y1 - y0, x1 - x0) * (180f / kotlin.math.PI.toFloat())

/** Distance between two pointers in px (0 when degenerate). */
fun pointerDistancePx(x0: Float, y0: Float, x1: Float, y1: Float): Float =
    hypot(x1 - x0, y1 - y0)

/** Rotate a local (box) offset by [degrees] (clockwise, screen space). */
fun rotateLocal(x: Float, y: Float, degrees: Float): Pair<Float, Float> {
    val rad = Math.toRadians(degrees.toDouble())
    val c = cos(rad).toFloat()
    val s = sin(rad).toFloat()
    return (x * c - y * s) to (x * s + y * c)
}

/**
 * Decompose a focal point relative to a clip's centre into box-local units
 * (0..1 box space) so a gesture can be expressed around the grab point.
 */
fun focalToBox(focalX: Float, focalY: Float, centerX: Float, centerY: Float, zoom: Float): Pair<Float, Float> =
    ((focalX - centerX) / zoom) to ((focalY - centerY) / zoom)

/** Zoom percent for display/editing (1.0 == 100%). */
fun zoomToPercent(zoom: Float): Float = (zoom * 100f).coerceIn(0f, ZOOM_MAX * 100f)

fun percentToZoom(percent: Float): Float = (percent / 100f).coerceIn(ZOOM_MIN, ZOOM_MAX)

/** Rotation delta normalized to (-180, 180] for animation deltas. */
fun wrapDeltaRotation(delta: Float): Float {
    val d = delta.takeIf { it.isFinite() } ?: 0f
    val wrapped = ((d % 360f) + 360f) % 360f
    return if (wrapped >= 180f) wrapped - 360f else wrapped
}
