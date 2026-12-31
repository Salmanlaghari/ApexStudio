package com.apexstudio.app.ui.screens.editor

import android.content.Context
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.IconButton
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.sp
import com.apexstudio.app.data.text.StaggerMode
import com.apexstudio.app.data.text.TextAnimPreset
import com.apexstudio.app.data.text.TextAnimPresetRegistry
import com.apexstudio.app.data.text.TextAnimPresetRegistry.Params
import com.apexstudio.app.data.text.defaultParams
import com.apexstudio.app.data.text.engineId
import com.apexstudio.app.data.text.MIN_DURATION_MS
import com.apexstudio.app.data.text.MAX_DURATION_MS
import com.apexstudio.app.data.text.TextAnimationAssist
import com.apexstudio.app.data.text.TextAnimationCatalogue
import com.apexstudio.app.data.text.UserTextAnimPreset
import com.apexstudio.app.data.text.UserTextAnimPresetStore
import com.apexstudio.app.domain.model.TextOverlay
import com.apexstudio.app.ui.theme.ApexThemeTokens
import java.util.UUID

private fun staggerWords(mode: StaggerMode): String = when (mode) {
    StaggerMode.WHOLE -> "whole text"
    StaggerMode.WORD -> "word by word"
    StaggerMode.CHAR -> "letter by letter"
}

