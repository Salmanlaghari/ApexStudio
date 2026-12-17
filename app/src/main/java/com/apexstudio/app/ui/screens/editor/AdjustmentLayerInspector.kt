package com.apexstudio.app.ui.screens.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apexstudio.app.presentation.state.EditorState
import com.apexstudio.app.presentation.viewmodel.EditorViewModel
import com.apexstudio.app.presentation.viewmodel.deleteAdjustmentLayer
import com.apexstudio.app.presentation.viewmodel.duplicateAdjustmentLayer
import com.apexstudio.app.presentation.viewmodel.openAdjustmentsPanel
import com.apexstudio.app.presentation.viewmodel.reorderAdjustmentLayer
import com.apexstudio.app.presentation.viewmodel.closeAdjustmentInspector
import com.apexstudio.app.presentation.viewmodel.openColorGradingLutPanel
import com.apexstudio.app.presentation.viewmodel.setAdjustmentLayerRange
import com.apexstudio.app.presentation.viewmodel.toggleAdjustmentLayerHidden
import com.apexstudio.app.presentation.viewmodel.toggleAdjustmentLayerLocked
import com.apexstudio.app.presentation.viewmodel.updateAdjustmentLayer
import com.apexstudio.app.presentation.viewmodel.seekTo

/**
 * Bottom-sheet inspector for the selected adjustment layer: name, numeric
 * range, enabled/eye/lock, stacking order, duplicate/delete, and the entry
 * point into the (retargeted) grade panels. Shown whenever a layer is
 * selected on the lane; closing it (or selecting a clip) returns the grade
 * target to the project-wide grade.
 */
