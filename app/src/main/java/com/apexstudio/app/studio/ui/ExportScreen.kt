package com.apexstudio.app.studio.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.apexstudio.app.R
import com.apexstudio.app.studio.state.ExportFormat
import com.apexstudio.app.studio.state.ExportQuality
import com.apexstudio.app.studio.state.ExportResolution
import com.apexstudio.app.studio.state.StudioUiState
import com.apexstudio.app.studio.state.StudioViewModel
import com.apexstudio.app.studio.state.VideoFilterPreset
import com.apexstudio.app.studio.state.buildVideoFilterColorMatrix
import com.apexstudio.app.studio.state.formatTimeSec
import com.apexstudio.app.studio.theme.BodyFontFamily
import com.apexstudio.app.studio.theme.DisplayFontFamily
import com.apexstudio.app.studio.theme.MonoFontFamily
import com.apexstudio.app.studio.theme.StudioColors
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Centred Export screen with live thumbnail preview, filename field,
 * format/resolution/fps/quality selectors, dynamically computed file size,
 * animated gradient progress export action, and back navigation.
 */
@Composable
fun ExportScreen(
    state: StudioUiState,
    vm: StudioViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val config = state.exportConfig
    val previewClip = state.selectedClip
    val previewRes = previewClip?.imageRes ?: R.drawable.img_mountain_lake
    val previewFilter = previewClip?.filter ?: VideoFilterPreset.ORIGINAL
    val totalDuration = state.totalDurationSec
    val estimatedMb = remember(config.resolution, config.fps, config.quality, config.format, totalDuration) {
        config.estimatedSizeMb(totalDuration)
    }
    val sizeProgress = (estimatedMb / 180f).coerceIn(0.08f, 1f)
    val animatedExportProgress by animateFloatAsState(
        targetValue = config.progress,
        animationSpec = tween(durationMillis = 120),
        label = "export_progress",
    )
    val isInspection = LocalInspectionMode.current

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(StudioColors.Background)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 20.dp),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(StudioColors.Panel)
                .border(1.dp, StudioColors.Border, RoundedCornerShape(22.dp))
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Card header with Back button
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(StudioColors.PanelElevated)
                        .border(1.dp, StudioColors.Border, RoundedCornerShape(12.dp))
                        .clickable(onClick = onBack)
                        .testTag("export_back_button"),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back to Video Editor",
                        tint = StudioColors.TextPrimary,
                        modifier = Modifier.size(20.dp),
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Export Video",
                        fontFamily = DisplayFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 19.sp,
                        color = StudioColors.TextPrimary,
                    )
                    Text(
                        text = "${config.resolution.details} · ${config.fps} fps · ${config.format.label}",
                        fontFamily = MonoFontFamily,
                        fontSize = 11.sp,
                        color = StudioColors.Cyan,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(StudioColors.PanelElevated)
                        .border(1.dp, StudioColors.BorderStrong, RoundedCornerShape(999.dp))
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = formatTimeSec(totalDuration),
                        fontFamily = MonoFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 11.sp,
                        color = StudioColors.TextPrimary,
                    )
                }
            }

            // Thumbnail preview card
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(16.dp))
                    .background(StudioColors.InputBg)
                    .border(1.dp, StudioColors.BorderStrong, RoundedCornerShape(16.dp)),
            ) {
                val colorMatrix = remember(previewFilter) {
                    buildVideoFilterColorMatrix(previewFilter)
                }
                AsyncImage(
                    model = previewRes,
                    contentDescription = "Export video thumbnail preview",
                    placeholder = if (isInspection) painterResource(previewRes) else null,
                    error = painterResource(previewRes),
                    contentScale = ContentScale.Crop,
                    colorFilter = ColorFilter.colorMatrix(colorMatrix),
                    modifier = Modifier.fillMaxSize(),
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.25f)),
                )
                // Center play glyph indicator
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(52.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.55f))
                        .border(1.5.dp, Color.White.copy(alpha = 0.7f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = "Preview frame",
                        tint = Color.White,
                        modifier = Modifier.size(30.dp),
                    )
                }
                // Output badge bottom-left
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(10.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color.Black.copy(alpha = 0.68f))
                        .border(1.dp, StudioColors.Cyan.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = config.fileName,
                        fontFamily = MonoFontFamily,
                        fontSize = 11.sp,
                        color = StudioColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                // Duration badge bottom-right
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(10.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color.Black.copy(alpha = 0.68f))
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = "${state.clips.size} clips · ${formatTimeSec(totalDuration)}",
                        fontFamily = MonoFontFamily,
                        fontSize = 10.5.sp,
                        color = StudioColors.TextSecondary,
                    )
                }
            }

            // File name input
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "File Name",
                        fontFamily = BodyFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.5.sp,
                        color = StudioColors.TextSecondary,
                    )
                    Text(
                        text = "Output: ${config.fileName}",
                        fontFamily = MonoFontFamily,
                        fontSize = 11.sp,
                        color = StudioColors.Cyan,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                OutlinedTextField(
                    value = config.baseName,
                    onValueChange = vm::updateExportBaseName,
                    singleLine = true,
                    enabled = !config.isExporting,
                    placeholder = {
                        Text(
                            text = "My_Video",
                            color = StudioColors.TextMuted,
                            fontFamily = BodyFontFamily,
                        )
                    },
                    suffix = {
                        Text(
                            text = ".${config.format.extension}",
                            fontFamily = MonoFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            color = StudioColors.Violet,
                        )
                    },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = StudioColors.InputBg,
                        unfocusedContainerColor = StudioColors.InputBg,
                        disabledContainerColor = StudioColors.InputBg.copy(alpha = 0.6f),
                        focusedBorderColor = StudioColors.Cyan,
                        unfocusedBorderColor = StudioColors.Border,
                        focusedTextColor = StudioColors.TextPrimary,
                        unfocusedTextColor = StudioColors.TextPrimary,
                        cursorColor = StudioColors.Cyan,
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("export_filename_input"),
                )
            }

            // Format selector (MP4 / MOV / WEBM)
            ExportOptionSection(title = "Format") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ExportFormat.entries.forEach { format ->
                        ExportOptionPill(
                            label = format.label,
                            subtitle = ".${format.extension}",
                            selected = config.format == format,
                            enabled = !config.isExporting,
                            testTag = "export_format_${format.extension}",
                            onClick = { vm.setExportFormat(format) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            // Resolution selector (720p / 1080p / 4K)
            ExportOptionSection(title = "Resolution") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ExportResolution.entries.forEach { res ->
                        ExportOptionPill(
                            label = res.label,
                            subtitle = res.details,
                            selected = config.resolution == res,
                            enabled = !config.isExporting,
                            testTag = "export_res_${res.label}",
                            onClick = { vm.setExportResolution(res) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            // Frame Rate selector (24 / 30 / 60 fps)
            ExportOptionSection(title = "Frame Rate") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(24, 30, 60).forEach { fps ->
                        ExportOptionPill(
                            label = "$fps fps",
                            subtitle = when (fps) {
                                24 -> "Cinema"
                                60 -> "Smooth"
                                else -> "Standard"
                            },
                            selected = config.fps == fps,
                            enabled = !config.isExporting,
                            testTag = "export_fps_$fps",
                            onClick = { vm.setExportFps(fps) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            // Quality selector (Low / Medium / High)
            ExportOptionSection(title = "Quality") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ExportQuality.entries.forEach { quality ->
                        ExportOptionPill(
                            label = quality.label,
                            subtitle = "${(quality.factor * config.resolution.bitrateMbps).roundToInt()} Mbps",
                            selected = config.quality == quality,
                            enabled = !config.isExporting,
                            testTag = "export_quality_${quality.name.lowercase()}",
                            onClick = { vm.setExportQuality(quality) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            // Dynamic estimated file size meter
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(StudioColors.InputBg)
                    .border(1.dp, StudioColors.Border, RoundedCornerShape(14.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Storage,
                            contentDescription = "Estimated file size",
                            tint = StudioColors.Cyan,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = "Estimated Size",
                            fontFamily = BodyFontFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 13.sp,
                            color = StudioColors.TextSecondary,
                        )
                    }
                    Text(
                        text = String.format(Locale.US, "%.1f MB", estimatedMb),
                        fontFamily = MonoFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp,
                        color = StudioColors.TextPrimary,
                        modifier = Modifier.testTag("export_estimated_size"),
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(StudioColors.BorderStrong),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(sizeProgress)
                            .height(6.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(StudioColors.AccentGradient),
                    )
                }
            }

            // Export Action / Progress / Success states
            AnimatedContent(
                targetState = when {
                    config.completed -> "done"
                    config.isExporting -> "progress"
                    else -> "idle"
                },
                label = "export_action_state",
            ) { phase ->
                when (phase) {
                    "progress" -> {
                        val pct = (animatedExportProgress * 100f).roundToInt().coerceIn(0, 100)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(StudioColors.PanelElevated)
                                .border(1.dp, StudioColors.Cyan.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                                .padding(16.dp)
                                .testTag("export_progress_container"),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = config.statusText.ifEmpty { "Exporting…" },
                                    fontFamily = BodyFontFamily,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 13.sp,
                                    color = StudioColors.TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "$pct%",
                                    fontFamily = MonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    color = StudioColors.Cyan,
                                    modifier = Modifier.testTag("export_progress_percent"),
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(10.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(StudioColors.InputBg),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(animatedExportProgress.coerceIn(0.02f, 1f))
                                        .height(10.dp)
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(StudioColors.AccentGradient),
                                )
                            }
                        }
                    }

                    "done" -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(StudioColors.Emerald.copy(alpha = 0.12f))
                                .border(1.dp, StudioColors.Emerald.copy(alpha = 0.55f), RoundedCornerShape(16.dp))
                                .padding(16.dp)
                                .testTag("export_success_banner"),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = "Export complete",
                                    tint = StudioColors.Emerald,
                                    modifier = Modifier.size(28.dp),
                                )
                                Column {
                                    Text(
                                        text = "Export Complete",
                                        fontFamily = DisplayFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 16.sp,
                                        color = StudioColors.TextPrimary,
                                    )
                                    Text(
                                        text = "${config.fileName} · ${String.format(Locale.US, "%.1f MB", estimatedMb)} · ${config.resolution.label}",
                                        fontFamily = MonoFontFamily,
                                        fontSize = 11.5.sp,
                                        color = StudioColors.TextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                OutlinedButton(
                                    onClick = vm::resetExportStatus,
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        contentColor = StudioColors.TextPrimary,
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("export_again_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Refresh,
                                        contentDescription = "Export again",
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Export Again",
                                        fontFamily = BodyFontFamily,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 13.sp,
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(StudioColors.AccentGradient)
                                        .clickable(onClick = onBack)
                                        .testTag("export_done_back_button"),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = "Back to Editor",
                                        fontFamily = DisplayFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.5.sp,
                                        color = StudioColors.Background,
                                    )
                                }
                            }
                        }
                    }

                    else -> {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(54.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(StudioColors.AccentGradient)
                                    .clickable(onClick = vm::startExport)
                                    .testTag("export_start_button"),
                                contentAlignment = Alignment.Center,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.FileDownload,
                                        contentDescription = "Export video",
                                        tint = StudioColors.Background,
                                        modifier = Modifier.size(22.dp),
                                    )
                                    Text(
                                        text = "Export ${config.fileName}",
                                        fontFamily = DisplayFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 15.sp,
                                        color = StudioColors.Background,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }

                            OutlinedButton(
                                onClick = onBack,
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = StudioColors.TextSecondary,
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("export_return_editor_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = "Back",
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Back to Video Editor",
                                    fontFamily = BodyFontFamily,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 13.5.sp,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ExportOptionSection(
    title: String,
    content: @Composable () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
        Text(
            text = title,
            fontFamily = BodyFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 12.5.sp,
            color = StudioColors.TextSecondary,
        )
        content()
    }
}

@Composable
private fun ExportOptionPill(
    label: String,
    subtitle: String,
    selected: Boolean,
    enabled: Boolean,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(12.dp))
            .background(
                if (selected) StudioColors.VioletSoft.copy(alpha = 0.2f)
                else StudioColors.InputBg
            )
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) StudioColors.Cyan else StudioColors.Border,
                shape = RoundedCornerShape(12.dp),
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 10.dp)
            .testTag(testTag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = label,
            fontFamily = DisplayFontFamily,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
            fontSize = 13.sp,
            color = if (selected) StudioColors.Cyan else StudioColors.TextPrimary,
            maxLines = 1,
        )
        Text(
            text = subtitle,
            fontFamily = MonoFontFamily,
            fontSize = 10.sp,
            color = if (selected) StudioColors.TextPrimary else StudioColors.TextMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
