package com.apexstudio.app.ui.screens.editor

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apexstudio.app.data.captions.CaptionStyle
import com.apexstudio.app.data.captions.CaptionStyleBackground
import com.apexstudio.app.data.captions.CaptionStyles
import com.apexstudio.app.ui.theme.ApexThemeTokens

/**
 * CapCut-style 2-column Auto Caption Styles visual preview grid (matches the
 * reference screenshot: None/reset button, Done button, dark rounded cards
 * with live styled typography previews, crisp white selection border, and
 * "Apply to all" toggle).
 *
 * Every style card maps directly to [CaptionStyles.allPresets], whose
 * [CaptionStyle.applyTo] writes directly into `TextOverlay` so live preview
 * and exported burn-in match identically.
 */
@Composable
fun CaptionStylesGrid(
    selectedStyleId: String,
    applyToAll: Boolean,
    enabled: Boolean = true,
    onSelectStyle: (String) -> Unit,
    onApplyToAllChange: (Boolean) -> Unit,
    showApplyToAll: Boolean = true,
    onResetStyle: () -> Unit = { onSelectStyle(CaptionStyles.CLASSIC_ID) },
    onDone: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val tokens = ApexThemeTokens.current
    val styles = CaptionStyles.allPresets

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFF141416))
            .border(1.dp, Color(0xFF28282C), RoundedCornerShape(16.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Header: ⊘ None / reset  |  Caption Styles  |  ✓ Apply / done
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onResetStyle,
                enabled = enabled,
                modifier = Modifier
                    .testTag("caption-style-reset")
                    .semantics { contentDescription = "Reset caption style to Classic" },
            ) {
                Icon(
                    imageVector = Icons.Default.Block,
                    contentDescription = "Reset style",
                    tint = Color(0xFFB5B5BD),
                    modifier = Modifier.size(20.dp),
                )
            }
            Text(
                text = "Caption styles",
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f),
            )
            if (onDone != null) {
                IconButton(
                    onClick = onDone,
                    enabled = enabled,
                    modifier = Modifier
                        .testTag("caption-style-done")
                        .semantics { contentDescription = "Confirm caption style" },
                ) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = "Done",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp),
                    )
                }
            } else {
                Spacer(modifier = Modifier.width(48.dp))
            }
        }

        // 2-column grid of rounded dark preview cards
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            styles.chunked(2).forEach { pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    pair.forEach { style ->
                        CaptionStylePreviewCard(
                            style = style,
                            isSelected = style.id == selectedStyleId,
                            enabled = enabled,
                            onClick = { onSelectStyle(style.id) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (pair.size == 1) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }

        // Selected description
        val selectedStyle = CaptionStyles.find(selectedStyleId) ?: CaptionStyles.presets.first()
        Text(
            text = "${selectedStyle.name} — ${selectedStyle.description}",
            color = tokens.textTertiary,
            fontSize = 10.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 4.dp),
        )

        // Footer: "Apply to all" checkmark toggle matching reference screenshot
        if (showApplyToAll) Row(
            modifier = Modifier
                .fillMaxWidth()
                .minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(10.dp))
                .clickable(enabled = enabled) { onApplyToAllChange(!applyToAll) }
                .padding(horizontal = 6.dp, vertical = 6.dp)
                .testTag("caption-style-apply-all")
                .semantics {
                    contentDescription = "Apply selected caption style to all captions"
                    selected = applyToAll
                },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(if (applyToAll) Color(0xFFFE2C55) else Color.Transparent)
                    .border(
                        width = 1.5.dp,
                        color = if (applyToAll) Color(0xFFFE2C55) else Color(0xFF6B6B73),
                        shape = CircleShape,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                if (applyToAll) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(13.dp),
                    )
                }
            }
            Text(
                text = "Apply to all",
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}

