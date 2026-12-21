package com.apexstudio.app.data.premium

import com.apexstudio.app.data.gl.PackedTransitionGlEffect
import com.apexstudio.app.domain.model.SpeedCurveMath

/**
 * Strict, fail-closed validator + loader for the 512 premium templates.
 *
 * Pinned sets verified against the live repo: FreeRoyaltyMusic.CATALOG,
 * transmission_templates.json LUT/FX ids, PackedTransitionGlEffect builtins,
 * ShortsTemplateCatalog fonts/animations and backgrounds/wallpapers.json SHA pins.
 * Anything that could create a black frame, a silent tail or a stalled
 * multi-input graph is rejected before it reaches the UI.
 */
object ApexPremiumCatalog {


    val ROYALTY_TRACK_IDS: Set<String> = setOf(
        "track_cinematic", "track_cyberpunk", "track_lofi", "track_acoustic", "track_phonk",
        "track_ambient", "track_tropical", "track_corporate", "track_rock", "track_meditation",
        "track_lofi_vintage", "track_anime_sparkle", "track_drill_trap", "track_retro_80s",
        "track_pop_energy", "track_rush_electro", "track_slowmo_epic", "track_acoustic_warm",
        "track_synthwave_sunset", "track_orchestral_epic", "track_matrix_cyber", "track_lofi_rain",
        "track_urban_hiphop", "track_chillhop_cozy", "track_action_rock", "track_vintage_jazz",
        "track_phonk_drift_fast", "track_fashion_house", "track_dark_ambient", "track_ethnic_deep",
        "track_techno_pulse", "track_indie_pop", "track_zen_meditation", "track_cinema_trailer",
        "track_edm_rave"
    )

    val FILTER_IDS: Set<String> = setOf(
        "blockbuster_warm", "cinema_teal", "desert_sand", "eighties_grain", "epic_dawn",
        "forest_green", "fresh_face", "fuji_chrome", "golden_hour", "high_contrast_charcoal",
        "hollywood", "kodak_35mm", "laser_grid", "matrix_green", "midnight_dark", "mountain_air",
        "neon_contrast", "neon_green", "neon_purple", "noir_classic", "ocean_blue", "pastel_tone",
        "polaroid_fade", "rainy_window", "rose_gold", "street_blue", "studio_glow", "subway_light",
        "sunset_gold", "synthwave_pink", "teal_orange", "vhs_warm"
    )

    val FX_IDS: Set<String> = setOf(
        "anamorphic", "bleach_bypass", "bloom", "bokeh_overlay", "camera_wobble", "chromatic",
        "datamosh", "dust_scratches", "film_grain", "glitch", "glow_diffuse", "halation",
        "kaleidoscope", "lens_flare", "light_leak", "motion_streak", "pixel_sort", "prism",
        "radial_blur", "rgb_jitter", "scanlines", "shake", "soft_blur", "sparkle", "strobe",
        "sun_beam", "technicolor_strip", "tilt_shift", "vhs", "vignette"
    )

    /** Builtins minus the intentional solid-midpoint ids (design, not a bug). */
    val ALLOWED_TRANSITIONS: Set<String> = setOf(
        "cross_dissolve", "cross", "dissolve", "wipe_left", "wipe", "zoom_blur", "zoom",
        "zoom_push", "slide_left", "slide", "glitch", "wipe_right", "wipe_up", "wipe_down",
        "clock_wipe", "radial_wipe", "circle", "slide_right", "slide_up", "light_leak",
        "cross_blur", "blur", "doorway", "pixelize", "crosswarp"
    )

    val FONT_FAMILIES: Set<String> =
        setOf("bebas", "poppins", "serif", "anton", "montserrat", "monospace", "sans", "cursive")

    val ANIMATIONS: Set<String> = setOf("FADE_IN", "SLIDE_UP", "SLIDE_BOUNCE", "BOUNCE")

    val BACKDROP_MODES: Set<String> = setOf("WALLPAPER", "GRADIENT", "GRID", "BOKEH")
    val PLATFORMS: Set<String> = setOf("TikTok", "CapCut", "Snapchat", "Instagram")

    /** Exact premium duration classes. */
    val ALLOWED_DURATIONS: Set<Long> = setOf(10_000L, 15_000L, 30_000L)

    /** <=6 video sequences keeps MultipleInputVideoGraph responsive. */
    const val MAX_SLOTS = 6

