package com.apexstudio.app.data.export

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.util.LruCache
import com.apexstudio.app.ai.OfflineVideoFrameDecoder
import com.apexstudio.app.data.gl.TransitionCompositeMath
import com.apexstudio.app.data.media.MediaUriResolver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.max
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
    // Preview animation and card thumbnails call frameAt/glFrameAt
    // concurrently from Dispatchers.Default on this shared instance;
    // every cache access is serialized on this lock.
    private val cacheLock = Any()
    private val cache = LruCache<Int, Bitmap>(96)
    private val glCache = LruCache<String, Bitmap>(96)

    /** Boundary frames as bitmaps for the GL picker renderer. */
    val fromBitmap: Bitmap by lazy {
        Bitmap.createBitmap(aPixels, width, height, Bitmap.Config.ARGB_8888)
    }
    val toBitmap: Bitmap by lazy {
        Bitmap.createBitmap(bPixels, width, height, Bitmap.Config.ARGB_8888)
    }

    /**
     * Real GL Pro shader frame at [progress], rendered offscreen with
     * the exact export shader on these boundary frames. Cached per
     * shader+step; null when GL rendering is unavailable.
     */
    fun glFrameAt(context: Context, glId: String, progress: Float): Bitmap? {
        val step = (progress.coerceIn(0f, 1f) * (STEPS - 1)).roundToInt()
        val key = "$glId#$step"
        synchronized(cacheLock) {
            glCache.get(key)?.let { cached ->
                if (!cached.isRecycled) return cached
                glCache.remove(key)
            }
        }
        val rendered = com.apexstudio.app.data.gl.TransitionPickerGlRenderer.render(
            context, glId, fromBitmap, toBitmap,
            step.toFloat() / (STEPS - 1), width, height
        ) ?: return null
        synchronized(cacheLock) {
            // LruCache automatically evicts least-recently-used entries at cap 96
            // without calling recycle(), keeping frames safe for Compose draws.
            glCache.put(key, rendered)
        }
        return rendered
    }
    /**
     * Picker frame that can NEVER be black unless a solid-midpoint
     * design is selected (RealFix): GL Pro offscreen rendering failing
     * (EGL not current, uninitialised packed texture) used to hand a
     * black bitmap to Compose. Fall back through the SAME A/B boundary
     * stills with the exact export CPU math, then to the plain A frame.
     * Fade-to-black / flash-to-white midpoints stay by design: an
     * intentional solid frame is returned as rendered, not replaced.
     */
    fun frameAtSafe(
        context: Context,
        typeIndex: Int?,
        glId: String?,
        progress: Float,
        intensity: Float = 1f,
    ): Bitmap {
        val p = progress.coerceIn(0f, 1f)
        val rendered = if (glId != null) {
            glFrameAt(context, glId, p)
        } else {
            typeIndex?.let { frameAt(it, p, intensity) }
        }
        val intentionalSolid = when {
            typeIndex == 5 ->
                com.apexstudio.app.data.gl.TransitionWindowMath
                    .isIntentionalSolidFrame("fade_black", p)
            typeIndex == 6 ->
                com.apexstudio.app.data.gl.TransitionWindowMath
                    .isIntentionalSolidFrame("fade_white", p)
            glId != null ->
                com.apexstudio.app.data.gl.TransitionWindowMath
                    .isIntentionalSolidFrame("glpro_$glId", p)
            else -> false
        }
        if (rendered != null && !rendered.isRecycled &&
            (intentionalSolid || !isMostlyBlack(rendered))
        ) return rendered
        val cpu = frameAt(0, p, intensity) // exact export crossfade math on the same A/B frames
        if (!cpu.isRecycled && !isMostlyBlack(cpu)) return cpu
        return frameAt(0, 0f, intensity)  // the verified, non-black outgoing still
    }

    private var blurType = -1
    private var aBlur: IntArray? = null
    private var bBlur: IntArray? = null

    /** Renders (or returns the cached) composite at [progress] for [typeIndex]. */
    fun frameAt(
        typeIndex: Int,
        progress: Float,
        intensity: Float = 1f,
    ): Bitmap = synchronized(cacheLock) { frameAtLocked(typeIndex, progress, intensity) }

    private fun frameAtLocked(
        typeIndex: Int,
        progress: Float,
        intensity: Float,
    ): Bitmap {
        val p = progress.coerceIn(0f, 1f)
        val step = (p * (STEPS - 1)).roundToInt()
        val strength = intensity.coerceIn(0f, 1f)
        val strengthBucket = (strength * 100f).roundToInt().coerceIn(0, 999)
        val key = typeIndex * 1_000_000 + step * 1_000 + strengthBucket
        cache.get(key)?.let { cached ->
            if (!cached.isRecycled) return cached
            cache.remove(key) // never hand a recycled bitmap to the UI
        }
        // Keep only the active type's frames so browsing types stays bounded.
        // Eviction drops references ONLY — never recycle(): an evicted bitmap
        // may be the exact frame Compose is still drawing (device crash
        // 13 Dec 2026: "Canvas: trying to use a recycled bitmap" / black
        // preview). GC reclaims the pixels once the UI lets go.
        val stale = cache.snapshot().keys.filter { it / 1_000_000 != typeIndex }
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
            strength,
        )
        val bitmap = Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
        cache.put(key, bitmap)
        return bitmap
    }

    /**
     * Drops every cached frame reference. Deliberately does NOT recycle:
     * the picker may still be drawing the last handed-out frame, and
     * recycling it crashes Compose / blacks the preview. The preview must
     * not be used afterwards.
     */
    fun release() {
        synchronized(cacheLock) {
            cache.evictAll()
            glCache.evictAll()
        }
    }

    companion object {
        /** Progress is quantised to this many steps for the frame cache. */
        const val STEPS = 25

        /** Releases pooled MediaMetadataRetriever instances (e.g., when closing the picker). */
        fun releaseDecoderPool() {
            TransitionDecoderPool.releaseAll()
        }

        private const val MAX_DIMENSION = 480

        /**
         * Bright demo frame pair (orange A / teal B with shapes) used
         * only when the user's boundary frames cannot be decoded. The
         * selected transition still renders for real on these frames —
         * never a dark/static placeholder box.
         */
        internal fun demo(width: Int = 320, height: Int = 180): TransitionStillPreview =
            demoInstance ?: buildDemo(width, height).also { demoInstance = it }

        @Volatile private var demoInstance: TransitionStillPreview? = null

        private fun buildDemo(width: Int, height: Int): TransitionStillPreview {
            fun frame(base: Int, accent: Int, circleCx: Float): IntArray {
                val pixels = IntArray(width * height)
                for (y in 0 until height) {
                    for (x in 0 until width) {
                        val gradient = (x + y).toFloat() / (width + height)
                        val dx = x - width * circleCx
                        val dy = y - height * 0.5f
                        val inCircle = dx * dx + dy * dy < (height * 0.30f) * (height * 0.30f)
                        val stripe = ((x / 48) % 2 == 0)
                        pixels[y * width + x] = when {
                            inCircle -> accent
                            stripe -> shade(base, 0.82f + gradient * 0.18f)
                            else -> shade(base, 1.0f - gradient * 0.15f)
                        }
                    }
                }
                return pixels
            }
            return TransitionStillPreview(
                frame(0xFFF59E0B.toInt(), 0xFFFFFFFF.toInt(), 0.35f),
                frame(0xFF0EA5A4.toInt(), 0xFFFEF08A.toInt(), 0.65f),
                width, height
            )
        }

        private fun shade(argb: Int, factor: Float): Int {
            val r = (((argb shr 16) and 0xFF) * factor).toInt().coerceIn(0, 255)
            val g = (((argb shr 8) and 0xFF) * factor).toInt().coerceIn(0, 255)
            val b = ((argb and 0xFF) * factor).toInt().coerceIn(0, 255)
            return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        }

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

/**
 * Samples a coarse grid (plus centre/corners) and reports whether (almost)
 * every sampled pixel is effectively black or transparent. A single bright
 * sample is enough to call the frame good: real dark scenes still have some
 * non-black detail, whereas a failed decode / uninitialised buffer is
 * uniformly black (or alpha 0). Never returns true for a 1x1 non-black frame.
 */
internal fun isMostlyBlack(bitmap: Bitmap): Boolean {
    if (bitmap.isRecycled || bitmap.width <= 0 || bitmap.height <= 0) return true
    val w = bitmap.width
    val h = bitmap.height
    // Centre + corners first (cheap), then a coarse grid for the verdict.
    val points = ArrayList<Pair<Int, Int>>(64)
    fun add(x: Int, y: Int) { points.add(x.coerceIn(0, w - 1) to y.coerceIn(0, h - 1)) }
    add(w / 2, h / 2)
    add(0, 0); add(w - 1, 0); add(0, h - 1); add(w - 1, h - 1)
    val stepX = max(1, w / 12)
    val stepY = max(1, h / 12)
    var y = stepY / 2
    while (y < h) {
        var x = stepX / 2
        while (x < w) { add(x, y); x += stepX }
        y += stepY
    }
    var dark = 0
    for ((x, yy) in points) {
        val p = runCatching { bitmap.getPixel(x, yy) }.getOrElse { return true }
        val a = (p ushr 24) and 0xFF
        val r = (p shr 16) and 0xFF
        val g = (p shr 8) and 0xFF
        val b = p and 0xFF
        // Transparent counts as black: packed frames with alpha 0 render black.
        if (a == 0 || (r <= 12 && g <= 12 && b <= 12)) dark++
    }
    if (dark == 0) return false
    return dark.toFloat() / points.size.toFloat() >= 0.95f
}

/**
 * Bounded LRU pool of [MediaMetadataRetriever] instances keyed by resolved URI
 * to avoid per-frame decoder creation/teardown while browsing transitions.
 */
private object TransitionDecoderPool {
    private const val MAX_POOL_SIZE = 4
    private val lock = Any()
    private val pool = object : LinkedHashMap<String, MediaMetadataRetriever>(MAX_POOL_SIZE, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, MediaMetadataRetriever>?): Boolean {
            if (size > MAX_POOL_SIZE) {
                eldest?.value?.let { runCatching { it.release() } }
                return true
            }
            return false
        }
    }

    fun acquire(context: Context, key: String, resolvedUri: android.net.Uri): MediaMetadataRetriever? =
        synchronized(lock) {
            pool[key]?.let { return it }
            val created = MediaMetadataRetriever()
            return try {
                created.setDataSource(context, resolvedUri)
                pool[key] = created
                created
            } catch (_: Exception) {
                runCatching { created.release() }
                null
            }
        }

    fun evict(key: String) {
        synchronized(lock) {
            pool.remove(key)?.let { runCatching { it.release() } }
        }
    }

    fun releaseAll() {
        synchronized(lock) {
            pool.values.forEach { runCatching { it.release() } }
            pool.clear()
        }
    }
}

