package com.apexstudio.app.data.photoedit

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.media.ExifInterface
import android.net.Uri
import android.util.Log
import com.apexstudio.app.data.colormatch.ColorMatchMath
import com.apexstudio.app.data.engine.ColorGradingProcessor
import com.apexstudio.app.data.filter.FilterColorMatrix
import com.apexstudio.app.data.filter.FilterPreset
import com.apexstudio.app.data.filter.LutBitmapCache
import com.apexstudio.app.data.filter.LutFilterEngine
import com.apexstudio.app.data.filter.LutTexture
import com.apexstudio.app.domain.model.ColorMatchProfile
import com.apexstudio.app.domain.model.PhotoCropRect
import com.apexstudio.app.domain.model.PhotoEditSettings
import com.apexstudio.app.domain.model.SelectiveHslAdjustments
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * CPU photo-editing pipeline shared by the live preview and the export.
 *
 * Render order (identical in both so the preview is WYSIWYG):
 *   decode (+EXIF orientation) → persisted AI-upscaled source → rotate/flip → auto-level → crop → denoise → sharpen →
 *   colour adjustments (ColorMatrix) → LUT filter (real .cube data).
 *
 * The preview calls [renderEdited] with a small [maxDim] (fast,
 * re-run on every slider change); the export calls it with a large
 * [maxDim] once and encodes the result to video.
 */
object PhotoEditRenderer {

    private const val TAG = "PhotoEditRenderer"

    // ------------------------------------------------------------------
    // Pure crop-rect math (no Android dependencies — unit tested).
    // ------------------------------------------------------------------

    enum class CropCorner { TOP_LEFT, TOP_RIGHT, BOTTOM_LEFT, BOTTOM_RIGHT }

    /** Minimum crop dimension as a fraction of the photo (5%). */
    const val MIN_CROP_FRACTION = 0.05f

    /**
     * Clamp a crop rect into the unit square and enforce a minimum
     * size so the rect can never invert or vanish. Pass a smaller
     * [minSize] for extreme aspect ratios if needed.
     */
    fun clampRect(rect: PhotoCropRect, minSize: Float = MIN_CROP_FRACTION): PhotoCropRect {
        var l = rect.left.coerceIn(0f, 1f)
        var t = rect.top.coerceIn(0f, 1f)
        var r = rect.right.coerceIn(0f, 1f)
        var b = rect.bottom.coerceIn(0f, 1f)
        if (r - l < minSize) {
            val c = ((l + r) / 2f).coerceIn(minSize / 2f, 1f - minSize / 2f)
            l = c - minSize / 2f
            r = c + minSize / 2f
        }
        if (b - t < minSize) {
            val c = ((t + b) / 2f).coerceIn(minSize / 2f, 1f - minSize / 2f)
            t = c - minSize / 2f
            b = c + minSize / 2f
        }
        return PhotoCropRect(l, t, r, b)
    }

    /**
     * Move one corner of [rect] to the normalised point ([nx], [ny]).
     * When [lockedAspect] (width/height) is non-null the rect is
     * re-fitted to that aspect anchored at the opposite corner, so
     * aspect presets stay exact while dragging.
     */
    fun moveCorner(
        rect: PhotoCropRect,
        corner: CropCorner,
        nx: Float,
        ny: Float,
        lockedAspect: Float? = null
    ): PhotoCropRect {
        // Opposite (anchored) corner in normalised space.
        val ox = if (corner == CropCorner.TOP_LEFT || corner == CropCorner.BOTTOM_LEFT) rect.right else rect.left
        val oy = if (corner == CropCorner.TOP_LEFT || corner == CropCorner.TOP_RIGHT) rect.bottom else rect.top
        var dx = nx - ox
        var dy = ny - oy
        if (abs(dx) < 0.01f) dx = if (dx < 0f) -0.01f else 0.01f
        if (abs(dy) < 0.01f) dy = if (dy < 0f) -0.01f else 0.01f

        if (lockedAspect != null && lockedAspect > 0f) {
            // Fit the dragged box to the aspect, keeping the opposite
            // corner fixed and the drag direction.
            var w = abs(dx)
            var h = abs(dy)
            if (w / h > lockedAspect) w = h * lockedAspect else h = w / lockedAspect
            val sx = if (dx < 0f) -1f else 1f
            val sy = if (dy < 0f) -1f else 1f
            val l = min(ox, ox + sx * w)
            val r = max(ox, ox + sx * w)
            val t = min(oy, oy + sy * h)
            val b = max(oy, oy + sy * h)
            return clampRect(PhotoCropRect(l, t, r, b))
        }

        val l = min(ox, nx)
        val r = max(ox, nx)
        val t = min(oy, ny)
        val b = max(oy, ny)
        return clampRect(PhotoCropRect(l, t, r, b))
    }

