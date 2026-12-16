// app/src/main/java/com/apexstudio/app/ui/screens/editor/TextPackSection.kt
package com.apexstudio.app.ui.screens.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.apexstudio.app.data.stickers.TextPack
import com.apexstudio.app.ui.theme.EditorPalette as ApexPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun TextPackSection(
    onAddItem: (assetPath: String, category: String, name: String) -> Unit,
    canAdd: Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var items by remember { mutableStateOf<List<TextPack.Item>>(emptyList()) }
    var loaded by remember { mutableStateOf(false) }
    var downloading by remember { mutableStateOf(false) }
    var progressPercent by remember { mutableStateOf<Int?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf<String?>(null) }

    suspend fun reload() {
        val loadedItems = withContext(Dispatchers.IO) { TextPack.installedItems(context) }
        items = loadedItems
        loaded = true
    }

    LaunchedEffect(Unit) { reload() }

    fun startDownload() {
        if (downloading) return
        scope.launch {
            downloading = true
            error = null
            progressPercent = 0
            val result = withContext(Dispatchers.IO) {
                TextPack.download(context) { percent ->
                    scope.launch(Dispatchers.Main) { progressPercent = percent }
                }
            }
            downloading = false
            if (result == null) {
                progressPercent = null
                reload()
            } else {
                error = result
            }
        }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        if (items.isEmpty()) {
            // Always show the download entry when the pack is not installed
            // (also after the initial load finishes empty).
            run {
                Text(
                    text = "1878 text graphics · Text Badges, 3D Fonts, 3D Stickers",
                    color = ApexPalette.TextPrimary,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
                Button(
                    onClick = { startDownload() },
                    enabled = !downloading,
                    modifier = Modifier.testTag("textpack-download")
                ) {
                    Text("Download text pack (49 MB)")
                }
                if (downloading) {
                    val percent = progressPercent ?: 0
                    LinearProgressIndicator(
                        progress = { percent / 100f },
                        color = ApexPalette.NeonCyan,
                        modifier = Modifier.fillMaxWidth().padding(top = 12.dp)
                    )
                    Text(
                        text = "$percent%",
                        color = ApexPalette.TextSecondary,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
                if (error != null) {
                    Text(
                        text = error!!,
                        color = ApexPalette.Warning,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                    Button(
                        onClick = { startDownload() },
                        enabled = !downloading,
                        modifier = Modifier.padding(top = 8.dp)
                    ) {
                        Text("Retry download")
                    }
                }
            }
        } else {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search text pack…") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("textpack-search")
            )
            val allCategories = remember(items) { TextPack.categories(items) }
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(vertical = 8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                item {
                    val selected = selectedCategory == null
                    Text(
                        text = "All",
                        color = if (selected) ApexPalette.NeonCyan else ApexPalette.TextSecondary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (selected) ApexPalette.BgElevated else ApexPalette.BgBase)
                            .border(1.dp, ApexPalette.BorderGlass, RoundedCornerShape(16.dp))
                            .clickable { selectedCategory = null }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
                items(allCategories) { category ->
                    val selected = selectedCategory == category
                    Text(
                        text = category,
                        color = if (selected) ApexPalette.NeonCyan else ApexPalette.TextSecondary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (selected) ApexPalette.BgElevated else ApexPalette.BgBase)
                            .border(1.dp, ApexPalette.BorderGlass, RoundedCornerShape(16.dp))
                            .clickable { selectedCategory = category }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }
            if (!canAdd) {
                Text(
                    text = "Add a main-track video clip before applying text graphics.",
                    color = ApexPalette.Warning,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
            }
            val filtered = remember(items, query, selectedCategory) {
                TextPack.search(items, query).filter { selectedCategory == null || it.category == selectedCategory }
            }
            if (filtered.isEmpty()) {
                Text(
                    text = "No items match",
                    color = ApexPalette.TextSecondary,
                    modifier = Modifier.padding(16.dp)
                )
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(5),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    contentPadding = PaddingValues(4.dp),
                    modifier = Modifier.fillMaxWidth().weight(1f).testTag("textpack-grid")
                ) {
                    items(filtered, key = { it.id }) { item ->
                        val file = remember(item) { TextPack.itemFile(context, item) }
                        AsyncImage(
                            model = file,
                            contentDescription = item.name,
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(1f)
                                .background(ApexPalette.BgElevated, RoundedCornerShape(8.dp))
                                .clickable(enabled = canAdd) {
                                    onAddItem(TextPack.assetPath(item), item.category, item.name)
                                }
                        )
                    }
                }
            }
        }
    }
}
