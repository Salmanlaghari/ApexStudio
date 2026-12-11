package com.apexstudio.app.domain.color

import com.apexstudio.app.domain.model.VideoAdjustments
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Deterministic histogram-based auto colour correction (round-2 colour
 * panel, 10 Dec 2026). No model, no network: sampled frame pixels are
 * reduced to [FrameColourStats], and the correction is plain arithmetic
 * toward neutral targets (mid-grey mean, healthy tonal spread, neutral
 * white balance, moderate saturation). The result is written into the
 * ordinary [VideoAdjustments] fields, so the user can keep tweaking
 * every value by hand in Customize afterwards, and preview/export render
 * it through the exact same grade chain as manual sliders.
 */
data class FrameColourStats(
    val meanLuma: Float,
    /** 5th-percentile luma (shadow point), 0..1. */
    val shadowLuma: Float,
    /** 95th-percentile luma (highlight point), 0..1. */
    val highlightLuma: Float,
    val meanRed: Float,
    val meanGreen: Float,
    val meanBlue: Float,
    /** Mean HSV-style saturation, 0..1. */
    val meanSaturation: Float,
    val sampleCount: Int
) {
    val tonalSpread: Float get() = (highlightLuma - shadowLuma).coerceIn(0f, 1f)
}

object AutoAdjust {

    /** Neutral targets the correction steers toward. */
    const val TARGET_MEAN_LUMA = 0.46f
    const val TARGET_SPREAD = 0.78f
    const val TARGET_SATURATION = 0.32f

    /**
     * Reduce ARGB pixels to colour statistics. [stride] subsamples so a
     * full frame stays cheap; non-finite/empty input yields null rather
     * than a fabricated correction.
     */
    fun statsFromPixels(pixels: IntArray, stride: Int = 1): FrameColourStats? {
        if (pixels.isEmpty()) return null
        val step = stride.coerceAtLeast(1)
        val histogram = IntArray(256)
        var count = 0
        var sumLuma = 0.0
        var sumR = 0.0
        var sumG = 0.0
        var sumB = 0.0
        var sumSat = 0.0
        var i = 0
        while (i < pixels.size) {
            val p = pixels[i]
            val r = ((p shr 16) and 0xFF) / 255f
            val g = ((p shr 8) and 0xFF) / 255f
            val b = (p and 0xFF) / 255f
            val luma = 0.2126f * r + 0.7152f * g + 0.0722f * b
            histogram[(luma * 255f).toInt().coerceIn(0, 255)]++
            sumLuma += luma
            sumR += r
            sumG += g
            sumB += b
            val max = maxOf(r, g, b)
            val min = minOf(r, g, b)
            sumSat += if (max <= 0f) 0f else (max - min) / max
            count++
            i += step
        }
        if (count == 0) return null
        fun percentile(fraction: Float): Float {
            val target = (count * fraction).toInt().coerceAtLeast(1)
            var seen = 0
            for (bin in 0..255) {
                seen += histogram[bin]
                if (seen >= target) return bin / 255f
            }
            return 1f
        }
        return FrameColourStats(
            meanLuma = (sumLuma / count).toFloat(),
            shadowLuma = percentile(0.05f),
            highlightLuma = percentile(0.95f),
            meanRed = (sumR / count).toFloat(),
            meanGreen = (sumG / count).toFloat(),
            meanBlue = (sumB / count).toFloat(),
            meanSaturation = (sumSat / count).toFloat(),
            sampleCount = count
        )
    }

