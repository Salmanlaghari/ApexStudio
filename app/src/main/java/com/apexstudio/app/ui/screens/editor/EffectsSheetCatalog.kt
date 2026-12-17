package com.apexstudio.app.ui.screens.editor

import com.apexstudio.app.data.fx.FxPreset
import com.apexstudio.app.data.megapack.MegaCategory
import com.apexstudio.app.data.megapack.MegaPack
import com.apexstudio.app.data.megapack.MegaPreset
import com.apexstudio.app.data.photoedit.PhotoFxRenderer
import com.apexstudio.app.domain.model.BodyEffectMode

/**
 * Wiring model for the grouped Effects sheet: the four groups and
 * where every entry goes. Pure data (no Compose) so unit tests can
 * pin that every entry resolves to a real destination — a tile
 * that opens nothing cannot be added without a test failing.
 */
/**
 * Plain-language effect categories: what the effect does to the
 * picture, in words a first-time user understands. Every built-in
 * preset belongs to exactly one category (see
 * [EffectsSheetCatalog.plainCategoryFor]), so the counts shown in
 * the browser are honest and add up to the real catalog size.
 */
enum class EffectCategory(val label: String, val description: String) {
    COLOUR("Colour", "Change the colours and mood"),
    BLUR_MOVEMENT("Blur & movement", "Soft focus, shake and motion trails"),
    GLOW_LIGHT("Glow & light", "Shine, flares and dreamy light"),
    DISTORTION("Distortion", "Bend, ripple and mirror the picture"),
    STYLIZE_ART("Art & drawing", "Paint, sketch and poster looks"),
    GLITCH("Glitch", "Digital breaks and signal errors"),
    OLD_FILM("Old film", "Grain and old-camera looks"),
    ANIMATED("Animated colour", "Colours that move on their own"),
    PARTICLES("Particles & sparkle", "Dust, snow, embers and confetti"),
    NATURE_PORTRAIT("Nature & portrait", "Rain, petals and soft portraits")
}

enum class EffectsGroup(val label: String) {
    VIDEO("Video effects"),
    BODY("Body effects"),
    PHOTO("Photo effects"),
    SMART("Smart effects")
}

/** Real destinations a Smart-group entry can open. */
enum class SmartEffectDestination {
    BACKGROUND_REMOVAL,
    AUTO_CAPTIONS,
    HD_ENHANCE,
    BEAUTY
}

data class SmartEffectEntry(
    val id: String,
    val label: String,
    val description: String,
    val destination: SmartEffectDestination
)

/** A curated, original bundle of existing effects for one job. */
data class EffectCollection(
    val id: String,
    val name: String,
    val description: String,
    val fxIds: List<String>
) {
    /** Only ids that still resolve to a real preset are ever shown/applied. */
    val effects: List<FxPreset> get() = fxIds.mapNotNull { FxPreset.byId(it) }
}

data class BodyEffectEntry(
    val mode: BodyEffectMode,
    val label: String,
    val description: String
)

object EffectsSheetCatalog {

    val groups: List<EffectsGroup> = EffectsGroup.values().toList()

    /** Every video FX preset, in panel order (categories ride along). */
    val videoEffects: List<FxPreset> get() = FxPreset.values().toList()

    /** Mega Pack one-tap effect combos shown in the Video group. */
    val megaEffectCombos: List<MegaPreset>
        get() = MegaPack.presets.filter { it.category == MegaCategory.EFFECTS }

    val bodyEffects: List<BodyEffectEntry> = listOf(
        BodyEffectEntry(
            BodyEffectMode.OUTLINE_GLOW, "Outline Glow",
            "Coloured halo tracing your silhouette"
        ),
        BodyEffectEntry(
            BodyEffectMode.BG_BLUR, "Background Blur",
            "You stay sharp, the room goes soft"
        ),
        BodyEffectEntry(
            BodyEffectMode.BG_COLOUR, "Colour Background",
            "Replace the background with a solid colour"
        ),
        BodyEffectEntry(
            BodyEffectMode.BG_GRADIENT, "Gradient Background",
            "Replace the background with a colour gradient"
        ),
        BodyEffectEntry(
            BodyEffectMode.CLONE_ECHO, "Clone Echo",
            "Tinted echoes of you on both sides"
        )
    )

