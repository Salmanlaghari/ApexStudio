package com.apexstudio.app.data.banner

import com.apexstudio.app.domain.model.TextOverlay
import java.util.Locale
import java.util.UUID

/**
 * Animated Titles / Banners pack (round-2 device feedback, 10 Dec 2026).
 *
 * Prince saw a red/gold animated festival banner on device and asked for
 * 100-200+ such animated banner/title-strip templates. Every template here
 * is a FIXED, deterministic, original design: a shaped background pill/bar
 * (geometry from the existing text-style fields), a colour palette, a
 * bundled OFL font, a placement, and an intro/outro animation pair that
 * [com.apexstudio.app.data.text.TextAnimEngine] already implements.
 *
 * Applying a template creates ONE ordinary editable [TextOverlay] on the
 * text lane at the playhead, so preview and export render it through the
 * exact same path as hand-made text (AnimatedTextOverlayView in preview,
 * TextSpriteRenderer/TextOverlayGlEffect in export) — parity by
 * construction, no parallel banner engine. The words are the user's to
 * edit afterwards; the template only supplies sensible default text.
 *
 * Catalogue construction is parametric but curated: 68 messages across
 * 8 categories, each in 3 variants. Within a category the
 * (palette, shape) pair is assigned by a coprime-step permutation of the
 * category's palette x shape grid, so no two templates in a category
 * share a design, and fonts/placements/motions rotate independently.
 * A unit test serialises every template's overlay payload and asserts
 * all of them are distinct — there are no count-padding duplicates.
 *
 * Policy: fixed templates only. No generative AI, no free-text
 * generation, no licensed/trending/branded content; CTA wording is
 * generic (Subscribe / Follow / Like) with no platform names or logos.
 */
enum class BannerCategory(val label: String) {
    FESTIVAL("Festival & Greetings"),
    CELEBRATIONS("Celebrations"),
    LOWER_THIRDS("Lower Thirds"),
    TITLE_STRIPS("Title Strips"),
    CTA_BARS("CTA Bars"),
    SALE_BARS("Sale & Offers"),
    NEWS_TICKERS("News Tickers"),
    QUOTE_BARS("Quote Bars")
}

/**
 * One animated banner/title template. Field names mirror [TextOverlay]
 * so [toOverlay] is a straight copy — every field is renderer-backed.
 */
