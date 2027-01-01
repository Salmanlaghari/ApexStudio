package com.apexstudio.app.ui.screens.editor

import android.content.Context
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apexstudio.app.data.effect.WorkspaceFilterThumbnailGenerator
import com.apexstudio.app.domain.model.EffectStack
import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.domain.model.WorkspaceEffect
import com.apexstudio.app.domain.model.WorkspaceEffectPresets
import com.apexstudio.app.ui.theme.EditorPalette
import kotlin.math.roundToInt

/**
 * Studio pages from the Play promo screenshots, made real and managed
 * INSIDE the existing editor (tabs in the effect workspace). The editor
 * structure, timeline and tap-to-edit are untouched.
 *
 * Every control edits the host's effect-stack draft, which the host feeds
 * to the live preview immediately; Apply commits through the same
 * boundary as "Effects on this clip", and the shared GL renderer makes
 * export match preview. "Smart Effects" are deterministic classical
 * processing (soft-focus grade, radial focus blur, lighting grade) —
 * honestly not called AI, no generative anything.
 */
internal data class StudioEffectChoice(
    val id: String,
    val badge: String?,
    val blurb: String,
    val swatch: Long
)

internal object StudioEffectsCatalog {
    val featured: List<StudioEffectChoice> = listOf(
        StudioEffectChoice(WorkspaceEffectPresets.NEON_GLOW, "Popular", "Neon kinare aur bright glow", 0xFF22D3EE),
        StudioEffectChoice(WorkspaceEffectPresets.CINEMATIC_FILM, null, "Film wala teal-orange look + grain", 0xFF2E7D8A),
        StudioEffectChoice(WorkspaceEffectPresets.SOFT_BOKEH, null, "Soft blurred roshni, dreamy background", 0xFFF3C6D3),
        StudioEffectChoice(WorkspaceEffectPresets.CYBERPUNK_GLOW, null, "Magenta-cyan neon sheher look", 0xFFD946EF),
        StudioEffectChoice(WorkspaceEffectPresets.SMOKE_FOG, null, "Chalti hui dhund, neeche zyada", 0xFF9AA3AD),
        StudioEffectChoice(
            WorkspaceEffectPresets.DASH_MAGNIFIER, "NEW",
            "Animated dashed lens — andar zoom, bahar blur", 0xFF7C3AED
        )
    )
    val smart: List<StudioEffectChoice> = listOf(
        StudioEffectChoice(WorkspaceEffectPresets.PORTRAIT_ENHANCE, "NEW", "Soft skin-friendly smoothing + halki roshni", 0xFFF0C9AB),
        StudioEffectChoice(
            WorkspaceEffectPresets.BACKGROUND_BLUR, "NEW",
            "Centre sharp rehta hai, kinare soft blur (focus blur)", 0xFF7FB2D9
        ),
        StudioEffectChoice(WorkspaceEffectPresets.DRAMATIC_LIGHTING, "HOT", "Zor daar contrast aur dark kinare", 0xFFFFB020)
    )
    val filters: List<StudioEffectChoice> = listOf(
        StudioEffectChoice(WorkspaceEffectPresets.CINEMATIC_NOIR, null, "Black-and-white film, hard contrast", 0xFF3A3A42),
        StudioEffectChoice("filter_natural_look", null, "Asal rang, halka sa lift", 0xFFE8DCC8),
        StudioEffectChoice("filter_vivid_look", null, "Zinda, gehre rang", 0xFFFF7A1A),
        StudioEffectChoice(WorkspaceEffectPresets.RETRO_35MM, null, "Purani film, faded garam rang + grain", 0xFFC99A5B),
        StudioEffectChoice(WorkspaceEffectPresets.DREAMY_GLOW, null, "Soft pastel glow", 0xFFF3C6D3),
        StudioEffectChoice(WorkspaceEffectPresets.COOL_BLUE, null, "Thanda neela saaf look", 0xFF7FB2D9)
    )
    val studioIds: Set<String> = (featured + smart).map { it.id }.toSet()
    // Dash Magnifier has its own four manual controls; the global
    // Intensity/Bloom/Grain/Temperature block must not rewrite it.
    val adjustableIds: Set<String> = studioIds - WorkspaceEffectPresets.DASH_MAGNIFIER
    val filterIds: Set<String> = filters.map { it.id }.toSet()
}

