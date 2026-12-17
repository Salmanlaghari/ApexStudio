package com.apexstudio.app.ui.screens.community

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.apexstudio.app.data.packs.MegaItemDownloads
import com.apexstudio.app.data.packs.OfficialMegaPack
import com.apexstudio.app.data.packs.download.MegaPreviewCatalog
import com.apexstudio.app.data.packs.download.PackManager
import com.apexstudio.app.data.packs.download.PackManifestRepo
import com.apexstudio.app.data.packs.download.PackPreviewCatalogs
import com.apexstudio.app.data.packs.download.PreviewCatalog
import com.apexstudio.app.data.packs.download.ZipItemDownloader
import com.apexstudio.app.data.stickers.Sticker749Pack
import com.apexstudio.app.data.stickers.TextPack
import com.apexstudio.app.ui.components.BlurLockOverlay
import com.apexstudio.app.ui.components.CircleDownloadProgress
import com.apexstudio.app.ui.components.PackPreviewSprite
import com.apexstudio.app.ui.components.blurWhenLocked
import com.apexstudio.app.ui.components.loadPreviewSheet
import com.apexstudio.app.ui.screens.editor.BlurPreviewPackGrid
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Community official packs & features — sab ke sab yahan show hote hain
 * (Prince, 17 Dec 2026): Mega Pack, Stickers 749, Text Pack, Laghari 078,
 * bundled features (Transitions, Featured Effects) aur manifest ke saare
 * on-demand packs. Ek hi easy logic: preview blur type jab tak download na
 * ho, click par circle progress, download ke baad saaf usable look.
 * Browse public hai; download/use par sign-in rule barqarar hai.
 */
