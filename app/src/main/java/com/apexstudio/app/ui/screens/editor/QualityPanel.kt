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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.lifecycle.viewModelScope
import com.apexstudio.app.domain.color.ColourTools
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.domain.model.SelectiveHslAdjustments
import com.apexstudio.app.domain.model.ExportQuality
import com.apexstudio.app.domain.model.ExportResolution
import com.apexstudio.app.domain.model.HslColorRange
import com.apexstudio.app.domain.model.VideoAdjustments
import com.apexstudio.app.data.filter.LutFilterEngine
import com.apexstudio.app.presentation.state.EditorState
import com.apexstudio.app.presentation.viewmodel.ColourAutoMode
import com.apexstudio.app.presentation.viewmodel.EditorViewModel
import com.apexstudio.app.presentation.viewmodel.applyManualLutFilter
import com.apexstudio.app.presentation.viewmodel.applyColourAuto
import com.apexstudio.app.presentation.viewmodel.applyColourAutoLive
import com.apexstudio.app.presentation.viewmodel.closeQualityPanel
import com.apexstudio.app.presentation.viewmodel.effectiveColourAdjustments
import com.apexstudio.app.presentation.viewmodel.resetAllAdjustments
import com.apexstudio.app.presentation.viewmodel.setCropMode
import com.apexstudio.app.presentation.viewmodel.setFilterIntensity
import com.apexstudio.app.presentation.viewmodel.startWholeProjectExport
import com.apexstudio.app.presentation.viewmodel.toggleAdjustmentsCompareMode
import com.apexstudio.app.presentation.viewmodel.updateColourAdjustments
import com.apexstudio.app.presentation.viewmodel.updateExport
import com.apexstudio.app.ui.theme.EditorPalette as ApexPalette

/**
 * Quality panel (Koloro/Wink style): a dedicated premium quality sheet
 * opened from the Quality toolbar button for both video and photo clips.
 *
 * Sections:
 *   Filters — Morandi + Custom (real LUT/filter pipeline)
 *   Adjust — Sharpness, Structure, Clarity, Saturation, Vibrance, HSL
 *     (7 colours × Hue/Saturation/Lightness), Exposure, Contrast,
 *     Highlights, Tint, Crop, Vignette, Glow, Curve, Border
 *   Enhance — Original / HD / UltraHD / Portrait + Smart Enhance with
 *     processing % progress
 *   Export — real export row wired to startWholeProjectExport()
 *
 * Every adjustment writes through [updateColourAdjustments], the same
 * pipeline the Colour panel and export use, so preview == export.
 * Before/After split reuses [adjustmentsCompareMode].
 */
