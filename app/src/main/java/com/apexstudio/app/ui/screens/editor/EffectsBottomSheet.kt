package com.apexstudio.app.ui.screens.editor

import android.content.Context
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.weight
import androidx.compose.foundation.lazy.GridCells
import androidx.compose.foundation.lazy.LazyVerticalGrid
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import com.apexstudio.app.domain.model.ClipEffectsSelection
import com.apexstudio.app.domain.model.EffectStack
import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.domain.model.StylisticEffectType
import com.apexstudio.app.domain.model.WorkspaceEffectPresets
import com.apexstudio.app.ui.theme.EditorPalette
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Effects bottom-sheet grid (Prince screenshot design).
 *
 * A grid of large thumbnails with the effect name underneath. None first,
 * then every entry from [EffectStack.catalog] — each backed by a real GLSL
 * shader in [WorkspaceEffectGlEffect], so preview and export render the
 * same pixels.
 *
 * Tapping an effect immediately applies it live to the preview draft; the
 * manual intensity slider adjusts the live value. Tick (confirm) persists
 * the draft to the selected clip; back/close discards it and restores the
 * previous effect. Per-clip isolation: only the selected clip's
 * [MediaClip.workspaceEffects] is touched, and None removes all effects.
 *
 * Thumbnails are rendered once per session from a representative frame
 * (bundled sample) via [WorkspaceFilterThumbnailGenerator.generate] and
 * cached in a local map — no per-frame GL work on the UI thread, no
 * hanging.
 */
