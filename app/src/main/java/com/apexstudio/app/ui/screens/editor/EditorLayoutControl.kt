package com.apexstudio.app.ui.screens.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apexstudio.app.ui.theme.EditorPalette as ApexPalette

internal fun clampTimelinePaneHeightDp(
    requestedDp: Float,
    availableDp: Float,
    compactDp: Float,
    minPreviewDp: Float = 180f,
    handleDp: Float = 36f
): Float {
    val maxAllowed = (availableDp - minPreviewDp - handleDp).coerceAtLeast(0f)
    val minAllowed = compactDp.coerceAtLeast(0f).coerceAtMost(maxAllowed)
    return requestedDp.coerceIn(minAllowed, maxAllowed)
}

internal fun pinchScaleFactor(previousSpanPx: Float, currentSpanPx: Float): Float {
    if (previousSpanPx <= 0f || currentSpanPx <= 0f) return 1f
    if (!previousSpanPx.isFinite() || !currentSpanPx.isFinite()) return 1f
    val result = currentSpanPx / previousSpanPx
    return if (result.isFinite() && result > 0f) result else 1f
}

@Composable
fun TimelineDividerHandle(onReset: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(28.dp)
            .testTag("timeline-resize-handle")
            .semantics { contentDescription = "Resize timeline. Drag up or down; tap to reset." }
            .clickable { onReset() },
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(width = 56.dp, height = 6.dp)
                    .clip(CircleShape)
                    .background(
                        brush = Brush.horizontalGradient(
                            colors = listOf(ApexPalette.NeonCyan, Color(0xFF9B5CFF))
                        )
                    )
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "Timeline — upar/neeche kheenchon",
                color = Color(0xFF9E9EA7),
                fontSize = 10.sp,
                style = MaterialTheme.typography.labelSmall
            )
        }
    }
}

@Composable
fun TransformBoxToggle(enabled: Boolean, onToggle: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val bg = if (enabled) ApexPalette.NeonCyan else Color(0xFF1E1E24)
    val fg = if (enabled) Color.Black else Color(0xFFD6D6DE)
    val borderColor = if (enabled) ApexPalette.NeonCyan else Color(0xFF3A3A44)
    Surface(
        modifier = modifier
            .defaultMinSize(minHeight = 40.dp)
            .height(40.dp)
            .testTag("transform-box-toggle")
            .semantics { contentDescription = if (enabled) "Move and size on. Tap to turn off." else "Move and size off. Tap to turn on." }
            .clip(RoundedCornerShape(20.dp))
            .clickable { onToggle(!enabled) },
        shape = RoundedCornerShape(20.dp),
        color = bg,
        contentColor = fg,
        border = androidx.compose.foundation.BorderStroke(1.dp, borderColor)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(if (enabled) Color.Black else Color(0xFF6E6E7A))
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "Move & size",
                color = fg,
                fontSize = 13.sp,
                fontWeight = if (enabled) FontWeight.SemiBold else FontWeight.Normal,
                style = MaterialTheme.typography.labelMedium
            )
        }
    }
}