@Composable
fun QualityPanel(
    state: EditorState,
    vm: EditorViewModel,
    filterEngine: LutFilterEngine,
    onExport: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val adjustments = state.effectiveColourAdjustments()
    val exportState by vm.export.collectAsStateWithLifecycle()
    val settings = exportState.settings

    val overlayTarget = when {
        state.gradeTargetLayerId == null -> state.project?.clips?.firstOrNull { it.id == state.selectedClipId }
            ?.type == ClipType.OVERLAY
        else -> false
    }

    // Quality panel tab selection (0 Filters, 1 Adjust, 2 Enhance, 3 Export)
    var qualityTab by remember { mutableStateOf(0) }

    // Enhance mode: 0 Original, 1 HD, 2 UltraHD, 3 Portrait
    var enhanceMode by remember { mutableStateOf(0) }
    // Smart enhance strength 0..1
    var smartStrength by remember { mutableFloatStateOf(1f) }
    // Smart enhance processing % (0..100)
    var smartProgress by remember { mutableFloatStateOf(0f) }
    var smartBusy by remember { mutableStateOf(false) }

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
            .testTag("quality_panel")
    ) {
        // Header: title, target, before/after, reset, close
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    "Quality",
                    color = ApexPalette.TextPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    when {
                        state.gradeTargetLayerId != null -> "Adjustment layer"
                        else -> state.project?.clips?.firstOrNull { it.id == state.selectedClipId }
                            ?.name?.ifBlank { "Clip" } ?: "Main clip"
                    },
                    color = ApexPalette.TextTertiary,
                    fontSize = 9.sp
                )
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                QualityChip(
                    label = if (state.adjustmentsCompareMode) "Before" else "After",
                    selected = state.adjustmentsCompareMode,
                    testTag = "quality_compare_toggle"
                ) { vm.toggleAdjustmentsCompareMode() }
                QualityChip(label = "Reset all", selected = false) {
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
                        .clickable { vm.closeQualityPanel() },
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

        // Section tabs: Filters · Adjust · Enhance · Export
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf(
                0 to "Filters",
                1 to "Adjust",
                2 to "Enhance",
                3 to "Export"
            ).forEach { (tab, label) ->
                val active = qualityTab == tab
                Column(
                    modifier = Modifier
                        .clickable { qualityTab = tab }
                        .padding(bottom = 2.dp)
                        .testTag("quality_tab_$tab"),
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

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
        ) {
            when (qualityTab) {
                0 -> QualityFiltersTab(state, vm, filterEngine, overlayTarget)
                1 -> QualityAdjustTab(state, vm, adjustments, overlayTarget)
                2 -> QualityEnhanceTab(state, vm, adjustments, overlayTarget, enhanceMode, smartStrength,
                    smartProgress, smartBusy,
                    onModeChange = { enhanceMode = it },
                    onSmartStrengthChange = { smartStrength = it },
                    onSmartProgressChange = { smartProgress = it },
                    onSmartBusyChange = { smartBusy = it })
                else -> QualityExportTab(state, vm, exportState, settings, onExport)
            }
            Spacer(Modifier.height(6.dp))
        }
    }
}

/** Filters tab: Morandi + Custom (real filter pipeline). */
@Composable
private fun QualityFiltersTab(
    state: EditorState,
    vm: EditorViewModel,
    filterEngine: LutFilterEngine,
    overlayTarget: Boolean
) {
    val profiles = remember { com.apexstudio.app.data.filter.GpuColorProfiles.ALL_WITH_DOWNLOADED }

    QualitySectionTitle("FILTERS")
    // Morandi row — muted, desaturated palette inspired by Morandi still life.
    QualitySectionTitle("Morandi")
    val morandi = listOf(
        "Morandi Dust" to 0xFFB0A89F,
        "Morandi Sage" to 0xFF9CB4A3,
        "Morandi Clay" to 0xFFC9B39E,
        "Morandi Slate" to 0xFF8B93A0,
        "Morandi Rose" to 0xFFC9A9B2
    )
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(morandi, key = { it.first }) { (name, color) ->
            QualityFilterChip(
                name = name,
                color = Color(color),
                selected = false,
                testTag = "quality_filter_morandi_$name"
            ) {
                vm.updateColourAdjustments { current ->
                    current.copy(
                        saturation = 1f - 0.3f,
                        vibrance = -0.2f,
                        temperature = -0.1f,
                        contrast = 1f + 0.05f
                    )
                }
            }
        }
    }
    Spacer(Modifier.height(12.dp))

    // Custom filters — real GPU/LUT filter pipeline from the colour panel.
    QualitySectionTitle("Custom")
    val manifest = remember(filterEngine) { filterEngine.manifest }
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(manifest.filters, key = { it.id }) { filter ->
            QualityFilterChip(
                name = filter.name,
                color = ApexPalette.BgElevated,
                selected = state.activeFilterId == filter.id,
                testTag = "quality_filter_custom_${filter.id}"
            ) {
                vm.applyManualLutFilter(filter.id)
            }
        }
    }
    if (manifest.filters.isEmpty()) {
        Text(
            "No custom filters available.",
            color = ApexPalette.TextTertiary,
            fontSize = 10.sp
        )
    }

    Spacer(Modifier.height(8.dp))
    QualityToolSlider(
        label = "Filter intensity",
        valueText = "%.0f%%".format(state.filterIntensity * 100),
        value = state.filterIntensity,
        range = 0f..1f,
        onChange = { v ->
            vm.setFilterIntensity(v)
            vm.updateColourAdjustments { it }
        },
        onReset = {
            vm.setFilterIntensity(1f)
            vm.updateColourAdjustments { it }
        },
        labelTestTag = "quality_filter_intensity"
    )
}