@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun EffectsBottomSheet(
    originalClip: MediaClip,
    onConfirm: (MediaClip) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // ---- Draft state (per-clip, isolated) ----
    val draftEffects by remember(originalClip.id) {
        mutableStateOf(originalClip.workspaceEffects.toMutableList())
    }
    var selectedEffectId by remember(originalClip.id) { mutableStateOf<String?>(null) }
    var intensity by remember(originalClip.id) {
        mutableFloatStateOf(
            draftEffects.firstOrNull { it.id == selectedEffectId }?.intensity ?: 1f
        )
    }
    var message by remember(originalClip.id) { mutableStateOf<String?>(null) }

    // ---- Thumbnail cache (rendered once, reused) ----
    var thumbnails by remember { mutableStateOf(emptyMap<String, ImageBitmap>()) }
    var generating by remember { mutableStateOf(false) }

    val catalogueIds = EffectStack.catalog.map { it.id }

    // Kick off one-off thumbnail generation on first composition.
    LaunchedEffect(originalClip.id) {
        if (!generating) {
            generating = true
            scope.launch {
                try {
                    val source = WorkspaceFilterThumbnailGenerator.bundledSample(context)
                    val rendered = withContext(Dispatchers.Default) {
                        WorkspaceFilterThumbnailGenerator.generate(
                            context = context,
                            source = source,
                            presetIds = catalogueIds,
                            strength = 1f
                        )
                    }
                    if (!source.isRecycled) source.recycle()
                    withContext(Dispatchers.Main) {
                        thumbnails = rendered
                        generating = false
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    withContext(Dispatchers.Main) { generating = false }
                }
            }
        }
    }

    val selectedEffect by remember(draftEffects, selectedEffectId) {
        draftEffects.find { it.id == selectedEffectId }
    }

    // Apply a tap on an effect tile immediately to the draft (live preview).
    fun pickEffect(id: String?) {
        selectedEffectId = id
        val stored = draftEffects.firstOrNull { it.id == id }?.intensity ?: 1f
        intensity = stored.coerceIn(0f, 1f)
        message = null
        when {
            id == null -> {
                // None: clear all workspace effects for this clip only.
                val cleared = ClipCategoryIsolation.clearEffects(
                    originalClip.copy(workspaceEffects = draftEffects.toList())
                )
                draftEffects.clear()
                draftEffects.addAll(cleared.workspaceEffects)
            }
            else -> {
                val existingIndex = draftEffects.indexOfFirst { it.id == id }
                if (existingIndex >= 0) {
                    draftEffects[existingIndex] =
                        draftEffects[existingIndex].copy(enabled = true, intensity = intensity)
                } else {
                    // New effect spans the clip's full trim range.
                    val startMs = originalClip.trimStartMs
                    val endMs = if (originalClip.trimEndMs == Long.MAX_VALUE) {
                        originalClip.durationMs
                    } else originalClip.trimEndMs
                    val next = EffectStack.added(
                        draftEffects.toList(), id, startMs, endMs,
                        durationMs = originalClip.durationMs
                    )
                    if (next != draftEffects.toList()) {
                        draftEffects.clear()
                        draftEffects.addAll(next.map {
                            if (it.id == id) it.copy(intensity = intensity) else it
                        })
                    }
                }
            }
        }
    }

    // Adjust intensity of the selected effect in the draft (live preview).
    fun setIntensity(value: Float) {
        intensity = value.coerceIn(0f, 1f)
        selectedEffectId?.let { id ->
            val idx = draftEffects.indexOfFirst { it.id == id }
            if (idx >= 0) {
                draftEffects[idx] = draftEffects[idx].copy(intensity = intensity)
            }
        }
    }

    // ---- Confirm: persist draft to the selected clip (per-clip isolation) ----
    fun confirm() {
        val nextClip = ClipCategoryIsolation.writeEffects(
            originalClip,
            ClipEffectsSelection(
                stylisticEffect = StylisticEffectType.NONE,
                stylisticIntensity = 1f,
                effectParam = 0.5f,
                workspaceEffects = draftEffects.toList(),
                bodyEffect = originalClip.bodyEffect,
                projectVideoEffectId = originalClip.projectVideoEffectId
            )
        )
        onConfirm(nextClip)
    }

    ModalBottomSheet(
        onDismissRequest = onCancel,
        containerColor = EditorPalette.BgElevated,
        scrimColor = Color.Black.copy(alpha = 0.5f)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // ---- Header ----
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Effects",
                    color = EditorPalette.TextPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
                IconButton(onClick = onCancel) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close",
                        tint = EditorPalette.TextPrimary
                    )
                }
            }

            // ---- None row (first) ----
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { pickEffect(null) }
                    .background(
                        if (selectedEffectId == null) EditorPalette.NeonCyan.copy(alpha = 0.15f)
                        else Color.Transparent
                    )
                    .clip(RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(EditorPalette.BgSurface)
                ) {
                    Icon(
                        imageVector = Icons.Default.Clear,
                        contentDescription = "None",
                        tint = EditorPalette.TextSecondary,
                        modifier = androidx.compose.ui.Modifier.size(28.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "None",
                        color = if (selectedEffectId == null) EditorPalette.NeonCyan
                        else EditorPalette.TextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "No effect on this clip",
                        color = EditorPalette.TextSecondary,
                        fontSize = 11.sp
                    )
                }
                if (selectedEffectId == null) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = "Selected",
                        tint = EditorPalette.NeonCyan,
                        modifier = androidx.compose.ui.Modifier.size(22.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            // ---- Effect grid ----
            Text(
                "Catalogue",
                color = EditorPalette.TextSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 4.dp)
            )

            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(horizontal = 4.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(
                    items = EffectStack.catalog,
                    key = { it.id }
                ) { entry ->
                    val thumb = thumbnails[entry.id]
                    val isSelected = selectedEffectId == entry.id
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .clickable { pickEffect(entry.id) }
                            .testTag("effect-tile-${entry.id}")
                    ) {
                        Box(
                            Modifier
                                .size(88.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (isSelected) EditorPalette.NeonCyan.copy(alpha = 0.2f)
                                    else EditorPalette.BgSurface
                                )
                                .border(
                                    if (isSelected) 2.dp else 1.dp,
                                    if (isSelected) EditorPalette.NeonCyan else EditorPalette.BorderGlass,
                                    RoundedCornerShape(12.dp)
                                )
                        ) {
                            if (thumb != null) {
                                androidx.compose.foundation.Image(
                                    imageModel = thumb,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Box(
                                    Modifier
                                        .fillMaxSize()
                                        .background(
                                            androidx.compose.ui.graphics.Brush.linearGradient(
                                                colors = listOf(
                                                    Color(0xFF49E0C0),
                                                    EditorPalette.NeonPurple
                                                )
                                            )
                                        )
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = WorkspaceEffectPresets.label(entry.id),
                            color = EditorPalette.TextPrimary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            modifier = Modifier.width(84.dp)
                        )
                        if (isSelected) {
                            Text(
                                text = "✓",
                                color = EditorPalette.NeonCyan,
                                fontSize = 10.sp
                            )
                        }
                    }
                }
            }

            // ---- Intensity slider (for selected effect) ----
            selectedEffectId?.let { id ->
                Column(modifier = Modifier.padding(top = 8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = WorkspaceEffectPresets.label(id),
                            color = EditorPalette.TextPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "${(intensity * 100).roundToInt()}%",
                            color = EditorPalette.NeonCyan,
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
                            thumbColor = EditorPalette.NeonCyan,
                            activeTrackColor = EditorPalette.NeonCyan,
                            inactiveTrackColor = EditorPalette.BorderGlass
                        ),
                        modifier = Modifier.fillMaxWidth().testTag("effect-intensity-slider")
                    )
                    Text(
                        text = EffectStack.describe(id),
                        color = EditorPalette.TextSecondary,
                        fontSize = 11.sp,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
            }

            message?.let {
                Text(
                    text = it,
                    color = EditorPalette.NeonCyan,
                    fontSize = 11.sp,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            // ---- Action row ----
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onCancel) {
                    Text("Cancel", fontSize = 14.sp)
                }
                Spacer(modifier = Modifier.weight(1f))
                Button(
                    onClick = confirm,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 44.dp)
                        .testTag("effects-confirm")
                ) {
                    Text("Confirm", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
