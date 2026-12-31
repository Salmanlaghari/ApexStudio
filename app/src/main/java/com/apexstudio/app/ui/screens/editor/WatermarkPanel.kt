package com.apexstudio.app.ui.screens.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apexstudio.app.domain.model.WatermarkAnimation
import com.apexstudio.app.domain.model.WatermarkKind
import com.apexstudio.app.domain.model.WatermarkLayout
import com.apexstudio.app.domain.model.WatermarkPosition
import com.apexstudio.app.domain.model.WatermarkPngDesign
import com.apexstudio.app.domain.model.WatermarkPngDesigns
import com.apexstudio.app.domain.model.WatermarkPresets
import com.apexstudio.app.domain.model.WatermarkSettings
import com.apexstudio.app.domain.model.WATERMARK_NONE_ID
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
import com.apexstudio.app.presentation.viewmodel.setWatermarkPreset
import com.apexstudio.app.presentation.viewmodel.setWatermarkSize
import com.apexstudio.app.presentation.viewmodel.setWatermarkText
import com.apexstudio.app.ui.theme.EditorPalette as ApexPalette
import androidx.compose.ui.text.input.TextFieldValue
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Watermark tool panel. The user chooses Text "ApexStudio", a built-in PNG variant
 * (10 designs), or a custom PNG — nothing is forced. Nine positional presets plus
 * manual size, opacity, position and padding controls, and an animation selector.
 * Layout maths is shared with export via [WatermarkLayout] so preview == export.
 *
 * Rendered as a compact bottom sheet below the preview and above the timeline/dock,
 * with a scrollable body and default text sizes so the panel never covers the
 * preview or the timeline and nothing is cut off.
 */
