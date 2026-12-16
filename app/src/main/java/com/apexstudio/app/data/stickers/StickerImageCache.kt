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
        if (bitmap != null) cache.put(assetPath, bitmap)
        return bitmap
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

    companion object {
        /** Decoded-bitmap budget for the cache (kilobytes). */
        private const val MAX_SIZE_KB = 8 * 1024
    }
}
