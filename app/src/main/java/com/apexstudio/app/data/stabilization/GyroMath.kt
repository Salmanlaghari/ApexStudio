package com.apexstudio.app.data.stabilization

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/** Hamilton quaternion, pure Kotlin so the whole math pipeline is JVM-testable. */
data class Quaternion(val w: Float, val x: Float, val y: Float, val z: Float) {

    operator fun times(o: Quaternion): Quaternion = Quaternion(
        w * o.w - x * o.x - y * o.y - z * o.z,
        w * o.x + x * o.w + y * o.z - z * o.y,
        w * o.y - x * o.z + y * o.w + z * o.x,
        w * o.z + x * o.y - y * o.x + z * o.w
    )

    fun conjugate(): Quaternion = Quaternion(w, -x, -y, -z)

    fun norm(): Float = sqrt(w * w + x * x + y * y + z * z)

    fun normalized(): Quaternion {
        val n = norm()
        if (n <= 0f || !n.isFinite()) return IDENTITY
        return Quaternion(w / n, x / n, y / n, z / n)
    }

    fun isFinite(): Boolean = w.isFinite() && x.isFinite() && y.isFinite() && z.isFinite()

    companion object {
        val IDENTITY = Quaternion(1f, 0f, 0f, 0f)

        /** Quaternion for a rotation of [angleRad] about the (not necessarily unit) axis. */
        fun fromAxisAngle(ax: Float, ay: Float, az: Float, angleRad: Float): Quaternion {
            val axisNorm = sqrt(ax * ax + ay * ay + az * az)
            if (axisNorm <= 0f || !angleRad.isFinite()) return IDENTITY
            val half = angleRad / 2f
            val s = sin(half) / axisNorm
            return Quaternion(cos(half), ax * s, ay * s, az * s)
        }
    }
}

/** Camera orientation at a point on the integrated gyro path. */
data class CameraOrientation(val timeUs: Long, val orientation: Quaternion)

/**
 * Integrates gyro angular-velocity samples into a camera orientation
 * path: q ← q ⊗ Δq(ω·dt), starting at identity.
 *
 * Safeguards: samples with non-finite rates are dropped; dt is clamped
 * to [0, 100 ms] so dropouts cannot teleport the path; a non-positive
 * dt sample contributes no rotation but keeps its timestamp.
 */
object GyroIntegrator {

    const val MAX_DT_US = 100_000L

    fun integrate(samples: List<GyroSample>): List<CameraOrientation> {
        if (samples.isEmpty()) return emptyList()
        val out = ArrayList<CameraOrientation>(samples.size)
        var q = Quaternion.IDENTITY
        out.add(CameraOrientation(samples[0].timeUs, q))
        for (i in 1 until samples.size) {
            val prev = samples[i - 1]
            val cur = samples[i]
            val dtUs = (cur.timeUs - prev.timeUs).coerceIn(0L, MAX_DT_US)
            if (dtUs > 0L && prev.isFinite()) {
                val dtSec = dtUs / 1_000_000f
                val angle = sqrt(
                    prev.xRadPerSec * prev.xRadPerSec +
                        prev.yRadPerSec * prev.yRadPerSec +
                        prev.zRadPerSec * prev.zRadPerSec
                ) * dtSec
                if (angle.isFinite() && angle > 0f) {
                    q = (q * Quaternion.fromAxisAngle(
                        prev.xRadPerSec, prev.yRadPerSec, prev.zRadPerSec, angle
                    )).normalized()
                }
            }
            out.add(CameraOrientation(cur.timeUs, q))
        }
        return out
    }

    private fun GyroSample.isFinite(): Boolean =
        xRadPerSec.isFinite() && yRadPerSec.isFinite() && zRadPerSec.isFinite()
}

/**
 * Low-pass smoothing of a camera path: centered moving average of
 * quaternions (sign-aligned nlerp of the window members). The window
 * is time-based, so the result is frame-rate independent.
 *
 * Window mapping (exponential so the slider feels even):
 * smoothness 0 → 150 ms, 0.5 → ~550 ms, 1 → 2000 ms.
 */
object StabilizationSmoother {

    const val MIN_WINDOW_US = 150_000L
    const val MAX_WINDOW_US = 2_000_000L

    fun windowUsFor(smoothness: Float): Long {
        val s = smoothness.coerceIn(0f, 1f)
        val ratio = MAX_WINDOW_US.toDouble() / MIN_WINDOW_US.toDouble()
        return (MIN_WINDOW_US * Math.pow(ratio, s.toDouble())).toLong()
    }

