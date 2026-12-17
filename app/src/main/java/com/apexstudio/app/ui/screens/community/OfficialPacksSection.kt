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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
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
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.apexstudio.app.data.packs.MegaItemDownloads
import com.apexstudio.app.data.packs.OfficialMegaPack
import com.apexstudio.app.data.packs.download.ManifestItemDownloads
import com.apexstudio.app.data.packs.download.MegaPreviewCatalog
import com.apexstudio.app.data.packs.download.PackManager
import com.apexstudio.app.data.packs.download.PackManifestRepo
import com.apexstudio.app.data.packs.download.PackPreviewCatalogs
import com.apexstudio.app.data.packs.download.PreviewCatalog
import com.apexstudio.app.data.packs.download.PreviewItem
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
 * (Prince, 17 Dec 2026): Vertical full-width list. Har card par "See all items" dabao —
 * har item alag one-by-one download hota hai, blur preview par tap, circle progress,
 * phir saaf usable. Download all sirf optional hai.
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

    // Manifest item-wise packs state
    val manifestCatalogs = remember { mutableStateMapOf<String, PreviewCatalog>() }
    val manifestDownloadedIds = remember { mutableStateMapOf<String, Set<String>>() }
    val manifestSheets = remember { mutableStateMapOf<String, ImageBitmap?>() }
    val manifestItemProgress = remember { mutableStateMapOf<String, Int>() }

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
            // Preload manifest item-wise packs
            listOf("lut-filters-vol-01", "apexstudio-wallpapers-vol-01").forEach { packId ->
                val catalog = PackPreviewCatalogs.manifestItemCatalog(context, packId)
                catalog?.let {
                    manifestCatalogs[packId] = it
                    manifestDownloadedIds[packId] = ManifestItemDownloads.downloadedItemIds(context, packId, it)
                    if (it.sheets.isNotEmpty()) {
                        manifestSheets[packId] = loadPreviewSheet(context, it.sheets[0])
                    }
                }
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

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .testTag("official-packs-section"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Official packs & features",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = "Sab full view mein, vertical list. Har card par 'See all items' dabao — har item alag one-by-one download hota hai, blur preview par tap, circle progress, phir saaf usable. Download all sirf optional hai.",
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.fillMaxWidth()
        )
        if (error != null) {
            Text(
                text = error ?: "",
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.fillMaxWidth()
            )
        }

        // Mega Pack card
        OfficialPackCard(
            testTag = "official-pack-mega",
            title = "Mega Pack",
            description = "592 filters + 125 templates = 717 items",
            meta = if (megaInstalled) "Downloaded" else "717 items · har item alag download hota hai",
            sheet = sheets["mega_0.webp"],
            previewIndices = listOf(0, 40, 90, 150),
            downloaded = megaInstalled,
            progress = megaProgress,
            expandLabel = if (expanded == "mega") "Hide items" else "See all 717 items — download one by one",
            onExpand = { expanded = if (expanded == "mega") null else "mega" },
            onDownloadAll = { requireSignIn { downloadAll("mega") } },
            onUseNow = { requireSignIn { onUseNow(OfficialMegaPack.FIRST_TEMPLATE_ID) } },
            downloadAllLabel = "Download all (20 MB) — optional, zaroori nahi",
            itemCount = 717,
            downloadedCount = if (megaInstalled) 717 else 0
        )
        if (expanded == "mega") {
            MegaItemsGrid(
                catalog = megaCatalog,
                requireSignIn = requireSignIn,
                onUseNow = onUseNow,
                onError = { error = it }
            )
        }

        // Stickers 749 card
        OfficialPackCard(
            testTag = "official-pack-stickers",
            title = "Stickers 749",
            description = "749 stickers",
            meta = "$stickersCount/749 downloaded · har item alag download hota hai",
            sheet = sheets["stickers749_0.webp"],
            previewIndices = listOf(0, 20, 60, 120),
            downloaded = stickersCount >= Sticker749Pack.EXPECTED_COUNT,
            progress = stickersProgress,
            expandLabel = if (expanded == "stickers") "Hide items" else "See all 749 items — download one by one",
            onExpand = { expanded = if (expanded == "stickers") null else "stickers" },
            onDownloadAll = { requireSignIn { downloadAll("stickers") } },
            onUseNow = { requireSignIn { onUseNow("") } },
            downloadAllLabel = "Download all (25 MB) — optional, zaroori nahi",
            itemCount = 749,
            downloadedCount = stickersCount
        )
        if (expanded == "stickers") {
            BlurPreviewPackGrid(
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
        }

        // Text Pack card
        OfficialPackCard(
            testTag = "official-pack-text",
            title = "Text Pack",
            description = "1878 text styles",
            meta = "$textCount/1878 downloaded · har item alag download hota hai",
            sheet = sheets["textpack_0.webp"],
            previewIndices = listOf(0, 30, 80, 200),
            downloaded = textCount >= TextPack.EXPECTED_COUNT,
            progress = textProgress,
            expandLabel = if (expanded == "text") "Hide items" else "See all 1878 items — download one by one",
            onExpand = { expanded = if (expanded == "text") null else "text" },
            onDownloadAll = { requireSignIn { downloadAll("text") } },
            onUseNow = { requireSignIn { onUseNow("") } },
            downloadAllLabel = "Download all (49 MB) — optional, zaroori nahi",
            itemCount = 1878,
            downloadedCount = textCount
        )
        if (expanded == "text") {
            BlurPreviewPackGrid(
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
        }

        // Laghari 078 card
        LaghariCard(onUseNow = { requireSignIn { onUseNow("") } })

        // Transitions card
        IncludedFeatureCard(
            testTag = "official-feature-transitions",
            title = "Transitions",
            description = "254 transitions",
            icon = Icons.Default.SwapHoriz,
            onUseNow = { requireSignIn { onUseNow("") } }
        )

        // Featured Effects card
        IncludedFeatureCard(
            testTag = "official-feature-effects",
            title = "Featured Effects",
            description = "Neon, cinematic, bokeh + more",
            icon = Icons.Default.AutoAwesome,
            onUseNow = { requireSignIn { onUseNow("") } }
        )

        // Manifest packs
        manifestPacks.forEach { item ->
            val pack = item.pack
            val isItemWiseManifest = pack.id == "lut-filters-vol-01" || pack.id == "apexstudio-wallpapers-vol-01"
            val catalog = manifestCatalogs[pack.id]
            val downloadedIds = manifestDownloadedIds[pack.id] ?: emptySet()
            val sheet = manifestSheets[pack.id]
            val downloadedCount = downloadedIds.size
            val totalItems = catalog?.items?.size ?: pack.itemCount
            val isExpanded = expanded == pack.id
            val isFullyDownloaded = item.state is PackManager.PackState.Downloaded || item.state is PackManager.PackState.UpdateAvailable

            ManifestPackCard(
                item = item,
                isItemWiseManifest = isItemWiseManifest,
                catalog = catalog,
                downloadedIds = downloadedIds,
                sheet = sheet,
                downloadedCount = downloadedCount,
                totalItems = totalItems,
                isExpanded = isExpanded,
                isFullyDownloaded = isFullyDownloaded,
                onExpand = {
                    if (isItemWiseManifest) {
                        expanded = if (expanded == pack.id) null else pack.id
                        // Lazy load catalog if not already loaded
                        if (catalog == null) {
                            scope.launch(Dispatchers.IO) {
                                val loadedCatalog = PackPreviewCatalogs.manifestItemCatalog(context, pack.id)
                                loadedCatalog?.let {
                                    manifestCatalogs[pack.id] = it
                                    manifestDownloadedIds[pack.id] = ManifestItemDownloads.downloadedItemIds(context, pack.id, it)
                                    if (it.sheets.isNotEmpty()) {
                                        manifestSheets[pack.id] = loadPreviewSheet(context, it.sheets[0])
                                    }
                                }
                            }
                        }
                    }
                },
                onDownloadAll = { requireSignIn { PackManager.download(context, pack.id) } },
                onUseNow = { requireSignIn { onUseNow("") } },
            )
            if (isExpanded && isItemWiseManifest && catalog != null) {
                ManifestItemGrid(
                    packId = pack.id,
                    catalog = catalog,
                    downloadedIds = downloadedIds,
                    sheet = sheet,
                    itemProgress = manifestItemProgress,
                    onDownloadItem = { itemId, item ->
                        requireSignIn {
                            val progressKey = "${pack.id}:$itemId"
                            manifestItemProgress[progressKey] = 0
                            scope.launch {
                                val result = ManifestItemDownloads.downloadItem(context, pack, catalog, item) { pct ->
                                    scope.launch(Dispatchers.Main) { manifestItemProgress[progressKey] = pct }
                                }
                                manifestItemProgress.remove(progressKey)
                                if (result == null) {
                                    scope.launch(Dispatchers.Main) {
                                        manifestDownloadedIds[pack.id] = (manifestDownloadedIds[pack.id] ?: emptySet()) + itemId
                                    }
                                } else {
                                    error = result
                                }
                            }
                        }
                    },
                    onUseItem = { requireSignIn { onUseNow("") } }
                )
            }
        }
    }
}

@Composable
private fun PreviewStrip(sheet: ImageBitmap?, indices: List<Int>, downloaded: Boolean, progress: Int?) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(110.dp)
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
    expandLabel: String,
    onExpand: () -> Unit,
    onDownloadAll: () -> Unit,
    onUseNow: () -> Unit,
    downloadAllLabel: String,
    itemCount: Int,
    downloadedCount: Int
) {
    val isDownloading = progress != null
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onExpand() }
            .testTag(testTag)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            PreviewStrip(sheet, previewIndices, downloaded, progress)
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(description, style = MaterialTheme.typography.bodyMedium)
            Text(
                text = if (downloaded) "Downloaded" else "$downloadedCount/$itemCount downloaded · har item alag download hota hai",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
            )
            // Item-wise one-by-one is the primary, obvious action (Prince,
            // 17 Dec 2026). Download-all is only a small optional extra.
            when {
                isDownloading -> Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center
                ) {
                    CircleDownloadProgress(percent = progress, testTag = "$testTag-progress")
                }
                downloaded -> {
                    Button(
                        onClick = onUseNow,
                        modifier = Modifier.fillMaxWidth().testTag("$testTag-use-now")
                    ) { Text("Use now") }
                    OutlinedButton(
                        onClick = onExpand,
                        modifier = Modifier.fillMaxWidth().testTag("$testTag-expand")
                    ) { Text(expandLabel) }
                }
                else -> {
                    Button(
                        onClick = onExpand,
                        modifier = Modifier.fillMaxWidth().testTag("$testTag-expand")
                    ) { Text(expandLabel) }
                    TextButton(
                        onClick = onDownloadAll,
                        modifier = Modifier.fillMaxWidth().testTag("$testTag-download-all")
                    ) { Text(downloadAllLabel) }
                }
            }
        }
    }
}

