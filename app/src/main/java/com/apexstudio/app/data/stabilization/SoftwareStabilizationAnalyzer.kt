package com.apexstudio.app.data.stabilization

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.os.Build
import com.apexstudio.app.data.media.MediaUriResolver
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Android side of gyro-less software stabilization: clip ke trim
 * range se chhote grayscale frames nikaal kar
 * [FrameMotionEstimator] se camera path banata hai. Koi OpenCV/native
 * dependency nahi — MediaMetadataRetriever + pure Kotlin maths.
 *
 * Bounded kaam: sample interval [MotionStabilizationAnalyzer.sampleIntervalMs]
 * se capped hai (zyada se zyada ~1500 frames), har frame par
 * cancellation check hota hai, aur sirf pichla frame memory mein
 * rehta hai. Lambi clip par analysis waqt le sakta hai — panel
 * "Analyzing video motion…" dikhata hai, jhooti tayyari nahi.
 */
object SoftwareStabilizationAnalyzer {

    private const val MAX_FRAME_SIDE = 128
    private const val MIN_FRAME_SIDE = 36

    /**
     * Returns the cumulative motion path over [trimStartMs, trimEndMs]
     * (source time), or null when the source cannot be read or no
     * usable motion could be estimated. Cancellation propagates.
     */
    suspend fun analyze(
        context: Context,
        uriString: String,
        trimStartMs: Long,
        trimEndMs: Long
    ): List<MotionPathPoint>? = withContext(Dispatchers.Default) {
        val retriever = MediaMetadataRetriever()
        try {
            val playable = MediaUriResolver.resolvePlayableUri(context, uriString)
            retriever.setDataSource(context, playable)

            val durationMs = retriever
                .extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
            val startMs = trimStartMs.coerceAtLeast(0L)
            val endMs = when {
                trimEndMs > startMs -> trimEndMs
                durationMs > startMs -> durationMs
                else -> return@withContext null
            }
            val (frameWidth, frameHeight) = targetFrameSize(retriever)
            val intervalMs = MotionStabilizationAnalyzer.sampleIntervalMs(endMs - startMs)

            val samples = ArrayList<Pair<Long, FrameMotionEstimator.Shift?>>()
            var prevFrame: GrayFrame? = null
            var actualWidth = frameWidth
            var actualHeight = frameHeight
            var usableShifts = 0
            var timeMs = startMs
            while (timeMs <= endMs) {
                currentCoroutineContext().ensureActive()
                val frame = extractGrayFrame(retriever, timeMs * 1000L, frameWidth, frameHeight)
                if (frame != null) {
                    actualWidth = frame.width
                    actualHeight = frame.height
                    val shift = prevFrame?.let { FrameMotionEstimator.estimateShift(it, frame) }
                    if (shift != null) usableShifts++
                    samples.add(timeMs to shift)
                    prevFrame = frame
                }
                if (timeMs == endMs) break
                timeMs = minOf(endMs, timeMs + intervalMs)
            }
            if (samples.size < 2 || usableShifts == 0) return@withContext null
            MotionStabilizationAnalyzer.buildPath(samples, actualWidth, actualHeight)
                .takeIf { it.size >= 2 }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    /** Aspect-preserving small frame size from source metadata. */
    private fun targetFrameSize(retriever: MediaMetadataRetriever): Pair<Int, Int> {
        val srcW = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
            ?.toIntOrNull() ?: 0
        val srcH = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
            ?.toIntOrNull() ?: 0
        val rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)
            ?.toIntOrNull() ?: 0
        val (w, h) = if (rotation == 90 || rotation == 270) srcH to srcW else srcW to srcH
        if (w <= 0 || h <= 0) return MAX_FRAME_SIDE to (MAX_FRAME_SIDE * 9 / 16)
        val scale = MAX_FRAME_SIDE.toFloat() / max(w, h).toFloat()
        return (w * scale).roundToInt().coerceAtLeast(MIN_FRAME_SIDE) to
            (h * scale).roundToInt().coerceAtLeast(MIN_FRAME_SIDE)
    }

    private fun extractGrayFrame(
        retriever: MediaMetadataRetriever,
        timeUs: Long,
        width: Int,
        height: Int
    ): GrayFrame? {
        val bitmap = try {
            if (Build.VERSION.SDK_INT >= 27) {
                retriever.getScaledFrameAtTime(
                    timeUs,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                    width,
                    height
                )
            } else {
                val full = retriever.getFrameAtTime(
                    timeUs,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC
                ) ?: return null
                val scaled = Bitmap.createScaledBitmap(full, width, height, true)
                if (scaled !== full) full.recycle()
                scaled
            }
        } catch (e: Exception) {
            null
        } ?: return null
        return try {
            val w = bitmap.width
            val h = bitmap.height
            val ints = IntArray(w * h)
            bitmap.getPixels(ints, 0, w, 0, 0, w, h)
            val pixels = ByteArray(w * h)
            for (i in ints.indices) {
                val c = ints[i]
                val lum = (0.299f * ((c shr 16) and 0xFF) +
                    0.587f * ((c shr 8) and 0xFF) +
                    0.114f * (c and 0xFF)).toInt().coerceIn(0, 255)
                pixels[i] = lum.toByte()
            }
            GrayFrame(w, h, pixels)
        } catch (e: Exception) {
            null
        } finally {
            bitmap.recycle()
        }
    }
}
