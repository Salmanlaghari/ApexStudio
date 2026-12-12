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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apexstudio.app.data.text.StaggerMode
import com.apexstudio.app.data.text.TextAnimPreset
import com.apexstudio.app.data.text.TextAnimationCatalogue
import com.apexstudio.app.data.text.TextStaggerMath
import com.apexstudio.app.ui.theme.ApexThemeTokens

private fun staggerWords(mode: StaggerMode): String = when (mode) {
    StaggerMode.WHOLE -> "whole text"
    StaggerMode.WORD -> "word by word"
    StaggerMode.CHAR -> "letter by letter"
}

@Composable
fun TextAnimCataloguePanel(
    previewText: String,
    onPreview: (TextAnimPreset) -> Unit,
    onApply: (TextAnimPreset) -> Unit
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
    val counts = remember { TextAnimationCatalogue.countsByCategory() }
    val total = remember { TextAnimationCatalogue.presets.size }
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
            text = "Text animations — ${TextAnimationCatalogue.presets.size} ready styles",
            color = colors.textPrimary,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = "Pick a style and see your words move. Tap a card to preview, then apply it to your layer.",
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
                            onPreview(preset)
                        },
                        onToggleFav = { toggleFav(preset) }
                    )
                }
            }
        }

        selectedPreset?.let { preset ->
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
                    text = "In ${preset.introMs}ms · Out ${preset.outroMs}ms",
                    color = colors.textSecondary,
                    fontSize = 12.sp
                )
                Text(
                    text = staggerWords(preset.stagger),
                    color = colors.textSecondary,
                    fontSize = 12.sp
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
                Spacer(modifier = Modifier.height(4.dp))
                Button(
                    onClick = { onApply(preset) },
                    modifier = Modifier.fillMaxWidth().height(44.dp),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.primary,
                        contentColor = Color.White
                    )
                ) {
                    Text("Apply to layer", fontSize = 14.sp, fontWeight = FontWeight.Bold)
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
    val duration = remember(preset.id, preset.introMs) {
        (preset.introMs + 600L).toInt().coerceAtLeast(600)
    }
    val transition = rememberInfiniteTransition(label = preset.id)
    val globalP by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = duration, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "p_${preset.id}"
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
            Box(
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentAlignment = Alignment.Center
            ) {
                AnimatedPreviewText(
                    preset = preset,
                    text = displayText,
                    globalP = globalP,
                    baseColor = colors.textPrimary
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

@Composable
private fun AnimatedPreviewText(
    preset: TextAnimPreset,
    text: String,
    globalP: Float,
    baseColor: Color
) {
    if (preset.stagger == StaggerMode.WHOLE) {
        val alpha = (0.15f + 0.85f * globalP).coerceIn(0f, 1f)
        Text(
            text = text,
            color = baseColor.copy(alpha = alpha),
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        return
    }

    val annotated = buildAnnotatedString {
        append(text)
        if (preset.stagger == StaggerMode.WORD) {
            val ranges = TextStaggerMath.wordRanges(text)
            ranges.forEachIndexed { index, range ->
                val p = TextStaggerMath.unitProgress(
                    globalP, index, ranges.size.coerceAtLeast(1), preset.staggerAmount
                )
                val alpha = (0.15f + 0.85f * p).coerceIn(0f, 1f)
                val end = (range.last + 1).coerceAtMost(text.length)
                if (range.first < end) {
                    addStyle(SpanStyle(color = baseColor.copy(alpha = alpha)), range.first, end)
                }
            }
        } else {
            val count = text.length.coerceAtLeast(1)
            text.forEachIndexed { index, ch ->
                val p = TextStaggerMath.unitProgress(globalP, index, count, preset.staggerAmount)
                val alpha = if (ch == ' ') 1f else (0.15f + 0.85f * p).coerceIn(0f, 1f)
                addStyle(
                    SpanStyle(color = baseColor.copy(alpha = alpha)),
                    index,
                    index + 1
                )
            }
        }
    }
    Text(
        text = annotated,
        fontSize = 13.sp,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis
    )
}
