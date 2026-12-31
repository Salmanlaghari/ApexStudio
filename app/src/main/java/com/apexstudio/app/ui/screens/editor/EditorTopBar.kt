package com.apexstudio.app.ui.screens.editor

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.rounded.Fullscreen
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apexstudio.app.presentation.state.ProjectSaveStatus
import com.apexstudio.app.ui.components.BuildIdentityDialog
import com.apexstudio.app.ui.components.PremiumGroupedButton
import com.apexstudio.app.ui.theme.EditorPalette

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TopAppBarSection(
    title: String = "ApexStudio",
    canUndo: Boolean = false,
    canRedo: Boolean = false,
    resolution: String = "1080P",
    onSelectResolution: (String) -> Unit = {},
    onResolutionClick: (() -> Unit)? = null,
    isCoverMode: Boolean = false,
    onToggleCoverMode: () -> Unit = {},
    onFullscreenToggle: () -> Unit = {},
    onBack: () -> Unit = {},
    onUndo: () -> Unit = {},
    onRedo: () -> Unit = {},
    onHelp: () -> Unit = {},
    onExport: () -> Unit = {},
    projectId: String = "",
    exportEnabled: Boolean = true,
    resolutionEnabled: Boolean = true,
    projectSaveStatus: ProjectSaveStatus = ProjectSaveStatus.SAVED,
    projectSaveError: String? = null,
    onRetrySave: () -> Unit = {}
) {
    var showResolutionMenu by remember { mutableStateOf(false) }
    var showBuildIdentity by remember { mutableStateOf(false) }
    if (showBuildIdentity) {
        BuildIdentityDialog(onDismiss = { showBuildIdentity = false })
    }

    val statusLabel = when (projectSaveStatus) {
        ProjectSaveStatus.SAVED -> "Saved"
        ProjectSaveStatus.SAVING -> "Saving…"
        ProjectSaveStatus.ERROR -> "Save failed · Retry"
    }
    val statusDescription = when (projectSaveStatus) {
        ProjectSaveStatus.SAVED -> "Project save status: Saved"
        ProjectSaveStatus.SAVING -> "Project save status: Saving"
        ProjectSaveStatus.ERROR -> "Project save failed. ${projectSaveError ?: "Tap to retry saving."}"
    }
    val statusColor = when (projectSaveStatus) {
        ProjectSaveStatus.SAVED -> EditorPalette.TextSecondary
        ProjectSaveStatus.SAVING -> EditorPalette.NeonCyan
        ProjectSaveStatus.ERROR -> EditorPalette.NeonPink
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(72.dp)
            .padding(horizontal = 6.dp, vertical = 4.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(onClick = onBack, role = Role.Button)
                        .semantics { contentDescription = "Back to projects" },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = null,
                        tint = EditorPalette.TextPrimary,
                        modifier = Modifier.size(22.dp)
                    )
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .combinedClickable(
                            role = Role.Button,
                            onClick = { showBuildIdentity = true },
                            onLongClick = onBack
                        )
                        .semantics {
                            contentDescription = "ApexStudio build identity. Project ${projectId.ifBlank { title }}"
                            customActions = listOf(CustomAccessibilityAction("Back") {
                                onBack()
                                true
                            })
                        },
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = title.ifBlank { "Untitled project" },
                        color = EditorPalette.TextPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = statusLabel,
                        color = statusColor,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        modifier = (if (projectSaveStatus == ProjectSaveStatus.ERROR) {
                            Modifier.clickable(onClick = onRetrySave, role = Role.Button)
                        } else Modifier).semantics { contentDescription = statusDescription }
                    )
                }

                Box {
                    Row(
                        modifier = Modifier
                            .height(32.dp)
                            .widthIn(min = 68.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color(0xFF0F2329))
                            .border(1.dp, Color(0xFF00E5DF).copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                            .clickable(
                                enabled = resolutionEnabled,
                                onClick = {
                                    if (onResolutionClick != null) onResolutionClick() else showResolutionMenu = true
                                },
                                role = Role.Button
                            )
                            .semantics {
                                contentDescription = "Resolution: $resolution; preview ${if (isCoverMode) "cover" else "fit"}"
                            }
                            .padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = resolution,
                            color = EditorPalette.TextPrimary,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 10.sp,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    DropdownMenu(
                        expanded = showResolutionMenu,
                        onDismissRequest = { showResolutionMenu = false },
                        modifier = Modifier.background(EditorPalette.BgSurface)
                    ) {
                        DropdownMenuItem(
                            text = { Text(if (isCoverMode) "Preview: Cover" else "Preview: Fit", color = EditorPalette.TextPrimary) },
                            onClick = {
                                onToggleCoverMode()
                                showResolutionMenu = false
                            }
                        )
                        listOf("720P", "1080P", "1440P", "4K").forEach { option ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        option,
                                        color = if (option == resolution) EditorPalette.NeonCyan else EditorPalette.TextPrimary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                },
                                onClick = {
                                    onSelectResolution(option)
                                    showResolutionMenu = false
                                }
                            )
                        }
                    }
                }

                PremiumGroupedButton(
                    icon = null,
                    label = "Export",
                    onClick = onExport,
                    enabled = exportEnabled,
                    height = 32.dp,
                    contentDescription = "Export"
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth().height(24.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.End
            ) {
                PreviewModeAction(
                    label = "Fit",
                    description = "Preview fit mode",
                    selected = !isCoverMode,
                    onClick = { if (isCoverMode) onToggleCoverMode() }
                )
                PreviewModeAction(
                    label = "Cover",
                    description = "Preview cover mode",
                    selected = isCoverMode,
                    onClick = { if (!isCoverMode) onToggleCoverMode() }
                )
                Box(
                    modifier = Modifier
                        .size(width = 38.dp, height = 24.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF101820))
                        .clickable(onClick = onFullscreenToggle, role = Role.Button)
                        .semantics { contentDescription = "Toggle fullscreen" },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Rounded.Fullscreen,
                        contentDescription = null,
                        tint = EditorPalette.TextPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun PreviewModeAction(
    label: String,
    description: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .height(24.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) Color(0xFF0F2329) else Color.Transparent)
            .clickable(onClick = onClick, role = Role.Button)
            .semantics { contentDescription = description }
            .padding(horizontal = 9.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (selected) EditorPalette.NeonCyan else EditorPalette.TextSecondary,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false
        )
    }
}
