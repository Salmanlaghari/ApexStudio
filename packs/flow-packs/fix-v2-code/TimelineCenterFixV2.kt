package com.apex.editor.ui.v2

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

data class TimelineTrackClipV2(
val id: String,
val title: String,
val startMs: Long,
val durationMs: Long,
val trackIndex: Int
)

@Composable
fun TimelineCenterFixV2(
clips: List<TimelineTrackClipV2> = remember {
listOf(
TimelineTrackClipV2("v1", "Main Video Clip.mp4", 0L, 12000L, 0),
TimelineTrackClipV2("a1", "Voiceover.mp3", 0L, 12000L, 1),
TimelineTrackClipV2("t1", "Title Text", 2000L, 4000L, 2),
TimelineTrackClipV2("s1", "Stock Photo", 6500L, 3500L, 2)
)
},
playheadMs: Long = 0L,
totalDurationMs: Long = 12000L,
pxPerSecond: Float = 64f,
modifier: Modifier = Modifier
) {
val scrollState = rememberScrollState()
val density = LocalDensity.current
val trackHeaderWidth = ApexDimensV2.TrackHeaderWidth
val rulerHeight = ApexDimensV2.TimelineRulerHeight
val trackHeight = ApexDimensV2.TimelineTrackHeight
val trackSpacing = ApexDimensV2.TimelineTrackSpacing
val trackCount = 3
val contentWidthDp = with(density) { ((totalDurationMs / 1000f) * pxPerSecond).toDp() }
LaunchedEffect(playheadMs) {
if (playheadMs == 0L && scrollState.value != 0) scrollState.scrollTo(0)
}
BoxWithConstraints(
modifier = modifier.fillMaxWidth().height(rulerHeight + (trackHeight * trackCount) + (trackSpacing * (trackCount - 1)) + 16.dp).background(ApexColorsV2.TimelineBackground)
) {
val viewportWidth = maxWidth
val centerSpacerWidth = ((viewportWidth - trackHeaderWidth) / 2).coerceAtLeast(0.dp)
Row(modifier = Modifier.fillMaxSize()) {
Column(modifier = Modifier.width(trackHeaderWidth).fillMaxHeight().background(ApexColorsV2.GlassSurfaceDense).border(1.dp, ApexColorsV2.GlassBorderSubtle)) {
Box(modifier = Modifier.fillMaxWidth().height(rulerHeight))
repeat(trackCount) { index ->
Box(modifier = Modifier.fillMaxWidth().height(trackHeight).padding(horizontal = 6.dp), contentAlignment = Alignment.CenterStart) {
Text(text = when (index) { 0 -> "VIDEO"; 1 -> "AUDIO"; else -> "OVERLAY" }, fontSize = 9.sp, fontWeight = FontWeight.ExtraBold, color = ApexColorsV2.TextSecondary)
}
if (index < trackCount - 1) Spacer(modifier = Modifier.height(trackSpacing))
}
}
Box(modifier = Modifier.weight(1f).fillMaxHeight().horizontalScroll(scrollState)) {
Row(modifier = Modifier.fillMaxHeight()) {
Spacer(modifier = Modifier.width(centerSpacerWidth))
Box(modifier = Modifier.width(contentWidthDp).fillMaxHeight()) {
Column(modifier = Modifier.fillMaxSize()) {
Box(modifier = Modifier.fillMaxWidth().height(rulerHeight)) {
val seconds = (totalDurationMs / 1000f).toInt()
repeat(seconds + 1) { sec ->
val xOffset = with(density) { (sec * pxPerSecond).toDp() }
Column(modifier = Modifier.offset(x = xOffset).width(32.dp), horizontalAlignment = Alignment.Start) {
Text(text = "${sec}s", fontSize = 9.sp, fontWeight = FontWeight.SemiBold, color = ApexColorsV2.TextMuted)
Box(modifier = Modifier.width(1.dp).height(6.dp).background(ApexColorsV2.GlassBorderStrong))
}
}
}
repeat(trackCount) { trackIdx ->
Box(modifier = Modifier.fillMaxWidth().height(trackHeight).clip(RoundedCornerShape(10.dp)).background(ApexColorsV2.GlassSurface).border(1.dp, ApexColorsV2.GlassBorderSubtle, RoundedCornerShape(10.dp))) {
clips.filter { it.trackIndex == trackIdx }.forEach { clip ->
val clipStartDp = with(density) { ((clip.startMs / 1000f) * pxPerSecond).toDp() }
val clipWidthDp = with(density) { ((clip.durationMs / 1000f) * pxPerSecond).toDp() }
Box(modifier = Modifier.offset(x = clipStartDp).width(clipWidthDp).fillMaxHeight().padding(vertical = 3.dp).clip(RoundedCornerShape(8.dp)).background(when (trackIdx) { 0 -> ApexColorsV2.VideoTrackBrush; 1 -> ApexColorsV2.AudioTrackBrush; else -> ApexColorsV2.OverlayTrackBrush }).border(1.dp, ApexColorsV2.GlassBorderStrong, RoundedCornerShape(8.dp)).padding(horizontal = 8.dp), contentAlignment = Alignment.CenterStart) {
Text(text = clip.title, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = ApexColorsV2.TextOnAccent, maxLines = 1)
}
}
}
if (trackIdx < trackCount - 1) Spacer(modifier = Modifier.height(trackSpacing))
}
}
}
Spacer(modifier = Modifier.width(centerSpacerWidth))
}
}
}
val playheadScreenX = trackHeaderWidth + centerSpacerWidth + with(density) { (((playheadMs / 1000f) * pxPerSecond) - scrollState.value).toDp() }
Box(modifier = Modifier.offset(x = playheadScreenX).width(2.dp).fillMaxHeight().background(ApexColorsV2.PlayheadColor))
Box(modifier = Modifier.offset(x = playheadScreenX - 6.dp, y = 2.dp).size(14.dp).clip(CircleShape).background(ApexColorsV2.PlayheadColor).border(2.dp, ApexColorsV2.TextPrimary, CircleShape))
}
}

@Preview(showBackground = true, backgroundColor = 0xFF04050A, widthDp = 390, heightDp = 320)
@Composable
private fun TimelineCenterFixV2Preview() {
ApexThemeV2 {
Box(modifier = Modifier.fillMaxWidth().background(ApexColorsV2.ScreenBackground)) {
TimelineCenterFixV2(playheadMs = 0L)
}
}
}
