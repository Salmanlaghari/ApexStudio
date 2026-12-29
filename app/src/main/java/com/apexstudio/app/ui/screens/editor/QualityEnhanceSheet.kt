package com.apexstudio.app.ui.screens.editor

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.BlurOn
import androidx.compose.material.icons.filled.ChangeHistory
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Colorize
import androidx.compose.material.icons.filled.Compare
import androidx.compose.material.icons.filled.Contrast
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.Diamond
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Flare
import androidx.compose.material.icons.filled.Gradient
import androidx.compose.material.icons.filled.Hd
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.NoteAdd
import androidx.compose.material.icons.filled.Opacity
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Redo
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.SentimentSatisfiedAlt
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material.icons.filled.Vignette
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.apexstudio.app.data.filter.FilterPreset
import com.apexstudio.app.data.filter.LutFilterEngine
import com.apexstudio.app.data.fx.FxPreset
import com.apexstudio.app.domain.model.VideoAdjustments
import com.apexstudio.app.domain.quality.QualityAdjustField
import com.apexstudio.app.domain.quality.QualityAdjustGroup
import com.apexstudio.app.domain.quality.QualityEnhanceMode
import com.apexstudio.app.domain.quality.QualityEnhanceSubTab
import com.apexstudio.app.domain.quality.QualityEnhanceTab
import com.apexstudio.app.domain.quality.QualityExportSelection
import com.apexstudio.app.domain.quality.QualityFilterCategory
import com.apexstudio.app.domain.quality.resolveQualityFilterCategory
import com.apexstudio.app.presentation.state.EditorState
import com.apexstudio.app.presentation.viewmodel.ColourAutoMode
import com.apexstudio.app.presentation.viewmodel.EditorViewModel
import com.apexstudio.app.presentation.viewmodel.VideoUpscaleUiState
import com.apexstudio.app.presentation.viewmodel.applyColourAuto
import com.apexstudio.app.presentation.viewmodel.applyColourAutoLive
import com.apexstudio.app.presentation.viewmodel.applyQualityEnhanceMode
import com.apexstudio.app.presentation.viewmodel.applyQualityExportSelection
import com.apexstudio.app.presentation.viewmodel.cancelExistingVideoUpscale
import com.apexstudio.app.presentation.viewmodel.closeQualityEnhancePanel
import com.apexstudio.app.presentation.viewmodel.redo
import com.apexstudio.app.presentation.viewmodel.resetQualityAdjustField
import com.apexstudio.app.presentation.viewmodel.restoreQualityAdjustments
import com.apexstudio.app.presentation.viewmodel.selectFilter
import com.apexstudio.app.presentation.viewmodel.selectFx
import com.apexstudio.app.presentation.viewmodel.setCropMode
import com.apexstudio.app.presentation.viewmodel.setFilterIntensity
import com.apexstudio.app.presentation.viewmodel.setFxIntensity
import com.apexstudio.app.presentation.viewmodel.setQualitySplitCompare
import com.apexstudio.app.presentation.viewmodel.startExport
import com.apexstudio.app.presentation.viewmodel.undo
import com.apexstudio.app.presentation.viewmodel.updateColourAdjustments
import com.apexstudio.app.ui.screens.export.saveCompletedExportToGallery
import com.apexstudio.app.ui.screens.export.shareCompletedExport
import com.apexstudio.app.ui.theme.EditorPalette
import kotlin.math.roundToInt

