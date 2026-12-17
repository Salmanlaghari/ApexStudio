package com.apexstudio.app.ui.screens.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apexstudio.app.domain.model.EffectStack
import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.domain.model.WorkspaceEffect
import com.apexstudio.app.domain.model.WorkspaceEffectPresets
import com.apexstudio.app.ui.theme.EditorPalette
import java.util.Locale

/**
 * "Effects on this clip" — the easy-to-use face of the per-clip effect stack.
 *
 * Every change calls [onDraftChange] immediately, and the host feeds the
 * draft clip to the live preview, so the user sees each tap before Apply.
 * Apply/Cancel stay with the host, which owns the commit boundary
 * (undo + autosave) and the preview restore.
 */
@Composable
internal fun EffectStackPanel(
    originalClip: MediaClip,
    draft: List<WorkspaceEffect>,
    targetReason: String?,
    onDraftChange: (List<WorkspaceEffect>) -> Unit,
    onApply: () -> Boolean,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
    // Playhead in this clip's source clock, for segment-style effects
    // (Dash Magnifier lands at the playhead, not forced full-clip).
    playheadSourceMs: () -> Long = { originalClip.trimStartMs }
) {
    var picking by remember(originalClip.id) { mutableStateOf(false) }
    var message by remember(originalClip.id) { mutableStateOf<String?>(null) }
    val dirty = draft != originalClip.workspaceEffects

    Column(modifier.fillMaxSize().testTag("effect-stack-panel")) {
        Text(
            "Layers uper se neeche apply hoti hain. ☰ ko daba kar drag karo uper/neeche, " +
                "ya arrows use karo. Layer par tap = Customize. " +
                "the preview updates right away, and the export will match it.",
            fontSize = 11.sp, lineHeight = 14.sp, color = EditorPalette.TextSecondary
        )
        if (picking) {
            EffectStackCatalog(
                full = !EffectStack.canAdd(draft),
                onPick = { id ->
                    // trimEndMs can be the Long.MAX_VALUE "to end of source"
                    // sentinel; the row must end at the real source end.
                    val effectiveTrimEndMs = if (originalClip.trimEndMs == Long.MAX_VALUE) {
                        originalClip.durationMs
                    } else originalClip.trimEndMs
                    val next = if (id == WorkspaceEffectPresets.DASH_MAGNIFIER) {
                        if (EffectStack.canAdd(draft)) {
                            draft + com.apexstudio.app.domain.model.DashMagnifier
                                .newEffectAtPlayhead(originalClip, playheadSourceMs())
                        } else {
                            draft
                        }
                    } else {
                        EffectStack.added(
                            draft, id, originalClip.trimStartMs, effectiveTrimEndMs,
                            durationMs = originalClip.durationMs
                        )
                    }
                    if (next == draft) {
                        message = if (!EffectStack.canAdd(draft)) {
                            "This clip already has ${EffectStack.MAX_EFFECTS_PER_CLIP} " +
                                "effects. Remove one to add another."
                        } else {
                            "This effect could not be added to this clip."
                        }
                    } else {
                        onDraftChange(next)
                        message = "${WorkspaceEffectPresets.label(id)} added at the bottom. " +
                            "Tap Apply to keep it."
                        picking = false
                    }
                },
                onBack = { picking = false },
                modifier = Modifier.weight(1f)
            )
        } else if (draft.isEmpty()) {
            Column(
                Modifier.weight(1f).fillMaxWidth().padding(vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text("No effects on this clip yet.", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    "Tap “Add effect”, pick one, and it will appear here. " +
                        "You can stack a few — for example a colour look plus a glow.",
                    fontSize = 11.sp, lineHeight = 14.sp, color = EditorPalette.TextSecondary,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
        } else {
            LazyColumn(
                Modifier.weight(1f).fillMaxWidth().padding(top = 6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                itemsIndexed(draft, key = { index, effect -> "${effect.id}-${effect.startMs}-" + draft.take(index).count { it.id == effect.id && it.startMs == effect.startMs } }) { index, effect ->
                    EffectStackRow(
                        index = index,
                        effect = effect,
                        clip = originalClip,
                        canMoveUp = index > 0,
                        canMoveDown = index < draft.lastIndex,
                        count = draft.size,
                        onToggle = { on -> onDraftChange(EffectStack.withEnabled(draft, index, on)) },
                        onIntensity = { value ->
                            onDraftChange(EffectStack.withIntensity(draft, index, value))
                        },
                        onEffectChange = { next ->
                            onDraftChange(draft.mapIndexed { i, row ->
                                if (i == index) next else row
                            })
                        },
                        onMove = { to -> onDraftChange(EffectStack.moved(draft, index, to)) },
                        onRemove = {
                            onDraftChange(EffectStack.removedAt(draft, index))
                            message = "${WorkspaceEffectPresets.label(effect.id)} removed. " +
                                "Tap Apply to keep the change."
                        }
                    )
                }
            }
        }

        message?.let {
            Text(it, fontSize = 11.sp, color = EditorPalette.NeonCyan, modifier = Modifier.padding(top = 4.dp))
        }
        targetReason?.let {
            Text(it, fontSize = 10.sp, color = EditorPalette.Warning, modifier = Modifier.padding(top = 4.dp))
        }
        Row(
            Modifier.fillMaxWidth().height(46.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onCancel, modifier = Modifier.testTag("effect-stack-cancel")) {
                Text("Cancel", color = EditorPalette.TextPrimary)
            }
            if (!picking) {
                TextButton(
                    onClick = { picking = true; message = null },
                    modifier = Modifier.testTag("effect-stack-add")
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, tint = EditorPalette.NeonCyan)
                    Text("Add effect", color = EditorPalette.NeonCyan)
                }
            }
            Button(
                onClick = {
                    if (!onApply()) {
                        message = "The project changed. Close this and select the clip again."
                    }
                },
                enabled = targetReason == null && dirty,
                modifier = Modifier.testTag("effect-stack-apply")
            ) { Text("Apply") }
        }
    }
}

@Composable
private fun EffectStackRow(
    index: Int,
    effect: WorkspaceEffect,
    clip: MediaClip,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    count: Int,
    onToggle: (Boolean) -> Unit,
    onIntensity: (Float) -> Unit,
    onMove: (Int) -> Unit,
    onRemove: () -> Unit,
    onEffectChange: (WorkspaceEffect) -> Unit = {}
) {
    val label = WorkspaceEffectPresets.label(effect.id)
    var customizeOpen by remember(effect.id, index) { mutableStateOf(false) }
    val currentIndex by androidx.compose.runtime.rememberUpdatedState(index)
    val currentOnMove by androidx.compose.runtime.rememberUpdatedState(onMove)
    val rowHeightPx = with(LocalDensity.current) { 72.dp.toPx() }
    Column(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(EditorPalette.BgSurface)
            .border(1.dp, EditorPalette.BorderGlass, RoundedCornerShape(10.dp))
            .clickable { customizeOpen = !customizeOpen }
            .padding(horizontal = 8.dp, vertical = 4.dp)
            .testTag("effect-stack-row-$index")
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "☰", fontSize = 18.sp, color = EditorPalette.NeonCyan,
                modifier = Modifier.padding(horizontal = 4.dp)
                    .layerDragHandle({ currentIndex }, count, rowHeightPx, { currentOnMove(it) })
                    .testTag("effect-stack-drag-$index")
                    .semantics { contentDescription = "Drag $label up or down to reorder" }
            )
            Box(
                Modifier.size(20.dp).clip(CircleShape).background(EditorPalette.BgElevated),
                contentAlignment = Alignment.Center
            ) { Text("${index + 1}", fontSize = 10.sp, color = EditorPalette.TextSecondary) }
            Column(
                Modifier.weight(1f).padding(horizontal = 8.dp)
                    .alpha(if (effect.enabled) 1f else 0.5f)
            ) {
                Text(label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                Text(
                    "${EffectStack.describe(effect.id)} · ${rangeLabel(effect, clip)}" +
                        if (effect.enabled) "" else " · Off",
                    fontSize = 10.sp, lineHeight = 12.sp, color = EditorPalette.TextSecondary, maxLines = 2
                )
            }
            Switch(
                checked = effect.enabled,
                onCheckedChange = onToggle,
                modifier = Modifier.testTag("effect-stack-toggle-$index")
                    .semantics { contentDescription = "$label on or off" }
            )
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Strength", fontSize = 10.sp, color = EditorPalette.TextSecondary)
            Slider(
                value = effect.intensity.coerceIn(0f, 1f),
                onValueChange = onIntensity,
                valueRange = 0f..1f,
                enabled = effect.enabled,
                modifier = Modifier.weight(1f).height(32.dp)
                    .testTag("effect-stack-strength-$index")
                    .semantics { contentDescription = "$label strength" }
            )
            Text(
                "${(effect.intensity.coerceIn(0f, 1f) * 100).toInt()}%",
                fontSize = 10.sp, color = EditorPalette.TextSecondary
            )
            IconButton(
                onClick = { onMove(index - 1) }, enabled = canMoveUp,
                modifier = Modifier.size(34.dp).testTag("effect-stack-up-$index")
            ) {
                Icon(
                    Icons.Default.KeyboardArrowUp,
                    contentDescription = "Move $label up (applies earlier)",
                    tint = EditorPalette.TextPrimary
                )
            }
            IconButton(
                onClick = { onMove(index + 1) }, enabled = canMoveDown,
                modifier = Modifier.size(34.dp).testTag("effect-stack-down-$index")
            ) {
                Icon(
                    Icons.Default.KeyboardArrowDown,
                    contentDescription = "Move $label down (applies later)",
                    tint = EditorPalette.TextPrimary
                )
            }
            IconButton(
                onClick = onRemove,
                modifier = Modifier.size(34.dp).testTag("effect-stack-remove-$index")
            ) {
                Icon(
                    Icons.Default.DeleteOutline,
                    contentDescription = "Remove $label from this clip",
                    tint = EditorPalette.NeonPink
                )
            }
        }
        if (customizeOpen) {
            Text(
                "Customize — $label (layer ${index + 1} of $count)",
                fontSize = 11.sp, fontWeight = FontWeight.Bold,
                color = EditorPalette.NeonCyan,
                modifier = Modifier.padding(top = 4.dp).testTag("effect-stack-customize-$index")
            )
            IntensityChipsRow(effect.intensity, onIntensity)
            if (effect.id == WorkspaceEffectPresets.DASH_MAGNIFIER) {
                Text(
                    "Dash Magnifier — Adjust",
                    fontSize = 11.sp, fontWeight = FontWeight.Bold,
                    color = EditorPalette.NeonCyan,
                    modifier = Modifier.padding(top = 4.dp)
                )
                DashMagnifierSliders(
                    effect = effect,
                    onEffectChange = onEffectChange
                )
            }
            Text(
                "Uper wali layer pehle apply hoti hai. ☰ drag ya ↑↓ se order badlo — preview aur export dono mein yahi order chalega.",
                fontSize = 10.sp, color = EditorPalette.TextSecondary
            )
        }
    }
}

/** Long-press drag handle: drag up/down swaps this layer with its neighbour. */
private fun Modifier.layerDragHandle(
    index: () -> Int, count: Int, rowHeightPx: Float, onMove: (Int) -> Unit
): Modifier = pointerInput(count) {
    var accumulated = 0f
    detectDragGesturesAfterLongPress(
        onDragStart = { accumulated = 0f },
        onDragEnd = { accumulated = 0f },
        onDragCancel = { accumulated = 0f },
        onDrag = { change, dragAmount ->
            change.consume()
            accumulated += dragAmount.y
            val i = index()
            if (accumulated >= rowHeightPx) {
                if (i < count - 1) onMove(i + 1)
                accumulated = 0f
            } else if (accumulated <= -rowHeightPx) {
                if (i > 0) onMove(i - 1)
                accumulated = 0f
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun IntensityChipsRow(selectedIntensity: Float, onIntensity: (Float) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("Halka" to 0.4f, "Darmiyana" to 0.7f, "Full" to 1.0f).forEach { (label, value) ->
            FilterChip(
                selected = kotlin.math.abs(selectedIntensity - value) < 0.01f,
                onClick = { onIntensity(value) },
                label = { Text(label, fontSize = 11.sp) }
            )
        }
    }
}

/** "Whole clip", or the part of the trimmed clip the effect covers, in seconds. */
internal fun rangeLabel(effect: WorkspaceEffect, clip: MediaClip): String {
    // trimEndMs can be the Long.MAX_VALUE "to end of source" sentinel;
    // clamp against the effective end (the source duration), or the span
    // stays huge and the label prints an absurd end time.
    val effectiveTrimEndMs = if (clip.trimEndMs == Long.MAX_VALUE) clip.durationMs else clip.trimEndMs
    if (effect.startMs <= clip.trimStartMs && effect.endMs >= effectiveTrimEndMs) return "Whole clip"
    val spanMs = (effectiveTrimEndMs - clip.trimStartMs).coerceAtLeast(0L)
    val start = (effect.startMs - clip.trimStartMs).coerceIn(0L, spanMs) / 1000f
    val end = (effect.endMs - clip.trimStartMs).coerceIn(0L, spanMs) / 1000f
    return String.format(Locale.US, "From %.1fs to %.1fs of this clip", start, end)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EffectStackCatalog(
    full: Boolean,
    onPick: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    var query by remember { mutableStateOf("") }
    var group by remember { mutableStateOf<String?>(null) }
    val groups = listOf(null, EffectStack.GROUP_LENS, EffectStack.GROUP_FUN, EffectStack.GROUP_GLOW, EffectStack.GROUP_COLOUR)
    val shown = remember(query, group) {
        EffectStack.catalog.filter { entry ->
            (group == null || entry.group == group) &&
                (query.isBlank() ||
                    entry.label.contains(query, ignoreCase = true) ||
                    entry.description.contains(query, ignoreCase = true))
        }
    }
    Column(modifier.fillMaxWidth().padding(top = 6.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack, modifier = Modifier.testTag("effect-stack-catalog-back")) {
                Text("Back to your effects", color = EditorPalette.NeonCyan, fontSize = 12.sp)
            }
            Text(
                "Tap one to add it to this clip",
                fontSize = 11.sp, color = EditorPalette.TextSecondary
            )
        }
        if (full) {
            Text(
                "This clip already has ${EffectStack.MAX_EFFECTS_PER_CLIP} effects. " +
                    "Remove one first, then add another.",
                fontSize = 11.sp, color = EditorPalette.Warning
            )
        }
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            singleLine = true,
            label = { Text("Search effects", fontSize = 12.sp) },
            modifier = Modifier.fillMaxWidth().testTag("effect-stack-search")
        )
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            groups.forEach { item ->
                FilterChip(
                    selected = group == item,
                    onClick = { group = item },
                    label = { Text(item ?: "All", fontSize = 10.sp, maxLines = 1) },
                    modifier = Modifier.testTag("effect-stack-group-${item ?: "all"}")
                )
            }
        }
        if (shown.isEmpty()) {
            Text(
                "No effect matches “$query”. Try a shorter word.",
                fontSize = 11.sp, color = EditorPalette.TextSecondary,
                modifier = Modifier.padding(top = 8.dp)
            )
        }
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            items(shown, key = { it.id }) { entry ->
                Column(
                    Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(EditorPalette.BgSurface)
                        .clickable(enabled = !full) { onPick(entry.id) }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                        .testTag("effect-stack-catalog-${entry.id}")
                        .semantics(mergeDescendants = true) {
                            contentDescription = "Add ${entry.label}: ${entry.description}"
                        }
                ) {
                    Text(entry.label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    Text(
                        "${entry.description} · ${entry.group}",
                        fontSize = 10.sp, color = EditorPalette.TextSecondary, maxLines = 2
                    )
                }
            }
        }
    }
}
