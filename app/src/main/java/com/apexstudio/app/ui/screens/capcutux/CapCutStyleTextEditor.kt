package com.apexstudio.app.ui.screens.capcutux

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Brush
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ClosedCaption
import androidx.compose.material.icons.outlined.EmojiEmotions
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apexstudio.app.data.capcutux.ApexAiTextFx
import com.apexstudio.app.data.capcutux.ApexCapCutNav
import com.apexstudio.app.data.capcutux.ApexTextTemplateGallery
import com.apexstudio.app.data.capcutux.CapCutTextSubmenuItem
import com.apexstudio.app.data.capcutux.CapCutTextTemplateLook
import com.apexstudio.app.data.text.TextPreset
import com.apexstudio.app.domain.model.TextOverlay
import com.apexstudio.app.ui.theme.ApexPalette
import java.util.UUID

/**
 * CapCut-style Text editor sheet combining the 6 panel tabs, category chips,
 * 24-look gallery, compact amber tip bar, on-device AI Text FX prompt composer
 * (16 style chips, zero network), and bottom text submenu strip.
 */
@Composable
fun CapCutStyleTextEditor(
    promptStyleKey: String = "neon",
    promptStartArgb: Long = 0xFF00E5FFL,
    promptEndArgb: Long = 0xFF7C4DFFL,
    initialText: String = "APEX",
    onCommitText: (TextOverlay) -> Unit = {},
    onSubmenu: (CapCutTextSubmenuItem) -> Unit = {},
    onClose: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var selectedTab by remember { mutableStateOf(ApexCapCutNav.textPanelTabs.first()) }
    var selectedCategory by remember { mutableStateOf("All") }
    var selectedLookId by remember { mutableStateOf(ApexTextTemplateGallery.looks.first().id) }
    var textValue by remember { mutableStateOf(initialText) }
    var promptText by remember { mutableStateOf("glowing neon title") }
    var activeStyleKey by remember { mutableStateOf(promptStyleKey.lowercase().ifBlank { "neon" }) }
    var useAiComposer by remember { mutableStateOf(false) }

    val filteredLooks = remember(selectedCategory) {
        ApexTextTemplateGallery.forCategory(selectedCategory)
    }

    val activePreset: TextPreset = remember(useAiComposer, promptText, activeStyleKey, promptStartArgb, promptEndArgb, selectedLookId) {
        if (useAiComposer) {
            ApexAiTextFx.compose(
                prompt = promptText,
                styleKey = activeStyleKey,
                startArgb = if (activeStyleKey == promptStyleKey.lowercase()) promptStartArgb else null,
                endArgb = if (activeStyleKey == promptStyleKey.lowercase()) promptEndArgb else null
            )
        } else {
            ApexTextTemplateGallery.findById(selectedLookId)?.preset
                ?: ApexTextTemplateGallery.looks.first().preset
        }
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("capcut_text_editor"),
        color = ApexPalette.BgSurface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        border = BorderStroke(1.dp, ApexPalette.BorderGlass)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(top = 10.dp)
        ) {
            // Drag handle
            Box(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .width(36.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(ApexPalette.TextMuted)
            )

            // Header row: close, text input preview, commit checkmark
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.testTag("capcut_text_close")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "Close text panel",
                        tint = ApexPalette.TextSecondary
                    )
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(ApexPalette.BgElevated)
                        .border(1.dp, ApexPalette.BorderGlass, RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    BasicTextField(
                        value = textValue,
                        onValueChange = { textValue = it },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.SemiBold
                        ),
                        cursorBrush = SolidColor(ApexPalette.NeonCyan),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("capcut_text_input")
                    )
                }

                Button(
                    onClick = {
                        val overlay = activePreset.applyTo(
                            TextOverlay(
                                id = UUID.randomUUID().toString(),
                                text = textValue.ifBlank { "Text" }
                            )
                        )
                        onCommitText(overlay)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ApexPalette.NeonCyan,
                        contentColor = ApexPalette.BgDeep
                    ),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("capcut_text_apply")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Check,
                        contentDescription = "Apply text style",
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            // Tabs row (Templates / Fonts / Styles / Effects / Animations / Bubbles)
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(18.dp),
                modifier = Modifier.padding(top = 2.dp)
            ) {
                items(ApexCapCutNav.textPanelTabs) { tab ->
                    val active = tab == selectedTab
                    Column(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clickable { selectedTab = tab }
                            .padding(vertical = 6.dp)
                            .testTag("capcut_text_tab_${tab.lowercase()}"),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = tab,
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                            ),
                            color = if (active) ApexPalette.NeonCyan else ApexPalette.TextSecondary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Box(
                            modifier = Modifier
                                .width(22.dp)
                                .height(2.5.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(if (active) ApexPalette.NeonCyan else Color.Transparent)
                        )
                    }
                }
            }

            // Compact amber tip bar + AI Text FX toggle
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(ApexPalette.NeonAmber.copy(alpha = 0.14f))
                    .border(1.dp, ApexPalette.NeonAmber.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                    .clickable { useAiComposer = !useAiComposer }
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .testTag("capcut_ai_fx_banner"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.AutoAwesome,
                        contentDescription = null,
                        tint = ApexPalette.NeonAmber,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = if (useAiComposer) {
                            "AI Text FX active · On-device, 100% free"
                        } else {
                            "New feature! Try on-device AI Text FX (free)"
                        },
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = ApexPalette.NeonAmber,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = if (useAiComposer) "Gallery" else "Open",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            if (useAiComposer) {
                // On-device AI Text FX composer
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Live preview pill
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(64.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(
                                activePreset.bgArgb?.let { Color(it) } ?: ApexPalette.BgDeep
                            )
                            .border(1.dp, ApexPalette.BorderGlass, RoundedCornerShape(16.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        val gradStart = Color(activePreset.gradientStartArgb ?: activePreset.colorArgb)
                        val gradEnd = Color(activePreset.gradientEndArgb ?: activePreset.colorArgb)
                        Text(
                            text = textValue.ifBlank { "APEX" },
                            style = TextStyle(
                                brush = Brush.horizontalGradient(listOf(gradStart, gradEnd)),
                                fontSize = (22f * activePreset.sizeScale).coerceIn(18f, 30f).sp,
                                fontWeight = if (activePreset.isBold) FontWeight.ExtraBold else FontWeight.Medium,
                                fontStyle = if (activePreset.isItalic) FontStyle.Italic else FontStyle.Normal,
                                letterSpacing = (activePreset.letterSpacingEm * 12f).sp
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    // Prompt field
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(ApexPalette.BgElevated)
                            .border(1.dp, ApexPalette.NeonCyan.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                            .padding(horizontal = 12.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        BasicTextField(
                            value = promptText,
                            onValueChange = { promptText = it },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodySmall.copy(
                                color = MaterialTheme.colorScheme.onSurface
                            ),
                            cursorBrush = SolidColor(ApexPalette.NeonCyan),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("capcut_ai_fx_prompt")
                        )
                    }

                    // 16 style chips
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(ApexAiTextFx.styleChips) { chip ->
                            val selected = chip.key == activeStyleKey
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(
                                        if (selected) Color(chip.endArgb).copy(alpha = 0.28f) else ApexPalette.BgElevated
                                    )
                                    .border(
                                        width = 1.dp,
                                        color = if (selected) Color(chip.endArgb) else ApexPalette.BorderGlass,
                                        shape = RoundedCornerShape(999.dp)
                                    )
                                    .clickable { activeStyleKey = chip.key }
                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                                    .testTag("capcut_ai_chip_${chip.key}"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = chip.label,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                    ),
                                    color = if (selected) Color(chip.startArgb) else ApexPalette.TextSecondary
                                )
                            }
                        }
                    }
                }
            } else {
                // Category chips
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(bottom = 6.dp)
                ) {
                    items(ApexCapCutNav.textCategories) { category ->
                        val active = category == selectedCategory
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(999.dp))
                                .background(
                                    if (active) ApexPalette.TextPrimary else ApexPalette.BgElevated
                                )
                                .clickable { selectedCategory = category }
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                                .testTag("capcut_text_cat_${category.lowercase()}"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = category,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                                ),
                                color = if (active) ApexPalette.BgDeep else ApexPalette.TextSecondary
                            )
                        }
                    }
                }

                // 24-look grid
                LazyVerticalGrid(
                    columns = GridCells.Fixed(4),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(216.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(filteredLooks, key = { it.id }) { look ->
                        TextLookGridTile(
                            look = look,
                            selected = look.id == selectedLookId,
                            onClick = {
                                selectedLookId = look.id
                                useAiComposer = false
                            }
                        )
                    }
                }
            }

            // Bottom text submenu strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(ApexPalette.BgDeep)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                ApexCapCutNav.textSubmenuItems.forEach { item ->
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                if (item.id == "ai_text_fx") {
                                    useAiComposer = true
                                } else {
                                    onSubmenu(item)
                                }
                            }
                            .padding(vertical = 6.dp)
                            .testTag("capcut_text_sub_${item.id}"),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            imageVector = submenuIcon(item.id),
                            contentDescription = item.label,
                            tint = if (item.id == "ai_text_fx" && useAiComposer) {
                                ApexPalette.NeonCyan
                            } else {
                                ApexPalette.TextSecondary
                            },
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = item.label,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                            color = ApexPalette.TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TextLookGridTile(
    look: CapCutTextTemplateLook,
    selected: Boolean,
    onClick: () -> Unit
) {
    val preset = look.preset
    val bgColor = preset.bgArgb?.let { Color(it) } ?: ApexPalette.BgDeep
    val fgStart = Color(preset.gradientStartArgb ?: preset.colorArgb)
    val fgEnd = Color(preset.gradientEndArgb ?: preset.colorArgb)

    Box(
        modifier = Modifier
            .height(62.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(bgColor)
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) ApexPalette.NeonCyan else ApexPalette.BorderGlass,
                shape = RoundedCornerShape(12.dp)
            )
            .clickable(onClick = onClick)
            .padding(6.dp)
            .testTag("capcut_text_look_${look.id}"),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = look.label,
            style = TextStyle(
                brush = Brush.horizontalGradient(listOf(fgStart, fgEnd)),
                fontSize = 11.sp,
                fontWeight = if (preset.isBold) FontWeight.ExtraBold else FontWeight.Medium,
                fontStyle = if (preset.isItalic) FontStyle.Italic else FontStyle.Normal,
                letterSpacing = (preset.letterSpacingEm * 6f).sp
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

private fun submenuIcon(id: String): ImageVector = when (id) {
    "ai_text_fx" -> Icons.Outlined.AutoAwesome
    "add_text" -> Icons.Outlined.TextFields
    "auto_captions" -> Icons.Outlined.ClosedCaption
    "stickers" -> Icons.Outlined.EmojiEmotions
    "draw" -> Icons.Outlined.Brush
    else -> Icons.Outlined.TextFields
}
