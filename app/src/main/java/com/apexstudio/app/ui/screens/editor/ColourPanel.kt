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
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
    // The Colour panel is bound to the captured [colourTargetClipId], not to
    // the live selection, so a selection change while the panel is open does
    // not retarget the grade to another clip.
    val colourTargetClip = if (state.gradeTargetLayerId == null) {
        state.colourTargetClipId?.let { id -> state.project?.clips?.firstOrNull { it.id == id } }
    } else {
        null
    }
    // Overlay path: a captured overlay target, or (no colour target bound
    // and the live selection is an overlay) — the panel keeps grading the
    // overlay clip's gpuFilterConfig instead of the project-wide grade.
    val overlayTarget = when {
        colourTargetClip != null -> colourTargetClip.type == ClipType.OVERLAY
        state.gradeTargetLayerId == null -> state.project?.clips?.firstOrNull { it.id == state.selectedClipId }
            ?.type == ClipType.OVERLAY
        else -> false
    }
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
                        colourTargetClip != null -> colourTargetClip.name.ifBlank { "Clip" }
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
                    // Reset the bound colour target clip (per-clip isolation)
                    // when a target clip is captured; otherwise the existing
                    // project-wide / adjustment-layer reset.
                    if (colourTargetClip != null || overlayTarget) {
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
            // HDR Smooth one-tap look — sab se upar, har tab se pehle.
            HdrSmoothCard(vm = vm, adjustments = adjustments, overlayTarget = overlayTarget)
            Spacer(Modifier.height(10.dp))
            PixelHdLookCard(vm = vm, adjustments = adjustments, overlayTarget = overlayTarget)
            Spacer(Modifier.height(10.dp))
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
    onReset: () -> Unit,
    labelTestTag: String? = "colour_active_tool"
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
                modifier = if (labelTestTag != null) {
                    Modifier.testTag(labelTestTag)
                } else {
                    Modifier
                }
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
    "structure" -> Icons.Default.HighQuality
    "clarity" -> Icons.Default.HighQuality
    "curve" -> Icons.Default.ShowChart
    "denoise" -> Icons.Default.BlurOn
    "glow" -> Icons.Default.WbSunny
    "vignette" -> Icons.Default.Vignette
    "border" -> Icons.Default.Image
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
    var mode by remember { mutableStateOf("smart") }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ColourChip("Smart", mode == "smart", testTag = "colour_adjust_smart") { mode = "smart" }
        ColourChip("Customize", mode == "customize", testTag = "colour_adjust_customize") { mode = "customize" }
        ColourChip("Colour Match", mode == "match", testTag = "colour_adjust_match") { mode = "match" }
    }
    Spacer(Modifier.height(8.dp))
    // HSL has no per-clip carrier (GpuFilterConfig), so it is editable only
    // in the project-wide grade path (no captured target, not an overlay).
    val hslSupported = state.colourTargetClipId == null && !overlayTarget
    when (mode) {
        "match" -> ColourMatchCard(state, vm)
        "customize" -> ColourCustomizeTools(state, vm, adjustments, overlayTarget, hslSupported)
        else -> ColourSmartTools(state, vm)
    }
}