private fun MediaClip.effectiveTrimEndMs(): Long =
    if (trimEndMs == Long.MAX_VALUE) durationMs else trimEndMs

/** Add or enable [id] in the draft with the given manual settings. */
private fun List<WorkspaceEffect>.withStudioEffectOn(
    clip: MediaClip,
    id: String,
    intensity: Float,
    bloom: Float,
    grain: Float,
    temperature: Float
): List<WorkspaceEffect>? {
    val existing = indexOfFirst { it.id == id }
    if (existing >= 0) {
        return mapIndexed { index, effect ->
            if (index == existing) {
                effect.copy(
                    enabled = true,
                    intensity = intensity,
                    bloom = bloom,
                    grain = grain,
                    temperature = temperature
                )
            } else {
                effect
            }
        }
    }
    val added = EffectStack.added(
        this, id, clip.trimStartMs, clip.effectiveTrimEndMs(), durationMs = clip.durationMs
    )
    if (added == this) return null
    return added.map { effect ->
        if (effect.id == id) {
            effect.copy(
                intensity = intensity,
                bloom = bloom,
                grain = grain,
                temperature = temperature
            )
        } else {
            effect
        }
    }
}

private fun List<WorkspaceEffect>.withStudioEffectOff(id: String): List<WorkspaceEffect> =
    map { effect -> if (effect.id == id) effect.copy(enabled = false) else effect }

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun FeaturedEffectsPanel(
    originalClip: MediaClip,
    draft: List<WorkspaceEffect>,
    onDraftChange: (List<WorkspaceEffect>) -> Unit,
    onApply: () -> Boolean,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
    // Playhead in this clip's source clock; a new Dash Magnifier segment
    // lands there (a few seconds, trimmable), never forced full-clip.
    playheadSourceMs: () -> Long = { originalClip.trimStartMs }
) {
    val context = LocalContext.current
    var query by remember(originalClip.id) { mutableStateOf("") }
    var message by remember(originalClip.id) { mutableStateOf<String?>(null) }
    // Real look thumbnails for the Featured + Smart rows (CPU mirror of the
    // shared shader on a bundled sample). Falls back to swatches if a device
    // cannot render them, never to a crash.
    var studioThumbs by remember { mutableStateOf<Map<String, ImageBitmap>>(emptyMap()) }
    LaunchedEffect(Unit) {
        studioThumbs = runCatching {
            WorkspaceFilterThumbnailGenerator.generate(
                context = context,
                source = null,
                presetIds = (StudioEffectsCatalog.featured + StudioEffectsCatalog.smart).map { it.id }
            )
        }.getOrDefault(emptyMap())
    }
    val firstStudio = draft.firstOrNull { it.id in StudioEffectsCatalog.adjustableIds && it.enabled }
    var intensity by remember(originalClip.id) {
        mutableFloatStateOf(firstStudio?.intensity ?: 0.60f)
    }
    var bloom by remember(originalClip.id) { mutableFloatStateOf(firstStudio?.bloom ?: 0.35f) }
    var grain by remember(originalClip.id) { mutableFloatStateOf(firstStudio?.grain ?: 0.18f) }
    var temperature by remember(originalClip.id) {
        mutableFloatStateOf(firstStudio?.temperature ?: 0.24f)
    }
    var savedPresets by remember(originalClip.id) {
        mutableStateOf(StudioPresetStore.load(context))
    }

    // Screenshot design mein ADJUSTMENTS ek hi global block hai: sliders
    // tamam enabled studio effects par ek saath lagte hain (per-effect
    // alag values jaan boojh kar nahi — panel ka design hi global hai).
    fun applyAdjustments(
        nextIntensity: Float = intensity,
        nextBloom: Float = bloom,
        nextGrain: Float = grain,
        nextTemperature: Float = temperature
    ) {
        if (draft.none { it.id in StudioEffectsCatalog.adjustableIds && it.enabled }) return
        onDraftChange(
            draft.map { effect ->
                if (effect.id in StudioEffectsCatalog.adjustableIds && effect.enabled) {
                    effect.copy(
                        intensity = nextIntensity,
                        bloom = nextBloom,
                        grain = nextGrain,
                        temperature = nextTemperature
                    )
                } else {
                    effect
                }
            }
        )
    }

    fun toggle(choice: StudioEffectChoice, on: Boolean) {
        if (!on) {
            onDraftChange(draft.withStudioEffectOff(choice.id))
            return
        }
        if (choice.id == WorkspaceEffectPresets.DASH_MAGNIFIER) {
            // Segment at the playhead (manual duration via lane trim),
            // with the centred-lens defaults the sliders below edit.
            val existing = draft.indexOfFirst { it.id == choice.id }
            if (existing >= 0) {
                onDraftChange(draft.mapIndexed { index, effect ->
                    if (index == existing) effect.copy(enabled = true) else effect
                })
            } else if (draft.size >= EffectStack.MAX_EFFECTS_PER_CLIP) {
                message = "Is clip par ${EffectStack.MAX_EFFECTS_PER_CLIP} effects poore hain. " +
                    "'On this clip' se ek hatao."
            } else {
                message = null
                onDraftChange(
                    draft + com.apexstudio.app.domain.model.DashMagnifier
                        .newEffectAtPlayhead(originalClip, playheadSourceMs())
                )
            }
            return
        }
        val next = draft.withStudioEffectOn(
            originalClip, choice.id, intensity, bloom, grain, temperature
        )
        if (next == null) {
            message = "Is clip par ${EffectStack.MAX_EFFECTS_PER_CLIP} effects poore hain. " +
                "'On this clip' se ek hatao."
        } else {
            message = null
            onDraftChange(next)
        }
    }

    Column(
        modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 4.dp, vertical = 4.dp)
            .testTag("featured-effects-panel"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Search effects…", fontSize = 12.sp) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("studio-search")
        )

        val visibleFeatured = StudioEffectsCatalog.featured.filter {
            query.isBlank() || WorkspaceEffectPresets.label(it.id)
                .contains(query, ignoreCase = true) || it.blurb.contains(query, ignoreCase = true)
        }
        val visibleSmart = StudioEffectsCatalog.smart.filter {
            query.isBlank() || WorkspaceEffectPresets.label(it.id)
                .contains(query, ignoreCase = true) || it.blurb.contains(query, ignoreCase = true)
        }
        if (visibleFeatured.isNotEmpty()) {
            Text("Featured 🔥", color = EditorPalette.TextPrimary,
                fontWeight = FontWeight.Bold, fontSize = 14.sp)
            visibleFeatured.forEach { choice ->
                StudioEffectRow(choice, draft, studioThumbs[choice.id]) { on -> toggle(choice, on) }
            }
        }
        if (visibleSmart.isNotEmpty()) {
            Text("Smart Effects", color = EditorPalette.TextPrimary,
                fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Text(
                "Asal on-device processing hai — koi fake AI nahi.",
                color = EditorPalette.TextSecondary, fontSize = 10.sp
            )
            visibleSmart.forEach { choice ->
                StudioEffectRow(choice, draft, studioThumbs[choice.id]) { on -> toggle(choice, on) }
            }
        }
        if (visibleFeatured.isEmpty() && visibleSmart.isEmpty()) {
            Text("Koi effect nahi mila.", color = EditorPalette.TextSecondary, fontSize = 12.sp)
        }

        val dashEffect = draft.firstOrNull {
            it.id == WorkspaceEffectPresets.DASH_MAGNIFIER && it.enabled
        }
        if (dashEffect != null) {
            Text("Dash Magnifier — Adjust", color = EditorPalette.TextPrimary,
                fontWeight = FontWeight.Bold, fontSize = 13.sp)
            Text(
                "Segment playhead par bana hai; Apply ke baad timeline ki " +
                    "purple patti se trim/move karo, tap karke yahi controls khulenge.",
                color = EditorPalette.TextSecondary, fontSize = 10.sp
            )
            DashMagnifierSliders(
                effect = dashEffect,
                onEffectChange = { next ->
                    onDraftChange(draft.map { effect ->
                        if (effect.id == WorkspaceEffectPresets.DASH_MAGNIFIER) next else effect
                    })
                }
            )
        }

        Text("ADJUSTMENTS", color = EditorPalette.TextPrimary,
            fontWeight = FontWeight.Bold, fontSize = 13.sp)
        StudioSlider("Intensity", intensity, 0f..1f, "${(intensity * 100).roundToInt()}%",
            "studio-slider-intensity") {
            intensity = it; applyAdjustments(nextIntensity = it)
        }
        StudioSlider("Bloom", bloom, 0f..1f, "${(bloom * 100).roundToInt()}%",
            "studio-slider-bloom") {
            bloom = it; applyAdjustments(nextBloom = it)
        }
        StudioSlider("Grain", grain, 0f..1f, "${(grain * 100).roundToInt()}%",
            "studio-slider-grain") {
            grain = it; applyAdjustments(nextGrain = it)
        }
        val tempLabel = when {
            temperature > 0.02f -> "+${(temperature * 50).roundToInt()} Warm"
            temperature < -0.02f -> "${(temperature * 50).roundToInt()} Cool"
            else -> "Neutral"
        }
        StudioSlider("Temperature", temperature, -1f..1f, tempLabel,
            "studio-slider-temperature") {
            temperature = it; applyAdjustments(nextTemperature = it)
        }
        Text(
            "Sliders on effects par live lagte hain. Koi effect on na ho to " +
                "aglay on honay walay effect par yahi setting lagegi.",
            color = EditorPalette.TextSecondary, fontSize = 10.sp
        )

        if (savedPresets.isNotEmpty()) {
            Text("My Presets (tap = lagao, daba kar rakho = delete)",
                color = EditorPalette.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                savedPresets.forEach { preset ->
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .background(EditorPalette.BgElevated)
                            .border(1.dp, EditorPalette.NeonCyan, RoundedCornerShape(16.dp))
                            .combinedClickable(
                                onClick = {
                                    var next = draft.filter {
                                        it.id !in StudioEffectsCatalog.adjustableIds
                                    }
                                    var failed = false
                                    for (row in preset.rows) {
                                        val applied = next.withStudioEffectOn(
                                            originalClip, row.id, row.intensity,
                                            row.bloom, row.grain, row.temperature
                                        )
                                        if (applied == null) {
                                            failed = true
                                        } else {
                                            next = applied
                                        }
                                    }
                                    onDraftChange(next)
                                    message = if (failed) {
                                        "Preset laga, lekin kuch effects ki jagah nahi thi."
                                    } else {
                                        "${preset.name} lag gaya. Apply dabao."
                                    }
                                },
                                onLongClick = {
                                    StudioPresetStore.delete(context, preset.name)
                                    savedPresets = StudioPresetStore.load(context)
                                    message = "${preset.name} delete ho gaya."
                                }
                            )
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                            .testTag("studio-preset-${preset.name}")
                    ) {
                        Text(preset.name, color = EditorPalette.TextPrimary, fontSize = 12.sp)
                    }
                }
            }
        }

        message?.let {
            Text(it, color = EditorPalette.NeonCyan, fontSize = 11.sp)
        }

        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(
                onClick = {
                    onDraftChange(draft.filter { it.id !in StudioEffectsCatalog.adjustableIds })
                    message = "Studio effects reset ho gaye."
                },
                modifier = Modifier.testTag("studio-reset")
            ) { Text("Reset", fontSize = 12.sp) }
            CompareHoldButton(draft = draft, onDraftChange = onDraftChange)
            OutlinedButton(
                onClick = {
                    val rows = draft.filter {
                        it.id in StudioEffectsCatalog.adjustableIds && it.enabled
                    }
                    if (rows.isEmpty()) {
                        message = "Pehle koi effect on karo, phir preset save hoga."
                    } else {
                        val name = StudioPresetStore.save(context, rows)
                        savedPresets = StudioPresetStore.load(context)
                        message = "$name save ho gaya."
                    }
                },
                modifier = Modifier.testTag("studio-save-preset")
            ) { Text("Save as Preset", fontSize = 12.sp) }
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onCancel) { Text("Cancel") }
            Spacer(Modifier.weight(1f))
            Button(
                onClick = { onApply() },
                modifier = Modifier.heightIn(min = 44.dp).testTag("studio-apply")
            ) { Text("Apply Effect") }
        }
    }
}

