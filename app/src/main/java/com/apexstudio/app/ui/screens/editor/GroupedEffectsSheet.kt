package com.apexstudio.app.ui.screens.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.Photo
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apexstudio.app.data.aelaghari.AeLaghariPack
import com.apexstudio.app.data.fx.FxPreset
import com.apexstudio.app.data.template.CleanHdRecipes
import com.apexstudio.app.domain.model.BodyEffectMode
import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.presentation.state.EditorState
import com.apexstudio.app.presentation.viewmodel.EditorViewModel
import com.apexstudio.app.presentation.viewmodel.applyCleanHdRecipe
import com.apexstudio.app.presentation.viewmodel.applyMegaPreset
import com.apexstudio.app.presentation.viewmodel.closeFxPanel
import com.apexstudio.app.presentation.viewmodel.openBackgroundRemovalPanel
import com.apexstudio.app.presentation.viewmodel.openCaptionsPanel
import com.apexstudio.app.presentation.viewmodel.openGpuFilterPanel
import com.apexstudio.app.presentation.viewmodel.openPhotoEditPanel
import com.apexstudio.app.presentation.viewmodel.setActiveFx
import com.apexstudio.app.presentation.viewmodel.setBodyEffect
import com.apexstudio.app.presentation.viewmodel.setGpuFilterSelectedTab
import com.apexstudio.app.presentation.viewmodel.setPhotoEffect
import com.apexstudio.app.presentation.viewmodel.setPhotoEffectIntensity
import com.apexstudio.app.presentation.viewmodel.updateBodyEffect
import com.apexstudio.app.ui.theme.EditorPalette as ApexPalette
import com.apexstudio.app.ui.screens.editor.premium.PremiumTokens

/**
 * Grouped Effects sheet: Video / Body / Photo / Smart.
 *
 * The Video group embeds the established FX panel (every preset,
 * categories, search, downloaded packs) plus the Mega Pack effect
 * combos; Body drives the person-matte treatments; Photo applies
 * still-photo effects through the photo-edit pipeline; Smart opens
 * the real deterministic tool flows. Every entry is wired — see
 * [EffectsSheetCatalog], whose destinations are unit-tested.
 */
/**
 * CapCut-style partial height (Prince, 19 Dec 2026): the Effects panel
 * must never cover the video frame while applying. At most ~48% of the
 * screen, clamped 300..460dp, so preview + playhead stay live above.
 */
internal fun effectsPanelMaxHeightDp(screenHeightDp: Float): Float =
    (screenHeightDp * 0.48f).coerceIn(300f, 460f)

