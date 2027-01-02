package com.apexstudio.app.ui.screens.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apexstudio.app.data.stock.StockItem
import com.apexstudio.app.data.stock.StockMediaApi
import com.apexstudio.app.presentation.state.EditorState
import com.apexstudio.app.presentation.state.LyricBrollLineUi
import com.apexstudio.app.presentation.viewmodel.EditorViewModel
import com.apexstudio.app.presentation.viewmodel.applyLyricBrollClip
import com.apexstudio.app.presentation.viewmodel.closeLyricBrollPanel
import com.apexstudio.app.presentation.viewmodel.lyricBrollSetQuery
import com.apexstudio.app.presentation.viewmodel.refreshLyricBrollLines
import com.apexstudio.app.presentation.viewmodel.searchAllLyricBrollLines
import com.apexstudio.app.presentation.viewmodel.removeLyricBrollClip
import com.apexstudio.app.presentation.viewmodel.searchLyricBrollLine
import com.apexstudio.app.ui.theme.EditorPalette as ApexPalette

private fun brollTime(ms: Long): String {
    val totalSeconds = ms.coerceAtLeast(0L) / 1_000L
    return "%d:%02d".format(totalSeconds / 60, totalSeconds % 60)
}

/** Inline tappable action chip (Box/Text). Must be @Composable so it can be
 * used from composable contexts such as LyricBrollLineCard.
 */
@Composable
fun LyricBrollAction(label: String, color: Color, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .padding(start = 4.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(color.copy(alpha = if (enabled) 0.16f else 0.05f))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 5.dp)
    ) {
        Text(label, color = if (enabled) color else ApexPalette.TextTertiary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun LyricBrollLineCard(
    line: LyricBrollLineUi,
    fitToLine: Boolean,
    vm: EditorViewModel
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(ApexPalette.BgElevated)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            "\"${line.text.take(70)}\"  ${brollTime(line.startMs)}–${brollTime(line.endMs)}",
            color = ApexPalette.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold
        )
        Text(
            if (line.moodLabel != null) "Mood: ${line.moodLabel} • keywords: ${line.detectedKeywords.joinToString(", ")}"
            else "No mood detected. Type your own search word below.",
            color = if (line.moodLabel != null) ApexPalette.NeonCyan else ApexPalette.NeonAmber,
            fontSize = 11.sp
        )
        // Editable query (manual override) + Search
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(ApexPalette.BgBase)
                    .border(1.dp, ApexPalette.NeonCyan.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 8.dp, vertical = 6.dp)
            ) {
                BasicTextField(
                    value = line.query,
                    onValueChange = { vm.lyricBrollSetQuery(line.index, it) },
                    singleLine = true,
                    textStyle = TextStyle(color = ApexPalette.TextPrimary, fontSize = 11.sp),
                    cursorBrush = SolidColor(ApexPalette.NeonCyan),
                    modifier = Modifier.fillMaxWidth()
                )
                if (line.query.isBlank()) {
                    Text("Search word (e.g. rain, night, city)", color = ApexPalette.TextTertiary, fontSize = 11.sp)
                }
            }
            LyricBrollAction(if (line.loading) "Searching…" else "Search", ApexPalette.NeonCyan, enabled = !line.loading) {
                vm.searchLyricBrollLine(line.index)
            }
        }
        line.error?.let { Text(it, color = ApexPalette.NeonAmber, fontSize = 11.sp) }

        if (line.appliedClipId != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Applied: ${line.appliedTitle.orEmpty()}", color = ApexPalette.NeonCyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Text("Attribution: ${line.appliedAttribution.orEmpty()}", color = ApexPalette.TextSecondary, fontSize = 11.sp)
                }
                LyricBrollAction("Remove", ApexPalette.NeonAmber) { vm.removeLyricBrollClip(line.index) }
            }
        }

        if (line.results.isNotEmpty()) {
            Text(
                if (line.appliedClipId != null) "Pick a clip to replace the current B-Roll:" else "Pick a free stock clip to apply:",
                color = ApexPalette.TextSecondary, fontSize = 11.sp
            )
            line.results.forEach { item: StockItem ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(item.title.take(60), color = ApexPalette.TextPrimary, fontSize = 11.sp)
                        Text(
                            "${item.creator} • ${item.license} • ${item.source}",
                            color = ApexPalette.TextTertiary, fontSize = 11.sp
                        )
                    }
                    LyricBrollAction(
                        if (line.appliedClipId != null) "Replace" else "Apply",
                        ApexPalette.NeonCyan,
                        enabled = !line.loading
                    ) { vm.applyLyricBrollClip(line.index, item, fitToLine) }
                }
            }
        }
    }
}

/** Lyric-aware B-Roll bottom sheet. Nothing is applied until the user picks a clip.
 *
 * Compact bottom sheet below the preview and above the timeline/dock with a
 * scrollable list (no fixed 380dp height that gets cut off) and default text
 * sizes so results stay readable on small phones.
 */
@Composable
fun LyricBrollPanel(
    state: EditorState,
    vm: EditorViewModel,
    modifier: Modifier = Modifier
) {
    val lines = state.lyricBrollLines
    var fitToLine by remember { mutableStateOf(true) }
    EditorCompactBottomSheet(
        onDismiss = { vm.closeLyricBrollPanel() },
        modifier = modifier
    ) {
        EditorCompactSheetHeader(
            title = "Lyric B-Roll",
            subtitle = "Free stock suggestions from the current lyrics",
            onClose = { vm.closeLyricBrollPanel() }
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                EditorCompactGhostButton("Reload lines", onClick = { vm.refreshLyricBrollLines() })
                EditorCompactGhostButton("Search all", onClick = { vm.searchAllLyricBrollLines() })
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Fit clip duration to the lyric line", color = ApexPalette.TextPrimary, fontSize = 12.sp)
                Text("Placement: Overlay (PiP) — works in preview and export", color = ApexPalette.TextSecondary, fontSize = 11.sp)
                Text(StockMediaApi.COPYRIGHT_NOTICE, color = ApexPalette.TextTertiary, fontSize = 11.sp)
            }
            Switch(checked = fitToLine, onCheckedChange = { fitToLine = it })
        }
        Column(
            modifier = Modifier
                .fillMaxWidth(), // sheet khud scroll karti hai, nested scroll crash tha
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (lines.isEmpty()) {
                Text(
                    "No lyric/caption lines found. Add captions first (Text → Captions) or import a subtitle file, then tap Reload lines.",
                    color = ApexPalette.NeonAmber, fontSize = 12.sp
                )
            } else {
                lines.forEach { line ->
                    LyricBrollLineCard(line = line, fitToLine = fitToLine, vm = vm)
                }
            }
        }
    }
}