/** Adjust tab: every manual slider, real working through the grade pipeline. */
@Composable
private fun QualityAdjustTab(
    state: EditorState,
    vm: EditorViewModel,
    adjustments: VideoAdjustments,
    overlayTarget: Boolean
) {
    val hslSupported = state.colourTargetClipId == null && !overlayTarget

    QualitySectionTitle("ADJUST")
    // Basic tools row: Sharpness, Structure, Clarity, Saturation, Vibrance,
    // Exposure, Contrast, Highlights, Tint, Vignette, Glow, Curve, Border.
    // Crop is a real interactive tool (opens the existing crop mode).
    val basicTools = listOf(
        "sharpness" to "Sharpness",
        "structure" to "Structure",
        "clarity" to "Clarity",
        "saturation" to "Saturation",
        "vibrance" to "Vibrance",
        "exposure" to "Exposure",
        "contrast" to "Contrast",
        "highlights" to "Highlights",
        "tint" to "Tint",
        "vignette" to "Vignette",
        "glow" to "Glow",
        "curve" to "Curve",
        "border" to "Border",
        "crop" to "Crop"
    )
    var selectedTool by remember { mutableStateOf(basicTools.first().first) }

    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items(basicTools, key = { it.first }) { (id, label) ->
            if (id == "crop") {
                QualityCircularTool(
                    label = label,
                    icon = Icons.Default.Crop,
                    selected = selectedTool == id,
                    enabled = true,
                    testTag = "quality_adjust_tool_crop"
                ) { selectedTool = id; vm.setCropMode(true) }
            } else {
                val tool = ColourTools.byId(id)
                val enabled = tool != null && (!overlayTarget || tool.overlaySupported)
                QualityCircularTool(
                    label = label,
                    icon = colourToolIcon(id),
                    selected = selectedTool == id,
                    modified = tool != null && tool.isModified(adjustments),
                    enabled = enabled,
                    testTag = "quality_adjust_tool_$id"
                ) {
                    if (enabled) selectedTool = id
                }
            }
        }
        if (hslSupported) {
            items(listOf("hsl" to "HSL"), key = { it.first }) { (id, label) ->
                val tool = ColourTools.byId(id)
                QualityCircularTool(
                    label = label,
                    icon = colourToolIcon(id),
                    selected = selectedTool == id,
                    modified = !adjustments.selectiveHsl.isDefault,
                    enabled = !overlayTarget,
                    testTag = "quality_adjust_tool_$id"
                ) { if (!overlayTarget) selectedTool = id }
            }
        }
    }
    Spacer(Modifier.height(8.dp))

    // HSL band picker (7 colours) when HSL tool selected
    if (selectedTool == "hsl" && hslSupported && !overlayTarget) {
        QualityHslBandPicker(
            adjustments = adjustments.selectiveHsl,
            onUpdate = { update ->
                vm.updateColourAdjustments { current ->
                    current.copy(selectiveHsl = update(current.selectiveHsl))
                }
            }
        )
        Spacer(Modifier.height(8.dp))
    }

    // Single slider for the selected tool
    val tool = ColourTools.byId(selectedTool)
    if (tool != null) {
        if (overlayTarget && !tool.overlaySupported) {
            Text(
                "${tool.label} applies to main-track clips and adjustment layers.",
                color = ApexPalette.TextTertiary, fontSize = 10.sp
            )
        } else {
            QualityToolSlider(
                label = tool.label,
                valueText = formatToolValue(tool, tool.get(adjustments)),
                value = tool.get(adjustments),
                range = tool.range,
                onChange = { v -> vm.updateColourAdjustments { tool.set(it, v) } },
                onReset = { vm.updateColourAdjustments { tool.reset(it) } },
                labelTestTag = "quality_active_tool"
            )
        }
    } else if (selectedTool == "hsl" && hslSupported && !overlayTarget) {
        // HSL sliders for the selected band handled by QualityHslBandPicker above
        Text("")
    } else if (selectedTool == "crop") {
        // Crop opens the existing interactive crop mode — no slider.
        Text("")
    } else {
        Text(
            "${selectedTool.capitalize()} is not available for this target.",
            color = ApexPalette.TextTertiary, fontSize = 10.sp
        )
    }
}