@Composable
private fun ColourSmartTools(state: EditorState, vm: EditorViewModel) {
    var selected by remember { mutableStateOf("auto_adjust") }
    var strength by remember { mutableFloatStateOf(1f) }
    val clips = state.project?.clips.orEmpty()
    val colourTargetClip = if (state.gradeTargetLayerId == null) {
        state.colourTargetClipId?.let { id -> clips.firstOrNull { it.id == id } }
    } else {
        null
    }
    val targetId = colourTargetClip?.id ?: state.selectedClipId
        ?: clips.firstOrNull { it.trackIndex == 0 }?.id
    val referenceCandidates = clips.filter {
        it.id != targetId && it.uri.isNotBlank() &&
            (it.type == ClipType.VIDEO || it.type == ClipType.OVERLAY)
    }
    val overlayTarget = when {
        colourTargetClip != null -> colourTargetClip.type == ClipType.OVERLAY
        state.gradeTargetLayerId == null -> clips.firstOrNull { it.id == state.selectedClipId }
            ?.type == ClipType.OVERLAY
        else -> false
    }
    var referenceId by remember { mutableStateOf<String?>(null) }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly
    ) {
        CircularTool(
            "Balance", Icons.Default.AutoFixHigh,
            selected = selected == "auto_adjust",
            testTag = "colour_smart_auto_adjust"
        ) { selected = "auto_adjust" }
        CircularTool(
            "Colour match", Icons.Default.Compare,
            selected = selected == "colour_match",
            testTag = "colour_smart_colour_match"
        ) { selected = "colour_match" }
        CircularTool(
            "Correction", Icons.Default.Palette,
            selected = selected == "colour_correction",
            testTag = "colour_smart_colour_correction"
        ) { selected = "colour_correction" }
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
                overlayTarget = overlayTarget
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
            // Prince 12 Dec: "Auto mat rakho" — user apni pasand
            // khud chunta hai, koi forced auto nahi.
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ColourChip("Halka", strength == 0.4f) {
                    strength = 0.4f; vm.applyColourAutoLive(ColourAutoMode.AUTO_ADJUST, 0.4f)
                }
                ColourChip("Darmiyana", strength == 0.7f) {
                    strength = 0.7f; vm.applyColourAutoLive(ColourAutoMode.AUTO_ADJUST, 0.7f)
                }
                ColourChip("Full", strength == 1f) {
                    strength = 1f; vm.applyColourAutoLive(ColourAutoMode.AUTO_ADJUST, 1f)
                }
            }
            Spacer(Modifier.height(6.dp))
            ColourToolSlider(
                label = "Strength — apni pasand",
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
    overlayTarget: Boolean,
    hslSupported: Boolean
) {
    ColourToolRowWithSlider(
        state = state,
        vm = vm,
        tools = ColourTools.customizeTools,
        adjustments = adjustments,
        overlayTarget = overlayTarget,
        includeHsl = true,
        hslSupported = hslSupported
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
    includeHsl: Boolean = false,
    hslSupported: Boolean = true
) {
    var selectedId by remember(tools, state.colourHslAreaRequested) {
        mutableStateOf(
            if (includeHsl && hslSupported && state.colourHslAreaRequested) "hsl_area"
            else tools.firstOrNull()?.id ?: "brightness"
        )
    }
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
        if (includeHsl && hslSupported) {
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
            // HSL Area apna alag button (Prince, 14 Dec 2026): area
            // controls HSL ke neeche chhupe thay, user ko mil nahi rahe thay.
            item {
                CircularTool(
                    label = "HSL Area",
                    icon = colourToolIcon("hsl"),
                    selected = selectedId == "hsl_area",
                    modified = adjustments.hslArea.enabled,
                    enabled = !overlayTarget,
                    testTag = "colour_tool_hsl_area"
                ) { selectedId = "hsl_area" }
            }
        }
    }
    Spacer(Modifier.height(6.dp))
    if ((selectedId == "hsl" || selectedId == "hsl_area") && includeHsl && hslSupported) {
        if (overlayTarget) {
            Text(
                "Selective HSL applies to main-track clips and adjustment layers.",
                color = ApexPalette.TextTertiary, fontSize = 10.sp
            )
        } else {
            // Area pehle jab HSL Area button se aaye hon, taake
            // controls bina scroll ke saamne hon.
            if (selectedId == "hsl_area") {
                HslAreaControls(adjustments.hslArea) { area ->
                    vm.updateColourAdjustments { current -> current.copy(hslArea = area) }
                }
                Spacer(Modifier.height(8.dp))
            }
            SelectiveHslControls(adjustments.selectiveHsl) { update ->
                vm.updateColourAdjustments { current ->
                    current.copy(selectiveHsl = update(current.selectiveHsl))
                }
            }
            if (selectedId != "hsl_area") {
                Spacer(Modifier.height(8.dp))
                HslAreaControls(adjustments.hslArea) { area ->
                    vm.updateColourAdjustments { current -> current.copy(hslArea = area) }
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

/* ---------------- HDR Smooth one-tap look ---------------- */

/**
 * One-tap "HDR Smooth" grade recipe, scaled by [strength] (0..1). At
 * 100%: hdr .55 (tone-map S-curve), brilliance .30, contrast 1.08,
 * saturation 1.18, vibrance .30, highlights -.25 (roll-off), shadows
 * .20 (lift), blacks -.08, whites .05, denoise .30 (edge-aware
 * smoothing — halki skin smoothing), clarity .15, sharpness .20.
 * Saturation/contrast interpolate from their neutral 1f. Only these
 * fields are written; every other adjustment is preserved, and all
 * values stay adjustable afterwards in Adjust. Writes go through the
 * existing grade pipeline, so preview and export use the same shader
 * path. HDR-style SDR look — it does not produce HDR10 output, and
 * unlike Ultra Smooth HDR it changes no export/frame-rate settings.
 */
internal fun hdrSmoothAdjustments(
    base: VideoAdjustments,
    strength: Float
): VideoAdjustments {
    val s = strength.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f
    return base.copy(
        hdr = 0.55f * s,
        brilliance = 0.30f * s,
        contrast = 1f + 0.08f * s,
        saturation = 1f + 0.18f * s,
        vibrance = 0.30f * s,
        highlights = if (s == 0f) 0f else -0.25f * s,
        shadows = 0.20f * s,
        blacks = if (s == 0f) 0f else -0.08f * s,
        whites = 0.05f * s,
        denoise = 0.30f * s,
        clarity = 0.15f * s,
        sharpness = 0.20f * s
    )
}

/** Manual Light & Color values remembered while HDR Smooth is OFF. */
internal data class HdrSmoothManual(
    val contrast: Float,
    val saturation: Float,
    val hdr: Float,
    val sharpness: Float
) {
    companion object {
        val Neutral = HdrSmoothManual(1f, 1f, 0f, 0f)
        fun from(a: VideoAdjustments) = HdrSmoothManual(a.contrast, a.saturation, a.hdr, a.sharpness)
    }
}

/**
 * Off/Reset: recipe fields go back to neutral, but the manual Light & Color
 * values captured before the look was turned ON are restored so they are
 * not wiped.
 */
internal fun hdrSmoothReset(
    base: VideoAdjustments,
    manual: HdrSmoothManual
): VideoAdjustments = hdrSmoothAdjustments(base, 0f).copy(
    contrast = if (manual.contrast.isFinite()) manual.contrast else 1f,
    saturation = if (manual.saturation.isFinite()) manual.saturation else 1f,
    hdr = if (manual.hdr.isFinite()) manual.hdr else 0f,
    sharpness = if (manual.sharpness.isFinite()) manual.sharpness else 0f
)

/**
 * Refreshes the manual baseline only on an explicit manual edit made while
 * the look is OFF both before and after. ON edits and ON->OFF transitions
 * never store recipe values as manual.
 */
internal fun hdrSmoothManualBaseline(
    baseline: HdrSmoothManual,
    previous: VideoAdjustments,
    isOn: Boolean,
    wasOn: Boolean,
    adjustments: VideoAdjustments
): HdrSmoothManual {
    if (isOn || wasOn) return baseline
    return HdrSmoothManual(
        contrast = if (adjustments.contrast != previous.contrast) adjustments.contrast else baseline.contrast,
        saturation = if (adjustments.saturation != previous.saturation) adjustments.saturation else baseline.saturation,
        hdr = if (adjustments.hdr != previous.hdr) adjustments.hdr else baseline.hdr,
        sharpness = if (adjustments.sharpness != previous.sharpness) adjustments.sharpness else baseline.sharpness
    )
}

/**
 * The HDR Smooth strength when [adjustments] still match the recipe
 * scaled by some s > 0.01 (every recipe field within 0.02), else
 * null — a manual slider change in Adjust turns the look "modified"
 * (OFF) instead of pretending it is still the one-tap recipe.
 */
internal fun hdrSmoothStrengthOf(adjustments: VideoAdjustments): Float? {
    val hdr = adjustments.hdr
    if (!hdr.isFinite() || hdr <= 0.01f) return null
    val s = hdr / 0.55f
    if (!s.isFinite() || s <= 0.01f || s > 1f) return null
    fun close(expected: Float, actual: Float) =
        kotlin.math.abs(actual - expected) <= 0.02f
    return if (
        close(0.30f * s, adjustments.brilliance) &&
        close(1f + 0.08f * s, adjustments.contrast) &&
        close(1f + 0.18f * s, adjustments.saturation) &&
        close(0.30f * s, adjustments.vibrance) &&
        close(-0.25f * s, adjustments.highlights) &&
        close(0.20f * s, adjustments.shadows) &&
        close(-0.08f * s, adjustments.blacks) &&
        close(0.05f * s, adjustments.whites) &&
        close(0.30f * s, adjustments.denoise) &&
        close(0.15f * s, adjustments.clarity) &&
        close(0.20f * s, adjustments.sharpness)
    ) s else null
}

/**
 * One-tap "Pixel HD Look" grade recipe, scaled by [strength] (0..1). At
 * 100%: hdr .35, brilliance .22, contrast 1.05, saturation 1.10,
 * vibrance .22, highlights -.18 (soft roll-off), shadows .12 (lift),
 * blacks -.05, whites .04, denoise .18 (halka/light denoise — khari
 * texture kam karta hai, koi aggressive smoothing nahi), clarity .28,
 * sharpness .35. Saturation/contrast interpolate from neutral 1f.
 * Only these fields are written; every other adjustment is preserved,
 * and all values stay adjustable afterwards in Adjust. Writes go through
 * the existing grade pipeline, so preview and export use the same shader
 * path. HD-style SDR look — it is not 8K, it is not real Pixel camera
 * processing, and it changes no export/frame-rate settings.
 */
internal fun pixelHdAdjustments(
    base: VideoAdjustments,
    strength: Float
): VideoAdjustments {
    val s = strength.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f
    return base.copy(
        hdr = 0.35f * s,
        brilliance = 0.22f * s,
        contrast = 1f + 0.05f * s,
        saturation = 1f + 0.10f * s,
        vibrance = 0.22f * s,
        highlights = if (s == 0f) 0f else -0.18f * s,
        shadows = 0.12f * s,
        blacks = if (s == 0f) 0f else -0.05f * s,
        whites = 0.04f * s,
        denoise = 0.18f * s,
        clarity = 0.28f * s,
        sharpness = 0.35f * s
    )
}

/** Off/Reset: exactly the fields [pixelHdAdjustments] sets, back to neutral. */
internal fun pixelHdReset(base: VideoAdjustments): VideoAdjustments =
    pixelHdAdjustments(base, 0f)

/**
 * Returns the pixel-HD strength [s] implied by [adjustments.hdr], or
 * `null` when the look should be treated as OFF. Detection: finite
 * positive hdr and normalized strength `s = hdr / 0.35f` greater than
 * `0.01f` and at most `1f`, every recipe field within 0.02.
 *
 * pixelHdStrengthOf checks these 11 recipe fields: brilliance,
 * contrast, saturation, vibrance, highlights, shadows, blacks,
 * whites, denoise, clarity, sharpness (plus hdr for strength).
 * Changing any of those manually turns the Pixel HD Look OFF.
 * Non-recipe fields brightness, temperature, tint, grain are
 * preserved and do NOT turn it OFF.
 */
internal fun pixelHdStrengthOf(adjustments: VideoAdjustments): Float? {
    val hdr = adjustments.hdr
    if (!hdr.isFinite() || hdr <= 0f) return null
    val s = hdr / 0.35f
    if (!s.isFinite() || s <= 0.01f || s > 1f) return null
    fun close(expected: Float, actual: Float) =
        kotlin.math.abs(actual - expected) <= 0.02f
    return if (
        close(0.22f * s, adjustments.brilliance) &&
        close(1f + 0.05f * s, adjustments.contrast) &&
        close(1f + 0.10f * s, adjustments.saturation) &&
        close(0.22f * s, adjustments.vibrance) &&
        close(-0.18f * s, adjustments.highlights) &&
        close(0.12f * s, adjustments.shadows) &&
        close(-0.05f * s, adjustments.blacks) &&
        close(0.04f * s, adjustments.whites) &&
        close(0.18f * s, adjustments.denoise) &&
        close(0.28f * s, adjustments.clarity) &&
        close(0.35f * s, adjustments.sharpness)
    ) s else null
}

@Composable
private fun HdrSmoothCard(vm: EditorViewModel, adjustments: VideoAdjustments, overlayTarget: Boolean) {
    val derivedStrength = hdrSmoothStrengthOf(adjustments)
    val isOn = derivedStrength != null
    // Manual strength: kept while OFF so the user's chosen value is not
    // forced back to 1.00 after a manual Light & Color edit.
    var strength by remember { mutableFloatStateOf(derivedStrength ?: 1f) }

    LaunchedEffect(derivedStrength) {
        // syncs outside changes; own drag has derived ~= strength so slider never fights itself
        val d = derivedStrength
        if (d != null && kotlin.math.abs(d - strength) > 0.02f) {
            strength = d
        }
    }

    // Manual baseline is captured only on explicit manual edits while OFF
    // or when the user turns the look ON; OFF transitions never overwrite it.
    var manual by remember {
        mutableStateOf(if (isOn) HdrSmoothManual.Neutral else HdrSmoothManual.from(adjustments))
    }
    var previousAdjustments by remember { mutableStateOf(adjustments) }
    var wasOn by remember { mutableStateOf(isOn) }
    LaunchedEffect(isOn, adjustments) {
        manual = hdrSmoothManualBaseline(manual, previousAdjustments, isOn, wasOn, adjustments)
        previousAdjustments = adjustments
        wasOn = isOn
    }
    fun applyToggle(on: Boolean) {
        if (overlayTarget) return
        if (on) {
            manual = HdrSmoothManual.from(adjustments)
            val s = if (strength > 0.01f) strength else 1f
            strength = s
            vm.updateColourAdjustments { hdrSmoothAdjustments(it, s) }
        } else {
            // Off returns only the HDR recipe fields to neutral; manual
            // Light & Color values stay as set before ON.
            vm.updateColourAdjustments { hdrSmoothReset(it, manual) }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(
                Brush.horizontalGradient(
                    listOf(
                        ApexPalette.NeonCyan.copy(alpha = 0.16f),
                        ApexPalette.NeonAmber.copy(alpha = 0.14f)
                    )
                )
            )
            .border(
                1.dp,
                if (isOn) ApexPalette.NeonCyan else ApexPalette.BorderGlass,
                RoundedCornerShape(14.dp)
            )
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag("colour_hdr_smooth_card")
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .width(44.dp)
                    .height(30.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(
                                Color(0xFF00C2FF),
                                Color(0xFF7B2FFF),
                                Color(0xFFFF7A18)
                            )
                        )
                    )
            ) {
                Icon(
                    imageVector = Icons.Default.Hd,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(16.dp).align(Alignment.Center)
                )
            }
            Spacer(Modifier.width(8.dp))
            Text(
                text = "HDR Smooth",
                color = ApexPalette.TextPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = if (isOn) "ON" else "OFF",
                color = if (isOn) ApexPalette.NeonCyan else ApexPalette.TextTertiary,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.width(6.dp))
            Switch(
                checked = isOn,
                onCheckedChange = { on -> applyToggle(on) },
                enabled = !overlayTarget,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = ApexPalette.BgBase,
                    checkedTrackColor = ApexPalette.NeonCyan,
                    uncheckedThumbColor = ApexPalette.TextTertiary,
                    uncheckedTrackColor = ApexPalette.BgElevated
                ),
                modifier = Modifier.testTag("colour_hdr_smooth_toggle")
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = "Ek tap: deep colour + halki skin smoothing. Strength apni pasand, preview jaisa hi export. HDR-style look hai, HDR10 nahi — values Adjust mein badal sakte hain.",
            color = ApexPalette.TextSecondary,
            fontSize = 10.sp
        )
        if (overlayTarget) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Select a main-track clip to apply the look — overlay clips composite through a colour matrix that cannot carry it yet.",
                color = ApexPalette.TextTertiary,
                fontSize = 10.sp
            )
        }
        Spacer(Modifier.height(6.dp))
        ColourToolSlider(
            label = "HDR Smooth strength",
            valueText = "%.0f%%".format(strength * 100),
            value = strength,
            range = 0f..1f,
            // Live write unconditional hai (isOn gate nahi): strength
            // drag karna hi look lagana hai, 0% ke paas OFF flip hone
            // par bhi slider dead nahi hota — wapas upar drag karne
            // se look dobara ON ho jata hai (Kilo CRITICAL fix).
            onChange = { v ->
                strength = v
                if (!overlayTarget) {
                    vm.updateColourAdjustments {
                        if (v <= 0f) hdrSmoothReset(it, manual) else hdrSmoothAdjustments(it, v)
                    }
                }
            },
            onReset = {
                strength = 1f
                if (!overlayTarget) {
                    vm.updateColourAdjustments { hdrSmoothAdjustments(it, 1f) }
                }
            },
            labelTestTag = "colour_hdr_smooth_strength"
        )
    }
}

@Composable
private fun PixelHdLookCard(vm: EditorViewModel, adjustments: VideoAdjustments, overlayTarget: Boolean) {
    val derivedStrength = pixelHdStrengthOf(adjustments)
    val isOn = derivedStrength != null
    var strength by remember { mutableFloatStateOf(derivedStrength ?: 1f) }

    LaunchedEffect(derivedStrength) {
        // syncs outside changes; own drag has derived ~= strength so slider never fights itself
        val d = derivedStrength
        if (d != null && kotlin.math.abs(d - strength) > 0.02f) {
            strength = d
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(
                Brush.horizontalGradient(
                    listOf(
                        ApexPalette.NeonAmber.copy(alpha = 0.16f),
                        ApexPalette.NeonPink.copy(alpha = 0.14f)
                    )
                )
            )
            .border(
                1.dp,
                if (isOn) ApexPalette.NeonAmber else ApexPalette.BorderGlass,
                RoundedCornerShape(14.dp)
            )
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag("colour_pixel_hd_card")
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .width(44.dp)
                    .height(30.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(
                                Color(0xFFFFB300),
                                Color(0xFFFF7A18),
                                Color(0xFF00C2FF)
                            )
                        )
                    )
            ) {
                Icon(
                    imageVector = Icons.Default.Hd,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(16.dp).align(Alignment.Center)
                )
            }
            Spacer(Modifier.width(8.dp))
            Text(
                text = "Pixel HD Look",
                color = ApexPalette.TextPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = if (isOn) "ON" else "OFF",
                color = if (isOn) ApexPalette.NeonAmber else ApexPalette.TextTertiary,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = "Ek tap mein saaf HD look: halka denoise, HDR rang, clarity aur sharpening. Strength apni pasand se rakhein. Preview aur export ek jaise — ye HD-style look hai, 8K nahi.",
            color = ApexPalette.TextSecondary,
            fontSize = 10.sp
        )
        if (overlayTarget) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Select a main-track clip to apply the look — overlay clips composite through a colour matrix that cannot carry it yet.",
                color = ApexPalette.TextTertiary,
                fontSize = 10.sp
            )
        }
        Spacer(Modifier.height(6.dp))
        ColourToolSlider(
            label = "Pixel HD strength",
            valueText = "%.0f%%".format(strength * 100),
            value = strength,
            range = 0f..1f,
            // Live write unconditional hai (isOn gate nahi): strength
            // drag karna hi look lagana hai, 0% ke paas OFF flip hone
            // par bhi slider dead nahi hota — wapas upar drag karne
            // se look dobara ON ho jata hai (Kilo CRITICAL fix).
            onChange = { v ->
                strength = v
                if (!overlayTarget) {
                    vm.updateColourAdjustments { pixelHdAdjustments(it, v) }
                }
            },
            onReset = {
                strength = 1f
                if (!overlayTarget) {
                    vm.updateColourAdjustments { pixelHdAdjustments(it, 1f) }
                }
            },
            labelTestTag = "colour_pixel_hd_strength"
        )
        Spacer(Modifier.height(6.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.weight(1f).testTag("colour_pixel_hd_apply")) {
                ColourApplyButton(
                    label = if (isOn) "Re-apply Pixel HD Look" else "Pixel HD Look lagao",
                    enabled = !overlayTarget
                ) {
                    vm.updateColourAdjustments { pixelHdAdjustments(it, strength) }
                }
            }
            ColourChip(
                label = "Off / Reset",
                selected = !isOn,
                testTag = "colour_pixel_hd_off"
            ) {
                if (!overlayTarget) {
                    vm.updateColourAdjustments { pixelHdReset(it) }
                }
            }
        }
    }
}

