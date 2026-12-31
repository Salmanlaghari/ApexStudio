package com.apexstudio.app.ui.screens.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BlurOn
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CenterFocusWeak
import androidx.compose.material.icons.filled.Grain
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apexstudio.app.data.fx.DownloadedFxEffect
import com.apexstudio.app.data.effects.EffectsEngine
import com.apexstudio.app.data.fx.FxPreset
import com.apexstudio.app.data.packs.download.PackManager
import com.apexstudio.app.ui.theme.EditorPalette as ApexPalette
import kotlinx.coroutines.launch

/**
 * Premium Effects browser (Prince, 17 Dec 2026, NovaVision reference):
 * big two-column category cards with original gradient/Canvas artwork,
 * honest live counts, brand-free source chips, search stays in the
 * panel header, favourites via the star. Every tile applies through
 * the same [onFxSelected] path as before, so preview and export use
 * the existing shader chain — nothing here is a placeholder.
 */
private enum class BrowserSource { ALL, BUILT_IN, LIBRARY, DOWNLOADED, FAVOURITES }

private fun browserCategoryColors(category: EffectCategory): List<Color> = when (category) {
    EffectCategory.COLOUR -> listOf(Color(0xFF3B0764), Color(0xFFDB2777), Color(0xFF22D3EE))
    EffectCategory.BLUR_MOVEMENT -> listOf(Color(0xFF0F172A), Color(0xFF0369A1), Color(0xFFA78BFA))
    EffectCategory.GLOW_LIGHT -> listOf(Color(0xFF451A03), Color(0xFFD97706), Color(0xFFFDE68A))
    EffectCategory.DISTORTION -> listOf(Color(0xFF1E1B4B), Color(0xFF4338CA), Color(0xFF22D3EE))
    EffectCategory.STYLIZE_ART -> listOf(Color(0xFF2E1065), Color(0xFF9333EA), Color(0xFFF97316))
    EffectCategory.GLITCH -> listOf(Color(0xFF082F2E), Color(0xFF0E7490), Color(0xFFF43F5E))
    EffectCategory.OLD_FILM -> listOf(Color(0xFF292524), Color(0xFF92400E), Color(0xFFD6D3D1))
    EffectCategory.ANIMATED -> listOf(Color(0xFF172554), Color(0xFF7C3AED), Color(0xFFF472B6))
    EffectCategory.PARTICLES -> listOf(Color(0xFF1C1917), Color(0xFFB45309), Color(0xFFFBBF24))
    EffectCategory.NATURE_PORTRAIT -> listOf(Color(0xFF052E16), Color(0xFF15803D), Color(0xFFF9A8D4))
}

private fun browserCategoryIcon(category: EffectCategory): ImageVector = when (category) {
    EffectCategory.COLOUR -> Icons.Default.Palette
    EffectCategory.BLUR_MOVEMENT -> Icons.Default.BlurOn
    EffectCategory.GLOW_LIGHT -> Icons.Default.CenterFocusWeak
    EffectCategory.DISTORTION -> Icons.Default.Timeline
    EffectCategory.STYLIZE_ART -> Icons.Default.AutoAwesome
    EffectCategory.GLITCH -> Icons.Default.Bolt
    EffectCategory.OLD_FILM -> Icons.Default.Grain
    EffectCategory.ANIMATED -> Icons.Default.Timeline
    EffectCategory.PARTICLES -> Icons.Default.AutoAwesome
    EffectCategory.NATURE_PORTRAIT -> Icons.Default.CenterFocusWeak
}