@Composable
private fun LaghariCard(onUseNow: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("official-pack-laghari")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AsyncImage(
                model = "file:///android_asset/pack-previews/laghari078.webp",
                contentDescription = "Laghari 078 preview",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(110.dp)
                    .clip(RoundedCornerShape(10.dp))
            )
            Text("Laghari 078", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text("HD / Red Lips / Soft looks", style = MaterialTheme.typography.bodyMedium)
            Text("Included — download nahi chahiye", style = MaterialTheme.typography.bodySmall)
            Button(
                onClick = onUseNow,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("official-pack-laghari-use-now")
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
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(110.dp)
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
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("$testTag-use-now")
            ) { Text("Use now") }
        }
    }
}

@Composable
private fun ManifestPackCard(
    item: PackManager.PackUiItem,
    isItemWiseManifest: Boolean,
    catalog: PreviewCatalog?,
    downloadedIds: Set<String>,
    sheet: ImageBitmap?,
    downloadedCount: Int,
    totalItems: Int,
    isExpanded: Boolean,
    isFullyDownloaded: Boolean,
    onExpand: () -> Unit,
    onDownloadAll: () -> Unit,
    onUseNow: () -> Unit
) {
    val pack = item.pack
    val state = item.state
    val progress = (state as? PackManager.PackState.Downloading)?.let {
        if (it.fraction >= 0f) (it.fraction * 100).toInt() else null
    }
    val downloading = state is PackManager.PackState.Downloading
    val failed = state is PackManager.PackState.Failed
    val failedReason = (state as? PackManager.PackState.Failed)?.reason
    val available = pack.isAvailable

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (isItemWiseManifest && available) Modifier.clickable { onExpand() } else Modifier)
            .testTag("official-pack-${pack.id}")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Preview strip
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(110.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF1A2236)),
                contentAlignment = Alignment.Center
            ) {
                if (isItemWiseManifest && catalog != null && sheet != null && catalog.sheets.isNotEmpty()) {
                    val cell = catalog.cell
                    val cols = catalog.cols
                    Row(modifier = Modifier.fillMaxSize()) {
                        listOf(0, 1, 2, 3).forEach { idx ->
                            PackPreviewSprite(
                                sheetBitmap = sheet,
                                index = idx,
                                cell = cell,
                                cols = cols,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxSize()
                                    .blurWhenLocked(downloadedCount == 0)
                            )
                        }
                    }
                    BlurLockOverlay(
                        downloaded = downloadedCount > 0 || isFullyDownloaded || !available,
                        progressPercent = progress,
                        downloading = downloading
                    )
                } else {
                    androidx.compose.material3.Icon(
                        imageVector = Icons.Default.Movie,
                        contentDescription = pack.name,
                        modifier = Modifier
                            .size(40.dp)
                            .blurWhenLocked(available && !isFullyDownloaded),
                        tint = MaterialTheme.colorScheme.primary
                    )
                    BlurLockOverlay(
                        downloaded = isFullyDownloaded || !available,
                        progressPercent = progress,
                        downloading = downloading
                    )
                }
            }

            Text(pack.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1)
            Text(pack.description, style = MaterialTheme.typography.bodyMedium, maxLines = 2)

            // Meta text
            Text(
                text = when {
                    !available -> "Coming soon"
                    isItemWiseManifest -> {
                        if (isFullyDownloaded) "Downloaded"
                        else "$downloadedCount/$totalItems downloaded · har item alag"
                    }
                    isFullyDownloaded -> "Downloaded"
                    pack.category == "models" ->
                        "Single model file (${PackManifestRepo.formatSize(pack.sizeBytes)}) — yeh khud ek hi item hai"
                    pack.itemCount > 0 ->
                        "${pack.itemCount} items · chhota pack hai (${PackManifestRepo.formatSize(pack.sizeBytes)}) — ek hi chhoti file mein sab hai, isliye ek download"
                    else ->
                        "Chhota pack (${PackManifestRepo.formatSize(pack.sizeBytes)}) — ek hi file hai"
                },
                style = MaterialTheme.typography.bodySmall
            )

            // Action buttons
            if (isItemWiseManifest) {
                when {
                    downloading -> Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center
                    ) {
                        CircleDownloadProgress(percent = progress, testTag = "official-pack-${pack.id}-progress")
                    }
                    isFullyDownloaded -> {
                        Button(
                            onClick = onUseNow,
                            modifier = Modifier.fillMaxWidth()
                                .testTag("official-pack-${pack.id}-use-now")
                        ) { Text("Use now") }
                        OutlinedButton(
                            onClick = onExpand,
                            modifier = Modifier.fillMaxWidth()
                                .testTag("official-pack-${pack.id}-expand")
                        ) {
                            Text(if (isExpanded) "Hide items" else "See all $totalItems items")
                        }
                    }
                    else -> {
                        // Primary: see every item, download one by one.
                        Button(
                            onClick = onExpand,
                            modifier = Modifier.fillMaxWidth()
                                .testTag("official-pack-${pack.id}-expand"),
                            enabled = available
                        ) {
                            Text(if (isExpanded) "Hide items" else "See all $totalItems items — download one by one")
                        }
                        // Secondary: whole pack only as a small optional extra.
                        TextButton(
                            onClick = onDownloadAll,
                            modifier = Modifier.fillMaxWidth()
                                .testTag("official-pack-${pack.id}-download-all"),
                            enabled = available
                        ) {
                            Text("Download all (${PackManifestRepo.formatSize(pack.sizeBytes)}) — optional")
                        }
                    }
                }
            } else {
                // Small single-file packs
                when {
                    !available -> OutlinedButton(
                        onClick = {},
                        enabled = false,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("official-pack-${pack.id}-coming-soon")
                    ) { Text("Coming soon") }
                    downloading -> Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                        horizontalArrangement = Arrangement.Center
                    ) {
                        CircleDownloadProgress(percent = progress, testTag = "official-pack-${pack.id}-progress")
                    }
                    isFullyDownloaded -> Button(
                        onClick = onUseNow,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp)
                            .testTag("official-pack-${pack.id}-use-now")
                    ) { Text("Use now") }
                    else -> Button(
                        onClick = onDownloadAll,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp)
                            .testTag("official-pack-${pack.id}-download")
                    ) {
                        Text(
                            when {
                                state is PackManager.PackState.Failed -> "Retry download"
                                pack.category == "models" ->
                                    "Download model file (${PackManifestRepo.formatSize(pack.sizeBytes)})"
                                else ->
                                    "Download chhota pack (${PackManifestRepo.formatSize(pack.sizeBytes)})"
                            }
                        )
                    }
                }
                if (failed) {
                    Text(
                        failedReason ?: "Download failed",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 2
                    )
                }
            }
        }
    }
}

