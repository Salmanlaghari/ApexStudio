package com.apexstudio.app.data.text

import kotlin.math.cos
import kotlin.math.sin

/**
 * Single source of truth for text-style geometry, shared by the sprite
 * renderer ([TextSpriteRenderer] — editor preview bitmap AND export
 * bake) and the interactive Compose preview
 * ([com.apexstudio.app.ui.screens.editor.AnimatedTextOverlayView]),
 * so a style can never look different in preview vs. the exported MP4.
 *
 * Pure Kotlin (no Android types) so the math is unit-testable on the
 * JVM. All fractions are of the frame height unless stated otherwise,
 * matching the renderer's historical constants: at the
 * [com.apexstudio.app.domain.model.TextOverlay] field defaults every
 * function reproduces the legacy fixed values exactly.
 */
object TextStyleMath {

    /** Legacy stroke width as a fraction of frame height. */
    const val STROKE_FRACTION = 0.008f

    /** Legacy shadow blur radius as a fraction of frame height. */
    const val SHADOW_RADIUS_FRACTION = 0.015f

    /**
     * Legacy shadow offset magnitude as a fraction of frame height.
     * The legacy offset was dx = dy = 0.004, i.e. a magnitude of
     * sqrt(2) * 0.004 at 45 degrees.
     */
    const val SHADOW_DISTANCE_FRACTION = 0.005657f

    /** Glow blur radius as a fraction of frame height (before scale). */
    const val GLOW_RADIUS_FRACTION = 0.022f

    /** Legacy pill horizontal padding as a fraction of frame WIDTH. */
    const val PILL_PAD_FRACTION_X = 0.012f

    /** Legacy pill vertical padding as a fraction of frame height. */
    const val PILL_PAD_FRACTION_Y = 0.008f

    /** Legacy pill corner radius as a fraction of frame height. */
    const val PILL_RADIUS_FRACTION = 0.012f

    /** Minimum rendered stroke width, matching the legacy floor. */
    const val MIN_STROKE_PX = 2f

    fun strokeWidthPx(frameHeightPx: Float, scale: Float): Float =
        (STROKE_FRACTION * frameHeightPx * scale.coerceIn(0f, 4f))
            .coerceAtLeast(if (scale > 0f) MIN_STROKE_PX else 0f)

    fun shadowRadiusPx(frameHeightPx: Float, blurScale: Float): Float =
        SHADOW_RADIUS_FRACTION * frameHeightPx * blurScale.coerceAtLeast(0f)

    fun glowRadiusPx(frameHeightPx: Float, blurScale: Float): Float =
        GLOW_RADIUS_FRACTION * frameHeightPx * blurScale.coerceAtLeast(0f)

    /**
     * Shadow offset (dx, dy) in px for [angleDeg] (0 = east, 90 =
     * south, clockwise in Android's y-down coordinate space). At the
     * defaults (45, 1) this returns (0.004 * H, 0.004 * H) — the legacy
     * fixed offset.
     */
    fun shadowOffsetPx(frameHeightPx: Float, angleDeg: Float, distanceScale: Float): Pair<Float, Float> {
        val radians = Math.toRadians(angleDeg.toDouble())
        val distance = SHADOW_DISTANCE_FRACTION * frameHeightPx * distanceScale.coerceAtLeast(0f)
        return Pair(
            (distance * cos(radians)).toFloat(),
            (distance * sin(radians)).toFloat()
        )
    }

    fun pillPadXPx(frameWidthPx: Float, paddingScale: Float): Float =
        PILL_PAD_FRACTION_X * frameWidthPx * paddingScale.coerceAtLeast(0f)

    fun pillPadYPx(frameHeightPx: Float, paddingScale: Float): Float =
        PILL_PAD_FRACTION_Y * frameHeightPx * paddingScale.coerceAtLeast(0f)

    fun pillRadiusPx(frameHeightPx: Float, radiusScale: Float): Float =
        PILL_RADIUS_FRACTION * frameHeightPx * radiusScale.coerceAtLeast(0f)
}