@Composable
fun EffectsBrowserSection(
    activeFxId: String?,
    downloadedEffects: List<DownloadedFxEffect>,
    effectsPackState: PackManager.PackState?,
    onDownloadEffectsPack: (() -> Unit)?,
    onFxSelected: (String?) -> Unit
) {
    val context = LocalContext.current
    var source by remember { mutableStateOf(BrowserSource.ALL) }
    var selectedCategory by remember { mutableStateOf<EffectCategory?>(null) }
    var favourites by remember(context) {
        mutableStateOf(EffectsDiscoveryStore.loadFavourites(context))
    }
    fun toggleFavourite(fxId: String) {
        favourites = EffectsSheetCatalog.toggleFavourite(favourites, fxId)
        EffectsDiscoveryStore.saveFavourites(context, favourites)
    }

    val total = EffectsSheetCatalog.browserTotal(downloadedEffects.size) +
        com.apexstudio.app.data.effects.PackEffectsRegistry.EXPECTED_COUNT
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "Effects browser",
                    color = ApexPalette.TextPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp
                )
                Text(
                    "$total effects",
                    color = ApexPalette.TextSecondary,
                    fontSize = 12.sp,
                    modifier = Modifier.testTag("fx-browser-total")
                )
            }
            IconButton(
                onClick = {
                    source = if (source == BrowserSource.FAVOURITES) {
                        BrowserSource.ALL
                    } else {
                        BrowserSource.FAVOURITES
                    }
                    selectedCategory = null
                },
                modifier = Modifier.size(44.dp).testTag("fx-browser-favourites")
            ) {
                Icon(
                    if (source == BrowserSource.FAVOURITES) {
                        Icons.Default.Star
                    } else {
                        Icons.Default.StarBorder
                    },
                    contentDescription = if (source == BrowserSource.FAVOURITES) {
                        "Show all effects"
                    } else {
                        "Show favourites"
                    },
                    tint = ApexPalette.NeonCyan,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        DriveStudioEffectRow(activeFxId = activeFxId, onSelect = onFxSelected)
        Spacer(Modifier.height(6.dp))
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth().testTag("fx-source-list")
        ) {
            item {
                SourceChip("All", total, source == BrowserSource.ALL, "fx-category-all") {
                    source = BrowserSource.ALL; selectedCategory = null
                }
            }
            item {
                SourceChip(
                    "Built-in", EffectsEngine.migratedCount,
                    source == BrowserSource.BUILT_IN, "fx-source-builtin"
                ) { source = BrowserSource.BUILT_IN; selectedCategory = null }
            }
            item {
                SourceChip(
                    "Library",
                    com.apexstudio.app.data.effects.PackEffectsRegistry.EXPECTED_COUNT,
                    source == BrowserSource.LIBRARY, "fx-source-library"
                ) { source = BrowserSource.LIBRARY; selectedCategory = null }
            }
            item {
                SourceChip(
                    "Downloaded", downloadedEffects.size,
                    source == BrowserSource.DOWNLOADED, "fx-category-downloaded"
                ) { source = BrowserSource.DOWNLOADED; selectedCategory = null }
            }
            item {
                SourceChip(
                    "Favourites", favourites.size,
                    source == BrowserSource.FAVOURITES, "fx-source-favourites"
                ) { source = BrowserSource.FAVOURITES; selectedCategory = null }
            }
        }
        Spacer(Modifier.height(10.dp))

        when {
            source == BrowserSource.LIBRARY -> PackLibraryBrowser(
                activeFxId = activeFxId,
                onFxSelected = onFxSelected
            )
            source == BrowserSource.DOWNLOADED -> DownloadedBrowser(
                activeFxId = activeFxId,
                downloadedEffects = downloadedEffects,
                effectsPackState = effectsPackState,
                onDownloadEffectsPack = onDownloadEffectsPack,
                onFxSelected = onFxSelected
            )
            source == BrowserSource.FAVOURITES -> {
                val presets = favourites.mapNotNull { FxPreset.byId(it) }
                if (presets.isEmpty()) {
                    Text(
                        "No favourites yet. Tap the star on any effect to keep it here.",
                        color = ApexPalette.TextSecondary,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(vertical = 12.dp)
                    )
                } else {
                    EffectTileGrid(
                        presets = presets,
                        activeFxId = activeFxId,
                        favourites = favourites,
                        onToggleFavourite = ::toggleFavourite,
                        onFxSelected = onFxSelected
                    )
                }
            }
            selectedCategory != null -> {
                val category = selectedCategory!!
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "‹ All categories",
                        color = ApexPalette.NeonCyan,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { selectedCategory = null }
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                            .testTag("fx-category-back")
                    )
                    Text(
                        category.label,
                        color = ApexPalette.TextPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(
                    category.description,
                    color = ApexPalette.TextTertiary,
                    fontSize = 11.sp,
                    modifier = Modifier.padding(vertical = 4.dp)
                        .testTag("fx-category-description")
                )
                EffectTileGrid(
                    presets = EffectsSheetCatalog.effectsIn(category),
                    activeFxId = activeFxId,
                    favourites = favourites,
                    onToggleFavourite = ::toggleFavourite,
                    onFxSelected = onFxSelected
                )
            }
            else -> CategoryHome(
                activeFxId = activeFxId,
                downloadedEffects = if (source == BrowserSource.ALL) {
                    downloadedEffects
                } else {
                    emptyList()
                },
                onCategory = { selectedCategory = it },
                onFxSelected = onFxSelected
            )
        }
    }
}

