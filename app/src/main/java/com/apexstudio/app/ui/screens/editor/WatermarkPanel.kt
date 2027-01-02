package com.apexstudio.app.ui.screens.editor

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apexstudio.app.data.export.WatermarkPngBitmapStore
import com.apexstudio.app.domain.model.WATERMARK_NONE_ID
import com.apexstudio.app.domain.model.WatermarkAnimation
import com.apexstudio.app.domain.model.WatermarkKind
import com.apexstudio.app.domain.model.WatermarkLayout
import com.apexstudio.app.domain.model.WatermarkPosition
import com.apexstudio.app.domain.model.WatermarkPngDesign
import com.apexstudio.app.domain.model.WatermarkPngDesigns
import com.apexstudio.app.domain.model.WatermarkSettings
import com.apexstudio.app.presentation.state.EditorState
import com.apexstudio.app.presentation.viewmodel.EditorViewModel
import com.apexstudio.app.presentation.viewmodel.WatermarkAnimations
import com.apexstudio.app.presentation.viewmodel.closeWatermarkPanel
import com.apexstudio.app.presentation.viewmodel.setWatermarkAnimation
import com.apexstudio.app.presentation.viewmodel.setWatermarkAnimationDurationMs
import com.apexstudio.app.presentation.viewmodel.setWatermarkAnimationSpeed
import com.apexstudio.app.presentation.viewmodel.setWatermarkCustomPng
import com.apexstudio.app.presentation.viewmodel.setWatermarkEnabled
import com.apexstudio.app.presentation.viewmodel.setWatermarkKind
import com.apexstudio.app.presentation.viewmodel.setWatermarkOpacity
import com.apexstudio.app.presentation.viewmodel.setWatermarkPadding
import com.apexstudio.app.presentation.viewmodel.setWatermarkPngDesign
import com.apexstudio.app.presentation.viewmodel.setWatermarkPosition
import com.apexstudio.app.presentation.viewmodel.setWatermarkSize
import com.apexstudio.app.presentation.viewmodel.setWatermarkText
import com.apexstudio.app.ui.theme.EditorPalette as ApexPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/**
 * Watermark tool panel (Prince, 2 Jan 2027).
 *
 * Compact bottom sheet: at most ~48% of the screen height and scrollable, so
 * the video preview above always stays visible. The PNG section shows the real
 * rendered ApexStudio PNG designs (same bitmap preview/export use) instead of
 * the old fake "Ax" colour boxes, and the layer is ON with a real design by
 * default (a legacy "None" preset is repaired on first interaction / editor
 * open). Size, Opacity, Position, Padding and Animation controls write the
 * project watermark that both preview and export read.
 */
