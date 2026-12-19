package com.apexstudio.app.data.stabilization

import kotlin.math.abs

/**
 * Gyro-less software stabilization (Prince, 19 Dec 2026: "No gyro
 * kaam nahi kar raha" — har aam phone video mein gyro metadata hota
 * hi nahi, is liye gyro-only stabilization har video par band thi).
 *
 * Pure Kotlin frame-motion estimation: consecutive downscaled
 * grayscale frames ke darmiyan block matching se global translation
 * nikala jata hai, cumulative camera path banta hai, phir wahi
 * smoothing/correction/zoom maths jo gyro path use karta hai
 * ([StabilizationSmoother] window + [CorrectionComputer] zoom caps)
 * correction track banati hai. Track wahi [StabilizationTrack] hai
 * jo preview aur export dono [com.apexstudio.app.data.effect.StabilizationGlEffect]
 * se chalate hain — preview = export by construction.
 *
 * Honest limits: sirf translation (x/y) correct hota hai, roll
 * rotation nahi; tez pan ya scene cut par estimate kamzor ho sakta
 * hai, is liye confidence gate aur correction clamp lazmi hain.
 */

/** One downscaled grayscale frame, row-major luma bytes (0..255). */
data class GrayFrame(val width: Int, val height: Int, val pixels: ByteArray) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is GrayFrame) return false
        return width == other.width && height == other.height &&
            pixels.contentEquals(other.pixels)
    }

    override fun hashCode(): Int {
        var result = width
        result = 31 * result + height
        result = 31 * result + pixels.contentHashCode()
        return result
    }
}

/** Cumulative camera translation at [timeMs], normalized frame fractions. */
data class MotionPathPoint(val timeMs: Long, val x: Float, val y: Float)

/**
 * Block-matching global motion estimator. Har block ke liye search
 * window mein best SAD displacement dhoondha jata hai; flat blocks
 * (zero-shift SAD bohat kam) vote nahi karte kyunki unka match
 * kahin bhi ho sakta hai. Accepted displacements ka median global
 * shift hai — moving subject ke blocks outlier ban kar nikal jate
 * hain, background (camera motion) jeet-ta hai.
 */
object FrameMotionEstimator {

    data class Shift(val dxPx: Float, val dyPx: Float, val confidence: Float)

    private const val BLOCK = 12
    private const val SEARCH_RADIUS = 6
    private const val MIN_BLOCKS = 6
    private const val MIN_CONFIDENCE = 0.34f

    /** Flat block: average per-pixel diff itna kam ke match be-maani hai. */
    private const val FLAT_AVG_DIFF = 2

    fun estimateShift(prev: GrayFrame, cur: GrayFrame): Shift? {
        if (prev.width != cur.width || prev.height != cur.height) return null
        val w = prev.width
        val h = prev.height
        if (prev.pixels.size < w * h || cur.pixels.size < w * h) return null
        if (w < BLOCK + SEARCH_RADIUS * 2 || h < BLOCK + SEARCH_RADIUS * 2) return null

        val votesX = ArrayList<Int>()
        val votesY = ArrayList<Int>()
        var y0 = SEARCH_RADIUS
        while (y0 + BLOCK + SEARCH_RADIUS <= h) {
            var x0 = SEARCH_RADIUS
            while (x0 + BLOCK + SEARCH_RADIUS <= w) {
                val zeroSad = sad(prev, cur, x0, y0, 0, 0)
                // Flat check block ki apni texture par hai, zeroSad
                // par nahi: still textured frame ka zeroSad 0 hota
                // hai lekin woh still camera ka sab se mazboot saboot
                // hai — zeroSad gate use flat samajh kar phenk deta tha.
                if (blockTexture(prev, x0, y0) >= FLAT_AVG_DIFF) {
                    var bestSad = zeroSad
                    var bestDx = 0
                    var bestDy = 0
                    for (dy in -SEARCH_RADIUS..SEARCH_RADIUS) {
                        for (dx in -SEARCH_RADIUS..SEARCH_RADIUS) {
                            if (dx == 0 && dy == 0) continue
                            val s = sad(prev, cur, x0, y0, dx, dy)
                            if (s < bestSad) {
                                bestSad = s
                                bestDx = dx
                                bestDy = dy
                            }
                        }
                    }
                    // Vote tabhi jab match zero-shift se saaf behtar ho,
                    // ya best khud zero ho (still camera ka saboot).
                    if (bestDx == 0 && bestDy == 0 || bestSad * 10 <= zeroSad * 9) {
                        votesX.add(bestDx)
                        votesY.add(bestDy)
                    }
                }
                x0 += BLOCK
            }
            y0 += BLOCK
        }
        if (votesX.size < MIN_BLOCKS) return null

        val medianX = median(votesX)
        val medianY = median(votesY)
        var agree = 0
        for (i in votesX.indices) {
            if (abs(votesX[i] - medianX) <= 1 && abs(votesY[i] - medianY) <= 1) agree++
        }
        val confidence = agree.toFloat() / votesX.size.toFloat()
        if (confidence < MIN_CONFIDENCE) return null
        return Shift(medianX.toFloat(), medianY.toFloat(), confidence)
    }

