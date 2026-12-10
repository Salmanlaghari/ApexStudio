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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apexstudio.app.data.banner.BannerCategory
import com.apexstudio.app.data.banner.BannerTemplate
import com.apexstudio.app.data.banner.BannerTemplates
import com.apexstudio.app.ui.theme.EditorPalette as ApexPalette
import java.util.Locale

/**
 * Animated Banners browser (round-2 device feedback). Same design
 * language as the Mega Pack browser: category home with live counts,
 * search across everything, 2-column tiles. Each tile renders the
 * template's own design — its pill/bar shape, palette, gradient text
 * and default words — straight from the template definition, so the
 * tile is what lands on the video (the applied item is an ordinary
 * editable text overlay; see applyBannerTemplate). Tapping a tile
 * applies it at the playhead and closes the sheet so the animated
 * banner is immediately visible on the preview.
 */
@Composable
fun BannerPanel(
    templates: List<BannerTemplate> = BannerTemplates.templates,
    onApply: (BannerTemplate) -> String?,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    var query by remember { mutableStateOf("") }
    var category by remember { mutableStateOf<BannerCategory?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    val counts = remember(templates) { templates.groupingBy { it.category }.eachCount() }
    val searching = query.isNotBlank()
    val visible = remember(templates, query, category) {
        val matched = if (searching) BannerTemplates.search(query) else templates
        if (searching || category == null) matched else matched.filter { it.category == category }
    }
    val chipCounts = remember(templates, query) {
        if (!searching) counts
        else BannerTemplates.search(query).groupingBy { it.category }.eachCount()
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(max = 560.dp)
            .clip(RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp))
            .background(ApexPalette.BgSurface)
            .border(1.dp, ApexPalette.BorderGlass, RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.weight(1f)) {
                Text(
                    "Animated Banners",
                    color = ApexPalette.TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold
                )
                Text(
                    "Tap one to add it at the playhead — then edit the words",
                    color = ApexPalette.TextTertiary, fontSize = 11.sp, maxLines = 1
                )
            }
            Text(
                "${templates.size} banners",
                color = ApexPalette.NeonCyan, fontSize = 13.sp, fontWeight = FontWeight.Bold
            )
            Icon(
                Icons.Default.Close, contentDescription = "Close Animated Banners",
                tint = ApexPalette.TextPrimary,
                modifier = Modifier.clickable { onClose() }.padding(6.dp)
            )
        }

        Spacer(Modifier.height(8.dp))

        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(ApexPalette.BgElevated)
                .padding(horizontal = 10.dp, vertical = 8.dp)
        ) {
            Icon(Icons.Default.Search, contentDescription = null, tint = ApexPalette.TextTertiary)
            Spacer(Modifier.padding(horizontal = 4.dp))
            BasicTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                textStyle = TextStyle(color = ApexPalette.TextPrimary, fontSize = 13.sp),
                cursorBrush = SolidColor(ApexPalette.NeonCyan),
                modifier = Modifier.weight(1f),
                decorationBox = { inner ->
                    if (query.isEmpty()) {
                        Text(
                            "Search banners (eid, birthday, subscribe…)",
                            color = ApexPalette.TextTertiary, fontSize = 13.sp
                        )
                    }
                    inner()
                }
            )
        }

        if (error != null) {
            Spacer(Modifier.height(6.dp))
            Text(error!!, color = ApexPalette.NeonPink, fontSize = 11.sp)
        }

        Spacer(Modifier.height(8.dp))

        if (!searching && category == null) {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(BannerCategory.entries, key = { it.name }) { cat ->
                    BannerCategoryRow(
                        category = cat,
                        count = counts[cat] ?: 0,
                        sample = templates.firstOrNull { it.category == cat }
                    ) { category = cat }
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                BannerChip("All · ${visible.size}", category == null && !searching) { category = null }
                BannerCategory.entries.forEach { cat ->
                    BannerChip("${cat.label} · ${chipCounts[cat] ?: 0}", category == cat) {
                        category = cat
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            if (visible.isEmpty()) {
                Text(
                    "No banners match — try another search.",
                    color = ApexPalette.TextTertiary, fontSize = 12.sp,
                    modifier = Modifier.padding(vertical = 18.dp)
                )
            } else {
                // Lazy grid: only on-screen tiles compose, and each tile
                // is plain Compose shapes/text from the definition —
                // no bitmaps to cache or decode for 204 entries.
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(visible, key = { it.id }) { template ->
                        BannerTile(template) {
                            val result = onApply(template)
                            if (result == null) onClose() else error = result
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BannerCategoryRow(
    category: BannerCategory,
    count: Int,
    sample: BannerTemplate?,
    onClick: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(ApexPalette.BgElevated)
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                category.label, color = ApexPalette.TextPrimary,
                fontSize = 15.sp, fontWeight = FontWeight.Bold
            )
            if (sample != null) {
                Spacer(Modifier.height(4.dp))
                BannerPill(sample, fontSize = 10)
            }
        }
        Text(
            "$count", color = ApexPalette.NeonCyan,
            fontSize = 22.sp, fontWeight = FontWeight.Bold
        )
        Text(
            " ›", color = ApexPalette.TextTertiary,
            fontSize = 20.sp, fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun BannerChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        label,
        color = if (selected) ApexPalette.BgDeep else ApexPalette.TextPrimary,
        fontSize = 12.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) ApexPalette.NeonCyan else ApexPalette.BgElevated)
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 6.dp)
    )
}

@Composable
private fun BannerTile(template: BannerTemplate, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(ApexPalette.BgElevated)
            .clickable { onClick() }
            .padding(8.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(58.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(ApexPalette.BgDeep)
                .padding(horizontal = 6.dp),
            contentAlignment = Alignment.Center
        ) {
            BannerPill(template, fontSize = 12)
        }
        Spacer(Modifier.height(6.dp))
        Text(
            template.name, color = ApexPalette.TextPrimary, fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(2.dp))
        Text(
            template.description.substringAfter("· ").trim(),
            color = ApexPalette.TextTertiary, fontSize = 10.sp, maxLines = 2
        )
    }
}

/**
 * The template's own design at tile size: pill/bar geometry from its
 * corner/padding scales, palette background, gradient-or-solid words.
 */
@Composable
private fun BannerPill(template: BannerTemplate, fontSize: Int) {
    val corner = (template.bgCornerRadiusScale * 7f).dp
    val padH = (4f + template.bgPaddingScale * 5f).dp
    val padV = (2f + template.bgPaddingScale * 2.5f).dp
    val bg = Color(template.bgArgb.toInt()).copy(alpha = template.bgOpacity.coerceIn(0f, 1f))
    val gradStart = template.gradientStartArgb
    val gradEnd = template.gradientEndArgb
    val textStyle = if (gradStart != null && gradEnd != null) {
        TextStyle(
            brush = Brush.verticalGradient(
                listOf(Color(gradStart.toInt()), Color(gradEnd.toInt()))
            ),
            fontSize = fontSize.sp,
            fontWeight = if (template.isBold) FontWeight.Bold else FontWeight.Normal,
            fontStyle = if (template.isItalic) FontStyle.Italic else FontStyle.Normal
        )
    } else {
        TextStyle(
            color = Color(template.colorArgb.toInt()),
            fontSize = fontSize.sp,
            fontWeight = if (template.isBold) FontWeight.Bold else FontWeight.Normal,
            fontStyle = if (template.isItalic) FontStyle.Italic else FontStyle.Normal
        )
    }
    Box(
        modifier = Modifier
            .graphicsLayer { rotationZ = template.rotationDeg }
            .clip(RoundedCornerShape(corner))
            .background(bg)
            .padding(horizontal = padH, vertical = padV),
        contentAlignment = Alignment.Center
    ) {
        Text(
            template.defaultText,
            style = textStyle,
            textAlign = when (template.textAlign.uppercase(Locale.ROOT)) {
                "LEFT" -> TextAlign.Start
                "RIGHT" -> TextAlign.End
                else -> TextAlign.Center
            },
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}