@Composable
fun WatermarkPanel(
    state: EditorState,
    vm: EditorViewModel,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val configuration = LocalConfiguration.current
    val sheetMaxHeight = (configuration.screenHeightDp * 0.48f).dp
    val settings = state.project?.watermark?.sanitized() ?: WatermarkSettings()
    val design = settings.selectedPngDesign()

    EditorCompactBottomSheet(
        onDismiss = onClose,
        modifier = modifier,
        maxHeight = sheetMaxHeight
    ) {
        EditorCompactSheetHeader(
            title = "Watermark",
            subtitle = "ApexStudio PNG watermark — default on. Settings > Watermark se bhi change hota hai.",
            onClose = onClose
        )

        // ---- Master switch ----
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Enable watermark layer",
                style = MaterialTheme.typography.bodyMedium,
                color = ApexPalette.TextPrimary
            )
            Switch(
                checked = settings.enabled,
                onCheckedChange = { vm.setWatermarkEnabled(it) },
                colors = androidx.compose.material3.SwitchDefaults.colors(
                    checkedThumbColor = ApexPalette.NeonPurple,
                    checkedTrackColor = ApexPalette.NeonPurple.copy(alpha = 0.5f)
                )
            )
        }

        // ---- Source: real PNG designs (default) / custom PNG / text ----
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            WatermarkKindChip(
                kind = "PNG designs",
                selected = settings.kind == WatermarkKind.PNG,
                onClick = { vm.setWatermarkKind(WatermarkKind.PNG) }
            )
            WatermarkKindChip(
                kind = "Custom PNG",
                selected = settings.kind == WatermarkKind.CUSTOM,
                onClick = { vm.setWatermarkKind(WatermarkKind.CUSTOM) }
            )
            WatermarkKindChip(
                kind = "Text",
                selected = settings.kind == WatermarkKind.TEXT,
                onClick = { vm.setWatermarkKind(WatermarkKind.TEXT) }
            )
        }

        if (settings.kind == WatermarkKind.PNG) {
            Text(
                text = "ApexStudio PNG designs" +
                    (design?.let { " · ${it.label}" } ?: ""),
                style = MaterialTheme.typography.labelMedium,
                color = ApexPalette.TextSecondary
            )
            LazyVerticalGrid(
                columns = GridCells.Fixed(5),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                contentPadding = PaddingValues(vertical = 2.dp),
                modifier = Modifier.fillMaxWidth().height(170.dp)
            ) {
                gridItems(
                    items = WatermarkPngDesigns.all,
                    key = { it.id }
                ) { d ->
                    PngDesignThumbnail(
                        design = d,
                        selected = settings.pngDesignId == d.id || (settings.pngDesignId == null && d.id == "png_badge"),
                        onClick = { vm.setWatermarkPngDesign(d.id) }
                    )
                }
            }
        }

        if (settings.kind == WatermarkKind.CUSTOM) {
            Column(modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = androidx.compose.ui.text.input.TextFieldValue(settings.customPngUri.orEmpty()),
                    onValueChange = { it.text.let { uri ->
                        vm.setWatermarkCustomPng(uri.takeIf { s -> s.isNotEmpty() } ?: null)
                    }},
                    singleLine = true,
                    label = { Text(text = "Custom PNG file/content URI", fontSize = 11.sp) },
                    textStyle = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = "Paste a file or content URI for your own PNG image.",
                    style = MaterialTheme.typography.labelSmall,
                    color = ApexPalette.TextSecondary
                )
            }
        }

        if (settings.kind == WatermarkKind.TEXT) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Text",
                    style = MaterialTheme.typography.bodySmall,
                    color = ApexPalette.TextPrimary,
                    modifier = Modifier.width(64.dp)
                )
                OutlinedTextField(
                    value = androidx.compose.ui.text.input.TextFieldValue(settings.text),
                    onValueChange = { vm.setWatermarkText(it.text) },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodySmall,
                    label = { Text(text = "Watermark text", fontSize = 11.sp) },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // ---- Manual controls (Size / Opacity / Position / Padding) ----
        if (settings.enabled || settings.kind != WatermarkKind.PNG) {
            controlRow("Size", "%.2fx".format(settings.size)) {
                Slider(
                    value = settings.size,
                    onValueChange = { vm.setWatermarkSize(it) },
                    valueRange = WatermarkSettings.SIZE_MIN..WatermarkSettings.SIZE_MAX,
                    colors = watermarkSliderColors(),
                    modifier = Modifier.weight(1f)
                )
            }

            controlRow("Opacity", "${(settings.opacity * 100).roundToInt()}%") {
                Slider(
                    value = settings.opacity,
                    onValueChange = { vm.setWatermarkOpacity(it) },
                    valueRange = WatermarkSettings.OPACITY_MIN..WatermarkSettings.OPACITY_MAX,
                    colors = watermarkSliderColors(),
                    modifier = Modifier.weight(1f)
                )
            }

            controlRow("Position", WatermarkPosition.label(settings.position)) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    WatermarkPosition.all.forEach { pos ->
                        val selected = settings.position == pos
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (selected) ApexPalette.NeonPurple else ApexPalette.BgElevated)
                                .border(
                                    if (selected) 0.dp else 1.dp,
                                    ApexPalette.BorderGlass,
                                    RoundedCornerShape(6.dp)
                                )
                                .clickable(onClick = { vm.setWatermarkPosition(pos) }, role = Role.Button),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = markFor(pos),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (selected) ColorWhite else ApexPalette.TextSecondary,
                                fontSize = 11.sp
                            )
                        }
                    }
                }
            }

            controlRow("Padding", "%.0f%%".format(settings.padding * 100f)) {
                Slider(
                    value = settings.padding,
                    onValueChange = { vm.setWatermarkPadding(it) },
                    valueRange = WatermarkSettings.PADDING_MIN..WatermarkSettings.PADDING_MAX,
                    colors = watermarkSliderColors(),
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // ---- Animation ----
        Text(
            text = "Animation (preview aur export dono mein)",
            style = MaterialTheme.typography.labelMedium,
            color = ApexPalette.TextSecondary
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(WatermarkAnimations) { anim ->
                val selected = (WatermarkAnimation.entries.firstOrNull {
                    it.name.equals(settings.animation, ignoreCase = true)
                } ?: WatermarkAnimation.NONE) == anim
                WatermarkKindChip(
                    kind = anim.label(),
                    selected = selected,
                    onClick = { vm.setWatermarkAnimation(anim.name.lowercase()) }
                )
            }
        }
        if (settings.animation != WatermarkAnimation.NONE.name.lowercase()) {
            controlRow("Duration", "${settings.animationDurationMs} ms") {
                Slider(
                    value = settings.animationDurationMs.toFloat(),
                    onValueChange = { vm.setWatermarkAnimationDurationMs(it.toLong()) },
                    valueRange = WatermarkSettings.ANIMATION_DURATION_MIN_MS.toFloat()..WatermarkSettings.ANIMATION_DURATION_MAX_MS.toFloat(),
                    colors = watermarkSliderColors(),
                    modifier = Modifier.weight(1f)
                )
            }
            controlRow("Speed", "%.2fx".format(settings.animationSpeed)) {
                Slider(
                    value = settings.animationSpeed,
                    onValueChange = { vm.setWatermarkAnimationSpeed(it) },
                    valueRange = WatermarkSettings.ANIMATION_SPEED_MIN..WatermarkSettings.ANIMATION_SPEED_MAX,
                    colors = watermarkSliderColors(),
                    modifier = Modifier.weight(1f)
                )
            }
        }

        if (!settings.enabled) {
            Text(
                text = "Watermark off hai. Switch on karo to size, opacity, position aur animation adjust karo.",
                style = MaterialTheme.typography.labelSmall,
                color = ApexPalette.TextSecondary
            )
        }

        EditorCompactGhostButton(
            label = "Done",
            onClick = onClose,
            modifier = Modifier.fillMaxWidth(),
            tag = "watermark_done"
        )
    }
}

