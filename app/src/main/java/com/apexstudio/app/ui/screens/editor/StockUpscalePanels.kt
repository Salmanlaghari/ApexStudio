package com.apexstudio.app.ui.screens.editor

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.apexstudio.app.data.picker.PickerMediaFilter
import com.apexstudio.app.data.picker.isNewItem
import com.apexstudio.app.data.stock.StockItem
import com.apexstudio.app.data.stock.StockMediaApi
import com.apexstudio.app.data.video.ImageUpscaleEngine
import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.presentation.state.EditorState
import com.apexstudio.app.presentation.viewmodel.EditorViewModel
import com.apexstudio.app.presentation.viewmodel.addDownloadedMediaClip
import com.apexstudio.app.presentation.viewmodel.closeStockLibrary
import com.apexstudio.app.presentation.viewmodel.closeUpscaleSheet
import com.apexstudio.app.ui.theme.EditorPalette as ApexPalette
import java.io.File
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

/** Category chip definitions for the CapCut-style Stock page. */
val STOCK_CATEGORIES: List<Pair<String, String>> = listOf(
    "Trending" to "nature",
    "Nature" to "nature",
    "Beach" to "beach",
    "City" to "city",
    "Animals" to "animals",
    "Sunset" to "sunset",
    "Waterfall" to "waterfall",
    "Mountains" to "mountains",
    "Food" to "food",
    "Forest" to "forest"
)

/**
 * Pure download-selection key combining item id and quality tier so switching
 * between HD and SD downloads the selected tier instead of reusing the wrong file.
 */
fun stockCacheFileName(item: StockItem, preferHd: Boolean): String {
    val tier = if (item.isVideo && preferHd) "hd" else if (item.isVideo) "sd" else "img"
    val cleanUrl = item.downloadUrl.substringBefore('?').substringBefore('#')
    val ext = cleanUrl.substringAfterLast('.', if (item.isVideo) "webm" else "jpg")
        .lowercase()
        .take(4)
        .filter { it.isLetterOrDigit() }
        .ifBlank { if (item.isVideo) "webm" else "jpg" }
    return "stock-${item.id.hashCode()}-$tier.$ext"
}

/** Formats active download percentage cleanly for progress labels. */
fun formatDownloadPercent(progress: Float): String =
    "${(progress.coerceIn(0f, 1f) * 100f).roundToInt()}%"

private fun itemsFromJson(raw: String?): List<StockItem> {
    return runCatching {
        val arr = JSONArray(raw ?: "[]")
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            val url = o.optString("url")
            val isVideo = o.optBoolean("video")
            var thumb = o.optString("thumb")
            if (isVideo) {
                val lower = thumb.substringBefore('?').lowercase()
                if (lower.endsWith(".webm") || lower.endsWith(".mp4") || lower.endsWith(".ogv")) {
                    thumb = StockMediaApi.deriveVideoThumbUrl(url)
                }
            }
            StockItem(
                id = o.optString("id"),
                title = o.optString("title"),
                thumbUrl = thumb,
                downloadUrl = url,
                isVideo = isVideo,
                creator = o.optString("creator"),
                license = o.optString("license"),
                source = o.optString("source"),
                dateAddedSec = o.optLong("date", 0L).takeIf { it > 0L },
                durationSec = o.optDouble("duration", Double.NaN).takeIf { it.isFinite() && it > 0.0 },
                width = o.optInt("width", 0).takeIf { it > 0 },
                height = o.optInt("height", 0).takeIf { it > 0 },
                sizeBytes = o.optLong("size", 0L).takeIf { it > 0L }
            )
        }
    }.getOrDefault(emptyList())
}

private fun itemsToJson(items: List<StockItem>): String {
    val arr = JSONArray()
    items.forEach { s ->
        arr.put(
            JSONObject()
                .put("id", s.id)
                .put("title", s.title)
                .put("thumb", s.thumbUrl)
                .put("url", s.downloadUrl)
                .put("video", s.isVideo)
                .put("creator", s.creator)
                .put("license", s.license)
                .put("source", s.source)
                .put("date", s.dateAddedSec ?: JSONObject.NULL)
                .put("duration", s.durationSec ?: JSONObject.NULL)
                .put("width", s.width ?: JSONObject.NULL)
                .put("height", s.height ?: JSONObject.NULL)
                .put("size", s.sizeBytes ?: JSONObject.NULL)
        )
    }
    return arr.toString()
}