data class BannerTemplate(
    val id: String,
    val name: String,
    val category: BannerCategory,
    val description: String,
    /** Editable default words placed on the timeline. */
    val defaultText: String,
    val x: Float,
    val y: Float,
    val sizeScale: Float,
    val textAlign: String,
    val fontFamily: String,
    val isBold: Boolean,
    val isItalic: Boolean,
    val colorArgb: Long,
    val bgArgb: Long,
    val strokeColorArgb: Long?,
    val shadowColorArgb: Long?,
    val gradientStartArgb: Long?,
    val gradientEndArgb: Long?,
    val letterSpacingEm: Float,
    val strokeWidthScale: Float,
    val shadowAngleDeg: Float,
    val shadowDistanceScale: Float,
    val shadowBlurScale: Float,
    val shadowOpacity: Float,
    val glowColorArgb: Long?,
    val glowBlurScale: Float,
    val bgPaddingScale: Float,
    val bgCornerRadiusScale: Float,
    val bgOpacity: Float,
    val rotationDeg: Float,
    /** Intro id understood by TextAnimEngine (POP_SPRING, SLIDE_UP, …). */
    val animationType: String,
    val animationDurationMs: Long,
    /** Outro id understood by TextAnimEngine (FADE_OUT, SHRINK, …). */
    val outroAnimationType: String,
    val outroAnimationDurationMs: Long,
    /** How long the banner stays on the timeline when applied. */
    val displayDurationMs: Long
) {
    /**
     * Builds the editable text-lane item for this template, starting at
     * [startMs] on the project timeline. Animation timing rides the
     * overlay's own window, exactly like hand-animated text.
     */
    /**
     * Restyles an EXISTING text overlay with this banner's look
     * (Prince, 14 Dec 2026): the user's written words ("Interview
     * Call"), timing window, position and size stay; banner colours,
     * pill, font and animation land on that same text — never a
     * separate banner item beside it.
     */
    fun styleOverlay(existing: TextOverlay): TextOverlay = existing.copy(
        colorArgb = colorArgb,
        bgArgb = bgArgb,
        strokeColorArgb = strokeColorArgb,
        shadowColorArgb = shadowColorArgb,
        fontFamily = fontFamily,
        isItalic = isItalic,
        isBold = isBold,
        presetId = id,
        animationType = animationType,
        animationDurationMs = animationDurationMs,
        outroAnimationType = outroAnimationType,
        outroAnimationDurationMs = outroAnimationDurationMs,
        textAlign = textAlign,
        letterSpacingEm = letterSpacingEm,
        gradientStartArgb = gradientStartArgb,
        gradientEndArgb = gradientEndArgb,
        strokeWidthScale = strokeWidthScale,
        shadowAngleDeg = shadowAngleDeg,
        shadowDistanceScale = shadowDistanceScale,
        shadowBlurScale = shadowBlurScale,
        shadowOpacity = shadowOpacity,
        glowColorArgb = glowColorArgb,
        glowBlurScale = glowBlurScale,
        bgPaddingScale = bgPaddingScale,
        bgCornerRadiusScale = bgCornerRadiusScale,
        bgOpacity = bgOpacity,
        bubbleShape = null,
        bubbleColorArgb = null,
        bubbleOutlineArgb = null
    )

    fun toOverlay(startMs: Long): TextOverlay = TextOverlay(
        id = UUID.randomUUID().toString(),
        text = defaultText,
        x = x,
        y = y,
        sizeScale = sizeScale,
        colorArgb = colorArgb,
        bgArgb = bgArgb,
        strokeColorArgb = strokeColorArgb,
        shadowColorArgb = shadowColorArgb,
        fontFamily = fontFamily,
        isItalic = isItalic,
        isBold = isBold,
        presetId = id,
        startMs = startMs,
        endMs = startMs + displayDurationMs,
        animationType = animationType,
        animationDurationMs = animationDurationMs,
        outroAnimationType = outroAnimationType,
        outroAnimationDurationMs = outroAnimationDurationMs,
        rotationDeg = rotationDeg,
        textAlign = textAlign,
        letterSpacingEm = letterSpacingEm,
        gradientStartArgb = gradientStartArgb,
        gradientEndArgb = gradientEndArgb,
        strokeWidthScale = strokeWidthScale,
        shadowAngleDeg = shadowAngleDeg,
        shadowDistanceScale = shadowDistanceScale,
        shadowBlurScale = shadowBlurScale,
        shadowOpacity = shadowOpacity,
        glowColorArgb = glowColorArgb,
        glowBlurScale = glowBlurScale,
        bgPaddingScale = bgPaddingScale,
        bgCornerRadiusScale = bgCornerRadiusScale,
        bgOpacity = bgOpacity
    )
}

object BannerTemplates {

    // ------------------------------------------------------------------
    // Design tables (all original to ApexStudio)
    // ------------------------------------------------------------------

    private data class Palette(
        val name: String,
        val bg: Long,
        val fg: Long,
        val gradient: Pair<Long, Long>? = null,
        val stroke: Long? = null,
        val glow: Long? = null,
        val shadow: Long? = 0xAA000000L
    )

