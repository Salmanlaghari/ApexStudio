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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.apexstudio.app.domain.model.StickerOverlay
import com.apexstudio.app.presentation.state.EditorState
import com.apexstudio.app.presentation.viewmodel.EditorViewModel
import com.apexstudio.app.presentation.viewmodel.MotionTrackingStatus
import com.apexstudio.app.presentation.viewmodel.beginMotionTrackingPick
import com.apexstudio.app.presentation.viewmodel.cancelMotionTracking
import com.apexstudio.app.presentation.viewmodel.closeObjectTrackingPanel
import com.apexstudio.app.presentation.viewmodel.dismissMotionTrackingMessage
import com.apexstudio.app.ui.theme.EditorPalette as ApexPalette

/** Object Tracking panel: pick a sticker, tap the object in the preview, then track it
 * across frames. Keyframes are written onto the sticker so preview == export, and the
 * result persists with the project (undoable). Analysis is on-device; nothing uploads. */
@Composable
fun ObjectTrackingPanel(
    state: EditorState,
    vm: EditorViewModel,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val project = state.project
    val stickers = (project?.stickers.orEmpty()) +
        (project?.clips.orEmpty().flatMap { it.stickers }.orEmpty())
    val tracking by vm.motionTracking.collectAsStateWithLifecycle()
    val analysing = tracking.isRunning || tracking.isPicking

    Column(
        modifier = modifier.fillMaxWidth().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text = "Object Tracking", style = MaterialTheme.typography.titleMedium, color = ApexPalette.TextPrimary)
            TextButton(onClick = onClose) { Text(text = "Close", color = ApexPalette.TextSecondary) }
        }

        // ---- Pick a sticker to track ----
        Text(text = "Select a sticker", style = MaterialTheme.typography.bodyMedium, color = ApexPalette.TextPrimary)
        if (stickers.isEmpty()) {
            Text(text = "No stickers in the project. Add a sticker first, then track it.",
                style = MaterialTheme.typography.bodySmall, color = ApexPalette.TextSecondary)
        } else {
            LazyColumn(modifier = Modifier.fillMaxWidth().height((stickers.size * 44).coerceAtMost(200).dp)) {
                items(items = stickers.distinctBy { it.id }, key = { it.id }) { sticker ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .clickable { vm.beginMotionTrackingPick(sticker.id) },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier.size(12.dp).background(Color(0xFF7F52FF))
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(text = sticker.name.takeIf { it.isNotEmpty() } ?: "Sticker",
                                style = MaterialTheme.typography.bodyMedium, color = ApexPalette.TextPrimary)
                            Text(text = "Tap to track this sticker",
                                style = MaterialTheme.typography.labelSmall, color = ApexPalette.TextSecondary)
                        }
                    }
                }
            }
        }

        // ---- Status ----
        when (val status = tracking.status) {
            MotionTrackingStatus.IDLE -> Unit
            MotionTrackingStatus.PICKING -> {
                Text(text = "Tap the object in the preview to begin tracking.",
                    style = MaterialTheme.typography.bodySmall, color = ApexPalette.TextSecondary)
                Button(onClick = { vm.closeObjectTrackingPanel() },
                    modifier = Modifier.fillMaxWidth()) { Text(text = "Cancel pick") }
            }
            MotionTrackingStatus.RUNNING -> {
                androidx.compose.material3.LinearProgressIndicator(
                    progress = { tracking.progress.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth()
                )
                Text(text = "${tracking.message}  (${(tracking.progress * 100).toInt()}%)",
                    style = MaterialTheme.typography.bodySmall, color = ApexPalette.TextSecondary)
                Button(onClick = { vm.cancelMotionTracking() },
                    modifier = Modifier.fillMaxWidth()) { Text(text = "Cancel tracking") }
            }
            MotionTrackingStatus.DONE, MotionTrackingStatus.OBJECT_LOST, MotionTrackingStatus.FAILED -> {
                Text(text = tracking.message.ifBlank { when (status) {
                    MotionTrackingStatus.DONE -> "Tracking complete."
                    MotionTrackingStatus.OBJECT_LOST -> "Object lost."
                    else -> "Tracking failed."
                } },
                    style = MaterialTheme.typography.bodySmall, color = ApexPalette.TextSecondary)
                Button(onClick = { vm.dismissMotionTrackingMessage() },
                    modifier = Modifier.fillMaxWidth()) { Text(text = "Dismiss") }
            }
        }

        if (tracking.message.isNotBlank() && tracking.status != MotionTrackingStatus.IDLE) {
            Text(text = tracking.message, style = MaterialTheme.typography.labelSmall, color = ApexPalette.TextSecondary)
        }

        TextButton(onClick = onClose, modifier = Modifier.fillMaxWidth()) { Text(text = "Close") }
    }
}

/** Object Tracking bottom-sheet overlay. */
@Composable
fun ObjectTrackingPanelOverlay(state: EditorState, vm: EditorViewModel) {
    if (!state.objectTrackingPanelOpen) return
    Box(
        modifier = Modifier.fillMaxSize().background(Color.Transparent).clickable { vm.closeObjectTrackingPanel() },
        contentAlignment = Alignment.BottomCenter
    ) {
        Box(modifier = Modifier.fillMaxWidth().clickable(enabled = false) {}) {
            ObjectTrackingPanel(state = state, vm = vm, onClose = { vm.closeObjectTrackingPanel() })
        }
    }
}