private val ColorWhite = androidx.compose.ui.graphics.Color.White

@Composable
private fun watermarkSliderColors() = androidx.compose.material3.SliderDefaults.colors(
    activeTrackColor = ApexPalette.NeonPurple,
    inactiveTrackColor = ApexPalette.BorderGlass,
    thumbColor = ApexPalette.NeonPurple
)

@Composable
private fun WatermarkKindChip(
    kind: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clickable(onClick = onClick, role = Role.Button)
            .padding(vertical = 5.dp, horizontal = 9.dp)
            .background(if (selected) ApexPalette.NeonPurple else ApexPalette.BgElevated, RoundedCornerShape(20.dp))
            .border(
                if (selected) 1.dp else 0.5.dp,
                if (selected) ApexPalette.NeonPurple else ApexPalette.BorderGlass,
                RoundedCornerShape(20.dp)
            ),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = kind,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) ColorWhite else ApexPalette.TextPrimary,
            fontWeight = FontWeight.Medium
        )
    }
}

/**
 * Real PNG design thumbnail: draws the actual rendered ApexStudio PNG bitmap
 * (WatermarkPngBitmapStore) that preview and export use. The old fake "Ax"
 * colour box is gone (Prince, 2 Jan 2027).
 */
@Composable
private fun PngDesignThumbnail(
    design: WatermarkPngDesign,
    selected: Boolean,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    val bitmap = remember(design.id) { WatermarkPngBitmapStore.bitmap(context, design) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick, role = Role.Button)
            .border(
                if (selected) 2.dp else 0.5.dp,
                if (selected) ApexPalette.NeonPurple else ApexPalette.BorderGlass,
                RoundedCornerShape(8.dp)
            )
            .background(if (selected) ApexPalette.BgElevated else ApexPalette.BgSurface, RoundedCornerShape(8.dp))
            .padding(3.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(26.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(androidx.compose.ui.graphics.Color(0xFF101820)),
            contentAlignment = Alignment.Center
        ) {
            if (bitmap != null && !bitmap.isRecycled) {
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = design.label,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize().padding(1.dp)
                )
            }
        }
        Text(
            text = design.label + if (selected) " ✓" else "",
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) ColorWhite else ApexPalette.TextPrimary,
            fontSize = 8.sp,
            maxLines = 1
        )
    }
}

