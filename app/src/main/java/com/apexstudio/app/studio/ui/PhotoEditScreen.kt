package com.apexstudio.app.studio.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CompareArrows
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.FilterBAndW
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.offset
import coil.compose.AsyncImage
import com.apexstudio.app.R
import com.apexstudio.app.studio.state.CropRatio
import com.apexstudio.app.studio.state.PhotoAdjustments
import com.apexstudio.app.studio.state.PhotoFilterPreset
import com.apexstudio.app.studio.state.StudioUiState
import com.apexstudio.app.studio.state.StudioViewModel
import com.apexstudio.app.studio.state.buildPhotoColorMatrix
import com.apexstudio.app.studio.state.buildPresetColorMatrix
import com.apexstudio.app.studio.theme.BodyFontFamily
import com.apexstudio.app.studio.theme.DisplayFontFamily
import com.apexstudio.app.studio.theme.MonoFontFamily
import com.apexstudio.app.studio.theme.StudioColors
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Interactive Photo Edit screen:
 * - Large photo canvas with draggable Before/After split slider & crop ratio frame
 * - Adjustment sliders (Brightness, Contrast, Saturation, Warmth, Sharpness, Vignette)
 * - Preset filter thumbnails (Original, Vivid, Mono, Sunset, Film, Cool)
 * - Crop ratio selector (1:1, 4:5, 9:16, 16:9) and Save / Reset actions
 */
