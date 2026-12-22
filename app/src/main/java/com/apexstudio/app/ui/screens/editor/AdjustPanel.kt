package com.apexstudio.app.ui.screens.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apexstudio.app.domain.model.VideoAdjustments
import com.apexstudio.app.domain.model.HslColorRange
import com.apexstudio.app.ui.theme.EditorPalette as ApexPalette

private data class AdjustItem(
    val id: String,
    val label: String,
    val iconEmoji: String,
    val valueRange: ClosedFloatingPointRange<Float>,
    val step: Float,
    val getValue: (VideoAdjustments) -> Float,
    val updateValue: (VideoAdjustments, Float) -> VideoAdjustments,
    val formatValue: (Float) -> String = { "%.0f".format(it * 100) }
)

/**
 * Adjustment tabs (photo-editor parity easy layout).
 * Tone = light/exposure controls, Colours = global color controls,
 * HSL = selective color ranges, Details = sharpness/texture controls.
 */
private enum class AdjustTab(val title: String) {
    TONE("Tone"),
    COLOURS("Colours"),
    HSL("HSL"),
    DETAILS("Details")
}

private val ADJUST_ITEMS = listOf(
    // ---- Tone ----
    AdjustItem("hdr", "SDR Tone Map", "✨", 0f..1f, 0.05f, { it.hdr }, { a, v -> a.copy(hdr = v.coerceIn(0f, 1f)) }, { "%.0f%%".format(it * 100) }),
    AdjustItem("brilliance", "Brilliance", "🌟", -1f..1f, 0.05f, { it.brilliance }, { a, v -> a.copy(brilliance = v.coerceIn(-1f, 1f)) }, { "%+.0f".format(it * 100) }),
    AdjustItem("exposure", "Exposure", "📸", -1f..1f, 0.05f, { it.exposure }, { a, v -> a.copy(exposure = v.coerceIn(-1f, 1f)) }, { "%+.0f".format(it * 100) }),
    AdjustItem("brightness", "Brightness", "☀️", -1f..1f, 0.05f, { it.brightness }, { a, v -> a.copy(brightness = v.coerceIn(-1f, 1f)) }, { "%+.0f".format(it * 100) }),
    AdjustItem("contrast", "Contrast", "🌓", 0f..2f, 0.05f, { it.contrast }, { a, v -> a.copy(contrast = v.coerceIn(0f, 2f)) }, { "%.0f%%".format(it * 100) }),
    AdjustItem("lightness", "Lightness", "💡", -1f..1f, 0.05f, { it.lightness }, { a, v -> a.copy(lightness = v.coerceIn(-1f, 1f)) }, { "%+.0f".format(it * 100) }),
    AdjustItem("highlights", "Highlights", "🔆", -1f..1f, 0.05f, { it.highlights }, { a, v -> a.copy(highlights = v.coerceIn(-1f, 1f)) }, { "%+.0f".format(it * 100) }),
    AdjustItem("shadows", "Shadows", "🌘", -1f..1f, 0.05f, { it.shadows }, { a, v -> a.copy(shadows = v.coerceIn(-1f, 1f)) }, { "%+.0f".format(it * 100) }),
    AdjustItem("whites", "Whites", "⬜", -1f..1f, 0.05f, { it.whites }, { a, v -> a.copy(whites = v.coerceIn(-1f, 1f)) }, { "%+.0f".format(it * 100) }),
    AdjustItem("blacks", "Blacks", "⬛", -1f..1f, 0.05f, { it.blacks }, { a, v -> a.copy(blacks = v.coerceIn(-1f, 1f)) }, { "%+.0f".format(it * 100) }),
    // ---- Colours ----
    AdjustItem("saturation", "Saturation", "🎨", 0f..2f, 0.05f, { it.saturation }, { a, v -> a.copy(saturation = v.coerceIn(0f, 2f)) }, { "%.0f%%".format(it * 100) }),
    AdjustItem("vibrance", "Vibrance", "🌈", -1f..1f, 0.05f, { it.vibrance }, { a, v -> a.copy(vibrance = v.coerceIn(-1f, 1f)) }, { "%+.0f".format(it * 100) }),
    AdjustItem("temp", "Warmth", "🌡️", -1f..1f, 0.05f, { it.temperature }, { a, v -> a.copy(temperature = v.coerceIn(-1f, 1f)) }, { "%+.0f".format(it * 100) }),
    AdjustItem("tint", "Tint", "🌸", -1f..1f, 0.05f, { it.tint }, { a, v -> a.copy(tint = v.coerceIn(-1f, 1f)) }, { "%+.0f".format(it * 100) }),
    AdjustItem("hue", "Hue", "🔄", -180f..180f, 1f, { it.hue }, { a, v -> a.copy(hue = v.coerceIn(-180f, 180f)) }, { "%+.0f°".format(it) }),
    // ---- Details ----
    AdjustItem("sharpness", "Sharpness", "🔪", 0f..1f, 0.05f, { it.sharpness }, { a, v -> a.copy(sharpness = v.coerceIn(0f, 1f)) }, { "%.0f%%".format(it * 100) }),
    AdjustItem("clarity", "Clarity", "💎", -1f..1f, 0.05f, { it.clarity }, { a, v -> a.copy(clarity = v.coerceIn(-1f, 1f)) }, { "%+.0f".format(it * 100) }),
    AdjustItem("denoise", "De-noise", "🔇", 0f..1f, 0.05f, { it.denoise }, { a, v -> a.copy(denoise = v.coerceIn(0f, 1f)) }, { "%.0f%%".format(it * 100) }),
    AdjustItem("vignette", "Vignette", "🎯", 0f..1f, 0.05f, { it.vignette }, { a, v -> a.copy(vignette = v.coerceIn(0f, 1f)) }, { "%.0f%%".format(it * 100) }),
    AdjustItem("grain", "Film Grain", "📽️", 0f..1f, 0.05f, { it.grain }, { a, v -> a.copy(grain = v.coerceIn(0f, 1f)) }, { "%.0f%%".format(it * 100) }),
    AdjustItem("fade", "Fade", "🌫️", 0f..1f, 0.05f, { it.fade }, { a, v -> a.copy(fade = v.coerceIn(0f, 1f)) }, { "%.0f%%".format(it * 100) })
)

