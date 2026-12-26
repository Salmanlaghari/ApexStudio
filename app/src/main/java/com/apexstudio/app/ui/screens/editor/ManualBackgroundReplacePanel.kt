package com.apexstudio.app.ui.screens.editor

import android.graphics.Bitmap
import com.apexstudio.app.data.picker.MediaPickerHelper
import com.apexstudio.app.data.picker.MediaPickerRequest
import com.apexstudio.app.data.picker.PickerMediaFilter
import com.apexstudio.app.data.picker.PickerMediaTab
import com.apexstudio.app.ui.screens.picker.CapCutMediaPickerDialog
import com.apexstudio.app.ui.screens.picker.ProvideMediaPickerHost
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.apexstudio.app.data.background.ManualCutoutBaker
import com.apexstudio.app.domain.model.ManualBrushPoint
import com.apexstudio.app.domain.model.ManualBrushStroke
import com.apexstudio.app.domain.model.ManualCutoutMath
import com.apexstudio.app.domain.model.ManualCutoutSettings
import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.ui.theme.EditorPalette as ApexPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.hypot
import kotlin.math.min

@Composable
fun ManualBackgroundReplacePanel(
    clip: MediaClip,
    onConfirm: (String, ManualCutoutSettings) -> Unit,
    onReplacePhoto: (String) -> Unit,
    onOpacity: (Float) -> Unit,
    onCrop: () -> Unit,
    onFlip: (Boolean, Boolean) -> Unit,
    onRotate: (Float) -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var sourceUri by remember(clip.uri, clip.manualCutout?.originalUri) {
        mutableStateOf(clip.manualCutout?.originalUri ?: clip.uri)
    }
    var strokes by remember(sourceUri, clip.manualCutout) {
        mutableStateOf(
            if (sourceUri == (clip.manualCutout?.originalUri ?: clip.uri)) {
                clip.manualCutout?.strokes?.takeLast(500) ?: emptyList()
            } else emptyList()
        )
    }
    var inverted by remember(sourceUri, clip.manualCutout) {
        mutableStateOf(
            if (sourceUri == (clip.manualCutout?.originalUri ?: clip.uri)) {
                clip.manualCutout?.inverted ?: false
            } else false
        )
    }
    var redoStack by remember { mutableStateOf<List<ManualBrushStroke>>(emptyList()) }

    var eraseMode by remember { mutableStateOf(true) }
    var brushSize by remember { mutableStateOf(0.10f) }
    var brushOpacity by remember { mutableStateOf(1f) }
    var brushHardness by remember { mutableStateOf(0.5f) }

    var bitmap by remember { mutableStateOf<Bitmap?>(null) }
    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var currentPoints by remember { mutableStateOf<List<ManualBrushPoint>>(emptyList()) }
    var lastTouch by remember { mutableStateOf<ManualBrushPoint?>(null) }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }

    var baking by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(true) }

    // Reload bitmap when source changes (initial or Replace).
    LaunchedEffect(sourceUri) {
        loading = true
        val loaded = withContext(Dispatchers.IO) {
            ManualCutoutBaker.loadBitmap(context, sourceUri, 1600)
        }
        bitmap = loaded
        loading = false
        if (loaded == null) {
            errorText = "Photo load nahi hui. Dobara try karein."
        } else {
            errorText = null
        }
    }

    // Rebuild live preview at reduced resolution when finalized strokes change.
    LaunchedEffect(bitmap, strokes, inverted) {
        val src = bitmap
        if (src == null) {
            previewBitmap = null
            return@LaunchedEffect
        }
        val settings = ManualCutoutSettings(
            originalUri = sourceUri,
            strokes = strokes,
            inverted = inverted,
        )
        previewBitmap = withContext(Dispatchers.IO) {
            buildPreviewBitmap(src, settings)
        }
    }

    val mediaPicker = remember(context) { MediaPickerHelper(context) }
    var replacePhotoPickerRequest by remember { mutableStateOf<MediaPickerRequest?>(null) }
    val applyReplacementUri: (String) -> Unit = { newUri ->
        if (newUri.isNotBlank()) {
            sourceUri = newUri
            strokes = emptyList()
            redoStack = emptyList()
            inverted = false
            currentPoints = emptyList()
            lastTouch = null
            previewBitmap = null
            bitmap = null
            // Deferred: clip only changes on Done; Cancel keeps original.
        }
    }

    fun finishCurrentStroke() {
        val pts = currentPoints
        if (pts.isNotEmpty()) {
            val stroke = ManualBrushStroke(
                erase = eraseMode,
                size = brushSize.coerceIn(0.02f, 0.5f),
                opacity = brushOpacity.coerceIn(0.1f, 1f),
                hardness = brushHardness.coerceIn(0f, 1f),
                points = pts.take(2000),
            )
            strokes = (strokes + stroke).takeLast(500)
            redoStack = emptyList()
        }
        currentPoints = emptyList()
    }

    Dialog(
        onDismissRequest = {
            if (!baking) onClose()
        },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        ProvideMediaPickerHost {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF0B0F14))
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Top bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(
                        onClick = { if (!baking) onClose() },
                        enabled = !baking,
                    ) {
                        Text("✕ Cancel", color = ApexPalette.TextPrimary)
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    Text(
                        text = "Background hatao",
                        color = ApexPalette.TextPrimary,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    Button(
                        onClick = {
                            if (baking) return@Button
                            baking = true
                            errorText = null
                            val settings = ManualCutoutMath.sanitized(
                                ManualCutoutSettings(
                                    originalUri = sourceUri,
                                    strokes = strokes,
                                    inverted = inverted,
                                )
                            )
                            scope.launch {
                                val result = try {
                                    ManualCutoutBaker.bake(context, sourceUri, settings)
                                } catch (_: Exception) {
                                    null
                                }
                                baking = false
                                if (result.isNullOrBlank()) {
                                    errorText = "Cutout save nahi hua. Dobara try karein."
                                } else {
                                    onConfirm(result, settings)
                                    onClose()
                                }
                            }
                        },
                        enabled = !baking && bitmap != null,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ApexPalette.NeonCyan,
                            contentColor = Color.Black,
                        ),
                    ) {
                        if (baking) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = Color.Black,
                                strokeWidth = 2.dp,
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Ho raha hai…")
                        } else {
                            Text("Done ✓")
                        }
                    }
                }

                Text(
                    text = "Background hatao (haath se) — Erase se hataein, Restore se wapis laein.",
                    color = Color(0xFFB8C2CC),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )

                if (errorText != null) {
                    Text(
                        text = errorText!!,
                        color = Color(0xFFFF6B6B),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    )
                }
                if (loading) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            color = ApexPalette.NeonCyan,
                            strokeWidth = 2.dp,
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            "Photo load ho rahi hai…",
                            color = Color(0xFFB8C2CC),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }

                // Canvas area
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    val maxW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
                    val maxH = constraints.maxHeight.toFloat().coerceAtLeast(1f)
                    val bmp = bitmap
                    val aspect = if (bmp != null && bmp.height > 0) {
                        bmp.width.toFloat() / bmp.height.toFloat()
                    } else 1f
                    val rect = remember(maxW, maxH, aspect) {
                        computeImageRect(maxW, maxH, aspect)
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF141A21))
                            .border(1.dp, Color(0xFF2A3542), RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Canvas(
                            modifier = Modifier
                                .fillMaxSize()
                                .onSizeChanged { canvasSize = it }
                                .pointerInput(bitmap, eraseMode, brushSize, brushOpacity, brushHardness, rect) {
                                    detectDragGestures(
                                        onDragStart = { offset ->
                                            val p = normalizedPoint(offset, rect)
                                            if (p != null) {
                                                lastTouch = p
                                                currentPoints = listOf(p)
                                            }
                                        },
                                        onDragEnd = { finishCurrentStroke() },
                                        onDragCancel = { finishCurrentStroke() },
                                        onDrag = { change, _ ->
                                            change.consume()
                                            val p = normalizedPoint(change.position, rect)
                                            if (p != null) {
                                                lastTouch = p
                                                val last = currentPoints.lastOrNull()
                                                val shouldAdd = if (last == null) true else {
                                                    hypot(
                                                        (p.x - last.x).toDouble(),
                                                        (p.y - last.y).toDouble(),
                                                    ) > 0.002
                                                }
                                                if (shouldAdd && currentPoints.size < 2000) {
                                                    currentPoints = currentPoints + p
                                                }
                                            }
                                        },
                                    )
                                }
                        ) {
                            // Checkerboard
                            drawCheckerboard(size.width, size.height)

                            val preview = previewBitmap
                            if (preview != null) {
                                drawImage(
                                    image = preview.asImageBitmap(),
                                    dstOffset = androidx.compose.ui.unit.IntOffset(rect.left.toInt(), rect.top.toInt()),
                                    dstSize = androidx.compose.ui.unit.IntSize(rect.width.toInt().coerceAtLeast(1), rect.height.toInt().coerceAtLeast(1)),
                                )
                                // Image border
                                drawRect(
                                    color = Color(0xFF3A4756),
                                    topLeft = Offset(rect.left, rect.top),
                                    size = Size(rect.width, rect.height),
                                    style = Stroke(width = 2f),
                                )
                            } else if (bmp == null && !loading) {
                                // No bitmap; checkerboard only.
                            }

                            // Current stroke visualisation
                            if (currentPoints.isNotEmpty()) {
                                val radiusPx = (brushSize.coerceIn(0.02f, 0.5f) * rect.width / 2f)
                                    .coerceAtLeast(2f)
                                val innerRadius = radiusPx * brushHardness.coerceIn(0f, 1f)
                                val color = if (eraseMode) Color(0xFFFF5252) else Color(0xFF69F0AE)
                                for (pt in currentPoints) {
                                    val cx = rect.left + pt.x * rect.width
                                    val cy = rect.top + pt.y * rect.height
                                    drawCircle(
                                        color = color.copy(alpha = 0.25f * brushOpacity.coerceIn(0f, 1f) + 0.05f),
                                        radius = radiusPx,
                                        center = Offset(cx, cy),
                                    )
                                    if (innerRadius > 1f) {
                                        drawCircle(
                                            color = color.copy(alpha = 0.35f),
                                            radius = innerRadius,
                                            center = Offset(cx, cy),
                                        )
                                    }
                                }
                            }

                            // Brush cursor at last touch
                            val lt = lastTouch
                            if (lt != null && preview != null) {
                                val radiusPx = (brushSize.coerceIn(0.02f, 0.5f) * rect.width / 2f)
                                    .coerceAtLeast(2f)
                                val cx = rect.left + lt.x * rect.width
                                val cy = rect.top + lt.y * rect.height
                                drawCircle(
                                    color = Color.White.copy(alpha = 0.9f),
                                    radius = radiusPx,
                                    center = Offset(cx, cy),
                                    style = Stroke(width = 2f),
                                )
                                val inner = radiusPx * brushHardness.coerceIn(0f, 1f)
                                if (inner > 1f) {
                                    drawCircle(
                                        color = Color.White.copy(alpha = 0.45f),
                                        radius = inner,
                                        center = Offset(cx, cy),
                                        style = Stroke(width = 1.5f),
                                    )
                                }
                            }
                        }

                        if (bmp == null && !loading) {
                            Text(
                                text = "Photo nahi mili",
                                color = Color(0xFFFF6B6B),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                }

                // Controls (scrollable bottom sheet area)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 340.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        ChipToggle(
                            label = "Erase",
                            selected = eraseMode,
                            selectedColor = Color(0xFFFF5252),
                            onClick = { eraseMode = true },
                        )
                        ChipToggle(
                            label = "Restore",
                            selected = !eraseMode,
                            selectedColor = Color(0xFF69F0AE),
                            onClick = { eraseMode = false },
                        )
                        ChipToggle(
                            label = "Invert mask",
                            selected = inverted,
                            selectedColor = ApexPalette.NeonCyan,
                            onClick = { inverted = !inverted },
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    LabeledSlider(
                        label = "Size",
                        value = brushSize,
                        valueRange = 0.02f..0.5f,
                        onValueChange = { brushSize = it.coerceIn(0.02f, 0.5f) },
                    )
                    LabeledSlider(
                        label = "Opacity",
                        value = brushOpacity,
                        valueRange = 0.1f..1f,
                        onValueChange = { brushOpacity = it.coerceIn(0.1f, 1f) },
                    )
                    LabeledSlider(
                        label = "Hardness",
                        value = brushHardness,
                        valueRange = 0f..1f,
                        onValueChange = { brushHardness = it.coerceIn(0f, 1f) },
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        SmallButton(
                            label = "↩ Undo",
                            enabled = strokes.isNotEmpty() && !baking,
                            onClick = {
                                if (strokes.isNotEmpty()) {
                                    val last = strokes.last()
                                    strokes = strokes.dropLast(1)
                                    redoStack = redoStack + last
                                }
                            },
                        )
                        SmallButton(
                            label = "Redo ↪",
                            enabled = redoStack.isNotEmpty() && !baking,
                            onClick = {
                                if (redoStack.isNotEmpty()) {
                                    val last = redoStack.last()
                                    redoStack = redoStack.dropLast(1)
                                    strokes = (strokes + last).takeLast(500)
                                }
                            },
                        )
                        SmallButton(
                            label = "Clear all",
                            enabled = strokes.isNotEmpty() && !baking,
                            onClick = {
                                strokes = emptyList()
                                redoStack = emptyList()
                                currentPoints = emptyList()
                            },
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "Photo settings",
                        color = ApexPalette.TextPrimary,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(modifier = Modifier.height(6.dp))

                    LabeledSlider(
                        label = "Opacity",
                        value = clip.pipOpacity.coerceIn(0f, 1f),
                        valueRange = 0f..1f,
                        onValueChange = { onOpacity(it.coerceIn(0f, 1f)) },
                    )

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        SmallButton(
                            label = "Replace photo",
                            enabled = !baking,
                            onClick = {
                                replacePhotoPickerRequest = MediaPickerRequest(
                                    filter = PickerMediaFilter.PHOTO_ONLY,
                                    initialTab = PickerMediaTab.PHOTOS,
                                    maxSelection = 1
                                )
                            },
                        )
                        CapCutMediaPickerDialog(
                            request = replacePhotoPickerRequest,
                            onDismiss = { replacePhotoPickerRequest = null },
                            onConfirm = { uris, originalQuality ->
                                replacePhotoPickerRequest = null
                                scope.launch {
                                    val resolved = mediaPicker.resolveSelectedMedia(
                                        uris = uris,
                                        originalQuality = originalQuality,
                                        filter = PickerMediaFilter.PHOTO_ONLY
                                    )
                                    resolved.firstOrNull()?.let { applyReplacementUri(it.uri) }
                                }
                            },
                            onStockFilePicked = { file, _, _ ->
                                replacePhotoPickerRequest = null
                                applyReplacementUri(android.net.Uri.fromFile(file).toString())
                            }
                        )
                        SmallButton(
                            label = "Crop",
                            enabled = !baking,
                            onClick = { onClose(); onCrop() },
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        ChipToggle(
                            label = "Flip H",
                            selected = clip.overlayFlipH,
                            selectedColor = ApexPalette.NeonCyan,
                            onClick = { onFlip(!clip.overlayFlipH, clip.overlayFlipV) },
                        )
                        ChipToggle(
                            label = "Flip V",
                            selected = clip.overlayFlipV,
                            selectedColor = ApexPalette.NeonCyan,
                            onClick = { onFlip(clip.overlayFlipH, !clip.overlayFlipV) },
                        )
                        SmallButton(
                            label = "Rotate -90°",
                            enabled = !baking,
                            onClick = { onRotate(clip.pipRotationDeg - 90f) },
                        )
                        SmallButton(
                            label = "Rotate +90°",
                            enabled = !baking,
                            onClick = { onRotate(clip.pipRotationDeg + 90f) },
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                }
            }
        }
        }
    }
}

