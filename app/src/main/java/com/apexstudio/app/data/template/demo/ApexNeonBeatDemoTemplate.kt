package com.apexstudio.app.data.template.demo

import com.apexstudio.app.data.template.ApexClipSlot
import com.apexstudio.app.data.template.ApexMusicTrack
import com.apexstudio.app.data.template.ApexTemplate
import com.apexstudio.app.data.template.ApexTextStyle
import com.apexstudio.app.data.template.ApexThemeBackground

/**
 * Demo template: Apex Neon Beat.
 *
 * A single original ApexStudio template authored through the existing
 * [ApexTemplate] / [ApexClipSlot] model so it can be stored and actually
 * applied to preview + export via [com.apexstudio.app.data.template.ApexTemplateProjectFactory]:
 *   - 6 photo/video slots, each 2000 ms (12 s total, 9:16 vertical)
 *   - beat-aligned cut timings (beatMs = 200 ms)
 *   - glitch / cross-dissolve transitions between slots
 *   - per-slot LUT filter + FX colour grade (teal shadows / magenta
 *     "Magic Grade" look) carried in [ApexClipSlot.filter] / [ApexClipSlot.effect]
 *   - text kept fully inside the frame (anchor x/y in 0..1)
 *   - per-slot zoom/pan speed
 *
 * This demo lives OUTSIDE the premium 512 catalog
 * (com.apexstudio.app.data.premium.ApexPremiumTemplates512) on purpose:
 * the 512 catalog enforces 10/15/30 s durations, pinned styles/categories
 * and SHA-pinned wallpapers, so a one-off 12 s "Trending" demo template
 * would fail that strict validation. It is registered here as a standalone
 * demo template and is not mixed into the 512 count.
 *
 * Card artwork: the full-bleed portrait card uses a real photographic image
 * bundled at app/src/main/assets/demo/apex_neon_beat_card.jpg (Neon Night 1
 * by Billie Grace Ward, CC BY 2.0 — see docs/demo/IMAGE-LICENCE.md). If that
 * asset cannot be loaded, the theme background falls back to a procedural
 * opaque teal-to-magenta neon gradient, so the card and preview never go
 * black.
 */
object ApexNeonBeatDemoTemplate {

    const val ID = "apex_neon_beat"
    const val NAME = "Apex Neon Beat"
    const val CATEGORY = "Trending"
    const val TOTAL_DURATION_MS = 12_000L
    const val SLOT_COUNT = 6
    const val BEAT_MS = 200L

    /** The bundled real photographic card image (portrait 720x1280). */
    const val CARD_IMAGE_ASSET = "demo/apex_neon_beat_card.jpg"

