package com.apexstudio.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics

@Composable
fun NeonIconButton(
    icon: ImageVector,
    label: String? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color? = null,
    background: Color? = null,
    size: Dp = 44.dp,
    iconSize: Dp = 22.dp,
    selected: Boolean = false,
    enabled: Boolean = true
) {
    val colors = MaterialTheme.colorScheme
    val iconTint = tint ?: colors.onSurface
    val buttonBackground = background ?: colors.surfaceVariant
    val bg by animateColorAsState(
        if (selected) colors.primary.copy(alpha = 0.18f) else buttonBackground,
        label = "neon-icon-bg"
    )
    val border by animateColorAsState(
        if (selected) colors.primary else Color.Transparent,
        label = "neon-icon-border"
    )
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
    ) {
        Box(
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .background(bg)
                .border(1.dp, border, CircleShape)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    enabled = enabled,
                    onClick = onClick
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = label, tint = iconTint, modifier = Modifier.size(iconSize))
        }
        if (label != null) {
            Spacer(Modifier.height(4.dp))
            Text(
                label,
                color = if (selected) colors.primary else colors.onSurfaceVariant,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
fun NeonPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true
) {
    val colors = MaterialTheme.colorScheme
    val transition = rememberInfiniteTransition(label = "shimmer")
    val offset by transition.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(3500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ), label = "shimmer-offset"
    )
    Box(
        modifier = modifier
            .height(52.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        colors.secondary,
                        colors.primary,
                        colors.secondary
                    ),
                    start = androidx.compose.ui.geometry.Offset(offset * 400 - 100, 0f),
                    end = androidx.compose.ui.geometry.Offset(offset * 400, 0f)
                )
            )
            .shadow(if (enabled) 16.dp else 0.dp, RoundedCornerShape(16.dp),
                ambientColor = colors.primary,
                spotColor = colors.secondary)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 28.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) {
                Icon(icon, null, tint = colors.onPrimary, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
            }
            Text(
                text, color = colors.onPrimary,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold
            )
        }
    }
}

@Composable
fun GlassChip(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false
) {
    val colors = MaterialTheme.colorScheme
    val border = if (selected) colors.primary else colors.outline
    val textColor = if (selected) colors.primary else colors.onSurface
    val bg = if (selected) colors.primary.copy(alpha = 0.14f) else colors.surfaceVariant
    Box(
        modifier = modifier
            .height(36.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .border(1.dp, border, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = textColor, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
fun PulsingPlayButton(
    isPlaying: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val scale by animateFloatAsState(
        if (isPlaying) 0.92f else 1f,
        spring(dampingRatio = Spring.DampingRatioMediumBouncy), label = "play-scale"
    )
    val pulse by rememberInfiniteTransition(label = "pulse").animateFloat(
        1f, 1.15f, infiniteRepeatable(tween(1500), RepeatMode.Reverse), label = "pulse"
    )
    Box(contentAlignment = Alignment.Center, modifier = modifier) {
        Box(
            modifier = Modifier
                .size(76.dp)
                .scale(pulse)
                .clip(CircleShape)
                .background(colors.primary.copy(alpha = 0.18f))
        )
        Box(
            modifier = Modifier
                .size(64.dp)
                .scale(scale)
                .clip(CircleShape)
                .background(
                    Brush.linearGradient(listOf(colors.primary, colors.secondary))
                )
                .clickable(onClick = onToggle),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                null, tint = colors.onPrimary,
                modifier = Modifier.size(32.dp)
            )
        }
    }
}

/**
 * Premium grouped-toolbar button matching the Music/Text/Effects/Edit chrome:
 * rounded surface, gradient/surface fill, icon+label, selected/pressed states,
 * and consistent spacing. Keeps [testTag] and [contentDescription] stable so
 * existing tests keep passing.
 */
@Composable
fun PremiumGroupedButton(
    icon: ImageVector?,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    enabled: Boolean = true,
    height: Dp = 56.dp,
    testTag: String? = null,
    contentDescription: String? = null
) {
    val colors = MaterialTheme.colorScheme
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val surface = if (selected) colors.primary.copy(alpha = 0.20f) else colors.surface.copy(alpha = 0.82f)
    val gradient = if (selected || isPressed)
        Brush.linearGradient(listOf(colors.primary, colors.secondary))
    else Brush.linearGradient(listOf(surface, surface))
    val textColor = if (selected || isPressed) colors.primary else colors.onSurface
    val iconTint = if (selected || isPressed) colors.primary else colors.onSurface.copy(alpha = 0.7f)
    val contentDescriptionText = contentDescription

    val buttonShape = RoundedCornerShape(14.dp)
    Box(
        modifier = modifier
            .height(height)
            .widthIn(min = height)
            .clip(buttonShape)
            .background(gradient)
            .then(
                if (selected || isPressed) {
                    Modifier.border(1.2.dp, colors.primary, buttonShape)
                } else {
                    Modifier
                }
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick
            )
            .then(if (!testTag.isNullOrEmpty()) Modifier.testTag(testTag) else Modifier)
            .then(
                if (contentDescriptionText != null) {
                    Modifier.semantics { this.contentDescription = contentDescriptionText }
                } else {
                    Modifier
                }
            )
            .padding(horizontal = 10.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(20.dp)
                )
            }
            if (label.isNotEmpty()) {
                if (icon != null) {
                    Spacer(Modifier.width(8.dp))
                }
                Text(
                    text = label,
                    color = textColor,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (selected || isPressed) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1
                )
            }
        }
    }
}
