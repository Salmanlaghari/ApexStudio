package com.apexstudio.app.ui.screens.editor

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke as DrawStroke
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntSize
import kotlin.math.atan2
import kotlin.math.roundToInt
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apexstudio.app.data.text.TextAnimEngine
import com.apexstudio.app.data.text.TextAutoFit
import com.apexstudio.app.data.text.TextEditorVisibility
import com.apexstudio.app.data.text.TextBoxTransformMath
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
 * CapCut-style on-canvas text box (Prince, 20 Dec 2026): tap the
 * words and the keyboard opens straight away for inline typing —
 * no big panel first. Drag to move freely with centre/safe-area
 * snap guides, pinch or corner handle to resize, top handle (or
 * pinch) to rotate a full 360°, ✕ handle to delete. The style
 * panel stays on the Text toolbar / timeline layer tap. Banner and bubble overlays are plain
 * [TextOverlay]s, so they get the same direct manipulation.
 *
 * The box is centre-anchored on the model (x, y) by measured size —
 * no fixed offset fudge — and the font size is the export renderer's
 * 0.07 * frameHeight * sizeScale, so preview and baked MP4 match.
 * Animation state comes from [TextAnimEngine], the same math the
 * export path ([TextOverlayGlEffect]) uses.
 *
 * Gesture moves update local state + the model with persist=false;
 * the model is persisted once when the gesture ends. (Persisting on
 * every move event was the old drag lag.)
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
    /** Effective transform at the playhead; persist=false during a gesture, true on release. */
    onTransform: (x: Float, y: Float, sizeScale: Float, rotationDeg: Float, persist: Boolean) -> Unit =
        { _, _, _, _, _ -> },
    /** Inline word edit commit. Null hides the edit handle / tap-to-edit. */
    onTextChange: ((String) -> Unit)? = null,
    /** Null hides the delete handle. */
    onDelete: (() -> Unit)? = null,
    /** Snap-guide state while dragging: (dragging, snappedX, snappedY). */
    onSnapGuides: (dragging: Boolean, snappedX: Boolean, snappedY: Boolean) -> Unit =
        { _, _, _ -> },
    captionTrackOverlays: List<TextOverlay> = listOf(overlay),
    // Keyframes live on the PROJECT clock (toggle/drag write
    // livePlayheadMs), while currentTimeMs here is clip-local caption
    // time. Interpolating keyframes on the local clock made text
    // keyframes not move for clips not starting at 0 (Prince,
    // 21 Dec 2026).
    keyframeTimeMs: Long = currentTimeMs,
    modifier: Modifier = Modifier
) {
    // Keep manual text editable, but never stack every generated phrase/word at the playhead.
    if (!TextOverlayKaraoke.isVisibleForEditor(overlay, currentTimeMs)) return
    // Effective transform at the playhead (base fields composed with
    // keyframe interpolation). Local state leads during a gesture so
    // the box follows the finger with zero model round-trip lag; the
    // model is written live with persist=false and persisted on release.
    val textKfEval = if (overlay.textKeyframes.isNotEmpty()) {
        com.apexstudio.app.domain.model.TextKeyframeEvaluator.evaluate(
            overlay, (currentTimeMs - overlay.startMs).coerceAtLeast(0L)
        )
    } else null
    val kfAtPlayhead = if (textKfEval == null && overlay.keyframes.keyframes.isNotEmpty()) {
        overlay.keyframes.interpolateAt(keyframeTimeMs)
    } else null
    val effModelX = textKfEval?.x ?: (overlay.x + (kfAtPlayhead?.translateX ?: 0f))
    val effModelY = textKfEval?.y ?: (overlay.y + (kfAtPlayhead?.translateY ?: 0f))
    val effModelScale = textKfEval?.sizeScale ?: (overlay.sizeScale * (kfAtPlayhead?.scale ?: 1f))
    val effModelRotation = textKfEval?.rotationDeg ?: (overlay.rotationDeg + (kfAtPlayhead?.rotationDeg ?: 0f))
    val effFontFamily = if (textKfEval?.fontFamily != null) textKfEval.fontFamily
        else if (com.apexstudio.app.data.text.CaptionRtl.isRtl(overlay) && (overlay.fontFamily == "sans" || overlay.fontFamily.isBlank())) "urdu_nastaliq"
        else overlay.fontFamily
    val effIsBold = textKfEval?.isBold ?: overlay.isBold
    val effIsItalic = textKfEval?.isItalic ?: overlay.isItalic
    val effColorArgb = textKfEval?.colorArgb ?: overlay.colorArgb

    var posX by remember(overlay.id) { mutableFloatStateOf(effModelX) }
    var posY by remember(overlay.id) { mutableFloatStateOf(effModelY) }
    // RAW (unsnapped) anchor + rotation. Pan/rotation deltas must
    // accumulate here, never on the snapped value: adding a small
    // finger delta to a centre-snapped 0.5 and re-snapping threw the
    // travel away every event, so text stuck at centre forever.
    var rawPosX by remember(overlay.id) { mutableFloatStateOf(effModelX) }
    var rawPosY by remember(overlay.id) { mutableFloatStateOf(effModelY) }
    var rawRotationDeg by remember(overlay.id) { mutableFloatStateOf(effModelRotation) }
    var currentScale by remember(overlay.id) { mutableFloatStateOf(effModelScale) }
    var rotationDeg by remember(overlay.id) { mutableFloatStateOf(effModelRotation) }
    var textWidthPx by remember(overlay.id) { mutableFloatStateOf(0f) }
    var boxSizePx by remember(overlay.id) { mutableStateOf(IntSize.Zero) }
    var gesturing by remember(overlay.id) { mutableStateOf(false) }
    var editing by remember(overlay.id) { mutableStateOf(false) }
    var editHadFocus by remember(overlay.id) { mutableStateOf(false) }
    val editFocusRequester = remember(overlay.id) { FocusRequester() }
    var editValue by remember(overlay.id) { mutableStateOf(TextFieldValue(overlay.text)) }

    val density = LocalDensity.current
    val containerWidthPx = with(density) { containerWidth.toPx() }.coerceAtLeast(1f)
    val containerHeightPx = with(density) { containerHeight.toPx() }.coerceAtLeast(1f)

    // Follow the model (playhead scrub through keyframes, panel
    // sliders, undo) whenever the finger is not driving. During a
    // gesture local state leads and the model echoes it back, so
    // syncing then would only fight the finger.
    LaunchedEffect(effModelX, effModelY, effModelScale, effModelRotation, gesturing, editing) {
        if (!gesturing && !editing) {
            posX = effModelX
            posY = effModelY
            rawPosX = effModelX
            rawPosY = effModelY
            currentScale = effModelScale
            rotationDeg = effModelRotation
            rawRotationDeg = effModelRotation
        }
    }
    fun startEditing() {
        if (onTextChange == null) return
        editValue = TextFieldValue(overlay.text, selection = TextRange(0, overlay.text.length))
        editHadFocus = false
        editing = true
    }
    fun commitEditing() {
        if (!editing) return
        val newText = editValue.text
        // Commit BEFORE flipping editing off so deselect/recomposition
        // never drops typed words or restores the default placeholder.
        if (newText != overlay.text) {
            onTextChange?.invoke(newText)
        }
        editing = false
    }
    LaunchedEffect(isSelected) {
        if (!isSelected) commitEditing()
    }

    val latestOnTransform by rememberUpdatedState(onTransform)
    val latestOnSnapGuides by rememberUpdatedState(onSnapGuides)
    val latestContainerWidthPx by rememberUpdatedState(containerWidthPx)
    val latestContainerHeightPx by rememberUpdatedState(containerHeightPx)
    val snapThresholdPx = with(density) { 8.dp.toPx() }

    fun emitTransform(persist: Boolean) {
        latestOnTransform(posX, posY, currentScale, rotationDeg, persist)
    }
    fun beginGesture() {
        if (!gesturing) {
            gesturing = true
            onSelect()
        }
    }
    fun endGesture() {
        if (gesturing) {
            gesturing = false
            latestOnSnapGuides(false, false, false)
            emitTransform(persist = true)
        }
    }
    // Prince, 21 Dec 2026: "direct keyboard khule screen par likhna
    // start kare" — a freshly added text (still the default words)
    // opens the inline keyboard on the canvas immediately, no extra
    // tap and no panel first. Existing words keep tap-to-edit.
    var autoEditDone by remember(overlay.id) { mutableStateOf(false) }
    // Only an overlay that mounts already selected is freshly added;
    // an existing default-text overlay mounts unselected and keeps
    // tap-to-edit, so selecting it later never pops the keyboard.
    val mountedSelected = remember(overlay.id) { isSelected }
    LaunchedEffect(isSelected, overlay.id) {
        if (mountedSelected && isSelected && !autoEditDone &&
            (overlay.text.isBlank() || overlay.text in setOf("Text", "Your title", "Your Title"))
        ) {
            autoEditDone = true
            startEditing()
        }
    }
    
    // Shared animation math — identical to what export bakes.
    val anim = TextAnimEngine.compute(overlay, currentTimeMs)
    val captionFrame = CaptionStyleEngine.frameForOverlay(overlay, currentTimeMs, captionTrackOverlays)
    val captionStyle = CaptionStyles.find(overlay.captionStyleId)

    // Keyframe interpolation is folded into the local effective
    // transform above (posX/posY/currentScale/rotationDeg); only the
    // intro/outro/loop animation rides on top here, exactly like the
    // export sprite transform.
    // Editor affordance only (export uses the raw engine alpha):
    // selected/editing text never disappears under the user's
    // fingers, even at an intro/outro edge or outside its window.
    val displayAlpha = TextEditorVisibility.editorAlphaFloor(
        animAlpha = ((textKfEval?.opacity ?: (overlay.opacity * (kfAtPlayhead?.opacity ?: 1f))) * anim.alpha * captionFrame.alpha).coerceIn(0f, 1f),
        isSelected = isSelected,
        isEditing = editing
    )
    val transformScaleX = anim.scaleX
    val transformScaleY = anim.scaleY
    val scaleXAnim = anim.scaleX
    val scaleYAnim = anim.scaleY
    val offsetXPx = anim.transXFrac * containerWidthPx
    val offsetYPx = anim.transYFrac * containerHeightPx
    val rotationZAnim = rotationDeg + anim.rotZDeg
    val cameraDistAnim = 16f * density.density
    val visibleChars = listOfNotNull(anim.charsToShow, captionFrame.visibleChars).minOrNull()
    val rawDisplayText = visibleChars?.let { overlay.text.take(it.coerceIn(0, overlay.text.length)) }
        ?: overlay.text
    val displayText = com.apexstudio.app.data.text.TextPremiumMath.displayText(
        rawDisplayText, overlay.textCase
    )
    // Urdu/Arabic captions render right-to-left in preview exactly like export.
    val rtlTextDirection = if (com.apexstudio.app.data.text.CaptionRtl.isRtl(overlay)) {
        TextDirection.Rtl
    } else {
        TextDirection.Ltr
    }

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
    val alignShiftPx = with(density) { alignShiftDp.toPx() }

    // Bundled OFL fonts ship real bold/italic faces, so the typeface
    // already carries the weight — don't double up with synthetic
    // Compose styling. System families still use B/I styling.
    val isBundledFont = remember(effFontFamily) {
        TextFontRegistry.find(effFontFamily)?.regularAsset != null
    }
    val fontFam = rememberTextFontFamily(effFontFamily, effIsBold, effIsItalic, overlay.captionFontWeight)

    val textColor = Color(effColorArgb.toInt())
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

    // Export parity: TextSpriteRenderer sets textSize =
    // frameHeight * 0.07 * sizeScale. The old fixed 20sp preview made
    // on-screen text a different size from the baked MP4 and capped
    // pinch-resize at 80sp regardless of frame size.
    val baseFontPx = containerHeightPx * 0.07f *
        TextBoxTransformMath.clampScale(currentScale)
    val fontSizeSp = with(density) { baseFontPx.toSp().value }
    // Case transform offsets ko badal sakta hai; karaoke highlight
    // sirf asal case par (preview = export).
    val karaokeRange = if (overlay.textCase.uppercase(java.util.Locale.ROOT) != "NONE") null
        else if (captionStyle != null) captionFrame.highlightRange else TextOverlayKaraoke.validRange(overlay)

    fun baselineShiftFor(sizeSp: Float): Float = with(density) {
        if (captionFrame.verticalOffsetFraction == 0f) 0f
        else (-captionFrame.verticalOffsetFraction * containerHeightPx) / sizeSp.sp.toPx().coerceAtLeast(1f)
    }
    fun buildKaraokeText(sizeSp: Float, baselineShift: Float, outlineOnly: Boolean = false) = buildAnnotatedString {
        append(displayText)
        val curveOn = overlay.curveAmount != 0f
        if ((overlay.waveEnabled || curveOn) && overlay.bubbleShape == null && !displayText.contains('\n') && com.apexstudio.app.data.text.waveAppliesTo(displayText)) {
            val waveSettings = com.apexstudio.app.data.text.TextWaveSettings(
                amplitudePx = overlay.waveAmplitudePx,
                frequency = overlay.waveFrequency,
                phase = overlay.wavePhase,
                speed = overlay.waveSpeed
            )
            val fontPx = with(density) { sizeSp.sp.toPx() }.coerceAtLeast(1f)
            val waveScale = containerHeightPx / 1080f
            for (i in displayText.indices) {
                val wavePx = if (overlay.waveEnabled)
                    com.apexstudio.app.data.text.textWaveOffsetY(i, currentTimeMs, waveSettings) * waveScale
                else 0f
                val curvePx = com.apexstudio.app.data.text.TextPremiumMath.curveOffsetY(
                    i, displayText.length, overlay.curveAmount, fontPx
                )
                addStyle(
                    SpanStyle(baselineShift = BaselineShift(-(wavePx + curvePx) / fontPx)),
                    i, i + 1
                )
            }
        }
        val staggerP = anim.staggerProgress
        if (staggerP != null && staggerP < 1f && overlay.curveAmount == 0f && overlay.bubbleShape == null && !displayText.contains('\n')) {
            val ranges = if (overlay.staggerMode.uppercase() == "CHAR") {
                com.apexstudio.app.data.text.TextStaggerMath.charRanges(displayText)
            } else {
                com.apexstudio.app.data.text.TextStaggerMath.wordRanges(displayText)
            }
            val fontPx = with(density) { sizeSp.sp.toPx() }.coerceAtLeast(1f)
            ranges.forEachIndexed { idx, range ->
                val up = com.apexstudio.app.data.text.TextStaggerMath.unitProgress(
                    staggerP, idx, ranges.size, overlay.staggerAmount
                )
                addStyle(
                    SpanStyle(
                        color = Color(overlay.colorArgb.toInt()).copy(alpha = up),
                        baselineShift = BaselineShift(-(1f - up) * containerHeightPx * 0.03f / fontPx)
                    ),
                    range.first, range.last + 1
                )
            }
        }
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

    val textFontWeight = if (overlay.captionFontWeight != null) FontWeight.Normal
        else if (!isBundledFont && effIsBold) FontWeight.Bold else FontWeight.Normal
    val textFontStyle = if (!isBundledFont && effIsItalic) FontStyle.Italic else FontStyle.Normal
    val textLetterSpacing = overlay.letterSpacingEm.coerceIn(-0.2f, 1f).sp
    // Speech/thought bubble: same TextBubble primitives the export
    // sprite renderer draws, fed to the Compose canvas instead. Null =
    // plain text: no bubble and no box behind the words.
    val bubbleShape = com.apexstudio.app.data.text.TextBubble.Shape.fromId(overlay.bubbleShape)
    val bubblePadXPx = containerHeightPx * 0.028f
    val bubblePadYPx = containerHeightPx * 0.022f
    val bubblePadXDp = with(density) { bubblePadXPx.toDp() }
    val bubblePadYDp = with(density) { bubblePadYPx.toDp() }
    val lineHeightScale = overlay.lineHeightScale.coerceIn(0.7f, 2f)
    val lineHeightFactor = 1.12f * lineHeightScale
    // Text frame shared with the export renderer: plain text fits inside
    // the frame (96% width); a bubble uses its own 62% safe width.
    val maxTextWidthPx = containerWidthPx * if (bubbleShape != null) {
        com.apexstudio.app.data.text.TextBubble.MAX_BUBBLE_WIDTH_FRACTION
    } else {
        TextAutoFit.MAX_WIDTH_FRACTION
    }
    val maxTextHeightPx = containerHeightPx * TextAutoFit.MAX_HEIGHT_FRACTION
    val textMeasurer = rememberTextMeasurer()
    val measurementStyle = TextStyle(
        fontSize = fontSizeSp.sp,
        lineHeight = (fontSizeSp * lineHeightFactor).sp,
        fontWeight = textFontWeight,
        fontStyle = textFontStyle,
        fontFamily = fontFam,
        letterSpacing = textLetterSpacing,
        textDirection = rtlTextDirection
    )
    // Measure each word once at the base size; TextAutoFit scales widths
    // linearly with the font size (same rules as the export renderer).
    val measureWordAtBase: (String) -> Float = remember(textMeasurer, measurementStyle) {
        { s ->
            if (s.isEmpty()) 0f else textMeasurer.measure(
                text = AnnotatedString(s),
                style = measurementStyle,
                softWrap = false,
                maxLines = 1
            ).size.width.toFloat()
        }
    }
    val spaceWidthAtBase = remember(textMeasurer, measurementStyle, baseFontPx) {
        val measured = textMeasurer.measure(
            text = AnnotatedString(" "),
            style = measurementStyle,
            softWrap = false,
            maxLines = 1
        ).size.width.toFloat()
        if (measured > 0f) measured else (baseFontPx * 0.25f).coerceAtLeast(1f)
    }
    // Auto-fit (shared with export): words wrap ONLY at spaces / explicit
    // newlines; a single word wider than the frame shrinks the font instead
    // of breaking; the whole block shrinks to stay inside the frame. The
    // fitted font follows every typed character and every pinch resize.
    val fitResult = remember(
        displayText, fontSizeSp, measurementStyle, maxTextWidthPx,
        maxTextHeightPx, lineHeightFactor, spaceWidthAtBase
    ) {
        TextAutoFit.fit(
            text = displayText,
            baseFontPx = baseFontPx,
            maxWidthPx = maxTextWidthPx,
            maxHeightPx = maxTextHeightPx,
            lineHeightFactor = lineHeightFactor,
            spaceWidth = spaceWidthAtBase,
            measure = measureWordAtBase
        )
    }
    val fittedFontSizeSp = with(density) { fitResult.fontPx.toSp().value }
    val fittedMaxLines = fitResult.lines.size.coerceAtLeast(1)
    // Text content is capped to the text frame: the fitted font already
    // keeps every word inside maxTextWidthPx, so Compose wraps only at
    // spaces and never splits a word.
    val maxTextWidthDp = with(density) { maxTextWidthPx.toDp() }
    val bounceBaselineShift = baselineShiftFor(fittedFontSizeSp)
    val karaokeText = remember(displayText, karaokeRange, overlay.highlightColorArgb, overlay.text,
        captionStyle?.id, captionStyle?.wordAnimation, captionFrame.scale, bounceBaselineShift, fittedFontSizeSp,
        overlay.waveEnabled, if (overlay.waveEnabled || (anim.staggerProgress != null && anim.staggerProgress < 1f)) currentTimeMs else 0L, overlay.staggerMode, overlay.staggerAmount,
        overlay.waveAmplitudePx, overlay.waveFrequency, overlay.wavePhase, overlay.waveSpeed, overlay.curveAmount) {
        buildKaraokeText(fittedFontSizeSp, bounceBaselineShift)
    }
    val strokeKaraokeText = remember(displayText, karaokeRange, overlay.strokeColorArgb, overlay.text,
        captionStyle?.id, captionStyle?.wordAnimation, captionFrame.scale, bounceBaselineShift, fittedFontSizeSp,
        overlay.waveEnabled, if (overlay.waveEnabled || (anim.staggerProgress != null && anim.staggerProgress < 1f)) currentTimeMs else 0L, overlay.staggerMode, overlay.staggerAmount,
        overlay.waveAmplitudePx, overlay.waveFrequency, overlay.wavePhase, overlay.waveSpeed, overlay.curveAmount) {
        buildKaraokeText(fittedFontSizeSp, bounceBaselineShift, outlineOnly = true)
    }
    val outlineStyle = overlay.strokeColorArgb?.let {
        textOverlayOutlineStyle(it, containerHeightPx, overlay.strokeWidthScale)
            .copy(letterSpacing = textLetterSpacing)
    }
    val editorBlurFrac = TextEditorVisibility.editorBlurFrac(anim.blurFrac, isSelected, editing)
    val blurDp = with(density) { (editorBlurFrac * containerHeightPx).toDp() }

    // Mask (Text Reveal template): evaluated at the playhead, applied
    // to the whole text Box (pill + glyphs) in frame space. The inner
    // Box's layout origin = anchor + anim offset + align shift, minus
    // half its measured size (outer box minus the 16dp handle ring).
    val mask = overlay.effectiveMaskAt(currentTimeMs)
    val ringPx = with(density) { 16.dp.toPx() }
    val innerLeftPx = containerWidthPx * posX + offsetXPx + alignShiftPx -
        (boxSizePx.width / 2f - ringPx)
    val innerTopPx = containerHeightPx * posY + offsetYPx -
        (boxSizePx.height / 2f - ringPx)
    val latestRotationZ by rememberUpdatedState(rotationZAnim)

    // Outside its time window an unselected title is not on the
    // video at all (previously NONE/PULSE titles showed at every
    // playhead position). Selected/editing stays as a ghost so it
    // can always be grabbed and fixed. All hooks above already ran,
    // so this return cannot change hook order.
    if (!TextEditorVisibility.shouldRenderInEditor(overlay, currentTimeMs, isSelected, editing)) {
        return
    }

    Box(
        modifier = modifier
            // Centre-anchor by MEASURED size: the box centre sits
            // exactly on (posX, posY) whatever the words/font/scale.
            // (The old fixed -48dp/-24dp offset made the anchor drift
            // with text length — the box never sat where the model
            // said, which is why dragging felt illogical.)
            .layout { measurable, _ ->
                val placeable = measurable.measure(Constraints())
                layout(placeable.width, placeable.height) {
                    val anchorX = containerWidthPx * posX + offsetXPx + alignShiftPx
                    val anchorY = containerHeightPx * posY + offsetYPx
                    placeable.place(
                        (anchorX - placeable.width / 2f).roundToInt(),
                        (anchorY - placeable.height / 2f).roundToInt()
                    )
                }
            }
            .onSizeChanged { boxSizePx = it }
            // Selection box, handles and words rotate/scale together,
            // like CapCut. Alpha/3D stay on the inner box so handles
            // never fade out mid-animation.
            .graphicsLayer {
                rotationZ = rotationZAnim
                scaleX = transformScaleX
                scaleY = transformScaleY
                cameraDistance = cameraDistAnim
            }
            .then(
                if (editing) Modifier else Modifier.pointerInput(overlay.id, isSelected) {
                    // No onDoubleTap: registering one delays every
                    // single tap by the double-tap timeout, which made
                    // selection feel laggy. CapCut flow (Prince,
                    // 20 Dec 2026): ONE tap on the words selects the
                    // box AND opens the keyboard inline — the big
                    // Text panel no longer pops up first. Dragging
                    // still just moves the box (beginGesture selects
                    // without editing).
                    detectTapGestures(onTap = {
                        onSelect()
                        startEditing()
                    })
                }
            )
            .then(
                if (editing) Modifier.pointerInput(overlay.id) {
                    // CapCut two-finger pinch while the inline keyboard is
                    // up: scale and rotate together, smoothly. Runs in the
                    // Initial pass so the text field never steals the two
                    // fingers; one-finger touches pass through to the field.
                    awaitEachGesture {
                        var pinchActive = false
                        var startSpan = 1f
                        var startAngleDeg = 0f
                        var startScale = 1f
                        var startRotationDeg = 0f
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val pressed = event.changes.filter { it.pressed }
                            if (pressed.size < 2) {
                                if (pinchActive || pressed.isEmpty()) break
                                continue
                            }
                            val p0 = pressed[0].position
                            val p1 = pressed[1].position
                            val span = (p1 - p0).getDistance().coerceAtLeast(1f)
                            val angle = Math.toDegrees(
                                atan2((p1.y - p0.y).toDouble(), (p1.x - p0.x).toDouble())
                            ).toFloat()
                            if (!pinchActive) {
                                pinchActive = true
                                startSpan = span
                                startAngleDeg = angle
                                startScale = currentScale
                                startRotationDeg = rotationDeg
                                rawRotationDeg = rotationDeg
                                beginGesture()
                            } else {
                                currentScale = TextBoxTransformMath.clampScale(
                                    startScale * (span / startSpan)
                                )
                                rawRotationDeg = startRotationDeg +
                                    TextBoxTransformMath.normalizeDeg(angle - startAngleDeg)
                                rotationDeg = TextBoxTransformMath.normalizeDeg(rawRotationDeg)
                                emitTransform(persist = false)
                            }
                            pressed.forEach { it.consume() }
                        }
                        if (pinchActive) {
                            rotationDeg = TextBoxTransformMath.snapRotationDeg(rawRotationDeg)
                            rawRotationDeg = rotationDeg
                            currentScale = TextBoxTransformMath.clampScale(currentScale)
                            endGesture()
                        }
                    }
                } else Modifier
            )
            .then(
                // Keep drag-move installed while the inline editor is
                // open: a selected text used to drop this detector as
                // soon as tap-to-edit flipped `editing` on, so the box
                // could not be dragged at all. The 16dp handle ring
                // around the words sits outside the text field, so
                // one-finger drags there move the box; two-finger pinch
                // still runs in the Initial pass above.
                Modifier.pointerInput(overlay.id) {
                    // One detector for drag-move + pinch-resize +
                    // pinch-rotate. Re-armed in a loop so each
                    // completed gesture persists exactly once.
                    while (true) {
                        var gestureActive = false
                        try {
                            detectTransformGestures { _, pan, zoom, rotation ->
                                if (pan == Offset.Zero && zoom == 1f && rotation == 0f) {
                                    return@detectTransformGestures
                                }
                                gestureActive = true
                                beginGesture()
                                val cw = latestContainerWidthPx
                                val ch = latestContainerHeightPx
                                if (pan != Offset.Zero) {
                                    // Pan arrives in box-local (rotated)
                                    // axes; rotate it back to canvas axes
                                    // so the box follows the finger.
                                    val (dxPx, dyPx) = TextBoxTransformMath.rotateVector(
                                        pan.x, pan.y, latestRotationZ
                                    )
                                    val (accX, accY) = TextEditorVisibility.accumulateRawAnchor(
                                        rawPosX, rawPosY, dxPx / cw, dyPx / ch
                                    )
                                    rawPosX = accX
                                    rawPosY = accY
                                    val snapped = TextBoxTransformMath.snapAnchor(
                                        x = rawPosX,
                                        y = rawPosY,
                                        thresholdX = snapThresholdPx / cw,
                                        thresholdY = snapThresholdPx / ch
                                    )
                                    posX = snapped.x
                                    posY = snapped.y
                                    latestOnSnapGuides(true, snapped.snappedX, snapped.snappedY)
                                }
                                if (zoom != 1f) {
                                    currentScale = TextBoxTransformMath.clampScale(
                                        currentScale * zoom
                                    )
                                }
                                if (rotation != 0f) {
                                    // Same escape rule as the anchor:
                                    // accumulate raw, snap for display.
                                    rawRotationDeg += rotation
                                    rotationDeg = TextBoxTransformMath.snapRotationDeg(
                                        rawRotationDeg
                                    )
                                }
                                emitTransform(persist = false)
                            }
                        } finally {
                            if (gestureActive) endGesture()
                        }
                    }
                }
            )
    ) {
        // Main Text Box with Border and Background. The 16dp padding
        // is the handle ring: selection border + handles (siblings
        // below) live in it, centred on the border corners.
        Box(
            modifier = Modifier
                .padding(16.dp)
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
                    cameraDistance = cameraDistAnim
                    shadowElevation = if (anim.rotXDeg != 0f || anim.rotYDeg != 0f) 8f else 0f
                }
                .then(
                    if (editorBlurFrac > 0f && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        Modifier.blur(blurDp)
                    } else Modifier
                )
                .then(
                    if (bubbleShape != null) Modifier.drawBehind {
                        val primitives = com.apexstudio.app.data.text.TextBubble.primitives(
                            shape = bubbleShape,
                            tail = com.apexstudio.app.data.text.TextBubble.Tail.fromId(overlay.bubbleTail),
                            left = bubblePadXPx,
                            top = bubblePadYPx,
                            right = size.width - bubblePadXPx,
                            bottom = size.height - bubblePadYPx,
                            padX = bubblePadXPx,
                            padY = bubblePadYPx
                        )
                        drawTextBubblePrimitives(
                            primitives = primitives,
                            fill = Color((overlay.bubbleColorArgb ?: 0xFFFFFFFFL).toInt()),
                            outline = Color((overlay.bubbleOutlineArgb ?: 0xFF14181FL).toInt()),
                            outlineWidthPx = (containerHeightPx * 0.004f).coerceAtLeast(2f)
                        )
                    } else Modifier
                )
                // Background ONLY on an explicit user choice: a bubble
                // (bubbleShape) or a chosen pill colour (bgArgb). Default
                // plain text has no box, no clip and no padding at all.
                .then(
                    if (bubbleShape == null && overlay.bgArgb != null) Modifier
                        .clip(RoundedCornerShape(8.dp * overlay.bgCornerRadiusScale.coerceIn(0f, 3f)))
                        .background(
                            Color(overlay.bgArgb.toInt()).copy(
                                alpha = Color(overlay.bgArgb.toInt()).alpha *
                                    overlay.bgOpacity.coerceIn(0f, 1f)
                            )
                        )
                    else Modifier
                )
                .padding(
                    horizontal = when {
                        bubbleShape != null -> bubblePadXDp
                        overlay.bgArgb != null -> 12.dp * overlay.bgPaddingScale.coerceIn(0f, 3f)
                        else -> 0.dp
                    },
                    vertical = when {
                        bubbleShape != null -> bubblePadYDp
                        overlay.bgArgb != null -> 6.dp * overlay.bgPaddingScale.coerceIn(0f, 3f)
                        else -> 0.dp
                    }
                )
                // Cap the text to its frame so wrapping happens only at
                // spaces (the fitted font keeps every word inside it).
                .widthIn(max = maxTextWidthDp)
        ) {
            if (editing) {
                // Inline word editing on the canvas itself (CapCut):
                // same font/size/colour/alignment as the rendered
                // text, keyboard up, Done or tap-away commits.
                val keyboardController = LocalSoftwareKeyboardController.current
                LaunchedEffect(Unit) {
                    editFocusRequester.requestFocus()
                    // Focus alone does not always raise the IME on
                    // the first tap (selection + editing flip in the
                    // same frame); ask for the keyboard explicitly.
                    keyboardController?.show()
                }
                // Auto-fit the live edit text the same way as the rendered
                // text: while typing, the font shrinks to keep the words
                // inside the frame and never breaks a word.
                val editFit = remember(
                    editValue.text, fontSizeSp, measurementStyle, maxTextWidthPx,
                    maxTextHeightPx, lineHeightFactor, spaceWidthAtBase
                ) {
                    TextAutoFit.fit(
                        text = editValue.text,
                        baseFontPx = baseFontPx,
                        maxWidthPx = maxTextWidthPx,
                        maxHeightPx = maxTextHeightPx,
                        lineHeightFactor = lineHeightFactor,
                        spaceWidth = spaceWidthAtBase,
                        measure = measureWordAtBase
                    )
                }
                val editFontSizeSp = with(density) { editFit.fontPx.toSp().value }
                val editMaxLines = editFit.lines.size.coerceAtLeast(1)
                BasicTextField(
                    value = editValue,
                    onValueChange = { newValue ->
                        editValue = newValue
                        // Live-sync typed words to the model so text is
                        // never lost on OK/deselect/focus-loss/recomposition.
                        val t = newValue.text.trim()
                        if (t.isNotEmpty() && t != overlay.text) onTextChange?.invoke(t)
                    },
                    textStyle = TextStyle(
                        color = textColor,
                        fontSize = editFontSizeSp.sp,
                        lineHeight = (editFontSizeSp * lineHeightFactor).sp,
                        fontWeight = textFontWeight,
                        fontStyle = textFontStyle,
                        fontFamily = fontFam,
                        letterSpacing = textLetterSpacing,
                        textDirection = rtlTextDirection,
                        textAlign = when {
                            bubbleShape != null ->
                                androidx.compose.ui.text.style.TextAlign.Center
                            overlay.textAlign.equals("LEFT", ignoreCase = true) ->
                                androidx.compose.ui.text.style.TextAlign.Left
                            overlay.textAlign.equals("RIGHT", ignoreCase = true) ->
                                androidx.compose.ui.text.style.TextAlign.Right
                            else -> androidx.compose.ui.text.style.TextAlign.Center
                        }
                    ),
                    cursorBrush = SolidColor(ApexPalette.NeonCyan),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { commitEditing() }),
                    maxLines = editMaxLines,
                    modifier = Modifier
                        .widthIn(min = minOf(90.dp, maxTextWidthDp), max = maxTextWidthDp)
                        .focusRequester(editFocusRequester)
                        .testTag("inline-text-field")
                        .onFocusChanged { state ->
                            if (state.isFocused) editHadFocus = true
                            else if (editHadFocus) commitEditing()
                        }
                )
            } else {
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
                    softWrap = true,
                    maxLines = fittedMaxLines,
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
                    softWrap = true,
                    maxLines = fittedMaxLines,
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
                    lineHeight = (fittedFontSizeSp * lineHeightFactor).sp,
                    letterSpacing = textLetterSpacing,
                    textDirection = rtlTextDirection,
                    // Bubble words centre inside the shape; plain text
                    // keeps the overlay's own alignment (same mapping
                    // the export sprite renderer uses).
                    textAlign = when {
                        bubbleShape != null ->
                            androidx.compose.ui.text.style.TextAlign.Center
                        // Absolute Left/Right, not Start/End: the
                        // export renderer uses Paint.Align.LEFT/RIGHT,
                        // so RTL locales must not flip preview vs export.
                        overlay.textAlign.equals("LEFT", ignoreCase = true) ->
                            androidx.compose.ui.text.style.TextAlign.Left
                        overlay.textAlign.equals("RIGHT", ignoreCase = true) ->
                            androidx.compose.ui.text.style.TextAlign.Right
                        else -> androidx.compose.ui.text.style.TextAlign.Center
                    }
                ),
                softWrap = true,
                maxLines = fittedMaxLines,
                overflow = TextOverflow.Clip,
                onTextLayout = { textWidthPx = it.size.width.toFloat() }
            )
            }
        }

        if (isSelected) {
            // Dashed selection border hugging the pill/bubble (inset
            // by the 16dp handle ring), rotating with the box.
            val selectionColor = ApexPalette.NeonCyan
            Canvas(modifier = Modifier.fillMaxSize()) {
                val inset = ringPx
                drawRect(
                    color = selectionColor,
                    topLeft = Offset(inset, inset),
                    size = Size(
                        (size.width - inset * 2).coerceAtLeast(0f),
                        (size.height - inset * 2).coerceAtLeast(0f)
                    ),
                    style = DrawStroke(
                        width = ringPx / 16f * 1.5f,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))
                    )
                )
            }
            run {
                // Sleek CapCut-style 20dp corner handles with 1dp white border,
                // placed OUTSIDE the dashed selection border inside transparent
                // 48dp touch targets so short words stay 100% readable.
                if (!editing && onDelete != null) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .offset(x = (-18).dp, y = (-18).dp)
                            .size(48.dp)
                            .clickable { onDelete() },
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(20.dp)
                                .clip(CircleShape)
                                .background(Color(0xFFE53935))
                                .border(1.dp, Color.White, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Default.Close,
                                contentDescription = "Delete text",
                                tint = Color.White,
                                modifier = Modifier.size(12.dp)
                            )
                        }
                    }
                }
                if (!editing && onTextChange != null) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .offset(x = 18.dp, y = (-18).dp)
                            .size(48.dp)
                            .clickable { startEditing() },
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(20.dp)
                                .clip(CircleShape)
                                .background(ApexPalette.NeonCyan)
                                .border(1.dp, Color.White, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Default.Edit,
                                contentDescription = "Edit text",
                                tint = Color.Black,
                                modifier = Modifier.size(12.dp)
                            )
                        }
                    }
                }
                // Rotate + resize handles stay live while the
                // keyboard is up, so size/angle can be set with the
                // fingers in the same session as typing (Prince:
                // "likho, jahan chahe set karo, size ungliyon se,
                // 360 rotate — anything").
                // Rotate handle floats cleanly ABOVE the top border (no overlap on letters).
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .offset(y = (-28).dp)
                        .size(48.dp)
                        .pointerInput(overlay.id) {
                            var startRotation = 0f
                            var accX = 0f
                            var accY = 0f
                            var halfHeightPx = 1f
                            detectDragGestures(
                                onDragStart = {
                                    startRotation = rotationDeg
                                    accX = 0f
                                    accY = 0f
                                    halfHeightPx = (boxSizePx.height / 2f + 4.dp.toPx())
                                        .coerceAtLeast(1f)
                                    beginGesture()
                                },
                                onDrag = { change, dragAmount ->
                                    change.consume()
                                    accX += dragAmount.x
                                    accY += dragAmount.y
                                    rotationDeg = TextBoxTransformMath.rotateHandleDeg(
                                        startRotation, accX, accY, halfHeightPx
                                    )
                                    emitTransform(persist = false)
                                },
                                onDragEnd = { endGesture() },
                                onDragCancel = { endGesture() }
                            )
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(20.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF0B1420))
                            .border(1.dp, Color.White, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Default.Refresh,
                            contentDescription = "Rotate text",
                            tint = Color.White,
                            modifier = Modifier.size(12.dp)
                        )
                    }
                }
                // Resize handle outside bottom-end corner.
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .offset(x = 18.dp, y = 18.dp)
                        .size(48.dp)
                        .pointerInput(overlay.id) {
                            var startScale = 1f
                            var accX = 0f
                            var accY = 0f
                            var startDiagonalPx = 1f
                            detectDragGestures(
                                onDragStart = {
                                    startScale = currentScale
                                    accX = 0f
                                    accY = 0f
                                    startDiagonalPx = TextBoxTransformMath.diagonalPx(
                                        (boxSizePx.width - ringPx * 2).coerceAtLeast(1f),
                                        (boxSizePx.height - ringPx * 2).coerceAtLeast(1f)
                                    )
                                    beginGesture()
                                },
                                onDrag = { change, dragAmount ->
                                    change.consume()
                                    accX += dragAmount.x
                                    accY += dragAmount.y
                                    currentScale = TextBoxTransformMath.cornerResizeScale(
                                        startScale, accX, accY, startDiagonalPx
                                    )
                                    emitTransform(persist = false)
                                },
                                onDragEnd = { endGesture() },
                                onDragCancel = { endGesture() }
                            )
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(20.dp)
                            .clip(CircleShape)
                            .background(ApexPalette.NeonCyan)
                            .border(1.dp, Color.White, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Default.OpenInFull,
                            contentDescription = "Resize text",
                            tint = Color.Black,
                            modifier = Modifier.size(12.dp)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Shared Compose rendering of [com.apexstudio.app.data.text.TextBubble]
 * primitives — used by the live preview above and by the Bubbles tab
 * template tiles, so geometry changes land in one place. (The export
 * sprite renderer has its own adapter only because it draws to an
 * android.graphics.Canvas instead of a Compose DrawScope; both feed
 * on the same primitive list.)
 */
internal fun androidx.compose.ui.graphics.drawscope.DrawScope.drawTextBubblePrimitives(
    primitives: List<com.apexstudio.app.data.text.TextBubble.Primitive>,
    fill: Color,
    outline: Color,
    outlineWidthPx: Float
) {
    // Fill pass, then outline pass (no internal seams on unions).
    for (pass in 0..1) {
        for (primitive in primitives) {
            val color = if (pass == 0) fill else outline
            val style = if (pass == 0) {
                androidx.compose.ui.graphics.drawscope.Fill
            } else {
                DrawStroke(width = outlineWidthPx)
            }
            when (primitive) {
                is com.apexstudio.app.data.text.TextBubble.Primitive.RoundRect ->
                    drawRoundRect(
                        color = color,
                        topLeft = Offset(primitive.left, primitive.top),
                        size = Size(
                            primitive.right - primitive.left,
                            primitive.bottom - primitive.top
                        ),
                        cornerRadius = CornerRadius(primitive.radius),
                        style = style
                    )
                is com.apexstudio.app.data.text.TextBubble.Primitive.Ellipse ->
                    drawOval(
                        color = color,
                        topLeft = Offset(primitive.left, primitive.top),
                        size = Size(
                            primitive.right - primitive.left,
                            primitive.bottom - primitive.top
                        ),
                        style = style
                    )
                is com.apexstudio.app.data.text.TextBubble.Primitive.Circle ->
                    drawCircle(
                        color = color,
                        radius = primitive.radius,
                        center = Offset(primitive.cx, primitive.cy),
                        style = style
                    )
                is com.apexstudio.app.data.text.TextBubble.Primitive.Polygon -> {
                    val path = Path()
                    primitive.points.forEachIndexed { index, (x, y) ->
                        if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    }
                    path.close()
                    drawPath(path, color, style = style)
                }
            }
        }
    }
}