@Composable
fun PhotoEditScreen(
    state: StudioUiState,
    vm: StudioViewModel,
    modifier: Modifier = Modifier,
) {
    val adj = state.photoAdjustments

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(StudioColors.Background)
            .padding(12.dp),
    ) {
        val wideLayout = maxWidth >= 720.dp

        if (wideLayout) {
            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                PhotoCanvasPane(
                    adj = adj,
                    onSplitChange = vm::setPhotoSplit,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                )
                PhotoAdjustmentPanel(
                    adj = adj,
                    vm = vm,
                    modifier = Modifier
                        .width(330.dp)
                        .fillMaxHeight(),
                )
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                PhotoCanvasPane(
                    adj = adj,
                    onSplitChange = vm::setPhotoSplit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(360.dp),
                )
                PhotoAdjustmentPanel(
                    adj = adj,
                    vm = vm,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun PhotoCanvasPane(
    adj: PhotoAdjustments,
    onSplitChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val photoRes = R.drawable.img_mountain_lake
    val isInspection = LocalInspectionMode.current
    val afterMatrix = remember(
        adj.brightness,
        adj.contrast,
        adj.saturation,
        adj.warmth,
        adj.sharpness,
        adj.filter,
    ) {
        buildPhotoColorMatrix(adj)
    }
    var canvasWidthPx by remember { mutableFloatStateOf(1f) }
    val density = LocalDensity.current

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(StudioColors.Panel)
            .border(1.dp, StudioColors.Border, RoundedCornerShape(18.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Canvas header bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(StudioColors.Cyan),
                )
                Text(
                    text = "Mountain Lake · ${adj.cropRatio.label}",
                    fontFamily = DisplayFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp,
                    color = StudioColors.TextPrimary,
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(StudioColors.InputBg)
                    .border(1.dp, StudioColors.Border, RoundedCornerShape(999.dp))
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.CompareArrows,
                    contentDescription = "Drag to compare before and after",
                    tint = StudioColors.Cyan,
                    modifier = Modifier.size(14.dp),
                )
                Text(
                    text = "Drag to compare · ${(adj.splitFraction * 100).roundToInt()}%",
                    fontFamily = MonoFontFamily,
                    fontSize = 10.5.sp,
                    color = StudioColors.TextSecondary,
                )
            }
        }

        // Photo stage
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .aspectRatio(adj.cropRatio.ratio, matchHeightConstraintsFirst = true)
                    .clip(RoundedCornerShape(14.dp))
                    .background(StudioColors.InputBg)
                    .border(1.dp, StudioColors.BorderStrong, RoundedCornerShape(14.dp))
                    .onSizeChanged { size ->
                        canvasWidthPx = size.width.toFloat().coerceAtLeast(1f)
                    }
                    .pointerInput(Unit) {
                        detectTapGestures { offset ->
                            onSplitChange(offset.x / canvasWidthPx)
                        }
                    }
                    .pointerInput(Unit) {
                        detectHorizontalDragGestures { change, _ ->
                            change.consume()
                            onSplitChange(change.position.x / canvasWidthPx)
                        }
                    }
                    .semantics { contentDescription = "Before and after photo comparison canvas" }
                    .testTag("photo_compare_canvas"),
            ) {
                // Base layer: Edited AFTER image (right side visible)
                AsyncImage(
                    model = photoRes,
                    contentDescription = "Edited photo after adjustments",
                    placeholder = if (isInspection) painterResource(photoRes) else null,
                    error = painterResource(photoRes),
                    contentScale = ContentScale.Crop,
                    colorFilter = ColorFilter.colorMatrix(afterMatrix),
                    modifier = Modifier.fillMaxSize(),
                )

                // Radial vignette overlay on edited side only
                if (adj.vignette > 0.01f) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .drawWithContent {
                                drawContent()
                                val radius = max(size.width, size.height) * 0.72f
                                drawRect(
                                    brush = Brush.radialGradient(
                                        colors = listOf(
                                            Color.Transparent,
                                            Color.Black.copy(alpha = (adj.vignette * 0.78f).coerceIn(0f, 0.85f)),
                                        ),
                                        center = Offset(size.width / 2f, size.height / 2f),
                                        radius = radius,
                                    ),
                                )
                            },
                    )
                }

                // Top clipped layer: Untouched BEFORE original (left side visible)
                AsyncImage(
                    model = photoRes,
                    contentDescription = "Original photo before adjustments",
                    placeholder = if (isInspection) painterResource(photoRes) else null,
                    error = painterResource(photoRes),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .drawWithContent {
                            clipRect(right = size.width * adj.splitFraction) {
                                this@drawWithContent.drawContent()
                            }
                        },
                )

                // BEFORE badge (bottom-left)
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(10.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .background(Color.Black.copy(alpha = 0.65f))
                        .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(7.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = "BEFORE",
                        fontFamily = MonoFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 10.sp,
                        color = Color.White,
                    )
                }

                // AFTER badge (bottom-right)
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(10.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .background(StudioColors.VioletSoft.copy(alpha = 0.82f))
                        .border(1.dp, StudioColors.Cyan.copy(alpha = 0.65f), RoundedCornerShape(7.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = "AFTER",
                        fontFamily = MonoFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 10.sp,
                        color = Color.White,
                    )
                }

                // Vertical comparison divider + draggable handle
                val dividerX = (canvasWidthPx * adj.splitFraction).roundToInt()
                val dividerHalfWidthPx = with(density) { 1.dp.roundToPx() }
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .width(2.dp)
                        .offset { IntOffset(x = dividerX - dividerHalfWidthPx, y = 0) }
                        .background(Color.White.copy(alpha = 0.92f)),
                )

                val handleSizePx = with(density) { 34.dp.roundToPx() }
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .offset { IntOffset(x = dividerX - handleSizePx / 2, y = 0) }
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(StudioColors.Panel.copy(alpha = 0.94f))
                        .border(2.dp, StudioColors.Cyan, CircleShape)
                        .testTag("photo_split_handle"),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CompareArrows,
                        contentDescription = "Before and after slider handle",
                        tint = StudioColors.Cyan,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun PhotoAdjustmentPanel(
    adj: PhotoAdjustments,
    vm: StudioViewModel,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(StudioColors.Panel)
            .border(1.dp, StudioColors.Border, RoundedCornerShape(18.dp))
            .padding(14.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Section: Adjustments
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Tune,
                    contentDescription = "Adjustments",
                    tint = StudioColors.Cyan,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = "Adjustments",
                    fontFamily = DisplayFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 15.sp,
                    color = StudioColors.TextPrimary,
                )
            }
            AnimatedVisibility(visible = adj.savedAtLabel != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(StudioColors.Emerald.copy(alpha = 0.16f))
                        .border(1.dp, StudioColors.Emerald.copy(alpha = 0.5f), RoundedCornerShape(999.dp))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                        .testTag("photo_saved_badge"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = "Saved",
                        tint = StudioColors.Emerald,
                        modifier = Modifier.size(12.dp),
                    )
                    Text(
                        text = adj.savedAtLabel.orEmpty(),
                        fontFamily = MonoFontFamily,
                        fontSize = 10.sp,
                        color = StudioColors.Emerald,
                    )
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            StudioSlider(
                label = "Brightness",
                value = adj.brightness,
                range = -1f..1f,
                valueLabel = formatSignedPercent(adj.brightness),
                testTag = "photo_slider_brightness",
                onValueChange = { v -> vm.updatePhotoAdjustments { it.copy(brightness = v) } },
            )
            StudioSlider(
                label = "Contrast",
                value = adj.contrast,
                range = -1f..1f,
                valueLabel = formatSignedPercent(adj.contrast),
                testTag = "photo_slider_contrast",
                onValueChange = { v -> vm.updatePhotoAdjustments { it.copy(contrast = v) } },
            )
            StudioSlider(
                label = "Saturation",
                value = adj.saturation,
                range = -1f..1f,
                valueLabel = formatSignedPercent(adj.saturation),
                testTag = "photo_slider_saturation",
                onValueChange = { v -> vm.updatePhotoAdjustments { it.copy(saturation = v) } },
            )
            StudioSlider(
                label = "Warmth",
                value = adj.warmth,
                range = -1f..1f,
                valueLabel = formatSignedPercent(adj.warmth),
                testTag = "photo_slider_warmth",
                onValueChange = { v -> vm.updatePhotoAdjustments { it.copy(warmth = v) } },
            )
            StudioSlider(
                label = "Sharpness",
                value = adj.sharpness,
                range = 0f..1f,
                valueLabel = "${(adj.sharpness * 100).roundToInt()}%",
                testTag = "photo_slider_sharpness",
                onValueChange = { v -> vm.updatePhotoAdjustments { it.copy(sharpness = v) } },
            )
            StudioSlider(
                label = "Vignette",
                value = adj.vignette,
                range = 0f..1f,
                valueLabel = "${(adj.vignette * 100).roundToInt()}%",
                testTag = "photo_slider_vignette",
                onValueChange = { v -> vm.updatePhotoAdjustments { it.copy(vignette = v) } },
            )
        }

        // Section: Filters row
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.FilterBAndW,
                    contentDescription = "Filters",
                    tint = StudioColors.Violet,
                    modifier = Modifier.size(17.dp),
                )
                Text(
                    text = "Filters",
                    fontFamily = DisplayFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp,
                    color = StudioColors.TextPrimary,
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                PhotoFilterPreset.entries.forEach { preset ->
                    FilterThumbnailItem(
                        preset = preset,
                        selected = adj.filter == preset,
                        onClick = { vm.updatePhotoAdjustments { it.copy(filter = preset) } },
                    )
                }
            }
        }

        // Section: Crop Ratio buttons
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Crop,
                    contentDescription = "Crop ratio",
                    tint = StudioColors.Cyan,
                    modifier = Modifier.size(17.dp),
                )
                Text(
                    text = "Crop Ratio",
                    fontFamily = DisplayFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp,
                    color = StudioColors.TextPrimary,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                CropRatio.entries.forEach { ratio ->
                    val active = adj.cropRatio == ratio
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                if (active) StudioColors.VioletSoft.copy(alpha = 0.24f)
                                else StudioColors.InputBg
                            )
                            .border(
                                width = if (active) 1.5.dp else 1.dp,
                                color = if (active) StudioColors.Cyan else StudioColors.Border,
                                shape = RoundedCornerShape(10.dp),
                            )
                            .clickable { vm.updatePhotoAdjustments { it.copy(cropRatio = ratio) } }
                            .padding(vertical = 10.dp)
                            .testTag("photo_crop_${ratio.label.replace(":", "_")}"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = ratio.label,
                            fontFamily = MonoFontFamily,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                            fontSize = 12.sp,
                            color = if (active) StudioColors.Cyan else StudioColors.TextPrimary,
                        )
                    }
                }
            }
        }

        // Save & Reset actions
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutlinedButton(
                onClick = vm::resetPhotoEdit,
                enabled = !adj.isDefault || adj.savedAtLabel != null,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = StudioColors.TextPrimary,
                    disabledContentColor = StudioColors.TextMuted,
                ),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("photo_reset_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = "Reset adjustments",
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Reset",
                    fontFamily = BodyFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp,
                )
            }

            Box(
                modifier = Modifier
                    .weight(1.25f)
                    .height(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(StudioColors.AccentGradient)
                    .clickable(onClick = vm::savePhotoEdit)
                    .testTag("photo_save_button"),
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Save,
                        contentDescription = "Save photo",
                        tint = StudioColors.Background,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = "Save",
                        fontFamily = DisplayFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = StudioColors.Background,
                    )
                }
            }
        }
    }
}

