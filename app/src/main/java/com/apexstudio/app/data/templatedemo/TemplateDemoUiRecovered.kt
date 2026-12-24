package com.apexstudio.app.data.templatedemo

/**
 * Recovered UI constants for the v2 template demo screen.
 *
 * Source: `apex-template-demo-ui.ts` (partial recovery). Only Px metric lines
 * survived extraction, so all demo colours are MISSING (see gaps). Original
 * nested-object key names were filtered out and are named nested1/nested2/...
 * here in original order. Behaviour spec (auto-play + loop, tap preview to
 * pause/play, tap slot to jump, Apply opens editor) is recorded as a comment
 * only — no verbatim behaviour object was recovered.
 *
 * Recovered verbatim. Do not add invented values.
 */
object TemplateDemoUiRecovered {

    object Screen {
        const val safeAreaTopPx = 44
        const val safeAreaBottomPx = 34
        const val safeAreaHorizontalPx = 16
    }

    object TopBar {
        const val heightPx = 56
        const val paddingHorizontalPx = 16
        const val rightActionsGapPx = 10

        // nested1: back/close round button (original key name missing)
        object Nested1 {
            const val sizePx = 40
            const val borderRadiusPx = 999
            const val borderWidthPx = 1
            const val iconSizePx = 20
        }
        // nested2, nested3: right action round buttons
        object Nested2 {
            const val sizePx = 40
            const val borderRadiusPx = 999
            const val borderWidthPx = 1
            const val iconSizePx = 18
        }
        object Nested3 {
            const val sizePx = 40
            const val borderRadiusPx = 999
            const val borderWidthPx = 1
            const val iconSizePx = 18
        }
    }

    object PreviewStage {
        const val borderRadiusPx = 22
        const val marginHorizontalPx = 16
        const val marginTopPx = 4
        const val marginBottomPx = 12
        const val borderWidthPx = 1

        // nested1: play/pause button
        object Nested1 {
            const val sizePx = 64
            const val borderRadiusPx = 999
            const val borderWidthPx = 1.5f
            const val iconSizePx = 26
        }
    }

    object ProgressBar {
        const val heightPx = 4
        const val borderRadiusPx = 999
        const val marginHorizontalPx = 16
        const val marginBottomPx = 12
        const val thumbSizePx = 10
        val fillGradient = listOf("#00F0FF", "#8B5CF6")
    }

    object TemplateInfo {
        const val paddingHorizontalPx = 16
        const val marginBottomPx = 10
        const val titleFontSizePx = 22
        const val titleLetterSpacingPx = -0.3f
        const val metaRowGapPx = 12
        const val metaMarginTopPx = 6

        // nested1: badge chip
        object Nested1 {
            const val heightPx = 24
            const val borderRadiusPx = 8
            const val paddingHorizontalPx = 10
            const val borderWidthPx = 1
            const val fontSizePx = 11
        }
        const val durationTextSizePx = 13
        const val durationIconSizePx = 14
        const val usesTextSizePx = 13
        const val usesIconSizePx = 14
    }

    object MusicRow {
        const val heightPx = 46
        const val borderRadiusPx = 14
        const val marginHorizontalPx = 16
        const val marginBottomPx = 12
        const val paddingHorizontalPx = 12
        const val borderWidthPx = 1
        const val iconSizePx = 16
        const val titleFontSizePx = 13
        const val typeBadgeFontSizePx = 11

        // nested1: play button
        object Nested1 {
            const val sizePx = 32
            const val borderRadiusPx = 999
            const val iconSizePx = 16
        }
    }

    object SlotsStrip {
        const val heightPx = 82
        const val paddingHorizontalPx = 16
        const val marginBottomPx = 14
        const val gapPx = 10
        const val thumbnailWidthPx = 54
        const val thumbnailHeightPx = 76
        const val thumbnailBorderRadiusPx = 12
        const val unselectedBorderWidthPx = 1
        const val selectedBorderWidthPx = 2

        // nested1: slot index badge
        object Nested1 {
            const val sizePx = 18
            const val borderRadiusPx = 6
            const val fontSizePx = 10
            val position = Pair(4, 4) // topPx, leftPx
        }
        // nested2: duration chip
        object Nested2 {
            const val heightPx = 16
            const val borderRadiusPx = 5
            const val paddingHorizontalPx = 4
            const val fontSizePx = 9
            val position = Pair(4, 4) // bottomPx, rightPx
        }
    }

    object ApplyButton {
        const val heightPx = 54
        const val borderRadiusPx = 16
        const val marginHorizontalPx = 16
        const val marginBottomPx = 8
        const val textSizePx = 16
        const val iconSizePx = 18
        const val shadowRadiusPx = 14
        val gradient = listOf("#00F0FF", "#2563EB")
    }

    // GAP: all demo colours missing (no 'Colour:' lines in seq 599 after PNG list).
    // GAP: behaviour object missing (auto-play+loop, tap preview pause/play,
    //      tap slot to jump, Apply opens editor) — recorded as comment only.
    // GAP: font weights, opacity, aspect ratio, strings missing.
}