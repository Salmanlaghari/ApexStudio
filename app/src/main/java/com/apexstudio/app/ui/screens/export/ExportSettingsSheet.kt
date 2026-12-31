package com.apexstudio.app.ui.screens.export

import android.app.Activity
import android.content.Intent
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.produceState
import com.apexstudio.app.data.export.DolbyVisionCapability
import com.apexstudio.app.data.export.HdrExportCapabilitySnapshot
import com.apexstudio.app.data.export.hdrCapabilityRequestForSettings
import com.apexstudio.app.domain.model.HdrOutputMode
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.apexstudio.app.data.export.EncoderCapabilitySnapshot
import com.apexstudio.app.data.export.EXPORT_BASE_FRAME_RATES
import com.apexstudio.app.data.export.EXPORT_HIGH_FRAME_RATES
import com.apexstudio.app.data.export.EXPORT_SHEET_BITRATES
import com.apexstudio.app.data.export.EXPORT_SHEET_RESOLUTIONS
import com.apexstudio.app.data.export.ExportEncoderCapabilityProbe
import com.apexstudio.app.data.export.ExportResolutionChoice
import com.apexstudio.app.data.export.ResolutionFallback
import com.apexstudio.app.data.export.WatermarkState
import com.apexstudio.app.data.export.estimateExportFileSizeBytes
import com.apexstudio.app.data.export.exportFpsChoices
import com.apexstudio.app.data.export.exportFrameCadenceDisclosure
import com.apexstudio.app.data.export.formatExportClock
import com.apexstudio.app.data.export.isExportFpsSupported
import com.apexstudio.app.data.export.nearestSupportedResolution
import com.apexstudio.app.data.export.recommendedBitrateMbps
import com.apexstudio.app.data.export.sheetResolutionLabel
import com.apexstudio.app.data.export.sheetSupportedResolutions
import com.apexstudio.app.data.export.watermarkAfterShareResult
import com.apexstudio.app.data.media.VideoThumbnailExtractor
import com.apexstudio.app.domain.model.APEX_WATERMARK_DEFAULT_TEXT
import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.domain.model.ExportResolution
import com.apexstudio.app.presentation.viewmodel.EditorViewModel
import com.apexstudio.app.presentation.viewmodel.cancelCurrentExport
import com.apexstudio.app.presentation.viewmodel.computeTimelineDurationMs
import com.apexstudio.app.presentation.viewmodel.projectMainExportClips
import com.apexstudio.app.presentation.viewmodel.selectedVideoExportUnsupportedReason
import com.apexstudio.app.presentation.viewmodel.setExportError
import com.apexstudio.app.presentation.viewmodel.startExport
import com.apexstudio.app.presentation.viewmodel.startWholeProjectExport
import com.apexstudio.app.presentation.viewmodel.updateExport
import com.apexstudio.app.presentation.viewmodel.videoExportSettingsUnsupportedReason
import com.apexstudio.app.presentation.viewmodel.wholeProjectExportUnsupportedReason
import com.apexstudio.app.ui.theme.EditorPalette as ApexPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * CapCut-style export settings sheet, opened from the editor's resolution
 * pill (1080P) or Export button.
 *
 * Every control drives the real EditorViewModel export controller:
 * - resolutions/frame rates are checked against the device MediaCodec encoder;
 *   unsupported choices fall back to the nearest supported one with a message;
 * - GIF is not implemented, so only the Video tab is shown;
 * - the live size estimate is duration x bitrate;
 * - the ApexStudio watermark is ON by default and shown in preview + export;
 * - no AI/optical-flow toggle is shown because this export does not apply them.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ExportSettingsSheet(
    vm: EditorViewModel,
    projectId: String,
    onDismiss: () -> Unit,
    capabilityOverride: EncoderCapabilitySnapshot? = null
) {
    val export by vm.export.collectAsStateWithLifecycle()
    val editorState by vm.state.collectAsStateWithLifecycle()
    val audioState by vm.audio.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val settings = export.settings
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    // ---------------- Encoder capability (real MediaCodec probe) ----------------
    var capability by remember { mutableStateOf(capabilityOverride) }
    LaunchedEffect(settings.aspectRatio) {
        capability = if (capabilityOverride != null) capabilityOverride
        else ExportEncoderCapabilityProbe.probe(settings.aspectRatio)
    }
    val supportedResolutions = remember(capability) { sheetSupportedResolutions(capability) }
    val effectiveResolution = ExportResolution.canonical(settings.resolution)

    var resolutionNotice by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(capability, effectiveResolution) {
        val snapshot = capability ?: return@LaunchedEffect
        val fallback = nearestSupportedResolution(effectiveResolution, supportedResolutions)
        if (fallback.message != null) {
            resolutionNotice = fallbackResolutionMessage(effectiveResolution, fallback, snapshot.verified)
            fallback.effective?.let { fallbackResolution ->
                if (fallbackResolution != effectiveResolution) {
                    vm.updateExport { it.copy(resolution = fallbackResolution) }
                }
            }
        }
    }

    val fpsChoices = remember(capability, effectiveResolution) {
        exportFpsChoices(capability, effectiveResolution)
    }
    var fpsNotice by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(capability, effectiveResolution, settings.frameRate) {
        val snapshot = capability ?: return@LaunchedEffect
        val current = settings.frameRate
        if (!isExportFpsSupported(snapshot, effectiveResolution, current)) {
            val supportedOptions = (EXPORT_BASE_FRAME_RATES + EXPORT_HIGH_FRAME_RATES)
                .filter { isExportFpsSupported(snapshot, effectiveResolution, it) }
            val fallbackFps = supportedOptions.minByOrNull { kotlin.math.abs(it - current) }
            if (fallbackFps != null && fallbackFps != current) {
                fpsNotice = "$current fps is not supported at ${sheetResolutionLabel(effectiveResolution)}. Using $fallbackFps fps."
                vm.updateExport { it.copy(frameRate = fallbackFps, ultraSmooth = it.ultraSmooth && fallbackFps == 60) }
            } else if (fallbackFps == null) {
                fpsNotice = "This device encoder reported no supported frame rate for ${sheetResolutionLabel(effectiveResolution)}."
            }
        }
    }

    val recommendedBitrate = recommendedBitrateMbps(effectiveResolution, settings.frameRate)
    LaunchedEffect(recommendedBitrate, settings.bitrateMbps) {
        if (settings.bitrateMbps !in EXPORT_SHEET_BITRATES) {
            vm.updateExport { it.copy(bitrateMbps = recommendedBitrate) }
        }
    }

    // ---------------- Scope + duration + live size estimate ----------------
    val videoScope = remember(editorState.project, editorState.selectedClipId) { videoExportScope(editorState) }
    val timelineDurationMs = remember(editorState.project) {
        computeTimelineDurationMs(
            editorState.project?.clips.orEmpty().filter {
                it.trackIndex == 0 || it.trackIndex !in editorState.hiddenVideoLayers
            },
            editorState.project?.audioTracks.orEmpty(),
            editorState.project?.transitions.orEmpty()
        )
    }
    val mainClipCount = remember(editorState.project) { projectMainExportClips(editorState).size }
    val projectFilterPreset = remember(context, editorState.activeFilterId) {
        val filterId = editorState.activeFilterId
        if (filterId == null) null else runCatching {
            com.apexstudio.app.data.filter.LutFilterEngine(context).manifest.filters
                .firstOrNull { it.id == filterId }
        }.getOrNull()
    }
    val projectBlockReason = wholeProjectExportUnsupportedReason(
        editorState, audioState, settings, projectFilterPreset, eightKAvailability = null
    )
    val selectedBlockReason = selectedVideoExportUnsupportedReason(editorState)
        ?: videoExportSettingsUnsupportedReason(
            resolution = effectiveResolution,
            fps = settings.frameRate,
            quality = settings.quality.label.lowercase(),
            aspectRatio = settings.aspectRatio,
            bitrateMbps = settings.bitrateMbps,
            eightKAvailability = null,
            isPhotoExport = videoScope.baseClip?.type == ClipType.IMAGE
        )
    var wholeProject by remember(projectId) { mutableStateOf(false) }
    var scopeChosenByUser by remember(projectId) { mutableStateOf(false) }
    LaunchedEffect(
        editorState.project?.id, mainClipCount, timelineDurationMs,
        videoScope.durationMs, projectBlockReason, scopeChosenByUser
    ) {
        if (!scopeChosenByUser && editorState.project != null) {
            wholeProject = defaultWholeProjectExport(
                mainClipCount = mainClipCount,
                timelineDurationMs = timelineDurationMs,
                selectedDurationMs = videoScope.durationMs,
                wholeProjectBlocked = projectBlockReason != null
            )
        }
    }
    val renderedDurationMs = if (wholeProject) timelineDurationMs else videoScope.durationMs
    val estimatedBytes = remember(renderedDurationMs, settings.bitrateMbps) {
        estimateExportFileSizeBytes(renderedDurationMs, settings.bitrateMbps)
    }

    // ---------------- Export progress tracking ----------------
    var exportRunStarted by remember(projectId) { mutableStateOf(false) }
    var showCancelConfirm by remember { mutableStateOf(false) }
    var cancelledNotice by remember { mutableStateOf(false) }
    var exportStartedAtMs by remember { mutableStateOf<Long?>(null) }
    var nowMs by remember { mutableStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(export.isExporting) {
        if (export.isExporting) {
            exportRunStarted = true
            cancelledNotice = false
            exportStartedAtMs = SystemClock.elapsedRealtime()
        }
    }
    LaunchedEffect(export.isExporting) {
        while (export.isExporting) {
            nowMs = SystemClock.elapsedRealtime()
            delay(250L)
        }
        nowMs = SystemClock.elapsedRealtime()
    }
    val elapsedMs = if (export.isExporting) {
        exportStartedAtMs?.let { (nowMs - it).coerceAtLeast(0L) } ?: 0L
    } else 0L
    val remainingMs = if (export.isExporting && export.progress > 0.02f && elapsedMs > 0L) {
        val fraction = ((1f - export.progress.coerceIn(0f, 1f)) / export.progress.coerceIn(0.01f, 1f)).toDouble()
        (elapsedMs.toDouble() * fraction).toLong().coerceAtLeast(0L)
    } else null
    val exportSucceeded = !export.isExporting && exportRunStarted && export.error == null && export.outputUri != null

    // System back must dismiss the sheet, matching the on-screen close button.
    // Guard against dismissing while an export is in progress.
    BackHandler(enabled = !export.isExporting) {
        if (exportSucceeded) {
            vm.updateExport { it.copy(apexWatermarkEnabled = true) }
        }
        onDismiss()
    }

    var measuredOutputSize by remember(export.outputUri) { mutableStateOf<ActualOutputSize?>(null) }
    LaunchedEffect(export.outputUri) {
        val uri = export.outputUri ?: return@LaunchedEffect
        measuredOutputSize = withContext(Dispatchers.IO) { measureCompletedOutputSize(context, uri) }
    }

    // ---------------- Live preview frame ----------------
    val previewClip = remember(editorState.project, editorState.selectedClipId) {
        videoExportScope(editorState).baseClip
            ?: projectMainExportClips(editorState).firstOrNull { it.type == ClipType.VIDEO }
    }
    val previewProgressBucket = if (export.isExporting) {
        (export.progress.coerceIn(0f, 1f) * 20f).toInt()
    } else 0
    var previewFrame by remember(previewClip?.uri) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(previewClip?.uri, previewProgressBucket, export.isExporting) {
        val clip = previewClip ?: return@LaunchedEffect
        if (clip.type != ClipType.VIDEO) {
            previewFrame = null
            return@LaunchedEffect
        }
        val duration = clip.effectiveDurationMs().coerceAtLeast(0L)
        val timeMs = if (export.isExporting) {
            clip.trimStartMs + (duration * export.progress.coerceIn(0f, 1f)).toLong()
        } else clip.trimStartMs
        previewFrame = runCatching {
            VideoThumbnailExtractor.extractFrame(context, clip.uri, timeMs.coerceAtLeast(0L))
        }.getOrNull()?.asImageBitmap()
    }
    val previewAspect = when (settings.aspectRatio) {
        "9:16" -> 9f / 16f
        "1:1" -> 1f
        else -> 16f / 9f
    }

    // ---------------- Watermark share-unlock launcher ----------------
    var watermarkMessage by remember { mutableStateOf<String?>(null) }
    val watermarkShareLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        // Android reports a completed share either as RESULT_OK or, on some
        // versions, by naming the chosen target in EXTRA_CHOSEN_COMPONENT.
        // A cancelled chooser returns neither. The target app's own delivery
        // cannot be observed from here; see the PR notes.
        val shareConfirmed = result.resultCode == Activity.RESULT_OK ||
            result.data?.hasExtra(Intent.EXTRA_CHOSEN_COMPONENT) == true
        val current = WatermarkState(vm.export.value.settings.apexWatermarkEnabled)
        val next = watermarkAfterShareResult(current, shareConfirmed)
        if (next.enabled) {
            watermarkMessage = if (current.enabled) {
                "Share was cancelled or its target was not confirmed. The watermark stays on."
            } else {
                "Watermark stays off for this export."
            }
        } else {
            vm.updateExport { it.copy(apexWatermarkEnabled = false) }
            watermarkMessage = "Share target confirmed by Android. Watermark removed for this export."
        }
    }

    val isPhotoExport = videoScope.baseClip?.type == ClipType.IMAGE
    val hdrCapability by produceState<HdrExportCapabilitySnapshot?>(null, settings, effectiveResolution, isPhotoExport) {
        value = withContext(Dispatchers.IO) {
            DolbyVisionCapability.probeAndCache(
                context = context,
                request = hdrCapabilityRequestForSettings(
                    resolution = effectiveResolution,
                    aspectRatio = settings.aspectRatio,
                    fps = settings.frameRate,
                    quality = settings.quality.name.lowercase(),
                    bitrateMbps = settings.bitrateMbps
                ),
                isPhotoExport = isPhotoExport
            )
        }
    }
    val capabilityReady = capability != null
    val resolutionSupported = effectiveResolution in supportedResolutions
    val fpsSupportedNow = isExportFpsSupported(capability, effectiveResolution, settings.frameRate)
    val canExport = export.isExportEngineReady && capabilityReady && resolutionSupported && fpsSupportedNow &&
        settings.bitrateMbps in EXPORT_SHEET_BITRATES &&
        (if (wholeProject) {
            projectBlockReason == null && mainClipCount > 0
        } else {
            videoScope.baseClip != null && selectedBlockReason == null
        })
    val blockReason = when {
        !export.isExportEngineReady -> "Export engine is not ready."
        !capabilityReady -> "Checking device encoder support…"
        !resolutionSupported -> resolutionNotice ?: "This device encoder does not support ${sheetResolutionLabel(effectiveResolution)}."
        !fpsSupportedNow -> fpsNotice ?: "This device encoder does not support ${settings.frameRate} fps at ${sheetResolutionLabel(effectiveResolution)}."
        settings.bitrateMbps !in EXPORT_SHEET_BITRATES -> "Choose a bitrate (5 to 100 Mbps)."
        wholeProject && projectBlockReason != null -> projectBlockReason
        !wholeProject && videoScope.baseClip == null -> "Add a video clip to the timeline to export."
        !wholeProject && selectedBlockReason != null -> selectedBlockReason
        else -> null
    }

    val startExportNow: () -> Unit = {
        if (!export.isExporting && canExport) {
            vm.setExportError(null)
            cancelledNotice = false
            exportRunStarted = false
            val estimate = estimateExportPayload(
                renderedDurationMs,
                settings.bitrateMbps * 1_000_000,
                audioExpected = false
            )
            when (val preflight = preflightExportStorage(estimate, availableExportStorageBytes(context))) {
                is ExportStoragePreflightResult.Insufficient -> vm.setExportError(
                    "Not enough free storage. Estimated payload plus safety margin: " +
                        "${formatByteCount(preflight.requiredBytes)}; available: " +
                        "${formatByteCount(preflight.availableBytes)}. Choose a lower bitrate/resolution or free storage."
                )
                else -> if (wholeProject) {
                    vm.updateExport { it.copy(frameRate = settings.frameRate) }
                    vm.startWholeProjectExport()
                } else {
                    vm.startExport(
                        resolution = effectiveResolution,
                        fps = settings.frameRate,
                        quality = settings.quality.label.lowercase(),
                        aspectRatio = settings.aspectRatio,
                        bitrateMbps = settings.bitrateMbps
                    )
                }
            }
        }
    }

    if (showCancelConfirm) {
        AlertDialog(
            modifier = Modifier.testTag("export-sheet-cancel-confirm-dialog"),
            onDismissRequest = { showCancelConfirm = false },
            title = { Text("Cancel export?") },
            text = { Text("The export stops and no finished file is saved. This cannot be undone.") },
            confirmButton = {
                TextButton(onClick = {
                    showCancelConfirm = false
                    cancelledNotice = true
                    vm.cancelCurrentExport()
                }) { Text("Cancel export") }
            },
            dismissButton = {
                TextButton(onClick = { showCancelConfirm = false }) { Text("Keep exporting") }
            }
        )
    }

    ModalBottomSheet(
        onDismissRequest = {
            if (!export.isExporting) {
                // Watermark removal is for one completed export only; the next
                // export starts with the ApexStudio watermark ON again.
                if (exportSucceeded) {
                    vm.updateExport { it.copy(apexWatermarkEnabled = true) }
                }
                onDismiss()
            }
        },
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when {
                export.isExporting -> {
                    ExportingSheetContent(
                        progress = export.progress.coerceIn(0f, 1f),
                        resolutionLabel = sheetResolutionLabel(effectiveResolution),
                        frameRate = settings.frameRate,
                        bitrateMbps = settings.bitrateMbps,
                        estimatedBytes = estimatedBytes,
                        elapsedMs = elapsedMs,
                        remainingMs = remainingMs,
                        warning = export.warning,
                        previewAspect = previewAspect,
                        previewFrame = previewFrame,
                        previewClipUri = previewClip?.uri,
                        previewClipIsImage = previewClip?.type == ClipType.IMAGE,
                        showWatermark = settings.apexWatermarkEnabled,
                        onRequestCancel = { showCancelConfirm = true }
                    )
                }
                exportSucceeded -> {
                    ExportSuccessSheetContent(
                        outputUri = export.outputUri.orEmpty(),
                        watermarkEnabled = settings.apexWatermarkEnabled,
                        measuredOutputSize = measuredOutputSize,
                        estimatedBytes = estimatedBytes,
                        previewAspect = previewAspect,
                        previewFrame = previewFrame,
                        previewClipUri = previewClip?.uri,
                        previewClipIsImage = previewClip?.type == ClipType.IMAGE,
                        warning = export.warning,
                        onPlay = { uri ->
                            runCatching { playCompletedExport(context, uri) }
                        },
                        onSave = { uri ->
                            val result = withContext(Dispatchers.IO) {
                                saveCompletedExportToGallery(context, uri)
                            }
                            result
                        },
                        onShare = { uri ->
                            runCatching { shareCompletedExport(context, uri) }
                        },
                        scope = coroutineScope,
                        onDismiss = {
                            vm.updateExport { it.copy(apexWatermarkEnabled = true) }
                            onDismiss()
                        }
                    )
                }
                else -> {
                    ExportSettingsContent(
                        exportProgress = export.progress,
                        settings = settings,
                        effectiveResolution = effectiveResolution,
                        capabilityReady = capabilityReady,
                        supportedResolutions = supportedResolutions,
                        resolutionNotice = resolutionNotice,
                        onPickResolution = { choice ->
                            if (capability == null) {
                                resolutionNotice = "Checking device encoder support…"
                            } else {
                                val fallback = nearestSupportedResolution(choice.canonical, supportedResolutions)
                                if (fallback.message != null) {
                                    resolutionNotice = fallbackResolutionMessage(
                                        choice.canonical, fallback, capability?.verified == true
                                    )
                                    fallback.effective?.let { fallbackResolution ->
                                        vm.updateExport { it.copy(resolution = fallbackResolution) }
                                    }
                                } else {
                                    resolutionNotice = null
                                    vm.updateExport { it.copy(resolution = choice.canonical) }
                                }
                            }
                        },
                        fpsChoicesBase = fpsChoices.base,
                        fpsChoicesHigh = fpsChoices.high,
                        unsupportedFps = fpsChoices.unsupported,
                        fpsNotice = fpsNotice,
                        capability = capability,
                        onPickFps = { fps ->
                            if (!isExportFpsSupported(capability, effectiveResolution, fps)) {
                                fpsNotice = "$fps fps is not supported by this device encoder at ${sheetResolutionLabel(effectiveResolution)}."
                            } else {
                                fpsNotice = null
                                vm.updateExport {
                                    it.copy(frameRate = fps, ultraSmooth = it.ultraSmooth && fps == 60)
                                }
                            }
                        },
                        recommendedBitrateMbps = recommendedBitrate,
                        onPickBitrate = { mbps ->
                            vm.updateExport { it.copy(bitrateMbps = mbps) }
                        },
                        estimatedBytes = estimatedBytes,
                        renderedDurationMs = renderedDurationMs,
                        wholeProject = wholeProject,
                        projectBlockReason = projectBlockReason,
                        onPickScope = { projectScope ->
                            scopeChosenByUser = true
                            wholeProject = projectScope
                        },
                        previewAspect = previewAspect,
                        previewFrame = previewFrame,
                        previewClipUri = previewClip?.uri,
                        previewClipIsImage = previewClip?.type == ClipType.IMAGE,
                        watermarkMessage = watermarkMessage,
                        onRemoveWatermark = {
                            watermarkMessage = null
                            runCatching {
                                watermarkShareLauncher.launch(
                                    Intent.createChooser(apexStudioLinkShareIntent(), "Share ApexStudio")
                                )
                            }.onFailure {
                                watermarkMessage = "No app can open the share sheet. The watermark stays on."
                            }
                        },
                        onRestoreWatermark = {
                            vm.updateExport { it.copy(apexWatermarkEnabled = true) }
                            watermarkMessage = null
                        },
                        hdrCapability = hdrCapability,
                    isPhotoExport = isPhotoExport,
                    onToggleDolbyVision = { checked ->
                        vm.updateExport { current ->
                            current.copy(
                                dolbyVisionEnabled = checked,
                                hdrOutputMode = if (checked) HdrOutputMode.DOLBY_VISION else HdrOutputMode.SDR
                            )
                        }
                    },
                    onSelectHdrMode = { mode ->
                        vm.updateExport { current ->
                            current.copy(
                                dolbyVisionEnabled = mode == HdrOutputMode.DOLBY_VISION,
                                hdrOutputMode = mode
                            )
                        }
                    },
                    exportError = export.error,
                        cancelledNotice = cancelledNotice,
                        blockReason = blockReason,
                        canExport = canExport && !export.isExporting,
                        onDismiss = onDismiss,
                        onExport = startExportNow
                    )
                }
            }
        }
    }
}

