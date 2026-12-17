package com.apexstudio.app.data.filter

import android.util.Log
import kotlinx.serialization.Serializable
import com.apexstudio.app.domain.model.VideoAdjustments

/**
 * Pre-configured GPUImage Color Profile definition.
 * Bundles curated color grading adjustments, tone curves, and stylistic shaders.
 */
@Serializable
data class GpuColorProfile(
    val id: String,
    val name: String,
    val category: String, // "Cinematic", "Vintage", "B&W", "Mood", "Artistic", "Vibrant"
    val description: String,
    val iconEmoji: String,
    val gradientColors: List<Long>,
    val config: GpuFilterConfig
) {
    /**
     * Blends this profile's settings against the default baseline according to [intensity] (0.0 .. 1.0).
     * Beauty settings (skin, glow, portraitBlur, ...) scale with the same
     * intensity for EVERY profile that carries them, not only Prince
     * Portrait — profile authors should set beauty at full-strength values.
     */
    fun applyWithIntensity(intensity: Float): GpuFilterConfig {
        val clamped = intensity.coerceIn(0f, 1f)
        return GpuFilterConfig(
            filterPresetId = config.filterPresetId,
            filterIntensity = config.filterIntensity * clamped,
            stylisticEffect = config.stylisticEffect,
            stylisticIntensity = config.stylisticIntensity * clamped,
            effectParam = config.effectParam,
            brightness = config.brightness * clamped,
            contrast = 1.0f + (config.contrast - 1.0f) * clamped,
            saturation = 1.0f + (config.saturation - 1.0f) * clamped,
            temperature = 5000f + (config.temperature - 5000f) * clamped,
            tint = config.tint * clamped,
            exposure = config.exposure * clamped,
            gamma = 1.0f + (config.gamma - 1.0f) * clamped,
            highlights = 1.0f + (config.highlights - 1.0f) * clamped,
            shadows = config.shadows * clamped,
            vibrance = config.vibrance * clamped,
            lightness = config.lightness * clamped,
            whites = config.whites * clamped,
            blacks = config.blacks * clamped,
            hue = config.hue * clamped,
            vignette = config.vignette * clamped,
            grain = config.grain * clamped,
            clarity = config.clarity * clamped,
            denoise = config.denoise * clamped,
            sharpness = config.sharpness * clamped,
            activeProfileId = id,
            profileIntensity = clamped,
            // Beauty (incl. Prince Portrait background blur) scales with
            // the same manual strength slider as the grade; previously
            // applyWithIntensity silently dropped it, so a profile could
            // never carry skin/background work.
            beauty = config.beauty.copy(
                skinSmooth = config.beauty.skinSmooth * clamped,
                whiten = config.beauty.whiten * clamped,
                eyeSharpen = config.beauty.eyeSharpen * clamped,
                glow = config.beauty.glow * clamped,
                lips = config.beauty.lips * clamped,
                teeth = config.beauty.teeth * clamped,
                warmth = config.beauty.warmth * clamped,
                portraitBlur = config.beauty.portraitBlur * clamped
            )
        )
    }
}

/** Featured one-tap recipe, stored independently from the existing profile grid. */
object OneTapLooks {
    const val VIRAL_HDR_ID = "viral_hdr"
    const val VIVID_HDR_POP_ID = "vivid_hdr_pop"

    val VIRAL_HDR = GpuColorProfile(
        id = VIRAL_HDR_ID,
        name = "Viral Punch (SDR Look)",
        category = "One-Tap Looks",
        description = "Punchy SDR-style color grade with deep saturation, clarity, and mild sharpening; it does not create HDR video.",
        iconEmoji = "V",
        gradientColors = listOf(0xFF212121, 0xFFFF3D00),
        config = GpuFilterConfig(
            filterPresetId = "hdr_punch",
            filterIntensity = 0.85f,
            saturation = 1.35f,
            vibrance = 0.35f,
            contrast = 1.12f,
            clarity = 0.45f,
            sharpness = 0.35f,
            highlights = 0.85f,
            shadows = 0.05f,
            activeProfileId = VIRAL_HDR_ID
        )
    )

