package com.apexstudio.app.ui.screens.editor

import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apexstudio.app.data.effect.WorkspaceFilterThumbnailGenerator
import com.apexstudio.app.domain.model.ClipCategoryIsolation
import com.apexstudio.app.domain.model.EffectStack
import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.domain.model.WorkspaceEffect
import com.apexstudio.app.domain.model.WorkspaceEffectPresets
import com.apexstudio.app.ui.theme.EditorPalette
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/**
 * Compact per-clip Effects grid, shown as a bottom sheet anchored to the
 * bottom of the preview pane. It never covers the timeline or the dock
 * because it is rendered inside the preview column and capped to the
 * preview height (see [effectsSheetMaxHeightDp]).
 *
 * Layout, top to bottom:
 *  - "Effects" header with a close (cancel) button.
 *  - A "None" row first — clearing every workspace effect for THIS clip.
 *  - A scrollable grid of every [EffectStack.catalog] entry. Each id maps
 *    to a real shader in [com.apexstudio.app.data.effect.WorkspaceEffectGlEffect]
 *    (kind >= 0), so the same pixels render in preview and export. Tiles
 *    show a session-cached thumbnail (generated once off the UI thread via
 *    [WorkspaceFilterThumbnailGenerator]) and the effect name.
 *  - A live intensity slider for the selected effect.
 *  - Cancel (discard draft, restore the original clip's effects) and a
 *    premium purple Confirm that persists the draft via the single apply
 *    boundary [com.apexstudio.app.presentation.viewmodel.applyWorkspaceEffects].
 *
 * Per-clip isolation: the draft starts from [originalClip] and confirm
 * writes through [ClipCategoryIsolation.writeEffects], so other clips and
 * other effect categories (colour / filter / animation) are untouched.
 */
private val EffectsSheetMaxHeightDp = 380.dp
private val EffectsSheetMinHeightDp = 220.dp

/** Height the sheet may occupy so the preview above stays visible and the
 *  timeline/dock below are never covered. Hosted inside the preview column,
 *  so this is also clamped to the pane by the caller. */
internal fun effectsSheetMaxHeightDp(previewHeightDp: Float): Float =
    (previewHeightDp * 0.92f).coerceIn(EffectsSheetMinHeightDp.value, EffectsSheetMaxHeightDp.value)

