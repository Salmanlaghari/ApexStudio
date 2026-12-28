package com.apexstudio.app.ui.screens.export

import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.apexstudio.app.data.export.ExportProgressStage
import com.apexstudio.app.data.media.VideoThumbnailExtractor
import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.domain.model.ExportQuality
import com.apexstudio.app.domain.model.Project
import com.apexstudio.app.ui.theme.ApexThemeTokens
import com.apexstudio.app.ui.theme.EditorPalette as ApexPalette
import com.apexstudio.app.util.TimeFormat

/** Visual tokens matching the "Ready to Export" dark slate-navy + cyan design. */
internal object ExportReadyDesignTokens {
    val Bg = Color(0xFF0E171D)
    val RowBg = Color(0xFF131F26)
    val Divider = Color(0xFF22323B)
    val Accent = Color(0xFF00E5DF)
    val PillBg = Color(0xFF0F2329)
    val TrackBg = Color(0xFF24333C)
}

internal fun exportEstimatedProgressFraction(
    progress: Float,
    isExporting: Boolean,
    completed: Boolean
): Float = when {
    completed -> 1f
    isExporting -> progress.coerceIn(0f, 1f)
    else -> 0.58f
}

internal fun exportEstimatedSizeLabel(estimatedBytes: Long?): String =
    if (estimatedBytes != null && estimatedBytes > 0L) {
        "Estimated size: ${formatByteCount(estimatedBytes)}"
    } else {
        "Estimated size: Calculating…"
    }

