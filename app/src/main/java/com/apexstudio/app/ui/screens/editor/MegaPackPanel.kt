package com.apexstudio.app.ui.screens.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apexstudio.app.data.effect.CropSourceDimensions
import com.apexstudio.app.data.effect.VideoCropPreset
import com.apexstudio.app.data.effect.readCropSourceDimensions
import com.apexstudio.app.data.megapack.MegaCategory
import com.apexstudio.app.data.megapack.MegaGrade
import com.apexstudio.app.data.megapack.MegaPack
import com.apexstudio.app.data.megapack.MegaPreset
import com.apexstudio.app.presentation.state.EditorState
import com.apexstudio.app.presentation.viewmodel.EditorViewModel
import com.apexstudio.app.presentation.viewmodel.applyMegaPreset
import com.apexstudio.app.presentation.viewmodel.applyVideoCropPreset
import com.apexstudio.app.presentation.viewmodel.closeMegaPackPanel
import com.apexstudio.app.ui.theme.EditorPalette as ApexPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs

/**
 * Mega Pack browser (Beyond-Nova Phase 1; category-home redesign in
 * the count-expansion phase). Opens on a category home screen — one
 * large row per category with its live preset COUNT, in the design
 * language of a modern preset library — and tapping a category opens
 * its grid of large visual tiles. Tiles render a real preview of the
 * preset's payload: CC tiles show a grade swatch, FRAMES tiles draw
 * the actual aspect window, SHAKES tiles plot the keyframe path,
 * TEXTS tiles render "Aa" in the gallery style's colours. Search
 * flattens across all categories. Tapping a tile applies the preset
 * through the existing engines (see [applyMegaPreset]); FRAMES go
 * through the crop path, which needs the source dimensions read
 * first — exactly like the Crop tool.
 */