    /** Merge stats from several sampled frames (weighted by sample count). */
    fun mergeStats(frames: List<FrameColourStats>): FrameColourStats? {
        val valid = frames.filter { it.sampleCount > 0 }
        if (valid.isEmpty()) return null
        val total = valid.sumOf { it.sampleCount }.toFloat()
        fun weighted(select: (FrameColourStats) -> Float) =
            valid.sumOf { (select(it) * it.sampleCount).toDouble() }.toFloat() / total
        return FrameColourStats(
            meanLuma = weighted { it.meanLuma },
            shadowLuma = weighted { it.shadowLuma },
            highlightLuma = weighted { it.highlightLuma },
            meanRed = weighted { it.meanRed },
            meanGreen = weighted { it.meanGreen },
            meanBlue = weighted { it.meanBlue },
            meanSaturation = weighted { it.meanSaturation },
            sampleCount = total.toInt()
        )
    }

    private fun clampDelta(value: Float, limit: Float): Float =
        if (value.isFinite()) value.coerceIn(-limit, limit) else 0f

    /**
     * Correction deltas for [stats], scaled by [strength] (0..1) and
     * added onto [base]. Every delta is clamped so a pathological frame
     * (all black, all white, single colour) can never produce an
     * extreme grade.
     */
    fun correction(
        base: VideoAdjustments,
        stats: FrameColourStats,
        strength: Float = 1f
    ): VideoAdjustments {
        val s = strength.coerceIn(0f, 1f)
        if (s == 0f || stats.sampleCount == 0) return base

        // Exposure/brightness: steer mean luma to target, split between
        // the two controls so neither saturates on its own. Gains are
        // deliberately decisive (Prince, 11 Dec: at 100% the old
        // correction was barely visible) — a frame already near the
        // targets still gets the visible floor lift below.
        val lumaError = TARGET_MEAN_LUMA - stats.meanLuma
        val exposureDelta = clampDelta(lumaError * 1.35f, 0.60f) * s
        val brightnessDelta = clampDelta(lumaError * 0.55f, 0.35f) * s

        // Contrast: widen a flat histogram, relax a crushed one, with
        // a visible floor so 100% strength always reads on screen.
        val spreadError = TARGET_SPREAD - stats.tonalSpread
        val contrastDelta = (clampDelta(spreadError * 0.85f, 0.45f) +
            if (stats.tonalSpread < 0.92f) 0.10f else 0f) * s

        // Shadows/highlights: lift buried shadows, pull near-clipped
        // highlights down (never push either the wrong way).
        val shadowsDelta = (clampDelta((0.10f - stats.shadowLuma) * 1.8f, 0.40f)
            .coerceAtLeast(0f) + 0.06f) * s
        val highlightsDelta = clampDelta((0.88f - stats.highlightLuma) * 1.8f, 0.40f)
            .coerceAtMost(0f) * s

        // White balance (grey-world): warm/cool from red-vs-blue means,
        // tint from green excess. Weak weight — grey-world is a hint,
        // not truth, on strongly coloured scenes.
        val warmError = stats.meanBlue - stats.meanRed
        val temperatureDelta = clampDelta(warmError * 1.3f, 0.45f) * s
        val greenExcess = stats.meanGreen - (stats.meanRed + stats.meanBlue) / 2f
        val tintDelta = clampDelta(-greenExcess * 1.3f, 0.40f) * s

        // Saturation: toward a vivid-but-sane mean, with a floor lift
        // unless the frame is already highly saturated.
        val satError = TARGET_SATURATION - stats.meanSaturation
        val saturationDelta = (clampDelta(satError * 1.1f, 0.45f) +
            if (stats.meanSaturation < 0.55f) 0.12f else 0f) * s
        val vibranceDelta = (clampDelta(satError * 0.7f, 0.35f) + 0.08f) * s

        return base.copy(
            exposure = (base.exposure + exposureDelta).coerceIn(-1f, 1f),
            brightness = (base.brightness + brightnessDelta).coerceIn(-1f, 1f),
            contrast = (base.contrast + contrastDelta).coerceIn(0.2f, 2f),
            shadows = (base.shadows + shadowsDelta).coerceIn(-1f, 1f),
            highlights = (base.highlights + highlightsDelta).coerceIn(-1f, 1f),
            temperature = (base.temperature + temperatureDelta).coerceIn(-1f, 1f),
            tint = (base.tint + tintDelta).coerceIn(-1f, 1f),
            saturation = (base.saturation + saturationDelta).coerceIn(0f, 2f),
            vibrance = (base.vibrance + vibranceDelta).coerceIn(-1f, 1f),
            // A touch of clarity/sharpness so the improvement reads
            // as detail, not only colour (preview = export chain).
            clarity = (base.clarity + 0.14f * s).coerceIn(-1f, 1f),
            sharpness = (base.sharpness + 0.10f * s).coerceIn(0f, 1f)
        )
    }