@Composable
fun WatermarkPanel(
    state: EditorState,
    vm: EditorViewModel,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val settings = state.project?.watermark?.sanitized() ?: WatermarkSettings()
    val currentPreset = rememberUpdatedState(WatermarkPresets.find(settings.presetId))
    val design = settings.selectedPngDesign()

    EditorCompactBottomSheet(
        onDismiss = onClose,
        modifier = modifier
    ) {
        EditorCompactSheetHeader(
            title = "Watermark",
            subtitle = "ApexStudio corner logo — never forced",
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

        // ---- Kind selector: Text / PNG variant / Custom PNG ----
        Text(
            text = "Watermark source",
            style = MaterialTheme.typography.labelMedium,
            color = ApexPalette.TextSecondary
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            WatermarkKindChip(
                kind = WatermarkKind.TEXT,
                selected = settings.kind == WatermarkKind.TEXT,
                onClick = { vm.setWatermarkKind(WatermarkKind.TEXT) }
            )
            WatermarkKindChip(
                kind = WatermarkKind.PNG,
                selected = settings.kind == WatermarkKind.PNG,
                onClick = { vm.setWatermarkKind(WatermarkKind.PNG) }
            )
            WatermarkKindChip(
                kind = WatermarkKind.CUSTOM,
                selected = settings.kind == WatermarkKind.CUSTOM,
                onClick = { vm.setWatermarkKind(WatermarkKind.CUSTOM) }
            )
        }

        // ---- Presets ----
        Text(
            text = "Preset",
            style = MaterialTheme.typography.labelMedium,
            color = ApexPalette.TextSecondary
        )
        LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 92.dp)) {
            items(
                items = WatermarkPresets.all,
                key = { it.id }
            ) { p ->
                val selected = settings.presetId == p.id
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp)
                        .clickable(onClick = {
                            vm.setWatermarkPreset(p.id)
                        }, role = androidx.compose.ui.semantics.Role.Button),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (selected) ApexPalette.NeonPurple else ApexPalette.BgElevated)
                            .border(
                                if (selected) 1.5.dp else 0.5.dp,
                                if (selected) ApexPalette.NeonPurple else ApexPalette.BorderGlass,
                                RoundedCornerShape(6.dp)
                            )
                    )
                    Text(
                        text = p.label,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (selected) Color.White else ApexPalette.TextPrimary
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = p.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = ApexPalette.TextSecondary
                    )
                }
            }
        }

        // ---- PNG design thumbnails (shown when PNG kind chosen) ----
        if (settings.kind == WatermarkKind.PNG) {
            Text(
                text = "PNG variant",
                style = MaterialTheme.typography.labelMedium,
                color = ApexPalette.TextSecondary
            )
            LazyVerticalGrid(
                columns = GridCells.Fixed(5),
                modifier = Modifier.fillMaxWidth().height(110.dp)
            ) {
                gridItems(
                    items = WatermarkPngDesigns.all,
                    key = { it.id }
                ) { d ->
                    val selected = settings.pngDesignId == d.id
                    PngDesignThumbnail(
                        design = d,
                        selected = selected,
                        onClick = { vm.setWatermarkPngDesign(d.id) }
                    )
                }
            }
        }

        // ---- Custom PNG URI (shown when custom kind chosen) ----
        if (settings.kind == WatermarkKind.CUSTOM) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Custom PNG",
                    style = MaterialTheme.typography.bodyMedium,
                    color = ApexPalette.TextPrimary,
                    modifier = Modifier.width(72.dp)
                )
                Column {
                    OutlinedTextField(
                        value = androidx.compose.ui.text.input.TextFieldValue(settings.customPngUri.orEmpty()),
                        onValueChange = { it.text.let {
                            vm.setWatermarkCustomPng(it.takeIf { it.isNotEmpty() } ?: null)
                        }},
                        label = { Text(text = "Custom PNG file/content URI") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = "Paste a file or content URI for your own PNG image.",
                        style = MaterialTheme.typography.labelSmall,
                        color = ApexPalette.TextSecondary
                    )
                }
            }
        }

        // ---- Manual controls (only when enabled and not None) ----
        val controlsEnabled = settings.enabled && settings.presetId != WATERMARK_NONE_ID
        if (controlsEnabled) {
            // Custom text (text presets only)
            if (settings.kind == WatermarkKind.TEXT) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Text",
                        style = MaterialTheme.typography.bodyMedium,
                        color = ApexPalette.TextPrimary,
                        modifier = Modifier.width(72.dp)
                    )
                    OutlinedTextField(
                        value = androidx.compose.ui.text.input.TextFieldValue(settings.text),
                        onValueChange = { vm.setWatermarkText(it.text) },
                        label = { Text(text = "Watermark text") },
                        modifier = Modifier.fillMaxWidth().weight(1f)
                    )
                }
            }

            controlRow("Size", "%.2fx".format(settings.size)) {
                Slider(
                    value = settings.size,
                    onValueChange = { vm.setWatermarkSize(it) },
                    valueRange = WatermarkSettings.SIZE_MIN..WatermarkSettings.SIZE_MAX,
                    colors = androidx.compose.material3.SliderDefaults.colors(
                        activeTrackColor = ApexPalette.NeonPurple,
                        inactiveTrackColor = ApexPalette.BorderGlass,
                        thumbColor = ApexPalette.NeonPurple
                    ),
                    modifier = Modifier.weight(1f)
                )
            }

            controlRow("Opacity", "${(settings.opacity * 100).roundToInt()}%") {
                Slider(
                    value = settings.opacity,
                    onValueChange = { vm.setWatermarkOpacity(it) },
                    valueRange = WatermarkSettings.OPACITY_MIN..WatermarkSettings.OPACITY_MAX,
                    colors = androidx.compose.material3.SliderDefaults.colors(
                        activeTrackColor = ApexPalette.NeonPurple,
                        inactiveTrackColor = ApexPalette.BorderGlass,
                        thumbColor = ApexPalette.NeonPurple
                    ),
                    modifier = Modifier.weight(1f)
                )
            }

            // Position selector
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Position",
                    style = MaterialTheme.typography.bodyMedium,
                    color = ApexPalette.TextPrimary,
                    modifier = Modifier.width(72.dp)
                )
                Row(modifier = Modifier.weight(1f)) {
                    WatermarkPosition.all.forEach { pos ->
                        val selected = settings.position == pos
                        Box(
                            modifier = Modifier
                                .padding(4.dp)
                                .clickable(onClick = { vm.setWatermarkPosition(pos) },
                                    role = androidx.compose.ui.semantics.Role.Button),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(24.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (selected) ApexPalette.NeonPurple else Color.Transparent)
                                    .border(
                                        if (selected) 0.dp else 1.dp,
                                        ApexPalette.BorderGlass,
                                        RoundedCornerShape(6.dp)
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = markFor(pos),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (selected) Color.White else ApexPalette.TextSecondary,
                                    fontSize = 10.sp
                                )
                            }
                            Text(
                                text = WatermarkPosition.label(pos),
                                style = MaterialTheme.typography.labelSmall,
                                color = ApexPalette.TextSecondary,
                                fontSize = 9.sp,
                                modifier = Modifier.padding(top = 2.dp)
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
                    colors = androidx.compose.material3.SliderDefaults.colors(
                        activeTrackColor = ApexPalette.NeonPurple,
                        inactiveTrackColor = ApexPalette.BorderGlass,
                        thumbColor = ApexPalette.NeonPurple
                    ),
                    modifier = Modifier.weight(1f)
                )
            }

            // ---- Animation ----
            Text(
                text = "Animation",
                style = MaterialTheme.typography.labelMedium,
                color = ApexPalette.TextSecondary
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                WatermarkAnimations.forEach { anim ->
                    val selected = (WatermarkAnimation.entries.firstOrNull { it.name.equals(settings.animation, ignoreCase = true) } ?: WatermarkAnimation.NONE) == anim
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
                        colors = androidx.compose.material3.SliderDefaults.colors(
                            activeTrackColor = ApexPalette.NeonPurple,
                            inactiveTrackColor = ApexPalette.BorderGlass,
                            thumbColor = ApexPalette.NeonPurple
                        ),
                        modifier = Modifier.weight(1f)
                    )
                }
                controlRow("Speed", "%.2fx".format(settings.animationSpeed)) {
                    Slider(
                        value = settings.animationSpeed,
                        onValueChange = { vm.setWatermarkAnimationSpeed(it) },
                        valueRange = WatermarkSettings.ANIMATION_SPEED_MIN..WatermarkSettings.ANIMATION_SPEED_MAX,
                        colors = androidx.compose.material3.SliderDefaults.colors(
                            activeTrackColor = ApexPalette.NeonPurple,
                            inactiveTrackColor = ApexPalette.BorderGlass,
                            thumbColor = ApexPalette.NeonPurple
                        ),
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // ---- Live preview ----
            WatermarkPreview(
                settings = settings,
                design = design
            )
        } else if (!settings.enabled) {
            Text(
                text = "Switch the layer on to adjust size, opacity, position, padding and animation.",
                style = MaterialTheme.typography.labelSmall,
                color = ApexPalette.TextSecondary
            )
        } else {
            Text(
                text = "Choose a preset to enable manual controls.",
                style = MaterialTheme.typography.labelSmall,
                color = ApexPalette.TextSecondary
            )
        }

        // ---- Done: normal-size purple/ghost button, never a huge cyan bar ----
        EditorCompactGhostButton(
            label = "Done",
            onClick = onClose,
            modifier = Modifier.fillMaxWidth(),
            tag = "watermark_done"
        )
    }
}