@Composable
private fun ExportSettingsContent(
    exportProgress: Float,
    settings: com.apexstudio.app.domain.model.ExportSettings,
    effectiveResolution: String,
    capabilityReady: Boolean,
    supportedResolutions: Set<String>,
    resolutionNotice: String?,
    onPickResolution: (ExportResolutionChoice) -> Unit,
    fpsChoicesBase: List<Int>,
    fpsChoicesHigh: List<Int>,
    unsupportedFps: List<Int>,
    fpsNotice: String?,
    capability: EncoderCapabilitySnapshot?,
    onPickFps: (Int) -> Unit,
    recommendedBitrateMbps: Int,
    onPickBitrate: (Int) -> Unit,
    estimatedBytes: Long?,
    renderedDurationMs: Long,
    wholeProject: Boolean,
    projectBlockReason: String?,
    onPickScope: (Boolean) -> Unit,
    previewAspect: Float,
    previewFrame: ImageBitmap?,
    previewClipUri: String?,
    previewClipIsImage: Boolean,
    watermarkMessage: String?,
    hdrCapability: HdrExportCapabilitySnapshot?,
    isPhotoExport: Boolean,
    onToggleDolbyVision: (Boolean) -> Unit,
    onSelectHdrMode: (HdrOutputMode) -> Unit,
    onRemoveWatermark: () -> Unit,
    onRestoreWatermark: () -> Unit,
    exportError: String?,
    cancelledNotice: Boolean,
    blockReason: String?,
    canExport: Boolean,
    onDismiss: () -> Unit,
    onExport: () -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.weight(1f)) {
            Text("Export settings", color = ApexPalette.TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
            Text(
                "On-device export • ${sheetResolutionLabel(effectiveResolution)} • ${settings.frameRate} fps • ${settings.bitrateMbps} Mbps",
                color = ApexPalette.TextSecondary,
                fontSize = 10.sp
            )
        }
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(ApexPalette.BgElevated)
                .border(1.dp, ApexPalette.BorderGlass, RoundedCornerShape(10.dp))
                .clickable { onDismiss() }
                .testTag("export-sheet-close"),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Default.Close,
                contentDescription = "Close export settings",
                tint = ApexPalette.TextPrimary,
                modifier = Modifier.size(20.dp)
            )
        }
    }

    ExportPreviewBox(
        previewAspect = previewAspect,
        previewFrame = previewFrame,
        previewClipUri = previewClipUri,
        previewClipIsImage = previewClipIsImage,
        showWatermark = settings.apexWatermarkEnabled,
        progress = null
    )

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        SheetPill(
            label = "Video",
            selected = true,
            enabled = false,
            onClick = {},
            modifier = Modifier.testTag("export-sheet-tab-video")
        )
        Text(
            "Only Video is shown because GIF export is not available.",
            color = ApexPalette.TextTertiary,
            fontSize = 9.sp,
            modifier = Modifier.weight(1f)
        )
    }

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        SheetPill(
            label = "Whole project",
            selected = wholeProject,
            enabled = true,
            onClick = { onPickScope(true) },
            modifier = Modifier.testTag("export-sheet-scope-project")
        )
        SheetPill(
            label = "Selected clip",
            selected = !wholeProject,
            enabled = true,
            onClick = { onPickScope(false) },
            modifier = Modifier.testTag("export-sheet-scope-clip")
        )
    }
    if (wholeProject && projectBlockReason != null) {
        Text(projectBlockReason, color = ApexPalette.Danger, fontSize = 10.sp)
    }

    // Resolution: 480p / 720p / 1080p / 2K / 4K
    SheetSectionLabel("RESOLUTION")
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        EXPORT_SHEET_RESOLUTIONS.forEach { choice ->
            val selected = choice.canonical == effectiveResolution
            val available = choice.canonical in supportedResolutions
            SheetOptionCard(
                title = choice.label,
                subtitle = if (capabilityReady && !available) "Not supported" else choice.dimensions,
                selected = selected,
                enabled = capabilityReady,
                onClick = { onPickResolution(choice) },
                modifier = Modifier.testTag("export-sheet-resolution-${choice.canonical}")
            )
        }
    }
    if (!capabilityReady) {
        Text("Checking device encoder support…", color = ApexPalette.NeonCyan, fontSize = 10.sp)
    }
    resolutionNotice?.let {
        Text(it, color = ApexPalette.NeonCyan, fontSize = 10.sp, modifier = Modifier.testTag("export-sheet-resolution-notice"))
    }
    if (capability != null && !capability.verified) {
        Text(
            "Encoder limits could not be verified. 2K/4K and 90/120 fps are hidden; up to 1080p is allowed.",
            color = ApexPalette.TextTertiary,
            fontSize = 9.sp
        )
    }

    // Frame rate: 24/25/30/50/60 + 90/120 only when encoder supports
    SheetSectionLabel("FRAME RATE")
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        val allFps = fpsChoicesBase + fpsChoicesHigh
        allFps.forEach { fps ->
            val selected = settings.frameRate == fps
            val supported = capability == null || fps !in unsupportedFps
            SheetOptionCard(
                title = "$fps fps",
                subtitle = if (!supported) "Not supported" else null,
                selected = selected,
                enabled = supported,
                onClick = { onPickFps(fps) },
                modifier = Modifier.testTag("export-sheet-fps-$fps")
            )
        }
    }
    fpsNotice?.let {
        Text(it, color = ApexPalette.NeonCyan, fontSize = 10.sp, modifier = Modifier.testTag("export-sheet-fps-notice"))
    }
    Text(
        exportFrameCadenceDisclosure(settings.frameRate, ultraSmooth = false),
        color = ApexPalette.TextSecondary,
        fontSize = 9.sp,
        modifier = Modifier.testTag("export-sheet-cadence-note")
    )
    if (capability != null && fpsChoicesHigh.isEmpty()) {
        Text(
            "90/120 fps are hidden because this device encoder did not report support.",
            color = ApexPalette.TextTertiary,
            fontSize = 9.sp
        )
    }

    // Bitrate: 5/10/20/50/100 Mbps with recommended marker
    SheetSectionLabel("BITRATE")
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        EXPORT_SHEET_BITRATES.forEach { mbps ->
            SheetOptionCard(
                title = "$mbps",
                subtitle = if (mbps == recommendedBitrateMbps) "Mbps • Recommended" else "Mbps",
                selected = settings.bitrateMbps == mbps,
                enabled = true,
                onClick = { onPickBitrate(mbps) },
                modifier = Modifier.testTag("export-sheet-bitrate-$mbps")
            )
        }
    }

    // Live size estimate: duration x bitrate
    SheetSectionLabel("ESTIMATED FILE SIZE")
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(ApexPalette.BgElevated)
            .border(1.dp, ApexPalette.BorderGlass, RoundedCornerShape(12.dp))
            .padding(12.dp)
            .testTag("export-sheet-size")
    ) {
        Text(
            estimatedBytes?.let { "≈ ${formatByteCount(it)}" } ?: "Unavailable",
            color = ApexPalette.NeonCyan,
            fontSize = 22.sp,
            fontWeight = FontWeight.ExtraBold
        )
        Text(
            "${com.apexstudio.app.util.TimeFormat.formatMs(renderedDurationMs)} × ${settings.bitrateMbps} Mbps ÷ 8" +
                " • ${sheetResolutionLabel(effectiveResolution)} • ${settings.frameRate} fps",
            color = ApexPalette.TextSecondary,
            fontSize = 10.sp
        )
        Text(
            "Live video-payload estimate from duration and bitrate. Audio and container overhead are excluded; the completed file size is measured after export.",
            color = ApexPalette.TextTertiary,
            fontSize = 9.sp
        )
    }

    // Watermark row
    SheetSectionLabel("WATERMARK")
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(ApexPalette.BgElevated)
            .border(1.dp, ApexPalette.BorderGlass, RoundedCornerShape(12.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "ApexStudio watermark (top-right corner)",
                color = ApexPalette.TextPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f)
            )
            Text(
                if (settings.apexWatermarkEnabled) "ON" else "OFF",
                color = if (settings.apexWatermarkEnabled) ApexPalette.NeonCyan else ApexPalette.TextTertiary,
                fontSize = 11.sp,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.testTag("export-sheet-watermark-state")
            )
        }
        if (settings.apexWatermarkEnabled) {
            Text(
                "On by default and visible in preview and export. Share the official ApexStudio link to remove it for this export.",
                color = ApexPalette.TextSecondary,
                fontSize = 10.sp
            )
            OutlinedButton(
                onClick = onRemoveWatermark,
                modifier = Modifier.fillMaxWidth().heightIn(min = 40.dp)
                    .testTag("export-sheet-watermark-share")
            ) {
                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Share ApexStudio link to remove watermark", fontSize = 11.sp, maxLines = 1)
            }
        } else {
            Text(
                "Watermark removed for this export after a confirmed share.",
                color = ApexPalette.NeonCyan,
                fontSize = 10.sp
            )
            TextButton(
                onClick = onRestoreWatermark,
                modifier = Modifier.testTag("export-sheet-watermark-on")
            ) {
                Text("Turn watermark back on")
            }
        }
        watermarkMessage?.let {
            Text(it, color = ApexPalette.TextSecondary, fontSize = 10.sp, modifier = Modifier.testTag("export-sheet-watermark-message"))
        }
    }

    SheetSectionLabel("APEX VISION / HDR")
    DolbyVisionOptionContent(
        dolbyVisionEnabled = settings.dolbyVisionEnabled,
        selectedHdrMode = settings.hdrOutputMode,
        capability = hdrCapability,
        enabled = true,
        isPhotoExport = isPhotoExport,
        onToggleDolbyVision = onToggleDolbyVision,
        onSelectFallbackMode = onSelectHdrMode
    )
    // Honest note: no AI ultra HD / optical flow toggles because they are not applied here.
    Text(
        "No AI Ultra HD or optical-flow toggle is shown: this export does not apply them. Simple upscaling/sharpening is not labelled AI.",
        color = ApexPalette.TextTertiary,
        fontSize = 9.sp
    )

    if (cancelledNotice) {
        Text("Export cancelled. No finished file was saved.", color = ApexPalette.TextSecondary, fontSize = 10.sp)
    }
    exportError?.let {
        Text("Export error: $it", color = ApexPalette.Danger, fontSize = 11.sp, modifier = Modifier.testTag("export-sheet-error"))
    }
    if (!canExport && blockReason != null) {
        Text(blockReason, color = ApexPalette.Danger, fontSize = 10.sp, modifier = Modifier.testTag("export-sheet-block-reason"))
    }

    Button(
        onClick = onExport,
        enabled = canExport,
        modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).testTag("export-sheet-start")
    ) {
        Icon(Icons.Default.PlayArrow, contentDescription = null)
        Spacer(Modifier.width(6.dp))
        Text(
            if (!canExport) "Export unavailable" else "Export ${sheetResolutionLabel(effectiveResolution)} • ${settings.frameRate} fps",
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
    }
    if (exportProgress > 0f && exportProgress < 1f) {
        Text("Last export progress: ${(exportProgress * 100).toInt()}%", color = ApexPalette.TextTertiary, fontSize = 9.sp)
    }
}