/** Maps each tab to its tool ids, in display order. */
private val TAB_TOOLS: Map<AdjustTab, List<String>> = mapOf(
    AdjustTab.TONE to listOf("hdr", "brilliance", "exposure", "brightness", "contrast", "lightness", "highlights", "shadows", "whites", "blacks"),
    AdjustTab.COLOURS to listOf("saturation", "vibrance", "temp", "tint", "hue"),
    AdjustTab.DETAILS to listOf("sharpness", "clarity", "denoise", "vignette", "grain", "fade")
)

private val ITEM_BY_ID: Map<String, AdjustItem> = ADJUST_ITEMS.associateBy { it.id }

private fun defaultFor(item: AdjustItem): Float = when (item.id) {
    "contrast", "saturation" -> 1f
    else -> 0f
}

private fun isModified(item: AdjustItem, adjustments: VideoAdjustments): Boolean {
    val v = item.getValue(adjustments)
    return v != defaultFor(item)
}

@Composable
fun AdjustPanel(
    adjustments: VideoAdjustments,
    onUpdate: ((VideoAdjustments) -> VideoAdjustments) -> Unit,
    onReset: () -> Unit,
    onResetAll: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    compareMode: Boolean = false,
    onToggleCompare: () -> Unit = {}
) {
    var activeTab by remember { mutableStateOf(AdjustTab.TONE) }
    var selectedAdjustId by remember { mutableStateOf("hdr") }

    val tabItems = TAB_TOOLS[activeTab].orEmpty().mapNotNull { ITEM_BY_ID[it] }
    val activeItem = ITEM_BY_ID[selectedAdjustId] ?: tabItems.firstOrNull() ?: ADJUST_ITEMS.first()
    val currentValue = activeItem.getValue(adjustments)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
            .background(
                Brush.verticalGradient(
                    listOf(
                        ApexPalette.BgSurface.copy(alpha = 0.98f),
                        ApexPalette.BgBase.copy(alpha = 0.98f)
                    )
                )
            )
            .border(
                1.dp,
                Brush.horizontalGradient(
                    listOf(Color.White.copy(alpha = 0.08f), Color.White.copy(alpha = 0.08f))
                ),
                RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
            )
            // Keep the sheet inside the usable window on short devices; the
            // overlay host applies status/navigation-bar insets, and this
            // scroll container keeps the preset row reachable above them.
            .heightIn(max = 480.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        // TOP HEADER: Title + Active status + Reset All + Close
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(ApexPalette.NeonCyan.copy(alpha = 0.15f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Default.Tune,
                        contentDescription = null,
                        tint = ApexPalette.NeonCyan,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            "Pro Color & Light Adjust",
                            color = ApexPalette.TextPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                        if (!adjustments.isDefault) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(ApexPalette.NeonCyan.copy(alpha = 0.2f))
                                    .padding(horizontal = 5.dp, vertical = 1.dp)
                            ) {
                                Text("ACTIVE", color = ApexPalette.NeonCyan, fontSize = 8.sp, fontWeight = FontWeight.Black)
                            }
                        }
                    }
                    Text(
                        "${ADJUST_ITEMS.size} global + ${HslColorRange.values().size * 3} HSL",
                        color = ApexPalette.TextTertiary,
                        fontSize = 9.sp
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (compareMode) ApexPalette.NeonCyan.copy(alpha = 0.2f) else ApexPalette.BgElevated)
                        .border(0.5.dp, ApexPalette.NeonCyan.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                        .clickable { onToggleCompare() }
                        .heightIn(min = 48.dp)
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                        .testTag("adjust_compare_toggle")
                ) {
                    Text(
                        if (compareMode) "After" else "Before",
                        color = ApexPalette.NeonCyan,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(ApexPalette.BgElevated)
                        .border(0.5.dp, ApexPalette.NeonPink.copy(alpha = 0.4f), RoundedCornerShape(8.dp))
                        .clickable { onResetAll() }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(Icons.Default.Refresh, contentDescription = null, tint = ApexPalette.NeonPink, modifier = Modifier.size(12.dp))
                        Text("Reset All", color = ApexPalette.NeonPink, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(ApexPalette.BgElevated)
                        .clickable { onClose() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Close, contentDescription = "Close", tint = ApexPalette.TextSecondary, modifier = Modifier.size(15.dp))
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        // TAB ROW: Tone | Colours | HSL | Details
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            AdjustTab.values().forEach { tab ->
                val isActive = tab == activeTab
                val modifiedCount = if (tab == AdjustTab.HSL) {
                    if (adjustments.selectiveHsl.isDefault) 0 else 1
                } else {
                    TAB_TOOLS[tab].orEmpty().count { id ->
                        ITEM_BY_ID[id]?.let { isModified(it, adjustments) } == true
                    }
                }
                Column(
                    modifier = Modifier
                        .clickable {
                            activeTab = tab
                            val tabTools = TAB_TOOLS[tab].orEmpty()
                            if (tabTools.isNotEmpty() && selectedAdjustId !in tabTools) {
                                selectedAdjustId = tabTools.first()
                            }
                        }
                        .padding(bottom = 2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            tab.title,
                            color = if (isActive) ApexPalette.TextPrimary else ApexPalette.TextSecondary,
                            fontSize = 14.sp,
                            fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal
                        )
                        if (modifiedCount > 0) {
                            Box(
                                modifier = Modifier
                                    .size(16.dp)
                                    .clip(CircleShape)
                                    .background(ApexPalette.NeonAmber.copy(alpha = 0.25f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    "$modifiedCount",
                                    color = ApexPalette.NeonAmber,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Box(
                        modifier = Modifier
                            .height(2.dp)
                            .width(48.dp)
                            .clip(RoundedCornerShape(1.dp))
                            .background(
                                if (isActive) ApexPalette.NeonCyan
                                else Color.Transparent
                            )
                    )
                }
            }
        }

        Spacer(Modifier.height(4.dp))

        if (activeTab == AdjustTab.HSL) {
            SelectiveHslControls(adjustments.selectiveHsl) { update ->
                onUpdate { current -> current.copy(selectiveHsl = update(current.selectiveHsl)) }
            }
            Spacer(Modifier.height(8.dp))
            HslAreaControls(adjustments.hslArea) { area ->
                onUpdate { current -> current.copy(hslArea = area) }
            }
        } else {
            // TOOL GRID for Tone, Colours or Details.
            Text(
                "SELECT PARAMETER (${tabItems.size} TOOLS)",
                color = ApexPalette.TextSecondary,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.8.sp
            )
            Spacer(Modifier.height(4.dp))

        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items(tabItems, key = { it.id }) { item ->
                val isSelected = item.id == selectedAdjustId
                val valForDisplay = item.getValue(adjustments)
                val modified = isModified(item, adjustments)

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            if (isSelected) ApexPalette.NeonCyan.copy(alpha = 0.22f)
                            else ApexPalette.BgElevated
                        )
                        .border(
                            1.5.dp,
                            if (isSelected) ApexPalette.NeonCyan
                            else if (modified) ApexPalette.NeonAmber
                            else ApexPalette.BorderGlass,
                            RoundedCornerShape(10.dp)
                        )
                        .clickable { selectedAdjustId = item.id }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Text(item.iconEmoji, fontSize = 12.sp)
                        Column(horizontalAlignment = Alignment.Start) {
                            Text(
                                item.label,
                                color = if (isSelected) ApexPalette.NeonCyan else ApexPalette.TextPrimary,
                                fontSize = 10.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold
                            )
                            Text(
                                item.formatValue(valForDisplay),
                                color = if (modified) ApexPalette.NeonAmber else ApexPalette.TextTertiary,
                                fontSize = 8.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        // Selected Adjustment Slider + Stepper Controls + Current Value
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(ApexPalette.BgBase)
                .border(1.dp, ApexPalette.BorderGlass, RoundedCornerShape(12.dp))
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(activeItem.iconEmoji, fontSize = 14.sp)
                    Text(
                        activeItem.label,
                        color = ApexPalette.NeonCyan,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.testTag("adjust_active_tool_title")
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    // Reset single parameter button
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(ApexPalette.BgElevated)
                            .clickable {
                                onUpdate { current -> activeItem.updateValue(current, defaultFor(activeItem)) }
                            }
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text("Reset", color = ApexPalette.TextSecondary, fontSize = 9.sp)
                    }

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(0xFF1A1A20))
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text(
                            activeItem.formatValue(liveSliderValue),
                            color = ApexPalette.NeonCyan,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            if (activeItem.id == "hdr") {
                Text(
                    "SDR-style tone-map only; it does not create HDR video.",
                    color = ApexPalette.TextSecondary,
                    fontSize = 9.sp
                )
            }

            Spacer(Modifier.height(4.dp))

            // Zero-latency CapCut slider: tracks finger immediately, commits cleanly.
            // Keyed on activeItem.id only so a committed currentValue never resets a live drag.
            var liveSliderValue by remember(activeItem.id) { mutableFloatStateOf(currentValue) }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // Minus button
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF1A1A20))
                        .clickable {
                            val nextVal = (liveSliderValue - activeItem.step).coerceIn(activeItem.valueRange)
                            liveSliderValue = nextVal
                            onUpdate { current -> activeItem.updateValue(current, nextVal) }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text("−", color = ApexPalette.TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }

                Slider(
                    value = liveSliderValue,
                    onValueChange = { newValue ->
                        liveSliderValue = newValue
                        onUpdate { current -> activeItem.updateValue(current, newValue) }
                    },
                    onValueChangeFinished = {
                        onUpdate { current -> activeItem.updateValue(current, liveSliderValue) }
                    },
                    valueRange = activeItem.valueRange,
                    colors = SliderDefaults.colors(
                        thumbColor = Color.White,
                        activeTrackColor = ApexPalette.NeonCyan,
                        inactiveTrackColor = Color(0xFF26262E)
                    ),
                    modifier = Modifier.weight(1f)
                )

                // Plus button
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(ApexPalette.BgElevated)
                        .border(1.dp, ApexPalette.BorderGlass, CircleShape)
                        .clickable {
                            val nextVal = (currentValue + activeItem.step).coerceIn(activeItem.valueRange)
                            onUpdate { current -> activeItem.updateValue(current, nextVal) }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Add", tint = ApexPalette.TextPrimary, modifier = Modifier.size(16.dp))
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        }

        // Quick Preset Color Grade Buttons
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val presets = listOf(
                "✨ Auto SDR" to {
                    onUpdate {
                        it.copy(hdr = 0.65f, contrast = 1.15f, saturation = 1.12f, highlights = -0.1f, shadows = 0.15f)
                    }
                },
                "🌅 Warm Sun" to {
                    onUpdate {
                        it.copy(temperature = 0.35f, brilliance = 0.15f, highlights = -0.1f, vignette = 0.2f)
                    }
                },
                "❄️ Cool Punch" to {
                    onUpdate {
                        it.copy(temperature = -0.25f, contrast = 1.2f, saturation = 1.1f, sharpness = 0.25f)
                    }
                },
                "🎞️ Vintage Film" to {
                    onUpdate {
                        it.copy(fade = 0.35f, grain = 0.4f, temperature = 0.15f, contrast = 0.95f)
                    }
                }
            )

            presets.forEach { (name, action) ->
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(ApexPalette.BgElevated)
                        .border(0.5.dp, ApexPalette.BorderGlass, RoundedCornerShape(8.dp))
                        .clickable { action() }
                        .padding(vertical = 5.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        name,
                        color = ApexPalette.TextPrimary,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
            }
        }
    }
}
