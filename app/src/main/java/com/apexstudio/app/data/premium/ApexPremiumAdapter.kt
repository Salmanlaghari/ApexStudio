package com.apexstudio.app.data.premium

import com.apexstudio.app.data.template.ApexClipSlot
import com.apexstudio.app.data.template.ApexMusicTrack
import com.apexstudio.app.data.template.ApexTemplate
import com.apexstudio.app.data.template.ApexTemplateLoadResult
import com.apexstudio.app.data.template.ApexTextStyle
import com.apexstudio.app.data.template.ApexThemeBackground

/**
 * Premium 512 (10s/15s/30s) -> the proven [ApexTemplate] shape.
 *
 * The pack's own screen/composition/factory were NOT integrated: its
 * factory partitioned the whole source clip (timeline duration was the
 * source length, not 10/15/30s), its backdrop existed only in its preview
 * composition (not in the applied editor project/export), and its music
 * lived in cacheDir. The existing gallery grid, Community tab, Apply
 * picker and ApexTemplateProjectFactory already do backdrop track +
 * exact slot windows + durable music correctly, so premium data rides
 * that path instead of a second parallel 512 system.
 */
object ApexPremiumAdapter {

    fun loadAsApexTemplates(): ApexTemplateLoadResult {
        val premium = ApexPremiumCatalog.loadFromCode()
        return ApexTemplateLoadResult(
            templates = premium.templates.map { it.toApexTemplate() },
            skippedIds = premium.skippedIds,
            errors = premium.errors
        )
    }

    fun ApexPremiumTemplate.toApexTemplate(): ApexTemplate = ApexTemplate(
        id = id,
        name = name,
        category = category,
        aspectRatio = aspectRatio,
        beatMs = beatMs,
        clipSlots = clipSlots.map { s ->
            ApexClipSlot(
                durationMs = s.durationMs,
                transition = s.transition,
                transitionDurationMs = s.transitionDurationMs,
                effect = s.effect,
                effectIntensity = s.effectIntensity,
                speed = s.speed,
                filter = s.filter,
                filterIntensity = s.filterIntensity
            )
        },
        musicTrack = ApexMusicTrack(
            id = musicTrack.id,
            source = "premium-royalty", // explicit exact-loop marker
            title = musicTrack.title,
            bpm = musicTrack.bpm,
            // Exact looped length == template duration (no silent tail).
            durationMs = musicTrack.loopToDurationMs
        ),
        themeBackground = ApexThemeBackground(
            wallpaperAssetId = themeBackground.wallpaperAssetId,
            assetPath = themeBackground.assetPath,
            sha256 = themeBackground.sha256,
            name = themeBackground.name,
            fallbackStartArgb = themeBackground.fallbackStartArgb,
            fallbackEndArgb = themeBackground.fallbackEndArgb,
            inset = themeBackground.inset,
            mode = themeBackground.mode
        ),
        textStyle = ApexTextStyle(
            fontFamily = textStyle.fontFamily,
            titleColorArgb = textStyle.titleColorArgb,
            subtitleColorArgb = textStyle.subtitleColorArgb,
            titleAnimation = textStyle.titleAnimation,
            subtitleAnimation = textStyle.subtitleAnimation,
            titleSizeScale = textStyle.titleSizeScale,
            subtitleSizeScale = textStyle.subtitleSizeScale,
            sampleTitle = textStyle.sampleTitle,
            sampleSubtitle = textStyle.sampleSubtitle,
            textAlign = textStyle.textAlign,
            isBold = textStyle.isBold,
            isItalic = textStyle.isItalic,
            letterSpacingEm = textStyle.letterSpacingEm,
            bgArgb = textStyle.bgArgb,
            titleX = textStyle.titleX,
            titleY = textStyle.titleY,
            subtitleX = textStyle.subtitleX,
            subtitleY = textStyle.subtitleY
        )
    )
}