    // Vivid HDR Pop — original daylight-pop look (Prince reference, 13 Dec 2026):
    // saturated cyan sky/shirt, warm orange-red lips/skin, high contrast,
    // crisp detail. SDR look, not true HDR video.
    val VIVID_HDR_POP = GpuColorProfile(
        id = VIVID_HDR_POP_ID,
        name = "Vivid HDR Pop",
        category = "Face & Fun",
        description = "Vivid daylight pop: saturated cyan sky, warm skin and lips, high contrast, crisp detail. SDR look — does not create HDR video.",
        iconEmoji = "V",
        gradientColors = listOf(0xFF00C2FF, 0xFFFF6A00),
        config = GpuFilterConfig(
            filterPresetId = "ff_vivid_hdr_pop",
            // Full-strength default matches the reference-video look
            // (glowing cyan, orange-red lips, warm skin, hard sharpness);
            // Halka/Darmiyana scale this down via applyWithIntensity.
            filterIntensity = 1.0f,
            saturation = 1.55f,
            vibrance = 0.55f,
            contrast = 1.32f,
            clarity = 0.75f,
            sharpness = 0.8f,
            highlights = 0.8f,
            shadows = 0.04f,
            temperature = 5400f,
            tint = 8f,
            exposure = 0.06f,
            activeProfileId = VIVID_HDR_POP_ID
        )
    )

    val LAKHA_CREAMY_HD: GpuColorProfile = LakhaCreamyHd.PROFILE
    val LAKHA_SUNLIT: GpuColorProfile = LakhaSunlit.PROFILE
    val LAKHA_FIELDS_HDR: GpuColorProfile = LakhaFieldsHdr.PROFILE
    val LAKHA_VIVID_HDR: GpuColorProfile = LakhaVividHdr.PROFILE
    val SOFT_GEL_PINK_HD: GpuColorProfile = SoftGelPinkHd.PROFILE
    val PRINCE_PORTRAIT: GpuColorProfile = PrincePortrait.PROFILE
    val HDR_SMOOTH_SCAN: GpuColorProfile = HdrSmoothScan.PROFILE
    val ALL: List<GpuColorProfile> = listOf(PRINCE_PORTRAIT) + Laghari078.ALL + listOf(LAKHA_CREAMY_HD, LAKHA_SUNLIT, LAKHA_FIELDS_HDR, LAKHA_VIVID_HDR, HDR_SMOOTH_SCAN, SOFT_GEL_PINK_HD, VIVID_HDR_POP, VIRAL_HDR)

    fun isOneTapId(id: String?): Boolean = Laghari078.isId(id) || id == VIRAL_HDR_ID || id == VIVID_HDR_POP_ID || id == LakhaCreamyHd.ID || id == LakhaSunlit.ID || id == LakhaFieldsHdr.ID || id == LakhaVividHdr.ID || id == SoftGelPinkHd.ID || id == HdrSmoothScan.ID || id == PrincePortrait.ID

