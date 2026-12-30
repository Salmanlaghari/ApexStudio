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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.presentation.state.EditorState
import com.apexstudio.app.presentation.viewmodel.EditorViewModel
import com.apexstudio.app.presentation.viewmodel.closeBeatSyncPanel
import com.apexstudio.app.presentation.viewmodel.setBeatSnapThresholdMs
import com.apexstudio.app.presentation.viewmodel.splitClipAtBeats
import com.apexstudio.app.presentation.viewmodel.toggleBeatsForTrack
import com.apexstudio.app.presentation.viewmodel.toggleSnapToBeat
import com.apexstudio.app.ui.theme.EditorPalette as ApexPalette

/**
 * Beat Sync panel: analyse the selected audio track for beat drops, show the
 * markers, toggle snap-to-beat, set sensitivity, and auto-cut the selected
 * clip at beats. Analysis is on-device (PCM onset detection); nothing is
 * uploaded and no API key is used.
 */
@Composable
fun BeatSyncPanel(
    state: EditorState,
    vm: EditorViewModel,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val project = state.project
    val audioTracks = project?.audioTracks.orEmpty()
    val selectedTrackId = state.beatSourceTrackId
        ?: state.selectedAudioTrackId
        ?: audioTracks.firstOrNull()?.id
    val track = audioTracks.firstOrNull { it.id == selectedTrackId }
    val beats = state.beatMarkersMs
    val analysing = state.beatsAnalyzing
    val snappedOn = state.snapToBeat

    Column(
        modifier = modifier.fillMaxWidth().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text = "Beat Sync", style = MaterialTheme.typography.titleMedium, color = ApexPalette.TextPrimary)
            TextButton(onClick = onClose) { Text(text = "Close", color = ApexPalette.TextSecondary) }
        }

        // ---- Track pick ----
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text = "Audio track", style = MaterialTheme.typography.bodyMedium, color = ApexPalette.TextPrimary, modifier = Modifier.width(84.dp))
            if (track == null) {
                Text(text = "No audio track in project.", style = MaterialTheme.typography.bodySmall, color = ApexPalette.TextSecondary)
            } else {
                Text(
                    text = track.name.take(34),
                    style = MaterialTheme.typography.bodyMedium,
                    color = ApexPalette.TextPrimary,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // ---- Analyse ----
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = { track?.id?.let { vm.toggleBeatsForTrack(it) } },
                enabled = track != null && !analysing,
                modifier = Modifier.fillMaxWidth().weight(1f)
            ) {
                Text(if (analysing) "Analysing…" else "Analyse beats")
            }
            Button(
                onClick = { vm.closeBeatSyncPanel() },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Clear") }
        }

        if (analysing) {
            LinearProgress(analysing)
            Text(text = "Detecting beat drops from the audio (on-device, no upload).",
                style = MaterialTheme.typography.bodySmall, color = ApexPalette.TextSecondary)
        }

        // ---- Results ----
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text = "Beats found", style = MaterialTheme.typography.bodyMedium, color = ApexPalette.TextPrimary, modifier = Modifier.width(84.dp))
            Text(text = "${beats.size}", style = MaterialTheme.typography.titleMedium, color = ApexPalette.TextPrimary, modifier = Modifier.weight(1f))
        }
        if (beats.isNotEmpty()) {
            val firstMs = beats.first()
            Text(
                text = "First beat at ${firstMs / 1000}.${firstMs % 1000 / 100}s • BPM ${state.bpm}",
                style = MaterialTheme.typography.bodySmall,
                color = ApexPalette.TextSecondary
            )
            LazyBeatList(beats = beats.take(40), more = beats.size - 40)
        }

        // ---- Snap ----
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text = "Snap clips/playhead to beats", style = MaterialTheme.typography.bodyMedium, color = ApexPalette.TextPrimary)
            Switch(
                checked = snappedOn,
                onCheckedChange = { vm.toggleSnapToBeat() },
                colors = androidx.compose.material3.SwitchDefaults.colors(
                    checkedThumbColor = Color(0xFF7F52FF),
                    checkedTrackColor = Color(0xFF7F52FF).copy(alpha = 0.5f)
                )
            )
        }

        // ---- Sensitivity ----
        val threshold = state.beatSnapThresholdMs
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text = "Sensitivity", style = MaterialTheme.typography.bodyMedium, color = ApexPalette.TextPrimary, modifier = Modifier.width(84.dp))
            Slider(
                value = threshold.coerceIn(60L, 1000L).toFloat(),
                onValueChange = { vm.setBeatSnapThresholdMs(it.toLong()) },
                valueRange = 60f..1000f,
                colors = androidx.compose.material3.SliderDefaults.colors(
                    activeTrackColor = Color(0xFF7F52FF),
                    inactiveTrackColor = Color(0xFF3D5260),
                    thumbColor = Color(0xFF7F52FF)
                ),
                modifier = Modifier.weight(1f)
            )
            Text(text = "${threshold.toInt()} ms", style = MaterialTheme.typography.bodySmall, color = ApexPalette.TextSecondary, modifier = Modifier.width(40.dp))
        }
        Text(text = "Higher = snaps from farther away. Lower = only near-exact beat landings.",
            style = MaterialTheme.typography.labelSmall, color = ApexPalette.TextSecondary)

        // ---- Auto cut ----
        val selectedClip = project?.clips?.firstOrNull { it.id == state.selectedClipId }
        val cuttable = selectedClip != null &&
            (selectedClip.type == ClipType.VIDEO || selectedClip.type == ClipType.IMAGE || selectedClip.type == ClipType.OVERLAY) &&
            beats.isNotEmpty()
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = { state.selectedClipId?.let { vm.splitClipAtBeats(it, 600L) } },
                enabled = cuttable && !analysing,
                modifier = Modifier.fillMaxWidth().weight(1f)
            ) {
                Text(if (analysing) "Busy…" else "Auto-cut clip at beats")
            }
            OutlinedTextField(
                value = TextFieldValue("600"),
                onValueChange = {},
                readOnly = true,
                label = { Text("Min segment ms") },
                modifier = Modifier.width(110.dp)
            )
        }
        if (!cuttable) {
            Text(
                text = if (beats.isEmpty()) "Analyse a track first."
                    else "Select a video/image/overlay clip to auto-cut.",
                style = MaterialTheme.typography.labelSmall,
                color = ApexPalette.TextSecondary
            )
        }

        TextButton(onClick = onClose, modifier = Modifier.fillMaxWidth()) { Text(text = "Close") }
    }
}

