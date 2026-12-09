package com.apexstudio.app.ui.screens.editor

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apexstudio.app.data.text.TextAnimEngine
import com.apexstudio.app.data.text.TextFontRegistry
import com.apexstudio.app.data.captions.CaptionStyleEngine
import com.apexstudio.app.data.captions.CaptionWordAnimation
import com.apexstudio.app.data.captions.CaptionStyles
import com.apexstudio.app.domain.model.TextOverlay
import com.apexstudio.app.domain.model.TextOverlayKaraoke
import com.apexstudio.app.ui.theme.EditorPalette as ApexPalette

internal fun textOverlayOutlineStyle(
    strokeColorArgb: Long,
    frameHeightPx: Float,
    strokeWidthScale: Float = 1f
): TextStyle =
    TextStyle(
        color = Color(strokeColorArgb.toInt()),
        drawStyle = Stroke(
            width = com.apexstudio.app.data.text.TextStyleMath.strokeWidthPx(frameHeightPx, strokeWidthScale)
        )
    )

/**
 * Professional CapCut-style interactive, draggable, resizable, and animated text overlay.
 *
 * Animation state comes from [TextAnimEngine] — the same math the
 * export path ([TextOverlayGlEffect]) uses, so the live preview and
 * the baked MP4 match, including intro presets, outros and loops.
 */