@Composable
fun GroupedEffectsSheet(
    state: EditorState,
    vm: EditorViewModel,
    overlayIsVideo: Map<String, Boolean> = emptyMap(),
    onOpenClipWorkspace: () -> Unit = {},
    // No default: every host must pass the screen-height cap so a
    // future reuse cannot cover the preview frame (Kilo suggestion).
    panelMaxHeight: Dp,
    videoGroupContent: @Composable () -> Unit
) {
    var group by remember { mutableStateOf(EffectsGroup.VIDEO) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            // Partial-height sheet: the video preview stays visible
            // above while browsing/applying effects (Prince, 11 + 19 Dec:
            // 620dp covered the frame on phone; host now caps by screen).
            .heightIn(max = panelMaxHeight)
            .verticalScroll(rememberScrollState())
            .clip(RoundedCornerShape(topStart = PremiumTokens.V2ToolsSheetTopRadius, topEnd = PremiumTokens.V2ToolsSheetTopRadius))
            .background(ApexPalette.BgSurface)
            .border(1.dp, ApexPalette.BorderGlass, RoundedCornerShape(topStart = PremiumTokens.V2ToolsSheetTopRadius, topEnd = PremiumTokens.V2ToolsSheetTopRadius))
            .testTag("effects-sheet-root")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 8.dp, top = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "Effects",
                color = ApexPalette.TextPrimary,
                fontWeight = FontWeight.Bold,
                fontSize = PremiumTokens.V2ToolsSheetTitleSize.sp,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = { vm.closeFxPanel() }, modifier = Modifier.size(44.dp)) {
                Icon(
                    Icons.Default.Close,
                    contentDescription = "Close Effects",
                    tint = ApexPalette.NeonCyan,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            EffectsSheetCatalog.groups.forEach { g ->
                val isSelected = group == g
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .background(
                            if (isSelected) ApexPalette.NeonCyan.copy(alpha = 0.18f)
                            else ApexPalette.BgElevated
                        )
                        .border(
                            1.dp,
                            if (isSelected) ApexPalette.NeonCyan else ApexPalette.BorderGlass,
                            RoundedCornerShape(16.dp)
                        )
                        .clickable { group = g }
                        .semantics {
                            selected = isSelected
                            contentDescription =
                                "${g.label}, ${EffectsSheetCatalog.groupCount(g)} effects"
                        }
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                        .testTag("effects-group-${g.name}")
                ) {
                    Text(
                        "${g.label} · ${EffectsSheetCatalog.groupCount(g)}",
                        color = if (isSelected) ApexPalette.NeonCyan else ApexPalette.TextSecondary,
                        fontSize = 13.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                    )
                }
            }
        }
        when (group) {
            EffectsGroup.VIDEO -> VideoGroupSection(
                state = state,
                vm = vm,
                onOpenClipWorkspace = onOpenClipWorkspace,
                videoGroupContent = videoGroupContent
            )
            EffectsGroup.BODY -> BodyGroupSection(state = state, vm = vm)
            EffectsGroup.PHOTO -> PhotoGroupSection(
                state = state, vm = vm, overlayIsVideo = overlayIsVideo
            )
            EffectsGroup.SMART -> SmartGroupSection(state = state, vm = vm)
        }
        Spacer(Modifier.navigationBarsPadding())
    }
}

@Composable
private fun VideoGroupSection(
    state: EditorState,
    vm: EditorViewModel,
    onOpenClipWorkspace: () -> Unit,
    videoGroupContent: @Composable () -> Unit
) {
    var message by remember { mutableStateOf<String?>(null) }
    Column {
        EffectsDiscoverySection(state = state, vm = vm)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "One-tap combos",
                color = ApexPalette.TextSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            Text(
                "Clip workspace",
                color = ApexPalette.NeonCyan,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable {
                        vm.closeFxPanel()
                        onOpenClipWorkspace()
                    }
                    .padding(horizontal = 8.dp, vertical = 6.dp)
                    .testTag("effects-open-clip-workspace")
            )
        }
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(EffectsSheetCatalog.megaEffectCombos, key = { it.id }) { preset ->
                Column(
                    modifier = Modifier
                        .size(width = 76.dp, height = 84.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    ApexPalette.NeonPurple.copy(alpha = 0.55f),
                                    ApexPalette.NeonCyan.copy(alpha = 0.35f)
                                )
                            )
                        )
                        .clickable {
                            message = vm.applyMegaPreset(preset) ?: "Applied ${preset.name}"
                        }
                        .semantics { contentDescription = preset.name }
                        .padding(8.dp)
                        .testTag("effects-mega-${preset.id}"),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Icon(
                        Icons.Default.AutoAwesome,
                        contentDescription = null,
                        tint = ApexPalette.TextPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        preset.name,
                        color = ApexPalette.TextPrimary,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        message?.let {
            Text(
                it,
                color = ApexPalette.TextSecondary,
                fontSize = 11.sp,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )
        }
        AeLaghariPackSection(vm = vm)
        videoGroupContent()
    }
}