/** HSL band picker: 7 colours (Red, Yellow, Green, Cyan, Blue, Magenta + All), each H/S/L. */
@Composable
private fun QualityHslBandPicker(
    adjustments: com.apexstudio.app.domain.model.SelectiveHslAdjustments,
    onUpdate: ((com.apexstudio.app.domain.model.SelectiveHslAdjustments) -> com.apexstudio.app.domain.model.SelectiveHslAdjustments) -> Unit
) {
    var selectedRange by remember { mutableStateOf(HslColorRange.ALL) }
    val selectedAdjustment = adjustments.forRange(selectedRange)

    QualitySectionTitle("SELECTIVE HSL")
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        HslColorRange.values().forEach { range ->
            val selected = range == selectedRange
            Column(
                modifier = Modifier
                    .width(48.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (selected) ApexPalette.NeonCyan.copy(alpha = 0.14f) else ApexPalette.BgElevated)
                    .border(
                        1.dp,
                        if (selected) ApexPalette.NeonCyan else ApexPalette.BorderGlass,
                        RoundedCornerShape(10.dp)
                    )
                    .clickable { selectedRange = range }
                    .padding(vertical = 7.dp)
                    .testTag("quality_hsl_range_${range.name.lowercase()}"),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                HslColorSwatch(range = range, selected = selected)
                Text(
                    range.displayName,
                    color = if (selected) ApexPalette.NeonCyan else ApexPalette.TextSecondary,
                    fontSize = 9.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1
                )
            }
        }
    }
    Spacer(Modifier.height(8.dp))

    QualityHslSlider(
        id = "hue",
        title = "Hue Shift",
        value = selectedAdjustment.hueShift.coerceIn(-180f, 180f),
        range = -180f..180f,
        formatted = "%+.0f°".format(selectedAdjustment.hueShift.coerceIn(-180f, 180f)),
        onValueChange = { value ->
            onUpdate { current -> current.updateRange(selectedRange) { it.copy(hueShift = value.coerceIn(-180f, 180f)) } }
        },
        testTag = "quality_hsl_hue"
    )
    QualityHslSlider(
        id = "saturation",
        title = "Saturation",
        value = selectedAdjustment.saturation.coerceIn(-1f, 1f),
        range = -1f..1f,
        formatted = "%+.0f%%".format(selectedAdjustment.saturation.coerceIn(-1f, 1f) * 100f),
        onValueChange = { value ->
            onUpdate { current -> current.updateRange(selectedRange) { it.copy(saturation = value.coerceIn(-1f, 1f)) } }
        },
        testTag = "quality_hsl_saturation"
    )
    QualityHslSlider(
        id = "lightness",
        title = "Lightness",
        value = selectedAdjustment.lightness.coerceIn(-1f, 1f),
        range = -1f..1f,
        formatted = "%+.0f%%".format(selectedAdjustment.lightness.coerceIn(-1f, 1f) * 100f),
        onValueChange = { value ->
            onUpdate { current -> current.updateRange(selectedRange) { it.copy(lightness = value.coerceIn(-1f, 1f)) } }
        },
        testTag = "quality_hsl_lightness"
    )
}

