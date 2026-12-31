package com.apexstudio.app.ui.screens.editor

import com.apexstudio.app.presentation.viewmodel.splitClip
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.produceState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apexstudio.app.data.effect.CropSourceDimensions
import com.apexstudio.app.data.effect.VideoCropPreset
import com.apexstudio.app.data.effect.readCropSourceDimensions
import com.apexstudio.app.data.megapack.CcPack
import com.apexstudio.app.data.megapack.MegaCategory
import com.apexstudio.app.data.megapack.MegaPresetThumbnails
import com.apexstudio.app.data.megapack.MegaPack
import com.apexstudio.app.data.megapack.MegaPreset
import com.apexstudio.app.presentation.state.EditorState
import com.apexstudio.app.presentation.viewmodel.EditorViewModel
import com.apexstudio.app.presentation.viewmodel.applyVideoCropPreset
import com.apexstudio.app.presentation.viewmodel.applyMegaPreview
import com.apexstudio.app.presentation.viewmodel.cancelMegaPreview
import com.apexstudio.app.presentation.viewmodel.closeMegaPackPanel
import com.apexstudio.app.presentation.viewmodel.previewMegaPreset
import com.apexstudio.app.presentation.viewmodel.setMegaWipe
import com.apexstudio.app.presentation.viewmodel.importCustomCubeLut
import com.apexstudio.app.ui.theme.EditorPalette as ApexPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Mega Pack browser (Beyond-Nova Phase 1; category-home redesign in
 * the count-expansion phase). Opens on a category home screen — one
 * large row per category with its live preset COUNT, in the design
 * language of a modern preset library — and tapping a category opens
 * its grid of large visual tiles. Every tile shows a real IMAGE
 * thumbnail: the preset's payload rendered on a sample frame (the
 * selected clip's frame, else the bundled portrait) — CC tiles show
 * that grade on the frame, shake tiles the peak-motion ghost,
 * transition tiles the mid-transition composite, text tiles "Aa"
 * in the gallery style over the frame, frame tiles the aspect
 * window. Search
 * flattens across all categories. Tapping a tile LIVE-PREVIEWS the
 * preset looping on the real video without mutating the project;
 * Apply (preview bar, or tapping the tile again) commits it
 * through the existing engines. FRAMES apply through the crop
 * path, which needs the source dimensions read first — exactly
 * like the Crop tool.
 */
