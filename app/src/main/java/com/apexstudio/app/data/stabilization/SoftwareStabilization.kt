package com.apexstudio.app.data.stabilization

import kotlin.math.abs

/**
 * Software (frame-analysis) stabilization for videos without gyro
 * metadata (Prince, 19 Dec 2026: "gyro ke bagair software
 * stabilization wala option do taake har video par chale").
 *
 * Pure math, no Android types: the Android analyzer feeds downscaled
 * grayscale frames in, this estimates inter-frame translation by
 * full-frame block matching (sum of absolute differences over a
 * search window), accumulates the camera path, smooths it with the
 * same window the gyro path uses, and emits the same
 * [StabilizationTrack] the gyro path emits — so preview and export
 * share the existing StabilizationGlEffect shader unchanged.
 *
 * Honest limits: translation only (no roll/rotation correction),
 * global motion only (a large moving subject can bias the estimate),
 * and the same 10-15% auto-zoom crop as gyro stabilization.
 */

/** One downscaled grayscale frame. [pixels] are 0..255, row-major. */
data class GrayFrame(
    val sourceTimeMs: Long,
    val width: Int,
    val height: Int,
    val pixels: FloatArray
) {
    override fun equals(other: Any?): Boolean =
        other is GrayFrame && sourceTimeMs == other.sourceTimeMs &&
            width == other.width && height == other.height &&
            pixels.contentEquals(other.pixels)

    override fun hashCode(): Int =
        31 * (31 * (31 * sourceTimeMs.hashCode() + width) + height) +
            pixels.contentHashCode()
}

/** Content shift of one frame relative to the previous, in pixels. */
data class FrameTranslation(val dxPx: Float, val dyPx: Float)

/** Cumulative content position at one timestamp, frame fractions. */
data class SoftwarePathSample(
    val sourceTimeMs: Long,
    val x: Float,
    val y: Float
)

object SoftwareStabilization {

    const val FRAME_WIDTH = 96
    const val FRAME_HEIGHT = 54
    const val SEARCH_RADIUS_PX = 6
    const val MAX_FRAMES = 240
    const val MIN_SAMPLE_INTERVAL_MS = 100L
    /** Frames with less luma spread than this carry no motion signal. */
    const val MIN_LUMA_STDDEV = 4f

    /**
     * Estimates how far the picture content moved from [prev] to
     * [curr] (positive dx = content moved right). Returns null when
     * either frame has too little texture (black/flat) to trust.
     */
    fun estimateTranslation(
        prev: GrayFrame,
        curr: GrayFrame,
        searchRadiusPx: Int = SEARCH_RADIUS_PX
    ): FrameTranslation? {
        if (prev.width != curr.width || prev.height != curr.height) return null
        val w = prev.width
        val h = prev.height
        if (w <= searchRadiusPx * 2 + 2 || h <= searchRadiusPx * 2 + 2) return null
        if (prev.pixels.size != w * h || curr.pixels.size != w * h) return null
        if (lumaStdDev(prev.pixels) < MIN_LUMA_STDDEV ||
            lumaStdDev(curr.pixels) < MIN_LUMA_STDDEV
        ) return null

        var bestDx = 0
        var bestDy = 0
        var bestSad = Float.MAX_VALUE
        // Compare over the inset region both frames share for every
        // candidate shift, so scores are comparable across shifts.
        val x0 = searchRadiusPx
        val x1 = w - searchRadiusPx
        val y0 = searchRadiusPx
        val y1 = h - searchRadiusPx
        for (dy in -searchRadiusPx..searchRadiusPx) {
            for (dx in -searchRadiusPx..searchRadiusPx) {
                var sad = 0f
                var y = y0
                while (y < y1) {
                    val prevRow = y * w
                    val currRow = (y + dy) * w
                    var x = x0
                    while (x < x1) {
                        sad += abs(prev.pixels[prevRow + x] - curr.pixels[currRow + x + dx])
                        x++
                    }
                    y++
                }
                if (sad < bestSad) {
                    bestSad = sad
                    bestDx = dx
                    bestDy = dy
                }
            }
        }
        return FrameTranslation(bestDx.toFloat(), bestDy.toFloat())
    }

    private fun lumaStdDev(pixels: FloatArray): Float {
        if (pixels.isEmpty()) return 0f
        var mean = 0f
        for (p in pixels) mean += p
        mean /= pixels.size
        var variance = 0f
        for (p in pixels) {
            val d = p - mean
            variance += d * d
        }
        return kotlin.math.sqrt(variance / pixels.size)
    }

