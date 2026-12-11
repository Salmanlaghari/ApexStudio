package com.apexstudio.app.ui.screens.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.BlurOn
import androidx.compose.material.icons.filled.Brightness6
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Compare
import androidx.compose.material.icons.filled.Contrast
import androidx.compose.material.icons.filled.Details
import androidx.compose.material.icons.filled.Exposure
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.FilterVintage
import androidx.compose.material.icons.filled.Gradient
import androidx.compose.material.icons.filled.Hd
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Vignette
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.apexstudio.app.data.filter.LutFilterEngine
import com.apexstudio.app.domain.color.ColourTool
import com.apexstudio.app.domain.color.ColourTools
import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.domain.model.ExportQuality
import com.apexstudio.app.domain.model.ExportResolution
import com.apexstudio.app.domain.model.VideoAdjustments
import com.apexstudio.app.presentation.state.EditorState
import com.apexstudio.app.presentation.viewmodel.COLOUR_TAB_ADJUST
import com.apexstudio.app.presentation.viewmodel.COLOUR_TAB_FILTERS
import com.apexstudio.app.presentation.viewmodel.COLOUR_TAB_PRESETS
import com.apexstudio.app.presentation.viewmodel.COLOUR_TAB_VIDEO_QUALITY
import com.apexstudio.app.presentation.viewmodel.ColourAutoMode
import com.apexstudio.app.presentation.viewmodel.EditorViewModel
import com.apexstudio.app.presentation.viewmodel.addAdjustmentLayer
import com.apexstudio.app.presentation.viewmodel.applyColourAuto
import com.apexstudio.app.presentation.viewmodel.applyColourAutoLive
import com.apexstudio.app.presentation.viewmodel.closeAdjustmentsPanel
import com.apexstudio.app.presentation.viewmodel.effectiveColourAdjustments
import com.apexstudio.app.presentation.viewmodel.resetAllAdjustments
import com.apexstudio.app.presentation.viewmodel.setColourPanelTab
import com.apexstudio.app.presentation.viewmodel.toggleAdjustmentsCompareMode
import com.apexstudio.app.presentation.viewmodel.updateColourAdjustments
import com.apexstudio.app.presentation.viewmodel.updateExport
import com.apexstudio.app.ui.theme.EditorPalette as ApexPalette

/**
 * The one colour panel (round-2, Prince 10 Dec 2026): Presets /
 * Filters / Adjust / Video quality tabs, circular icon tools with a
 * single slider for the selected tool — replacing the scattered
 * Adjust / Filters / LUT / Adjust-Pack sheets as entry points. Every
 * control writes through the existing grade paths (project or
 * adjustment-layer adjustments, overlay gpuFilterConfig, manual LUT,
 * Mega Pack CC apply, Clean HD recipes, export settings), so preview
 * and export stay in parity. Everything here is free/unlocked.
 */