@Composable
private fun StudioEffectRow(
    choice: StudioEffectChoice,
    draft: List<WorkspaceEffect>,
    sampleImage: ImageBitmap? = null,
    onToggle: (Boolean) -> Unit
) {
    val isOn = draft.any { it.id == choice.id && it.enabled }
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(EditorPalette.BgSurface)
            .border(
                1.dp,
                if (isOn) EditorPalette.NeonCyan else EditorPalette.BgElevated,
                RoundedCornerShape(12.dp)
            )
            .clickable { onToggle(!isOn) }
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (sampleImage != null) {
            Image(
                bitmap = sampleImage,
                contentDescription = "${WorkspaceEffectPresets.label(choice.id)} sample preview",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .testTag("studio-thumb-${choice.id}")
            )
        } else if (choice.id == WorkspaceEffectPresets.DASH_MAGNIFIER) {
            DashMagnifierThumbnail(Modifier.size(36.dp))
        } else {
            Box(
                Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(Color(choice.swatch), EditorPalette.NeonPurple)
                        )
                    )
            )
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    WorkspaceEffectPresets.label(choice.id),
                    color = EditorPalette.TextPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp
                )
                choice.badge?.let { badge ->
                    Spacer(Modifier.width(6.dp))
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(EditorPalette.NeonCyan)
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(badge, color = Color.Black, fontSize = 9.sp,
                            fontWeight = FontWeight.Bold)
                    }
                }
            }
            Text(choice.blurb, color = EditorPalette.TextSecondary, fontSize = 11.sp)
        }
        Switch(
            checked = isOn,
            onCheckedChange = onToggle,
            modifier = Modifier.testTag("studio-toggle-${choice.id}")
        )
    }
}

