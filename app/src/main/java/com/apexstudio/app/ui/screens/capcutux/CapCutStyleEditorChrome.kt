package com.apexstudio.app.ui.screens.capcutux

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Animation
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ClosedCaption
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.OpenInFull
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apexstudio.app.data.capcutux.ApexCapCutNav
import com.apexstudio.app.data.capcutux.CapCutChromeTool
import com.apexstudio.app.ui.theme.ApexPalette

/**
 * Callback-only CapCut-style editor chrome shells:
 * - [CapCutStyleTopBar] (`AI UHD ▾` selector + cyan `Export`)
 * - [CapCutStylePrimaryDock] (Edit / Audio / Text / Effects / Overlay / Captions / Magic)
 * - [CapCutStyleClipToolbar] (Split / Volume / Animations / Effects / Speed / Magic / Delete)
 * - [CapCutStyleTrackHints] (Add audio / Add text pills)
 * - [CapCutStyleSelectionBox] (unclipped dashed box with sleek outside corner handles)
 */
@Composable
fun CapCutStyleTopBar(
    selectedQuality: String = ApexCapCutNav.aiUhdOptions.first(),
    onClose: () -> Unit = {},
    onSelectQuality: (String) -> Unit = {},
    onExport: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(ApexPalette.BgDeep.copy(alpha = 0.92f))
            .padding(horizontal = 8.dp, vertical = 6.dp)
            .testTag("capcut_editor_top_bar"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        IconButton(
            onClick = onClose,
            modifier = Modifier.testTag("capcut_editor_close")
        ) {
            Icon(
                imageVector = Icons.Outlined.Close,
                contentDescription = "Close editor",
                tint = ApexPalette.TextPrimary
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box {
                Surface(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(999.dp))
                        .clickable { menuExpanded = true }
                        .testTag("capcut_ai_uhd_selector"),
                    shape = RoundedCornerShape(999.dp),
                    color = ApexPalette.BgElevated,
                    border = BorderStroke(1.dp, ApexPalette.BorderGlass)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = selectedQuality,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = ApexPalette.NeonCyan
                        )
                        Icon(
                            imageVector = Icons.Outlined.KeyboardArrowDown,
                            contentDescription = "Select quality",
                            tint = ApexPalette.NeonCyan,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false }
                ) {
                    ApexCapCutNav.aiUhdOptions.forEach { option ->
                        DropdownMenuItem(
                            text = { Text(option) },
                            onClick = {
                                menuExpanded = false
                                onSelectQuality(option)
                            }
                        )
                    }
                }
            }

            Button(
                onClick = onExport,
                colors = ButtonDefaults.buttonColors(
                    containerColor = ApexPalette.NeonCyan,
                    contentColor = ApexPalette.BgDeep
                ),
                shape = RoundedCornerShape(999.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("capcut_editor_export")
            ) {
                Text(
                    text = "Export",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold)
                )
            }
        }
    }
}

