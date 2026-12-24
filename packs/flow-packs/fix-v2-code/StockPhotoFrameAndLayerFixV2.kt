package com.apex.editor.ui.v2

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

data class StockPhotoLayerV2(
val id: String,
val title: String,
val imageRes: Int,
val startMs: Long,
val durationMs: Long,
val trackIndex: Int = 2
)

@Composable
fun StockPhotoFrameAndLayerFixV2(
stockImageRes: Int = android.R.drawable.ic_menu_gallery,
modifier: Modifier = Modifier
) {
val timelineLayers = remember { mutableStateListOf<StockPhotoLayerV2>() }
var isStockAdded by remember { mutableStateOf(false) }
Column(modifier = modifier.fillMaxWidth().background(ApexColorsV2.ScreenBackgroundBrush).padding(horizontal = ApexDimensV2.ScreenHorizontalPadding, vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
BoxWithConstraints(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
val previewWidth = (maxWidth * 0.72f).coerceAtMost(280.dp)
Box(modifier = Modifier.width(previewWidth).aspectRatio(9f / 16f).clip(RoundedCornerShape(ApexDimensV2.PreviewRadius)).background(Color.Black).border(1.5.dp, ApexColorsV2.GlassBorderStrong, RoundedCornerShape(ApexDimensV2.PreviewRadius))) {
Box(modifier = Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF1E293B), Color(0xFF0F172A)))))
if (isStockAdded) {
Image(painter = painterResource(id = stockImageRes), contentDescription = "Stock Photo Layer", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(ApexDimensV2.PreviewRadius)))
Text(text = "Stock Photo Layer", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = ApexColorsV2.TextPrimary, modifier = Modifier.align(Alignment.TopStart).padding(10.dp).clip(RoundedCornerShape(8.dp)).background(Color(0x88000000)).padding(horizontal = 8.dp, vertical = 4.dp))
} else {
Text(text = "9:16 Preview", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = ApexColorsV2.TextMuted, modifier = Modifier.align(Alignment.Center))
}
}
}
Spacer(modifier = Modifier.height(14.dp))
Box(modifier = Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(14.dp)).background(ApexColorsV2.PrimaryAccentBrush).clickable {
if (!isStockAdded) {
timelineLayers.add(StockPhotoLayerV2(id = "stock_${timelineLayers.size + 1}", title = "Stock Photo", imageRes = stockImageRes, startMs = 6500L, durationMs = 3500L, trackIndex = 2))
isStockAdded = true
}
}, contentAlignment = Alignment.Center) {
Text(text = if (isStockAdded) "Stock Photo Added to Timeline" else "Add Stock Photo as Layer", fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = ApexColorsV2.TextOnAccent)
}
Spacer(modifier = Modifier.height(14.dp))
ApexGlassPanelV2(modifier = Modifier.fillMaxWidth(), cornerRadius = ApexDimensV2.CardRadius) {
Column(modifier = Modifier.padding(12.dp)) {
Text(text = "Timeline Layers", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = ApexColorsV2.TextPrimary)
Spacer(modifier = Modifier.height(10.dp))
Box(modifier = Modifier.fillMaxWidth().height(ApexDimensV2.TimelineTrackHeight).clip(RoundedCornerShape(10.dp)).background(ApexColorsV2.GlassSurface).border(1.dp, ApexColorsV2.GlassBorderSubtle, RoundedCornerShape(10.dp)).padding(4.dp)) {
if (timelineLayers.isEmpty()) {
Text(text = "No overlay layer yet", fontSize = 11.sp, color = ApexColorsV2.TextMuted, modifier = Modifier.align(Alignment.Center))
} else {
Row(modifier = Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
timelineLayers.forEach { layer ->
Box(modifier = Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(8.dp)).background(ApexColorsV2.OverlayTrackBrush).border(1.dp, ApexColorsV2.GlassBorderStrong, RoundedCornerShape(8.dp)).padding(horizontal = 10.dp), contentAlignment = Alignment.CenterStart) {
Text(text = "${layer.title} • ${(layer.durationMs / 1000f)}s", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = ApexColorsV2.TextOnAccent, maxLines = 1)
}
}
}
}
}
}
}
}
}

@Preview(showBackground = true, backgroundColor = 0xFF04050A, widthDp = 390, heightDp = 844)
@Composable
private fun StockPhotoFrameAndLayerFixV2Preview() {
ApexThemeV2 {
Box(modifier = Modifier.fillMaxSize().background(ApexColorsV2.ScreenBackgroundBrush)) {
StockPhotoFrameAndLayerFixV2()
}
}
}
