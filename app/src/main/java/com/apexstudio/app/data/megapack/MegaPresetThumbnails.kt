package com.apexstudio.app.data.megapack

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.LruCache
import com.apexstudio.app.data.effect.VideoCropPreset
import com.apexstudio.app.data.filter.FilterColorMatrix
import com.apexstudio.app.data.text.TextStyleGallery
import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.domain.model.VideoAdjustments
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * Bitmap renderer + bounded cache for Mega Pack tile thumbnails.
 *
 * One sample frame (the selected clip's frame at the playhead, or
 * the bundled sample portrait when no clip frame is available) is
 * rendered once at [MegaThumbPlans.THUMB_WIDTH]x[THUMB_HEIGHT] and
 * every tile applies its preset's payload to that still — see
 * [MegaThumbPlans] for the treatment decision. Rendering is CPU
 * canvas work on a 320x180 bitmap (a few ms), done lazily per tile
 * on a background dispatcher by the panel; results live in an
 * LRU cache hard-bounded to [MegaThumbPlans.CACHE_MAX_BYTES], so
 * scrolling the full 231-preset catalogue cannot grow memory
 * without limit. Fully offline; no generative content — the sample
 * is the user's own frame or the app's bundled portrait.
 */
object MegaPresetThumbnails {

    private val cache = object : LruCache<String, Bitmap>(
        MegaThumbPlans.CACHE_MAX_BYTES / 1024
    ) {
        override fun sizeOf(key: String, value: Bitmap): Int =
            (value.byteCount / 1024).coerceAtLeast(1)
    }

    @Volatile
    private var cachedSample: Pair<String, Bitmap>? = null

    /** Sample identity: clip + whole second, or the bundled portrait. */
    fun sampleKey(clipId: String?, positionMs: Long): String =
        if (clipId == null) "bundled" else "$clipId@${positionMs / 1000L}"

    /**
     * Loads (or reuses) the sample still for [clip] at [positionMs].
     * Falls back to the bundled sample portrait whenever the clip
     * frame cannot be read, so tiles always show an image.
     */
    suspend fun loadSample(
        context: Context,
        clip: MediaClip?,
        positionMs: Long
    ): Pair<String, Bitmap> {
        val key = sampleKey(clip?.id, positionMs)
        cachedSample?.takeIf { it.first == key }?.let { return it }
        val bitmap = withContext(Dispatchers.IO) {
            val fromClip = clip?.let { extractClipFrame(context, it, positionMs) }
            fromClip ?: bundledSample(context)
        }
        val entry = key to bitmap
        cachedSample = entry
        return entry
    }

    /** Cached tile bitmap, rendering on first request. Call off the main thread. */
    fun thumbnail(preset: MegaPreset, sampleKey: String, sample: Bitmap): Bitmap {
        val key = MegaThumbPlans.cacheKey(preset.id, sampleKey)
        cache.get(key)?.let { return it }
        val rendered = render(preset, sample)
        cache.put(key, rendered)
        return rendered
    }

    /** Test/diagnostic hook: current cache occupancy in bytes. */
    fun cacheBytes(): Int = cache.size() * 1024

    // ---------------------------------------------------------------
    // Sample extraction
    // ---------------------------------------------------------------

    private fun extractClipFrame(context: Context, clip: MediaClip, positionMs: Long): Bitmap? {
        if (clip.uri.isBlank()) return null
        return try {
            val raw: Bitmap? = when (clip.type) {
                ClipType.IMAGE -> decodeImage(context, clip.uri)
                else -> {
                    val playable = com.apexstudio.app.data.media.MediaUriResolver
                        .resolvePlayableUri(context, clip.uri)
                    val sourceMs = (positionMs - clip.timelineOffsetMs + clip.trimStartMs)
                        .coerceIn(clip.trimStartMs, maxOf(clip.trimStartMs, clip.trimEndMs - 1))
                    val retriever = MediaMetadataRetriever()
                    try {
                        retriever.setDataSource(context, playable)
                        retriever.getFrameAtTime(
                            sourceMs * 1000L,
                            MediaMetadataRetriever.OPTION_CLOSEST_SYNC
                        )
                    } finally {
                        runCatching { retriever.release() }
                    }
                }
            }
            raw?.let { centerCrop(it, MegaThumbPlans.THUMB_WIDTH, MegaThumbPlans.THUMB_HEIGHT) }
        } catch (_: Exception) {
            null
        }
    }