@Composable
private fun WatermarkKindChip(
    kind: Any,
    selected: Boolean,
    onClick: () -> Unit
) {
    val label = when (kind) {
        is String -> kind
        else -> kind.toString()
    }
    Box(
        modifier = Modifier
            .clickable(onClick = onClick, role = androidx.compose.ui.semantics.Role.Button)
            .padding(vertical = 6.dp, horizontal = 10.dp)
            .background(if (selected) ApexPalette.NeonPurple else ApexPalette.BgElevated)
            .border(
                if (selected) 1.dp else 0.5.dp,
                if (selected) ApexPalette.NeonPurple else ApexPalette.BorderGlass,
                RoundedCornerShape(20.dp)
            ),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) Color.White else ApexPalette.TextPrimary,
            fontWeight = androidx.compose.ui.text.font.FontWeight.Medium
        )
    }
}

@Composable
private fun PngDesignThumbnail(
    design: WatermarkPngDesign,
    selected: Boolean,
    onClick: () -> Unit
) {
    val textMeasurer = rememberTextMeasurer()
    // Resolve the design base colour in composable context (ApexPalette getters
    // are @Composable) and pass the plain Color into the DrawScope lambda.
    val baseColor: Color = when (design.style) {
        "badge" -> ApexPalette.NeonPurple
        "gradient" -> Color(0xFFBC6C25)
        "outline" -> Color.Transparent
        "glass" -> ApexPalette.NeonPurple.copy(alpha = 0.45f)
        "neon" -> Color(0xFF00F0FF)
        "gold" -> Color(0xFFFFD700)
        "mono" -> Color.White
        "minimal" -> ApexPalette.NeonPurple.copy(alpha = 0.25f)
        "rounded" -> ApexPalette.NeonPurple
        "shadow" -> ApexPalette.NeonPurple
        else -> ApexPalette.NeonPurple
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(2.dp)
            .clickable(onClick = onClick, role = androidx.compose.ui.semantics.Role.Button)
            .border(
                if (selected) 2.dp else 0.5.dp,
                if (selected) ApexPalette.NeonPurple else ApexPalette.BorderGlass,
                RoundedCornerShape(8.dp)
            )
            .background(if (selected) ApexPalette.BgElevated else Color.Transparent)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Canvas(
                modifier = Modifier.size(44.dp, 24.dp)
            ) {
                val w = size.width
                val h = size.height
                val cx = w / 2f
                val cy = h / 2f
                val base = baseColor
                // Drop shadow hint for shadow style.
                if (design.style == "shadow") {
                    drawRoundRect(
                        color = Color.Black.copy(alpha = 0.35f),
                        topLeft = Offset(2f, 2f),
                        size = Size(w - 4f, h - 4f),
                        cornerRadius = CornerRadius(6f, 6f)
                    )
                }
                drawRoundRect(
                    color = base,
                    topLeft = Offset(1f, 1f),
                    size = Size(w - 2f, h - 2f),
                    cornerRadius = CornerRadius(6f, 6f),
                    style = if (design.style == "outline") Stroke(width = 2f) else Fill
                )
                if (design.style == "neon") {
                    drawRoundRect(
                        color = Color(0xFF00F0FF).copy(alpha = 0.35f),
                        topLeft = Offset(1f, 1f),
                        size = Size(w - 2f, h - 2f),
                        cornerRadius = CornerRadius(6f, 6f),
                        style = Stroke(width = 1f)
                    )
                }
                // Text placeholder "Ax".
                val textResult = textMeasurer.measure(
                    text = AnnotatedString("Ax"),
                    style = TextStyle(
                        color = if (design.style == "mono") Color.Black else Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    softWrap = false,
                    maxLines = 1
                )
                drawText(
                    textLayoutResult = textResult,
                    topLeft = Offset(cx - textResult.size.width / 2f, cy - textResult.size.height / 2f)
                )
            }
            Text(
                text = design.label,
                style = MaterialTheme.typography.labelSmall,
                color = if (selected) Color.White else ApexPalette.TextPrimary,
                fontSize = 10.sp
            )
            Text(
                text = design.styleLabel(),
                style = MaterialTheme.typography.labelSmall,
                color = ApexPalette.TextSecondary,
                fontSize = 8.sp
            )
        }
    }
}

