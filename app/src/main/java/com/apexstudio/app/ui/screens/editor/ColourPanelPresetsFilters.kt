package com.apexstudio.app.ui.screens.editor

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apexstudio.app.data.filter.GpuColorProfileThumbnailGenerator
import com.apexstudio.app.data.filter.GpuColorProfiles
import com.apexstudio.app.data.filter.LutFilterEngine
import com.apexstudio.app.data.grading.GradingPalettes
import com.apexstudio.app.data.megapack.CcPack
import com.apexstudio.app.data.megapack.MegaCategory
import com.apexstudio.app.data.megapack.MegaPack
import com.apexstudio.app.data.packs.PackLoader
import com.apexstudio.app.data.template.CleanHdRecipes
import com.apexstudio.app.data.template.ProCleanRecipes
import com.apexstudio.app.presentation.state.EditorState
import com.apexstudio.app.presentation.viewmodel.EditorViewModel
import com.apexstudio.app.presentation.viewmodel.applyCleanHdRecipe
import com.apexstudio.app.presentation.viewmodel.applyGpuFilterProfilePreset
import com.apexstudio.app.presentation.viewmodel.applyManualLutFilter
import com.apexstudio.app.presentation.viewmodel.applyMegaPreset
import com.apexstudio.app.presentation.viewmodel.applyProCleanRecipe
import com.apexstudio.app.presentation.viewmodel.commitManualLutSettings
import com.apexstudio.app.presentation.viewmodel.resetLutGrading
import com.apexstudio.app.presentation.viewmodel.setFilterIntensity
import com.apexstudio.app.presentation.viewmodel.updateColourAdjustments
import com.apexstudio.app.ui.theme.EditorPalette as ApexPalette

/* Presets + Filters tabs of the colour panel (round-2). Tiles apply
 * immediately (tap = live preview/apply through the existing paths);
 * nothing here is locked or paywalled. */

/** Deterministic tile gradient from a preset id (no fake thumbnails). */
private fun tileGradient(seed: String): Brush {
    val hash = seed.hashCode()
    val hueA = ((hash and 0xFFFF) % 360).toFloat()
    val hueB = (hueA + 70f) % 360f
    return Brush.linearGradient(
        listOf(
            Color.hsl(hueA, 0.55f, 0.38f),
            Color.hsl(hueB, 0.60f, 0.22f)
        )
    )
}