@Composable
fun MegaPackPanel(
    presets: List<MegaPreset> = MegaPack.presets,
    selectedClipName: String?,
    onClose: () -> Unit,
    onImport: () -> Unit = {},
    onExport: () -> Unit = {},
    onExportCcPack: () -> Unit = {},
    // Live-animation preview (round 2): tapping a tile previews the
    // preset looping on the real video WITHOUT applying it; the
    // preview bar (or tapping the same tile again) applies, Cancel
    // restores. Null previewingPreset = nothing previewing.
    previewingPreset: MegaPreset? = null,
    onPreview: (MegaPreset) -> String? = { null },
    onApplyPreview: () -> String? = { null },
    onCancelPreview: () -> Unit = {},
    onSplitHere: () -> String? = { null },
    onAddAePresets: () -> Unit = {},
    onWipe: (Float?) -> Unit = {},
    externalNote: String? = null,
    // Sample still every tile thumbnail is rendered on: the selected
    // clip's frame (or the bundled portrait). Null while it loads —
    // tiles show a placeholder gradient until it arrives.
    thumbSample: Pair<String, android.graphics.Bitmap>? = null,
    // Community download landing: this preset opens front-and-centre
    // (grid filtered to it, live preview running, Apply one tap).
    focusPresetId: String? = null,
    projectName: String? = null,
    modifier: Modifier = Modifier
) {
    val focusPreset = remember(presets, focusPresetId) {
        presets.firstOrNull { it.id == focusPresetId }
    }
    var query by remember(focusPresetId) { mutableStateOf(focusPreset?.name ?: "") }
    // Focus preset may arrive after user presets load from disk.
    LaunchedEffect(focusPreset?.id) {
        if (focusPreset != null && query.isBlank()) query = focusPreset.name
    }
    var category by remember { mutableStateOf<MegaCategory?>(null) }
    // CC pack plain-language group filter (only inside the CCs grid).
    var ccGroup by remember { mutableStateOf<String?>(null) }
    var lastResult by remember { mutableStateOf<Pair<String, Pair<String, Boolean>>?>(null) }
    var tab by remember { mutableStateOf("Presets") }
    var wipeOn by remember { mutableStateOf(false) }
    LaunchedEffect(wipeOn, previewingPreset?.id) {
        if (!wipeOn || previewingPreset?.grade == null) { onWipe(null); return@LaunchedEffect }
        var pos = 0.12f; var dir = 1f
        while (true) {
            onWipe(pos)
            kotlinx.coroutines.delay(40)
            pos += dir * 0.012f
            if (pos >= 0.88f) dir = -1f
            if (pos <= 0.12f) dir = 1f
        }
    }

    val counts = remember(presets) { presets.groupingBy { it.category }.eachCount() }
    val searching = query.isNotBlank()
    val visible = remember(presets, query, category, ccGroup) {
        val q = query.trim().lowercase(java.util.Locale.ROOT)
        presets.filter { p ->
            (searching || category == null || p.category == category) &&
                (searching || category != MegaCategory.CCS || ccGroup == null ||
                    CcPack.groupOf(p) == ccGroup) &&
                megaPresetMatches(p, q)
        }
    }
    // The "All" chip reflects the search: with an active query it shows
    // how many presets match across all categories, not the catalogue size.
    val allCount = remember(presets, query) {
        val q = query.trim().lowercase(java.util.Locale.ROOT)
        if (q.isEmpty()) presets.size else presets.count { megaPresetMatches(it, q) }
    }
    // Category chips use the same query filter, so during a search the
    // chip counts sum to the "All" count.
    val chipCounts = remember(presets, query) {
        val q = query.trim().lowercase(java.util.Locale.ROOT)
        if (q.isEmpty()) counts
        else presets.filter { megaPresetMatches(it, q) }.groupingBy { it.category }.eachCount()
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(max = 640.dp)
            .clip(RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp))
            .background(ApexPalette.BgSurface)
            .border(1.dp, ApexPalette.BorderGlass, RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.weight(1f)) {
                Text("Mega Pack", color = ApexPalette.TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Text(
                    when {
                        focusPreset != null && projectName != null ->
                            "Downloaded \"${focusPreset.name}\" — project: $projectName"
                        selectedClipName != null -> "Applies to: $selectedClipName"
                        else -> "Select a clip to apply presets"
                    },
                    color = ApexPalette.TextTertiary, fontSize = 11.sp, maxLines = 1
                )
            }
            Text(
                "${presets.size} presets",
                color = ApexPalette.NeonCyan, fontSize = 13.sp, fontWeight = FontWeight.Bold
            )
            androidx.compose.material3.TextButton(onClick = onClose) {
                Text("Done", fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
            Icon(
                Icons.Default.Close, contentDescription = "Close Mega Pack",
                tint = ApexPalette.TextPrimary,
                modifier = Modifier.clickable { onClose() }.padding(6.dp)
            )
        }

        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("Presets", "Discover", "Applied").forEach { name ->
                MegaChip(name, tab == name) { tab = name }
            }
        }
        Spacer(Modifier.height(8.dp))
        if (tab == "Discover") {
            Column(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                    .background(ApexPalette.BgElevated).padding(14.dp)
            ) {
                Text("Add After Effects presets", color = ApexPalette.TextPrimary,
                    fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Text("Choose up to 50 .ffx or .json files together, review each conversion, then save your selection to My Presets.",
                    color = ApexPalette.TextTertiary, fontSize = 11.sp)
                Spacer(Modifier.height(6.dp))
                Text("1  Choose files      2  Review conversions      3  Save presets",
                    color = ApexPalette.NeonCyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                Text("Choose AE Files", color = ApexPalette.NeonPurple, fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(50))
                        .background(ApexPalette.NeonPurple.copy(alpha = 0.18f))
                        .border(1.dp, ApexPalette.NeonPurple.copy(alpha = 0.6f), RoundedCornerShape(50))
                        .clickable { onAddAePresets() }
                        .padding(vertical = 12.dp),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            }
            Spacer(Modifier.height(8.dp))
            Text("AE CC looks — dark glossy, one tap", color = ApexPalette.TextPrimary,
                fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 16.dp),
                modifier = Modifier.fillMaxWidth().weight(1f, fill = false)
            ) {
                items(presets.filter { CcPack.groupOf(it) == "AE CC" }, key = { it.id }) { preset ->
                    MegaPresetTile(preset, thumbSample, null,
                        isPreviewing = previewingPreset?.id == preset.id) {
                        if (previewingPreset?.id == preset.id) onApplyPreview()
                        else onPreview(preset)
                    }
                }
            }
        } else if (tab == "Applied") {
            val mine = presets.filter { it.isUserImported }
            Text("My Presets", color = ApexPalette.TextPrimary, fontSize = 13.sp,
                fontWeight = FontWeight.Bold)
            if (previewingPreset != null) {
                Text("Previewing: ${previewingPreset.name} — Apply dabao to lag jayega",
                    color = ApexPalette.NeonCyan, fontSize = 11.sp)
            }
            Spacer(Modifier.height(6.dp))
            if (mine.isEmpty()) {
                Text("Abhi koi apna preset nahi. Discover tab se AE files add karo.",
                    color = ApexPalette.TextTertiary, fontSize = 12.sp)
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 16.dp),
                    modifier = Modifier.fillMaxWidth().weight(1f, fill = false)
                ) {
                    items(mine, key = { it.id }) { preset ->
                        MegaPresetTile(preset, thumbSample, null,
                            isPreviewing = previewingPreset?.id == preset.id) {
                            if (previewingPreset?.id == preset.id) onApplyPreview()
                            else onPreview(preset)
                        }
                    }
                }
            }
        } else {
        // Search
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(ApexPalette.BgElevated)
                .padding(horizontal = 10.dp, vertical = 8.dp)
        ) {
            Icon(Icons.Default.Search, contentDescription = null, tint = ApexPalette.TextTertiary)
            Spacer(Modifier.padding(horizontal = 4.dp))
            BasicTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                textStyle = TextStyle(color = ApexPalette.TextPrimary, fontSize = 13.sp),
                cursorBrush = SolidColor(ApexPalette.NeonCyan),
                modifier = Modifier.weight(1f),
                decorationBox = { inner ->
                    if (query.isEmpty()) {
                        Text("Search presets (glow, shake, noir…)", color = ApexPalette.TextTertiary, fontSize = 13.sp)
                    }
                    inner()
                }
            )
        }

        // Import / export stays reachable from every mode.
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            androidx.compose.material3.TextButton(onClick = onImport) {
                Text("Import .apexpreset / .cube / .zip", fontSize = 11.sp)
            }
            androidx.compose.material3.TextButton(onClick = onExport) {
                Text("Export pack", fontSize = 11.sp)
            }
            androidx.compose.material3.TextButton(onClick = onExportCcPack) {
                Text("Export CC pack", fontSize = 11.sp)
            }
        }

        if (externalNote != null) {
            Text(externalNote, color = ApexPalette.NeonPink, fontSize = 11.sp)
            Spacer(Modifier.height(4.dp))
        }

        if (previewingPreset != null) {
            // CC intensity: slide to soften the look; the live preview
            // re-renders at the chosen strength and Apply commits it.
            var intensity by remember(previewingPreset.id) { mutableStateOf(1f) }
            // Unscaled original, so repeated slider moves never compound.
            val basePreset = remember(previewingPreset.id) { previewingPreset }
            if (basePreset.grade != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Look strength ${(intensity * 100).toInt()}%",
                        color = ApexPalette.TextTertiary, fontSize = 11.sp
                    )
                    androidx.compose.material3.Slider(
                        value = intensity,
                        onValueChange = { intensity = it },
                        onValueChangeFinished = {
                            onPreview(basePreset.scaledGrade(intensity))
                        },
                        valueRange = 0f..1f,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(ApexPalette.BgElevated)
                    .border(1.dp, ApexPalette.NeonCyan, RoundedCornerShape(10.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "Previewing: ${previewingPreset.name}",
                        color = ApexPalette.TextPrimary, fontSize = 12.sp,
                        fontWeight = FontWeight.Bold, maxLines = 1
                    )
                    Text(
                        "Playing live on your video — not applied yet",
                        color = ApexPalette.TextTertiary, fontSize = 10.sp, maxLines = 1
                    )
                }
                if (previewingPreset.grade != null) {
                    androidx.compose.material3.TextButton(onClick = { wipeOn = !wipeOn }) {
                        Text(if (wipeOn) "Wipe off" else "Before/After wipe", fontSize = 12.sp)
                    }
                }
                androidx.compose.material3.TextButton(onClick = onCancelPreview) {
                    Text("Cancel", fontSize = 12.sp)
                }
                androidx.compose.material3.TextButton(onClick = {
                    val result = onApplyPreview()
                    lastResult = previewingPreset.id to
                        (if (result == null) ("Applied: ${previewingPreset.name}" to true)
                        else (result to false))
                }) {
                    Text("Apply", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.height(6.dp))
        }

        if (!searching && category == null) {
            // ---- Category home: one large row per category, with counts ----
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 16.dp),
                modifier = Modifier.fillMaxWidth().weight(1f, fill = false)
            ) {
                items(MegaCategory.entries, key = { it.name }) { cat ->
                    MegaCategoryRow(
                        category = cat,
                        count = counts[cat] ?: 0,
                        sampleNames = presets.filter { it.category == cat }.take(3).map { it.name }
                    ) { category = cat }
                }
            }
        } else {
            // Category chips with counts (grid + search modes)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                MegaChip("All · $allCount", category == null) { category = null }
                MegaCategory.entries.forEach { cat ->
                    MegaChip("${cat.label} · ${chipCounts[cat] ?: 0}", category == cat) { category = cat }
                }
            }

            if (!searching && category == MegaCategory.CCS) {
                Spacer(Modifier.height(6.dp))
                val ccPresets = presets.filter { it.category == MegaCategory.CCS }
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    MegaChip("All looks · ${ccPresets.size}", ccGroup == null) { ccGroup = null }
                    CcPack.groupsIn(ccPresets).forEach { group ->
                        val n = ccPresets.count { CcPack.groupOf(it) == group }
                        MegaChip("$group · $n", ccGroup == group) { ccGroup = group }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            // Transition guidance is not a dead end: one tap splits
            // the video at the playhead so a transition can land.
            val splitGuidance = lastResult?.second?.first
                ?.takeIf { it == com.apexstudio.app.presentation.viewmodel.TRANSITION_NEEDS_SPLIT_MESSAGE }
            if (splitGuidance != null) {
                Column(
                    modifier = Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(ApexPalette.BgElevated)
                        .padding(12.dp)
                ) {
                    Text(splitGuidance, color = ApexPalette.TextPrimary, fontSize = 13.sp)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "✂ Split video at playhead",
                        color = ApexPalette.NeonCyan, fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        modifier = Modifier.clip(RoundedCornerShape(8.dp))
                            .clickable {
                                val note = onSplitHere()
                                lastResult = if (note == null) null
                                    else (lastResult!!.first to (note to false))
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                    )
                    Text(
                        "Split ke baad transition tile dobara tap karo.",
                        color = ApexPalette.TextSecondary, fontSize = 12.sp
                    )
                }
                Spacer(Modifier.height(8.dp))
            }

            if (visible.isEmpty()) {
                Text(
                    "No presets match — try another search.",
                    color = ApexPalette.TextTertiary, fontSize = 12.sp,
                    modifier = Modifier.padding(vertical = 18.dp)
                )
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 16.dp),
                    modifier = Modifier.fillMaxWidth().weight(1f, fill = false)
                ) {
                    items(visible, key = { it.id }) { preset ->
                        MegaPresetTile(
                            preset, thumbSample,
                            lastResult?.takeIf { it.first == preset.id }?.second,
                            isPreviewing = previewingPreset?.id == preset.id
                        ) {
                            if (previewingPreset?.id == preset.id) {
                                // Tapping the previewing tile again applies it.
                                val result = onApplyPreview()
                                lastResult = preset.id to
                                    (if (result == null) ("Applied: ${preset.name}" to true)
                                    else (result to false))
                            } else {
                                val note = onPreview(preset)
                                lastResult = if (note == null) null
                                    else preset.id to (note to false)
                            }
                        }
                    }
                }
            }
        }
        }
    }
}

