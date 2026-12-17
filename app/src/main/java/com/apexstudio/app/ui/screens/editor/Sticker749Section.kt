package com.apexstudio.app.ui.screens.editor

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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items as lazyRowItems
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.apexstudio.app.data.packs.download.PackPreviewCatalogs
import com.apexstudio.app.data.packs.download.PreviewCatalog
import com.apexstudio.app.data.packs.download.PreviewItem
import com.apexstudio.app.data.packs.download.ZipItemDownloader
import com.apexstudio.app.ui.components.BlurLockOverlay
import com.apexstudio.app.ui.components.CircleDownloadProgress
import com.apexstudio.app.ui.components.PackPreviewSprite
import com.apexstudio.app.ui.components.blurWhenLocked
import com.apexstudio.app.ui.components.loadPreviewSheet
import com.apexstudio.app.ui.components.previewSheetIndex
import com.apexstudio.app.ui.theme.EditorPalette as ApexPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

import com.apexstudio.app.data.stickers.Sticker749Pack

@Composable
fun Sticker749Section(
    onAddSticker: (assetPath: String, category: String, name: String) -> Unit,
    canAddStickers: Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var catalog by remember { mutableStateOf<PreviewCatalog?>(null) }
    var downloadedIds by remember { mutableStateOf<Set<String>>(emptySet()) }

    LaunchedEffect(Unit) {
        val loaded = withContext(Dispatchers.IO) {
            val cat = PackPreviewCatalogs.stickers(context)
            val downloaded = cat?.items
                ?.filter { ZipItemDownloader.isEntryDownloaded(context, Sticker749Pack.PACK_ID, it.entry()) }
                ?.map { it.id }?.toSet() ?: emptySet()
            cat to downloaded
        }
        catalog = loaded.first
        downloadedIds = loaded.second
    }

    BlurPreviewPackGrid(
        catalog = catalog,
        packId = Sticker749Pack.PACK_ID,
        packUrl = Sticker749Pack.PACK_URL,
        downloadedIds = downloadedIds,
        onDownloadedChanged = { downloadedIds = it },
        onAddItem = { item ->
            onAddSticker(
                Sticker749Pack.assetPath(
                    Sticker749Pack.Item(item.id, item.name, item.category, item.file, item.tags, item.kind)
                ),
                item.category,
                item.name
            )
        },
        canAdd = canAddStickers,
        downloadAllLabel = "Download all (25 MB)",
        onDownloadAll = { onProgress ->
            withContext(Dispatchers.IO) {
                Sticker749Pack.download(context) { done, total ->
                    onProgress(if (total > 0) ((done * 100) / total).toInt() else 0)
                }
            }
        },
        searchPlaceholder = "Search 749 stickers…",
        testTagPrefix = "sticker749",
        modifier = modifier
    )
}

/**
 * Shared blur-preview pack grid (Prince, 17 Dec 2026): every item is visible
 * from the bundled preview catalog, locked items show a blurred real
 * thumbnail + download badge, tapping downloads ONLY that item with circle
 * progress, then the tile turns clear/usable and tapping adds it.
 * "Download all" stays as a manual option — never forced.
 */
