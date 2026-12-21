package com.apexstudio.app.ui.screens.templates

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.apexstudio.app.data.template.ApexTemplate
import com.apexstudio.app.data.template.ApexTemplateCatalog
import com.apexstudio.app.data.template.ApexTemplateLoadResult
import com.apexstudio.app.data.template.ApexTemplateMath
import com.apexstudio.app.data.template.ApexTemplateProjectFactory
import com.apexstudio.app.ui.screens.editor.rememberTextFontFamily
import com.apexstudio.app.ui.theme.ApexPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext

/**
 * 512-template gallery: every template is its own card in a 2-column
 * grid with its real background demo image (Prince, 21 Dec 2026:
 * "sab one by one background demo image ke saath dikhen"), category
 * chips + search, tap a template for a
 * music + backdrop + text + slot-strip preview (single ExoPlayer), Apply
 * hands the template id back so Home opens the video picker and
 * ApexTemplateProjectFactory builds the project for the editor.
 *
 * Preview honesty: the gallery preview shows the real backdrop, title /
 * subtitle, slot timing and royalty music. The user's video, per-slot LUT
 * and FX colour grade land on Apply; the FX shader look is approximated
 * by its colour grade in preview and export alike (see factory KDoc).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ApexTemplatesScreen(
    onBack: () -> Unit,
    onUseTemplate: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val catalog by produceState<ApexTemplateLoadResult?>(initialValue = null) {
        value = withContext(Dispatchers.IO) { ApexTemplateCatalog.loadFromCode() }
    }
    val templates = catalog?.templates.orEmpty()

    var query by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf<String?>(null) }
    var selectedId by remember { mutableStateOf<String?>(null) }

    val categories = remember(templates) { templates.map { it.category }.distinct().sorted() }
    val filtered = remember(templates, query, selectedCategory) {
        val q = query.trim().lowercase()
        templates.filter { t ->
            (selectedCategory == null || t.category == selectedCategory) &&
                (q.isEmpty() ||
                    t.name.lowercase().contains(q) ||
                    t.category.lowercase().contains(q) ||
                    t.musicTrack.title.lowercase().contains(q))
        }
    }
    val selected = remember(templates, selectedId) {
        selectedId?.let { id -> templates.firstOrNull { it.id == id } }
    }

    // Single music preview player for the selected template. Created off
    // the composition path (WAV generation/copy is IO), released on
    // deselect, template change and leaving the screen.
    var player by remember { mutableStateOf<ExoPlayer?>(null) }
    var playerError by remember { mutableStateOf<String?>(null) }
    var positionMs by remember { mutableLongStateOf(0L) }

    LaunchedEffect(selected?.id) {
        player?.release()
        player = null
        playerError = null
        positionMs = 0L
        val template = selected ?: return@LaunchedEffect
        val file = withContext(Dispatchers.IO) {
            runCatching { ApexTemplateProjectFactory.musicFileFor(context, template) }.getOrNull()
        }
        if (file == null) {
            playerError = "Music preview unavailable"
            return@LaunchedEffect
        }
        player = runCatching {
            ExoPlayer.Builder(context).build().apply {
                setMediaItem(MediaItem.fromUri(android.net.Uri.fromFile(file)))
                repeatMode = Player.REPEAT_MODE_ONE
                prepare()
                play()
            }
        }.getOrElse {
            playerError = "Music preview unavailable"
            null
        }
    }
    LaunchedEffect(player) {
        val active = player ?: return@LaunchedEffect
        while (isActive) {
            positionMs = runCatching { active.currentPosition }.getOrDefault(0L)
            delay(200L)
        }
    }
    DisposableEffect(Unit) {
        onDispose { runCatching { player?.release() } }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ApexPalette.BgBase)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(ApexPalette.BgElevated)
            ) {
                Icon(
                    Icons.Default.ArrowBack,
                    contentDescription = "Back",
                    tint = ApexPalette.TextPrimary,
                    modifier = Modifier.size(26.dp)
                )
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "512 Templates",
                    color = ApexPalette.TextPrimary,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    if (catalog == null) "Templates load ho rahe hain…"
                    else "${templates.size} templates · 16 categories · music + theme background",
                    color = ApexPalette.TextSecondary,
                    fontSize = 12.sp
                )
            }
        }

        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 6.dp),
            placeholder = { Text("Search name, category, music") },
            singleLine = true,
            colors = TextFieldDefaults.colors(
                focusedContainerColor = ApexPalette.BgElevated,
                unfocusedContainerColor = ApexPalette.BgElevated,
                focusedTextColor = ApexPalette.TextPrimary,
                unfocusedTextColor = ApexPalette.TextPrimary,
                focusedIndicatorColor = Color(0xFF00E5FF),
                unfocusedIndicatorColor = ApexPalette.BorderGlass
            )
        )

        LazyRow(
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                FilterChip(
                    selected = selectedCategory == null,
                    onClick = { selectedCategory = null },
                    label = { Text("All") }
                )
            }
            items(categories) { category ->
                FilterChip(
                    selected = selectedCategory == category,
                    onClick = { selectedCategory = category },
                    label = { Text(category) }
                )
            }
        }

        val loaded = catalog
        if (loaded != null && !loaded.ok) {
            Text(
                "Catalog issues: ${loaded.errors.firstOrNull() ?: "unknown"}" +
                    if (loaded.skippedIds.isNotEmpty()) " · Skipped: ${loaded.skippedIds.size}" else "",
                color = Color(0xFFFFB4AB),
                fontSize = 12.sp,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)
            )
        }

        if (selected != null) {
            PreviewPanel(
                template = selected,
                positionMs = positionMs,
                playbackError = playerError,
                onApply = { onUseTemplate(selected.id) }
            )
        } else if (loaded != null) {
            Text(
                "Template tap karo — music + backdrop preview chalega, phir Apply par apni video chuno.",
                color = ApexPalette.TextSecondary,
                fontSize = 12.sp,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
            )
        }

        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentPadding = PaddingValues(14.dp, 6.dp, 14.dp, 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (loaded != null && filtered.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Text(
                        "No templates match this search",
                        color = ApexPalette.TextSecondary,
                        modifier = Modifier.padding(vertical = 24.dp)
                    )
                }
            }
            items(filtered, key = { it.id }) { template ->
                TemplateCard(
                    template = template,
                    selected = template.id == selectedId,
                    onClick = { selectedId = template.id },
                    onApply = { onUseTemplate(template.id) }
                )
            }
        }
    }
}

/** Real background demo image for one template (same backdrop file the
 * preview/editor/export use), decoded small on IO; gradient until ready. */