/** Purple accent reserved for the Koloro + Wink Quality Enhance entry & sheet. */
val QualityAccentPurple = Color(0xFFA855F7)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QualityEnhanceSheetOverlay(
    state: EditorState,
    vm: EditorViewModel,
    filterEngine: LutFilterEngine,
    onOpenExport: () -> Unit
) {
    if (!state.qualityEnhancePanelOpen) return
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val exportState by vm.export.collectAsStateWithLifecycle()
    val upscaleUi by vm.videoUpscaleUi.collectAsStateWithLifecycle()

    var pendingGallerySave by remember { mutableStateOf(false) }
    var pendingShareAfterExport by remember { mutableStateOf(false) }
    var exportSawRunning by remember { mutableStateOf(false) }

    // Track whether the triggered export has actually started running so we never
    // mistake a previous completed outputUri for the new export.
    LaunchedEffect(exportState.isExporting) {
        if (exportState.isExporting) exportSawRunning = true
    }

    // Complete deferred Gallery save or Share once the new real export finishes.
    LaunchedEffect(exportState.outputUri, exportState.isExporting, exportState.error, exportSawRunning) {
        val output = exportState.outputUri
        if (exportSawRunning && !exportState.isExporting && output != null) {
            exportSawRunning = false
            if (pendingGallerySave) {
                pendingGallerySave = false
                val result = saveCompletedExportToGallery(context, output)
                result.onSuccess {
                    Toast.makeText(context, "Saved successfully", Toast.LENGTH_SHORT).show()
                }.onFailure { err ->
                    Toast.makeText(context, err.message ?: "Save failed", Toast.LENGTH_LONG).show()
                }
            }
            if (pendingShareAfterExport) {
                pendingShareAfterExport = false
                runCatching { shareCompletedExport(context, output) }
                    .onFailure { err ->
                        Toast.makeText(context, err.message ?: "Share failed", Toast.LENGTH_LONG).show()
                    }
            }
        } else if (exportSawRunning && !exportState.isExporting && exportState.error != null) {
            exportSawRunning = false
            if (pendingGallerySave || pendingShareAfterExport) {
                pendingGallerySave = false
                pendingShareAfterExport = false
                Toast.makeText(context, exportState.error, Toast.LENGTH_LONG).show()
            }
        }
    }

    val allFilters = remember(state.customImportedLuts, filterEngine) {
        (state.customImportedLuts + filterEngine.manifest.filters).distinctBy { it.id }
    }
    val customFilterIds = remember(state.customImportedLuts) {
        state.customImportedLuts.map { it.id }.toSet()
    }

    ModalBottomSheet(
        onDismissRequest = { vm.closeQualityEnhancePanel() },
        sheetState = sheetState,
        containerColor = EditorPalette.BgSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            // Drag handle so the sheet is visibly grabbable and dismissable.
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                Box(
                    modifier = Modifier
                        .size(36.dp, 4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(EditorPalette.TextSecondary.copy(alpha = 0.32f))
                )
            }
            QualityEnhanceSheetContent(
                state = state,
                allFilters = allFilters,
                customFilterIds = customFilterIds,
                upscaleUi = upscaleUi,
                isExporting = exportState.isExporting,
                exportProgress = exportState.progress,
                hasCompletedExport = exportState.outputUri != null,
                onClose = { vm.closeQualityEnhancePanel() },
                onUndo = { vm.undo() },
                onRedo = { vm.redo() },
                onCompareToggle = { enabled, pos -> vm.setQualitySplitCompare(enabled, pos) },
                onSelectFilter = { id -> vm.selectFilter(id, state.filterIntensity) },
                onFilterIntensityChange = { vm.setFilterIntensity(it) },
                onSelectFx = { id -> vm.selectFx(id, state.fxIntensity) },
                onFxIntensityChange = { vm.setFxIntensity(it) },
                onAdjustChange = { field, value ->
                    vm.updateColourAdjustments { field.applyDisplayValue(it, value) }
                },
                onAdjustReset = { field -> vm.resetQualityAdjustField(field) },
                onAdjustRestore = { snapshot -> vm.restoreQualityAdjustments(snapshot) },
                onHslUpdate = { update ->
                    vm.updateColourAdjustments { it.copy(selectiveHsl = update(it.selectiveHsl)) }
                },
                onOpenCrop = {
                    vm.closeQualityEnhancePanel()
                    vm.setCropMode(true)
                },
                onApplyEnhanceMode = { mode, fps, is4k ->
                    val status = vm.applyQualityEnhanceMode(mode, upscaleFpsCap = fps, upscale4k = is4k)
                    if (status != null) {
                        Toast.makeText(context, status, Toast.LENGTH_SHORT).show()
                    }
                },
                onCancelUpscale = { vm.cancelExistingVideoUpscale() },
                onSmartEnhance = { strength ->
                    vm.applyColourAuto(ColourAutoMode.AUTO_ENHANCE, strength)
                },
                onSmartEnhanceLive = { strength ->
                    vm.applyColourAutoLive(ColourAutoMode.AUTO_ENHANCE, strength)
                },
                onNextExport = { selection ->
                    vm.applyQualityExportSelection(selection)
                    vm.closeQualityEnhancePanel()
                    onOpenExport()
                },
                onSaveToGallery = { selection ->
                    vm.applyQualityExportSelection(selection)
                    val res = selection.resolution ?: exportState.settings.resolution
                    val fps = selection.fps ?: exportState.settings.frameRate
                    val output = exportState.outputUri
                    if (output != null && selection.resolution == null && selection.fps == null) {
                        val result = saveCompletedExportToGallery(context, output)
                        result.onSuccess {
                            Toast.makeText(context, "Saved successfully", Toast.LENGTH_SHORT).show()
                        }.onFailure { err ->
                            Toast.makeText(context, err.message ?: "Save failed", Toast.LENGTH_LONG).show()
                        }
                    } else {
                        exportSawRunning = false
                        pendingGallerySave = true
                        Toast.makeText(context, "Exporting $res · ${fps}fps…", Toast.LENGTH_SHORT).show()
                        vm.startExport(resolution = res, fps = fps)
                    }
                },
                onShareExport = { selection ->
                    vm.applyQualityExportSelection(selection)
                    val res = selection.resolution ?: exportState.settings.resolution
                    val fps = selection.fps ?: exportState.settings.frameRate
                    val output = exportState.outputUri
                    if (output != null && selection.resolution == null && selection.fps == null) {
                        runCatching { shareCompletedExport(context, output) }
                            .onFailure { err ->
                                Toast.makeText(context, err.message ?: "Share failed", Toast.LENGTH_LONG).show()
                            }
                    } else {
                        exportSawRunning = false
                        pendingShareAfterExport = true
                        Toast.makeText(context, "Preparing export to share…", Toast.LENGTH_SHORT).show()
                        vm.startExport(resolution = res, fps = fps)
                    }
                }
            )
        }
    }
}

