package com.apexstudio.app.ui.screens.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apexstudio.app.data.magic.MagicEnhanceConfig
import com.apexstudio.app.ui.theme.ApexPalette
import kotlin.math.roundToInt

/**
 * Lightweight hardware-accelerated live preview overlay mirroring the active
 * [MagicEnhanceConfig] (HDR contrast sheen, shadow lift, highlight recovery,
 * warmth/cool grade tint, and subtle clarity vignette) with optional Before/After
 * split compare slider. Zero CPU pixel loops so preview stays silky smooth.
 */
@Composable
fun MagicPreviewOverlay(
    config: MagicEnhanceConfig,
    compareMode: Boolean,
    compareSplit: Float,
    onCompareSplitChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val cfg = config.sanitized()
    if (!cfg.isActive) return

    val split = if (compareMode) compareSplit.coerceIn(0.08f, 0.92f) else 0f
    val latestSplit by rememberUpdatedState(split)
    var containerWidthPx by remember { mutableFloatStateOf(1f) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { containerWidthPx = it.width.toFloat().coerceAtLeast(1f) }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val startX = if (compareMode) size.width * split else 0f
            val activeW = (size.width - startX).coerceAtLeast(0f)
            if (activeW <= 0f) return@Canvas

            val topLeft = Offset(startX, 0f)
            val rectSize = Size(activeW, size.height)

            // 1. Filmic shadow lift / HDR glow
            val liftAlpha = ((cfg.shadowLift * 0.14f) + (cfg.hdrStrength * 0.08f)).coerceIn(0f, 0.22f)
            if (liftAlpha > 0.004f) {
                drawRect(
                    color = Color.White.copy(alpha = liftAlpha),
                    topLeft = topLeft,
                    size = rectSize,
                    blendMode = BlendMode.Screen
                )
            }

            // 2. Micro-contrast / HDR depth overlay
            val hdrPunch = ((cfg.hdrStrength * 0.16f) + (cfg.clarity * 0.12f)).coerceIn(0f, 0.28f)
            if (hdrPunch > 0.004f) {
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFF0B1220).copy(alpha = cfg.highlightRecover * 0.16f),
                            Color(0xFF808080).copy(alpha = hdrPunch),
                            Color(0xFF0B1220).copy(alpha = (1f - cfg.shadowLift) * hdrPunch * 0.55f)
                        ),
                        startY = 0f,
                        endY = size.height
                    ),
                    topLeft = topLeft,
                    size = rectSize,
                    blendMode = BlendMode.Overlay
                )
            }

            // 3. Warmth & RGB grade tint
            val rShift = ((cfg.gradeTintR - 1f) * 2.4f + cfg.warmth * 0.35f).coerceIn(-0.4f, 0.4f)
            val gShift = ((cfg.gradeTintG - 1f) * 2.4f).coerceIn(-0.4f, 0.4f)
            val bShift = ((cfg.gradeTintB - 1f) * 2.4f - cfg.warmth * 0.35f).coerceIn(-0.4f, 0.4f)
            val tintMag = kotlin.math.max(
                kotlin.math.abs(rShift),
                kotlin.math.max(kotlin.math.abs(gShift), kotlin.math.abs(bShift))
            )
            if (tintMag > 0.01f) {
                val tintColor = Color(
                    red = (0.5f + rShift).coerceIn(0f, 1f),
                    green = (0.5f + gShift).coerceIn(0f, 1f),
                    blue = (0.5f + bShift).coerceIn(0f, 1f),
                    alpha = (tintMag * 0.55f).coerceIn(0f, 0.24f)
                )
                drawRect(
                    color = tintColor,
                    topLeft = topLeft,
                    size = rectSize,
                    blendMode = BlendMode.Softlight
                )
            }

            // 4. Subtle vibrance sheen when HDR or Vibrance is strong
            val crispAlpha = ((cfg.pixelClean * 0.04f) + (cfg.vibrance * 0.08f) + if (cfg.motionClarity) 0.04f else 0f)
                .coerceIn(0f, 0.14f)
            if (crispAlpha > 0.005f) {
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color(0xFF00E5FF).copy(alpha = crispAlpha * 0.35f),
                            Color.Black.copy(alpha = (cfg.clarity * 0.18f).coerceIn(0f, 0.20f))
                        ),
                        center = Offset(startX + activeW / 2f, size.height / 2f),
                        radius = size.maxDimension * 0.72f
                    ),
                    topLeft = topLeft,
                    size = rectSize
                )
            }
        }

        // Before/After split divider handle
        if (compareMode) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .width(2.dp)
                    .offset { IntOffset((containerWidthPx * split).roundToInt(), 0) }
                    .background(ApexPalette.NeonCyan)
            )
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .offset {
                        IntOffset((containerWidthPx * split).roundToInt() - 24, 0)
                    }
                    .size(48.dp)
                    .pointerInput(Unit) {
                        detectHorizontalDragGestures { change, dragAmount ->
                            change.consume()
                            val next = (latestSplit + dragAmount / containerWidthPx).coerceIn(0.08f, 0.92f)
                            onCompareSplitChange(next)
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.85f))
                        .border(1.5.dp, ApexPalette.NeonCyan, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text("↔", color = ApexPalette.NeonCyan, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
            Text(
                text = "BEFORE",
                color = Color.White,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color.Black.copy(alpha = 0.65f))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            )
            Text(
                text = "MAGIC HDR",
                color = ApexPalette.NeonCyan,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color.Black.copy(alpha = 0.65f))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            )
        }
    }
}
