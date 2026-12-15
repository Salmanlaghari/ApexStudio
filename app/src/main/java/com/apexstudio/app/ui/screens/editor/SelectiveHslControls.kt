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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apexstudio.app.domain.model.HslBandAdjustment
import com.apexstudio.app.domain.model.HslColorRange
import com.apexstudio.app.domain.model.SelectiveHslAdjustments
import com.apexstudio.app.ui.theme.EditorPalette as ApexPalette

@Composable
internal fun SelectiveHslControls(
    adjustments: SelectiveHslAdjustments,
    onUpdate: ((SelectiveHslAdjustments) -> SelectiveHslAdjustments) -> Unit
) {
    var selectedRange by remember { mutableStateOf(HslColorRange.ALL) }
    val selectedAdjustment = adjustments.forRange(selectedRange)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(ApexPalette.BgBase)
            .border(1.dp, ApexPalette.BorderGlass, RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("Selective HSL", color = ApexPalette.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Text(
                    "All sab rangon par, rang wale uske upar add hote hain",
                    color = ApexPalette.TextSecondary,
                    fontSize = 10.sp
                )
            }
            Text(
                "Reset ${selectedRange.displayName}",
                color = ApexPalette.NeonCyan,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .clip(RoundedCornerShape(7.dp))
                    .background(ApexPalette.NeonCyan.copy(alpha = 0.12f))
                    .clickable {
                        onUpdate { current -> current.updateRange(selectedRange) { HslBandAdjustment() } }
                    }
                    .heightIn(min = 48.dp)
                    .padding(horizontal = 9.dp, vertical = 6.dp)
                    .testTag("hsl_reset_range")
            )
        }

        Spacer(Modifier.height(8.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("hsl_color_range_row")
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            HslColorRange.values().forEach { range ->
                val selected = range == selectedRange
                Column(
                    modifier = Modifier
                        .width(48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (selected) ApexPalette.NeonCyan.copy(alpha = 0.14f) else ApexPalette.BgElevated)
                        .border(
                            1.dp,
                            if (selected) ApexPalette.NeonCyan else ApexPalette.BorderGlass,
                            RoundedCornerShape(10.dp)
                        )
                        .clickable { selectedRange = range }
                        .padding(vertical = 7.dp)
                        .testTag("hsl_range_${range.name.lowercase()}"),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    ColorRangeSwatch(range = range, selected = selected)
                    Text(
                        range.displayName,
                        color = if (selected) ApexPalette.NeonCyan else ApexPalette.TextSecondary,
                        fontSize = 9.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        HslSliderRow(
            id = "hue",
            title = "Hue Shift",
            value = selectedAdjustment.hueShift.coerceIn(-180f, 180f),
            range = -180f..180f,
            formatted = "%+.0f°".format(selectedAdjustment.hueShift.coerceIn(-180f, 180f)),
            onValueChange = { value ->
                onUpdate { current -> current.updateRange(selectedRange) { it.copy(hueShift = value.coerceIn(-180f, 180f)) } }
            }
        )
        HslSliderRow(
            id = "saturation",
            title = "Saturation",
            value = selectedAdjustment.saturation.coerceIn(-1f, 1f),
            range = -1f..1f,
            formatted = "%+.0f%%".format(selectedAdjustment.saturation.coerceIn(-1f, 1f) * 100f),
            onValueChange = { value ->
                onUpdate { current -> current.updateRange(selectedRange) { it.copy(saturation = value.coerceIn(-1f, 1f)) } }
            }
        )
        HslSliderRow(
            id = "lightness",
            title = "Lightness",
            value = selectedAdjustment.lightness.coerceIn(-1f, 1f),
            range = -1f..1f,
            formatted = "%+.0f%%".format(selectedAdjustment.lightness.coerceIn(-1f, 1f) * 100f),
            onValueChange = { value ->
                onUpdate { current -> current.updateRange(selectedRange) { it.copy(lightness = value.coerceIn(-1f, 1f)) } }
            }
        )
    }
}

@Composable
private fun ColorRangeSwatch(range: HslColorRange, selected: Boolean) {
    val color = when (range) {
        HslColorRange.ALL -> Color(0xFFFFFFFF)
        HslColorRange.RED -> Color(0xFFFF5267)
        HslColorRange.YELLOW -> Color(0xFFF4D34E)
        HslColorRange.GREEN -> Color(0xFF54D68A)
        HslColorRange.CYAN -> Color(0xFF43CED6)
        HslColorRange.BLUE -> Color(0xFF5C8BFF)
        HslColorRange.MAGENTA -> Color(0xFFE16AD6)
    }
    Spacer(
        modifier = Modifier
            .size(20.dp)
            .clip(CircleShape)
            .background(color)
            .border(if (selected) 2.dp else 1.dp, if (selected) ApexPalette.TextPrimary else color.copy(alpha = 0.5f), CircleShape)
    )
}

@Composable
private fun HslSliderRow(
    id: String,
    title: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    formatted: String,
    onValueChange: (Float) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(title, color = ApexPalette.TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            Text(formatted, color = ApexPalette.NeonCyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
        Box(
            modifier = Modifier
                .testTag("hsl_${id}_touch_target")
                .minimumInteractiveComponentSize()
                .fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            Slider(
                value = value,
                onValueChange = onValueChange,
                valueRange = range,
                colors = SliderDefaults.colors(
                    thumbColor = ApexPalette.NeonCyan,
                    activeTrackColor = ApexPalette.NeonCyan,
                    inactiveTrackColor = ApexPalette.BgElevated
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("hsl_${id}_slider")
            )
        }
    }
}

/**
 * Manual area selection for selective HSL: colour changes apply only
 * inside the selected area, the rest of the video stays the same.
 */
@Composable
internal fun HslAreaControls(
    area: com.apexstudio.app.domain.model.HslAreaMask,
    onUpdate: (com.apexstudio.app.domain.model.HslAreaMask) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(ApexPalette.BgBase)
            .border(1.dp, ApexPalette.BorderGlass, RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag("hsl_area_controls")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    "Area select karo — sirf wahi rang badlega",
                    color = ApexPalette.TextPrimary, fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    if (area.enabled) "Baqi video bilkul same rahegi"
                    else "Off = poori video par HSL",
                    color = ApexPalette.TextSecondary, fontSize = 10.sp
                )
            }
            Text(
                if (area.enabled) "Area ON" else "Area OFF",
                color = ApexPalette.NeonCyan, fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .clip(RoundedCornerShape(7.dp))
                    .background(ApexPalette.NeonCyan.copy(alpha = 0.12f))
                    .clickable { onUpdate(area.copy(enabled = !area.enabled)) }
                    .heightIn(min = 48.dp)
                    .padding(horizontal = 10.dp, vertical = 6.dp)
                    .testTag("hsl_area_toggle")
            )
        }
        if (area.enabled) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(0 to "Gol (ellipse)", 1 to "Chakor (rect)").forEach { (shape, label) ->
                    Text(
                        label,
                        color = if (area.shape == shape) ApexPalette.NeonCyan
                        else ApexPalette.TextSecondary,
                        fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(7.dp))
                            .background(
                                if (area.shape == shape)
                                    ApexPalette.NeonCyan.copy(alpha = 0.14f)
                                else ApexPalette.BgElevated
                            )
                            .clickable { onUpdate(area.copy(shape = shape)) }
                            .heightIn(min = 48.dp)
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                            .testTag("hsl_area_shape_$shape")
                    )
                }
                Text(
                    if (area.invert) "Invert ON — bahar wala hissa"
                    else "Invert — bahar wala hissa",
                    color = if (area.invert) ApexPalette.NeonCyan
                    else ApexPalette.TextSecondary,
                    fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(7.dp))
                        .background(
                            if (area.invert)
                                ApexPalette.NeonCyan.copy(alpha = 0.18f)
                            else ApexPalette.BgElevated
                        )
                        .border(
                            1.dp,
                            if (area.invert) ApexPalette.NeonCyan
                            else ApexPalette.BorderGlass,
                            RoundedCornerShape(7.dp)
                        )
                        .clickable { onUpdate(area.copy(invert = !area.invert)) }
                        .heightIn(min = 48.dp)
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                        .testTag("hsl_area_invert")
                )
            }
            Text(
                when {
                    area.invert ->
                        "Invert ON hai: rang area ke BAHAR badlega, andar wala hissa same rahega."
                    else ->
                        "Rang sirf area ke ANDAR badlega. Video par area ko ungli se drag karke jagah badlo, kone se size."
                },
                color = ApexPalette.TextSecondary, fontSize = 10.sp,
                modifier = Modifier.padding(vertical = 4.dp)
                    .testTag("hsl_area_invert_hint")
            )
            HslSliderRow("area_strength", "Asar — halka rakho (strength)",
                area.strength, 0f..1f,
                "${(area.strength * 100).toInt()}%") {
                onUpdate(area.copy(strength = it))
            }
            HslSliderRow("area_x", "Area left–right", area.centerX, 0f..1f,
                "${(area.centerX * 100).toInt()}%") {
                onUpdate(area.copy(centerX = it))
            }
            HslSliderRow("area_y", "Area upar–neeche", area.centerY, 0f..1f,
                "${(area.centerY * 100).toInt()}%") {
                onUpdate(area.copy(centerY = it))
            }
            HslSliderRow("area_w", "Area width", area.width, 0.05f..1f,
                "${(area.width * 100).toInt()}%") {
                onUpdate(area.copy(width = it))
            }
            HslSliderRow("area_h", "Area height", area.height, 0.05f..1f,
                "${(area.height * 100).toInt()}%") {
                onUpdate(area.copy(height = it))
            }
            HslSliderRow("area_feather", "Kinara soft — feather (zyada = zyada soft)", area.feather, 0f..0.5f,
                "${(area.feather * 100).toInt()}%") {
                onUpdate(area.copy(feather = it))
            }
        }
    }
}