    private fun decodeImage(context: Context, uri: String): Bitmap? {
        val parsed = Uri.parse(uri)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(parsed)?.use {
            BitmapFactory.decodeStream(it, null, bounds)
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= MegaThumbPlans.THUMB_WIDTH &&
            bounds.outHeight / (sample * 2) >= MegaThumbPlans.THUMB_HEIGHT
        ) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        return context.contentResolver.openInputStream(parsed)?.use {
            BitmapFactory.decodeStream(it, null, opts)
        }
    }

    private fun bundledSample(context: Context): Bitmap {
        val decoded = runCatching {
            BitmapFactory.decodeResource(
                context.resources,
                com.apexstudio.app.R.drawable.filter_sample_portrait
            )
        }.getOrNull()
        return if (decoded != null) {
            centerCrop(decoded, MegaThumbPlans.THUMB_WIDTH, MegaThumbPlans.THUMB_HEIGHT)
        } else {
            // Procedural last resort (missing resource): a simple
            // two-tone landscape so treatments still read correctly.
            val bmp = blank()
            val canvas = Canvas(bmp)
            val paint = Paint()
            paint.shader = LinearGradient(
                0f, 0f, 0f, bmp.height.toFloat(),
                intArrayOf(Color.rgb(43, 74, 111), Color.rgb(217, 119, 70), Color.rgb(38, 64, 48)),
                floatArrayOf(0f, 0.62f, 1f), Shader.TileMode.CLAMP
            )
            canvas.drawRect(0f, 0f, bmp.width.toFloat(), bmp.height.toFloat(), paint)
            bmp
        }
    }

    private fun centerCrop(src: Bitmap, w: Int, h: Int): Bitmap {
        if (src.width == w && src.height == h) return src
        val scale = maxOf(w.toFloat() / src.width, h.toFloat() / src.height)
        val scaledW = (src.width * scale).toInt().coerceAtLeast(w)
        val scaledH = (src.height * scale).toInt().coerceAtLeast(h)
        val scaled = Bitmap.createScaledBitmap(src, scaledW, scaledH, true)
        val x = (scaledW - w) / 2
        val y = (scaledH - h) / 2
        return Bitmap.createBitmap(scaled, x, y, w, h)
    }

    // ---------------------------------------------------------------
    // Rendering
    // ---------------------------------------------------------------

    private fun blank(): Bitmap = Bitmap.createBitmap(
        MegaThumbPlans.THUMB_WIDTH, MegaThumbPlans.THUMB_HEIGHT, Bitmap.Config.ARGB_8888
    )

    private fun render(preset: MegaPreset, sample: Bitmap): Bitmap {
        val plan = MegaThumbPlans.planFor(preset)
        val out = blank()
        val canvas = Canvas(out)
        val w = out.width.toFloat()
        val h = out.height.toFloat()
        when (plan.treatment) {
            MegaThumbTreatment.GRADE -> drawWithMatrix(canvas, sample, gradeMatrix(preset.grade))
            MegaThumbTreatment.MOTION_GHOST -> drawMotionGhost(canvas, sample, preset, plan)
            MegaThumbTreatment.TEXT_STYLE -> drawTextStyle(canvas, sample, preset)
            MegaThumbTreatment.FRAME_WINDOW -> drawFrameWindow(canvas, sample, preset)
            MegaThumbTreatment.TRANSITION_DISSOLVE,
            MegaThumbTreatment.TRANSITION_FADE_BLACK,
            MegaThumbTreatment.TRANSITION_FADE_WHITE,
            MegaThumbTreatment.TRANSITION_WIPE,
            MegaThumbTreatment.TRANSITION_CIRCLE,
            MegaThumbTreatment.TRANSITION_GLITCH,
            MegaThumbTreatment.TRANSITION_ZOOM,
            MegaThumbTreatment.TRANSITION_WARP ->
                drawTransition(canvas, sample, preset, plan.treatment)
            else -> drawFx(canvas, sample, preset, plan.treatment)
        }
        // Hairline inner border so pale grades still read as an image tile.
        val border = Paint().apply {
            style = Paint.Style.STROKE
            strokeWidth = 2f
            color = Color.argb(70, 255, 255, 255)
        }
        canvas.drawRect(1f, 1f, w - 1f, h - 1f, border)
        return out
    }

