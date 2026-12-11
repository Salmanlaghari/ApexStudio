package com.apexstudio.app.data.segmentation

import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Pure matte math for background removal — no Android types, so the
 * whole pipeline is covered by JVM unit tests.
 *
 * Pipeline: model confidence (model resolution) → temporal EMA
 * smoothing → bilinear upscale to the working frame size →
 * confidence→alpha smoothstep → alpha applied to the frame's ARGB
 * pixels, producing a cutout whose background pixels are transparent.
 *
 * The smoothstep band mirrors the convention already used by
 * ChromaKeyProcessor and MediaPipePortraitEffects (0.35..0.65) so the
 * keying tools feel consistent. PR-C turns the band edges into the
 * per-clip feather control (see [featherBand]) and adds optional
 * spill suppression on edge pixels (see [applyMatteToPixels]).
 */
object MattePostProcessor {

    /** Confidence at/below this is fully background (alpha 0). */
    const val ALPHA_LOW = 0.35f

    /** Confidence at/above this is fully person (alpha 1). */
    const val ALPHA_HIGH = 0.65f

    /**
     * EMA weight for the newest mask: smoothed = prev + K*(new - prev).
     * At the preview cadence (~8 grabs/sec) 0.35 tracks a moving
     * subject while suppressing per-frame mask shimmer.
     */
    const val TEMPORAL_K = 0.35f

    /**
     * A playhead jump larger than this (ms) means the previous mask
     * belongs to a different part of the clip: temporal state resets.
     * Also covers scrubbing and clip switches handled by the caller.
     */
    const val TEMPORAL_RESET_GAP_MS = 500L

    /**
     * Feather value (nominal px) whose band is exactly the legacy
     * [ALPHA_LOW]..[ALPHA_HIGH] band. Matches the default of
     * BackgroundRemovalSettings.featherPx — keep the two in sync.
     */
    const val DEFAULT_FEATHER_PX = 6f

    /** Largest supported feather value; its band is clamped to 0.02..0.98. */
    const val MAX_FEATHER_PX = 24f

    /**
     * Tolerance for treating a feather value as the default (see
     * [featherBand]). 0.0001 is far larger than any float error from
     * slider/JSON round-trips (~1e-7 at this magnitude) and far
     * smaller than the least meaningful feather difference (0.01 px
     * shifts the band edge by 0.00025), so only true defaults match.
     */
    const val FEATHER_DEFAULT_TOLERANCE = 0.0001f

    /**
     * Strongest luminance pull spill suppression can apply: at
     * spill = 1 (slider 100%) and alpha = 0.5 the pull factor peaks
     * at this value, NOT at 1.0. Deliberate: full desaturation would
     * grey out genuine foreground colour at edges (skin, saturated
     * clothing), so 100% on the slider means "strongest safe
     * suppression", not "make edge pixels grey".
     */
    const val SPILL_MAX_EFFECT = 0.85f

    /**
     * Maps a feather value to the confidence band (low, high) centred
     * on 0.5: halfWidth = featherPx / 40, clamped to 0.01..0.48 so the
     * band never degenerates (divide-by-zero) and never quite swallows
     * the full 0..1 range. The scale puts slider travel in display-px
     * terms: a confidence transition spans ~2 mask cells at 256px,
     * i.e. ~15 display px at 1080p for the default band, and 40px of
     * feather ≡ the full 0..1 confidence width. A value within
     * tolerance of the default returns the exact legacy constants,
     * bit-for-bit (tolerance, not exact equality, so a computed or
     * hand-edited 5.9999995 still lands on the legacy band).
     */
    fun featherBand(featherPx: Float): Pair<Float, Float> {
        if (featherPx.isFinite() && abs(featherPx - DEFAULT_FEATHER_PX) < FEATHER_DEFAULT_TOLERANCE) {
            return ALPHA_LOW to ALPHA_HIGH
        }
        val safe = if (featherPx.isFinite()) featherPx else DEFAULT_FEATHER_PX
        val halfWidth = (safe / 40f).coerceIn(0.01f, 0.48f)
        return (0.5f - halfWidth) to (0.5f + halfWidth)
    }

