package com.apex.editor.ui.v2

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

@Composable
fun ToolsSheetV2(
    modifier: Modifier = Modifier,
    onResetClick: () -> Unit = {},
    onDoneClick: () -> Unit = {}
) {
    var brightness by remember { mutableFloatStateOf(12f) }
    var contrast by remember { mutableFloatStateOf(8f) }
    var saturation by remember { mutableFloatStateOf(15f) }
    var temperature by remember { mutableFloatStateOf(-4f) }

    val sheetShape = RoundedCornerShape(
        topStart = ApexDimensV2.SheetTopRadius,
        topEnd = ApexDimensV2.SheetTopRadius
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(380.dp)
            .shadow(
                elevation = 20.dp,
                shape = sheetShape,
                ambientColor = ApexColorsV2.AmbientGlowCyan,
                spotColor = ApexColorsV2.AmbientGlowCyan
            )
            .clip(sheetShape)
            .background(ApexColorsV2.GlassSurfaceDense)
            .border(BorderStroke(1.dp, ApexColorsV2.GlassBorderBright), sheetShape)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            // Drag Handle
            Box(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .width(40.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(Color(0x38FFFFFF))
            )

            Spacer(modifier = Modifier.height(10.dp))

            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Reset",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = ApexColorsV2.TextMuted,
                    modifier = Modifier.clickable {
                        brightness = 0f
                        contrast = 0f
                        saturation = 0f
                        temperature = 0f
                        onResetClick()
                    }
                )

                Text(
                    text = "Adjust / Colour",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = ApexColorsV2.TextPrimary
                )

                Text(
                    text = "Done",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = ApexColorsV2.CyanAccent,
                    modifier = Modifier.clickable { onDoneClick() }
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Sliders
            AdjustSliderRowV2(
                label = "Brightness",
                value = brightness,
                onValueChange = { brightness = it }
            )
            AdjustSliderRowV2(
                label = "Contrast",
                value = contrast,
                onValueChange = { contrast = it }
            )
            AdjustSliderRowV2(
                label = "Saturation",
                value = saturation,
                onValueChange = { saturation = it }
            )
            AdjustSliderRowV2(
                label = "Temperature",
                value = temperature,
                onValueChange = { temperature = it }
            )
        }
    }
}

@Composable
private fun AdjustSliderRowV2(
    label: String,
    value: Float,
    onValueChange: (Float) -> Unit
) {
    val intVal = value.roundToInt()
    val formatted = if (intVal > 0) "+$intVal" else "$intVal"

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = ApexColorsV2.TextSecondary
            )
            Text(
                text = formatted,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = ApexColorsV2.CyanAccent
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = -100f..100f,
            colors = SliderDefaults.colors(
                thumbColor = ApexColorsV2.TextPrimary,
                activeTrackColor = ApexColorsV2.CyanAccent,
                inactiveTrackColor = Color(0xFF1E2438)
            )
        )
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF04050A, widthDp = 390)
@Composable
private fun ToolsSheetV2Preview() {
    ApexThemeV2 {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(ApexColorsV2.ScreenBackgroundBrush)
                .padding(top = 40.dp),
            contentAlignment = Alignment.BottomCenter
        ) {
            ToolsSheetV2()
        }
    }
}
