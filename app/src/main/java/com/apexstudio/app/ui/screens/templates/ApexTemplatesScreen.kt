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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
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
import com.apexstudio.app.data.background.WallpaperCatalogRepository
import com.apexstudio.app.data.packs.download.ManifestItemDownloads
import com.apexstudio.app.data.packs.download.PackManifestRepo
import com.apexstudio.app.data.packs.download.PackPreviewCatalogs
import com.apexstudio.app.data.template.ApexTemplate
import com.apexstudio.app.data.template.ApexClipSlot
import com.apexstudio.app.data.template.ApexMusicTrack
import com.apexstudio.app.data.template.ApexThemeBackground
import com.apexstudio.app.data.template.ApexTextStyle
import com.apexstudio.app.data.template.ApexTemplateMath
import com.apexstudio.app.data.template.ApexTemplateProjectFactory
import com.apexstudio.app.data.template.ApexTemplateLoadResult
import com.apexstudio.app.data.template.TemplateCatalogRepository
import com.apexstudio.app.data.template.TemplatePackage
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
    val catalog = remember { mutableStateOf<ApexTemplateLoadResult?>(null) }
    LaunchedEffect(Unit) {
        catalog.value = runCatching {
            withContext(Dispatchers.IO) {
                val packages = TemplateCatalogRepository.loadCatalog(context)
                val gallery = packages.map { p ->
                    ApexTemplate(
                        id = p.id,
                        name = p.name,
                        category = p.category,
                        aspectRatio = p.aspectRatio,
                        beatMs = p.recipe.beatMs,
                        clipSlots = p.recipe.slots.map { s ->
                            ApexClipSlot(
                                durationMs = s.durationMs,
                                transition = s.transition,
                                transitionDurationMs = s.transitionDurationMs,
                                effect = s.effect,
                                effectIntensity = s.effectIntensity,
                                speed = s.speed,
                                filter = s.filter,
                                filterIntensity = s.filterIntensity
                            )
                        },
                        musicTrack = ApexMusicTrack(
                            id = p.musicTrack.id,
                            source = p.musicTrack.source,
                            title = p.musicTrack.title,
                            bpm = p.musicTrack.bpm,
                            durationMs = p.musicTrack.durationMs
                        ),
                        themeBackground = ApexThemeBackground(
                            wallpaperAssetId = "",
                            assetPath = p.previewPath,
                            sha256 = p.previewImageSha256,
                            name = p.name,
                            fallbackStartArgb = p.recipe.themeBackground.fallbackStartArgb,
                            fallbackEndArgb = p.recipe.themeBackground.fallbackEndArgb,
                            inset = p.recipe.themeBackground.inset,
                            mode = p.recipe.themeBackground.mode
                        ),
                        textStyle = ApexTextStyle(
                            fontFamily = p.recipe.textStyle.fontFamily,
                            titleColorArgb = p.recipe.textStyle.titleColorArgb,
                            subtitleColorArgb = p.recipe.textStyle.subtitleColorArgb,
                            titleAnimation = p.recipe.textStyle.titleAnimation,
                            subtitleAnimation = p.recipe.textStyle.subtitleAnimation,
                            titleSizeScale = p.recipe.textStyle.titleSizeScale,
                            subtitleSizeScale = p.recipe.textStyle.subtitleSizeScale,
                            sampleTitle = p.recipe.textStyle.sampleTitle,
                            sampleSubtitle = p.recipe.textStyle.sampleSubtitle,
                            textAlign = p.recipe.textStyle.textAlign,
                            isBold = p.recipe.textStyle.isBold,
                            isItalic = p.recipe.textStyle.isItalic,
                            letterSpacingEm = 0f,
                            bgArgb = null,
                            titleX = p.recipe.textStyle.titleX,
                            titleY = p.recipe.textStyle.titleY,
                            subtitleX = p.recipe.textStyle.subtitleX,
                            subtitleY = p.recipe.textStyle.subtitleY
                        )
                    )
                }
                ApexTemplateLoadResult(gallery)
            }
        }.getOrNull()
    }
    val templates = catalog.value?.templates.orEmpty()

    val query = remember { mutableStateOf("") }
    val selectedCategory = remember { mutableStateOf<String?>(null) }
    // Prince, 21 Dec 2026: "Template 10/20/30 second Kaha hey?" —
    // duration is a first-class filter + badge, never buried.
    val selectedDurationSec = remember { mutableStateOf<Int?>(null) }
    val selectedId = remember { mutableStateOf<String?>(null) }

    val categories = remember(templates) { templates.map { it.category }.distinct().sorted() }
    val filtered = remember(templates, query.value, selectedCategory.value, selectedDurationSec.value) {
        val q = query.value.trim().lowercase()
        templates.filter { t ->
            (selectedDurationSec.value == null ||
                (t.totalDurationMs / 1000L).toInt() == selectedDurationSec.value) &&
            (selectedCategory.value == null || t.category == selectedCategory.value) &&
                (q.isEmpty() ||
                    t.name.lowercase().contains(q) ||
                    t.category.lowercase().contains(q) ||
                    t.musicTrack.title.lowercase().contains(q))
        }
    }
    val selected = remember(templates, selectedId.value) {
        selectedId.value?.let { id -> templates.firstOrNull { it.id == id } }
    }

    // Single music preview player for the selected template. Created off
    // the composition path (WAV generation/copy is IO), released on
    // deselect, template change and leaving the screen.
    val player = remember { mutableStateOf<ExoPlayer?>(null) }
    val playerError = remember { mutableStateOf<String?>(null) }
    val positionMs = remember { mutableLongStateOf(0L) }

    LaunchedEffect(selected?.id) {
        player.value?.release()
        player.value = null
        playerError.value = null
        positionMs.value = 0L
        val template = selected ?: return@LaunchedEffect
        val file = withContext(Dispatchers.IO) {
            runCatching { ApexTemplateProjectFactory.musicFileFor(context, template) }.getOrNull()
        }
        if (file == null) {
            playerError.value = "Music preview unavailable"
            return@LaunchedEffect
        }
        player.value = runCatching {
            ExoPlayer.Builder(context).build().apply {
                setMediaItem(MediaItem.fromUri(android.net.Uri.fromFile(file)))
                repeatMode = Player.REPEAT_MODE_ONE
                prepare()
                play()
            }
        }.getOrElse {
            playerError.value = "Music preview unavailable"
            null
        }
    }
    LaunchedEffect(player.value) {
        val active = player.value ?: return@LaunchedEffect
        while (isActive) {
            positionMs.value = runCatching { active.currentPosition }.getOrDefault(0L)
            delay(200L)
        }
    }
    DisposableEffect(Unit) {
        onDispose { runCatching { player.value?.release() } }
    }

    // Prince, 21 Dec 2026: ek template full screen full view, top
    // chhota, live demo real image background, Apply preview mein.
    if (selected != null) {
        TemplateFullScreenPreview(
            template = selected,
            positionMs = positionMs.value,
            playbackError = playerError.value,
            onBack = { selectedId.value = null },
            onApply = { onUseTemplate(selected.id) }
        )
        return
    }

    // Prince, 21 Dec 2026: "scroll karte waqt top wale sare items
    // upar jate jayen" + "layout mein full view do" — ONE scrolling
    // list: header, search, duration/category chips and help are
    // full-span items INSIDE the grid, so everything scrolls away
    // and each template card gets the full screen width.
    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        modifier = modifier
            .fillMaxSize()
            .background(ApexPalette.BgBase)
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentPadding = PaddingValues(14.dp, 8.dp, 14.dp, 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Row(
                modifier = Modifier.fillMaxWidth(),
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
                        "1000+ Templates",
                        color = ApexPalette.TextPrimary,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        if (catalog.value == null) "Templates load ho rahe hain…"
                        else "${templates.size} templates · 10 sec / 15 sec / 30 sec · music + theme background",
                        color = ApexPalette.TextSecondary,
                        fontSize = 12.sp
                    )
                }
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) {
            OutlinedTextField(
                value = query.value,
                onValueChange = { query.value = it },
                modifier = Modifier.fillMaxWidth(),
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
        }
        // Duration filter: 10 / 15 / 30 sec wazeh, ek tap par.
        item(span = { GridItemSpan(maxLineSpan) }) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FilterChip(
                        selected = selectedDurationSec == null,
                        onClick = { selectedDurationSec = null },
                        label = { Text("Sab durations") }
                    )
                }
                items(listOf(10, 15, 30)) { sec ->
                    FilterChip(
                        selected = selectedDurationSec == sec,
                        onClick = { selectedDurationSec = sec },
                        label = { Text("$sec sec") }
                    )
                }
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
        }
        val loaded = catalog
        if (loaded != null && !loaded.ok) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    "Catalog issues: ${loaded.errors.firstOrNull() ?: "unknown"}" +
                        if (loaded.skippedIds.isNotEmpty()) " · Skipped: ${loaded.skippedIds.size}" else "",
                    color = Color(0xFFFFB4AB),
                    fontSize = 12.sp
                )
            }
        }
        if (loaded != null) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    "Template tap karo — full screen live demo chalega, phir Apply par apni video chuno.",
                    color = ApexPalette.TextSecondary,
                    fontSize = 12.sp
                )
            }
        }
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