@Composable
internal fun QualityEnhanceSheetContent(
    state: EditorState,
    allFilters: List<FilterPreset>,
    customFilterIds: Set<String>,
    upscaleUi: VideoUpscaleUiState,
    isExporting: Boolean,
    exportProgress: Float,
    hasCompletedExport: Boolean,
    onClose: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onCompareToggle: (Boolean, Float) -> Unit,
    onSelectFilter: (String?) -> Unit,
    onFilterIntensityChange: (Float) -> Unit,
    onSelectFx: (String?) -> Unit,
    onFxIntensityChange: (Float) -> Unit,
    onAdjustChange: (QualityAdjustField, Int) -> Unit,
    onAdjustReset: (QualityAdjustField) -> Unit,
    onAdjustRestore: (VideoAdjustments) -> Unit,
    onHslUpdate: ((com.apexstudio.app.domain.model.SelectiveHslAdjustments) -> com.apexstudio.app.domain.model.SelectiveHslAdjustments) -> Unit,
    onOpenCrop: () -> Unit,
    onApplyEnhanceMode: (QualityEnhanceMode, Int, Boolean) -> Unit,
    onCancelUpscale: () -> Unit,
    onSmartEnhance: (Float) -> Unit,
    onSmartEnhanceLive: (Float) -> Unit,
    onNextExport: (QualityExportSelection) -> Unit,
    onSaveToGallery: (QualityExportSelection) -> Unit,
    onShareExport: (QualityExportSelection) -> Unit
) {
    var activeTab by remember { mutableStateOf(QualityEnhanceTab.FILTERS) }
    var compareEnabled by remember { mutableStateOf(state.adjustments.splitMode == 1) }
    var compareSplit by remember { mutableFloatStateOf(state.adjustments.splitPosition.coerceIn(0.05f, 0.95f)) }
    var exportSelection by remember { mutableStateOf(QualityExportSelection()) }
    var selectedEnhanceMode by remember { mutableStateOf(QualityEnhanceMode.ORIGINAL) }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 470.dp)
            .testTag("quality_enhance_sheet"),
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        color = EditorPalette.BgSurface,
        border = BorderStroke(1.dp, QualityAccentPurple.copy(alpha = 0.4f))
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Header + Undo/Redo + Before/After split compare + Close
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.AutoAwesome,
                    contentDescription = null,
                    tint = QualityAccentPurple,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "Quality",
                    color = EditorPalette.TextPrimary,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.width(6.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(QualityAccentPurple.copy(alpha = 0.22f))
                        .border(1.dp, QualityAccentPurple, RoundedCornerShape(6.dp))
                        .padding(horizontal = 5.dp, vertical = 1.dp)
                ) {
                    Text("HD", color = QualityAccentPurple, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
                }
                Spacer(Modifier.weight(1f))
                IconButton(
                    onClick = {
                        val next = !compareEnabled
                        compareEnabled = next
                        onCompareToggle(next, compareSplit)
                    },
                    modifier = Modifier.testTag("quality_compare_toggle")
                ) {
                    Icon(
                        imageVector = Icons.Default.Compare,
                        contentDescription = "Before and after split compare",
                        tint = if (compareEnabled) QualityAccentPurple else EditorPalette.TextSecondary
                    )
                }
                IconButton(
                    onClick = onUndo,
                    enabled = state.canUndo,
                    modifier = Modifier.testTag("quality_undo_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Undo,
                        contentDescription = "Undo",
                        tint = if (state.canUndo) EditorPalette.TextPrimary else EditorPalette.TextSecondary.copy(alpha = 0.4f)
                    )
                }
                IconButton(
                    onClick = onRedo,
                    enabled = state.canRedo,
                    modifier = Modifier.testTag("quality_redo_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Redo,
                        contentDescription = "Redo",
                        tint = if (state.canRedo) EditorPalette.TextPrimary else EditorPalette.TextSecondary.copy(alpha = 0.4f)
                    )
                }
                IconButton(onClick = onClose, modifier = Modifier.testTag("quality_close_button")) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close Quality Enhance",
                        tint = EditorPalette.TextPrimary
                    )
                }
            }

            // Live Before/After split drag control
            if (compareEnabled) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(EditorPalette.BgBase)
                        .padding(horizontal = 14.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Before", color = EditorPalette.TextSecondary, fontSize = 11.sp)
                    Slider(
                        value = compareSplit,
                        onValueChange = { pos ->
                            compareSplit = pos
                            onCompareToggle(true, pos)
                        },
                        valueRange = 0.05f..0.95f,
                        colors = SliderDefaults.colors(
                            thumbColor = QualityAccentPurple,
                            activeTrackColor = QualityAccentPurple
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 8.dp)
                            .testTag("quality_compare_slider")
                    )
                    Text("After", color = QualityAccentPurple, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                }
            }

            // Primary 4 tabs: Filters | Effects | Adjust | Enhance
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(EditorPalette.BgBase)
            ) {
                QualityEnhanceTab.entries.forEach { tab ->
                    val selected = tab == activeTab
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .clickable { activeTab = tab }
                            .testTag("quality_tab_${tab.name.lowercase()}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = tab.label,
                                color = if (selected) QualityAccentPurple else EditorPalette.TextSecondary,
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(4.dp))
                            Box(
                                modifier = Modifier
                                    .width(36.dp)
                                    .height(2.dp)
                                    .background(if (selected) QualityAccentPurple else Color.Transparent)
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = EditorPalette.BorderGlass)

            // Active tab body
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                when (activeTab) {
                    QualityEnhanceTab.FILTERS -> QualityFiltersTab(
                        allFilters = allFilters,
                        customFilterIds = customFilterIds,
                        thumbnails = state.filterThumbnails,
                        activeFilterId = state.activeFilterId,
                        intensity = state.filterIntensity,
                        onSelectFilter = onSelectFilter,
                        onIntensityChange = onFilterIntensityChange
                    )
                    QualityEnhanceTab.EFFECTS -> QualityEffectsTab(
                        activeFxId = state.activeFxId,
                        intensity = state.fxIntensity,
                        onSelectFx = onSelectFx,
                        onIntensityChange = onFxIntensityChange
                    )
                    QualityEnhanceTab.ADJUST -> QualityAdjustTab(
                        adjustments = state.adjustments,
                        onAdjustChange = onAdjustChange,
                        onAdjustReset = onAdjustReset,
                        onAdjustRestore = onAdjustRestore,
                        onHslUpdate = onHslUpdate,
                        onOpenCrop = onOpenCrop
                    )
                    QualityEnhanceTab.ENHANCE -> QualityEnhanceTabContent(
                        selectedMode = selectedEnhanceMode,
                        upscaleUi = upscaleUi,
                        colourAutoBusy = state.colourAutoBusy,
                        colourAutoStatus = state.colourAutoStatus,
                        exportSelection = exportSelection,
                        onSelectMode = { mode ->
                            selectedEnhanceMode = mode
                            onApplyEnhanceMode(
                                mode,
                                exportSelection.fps ?: 30,
                                exportSelection.resolution == "4K"
                            )
                        },
                        onCancelUpscale = onCancelUpscale,
                        onSmartEnhance = onSmartEnhance,
                        onSmartEnhanceLive = onSmartEnhanceLive
                    )
                }
            }

            HorizontalDivider(color = EditorPalette.BorderGlass)

            // Step 5: Manual resolution/fps + Next / Save / Ultra HD / Share
            QualityExportStrip(
                selection = exportSelection,
                isExporting = isExporting,
                exportProgress = exportProgress,
                hasCompletedExport = hasCompletedExport,
                onSelectionChange = { exportSelection = it },
                onNext = { onNextExport(exportSelection) },
                onSave = { onSaveToGallery(exportSelection) },
                onUltraHd = {
                    activeTab = QualityEnhanceTab.ENHANCE
                    selectedEnhanceMode = QualityEnhanceMode.ULTRA_HD
                    onApplyEnhanceMode(
                        QualityEnhanceMode.ULTRA_HD,
                        exportSelection.fps ?: 30,
                        exportSelection.resolution == "4K"
                    )
                },
                onShare = { onShareExport(exportSelection) }
            )
        }
    }
}

