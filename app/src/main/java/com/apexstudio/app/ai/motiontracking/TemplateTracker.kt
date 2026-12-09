package com.apexstudio.app.ai.motiontracking

import kotlin.math.sqrt

/**
 * Pure-Kotlin template tracker over grayscale luminance planes. The template is a patch cut
 * from the seed frame; each subsequent frame is searched in a window around the predicted
 * centre with normalised cross-correlation (NCC). Coarse pass at step 2, refinement at step 1.
 * No Android types: bitmaps are converted by [luminanceOf] callers in the analyzer.
 */
class TemplateTracker(
    val template: FloatArray,
    val templateWidth: Int,
    val templateHeight: Int,
) {
    init {
        require(templateWidth > 0 && templateHeight > 0) { "Template must have positive size." }
        require(template.size == templateWidth * templateHeight) { "Template size mismatch." }
    }

    private val templateMean: Float = template.average().toFloat()
    private val templateEnergy: Float = run {
        var sum = 0.0
        for (v in template) {
            val d = v - templateMean
            sum += d * d
        }
        sqrt(sum).toFloat()
    }

    /** Luminance standard deviation of the template patch; near-zero means a flat, untrackable patch. */
    val templateStdDev: Float
        get() = if (template.isEmpty()) 0f else templateEnergy / sqrt(template.size.toFloat())

    /**
     * Search [frame] for the template near ([predictedCx], [predictedCy]) within [radiusPx].
     * Returns the best centre (pixel coords) and its NCC score, or null when the best score is
     * below [threshold] or the template energy is degenerate.
     */
    fun search(
        frame: FloatArray,
        frameWidth: Int,
        frameHeight: Int,
        predictedCx: Float,
        predictedCy: Float,
        radiusPx: Int,
        threshold: Float,
    ): Pair<Pair<Float, Float>, Float>? {
        require(frame.size == frameWidth * frameHeight) { "Frame size mismatch." }
        require(radiusPx >= 0) { "Search radius must be non-negative." }
        if (templateEnergy <= 0f) return null
        val halfW = templateWidth / 2
        val halfH = templateHeight / 2
        val centreX = predictedCx.toInt().coerceIn(halfW, frameWidth - templateWidth + halfW)
        val centreY = predictedCy.toInt().coerceIn(halfH, frameHeight - templateHeight + halfH)
        val minX = (centreX - radiusPx).coerceAtLeast(0)
        val maxX = (centreX + radiusPx).coerceAtMost(frameWidth - templateWidth)
        val minY = (centreY - radiusPx).coerceAtLeast(0)
        val maxY = (centreY + radiusPx).coerceAtMost(frameHeight - templateHeight)
        if (minX > maxX || minY > maxY) return null

        var bestX = -1
        var bestY = -1
        var bestScore = Float.NEGATIVE_INFINITY

        fun scan(xRange: IntProgression, yRange: IntProgression) {
            for (y in yRange) {
                for (x in xRange) {
                    val s = nccAt(frame, frameWidth, x, y)
                    if (s > bestScore) {
                        bestScore = s
                        bestX = x
                        bestY = y
                    }
                }
            }
        }

        scan(minX..maxX step 2, minY..maxY step 2)
        if (bestX >= 0) {
            val rx = maxOf(minX, bestX - 1)..minOf(maxX, bestX + 1)
            val ry = maxOf(minY, bestY - 1)..minOf(maxY, bestY + 1)
            scan(rx, ry)
        }
        if (bestX < 0 || bestScore < threshold) return null
        return (bestX + templateWidth / 2f) to (bestY + templateHeight / 2f) to bestScore
    }

    private fun nccAt(frame: FloatArray, frameWidth: Int, originX: Int, originY: Int): Float {
        var patchSum = 0.0
        for (ty in 0 until templateHeight) {
            val rowStart = (originY + ty) * frameWidth + originX
            for (tx in 0 until templateWidth) {
                patchSum += frame[rowStart + tx]
            }
        }
        val patchMean = (patchSum / template.size).toFloat()
        var numerator = 0.0
        var patchEnergySum = 0.0
        for (ty in 0 until templateHeight) {
            val frameRow = (originY + ty) * frameWidth + originX
            val templateRow = ty * templateWidth
            for (tx in 0 until templateWidth) {
                val p = frame[frameRow + tx] - patchMean
                numerator += p * (template[templateRow + tx] - templateMean)
                patchEnergySum += p * p
            }
        }
        val patchEnergy = sqrt(patchEnergySum).toFloat()
        if (patchEnergy <= 0f) return 0f
        return (numerator / (templateEnergy * patchEnergy)).toFloat()
    }

    companion object {
        /** Extract the patch under [box] (normalised) from a luminance plane, capped at [maxSide] px. */
        fun extractTemplate(
            luminance: FloatArray,
            frameWidth: Int,
            frameHeight: Int,
            box: TrackBoxF,
            maxSide: Int = 96,
        ): TemplateTracker {
            val x0 = (box.left * frameWidth).toInt().coerceIn(0, frameWidth - 1)
            val y0 = (box.top * frameHeight).toInt().coerceIn(0, frameHeight - 1)
            val x1 = (box.right * frameWidth).toInt().coerceIn(x0 + 1, frameWidth)
            val y1 = (box.bottom * frameHeight).toInt().coerceIn(y0 + 1, frameHeight)
            var w = x1 - x0
            var h = y1 - y0
            // Downsample by an integer stride when the patch is large, to bound NCC cost.
            var stride = 1
            while (w / stride > maxSide || h / stride > maxSide) stride++
            w /= stride
            h /= stride
            val out = FloatArray(w * h)
            for (y in 0 until h) {
                for (x in 0 until w) {
                    out[y * w + x] = luminance[(y0 + y * stride) * frameWidth + (x0 + x * stride)]
                }
            }
            return TemplateTracker(out, w, h)
        }

        /** Convert ARGB pixels to a 0..1 luminance plane (Rec. 601). */
        fun luminanceOf(argb: IntArray): FloatArray {
            val out = FloatArray(argb.size)
            for (i in argb.indices) {
                val px = argb[i]
                val r = (px shr 16) and 0xFF
                val g = (px shr 8) and 0xFF
                val b = px and 0xFF
                out[i] = (0.299f * r + 0.587f * g + 0.114f * b) / 255f
            }
            return out
        }
    }
}