    /** Hermite smoothstep of [confidence] across [ALPHA_LOW]..[ALPHA_HIGH]. */
    fun alphaForConfidence(confidence: Float): Float =
        alphaForConfidence(confidence, ALPHA_LOW, ALPHA_HIGH)

    /** Hermite smoothstep of [confidence] across the [low]..[high] band. */
    fun alphaForConfidence(confidence: Float, low: Float, high: Float): Float {
        val c = confidence.coerceIn(0f, 1f)
        if (c <= low) return 0f
        if (c >= high) return 1f
        val t = (c - low) / (high - low)
        return t * t * (3f - 2f * t)
    }

    /**
     * One EMA step. Returns a NEW array; [previous] is never mutated.
     * A null or size-mismatched [previous] (first frame, resolution
     * change) passes [current] through as a copy — that is the reset.
     */
    fun smoothTemporal(previous: FloatArray?, current: FloatArray, k: Float = TEMPORAL_K): FloatArray {
        if (previous == null || previous.size != current.size) return current.copyOf()
        val weight = k.coerceIn(0f, 1f)
        return FloatArray(current.size) { i -> previous[i] + weight * (current[i] - previous[i]) }
    }

    /** True when the gap between two segmented timestamps forces an EMA reset. */
    fun shouldResetTemporal(previousTimestampMs: Long?, currentTimestampMs: Long): Boolean {
        if (previousTimestampMs == null) return true
        val gap = currentTimestampMs - previousTimestampMs
        return gap < 0L || gap > TEMPORAL_RESET_GAP_MS
    }

    /**
     * Bilinear sample of a row-major mask at a normalised position.
     * Uses the align-corners=false (pixel-centre) mapping that
     * MediaPipePortraitEffects.composite already uses in this app, so
     * the preview matte aligns with the portrait-effects output.
     */
    fun sampleBilinear(mask: FloatArray, maskWidth: Int, maskHeight: Int, u: Float, v: Float): Float {
        require(maskWidth > 0 && maskHeight > 0 && mask.size == maskWidth * maskHeight) {
            "Mask buffer does not match its dimensions"
        }
        val mx = (u.coerceIn(0f, 1f) * maskWidth - 0.5f)
            .coerceIn(0f, (maskWidth - 1).toFloat())
        val my = (v.coerceIn(0f, 1f) * maskHeight - 0.5f)
            .coerceIn(0f, (maskHeight - 1).toFloat())
        val x0 = mx.toInt()
        val y0 = my.toInt()
        val x1 = minOf(x0 + 1, maskWidth - 1)
        val y1 = minOf(y0 + 1, maskHeight - 1)
        val fx = mx - x0
        val fy = my - y0
        val a = mask[y0 * maskWidth + x0]
        val b = mask[y0 * maskWidth + x1]
        val c = mask[y1 * maskWidth + x0]
        val d = mask[y1 * maskWidth + x1]
        return (a * (1f - fx) + b * fx) * (1f - fy) + (c * (1f - fx) + d * fx) * fy
    }

