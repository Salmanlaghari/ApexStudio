package com.apexstudio.app.ui.screens.export

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.apexstudio.app.domain.model.ExportResolution
import com.apexstudio.app.domain.model.ExportSettings
import com.apexstudio.app.data.engine.AudioPlaybackMix
import com.apexstudio.app.data.export.ExportEngine
import com.apexstudio.app.data.export.FramePngExporter
import kotlinx.coroutines.launch
import com.apexstudio.app.data.export.EightKExportAvailability
import com.apexstudio.app.data.export.Export8kCapability
import com.apexstudio.app.data.export.exportTargetBitrate
import com.apexstudio.app.data.export.eightKCapabilityRequestForSettings
import androidx.media3.common.MimeTypes
import com.apexstudio.app.presentation.viewmodel.*
import com.apexstudio.app.presentation.viewmodel.EditorViewModel
import com.apexstudio.app.presentation.viewmodel.EditorViewModelFactory
import com.apexstudio.app.ui.components.GlassCard
import com.apexstudio.app.ui.theme.EditorPalette as ApexPalette
import com.apexstudio.app.ui.theme.ApexThemeTokens
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.withContext

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExportScreen(
    projectId: String,
    onBack: () -> Unit,
    onExport: () -> Unit,
    vm: EditorViewModel = viewModel(
        key = projectId,
        factory = EditorViewModelFactory(
            context = LocalContext.current.applicationContext,
            projectId = projectId
        )
    ),
    embedded: Boolean = false,
    onSettings: (() -> Unit)? = null,
    onOpenChromaKey: (() -> Unit)? = null
) {
    val export by vm.export.collectAsStateWithLifecycle()
    val editorState by vm.state.collectAsStateWithLifecycle()
    val audioState by vm.audio.collectAsStateWithLifecycle()
    var wholeProject by rememberSaveable(projectId) { mutableStateOf(false) }
    var exportScopeChosenByUser by rememberSaveable(projectId) { mutableStateOf(false) }
    val fxList = vm.fx.collectAsStateWithLifecycle().value
    val downloadedFxProfiles by com.apexstudio.app.data.fx.DownloadedEffectRepository.effects.collectAsStateWithLifecycle()
    val transitionsList = vm.transitions.collectAsStateWithLifecycle().value

    // Resolution / FPS / FX are now read from the ViewModel's
    // ExportSettings + activeFxId so the picker state survives
    // screen exit and matches what the export engine bakes in.
    // Previously the resolution and FPS lived in a local
    // `remember { mutableStateOf(...) }` that reset to "4K" / 60
    // every time the user re-opened the Export screen, and the
    // Motion Graphics chips had a hardcoded `selected = fx.id ==
    // "chrom"` (only one card ever highlighted) plus an empty
    // `.clickable { }` that did nothing.
    val storedResolution = export.settings.resolution
    val selectedResolution = ExportResolution.canonical(storedResolution)
    LaunchedEffect(storedResolution) {
        if (storedResolution != selectedResolution) {
            vm.updateExport { it.copy(resolution = selectedResolution) }
        }
    }
    val storedFrameRate = export.settings.frameRate
    val effectiveFrameRate = exportFrameRateForScope(storedFrameRate, wholeProject)
    val selectedFps = effectiveFrameRate.toFloat()
    LaunchedEffect(wholeProject, storedFrameRate) {
        if (effectiveFrameRate != storedFrameRate) {
            vm.updateExport { it.copy(frameRate = effectiveFrameRate) }
        }
    }
    val setProjectScope: (Boolean) -> Unit = { projectScope ->
        exportScopeChosenByUser = true
        val compatibleFrameRate = exportFrameRateForScope(export.settings.frameRate, projectScope)
        if (compatibleFrameRate != export.settings.frameRate) {
            vm.updateExport { it.copy(frameRate = compatibleFrameRate) }
        }
        wholeProject = projectScope
    }
    val activeFxId = editorState.activeFxId
    // Pro Phase 1: aspect ratio + bitrate from ExportSettings
    val selectedAspect = export.settings.aspectRatio
    val selectedBitrateMbps = export.settings.bitrateMbps
    // Live file-size estimate: bitrate x duration (was hardcoded "1.8 GB")
    val videoScope = videoExportScope(editorState)
    val selectedScopeBlockReason = selectedVideoExportUnsupportedReason(editorState)
    androidx.activity.compose.BackHandler {
        if (export.isExporting) vm.cancelCurrentExport() else onBack()
    }
    var shareError by remember { mutableStateOf<String?>(null) }
    var readyActionNotice by remember { mutableStateOf<String?>(null) }
    var advancedExpanded by rememberSaveable(projectId) { mutableStateOf(false) }
    // Studio export page: real PNG frame save (scale/background/metadata).
    val pngScope = rememberCoroutineScope()
    var pngScalePercent by rememberSaveable(projectId) { mutableIntStateOf(100) }
    var pngIncludeBackground by rememberSaveable(projectId) { mutableStateOf(true) }
    var pngWriteMetadata by rememberSaveable(projectId) { mutableStateOf(true) }
    var pngBusy by remember { mutableStateOf(false) }
    var pngMessage by remember { mutableStateOf<String?>(null) }
    val context = androidx.compose.ui.platform.LocalContext.current
    val projectFilterPreset = remember(context, editorState.activeFilterId) {
        val filterId = editorState.activeFilterId
        if (filterId == null) null else runCatching {
            com.apexstudio.app.data.filter.LutFilterEngine(context).manifest.filters
                .firstOrNull { it.id == filterId }
        }.getOrNull()
    }
    // Poori timeline duration (main + overlay/audio end), sirf V1 nahi:
    // estimate aur default scope dono isi se chalte hain.
    val timelineDurationMs = com.apexstudio.app.presentation.viewmodel.computeTimelineDurationMs(
        editorState.project?.clips.orEmpty().filter {
            it.trackIndex == 0 || it.trackIndex !in editorState.hiddenVideoLayers
        },
        editorState.project?.audioTracks.orEmpty(),
        editorState.project?.transitions.orEmpty()
    )
    val selectedQuality = export.settings.quality.label.lowercase()
    val renderedDurationMs = if (wholeProject) timelineDurationMs else videoScope.durationMs
    val outputBitrateBps = remember(selectedResolution, selectedFps, selectedQuality, selectedBitrateMbps) {
        exportTargetBitrate(ExportEngine.ExportConfig(
            resolution = selectedResolution,
            fps = selectedFps.toInt(),
            quality = selectedQuality,
            bitrateMbps = selectedBitrateMbps
        ))
    }
    val eightKRequest = remember(selectedAspect, export.settings.frameRate, selectedQuality, selectedBitrateMbps) {
        eightKCapabilityRequestForSettings(
            selectedAspect, export.settings.frameRate, selectedQuality, selectedBitrateMbps
        )
    }
    val eightKAvailability by produceState<EightKExportAvailability>(
        initialValue = EightKExportAvailability.Checking,
        key1 = context.applicationContext,
        key2 = eightKRequest
    ) {
        value = EightKExportAvailability.Checking
        value = Export8kCapability.probeAndCache(context, eightKRequest)
    }
    val checkedEightKAvailability = eightKAvailability
    val isPhotoExport = videoScope.baseClip?.type == com.apexstudio.app.domain.model.ClipType.IMAGE
    val photo8kUnavailableReason =
        "8K still-photo export is not available yet; the photo renderer is memory-limited to 4K. Choose 4K or lower."
    val eightKResolutionUnavailableReason = when {
        isPhotoExport -> photo8kUnavailableReason
        checkedEightKAvailability is EightKExportAvailability.Unsupported -> checkedEightKAvailability.reason
        checkedEightKAvailability == EightKExportAvailability.Checking -> "Checking device hardware, GPU, and memory support for 8K…"
        else -> null
    }
    val selectedEightKAvailability = if (isPhotoExport) {
        EightKExportAvailability.Unsupported(photo8kUnavailableReason)
    } else checkedEightKAvailability
    val hdrRequest = remember(selectedResolution, selectedAspect, export.settings.frameRate, selectedQuality, selectedBitrateMbps) {
        com.apexstudio.app.data.export.hdrCapabilityRequestForSettings(
            selectedResolution, selectedAspect, export.settings.frameRate, selectedQuality, selectedBitrateMbps
        )
    }
    val hdrCapability by produceState<com.apexstudio.app.data.export.HdrExportCapabilitySnapshot?>(
        initialValue = null,
        key1 = context.applicationContext,
        key2 = hdrRequest,
        key3 = isPhotoExport
    ) {
        value = com.apexstudio.app.data.export.DolbyVisionCapability.probeAndCache(
            context, hdrRequest, isPhotoExport
        )
    }
    val effectiveHdrMode = if (export.settings.dolbyVisionEnabled) {
        com.apexstudio.app.domain.model.HdrOutputMode.DOLBY_VISION
    } else {
        export.settings.hdrOutputMode
    }
    val projectBlockReason = wholeProjectExportUnsupportedReason(
        editorState, audioState, export.settings, projectFilterPreset, checkedEightKAvailability, hdrCapability
    )
    val selectedSettingsBlockReason = videoExportSettingsUnsupportedReason(
        selectedResolution, export.settings.frameRate, selectedQuality, selectedAspect, selectedBitrateMbps,
        eightKAvailability = selectedEightKAvailability,
        isPhotoExport = isPhotoExport,
        hdrOutputMode = effectiveHdrMode,
        hdrCapability = hdrCapability
    )
    val selectedBlockReason = selectedScopeBlockReason ?: selectedSettingsBlockReason
    // Default scope: poori timeline, jab tak user khud chip na tap kare.
    // Project async load hota hai, is liye inputs badalne par dobara
    // evaluate hota hai; user ki tap ke baad kabhi override nahi hota.
    val mainClipCount = projectMainExportClips(editorState).size
    LaunchedEffect(
        editorState.project?.id, mainClipCount, timelineDurationMs,
        videoScope.durationMs, projectBlockReason, exportScopeChosenByUser
    ) {
        if (!exportScopeChosenByUser && editorState.project != null) {
            wholeProject = defaultWholeProjectExport(
                mainClipCount = mainClipCount,
                timelineDurationMs = timelineDurationMs,
                selectedDurationMs = videoScope.durationMs,
                wholeProjectBlocked = projectBlockReason != null
            )
        }
    }
    val outputCodecLabel = when {
        selectedResolution != "8K" -> "H.264/AVC"
        isPhotoExport -> "8K photo unavailable"
        checkedEightKAvailability is EightKExportAvailability.Supported &&
            checkedEightKAvailability.plan.mimeType == MimeTypes.VIDEO_H265 -> "H.265/HEVC"
        checkedEightKAvailability is EightKExportAvailability.Supported -> "H.264/AVC"
        else -> "8K encoder not verified"
    }
    // "HD Video" enhance option: availability, plus an advisory probe of the selected
    // source so the user sees before exporting whether it will be upscaled or get
    // colour enhance only. The export itself re-probes authoritatively (HdVideoExport.kt).
    val hdVideoNote by vm.hdVideoNote.collectAsStateWithLifecycle()
    val hdBaseClip = videoScope.baseClip
    val hdUnavailableReason = when {
        wholeProject -> "HD Video is available for selected-clip exports only."
        hdBaseClip == null -> "Select a video clip to use HD Video."
        hdBaseClip.type != com.apexstudio.app.domain.model.ClipType.VIDEO -> "HD Video is not available for photo exports."
        else -> null
    }
    val hdAdvisoryNote by produceState<String?>(
        initialValue = null,
        key1 = hdBaseClip?.uri,
        key2 = export.settings.hdVideoEnabled,
        key3 = wholeProject
    ) {
        value = if (export.settings.hdVideoEnabled && hdUnavailableReason == null && hdBaseClip != null) {
            withContext(Dispatchers.IO) {
                runCatching {
                    com.apexstudio.app.data.video.HdVideoPlanner.planFor(
                        com.apexstudio.app.data.video.HdVideoPlanner.probe(context.applicationContext, hdBaseClip.uri)
                    ).note
                }.getOrNull()
            }
        } else null
    }
    val hdEffectNote = when (hdBaseClip?.projectVideoEffectId) {
        null -> null
        com.apexstudio.app.data.template.ProjectVideoPresets.COLOR_LIFT_EFFECT_ID -> "Colour enhance is already set on this clip."
        else -> "HD Video's colour enhance replaces this clip's video effect for this export only."
    }
    val scopeAudioSources = if (wholeProject) projectMainExportClips(editorState) else listOfNotNull(videoScope.baseClip)
    val projectAudioTracks = editorState.project?.audioTracks.orEmpty()
    val hasEnabledMusic = projectAudioTracks.any { AudioPlaybackMix.isEnabled(it, projectAudioTracks) }
    val hasAudibleOverlay = !wholeProject && editorState.project?.clips.orEmpty().any {
        it.type == com.apexstudio.app.domain.model.ClipType.OVERLAY &&
            it.trackIndex !in editorState.hiddenVideoLayers && it.overlayVolume.isFinite() && it.overlayVolume > 0f
    }
    val audioMayBeIncluded =
        (!audioState.isMuted && audioState.volume > 0f && scopeAudioSources.any {
            it.type == com.apexstudio.app.domain.model.ClipType.VIDEO && it.volume > 0f
        }) || hasEnabledMusic || hasAudibleOverlay
    val payloadEstimate = remember(renderedDurationMs, outputBitrateBps, audioMayBeIncluded) {
        estimateExportPayload(renderedDurationMs, outputBitrateBps, audioMayBeIncluded)
    }
    val canRequestVideoExport = export.isExportEngineReady &&
        (if (wholeProject) projectBlockReason == null else videoScope.baseClip != null && selectedBlockReason == null)
    val requestVideoExport: () -> Unit = {
        if (export.isExporting) vm.cancelCurrentExport()
        else if (canRequestVideoExport) {
            vm.setExportError(null)
            when (val preflight = preflightExportStorage(payloadEstimate, availableExportStorageBytes(context))) {
                is ExportStoragePreflightResult.Insufficient -> vm.setExportError(
                    "Not enough free storage for this export. Estimated payload plus safety margin: " +
                        "${formatByteCount(preflight.requiredBytes)}; available: " +
                        "${formatByteCount(preflight.availableBytes)}. Choose a lower bitrate/resolution " +
                        "or free storage, then retry."
                )
                else -> if (wholeProject) {
                    vm.updateExport { it.copy(frameRate = effectiveFrameRate) }
                    vm.startWholeProjectExport()
                } else vm.startExport(
                    resolution = selectedResolution, fps = selectedFps.toInt(), quality = selectedQuality,
                    aspectRatio = selectedAspect, bitrateMbps = selectedBitrateMbps
                )
                }
        }
    }
    // A new URI gets a fresh state immediately; never display the previous file's bytes while reading it.
    var measuredOutputSize by remember(context, export.outputUri) { mutableStateOf<ActualOutputSize?>(null) }
    LaunchedEffect(context, export.outputUri) {
        val uri = export.outputUri ?: return@LaunchedEffect
        measuredOutputSize = withContext(Dispatchers.IO) { measureCompletedOutputSize(context, uri) }
    }

    var observedExportRun by remember(projectId) { mutableStateOf(export.isExporting) }
    var completionDialogUri by remember(projectId) { mutableStateOf<String?>(null) }
    var showPremiumInfo by remember(projectId) { mutableStateOf(false) }
    LaunchedEffect(projectId, vm) {
        vm.export.collect { currentExport ->
            if (currentExport.isExporting) {
                observedExportRun = true
            } else if (observedExportRun) {
                observedExportRun = false
                if (currentExport.outputUri != null && currentExport.error == null) {
                    completionDialogUri = currentExport.outputUri
                }
            }
        }
    }

    completionDialogUri?.let { completedUri ->
        AlertDialog(
            modifier = Modifier.testTag("export-completion-dialog"),
            onDismissRequest = { completionDialogUri = null },
            title = { Text("Export complete") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Your file is ready.")
                    export.actualExportSummary?.let { summary ->
                        Text(
                            "Actual format: ${summary.formattedSummary()}",
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.testTag("export-dialog-actual-format")
                        )
                    }
                    Text("It is saved in ApexStudio's app-specific export folder on this device. Closing this dialog will not delete it.")
                    Text("Nothing is shared automatically; choose Share export when you are ready.")
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    completionDialogUri = null
                    shareError = runCatching { playCompletedExport(context, completedUri) }
                        .exceptionOrNull()?.let { it.message ?: "No video player is available on this phone." }
                }) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Play video")
                }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        completionDialogUri = null
                        shareError = runCatching { shareCompletedExport(context, completedUri) }
                            .exceptionOrNull()?.let { it.message ?: "No sharing app is available. The export remains saved." }
                    }) { Text("Share") }
                    TextButton(onClick = { showPremiumInfo = true }) { Text("Premium info") }
                    TextButton(onClick = { completionDialogUri = null }) { Text("Done") }
                }
            }
        )
    }

    if (showPremiumInfo) {
        AlertDialog(
            modifier = Modifier.testTag("export-premium-info-dialog"),
            onDismissRequest = { showPremiumInfo = false },
            title = { Text("Premium") },
            text = {
                Text("ApexStudio is free in this build, with no paid tier or subscription. This information button cannot start a purchase.")
            },
            confirmButton = {
                TextButton(onClick = { showPremiumInfo = false }) { Text("Got it") }
            }
        )
    }


    Column(
        modifier = if (embedded) {
            Modifier.fillMaxWidth().background(ApexPalette.BgBase)
        } else {
            Modifier.fillMaxSize().background(ExportReadyDesignTokens.Bg).statusBarsPadding().navigationBarsPadding()
        }
    ) {
        if (embedded) {
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val portraitStack = maxWidth < 600.dp
                FlowRow(
                    modifier = if (portraitStack) {
                        Modifier.fillMaxWidth().heightIn(max = 430.dp)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                    } else {
                        Modifier.fillMaxWidth().height(232.dp)
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                    },
                    maxItemsInEachRow = if (portraitStack) 1 else 5,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                GlassCard(modifier = if (portraitStack) Modifier.fillMaxWidth() else Modifier.width(276.dp).fillMaxHeight(), cornerRadius = 14.dp, contentPadding = PaddingValues(10.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("EXPORT SCOPE", color = ApexPalette.TextTertiary, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                            androidx.compose.material3.IconButton(
                                modifier = Modifier.testTag("export-close-button"),
                                onClick = { if (export.isExporting) vm.cancelCurrentExport() else onBack() }
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(ApexPalette.BgElevated),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Default.Close, contentDescription = "Close export controls", tint = ApexPalette.TextPrimary, modifier = Modifier.size(20.dp))
                                }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilterChip(selected = !wholeProject, enabled = !export.isExporting, onClick = { setProjectScope(false) }, label = { Text("Selected clip") })
                            FilterChip(selected = wholeProject, enabled = !export.isExporting, onClick = { setProjectScope(true) }, label = { Text("Whole project") })
                        }
                        Text(
                            if (wholeProject) "Whole project: all main timeline videos with transitions, colour look and effects. Overlays and AR filters can't be included yet."
                            else "Selected clip: ${videoScope.baseClip?.let { com.apexstudio.app.util.TimeFormat.formatMs(videoScope.durationMs) } ?: "No video selected"}. Only this clip is exported.",
                            color = ApexPalette.TextSecondary, fontSize = 10.sp, maxLines = 4
                        )
                        (if (wholeProject) projectBlockReason else selectedBlockReason)?.let {
                            Text(it, color = ApexPalette.Danger, fontSize = 10.sp, maxLines = 3)
                        }
                        export.warning?.let { Text(it, color = ApexPalette.NeonCyan, fontSize = 10.sp, maxLines = 2) }
                        if (wholeProject) {
                            AudioExportWarning("Every clip keeps its trim.")
                        } else {
                            VideoExportScopeWarning(videoScope)
                        }
                    }
                }

                GlassCard(modifier = if (portraitStack) Modifier.fillMaxWidth() else Modifier.width(278.dp).fillMaxHeight(), cornerRadius = 14.dp, contentPadding = PaddingValues(10.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        Text("VIDEO OUTPUT", color = ApexPalette.TextTertiary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            for ((label, sub) in listOf("720P" to "1280×720", "1080P" to "1920×1080", "1440P" to "2560×1440", "4K" to "3840×2160", "8K" to "UHD")) {
                                val optionEnabled = !export.isExporting &&
                                    (label != "8K" || eightKResolutionUnavailableReason == null)
                                CompactResolutionPill(label, sub, selectedResolution == label, optionEnabled, { vm.updateExport { it.copy(resolution = label) } }, Modifier.weight(1f))
                            }
                        }
                        eightKResolutionUnavailableReason?.let {
                            Text("8K unavailable: $it", color = ApexPalette.TextTertiary, fontSize = 8.sp, maxLines = 2)
                        }
                        if (selectedResolution == "8K" && eightKResolutionUnavailableReason == null) {
                            Text("Verified $outputCodecLabel • final 8K dimensions are checked before sharing; photos remain capped at 4K.", color = ApexPalette.TextTertiary, fontSize = 8.sp, maxLines = 2)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            for ((label, sub) in listOf("16:9" to "Landscape", "9:16" to "Portrait", "1:1" to "Square")) {
                                CompactResolutionPill(label, sub, selectedAspect == label, !export.isExporting, { vm.updateExport { it.copy(aspectRatio = label) } }, Modifier.weight(1f))
                            }
                        }
                        Box(
                            modifier = Modifier.fillMaxWidth().testTag("export-tiktok-preset")
                        ) {
                            CompactExportChoice(
                                label = "TikTok 1080×1920 • 16 Mbps",
                                selected = isTikTokExportPreset(export.settings),
                                enabled = !export.isExporting,
                                onClick = { vm.updateExport { tiktokExportPreset(it) } }
                            )
                        }
                        Text("OUTPUT FPS • ${selectedFps.toInt()} fps", color = ApexPalette.TextSecondary, fontSize = 10.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            for (fps in exportFrameRateOptionsForScope(wholeProject)) {
                                CompactExportChoice("$fps", selectedFps.toInt() == fps, !export.isExporting) { vm.updateExport { it.copy(frameRate = fps, ultraSmooth = it.ultraSmooth && fps == 60) } }
                            }
                        }
                        Text(exportFrameRateDisclosure(selectedFps.toInt(), export.settings.ultraSmooth), color = ApexPalette.TextTertiary, fontSize = 9.sp, maxLines = 2)
                    }
                }

                GlassCard(modifier = if (portraitStack) Modifier.fillMaxWidth() else Modifier.width(270.dp).fillMaxHeight(), cornerRadius = 14.dp, contentPadding = PaddingValues(10.dp)) {
                    HdVideoOptionContent(
                        checked = export.settings.hdVideoEnabled,
                        enabled = !export.isExporting && hdUnavailableReason == null,
                        unavailableReason = hdUnavailableReason,
                        advisoryNote = hdAdvisoryNote,
                        sessionNote = hdVideoNote,
                        effectNote = hdEffectNote,
                        onCheckedChange = { enabled -> vm.updateExport { it.copy(hdVideoEnabled = enabled) } }
                    )
                }

                GlassCard(modifier = if (portraitStack) Modifier.fillMaxWidth() else Modifier.width(270.dp).fillMaxHeight(), cornerRadius = 14.dp, contentPadding = PaddingValues(10.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        Text("ENCODING", color = ApexPalette.TextTertiary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        Text("BITRATE • ${if (selectedBitrateMbps == 0) "Auto" else "$selectedBitrateMbps Mbps"}", color = ApexPalette.TextSecondary, fontSize = 10.sp)
                        for (options in listOf(listOf(0 to "Auto", 8 to "8", 12 to "12"), listOf(16 to "16", 24 to "24", 32 to "32"))) {
                            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                for ((mbps, label) in options) {
                                    CompactExportChoice(if (mbps == 0) label else "$label Mbps", selectedBitrateMbps == mbps, !export.isExporting) {
                                        vm.updateExport { it.copy(bitrateMbps = mbps) }
                                    }
                                }
                            }
                        }
                        Text("QUALITY • AUTO BITRATE ONLY", color = ApexPalette.TextSecondary, fontSize = 10.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            for (quality in com.apexstudio.app.domain.model.ExportQuality.entries) {
                                FilterChip(selected = export.settings.quality == quality, enabled = !export.isExporting && selectedBitrateMbps == 0,
                                    onClick = { vm.updateExport { it.copy(quality = quality) } }, label = { Text(quality.label, fontSize = 10.sp) })
                            }
                        }
                        Text("Fixed bitrate takes precedence over quality.", color = ApexPalette.TextTertiary, fontSize = 9.sp, maxLines = 2)
                        Text("Format: MP4 ($outputCodecLabel). MOV and GIF export are not supported.", color = ApexPalette.TextSecondary, fontSize = 9.sp, maxLines = 2)
                    }
                }

                GlassCard(modifier = if (portraitStack) Modifier.fillMaxWidth() else Modifier.width(270.dp).fillMaxHeight(), cornerRadius = 14.dp, contentPadding = PaddingValues(10.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("SIZE & PROGRESS", color = ApexPalette.TextTertiary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            GaugeArc(
                                progress = if (export.isExporting || export.outputUri != null) export.progress else 0f,
                                showProgress = export.isExporting || export.outputUri != null,
                                modifier = Modifier.size(42.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text(exportProgressLabel(export.isExporting, export.progress, export.stage) ?: "Estimated video payload", color = ApexPalette.TextSecondary, fontSize = 9.sp)
                                Text(if (export.outputUri != null) when (val measured = measuredOutputSize) {
                                    is ActualOutputSize.Measured -> formatByteCount(measured.bytes)
                                    is ActualOutputSize.Unavailable -> measured.reason
                                    null -> "Reading completed file size…"
                                } else payloadEstimate?.let { "≈ ${formatByteCount(it.videoBytes)}" } ?: "Unavailable",
                                    color = ApexPalette.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
                            }
                        }
                        Text("${selectedResolution} • $selectedAspect • ${selectedFps.toInt()} fps • ${String.format(java.util.Locale.US, "%.1f", outputBitrateBps / 1_000_000.0)} Mbps • $outputCodecLabel / MP4", color = ApexPalette.NeonCyan, fontSize = 9.sp, maxLines = 2)
                        Text("Scope: ${if (wholeProject) "whole project" else "selected clip"} • ${com.apexstudio.app.util.TimeFormat.formatMs(renderedDurationMs)}. Estimate excludes audio/container overhead; completed bytes are measured.", color = ApexPalette.TextSecondary, fontSize = 9.sp, maxLines = 3)
                        export.error?.let { Text("Error: $it", color = ApexPalette.Danger, fontSize = 10.sp, maxLines = 2) }
                    }
                }

                GlassCard(modifier = if (portraitStack) Modifier.fillMaxWidth() else Modifier.width(260.dp).fillMaxHeight(), cornerRadius = 14.dp, contentPadding = PaddingValues(10.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        Text("EXPORT & SHARE", color = ApexPalette.TextTertiary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            androidx.compose.material3.Button(
                                enabled = export.isExporting || canRequestVideoExport,
                                onClick = requestVideoExport,
                                modifier = Modifier.weight(1f).heightIn(min = 42.dp)
                            ) {
                                Icon(if (export.isExporting) Icons.Default.Close else Icons.Default.IosShare, contentDescription = null)
                                Spacer(Modifier.width(5.dp))
                                val exportActionLabel = when {
                                    export.isExporting -> "Cancel • ${(export.progress * 100).toInt()}%"
                                    !export.isExportEngineReady -> "Engine unavailable"
                                    !wholeProject && videoScope.baseClip == null -> "Select a clip"
                                    wholeProject && projectBlockReason != null -> "Project export blocked"
                                    !wholeProject && selectedBlockReason != null -> "Clip export blocked"
                                    else -> "Export ${if (wholeProject) "project" else "clip"} • ${selectedResolution}"
                                }
                                Text(exportActionLabel, maxLines = 1, fontSize = 11.sp)
                            }
                            androidx.compose.material3.IconButton(
                                enabled = !export.isExporting && export.isExportEngineReady,
                                onClick = { vm.startAudioExport() }
                            ) {
                                Icon(Icons.Default.AudioFile, contentDescription = "Export audio as AAC")
                            }
                        }
                        if (export.outputUri != null) {
                            OutlinedButton(enabled = !export.isExporting, onClick = {
                                shareError = runCatching { shareCompletedExport(context, requireNotNull(export.outputUri)) }
                                    .exceptionOrNull()?.let { it.message ?: "No sharing app is available. The export remains saved." }
                            }, modifier = Modifier.fillMaxWidth().heightIn(min = 40.dp)) {
                                Icon(Icons.Default.Share, contentDescription = null)
                                Spacer(Modifier.width(5.dp))
                                Text("Share completed export", maxLines = 1)
                            }
                        } else {
                            Text("On-device video export • $outputCodecLabel / MP4", color = ApexPalette.TextSecondary, fontSize = 9.sp, maxLines = 1)
                        }
                        shareError?.let { Text(it, color = ApexPalette.Danger, fontSize = 10.sp, maxLines = 2) }
                    }
                }

                GlassCard(modifier = if (portraitStack) Modifier.fillMaxWidth() else Modifier.width(270.dp).fillMaxHeight(), cornerRadius = 14.dp, contentPadding = PaddingValues(10.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        Text("SAVE FRAME AS PNG", color = ApexPalette.TextTertiary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        Text(
                            "Format: PNG • Resolution: clip frame, 4K (3840) cap • Clean frame hai, effects video export mein bake hote hain.",
                            color = ApexPalette.TextSecondary, fontSize = 9.sp, maxLines = 3
                        )
                        Text("SCALE", color = ApexPalette.TextSecondary, fontSize = 10.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            for (scale in listOf(50, 100, 200)) {
                                FilterChip(
                                    selected = pngScalePercent == scale,
                                    enabled = !pngBusy,
                                    onClick = { pngScalePercent = scale },
                                    label = { Text("$scale%", fontSize = 10.sp) }
                                )
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Include background (16:9 canvas)", color = ApexPalette.TextSecondary, fontSize = 10.sp, modifier = Modifier.weight(1f))
                            Switch(
                                checked = pngIncludeBackground,
                                enabled = !pngBusy,
                                onCheckedChange = { pngIncludeBackground = it }
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Metadata (title/date)", color = ApexPalette.TextSecondary, fontSize = 10.sp, modifier = Modifier.weight(1f))
                            Switch(
                                checked = pngWriteMetadata,
                                enabled = !pngBusy,
                                onCheckedChange = { pngWriteMetadata = it }
                            )
                        }
                        androidx.compose.material3.Button(
                            enabled = !pngBusy && !export.isExporting && videoScope.baseClip != null,
                            onClick = {
                                val clip = videoScope.baseClip ?: return@Button
                                pngBusy = true
                                pngMessage = null
                                pngScope.launch {
                                    val result = FramePngExporter.saveFramePng(
                                        context = context,
                                        videoUri = android.net.Uri.parse(clip.uri),
                                        timeMs = clip.trimStartMs,
                                        scalePercent = pngScalePercent,
                                        includeBackground = pngIncludeBackground,
                                        writeMetadata = pngWriteMetadata,
                                        title = clip.name
                                    )
                                    pngBusy = false
                                    pngMessage = result.fold(
                                        onSuccess = { it },
                                        onFailure = { it.message ?: "PNG save nahi ho saka." }
                                    )
                                }
                            },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 42.dp).testTag("export-png-frame")
                        ) {
                            Icon(Icons.Default.Image, contentDescription = null)
                            Spacer(Modifier.width(5.dp))
                            Text(if (pngBusy) "Saving…" else "Export 1 File (PNG)", maxLines = 1, fontSize = 11.sp)
                        }
                        pngMessage?.let {
                            Text(it, color = ApexPalette.NeonCyan, fontSize = 9.sp, maxLines = 3)
                        }
                    }
                }
                }
            }
        } else {
        ExportBrandHeader(
            onSettings = onSettings,
            onBack = { if (export.isExporting) vm.cancelCurrentExport() else onBack() },
            onExport = requestVideoExport,
            exportEnabled = export.isExporting || canRequestVideoExport,
            isExporting = export.isExporting,
            title = "Ready to Export"
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            ExportProjectPreviewCard(
                project = editorState.project,
                isExporting = export.isExporting,
                progress = export.progress,
                completed = export.outputUri != null && export.progress >= 1f,
                stage = export.stage,
                showWatermark = export.settings.apexWatermarkEnabled
            )
            // Completed export: play it and share it right here. This
            // card stays after the completion dialog is dismissed and
            // when returning to this screen — previously only a
            // one-shot dialog offered Share and there was no Play at
            // all (Prince, 16 Dec 2026: "Ready hey likan play card
            // Nahin show hua? Sharing platform card show nahjn hua?").
            if (!export.isExporting && export.error == null && export.outputUri != null &&
                !export.outputUri!!.toString().endsWith(".m4a", ignoreCase = true)
            ) {
                val completedUri = export.outputUri!!
                val shareTargets by produceState(
                    initialValue = emptyList<ExportShareTarget>(), context, completedUri
                ) {
                    value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        completedExportShareTargets(context, completedUri)
                    }
                }
                GlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 14.dp) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            "Your video is ready",
                            color = ApexPalette.TextPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        export.warning?.let { warning ->
                            Text(warning, color = ApexPalette.TextSecondary, fontSize = 11.sp)
                        }
                        export.actualExportSummary?.let { summary ->
                            Text(
                                "Encoded format: ${summary.formattedSummary()}",
                                color = if (summary.formatMode == com.apexstudio.app.domain.model.HdrOutputMode.DOLBY_VISION) {
                                    ApexPalette.NeonCyan
                                } else ApexPalette.TextPrimary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.testTag("export-actual-format-summary")
                            )
                        }
                        Text(
                            when (val measured = measuredOutputSize) {
                                is ActualOutputSize.Measured -> "Saved on this phone · ${formatByteCount(measured.bytes)}"
                                else -> "Saved on this phone"
                            },
                            color = ApexPalette.TextSecondary,
                            fontSize = 11.sp
                        )
                        androidx.compose.material3.Button(
                            onClick = {
                                shareError = runCatching {
                                    playCompletedExport(context, completedUri)
                                }.exceptionOrNull()?.let {
                                    it.message ?: "No video player is available on this phone."
                                }
                            },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 46.dp)
                                .testTag("export-play-completed")
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Play exported video", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }
                        Text(
                            "Share to",
                            color = ApexPalette.TextSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            // Only platforms really installed on this
                            // phone that can receive the video.
                            shareTargets.forEach { target ->
                                OutlinedButton(
                                    onClick = {
                                        shareError = runCatching {
                                            shareCompletedExportTo(
                                                context, completedUri, target.packageName
                                            )
                                        }.exceptionOrNull()?.let {
                                            it.message ?: "Could not open ${target.label}."
                                        }
                                    },
                                    modifier = Modifier.heightIn(min = 40.dp)
                                ) {
                                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(5.dp))
                                    Text(target.label, fontSize = 12.sp, maxLines = 1)
                                }
                            }
                            OutlinedButton(
                                onClick = {
                                    shareError = runCatching {
                                        shareCompletedExport(context, completedUri)
                                    }.exceptionOrNull()?.let {
                                        it.message ?: "No sharing app is available. The export remains saved."
                                    }
                                },
                                modifier = Modifier.heightIn(min = 40.dp)
                            ) {
                                Icon(Icons.Default.MoreHoriz, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(5.dp))
                                Text("More apps", fontSize = 12.sp, maxLines = 1)
                            }
                        }
                        shareError?.let {
                            Text(it, color = ApexPalette.Danger, fontSize = 11.sp)
                        }
                    }
                }
            }
            SectionLabel("EXPORT SETTINGS")
            ExportPrimarySettingsRows(
                resolution = selectedResolution,
                frameRate = selectedFps.toInt(),
                enabled = !export.isExporting,
                onResolutionSelected = { value -> vm.updateExport { it.copy(resolution = value) } },
                onFrameRateSelected = { value -> vm.updateExport { it.copy(frameRate = value, ultraSmooth = it.ultraSmooth && value == 60) } },
                resolutionUnavailableReason = eightKResolutionUnavailableReason,
                ultraSmooth = export.settings.ultraSmooth,
                quality = export.settings.quality,
                onQualitySelected = { quality -> vm.updateExport { it.copy(quality = quality) } },
                bitrateMbps = selectedBitrateMbps,
                onBitrateSelected = { mbps -> vm.updateExport { it.copy(bitrateMbps = mbps) } }
            )
            ExportEstimatedSizeProgressBar(
                estimatedBytes = payloadEstimate?.videoBytes,
                progress = export.progress,
                isExporting = export.isExporting,
                completed = export.outputUri != null && export.progress >= 1f
            )
            FilterChip(
                selected = isTikTokExportPreset(export.settings),
                onClick = { vm.updateExport { tiktokExportPreset(it) } },
                enabled = !export.isExporting,
                label = { Text("TikTok 1080×1920 • 16 Mbps") },
                modifier = Modifier.testTag("export-tiktok-preset-full")
            )
            if (selectedResolution == "8K" && eightKResolutionUnavailableReason == null) {
                Text(
                    "Device-verified $outputCodecLabel. The final MP4 must match 7680×4320 or 4320×7680 before it is published; still-photo export remains limited to 4K.",
                    color = ApexPalette.TextSecondary,
                    fontSize = 10.sp
                )
            }
            SectionLabel("DOLBY VISION / HDR")
            DolbyVisionOptionContent(
                dolbyVisionEnabled = export.settings.dolbyVisionEnabled,
                selectedHdrMode = export.settings.hdrOutputMode,
                capability = hdrCapability,
                enabled = !export.isExporting,
                isPhotoExport = isPhotoExport,
                onToggleDolbyVision = { checked ->
                    vm.updateExport {
                        if (checked) {
                            it.copy(
                                dolbyVisionEnabled = true,
                                hdrOutputMode = com.apexstudio.app.domain.model.HdrOutputMode.DOLBY_VISION
                            )
                        } else {
                            it.copy(
                                dolbyVisionEnabled = false,
                                hdrOutputMode = com.apexstudio.app.domain.model.HdrOutputMode.SDR
                            )
                        }
                    }
                },
                onSelectFallbackMode = { mode ->
                    vm.updateExport {
                        it.copy(
                            dolbyVisionEnabled = mode == com.apexstudio.app.domain.model.HdrOutputMode.DOLBY_VISION,
                            hdrOutputMode = mode
                        )
                    }
                }
            )
            SectionLabel("HD VIDEO")
            HdVideoOptionContent(
                checked = export.settings.hdVideoEnabled,
                enabled = !export.isExporting && hdUnavailableReason == null,
                unavailableReason = hdUnavailableReason,
                advisoryNote = hdAdvisoryNote,
                sessionNote = hdVideoNote,
                effectNote = hdEffectNote,
                onCheckedChange = { enabled -> vm.updateExport { it.copy(hdVideoEnabled = enabled) } }
            )
            TextButton(
                onClick = { advancedExpanded = !advancedExpanded },
                modifier = Modifier.fillMaxWidth().heightIn(min = 36.dp).testTag("export-advanced-settings")
            ) {
                Icon(if (advancedExpanded) Icons.Default.ExpandLess else Icons.Default.Tune, contentDescription = null, tint = ApexPalette.NeonPurple, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (advancedExpanded) "Hide advanced settings" else "More export settings", color = ApexPalette.TextSecondary, fontSize = 11.sp)
            }
            if (advancedExpanded) {
            AudioExportWarning(export.warning)
            SectionLabel("VIDEO SCOPE")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = !wholeProject, enabled = !export.isExporting,
                    onClick = { setProjectScope(false) }, label = { Text("Selected clip") })
                FilterChip(selected = wholeProject, enabled = !export.isExporting,
                    onClick = { setProjectScope(true) }, label = { Text("Whole project") })
            }
            if (wholeProject) {
                AudioExportWarning(projectBlockReason ?: "Exports all main timeline videos in order, with transitions, colour look and effects. Overlays and AR filters can't be included yet.")
            } else {
                VideoExportScopeWarning(videoScope)
                AudioExportWarning(selectedBlockReason)
            }
            SectionLabel("MOTION GRAPHICS")
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(fxList) { fx ->
                    MotionGraphicsCard(
                        label = fx.label,
                        icon = fx.icon,
                        selected = fx.id == activeFxId,
                        enabled = !export.isExporting,
                        onClick = {
                            // Tapping the same FX again clears it.
                            vm.setActiveFx(if (fx.id == activeFxId) null else fx.id)
                        },
                        modifier = Modifier.width(88.dp)
                    )
                }
                items(downloadedFxProfiles, key = { it.id }) { effect ->
                    MotionGraphicsCard(
                        label = effect.label,
                        icon = Icons.Default.Layers,
                        selected = effect.id == activeFxId,
                        enabled = !export.isExporting,
                        onClick = {
                            vm.setActiveFx(if (effect.id == activeFxId) null else effect.id)
                        },
                        modifier = Modifier.width(88.dp)
                    )
                }
            }

            // Do not present decorative transition cards as working export actions.
            Text("Transitions are added on the timeline and are included when you export the whole project.",
                color = ApexPalette.TextSecondary, fontSize = 10.sp)

            // Pro Phase 1: aspect ratio selector (16:9 / 9:16 / 1:1)
            SectionLabel("ASPECT RATIO")
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 14.dp
            ) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth().padding(10.dp).testTag("export-aspect-options"),
                    maxItemsInEachRow = 2,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    for ((label, sub) in listOf(
                        "16:9" to "Landscape",
                        "9:16" to "Portrait",
                        "1:1" to "Square"
                    )) {
                        ResolutionPill(
                            label = label,
                            sub = sub,
                            selected = selectedAspect == label,
                            enabled = !export.isExporting,
                            onClick = {
                                vm.updateExport { it.copy(aspectRatio = label) }
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            Text(exportFrameRateDisclosure(selectedFps.toInt(), export.settings.ultraSmooth), color = ApexPalette.TextSecondary, fontSize = 10.sp)
            SectionLabel("OUTPUT FRAME RATE")
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 14.dp
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "30",
                            color = ApexPalette.TextTertiary,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Slider(
                            value = selectedFps,
                            enabled = !export.isExporting,
                            onValueChange = { v ->
                                vm.updateExport { it.copy(frameRate = v.toInt(), ultraSmooth = it.ultraSmooth && v.toInt() == 60) }
                            },
                            valueRange = 30f..120f,
                            steps = 2,
                            colors = SliderDefaults.colors(
                                thumbColor = ApexPalette.NeonCyan,
                                activeTrackColor = ApexPalette.NeonCyan,
                                inactiveTrackColor = ApexPalette.BgElevated
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 8.dp)
                        )
                        Text(
                            "120",
                            color = ApexPalette.TextTertiary,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    FlowRow(
                        modifier = Modifier.fillMaxWidth().testTag("export-frame-rate-options"),
                        maxItemsInEachRow = 4,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        for (f in listOf(24f, 30f, 60f, 90f, 120f)) {
                            val sel = selectedFps == f
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(
                                        if (sel) ApexPalette.NeonCyan.copy(alpha = 0.18f)
                                        else ApexPalette.BgElevated
                                    )
                                    .border(
                                        if (sel) 1.dp else 0.dp,
                                        ApexPalette.NeonCyan,
                                        RoundedCornerShape(6.dp)
                                    )
                                    .clickable(enabled = !export.isExporting) {
                                        vm.updateExport { it.copy(frameRate = f.toInt(), ultraSmooth = it.ultraSmooth && f.toInt() == 60) }
                                    }
                                    .padding(horizontal = 8.dp, vertical = 3.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    "${f.toInt()} fps",
                                    color = if (sel) ApexPalette.NeonCyan else ApexPalette.TextPrimary,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }

            // Pro Phase 1: bitrate control (Auto + presets, Mbps)
            SectionLabel("BITRATE")
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 14.dp
            ) {
                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(10.dp)
                        .testTag("export-bitrate-options"),
                    maxItemsInEachRow = 3,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val bitrateOptions = listOf(0 to "Auto", 8 to "8", 12 to "12", 16 to "16", 24 to "24", 32 to "32")
                    for ((mbps, label) in bitrateOptions) {
                        val sel = selectedBitrateMbps == mbps
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(
                                    if (sel) ApexPalette.NeonCyan.copy(alpha = 0.15f)
                                    else ApexPalette.BgElevated
                                )
                                .border(
                                    if (sel) 1.5.dp else 1.dp,
                                    if (sel) ApexPalette.NeonCyan else ApexPalette.BorderGlass,
                                    RoundedCornerShape(8.dp)
                                )
                                .clickable(enabled = !export.isExporting) {
                                    vm.updateExport { it.copy(bitrateMbps = mbps) }
                                }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    label,
                                    color = if (sel) ApexPalette.NeonCyan else ApexPalette.TextPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                                Text(
                                    if (mbps == 0) "auto" else "Mbps",
                                    color = if (sel) ApexPalette.NeonCyan else ApexPalette.TextTertiary,
                                    fontSize = 8.sp
                                )
                            }
                        }
                    }
                }
            }

            SectionLabel("QUALITY • AUTO BITRATE ONLY")
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                maxItemsInEachRow = 3,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                for (quality in com.apexstudio.app.domain.model.ExportQuality.entries) {
                    FilterChip(
                        selected = export.settings.quality == quality,
                        enabled = !export.isExporting && selectedBitrateMbps == 0,
                        onClick = { vm.updateExport { it.copy(quality = quality) } },
                        label = { Text(quality.label) }
                    )
                }
            }
            if (selectedBitrateMbps != 0) {
                Text(
                    "Quality is disabled while a fixed bitrate is selected; the explicit bitrate takes precedence.",
                    color = ApexPalette.TextSecondary,
                    fontSize = 10.sp
                )
            }

            SectionLabel("SIZE ESTIMATE")
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 14.dp
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                exportProgressLabel(export.isExporting, export.progress, export.stage)
                                    ?: if (export.outputUri != null && export.progress >= 1f) "Actual last-export file size"
                                    else "Estimated video payload (not total file size)",
                                color = ApexPalette.TextTertiary,
                                fontSize = 9.sp
                            )
                            val sizeDescription = when {
                                export.outputUri != null -> when (val measured = measuredOutputSize) {
                                    is ActualOutputSize.Measured -> "${formatByteCount(measured.bytes)} (${measured.bytes} bytes)"
                                    is ActualOutputSize.Unavailable -> measured.reason
                                    null -> "Reading completed file size…"
                                }
                                payloadEstimate != null -> "≈ ${formatByteCount(payloadEstimate.videoBytes)}"
                                else -> "Unavailable — rendered duration or bitrate is invalid"
                            }
                            Text(
                                sizeDescription,
                                color = ApexPalette.TextPrimary,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                "Requested ${String.format(java.util.Locale.US, "%.1f", outputBitrateBps / 1_000_000.0)} Mbps • ${com.apexstudio.app.util.TimeFormat.formatMs(renderedDurationMs)} • $selectedAspect • $outputCodecLabel / MP4",
                                color = ApexPalette.NeonCyan,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    if (export.outputUri == null) {
                        Text(
                            if (audioMayBeIncluded)
                                "Video-payload estimate only for this scope (${if (wholeProject) "whole project" else "selected clip"}). Audio may be included but Media3 does not configure its AAC bitrate; audio and container overhead are excluded. Actual file bytes are measured after export."
                            else
                                "Video-payload estimate only for this scope (${if (wholeProject) "whole project" else "selected clip"}); no configured audio mix is expected. Container overhead is excluded and encoded size can vary. Actual file bytes are measured after export.",
                            color = ApexPalette.TextSecondary,
                            fontSize = 10.sp
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    // Pro Phase 1: no-watermark differentiator badge
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(ApexPalette.NeonCyan.copy(alpha = 0.1f))
                            .border(1.dp, ApexPalette.NeonCyan.copy(alpha = 0.4f), RoundedCornerShape(8.dp))
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.Verified,
                            contentDescription = null,
                            tint = ApexPalette.NeonCyan,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            (if (editorState.project?.signature != null) "Project signature • " else "") +
                                (if (export.settings.apexWatermarkEnabled) "ApexStudio watermark on" else "ApexStudio watermark removed") +
                                " • 100% on-device",
                            color = ApexPalette.NeonCyan,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            val selectedClip = videoScope.baseClip
            val trimStart = selectedClip?.trimStartMs ?: 0L
            val trimEnd = selectedClip?.trimEndMs ?: selectedClip?.durationMs ?: 0L
            val clipDuration = selectedClip?.durationMs ?: 0L
            val isTrimmed = trimStart > 0L || (trimEnd < clipDuration && trimEnd > 0L)
            val trimmedDuration = (trimEnd - trimStart).coerceAtLeast(0L)

            SectionLabel(if (wholeProject) "SELECTED CLIP TRIM • PROJECT KEEPS EVERY CLIP'S TRIM" else "MEDIA3 TRANSFORMER TRIMMING")
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 14.dp
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(
                                if (isTrimmed) ApexPalette.NeonCyan.copy(alpha = 0.2f)
                                else ApexPalette.BgElevated
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Default.ContentCut,
                            contentDescription = null,
                            tint = if (isTrimmed) ApexPalette.NeonCyan else ApexPalette.TextTertiary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                if (isTrimmed) "Trim Points Active" else "Full Video Clip",
                                color = if (isTrimmed) ApexPalette.NeonCyan else ApexPalette.TextPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                            if (isTrimmed) {
                                Spacer(Modifier.width(6.dp))
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(ApexPalette.NeonCyan)
                                        .padding(horizontal = 4.dp, vertical = 1.dp)
                                ) {
                                    Text("TRIMMED", color = ApexPalette.BgDeep, fontSize = 7.sp, fontWeight = FontWeight.Black)
                                }
                            }
                        }
                        Spacer(Modifier.height(2.dp))
                        Text(
                            if (isTrimmed)
                                "Range: ${com.apexstudio.app.util.TimeFormat.formatMs(trimStart)} ➔ ${com.apexstudio.app.util.TimeFormat.formatMs(trimEnd)} (Length: ${com.apexstudio.app.util.TimeFormat.formatMs(trimmedDuration)})"
                            else "Full selected clip (${com.apexstudio.app.util.TimeFormat.formatMs(clipDuration)})",
                            color = ApexPalette.TextSecondary,
                            fontSize = 10.sp
                        )
                    }
                }
            }
            }

            if (export.outputUri != null) {
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = 14.dp
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = ApexPalette.NeonCyan,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                if (export.warning == null) "Export complete"
                                else "Export complete with warning",
                                color = ApexPalette.NeonCyan,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                        Text(
                            "Saved in ApexStudio's app-specific export folder on this device:",
                            color = ApexPalette.TextSecondary,
                            fontSize = 10.sp
                        )
                        OutlinedButton(enabled = !export.isExporting, onClick = {
                            shareError = runCatching {
                                shareCompletedExport(context, requireNotNull(export.outputUri))
                            }.exceptionOrNull()?.let {
                                it.message ?: "No sharing app is available. The export remains saved."
                            }
                        }) {
                            Icon(Icons.Default.Share, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Share exported video")
                        }
                        Text("Shares the last completed export. Re-export after changing edits or settings. Nothing is published automatically.",
                            color = ApexPalette.TextSecondary, fontSize = 10.sp)
                        shareError?.let { Text(it, color = ApexPalette.Danger, fontSize = 11.sp) }
                    }
                }
            }

            if (export.error != null) {
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = 14.dp
                ) {
                    Text(
                        "Error: ${export.error}",
                        color = ApexPalette.Danger,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                    val openChromaKey = onOpenChromaKey
                    if (export.error?.contains("chroma key", ignoreCase = true) == true && openChromaKey != null) {
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = {
                                vm.openChromaKeyPanel()
                                openChromaKey()
                            },
                            enabled = !export.isExporting,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Open Chroma key + wallpapers")
                        }
                    }
                }
            }
        }

        readyActionNotice?.let { notice ->
            Text(
                text = notice,
                color = ExportReadyDesignTokens.Accent,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 2.dp)
                    .testTag("export-ready-notice")
            )
        }
        val ctaEnabled = export.isExporting || canRequestVideoExport
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp)
                .height(48.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(
                    if (export.isExporting) Color(0xFF1F2D36)
                    else if (ctaEnabled) ExportReadyDesignTokens.Accent
                    else ExportReadyDesignTokens.RowBg
                )
                .border(
                    1.dp,
                    if (ctaEnabled) ExportReadyDesignTokens.Accent else ExportReadyDesignTokens.Divider,
                    RoundedCornerShape(12.dp)
                )
                .clickable(enabled = ctaEnabled, onClick = requestVideoExport),
            contentAlignment = Alignment.Center
        ) {
            val ctaContentColor = if (export.isExporting || !ctaEnabled) Color.White else ExportReadyDesignTokens.Bg
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    if (export.isExporting) Icons.Default.Close
                    else Icons.Default.IosShare,
                    null,
                    tint = ctaContentColor,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    if (export.isExporting)
                        "Cancel • ${(export.progress.coerceIn(0f, 1f) * 100).toInt()}%"
                    else if (!export.isExportEngineReady) "Export isn't ready yet"
                    else if (!wholeProject && videoScope.baseClip == null) "Select a clip to export"
                    else if (wholeProject && projectBlockReason != null) "Can't export the whole project with these edits yet"
                    else if (!wholeProject && selectedBlockReason != null && videoScope.baseClip != null) "Can't export this clip with these edits yet"
                    else "Export now",
                    color = ctaContentColor,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 13.sp
                )
            }
        }
        ExportReadyBottomBar(
            onCopyLink = {
                val payload = export.outputUri ?: apexStudioLinkSharePayload()
                val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
                if (clipboard != null) {
                    clipboard.setPrimaryClip(android.content.ClipData.newPlainText("ApexStudio", payload))
                    readyActionNotice = if (export.outputUri != null) "Export link copied" else "ApexStudio link copied"
                } else {
                    readyActionNotice = "Clipboard unavailable on this device"
                }
            },
            onSaveDraft = {
                vm.saveDraft()
                readyActionNotice = "Draft saved"
            },
            onShare = {
                val uri = export.outputUri
                if (!export.isExporting && uri != null) {
                    shareError = runCatching {
                        shareCompletedExport(context, uri)
                    }.exceptionOrNull()?.let {
                        it.message ?: "No sharing app is available. The export remains saved."
                    }
                    if (shareError != null) readyActionNotice = shareError
                } else {
                    readyActionNotice = "Export the video first to share it"
                }
            },
            saveDraftEnabled = !export.isExporting,
            shareEnabled = !export.isExporting
        )

        if (advancedExpanded) {
        // Standalone audio export: AAC (.m4a) from the project's audio.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp)
                .height(44.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xFF1A2233))
                .border(1.dp, ApexPalette.NeonCyan.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                .clickable(enabled = !export.isExporting && export.isExportEngineReady) {
                    vm.startAudioExport()
                },
            contentAlignment = Alignment.Center
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Default.AudioFile,
                    null,
                    tint = ApexPalette.NeonCyan,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    if (export.isExportEngineReady) "Export Audio (AAC)" else "Export isn't ready yet",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp
                )
            }
        }
        Text(
            "Exports readable audio from V1, visible PiP, and enabled music tracks as AAC (.m4a). No size estimate: the AAC bitrate is not explicitly configured; completed file bytes are measured above.",
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 2.dp),
            color = ApexPalette.TextSecondary,
            fontSize = 10.sp
        )
        }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text,
        color = ApexPalette.TextTertiary,
        fontSize = 10.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.2.sp,
        modifier = Modifier.padding(start = 4.dp, top = 2.dp)
    )
}

