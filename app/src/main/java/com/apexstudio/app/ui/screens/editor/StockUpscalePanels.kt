package com.apexstudio.app.ui.screens.editor

import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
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
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

private fun savedItems(context: Context): List<StockItem> {
    val raw = context.getSharedPreferences("stock_library", Context.MODE_PRIVATE)
        .getString("saved", "[]") ?: "[]"
    return runCatching {
        val arr = JSONArray(raw)
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            StockItem(o.optString("id"), o.optString("title"), o.optString("thumb"),
                o.optString("url"), o.optBoolean("video"), o.optString("creator"),
                o.optString("license"), o.optString("source"))
        }
    }.getOrDefault(emptyList())
}

private fun saveItem(context: Context, item: StockItem) {
    val current = savedItems(context).filterNot { it.id == item.id } + item
    val arr = JSONArray()
    current.forEach { s ->
        arr.put(JSONObject().put("id", s.id).put("title", s.title).put("thumb", s.thumbUrl)
            .put("url", s.downloadUrl).put("video", s.isVideo).put("creator", s.creator)
            .put("license", s.license).put("source", s.source))
    }
    context.getSharedPreferences("stock_library", Context.MODE_PRIVATE)
        .edit().putString("saved", arr.toString()).apply()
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
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var tab by remember { mutableStateOf("For You") }
    var query by remember { mutableStateOf("") }
    var items by remember { mutableStateOf<List<StockItem>>(emptyList()) }
    var status by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf<Float?>(null) }
    var job by remember { mutableStateOf<Job?>(null) }

    fun load() {
        if (tab == "Saved" || tab == "Boards") { items = savedItems(context); status = null; return }
        busy = true; status = null
        job = scope.launch {
            runCatching {
                when (tab) {
                    "Videos" -> StockMediaApi.searchVideos(query)
                    "Images" -> StockMediaApi.searchImages(query)
                    else -> StockMediaApi.searchImages(query.ifBlank { "nature" }) +
                        runCatching { StockMediaApi.searchVideos(query.ifBlank { "nature" }) }.getOrDefault(emptyList())
                }
            }.onSuccess { items = it; if (it.isEmpty()) status = "Kuch nahi mila — dusra lafz try karo." }
                .onFailure { status = "Internet se load nahi hua — connection check karke dobara try karo." }
            busy = false
        }
    }
    LaunchedEffect(tab) { load() }

    ModalBottomSheet(
        onDismissRequest = { vm.closeStockLibrary() },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = false),
        containerColor = ApexPalette.BgSurface
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Free Stock — video aur images", style = MaterialTheme.typography.titleLarge)
            Text("Sab license-free hai, sign-in nahi chahiye. Tap karo, download hokar timeline par lag jayega. Creator aur license har item par likha hai.",
                style = MaterialTheme.typography.bodySmall)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("For You", "Videos", "Images", "Saved", "Boards").forEach { t ->
                    if (t == tab) Button(onClick = { tab = t }) { Text(t) }
                    else OutlinedButton(onClick = { tab = t }) { Text(t) }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(query, { query = it }, label = { Text("Search — nature, city, food…") },
                    modifier = Modifier.weight(1f))
                Button(onClick = { load() }, enabled = !busy) { Text("Dhoondo") }
            }
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            progress?.let { p ->
                LinearProgressIndicator(progress = { p }, Modifier.fillMaxWidth())
                TextButton(onClick = { job?.cancel(); progress = null; status = "Download rok diya." }) { Text("Cancel") }
            }
            status?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(items) { item ->
                    Column(Modifier.clickable {
                        job = scope.launch {
                            progress = 0f; status = null
                            runCatching {
                                val dir = File(context.filesDir, "stock").apply { mkdirs() }
                                val ext = item.downloadUrl.substringAfterLast('.', "jpg").take(4)
                                val dest = File(dir, "stock-${item.id.hashCode()}.$ext")
                                StockMediaApi.download(item.downloadUrl, dest) { progress = it }
                                dest
                            }.onSuccess { file ->
                                progress = null
                                vm.addDownloadedMediaClip(item.title.ifBlank { "Stock" }, file.absolutePath, item.isVideo)
                            }.onFailure {
                                progress = null
                                status = "Download nahi hua — dobara tap karke try karo."
                            }
                        }
                    }.testTag("stock_${item.id}")) {
                        AsyncImage(item.thumbUrl, item.title, Modifier.fillMaxWidth().aspectRatio(1f),
                            contentScale = ContentScale.Crop)
                        Text(if (item.isVideo) "▶ Video" else "Image", style = MaterialTheme.typography.labelSmall)
                        Text("${item.creator} · ${item.license}", style = MaterialTheme.typography.labelSmall, maxLines = 2)
                        TextButton(onClick = { saveItem(context, item); status = "Saved mein lag gaya." }) { Text("Save") }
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
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Image", "Video").forEach { t ->
                    if (t == tab) Button(onClick = { tab = t }) { Text(t) }
                    else OutlinedButton(onClick = { tab = t }) { Text(t) }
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
