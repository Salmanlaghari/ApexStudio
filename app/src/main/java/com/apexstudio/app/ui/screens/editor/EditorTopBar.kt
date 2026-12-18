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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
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
import com.apexstudio.app.ui.screens.editor.premium.PremiumTokens
import com.apexstudio.app.ui.screens.editor.premium.PremiumViewModeBox
import com.apexstudio.app.ui.screens.editor.premium.premiumGlass
import com.apexstudio.app.ui.theme.EditorPalette

/**
 * Branded editor header: identity is in the mark, while project details remain semantic.
 *
 * The row sits inside a premium glass panel with an aurora border, while remaining
 * exactly EditorLayoutMetrics.TopBarHeight tall (inner row height = 52dp - 8dp vertical padding).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TopAppBarSection(
    title: String = "ApexStudio",
    canUndo: Boolean = false,
    canRedo: Boolean = false,
    resolution: String = "1080P",
    onSelectResolution: (String) -> Unit = {},
    isCoverMode: Boolean = DEFAULT_PREVIEW_COVER_MODE,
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
    var showResolutionDropdown by remember { mutableStateOf(false) }
    var showBuildIdentity by remember { mutableStateOf(false) }
    if (showBuildIdentity) {
        BuildIdentityDialog(onDismiss = { showBuildIdentity = false })
    }
    val saveStatusLabel = when (projectSaveStatus) {
        ProjectSaveStatus.SAVED -> "Saved"
        ProjectSaveStatus.SAVING -> "Saving…"
        ProjectSaveStatus.ERROR -> "Save failed · Retry"
    }
    val saveStatusDescription = when (projectSaveStatus) {
        ProjectSaveStatus.SAVED -> "Project save status: Saved"
        ProjectSaveStatus.SAVING -> "Project save status: Saving"
        ProjectSaveStatus.ERROR -> "Project save failed. ${projectSaveError ?: "Tap to retry saving."}"
    }
    val saveStatusColor = when (projectSaveStatus) {
        ProjectSaveStatus.SAVED -> EditorPalette.TextSecondary
        ProjectSaveStatus.SAVING -> EditorPalette.NeonCyan
        ProjectSaveStatus.ERROR -> EditorPalette.NeonPink
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(EditorLayoutMetrics.TopBarHeight)
            .padding(horizontal = EditorLayoutMetrics.TopBarHorizontalPadding, vertical = 4.dp)
    ) {
        val headerMaxWidth = maxWidth
        Row(
            modifier = Modifier
                .fillMaxSize()
                .premiumGlass(
                    shape = RoundedCornerShape(PremiumTokens.RadiusCard),
                    contentPadding = PaddingValues(horizontal = 6.dp)
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(PremiumTokens.GlassFill)
                    .border(1.dp, PremiumTokens.HairlineStrong, RoundedCornerShape(12.dp))
                    .clickable(onClick = onBack, role = Role.Button)
                    .semantics { contentDescription = "Back to projects" },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = null,
                    tint = PremiumTokens.TextPrimary,
                    modifier = Modifier.size(25.dp)
                )
            }

            Column(
                modifier = Modifier.weight(1f).combinedClickable(
                    role = Role.Button,
                    onClick = { showBuildIdentity = true },
                    onLongClick = onBack
                ).semantics {
                    contentDescription = "ApexStudio build identity. Project ${projectId.ifBlank { title }}"
                    customActions = listOf(CustomAccessibilityAction("Back") {
                        onBack()
                        true
                    })
                },
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    title.ifBlank { "Untitled project" },
                    color = PremiumTokens.TextPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (projectSaveStatus == ProjectSaveStatus.SAVED) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(PremiumTokens.Emerald)
                        )
                    }
                    Text(
                        text = saveStatusLabel,
                        color = saveStatusColor,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        modifier = (if (projectSaveStatus == ProjectSaveStatus.ERROR) {
                            Modifier.clickable(onClick = onRetrySave, role = Role.Button)
                        } else Modifier).semantics { contentDescription = saveStatusDescription }
                    )
                }
            }

            if (headerMaxWidth >= 380.dp) {
                PremiumViewModeBox(
                    isCoverMode = isCoverMode,
                    onSelectFit = { if (isCoverMode) onToggleCoverMode() },
                    onSelectCover = { if (!isCoverMode) onToggleCoverMode() },
                    onFullscreenToggle = onFullscreenToggle,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }

            Box {
                Row(
                    modifier = Modifier
                        .height(36.dp)
                        .widthIn(min = 76.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(PremiumTokens.GlassFill)
                        .border(1.dp, PremiumTokens.HairlineStrong, RoundedCornerShape(10.dp))
                        .clickable(
                            enabled = resolutionEnabled,
                            onClick = { showResolutionDropdown = true },
                            role = Role.Button
                        )
                        .semantics {
                            contentDescription = "Resolution: $resolution; preview ${if (isCoverMode) "cover" else "fit"}"
                        }
                        .padding(horizontal = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Text(
                        resolution,
                        color = PremiumTokens.TextPrimary,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 11.sp,
                        maxLines = 1,
                        softWrap = false
                    )
                    Icon(
                        Icons.Default.ArrowDropDown,
                        contentDescription = null,
                        tint = PremiumTokens.TextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
                DropdownMenu(
                    expanded = showResolutionDropdown,
                    onDismissRequest = { showResolutionDropdown = false },
                    modifier = Modifier.background(EditorPalette.BgSurface)
                ) {
                    DropdownMenuItem(
                        text = {
                            Text(
                                if (isCoverMode) "Preview: Cover" else "Preview: Fit",
                                color = EditorPalette.TextPrimary
                            )
                        },
                        onClick = {
                            onToggleCoverMode()
                            showResolutionDropdown = false
                        }
                    )
                    HorizontalDivider(color = EditorPalette.Divider)
                    listOf("720P", "1080P", "1440P", "4K").forEach { res ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    res,
                                    color = if (res == resolution) EditorPalette.NeonCyan else EditorPalette.TextPrimary,
                                    fontWeight = FontWeight.SemiBold
                                )
                            },
                            onClick = {
                                onSelectResolution(res)
                                showResolutionDropdown = false
                            }
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .height(36.dp)
                    .widthIn(min = 80.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(PremiumTokens.Aurora)
                    .clickable(enabled = exportEnabled, onClick = onExport, role = Role.Button)
                    .semantics { contentDescription = "Export" }
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    Icons.Default.Upload,
                    contentDescription = null,
                    tint = PremiumTokens.OnGradient,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    "Export",
                    color = PremiumTokens.OnGradient,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.padding(start = 4.dp)
                )
            }
        }
    }
}