    // ------------------------------------------------------------------
    // Bitmap loading.
    // ------------------------------------------------------------------

    /**
     * Decode the image at [uriString] (content://, file:// or raw path),
     * downsampling so the longest side is at most [maxDim] px, with the
     * EXIF orientation applied. Returns a mutable ARGB_8888 software
     * bitmap, or null when the image cannot be decoded.
     */
    suspend fun loadBitmap(
        context: Context,
        uriString: String,
        maxDim: Int = 1280
    ): Bitmap? = withContext(Dispatchers.IO) {
        try {
            val uri = Uri.parse(uriString)
            // 1. Bounds pass for downsampling.
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            openStream(context, uri)?.use { BitmapFactory.decodeStream(it, null, boundsOpts) }
            val srcW = boundsOpts.outWidth
            val srcH = boundsOpts.outHeight
            if (srcW <= 0 || srcH <= 0) return@withContext null
            var sample = 1
            val longest = max(srcW, srcH)
            while (longest / (sample * 2) >= maxDim) sample *= 2
            // 2. Real decode.
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            var bitmap = openStream(context, uri)?.use {
                BitmapFactory.decodeStream(it, null, decodeOpts)
            } ?: return@withContext null
            // 3. EXIF orientation. EXIF has eight meaningful orientations;
            // handling rotation alone leaves mirrored camera images backwards.
            val orientation = readExifOrientation(context, uri)
            val oriented = applyExifOrientation(bitmap, orientation)
            if (oriented !== bitmap) bitmap.recycle()
            bitmap = oriented
            // 4. Final downscale if still over maxDim (sample is power-of-2).
            val lw = max(bitmap.width, bitmap.height)
            if (lw > maxDim) {
                val scale = maxDim.toFloat() / lw
                val sw = (bitmap.width * scale).toInt().coerceAtLeast(1)
                val sh = (bitmap.height * scale).toInt().coerceAtLeast(1)
                val scaled = Bitmap.createScaledBitmap(bitmap, sw, sh, true)
                if (scaled != bitmap) bitmap.recycle()
                bitmap = scaled
            }
            // Software bitmap: the LUT / sharpen passes touch pixels. If the
            // copy fails (OOM), recycle the decoded bitmap to relieve memory
            // pressure and return null instead of a potentially immutable
            // bitmap that would crash downstream Canvas ops.
            val software = bitmap.copy(Bitmap.Config.ARGB_8888, true)
            // The decoder's private allocation is not the returned software
            // bitmap. Release it on success too, not just on a failed copy.
            if (software !== bitmap) bitmap.recycle()
            software
        } catch (e: Exception) {
            Log.w(TAG, "loadBitmap failed for $uriString", e)
            null
        }
    }

    /** Read EXIF-oriented source dimensions without allocating a full-resolution bitmap. */
    suspend fun readImageDimensions(context: Context, uriString: String): Pair<Int, Int>? =
        withContext(Dispatchers.IO) {
            try {
                val uri = Uri.parse(uriString)
                val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                openStream(context, uri)?.use { BitmapFactory.decodeStream(it, null, options) }
                val width = options.outWidth
                val height = options.outHeight
                if (width <= 0 || height <= 0) return@withContext null
                val orientation = readExifOrientation(context, uri)
                if (orientation in setOf(
                        ExifInterface.ORIENTATION_TRANSPOSE,
                        ExifInterface.ORIENTATION_ROTATE_90,
                        ExifInterface.ORIENTATION_TRANSVERSE,
                        ExifInterface.ORIENTATION_ROTATE_270
                    )) height to width else width to height
            } catch (e: Exception) {
                Log.w(TAG, "readImageDimensions failed for $uriString", e)
                null
            }
        }