@Composable
private fun AeLaghariPackSection(vm: com.apexstudio.app.presentation.viewmodel.EditorViewModel) {
    val categories = remember { AeLaghariPack.ALL.map { it.category }.distinct() }
    var selectedId by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Text(
            "AE Laghari Pack · ${AeLaghariPack.ALL.size} presets",
            color = ApexPalette.TextSecondary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
        )
        categories.forEach { cat ->
            val presets = AeLaghariPack.ALL.filter { it.category == cat }
            Text(
                cat.replace('_', ' ').replaceFirstChar { it.uppercase() },
                color = ApexPalette.TextTertiary,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(start = 16.dp, top = 6.dp, bottom = 2.dp)
            )
            LazyRow(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(presets, key = { it.id }) { preset ->
                    val isSelected = preset.id == selectedId
                    Column(
                        modifier = Modifier
                            .size(width = 96.dp, height = 72.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(ApexPalette.BgElevated)
                            .border(
                                if (isSelected) 2.dp else 1.dp,
                                if (isSelected) ApexPalette.NeonCyan else ApexPalette.BorderGlass,
                                RoundedCornerShape(12.dp)
                            )
                            .clickable {
                                selectedId = preset.id
                                message = "Selected ${preset.name}"
                                vm.setActiveFx(preset.id)
                            }
                            .semantics { contentDescription = preset.name }
                            .padding(8.dp)
                            .testTag("ae-laghari-${preset.id}"),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(ApexPalette.NeonCyan)
                                    .padding(horizontal = 4.dp, vertical = 1.dp)
                            ) {
                                Text("NEW", color = ApexPalette.BgDeep, fontSize = 7.sp, fontWeight = FontWeight.Black)
                            }
                        }
                        Text(
                            preset.name,
                            color = ApexPalette.TextPrimary,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
        message?.let {
            Text(
                it,
                color = ApexPalette.TextSecondary,
                fontSize = 11.sp,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )
        }
    }
}


/**
 * Discovery layer: curated collections, favourites and recently
 * used. Plain names, one-line explanations, one tap applies the
 * effect to the selected clip with live preview (same
 * [setActiveFx] path as the FX panel below).
 */
@Composable
private fun EffectsDiscoverySection(state: EditorState, vm: EditorViewModel) {
    val context = LocalContext.current
    var favourites by remember(context) {
        mutableStateOf(EffectsDiscoveryStore.loadFavourites(context))
    }
    var recent by remember(context) {
        mutableStateOf(EffectsDiscoveryStore.loadRecent(context))
    }
    var selectedCollectionId by remember {
        mutableStateOf(EffectsSheetCatalog.collections.firstOrNull()?.id)
    }
    // Any effect applied anywhere in this sheet (discovery rows,
    // combos' FX, or the embedded FX panel) becomes most-recent.
    val currentRecent by rememberUpdatedState(recent)
    LaunchedEffect(state.activeFxId) {
        val fxId = state.activeFxId ?: return@LaunchedEffect
        if (FxPreset.byId(fxId) != null && currentRecent.firstOrNull() != fxId) {
            val updated = EffectsSheetCatalog.pushRecent(currentRecent, fxId)
            recent = updated
            EffectsDiscoveryStore.saveRecent(context, updated)
        }
    }
    fun toggleFavourite(fxId: String) {
        favourites = EffectsSheetCatalog.toggleFavourite(favourites, fxId)
        EffectsDiscoveryStore.saveFavourites(context, favourites)
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            "Made for your video",
            color = ApexPalette.TextSecondary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
        )
        LazyRow(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(EffectsSheetCatalog.collections, key = { it.id }) { collection ->
                val isSelected = collection.id == selectedCollectionId
                Column(
                    modifier = Modifier
                        .size(width = 150.dp, height = 76.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    ApexPalette.NeonCyan.copy(alpha = 0.35f),
                                    ApexPalette.BgElevated
                                )
                            )
                        )
                        .border(
                            if (isSelected) 2.dp else 1.dp,
                            if (isSelected) ApexPalette.NeonCyan else ApexPalette.BorderGlass,
                            RoundedCornerShape(12.dp)
                        )
                        .clickable { selectedCollectionId = collection.id }
                        .semantics {
                            selected = isSelected
                            contentDescription = collection.name
                        }
                        .padding(10.dp)
                        .testTag("effects-collection-${collection.id}"),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        collection.name,
                        color = ApexPalette.TextPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        collection.description,
                        color = ApexPalette.TextSecondary,
                        fontSize = 10.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        "${collection.effects.size} effects",
                        color = ApexPalette.NeonCyan,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
        val selectedCollection = EffectsSheetCatalog.collections
            .firstOrNull { it.id == selectedCollectionId }
        if (selectedCollection != null) {
            DiscoveryEffectRow(
                title = null,
                effects = selectedCollection.effects,
                activeFxId = state.activeFxId,
                favourites = favourites,
                tagPrefix = "effects-collection-fx",
                onApply = { vm.setActiveFx(it) },
                onToggleFavourite = ::toggleFavourite
            )
        }
        if (favourites.isNotEmpty()) {
            DiscoveryEffectRow(
                title = "Your favourites",
                effects = favourites.mapNotNull { FxPreset.byId(it) },
                activeFxId = state.activeFxId,
                favourites = favourites,
                tagPrefix = "effects-favourite",
                onApply = { vm.setActiveFx(it) },
                onToggleFavourite = ::toggleFavourite
            )
        } else {
            Text(
                "Tap the star on any effect to keep it here as a favourite.",
                color = ApexPalette.TextTertiary,
                fontSize = 11.sp,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )
        }
        if (recent.isNotEmpty()) {
            DiscoveryEffectRow(
                title = "Recently used",
                effects = recent.mapNotNull { FxPreset.byId(it) },
                activeFxId = state.activeFxId,
                favourites = favourites,
                tagPrefix = "effects-recent",
                onApply = { vm.setActiveFx(it) },
                onToggleFavourite = ::toggleFavourite
            )
        }
    }
}

@Composable
private fun DiscoveryEffectRow(
    title: String?,
    effects: List<FxPreset>,
    activeFxId: String?,
    favourites: List<String>,
    tagPrefix: String,
    onApply: (String) -> Unit,
    onToggleFavourite: (String) -> Unit
) {
    if (effects.isEmpty()) return
    Column {
        if (title != null) {
            Text(
                title,
                color = ApexPalette.TextSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )
        }
        LazyRow(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(effects, key = { it.id }) { preset ->
                val isFavourite = preset.id in favourites
                val isActive = preset.id == activeFxId
                Column(
                    modifier = Modifier
                        .size(width = 84.dp, height = 64.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(ApexPalette.BgElevated)
                        .border(
                            if (isActive) 2.dp else 1.dp,
                            if (isActive) ApexPalette.NeonCyan else ApexPalette.BorderGlass,
                            RoundedCornerShape(12.dp)
                        )
                        .semantics { selected = isActive }
                        .padding(8.dp)
                        .testTag("$tagPrefix-${preset.id}"),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        Icon(
                            if (isFavourite) Icons.Default.Star else Icons.Default.StarBorder,
                            contentDescription = if (isFavourite) {
                                "Remove ${preset.label} from favourites"
                            } else {
                                "Add ${preset.label} to favourites"
                            },
                            tint = if (isFavourite) ApexPalette.NeonCyan
                            else ApexPalette.TextTertiary,
                            modifier = Modifier
                                .size(20.dp)
                                .clickable { onToggleFavourite(preset.id) }
                                .testTag("$tagPrefix-star-${preset.id}")
                        )
                    }
                    // The whole lower tile applies the effect; only
                    // the star row above is separate, so there is
                    // no dead zone and no nested clickable.
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .clickable { onApply(preset.id) }
                            .semantics {
                                contentDescription = "Apply ${preset.label}"
                            },
                        contentAlignment = Alignment.BottomStart
                    ) {
                        Text(
                            preset.label,
                            color = ApexPalette.TextPrimary,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BodyGroupSection(state: EditorState, vm: EditorViewModel) {
    val clip = state.project?.clips?.firstOrNull { it.id == state.selectedClipId }
        ?.takeIf { it.type == ClipType.VIDEO && it.trackIndex == 0 }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 460.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        if (clip == null) {
            Text(
                "Select a main-track video clip to use body effects. " +
                    "They run on the on-device person matte — preview is " +
                    "capped for smooth playback, export renders full size.",
                color = ApexPalette.TextSecondary,
                fontSize = 13.sp
            )
            return@Column
        }
        val settings = clip.bodyEffect
        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 260.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            gridItems(EffectsSheetCatalog.bodyEffects, key = { it.mode.name }) { entry ->
                val isSelected = settings.mode == entry.mode
                Column(
                    modifier = Modifier
                        .height(92.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    Color(settings.colourArgb).copy(alpha = 0.45f),
                                    ApexPalette.BgElevated
                                )
                            )
                        )
                        .border(
                            if (isSelected) 2.dp else 1.dp,
                            if (isSelected) ApexPalette.NeonCyan else ApexPalette.BorderGlass,
                            RoundedCornerShape(12.dp)
                        )
                        .clickable {
                            vm.setBodyEffect(
                                clip.id,
                                if (isSelected) settings.copy(mode = BodyEffectMode.NONE)
                                else settings.copy(mode = entry.mode)
                            )
                        }
                        .semantics {
                            selected = isSelected
                            contentDescription = entry.label
                        }
                        .padding(8.dp)
                        .testTag("effects-body-${entry.mode.name}"),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Icon(
                        Icons.Default.Person,
                        contentDescription = null,
                        tint = ApexPalette.TextPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(
                            entry.label,
                            color = ApexPalette.TextPrimary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            entry.description,
                            color = ApexPalette.TextSecondary,
                            fontSize = 9.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
        if (settings.isEnabled) {
            Spacer(Modifier.height(10.dp))
            Text(
                "Strength ${(settings.intensity * 100).toInt()}%",
                color = ApexPalette.TextSecondary,
                fontSize = 12.sp
            )
            Slider(
                value = settings.intensity,
                onValueChange = { v ->
                    vm.updateBodyEffect(clip.id) { it.copy(intensity = v) }
                },
                valueRange = 0f..1f,
                colors = SliderDefaults.colors(thumbColor = ApexPalette.NeonCyan),
                modifier = Modifier.testTag("effects-body-intensity")
            )
            if (settings.mode != BodyEffectMode.BG_BLUR) {
                Text("Colour", color = ApexPalette.TextSecondary, fontSize = 12.sp)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    EffectsSheetCatalog.bodyColours.forEach { colour ->
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(Color(colour))
                                .border(
                                    if (settings.colourArgb == colour) 2.dp else 1.dp,
                                    if (settings.colourArgb == colour) ApexPalette.NeonCyan
                                    else ApexPalette.BorderGlass,
                                    CircleShape
                                )
                                .clickable {
                                    vm.updateBodyEffect(clip.id) { it.copy(colourArgb = colour) }
                                }
                                .semantics {
                                    selected = settings.colourArgb == colour
                                    contentDescription = "Body effect colour"
                                }
                        )
                    }
                }
            }
            Text(
                "Tap the active effect again to remove it. Preview uses a " +
                    "capped-resolution matte for smooth playback; export " +
                    "bakes the same look at full resolution.",
                color = ApexPalette.TextTertiary,
                fontSize = 11.sp
            )
        }
    }
}

@Composable
private fun PhotoGroupSection(
    state: EditorState,
    vm: EditorViewModel,
    overlayIsVideo: Map<String, Boolean>
) {
    val clip = state.project?.clips?.firstOrNull { it.id == state.selectedClipId }
        ?.takeIf {
            it.type == ClipType.IMAGE ||
                (it.type == ClipType.OVERLAY && overlayIsVideo[it.id] == false)
        }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 460.dp)
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        if (clip == null) {
            Text(
                "Select a photo clip or a still-image overlay to apply " +
                    "photo effects. They render in the preview and bake " +
                    "into the export through the photo pipeline.",
                color = ApexPalette.TextSecondary,
                fontSize = 13.sp
            )
            return@Column
        }
        val activeId = clip.photoEdit.fxId
        LazyVerticalGrid(
            columns = GridCells.Fixed(4),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 330.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            gridItems(EffectsSheetCatalog.photoEffects, key = { it.id }) { preset ->
                val isSelected = activeId == preset.id
                Column(
                    modifier = Modifier
                        .height(78.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    ApexPalette.NeonPink.copy(alpha = 0.4f),
                                    ApexPalette.BgElevated
                                )
                            )
                        )
                        .border(
                            if (isSelected) 2.dp else 1.dp,
                            if (isSelected) ApexPalette.NeonCyan else ApexPalette.BorderGlass,
                            RoundedCornerShape(12.dp)
                        )
                        .clickable {
                            vm.setPhotoEffect(clip.id, if (isSelected) null else preset.id)
                        }
                        .semantics {
                            selected = isSelected
                            contentDescription = preset.label
                        }
                        .padding(8.dp)
                        .testTag("effects-photo-${preset.id}"),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Icon(
                        Icons.Default.Photo,
                        contentDescription = null,
                        tint = ApexPalette.TextPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        preset.label,
                        color = ApexPalette.TextPrimary,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        if (activeId != null) {
            Spacer(Modifier.height(8.dp))
            Text(
                "Strength ${(clip.photoEdit.fxIntensity * 100).toInt()}%",
                color = ApexPalette.TextSecondary,
                fontSize = 12.sp
            )
            Slider(
                value = clip.photoEdit.fxIntensity,
                onValueChange = { vm.setPhotoEffectIntensity(clip.id, it) },
                valueRange = 0f..1f,
                colors = SliderDefaults.colors(thumbColor = ApexPalette.NeonCyan),
                modifier = Modifier.testTag("effects-photo-intensity")
            )
        }
        Text(
            "More photo tools",
            color = ApexPalette.NeonCyan,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .clickable {
                    vm.openPhotoEditPanel()
                    vm.closeFxPanel()
                }
                .padding(horizontal = 8.dp, vertical = 6.dp)
                .testTag("effects-open-photo-tools")
        )
    }
}

@Composable
private fun SmartGroupSection(state: EditorState, vm: EditorViewModel) {
    var message by remember { mutableStateOf<String?>(null) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 460.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            "Deterministic on-device tools — no generative tricks, " +
                "everything runs locally and free.",
            color = ApexPalette.TextTertiary,
            fontSize = 11.sp
        )
        EffectsSheetCatalog.smartEffects.forEach { entry ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(ApexPalette.BgElevated)
                    .border(1.dp, ApexPalette.BorderGlass, RoundedCornerShape(14.dp))
                    .clickable {
                        message = openSmartEffect(entry.destination, state, vm)
                    }
                    .semantics { contentDescription = entry.label }
                    .padding(14.dp)
                    .testTag("effects-smart-${entry.id}"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    smartIcon(entry.destination),
                    contentDescription = null,
                    tint = ApexPalette.NeonCyan,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(Modifier.size(12.dp))
                Column {
                    Text(
                        entry.label,
                        color = ApexPalette.TextPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        entry.description,
                        color = ApexPalette.TextSecondary,
                        fontSize = 11.sp
                    )
                }
            }
        }
        message?.let {
            Text(it, color = ApexPalette.TextSecondary, fontSize = 12.sp)
        }
    }
}

private fun smartIcon(destination: SmartEffectDestination): ImageVector = when (destination) {
    SmartEffectDestination.BACKGROUND_REMOVAL -> Icons.Default.ContentCut
    SmartEffectDestination.AUTO_CAPTIONS -> Icons.Default.Subtitles
    SmartEffectDestination.HD_ENHANCE -> Icons.Default.HighQuality
    SmartEffectDestination.BEAUTY -> Icons.Default.Face
}

/** Opens the real flow for [destination]; returns a message to show, if any. */
private fun openSmartEffect(
    destination: SmartEffectDestination,
    state: EditorState,
    vm: EditorViewModel
): String? = when (destination) {
    SmartEffectDestination.BACKGROUND_REMOVAL -> {
        vm.openBackgroundRemovalPanel()
        vm.closeFxPanel()
        null
    }
    SmartEffectDestination.AUTO_CAPTIONS -> {
        vm.openCaptionsPanel()
        vm.closeFxPanel()
        null
    }
    SmartEffectDestination.BEAUTY -> {
        // Beauty lives in the GPU filter panel's colour section (tab 2).
        vm.setGpuFilterSelectedTab(2)
        vm.openGpuFilterPanel()
        vm.closeFxPanel()
        null
    }
    SmartEffectDestination.HD_ENHANCE -> {
        val project = state.project
        val clip = project?.clips?.firstOrNull { it.id == state.selectedClipId }
            ?: project?.clips?.firstOrNull { it.trackIndex == 0 }
        val recipe = CleanHdRecipes.recipes.firstOrNull { it.hdUpscale }
        when {
            project == null -> "Open a project first"
            clip == null -> "Add a clip first"
            recipe == null -> "HD Enhance is unavailable"
            else -> vm.applyCleanHdRecipe(project.id, clip, recipe.id)
                ?: "HD Enhance applied — export will upscale low-res sources."
        }
    }
}