    fun isValidRenderConfig(config: GpuFilterConfig): Boolean =
        if (Laghari078.isId(config.activeProfileId)) Laghari078.isValidRenderConfig(config) &&
            config.profileIntensity.isFinite() && config.profileIntensity in 0f..1f
        else if (config.activeProfileId == HdrSmoothScan.ID) HdrSmoothScan.isValidConfig(config) &&
            config.profileIntensity.isFinite() && config.profileIntensity in 0f..1f
        // profileIntensity re-checked here for parity with every other branch below.
        else if (config.activeProfileId == PrincePortrait.ID) PrincePortrait.isValidConfig(config) &&
            config.profileIntensity.isFinite() && config.profileIntensity in 0f..1f
        else if (config.activeProfileId == SoftGelPinkHd.ID) SoftGelPinkHd.isValidConfig(config) &&
            config.profileIntensity.isFinite() && config.profileIntensity in 0f..1f
        else if (config.activeProfileId == LakhaCreamyHd.ID) LakhaCreamyHd.isValidConfig(config) &&
            config.profileIntensity.isFinite() && config.profileIntensity in 0f..1f
        else if (config.activeProfileId == LakhaSunlit.ID) LakhaSunlit.isValidConfig(config) &&
            config.profileIntensity.isFinite() && config.profileIntensity in 0f..1f
        else if (config.activeProfileId == LakhaFieldsHdr.ID) LakhaFieldsHdr.isValidConfig(config) &&
            config.profileIntensity.isFinite() && config.profileIntensity in 0f..1f
        else if (config.activeProfileId == LakhaVividHdr.ID) LakhaVividHdr.isValidConfig(config) &&
            config.profileIntensity.isFinite() && config.profileIntensity in 0f..1f
        else isOneTapId(config.activeProfileId) &&
            config.filterPresetId == (if (config.activeProfileId == VIVID_HDR_POP_ID) "ff_vivid_hdr_pop" else "hdr_punch") &&
            config.profileIntensity.isFinite() && config.profileIntensity in 0f..1f &&
            config.filterIntensity.isFinite() && config.filterIntensity in 0f..1f &&
            config.contrast.isFinite() && config.contrast in 0.1f..2.5f &&
            config.saturation.isFinite() && config.saturation in 0f..2.5f &&
            config.vibrance.isFinite() && config.vibrance in -1f..1f &&
            config.clarity.isFinite() && config.clarity in -1f..1f &&
            config.sharpness.isFinite() && config.sharpness in 0f..1f &&
            config.highlights.isFinite() && config.highlights in 0f..1f &&
            config.shadows.isFinite() && config.shadows in 0f..1f &&
            config.stylisticEffect == StylisticEffectType.NONE &&
            config.brightness == 0f &&
            config.temperature.isFinite() && config.temperature in 5000f..5400f &&
            config.tint.isFinite() && config.tint in 0f..8f &&
            config.exposure.isFinite() && config.exposure in 0f..0.06f &&
            config.gamma == 1f && config.lightness == 0f &&
            config.whites == 0f && config.blacks == 0f && config.hue == 0f &&
            config.vignette == 0f && config.grain == 0f && config.denoise == 0f
}

/** Convert GPU-filter baselines to the shared Media3/export adjustment baselines. */
fun GpuFilterConfig.toVideoAdjustments(): VideoAdjustments = VideoAdjustments(
    brightness = brightness,
    contrast = contrast,
    saturation = saturation,
    exposure = exposure,
    highlights = highlights - 1f,
    shadows = shadows,
    temperature = (temperature - 5000f) / 3000f,
    tint = tint / 100f,
    lightness = lightness,
    whites = whites,
    blacks = blacks,
    hue = hue,
    vignette = vignette,
    grain = grain,
    clarity = clarity,
    denoise = denoise,
    sharpness = sharpness,
    vibrance = vibrance
)

/**
 * Curated collection of pre-configured GPUImage Color Profiles,
 * featuring 'Vintage', 'B&W', 'Cinematic', and other aesthetic looks.
 */
object GpuColorProfiles {
    private const val TAG = "GpuColorProfiles"

    // 1. Cinematic (Teal & Orange)
    val CINEMATIC = GpuColorProfile(
        id = "profile_cinematic",
        name = "Cinematic",
        category = "Cinematic",
        description = "Blockbuster Hollywood teal & orange grade with deep cinema blacks and vignette",
        iconEmoji = "🎬",
        gradientColors = listOf(0xFF00E5FF, 0xFFFF6D00),
        config = GpuFilterConfig(
            contrast = 1.35f,
            saturation = 1.25f,
            temperature = 4600f,
            tint = 12f,
            exposure = 0.1f,
            highlights = 0.85f,
            shadows = 0.15f,
            vibrance = 0.25f,
            stylisticEffect = StylisticEffectType.VIGNETTE,
            stylisticIntensity = 0.65f,
            effectParam = 0.65f,
            activeProfileId = "profile_cinematic"
        )
    )

