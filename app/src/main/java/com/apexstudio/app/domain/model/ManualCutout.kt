package com.apexstudio.app.domain.model

import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

@Serializable
data class ManualCutoutSettings(
    val originalUri: String,
    val strokes: List<ManualBrushStroke> = emptyList(),
    val inverted: Boolean = false,
)

@Serializable
data class ManualBrushStroke(
    val erase: Boolean,
    val size: Float,
    val opacity: Float,
    val hardness: Float,
    val points: List<ManualBrushPoint>,
)

@Serializable
data class ManualBrushPoint(
    val x: Float,
    val y: Float,
)

object ManualCutoutMath {

    /** Precomputed stroke bounding boxes: per-pixel bake only scans
     *  strokes whose box (expanded by radius) contains the pixel. */
    class Prepared(settings: ManualCutoutSettings, private val aspect: Float) {
        private val safe = sanitized(settings)
        private val boxes = safe.strokes.map { st ->
            val r = sanitizeSize(st.size) / 2f
            val ry = r * (if (aspect.isFinite() && aspect > 0f) aspect else 1f)
            floatArrayOf(
                (st.points.minOf { it.x } - r), (st.points.maxOf { it.x } + r),
                (st.points.minOf { it.y } - ry), (st.points.maxOf { it.y } + ry)
            )
        }
        fun alphaAt(x: Float, y: Float): Float {
            val near = safe.strokes.filterIndexed { i, _ ->
                val b = boxes[i]; x in b[0]..b[1] && y in b[2]..b[3]
            }
            return alphaAt(safe.copy(strokes = near), x, y, aspect)
        }
    }

    fun alphaAt(settings: ManualCutoutSettings, x: Float, y: Float, aspect: Float): Float {
        val safeAspect = if (aspect.isFinite() && aspect > 0f) aspect else 1f
        val safeX = if (x.isFinite()) x.coerceIn(0f, 1f) else 0f
        val safeY = if (y.isFinite()) y.coerceIn(0f, 1f) else 0f
        var alpha = if (settings.inverted) 0f else 1f

        val strokes = settings.strokes.takeLast(500)
        for (stroke in strokes) {
            val points = stroke.points.take(2000)
            if (points.isEmpty()) continue
            val radius = (sanitizeSize(stroke.size) / 2f)
            if (radius <= 0f) continue
            val opacity = sanitize01(stroke.opacity)
            if (opacity <= 0f) continue
            val hardness = sanitize01(stroke.hardness)
            val strength = strengthAt(
                x = safeX,
                y = safeY,
                aspect = safeAspect,
                points = points,
                radius = radius,
                hardness = hardness,
            )
            if (strength <= 0f) continue
            val applied = strength * opacity
            alpha = if (stroke.erase) {
                alpha * (1f - applied)
            } else {
                alpha + (1f - alpha) * applied
            }
            alpha = sanitize01(alpha)
        }
        return sanitize01(alpha)
    }

    fun sanitized(settings: ManualCutoutSettings): ManualCutoutSettings {
        val safeStrokes = settings.strokes
            .takeLast(500)
            .map { stroke ->
                val safePoints = stroke.points
                    .take(2000)
                    .map { point ->
                        ManualBrushPoint(
                            x = sanitize01(point.x),
                            y = sanitize01(point.y),
                        )
                    }
                    .filter { it.x.isFinite() && it.y.isFinite() }
                ManualBrushStroke(
                    erase = stroke.erase,
                    size = sanitizeSize(stroke.size),
                    opacity = sanitize01(stroke.opacity),
                    hardness = sanitize01(stroke.hardness),
                    points = safePoints,
                )
            }
            .filter { it.points.isNotEmpty() }
        return ManualCutoutSettings(
            originalUri = settings.originalUri,
            strokes = safeStrokes,
            inverted = settings.inverted,
        )
    }

    private fun strengthAt(
        x: Float,
        y: Float,
        aspect: Float,
        points: List<ManualBrushPoint>,
        radius: Float,
        hardness: Float,
    ): Float {
        val px = x.toDouble()
        val py = (y / aspect).toDouble()
        var minDist = Double.MAX_VALUE

        if (points.size == 1) {
            val p = points[0]
            val sx = sanitize01(p.x).toDouble()
            val sy = (sanitize01(p.y) / aspect).toDouble()
            minDist = hypot(px - sx, py - sy)
        } else {
            for (i in 0 until points.size - 1) {
                val a = points[i]
                val b = points[i + 1]
                val ax = sanitize01(a.x).toDouble()
                val ay = (sanitize01(a.y) / aspect).toDouble()
                val bx = sanitize01(b.x).toDouble()
                val by = (sanitize01(b.y) / aspect).toDouble()
                val d = distanceToSegment(px, py, ax, ay, bx, by)
                if (d < minDist) minDist = d
                if (minDist == 0.0) break
            }
        }

        val r = radius.toDouble()
        val inner = r * hardness.toDouble()
        val outer = r
        if (minDist <= inner) return 1f
        if (minDist >= outer) return 0f
        val range = outer - inner
        if (range <= 0.0) return if (minDist <= outer) 1f else 0f
        val t = ((minDist - inner) / range).coerceIn(0.0, 1.0)
        val smooth = t * t * (3.0 - 2.0 * t)
        return (1.0 - smooth).toFloat().coerceIn(0f, 1f)
    }

    private fun distanceToSegment(
        px: Double,
        py: Double,
        ax: Double,
        ay: Double,
        bx: Double,
        by: Double,
    ): Double {
        val dx = bx - ax
        val dy = by - ay
        val lenSq = dx * dx + dy * dy
        if (lenSq <= 0.0 || !lenSq.isFinite()) {
            return hypot(px - ax, py - ay)
        }
        var t = ((px - ax) * dx + (py - ay) * dy) / lenSq
        if (!t.isFinite()) t = 0.0
        t = t.coerceIn(0.0, 1.0)
        val cx = ax + t * dx
        val cy = ay + t * dy
        return hypot(px - cx, py - cy)
    }

    private fun sanitize01(value: Float): Float {
        if (!value.isFinite()) return 0f
        return value.coerceIn(0f, 1f)
    }

    private fun sanitizeSize(value: Float): Float {
        if (!value.isFinite()) return 0.02f
        return value.coerceIn(0.001f, 1f)
    }

    // Kept for internal clarity; max/min retained for potential future falloff tuning.
    @Suppress("unused")
    private fun clampRange(v: Float, lo: Float, hi: Float): Float {
        return max(lo, min(hi, if (v.isFinite()) v else lo))
    }

    @Suppress("unused")
    private fun absSafe(v: Float): Float = abs(if (v.isFinite()) v else 0f)
}