@Composable
private fun ExportingSheetContent(
    progress: Float,
    resolutionLabel: String,
    frameRate: Int,
    bitrateMbps: Int,
    estimatedBytes: Long?,
    elapsedMs: Long,
    remainingMs: Long?,
    warning: String?,
    previewAspect: Float,
    previewFrame: ImageBitmap?,
    previewClipUri: String?,
    previewClipIsImage: Boolean,
    showWatermark: Boolean,
    onRequestCancel: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Exporting…", color = ApexPalette.TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
        ExportPreviewBox(
            previewAspect = previewAspect,
            previewFrame = previewFrame,
            previewClipUri = previewClipUri,
            previewClipIsImage = previewClipIsImage,
            showWatermark = showWatermark,
            progress = progress
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "${(progress * 100f).toInt().coerceIn(0, 100)}%",
                color = ApexPalette.NeonCyan,
                fontSize = 26.sp,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.testTag("export-sheet-progress-percent")
            )
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    "$resolutionLabel • $frameRate fps • $bitrateMbps Mbps",
                    color = ApexPalette.TextPrimary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    "Estimated size ≈ ${estimatedBytes?.let { formatByteCount(it) } ?: "Unavailable"}",
                    color = ApexPalette.TextSecondary,
                    fontSize = 10.sp
                )
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(ApexPalette.BgElevated)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(progress.coerceIn(0f, 1f))
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Brush.horizontalGradient(listOf(ApexPalette.NeonPurple, ApexPalette.NeonCyan)))
            )
        }
        Text(
            "Elapsed ${formatExportClock(elapsedMs)} · " +
                (remainingMs?.let { "≈ ${formatExportClock(it)} left" } ?: "Estimating time left…"),
            color = ApexPalette.TextSecondary,
            fontSize = 11.sp,
            modifier = Modifier.testTag("export-sheet-time")
        )
        warning?.let { Text(it, color = ApexPalette.NeonCyan, fontSize = 10.sp) }
        OutlinedButton(
            onClick = onRequestCancel,
            modifier = Modifier.fillMaxWidth().heightIn(min = 46.dp).testTag("export-sheet-cancel")
        ) {
            Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("Cancel export")
        }
    }
}

