package com.apexstudio.app.data.template

/**
 * Ten original ApexStudio templates built on the real [ApexTemplate] model.
 *
 * Every field is a real repo id so [ApexTemplateCatalog.reasonsFor] returns no
 * errors: filters come from [ApexTemplateCatalog.FILTER_IDS], transitions from
 * [ApexTemplateCatalog.ALLOWED_TRANSITIONS], fonts from
 * [ApexTemplateCatalog.FONT_FAMILIES], wallpapers from
 * [ApexTemplateCatalog.WALLPAPERS] and music from the local royalty catalog.
 * Slots are beat-aligned and each template has 3+ slots.
 */
object ApexOriginalTemplates {

    val originalTen: List<ApexTemplate> = listOf(
        ApexTemplate(
            id = "orig_slowmo_cinematic",
            name = "Cinematic Slowmo",
            category = "Trending",
            aspectRatio = "9:16",
            beatMs = 800L,
            clipSlots = listOf(
                ApexClipSlot(durationMs = 4000L, transition = "zoom_blur", effect = "cinema_teal", speed = 0.5f, filter = "cinema_teal"),
                ApexClipSlot(durationMs = 4000L, transition = "cross_dissolve", effect = "teal_orange", speed = 0.5f, filter = "teal_orange"),
                ApexClipSlot(durationMs = 4000L, transition = "zoom_push", effect = "golden_hour", speed = 0.5f, filter = "golden_hour")
            ),
            musicTrack = track("mu_trending_drive", "Neon Rush", 140),
            themeBackground = backdrop("cyber-portal", 0xFF0B132BL, 0xFF1E3A5FL),
            textStyle = style("Cinematic Slowmo", "Breathtaking moments", "bebas", 0xFFFFFFFFL)
        ),
        ApexTemplate(
            id = "orig_beat_sync",
            name = "Rhythmic Beat Sync",
            category = "Music",
            aspectRatio = "9:16",
            beatMs = 350L,
            clipSlots = listOf(
                ApexClipSlot(durationMs = 1400L, transition = "glitch", effect = "synthwave_pink", speed = 1.2f, filter = "synthwave_pink"),
                ApexClipSlot(durationMs = 1400L, transition = "zoom_push", effect = "neon_contrast", speed = 1.2f, filter = "neon_contrast"),
                ApexClipSlot(durationMs = 1400L, transition = "glitch", effect = "laser_grid", speed = 1.2f, filter = "laser_grid"),
                ApexClipSlot(durationMs = 1400L, transition = "cross_dissolve", effect = "neon_purple", speed = 1.2f, filter = "neon_purple")
            ),
            musicTrack = track("mu_music_drop", "Main Stage", 145),
            themeBackground = backdrop("neon-city", 0xFF120024L, 0xFF00E5FFL),
            textStyle = style("BEAT DROP", "Synchronized velocity", "anton", 0xFF00E5FFL)
        ),
        ApexTemplate(
            id = "orig_sad_song",
            name = "Sad Melody & Memories",
            category = "Anniversary",
            aspectRatio = "9:16",
            beatMs = 1000L,
            clipSlots = listOf(
                ApexClipSlot(durationMs = 5000L, transition = "cross_dissolve", effect = "noir_classic", speed = 0.8f, filter = "noir_classic"),
                ApexClipSlot(durationMs = 5000L, transition = "cross_dissolve", effect = "rainy_window", speed = 0.8f, filter = "rainy_window"),
                ApexClipSlot(durationMs = 5000L, transition = "cross_blur", effect = "pastel_tone", speed = 0.8f, filter = "pastel_tone")
            ),
            musicTrack = track("mu_anniversary_piano", "Years Together", 66),
            themeBackground = backdrop("cinema-bokeh", 0xFF0A0A0AL, 0xFF3A2A3AL),
            textStyle = style("Memories", "In silent echoes", "serif", 0xFFE0E0E0L)
        ),
        ApexTemplate(
            id = "orig_attitude_vibe",
            name = "Attitude Vibe",
            category = "Trending",
            aspectRatio = "9:16",
            beatMs = 450L,
            clipSlots = listOf(
                ApexClipSlot(durationMs = 1800L, transition = "slide_left", effect = "high_contrast_charcoal", speed = 1f, filter = "high_contrast_charcoal"),
                ApexClipSlot(durationMs = 1800L, transition = "zoom", effect = "hollywood", speed = 1f, filter = "hollywood"),
                ApexClipSlot(durationMs = 1800L, transition = "glitch", effect = "blockbuster_warm", speed = 1f, filter = "blockbuster_warm")
            ),
            musicTrack = track("mu_trending_flash", "Dark Drop", 150),
            themeBackground = backdrop("neon-city", 0xFF1A1A1AL, 0xFFFF4081L),
            textStyle = style("STAY TRUE", "Unapologetic", "bebas", 0xFFFF4081L)
        ),
        ApexTemplate(
            id = "orig_birthday_party",
            name = "Birthday Celebration",
            category = "Birthday",
            aspectRatio = "9:16",
            beatMs = 600L,
            clipSlots = listOf(
                ApexClipSlot(durationMs = 3000L, transition = "circle", effect = "golden_hour", speed = 1f, filter = "golden_hour"),
                ApexClipSlot(durationMs = 3000L, transition = "zoom_push", effect = "fresh_face", speed = 1f, filter = "fresh_face"),
                ApexClipSlot(durationMs = 3000L, transition = "cross_dissolve", effect = "pastel_tone", speed = 1f, filter = "pastel_tone")
            ),
            musicTrack = track("mu_birthday_party", "Brass Bash", 140),
            themeBackground = backdrop("cyber-portal", 0xFF2E1A47L, 0xFFFFD700L),
            textStyle = style("Happy Birthday", "Cheers to another year", "poppins", 0xFFFFD700L)
        ),
        ApexTemplate(
            id = "orig_wedding_romance",
            name = "Eternal Wedding",
            category = "Wedding",
            aspectRatio = "16:9",
            beatMs = 900L,
            clipSlots = listOf(
                ApexClipSlot(durationMs = 4500L, transition = "cross_dissolve", effect = "fuji_chrome", speed = 0.9f, filter = "fuji_chrome"),
                ApexClipSlot(durationMs = 4500L, transition = "cross_dissolve", effect = "rose_gold", speed = 0.9f, filter = "rose_gold"),
                ApexClipSlot(durationMs = 4500L, transition = "cross_blur", effect = "pastel_tone", speed = 0.9f, filter = "pastel_tone")
            ),
            musicTrack = track("mu_wedding_love", "Chapel Walk", 75),
            themeBackground = backdrop("rose-gold", 0xFF3D1525L, 0xFFFFF0F5L),
            textStyle = style("Forever & Always", "A timeless love story", "serif", 0xFFFFF0F5L)
        ),
        ApexTemplate(
            id = "orig_islamic_spiritual",
            name = "Islamic & Spiritual",
            category = "Calendar",
            aspectRatio = "9:16",
            beatMs = 1000L,
            clipSlots = listOf(
                ApexClipSlot(durationMs = 5000L, transition = "cross_blur", effect = "mountain_air", speed = 1f, filter = "mountain_air"),
                ApexClipSlot(durationMs = 5000L, transition = "cross_dissolve", effect = "desert_sand", speed = 1f, filter = "desert_sand"),
                ApexClipSlot(durationMs = 5000L, transition = "zoom", effect = "forest_green", speed = 1f, filter = "forest_green")
            ),
            musicTrack = track("mu_calendar_plan", "Monday Brief", 105),
            themeBackground = backdrop("aurora-borealis", 0xFF0D231AL, 0xFF34D399L),
            textStyle = style("Subhanallah", "Peace in remembrance", "montserrat", 0xFF34D399L)
        ),
        ApexTemplate(
            id = "orig_travel_adventure",
            name = "Travel & Horizon",
            category = "Travel",
            aspectRatio = "9:16",
            beatMs = 700L,
            clipSlots = listOf(
                ApexClipSlot(durationMs = 3500L, transition = "slide_up", effect = "blockbuster_warm", speed = 1f, filter = "blockbuster_warm"),
                ApexClipSlot(durationMs = 3500L, transition = "zoom_push", effect = "epic_dawn", speed = 1f, filter = "epic_dawn"),
                ApexClipSlot(durationMs = 3500L, transition = "cross_dissolve", effect = "ocean_blue", speed = 1f, filter = "ocean_blue")
            ),
            musicTrack = track("mu_travel_vlog", "Passport Stamp", 105),
            themeBackground = backdrop("sandstone-sunrise", 0xFF1C2D37L, 0xFF00E5FFL),
            textStyle = style("Wanderlust", "Explore the unknown", "montserrat", 0xFF00E5FFL)
        ),
        ApexTemplate(
            id = "orig_photo_slideshow",
            name = "Dynamic Slideshow",
            category = "Others",
            aspectRatio = "9:16",
            beatMs = 500L,
            clipSlots = listOf(
                ApexClipSlot(durationMs = 2500L, transition = "wipe_left", effect = "pastel_tone", speed = 1f, filter = "pastel_tone"),
                ApexClipSlot(durationMs = 2500L, transition = "wipe_right", effect = "polaroid_fade", speed = 1f, filter = "polaroid_fade"),
                ApexClipSlot(durationMs = 2500L, transition = "zoom", effect = "fresh_face", speed = 1f, filter = "fresh_face")
            ),
            musicTrack = track("mu_others_ambient", "Freeform", 88),
            themeBackground = backdrop("deep-space", 0xFF2A2A2AL, 0xFF4A4A5AL),
            textStyle = style("Photo Memories", "Captured moments in time", "poppins", 0xFFFFFFFFL)
        ),
        ApexTemplate(
            id = "orig_text_status",
            name = "Minimalist Text Status",
            category = "Quotes",
            aspectRatio = "9:16",
            beatMs = 800L,
            clipSlots = listOf(
                ApexClipSlot(durationMs = 4000L, transition = "cross_dissolve", effect = "midnight_dark", speed = 1f, filter = "midnight_dark"),
                ApexClipSlot(durationMs = 4000L, transition = "zoom", effect = "noir_classic", speed = 1f, filter = "noir_classic"),
                ApexClipSlot(durationMs = 4000L, transition = "slide_up", effect = "neon_contrast", speed = 1f, filter = "neon_contrast")
            ),
            musicTrack = track("mu_quotes_typewriter", "Blank Page", 70),
            themeBackground = backdrop("neon-city", 0xFF080808L, 0xFFFFFF00L),
            textStyle = style("Deep Thoughts", "Write your story", "bebas", 0xFFFFFF00L)
        )
    )

    private fun track(id: String, title: String, bpm: Int, durationMs: Long = 60_000L) =
        ApexMusicTrack(id = id, source = "royalty", title = title, bpm = bpm, durationMs = durationMs)

    private fun backdrop(
        wallpaperId: String,
        fallbackStartArgb: Long,
        fallbackEndArgb: Long
    ): ApexThemeBackground {
        val pin = ApexTemplateCatalog.WALLPAPERS.getValue(wallpaperId)
        return ApexThemeBackground(
            wallpaperAssetId = wallpaperId,
            assetPath = pin.assetPath,
            sha256 = pin.sha256,
            fallbackStartArgb = fallbackStartArgb,
            fallbackEndArgb = fallbackEndArgb
        )
    }

    private fun style(
        title: String,
        subtitle: String,
        fontFamily: String,
        titleColorArgb: Long
    ) = ApexTextStyle(
        fontFamily = fontFamily,
        titleColorArgb = titleColorArgb,
        subtitleColorArgb = 0xFFFFFFFFL,
        sampleTitle = title,
        sampleSubtitle = subtitle
    )
}
