package com.apexstudio.app.ui.screens.capcutux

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
import androidx.compose.foundation.lazy.LazyRow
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
 * CapCut-style Home / Edit dashboard shell with hero CTAs (New video / Edit photo),
 * 3x3 quick tools grid, recent projects strip, and 5-tab bottom navigation bar.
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
    val colorScheme = MaterialTheme.colorScheme

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colorScheme.background)
            .statusBarsPadding()
            .testTag("capcut_home_screen")
    ) {
        // Header row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(ApexPalette.NeonCyan, ApexPalette.NeonPurple)
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = ApexPalette.BgDeep,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        text = "ApexStudio",
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.3).sp
                        ),
                        color = colorScheme.onBackground
                    )
                    Text(
                        text = "100% Free · No Watermark",
                        style = MaterialTheme.typography.labelSmall,
                        color = ApexPalette.NeonCyan
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(999.dp),
                color = ApexPalette.BgElevated,
                border = androidx.compose.foundation.BorderStroke(1.dp, ApexPalette.BorderGlass)
            ) {
                Text(
                    text = "Offline Studio",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = ApexPalette.TextSecondary,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            // Hero creation row: New video + Edit photo
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1.45f)
                            .height(112.dp)
                            .clip(RoundedCornerShape(22.dp))
                            .background(
                                Brush.linearGradient(
                                    listOf(ApexPalette.NeonCyan, ApexPalette.NeonPurple)
                                )
                            )
                            .clickable(onClick = onNewVideo)
                            .padding(16.dp)
                            .testTag("capcut_new_video_button")
                    ) {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(ApexPalette.BgDeep.copy(alpha = 0.22f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = "New video",
                                    tint = ApexPalette.BgDeep,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                            Column {
                                Text(
                                    text = "New video",
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.ExtraBold
                                    ),
                                    color = ApexPalette.BgDeep
                                )
                                Text(
                                    text = "Multi-track · 4K ready",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ApexPalette.BgDeep.copy(alpha = 0.78f)
                                )
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(112.dp)
                            .clip(RoundedCornerShape(22.dp))
                            .background(ApexPalette.BgElevated)
                            .border(1.dp, ApexPalette.BorderGlass, RoundedCornerShape(22.dp))
                            .clickable(onClick = onEditPhoto)
                            .padding(16.dp)
                            .testTag("capcut_edit_photo_button")
                    ) {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(ApexPalette.NeonCyan.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Image,
                                    contentDescription = "Edit photo",
                                    tint = ApexPalette.NeonCyan,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Column {
                                Text(
                                    text = "Edit photo",
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = colorScheme.onSurface
                                )
                                Text(
                                    text = "Enhance & crop",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ApexPalette.TextSecondary
                                )
                            }
                        }
                    }
                }
            }

            // 3x3 quick tools grid
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Quick tools",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = colorScheme.onBackground,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                    val rows = ApexCapCutNav.quickTools.chunked(3)
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        rows.forEach { rowTools ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                rowTools.forEach { tool ->
                                    QuickToolTile(
                                        tool = tool,
                                        onClick = { onTool(tool) },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                repeat(3 - rowTools.size) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }

            // Recent projects strip
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Recent projects",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = colorScheme.onBackground
                        )
                        Text(
                            text = if (recentProjects.isEmpty()) "0" else "${recentProjects.size}",
                            style = MaterialTheme.typography.labelMedium,
                            color = ApexPalette.TextSecondary
                        )
                    }

                    if (recentProjects.isEmpty()) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(18.dp),
                            color = ApexPalette.BgSurface,
                            border = androidx.compose.foundation.BorderStroke(1.dp, ApexPalette.BorderGlass)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(18.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(ApexPalette.BgElevated),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.FolderOpen,
                                        contentDescription = null,
                                        tint = ApexPalette.NeonCyan,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Start your first edit",
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontWeight = FontWeight.SemiBold
                                        ),
                                        color = colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Tap New video or pick a quick tool above.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = ApexPalette.TextSecondary
                                    )
                                }
                            }
                        }
                    } else {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            itemsIndexed(recentProjects) { index, name ->
                                RecentProjectCard(
                                    title = name,
                                    index = index,
                                    onClick = { onOpenProject(name) }
                                )
                            }
                        }
                    }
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
private fun QuickToolTile(
    tool: CapCutQuickTool,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .heightIn(min = 84.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag("capcut_tool_${tool.id}"),
        shape = RoundedCornerShape(16.dp),
        color = ApexPalette.BgSurface,
        border = androidx.compose.foundation.BorderStroke(1.dp, ApexPalette.BorderGlass)
    ) {
        Box(modifier = Modifier.padding(10.dp)) {
            if (tool.badge != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .clip(RoundedCornerShape(999.dp))
                        .background(
                            if (tool.badge.equals("New", ignoreCase = true)) {
                                ApexPalette.NeonPurple.copy(alpha = 0.25f)
                            } else {
                                ApexPalette.NeonCyan.copy(alpha = 0.18f)
                            }
                        )
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = tool.badge,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = if (tool.badge.equals("New", ignoreCase = true)) {
                            ApexPalette.NeonPurple
                        } else {
                            ApexPalette.NeonCyan
                        }
                    )
                }
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Spacer(modifier = Modifier.height(4.dp))
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(ApexPalette.BgElevated),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = quickToolIcon(tool.id),
                        contentDescription = tool.label,
                        tint = ApexPalette.NeonCyan,
                        modifier = Modifier.size(19.dp)
                    )
                }
                Text(
                    text = tool.label,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
private fun RecentProjectCard(
    title: String,
    index: Int,
    onClick: () -> Unit
) {
    val gradients = listOf(
        listOf(ApexPalette.NeonPurpleGlow, ApexPalette.BgElevated),
        listOf(ApexPalette.NeonCyanGlow.copy(alpha = 0.65f), ApexPalette.BgElevated),
        listOf(ApexPalette.NeonPink.copy(alpha = 0.55f), ApexPalette.BgElevated)
    )
    val bg = gradients[index % gradients.size]

    Column(
        modifier = Modifier
            .width(126.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(ApexPalette.BgSurface)
            .border(1.dp, ApexPalette.BorderGlass, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag("capcut_recent_project_$index")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(78.dp)
                .background(Brush.linearGradient(bg)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.PlayArrow,
                contentDescription = null,
                tint = ApexPalette.TextPrimary.copy(alpha = 0.85f),
                modifier = Modifier.size(26.dp)
            )
        }
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "Tap to continue",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = ApexPalette.TextSecondary,
                maxLines = 1
            )
        }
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

/** Shared 5-tab CapCut-style bottom navigation bar with proper navigation-bar insets. */
@Composable
fun CapCutStyleBottomNavBar(
    selectedTab: String,
    onSelectTab: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = ApexPalette.BgDeep,
        tonalElevation = 4.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .border(width = 0.5.dp, color = ApexPalette.Divider)
                .windowInsetsPadding(WindowInsets.navigationBars)
        ) {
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
    val tint = if (selected) ApexPalette.NeonCyan else ApexPalette.TextSecondary
    Column(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp)
            .testTag("capcut_nav_${tab.id}"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(999.dp))
                .background(if (selected) ApexPalette.NeonCyan.copy(alpha = 0.14f) else Color.Transparent)
                .padding(horizontal = 14.dp, vertical = 4.dp),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = navTabIcon(tab.id, selected),
                contentDescription = tab.label,
                tint = tint,
                modifier = Modifier.size(22.dp)
            )
        }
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