@Composable
private fun MegaCategoryRow(
    category: MegaCategory,
    count: Int,
    sampleNames: List<String>,
    onClick: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(ApexPalette.BgElevated)
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                category.label, color = ApexPalette.TextPrimary,
                fontSize = 16.sp, fontWeight = FontWeight.Bold
            )
            if (sampleNames.isNotEmpty()) {
                Text(
                    sampleNames.joinToString(" · "),
                    color = ApexPalette.TextTertiary, fontSize = 10.sp, maxLines = 1
                )
            }
        }
        Text(
            "$count", color = ApexPalette.NeonCyan,
            fontSize = 22.sp, fontWeight = FontWeight.Bold
        )
        Text(
            " ›", color = ApexPalette.TextTertiary,
            fontSize = 20.sp, fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun MegaChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        label,
        color = if (selected) ApexPalette.BgDeep else ApexPalette.TextPrimary,
        fontSize = 12.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) ApexPalette.NeonCyan else ApexPalette.BgElevated)
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 6.dp)
    )
}

private fun megaPresetMatches(p: MegaPreset, q: String): Boolean =
    q.isEmpty() ||
        p.name.lowercase(java.util.Locale.ROOT).contains(q) ||
        p.description.lowercase(java.util.Locale.ROOT).contains(q) ||
        CcPack.groupOf(p).lowercase(java.util.Locale.ROOT).contains(q) ||
        p.category.label.lowercase(java.util.Locale.ROOT).contains(q)