@Composable
private fun ExportSuccessSheetContent(
    outputUri: String,
    watermarkEnabled: Boolean,
    measuredOutputSize: ActualOutputSize?,
    estimatedBytes: Long?,
    previewAspect: Float,
    previewFrame: ImageBitmap?,
    previewClipUri: String?,
    previewClipIsImage: Boolean,
    warning: String?,
    onPlay: (String) -> Result<Unit>,
    onSave: suspend (String) -> Result<String>,
    onShare: (String) -> Result<Unit>,
    scope: kotlinx.coroutines.CoroutineScope,
    onDismiss: () -> Unit
) {
    var actionMessage by remember { mutableStateOf<String?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = ApexPalette.NeonCyan, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(8.dp))
            Text("Export complete", color = ApexPalette.NeonCyan, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
        }
        ExportPreviewBox(
            previewAspect = previewAspect,
            previewFrame = previewFrame,
            previewClipUri = previewClipUri,
            previewClipIsImage = previewClipIsImage,
            showWatermark = watermarkEnabled,
            progress = null
        )
        Text(
            when (val measured = measuredOutputSize) {
                is ActualOutputSize.Measured -> "Saved on this phone · ${formatByteCount(measured.bytes)}"
                is ActualOutputSize.Unavailable -> "Saved in ApexStudio's export folder"
                null -> "Saved in ApexStudio's export folder"
            },
            color = ApexPalette.TextPrimary,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            if (watermarkEnabled) "ApexStudio watermark included"
            else "ApexStudio watermark removed (confirmed share)",
            color = ApexPalette.TextSecondary,
            fontSize = 10.sp
        )
        estimatedBytes?.let {
            Text("Estimated before export: ${formatByteCount(it)}", color = ApexPalette.TextTertiary, fontSize = 9.sp)
        }
        warning?.let { Text(it, color = ApexPalette.TextSecondary, fontSize = 10.sp) }
        Button(
            onClick = {
                actionMessage = onPlay(outputUri).exceptionOrNull()?.message
                    ?: "Video player opened."
            },
            modifier = Modifier.fillMaxWidth().heightIn(min = 46.dp).testTag("export-sheet-play")
        ) {
            Icon(Icons.Default.PlayArrow, contentDescription = null)
            Spacer(Modifier.width(6.dp))
            Text("Play")
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(
                onClick = {
                    scope.launch {
                        val result = onSave(outputUri)
                        actionMessage = result.getOrElse { it.message ?: "Could not save to Gallery." }
                    }
                },
                modifier = Modifier.weight(1f).heightIn(min = 46.dp).testTag("export-sheet-save")
            ) {
                Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(5.dp))
                Text("Save", fontSize = 12.sp, maxLines = 1)
            }
            OutlinedButton(
                onClick = {
                    actionMessage = onShare(outputUri).exceptionOrNull()?.message
                        ?: "Share sheet opened."
                },
                modifier = Modifier.weight(1f).heightIn(min = 46.dp).testTag("export-sheet-share")
            ) {
                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(5.dp))
                Text("Share", fontSize = 12.sp, maxLines = 1)
            }
        }
        actionMessage?.let {
            Text(it, color = ApexPalette.TextSecondary, fontSize = 10.sp, modifier = Modifier.testTag("export-sheet-success-message"))
        }
        TextButton(
            onClick = onDismiss,
            modifier = Modifier.fillMaxWidth().testTag("export-sheet-done")
        ) {
            Text("Done")
        }
    }
}

