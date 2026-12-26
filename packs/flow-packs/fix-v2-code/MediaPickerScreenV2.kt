package com.apex.editor.ui.v2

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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

data class PickerMediaItemV2(
val id: String,
val title: String,
val duration: String,
val isVideo: Boolean
)

private val SamplePickerItemsV2 = List(12) { index ->
PickerMediaItemV2(
id = "media_$index",
title = if (index % 3 == 0) "Photo_$index.jpg" else "Clip_$index.mp4",
duration = if (index % 3 == 0) "Photo" else "00:0${(index % 5) + 3}",
isVideo = index % 3 != 0
)
}

@Composable
fun MediaPickerScreenV2(
onBackClick: () -> Unit = {},
onAddSelected: (List<String>) -> Unit = {}
) {
val selectedIds = remember { mutableStateListOf("media_0", "media_1") }
Box(
modifier = Modifier.fillMaxSize().background(ApexColorsV2.ScreenBackgroundBrush)
) {
Column(modifier = Modifier.fillMaxSize()) {
Row(
modifier = Modifier.fillMaxWidth().height(ApexDimensV2.TopBarHeight).padding(horizontal = ApexDimensV2.ScreenHorizontalPadding),
verticalAlignment = Alignment.CenterVertically,
horizontalArrangement = Arrangement.SpaceBetween
) {
Row(verticalAlignment = Alignment.CenterVertically) {
Box(
modifier = Modifier.size(38.dp).clip(CircleShape).background(ApexColorsV2.GlassSurface).border(1.dp, ApexColorsV2.GlassBorderSubtle, CircleShape).clickable { onBackClick() },
contentAlignment = Alignment.Center
) {
Icon(imageVector = Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = ApexColorsV2.TextPrimary, modifier = Modifier.size(18.dp))
}
Spacer(modifier = Modifier.width(12.dp))
Text(text = "Select Media", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = ApexColorsV2.TextPrimary)
}
Text(text = "${selectedIds.size} selected", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = ApexColorsV2.CyanAccent)
}
LazyVerticalGrid(
columns = GridCells.Fixed(3),
modifier = Modifier.weight(1f).fillMaxWidth(),
contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 96.dp),
horizontalArrangement = Arrangement.spacedBy(8.dp),
verticalArrangement = Arrangement.spacedBy(8.dp)
) {
items(SamplePickerItemsV2, key = { it.id }) { item ->
val isSelected = selectedIds.contains(item.id)
val orderIndex = selectedIds.indexOf(item.id) + 1
Box(
modifier = Modifier.aspectRatio(1f).clip(RoundedCornerShape(14.dp)).background(Brush.linearGradient(listOf(Color(0xFF1E293B), Color(0xFF0F172A)))).border(BorderStroke(width = if (isSelected) 2.dp else 1.dp, color = if (isSelected) ApexColorsV2.CyanAccent else ApexColorsV2.GlassBorderSubtle), RoundedCornerShape(14.dp)).clickable { if (isSelected) selectedIds.remove(item.id) else selectedIds.add(item.id) }.padding(8.dp)
) {
Box(
modifier = Modifier.align(Alignment.TopEnd).size(24.dp).clip(CircleShape).background(if (isSelected) ApexColorsV2.CyanAccent else Color(0x66000000)).border(1.dp, ApexColorsV2.TextPrimary, CircleShape),
contentAlignment = Alignment.Center
) {
if (isSelected) {
Text(text = "$orderIndex", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = ApexColorsV2.TextOnAccent)
}
}
Text(text = item.duration, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = ApexColorsV2.TextPrimary, modifier = Modifier.align(Alignment.BottomStart).clip(RoundedCornerShape(6.dp)).background(Color(0x88000000)).padding(horizontal = 6.dp, vertical = 2.dp))
}
}
}
}
ApexGlassPanelV2(
modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp).height(64.dp),
cornerRadius = 20.dp,
backgroundColor = ApexColorsV2.GlassSurfaceDense
) {
Row(
modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp),
verticalAlignment = Alignment.CenterVertically,
horizontalArrangement = Arrangement.SpaceBetween
) {
Text(text = if (selectedIds.isEmpty()) "Tap items to select" else "${selectedIds.size} item(s) ready", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = ApexColorsV2.TextSecondary)
val enabled = selectedIds.isNotEmpty()
Box(
modifier = Modifier.height(42.dp).shadow(elevation = if (enabled) 12.dp else 0.dp, shape = RoundedCornerShape(14.dp), ambientColor = ApexColorsV2.CyanAccent, spotColor = ApexColorsV2.CyanAccent).clip(RoundedCornerShape(14.dp)).background(if (enabled) ApexColorsV2.PrimaryAccentBrush else Brush.linearGradient(listOf(Color(0xFF1E293B), Color(0xFF1E293B)))).clickable(enabled = enabled) { onAddSelected(selectedIds.toList()) }.padding(horizontal = 18.dp),
contentAlignment = Alignment.Center
) {
Row(verticalAlignment = Alignment.CenterVertically) {
Icon(imageVector = if (enabled) Icons.Default.Add else Icons.Default.Check, contentDescription = "Add", tint = if (enabled) ApexColorsV2.TextOnAccent else ApexColorsV2.TextDisabled, modifier = Modifier.size(18.dp))
Spacer(modifier = Modifier.width(6.dp))
Text(text = "Add (${selectedIds.size})", fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = if (enabled) ApexColorsV2.TextOnAccent else ApexColorsV2.TextDisabled)
}
}
}
}
}
}

@Preview(showBackground = true, backgroundColor = 0xFF04050A, widthDp = 390, heightDp = 844)
@Composable
private fun MediaPickerScreenV2Preview() {
ApexThemeV2 {
MediaPickerScreenV2()
}
}
