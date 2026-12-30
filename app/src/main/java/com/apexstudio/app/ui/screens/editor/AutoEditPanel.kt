package com.apexstudio.app.ui.screens.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apexstudio.app.data.audio.AutoEditSensitivity
import com.apexstudio.app.domain.model.ReelsSafeZone
import com.apexstudio.app.domain.model.ReelsSafeZonePlatform
import com.apexstudio.app.domain.model.SafeZoneKind
import com.apexstudio.app.presentation.state.AutoEditCutStatus
import com.apexstudio.app.presentation.state.EditorState
import com.apexstudio.app.presentation.viewmodel.EditorViewModel
import com.apexstudio.app.presentation.viewmodel.analyzeAutoEdit
import com.apexstudio.app.presentation.viewmodel.autoEditMoveOverlaysClearOfSafeZones
import com.apexstudio.app.presentation.viewmodel.autoEditSetBeatZoomAmount
import com.apexstudio.app.presentation.viewmodel.autoEditSetBeatZoomPunch
import com.apexstudio.app.presentation.viewmodel.autoEditSetCaptions
import com.apexstudio.app.presentation.viewmodel.autoEditSetCutStatus
import com.apexstudio.app.presentation.viewmodel.autoEditSetMinPauseMs
import com.apexstudio.app.presentation.viewmodel.autoEditSetRemoveSilences
import com.apexstudio.app.presentation.viewmodel.autoEditSetSensitivity
import com.apexstudio.app.presentation.viewmodel.autoEditSetThresholdDb
import com.apexstudio.app.presentation.viewmodel.autoEditSetSafeZonePlatform
import com.apexstudio.app.presentation.viewmodel.autoEditToggleSafeZoneGuide
import com.apexstudio.app.presentation.viewmodel.autoEditUndoAllCuts
import com.apexstudio.app.presentation.viewmodel.closeAutoEditPanel
import com.apexstudio.app.ui.theme.EditorPalette as ApexPalette

private fun formatCutTime(ms: Long): String {
    val totalSeconds = (ms.coerceAtLeast(0L) / 1_000L)
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    val tenths = (ms.coerceAtLeast(0L) % 1_000L) / 100L
    return "%d:%02d.%d".format(minutes, seconds, tenths)
}

/** Platform safe-zone guide drawn over the preview (guide only, never exported). */
@Composable
fun ReelsSafeZoneGuideCanvas(platform: ReelsSafeZonePlatform, modifier: Modifier = Modifier) {
    val regions = ReelsSafeZone.regions(platform)
    Canvas(modifier = modifier) {
        regions.forEach { region ->
            val b = region.bounds
            val color = when (region.kind) {
                SafeZoneKind.TOP_BAR -> Color(0xFFFF5252)
                SafeZoneKind.RIGHT_ACTIONS -> Color(0xFFFFC107)
                SafeZoneKind.BOTTOM_CAPTION -> Color(0xFF448AFF)
            }
            val topLeft = Offset(b.left * size.width, b.top * size.height)
            val zoneSize = Size(b.width * size.width, b.height * size.height)
            drawRect(color = color.copy(alpha = 0.16f), topLeft = topLeft, size = zoneSize)
            drawRect(color = color.copy(alpha = 0.9f), topLeft = topLeft, size = zoneSize, style = Stroke(width = 2f))
        }
    }
}

