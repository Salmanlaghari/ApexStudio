package com.apexstudio.app.ui.screens.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import com.airbnb.lottie.compose.LottieAnimation
import com.airbnb.lottie.compose.LottieConstants
import com.airbnb.lottie.compose.rememberLottieComposition
import com.apexstudio.app.data.stickers.LottieFrameCache
import com.apexstudio.app.data.stickers.StickerAssetResolver
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apexstudio.app.data.stickers.StickerImageCache
import com.apexstudio.app.data.stickers.StickerSpriteRenderer
import com.apexstudio.app.domain.model.STICKER_CROP_MIN_FRACTION
import com.apexstudio.app.domain.model.StickerOverlay
import com.apexstudio.app.ui.theme.EditorPalette as ApexPalette
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * Interactive sticker canvas: renders every active [StickerOverlay] over
 * the video preview and provides CapCut/PicsArt-style canvas editing —
 * tap to select, drag to move, pinch to resize / rotate, corner handle
 * to resize, delete handle, and rect crop UI (opened from the
 * contextual sticker toolbar; no floating bar over the sticker).
 * Delete stays reachable two ways: the red handle on the selected
 * sticker and Delete in the contextual sticker toolbar.
 *
 * Geometry matches [StickerSpriteRenderer] (and therefore the export GL
 * sprite): the sticker is a square of side
 * `BASE_STICKER_FRACTION × canvas height × sizeScale`, centred at the
 * normalised (x, y). What you drag on screen is what bakes into the MP4.
 */
@Composable
fun StickerCanvas(
    stickers: List<StickerOverlay>,
    selectedStickerId: String?,
    currentTimeMs: Long,
    onSelectSticker: (String?) -> Unit,
    onMoveSticker: (id: String, dx: Float, dy: Float, persist: Boolean) -> Unit,
    onScaleSticker: (id: String, scale: Float, persist: Boolean) -> Unit,
    onRotateSticker: (id: String, deltaDeg: Float, persist: Boolean) -> Unit,
    onStickerGestureEnd: (id: String) -> Unit,
    onRemoveSticker: (String) -> Unit,
    onCropSticker: (id: String, left: Float, top: Float, right: Float, bottom: Float) -> Unit,
    onCutoutSticker: (id: String, shape: String) -> Unit,
    modifier: Modifier = Modifier,
    currentTimeMsByStickerId: Map<String, Long> = emptyMap(),
    // Crop editor is opened from the contextual sticker toolbar
    // (Crop item), not from a floating bar over the sticker: the
    // 216dp bar wrapped into a tall dark block on portrait previews
    // and covered the sticker (Prince, 16 Dec).
    cropTargetId: String? = null,
    onCropTargetChange: (String?) -> Unit = {}
) {
    val context = LocalContext.current
    val imageCache = remember { StickerImageCache(context) }

    BoxWithConstraints(modifier = modifier) {
        val density = LocalDensity.current
        val canvasWpx = with(density) { maxWidth.toPx() }
        val canvasHpx = with(density) { maxHeight.toPx() }

        val activeStickers = remember(stickers, currentTimeMs, currentTimeMsByStickerId) {
            stickers.filter { it.isActiveAt(currentTimeMsByStickerId[it.id] ?: currentTimeMs) }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                // No full-viewport pointerInput: this canvas is a sibling
                // above PiP/video. Even an unconsumed miss would prevent
                // Compose from hit-testing the lower sibling.
        ) {
            for (sticker in activeStickers) {
                key(sticker.id) {
                    StickerItem(
                        sticker = sticker,
                        isSelected = sticker.id == selectedStickerId,
                        currentTimeMs = currentTimeMsByStickerId[sticker.id] ?: currentTimeMs,
                        canvasWpx = canvasWpx,
                        canvasHpx = canvasHpx,
                        imageCache = imageCache,
                        onSelectSticker = onSelectSticker,
                        onMoveSticker = onMoveSticker,
                        onScaleSticker = onScaleSticker,
                        onRotateSticker = onRotateSticker,
                        onStickerGestureEnd = onStickerGestureEnd,
                        onRemoveSticker = onRemoveSticker
                    )
                }
            }
        }

        // Rect crop editor overlay.
        val cropTarget = activeStickers.firstOrNull { it.id == cropTargetId }
        if (cropTarget != null) {
            StickerCropEditor(
                sticker = cropTarget,
                imageCache = imageCache,
                onApply = { l, t, r, b ->
                    onCropSticker(cropTarget.id, l, t, r, b)
                    onCropTargetChange(null)
                },
                onCancel = { onCropTargetChange(null) }
            )
        }
    }

    DisposableEffect(Unit) {
        onDispose { imageCache.evictAll() }
    }
}