    /**
     * Accumulates inter-frame content shifts into a camera path in
     * normalized frame fractions. Unmeasurable steps (flat frames)
     * hold the previous position instead of jumping.
     */
    fun pathFromFrames(
        frames: List<GrayFrame>,
        searchRadiusPx: Int = SEARCH_RADIUS_PX
    ): List<SoftwarePathSample> {
        if (frames.size < 2) return emptyList()
        val out = ArrayList<SoftwarePathSample>(frames.size)
        var x = 0f
        var y = 0f
        out.add(SoftwarePathSample(frames.first().sourceTimeMs, x, y))
        for (i in 1 until frames.size) {
            val shift = estimateTranslation(frames[i - 1], frames[i], searchRadiusPx)
            if (shift != null) {
                x += shift.dxPx / frames[i].width.toFloat()
                y += shift.dyPx / frames[i].height.toFloat()
            }
            out.add(SoftwarePathSample(frames[i].sourceTimeMs, x, y))
        }
        return out
    }

    /** Windowed moving average of the path (same window as gyro). */
    fun smoothPath(
        path: List<SoftwarePathSample>,
        smoothness: Float
    ): List<SoftwarePathSample> {
        if (path.size < 2) return path
        val halfWindowMs = StabilizationSmoother.windowUsFor(smoothness) / 2_000L
        val out = ArrayList<SoftwarePathSample>(path.size)
        var lo = 0
        var hi = 0
        for (i in path.indices) {
            val center = path[i]
            while (lo < i && path[lo].sourceTimeMs < center.sourceTimeMs - halfWindowMs) lo++
            if (hi < lo) hi = lo
            while (hi + 1 < path.size &&
                path[hi + 1].sourceTimeMs <= center.sourceTimeMs + halfWindowMs
            ) hi++
            var sx = 0f
            var sy = 0f
            for (j in lo..hi) {
                sx += path[j].x
                sy += path[j].y
            }
            val count = (hi - lo + 1).toFloat()
            out.add(SoftwarePathSample(center.sourceTimeMs, sx / count, sy / count))
        }
        return out
    }

    /**
     * Correction track for [smoothness]: each keyframe translates the
     * frame by (smoothed - original) content position, which is what
     * the shader's inverse sampling needs to place content on the
     * smoothed path. Zoom/crop follows the gyro contract
     * (CorrectionComputer): identity when the camera was already
     * steady, otherwise 1.10..1.15 with corrections scaled down when
     * the required zoom would exceed the cap, so no black edges.
     */
    fun trackFromPath(
        path: List<SoftwarePathSample>,
        smoothness: Float
    ): StabilizationTrack? {
        if (path.size < 2) return null
        val smoothed = smoothPath(path, smoothness)
        val raw = path.indices.map { i ->
            StabilizationKeyframe(
                sourceTimeMs = path[i].sourceTimeMs,
                rotationDeg = 0f,
                translateX = (smoothed[i].x - path[i].x)
                    .coerceIn(-CorrectionComputer.MAX_TRANSLATION, CorrectionComputer.MAX_TRANSLATION),
                translateY = (smoothed[i].y - path[i].y)
                    .coerceIn(-CorrectionComputer.MAX_TRANSLATION, CorrectionComputer.MAX_TRANSLATION)
            )
        }
        val required = CorrectionComputer.requiredZoom(raw)
        if (required <= 1.001f) {
            return StabilizationTrack(
                raw.map { StabilizationKeyframe(it.sourceTimeMs, 0f, 0f, 0f) },
                zoom = 1f
            )
        }
        val zoom = required.coerceIn(CorrectionComputer.MIN_ZOOM, CorrectionComputer.MAX_ZOOM)
        val scale = if (required > CorrectionComputer.MAX_ZOOM) {
            CorrectionComputer.MAX_ZOOM / required
        } else 1f
        val scaled = if (scale >= 1f) raw else raw.map {
            StabilizationKeyframe(
                it.sourceTimeMs,
                0f,
                it.translateX * scale,
                it.translateY * scale
            )
        }
        return StabilizationTrack(scaled, zoom)
    }

    /** Sample timestamps for [startMs]..[endMs] under the frame cap. */
    fun sampleTimesMs(startMs: Long, endMs: Long): List<Long> {
        val start = startMs.coerceAtLeast(0L)
        val end = endMs.coerceAtLeast(start)
        val duration = end - start
        if (duration <= 0L) return listOf(start)
        val interval = maxOf(MIN_SAMPLE_INTERVAL_MS, duration / MAX_FRAMES)
        val times = ArrayList<Long>()
        var t = start
        while (t < end && times.size < MAX_FRAMES) {
            times.add(t)
            t += interval
        }
        if (times.lastOrNull() != end && times.size < MAX_FRAMES) times.add(end)
        return times
    }
}
