package com.apexstudio.app.data.transitionui

/**
 * Recovered (incomplete) transition-picker UI design values.
 *
 * Source: apex-transition-ui.ts. Only the Dp lines that survived the source
 * filter are kept here, verbatim and in source order, deduped. Section
 * boundaries (pickerSheet, categoryTabs, durationControl, ...) were stripped
 * by the source filter and are NOT invented. See TRANSITION_UI_RECOVERED.md
 * for the full missing list.
 */
object TransitionUiRecovered {
    val DP_LINES: List<String> = listOf(
        "    heightDp: 320,",
        "    minHeightDp: 260,",
        "    maxHeightDp: 440,",
        "    topRadiusDp: 24,",
        "    handleWidthDp: 38,",
        "    handleHeightDp: 4,",
        "    paddingHorizontalDp: 16,",
        "    paddingTopDp: 10,",
        "    paddingBottomDp: 16,",
        "    heightDp: 44,",
        "    searchIconSizeDp: 20,",
        "    closeIconSizeDp: 22,",
        "      heightDp: 30,",
        "      paddingHorizontalDp: 12,",
        "      radiusDp: 999,",
        "    heightDp: 36,",
        "    gapDp: 8,",
        "    paddingVerticalDp: 4,",
        "    pillRadiusDp: 999,",
        "    gapDp: 10,",
        "    cardWidthDp: 78,",
        "    cardHeightDp: 96,",
        "    previewSizeDp: 64,",
        "    previewRadiusDp: 12,",
        "    selectedBorderWidthDp: 2,",
        "    unselectedBorderWidthDp: 1,",
        "      radiusDp: 4,",
        "      paddingHorizontalDp: 5,",
        "      paddingVerticalDp: 2,",
        "      topOffsetDp: 4,",
        "      rightOffsetDp: 4,",
        "    heightDp: 48,",
        "    trackHeightDp: 4,",
        "    thumbSizeDp: 18,",
        "    widthDp: 24,",
        "    heightDp: 24,",
        "    radiusDp: 6,",
        "    iconSizeDp: 14,",
        "    heightDp: 52,",
        "    gapDp: 12,",
        "      heightDp: 42,",
        "      radiusDp: 12,"
    )

    /** Honest count of recovered Dp lines. */
    val recoveredCount: Int get() = DP_LINES.size
}