    private val palettes = listOf(
        Palette("Royal Gold", 0xFF7A0C0CL, 0xFFFFD54FL, 0xFFFFECB3L to 0xFFFF8F00L, stroke = 0xFF3E2723L, glow = 0xFFFFB300L),
        Palette("Emerald Night", 0xFF063B2EL, 0xFFFFFFFFL, 0xFFD1FAE5L to 0xFF6EE7B7L, stroke = 0xFF022C22L),
        Palette("Royal Purple", 0xFF3B1470L, 0xFFF3E5F5L, 0xFFFFD54FL to 0xFFFF8F00L, stroke = 0xFF1A0533L, glow = 0xFF7C4DFFL),
        Palette("Midnight Cyan", 0xFF0B1E3AL, 0xFFE8FBFFL, 0xFFBFF6FFL to 0xFF00B8D4L, stroke = 0xFF02131AL, glow = 0xFF00E5FFL),
        Palette("Hot Pink", 0xFFD81B60L, 0xFFFFFFFFL, stroke = 0xFF7A1030L),
        Palette("Sunset Orange", 0xFFE65100L, 0xFFFFF3E0L, 0xFFFFE0B2L to 0xFFFFCC80L, stroke = 0xFF4E1000L),
        Palette("Deep Teal", 0xFF075A78L, 0xFFFFFFFFL, stroke = 0xFF042C45L),
        Palette("Black Gold", 0xFF111111L, 0xFFF6E27AL, 0xFFFFECB3L to 0xFFB8860BL, glow = 0xFFFFC400L),
        Palette("Classic White", 0xFFFFFFFFL, 0xFFC8102EL, stroke = 0xFF5B1119L, shadow = 0x66000000L),
        Palette("Navy Yellow", 0xFF10254AL, 0xFFFFD319L, stroke = 0xFF050F22L),
        Palette("Maroon Cream", 0xFF5B1220L, 0xFFFFF3E0L, stroke = 0xFF2B060DL),
        Palette("Forest Lime", 0xFF1B4332L, 0xFFD8F3DCL, 0xFFB9F6CAL to 0xFF69F0AEL, stroke = 0xFF081C15L),
        Palette("Plum Rose", 0xFF4A1440L, 0xFFFFE4E8L, 0xFFFFC1E3L to 0xFFFF71CEL, stroke = 0xFF240A20L, glow = 0xFFFF2E88L),
        Palette("Charcoal Amber", 0xFF212121L, 0xFFFFB300L, stroke = 0xFF000000L),
        Palette("Sky Fresh", 0xFF29B6F6L, 0xFF06283DL, stroke = 0xFF01579BL, shadow = 0x66000000L),
        Palette("Cream Cocoa", 0xFFF7F1DEL, 0xFF4E342EL, stroke = 0xFFB5ADA0L, shadow = 0x55000000L),
        Palette("Burgundy Rose", 0xFF6D0F2BL, 0xFFFFE4E8L, 0xFFFFD1DCL to 0xFFFF8FABL, stroke = 0xFF33061AL),
        Palette("Indigo Lavender", 0xFF283593L, 0xFFE8EAF6L, 0xFFD1C4E9L to 0xFF8E9EABL, stroke = 0xFF0D1238L, glow = 0xFF536DFEL)
    )

    private data class Shape(
        val name: String,
        val cornerScale: Float,
        val paddingScale: Float,
        val bgOpacity: Float = 1f,
        val letterSpacingEm: Float = 0f,
        val italic: Boolean = false,
        val bold: Boolean = true,
        val rotationDeg: Float = 0f,
        val strokeWidthScale: Float = 1f,
        val shadowAngleDeg: Float = 90f,
        val shadowDistanceScale: Float = 1f,
        val shadowBlurScale: Float = 1f,
        val shadowOpacity: Float = 0.6f,
        val glowBlurScale: Float = 1.2f
    )

    private val shapes = listOf(
        Shape("Grand Pill", cornerScale = 3.0f, paddingScale = 2.2f),
        Shape("Sharp Bar", cornerScale = 0.15f, paddingScale = 1.6f, letterSpacingEm = 0.03f),
        Shape("Ribbon", cornerScale = 0.6f, paddingScale = 2.6f, rotationDeg = -2f),
        Shape("Classic Card", cornerScale = 1.0f, paddingScale = 1.8f),
        Shape(
            "Neon Frame", cornerScale = 2.0f, paddingScale = 1.4f, bgOpacity = 0.72f,
            strokeWidthScale = 1.4f, glowBlurScale = 1.9f
        ),
        Shape(
            "Minimal Line", cornerScale = 0.3f, paddingScale = 1.2f, bgOpacity = 0.82f,
            letterSpacingEm = 0.14f, bold = false
        ),
        Shape("Bubble", cornerScale = 3.5f, paddingScale = 2.4f, shadowDistanceScale = 0.7f),
        Shape("Editorial", cornerScale = 0.4f, paddingScale = 1.5f, italic = true, letterSpacingEm = 0.08f),
        Shape("Broadcast", cornerScale = 0.2f, paddingScale = 1.7f, letterSpacingEm = 0.02f, shadowBlurScale = 0.5f),
        Shape(
            "Sticker", cornerScale = 2.4f, paddingScale = 1.9f, rotationDeg = 2f,
            shadowDistanceScale = 1.6f, shadowBlurScale = 0.3f, shadowOpacity = 0.9f
        ),
        Shape("Luxe Serif", cornerScale = 1.2f, paddingScale = 2.0f, letterSpacingEm = 0.12f),
        Shape("Compact Tag", cornerScale = 1.6f, paddingScale = 1.1f, letterSpacingEm = 0.05f)
    )

