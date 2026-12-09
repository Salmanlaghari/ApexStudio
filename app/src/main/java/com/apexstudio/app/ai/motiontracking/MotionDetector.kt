package com.apexstudio.app.ai.motiontracking

import android.graphics.Bitmap
import android.graphics.Rect
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Convert an ML Kit pixel-space rect to a normalised [TrackBoxF]. Pure: unit-tested directly. */
fun rectToTrackBox(rect: Rect, bitmapWidth: Int, bitmapHeight: Int): TrackBoxF? {
    if (bitmapWidth <= 0 || bitmapHeight <= 0) return null
    val left = rect.left.toFloat() / bitmapWidth
    val top = rect.top.toFloat() / bitmapHeight
    val right = rect.right.toFloat() / bitmapWidth
    val bottom = rect.bottom.toFloat() / bitmapHeight
    if (right <= left || bottom <= top) return null
    return TrackBoxF.fromEdges(
        left.coerceIn(0f, 1f),
        top.coerceIn(0f, 1f),
        right.coerceIn(0f, 1f),
        bottom.coerceIn(0f, 1f),
    )
}

/**
 * Detection backend for motion tracking. The interface exists so the analyzer's pipeline
 * (seeding, association, template fallback, loss policy) can be exercised in tests with a
 * fake detector.
 *
 * Why faces only: ML Kit's general object-detection artifact cannot coexist with the
 * app's face-detection artifact in one module (irreconcilable vision-common versions —
 * see the note in app/build.gradle.kts). Face detection is already bundled and proven in
 * the tree (ArFaceEngine, Beauty), so person tracks are detection-backed; every other
 * tapped region is followed by the template tracker.
 */
interface MotionDetector : AutoCloseable {
    suspend fun detectFaces(bitmap: Bitmap): List<TrackBoxF>
    override fun close()
}

/** ML Kit face detection (bundled, on-device), FAST mode — one call per sampled frame. */
class MlKitFaceDetector : MotionDetector {
    private val faceDetector = FaceDetection.getClient(
        FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
            .build()
    )

    override suspend fun detectFaces(bitmap: Bitmap): List<TrackBoxF> =
        suspendCancellableCoroutine { continuation ->
            faceDetector.process(InputImage.fromBitmap(bitmap, 0))
                .addOnSuccessListener { faces ->
                    if (continuation.isActive) {
                        continuation.resume(
                            faces.mapNotNull { rectToTrackBox(it.boundingBox, bitmap.width, bitmap.height) }
                        )
                    }
                }
                .addOnFailureListener { error ->
                    if (continuation.isActive) continuation.resumeWithException(error)
                }
        }

    override fun close() {
        runCatching { faceDetector.close() }
    }
}