@Composable
fun ColourPanel(
    state: EditorState,
    vm: EditorViewModel,
    filterEngine: LutFilterEngine,
    modifier: Modifier = Modifier
) {
    val adjustments = state.effectiveColourAdjustments()
    val overlayTarget = state.gradeTargetLayerId == null &&
        state.project?.clips?.firstOrNull { it.id == state.selectedClipId }
            ?.type == ClipType.OVERLAY
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
            .background(
                Brush.verticalGradient(
                    listOf(
                        ApexPalette.BgSurface.copy(alpha = 0.98f),
                        ApexPalette.BgBase.copy(alpha = 0.98f)
                    )
                )
            )
            .border(
                1.dp,
                Brush.horizontalGradient(
                    listOf(
                        ApexPalette.NeonCyan.copy(alpha = 0.4f),
                        ApexPalette.NeonAmber.copy(alpha = 0.4f)
                    )
                ),
                RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
            )
            .heightIn(max = 460.dp)
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .testTag("colour_panel")
    ) {
        // Header: title + target + before/after + reset + close
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    "Colour",
                    color = ApexPalette.TextPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    when {
                        state.gradeTargetLayerId != null -> "Adjustment layer"
                        overlayTarget -> "Overlay clip"
                        else -> "Main clip"
                    },
                    color = ApexPalette.TextTertiary,
                    fontSize = 9.sp
                )
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ColourChip(
                    label = if (state.adjustmentsCompareMode) "Before" else "After",
                    selected = state.adjustmentsCompareMode,
                    testTag = "colour_compare_toggle"
                ) { vm.toggleAdjustmentsCompareMode() }
                ColourChip(label = "Reset all", selected = false) {
                    if (overlayTarget) {
                        vm.updateColourAdjustments { VideoAdjustments() }
                    } else {
                        vm.resetAllAdjustments()
                    }
                }
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(ApexPalette.BgElevated)
                        .clickable { vm.closeAdjustmentsPanel() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Default.Close,
                        contentDescription = "Close",
                        tint = ApexPalette.TextSecondary,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))

        // Tabs: Presets · Filters · Adjust · Video quality
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            listOf(
                COLOUR_TAB_PRESETS to "Presets",
                COLOUR_TAB_FILTERS to "Filters",
                COLOUR_TAB_ADJUST to "Adjust",
                COLOUR_TAB_VIDEO_QUALITY to "Video quality"
            ).forEach { (tab, label) ->
                val active = state.colourPanelTab == tab
                Column(
                    modifier = Modifier
                        .clickable { vm.setColourPanelTab(tab) }
                        .padding(bottom = 2.dp)
                        .testTag("colour_tab_$tab"),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        label,
                        color = if (active) ApexPalette.TextPrimary else ApexPalette.TextSecondary,
                        fontSize = 13.sp,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                        maxLines = 1
                    )
                    Spacer(Modifier.height(4.dp))
                    Box(
                        modifier = Modifier
                            .height(2.dp)
                            .width(44.dp)
                            .clip(RoundedCornerShape(1.dp))
                            .background(if (active) ApexPalette.NeonCyan else Color.Transparent)
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))

        // Half-apply: look on one side only, other side original.
        if (!overlayTarget) {
            Text(
                "Half par lagao — doosri side original rahegi",
                color = ApexPalette.TextSecondary, fontSize = 10.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(4.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(
                    0 to "Full", 1 to "Left half", 2 to "Right half",
                    3 to "Top half", 4 to "Bottom half"
                ).forEach { (mode, label) ->
                    item {
                        ColourChip(
                            label = label,
                            selected = adjustments.splitMode == mode,
                            testTag = "colour_split_$mode"
                        ) {
                            vm.updateColourAdjustments { it.copy(splitMode = mode) }
                        }
                    }
                }
            }
            if (adjustments.splitMode != 0) {
                ColourToolSlider(
                    label = "Split jagah",
                    valueText = "%.0f%%".format(adjustments.splitPosition * 100),
                    value = adjustments.splitPosition,
                    range = 0.1f..0.9f,
                    onChange = { v ->
                        vm.updateColourAdjustments { it.copy(splitPosition = v) }
                    },
                    onReset = {
                        vm.updateColourAdjustments { it.copy(splitPosition = 0.5f) }
                    }
                )
                ColourToolSlider(
                    label = "Kinara soft (feather)",
                    valueText = "%.0f%%".format(adjustments.splitFeather * 100),
                    value = adjustments.splitFeather,
                    range = 0f..0.25f,
                    onChange = { v ->
                        vm.updateColourAdjustments { it.copy(splitFeather = v) }
                    },
                    onReset = {
                        vm.updateColourAdjustments { it.copy(splitFeather = 0.05f) }
                    }
                )
            }
            Spacer(Modifier.height(8.dp))
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
        ) {
            when (state.colourPanelTab) {
                COLOUR_TAB_PRESETS -> ColourPresetsTab(state, vm)
                COLOUR_TAB_FILTERS -> ColourFiltersTab(state, vm, filterEngine)
                COLOUR_TAB_VIDEO_QUALITY -> ColourVideoQualityTab(state, vm, adjustments, overlayTarget)
                else -> ColourAdjustTab(state, vm, adjustments, overlayTarget)
            }
            Spacer(Modifier.height(6.dp))
            // Adjustment layers stay reachable from inside the panel.
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    if (state.gradeTargetLayerId != null) {
                        "Grading the selected adjustment layer"
                    } else {
                        "Grade only part of the timeline:"
                    },
                    color = ApexPalette.TextTertiary,
                    fontSize = 10.sp
                )
                ColourChip(label = "+ Adjustment layer", selected = false) {
                    vm.addAdjustmentLayer()
                }
            }
        }
    }
}