@Composable
fun AnimatedTextOverlayView(
    overlay: TextOverlay,
    isSelected: Boolean,
    containerWidth: Dp,
    containerHeight: Dp,
    currentTimeMs: Long,
    isPlaying: Boolean,
    onSelect: () -> Unit,
    onPositionChange: (newX: Float, newY: Float) -> Unit,
    onEditText: () -> Unit = {},
    captionTrackOverlays: List<TextOverlay> = listOf(overlay),
    modifier: Modifier = Modifier
) {
    // Keep manual text editable, but never stack every generated phrase/word at the playhead.
    if (!TextOverlayKaraoke.isVisibleForEditor(overlay, currentTimeMs)) return
    var posX by remember(overlay.id) { mutableFloatStateOf(overlay.x) }
    var posY by remember(overlay.id) { mutableFloatStateOf(overlay.y) }
    var currentScale by remember(overlay.id, overlay.sizeScale) { mutableFloatStateOf(overlay.sizeScale) }
    var textWidthPx by remember(overlay.id) { mutableFloatStateOf(0f) }

    val density = LocalDensity.current
    val containerWidthPx = with(density) { containerWidth.toPx() }.coerceAtLeast(1f)
    val containerHeightPx = with(density) { containerHeight.toPx() }.coerceAtLeast(1f)

    LaunchedEffect(overlay.x, overlay.y, overlay.sizeScale) {
        posX = overlay.x
        posY = overlay.y
        currentScale = overlay.sizeScale
    }

    // Shared animation math — identical to what export bakes.
    val anim = TextAnimEngine.compute(overlay, currentTimeMs)
    val captionFrame = CaptionStyleEngine.frameForOverlay(overlay, currentTimeMs, captionTrackOverlays)
    val captionStyle = CaptionStyles.find(overlay.captionStyleId)

    // Compute keyframe interpolation if keyframes are defined
    val kfTransform = if (overlay.keyframes.keyframes.isNotEmpty()) {
        overlay.keyframes.interpolateAt(currentTimeMs)
    } else {
        null
    }

    // Compute animated attributes
    val displayAlpha = (overlay.opacity * (kfTransform?.opacity ?: 1f) * anim.alpha * captionFrame.alpha).coerceIn(0f, 1f)
    val transformScaleX = (kfTransform?.scale ?: 1f) * anim.scaleX
    val transformScaleY = (kfTransform?.scale ?: 1f) * anim.scaleY
    val scaleXAnim = currentScale * transformScaleX
    val scaleYAnim = currentScale * transformScaleY
    val offsetXPx = (kfTransform?.translateX ?: 0f) * containerWidthPx + anim.transXFrac * containerWidthPx
    val offsetYPx = (kfTransform?.translateY ?: 0f) * containerHeightPx + anim.transYFrac * containerHeightPx
    val rotationZAnim = overlay.rotationDeg + (kfTransform?.rotationDeg ?: 0f) + anim.rotZDeg
    val cameraDistAnim = 16f * density.density
    val visibleChars = listOfNotNull(anim.charsToShow, captionFrame.visibleChars).minOrNull()
    val displayText = visibleChars?.let { overlay.text.take(it.coerceIn(0, overlay.text.length)) }
        ?: overlay.text

    // LEFT pins the block's left edge at the anchor, RIGHT the right
    // edge; CENTER keeps the classic centred behaviour. The content
    // box is centred on the anchor by layout, so shift it by half the
    // measured text width to move the correct edge onto the anchor.
    val alignShiftDp = with(density) {
        when (overlay.textAlign.uppercase()) {
            "LEFT" -> (textWidthPx / 2f).toDp()
            "RIGHT" -> (-textWidthPx / 2f).toDp()
            else -> 0.dp
        }
    }
    val offsetXDp = with(density) { offsetXPx.toDp() }
    val offsetYDp = with(density) { offsetYPx.toDp() }

    // Bundled OFL fonts ship real bold/italic faces, so the typeface
    // already carries the weight — don't double up with synthetic
    // Compose styling. System families still use B/I styling.
    val isBundledFont = remember(overlay.fontFamily) {
        TextFontRegistry.find(overlay.fontFamily)?.regularAsset != null
    }
    val fontFam = rememberTextFontFamily(overlay.fontFamily, overlay.isBold, overlay.isItalic, overlay.captionFontWeight)

    val textColor = Color(overlay.colorArgb.toInt())
    // Shadow geometry comes from the same TextStyleMath the sprite
    // renderer (preview bitmap + export) uses, fed with the container
    // (= video frame) height, so the interactive twin tracks export.
    val shadow = overlay.shadowColorArgb?.let {
        val (sdx, sdy) = com.apexstudio.app.data.text.TextStyleMath.shadowOffsetPx(
            containerHeightPx, overlay.shadowAngleDeg, overlay.shadowDistanceScale
        )
        Shadow(
            color = Color(it.toInt()).copy(
                alpha = Color(it.toInt()).alpha * overlay.shadowOpacity.coerceIn(0f, 1f)
            ),
            offset = Offset(sdx, sdy),
            blurRadius = com.apexstudio.app.data.text.TextStyleMath.shadowRadiusPx(
                containerHeightPx, overlay.shadowBlurScale
            )
        )
    }
    val glowColor = overlay.glowColorArgb?.let { Color(it.toInt()) }
    val glowBlurDp = with(density) {
        com.apexstudio.app.data.text.TextStyleMath.glowRadiusPx(
            containerHeightPx, overlay.glowBlurScale
        ).toDp()
    }
    val gradientBrush = run {
        val s = overlay.gradientStartArgb
        val e = overlay.gradientEndArgb
        if (s != null && e != null) {
            Brush.verticalGradient(listOf(Color(s.toInt()), Color(e.toInt())))
        } else null
    }

    val fontSizeSp = (20f * currentScale).coerceIn(10f, 80f)
    val karaokeRange = if (captionStyle != null) captionFrame.highlightRange else TextOverlayKaraoke.validRange(overlay)

    fun baselineShiftFor(sizeSp: Float): Float = with(density) {
        if (captionFrame.verticalOffsetFraction == 0f) 0f
        else (-captionFrame.verticalOffsetFraction * containerHeightPx) / sizeSp.sp.toPx().coerceAtLeast(1f)
    }
    fun buildKaraokeText(sizeSp: Float, baselineShift: Float, outlineOnly: Boolean = false) = buildAnnotatedString {
        append(displayText)
        if (karaokeRange != null && karaokeRange.endUtf16Exclusive <= displayText.length) {
            val highlightColor = if (outlineOnly) Color.Unspecified else Color(overlay.highlightColorArgb.toInt())
            val span = when (captionStyle?.wordAnimation) {
                CaptionWordAnimation.WORD_POP -> SpanStyle(
                    color = highlightColor,
                    fontSize = (sizeSp * captionFrame.scale).sp
                )
                CaptionWordAnimation.BOUNCE -> SpanStyle(
                    color = highlightColor,
                    baselineShift = BaselineShift(baselineShift)
                )
                CaptionWordAnimation.KARAOKE_FILL -> SpanStyle(color = highlightColor)
                else -> SpanStyle(color = highlightColor)
            }
            addStyle(span, karaokeRange.startUtf16, karaokeRange.endUtf16Exclusive)
        }
    }

    val baseBounceBaselineShift = baselineShiftFor(fontSizeSp)
    val baseKaraokeText = remember(displayText, karaokeRange, overlay.highlightColorArgb, overlay.text,
        captionStyle?.id, captionStyle?.wordAnimation, captionFrame.scale, baseBounceBaselineShift, fontSizeSp) {
        buildKaraokeText(fontSizeSp, baseBounceBaselineShift)
    }
    val textFontWeight = if (overlay.captionFontWeight != null) FontWeight.Normal
        else if (!isBundledFont && overlay.isBold) FontWeight.Bold else FontWeight.Normal
    val textFontStyle = if (!isBundledFont && overlay.isItalic) FontStyle.Italic else FontStyle.Normal
    val textLetterSpacing = overlay.letterSpacingEm.coerceIn(-0.2f, 1f).sp
    val measurementStyle = TextStyle(
        fontSize = fontSizeSp.sp,
        fontWeight = textFontWeight,
        fontStyle = textFontStyle,
        fontFamily = fontFam,
        letterSpacing = textLetterSpacing
    )
    val textMeasurer = rememberTextMeasurer()
    val naturalTextWidthPx = remember(baseKaraokeText, measurementStyle) {
        textMeasurer.measure(
            text = baseKaraokeText,
            style = measurementStyle,
            softWrap = false,
            maxLines = 2
        ).size.width.toFloat()
    }
    // The outer drag margin (10dp) and text-box padding (12dp) consume 44dp total.
    val horizontalChromePx = with(density) { 44.dp.toPx() }
    val maxPreviewTextWidthPx = minOf(
        containerWidthPx * 0.9f,
        (containerWidthPx - horizontalChromePx).coerceAtLeast(1f)
    )
    val textFitScale = if (naturalTextWidthPx > maxPreviewTextWidthPx && naturalTextWidthPx > 0f) {
        (maxPreviewTextWidthPx * 0.98f) / naturalTextWidthPx
    } else 1f
    val fittedFontSizeSp = fontSizeSp * textFitScale
    val bounceBaselineShift = baselineShiftFor(fittedFontSizeSp)
    val karaokeText = remember(displayText, karaokeRange, overlay.highlightColorArgb, overlay.text,
        captionStyle?.id, captionStyle?.wordAnimation, captionFrame.scale, bounceBaselineShift, fittedFontSizeSp) {
        buildKaraokeText(fittedFontSizeSp, bounceBaselineShift)
    }
    val strokeKaraokeText = remember(displayText, karaokeRange, overlay.strokeColorArgb, overlay.text,
        captionStyle?.id, captionStyle?.wordAnimation, captionFrame.scale, bounceBaselineShift, fittedFontSizeSp) {
        buildKaraokeText(fittedFontSizeSp, bounceBaselineShift, outlineOnly = true)
    }
    val outlineStyle = overlay.strokeColorArgb?.let {
        textOverlayOutlineStyle(it, containerHeightPx, overlay.strokeWidthScale)
            .copy(letterSpacing = textLetterSpacing)
    }
    val blurDp = with(density) { (anim.blurFrac * containerHeightPx).toDp() }

    // Mask (Text Reveal template): evaluated at the playhead, applied
    // to the whole text Box (pill + glyphs) in frame space. The Box's
    // layout origin on screen = anchor offset + keyframe/anim offset +
    // align shift - the 48dp/24dp centring fudge, plus the 10dp outer
    // padding. Computed in px so the wipe edge lands exactly where the
    // export shader puts it.
    val mask = overlay.effectiveMaskAt(currentTimeMs)
    val innerLeftPx = containerWidthPx * posX -
        with(density) { 48.dp.toPx() } + offsetXPx +
        with(density) { alignShiftDp.toPx() } + with(density) { 10.dp.toPx() }
    val innerTopPx = containerHeightPx * posY -
        with(density) { 24.dp.toPx() } + offsetYPx + with(density) { 10.dp.toPx() }

    Box(
        modifier = modifier
            .offset(
                x = containerWidth * posX - 48.dp + offsetXDp + alignShiftDp,
                y = containerHeight * posY - 24.dp + offsetYDp
            )
            .pointerInput(overlay.id) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    val newX = (posX + dragAmount.x / containerWidthPx).coerceIn(0.05f, 0.95f)
                    val newY = (posY + dragAmount.y / containerHeightPx).coerceIn(0.05f, 0.95f)
                    posX = newX
                    posY = newY
                    onPositionChange(newX, newY)
                }
            }
            .pointerInput(overlay.id) {
                detectTapGestures(
                    onTap = { onSelect() },
                    onDoubleTap = {
                        onSelect()
                        onEditText()
                    }
                )
            }
            .padding(10.dp) // Keep a generous touch margin while dragging the selected title.
    ) {
        // Main Text Box with Border and Background
        Box(
            modifier = Modifier
                .textMaskClip(
                    mask = mask,
                    innerLeftPx = innerLeftPx,
                    innerTopPx = innerTopPx,
                    scaleX = scaleXAnim,
                    scaleY = scaleYAnim,
                    containerWidthPx = containerWidthPx,
                    containerHeightPx = containerHeightPx
                )
                .graphicsLayer {
                    alpha = displayAlpha
                    rotationX = anim.rotXDeg
                    rotationY = anim.rotYDeg
                    rotationZ = rotationZAnim
                    scaleX = transformScaleX
                    scaleY = transformScaleY
                    cameraDistance = cameraDistAnim
                    shadowElevation = if (anim.rotXDeg != 0f || anim.rotYDeg != 0f) 8f else 0f
                }
                .then(
                    if (anim.blurFrac > 0f && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        Modifier.blur(blurDp)
                    } else Modifier
                )
                .clip(RoundedCornerShape(8.dp * overlay.bgCornerRadiusScale.coerceIn(0f, 3f)))
                .background(
                    if (overlay.bgArgb != null) Color(overlay.bgArgb.toInt()).copy(
                        alpha = Color(overlay.bgArgb.toInt()).alpha *
                            overlay.bgOpacity.coerceIn(0f, 1f)
                    )
                    else Color.Transparent
                )
                .border(
                    width = if (isSelected) 1.5.dp else 0.dp,
                    color = if (isSelected) ApexPalette.NeonCyan else Color.Transparent,
                    shape = RoundedCornerShape(8.dp * overlay.bgCornerRadiusScale.coerceIn(0f, 3f))
                )
                .padding(
                    horizontal = 12.dp * overlay.bgPaddingScale.coerceIn(0f, 3f),
                    vertical = 6.dp * overlay.bgPaddingScale.coerceIn(0f, 3f)
                )
        ) {
            // Glow layer: the same glyphs in the glow colour, blurred,
            // behind the stroke/fill layers (Compose TextStyle supports
            // only one Shadow, so the bloom is a separate layer — the
            // same technique the style-gallery tiles use).
            glowColor?.let { gc ->
                Text(
                    text = karaokeText.ifEmpty { androidx.compose.ui.text.AnnotatedString(" ") },
                    color = gc,
                    fontSize = fittedFontSizeSp.sp,
                    fontWeight = textFontWeight,
                    fontStyle = textFontStyle,
                    fontFamily = fontFam,
                    style = TextStyle(letterSpacing = textLetterSpacing),
                    softWrap = false,
                    maxLines = 2,
                    overflow = TextOverflow.Clip,
                    modifier = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        Modifier.blur(glowBlurDp)
                    } else Modifier
                )
            }
            outlineStyle?.let { style ->
                Text(
                    text = strokeKaraokeText.ifEmpty { androidx.compose.ui.text.AnnotatedString(" ") },
                    fontSize = fittedFontSizeSp.sp,
                    fontWeight = textFontWeight,
                    fontStyle = textFontStyle,
                    fontFamily = fontFam,
                    style = style,
                    softWrap = false,
                    maxLines = 2,
                    overflow = TextOverflow.Clip
                )
            }
            Text(
                text = karaokeText.ifEmpty { androidx.compose.ui.text.AnnotatedString(" ") },
                color = if (gradientBrush == null) textColor else Color.Unspecified,
                fontSize = fittedFontSizeSp.sp,
                // TextFontRegistry resolves captionFontWeight into the single
                // Typeface-backed family; avoid asking Compose to synthesize it again.
                fontWeight = textFontWeight,
                fontStyle = textFontStyle,
                fontFamily = fontFam,
                style = TextStyle(
                    brush = gradientBrush,
                    shadow = shadow,
                    letterSpacing = textLetterSpacing
                ),
                softWrap = false,
                maxLines = 2,
                overflow = TextOverflow.Clip,
                onTextLayout = { textWidthPx = it.size.width.toFloat() }
            )
        }

        // Keep selection to a simple outline. Text editing, size, duplicate and delete actions
        // live in the editor dock/panel instead of covering the title and video preview.
    }
}