@Composable
fun TextAnimCataloguePanel(
    previewText: String,
    onPreview: (TextAnimPreset, TextAnimPresetRegistry.Params) -> Unit,
    onApply: (TextAnimPreset, TextAnimPresetRegistry.Params) -> Unit
) {
    val colors = ApexThemeTokens.current
    val context = LocalContext.current
    val prefs = remember {
        context.getSharedPreferences("apex_text_anim_favs", Context.MODE_PRIVATE)
    }
    var favIds by remember {
        mutableStateOf(prefs.getStringSet("ids", emptySet())?.toSet() ?: emptySet())
    }
    var query by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("All") }
    var selectedPreset by remember {
        mutableStateOf(TextAnimationCatalogue.presets.firstOrNull())
    }
    var params by remember { mutableStateOf(TextAnimPresetRegistry.Params()) }
    val store = remember { UserTextAnimPresetStore.forContext(context) }
    var customPresets by remember { mutableStateOf(emptyList<UserTextAnimPreset>()) }
    var newPresetName by remember { mutableStateOf("") }
    LaunchedEffect(selectedPreset) {
        params = selectedPreset?.defaultParams ?: TextAnimPresetRegistry.Params()
    }
    LaunchedEffect(store) {
        customPresets = store.load()
    }
    val counts = remember { TextAnimationCatalogue.countsByCategory() }
    val total = remember { TextAnimationCatalogue.presets.size }
    val customTotal = customPresets.size
    val displayText = remember(previewText) {
        previewText.trim().ifBlank { "Your text" }.take(28)
    }

    val filtered = remember(query, selectedCategory, favIds) {
        when {
            query.isNotBlank() -> TextAnimationCatalogue.search(query.trim())
            selectedCategory == "All" -> TextAnimationCatalogue.presets
            selectedCategory == "__FAVS__" ->
                TextAnimationCatalogue.presets.filter { it.id in favIds }
            else -> TextAnimationCatalogue.byCategory(selectedCategory)
        }
    }

    LaunchedEffect(filtered) {
        val sel = selectedPreset
        if ((sel == null || filtered.none { it.id == sel.id }) && filtered.isNotEmpty()) {
            selectedPreset = filtered.first()
        }
    }

    fun toggleFav(preset: TextAnimPreset) {
        val next = if (preset.id in favIds) favIds - preset.id else favIds + preset.id
        favIds = next
        prefs.edit().putStringSet("ids", next).apply()
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.bgDeep)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "Text animations — ${total} built-in + $customTotal saved",
            color = colors.textPrimary,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = "Pick a style and see your words move. Tap a card, tune duration/strength/direction, then apply it to your layer.",
            color = colors.textSecondary,
            fontSize = 12.sp
        )

        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            placeholder = {
                Text("Search animation", color = colors.textTertiary, fontSize = 14.sp)
            },
            textStyle = androidx.compose.ui.text.TextStyle(
                color = colors.textPrimary,
                fontSize = 14.sp
            ),
            shape = RoundedCornerShape(12.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = colors.primary,
                unfocusedBorderColor = colors.border,
                focusedTextColor = colors.textPrimary,
                unfocusedTextColor = colors.textPrimary,
                cursorColor = colors.primary,
                focusedContainerColor = colors.bgElevated,
                unfocusedContainerColor = colors.bgElevated
            )
        )

        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(vertical = 2.dp)
        ) {
            item {
                CategoryChip(
                    label = "All ($total)",
                    selected = selectedCategory == "All",
                    onClick = { selectedCategory = "All" }
                )
            }
            item {
                CategoryChip(
                    label = "★ Favourites (${favIds.size})",
                    selected = selectedCategory == "__FAVS__",
                    onClick = { selectedCategory = "__FAVS__" }
                )
            }
            items(TextAnimationCatalogue.categories) { cat ->
                CategoryChip(
                    label = "$cat (${counts[cat] ?: 0})",
                    selected = selectedCategory == cat,
                    onClick = { selectedCategory = cat }
                )
            }
        }

        if (filtered.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(340.dp)
                    .background(colors.bgElevated, RoundedCornerShape(12.dp))
                    .border(1.dp, colors.border, RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (selectedCategory == "__FAVS__") {
                        "No favourites yet.\nTap the star on any style to save it here."
                    } else {
                        "No animations found.\nTry a different search."
                    },
                    color = colors.textSecondary,
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center
                )
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(340.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(2.dp)
            ) {
                items(filtered, key = { it.id }) { preset ->
                    PresetCard(
                        preset = preset,
                        displayText = displayText,
                        selected = selectedPreset?.id == preset.id,
                        isFav = preset.id in favIds,
                        onClick = {
                            selectedPreset = preset
                            params = preset.defaultParams
                            onPreview(preset, params)
                        },
                        onToggleFav = { toggleFav(preset) }
                    )
                }
            }
        }

        if (customPresets.isNotEmpty()) {
            Text(
                text = "My animations (${customPresets.size}) — base preset + my duration/strength/direction, saved on this device",
                color = colors.textPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                contentPadding = PaddingValues(vertical = 2.dp)
            ) {
                items(customPresets, key = { it.id }) { custom ->
                    Row(
                        modifier = Modifier
                            .background(colors.bgElevated, RoundedCornerShape(10.dp))
                            .border(1.dp, colors.border, RoundedCornerShape(10.dp))
                            .clickable {
                                val base = TextAnimPresetRegistry.find(custom.basePresetId) ?: return@clickable
                                val customParams = TextAnimPresetRegistry.Params(
                                    durationMs = custom.durationMs,
                                    intensity = custom.intensity,
                                    direction = custom.direction
                                )
                                selectedPreset = base
                                onPreview(base, customParams)
                            }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = custom.name,
                            color = colors.textPrimary,
                            fontSize = 12.sp,
                            maxLines = 1
                        )
                        Spacer(Modifier.width(4.dp))
                        IconButton(
                            onClick = {
                                // Separate tap from the row: deleting a
                                // custom preset must not also select it.
                                store.delete(custom.id)?.let { customPresets = it }
                            },
                            modifier = Modifier
                                .clearAndSetSemantics { contentDescription = "Delete ${custom.name}" }
                        ) {
                            Text(
                                text = "✕",
                                color = colors.textSecondary,
                                fontSize = 14.sp,
                                modifier = Modifier.padding(2.dp)
                            )
                        }
                    }
                }
            }
        }

        selectedPreset?.let { preset ->
            val description = TextAnimPresetRegistry.engineDescription(preset.engineId)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.bgElevated, RoundedCornerShape(12.dp))
                    .border(1.dp, colors.primary, RoundedCornerShape(12.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = preset.name,
                            color = colors.textPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = preset.category,
                            color = colors.textTertiary,
                            fontSize = 11.sp
                        )
                    }
                    Text(
                        text = if (preset.id in favIds) "★" else "☆",
                        color = if (preset.id in favIds) colors.primary else colors.textSecondary,
                        fontSize = 22.sp,
                        modifier = Modifier
                            .clickable { toggleFav(preset) }
                            .padding(4.dp)
                    )
                }
                Text(
                    text = "${preset.intro} → ${preset.outro}",
                    color = colors.textSecondary,
                    fontSize = 12.sp
                )
                Text(
                    text = "${staggerWords(preset.stagger)} · ${description.easing}",
                    color = colors.textSecondary,
                    fontSize = 12.sp
                )
                Text(
                    text = description.transformOpacity,
                    color = colors.textTertiary,
                    fontSize = 11.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (preset.plainHint.isNotBlank()) {
                    Text(
                        text = preset.plainHint,
                        color = colors.textTertiary,
                        fontSize = 11.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Text(
                    text = buildString {
                        append("This preset on your text (")
                        append(params.durationMs)
                        append("ms · strength ")
                        append((params.intensity * 100).toInt())
                        append("%")
                        val dir = params.direction
                        if (dir != null) append(" · ").append(dir.lowercase())
                        append(" — edited per text, saved with the project.")
                    },
                    color = colors.textSecondary,
                    fontSize = 11.sp
                )

                Text(
                    text = "Duration: ${params.durationMs} ms",
                    color = colors.textPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
                Slider(
                    value = params.durationMs.toFloat(),
                    onValueChange = { params = params.copy(durationMs = it.toLong()) },
                    valueRange = MIN_DURATION_MS.toFloat()..MAX_DURATION_MS.toFloat(),
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    text = "Strength: ${(params.intensity * 100).toInt()}% (0% = static)",
                    color = colors.textPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
                Slider(
                    value = params.intensity,
                    onValueChange = { params = params.copy(intensity = it) },
                    valueRange = 0f..1f,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton(onClick = { params = params.copy(direction = null) }) { Text("Natural") }
                    TextButton(onClick = { params = params.copy(direction = "LEFT") }) { Text("← Left") }
                    TextButton(onClick = { params = params.copy(direction = "RIGHT") }) { Text("→ Right") }
                    TextButton(onClick = { params = params.copy(direction = "UP") }) { Text("↑ Up") }
                    TextButton(onClick = { params = params.copy(direction = "DOWN") }) { Text("↓ Down") }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button(
                        onClick = { onPreview(preset, params) },
                        modifier = Modifier.weight(1f).height(40.dp),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.primary,
                            contentColor = Color.White
                        )
                    ) {
                        Text("Preview", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                    Button(
                        onClick = { onApply(preset, params) },
                        modifier = Modifier.weight(1f).height(40.dp),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.primary,
                            contentColor = Color.White
                        )
                    ) {
                        Text("Apply to layer", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = newPresetName,
                        onValueChange = { newPresetName = it },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        placeholder = { Text("Save as…") },
                        textStyle = androidx.compose.ui.text.TextStyle(color = colors.textPrimary, fontSize = 13.sp),
                        shape = RoundedCornerShape(10.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = colors.primary,
                            unfocusedBorderColor = colors.border,
                            focusedTextColor = colors.textPrimary,
                            unfocusedTextColor = colors.textPrimary,
                            cursorColor = colors.primary,
                            focusedContainerColor = colors.bgElevated,
                            unfocusedContainerColor = colors.bgElevated
                        )
                    )
                    Button(
                        onClick = {
                            val name = newPresetName.trim()
                            if (name.isNotEmpty()) {
                                val saved = store.save(
                                    UserTextAnimPreset(
                                        id = "custom_" + UUID.randomUUID().toString().take(12),
                                        name = name,
                                        basePresetId = preset.id,
                                        durationMs = params.durationMs,
                                        intensity = params.intensity,
                                        direction = params.direction
                                    )
                                )
                                customPresets = saved ?: customPresets
                                newPresetName = ""
                            }
                        },
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("Save", fontSize = 13.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun CategoryChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val colors = ApexThemeTokens.current
    Box(
        modifier = Modifier
            .background(
                if (selected) colors.primary else colors.bgElevated,
                RoundedCornerShape(50)
            )
            .border(
                1.dp,
                if (selected) colors.primary else colors.border,
                RoundedCornerShape(50)
            )
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (selected) Color.White else colors.textSecondary,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            maxLines = 1
        )
    }
}

@Composable
private fun PresetCard(
    preset: TextAnimPreset,
    displayText: String,
    selected: Boolean,
    isFav: Boolean,
    onClick: () -> Unit,
    onToggleFav: () -> Unit
) {
    val colors = ApexThemeTokens.current
    // Each card renders its OWN preset's default tuning (not the
    // currently-selected preset's params), so every thumbnail shows the
    // motion that preset actually defines. Sliders/buttons for editing
    // live in the selected-preset detail section below, keyed to the
    // selected preset only.
    val params: Params = preset.defaultParams
    // A full loop of the preset's own cycle (hold + outro + gap), so the
    // thumbnail loops through intro -> hold -> outro -> restart exactly as
    // the engine's preview cycle does. Shared with the real cycle math.
    val loopMs = remember(preset.id, params.durationMs, params.intensity, params.direction) {
        val candidate = TextAnimationAssist.Candidate(
            introType = preset.intro,
            outroType = preset.outro,
            introDurationMs = params.durationMs,
            outroDurationMs = params.durationMs,
            staggerMode = preset.stagger.name,
            staggerAmount = params.intensity
        ).clamped()
        TextAnimationAssist.cycleMs(candidate)
    }
    val transition = rememberInfiniteTransition(label = preset.id)
    val loopP by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = loopMs.coerceIn(1_000L, 40_000L).toInt(),
                easing = LinearEasing
            ),
            repeatMode = RepeatMode.Restart
        ),
        label = "p_${preset.id}"
    )
    // Sample the REAL engine at the playhead inside the loop so the
    // thumbnail animates with the exact same code the canvas and export use.
    val phaseMs = (loopP * loopMs).toLong() % loopMs
    // Rebuild the overlay when the loop length or text changes — keying on
    // preset.id alone would keep a stale endMs/window from a previous loop.
    val sampleOverlay = remember(preset.id, loopMs, displayText) {
        TextOverlay(
            id = "preview_${preset.id}",
            text = displayText,
            startMs = 0L,
            endMs = loopMs,
            animationWindowStartMs = 0L,
            animationWindowEndMs = loopMs
        )
    }
    val frame = remember(preset.id, params, loopMs, phaseMs) {
        TextAnimPresetRegistry.render(
            preset = preset,
            params = params,
            overlay = sampleOverlay,
            timeMs = phaseMs,
            forExport = false
        )
    }
    AnimatedFrame(
        frame = frame,
        text = displayText,
        baseColor = colors.textPrimary
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(118.dp)
            .background(colors.bgElevated, RoundedCornerShape(12.dp))
            .border(
                if (selected) 2.dp else 1.dp,
                if (selected) colors.primary else colors.border,
                RoundedCornerShape(12.dp)
            )
            .clickable { onClick() }
            .padding(8.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            // Measure the preview area so the engine's fraction offsets
            // (transXFrac/transYFrac are fractions of frame width/height)
            // can be converted to actual pixels for the graphicsLayer.
            var previewSize by remember { mutableStateOf(IntSize.Zero) }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .onGloballyPositioned { previewSize = it.size },
                contentAlignment = Alignment.Center
            ) {
                AnimatedPreviewText(
                    frame = frame,
                    text = displayText,
                    baseColor = colors.textPrimary,
                    size = previewSize
                )
            }
            Text(
                text = preset.name,
                color = colors.textPrimary,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = preset.plainHint,
                color = colors.textTertiary,
                fontSize = 9.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Text(
            text = if (isFav) "★" else "☆",
            color = if (isFav) colors.primary else colors.textSecondary,
            fontSize = 18.sp,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .size(28.dp)
                .clickable { onToggleFav() },
            textAlign = TextAlign.Center
        )
    }
}

/**
 * Renders one engine frame of text: alpha + dx/dy fractions, scale and
 * rotation applied to the same [TextAnimEngine] state the canvas preview
 * and export sample. Only alpha/offset/scale/rotation are composable here
 * (glyph rasterization is the sprite's job in export); everything is driven
 * by the engine, so the picker thumbnail shows real motion, not a fake.
 */
@Composable
private fun AnimatedFrame(
    frame: com.apexstudio.app.data.text.TextAnimEngine.State,
    text: String,
    baseColor: Color,
    size: IntSize = IntSize.Zero
) {
    val alpha = frame.alpha.coerceIn(0f, 1f)
    if (alpha <= 0.002f) {
        Text(text, color = baseColor.copy(alpha = 0f), fontSize = 13.sp, fontWeight = FontWeight.Bold)
        return
    }
    // transXFrac/transYFrac are fractions of the frame width/height, so
    // convert to pixels before assigning to graphicsLayer translation.
    val dxPx = frame.transXFrac * size.width.toFloat()
    val dyPx = frame.transYFrac * size.height.toFloat()
    Text(
        text = text,
        color = baseColor.copy(alpha = alpha),
        fontSize = 13.sp,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.graphicsLayer {
            scaleX = frame.scaleX.coerceIn(0.01f, 2f)
            scaleY = frame.scaleY.coerceIn(0.01f, 2f)
            translationX = dxPx
            translationY = dyPx
            rotationZ = frame.rotZDeg
        }
    )
}

@Composable
private fun AnimatedPreviewText(
    frame: com.apexstudio.app.data.text.TextAnimEngine.State,
    text: String,
    baseColor: Color,
    size: IntSize = IntSize.Zero
) {
    AnimatedFrame(frame = frame, text = text, baseColor = baseColor, size = size)
}