@Composable
fun OfficialPacksSection(
    requireSignIn: ((() -> Unit) -> Unit),
    onUseNow: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val manifestPacks by PackManager.packsState.collectAsState()

    var megaInstalled by remember { mutableStateOf(false) }
    var stickersCount by remember { mutableStateOf(0) }
    var textCount by remember { mutableStateOf(0) }
    var megaProgress by remember { mutableStateOf<Int?>(null) }
    var stickersProgress by remember { mutableStateOf<Int?>(null) }
    var textProgress by remember { mutableStateOf<Int?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var expanded by remember { mutableStateOf<String?>(null) }

    var stickersCatalog by remember { mutableStateOf<PreviewCatalog?>(null) }
    var textCatalog by remember { mutableStateOf<PreviewCatalog?>(null) }
    var megaCatalog by remember { mutableStateOf<MegaPreviewCatalog?>(null) }
    var stickersDownloaded by remember { mutableStateOf<Set<String>>(emptySet()) }
    var textDownloaded by remember { mutableStateOf<Set<String>>(emptySet()) }
    val sheets = remember { mutableStateMapOf<String, ImageBitmap?>() }

    LaunchedEffect(Unit) {
        PackManager.refresh(context)
        withContext(Dispatchers.IO) {
            megaInstalled = OfficialMegaPack.isInstalled(context)
            stickersCatalog = PackPreviewCatalogs.stickers(context)
            textCatalog = PackPreviewCatalogs.text(context)
            megaCatalog = PackPreviewCatalogs.mega(context)
            stickersDownloaded = stickersCatalog?.items
                ?.filter { ZipItemDownloader.isEntryDownloaded(context, Sticker749Pack.PACK_ID, it.entry()) }
                ?.map { it.id }?.toSet() ?: emptySet()
            textDownloaded = textCatalog?.items
                ?.filter { ZipItemDownloader.isEntryDownloaded(context, TextPack.PACK_ID, it.entry()) }
                ?.map { it.id }?.toSet() ?: emptySet()
            stickersCount = stickersDownloaded.size
            textCount = textDownloaded.size
            listOf("stickers749_0.webp", "textpack_0.webp", "mega_0.webp").forEach { name ->
                if (!sheets.containsKey(name)) sheets[name] = loadPreviewSheet(context, name)
            }
        }
    }

    fun downloadAll(kind: String) {
        error = null
        scope.launch {
            val result = when (kind) {
                "mega" -> { megaProgress = 0; OfficialMegaPack.download(context) { megaProgress = it } }
                "stickers" -> {
                    stickersProgress = 0
                    Sticker749Pack.download(context) { done, total ->
                        stickersProgress = if (total > 0) ((done * 100) / total).toInt() else 0
                    }
                }
                else -> { textProgress = 0; TextPack.download(context) { textProgress = it } }
            }
            megaProgress = null; stickersProgress = null; textProgress = null
            if (result == null) {
                withContext(Dispatchers.IO) {
                    megaInstalled = OfficialMegaPack.isInstalled(context)
                    stickersDownloaded = stickersCatalog?.items?.map { it.id }?.toSet() ?: stickersDownloaded
                    textDownloaded = textCatalog?.items?.map { it.id }?.toSet() ?: textDownloaded
                    stickersCount = stickersDownloaded.size
                    textCount = textDownloaded.size
                }
            } else {
                error = result
            }
        }
    }

    Column(modifier = modifier.testTag("official-packs-section")) {
        Text(
            text = "Official packs & features",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
        )
        Text(
            text = "Sab ke sab yahan hain. Blurred item par tap karo — sirf wohi download hoga, circle progress ke saath. Download ke baad saaf usable look.",
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp)
        )
        if (error != null) {
            Text(
                text = error ?: "",
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )
        }
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                OfficialPackCard(
                    testTag = "official-pack-mega",
                    title = "Mega Pack",
                    description = "592 filters + 125 templates",
                    meta = if (megaInstalled) "Downloaded" else "20 MB · item-wise bhi",
                    sheet = sheets["mega_0.webp"],
                    previewIndices = listOf(0, 40, 90, 150),
                    downloaded = megaInstalled,
                    progress = megaProgress,
                    downloadLabel = "Download all (20 MB)",
                    expandLabel = if (expanded == "mega") "Hide items" else "See all items",
                    onExpand = { expanded = if (expanded == "mega") null else "mega" },
                    onDownload = { requireSignIn { downloadAll("mega") } },
                    onUseNow = { requireSignIn { onUseNow(OfficialMegaPack.FIRST_TEMPLATE_ID) } }
                )
            }
            item {
                OfficialPackCard(
                    testTag = "official-pack-stickers",
                    title = "Stickers 749",
                    description = "749 stickers",
                    meta = "$stickersCount/749 downloaded · 25 MB all",
                    sheet = sheets["stickers749_0.webp"],
                    previewIndices = listOf(0, 20, 60, 120),
                    downloaded = stickersCount >= Sticker749Pack.EXPECTED_COUNT,
                    progress = stickersProgress,
                    downloadLabel = "Download all (25 MB)",
                    expandLabel = if (expanded == "stickers") "Hide items" else "See all items",
                    onExpand = { expanded = if (expanded == "stickers") null else "stickers" },
                    onDownload = { requireSignIn { downloadAll("stickers") } },
                    onUseNow = { requireSignIn { onUseNow("") } }
                )
            }
            item {
                OfficialPackCard(
                    testTag = "official-pack-text",
                    title = "Text Pack",
                    description = "1878 text styles",
                    meta = "$textCount/1878 downloaded · 49 MB all",
                    sheet = sheets["textpack_0.webp"],
                    previewIndices = listOf(0, 30, 80, 200),
                    downloaded = textCount >= TextPack.EXPECTED_COUNT,
                    progress = textProgress,
                    downloadLabel = "Download all (49 MB)",
                    expandLabel = if (expanded == "text") "Hide items" else "See all items",
                    onExpand = { expanded = if (expanded == "text") null else "text" },
                    onDownload = { requireSignIn { downloadAll("text") } },
                    onUseNow = { requireSignIn { onUseNow("") } }
                )
            }
            item {
                LaghariCard(onUseNow = { requireSignIn { onUseNow("") } })
            }
            item {
                IncludedFeatureCard(
                    testTag = "official-feature-transitions",
                    title = "Transitions",
                    description = "254 transitions",
                    icon = Icons.Default.SwapHoriz,
                    onUseNow = { requireSignIn { onUseNow("") } }
                )
            }
            item {
                IncludedFeatureCard(
                    testTag = "official-feature-effects",
                    title = "Featured Effects",
                    description = "Neon, cinematic, bokeh + more",
                    icon = Icons.Default.AutoAwesome,
                    onUseNow = { requireSignIn { onUseNow("") } }
                )
            }
            // Manifest ke saare on-demand packs bhi yahin — sab ke sab.
            items(manifestPacks.size) { index ->
                val item = manifestPacks[index]
                ManifestPackCard(
                    item = item,
                    onDownload = { requireSignIn { PackManager.download(context, item.pack.id) } },
                    onUseNow = { requireSignIn { onUseNow("") } }
                )
            }
        }

        when (expanded) {
            "stickers" -> BlurPreviewPackGrid(
                catalog = stickersCatalog,
                packId = Sticker749Pack.PACK_ID,
                packUrl = Sticker749Pack.PACK_URL,
                downloadedIds = stickersDownloaded,
                onDownloadedChanged = { stickersDownloaded = it; stickersCount = it.size },
                onAddItem = { requireSignIn { onUseNow("") } },
                canAdd = true,
                downloadAllLabel = "Download all (25 MB)",
                onDownloadAll = { onProgress ->
                    withContext(Dispatchers.IO) {
                        Sticker749Pack.download(context) { done, total ->
                            onProgress(if (total > 0) ((done * 100) / total).toInt() else 0)
                        }
                    }
                },
                searchPlaceholder = "Search 749 stickers…",
                testTagPrefix = "community-sticker749",
                modifier = Modifier.fillMaxWidth().height(400.dp).padding(horizontal = 4.dp),
                onBeforeDownload = requireSignIn
            )
            "text" -> BlurPreviewPackGrid(
                catalog = textCatalog,
                packId = TextPack.PACK_ID,
                packUrl = TextPack.PACK_URL,
                downloadedIds = textDownloaded,
                onDownloadedChanged = { textDownloaded = it; textCount = it.size },
                onAddItem = { requireSignIn { onUseNow("") } },
                canAdd = true,
                downloadAllLabel = "Download all (49 MB)",
                onDownloadAll = { onProgress ->
                    withContext(Dispatchers.IO) { TextPack.download(context, onProgress) }
                },
                searchPlaceholder = "Search 1878 text styles…",
                testTagPrefix = "community-textpack",
                modifier = Modifier.fillMaxWidth().height(400.dp).padding(horizontal = 4.dp),
                onBeforeDownload = requireSignIn
            )
            "mega" -> MegaItemsGrid(
                catalog = megaCatalog,
                requireSignIn = requireSignIn,
                onUseNow = onUseNow,
                onError = { error = it }
            )
        }
    }
}