    private data class Motion(
        val intro: String,
        val introLabel: String,
        val introMs: Long,
        val outro: String,
        val outroLabel: String,
        val outroMs: Long = 500L
    )

    // Only ids TextAnimEngine implements (intro + outro), verified by test.
    private val motions = listOf(
        Motion("POP_SPRING", "Spring Pop", 750L, "SHRINK", "Shrink"),
        Motion("SLIDE_UP", "Rise", 800L, "SLIDE_DOWN", "Sink"),
        Motion("SLIDE_LEFT", "Slide In", 800L, "SLIDE_LEFT_OUT", "Slide Out"),
        Motion("SLIDE_RIGHT", "Slide In", 800L, "FADE_OUT", "Fade"),
        Motion("DROP_IN", "Drop In", 850L, "FADE_OUT", "Fade"),
        Motion("SLIDE_BOUNCE", "Bounce Rise", 900L, "SLIDE_DOWN", "Sink"),
        Motion("FADE_IN", "Fade In", 700L, "FADE_OUT", "Fade"),
        Motion("ZOOM_IN", "Zoom In", 800L, "ZOOM_OUT", "Zoom Out"),
        Motion("BLUR_IN", "Focus In", 850L, "BLUR_OUT", "Blur Out"),
        Motion("TYPEWRITER", "Typewriter", 1200L, "FADE_OUT", "Fade"),
        Motion("PULSE", "Pulse Loop", 800L, "FADE_OUT", "Fade"),
        Motion("BOUNCE", "Hop Loop", 800L, "FADE_OUT", "Fade")
    )

    private data class Placement(val x: Float, val y: Float, val align: String, val sizeScale: Float)

    private data class Message(val slug: String, val label: String, val text: String)

    private data class CategorySpec(
        val category: BannerCategory,
        val messages: List<Message>,
        val paletteIdx: List<Int>,
        val shapeIdx: List<Int>,
        val fonts: List<String>,
        val placements: List<Placement>,
        val motionIdx: List<Int>,
        val displayMs: Long,
        /** Wrap single-line greetings in a different accent per variant. */
        val accentWrap: Boolean = false
    )

    private fun msg(slug: String, text: String) = Message(slug, text.substringBefore('\n'), text)