/** AI Auto Edit bottom sheet: silence cuts, beat zoom punch, captions and 9:16 safe zones. */
@Composable
fun AutoEditPanel(
    state: EditorState,
    vm: EditorViewModel,
    modifier: Modifier = Modifier
) {
    val ui = state.autoEdit
    val captionUi by vm.captionUi.collectAsState()
    val project = state.project
    val verticalCanvas = project?.videoAspectRatio?.let { it in 0.1f..0.9f } == true
    val violations = if (verticalCanvas) {
        ReelsSafeZone.violations(project?.clips.orEmpty(), ui.safeZonePlatform)
    } else emptyList()

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
            .background(ApexPalette.BgSurface.copy(alpha = 0.98f))
            .border(1.dp, ApexPalette.NeonCyan.copy(alpha = 0.4f), RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("Auto Edit", color = ApexPalette.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Text(
                    ui.targetClipName?.let { "Reels/Shorts • $it" } ?: "Reels/Shorts • one-tap edit",
                    color = ApexPalette.TextTertiary, fontSize = 10.sp
                )
            }
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(ApexPalette.BgElevated)
                    .clickable { vm.closeAutoEditPanel() },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.Close, contentDescription = "Close Auto Edit", tint = ApexPalette.TextSecondary, modifier = Modifier.size(15.dp))
            }
        }

        Spacer(Modifier.height(8.dp))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .height(360.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Analyse button
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(ApexPalette.NeonCyan.copy(alpha = if (ui.analyzing) 0.08f else 0.2f))
                    .clickable(enabled = !ui.analyzing) { vm.analyzeAutoEdit() }
                    .padding(vertical = 11.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    if (ui.analyzing) "Analysing audio…" else if (ui.hasAnalyzed) "Re-analyse audio" else "Analyse audio",
                    color = ApexPalette.NeonCyan, fontSize = 13.sp, fontWeight = FontWeight.Bold
                )
            }
            ui.message?.let { Text(it, color = ApexPalette.NeonAmber, fontSize = 11.sp) }
            ui.notice?.let { Text(it, color = ApexPalette.TextSecondary, fontSize = 11.sp) }

            // Sensitivity + manual controls
            Text("SENSITIVITY", color = ApexPalette.NeonCyan, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                AutoEditSensitivity.entries.forEach { preset ->
                    val selected = ui.sensitivity == preset
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected) ApexPalette.NeonCyan.copy(alpha = 0.2f) else ApexPalette.BgElevated)
                            .border(1.dp, if (selected) ApexPalette.NeonCyan else Color.Transparent, RoundedCornerShape(10.dp))
                            .clickable { vm.autoEditSetSensitivity(preset) }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(preset.label, color = ApexPalette.TextPrimary, fontSize = 11.sp)
                    }
                }
            }
            val thresholdDb = ui.customThresholdDb ?: ui.sensitivity.thresholdDb
            Text("Silence threshold: ${thresholdDb.toInt()} dB", color = ApexPalette.TextSecondary, fontSize = 10.sp)
            Slider(
                value = thresholdDb,
                onValueChange = { vm.autoEditSetThresholdDb(it) },
                valueRange = -70f..-25f
            )
            val minPause = ui.customMinPauseMs ?: ui.sensitivity.minPauseMs
            Text("Minimum pause: ${minPause} ms", color = ApexPalette.TextSecondary, fontSize = 10.sp)
            Slider(
                value = minPause.toFloat(),
                onValueChange = { vm.autoEditSetMinPauseMs(it.toLong()) },
                valueRange = 150f..1_500f
            )

            // Cut suggestions + marker strip
            if (ui.clipDurationMs > 0L && ui.suggestions.isNotEmpty()) {
                Text("SUGGESTED CUTS", color = ApexPalette.NeonCyan, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(26.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(ApexPalette.BgElevated)
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        ui.suggestions.forEach { cut ->
                            val color = when (cut.status) {
                                AutoEditCutStatus.APPLIED -> Color(0xFF4CAF50)
                                AutoEditCutStatus.REJECTED -> Color(0xFF616161)
                                AutoEditCutStatus.PENDING -> Color(0xFFFF5252)
                            }
                            val left = (cut.startMs.toFloat() / ui.clipDurationMs).coerceIn(0f, 1f) * size.width
                            val right = (cut.endMs.toFloat() / ui.clipDurationMs).coerceIn(0f, 1f) * size.width
                            drawRect(color = color.copy(alpha = 0.65f), topLeft = Offset(left, 0f), size = Size((right - left).coerceAtLeast(1f), size.height))
                        }
                    }
                }
                ui.suggestions.forEach { cut ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            "${formatCutTime(cut.startMs)} → ${formatCutTime(cut.endMs)} (${cut.durationMs / 1000.0}s) • ${cut.status.name.lowercase()}",
                            color = ApexPalette.TextPrimary, fontSize = 10.sp, modifier = Modifier.weight(1f)
                        )
                        when (cut.status) {
                            AutoEditCutStatus.PENDING -> {
                                SmallAction("Apply", ApexPalette.NeonCyan) { vm.autoEditSetCutStatus(cut.id, AutoEditCutStatus.APPLIED) }
                                SmallAction("Reject", ApexPalette.TextSecondary) { vm.autoEditSetCutStatus(cut.id, AutoEditCutStatus.REJECTED) }
                            }
                            AutoEditCutStatus.APPLIED -> {
                                SmallAction("Undo", ApexPalette.NeonAmber) { vm.autoEditSetCutStatus(cut.id, AutoEditCutStatus.PENDING) }
                            }
                            AutoEditCutStatus.REJECTED -> {
                                SmallAction("Restore", ApexPalette.NeonCyan) { vm.autoEditSetCutStatus(cut.id, AutoEditCutStatus.PENDING) }
                            }
                        }
                    }
                }
                if (ui.suggestions.any { it.status == AutoEditCutStatus.APPLIED }) {
                    SmallAction("Undo all cuts", ApexPalette.NeonAmber) { vm.autoEditUndoAllCuts() }
                }
            }

            // Option toggles
            Text("OPTIONS", color = ApexPalette.NeonCyan, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            ToggleRow("Remove silences", ui.removeSilences) { vm.autoEditSetRemoveSilences(it) }
            ToggleRow("Beat zoom punch", ui.beatZoomPunch) { vm.autoEditSetBeatZoomPunch(it) }
            if (ui.beatZoomPunch) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Subtle" to 1.06f, "Medium" to 1.12f, "Strong" to 1.2f).forEach { (label, value) ->
                        val selected = kotlin.math.abs(ui.beatZoomAmount - value) < 0.005f
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (selected) ApexPalette.NeonCyan.copy(alpha = 0.2f) else ApexPalette.BgElevated)
                                .clickable { vm.autoEditSetBeatZoomAmount(value) }
                                .padding(vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("$label ${"%.2f".format(value)}x", color = ApexPalette.TextPrimary, fontSize = 10.sp)
                        }
                    }
                }
            }
            ToggleRow("Captions (existing Auto Captions)", ui.captions) { vm.autoEditSetCaptions(it) }
            if (ui.captions && captionUi.message.isNotBlank()) {
                Text("Captions: ${captionUi.message}", color = ApexPalette.TextSecondary, fontSize = 10.sp)
            }

            // 9:16 safe zones
            Text("9:16 SAFE ZONES", color = ApexPalette.NeonCyan, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            if (!verticalCanvas) {
                Text(
                    "Canvas is not 9:16. Safe-zone check runs on a vertical (9:16) project.",
                    color = ApexPalette.TextSecondary, fontSize = 10.sp
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ReelsSafeZonePlatform.entries.forEach { platform ->
                    val selected = ui.safeZonePlatform == platform
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected) ApexPalette.NeonCyan.copy(alpha = 0.2f) else ApexPalette.BgElevated)
                            .border(1.dp, if (selected) ApexPalette.NeonCyan else Color.Transparent, RoundedCornerShape(10.dp))
                            .clickable { vm.autoEditSetSafeZonePlatform(platform) }
                            .padding(vertical = 7.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(platform.label, color = ApexPalette.TextPrimary, fontSize = 11.sp)
                    }
                }
            }
            ToggleRow("Show safe-zone guide", ui.showSafeZoneGuide) { vm.autoEditToggleSafeZoneGuide() }
            if (verticalCanvas) {
                if (violations.isEmpty()) {
                    Text("No text or caption sits under the ${ui.safeZonePlatform.label} UI zones.", color = ApexPalette.TextSecondary, fontSize = 10.sp)
                } else {
                    violations.forEach { violation ->
                        Text(
                            "\"${violation.overlayText.take(24)}\" under ${violation.kinds.joinToString { it.label }}",
                            color = ApexPalette.NeonAmber, fontSize = 10.sp
                        )
                    }
                    SmallAction("Move text clear of zones", ApexPalette.NeonCyan) {
                        vm.autoEditMoveOverlaysClearOfSafeZones()
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
        }
    }
}

@Composable
private fun SmallAction(label: String, color: Color, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .padding(start = 4.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(color.copy(alpha = 0.14f))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 5.dp)
    ) {
        Text(label, color = color, fontSize = 10.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = ApexPalette.TextPrimary, fontSize = 12.sp)
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