@Composable
private fun SourceChip(
    label: String,
    count: Int,
    isSelected: Boolean,
    tag: String,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(
                if (isSelected) {
                    Brush.linearGradient(
                        listOf(ApexPalette.NeonPurple, ApexPalette.NeonCyan)
                    )
                } else {
                    Brush.linearGradient(
                        listOf(ApexPalette.BgElevated, ApexPalette.BgElevated)
                    )
                }
            )
            .border(
                1.dp,
                if (isSelected) ApexPalette.NeonCyan else ApexPalette.BorderGlass,
                RoundedCornerShape(999.dp)
            )
            .selectable(selected = isSelected, role = Role.Tab) { onClick() }
            .testTag(tag)
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        Text(
            "$label  $count",
            color = if (isSelected) Color.White else ApexPalette.TextSecondary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun CategoryHome(
    activeFxId: String?,
    downloadedEffects: List<DownloadedFxEffect>,
    onCategory: (EffectCategory) -> Unit,
    onFxSelected: (String?) -> Unit
) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        modifier = Modifier.fillMaxWidth().heightIn(max = 340.dp)
            .testTag("fx-category-list"),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(ApexPalette.BgElevated)
                    .border(
                        if (activeFxId == null) 2.dp else 1.dp,
                        if (activeFxId == null) {
                            ApexPalette.NeonCyan
                        } else {
                            ApexPalette.BorderGlass
                        },
                        RoundedCornerShape(14.dp)
                    )
                    .clickable { onFxSelected(null) }
                    .semantics {
                        selected = activeFxId == null
                        contentDescription = "Original, no effect"
                    }
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Default.Layers,
                    contentDescription = null,
                    tint = ApexPalette.TextSecondary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    "Original",
                    color = ApexPalette.TextPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    "No effect",
                    color = ApexPalette.TextTertiary,
                    fontSize = 11.sp
                )
            }
        }
        gridItems(
            EffectsSheetCatalog.categoriesWithCounts(),
            key = { it.first.name }
        ) { (category, count) ->
            CategoryCard(category, count) { onCategory(category) }
        }
    }
    if (downloadedEffects.isNotEmpty()) {
        Spacer(Modifier.height(10.dp))
        Text(
            "Downloaded",
            color = ApexPalette.TextSecondary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold
        )
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp)
                .testTag("fx-downloaded-row")
        ) {
            items(downloadedEffects, key = { it.id }) { effect ->
                Box(modifier = Modifier.width(92.dp)) {
                    DownloadedTile(effect, activeFxId == effect.id) {
                        onFxSelected(effect.id)
                    }
                }
            }
        }
    }
    Text(
        "Tap a category to browse its effects. Tap an effect to " +
            "preview it on your clip; star it to keep it in favourites.",
        color = ApexPalette.TextTertiary,
        fontSize = 11.sp,
        modifier = Modifier.padding(top = 8.dp)
    )
}

