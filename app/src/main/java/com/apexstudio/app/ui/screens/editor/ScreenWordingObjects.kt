package com.apexstudio.app.ui.screens.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apexstudio.app.domain.model.StickerOverlay
import com.apexstudio.app.domain.model.TextOverlay

/**
 * Screen-level Wording and Objects Container.
 * Renders all wording objects (Text, Subtitles, Stickers, and Cover Titles)
 * directly over the screen layout rather than clipped/constrained inside the video viewport.
 * Fulfills: "Video ke uper jitne be Wording Object hein unko Screen ke uper set karo Video ke uper nahin"
 */
@Composable
fun ScreenWordingObjects(
    stickers: List<StickerOverlay>,
    textOverlays: List<TextOverlay>,
    coverText: String?,
    coverTextStyle: String?,
    selectedTextOverlayId: String?,
    currentTimeMs: Long,
    isPlaying: Boolean,
    onSelectTextOverlay: ((String) -> Unit)? = null,
    // CapCut-style text-box direct manipulation: effective transform
    // (x, y, sizeScale, rotationDeg) with persist=false during the
    // gesture and true on release; inline word edit; delete handle.
    onTransformTextOverlay: ((String, Float, Float, Float, Float, Boolean) -> Unit)? = null,
    onTextOverlayTextChange: ((String, String) -> Unit)? = null,
    onDeleteTextOverlay: ((String) -> Unit)? = null,
    // Sticker canvas editing (feature/sticker-library). All default null
    // so existing callers keep compiling; the editor passes real handlers.
    selectedStickerId: String? = null,
    onSelectSticker: ((String?) -> Unit)? = null,
    onMoveSticker: ((String, Float, Float, Boolean) -> Unit)? = null,
    onScaleSticker: ((String, Float, Boolean) -> Unit)? = null,
    onRotateSticker: ((String, Float, Boolean) -> Unit)? = null,
    onStickerGestureEnd: ((String) -> Unit)? = null,
    onRemoveSticker: ((String) -> Unit)? = null,
    onCropSticker: ((String, Float, Float, Float, Float) -> Unit)? = null,
    onCutoutSticker: ((String, String) -> Unit)? = null,
    stickerCropTargetId: String? = null,
    onStickerCropTargetChange: ((String?) -> Unit)? = null,
    // Motion tracking pick mode (Wave 3): when true, a full-area tap layer captures
    // the object tap and reports it in normalised preview coordinates.
    trackingPickMode: Boolean = false,
    onTrackingTap: ((Float, Float) -> Unit)? = null,
    modifier: Modifier = Modifier,
    captionTimeMs: Long = currentTimeMs,
    stickerTimeMsById: Map<String, Long> = emptyMap(),
) {
    BoxWithConstraints(modifier = modifier) {
        val screenW = maxWidth
        val screenH = maxHeight

        // 1. Interactive sticker canvas: tap-select, drag-move,
        // pinch-resize/rotate, corner handles, crop UI, cutout masks.
        // Sticker edits are no-ops when the editor didn't pass handlers.
        StickerCanvas(
            stickers = stickers,
            selectedStickerId = selectedStickerId,
            currentTimeMs = currentTimeMs,
            onSelectSticker = { onSelectSticker?.invoke(it) },
            onMoveSticker = { id, dx, dy, persist -> onMoveSticker?.invoke(id, dx, dy, persist) },
            onScaleSticker = { id, scale, persist -> onScaleSticker?.invoke(id, scale, persist) },
            onRotateSticker = { id, dDeg, persist -> onRotateSticker?.invoke(id, dDeg, persist) },
            onStickerGestureEnd = { onStickerGestureEnd?.invoke(it) },
            onRemoveSticker = { onRemoveSticker?.invoke(it) },
            onCropSticker = { id, l, t, r, b -> onCropSticker?.invoke(id, l, t, r, b) },
            onCutoutSticker = { id, shape -> onCutoutSticker?.invoke(id, shape) },
            modifier = Modifier.fillMaxSize(),
            currentTimeMsByStickerId = stickerTimeMsById,
            cropTargetId = stickerCropTargetId,
            onCropTargetChange = { onStickerCropTargetChange?.invoke(it) }
        )

        // Snap guides while a text box is dragged: centre lines +
        // safe-area frame, the snapped axis highlighted.
        var snapDragging by remember { mutableStateOf(false) }
        var snapX by remember { mutableStateOf(false) }
        var snapY by remember { mutableStateOf(false) }

        // 2. Interactive Animated Text Overlays (Screen Positioned). Keep the selected layer
        // on top so its outline and drag target are clear when existing titles overlap.
        val orderedTextOverlays = textOverlays.sortedBy { it.id == selectedTextOverlayId }
        for (overlay in orderedTextOverlays) {
            val isSelected = overlay.id == selectedTextOverlayId
            AnimatedTextOverlayView(
                overlay = overlay,
                isSelected = isSelected,
                containerWidth = screenW,
                containerHeight = screenH,
                currentTimeMs = captionTimeMs,
                keyframeTimeMs = currentTimeMs,
                isPlaying = isPlaying,
                captionTrackOverlays = textOverlays,
                onSelect = { onSelectTextOverlay?.invoke(overlay.id) },
                onTransform = { x, y, scale, rotation, persist ->
                    onTransformTextOverlay?.invoke(overlay.id, x, y, scale, rotation, persist)
                },
                onTextChange = onTextOverlayTextChange?.let { handler ->
                    { text: String -> handler(overlay.id, text) }
                },
                onDelete = onDeleteTextOverlay?.let { handler ->
                    { handler(overlay.id) }
                },
                onSnapGuides = { dragging, snappedX, snappedY ->
                    snapDragging = dragging
                    snapX = snappedX
                    snapY = snappedY
                }
            )
        }

        if (snapDragging) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val math = com.apexstudio.app.data.text.TextBoxTransformMath
                val guide = Color.White.copy(alpha = 0.35f)
                val snapped = Color(0xFF00E5FF)
                val dash = PathEffect.dashPathEffect(floatArrayOf(12f, 10f))
                // Safe-area frame.
                drawRect(
                    color = guide,
                    topLeft = Offset(size.width * math.SAFE_LEFT, size.height * math.SAFE_TOP),
                    size = androidx.compose.ui.geometry.Size(
                        size.width * (math.SAFE_RIGHT - math.SAFE_LEFT),
                        size.height * (math.SAFE_BOTTOM - math.SAFE_TOP)
                    ),
                    style = Stroke(width = 1.5f, pathEffect = dash)
                )
                // Centre lines; solid cyan when the box is snapped to them.
                drawLine(
                    color = if (snapX) snapped else guide,
                    start = Offset(size.width / 2f, 0f),
                    end = Offset(size.width / 2f, size.height),
                    strokeWidth = if (snapX) 2.5f else 1.5f,
                    pathEffect = if (snapX) null else dash
                )
                drawLine(
                    color = if (snapY) snapped else guide,
                    start = Offset(0f, size.height / 2f),
                    end = Offset(size.width, size.height / 2f),
                    strokeWidth = if (snapY) 2.5f else 1.5f,
                    pathEffect = if (snapY) null else dash
                )
            }
        }

        // 2b. Motion tracking pick layer: sits above stickers/text so the tap that
        // seeds tracking is not consumed by sticker selection or drag gestures.
        if (trackingPickMode && onTrackingTap != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        detectTapGestures { offset ->
                            if (size.width > 0 && size.height > 0) {
                                onTrackingTap(
                                    (offset.x / size.width).coerceIn(0f, 1f),
                                    (offset.y / size.height).coerceIn(0f, 1f)
                                )
                            }
                        }
                    },
                contentAlignment = Alignment.TopCenter
            ) {
                Box(
                    modifier = Modifier
                        .padding(top = 10.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color.Black.copy(alpha = 0.72f))
                        .padding(horizontal = 14.dp, vertical = 6.dp)
                ) {
                    Text(
                        "Tap the object to track",
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        // 3. Screen Cover Headline Word Banner (if active)
        if (!coverText.isNullOrBlank()) {
            val bgGradient = when (coverTextStyle) {
                "neon" -> listOf(Color(0xFF4A148C), Color(0xFF0D47A1))
                "gold" -> listOf(Color(0xFF3E2723), Color(0xFF212121))
                "cyberpunk" -> listOf(Color(0xFFFFEA00), Color(0xFFFF9100))
                "vlog" -> listOf(Color(0xFFE91E63), Color(0xFF880E4F))
                else -> listOf(Color(0xFFB71C1C), Color(0xFF000000))
            }
            val textColor = when (coverTextStyle) {
                "neon" -> Color(0xFF00F0FF)
                "gold" -> Color(0xFFFFD700)
                "cyberpunk" -> Color.Black
                else -> Color.White
            }

            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 16.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Brush.horizontalGradient(bgGradient.map { it.copy(alpha = 0.9f) }))
                    .border(1.dp, Color.White.copy(alpha = 0.4f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            ) {
                Text(
                    text = coverText.uppercase(),
                    color = textColor,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 1.2.sp
                )
            }
        }
    }
}