/** Bounding-square hit test in canvas px (slightly generous for fingers). */
private fun stickerHitTest(
    sticker: StickerOverlay,
    pos: Offset,
    canvasWpx: Float,
    canvasHpx: Float,
    timeMs: Long = 0L
): Boolean {
    // Hit-test the keyframe-interpolated position, so a moving
    // sticker is tappable where it is drawn, not where its base is.
    val kf = sticker.effectiveTransformAt(timeMs)
    val effX = (sticker.x + kf.translateX).coerceIn(0f, 1f)
    val effY = (sticker.y + kf.translateY).coerceIn(0f, 1f)
    val effScale = (sticker.sizeScale * kf.scale).coerceIn(0.05f, 8f)
    val side = StickerSpriteRenderer.sidePx(canvasWpx, canvasHpx, effScale)
    val (cx, cy) = StickerSpriteRenderer.clampedCentrePx(effX, effY, canvasWpx, canvasHpx, side)
    val half = side / 2f + 12f
    return kotlin.math.abs(pos.x - cx) <= half && kotlin.math.abs(pos.y - cy) <= half
}

@Composable
private fun StickerItem(
    sticker: StickerOverlay,
    isSelected: Boolean,
    currentTimeMs: Long,
    canvasWpx: Float,
    canvasHpx: Float,
    imageCache: StickerImageCache,
    onSelectSticker: (String?) -> Unit,
    onMoveSticker: (id: String, dx: Float, dy: Float, persist: Boolean) -> Unit,
    onScaleSticker: (id: String, scale: Float, persist: Boolean) -> Unit,
    onRotateSticker: (id: String, deltaDeg: Float, persist: Boolean) -> Unit,
    onStickerGestureEnd: (id: String) -> Unit,
    onRemoveSticker: (String) -> Unit
) {
    val density = LocalDensity.current
    val context = LocalContext.current
    val latest by rememberUpdatedState(sticker)

    // Keyframe-interpolated transform at the playhead: the sticker's
    // base x/y/scale/rotation/opacity PLUS the keyframe offsets —
    // the same composition the export path uses. Without keyframes
    // this is the identity, so static stickers render unchanged.
    // Drags still move the BASE position (like keyframed text); the
    // keyframe offsets ride on top.
    val kfTransform = sticker.effectiveTransformAt(currentTimeMs)
    val effX = (sticker.x + kfTransform.translateX).coerceIn(0f, 1f)
    val effY = (sticker.y + kfTransform.translateY).coerceIn(0f, 1f)
    val effScale = (sticker.sizeScale * kfTransform.scale).coerceIn(0.05f, 8f)
    val effRotation = sticker.rotationDeg + kfTransform.rotationDeg
    val effOpacity = (sticker.opacity * kfTransform.opacity).coerceIn(0f, 1f)

    val imageBitmap = produceState<ImageBitmap?>(
        initialValue = null,
        sticker.id, sticker.assetPath
    ) {
        value = withContext(Dispatchers.IO) {
            val path = sticker.assetPath
            if (path.isNullOrBlank()) null
            else imageCache.get(path)?.asImageBitmap()
        }
    }.value

    val sidePx = StickerSpriteRenderer.sidePx(canvasWpx, canvasHpx, effScale)
    val sideDp: Dp = with(density) { sidePx.toDp() }
    val (cxPx, cyPx) = StickerSpriteRenderer.clampedCentrePx(
        effX, effY, canvasWpx, canvasHpx, sidePx
    )
    var itemCoordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }

    Box(
        modifier = Modifier
            .size(sideDp)
            .offset {
                IntOffset(
                    (cxPx - sidePx / 2f).roundToInt(),
                    (cyPx - sidePx / 2f).roundToInt()
                )
            }
            .graphicsLayer {
                rotationZ = effRotation
                alpha = effOpacity
            }
            .testTag("sticker-item-${sticker.id}")
            .onGloballyPositioned { itemCoordinates = it }
            .pointerInput(sticker.id, canvasWpx, canvasHpx) {
                // Absolute window-coordinate tracking. The old
                // detectTransformGestures pan is reported in the
                // item's LOCAL coordinates: as the sticker moved
                // under the finger its local origin moved too, so
                // each pan delta shrank/jumped and the sticker
                // never stayed under the finger (Prince, 16 Dec:
                // "Stickers Sahi Jaga moving Nahin karta"). Track
                // the pointer in window space against the centre
                // captured at finger-down instead: 1:1, no lag,
                // no offset, clamped inside the video frame.
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val coords = itemCoordinates ?: return@awaitEachGesture
                    if (!coords.isAttached) return@awaitEachGesture
                    val start = latest
                    val startKf = start.effectiveTransformAt(currentTimeMs)
                    val startEffX = (start.x + startKf.translateX).coerceIn(0f, 1f)
                    val startEffY = (start.y + startKf.translateY).coerceIn(0f, 1f)
                    val startSide = StickerSpriteRenderer.sidePx(
                        canvasWpx, canvasHpx,
                        (start.sizeScale * startKf.scale).coerceIn(0.05f, 8f)
                    )
                    val startPointer = coords.localToWindow(down.position)
                    var lastPointer = startPointer
                    var moved = false
                    var gestureActive = false
                    var pinchStartDist = 0f
                    var pinchStartScale = start.sizeScale
                    var pinchStartAngle = 0f
                    var pinchStartRotation = start.rotationDeg
                    try {
                        do {
                            val event = awaitPointerEvent()
                            val pressed = event.changes.filter { it.pressed }
                            if (pressed.isEmpty()) break
                            pressed.forEach { it.consume() }
                            val c = itemCoordinates
                            if (c == null || !c.isAttached) break
                            if (pressed.size >= 2) {
                                val p0 = c.localToWindow(pressed[0].position)
                                val p1 = c.localToWindow(pressed[1].position)
                                val dist = hypot(p1.x - p0.x, p1.y - p0.y)
                                val angle = Math.toDegrees(
                                    atan2((p1.y - p0.y).toDouble(), (p1.x - p0.x).toDouble())
                                ).toFloat()
                                if (pinchStartDist <= 0f) {
                                    pinchStartDist = dist.coerceAtLeast(1f)
                                    pinchStartScale = latest.sizeScale
                                    pinchStartAngle = angle
                                    pinchStartRotation = latest.rotationDeg
                                } else {
                                    gestureActive = true
                                    moved = true
                                    onScaleSticker(
                                        start.id,
                                        (pinchStartScale * dist / pinchStartDist)
                                            .coerceIn(0.1f, 8f),
                                        false
                                    )
                                    var dAngle = angle - pinchStartAngle
                                    if (dAngle > 180f) dAngle -= 360f
                                    if (dAngle < -180f) dAngle += 360f
                                    val targetRot = pinchStartRotation + dAngle
                                    val rotDelta = targetRot - latest.rotationDeg
                                    if (rotDelta != 0f) {
                                        onRotateSticker(start.id, rotDelta, false)
                                    }
                                }
                            } else {
                                pinchStartDist = 0f
                                val pointer = c.localToWindow(pressed[0].position)
                                lastPointer = pointer
                                val dxPx = pointer.x - startPointer.x
                                val dyPx = pointer.y - startPointer.y
                                if (hypot(dxPx, dyPx) > 6f) moved = true
                                if (moved) {
                                    gestureActive = true
                                    // Target centre (frame fractions),
                                    // clamped so the whole box stays
                                    // inside the video frame.
                                    val halfX = (startSide / 2f / canvasWpx).coerceAtMost(0.5f)
                                    val halfY = (startSide / 2f / canvasHpx).coerceAtMost(0.5f)
                                    val targetEffX = (startEffX + dxPx / canvasWpx)
                                        .coerceIn(halfX, 1f - halfX)
                                    val targetEffY = (startEffY + dyPx / canvasHpx)
                                        .coerceIn(halfY, 1f - halfY)
                                    // Move the BASE position; keyframe
                                    // offsets ride on top (export parity).
                                    val targetBaseX = targetEffX - startKf.translateX
                                    val targetBaseY = targetEffY - startKf.translateY
                                    val cur = latest
                                    val mdx = targetBaseX - cur.x
                                    val mdy = targetBaseY - cur.y
                                    if (mdx != 0f || mdy != 0f) {
                                        onMoveSticker(start.id, mdx, mdy, false)
                                    }
                                }
                            }
                        } while (true)
                    } finally {
                        if (gestureActive) onStickerGestureEnd(start.id)
                    }
                    if (!moved && hypot(
                            lastPointer.x - startPointer.x,
                            lastPointer.y - startPointer.y
                        ) <= 6f
                    ) {
                        onSelectSticker(if (isSelected) null else start.id)
                    }
                }
            }
    ) {
        val img = imageBitmap
        val isLottie = LottieFrameCache.isLottieAsset(latest.assetPath)
        if (isLottie) {
            // Phase 4: animated Lottie sticker — real looping animation.
            val composition by rememberLottieComposition(
                StickerAssetResolver.compositionSpec(context, latest.assetPath!!)
            )
            LottieAnimation(
                composition = composition,
                iterations = LottieConstants.IterateForever,
                modifier = Modifier.fillMaxSize()
            )
        } else if (img != null) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val c = latest.sanitizedCrop()
                val srcOffset = IntOffset(
                    (c[0] * img.width).roundToInt(),
                    (c[1] * img.height).roundToInt()
                )
                val srcSize = IntSize(
                    ((c[2] - c[0]) * img.width).roundToInt().coerceAtLeast(1),
                    ((c[3] - c[1]) * img.height).roundToInt().coerceAtLeast(1)
                )
                val dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt())
                // Rotation is applied by the outer graphicsLayer (so the
                // selection border and handles rotate with the sticker).
                if (latest.cutoutShape.equals("OVAL", ignoreCase = true)) {
                    val oval = Path().apply { addOval(Rect(Offset.Zero, size)) }
                    clipPath(oval) {
                        drawImage(
                            img, srcOffset, srcSize, IntOffset.Zero, dstSize
                        )
                    }
                } else {
                    drawImage(
                        img, srcOffset, srcSize, IntOffset.Zero, dstSize
                    )
                }
            }
        } else {
            // Legacy emoji sticker (or PNG still loading): render the symbol.
            // Rotation / opacity come from the outer graphicsLayer.
            Text(
                text = latest.symbolOrUri.ifBlank { "▦" },
                fontSize = with(density) {
                    (sidePx * StickerSpriteRenderer.EMOJI_FONT_FRACTION).toSp()
                },
                modifier = Modifier.align(Alignment.Center)
            )
        }

        if (isSelected) {
            // Dashed selection border (rotates with the sticker, like CapCut).
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawRect(
                    color = Color(0xFF00E5FF),
                    style = Stroke(
                        width = 2.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))
                    )
                )
            }
            // Delete handle (top-end).
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 10.dp, y = (-10).dp)
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(Color(0xFFE53935))
                    .clickable { onRemoveSticker(sticker.id) },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Default.Close,
                    contentDescription = "Remove sticker",
                    tint = Color.White,
                    modifier = Modifier.size(15.dp)
                )
            }
            // Resize handle (bottom-end): drag diagonally to scale.
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = 12.dp, y = 12.dp)
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(ApexPalette.NeonCyan)
                    .pointerInput(sticker.id) {
                        var startScale = 1f
                        var acc = 0f
                        var baseSide = 1f
                        detectDragGestures(
                            onDragStart = {
                                startScale = latest.sizeScale
                                acc = 0f
                                baseSide = StickerSpriteRenderer.sidePx(
                                    canvasWpx, canvasHpx, startScale
                                )
                            },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                acc += (dragAmount.x + dragAmount.y)
                                val factor = 1f + acc / baseSide
                                onScaleSticker(
                                    latest.id,
                                    (startScale * factor).coerceIn(0.1f, 8f),
                                    false
                                )
                            },
                            onDragEnd = { onStickerGestureEnd(latest.id) },
                            onDragCancel = { onStickerGestureEnd(latest.id) }
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Default.OpenInFull,
                    contentDescription = "Resize sticker",
                    tint = Color.Black,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

/**
 * Full-canvas rect crop editor. Shows the sticker large and dimmed with
 * the crop region bright; drag any corner handle to adjust. Apply
 * writes the crop fractions back to the sticker.
 */
@Composable
private fun StickerCropEditor(
    sticker: StickerOverlay,
    imageCache: StickerImageCache,
    onApply: (left: Float, top: Float, right: Float, bottom: Float) -> Unit,
    onCancel: () -> Unit
) {
    val density = LocalDensity.current
    val imageBitmap = produceState<ImageBitmap?>(
        initialValue = null,
        sticker.id, sticker.assetPath
    ) {
        value = withContext(Dispatchers.IO) {
            val path = sticker.assetPath
            if (path.isNullOrBlank()) null
            else imageCache.get(path)?.asImageBitmap()
        }
    }.value

    // Keyed on the sticker's crop fractions (not just its id) so the
    // editor re-syncs when the crop changes externally (undo/redo,
    // project load). Local drags only touch `crop`, never the sticker,
    // so they can't reset mid-gesture.
    var crop by remember(
        sticker.id,
        sticker.cropLeft,
        sticker.cropTop,
        sticker.cropRight,
        sticker.cropBottom
    ) { mutableStateOf(sticker.sanitizedCrop()) }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.88f))
    ) {
        val boxSidePx = with(density) { minOf(maxWidth, maxHeight).toPx() * 0.72f }
        val boxLeftPx = with(density) { maxWidth.toPx() / 2f - boxSidePx / 2f }
        val boxTopPx = with(density) { maxHeight.toPx() / 2f - boxSidePx / 2f }

        val img = imageBitmap
        if (img != null) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(sticker.id) {
                        awaitEachGesture {
                            val down = awaitFirstDown()
                            val corner = nearestCropCorner(down.position, crop, boxLeftPx, boxTopPx, boxSidePx)
                                ?: return@awaitEachGesture
                            do {
                                val event = awaitPointerEvent()
                                event.changes.forEach { it.consume() }
                                val pos = event.changes.first().position
                                val fx = ((pos.x - boxLeftPx) / boxSidePx).coerceIn(0f, 1f)
                                val fy = ((pos.y - boxTopPx) / boxSidePx).coerceIn(0f, 1f)
                                crop = moveCropCorner(crop, corner, fx, fy)
                            } while (event.changes.any { it.pressed })
                        }
                    }
            ) {
                val srcFull = IntSize(img.width, img.height)
                val dstBox = IntOffset(boxLeftPx.roundToInt(), boxTopPx.roundToInt())
                val dstSize = IntSize(boxSidePx.roundToInt(), boxSidePx.roundToInt())
                // Dimmed full sticker.
                drawImage(
                    img, IntOffset.Zero, srcFull, dstBox, dstSize, alpha = 0.35f
                )
                // Bright crop region.
                val c = crop
                val srcOffset = IntOffset(
                    (c[0] * img.width).roundToInt(),
                    (c[1] * img.height).roundToInt()
                )
                val srcSize = IntSize(
                    ((c[2] - c[0]) * img.width).roundToInt().coerceAtLeast(1),
                    ((c[3] - c[1]) * img.height).roundToInt().coerceAtLeast(1)
                )
                val cropDst = IntOffset(
                    (boxLeftPx + c[0] * boxSidePx).roundToInt(),
                    (boxTopPx + c[1] * boxSidePx).roundToInt()
                )
                val cropDstSize = IntSize(
                    ((c[2] - c[0]) * boxSidePx).roundToInt().coerceAtLeast(1),
                    ((c[3] - c[1]) * boxSidePx).roundToInt().coerceAtLeast(1)
                )
                drawImage(img, srcOffset, srcSize, cropDst, cropDstSize, alpha = 1f)

                // Crop frame: dashed border + rule-of-thirds + handles.
                val frame = Rect(
                    Offset(boxLeftPx + c[0] * boxSidePx, boxTopPx + c[1] * boxSidePx),
                    Offset(boxLeftPx + c[2] * boxSidePx, boxTopPx + c[3] * boxSidePx)
                )
                drawRect(
                    color = Color(0xFF00E5FF),
                    topLeft = frame.topLeft,
                    size = frame.size,
                    style = Stroke(
                        width = 2.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f))
                    )
                )
                val thirdW = frame.size.width / 3f
                val thirdH = frame.size.height / 3f
                for (i in 1..2) {
                    drawLine(
                        Color.White.copy(alpha = 0.5f),
                        Offset(frame.left + thirdW * i, frame.top),
                        Offset(frame.left + thirdW * i, frame.bottom),
                        strokeWidth = 1.dp.toPx()
                    )
                    drawLine(
                        Color.White.copy(alpha = 0.5f),
                        Offset(frame.left, frame.top + thirdH * i),
                        Offset(frame.right, frame.top + thirdH * i),
                        strokeWidth = 1.dp.toPx()
                    )
                }
                for (corner in listOf(frame.topLeft, Offset(frame.right, frame.top), frame.bottomLeft, frame.bottomRight)) {
                    drawCircle(
                        color = Color(0xFF00E5FF),
                        radius = 9.dp.toPx(),
                        center = corner
                    )
                    drawCircle(
                        color = Color.White,
                        radius = 9.dp.toPx(),
                        center = corner,
                        style = Stroke(width = 2.dp.toPx())
                    )
                }
            }
        }

        // Top bar: title + cancel / apply.
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 12.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Color.Black.copy(alpha = 0.7f))
                .border(1.dp, ApexPalette.BorderGlass, RoundedCornerShape(12.dp))
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "Crop sticker — drag corners",
                color = ApexPalette.TextPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.width(12.dp))
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(ApexPalette.BgElevated)
                    .clickable { onCancel() },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.Close, contentDescription = "Cancel crop", tint = ApexPalette.TextSecondary, modifier = Modifier.size(15.dp))
            }
            Spacer(Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(ApexPalette.NeonCyan)
                    .clickable {
                        val c = crop
                        onApply(c[0], c[1], c[2], c[3])
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.Check, contentDescription = "Apply crop", tint = Color.Black, modifier = Modifier.size(16.dp))
            }
        }
    }
}

