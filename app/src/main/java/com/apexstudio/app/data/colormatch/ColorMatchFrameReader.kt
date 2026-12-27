package com.apexstudio.app.data.colormatch

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import com.apexstudio.app.data.media.MediaUriResolver
import com.apexstudio.app.data.photoedit.PhotoEditRenderer
import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.domain.model.MediaClip
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream

/**
 * Real pixel source for Colour Match.
 *
 * Reads both media kinds the match needs:
 * - still images (gallery reference, photo clip, image overlay) through
 *   [PhotoEditRenderer] (content://, file:// and raw paths, EXIF, edits);
 * - video clips through [MediaMetadataRetriever] at several interior
 *   trim times, with URI-scheme-aware data sources and fallbacks.
 *
 * Every method returns null / an empty list only when the media truly
 * cannot be decoded.
 */
object ColorMatchFrameReader {

    const val DEFAULT_SAMPLE_MAX_DIM = 320

    private val IMAGE_EXTENSIONS = setOf(
        "jpg", "jpeg", "png", "webp", "bmp", "gif", "heic", "heif", "avif"
    )

    /** True for a photo clip, and for an overlay whose URI is a still image. */
    fun isStillClip(context: Context, clip: MediaClip): Boolean = when (clip.type) {
        ClipType.IMAGE -> true
        ClipType.VIDEO -> false
        ClipType.AUDIO, ClipType.SFX -> false
        ClipType.OVERLAY -> looksLikeImage(context, clip.uri)
    }

    /** True when the URI points at a still image (MIME type or file extension). */
    fun looksLikeImage(context: Context, rawUri: String): Boolean {
        if (rawUri.isBlank()) return false
        val parsed = runCatching { Uri.parse(rawUri) }.getOrNull() ?: return false
        val mime = runCatching { context.contentResolver.getType(parsed) }.getOrNull()
        if (!mime.isNullOrBlank()) {
            if (mime.startsWith("image/")) return true
            if (mime.startsWith("video/")) return false
        }
        val name = parsed.lastPathSegment ?: rawUri
        val extension = name.substringAfterLast('.', "").lowercase()
        return extension in IMAGE_EXTENSIONS
    }

    /** Decodes a gallery reference image (content://, file:// or raw path). */
    suspend fun readImageBitmap(
        context: Context,
        uriString: String,
        maxDim: Int = DEFAULT_SAMPLE_MAX_DIM
    ): Bitmap? = withContext(Dispatchers.IO) {
        PhotoEditRenderer.loadBitmap(context, uriString, maxDim)
            ?: decodeThroughCacheCopy(context, uriString, maxDim)
    }

    /**
     * Frames used for Colour Match stats and preview: one rendered still for
     * photo clips, up to three interior frames for video clips.
     * The caller owns (and must recycle) the returned bitmaps.
     */
    suspend fun sampleClipFrames(
        context: Context,
        clip: MediaClip,
        maxDim: Int = DEFAULT_SAMPLE_MAX_DIM
    ): List<Bitmap> = withContext(Dispatchers.IO) {
        val still = isStillClip(context, clip)
        if (still) {
            readStillClipFrame(context, clip, maxDim)?.let { return@withContext listOf(it) }
        }
        val videoFrames = sampleVideoFrames(context, clip, maxDim)
        if (videoFrames.isNotEmpty()) return@withContext videoFrames
        // Last resort: a still image saved without an image type or extension.
        if (!still) {
            readStillClipFrame(context, clip, maxDim)?.let { return@withContext listOf(it) }
        }
        emptyList()
    }

