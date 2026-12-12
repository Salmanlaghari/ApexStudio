package com.apexstudio.app.ui.screens.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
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