@Composable
private fun StudioSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    valueLabel: String,
    testTag: String,
    onChange: (Float) -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = EditorPalette.TextSecondary, fontSize = 12.sp,
            modifier = Modifier.width(92.dp))
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            modifier = Modifier.weight(1f).testTag(testTag)
        )
        Text(valueLabel, color = EditorPalette.NeonCyan, fontSize = 12.sp,
            modifier = Modifier.width(64.dp))
    }
}

/** Press-and-hold Before/After: studio rows off while held, restored on release. */
@Composable
private fun CompareHoldButton(
    draft: List<WorkspaceEffect>,
    onDraftChange: (List<WorkspaceEffect>) -> Unit
) {
    var holding by remember { mutableStateOf(false) }
    val latestDraft by androidx.compose.runtime.rememberUpdatedState(draft)
    val latestOnDraftChange by androidx.compose.runtime.rememberUpdatedState(onDraftChange)
    Box(
        Modifier
            .clip(RoundedCornerShape(20.dp))
            .background(if (holding) EditorPalette.NeonCyan else EditorPalette.BgElevated)
            .border(1.dp, EditorPalette.NeonCyan, RoundedCornerShape(20.dp))
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = {
                        val before = latestDraft
                        holding = true
                        latestOnDraftChange(
                            latestDraft.map { effect ->
                                if (effect.id in StudioEffectsCatalog.adjustableIds) {
                                    effect.copy(enabled = false)
                                } else {
                                    effect
                                }
                            }
                        )
                        try {
                            tryAwaitRelease()
                        } finally {
                            holding = false
                            latestOnDraftChange(before)
                        }
                    }
                )
            }
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .testTag("studio-compare")
    ) {
        Text(
            if (holding) "Before (original)" else "Compare — daba kar rakho",
            color = if (holding) Color.Black else EditorPalette.TextPrimary,
            fontSize = 12.sp
        )
    }
}