@Composable
private fun LinearProgress(analysing: Boolean) {
    androidx.compose.material3.LinearProgressIndicator(
        progress = { if (analysing) 0.5f else 0f },
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun LazyBeatList(beats: List<Long>, more: Int) {
    LazyColumn(modifier = Modifier.fillMaxWidth().height(110.dp)) {
        items(items = beats, key = { it }) { b ->
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.size(6.dp).width(6.dp).background(Color(0xFF7F52FF)))
                Spacer(modifier = Modifier.width(6.dp))
                Text(text = "${b / 1000}.${b % 1000 / 100}s", style = MaterialTheme.typography.bodySmall, color = ApexPalette.TextPrimary, modifier = Modifier.weight(1f))
            }
        }
    }
    if (more > 0) {
        Text(text = "+ $more more beats", style = MaterialTheme.typography.labelSmall, color = ApexPalette.TextSecondary)
    }
}

/** Beat Sync bottom-sheet overlay. */
@Composable
fun BeatSyncPanelOverlay(state: EditorState, vm: EditorViewModel) {
    if (!state.beatSyncPanelOpen) return
    Box(
        modifier = Modifier.fillMaxSize().background(Color.Transparent).clickable { vm.closeBeatSyncPanel() },
        contentAlignment = Alignment.BottomCenter
    ) {
        Box(modifier = Modifier.fillMaxWidth().clickable(enabled = false) {}) {
            BeatSyncPanel(state = state, vm = vm, onClose = { vm.closeBeatSyncPanel() })
        }
    }
}