@Composable
private fun MegaPresetTile(
    preset: MegaPreset,
    thumbSample: Pair<String, android.graphics.Bitmap>?,
    result: Pair<String, Boolean>? = null,
    isPreviewing: Boolean = false,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(ApexPalette.BgElevated)
            .then(
                if (isPreviewing) Modifier.border(
                    2.dp, ApexPalette.NeonCyan, RoundedCornerShape(12.dp)
                ) else Modifier
            )
            .clickable { onClick() }
            .padding(8.dp)
    ) {
        Box {
            MegaTileVisual(preset, thumbSample)
            if (result?.second == true) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .size(26.dp)
                        .background(Color(0xFF22C55E), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(text = "✓", color = Color.White)
                }
            } else if (isPreviewing) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .size(26.dp)
                        .border(2.dp, Color(0xFF00E5FF), CircleShape)
                )
            }
        }
        if (isPreviewing) {
            Spacer(Modifier.height(4.dp))
            Text(
                "PREVIEWING — tap again to apply",
                color = ApexPalette.NeonCyan, fontSize = 8.sp, fontWeight = FontWeight.Bold
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            preset.name, color = ApexPalette.TextPrimary, fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold, maxLines = 1
        )
        Spacer(Modifier.height(2.dp))
        Text(
            preset.description, color = ApexPalette.TextTertiary, fontSize = 10.sp, maxLines = 2
        )
        if (preset.isUserImported) {
            Spacer(Modifier.height(3.dp))
            Text("IMPORTED", color = ApexPalette.NeonCyan, fontSize = 8.sp, fontWeight = FontWeight.Bold)
        }
        if (result != null) {
            Spacer(Modifier.height(3.dp))
            Text(
                result.first,
                color = if (result.second) ApexPalette.NeonCyan else ApexPalette.NeonPink,
                fontSize = 9.sp, maxLines = 6
            )
        }
    }
}

