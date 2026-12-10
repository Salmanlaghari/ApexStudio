package com.apexstudio.app.ui.screens.editor

import androidx.compose.ui.unit.dp

/** Shared dimensions for the ApexStudio-branded editor chrome. */
internal object EditorLayoutMetrics {
    val TopBarHeight = 52.dp
    val TopBarHorizontalPadding = 10.dp
    /** 24dp timecode space above a comfortable 44dp transport-control row. */
    val PlaybackBarHeight = 68.dp
    val TimelineActionHeight = 48.dp
    /** The compact layer controls remain 44dp tall and comfortably tappable. */
    val TimelineLayerControlsHeight = 44.dp
    /** 24dp (was 36): preview-space rebalance, Prince 10 Dec 2026 — the
     * preview pane gets the reclaimed height; layer rows keep their own
     * content-sized heights and the 44dp controls stay tappable. */
    val TimelineExtraVideoLayerHeight = 24.dp
    /** Pane budget: additional video-layer viewport only. The 44dp
     * Snap/Ripple chip bar is gone (reference layout, Prince
     * 10 Dec 2026 — toggles live in the timeline options menu), so
     * its height goes to the preview. */
    val TimelineHostExtraHeight = TimelineExtraVideoLayerHeight
    /** 46dp reference toolbar row plus its 4dp top/bottom inset. */
    val ReferenceToolbarHeight = 54.dp
    val PreviewCornerRadius = 14.dp
    val PlaybackCornerRadius = 12.dp
}
