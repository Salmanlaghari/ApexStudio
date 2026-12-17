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

import com.apexstudio.app.data.stickers.TextPack

@Composable
fun TextPackSection(
    onAddItem: (assetPath: String, category: String, name: String) -> Unit,
    canAdd: Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var catalog by remember { mutableStateOf<PreviewCatalog?>(null) }
    var downloadedIds by remember { mutableStateOf<Set<String>>(emptySet()) }

    LaunchedEffect(Unit) {
        val loaded = withContext(Dispatchers.IO) {
            val cat = PackPreviewCatalogs.text(context)
            val downloaded = cat?.items
                ?.filter { ZipItemDownloader.isEntryDownloaded(context, TextPack.PACK_ID, it.entry()) }
                ?.map { it.id }?.toSet() ?: emptySet()
            cat to downloaded
        }
        catalog = loaded.first
        downloadedIds = loaded.second
    }

    BlurPreviewPackGrid(
        catalog = catalog,
        packId = TextPack.PACK_ID,
        packUrl = TextPack.PACK_URL,
        downloadedIds = downloadedIds,
        onDownloadedChanged = { downloadedIds = it },
        onAddItem = { item ->
            onAddItem(
                TextPack.assetPath(
                    TextPack.Item(item.id, item.name, item.category, item.file, item.tags, item.kind)
                ),
                item.category,
                item.name
            )
        },
        canAdd = canAdd,
        downloadAllLabel = "Download all (49 MB)",
        onDownloadAll = { onProgress ->
            withContext(Dispatchers.IO) { TextPack.download(context, onProgress) }
        },
        searchPlaceholder = "Search 1878 text styles…",
        testTagPrefix = "textpack",
        modifier = modifier
    )
}