@Synchronized private fun decodeFrame(context: Context, rawUri: String, sourceTimeMs: Long): Bitmap? {
    val resolvedUri = MediaUriResolver.resolvePlayableUri(context, rawUri)
    val poolKey = resolvedUri.toString()
    val retriever = TransitionDecoderPool.acquire(context, poolKey, resolvedUri) ?: return null
    try {
        val baseUs = sourceTimeMs * 1_000L
        // Exact time first, then +/-500ms (spec), then +/-1s as a last resort:
        // a boundary frame is often black at a seek landing / GOP edge while
        // a frame half a second away is a perfectly good representative.
        val offsetsUs = longArrayOf(0L, -500_000L, 500_000L, -1_000_000L, 1_000_000L)
        for (offsetUs in offsetsUs) {
            val timeUs = (baseUs + offsetUs).coerceAtLeast(0L)
            val candidates = listOf<() -> Bitmap?>(
                { OfflineVideoFrameDecoder.decode(retriever, timeUs, 640)?.bitmap },
                {
                    retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                },
                { decodeScaledFrame(retriever, timeUs) },
            )
            for (candidate in candidates) {
                val bitmap = runCatching(candidate).getOrNull() ?: continue
                if (bitmap.isRecycled) continue
                if (isMostlyBlack(bitmap)) {
                    // Safe to recycle rejected frame never handed to Compose.
                    runCatching { bitmap.recycle() }
                    continue
                }
                return downscaleIfNeeded(bitmap)
            }
        }
        return null
    } catch (_: Exception) {
        TransitionDecoderPool.evict(poolKey)
        return null
    }
}

