package com.apexstudio.app.data.segmentation

import android.content.Context
import android.graphics.Bitmap
import com.apexstudio.app.ai.mediapipe.BundledMediaPipeModels
import com.apexstudio.app.ai.mediapipe.MediaPipeCreateGuard
import com.google.mediapipe.framework.image.BitmapExtractor
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.framework.image.ByteBufferExtractor
import com.google.mediapipe.framework.image.MPImage
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.core.Delegate
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.imagesegmenter.ImageSegmenter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * [MatteProvider] backed by the MediaPipe Tasks [ImageSegmenter]
 * running the selfie_segmenter model that is ALREADY bundled in this
 * app (`assets/models/mediapipe/selfie_segmenter.tflite`, float16,
 * 249,537 bytes, SHA-256 pinned by [BundledMediaPipeModels] and by
 * the stageRuntimeAssets build check). No model is downloaded and
 * nothing leaves the device.
 *
 * Configuration follows the two proven in-repo segmenter setups
 * (BackgroundReplaceEngine, MediaPipePortraitEffects):
 * - CPU delegate: deterministic masks; the GPU delegate has a
 *   history of wrong masks / crashes on some devices.
 * - RunningMode.IMAGE: stateless per frame, so seeks and clip
 *   switches need no timestamp bookkeeping; temporal smoothing is
 *   done explicitly (and unit-tested) in [MattePostProcessor].
 * - Confidence masks on, category mask off; the FIRST confidence
 *   mask is the person mask (same choice as BackgroundReplaceEngine).
 *
 * The model consumes a square resize of the frame; the returned
 * mask aligns with that square input and is stretched back by the
 * post-processor — the same stretch-fit the background-replace
 * engine uses (a centre-crop would drop mask coverage for subjects
 * touching the frame edges).
 *
 * Inference is serialised on a [Mutex] and always runs on
 * [Dispatchers.Default] — never on the UI or render thread.
 */
class MediaPipeMatteProvider private constructor(
    private val segmenter: ImageSegmenter
) : MatteProvider {

    private val mutex = Mutex()
    @Volatile private var closed = false

    override suspend fun segment(frame: Bitmap, sourceTimestampMs: Long): Result<MatteResult> =
        withContext(Dispatchers.Default) {
            mutex.withLock {
                if (closed) {
                    return@withLock Result.failure(
                        IllegalStateException("Matte provider is closed")
                    )
                }
                runCatching {
                    val input = Bitmap.createScaledBitmap(frame, MODEL_INPUT_SIZE, MODEL_INPUT_SIZE, true)
                    val mpImage = BitmapImageBuilder(input).build()
                    try {
                        val result = segmenter.segment(mpImage)
                        val maskMp = result.confidenceMasks().orElse(null)?.firstOrNull()
                            ?: throw IllegalStateException("Segmenter returned no confidence mask.")
                        try {
                            val w = maskMp.width
                            val h = maskMp.height
                            if (w <= 0 || h <= 0) {
                                throw IllegalStateException("Segmenter returned an empty mask.")
                            }
                            MatteResult(maskToFloatArray(maskMp, w, h), w, h, sourceTimestampMs)
                        } finally {
                            try { maskMp.close() } catch (_: Exception) {}
                        }
                    } finally {
                        try { mpImage.close() } catch (_: Exception) {}
                        if (input !== frame) {
                            try { input.recycle() } catch (_: Exception) {}
                        }
                    }
                }
            }
        }

    override fun close() {
        closed = true
        try { segmenter.close() } catch (_: Exception) {}
    }

    /**
     * Reads a confidence-mask [MPImage] as floats. The native format
     * is VEC32F1 (float32 per pixel); anything else falls back to a
     * bitmap read (red channel / 255). Same reader as
     * BackgroundReplaceEngine's, kept local so the export engine's
     * internals stay untouched.
     */
    private fun maskToFloatArray(maskMp: MPImage, w: Int, h: Int): FloatArray {
        val format = maskMp.getContainedImageProperties().firstOrNull()?.imageFormat
        if (format == MPImage.IMAGE_FORMAT_VEC32F1) {
            val buffer = ByteBufferExtractor.extract(maskMp)
            val dup = buffer.duplicate().order(ByteOrder.nativeOrder())
            dup.rewind()
            val floats = dup.asFloatBuffer()
            if (floats.remaining() < w * h) {
                throw IllegalStateException("Segmentation mask buffer too small.")
            }
            val out = FloatArray(w * h)
            floats.get(out)
            return out
        }
        val bmp = BitmapExtractor.extract(maskMp)
        try {
            val px = IntArray(w * h)
            bmp.getPixels(px, 0, w, 0, 0, w, h)
            return FloatArray(w * h) { ((px[it] ushr 16) and 0xff) / 255f }
        } finally {
            try { bmp.recycle() } catch (_: Exception) {}
        }
    }

    companion object {
        /** Model input size (selfie_segmenter is 256x256). */
        const val MODEL_INPUT_SIZE = 256

        /**
         * Creates a provider from the bundled, checksum-verified
         * model file. Throws on failure — callers wrap creation in
         * runCatching and surface the preview-only error state.
         */
        fun create(context: Context): MediaPipeMatteProvider {
            val modelFile = BundledMediaPipeModels.modelFile(
                context.applicationContext,
                BundledMediaPipeModels.Model.SELFIE_SEGMENTER
            )
            val modelBytes = modelFile.readBytes()
            val modelBuffer = ByteBuffer.allocateDirect(modelBytes.size).apply {
                put(modelBytes)
                rewind()
            }
            val baseOptions = BaseOptions.builder()
                .setModelAssetBuffer(modelBuffer)
                .setDelegate(Delegate.CPU)
                .build()
            val options = ImageSegmenter.ImageSegmenterOptions.builder()
                .setBaseOptions(baseOptions)
                .setRunningMode(RunningMode.IMAGE)
                .setOutputCategoryMask(false)
                .setOutputConfidenceMasks(true)
                .build()
            return MediaPipeMatteProvider(
                MediaPipeCreateGuard.create("Background removal") {
                    ImageSegmenter.createFromOptions(context.applicationContext, options)
                }
            )
        }
    }
}