@Composable
private fun FilterThumbnailItem(
    preset: PhotoFilterPreset,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val isInspection = LocalInspectionMode.current
    val matrix = remember(preset) { buildPresetColorMatrix(preset) }
    val thumbRes = R.drawable.img_mountain_lake

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .width(66.dp)
            .clip(RoundedCornerShape(11.dp))
            .clickable(onClick = onClick)
            .padding(2.dp)
            .testTag("photo_filter_${preset.name.lowercase()}"),
    ) {
        Box(
            modifier = Modifier
                .size(58.dp)
                .clip(RoundedCornerShape(10.dp))
                .border(
                    width = if (selected) 2.dp else 1.dp,
                    color = if (selected) StudioColors.Cyan else StudioColors.Border,
                    shape = RoundedCornerShape(10.dp),
                ),
        ) {
            AsyncImage(
                model = thumbRes,
                contentDescription = "${preset.label} filter preset",
                placeholder = if (isInspection) painterResource(thumbRes) else null,
                error = painterResource(thumbRes),
                contentScale = ContentScale.Crop,
                colorFilter = ColorFilter.colorMatrix(matrix),
                modifier = Modifier.fillMaxSize(),
            )
            if (selected) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp)
                        .size(16.dp)
                        .clip(CircleShape)
                        .background(StudioColors.Cyan),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = "Selected filter",
                        tint = StudioColors.Background,
                        modifier = Modifier.size(11.dp),
                    )
                }
            }
        }
        Text(
            text = preset.label,
            fontFamily = BodyFontFamily,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            fontSize = 11.sp,
            color = if (selected) StudioColors.Cyan else StudioColors.TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private fun formatSignedPercent(value: Float): String {
    val pct = (value * 100f).roundToInt()
    return if (pct > 0) "+$pct%" else "$pct%"
}