@Composable
fun CapCutStylePrimaryDock(
    items: List<CapCutChromeTool> = ApexCapCutNav.dockItems,
    activeToolId: String? = null,
    onToolClick: (CapCutChromeTool) -> Unit = {},
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("capcut_primary_dock"),
        color = ApexPalette.BgDeep,
        border = BorderStroke(0.5.dp, ApexPalette.Divider)
    ) {
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(vertical = 6.dp),
            contentPadding = PaddingValues(horizontal = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            items(items, key = { it.id }) { tool ->
                val isSelected = tool.id == activeToolId
                val tint = when {
                    tool.isDestructive -> ApexPalette.Danger
                    isSelected -> ApexPalette.NeonCyan
                    else -> ApexPalette.TextPrimary
                }
                Column(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (isSelected) ApexPalette.NeonCyan.copy(alpha = 0.14f) else Color.Transparent)
                        .clickable { onToolClick(tool) }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                        .testTag("capcut_dock_${tool.id}"),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(
                        imageVector = chromeToolIcon(tool.id),
                        contentDescription = tool.label,
                        tint = tint,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = tool.label,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                        ),
                        color = tint,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
fun CapCutStyleClipToolbar(
    items: List<CapCutChromeTool> = ApexCapCutNav.clipToolbarItems,
    onToolClick: (CapCutChromeTool) -> Unit = {},
    modifier: Modifier = Modifier
) {
    CapCutStylePrimaryDock(
        items = items,
        onToolClick = onToolClick,
        modifier = modifier.testTag("capcut_clip_toolbar")
    )
}

@Composable
fun CapCutStyleTrackHints(
    onAddAudio: () -> Unit = {},
    onAddText: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .testTag("capcut_track_hints"),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        TrackHintPill(
            label = "Add audio",
            icon = Icons.Outlined.MusicNote,
            accent = ApexPalette.TrackBlue,
            onClick = onAddAudio,
            tag = "capcut_hint_add_audio",
            modifier = Modifier.weight(1f)
        )
        TrackHintPill(
            label = "Add text",
            icon = Icons.Outlined.TextFields,
            accent = ApexPalette.NeonPink,
            onClick = onAddText,
            tag = "capcut_hint_add_text",
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun TrackHintPill(
    label: String,
    icon: ImageVector,
    accent: Color,
    onClick: () -> Unit,
    tag: String,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(10.dp))
            .background(accent.copy(alpha = 0.14f))
            .border(1.dp, accent.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = accent,
            modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = ApexPalette.TextPrimary,
            maxLines = 1
        )
    }
}

/**
 * Unclipped selection bounding box with sleek white-ringed outside corner handles
 * backed by full 48.dp touch targets so small overlays never clip or cover content.
 */
@Composable
fun CapCutStyleSelectionBox(
    onDelete: () -> Unit = {},
    onDuplicate: () -> Unit = {},
    onRotate: () -> Unit = {},
    onResize: () -> Unit = {},
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val borderColor = ApexPalette.NeonCyan
    Box(
        modifier = modifier.testTag("capcut_selection_box"),
        contentAlignment = Alignment.Center
    ) {
        content()

        Canvas(modifier = Modifier.fillMaxSize()) {
            drawRoundRect(
                color = borderColor,
                cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx()),
                style = Stroke(
                    width = 1.5.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                )
            )
        }

        // Top-left: Delete
        SelectionCornerHandle(
            icon = Icons.Outlined.Close,
            contentDescription = "Delete overlay",
            tint = ApexPalette.Danger,
            onClick = onDelete,
            tag = "capcut_handle_delete",
            modifier = Modifier
                .align(Alignment.TopStart)
                .offset(x = (-22).dp, y = (-22).dp)
        )

        // Top-right: Duplicate
        SelectionCornerHandle(
            icon = Icons.Outlined.ContentCopy,
            contentDescription = "Duplicate overlay",
            tint = ApexPalette.BgDeep,
            onClick = onDuplicate,
            tag = "capcut_handle_duplicate",
            modifier = Modifier
                .align(Alignment.TopEnd)
                .offset(x = 22.dp, y = (-22).dp)
        )

        // Bottom-left: Rotate
        SelectionCornerHandle(
            icon = Icons.Outlined.Refresh,
            contentDescription = "Rotate overlay",
            tint = ApexPalette.BgDeep,
            onClick = onRotate,
            tag = "capcut_handle_rotate",
            modifier = Modifier
                .align(Alignment.BottomStart)
                .offset(x = (-22).dp, y = 22.dp)
        )

        // Bottom-right: Resize
        SelectionCornerHandle(
            icon = Icons.Outlined.OpenInFull,
            contentDescription = "Resize overlay",
            tint = ApexPalette.BgDeep,
            onClick = onResize,
            tag = "capcut_handle_resize",
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .offset(x = 22.dp, y = 22.dp)
        )
    }
}

@Composable
private fun SelectionCornerHandle(
    icon: ImageVector,
    contentDescription: String,
    tint: Color,
    onClick: () -> Unit,
    tag: String,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(48.dp)
            .clickable(onClick = onClick)
            .testTag(tag),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(22.dp)
                .clip(CircleShape)
                .background(Color.White)
                .border(1.5.dp, ApexPalette.NeonCyan, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier.size(13.dp)
            )
        }
    }
}

private fun chromeToolIcon(id: String): ImageVector = when (id) {
    "edit" -> Icons.Outlined.ContentCut
    "audio" -> Icons.Outlined.GraphicEq
    "text" -> Icons.Outlined.TextFields
    "effects" -> Icons.Outlined.AutoAwesome
    "overlay" -> Icons.Outlined.Layers
    "captions" -> Icons.Outlined.ClosedCaption
    "magic" -> Icons.Outlined.AutoFixHigh
    "split" -> Icons.Outlined.ContentCut
    "volume" -> Icons.Outlined.VolumeUp
    "animations" -> Icons.Outlined.Animation
    "speed" -> Icons.Outlined.Speed
    "delete" -> Icons.Outlined.DeleteOutline
    else -> Icons.Outlined.Tune
}
