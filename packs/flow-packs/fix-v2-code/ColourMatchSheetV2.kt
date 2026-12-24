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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Colorize
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

data class ColourMatchReferenceV2(
val id: String,
val title: String,
val swatchTop: Color,
val swatchBottom: Color,
val temperature: Float,
val tint: Float,
val brightness: Float,
val saturation: Float
)

private val SampleColourReferencesV2 = listOf(
ColourMatchReferenceV2("ref_1", "Sunset_Beach.jpg", Color(0xFFD97706), Color(0xFF7C2D12), 24f, 6f, 8f, 18f),
ColourMatchReferenceV2("ref_2", "Neon_City.mp4", Color(0xFF7C3AED), Color(0xFF00F0FF), -18f, 14f, -4f, 28f),
ColourMatchReferenceV2("ref_3", "Nordic_Film.jpg", Color(0xFF0284C7), Color(0xFF0F172A), -12f, -6f, 4f, -10f)
)

@Composable
fun ColourMatchToolButtonV2(isSelected: Boolean, onClick: () -> Unit) {
Column(modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable { onClick() }.padding(horizontal = 8.dp, vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
Icon(imageVector = Icons.Default.Colorize, contentDescription = "Colour Match", tint = if (isSelected) ApexColorsV2.CyanAccent else ApexColorsV2.TextSecondary, modifier = Modifier.size(20.dp))
Spacer(modifier = Modifier.height(3.dp))
Text(text = "Colour Match", fontSize = 10.sp, fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium, color = if (isSelected) ApexColorsV2.CyanAccent else ApexColorsV2.TextSecondary)
}
}

@Composable
fun ColourMatchSheetV2(
onApplyColourMatch: (referenceId: String, temperature: Float, tint: Float, brightness: Float, saturation: Float) -> Unit = { _, _, _, _, _ -> },
onResetClick: () -> Unit = {}
) {
var selectedRef by remember { mutableStateOf(SampleColourReferencesV2.first()) }
var matchStrength by remember { mutableFloatStateOf(0.85f) }
val matchedTemp = selectedRef.temperature * matchStrength
val matchedTint = selectedRef.tint * matchStrength
val matchedBright = selectedRef.brightness * matchStrength
val matchedSat = selectedRef.saturation * matchStrength
val sheetShape = RoundedCornerShape(topStart = ApexDimensV2.SheetTopRadius, topEnd = ApexDimensV2.SheetTopRadius)
Column(modifier = Modifier.fillMaxWidth().clip(sheetShape).background(ApexColorsV2.GlassSurfaceDense).border(BorderStroke(1.dp, ApexColorsV2.GlassBorderBright), sheetShape).padding(16.dp)) {
Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
Text(text = "Reset", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = ApexColorsV2.TextMuted, modifier = Modifier.clickable { matchStrength = 0f; onResetClick() })
Row(verticalAlignment = Alignment.CenterVertically) {
Icon(imageVector = Icons.Default.AutoFixHigh, contentDescription = null, tint = ApexColorsV2.CyanAccent, modifier = Modifier.size(18.dp))
Spacer(modifier = Modifier.width(6.dp))
Text(text = "Colour Match", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = ApexColorsV2.TextPrimary)
}
Text(text = "Apply", fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = ApexColorsV2.CyanAccent, modifier = Modifier.clickable { onApplyColourMatch(selectedRef.id, matchedTemp, matchedTint, matchedBright, matchedSat) })
}
Spacer(modifier = Modifier.height(14.dp))
Text(text = "Pick Reference Clip / Photo", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = ApexColorsV2.TextSecondary)
Spacer(modifier = Modifier.height(8.dp))
LazyRow(contentPadding = PaddingValues(end = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
items(SampleColourReferencesV2, key = { it.id }) { ref ->
val isSelected = ref.id == selectedRef.id
Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable { selectedRef = ref }) {
Box(modifier = Modifier.width(84.dp).height(56.dp).clip(RoundedCornerShape(12.dp)).background(Brush.linearGradient(listOf(ref.swatchTop, ref.swatchBottom))).border(BorderStroke(width = if (isSelected) 2.dp else 1.dp, color = if (isSelected) ApexColorsV2.CyanAccent else ApexColorsV2.GlassBorderSubtle), RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
if (isSelected) {
Icon(imageVector = Icons.Default.Check, contentDescription = "Selected", tint = ApexColorsV2.TextPrimary, modifier = Modifier.size(18.dp))
}
}
Spacer(modifier = Modifier.height(4.dp))
Text(text = ref.title, fontSize = 10.sp, fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium, color = if (isSelected) ApexColorsV2.CyanAccent else ApexColorsV2.TextMuted)
}
}
}
Spacer(modifier = Modifier.height(14.dp))
Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
MatchedMetricPillV2("Temp", matchedTemp)
MatchedMetricPillV2("Tint", matchedTint)
MatchedMetricPillV2("Bright", matchedBright)
MatchedMetricPillV2("Sat", matchedSat)
}
Spacer(modifier = Modifier.height(10.dp))
Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
Text(text = "Match ${(matchStrength * 100).roundToInt()}%", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = ApexColorsV2.CyanAccent)
Spacer(modifier = Modifier.width(10.dp))
Slider(value = matchStrength, onValueChange = { matchStrength = it }, valueRange = 0f..1f, modifier = Modifier.weight(1f), colors = SliderDefaults.colors(thumbColor = ApexColorsV2.TextPrimary, activeTrackColor = ApexColorsV2.CyanAccent, inactiveTrackColor = Color(0xFF1E2438)))
}
}
}

@Composable
private fun MatchedMetricPillV2(label: String, value: Float) {
val rounded = value.roundToInt()
val text = if (rounded > 0) "+$rounded" else "$rounded"
Column(modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(ApexColorsV2.GlassSurface).border(1.dp, ApexColorsV2.GlassBorderSubtle, RoundedCornerShape(10.dp)).padding(horizontal = 10.dp, vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
Text(text = label, fontSize = 10.sp, color = ApexColorsV2.TextMuted)
Text(text = text, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = ApexColorsV2.CyanAccent)
}
}

@Preview(showBackground = true, backgroundColor = 0xFF04050A, widthDp = 390)
@Composable
private fun ColourMatchSheetV2Preview() {
ApexThemeV2 {
Box(modifier = Modifier.fillMaxWidth().background(ApexColorsV2.ScreenBackgroundBrush).padding(top = 24.dp), contentAlignment = Alignment.BottomCenter) {
ColourMatchSheetV2()
}
}
}