@Composable
private fun CaptionStylePreviewCard(
    style: CaptionStyle,
    isSelected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cardShape = RoundedCornerShape(12.dp)
    val borderColor = if (isSelected) Color.White else Color(0xFF2B2B30)
    val borderWidth = if (isSelected) 2.dp else 1.dp

    Box(
        modifier = modifier
            .height(66.dp)
            .minimumInteractiveComponentSize()
            .clip(cardShape)
            .background(Color(0xFF212124))
            .border(borderWidth, borderColor, cardShape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp)
            .testTag("caption-style-card-${style.id}")
            .semantics {
                contentDescription = "${style.name} caption style"
                selected = isSelected
            },
        contentAlignment = if (style.id == CaptionStyles.CYAN_GLOW_POP_ID) {
            Alignment.CenterStart
        } else {
            Alignment.Center
        },
    ) {
        val textColor = Color(style.textColorArgb.toInt())
        val highlightColor = Color(style.highlightColorArgb.toInt())
        val fontStyle = if (style.isItalic) FontStyle.Italic else FontStyle.Normal
        val weight = when {
            style.fontWeight >= 900 -> FontWeight.Black
            style.fontWeight >= 800 -> FontWeight.ExtraBold
            style.fontWeight >= 700 -> FontWeight.Bold
            else -> FontWeight.SemiBold
        }
        val glowShadow = when {
            style.glowColorArgb != null -> Shadow(
                color = Color(style.glowColorArgb.toInt()),
                offset = Offset.Zero,
                blurRadius = 14f,
            )
            style.shadowColorArgb != null -> Shadow(
                color = Color(style.shadowColorArgb.toInt()),
                offset = Offset(0f, 2f),
                blurRadius = 6f,
            )
            else -> null
        }

        Column(
            horizontalAlignment = if (style.id == CaptionStyles.CYAN_GLOW_POP_ID) {
                Alignment.Start
            } else {
                Alignment.CenterHorizontally
            },
            verticalArrangement = Arrangement.Center,
        ) {
            when (style.id) {
                CaptionStyles.ELECTRIC_BLUE_PILL_ID -> {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(style.backgroundColorArgb.toInt()))
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                    ) {
                        Text(
                            text = style.sampleLine1,
                            color = textColor,
                            fontSize = 13.sp,
                            fontWeight = weight,
                            maxLines = 1,
                        )
                    }
                }
                CaptionStyles.PURPLE_ACTIVE_BOX_ID -> {
                    Text(
                        text = style.sampleLine1,
                        color = textColor,
                        fontSize = 11.sp,
                        fontWeight = weight,
                        maxLines = 1,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Text(
                            text = "IN",
                            color = textColor,
                            fontSize = 10.sp,
                            fontWeight = weight,
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(highlightColor)
                                .padding(horizontal = 4.dp, vertical = 1.dp),
                        ) {
                            Text(
                                text = style.sampleHighlightWord ?: "MOTION",
                                color = Color.White,
                                fontSize = 10.sp,
                                fontWeight = weight,
                            )
                        }
                    }
                }
                CaptionStyles.RED_HIGHLIGHT_SWEEP_ID -> {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(Color(style.backgroundColorArgb.toInt()))
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = style.sampleLine1,
                            color = textColor,
                            fontSize = 11.sp,
                            fontWeight = weight,
                            fontStyle = fontStyle,
                            maxLines = 1,
                        )
                    }
                }
                CaptionStyles.YELLOW_OUTLINE_POP_ID -> {
                    Box(contentAlignment = Alignment.Center) {
                        // Crisp dark outline preview matching strokeColorArgb in renderer
                        Text(
                            text = style.sampleLine1,
                            style = TextStyle(
                                color = Color(style.strokeColorArgb?.toInt() ?: 0xFF111111.toInt()),
                                fontSize = 16.sp,
                                fontWeight = weight,
                                shadow = Shadow(Color.Black, Offset(1f, 1f), 4f),
                            ),
                            maxLines = 1,
                        )
                        Text(
                            text = style.sampleLine1,
                            color = textColor,
                            fontSize = 15.sp,
                            fontWeight = weight,
                            maxLines = 1,
                        )
                    }
                }
                else -> {
                    val hasPill = style.background == CaptionStyleBackground.ROUNDED_BOX && !style.isScreenshotPreset
                    val content: @Composable () -> Unit = {
                        Column(horizontalAlignment = if (style.id == CaptionStyles.CYAN_GLOW_POP_ID) Alignment.Start else Alignment.CenterHorizontally) {
                            Text(
                                text = style.sampleLine1.takeIf { style.isScreenshotPreset } ?: style.name,
                                style = TextStyle(
                                    color = if (style.id == CaptionStyles.KARAOKE_FILL_ID) highlightColor else textColor,
                                    fontSize = if (style.sampleLine2.isEmpty()) 13.sp else 11.sp,
                                    fontWeight = weight,
                                    fontStyle = fontStyle,
                                    shadow = glowShadow,
                                ),
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (style.isScreenshotPreset && style.sampleLine2.isNotEmpty()) {
                                Text(
                                    text = style.sampleLine2,
                                    style = TextStyle(
                                        color = textColor,
                                        fontSize = 11.sp,
                                        fontWeight = weight,
                                        fontStyle = fontStyle,
                                        shadow = glowShadow,
                                    ),
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                    if (hasPill) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(Color(style.backgroundColorArgb.toInt()))
                                .padding(horizontal = 8.dp, vertical = 3.dp),
                        ) {
                            content()
                        }
                    } else {
                        content()
                    }
                }
            }
        }
    }
}