/** Deterministic accent pair per preset id, used only as the loading placeholder. */
private fun accentPair(seed: String): Pair<Color, Color> {
    val palette = listOf(
        Color(0xFF00E5FF) to Color(0xFF7C4DFF),
        Color(0xFFFF2D55) to Color(0xFFFF6D00),
        Color(0xFF00C853) to Color(0xFF00E5FF),
        Color(0xFFFFC400) to Color(0xFFFF2D55),
        Color(0xFF8B5CF6) to Color(0xFF00B0FF)
    )
    return palette[(seed.hashCode() and Int.MAX_VALUE) % palette.size]
}

/**
 * Real image thumbnail for one preset: its payload rendered on the
 * sample frame (selected clip frame or bundled portrait) by
 * [MegaPresetThumbnails], lazily on a background dispatcher and
 * served from its bounded LRU cache afterwards, so scrolling the
 * 231-preset grid neither janks nor grows memory without limit.
 * The accent gradient is only the placeholder while the first
 * render for this tile is in flight.
 */
@Composable
private fun MegaTileVisual(preset: MegaPreset, thumbSample: Pair<String, android.graphics.Bitmap>?) {
    val shape = RoundedCornerShape(8.dp)
    val thumb by produceState<android.graphics.Bitmap?>(
        initialValue = null, preset.id, thumbSample?.first
    ) {
        val sample = thumbSample
        value = if (sample == null) null else withContext(Dispatchers.Default) {
            MegaPresetThumbnails.thumbnail(preset, sample.first, sample.second)
        }
    }
    val bitmap = thumb
    if (bitmap != null) {
        Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = "${preset.name} preview",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(shape)
        )
    } else {
        val (a, b) = accentPair(preset.id)
        Box(
            Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(shape)
                .background(Brush.horizontalGradient(listOf(a, b)))
        )
    }
}

private const val PRESET_FILE_CAP_BYTES = 4 * 1024 * 1024

/** Reads a picked preset file fully, or null once it exceeds [capBytes]. */
private fun readBoundedText(input: java.io.InputStream, capBytes: Int): String? {
    val out = java.io.ByteArrayOutputStream()
    val chunk = ByteArray(64 * 1024)
    var total = 0
    input.use {
        while (true) {
            val n = it.read(chunk)
            if (n < 0) break
            total += n
            if (total > capBytes) return null
            out.write(chunk, 0, n)
        }
    }
    return String(out.toByteArray(), Charsets.UTF_8)
}

