package com.apexstudio.app.studio.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.MovieCreation
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apexstudio.app.studio.state.StudioTab
import com.apexstudio.app.studio.theme.DisplayFontFamily
import com.apexstudio.app.studio.theme.StudioColors

/**
 * Shared top navigation bar across all 3 screens:
 * ApexStudio logo | Video Editor · Export · Photo Edit tabs | Export CTA button.
 * Adapts cleanly between wide desktop/tablet and compact phone widths with zero overlap.
 */
@Composable
fun StudioTopBar(
    activeTab: StudioTab,
    onTabSelected: (StudioTab) -> Unit,
    onExportClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .background(StudioColors.Panel)
    ) {
        val compact = maxWidth < 600.dp

        Column(modifier = Modifier.fillMaxWidth()) {
            if (compact) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    ApexBrandLogo()
                    ExportCtaButton(onClick = onExportClick)
                }
                StudioTabRow(
                    activeTab = activeTab,
                    onTabSelected = onTabSelected,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                )
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    ApexBrandLogo()
                    StudioTabRow(
                        activeTab = activeTab,
                        onTabSelected = onTabSelected,
                    )
                    ExportCtaButton(onClick = onExportClick)
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(StudioColors.Border)
            )
        }
    }
}

@Composable
private fun ApexBrandLogo() {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp),
        modifier = Modifier.semantics { contentDescription = "ApexStudio logo" },
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(StudioColors.AccentGradientDiagonal),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.PlayArrow,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(20.dp),
            )
        }
        Text(
            text = "ApexStudio",
            fontFamily = DisplayFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 18.sp,
            color = StudioColors.TextPrimary,
            maxLines = 1,
        )
    }
}

@Composable
private fun StudioTabRow(
    activeTab: StudioTab,
    onTabSelected: (StudioTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(StudioColors.InputBg)
            .border(1.dp, StudioColors.Border, RoundedCornerShape(12.dp))
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StudioTab.entries.forEach { tab ->
            val selected = tab == activeTab
            val icon = when (tab) {
                StudioTab.VIDEO_EDITOR -> Icons.Rounded.MovieCreation
                StudioTab.EXPORT -> Icons.Rounded.FileUpload
                StudioTab.PHOTO_EDIT -> Icons.Rounded.PhotoLibrary
            }
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(9.dp))
                    .then(
                        if (selected) Modifier.background(StudioColors.AccentGradient)
                        else Modifier.background(Color.Transparent)
                    )
                    .clickable { onTabSelected(tab) }
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .testTag("nav_tab_${tab.name.lowercase()}"),
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (selected) StudioColors.Background else StudioColors.TextSecondary,
                        modifier = Modifier.size(15.dp),
                    )
                    Text(
                        text = tab.label,
                        fontFamily = DisplayFontFamily,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        fontSize = 12.sp,
                        color = if (selected) StudioColors.Background else StudioColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun ExportCtaButton(onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(10.dp))
            .background(StudioColors.AccentGradient)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 9.dp)
            .testTag("top_export_button"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            imageVector = Icons.Rounded.FileUpload,
            contentDescription = "Open export screen",
            tint = StudioColors.Background,
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = "Export",
            fontFamily = DisplayFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 12.5.sp,
            color = StudioColors.Background,
            maxLines = 1,
        )
    }
}