/** The literal "HD Video" enhance toggle, shared by the embedded card layout and the full-screen layout. */
@Composable
private fun HdVideoOptionContent(
    checked: Boolean,
    enabled: Boolean,
    unavailableReason: String?,
    advisoryNote: String?,
    sessionNote: String?,
    effectNote: String?,
    onCheckedChange: (Boolean) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("HD VIDEO", color = ApexPalette.TextTertiary, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Switch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled, modifier = Modifier.testTag("hd_video_switch"))
        }
        Text("HD Video: AI upscale + colour enhance, on-device. Exports at up to 1080p HD.", color = ApexPalette.TextSecondary, fontSize = 10.sp, maxLines = 3)
        Text("AI upscale works on sources up to 640×360 (portrait 360×640), 5 minutes and 30 fps. Larger sources get colour enhance only.", color = ApexPalette.TextTertiary, fontSize = 9.sp, maxLines = 3)
        unavailableReason?.let { Text(it, color = ApexPalette.Danger, fontSize = 9.sp, maxLines = 2) }
        if (checked && unavailableReason == null) {
            // Advisory note is probed for the currently selected clip, so it wins over the
            // session note (which describes the last completed export and may be stale).
            (advisoryNote ?: sessionNote)?.let { Text(it, color = ApexPalette.NeonCyan, fontSize = 9.sp, maxLines = 3, modifier = Modifier.testTag("hd_video_note")) }
            effectNote?.let { Text(it, color = ApexPalette.TextTertiary, fontSize = 9.sp, maxLines = 2) }
        }
    }
}