/* ---------------- Video quality tab ---------------- */

/**
 * Ultra Smooth HDR grade recipe, scaled by [strength] (0..1). At 100%:
 * hdr .75, brilliance .35, clarity .4, vibrance .35, saturation 1.22,
 * contrast 1.1, highlights -.2 (roll-off), shadows .15 (lift),
 * sharpness .3. Saturation/contrast interpolate from their neutral 1f.
 * Only these fields are written; every other adjustment is preserved,
 * and all values stay adjustable afterwards in Adjust. This is an
 * HDR-style SDR look — it does not produce HDR10 output.
 */
internal fun ultraSmoothHdrAdjustments(
    base: VideoAdjustments,
    strength: Float
): VideoAdjustments {
    val s = strength.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f
    return base.copy(
        hdr = 0.75f * s,
        brilliance = 0.35f * s,
        clarity = 0.4f * s,
        vibrance = 0.35f * s,
        saturation = 1f + 0.22f * s,
        contrast = 1f + 0.10f * s,
        highlights = if (s == 0f) 0f else -0.2f * s,
        shadows = 0.15f * s,
        sharpness = 0.3f * s
    )
}

/** Off/Reset: exactly the fields [ultraSmoothHdrAdjustments] sets, back to neutral. */
internal fun ultraSmoothHdrReset(base: VideoAdjustments): VideoAdjustments =
    ultraSmoothHdrAdjustments(base, 0f)

