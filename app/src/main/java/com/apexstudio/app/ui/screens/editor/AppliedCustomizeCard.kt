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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apexstudio.app.domain.model.GpuFilterConfig
import com.apexstudio.app.ui.theme.EditorPalette as ApexPalette
import kotlin.math.abs

@Composable
fun AppliedCustomizeCard(
    title: String,
    config: GpuFilterConfig,
    onConfigChange: (GpuFilterConfig) -> Unit,
    onStrength: (Float) -> Unit,
    onRemove: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strength = if (config.activeProfileId != null) config.profileIntensity else config.filterIntensity
    val shape = RoundedCornerShape(16.dp)

    Column(
        modifier = modifier
            .testTag("applied_customize_card")
            .clip(shape)
            .background(ApexPalette.BgGlass)
            .border(1.dp, ApexPalette.BorderGlass, shape)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Customize — $title",
                modifier = Modifier.weight(1f),
                color = ApexPalette.TextPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold
            )
            TextButton(
                onClick = onRemove,
                modifier = Modifier.testTag("customize_remove")
            ) {
                Text(
                    text = "Remove",
                    color = ApexPalette.TextSecondary,
                    fontSize = 12.sp
                )
            }
            Button(
                onClick = onDone,
                modifier = Modifier.testTag("customize_done"),
                colors = ButtonDefaults.buttonColors(
                    containerColor = ApexPalette.NeonCyan,
                    contentColor = Color.Black
                ),
                contentPadding = ButtonDefaults.ContentPadding
            ) {
                Text(
                    text = "Done",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            StrengthChip(
                label = "Halka",
                selected = abs(strength - 0.4f) <= 0.01f,
                testTag = "customize_halka",
                onClick = { onStrength(0.4f) },
                modifier = Modifier.weight(1f)
            )
            StrengthChip(
                label = "Darmiyana",
                selected = abs(strength - 0.7f) <= 0.01f,
                testTag = "customize_darmiyana",
                onClick = { onStrength(0.7f) },
                modifier = Modifier.weight(1f)
            )
            StrengthChip(
                label = "Full",
                selected = abs(strength - 1f) <= 0.01f,
                testTag = "customize_full",
                onClick = { onStrength(1f) },
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(4.dp))

        CustomizeSlider(
            label = "Strength",
            valueText = "${(strength * 100).toInt()}%",
            value = strength,
            range = 0f..1f,
            testTag = "customize_strength_slider",
            onChange = onStrength
        )
        CustomizeSlider(
            label = "Saturation",
            valueText = "${(config.saturation * 100).toInt()}%",
            value = config.saturation,
            range = 0f..2.5f,
            testTag = "customize_saturation_slider",
            onChange = { onConfigChange(config.copy(saturation = it)) }
        )
        CustomizeSlider(
            label = "Contrast",
            valueText = "${(config.contrast * 100).toInt()}%",
            value = config.contrast,
            range = 0.5f..2f,
            testTag = "customize_contrast_slider",
            onChange = { onConfigChange(config.copy(contrast = it)) }
        )
        CustomizeSlider(
            label = "Warmth",
            valueText = "${config.temperature.toInt()}K",
            value = config.temperature,
            range = 3000f..8000f,
            testTag = "customize_warmth_slider",
            onChange = { onConfigChange(config.copy(temperature = it)) }
        )
        CustomizeSlider(
            label = "Sharpness",
            valueText = "${(config.sharpness * 100).toInt()}%",
            value = config.sharpness,
            range = 0f..1f,
            testTag = "customize_sharpness_slider",
            onChange = { onConfigChange(config.copy(sharpness = it)) }
        )
        CustomizeSlider(
            label = "Clarity",
            valueText = "${(config.clarity * 100).toInt()}%",
            value = config.clarity,
            range = 0f..1f,
            testTag = "customize_clarity_slider",
            onChange = { onConfigChange(config.copy(clarity = it)) }
        )
    }
}

@Composable
private fun StrengthChip(
    label: String,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .testTag(testTag)
            .clip(RoundedCornerShape(20.dp))
            .background(if (selected) ApexPalette.NeonCyan else ApexPalette.BgElevated)
            .clickable { onClick() }
            .padding(vertical = 6.dp, horizontal = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (selected) Color.Black else ApexPalette.TextPrimary,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
        )
    }
}

@Composable
private fun CustomizeSlider(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    testTag: String,
    onChange: (Float) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                modifier = Modifier.weight(1f),
                color = ApexPalette.TextPrimary,
                fontSize = 11.sp
            )
            Text(
                text = valueText,
                color = ApexPalette.TextSecondary,
                fontSize = 11.sp
            )
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range,
            modifier = Modifier
                .fillMaxWidth()
                .height(26.dp)
                .testTag(testTag),
            colors = SliderDefaults.colors(
                thumbColor = ApexPalette.NeonCyan,
                activeTrackColor = ApexPalette.NeonCyan,
                inactiveTrackColor = ApexPalette.BorderGlass
            )
        )
    }
}
