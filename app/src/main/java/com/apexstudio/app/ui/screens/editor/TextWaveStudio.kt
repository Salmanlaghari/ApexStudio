package com.apexstudio.app.ui.screens.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.animation.core.animateFloat
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apexstudio.app.data.text.TextWaveSettings
import com.apexstudio.app.data.text.textWaveOffsetY
import com.apexstudio.app.ui.theme.EditorPalette as ApexPalette
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin


@Composable
fun WavyText(
    text: String,
    settings: TextWaveSettings,
    timeMs: Long,
    color: Color,
    fontSizeSp: Float,
    modifier: Modifier = Modifier
) {
    if (text.isEmpty()) {
        return
    }

    if (!com.apexstudio.app.data.text.waveAppliesTo(text)) {
        // Static, exactly like preview/export for non-ASCII text.
        Text(
            text = text,
            color = color,
            fontSize = fontSizeSp.sp,
            lineHeight = (fontSizeSp * 1.25f).sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Clip,
            modifier = modifier
        )
        return
    }

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        text.forEachIndexed { index, character ->
            if (character == ' ' || character == '\u00A0') {
                Spacer(
                    modifier = Modifier
                        .width((fontSizeSp * 0.35f).dp)
                        .height(1.dp)
                )
            } else {
                val offsetY = textWaveOffsetY(
                    index = index,
                    timeMs = timeMs,
                    settings = settings
                ).roundToInt()
                Text(
                    text = character.toString(),
                    color = color,
                    fontSize = fontSizeSp.sp,
                    lineHeight = (fontSizeSp * 1.25f).sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Clip,
                    modifier = Modifier.offset {
                        IntOffset(0, offsetY)
                    }
                )
            }
        }
    }
}

