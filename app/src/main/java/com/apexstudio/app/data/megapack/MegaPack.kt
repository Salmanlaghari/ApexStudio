package com.apexstudio.app.data.megapack

import kotlin.random.Random

/**
 * Mega Pack v1 — ApexStudio's ORIGINAL preset catalogue (Beyond-Nova
 * Phase 1). Category structure follows what video editors expect from
 * a preset library (shakes / transitions / effects / colour grades /
 * text styles / frames), but every name, value and keyframe pattern
 * below is authored for ApexStudio and rendered by ApexStudio's own
 * engines. Nothing is copied from any other app's preset library.
 *
 * Every entry is REAL: shakes generate transform keyframes, CCs carry
 * grade deltas, effects reference shipping `FxPreset` shaders,
 * transitions reference shipping `TransitionLibrary` entries, texts
 * reference `TextStyleGallery` styles and frames reference
 * `VideoCropPreset` windows. There are no placeholder entries.
 */
object MegaPack {

    // ---------- keyframe helpers ----------

    private fun kf(
        t: Long, x: Float = 0f, y: Float = 0f, s: Float = 1f,
        r: Float = 0f, o: Float = 1f, c: String = "LINEAR"
    ) = MegaKeyframe(t, x, y, s, r, o, c)

    /**
     * Deterministic decaying-oscillation shake. [seed] makes each named
     * shake reproducible; the envelope decays by [decay] per step and
     * the track always starts and ends at rest (0,0 / scale 1).
     */
    private fun shakeKeys(
        durationMs: Long,
        steps: Int,
        ampX: Float,
        ampY: Float,
        decay: Float,
        seed: Int,
        scalePulse: Float = 0f,
        rotAmp: Float = 0f,
        curve: String = "LINEAR"
    ): List<MegaKeyframe> {
        val rnd = Random(seed)
        val out = mutableListOf(kf(0L))
        var env = 1f
        for (i in 1 until steps) {
            val t = durationMs * i / steps
            val sign = if (i % 2 == 0) 1f else -1f
            val jx = (0.6f + rnd.nextFloat() * 0.4f)
            val jy = (0.6f + rnd.nextFloat() * 0.4f)
            out += kf(
                t,
                x = ampX * env * sign * jx,
                y = ampY * env * -sign * jy,
                s = 1f + scalePulse * env * sign,
                r = rotAmp * env * sign,
                c = curve
            )
            env *= decay
        }
        out += kf(durationMs)
        return out
    }

    // ---------- SHAKES (12) ----------

