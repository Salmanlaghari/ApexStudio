package com.apexstudio.app.ui.screens.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.presentation.viewmodel.isBackgroundRemovalSupported
import com.apexstudio.app.ui.theme.EditorPalette as ApexPalette
import kotlin.math.roundToInt

/**
 * Background Removal panel (PR-A preview matte; PR-B export matte;
 * PR-C edge controls).
 *
 * The per-clip enable switch, plus — while it is on — the PR-C edge
 * feather and spill-suppression sliders. Both controls apply to the
 * preview matte and the export bake through the same
 * MattePostProcessor math, so what the sliders show is what export
 * produces. The copy is explicit about what export does with the
 * cutout — exported video cannot store transparency, so the matte
 * is baked over black on export (see MatteExportBake.kt) instead of
 * ever being silently dropped.
 */
@Composable
fun BackgroundRemovalPanel(
    clip: MediaClip?,
    previewError: String?,
    onToggle: (Boolean) -> Unit,
    onFeatherChange: (Float) -> Unit,
    onSpillSuppressionChange: (Float) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
            .background(Color(0xFF141420))
            .border(1.dp, Color(0xFF2A2A3E), RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.AutoFixHigh,
                contentDescription = null,
                tint = ApexPalette.NeonCyan,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = "Background Removal",
                color = Color.White,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .padding(start = 8.dp)
                    .weight(1f)
            )
            IconButton(onClick = onClose) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Close",
                    tint = Color.White.copy(alpha = 0.7f)
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        when {
            clip == null -> {
                Text(
                    text = "Select a clip to remove its background.",
                    color = Color.White.copy(alpha = 0.7f),
                    fontSize = 12.sp
                )
            }
            !clip.isBackgroundRemovalSupported() -> {
                Text(
                    text = "Background removal works on videos on the main timeline only.",
                    color = Color.White.copy(alpha = 0.7f),
                    fontSize = 12.sp
                )
            }
            else -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Remove background in preview",
                        color = Color.White,
                        fontSize = 13.sp,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = clip.backgroundRemoval.enabled,
                        onCheckedChange = onToggle
                    )
                }
                if (clip.backgroundRemoval.enabled) {
                    Spacer(modifier = Modifier.height(6.dp))
                    // Material3 Slider spaces discrete values by
                    // range/(steps+1): steps=23 over 0..24 gives exact
                    // 1 px increments (the default 6 included), and
                    // steps=19 over 0..1 gives exact 0.05 increments
                    // (0.5 included). steps = intervals - 1, not the
                    // divisor itself.
                    BgEdgeSliderRow(
                        label = "Edge feather",
                        valueText = "${clip.backgroundRemoval.featherPx.roundToInt()} px",
                        value = clip.backgroundRemoval.featherPx,
                        onValueChange = onFeatherChange,
                        range = 0f..24f,
                        steps = 23
                    )
                    BgEdgeSliderRow(
                        label = "Spill suppression",
                        valueText = "${(clip.backgroundRemoval.spillSuppression * 100).roundToInt()}%",
                        value = clip.backgroundRemoval.spillSuppression,
                        onValueChange = onSpillSuppressionChange,
                        range = 0f..1f,
                        steps = 19
                    )
                }
                if (previewError != null) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = previewError,
                        color = Color(0xFFFF8080),
                        fontSize = 12.sp
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = "Applies to preview and export. Exported videos can't store transparency, " +
                "so the cutout is placed over black in the exported video.",
            color = Color.White.copy(alpha = 0.55f),
            fontSize = 11.sp
        )
    }
}

/** Label + value + slider row, following the WallpaperChromaPanel SliderRow pattern. */
@Composable
private fun BgEdgeSliderRow(
    label: String,
    valueText: String,
    value: Float,
    onValueChange: (Float) -> Unit,
    range: ClosedFloatingPointRange<Float>,
    steps: Int
) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = label,
                color = Color.White.copy(alpha = 0.82f),
                fontSize = 11.sp
            )
            Text(
                text = valueText,
                color = ApexPalette.NeonCyan,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            steps = steps,
            colors = SliderDefaults.colors(
                thumbColor = ApexPalette.NeonCyan,
                activeTrackColor = ApexPalette.NeonCyan,
                inactiveTrackColor = Color.White.copy(alpha = 0.18f)
            )
        )
    }
}
