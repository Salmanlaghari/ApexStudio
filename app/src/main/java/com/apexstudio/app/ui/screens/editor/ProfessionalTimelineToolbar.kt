package com.apexstudio.app.ui.screens.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.apexstudio.app.presentation.state.EditorState
import com.apexstudio.app.ui.theme.EditorPalette

/**
 * Reference layout (Prince, 10 Dec 2026): NO Snap/Ripple/Adjustment
 * chip bar eating vertical height. Those toggles live in this compact
 * options menu — a small floating button over the timeline's top-right
 * corner. Every toggle stays fully functional and its state is shown
 * in the menu (check + On/Off); the reclaimed 44dp goes to the preview.
 */
@Composable
internal fun TimelineOptionsMenuButton(
    state: EditorState,
    focused: Boolean,
    onToggleFocus: () -> Unit,
    onToggleSnapping: () -> Unit,
    onToggleRippleEditing: () -> Unit,
    onOpenMarkerList: () -> Unit = {},
    modifier: Modifier = Modifier,
    onAddAdjustmentLayer: () -> Unit = {},
) {
    var expanded by remember { mutableStateOf(false) }
    val markerCount = state.project?.markers?.size ?: 0
    Box(modifier = modifier) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(CircleShape)
                .background(EditorPalette.BgSurface.copy(alpha = 0.92f))
                .border(1.dp, EditorPalette.BorderGlass, CircleShape)
                .clickable(role = Role.Button) { expanded = true }
                .semantics { contentDescription = "Timeline options" }
                .testTag("timeline-options-button"),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.Tune,
                contentDescription = null,
                tint = EditorPalette.TextSecondary,
                modifier = Modifier.size(18.dp)
            )
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text(if (state.magneticSnapping) "Snap: On" else "Snap: Off") },
                leadingIcon = if (state.magneticSnapping) {
                    { Icon(Icons.Default.Check, contentDescription = null) }
                } else null,
                onClick = { onToggleSnapping() },
                modifier = Modifier
                    .testTag("timeline-snap-toggle")
                    .semantics {
                        contentDescription = if (state.magneticSnapping) {
                            "Magnetic snapping enabled"
                        } else {
                            "Magnetic snapping disabled"
                        }
                    }
            )
            DropdownMenuItem(
                text = { Text(if (state.rippleEditing) "Ripple: On" else "Ripple: Off") },
                leadingIcon = if (state.rippleEditing) {
                    { Icon(Icons.Default.Check, contentDescription = null) }
                } else null,
                onClick = { onToggleRippleEditing() },
                modifier = Modifier
                    .testTag("timeline-ripple-toggle")
                    .semantics {
                        contentDescription = if (state.rippleEditing) {
                            "Ripple editing enabled"
                        } else {
                            "Ripple editing disabled"
                        }
                    }
            )
            DropdownMenuItem(
                text = { Text("Markers ($markerCount)") },
                onClick = {
                    expanded = false
                    onOpenMarkerList()
                },
                modifier = Modifier
                    .testTag("timeline-markers-button")
                    .semantics {
                        contentDescription = "Open marker list, $markerCount markers"
                    }
            )
            DropdownMenuItem(
                text = { Text("Add adjustment layer") },
                onClick = {
                    expanded = false
                    onAddAdjustmentLayer()
                },
                modifier = Modifier
                    .testTag("timeline-add-adjustment-layer")
                    .semantics {
                        contentDescription = "Add an adjustment layer at the playhead"
                    }
            )
            DropdownMenuItem(
                text = { Text(if (focused) "Show preview" else "Expand timeline") },
                onClick = {
                    expanded = false
                    onToggleFocus()
                },
                modifier = Modifier
                    .testTag("timeline-focus-toggle")
                    .semantics {
                        contentDescription = if (focused) {
                            "Restore preview and normal timeline layout"
                        } else {
                            "Expand timeline to full height"
                        }
                    }
            )
        }
    }
}
