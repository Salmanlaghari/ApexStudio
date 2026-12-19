package com.apexstudio.app.data.stabilization

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.Log
import com.apexstudio.app.data.media.MediaUriResolver
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/**
 * Extracts downscaled grayscale frames for software stabilization
 * (the frame-analysis path for videos without gyro metadata).
 * Sampling is capped by [SoftwareStabilization.sampleTimesMs]
 * (<=240 frames, >=100ms apart) and cancellable between frames.
 * Returns null when the source cannot be read or too few frames
 * decode — the cache maps that to FAILED, never a crash.
 */
object AndroidSoftwareStabilization {

    private const val TAG = "SoftwareStabilization"

    suspend fun analyzePath(
        context: Context,
        uriString: String,
        trimStartMs: Long,
        trimEndMs: Long
    ): List<SoftwarePathSample>? = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        try {
            val playable = MediaUriResolver.resolvePlayableUri(context, uriString)
            val parsed = Uri.parse(playable.toString())
            when {
                playable.toString().startsWith("/") ->
                    retriever.setDataSource(playable.toString())
                parsed.scheme == "file" ->
                    retriever.setDataSource(parsed.path ?: playable.toString())
                else -> retriever.setDataSource(context, playable)
            }
            val durationMs = retriever
                .extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
            val start = trimStartMs.coerceAtLeast(0L)
            val end = when {
                trimEndMs > start -> trimEndMs
                durationMs > start -> durationMs
                else -> start
            }.let { if (durationMs > 0L) it.coerceAtMost(durationMs) else it }
            if (end <= start) return@withContext null

            val frames = ArrayList<GrayFrame>()
            for (timeMs in SoftwareStabilization.sampleTimesMs(start, end)) {
                currentCoroutineContext().ensureActive()
                val bitmap = decodeSmallFrame(retriever, timeMs) ?: continue
                try {
                    frames.add(bitmap.toGrayFrame(timeMs))
                } finally {
                    bitmap.recycle()
                }
            }
            if (frames.size < 2) return@withContext null
            withContext(Dispatchers.Default) {
                SoftwareStabilization.pathFromFrames(frames)
                    .takeIf { it.size >= 2 }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: OutOfMemoryError) {
            // OOM is an Error, not an Exception: keep the
            // never-a-crash contract at the analyzePath level too
            // (Kilo SUGGESTION, PR #543).
            Log.w(TAG, "Software stabilization analysis out of memory", e)
            null
        } catch (e: Exception) {
            Log.w(TAG, "Software stabilization analysis failed", e)
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun decodeSmallFrame(
        retriever: MediaMetadataRetriever,
        timeMs: Long
    ): Bitmap? = try {
        val timeUs = timeMs * 1_000L
        val scaled = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            retriever.getScaledFrameAtTime(
                timeUs,
                MediaMetadataRetriever.OPTION_CLOSEST,
                SoftwareStabilization.FRAME_WIDTH,
                SoftwareStabilization.FRAME_HEIGHT
            )
        } else null
        scaled ?: retriever.getFrameAtTime(
            timeUs,
            MediaMetadataRetriever.OPTION_CLOSEST
        )?.let { full ->
            val small = Bitmap.createScaledBitmap(
                full,
                SoftwareStabilization.FRAME_WIDTH,
                SoftwareStabilization.FRAME_HEIGHT,
                true
            )
            if (small !== full) full.recycle()
            small
        }
    } catch (e: OutOfMemoryError) {
        // Pre-API 27 has no scaled-frame decode; a 4K full frame can
        // OOM on low-memory devices. Fail this frame, not the app
        // (Kilo SUGGESTION, PR #543).
        Log.w(TAG, "Frame decode at ${timeMs}ms out of memory", e)
        null
    } catch (e: Exception) {
        Log.w(TAG, "Frame decode at ${timeMs}ms failed", e)
        null
    }

    private fun Bitmap.toGrayFrame(sourceTimeMs: Long): GrayFrame {
        val w = width
        val h = height
        val argb = IntArray(w * h)
        getPixels(argb, 0, w, 0, 0, w, h)
        val pixels = FloatArray(w * h)
        for (i in argb.indices) {
            val c = argb[i]
            val r = (c shr 16) and 0xFF
            val g = (c shr 8) and 0xFF
            val b = c and 0xFF
            pixels[i] = 0.299f * r + 0.587f * g + 0.114f * b
        }
        return GrayFrame(sourceTimeMs, w, h, pixels)
    }
}