@Composable
private fun WaveSliderRow(
    label: String,
    valueLabel: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    val textPrimary = ApexPalette.TextPrimary
    val textSecondary = ApexPalette.TextSecondary
    val neonCyan = ApexPalette.NeonCyan
    val neonPurple = ApexPalette.NeonPurple
    val borderGlass = ApexPalette.BorderGlass

    Column(
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = label,
                color = textPrimary,
                fontSize = 13.sp,
                lineHeight = 16.sp,
                fontWeight = FontWeight.Medium
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(ApexPalette.BgElevated)
                    .border(1.dp, borderGlass, RoundedCornerShape(50))
                    .padding(horizontal = 8.dp, vertical = 3.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = valueLabel,
                    color = textSecondary,
                    fontSize = 11.sp,
                    lineHeight = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
        Slider(
            value = value.coerceIn(valueRange),
            onValueChange = onValueChange,
            valueRange = valueRange,
            colors = SliderDefaults.colors(
                thumbColor = neonCyan,
                activeTrackColor = neonCyan,
                inactiveTrackColor = neonPurple.copy(alpha = 0.35f),
                activeTickColor = neonCyan.copy(alpha = 0.5f),
                inactiveTickColor = textSecondary.copy(alpha = 0.35f)
            ),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
fun TextWavePanel(
    initial: TextWaveSettings,
    previewText: String,
    onChange: (TextWaveSettings) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bgSurface = ApexPalette.BgSurface
    val bgElevated = ApexPalette.BgElevated
    val neonCyan = ApexPalette.NeonCyan
    val neonPurple = ApexPalette.NeonPurple
    val textPrimary = ApexPalette.TextPrimary
    val textSecondary = ApexPalette.TextSecondary
    val borderGlass = ApexPalette.BorderGlass
    val gradientPrimary = ApexPalette.GradientPrimary

    var settings by remember(initial) {
        mutableStateOf(initial)
    }

    // Infinite transition (not a withFrameMillis loop) so the
    // panel preview animates without blocking Compose idling.
    val waveTransition = androidx.compose.animation.core.rememberInfiniteTransition(label = "text_wave")
    val waveTimeFloat by waveTransition.animateFloat(
        initialValue = 0f,
        targetValue = 4000f,
        animationSpec = androidx.compose.animation.core.infiniteRepeatable(
            animation = androidx.compose.animation.core.tween(
                durationMillis = 4000,
                easing = androidx.compose.animation.core.LinearEasing
            ),
            repeatMode = androidx.compose.animation.core.RepeatMode.Restart
        ),
        label = "text_wave_time"
    )
    val timeMs = waveTimeFloat.toLong()

    fun updateSettings(updated: TextWaveSettings) {
        settings = updated
        onChange(updated)
    }

    val effectivePreviewText = previewText.ifBlank { "Apex" }

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(24.dp))
            .background(bgSurface)
            .border(1.dp, borderGlass, RoundedCornerShape(24.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(gradientPrimary),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "~",
                        color = Color.White,
                        fontSize = 20.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                }
                Column(
                    verticalArrangement = Arrangement.spacedBy(1.dp)
                ) {
                    Text(
                        text = "Text wave",
                        color = textPrimary,
                        fontSize = 16.sp,
                        lineHeight = 19.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Animate letters in a flowing wave",
                        color = textSecondary,
                        fontSize = 11.sp,
                        lineHeight = 14.sp,
                        fontWeight = FontWeight.Normal
                    )
                }
            }

            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(bgElevated)
                    .border(1.dp, borderGlass, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Button(
                    onClick = onClose,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.Transparent,
                        contentColor = textPrimary
                    ),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
                    modifier = Modifier.size(36.dp)
                ) {
                    Text(
                        text = "×",
                        color = textPrimary,
                        fontSize = 20.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(104.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(bgElevated)
                .border(1.dp, borderGlass, RoundedCornerShape(18.dp))
                .padding(horizontal = 16.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                WavyText(
                    text = effectivePreviewText,
                    settings = settings,
                    timeMs = timeMs,
                    color = textPrimary,
                    fontSizeSp = 26f,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = "~  ~  ~",
                    color = neonPurple.copy(alpha = 0.85f),
                    fontSize = 11.sp,
                    lineHeight = 13.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
            }
        }

        WaveSliderRow(
            label = "Amplitude",
            valueLabel = "%.0f px".format(settings.amplitudePx),
            value = settings.amplitudePx,
            valueRange = 0f..60f,
            onValueChange = { value ->
                updateSettings(
                    settings.copy(amplitudePx = value.coerceIn(0f, 60f))
                )
            }
        )

        WaveSliderRow(
            label = "Frequency",
            valueLabel = "%.2f".format(settings.frequency),
            value = settings.frequency,
            valueRange = 0f..4f,
            onValueChange = { value ->
                updateSettings(
                    settings.copy(frequency = value.coerceIn(0f, 4f))
                )
            }
        )

        WaveSliderRow(
            label = "Phase",
            valueLabel = "%.2f rad".format(settings.phase),
            value = settings.phase,
            valueRange = 0f..6.283f,
            onValueChange = { value ->
                updateSettings(
                    settings.copy(phase = value.coerceIn(0f, 6.283f))
                )
            }
        )

        WaveSliderRow(
            label = "Speed",
            valueLabel = "%.2fx".format(settings.speed),
            value = settings.speed,
            valueRange = 0f..3f,
            onValueChange = { value ->
                updateSettings(
                    settings.copy(speed = value.coerceIn(0f, 3f))
                )
            }
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Live preview",
                color = neonCyan,
                fontSize = 11.sp,
                lineHeight = 13.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "%.0f px · %.2f · %.2f rad · %.2fx".format(
                    settings.amplitudePx,
                    settings.frequency,
                    settings.phase,
                    settings.speed
                ),
                color = textSecondary,
                fontSize = 11.sp,
                lineHeight = 13.sp,
                fontWeight = FontWeight.Normal,
                textAlign = TextAlign.End
            )
        }

        Button(
            onClick = {
                updateSettings(TextWaveSettings())
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(gradientPrimary),
            colors = ButtonDefaults.buttonColors(
                containerColor = Color.Transparent,
                contentColor = Color.White
            ),
            shape = RoundedCornerShape(16.dp)
        ) {
            Text(
                text = "Reset",
                color = Color.White,
                fontSize = 14.sp,
                lineHeight = 17.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
fun TenDotSelectionBox(
    modifier: Modifier = Modifier,
    label: String? = null
) {
    val neonCyan = ApexPalette.NeonCyan
    val bgElevated = ApexPalette.BgElevated
    val borderGlass = ApexPalette.BorderGlass
    val textPrimary = ApexPalette.TextPrimary

    Box(
        modifier = modifier.drawBehind {
            val inset = 24.dp.toPx()
            val dotRadius = 5.dp.toPx()
            val borderWidth = 1.dp.toPx()
            val strokeWidth = 1.5.dp.toPx()

            val left = inset
            val top = inset
            val right = size.width - inset
            val bottom = size.height - inset
            val centerX = (left + right) / 2f
            val centerY = (top + bottom) / 2f

            val rectTopLeft = Offset(left, top)
            val rectSize = Size(right - left, bottom - top)

            drawRoundRect(
                color = neonCyan,
                topLeft = rectTopLeft,
                size = rectSize,
                cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx()),
                style = Stroke(width = borderWidth)
            )

            val rotationDotCenter = Offset(centerX, inset * 0.42f)
            val bottomStemDotCenter = Offset(
                centerX,
                bottom + inset * 0.58f
            )

            drawLine(
                color = neonCyan,
                start = Offset(centerX, rotationDotCenter.y + dotRadius),
                end = Offset(centerX, top),
                strokeWidth = borderWidth
            )

            drawLine(
                color = neonCyan,
                start = Offset(centerX, bottom),
                end = Offset(
                    centerX,
                    bottomStemDotCenter.y - dotRadius
                ),
                strokeWidth = borderWidth
            )

            val dotCenters = listOf(
                Offset(left, top),
                Offset(right, top),
                Offset(right, bottom),
                Offset(left, bottom),
                Offset(left, centerY),
                Offset(right, centerY),
                Offset(centerX, top),
                Offset(centerX, bottom),
                rotationDotCenter,
                bottomStemDotCenter
            )

            dotCenters.forEach { center ->
                drawCircle(
                    color = Color.White,
                    radius = dotRadius,
                    center = center
                )
                drawCircle(
                    color = neonCyan,
                    radius = dotRadius,
                    center = center,
                    style = Stroke(width = strokeWidth)
                )
            }
        }
    ) {
        if (label != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .offset(x = 30.dp, y = 30.dp)
                    .clip(RoundedCornerShape(50))
                    .background(bgElevated)
                    .border(1.dp, borderGlass, RoundedCornerShape(50))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    color = textPrimary,
                    fontSize = 10.sp,
                    lineHeight = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
            }
        }
    }
}