    private val shakes: List<MegaPreset> = listOf(
        MegaPreset(
            id = "shk_quake_vertical", name = "Quake Vertical", category = MegaCategory.SHAKES,
            description = "Hard vertical tremor that settles — impacts, drops, bass hits.",
            durationMs = 900, keyframes = shakeKeys(900, 10, 0.012f, 0.09f, 0.80f, seed = 11)
        ),
        MegaPreset(
            id = "shk_quake_horizontal", name = "Quake Horizontal", category = MegaCategory.SHAKES,
            description = "Side-to-side quake with a fast decay.",
            durationMs = 900, keyframes = shakeKeys(900, 10, 0.09f, 0.012f, 0.80f, seed = 23)
        ),
        MegaPreset(
            id = "shk_impact_hit", name = "Impact Hit", category = MegaCategory.SHAKES,
            description = "One heavy jolt and a springy settle. For cuts on the beat.",
            durationMs = 600, keyframes = listOf(
                kf(0),
                kf(60, x = 0.14f, y = 0.10f, s = 1.05f, c = "OVERSHOOT"),
                kf(150, x = -0.055f, y = -0.04f, c = "OVERSHOOT"),
                kf(280, x = 0.022f, y = 0.014f, c = "OVERSHOOT"),
                kf(430, x = -0.007f, y = -0.005f),
                kf(600)
            )
        ),
        MegaPreset(
            id = "shk_zoom_quake", name = "Zoom Quake", category = MegaCategory.SHAKES,
            description = "Punchy scale pulsing with a light positional tremor.",
            durationMs = 800, keyframes = shakeKeys(800, 8, 0.02f, 0.02f, 0.78f, seed = 37, scalePulse = 0.12f)
        ),
        MegaPreset(
            id = "shk_handheld_drift", name = "Handheld Drift", category = MegaCategory.SHAKES,
            description = "Slow, low wandering drift — instant hand-shot feel on locked footage.",
            durationMs = 2400, keyframes = shakeKeys(2400, 6, 0.016f, 0.02f, 1.0f, seed = 41, curve = "EASE_IN_OUT")
        ),
        MegaPreset(
            id = "shk_bass_tremor", name = "Bass Tremor", category = MegaCategory.SHAKES,
            description = "High-frequency, low-amplitude vibration for music hits.",
            durationMs = 1000, keyframes = shakeKeys(1000, 22, 0.012f, 0.012f, 0.96f, seed = 53)
        ),
        MegaPreset(
            id = "shk_glitch_jitter", name = "Glitch Jitter", category = MegaCategory.SHAKES,
            description = "Sharp digital jumps with a hint of roll — pairs with glitch FX.",
            durationMs = 700, keyframes = shakeKeys(700, 14, 0.05f, 0.035f, 0.88f, seed = 67, rotAmp = 1.6f)
        ),
        MegaPreset(
            id = "shk_rolling_shake", name = "Rolling Shake", category = MegaCategory.SHAKES,
            description = "Rocking rotation like a boat deck or a wobbling rig.",
            durationMs = 1000, keyframes = shakeKeys(1000, 8, 0.03f, 0.01f, 0.82f, seed = 71, rotAmp = 4f, curve = "EASE_IN_OUT")
        ),
        MegaPreset(
            id = "shk_aftershock", name = "Aftershock", category = MegaCategory.SHAKES,
            description = "A big first hit followed by long decaying ripples.",
            durationMs = 1400, keyframes = shakeKeys(1400, 12, 0.12f, 0.10f, 0.66f, seed = 83)
        ),
        MegaPreset(
            id = "shk_micro_tremble", name = "Micro Tremble", category = MegaCategory.SHAKES,
            description = "Barely-there nervous tremble for tension close-ups.",
            durationMs = 800, keyframes = shakeKeys(800, 26, 0.006f, 0.006f, 0.98f, seed = 97)
        ),
        MegaPreset(
            id = "shk_side_swipe", name = "Side Swipe Shake", category = MegaCategory.SHAKES,
            description = "Whip-style horizontal swings that die out — transition energy.",
            durationMs = 700, keyframes = listOf(
                kf(0),
                kf(90, x = 0.18f, c = "EASE_OUT"),
                kf(220, x = -0.12f, c = "EASE_OUT"),
                kf(360, x = 0.06f, c = "EASE_OUT"),
                kf(500, x = -0.02f),
                kf(700)
            )
        ),
        MegaPreset(
            id = "shk_pulse_pound", name = "Pulse Pound", category = MegaCategory.SHAKES,
            description = "Three scale thumps, shrinking each time — heartbeat emphasis.",
            durationMs = 900, keyframes = listOf(
                kf(0),
                kf(120, y = 0.012f, s = 1.18f, c = "OVERSHOOT"),
                kf(300, s = 1.0f, c = "EASE_OUT"),
                kf(420, y = 0.010f, s = 1.14f, c = "OVERSHOOT"),
                kf(600, s = 1.0f, c = "EASE_OUT"),
                kf(720, y = 0.008f, s = 1.08f, c = "OVERSHOOT"),
                kf(900)
            )
        )
    )

    // ---------- CCs / colour grades (12) ----------

    private fun grade(
        id: String, name: String, desc: String,
        b: Float = 0f, c: Float = 0f, s: Float = 0f,
        h: Float = 0f, shadows: Float = 0f, w: Float = 0f, tint: Float = 0f
    ) = MegaPreset(
        id = id, name = name, category = MegaCategory.CCS, description = desc,
        grade = MegaGrade(b, c, s, h, shadows, w, tint)
    )

