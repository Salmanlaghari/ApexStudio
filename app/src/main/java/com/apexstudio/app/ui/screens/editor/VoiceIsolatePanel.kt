package com.apexstudio.app.ui.screens.editor

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apexstudio.app.presentation.state.EditorState
import com.apexstudio.app.presentation.viewmodel.EditorViewModel
import com.apexstudio.app.ui.theme.ApexPalette

/**
 * Isolate Voice bottom sheet: removes background noise and music from the
 * selected clip's audio while keeping the voice clear.
 *
 * - Strength slider 0..100% (live preview while dragging).
 * - Before/After toggle switches the live preview between Original and Isolated.
 * - Apply writes only the captured target clip (one undo step).
 * - Preview and export run the same DenoiseAudioProcessor, so preview == export.
 */
@Composable
fun VoiceIsolateSheet(
    clipName: String,
    strength: Float,
    hasApplied: Boolean,
    compareOriginal: Boolean,
    onStrengthChange: (Float) -> Unit,
    onCompareChange: (Boolean) -> Unit,
    onApply: () -> Unit,
    onRemove: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
            .background(ApexPalette.BgElevated)
            .padding(horizontal = 20.dp, vertical = 16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Isolate Voice — $clipName",
                color = ApexPalette.TextPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = "${(strength * 100).toInt()}%",
                color = ApexPalette.Accent,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = "Removes background noise and music. Keeps the voice clear. Applies to this clip only.",
            color = ApexPalette.TextMuted,
            fontSize = 12.sp
        )
        Spacer(Modifier.height(10.dp))
        Slider(
            value = strength.coerceIn(0f, 1f),
            onValueChange = onStrengthChange,
            valueRange = 0f..1f,
            modifier = Modifier.fillMaxWidth(),
            colors = SliderDefaults.colors(
                thumbColor = ApexPalette.NeonCyan,
                activeTrackColor = ApexPalette.NeonCyan,
                inactiveTrackColor = ApexPalette.BgElevated
            )
        )
        Text(
            text = "Strength: 0% is off. Higher values remove more music but can thin quiet speech.",
            color = ApexPalette.TextMuted,
            fontSize = 11.sp
        )
        Spacer(Modifier.height(12.dp))
        // Before / After preview toggle.
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            for ((original, label) in listOf(true to "Before (Original)", false to "After (Isolated)")) {
                val selected = compareOriginal == original
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(
                            if (selected) ApexPalette.NeonCyan.copy(alpha = 0.2f)
                            else ApexPalette.BgElevated
                        )
                        .clickable { onCompareChange(original) }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        color = if (selected) ApexPalette.Accent else ApexPalette.TextMuted,
                        fontSize = 13.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                    )
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (hasApplied) {
                Text(
                    text = "Remove",
                    color = ApexPalette.NeonPink,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onRemove)
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
            Spacer(Modifier.weight(1f))
            Text(
                text = "Cancel",
                color = ApexPalette.TextMuted,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onClose)
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = "Apply",
                color = ApexPalette.Accent,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(ApexPalette.NeonCyan.copy(alpha = 0.18f))
                    .clickable(onClick = onApply)
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            )
        }
    }
}

@Composable
fun VoiceIsolateSheetOverlay(
    state: EditorState,
    vm: EditorViewModel
) {
    if (!state.voiceIsolatePanelOpen) return
    val target = state.project?.clips?.firstOrNull { it.id == state.voiceIsolateTargetClipId }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.4f))
            .clickable { vm.closeVoiceIsolatePanel() },
        contentAlignment = Alignment.BottomCenter
    ) {
        Box(modifier = Modifier.fillMaxWidth().clickable(enabled = false) {}) {
            if (target != null) {
                VoiceIsolateSheet(
                    clipName = target.name,
                    strength = state.voiceIsolateDraftStrength,
                    hasApplied = target.voiceIsolateStrength > 0f,
                    compareOriginal = state.voiceIsolateCompareOriginal,
                    onStrengthChange = { vm.setVoiceIsolateDraftStrength(it) },
                    onCompareChange = { vm.setVoiceIsolateCompareOriginal(it) },
                    onApply = { vm.applyVoiceIsolate() },
                    onRemove = { vm.removeVoiceIsolate() },
                    onClose = { vm.closeVoiceIsolatePanel() }
                )
            } else {
                androidx.compose.runtime.LaunchedEffect(Unit) { vm.closeVoiceIsolatePanel() }
            }
        }
    }
}
