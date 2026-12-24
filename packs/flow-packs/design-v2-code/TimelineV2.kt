package com.apex.editor.ui.v2

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material.icons.filled.GraphicEq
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

data class TimelineClipItemV2(
    val id: String,
    val title: String,
    val durationLabel: String,
    val widthDp: Dp
)

@Composable
fun TimelineV2(
    modifier: Modifier = Modifier,
    onClipSelected: (String) -> Unit = {},
    onTransitionClick: () -> Unit = {}
) {
    var selectedClipId by remember { mutableStateOf("vid_1") }
    val scrollState = rememberScrollState()

    val videoClips = remember {
        listOf(
            TimelineClipItemV2("vid_1", "Intro_01.mp4", "4.0s", 164.dp),
            TimelineClipItemV2("vid_2", "Sunset_02.mp4", "5.5s", 210.dp),
            TimelineClipItemV2("vid_3", "Outro_03.mp4", "2.5s", 120.dp)
        )
    }

    ApexGlassPanelV2(
        modifier = modifier
            .fillMaxWidth()
            .height(268.dp),
        cornerRadius = ApexDimensV2.PanelRadius
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            // Scrollable Tracks Under Fixed Center Playhead
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .horizontalScroll(scrollState)
                    .padding(horizontal = 160.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Time Ruler
                Row(
                    modifier = Modifier.height(20.dp),
                    horizontalArrangement = Arrangement.spacedBy(48.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    listOf("00:00", "00:02", "00:04", "00:06", "00:08", "00:10", "00:12").forEach { tick ->
                        Text(
                            text = tick,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = ApexColorsV2.TextMuted
                        )
                    }
                }

                // 1. Main Video Lane (56.dp)
                Row(
                    modifier = Modifier.height(56.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    videoClips.forEachIndexed { index, clip ->
                        val isSelected = clip.id == selectedClipId
                        TimelineClipBoxV2(
                            title = clip.title,
                            duration = clip.durationLabel,
                            width = clip.widthDp,
                            height = 56.dp,
                            cornerRadius = 12.dp,
                            brush = ApexColorsV2.VideoClipBrush,
                            isSelected = isSelected,
                            showTrimHandles = isSelected,
                            onClick = {
                                selectedClipId = clip.id
                                onClipSelected(clip.id)
                            }
                        )
                        if (index < videoClips.lastIndex) {
                            Box(
                                modifier = Modifier
                                    .padding(horizontal = 4.dp)
                                    .size(26.dp)
                                    .clip(CircleShape)
                                    .background(Color(0x24FFFFFF))
                                    .border(1.dp, ApexColorsV2.CyanAccent, CircleShape)
                                    .clickable { onTransitionClick() },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CompareArrows,
                                    contentDescription = "Transition",
                                    tint = ApexColorsV2.TextPrimary,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    }
                }

                // 2. Overlay Lane (38.dp)
                Row(modifier = Modifier.height(38.dp)) {
                    Spacer(modifier = Modifier.width(44.dp))
                    TimelineClipBoxV2(
                        title = "Sparkle_Overlay",
                        duration = "3.2s",
                        width = 148.dp,
                        height = 38.dp,
                        cornerRadius = 10.dp,
                        brush = ApexColorsV2.OverlayClipBrush,
                        isSelected = selectedClipId == "ovl_1",
                        showTrimHandles = selectedClipId == "ovl_1",
                        onClick = {
                            selectedClipId = "ovl_1"
                            onClipSelected("ovl_1")
                        }
                    )
                }

                // 3. Text Lane (34.dp)
                Row(modifier = Modifier.height(34.dp)) {
                    Spacer(modifier = Modifier.width(20.dp))
                    TimelineClipBoxV2(
                        title = "Happy Anniversary",
                        duration = "4.5s",
                        width = 186.dp,
                        height = 34.dp,
                        cornerRadius = 10.dp,
                        brush = ApexColorsV2.TextClipBrush,
                        isSelected = selectedClipId == "txt_1",
                        showTrimHandles = selectedClipId == "txt_1",
                        onClick = {
                            selectedClipId = "txt_1"
                            onClipSelected("txt_1")
                        }
                    )
                }

                // 4. Audio Lane (38.dp)
                Row(modifier = Modifier.height(38.dp)) {
                    Box(
                        modifier = Modifier
                            .width(340.dp)
                            .height(38.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(ApexColorsV2.AudioClipBrush)
                            .border(
                                width = if (selectedClipId == "aud_1") 2.dp else 1.dp,
                                color = if (selectedClipId == "aud_1") ApexColorsV2.CyanAccent else ApexColorsV2.GlassBorderSubtle,
                                shape = RoundedCornerShape(10.dp)
                            )
                            .clickable {
                                selectedClipId = "aud_1"
                                onClipSelected("aud_1")
                            }
                            .padding(horizontal = 10.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.GraphicEq,
                                contentDescription = "Audio",
                                tint = ApexColorsV2.TextPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "LoFi_Romantic_Beat.mp3 • 12.0s",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = ApexColorsV2.TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // Fixed Center Playhead Line (50%)
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .fillMaxHeight(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 12.dp, height = 14.dp)
                        .clip(RoundedCornerShape(bottomStart = 6.dp, bottomEnd = 6.dp))
                        .background(ApexColorsV2.CyanAccent)
                )
                Box(
                    modifier = Modifier
                        .width(2.5.dp)
                        .weight(1f)
                        .shadow(
                            elevation = 8.dp,
                            ambientColor = ApexColorsV2.CyanAccent,
                            spotColor = ApexColorsV2.CyanAccent
                        )
                        .background(ApexColorsV2.CyanAccent)
                )
            }
        }
    }
}

@Composable
private fun TimelineClipBoxV2(
    title: String,
    duration: String,
    width: Dp,
    height: Dp,
    cornerRadius: Dp,
    brush: Brush,
    isSelected: Boolean,
    showTrimHandles: Boolean,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(cornerRadius)
    Row(
        modifier = Modifier
            .width(width)
            .height(height)
            .shadow(
                elevation = if (isSelected) 12.dp else 4.dp,
                shape = shape,
                ambientColor = if (isSelected) ApexColorsV2.CyanAccent else Color.Black,
                spotColor = if (isSelected) ApexColorsV2.CyanAccent else Color.Black
            )
            .clip(shape)
            .background(brush)
            .border(
                BorderStroke(
                    width = if (isSelected) 2.dp else 1.dp,
                    color = if (isSelected) ApexColorsV2.CyanAccent else ApexColorsV2.GlassBorderSubtle
                ),
                shape
            )
            .clickable { onClick() },
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (showTrimHandles) {
            Box(
                modifier = Modifier
                    .width(8.dp)
                    .fillMaxHeight()
                    .background(ApexColorsV2.TextPrimary)
            )
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 8.dp),
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = title,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = ApexColorsV2.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = duration,
                fontSize = 9.sp,
                fontWeight = FontWeight.Medium,
                color = ApexColorsV2.TextSecondary
            )
        }
        if (showTrimHandles) {
            Box(
                modifier = Modifier
                    .width(8.dp)
                    .fillMaxHeight()
                    .background(ApexColorsV2.TextPrimary)
            )
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF04050A, widthDp = 390)
@Composable
private fun TimelineV2Preview() {
    ApexThemeV2 {
        Box(
            modifier = Modifier
                .background(ApexColorsV2.ScreenBackgroundBrush)
                .padding(12.dp)
        ) {
            TimelineV2()
        }
    }
}