@Composable
private fun ManifestItemGrid(
    packId: String,
    catalog: PreviewCatalog,
    downloadedIds: Set<String>,
    sheet: ImageBitmap?,
    itemProgress: Map<String, Int>,
    onDownloadItem: (String, PreviewItem) -> Unit,
    onUseItem: () -> Unit
) {
    val cell = catalog.cell
    val cols = catalog.cols
    val sheetBitmap = sheet
    val items = catalog.items

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .testTag("official-pack-$packId-items"),
    ) {
        Column(
            modifier = Modifier.padding(12.dp).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "${downloadedIds.size}/${items.size} downloaded · har item alag download hota hai",
                style = MaterialTheme.typography.bodySmall
            )
            LazyVerticalGrid(
                columns = GridCells.Fixed(4),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(400.dp)
                    .testTag("official-pack-$packId-items-grid"),
                contentPadding = PaddingValues(4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                itemsIndexed(items, key = { _, item -> item.id }) { index, item ->
                    val downloaded = item.id in downloadedIds
                    val progressKey = "$packId:${item.id}"
                    val progress = itemProgress[progressKey]
                    val isDownloading = progress != null
                    Column {
                        Box(
                            modifier = Modifier
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xFF1A2236))
                                .clickable {
                                    if (downloaded) {
                                        onUseItem()
                                    } else if (!isDownloading) {
                                        onDownloadItem(item.id, item)
                                    }
                                }
                                .testTag("official-pack-$packId-item-${item.id}")
                        ) {
                            if (sheetBitmap != null) {
                                PackPreviewSprite(
                                    sheetBitmap = sheetBitmap,
                                    index = index,
                                    cell = cell,
                                    cols = cols,
                                    modifier = Modifier.fillMaxSize().blurWhenLocked(!downloaded)
                                )
                            }
                            BlurLockOverlay(
                                downloaded = downloaded,
                                progressPercent = progress,
                                downloading = isDownloading
                            )
                        }
                        Text(item.name, style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp), maxLines = 1)
                    }
                }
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

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .testTag("community-mega-grid-card"),
    ) {
        Column(
            modifier = Modifier.padding(12.dp).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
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
                modifier = Modifier
                    .fillMaxWidth()
                    .height(400.dp)
                    .testTag("community-mega-grid"),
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
                                modifier = Modifier
                                    .aspectRatio(1f)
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
                                modifier = Modifier
                                    .aspectRatio(1f)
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
}