@Composable
internal fun FiltersCollectionPanel(
    originalClip: MediaClip,
    draft: List<WorkspaceEffect>,
    onDraftChange: (List<WorkspaceEffect>) -> Unit,
    onApply: () -> Boolean,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    var message by remember(originalClip.id) { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    var filterThumbs by remember { mutableStateOf<Map<String, ImageBitmap>>(emptyMap()) }
    LaunchedEffect(Unit) {
        filterThumbs = runCatching {
            WorkspaceFilterThumbnailGenerator.generate(
                context = context,
                source = null,
                presetIds = StudioEffectsCatalog.filters.map { it.id }
            )
        }.getOrDefault(emptyMap())
    }
    val selected = draft.firstOrNull {
        it.id in StudioEffectsCatalog.filterIds && it.enabled
    }
    var intensity by remember(originalClip.id) {
        mutableFloatStateOf(selected?.intensity ?: 0.65f)
    }

    fun select(choice: StudioEffectChoice) {
        if (selected?.id == choice.id) {
            onDraftChange(draft.withStudioEffectOff(choice.id))
            message = null
            return
        }
        val cleared = draft.map { effect ->
            if (effect.id in StudioEffectsCatalog.filterIds) {
                effect.copy(enabled = false)
            } else {
                effect
            }
        }
        val next = cleared.withStudioEffectOn(originalClip, choice.id, intensity, 0f, 0f, 0f)
        if (next == null) {
            message = "Is clip par effects poore hain. 'On this clip' se ek hatao."
        } else {
            message = null
            onDraftChange(next)
        }
    }

    Column(
        modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 4.dp, vertical = 4.dp)
            .testTag("filters-collection-panel"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(
                    Brush.horizontalGradient(
                        listOf(EditorPalette.NeonCyan, EditorPalette.NeonPurple)
                    )
                )
                .padding(14.dp)
        ) {
            Column {
                Text("✨ NEW: Filters Collection", color = Color.White,
                    fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Text(
                    "Cinematic Noir, Retro 35mm, Dreamy Glow aur zyada — " +
                        "tap karo, preview live hai, export mein bhi yahi lagega.",
                    color = Color.White, fontSize = 11.sp
                )
            }
        }
        Text("Filters", color = EditorPalette.TextPrimary,
            fontWeight = FontWeight.Bold, fontSize = 14.sp)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(StudioEffectsCatalog.filters) { choice ->
                val isSelected = selected?.id == choice.id
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .width(92.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(EditorPalette.BgSurface)
                        .border(
                            if (isSelected) 2.dp else 1.dp,
                            if (isSelected) EditorPalette.NeonCyan else EditorPalette.BgElevated,
                            RoundedCornerShape(12.dp)
                        )
                        .clickable { select(choice) }
                        .padding(8.dp)
                        .testTag("filter-card-${choice.id}")
                ) {
                    val sample = filterThumbs[choice.id]
                    if (sample != null) {
                        Image(
                            bitmap = sample,
                            contentDescription = "${WorkspaceEffectPresets.label(choice.id)} sample preview",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(64.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .testTag("filter-card-sample-${choice.id}")
                        )
                    } else {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(64.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .background(
                                    Brush.linearGradient(
                                        listOf(Color(choice.swatch), EditorPalette.BgDeep)
                                    )
                                )
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        WorkspaceEffectPresets.label(choice.id),
                        color = if (isSelected) EditorPalette.NeonCyan
                        else EditorPalette.TextPrimary,
                        fontSize = 12.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                        maxLines = 1
                    )
                    Text(
                        if (isSelected) "✓ Lag gaya" else choice.blurb,
                        color = EditorPalette.TextSecondary,
                        fontSize = 9.sp,
                        maxLines = 2
                    )
                }
            }
        }
        StudioSlider(
            "Intensity", intensity, 0f..1f, "${(intensity * 100).roundToInt()}%",
            "filter-slider-intensity"
        ) { value ->
            intensity = value
            val current = selected ?: return@StudioSlider
            onDraftChange(
                draft.map { effect ->
                    if (effect.id == current.id) effect.copy(intensity = value) else effect
                }
            )
        }
        Text(
            "Before/After: filter card dobara tap karo to original nazar aayega.",
            color = EditorPalette.TextSecondary, fontSize = 10.sp
        )
        message?.let { Text(it, color = EditorPalette.NeonCyan, fontSize = 11.sp) }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onCancel) { Text("Cancel") }
            Spacer(Modifier.weight(1f))
            Button(
                onClick = { onApply() },
                modifier = Modifier.heightIn(min = 44.dp).testTag("filter-apply")
            ) { Text("Apply Filter") }
        }
    }
}

