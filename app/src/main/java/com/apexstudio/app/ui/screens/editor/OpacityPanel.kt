package com.apexstudio.app.ui.screens.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apexstudio.app.ui.theme.EditorPalette as ApexPalette

/**
 * Standalone Opacity panel (Prince mockup 1).
 *
 * Large manual 0-100% slider whose value is rendered live ("100%" by
 * default) and pushed to [onChange] on every tick so the preview
 * engine can apply it immediately (live preview). [onConfirm] is the
 * tick/confirm action that commits the value.
 *
 * The panel owns no playback or project state: the caller supplies the
 * current opacity, the live change sink, and the confirm action, so it
 * slots into any editor shell (bottom bar sheet, keyframe overlay,
 * overlay properties) without duplicating the keyframe system.
 *
 * [hasKeyframes] renders the yellow dot keyframe signal on the opacity
 * trigger; [onAddKeyframe]/[onRemoveKeyframe] add/remove an opacity
 * keyframe at the playhead for the selected clip.
 */
@Composable
fun OpacityPanel(
    opacity: Float,
    onChange: (Float) -> Unit,
    onConfirm: () -> Unit,
    hasKeyframes: Boolean = false,
    keyframeCount: Int = 0,
    onAddKeyframe: () -> Unit = {},
    onRemoveKeyframe: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val displayValue = remember(opacity) { (opacity.coerceIn(0f, 1f) * 100f).roundToInt() }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .testTag("opacity-panel-root")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Opacity",
                color = ApexPalette.TextPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (hasKeyframes) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFFBBF24)) // yellow keyframe signal dot
                    )
                    Spacer(Modifier.width(4.dp))
                }
                Text(
                    text = "$keyframeCount keyframe${if (keyframeCount != 1) "s" else ""}",
                    color = ApexPalette.TextSecondary,
                    fontSize = 11.sp
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        // Live readout: updates on every slider tick.
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "${displayValue}%",
                color = ApexPalette.NeonEmerald,
                fontSize = 30.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace
            )
            IconButton(onClick = onConfirm, modifier = Modifier.size(44.dp)) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = "Confirm opacity",
                    tint = Color.White,
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        Slider(
            value = opacity.coerceIn(0f, 1f),
            onValueChange = onChange,
            valueRange = 0f..1f,
            colors = SliderDefaults.colors(
                thumbColor = ApexPalette.NeonEmerald,
                activeTrackColor = ApexPalette.NeonEmerald,
                inactiveTrackColor = ApexPalette.BorderGlass
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(32.dp)
                .testTag("opacity-slider")
        )

        Spacer(Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "0%",
                color = ApexPalette.TextSecondary,
                fontSize = 11.sp
            )
            Text(
                text = "100%",
                color = ApexPalette.TextSecondary,
                fontSize = 11.sp
            )
        }

        Spacer(Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                OpacityKeyframeButton(
                    label = "Add keyframe",
                    enabled = true,
                    onClick = onAddKeyframe,
                    icon = Icons.Default.Add,
                    tint = ApexPalette.NeonCyan
                )
                OpacityKeyframeButton(
                    label = "Remove keyframe",
                    enabled = keyframeCount > 0,
                    onClick = onRemoveKeyframe,
                    icon = Icons.Default.Remove,
                    tint = ApexPalette.TextTertiary
                )
            }
            Text(
                text = "Drag the playhead, then tap + to pin opacity at 0-100%.",
                color = ApexPalette.TextTertiary,
                fontSize = 10.sp,
                maxLines = 2
            )
        }
    }
}

@Composable
private fun OpacityKeyframeButton(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color
) {
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (enabled) tint.copy(alpha = 0.15f) else ApexPalette.BgElevated)
            .border(
                1.dp,
                if (enabled) tint else ApexPalette.BorderGlass,
                RoundedCornerShape(8.dp)
            )
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (enabled) Color.Black else Color(0xFF9CA3AF),
            modifier = Modifier.size(18.dp)
        )
    }
}
