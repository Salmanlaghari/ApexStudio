package com.apexstudio.app.ai.motiontracking

import android.graphics.Bitmap
import android.graphics.Rect
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import com.google.mlkit.vision.objects.ObjectDetection
import com.google.mlkit.vision.objects.defaults.ObjectDetectorOptions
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
 * fake detector; the production implementation is ML Kit on-device only.
 */
interface MotionDetector : AutoCloseable {
    suspend fun detectObjects(bitmap: Bitmap): List<TrackBoxF>
    suspend fun detectFaces(bitmap: Bitmap): List<TrackBoxF>
    override fun close()
}

/**
 * ML Kit implementation: bundled on-device object detection (single-image mode; sampled
 * frames are independent, so no streaming IDs are relied on) plus the already-bundled face
 * detector used only to seed a track when the user taps a face the object model missed.
 */
class MlKitMotionDetector : MotionDetector {
    private val objectDetector = ObjectDetection.getClient(
        ObjectDetectorOptions.Builder()
            .setDetectorMode(ObjectDetectorOptions.SINGLE_IMAGE_MODE)
            .enableMultipleObjects()
            .enableClassification()
            .build()
    )
    private val faceDetector = FaceDetection.getClient(
        FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
            .build()
    )

    override suspend fun detectObjects(bitmap: Bitmap): List<TrackBoxF> =
        suspendCancellableCoroutine { continuation ->
            objectDetector.process(InputImage.fromBitmap(bitmap, 0))
                .addOnSuccessListener { detections ->
                    if (continuation.isActive) {
                        continuation.resume(
                            detections.mapNotNull { rectToTrackBox(it.boundingBox, bitmap.width, bitmap.height) }
                        )
                    }
                }
                .addOnFailureListener { error ->
                    if (continuation.isActive) continuation.resumeWithException(error)
                }
        }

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
        runCatching { objectDetector.close() }
        runCatching { faceDetector.close() }
    }
}