    private val specs: List<CategorySpec> = listOf(
        CategorySpec(
            category = BannerCategory.FESTIVAL,
            messages = listOf(
                msg("eid_mubarak", "Eid Mubarak"),
                msg("ramadan_kareem", "Ramadan Kareem"),
                msg("happy_diwali", "Happy Diwali"),
                msg("ganesh_chaturthi", "Happy Ganesh Chaturthi"),
                msg("merry_christmas", "Merry Christmas"),
                msg("happy_new_year", "Happy New Year"),
                msg("happy_holi", "Happy Holi"),
                msg("raksha_bandhan", "Happy Raksha Bandhan"),
                msg("independence_day", "Happy Independence Day"),
                msg("happy_navratri", "Happy Navratri"),
                msg("happy_pongal", "Happy Pongal"),
                msg("happy_onam", "Happy Onam")
            ),
            paletteIdx = listOf(0, 1, 2, 5, 7, 10, 12, 16, 3),
            shapeIdx = listOf(0, 2, 3, 6, 9, 10),
            fonts = listOf("cinzel", "playfairdisplay", "pacifico", "dancingscript", "fredoka", "baloo2"),
            placements = listOf(
                Placement(0.5f, 0.78f, "CENTER", 1.05f),
                Placement(0.5f, 0.5f, "CENTER", 1.25f),
                Placement(0.5f, 0.18f, "CENTER", 1.0f)
            ),
            motionIdx = listOf(0, 1, 4, 5, 7, 10),
            displayMs = 4500L,
            accentWrap = true
        ),
        CategorySpec(
            category = BannerCategory.CELEBRATIONS,
            messages = listOf(
                msg("happy_birthday", "Happy Birthday"),
                msg("happy_wedding", "Happy Wedding Day"),
                msg("happy_anniversary", "Happy Anniversary"),
                msg("congratulations", "Congratulations"),
                msg("welcome", "Welcome"),
                msg("thank_you", "Thank You"),
                msg("good_luck", "Good Luck"),
                msg("best_wishes", "Best Wishes"),
                msg("happy_engagement", "Happy Engagement"),
                msg("party_time", "Party Time")
            ),
            paletteIdx = listOf(4, 12, 5, 2, 14, 8, 0, 11, 17),
            shapeIdx = listOf(6, 0, 9, 2, 3, 10),
            fonts = listOf("fredoka", "pacifico", "baloo2", "dancingscript", "caveat", "quicksand"),
            placements = listOf(
                Placement(0.5f, 0.5f, "CENTER", 1.25f),
                Placement(0.5f, 0.78f, "CENTER", 1.05f),
                Placement(0.5f, 0.2f, "CENTER", 1.0f)
            ),
            motionIdx = listOf(0, 5, 11, 4, 1, 10),
            displayMs = 4500L,
            accentWrap = true
        ),
        CategorySpec(
            category = BannerCategory.LOWER_THIRDS,
            messages = listOf(
                msg("name_role", "Your Name\nYour Role"),
                msg("special_guest", "Guest Name\nSpecial Guest"),
                msg("show_host", "Host Name\nShow Host"),
                msg("singer", "Artist Name\nSinger"),
                msg("head_chef", "Chef Name\nHead Chef"),
                msg("instructor", "Teacher Name\nInstructor"),
                msg("team_captain", "Player Name\nTeam Captain"),
                msg("keynote_speaker", "Speaker Name\nKeynote Speaker")
            ),
            paletteIdx = listOf(3, 6, 13, 9, 17, 1, 7, 15),
            shapeIdx = listOf(1, 8, 3, 5, 11, 0),
            fonts = listOf("montserrat", "poppins", "inter", "worksans", "rubik", "dmsans"),
            placements = listOf(
                Placement(0.06f, 0.82f, "LEFT", 0.8f),
                Placement(0.06f, 0.72f, "LEFT", 0.85f),
                Placement(0.94f, 0.82f, "RIGHT", 0.8f)
            ),
            motionIdx = listOf(3, 2, 1, 6, 9, 0),
            displayMs = 5000L
        ),
        CategorySpec(
            category = BannerCategory.TITLE_STRIPS,
            messages = listOf(
                msg("video_title", "Video Title\nWatch till the end"),
                msg("chapter_one", "Chapter One"),
                msg("part_one", "Part 1"),
                msg("the_beginning", "The Beginning"),
                msg("day_one", "Day One\nThe journey starts"),
                msg("episode_one", "Episode 1"),
                msg("main_event", "The Main Event"),
                msg("final_chapter", "Final Chapter")
            ),
            paletteIdx = listOf(7, 13, 3, 2, 9, 0, 17, 6),
            shapeIdx = listOf(10, 5, 1, 3, 4, 0),
            fonts = listOf("cinzel", "bebas", "anton", "montserrat", "archivoblack", "playfairdisplay"),
            placements = listOf(
                Placement(0.5f, 0.42f, "CENTER", 1.35f),
                Placement(0.5f, 0.16f, "CENTER", 1.05f),
                Placement(0.5f, 0.8f, "CENTER", 1.1f)
            ),
            motionIdx = listOf(9, 7, 8, 6, 0, 1),
            displayMs = 4000L
        ),
        CategorySpec(
            category = BannerCategory.CTA_BARS,
            messages = listOf(
                msg("subscribe_now", "Subscribe Now"),
                msg("follow_me", "Follow Me"),
                msg("like_video", "Like This Video"),
                msg("share_friends", "Share With Friends"),
                msg("comment_below", "Comment Below"),
                msg("tap_subscribe", "Tap Subscribe"),
                msg("follow_more", "Follow For More"),
                msg("hit_like", "Hit Like")
            ),
            paletteIdx = listOf(4, 8, 5, 14, 11, 12, 3, 0),
            shapeIdx = listOf(0, 6, 9, 11, 2, 3),
            fonts = listOf("fredoka", "baloo2", "poppins", "nunito", "rubik", "quicksand"),
            placements = listOf(
                Placement(0.5f, 0.84f, "CENTER", 0.95f),
                Placement(0.82f, 0.84f, "CENTER", 0.85f),
                Placement(0.5f, 0.68f, "CENTER", 1.05f)
            ),
            motionIdx = listOf(10, 0, 11, 5, 1, 3),
            displayMs = 4000L,
            accentWrap = true
        ),
        CategorySpec(
            category = BannerCategory.SALE_BARS,
            messages = listOf(
                msg("big_sale", "Big Sale"),
                msg("fifty_off", "50% Off"),
                msg("new_arrival", "New Arrival"),
                msg("limited_offer", "Limited Offer"),
                msg("special_price", "Special Price"),
                msg("sale_ends_soon", "Sale Ends Soon"),
                msg("buy_one_get_one", "Buy One Get One"),
                msg("clearance_sale", "Clearance Sale")
            ),
            paletteIdx = listOf(8, 4, 5, 13, 9, 0, 14, 10),
            shapeIdx = listOf(9, 2, 1, 6, 11, 0),
            fonts = listOf("anton", "archivoblack", "bebas", "fredoka", "sigmarone", "titanone"),
            placements = listOf(
                Placement(0.78f, 0.16f, "CENTER", 1.0f),
                Placement(0.5f, 0.5f, "CENTER", 1.3f),
                Placement(0.5f, 0.82f, "CENTER", 1.05f)
            ),
            motionIdx = listOf(0, 11, 10, 4, 5, 7),
            displayMs = 4000L
        ),
        CategorySpec(
            category = BannerCategory.NEWS_TICKERS,
            messages = listOf(
                msg("breaking_news", "BREAKING NEWS\nYour headline here"),
                msg("live_update", "LIVE UPDATE\nDetails coming up"),
                msg("top_story", "TOP STORY\nYour headline here"),
                msg("weather_update", "WEATHER UPDATE\nToday in your city"),
                msg("sports_update", "SPORTS UPDATE\nMatch highlights"),
                msg("headline_day", "HEADLINE\nStory of the day")
            ),
            paletteIdx = listOf(8, 9, 6, 13, 3, 10),
            shapeIdx = listOf(8, 1, 5, 3),
            fonts = listOf("worksans", "inter", "montserrat", "dmsans", "opensans", "lato"),
            placements = listOf(
                Placement(0.04f, 0.88f, "LEFT", 0.75f),
                Placement(0.5f, 0.9f, "CENTER", 0.8f),
                Placement(0.04f, 0.12f, "LEFT", 0.75f)
            ),
            motionIdx = listOf(9, 2, 3, 6, 1, 8),
            displayMs = 5500L
        ),
        CategorySpec(
            category = BannerCategory.QUOTE_BARS,
            messages = listOf(
                msg("dream_big", "Dream big, work hard"),
                msg("stay_positive", "Stay positive"),
                msg("believe_yourself", "Believe in yourself"),
                msg("never_give_up", "Never give up"),
                msg("make_today_amazing", "Make today amazing"),
                msg("small_steps", "Small steps every day"),
                msg("be_kind_brave", "Be kind, be brave"),
                msg("keep_going", "Keep going, you can do it")
            ),
            paletteIdx = listOf(15, 1, 17, 12, 7, 11, 2, 16),
            shapeIdx = listOf(7, 10, 5, 3, 0, 4),
            fonts = listOf("playfairdisplay", "lora", "cormorantgaramond", "caveat", "merriweather", "dmserifdisplay"),
            placements = listOf(
                Placement(0.5f, 0.5f, "CENTER", 1.0f),
                Placement(0.5f, 0.78f, "CENTER", 0.9f),
                Placement(0.5f, 0.22f, "CENTER", 0.95f)
            ),
            motionIdx = listOf(6, 8, 9, 1, 7, 0),
            displayMs = 5000L
        )
    )