@Composable
private fun CategoryCard(category: EffectCategory, count: Int, onClick: () -> Unit) {
    val colors = browserCategoryColors(category)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(108.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Brush.linearGradient(colors))
            .border(1.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(16.dp))
            .clickable(role = Role.Button) { onClick() }
            .semantics {
                selected = false
                contentDescription = "${category.label}, $count effects"
            }
            .testTag(
                "fx-category-" + category.name.lowercase().replace('_', '-')
            )
    ) {
        // Original decorative artwork, drawn per category — no images.
        Canvas(modifier = Modifier.fillMaxSize()) {
            val seed = category.ordinal * 37f
            drawCircle(
                color = Color.White.copy(alpha = 0.20f),
                radius = size.minDimension * 0.42f,
                center = Offset(size.width * 0.82f, size.height * 0.18f)
            )
            drawCircle(
                color = colors[2].copy(alpha = 0.45f),
                radius = size.minDimension * 0.26f,
                center = Offset(size.width * 0.68f, size.height * 0.78f)
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.35f),
                radius = 3f + (seed % 5f),
                center = Offset(size.width * 0.30f, size.height * 0.30f)
            )
            drawLine(
                color = Color.White.copy(alpha = 0.30f),
                start = Offset(size.width * 0.08f, size.height * 0.88f),
                end = Offset(size.width * 0.55f, size.height * 0.35f),
                strokeWidth = 2f
            )
            drawArc(
                color = Color.White.copy(alpha = 0.35f),
                startAngle = seed % 120f,
                sweepAngle = 130f,
                useCenter = false,
                topLeft = Offset(size.width * 0.55f, -size.height * 0.25f),
                size = Size(size.width * 0.55f, size.width * 0.55f),
                style = Stroke(width = 3f)
            )
        }
        Column(
            modifier = Modifier.fillMaxSize().padding(12.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Icon(
                browserCategoryIcon(category),
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.95f),
                modifier = Modifier.size(22.dp)
            )
            Column {
                Text(
                    category.label,
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    category.description,
                    color = Color.White.copy(alpha = 0.85f),
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Text(
            "$count",
            color = Color.White,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(10.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(Color.Black.copy(alpha = 0.35f))
                .padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

@Composable
private fun EffectTileGrid(
    presets: List<FxPreset>,
    activeFxId: String?,
    favourites: List<String>,
    onToggleFavourite: (String) -> Unit,
    onFxSelected: (String?) -> Unit
) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(4),
        modifier = Modifier.fillMaxWidth().heightIn(max = 300.dp)
            .testTag("fx-preset-list"),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        gridItems(presets, key = { it.id }) { preset ->
            PresetTile(
                preset = preset,
                isSelected = preset.id == activeFxId,
                isFavourite = preset.id in favourites,
                onToggleFavourite = { onToggleFavourite(preset.id) },
                onClick = { onFxSelected(preset.id) }
            )
        }
    }
}

@Composable
private fun PresetTile(
    preset: FxPreset,
    isSelected: Boolean,
    isFavourite: Boolean,
    onToggleFavourite: () -> Unit,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(ApexPalette.BgElevated)
            .border(
                if (isSelected) 2.dp else 1.dp,
                if (isSelected) ApexPalette.NeonCyan else ApexPalette.BorderGlass,
                RoundedCornerShape(12.dp)
            )
            .semantics { selected = isSelected }
            .padding(6.dp)
            .testTag("fx-preset-${preset.id}"),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Brush.linearGradient(colorsFor(preset)))
                .clickable(role = Role.Button) { onClick() }
                .semantics { contentDescription = "Apply ${preset.label}" },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                iconFor(preset),
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.95f),
                modifier = Modifier.size(24.dp)
            )
            if (isSelected) {
                Text(
                    "PREVIEWING",
                    color = ApexPalette.BgDeep,
                    fontSize = 7.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 3.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(ApexPalette.NeonCyan)
                        .padding(horizontal = 4.dp, vertical = 2.dp)
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                preset.label,
                color = if (isSelected) {
                    ApexPalette.NeonCyan
                } else {
                    ApexPalette.TextPrimary
                },
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
                    .clickable(role = Role.Button) { onClick() }
            )
            Icon(
                if (isFavourite) Icons.Default.Star else Icons.Default.StarBorder,
                contentDescription = if (isFavourite) {
                    "Remove ${preset.label} from favourites"
                } else {
                    "Add ${preset.label} to favourites"
                },
                tint = if (isFavourite) {
                    ApexPalette.NeonCyan
                } else {
                    ApexPalette.TextTertiary
                },
                modifier = Modifier.size(20.dp)
                    .clickable(role = Role.Button) { onToggleFavourite() }
                    .testTag("fx-favourite-${preset.id}")
            )
        }
    }
}