@Composable
internal fun ColourChip(
    label: String,
    selected: Boolean,
    testTag: String? = null,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(
                if (selected) ApexPalette.NeonCyan.copy(alpha = 0.22f)
                else ApexPalette.BgElevated
            )
            .border(
                1.dp,
                if (selected) ApexPalette.NeonCyan else ApexPalette.BorderGlass,
                RoundedCornerShape(14.dp)
            )
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 5.dp)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
    ) {
        Text(
            label,
            color = if (selected) ApexPalette.NeonCyan else ApexPalette.TextPrimary,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

/** Circular icon tool with label under it — the panel's core control. */
@Composable
internal fun CircularTool(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    modified: Boolean = false,
    enabled: Boolean = true,
    testTag: String? = null,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(64.dp)
            .clickable(enabled = enabled) { onClick() }
            .padding(vertical = 2.dp)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(
                    when {
                        selected -> ApexPalette.NeonCyan.copy(alpha = 0.25f)
                        else -> ApexPalette.BgElevated
                    }
                )
                .border(
                    1.5.dp,
                    when {
                        selected -> ApexPalette.NeonCyan
                        modified -> ApexPalette.NeonAmber
                        else -> ApexPalette.BorderGlass
                    },
                    CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                icon,
                contentDescription = label,
                tint = when {
                    !enabled -> ApexPalette.TextTertiary
                    selected -> ApexPalette.NeonCyan
                    else -> ApexPalette.TextPrimary
                },
                modifier = Modifier.size(22.dp)
            )
            if (modified && !selected) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(ApexPalette.NeonAmber)
                )
            }
        }
        Spacer(Modifier.height(3.dp))
        Text(
            label,
            color = when {
                !enabled -> ApexPalette.TextTertiary
                selected -> ApexPalette.NeonCyan
                else -> ApexPalette.TextSecondary
            },
            fontSize = 9.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            textAlign = TextAlign.Center,
            maxLines = 2
        )
    }
}

/** The single slider under the selected tool, with per-tool reset. */
@Composable
internal fun ColourToolSlider(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
    onReset: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(ApexPalette.BgBase)
            .border(1.dp, ApexPalette.BorderGlass, RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                label,
                color = ApexPalette.NeonCyan,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.testTag("colour_active_tool")
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(ApexPalette.BgElevated)
                        .clickable { onReset() }
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            Icons.Default.Refresh,
                            contentDescription = null,
                            tint = ApexPalette.TextSecondary,
                            modifier = Modifier.size(11.dp)
                        )
                        Text("Reset", color = ApexPalette.TextSecondary, fontSize = 9.sp)
                    }
                }
                Text(
                    valueText,
                    color = ApexPalette.NeonCyan,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Black
                )
            }
        }
        Slider(
            value = value.coerceIn(range),
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = ApexPalette.NeonCyan,
                activeTrackColor = ApexPalette.NeonCyan,
                inactiveTrackColor = ApexPalette.BgElevated
            ),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

internal fun colourToolIcon(id: String): ImageVector = when (id) {
    "brightness" -> Icons.Default.WbSunny
    "contrast" -> Icons.Default.Contrast
    "saturation" -> Icons.Default.Palette
    "exposure" -> Icons.Default.Exposure
    "temperature" -> Icons.Default.Thermostat
    "tint" -> Icons.Default.WaterDrop
    "vibrance" -> Icons.Default.AutoFixHigh
    "hue" -> Icons.Default.Refresh
    "highlights" -> Icons.Default.LightMode
    "shadows" -> Icons.Default.Brightness6
    "whites" -> Icons.Default.Add
    "blacks" -> Icons.Default.Brightness6
    "lightness" -> Icons.Default.LightMode
    "brilliance" -> Icons.Default.AutoFixHigh
    "hdr" -> Icons.Default.Hd
    "sharpness" -> Icons.Default.Details
    "clarity" -> Icons.Default.HighQuality
    "denoise" -> Icons.Default.BlurOn
    "vignette" -> Icons.Default.Vignette
    "grain" -> Icons.Default.FilterVintage
    "fade" -> Icons.Default.Gradient
    "hsl" -> Icons.Default.Tune
    else -> Icons.Default.Tune
}