private fun prefs(context: Context) =
    context.getSharedPreferences("stock_library", Context.MODE_PRIVATE)

private fun savedItems(context: Context): List<StockItem> =
    itemsFromJson(prefs(context).getString("saved", "[]"))

private fun saveItem(context: Context, item: StockItem) {
    val current = savedItems(context).filterNot { it.id == item.id } + item
    prefs(context).edit().putString("saved", itemsToJson(current)).apply()
}

private fun cacheKey(tab: String, query: String): String =
    "cache_${tab}_${query.trim().lowercase()}"

private fun loadCache(context: Context, tab: String, query: String): List<StockItem> {
    val raw = prefs(context).getString(cacheKey(tab, query), null) ?: return emptyList()
    return itemsFromJson(raw)
}

private val cacheLock = Any()

private fun saveCache(context: Context, tab: String, query: String, items: List<StockItem>) {
    synchronized(cacheLock) {
        val key = cacheKey(tab, query)
        val prefs = prefs(context)
        val keys = (prefs.getString("cache_keys", "")?.split(",")?.filter { it.isNotBlank() }
            ?: emptyList()).toMutableList()
        keys.remove(key)
        keys.add(key)
        val editor = prefs.edit().putString(key, itemsToJson(items))
        while (keys.size > 12) {
            val oldest = keys.removeAt(0)
            editor.remove(oldest)
        }
        editor.putString("cache_keys", keys.joinToString(",")).apply()
    }
}

private fun httpReason(error: Throwable?): String {
    val code = Regex("HTTP (\\d{3})").find(error?.message.orEmpty())
        ?.groupValues?.getOrNull(1)
    return if (code != null) " (HTTP $code)" else ""
}

private fun fallbackForTab(tab: String): List<StockItem> = when (tab) {
    "Videos" -> StockMediaApi.FALLBACK_ITEMS.filter { it.isVideo }
    "Images" -> StockMediaApi.FALLBACK_ITEMS.filter { !it.isVideo }
    else -> StockMediaApi.FALLBACK_ITEMS
}