@Composable
fun MegaPackPanel(
    presets: List<MegaPreset> = MegaPack.presets,
    selectedClipName: String?,
    onApply: (MegaPreset) -> String?,
    onApplyFrame: (MegaPreset) -> String?,
    onClose: () -> Unit,
    onImport: () -> Unit = {},
    onExport: () -> Unit = {},
    externalNote: String? = null,
    modifier: Modifier = Modifier
) {
    var query by remember { mutableStateOf("") }
    var category by remember { mutableStateOf<MegaCategory?>(null) }
    var lastResult by remember { mutableStateOf<Pair<String, Pair<String, Boolean>>?>(null) }

    val counts = remember(presets) { presets.groupingBy { it.category }.eachCount() }
    val searching = query.isNotBlank()
    val visible = remember(presets, query, category) {
        val q = query.trim().lowercase(java.util.Locale.ROOT)
        presets.filter { p ->
            (searching || category == null || p.category == category) && megaPresetMatches(p, q)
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
            .heightIn(max = 560.dp)
            .clip(RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp))
            .background(ApexPalette.BgSurface)
            .border(1.dp, ApexPalette.BorderGlass, RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.weight(1f)) {
                Text("Mega Pack", color = ApexPalette.TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Text(
                    selectedClipName?.let { "Applies to: $it" } ?: "Select a clip to apply presets",
                    color = ApexPalette.TextTertiary, fontSize = 11.sp, maxLines = 1
                )
            }
            Text(
                "${presets.size} presets",
                color = ApexPalette.NeonCyan, fontSize = 13.sp, fontWeight = FontWeight.Bold
            )
            Icon(
                Icons.Default.Close, contentDescription = "Close Mega Pack",
                tint = ApexPalette.TextPrimary,
                modifier = Modifier.clickable { onClose() }.padding(6.dp)
            )
        }

        Spacer(Modifier.height(8.dp))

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
                Text("Import .apexpreset", fontSize = 11.sp)
            }
            androidx.compose.material3.TextButton(onClick = onExport) {
                Text("Export pack", fontSize = 11.sp)
            }
        }

        if (externalNote != null) {
            Text(externalNote, color = ApexPalette.NeonPink, fontSize = 11.sp)
            Spacer(Modifier.height(4.dp))
        }

        if (!searching && category == null) {
            // ---- Category home: one large row per category, with counts ----
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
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

            Spacer(Modifier.height(8.dp))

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
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(visible, key = { it.id }) { preset ->
                        MegaPresetTile(preset, lastResult?.takeIf { it.first == preset.id }?.second) {
                            val result = if (preset.framePresetId != null) onApplyFrame(preset) else onApply(preset)
                            lastResult = preset.id to
                                (if (result == null) ("Applied: ${preset.name}" to true) else (result to false))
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
        p.category.label.lowercase(java.util.Locale.ROOT).contains(q)

/** Deterministic accent pair per preset id (same palette family as the GL Pro registration). */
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

/** Approximate two-stop swatch for a grade: warmth drives the hue, tint the second stop, saturation the vividness. */
private fun gradeColors(g: MegaGrade): Pair<Color, Color> {
    val warmT = ((g.warmth + 1f) / 2f).coerceIn(0f, 1f)
    var c1 = lerp(Color(0xFF2B4A6F), Color(0xFFC96A24), warmT)
    var c2 = lerp(Color(0xFF7FB069), Color(0xFFD6336C), ((g.tint + 1f) / 2f).coerceIn(0f, 1f))
    val desat = ((1f - g.saturation) / 2f).coerceIn(0f, 1f) * 0.75f
    val gray = Color(0xFF8A8D91)
    c1 = lerp(c1, gray, desat)
    c2 = lerp(c2, gray, desat)
    val lift = (g.brightness * 0.25f).coerceIn(-0.2f, 0.25f)
    if (lift > 0f) {
        c1 = lerp(c1, Color.White, lift)
        c2 = lerp(c2, Color.White, lift)
    } else if (lift < 0f) {
        c1 = lerp(c1, Color.Black, -lift)
        c2 = lerp(c2, Color.Black, -lift)
    }
    return c1 to c2
}

@Composable
private fun MegaPresetTile(preset: MegaPreset, result: Pair<String, Boolean>? = null, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(ApexPalette.BgElevated)
            .clickable { onClick() }
            .padding(8.dp)
    ) {
        MegaTileVisual(preset)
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

@Composable
private fun MegaTileVisual(preset: MegaPreset) {
    val shape = RoundedCornerShape(8.dp)
    when (preset.category) {
        MegaCategory.CCS -> {
            val (a, b) = gradeColors(preset.grade ?: MegaGrade())
            Box(
                Modifier.fillMaxWidth().height(56.dp).clip(shape)
                    .background(Brush.horizontalGradient(listOf(a, b)))
            )
        }
        MegaCategory.FRAMES -> {
            val ratio = VideoCropPreset.byId(preset.framePresetId)?.aspectRatio
            Box(
                Modifier.fillMaxWidth().height(56.dp).clip(shape).background(ApexPalette.BgDeep),
                contentAlignment = Alignment.Center
            ) {
                if (ratio != null) {
                    Box(
                        Modifier.fillMaxHeight(0.72f).aspectRatio(ratio)
                            .border(1.5.dp, ApexPalette.NeonCyan, RoundedCornerShape(3.dp))
                    )
                } else {
                    Text(preset.framePresetId ?: "", color = ApexPalette.NeonCyan, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        MegaCategory.SHAKES -> {
            Canvas(
                Modifier.fillMaxWidth().height(56.dp).clip(shape).background(ApexPalette.BgDeep)
            ) {
                val keys = preset.keyframes
                if (keys.size > 1) {
                    val maxT = keys.maxOf { it.timeMs }.coerceAtLeast(1L).toFloat()
                    val maxAmp = keys.maxOf { maxOf(abs(it.translateX), abs(it.translateY)) }.coerceAtLeast(0.01f)
                    val path = Path()
                    keys.forEachIndexed { i, k ->
                        val x = size.width * (k.timeMs / maxT)
                        val y = size.height / 2f - (k.translateY / maxAmp) * (size.height / 2f - 5f)
                        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    }
                    drawPath(path, color = Color(0xFF00E5FF), style = Stroke(width = 2f))
                    val pathX = Path()
                    keys.forEachIndexed { i, k ->
                        val x = size.width * (k.timeMs / maxT)
                        val y = size.height / 2f - (k.translateX / maxAmp) * (size.height / 2f - 5f)
                        if (i == 0) pathX.moveTo(x, y) else pathX.lineTo(x, y)
                    }
                    drawPath(pathX, color = Color(0xFFFF2D55), style = Stroke(width = 1.5f))
                }
            }
        }
        MegaCategory.TEXTS -> {
            val style = com.apexstudio.app.data.text.TextStyleGallery.find(preset.textStyleId)
            val fg = style?.let { Color((it.gradientStartArgb ?: it.colorArgb).toInt()) } ?: ApexPalette.TextPrimary
            val bg = style?.bgArgb?.let { Color(it.toInt()) } ?: ApexPalette.BgDeep
            Box(
                Modifier.fillMaxWidth().height(56.dp).clip(shape).background(bg),
                contentAlignment = Alignment.Center
            ) {
                Text("Aa", color = fg, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            }
        }
        MegaCategory.EFFECTS, MegaCategory.TRANSITIONS -> {
            val (a, b) = accentPair(preset.id)
            Box(
                Modifier.fillMaxWidth().height(56.dp).clip(shape)
                    .background(Brush.horizontalGradient(listOf(a, b)))
            ) {
                val badge = when (preset.category) {
                    MegaCategory.TRANSITIONS -> "${preset.transitionDurationMs} ms"
                    else -> com.apexstudio.app.data.fx.FxPreset.byId(preset.fxId ?: "")?.label ?: ""
                }
                if (badge.isNotEmpty()) {
                    Text(
                        badge, color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.align(Alignment.BottomStart).padding(6.dp)
                    )
                }
            }
        }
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
    return out.toString(Charsets.UTF_8)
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

    val importLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            ioScope.launch {
                val outcome = withContext(Dispatchers.IO) {
                    val text = runCatching {
                        context.contentResolver.openInputStream(uri)
                            ?.let { readBoundedText(it, PRESET_FILE_CAP_BYTES) }
                    }.getOrNull()
                    when {
                        text == null ->
                            "Import failed: the file could not be read (or is larger than 4 MB)" to null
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
                onApply = { preset -> vm.applyMegaPreset(preset) },
                onApplyFrame = { preset ->
                    val clip = selectedClip
                    val cropPreset = VideoCropPreset.byId(preset.framePresetId)
                    val size = dims
                    when {
                        clip == null || project == null -> "Select a clip first"
                        cropPreset == null -> "Unknown frame"
                        size == null -> "Reading source size — try again in a moment"
                        // applyVideoCropPreset returns true on success
                        // (same contract as the Crop tool's caller).
                        vm.applyVideoCropPreset(project.id, clip, cropPreset, size.aspect) -> null
                        else -> "The selected clip changed — reopen and retry"
                    }
                },
                onClose = { vm.closeMegaPackPanel() },
                onImport = { importLauncher.launch(arrayOf("application/json", "application/octet-stream", "*/*")) },
                onExport = { exportLauncher.launch("apex-mega-pack.apexpreset") },
                externalNote = fileNote
            )
        }
    }
}
