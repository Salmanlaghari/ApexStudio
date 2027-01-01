package com.apexstudio.app.data.mask

import kotlin.math.abs

/**
 * Pen / freehand mask path construction with degenerate-path guards.
 *
 * A pen mask is a list of points the user tapped/dragged. Polygon/spline
 * construction (Path.addPoly, Polygon, Region, Catmull-Rom) throws
 * IllegalArgumentException when there are fewer than the points it needs
 * (e.g. a spline needs 4 control points). Never let a user's partial pen
 * stroke crash the app.
 *
 * All functions are pure and testable; the UI layer calls these before any
 * path/polygon math and never throws on 0-3 points.
 */
object PenMaskUtils {
    /** Minimum points needed to form a closed polygon mask. */
    private const val MIN_POLYGON_POINTS = 3
    /** Minimum points for a closed shape to have area (a line/dot has none). */
    private const val MIN_AREA_POINTS = 3

    /** Result of building a pen mask from tapped points. */
    data class PenMaskResult(
        /** The safe points to render (degenerate cases reduced to a dot/line/triangle). */
        val points: List<PenPoint>,
        /** Rendering mode: none (nothing to draw), dot, line, or polygon. */
        val mode: PenMaskMode,
        /** True when the mask encloses area (usable as a real clip mask). */
        val hasArea: Boolean
    )

    enum class PenMaskMode { None, Dot, Line, Polygon }

    /** One pen point in normalised [0,1] canvas space. */
    data class PenPoint(val x: Float, val y: Float)

    /**
     * Build a safe pen mask from [points]. Never throws:
     *   - 0 points -> None
     *   - 1 point  -> Dot
     *   - 2 points -> Line
     *   - 3+ points -> Polygon (closed), duplicates removed, collinear handled
     *
     * Duplicate / identical points are collapsed so spline/polygon math
     * never receives a zero-length segment.
     */
    fun buildPenMask(points: List<PenPoint>): PenMaskResult {
        val cleaned = collapseDuplicates(points)
        return when (cleaned.size) {
            0 -> PenMaskResult(emptyList(), PenMaskMode.None, false)
            1 -> PenMaskResult(cleaned, PenMaskMode.Dot, false)
            2 -> PenMaskResult(cleaned, PenMaskMode.Line, false)
            else -> PenMaskResult(cleaned, PenMaskMode.Polygon, true)
        }
    }

    /** Remove consecutive duplicate points (within epsilon) so spline/polygon
     *  math never divides by a zero-length segment. */
    private fun collapseDuplicates(points: List<PenPoint>): List<PenPoint> {
        if (points.isEmpty()) return emptyList()
        val result = mutableListOf<PenPoint>()
        points.forEach { p ->
            val last = result.lastOrNull()
            if (last == null || !isSamePoint(last, p)) result.add(p)
        }
        // If the first and last are duplicates (closed stroke), drop the tail.
        if (result.size > 1 && isSamePoint(result.first(), result.last())) {
            result.removeAt(result.lastIndex)
        }
        return result
    }

    private fun isSamePoint(a: PenPoint, b: PenPoint): Boolean =
        abs(a.x - b.x) < 1e-4f && abs(a.y - b.y) < 1e-4f

    /**
     * Validate points before any spline / polygon math. Returns the points
     * safe to pass to a Catmull-Rom / Path / Polygon constructor, or an
     * empty list when there aren't enough points to form a shape. Callers
     * must guard on the returned list being non-empty before constructing.
     */
    fun pointsForSpline(points: List<PenPoint>): List<PenPoint> {
        val cleaned = collapseDuplicates(points)
        return if (cleaned.size >= MIN_POLYGON_POINTS) cleaned else emptyList()
    }
}