@Composable
private fun controlRow(
    label: String,
    value: String,
    slider: @Composable RowScope.() -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = ApexPalette.TextPrimary,
            modifier = Modifier.width(64.dp)
        )
        slider()
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.labelSmall,
            color = ApexPalette.TextSecondary,
            modifier = Modifier.width(72.dp),
            maxLines = 1
        )
    }
}

private fun markFor(position: String): String = when (position) {
    WatermarkPosition.TOP_LEFT -> "↖"
    WatermarkPosition.TOP_RIGHT -> "↗"
    WatermarkPosition.BOTTOM_LEFT -> "↙"
    WatermarkPosition.BOTTOM_RIGHT -> "↘"
    WatermarkPosition.CENTRE -> "⌕"
    else -> "•"
}

/**
 * Real-bitmap preview of one watermark inside a frame mock (kept for callers
 * that render the mock outside the live preview).
 */
@Composable
fun WatermarkPreview(
    settings: WatermarkSettings,
    design: WatermarkPngDesign?,
    modifier: Modifier = Modifier
) {
    val clean = settings.sanitized()
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(120.dp)
            .background(androidx.compose.ui.graphics.Color(0xFF111B23), RoundedCornerShape(10.dp))
            .clip(RoundedCornerShape(10.dp))
    ) {
        WatermarkLayerPreview(clean, Modifier.fillMaxSize())
    }
}

/**
 * Live preview overlay for the ApexStudio watermark. Draws the SAME rendered
 * PNG design bitmap, at the SAME normalised box geometry, position, opacity and
 * animation state the export bakes ([WatermarkLayout.imageBox/origin/frameState]).
 * The old overlay drew a tiny purple placeholder box with an emoji, which is
 * why the PNG design never matched the exported output (Prince, 2 Jan 2027).
 */
@Composable
fun UserWatermarkPreviewOverlay(
    state: EditorState,
    modifier: Modifier = Modifier
) {
    val project = state.project ?: return
    WatermarkLayerPreview(project.watermark, modifier)
}