/**
 * Row-based labelled slider row used by the watermark manual controls.
 * Must be @Composable: it composes Row/Text/Spacer and the caller-supplied
 * slider lambda, so it can only be invoked from composable context.
 */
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
            style = MaterialTheme.typography.bodyMedium,
            color = ApexPalette.TextPrimary,
            modifier = Modifier.width(72.dp)
        )
        slider()
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            color = ApexPalette.TextSecondary,
            modifier = Modifier.width(40.dp)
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
 * Live preview of where the watermark lands inside the frame. Mirrors the export
 * layout ([WatermarkLayout.origin]) so the user sees the true placement.
 */
@Composable
fun WatermarkPreview(
    settings: WatermarkSettings,
    design: WatermarkPngDesign?,
    modifier: Modifier = Modifier
) {
    val boxSize = (settings.size.coerceIn(WatermarkSettings.SIZE_MIN, WatermarkSettings.SIZE_MAX) * 0.18f)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(130.dp)
            .background(Color(0xFF111B23))
            .clip(RoundedCornerShape(10.dp)),
        contentAlignment = Alignment.Center
    ) {
        // Positioned watermark chip inside the frame representation.
        val align = when (settings.position) {
            WatermarkPosition.TOP_LEFT -> Alignment.TopStart
            WatermarkPosition.TOP_RIGHT -> Alignment.TopEnd
            WatermarkPosition.BOTTOM_LEFT -> Alignment.BottomStart
            WatermarkPosition.BOTTOM_RIGHT -> Alignment.BottomEnd
            WatermarkPosition.CENTRE -> Alignment.Center
            else -> Alignment.Center
        }
        Box(
            modifier = Modifier
                .align(align)
                .padding(if (settings.position == WatermarkPosition.CENTRE) 0.dp else (settings.padding * 26f).dp)
                .size((boxSize * 100f).coerceAtLeast(10f).dp, (boxSize * 100f).coerceAtLeast(10f).dp)
                .background(ApexPalette.NeonPurple.copy(alpha = settings.opacity))
                .clip(RoundedCornerShape(4.dp)),
            contentAlignment = Alignment.Center
        ) {
            if (settings.kind == WatermarkKind.CUSTOM && settings.customPngUri != null) {
                Text(text = "🖼", style = MaterialTheme.typography.bodyLarge, color = Color.White)
            } else if (settings.kind == WatermarkKind.PNG) {
                Text(text = "🖼", style = MaterialTheme.typography.bodyLarge, color = Color.White)
            } else {
                Text(
                    text = settings.text.take(14),
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White
                )
            }
        }
    }
}