    /** Still-photo effects: the curated set with a real CPU renderer. */
    val photoEffects: List<FxPreset>
        get() = PhotoFxRenderer.SUPPORTED_IDS.mapNotNull { FxPreset.byId(it) }

    /**
     * Smart group: deterministic on-device tools only, honestly
     * named. Each entry opens its real existing flow; nothing here
     * is generative and nothing is a placeholder.
     */
    val smartEffects: List<SmartEffectEntry> = listOf(
        SmartEffectEntry(
            "smart_bg_removal", "Background Removal",
            "Cut yourself out with the person matte",
            SmartEffectDestination.BACKGROUND_REMOVAL
        ),
        SmartEffectEntry(
            "smart_auto_captions", "Auto Captions",
            "On-device speech-to-text captions",
            SmartEffectDestination.AUTO_CAPTIONS
        ),
        SmartEffectEntry(
            "smart_hd_enhance", "HD Enhance",
            "Clean HD look + ESPCN upscale on export",
            SmartEffectDestination.HD_ENHANCE
        ),
        SmartEffectEntry(
            "smart_beauty", "Beauty",
            "Skin smoothing, whitening, eye sharpening",
            SmartEffectDestination.BEAUTY
        )
    )

    /**
     * Curated collections: plain names for common jobs, built only
     * from existing presets. One tap on an effect applies it to the
     * clip with live preview; nothing here is a new render path.
     */
    val collections: List<EffectCollection> = listOf(
        EffectCollection(
            "sad_song_look", "Sad Song Look",
            "Soft, faded and emotional — for slow sad songs",
            listOf("vignette", "soft_blur", "sepia_grain", "halation", "film_grain", "double_exposure")
        ),
        EffectCollection(
            "interview_clean", "Interview Clean",
            "Clean and natural — faces stay clear and honest",
            listOf("vignette", "glow_diffuse", "soft_blur", "bloom", "tilt_shift")
        ),
        EffectCollection(
            "shorts_ready", "Shorts Ready",
            "Bold and punchy — made to stop the scroll",
            listOf("edge_glow", "zoom_punch", "crash_impact", "shimmer_star", "heart_beat", "chromatic")
        ),
        EffectCollection(
            "wedding_soft", "Wedding Soft",
            "Dreamy glow and petals for wedding clips",
            listOf("wedding_glow", "cherry_blossom", "bloom", "halation", "bokeh_overlay")
        ),
        EffectCollection(
            "old_film_night", "Old Film Night",
            "Grain, scratches and warm old-camera colours",
            listOf("film_grain", "vhs", "dust_scratches", "super_8_warm", "sepia_flicker", "scanlines")
        ),
        EffectCollection(
            "glitch_energy", "Glitch Energy",
            "Fast digital breaks for beats and gaming edits",
            listOf("glitch", "rgb_jitter", "datamosh", "pixel_sort", "glitch_block", "bad_tv")
        )
    )

    const val RECENT_LIMIT = 12

    /** Keep only known effect ids, de-duplicated, order preserved. */
    private val knownFxIds: Set<String> by lazy {
        FxPreset.values().mapTo(mutableSetOf()) { it.id }
    }

    fun sanitizeEffectIds(ids: Iterable<String>, limit: Int = RECENT_LIMIT): List<String> {
        val known = knownFxIds
        val seen = mutableSetOf<String>()
        return ids.asSequence()
            .map { it.trim() }
            .filter { it in known && seen.add(it) }
            .take(limit)
            .toList()
    }

    /** Most-recent first; re-using an effect moves it to the front. */
    fun pushRecent(current: List<String>, fxId: String): List<String> =
        sanitizeEffectIds(listOf(fxId) + current)

