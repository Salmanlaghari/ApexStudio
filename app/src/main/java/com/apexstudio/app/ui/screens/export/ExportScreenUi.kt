package com.apexstudio.app.ui.screens.export

import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.apexstudio.app.data.export.ExportProgressStage
import com.apexstudio.app.data.media.VideoThumbnailExtractor
import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.domain.model.Project
import com.apexstudio.app.ui.theme.EditorPalette as ApexPalette
import com.apexstudio.app.ui.theme.ApexThemeTokens
import com.apexstudio.app.util.TimeFormat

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
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
            .background(ApexPalette.BgSurface)
            .border(1.dp, ApexPalette.BorderGlass, RoundedCornerShape(18.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(11.dp)) {
            Box(
                Modifier.width(134.dp).height(88.dp).clip(RoundedCornerShape(12.dp))
                    .background(ApexPalette.BgElevated),
                contentAlignment = Alignment.Center
            ) {
                when {
                    videoFrame != null -> Image(videoFrame!!, contentDescription = "Preview of ${project?.name ?: "video project"}", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    remoteOrImageUri != null -> AsyncImage(
                        model = Uri.parse(remoteOrImageUri),
                        contentDescription = "Preview of ${project?.name ?: "video project"}",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    else -> Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFF241146), Color(0xFF10506A)))), contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.Movie, contentDescription = null, tint = ApexPalette.TextPrimary, modifier = Modifier.size(32.dp))
                    }
                }
                if (showWatermark) {
                    ApexWatermarkPreviewOverlay(Modifier.fillMaxSize())
                }
                Box(Modifier.align(Alignment.BottomEnd).clip(RoundedCornerShape(topStart = 8.dp)).background(androidx.compose.ui.graphics.Color.Black.copy(alpha = .75f)).padding(horizontal = 6.dp, vertical = 3.dp)) {
                    Text(TimeFormat.msToShort(project?.durationMs ?: 0L), color = ApexPalette.TextPrimary, fontSize = 9.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(project?.name ?: "Untitled project", color = ApexPalette.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${project?.clips?.size ?: 0} media clips  ·  ${TimeFormat.msToShort(project?.durationMs ?: 0L)}", color = ApexPalette.TextSecondary, fontSize = 10.sp, maxLines = 1)
                Text(
                    when {
                        completed -> "Saved"
                        isExporting -> "Processing… ${(progressFraction * 100).toInt()}%"
                        else -> "Ready"
                    },
                    color = if (completed || isExporting) ApexPalette.NeonCyan else ApexPalette.TextTertiary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            // Single clear % lives in the ring + status line above;
            // no duplicate percentage row.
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
internal fun ExportBrandHeader(onSettings: (() -> Unit)?) {
    val theme = ApexThemeTokens.current
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Canvas(Modifier.size(42.dp)) {
            val w = size.width
            val h = size.height
            val mark = Path().apply {
                moveTo(w * .08f, h * .88f)
                lineTo(w * .48f, h * .10f)
                quadraticTo(w * .52f, h * .01f, w * .57f, h * .10f)
                lineTo(w * .96f, h * .88f)
            }
            drawPath(mark, Brush.linearGradient(listOf(theme.secondary, Color(0xFF547BFF), theme.primary)), style = androidx.compose.ui.graphics.drawscope.Stroke(width = w * .18f, cap = StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
            drawLine(Color(0xFF8A70FF), Offset(w * .28f, h * .62f), Offset(w * .75f, h * .62f), strokeWidth = w * .14f, cap = StrokeCap.Round)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Row {
                Text("Apex", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                Text("Studio", color = ApexPalette.NeonPurple, fontSize = 19.sp, fontWeight = FontWeight.Bold)
            }
            Text("AI VIDEO EDITOR", color = ApexPalette.TextSecondary, fontSize = 7.sp, letterSpacing = 2.sp)
        }
        if (onSettings != null) {
            IconButton(onClick = onSettings) {
                Icon(Icons.Default.Settings, contentDescription = "Settings", tint = ApexPalette.TextPrimary)
            }
        }
    }
}

internal fun exportFrameRateDisclosure(
    frameRate: Int,
    ultraSmooth: Boolean = false
): String = when {
    // Ultra Smooth HDR: deterministic frame blending, never AI/optical
    // flow, and the HDR-style grade exports as standard SDR (not HDR10).
    ultraSmooth && frameRate == 60 -> "Extra smooth video."
    frameRate == 60 -> "Smooth video."
    frameRate > 60 -> "Very smooth video."
    else -> "Standard video."
}

// Whole-project export par bhi 90/120fps (Prince, 15 Dec 2026:
// Colours HD 4K 60/120fps settings). Encoder target hai; source
// se zyada fps par frames repeat hote hain, interpolation nahi.
internal fun exportFrameRateOptionsForScope(wholeProject: Boolean): List<Int> =
    listOf(24, 30, 60, 90, 120)

internal fun exportFrameRateForScope(frameRate: Int, wholeProject: Boolean): Int =
    frameRate.takeIf { it in exportFrameRateOptionsForScope(wholeProject) } ?: 60

/**
 * Export ka default scope poori timeline hai (CapCut jaisa): Prince ka
 * 23s project 15s export hua kyunki default "Selected clip" tha.
 * Whole project tab default hai jab timeline selected clip se lambi
 * ho ya main clips ek se zyada hon — bashart whole-project export
 * blocked na ho (overlay/AR wale project selected-clip par rehte
 * hain taake woh features export se na giren). User chip tap kare
 * to uski choice hi chalti hai.
 */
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
    ultraSmooth: Boolean = false
) {
    val resolutionOptions = listOf(
        "720P" to "1280 × 720",
        "1080P" to "1920 × 1080",
        "1440P" to "2560 × 1440",
        "4K" to "3840 × 2160",
        "8K" to "8K UHD • exact device support required"
    )
    val fpsOptions = listOf(24, 30, 60, 90, 120).map { "$it FPS" to "${it} fps" }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ExportSettingPickerRow(
            badge = if (resolution.equals("8K", ignoreCase = true)) "8K" else "HD",
            value = when (resolution.uppercase()) {
                "4K" -> "4K"
                "8K" -> "8K"
                else -> "${resolution.removeSuffix("P").removeSuffix("p")}p"
            },
            subtitle = when (resolution.uppercase()) {
                "720P" -> "HD resolution"
                "1440P" -> "2K QHD resolution"
                "4K" -> "Ultra HD resolution"
                "8K" -> "8K UHD; device and memory gated"
                else -> "Full HD resolution"
            },
            options = resolutionOptions,
            selected = resolution.uppercase(),
            enabled = enabled,
            testTag = "export-resolution-setting",
            onSelect = onResolutionSelected,
            disabledOptionDetails = resolutionUnavailableReason?.let { mapOf("8K" to it) }.orEmpty()
        )
        ExportSettingPickerRow(
            badge = "FPS",
            value = "$frameRate FPS",
            subtitle = if (frameRate >= 60) "Smooth" else "Standard",
            options = fpsOptions,
            selected = "$frameRate FPS",
            enabled = enabled,
            testTag = "export-frame-rate-setting",
            onSelect = { onFrameRateSelected(it.substringBefore(' ').toInt()) }
        )
        Text(
            exportFrameRateDisclosure(frameRate, ultraSmooth),
            modifier = Modifier.padding(horizontal = 4.dp),
            color = ApexPalette.TextSecondary,
            fontSize = 9.sp,
            maxLines = 2
        )
        ExportSettingPickerRow(
            badge = "FILE",
            value = "MP4",
            subtitle = "Video file",
            options = null,
            selected = "MP4",
            enabled = false,
            testTag = "export-format-setting",
            onSelect = {}
        )
    }
}

@Composable
private fun ExportSettingPickerRow(
    badge: String,
    value: String,
    subtitle: String,
    options: List<Pair<String, String>>?,
    selected: String,
    enabled: Boolean,
    testTag: String,
    onSelect: (String) -> Unit,
    disabledOptionDetails: Map<String, String> = emptyMap()
) {
    var expanded by remember(testTag) { mutableStateOf(false) }
    Box {
        Row(
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(13.dp))
                .background(Color(0xFF1B1E29))
                .border(1.dp, Color(0xFF292E3B), RoundedCornerShape(13.dp))
                .then(if (options != null) Modifier.clickable(enabled = enabled) { expanded = true } else Modifier)
                .testTag(testTag)
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(Modifier.size(38.dp).clip(RoundedCornerShape(9.dp)).background(Color(0xFF242A38)), contentAlignment = Alignment.Center) {
                Text(badge, color = Color(0xFFE1E5F2), fontSize = if (badge.length > 3) 8.sp else 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(value, color = ApexPalette.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                Text(subtitle, color = ApexPalette.TextSecondary, fontSize = 10.sp, maxLines = 1)
            }
            if (options != null) Text("›", color = ApexPalette.TextSecondary, fontSize = 24.sp, lineHeight = 24.sp)
        }
        if (options != null) {
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                options.forEach { (label, detail) ->
                    val disabledReason = disabledOptionDetails[label]
                    DropdownMenuItem(
                        enabled = disabledReason == null,
                        text = {
                            Column {
                                Text(label, fontWeight = FontWeight.SemiBold)
                                Text(disabledReason ?: detail, color = ApexPalette.TextSecondary, fontSize = 10.sp)
                            }
                        },
                        trailingIcon = if (label.equals(selected, ignoreCase = true)) {
                            { Text("✓", color = ApexPalette.NeonPurple, fontWeight = FontWeight.Bold) }
                        } else null,
                        onClick = { if (disabledReason == null) { expanded = false; onSelect(label) } }
                    )
                }
            }
        }
    }
}


@Composable
private fun ExportProgressRing(progress: Float, isActive: Boolean, modifier: Modifier = Modifier) {
    val theme = ApexThemeTokens.current
    val fraction = progress.coerceIn(0f, 1f)
    val percentage = if (isActive && fraction > 0f) (fraction * 100f).toInt().coerceIn(1, 100) else null
    Box(modifier.testTag("export-progress-ring"), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = 4.dp.toPx()
            val arcSize = Size(size.width - stroke, size.height - stroke)
            drawArc(
                color = theme.bgElevated,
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
                        listOf(theme.secondary, Color(0xFF427BFF), theme.primary)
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
            color = if (percentage == null) ApexPalette.TextTertiary else ApexPalette.NeonCyan,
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
