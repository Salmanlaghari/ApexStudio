package com.apexstudio.app.data.template

import com.apexstudio.app.data.audio.FreeRoyaltyMusic
import com.apexstudio.app.data.premium.ApexPremiumAdapter
import com.apexstudio.app.data.fx.FxPreset
import com.apexstudio.app.data.gl.PackedTransitionGlEffect
import com.apexstudio.app.domain.model.SpeedCurveMath

/**
 * Loads and STRICTLY validates the 512-template catalog.
 *
 * Music and FX are validated against the LIVE repo catalogs
 * ([FreeRoyaltyMusic.CATALOG] exact id/title/bpm/duration, [FxPreset] ids),
 * transitions against [PackedTransitionGlEffect.supportsTransitionType]
 * minus the solid-midpoint ids, LUTs against the pinned bundled filter ids,
 * and wallpapers against their SHA-256 pins from
 * backgrounds/wallpapers.json. A template with any unresolved id, unsafe
 * transition duration, non-opaque colour or overlong music window is
 * rejected at load time and reported in [ApexTemplateLoadResult] — the
 * editor never receives a recipe that could produce a black preview.
 *
 * The typed Kotlin catalog ([ApexTemplates512]) is the only authority; no
 * JSON mirror asset is shipped.
 */
object ApexTemplateCatalog {

    /** Bundled LUT ids (filter manifest) used by the 512 templates. */
    val FILTER_IDS: Set<String> = setOf(
        "blockbuster_warm", "cinema_teal", "desert_sand", "eighties_grain", "epic_dawn",
        "forest_green", "fresh_face", "fuji_chrome", "golden_hour", "high_contrast_charcoal",
        "hollywood", "kodak_35mm", "laser_grid", "matrix_green", "midnight_dark", "mountain_air",
        "neon_contrast", "neon_green", "neon_purple", "noir_classic", "ocean_blue", "pastel_tone",
        "polaroid_fade", "rainy_window", "rose_gold", "street_blue", "studio_glow", "subway_light",
        "sunset_gold", "synthwave_pink", "teal_orange", "vhs_warm"
    )

    /**
     * PackedTransitionGlEffect builtin ids MINUS the intentional
     * solid-midpoint ids (fade_black / dip_black / fade_white / flash /
     * dip_white): "black preview bilkul nahi" is a hard requirement here.
     */
    val ALLOWED_TRANSITIONS: Set<String> = setOf(
        "cross_dissolve", "cross", "dissolve", "wipe_left", "wipe", "zoom_blur", "zoom",
        "zoom_push", "slide_left", "slide", "glitch", "wipe_right", "wipe_up", "wipe_down",
        "clock_wipe", "radial_wipe", "circle", "slide_right", "slide_up", "light_leak",
        "cross_blur", "blur", "doorway", "pixelize", "crosswarp"
    )

    val FONT_FAMILIES: Set<String> =
        setOf("bebas", "poppins", "serif", "anton", "montserrat", "monospace", "sans", "cursive")

    /** ShortsTemplateCatalog.VALID_ANIMATIONS. */
    val ANIMATIONS: Set<String> = setOf("FADE_IN", "SLIDE_UP", "SLIDE_BOUNCE", "BOUNCE")

    /** Premium 512 categories (16 platform styles x 32). */
    val CATEGORIES: Set<String> = setOf(
        "TikTok Photo Dump", "CapCut Velocity", "Snapchat Spotlight", "Instagram Reels Carousel",
        "Beat Drop Sync", "Text Hook / Story", "Y2K Chrome", "Retro VHS 80s",
        "Minimal Editorial", "Neon Cyber", "Boho Warm", "Cinematic Letterbox",
        "2026 Year Recap", "Sakura / Cherry Blossom", "Sports Hype", "Luxury Eid / Gold"
    )

    /** Pre-premium catalog categories; still accepted by reasonsFor. */
    val LEGACY_CATEGORIES: Set<String> = setOf(
        "Cinematic", "Travel", "Vlog", "Wedding", "Birthday", "Eid & Ramadan", "Sports",
        "Gaming", "Fashion", "Food", "Nature", "Business", "Emotional", "TikTok Trends",
        "New Year 2026", "Cherry Blossom"
    )

    /** SHA-256 pins from app/src/main/assets/backgrounds/wallpapers.json. */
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

    private val fxIds: Set<String> by lazy { FxPreset.values().map { it.id }.toSet() }
    private val royaltyById by lazy { FreeRoyaltyMusic.CATALOG.associateBy { it.id } }

    /** Validated once per process: gallery + Apply both read this. */
    private val cachedLoad: ApexTemplateLoadResult by lazy { ApexPremiumAdapter.loadAsApexTemplates() }

    /** The typed Kotlin catalog is the authority — no JSON asset needed. */
    fun loadFromCode(): ApexTemplateLoadResult = cachedLoad

    /** Pure, JVM-testable strict validation of a template list. */
    fun validate(templates: List<ApexTemplate>): ApexTemplateLoadResult {
        val errors = mutableListOf<String>()
        if (templates.size < 500) errors += "Catalog has fewer than 500 templates"
        val seen = HashSet<String>()
        val good = ArrayList<ApexTemplate>(templates.size)
        val skipped = mutableListOf<String>()
        templates.forEach { t ->
            val reasons = reasonsFor(t)
            if (t.id in seen) reasons += "duplicate id"
            if (reasons.isEmpty()) {
                seen += t.id
                good += t
            } else {
                skipped += t.id
                errors += "template ${t.id}: ${reasons.joinToString("; ")}"
            }
        }
        val byCategory = good.groupBy { it.category }
        if (byCategory.size != 16) errors += "expected 16 categories, got ${byCategory.size}"
        byCategory.forEach { (c, list) ->
            if (list.size != 32) errors += "category $c has ${list.size} templates, expected 32"
        }
        return ApexTemplateLoadResult(good, skipped, errors)
    }