private data class ImageRect(
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float,
)

private fun computeImageRect(containerW: Float, containerH: Float, aspect: Float): ImageRect {
    val safeAspect = if (aspect.isFinite() && aspect > 0f) aspect else 1f
    val wByHeight = containerH * safeAspect
    val width: Float
    val height: Float
    if (wByHeight <= containerW) {
        width = wByHeight
        height = containerH
    } else {
        width = containerW
        height = containerW / safeAspect
    }
    val left = (containerW - width) / 2f
    val top = (containerH - height) / 2f
    return ImageRect(left, top, width.coerceAtLeast(1f), height.coerceAtLeast(1f))
}

private fun normalizedPoint(offset: Offset, rect: ImageRect): ManualBrushPoint? {
    if (rect.width <= 0f || rect.height <= 0f) return null
    val nx = (offset.x - rect.left) / rect.width
    val ny = (offset.y - rect.top) / rect.height
    if (!nx.isFinite() || !ny.isFinite()) return null
    if (nx < -0.05f || nx > 1.05f || ny < -0.05f || ny > 1.05f) return null
    return ManualBrushPoint(
        x = nx.coerceIn(0f, 1f),
        y = ny.coerceIn(0f, 1f),
    )
}

private fun buildPreviewBitmap(source: Bitmap, settings: ManualCutoutSettings): Bitmap? {
    return try {
        val maxW = 512
        val largest = maxOf(source.width, source.height)
        val scale = if (largest > maxW) maxW.toFloat() / largest.toFloat() else 1f
        val pw = (source.width * scale).toInt().coerceAtLeast(1)
        val ph = (source.height * scale).toInt().coerceAtLeast(1)
        val scaled = if (pw == source.width && ph == source.height) {
            source.copy(Bitmap.Config.ARGB_8888, true) ?: return null
        } else {
            val s = Bitmap.createScaledBitmap(source, pw, ph, true)
            s.copy(Bitmap.Config.ARGB_8888, true) ?: s
        }
        val aspect = if (ph > 0) pw.toFloat() / ph.toFloat() else 1f
        val pixels = IntArray(pw * ph)
        scaled.getPixels(pixels, 0, pw, 0, 0, pw, ph)
        val safe = ManualCutoutMath.sanitized(settings)
        val prepared = ManualCutoutMath.Prepared(safe, aspect)
        for (yy in 0 until ph) {
            val ny = yy.toFloat() / ph.coerceAtLeast(1).toFloat()
            var idx = yy * pw
            for (xx in 0 until pw) {
                val nx = xx.toFloat() / pw.coerceAtLeast(1).toFloat()
                val a = prepared.alphaAt(nx, ny)
                val argb = pixels[idx]
                val ab = (a.coerceIn(0f, 1f) * ((argb ushr 24) and 0xFF)).toInt().coerceIn(0, 255)
                val r = (argb shr 16) and 0xFF
                val g = (argb shr 8) and 0xFF
                val b = argb and 0xFF
                pixels[idx] = (ab shl 24) or (r shl 16) or (g shl 8) or b
                idx++
            }
        }
        scaled.setPixels(pixels, 0, pw, 0, 0, pw, ph)
        scaled
    } catch (_: Exception) {
        null
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawCheckerboard(width: Float, height: Float) {
    val cell = 24.dp.toPx().coerceAtLeast(8f)
    val light = Color(0xFF2B343F)
    val dark = Color(0xFF1B222B)
    var row = 0
    var y = 0f
    while (y < height) {
        var col = 0
        var x = 0f
        while (x < width) {
            val color = if ((row + col) % 2 == 0) light else dark
            drawRect(
                color = color,
                topLeft = Offset(x, y),
                size = Size(min(cell, width - x), min(cell, height - y)),
            )
            x += cell
            col++
        }
        y += cell
        row++
    }
}

@Composable
private fun ChipToggle(
    label: String,
    selected: Boolean,
    selectedColor: Color,
    onClick: () -> Unit,
) {
    val bg = if (selected) selectedColor else Color(0xFF1E2833)
    val fg = if (selected) Color.Black else ApexPalette.TextPrimary
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .background(bg)
            .border(
                width = 1.dp,
                color = if (selected) selectedColor else Color(0xFF394656),
                shape = RoundedCornerShape(20.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = fg,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
        )
    }
}

@Composable
private fun SmallButton(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (enabled) Color(0xFF1E2833) else Color(0xFF151D26))
            .border(
                width = 1.dp,
                color = Color(0xFF394656),
                shape = RoundedCornerShape(10.dp),
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = if (enabled) ApexPalette.TextPrimary else Color(0xFF6B7885),
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
        )
    }
}

@Composable
private fun LabeledSlider(
    label: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                color = ApexPalette.TextPrimary,
                style = MaterialTheme.typography.bodySmall,
            )
            Spacer(modifier = Modifier.weight(1f))
            Text(
                text = formatPercent(value),
                color = Color(0xFFB8C2CC),
                style = MaterialTheme.typography.bodySmall,
            )
        }
        Slider(
            value = value.coerceIn(valueRange.start, valueRange.endInclusive),
            onValueChange = onValueChange,
            valueRange = valueRange,
            colors = SliderDefaults.colors(
                thumbColor = ApexPalette.NeonCyan,
                activeTrackColor = ApexPalette.NeonCyan,
                inactiveTrackColor = Color(0xFF394656),
            ),
        )
    }
}

private fun formatPercent(v: Float): String {
    if (!v.isFinite()) return "0%"
    val pct = (v.coerceIn(0f, 1f) * 100f).toInt().coerceIn(0, 100)
    return "$pct%"
}