@Composable
private fun PreviewStrip(sheet: ImageBitmap?, indices: List<Int>, downloaded: Boolean, progress: Int?) {
    Box(
        modifier = Modifier.fillMaxWidth().height(84.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFF1A2236))
    ) {
        Row(modifier = Modifier.fillMaxSize()) {
            indices.forEach { index ->
                PackPreviewSprite(
                    sheetBitmap = sheet,
                    index = index,
                    modifier = Modifier.weight(1f).fillMaxSize().blurWhenLocked(!downloaded)
                )
            }
        }
        BlurLockOverlay(
            downloaded = downloaded,
            progressPercent = progress,
            downloading = progress != null
        )
    }
}

@Composable
private fun OfficialPackCard(
    testTag: String,
    title: String,
    description: String,
    meta: String,
    sheet: ImageBitmap?,
    previewIndices: List<Int>,
    downloaded: Boolean,
    progress: Int?,
    downloadLabel: String,
    expandLabel: String,
    onExpand: () -> Unit,
    onDownload: () -> Unit,
    onUseNow: () -> Unit
) {
    Card(modifier = Modifier.width(220.dp).testTag(testTag)) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            PreviewStrip(sheet, previewIndices, downloaded, progress)
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(description, style = MaterialTheme.typography.bodyMedium)
            Text(meta, style = MaterialTheme.typography.bodySmall)
            OutlinedButton(
                onClick = onExpand,
                modifier = Modifier.fillMaxWidth().testTag("$testTag-expand")
            ) { Text(expandLabel) }
            when {
                progress != null -> Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center
                ) {
                    CircleDownloadProgress(percent = progress, testTag = "$testTag-progress")
                }
                downloaded -> Button(
                    onClick = onUseNow,
                    modifier = Modifier.fillMaxWidth().testTag("$testTag-use-now")
                ) { Text("Use now") }
                else -> Button(
                    onClick = onDownload,
                    modifier = Modifier.fillMaxWidth().testTag("$testTag-download")
                ) { Text(downloadLabel) }
            }
        }
    }
}

@Composable
private fun LaghariCard(onUseNow: () -> Unit) {
    Card(modifier = Modifier.width(220.dp).testTag("official-pack-laghari")) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            AsyncImage(
                model = "file:///android_asset/pack-previews/laghari078.webp",
                contentDescription = "Laghari 078 preview",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxWidth().height(84.dp)
                    .clip(RoundedCornerShape(10.dp))
            )
            Text("Laghari 078", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text("HD / Red Lips / Soft looks", style = MaterialTheme.typography.bodyMedium)
            Text("Included — download nahi chahiye", style = MaterialTheme.typography.bodySmall)
            Button(
                onClick = onUseNow,
                modifier = Modifier.fillMaxWidth().testTag("official-pack-laghari-use-now")
            ) { Text("Use now") }
        }
    }
}