    /**
     * Auto Enhance = [correction] plus a clarity/contrast/sharpness
     * lift, all scaled by [strength] and left as ordinary adjustable
     * values. Deterministic combo — no model involved.
     */
    fun autoEnhance(
        base: VideoAdjustments,
        stats: FrameColourStats,
        strength: Float = 1f
    ): VideoAdjustments {
        val s = strength.coerceIn(0f, 1f)
        val corrected = correction(base, stats, s)
        if (s == 0f) return corrected
        return corrected.copy(
            clarity = (corrected.clarity + 0.30f * s).coerceIn(-1f, 1f),
            sharpness = (corrected.sharpness + 0.28f * s).coerceIn(0f, 1f),
            contrast = (corrected.contrast + 0.12f * s).coerceIn(0.2f, 2f),
            saturation = (corrected.saturation + 0.12f * s).coerceIn(0f, 2f),
            denoise = (corrected.denoise + 0.15f * s).coerceIn(0f, 1f)
        )
    }

    /**
     * Colour match: steer [target] statistics toward [reference]
     * statistics (mean luma, tonal spread, white balance, saturation).
     * Same clamped-delta discipline as [correction].
     */
    fun colourMatch(
        base: VideoAdjustments,
        target: FrameColourStats,
        reference: FrameColourStats,
        strength: Float = 1f
    ): VideoAdjustments {
        val s = strength.coerceIn(0f, 1f)
        if (s == 0f || target.sampleCount == 0 || reference.sampleCount == 0) return base
        val lumaError = reference.meanLuma - target.meanLuma
        val spreadRatio = if (target.tonalSpread > 0.05f) {
            sqrt((reference.tonalSpread / target.tonalSpread).toDouble()).toFloat() - 1f
        } else 0f
        val warmError = (reference.meanRed - reference.meanBlue) -
            (target.meanRed - target.meanBlue)
        val greenError = (reference.meanGreen - (reference.meanRed + reference.meanBlue) / 2f) -
            (target.meanGreen - (target.meanRed + target.meanBlue) / 2f)
        val satError = reference.meanSaturation - target.meanSaturation
        return base.copy(
            exposure = (base.exposure + clampDelta(lumaError * 0.9f, 0.45f) * s).coerceIn(-1f, 1f),
            brightness = (base.brightness + clampDelta(lumaError * 0.35f, 0.25f) * s).coerceIn(-1f, 1f),
            contrast = (base.contrast + clampDelta(spreadRatio * 0.6f, 0.35f) * s).coerceIn(0.2f, 2f),
            temperature = (base.temperature + clampDelta(warmError * 0.9f, 0.35f) * s).coerceIn(-1f, 1f),
            tint = (base.tint + clampDelta(greenError * 0.9f, 0.30f) * s).coerceIn(-1f, 1f),
            saturation = (base.saturation + clampDelta(satError * 0.7f, 0.35f) * s).coerceIn(0f, 2f)
        )
    }

    /** True when two stat sets are close enough that a match is a no-op. */
    fun statsClose(a: FrameColourStats, b: FrameColourStats): Boolean =
        abs(a.meanLuma - b.meanLuma) < 0.01f &&
            abs(a.meanRed - b.meanRed) < 0.01f &&
            abs(a.meanGreen - b.meanGreen) < 0.01f &&
            abs(a.meanBlue - b.meanBlue) < 0.01f
}
