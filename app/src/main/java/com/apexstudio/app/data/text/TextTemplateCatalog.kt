package com.apexstudio.app.data.text

import com.apexstudio.app.domain.model.TextOverlay

enum class TextPackKind {
    TEMPLATE,
    INTRO,
    OUTRO
}

/**
 * Ready-made multi-line text composition pairing bundled font keys,
 * gradients, glow, spacing, placement, window duration, and verified
 * [TextAnimEngine] intro/outro animation IDs.
 */
data class TextTemplateItem(
    val id: String,
    val name: String,
    val category: String,
    val kind: TextPackKind,
    val defaultText: String,
    val fontFamily: String,
    val colorArgb: Long,
    val gradientStartArgb: Long? = null,
    val gradientEndArgb: Long? = null,
    val bgArgb: Long? = null,
    val strokeColorArgb: Long? = null,
    val shadowColorArgb: Long? = null,
    val glowColorArgb: Long? = null,
    val glowBlurScale: Float = 1f,
    val isBold: Boolean = true,
    val isItalic: Boolean = false,
    val letterSpacingEm: Float = 0.04f,
    val sizeScale: Float = 1.0f,
    val textAlign: String = "CENTER",
    val x: Float = 0.5f,
    val y: Float = 0.5f,
    val introAnim: String = "FADE_IN",
    val outroAnim: String = "FADE_OUT",
    val introDurationMs: Long = 700L,
    val outroDurationMs: Long = 600L,
    val defaultDurationMs: Long = 3500L
) {
    fun toOverlay(
        id: String = java.util.UUID.randomUUID().toString(),
        startMs: Long = 0L,
        endMs: Long = Long.MAX_VALUE,
        keepText: String? = null
    ): TextOverlay = TextOverlay(
        id = id,
        text = keepText ?: defaultText,
        x = x,
        y = y,
        sizeScale = sizeScale,
        colorArgb = colorArgb,
        bgArgb = bgArgb,
        strokeColorArgb = strokeColorArgb,
        shadowColorArgb = shadowColorArgb,
        fontFamily = fontFamily,
        isBold = isBold,
        isItalic = isItalic,
        presetId = this.id,
        startMs = startMs,
        endMs = endMs,
        animationType = introAnim,
        animationDurationMs = introDurationMs,
        outroAnimationType = outroAnim,
        outroAnimationDurationMs = outroDurationMs,
        textAlign = textAlign,
        letterSpacingEm = letterSpacingEm,
        gradientStartArgb = gradientStartArgb,
        gradientEndArgb = gradientEndArgb,
        glowColorArgb = glowColorArgb,
        glowBlurScale = glowBlurScale
    )

    fun applyTo(existing: TextOverlay, preserveText: Boolean = false): TextOverlay = toOverlay(
        id = existing.id,
        startMs = existing.startMs,
        endMs = existing.endMs,
        keepText = if (preserveText && existing.text.isNotBlank()) existing.text else null
    )
}

/**
 * 220 Ready-Made Packs:
 *  - 100 Templates (Title, Lower Third, Quote, Social CTA, Chapter, Promo, Podcast, News, Fashion, Badge)
 *  - 60 Intros (Cinematic, YouTube, Reels, Vlog, Gaming, Minimal, Luxury, Tech, Podcast, Travel)
 *  - 60 Outros (Subscribe, Thanks, Social, Next Video, Credits, End Screen, Cinematic, Minimal, Promo, Gaming)
 *
 * Combined with [TextPresetEngine] (360) = **580 curated text items**.
 */
object TextTemplateCatalog {

    val templateCategories = listOf(
        "Title", "Lower Third", "Quote", "Social CTA", "Chapter",
        "Promo", "Podcast", "News", "Fashion", "Badge"
    )

    val introCategories = listOf(
        "Cinematic", "YouTube", "Reels", "Vlog", "Gaming",
        "Minimal", "Luxury", "Tech", "Podcast", "Travel"
    )

    val outroCategories = listOf(
        "Subscribe", "Thanks", "Social", "Next Video", "Credits",
        "End Screen", "Cinematic", "Minimal", "Promo", "Gaming"
    )

    private data class Look(
        val label: String,
        val font: String,
        val fg: Long,
        val gradEnd: Long?,
        val bg: Long?,
        val glow: Long?,
        val intro: String,
        val outro: String
    )

