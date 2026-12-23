package com.apexstudio.app.ui.screens.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.apexstudio.app.ui.theme.EditorPalette

/**
 * Portrait phone and focus layouts use the available weighted viewport; compact
 * landscape hosts can pass [compactHeight] to bound the timeline to its rows.
 */
@Composable
internal fun ColumnScope.CenteredTimelineWorkspace(
    layoutWeight: Float = 1f,
    compactHeight: Dp? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (compactHeight == null) Modifier.weight(layoutWeight) else Modifier.height(compactHeight))
            .clip(RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp))
            .background(
                Brush.verticalGradient(
                    listOf(EditorPalette.Timeline.header, EditorPalette.Timeline.canvas)
                )
            )
            .border(
                width = 1.dp,
                brush = Brush.horizontalGradient(
                    listOf(
                        EditorPalette.Accent.copy(alpha = 0f),
                        EditorPalette.Accent.copy(alpha = 0.35f),
                        EditorPalette.Accent.copy(alpha = 0f)
                    )
                ),
                shape = RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp)
            )
            .testTag("centered-timeline-workspace"),
        content = content
    )
}