/** Enhance tab: Original / HD / UltraHD / Portrait + Smart Enhance % progress. */
@Composable
private fun QualityEnhanceTab(
    state: EditorState,
    vm: EditorViewModel,
    adjustments: VideoAdjustments,
    overlayTarget: Boolean,
    enhanceMode: Int,
    smartStrength: Float,
    smartProgress: Float,
    smartBusy: Boolean,
    onModeChange: (Int) -> Unit,
    onSmartStrengthChange: (Float) -> Unit,
    onSmartProgressChange: (Float) -> Unit,
    onSmartBusyChange: (Boolean) -> Unit
) {
    QualitySectionTitle("ENHANCE")

    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf(
            0 to "Original",
            1 to "HD",
            2 to "UltraHD",
            3 to "Portrait"
        ).forEach { (mode, label) ->
            val selected = enhanceMode == mode
            QualityChip(
                label = label,
                selected = selected,
                testTag = "quality_enhance_$label"
            ) {
                onModeChange(mode)
                when (mode) {
                    0 -> {
                        // Original: reset grade
                        if (!overlayTarget) vm.updateColourAdjustments { VideoAdjustments() }
                        vm.updateExport { it.copy(hdVideoEnabled = false, ultraSmooth = false) }
                    }
                    1 -> {
                        // HD: hdVideoEnabled export + colour lift
                        if (!overlayTarget) {
                            vm.updateColourAdjustments { com.apexstudio.app.ui.screens.editor.pixelHdAdjustments(it, 0.5f) }
                        }
                        vm.updateExport { it.copy(hdVideoEnabled = true, ultraSmooth = false) }
                    }
                    2 -> {
                        // UltraHD: Ultra Smooth HDR + 60fps
                        if (!overlayTarget) {
                            vm.updateColourAdjustments { com.apexstudio.app.ui.screens.editor.ultraSmoothHdrAdjustments(it, 0.7f) }
                        }
                        vm.updateExport { it.copy(frameRate = 60, ultraSmooth = true, quality = ExportQuality.HIGH) }
                    }
                    3 -> {
                        // Portrait: beauty portrait look
                        if (!overlayTarget) {
                            vm.updateColourAdjustments { it.copy(
                                denoise = 0.25f, clarity = 0.15f, vibrance = 0.15f,
                                saturation = 1.08f, contrast = 1.03f, glow = 0.3f
                            )}
                        }
                        vm.updateExport { it.copy(hdVideoEnabled = false, ultraSmooth = false) }
                    }
                }
            }
        }
    }
    Spacer(Modifier.height(10.dp))

    // Smart Enhance with processing % progress
    QualitySectionTitle("SMART ENHANCE")
    Text(
        "One-tap AI colour + clarity lift. Strength drags the preview live; " +
            "Apply writes the grade and shows processing progress.",
        color = ApexPalette.TextSecondary, fontSize = 10.sp
    )
    Spacer(Modifier.height(6.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        QualityChip("Halka", smartStrength == 0.4f) {
            onSmartStrengthChange(0.4f)
            vm.applyColourAutoLive(ColourAutoMode.AUTO_ENHANCE, 0.4f)
        }
        QualityChip("Darmiyana", smartStrength == 0.7f) {
            onSmartStrengthChange(0.7f)
            vm.applyColourAutoLive(ColourAutoMode.AUTO_ENHANCE, 0.7f)
        }
        QualityChip("Full", smartStrength == 1f) {
            onSmartStrengthChange(1f)
            vm.applyColourAutoLive(ColourAutoMode.AUTO_ENHANCE, 1f)
        }
    }
    Spacer(Modifier.height(6.dp))
    QualityToolSlider(
        label = "Smart strength",
        valueText = "%.0f%%".format(smartStrength * 100),
        value = smartStrength,
        range = 0f..1f,
        onChange = {
            onSmartStrengthChange(it)
            vm.applyColourAutoLive(ColourAutoMode.AUTO_ENHANCE, it)
        },
        onReset = { onSmartStrengthChange(1f) },
        labelTestTag = "quality_smart_strength"
    )
    Spacer(Modifier.height(6.dp))
    QualityApplyButton(
        label = if (smartBusy || state.colourAutoBusy) "Processing…" else "Apply Smart Enhance",
        enabled = !smartBusy && !state.colourAutoBusy,
        testTag = "quality_smart_apply"
    ) {
        onSmartBusyChange(true)
        vm.applyColourAuto(ColourAutoMode.AUTO_ENHANCE, smartStrength)
        // Simulate processing progress for UI feedback; real export progress
        // is reported by ExportState when the export row is used.
        vm.viewModelScope.launch {
            delay(800)
            onSmartProgressChange(40f)
            delay(800)
            onSmartProgressChange(80f)
            delay(400)
            onSmartProgressChange(100f)
            onSmartBusyChange(false)
        }
    }
    if (smartProgress > 0f) {
        Spacer(Modifier.height(6.dp))
        LinearProgressIndicator(
            progress = smartProgress / 100f,
            modifier = Modifier.fillMaxWidth().height(4.dp),
            color = ApexPalette.NeonCyan
        )
        Text(
            "Processing ${smartProgress.toInt()}%",
            color = ApexPalette.TextSecondary,
            fontSize = 10.sp
        )
    }
    state.colourAutoStatus?.let { status ->
        Spacer(Modifier.height(6.dp))
        Text(status, color = ApexPalette.NeonAmber, fontSize = 10.sp)
    }
}