@Composable
private fun QualityFiltersTab(
    allFilters: List<FilterPreset>,
    customFilterIds: Set<String>,
    thumbnails: Map<String?, ImageBitmap>,
    activeFilterId: String?,
    intensity: Float,
    onSelectFilter: (String?) -> Unit,
    onIntensityChange: (Float) -> Unit
) {
    var category by remember { mutableStateOf(QualityFilterCategory.FEATURED) }
    val filtered = remember(allFilters, customFilterIds, category) {
        allFilters.filter { resolveQualityFilterCategory(it, customFilterIds) == category }
    }

    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(QualityFilterCategory.entries) { cat ->
            QualityChip(
                label = cat.label,
                selected = cat == category,
                tag = "quality_filter_cat_${cat.name.lowercase()}",
                onClick = { category = cat }
            )
        }
    }

    Spacer(Modifier.height(10.dp))

    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(end = 8.dp)
    ) {
        item {
            FilterThumbCard(
                label = "Original",
                bitmap = thumbnails[null],
                isOriginal = true,
                selected = activeFilterId == null,
                tag = "quality_filter_original",
                onClick = { onSelectFilter(null) }
            )
        }
        items(filtered, key = { it.id }) { preset ->
            FilterThumbCard(
                label = preset.name,
                bitmap = thumbnails[preset.id] ?: thumbnails[null],
                isOriginal = false,
                selected = activeFilterId == preset.id,
                tag = "quality_filter_${preset.id}",
                onClick = { onSelectFilter(preset.id) }
            )
        }
    }

    if (filtered.isEmpty()) {
        Spacer(Modifier.height(6.dp))
        Text(
            text = if (category == QualityFilterCategory.CUSTOM) {
                "No custom LUTs imported yet."
            } else {
                "No installed filters in ${category.label}."
            },
            color = EditorPalette.TextSecondary,
            fontSize = 11.sp
        )
    }

    Spacer(Modifier.height(8.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Intensity", color = EditorPalette.TextSecondary, fontSize = 12.sp)
        Spacer(Modifier.width(8.dp))
        Slider(
            value = intensity,
            onValueChange = onIntensityChange,
            valueRange = 0f..1f,
            colors = SliderDefaults.colors(
                thumbColor = QualityAccentPurple,
                activeTrackColor = QualityAccentPurple
            ),
            modifier = Modifier
                .weight(1f)
                .testTag("quality_filter_intensity_slider")
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = "${(intensity * 100f).roundToInt()}",
            color = EditorPalette.TextPrimary,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun FilterThumbCard(
    label: String,
    bitmap: ImageBitmap?,
    isOriginal: Boolean,
    selected: Boolean,
    tag: String,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .width(66.dp)
            .clickable(onClick = onClick)
            .testTag(tag),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(60.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(EditorPalette.BgBase)
                .border(
                    width = if (selected) 2.dp else 1.dp,
                    color = if (selected) QualityAccentPurple else EditorPalette.BorderGlass,
                    shape = RoundedCornerShape(10.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            if (isOriginal) {
                Icon(
                    imageVector = Icons.Default.Block,
                    contentDescription = "Original unfiltered video",
                    tint = if (selected) QualityAccentPurple else EditorPalette.TextPrimary,
                    modifier = Modifier.size(24.dp)
                )
            } else if (bitmap != null) {
                Image(
                    bitmap = bitmap,
                    contentDescription = label,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(60.dp)
                )
            } else {
                Icon(
                    imageVector = Icons.Default.AutoAwesome,
                    contentDescription = label,
                    tint = QualityAccentPurple.copy(alpha = 0.7f),
                    modifier = Modifier.size(22.dp)
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = label,
            color = if (selected) QualityAccentPurple else EditorPalette.TextPrimary,
            fontSize = 10.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun QualityEffectsTab(
    activeFxId: String?,
    intensity: Float,
    onSelectFx: (String?) -> Unit,
    onIntensityChange: (Float) -> Unit
) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            QualityChip(
                label = "None",
                selected = activeFxId == null,
                icon = Icons.Default.Block,
                tag = "quality_fx_none",
                onClick = { onSelectFx(null) }
            )
        }
        items(FxPreset.entries, key = { it.id }) { fx ->
            QualityChip(
                label = fx.label,
                selected = activeFxId == fx.id,
                tag = "quality_fx_${fx.id}",
                onClick = { onSelectFx(fx.id) }
            )
        }
    }
    Spacer(Modifier.height(10.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Intensity", color = EditorPalette.TextSecondary, fontSize = 12.sp)
        Spacer(Modifier.width(8.dp))
        Slider(
            value = intensity,
            onValueChange = onIntensityChange,
            valueRange = 0f..1f,
            colors = SliderDefaults.colors(
                thumbColor = QualityAccentPurple,
                activeTrackColor = QualityAccentPurple
            ),
            modifier = Modifier
                .weight(1f)
                .testTag("quality_fx_intensity_slider")
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = "${(intensity * 100f).roundToInt()}",
            color = EditorPalette.TextPrimary,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun QualityAdjustTab(
    adjustments: VideoAdjustments,
    onAdjustChange: (QualityAdjustField, Int) -> Unit,
    onAdjustReset: (QualityAdjustField) -> Unit,
    onAdjustRestore: (VideoAdjustments) -> Unit,
    onHslUpdate: ((com.apexstudio.app.domain.model.SelectiveHslAdjustments) -> com.apexstudio.app.domain.model.SelectiveHslAdjustments) -> Unit,
    onOpenCrop: () -> Unit
) {
    var activeGroup by remember { mutableStateOf(QualityAdjustGroup.DETAIL) }
    var selectedField by remember { mutableStateOf(QualityAdjustField.SHARPEN) }
    var showHsl by remember { mutableStateOf(false) }
    var showCurve by remember { mutableStateOf(false) }
    var fieldSnapshot by remember { mutableStateOf(adjustments) }

    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(QualityAdjustGroup.entries) { group ->
            QualityChip(
                label = group.label,
                selected = group == activeGroup,
                tag = "quality_adjust_group_${group.name.lowercase()}",
                onClick = {
                    activeGroup = group
                    showHsl = false
                    showCurve = false
                    val first = QualityAdjustField.entries.first { it.group == group }
                    selectedField = first
                    fieldSnapshot = adjustments
                }
            )
        }
    }

    Spacer(Modifier.height(8.dp))

    val groupFields = QualityAdjustField.entries.filter { it.group == activeGroup }
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(groupFields) { field ->
            QualityToolIconChip(
                label = field.label,
                icon = adjustIcon(field),
                selected = !showHsl && !showCurve && selectedField == field,
                edited = field.isEdited(adjustments),
                tag = "quality_adjust_tool_${field.name.lowercase()}",
                onClick = {
                    showHsl = false
                    showCurve = false
                    selectedField = field
                    fieldSnapshot = adjustments
                }
            )
        }
        if (activeGroup == QualityAdjustGroup.COLOUR) {
            item {
                QualityToolIconChip(
                    label = "Color/HSL",
                    icon = Icons.Default.Palette,
                    selected = showHsl,
                    edited = false,
                    tag = "quality_adjust_tool_hsl",
                    onClick = { showHsl = true; showCurve = false }
                )
            }
        }
        if (activeGroup == QualityAdjustGroup.EXTRA) {
            item {
                QualityToolIconChip(
                    label = "Curve",
                    icon = Icons.Default.ShowChart,
                    selected = showCurve,
                    edited = QualityAdjustField.SHADOWS.isEdited(adjustments) ||
                        QualityAdjustField.WHITES.isEdited(adjustments) ||
                        QualityAdjustField.BLACKS.isEdited(adjustments),
                    tag = "quality_adjust_tool_curve",
                    onClick = { showCurve = true; showHsl = false }
                )
            }
            item {
                QualityToolIconChip(
                    label = "Crop",
                    icon = Icons.Default.Crop,
                    selected = false,
                    edited = false,
                    tag = "quality_adjust_tool_crop",
                    onClick = onOpenCrop
                )
            }
        }
    }

    Spacer(Modifier.height(10.dp))

    when {
        showHsl -> {
            SelectiveHslControls(adjustments = adjustments.selectiveHsl, onUpdate = onHslUpdate)
        }
        showCurve -> {
            listOf(
                QualityAdjustField.SHADOWS,
                QualityAdjustField.WHITES,
                QualityAdjustField.BLACKS
            ).forEach { curveField ->
                val valInt = curveField.displayValue(adjustments)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        curveField.label,
                        color = EditorPalette.TextSecondary,
                        fontSize = 12.sp,
                        modifier = Modifier.width(64.dp)
                    )
                    Slider(
                        value = valInt.toFloat(),
                        onValueChange = { onAdjustChange(curveField, it.roundToInt()) },
                        valueRange = curveField.displayMin.toFloat()..curveField.displayMax.toFloat(),
                        colors = SliderDefaults.colors(
                            thumbColor = QualityAccentPurple,
                            activeTrackColor = QualityAccentPurple
                        ),
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        "$valInt",
                        color = EditorPalette.TextPrimary,
                        fontSize = 12.sp,
                        modifier = Modifier.width(34.dp)
                    )
                }
            }
        }
        else -> {
            val currentVal = selectedField.displayValue(adjustments)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = selectedField.label,
                    color = EditorPalette.TextPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "$currentVal",
                    color = QualityAccentPurple,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.testTag("quality_adjust_value")
                )
                Spacer(Modifier.weight(1f))
                IconButton(
                    onClick = { onAdjustReset(selectedField) },
                    modifier = Modifier.testTag("quality_adjust_reset")
                ) {
                    Icon(Icons.Default.RestartAlt, contentDescription = "Reset ${selectedField.label}", tint = EditorPalette.TextSecondary)
                }
                IconButton(
                    onClick = { onAdjustRestore(fieldSnapshot) },
                    modifier = Modifier.testTag("quality_adjust_cancel")
                ) {
                    Icon(Icons.Default.Close, contentDescription = "Cancel slider edit", tint = EditorPalette.TextSecondary)
                }
                IconButton(
                    onClick = { fieldSnapshot = adjustments },
                    modifier = Modifier.testTag("quality_adjust_apply")
                ) {
                    Icon(Icons.Default.Check, contentDescription = "Apply slider edit", tint = QualityAccentPurple)
                }
            }
            Slider(
                value = currentVal.toFloat(),
                onValueChange = { onAdjustChange(selectedField, it.roundToInt()) },
                valueRange = selectedField.displayMin.toFloat()..selectedField.displayMax.toFloat(),
                colors = SliderDefaults.colors(
                    thumbColor = QualityAccentPurple,
                    activeTrackColor = QualityAccentPurple
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("quality_adjust_slider")
            )
        }
    }
}

@Composable
private fun QualityEnhanceTabContent(
    selectedMode: QualityEnhanceMode,
    upscaleUi: VideoUpscaleUiState,
    colourAutoBusy: Boolean,
    colourAutoStatus: String?,
    exportSelection: QualityExportSelection,
    onSelectMode: (QualityEnhanceMode) -> Unit,
    onCancelUpscale: () -> Unit,
    onSmartEnhance: (Float) -> Unit,
    onSmartEnhanceLive: (Float) -> Unit
) {
    var subTab by remember { mutableStateOf(QualityEnhanceSubTab.QUALITY_ENHANCER) }
    var smartIntensity by remember { mutableFloatStateOf(0.75f) }
    var smartApplied by remember { mutableStateOf(false) }

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        QualityEnhanceSubTab.entries.forEach { st ->
            QualityChip(
                label = st.label,
                selected = st == subTab,
                tag = "quality_enhance_subtab_${st.name.lowercase()}",
                onClick = { subTab = st }
            )
        }
    }

    Spacer(Modifier.height(10.dp))

    when (subTab) {
        QualityEnhanceSubTab.QUALITY_ENHANCER -> {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                QualityEnhanceMode.entries.forEach { mode ->
                    val selected = mode == selectedMode
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .height(74.dp)
                            .clickable(enabled = !upscaleUi.processing || mode == QualityEnhanceMode.ULTRA_HD) {
                                onSelectMode(mode)
                            }
                            .testTag("quality_enhance_card_${mode.name.lowercase()}"),
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) QualityAccentPurple.copy(alpha = 0.2f) else EditorPalette.BgBase,
                        border = BorderStroke(
                            if (selected) 1.5.dp else 1.dp,
                            if (selected) QualityAccentPurple else EditorPalette.BorderGlass
                        )
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                            modifier = Modifier.padding(4.dp)
                        ) {
                            Icon(
                                imageVector = enhanceIcon(mode),
                                contentDescription = mode.label,
                                tint = if (selected) QualityAccentPurple else EditorPalette.TextPrimary,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = mode.label,
                                color = if (selected) QualityAccentPurple else EditorPalette.TextPrimary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            if (upscaleUi.processing) {
                Spacer(Modifier.height(10.dp))
                val pct = (upscaleUi.progress01 * 100f).roundToInt().coerceIn(0, 100)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Ultra HD processing $pct%" +
                            (upscaleUi.etaSec?.let { " · ${it}s left" } ?: ""),
                        color = EditorPalette.TextPrimary,
                        fontSize = 12.sp,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedButton(
                        onClick = onCancelUpscale,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("quality_upscale_cancel_button")
                    ) {
                        Text("Cancel", color = Color(0xFFF87171), fontSize = 12.sp)
                    }
                }
                Spacer(Modifier.height(4.dp))
                LinearProgressIndicator(
                    progress = { upscaleUi.progress01.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp)),
                    color = QualityAccentPurple,
                    trackColor = EditorPalette.BgBase
                )
            } else if (upscaleUi.message.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(upscaleUi.message, color = EditorPalette.TextSecondary, fontSize = 11.sp)
            }
            if (exportSelection.resolution == "4K" || exportSelection.fps == 60) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Ultra HD target: ${exportSelection.resolution ?: "HD"} · ${exportSelection.fps ?: 30}fps",
                    color = QualityAccentPurple,
                    fontSize = 10.sp
                )
            }
        }
        QualityEnhanceSubTab.SMART_ENHANCE -> {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Button(
                    onClick = {
                        smartApplied = true
                        onSmartEnhance(smartIntensity)
                    },
                    enabled = !colourAutoBusy,
                    colors = ButtonDefaults.buttonColors(containerColor = QualityAccentPurple),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("quality_smart_enhance_button")
                ) {
                    Icon(Icons.Default.AutoFixHigh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (colourAutoBusy) "Analyzing…" else "Auto Enhance")
                }
                Spacer(Modifier.width(10.dp))
                Text(
                    text = colourAutoStatus ?: "One-tap auto balance with manual intensity.",
                    color = EditorPalette.TextSecondary,
                    fontSize = 11.sp,
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Intensity", color = EditorPalette.TextSecondary, fontSize = 12.sp)
                Spacer(Modifier.width(8.dp))
                Slider(
                    value = smartIntensity,
                    onValueChange = { v ->
                        smartIntensity = v
                        if (smartApplied) onSmartEnhanceLive(v)
                    },
                    valueRange = 0f..1f,
                    colors = SliderDefaults.colors(
                        thumbColor = QualityAccentPurple,
                        activeTrackColor = QualityAccentPurple
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("quality_smart_enhance_slider")
                )
                Text(
                    "${(smartIntensity * 100f).roundToInt()}",
                    color = EditorPalette.TextPrimary,
                    fontSize = 12.sp
                )
            }
        }
    }
}

@Composable
private fun QualityExportStrip(
    selection: QualityExportSelection,
    isExporting: Boolean,
    exportProgress: Float,
    hasCompletedExport: Boolean,
    onSelectionChange: (QualityExportSelection) -> Unit,
    onNext: () -> Unit,
    onSave: () -> Unit,
    onUltraHd: () -> Unit,
    onShare: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(EditorPalette.BgBase)
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        if (isExporting) {
            LinearProgressIndicator(
                progress = { exportProgress.coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .padding(bottom = 6.dp),
                color = QualityAccentPurple
            )
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(QualityExportSelection.SUPPORTED_RESOLUTIONS) { res ->
                QualityChip(
                    label = res,
                    selected = selection.resolution == res,
                    tag = "quality_export_res_${res.lowercase()}",
                    onClick = {
                        onSelectionChange(
                            selection.copy(resolution = if (selection.resolution == res) null else res)
                        )
                    }
                )
            }
            items(QualityExportSelection.SUPPORTED_FPS) { fps ->
                QualityChip(
                    label = "${fps}fps",
                    selected = selection.fps == fps,
                    tag = "quality_export_fps_$fps",
                    onClick = {
                        onSelectionChange(
                            selection.copy(fps = if (selection.fps == fps) null else fps)
                        )
                    }
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            ExportActionButton(
                label = "Next",
                icon = Icons.Default.NoteAdd,
                tag = "quality_export_next",
                onClick = onNext
            )
            ExportActionButton(
                label = "Save",
                icon = Icons.Default.Download,
                accent = true,
                enabled = !isExporting,
                tag = "quality_export_save",
                onClick = onSave
            )
            ExportActionButton(
                label = "Ultra HD",
                icon = Icons.Default.HighQuality,
                tag = "quality_export_ultrahd",
                onClick = onUltraHd
            )
            ExportActionButton(
                label = "Share",
                icon = Icons.Default.Share,
                enabled = !isExporting,
                tag = "quality_export_share",
                onClick = onShare
            )
        }
    }
}

@Composable
private fun ExportActionButton(
    label: String,
    icon: ImageVector,
    tag: String,
    accent: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .width(72.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (accent) QualityAccentPurple.copy(alpha = 0.2f) else Color.Transparent)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 6.dp)
            .testTag(tag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = when {
                !enabled -> EditorPalette.TextSecondary.copy(alpha = 0.4f)
                accent -> QualityAccentPurple
                else -> EditorPalette.TextPrimary
            },
            modifier = Modifier.size(20.dp)
        )
        Text(
            text = label,
            color = when {
                !enabled -> EditorPalette.TextSecondary.copy(alpha = 0.4f)
                accent -> QualityAccentPurple
                else -> EditorPalette.TextSecondary
            },
            fontSize = 10.sp,
            fontWeight = if (accent) FontWeight.Bold else FontWeight.Medium
        )
    }
}

@Composable
private fun QualityChip(
    label: String,
    selected: Boolean,
    tag: String,
    icon: ImageVector? = null,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clickable(onClick = onClick)
            .testTag(tag),
        shape = RoundedCornerShape(18.dp),
        color = if (selected) QualityAccentPurple.copy(alpha = 0.22f) else EditorPalette.BgBase,
        border = BorderStroke(
            1.dp,
            if (selected) QualityAccentPurple else EditorPalette.BorderGlass
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (selected) QualityAccentPurple else EditorPalette.TextPrimary,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(Modifier.width(4.dp))
            }
            Text(
                text = label,
                color = if (selected) QualityAccentPurple else EditorPalette.TextPrimary,
                fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            )
        }
    }
}