internal fun formatToolValue(tool: ColourTool, value: Float): String = when {
    tool.id == "hue" -> "%+.0f°".format(value)
    tool.neutral == 1f -> "%.0f%%".format(value * 100)
    tool.range.start == 0f -> "%.0f%%".format(value * 100)
    else -> "%+.0f".format(value * 100)
}

/* ---------------- Adjust tab: Smart / Customize ---------------- */

@Composable
private fun ColourAdjustTab(
    state: EditorState,
    vm: EditorViewModel,
    adjustments: VideoAdjustments,
    overlayTarget: Boolean
) {
    var smart by remember { mutableStateOf(true) }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ColourChip("Smart", smart, testTag = "colour_adjust_smart") { smart = true }
        ColourChip("Customize", !smart, testTag = "colour_adjust_customize") { smart = false }
    }
    Spacer(Modifier.height(8.dp))
    if (smart) {
        ColourSmartTools(state, vm)
    } else {
        ColourCustomizeTools(state, vm, adjustments, overlayTarget)
    }
}

@Composable
private fun ColourSmartTools(state: EditorState, vm: EditorViewModel) {
    var selected by remember { mutableStateOf("auto_adjust") }
    var strength by remember { mutableFloatStateOf(1f) }
    val clips = state.project?.clips.orEmpty()
    val targetId = state.selectedClipId ?: clips.firstOrNull { it.trackIndex == 0 }?.id
    val referenceCandidates = clips.filter {
        it.id != targetId && it.uri.isNotBlank() &&
            (it.type == ClipType.VIDEO || it.type == ClipType.OVERLAY)
    }
    var referenceId by remember { mutableStateOf<String?>(null) }

    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        item {
            CircularTool(
                "Auto adjust", Icons.Default.AutoFixHigh,
                selected = selected == "auto_adjust",
                testTag = "colour_smart_auto_adjust"
            ) { selected = "auto_adjust" }
        }
        item {
            CircularTool(
                "Colour match", Icons.Default.Compare,
                selected = selected == "colour_match",
                testTag = "colour_smart_colour_match"
            ) { selected = "colour_match" }
        }
        item {
            CircularTool(
                "Colour correction", Icons.Default.Palette,
                selected = selected == "colour_correction",
                testTag = "colour_smart_colour_correction"
            ) { selected = "colour_correction" }
        }
    }
    Spacer(Modifier.height(6.dp))
    when (selected) {
        "colour_correction" -> {
            // The existing correction controls, surfaced here: the core
            // white-balance / tone tools with the same single slider.
            val correctionIds = listOf(
                "temperature", "tint", "exposure", "contrast", "saturation", "hue"
            )
            ColourToolRowWithSlider(
                state = state,
                vm = vm,
                tools = correctionIds.mapNotNull { ColourTools.byId(it) },
                adjustments = state.effectiveColourAdjustments(),
                overlayTarget = state.gradeTargetLayerId == null &&
                    state.project?.clips?.firstOrNull { it.id == state.selectedClipId }
                        ?.type == ClipType.OVERLAY
            )
        }
        "colour_match" -> {
            Text(
                "Match this clip's colour statistics to another clip. " +
                    "Deterministic frame analysis — result stays fully adjustable.",
                color = ApexPalette.TextSecondary, fontSize = 10.sp
            )
            Spacer(Modifier.height(6.dp))
            if (referenceCandidates.isEmpty()) {
                Text(
                    "Add another video clip to match colours from.",
                    color = ApexPalette.TextTertiary, fontSize = 10.sp
                )
            } else {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(referenceCandidates, key = { it.id }) { clip ->
                        ColourChip(
                            label = clip.name.ifBlank { "Clip" },
                            selected = referenceId == clip.id
                        ) { referenceId = clip.id }
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            ColourToolSlider(
                label = "Match strength",
                valueText = "%.0f%%".format(strength * 100),
                value = strength,
                range = 0f..1f,
                onChange = { strength = it; vm.applyColourAutoLive(ColourAutoMode.COLOUR_MATCH, it) },
                onReset = { strength = 1f }
            )
            Spacer(Modifier.height(6.dp))
            ColourApplyButton(
                label = if (state.colourAutoBusy) "Reading frames…" else "Apply colour match",
                enabled = !state.colourAutoBusy && referenceId != null
            ) {
                vm.applyColourAuto(ColourAutoMode.COLOUR_MATCH, strength, referenceId)
            }
        }
        else -> {
            Text(
                "One tap reads this clip's frames and balances exposure, " +
                    "contrast, white balance and saturation. Deterministic — " +
                    "every value stays adjustable in Customize.",
                color = ApexPalette.TextSecondary, fontSize = 10.sp
            )
            Spacer(Modifier.height(6.dp))
            ColourToolSlider(
                label = "Auto adjust strength",
                valueText = "%.0f%%".format(strength * 100),
                value = strength,
                range = 0f..1f,
                onChange = { strength = it; vm.applyColourAutoLive(ColourAutoMode.AUTO_ADJUST, it) },
                onReset = { strength = 1f }
            )
            Spacer(Modifier.height(6.dp))
            ColourApplyButton(
                label = if (state.colourAutoBusy) "Reading frames…" else "Apply auto adjust",
                enabled = !state.colourAutoBusy
            ) {
                vm.applyColourAuto(ColourAutoMode.AUTO_ADJUST, strength)
            }
        }
    }
    state.colourAutoStatus?.let { status ->
        Spacer(Modifier.height(6.dp))
        Text(status, color = ApexPalette.NeonAmber, fontSize = 10.sp)
    }
}

@Composable
internal fun ColourApplyButton(label: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(
                if (enabled) ApexPalette.NeonCyan.copy(alpha = 0.25f)
                else ApexPalette.BgElevated
            )
            .border(
                1.dp,
                if (enabled) ApexPalette.NeonCyan else ApexPalette.BorderGlass,
                RoundedCornerShape(10.dp)
            )
            .clickable(enabled = enabled) { onClick() }
            .padding(vertical = 9.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label,
            color = if (enabled) ApexPalette.NeonCyan else ApexPalette.TextTertiary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun ColourCustomizeTools(
    state: EditorState,
    vm: EditorViewModel,
    adjustments: VideoAdjustments,
    overlayTarget: Boolean
) {
    ColourToolRowWithSlider(
        state = state,
        vm = vm,
        tools = ColourTools.customizeTools,
        adjustments = adjustments,
        overlayTarget = overlayTarget,
        includeHsl = true
    )
}

/**
 * Circular tool row + ONE slider for the selected tool (+ HSL block
 * when the HSL tool is selected). Live preview: every slider move
 * writes through [updateColourAdjustments] immediately.
 */
@Composable
internal fun ColourToolRowWithSlider(
    state: EditorState,
    vm: EditorViewModel,
    tools: List<ColourTool>,
    adjustments: VideoAdjustments,
    overlayTarget: Boolean,
    includeHsl: Boolean = false
) {
    var selectedId by remember(tools) { mutableStateOf(tools.firstOrNull()?.id ?: "brightness") }
    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items(tools, key = { it.id }) { tool ->
            val enabled = !overlayTarget || tool.overlaySupported
            CircularTool(
                label = tool.label,
                icon = colourToolIcon(tool.id),
                selected = selectedId == tool.id,
                modified = tool.isModified(adjustments),
                enabled = enabled,
                testTag = "colour_tool_${tool.id}"
            ) { selectedId = tool.id }
        }
        if (includeHsl) {
            item {
                CircularTool(
                    label = "HSL",
                    icon = colourToolIcon("hsl"),
                    selected = selectedId == "hsl",
                    modified = !adjustments.selectiveHsl.isDefault,
                    enabled = !overlayTarget,
                    testTag = "colour_tool_hsl"
                ) { selectedId = "hsl" }
            }
        }
    }
    Spacer(Modifier.height(6.dp))
    if (selectedId == "hsl" && includeHsl) {
        if (overlayTarget) {
            Text(
                "Selective HSL applies to main-track clips and adjustment layers.",
                color = ApexPalette.TextTertiary, fontSize = 10.sp
            )
        } else {
            SelectiveHslControls(adjustments.selectiveHsl) { update ->
                vm.updateColourAdjustments { current ->
                    current.copy(selectiveHsl = update(current.selectiveHsl))
                }
            }
        }
        return
    }
    val tool = tools.firstOrNull { it.id == selectedId } ?: tools.firstOrNull() ?: return
    if (overlayTarget && !tool.overlaySupported) {
        Text(
            "${tool.label} applies to main-track clips and adjustment layers.",
            color = ApexPalette.TextTertiary, fontSize = 10.sp
        )
        return
    }
    if (tool.id == "hdr") {
        Text(
            "SDR-style tone-map only; it does not create HDR video.",
            color = ApexPalette.TextSecondary, fontSize = 9.sp
        )
        Spacer(Modifier.height(4.dp))
    }
    ColourToolSlider(
        label = tool.label,
        valueText = formatToolValue(tool, tool.get(adjustments)),
        value = tool.get(adjustments),
        range = tool.range,
        onChange = { v -> vm.updateColourAdjustments { tool.set(it, v) } },
        onReset = { vm.updateColourAdjustments { tool.reset(it) } }
    )
}

/* ---------------- Video quality tab ---------------- */

@Composable
private fun ColourVideoQualityTab(
    state: EditorState,
    vm: EditorViewModel,
    adjustments: VideoAdjustments,
    overlayTarget: Boolean
) {
    var selected by remember { mutableStateOf("auto_enhance") }
    var enhanceStrength by remember { mutableFloatStateOf(1f) }
    val exportState by vm.export.collectAsStateWithLifecycle()
    val settings = exportState.settings

    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        item {
            CircularTool(
                "Auto enhance", Icons.Default.AutoFixHigh,
                selected = selected == "auto_enhance",
                testTag = "colour_vq_auto_enhance"
            ) { selected = "auto_enhance" }
        }
        item {
            CircularTool(
                "Enhance quality", Icons.Default.HighQuality,
                selected = selected == "enhance_quality",
                modified = settings.hdVideoEnabled,
                testTag = "colour_vq_enhance_quality"
            ) { selected = "enhance_quality" }
        }
        item {
            CircularTool(
                "Reduce image noise", Icons.Default.BlurOn,
                selected = selected == "reduce_noise",
                modified = adjustments.denoise > 0f,
                testTag = "colour_vq_reduce_noise"
            ) { selected = "reduce_noise" }
        }
        item {
            CircularTool(
                "Auto adjust", Icons.Default.Face,
                selected = selected == "auto_adjust",
                testTag = "colour_vq_auto_adjust"
            ) { selected = "auto_adjust" }
        }
    }
    Spacer(Modifier.height(6.dp))
    when (selected) {
        "enhance_quality" -> {
            Text(
                "HD Video enhance at export: on-device ×3 upscale for " +
                    "sources up to 640×360 (portrait 360×640), up to 5 min " +
                    "and 30 fps, plus a colour lift. Larger or longer " +
                    "sources get the colour lift only — the export tells " +
                    "you which happened.",
                color = ApexPalette.TextSecondary, fontSize = 10.sp
            )
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ColourChip("HD Video on", settings.hdVideoEnabled) {
                    vm.updateExport { it.copy(hdVideoEnabled = true) }
                }
                ColourChip("Off", !settings.hdVideoEnabled) {
                    vm.updateExport { it.copy(hdVideoEnabled = false) }
                }
            }
        }
        "reduce_noise" -> {
            Text(
                if (overlayTarget) {
                    "Noise reduction runs in the main-track grade chain; " +
                        "overlay clips composite through a colour matrix " +
                        "that cannot carry it yet. Select a main clip to use it."
                } else {
                    "Edge-aware noise reduction in the grade chain — " +
                        "identical result in preview and export."
                },
                color = ApexPalette.TextSecondary, fontSize = 10.sp
            )
            Spacer(Modifier.height(6.dp))
            if (!overlayTarget) ColourToolSlider(
                label = "Noise reduction strength",
                valueText = "%.0f%%".format(adjustments.denoise * 100),
                value = adjustments.denoise,
                range = 0f..1f,
                onChange = { v -> vm.updateColourAdjustments { it.copy(denoise = v) } },
                onReset = { vm.updateColourAdjustments { it.copy(denoise = 0f) } }
            )
        }
        "auto_adjust" -> {
            Text(
                "Balances exposure, contrast, white balance and saturation " +
                    "from this clip's frames. Deterministic — fine-tune in Adjust.",
                color = ApexPalette.TextSecondary, fontSize = 10.sp
            )
            Spacer(Modifier.height(6.dp))
            ColourToolSlider(
                label = "Auto adjust strength",
                valueText = "%.0f%%".format(enhanceStrength * 100),
                value = enhanceStrength,
                range = 0f..1f,
                onChange = {
                    enhanceStrength = it
                    vm.applyColourAutoLive(ColourAutoMode.AUTO_ADJUST, it)
                },
                onReset = { enhanceStrength = 1f }
            )
            Spacer(Modifier.height(6.dp))
            ColourApplyButton(
                label = if (state.colourAutoBusy) "Reading frames…" else "Apply auto adjust",
                enabled = !state.colourAutoBusy
            ) {
                vm.applyColourAuto(ColourAutoMode.AUTO_ADJUST, enhanceStrength)
            }
        }
        else -> {
            Text(
                "Auto colour correction plus clarity, contrast and " +
                    "sharpness lift in one tap. Deterministic — every " +
                    "value stays adjustable in Adjust.",
                color = ApexPalette.TextSecondary, fontSize = 10.sp
            )
            Spacer(Modifier.height(6.dp))
            ColourToolSlider(
                label = "Enhance intensity",
                valueText = "%.0f%%".format(enhanceStrength * 100),
                value = enhanceStrength,
                range = 0f..1f,
                onChange = {
                    enhanceStrength = it
                    vm.applyColourAutoLive(ColourAutoMode.AUTO_ENHANCE, it)
                },
                onReset = { enhanceStrength = 1f }
            )
            Spacer(Modifier.height(6.dp))
            ColourApplyButton(
                label = if (state.colourAutoBusy) "Reading frames…" else "Apply auto enhance",
                enabled = !state.colourAutoBusy
            ) {
                vm.applyColourAuto(ColourAutoMode.AUTO_ENHANCE, enhanceStrength)
            }
        }
    }
    state.colourAutoStatus?.let { status ->
        Spacer(Modifier.height(6.dp))
        Text(status, color = ApexPalette.NeonAmber, fontSize = 10.sp)
    }

    // Existing export quality options, surfaced (not duplicated).
    Spacer(Modifier.height(12.dp))
    Text(
        "EXPORT QUALITY",
        color = ApexPalette.TextSecondary, fontSize = 9.sp, fontWeight = FontWeight.Bold
    )
    Spacer(Modifier.height(6.dp))
    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items(ExportResolution.supported, key = { it }) { resolution ->
            ColourChip(resolution, settings.resolution == resolution) {
                vm.updateExport { it.copy(resolution = resolution) }
            }
        }
    }
    Spacer(Modifier.height(6.dp))
    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items(listOf(24, 30, 60), key = { it }) { fps ->
            ColourChip("$fps fps", settings.frameRate == fps) {
                vm.updateExport { it.copy(frameRate = fps) }
            }
        }
        items(ExportQuality.values().toList(), key = { it.name }) { quality ->
            ColourChip(quality.label, settings.quality == quality) {
                vm.updateExport { it.copy(quality = quality) }
            }
        }
    }
    Spacer(Modifier.height(6.dp))
    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        item {
            ColourChip("Bitrate auto", settings.bitrateMbps == 0) {
                vm.updateExport { it.copy(bitrateMbps = 0) }
            }
        }
        items(listOf(8, 16, 32, 50), key = { it }) { mbps ->
            ColourChip("$mbps Mbps", settings.bitrateMbps == mbps) {
                vm.updateExport { it.copy(bitrateMbps = mbps) }
            }
        }
    }
    Spacer(Modifier.height(4.dp))
    Text(
        "All video-quality tools are free — no locks, no paywall.",
        color = ApexPalette.TextTertiary, fontSize = 9.sp
    )
}