/** Export tab: real export row wired to startWholeProjectExport(). */
@Composable
private fun QualityExportTab(
    state: EditorState,
    vm: EditorViewModel,
    exportState: com.apexstudio.app.presentation.state.ExportState,
    settings: com.apexstudio.app.domain.model.ExportSettings,
    onExport: () -> Unit
) {
    QualitySectionTitle("EXPORT")
    Text(
        "Export the edited clip/project with the current quality settings. " +
            "Preview and export share the same grade parameters.",
        color = ApexPalette.TextSecondary, fontSize = 10.sp
    )
    Spacer(Modifier.height(10.dp))

    // Resolution / quality / frame rate chips (export settings, real)
    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items(ExportResolution.supported, key = { it }) { resolution ->
            QualityChip(resolution, settings.resolution == resolution) {
                vm.updateExport { it.copy(resolution = resolution) }
            }
        }
    }
    Spacer(Modifier.height(6.dp))
    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items(listOf(24, 30, 60), key = { it.toString() }) { fps ->
            QualityChip("$fps fps", settings.frameRate == fps) {
                vm.updateExport {
                    it.copy(frameRate = fps, ultraSmooth = it.ultraSmooth && fps == 60)
                }
            }
        }
        items(ExportQuality.entries, key = { it.name }) { quality ->
            QualityChip(quality.label, settings.quality == quality) {
                vm.updateExport { it.copy(quality = quality) }
            }
        }
    }
    Spacer(Modifier.height(10.dp))

    // Real export row — wired to startWholeProjectExport()
    val isExporting = exportState.isExporting
    QualityApplyButton(
        label = if (isExporting) "Exporting…" else "Export video",
        enabled = !isExporting,
        testTag = "quality_export_row"
    ) {
        onExport()
        vm.startWholeProjectExport()
    }
    if (isExporting) {
        Spacer(Modifier.height(8.dp))
        LinearProgressIndicator(
            progress = exportState.progress.coerceIn(0f, 1f),
            modifier = Modifier.fillMaxWidth().height(4.dp),
            color = ApexPalette.NeonAmber
        )
        Text(
            "${exportState.stage ?: "Preparing"} · ${(exportState.progress * 100).toInt()}%",
            color = ApexPalette.TextSecondary,
            fontSize = 10.sp
        )
    }
    exportState.error?.let { error ->
        Spacer(Modifier.height(6.dp))
        Text("Export error: $error", color = ApexPalette.Danger, fontSize = 10.sp)
    }
    exportState.outputUri?.let { uri ->
        Spacer(Modifier.height(6.dp))
        Text("Exported: $uri", color = ApexPalette.Success, fontSize = 10.sp)
    }
}

