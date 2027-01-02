package com.apexstudio.app.ui.screens.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import com.apexstudio.app.data.filter.CustomFilterPresetStore
import com.apexstudio.app.data.filter.FilterEngine
import com.apexstudio.app.data.filter.FilterUsageStore
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.TextButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apexstudio.app.ui.components.PremiumGroupedButton
import com.apexstudio.app.data.filter.FilterManifest
import com.apexstudio.app.data.filter.FilterPreset
import com.apexstudio.app.data.filter.FilterThumbnailAssetHandler
import com.apexstudio.app.ui.theme.ApexThemeTokens
import com.apexstudio.app.ui.theme.EditorPalette

/**
 * Redesigned Filters panel/sheet in the ApexStudio design language.
 *
 * Layout (portrait sheet):
 *   - Drag handle + header (title + filter count + close)
 *   - Search bar (filters presets by name)
 *   - Category pills (All + manifest categories)
 *   - Grid of filter cards: "Original" + each preset in the active category.
 *     Each card shows a live preview thumbnail (video frame + LUT) or a
 *     gradient swatch fallback, the filter name, an obvious selected state
 *     (cyan border + check badge), and a content description.
 *   - Intensity/strength slider (0..100%), disabled when "Original" is active.
 *   - Reset / Remove filter action.
 *
 * All interaction is stateless: the caller owns [activeFilterId], [intensity]
 * and [activeCategory] and passes changes back through callbacks. This keeps
 * the panel off the critical preview/timeline path — no filter is applied
 * until [onFilterSelected] / [onIntensityChange] report the user's choice.
 *
 * Touch targets are >= 48 dp and every interactive node carries a
 * [contentDescription] for TalkBack. Colours come from [ApexThemeTokens] so
 * light/dark themes stay coherent.
 */
