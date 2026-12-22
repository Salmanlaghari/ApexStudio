package com.apexstudio.app.ui.screens.capcutux

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.Brush
import androidx.compose.material.icons.outlined.ClosedCaption
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material.icons.outlined.FaceRetouchingNatural
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Hd
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.MovieCreation
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.MovieCreation
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apexstudio.app.data.capcutux.ApexCapCutNav
import com.apexstudio.app.data.capcutux.CapCutNavTab
import com.apexstudio.app.data.capcutux.CapCutQuickTool
import com.apexstudio.app.ui.theme.ApexPalette

/**
 * Authentic CapCut-style mobile dark Home dashboard:
 * - True pitch-black cinema background
 * - Crisp top bar with ApexStudio wordmark + subtle offline badge
 * - Iconic quick-tool square icon tiles (AutoCut, Retouch, Captions, AI UHD, etc.)
 * - Signature full-width electric cyan "New project" card + compact "Edit photo" button
 * - Clean vertical CapCut-style Projects list
 * - Minimalist pitch-black 5-tab bottom navigation bar
 */
@Composable
fun CapCutStyleHomeScreen(
    recentProjects: List<String> = emptyList(),
    selectedTab: String = ApexCapCutNav.TAB_EDIT,
    onSelectTab: (String) -> Unit = {},
    onNewVideo: () -> Unit = {},
    onEditPhoto: () -> Unit = {},
    onOpenProject: (String) -> Unit = {},
    onTool: (CapCutQuickTool) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val bgBlack = Color.Black
    val tileSurface = ApexPalette.BgDeep
    val dividerLine = ApexPalette.Divider

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(bgBlack)
            .statusBarsPadding()
            .testTag("capcut_home_screen")
    ) {
        // Minimalist CapCut header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color.White),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ContentCut,
                        contentDescription = null,
                        tint = Color.Black,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "ApexStudio",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 18.sp,
                        letterSpacing = (-0.4).sp
                    ),
                    color = Color.White
                )
            }

            Surface(
                shape = RoundedCornerShape(999.dp),
                color = ApexPalette.BgSurface,
                border = BorderStroke(0.5.dp, dividerLine)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(ApexPalette.NeonCyan)
                    )
                    Text(
                        text = "FREE · OFFLINE",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.4.sp
                        ),
                        color = Color.White.copy(alpha = 0.85f)
                    )
                }
            }
        }

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            // Iconic CapCut quick tools strip (compact square icons + crisp labels)
            item {
                val rows = ApexCapCutNav.quickTools.take(8).chunked(4)
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    rows.forEach { rowTools ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            rowTools.forEach { tool ->
                                CapCutQuickToolTile(
                                    tool = tool,
                                    onClick = { onTool(tool) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            repeat(4 - rowTools.size) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }

            // Signature CapCut "New project" full-width hero + "Edit photo" action
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(108.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(
                                Brush.horizontalGradient(
                                    listOf(
                                        ApexPalette.NeonCyan,
                                        ApexPalette.NeonCyanGlow
                                    )
                                )
                            )
                            .clickable(onClick = onNewVideo)
                            .testTag("capcut_new_video_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color.Black),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = "New project",
                                    tint = Color.White,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Text(
                                text = "New project",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 16.sp
                                ),
                                color = Color.Black
                            )
                        }
                    }

                    // Compact secondary action row: Edit photo + AutoCut
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(tileSurface)
                                .border(0.8.dp, dividerLine, RoundedCornerShape(12.dp))
                                .clickable(onClick = onEditPhoto)
                                .padding(horizontal = 14.dp)
                                .testTag("capcut_edit_photo_button"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Image,
                                contentDescription = "Edit photo",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Edit photo",
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 13.sp
                                ),
                                color = Color.White
                            )
                        }

                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(tileSurface)
                                .border(0.8.dp, dividerLine, RoundedCornerShape(12.dp))
                                .clickable {
                                    ApexCapCutNav.quickTools.firstOrNull { it.id == "autocut" }?.let(onTool)
                                }
                                .padding(horizontal = 14.dp)
                                .testTag("capcut_autocut_button"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.AutoFixHigh,
                                contentDescription = "AutoCut",
                                tint = ApexPalette.NeonCyan,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "AutoCut",
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 13.sp
                                ),
                                color = Color.White
                            )
                        }
                    }
                }
            }

            // Projects header
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp, start = 2.dp, end = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Projects",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp
                        ),
                        color = Color.White
                    )
                    Text(
                        text = "${recentProjects.size}",
                        style = MaterialTheme.typography.labelMedium,
                        color = ApexPalette.TextSecondary
                    )
                }
            }

            if (recentProjects.isEmpty()) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(tileSurface)
                            .padding(vertical = 28.dp, horizontal = 18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.FolderOpen,
                            contentDescription = null,
                            tint = ApexPalette.TextSecondary,
                            modifier = Modifier.size(30.dp)
                        )
                        Text(
                            text = "No projects yet",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = Color.White
                        )
                        Text(
                            text = "Tap New project to start editing with smooth transitions and AI Text FX.",
                            style = MaterialTheme.typography.bodySmall,
                            color = ApexPalette.TextSecondary,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
                itemsIndexed(recentProjects) { index, name ->
                    CapCutProjectRow(
                        title = name,
                        index = index,
                        onClick = { onOpenProject(name) }
                    )
                }
            }
        }

        CapCutStyleBottomNavBar(
            selectedTab = selectedTab,
            onSelectTab = onSelectTab
        )
    }
}

