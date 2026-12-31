package com.apexstudio.app.data.text

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Camera
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.Shader
import com.apexstudio.app.domain.model.MaskShape
import com.apexstudio.app.domain.model.TextOverlay
import com.apexstudio.app.domain.model.TextOverlayKaraoke
import com.apexstudio.app.domain.model.VideoMask
import com.apexstudio.app.domain.model.MaskModel
import com.apexstudio.app.domain.model.MaskPoint
import com.apexstudio.app.data.captions.CaptionStyleEngine
import com.apexstudio.app.data.captions.CaptionStyles

/**
 * Rasterises [TextOverlay]s onto a transparent full-frame bitmap.
 *
 * The same renderer is used in both places a caption has to appear:
 *
 *  - **Editor preview** — the composable renders the bitmap into the
 *    video *content* rect, so the user sees the caption live while
 *    they drag / type.
 *  - **Export** — [com.apexstudio.app.data.effect.TextOverlayGlEffect]
 *    uploads the bitmap as a second GL texture and alpha-composites it
 *    over every exported frame, re-rasterising whenever
 *    [TextAnimEngine.stateKey] changes so intro/outro/loop animations
 *    bake into the MP4 exactly as previewed.
 *
 * Every measurement is normalised to the target [width] x [height]
 * canvas, which keeps the on-screen caption and the baked caption
 * pixel-for-pixel consistent regardless of preview vs. output
 * resolution.
 */
object TextSpriteRenderer {

    /** Base caption height as a fraction of the frame height. */
    const val BASE_FONT_FRACTION = 0.07f

    /** Draws one line with the same paragraph direction the editor preview uses. */
    private fun drawBidiText(
        canvas: Canvas,
        text: String,
        x: Float,
        y: Float,
        rtl: Boolean,
        paint: Paint
    ) {
        if (rtl && text.isNotEmpty()) {
            canvas.drawTextRun(text, 0, text.length, 0, text.length, x, y, true, paint)
        } else {
            canvas.drawText(text, x, y, paint)
        }
    }
    // Pill fractions now live in TextStyleMath (shared with the preview).