/** Mega Pack bottom-sheet overlay (mirrors the Edit Pack overlay). */
@Composable
fun MegaPackPanelOverlay(state: EditorState, vm: EditorViewModel) {
    if (!state.megaPackPanelOpen) return
    val context = LocalContext.current
    val project = state.project
    val selectedClip = project?.clips?.firstOrNull { it.id == state.selectedClipId }
        ?: project?.clips?.firstOrNull { it.trackIndex == 0 }

    var dims by remember(selectedClip?.id) { mutableStateOf<CropSourceDimensions?>(null) }
    LaunchedEffect(selectedClip?.id, selectedClip?.uri) {
        dims = selectedClip?.let {
            withContext(Dispatchers.IO) { readCropSourceDimensions(context, it) }
        }
    }

    // ---- .apexpreset import/export + user preset store (Phase 2) ----
    val presetRepo = remember(context) {
        com.apexstudio.app.data.megapack.UserPresetRepository(context.applicationContext)
    }
    var userPresets by remember { mutableStateOf<List<MegaPreset>>(emptyList()) }
    var fileNote by remember { mutableStateOf<String?>(null) }
    val ioScope = rememberCoroutineScope()
    LaunchedEffect(presetRepo) {
        userPresets = withContext(Dispatchers.IO) { presetRepo.load() }
    }
    val mergedPresets = remember(userPresets) { com.apexstudio.app.data.megapack.UserPresetRepository.merged(userPresets) }

    // Community download: start live-previewing the downloaded preset
    // on the clip as soon as it is in the merged library, so the user
    // sees it working and only taps Apply (Prince, 11 Dec 2026).
    var focusPreviewStarted by remember(state.megaFocusPresetId) { mutableStateOf(false) }
    LaunchedEffect(mergedPresets, state.megaFocusPresetId, selectedClip?.id) {
        val focusId = state.megaFocusPresetId ?: return@LaunchedEffect
        if (focusPreviewStarted) return@LaunchedEffect
        val preset = mergedPresets.firstOrNull { it.id == focusId } ?: return@LaunchedEffect
        val refusal = vm.previewMegaPreset(preset)
        if (refusal == null) {
            focusPreviewStarted = true
            fileNote = null
        } else {
            // Honest note (e.g. transition needs a split); retry when
            // the selected clip changes instead of latching off.
            fileNote = refusal
        }
    }

    // Tile thumbnail sample: the selected clip's frame at the
    // playhead (bundled portrait fallback inside the loader).
    var thumbSample by remember { mutableStateOf<Pair<String, android.graphics.Bitmap>?>(null) }
    LaunchedEffect(selectedClip?.id, selectedClip?.uri) {
        thumbSample = MegaPresetThumbnails.loadSample(
            context, selectedClip, state.playerPositionMs
        )
    }

    val importLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            ioScope.launch {
                val outcome = withContext(Dispatchers.IO) {
                    val fileName = uri.lastPathSegment?.substringAfterLast('/') ?: "import"
                    val bytes = runCatching {
                        context.contentResolver.openInputStream(uri)?.use { stream ->
                            val buf = java.io.ByteArrayOutputStream()
                            val chunk = ByteArray(8192)
                            var total = 0
                            while (true) {
                                val n = stream.read(chunk)
                                if (n < 0) break
                                total += n
                                if (total > 20 * 1024 * 1024) return@use null
                                buf.write(chunk, 0, n)
                            }
                            buf.toByteArray()
                        }
                    }.getOrNull()
                    val isZip = bytes != null && bytes.size > 2 &&
                        bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte()
                    val text = bytes?.let { String(it, Charsets.UTF_8) }
                    val isCube = fileName.endsWith(".cube", ignoreCase = true) ||
                        (text?.contains("LUT_3D_SIZE") == true)
                    when {
                        bytes == null ->
                            "Import failed: the file could not be read (or is larger than 20 MB)" to null
                        isZip || isCube -> {
                            val preset = vm.importCustomCubeLut(
                                if (isZip && !fileName.endsWith(".zip", true)) "$fileName.zip"
                                else if (isCube && !fileName.endsWith(".cube", true)) "$fileName.cube"
                                else fileName,
                                bytes.inputStream()
                            )
                            if (preset != null) {
                                "LUT import ho gaya: ${preset.name} — Filters panel mein Custom/Laghari Pack se lagao" to null
                            } else {
                                "Import failed: .cube/.zip ke andar sahi LUT nahi mila" to null
                            }
                        }
                        text == null ->
                            "Import failed: the file could not be read" to null
                        else -> when (val r = com.apexstudio.app.data.megapack.MegaPresetIO.decode(text)) {
                            is com.apexstudio.app.data.megapack.MegaPresetIO.DecodeResult.Ok -> {
                                val added = runCatching { presetRepo.add(r.presets) }.getOrNull()
                                if (added == null) {
                                    "Import failed: presets could not be saved" to null
                                } else {
                                    (if (added > 0) "Imported $added preset(s)"
                                    else "Those presets are already in your library") to presetRepo.load()
                                }
                            }
                            is com.apexstudio.app.data.megapack.MegaPresetIO.DecodeResult.Error ->
                                "Import failed: ${r.reason}" to null
                        }
                    }
                }
                fileNote = outcome.first
                outcome.second?.let { userPresets = it }
            }
        }
    }
    val exportLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            ioScope.launch {
                val ok = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openOutputStream(uri)?.use {
                            it.write(
                                com.apexstudio.app.data.megapack.MegaPresetIO.encode(mergedPresets)
                                    .toByteArray(Charsets.UTF_8)
                            )
                        } ?: error("no stream")
                    }.isSuccess
                }
                fileNote = if (ok) "Exported ${mergedPresets.size} presets — share the file anywhere" else "Export failed"
            }
        }
    }

    val exportCcLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            ioScope.launch {
                val ccPresets = mergedPresets
                    .filter { it.category == MegaCategory.CCS }
                    .map { it.copy(group = CcPack.groupOf(it)) }
                val ok = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openOutputStream(uri)?.use {
                            it.write(
                                com.apexstudio.app.data.megapack.MegaPresetIO.encode(ccPresets)
                                    .toByteArray(Charsets.UTF_8)
                            )
                        } ?: error("no stream")
                    }.isSuccess
                }
                fileNote = if (ok) "Exported CC pack (${ccPresets.size} looks) — share the file anywhere"
                else "Export failed"
            }
        }
    }

    // ---- Add After Effects presets: choose (up to 50) -> review -> save ----
    var aeStep by remember { mutableStateOf(0) } // 0 hidden, 1 choose, 2 review, 3 saved
    var aeConversions by remember {
        mutableStateOf<List<com.apexstudio.app.data.megapack.AePresetImporter.Conversion>>(emptyList())
    }
    var aeChecked by remember { mutableStateOf<Set<String>>(emptySet()) }
    var aeSavedCount by remember { mutableStateOf(0) }
    val aeLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isEmpty()) { aeStep = 0; return@rememberLauncherForActivityResult }
        ioScope.launch {
            val convs = withContext(Dispatchers.IO) {
                uris.take(50).map { uri ->
                    val name = runCatching {
                        context.contentResolver.query(uri, null, null, null, null)?.use { c ->
                            val idx = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                            if (idx >= 0 && c.moveToFirst()) c.getString(idx) else null
                        }
                    }.getOrNull() ?: uri.lastPathSegment ?: "preset.ffx"
                    val bytes = runCatching {
                        context.contentResolver.openInputStream(uri)?.use { input ->
                            val out = java.io.ByteArrayOutputStream()
                            val chunk = ByteArray(64 * 1024)
                            var total = 0
                            while (true) {
                                val n = input.read(chunk)
                                if (n < 0) break
                                total += n
                                if (total > com.apexstudio.app.data.megapack.AePresetImporter.MAX_FILE_BYTES) break
                                out.write(chunk, 0, n)
                            }
                            out.toByteArray()
                        }
                    }.getOrNull() ?: ByteArray(0)
                    com.apexstudio.app.data.megapack.AePresetImporter.convert(name, bytes)
                }
            }
            aeConversions = convs
            aeChecked = convs.mapNotNull { it.preset?.id }.toSet()
            aeStep = 2
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent)
            .clickable { vm.closeMegaPackPanel() },
        contentAlignment = Alignment.BottomCenter
    ) {
        Box(modifier = Modifier.fillMaxWidth().clickable(enabled = false) {}) {
            MegaPackPanel(
                presets = mergedPresets,
                selectedClipName = selectedClip?.name,
                onClose = { vm.closeMegaPackPanel() },
                onImport = { importLauncher.launch(arrayOf("application/json", "application/octet-stream", "*/*")) },
                onExport = { exportLauncher.launch("apex-mega-pack.apexpreset") },
                onExportCcPack = { exportCcLauncher.launch("apex-cc-pack.apexpreset") },
                externalNote = fileNote,
                thumbSample = thumbSample,
                focusPresetId = state.megaFocusPresetId,
                projectName = project?.name,
                previewingPreset = state.megaPreview?.preset,
                onPreview = { preset -> vm.previewMegaPreset(preset) },
                onApplyPreview = {
                    val preview = state.megaPreview
                    when {
                        preview == null -> "Nothing is previewing"
                        preview.preset.framePresetId != null -> {
                            // Frames apply through the crop path (needs
                            // source dims); clear the preview first so
                            // the applied crop is what renders.
                            val preset = preview.preset
                            vm.cancelMegaPreview()
                            val clip = selectedClip
                            val cropPreset = VideoCropPreset.byId(preset.framePresetId)
                            val size = dims
                            when {
                                clip == null || project == null -> "Select a clip first"
                                cropPreset == null -> "Unknown frame"
                                size == null -> "Reading source size — try again in a moment"
                                vm.applyVideoCropPreset(project.id, clip, cropPreset, size.aspect) -> null
                                else -> "The selected clip changed — reopen and retry"
                            }
                        }
                        else -> vm.applyMegaPreview()
                    }
                },
                onCancelPreview = { vm.cancelMegaPreview() },
                onAddAePresets = { aeStep = 1 },
                onWipe = { pos -> vm.setMegaWipe(pos) },
                onSplitHere = {
                    val clip = selectedClip
                    val playhead = vm.livePlayheadMs()
                    when {
                        clip == null -> "Pehle ek video clip select karo"
                        playhead <= clip.timelineOffsetMs + 300L ||
                            playhead >= clip.timelineOffsetMs + clip.effectiveDurationMs() - 300L ->
                            "Playhead ko video ke darmiyan le jao, phir Split karo"
                        else -> { vm.splitClip(clip.id, playhead); null }
                    }
                }
            )
        }
        if (aeStep > 0) {
            Box(
                modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.6f))
                    .clickable(enabled = false) {},
                contentAlignment = Alignment.Center
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp)
                        .heightIn(max = 560.dp).clip(RoundedCornerShape(18.dp))
                        .background(ApexPalette.BgSurface).padding(16.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Add After Effects presets", color = ApexPalette.TextPrimary,
                            fontSize = 16.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f))
                        androidx.compose.material3.TextButton(onClick = { aeStep = 0 }) {
                            Text("Done", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    Text("1  Choose files      2  Review conversions      3  Save presets",
                        color = if (aeStep == 2) ApexPalette.NeonCyan else ApexPalette.TextTertiary,
                        fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(10.dp))
                    when (aeStep) {
                        1 -> {
                            Text("Choose up to 50 .ffx or .json files together, review each conversion, then save your selection to My Presets.",
                                color = ApexPalette.TextTertiary, fontSize = 12.sp)
                            Spacer(Modifier.height(12.dp))
                            Text("Choose AE Files", color = ApexPalette.BgDeep, fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(50))
                                    .background(ApexPalette.NeonCyan)
                                    .clickable { aeLauncher.launch(arrayOf("*/*")) }
                                    .padding(vertical = 14.dp),
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                        }
                        2 -> {
                            LazyColumn(modifier = Modifier.weight(1f, fill = false)) {
                                items(aeConversions.withIndex().toList(), key = { it.index }) { (_, conv) ->
                                    val preset = conv.preset
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)
                                    ) {
                                        androidx.compose.material3.Checkbox(
                                            checked = preset != null && preset.id in aeChecked,
                                            enabled = preset != null,
                                            onCheckedChange = { on ->
                                                if (preset != null) aeChecked =
                                                    if (on) aeChecked + preset.id else aeChecked - preset.id
                                            }
                                        )
                                        Column(Modifier.weight(1f)) {
                                            Text(conv.fileName, color = ApexPalette.TextPrimary,
                                                fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                            Text(
                                                when {
                                                    conv.error != null -> conv.error
                                                    else -> buildString {
                                                        if (conv.converted.isNotEmpty())
                                                            append("Converted: " + conv.converted.joinToString(", ") + ". ")
                                                        if (conv.approximated.isNotEmpty())
                                                            append("Approximately: " + conv.approximated.joinToString(", ") + ". ")
                                                        if (conv.leftOut.isNotEmpty())
                                                            append("Left out: " + conv.leftOut.joinToString(", ") + ".")
                                                    }.ifBlank { "Converted to an Apex colour look." }
                                                },
                                                color = if (conv.error != null) ApexPalette.NeonPink
                                                    else ApexPalette.TextTertiary,
                                                fontSize = 10.sp, maxLines = 4
                                            )
                                        }
                                    }
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            Text("Save ${aeChecked.size} to My Presets", color = ApexPalette.BgDeep,
                                fontSize = 14.sp, fontWeight = FontWeight.Bold,
                                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(50))
                                    .background(ApexPalette.NeonCyan)
                                    .clickable {
                                        val chosen = aeConversions.mapNotNull { it.preset }
                                            .filter { it.id in aeChecked }
                                        ioScope.launch {
                                            val added = withContext(Dispatchers.IO) {
                                                runCatching { presetRepo.add(chosen) }.getOrElse { -1 }
                                            }
                                            aeSavedCount = added
                                            userPresets = withContext(Dispatchers.IO) { presetRepo.load() }
                                            aeStep = 3
                                        }
                                    }
                                    .padding(vertical = 12.dp),
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                        }
                        else -> {
                            Text(
                                when {
                                    aeSavedCount > 0 -> "$aeSavedCount preset(s) saved to My Presets. Applied tab mein milenge."
                                    aeSavedCount < 0 -> "Save fail ho gaya — storage check karke dobara try karo."
                                    else -> "Koi naya preset save nahi hua (pehle se library mein thay)."
                                },
                                color = ApexPalette.TextPrimary, fontSize = 13.sp
                            )
                            Spacer(Modifier.height(12.dp))
                            Text("Done", color = ApexPalette.BgDeep, fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(50))
                                    .background(ApexPalette.NeonCyan)
                                    .clickable { aeStep = 0 }
                                    .padding(vertical = 12.dp),
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                        }
                    }
                }
            }
        }
    }
}