@Composable
private fun TemplateBackdropImage(
    template: ApexTemplate,
    modifier: Modifier = Modifier,
    alpha: Float = 1f
) {
    val context = LocalContext.current
    val backdrop by produceState<Bitmap?>(initialValue = null, template.id) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val file = ApexTemplateProjectFactory.backdropFileFor(context, template)
                BitmapFactory.decodeFile(
                    file.absolutePath,
                    BitmapFactory.Options().apply { inSampleSize = 4 }
                )
            }.getOrNull()
        }
    }
    Box(
        modifier = modifier.background(
            Brush.verticalGradient(
                listOf(
                    Color(template.themeBackground.fallbackStartArgb.toInt()),
                    Color(template.themeBackground.fallbackEndArgb.toInt())
                )
            )
        )
    ) {
        backdrop?.let { bitmap ->
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = "Template background demo",
                modifier = Modifier.matchParentSize().alpha(alpha),
                contentScale = ContentScale.Crop
            )
        }
    }
}

@Composable
private fun PreviewPanel(
    template: ApexTemplate,
    positionMs: Long,
    playbackError: String?,
    onApply: () -> Unit
) {
    val slotIndex = ApexTemplateMath.slotIndexAt(template, positionMs)
    val slot = template.clipSlots.getOrNull(slotIndex ?: 0)
    val fontFamily = rememberTextFontFamily(
        template.textStyle.fontFamily,
        template.textStyle.isBold,
        template.textStyle.isItalic
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(20.dp))
    ) {
        TemplateBackdropImage(
            template = template,
            modifier = Modifier.matchParentSize(),
            alpha = 0.85f
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                template.name,
                color = Color.White,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                "Shot ${(slotIndex ?: 0) + 1}/${template.slotCount} · " +
                    "${slot?.transition ?: "-"} · LUT ${slot?.filter ?: "-"} · " +
                    "FX ${slot?.effect ?: "-"} · x${slot?.speed ?: 1f}",
                color = Color.White.copy(alpha = 0.85f),
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            // Slot strip: widths follow exact slot durations, active shot lit.
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                template.clipSlots.forEachIndexed { index, s ->
                    Box(
                        modifier = Modifier
                            .weight(s.durationMs.toFloat())
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(
                                if (index == slotIndex) Color(0xFF00E5FF)
                                else Color.White.copy(alpha = 0.35f)
                            )
                    )
                }
            }
            Text(
                template.textStyle.sampleTitle,
                color = Color(template.textStyle.titleColorArgb.toInt()),
                fontFamily = fontFamily,
                fontWeight = if (template.textStyle.isBold) FontWeight.Bold else FontWeight.Normal,
                fontSize = (22f * template.textStyle.titleSizeScale).sp,
                letterSpacing = template.textStyle.letterSpacingEm.em,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                template.textStyle.sampleSubtitle,
                color = Color(template.textStyle.subtitleColorArgb.toInt()),
                fontFamily = fontFamily,
                fontStyle = if (template.textStyle.isItalic) FontStyle.Italic else FontStyle.Normal,
                fontSize = (13f * template.textStyle.subtitleSizeScale / 0.66f).sp,
                letterSpacing = template.textStyle.letterSpacingEm.em,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                "${template.musicTrack.title} · ${template.musicTrack.bpm} BPM · " +
                    "${template.totalDurationMs / 1000}s · ${template.aspectRatio}",
                color = Color.White.copy(alpha = 0.9f),
                fontSize = 11.sp
            )
            Text(
                "Preview: backdrop + music + text + slot timing. Apply ke baad apni video " +
                    "editor timeline par lagegi — LUT exact, FX colour-grade approximation.",
                color = Color.White.copy(alpha = 0.75f),
                fontSize = 11.sp
            )
            if (playbackError != null) {
                Text(playbackError, color = Color(0xFFFFB4AB), fontSize = 11.sp)
            }
            Button(onClick = onApply, modifier = Modifier.fillMaxWidth()) {
                Text("Apply — video chuno")
            }
        }
    }
}

@Composable
private fun TemplateCard(
    template: ApexTemplate,
    selected: Boolean,
    onClick: () -> Unit,
    onApply: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(ApexPalette.BgElevated)
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) Color(0xFF00E5FF) else ApexPalette.BorderGlass,
                shape = RoundedCornerShape(16.dp)
            )
            .clickable(onClick = onClick)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(0.8f)
                .clip(RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center
        ) {
            TemplateBackdropImage(
                template = template,
                modifier = Modifier.matchParentSize()
            )
            Text(
                template.textStyle.sampleTitle,
                color = Color(template.textStyle.titleColorArgb.toInt()),
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 10.dp)
            )
        }
        Text(
            template.name,
            color = ApexPalette.TextPrimary,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            "${template.category} · ${template.slotCount} clips · " +
                "${template.totalDurationMs / 1000}s · ${template.aspectRatio} · ${template.musicTrack.title}",
            color = ApexPalette.TextSecondary,
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            "Backdrop: ${template.themeBackground.name} · Font: ${template.textStyle.fontFamily}",
            color = ApexPalette.TextSecondary,
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = onApply) {
                Text("Apply", color = Color(0xFF00E5FF))
            }
        }
    }
}