    val WALLPAPERS: Map<String, WallpaperPin> = mapOf(
        "cyber-portal" to WallpaperPin("wallpapers/cyber-portal.jpg", "0b8aa4082e9be7ab4d3f7ccff147e44d79aec74522a34801bd22c851092894cb"),
        "neon-city" to WallpaperPin("wallpapers/neon-city.jpg", "f450b26224cce5573ce07bed51376e9db14d98196e965bec9c459339309522d0"),
        "virtual-studio" to WallpaperPin("wallpapers/virtual-studio.jpg", "063eb24735f7addedf6707904919328d6f841d697dc2d302ccd9de30c279bca5"),
        "deep-space" to WallpaperPin("wallpapers/deep-space.jpg", "01d5f7b2dde3b5c8801b09def8093e4a008c4d57646a59905c45eca3ede66e34"),
        "matrix-grid" to WallpaperPin("wallpapers/matrix-grid.jpg", "f05a12d221410985aa2d20e5ef18428658cebedf0b7257bcb4b2bc02d61edc71"),
        "aurora-borealis" to WallpaperPin("wallpapers/aurora-borealis.jpg", "47e195fa346f4a48742a724e2bb76c6e58d45bf8c3cf788c30c365adf985ac2f"),
        "ocean-dusk" to WallpaperPin("wallpapers/ocean-dusk.jpg", "64ea3cea99658394e3add5b805292e8ae7149b7c7bae393eb5566685fb115dd3"),
        "sandstone-sunrise" to WallpaperPin("wallpapers/sandstone-sunrise.jpg", "3984b0e89652ae567cfa6c842930faea6d495f6e53378d1805948f72ced8603e"),
        "cinema-bokeh" to WallpaperPin("wallpapers/cinema-bokeh.jpg", "9c823aacae0429f4525d51ad4ec0f7acd26b84a84f6dca451625c40fdf3a92a2"),
        "rose-gold" to WallpaperPin("wallpapers/rose-gold.jpg", "5a4a78ef931b4957bbb7ef2bac692c78fffae00d6cb0e5b4960ce01996f118d1")
    )

    data class WallpaperPin(val assetPath: String, val sha256: String)

    /** The typed Kotlin catalog is the authority — .kt-only paste works. */
    fun codeCatalog(): ApexPremiumCatalogFile = ApexPremiumCatalogFile(
        version = 4,
        asset = "typed-kotlin",
        count = ApexPremiumTemplates512.ALL.size,
        description = "512 premium 10s/15s/30s templates authored as typed Kotlin code.",
        templates = ApexPremiumTemplates512.ALL
    )

    fun loadFromCode(): ApexPremiumLoadResult = validate(codeCatalog())

    fun validate(file: ApexPremiumCatalogFile): ApexPremiumLoadResult {
        val errors = mutableListOf<String>()
        val skipped = mutableListOf<String>()
        if (file.version != 4) errors += "Unsupported version ${file.version}"
        if (file.count != file.templates.size) errors += "Header count ${file.count} != ${file.templates.size}"
        if (file.templates.size < 500) errors += "Fewer than 500 templates"

        val seen = HashSet<String>()
        val good = ArrayList<ApexPremiumTemplate>(file.templates.size)
        file.templates.forEach { t ->
            val reasons = reasonsFor(t)
            if (t.id in seen) reasons += "duplicate id"
            if (reasons.isEmpty()) { seen += t.id; good += t } else {
                skipped += t.id
                errors += "template ${t.id}: ${reasons.joinToString("; ")}"
            }
        }
        val byStyle = good.groupBy { it.styleId }
        ApexPremiumStyles.ALL.forEach { st ->
            if ((byStyle[st.key]?.size ?: 0) != 32) errors += "style ${st.key} must have 32 templates"
        }
        ALLOWED_DURATIONS.forEach { d ->
            if (good.none { it.durationMs == d }) errors += "no templates of ${d}ms"
        }
        return ApexPremiumLoadResult(good, skipped, errors)
    }

