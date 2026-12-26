package com.apexstudio.app.ui.screens.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Compare
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apexstudio.app.data.magic.MagicEnhanceCatalog
import com.apexstudio.app.data.magic.MagicEnhanceConfig
import com.apexstudio.app.data.magic.MagicPreset
import com.apexstudio.app.data.magic.MagicStudioDesign
import com.apexstudio.app.ui.theme.ApexPalette
import kotlin.math.roundToInt

/**
 * Magic Studio bottom sheet: Real HDR tone mapping, pixel-to-pixel edge-preserving
 * denoising, HD unsharp sharpening, 14 curated premium color grades, Before/After
 * compare toggle, and target export FPS selector (30 / 60 / 90 / 120 fps).
 */
@Composable
fun MagicPanel(
    config: MagicEnhanceConfig,
    compareMode: Boolean,
    design: MagicStudioDesign = MagicStudioDesign.TABLE,
    onDesignChange: (MagicStudioDesign) -> Unit = {},
    onSelectPreset: (MagicPreset) -> Unit,
    onUpdateConfig: (MagicEnhanceConfig) -> Unit,
    onUpdateConfigFinished: (MagicEnhanceConfig) -> Unit = {},
    onSelectTargetFps: (Int) -> Unit,
    onToggleCompare: () -> Unit,
    onReset: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activePreset = MagicEnhanceCatalog.byId(config.presetId)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(max = 520.dp)
            .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
            .background(ApexPalette.BgSurface)
            .border(1.dp, ApexPalette.BorderGlass, RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
            .navigationBarsPadding()
            .imePadding()
            .padding(top = 10.dp, start = 14.dp, end = 14.dp, bottom = 12.dp)
            .testTag("magic_panel_sheet")
    ) {
        Box(
            modifier = Modifier
                .width(40.dp)
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(Color.White.copy(alpha = 0.25f))
                .align(Alignment.CenterHorizontally)
        )
        Spacer(Modifier.height(8.dp))

        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.AutoFixHigh,
                contentDescription = null,
                tint = ApexPalette.NeonCyan,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                // Title on its own line and badge below it: beside the
                // four header icon buttons the badge was squeezed into
                // vertical letters (Prince, 26 Dec 2026).
                Text(
                    text = "Magic ApexStudio",
                    color = Color.White,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = activePreset?.subtitle ?: "Pixel-level denoise, HD sharpen & HDR grade",
                    color = ApexPalette.TextSecondary,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(3.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(ApexPalette.NeonCyan.copy(alpha = 0.16f))
                        .border(0.5.dp, ApexPalette.NeonCyan.copy(alpha = 0.6f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 6.dp, vertical = 1.dp)
                ) {
                    Text(
                        text = "HDR • CLEAN • ${config.targetFps} FPS",
                        color = ApexPalette.NeonCyan,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
            IconButton(
                onClick = onToggleCompare,
                modifier = Modifier.testTag("magic_compare_toggle")
            ) {
                Icon(
                    imageVector = Icons.Default.Compare,
                    contentDescription = "Compare before and after",
                    tint = if (compareMode) ApexPalette.NeonCyan else ApexPalette.TextSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }
            IconButton(
                onClick = onReset,
                modifier = Modifier.testTag("magic_reset_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = "Reset Magic ApexStudio",
                    tint = ApexPalette.TextSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }
            IconButton(
                onClick = {
                    val next = if (design == MagicStudioDesign.CARDS) MagicStudioDesign.TABLE else MagicStudioDesign.CARDS
                    onDesignChange(next)
                },
                modifier = Modifier.testTag("magic_design_toggle")
            ) {
                Icon(
                    imageVector = Icons.Default.AutoFixHigh,
                    contentDescription = "Toggle Magic ApexStudio design",
                    tint = ApexPalette.NeonCyan,
                    modifier = Modifier.size(20.dp)
                )
            }
            IconButton(
                onClick = onClose,
                modifier = Modifier.testTag("magic_close_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Close Magic ApexStudio",
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        // Scrollable controls body
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // 14 Premium Magic Color Grading Presets
            Text(
                text = "PREMIUM MAGIC GRADES",
                color = Color(0xFF94A3B8),
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.8.sp
            )
            if (design == MagicStudioDesign.CARDS) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(vertical = 2.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("magic_preset_strip")
                ) {
                    items(MagicEnhanceCatalog.presets, key = { it.id }) { preset ->
                        val selected = config.enabled && config.presetId == preset.id
                        MagicPresetCard(
                            preset = preset,
                            selected = selected,
                            onClick = { onSelectPreset(preset) }
                        )
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("magic_preset_table"),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MagicEnhanceCatalog.presets.chunked(3).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            row.forEach { preset ->
                                val selected = config.enabled && config.presetId == preset.id
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(Color(0xFF1E2538))
                                        .border(
                                            1.dp,
                                            if (selected) ApexPalette.NeonCyan else ApexPalette.BorderGlass,
                                            RoundedCornerShape(10.dp)
                                        )
                                        .clickable { onSelectPreset(preset) }
                                        .padding(6.dp)
                                        .testTag("magic_preset_${preset.id}")
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Box(
                                            modifier = Modifier
                                                .size(24.dp)
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(Brush.linearGradient(listOf(Color(preset.swatchStartArgb), Color(preset.swatchEndArgb))))
                                        )
                                        Text(
                                            text = preset.name,
                                            color = Color.White,
                                            fontSize = 9.sp,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }

            // Target Smooth FPS & Motion Clarity
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(ApexPalette.BgElevated)
                    .border(1.dp, ApexPalette.BorderGlass, RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Smooth View & Target Export FPS",
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Motion Clarity",
                            color = ApexPalette.TextSecondary,
                            fontSize = 10.sp
                        )
                        Switch(
                            checked = config.motionClarity,
                            onCheckedChange = { checked ->
                                onUpdateConfig(config.copy(enabled = true, motionClarity = checked))
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.Black,
                                checkedTrackColor = ApexPalette.NeonCyan
                            ),
                            modifier = Modifier.testTag("magic_motion_clarity_switch")
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MagicEnhanceCatalog.SUPPORTED_FPS.forEach { fps ->
                        val active = config.targetFps == fps
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (active) ApexPalette.NeonCyan.copy(alpha = 0.22f)
                                    else Color(0xFF1E2538)
                                )
                                .border(
                                    1.dp,
                                    if (active) ApexPalette.NeonCyan else ApexPalette.BorderGlass,
                                    RoundedCornerShape(10.dp)
                                )
                                .clickable { onSelectTargetFps(fps) }
                                .padding(vertical = 8.dp)
                                .testTag("magic_fps_$fps"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "${fps}fps",
                                color = if (active) ApexPalette.NeonCyan else Color(0xFFCBD5E1),
                                fontSize = 11.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    }
                }
                Text(
                    text = "Note: Exports target selected FPS; actual output depends on source video & device hardware encoder.",
                    color = Color(0xFF94A3B8),
                    fontSize = 9.sp,
                    lineHeight = 12.sp
                )
            }

            // Real Pixel-Level GLSL Enhancement Sliders
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(ApexPalette.BgElevated)
                    .border(1.dp, ApexPalette.BorderGlass, RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                MagicSliderRow(
                    label = "Real HDR Tone Map",
                    value = config.hdrStrength,
                    range = 0f..1f,
                    displayValue = "${(config.hdrStrength * 100).roundToInt()}%",
                    testTag = "magic_slider_hdr",
                    onChange = { onUpdateConfig(config.copy(enabled = true, presetId = "custom", hdrStrength = it)) },
                    onChangeFinished = { onUpdateConfigFinished(config.copy(enabled = true, presetId = "custom", hdrStrength = it)) }
                )
                MagicSliderRow(
                    label = "Pixel Clean (Denoise)",
                    value = config.pixelClean,
                    range = 0f..1f,
                    displayValue = "${(config.pixelClean * 100).roundToInt()}%",
                    testTag = "magic_slider_clean",
                    onChange = { onUpdateConfig(config.copy(enabled = true, presetId = "custom", pixelClean = it)) },
                    onChangeFinished = { onUpdateConfigFinished(config.copy(enabled = true, presetId = "custom", pixelClean = it)) }
                )
                MagicSliderRow(
                    label = "HD Edge Sharpen",
                    value = config.sharpness,
                    range = 0f..1f,
                    displayValue = "${(config.sharpness * 100).roundToInt()}%",
                    testTag = "magic_slider_sharpen",
                    onChange = { onUpdateConfig(config.copy(enabled = true, presetId = "custom", sharpness = it)) },
                    onChangeFinished = { onUpdateConfigFinished(config.copy(enabled = true, presetId = "custom", sharpness = it)) }
                )
                MagicSliderRow(
                    label = "Micro-Contrast Clarity",
                    value = config.clarity,
                    range = 0f..1f,
                    displayValue = "${(config.clarity * 100).roundToInt()}%",
                    testTag = "magic_slider_clarity",
                    onChange = { onUpdateConfig(config.copy(enabled = true, presetId = "custom", clarity = it)) },
                    onChangeFinished = { onUpdateConfigFinished(config.copy(enabled = true, presetId = "custom", clarity = it)) }
                )
                MagicSliderRow(
                    label = "Skin-Safe Vibrance",
                    value = config.vibrance,
                    range = 0f..1f,
                    displayValue = "${(config.vibrance * 100).roundToInt()}%",
                    testTag = "magic_slider_vibrance",
                    onChange = { onUpdateConfig(config.copy(enabled = true, presetId = "custom", vibrance = it)) },
                    onChangeFinished = { onUpdateConfigFinished(config.copy(enabled = true, presetId = "custom", vibrance = it)) }
                )
                MagicSliderRow(
                    label = "Shadow Lift",
                    value = config.shadowLift,
                    range = 0f..1f,
                    displayValue = "${(config.shadowLift * 100).roundToInt()}%",
                    testTag = "magic_slider_shadows",
                    onChange = { onUpdateConfig(config.copy(enabled = true, presetId = "custom", shadowLift = it)) },
                    onChangeFinished = { onUpdateConfigFinished(config.copy(enabled = true, presetId = "custom", shadowLift = it)) }
                )
                MagicSliderRow(
                    label = "Highlight Recover",
                    value = config.highlightRecover,
                    range = 0f..1f,
                    displayValue = "${(config.highlightRecover * 100).roundToInt()}%",
                    testTag = "magic_slider_highlights",
                    onChange = { onUpdateConfig(config.copy(enabled = true, presetId = "custom", highlightRecover = it)) },
                    onChangeFinished = { onUpdateConfigFinished(config.copy(enabled = true, presetId = "custom", highlightRecover = it)) }
                )
                MagicSliderRow(
                    label = "Warmth Balance",
                    value = config.warmth,
                    range = -1f..1f,
                    displayValue = "${(config.warmth * 100).roundToInt()}",
                    testTag = "magic_slider_warmth",
                    onChange = { onUpdateConfig(config.copy(enabled = true, presetId = "custom", warmth = it)) },
                    onChangeFinished = { onUpdateConfigFinished(config.copy(enabled = true, presetId = "custom", warmth = it)) }
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        Button(
            onClick = {
                if (!config.enabled) {
                    MagicEnhanceCatalog.presets.firstOrNull()?.let(onSelectPreset)
                }
                onClose()
            },
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = ApexPalette.NeonCyan,
                contentColor = Color.Black
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("magic_done_button")
        ) {
            Icon(Icons.Default.AutoFixHigh, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(
                text = if (config.isActive) "Apply Magic Grade" else "Enable Real HDR Pro",
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun MagicPresetCard(
    preset: MagicPreset,
    selected: Boolean,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .width(92.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(Color(preset.swatchStartArgb), Color(preset.swatchEndArgb))
                )
            )
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) Color.White else Color.White.copy(alpha = 0.22f),
                shape = RoundedCornerShape(12.dp)
            )
            .clickable(onClick = onClick)
            .padding(8.dp)
            .testTag("magic_preset_${preset.id}"),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(5.dp))
                .background(Color.Black.copy(alpha = 0.55f))
                .padding(horizontal = 5.dp, vertical = 2.dp)
        ) {
            Text(
                text = preset.tag,
                color = if (selected) ApexPalette.NeonCyan else Color.White,
                fontSize = 8.sp,
                fontWeight = FontWeight.ExtraBold
            )
        }
        Spacer(Modifier.height(16.dp))
        Text(
            text = preset.name,
            color = Color.White,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 2,
            lineHeight = 12.sp,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun MagicSliderRow(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    displayValue: String,
    testTag: String,
    onChange: (Float) -> Unit,
    onChangeFinished: (Float) -> Unit = {}
) {
    // Slider's finished callback carries no value; committing the
    // captured composition `value` reverted the live preview config
    // to the pre-drag state on release (grades/manual looked dead).
    var latestValue by remember(testTag) { mutableFloatStateOf(value) }
    var dragging by remember(testTag) { mutableStateOf(false) }
    // External changes (preset tap / reset) must not leave a stale
    // commit value behind (Kilo review, PR #606).
    LaunchedEffect(value) { if (!dragging) latestValue = value }
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text = label, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Medium)
            Text(text = displayValue, color = ApexPalette.NeonCyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = { dragging = true; latestValue = it; onChange(it) },
            onValueChangeFinished = { dragging = false; onChangeFinished(latestValue) },
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = ApexPalette.NeonCyan,
                activeTrackColor = ApexPalette.NeonCyan,
                inactiveTrackColor = Color(0xFF26334D)
            ),
            modifier = Modifier
                .height(28.dp)
                .testTag(testTag)
        )
    }
}