@Composable
private fun IncludedFeatureCard(
    testTag: String,
    title: String,
    description: String,
    icon: ImageVector,
    onUseNow: () -> Unit
) {
    Card(modifier = Modifier.width(220.dp).testTag(testTag)) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier.fillMaxWidth().height(84.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF1A2236)),
                contentAlignment = Alignment.Center
            ) {
                androidx.compose.material3.Icon(
                    imageVector = icon,
                    contentDescription = title,
                    modifier = Modifier.size(40.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
            }
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(description, style = MaterialTheme.typography.bodyMedium)
            Text("Included", style = MaterialTheme.typography.bodySmall)
            Button(
                onClick = onUseNow,
                modifier = Modifier.fillMaxWidth().testTag("$testTag-use-now")
            ) { Text("Use now") }
        }
    }
}

@Composable
private fun ManifestPackCard(
    item: PackManager.PackUiItem,
    onDownload: () -> Unit,
    onUseNow: () -> Unit
) {
    val pack = item.pack
    val state = item.state
    val downloaded = state is PackManager.PackState.Downloaded ||
        state is PackManager.PackState.UpdateAvailable
    val progress = (state as? PackManager.PackState.Downloading)?.let {
        if (it.fraction >= 0f) (it.fraction * 100).toInt() else null
    }
    val downloading = state is PackManager.PackState.Downloading
    Card(modifier = Modifier.width(220.dp).testTag("official-pack-${pack.id}")) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier.fillMaxWidth().height(84.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF1A2236)),
                contentAlignment = Alignment.Center
            ) {
                androidx.compose.material3.Icon(
                    imageVector = Icons.Default.Movie,
                    contentDescription = pack.name,
                    modifier = Modifier.size(40.dp)
                        .blurWhenLocked(!downloaded && pack.isAvailable),
                    tint = MaterialTheme.colorScheme.primary
                )
                BlurLockOverlay(
                    downloaded = downloaded || !pack.isAvailable,
                    progressPercent = progress,
                    downloading = downloading
                )
            }
            Text(pack.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1)
            Text(pack.description, style = MaterialTheme.typography.bodyMedium, maxLines = 2)
            Text(
                text = when {
                    !pack.isAvailable -> "Coming soon"
                    downloaded -> "Downloaded"
                    else -> PackManifestRepo.formatSize(pack.sizeBytes) +
                        if (pack.itemCount > 0) " · ${pack.itemCount} items" else ""
                },
                style = MaterialTheme.typography.bodySmall
            )
            when {
                !pack.isAvailable -> OutlinedButton(
                    onClick = {},
                    enabled = false,
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Coming soon") }
                downloading -> Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center
                ) {
                    CircleDownloadProgress(percent = progress, testTag = "official-pack-${pack.id}-progress")
                }
                downloaded -> Button(
                    onClick = onUseNow,
                    modifier = Modifier.fillMaxWidth().testTag("official-pack-${pack.id}-use-now")
                ) { Text("Use now") }
                else -> Button(
                    onClick = onDownload,
                    modifier = Modifier.fillMaxWidth().testTag("official-pack-${pack.id}-download")
                ) {
                    Text(
                        if (state is PackManager.PackState.Failed) "Retry download"
                        else "Download (${PackManifestRepo.formatSize(pack.sizeBytes)})"
                    )
                }
            }
            if (state is PackManager.PackState.Failed) {
                Text(
                    state.reason,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 2
                )
            }
        }
    }
}