    /**
     * Applies the mask to [argbPixels] (row-major ARGB, length ==
     * [width]*[height]) and returns a NEW pixel array whose alpha
     * channel is the matte and whose RGB is the source pixel
     * unchanged. Background pixels become fully transparent; their
     * RGB is kept (not zeroed) so a later composite can still use it.
     *
     * PR-C edge controls (both default to the pre-PR-C behaviour, so
     * existing callers are unaffected):
     * - [featherPx] widens/narrows the confidence→alpha band via
     *   [featherBand]; the default reproduces the legacy band exactly.
     * - [spillSuppression] (0..1) reduces background colour spill on
     *   semi-transparent edge pixels: there is no known background
     *   colour for a segmentation matte, so spill is treated as excess
     *   saturation localised at the edge — pixels with 0 < alpha < 1
     *   are pulled toward their own luminance by
     *   spill × edgeFactor × [SPILL_MAX_EFFECT], where edgeFactor =
     *   4α(1−α) peaks at α = 0.5 and vanishes at opaque/transparent.
     *   Opaque pixels are trusted foreground and never touched;
     *   transparent pixels keep their RGB (compositing discards it
     *   anyway). The [SPILL_MAX_EFFECT] cap means even full
     *   suppression never fully desaturates an edge.
     */
    fun applyMatteToPixels(
        argbPixels: IntArray,
        width: Int,
        height: Int,
        confidence: FloatArray,
        maskWidth: Int,
        maskHeight: Int,
        featherPx: Float = DEFAULT_FEATHER_PX,
        spillSuppression: Float = 0f
    ): IntArray {
        require(width > 0 && height > 0 && argbPixels.size == width * height) {
            "Pixel buffer does not match its dimensions"
        }
        require(maskWidth > 0 && maskHeight > 0 && confidence.size == maskWidth * maskHeight) {
            "Mask buffer does not match its dimensions"
        }
        val (bandLow, bandHigh) = featherBand(featherPx)
        val spill = if (spillSuppression.isFinite()) spillSuppression.coerceIn(0f, 1f) else 0f
        val out = IntArray(argbPixels.size)
        // Bilinear column mapping is identical for every row: compute
        // it once instead of per pixel. The math below is exactly
        // sampleBilinear's (pixel-centre mapping, clamped edges) —
        // hoisted because this loop runs per preview frame and per
        // exported frame at full resolution, where the old
        // per-pixel require()/division cost real time.
        val colX0 = IntArray(width)
        val colX1 = IntArray(width)
        val colFx = FloatArray(width)
        for (x in 0 until width) {
            val u = (x + 0.5f) / width
            val mx = (u.coerceIn(0f, 1f) * maskWidth - 0.5f)
                .coerceIn(0f, (maskWidth - 1).toFloat())
            val x0 = mx.toInt()
            colX0[x] = x0
            colX1[x] = minOf(x0 + 1, maskWidth - 1)
            colFx[x] = mx - x0
        }
        for (y in 0 until height) {
            val v = (y + 0.5f) / height
            val my = (v.coerceIn(0f, 1f) * maskHeight - 0.5f)
                .coerceIn(0f, (maskHeight - 1).toFloat())
            val y0 = my.toInt()
            val y1 = minOf(y0 + 1, maskHeight - 1)
            val fy = my - y0
            val row0 = y0 * maskWidth
            val row1 = y1 * maskWidth
            for (x in 0 until width) {
                val fx = colFx[x]
                val a00 = confidence[row0 + colX0[x]]
                val b00 = confidence[row0 + colX1[x]]
                val c00 = confidence[row1 + colX0[x]]
                val d00 = confidence[row1 + colX1[x]]
                val sampled = (a00 * (1f - fx) + b00 * fx) * (1f - fy) +
                    (c00 * (1f - fx) + d00 * fx) * fy
                val alpha = alphaForConfidence(sampled, bandLow, bandHigh)
                val i = y * width + x
                val a = (alpha * 255f).toInt().coerceIn(0, 255)
                val src = argbPixels[i]
                out[i] = if (spill > 0f && alpha > 0f && alpha < 1f) {
                    val r = (src ushr 16) and 0xFF
                    val g = (src ushr 8) and 0xFF
                    val b = src and 0xFF
                    val edgeFactor = 4f * alpha * (1f - alpha)
                    val s = spill * edgeFactor * SPILL_MAX_EFFECT
                    val luma = 0.2126f * r + 0.7152f * g + 0.0722f * b // Rec. 709 luma weights
                    val nr = (r + s * (luma - r)).roundToInt().coerceIn(0, 255)
                    val ng = (g + s * (luma - g)).roundToInt().coerceIn(0, 255)
                    val nb = (b + s * (luma - b)).roundToInt().coerceIn(0, 255)
                    (a shl 24) or (nr shl 16) or (ng shl 8) or nb
                } else {
                    (a shl 24) or (src and 0x00FFFFFF)
                }
            }
        }
        return out
    }
}