/** Which crop-rect corner (0=TL, 1=TR, 2=BL, 3=BR) is near [pos], or null. */
private fun nearestCropCorner(
    pos: Offset,
    crop: FloatArray,
    boxLeftPx: Float,
    boxTopPx: Float,
    boxSidePx: Float
): Int? {
    val corners = listOf(
        Offset(boxLeftPx + crop[0] * boxSidePx, boxTopPx + crop[1] * boxSidePx),
        Offset(boxLeftPx + crop[2] * boxSidePx, boxTopPx + crop[1] * boxSidePx),
        Offset(boxLeftPx + crop[0] * boxSidePx, boxTopPx + crop[3] * boxSidePx),
        Offset(boxLeftPx + crop[2] * boxSidePx, boxTopPx + crop[3] * boxSidePx)
    )
    val threshold = boxSidePx * 0.12f
    var best: Int? = null
    var bestDist = threshold
    corners.forEachIndexed { i, c ->
        val d = hypot(pos.x - c.x, pos.y - c.y)
        if (d < bestDist) {
            bestDist = d
            best = i
        }
    }
    return best
}

/** Move crop corner [corner] to fractions ([fx], [fy]), keeping a valid rect. */
internal fun moveCropCorner(
    crop: FloatArray,
    corner: Int,
    fx: Float,
    fy: Float
): FloatArray {
    val min = STICKER_CROP_MIN_FRACTION
    val (l, t, r, b) = listOf(crop[0], crop[1], crop[2], crop[3])
    return when (corner) {
        0 -> floatArrayOf(fx.coerceIn(0f, r - min), fy.coerceIn(0f, b - min), r, b)
        1 -> floatArrayOf(l, fy.coerceIn(0f, b - min), fx.coerceIn(l + min, 1f), b)
        2 -> floatArrayOf(fx.coerceIn(0f, r - min), t, r, fy.coerceIn(t + min, 1f))
        else -> floatArrayOf(l, t, fx.coerceIn(l + min, 1f), fy.coerceIn(t + min, 1f))
    }
}