/** Mega Pack items: 592 filters + 125 templates, blur preview, item-wise circle download. */
@Composable
private fun MegaItemsGrid(
    catalog: MegaPreviewCatalog?,
    requireSignIn: ((() -> Unit) -> Unit),
    onUseNow: (String) -> Unit,
    onError: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var tab by remember { mutableStateOf("Filters") }
    var downloadedFilters by remember { mutableStateOf<Set<String>>(emptySet()) }
    var downloadedTemplates by remember { mutableStateOf<Set<String>>(emptySet()) }
    val itemProgress = remember { mutableStateMapOf<String, Int>() }
    val sheets = remember { mutableStateMapOf<Int, ImageBitmap?>() }

    LaunchedEffect(catalog) {
        withContext(Dispatchers.IO) {
            downloadedFilters = MegaItemDownloads.downloadedFilterIds(context)
            downloadedTemplates = MegaItemDownloads.downloadedTemplateIds(context)
            catalog?.sheets?.forEachIndexed { i, name ->
                if (!sheets.containsKey(i)) sheets[i] = loadPreviewSheet(context, name)
            }
        }
    }

    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Filters", "Templates").forEach { name ->
                val selected = tab == name
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .background(
                            if (selected) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceVariant
                        )
                        .clickable { tab = name }
                        .padding(horizontal = 14.dp, vertical = 7.dp)
                        .testTag("community-mega-tab-$name")
                ) {
                    Text(
                        text = if (name == "Filters") "Filters 592" else "Templates 125",
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                    )
                }
            }
            Spacer(Modifier.width(4.dp))
            Text(
                text = "${downloadedFilters.size} filters · ${downloadedTemplates.size} templates downloaded",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.align(Alignment.CenterVertically)
            )
        }
        Spacer(Modifier.height(8.dp))
        if (catalog == null) {
            Box(Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.Center) {
                CircleDownloadProgress(percent = null)
            }
            return@Column
        }
        LazyVerticalGrid(
            columns = GridCells.Fixed(4),
            modifier = Modifier.fillMaxWidth().height(400.dp).testTag("community-mega-grid"),
            contentPadding = PaddingValues(4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (tab == "Filters") {
                items(catalog.filters.withIndex().toList(), key = { it.value.id }) { indexed ->
                    val filter = indexed.value
                    val downloaded = filter.id in downloadedFilters
                    val progress = itemProgress[filter.id]
                    Column {
                        Box(
                            modifier = Modifier.aspectRatio(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xFF1A2236))
                                .clickable {
                                    if (downloaded) {
                                        requireSignIn { onUseNow("") }
                                    } else if (progress == null) {
                                        requireSignIn {
                                            itemProgress[filter.id] = 0
                                            scope.launch {
                                                val result = MegaItemDownloads.downloadFilter(context, filter) { pct ->
                                                    scope.launch(Dispatchers.Main) { itemProgress[filter.id] = pct }
                                                }
                                                itemProgress.remove(filter.id)
                                                if (result == null) {
                                                    downloadedFilters = downloadedFilters + filter.id
                                                } else onError(result)
                                            }
                                        }
                                    }
                                }
                                .testTag("community-mega-filter-${filter.id}")
                        ) {
                            PackPreviewSprite(
                                sheetBitmap = sheets[indexed.index / 256],
                                index = indexed.index,
                                cell = catalog.cell,
                                cols = catalog.cols,
                                modifier = Modifier.fillMaxSize().blurWhenLocked(!downloaded)
                            )
                            BlurLockOverlay(
                                downloaded = downloaded,
                                progressPercent = progress,
                                downloading = progress != null
                            )
                        }
                        Text(filter.name, style = MaterialTheme.typography.bodySmall, maxLines = 1)
                    }
                }
            } else {
                items(catalog.templates.withIndex().toList(), key = { it.value.id }) { indexed ->
                    val template = indexed.value
                    val spriteIndex = catalog.filters.size + indexed.index
                    val downloaded = template.id in downloadedTemplates
                    val progress = itemProgress[template.id]
                    Column {
                        Box(
                            modifier = Modifier.aspectRatio(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xFF1A2236))
                                .clickable {
                                    if (downloaded) {
                                        requireSignIn { onUseNow(template.id) }
                                    } else if (progress == null) {
                                        requireSignIn {
                                            itemProgress[template.id] = 0
                                            scope.launch {
                                                val result = MegaItemDownloads.downloadTemplate(context, catalog, template) { pct ->
                                                    scope.launch(Dispatchers.Main) { itemProgress[template.id] = pct }
                                                }
                                                itemProgress.remove(template.id)
                                                if (result == null) {
                                                    downloadedTemplates = downloadedTemplates + template.id
                                                    downloadedFilters = downloadedFilters + template.luts
                                                } else onError(result)
                                            }
                                        }
                                    }
                                }
                                .testTag("community-mega-template-${template.id}")
                        ) {
                            PackPreviewSprite(
                                sheetBitmap = sheets[spriteIndex / 256],
                                index = spriteIndex,
                                cell = catalog.cell,
                                cols = catalog.cols,
                                modifier = Modifier.fillMaxSize().blurWhenLocked(!downloaded)
                            )
                            BlurLockOverlay(
                                downloaded = downloaded,
                                progressPercent = progress,
                                downloading = progress != null
                            )
                        }
                        Text(template.name, style = MaterialTheme.typography.bodySmall, maxLines = 1)
                    }
                }
            }
        }
    }
}