    private val studioLooks = listOf(
        Look("Gold Luxe", "cinzel", 0xFFFFE57FL, 0xFFC58B16L, 0xBB140F02L, 0x88FFB300L, "FADE_IN", "FADE_OUT"),
        Look("Neon Cyber", "orbitron", 0xFF7DFFFFL, 0xFF00B0FFL, 0xCC04121EL, 0xFF00E5FFL, "GLITCH_IN", "BLUR_OUT"),
        Look("Creator Pop", "poppins", 0xFFFFFFFFL, 0xFFFFE600L, 0xDD111827L, 0x6600E5FFL, "POP_SPRING", "SHRINK"),
        Look("Sunset Vibe", "bebas", 0xFFFFD180L, 0xFFFF007FL, 0xCC1C0514L, 0x88FF4081L, "SLIDE_BOUNCE", "SLIDE_DOWN"),
        Look("Clean Slate", "inter", 0xFFF8FAFCL, 0xFF94A3B8L, 0xAA0F172AL, null, "BLUR_IN", "BLUR_OUT"),
        Look("Emerald Pro", "montserrat", 0xFFA7FFEBL, 0xFF00C853L, 0xCC031A10L, 0x8800E676L, "SLIDE_LEFT", "SLIDE_LEFT_OUT")
    )

