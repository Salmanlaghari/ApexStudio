package com.apex.editor.ui.v2

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.filled.Check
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun ExportSettingsScreenV2(
projectTitle: String = "Anniversary 002",
onBackClick: () -> Unit = {},
onStartExport: (resolution: String, fps: Int, format: String) -> Unit = { _, _, _ -> }
) {
var selectedResolution by remember { mutableStateOf("1080p") }
var selectedFps by remember { mutableStateOf(60) }
var selectedFormat by remember { mutableStateOf("MP4") }
BackHandler { onBackClick() }
Column(modifier = Modifier.fillMaxSize().background(ApexColorsV2.ScreenBackgroundBrush).padding(top = 12.dp, bottom = 16.dp)) {
Row(modifier = Modifier.fillMaxWidth().height(ApexDimensV2.TopBarHeight).padding(horizontal = ApexDimensV2.ScreenHorizontalPadding), verticalAlignment = Alignment.CenterVertically) {
Box(modifier = Modifier.size(40.dp).clip(CircleShape).background(ApexColorsV2.GlassSurface).border(1.dp, ApexColorsV2.GlassBorderBright, CircleShape).clickable { onBackClick() }, contentAlignment = Alignment.Center) {
Icon(imageVector = Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to Editor", tint = ApexColorsV2.TextPrimary, modifier = Modifier.size(20.dp))
}
Spacer(modifier = Modifier.width(12.dp))
Column {
Text(text = "Export Settings", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = ApexColorsV2.TextPrimary)
Text(text = projectTitle, fontSize = 12.sp, color = ApexColorsV2.TextMuted)
}
}
Spacer(modifier = Modifier.height(16.dp))
ExportCardV2(title = "Resolution") {
listOf("720p", "1080p", "4K").forEach { res ->
ExportOptionChipV2(label = res, isSelected = res == selectedResolution, modifier = Modifier.weight(1f), onClick = { selectedResolution = res })
}
}
Spacer(modifier = Modifier.height(14.dp))
ExportCardV2(title = "Frame Rate") {
listOf(24, 30, 60).forEach { fps ->
ExportOptionChipV2(label = "${fps} FPS", isSelected = fps == selectedFps, modifier = Modifier.weight(1f), onClick = { selectedFps = fps })
}
}
Spacer(modifier = Modifier.height(14.dp))
ExportCardV2(title = "Format") {
listOf("MP4", "MOV").forEach { fmt ->
ExportOptionChipV2(label = fmt, isSelected = fmt == selectedFormat, modifier = Modifier.weight(1f), onClick = { selectedFormat = fmt })
}
}
Spacer(modifier = Modifier.weight(1f))
Box(modifier = Modifier.fillMaxWidth().padding(horizontal = ApexDimensV2.ScreenHorizontalPadding).height(54.dp).shadow(elevation = 16.dp, shape = RoundedCornerShape(16.dp), ambientColor = ApexColorsV2.CyanAccent, spotColor = ApexColorsV2.CyanAccent).clip(RoundedCornerShape(16.dp)).background(ApexColorsV2.PrimaryAccentBrush).clickable { onStartExport(selectedResolution, selectedFps, selectedFormat) }, contentAlignment = Alignment.Center) {
Row(verticalAlignment = Alignment.CenterVertically) {
Icon(imageVector = Icons.Default.Check, contentDescription = null, tint = ApexColorsV2.TextOnAccent, modifier = Modifier.size(18.dp))
Spacer(modifier = Modifier.width(8.dp))
Text(text = "Export $selectedResolution • ${selectedFps}fps", fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = ApexColorsV2.TextOnAccent)
}
}
}
}

@Composable
private fun ExportCardV2(title: String, content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
ApexGlassPanelV2(modifier = Modifier.fillMaxWidth().padding(horizontal = ApexDimensV2.ScreenHorizontalPadding), cornerRadius = ApexDimensV2.CardRadius) {
Column(modifier = Modifier.padding(16.dp)) {
Text(text = title, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = ApexColorsV2.TextPrimary)
Spacer(modifier = Modifier.height(12.dp))
Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), content = content)
}
}
}

@Composable
private fun ExportOptionChipV2(label: String, isSelected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
val shape = RoundedCornerShape(12.dp)
Box(modifier = modifier.height(44.dp).clip(shape).background(if (isSelected) ApexColorsV2.AmbientGlowCyan else ApexColorsV2.GlassSurface).border(BorderStroke(width = if (isSelected) 1.5.dp else 1.dp, color = if (isSelected) ApexColorsV2.CyanAccent else ApexColorsV2.GlassBorderSubtle), shape).clickable { onClick() }, contentAlignment = Alignment.Center) {
Text(text = label, fontSize = 13.sp, fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold, color = if (isSelected) ApexColorsV2.CyanAccent else ApexColorsV2.TextSecondary)
}
}

@Preview(showBackground = true, backgroundColor = 0xFF04050A, widthDp = 390, heightDp = 844)
@Composable
private fun ExportSettingsScreenV2Preview() {
ApexThemeV2 { ExportSettingsScreenV2() }
}