@Composable
private fun QualityToolIconChip(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    edited: Boolean,
    tag: String,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .width(64.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) QualityAccentPurple.copy(alpha = 0.18f) else EditorPalette.BgBase)
            .border(
                1.dp,
                if (selected) QualityAccentPurple else EditorPalette.BorderGlass,
                RoundedCornerShape(10.dp)
            )
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp, horizontal = 4.dp)
            .testTag(tag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (selected) QualityAccentPurple else EditorPalette.TextPrimary,
                modifier = Modifier.size(18.dp)
            )
            if (edited) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .align(Alignment.TopEnd)
                        .clip(CircleShape)
                        .background(QualityAccentPurple)
                )
            }
        }
        Spacer(Modifier.height(2.dp))
        Text(
            text = label,
            color = if (selected) QualityAccentPurple else EditorPalette.TextSecondary,
            fontSize = 10.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private fun adjustIcon(field: QualityAdjustField): ImageVector = when (field) {
    QualityAdjustField.SHARPEN -> Icons.Default.ChangeHistory
    QualityAdjustField.STRUCTURE -> Icons.Default.Layers
    QualityAdjustField.CLARITY -> Icons.Default.Diamond
    QualityAdjustField.SATURATION -> Icons.Default.WaterDrop
    QualityAdjustField.VIBRANCE -> Icons.Default.Opacity
    QualityAdjustField.EXPOSURE -> Icons.Default.WbSunny
    QualityAdjustField.CONTRAST -> Icons.Default.Contrast
    QualityAdjustField.HIGHLIGHTS -> Icons.Default.Flare
    QualityAdjustField.TINT -> Icons.Default.Colorize
    QualityAdjustField.VIGNETTE -> Icons.Default.Vignette
    QualityAdjustField.GLOW -> Icons.Default.BlurOn
    QualityAdjustField.SHADOWS,
    QualityAdjustField.WHITES,
    QualityAdjustField.BLACKS -> Icons.Default.ShowChart
    QualityAdjustField.FADE -> Icons.Default.Gradient
}

private fun enhanceIcon(mode: QualityEnhanceMode): ImageVector = when (mode) {
    QualityEnhanceMode.ORIGINAL -> Icons.Default.Movie
    QualityEnhanceMode.HD -> Icons.Default.Hd
    QualityEnhanceMode.ULTRA_HD -> Icons.Default.HighQuality
    QualityEnhanceMode.PORTRAIT -> Icons.Default.SentimentSatisfiedAlt
}