    fun smooth(path: List<CameraOrientation>, smoothness: Float): List<CameraOrientation> {
        if (path.size < 2) return path
        val halfWindow = windowUsFor(smoothness) / 2
        val out = ArrayList<CameraOrientation>(path.size)
        var lo = 0
        var hi = 0
        for (i in path.indices) {
            val center = path[i]
            while (lo < i && path[lo].timeUs < center.timeUs - halfWindow) lo++
            if (hi < lo) hi = lo
            while (hi + 1 < path.size && path[hi + 1].timeUs <= center.timeUs + halfWindow) hi++
            var w = 0f
            var x = 0f
            var y = 0f
            var z = 0f
            for (j in lo..hi) {
                var q = path[j].orientation
                val dot = q.w * center.orientation.w + q.x * center.orientation.x +
                    q.y * center.orientation.y + q.z * center.orientation.z
                if (dot < 0f) q = Quaternion(-q.w, -q.x, -q.y, -q.z)
                w += q.w; x += q.x; y += q.y; z += q.z
            }
            out.add(CameraOrientation(center.timeUs, Quaternion(w, x, y, z).normalized()))
        }
        return out
    }
}

/**
 * One correction transform on the render track. [translateX]/[translateY]
 * are normalized frame fractions (pre-zoom sampling space);
 * [rotationDeg] is the in-plane (roll) correction in degrees.
 */
data class StabilizationKeyframe(
    val sourceTimeMs: Long,
    val rotationDeg: Float,
    val translateX: Float,
    val translateY: Float
) {
    companion object {
        val IDENTITY = StabilizationKeyframe(0L, 0f, 0f, 0f)
    }
}

/**
 * Render-ready correction track: per-timestamp inverse transforms plus
 * the track-wide auto [zoom] (crop factor) that keeps corrected frames
 * inside the source. Lookup clamps outside the sampled range and
 * linearly interpolates between samples (FaceCropTrack pattern).
 */
data class StabilizationTrack(
    val keyframes: List<StabilizationKeyframe>,
    val zoom: Float
) {
    /** True when every correction is (near-)identity — a still camera. */
    val isIdentity: Boolean
        get() = keyframes.all {
            abs(it.rotationDeg) < 0.01f && abs(it.translateX) < 0.0005f && abs(it.translateY) < 0.0005f
        } && zoom <= 1.001f

    fun transformAt(sourceTimeMs: Long): StabilizationKeyframe {
        if (keyframes.isEmpty()) return StabilizationKeyframe.IDENTITY.copy(sourceTimeMs = sourceTimeMs)
        if (keyframes.size == 1 || sourceTimeMs <= keyframes.first().sourceTimeMs) {
            return keyframes.first().copy(sourceTimeMs = sourceTimeMs)
        }
        if (sourceTimeMs >= keyframes.last().sourceTimeMs) {
            return keyframes.last().copy(sourceTimeMs = sourceTimeMs)
        }
        var low = 0
        var high = keyframes.lastIndex
        while (low < high) {
            val mid = (low + high) ushr 1
            if (keyframes[mid].sourceTimeMs < sourceTimeMs) low = mid + 1 else high = mid
        }
        val after = keyframes[low]
        if (after.sourceTimeMs == sourceTimeMs) return after
        val before = keyframes[low - 1]
        val fraction = (sourceTimeMs - before.sourceTimeMs).toFloat() /
            (after.sourceTimeMs - before.sourceTimeMs).toFloat()
        return StabilizationKeyframe(
            sourceTimeMs = sourceTimeMs,
            rotationDeg = lerp(before.rotationDeg, after.rotationDeg, fraction),
            translateX = lerp(before.translateX, after.translateX, fraction),
            translateY = lerp(before.translateY, after.translateY, fraction)
        )
    }

    private fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t
}

/**
 * Computes the correction track from an original and a smoothed camera
 * path: q_corr = q_smooth ⊗ q_orig⁻¹, decomposed into
 * - roll about the optical (z) axis → rotationDeg;
 * - yaw/pitch → normalized translation via tan(angle)/(2·tan(fov/2))
 *   under an assumed 60°×40° FOV (GPMF carries no reliable FOV in the
 *   streams parsed here — a documented approximation).
 *
 * Auto-zoom: the zoom required to keep all frame corners covered is
 * computed from the worst-case correction and clamped to
 * [MIN_ZOOM]=1.10 when there is any real correction (the product spec's
 * 10–15% crop) and [MAX_ZOOM]=1.15; if the required zoom exceeds the
 * cap, corrections are scaled down uniformly so no black edges appear.
 */