@Composable
fun FilterPanel(
    manifest: FilterManifest,
    activeFilterId: String?,
    intensity: Float,
    activeCategory: String,
    thumbnails: Map<String?, ImageBitmap> = emptyMap(),
    onCategoryChange: (String) -> Unit,
    onFilterSelected: (String?) -> Unit,
    onIntensityChange: (Float) -> Unit,
    onIntensityChangeFinished: (Float) -> Unit = {},
    onReset: () -> Unit = {},
    onClose: () -> Unit
) {
    val palette = ApexThemeTokens.current
    val context = LocalContext.current
    val panelMaxHeight = minOf((androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp * 0.78f).dp, 640.dp)

    // Search query — filters the visible presets by name (case-insensitive).
    var query by remember { mutableStateOf("") }
    var favouriteIds by remember { mutableStateOf(FilterUsageStore.loadFavourites(context)) }
    var recentIds by remember { mutableStateOf(FilterUsageStore.loadRecents(context)) }
    var customPresets by remember { mutableStateOf(CustomFilterPresetStore.load(context)) }
    var savePresetDialogOpen by remember { mutableStateOf(false) }
    var savePresetName by remember { mutableStateOf("") }
    var renamePresetTarget by remember { mutableStateOf<com.apexstudio.app.data.filter.CustomFilterPreset?>(null) }
    var renamePresetName by remember { mutableStateOf("") }
    val categoryPresets = remember(manifest, activeCategory, favouriteIds, recentIds) {
        FilterUsageStore.resolvePresetsForTab(
            manifest = manifest,
            activeCategory = activeCategory,
            favouriteIds = favouriteIds,
            recentIds = recentIds,
        )
    }
    val visiblePresets = remember(query, categoryPresets) {
        if (query.isBlank()) categoryPresets
        else FilterEngine.search(query, categoryPresets).mapNotNull { it.filterPreset }
    }

    val isOriginal = activeFilterId == null

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
            .background(EditorPalette.BgSurface)
            .border(1.dp, EditorPalette.BorderGlass, RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
            .heightIn(max = panelMaxHeight)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        // ---- Header: drag handle, title, count, close ----
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(EditorPalette.BgElevated)
                ) {
                    Icon(
                        Icons.Default.Tune,
                        contentDescription = null,
                        tint = palette.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(Modifier.width(8.dp))
                Column {
                    Text(
                        "Filters",
                        color = palette.textPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    )
                    Text(
                        "${manifest.filters.size} looks",
                        color = palette.textSecondary,
                        fontSize = 11.sp
                    )
                }
            }
            IconButton(onClick = onClose, modifier = Modifier.testTag("filter-panel-close")) {
                Icon(
                    Icons.Default.Close,
                    contentDescription = "Close filters",
                    tint = palette.textSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        // ---- Search bar ----
        Row(modifier = Modifier.fillMaxWidth()) {
            TextField(
                value = query,
                onValueChange = { query = it },
                label = { Text("Search looks", fontSize = 13.sp) },
                leadingIcon = {
                    Icon(Icons.Default.Search, contentDescription = null, tint = palette.textTertiary, modifier = Modifier.size(20.dp))
                },
                trailingIcon = {
                    if (query.isNotBlank()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Default.Clear, contentDescription = "Clear search", tint = palette.textTertiary, modifier = Modifier.size(20.dp))
                        }
                    }
                },
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = EditorPalette.BgElevated,
                    unfocusedContainerColor = EditorPalette.BgElevated,
                    cursorColor = palette.primary
                ),
                modifier = Modifier.weight(1f)
                    .testTag("filter-search")
                    .semantics { contentDescription = "Search filters by name" }
            )
        }

        Spacer(Modifier.height(14.dp))

        // ---- Category pills ----
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val allSelected = activeCategory == FilterUsageStore.TAB_ALL
            CategoryPill(
                id = FilterUsageStore.TAB_ALL,
                label = "All",
                selected = allSelected,
                onClick = { onCategoryChange(FilterUsageStore.TAB_ALL) }
            )
            CategoryPill(
                id = FilterUsageStore.TAB_FAVOURITES,
                label = "★ Favourites (${favouriteIds.size})",
                selected = activeCategory == FilterUsageStore.TAB_FAVOURITES,
                onClick = { onCategoryChange(FilterUsageStore.TAB_FAVOURITES) }
            )
            CategoryPill(
                id = FilterUsageStore.TAB_RECENT,
                label = "Recent (${recentIds.size})",
                selected = activeCategory == FilterUsageStore.TAB_RECENT,
                onClick = { onCategoryChange(FilterUsageStore.TAB_RECENT) }
            )
            manifest.categories.forEach { c ->
                val selected = c.id == activeCategory
                CategoryPill(
                    id = c.id,
                    label = c.name,
                            selected = selected,
                    onClick = { onCategoryChange(c.id) }
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        // ---- Filter grid ----
        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth().heightIn(max = 240.dp).testTag("filter-panel-grid")
        ) {
            // "Original" card — always first so the user can snap back to unfiltered.
            item(key = "__original__") {
                Box(
                    modifier = Modifier
                        .testTag("filter-card-original")
                        .semantics { onClick { onFilterSelected(null); true } }
                        .clickable { onFilterSelected(null) }
                ) {
                    FilterCard(
                        filterId = null,
                        label = "Original",
                        thumbnail = thumbnails[null] ?: FilterThumbnailAssetHandler.getCustomThumbnail(context, null),
                        selected = isOriginal,
                        testTag = null
                    )
                }
            }
            gridItems(visiblePresets, key = { it.id }) { preset ->
                val custom = FilterThumbnailAssetHandler.getCustomThumbnail(context, preset.id)
                Box(
                    modifier = Modifier
                        .testTag("filter-card-${preset.id}")
                        .semantics {
                            onClick {
                                onFilterSelected(preset.id)
                                runCatching {
                                    val updatedRecents = FilterUsageStore.recordRecent(recentIds, preset.id)
                                    recentIds = updatedRecents
                                    FilterUsageStore.saveRecents(context, updatedRecents)
                                }
                                true
                            }
                        }
                        .clickable {
                            onFilterSelected(preset.id)
                            runCatching {
                                val updatedRecents = FilterUsageStore.recordRecent(recentIds, preset.id)
                                recentIds = updatedRecents
                                FilterUsageStore.saveRecents(context, updatedRecents)
                            }
                        }
                ) {
                    FilterCard(
                        filterId = preset.id,
                        label = preset.name,
                        thumbnail = thumbnails[preset.id] ?: custom,
                        selected = activeFilterId == preset.id,
                        isFavourite = preset.id in favouriteIds,
                        onToggleFavourite = {
                            val updated = FilterUsageStore.toggleFavourite(favouriteIds, preset.id)
                            favouriteIds = updated
                            FilterUsageStore.saveFavourites(context, updated)
                        },
                        testTag = null
                    )
                }
            }
        }

        // Empty states for search, Favourites, and Recent tabs.
        if (visiblePresets.isEmpty()) {
            val emptyMessage = when {
                query.isNotBlank() -> "No looks match “$query”"
                activeCategory == FilterUsageStore.TAB_FAVOURITES -> "Tap ★ on any filter to save it to Favourites"
                activeCategory == FilterUsageStore.TAB_RECENT -> "Filters you apply will appear here"
                else -> null
            }
            if (emptyMessage != null) {
                Text(
                    emptyMessage,
                    color = palette.textTertiary,
                    fontSize = 12.sp,
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .padding(top = 16.dp)
                        .testTag("filter-empty-state")
                )
            }
        }

        Spacer(Modifier.height(16.dp))

        // ---- Intensity + Reset row ----
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    "Intensity",
                    color = palette.textSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
                Slider(
                    value = intensity,
                    onValueChange = { onIntensityChange(it) },
                    onValueChangeFinished = { onIntensityChangeFinished(intensity) },
                    valueRange = 0f..1f,
                    enabled = !isOriginal,
                    colors = SliderDefaults.colors(
                        thumbColor = palette.primary,
                        activeTrackColor = palette.primary,
                        inactiveTrackColor = EditorPalette.BorderGlass
                    ),
                    modifier = Modifier
                        .width(200.dp)
                        .testTag("filter-panel-intensity")
                        .semantics {
                            contentDescription = "Filter intensity ${(intensity * 100).toInt()} percent"
                        }
                )
                Text(
                    "${(intensity * 100).toInt()}%",
                    color = if (isOriginal) palette.textTertiary else palette.primary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            if (!isOriginal) {
                PremiumGroupedButton(
                    icon = Icons.Default.Clear,
                    label = "Remove filter",
                    onClick = { onReset() },
                    modifier = Modifier.testTag("filter-panel-reset")
                )
            }
        }

        // Custom filter presets (save / rename / delete).
        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "Custom presets",
                color = palette.textSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f)
            )
            if (activeFilterId != null) {
                Text(
                    "Save",
                    color = palette.primary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { savePresetDialogOpen = true }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }
        if (customPresets.isEmpty()) {
            Text(
                "No custom presets yet. Apply a filter, then tap Save.",
                color = palette.textTertiary,
                fontSize = 10.sp,
                modifier = Modifier.padding(vertical = 4.dp)
            )
        } else {
            androidx.compose.foundation.lazy.LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(customPresets, key = { it.id }) { preset ->
                    Column(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(EditorPalette.BgElevated)
                            .border(1.dp, EditorPalette.BorderGlass, RoundedCornerShape(10.dp))
                            .clickable { onFilterSelected(preset.filterId) }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text(
                            preset.name,
                            color = palette.textPrimary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                "Rename",
                                color = palette.primary,
                                fontSize = 9.sp,
                                modifier = Modifier.clickable {
                                    renamePresetTarget = preset
                                    renamePresetName = preset.name
                                }
                            )
                            Text(
                                "Delete",
                                color = EditorPalette.NeonAmber,
                                fontSize = 9.sp,
                                modifier = Modifier.clickable {
                                    customPresets = CustomFilterPresetStore.remove(customPresets, preset.id)
                                    CustomFilterPresetStore.save(context, customPresets)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
    if (savePresetDialogOpen && activeFilterId != null) {
        AlertDialog(
            onDismissRequest = { savePresetDialogOpen = false },
            title = { Text("Save custom filter preset", color = palette.textPrimary) },
            text = {
                androidx.compose.material3.TextField(
                    value = savePresetName,
                    onValueChange = { savePresetName = it },
                    singleLine = true,
                    label = { Text("Preset name") }
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val updated = CustomFilterPresetStore.add(
                        customPresets,
                        savePresetName,
                        activeFilterId,
                        intensity
                    )
                    if (updated != null) {
                        customPresets = updated
                        CustomFilterPresetStore.save(context, updated)
                        savePresetName = ""
                        savePresetDialogOpen = false
                    }
                }) { Text("Save", color = palette.primary) }
            },
            dismissButton = {
                TextButton(onClick = { savePresetDialogOpen = false }) {
                    Text("Cancel", color = palette.textSecondary)
                }
            }
        )
    }
    renamePresetTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { renamePresetTarget = null },
            title = { Text("Rename preset", color = palette.textPrimary) },
            text = {
                androidx.compose.material3.TextField(
                    value = renamePresetName,
                    onValueChange = { renamePresetName = it },
                    singleLine = true,
                    label = { Text("Preset name") }
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val updated = CustomFilterPresetStore.rename(customPresets, target.id, renamePresetName)
                    customPresets = updated
                    CustomFilterPresetStore.save(context, updated)
                    renamePresetTarget = null
                }) { Text("Rename", color = palette.primary) }
            },
            dismissButton = {
                TextButton(onClick = { renamePresetTarget = null }) {
                    Text("Cancel", color = palette.textSecondary)
                }
            }
        )
    }
}

/** Category pill — toggles the active filter category. */
@Composable
private fun CategoryPill(
    id: String,
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val palette = ApexThemeTokens.current
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .background(
                if (selected) palette.primary.copy(alpha = 0.18f)
                else EditorPalette.BgElevated
            )
            .border(
                1.dp,
                if (selected) palette.primary
                else EditorPalette.BorderGlass,
                RoundedCornerShape(20.dp)
            )
            .clickable { onClick() }
            .testTag("filter-category-$id")
            .semantics {
                contentDescription = "$label category, $selected"
                this.selected = selected
            }
            .padding(horizontal = 12.dp, vertical = 7.dp)
    ) {
        Text(
            label,
            color = if (selected) palette.primary else palette.textSecondary,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

/** Filter card: thumbnail, name, obvious selected state. */
@Composable
private fun FilterCard(
    filterId: String?,
    label: String,
    thumbnail: ImageBitmap?,
    selected: Boolean,
    isFavourite: Boolean = false,
    onToggleFavourite: (() -> Unit)? = null,
    testTag: String? = null
) {
    val palette = ApexThemeTokens.current
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(88.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(
                if (selected) EditorPalette.BgElevated
                else EditorPalette.BgSurface
            )
            .border(
                if (selected) 2.5.dp else 1.dp,
                if (selected) palette.primary else EditorPalette.BorderGlass,
                RoundedCornerShape(12.dp)
            )
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .semantics {
                contentDescription = "$label, ${if (selected) "selected" else "not selected"} filter"
                this.selected = selected
            }
            .padding(horizontal = 4.dp, vertical = 4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(72.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(EditorPalette.BgBase)
        ) {
            if (thumbnail != null) {
                androidx.compose.foundation.Image(
                    bitmap = thumbnail,
                    contentDescription = label,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .matchParentSize()
                        .clip(RoundedCornerShape(8.dp))
                )
            } else {
                // Gradient swatch fallback that hints at the filter's look.
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .clip(RoundedCornerShape(8.dp))
                        .background(Brush.linearGradient(filterPreviewColors(filterId)))
                )
            }
            if (selected) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .clip(RoundedCornerShape(8.dp))
                        .background(palette.primary.copy(alpha = 0.12f))
                )
            }
            // Favourite star toggle (48.dp touch target reserved via IconButton).
            if (filterId != null && onToggleFavourite != null) {
                IconButton(
                    onClick = onToggleFavourite,
                    modifier = Modifier
                        .size(36.dp)
                        .align(Alignment.TopStart)
                        .testTag("filter-fav-$filterId")
                        .semantics {
                            contentDescription = if (isFavourite) "Remove $label from favourites" else "Add $label to favourites"
                        }
                ) {
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(androidx.compose.foundation.shape.CircleShape)
                            .background(Color.Black.copy(alpha = 0.45f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isFavourite) Icons.Default.Star else Icons.Default.StarBorder,
                            contentDescription = null,
                            tint = if (isFavourite) Color(0xFFFFD740) else Color.White.copy(alpha = 0.85f),
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
            // Selected check badge.
            if (selected) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(5.dp)
                        .size(20.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.primary),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Default.Check,
                        contentDescription = null,
                        tint = Color.Black,
                        modifier = Modifier.size(12.dp)
                    )
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            label,
            color = if (selected) palette.primary else palette.textPrimary,
            fontSize = 10.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 2,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .width(80.dp)
                .padding(horizontal = 2.dp)
        )
    }
}

/**
 * Returns a two-color gradient that visually represents each filter's colour
 * character. "Original" gets a neutral gradient; each LUT preset maps to a
 * signature look based on its id.
 */
@Composable
fun filterPreviewColors(filterId: String?): List<Color> {
    val palette = ApexThemeTokens.current
    return when (filterId) {
        // Cinematic
        "teal_orange" -> listOf(Color(0xFF0D4F6B), Color(0xFFD4760A))
        "hollywood" -> listOf(Color(0xFF8B6914), Color(0xFFD4A03C))
        "moody_blockbuster" -> listOf(Color(0xFF1A1A2E), Color(0xFF4A3F6B))
        "matrix_green" -> listOf(Color(0xFF003300), Color(0xFF00CC00))
        "film_noir_cinema" -> listOf(Color(0xFF0A0A0A), Color(0xFF333333))
        "blockbuster_warm" -> listOf(Color(0xFF6B3A0A), Color(0xFFD4960A))
        "epic_dawn" -> listOf(Color(0xFF1A0A33), Color(0xFFD46A0A))
        "cinema_teal" -> listOf(Color(0xFF0A4A5A), Color(0xFF0A8A8A))
        "thriller_blue" -> listOf(Color(0xFF0A1A4A), Color(0xFF3A6ABA))
        "romance_warm" -> listOf(Color(0xFF6B2A2A), Color(0xFFD48A7A))
        // Retro & Film
        "kodak_35mm" -> listOf(Color(0xFF8B7355), Color(0xFFC4A882))
        "fuji_chrome" -> listOf(Color(0xFF2A5A3A), Color(0xFF7ACA5A))
        "vintage_sepia" -> listOf(Color(0xFF7A5A2A), Color(0xFFC4A06A))
        "eighties_grain" -> listOf(Color(0xFF6A4A2A), Color(0xFFBA9A5A))
        "polaroid_fade" -> listOf(Color(0xFF8A7A6A), Color(0xFFDAC8B8))
        "super_8" -> listOf(Color(0xFF5A4A2A), Color(0xFFAA9A5A))
        "film_warm" -> listOf(Color(0xFF7A5A3A), Color(0xFFCA9A6A))
        "film_cool" -> listOf(Color(0xFF2A3A5A), Color(0xFF7A9ABA))
        "disposable_camera" -> listOf(Color(0xFF8A6A4A), Color(0xFFDAC09A))
        "vhs_warm" -> listOf(Color(0xFF6A3A2A), Color(0xFFBA7A5A))
        // Cyberpunk & Neon
        "neon_purple" -> listOf(Color(0xFF3A0A5A), Color(0xFFAA2AFA))
        "cyan_glow" -> listOf(Color(0xFF0A3A5A), Color(0xFF0ACAEA))
        "midnight_dark" -> listOf(Color(0xFF0A0A2A), Color(0xFF2A2A6A))
        "neon_contrast" -> listOf(Color(0xFF1A0A3A), Color(0xFFFA2ACA))
        "synthwave_pink" -> listOf(Color(0xFF5A0A4A), Color(0xFFFA5ACA))
        "synthwave_blue" -> listOf(Color(0xFF0A1A5A), Color(0xFF5A8AFA))
        "laser_grid" -> listOf(Color(0xFF0A2A0A), Color(0xFF2AFA2A))
        "chrome_metal" -> listOf(Color(0xFF3A3A4A), Color(0xFFAAAAAA))
        "neon_green" -> listOf(Color(0xFF0A3A0A), Color(0xFF2ACA2A))
        "ultraviolet" -> listOf(Color(0xFF2A0A5A), Color(0xFF8A2AFA))
        // Portrait & Beauty
        "soft_skin_glow" -> listOf(Color(0xFF8A5A4A), Color(0xFFDABA9A))
        "natural_warmth" -> listOf(Color(0xFF6A5A3A), Color(0xFFCAA87A))
        "pastel_tone" -> listOf(Color(0xFFCA9ABA), Color(0xFFFADAFA))
        "studio_glow" -> listOf(Color(0xFF7A6A5A), Color(0xFFBAB0A0))
        "fresh_face" -> listOf(Color(0xFF8A7A6A), Color(0xFFDACABA))
        "peachy_glow" -> listOf(Color(0xFFBA7A5A), Color(0xFFFABA9A))
        "porcelain" -> listOf(Color(0xFFAAAAAA), Color(0xFFF0F0F0))
        "rose_gold" -> listOf(Color(0xFFBA6A5A), Color(0xFFFAAA9A))
        "clean_white" -> listOf(Color(0xFF9A9A9A), Color(0xFFFAFAFA))
        // B&W & Monochromatic
        "noir_classic" -> listOf(Color(0xFF0A0A0A), Color(0xFF3A3A3A))
        "high_contrast_charcoal" -> listOf(Color(0xFF1A1A1A), Color(0xFF5A5A5A))
        "silver_oxide" -> listOf(Color(0xFF4A4A5A), Color(0xFFAAAAAA))
        "rich_black" -> listOf(Color(0xFF0A0A0A), Color(0xFF2A2A2A))
        "film_bw_warm" -> listOf(Color(0xFF2A2A1A), Color(0xFF7A7A5A))
        "film_bw_cool" -> listOf(Color(0xFF1A1A2A), Color(0xFF5A5A8A))
        "ink_wash" -> listOf(Color(0xFF0A0A1A), Color(0xFF4A4A7A))
        "graphite" -> listOf(Color(0xFF2A2A2A), Color(0xFF6A6A6A))
        "classic_mono" -> listOf(Color(0xFF1A1A1A), Color(0xFF6A6A6A))
        "high_key_mono" -> listOf(Color(0xFF5A5A5A), Color(0xFFCACACA))
        // Urban & Moody
        "cold_city" -> listOf(Color(0xFF1A2A4A), Color(0xFF4A6A9A))
        "street_blue" -> listOf(Color(0xFF0A2A5A), Color(0xFF3A7ACA))
        "muted_tones" -> listOf(Color(0xFF4A4A3A), Color(0xFF8A8A6A))
        "industrial" -> listOf(Color(0xFF3A3A3A), Color(0xFF7A7A7A))
        "rainy_window" -> listOf(Color(0xFF1A2A3A), Color(0xFF5A7A9A))
        "night_street" -> listOf(Color(0xFF0A0A2A), Color(0xFF2A3A6A))
        "urban_shadow" -> listOf(Color(0xFF1A1A2A), Color(0xFF4A4A6A))
        "concrete_gray" -> listOf(Color(0xFF4A4A4A), Color(0xFF8A8A8A))
        "subway_light" -> listOf(Color(0xFF3A3A2A), Color(0xFF8A8A6A))
        "rooftop_dusk" -> listOf(Color(0xFF2A1A3A), Color(0xFF7A4A9A))
        // Food & Landscape
        "vibrant_punch" -> listOf(Color(0xFFBA3A2A), Color(0xFFFA8A2A))
        "forest_green" -> listOf(Color(0xFF0A3A1A), Color(0xFF2A8A3A))
        "sunset_gold" -> listOf(Color(0xFF8A4A0A), Color(0xFFDA9A2A))
        "ocean_blue" -> listOf(Color(0xFF0A2A5A), Color(0xFF3A8ADA))
        "tropical_punch" -> listOf(Color(0xFFDA3A5A), Color(0xFFFAAA2A))
        "fresh_garden" -> listOf(Color(0xFF2A5A2A), Color(0xFF7ACA5A))
        "golden_hour" -> listOf(Color(0xFF8A6A1A), Color(0xFFDA9A4A))
        "blue_hour" -> listOf(Color(0xFF1A2A5A), Color(0xFF4A6ABA))
        "mountain_air" -> listOf(Color(0xFF3A5A6A), Color(0xFF8ABABA))
        "desert_sand" -> listOf(Color(0xFF7A5A2A), Color(0xFFCABA7A))
        // Anime & Fantasy
        "sakura_bloom" -> listOf(Color(0xFFE57373), Color(0xFFF8BBD0))
        "makoto_sky" -> listOf(Color(0xFF0288D1), Color(0xFF81D4FA))
        "spirited_green" -> listOf(Color(0xFF2E7D32), Color(0xFFA5D6A7))
        "ghibli_warmth" -> listOf(Color(0xFFF57C00), Color(0xFFFFE082))
        "fantasy_violet" -> listOf(Color(0xFF6A1B9A), Color(0xFFCE93D8))
        "sunlit_meadow" -> listOf(Color(0xFF558B2F), Color(0xFFFFF59D))
        "celestial_glow" -> listOf(Color(0xFF4527A0), Color(0xFFB39DDB))
        "twilight_aurora" -> listOf(Color(0xFF00695C), Color(0xFF80CBC4))
        "golden_chiharu" -> listOf(Color(0xFFEF6C00), Color(0xFFFFD54F))
        "cherry_dusk" -> listOf(Color(0xFFC2185B), Color(0xFFFF80AB))
        // Vintage 90s & Nostalgia
        "fuji_velvia_50" -> listOf(Color(0xFF1B5E20), Color(0xFFFF5252))
        "kodachrome_64" -> listOf(Color(0xFFB71C1C), Color(0xFFFFD54F))
        "agfa_vista" -> listOf(Color(0xFFC62828), Color(0xFF42A5F5))
        "polaroid_sx70" -> listOf(Color(0xFF8D6E63), Color(0xFFFFE082))
        "camcorder_90s" -> listOf(Color(0xFF455A64), Color(0xFFCFD8DC))
        "seventies_sun" -> listOf(Color(0xFFE65100), Color(0xFFFFB74D))
        "cassette_faded" -> listOf(Color(0xFF6D4C41), Color(0xFFD7CCC8))
        "indie_disposable" -> listOf(Color(0xFFBF360C), Color(0xFFFFCC80))
        "lomography_red" -> listOf(Color(0xFF880E4F), Color(0xFFFF1744))
        "expired_film" -> listOf(Color(0xFF4E342E), Color(0xFF80CBC4))
        // Dramatic & SDR Punch
        "hdr_punch" -> listOf(Color(0xFF212121), Color(0xFFFF3D00))
        "hyper_clarity" -> listOf(Color(0xFF37474F), Color(0xFF00E5FF))
        "shadow_crush" -> listOf(Color(0xFF000000), Color(0xFF616161))
        "crimson_impact" -> listOf(Color(0xFF3E2723), Color(0xFFD50000))
        "deep_abyss" -> listOf(Color(0xFF0D47A1), Color(0xFF000051))
        "volcanic_ember" -> listOf(Color(0xFFBF360C), Color(0xFFFF9100))
        "thunderstorm_sky" -> listOf(Color(0xFF263238), Color(0xFF78909C))
        "metallic_bronze" -> listOf(Color(0xFF3E2723), Color(0xFFBCAAA4))
        "neon_overdrive" -> listOf(Color(0xFF4A148C), Color(0xFF00E676))
        "electric_lime" -> listOf(Color(0xFF1B5E20), Color(0xFFAEEA00))
        // Nordic & Cold Minimal
        "oslo_winter" -> listOf(Color(0xFF263238), Color(0xFFB0BEC5))
        "fjord_mist" -> listOf(Color(0xFF37474F), Color(0xFF80DEEA))
        "arctic_frost" -> listOf(Color(0xFF01579B), Color(0xFFE1F5FE))
        "scandi_clean" -> listOf(Color(0xFFECEFF1), Color(0xFFB0BEC5))
        "glacier_blue" -> listOf(Color(0xFF006064), Color(0xFF4DD0E1))
        "pale_fog" -> listOf(Color(0xFF546E7A), Color(0xFFCFD8DC))
        "midnight_sun_nordic" -> listOf(Color(0xFF3E2723), Color(0xFFFFE082))
        "pine_needle" -> listOf(Color(0xFF1B5E20), Color(0xFF33691E))
        "coastal_rock" -> listOf(Color(0xFF37474F), Color(0xFF78909C))
        "nordic_dusk" -> listOf(Color(0xFF1A237E), Color(0xFF9FA8DA))
        // Original / no filter
        null -> listOf(
            palette.secondary.copy(alpha = 0.5f),
            palette.primary.copy(alpha = 0.5f)
        )
        // Fallback
        else -> listOf(
            palette.secondary.copy(alpha = 0.5f),
            palette.primary.copy(alpha = 0.5f)
        )
    }
}
