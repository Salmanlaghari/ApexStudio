package com.apexstudio.app.data.mask

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Pure mask math for CapCut-like mask tools.
 *
 * All functions are pure and allocation-light so they can run in a shader
 * / AGSL / existing GPU path with no per-pixel CPU loops in the preview
 * hot path. The UI layer translates slider values (size/position/rotation/
 * feather/invert) into these parameters.
 *
 * Mask alpha is in [0,1]: 1 = keep (visible), 0 = cut out (transparent).
 */
object MaskMath {

    /** A mask definition produced from the mask tool UI. */
    data class MaskParams(
        /** rectangle / ellipse / linear / radial / heart / star */
        val shape: MaskShape = MaskShape.Rectangle,
        /** Normalised centre of the mask (0..1). */
        val centerX: Float = 0.5f,
        val centerY: Float = 0.5f,
        /** Normalised size (width/height fraction of frame, 0..1). */
        val sizeX: Float = 0.6f,
        val sizeY: Float = 0.6f,
        /** Rotation in degrees. */
        val rotationDeg: Float = 0f,
        /** Feather (soft edge) in normalised units, 0 = hard edge. */
        val feather: Float = 0.05f,
        /** Invert: 1 = keep the outside, cut the inside. */
        val invert: Boolean = false
    ) {
        fun sanitized(): MaskParams = copy(
            centerX = centerX.coerceIn(0f, 1f),
            centerY = centerY.coerceIn(0f, 1f),
            sizeX = sizeX.coerceIn(0.01f, 1f).coerceAtLeast(0.01f),
            sizeY = sizeY.coerceIn(0.01f, 1f).coerceAtLeast(0.01f),
            rotationDeg = ((rotationDeg % 360f) + 360f) % 360f,
            feather = feather.coerceIn(0f, 1f)
        )
    }

    enum class MaskShape { Rectangle, Ellipse, Linear, Radial, Heart, Star }

    /** Signed-distance to a centred axis-aligned box of half-size (w,h). */
    private fun boxSdf(px: Float, py: Float, w: Float, h: Float): Float {
        val dx = abs(px) - w
        val dy = abs(py) - h
        val outside = sqrt(max(dx, 0f).pow(2) + max(dy, 0f).pow(2))
        val inside = min(max(dx, dy), 0f)
        return outside + inside
    }

    /** Signed-distance to a centred ellipse of radii (rx, ry). */
    private fun ellipseSdf(px: Float, py: Float, rx: Float, ry: Float): Float {
        // Approximate ellipse SDF (good enough for mask alpha).
        val l = (px * px) / (rx * rx + 1e-6f) + (py * py) / (ry * ry + 1e-6f)
        val boundary = sqrt(l)
        val inside = if (l <= 1f) -1f else 1f
        // Distance approx: scale radial distance by boundary-ness.
        return (boundary - 1f) * min(max(rx, ry), 1f) * inside
    }

    /** Signed-distance to a linear gradient mask (keeps left side). */
    private fun linearSdf(px: Float, _py: Float, halfW: Float): Float = halfW - abs(px)

    /** Signed-distance to a radial gradient mask (keeps centre). */
    private fun radialSdf(px: Float, py: Float, halfW: Float, halfH: Float): Float =
        min(halfW, halfH) - sqrt(px * px + py * py)

    /** Signed-distance to a heart shape (centred, normalised). */
    private fun heartSdf(px: Float, py: Float): Float {
        // Implicit heart: (x^2 + y^2 - 1)^3 - x^2 y^3 <= 0
        val f = (px * px + py * py - 1f).pow(3) - px * px * py.pow(3)
        return f
    }

    /** Signed-distance to a 5-point star (centred, normalised). */
    private fun starSdf(px: Float, py: Float, points: Int = 5): Float {
        val r = 0.5f
        val innerR = 0.2f
        val pi = PI.toFloat()
        var angle = -pi / 2f
        val step = pi / points
        val lastAngle = angle + (points * 2 - 1) * step
        var sx = cos(lastAngle) * innerR
        var sy = sin(lastAngle) * innerR
        var minDist = Float.MAX_VALUE
        var inside = false
        for (i in 0 until points * 2) {
            val rad = if (i % 2 == 0) r else innerR
            val nx = cos(angle) * rad
            val ny = sin(angle) * rad
            minDist = min(minDist, pointLineDist(px, py, sx, sy, nx, ny))
            if ((sy > py) != (ny > py) &&
                px < (nx - sx) * (py - sy) / (ny - sy) + sx
            ) inside = !inside
            sx = nx
            sy = ny
            angle += step
        }
        return if (inside) -minDist else minDist
    }

    private fun pointLineDist(px: Float, py: Float, x1: Float, y1: Float, x2: Float, y2: Float): Float {
        val l2 = (x2 - x1).pow(2) + (y2 - y1).pow(2)
        if (l2 == 0f) return sqrt((px - x1).pow(2) + (py - y1).pow(2))
        var t = ((px - x1) * (x2 - x1) + (py - y1) * (y2 - y1)) / l2
        t = t.coerceIn(0f, 1f)
        return sqrt((px - (x1 + t * (x2 - x1))).pow(2) + (py - (y1 + t * (y2 - y1))).pow(2))
    }

    /**
     * Raw signed distance (negative = inside, positive = outside) for the
     * mask shape at normalised pixel (px, py) in [-1,1] centred space.
     */
    private fun signedDistance(params: MaskParams, px: Float, py: Float): Float {
        val s = params.sanitized()
        val rx = s.sizeX / 2f
        val ry = s.sizeY / 2f
        // Apply rotation inversely to the sample point (rotate point into
        // the unrotated shape frame).
        val pi = PI.toFloat()
        val rad = s.rotationDeg * pi / 180f
        val cr = cos(rad)
        val sr = sin(rad)
        val rx_ = px * cr + py * sr
        val ry_ = -px * sr + py * cr
        return when (s.shape) {
            MaskShape.Rectangle -> boxSdf(rx_, ry_, rx, ry)
            MaskShape.Ellipse -> ellipseSdf(rx_, ry_, rx, ry)
            MaskShape.Linear -> linearSdf(rx_, ry_, rx)
            MaskShape.Radial -> radialSdf(rx_, ry_, rx, ry)
            MaskShape.Heart -> heartSdf(rx_, ry_)
            MaskShape.Star -> starSdf(rx_, ry_)
        }
    }

    /**
     * Mask alpha in [0,1] at normalised frame coordinate (nx, ny) in [0,1].
     * 1 = keep, 0 = cut. Feather softens the edge; invert flips it.
     */
    fun maskAlpha(params: MaskParams, nx: Float, ny: Float): Float {
        val s = params.sanitized()
        val pi = PI.toFloat()
        // Map normalised frame coord [0,1] -> centred [-1,1] and scale to shape.
        val px = (nx - s.centerX) * 2f / s.sizeX.coerceAtLeast(0.01f)
        val py = (ny - s.centerY) * 2f / s.sizeY.coerceAtLeast(0.01f)
        val d = signedDistance(s, px, py)
        val rx = s.sizeX / 2f
        val ry = s.sizeY / 2f
        // Feather: smoothstep around the edge, scaled to mask half-size.
        val edge = max(rx, ry) * s.feather.coerceIn(0f, 1f)
        val alpha = when {
            d <= -edge -> 1f                      // deep inside
            d >= edge -> 0f                       // deep outside
            else -> 0.5f * (1.0f + cos((d + edge) * pi / max(edge * 2f, 1e-6f))) // smooth falloff
        }
        return if (s.invert) 1f - alpha else alpha
    }
}