object CorrectionComputer {

    const val MIN_ZOOM = 1.10f
    const val MAX_ZOOM = 1.15f
    const val MAX_TRANSLATION = 0.20f
    private const val FOV_X_RAD = 60.0 * PI / 180.0
    private const val FOV_Y_RAD = 40.0 * PI / 180.0

    fun compute(original: List<CameraOrientation>, smoothed: List<CameraOrientation>): StabilizationTrack? {
        if (original.isEmpty() || original.size != smoothed.size) return null
        val raw = ArrayList<StabilizationKeyframe>(original.size)
        for (i in original.indices) {
            val corr = (smoothed[i].orientation * original[i].orientation.conjugate()).normalized()
            if (!corr.isFinite()) continue
            raw.add(decompose(original[i].timeUs / 1000L, corr))
        }
        if (raw.isEmpty()) return null

        val required = requiredZoom(raw)
        if (required <= 1.001f) {
            // Still camera: identity track, no crop.
            return StabilizationTrack(
                raw.map { StabilizationKeyframe(it.sourceTimeMs, 0f, 0f, 0f) },
                zoom = 1f
            )
        }
        val zoom = required.coerceIn(MIN_ZOOM, MAX_ZOOM)
        val scale = if (required > MAX_ZOOM) MAX_ZOOM / required else 1f
        val scaled = if (scale >= 1f) raw else raw.map {
            StabilizationKeyframe(
                it.sourceTimeMs,
                it.rotationDeg * scale,
                it.translateX * scale,
                it.translateY * scale
            )
        }
        return StabilizationTrack(scaled, zoom)
    }

    internal fun decompose(timeMs: Long, corr: Quaternion): StabilizationKeyframe {
        // Rotation about each camera axis from the quaternion (ZYX-style
        // small-decomposition via the rotation matrix elements).
        val w = corr.w; val x = corr.x; val y = corr.y; val z = corr.z
        // Roll: rotation in the image plane (about z).
        val roll = atan2(2f * (w * z + x * y), 1f - 2f * (y * y + z * z))
        // Yaw: rotation about y. Pitch: rotation about x.
        val yaw = atan2(2f * (w * y - x * z), 1f - 2f * (x * x + y * y))
        val pitch = atan2(2f * (w * x - y * z), 1f - 2f * (x * x + z * z))
        val tx = (tan(yaw.toDouble()) / (2.0 * tan(FOV_X_RAD / 2.0))).toFloat()
        val ty = (tan(pitch.toDouble()) / (2.0 * tan(FOV_Y_RAD / 2.0))).toFloat()
        return StabilizationKeyframe(
            sourceTimeMs = timeMs,
            rotationDeg = (roll * 180.0 / PI).toFloat(),
            translateX = tx.coerceIn(-MAX_TRANSLATION, MAX_TRANSLATION),
            translateY = ty.coerceIn(-MAX_TRANSLATION, MAX_TRANSLATION)
        )
    }

    /**
     * Zoom that keeps the source covering the output frame for the
     * worst keyframe: corner displacement under rotation+translation,
     * expressed as a scale factor.
     */
    internal fun requiredZoom(keyframes: List<StabilizationKeyframe>): Float {
        var required = 1f
        for (k in keyframes) {
            val rad = abs(k.rotationDeg) * PI.toFloat() / 180f
            // A rotated, translated unit square needs this much scale to
            // still cover the unit square (conservative corner bound).
            val rotFactor = cos(rad) + sin(rad)
            val transFactor = 1f + 2f * maxOf(abs(k.translateX), abs(k.translateY))
            required = maxOf(required, rotFactor * transFactor)
        }
        return required
    }
}

/** Full pure pipeline: samples → integrated path → smoothed path → correction track. */
object StabilizationAnalyzer {
    fun buildTrack(samples: List<GyroSample>, smoothness: Float): StabilizationTrack? {
        if (samples.size < 2) return null
        val path = GyroIntegrator.integrate(samples)
        if (path.size < 2) return null
        val smoothed = StabilizationSmoother.smooth(path, smoothness)
        return CorrectionComputer.compute(path, smoothed)
    }

    /** Integrates once; smoothing for different strengths reuses this path. */
    fun integratePath(samples: List<GyroSample>): List<CameraOrientation> =
        GyroIntegrator.integrate(samples)

    fun trackFromPath(path: List<CameraOrientation>, smoothness: Float): StabilizationTrack? {
        if (path.size < 2) return null
        val smoothed = StabilizationSmoother.smooth(path, smoothness)
        return CorrectionComputer.compute(path, smoothed)
    }
}