@Composable
private fun DownloadedTile(
    effect: DownloadedFxEffect,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(ApexPalette.BgElevated)
            .border(
                if (isSelected) 2.dp else 1.dp,
                if (isSelected) ApexPalette.NeonCyan else ApexPalette.BorderGlass,
                RoundedCornerShape(12.dp)
            )
            .clickable(role = Role.Button) { onClick() }
            .semantics {
                selected = isSelected
                contentDescription = "Apply ${effect.label}"
            }
            .padding(6.dp)
            .testTag("fx-preset-${effect.id}"),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Brush.linearGradient(colorsForFamily(effect.family))),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Default.Layers,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.95f),
                modifier = Modifier.size(24.dp)
            )
        }
        Text(
            "NEW",
            color = ApexPalette.NeonCyan,
            fontSize = 8.sp
        )
        Text(
            effect.label,
            color = if (isSelected) ApexPalette.NeonCyan else ApexPalette.TextPrimary,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun DownloadedBrowser(
    activeFxId: String?,
    downloadedEffects: List<DownloadedFxEffect>,
    effectsPackState: PackManager.PackState?,
    onDownloadEffectsPack: (() -> Unit)?,
    onFxSelected: (String?) -> Unit
) {
    val state = effectsPackState
    val canDownload = state == PackManager.PackState.NotDownloaded ||
        state == PackManager.PackState.UpdateAvailable ||
        state is PackManager.PackState.Failed ||
        (state == PackManager.PackState.Downloaded && downloadedEffects.isEmpty())
    val status: String? = when (state) {
        PackManager.PackState.NotDownloaded -> "Download effect pack"
        PackManager.PackState.UpdateAvailable -> "Update effect pack"
        is PackManager.PackState.Downloading -> {
            val percent = if (state.fraction >= 0f) {
                " · ${(state.fraction * 100).toInt()}%"
            } else {
                ""
            }
            "Downloading effect pack$percent"
        }
        PackManager.PackState.Downloaded -> if (downloadedEffects.isEmpty()) {
            "No verified FX profiles · tap to reinstall"
        } else {
            "${downloadedEffects.size} verified effects ready"
        }
        is PackManager.PackState.Failed -> "Retry effect pack download"
        PackManager.PackState.ComingSoon -> null
        null -> "Checking downloadable effects…"
    }
    if (status != null) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(ApexPalette.BgElevated)
                .border(1.dp, ApexPalette.BorderGlass, RoundedCornerShape(12.dp))
                .clickable(enabled = canDownload && onDownloadEffectsPack != null) {
                    onDownloadEffectsPack?.invoke()
                }
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                status,
                color = if (canDownload) {
                    ApexPalette.NeonCyan
                } else {
                    ApexPalette.TextSecondary
                },
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
        Spacer(Modifier.height(10.dp))
    }
    if (downloadedEffects.isEmpty()) {
        if (state != PackManager.PackState.ComingSoon) {
            Text(
                "Downloaded effects appear here after the pack is installed.",
                color = ApexPalette.TextTertiary,
                fontSize = 11.sp
            )
        }
    } else {
        LazyVerticalGrid(
            columns = GridCells.Fixed(4),
            modifier = Modifier.fillMaxWidth().heightIn(max = 300.dp)
                .testTag("fx-preset-list"),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            gridItems(downloadedEffects, key = { it.id }) { effect ->
                DownloadedTile(effect, activeFxId == effect.id) {
                    onFxSelected(effect.id)
                }
            }
        }
    }
}

