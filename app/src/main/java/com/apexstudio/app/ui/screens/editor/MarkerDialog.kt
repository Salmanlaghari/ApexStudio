package com.apexstudio.app.ui.screens.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.apexstudio.app.domain.model.TimelineMarker
import com.apexstudio.app.util.TimeFormat

/** Preset marker colours offered by the dialog (ARGB ints). */
val MARKER_COLOR_PRESETS: List<Int> = listOf(
    TimelineMarker.DEFAULT_COLOR_ARGB, // amber
    0xFFF44336.toInt(), // red
    0xFF4CAF50.toInt(), // green
    0xFF2196F3.toInt(), // blue
    0xFF9C27B0.toInt(), // purple
    0xFFE91E63.toInt(), // pink
    0xFF00BCD4.toInt(), // cyan
    0xFFFFFFFF.toInt()  // white
)

/**
 * Add/edit dialog for one timeline marker: name field, colour swatches
 * and a read-only time label. State is hoisted — the caller forwards
 * Save to EditorProjectController (one history entry per save).
 */
@Composable
fun MarkerDialog(
    marker: TimelineMarker,
    isNew: Boolean,
    onSave: (name: String, colorArgb: Int) -> Unit,
    onCancel: () -> Unit,
    onDelete: (() -> Unit)? = null
) {
    var name by remember(marker.id) { mutableStateOf(marker.name) }
    var colorArgb by remember(marker.id) { mutableIntStateOf(marker.colorArgb) }

    AlertDialog(
        onDismissRequest = onCancel,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(16.dp)
                        .clip(CircleShape)
                        .background(Color(colorArgb))
                )
                Spacer(Modifier.size(10.dp))
                Text(if (isNew) "Add marker" else "Edit marker")
            }
        },
        text = {
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Name") },
                    singleLine = true,
                    modifier = Modifier.testTag("marker-name-field")
                )
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MARKER_COLOR_PRESETS.forEach { preset ->
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(Color(preset))
                                .border(
                                    width = if (preset == colorArgb) 3.dp else 1.dp,
                                    color = if (preset == colorArgb) Color.White else Color.Gray,
                                    shape = CircleShape
                                )
                                .clickable { colorArgb = preset }
                                .testTag("marker-color-${preset}")
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
                Text("Time: ${TimeFormat.msToTimecode(marker.timeMs)}")
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(name, colorArgb) }) { Text("Save") }
        },
        dismissButton = {
            Row {
                if (!isNew && onDelete != null) {
                    TextButton(onClick = onDelete) { Text("Delete") }
                }
                TextButton(onClick = onCancel) { Text("Cancel") }
            }
        }
    )
}