/** Real background demo image for one template. Prince, 21 Dec 2026:
 * "live demo real image background add nahi hua" — the generated
 * gradient is NOT the demo. Order: installed real wallpaper file,
 * else the bundled sprite thumbnail cropped from the actual pack
 * artwork (real image, instant), else the generated backdrop. */
@Volatile
private var wallpaperSheetCache: Bitmap? = null

private fun wallpaperSpriteBitmap(context: android.content.Context, wallpaperId: String): Bitmap? {
    val catalog = PackPreviewCatalogs.manifestItemCatalog(
        context, WallpaperCatalogRepository.PACK_ID
    ) ?: return null
    val index = catalog.items.indexOfFirst { it.id == wallpaperId }
    if (index < 0 || catalog.sheets.isEmpty()) return null
    val sheet = wallpaperSheetCache ?: synchronized(ApexTemplatesScreenLock) {
        wallpaperSheetCache ?: runCatching {
            context.assets.open("pack-previews/${catalog.sheets[0]}").use {
                BitmapFactory.decodeStream(it)
            }
        }.getOrNull().also { wallpaperSheetCache = it }
    } ?: return null
    val cell = catalog.cell
    val x = (index % catalog.cols) * cell
    val y = (index / catalog.cols) * cell
    if (x + cell > sheet.width || y + cell > sheet.height) return null
    return runCatching { Bitmap.createBitmap(sheet, x, y, cell, cell) }.getOrNull()
}

