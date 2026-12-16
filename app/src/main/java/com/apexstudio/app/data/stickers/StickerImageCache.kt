package com.apexstudio.app.data.stickers

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import java.io.File

/**
 * In-memory cache of decoded sticker images (512px RGBA each).
 *
 * Loaded lazily from `assets/stickers/...` on the calling thread — call
 * from a background dispatcher for first loads; subsequent reads are
 * cache hits.
 */
class StickerImageCache(context: Context) {

    private val appContext = context.applicationContext

    // Byte-based budget: a 512×512 RGBA sticker is ~1 MB, so the cache
    // holds roughly MAX_SIZE_KB worth of decoded sticker bitmaps instead of a fixed
    // entry count that could balloon on large bitmaps.
    private val cache = object : LruCache<String, Bitmap>(MAX_SIZE_KB) {
        override fun sizeOf(key: String, value: Bitmap): Int =
            (value.byteCount / 1024).coerceAtLeast(1)
    }

    /**
     * Decode the sticker image at [assetPath] (e.g. "stickers/love/red-heart.webp"),
     * or null when the asset is missing / undecodable.
     */
    @Synchronized
    fun get(assetPath: String): Bitmap? {
        cache.get(assetPath)?.let { return it }
        val bitmap = try {
            // Downloaded sticker packs (stickerpack://…) and downloaded
            // online stickers (absolute file path) live on disk, not in
            // assets. Preview (StickerCanvas) and export (StickerGlEffect)
            // both decode through here, so resolving the file here is what
            // makes a downloaded sticker appear in BOTH places.
            val file = StickerAssetResolver.downloadedFile(appContext, assetPath)
                ?: confinedAppFile(assetPath)
            if (file != null) {
                BitmapFactory.decodeFile(file.absolutePath)
            } else {
                appContext.assets.open(assetPath).use { input ->
                    BitmapFactory.decodeStream(input)
                }
            }
        } catch (_: Exception) {
            null
        }
        // Glassy premium stickers decode with very low alpha (mean
        // 34-67/255) and vanish on dark video in preview AND export.
        // Boosting here keeps both paths identical: preview canvas,
        // export GL sprite and quick tray all decode through this cache.
        val displayBitmap = bitmap?.let { boostLowAlpha(it) }
        if (displayBitmap != null) cache.put(assetPath, displayBitmap)
        return displayBitmap
    }

    /**
     * Absolute paths (online stickers in cacheDir) are only decoded when
     * canonically inside app-private storage — a crafted project layer
     * must not be able to bake an arbitrary readable image into an export.
     */
    private fun confinedAppFile(assetPath: String): File? {
        if (!assetPath.startsWith("/")) return null
        return try {
            val candidate = File(assetPath).canonicalFile
            if (!candidate.isFile) return null
            val roots = listOfNotNull(
                appContext.cacheDir, appContext.filesDir,
                appContext.getExternalFilesDir(null)
            ).map { it.canonicalFile }
            candidate.takeIf { file ->
                roots.any { root -> file.path.startsWith(root.path + File.separator) }
            }
        } catch (_: Exception) {
            null
        }
    }

    @Synchronized
    fun evictAll() = cache.evictAll()

    /**
     * If the sticker's visible pixels are mostly translucent (glassy
     * premium art), scale alpha up toward a mean visible alpha of
     * ~200/255; the 2.6x factor cap means the most glassy art
     * (mean ~34/255) lands near ~88/255 instead — still clearly
     * visible, without blowing out its glass look. RGB preserved; opaque
     * stickers are returned untouched. getPixels/setPixels work in
     * non-premultiplied ARGB, so boosting alpha alone is correct.
     */
    private fun boostLowAlpha(src: Bitmap): Bitmap {
        if (!src.hasAlpha() || src.width <= 0 || src.height <= 0) return src
        val pixels = IntArray(src.width * src.height)
        src.getPixels(pixels, 0, src.width, 0, 0, src.width, src.height)
        var alphaSum = 0L
        var visible = 0
        for (px in pixels) {
            val a = px ushr 24
            if (a > 10) { alphaSum += a; visible++ }
        }
        if (visible == 0) return src
        val meanAlpha = alphaSum.toFloat() / visible
        if (meanAlpha >= LOW_ALPHA_MEAN_THRESHOLD) return src
        val factor = (TARGET_MEAN_ALPHA / meanAlpha).coerceAtMost(MAX_ALPHA_BOOST)
        for (i in pixels.indices) {
            val px = pixels[i]
            val a = px ushr 24
            if (a > 0) {
                val boosted = (a * factor).toInt().coerceIn(0, 255)
                pixels[i] = (boosted shl 24) or (px and 0x00FFFFFF)
            }
        }
        val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        out.setPixels(pixels, 0, src.width, 0, 0, src.width, src.height)
        return out
    }

    companion object {
        private const val LOW_ALPHA_MEAN_THRESHOLD = 120f
        private const val TARGET_MEAN_ALPHA = 200f
        private const val MAX_ALPHA_BOOST = 2.6f
        /** Decoded-bitmap budget for the cache (kilobytes). */
        private const val MAX_SIZE_KB = 8 * 1024
    }
}