/**
 * CapCut-style free stock library:
 * - Trending / category tabs + search bar
 * - Real Wikimedia Commons videos (thumbnails, duration, HD/SD streams) & Openverse images
 * - Copyright / license notice + creator & license on every item
 * - Tapping a tile downloads ONLY that item with progress + Cancel + error retry
 * - Explicit Add button adds the downloaded clip to the timeline
 * - Newest-first ordering with `New` badge
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StockLibraryOverlay(state: EditorState, vm: EditorViewModel) {
    if (!state.stockLibraryOpen) return
    ModalBottomSheet(
        onDismissRequest = { vm.closeStockLibrary() },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = ApexPalette.BgSurface
    ) {
        StockLibraryContent(
            onStockDownloaded = { title, file, isVideo ->
                vm.addDownloadedMediaClip(title.ifBlank { "Stock" }, file.absolutePath, isVideo)
            },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 680.dp)
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .navigationBarsPadding()
        )
    }
}

@Composable
fun StockLibraryContent(
    onStockDownloaded: (title: String, file: File, isVideo: Boolean) -> Unit,
    modifier: Modifier = Modifier,
    allowedFilter: PickerMediaFilter = PickerMediaFilter.ALL
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val availableTabs = remember(allowedFilter) {
        when (allowedFilter) {
            PickerMediaFilter.VIDEO_ONLY -> listOf("Videos", "Saved")
            PickerMediaFilter.PHOTO_ONLY -> listOf("Images", "Saved")
            PickerMediaFilter.ALL -> listOf("Recent", "Stock", "For You", "Videos", "Images", "Saved")
        }
    }
    var tab by remember(availableTabs) { mutableStateOf(availableTabs.first()) }
    var selectedCategory by remember { mutableStateOf("Trending") }
    var query by remember { mutableStateOf("") }
    var preferHd by remember { mutableStateOf(true) }
    var items by remember { mutableStateOf<List<StockItem>>(emptyList()) }
    var status by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var loadFailed by remember { mutableStateOf(false) }

    // Per-item single download state (tap downloads ONLY that item).
    var selectedItem by remember { mutableStateOf<StockItem?>(null) }
    var downloadingItemId by remember { mutableStateOf<String?>(null) }
    var downloadProgress by remember { mutableStateOf<Float?>(null) }
    var downloadErrorItem by remember { mutableStateOf<StockItem?>(null) }
    var downloadErrorMessage by remember { mutableStateOf<String?>(null) }
    val downloadedFiles = remember { mutableStateMapOf<String, File>() }

    var loadJob by remember { mutableStateOf<Job?>(null) }
    var downloadJob by remember { mutableStateOf<Job?>(null) }

    fun downloadKey(item: StockItem): String = "${item.id}_${if (item.isVideo && preferHd) "hd" else "sd"}"

    fun filterForCaller(raw: List<StockItem>): List<StockItem> = when (allowedFilter) {
        PickerMediaFilter.VIDEO_ONLY -> raw.filter { it.isVideo }
        PickerMediaFilter.PHOTO_ONLY -> raw.filter { !it.isVideo }
        PickerMediaFilter.ALL -> raw
    }

    fun load(queryOverride: String? = null, tabOverride: String? = null) {
        loadJob?.cancel()
        val currentTab = tabOverride ?: tab
        if (currentTab == "Recent" || currentTab == "Saved") {
            busy = false
            items = StockMediaApi.sortStockNewestFirst(filterForCaller(savedItems(context)))
            loadFailed = false
            status = if (items.isEmpty()) {
                "No saved items yet — tap Save on any clip to keep it here."
            } else {
                null
            }
            return
        }
        val currentQuery = queryOverride ?: query
        val effectiveQuery = currentQuery.trim().ifBlank { "nature" }
        busy = true
        status = null
        loadFailed = false
        loadJob = scope.launch {
            val imagesResult = runCatching {
                when (currentTab) {
                    "Videos" -> emptyList()
                    else -> StockMediaApi.searchImages(effectiveQuery)
                }
            }
            val videosResult = runCatching {
                when (currentTab) {
                    "Images" -> emptyList()
                    else -> StockMediaApi.searchVideos(effectiveQuery)
                }
            }
            if (!isActive || tab != currentTab || query != currentQuery) return@launch
            val imageItems = imagesResult.getOrDefault(emptyList())
            val videoItems = videosResult.getOrDefault(emptyList())
            val bothFailed = imagesResult.isFailure && videosResult.isFailure
            val singleFailed = (currentTab == "Images" && imagesResult.isFailure) ||
                (currentTab == "Videos" && videosResult.isFailure)

            if (bothFailed || singleFailed) {
                val error = imagesResult.exceptionOrNull() ?: videosResult.exceptionOrNull()
                val cached = filterForCaller(loadCache(context, currentTab, currentQuery))
                if (cached.isNotEmpty()) {
                    items = StockMediaApi.sortStockNewestFirst(cached)
                    status = "Offline or unavailable${httpReason(error)} — showing cached items."
                    loadFailed = true
                } else {
                    val fallback = filterForCaller(fallbackForTab(currentTab))
                    if (fallback.isNotEmpty()) {
                        items = StockMediaApi.sortStockNewestFirst(fallback)
                        status = if (currentQuery.isNotBlank() && !effectiveQuery.equals("nature", ignoreCase = true)) {
                            "Could not load search results${httpReason(error)} — showing starter free clips. Internet is needed to download."
                        } else {
                            "Could not reach stock source${httpReason(error)} — showing starter free clips. Internet is needed to download."
                        }
                        loadFailed = true
                    } else {
                        items = emptyList()
                        status = "Failed to load stock media${httpReason(error)}. Tap Retry."
                        loadFailed = true
                    }
                }
            } else {
                val loaded = filterForCaller(imageItems + videoItems)
                val partialFailed = currentTab == "Stock" &&
                    (imagesResult.isFailure != videosResult.isFailure)
                items = StockMediaApi.sortStockNewestFirst(loaded)
                if (partialFailed) {
                    loadFailed = true
                    status = "Some items could not be loaded — tap Retry."
                } else {
                    loadFailed = false
                    if (loaded.isNotEmpty()) {
                        saveCache(context, currentTab, currentQuery, loaded)
                    }
                    status = if (loaded.isEmpty()) "No clips found — try another keyword." else null
                }
            }
            busy = false
        }
    }

    fun startSingleDownload(item: StockItem) {
        selectedItem = item
        downloadErrorItem = null
        downloadErrorMessage = null
        val key = downloadKey(item)
        val dir = File(context.filesDir, "stock").apply { mkdirs() }
        val existing = downloadedFiles[key]?.takeIf { it.exists() && it.length() > 0L }
            ?: File(dir, stockCacheFileName(item, preferHd)).takeIf { it.exists() && it.length() > 0L }
        if (existing != null) {
            downloadedFiles[key] = existing
            downloadJob?.cancel()
            downloadingItemId = null
            downloadProgress = null
            return
        }

        downloadJob?.cancel()
        downloadingItemId = item.id
        downloadProgress = 0f
        downloadJob = scope.launch {
            val result = runCatching {
                val streamUrl = if (item.isVideo) {
                    StockMediaApi.resolveVideoDownloadUrl(item, preferHd)
                } else {
                    item.downloadUrl
                }
                val dest = File(dir, stockCacheFileName(item, preferHd))
                StockMediaApi.download(streamUrl, dest) { p ->
                    if (downloadingItemId == item.id) {
                        downloadProgress = p
                    }
                }
                dest
            }
            if (result.isSuccess) {
                val file = result.getOrThrow()
                downloadedFiles[key] = file
                downloadingItemId = null
                downloadProgress = null
                downloadErrorItem = null
                downloadErrorMessage = null
            } else {
                val error = result.exceptionOrNull()
                if (error is CancellationException) {
                    if (downloadingItemId == item.id) {
                        downloadingItemId = null
                        downloadProgress = null
                    }
                } else {
                    downloadingItemId = null
                    downloadProgress = null
                    downloadErrorItem = item
                    downloadErrorMessage = "Download failed${httpReason(error)} — check internet and tap Retry."
                }
            }
        }
    }

    fun cancelActiveDownload() {
        downloadJob?.cancel()
        downloadJob = null
        downloadingItemId = null
        downloadProgress = null
        status = "Download cancelled."
    }

    LaunchedEffect(tab, allowedFilter) { load() }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // Header + HD/SD quality toggle
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Free Stock",
                style = MaterialTheme.typography.titleLarge,
                color = ApexPalette.TextPrimary,
                fontWeight = FontWeight.Bold
            )
            if (allowedFilter != PickerMediaFilter.PHOTO_ONLY) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(true to "HD", false to "SD").forEach { (hd, label) ->
                        val active = preferHd == hd
                        Surface(
                            color = if (active) ApexPalette.Accent else ApexPalette.BgElevated,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(16.dp))
                                .clickable { preferHd = hd }
                                .testTag(if (hd) "stock_quality_hd" else "stock_quality_sd")
                        ) {
                            Text(
                                text = label,
                                color = if (active) ApexPalette.OnAccent else ApexPalette.TextPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }
        }

        // Real copyright / license notice
        Surface(
            color = ApexPalette.BgElevated,
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("stock_copyright_notice")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Info,
                    contentDescription = "Copyright notice",
                    tint = ApexPalette.Accent,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = StockMediaApi.COPYRIGHT_NOTICE,
                    color = ApexPalette.TextSecondary,
                    style = MaterialTheme.typography.labelSmall,
                    lineHeight = 14.sp
                )
            }
        }

        // Primary media tabs
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            availableTabs.forEach { t ->
                val isSelected = t == tab
                if (isSelected) {
                    Button(
                        onClick = { tab = t },
                        modifier = Modifier.weight(1f).testTag("stock_tab_${t.lowercase().replace(' ', '_')}"),
                        contentPadding = PaddingValues(horizontal = 4.dp)
                    ) { Text(t, maxLines = 1, softWrap = false, fontSize = 12.sp, textAlign = TextAlign.Center) }
                } else {
                    OutlinedButton(
                        onClick = { tab = t },
                        modifier = Modifier.weight(1f).testTag("stock_tab_${t.lowercase().replace(' ', '_')}"),
                        contentPadding = PaddingValues(horizontal = 4.dp)
                    ) { Text(t, maxLines = 1, softWrap = false, fontSize = 12.sp, textAlign = TextAlign.Center) }
                }
            }
        }

        // Search bar
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search nature, city, beach…") },
                leadingIcon = {
                    Icon(Icons.Default.Search, contentDescription = "Search stock", modifier = Modifier.size(18.dp))
                },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = {
                            query = ""
                            selectedCategory = "Trending"
                            if (tab != "Saved") load(queryOverride = "")
                        }) {
                            Icon(Icons.Default.Close, contentDescription = "Clear search", modifier = Modifier.size(18.dp))
                        }
                    }
                },
                modifier = Modifier.weight(1f).testTag("stock_search_input"),
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { if (!busy) load() })
            )
<<<<<<< HEAD
            Button(onClick = { load() }, enabled = !busy) { Text("Dhoondo", maxLines = 1, softWrap = false) }
        }
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val categories = if (allowedFilter == PickerMediaFilter.ALL) {
                listOf("Trending", "Christmas", "Green Screen")
            } else {
                listOf("nature", "beach", "city", "animals", "sunset", "waterfall", "mountains", "food", "forest")
            }
            categories.forEach { cat ->
                OutlinedButton(
                    onClick = {
                        query = cat
                        val targetTab = when {
                            tab == "Recent" -> "Stock"
                            tab == "Saved" || tab == "Boards" -> availableTabs.first()
                            else -> tab
                        }
                        val tabChanged = targetTab != tab
                        tab = targetTab
                        // LaunchedEffect(tab) reloads on tab change;
                        // only load directly when the tab stays put.
                        if (!tabChanged) load(queryOverride = cat, tabOverride = targetTab)
                    },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)
                ) { Text(cat.replaceFirstChar { it.uppercase() }, fontSize = 12.sp, maxLines = 1, softWrap = false) }
            }
        }

=======
            Button(
                onClick = { load() },
                enabled = !busy,
                modifier = Modifier.testTag("stock_search_button")
            ) {
                Text("Search", maxLines = 1, softWrap = false)
            }
        }

        // Trending + category chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            STOCK_CATEGORIES.forEach { (label, catQuery) ->
                val active = selectedCategory == label
                Surface(
                    color = if (active) ApexPalette.Accent.copy(alpha = 0.2f) else ApexPalette.BgElevated,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(16.dp))
                        .border(
                            width = 1.dp,
                            color = if (active) ApexPalette.Accent else Color.Transparent,
                            shape = RoundedCornerShape(16.dp)
                        )
                        .clickable {
                            selectedCategory = label
                            query = if (label == "Trending") "" else catQuery
                            val targetTab = if (tab == "Saved") availableTabs.first() else tab
                            val tabChanged = targetTab != tab
                            tab = targetTab
                            if (!tabChanged) load(queryOverride = query, tabOverride = targetTab)
                        }
                        .testTag("stock_cat_${label.lowercase()}")
                ) {
                    Text(
                        text = label,
                        color = if (active) ApexPalette.Accent else ApexPalette.TextPrimary,
                        fontSize = 12.sp,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }
        }

>>>>>>> origin/main
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())

        // Feed status / retry
        status?.let {
            Text(it, color = ApexPalette.TextSecondary, style = MaterialTheme.typography.bodySmall)
        }
        if (loadFailed) {
            OutlinedButton(
                onClick = { load() },
                enabled = !busy,
                modifier = Modifier.testTag("stock_feed_retry")
            ) {
                Text("Retry", maxLines = 1, softWrap = false)
            }
        }

        // Download error banner with Retry
        if (downloadErrorMessage != null && downloadErrorItem != null) {
            val failedItem = downloadErrorItem!!
            Surface(
                color = ApexPalette.BgElevated,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth().testTag("stock_download_error")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = downloadErrorMessage.orEmpty(),
                        color = ApexPalette.Danger,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        onClick = { startSingleDownload(failedItem) },
                        modifier = Modifier.testTag("stock_download_retry")
                    ) {
                        Text("Retry")
                    }
                }
            }
        }

        val nowSec = System.currentTimeMillis() / 1000L
        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = true),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(items, key = { it.id }) { item ->
                val isSelected = selectedItem?.id == item.id
                val isDownloading = downloadingItemId == item.id
                val readyFile = downloadedFiles[downloadKey(item)]?.takeIf { it.exists() && it.length() > 0L }
                val durationLabel = if (item.isVideo) StockMediaApi.formatDuration(item.durationSec) else null
                val resLabel = if (item.isVideo) StockMediaApi.formatResolution(item.width, item.height) else null
                val thumbDark = Color(0xFF1F2229)

                Column(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(ApexPalette.BgElevated)
                        .border(
                            width = if (isSelected) 2.dp else 1.dp,
                            color = if (isSelected) ApexPalette.Accent else Color(0xFF2B2F3A),
                            shape = RoundedCornerShape(10.dp)
                        )
                        .clickable { startSingleDownload(item) }
                        .testTag("stock_${item.id}")
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(0.95f)
                            .background(thumbDark),
                        contentAlignment = Alignment.Center
                    ) {
                        AsyncImage(
                            model = ImageRequest.Builder(context)
                                .data(item.thumbUrl)
                                .addHeader("User-Agent", "ApexStudio/1.0")
                                .crossfade(true)
                                .build(),
                            contentDescription = item.title,
                            modifier = Modifier.matchParentSize(),
                            contentScale = ContentScale.Crop,
                            placeholder = ColorPainter(thumbDark),
                            error = ColorPainter(thumbDark)
                        )

                        // Center play / status indicator
                        when {
                            isDownloading -> {
                                Surface(
                                    color = Color.Black.copy(alpha = 0.7f),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text(
                                        text = formatDownloadPercent(downloadProgress ?: 0f),
                                        color = Color.White,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                            readyFile != null -> {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = "Downloaded",
                                    tint = ApexPalette.Accent,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                            item.isVideo -> {
                                Icon(
                                    imageVector = Icons.Default.PlayArrow,
                                    contentDescription = "Video clip",
                                    tint = Color.White.copy(alpha = 0.92f),
                                    modifier = Modifier.size(30.dp)
                                )
                            }
                        }

                        // New badge (newest-first)
                        val addedSec = item.dateAddedSec
                        if (addedSec != null && isNewItem(addedSec, nowSec)) {
                            Surface(
                                color = ApexPalette.Accent,
                                shape = RoundedCornerShape(6.dp),
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(4.dp)
                            ) {
                                Text(
                                    text = "New",
                                    color = ApexPalette.OnAccent,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                )
                            }
                        }

                        // HD / resolution badge
                        if (item.isVideo && (item.isHd || resLabel != null)) {
                            Surface(
                                color = Color.Black.copy(alpha = 0.72f),
                                shape = RoundedCornerShape(5.dp),
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(4.dp)
                            ) {
                                Text(
                                    text = if (item.isHd) "HD" else resLabel.orEmpty(),
                                    color = if (item.isHd) ApexPalette.Accent else Color.White,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                )
                            }
                        }

                        // Real duration badge
                        if (durationLabel != null) {
                            Surface(
                                color = Color.Black.copy(alpha = 0.75f),
                                shape = RoundedCornerShape(5.dp),
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(4.dp)
                                    .testTag("stock_duration_${item.id}")
                            ) {
                                Text(
                                    text = durationLabel,
                                    color = Color.White,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                )
                            }
                        }

                        // Per-tile progress bar while downloading
                        if (isDownloading) {
                            LinearProgressIndicator(
                                progress = { downloadProgress ?: 0f },
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .fillMaxWidth()
                            )
                        }
                    }

                    Column(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 5.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = item.title.removePrefix("File:").substringBeforeLast('.').ifBlank { item.title },
                            color = ApexPalette.TextPrimary,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${item.creator} · ${item.license}",
                            color = ApexPalette.TextSecondary,
                            fontSize = 9.sp,
                            lineHeight = 11.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = item.source.replace("Wikimedia Commons", "Commons"),
                                color = ApexPalette.TextSecondary,
                                fontSize = 8.sp,
                                maxLines = 1
                            )
                            TextButton(
                                onClick = {
                                    saveItem(context, item)
                                    status = "Saved to your Stock library."
                                },
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Text("Save", fontSize = 10.sp)
                            }
                        }
                    }
                }
            }
        }

        // Pinned action bar for active download progress/cancel OR explicit Add button
        val activeItem = selectedItem
        val isDownloadingActive = activeItem != null && downloadingItemId == activeItem.id
        val readyActiveFile = activeItem?.let {
            downloadedFiles[downloadKey(it)]?.takeIf { f -> f.exists() && f.length() > 0L }
        }
        if (activeItem != null && (isDownloadingActive || readyActiveFile != null)) {
            Surface(
                color = ApexPalette.BgElevated,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .testTag("stock_add_selected_bar")
            ) {
                if (isDownloadingActive) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Download,
                                    contentDescription = "Downloading",
                                    tint = ApexPalette.Accent,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "Downloading ${if (activeItem.isVideo && preferHd) "HD" else if (activeItem.isVideo) "SD" else "image"} · ${formatDownloadPercent(downloadProgress ?: 0f)}",
                                    color = ApexPalette.TextPrimary,
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            TextButton(
                                onClick = { cancelActiveDownload() },
                                modifier = Modifier.testTag("stock_download_cancel")
                            ) {
                                Text("Cancel", color = ApexPalette.Danger)
                            }
                        }
                        LinearProgressIndicator(
                            progress = { downloadProgress ?: 0f },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                } else if (readyActiveFile != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = activeItem.title.removePrefix("File:").substringBeforeLast('.').ifBlank { activeItem.title },
                                color = ApexPalette.TextPrimary,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val meta = listOfNotNull(
                                if (activeItem.isVideo && preferHd) "HD" else if (activeItem.isVideo) "SD" else "Photo",
                                StockMediaApi.formatDuration(activeItem.durationSec),
                                StockMediaApi.formatFileSize(readyActiveFile.length())
                            ).joinToString(" · ")
                            Text(
                                text = meta,
                                color = ApexPalette.TextSecondary,
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Button(
                            onClick = {
                                onStockDownloaded(activeItem.title.ifBlank { "Stock" }, readyActiveFile, activeItem.isVideo)
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ApexPalette.Accent,
                                contentColor = ApexPalette.OnAccent
                            ),
                            modifier = Modifier.testTag("stock_add_selected_button")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Add", fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
        }
    }
}

/**
 * Unified Upscale sheet (Prince, 13 Dec): Image / Video tabs.
 * Image = on-device x2 process; Video = existing enhancement.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UpscaleSheetOverlay(state: EditorState, vm: EditorViewModel) {
    if (!state.upscaleSheetOpen) return
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var tab by remember { mutableStateOf("Image") }
    var status by remember { mutableStateOf<String?>(null) }
    var progress by remember { mutableStateOf<Float?>(null) }
    var job by remember { mutableStateOf<Job?>(null) }
    val imageClip = state.project?.clips?.firstOrNull {
        it.id == state.selectedClipId && (it.type == ClipType.IMAGE || it.type == ClipType.OVERLAY)
    } ?: state.project?.clips?.firstOrNull { it.type == ClipType.IMAGE }

    ModalBottomSheet(
        onDismissRequest = { vm.closeUpscaleSheet() },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = false),
        containerColor = ApexPalette.BgSurface
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Upscale — quality barhao", style = MaterialTheme.typography.titleLarge)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(listOf("Image", "Video")) { t ->
                    if (t == tab) {
                        Button(onClick = { tab = t }) { Text(t, maxLines = 1, softWrap = false) }
                    } else {
                        OutlinedButton(onClick = { tab = t }) { Text(t, maxLines = 1, softWrap = false) }
                    }
                }
            }
            if (tab == "Video") {
                Text("Video upscale: timeline par rakha hissa enhance hota hai, 60fps bhi 30fps par process ho jata hai.",
                    style = MaterialTheme.typography.bodySmall)
                VideoUpscaleOverlay(vm = vm, onClose = { vm.closeUpscaleSheet() })
            } else {
                Text(
                    if (imageClip != null) "Selected image: ${imageClip.name} — x2 bada + saaf rang, phone par hi process hoga."
                    else "Pehle timeline par ek image lagao aur select karo, phir yahan upscale karo.",
                    style = MaterialTheme.typography.bodySmall
                )
                progress?.let { p ->
                    LinearProgressIndicator(progress = { p }, Modifier.fillMaxWidth())
                    TextButton(onClick = { job?.cancel(); progress = null; status = "Rok diya." }) { Text("Cancel") }
                }
                status?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                Button(
                    enabled = imageClip != null && progress == null,
                    onClick = {
                        val clip = imageClip ?: return@Button
                        job = scope.launch {
                            progress = 0f
                            runCatching {
                                ImageUpscaleEngine.upscale(context, clip.uri) { progress = it }
                            }.onSuccess { file ->
                                progress = null
                                vm.addDownloadedMediaClip("Upscaled · ${clip.name}", file.absolutePath, false)
                            }.onFailure {
                                progress = null
                                status = it.message ?: "Upscale nahi hua — dusri image try karo."
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth().testTag("upscale_image_apply")
                ) { Text("Image upscale karo") }
            }
        }
    }
}