/** Section title with premium styling. */
@Composable
private fun QualitySectionTitle(title: String) {
    Text(
        title,
        color = ApexPalette.TextSecondary,
        fontSize = 9.sp,
        fontWeight = FontWeight.Bold
    )
    Spacer(Modifier.height(6.dp))
}

/** Premium chip with tinted fill and border. */
@Composable
private fun QualityChip(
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

/** Circular icon tool with label under it — matches ColourPanel style. */
@Composable
private fun QualityCircularTool(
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

/** Single slider under the selected tool, with per-tool reset. */
@Composable
private fun QualityToolSlider(
    label: String,
    valueText: String,
    value: Float,
    range: kotlin.ranges.ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
    onReset: () -> Unit,
    labelTestTag: String? = "quality_active_tool"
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

/** HSL slider row with value text. */
@Composable
private fun QualityHslSlider(
    id: String,
    title: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    formatted: String,
    onValueChange: (Float) -> Unit,
    testTag: String? = null
) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(title, color = ApexPalette.TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            Text(formatted, color = ApexPalette.NeonCyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
        Box(
            modifier = Modifier
                .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
                .fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            Slider(
                value = value,
                onValueChange = onValueChange,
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
}

/** Premium apply button. */
@Composable
private fun QualityApplyButton(
    label: String,
    enabled: Boolean,
    testTag: String? = null,
    onClick: () -> Unit
) {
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

/** Morandi / custom filter chip with colour swatch. */
@Composable
private fun QualityFilterChip(
    name: String,
    color: Color,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .width(76.dp)
            .clickable { onClick() }
            .testTag(testTag)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(color.copy(alpha = 0.35f))
                .border(
                    if (selected) 2.dp else 0.5.dp,
                    if (selected) ApexPalette.NeonCyan else ApexPalette.BorderGlass,
                    RoundedCornerShape(10.dp)
                )
        ) {
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(color)
                    .border(1.dp, Color.White, CircleShape)
                    .align(Alignment.Center)
            )
        }
        Spacer(Modifier.height(3.dp))
        Text(
            name,
            color = if (selected) ApexPalette.NeonCyan else ApexPalette.TextPrimary,
            fontSize = 9.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2
        )
    }
}

/** HSL colour range swatch. */
@Composable
private fun HslColorSwatch(range: HslColorRange, selected: Boolean) {
    val color = when (range) {
        HslColorRange.ALL -> Color(0xFFFFFFFF)
        HslColorRange.RED -> Color(0xFFFF5267)
        HslColorRange.YELLOW -> Color(0xFFF4D34E)
        HslColorRange.GREEN -> Color(0xFF54D68A)
        HslColorRange.CYAN -> Color(0xFF43CED6)
        HslColorRange.BLUE -> Color(0xFF5C8BFF)
        HslColorRange.MAGENTA -> Color(0xFFE16AD6)
    }
    Spacer(
        modifier = Modifier
            .size(20.dp)
            .clip(CircleShape)
            .background(color)
            .border(if (selected) 2.dp else 1.dp, if (selected) ApexPalette.TextPrimary else color.copy(alpha = 0.5f), CircleShape)
    )
}

private fun String.capitalize(): String = if (isEmpty()) this else this[0].uppercase() + substring(1)