    // 2. Vintage (1970s Analog Film)
    val VINTAGE = GpuColorProfile(
        id = "profile_vintage",
        name = "Vintage",
        category = "Vintage",
        description = "1970s Kodachrome analog film warmth with softened contrast, amber tint & golden hues",
        iconEmoji = "🎞️",
        gradientColors = listOf(0xFFFFB300, 0xFF8D6E63),
        config = GpuFilterConfig(
            contrast = 0.95f,
            saturation = 0.90f,
            temperature = 6400f,
            tint = 16f,
            exposure = 0.15f,
            gamma = 1.15f,
            highlights = 0.9f,
            shadows = 0.2f,
            stylisticEffect = StylisticEffectType.SEPIA,
            stylisticIntensity = 0.35f,
            effectParam = 0.5f,
            activeProfileId = "profile_vintage"
        )
    )

    // 3. B&W (Classic Silver Gelatin)
    val BLACK_AND_WHITE = GpuColorProfile(
        id = "profile_bw",
        name = "B&W",
        category = "B&W",
        description = "Timeless Hollywood silver gelatin black & white with punchy dynamic contrast",
        iconEmoji = "⚫",
        gradientColors = listOf(0xFFEEEEEE, 0xFF212121),
        config = GpuFilterConfig(
            contrast = 1.45f,
            saturation = 0.0f,
            brightness = 0.02f,
            exposure = 0.05f,
            gamma = 1.05f,
            highlights = 0.95f,
            shadows = 0.08f,
            stylisticEffect = StylisticEffectType.NONE,
            stylisticIntensity = 0f,
            activeProfileId = "profile_bw"
        )
    )

    // 4. B&W Noir (Dramatic Deep Shadows)
    val BW_NOIR = GpuColorProfile(
        id = "profile_bw_noir",
        name = "B&W Noir",
        category = "B&W",
        description = "High-contrast film noir with crushed shadows and atmospheric perimeter vignette",
        iconEmoji = "🕵️",
        gradientColors = listOf(0xFFB0BEC5, 0xFF000000),
        config = GpuFilterConfig(
            contrast = 1.65f,
            saturation = 0.0f,
            brightness = -0.05f,
            highlights = 0.9f,
            shadows = 0.04f,
            stylisticEffect = StylisticEffectType.VIGNETTE,
            stylisticIntensity = 0.8f,
            effectParam = 0.5f,
            activeProfileId = "profile_bw_noir"
        )
    )

    // 5. Cyberpunk (Neon Tokyo Nights)
    val CYBERPUNK = GpuColorProfile(
        id = "profile_cyberpunk",
        name = "Cyberpunk",
        category = "Artistic",
        description = "Electric futuristic neon magenta and cobalt cyan night atmosphere",
        iconEmoji = "⚡",
        gradientColors = listOf(0xFFFF007F, 0xFF00F0FF),
        config = GpuFilterConfig(
            contrast = 1.35f,
            saturation = 1.45f,
            temperature = 3600f,
            tint = 45f,
            vibrance = 0.5f,
            stylisticEffect = StylisticEffectType.SHARPEN,
            stylisticIntensity = 0.4f,
            effectParam = 0.5f,
            activeProfileId = "profile_cyberpunk"
        )
    )