    private val templateSeeds: Map<String, List<Triple<String, String, Float>>> = mapOf(
        "Title" to listOf(
            Triple("Blockbuster", "THE\nAWAKENING", 0.50f),
            Triple("Heroic", "RISE OF\nLEGENDS", 0.48f),
            Triple("Minimalist", "NEW HORIZON", 0.50f),
            Triple("Editorial", "INSIDE THE\nMOMENT", 0.46f),
            Triple("Impact", "WATCH THIS\nFIRST", 0.44f),
            Triple("Documentary", "UNTOLD\nSTORIES", 0.50f),
            Triple("Vibe", "MIDNIGHT\nENERGY", 0.50f),
            Triple("Spotlight", "MAIN EVENT\n2026", 0.48f),
            Triple("Signature", "MADE TO\nINSPIRE", 0.50f),
            Triple("Focus", "BEYOND\nLIMITS", 0.50f)
        ),
        "Lower Third" to listOf(
            Triple("Host Name", "ALEX CARTER\nHost & Creator", 0.80f),
            Triple("Guest Tag", "DR. MAYA LIN\nLead Scientist", 0.80f),
            Triple("Location", "TOKYO, JAPAN\nShibuya Crossing", 0.82f),
            Triple("Timestamp", "DAY 03\nMorning Session", 0.80f),
            Triple("Expert", "OMAR FAROOQ\nCreative Director", 0.80f),
            Triple("Handle", "@APEXSTUDIO\nDaily Edits", 0.82f),
            Triple("Pro Tip", "PRO TIP\nUse Keyframes Here", 0.78f),
            Triple("Artist", "NOW PLAYING\nNeon Horizon", 0.82f),
            Triple("Speaker", "SARA AHMED\nProduct Lead", 0.80f),
            Triple("Credits", "FILMED BY\nStudio Collective", 0.82f)
        ),
        "Quote" to listOf(
            Triple("Create", "\"Create what you\nwish existed.\"", 0.50f),
            Triple("Focus", "\"Small steps\nevery single day.\"", 0.50f),
            Triple("Bold", "\"Dream big.\nEdit sharper.\"", 0.50f),
            Triple("Calm", "\"Let the story\nbreathe.\"", 0.50f),
            Triple("Hustle", "\"Consistency beats\ntalent.\"", 0.50f),
            Triple("Craft", "\"Details make\nthe masterpiece.\"", 0.50f),
            Triple("Vision", "\"See it before\nit happens.\"", 0.50f),
            Triple("Courage", "\"Start before\nyou feel ready.\"", 0.50f),
            Triple("Journey", "\"Every frame\ntells a story.\"", 0.50f),
            Triple("Peak", "\"Build your\nown momentum.\"", 0.50f)
        ),
        "Social CTA" to listOf(
            Triple("Like", "TAP LIKE\nIF YOU AGREE", 0.76f),
            Triple("Comment", "COMMENT\nYOUR THOUGHTS", 0.76f),
            Triple("Share", "SHARE WITH\nA FRIEND", 0.76f),
            Triple("Save", "SAVE THIS\nFOR LATER", 0.76f),
            Triple("Follow", "FOLLOW FOR\nDAILY TIPS", 0.74f),
            Triple("Link", "LINK IN BIO\nCheck It Out", 0.78f),
            Triple("Bell", "TURN ON\nNOTIFICATIONS", 0.76f),
            Triple("Poll", "TEAM A OR B?\nVote Below", 0.76f),
            Triple("DM", "DM \"START\"\nFor The Guide", 0.76f),
            Triple("Part 2", "FOLLOW FOR\nPART 02", 0.76f)
        ),
        "Chapter" to listOf(
            Triple("Ch 01", "CHAPTER 01\nThe Beginning", 0.45f),
            Triple("Ch 02", "CHAPTER 02\nThe Setup", 0.45f),
            Triple("Ch 03", "CHAPTER 03\nThe Process", 0.45f),
            Triple("Ch 04", "CHAPTER 04\nThe Challenge", 0.45f),
            Triple("Ch 05", "CHAPTER 05\nThe Result", 0.45f),
            Triple("Act I", "ACT I\nFirst Spark", 0.48f),
            Triple("Act II", "ACT II\nTurning Point", 0.48f),
            Triple("Act III", "ACT III\nFinal Reveal", 0.48f),
            Triple("Step", "STEP 01\nPlan Your Shot", 0.30f),
            Triple("Bonus", "BONUS\nSecret Hack", 0.45f)
        ),
        "Promo" to listOf(
            Triple("Sale", "MEGA SALE\n50% OFF TODAY", 0.50f),
            Triple("New Drop", "NEW DROP\nAvailable Now", 0.48f),
            Triple("Limited", "LIMITED TIME\nEnds Midnight", 0.48f),
            Triple("Launch", "LAUNCH DAY\nOrder Early", 0.50f),
            Triple("Flash", "FLASH DEAL\n24 Hours Only", 0.50f),
            Triple("Free", "FREE BONUS\nIncluded Inside", 0.50f),
            Triple("VIP", "VIP ACCESS\nJoin Waitlist", 0.50f),
            Triple("Bundle", "PRO BUNDLE\nSave More", 0.50f),
            Triple("Coupon", "CODE: APEX20\nAt Checkout", 0.72f),
            Triple("Shop", "SHOP NOW\nTap Below", 0.76f)
        ),
        "Podcast" to listOf(
            Triple("Episode", "EPISODE 42\nCreator Mindset", 0.50f),
            Triple("Clip", "BEST CLIP\nMust Hear", 0.24f),
            Triple("Question", "Q&A\nHow To Grow?", 0.48f),
            Triple("Guest", "SPECIAL GUEST\nLive Conversation", 0.78f),
            Triple("Mic Check", "THE PODCAST\nUnfiltered Talk", 0.50f),
            Triple("Takeaway", "KEY INSIGHT\nListen Closely", 0.76f),
            Triple("Soundbite", "FULL EPISODE\nOut Now", 0.78f),
            Triple("Topic", "TODAY'S TOPIC\nCreative Flow", 0.26f),
            Triple("Host", "WITH YOUR HOST\nWeekly Show", 0.80f),
            Triple("Series", "AUDIO SERIES\nSeason 02", 0.48f)
        ),
        "News" to listOf(
            Triple("Breaking", "BREAKING NEWS\nLive Update", 0.80f),
            Triple("Live", "● LIVE\nOn The Scene", 0.18f),
            Triple("Flash", "JUST IN\nMajor Announcement", 0.80f),
            Triple("Exclusive", "EXCLUSIVE\nFirst Look", 0.20f),
            Triple("Market", "MARKET WATCH\nDaily Brief", 0.82f),
            Triple("Weather", "FORECAST\nClear Skies Ahead", 0.80f),
            Triple("Sports", "FINAL SCORE\nMatch Highlights", 0.80f),
            Triple("Tech", "TECH REPORT\nNext-Gen Release", 0.80f),
            Triple("Headline", "TOP STORY\nToday's Brief", 0.78f),
            Triple("Update", "UPDATE\nFull Coverage", 0.82f)
        ),
        "Fashion" to listOf(
            Triple("Collection", "FALL / WINTER\nLookbook", 0.50f),
            Triple("Editorial", "VOGUE EDITION\nNew Season", 0.50f),
            Triple("Minimal", "TIMELESS\nSILHOUETTE", 0.50f),
            Triple("Runway", "PARIS RUNWAY\nBackstage", 0.48f),
            Triple("Atelier", "ATELIER NOIR\nCapsule 01", 0.50f),
            Triple("Luxury", "CRAFTED IN\nPURE SILK", 0.50f),
            Triple("Street", "STREETWEAR\nDrop 04", 0.48f),
            Triple("Style", "OUTFIT OF\nTHE DAY", 0.76f),
            Triple("Beauty", "GLOW ROUTINE\nMorning Edit", 0.76f),
            Triple("Essence", "MODERN\nELEGANCE", 0.50f)
        ),
        "Badge" to listOf(
            Triple("New", "★ NEW", 0.18f),
            Triple("Trending", "TRENDING #1", 0.18f),
            Triple("Pro", "PRO EDIT", 0.18f),
            Triple("4K", "4K • 60FPS", 0.18f),
            Triple("Verified", "✓ FEATURED", 0.18f),
            Triple("Hot", "HOT PICK", 0.18f),
            Triple("Original", "ORIGINAL", 0.18f),
            Triple("Tutorial", "TUTORIAL", 0.18f),
            Triple("Behind", "BTS CLIP", 0.18f),
            Triple("Top", "TOP RATED", 0.18f)
        )
    )