@Composable
private fun ExportPreviewBox(
    previewAspect: Float,
    previewFrame: ImageBitmap?,
    previewClipUri: String?,
    previewClipIsImage: Boolean,
    showWatermark: Boolean,
    progress: Float?
) {
    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Box(
            modifier = Modifier
                .height(190.dp)
                .aspectRatio(previewAspect.coerceIn(0.3f, 3f), matchHeightConstraintsFirst = true)
                .clip(RoundedCornerShape(12.dp))
                .background(Brush.linearGradient(listOf(Color(0xFF241146), Color(0xFF10506A))))
                .border(1.dp, ApexPalette.BorderGlass, RoundedCornerShape(12.dp))
                .testTag("export-sheet-preview")
        ) {
            when {
                previewFrame != null -> Image(
                    bitmap = previewFrame,
                    contentDescription = "Export preview frame",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                previewClipIsImage && !previewClipUri.isNullOrBlank() -> AsyncImage(
                    model = previewClipUri,
                    contentDescription = "Export preview image",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                else -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Default.Movie,
                        contentDescription = null,
                        tint = ApexPalette.TextPrimary,
                        modifier = Modifier.size(30.dp)
                    )
                }
            }
            if (showWatermark) {
                ApexWatermarkPreviewOverlay(Modifier.fillMaxSize())
            }
            if (progress != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth(progress.coerceIn(0f, 1f))
                        .height(4.dp)
                        .background(ApexPalette.NeonCyan)
                )
            }
        }
    }
}

