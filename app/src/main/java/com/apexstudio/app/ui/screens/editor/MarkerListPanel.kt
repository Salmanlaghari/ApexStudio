package com.apexstudio.app.ui.screens.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apexstudio.app.domain.model.TimelineMarker
import com.apexstudio.app.ui.theme.EditorPalette as ApexPalette
import com.apexstudio.app.util.TimeFormat

/**
 * Marker list bottom sheet: tap a row to jump the playhead to it, pencil
 * edits, trash deletes. Markers stored beyond the project duration are
 * shown dimmed (jump clamps to the end). Header hosts the
 * snap-to-markers toggle.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MarkerListPanel(
    markers: List<TimelineMarker>,
    durationMs: Long,
    selectedMarkerId: String?,
    snapToMarkersEnabled: Boolean,
    onToggleSnapToMarkers: () -> Unit,
    onMarkerClick: (String) -> Unit,
    onEditMarker: (String) -> Unit,
    onDeleteMarker: (String) -> Unit,
    onClose: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = sheetState,
        containerColor = ApexPalette.BgSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Markers",
                    color = ApexPalette.TextPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    "Snap to markers",
                    color = ApexPalette.TextSecondary,
                    fontSize = 13.sp
                )
                Switch(
                    checked = snapToMarkersEnabled,
                    onCheckedChange = { onToggleSnapToMarkers() },
                    modifier = Modifier.testTag("snap-to-markers-toggle")
                )
            }
            Spacer(Modifier.size(8.dp))
            if (markers.isEmpty()) {
                Text(
                    "No markers yet — long-press the timeline ruler to add one.",
                    color = ApexPalette.TextSecondary,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(vertical = 24.dp)
                )
            } else {
                LazyColumn(modifier = Modifier.heightIn(max = 420.dp)) {
                    items(markers, key = { it.id }) { marker ->
                        val beyondDuration = marker.timeMs > durationMs
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .alpha(if (beyondDuration) 0.45f else 1f)
                                .background(
                                    if (marker.id == selectedMarkerId) {
                                        ApexPalette.BgElevated
                                    } else Color.Transparent
                                )
                                .clickable { onMarkerClick(marker.id) }
                                .padding(vertical = 8.dp)
                                .testTag("marker-row-${marker.id}")
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(12.dp)
                                    .clip(CircleShape)
                                    .background(Color(marker.colorArgb))
                            )
                            Spacer(Modifier.size(12.dp))
                            Text(
                                marker.name,
                                color = ApexPalette.TextPrimary,
                                fontSize = 14.sp,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                TimeFormat.msToTimecode(marker.timeMs),
                                color = ApexPalette.TextSecondary,
                                fontSize = 12.sp
                            )
                            IconButton(onClick = { onEditMarker(marker.id) }) {
                                Icon(
                                    Icons.Default.Edit,
                                    contentDescription = "Edit marker ${marker.name}",
                                    tint = ApexPalette.TextSecondary
                                )
                            }
                            IconButton(onClick = { onDeleteMarker(marker.id) }) {
                                Icon(
                                    Icons.Default.Delete,
                                    contentDescription = "Delete marker ${marker.name}",
                                    tint = ApexPalette.TextSecondary
                                )
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.size(16.dp))
        }
    }
}