/**
 * 1632-effect library showcase: 23 big category cards, then effect
 * cards with blurred accent preview + circle download. Tapping a
 * not-yet-downloaded card downloads only that effect's theme PNG
 * (~18 KB, Range request, SHA-256 verified) with a circular
 * progress ring, then applies it; downloaded cards show the real
 * theme image and apply instantly. Search + favourites included.
 */
@Composable
private fun PackLibraryBrowser(
    activeFxId: String?,
    onFxSelected: (String?) -> Unit
) {
    val context = LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var items by remember {
        mutableStateOf<List<com.apexstudio.app.data.effects.PackEffectSpec>?>(null)
    }
    var category by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    var onlyFavourites by remember { mutableStateOf(false) }
    var favourites by remember {
        mutableStateOf(
            context.getSharedPreferences("effects_discovery_v1", 0)
                .getStringSet("pack_favourite_fx_ids", emptySet())
                ?.toSet() ?: emptySet()
        )
    }
    var downloaded by remember { mutableStateOf<Set<String>>(emptySet()) }
    var progress by remember { mutableStateOf<Map<String, Float>>(emptyMap()) }
    var message by remember { mutableStateOf<String?>(null) }

    androidx.compose.runtime.LaunchedEffect(Unit) {
        val loaded = kotlinx.coroutines.withContext(
            kotlinx.coroutines.Dispatchers.IO
        ) {
            val specs = com.apexstudio.app.data.effects
                .PackEffectsRegistry.load(context)
            val cached = com.apexstudio.app.data.effects
                .PackEffectThemeDownloader.cachedIds(context)
            specs to cached
        }
        items = loaded.first
        downloaded = loaded.second
    }

    val all = items
    if (all == null) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(vertical = 16.dp)
        ) {
            androidx.compose.material3.CircularProgressIndicator(
                color = ApexPalette.NeonCyan,
                modifier = Modifier.size(22.dp)
            )
            Spacer(Modifier.width(10.dp))
            Text(
                "Loading effect library…",
                color = ApexPalette.TextSecondary,
                fontSize = 12.sp
            )
        }
        return
    }

    fun toggleFavourite(id: String) {
        favourites = if (id in favourites) favourites - id else favourites + id
        context.getSharedPreferences("effects_discovery_v1", 0).edit()
            .putStringSet("pack_favourite_fx_ids", favourites).apply()
    }

    fun onCardTap(spec: com.apexstudio.app.data.effects.PackEffectSpec) {
        if (spec.id in downloaded) {
            onFxSelected(spec.id)
            return
        }
        if (progress.containsKey(spec.id)) return
        message = null
        progress = progress + (spec.id to 0.02f)
        scope.launch {
            when (val result = com.apexstudio.app.data.effects
                .PackEffectThemeDownloader.download(context, spec) { p ->
                    progress = progress + (spec.id to p)
                }
            ) {
                is com.apexstudio.app.data.effects
                    .PackEffectThemeDownloader.Result.Ready -> {
                    downloaded = downloaded + spec.id
                    progress = progress - spec.id
                    onFxSelected(spec.id)
                }
                is com.apexstudio.app.data.effects
                    .PackEffectThemeDownloader.Result.Failed -> {
                    progress = progress - spec.id
                    message = result.message
                }
            }
        }
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            androidx.compose.material3.OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.weight(1f).testTag("fx-library-search"),
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                placeholder = { Text("Search ${all.size} effects") },
                colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                    focusedTextColor = ApexPalette.TextPrimary,
                    unfocusedTextColor = ApexPalette.TextPrimary,
                    focusedContainerColor = ApexPalette.BgElevated,
                    unfocusedContainerColor = ApexPalette.BgElevated,
                    focusedBorderColor = ApexPalette.NeonCyan,
                    unfocusedBorderColor = ApexPalette.BorderGlass,
                    cursorColor = ApexPalette.NeonCyan
                )
            )
            IconButton(
                onClick = { onlyFavourites = !onlyFavourites },
                modifier = Modifier.size(44.dp).testTag("fx-library-favourites")
            ) {
                Icon(
                    if (onlyFavourites) Icons.Default.Star
                    else Icons.Default.StarBorder,
                    contentDescription = "Show library favourites",
                    tint = ApexPalette.NeonCyan,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
        message?.let {
            Text(
                it,
                color = ApexPalette.NeonPink,
                fontSize = 11.sp,
                modifier = Modifier.padding(top = 6.dp)
            )
        }
        Spacer(Modifier.height(10.dp))

        val showCategories = category == null && query.isBlank() &&
            !onlyFavourites
        if (showCategories) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                modifier = Modifier.fillMaxWidth().heightIn(max = 340.dp)
                    .testTag("fx-library-categories"),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                gridItems(
                    com.apexstudio.app.data.effects.PackEffectsRegistry
                        .categories(all),
                    key = { it.label }
                ) { cat ->
                    val first = all.first { it.category == cat.label }
                    val accent = Color(first.accentArgb)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(96.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(
                                Brush.linearGradient(
                                    listOf(
                                        Color(0xFF111827),
                                        accent.copy(alpha = 0.85f),
                                        accent.copy(alpha = 0.35f)
                                    )
                                )
                            )
                            .border(
                                1.dp, Color.White.copy(alpha = 0.18f),
                                RoundedCornerShape(16.dp)
                            )
                            .clickable(role = Role.Button) {
                                category = cat.label
                            }
                            .semantics {
                                contentDescription =
                                    "${cat.label}, ${cat.count} effects"
                            }
                            .testTag(
                                "fx-library-category-" +
                                    cat.label.lowercase()
                                        .replace(Regex("[^a-z0-9]+"), "-")
                            )
                            .padding(12.dp)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                cat.label,
                                color = Color.White,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                "${cat.count} effects",
                                color = Color.White.copy(alpha = 0.9f),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
            Text(
                "Tap a category, then an effect. The first tap downloads " +
                    "only that effect; after that it applies instantly.",
                color = ApexPalette.TextTertiary,
                fontSize = 11.sp,
                modifier = Modifier.padding(top = 8.dp)
            )
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "‹ All categories",
                    color = ApexPalette.NeonCyan,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable {
                            category = null; query = ""
                            onlyFavourites = false
                        }
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                        .testTag("fx-library-back")
                )
                Text(
                    category ?: if (onlyFavourites) "Favourites" else "Search",
                    color = ApexPalette.TextPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            val visible = com.apexstudio.app.data.effects
                .PackEffectsRegistry.search(
                    all, query, category, favourites, onlyFavourites
                )
            Text(
                "${visible.size} effects",
                color = ApexPalette.TextTertiary,
                fontSize = 11.sp,
                modifier = Modifier.padding(vertical = 4.dp)
            )
            if (visible.isEmpty()) {
                Text(
                    "No effects match. Try another search.",
                    color = ApexPalette.TextSecondary,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(vertical = 12.dp)
                )
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp)
                        .testTag("fx-library-grid"),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    gridItems(visible, key = { it.id }) { spec ->
                        PackEffectCard(
                            spec = spec,
                            isSelected = spec.id == activeFxId,
                            isDownloaded = spec.id in downloaded,
                            downloadProgress = progress[spec.id],
                            isFavourite = spec.id in favourites,
                            onToggleFavourite = { toggleFavourite(spec.id) },
                            onClick = { onCardTap(spec) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PackEffectCard(
    spec: com.apexstudio.app.data.effects.PackEffectSpec,
    isSelected: Boolean,
    isDownloaded: Boolean,
    downloadProgress: Float?,
    isFavourite: Boolean,
    onToggleFavourite: () -> Unit,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    val accent = Color(spec.accentArgb)
    val themeBitmap = remember(spec.id, isDownloaded) {
        if (!isDownloaded) {
            null
        } else {
            runCatching {
                val file = com.apexstudio.app.data.effects
                    .PackEffectThemeDownloader.cachedFile(context, spec)
                android.graphics.BitmapFactory.decodeFile(file.absolutePath)
                    ?.asImageBitmap()
            }.getOrNull()
        }
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(ApexPalette.BgElevated)
            .border(
                if (isSelected) 2.dp else 1.dp,
                if (isSelected) ApexPalette.NeonCyan else ApexPalette.BorderGlass,
                RoundedCornerShape(12.dp)
            )
            .semantics { selected = isSelected }
            .padding(6.dp)
            .testTag("fx-library-${spec.id}"),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(72.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(
                    Brush.linearGradient(
                        listOf(accent.copy(alpha = 0.9f), Color(0xFF111827))
                    )
                )
                .clickable(role = Role.Button) { onClick() }
                .semantics {
                    contentDescription = if (isDownloaded) {
                        "Apply ${spec.name}"
                    } else {
                        "Download and apply ${spec.name}"
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            if (themeBitmap != null) {
                androidx.compose.foundation.Image(
                    bitmap = themeBitmap,
                    contentDescription = null,
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                // Blurred-preview look before download: soft accent
                // artwork, never a fake screenshot of the effect.
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawCircle(
                        color = Color.White.copy(alpha = 0.35f),
                        radius = size.minDimension * 0.45f,
                        center = Offset(size.width * 0.72f, size.height * 0.28f)
                    )
                    drawCircle(
                        color = accent.copy(alpha = 0.55f),
                        radius = size.minDimension * 0.32f,
                        center = Offset(size.width * 0.30f, size.height * 0.78f)
                    )
                }
            }
            when {
                downloadProgress != null -> {
                    androidx.compose.material3.CircularProgressIndicator(
                        progress = { downloadProgress.coerceIn(0.02f, 1f) },
                        color = Color.White,
                        modifier = Modifier.size(34.dp)
                    )
                }
                !isDownloaded -> {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(androidx.compose.foundation.shape.CircleShape)
                            .background(Color.Black.copy(alpha = 0.45f))
                            .border(
                                1.5.dp, Color.White.copy(alpha = 0.9f),
                                androidx.compose.foundation.shape.CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "↓",
                            color = Color.White,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                isSelected -> {
                    Text(
                        "PREVIEWING",
                        color = ApexPalette.BgDeep,
                        fontSize = 7.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 3.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(ApexPalette.NeonCyan)
                            .padding(horizontal = 4.dp, vertical = 2.dp)
                    )
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                spec.name,
                color = if (isSelected) {
                    ApexPalette.NeonCyan
                } else {
                    ApexPalette.TextPrimary
                },
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
                    .clickable(role = Role.Button) { onClick() }
            )
            Icon(
                if (isFavourite) Icons.Default.Star else Icons.Default.StarBorder,
                contentDescription = if (isFavourite) {
                    "Remove ${spec.name} from favourites"
                } else {
                    "Add ${spec.name} to favourites"
                },
                tint = if (isFavourite) {
                    ApexPalette.NeonCyan
                } else {
                    ApexPalette.TextTertiary
                },
                modifier = Modifier.size(20.dp)
                    .clickable(role = Role.Button) { onToggleFavourite() }
                    .testTag("fx-library-favourite-${spec.id}")
            )
        }
    }
}