    /** Star on/off; favourites keep the order they were starred in. */
    fun toggleFavourite(current: List<String>, fxId: String): List<String> {
        val clean = sanitizeEffectIds(current, limit = Int.MAX_VALUE)
        return if (fxId in clean) clean - fxId else sanitizeEffectIds(clean + fxId, limit = Int.MAX_VALUE)
    }

    /**
     * The one plain category a preset lives in. Deterministic:
     * explicit look families first (so Creator Pack variants land
     * with their look, not in a pack silo), then the preset's own
     * catalog category as fallback.
     */
    fun plainCategoryFor(preset: FxPreset): EffectCategory {
        val id = preset.id
        return when {
            id in setOf("rain", "cherry_blossom", "wedding_glow") -> EffectCategory.NATURE_PORTRAIT
            preset.category == "Particles" -> EffectCategory.PARTICLES
            preset.category == "Animated" || id == "heart_beat" ->
                EffectCategory.ANIMATED
            id.contains("ripple") || id.contains("mirror") || id.contains("warp") ||
                id in setOf(
                    "chromatic", "prism", "kaleidoscope", "vertigo_dolly",
                    "crash_impact", "water_ripple"
                ) -> EffectCategory.DISTORTION
            id.contains("tone") || id in setOf(
                "vignette", "bleach_bypass", "technicolor_strip",
                "cross_process", "solarize", "color_isolation", "invert_fx"
            ) -> EffectCategory.COLOUR
            id.contains("halation") || id.contains("prism") || id.contains("glow") ||
                preset.category == "Light & Optics" || id in setOf(
                    "edge_glow", "shimmer_star"
                ) -> EffectCategory.GLOW_LIGHT
            id.contains("glitch") || id.contains("crt") ||
                preset.category == "Glitch & Digital" -> EffectCategory.GLITCH
            id.contains("mosaic") || id.contains("ink") ||
                preset.category == "Stylize & Art" -> EffectCategory.STYLIZE_ART
            id.contains("streak") || preset.category == "Blur & Motion" ->
                EffectCategory.BLUR_MOVEMENT
            preset.category == "Retro & Film" -> EffectCategory.OLD_FILM
            preset.category == "Weather" || preset.category == "Seasonal" ||
                preset.category == "Portrait" -> EffectCategory.NATURE_PORTRAIT
            else -> EffectCategory.STYLIZE_ART
        }
    }

    /** Every effect in [category], in catalog order. */
    fun effectsIn(category: EffectCategory): List<FxPreset> =
        videoEffects.filter { plainCategoryFor(it) == category }

    /**
     * Categories that actually have effects, with true counts
     * computed from the catalog — never hardcoded numbers.
     */
    fun categoriesWithCounts(): List<Pair<EffectCategory, Int>> =
        EffectCategory.values()
            .map { it to effectsIn(it).size }
            .filter { it.second > 0 }

    /**
     * Honest Effects-browser total: every built-in shader preset
     * plus the verified downloaded profiles actually installed.
     * Never a hardcoded marketing number.
     */
    fun browserTotal(downloadedCount: Int): Int =
        videoEffects.size + downloadedCount.coerceAtLeast(0)

    /** Honest live count for a top-level group chip. */
    fun groupCount(group: EffectsGroup): Int = when (group) {
        EffectsGroup.VIDEO -> videoEffects.size + megaEffectCombos.size
        EffectsGroup.BODY -> bodyEffects.size
        EffectsGroup.PHOTO -> photoEffects.size
        EffectsGroup.SMART -> smartEffects.size
    }

    /** Swatch colours offered for glow / backdrop / echo tint. */
    val bodyColours: List<Long> = listOf(
        0xFF00E5FFL, 0xFFFF4081L, 0xFFFFD740L, 0xFF69F0AEL,
        0xFFB388FFL, 0xFFFF6E40L, 0xFFFFFFFFL, 0xFF10131AL
    )
}