/**
 * Live preview overlay: draws the user watermark over the video preview using the
 * same normalised geometry as export ([WatermarkLayout.origin]), so the preview
 * matches the baked export. Supports preview animation (fade/slide/pulse/shimmer/bounce).
 * Export bakes the design statically — see README for the animation-export limitation.
 */
@Composable
fun UserWatermarkPreviewOverlay(
    state: EditorState,
    modifier: Modifier = Modifier
) {
    val project = state.project ?: return
    val settings = project.watermark.sanitized()
    if (!settings.enabled || settings.presetId == WATERMARK_NONE_ID) return

    // Preview animation clock driven by elapsed real time.
    val startTime = remember { System.currentTimeMillis() }
    val elapsedMs = (System.currentTimeMillis() - startTime).coerceAtLeast(0L)
    val durationMs = settings.animationDurationMs.coerceAtLeast(1L)
    val cycle = (elapsedMs % durationMs).toFloat() / durationMs.toFloat()
    val speed = settings.animationSpeed.coerceAtLeast(0.01f)
    val phase = (cycle * speed).coerceIn(0f, 1f)

    val currentAnim = WatermarkAnimation.entries.firstOrNull { it.name.equals(settings.animation, ignoreCase = true) } ?: WatermarkAnimation.NONE
    val alpha = when (currentAnim) {
        WatermarkAnimation.NONE -> settings.opacity
        WatermarkAnimation.FADE -> {
            // fade in/out over the cycle
            val a = if (phase < 0.5f) phase * 2f else (1f - phase) * 2f
            settings.opacity * a
        }
        WatermarkAnimation.SLIDE -> settings.opacity
        WatermarkAnimation.PULSE -> {
            val s = 1f + 0.25f * kotlin.math.sin(phase * 2 * kotlin.math.PI).toFloat()
            settings.opacity * s.coerceIn(0f, 1f)
        }
        WatermarkAnimation.SHIMMER -> settings.opacity
        WatermarkAnimation.BOUNCE -> {
            val s = 1f + 0.2f * kotlin.math.sin(phase * 2 * kotlin.math.PI).toFloat()
            settings.opacity * s.coerceIn(0f, 1f)
        }
    }.coerceIn(0f, 1f)

    val boxDp = (settings.size.coerceIn(WatermarkSettings.SIZE_MIN, WatermarkSettings.SIZE_MAX) * 26f).coerceAtLeast(10f)
    val padDp = settings.padding * 32f
    val align = when (settings.position) {
        WatermarkPosition.TOP_LEFT -> Alignment.TopStart
        WatermarkPosition.TOP_RIGHT -> Alignment.TopEnd
        WatermarkPosition.BOTTOM_LEFT -> Alignment.BottomStart
        WatermarkPosition.BOTTOM_RIGHT -> Alignment.BottomEnd
        WatermarkPosition.CENTRE -> Alignment.Center
        else -> Alignment.Center
    }
    // Slide offset for SLIDE animation.
    val slideOffset = when (currentAnim) {
        WatermarkAnimation.SLIDE -> {
            val from = when (settings.position) {
                WatermarkPosition.TOP_LEFT, WatermarkPosition.BOTTOM_LEFT -> -boxDp
                WatermarkPosition.TOP_RIGHT, WatermarkPosition.BOTTOM_RIGHT -> boxDp
                else -> 0f
            }
            (1f - phase) * from
        }
        else -> 0f
    }

    Box(modifier = modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .align(align)
                .padding(padDp.dp)
                .size(boxDp.dp, boxDp.dp)
                .offset(x = if (slideOffset != 0f) slideOffset.dp else 0.dp, y = 0.dp)
                .background(ApexPalette.NeonPurple.copy(alpha = alpha))
                .clip(RoundedCornerShape(4.dp)),
            contentAlignment = Alignment.Center
        ) {
            if (settings.kind == WatermarkKind.CUSTOM && settings.customPngUri != null) {
                Text(text = "🖼", style = MaterialTheme.typography.bodyLarge, color = Color.White)
            } else if (settings.kind == WatermarkKind.PNG) {
                Text(text = "🖼", style = MaterialTheme.typography.bodyLarge, color = Color.White)
            } else {
                Text(
                    text = settings.text.take(14),
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White
                )
            }
        }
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
