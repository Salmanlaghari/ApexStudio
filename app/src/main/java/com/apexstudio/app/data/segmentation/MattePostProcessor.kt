package com.apexstudio.app.data.segmentation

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
 * keying tools feel consistent; PR-C turns the band edges into the
 * per-clip feather controls.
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

    /** Hermite smoothstep of [confidence] across [ALPHA_LOW]..[ALPHA_HIGH]. */
    fun alphaForConfidence(confidence: Float): Float {
        val c = confidence.coerceIn(0f, 1f)
        if (c <= ALPHA_LOW) return 0f
        if (c >= ALPHA_HIGH) return 1f
        val t = (c - ALPHA_LOW) / (ALPHA_HIGH - ALPHA_LOW)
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
     * RGB is kept (not zeroed) so a later composite can still use it
     * for edge colour if PR-C spill handling wants it.
     */
    fun applyMatteToPixels(
        argbPixels: IntArray,
        width: Int,
        height: Int,
        confidence: FloatArray,
        maskWidth: Int,
        maskHeight: Int
    ): IntArray {
        require(width > 0 && height > 0 && argbPixels.size == width * height) {
            "Pixel buffer does not match its dimensions"
        }
        val out = IntArray(argbPixels.size)
        for (y in 0 until height) {
            val v = (y + 0.5f) / height
            for (x in 0 until width) {
                val u = (x + 0.5f) / width
                val alpha = alphaForConfidence(sampleBilinear(confidence, maskWidth, maskHeight, u, v))
                val i = y * width + x
                val a = (alpha * 255f).toInt().coerceIn(0, 255)
                out[i] = (a shl 24) or (argbPixels[i] and 0x00FFFFFF)
            }
        }
        return out
    }
}