@Composable
internal fun ColourPresetsTab(state: EditorState, vm: EditorViewModel) {
    val context = LocalContext.current
    var status by remember { mutableStateOf<String?>(null) }
    val project = state.project
    // Bound to the captured colour target clip so the presets tab grades the
    // same clip the rest of the Colour panel is grading (no mid-panel retarget).
    val targetClip = state.colourTargetClipId?.let { id ->
        project?.clips?.firstOrNull { it.id == id }
    } ?: project?.clips?.firstOrNull { it.id == state.selectedClipId }
        ?: project?.clips?.firstOrNull { it.trackIndex == 0 }

    // Clean HD one-tap recipes (existing engine; also arms HD Video).
    ColourSectionTitle("Clean HD")
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(CleanHdRecipes.recipes, key = { it.id }) { recipe ->
            PresetTile(
                name = recipe.label.removePrefix("Clean HD · "),
                subtitle = "Clean HD",
                seed = recipe.id,
                selected = targetClip?.projectVideoEffectId == recipe.effectId,
                testTag = "colour_preset_${recipe.id}"
            ) {
                status = if (project != null && targetClip != null) {
                    vm.applyCleanHdRecipe(project.id, targetClip, recipe.id)
                } else {
                    "Select a video clip first."
                }
            }
        }
    }
    Spacer(Modifier.height(12.dp))
    // Pro Clean colour-combo pack (merged #399): one-tap pro grades
    // through the same frozen-target apply as Clean HD.
    ColourSectionTitle("Pro Clean")
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(ProCleanRecipes.recipes, key = { it.id }) { recipe ->
            PresetTile(
                name = recipe.label.removePrefix("Pro Clean · "),
                subtitle = "Pro Clean",
                seed = recipe.id,
                selected = targetClip?.projectVideoEffectId == recipe.effectId,
                testTag = "colour_preset_${recipe.id}"
            ) {
                status = if (project != null && targetClip != null) {
                    vm.applyProCleanRecipe(project.id, targetClip, recipe.id)
                } else {
                    "Select a video clip first."
                }
            }
        }
    }

    Spacer(Modifier.height(12.dp))
    // Grading palettes: 120 real colour grades from grading-palettes.ts.
    // Tap applies the grade to the selected clip frame.
    ColourSectionTitle("Grading palettes (${GradingPalettes.ALL.size})")
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(GradingPalettes.ALL, key = { it.id }) { preset ->
            GradingPaletteTile(
                preset = preset,
                selected = false,
                testTag = "colour_grading_${preset.id}"
            ) {
                status = if (project != null && targetClip != null) {
                    vm.updateColourAdjustments { current ->
                        val p = preset.toVideoAdjustments()
                        // Merge the palette grade onto the existing
                        // adjustments instead of replacing the whole set,
                        // so split/HSL/area settings survive.
                        current.copy(
                            hdr = p.hdr,
                            brilliance = p.brilliance,
                            brightness = p.brightness,
                            contrast = p.contrast,
                            saturation = p.saturation,
                            exposure = p.exposure,
                            highlights = p.highlights,
                            shadows = p.shadows,
                            temperature = p.temperature,
                            tint = p.tint,
                            sharpness = p.sharpness,
                            fade = p.fade,
                            vignette = p.vignette,
                            grain = p.grain,
                            lightness = p.lightness,
                            whites = p.whites,
                            blacks = p.blacks,
                            hue = p.hue,
                            clarity = p.clarity,
                            denoise = p.denoise,
                            vibrance = p.vibrance
                        )
                    }
                    "Applied ${preset.name}."
                } else {
                    "Select a video clip first."
                }
            }
        }
    }
    Spacer(Modifier.height(12.dp))
    // Mega Pack colour grades: original 44 + Big CC Pack (84),
    // browsed by plain-language group so 128 looks stay findable.
    val ccs = remember { MegaPack.byCategory(MegaCategory.CCS) }
    ColourSectionTitle("Colour grades (${ccs.size})")
    val ccsByGroup = remember(ccs) { ccs.groupBy { CcPack.groupOf(it) } }
    CcPack.groupsIn(ccs).forEach { group ->
        val groupCcs = ccsByGroup[group].orEmpty()
        ColourSectionTitle("$group (${groupCcs.size})")
        groupCcs.chunked(4).forEach { row ->
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            row.forEach { preset ->
                Box(modifier = Modifier.weight(1f)) {
                    PresetTile(
                        name = preset.name,
                        subtitle = null,
                        seed = preset.id,
                        selected = false,
                        testTag = "colour_preset_${preset.id}"
                    ) {
                        status = vm.applyMegaPreset(preset) ?: "Applied ${preset.name}."
                    }
                }
            }
            repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
        }
        Spacer(Modifier.height(8.dp))
        }
    }

    // Brightness/adjust pack presets (the old Adjust Pack sheet).
    val packPresets = remember {
        runCatching { PackLoader.loadAdjustPresets(context) }.getOrDefault(emptyList())
    }
    if (packPresets.isNotEmpty()) {
        Spacer(Modifier.height(4.dp))
        ColourSectionTitle("Brightness pack (${packPresets.size})")
        packPresets.chunked(4).forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                row.forEach { preset ->
                    Box(modifier = Modifier.weight(1f)) {
                        PresetTile(
                            name = preset.name,
                            subtitle = preset.category,
                            seed = preset.id,
                            selected = false,
                            testTag = "colour_preset_${preset.id}"
                        ) {
                            val ui = AdjustPresetUi(
                                id = preset.id, name = preset.name,
                                category = preset.category,
                                brightness = preset.brightness,
                                contrast = preset.contrast,
                                saturation = preset.saturation,
                                highlights = preset.highlights,
                                shadows = preset.shadows,
                                warmth = preset.warmth, tint = preset.tint
                            )
                            vm.updateColourAdjustments { ui.toAdjustments(it) }
                            status = "Applied ${preset.name}."
                        }
                    }
                }
                repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
    status?.let {
        Spacer(Modifier.height(4.dp))
        Text(it, color = ApexPalette.NeonAmber, fontSize = 10.sp)
    }
}

@Composable
private fun ColourSectionTitle(title: String) {
    Text(
        title.uppercase(),
        color = ApexPalette.TextSecondary,
        fontSize = 9.sp,
        fontWeight = FontWeight.Bold
    )
    Spacer(Modifier.height(6.dp))
}

@Composable
private fun PresetTile(
    name: String,
    subtitle: String?,
    seed: String,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .width(76.dp)
            .clickable { onClick() }
            .testTag(testTag)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(tileGradient(seed))
                .border(
                    if (selected) 2.dp else 0.5.dp,
                    if (selected) ApexPalette.NeonCyan else ApexPalette.BorderGlass,
                    RoundedCornerShape(10.dp)
                )
        )
        Spacer(Modifier.height(3.dp))
        Text(
            name,
            color = if (selected) ApexPalette.NeonCyan else ApexPalette.TextPrimary,
            fontSize = 9.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2
        )
        if (subtitle != null) {
            Text(subtitle, color = ApexPalette.TextTertiary, fontSize = 8.sp, maxLines = 1)
        }
    }
}

@Composable
private fun GradingPaletteTile(
    preset: com.apexstudio.app.data.grading.GradingPalette,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .width(76.dp)
            .clickable { onClick() }
            .testTag(testTag)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(
                    Brush.linearGradient(
                        preset.palette.mapNotNull { runCatching { Color(android.graphics.Color.parseColor(it)) }.getOrNull() }
                            .ifEmpty { listOf(ApexPalette.BgElevated) }
                    )
                )
                .border(
                    if (selected) 2.dp else 0.5.dp,
                    if (selected) ApexPalette.NeonCyan else ApexPalette.BorderGlass,
                    RoundedCornerShape(10.dp)
                )
        )
        Spacer(Modifier.height(3.dp))
        Text(
            preset.name,
            color = if (selected) ApexPalette.NeonCyan else ApexPalette.TextPrimary,
            fontSize = 9.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2
        )
        Text(preset.category, color = ApexPalette.TextTertiary, fontSize = 8.sp, maxLines = 1)
    }
}