    // 6. Golden Hour (Sunset Glow)
    val GOLDEN_HOUR = GpuColorProfile(
        id = "profile_golden_hour",
        name = "Golden Hour",
        category = "Mood",
        description = "Warm golden dusk ambiance with saturated sunset rays and soft highlights",
        iconEmoji = "🌅",
        gradientColors = listOf(0xFFFF9100, 0xFFFF1744),
        config = GpuFilterConfig(
            contrast = 1.15f,
            saturation = 1.35f,
            temperature = 6800f,
            tint = 18f,
            exposure = 0.2f,
            gamma = 1.08f,
            highlights = 0.9f,
            shadows = 0.15f,
            activeProfileId = "profile_golden_hour"
        )
    )

    // 7. Moody Nordic (Cold Thriller)
    val MOODY_NORDIC = GpuColorProfile(
        id = "profile_moody_nordic",
        name = "Moody Nordic",
        category = "Cinematic",
        description = "Atmospheric cold cinematic thriller tone with muted saturation and deep shadows",
        iconEmoji = "❄️",
        gradientColors = listOf(0xFF78909C, 0xFF263238),
        config = GpuFilterConfig(
            contrast = 1.35f,
            saturation = 0.72f,
            temperature = 4100f,
            tint = -10f,
            shadows = 0.05f,
            stylisticEffect = StylisticEffectType.VIGNETTE,
            stylisticIntensity = 0.6f,
            effectParam = 0.6f,
            activeProfileId = "profile_moody_nordic"
        )
    )

    // 8. Retro VHS (80s Analog Tape)
    val RETRO_VHS = GpuColorProfile(
        id = "profile_retro_vhs",
        name = "Retro VHS",
        category = "Vintage",
        description = "Retro VHS analog tape with saturated hues and subtle crosshatch texture",
        iconEmoji = "📼",
        gradientColors = listOf(0xFFAB47BC, 0xFFFF7043),
        config = GpuFilterConfig(
            contrast = 1.15f,
            saturation = 1.35f,
            temperature = 5700f,
            tint = 16f,
            exposure = 0.1f,
            vibrance = 0.3f,
            stylisticEffect = StylisticEffectType.CROSSHATCH,
            stylisticIntensity = 0.18f,
            effectParam = 0.4f,
            activeProfileId = "profile_retro_vhs"
        )
    )

    // 9. Vivid HDR (Punchy Dynamic Range)
    val VIVID_HDR = GpuColorProfile(
        id = "profile_vivid_hdr",
        name = "Vivid HDR",
        category = "Vibrant",
        description = "High dynamic range punch with amplified clarity, vibrance, and rich color pop",
        iconEmoji = "🌈",
        gradientColors = listOf(0xFF00E676, 0xFF2979FF),
        config = GpuFilterConfig(
            contrast = 1.25f,
            saturation = 1.45f,
            vibrance = 0.6f,
            exposure = 0.15f,
            highlights = 0.9f,
            shadows = 0.2f,
            stylisticEffect = StylisticEffectType.SHARPEN,
            stylisticIntensity = 0.55f,
            effectParam = 0.6f,
            activeProfileId = "profile_vivid_hdr"
        )
    )

    // 10. Pastel Dream (Airy Softness)
    val PASTEL_DREAM = GpuColorProfile(
        id = "profile_pastel_dream",
        name = "Pastel Dream",
        category = "Mood",
        description = "Ethereal luminous pastel look with lifted matte shadows and soft dreamy bloom",
        iconEmoji = "🌸",
        gradientColors = listOf(0xFFF8BBD0, 0xFFE1BEE7),
        config = GpuFilterConfig(
            contrast = 0.85f,
            saturation = 1.15f,
            exposure = 0.35f,
            temperature = 5300f,
            gamma = 1.25f,
            shadows = 0.25f,
            stylisticEffect = StylisticEffectType.GAUSSIAN_BLUR,
            stylisticIntensity = 0.22f,
            effectParam = 0.5f,
            activeProfileId = "profile_pastel_dream"
        )
    )