/** getScaledFrameAtTime exists only on newer APIs; invoke reflectively if present. */
private fun decodeScaledFrame(retriever: MediaMetadataRetriever, timeUs: Long): Bitmap? {
    val srcW = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
        ?.toIntOrNull() ?: return null
    val srcH = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
        ?.toIntOrNull() ?: return null
    if (srcW <= 0 || srcH <= 0) return null
    val scale = 640f / max(srcW, srcH).toFloat()
    val w = if (scale >= 1f) srcW else (srcW * scale).roundToInt().coerceAtLeast(1)
    val h = if (scale >= 1f) srcH else (srcH * scale).roundToInt().coerceAtLeast(1)
    val method = runCatching {
        retriever.javaClass.getMethod(
            "getScaledFrameAtTime",
            java.lang.Long.TYPE, java.lang.Integer.TYPE,
            java.lang.Integer.TYPE, java.lang.Integer.TYPE,
        )
    }.getOrNull() ?: return null
    return runCatching {
        method.invoke(
            retriever, timeUs,
            MediaMetadataRetriever.OPTION_CLOSEST_SYNC, w, h,
        ) as? Bitmap
    }.getOrNull()
}

private fun downscaleIfNeeded(bitmap: Bitmap): Bitmap {
    val maxDim = 1280
    val longest = max(bitmap.width, bitmap.height)
    if (longest <= maxDim) return bitmap
    val scale = maxDim.toFloat() / longest.toFloat()
    val w = (bitmap.width * scale).roundToInt().coerceAtLeast(1)
    val h = (bitmap.height * scale).roundToInt().coerceAtLeast(1)
    val scaled = runCatching { Bitmap.createScaledBitmap(bitmap, w, h, true) }.getOrNull()
        ?: return bitmap
    // Original was never handed out, so recycling it here is safe.
    runCatching { bitmap.recycle() }
    return scaled
}