@Composable
fun BlurPreviewPackGrid(
    catalog: PreviewCatalog?,
    packId: String,
    packUrl: String,
    downloadedIds: Set<String>,
    onDownloadedChanged: (Set<String>) -> Unit,
    onAddItem: (PreviewItem) -> Unit,
    canAdd: Boolean,
    downloadAllLabel: String,
    onDownloadAll: suspend (onProgress: (Int) -> Unit) -> String?,
    searchPlaceholder: String,
    testTagPrefix: String,
    modifier: Modifier = Modifier,
    // Community gates downloads behind sign-in; editor passes the default.
    onBeforeDownload: ((() -> Unit) -> Unit) = { it() }
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("All") }
    var error by remember { mutableStateOf<String?>(null) }
    var downloadAllPercent by remember { mutableStateOf<Int?>(null) }
    val itemProgress = remember { mutableStateMapOf<String, Int>() }
    val sheets = remember { mutableStateMapOf<Int, ImageBitmap?>() }

    val items = catalog?.items ?: emptyList()
    val categories = remember(items) { listOf("All") + items.map { it.category }.distinct() }
    val filtered = remember(items, query, selectedCategory) {
        val tokens = query.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
        items.filter { item ->
            (selectedCategory == "All" || item.category == selectedCategory) &&
                tokens.all { token ->
                    (item.name + " " + item.category + " " + item.kind + " " +
                        item.tags.joinToString(" ")).lowercase().contains(token)
                }
        }
    }
    // Global catalog index per item id (sprite cell position).
    val indexById = remember(items) { items.withIndex().associate { it.value.id to it.index } }

    LaunchedEffect(catalog) {
        if (catalog != null) {
            withContext(Dispatchers.IO) {
                catalog.sheets.forEachIndexed { i, name ->
                    if (!sheets.containsKey(i)) sheets[i] = loadPreviewSheet(context, name)
                }
            }
        }
    }

    fun downloadItem(item: PreviewItem) {
        if (itemProgress.containsKey(item.id)) return
        error = null
        itemProgress[item.id] = 0
        scope.launch {
            val result = ZipItemDownloader.downloadEntry(context, packUrl, packId, item.entry()) { pct ->
                scope.launch(Dispatchers.Main) { itemProgress[item.id] = pct }
            }
            itemProgress.remove(item.id)
            if (result == null) {
                onDownloadedChanged(downloadedIds + item.id)
            } else {
                error = result
            }
        }
    }

    Column(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "${downloadedIds.size}/${items.size} downloaded — tap a blurred item to download only that one",
                color = ApexPalette.TextSecondary,
                fontSize = 12.sp,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            if (downloadAllPercent != null) {
                CircleDownloadProgress(
                    percent = downloadAllPercent,
                    size = 40.dp,
                    testTag = "$testTagPrefix-download-all-progress"
                )
            } else if (downloadedIds.size < items.size) {
                Button(
                    onClick = {
                      onBeforeDownload {
                        error = null
                        downloadAllPercent = 0
                        scope.launch {
                            val result = onDownloadAll { pct ->
                                scope.launch(Dispatchers.Main) { downloadAllPercent = pct }
                            }
                            downloadAllPercent = null
                            if (result == null) {
                                onDownloadedChanged(items.map { it.id }.toSet())
                            } else {
                                error = result
                            }
                        }
                      }
                    },
                    modifier = Modifier.testTag("$testTagPrefix-download"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ApexPalette.NeonCyan,
                        contentColor = ApexPalette.BgBase
                    )
                ) { Text(downloadAllLabel, fontSize = 12.sp) }
            }
        }
        if (error != null) {
            Text(
                text = error ?: "",
                color = ApexPalette.Warning,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
            )
        }
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)
                .testTag("$testTagPrefix-search"),
            placeholder = { Text(searchPlaceholder, color = ApexPalette.TextSecondary) },
            singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = ApexPalette.BgElevated,
                unfocusedContainerColor = ApexPalette.BgElevated,
                focusedTextColor = ApexPalette.TextPrimary,
                unfocusedTextColor = ApexPalette.TextPrimary,
                focusedBorderColor = ApexPalette.NeonCyan,
                unfocusedBorderColor = ApexPalette.BorderGlass,
                cursorColor = ApexPalette.NeonCyan
            )
        )
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            lazyRowItems(categories) { category ->
                val selected = category == selectedCategory
                Box(
                    modifier = Modifier
                        .border(
                            width = if (selected) 1.5.dp else 1.dp,
                            color = if (selected) ApexPalette.NeonCyan else ApexPalette.BorderGlass,
                            shape = RoundedCornerShape(16.dp)
                        )
                        .background(
                            color = if (selected) ApexPalette.BgElevated else Color.Transparent,
                            shape = RoundedCornerShape(16.dp)
                        )
                        .clickable { selectedCategory = category }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = category,
                        color = if (selected) ApexPalette.NeonCyan else ApexPalette.TextSecondary,
                        fontSize = 13.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                    )
                }
            }
        }
        if (!canAdd) {
            Text(
                text = "Add a main-track video clip before applying. Downloading still works.",
                color = ApexPalette.Warning,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
            )
        }
        if (catalog == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = ApexPalette.NeonCyan)
            }
        } else if (filtered.isEmpty()) {
            Text(
                text = "No items match",
                color = ApexPalette.TextSecondary,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
            )
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(6),
                modifier = Modifier.weight(1f).fillMaxWidth().testTag("$testTagPrefix-grid"),
                contentPadding = PaddingValues(8.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                items(filtered, key = { it.id }) { item ->
                    val downloaded = item.id in downloadedIds
                    val progress = itemProgress[item.id]
                    val index = indexById[item.id] ?: 0
                    Box(
                        modifier = Modifier
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(ApexPalette.BgElevated)
                            .clickable {
                                if (downloaded) {
                                    if (canAdd) onAddItem(item)
                                } else {
                                    onBeforeDownload { downloadItem(item) }
                                }
                            }
                            .testTag("$testTagPrefix-item-${item.id}")
                    ) {
                        if (downloaded) {
                            // Clear usable look: the real downloaded file.
                            AsyncImage(
                                model = java.io.File(
                                    com.apexstudio.app.data.packs.download.PackManager
                                        .packDir(context, packId), item.file
                                ),
                                contentDescription = item.name,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize().padding(3.dp)
                            )
                        } else {
                            PackPreviewSprite(
                                sheetBitmap = sheets[previewSheetIndex(index, catalog.cols)],
                                index = index,
                                cell = catalog.cell,
                                cols = catalog.cols,
                                modifier = Modifier.fillMaxSize().blurWhenLocked(true)
                            )
                            BlurLockOverlay(
                                downloaded = false,
                                progressPercent = progress,
                                downloading = progress != null
                            )
                        }
                        if (item.kind == "premium") {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .background(
                                        color = ApexPalette.Warning,
                                        shape = RoundedCornerShape(bottomStart = 6.dp, topEnd = 4.dp)
                                    )
                                    .padding(horizontal = 4.dp, vertical = 1.dp)
                            ) {
                                Text(
                                    text = "AI",
                                    color = ApexPalette.BgBase,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