/** Preview copy of the exported ApexStudio corner watermark (top-right, small). */
@Composable
internal fun ApexWatermarkPreviewOverlay(modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier = modifier) {
        val padHorizontal = (maxWidth.value * 0.015f).coerceAtLeast(2f)
        val padVertical = (maxHeight.value * 0.01f).coerceAtLeast(1f)
        val fontSize = (maxHeight.value * 0.015f).coerceIn(4f, 8f).sp
        Text(
            text = APEX_WATERMARK_DEFAULT_TEXT,
            color = Color.White.copy(alpha = 0.86f),
            fontSize = fontSize,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(end = padHorizontal.dp, bottom = padVertical.dp)
                .background(Color.Black.copy(alpha = 0.28f), RoundedCornerShape(3.dp))
                .padding(horizontal = 2.dp, vertical = 1.dp)
        )
    }
}

private fun fallbackResolutionMessage(
    requestedCanonical: String,
    fallback: ResolutionFallback,
    verified: Boolean
): String = if (verified) {
    fallback.message ?: ""
} else {
    "${sheetResolutionLabel(requestedCanonical)} could not be verified on this device encoder. " +
        "Using ${fallback.effective?.let { sheetResolutionLabel(it) } ?: "no resolution"}."
}

@Composable
private fun SheetSectionLabel(text: String) {
    Text(
        text,
        color = ApexPalette.TextTertiary,
        fontSize = 10.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.2.sp
    )
}

@Composable
private fun SheetPill(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(if (selected) ApexPalette.NeonCyan.copy(alpha = 0.18f) else ApexPalette.BgElevated)
            .border(1.dp, if (selected) ApexPalette.NeonCyan else ApexPalette.BorderGlass, RoundedCornerShape(999.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label,
            color = if (selected) ApexPalette.NeonCyan else ApexPalette.TextPrimary,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
    }
}

@Composable
private fun SheetOptionCard(
    title: String,
    subtitle: String?,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) ApexPalette.NeonCyan.copy(alpha = 0.16f) else ApexPalette.BgElevated)
            .border(1.dp, if (selected) ApexPalette.NeonCyan else ApexPalette.BorderGlass, RoundedCornerShape(10.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            title,
            color = if (!enabled) ApexPalette.TextTertiary else if (selected) ApexPalette.NeonCyan else ApexPalette.TextPrimary,
            fontSize = 12.sp,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1
        )
        subtitle?.let {
            Text(
                it,
                color = ApexPalette.TextTertiary,
                fontSize = 8.sp,
                maxLines = 1
            )
        }
    }
}
