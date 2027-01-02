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
import androidx.compose.foundation.lazy.grid.GridItemSpan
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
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
 * Compact per-clip Effects sheet (Prince, 2 Jan 2027 rework).
 *
 * Hosted inside the preview pane and capped by the host to at most 48% of the
 * screen AND at most half of the preview pane, so the video preview above and
 * the timeline below always stay visible while an effect is applied live.
 *
 * Layout (inside one scrolling [LazyVerticalGrid], so nothing gets clipped):
 *  - Fixed header: "Effects" + close.
 *  - None row (clears effects on this clip).
 *  - Selected effect intensity slider + description.
 *  - Category sections ([EffectStack.CatalogEntry.group] with counts), each
 *    with full tiles: square-ish thumbnail (real generated sample) on top and
 *    the effect name below (up to 2 lines, never cut off).
 *  - Cancel (restores the clip's original effects) / Confirm (keeps draft).
 *
 * Every tap applies the draft immediately through [onDraftChange] so the
 * preview updates live; the same `workspaceEffects` list is what the export
 * renderer bakes.
 */
private val EffectsSheetMaxHeightDp = 380.dp
private val EffectsSheetMinHeightDp = 200.dp

/** Height the sheet may occupy so the preview above stays visible and the
 *  timeline/dock below are never covered. Hosted inside the preview column,
 *  so this is also clamped to the pane by the caller. */
internal fun effectsSheetMaxHeightDp(previewHeightDp: Float): Float =
    (previewHeightDp * 0.5f).coerceIn(EffectsSheetMinHeightDp.value, EffectsSheetMaxHeightDp.value)

@Composable
fun EffectsBottomSheet(
    originalClip: MediaClip,
    onConfirm: (MediaClip) -> Unit,
    onCancel: () -> Unit,
    onDraftChange: (MediaClip) -> Unit = {},
    maxHeight: Dp = EffectsSheetMaxHeightDp,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // Freeze the base clip: live draft applications update the project's
    // selected clip (so `originalClip` can come back with draft effects on
    // recomposition). Draft, Cancel and Confirm must always start from the
    // clip as it was when the sheet opened.
    val baseClip = remember(originalClip.id) { originalClip }

    var draft by remember(originalClip.id) {
        mutableStateOf<List<WorkspaceEffect>>(baseClip.workspaceEffects.toList())
    }
    var selectedEffectId by remember(originalClip.id) { mutableStateOf<String?>(null) }
    var intensity by remember(originalClip.id) { mutableFloatStateOf(1f) }
    var message by remember(originalClip.id) { mutableStateOf<String?>(null) }
    var thumbnails by remember { mutableStateOf<Map<String, ImageBitmap>>(emptyMap()) }

    // One-off thumbnail render for the whole catalogue.
    LaunchedEffect(originalClip.id) {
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
                withContext(Dispatchers.Main) { thumbnails = rendered }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Placeholder gradient stays; taps are never blocked.
            }
        }
    }

    fun writeSummary(effects: List<WorkspaceEffect>): MediaClip {
        val current = ClipCategoryIsolation.readEffects(baseClip)
        return ClipCategoryIsolation.writeEffects(
            baseClip,
            current.copy(workspaceEffects = effects.toList())
        )
    }

    fun previewEffects(effects: List<WorkspaceEffect>) {
        onDraftChange(writeSummary(effects))
    }

    fun pickEffect(id: String?) {
        message = null
        if (id == null) {
            draft = emptyList()
            selectedEffectId = null
            intensity = 1f
            previewEffects(emptyList())
            return
        }
        val index = draft.indexOfFirst { it.id == id }
        // Re-selecting an existing row shows/uses its stored intensity.
        // A BRAND-NEW effect defaults to full strength (1f).
        val newEffect = index < 0
        val baseIntensity = if (newEffect) 1f else draft[index].intensity
        val clamped = baseIntensity.coerceIn(0f, 1f)
        intensity = clamped
        selectedEffectId = id
        val next = if (index >= 0) {
            draft.mapIndexed { i, e -> if (i == index) e.copy(enabled = true, intensity = clamped) else e }
        } else {
            val startMs = baseClip.trimStartMs
            val endMs = baseClip.trimEndMs.takeIf { it != Long.MAX_VALUE && it > 0L }
                ?: baseClip.durationMs
            val added = EffectStack.added(
                draft, id, startMs, endMs, durationMs = baseClip.durationMs
            )
            if (added == draft) {
                message = "Max effects reached"
                return
            }
            added.map { if (it.id == id) it.copy(intensity = clamped) else it }
        }
        draft = next
        previewEffects(next)
    }

    fun setIntensity(value: Float) {
        val clamped = value.coerceIn(0f, 1f)
        intensity = clamped
        val id = selectedEffectId ?: return
        val index = draft.indexOfFirst { it.id == id }
        if (index >= 0) {
            val next = draft.mapIndexed { i, e -> if (i == index) e.copy(intensity = clamped) else e }
            draft = next
            previewEffects(next)
        }
    }

    val selected = selectedEffectId?.let { id -> draft.firstOrNull { it.id == id } }
    val selectedLabel = selectedEffectId?.let(WorkspaceEffectPresets::label)
    val grouped = remember { EffectStack.catalog.groupBy { it.group } }

    Surface(
        color = EditorPalette.BgElevated,
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        tonalElevation = 3.dp,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = EffectsSheetMinHeightDp, max = maxHeight)
            .testTag("effects-bottom-sheet")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // ---- Fixed header ----
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 6.dp, top = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Effects",
                        color = EditorPalette.TextPrimary,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Tap lagao live preview ke liye · Confirm se save",
                        color = EditorPalette.TextSecondary,
                        fontSize = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = {
                        previewEffects(baseClip.workspaceEffects.toList())
                        onCancel()
                    },
                    modifier = Modifier.size(40.dp).testTag("effects-close")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close and discard draft",
                        tint = EditorPalette.TextPrimary
                    )
                }
            }

            // ---- One scroll container: nothing gets cut ----
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .testTag("effects-grid"),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                contentPadding = PaddingValues(start = 10.dp, end = 10.dp, top = 4.dp, bottom = 8.dp)
            ) {
                item(key = "none", span = { GridItemSpan(maxLineSpan) }) {
                    NoneRow(
                        selected = selectedEffectId == null && draft.isEmpty(),
                        onClick = { pickEffect(null) },
                        modifier = Modifier.testTag("effects-none")
                    )
                }

                if (selected != null && selectedLabel != null) {
                    item(key = "selected-$selectedEffectId", span = { GridItemSpan(maxLineSpan) }) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(EditorPalette.BgSurface)
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = selectedLabel,
                                    color = EditorPalette.TextPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${(intensity * 100).roundToInt()}%",
                                    color = EditorPalette.NeonPurple,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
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
                                    .height(30.dp)
                                    .testTag("effect-intensity-slider")
                            )
                            Text(
                                text = EffectStack.describe(selected.id),
                                color = EditorPalette.TextSecondary,
                                fontSize = 10.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                grouped.forEach { (group, entries) ->
                    item(key = "group-$group", span = { GridItemSpan(maxLineSpan) }) {
                        Text(
                            text = "$group · ${entries.size}",
                            color = EditorPalette.TextSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(start = 4.dp, top = 4.dp, bottom = 1.dp)
                        )
                    }
                    items(items = entries, key = { it.id }) { entry ->
                        EffectTile(
                            entry = entry,
                            thumb = thumbnails[entry.id],
                            isSelected = selectedEffectId == entry.id &&
                                (draft.firstOrNull { it.id == entry.id }?.enabled != false),
                            onClick = { pickEffect(entry.id) }
                        )
                    }
                }

                message?.let {
                    item(key = "message", span = { GridItemSpan(maxLineSpan) }) {
                        Text(
                            text = it,
                            color = EditorPalette.Warning,
                            fontSize = 11.sp
                        )
                    }
                }

                item(key = "actions", span = { GridItemSpan(maxLineSpan) }) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(top = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(
                            onClick = {
                                previewEffects(baseClip.workspaceEffects.toList())
                                onCancel()
                            },
                            modifier = Modifier.testTag("effects-cancel")
                        ) { Text("Cancel", fontSize = 14.sp) }
                        Spacer(Modifier.weight(1f))
                        Button(
                            onClick = { onConfirm(writeSummary(draft)) },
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
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(30.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(
                    Brush.linearGradient(
                        colors = listOf(EditorPalette.BgSurface, EditorPalette.BorderGlass)
                    )
                )
                .testTag("effects-none-icon"),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = "None",
                tint = EditorPalette.TextSecondary,
                modifier = Modifier.size(16.dp)
            )
        }
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "None",
                color = if (selected) EditorPalette.NeonPurple else EditorPalette.TextPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "No effect on this clip",
                color = EditorPalette.TextSecondary,
                fontSize = 10.sp
            )
        }
        if (selected) {
            Icon(
                imageVector = Icons.Default.Check,
                contentDescription = "Selected",
                tint = EditorPalette.NeonPurple,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun EffectTile(
    entry: EffectStack.CatalogEntry,
    thumb: ImageBitmap?,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val background = if (isSelected) EditorPalette.NeonPurple.copy(alpha = 0.20f) else EditorPalette.BgSurface
    val borderColor = if (isSelected) EditorPalette.NeonPurple else EditorPalette.BorderGlass
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(background)
            .border(
                if (isSelected) 2.dp else 1.dp,
                borderColor,
                RoundedCornerShape(12.dp)
            )
            .clickable(onClickLabel = entry.label, onClick = onClick)
            .padding(4.dp)
            .testTag("effect-tile-${entry.id}")
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1.25f)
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
        Spacer(Modifier.height(3.dp))
        Text(
            text = entry.label,
            color = EditorPalette.TextPrimary,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 2,
            minLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth()
        )
    }
}
