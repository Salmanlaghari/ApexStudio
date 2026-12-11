package com.apexstudio.app.data.ar

import android.graphics.Bitmap
import android.util.Log
import com.apexstudio.app.data.filter.BeautyFaceUniforms
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap

/**
 * Converts ML Kit face geometry (image pixel space, top-left origin) into
 * [BeautyFaceUniforms] (GL UV space, bottom-left origin, Y flipped).
 *
 * When a landmark is missing, the eye falls back to the bounds-relative
 * position (0.38/0.62 across, 0.40 down the face bounds). The fallback
 * defaults inside [DetectedFaceData]'s norm helpers are absolute image
 * fractions and are deliberately NOT used here: they describe a face that
 * was never detected, and presence is signalled only by a real detection.
 */
fun DetectedFaceData.toBeautyUniforms(): BeautyFaceUniforms {
    if (imageWidth <= 0 || imageHeight <= 0) return BeautyFaceUniforms.ABSENT
    val left = normBoundsLeft
    val top = normBoundsTop
    val right = normBoundsRight
    val bottom = normBoundsBottom
    val width = right - left
    val height = bottom - top

    fun eye(landmark: android.graphics.PointF?, fallbackXFraction: Float): FloatArray {
        return if (landmark != null) {
            floatArrayOf(
                landmark.x / imageWidth,
                1f - landmark.y / imageHeight
            )
        } else {
            floatArrayOf(
                left + fallbackXFraction * width,
                1f - (top + EYE_FALLBACK_Y_FRACTION * height)
            )
        }
    }

    return BeautyFaceUniforms(
        present = true,
        bounds = floatArrayOf(left, 1f - bottom, right, 1f - top),
        leftEye = eye(leftEye, 0.38f),
        rightEye = eye(rightEye, 0.62f)
    )
}

/** Largest face wins; an empty detection list maps to null (no face). */
fun List<DetectedFaceData>.toBeautyUniformsOrNull(): BeautyFaceUniforms? {
    if (isEmpty()) return null
    val largest = maxByOrNull { face ->
        (face.normBoundsRight - face.normBoundsLeft) *
            (face.normBoundsBottom - face.normBoundsTop)
    } ?: return null
    return largest.toBeautyUniforms()
}

private const val EYE_FALLBACK_Y_FRACTION = 0.40f

/**
 * Runtime-only cache of per-clip face geometry for the beauty effect.
 *
 * Detection runs once per clip on a single representative frame (the
 * [BeautyGlEffect] design has no per-frame tracking in Wave 2). Results are
 * keyed by clip id + source key (the clip URI): a clip whose source changes
 * is re-detected. Nothing here is serialized into the project model.
 *
 * Every failure mode — no bitmap, detection error, timeout, no face —
 * resolves to "no uniforms", and the effect factory then contributes no
 * node. Beauty must never fail a preview or an export.
 */
object BeautyFaceCache {

    private data class Entry(val sourceKey: String, val uniforms: BeautyFaceUniforms?)

    private val entries = ConcurrentHashMap<String, Entry>()

    /** True when detection was already attempted for this clip + source. */
    fun isPrepared(clipId: String, sourceKey: String): Boolean =
        entries[clipId]?.sourceKey == sourceKey

    fun get(clipId: String): BeautyFaceUniforms? = entries[clipId]?.uniforms

    /**
     * Source-checked lookup for export paths: returns uniforms only when
     * the cached entry was detected from exactly [sourceKey], so a stale
     * entry from a previous source of the same clip can never be applied
     * to a different input.
     */
    fun get(clipId: String, sourceKey: String): BeautyFaceUniforms? =
        entries[clipId]?.takeIf { it.sourceKey == sourceKey }?.uniforms

    fun invalidate(clipId: String) {
        entries.remove(clipId)
    }

    /**
     * Runs detection for [clipId] unless already attempted for [sourceKey].
     * The [bitmapProvider] hands over ownership of the returned bitmap (it is
     * recycled after detection). Returns the cached uniforms, or null when no
     * usable face geometry exists.
     */
    suspend fun prepare(
        clipId: String,
        sourceKey: String,
        bitmapProvider: suspend () -> Bitmap?
    ): BeautyFaceUniforms? {
        entries[clipId]?.let { if (it.sourceKey == sourceKey) return it.uniforms }

        val uniforms = try {
            withTimeoutOrNull(DETECTION_TIMEOUT_MS) {
                val bitmap = bitmapProvider() ?: return@withTimeoutOrNull null
                try {
                    val scaled = downscale(bitmap)
                    try {
                        ArFaceEngine.detectFaces(scaled).toBeautyUniformsOrNull()
                    } finally {
                        if (scaled !== bitmap) scaled.recycle()
                    }
                } finally {
                    bitmap.recycle()
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Beauty face detection failed for clip $clipId", e)
            null
        }

        entries[clipId] = Entry(sourceKey, uniforms)
        return uniforms
    }

    private fun downscale(bitmap: Bitmap): Bitmap {
        val longest = maxOf(bitmap.width, bitmap.height)
        if (longest <= MAX_DETECTION_SIDE_PX) return bitmap
        val scale = MAX_DETECTION_SIDE_PX.toFloat() / longest
        return Bitmap.createScaledBitmap(
            bitmap,
            (bitmap.width * scale).toInt().coerceAtLeast(1),
            (bitmap.height * scale).toInt().coerceAtLeast(1),
            true
        )
    }

    private const val TAG = "BeautyFaceCache"
    private const val MAX_DETECTION_SIDE_PX = 512
    private const val DETECTION_TIMEOUT_MS = 10_000L
}

/**
 * Inverse of [toBeautyUniforms] for the preview overlay: GL UV space
 * (bottom-left origin) back to image space (top-left origin) on a
 * 1000x1000 virtual frame, so the overlay's normalized helpers land
 * exactly where the export shader draws.
 */
fun BeautyFaceUniforms.toDetectedFaceData(): DetectedFaceData {
    val w = 1000
    val h = 1000
    fun point(eye: FloatArray) =
        android.graphics.PointF(eye[0] * w, (1f - eye[1]) * h)
    return DetectedFaceData(
        bounds = android.graphics.Rect(
            (bounds[0] * w).toInt(),
            ((1f - bounds[3]) * h).toInt(),
            (bounds[2] * w).toInt(),
            ((1f - bounds[1]) * h).toInt()
        ),
        leftEye = point(leftEye),
        rightEye = point(rightEye),
        noseBase = null,
        mouthCenter = null,
        leftCheek = null,
        rightCheek = null,
        headEulerAngleY = 0f,
        headEulerAngleZ = 0f,
        imageWidth = w,
        imageHeight = h
    )
}