    /** Use a persisted app-private AI result only while it exists; otherwise retain the original source. */
    fun resolveSourceUri(context: Context, originalUri: String, settings: PhotoEditSettings): String {
        val enhanced = settings.aiUpscaledImageUri ?: return originalUri
        val parsed = Uri.parse(enhanced)
        val path = when (parsed.scheme) {
            "file" -> parsed.path
            null, "" -> enhanced
            else -> null
        } ?: return originalUri
        return try {
            val allowedDirectory = File(context.filesDir, "photo_ai_upscale").canonicalFile
            val file = File(path).canonicalFile
            if (file.parentFile == allowedDirectory && file.isFile && file.length() > 0L) enhanced else originalUri
        } catch (_: Exception) {
            originalUri
        }
    }

    private fun openStream(context: Context, uri: Uri): java.io.InputStream? {
        return try {
            when (uri.scheme) {
                "content" -> context.contentResolver.openInputStream(uri)
                "file" -> File(uri.path ?: return null).inputStream()
                null, "" -> File(uri.toString()).inputStream()
                else -> context.contentResolver.openInputStream(uri)
            }
        } catch (e: Exception) {
            Log.w(TAG, "openStream failed for $uri", e)
            null
        }
    }

    private fun readExifOrientation(context: Context, uri: Uri): Int {
        return try {
            val exif = openStream(context, uri)?.use { ExifInterface(it) } ?: return 0
            exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        } catch (e: Exception) {
            ExifInterface.ORIENTATION_NORMAL
        }
    }

    /** Applies all eight EXIF image orientations without mutating [src]. */
    internal fun applyExifOrientation(src: Bitmap, orientation: Int): Bitmap {
        val w = src.width
        val h = src.height
        val (outW, outH, values) = when (orientation) {
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> Triple(w, h, floatArrayOf(-1f, 0f, w.toFloat(), 0f, 1f, 0f, 0f, 0f, 1f))
            ExifInterface.ORIENTATION_ROTATE_180 -> Triple(w, h, floatArrayOf(-1f, 0f, w.toFloat(), 0f, -1f, h.toFloat(), 0f, 0f, 1f))
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> Triple(w, h, floatArrayOf(1f, 0f, 0f, 0f, -1f, h.toFloat(), 0f, 0f, 1f))
            ExifInterface.ORIENTATION_TRANSPOSE -> Triple(h, w, floatArrayOf(0f, 1f, 0f, 1f, 0f, 0f, 0f, 0f, 1f))
            ExifInterface.ORIENTATION_ROTATE_90 -> Triple(h, w, floatArrayOf(0f, -1f, h.toFloat(), 1f, 0f, 0f, 0f, 0f, 1f))
            ExifInterface.ORIENTATION_TRANSVERSE -> Triple(h, w, floatArrayOf(0f, -1f, h.toFloat(), -1f, 0f, w.toFloat(), 0f, 0f, 1f))
            ExifInterface.ORIENTATION_ROTATE_270 -> Triple(h, w, floatArrayOf(0f, 1f, 0f, -1f, 0f, w.toFloat(), 0f, 0f, 1f))
            else -> return src
        }
        val out = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val transform = Matrix().apply {
            setValues(values)
        }
        Canvas(out).drawBitmap(src, transform, Paint(Paint.FILTER_BITMAP_FLAG))
        return out
    }

    // ------------------------------------------------------------------
    // Edit pipeline.
    // ------------------------------------------------------------------

    /**
     * Full pipeline: load [uriString], apply [settings], return the
     * edited bitmap. [lutLoader] lets callers inject the LUT texture
     * (the preview pre-caches it; the export loads on demand).
     */
    suspend fun renderEdited(
        context: Context,
        uriString: String,
        settings: PhotoEditSettings,
        maxDim: Int = 1280,
        lutLoader: (suspend (FilterPreset) -> LutTexture?)? = null,
        colorMatch: ColorMatchProfile? = null,
        colorMatchIntensity: Float = 1f
    ): Bitmap? = withContext(Dispatchers.Default) {
        val effectiveUri = resolveSourceUri(context, uriString, settings)
        val src = loadBitmap(context, effectiveUri, maxDim) ?: return@withContext null
        try {
            var lutTexture: LutTexture? = null
            val filterId = settings.filterId
            if (filterId != null) {
                val preset = LutFilterEngine(context).manifest.presetById(filterId)
                if (preset != null) {
                    lutTexture = lutLoader?.invoke(preset)
                        ?: LutBitmapCache.getOrLoad(context, preset)
                }
            }
            val rendered = applyEdits(
                src = src,
                settings = settings,
                lutTexture = lutTexture,
                colorMatch = colorMatch,
                colorMatchIntensity = colorMatchIntensity
            )
            // renderEdited owns its decode; applyEdits intentionally doesn't.
            // This is safe here, unlike recycling a displayed preview frame.
            if (rendered !== src) src.recycle()
            rendered
        } catch (e: Exception) {
            Log.w(TAG, "renderEdited failed", e)
            src
        }
    }