internal fun tiktokExportPreset(settings: ExportSettings): ExportSettings =
    settings.copy(
        resolution = "1080P",
        aspectRatio = "9:16",
        bitrateMbps = 16
    )

internal fun isTikTokExportPreset(settings: ExportSettings): Boolean =
    settings.resolution == "1080P" &&
        settings.aspectRatio == "9:16" &&
        settings.bitrateMbps == 16

@Composable
private fun CompactExportChoice(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(7.dp))
            .background(if (selected) ApexPalette.NeonCyan.copy(alpha = 0.16f) else ApexPalette.BgElevated)
            .border(1.dp, if (selected) ApexPalette.NeonCyan else ApexPalette.BorderGlass, RoundedCornerShape(7.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = if (selected) ApexPalette.NeonCyan else ApexPalette.TextPrimary, fontSize = 9.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

@Composable
private fun CompactResolutionPill(
    label: String,
    sub: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .height(42.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) ApexPalette.NeonCyan.copy(alpha = 0.15f) else ApexPalette.BgElevated)
            .border(1.dp, if (selected) ApexPalette.NeonCyan else ApexPalette.BorderGlass, RoundedCornerShape(8.dp))
            .clickable(enabled = enabled, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(label, color = if (selected) ApexPalette.NeonCyan else ApexPalette.TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
        Text(sub, color = ApexPalette.TextTertiary, fontSize = 6.sp, maxLines = 1)
    }
}

@Composable
private fun MotionGraphicsCard(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val border = if (selected) ApexPalette.NeonCyan else Color.Transparent
    Box(
        modifier = modifier
            .height(74.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(
                Brush.linearGradient(
                    listOf(Color(0xFF1A0F2E), Color(0xFF0F1B2D))
                )
            )
            .border(1.5.dp, border, RoundedCornerShape(10.dp))
            .clickable(enabled = enabled, onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        listOf(ApexPalette.NeonPurple.copy(alpha = 0.5f), Color.Transparent)
                    )
                )
        )
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .size(32.dp)
                .clip(CircleShape)
                .background(ApexPalette.NeonCyan.copy(alpha = 0.18f))
                .border(1.dp, ApexPalette.NeonCyan.copy(alpha = 0.5f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                icon, null,
                tint = if (selected) ApexPalette.NeonCyan else Color.White,
                modifier = Modifier.size(16.dp)
            )
        }
        Text(
            label,
            color = if (selected) ApexPalette.NeonCyan else Color.White,
            fontSize = 9.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 6.dp)
        )
    }
}