@Composable
fun EffectsBottomSheet(
    originalClip: MediaClip,
    onConfirm: (MediaClip) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // ---- Draft: only the selected clip's workspace effects ----
    var draft by remember(originalClip.id) {
        mutableStateOf<List<WorkspaceEffect>>(
            originalClip.workspaceEffects.toList()
        )
    }
    var selectedEffectId by remember(originalClip.id) { mutableStateOf<String?>(null) }
    var intensity by remember(originalClip.id) {
        mutableFloatStateOf(1f)
    }
    var message by remember(originalClip.id) { mutableStateOf<String?>(null) }
    var thumbnails by remember { mutableStateOf<Map<String, ImageBitmap>>(emptyMap()) }
    var generating by remember { mutableStateOf(false) }

    // One-off thumbnail render for the whole catalogue, cached on the map.
    LaunchedEffect(originalClip.id) {
        if (generating) return@LaunchedEffect
        generating = true
        scope.launch {
            try {
                val rendered = withContext(Dispatchers.Default) {
                    WorkspaceFilterThumbnailGenerator.generate(
                        context = context,
                        source = null,
                        presetIds = EffectStack.catalog.map { it.id },
                        strength = 1f
                    )
                }
                withContext(Dispatchers.Main) {
                    thumbnails = rendered
                    generating = false
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                withContext(Dispatchers.Main) { generating = false }
            }
        }
    }

    fun pickEffect(id: String?) {
        message = null
        if (id == null) {
            // None: clear every workspace effect on this clip only.
            draft = emptyList()
            selectedEffectId = null
            intensity = 1f
            return
        }
        val index = draft.indexOfFirst { it.id == id }
        // Re-selecting an existing row shows/uses its stored intensity.
        // A BRAND-NEW effect defaults to full strength (1f), never a stale
        // slider value from a previously selected effect.
        val newEffect = index < 0
        val baseIntensity = if (newEffect) 1f else draft[index].intensity
        val clamped = baseIntensity.coerceIn(0f, 1f)
        intensity = clamped
        selectedEffectId = id
        draft = if (index >= 0) {
            draft.mapIndexed { i, e -> if (i == index) e.copy(enabled = true, intensity = clamped) else e }
        } else {
            // New row spans the clip's trimmed range, clamped to the source.
            val startMs = originalClip.trimStartMs
            val endMs = originalClip.trimEndMs.takeIf { it != Long.MAX_VALUE && it > 0L }
                ?: originalClip.durationMs
            val next = EffectStack.added(
                draft, id, startMs, endMs, durationMs = originalClip.durationMs
            )
            if (next == draft) {
                // Stack full (or id not addable): keep the draft untouched.
                message = "Max effects reached"
                return
            }
            next.map { if (it.id == id) it.copy(intensity = clamped) else it }
        }
    }

    fun setIntensity(value: Float) {
        val clamped = value.coerceIn(0f, 1f)
        intensity = clamped
        val id = selectedEffectId ?: return
        val index = draft.indexOfFirst { it.id == id }
        if (index >= 0) {
            draft = draft.mapIndexed { i, e -> if (i == index) e.copy(intensity = clamped) else e }
        }
    }

    fun confirm() {
        // Preserve the clip's existing stylistic/colour-adjust fields; this
        // sheet owns ONLY the workspace effect stack. Reading the current
        // selection and overriding just workspaceEffects prevents clobbering
        // a stylistic effect / intensity / param the user set elsewhere.
        val current = ClipCategoryIsolation.readEffects(originalClip)
        val written = ClipCategoryIsolation.writeEffects(
            originalClip,
            current.copy(workspaceEffects = draft.toList())
        )
        onConfirm(written)
    }

    val selected = selectedEffectId?.let { id -> draft.firstOrNull { it.id == id } }
    val selectedLabel = selectedEffectId?.let(WorkspaceEffectPresets::label)

    Surface(
        color = EditorPalette.BgElevated,
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        tonalElevation = 3.dp,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(
                min = EffectsSheetMinHeightDp,
                max = EffectsSheetMaxHeightDp
            )
            .testTag("effects-bottom-sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // ---- Header ----
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Effects",
                    color = EditorPalette.TextPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
                IconButton(
                    onClick = onCancel,
                    modifier = Modifier.testTag("effects-close")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close and discard draft",
                        tint = EditorPalette.TextPrimary
                    )
                }
            }

            // ---- None row (first) ----
            NoneRow(
                selected = selectedEffectId == null,
                onClick = { pickEffect(null) },
                modifier = Modifier.testTag("effects-none")
            )

            // ---- Grid ----
            Text(
                text = "Catalogue",
                color = EditorPalette.TextSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 120.dp, max = 240.dp)
                    .testTag("effects-grid"),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                contentPadding = PaddingValues(0.dp)
            ) {
                items(items = EffectStack.catalog, key = { it.id }) { entry ->
                    EffectTile(
                        entry = entry,
                        thumb = thumbnails[entry.id],
                        isSelected = selectedEffectId == entry.id,
                        enabled = !generating,
                        onClick = { pickEffect(entry.id) }
                    )
                }
            }

            // ---- Intensity (selected effect) ----
            if (selected != null && selectedLabel != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = selectedLabel,
                        color = EditorPalette.TextPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "${(intensity * 100).roundToInt()}%",
                        color = EditorPalette.NeonPurple,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.width(44.dp)
                    )
                }
                Slider(
                    value = intensity,
                    onValueChange = { setIntensity(it) },
                    valueRange = 0f..1f,
                    colors = SliderDefaults.colors(
                        thumbColor = EditorPalette.NeonPurple,
                        activeTrackColor = EditorPalette.NeonPurple,
                        inactiveTrackColor = EditorPalette.BorderGlass
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("effect-intensity-slider")
                )
                Text(
                    text = EffectStack.describe(selected.id),
                    color = EditorPalette.TextSecondary,
                    fontSize = 11.sp,
                    maxLines = 2,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                )
            }

            message?.let {
                Text(
                    text = it,
                    color = EditorPalette.Warning,
                    fontSize = 11.sp
                )
            }

            // ---- Actions ----
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = onCancel,
                    modifier = Modifier.testTag("effects-cancel")
                ) { Text("Cancel", fontSize = 14.sp) }
                Spacer(Modifier.weight(1f))
                Button(
                    onClick = { confirm() },
                    modifier = Modifier
                        .testTag("effects-confirm")
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(
                                    EditorPalette.NeonPurple,
                                    EditorPalette.NeonPurpleGlow
                                )
                            )
                        )
                        .clip(RoundedCornerShape(12.dp))
                ) {
                    Text(
                        "Confirm",
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun NoneRow(
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(
                if (selected) EditorPalette.NeonPurple.copy(alpha = 0.18f)
                else EditorPalette.BgSurface
            )
            .border(
                1.dp,
                if (selected) EditorPalette.NeonPurple else EditorPalette.BorderGlass,
                RoundedCornerShape(12.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(
                    Brush.linearGradient(
                        colors = listOf(EditorPalette.BgSurface, EditorPalette.BorderGlass)
                    )
                )
                .testTag("effects-none-icon")
        ) {
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = "None",
                tint = EditorPalette.TextSecondary,
                modifier = Modifier.fillMaxSize().padding(8.dp)
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "None",
                color = if (selected) EditorPalette.NeonPurple else EditorPalette.TextPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "No effect on this clip",
                color = EditorPalette.TextSecondary,
                fontSize = 11.sp
            )
        }
        if (selected) {
            Icon(
                imageVector = Icons.Default.Check,
                contentDescription = "Selected",
                tint = EditorPalette.NeonPurple,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

@Composable
private fun EffectTile(
    entry: EffectStack.CatalogEntry,
    thumb: ImageBitmap?,
    isSelected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val background = if (isSelected) EditorPalette.NeonPurple.copy(alpha = 0.20f) else EditorPalette.BgSurface
    val borderColor = if (isSelected) EditorPalette.NeonPurple else EditorPalette.BorderGlass
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(88.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(background)
            .border(
                if (isSelected) 2.dp else 1.dp,
                borderColor,
                RoundedCornerShape(12.dp)
            )
            .clickable(enabled = enabled, onClickLabel = entry.label, onClick = onClick)
            .padding(4.dp)
            .testTag("effect-tile-${entry.id}")
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(8.dp))
                .then(
                    if (thumb == null) Modifier.background(
                        Brush.linearGradient(
                            colors = listOf(Color(0xFF49E0C0), EditorPalette.NeonPurple)
                        )
                    ) else Modifier
                )
        ) {
            if (thumb != null) {
                Image(
                    bitmap = thumb,
                    contentDescription = "${entry.label} sample",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = entry.label,
            color = EditorPalette.TextPrimary,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            modifier = Modifier.width(80.dp)
        )
    }
}