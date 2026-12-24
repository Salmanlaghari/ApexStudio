package com.apex.editor.ui.v2

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

data class ToolbarToolItemV2(
    val id: String,
    val label: String,
    val icon: ImageVector
)

private val DefaultToolbarItemsV2 = listOf(
    ToolbarToolItemV2("edit", "Edit", Icons.Default.ContentCut),
    ToolbarToolItemV2("audio", "Audio", Icons.Default.MusicNote),
    ToolbarToolItemV2("text", "Text", Icons.Default.TextFields),
    ToolbarToolItemV2("overlay", "Overlay", Icons.Default.Layers),
    ToolbarToolItemV2("effects", "Effects", Icons.Default.AutoAwesome),
    ToolbarToolItemV2("filters", "Filters", Icons.Default.Tune),
    ToolbarToolItemV2("adjust", "Adjust", Icons.Default.WbSunny)
)

@Composable
fun EditorScreenV2(
    projectTitle: String = "Anniversary 002",
    currentTimeText: String = "00:04.2",
    totalTimeText: String = "00:12.0",
    onBackClick: () -> Unit = {},
    onUndoClick: () -> Unit = {},
    onRedoClick: () -> Unit = {},
    onExportClick: () -> Unit = {},
    onToolSelected: (String) -> Unit = {}
) {
    var isPlaying by remember { mutableStateOf(false) }
    var selectedToolId by remember { mutableStateOf("edit") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ApexColorsV2.ScreenBackgroundBrush)
            .padding(top = 12.dp, bottom = 12.dp)
    ) {
        // 1. Top Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(ApexDimensV2.TopBarHeight)
                .padding(horizontal = ApexDimensV2.ScreenHorizontalPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(ApexColorsV2.GlassSurface)
                        .border(1.dp, ApexColorsV2.GlassBorderSubtle, CircleShape)
                        .clickable { onBackClick() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = ApexColorsV2.TextPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Text(
                    text = projectTitle,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    color = ApexColorsV2.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onUndoClick, modifier = Modifier.size(34.dp)) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Undo,
                        contentDescription = "Undo",
                        tint = ApexColorsV2.TextPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(onClick = onRedoClick, modifier = Modifier.size(34.dp)) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Redo,
                        contentDescription = "Redo",
                        tint = ApexColorsV2.TextDisabled,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .height(36.dp)
                        .shadow(
                            elevation = 14.dp,
                            shape = RoundedCornerShape(12.dp),
                            ambientColor = ApexColorsV2.CyanAccent,
                            spotColor = ApexColorsV2.CyanAccent
                        )
                        .clip(RoundedCornerShape(12.dp))
                        .background(ApexColorsV2.PrimaryAccentBrush)
                        .clickable { onExportClick() }
                        .padding(horizontal = 16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Export",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = ApexColorsV2.TextOnAccent
                    )
                }
            }
        }

        // 2. Centered 9:16 Preview Frame with Soft Ambient Glow
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .aspectRatio(9f / 16f)
                    .shadow(
                        elevation = 24.dp,
                        shape = RoundedCornerShape(ApexDimensV2.PreviewRadius),
                        ambientColor = ApexColorsV2.AmbientGlowCyan,
                        spotColor = ApexColorsV2.AmbientGlowCyan
                    )
                    .clip(RoundedCornerShape(ApexDimensV2.PreviewRadius))
                    .background(
                        Brush.verticalGradient(
                            listOf(Color(0xFF141B38), Color(0xFF090C1A))
                        )
                    )
                    .border(
                        BorderStroke(1.dp, ApexColorsV2.GlassBorderBright),
                        RoundedCornerShape(ApexDimensV2.PreviewRadius)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "9:16 Preview",
                    color = ApexColorsV2.TextMuted,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        // 3. Playback Controls
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(46.dp)
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = currentTimeText,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = ApexColorsV2.TextPrimary
                )
                Text(
                    text = " / $totalTimeText",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = ApexColorsV2.TextMuted
                )
            }

            Box(
                modifier = Modifier
                    .size(40.dp)
                    .shadow(
                        elevation = 10.dp,
                        shape = CircleShape,
                        ambientColor = ApexColorsV2.CyanAccent,
                        spotColor = ApexColorsV2.CyanAccent
                    )
                    .clip(CircleShape)
                    .background(ApexColorsV2.PrimaryAccentBrush)
                    .clickable { isPlaying = !isPlaying },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                    contentDescription = "Play/Pause",
                    tint = ApexColorsV2.TextOnAccent,
                    modifier = Modifier.size(20.dp)
                )
            }

            IconButton(onClick = {}, modifier = Modifier.size(34.dp)) {
                Icon(
                    imageVector = Icons.Default.Fullscreen,
                    contentDescription = "Fullscreen",
                    tint = ApexColorsV2.TextSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // 4. Compact Glass Timeline Preview Strip
        ApexGlassPanelV2(
            modifier = Modifier
                .fillMaxWidth()
                .height(112.dp)
                .padding(horizontal = 14.dp),
            cornerRadius = ApexDimensV2.PanelRadius
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.75f)
                            .height(42.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(ApexColorsV2.VideoClipBrush)
                            .border(1.5.dp, ApexColorsV2.CyanAccent, RoundedCornerShape(10.dp))
                            .padding(horizontal = 10.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        Text(
                            text = "Clip_01.mp4 • 6.0s",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = ApexColorsV2.TextPrimary
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.6f)
                            .height(30.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(ApexColorsV2.AudioClipBrush)
                            .padding(horizontal = 10.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        Text(
                            text = "Audio_Track • 12.0s",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = ApexColorsV2.TextPrimary
                        )
                    }
                }
                // Fixed Center Playhead (50%)
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .width(2.5.dp)
                        .height(112.dp)
                        .background(ApexColorsV2.CyanAccent)
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // 5. Floating Glass Bottom Toolbar
        ApexGlassPanelV2(
            modifier = Modifier
                .fillMaxWidth()
                .height(ApexDimensV2.FloatingToolbarHeight)
                .padding(horizontal = 14.dp),
            cornerRadius = ApexDimensV2.ToolbarRadius,
            backgroundColor = ApexColorsV2.GlassSurfaceDense
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                DefaultToolbarItemsV2.forEach { item ->
                    val isSelected = item.id == selectedToolId
                    Column(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                selectedToolId = item.id
                                onToolSelected(item.id)
                            }
                            .padding(horizontal = 6.dp, vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = item.icon,
                            contentDescription = item.label,
                            tint = if (isSelected) ApexColorsV2.CyanAccent else ApexColorsV2.TextSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = item.label,
                            fontSize = 10.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = if (isSelected) ApexColorsV2.CyanAccent else ApexColorsV2.TextSecondary
                        )
                    }
                }
            }
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF04050A, widthDp = 390, heightDp = 844)
@Composable
private fun EditorScreenV2Preview() {
    ApexThemeV2 {
        EditorScreenV2()
    }
}
