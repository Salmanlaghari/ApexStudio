package com.apexstudio.app.data.template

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
                ApexClipSlot(durationMs = 4000L, transition = "cross_dissolve", effect = "teal_orange", speed = 0.5f, filter = "teal_orange")
            ),
            musicTrack = ApexMusicTrack(id = "ambient_peaceful", name = "Ambient Calm", source = "royalty"),
            themeBackground = ApexThemeBackground(id = "cyber-portal", colorArgb = 0xFF0B132B),
            textStyle = ApexTextStyle(title = "Cinematic Slowmo", subtitle = "Breathtaking moments", font = "bebas", colorArgb = 0xFFFFFFFFL)
        ),
        ApexTemplate(
            id = "orig_beat_sync",
            name = "Rhythmic Beat Sync",
            category = "Music",
            aspectRatio = "9:16",
            beatMs = 350L,
            clipSlots = listOf(
                ApexClipSlot(durationMs = 1500L, transition = "glitch", effect = "synthwave_pink", speed = 1.2f, filter = "synthwave_pink"),
                ApexClipSlot(durationMs = 1500L, transition = "zoom_push", effect = "neon_contrast", speed = 1.2f, filter = "neon_contrast"),
                ApexClipSlot(durationMs = 1500L, transition = "glitch", effect = "laser_grid", speed = 1.2f, filter = "laser_grid")
            ),
            musicTrack = ApexMusicTrack(id = "energetic_beat", name = "Cyber Beat", source = "royalty"),
            themeBackground = ApexThemeBackground(id = "neon-city", colorArgb = 0xFF120024),
            textStyle = ApexTextStyle(title = "BEAT DROP", subtitle = "Synchronized velocity", font = "anton", colorArgb = 0xFF00E5FFL)
        ),
        ApexTemplate(
            id = "orig_sad_song",
            name = "Sad Melody & Memories",
            category = "Emotional",
            aspectRatio = "9:16",
            beatMs = 1000L,
            clipSlots = listOf(
                ApexClipSlot(durationMs = 5000L, transition = "cross_dissolve", effect = "noir_classic", speed = 0.8f, filter = "noir_classic"),
                ApexClipSlot(durationMs = 5000L, transition = "cross_dissolve", effect = "rainy_window", speed = 0.8f, filter = "rainy_window")
            ),
            musicTrack = ApexMusicTrack(id = "melancholy_piano", name = "Solitary Piano", source = "royalty"),
            themeBackground = ApexThemeBackground(id = "cyber-portal", colorArgb = 0xFF0A0A0A),
            textStyle = ApexTextStyle(title = "Memories", subtitle = "In silent echoes", font = "serif", colorArgb = 0xFFE0E0E0L)
        ),
        ApexTemplate(
            id = "orig_attitude_vibe",
            name = "Attitude Vibe",
            category = "Trending",
            aspectRatio = "9:16",
            beatMs = 450L,
            clipSlots = listOf(
                ApexClipSlot(durationMs = 2000L, transition = "slide_left", effect = "high_contrast_charcoal", speed = 1f, filter = "high_contrast_charcoal"),
                ApexClipSlot(durationMs = 2000L, transition = "zoom", effect = "hollywood", speed = 1f, filter = "hollywood")
            ),
            musicTrack = ApexMusicTrack(id = "hiphop_groove", name = "Street Grooves", source = "royalty"),
            themeBackground = ApexThemeBackground(id = "neon-city", colorArgb = 0xFF1A1A1A),
            textStyle = ApexTextStyle(title = "STAY TRUE", subtitle = "Unapologetic", font = "bebas", colorArgb = 0xFFFF4081L)
        ),
        ApexTemplate(
            id = "orig_birthday_party",
            name = "Birthday Celebration",
            category = "Birthday",
            aspectRatio = "9:16",
            beatMs = 600L,
            clipSlots = listOf(
                ApexClipSlot(durationMs = 3000L, transition = "circle", effect = "golden_hour", speed = 1f, filter = "golden_hour"),
                ApexClipSlot(durationMs = 3000L, transition = "zoom_push", effect = "fresh_face", speed = 1f, filter = "fresh_face")
            ),
            musicTrack = ApexMusicTrack(id = "upbeat_celebration", name = "Happy Days", source = "royalty"),
            themeBackground = ApexThemeBackground(id = "cyber-portal", colorArgb = 0xFF2E1A47),
            textStyle = ApexTextStyle(title = "Happy Birthday", subtitle = "Cheers to another year", font = "poppins", colorArgb = 0xFFFFD700L)
        ),
        ApexTemplate(
            id = "orig_wedding_romance",
            name = "Eternal Wedding",
            category = "Wedding",
            aspectRatio = "16:9",
            beatMs = 900L,
            clipSlots = listOf(
                ApexClipSlot(durationMs = 4500L, transition = "cross_dissolve", effect = "fuji_chrome", speed = 0.9f, filter = "fuji_chrome"),
                ApexClipSlot(durationMs = 4500L, transition = "cross_dissolve", effect = "rose_gold", speed = 0.9f, filter = "rose_gold")
            ),
            musicTrack = ApexMusicTrack(id = "romantic_strings", name = "Forever Yours", source = "royalty"),
            themeBackground = ApexThemeBackground(id = "cyber-portal", colorArgb = 0xFF3D1525),
            textStyle = ApexTextStyle(title = "Forever & Always", subtitle = "A timeless love story", font = "serif", colorArgb = 0xFFFFF0F5L)
        ),
        ApexTemplate(
            id = "orig_islamic_spiritual",
            name = "Islamic & Spiritual",
            category = "Calendar",
            aspectRatio = "9:16",
            beatMs = 1000L,
            clipSlots = listOf(
                ApexClipSlot(durationMs = 5000L, transition = "cross_blur", effect = "mountain_air", speed = 1f, filter = "mountain_air"),
                ApexClipSlot(durationMs = 5000L, transition = "cross_dissolve", effect = "desert_sand", speed = 1f, filter = "desert_sand")
            ),
            musicTrack = ApexMusicTrack(id = "peaceful_nasheed", name = "Serene Nasheed", source = "royalty"),
            themeBackground = ApexThemeBackground(id = "cyber-portal", colorArgb = 0xFF0D231A),
            textStyle = ApexTextStyle(title = "Subhanallah", subtitle = "Peace in remembrance", font = "montserrat", colorArgb = 0xFF34D399L)
        ),
        ApexTemplate(
            id = "orig_travel_adventure",
            name = "Travel & Horizon",
            category = "Travel",
            aspectRatio = "9:16",
            beatMs = 700L,
            clipSlots = listOf(
                ApexClipSlot(durationMs = 3500L, transition = "slide_up", effect = "blockbuster_warm", speed = 1f, filter = "blockbuster_warm"),
                ApexClipSlot(durationMs = 3500L, transition = "zoom_push", effect = "epic_dawn", speed = 1f, filter = "epic_dawn")
            ),
            musicTrack = ApexMusicTrack(id = "uplifting_adventure", name = "Endless Horizon", source = "royalty"),
            themeBackground = ApexThemeBackground(id = "cyber-portal", colorArgb = 0xFF1C2D37),
            textStyle = ApexTextStyle(title = "Wanderlust", subtitle = "Explore the unknown", font = "montserrat", colorArgb = 0xFF00E5FFL)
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
            musicTrack = ApexMusicTrack(id = "chill_acoustic", name = "Acoustic Memories", source = "royalty"),
            themeBackground = ApexThemeBackground(id = "cyber-portal", colorArgb = 0xFF2A2A2A),
            textStyle = ApexTextStyle(title = "Photo Memories", subtitle = "Captured moments in time", font = "poppins", colorArgb = 0xFFFFFFFFL)
        ),
        ApexTemplate(
            id = "orig_text_status",
            name = "Minimalist Text Status",
            category = "Quotes",
            aspectRatio = "9:16",
            beatMs = 800L,
            clipSlots = listOf(
                ApexClipSlot(durationMs = 4000L, transition = "cross_dissolve", effect = "midnight_dark", speed = 1f, filter = "midnight_dark")
            ),
            musicTrack = ApexMusicTrack(id = "ambient_lofi", name = "LoFi Chill", source = "royalty"),
            themeBackground = ApexThemeBackground(id = "neon-city", colorArgb = 0xFF080808),
            textStyle = ApexTextStyle(title = "Deep Thoughts", subtitle = "Write your story", font = "bebas", colorArgb = 0xFFFFFF00L)
        )
    )
}