    /** Pixel buffer of a bitmap, safe for hardware bitmaps and zero-size inputs. */
    fun samplePixels(bitmap: Bitmap): IntArray {
        val source = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            bitmap.config == Bitmap.Config.HARDWARE
        ) {
            try {
                bitmap.copy(Bitmap.Config.ARGB_8888, false) ?: bitmap
            } catch (_: Exception) {
                bitmap
            }
        } else bitmap
        try {
            val width = source.width
            val height = source.height
            if (width <= 0 || height <= 0) return IntArray(0)
            val pixels = IntArray(width * height)
            source.getPixels(pixels, 0, width, 0, 0, width, height)
            return pixels
        } finally {
            if (source !== bitmap && !source.isRecycled) source.recycle()
        }
    }

    private suspend fun readStillClipFrame(
        context: Context,
        clip: MediaClip,
        maxDim: Int
    ): Bitmap? {
        // Photo clips share PhotoEditRenderer with preview/export, so the
        // match works on the same pixels the user sees.
        val rendered = try {
            PhotoEditRenderer.renderEdited(
                context = context,
                uriString = clip.uri,
                settings = clip.photoEdit,
                maxDim = maxDim
            )
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
        if (rendered != null) return rendered
        val resolved = resolvePlayableUri(context, clip.uri) ?: clip.uri
        return readImageBitmap(context, resolved, maxDim)
    }

    private suspend fun sampleVideoFrames(
        context: Context,
        clip: MediaClip,
        maxDim: Int
    ): List<Bitmap> {
        val resolved = resolvePlayableUri(context, clip.uri) ?: return emptyList()
        val parsed = runCatching { Uri.parse(resolved) }.getOrNull() ?: return emptyList()
        val retriever = MediaMetadataRetriever()
        return try {
            setDataSource(context, retriever, parsed)
            val durationMs = runCatching {
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                    ?.toLongOrNull()
            }.getOrNull()?.takeIf { it > 0L } ?: 0L
            val frames = ArrayList<Bitmap>(3)
            for (timeMs in sampleTimes(clip, durationMs)) {
                val frame = frameAt(retriever, timeMs, maxDim)
                if (frame != null) frames.add(frame)
                if (frames.size >= 3) break
            }
            frames
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            emptyList()
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun sampleTimes(clip: MediaClip, durationMs: Long): List<Long> {
        val maxTime = if (durationMs > 0L) (durationMs - 1L).coerceAtLeast(0L) else null
        val rawStart = clip.trimStartMs.coerceAtLeast(0L)
        val start = if (maxTime != null) rawStart.coerceAtMost(maxTime) else rawStart
        val rawEnd = when {
            clip.trimEndMs > start -> clip.trimEndMs
            clip.durationMs > start -> clip.durationMs
            maxTime != null && maxTime > start -> maxTime
            else -> start + 1L
        }
        val end = if (maxTime != null) rawEnd.coerceAtMost(maxTime) else rawEnd
        val span = (end - start).coerceAtLeast(1L)
        return listOf(
            start + span / 4,
            start + span / 2,
            start + span * 3 / 4,
            start
        ).distinct()
    }

    private fun frameAt(retriever: MediaMetadataRetriever, timeMs: Long, maxDim: Int): Bitmap? {
        val safeMs = timeMs.coerceAtLeast(0L)
        val timeUs = if (safeMs > Long.MAX_VALUE / 1_000L) Long.MAX_VALUE else safeMs * 1_000L
        val raw = frameAtOption(retriever, timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            ?: frameAtOption(retriever, timeUs, MediaMetadataRetriever.OPTION_PREVIOUS_SYNC)
            ?: frameAtOption(retriever, timeUs, MediaMetadataRetriever.OPTION_CLOSEST)
            ?: runCatching { retriever.getFrameAtTime(timeUs) }.getOrNull()
            ?: if (timeUs > 0L) {
                frameAtOption(retriever, 0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            } else null
        return raw?.let { scaleForSampling(it, maxDim) }
    }

    private fun frameAtOption(
        retriever: MediaMetadataRetriever,
        timeUs: Long,
        option: Int
    ): Bitmap? = try {
        retriever.getFrameAtTime(timeUs, option)
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        null
    }

    private fun scaleForSampling(src: Bitmap, maxDim: Int): Bitmap {
        val width = src.width
        val height = src.height
        if (width <= 0 || height <= 0) return src
        val longest = maxOf(width, height)
        if (longest <= maxDim) return src
        val scale = maxDim.toFloat() / longest.toFloat()
        val targetW = (width * scale).toInt().coerceAtLeast(1)
        val targetH = (height * scale).toInt().coerceAtLeast(1)
        val scaled = try {
            Bitmap.createScaledBitmap(src, targetW, targetH, true)
        } catch (_: Exception) {
            return src
        }
        if (scaled !== src) src.recycle()
        return scaled
    }

    private fun setDataSource(
        context: Context,
        retriever: MediaMetadataRetriever,
        uri: Uri
    ) {
        val scheme = uri.scheme
        val path = uri.path
        when {
            scheme.isNullOrEmpty() -> retriever.setDataSource(uri.toString())
            scheme == "file" && !path.isNullOrBlank() -> retriever.setDataSource(path)
            else -> retriever.setDataSource(context, uri)
        }
    }

    private fun resolvePlayableUri(context: Context, rawUri: String): String? {
        if (rawUri.isBlank()) return null
        val resolved = runCatching {
            MediaUriResolver.resolvePlayableUri(context, rawUri)
        }.getOrNull()
        if (resolved != null && resolved != Uri.EMPTY) return resolved.toString()
        return rawUri
    }

    /**
     * Some photo providers allow only one stream open; copy the bytes once
     * into a cache file and decode from disk when the direct path failed.
     */
    private suspend fun decodeThroughCacheCopy(
        context: Context,
        uriString: String,
        maxDim: Int
    ): Bitmap? {
        val uri = runCatching { Uri.parse(uriString) }.getOrNull() ?: return null
        val input = openStream(context, uri) ?: return null
        val temp = try {
            File.createTempFile("colour_match_", ".image", context.cacheDir)
        } catch (_: Exception) {
            input.close()
            return null
        }
        return try {
            input.use { source ->
                FileOutputStream(temp).use { target -> source.copyTo(target) }
            }
            PhotoEditRenderer.loadBitmap(context, Uri.fromFile(temp).toString(), maxDim)
        } catch (_: Exception) {
            null
        } finally {
            runCatching { temp.delete() }
        }
    }

    private fun openStream(context: Context, uri: Uri): InputStream? = try {
        when (uri.scheme) {
            null, "" -> File(uri.toString()).inputStream()
            "file" -> File(uri.path ?: return null).inputStream()
            else -> context.contentResolver.openInputStream(uri)
        }
    } catch (_: Exception) {
        null
    }
}