    /** Header-checked validation for a catalog file shape. */
    fun validate(file: ApexTemplateCatalogFile): ApexTemplateLoadResult {
        val base = validate(file.templates)
        val headerErrors = mutableListOf<String>()
        if (file.version != 3) headerErrors += "Unsupported catalog version ${file.version}"
        if (file.count != file.templates.size) {
            headerErrors += "Header count ${file.count} != ${file.templates.size}"
        }
        return if (headerErrors.isEmpty()) base
        else base.copy(errors = headerErrors + base.errors)
    }

    /** All invariants for ONE template; empty list = safe to preview/export. */
    fun reasonsFor(t: ApexTemplate): MutableList<String> {
        val r = mutableListOf<String>()
        if (t.id.isBlank()) r += "blank id"
        if (t.name.isBlank()) r += "blank name"
        if (t.category !in CATEGORIES && t.category !in LEGACY_CATEGORIES) r += "unknown category ${t.category}"
        if (t.aspectRatio != "16:9" && t.aspectRatio != "9:16") r += "unsupported aspect ${t.aspectRatio}"
        if (t.beatMs <= 0L) r += "beat must be positive"
        if (t.slotCount !in 4..6) r += "clipSlots must be 4..6"
        if (t.totalDurationMs <= 0L) r += "empty total duration"
        val m = t.musicTrack
        val royalty = royaltyById[m.id]
        if ((m.source != "royalty" && m.source != "premium-royalty") || royalty == null) {
            r += "music ${m.id} is not an offline royalty track"
        } else {
            if (royalty.title != m.title) r += "music title mismatch for ${m.id}"
            if (royalty.bpm != m.bpm) r += "music bpm mismatch for ${m.id}"
            // Premium: exact PCM loop to the template duration is the
            // shipped file length; legacy: base track length.
            val loopedExact = m.source == "premium-royalty" &&
                m.durationMs == t.totalDurationMs &&
                t.totalDurationMs in setOf(10_000L, 15_000L, 30_000L)
            if (!loopedExact && royalty.durationMs != m.durationMs) {
                r += "music duration mismatch for ${m.id}"
            }
        }
        if (m.bpm <= 0 || m.durationMs <= 0L) r += "invalid music bpm/duration"
        if (t.totalDurationMs > m.durationMs) r += "slots ${t.totalDurationMs}ms exceed music ${m.durationMs}ms"
        val bg = t.themeBackground
        val pin = WALLPAPERS[bg.wallpaperAssetId]
        if (pin == null) r += "unknown wallpaper ${bg.wallpaperAssetId}"
        else {
            if (pin.assetPath != bg.assetPath) r += "wallpaper path mismatch"
            if (pin.sha256.lowercase() != bg.sha256.lowercase()) r += "wallpaper SHA-256 pin mismatch"
        }
        if (!isOpaque(bg.fallbackStartArgb) || !isOpaque(bg.fallbackEndArgb)) {
            r += "backdrop gradient is not opaque"
        }
        if (bg.inset < 0f || bg.inset >= 0.4f) r += "backdrop inset out of range"
        val style = t.textStyle
        if (style.fontFamily !in FONT_FAMILIES) r += "unknown font ${style.fontFamily}"
        if (style.titleAnimation !in ANIMATIONS || style.subtitleAnimation !in ANIMATIONS) {
            r += "unknown animation"
        }
        if (style.sampleTitle.isBlank()) r += "blank sample title"
        if (!isOpaque(style.titleColorArgb) || !isOpaque(style.subtitleColorArgb)) {
            r += "text colour not opaque"
        }
        t.clipSlots.forEachIndexed { index, s ->
            if (s.durationMs <= 0L || (t.beatMs > 0L && s.durationMs % t.beatMs != 0L)) {
                r += "slot $index duration not beat-aligned"
            }
            if (s.transition !in ALLOWED_TRANSITIONS) r += "slot $index transition ${s.transition} not allowed"
            if (!PackedTransitionGlEffect.supportsTransitionType(s.transition)) {
                r += "slot $index transition unsupported by compositor"
            }
            if (s.effect !in fxIds) r += "slot $index unknown FX ${s.effect}"
            if (s.filter !in FILTER_IDS) r += "slot $index unknown LUT ${s.filter}"
            if (SpeedCurveMath.sanitizeConstantSpeed(s.speed) != s.speed) {
                r += "slot $index speed outside 0.1..10"
            }
            if (s.effectIntensity !in 0f..1f || s.filterIntensity !in 0f..1f) {
                r += "slot $index intensity out of range"
            }
            val next = t.clipSlots[(index + 1) % t.clipSlots.size]
            val handleLimit = minOf(s.durationMs, next.durationMs) / 2L
            if (s.transitionDurationMs <= 0L || s.transitionDurationMs > handleLimit) {
                r += "slot $index transition longer than available handles"
            }
        }
        return r
    }

    /** Opaque alpha keeps the backdrop from ever compositing to black. */
    fun isOpaque(argb: Long): Boolean = (argb ushr 24) and 0xFFL == 0xFFL

    fun byId(templates: List<ApexTemplate>, id: String): ApexTemplate? =
        templates.firstOrNull { it.id == id }
}