/** Saved studio combos in SharedPreferences; plain text rows, no fake cloud. */
internal object StudioPresetStore {
    private const val PREFS = "studio_effect_presets"
    private const val KEY = "presets_v1"

    data class Row(
        val id: String,
        val intensity: Float,
        val bloom: Float,
        val grain: Float,
        val temperature: Float
    )

    data class Preset(val name: String, val rows: List<Row>)

    fun load(context: Context): List<Preset> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY, null) ?: return emptyList()
        return raw.lineSequence().mapNotNull { line ->
            val parts = line.split("|")
            if (parts.size < 2) return@mapNotNull null
            val rows = parts.drop(1).mapNotNull { chunk ->
                val fields = chunk.split(",")
                if (fields.size != 5) return@mapNotNull null
                val numbers = fields.drop(1).map { it.toFloatOrNull() }
                if (numbers.any { it == null }) return@mapNotNull null
                Row(fields[0], numbers[0]!!, numbers[1]!!, numbers[2]!!, numbers[3]!!)
            }
            if (rows.isEmpty()) null else Preset(parts[0], rows)
        }.toList()
    }

    fun save(context: Context, effects: List<WorkspaceEffect>): String {
        val existing = load(context)
        var number = existing.size + 1
        while (existing.any { it.name == "My Preset $number" }) number++
        val name = "My Preset $number"
        val rows = effects.map {
            Row(it.id, it.intensity, it.bloom, it.grain, it.temperature)
        }
        write(context, existing + Preset(name, rows))
        return name
    }

    fun delete(context: Context, name: String) {
        write(context, load(context).filter { it.name != name })
    }

    private fun write(context: Context, presets: List<Preset>) {
        val raw = presets.joinToString("\n") { preset ->
            preset.name + "|" + preset.rows.joinToString("|") { row ->
                "${row.id},${row.intensity},${row.bloom},${row.grain},${row.temperature}"
            }
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY, raw).apply()
    }
}
