package com.apex.editor.ui.v2

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

data class VideoFilterPresetV2(
val id: String,
val name: String,
val previewTopColor: Color,
val previewBottomColor: Color,
val saturation: Float,
val contrast: Float,
val warmth: Float
)

private val FilterPresetsV2 = listOf(
VideoFilterPresetV2("none", "Original", Color(0xFF334155), Color(0xFF0F172A), 1f, 1f, 0f),
VideoFilterPresetV2("cinema", "Cinema", Color(0xFF0E7490), Color(0xFF1E1B4B), 1.15f, 1.18f, -0.08f),
VideoFilterPresetV2("golden", "Golden", Color(0xFFD97706), Color(0xFF78350F), 1.25f, 1.08f, 0.16f),
VideoFilterPresetV2("neon", "Neon", Color(0xFF7C3AED), Color(0xFFDB2777), 1.45f, 1.22f, -0.05f),
VideoFilterPresetV2("mono", "Noir B&W", Color(0xFF64748B), Color(0xFF0F172A), 0f, 1.30f, 0f)
)

private fun buildFilterColorMatrix(preset: VideoFilterPresetV2, intensity: Float): ColorMatrix {
val sat = 1f + (preset.saturation - 1f) * intensity
val matrix = ColorMatrix().apply { setToSaturation(sat) }
val c = 1f + (preset.contrast - 1f) * intensity
val t = (1f - c) * 128f
val w = preset.warmth * intensity * 40f
val contrastMatrix = ColorMatrix(floatArrayOf(c, 0f, 0f, 0f, t + w, 0f, c, 0f, 0f, t, 0f, 0f, c, 0f, t - w, 0f, 0f, 0f, 1f, 0f))
matrix.timesAssign(contrastMatrix)
return matrix
}

@Composable
fun FiltersSheetFixV2(onApplyFilter: (filterId: String, intensity: Float) -> Unit = { _, _ -> }) {
var selectedFilter by remember { mutableStateOf(FilterPresetsV2[1]) }
var intensity by remember { mutableFloatStateOf(0.85f) }
val activeColorMatrix = remember(selectedFilter, intensity) { buildFilterColorMatrix(selectedFilter, intensity) }
Column(modifier = Modifier.fillMaxSize().background(ApexColorsV2.ScreenBackgroundBrush).padding(top = 12.dp)) {
Box(modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), contentAlignment = Alignment.Center) {
val previewShape = RoundedCornerShape(ApexDimensV2.PreviewRadius)
Box(modifier = Modifier.aspectRatio(9f / 16f).clip(previewShape).border(BorderStroke(1.dp, ApexColorsV2.GlassBorderBright), previewShape)) {
FilterThumbnailGraphicV2(topColor = Color(0xFF1D4ED8), bottomColor = Color(0xFF0F172A), colorFilter = ColorFilter.colorMatrix(activeColorMatrix), modifier = Modifier.fillMaxSize())
Text(text = "${selectedFilter.name} • ${(intensity * 100).roundToInt()}%", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = ApexColorsV2.TextPrimary, modifier = Modifier.align(Alignment.TopCenter).padding(top = 12.dp).clip(RoundedCornerShape(8.dp)).background(Color(0x88000000)).padding(horizontal = 10.dp, vertical = 4.dp))
}
}
val sheetShape = RoundedCornerShape(topStart = ApexDimensV2.SheetTopRadius, topEnd = ApexDimensV2.SheetTopRadius)
Column(modifier = Modifier.fillMaxWidth().clip(sheetShape).background(ApexColorsV2.GlassSurfaceDense).border(BorderStroke(1.dp, ApexColorsV2.GlassBorderBright), sheetShape).padding(vertical = 14.dp)) {
Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
Text(text = "Filters", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = ApexColorsV2.TextPrimary)
Text(text = "Apply", fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = ApexColorsV2.CyanAccent, modifier = Modifier.clickable { onApplyFilter(selectedFilter.id, intensity) })
}
Spacer(modifier = Modifier.height(12.dp))
LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
items(FilterPresetsV2, key = { it.id }) { preset ->
val isSelected = preset.id == selectedFilter.id
val thumbMatrix = remember(preset) { buildFilterColorMatrix(preset, 1f) }
Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable { selectedFilter = preset }) {
Box(modifier = Modifier.width(64.dp).height(82.dp).clip(RoundedCornerShape(12.dp)).border(BorderStroke(width = if (isSelected) 2.dp else 1.dp, color = if (isSelected) ApexColorsV2.CyanAccent else ApexColorsV2.GlassBorderSubtle), RoundedCornerShape(12.dp))) {
FilterThumbnailGraphicV2(topColor = preset.previewTopColor, bottomColor = preset.previewBottomColor, colorFilter = ColorFilter.colorMatrix(thumbMatrix), modifier = Modifier.fillMaxSize())
}
Spacer(modifier = Modifier.height(6.dp))
Text(text = preset.name, fontSize = 11.sp, fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium, color = if (isSelected) ApexColorsV2.CyanAccent else ApexColorsV2.TextSecondary)
}
}
}
Spacer(modifier = Modifier.height(10.dp))
Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
Text(text = "Intensity", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = ApexColorsV2.TextSecondary)
Spacer(modifier = Modifier.width(12.dp))
Slider(value = intensity, onValueChange = { intensity = it }, valueRange = 0f..1f, modifier = Modifier.weight(1f), colors = SliderDefaults.colors(thumbColor = ApexColorsV2.TextPrimary, activeTrackColor = ApexColorsV2.CyanAccent, inactiveTrackColor = Color(0xFF1E2438)))
}
}
}
}

@Composable
private fun FilterThumbnailGraphicV2(topColor: Color, bottomColor: Color, colorFilter: ColorFilter, modifier: Modifier = Modifier) {
Canvas(modifier = modifier) {
drawRect(brush = Brush.verticalGradient(listOf(topColor, bottomColor)), colorFilter = colorFilter)
drawCircle(color = Color(0x66FFFFFF), radius = size.minDimension * 0.24f, center = Offset(size.width * 0.65f, size.height * 0.32f), colorFilter = colorFilter)
}
}

@Preview(showBackground = true, backgroundColor = 0xFF04050A, widthDp = 390, heightDp = 844)
@Composable
private fun FiltersSheetFixV2Preview() {
ApexThemeV2 { FiltersSheetFixV2() }
}