@Composable
private fun ColourVideoQualityTab(
    state: EditorState,
    vm: EditorViewModel,
    adjustments: VideoAdjustments,
    overlayTarget: Boolean
) {
    var selected by remember { mutableStateOf("auto_enhance") }
    var enhanceStrength by remember { mutableFloatStateOf(1f) }
    var ultraSmoothStrength by remember { mutableFloatStateOf(1f) }
    val exportState by vm.export.collectAsStateWithLifecycle()
    val settings = exportState.settings

    // Ultra Smooth HDR — prominent one-tap card. On/off derives from
    // ExportSettings.ultraSmooth (session state); the grade recipe is
    // written into the clip adjustments, so it previews live through the
    // existing grade pipeline and persists with the project.
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(
                Brush.horizontalGradient(
                    listOf(
                        ApexPalette.NeonAmber.copy(alpha = 0.18f),
                        ApexPalette.NeonCyan.copy(alpha = 0.14f)
                    )
                )
            )
            .border(
                1.dp,
                if (settings.ultraSmooth) ApexPalette.NeonAmber
                else ApexPalette.BorderGlass,
                RoundedCornerShape(14.dp)
            )
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag("colour_vq_ultra_smooth_card")
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.Default.Hd,
                contentDescription = null,
                tint = ApexPalette.NeonAmber,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                "Ultra Smooth HDR",
                color = ApexPalette.TextPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            Text(
                if (settings.ultraSmooth) "ON · 60 fps" else "OFF",
                color = if (settings.ultraSmooth) ApexPalette.NeonAmber
                else ApexPalette.TextTertiary,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(
            "HDR-style vivid look + smooth 60fps. Works on normal " +
                "screens; export is standard video (not HDR10). " +
                "Smooth 60fps uses frame blending (not AI) when the " +
                "source is below 60 fps, for exports up to 10 minutes.",
            color = ApexPalette.TextSecondary, fontSize = 10.sp
        )
        if (overlayTarget) {
            Spacer(Modifier.height(4.dp))
            Text(
                "Select a main-track clip to apply the look — overlay " +
                    "clips composite through a colour matrix that cannot " +
                    "carry it yet.",
                color = ApexPalette.TextTertiary, fontSize = 10.sp
            )
        }
        Spacer(Modifier.height(6.dp))
        ColourToolSlider(
            label = "Ultra Smooth HDR strength",
            valueText = "%.0f%%".format(ultraSmoothStrength * 100),
            value = ultraSmoothStrength,
            range = 0f..1f,
            onChange = { v ->
                ultraSmoothStrength = v
                // Live preview: while on, the slider re-scales the recipe.
                if (settings.ultraSmooth && !overlayTarget) {
                    vm.updateColourAdjustments { ultraSmoothHdrAdjustments(it, v) }
                }
            },
            onReset = {
                ultraSmoothStrength = 1f
                if (settings.ultraSmooth && !overlayTarget) {
                    vm.updateColourAdjustments { ultraSmoothHdrAdjustments(it, 1f) }
                }
            },
            labelTestTag = "colour_vq_ultra_smooth_strength"
        )
        Spacer(Modifier.height(6.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.weight(1f).testTag("colour_vq_ultra_smooth_apply")) {
                ColourApplyButton(
                    label = if (settings.ultraSmooth) {
                        "Re-apply Ultra Smooth HDR"
                    } else {
                        "Apply Ultra Smooth HDR"
                    },
                    enabled = !overlayTarget
                ) {
                    vm.updateColourAdjustments {
                        ultraSmoothHdrAdjustments(it, ultraSmoothStrength)
                    }
                    vm.updateExport { it.copy(frameRate = 60, ultraSmooth = true) }
                }
            }
            ColourChip(
                "Off / Reset",
                selected = !settings.ultraSmooth,
                testTag = "colour_vq_ultra_smooth_off"
            ) {
                if (!overlayTarget) {
                    vm.updateColourAdjustments { ultraSmoothHdrReset(it) }
                }
                vm.updateExport { it.copy(ultraSmooth = false) }
            }
        }
    }
    Spacer(Modifier.height(10.dp))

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
                "Balance — apni pasand", Icons.Default.Face,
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
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ColourChip("Halka", enhanceStrength == 0.4f) {
                    enhanceStrength = 0.4f; vm.applyColourAutoLive(ColourAutoMode.AUTO_ADJUST, 0.4f)
                }
                ColourChip("Darmiyana", enhanceStrength == 0.7f) {
                    enhanceStrength = 0.7f; vm.applyColourAutoLive(ColourAutoMode.AUTO_ADJUST, 0.7f)
                }
                ColourChip("Full", enhanceStrength == 1f) {
                    enhanceStrength = 1f; vm.applyColourAutoLive(ColourAutoMode.AUTO_ADJUST, 1f)
                }
            }
            Spacer(Modifier.height(6.dp))
            ColourToolSlider(
                label = "Strength — apni pasand",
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
                // Frame blending is a 60 fps feature; another rate turns
                // Ultra Smooth HDR off rather than silently not blending.
                vm.updateExport {
                    it.copy(
                        frameRate = fps,
                        ultraSmooth = it.ultraSmooth && fps == 60
                    )
                }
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