    fun reasonsFor(t: ApexPremiumTemplate): MutableList<String> {
        val r = mutableListOf<String>()
        if (t.id.isBlank() || t.name.isBlank()) r += "blank id/name"
        if (t.platform !in PLATFORMS) r += "unknown platform ${t.platform}"
        val style = ApexPremiumStyles.byKey(t.styleId)
        if (style == null) r += "unknown style ${t.styleId}"
        else {
            if (t.category != style.label) r += "category does not match style"
            if (t.themeBackground.mode != style.backdropMode) r += "backdrop mode does not match style"
            if (t.textStyle.fontFamily != style.fontFamily) r += "font does not match style"
            if (t.musicTrack.bpm !in style.bpmMin..style.bpmMax) r += "music bpm outside style range"
            if (t.themeBackground.fallbackStartArgb != style.fallbackStartArgb ||
                t.themeBackground.fallbackEndArgb != style.fallbackEndArgb
            ) r += "palette does not match style"
        }
        if (t.durationMs !in ALLOWED_DURATIONS) r += "duration ${t.durationMs}ms is not 10/15/30s"
        if (t.aspectRatio != "9:16") r += "premium reels must be 9:16"
        if (t.beatMs <= 0L || t.durationMs % t.beatMs != 0L) r += "beat does not divide duration"
        if (t.slotCount !in 4..MAX_SLOTS) r += "slot count must be 4..$MAX_SLOTS"
        if (t.slotDurationMs != t.durationMs) r += "slots ${t.slotDurationMs}ms != exact ${t.durationMs}ms"
        val m = t.musicTrack
        if (m.source != "royalty" || m.id !in ROYALTY_TRACK_IDS) r += "music not an offline royalty track"
        if (m.sourceDurationMs <= 0L) r += "music source duration invalid"
        if (m.loopToDurationMs != t.durationMs) r += "music not looped to exact template duration"
        val bg = t.themeBackground
        val pin = WALLPAPERS[bg.wallpaperAssetId]
        if (pin == null) r += "unknown wallpaper ${bg.wallpaperAssetId}"
        else {
            if (pin.assetPath != bg.assetPath) r += "wallpaper path mismatch"
            if (pin.sha256.lowercase() != bg.sha256.lowercase()) r += "wallpaper SHA-256 pin mismatch"
        }
        if (bg.mode !in BACKDROP_MODES) r += "unknown backdrop mode"
        if (!isOpaque(bg.fallbackStartArgb) || !isOpaque(bg.fallbackEndArgb)) r += "backdrop not opaque"
        if (bg.inset !in 0f..0.35f) r += "inset out of range"
        val ts = t.textStyle
        if (ts.fontFamily !in FONT_FAMILIES) r += "unknown font"
        if (ts.titleAnimation !in ANIMATIONS || ts.subtitleAnimation !in ANIMATIONS) r += "unknown animation"
        if (ts.sampleTitle.isBlank() || ts.sampleSubtitle.isBlank()) r += "blank text"
        if (!isOpaque(ts.titleColorArgb) || !isOpaque(ts.subtitleColorArgb)) r += "text colour not opaque"
        if (ts.titleX !in 0f..1f || ts.titleY !in 0f..1f || ts.subtitleX !in 0f..1f || ts.subtitleY !in 0f..1f) {
            r += "text anchor out of frame"
        }
        t.clipSlots.forEachIndexed { index, s ->
            if (s.durationMs <= 0L || s.durationMs % t.beatMs != 0L) r += "slot $index not beat-aligned"
            if (s.transition !in ALLOWED_TRANSITIONS) r += "slot $index transition not allowed"
            if (!PackedTransitionGlEffect.supportsTransitionType(s.transition)) r += "slot $index transition unsupported"
            if (s.effect !in FX_IDS) r += "slot $index unknown FX"
            if (s.filter !in FILTER_IDS) r += "slot $index unknown LUT"
            if (SpeedCurveMath.sanitizeConstantSpeed(s.speed) != s.speed) r += "slot $index speed out of range"
            if (s.effectIntensity !in 0f..1f || s.filterIntensity !in 0f..1f) r += "slot $index intensity out of range"
            val next = t.clipSlots[(index + 1) % t.clipSlots.size]
            if (s.transitionDurationMs <= 0L ||
                s.transitionDurationMs > minOf(s.durationMs, next.durationMs) / 2L
            ) r += "slot $index transition longer than handles"
        }
        return r
    }

    fun isOpaque(argb: Long): Boolean = (argb ushr 24) and 0xFFL == 0xFFL

    fun byId(templates: List<ApexPremiumTemplate>, id: String): ApexPremiumTemplate? =
        templates.firstOrNull { it.id == id }
}
