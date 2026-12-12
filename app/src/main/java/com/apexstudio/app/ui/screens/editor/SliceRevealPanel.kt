package com.apexstudio.app.ui.screens.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apexstudio.app.domain.model.SliceDirection
import com.apexstudio.app.domain.model.SliceRevealMath
import com.apexstudio.app.domain.model.SliceRevealSettings
import com.apexstudio.app.ui.theme.EditorPalette as ApexPalette

@Composable
fun SliceRevealPreviewOverlay(
    settings: SliceRevealSettings,
    localMs: Long,
    modifier: Modifier = Modifier
) {
    val sanitized = settings.sanitized()
    if (!sanitized.enabled || localMs < 0L || localMs >= sanitized.durationMs) return

    val backgroundColor = Color(sanitized.backgroundArgb)

    Canvas(modifier = modifier) {
        val columns = sanitized.columns
        val columnWidth = size.width / columns.toFloat()
        val fullHeight = size.height

        for (index in 0 until columns) {
            val frac = SliceRevealMath.columnReveal(sanitized, index, localMs)
            val x = index.toFloat() * columnWidth

            when (sanitized.direction) {
                SliceDirection.DROP -> {
                    val coverHeight = (1f - frac) * fullHeight
                    if (coverHeight > 0f) {
                        drawRect(
                            color = backgroundColor,
                            topLeft = Offset(x, fullHeight - coverHeight),
                            size = Size(columnWidth + 1f, coverHeight)
                        )
                    }
                }
                SliceDirection.RISE -> {
                    val coverHeight = (1f - frac) * fullHeight
                    if (coverHeight > 0f) {
                        drawRect(
                            color = backgroundColor,
                            topLeft = Offset(x, 0f),
                            size = Size(columnWidth + 1f, coverHeight)
                        )
                    }
                }
                SliceDirection.STAND -> {
                    val alpha = (1f - frac).coerceIn(0f, 1f)
                    if (alpha > 0f) {
                        drawRect(
                            color = backgroundColor.copy(alpha = alpha),
                            topLeft = Offset(x, 0f),
                            size = Size(columnWidth + 1f, fullHeight)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun SliceRevealPanel(
    settings: SliceRevealSettings,
    onChange: (SliceRevealSettings) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val sanitized = settings.sanitized()
    val backgroundChoices = listOf(
        "Black" to 0xFF000000.toInt(),
        "White" to 0xFFFFFFFF.toInt(),
        "Dark blue" to 0xFF0B1D3A.toInt(),
        "Deep red" to 0xFF4A0E0E.toInt()
    )
    val directionChoices = listOf(
        SliceDirection.DROP to "Drop",
        SliceDirection.RISE to "Rise",
        SliceDirection.STAND to "Stand"
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
            .background(ApexPalette.BgElevated)
            .padding(horizontal = 20.dp, vertical = 18.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Slice Reveal",
                    color = ApexPalette.TextPrimary,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Video tukron (columns) mein khulta hai — ek tap, ready intro.",
                    color = ApexPalette.TextSecondary,
                    fontSize = 13.sp
                )
            }
            TextButton(onClick = onClose) {
                Text(
                    text = "Close",
                    color = ApexPalette.NeonCyan,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Enabled",
                    color = ApexPalette.TextPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Slice reveal intro on/off karein",
                    color = ApexPalette.TextTertiary,
                    fontSize = 12.sp
                )
            }
            Switch(
                checked = sanitized.enabled,
                onCheckedChange = { checked ->
                    onChange(sanitized.copy(enabled = checked).sanitized())
                }
            )
        }

        if (sanitized.enabled) {
            Spacer(modifier = Modifier.height(18.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Columns",
                    color = ApexPalette.TextPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = sanitized.columns.toString(),
                    color = ApexPalette.NeonCyan,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Slider(
                value = sanitized.columns.toFloat(),
                onValueChange = { value ->
                    onChange(sanitized.copy(columns = value.toInt()).sanitized())
                },
                valueRange = 3f..15f,
                steps = 11
            )

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = "Direction",
                color = ApexPalette.TextPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                directionChoices.forEach { (direction, label) ->
                    FilterChip(
                        selected = sanitized.direction == direction,
                        onClick = {
                            onChange(sanitized.copy(direction = direction).sanitized())
                        },
                        label = { Text(text = label, fontSize = 13.sp) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Duration",
                    color = ApexPalette.TextPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "%.1f s".format(sanitized.durationMs / 1000f),
                    color = ApexPalette.NeonCyan,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Slider(
                value = sanitized.durationMs / 1000f,
                onValueChange = { value ->
                    onChange(
                        sanitized.copy(durationMs = (value * 1000f).toLong()).sanitized()
                    )
                },
                valueRange = 0.3f..4.0f,
                steps = 36
            )

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = "Background",
                color = ApexPalette.TextPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                backgroundChoices.forEach { (label, argb) ->
                    val selected = sanitized.backgroundArgb == argb
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(ApexPalette.BgElevated)
                            .border(
                                width = if (selected) 2.dp else 1.dp,
                                color = if (selected) ApexPalette.NeonCyan else ApexPalette.TextTertiary,
                                shape = RoundedCornerShape(50)
                            )
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(16.dp)
                                .clip(RoundedCornerShape(50))
                                .background(Color(argb))
                                .border(
                                    width = 1.dp,
                                    color = ApexPalette.TextTertiary,
                                    shape = RoundedCornerShape(50)
                                )
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = label,
                            color = if (selected) ApexPalette.NeonCyan else ApexPalette.TextSecondary,
                            fontSize = 12.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                        )
                    }
                    FilterChip(
                        selected = selected,
                        onClick = {
                            onChange(
                                sanitized.copy(backgroundArgb = argb).sanitized()
                            )
                        },
                        label = { Text(text = label, fontSize = 1.sp, color = Color.Transparent) },
                        modifier = Modifier
                            .width(1.dp)
                            .heightIn(min = 1.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = "Preview aur export mein ek jaisa lagega.",
                color = ApexPalette.TextTertiary,
                fontSize = 12.sp
            )
        }
    }
}
