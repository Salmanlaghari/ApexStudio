package com.apexstudio.app.ui.screens.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items as lazyRowItems
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.apexstudio.app.data.stickers.Sticker749Pack
import com.apexstudio.app.ui.theme.EditorPalette as ApexPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun Sticker749Section(
    onAddSticker: (assetPath: String, category: String, name: String) -> Unit,
    canAddStickers: Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var items by remember { mutableStateOf<List<Sticker749Pack.Item>?>(null) }
    var loading by remember { mutableStateOf(true) }
    var downloading by remember { mutableStateOf(false) }
    var progressDone by remember { mutableStateOf(0L) }
    var progressTotal by remember { mutableStateOf(0L) }
    var downloadError by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("All") }

    LaunchedEffect(Unit) {
        loading = true
        val loaded = withContext(Dispatchers.IO) {
            Sticker749Pack.installedItems(context)
        }
        items = loaded
        loading = false
    }

    Column(modifier = modifier) {
        when {
            loading && items == null -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = ApexPalette.NeonCyan)
                }
            }

            items.isNullOrEmpty() -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = "749 stickers · 740 vector + 9 Premium AI",
                        color = ApexPalette.TextPrimary,
                        style = MaterialTheme.typography.titleMedium,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(12.dp))

                    Button(
                        onClick = {
                            if (downloading) return@Button
                            downloading = true
                            downloadError = null
                            progressDone = 0L
                            progressTotal = 0L
                            scope.launch {
                                val result = withContext(Dispatchers.IO) {
                                    Sticker749Pack.download(context) { done, total ->
                                        scope.launch(Dispatchers.Main) {
                                            progressDone = done
                                            progressTotal = total
                                        }
                                    }
                                }
                                downloading = false
                                if (result == null) {
                                    val loaded = withContext(Dispatchers.IO) {
                                        Sticker749Pack.installedItems(context)
                                    }
                                    items = loaded
                                } else {
                                    downloadError = result
                                }
                            }
                        },
                        enabled = !downloading,
                        modifier = Modifier.testTag("sticker749-download"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ApexPalette.NeonCyan,
                            contentColor = ApexPalette.BgBase,
                            disabledContainerColor = ApexPalette.NeonCyan.copy(alpha = 0.4f),
                            disabledContentColor = ApexPalette.TextSecondary
                        )
                    ) {
                        Text(
                            text = if (downloadError != null) "Retry download" else "Download sticker pack (25 MB)"
                        )
                    }

                    if (downloading) {
                        Spacer(modifier = Modifier.height(12.dp))
                        val percent = if (progressTotal > 0) {
                            ((progressDone * 100) / progressTotal).toInt()
                        } else {
                            0
                        }
                        LinearProgressIndicator(
                            progress = {
                                if (progressTotal > 0) {
                                    (progressDone.toFloat() / progressTotal.toFloat()).coerceIn(0f, 1f)
                                } else {
                                    0f
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            color = ApexPalette.NeonCyan,
                            trackColor = ApexPalette.BgElevated
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "$percent%",
                            color = ApexPalette.TextSecondary,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }

                    if (downloadError != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = downloadError ?: "",
                            color = ApexPalette.Warning,
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }

            else -> {
                val currentItems = items ?: emptyList()
                val categories = remember(currentItems) {
                    Sticker749Pack.categories(currentItems)
                }
                val filtered = remember(currentItems, query, selectedCategory) {
                    val searched = if (query.isBlank()) {
                        currentItems
                    } else {
                        Sticker749Pack.search(currentItems, query)
                    }
                    if (selectedCategory == "All") {
                        searched
                    } else {
                        searched.filter { it.category == selectedCategory }
                    }
                }

                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                        .testTag("sticker749-search"),
                    placeholder = {
                        Text(
                            text = "Search 749 stickers…",
                            color = ApexPalette.TextSecondary
                        )
                    },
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

                val chipList = remember(categories) { listOf("All") + categories }
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    lazyRowItems(chipList) { category ->
                        val isPremium = category == "Premium AI"
                        val isSelected = category == selectedCategory
                        val borderColor = when {
                            isSelected && isPremium -> ApexPalette.Warning
                            isSelected -> ApexPalette.NeonCyan
                            isPremium -> ApexPalette.Warning.copy(alpha = 0.6f)
                            else -> ApexPalette.BorderGlass
                        }
                        val textColor = when {
                            isSelected && isPremium -> ApexPalette.Warning
                            isSelected -> ApexPalette.NeonCyan
                            isPremium -> ApexPalette.Warning
                            else -> ApexPalette.TextSecondary
                        }
                        Box(
                            modifier = Modifier
                                .border(
                                    width = if (isSelected || isPremium) 1.5.dp else 1.dp,
                                    color = borderColor,
                                    shape = RoundedCornerShape(16.dp)
                                )
                                .background(
                                    color = if (isSelected) {
                                        ApexPalette.BgElevated
                                    } else {
                                        Color.Transparent
                                    },
                                    shape = RoundedCornerShape(16.dp)
                                )
                                .clickable { selectedCategory = category }
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = category,
                                color = textColor,
                                fontSize = 13.sp,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                            )
                        }
                    }
                }

                if (!canAddStickers) {
                    Text(
                        text = "Add a main-track video clip before applying stickers.",
                        color = ApexPalette.Warning,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }

                if (filtered.isEmpty()) {
                    Text(
                        text = "No stickers match",
                        color = ApexPalette.TextSecondary,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }

                LazyVerticalGrid(
                    columns = GridCells.Fixed(6),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .testTag("sticker749-grid"),
                    contentPadding = PaddingValues(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(filtered, key = { it.id }) { item ->
                        // Opaque elevated cell: glassy premium stickers
                        // stay visible instead of dissolving into the
                        // dark sheet background.
                        Box(
                            modifier = Modifier
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(ApexPalette.BgElevated)
                                .padding(3.dp)
                        ) {
                            AsyncImage(
                                model = Sticker749Pack.itemFile(context, item),
                                contentDescription = item.name,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .aspectRatio(1f)
                                    .clickable(enabled = canAddStickers) {
                                        onAddSticker(
                                            Sticker749Pack.assetPath(item),
                                            item.category,
                                            item.name
                                        )
                                    }
                            )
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
}
