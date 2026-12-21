package com.apexstudio.app.data.capcutux

import com.apexstudio.app.data.premium.ApexPremiumTemplate

/**
 * Bridges ApexStudio's 512-template [ApexPremiumTemplate] catalog into the
 * decoupled [ApexTemplateFeed] cards used by CapCutStyleTemplatesScreen.
 */
object ApexPremiumTemplateFeedAdapter {
    fun fromPremium(templates: List<ApexPremiumTemplate>): List<TemplateFeedCard> =
        ApexTemplateFeed.fromSources(
            templates.map { tpl ->
                TemplateFeedSourceItem(
                    id = tpl.id,
                    title = tpl.name,
                    category = tpl.category,
                    durationSec = (tpl.durationMs / 1000L).toInt().coerceAtLeast(3),
                    aspectLabel = tpl.aspectRatio,
                    startColorArgb = tpl.themeBackground.fallbackStartArgb,
                    endColorArgb = tpl.themeBackground.fallbackEndArgb,
                    accentColorArgb = tpl.textStyle.titleColorArgb,
                    tags = listOf(tpl.category, tpl.platform, tpl.styleId).filter { it.isNotBlank() }
                )
            }
        )
}