/** Draws one watermark layer over the current bounds; shared by editor and export previews. */
@Composable
fun WatermarkLayerPreview(
    rawSettings: WatermarkSettings,
    modifier: Modifier = Modifier
) {
    val settings = rawSettings.sanitized()
    if (!settings.enabled || settings.presetId == WATERMARK_NONE_ID) return
    val context = LocalContext.current
    val design = settings.selectedPngDesign()
    val bitmap by produceState<android.graphics.Bitmap?>(
        initialValue = null,
        settings.kind, settings.pngDesignId, settings.customPngUri
    ) {
        value = withContext(Dispatchers.IO) {
            when (settings.kind) {
                WatermarkKind.CUSTOM -> decodeWatermarkPreviewBitmap(context, settings.customPngUri)
                else -> design?.let { WatermarkPngBitmapStore.bitmap(context, it) }
            }
        }
    }

    val currentAnim = remember(settings.animation) { WatermarkLayout.animationOf(settings) }
    var nowMs by remember { mutableLongStateOf(android.os.SystemClock.uptimeMillis()) }
    LaunchedEffect(currentAnim, settings.enabled) {
        if (currentAnim == WatermarkAnimation.NONE) return@LaunchedEffect
        while (true) {
            nowMs = android.os.SystemClock.uptimeMillis()
            delay(16L)
        }
    }
    val frame = WatermarkLayout.frameState(
        settings, if (currentAnim == WatermarkAnimation.NONE) 0L else nowMs
    )

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val frameW = maxWidth.value
        val frameH = maxHeight.value
        if (frameW <= 0f || frameH <= 0f) return@BoxWithConstraints
        val bmp = bitmap
        if (settings.isImageKind() && bmp != null && !bmp.isRecycled && bmp.width > 0) {
            val aspect = bmp.width.toFloat() / bmp.height.coerceAtLeast(1).toFloat()
            val (bw, bh) = WatermarkLayout.imageBox(settings.size, aspect)
            val (ox, oy) = WatermarkLayout.origin(settings.position, settings.padding, bw, bh)
            val wDp = (bw * frameW).coerceAtLeast(1f)
            val hDp = (bh * frameH).coerceAtLeast(1f)
            val cx = (ox + bw / 2f + frame.translateX) * frameW
            val cy = (oy + bh / 2f) * frameH
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = "ApexStudio watermark",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .offset(x = (cx - wDp / 2f).dp, y = (cy - hDp / 2f).dp)
                    .size(wDp.dp, hDp.dp)
                    .graphicsLayer {
                        alpha = frame.alpha.coerceIn(0f, 1f)
                        scaleX = frame.scale
                        scaleY = frame.scale
                    }
            )
        } else {
            // Text watermark (legacy Text kind), same normalised placement.
            val bw = WatermarkLayout.baseBox(settings.size)
            val bh = bw * 0.35f
            val (ox, oy) = WatermarkLayout.origin(settings.position, settings.padding, bw, bh)
            Text(
                text = settings.text.ifEmpty { "ApexStudio" },
                color = androidx.compose.ui.graphics.Color.White.copy(alpha = frame.alpha.coerceIn(0f, 1f)),
                fontSize = (bh * frameH * 0.85f).coerceIn(8f, 48f).sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                modifier = Modifier
                    .offset(x = ((ox + frame.translateX) * frameW).dp, y = (oy * frameH).dp)
                    .graphicsLayer {
                        scaleX = frame.scale
                        scaleY = frame.scale
                    }
            )
        }
    }
}

private fun decodeWatermarkPreviewBitmap(
    context: android.content.Context,
    uri: String?
): android.graphics.Bitmap? {
    if (uri.isNullOrBlank()) return null
    return try {
        val parsed = android.net.Uri.parse(uri)
        when {
            uri.startsWith("/") -> android.graphics.BitmapFactory.decodeFile(uri)
            parsed.scheme == "file" -> android.graphics.BitmapFactory.decodeFile(parsed.path)
            else -> context.contentResolver.openInputStream(parsed)
                ?.use { android.graphics.BitmapFactory.decodeStream(it) }
        }
    } catch (e: Exception) {
        null
    }
}

/** Watermark bottom-sheet overlay, opened from the editor toolbar. */
@Composable
fun WatermarkPanelOverlay(state: EditorState, vm: EditorViewModel) {
    if (!state.watermarkPanelOpen) return
    WatermarkPanel(
        state = state,
        vm = vm,
        onClose = { vm.closeWatermarkPanel() }
    )
}