@Composable
fun AdjustmentLayerInspectorOverlay(state: EditorState, vm: EditorViewModel) {
    // Dash Magnifier segment inspector shares this always-composed host
    // (managed in-editor panel; editor structure untouched). It renders
    // only when a dash segment was tapped, and selection is mutually
    // exclusive with adjustment layers, so the sheets never stack.
    DashMagnifierInspectorOverlay(state, vm)
    // Selection and sheet visibility are separate: closing the sheet
    // keeps the layer selected (contextual bar stays); the bar's
    // Properties entry reopens this inspector.
    if (!state.adjustmentInspectorOpen) return
    val layerId = state.selectedAdjustmentLayerId ?: return
    val project = state.project ?: return
    val layer = project.adjustmentLayers.firstOrNull { it.id == layerId } ?: return
    val isHidden = layer.id in project.hiddenAdjustmentLayers
    val isLocked = layer.id in project.lockedAdjustmentLayers

    var nameText by remember(layer.id) { mutableStateOf(layer.name) }
    // Plain seconds (Prince 12 Dec: raw ms fields samajh nahi aate).
    var offsetText by remember(layer.id, layer.timelineOffsetMs) {
        mutableStateOf("%.1f".format(layer.timelineOffsetMs / 1000f))
    }
    var durationText by remember(layer.id, layer.durationMs) {
        mutableStateOf("%.1f".format(layer.durationMs / 1000f))
    }
    var appliedNote by remember(layer.id) { mutableStateOf<String?>(null) }

    // Non-modal sheet: only the sheet itself consumes touches, so the
    // timeline and preview stay usable while a layer is selected.
    Box(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentAlignment = Alignment.BottomCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(Color(0xFF161D2E))
                .clickable(enabled = false) {}
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Adjustment layer — applies ${formatMs(layer.timelineOffsetMs)} → ${formatMs(layer.endMs)}",
                    color = Color(0xFFD6C2FF),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                // Header close affordance, matching the X button other
                // inspector panels put in their title row. Previously the
                // only Close lived in the bottom action row, where it was
                // pushed off-screen by the preceding buttons, trapping the
                // user in this sheet.
                IconButton(
                    onClick = { vm.closeAdjustmentInspector() },
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        Icons.Default.Close,
                        contentDescription = "Close adjustment layer inspector",
                        tint = Color(0xFFD6C2FF),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            OutlinedTextField(
                value = nameText,
                onValueChange = { nameText = it },
                label = { Text("Name") },
                singleLine = true,
                enabled = !isLocked,
                modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = offsetText,
                    onValueChange = { offsetText = it.filter { c -> c.isDigit() || c == '.' } },
                    label = { Text("Start (seconds)") },
                    singleLine = true,
                    enabled = !isLocked,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = durationText,
                    onValueChange = { durationText = it.filter { c -> c.isDigit() || c == '.' } },
                    label = { Text("Duration (seconds)") },
                    singleLine = true,
                    enabled = !isLocked,
                    modifier = Modifier.weight(1f)
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Enabled", color = Color.White, fontSize = 12.sp)
                Switch(
                    checked = layer.enabled,
                    onCheckedChange = { enabled ->
                        vm.updateAdjustmentLayer(layer.id) { it.copy(enabled = enabled) }
                    }
                )
                TextButton(onClick = { vm.toggleAdjustmentLayerHidden(layer.id) }) {
                    Text(if (isHidden) "Show" else "Hide")
                }
                TextButton(onClick = { vm.toggleAdjustmentLayerLocked(layer.id) }) {
                    Text(if (isLocked) "Unlock" else "Lock")
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { vm.reorderAdjustmentLayer(layer.id, +1) },
                    enabled = !isLocked
                ) { Text("↑ Upar lao") }
                OutlinedButton(
                    onClick = { vm.reorderAdjustmentLayer(layer.id, -1) },
                    enabled = !isLocked
                ) { Text("↓ Neeche karo") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {
                    if (nameText.isNotBlank() && nameText != layer.name) {
                        vm.updateAdjustmentLayer(layer.id) { it.copy(name = nameText) }
                    }
                    val newOffset = offsetText.toFloatOrNull()
                        ?.let { (it * 1000).toLong() } ?: layer.timelineOffsetMs
                    val newDuration = durationText.toFloatOrNull()
                        ?.let { (it * 1000).toLong() } ?: layer.durationMs
                    if (newOffset != layer.timelineOffsetMs || newDuration != layer.durationMs) {
                        vm.setAdjustmentLayerRange(layer.id, newOffset, newDuration)
                    }
                    // Apply must visibly take effect (Prince 12 Dec:
                    // "Apply not working"): enable the layer, unhide
                    // it, and move the playhead inside its range so
                    // the grade shows on the preview right away.
                    if (!layer.enabled) {
                        vm.updateAdjustmentLayer(layer.id) { it.copy(enabled = true) }
                    }
                    if (isHidden) vm.toggleAdjustmentLayerHidden(layer.id)
                    vm.seekTo(newOffset.coerceAtLeast(0L))
                    appliedNote = "Lag gaya — layer ${formatMs(newOffset)} se " +
                        "${formatMs(newOffset + newDuration.coerceAtLeast(100L))} tak chalega. " +
                        "Rang badalne ke liye Edit grade dabao."
                }) { Text("Apply — lagao") }
                OutlinedButton(onClick = { vm.openAdjustmentsPanel() }) { Text("Customize — Edit grade") }
                OutlinedButton(onClick = { vm.openColorGradingLutPanel() }) { Text("LUT") }
                OutlinedButton(
                    onClick = { vm.duplicateAdjustmentLayer(layer.id) },
                    enabled = !isLocked
                ) { Text("Duplicate") }
            }
            // Second action row: Delete + Close used to share the row above,
            // whose combined width exceeds the sheet on phone screens, so
            // both were clipped off-screen and unreachable.
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { vm.deleteAdjustmentLayer(layer.id) },
                    enabled = !isLocked
                ) { Text("Delete") }
                TextButton(onClick = { vm.closeAdjustmentInspector() }) { Text("Close") }
            }
            appliedNote?.let { note ->
                Text(text = note, color = Color(0xFF7CF2C8), fontSize = 11.sp)
            }
            Text(
                text = "Adjust, Filters and Colour Studio now edit this layer until you select a clip. " +
                    "Colour layers are included when you export the whole project, but not when you export one clip.",
                color = Color(0xFF9FB0CC),
                fontSize = 11.sp
            )
        }
    }
}

private fun formatMs(ms: Long): String {
    val totalSeconds = ms / 1000
    return "%02d:%02d.%03d".format(totalSeconds / 60, totalSeconds % 60, ms % 1000)
}
