package com.apexstudio.app.ui.screens.editor

import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.BlurOn
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material.icons.filled.CenterFocusWeak
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Grain
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Texture
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apexstudio.app.data.fx.DownloadedFxEffect
import com.apexstudio.app.data.fx.FxPreset
import com.apexstudio.app.data.packs.download.PackManager
import com.apexstudio.app.ui.theme.EditorPalette as ApexPalette

private const val FX_PANEL_LOG_TAG = "FxPanel"

/**
 * Bottom-sheet FX picker: "Original" + every real-time FX preset,
 * each tile carrying a distinct gradient + glyph, plus an intensity
 * slider that fades the chosen effect from subtle to full. Selecting
 * a preset pushes a [com.apexstudio.app.data.fx.FxGlEffect] into the
 * live preview effect chain (and later into the export).
 */
@Composable
fun FxPanel(
    activeFxId: String?,
    intensity: Float,
    onFxSelected: (String?) -> Unit,
    onIntensityChange: (Float) -> Unit,
    onIntensityChangeFinished: () -> Unit = {},
    speed: Float = 1f,
    onSpeedChange: (Float) -> Unit = {},
    onSpeedChangeFinished: () -> Unit = {},
    downloadedEffects: List<DownloadedFxEffect> = emptyList(),
    effectsPackState: PackManager.PackState? = null,
    onDownloadEffectsPack: (() -> Unit)? = null,
    onKeyframesClick: (() -> Unit)? = null,
    onClose: () -> Unit
) {
    val context = LocalContext.current.applicationContext
    val keyboardController = LocalSoftwareKeyboardController.current
    var searchOpen by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var activeCategory by remember { mutableStateOf("All") }
    var recentSearches by remember(context) {
        mutableStateOf(FxSearchCatalog.loadRecent(context))
    }
    val uniqueDownloadedEffects = remember(downloadedEffects) {
        uniqueDownloadedFxEffects(downloadedEffects)
    }
    val searchResults = remember(searchQuery, uniqueDownloadedEffects) {
        FxSearchCatalog.search(searchQuery, uniqueDownloadedEffects)
    }
    fun recordSearch(query: String) {
        if (query.isBlank()) return
        recentSearches = FxSearchCatalog.addRecent(recentSearches, query)
        FxSearchCatalog.saveRecent(context, recentSearches)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            // Keep the preview visible; FX presets and categories are already horizontal.
            .heightIn(max = if (searchOpen) 520.dp else 240.dp)
            .navigationBarsPadding()
            .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
            .background(ApexPalette.BgSurface)
            .border(1.dp, ApexPalette.BorderGlass, RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
            .padding(16.dp)
            .testTag("fx-panel-root")
    ) {
        // Drag handle
        Box(
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .size(width = 36.dp, height = 4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(ApexPalette.TextTertiary.copy(alpha = 0.5f))
        )
        Spacer(Modifier.height(8.dp))

        // Keep the title and Close action pinned while controls scroll inside
        // the compact editor workspace.
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "FX",
                color = ApexPalette.TextPrimary,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = {
                    if (searchOpen) {
                        searchOpen = false
                        searchQuery = ""
                        keyboardController?.hide()
                    } else searchOpen = true
                },
                modifier = Modifier
                    .size(44.dp)
                    .testTag("fx-search-toggle")
            ) {
                Icon(
                    if (searchOpen) Icons.Default.Close else Icons.Default.Search,
                    contentDescription = if (searchOpen) "Close effect search" else "Search effects",
                    tint = ApexPalette.NeonCyan,
                    modifier = Modifier.size(22.dp)
                )
            }
            IconButton(onClick = onClose, modifier = Modifier.size(44.dp)) {
                Icon(
                    Icons.Default.Close,
                    contentDescription = "Close FX",
                    tint = ApexPalette.NeonCyan,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        Spacer(Modifier.height(10.dp))

        // Presets and controls are the only vertically scrollable area. The
        // preset and category pickers themselves remain horizontal lists.
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
        ) {
        if (searchOpen) {
            FxSearchBrowser(
                query = searchQuery,
                onQueryChange = { searchQuery = it },
                onRecordSearch = ::recordSearch,
                recentQueries = recentSearches,
                onClearRecent = {
                    recentSearches = emptyList()
                    FxSearchCatalog.clearRecent(context)
                },
                results = searchResults,
                activeFxId = activeFxId,
                onFxSelected = { result ->
                    recordSearch(searchQuery)
                    onFxSelected(result.id)
                },
                effectsPackState = effectsPackState,
                downloadedCount = uniqueDownloadedEffects.size,
                onDownloadEffectsPack = onDownloadEffectsPack,
            )
        } else {
        if (activeCategory == "Downloaded") {
            val state = effectsPackState
            val damagedInstalledPack = state == PackManager.PackState.Downloaded && downloadedEffects.isEmpty()
            val canDownload = state == PackManager.PackState.NotDownloaded ||
                state == PackManager.PackState.UpdateAvailable || state is PackManager.PackState.Failed ||
                damagedInstalledPack
            val status: String? = when (state) {
                PackManager.PackState.NotDownloaded -> "Download 30 effects · 5.2 KB"
                PackManager.PackState.UpdateAvailable -> "Update FX pack · 5.2 KB"
                is PackManager.PackState.Downloading -> {
                    val percent = if (state.fraction >= 0f) " · ${(state.fraction * 100).toInt()}%" else ""
                    "Downloading FX pack$percent"
                }
                PackManager.PackState.Downloaded -> if (downloadedEffects.isEmpty()) {
                    "No verified FX profiles · tap to reinstall"
                } else "${downloadedEffects.size} verified effects ready"
                is PackManager.PackState.Failed -> "Retry FX pack download · ${state.reason.take(90)}"
                PackManager.PackState.ComingSoon -> null
                null -> "Checking downloadable FX…"
            }
            if (status != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(ApexPalette.BgElevated)
                        .border(1.dp, ApexPalette.BorderGlass, RoundedCornerShape(10.dp))
                        .clickable(enabled = canDownload && onDownloadEffectsPack != null) {
                            onDownloadEffectsPack?.invoke()
                        }
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        status,
                        color = if (canDownload) ApexPalette.NeonCyan else ApexPalette.TextSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Spacer(Modifier.height(8.dp))
            }
        }

        // Category pills: plain-language taxonomy with honest live
        // counts computed from the real catalog (see
        // EffectsSheetCatalog.plainCategoryFor). "All" and
        // "Downloaded" also count the verified downloaded pack.
        val categoryPills = remember(uniqueDownloadedEffects) {
            buildList {
                add("All" to "All · ${FxPreset.values().size + uniqueDownloadedEffects.size}")
                EffectsSheetCatalog.categoriesWithCounts().forEach { (category, count) ->
                    add(category.name to "${category.label} · $count")
                }
                add("Downloaded" to "Downloaded · ${uniqueDownloadedEffects.size}")
            }
        }
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth().testTag("fx-category-list")
        ) {
            items(categoryPills, key = { it.first }) { (key, label) ->
                val selected = key == activeCategory
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            if (selected) ApexPalette.NeonCyan.copy(alpha = 0.2f)
                            else ApexPalette.BgElevated
                        )
                        .border(
                            1.dp,
                            if (selected) ApexPalette.NeonCyan else ApexPalette.BorderGlass,
                            RoundedCornerShape(10.dp)
                        )
                        .selectable(selected = selected, role = Role.Tab) { activeCategory = key }
                        .semantics { contentDescription = label }
                        .testTag("fx-category-${key.lowercase().replace("_", "-")}")
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(
                        label,
                        color = if (selected) ApexPalette.NeonCyan else ApexPalette.TextSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
        // One-line plain explanation of the chosen category.
        EffectCategory.values().firstOrNull { it.name == activeCategory }?.let { category ->
            Text(
                category.description,
                color = ApexPalette.TextTertiary,
                fontSize = 11.sp,
                modifier = Modifier.padding(top = 6.dp)
                    .testTag("fx-category-description")
            )
        }
        Spacer(Modifier.height(10.dp))

        val displayedPresets = remember(activeCategory) {
            when (activeCategory) {
                "All" -> FxPreset.values().toList()
                "Downloaded" -> emptyList()
                else -> EffectCategory.values()
                    .firstOrNull { it.name == activeCategory }
                    ?.let { EffectsSheetCatalog.effectsIn(it) }
                    ?: FxPreset.values().toList()
            }
        }
        val displayedDownloadedEffects = remember(activeCategory, downloadedEffects) {
            if (activeCategory == "Downloaded" || activeCategory == "All") {
                uniqueDownloadedFxEffects(downloadedEffects)
            } else emptyList()
        }

        key(activeCategory) {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth().testTag("fx-preset-list")
            ) {
                item {
                    FxChip(
                        label = "Original",
                        icon = null,
                        colors = listOf(ApexPalette.BgElevated, ApexPalette.BgDeep),
                        selected = activeFxId == null,
                        onClick = { onFxSelected(null) }
                    )
                }
                items(
                    displayedDownloadedEffects,
                    key = { it.id }
                ) { effect ->
                    FxChip(
                        label = effect.label,
                        icon = Icons.Default.Layers,
                        colors = colorsForFamily(effect.family),
                        selected = activeFxId == effect.id,
                        onClick = { onFxSelected(effect.id) }
                    )
                }
                items(displayedPresets, key = { it.id }) { preset ->
                    FxChip(
                        label = preset.label,
                        icon = iconFor(preset),
                        colors = colorsFor(preset),
                        selected = activeFxId == preset.id,
                        onClick = { onFxSelected(preset.id) }
                    )
                }
            }
        }
        }

        Spacer(Modifier.height(16.dp))

        Text(
            "Intensity",
            color = ApexPalette.TextSecondary,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold
        )
        Slider(
            value = intensity,
            onValueChange = onIntensityChange,
            onValueChangeFinished = onIntensityChangeFinished,
            modifier = Modifier.testTag("fx-intensity-slider"),
            enabled = activeFxId != null,
            colors = SliderDefaults.colors(
                thumbColor = ApexPalette.NeonCyan,
                activeTrackColor = ApexPalette.NeonCyan,
                inactiveTrackColor = ApexPalette.BgElevated
            )
        )

        // Speed control, only for animated (time-driven) presets.
        val isAnimatedFx = FxPreset.byId(activeFxId)?.isAnimated == true ||
            downloadedEffects.any { it.id == activeFxId && it.isAnimated }
        if (isAnimatedFx) {
            Spacer(Modifier.height(8.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    "Speed",
                    color = ApexPalette.TextSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    "${String.format(java.util.Locale.US, "%.1f", speed)}x",
                    color = ApexPalette.NeonCyan,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Slider(
                value = speed,
                onValueChange = onSpeedChange,
                onValueChangeFinished = onSpeedChangeFinished,
                modifier = Modifier.testTag("fx-speed-slider"),
                valueRange = 0.1f..4f,
                colors = SliderDefaults.colors(
                    thumbColor = ApexPalette.NeonCyan,
                    activeTrackColor = ApexPalette.NeonCyan,
                    inactiveTrackColor = ApexPalette.BgElevated
                )
            )
        }

        } // end scrollable controls

        if (onKeyframesClick != null) {
            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(ApexPalette.BgElevated.copy(alpha = 0.6f))
                    .border(1.dp, ApexPalette.BorderGlass, RoundedCornerShape(10.dp))
                    .clickable { onKeyframesClick() }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Default.Timeline, null,
                    tint = ApexPalette.NeonCyan,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    "Keyframe animation (scale / rotate / position)",
                    color = ApexPalette.NeonCyan,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun FxSearchBrowser(
    query: String,
    onQueryChange: (String) -> Unit,
    onRecordSearch: (String) -> Unit,
    recentQueries: List<String>,
    onClearRecent: () -> Unit,
    results: List<FxSearchResult>,
    activeFxId: String?,
    onFxSelected: (FxSearchResult) -> Unit,
    effectsPackState: PackManager.PackState?,
    downloadedCount: Int,
    onDownloadEffectsPack: (() -> Unit)?,
) {
    val keyboardController = LocalSoftwareKeyboardController.current
    Column(modifier = Modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            modifier = Modifier.fillMaxWidth().testTag("fx-search-field"),
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            placeholder = { Text("Search effects") },
            leadingIcon = {
                Icon(Icons.Default.Search, contentDescription = null, tint = ApexPalette.NeonCyan)
            },
            trailingIcon = if (query.isNotEmpty()) {
                {
                    IconButton(onClick = { onQueryChange("") }) {
                        Icon(Icons.Default.Close, contentDescription = "Clear effect search")
                    }
                }
            } else null,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = {
                onRecordSearch(query)
                keyboardController?.hide()
            }),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = ApexPalette.TextPrimary,
                unfocusedTextColor = ApexPalette.TextPrimary,
                focusedContainerColor = ApexPalette.BgElevated,
                unfocusedContainerColor = ApexPalette.BgElevated,
                focusedBorderColor = ApexPalette.NeonCyan,
                unfocusedBorderColor = ApexPalette.BorderGlass,
                cursorColor = ApexPalette.NeonCyan,
            ),
        )
        Spacer(Modifier.height(12.dp))

        if (query.isBlank()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "Recent searches",
                    color = ApexPalette.TextPrimary,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp,
                    modifier = Modifier.weight(1f),
                )
                if (recentQueries.isNotEmpty()) {
                    Text(
                        "Clear",
                        color = ApexPalette.NeonCyan,
                        fontSize = 12.sp,
                        modifier = Modifier
                            .heightIn(min = 44.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(role = Role.Button, onClick = onClearRecent)
                            .padding(horizontal = 10.dp, vertical = 12.dp)
                            .testTag("fx-search-clear-recent"),
                    )
                }
            }
            if (recentQueries.isEmpty()) {
                Text(
                    "Your searches appear here after you preview an effect.",
                    color = ApexPalette.TextSecondary,
                    fontSize = 11.sp,
                    modifier = Modifier.padding(vertical = 6.dp),
                )
            } else {
                FxSearchQueryChips(
                    queries = recentQueries,
                    tagPrefix = "fx-search-recent",
                    onQuerySelected = { term ->
                        onQueryChange(term)
                        onRecordSearch(term)
                    },
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                "Trending searches",
                color = ApexPalette.TextPrimary,
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.sp,
            )
            FxSearchQueryChips(
                queries = FxSearchCatalog.suggestedQueries,
                tagPrefix = "fx-search-suggestion",
                onQuerySelected = { term ->
                    onQueryChange(term)
                    onRecordSearch(term)
                },
            )
            Text(
                "Curated terms match real catalog effects. The small verified profile pack downloads only when you tap it.",
                color = ApexPalette.TextTertiary,
                fontSize = 10.sp,
                lineHeight = 14.sp,
                modifier = Modifier.padding(top = 8.dp, bottom = 2.dp),
            )
        } else {
            Text(
                "${results.size} ${if (results.size == 1) "effect" else "effects"}",
                color = ApexPalette.TextSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(bottom = 8.dp),
            )
            if (results.isEmpty()) {
                Text(
                    "No effects match “${query.trim()}”. Try another search or explore the downloadable pack below.",
                    color = ApexPalette.TextSecondary,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(vertical = 12.dp).testTag("fx-search-empty"),
                )
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 280.dp)
                        .testTag("fx-search-results-grid"),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(vertical = 2.dp),
                ) {
                    gridItems(results, key = { it.id }) { result ->
                        FxSearchEffectCard(
                            result = result,
                            selected = result.id == activeFxId,
                            onClick = { onFxSelected(result) },
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(8.dp))
        FxDownloadPackCard(
            state = effectsPackState,
            downloadedCount = downloadedCount,
            onDownload = onDownloadEffectsPack,
        )
    }
}

@Composable
private fun FxSearchQueryChips(
    queries: List<String>,
    tagPrefix: String,
    onQuerySelected: (String) -> Unit,
) {
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(vertical = 4.dp),
        modifier = Modifier.fillMaxWidth().testTag("$tagPrefix-list"),
    ) {
        items(queries, key = { it.lowercase() }) { term ->
            val slug = term.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-')
            Box(
                modifier = Modifier
                    .heightIn(min = 44.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(ApexPalette.BgElevated)
                    .border(1.dp, ApexPalette.BorderGlass, RoundedCornerShape(10.dp))
                    .clickable(role = Role.Button) { onQuerySelected(term) }
                    .testTag("$tagPrefix-$slug")
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(term, color = ApexPalette.TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun FxSearchEffectCard(
    result: FxSearchResult,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val preset = FxPreset.byId(result.id)
    val colors = preset?.let(::colorsFor) ?: colorsForFamily(result.family.orEmpty())
    val icon = preset?.let(::iconFor) ?: Icons.Default.Layers
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (selected) ApexPalette.NeonCyan.copy(alpha = 0.10f) else ApexPalette.BgElevated)
            .border(
                1.dp,
                if (selected) ApexPalette.NeonCyan else ApexPalette.BorderGlass,
                RoundedCornerShape(14.dp),
            )
            .clickable(role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) {
                this.selected = selected
                contentDescription = "${result.label}, ${if (result.downloaded) "downloaded and verified" else "built-in shader"}; tap to preview"
            }
            .testTag("fx-search-result-${result.id}")
            .padding(8.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(72.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Brush.linearGradient(colors)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = Color.White.copy(alpha = 0.95f), modifier = Modifier.size(28.dp))
            if (selected) {
                Text(
                    "PREVIEWING",
                    color = ApexPalette.BgDeep,
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(5.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(ApexPalette.NeonCyan)
                        .padding(horizontal = 6.dp, vertical = 3.dp),
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            result.label,
            color = if (selected) ApexPalette.NeonCyan else ApexPalette.TextPrimary,
            fontWeight = FontWeight.SemiBold,
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            if (result.downloaded) "Verified download" else "Built-in shader",
            color = ApexPalette.TextTertiary,
            fontSize = 9.sp,
            maxLines = 1,
        )
    }
}

@Composable
private fun FxDownloadPackCard(
    state: PackManager.PackState?,
    downloadedCount: Int,
    onDownload: (() -> Unit)?,
) {
    val canDownload = state == PackManager.PackState.NotDownloaded ||
        state == PackManager.PackState.UpdateAvailable || state is PackManager.PackState.Failed ||
        (state == PackManager.PackState.Downloaded && downloadedCount == 0)
    val title: String
    val detail: String
    when (state) {
        PackManager.PackState.NotDownloaded -> {
            title = "Explore 30 more effects"
            detail = "On-demand verified profile pack · 5.2 KB"
        }
        PackManager.PackState.UpdateAvailable -> {
            title = "Update effect pack"
            detail = "Downloads only when tapped · 5.2 KB"
        }
        is PackManager.PackState.Downloading -> {
            val progress = if (state.fraction >= 0f) " · ${(state.fraction * 100).toInt()}%" else ""
            title = "Downloading effect pack$progress"
            detail = "Verified effect profiles"
        }
        PackManager.PackState.Downloaded -> if (downloadedCount == 0) {
            title = "Reinstall effect pack"
            detail = "No verified profiles are currently available"
        } else {
            title = "Effect pack ready"
            detail = "$downloadedCount verified profiles · shaders stay in the app"
        }
        is PackManager.PackState.Failed -> {
            title = "Retry effect pack download"
            detail = state.reason.take(80)
        }
        PackManager.PackState.ComingSoon -> {
            title = "Downloadable effects unavailable"
            detail = "Built-in effects are ready to use"
        }
        null -> {
            title = "Checking downloadable effects…"
            detail = "Built-in effects are ready to use"
        }
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 58.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(ApexPalette.BgElevated)
            .border(1.dp, ApexPalette.BorderGlass, RoundedCornerShape(12.dp))
            .clickable(enabled = canDownload && onDownload != null) { onDownload?.invoke() }
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .testTag("fx-search-download-pack"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                title,
                color = if (canDownload) ApexPalette.NeonCyan else ApexPalette.TextPrimary,
                fontWeight = FontWeight.SemiBold,
                fontSize = 12.sp,
            )
            Text(detail, color = ApexPalette.TextSecondary, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (canDownload) {
            Text("Download", color = ApexPalette.NeonCyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
    }
}

private fun uniqueDownloadedFxEffects(downloadedEffects: List<DownloadedFxEffect>): List<DownloadedFxEffect> {
    val seenIds = FxPreset.values().mapTo(mutableSetOf()) { it.id }
    val omittedIds = mutableListOf<String>()
    val visible = downloadedEffects.filter { effect ->
        if (seenIds.add(effect.id)) true else {
            omittedIds += effect.id
            false
        }
    }
    if (omittedIds.isNotEmpty()) {
        Log.w(
            FX_PANEL_LOG_TAG,
            "Omitted ${omittedIds.size} downloaded FX profile(s) with duplicate or built-in IDs: " +
                omittedIds.distinct().joinToString()
        )
    }
    return visible
}

@Composable
private fun FxChip(
    label: String,
    icon: ImageVector?,
    colors: List<Color>,
    selected: Boolean,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(76.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(
                if (selected) ApexPalette.NeonCyan.copy(alpha = 0.12f)
                else Color.Transparent
            )
            .border(
                1.5.dp,
                if (selected) ApexPalette.NeonCyan else Color.Transparent,
                RoundedCornerShape(12.dp)
            )
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Brush.linearGradient(colors))
                .border(1.dp, ApexPalette.BorderGlass.copy(alpha = 0.6f), RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center
        ) {
            if (icon != null) {
                Icon(
                    icon, null,
                    tint = Color.White.copy(alpha = 0.9f),
                    modifier = Modifier.size(22.dp)
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(14.dp)
                        .border(1.5.dp, Color.White.copy(alpha = 0.8f), CircleShape)
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            label,
            color = if (selected) ApexPalette.NeonCyan else ApexPalette.TextSecondary,
            fontSize = 9.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

private fun iconFor(preset: FxPreset): ImageVector = when (preset) {
    FxPreset.VIGNETTE, FxPreset.BLOOM, FxPreset.ZOOM_BLUR, FxPreset.LENS_FLARE,
    FxPreset.LIGHT_LEAK, FxPreset.ANAMORPHIC, FxPreset.BOKEH_OVERLAY, FxPreset.SUN_BEAM -> Icons.Default.CenterFocusWeak

    FxPreset.FILM_GRAIN, FxPreset.HALATION, FxPreset.SEPIA_GRAIN,
    FxPreset.DUST_SCRATCHES, FxPreset.FILM_DAMAGE -> Icons.Default.Grain

    FxPreset.VHS, FxPreset.SCANLINES, FxPreset.CRT_PHOSPHOR,
    FxPreset.INTERLACED,    FxPreset.HALFTONE, FxPreset.OIL_PAINT,
    FxPreset.EMBOSS_RELIEF, FxPreset.COMIC_DOTS -> Icons.Default.Texture

    FxPreset.GLITCH, FxPreset.STROBE, FxPreset.BAD_TV,
    FxPreset.RGB_JITTER, FxPreset.DATAMOSH, FxPreset.SPARKLE,
    FxPreset.EDGE_NEON, FxPreset.EDGE_GLOW, FxPreset.LIGHTNING_AURA,
    FxPreset.GLITCH_RGB_DISPLACE, FxPreset.HOLOGRAM_GLITCH -> Icons.Default.Bolt

    FxPreset.PIXELATE, FxPreset.PIXEL_SORT, FxPreset.DIGITAL_DROP,
    FxPreset.MATRIX_RAIN, FxPreset.GLITCH_BLOCK, FxPreset.NEON_WIREFRAME -> Icons.Default.GridOn

    FxPreset.CHROMATIC, FxPreset.PRISM, FxPreset.BLEACH_BYPASS,
    FxPreset.TECHNICOLOR_STRIP, FxPreset.CROSS_PROCESS, FxPreset.SOLARIZE,
    FxPreset.POSTERIZE, FxPreset.THERMAL_VISION, FxPreset.NIGHT_VISION,
    FxPreset.INVERT_FX, FxPreset.KALEIDOSCOPE, FxPreset.MIRROR_SPLIT,
    FxPreset.CRYSTAL_FACET, FxPreset.COLOR_ISOLATION -> Icons.Default.Layers

    FxPreset.SOFT_BLUR, FxPreset.GLOW_DIFFUSE, FxPreset.RADIAL_BLUR,
    FxPreset.TILT_SHIFT, FxPreset.SPIN_BLUR, FxPreset.WATER_RIPPLE,
    FxPreset.HEATWAVE_WARP, FxPreset.DOUBLE_EXPOSURE -> Icons.Default.BlurOn

    FxPreset.SHAKE, FxPreset.MOTION_STREAK, FxPreset.GHOSTING,
    FxPreset.CAMERA_WOBBLE, FxPreset.WHIP_PAN_FX,
    FxPreset.SKETCH_LINES, FxPreset.HEART_BEAT, FxPreset.VERTIGO_DOLLY,
    FxPreset.GHOST_TRAIL, FxPreset.SPEED_LINES, FxPreset.BLACK_HOLE_WARP,
    FxPreset.FIRE_EMBER, FxPreset.FILM_BURN, FxPreset.SUPER_8_WARM,
    FxPreset.SEPIA_FLICKER, FxPreset.SHIMMER_STAR, FxPreset.PULSE_BEAT -> Icons.Default.Timeline

    FxPreset.HUE_CYCLE, FxPreset.GRADIENT_SWEEP -> Icons.Default.Layers

    FxPreset.LIGHT_LEAK_SWEEP -> Icons.Default.CenterFocusWeak
    else -> Icons.Default.Layers
}

@Composable
private fun colorsForFamily(family: String): List<Color> = when (family) {
    "PRISM" -> listOf(Color(0xFF00E5FF), Color(0xFFFF4FA3))
    "SPLIT_TONE" -> listOf(Color(0xFFFF9E65), Color(0xFF4AD3C8))
    "RIPPLE" -> listOf(Color(0xFF1665A8), Color(0xFF61E3DB))
    "MOSAIC" -> listOf(Color(0xFFFFA35C), Color(0xFF6A43BD))
    "CRT" -> listOf(Color(0xFF164B36), Color(0xFF66CC7A))
    "HALATION" -> listOf(Color(0xFFFF774C), Color(0xFF843D77))
    "INK" -> listOf(Color(0xFF312D34), Color(0xFFED5E81))
    "MIRROR" -> listOf(Color(0xFF4A2B86), Color(0xFF1AA9D0))
    "GLITCH" -> listOf(Color(0xFF5D174E), Color(0xFF1FC8D8))
    "STREAK" -> listOf(Color(0xFF162B64), Color(0xFFF4893F))
    else -> listOf(ApexPalette.BgElevated, ApexPalette.BgDeep)
}

private fun colorsFor(preset: FxPreset): List<Color> = when (preset) {
    FxPreset.VIGNETTE -> listOf(Color(0xFF3A3A3A), Color(0xFF0B0B0B))
    FxPreset.BLOOM -> listOf(Color(0xFFFFD54F), Color(0xFFFF6F00))
    FxPreset.PRISM -> listOf(Color(0xFF00E5FF), Color(0xFFFF007F))
    FxPreset.HALATION -> listOf(Color(0xFFFF7043), Color(0xFFBF360C))
    FxPreset.LENS_FLARE -> listOf(Color(0xFFFFCA28), Color(0xFF00B0FF))
    FxPreset.LIGHT_LEAK -> listOf(Color(0xFFFF6E40), Color(0xFFFFD180))
    FxPreset.ANAMORPHIC -> listOf(Color(0xFF00B0FF), Color(0xFF1DE9B6))
    FxPreset.BOKEH_OVERLAY -> listOf(Color(0xFFBA68C8), Color(0xFFFF80AB))
    FxPreset.SPARKLE -> listOf(Color(0xFFFFF59D), Color(0xFFF48FB1))
    FxPreset.SUN_BEAM -> listOf(Color(0xFFFFD54F), Color(0xFFFFECB3))
    FxPreset.GLOW_DIFFUSE -> listOf(Color(0xFF80DEEA), Color(0xFFE0F7FA))

    FxPreset.GLITCH -> listOf(Color(0xFF3F0E8E), Color(0xFF00E5FF))
    FxPreset.CHROMATIC -> listOf(Color(0xFF8E0E0E), Color(0xFF0E3B8E))
    FxPreset.PIXELATE -> listOf(Color(0xFF2B8A3E), Color(0xFF0C2A12))
    FxPreset.BAD_TV -> listOf(Color(0xFF37474F), Color(0xFF78909C))
    FxPreset.PIXEL_SORT -> listOf(Color(0xFF4A148C), Color(0xFF880E4F))
    FxPreset.DATAMOSH -> listOf(Color(0xFF00E676), Color(0xFFE040FB))
    FxPreset.RGB_JITTER -> listOf(Color(0xFFFF1744), Color(0xFF00E5FF))
    FxPreset.CRT_PHOSPHOR -> listOf(Color(0xFF2E7D32), Color(0xFF1565C0))
    FxPreset.INTERLACED -> listOf(Color(0xFF455A64), Color(0xFF263238))
    FxPreset.DIGITAL_DROP -> listOf(Color(0xFFC51162), Color(0xFFFFAB00))

    FxPreset.FILM_GRAIN -> listOf(Color(0xFF6E6E6E), Color(0xFF222222))
    FxPreset.VHS -> listOf(Color(0xFF0D3B66), Color(0xFF04101F))
    FxPreset.SCANLINES -> listOf(Color(0xFF1A1A2E), Color(0xFF0E0E1A))
    FxPreset.STROBE -> listOf(Color(0xFFFFFFFF), Color(0xFF424242))
    FxPreset.SEPIA_GRAIN -> listOf(Color(0xFF8D6E63), Color(0xFF3E2723))
    FxPreset.DUST_SCRATCHES -> listOf(Color(0xFF5D4037), Color(0xFF212121))
    FxPreset.FILM_DAMAGE -> listOf(Color(0xFFE65100), Color(0xFFFFB74D))
    FxPreset.BLEACH_BYPASS -> listOf(Color(0xFF9E9E9E), Color(0xFF424242))
    FxPreset.TECHNICOLOR_STRIP -> listOf(Color(0xFFD50000), Color(0xFF00C853))
    FxPreset.CROSS_PROCESS -> listOf(Color(0xFFFFAB00), Color(0xFF00B0FF))
    FxPreset.SOLARIZE -> listOf(Color(0xFF7C4DFF), Color(0xFFFF5252))

    FxPreset.SOFT_BLUR -> listOf(Color(0xFF8E6E3F), Color(0xFF2E1F0C))
    FxPreset.ZOOM_BLUR -> listOf(Color(0xFF7C4DFF), Color(0xFF304FFE))
    FxPreset.SHAKE -> listOf(Color(0xFFE53935), Color(0xFF8E0000))
    FxPreset.RADIAL_BLUR -> listOf(Color(0xFF2979FF), Color(0xFF651FFF))
    FxPreset.TILT_SHIFT -> listOf(Color(0xFF00B8D4), Color(0xFF004D40))
    FxPreset.MOTION_STREAK -> listOf(Color(0xFFFF9100), Color(0xFFFF3D00))
    FxPreset.GHOSTING -> listOf(Color(0xFF78909C), Color(0xFF37474F))
    FxPreset.SPIN_BLUR -> listOf(Color(0xFF651FFF), Color(0xFFD500F9))
    FxPreset.CAMERA_WOBBLE -> listOf(Color(0xFF00897B), Color(0xFF004D40))
    FxPreset.WHIP_PAN_FX -> listOf(Color(0xFFFF6D00), Color(0xFFFFD600))

    FxPreset.HALFTONE -> listOf(Color(0xFF212121), Color(0xFFEEEEEE))
    FxPreset.SKETCH_LINES -> listOf(Color(0xFFB0BEC5), Color(0xFF37474F))
    FxPreset.POSTERIZE -> listOf(Color(0xFFFF007F), Color(0xFF00E5FF))
    FxPreset.EDGE_NEON -> listOf(Color(0xFF00E5FF), Color(0xFFFF0055))
    FxPreset.THERMAL_VISION -> listOf(Color(0xFF304FFE), Color(0xFFFF1744))
    FxPreset.NIGHT_VISION -> listOf(Color(0xFF00E676), Color(0xFF1B5E20))
    FxPreset.OIL_PAINT -> listOf(Color(0xFFE65100), Color(0xFF0091EA))
    FxPreset.EMBOSS_RELIEF -> listOf(Color(0xFF90A4AE), Color(0xFF455A64))
    FxPreset.INVERT_FX -> listOf(Color(0xFF000000), Color(0xFFFFFFFF))
    FxPreset.KALEIDOSCOPE -> listOf(Color(0xFFAA00FF), Color(0xFF00B0FF))

    // 24 New CapCut Presets
    FxPreset.HEART_BEAT -> listOf(Color(0xFFFF1744), Color(0xFF880E4F))
    FxPreset.EDGE_GLOW -> listOf(Color(0xFF00E5FF), Color(0xFF00B0FF))
    FxPreset.SHIMMER_STAR -> listOf(Color(0xFFFFD54F), Color(0xFFFFF9C4))
    FxPreset.VERTIGO_DOLLY -> listOf(Color(0xFF7C4DFF), Color(0xFF311B92))
    FxPreset.LIGHTNING_AURA -> listOf(Color(0xFF00E5FF), Color(0xFF7C4DFF))
    FxPreset.FIRE_EMBER -> listOf(Color(0xFFFF6D00), Color(0xFFFFD600))
    FxPreset.CRYSTAL_FACET -> listOf(Color(0xFF00E5FF), Color(0xFFE040FB))
    FxPreset.DOUBLE_EXPOSURE -> listOf(Color(0xFF90CAF9), Color(0xFFCE93D8))
    FxPreset.MATRIX_RAIN -> listOf(Color(0xFF00E676), Color(0xFF1B5E20))
    FxPreset.GLITCH_RGB_DISPLACE -> listOf(Color(0xFFFF1744), Color(0xFF00E5FF))
    FxPreset.GLITCH_BLOCK -> listOf(Color(0xFFFFAB00), Color(0xFF3E2723))
    FxPreset.HOLOGRAM_GLITCH -> listOf(Color(0xFF00E5FF), Color(0xFF004D40))
    FxPreset.FILM_BURN -> listOf(Color(0xFFFF3D00), Color(0xFFFFAB00))
    FxPreset.SUPER_8_WARM -> listOf(Color(0xFFFF8F00), Color(0xFF4E342E))
    FxPreset.SEPIA_FLICKER -> listOf(Color(0xFF8D6E63), Color(0xFF212121))
    FxPreset.WATER_RIPPLE -> listOf(Color(0xFF29B6F6), Color(0xFF01579B))
    FxPreset.GHOST_TRAIL -> listOf(Color(0xFFB388FF), Color(0xFF311B92))
    FxPreset.HEATWAVE_WARP -> listOf(Color(0xFFFF7043), Color(0xFFD84315))
    FxPreset.SPEED_LINES -> listOf(Color(0xFFECEFF1), Color(0xFF263238))
    FxPreset.BLACK_HOLE_WARP -> listOf(Color(0xFF6A1B9A), Color(0xFF000000))
    FxPreset.MIRROR_SPLIT -> listOf(Color(0xFFAB47BC), Color(0xFF26C6DA))
    FxPreset.NEON_WIREFRAME -> listOf(Color(0xFFE040FB), Color(0xFF1A237E))
    FxPreset.COMIC_DOTS -> listOf(Color(0xFFFFEB3B), Color(0xFFD50000))
    FxPreset.COLOR_ISOLATION -> listOf(Color(0xFFFF1744), Color(0xFF616161))

    // Animated colour filters
    FxPreset.HUE_CYCLE -> listOf(Color(0xFFFF0000), Color(0xFF00E5FF))
    FxPreset.PULSE_BEAT -> listOf(Color(0xFFFF5252), Color(0xFF880E4F))
    FxPreset.GRADIENT_SWEEP -> listOf(Color(0xFF00E5FF), Color(0xFFFF00FF))
    FxPreset.LIGHT_LEAK_SWEEP -> listOf(Color(0xFFFFB74D), Color(0xFFE65100))
    else -> listOf(Color.hsv((preset.ordinal * 31 % 360).toFloat(), 0.65f, 0.9f),
        Color.hsv((preset.ordinal * 31 + 60).rem(360).toFloat(), 0.8f, 0.45f))
}
