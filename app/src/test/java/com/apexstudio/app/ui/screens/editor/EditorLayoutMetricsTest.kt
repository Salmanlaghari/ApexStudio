package com.apexstudio.app.ui.screens.editor

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Test

class EditorLayoutMetricsTest {
    @Test
    fun brandedChromeUsesComfortableHeaderAndTransportDimensions() {
        assertEquals(52.dp, EditorLayoutMetrics.TopBarHeight)
        assertEquals(10.dp, EditorLayoutMetrics.TopBarHorizontalPadding)
        assertEquals(68.dp, EditorLayoutMetrics.PlaybackBarHeight)
        assertEquals(48.dp, EditorLayoutMetrics.TimelineActionHeight)
        assertEquals(44.dp, EditorLayoutMetrics.TimelineLayerControlsHeight)
        assertEquals(24.dp, EditorLayoutMetrics.TimelineExtraVideoLayerHeight) // 24dp since the 10 Dec 2026 preview rebalance
        assertEquals(68.dp, EditorLayoutMetrics.TimelineHostExtraHeight) // 44 + 24 since the 10 Dec 2026 preview rebalance
    }

    @Test
    fun optionalPreviewFrameUsesASubtleCornerRadius() {
        assertEquals(14.dp, EditorLayoutMetrics.PreviewCornerRadius)
    }
}