    /** SAD between prev block at (x0,y0) and cur block shifted by (dx,dy). */
    private fun sad(prev: GrayFrame, cur: GrayFrame, x0: Int, y0: Int, dx: Int, dy: Int): Int {
        val w = prev.width
        var sum = 0
        for (row in 0 until BLOCK) {
            val pOff = (y0 + row) * w + x0
            val cOff = (y0 + dy + row) * w + x0 + dx
            for (col in 0 until BLOCK) {
                val p = prev.pixels[pOff + col].toInt() and 0xFF
                val c = cur.pixels[cOff + col].toInt() and 0xFF
                sum += abs(p - c)
            }
        }
        return sum
    }

    /** Mean absolute deviation of the prev block (0 = perfectly flat). */
    private fun blockTexture(frame: GrayFrame, x0: Int, y0: Int): Int {
        val w = frame.width
        var sum = 0
        for (row in 0 until BLOCK) {
            val off = (y0 + row) * w + x0
            for (col in 0 until BLOCK) sum += frame.pixels[off + col].toInt() and 0xFF
        }
        val mean = sum / (BLOCK * BLOCK)
        var dev = 0
        for (row in 0 until BLOCK) {
            val off = (y0 + row) * w + x0
            for (col in 0 until BLOCK) {
                dev += abs((frame.pixels[off + col].toInt() and 0xFF) - mean)
            }
        }
        return dev / (BLOCK * BLOCK)
    }

    private fun median(values: List<Int>): Int {
        val sorted = values.sorted()
        return sorted[sorted.size / 2]
    }
}

/** Motion samples -> cumulative path -> correction track (pure maths). */
object MotionStabilizationAnalyzer {

    private const val MAX_SAMPLES = 1500
    private const val MIN_CONFIDENCE = 0.34f
    private const val STILL_EPSILON = 0.0005f

    /**
     * Analysis sample interval, bounded taake 5-ghante wali timeline
     * par bhi analysis hamesha ke liye na atke: chhoti clip 100ms,
     * 10 minute tak 200ms, us se lambi par zyada se zyada
     * [MAX_SAMPLES] frames.
     */
    fun sampleIntervalMs(durationMs: Long): Long {
        if (durationMs <= 0L) return 100L
        val raw = when {
            durationMs <= 60_000L -> 100L
            durationMs <= 600_000L -> 200L
            else -> durationMs / MAX_SAMPLES
        }
        return raw.coerceAtLeast(100L)
    }

    /**
     * (timeMs, shift-from-previous-frame?) samples ko cumulative path
     * mein badlo. Null/low-confidence shift par position hold rehti
     * hai — scene cut ya blur frame path ko teleport nahi karta.
     */
    fun buildPath(
        samples: List<Pair<Long, FrameMotionEstimator.Shift?>>,
        frameWidth: Int,
        frameHeight: Int
    ): List<MotionPathPoint> {
        if (frameWidth <= 0 || frameHeight <= 0 || samples.isEmpty()) return emptyList()
        val points = ArrayList<MotionPathPoint>(samples.size)
        var cumX = 0f
        var cumY = 0f
        for ((timeMs, shift) in samples) {
            if (shift != null && shift.confidence >= MIN_CONFIDENCE &&
                shift.dxPx.isFinite() && shift.dyPx.isFinite()
            ) {
                cumX += shift.dxPx / frameWidth.toFloat()
                cumY += shift.dyPx / frameHeight.toFloat()
            }
            points.add(MotionPathPoint(timeMs, cumX, cumY))
        }
        return points
    }

    /**
     * Smoothed path minus original path = correction. Zoom gyro wala
     * hi contract hai: asal correction par [CorrectionComputer.MIN_ZOOM]
     * se [CorrectionComputer.MAX_ZOOM] tak auto-crop, zyada correction
     * par uniform scale-down taake black edges kabhi na aayein. Still
     * camera par identity track (zoom 1, koi crop nahi).
     */
    fun trackFromPath(path: List<MotionPathPoint>, smoothness: Float): StabilizationTrack? {
        if (path.size < 2) return null
        val halfWindowMs = StabilizationSmoother.windowUsFor(smoothness) / 2000L
        val n = path.size
        val raw = ArrayList<StabilizationKeyframe>(n)
        var lo = 0
        var hi = 0
        var sumX = 0f
        var sumY = 0f
        for (i in 0 until n) {
            val center = path[i]
            while (hi < n && path[hi].timeMs <= center.timeMs + halfWindowMs) {
                sumX += path[hi].x
                sumY += path[hi].y
                hi++
            }
            while (lo < i && path[lo].timeMs < center.timeMs - halfWindowMs) {
                sumX -= path[lo].x
                sumY -= path[lo].y
                lo++
            }
            val count = (hi - lo).coerceAtLeast(1)
            val corrX = (sumX / count - center.x)
                .coerceIn(-CorrectionComputer.MAX_TRANSLATION, CorrectionComputer.MAX_TRANSLATION)
            val corrY = (sumY / count - center.y)
                .coerceIn(-CorrectionComputer.MAX_TRANSLATION, CorrectionComputer.MAX_TRANSLATION)
            raw.add(StabilizationKeyframe(center.timeMs, 0f, corrX, corrY))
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
                it.sourceTimeMs, 0f, it.translateX * scale, it.translateY * scale
            )
        }
        return StabilizationTrack(scaled, zoom)
    }
}