    val templates: List<TextTemplateItem> by lazy {
        buildList {
            templateCategories.forEachIndexed { catIdx, cat ->
                val seeds = templateSeeds[cat].orEmpty()
                seeds.forEachIndexed { sIdx, (label, copy, yPos) ->
                    val look = studioLooks[(catIdx + sIdx) % studioLooks.size]
                    add(
                        TextTemplateItem(
                            id = "tpl_${catIdx}_$sIdx",
                            name = "$label • ${look.label}",
                            category = cat,
                            kind = TextPackKind.TEMPLATE,
                            defaultText = copy,
                            fontFamily = look.font,
                            colorArgb = look.fg,
                            gradientStartArgb = look.fg.takeIf { look.gradEnd != null },
                            gradientEndArgb = look.gradEnd,
                            bgArgb = look.bg,
                            shadowColorArgb = if (look.glow == null) 0xAA000000L else null,
                            glowColorArgb = look.glow,
                            isBold = true,
                            letterSpacingEm = if (cat == "Fashion" || cat == "Chapter") 0.14f else 0.04f,
                            sizeScale = if (cat == "Badge") 0.78f else if (cat == "Lower Third") 0.86f else 1.04f,
                            textAlign = if (cat == "Lower Third") "LEFT" else "CENTER",
                            x = if (cat == "Lower Third") 0.12f else 0.5f,
                            y = yPos,
                            introAnim = look.intro,
                            outroAnim = look.outro,
                            introDurationMs = 700L,
                            outroDurationMs = 550L,
                            defaultDurationMs = 3500L
                        )
                    )
                }
            }
        }
    }

    val intros: List<TextTemplateItem> by lazy {
        val copies = listOf(
            "PRESENTING\nA NEW STORY",
            "WELCOME BACK\nTO THE CHANNEL",
            "START HERE\nWATCH TILL END",
            "A FILM BY\nYOUR STUDIO",
            "SEASON 01\nEPISODE 01",
            "LET'S BEGIN"
        )
        buildList {
            introCategories.forEachIndexed { cIdx, cat ->
                copies.forEachIndexed { iIdx, copy ->
                    val look = studioLooks[(cIdx + iIdx) % studioLooks.size]
                    val introFont = when (cat) {
                        "Cinematic" -> "cinzel"
                        "YouTube" -> "anton"
                        "Reels" -> "poppins"
                        "Vlog" -> "pacifico"
                        "Gaming" -> "russoone"
                        "Minimal" -> "inter"
                        "Luxury" -> "playfairdisplay"
                        "Tech" -> "orbitron"
                        "Podcast" -> "montserrat"
                        else -> "bebas"
                    }
                    val introAnim = when (cat) {
                        "Cinematic" -> "FADE_IN"
                        "YouTube" -> "ZOOM_IN"
                        "Reels" -> "POP_SPRING"
                        "Vlog" -> "SLIDE_BOUNCE"
                        "Gaming" -> "GLITCH_IN"
                        "Minimal" -> "BLUR_IN"
                        "Luxury" -> "WAVE_IN"
                        "Tech" -> "TYPEWRITER"
                        "Podcast" -> "SLIDE_RIGHT"
                        else -> "SLIDE_UP"
                    }
                    add(
                        TextTemplateItem(
                            id = "intro_${cIdx}_$iIdx",
                            name = "$cat Intro ${iIdx + 1}",
                            category = cat,
                            kind = TextPackKind.INTRO,
                            defaultText = if (iIdx == 0) "${cat.uppercase()}\nOPENING" else copy,
                            fontFamily = introFont,
                            colorArgb = look.fg,
                            gradientStartArgb = look.fg.takeIf { look.gradEnd != null },
                            gradientEndArgb = look.gradEnd,
                            bgArgb = if (iIdx % 2 == 1) look.bg else null,
                            glowColorArgb = look.glow,
                            isBold = true,
                            letterSpacingEm = if (cat == "Cinematic" || cat == "Luxury") 0.16f else 0.05f,
                            sizeScale = 1.12f,
                            x = 0.5f,
                            y = 0.48f,
                            introAnim = introAnim,
                            outroAnim = "FADE_OUT",
                            introDurationMs = 900L,
                            outroDurationMs = 600L,
                            defaultDurationMs = 3200L
                        )
                    )
                }
            }
        }
    }

