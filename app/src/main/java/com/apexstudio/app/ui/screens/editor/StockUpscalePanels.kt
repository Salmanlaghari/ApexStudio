package com.apexstudio.app.ui.screens.editor

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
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
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

private fun itemsFromJson(raw: String?): List<StockItem> {
    return runCatching {
        val arr = JSONArray(raw ?: "[]")
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            val url = o.optString("url")
            val isVideo = o.optBoolean("video")
            var thumb = o.optString("thumb")
            // Purane saved/cache items mein thumb = video file ho sakta hai;
            // usey Wikimedia poster-frame se badal do warna tile blank rahegi.
            if (isVideo) {
                val lower = thumb.substringBefore('?').lowercase()
                if (lower.endsWith(".webm") || lower.endsWith(".mp4") || lower.endsWith(".ogv")) {
                    thumb = StockMediaApi.deriveVideoThumbUrl(url)
                }
            }
            StockItem(o.optString("id"), o.optString("title"), thumb,
                url, isVideo, o.optString("creator"),
                o.optString("license"), o.optString("source"),
                o.optLong("date", 0L).takeIf { it > 0L })
        }
    }.getOrDefault(emptyList())
}

private fun itemsToJson(items: List<StockItem>): String {
    val arr = JSONArray()
    items.forEach { s ->
        arr.put(JSONObject().put("id", s.id).put("title", s.title).put("thumb", s.thumbUrl)
            .put("url", s.downloadUrl).put("video", s.isVideo).put("creator", s.creator)
            .put("license", s.license).put("source", s.source)
            .put("date", s.dateAddedSec ?: JSONObject.NULL))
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
 * Free stock library (Prince, 13 Dec): For You / Videos / Images /
 * Saved / Boards, search, tap = download + add to timeline. Only
 * license-free sources (Openverse images, Wikimedia Commons videos),
 * creator + license shown on every item. No sign-in gate.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StockLibraryOverlay(state: EditorState, vm: EditorViewModel) {
    if (!state.stockLibraryOpen) return
    ModalBottomSheet(
        onDismissRequest = { vm.closeStockLibrary() },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = false),
        containerColor = ApexPalette.BgSurface
    ) {
        StockLibraryContent(
            onStockDownloaded = { title, file, isVideo ->
                vm.addDownloadedMediaClip(title.ifBlank { "Stock" }, file.absolutePath, isVideo)
            },
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        )
    }
}

/**
 * Reusable body of the real free stock library (Openverse images,
 * Wikimedia Commons videos), shared by [StockLibraryOverlay] and the
 * CapCut-style media picker's Stock tab.
 */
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
            PickerMediaFilter.ALL -> listOf("Recent", "Stock")
        }
    }
    var tab by remember(availableTabs) { mutableStateOf(availableTabs.first()) }
    var query by remember { mutableStateOf("") }
    var items by remember { mutableStateOf<List<StockItem>>(emptyList()) }
    var status by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var loadFailed by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf<Float?>(null) }
    var loadJob by remember { mutableStateOf<Job?>(null) }
    var downloadJob by remember { mutableStateOf<Job?>(null) }

    fun filterForCaller(raw: List<StockItem>): List<StockItem> = when (allowedFilter) {
        PickerMediaFilter.VIDEO_ONLY -> raw.filter { it.isVideo }
        PickerMediaFilter.PHOTO_ONLY -> raw.filter { !it.isVideo }
        PickerMediaFilter.ALL -> raw
    }

    fun load(queryOverride: String? = null, tabOverride: String? = null) {
        loadJob?.cancel()
        if ((tabOverride ?: tab) == "Recent" ||
            (tabOverride ?: tab) == "Saved" ||
            (tabOverride ?: tab) == "Boards"
        ) {
            busy = false
            items = StockMediaApi.sortStockNewestFirst(filterForCaller(savedItems(context)))
            loadFailed = false
            status = if (items.isEmpty()) {
                "Saved khali hai — kisi item par Save dabao, yahan aa jayega."
            } else {
                null
            }
            return
        }
        val currentTab = tabOverride ?: tab
        val currentQuery = queryOverride ?: query
        busy = true
        status = null
        loadFailed = false
        loadJob = scope.launch {
            val imagesResult = runCatching {
                when (currentTab) {
                    "Videos" -> emptyList()
                    else -> StockMediaApi.searchImages(currentQuery.ifBlank { "nature" })
                }
            }
            val videosResult = runCatching {
                when (currentTab) {
                    "Images" -> emptyList()
                    else -> StockMediaApi.searchVideos(currentQuery.ifBlank { "nature" })
                }
            }
            if (!isActive || tab != currentTab || query != currentQuery) return@launch
            val imageItems = imagesResult.getOrDefault(emptyList())
            val videoItems = videosResult.getOrDefault(emptyList())
            val bothFailed = imagesResult.isFailure && videosResult.isFailure
            val singleFailed = (currentTab == "Images" && imagesResult.isFailure) ||
                (currentTab == "Videos" && videosResult.isFailure)

            if (bothFailed || singleFailed) {
                val error = (imagesResult.exceptionOrNull() ?: videosResult.exceptionOrNull())
                val cached = filterForCaller(loadCache(context, currentTab, currentQuery))
                if (cached.isNotEmpty()) {
                    items = StockMediaApi.sortStockNewestFirst(cached)
                    status = "Internet nahi mila — pichle saved items dikha raha hun. Dobara try karo."
                    loadFailed = true
                } else {
                    val fallback = filterForCaller(fallbackForTab(currentTab))
                    if (fallback.isNotEmpty()) {
                        items = StockMediaApi.sortStockNewestFirst(fallback)
                        status = if (currentQuery.isNotBlank() && !currentQuery.trim().equals("nature", ignoreCase = true)) {
                            "Internet se load nahi hua — ye tayyar items hain, aapki search se match nahi karte. Download ke liye internet chahiye. Dobara try karo."
                        } else {
                            "Internet se load nahi hua — ye tayyar items hain, download ke liye internet chahiye hoga. Dobara try karo."
                        }
                        loadFailed = true
                    } else {
                        items = emptyList()
                        status = "Internet se load nahi hua${httpReason(error)} — Dobara try karo dabao."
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
                    status = "Kuch items load nahi hue — Dobara try karo."
                } else {
                    loadFailed = false
                    if (loaded.isNotEmpty()) {
                        saveCache(context, currentTab, currentQuery, loaded)
                    }
                    status = if (loaded.isEmpty()) "Kuch nahi mila — dusra lafz try karo." else null
                }
            }
            busy = false
        }
    }
    LaunchedEffect(tab, allowedFilter) { load() }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Free Stock — video aur images", style = MaterialTheme.typography.titleLarge)
        Text("Sab license-free hai, sign-in nahi chahiye. Tap karo, download hokar timeline par lag jayega. Creator aur license har item par likha hai.",
            style = MaterialTheme.typography.bodySmall)
        // Chips share a single Row with weight(1f) so none are clipped.
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            availableTabs.forEach { t ->
                if (t == tab) {
                    Button(
                        onClick = { tab = t },
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 2.dp)
                    ) { Text(t, maxLines = 1, softWrap = false, fontSize = 12.sp, textAlign = TextAlign.Center) }
                } else {
                    OutlinedButton(
                        onClick = { tab = t },
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 2.dp)
                    ) { Text(t, maxLines = 1, softWrap = false, fontSize = 12.sp, textAlign = TextAlign.Center) }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                query,
                { query = it },
                label = { Text("Search — nature, city, food…") },
                modifier = Modifier.weight(1f),
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { if (!busy) load() })
            )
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
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        progress?.let { p ->
            LinearProgressIndicator(progress = { p }, Modifier.fillMaxWidth())
            TextButton(onClick = { downloadJob?.cancel(); progress = null; status = "Download rok diya." }) { Text("Cancel") }
        }
        status?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
        if (loadFailed) {
            Button(onClick = { load() }, enabled = !busy) { Text("Dobara try karo", maxLines = 1, softWrap = false) }
        }
        // Recomputed per recomposition; purely cosmetic.
        val nowSec = System.currentTimeMillis() / 1000L
        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            modifier = Modifier.fillMaxWidth().heightIn(max = 520.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(items) { item ->
                Column(Modifier.clickable {
                    downloadJob = scope.launch {
                        progress = 0f; status = null; loadFailed = false
                        runCatching {
                            val dir = File(context.filesDir, "stock").apply { mkdirs() }
                            val ext = item.downloadUrl.substringAfterLast('.', "jpg").take(4)
                            val dest = File(dir, "stock-${item.id.hashCode()}.$ext")
                            StockMediaApi.download(item.downloadUrl, dest) { progress = it }
                            dest
                        }.onSuccess { file ->
                            progress = null
                            onStockDownloaded(item.title.ifBlank { "Stock" }, file, item.isVideo)
                        }.onFailure {
                            progress = null
                            status = "Download nahi hua — internet check karke dobara tap karo."
                        }
                    }
                }.testTag("stock_${item.id}")) {
                    val thumbDark = Color(0xFF26282E)
                    Box(
                        Modifier.fillMaxWidth().aspectRatio(1f).background(thumbDark),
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
                        if (item.isVideo) {
                            Text(
                                "▶",
                                color = Color.White,
                                fontSize = 28.sp,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.align(Alignment.Center)
                            )
                        }
                        val addedSec = item.dateAddedSec
                        if (addedSec != null && isNewItem(addedSec, nowSec)) {
                            Surface(
                                color = ApexPalette.Accent,
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(5.dp)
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
                    }
                    Text(if (item.isVideo) "▶ Video" else "Image", style = MaterialTheme.typography.labelSmall)
                    Text("${item.creator} · ${item.license}", style = MaterialTheme.typography.labelSmall, maxLines = 2)
                    TextButton(onClick = { saveItem(context, item); status = "Saved mein lag gaya." }) { Text("Save") }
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
