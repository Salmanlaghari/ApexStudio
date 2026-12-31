package com.apexstudio.app.ui.screens.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.apexstudio.app.presentation.state.EditorState
import com.apexstudio.app.presentation.viewmodel.EditorViewModel
import com.apexstudio.app.presentation.viewmodel.MotionTrackingStatus
import com.apexstudio.app.presentation.viewmodel.beginMotionTrackingPick
import com.apexstudio.app.presentation.viewmodel.cancelMotionTracking
import com.apexstudio.app.presentation.viewmodel.closeObjectTrackingPanel
import com.apexstudio.app.presentation.viewmodel.dismissMotionTrackingMessage
import com.apexstudio.app.ui.theme.EditorPalette as ApexPalette

/**
 * Object Tracking panel: pick a sticker, tap the object in the preview, then
 * track it across frames. Keyframes are written onto the sticker so preview ==
 * export, and the result persists with the project (undoable). Analysis is
 * on-device; nothing uploads.
 *
 * Compact bottom sheet below the preview, above the timeline/dock, scrollable
 * content, readable default text sizes, premium purple actions.
 */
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

    EditorCompactBottomSheet(
        onDismiss = onClose,
        modifier = modifier
    ) {
        EditorCompactSheetHeader(
            title = "Object Tracking",
            subtitle = "Pick a sticker, tap it in the preview, follow it across frames",
            onClose = onClose
        )

        // ---- Pick a sticker to track ----
        Text(
            text = "Select a sticker",
            style = MaterialTheme.typography.bodyMedium,
            color = ApexPalette.TextPrimary
        )
        if (stickers.isEmpty()) {
            Text(
                text = "No stickers in the project. Add a sticker first, then track it.",
                style = MaterialTheme.typography.bodySmall,
                color = ApexPalette.TextSecondary
            )
        } else {
            LazyColumn(modifier = Modifier.fillMaxWidth()) {
                items(items = stickers.distinctBy { it.id }, key = { it.id }) { sticker ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .clickable { vm.beginMotionTrackingPick(sticker.id) },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier.size(12.dp, 12.dp).background(ApexPalette.NeonPurple)
                        )
                        androidx.compose.foundation.layout.Spacer(Modifier.width(8.dp))
                        Column {
                            Text(
                                text = sticker.name.takeIf { it.isNotEmpty() } ?: "Sticker",
                                style = MaterialTheme.typography.bodyMedium,
                                color = ApexPalette.TextPrimary
                            )
                            Text(
                                text = "Tap to track this sticker",
                                style = MaterialTheme.typography.labelSmall,
                                color = ApexPalette.TextSecondary
                            )
                        }
                    }
                }
            }
        }

        // ---- Status ----
        when (val status = tracking.status) {
            MotionTrackingStatus.IDLE -> Unit
            MotionTrackingStatus.PICKING -> {
                Text(
                    text = "Tap the object in the preview to begin tracking.",
                    style = MaterialTheme.typography.bodySmall,
                    color = ApexPalette.TextSecondary
                )
                EditorCompactActionButton(
                    label = "Cancel pick",
                    onClick = { vm.closeObjectTrackingPanel() },
                    modifier = Modifier.fillMaxWidth()
                )
            }
            MotionTrackingStatus.RUNNING -> {
                LinearProgressIndicator(
                    progress = { tracking.progress.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = "${tracking.message}  (${(tracking.progress * 100).toInt()}%)",
                    style = MaterialTheme.typography.bodySmall,
                    color = ApexPalette.TextSecondary
                )
                EditorCompactGhostButton(
                    label = "Cancel tracking",
                    onClick = { vm.cancelMotionTracking() },
                    modifier = Modifier.fillMaxWidth()
                )
            }
            MotionTrackingStatus.DONE,
            MotionTrackingStatus.OBJECT_LOST,
            MotionTrackingStatus.FAILED -> {
                Text(
                    text = tracking.message.ifBlank { when (status) {
                        MotionTrackingStatus.DONE -> "Tracking complete."
                        MotionTrackingStatus.OBJECT_LOST -> "Object lost."
                        else -> "Tracking failed."
                    } },
                    style = MaterialTheme.typography.bodySmall,
                    color = ApexPalette.TextSecondary
                )
                EditorCompactActionButton(
                    label = "Dismiss",
                    onClick = { vm.dismissMotionTrackingMessage() },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        if (tracking.message.isNotBlank() && tracking.status != MotionTrackingStatus.IDLE) {
            Text(
                text = tracking.message,
                style = MaterialTheme.typography.labelSmall,
                color = ApexPalette.TextSecondary
            )
        }

        EditorCompactGhostButton(
            label = "Close",
            onClick = onClose,
            modifier = Modifier.fillMaxWidth(),
            testTag = "object_tracking_close"
        )
    }
}

/** Object Tracking bottom-sheet overlay. */
@Composable
fun ObjectTrackingPanelOverlay(state: EditorState, vm: EditorViewModel) {
    if (!state.objectTrackingPanelOpen) return
    ObjectTrackingPanel(
        state = state,
        vm = vm,
        onClose = { vm.closeObjectTrackingPanel() }
    )
}