@Composable
internal fun ExportProjectPreviewCard(
    project: Project?,
    isExporting: Boolean,
    progress: Float,
    completed: Boolean,
    stage: ExportProgressStage? = null,
    showWatermark: Boolean = true
) {
    val context = LocalContext.current
    val clip = remember(project?.clips) {
        project?.clips?.firstOrNull { it.trackIndex == 0 && (it.type == ClipType.VIDEO || it.type == ClipType.IMAGE) }
            ?: project?.clips?.firstOrNull { it.type == ClipType.VIDEO || it.type == ClipType.IMAGE }
    }
    val remoteOrImageUri = when {
        !project?.coverCustomUri.isNullOrBlank() -> project?.coverCustomUri
        !clip?.thumbnail.isNullOrBlank() -> clip?.thumbnail
        clip?.type == ClipType.IMAGE -> clip.uri
        else -> null
    }
    var videoFrame by remember(clip?.uri, project?.coverFrameMs) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(clip?.id, clip?.uri, clip?.trimStartMs, project?.coverFrameMs, remoteOrImageUri) {
        videoFrame = if (remoteOrImageUri == null && clip?.type == ClipType.VIDEO) {
            VideoThumbnailExtractor.extractFrame(
                context,
                clip.uri,
                (project?.coverFrameMs ?: clip.trimStartMs).coerceAtLeast(0L)
            )?.asImageBitmap()
        } else null
    }
    val progressFraction = when {
        completed -> 1f
        isExporting -> progress.coerceIn(0f, 1f)
        else -> 0f
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(ExportReadyDesignTokens.RowBg)
            .border(1.dp, ExportReadyDesignTokens.Divider, RoundedCornerShape(18.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                Modifier
                    .width(134.dp)
                    .height(88.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(ExportReadyDesignTokens.Bg)
                    .border(1.dp, ExportReadyDesignTokens.Divider, RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                when {
                    videoFrame != null -> Image(
                        videoFrame!!,
                        contentDescription = "Preview of ${project?.name ?: "video project"}",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    remoteOrImageUri != null -> AsyncImage(
                        model = Uri.parse(remoteOrImageUri),
                        contentDescription = "Preview of ${project?.name ?: "video project"}",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    else -> Box(
                        Modifier
                            .fillMaxSize()
                            .background(
                                Brush.linearGradient(
                                    listOf(Color(0xFF162A36), Color(0xFF0E4554))
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Default.Movie,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                }
                if (showWatermark) {
                    ApexWatermarkPreviewOverlay(Modifier.fillMaxSize())
                }
                Box(
                    Modifier
                        .align(Alignment.BottomEnd)
                        .clip(RoundedCornerShape(topStart = 8.dp))
                        .background(Color.Black.copy(alpha = 0.78f))
                        .padding(horizontal = 6.dp, vertical = 3.dp)
                ) {
                    Text(
                        TimeFormat.msToShort(project?.durationMs ?: 0L),
                        color = Color.White,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(
                    project?.name ?: "Untitled project",
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    "${project?.clips?.size ?: 0} media clips  ·  ${TimeFormat.msToShort(project?.durationMs ?: 0L)}",
                    color = ApexPalette.TextSecondary,
                    fontSize = 10.sp,
                    maxLines = 1
                )
                Text(
                    when {
                        completed -> "Saved"
                        isExporting -> "Processing… ${(progressFraction * 100).toInt()}%"
                        else -> "Ready"
                    },
                    color = if (completed || isExporting) ExportReadyDesignTokens.Accent else ApexPalette.TextTertiary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Spacer(Modifier.weight(1f))
            ExportProgressRing(
                progress = progressFraction,
                isActive = isExporting || completed,
                modifier = Modifier.size(52.dp)
            )
        }
        Text(
            if (isExporting) "Please wait…"
            else if (completed) "Your video is saved on this phone."
            else "Choose quality below, then tap Export.",
            color = ApexPalette.TextTertiary,
            fontSize = 9.sp,
            maxLines = 2
        )
    }
}

@Composable
internal fun ExportBrandHeader(
    onSettings: (() -> Unit)?,
    onBack: (() -> Unit)? = null,
    onExport: (() -> Unit)? = null,
    exportEnabled: Boolean = true,
    isExporting: Boolean = false,
    title: String = "Ready to Export"
) {
    val theme = ApexThemeTokens.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(ExportReadyDesignTokens.Bg)
    ) {
        if (onBack != null || onExport != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (onBack != null) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("export-ready-back")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                            contentDescription = "Back",
                            tint = Color.White,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                } else {
                    Spacer(Modifier.width(48.dp))
                }
                Text(
                    text = title,
                    color = Color.White,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .wrapContentWidth(Alignment.CenterHorizontally)
                )
                if (onExport != null) {
                    Box(
                        modifier = Modifier
                            .defaultMinSize(minWidth = 64.dp, minHeight = 48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(enabled = exportEnabled, onClick = onExport, role = Role.Button)
                            .padding(horizontal = 12.dp)
                            .testTag("export-ready-top-action"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (isExporting) "Cancel" else "Export",
                            color = if (exportEnabled) ExportReadyDesignTokens.Accent else ApexPalette.TextMuted,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                } else if (onSettings != null) {
                    IconButton(onClick = onSettings, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Default.Settings, contentDescription = "Settings", tint = Color.White)
                    }
                } else {
                    Spacer(Modifier.width(48.dp))
                }
            }
            HorizontalDivider(color = ExportReadyDesignTokens.Divider, thickness = 1.dp)
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Canvas(Modifier.size(28.dp)) {
                val w = size.width
                val h = size.height
                val mark = Path().apply {
                    moveTo(w * .08f, h * .88f)
                    lineTo(w * .48f, h * .10f)
                    quadraticTo(w * .52f, h * .01f, w * .57f, h * .10f)
                    lineTo(w * .96f, h * .88f)
                }
                drawPath(
                    mark,
                    Brush.linearGradient(listOf(ExportReadyDesignTokens.Accent, Color(0xFF547BFF), theme.primary)),
                    style = Stroke(
                        width = w * .18f,
                        cap = StrokeCap.Round,
                        join = androidx.compose.ui.graphics.StrokeJoin.Round
                    )
                )
                drawLine(
                    ExportReadyDesignTokens.Accent,
                    Offset(w * .28f, h * .62f),
                    Offset(w * .75f, h * .62f),
                    strokeWidth = w * .14f,
                    cap = StrokeCap.Round
                )
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Row {
                    Text("Apex", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    Text("Studio", color = ExportReadyDesignTokens.Accent, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                }
                Text("AI VIDEO EDITOR", color = ApexPalette.TextSecondary, fontSize = 7.sp, letterSpacing = 2.sp)
            }
            if (onSettings != null && (onBack != null || onExport != null)) {
                IconButton(onClick = onSettings, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Default.Settings, contentDescription = "Settings", tint = ApexPalette.TextSecondary)
                }
            }
        }
    }
}

internal fun exportFrameRateDisclosure(
    frameRate: Int,
    ultraSmooth: Boolean = false
): String = when {
    ultraSmooth && frameRate == 60 -> "Extra smooth video."
    frameRate == 60 -> "Smooth video."
    frameRate > 60 -> "Very smooth video."
    else -> "Standard video."
}

internal fun exportFrameRateOptionsForScope(wholeProject: Boolean): List<Int> =
    listOf(24, 30, 60, 90, 120)

internal fun exportFrameRateForScope(frameRate: Int, wholeProject: Boolean): Int =
    frameRate.takeIf { it in exportFrameRateOptionsForScope(wholeProject) } ?: 60

internal fun defaultWholeProjectExport(
    mainClipCount: Int,
    timelineDurationMs: Long,
    selectedDurationMs: Long,
    wholeProjectBlocked: Boolean
): Boolean = !wholeProjectBlocked && mainClipCount > 0 &&
    (mainClipCount > 1 || timelineDurationMs > selectedDurationMs + 150L)

@Composable
internal fun ExportPrimarySettingsRows(
    resolution: String,
    frameRate: Int,
    enabled: Boolean,
    onResolutionSelected: (String) -> Unit,
    onFrameRateSelected: (Int) -> Unit,
    resolutionUnavailableReason: String? = null,
    ultraSmooth: Boolean = false,
    quality: ExportQuality? = null,
    onQualitySelected: ((ExportQuality) -> Unit)? = null,
    bitrateMbps: Int? = null,
    onBitrateSelected: ((Int) -> Unit)? = null
) {
    val resolutionOptions = listOf(
        "720P" to "1280 × 720",
        "1080P" to "1920 × 1080",
        "1440P" to "2560 × 1440",
        "4K" to "3840 × 2160",
        "8K" to "8K UHD • exact device support required"
    )
    val fpsOptions = listOf(24, 30, 60, 90, 120).map { "$it FPS" to "${it} fps" }
    val qualityOptions = ExportQuality.entries.map { it.label to when (it) {
        ExportQuality.HIGH -> "Best clarity and detail"
        ExportQuality.MEDIUM -> "Balanced size and quality"
        ExportQuality.LOW -> "Smaller file size"
    } }
    val bitrateOptions = listOf(0, 8, 12, 16, 24, 32).map { mbps ->
        (if (mbps == 0) "Auto" else "$mbps Mbps") to
            (if (mbps == 0) "Match quality preset" else "Target video bitrate")
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(ExportReadyDesignTokens.RowBg)
            .border(1.dp, ExportReadyDesignTokens.Divider, RoundedCornerShape(14.dp))
    ) {
        ExportSettingPickerRow(
            label = "Resolution",
            value = resolution.uppercase(),
            options = resolutionOptions,
            selected = resolution.uppercase(),
            enabled = enabled,
            highlightedPill = true,
            testTag = "export-resolution-setting",
            onSelect = onResolutionSelected,
            disabledOptionDetails = resolutionUnavailableReason?.let { mapOf("8K" to it) }.orEmpty()
        )
        HorizontalDivider(color = ExportReadyDesignTokens.Divider, thickness = 1.dp)
        ExportSettingPickerRow(
            label = "Frame Rate",
            value = "$frameRate fps",
            options = fpsOptions,
            selected = "$frameRate FPS",
            enabled = enabled,
            highlightedPill = false,
            testTag = "export-frame-rate-setting",
            onSelect = { onFrameRateSelected(it.substringBefore(' ').toInt()) }
        )
        if (quality != null && onQualitySelected != null) {
            HorizontalDivider(color = ExportReadyDesignTokens.Divider, thickness = 1.dp)
            ExportSettingPickerRow(
                label = "Quality",
                value = quality.label,
                options = qualityOptions,
                selected = quality.label,
                enabled = enabled && (bitrateMbps == null || bitrateMbps == 0),
                highlightedPill = false,
                testTag = "export-quality-setting",
                onSelect = { label ->
                    ExportQuality.entries.firstOrNull { it.label == label }?.let(onQualitySelected)
                }
            )
        }
        HorizontalDivider(color = ExportReadyDesignTokens.Divider, thickness = 1.dp)
        ExportSettingPickerRow(
            label = "Format",
            value = "MP4",
            options = null,
            selected = "MP4",
            enabled = false,
            highlightedPill = false,
            testTag = "export-format-setting",
            onSelect = {}
        )
        if (bitrateMbps != null && onBitrateSelected != null) {
            HorizontalDivider(color = ExportReadyDesignTokens.Divider, thickness = 1.dp)
            ExportSettingPickerRow(
                label = "Bitrate",
                value = if (bitrateMbps == 0) "Auto" else "$bitrateMbps Mbps",
                options = bitrateOptions,
                selected = if (bitrateMbps == 0) "Auto" else "$bitrateMbps Mbps",
                enabled = enabled,
                highlightedPill = false,
                testTag = "export-bitrate-setting",
                onSelect = { label ->
                    val parsed = if (label == "Auto") 0 else label.substringBefore(' ').toIntOrNull() ?: 0
                    onBitrateSelected(parsed)
                }
            )
        }
    }
    Text(
        exportFrameRateDisclosure(frameRate, ultraSmooth),
        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
        color = ApexPalette.TextSecondary,
        fontSize = 10.sp,
        maxLines = 2
    )
}

@Composable
private fun ExportSettingPickerRow(
    label: String,
    value: String,
    options: List<Pair<String, String>>?,
    selected: String,
    enabled: Boolean,
    highlightedPill: Boolean,
    testTag: String,
    onSelect: (String) -> Unit,
    disabledOptionDetails: Map<String, String> = emptyMap()
) {
    var expanded by remember(testTag) { mutableStateOf(false) }
    Box {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 54.dp)
                .then(
                    if (options != null) Modifier.clickable(enabled = enabled, role = Role.Button) { expanded = true }
                    else Modifier
                )
                .testTag(testTag)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = label,
                color = Color.White,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1
            )
            if (highlightedPill) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(ExportReadyDesignTokens.PillBg)
                        .border(1.5.dp, ExportReadyDesignTokens.Accent, RoundedCornerShape(8.dp))
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = value,
                        color = ExportReadyDesignTokens.Accent,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                    Icon(
                        Icons.Default.ArrowDropDown,
                        contentDescription = null,
                        tint = ExportReadyDesignTokens.Accent,
                        modifier = Modifier.size(18.dp)
                    )
                }
            } else {
                Text(
                    text = value,
                    color = if (enabled || options == null) Color.White else ApexPalette.TextSecondary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Normal,
                    maxLines = 1
                )
            }
        }
        if (options != null) {
            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
                modifier = Modifier.background(ExportReadyDesignTokens.RowBg)
            ) {
                options.forEach { (optionLabel, detail) ->
                    val disabledReason = disabledOptionDetails[optionLabel]
                    DropdownMenuItem(
                        enabled = disabledReason == null,
                        text = {
                            Column {
                                Text(optionLabel, color = Color.White, fontWeight = FontWeight.SemiBold)
                                Text(disabledReason ?: detail, color = ApexPalette.TextSecondary, fontSize = 10.sp)
                            }
                        },
                        trailingIcon = if (optionLabel.equals(selected, ignoreCase = true)) {
                            { Text("✓", color = ExportReadyDesignTokens.Accent, fontWeight = FontWeight.Bold) }
                        } else null,
                        onClick = {
                            if (disabledReason == null) {
                                expanded = false
                                onSelect(optionLabel)
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
internal fun ExportEstimatedSizeProgressBar(
    estimatedBytes: Long?,
    progress: Float,
    isExporting: Boolean,
    completed: Boolean,
    modifier: Modifier = Modifier
) {
    val fraction = exportEstimatedProgressFraction(progress, isExporting, completed)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 6.dp)
            .testTag("export-estimated-size-bar"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = exportEstimatedSizeLabel(estimatedBytes),
            color = Color.White.copy(alpha = 0.9f),
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(ExportReadyDesignTokens.TrackBg)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(999.dp))
                    .background(ExportReadyDesignTokens.Accent)
            )
        }
    }
}

@Composable
internal fun ExportReadyBottomBar(
    onCopyLink: () -> Unit,
    onSaveDraft: () -> Unit,
    onShare: () -> Unit,
    modifier: Modifier = Modifier,
    copyEnabled: Boolean = true,
    saveDraftEnabled: Boolean = true,
    shareEnabled: Boolean = true
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(ExportReadyDesignTokens.Bg)
    ) {
        HorizontalDivider(color = ExportReadyDesignTokens.Divider, thickness = 1.dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            ExportReadyActionItem(
                icon = Icons.Default.Link,
                label = "Copy Link",
                enabled = copyEnabled,
                testTag = "export-action-copy-link",
                onClick = onCopyLink,
                modifier = Modifier.weight(1f)
            )
            ExportReadyActionItem(
                icon = Icons.Default.Save,
                label = "Save Draft",
                enabled = saveDraftEnabled,
                testTag = "export-action-save-draft",
                onClick = onSaveDraft,
                modifier = Modifier.weight(1f)
            )
            ExportReadyActionItem(
                icon = Icons.Default.Share,
                label = "Share",
                enabled = shareEnabled,
                testTag = "export-action-share",
                onClick = onShare,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun ExportReadyActionItem(
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tint = if (enabled) ExportReadyDesignTokens.Accent else ApexPalette.TextMuted
    Column(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(enabled = enabled, onClick = onClick, role = Role.Button)
            .padding(vertical = 6.dp)
            .testTag(testTag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
        Text(
            text = label,
            color = if (enabled) Color.White.copy(alpha = 0.88f) else ApexPalette.TextMuted,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1
        )
    }
}

@Composable
private fun ExportProgressRing(progress: Float, isActive: Boolean, modifier: Modifier = Modifier) {
    val fraction = progress.coerceIn(0f, 1f)
    val percentage = if (isActive && fraction > 0f) (fraction * 100f).toInt().coerceIn(1, 100) else null
    Box(modifier.testTag("export-progress-ring"), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = 4.dp.toPx()
            val arcSize = Size(size.width - stroke, size.height - stroke)
            drawArc(
                color = ExportReadyDesignTokens.TrackBg,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(stroke / 2f, stroke / 2f),
                size = arcSize,
                style = Stroke(stroke, cap = StrokeCap.Round)
            )
            if (fraction > 0f) {
                drawArc(
                    brush = Brush.sweepGradient(
                        listOf(ExportReadyDesignTokens.Accent, Color(0xFF427BFF), ExportReadyDesignTokens.Accent)
                    ),
                    startAngle = -90f,
                    sweepAngle = 360f * fraction,
                    useCenter = false,
                    topLeft = Offset(stroke / 2f, stroke / 2f),
                    size = arcSize,
                    style = Stroke(stroke, cap = StrokeCap.Round)
                )
            }
        }
        Text(
            text = percentage?.let { "$it%" } ?: if (isActive) "Preparing" else "Ready",
            color = if (percentage == null) ApexPalette.TextTertiary else ExportReadyDesignTokens.Accent,
            fontSize = if (percentage == null) 6.sp else 10.sp,
            fontWeight = FontWeight.ExtraBold
        )
    }
}


/**
 * Manual Dolby Vision toggle with real encoder gating, honest fallback selector
 * (HDR10 / HLG / SDR only when supported), and preview-vs-export indicator.
 */
@Composable
internal fun DolbyVisionOptionContent(
    dolbyVisionEnabled: Boolean,
    selectedHdrMode: com.apexstudio.app.domain.model.HdrOutputMode,
    capability: com.apexstudio.app.data.export.HdrExportCapabilitySnapshot?,
    enabled: Boolean,
    isPhotoExport: Boolean,
    onToggleDolbyVision: (Boolean) -> Unit,
    onSelectFallbackMode: (com.apexstudio.app.domain.model.HdrOutputMode) -> Unit
) {
    val dv = capability?.dolbyVision
    val dvSupported = !isPhotoExport && dv is com.apexstudio.app.data.export.DolbyVisionAvailability.Supported
    val effectiveMode = if (dolbyVisionEnabled) {
        com.apexstudio.app.domain.model.HdrOutputMode.DOLBY_VISION
    } else selectedHdrMode
    val unavailableReason = when {
        isPhotoExport -> "Dolby Vision video encoding is unavailable for still-photo export. Choose SDR."
        dv is com.apexstudio.app.data.export.DolbyVisionAvailability.Unsupported -> dv.reason
        dv == com.apexstudio.app.data.export.DolbyVisionAvailability.Checking || dv == null ->
            "Checking device Dolby Vision encoder capabilities…"
        else -> null
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF141824))
            .border(1.dp, Color(0xFF283044), RoundedCornerShape(12.dp))
            .padding(12.dp)
            .testTag("dolby_vision_section"),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    "Dolby Vision (10-bit BT.2020 PQ)",
                    color = if (dvSupported) ApexPalette.TextPrimary else ApexPalette.TextSecondary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    if (dvSupported) {
                        val supported = dv as com.apexstudio.app.data.export.DolbyVisionAvailability.Supported
                        "${supported.profileLabel} · ${if (supported.hardwareAccelerated) "Hardware encoder" else "Platform encoder"}"
                    } else "Manual opt-in · Requires device Dolby Vision encoder",
                    color = if (dvSupported) ApexPalette.NeonCyan else ApexPalette.TextTertiary,
                    fontSize = 10.sp
                )
            }
            androidx.compose.material3.Switch(
                checked = dolbyVisionEnabled && dvSupported,
                onCheckedChange = onToggleDolbyVision,
                enabled = enabled && dvSupported,
                modifier = Modifier.testTag("dolby_vision_switch")
            )
        }
        if (unavailableReason != null) {
            Text(
                text = unavailableReason,
                color = if (dolbyVisionEnabled) ApexPalette.Danger else ApexPalette.TextSecondary,
                fontSize = 10.sp,
                modifier = Modifier.testTag("dolby_vision_unavailable_reason")
            )
        }
        if (!dvSupported && capability != null) {
            val fallbacks = capability.availableFallbacks
            Text(
                text = "Available output formats on this device:",
                color = ApexPalette.TextTertiary,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                fallbacks.forEach { mode ->
                    val selected = !dolbyVisionEnabled && selectedHdrMode == mode
                    Box(
                        modifier = Modifier
                            .heightIn(min = 36.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (selected) ApexPalette.NeonCyan.copy(alpha = 0.2f) else Color(0xFF1F2433))
                            .border(
                                1.dp,
                                if (selected) ApexPalette.NeonCyan else Color(0xFF32394D),
                                RoundedCornerShape(8.dp)
                            )
                            .clickable(enabled = enabled) { onSelectFallbackMode(mode) }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                            .testTag("hdr_fallback_${mode.name.lowercase()}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = mode.label,
                            color = if (selected) ApexPalette.NeonCyan else ApexPalette.TextPrimary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
        val previewNotice = capability?.let {
            com.apexstudio.app.data.export.previewVsExportHdrNotice(
                targetMode = effectiveMode,
                displayHdr = it.displayHdr,
                dvAvailability = it.dolbyVision
            )
        }
        if (previewNotice != null) {
            Text(
                text = previewNotice,
                color = ApexPalette.NeonCyan,
                fontSize = 10.sp,
                modifier = Modifier.testTag("hdr_preview_export_notice")
            )
        }
        Text(
            text = "Only genuine video/dolby-vision encodes are labelled Dolby Vision. Fallback exports are always labelled with their actual format (HDR10, HLG, or SDR).",
            color = ApexPalette.TextTertiary,
            fontSize = 9.sp
        )
    }
}
