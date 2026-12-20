package com.apexstudio.app.data.stabilization

import kotlin.math.abs

/**
 * Software (frame-analysis) stabilization for videos without gyro
 * metadata (Prince, 19 Dec 2026: "gyro ke bagair software
 * stabilization wala option do taake har video par chale").
 *
 * Pure math, no Android types: the Android analyzer feeds downscaled
 * grayscale frames in, this estimates inter-frame translation by
 * per-block matching with median vote + confidence gate (PR #545),
 * accumulates the camera path, smooths it with the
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

    // Block-matching estimator constants (PR #545 FrameMotionEstimator,
    // ported into this single software-stabilization system so there is
    // no duplicate GrayFrame/analyzer beside the #543 plumbing).
    private const val BLOCK_PX = 12
    private const val MIN_BLOCK_VOTES = 6
    private const val MIN_CONFIDENCE = 0.34f
    /** Flat block: mean absolute deviation below this carries no vote. */
    private const val FLAT_AVG_DIFF = 2f

    /**
     * Estimates how far the picture content moved from [prev] to
     * [curr] (positive dx = content moved right) by block matching:
     * each textured block votes for its best-SAD displacement, flat
     * blocks do not vote, and the median vote is the global shift —
     * a moving subject's blocks become outliers instead of biasing a
     * full-frame match. Returns null when either frame is flat, too
     * few blocks vote, or votes disagree (confidence gate), so a
     * scene cut / blur frame holds the path instead of teleporting it.
     */
    fun estimateTranslation(
        prev: GrayFrame,
        curr: GrayFrame,
        searchRadiusPx: Int = SEARCH_RADIUS_PX
    ): FrameTranslation? {
        if (prev.width != curr.width || prev.height != curr.height) return null
        val w = prev.width
        val h = prev.height
        if (w < BLOCK_PX + searchRadiusPx * 2 ||
            h < BLOCK_PX + searchRadiusPx * 2
        ) return null
        if (prev.pixels.size != w * h || curr.pixels.size != w * h) return null
        if (lumaStdDev(prev.pixels) < MIN_LUMA_STDDEV ||
            lumaStdDev(curr.pixels) < MIN_LUMA_STDDEV
        ) return null

        val votesX = ArrayList<Int>()
        val votesY = ArrayList<Int>()
        var y0 = searchRadiusPx
        while (y0 + BLOCK_PX + searchRadiusPx <= h) {
            var x0 = searchRadiusPx
            while (x0 + BLOCK_PX + searchRadiusPx <= w) {
                // Texture gate on the block itself, not zero-shift
                // SAD: a still textured frame has zeroSad 0 and is
                // the strongest evidence of a still camera.
                if (blockTexture(prev, x0, y0) >= FLAT_AVG_DIFF) {
                    val zeroSad = blockSad(prev, curr, x0, y0, 0, 0)
                    var bestSad = zeroSad
                    var bestDx = 0
                    var bestDy = 0
                    for (dy in -searchRadiusPx..searchRadiusPx) {
                        for (dx in -searchRadiusPx..searchRadiusPx) {
                            if (dx == 0 && dy == 0) continue
                            val sad = blockSad(prev, curr, x0, y0, dx, dy)
                            if (sad < bestSad) {
                                bestSad = sad
                                bestDx = dx
                                bestDy = dy
                            }
                        }
                    }
                    // Vote only when the match is clearly better
                    // than zero shift, or best is zero itself.
                    if ((bestDx == 0 && bestDy == 0) ||
                        bestSad * 10f <= zeroSad * 9f
                    ) {
                        votesX.add(bestDx)
                        votesY.add(bestDy)
                    }
                }
                x0 += BLOCK_PX
            }
            y0 += BLOCK_PX
        }
        if (votesX.size < MIN_BLOCK_VOTES) return null
        val medianX = median(votesX)
        val medianY = median(votesY)
        var agree = 0
        for (i in votesX.indices) {
            if (abs(votesX[i] - medianX) <= 1 &&
                abs(votesY[i] - medianY) <= 1
            ) agree++
        }
        if (agree.toFloat() / votesX.size.toFloat() < MIN_CONFIDENCE) {
            return null
        }
        return FrameTranslation(medianX.toFloat(), medianY.toFloat())
    }

    /** SAD between prev block at (x0,y0) and curr block shifted by (dx,dy). */
    private fun blockSad(
        prev: GrayFrame,
        curr: GrayFrame,
        x0: Int,
        y0: Int,
        dx: Int,
        dy: Int
    ): Float {
        val w = prev.width
        var sum = 0f
        for (row in 0 until BLOCK_PX) {
            val prevRow = (y0 + row) * w + x0
            val currRow = (y0 + dy + row) * w + x0 + dx
            for (col in 0 until BLOCK_PX) {
                sum += abs(prev.pixels[prevRow + col] - curr.pixels[currRow + col])
            }
        }
        return sum
    }

    /** Mean absolute deviation of the prev block (0 = perfectly flat). */
    private fun blockTexture(frame: GrayFrame, x0: Int, y0: Int): Float {
        val w = frame.width
        var sum = 0f
        for (row in 0 until BLOCK_PX) {
            val off = (y0 + row) * w + x0
            for (col in 0 until BLOCK_PX) sum += frame.pixels[off + col]
        }
        val mean = sum / (BLOCK_PX * BLOCK_PX)
        var dev = 0f
        for (row in 0 until BLOCK_PX) {
            val off = (y0 + row) * w + x0
            for (col in 0 until BLOCK_PX) {
                dev += abs(frame.pixels[off + col] - mean)
            }
        }
        return dev / (BLOCK_PX * BLOCK_PX)
    }

    private fun median(values: List<Int>): Int {
        val sorted = values.sorted()
        return sorted[sorted.size / 2]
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