    private val ccs: List<MegaPreset> = listOf(
        grade("cc_golden_hour", "Golden Hour Glow", "Warm lift with soft highlights for outdoor shots.",
            b = 0.06f, c = 0.05f, s = 0.15f, h = 0.10f, w = 0.35f),
        grade("cc_nordic_frost", "Nordic Frost", "Cool, pale and calm — winter and tech looks.",
            b = 0.03f, c = 0.08f, s = -0.18f, shadows = 0.08f, w = -0.30f, tint = 0.10f),
        grade("cc_noir", "Noir Contrast", "Hard contrast, drained colour, deep shadows.",
            c = 0.35f, s = -0.55f, h = -0.10f, shadows = -0.25f),
        grade("cc_pastel_air", "Pastel Air", "Bright, low-contrast softness for lifestyle clips.",
            b = 0.14f, c = -0.18f, s = -0.05f, h = 0.15f, shadows = 0.18f, w = 0.08f),
        grade("cc_crimson_dusk", "Crimson Dusk", "Warm red push for sunsets and drama.",
            b = 0.02f, c = 0.10f, s = 0.20f, w = 0.30f, tint = 0.22f),
        grade("cc_emerald_reel", "Emerald Reel", "Green-leaning filmic grade for nature footage.",
            c = 0.08f, s = 0.10f, shadows = 0.06f, w = -0.05f, tint = -0.28f),
        grade("cc_vintage_fade", "Vintage Fade", "Lifted shadows and muted colour, retro home-video soul.",
            b = 0.05f, c = -0.22f, s = -0.28f, h = -0.05f, shadows = 0.30f, w = 0.18f),
        grade("cc_midnight_teal", "Midnight Teal", "Teal shadows with warm skin kept intact.",
            b = -0.03f, c = 0.16f, s = 0.05f, shadows = -0.12f, w = -0.12f, tint = -0.18f),
        grade("cc_honey_milk", "Honey Milk", "Creamy warm softness for food and family clips.",
            b = 0.10f, c = -0.08f, s = 0.08f, h = 0.12f, shadows = 0.10f, w = 0.22f),
        grade("cc_mono_slate", "Mono Slate", "Full black-and-white with a graphite contrast curve.",
            c = 0.22f, s = -1.0f, h = 0.05f, shadows = -0.08f),
        grade("cc_sunset_ember", "Sunset Ember", "Strong warmth and saturation for golden endings.",
            b = 0.04f, c = 0.06f, s = 0.32f, h = 0.08f, w = 0.45f, tint = 0.08f),
        grade("cc_clinic_clean", "Clinic Clean", "Neutral bright clean-up for product and tutorial video.",
            b = 0.08f, c = 0.10f, s = -0.02f, h = 0.06f, shadows = 0.04f)
    )

    // ---------- EFFECTS (12 one-tap combos) ----------

    private fun fx(id: String, name: String, desc: String, fxId: String, intensity: Float, anim: String? = null) =
        MegaPreset(
            id = id, name = name, category = MegaCategory.EFFECTS, description = desc,
            fxId = fxId, fxIntensity = intensity, filterAnimationId = anim
        )

    private val effects: List<MegaPreset> = listOf(
        fx("fxp_dream_glow", "Dream Glow Combo", "Bloom wash that breathes with a slow filter pulse.", "bloom", 0.9f, "pulse"),
        fx("fxp_rgb_slice", "RGB Slice Hit", "Hard RGB displacement glitch at full strength.", "glitch_rgb_displace", 1.0f),
        fx("fxp_vignette_mood", "Soft Vignette Mood", "Gentle vignette with a slow fade-in of the grade.", "vignette", 0.8f, "fade_in"),
        fx("fxp_retro_tape", "Retro Tape", "VHS tracking, noise and colour bleed in one tap.", "vhs", 0.85f),
        fx("fxp_neon_edge", "Neon Edge Pop", "Glowing edge lines over the untouched image.", "edge_neon", 0.9f),
        fx("fxp_prism_dream", "Prism Dream", "Crystal colour splitting for dreamy B-roll.", "prism", 0.8f),
        fx("fxp_ghost_echo", "Ghost Trail Echo", "Motion ghosting that smears fast movement.", "ghosting", 0.85f),
        fx("fxp_halation", "Halation Glow", "Film halation bloom around bright highlights.", "halation", 0.9f),
        fx("fxp_thermal_scan", "Thermal Scan", "Heat-map false colour, full intensity.", "thermal_vision", 1.0f),
        fx("fxp_comic_dots", "Comic Pop Dots", "Halftone comic dots for playful edits.", "comic_dots", 0.85f),
        fx("fxp_zoom_rush", "Zoom Blur Rush", "Radial zoom blur that ramps up over the clip.", "zoom_blur", 0.9f, "ramp_up"),
        fx("fxp_sparkle_dust", "Sparkle Dust", "Fine sparkle overlay for celebrations and beauty shots.", "sparkle", 0.8f)
    )

    // ---------- TRANSITIONS (12) ----------

    private fun tr(id: String, name: String, desc: String, transitionId: String, dur: Long) =
        MegaPreset(
            id = id, name = name, category = MegaCategory.TRANSITIONS, description = desc,
            transitionId = transitionId, transitionDurationMs = dur
        )