    private val accents = listOf("✨", "★", "✦")

    private fun gcd(a: Int, b: Int): Int = if (b == 0) a else gcd(b, a % b)

    /**
     * Coprime step for the (palette, shape) permutation: multiplying the
     * running index by a step coprime with the grid size visits every
     * cell exactly once, so designs never repeat inside a category while
     * neighbouring variants still look unrelated.
     */
    private fun permutationStep(gridSize: Int): Int {
        var step = gridSize / 3 + 1
        while (gcd(step, gridSize) != 1) step++
        return step
    }

    private fun build(): List<BannerTemplate> {
        val out = ArrayList<BannerTemplate>(220)
        for (spec in specs) {
            val paletteCount = spec.paletteIdx.size
            val gridSize = paletteCount * spec.shapeIdx.size
            val step = permutationStep(gridSize)
            var v = 0
            for (message in spec.messages) {
                for (variant in 0 until VARIANTS_PER_MESSAGE) {
                    val cell = (v * step) % gridSize
                    val palette = palettes[spec.paletteIdx[cell % paletteCount]]
                    val shape = shapes[spec.shapeIdx[cell / paletteCount]]
                    val motion = motions[spec.motionIdx[(v * 5 + variant) % spec.motionIdx.size]]
                    val placement = spec.placements[(v + variant) % spec.placements.size]
                    val font = spec.fonts[(v * 7 + variant * 3) % spec.fonts.size]
                    val text = if (spec.accentWrap) {
                        val a = accents[variant % accents.size]
                        "$a ${message.text} $a"
                    } else {
                        message.text
                    }
                    out += BannerTemplate(
                        id = "banner_${spec.category.name.lowercase(Locale.ROOT)}_${message.slug}_$variant",
                        name = "${message.label} · ${palette.name} ${shape.name}",
                        category = spec.category,
                        description = "${spec.category.label} · ${motion.introLabel} in, " +
                            "${motion.outroLabel} out · tap to add, then edit the words",
                        defaultText = text,
                        x = placement.x,
                        y = placement.y,
                        sizeScale = placement.sizeScale,
                        textAlign = placement.align,
                        fontFamily = font,
                        isBold = shape.bold,
                        isItalic = shape.italic,
                        colorArgb = palette.fg,
                        bgArgb = palette.bg,
                        strokeColorArgb = palette.stroke,
                        shadowColorArgb = palette.shadow,
                        gradientStartArgb = palette.gradient?.first,
                        gradientEndArgb = palette.gradient?.second,
                        letterSpacingEm = shape.letterSpacingEm,
                        strokeWidthScale = shape.strokeWidthScale,
                        shadowAngleDeg = shape.shadowAngleDeg,
                        shadowDistanceScale = shape.shadowDistanceScale,
                        shadowBlurScale = shape.shadowBlurScale,
                        shadowOpacity = shape.shadowOpacity,
                        glowColorArgb = palette.glow,
                        glowBlurScale = shape.glowBlurScale,
                        bgPaddingScale = shape.paddingScale,
                        bgCornerRadiusScale = shape.cornerScale,
                        bgOpacity = shape.bgOpacity,
                        rotationDeg = shape.rotationDeg,
                        animationType = motion.intro,
                        animationDurationMs = motion.introMs,
                        outroAnimationType = motion.outro,
                        outroAnimationDurationMs = motion.outroMs,
                        displayDurationMs = spec.displayMs
                    )
                    v++
                }
            }
        }
        return out
    }

    const val VARIANTS_PER_MESSAGE = 3

    /** Built lazily on first browse so app startup never pays for it. */
    val templates: List<BannerTemplate> by lazy { build() }

    fun byCategory(category: BannerCategory): List<BannerTemplate> =
        templates.filter { it.category == category }

    fun counts(): Map<BannerCategory, Int> =
        templates.groupingBy { it.category }.eachCount()

    fun find(id: String?): BannerTemplate? = templates.firstOrNull { it.id == id }

    fun search(query: String): List<BannerTemplate> {
        val tokens = query.trim().lowercase(Locale.ROOT)
            .split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return templates
        return templates.filter { t ->
            val haystack = "${t.name} ${t.category.label} ${t.description} ${t.defaultText}"
                .lowercase(Locale.ROOT)
            tokens.all { it in haystack }
        }
    }
}