    val outros: List<TextTemplateItem> by lazy {
        val copies = listOf(
            "THANKS FOR\nWATCHING!",
            "SUBSCRIBE\nFOR MORE",
            "FOLLOW US\n@APEXSTUDIO",
            "WATCH NEXT\nCLICK BELOW",
            "TO BE\nCONTINUED...",
            "SEE YOU\nNEXT TIME"
        )
        buildList {
            outroCategories.forEachIndexed { cIdx, cat ->
                copies.forEachIndexed { oIdx, copy ->
                    val look = studioLooks[(cIdx + oIdx + 2) % studioLooks.size]
                    val outroFont = when (cat) {
                        "Subscribe" -> "anton"
                        "Thanks" -> "dancingscript"
                        "Social" -> "poppins"
                        "Next Video" -> "bebas"
                        "Credits" -> "cinzel"
                        "End Screen" -> "montserrat"
                        "Cinematic" -> "playfairdisplay"
                        "Minimal" -> "inter"
                        "Promo" -> "archivoblack"
                        else -> "orbitron"
                    }
                    val exitAnim = when (cat) {
                        "Subscribe" -> "SHRINK"
                        "Thanks" -> "BLUR_OUT"
                        "Social" -> "SLIDE_DOWN"
                        "Next Video" -> "ZOOM_OUT"
                        "Credits" -> "FADE_OUT"
                        "Gaming" -> "SLIDE_LEFT_OUT"
                        else -> "FADE_OUT"
                    }
                    add(
                        TextTemplateItem(
                            id = "outro_${cIdx}_$oIdx",
                            name = "$cat Outro ${oIdx + 1}",
                            category = cat,
                            kind = TextPackKind.OUTRO,
                            defaultText = if (oIdx == 0 && cat == "Credits") "DIRECTED & EDITED\nBY APEXSTUDIO" else copy,
                            fontFamily = outroFont,
                            colorArgb = look.fg,
                            gradientStartArgb = look.fg.takeIf { look.gradEnd != null },
                            gradientEndArgb = look.gradEnd,
                            bgArgb = if (oIdx % 2 == 0) look.bg else null,
                            glowColorArgb = look.glow,
                            isBold = true,
                            letterSpacingEm = if (cat == "Credits" || cat == "Cinematic") 0.14f else 0.04f,
                            sizeScale = 1.08f,
                            x = 0.5f,
                            y = 0.50f,
                            introAnim = "POP_SPRING",
                            outroAnim = exitAnim,
                            introDurationMs = 700L,
                            outroDurationMs = 800L,
                            defaultDurationMs = 3600L
                        )
                    )
                }
            }
        }
    }

    val allPacks: List<TextTemplateItem> by lazy { templates + intros + outros }

    val totalLibraryCount: Int
        get() = TextPresetEngine.presets.size + allPacks.size

    fun getTemplates(category: String): List<TextTemplateItem> =
        if (category.equals("All", true)) templates else templates.filter { it.category.equals(category, true) }

    fun getIntros(category: String): List<TextTemplateItem> =
        if (category.equals("All", true)) intros else intros.filter { it.category.equals(category, true) }

    fun getOutros(category: String): List<TextTemplateItem> =
        if (category.equals("All", true)) outros else outros.filter { it.category.equals(category, true) }
}