private object ApexTemplatesScreenLock

@Composable
private fun TemplateBackdropImage(
    template: ApexTemplate,
    modifier: Modifier = Modifier,
    alpha: Float = 1f,
    refreshKey: Int = 0
) {
    val context = LocalContext.current
    val backdrop = produceState<Bitmap?>(initialValue = null, template.id, refreshKey.value) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val installed = if (template.themeBackground.mode == "WALLPAPER") {
                    WallpaperCatalogRepository.resolveInstalledWallpaper(
                        context, template.themeBackground.wallpaperAssetId
                    )
                } else null
                when {
                    installed != null -> BitmapFactory.decodeFile(
                        installed.file.absolutePath,
                        BitmapFactory.Options().apply { inSampleSize = 2 }
                    )
                    template.themeBackground.mode == "WALLPAPER" ->
                        wallpaperSpriteBitmap(
                            context, template.themeBackground.wallpaperAssetId
                        ) ?: BitmapFactory.decodeFile(
                            ApexTemplateProjectFactory.backdropFileFor(context, template)
                                .absolutePath,
                            BitmapFactory.Options().apply { inSampleSize = 4 }
                        )
                    else -> {
                        // Template card preview image (remote URL / cached preview).
                        // The procedural opaque gradient is the offline / failure fallback.
                        val assetPath = template.themeBackground.assetPath
                        var assetBitmap: Bitmap? = null
                        if (assetPath.isNotEmpty()) {
                            assetBitmap = runCatching {
                                context.assets.open(assetPath).use { stream ->
                                    BitmapFactory.decodeStream(stream)
                                }
                            }.getOrNull()
                        }
                        assetBitmap ?: BitmapFactory.decodeFile(
                            ApexTemplateProjectFactory.backdropFileFor(context, template)
                                .absolutePath,
                            BitmapFactory.Options().apply { inSampleSize = 4 }
                        )
                    }
                }
            }.getOrNull()
        }
    }.collectAsState().value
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

/** Full-screen live preview (Prince, 21 Dec 2026): one template,
 * full view, small top bar, real image background filling the
 * screen, live title/subtitle/slot timing with the music, and a
 * big Apply button pinned at the bottom — Apply hamesha dikhe. */
