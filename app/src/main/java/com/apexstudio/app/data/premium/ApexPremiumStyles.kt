package com.apexstudio.app.data.premium

/**
 * The 16 DISTINCT premium style archetypes — TikTok / CapCut / Snapchat /
 * Instagram Reels looks. Each one owns its palette, typography, motion,
 * transition family, FX/LUT families, backdrop mode and title hook set.
 * Everything here is a real repo id (fonts, animations, transitions, FX,
 * LUTs), so no template in this catalog looks like another style.
 */
object ApexPremiumStyles {
    val ALL: List<ApexPremiumStyle> = listOf(
        ApexPremiumStyle(
            key = "tiktok_photo_dump", label = "TikTok Photo Dump", platform = "TikTok",
            fontFamily = "poppins", titleAnimation = "FADE_IN",
            fallbackStartArgb = 0xFF1A1030L, fallbackEndArgb = 0xFFFF8FC7L, backdropMode = "WALLPAPER", inset = 0.08f,
            transitions = listOf("cross_dissolve", "slide_up", "pixelize", "dissolve"), effects = listOf("soft_blur", "bloom", "prism"), filters = listOf("pastel_tone", "fresh_face", "rose_gold"),
            titleX = 0.5f, titleY = 0.3f, subtitleX = 0.5f, subtitleY = 0.8f,
            titleSizeScale = 1.1f, subtitleSizeScale = 0.66f, textAlign = "CENTER", letterSpacingEm = 0.02f,
            bpmMin = 100, bpmMax = 132, hooks = listOf("POV: THE PHOTO DUMP", "A LITTLE EVERYTHING", "SAVED THESE", "THE WHOLE WEEK"), captions = listOf("no context needed", "little moments, honestly", "swipe for the rest", "2026 in pictures")
        ),
        ApexPremiumStyle(
            key = "capcut_velocity", label = "CapCut Velocity", platform = "CapCut",
            fontFamily = "anton", titleAnimation = "SLIDE_BOUNCE",
            fallbackStartArgb = 0xFF05060BL, fallbackEndArgb = 0xFF00E5FFL, backdropMode = "GRID", inset = 0.04f,
            transitions = listOf("zoom_blur", "zoom", "crosswarp", "zoom_push"), effects = listOf("motion_streak", "radial_blur", "chromatic"), filters = listOf("neon_contrast", "teal_orange", "street_blue"),
            titleX = 0.5f, titleY = 0.26f, subtitleX = 0.5f, subtitleY = 0.84f,
            titleSizeScale = 1.42f, subtitleSizeScale = 0.62f, textAlign = "CENTER", letterSpacingEm = 0.06f,
            bpmMin = 126, bpmMax = 150, hooks = listOf("SPEED RAMP", "DON'T BLINK", "FULL SEND", "VELOCITY EDIT"), captions = listOf("turn the sound on", "one more replay", "that transition though", "made on a phone")
        ),
        ApexPremiumStyle(
            key = "snap_spotlight", label = "Snapchat Spotlight", platform = "Snapchat",
            fontFamily = "montserrat", titleAnimation = "BOUNCE",
            fallbackStartArgb = 0xFFFFD54FL, fallbackEndArgb = 0xFFFF4DCEL, backdropMode = "BOKEH", inset = 0.06f,
            transitions = listOf("glitch", "pixelize", "wipe_right", "circle"), effects = listOf("glitch", "rgb_jitter", "sparkle"), filters = listOf("golden_hour", "sunset_gold", "fuji_chrome"),
            titleX = 0.5f, titleY = 0.36f, subtitleX = 0.5f, subtitleY = 0.76f,
            titleSizeScale = 1.2f, subtitleSizeScale = 0.7f, textAlign = "CENTER", letterSpacingEm = 0.0f,
            bpmMin = 112, bpmMax = 142, hooks = listOf("WAIT FOR IT...", "SPOTLIGHT ONLY", "NO WAY THAT HAPPENED", "3..2..1"), captions = listOf("the reveal at the end", "sent to everyone", "watch till the end", "ok one more time")
        ),
        ApexPremiumStyle(
            key = "ig_reels_carousel", label = "Instagram Reels Carousel", platform = "Instagram",
            fontFamily = "serif", titleAnimation = "FADE_IN",
            fallbackStartArgb = 0xFFF7F3ECL, fallbackEndArgb = 0xFFB76E79L, backdropMode = "WALLPAPER", inset = 0.1f,
            transitions = listOf("slide_left", "slide_right", "doorway", "cross"), effects = listOf("prism", "bloom", "soft_blur"), filters = listOf("rose_gold", "pastel_tone", "fresh_face"),
            titleX = 0.5f, titleY = 0.3f, subtitleX = 0.5f, subtitleY = 0.8f,
            titleSizeScale = 1.05f, subtitleSizeScale = 0.64f, textAlign = "CENTER", letterSpacingEm = 0.1f,
            bpmMin = 95, bpmMax = 124, hooks = listOf("THE EDIT", "A SMALL COLLECTION", "DETAILS ONLY", "SOFT LAUNCH"), captions = listOf("save this one", "link in bio energy", "quiet luxury", "shot on a phone")
        ),
        ApexPremiumStyle(
            key = "beat_drop_sync", label = "Beat Drop Sync", platform = "TikTok",
            fontFamily = "anton", titleAnimation = "SLIDE_BOUNCE",
            fallbackStartArgb = 0xFF12002AL, fallbackEndArgb = 0xFF7C4DFFL, backdropMode = "GRID", inset = 0.03f,
            transitions = listOf("glitch", "pixelize", "crosswarp", "zoom"), effects = listOf("strobe", "datamosh", "pixel_sort"), filters = listOf("neon_purple", "laser_grid", "matrix_green"),
            titleX = 0.5f, titleY = 0.28f, subtitleX = 0.5f, subtitleY = 0.86f,
            titleSizeScale = 1.5f, subtitleSizeScale = 0.58f, textAlign = "CENTER", letterSpacingEm = 0.04f,
            bpmMin = 126, bpmMax = 150, hooks = listOf("DROP ON THE BEAT", "SYNCED TO 2026", "ONE MORE DROP", "BASS CHECK"), captions = listOf("headphones recommended", "every cut on beat", "made for the fyp", "wait for the drop")
        ),
        ApexPremiumStyle(
            key = "text_hook", label = "Text Hook / Story", platform = "Instagram",
            fontFamily = "bebas", titleAnimation = "SLIDE_UP",
            fallbackStartArgb = 0xFF0A0A0AL, fallbackEndArgb = 0xFFFFB347L, backdropMode = "GRADIENT", inset = 0.12f,
            transitions = listOf("wipe_up", "wipe_down", "slide_up", "wipe"), effects = listOf("vignette", "film_grain", "halation"), filters = listOf("high_contrast_charcoal", "noir_classic", "kodak_35mm"),
            titleX = 0.5f, titleY = 0.24f, subtitleX = 0.5f, subtitleY = 0.82f,
            titleSizeScale = 1.34f, subtitleSizeScale = 0.68f, textAlign = "CENTER", letterSpacingEm = 0.14f,
            bpmMin = 85, bpmMax = 116, hooks = listOf("READ THIS FIRST", "NOBODY TOLD ME", "THE THING ABOUT 2026", "STAY TILL THE END"), captions = listOf("a small note to self", "this one is for the archive", "words first, visuals after", "save it for later")
        ),
        ApexPremiumStyle(
            key = "y2k_chrome", label = "Y2K Chrome", platform = "TikTok",
            fontFamily = "monospace", titleAnimation = "BOUNCE",
            fallbackStartArgb = 0xFFC0C8D8L, fallbackEndArgb = 0xFFFF4DCEL, backdropMode = "BOKEH", inset = 0.05f,
            transitions = listOf("circle", "radial_wipe", "clock_wipe", "pixelize"), effects = listOf("chromatic", "prism", "kaleidoscope"), filters = listOf("fuji_chrome", "synthwave_pink", "laser_grid"),
            titleX = 0.5f, titleY = 0.32f, subtitleX = 0.5f, subtitleY = 0.8f,
            titleSizeScale = 1.16f, subtitleSizeScale = 0.64f, textAlign = "CENTER", letterSpacingEm = 0.08f,
            bpmMin = 112, bpmMax = 140, hooks = listOf("2000 CALLED", "CHROME ERA", "Y2K RELOAD", "DIGITAL NOSTALGIA"), captions = listOf("bring back the flip phone", "glossy on purpose", "the future looked like this", "archive mode: on")
        ),
        ApexPremiumStyle(
            key = "retro_vhs", label = "Retro VHS 80s", platform = "CapCut",
            fontFamily = "monospace", titleAnimation = "FADE_IN",
            fallbackStartArgb = 0xFF2B1A10L, fallbackEndArgb = 0xFF00C2A8L, backdropMode = "GRID", inset = 0.07f,
            transitions = listOf("glitch", "slide_up", "wipe_right", "wipe_left"), effects = listOf("vhs", "scanlines", "dust_scratches"), filters = listOf("vhs_warm", "eighties_grain", "synthwave_pink"),
            titleX = 0.5f, titleY = 0.3f, subtitleX = 0.5f, subtitleY = 0.82f,
            titleSizeScale = 1.12f, subtitleSizeScale = 0.62f, textAlign = "CENTER", letterSpacingEm = 0.12f,
            bpmMin = 95, bpmMax = 125, hooks = listOf("REWIND 1984", "TAPE 01", "PLAY ▶", "ANALOG DAYS"), captions = listOf("tracking issues included", "recorded over something", "the grain is the point", "press play again")
        ),
        ApexPremiumStyle(
            key = "minimal_editorial", label = "Minimal Editorial", platform = "Instagram",
            fontFamily = "serif", titleAnimation = "FADE_IN",
            fallbackStartArgb = 0xFFF5F5F2L, fallbackEndArgb = 0xFF2B2B2BL, backdropMode = "GRADIENT", inset = 0.14f,
            transitions = listOf("cross_dissolve", "dissolve", "cross_blur", "light_leak"), effects = listOf("soft_blur", "vignette", "tilt_shift"), filters = listOf("high_contrast_charcoal", "polaroid_fade", "studio_glow"),
            titleX = 0.5f, titleY = 0.28f, subtitleX = 0.5f, subtitleY = 0.78f,
            titleSizeScale = 0.98f, subtitleSizeScale = 0.6f, textAlign = "CENTER", letterSpacingEm = 0.18f,
            bpmMin = 80, bpmMax = 112, hooks = listOf("LESS, BUT BETTER", "A QUIET EDIT", "STILL LIFE", "NOTHING EXTRA"), captions = listOf("no music needed almost", "space is the edit", "one frame at a time", "simple on purpose")
        ),
        ApexPremiumStyle(
            key = "neon_cyber", label = "Neon Cyber", platform = "CapCut",
            fontFamily = "monospace", titleAnimation = "SLIDE_UP",
            fallbackStartArgb = 0xFF02060FL, fallbackEndArgb = 0xFF3D5AFEL, backdropMode = "GRID", inset = 0.04f,
            transitions = listOf("glitch", "zoom_blur", "crosswarp", "pixelize"), effects = listOf("rgb_jitter", "chromatic", "scanlines"), filters = listOf("matrix_green", "midnight_dark", "neon_contrast"),
            titleX = 0.5f, titleY = 0.26f, subtitleX = 0.5f, subtitleY = 0.86f,
            titleSizeScale = 1.28f, subtitleSizeScale = 0.6f, textAlign = "CENTER", letterSpacingEm = 0.1f,
            bpmMin = 126, bpmMax = 150, hooks = listOf("SYSTEM ONLINE", "NEON PROTOCOL", "SIGNAL FOUND", "NIGHT CITY"), captions = listOf("cyber, but make it pretty", "the grid is awake", "rendered on device", "no cloud, all glow")
        ),
        ApexPremiumStyle(
            key = "boho_warm", label = "Boho Warm", platform = "Instagram",
            fontFamily = "cursive", titleAnimation = "FADE_IN",
            fallbackStartArgb = 0xFF3A2418L, fallbackEndArgb = 0xFFFFB347L, backdropMode = "WALLPAPER", inset = 0.09f,
            transitions = listOf("light_leak", "cross_blur", "cross_dissolve", "doorway"), effects = listOf("light_leak", "halation", "sun_beam"), filters = listOf("golden_hour", "sunset_gold", "desert_sand"),
            titleX = 0.5f, titleY = 0.32f, subtitleX = 0.5f, subtitleY = 0.78f,
            titleSizeScale = 1.08f, subtitleSizeScale = 0.66f, textAlign = "CENTER", letterSpacingEm = 0.02f,
            bpmMin = 85, bpmMax = 112, hooks = listOf("SLOW MORNINGS", "SUNLIT", "A SOFTER YEAR", "GOLDEN HOUR ONLY"), captions = listOf("coffee still warm", "nothing to rush", "collected little joys", "light does the work")
        ),
        ApexPremiumStyle(
            key = "cinematic_letterbox", label = "Cinematic Letterbox", platform = "CapCut",
            fontFamily = "bebas", titleAnimation = "SLIDE_UP",
            fallbackStartArgb = 0xFF05070CL, fallbackEndArgb = 0xFF1FA2A2L, backdropMode = "GRADIENT", inset = 0.16f,
            transitions = listOf("cross_dissolve", "doorway", "cross_blur", "dissolve"), effects = listOf("anamorphic", "film_grain", "halation"), filters = listOf("cinema_teal", "teal_orange", "blockbuster_warm"),
            titleX = 0.5f, titleY = 0.2f, subtitleX = 0.5f, subtitleY = 0.82f,
            titleSizeScale = 1.24f, subtitleSizeScale = 0.62f, textAlign = "CENTER", letterSpacingEm = 0.22f,
            bpmMin = 95, bpmMax = 116, hooks = listOf("CHAPTER ONE", "THE LONG WAY HOME", "A FRAME WORTH KEEPING", "ACT III"), captions = listOf("shot on a phone, graded like film", "no watermark, no cloud", "the quiet before the cut", "one more scene")
        ),
        ApexPremiumStyle(
            key = "year_recap_2026", label = "2026 Year Recap", platform = "TikTok",
            fontFamily = "serif", titleAnimation = "FADE_IN",
            fallbackStartArgb = 0xFF070B18L, fallbackEndArgb = 0xFF8B7CFFL, backdropMode = "BOKEH", inset = 0.08f,
            transitions = listOf("cross_blur", "dissolve", "light_leak", "cross_dissolve"), effects = listOf("soft_blur", "bloom", "film_grain"), filters = listOf("midnight_dark", "rainy_window", "polaroid_fade"),
            titleX = 0.5f, titleY = 0.3f, subtitleX = 0.5f, subtitleY = 0.8f,
            titleSizeScale = 1.14f, subtitleSizeScale = 0.66f, textAlign = "CENTER", letterSpacingEm = 0.06f,
            bpmMin = 80, bpmMax = 112, hooks = listOf("2026, BE KIND", "GOODBYE, HELLO", "THE YEAR IN FRAMES", "STILL HERE"), captions = listOf("yeh bhi guzar jayega", "some days were heavy", "for the ones who stayed", "a quieter kind of hope")
        ),
        ApexPremiumStyle(
            key = "sakura_bloom", label = "Sakura / Cherry Blossom", platform = "Instagram",
            fontFamily = "cursive", titleAnimation = "FADE_IN",
            fallbackStartArgb = 0xFF2A1520L, fallbackEndArgb = 0xFFFFB7C8L, backdropMode = "WALLPAPER", inset = 0.1f,
            transitions = listOf("light_leak", "cross_dissolve", "circle", "cross_blur"), effects = listOf("bokeh_overlay", "sparkle", "glow_diffuse"), filters = listOf("rose_gold", "pastel_tone", "fresh_face"),
            titleX = 0.5f, titleY = 0.3f, subtitleX = 0.5f, subtitleY = 0.8f,
            titleSizeScale = 1.06f, subtitleSizeScale = 0.64f, textAlign = "CENTER", letterSpacingEm = 0.04f,
            bpmMin = 80, bpmMax = 112, hooks = listOf("SAKURA SEASON", "PETALS & MEMORIES", "UNDER THE BLOOM", "SPRING, SLOWLY"), captions = listOf("the petals don't stay", "a table, a quiet afternoon", "held for a second", "until next spring")
        ),
        ApexPremiumStyle(
            key = "sports_hype", label = "Sports Hype", platform = "Snapchat",
            fontFamily = "anton", titleAnimation = "SLIDE_BOUNCE",
            fallbackStartArgb = 0xFF120406L, fallbackEndArgb = 0xFFFF5252L, backdropMode = "GRID", inset = 0.03f,
            transitions = listOf("zoom_push", "wipe_right", "zoom_blur", "glitch"), effects = listOf("shake", "motion_streak", "strobe"), filters = listOf("street_blue", "neon_contrast", "high_contrast_charcoal"),
            titleX = 0.5f, titleY = 0.26f, subtitleX = 0.5f, subtitleY = 0.86f,
            titleSizeScale = 1.48f, subtitleSizeScale = 0.6f, textAlign = "CENTER", letterSpacingEm = 0.06f,
            bpmMin = 130, bpmMax = 150, hooks = listOf("MAKE THE PLAY", "PRESSURE MAKES MOMENTS", "GO AGAIN", "THE FINAL PLAY"), captions = listOf("full send only", "no slow motion here", "one more rep", "the crowd was loud")
        ),
        ApexPremiumStyle(
            key = "luxury_gold", label = "Luxury Eid / Gold", platform = "Instagram",
            fontFamily = "serif", titleAnimation = "SLIDE_UP",
            fallbackStartArgb = 0xFF0C1A12L, fallbackEndArgb = 0xFFFFD166L, backdropMode = "BOKEH", inset = 0.11f,
            transitions = listOf("clock_wipe", "radial_wipe", "doorway", "cross_dissolve"), effects = listOf("sparkle", "glow_diffuse", "bokeh_overlay"), filters = listOf("golden_hour", "epic_dawn", "hollywood"),
            titleX = 0.5f, titleY = 0.28f, subtitleX = 0.5f, subtitleY = 0.8f,
            titleSizeScale = 1.16f, subtitleSizeScale = 0.66f, textAlign = "CENTER", letterSpacingEm = 0.14f,
            bpmMin = 95, bpmMax = 122, hooks = listOf("EID MUBARAK", "BLESSINGS & LIGHT", "A QUIETER MONTH", "THE BEST TABLE"), captions = listOf("gathered, finally", "light over everything", "for the ones at home", "a little more gold")
        ),
    )

    private val index = ALL.associateBy { it.key }
    fun byKey(key: String): ApexPremiumStyle? = index[key]
}