@Composable
private fun TransitionCard(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .height(60.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(
                Brush.linearGradient(
                    listOf(Color(0xFF1A2440), Color(0xFF0F1B33))
                )
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            icon, null,
            tint = ApexPalette.NeonCyan,
            modifier = Modifier.size(20.dp)
        )
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(ApexPalette.BgDeep.copy(alpha = 0.7f))
                .padding(vertical = 3.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(label, color = ApexPalette.TextPrimary, fontSize = 8.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun ResolutionPill(
    label: String,
    sub: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .height(54.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(
                if (selected) ApexPalette.NeonCyan.copy(alpha = 0.15f)
                else ApexPalette.BgElevated
            )
            .border(
                if (selected) 1.5.dp else 1.dp,
                if (selected) ApexPalette.NeonCyan else ApexPalette.BorderGlass,
                RoundedCornerShape(10.dp)
            )
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                label,
                color = if (selected) ApexPalette.NeonCyan else ApexPalette.TextPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.ExtraBold
            )
            Text(
                sub,
                color = if (selected) ApexPalette.NeonCyan else ApexPalette.TextTertiary,
                fontSize = 8.sp
            )
        }
    }
}

@Composable
private fun GaugeArc(progress: Float, showProgress: Boolean, modifier: Modifier = Modifier) {
    val theme = ApexThemeTokens.current
    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val stroke = 7f
            val arcSize = Size(size.width - stroke, size.height - stroke)
            drawArc(
                color = theme.bgElevated,
                startAngle = 135f,
                sweepAngle = 270f,
                useCenter = false,
                topLeft = Offset(stroke / 2, stroke / 2),
                size = arcSize,
                style = Stroke(stroke, cap = StrokeCap.Round)
            )
            drawArc(
                brush = Brush.sweepGradient(
                    listOf(theme.primary, theme.secondary, theme.primary)
                ),
                startAngle = 135f,
                sweepAngle = 270f * progress,
                useCenter = false,
                topLeft = Offset(stroke / 2, stroke / 2),
                size = arcSize,
                style = Stroke(stroke, cap = StrokeCap.Round)
            )
        }
        Text(
            text = when {
                !showProgress -> "Ready"
                progress <= 0f -> "Preparing"
                else -> "${(progress * 100).toInt().coerceIn(1, 100)}%"
            },
            color = if (showProgress) ApexPalette.NeonCyan else ApexPalette.TextTertiary,
            fontSize = if (showProgress && progress > 0f) 12.sp else 8.sp,
            fontWeight = FontWeight.ExtraBold
        )
    }
}