    /**
     * The preset grade as the same combined colour matrix the
     * preview GL chain builds, from unit-scale deltas (warmth/tint
     * are -1..1 in [MegaGrade]; the matrix expects that scale).
     */
    private fun gradeMatrix(grade: MegaGrade?): FloatArray {
        val g = grade ?: MegaGrade()
        return FilterColorMatrix.getCombinedMatrix(
            adjustments = VideoAdjustments(
                brightness = g.brightness,
                contrast = (1f + g.contrast).coerceAtLeast(0.05f),
                saturation = (1f + g.saturation).coerceAtLeast(0f),
                highlights = g.highlights,
                shadows = g.shadows,
                temperature = g.warmth,
                tint = g.tint
            )
        )
    }

    private fun matrixPaint(matrix: FloatArray, alpha: Int = 255): Paint = Paint(
        Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG
    ).apply {
        colorFilter = ColorMatrixColorFilter(ColorMatrix(matrix))
        this.alpha = alpha
    }

    private fun drawWithMatrix(canvas: Canvas, sample: Bitmap, matrix: FloatArray, alpha: Int = 255) {
        canvas.drawBitmap(sample, 0f, 0f, matrixPaint(matrix, alpha))
    }

    private fun drawSample(canvas: Canvas, sample: Bitmap, alpha: Int = 255) {
        canvas.drawBitmap(
            sample, 0f, 0f,
            Paint(Paint.FILTER_BITMAP_FLAG).apply { this.alpha = alpha }
        )
    }

    private fun darken(canvas: Canvas, alpha: Int) {
        canvas.drawRect(
            0f, 0f, canvas.width.toFloat(), canvas.height.toFloat(),
            Paint().apply { color = Color.argb(alpha, 0, 0, 0) }
        )
    }

