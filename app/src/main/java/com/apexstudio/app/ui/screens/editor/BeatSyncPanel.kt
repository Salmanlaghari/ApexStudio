package com.apexstudio.app.ui.screens.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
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
 *
 * Rendered as a compact bottom sheet below the preview and above the timeline
 * / dock (see [EditorCompactBottomSheet]) so it never covers the preview or
 * the timeline, text is readable at default sizes, and the list scrolls.
 * The Clear action is a normal-size purple button, not a huge cyan bar.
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

    EditorCompactBottomSheet(
        onDismiss = onClose,
        modifier = modifier
    ) {
        EditorCompactSheetHeader(
            title = "Beat Sync",
            subtitle = "Analyse beats, snap edits, auto-cut at beats",
            onClose = onClose
        )

        // ---- Track pick ----
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Audio track",
                style = MaterialTheme.typography.bodyMedium,
                color = ApexPalette.TextPrimary
            )
            Text(
                text = track?.name?.take(34) ?: "No audio track in project.",
                style = MaterialTheme.typography.bodyMedium,
                color = if (track != null) ApexPalette.TextPrimary else ApexPalette.TextSecondary,
                modifier = Modifier.weight(1f)
            )
        }

        // ---- Analyse / Clear: normal-size premium buttons, not a cyan bar ----
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            EditorCompactActionButton(
                label = if (analysing) "Analysing…" else "Analyse beats",
                onClick = { track?.id?.let { vm.toggleBeatsForTrack(it) } },
                enabled = track != null && !analysing,
                modifier = Modifier.weight(1f)
            )
            EditorCompactGhostButton(
                label = "Clear",
                onClick = { vm.closeBeatSyncPanel() },
                modifier = Modifier.weight(1f),
                testTag = "beat_sync_clear"
            )
        }

        if (analysing) {
            androidx.compose.material3.LinearProgressIndicator(
                progress = { 0.5f },
                modifier = Modifier.fillMaxWidth()
            )
            Text(
                text = "Detecting beat drops from the audio (on-device, no upload).",
                style = MaterialTheme.typography.bodySmall,
                color = ApexPalette.TextSecondary
            )
        }

        // ---- Results ----
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Beats found",
                style = MaterialTheme.typography.bodyMedium,
                color = ApexPalette.TextPrimary
            )
            Text(
                text = "${beats.size}",
                style = MaterialTheme.typography.titleMedium,
                color = ApexPalette.TextPrimary,
                modifier = Modifier.weight(1f)
            )
        }
        if (beats.isNotEmpty()) {
            val firstMs = beats.first()
            Text(
                text = "First beat at ${firstMs / 1000}.${firstMs % 1000 / 100}s • BPM ${state.bpm}",
                style = MaterialTheme.typography.bodySmall,
                color = ApexPalette.TextSecondary
            )
            LazyColumn(modifier = Modifier.fillMaxWidth()) {
                items(items = beats.take(200), key = { it }) { b ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        androidx.compose.foundation.layout.Box(
                            modifier = Modifier
                                .size(6.dp, 6.dp)
                                .background(ApexPalette.NeonPurple)
                        )
                        androidx.compose.foundation.layout.Spacer(Modifier.width(6.dp))
                        Text(
                            text = "${b / 1000}.${b % 1000 / 100}s",
                            style = MaterialTheme.typography.bodySmall,
                            color = ApexPalette.TextPrimary,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // ---- Snap ----
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Snap clips/playhead to beats",
                style = MaterialTheme.typography.bodyMedium,
                color = ApexPalette.TextPrimary
            )
            Switch(
                checked = snappedOn,
                onCheckedChange = { vm.toggleSnapToBeat() },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = ApexPalette.NeonPurple,
                    checkedTrackColor = ApexPalette.NeonPurple.copy(alpha = 0.5f)
                )
            )
        }

        // ---- Sensitivity ----
        val threshold = state.beatSnapThresholdMs
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Sensitivity",
                style = MaterialTheme.typography.bodyMedium,
                color = ApexPalette.TextPrimary,
                modifier = Modifier.weight(1f)
            )
            Slider(
                value = threshold.coerceIn(60L, 1000L).toFloat(),
                onValueChange = { vm.setBeatSnapThresholdMs(it.toLong()) },
                valueRange = 60f..1000f,
                colors = androidx.compose.material3.SliderDefaults.colors(
                    activeTrackColor = ApexPalette.NeonPurple,
                    inactiveTrackColor = ApexPalette.BgElevated,
                    thumbColor = ApexPalette.NeonPurple
                ),
                modifier = Modifier.weight(1f)
            )
            Text(
                text = "${threshold.toInt()} ms",
                style = MaterialTheme.typography.bodySmall,
                color = ApexPalette.TextSecondary
            )
        }
        Text(
            text = "Higher = snaps from farther away. Lower = only near-exact beat landings.",
            style = MaterialTheme.typography.labelSmall,
            color = ApexPalette.TextSecondary
        )

        // ---- Auto cut ----
        val selectedClip = project?.clips?.firstOrNull { it.id == state.selectedClipId }
        val cuttable = selectedClip != null &&
            (selectedClip.type == ClipType.VIDEO || selectedClip.type == ClipType.IMAGE || selectedClip.type == ClipType.OVERLAY) &&
            beats.isNotEmpty()
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            EditorCompactActionButton(
                label = if (analysing) "Busy…" else "Auto-cut clip at beats",
                onClick = { state.selectedClipId?.let { vm.splitClipAtBeats(it, 600L) } },
                enabled = cuttable && !analysing,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = "Min segment 600 ms",
                style = MaterialTheme.typography.labelSmall,
                color = ApexPalette.TextSecondary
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

        // Close sits at the bottom as a normal-size button so it is never cut.
        EditorCompactGhostButton(
            label = "Close",
            onClick = onClose,
            modifier = Modifier.fillMaxWidth(),
            testTag = "beat_sync_close"
        )
    }
}

/** Beat Sync bottom-sheet overlay. */
@Composable
fun BeatSyncPanelOverlay(state: EditorState, vm: EditorViewModel) {
    if (!state.beatSyncPanelOpen) return
    BeatSyncPanel(
        state = state,
        vm = vm,
        onClose = { vm.closeBeatSyncPanel() }
    )
}