    private val transitions: List<MegaPreset> = listOf(
        tr("trn_silk_dissolve", "Silk Dissolve", "Long, smooth cross dissolve for gentle cuts.", "cross_dissolve", 700),
        tr("trn_fade_noir", "Fade Noir", "Slow dip through black — chapter breaks.", "fade_black", 600),
        tr("trn_flash_white", "Flash White", "Snappy flash through white for beat cuts.", "fade_white", 350),
        tr("trn_whip_blur", "Whip Blur", "Fast zoom-blur whip between shots.", "zoom_blur", 280),
        tr("trn_clock_sweep", "Clock Sweep", "Radial clock wipe, playful and graphic.", "clock_wipe", 800),
        tr("trn_glitch_cut", "Glitch Cut", "Digital tear across the cut point.", "glitch", 400),
        tr("trn_light_leak", "Light Leak Blend", "Warm leak that melts one shot into the next.", "light_leak", 900),
        tr("trn_doorway", "Doorway Pass", "Door-open reveal for entrances.", "doorway", 700),
        tr("trn_pixel_melt", "Pixel Melt", "Blocky pixel dissolve, retro-game energy.", "pixelize", 600),
        tr("trn_warp_bend", "Warp Bend", "Liquid warp bend across the boundary.", "crosswarp", 550),
        tr("trn_wipe_clean", "Wipe Clean", "Crisp rightward wipe for tidy edits.", "wipe_right", 450),
        tr("trn_slide_push", "Slide Push Up", "Incoming shot pushes the old one up.", "slide_up", 450)
    )

    // ---------- TEXTS (8, styles ship in TextStyleGallery) ----------

    private fun txt(id: String, name: String, desc: String, styleId: String) =
        MegaPreset(
            id = id, name = name, category = MegaCategory.TEXTS, description = desc,
            textStyleId = styleId
        )

    private val texts: List<MegaPreset> = listOf(
        txt("txt_midnight_neon", "Midnight Neon", "Electric cyan glow on a dark outline.", "style_midnight_neon"),
        txt("txt_paper_cut", "Paper Cut", "Handwritten warmth with a soft paper shadow.", "style_paper_cut"),
        txt("txt_brutalist", "Brutalist Block", "Heavy block letters, hard offset shadow.", "style_brutalist"),
        txt("txt_soft_serif", "Soft Serif", "Quiet italic serif for calm, premium titles.", "style_soft_serif"),
        txt("txt_cyber_mono", "Cyber Mono", "Neon pink techno lettering.", "style_cyber_mono"),
        txt("txt_golden_script", "Golden Script", "Flowing gold script for celebrations.", "style_golden_script"),
        txt("txt_ice_block", "Ice Block", "Frozen blue gradient with a crisp white stroke.", "style_ice_block"),
        txt("txt_candy_bold", "Candy Bold", "Chunky candy letters on a pink pill.", "style_candy_bold")
    )

    // ---------- FRAMES (8 aspect frames) ----------

    private fun frm(id: String, name: String, desc: String, frameId: String) =
        MegaPreset(
            id = id, name = name, category = MegaCategory.FRAMES, description = desc,
            framePresetId = frameId
        )

    private val frames: List<MegaPreset> = listOf(
        frm("frm_reel", "Reel Frame 9:16", "Full-height vertical frame for Shorts and Reels.", "9:16"),
        frm("frm_post", "Post Frame 4:5", "Feed-friendly portrait frame.", "4:5"),
        frm("frm_square", "Square Frame 1:1", "Balanced square frame for posts.", "1:1"),
        frm("frm_cinema", "Cinema Frame 16:9", "Wide cinematic frame.", "16:9"),
        frm("frm_classic", "Classic Frame 4:3", "Old-TV classic frame.", "4:3"),
        frm("frm_portrait", "Portrait Frame 3:4", "Soft portrait frame.", "3:4"),
        frm("frm_album", "Album Frame 5:4", "Photo-album landscape frame.", "5:4"),
        frm("frm_story", "Story Frame 2:3", "Photo-story portrait frame.", "2:3")
    )

    // ---------- catalogue ----------

    val presets: List<MegaPreset> = shakes + ccs + effects + transitions + texts + frames

    fun byCategory(category: MegaCategory): List<MegaPreset> = presets.filter { it.category == category }

    fun counts(): Map<MegaCategory, Int> = MegaCategory.entries.associateWith { byCategory(it).size }

    fun byId(id: String?): MegaPreset? = presets.firstOrNull { it.id == id }

    fun search(query: String): List<MegaPreset> {
        val q = query.trim().lowercase(java.util.Locale.ROOT)
        if (q.isEmpty()) return presets
        return presets.filter {
            it.name.lowercase(java.util.Locale.ROOT).contains(q) ||
                it.description.lowercase(java.util.Locale.ROOT).contains(q) ||
                it.category.label.lowercase(java.util.Locale.ROOT).contains(q)
        }
    }
}