    // 11. Emerald Matrix (Sci-Fi Cyber)
    val EMERALD_MATRIX = GpuColorProfile(
        id = "profile_emerald_matrix",
        name = "Emerald Matrix",
        category = "Artistic",
        description = "Cybernetic terminal phosphor green wash with sharp high-contrast contours",
        iconEmoji = "🟢",
        gradientColors = listOf(0xFF00FF66, 0xFF003311),
        config = GpuFilterConfig(
            contrast = 1.28f,
            saturation = 1.15f,
            temperature = 4800f,
            tint = -58f,
            stylisticEffect = StylisticEffectType.SHARPEN,
            stylisticIntensity = 0.5f,
            effectParam = 0.5f,
            activeProfileId = "profile_emerald_matrix"
        )
    )

    // 12. Warm Coffee (Cozy Mocha Matte)
    val WARM_COFFEE = GpuColorProfile(
        id = "profile_warm_coffee",
        name = "Warm Coffee",
        category = "Mood",
        description = "Rich roasted espresso tones with cozy matte shadows and comforting warmth",
        iconEmoji = "☕",
        gradientColors = listOf(0xFF6D4C41, 0xFFD7CCC8),
        config = GpuFilterConfig(
            contrast = 1.05f,
            saturation = 0.85f,
            temperature = 6500f,
            tint = 12f,
            brightness = -0.04f,
            stylisticEffect = StylisticEffectType.SEPIA,
            stylisticIntensity = 0.45f,
            effectParam = 0.6f,
            activeProfileId = "profile_warm_coffee"
        )
    )

    // 13. Bleach Bypass (Silver Cinema)
    val BLEACH_BYPASS = GpuColorProfile(
        id = "profile_bleach_bypass",
        name = "Bleach Bypass",
        category = "Cinematic",
        description = "Classic silver retention film process with harsh contrast and desaturated skin tones",
        iconEmoji = "⚔️",
        gradientColors = listOf(0xFFECEFF1, 0xFF37474F),
        config = GpuFilterConfig(
            contrast = 1.55f,
            saturation = 0.58f,
            temperature = 4700f,
            exposure = 0.08f,
            highlights = 0.8f,
            stylisticEffect = StylisticEffectType.EMBOSS,
            stylisticIntensity = 0.12f,
            effectParam = 0.5f,
            activeProfileId = "profile_bleach_bypass"
        )
    )

    // 14. Comic Book Pop (Halftone Graphic)
    val COMIC_POP = GpuColorProfile(
        id = "profile_comic_pop",
        name = "Comic Pop",
        category = "Artistic",
        description = "Bold graphic novel look with high contrast and classic halftone dot matrix printing",
        iconEmoji = "💥",
        gradientColors = listOf(0xFFFFEB3B, 0xFFE91E63),
        config = GpuFilterConfig(
            contrast = 1.4f,
            saturation = 1.35f,
            stylisticEffect = StylisticEffectType.HALFTONE,
            stylisticIntensity = 0.65f,
            effectParam = 0.45f,
            activeProfileId = "profile_comic_pop"
        )
    )

    // 15. Anime Cel (Smooth Contours)
    val ANIME_CEL = GpuColorProfile(
        id = "profile_anime_cel",
        name = "Anime Cel",
        category = "Artistic",
        description = "Vibrant Japanese anime style with smoothed cel contours and bright exposure",
        iconEmoji = "🎨",
        gradientColors = listOf(0xFFFF4081, 0xFF448AFF),
        config = GpuFilterConfig(
            contrast = 1.2f,
            saturation = 1.3f,
            exposure = 0.18f,
            stylisticEffect = StylisticEffectType.SMOOTH_TOON,
            stylisticIntensity = 0.6f,
            effectParam = 0.5f,
            activeProfileId = "profile_anime_cel"
        )
    )