    /**
     * Apply [settings] to [src] (not modified; a new bitmap is
     * returned). Pure CPU — call off the main thread. Intermediate
     * bitmaps are recycled; the caller owns the returned bitmap.
     */
    fun applyEdits(
        src: Bitmap,
        settings: PhotoEditSettings,
        lutTexture: LutTexture?,
        projectSelectiveHsl: SelectiveHslAdjustments = SelectiveHslAdjustments(),
        projectHslArea: com.apexstudio.app.domain.model.HslAreaMask = com.apexstudio.app.domain.model.HslAreaMask(),
        colorMatch: ColorMatchProfile? = null,
        colorMatchIntensity: Float = 1f
    ): Bitmap {
        var cur = src
        // Advance the pipeline, recycling the previous stage's bitmap
        // (never the caller's [src]).
        fun advance(next: Bitmap) {
            if (next !== cur) {
                if (cur !== src) {
                    try {
                        cur.recycle()
                    } catch (_: Exception) {
                    }
                }
                cur = next
            }
        }
        // 1. Rotate / flip (crop coords are defined in this space).
        advance(applyRotateFlip(cur, settings.normalizedRotationSteps, settings.flipHorizontal, settings.flipVertical))
        // 2. Static-image auto-level. A still has no temporal motion; this only
        // corrects a small camera-roll angle when a dominant edge is reliable.
        if (settings.stabilizePhoto) advance(applyStabilization(cur))
        // 3. Crop.
        val crop = settings.crop
        if (crop != null && !crop.isFullFrame()) {
            advance(applyCrop(cur, crop))
        }
        // 3. Local spatial denoise. Keep this before sharpness so edges can
        //    be restored after smoothing, matching the preview/export order.
        val denoise = settings.adjustments.denoise.coerceIn(0f, 1f)
        if (denoise > 0f) {
            advance(applyDenoise(cur, denoise))
        }
        // 4. Sharpness (unsharp mask).
        val sharp = settings.adjustments.sharpness.coerceIn(0f, 1f)
        if (sharp > 0f) {
            advance(applySharpness(cur, sharp))
        }
        // 5. Colour adjustments via the same ColorMatrix math the video
        //    Adjust tools use, so photo + video adjustments match.
        //    (Sharpness is a convolution, not a ColorMatrix op — it was
        //    already applied in step 4.)
        if (!settings.adjustments.isDefault) {
            advance(applyAdjustments(cur, settings))
        }
        // Colour Match is applied at the end (step 8 below) so the photo
        // preview and export share the video shader's ordering.
        // 6. LUT filter — the real .cube data, same as export.
        if (lutTexture != null && settings.filterId != null && settings.filterIntensity > 0f) {
            advance(LutBitmapCache.applyToBitmap(cur, lutTexture, settings.filterIntensity))
        }
        // 6b. Still-photo effect (Photo group of the grouped Effects
        // sheet): CPU pixel renderer shared by preview + export.
        if (PhotoFxRenderer.isSupported(settings.fxId) && settings.fxIntensity > 0f) {
            val w = cur.width
            val h = cur.height
            val pixels = IntArray(w * h)
            cur.getPixels(pixels, 0, w, 0, 0, w, h)
            val effected = PhotoFxRenderer.apply(pixels, w, h, settings.fxId, settings.fxIntensity)
            val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            out.setPixels(effected, 0, w, 0, 0, w, h)
            advance(out)
        }
        // 7. Canvas is composed AFTER grading: filters affect the image only,
        // never the user's solid background. Output stays within the decode budget.
        val canvasAspect = settings.canvas.aspectRatio
        if (canvasAspect != null) {
            val geometry = PhotoCanvasGeometry.calculate(cur.width, cur.height, canvasAspect, settings.canvas.fill)
            val out = Bitmap.createBitmap(geometry.width, geometry.height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(out)
            canvas.drawColor((settings.canvas.backgroundArgb or 0xFF000000L).toInt())
            canvas.drawBitmap(cur, null, android.graphics.RectF(
                geometry.left, geometry.top, geometry.right, geometry.bottom
            ), Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
            advance(out)
        }
        // Project-level HSL is applied after photo edits, matching the global
        // video grade's position after each image has been rendered to a frame.
        if (!projectSelectiveHsl.isDefault) {
            advance(
                ColorGradingProcessor.process(
                    cur,
                    ColorGradingProcessor.ColorParams(selectiveHsl = projectSelectiveHsl, hslArea = projectHslArea)
                )
            )
        }
        // Colour Match runs last, like the shared video shader, so it targets
        // the fully edited palette. Preview and export both call this method
        // with the same profile/intensity, so the photo grade is WYSIWYG.
        if (colorMatch != null && colorMatchIntensity > 0f) {
            advance(applyColorMatchProfile(cur, colorMatch, colorMatchIntensity))
        }
        return cur
    }

    private fun applyColorMatchProfile(
        src: Bitmap,
        profile: ColorMatchProfile,
        intensity: Float
    ): Bitmap {
        val width = src.width
        val height = src.height
        if (width <= 0 || height <= 0) return src
        val pixels = IntArray(width * height)
        src.getPixels(pixels, 0, width, 0, 0, width, height)
        val matched = ColorMatchMath.applyTransferToArgbPixels(pixels, profile, intensity)
        if (matched === pixels) return src
        val out = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        out.setPixels(matched, 0, width, 0, 0, width, height)
        return out
    }

    private fun applyRotateFlip(src: Bitmap, steps: Int, flipH: Boolean, flipV: Boolean): Bitmap {
        if (steps == 0 && !flipH && !flipV) return src
        val w = src.width
        val h = src.height
        val m = Matrix()
        m.postTranslate(-w / 2f, -h / 2f)
        if (flipH) m.postScale(-1f, 1f)
        if (flipV) m.postScale(1f, -1f)
        if (steps != 0) m.postRotate(steps * 90f)
        val swap = steps % 2 != 0
        val nw = if (swap) h else w
        val nh = if (swap) w else h
        m.postTranslate(nw / 2f, nh / 2f)
        val out = Bitmap.createBitmap(nw, nh, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(src, m, paint)
        return out
    }

    /**
     * Prepare pixels in the post-rotate/flip/auto-level coordinate space in which crop rects are
     * stored. The caller retains ownership of [src] and owns the result when it is a different bitmap.
     */
    fun prepareForCropAnalysis(src: Bitmap, settings: PhotoEditSettings): Bitmap {
        var current = applyRotateFlip(
            src, settings.normalizedRotationSteps, settings.flipHorizontal, settings.flipVertical
        )
        if (settings.stabilizePhoto) {
            val leveled = applyStabilization(current)
            if (leveled !== current && current !== src) current.recycle()
            current = leveled
        }
        return current
    }

    private fun applyStabilization(src: Bitmap): Bitmap {
        val analysisScale = min(1f, 512f / max(src.width, src.height))
        val analysis = if (analysisScale < 1f) {
            Bitmap.createScaledBitmap(
                src,
                (src.width * analysisScale).toInt().coerceAtLeast(1),
                (src.height * analysisScale).toInt().coerceAtLeast(1),
                true
            )
        } else src
        val pixels = IntArray(analysis.width * analysis.height)
        analysis.getPixels(pixels, 0, analysis.width, 0, 0, analysis.width, analysis.height)
        val correction = try {
            PhotoStabilizationMath.estimateCorrectionDegrees(analysis.width, analysis.height, pixels)
        } finally {
            if (analysis !== src) analysis.recycle()
        } ?: return src
        val scale = PhotoStabilizationMath.safeCropScale(src.width, src.height, correction)
        // Avoid an unexpectedly destructive crop on panoramic/low-confidence compositions.
        if (scale < 0.78f) return src
        val cropWidth = (src.width * scale).toInt().coerceIn(1, src.width)
        val cropHeight = (src.height * scale).toInt().coerceIn(1, src.height)
        val left = (src.width - cropWidth) / 2
        val top = (src.height - cropHeight) / 2
        val cropped = Bitmap.createBitmap(src, left, top, cropWidth, cropHeight)
        return try {
            val matrix = Matrix().apply { setRotate(correction, cropWidth / 2f, cropHeight / 2f) }
            val rotated = Bitmap.createBitmap(cropped, 0, 0, cropWidth, cropHeight, matrix, true)
            val (innerWidth, innerHeight) = PhotoStabilizationMath.inscribedCropSize(
                cropWidth, cropHeight, correction
            )
            val safeWidth = innerWidth.coerceAtMost(rotated.width)
            val safeHeight = innerHeight.coerceAtMost(rotated.height)
            val safe = Bitmap.createBitmap(
                rotated,
                ((rotated.width - safeWidth) / 2).coerceAtLeast(0),
                ((rotated.height - safeHeight) / 2).coerceAtLeast(0),
                safeWidth,
                safeHeight
            )
            if (safe !== rotated) rotated.recycle()
            safe
        } finally {
            if (cropped !== src) cropped.recycle()
        }
    }

    private fun applyCrop(src: Bitmap, crop: PhotoCropRect): Bitmap {
        val w = src.width
        val h = src.height
        val l = (crop.left.coerceIn(0f, 1f) * w).toInt().coerceIn(0, w - 1)
        val t = (crop.top.coerceIn(0f, 1f) * h).toInt().coerceIn(0, h - 1)
        val r = (crop.right.coerceIn(0f, 1f) * w).toInt().coerceIn(l + 1, w)
        val b = (crop.bottom.coerceIn(0f, 1f) * h).toInt().coerceIn(t + 1, h)
        return try {
            Bitmap.createBitmap(src, l, t, r - l, b - t)
        } catch (e: Exception) {
            Log.w(TAG, "applyCrop failed, keeping full frame", e)
            src
        }
    }

    private fun applyAdjustments(src: Bitmap, settings: PhotoEditSettings): Bitmap {
        // The linear ColorMatrix cannot express the midtone-weighted
        // lightness lift, so it is excluded from the matrix and applied
        // per-pixel below with the exact GPU maths (WYSIWYG).
        val matrixValues = FilterColorMatrix.getCombinedMatrix(
            filterId = null,
            intensity = 0f,
            adjustments = settings.adjustments,
            includeLightness = false
        )
        val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val paint = Paint().apply {
            colorFilter = ColorMatrixColorFilter(ColorMatrix(matrixValues))
        }
        Canvas(out).drawBitmap(src, 0f, 0f, paint)
        return applyLightnessLift(out, settings.adjustments.lightness)
    }

    /**
     * Lightness (-1..1): TRUE midtone lift on the CPU, identical maths to
     * the GPU paths (AdjustmentsGlEffect / GPUImageLightnessFilter):
     * offset = lightness * 0.4 * midWeight, where midWeight peaks at 0.5
     * luma and falls to 0 at the extremes. A 4x5 ColorMatrix is linear and
     * cannot express this curve, hence the per-pixel pass.
     */
    fun applyLightnessLift(src: Bitmap, lightness: Float): Bitmap {
        val l = lightness.coerceIn(-1f, 1f)
        if (l == 0f) return src
        val w = src.width
        val h = src.height
        // In-place: a single IntArray is reused as both source and
        // destination (no second full-size copy). The output bitmap is
        // still required because `src` is owned by the caller.
        val px = IntArray(w * h)
        src.getPixels(px, 0, w, 0, 0, w, h)
        for (i in px.indices) {
            val c = px[i]
            val a = (c ushr 24) and 0xff
            val r = (c ushr 16) and 0xff
            val g = (c ushr 8) and 0xff
            val b = c and 0xff
            val luma = (0.2126f * r + 0.7152f * g + 0.0722f * b) / 255f
            val midWeight = (1f - abs(luma - 0.5f) * 2f).coerceIn(0f, 1f)
            // roundToInt (not toInt): sub-integer deltas accumulate
            // visibly across large flat areas; truncation would band.
            val delta = (l * 0.4f * midWeight * 255f).roundToInt()
            px[i] = (a shl 24) or
                    ((r + delta).coerceIn(0, 255) shl 16) or
                    ((g + delta).coerceIn(0, 255) shl 8) or
                    (b + delta).coerceIn(0, 255)
        }
        val result = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        result.setPixels(px, 0, w, 0, 0, w, h)
        return result
    }

    /**
     * Bounded, deterministic local spatial denoise for photo preview/export.
     * A 3x3 edge-replicated box estimate is blended with the source; alpha is
     * copied unchanged so transparent pixels and image dimensions are stable.
     * The amount is deliberately capped at 0.85 to avoid turning detail into
     * a flat wash at the strongest UI setting. No model or network is used.
     */
    fun applyDenoise(src: Bitmap, amount: Float): Bitmap {
        val strength = amount.coerceIn(0f, 1f) * 0.85f
        if (strength <= 0f || src.width < 2 || src.height < 2) return src
        val w = src.width
        val h = src.height
        val px = IntArray(w * h)
        src.getPixels(px, 0, w, 0, 0, w, h)
        val out = IntArray(px.size)
        for (y in 0 until h) {
            for (x in 0 until w) {
                var rs = 0
                var gs = 0
                var bs = 0
                for (ky in -1..1) {
                    val yy = (y + ky).coerceIn(0, h - 1)
                    for (kx in -1..1) {
                        val c = px[yy * w + (x + kx).coerceIn(0, w - 1)]
                        rs += (c ushr 16) and 0xff
                        gs += (c ushr 8) and 0xff
                        bs += c and 0xff
                    }
                }
                val source = px[y * w + x]
                val a = source ushr 24
                val r = blendChannel((source ushr 16) and 0xff, rs / 9, strength)
                val g = blendChannel((source ushr 8) and 0xff, gs / 9, strength)
                val b = blendChannel(source and 0xff, bs / 9, strength)
                out[y * w + x] = (a shl 24) or (r shl 16) or (g shl 8) or b
            }
        }
        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also {
            it.setPixels(out, 0, w, 0, 0, w, h)
        }
    }

    private fun blendChannel(source: Int, filtered: Int, strength: Float): Int =
        (source + (filtered - source) * strength).roundToInt().coerceIn(0, 255)

    /**
     * Unsharp mask: out = src + strength * (src − boxBlur(src)).
     * 3x3 box blur; strength scales with the 0..1 slider.
     */
    fun applySharpness(src: Bitmap, amount: Float): Bitmap {
        val amt = amount.coerceIn(0f, 1f)
        if (amt <= 0f) return src
        val w = src.width
        val h = src.height
        if (w < 3 || h < 3) return src
        val px = IntArray(w * h)
        src.getPixels(px, 0, w, 0, 0, w, h)
        val blurred = IntArray(w * h)
        // 3x3 box blur (edges replicate).
        for (y in 0 until h) {
            for (x in 0 until w) {
                var rs = 0; var gs = 0; var bs = 0
                for (ky in -1..1) {
                    val yy = (y + ky).coerceIn(0, h - 1)
                    for (kx in -1..1) {
                        val xx = (x + kx).coerceIn(0, w - 1)
                        val c = px[yy * w + xx]
                        rs += (c ushr 16) and 0xff
                        gs += (c ushr 8) and 0xff
                        bs += c and 0xff
                    }
                }
                blurred[y * w + x] = (0xff shl 24) or ((rs / 9) shl 16) or ((gs / 9) shl 8) or (bs / 9)
            }
        }
        val strength = amt * 1.5f
        val out = IntArray(w * h)
        for (i in px.indices) {
            val c = px[i]
            val b = blurred[i]
            val a = (c ushr 24) and 0xff
            val r = sharpenChannel((c ushr 16) and 0xff, (b ushr 16) and 0xff, strength)
            val g = sharpenChannel((c ushr 8) and 0xff, (b ushr 8) and 0xff, strength)
            val bl = sharpenChannel(c and 0xff, b and 0xff, strength)
            out[i] = (a shl 24) or (r shl 16) or (g shl 8) or bl
        }
        val result = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        result.setPixels(out, 0, w, 0, 0, w, h)
        return result
    }

    private fun sharpenChannel(orig: Int, blur: Int, strength: Float): Int =
        (orig + (orig - blur) * strength).toInt().coerceIn(0, 255)
}