    /**
     * Draw [overlays] (already filtered to those visible at the
     * current playhead) into a new transparent [Bitmap].
     *
     * @param highlightId when non-null, the matching overlay gets a
     *   dashed selection outline — used only by the editor preview so
     *   the user can see which caption they are dragging.
     * @param states per-overlay animation state from
     *   [TextAnimEngine.compute]; overlays without an entry render
     *   statically.
     * @param masks per-overlay shape mask, already evaluated at the
     *   frame time (see [TextOverlay.effectiveMaskAt]); overlays
     *   without an entry render unmasked. Applied in FRAME space
     *   after the animation transform, so a travelling wipe clips
     *   exactly the pixels the preview shows.
     */
    fun render(
        overlays: List<TextOverlay>,
        width: Int,
        height: Int,
        highlightId: String? = null,
        states: Map<String, TextAnimEngine.State> = emptyMap(),
        masks: Map<String, VideoMask> = emptyMap(),
        timeMs: Long = 0L,
        captionTrackOverlays: List<TextOverlay> = overlays
    ): Bitmap {
        if (width <= 1 || height <= 1 || overlays.isEmpty()) {
            return Bitmap.createBitmap(width.coerceAtLeast(1), height.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        }
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        for (overlay in overlays) {
            val mask = masks[overlay.id]?.takeIf { it.enabled }
            if (mask == null) {
                drawOverlay(
                    canvas, overlay, width, height,
                    state = states[overlay.id] ?: TextAnimEngine.State.Identity,
                    isHighlighted = overlay.id == highlightId,
                    timeMs = timeMs,
                    captionTrackOverlays = captionTrackOverlays
                )
            } else {
                // Isolate the overlay in a layer so the DST_IN mask
                // only clips this overlay, never its neighbours.
                val layer = canvas.saveLayer(0f, 0f, width.toFloat(), height.toFloat(), null)
                try {
                    drawOverlay(
                        canvas, overlay, width, height,
                        state = states[overlay.id] ?: TextAnimEngine.State.Identity,
                        isHighlighted = overlay.id == highlightId,
                        timeMs = timeMs,
                        captionTrackOverlays = captionTrackOverlays
                    )
                    drawMask(canvas, mask, width, height)
                } finally {
                    canvas.restoreToCount(layer)
                }
            }
        }
        return bitmap
    }

    private fun withAlpha(argb: Long, alpha: Float): Int {
        val origA = ((argb shr 24) and 0xFF).toInt()
        val newA = (origA * alpha.coerceIn(0f, 1f)).toInt().coerceIn(0, 255)
        return ((newA shl 24) or (argb and 0xFFFFFFL).toInt())
    }

    /**
     * Paints [mask] onto [canvas] with DST_IN (keep the shape) or
     * DST_OUT (keep everything outside the shape), inside the caller's
     * saveLayer so only the current overlay is clipped. Geometry is
     * normalised frame coords (0..1), matching [MaskGlEffect]'s
     * shader: LINEAR keeps the LEFT side with a feather ramp ending
     * AT the centre, RECTANGLE/ELLIPSE keep the shape, and [VideoMask.opacity]
     * scales the kept alpha.
     */
    private fun drawMask(canvas: Canvas, mask: VideoMask, width: Int, height: Int) {
        val w = width.toFloat()
        val h = height.toFloat()
        val alpha = (mask.opacity.coerceIn(0f, 1f) * 255f).toInt().coerceIn(0, 255)
        // Inverted LINEAR keeps the RIGHT side: DST_IN with a mirrored
        // gradient. (DST_OUT with the normal gradient would also work,
        // but DST_IN + mirror keeps every shape on one blend mode.)
        // Shapes use DST_OUT for invert (erase the shape, keep outside).
        val mode = if (mask.invert && mask.shape != MaskShape.LINEAR) {
            PorterDuff.Mode.DST_OUT
        } else {
            PorterDuff.Mode.DST_IN
        }
        when (mask.shape) {
            MaskShape.LINEAR -> {
                // Same ramp as the shader: fw = sizeX/2; the keep
                // region ends at centreX, feathered over
                // feather * fw to its left. Inverted keeps the
                // RIGHT side (gradient mirrored).
                val edge = mask.centerX * w
                val featherPx = (mask.feather * (mask.sizeX / 2f) * w).coerceAtLeast(1f)
                val start = edge - featherPx
                val keep = (alpha shl 24) or 0x00FFFFFF
                val clear = 0x00000000
                val colors = if (mask.invert) {
                    intArrayOf(clear, clear, keep, keep)
                } else {
                    intArrayOf(keep, keep, clear, clear)
                }
                val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    xfermode = PorterDuffXfermode(mode)
                    shader = LinearGradient(
                        start, 0f, edge, 0f,
                        colors,
                        floatArrayOf(0f, 0f, 1f, 1f),
                        Shader.TileMode.CLAMP
                    )
                }
                canvas.drawRect(0f, 0f, w, h, paint)
            }
            MaskShape.RECTANGLE -> {
                val rect = RectF(
                    (mask.centerX - mask.sizeX / 2f) * w,
                    (mask.centerY - mask.sizeY / 2f) * h,
                    (mask.centerX + mask.sizeX / 2f) * w,
                    (mask.centerY + mask.sizeY / 2f) * h
                )
                val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    xfermode = PorterDuffXfermode(mode)
                    color = (alpha shl 24) or 0x00FFFFFF
                    maskFilter = if (mask.feather > 0f) {
                        BlurMaskFilter(mask.feather * w * 0.25f, BlurMaskFilter.Blur.NORMAL)
                    } else null
                }
                canvas.drawRoundRect(rect, h * 0.02f, h * 0.02f, paint)
            }
            MaskShape.ELLIPSE -> {
                val rect = RectF(
                    (mask.centerX - mask.sizeX / 2f) * w,
                    (mask.centerY - mask.sizeY / 2f) * h,
                    (mask.centerX + mask.sizeX / 2f) * w,
                    (mask.centerY + mask.sizeY / 2f) * h
                )
                val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    xfermode = PorterDuffXfermode(mode)
                    color = (alpha shl 24) or 0x00FFFFFF
                    maskFilter = if (mask.feather > 0f) {
                        BlurMaskFilter(mask.feather * w * 0.25f, BlurMaskFilter.Blur.NORMAL)
                    } else null
                }
                canvas.drawOval(rect, paint)
            }
            else -> {
                // Bug 4: the modes added with the top-level Mask tool.
                // Circle is forced square; mirror / blur-faces keep an
                // oval of the mask extent; the polygonal modes (heart,
                // star, triangle, pen) are stroked from the SAME
                // MaskModel points the clip mask and the export shader
                // use, so all three render one region, not three.
                val rectNew = RectF(
                    (mask.centerX - mask.sizeX / 2f) * w,
                    (mask.centerY - mask.sizeY / 2f) * h,
                    (mask.centerX + mask.sizeX / 2f) * w,
                    (mask.centerY + mask.sizeY / 2f) * h
                )
                val paintNew = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    xfermode = PorterDuffXfermode(mode)
                    color = (alpha shl 24) or 0x00FFFFFF
                    isAntiAlias = true
                    style = Paint.Style.FILL
                    maskFilter = if (mask.feather > 0f) {
                        BlurMaskFilter(mask.feather * w * 0.25f, BlurMaskFilter.Blur.NORMAL)
                    } else null
                }
                when (mask.shape) {
                    MaskShape.CIRCLE -> {
                        val side = minOf(rectNew.width(), rectNew.height())
                        val cxN = rectNew.left + rectNew.width() / 2f
                        val cyN = rectNew.top + rectNew.height() / 2f
                        val square = RectF(cxN - side / 2f, cyN - side / 2f, cxN + side / 2f, cyN + side / 2f)
                        canvas.drawOval(square, paintNew)
                    }
                    MaskShape.MIRROR, MaskShape.BLUR_FACE -> canvas.drawOval(rectNew, paintNew)
                    MaskShape.RECTANGLE, MaskShape.ELLIPSE, MaskShape.LINEAR -> Unit // above
                    else -> {
                        val poly: List<MaskPoint> = MaskModel.outline(mask.shape, mask.drawPoints)
                        if (poly.size >= 4) {
                            val rad = Math.toRadians(mask.rotationDeg.toDouble())
                            val cu = Math.cos(rad).toFloat()
                            val su = Math.sin(rad).toFloat()
                            val rectPoly = android.graphics.Path()
                            poly.forEachIndexed { i, pt ->
                                val rx = pt.x * cu - pt.y * su
                                val ry = pt.x * su + pt.y * cu
                                val px = rectNew.centerX() + rx * rectNew.width() / 2f
                                val py = rectNew.centerY() + ry * rectNew.height() / 2f
                                if (i == 0) rectPoly.moveTo(px, py) else rectPoly.lineTo(px, py)
                            }
                            rectPoly.close()
                            canvas.drawPath(rectPoly, paintNew)
                        }
                    }
                }
            }
        }
    }

    private fun drawOverlay(
        canvas: Canvas,
        overlay: TextOverlay,
        width: Int,
        height: Int,
        state: TextAnimEngine.State,
        isHighlighted: Boolean,
        timeMs: Long,
        captionTrackOverlays: List<TextOverlay>
    ) {
        val fullText = overlay.text
        if (fullText.isBlank()) return
        val captionFrame = CaptionStyleEngine.frameForOverlay(overlay, timeMs, captionTrackOverlays)
        val captionStyle = CaptionStyles.find(overlay.captionStyleId)
        val visibleChars = listOfNotNull(state.charsToShow, captionFrame.visibleChars).minOrNull()
        val rawText = visibleChars?.let { fullText.take(it.coerceIn(0, fullText.length)) } ?: fullText
        val text = TextPremiumMath.displayText(rawText, overlay.textCase)
        val visualAlpha = (state.alpha * captionFrame.alpha).coerceIn(0f, 1f)
        if (text.isEmpty() || visualAlpha <= 0.01f) return

        // Speech/thought bubble: wrapped multi-line words inside the
        // shared TextBubble geometry (the Compose preview draws the
        // same primitives, so preview and export match).
        val bubbleShape = TextBubble.Shape.fromId(overlay.bubbleShape)
        if (bubbleShape != null) {
            val styledOverlay = if (overlay.textKeyframes.isNotEmpty()) {
                val ev = com.apexstudio.app.domain.model.TextKeyframeEvaluator.evaluate(
                    overlay, (timeMs - overlay.startMs).coerceAtLeast(0L)
                )
                overlay.copy(
                    fontFamily = ev.fontFamily,
                    isBold = ev.isBold,
                    isItalic = ev.isItalic,
                    colorArgb = ev.colorArgb
                )
            } else overlay
            drawBubbleOverlay(canvas, styledOverlay, bubbleShape, text, width, height, state, visualAlpha, isHighlighted)
            return
        }

        val centerX = overlay.x.coerceIn(0f, 1f) * width
        val centerY = overlay.y.coerceIn(0f, 1f) * height

        val evaluatedStyle = if (overlay.textKeyframes.isNotEmpty()) {
            com.apexstudio.app.domain.model.TextKeyframeEvaluator.evaluate(
                overlay, (timeMs - overlay.startMs).coerceAtLeast(0L)
            )
        } else null
        val effFontFamily = if (evaluatedStyle?.fontFamily != null) evaluatedStyle.fontFamily
            else if (CaptionRtl.isRtl(overlay) && (overlay.fontFamily == "sans" || overlay.fontFamily.isBlank())) "urdu_nastaliq"
            else overlay.fontFamily
        val effIsBold = evaluatedStyle?.isBold ?: overlay.isBold
        val effIsItalic = evaluatedStyle?.isItalic ?: overlay.isItalic
        val effColorArgb = evaluatedStyle?.colorArgb ?: overlay.colorArgb

        val typeface = TextFontRegistry.resolve(
            effFontFamily, effIsBold, effIsItalic, overlay.captionFontWeight
        )

        val rtl = CaptionRtl.isRtl(overlay)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = typeface
            if (rtl) textLocale = java.util.Locale.forLanguageTag(CaptionRtl.localeTag(overlay))
            textAlign = when (overlay.textAlign.uppercase()) {
                "LEFT" -> Paint.Align.LEFT
                "RIGHT" -> Paint.Align.RIGHT
                else -> Paint.Align.CENTER
            }
            color = withAlpha(effColorArgb, visualAlpha)
            textSize = height * BASE_FONT_FRACTION * overlay.sizeScale.coerceIn(0.3f, 12f)
            letterSpacing = overlay.letterSpacingEm.coerceIn(-0.2f, 1f)
        }

        overlay.shadowColorArgb?.let { shadowColor ->
            // Angle/distance/blur/opacity are per-overlay style fields;
            // at their defaults TextStyleMath reproduces the legacy
            // radius 0.015*H and dx=dy=0.004*H exactly.
            val (shadowDx, shadowDy) = TextStyleMath.shadowOffsetPx(
                height.toFloat(), overlay.shadowAngleDeg, overlay.shadowDistanceScale
            )
            paint.setShadowLayer(
                TextStyleMath.shadowRadiusPx(height.toFloat(), overlay.shadowBlurScale),
                shadowDx,
                shadowDy,
                withAlpha(shadowColor, visualAlpha * overlay.shadowOpacity.coerceIn(0f, 1f))
            )
        }

        if (state.blurFrac > 0f) {
            paint.maskFilter = BlurMaskFilter(state.blurFrac * height, BlurMaskFilter.Blur.NORMAL)
        }

        // Auto-fit (shared rules with the Compose preview, TextAutoFit):
        // words wrap ONLY at spaces / explicit newlines, a single word
        // wider than the frame shrinks the font instead of breaking, and
        // the whole block shrinks to stay inside the frame width and
        // height. The fitted font follows the text and the pinch size.
        val maxW = width * TextAutoFit.MAX_WIDTH_FRACTION
        val maxH = height * TextAutoFit.MAX_HEIGHT_FRACTION
        val baseTextSize = paint.textSize
        val baseMetrics = paint.fontMetrics
        val lineHeightScale = overlay.lineHeightScale.coerceIn(0.7f, 2f)
        val baseLineHeightFactor = if (baseTextSize > 0f) {
            ((baseMetrics.descent - baseMetrics.ascent) / baseTextSize) *
                1.12f * lineHeightScale
        } else 1.12f * lineHeightScale
        val fit = TextAutoFit.fit(
            text = text,
            baseFontPx = baseTextSize,
            maxWidthPx = maxW,
            maxHeightPx = maxH,
            lineHeightFactor = baseLineHeightFactor,
            spaceWidth = paint.measureText(" ").coerceAtLeast(baseTextSize * 0.2f),
            measure = { word -> paint.measureText(word) }
        )
        paint.textSize = fit.fontPx
        val lines = fit.lines

        // Vertical centering: align the text block's middle (between
        // ascent and descent) to the requested centre point.
        val metrics = paint.fontMetrics
        val lineHeightPx = (metrics.descent - metrics.ascent) * 1.12f *
            overlay.lineHeightScale.coerceIn(0.7f, 2f)
        val blockHeightPx = (metrics.descent - metrics.ascent) +
            lineHeightPx * (lines.size - 1).coerceAtLeast(0)
        val textTop = centerY - blockHeightPx / 2f - metrics.ascent
        val textWidth = lines.maxOfOrNull { paint.measureText(it) } ?: 0f
        val blockBottom = textTop + metrics.descent + lineHeightPx * (lines.size - 1).coerceAtLeast(0)

        // Gradient fill spans the text block vertically.
        val gradStart = overlay.gradientStartArgb
        val gradEnd = overlay.gradientEndArgb
        if (gradStart != null && gradEnd != null) {
            paint.shader = LinearGradient(
                0f, textTop + metrics.ascent,
                0f, blockBottom,
                withAlpha(gradStart, visualAlpha),
                withAlpha(gradEnd, visualAlpha),
                Shader.TileMode.CLAMP
            )
        }

        // Text block edges for the pill / selection rect. The (x, y)
        // anchor is the block centre for CENTER, the left edge for
        // LEFT, the right edge for RIGHT.
        val textLeft = when (paint.textAlign) {
            Paint.Align.LEFT -> centerX
            Paint.Align.RIGHT -> centerX - textWidth
            else -> centerX - textWidth / 2f
        }
        val textRight = textLeft + textWidth

        // Apply the animation transform around the overlay centre.
        val wordLocalMotion = captionStyle?.wordAnimation == com.apexstudio.app.data.captions.CaptionWordAnimation.WORD_POP ||
            captionStyle?.wordAnimation == com.apexstudio.app.data.captions.CaptionWordAnimation.BOUNCE
        val scX = state.scaleX * if (wordLocalMotion) 1f else captionFrame.scale
        val scY = state.scaleY * if (wordLocalMotion) 1f else captionFrame.scale
        val needsTransform = scX != 1f || scY != 1f ||
                state.transXFrac != 0f || state.transYFrac != 0f ||
                state.rotXDeg != 0f || state.rotYDeg != 0f || state.rotZDeg != 0f
        if (needsTransform) {
            canvas.save()
            canvas.translate(
                centerX + state.transXFrac * width,
                centerY + (state.transYFrac + if (wordLocalMotion) 0f else captionFrame.verticalOffsetFraction) * height
            )
            if (state.rotZDeg != 0f) canvas.rotate(state.rotZDeg)
            if (state.rotXDeg != 0f || state.rotYDeg != 0f) {
                val camera = Camera()
                camera.save()
                camera.rotateX(state.rotXDeg)
                camera.rotateY(state.rotYDeg)
                val m = Matrix()
                camera.getMatrix(m)
                camera.restore()
                canvas.concat(m)
            }
            canvas.scale(scX, scY)
            canvas.translate(-centerX, -centerY)
        }

        try {
            // Optional rounded pill behind the text. Padding, corner
            // radius and opacity are per-overlay style fields; at their
            // defaults this is the legacy pill exactly.
            val pillPadX = TextStyleMath.pillPadXPx(width.toFloat(), overlay.bgPaddingScale)
            val pillPadY = TextStyleMath.pillPadYPx(height.toFloat(), overlay.bgPaddingScale)
            val pillRadius = TextStyleMath.pillRadiusPx(height.toFloat(), overlay.bgCornerRadiusScale)
            overlay.bgArgb?.let { bg ->
                val pill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = withAlpha(bg, visualAlpha * overlay.bgOpacity.coerceIn(0f, 1f))
                }
                canvas.drawRoundRect(
                    RectF(
                        textLeft - pillPadX,
                        textTop + metrics.ascent - pillPadY,
                        textRight + pillPadX,
                        blockBottom + pillPadY
                    ),
                    pillRadius,
                    pillRadius,
                    pill
                )
            }

            // Glow pass: glyphs drawn with a transparent fill and a
            // large zero-offset shadow layer, so only the coloured
            // halo is painted. Runs before the stroke/fill passes so
            // the glyphs themselves stay crisp on top of the bloom.
            // A fresh Paint is used so the main paint's shadow layer,
            // shader and mask filter are never mutated (the karaoke
            // branches below clone paints per run for the same reason).
            overlay.glowColorArgb?.let { glowColor ->
                val glowPaint = Paint(paint).apply {
                    shader = null
                    style = Paint.Style.FILL
                    color = 0x00000000
                    maskFilter = null
                    setShadowLayer(
                        TextStyleMath.glowRadiusPx(height.toFloat(), overlay.glowBlurScale),
                        0f,
                        0f,
                        withAlpha(glowColor, visualAlpha)
                    )
                }
                lines.forEachIndexed { i, line ->
                    drawBidiText(canvas, line, centerX, textTop + lineHeightPx * i, rtl, glowPaint)
                }
            }

            val karaokeRange = (if (CaptionStyles.find(overlay.captionStyleId) != null) {
                captionFrame.highlightRange
            } else {
                TextOverlayKaraoke.validRange(overlay)
            })?.takeIf {
                it.endUtf16Exclusive <= text.length &&
                    overlay.textCase.uppercase(java.util.Locale.ROOT) == "NONE"
            }
            val strokePaint = overlay.strokeColorArgb?.let { strokeColor ->
                Paint(paint).apply {
                    shader = null
                    style = Paint.Style.STROKE
                    strokeWidth = TextStyleMath.strokeWidthPx(height.toFloat(), overlay.strokeWidthScale)
                    color = withAlpha(strokeColor, visualAlpha)
                    clearShadowLayer()
                    maskFilter = null
                }
            }
            val fullTextLeft = when (paint.textAlign) {
                Paint.Align.LEFT -> centerX
                Paint.Align.RIGHT -> centerX - paint.measureText(text)
                else -> centerX - paint.measureText(text) / 2f
            }
            var charCursor = 0
            val lineRanges = lines.map { line ->
                val idx = text.indexOf(line, charCursor)
                val start = if (idx >= 0) idx else charCursor
                val end = start + line.length
                charCursor = end
                start until end
            }
            if (lines.size > 1) {
                lines.forEachIndexed { i, line ->
                    val y = textTop + lineHeightPx * i
                    strokePaint?.let { drawBidiText(canvas, line, centerX, y, rtl, it) }
                    drawBidiText(canvas, line, centerX, y, rtl, paint)
                    if (karaokeRange != null && i < lineRanges.size) {
                        val lineRange = lineRanges[i]
                        if (karaokeRange.startUtf16 < lineRange.last + 1 && karaokeRange.endUtf16Exclusive > lineRange.first) {
                            val localStart = (karaokeRange.startUtf16 - lineRange.first).coerceIn(0, line.length)
                            val localEnd = (karaokeRange.endUtf16Exclusive - lineRange.first).coerceIn(0, line.length)
                            if (localEnd > localStart) {
                                val lineWidth = paint.measureText(line)
                                val lineLeft = when (paint.textAlign) {
                                    Paint.Align.LEFT -> centerX
                                    Paint.Align.RIGHT -> centerX - lineWidth
                                    else -> centerX - lineWidth / 2f
                                }
                                val lineRight = lineLeft + lineWidth
                                val (wLeft, wRight) = if (!rtl) {
                                    val adv1 = paint.getRunAdvance(line, 0, line.length, 0, line.length, false, localStart)
                                    val adv2 = paint.getRunAdvance(line, 0, line.length, 0, line.length, false, localEnd)
                                    (lineLeft + minOf(adv1, adv2)) to (lineLeft + maxOf(adv1, adv2))
                                } else {
                                    val adv1 = paint.getRunAdvance(line, 0, line.length, 0, line.length, true, localStart)
                                    val adv2 = paint.getRunAdvance(line, 0, line.length, 0, line.length, true, localEnd)
                                    val x1 = lineRight - adv1
                                    val x2 = lineRight - adv2
                                    minOf(x1, x2) to maxOf(x1, x2)
                                }
                                val highlightPaint = Paint(paint).apply {
                                    shader = null
                                    color = withAlpha(overlay.highlightColorArgb, visualAlpha)
                                }
                                val wordCenterX = (wLeft + wRight) / 2f
                                val wordCenterY = y + (metrics.ascent + metrics.descent) / 2f
                                canvas.save()
                                canvas.clipRect(wLeft - 1f, y + metrics.ascent - 2f, wRight + 1f, y + metrics.descent + 2f)
                                if (captionStyle?.wordAnimation == com.apexstudio.app.data.captions.CaptionWordAnimation.WORD_POP) {
                                    canvas.scale(captionFrame.scale, captionFrame.scale, wordCenterX, wordCenterY)
                                } else if (captionStyle?.wordAnimation == com.apexstudio.app.data.captions.CaptionWordAnimation.BOUNCE) {
                                    canvas.translate(0f, captionFrame.verticalOffsetFraction * height)
                                }
                                strokePaint?.let { sp ->
                                    val hsp = Paint(sp).apply {
                                        clearShadowLayer()
                                        maskFilter = null
                                        color = withAlpha(overlay.strokeColorArgb ?: 0L, visualAlpha)
                                    }
                                    drawBidiText(canvas, line, centerX, y, rtl, hsp)
                                }
                                drawBidiText(canvas, line, centerX, y, rtl, highlightPaint)
                                canvas.restore()
                            }
                        }
                    }
                }
            } else if (karaokeRange != null && wordLocalMotion) {
                val lineWidth = paint.measureText(text)
                val lineLeft = when (paint.textAlign) {
                    Paint.Align.LEFT -> centerX
                    Paint.Align.RIGHT -> centerX - lineWidth
                    else -> centerX - lineWidth / 2f
                }
                val lineRight = lineLeft + lineWidth
                val (wLeft, wRight) = if (!rtl) {
                    val adv1 = paint.getRunAdvance(text, 0, text.length, 0, text.length, false, karaokeRange.startUtf16)
                    val adv2 = paint.getRunAdvance(text, 0, text.length, 0, text.length, false, karaokeRange.endUtf16Exclusive)
                    (lineLeft + minOf(adv1, adv2)) to (lineLeft + maxOf(adv1, adv2))
                } else {
                    val adv1 = paint.getRunAdvance(text, 0, text.length, 0, text.length, true, karaokeRange.startUtf16)
                    val adv2 = paint.getRunAdvance(text, 0, text.length, 0, text.length, true, karaokeRange.endUtf16Exclusive)
                    val x1 = lineRight - adv1
                    val x2 = lineRight - adv2
                    minOf(x1, x2) to maxOf(x1, x2)
                }
                strokePaint?.let { drawBidiText(canvas, text, centerX, textTop, rtl, it) }
                drawBidiText(canvas, text, centerX, textTop, rtl, paint)
                val highlightPaint = Paint(paint).apply {
                    shader = null
                    color = withAlpha(overlay.highlightColorArgb, visualAlpha)
                }
                val wordCenterX = (wLeft + wRight) / 2f
                val wordCenterY = textTop + (metrics.ascent + metrics.descent) / 2f
                canvas.save()
                canvas.clipRect(wLeft - 1f, textTop + metrics.ascent - 2f, wRight + 1f, textTop + metrics.descent + 2f)
                if (captionStyle?.wordAnimation == com.apexstudio.app.data.captions.CaptionWordAnimation.WORD_POP) {
                    canvas.scale(captionFrame.scale, captionFrame.scale, wordCenterX, wordCenterY)
                } else if (captionStyle?.wordAnimation == com.apexstudio.app.data.captions.CaptionWordAnimation.BOUNCE) {
                    canvas.translate(0f, captionFrame.verticalOffsetFraction * height)
                }
                strokePaint?.let { sp ->
                    val hsp = Paint(sp).apply {
                        clearShadowLayer()
                        maskFilter = null
                        color = withAlpha(overlay.strokeColorArgb ?: 0L, visualAlpha)
                    }
                    drawBidiText(canvas, text, centerX, textTop, rtl, hsp)
                }
                drawBidiText(canvas, text, centerX, textTop, rtl, highlightPaint)
                canvas.restore()
            } else if (state.staggerProgress != null && state.staggerProgress < 1f &&
                karaokeRange == null && !((overlay.waveEnabled || overlay.curveAmount != 0f) && waveAppliesTo(text))) {
                // Per-word / per-character stagger: each unit fades
                // and rises in sequence. drawTextRun keeps the full
                // string as shaping context (Urdu RTL safe), same
                // math the Compose preview uses via SpanStyle alpha.
                val ranges = if (overlay.staggerMode.uppercase() == "CHAR") {
                    TextStaggerMath.charRanges(text)
                } else {
                    TextStaggerMath.wordRanges(text)
                }
                val basePaint = Paint(paint).apply { textAlign = Paint.Align.LEFT }
                val baseStroke = strokePaint?.let { Paint(it).apply { textAlign = Paint.Align.LEFT } }
                ranges.forEachIndexed { idx, range ->
                    val up = TextStaggerMath.unitProgress(
                        state.staggerProgress, idx, ranges.size, overlay.staggerAmount
                    )
                    if (up <= 0.01f) return@forEachIndexed
                    val x = fullTextLeft + paint.getRunAdvance(
                        text, 0, text.length, 0, text.length, false, range.first
                    )
                    val y = textTop + (1f - up) * height * 0.03f
                    val unitPaint = Paint(basePaint).apply {
                        color = withAlpha(overlay.colorArgb, visualAlpha * up)
                        if (shader != null) alpha = (255 * up).toInt().coerceIn(0, 255)
                    }
                    baseStroke?.let { sp ->
                        val unitStroke = Paint(sp).apply { alpha = (255 * visualAlpha * up).toInt().coerceIn(0, 255) }
                        canvas.drawTextRun(text, range.first, range.last + 1, 0, text.length, x, y, rtl, unitStroke)
                    }
                    canvas.drawTextRun(text, range.first, range.last + 1, 0, text.length, x, y, rtl, unitPaint)
                }
            } else {
                val curveOn = overlay.curveAmount != 0f
                // Per-character drawing breaks Arabic/Urdu letter joining, so RTL text
                // keeps the shaped whole-line path.
                val waveOn = !rtl && (overlay.waveEnabled || curveOn) && waveAppliesTo(text)
                if (waveOn) {
                    val waveSettings = TextWaveSettings(
                        overlay.waveAmplitudePx, overlay.waveFrequency,
                        overlay.wavePhase, overlay.waveSpeed
                    )
                    val waveScale = height.toFloat() / 1080f
                    val savedAlign = paint.textAlign
                    val savedStrokeAlign = strokePaint?.textAlign
                    paint.textAlign = Paint.Align.LEFT
                    strokePaint?.textAlign = Paint.Align.LEFT
                    try {
                        strokePaint?.let { sp ->
                            var sx = fullTextLeft
                            for (i in text.indices) {
                                val ch = text[i].toString()
                                canvas.drawText(ch, sx, textTop + (if (overlay.waveEnabled) textWaveOffsetY(i, timeMs, waveSettings) * waveScale else 0f) + TextPremiumMath.curveOffsetY(i, text.length, overlay.curveAmount, sp.textSize), sp)
                                sx += sp.measureText(ch)
                            }
                        }
                        var x = fullTextLeft
                        for (i in text.indices) {
                            val ch = text[i].toString()
                            canvas.drawText(ch, x, textTop + (if (overlay.waveEnabled) textWaveOffsetY(i, timeMs, waveSettings) * waveScale else 0f) + TextPremiumMath.curveOffsetY(i, text.length, overlay.curveAmount, paint.textSize), paint)
                            x += paint.measureText(ch)
                        }
                    } finally {
                        paint.textAlign = savedAlign
                        strokePaint?.let { it.textAlign = savedStrokeAlign ?: Paint.Align.LEFT }
                    }
                } else {
                    strokePaint?.let { drawBidiText(canvas, text, centerX, textTop, rtl, it) }
                    drawBidiText(canvas, text, centerX, textTop, rtl, paint)
                }
                if (karaokeRange != null) {
                    val lineWidth = paint.measureText(text)
                    val lineLeft = when (paint.textAlign) {
                        Paint.Align.LEFT -> centerX
                        Paint.Align.RIGHT -> centerX - lineWidth
                        else -> centerX - lineWidth / 2f
                    }
                    val lineRight = lineLeft + lineWidth
                    val (wLeft, wRight) = if (!rtl) {
                        val adv1 = paint.getRunAdvance(text, 0, text.length, 0, text.length, false, karaokeRange.startUtf16)
                        val adv2 = paint.getRunAdvance(text, 0, text.length, 0, text.length, false, karaokeRange.endUtf16Exclusive)
                        (lineLeft + minOf(adv1, adv2)) to (lineLeft + maxOf(adv1, adv2))
                    } else {
                        val adv1 = paint.getRunAdvance(text, 0, text.length, 0, text.length, true, karaokeRange.startUtf16)
                        val adv2 = paint.getRunAdvance(text, 0, text.length, 0, text.length, true, karaokeRange.endUtf16Exclusive)
                        val x1 = lineRight - adv1
                        val x2 = lineRight - adv2
                        minOf(x1, x2) to maxOf(x1, x2)
                    }
                    val highlightPaint = Paint(paint).apply {
                        shader = null
                        color = withAlpha(overlay.highlightColorArgb, visualAlpha)
                    }
                    canvas.save()
                    canvas.clipRect(wLeft - 1f, textTop + metrics.ascent - 2f, wRight + 1f, textTop + metrics.descent + 2f)
                    strokePaint?.let { sp ->
                        val hsp = Paint(sp).apply {
                            clearShadowLayer()
                            maskFilter = null
                            color = withAlpha(overlay.strokeColorArgb ?: 0L, visualAlpha)
                        }
                        drawBidiText(canvas, text, centerX, textTop, rtl, hsp)
                    }
                    drawBidiText(canvas, text, centerX, textTop, rtl, highlightPaint)
                    canvas.restore()
                }
            }

            if (isHighlighted) {
                val border = Paint().apply {
                    style = Paint.Style.STROKE
                    strokeWidth = (height * 0.004f).coerceAtLeast(2f)
                    color = 0xFF00E5FF.toInt()
                }
                canvas.drawRoundRect(
                    RectF(
                        textLeft - pillPadX,
                        textTop + metrics.ascent - pillPadY,
                        textRight + pillPadX,
                        blockBottom + pillPadY
                    ),
                    pillRadius,
                    pillRadius,
                    border
                )
            }
        } finally {
            if (needsTransform) canvas.restore()
        }
    }

    /**
     * Bubble text: words wrap to [TextBubble.MAX_BUBBLE_WIDTH_FRACTION]
     * of the frame, the bubble shape wraps the wrapped block, and the
     * intro/outro alpha, scale, translation and Z-rotation apply
     * around the overlay centre (3D flip animations degrade to their
     * scale/alpha for bubbles). Same geometry the preview draws.
     */
    private fun drawBubbleOverlay(
        canvas: Canvas,
        overlay: TextOverlay,
        shape: TextBubble.Shape,
        text: String,
        width: Int,
        height: Int,
        state: TextAnimEngine.State,
        visualAlpha: Float,
        isHighlighted: Boolean
    ) {
        val centerX = overlay.x.coerceIn(0f, 1f) * width
        val centerY = overlay.y.coerceIn(0f, 1f) * height
        val rtl = CaptionRtl.isRtl(overlay)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = TextFontRegistry.resolve(
                overlay.fontFamily, overlay.isBold, overlay.isItalic, overlay.captionFontWeight
            )
            if (rtl) textLocale = java.util.Locale.forLanguageTag(CaptionRtl.localeTag(overlay))
            textAlign = Paint.Align.CENTER
            color = withAlpha(overlay.colorArgb, visualAlpha)
            textSize = height * BASE_FONT_FRACTION * overlay.sizeScale.coerceIn(0.3f, 12f)
            letterSpacing = overlay.letterSpacingEm.coerceIn(-0.2f, 1f)
        }
        overlay.shadowColorArgb?.let { shadowColor ->
            val (dx, dy) = TextStyleMath.shadowOffsetPx(
                height.toFloat(), overlay.shadowAngleDeg, overlay.shadowDistanceScale
            )
            paint.setShadowLayer(
                TextStyleMath.shadowRadiusPx(height.toFloat(), overlay.shadowBlurScale),
                dx, dy,
                withAlpha(shadowColor, visualAlpha * overlay.shadowOpacity.coerceIn(0f, 1f))
            )
        }
        if (state.blurFrac > 0f) {
            paint.maskFilter = BlurMaskFilter(state.blurFrac * height, BlurMaskFilter.Blur.NORMAL)
        }
        // Same wrap width as the preview: its box max is this
        // fraction plus bubble padding, so text wraps identically.
        val maxLineWidth = width * TextBubble.MAX_BUBBLE_WIDTH_FRACTION
        var lines = TextBubble.wrapLines(text, maxLineWidth) { paint.measureText(it) }
        // Backstop shrink: a single unbreakable word wider than the
        // bubble scales the type down instead of spilling out.
        val widest = lines.maxOfOrNull { paint.measureText(it) } ?: 0f
        if (widest > maxLineWidth && widest > 0f) {
            paint.textSize *= maxLineWidth / widest
            lines = TextBubble.wrapLines(text, maxLineWidth) { paint.measureText(it) }
        }
        val metrics = paint.fontMetrics
        val lineHeight = (metrics.descent - metrics.ascent) * 1.12f * overlay.lineHeightScale.coerceIn(0.7f, 2f)
        val blockWidth = lines.maxOfOrNull { paint.measureText(it) } ?: 0f
        val blockHeight = lineHeight * lines.size
        val padX = height * 0.028f
        val padY = height * 0.022f
        val left = centerX - blockWidth / 2f
        val top = centerY - blockHeight / 2f

        canvas.save()
        canvas.translate(
            centerX + state.transXFrac * width,
            centerY + state.transYFrac * height
        )
        if (state.rotZDeg != 0f) canvas.rotate(state.rotZDeg)
        canvas.scale(state.scaleX, state.scaleY)
        canvas.translate(-centerX, -centerY)
        try {
            val primitives = TextBubble.primitives(
                shape = shape,
                tail = TextBubble.Tail.fromId(overlay.bubbleTail),
                left = left, top = top,
                right = left + blockWidth, bottom = top + blockHeight,
                padX = padX, padY = padY
            )
            val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = withAlpha(overlay.bubbleColorArgb ?: 0xFFFFFFFFL, visualAlpha)
            }
            val outline = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = (height * 0.004f).coerceAtLeast(2f)
                color = withAlpha(overlay.bubbleOutlineArgb ?: 0xFF14181FL, visualAlpha)
            }
            // Fill every primitive first, then outline, so cloud /
            // thought unions don't show internal seams.
            for (pass in listOf(fill, outline)) {
                for (primitive in primitives) drawBubblePrimitive(canvas, primitive, pass)
            }
            val strokePaint = overlay.strokeColorArgb?.let { strokeColor ->
                Paint(paint).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = TextStyleMath.strokeWidthPx(height.toFloat(), overlay.strokeWidthScale)
                    color = withAlpha(strokeColor, visualAlpha)
                    clearShadowLayer()
                    maskFilter = null
                }
            }
            var baseline = top - metrics.ascent + (lineHeight - (metrics.descent - metrics.ascent)) / 2f
            for (line in lines) {
                strokePaint?.let { drawBidiText(canvas, line, centerX, baseline, rtl, it) }
                drawBidiText(canvas, line, centerX, baseline, rtl, paint)
                baseline += lineHeight
            }
            if (isHighlighted) {
                val border = Paint().apply {
                    style = Paint.Style.STROKE
                    strokeWidth = (height * 0.004f).coerceAtLeast(2f)
                    color = 0xFF00E5FF.toInt()
                }
                canvas.drawRect(
                    RectF(left - padX, top - padY, left + blockWidth + padX, top + blockHeight + padY),
                    border
                )
            }
        } finally {
            canvas.restore()
        }
    }

    private fun drawBubblePrimitive(
        canvas: Canvas,
        primitive: TextBubble.Primitive,
        paint: Paint
    ) {
        when (primitive) {
            is TextBubble.Primitive.RoundRect -> canvas.drawRoundRect(
                RectF(primitive.left, primitive.top, primitive.right, primitive.bottom),
                primitive.radius, primitive.radius, paint
            )
            is TextBubble.Primitive.Ellipse -> canvas.drawOval(
                RectF(primitive.left, primitive.top, primitive.right, primitive.bottom), paint
            )
            is TextBubble.Primitive.Circle ->
                canvas.drawCircle(primitive.cx, primitive.cy, primitive.radius, paint)
            is TextBubble.Primitive.Polygon -> {
                val path = android.graphics.Path()
                primitive.points.forEachIndexed { index, (x, y) ->
                    if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                path.close()
                canvas.drawPath(path, paint)
            }
        }
    }
}