    // 16. Cool Slate (Architectural B&W)
    val COOL_SLATE = GpuColorProfile(
        id = "profile_cool_slate",
        name = "Cool Slate",
        category = "B&W",
        description = "Architectural monochrome infused with an icy cyan-blue shadow undertone",
        iconEmoji = "🏙️",
        gradientColors = listOf(0xFF80DEEA, 0xFF263238),
        config = GpuFilterConfig(
            contrast = 1.32f,
            saturation = 0.12f,
            temperature = 3900f,
            highlights = 0.95f,
            activeProfileId = "profile_cool_slate"
        )
    )

    /**
     * All curated pre-configured GPUImage Color Profiles.
     */
    val ALL: List<GpuColorProfile> = listOf(
        CINEMATIC,
        VINTAGE,
        BLACK_AND_WHITE,
        BW_NOIR,
        CYBERPUNK,
        GOLDEN_HOUR,
        MOODY_NORDIC,
        RETRO_VHS,
        VIVID_HDR,
        PASTEL_DREAM,
        EMERALD_MATRIX,
        WARM_COFFEE,
        BLEACH_BYPASS,
        COMIC_POP,
        ANIME_CEL,
        COOL_SLATE
    )

    val CATEGORIES: List<String> = listOf("All", "Cinematic", "Vintage", "B&W", "Mood", "Artistic", "Vibrant")

    // Phase 2: runtime-registered pack profiles (from assets/packs/filters/).
    // Registered once via PackLoader; merged into ALL so the filter studio
    // renders them with zero UI changes.
    @Volatile
    private var packProfiles: List<GpuColorProfile> = emptyList()

    /** All curated + pack profiles. */
    val ALL_WITH_PACKS: List<GpuColorProfile> get() = ALL + packProfiles

    fun hasPackProfiles(): Boolean = packProfiles.isNotEmpty()

    @Synchronized
    fun registerPackProfiles(profiles: List<GpuColorProfile>) {
        if (packProfiles.isNotEmpty()) return
        // Dedupe against built-ins by id.
        val builtinIds = ALL.map { it.id }.toSet()
        packProfiles = profiles.filter { it.id !in builtinIds }
    }

    // PR-C: runtime-registered profiles from DOWNLOADED packs (on-demand pack
    // manager). Unlike the bundled pack profiles above, this list grows over
    // time — one entry per downloaded filter pack, deduped by id.
    @Volatile
    private var downloadedPackProfiles: List<GpuColorProfile> = emptyList()

    /** All curated + bundled-pack + downloaded-pack profiles. */
    val ALL_WITH_DOWNLOADED: List<GpuColorProfile>
        get() = ALL_WITH_PACKS + downloadedPackProfiles

    @Synchronized
    fun registerDownloadedPackProfiles(profiles: List<GpuColorProfile>) {
        val builtinIds = ALL_WITH_PACKS.map { it.id }.toSet()
        val current = downloadedPackProfiles.toMutableList()
        var replaced = 0
        for (p in profiles) {
            if (p.id in builtinIds) continue // never shadow a built-in profile
            if (current.removeAll { it.id == p.id }) replaced++
            current.add(p)
        }
        downloadedPackProfiles = current
        Log.i(TAG, "Registered ${profiles.size} downloaded pack profiles " +
            "($replaced replaced from pack updates, total downloaded: ${current.size})")
    }

    /** Replace the complete set discovered from installed packs, removing profiles from deleted packs. */
    @Synchronized
    fun replaceDownloadedPackProfiles(profiles: List<GpuColorProfile>) {
        val builtinIds = ALL_WITH_PACKS.map { it.id }.toSet()
        val seen = mutableSetOf<String>()
        downloadedPackProfiles = profiles.filter { it.id !in builtinIds && seen.add(it.id) }
        Log.i(TAG, "Replaced downloaded pack profiles with ${downloadedPackProfiles.size} installed entries")
    }

    fun findById(id: String?): GpuColorProfile? =
        ALL_WITH_DOWNLOADED.firstOrNull { it.id == id } ?: OneTapLooks.ALL.firstOrNull { it.id == id }
}