@Composable
private fun CapCutQuickToolTile(
    tool: CapCutQuickTool,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp)
            .testTag("capcut_tool_${tool.id}"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(contentAlignment = Alignment.TopEnd) {
            Box(
                modifier = Modifier
                    .size(50.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(ApexPalette.BgSurface)
                    .border(0.6.dp, ApexPalette.Divider, RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = quickToolIcon(tool.id),
                    contentDescription = tool.label,
                    tint = if (tool.id == "magic" || tool.id == "hd_enhance") {
                        ApexPalette.NeonCyan
                    } else {
                        Color.White
                    },
                    modifier = Modifier.size(22.dp)
                )
            }
            if (tool.badge != null && tool.badge.equals("New", ignoreCase = true)) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(ApexPalette.NeonPink)
                        .padding(horizontal = 5.dp, vertical = 1.dp)
                ) {
                    Text(
                        text = "NEW",
                        color = Color.White,
                        fontSize = 7.5.sp,
                        fontWeight = FontWeight.Black
                    )
                }
            }
        }

        Text(
            text = tool.label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Medium
            ),
            color = Color.White.copy(alpha = 0.88f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun CapCutProjectRow(
    title: String,
    index: Int,
    onClick: () -> Unit
) {
    val thumbColors = listOf(
        listOf(ApexPalette.BgElevated, ApexPalette.NeonCyanGlow.copy(alpha = 0.45f)),
        listOf(ApexPalette.BgElevated, ApexPalette.NeonPurpleGlow.copy(alpha = 0.5f)),
        listOf(ApexPalette.BgElevated, ApexPalette.NeonPink.copy(alpha = 0.4f))
    )
    val grad = thumbColors[index % thumbColors.size]

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 68.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp, horizontal = 2.dp)
            .testTag("capcut_recent_project_$index"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Brush.linearGradient(grad))
                .border(0.6.dp, ApexPalette.Divider, RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.PlayArrow,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.9f),
                modifier = Modifier.size(22.dp)
            )
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp
                ),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "Local project · Tap to edit",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                color = ApexPalette.TextSecondary,
                maxLines = 1
            )
        }

        Icon(
            imageVector = Icons.Outlined.MoreHoriz,
            contentDescription = "Open project",
            tint = ApexPalette.TextSecondary,
            modifier = Modifier.size(20.dp)
        )
    }
}

private fun quickToolIcon(id: String): ImageVector = when (id) {
    "autocut" -> Icons.Outlined.ContentCut
    "retouch" -> Icons.Outlined.FaceRetouchingNatural
    "captions" -> Icons.Outlined.ClosedCaption
    "hd_enhance" -> Icons.Outlined.Hd
    "remove_bg" -> Icons.Outlined.Layers
    "photo_editor" -> Icons.Outlined.Brush
    "magic" -> Icons.Outlined.AutoFixHigh
    "templates_shortcut" -> Icons.Outlined.GridView
    "teleprompter" -> Icons.Outlined.GraphicEq
    else -> Icons.Outlined.AutoAwesome
}

/** Pitch-black CapCut-style 5-tab bottom navigation bar with safe navigation-bar insets. */
@Composable
fun CapCutStyleBottomNavBar(
    selectedTab: String,
    onSelectTab: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = Color.Black,
        tonalElevation = 0.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(0.5.dp)
                    .background(ApexPalette.Divider)
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                ApexCapCutNav.tabs.forEach { tab ->
                    val isSelected = tab.id == selectedTab
                    BottomNavTabItem(
                        tab = tab,
                        selected = isSelected,
                        onClick = { onSelectTab(tab.id) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun BottomNavTabItem(
    tab: CapCutNavTab,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tint = if (selected) Color.White else ApexPalette.TextTertiary
    Column(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp)
            .testTag("capcut_nav_${tab.id}"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Icon(
            imageVector = navTabIcon(tab.id, selected),
            contentDescription = tab.label,
            tint = if (selected && tab.id == ApexCapCutNav.TAB_EDIT) ApexPalette.NeonCyan else tint,
            modifier = Modifier.size(22.dp)
        )
        Text(
            text = tab.label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 10.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            ),
            color = tint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private fun navTabIcon(tabId: String, selected: Boolean): ImageVector = when (tabId) {
    ApexCapCutNav.TAB_EDIT -> if (selected) Icons.Rounded.MovieCreation else Icons.Outlined.MovieCreation
    ApexCapCutNav.TAB_TEMPLATES -> if (selected) Icons.Rounded.GridView else Icons.Outlined.GridView
    ApexCapCutNav.TAB_AI_LAB -> if (selected) Icons.Rounded.AutoAwesome else Icons.Outlined.AutoAwesome
    ApexCapCutNav.TAB_LIBRARY -> if (selected) Icons.Rounded.Folder else Icons.Outlined.FolderOpen
    ApexCapCutNav.TAB_ME -> if (selected) Icons.Rounded.Person else Icons.Outlined.PersonOutline
    else -> Icons.Outlined.MovieCreation
}