    private fun drawMotionGhost(
        canvas: Canvas, sample: Bitmap, preset: MegaPreset, plan: MegaThumbPlan
    ) {
        canvas.drawColor(Color.rgb(10, 12, 18))
        val w = canvas.width.toFloat()
        val h = canvas.height.toFloat()
        fun drawAt(key: MegaKeyframe, alpha: Int) {
            val matrix = Matrix()
            matrix.postScale(key.scale, key.scale, w / 2f, h / 2f)
            matrix.postRotate(key.rotationDeg, w / 2f, h / 2f)
            matrix.postTranslate(key.translateX * w, key.translateY * h)
            canvas.drawBitmap(
                sample, matrix,
                Paint(Paint.FILTER_BITMAP_FLAG).apply {
                    this.alpha = (alpha * key.opacity.coerceIn(0f, 1f)).toInt()
                }
            )
        }
        plan.ghostKeyframes.forEach { drawAt(it, 95) }
        plan.peakKeyframe?.let { drawAt(it, 255) } ?: drawSample(canvas, sample)
        // Keyframe path (translateX over time) along the bottom, so
        // the direction/rhythm of the shake is visible on the still.
        val keys = preset.keyframes
        if (keys.size > 1) {
            val maxT = keys.maxOf { it.timeMs }.coerceAtLeast(1L).toFloat()
            val maxAmp = keys.maxOf { abs(it.translateX) }.coerceAtLeast(0.01f)
            val path = Path()
            keys.forEachIndexed { i, k ->
                val x = w * (k.timeMs / maxT)
                val y = h - 14f - (k.translateX / maxAmp) * 10f
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            canvas.drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.style = Paint.Style.STROKE
                strokeWidth = 2.5f
                color = Color.rgb(0, 229, 255)
            })
        }
    }

    private fun drawTextStyle(canvas: Canvas, sample: Bitmap, preset: MegaPreset) {
        drawSample(canvas, sample)
        darken(canvas, 105)
        val style = TextStyleGallery.find(preset.textStyleId)
        val w = canvas.width.toFloat()
        val h = canvas.height.toFloat()
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 74f
            textAlign = Paint.Align.CENTER
            isFakeBoldText = style?.isBold ?: true
            textSkewX = if (style?.isItalic == true) -0.18f else 0f
            letterSpacing = style?.letterSpacingEm ?: 0f
        }
        val baseline = h / 2f - (textPaint.descent() + textPaint.ascent()) / 2f
        style?.bgArgb?.let { bg ->
            val textW = textPaint.measureText("Aa")
            val padX = 26f * (style.bgPaddingScale)
            val padY = 14f * (style.bgPaddingScale)
            val rect = RectF(
                w / 2f - textW / 2f - padX, h / 2f - 44f - padY,
                w / 2f + textW / 2f + padX, h / 2f + 44f + padY
            )
            canvas.drawRoundRect(
                rect, 22f * style.bgCornerRadiusScale, 22f * style.bgCornerRadiusScale,
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = bg.toInt()
                    alpha = (255 * style.bgOpacity.coerceIn(0f, 1f)).toInt()
                }
            )
        }
        // Shadow / glow pass under the fill.
        val shadow = style?.glowColorArgb ?: style?.shadowColorArgb
        if (shadow != null) {
            val p = Paint(textPaint).apply {
                color = shadow.toInt()
                setShadowLayer(16f, 0f, 0f, shadow.toInt())
            }
            canvas.drawText("Aa", w / 2f, baseline, p)
        }
        style?.strokeColorArgb?.let { stroke ->
            val p = Paint(textPaint).apply {
                this.style = Paint.Style.STROKE
                strokeWidth = 7f * (style.strokeWidthScale)
                color = stroke.toInt()
            }
            canvas.drawText("Aa", w / 2f, baseline, p)
        }
        val fill = Paint(textPaint).apply {
            val start = style?.gradientStartArgb
            val end = style?.gradientEndArgb
            if (start != null && end != null) {
                shader = LinearGradient(
                    0f, h / 2f - 40f, 0f, h / 2f + 40f,
                    start.toInt(), end.toInt(), Shader.TileMode.CLAMP
                )
            } else {
                color = (style?.colorArgb ?: 0xFFFFFFFFL).toInt()
            }
        }
        canvas.drawText("Aa", w / 2f, baseline, fill)
    }

    private fun drawFrameWindow(canvas: Canvas, sample: Bitmap, preset: MegaPreset) {
        drawSample(canvas, sample)
        darken(canvas, 165)
        val ratio = VideoCropPreset.byId(preset.framePresetId)?.aspectRatio ?: (16f / 9f)
        val w = canvas.width.toFloat()
        val h = canvas.height.toFloat()
        val margin = 12f
        var winW = w - margin * 2
        var winH = winW / ratio
        if (winH > h - margin * 2) {
            winH = h - margin * 2
            winW = winH * ratio
        }
        val left = (w - winW) / 2f
        val top = (h - winH) / 2f
        // Source rect: centre-crop of the sample to the frame ratio,
        // exactly what applying the frame keeps.
        val sampleRatio = sample.width.toFloat() / sample.height
        val src: Rect = if (sampleRatio > ratio) {
            val sw = (sample.height * ratio).toInt()
            Rect((sample.width - sw) / 2, 0, (sample.width + sw) / 2, sample.height)
        } else {
            val sh = (sample.width / ratio).toInt()
            Rect(0, (sample.height - sh) / 2, sample.width, (sample.height + sh) / 2)
        }
        canvas.drawBitmap(
            sample, src, RectF(left, top, left + winW, top + winH),
            Paint(Paint.FILTER_BITMAP_FLAG)
        )
        canvas.drawRect(left, top, left + winW, top + winH, Paint().apply {
            style = Paint.Style.STROKE
            strokeWidth = 3f
            color = Color.rgb(0, 229, 255)
        })
        preset.framePresetId?.let { label ->
            canvas.drawText(label, left + 8f, top + winH - 8f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                textSize = 17f
                isFakeBoldText = true
                color = Color.WHITE
                setShadowLayer(4f, 0f, 0f, Color.BLACK)
            })
        }
    }

    /** "Next shot" variant: same frame, clearly different grade. */
    private fun nextShotMatrix(): FloatArray = FilterColorMatrix.getCombinedMatrix(
        adjustments = VideoAdjustments(
            brightness = 0.05f, contrast = 1.12f, saturation = 1.45f,
            temperature = -0.55f, tint = -0.3f
        )
    )

    private fun drawTransition(
        canvas: Canvas, sample: Bitmap, preset: MegaPreset, treatment: MegaThumbTreatment
    ) {
        val w = canvas.width.toFloat()
        val h = canvas.height.toFloat()
        val rnd = Random(preset.id.hashCode())
        when (treatment) {
            MegaThumbTreatment.TRANSITION_DISSOLVE -> {
                drawSample(canvas, sample)
                drawWithMatrix(canvas, sample, nextShotMatrix(), alpha = 150)
            }
            MegaThumbTreatment.TRANSITION_FADE_BLACK -> {
                drawSample(canvas, sample)
                canvas.drawRect(0f, 0f, w, h, Paint().apply {
                    shader = LinearGradient(
                        0f, 0f, w, 0f,
                        intArrayOf(Color.argb(30, 0, 0, 0), Color.argb(235, 0, 0, 0)),
                        null, Shader.TileMode.CLAMP
                    )
                })
                drawWithMatrix(canvas, sample, nextShotMatrix(), alpha = 55)
            }
            MegaThumbTreatment.TRANSITION_FADE_WHITE -> {
                drawSample(canvas, sample)
                canvas.drawRect(0f, 0f, w, h, Paint().apply {
                    shader = LinearGradient(
                        0f, 0f, w, 0f,
                        intArrayOf(Color.argb(30, 255, 255, 255), Color.argb(235, 255, 255, 255)),
                        null, Shader.TileMode.CLAMP
                    )
                })
                drawWithMatrix(canvas, sample, nextShotMatrix(), alpha = 55)
            }
            MegaThumbTreatment.TRANSITION_WIPE -> {
                drawSample(canvas, sample)
                canvas.save()
                val path = Path().apply {
                    moveTo(w * 0.42f, 0f); lineTo(w, 0f); lineTo(w, h); lineTo(w * 0.58f, h); close()
                }
                canvas.clipPath(path)
                drawWithMatrix(canvas, sample, nextShotMatrix())
                canvas.restore()
                canvas.drawLine(w * 0.42f, 0f, w * 0.58f, h, Paint().apply {
                    strokeWidth = 3f; color = Color.WHITE
                })
            }
            MegaThumbTreatment.TRANSITION_CIRCLE -> {
                drawSample(canvas, sample)
                canvas.save()
                val path = Path().apply {
                    addCircle(w / 2f, h / 2f, min(w, h) * 0.42f, Path.Direction.CW)
                }
                canvas.clipPath(path)
                drawWithMatrix(canvas, sample, nextShotMatrix())
                canvas.restore()
                canvas.drawCircle(w / 2f, h / 2f, min(w, h) * 0.42f, Paint().apply {
                    this.style = Paint.Style.STROKE; strokeWidth = 3f; color = Color.WHITE
                })
            }
            MegaThumbTreatment.TRANSITION_GLITCH -> {
                drawSample(canvas, sample)
                val sliceH = 15
                var y = 0
                while (y < canvas.height) {
                    val dx = (rnd.nextFloat() - 0.5f) * 46f
                    canvas.save()
                    canvas.clipRect(0f, y.toFloat(), w, (y + sliceH).toFloat())
                    canvas.translate(dx, 0f)
                    drawWithMatrix(canvas, sample, nextShotMatrix(), alpha = 190)
                    canvas.restore()
                    y += sliceH
                }
            }
            MegaThumbTreatment.TRANSITION_ZOOM -> {
                drawSample(canvas, sample)
                val matrix = Matrix()
                matrix.postScale(1.45f, 1.45f, w / 2f, h / 2f)
                canvas.drawBitmap(sample, matrix, matrixPaint(nextShotMatrix(), alpha = 175))
            }
            else -> { // WARP: sine-displaced slices of the next shot
                drawSample(canvas, sample)
                val sliceH = 9
                var y = 0
                while (y < canvas.height) {
                    val dx = sin(y / h * Math.PI * 2.2).toFloat() * 17f
                    canvas.save()
                    canvas.clipRect(0f, y.toFloat(), w, (y + sliceH).toFloat())
                    canvas.translate(dx, 0f)
                    drawWithMatrix(canvas, sample, nextShotMatrix(), alpha = 185)
                    canvas.restore()
                    y += sliceH
                }
            }
        }
        // Duration badge, as the old gradient tiles carried.
        canvas.drawText(
            "${preset.transitionDurationMs} ms", 10f, h - 10f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                textSize = 16f; isFakeBoldText = true; color = Color.WHITE
                setShadowLayer(4f, 0f, 0f, Color.BLACK)
            }
        )
    }

    private fun drawFx(
        canvas: Canvas, sample: Bitmap, preset: MegaPreset, treatment: MegaThumbTreatment
    ) {
        val w = canvas.width.toFloat()
        val h = canvas.height.toFloat()
        val fxId = preset.fxId ?: ""
        val rnd = Random(preset.id.hashCode())
        when (treatment) {
            MegaThumbTreatment.FX_PIXEL -> {
                val small = Bitmap.createScaledBitmap(sample, 40, 23, true)
                canvas.drawBitmap(
                    small, Rect(0, 0, small.width, small.height), RectF(0f, 0f, w, h),
                    Paint() // no filtering: hard pixel blocks
                )
                if (fxId.contains("comic") || fxId.contains("dots")) {
                    val dot = Paint().apply { color = Color.argb(90, 0, 0, 0) }
                    var yy = 7f
                    while (yy < h) {
                        var xx = 7f
                        while (xx < w) { canvas.drawCircle(xx, yy, 2.6f, dot); xx += 13f }
                        yy += 13f
                    }
                }
            }
            MegaThumbTreatment.FX_BLUR -> {
                if (fxId.contains("ghost") || fxId.contains("prism") || fxId.contains("chromatic")) {
                    canvas.drawColor(Color.BLACK)
                    val red = floatArrayOf(
                        1f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f,
                        0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 1f, 0f
                    )
                    val cyan = floatArrayOf(
                        0f, 0f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f,
                        0f, 0f, 1f, 0f, 0f, 0f, 0f, 0f, 1f, 0f
                    )
                    canvas.save(); canvas.translate(-9f, 0f)
                    drawWithMatrix(canvas, sample, red, alpha = 200); canvas.restore()
                    canvas.save(); canvas.translate(9f, 0f)
                    val p = matrixPaint(cyan, alpha = 200)
                    p.xfermode = PorterDuffXfermode(PorterDuff.Mode.ADD)
                    canvas.drawBitmap(sample, 0f, 0f, p); canvas.restore()
                    drawSample(canvas, sample, alpha = 120)
                } else {
                    // Zoom/radial/spin/streak/soft blur: stacked scaled
                    // copies read as motion/soft blur on a still.
                    drawSample(canvas, sample)
                    val steps = if (fxId.contains("soft") || fxId.contains("tilt")) 2 else 4
                    for (i in 1..steps) {
                        val s = 1f + i * 0.07f
                        val matrix = Matrix()
                        matrix.postScale(s, s, w / 2f, h / 2f)
                        if (fxId.contains("spin") || fxId.contains("radial")) {
                            matrix.postRotate(i * 2.2f, w / 2f, h / 2f)
                        }
                        canvas.drawBitmap(
                            sample, matrix,
                            Paint(Paint.FILTER_BITMAP_FLAG).apply { alpha = 70 }
                        )
                    }
                    if (fxId.contains("tilt")) {
                        canvas.drawRect(0f, 0f, w, h * 0.24f, Paint().apply {
                            color = Color.argb(70, 255, 255, 255)
                        })
                        canvas.drawRect(0f, h * 0.76f, w, h, Paint().apply {
                            color = Color.argb(70, 255, 255, 255)
                        })
                    }
                }
            }
            MegaThumbTreatment.FX_GLITCH -> {
                drawSample(canvas, sample)
                val sliceH = 13
                var y = 0
                while (y < canvas.height) {
                    if (rnd.nextFloat() < 0.55f) {
                        val dx = (rnd.nextFloat() - 0.5f) * 58f
                        canvas.save()
                        canvas.clipRect(0f, y.toFloat(), w, (y + sliceH).toFloat())
                        canvas.translate(dx, 0f)
                        drawSample(canvas, sample)
                        canvas.restore()
                    }
                    y += sliceH
                }
                // RGB fringe bars.
                canvas.drawRect(0f, h * 0.30f, w, h * 0.30f + 4f, Paint().apply {
                    color = Color.argb(150, 255, 45, 85)
                })
                canvas.drawRect(0f, h * 0.64f, w, h * 0.64f + 4f, Paint().apply {
                    color = Color.argb(150, 0, 229, 255)
                })
                if (fxId.contains("vhs") || fxId.contains("bad_tv")) {
                    var yy = 0f
                    val line = Paint().apply { color = Color.argb(55, 0, 0, 0) }
                    while (yy < h) { canvas.drawRect(0f, yy, w, yy + 2f, line); yy += 5f }
                }
            }
            MegaThumbTreatment.FX_TEXTURE -> {
                drawSample(canvas, sample)
                if (fxId.contains("scanline") || fxId.contains("interlace")) {
                    var yy = 0f
                    val line = Paint().apply { color = Color.argb(115, 0, 0, 0) }
                    while (yy < h) { canvas.drawRect(0f, yy, w, yy + 2.5f, line); yy += 6f }
                }
                // Grain / dust speckle (seeded: stable per preset).
                val speck = Paint()
                repeat(900) {
                    val v = if (rnd.nextBoolean()) 255 else 0
                    speck.color = Color.argb(70, v, v, v)
                    canvas.drawRect(
                        rnd.nextFloat() * w, rnd.nextFloat() * h,
                        rnd.nextFloat() * w + 1.6f, rnd.nextFloat() * h + 1.6f, speck
                    )
                }
                if (fxId.contains("dust") || fxId.contains("scratch") || fxId.contains("damage")) {
                    val scratch = Paint().apply {
                        color = Color.argb(140, 255, 255, 255); strokeWidth = 1.6f
                    }
                    repeat(7) {
                        val x = rnd.nextFloat() * w
                        canvas.drawLine(x, rnd.nextFloat() * h * 0.4f, x, h * (0.5f + rnd.nextFloat() * 0.5f), scratch)
                    }
                }
            }
            MegaThumbTreatment.FX_COLOR -> drawFxColor(canvas, sample, fxId)
            MegaThumbTreatment.FX_VIGNETTE -> {
                drawSample(canvas, sample)
                canvas.drawRect(0f, 0f, w, h, Paint().apply {
                    shader = RadialGradient(
                        w / 2f, h / 2f, w * 0.62f,
                        intArrayOf(Color.TRANSPARENT, Color.argb(215, 0, 0, 0)),
                        floatArrayOf(0.45f, 1f), Shader.TileMode.CLAMP
                    )
                })
            }
            MegaThumbTreatment.FX_EDGE -> {
                // Inverted high-contrast mono + neon tint reads as
                // glowing edge lines on a still.
                val edge = floatArrayOf(
                    -1.6f, -1.6f, -1.6f, 0f, 330f,
                    -0.2f, -0.2f, -0.2f, 0f, 60f,
                    -1.2f, -1.2f, -1.2f, 0f, 300f,
                    0f, 0f, 0f, 1f, 0f
                )
                drawWithMatrix(canvas, sample, edge)
            }
            MegaThumbTreatment.FX_STROBE -> {
                drawWithMatrix(
                    canvas, sample,
                    FilterColorMatrix.getCombinedMatrix(
                        adjustments = VideoAdjustments(brightness = 0.22f, contrast = 1.25f)
                    )
                )
                canvas.drawRect(0f, 0f, w, h, Paint().apply {
                    color = Color.argb(95, 255, 255, 255)
                })
            }
            else -> { // FX_GLOW family
                drawSample(canvas, sample)
                // Screen-blended bright copy = bloom/halation wash.
                val glow = matrixPaint(
                    FilterColorMatrix.getCombinedMatrix(
                        adjustments = VideoAdjustments(brightness = 0.16f, saturation = 1.25f)
                    ), alpha = 150
                )
                glow.xfermode = PorterDuffXfermode(PorterDuff.Mode.SCREEN)
                val matrix = Matrix()
                matrix.postScale(1.06f, 1.06f, w / 2f, h / 2f)
                canvas.drawBitmap(sample, matrix, glow)
                when {
                    fxId.contains("flare") || fxId.contains("sun_beam") ||
                        fxId.contains("light_leak") -> {
                        canvas.drawRect(0f, 0f, w, h, Paint().apply {
                            shader = RadialGradient(
                                w * 0.82f, h * 0.16f, w * 0.55f,
                                intArrayOf(Color.argb(190, 255, 214, 140), Color.TRANSPARENT),
                                null, Shader.TileMode.CLAMP
                            )
                        })
                    }
                    fxId.contains("anamorphic") -> {
                        canvas.drawRect(0f, h * 0.46f, w, h * 0.50f, Paint().apply {
                            shader = LinearGradient(
                                0f, 0f, w, 0f,
                                intArrayOf(Color.TRANSPARENT, Color.argb(200, 120, 200, 255), Color.TRANSPARENT),
                                null, Shader.TileMode.CLAMP
                            )
                        })
                    }
                    fxId.contains("bokeh") -> {
                        repeat(14) {
                            canvas.drawCircle(
                                rnd.nextFloat() * w, rnd.nextFloat() * h,
                                7f + rnd.nextFloat() * 17f,
                                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                                    color = Color.argb(46, 255, 240, 200)
                                }
                            )
                        }
                    }
                    fxId.contains("sparkle") -> {
                        val star = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            color = Color.argb(220, 255, 250, 210); strokeWidth = 2f
                        }
                        repeat(16) {
                            val x = rnd.nextFloat() * w
                            val y = rnd.nextFloat() * h
                            val r = 4f + rnd.nextFloat() * 6f
                            canvas.drawLine(x - r, y, x + r, y, star)
                            canvas.drawLine(x, y - r, x, y + r, star)
                        }
                    }
                }
            }
        }
        // FX label badge (kept from the gradient tiles).
        val label = com.apexstudio.app.data.fx.FxPreset.byId(fxId)?.label ?: ""
        if (label.isNotEmpty()) {
            canvas.drawText(label, 10f, h - 10f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                textSize = 15f; isFakeBoldText = true; color = Color.WHITE
                setShadowLayer(4f, 0f, 0f, Color.BLACK)
            })
        }
    }

    private fun drawFxColor(canvas: Canvas, sample: Bitmap, fxId: String) {
        when {
            fxId.contains("thermal") || fxId.contains("solarize") ||
                fxId.contains("phosphor") -> {
                // Per-pixel false colour on the 320x180 still.
                val pixels = IntArray(sample.width * sample.height)
                sample.getPixels(pixels, 0, sample.width, 0, 0, sample.width, sample.height)
                for (i in pixels.indices) {
                    val p = pixels[i]
                    val r = Color.red(p); val g = Color.green(p); val b = Color.blue(p)
                    val luma = (0.299f * r + 0.587f * g + 0.114f * b).toInt().coerceIn(0, 255)
                    pixels[i] = when {
                        fxId.contains("thermal") -> thermalColor(luma)
                        fxId.contains("solarize") ->
                            if (luma > 128) Color.rgb(255 - r, 255 - g, 255 - b) else p
                        else -> Color.rgb((luma * 0.25f).toInt(), luma, (luma * 0.35f).toInt())
                    }
                }
                val out = Bitmap.createBitmap(
                    pixels, sample.width, sample.height, Bitmap.Config.ARGB_8888
                )
                canvas.drawBitmap(out, 0f, 0f, Paint(Paint.FILTER_BITMAP_FLAG))
            }
            fxId.contains("sepia") -> drawWithMatrix(
                canvas, sample,
                floatArrayOf(
                    0.393f, 0.769f, 0.189f, 0f, 0f,
                    0.349f, 0.686f, 0.168f, 0f, 0f,
                    0.272f, 0.534f, 0.131f, 0f, 0f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            fxId.contains("bleach") -> drawWithMatrix(
                canvas, sample,
                FilterColorMatrix.getCombinedMatrix(
                    adjustments = VideoAdjustments(contrast = 1.35f, saturation = 0.35f, brightness = 0.05f)
                )
            )
            fxId.contains("technicolor") -> drawWithMatrix(
                canvas, sample,
                FilterColorMatrix.getCombinedMatrix(
                    adjustments = VideoAdjustments(contrast = 1.15f, saturation = 1.8f, temperature = 0.2f)
                )
            )
            else -> drawWithMatrix( // cross_process and friends
                canvas, sample,
                floatArrayOf(
                    1.15f, 0f, 0.25f, 0f, -18f,
                    0f, 1.1f, 0f, 0f, 12f,
                    0.3f, 0f, 0.85f, 0f, 26f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
        }
    }

    private fun thermalColor(luma: Int): Int {
        // Black -> purple -> red -> orange -> yellow -> white ramp.
        val stops = arrayOf(
            0 to Color.rgb(8, 0, 32), 64 to Color.rgb(90, 0, 140),
            128 to Color.rgb(215, 30, 30), 180 to Color.rgb(245, 130, 20),
            225 to Color.rgb(250, 220, 60), 255 to Color.WHITE
        )
        for (i in 0 until stops.size - 1) {
            val (x0, c0) = stops[i]
            val (x1, c1) = stops[i + 1]
            if (luma in x0..x1) {
                val t = if (x1 == x0) 0f else (luma - x0).toFloat() / (x1 - x0)
                return Color.rgb(
                    (Color.red(c0) + (Color.red(c1) - Color.red(c0)) * t).toInt(),
                    (Color.green(c0) + (Color.green(c1) - Color.green(c0)) * t).toInt(),
                    (Color.blue(c0) + (Color.blue(c1) - Color.blue(c0)) * t).toInt()
                )
            }
        }
        return Color.WHITE
    }
}