/* ---------------- Filters tab ---------------- */

@Composable
internal fun ColourFiltersTab(
    state: EditorState,
    vm: EditorViewModel,
    filterEngine: LutFilterEngine
) {
    val manifest = remember(filterEngine) { filterEngine.manifest }
    var category by remember { mutableStateOf<String?>(null) }
    val visible = remember(manifest, category) {
        if (category == null) manifest.filters
        else manifest.filters.filter { it.category.equals(category, ignoreCase = true) }
    }

    // One-tap looks show the user's actual clip frame with the look
    // applied (Prince, 11 Dec 2026) — same thumbnail pipeline as the
    // Filters grid below, not plain gradients.
    val profiles = remember { GpuColorProfiles.ALL_WITH_DOWNLOADED }
    val unfilteredSample = state.filterThumbnails[null]
    var profileThumbs by remember { mutableStateOf<Map<String, ImageBitmap>>(emptyMap()) }
    LaunchedEffect(unfilteredSample, profiles) {
        profileThumbs = if (unfilteredSample == null) emptyMap()
        else GpuColorProfileThumbnailGenerator.generate(
            unfilteredSample.asAndroidBitmap(), profiles
        )
    }
    ColourSectionTitle("One-tap looks")
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(profiles, key = { it.id }) { profile ->
            Column(
                modifier = Modifier
                    .width(76.dp)
                    .clickable { vm.applyGpuFilterProfilePreset(profile.id) }
                    .testTag("colour_filter_${profile.id}")
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            Brush.linearGradient(
                                profile.gradientColors.map { Color(it) }
                                    .ifEmpty { listOf(ApexPalette.BgElevated) }
                            )
                        )
                        .border(
                            0.5.dp, ApexPalette.BorderGlass, RoundedCornerShape(10.dp)
                        )
                ) {
                    profileThumbs[profile.id]?.let { thumb ->
                        Image(
                            bitmap = thumb,
                            contentDescription = profile.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxWidth().height(52.dp)
                                .clip(RoundedCornerShape(10.dp))
                        )
                    }
                }
                Spacer(Modifier.height(3.dp))
                Text(
                    profile.name,
                    color = ApexPalette.TextPrimary,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2
                )
                Text(profile.category, color = ApexPalette.TextTertiary, fontSize = 8.sp)
            }
        }
    }

    Spacer(Modifier.height(12.dp))
    ColourSectionTitle("Filters (${visible.size})")
    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        item {
            ColourChip("All", category == null) { category = null }
        }
        items(manifest.categories, key = { it.id }) { cat ->
            ColourChip(cat.name, category == cat.name) { category = cat.name }
        }
    }
    Spacer(Modifier.height(8.dp))

    // Original + LUT looks with real frame thumbnails when generated.
    val tiles: List<Pair<String?, String>> =
        listOf<Pair<String?, String>>(null to "Original") +
            visible.map { it.id to it.name }
    tiles.chunked(4).forEach { row ->
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            row.forEach { (id, name) ->
                Box(modifier = Modifier.weight(1f)) {
                    FilterTile(
                        name = name,
                        thumbnail = state.filterThumbnails[id],
                        seed = id ?: "original",
                        selected = state.activeFilterId == id,
                        testTag = "colour_lut_${id ?: "original"}"
                    ) { vm.applyManualLutFilter(id) }
                }
            }
            repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
        }
        Spacer(Modifier.height(8.dp))
    }
    if (state.filterThumbnailsLoading) {
        Text(
            "Building filter previews from your clip…",
            color = ApexPalette.TextTertiary, fontSize = 9.sp
        )
        Spacer(Modifier.height(6.dp))
    }
    ColourToolSlider(
        label = "Filter intensity",
        valueText = "%.0f%%".format(state.filterIntensity * 100),
        value = state.filterIntensity,
        range = 0f..1f,
        onChange = { v ->
            vm.setFilterIntensity(v)
            vm.commitManualLutSettings()
        },
        onReset = { vm.resetLutGrading() }
    )
}

@Composable
private fun FilterTile(
    name: String,
    thumbnail: ImageBitmap?,
    seed: String,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .testTag(testTag)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(tileGradient(seed))
                .border(
                    if (selected) 2.dp else 0.5.dp,
                    if (selected) ApexPalette.NeonCyan else ApexPalette.BorderGlass,
                    RoundedCornerShape(10.dp)
                )
        ) {
            if (thumbnail != null) {
                Image(
                    bitmap = thumbnail,
                    contentDescription = name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .clip(RoundedCornerShape(10.dp))
                )
            }
        }
        Spacer(Modifier.height(3.dp))
        Text(
            name,
            color = if (selected) ApexPalette.NeonCyan else ApexPalette.TextPrimary,
            fontSize = 9.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2
        )
    }
}