@Composable
private fun TemplateFullScreenPreview(
    template: ApexTemplate,
    positionMs: Long,
    playbackError: String?,
    onBack: () -> Unit,
    onApply: () -> Unit
) {
    val context = LocalContext.current
    val slotIndex = ApexTemplateMath.slotIndexAt(template, positionMs)
    val slot = template.clipSlots.getOrNull(slotIndex ?: 0)
    val fontFamily = rememberTextFontFamily(
        template.textStyle.fontFamily,
        template.textStyle.isBold,
        template.textStyle.isItalic
    )
    val refreshKey = remember(template.id) { mutableIntStateOf(0) }
    val downloading = remember(template.id) { mutableStateOf(false) }

    // Live real image: if this template's wallpaper is not on the
    // phone yet, download ONLY that one item (SHA-verified) so the
    // full-screen demo and the applied project use the real photo,
    // not the gradient. Sprite thumbnail shows meanwhile.
    LaunchedEffect(template.id) {
        if (template.themeBackground.mode != "WALLPAPER") return@LaunchedEffect
        val installed = withContext(Dispatchers.IO) {
            WallpaperCatalogRepository.resolveInstalledWallpaper(
                context, template.themeBackground.wallpaperAssetId
            )
        }
        if (installed != null) return@LaunchedEffect
        downloading.value = true
        runCatching {
            val pack = PackManifestRepo.fetchManifest(context).packs
                .firstOrNull { it.id == WallpaperCatalogRepository.PACK_ID }
            val catalog = withContext(Dispatchers.IO) {
                PackPreviewCatalogs.manifestItemCatalog(
                    context, WallpaperCatalogRepository.PACK_ID
                )
            }
            val item = catalog?.items?.firstOrNull {
                it.id == template.themeBackground.wallpaperAssetId
            }
            if (pack != null && catalog != null && item != null) {
                val error = ManifestItemDownloads.downloadItem(context, pack, catalog, item)
                if (error == null) refreshKey.value++
            }
        }
        downloading.value = false
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ApexPalette.BgBase)
    ) {
        TemplateBackdropImage(
            template = template,
            modifier = Modifier.matchParentSize(),
            refreshKey = refreshKey.value
        )
        // Readability scrim, heavier at top/bottom edges only.
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color.Black.copy(alpha = 0.45f),
                            Color.Transparent,
                            Color.Transparent,
                            Color.Black.copy(alpha = 0.65f)
                        )
                    )
                )
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            // Small top bar.
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.Black.copy(alpha = 0.45f))
                ) {
                    Icon(
                        Icons.Default.ArrowBack,
                        contentDescription = "Back",
                        tint = Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        template.name,
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        "${template.category} · ${template.totalDurationMs / 1000}s · " +
                            "${template.aspectRatio} · ${template.musicTrack.title} · " +
                            "${template.musicTrack.bpm} BPM",
                        color = Color.White.copy(alpha = 0.85f),
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (downloading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = Color(0xFF00E5FF),
                        strokeWidth = 2.dp
                    )
                }
            }

            Spacer(Modifier.weight(1f))

            // Live demo text, centre of the full frame.
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    template.textStyle.sampleTitle,
                    color = Color(template.textStyle.titleColorArgb.toInt()),
                    fontFamily = fontFamily,
                    fontWeight = if (template.textStyle.isBold) FontWeight.Bold
                    else FontWeight.Normal,
                    fontSize = (34f * template.textStyle.titleSizeScale).sp,
                    letterSpacing = template.textStyle.letterSpacingEm.em,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    template.textStyle.sampleSubtitle,
                    color = Color(template.textStyle.subtitleColorArgb.toInt()),
                    fontFamily = fontFamily,
                    fontStyle = if (template.textStyle.isItalic) FontStyle.Italic
                    else FontStyle.Normal,
                    fontSize = (18f * template.textStyle.subtitleSizeScale / 0.66f).sp,
                    letterSpacing = template.textStyle.letterSpacingEm.em,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(Modifier.weight(1f))

            Text(
                "Shot ${(slotIndex ?: 0) + 1}/${template.slotCount} · " +
                    "${slot?.transition ?: "-"} · LUT ${slot?.filter ?: "-"} · " +
                    "FX ${slot?.effect ?: "-"} · x${slot?.speed ?: 1f}",
                color = Color.White.copy(alpha = 0.9f),
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(8.dp))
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
            if (playbackError != null) {
                Spacer(Modifier.height(6.dp))
                Text(playbackError, color = Color(0xFFFFB4AB), fontSize = 11.sp)
            }
            Spacer(Modifier.height(14.dp))
            Button(
                onClick = onApply,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
            ) {
                Text("Apply — video chuno", fontSize = 17.sp, fontWeight = FontWeight.Bold)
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
                .aspectRatio(0.5625f)
                .clip(RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center
        ) {
            TemplateBackdropImage(
                template = template,
                modifier = Modifier.matchParentSize()
            )
            // Duration badge: 10 / 15 / 30 sec sab se pehle dikhe.
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(12.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color(0xFF00E5FF))
                    .padding(horizontal = 14.dp, vertical = 6.dp)
            ) {
                Text(
                    "${template.totalDurationMs / 1000}s",
                    color = Color.Black,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Text(
                template.textStyle.sampleTitle,
                color = Color(template.textStyle.titleColorArgb.toInt()),
                fontSize = 24.sp,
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
            "${template.totalDurationMs / 1000} sec · ${template.category} · " +
                "${template.slotCount} clips · ${template.aspectRatio}",
            color = Color(0xFF00E5FF),
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 2
        )
        Text(
            "Music: ${template.musicTrack.title} · Backdrop: ${template.themeBackground.name} · " +
                "Font: ${template.textStyle.fontFamily}",
            color = ApexPalette.TextSecondary,
            fontSize = 13.sp,
            maxLines = 2
        )
        Button(onClick = onApply, modifier = Modifier.fillMaxWidth().height(50.dp)) {
            Text(
                "Apply — ${template.totalDurationMs / 1000} sec template",
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}
