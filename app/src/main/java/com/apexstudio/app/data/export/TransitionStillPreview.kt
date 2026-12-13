package com.apexstudio.app.data.export

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import com.apexstudio.app.ai.OfflineVideoFrameDecoder
import com.apexstudio.app.data.gl.TransitionCompositeMath
import com.apexstudio.app.data.media.MediaUriResolver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/**
 * Real still-frame preview of one clip boundary for the transition picker.
 *
 * Holds the outgoing clip's frame and the incoming clip's frame (both taken
 * at the transition midpoint, decoded at preview size) as pixel arrays, and
 * renders the selected builtin transition with
 * [TransitionCompositeMath] — the same math the export shader runs. This
 * replaces the picker's previous all-or-nothing Media3 CompositionPlayer
 * preview, whose failure silently degraded the panel to an illustrative
 * placeholder that never received any source frames.
 *
 * Frames are rendered on demand per progress step and cached; switching the
 * transition type evicts the previous type's cached frames.
 */
internal class TransitionStillPreview private constructor(
    private val aPixels: IntArray,
    private val bPixels: IntArray,
    val width: Int,
    val height: Int,
) {
    private val cache = HashMap<Int, Bitmap>()
    private var blurType = -1
    private var aBlur: IntArray? = null
    private var bBlur: IntArray? = null

    /** Renders (or returns the cached) composite at [progress] for [typeIndex]. */
    fun frameAt(typeIndex: Int, progress: Float): Bitmap {
        val step = (progress.coerceIn(0f, 1f) * (STEPS - 1)).roundToInt()
        val key = typeIndex * 1024 + step
        cache[key]?.let { cached ->
            if (!cached.isRecycled) return cached
            cache.remove(key) // never hand a recycled bitmap to the UI
        }
        // Keep only the active type's frames so browsing types stays bounded.
        // Eviction drops references ONLY — never recycle(): an evicted bitmap
        // may be the exact frame Compose is still drawing (device crash
        // 13 Dec 2026: "Canvas: trying to use a recycled bitmap" / black
        // preview). GC reclaims the pixels once the UI lets go.
        val stale = cache.keys.filter { it / 1024 != typeIndex }
        stale.forEach { cache.remove(it) }
        if ((typeIndex == 2 || typeIndex == 14) && blurType != typeIndex) {
            val radius = ((if (typeIndex == 2) 0.024f else 0.012f) * width).roundToInt()
            aBlur = TransitionCompositeMath.boxBlur(aPixels, width, height, radius)
            bBlur = TransitionCompositeMath.boxBlur(bPixels, width, height, radius)
            blurType = typeIndex
        }
        val pixels = TransitionCompositeMath.composite(
            aPixels, bPixels, width, height, typeIndex,
            step.toFloat() / (STEPS - 1),
            width.toFloat() / height.toFloat(),
            if (typeIndex == 2 || typeIndex == 14) aBlur else null,
            if (typeIndex == 2 || typeIndex == 14) bBlur else null,
        )
        val bitmap = Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
        cache[key] = bitmap
        return bitmap
    }

    /**
     * Drops every cached frame reference. Deliberately does NOT recycle:
     * the picker may still be drawing the last handed-out frame, and
     * recycling it crashes Compose / blacks the preview. The preview must
     * not be used afterwards.
     */
    fun release() {
        cache.clear()
    }

    companion object {
        /** Progress is quantised to this many steps for the frame cache. */
        const val STEPS = 25

        private const val MAX_DIMENSION = 480

        internal fun create(fromFrame: Bitmap, toFrame: Bitmap): TransitionStillPreview {
            val scale = MAX_DIMENSION.toFloat() / maxOf(fromFrame.width, fromFrame.height)
            val width = if (scale >= 1f) fromFrame.width
                else (fromFrame.width * scale).roundToInt().coerceAtLeast(1)
            val height = if (scale >= 1f) fromFrame.height
                else (fromFrame.height * scale).roundToInt().coerceAtLeast(1)
            val aPixels = extractPixels(fromFrame, width, height)
            val bPixels = extractPixels(toFrame, width, height)
            return TransitionStillPreview(aPixels, bPixels, width, height)
        }

        private fun extractPixels(source: Bitmap, width: Int, height: Int): IntArray {
            val scaled = if (source.width == width && source.height == height) source
                else Bitmap.createScaledBitmap(source, width, height, true)
            val pixels = IntArray(width * height)
            scaled.getPixels(pixels, 0, width, 0, 0, width, height)
            if (scaled !== source) scaled.recycle()
            return pixels
        }
    }
}

/**
 * Decodes the two boundary frames for [sample] — each clip's frame at the
 * transition midpoint on its own source clock — and builds a
 * [TransitionStillPreview]. Returns null when either frame cannot be decoded.
 * Runs on the IO dispatcher; the caller owns the returned preview.
 */
internal suspend fun loadTransitionStillPreview(
    context: Context,
    sample: TransitionPreviewSample,
): TransitionStillPreview? = withContext(Dispatchers.IO) {
    val fromEntry = sample.plan.entries.getOrNull(0) ?: return@withContext null
    val toEntry = sample.plan.entries.getOrNull(1) ?: return@withContext null
    val midMs = (sample.transitionWindowStartMs + sample.transitionWindowEndMs) / 2L
    val fromSourceMs = fromEntry.sourceTimeAtOutputOffset(midMs - fromEntry.timelineStartMs)
    val toSourceMs = toEntry.sourceTimeAtOutputOffset(midMs - toEntry.timelineStartMs)
    val fromFrame = decodeFrame(context, fromEntry.clip.uri, fromSourceMs) ?: return@withContext null
    val toFrame = decodeFrame(context, toEntry.clip.uri, toSourceMs)
    if (toFrame == null) {
        fromFrame.recycle()
        return@withContext null
    }
    try {
        TransitionStillPreview.create(fromFrame, toFrame)
    } finally {
        fromFrame.recycle()
        toFrame.recycle()
    }
}

private fun decodeFrame(context: Context, rawUri: String, sourceTimeMs: Long): Bitmap? {
    val retriever = MediaMetadataRetriever()
    return try {
        retriever.setDataSource(context, MediaUriResolver.resolvePlayableUri(context, rawUri))
        OfflineVideoFrameDecoder.decode(retriever, sourceTimeMs * 1_000L, 640)?.bitmap
    } catch (_: Exception) {
        null
    } finally {
        runCatching { retriever.release() }
    }
}