    /**
     * The demo template. Every field is a real repo id:
     *   filter   -> bundled LUT (FilterManifest / ApexTemplateCatalog.FILTER_IDS)
     *   effect   -> FxPreset (ApexPremiumCatalog.FX_IDS)
     *   transition -> PackedTransitionGlEffect builtin
     *   font     -> ApexTemplateCatalog.FONT_FAMILIES
     *   animation -> ShortsTemplateCatalog.ANIMATIONS
     *   music    -> FreeRoyaltyMusic.CATALOG
     */
    val TEMPLATE: ApexTemplate = ApexTemplate(
        id = ID,
        name = NAME,
        category = CATEGORY,
        aspectRatio = "9:16",
        beatMs = BEAT_MS,
        clipSlots = listOf(
            // Slot 0 — 0..2000 ms : magic-grade opening (teal shadows / magenta highlights)
            ApexClipSlot(
                durationMs = 2000,
                transition = "glitch",
                transitionDurationMs = 400,
                effect = "rgb_jitter",
                effectIntensity = 0.4f,
                speed = 1.05f,
                filter = "cinema_teal",
                filterIntensity = 0.8f
            ),
            // Slot 1 — 2000..4000 ms
            ApexClipSlot(
                durationMs = 2000,
                transition = "glitch",
                transitionDurationMs = 400,
                effect = "glitch",
                effectIntensity = 0.35f,
                speed = 1.0f,
                filter = "neon_contrast",
                filterIntensity = 0.7f
            ),
            // Slot 2 — 4000..6000 ms
            ApexClipSlot(
                durationMs = 2000,
                transition = "glitch",
                transitionDurationMs = 400,
                effect = "rgb_jitter",
                effectIntensity = 0.3f,
                speed = 1.08f,
                filter = "cinema_teal",
                filterIntensity = 0.8f
            ),
            // Slot 3 — 6000..8000 ms
            ApexClipSlot(
                durationMs = 2000,
                transition = "glitch",
                transitionDurationMs = 400,
                effect = "glitch",
                effectIntensity = 0.35f,
                speed = 1.0f,
                filter = "neon_contrast",
                filterIntensity = 0.7f
            ),
            // Slot 4 — 8000..10000 ms
            ApexClipSlot(
                durationMs = 2000,
                transition = "glitch",
                transitionDurationMs = 400,
                effect = "rgb_jitter",
                effectIntensity = 0.4f,
                speed = 1.05f,
                filter = "cinema_teal",
                filterIntensity = 0.8f
            ),
            // Slot 5 — 10000..12000 ms : simple end card
            ApexClipSlot(
                durationMs = 2000,
                transition = "cross_dissolve",
                transitionDurationMs = 500,
                effect = "vignette",
                effectIntensity = 0.3f,
                speed = 1.0f,
                filter = "midnight_dark",
                filterIntensity = 0.6f
            )
        ),
        musicTrack = ApexMusicTrack(
            id = "track_cyberpunk",
            source = "royalty",
            title = "Cyberpunk Pulse",
            bpm = 128,
            durationMs = 16_000L
        ),
        themeBackground = ApexThemeBackground(
            wallpaperAssetId = "neon-city",
            assetPath = CARD_IMAGE_ASSET,
            sha256 = "",
            name = "Neon Night",
            fallbackStartArgb = 0xFF0A1628L, // opaque deep teal
            fallbackEndArgb = 0xFFB5179EL,   // opaque magenta
            inset = 0.04f,
            mode = "GRADIENT" // procedural gradient fallback if the real image is unavailable
        ),
        textStyle = ApexTextStyle(
            fontFamily = "anton",
            titleColorArgb = 0xFF00F2FFL, // bright cyan/teal
            subtitleColorArgb = 0xFFFF00E5L, // magenta
            titleAnimation = "SLIDE_UP",
            subtitleAnimation = "FADE_IN",
            titleSizeScale = 1.5f,
            subtitleSizeScale = 0.7f,
            sampleTitle = "APEX NEON BEAT",
            sampleSubtitle = "Beat-sync · 12 s · 6 slots · teal/magenta grade",
            textAlign = "CENTER",
            isBold = true,
            isItalic = false,
            letterSpacingEm = 0.1f,
            bgArgb = null,
            titleX = 0.5f,
            titleY = 0.18f,
            subtitleX = 0.5f,
            subtitleY = 0.86f
        )
    )

    /** Demo-specific validation (the premium 512 validator does not cover category "Trending"). */
    fun reasonsFor(t: ApexTemplate): MutableList<String> {
        val r = mutableListOf<String>()
        if (t.id != ID) r += "unexpected id ${t.id}"
        if (t.name != NAME) r += "unexpected name ${t.name}"
        if (t.category != CATEGORY) r += "unexpected category ${t.category}"
        if (t.aspectRatio != "9:16") r += "aspect must be 9:16"
        if (t.totalDurationMs != TOTAL_DURATION_MS) r += "duration must be 12000 ms"
        if (t.slotCount != SLOT_COUNT) r += "slots must be 6"
        if (t.beatMs != BEAT_MS) r += "beat must be 200 ms"
        // Text must be fully inside the frame (anchors in 0..1).
        with(t.textStyle) {
            if (titleX !in 0f..1f || titleY !in 0f..1f) r += "title anchor outside frame"
            if (subtitleX !in 0f..1f || subtitleY !in 0f..1f) r += "subtitle anchor outside frame"
            if (sampleTitle.isBlank()) r += "blank title"
        }
        // Every slot must carry a filter + effect (grade/effects applied) and be beat-aligned.
        t.clipSlots.forEachIndexed { index, s ->
            if (s.durationMs != 2000L) r += "slot $index duration must be 2000 ms"
            if (s.durationMs % BEAT_MS != 0L) r += "slot $index not beat-aligned"
            if (s.filter.isBlank()) r += "slot $index missing filter (grade not applied)"
            if (s.effect.isBlank()) r += "slot $index missing effect (FX not applied)"
        }
        // Music must cover the 12 s template duration.
        if (t.musicTrack.durationMs < TOTAL_DURATION_MS) {
            r += "music duration ${t.musicTrack.durationMs} ms does not cover template ${TOTAL_DURATION_MS} ms"
        }
        return r
    }

    fun isValid(): Boolean = reasonsFor(TEMPLATE).isEmpty()
}
