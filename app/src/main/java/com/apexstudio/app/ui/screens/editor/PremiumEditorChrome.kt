package com.apexstudio.app.ui.screens.editor

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apexstudio.app.ui.theme.EditorPalette as ApexPalette

@Composable
fun EditorOpeningAnimation(
    content: @Composable () -> Unit
) {
    var started by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        started = true
    }

    val progress by animateFloatAsState(
        targetValue = if (started) 1f else 0f,
        animationSpec = tween(
            durationMillis = 450,
            easing = FastOutSlowInEasing
        ),
        label = "editorOpeningProgress"
    )

    val settledScale by animateFloatAsState(
        targetValue = if (started) 1f else 0.985f,
        animationSpec = spring(
            dampingRatio = 0.9f,
            stiffness = 300f
        ),
        label = "editorOpeningScale"
    )

    val density = LocalDensity.current
    val slideDistancePx = with(density) { 24.dp.toPx() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                alpha = progress.coerceIn(0f, 1f)
                translationY = slideDistancePx * (1f - progress)
                val scale = settledScale.coerceIn(0.985f, 1f)
                scaleX = scale
                scaleY = scale
            }
    ) {
        content()
    }
}

@Composable
fun CanvasEmptyState(
    onImportMedia: () -> Unit,
    onAddText: () -> Unit,
    modifier: Modifier = Modifier
) {
    val neonCyan = ApexPalette.NeonCyan
    val neonPurple = ApexPalette.NeonPurple
    val textPrimary = ApexPalette.TextPrimary
    val textSecondary = ApexPalette.TextSecondary
    val borderGlass = ApexPalette.BorderGlass
    val bgElevated = ApexPalette.BgElevated
    val bgDeep = ApexPalette.BgDeep
    val gradientPrimary = ApexPalette.GradientPrimary

    val infiniteTransition = rememberInfiniteTransition(label = "emptyCanvasGlow")
    val glowAlpha by infiniteTransition.animateFloat(
        initialValue = 0.5f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = 1600,
                easing = FastOutSlowInEasing
            ),
            repeatMode = RepeatMode.Reverse
        ),
        label = "emptyCanvasGlowAlpha"
    )

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(24.dp))
            .drawBehind {
                val dash = PathEffect.dashPathEffect(
                    floatArrayOf(14.dp.toPx(), 10.dp.toPx()),
                    0f
                )
                drawRoundRect(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            neonCyan.copy(alpha = 0.55f),
                            neonPurple.copy(alpha = 0.55f)
                        )
                    ),
                    style = Stroke(
                        width = 1.5.dp.toPx(),
                        pathEffect = dash
                    ),
                    cornerRadius = CornerRadius(24.dp.toPx(), 24.dp.toPx())
                )
                drawRoundRect(
                    color = neonCyan.copy(alpha = 0.06f + glowAlpha * 0.04f),
                    cornerRadius = CornerRadius(24.dp.toPx(), 24.dp.toPx())
                )
            }
            .padding(horizontal = 28.dp, vertical = 36.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.fillMaxWidth()
        ) {
            Box(
                modifier = Modifier
                    .size(84.dp)
                    .clip(CircleShape)
                    .background(brush = Brush.radialGradient(
                        colors = listOf(
                            neonCyan.copy(alpha = 0.28f * glowAlpha),
                            neonPurple.copy(alpha = 0.12f * glowAlpha),
                            Color.Transparent
                        )
                    )),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(bgElevated)
                        .border(
                            width = 1.dp,
                            color = neonCyan.copy(alpha = 0.45f + glowAlpha * 0.35f),
                            shape = CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Movie,
                        contentDescription = "Import media",
                        tint = neonCyan,
                        modifier = Modifier.size(32.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            Text(
                text = "Your canvas is empty",
                color = textPrimary,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = "Import a video or photo to start, or add text first.",
                color = textSecondary,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.Normal,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 8.dp)
            )

            Spacer(modifier = Modifier.height(24.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(brush = gradientPrimary)
                        .clickable { onImportMedia() }
                        .padding(horizontal = 18.dp, vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Movie,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Import media",
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(bgElevated.copy(alpha = 0.85f))
                        .border(
                            width = 1.dp,
                            color = borderGlass,
                            shape = RoundedCornerShape(14.dp)
                        )
                        .clickable { onAddText() }
                        .padding(horizontal = 18.dp, vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.TextFields,
                            contentDescription = null,
                            tint = neonCyan,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Add text",
                            color = textPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = "Videos, photos and audio are supported",
                color = textSecondary.copy(alpha = 0.75f),
                fontSize = 11.sp,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
fun SelectionFrameOverlay(
    modifier: Modifier = Modifier,
    label: String? = null
) {
    val neonCyan = ApexPalette.NeonCyan
    val bgDeep = ApexPalette.BgDeep

    Box(modifier = modifier) {
        androidx.compose.foundation.Canvas(
            modifier = Modifier.fillMaxSize()
        ) {
            val strokeWidth = 1.5.dp.toPx()
            val inset = strokeWidth * 0.75f
            val dash = PathEffect.dashPathEffect(
                floatArrayOf(8.dp.toPx(), 6.dp.toPx()),
                0f
            )
            drawRoundRect(
                color = neonCyan,
                topLeft = Offset(inset, inset),
                size = androidx.compose.ui.geometry.Size(
                    width = size.width - inset * 2f,
                    height = size.height - inset * 2f
                ),
                cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx()),
                style = Stroke(
                    width = strokeWidth,
                    pathEffect = dash
                )
            )

            val centerX = size.width / 2f
            val centerY = size.height / 2f
            val crossLength = 14.dp.toPx()
            val crossColor = neonCyan.copy(alpha = 0.7f)

            drawLine(
                color = crossColor,
                start = Offset(centerX - crossLength, centerY),
                end = Offset(centerX + crossLength, centerY),
                strokeWidth = 1.dp.toPx()
            )
            drawLine(
                color = crossColor,
                start = Offset(centerX, centerY - crossLength),
                end = Offset(centerX, centerY + crossLength),
                strokeWidth = 1.dp.toPx()
            )
            drawCircle(
                color = crossColor,
                radius = 3.dp.toPx(),
                center = Offset(centerX, centerY)
            )
        }

        val handleModifier = Modifier.size(16.dp)

        Box(
            modifier = handleModifier
                .align(Alignment.TopStart)
                .offset(x = (-6).dp, y = (-6).dp)
                .clip(RoundedCornerShape(4.dp))
                .background(Color.White)
                .border(1.5.dp, neonCyan, RoundedCornerShape(4.dp))
        )
        Box(
            modifier = handleModifier
                .align(Alignment.TopEnd)
                .offset(x = 6.dp, y = (-6).dp)
                .clip(RoundedCornerShape(4.dp))
                .background(Color.White)
                .border(1.5.dp, neonCyan, RoundedCornerShape(4.dp))
        )
        Box(
            modifier = handleModifier
                .align(Alignment.BottomStart)
                .offset(x = (-6).dp, y = 6.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(Color.White)
                .border(1.5.dp, neonCyan, RoundedCornerShape(4.dp))
        )
        Box(
            modifier = handleModifier
                .align(Alignment.BottomEnd)
                .offset(x = 6.dp, y = 6.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(Color.White)
                .border(1.5.dp, neonCyan, RoundedCornerShape(4.dp))
        )

        if (label != null && label.isNotBlank()) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .offset(x = 0.dp, y = (-28).dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(neonCyan)
                    .padding(horizontal = 10.dp, vertical = 5.dp)
            ) {
                Text(
                    text = label,
                    color = bgDeep,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
fun SettingsGuidanceCard(
    title: String,
    message: String,
    onDismiss: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val textPrimary = ApexPalette.TextPrimary
    val textSecondary = ApexPalette.TextSecondary
    val borderGlass = ApexPalette.BorderGlass
    val gradientSurface = ApexPalette.GradientSurface
    val neonAmber = ApexPalette.NeonAmber

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(brush = gradientSurface)
            .border(1.dp, borderGlass, RoundedCornerShape(16.dp))
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(neonAmber.copy(alpha = 0.16f))
                    .border(1.dp, neonAmber.copy(alpha = 0.35f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Lightbulb,
                    contentDescription = null,
                    tint = neonAmber,
                    modifier = Modifier.size(22.dp)
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = title,
                    color = textPrimary,
                    fontSize = 15.sp,
                    lineHeight = 19.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = message,
                    color = textSecondary,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.Normal
                )
            }

            if (onDismiss != null) {
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Dismiss",
                        tint = textSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun PremiumSnapGuide(
    modifier: Modifier = Modifier
) {
    val neonCyan = ApexPalette.NeonCyan
    val neonPurple = ApexPalette.NeonPurple

    Box(modifier = modifier) {
        androidx.compose.foundation.Canvas(
            modifier = Modifier.fillMaxSize()
        ) {
            val centerX = size.width / 2f
            val gradient = Brush.verticalGradient(
                colors = listOf(
                    neonCyan,
                    neonPurple
                ),
                startY = 0f,
                endY = size.height
            )
            drawLine(
                brush = gradient,
                start = Offset(centerX, 0f),
                end = Offset(centerX, size.height),
                strokeWidth = 8.dp.toPx(),
                alpha = 0.25f
            )
            drawLine(
                brush = gradient,
                start = Offset(centerX, 0f),
                end = Offset(centerX, size.height),
                strokeWidth = 3.dp.toPx(),
                alpha = 0.45f
            )
            drawLine(
                brush = gradient,
                start = Offset(centerX, 0f),
                end = Offset(centerX, size.height),
                strokeWidth = 2.dp.toPx(),
                alpha = 1f
            )
        }

        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .size(10.dp)
                .graphicsLayer { rotationZ = 45f }
                .clip(RoundedCornerShape(2.dp))
                .background(neonCyan)
        )
    }
}

@Composable
fun TimelineChromeBar(
    timecode: String,
    durationLabel: String,
    zoomPercent: Int,
    magneticSnapOn: Boolean,
    onToggleSnap: () -> Unit,
    onZoomIn: () -> Unit,
    onZoomOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    val neonCyan = ApexPalette.NeonCyan
    val textPrimary = ApexPalette.TextPrimary
    val textSecondary = ApexPalette.TextSecondary
    val textTertiary = ApexPalette.TextTertiary
    val borderGlass = ApexPalette.BorderGlass
    val bgSurface = ApexPalette.BgSurface
    val bgElevated = ApexPalette.BgElevated
    val bgDeep = ApexPalette.BgDeep

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(bgSurface.copy(alpha = 0.92f))
            .border(1.dp, borderGlass, RoundedCornerShape(14.dp))
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(bgElevated)
                .border(1.dp, borderGlass, RoundedCornerShape(8.dp))
                .padding(horizontal = 10.dp, vertical = 5.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = timecode,
                color = neonCyan,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = FontFamily.Monospace,
                maxLines = 1
            )
        }

        Text(
            text = durationLabel,
            color = textSecondary,
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace,
            maxLines = 1
        )

        Spacer(modifier = Modifier.weight(1f))

        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(999.dp))
                .background(
                    if (magneticSnapOn) neonCyan.copy(alpha = 0.18f)
                    else bgElevated.copy(alpha = 0.7f)
                )
                .border(
                    width = 1.dp,
                    color = if (magneticSnapOn) neonCyan.copy(alpha = 0.55f) else borderGlass,
                    shape = RoundedCornerShape(999.dp)
                )
                .clickable { onToggleSnap() }
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = Icons.Default.CenterFocusStrong,
                contentDescription = "Toggle snap",
                tint = if (magneticSnapOn) neonCyan else textSecondary,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = "Snap",
                color = if (magneticSnapOn) neonCyan else textSecondary,
                fontSize = 12.sp,
                fontWeight = if (magneticSnapOn) FontWeight.SemiBold else FontWeight.Medium
            )
        }

        IconButton(
            onClick = onZoomOut,
            modifier = Modifier.size(34.dp)
        ) {
            Icon(
                imageVector = Icons.Default.ZoomOut,
                contentDescription = "Zoom out",
                tint = textPrimary,
                modifier = Modifier.size(20.dp)
            )
        }

        Text(
            text = "$zoomPercent%",
            color = textPrimary,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            fontFamily = FontFamily.Monospace,
            textAlign = TextAlign.Center,
            modifier = Modifier.width(52.dp),
            maxLines = 1
        )

        IconButton(
            onClick = onZoomIn,
            modifier = Modifier.size(34.dp)
        ) {
            Icon(
                imageVector = Icons.Default.ZoomIn,
                contentDescription = "Zoom in",
                tint = textPrimary,
                modifier = Modifier.size(20.dp)
            )
        }

        Text(
            text = "Timeline",
            color = textTertiary.copy(alpha = 0.0f),
            fontSize = 0.sp,
            modifier = Modifier.size(0.dp),
            maxLines = 1
        )

        Spacer(modifier = Modifier.width(0.dp))

        Text(
            text = bgDeep.name.let { "" },
            color = Color.Transparent,
            fontSize = 1.sp,
            modifier = Modifier.size(1.dp)
        )
    }
}

@Composable
fun MediaImportDashedCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val neonCyan = ApexPalette.NeonCyan
    val neonPurple = ApexPalette.NeonPurple
    val textPrimary = ApexPalette.TextPrimary
    val textSecondary = ApexPalette.TextSecondary
    val bgElevated = ApexPalette.BgElevated
    val gradientSurface = ApexPalette.GradientSurface

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .background(brush = gradientSurface)
            .clickable { onClick() }
            .drawBehind {
                val dash = PathEffect.dashPathEffect(
                    floatArrayOf(14.dp.toPx(), 10.dp.toPx()),
                    0f
                )
                drawRoundRect(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            neonCyan.copy(alpha = 0.6f),
                            neonPurple.copy(alpha = 0.6f)
                        )
                    ),
                    style = Stroke(
                        width = 1.5.dp.toPx(),
                        pathEffect = dash
                    ),
                    cornerRadius = CornerRadius(20.dp.toPx(), 20.dp.toPx())
                )
            }
            .padding(horizontal = 24.dp, vertical = 28.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.fillMaxWidth()
        ) {
            Box(
                modifier = Modifier
                    .size(68.dp)
                    .clip(CircleShape)
                    .background(bgElevated)
                    .border(1.dp, neonCyan.copy(alpha = 0.4f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.FolderOpen,
                    contentDescription = "Import media",
                    tint = neonCyan,
                    modifier = Modifier.size(32.dp)
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = "Import videos, images & audio",
                color = textPrimary,
                fontSize = 16.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = "Tap to browse your device",
                color = textSecondary,
                fontSize = 13.sp,
                lineHeight = 17.sp,
                fontWeight = FontWeight.Normal,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(10.dp))

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .border(1.dp, neonCyan.copy(alpha = 0.35f), RoundedCornerShape(999.dp))
                    .padding(horizontal = 12.dp, vertical = 5.dp)
            ) {
                Text(
                    text = "MP4  •  JPG  •  PNG  •  MP3",
                    color = neonCyan,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1
                )
            }
        }
    }
}
