package com.apexstudio.app.data.templategallery

/**
 * Recovered UI constants for the v2 template gallery ("Obsidian Glass Studio").
 *
 * Source: `apex-template-gallery-ui.ts` (partial recovery). Only Px metric lines
 * survived extraction, so every colour is MISSING (see gaps below) and is left
 * unset rather than invented. Non-Px lines (font weights, opacity, strings,
 * chip labels) are also missing.
 *
 * Recovered verbatim. Do not add invented values.
 */
object TemplateGalleryUiRecovered {

    object Header {
        const val heightPx = 64
        const val paddingHorizontalPx = 16
        const val borderBottomWidthPx = 1
        const val titleFontSizePx = 24
        const val titleLetterSpacingPx = -0.5f
        const val subtitleFontSizePx = 12
    }

    object SearchBar {
        const val heightPx = 46
        const val borderRadiusPx = 14
        const val marginHorizontalPx = 16
        const val marginTopPx = 10
        const val marginBottomPx = 12
        const val borderWidthPx = 1
        const val inputFontSizePx = 14
        const val iconSizePx = 18
    }

    object ChipsBar {
        const val heightPx = 36
        const val borderRadiusPx = 999
        const val paddingHorizontalPx = 14
        const val gapPx = 8
        const val containerPaddingHorizontalPx = 16
        const val containerMarginBottomPx = 14
        const val fontSizePx = 13
        const val borderWidthPx = 1
        // GAP: 25 chip labels not recovered.
    }

    object Grid {
        const val columnGapPx = 12
        const val rowGapPx = 16
        const val paddingHorizontalPx = 16
        const val paddingBottomPx = 28
    }

    object Card {
        const val borderRadiusPx = 18
        const val borderWidthPx = 1
        const val footerPaddingHorizontalPx = 10
        const val footerPaddingTopPx = 8
        const val footerPaddingBottomPx = 10
        const val titleFontSizePx = 14
        const val metaRowGapPx = 10
        const val metaMarginTopPx = 4
        const val durationTextSizePx = 11
        const val durationIconSizePx = 12
        const val usesTextSizePx = 11
        const val usesIconSizePx = 12
        val bottomScrimGradient = listOf("rgba(7, 8, 13, 0)", "rgba(7, 8, 13, 0.88)")
    }

    object Badges {
        // Badge names/order per seq 603 prompt; gradients in seq 606 source order.
        data class BadgeSpec(
            val gradient: List<String>,
            val heightPx: Int,
            val borderRadiusPx: Int,
            val paddingHorizontalPx: Int,
            val fontSizePx: Int,
            val letterSpacingPx: Float,
            val topPx: Int,
            val leftPx: Int,
            val shadowRadiusPx: Int
        )

        val trending = BadgeSpec(
            gradient = listOf("#FF3D68", "#FF8A00"),
            heightPx = 22, borderRadiusPx = 7, paddingHorizontalPx = 8,
            fontSizePx = 10, letterSpacingPx = 0.6f, topPx = 10, leftPx = 10, shadowRadiusPx = 8
        )
        val latest = BadgeSpec(
            gradient = listOf("#00F0FF", "#2563EB"),
            heightPx = 22, borderRadiusPx = 7, paddingHorizontalPx = 8,
            fontSizePx = 10, letterSpacingPx = 0.6f, topPx = 10, leftPx = 10, shadowRadiusPx = 8
        )
        val top = BadgeSpec(
            gradient = listOf("#FFD700", "#F59E0B"),
            heightPx = 22, borderRadiusPx = 7, paddingHorizontalPx = 8,
            fontSizePx = 10, letterSpacingPx = 0.6f, topPx = 10, leftPx = 10, shadowRadiusPx = 8
        )
        val newBadge = BadgeSpec(
            gradient = listOf("#10B981", "#06B6D4"),
            heightPx = 22, borderRadiusPx = 7, paddingHorizontalPx = 8,
            fontSizePx = 10, letterSpacingPx = 0.6f, topPx = 10, leftPx = 10, shadowRadiusPx = 8
        )
    }

    object Overlays {
        // Sub-key names not recovered; groups verbatim in source order.
        data class OverlaySpec(
            val sizePx: Int? = null,
            val iconSizePx: Int? = null,
            val borderWidthPx: Int? = null,
            val borderRadiusPx: Int? = null,
            val heightPx: Int? = null,
            val paddingHorizontalPx: Int? = null,
            val fontSizePx: Int? = null,
            val topPx: Int? = null,
            val leftPx: Int? = null,
            val bottomPx: Int? = null,
            val rightPx: Int? = null
        )

        // play icon overlay (sizePx 42), slot count chip (bottom-left), favourite heart (top-right)
        val playIcon = OverlaySpec(sizePx = 42, iconSizePx = 18, borderWidthPx = 1, borderRadiusPx = 999)
        val slotCountChip = OverlaySpec(heightPx = 22, borderRadiusPx = 7, paddingHorizontalPx = 7, borderWidthPx = 1, fontSizePx = 10, bottomPx = 10, leftPx = 10)
        val favouriteHeart = OverlaySpec(sizePx = 32, borderRadiusPx = 999, borderWidthPx = 1, iconSizePx = 16, topPx = 10, rightPx = 10)
    }

    object LoadingShimmer {
        const val cardBorderRadiusPx = 18
        const val chipBorderRadiusPx = 999
        // GAP: shimmer colours not recovered.
    }

    object EmptyState {
        const val iconSizePx = 48
        const val titleFontSizePx = 18
        const val subtitleFontSizePx = 13
        const val resetButtonHeightPx = 40
        const val resetButtonBorderRadiusPx = 12
    }
}

/**
 * GAPS (not invented): screen background colour; all gallery colours (header
 * title/subtitle, search background/border/placeholder/icon, chip selected/
 * unselected background/text/border, card background/border/title/meta, badge
 * text, overlay backgrounds/icons, shimmer base/highlight, empty-state and
 * reset-button colours) are missing because seq 599 has no gallery colour
 * lines. Chips list (25 labels), grid column count, card aspect ratio/image
 * height, font weights, opacity, badge labels, screen section all missing.
 * Ambiguous gradient ['#FF2A5F','#FF6B35'] preserved in
 * TEMPLATE_GALLERY_UI_RECOVERED_LINES (not assigned).
 */
object TemplateGalleryUiRecoveredLines {
    val ambiguousGradient = listOf("#FF2A5F", "#FF6B35")
}