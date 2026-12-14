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

    // ---------- SHAKES (44) ----------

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
            durationMs = 2400, keyframes = shakeKeys(2400, 6, 0.028f, 0.034f, 1.0f, seed = 41, curve = "EASE_IN_OUT")
        ),
        MegaPreset(
            id = "shk_bass_tremor", name = "Bass Tremor", category = MegaCategory.SHAKES,
            description = "High-frequency, low-amplitude vibration for music hits.",
            durationMs = 1000, keyframes = shakeKeys(1000, 22, 0.03f, 0.03f, 0.96f, seed = 53)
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
            durationMs = 800, keyframes = shakeKeys(800, 26, 0.028f, 0.028f, 0.98f, seed = 97)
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
        ),
        MegaPreset(
            id = "shk_quake_diagonal", name = "Quake Diagonal", category = MegaCategory.SHAKES,
            description = "Diagonal tremor that decays — collapsing scenery, shockwaves.",
            durationMs = 900, keyframes = shakeKeys(900, 10, 0.07f, 0.07f, 0.80f, seed = 101)
        ),
        MegaPreset(
            id = "shk_shiver_cold", name = "Cold Shiver", category = MegaCategory.SHAKES,
            description = "Fine, fast shivering that slowly fades — cold scenes, fear beats.",
            durationMs = 1200, keyframes = shakeKeys(1200, 30, 0.028f, 0.032f, 0.99f, seed = 103)
        ),
        MegaPreset(
            id = "shk_engine_idle", name = "Engine Idle", category = MegaCategory.SHAKES,
            description = "Steady low rumble like a motor ticking over.",
            durationMs = 1500, keyframes = shakeKeys(1500, 18, 0.022f, 0.028f, 0.94f, seed = 107, curve = "EASE_IN_OUT")
        ),
        MegaPreset(
            id = "shk_train_rumble", name = "Train Rumble", category = MegaCategory.SHAKES,
            description = "Rolling rhythmic rumble with a hint of sway.",
            durationMs = 2000, keyframes = shakeKeys(2000, 16, 0.02f, 0.03f, 0.97f, seed = 109, rotAmp = 0.8f)
        ),
        MegaPreset(
            id = "shk_boat_swell", name = "Boat Swell", category = MegaCategory.SHAKES,
            description = "Slow rolling swell — decks, docks and dream sequences.",
            durationMs = 2600, keyframes = shakeKeys(2600, 6, 0.03f, 0.015f, 0.85f, seed = 113, rotAmp = 5f, curve = "EASE_IN_OUT")
        ),
        MegaPreset(
            id = "shk_tilt_wobble", name = "Tilt Wobble", category = MegaCategory.SHAKES,
            description = "Wobbling tilt like a loose tripod head settling.",
            durationMs = 1100, keyframes = shakeKeys(1100, 8, 0.015f, 0.01f, 0.85f, seed = 127, rotAmp = 6f)
        ),
        MegaPreset(
            id = "shk_zoom_tremor", name = "Zoom Tremor", category = MegaCategory.SHAKES,
            description = "Nervous micro zoom pulsing under a light tremor.",
            durationMs = 900, keyframes = shakeKeys(900, 12, 0.018f, 0.018f, 0.90f, seed = 131, scalePulse = 0.06f)
        ),
        MegaPreset(
            id = "shk_camcorder", name = "Camcorder 90s", category = MegaCategory.SHAKES,
            description = "Loose home-video wander with soft roll.",
            durationMs = 2200, keyframes = shakeKeys(2200, 9, 0.025f, 0.03f, 0.93f, seed = 137, rotAmp = 1.2f, curve = "EASE_IN_OUT")
        ),
        MegaPreset(
            id = "shk_handheld_walk", name = "Handheld Walk", category = MegaCategory.SHAKES,
            description = "Walking bob — vertical rhythm over a gentle sway.",
            durationMs = 1800, keyframes = shakeKeys(1800, 7, 0.02f, 0.035f, 0.92f, seed = 139, curve = "EASE_IN_OUT")
        ),
        MegaPreset(
            id = "shk_handheld_run", name = "Handheld Run", category = MegaCategory.SHAKES,
            description = "Hard running bounce for chases and POV escapes.",
            durationMs = 1200, keyframes = shakeKeys(1200, 10, 0.035f, 0.055f, 0.94f, seed = 149)
        ),
        MegaPreset(
            id = "shk_earthquake_long", name = "Earthquake Long", category = MegaCategory.SHAKES,
            description = "Sustained heavy quake that takes its time dying out.",
            durationMs = 2400, keyframes = shakeKeys(2400, 16, 0.10f, 0.08f, 0.88f, seed = 151, rotAmp = 2f)
        ),
        MegaPreset(
            id = "shk_mini_aftershock", name = "Mini Aftershock", category = MegaCategory.SHAKES,
            description = "Short sharp ripple after a cut — a small echo of a big hit.",
            durationMs = 800, keyframes = shakeKeys(800, 8, 0.05f, 0.04f, 0.60f, seed = 157)
        ),
        MegaPreset(
            id = "shk_digital_tear", name = "Digital Tear", category = MegaCategory.SHAKES,
            description = "Stepped, held jumps — the frame tears sideways in slices.",
            durationMs = 500, keyframes = shakeKeys(500, 16, 0.07f, 0.02f, 0.85f, seed = 163, curve = "HOLD")
        ),
        MegaPreset(
            id = "shk_signal_loss", name = "Signal Loss", category = MegaCategory.SHAKES,
            description = "Broadcast-dropout jumps with a drunken roll.",
            durationMs = 900, keyframes = shakeKeys(900, 12, 0.04f, 0.06f, 0.90f, seed = 167, rotAmp = 1f, curve = "HOLD")
        ),
        MegaPreset(
            id = "shk_spin_shake", name = "Spin Shake", category = MegaCategory.SHAKES,
            description = "Rotational shake — dizzy spells and disorientation.",
            durationMs = 1000, keyframes = shakeKeys(1000, 10, 0.01f, 0.01f, 0.85f, seed = 173, rotAmp = 9f)
        ),
        MegaPreset(
            id = "shk_pendulum_sway", name = "Pendulum Sway", category = MegaCategory.SHAKES,
            description = "Wide slow swings like a hanging lamp.",
            durationMs = 2000, keyframes = shakeKeys(2000, 5, 0.05f, 0.005f, 0.90f, seed = 179, rotAmp = 3f, curve = "EASE_IN_OUT")
        ),
        MegaPreset(
            id = "shk_breathing_scale", name = "Breathing Scale", category = MegaCategory.SHAKES,
            description = "Pure slow scale breathing — no translation, just presence.",
            durationMs = 2400, keyframes = listOf(
                kf(0),
                kf(500, s = 1.045f, c = "EASE_IN_OUT"),
                kf(1000, s = 1.0f, c = "EASE_IN_OUT"),
                kf(1500, s = 1.04f, c = "EASE_IN_OUT"),
                kf(2000, s = 1.01f, c = "EASE_IN_OUT"),
                kf(2400)
            )
        ),
        MegaPreset(
            id = "shk_phone_buzz", name = "Phone Buzz", category = MegaCategory.SHAKES,
            description = "Tiny ultra-fast buzz, like a phone vibrating on a table.",
            durationMs = 700, keyframes = shakeKeys(700, 28, 0.026f, 0.03f, 0.97f, seed = 191)
        ),
        MegaPreset(
            id = "shk_rolling_thunder", name = "Rolling Thunder", category = MegaCategory.SHAKES,
            description = "Deep rolling rumble that builds and breaks.",
            durationMs = 1600, keyframes = shakeKeys(1600, 12, 0.06f, 0.045f, 0.83f, seed = 193, rotAmp = 1.5f)
        ),
        MegaPreset(
            id = "shk_jelly_wobble", name = "Jelly Wobble", category = MegaCategory.SHAKES,
            description = "Springy squash-and-stretch wobble for playful hits.",
            durationMs = 900, keyframes = shakeKeys(900, 8, 0.03f, 0.03f, 0.80f, seed = 197, scalePulse = -0.05f, curve = "SPRING")
        ),
        MegaPreset(
            id = "shk_tension_tremor", name = "Tension Tremor", category = MegaCategory.SHAKES,
            description = "Tight high-frequency tremor for held-breath moments.",
            durationMs = 1000, keyframes = shakeKeys(1000, 20, 0.028f, 0.032f, 0.95f, seed = 199)
        ),
        MegaPreset(
            id = "shk_slam_down", name = "Slam Down", category = MegaCategory.SHAKES,
            description = "Frame slams downward and springs back — titles, reveals.",
            durationMs = 500, keyframes = listOf(
                kf(0),
                kf(50, y = -0.16f, s = 1.06f, c = "OVERSHOOT"),
                kf(140, y = 0.03f, c = "OVERSHOOT"),
                kf(260, y = -0.01f),
                kf(500)
            )
        ),
        MegaPreset(
            id = "shk_slam_left", name = "Slam Left", category = MegaCategory.SHAKES,
            description = "Frame slams left with a springy settle.",
            durationMs = 500, keyframes = listOf(
                kf(0),
                kf(50, x = -0.16f, s = 1.05f, c = "OVERSHOOT"),
                kf(140, x = 0.03f, c = "OVERSHOOT"),
                kf(260, x = -0.01f),
                kf(500)
            )
        ),
        MegaPreset(
            id = "shk_slam_right", name = "Slam Right", category = MegaCategory.SHAKES,
            description = "Frame slams right with a springy settle.",
            durationMs = 500, keyframes = listOf(
                kf(0),
                kf(50, x = 0.16f, s = 1.05f, c = "OVERSHOOT"),
                kf(140, x = -0.03f, c = "OVERSHOOT"),
                kf(260, x = 0.01f),
                kf(500)
            )
        ),
        MegaPreset(
            id = "shk_bounce_drop", name = "Bounce Drop", category = MegaCategory.SHAKES,
            description = "Drops in and bounces twice, lower each time.",
            durationMs = 800, keyframes = listOf(
                kf(0),
                kf(150, y = 0.12f, c = "BOUNCE"),
                kf(300, y = 0.02f),
                kf(450, y = 0.06f, c = "BOUNCE"),
                kf(600, y = 0.01f),
                kf(800)
            )
        ),
        MegaPreset(
            id = "shk_elastic_rebound", name = "Elastic Rebound", category = MegaCategory.SHAKES,
            description = "Snaps sideways and rings like a rubber band.",
            durationMs = 900, keyframes = listOf(
                kf(0),
                kf(100, x = 0.10f, c = "ELASTIC"),
                kf(250, x = -0.06f, c = "ELASTIC"),
                kf(420, x = 0.03f, c = "ELASTIC"),
                kf(600, x = -0.012f),
                kf(900)
            )
        ),
        MegaPreset(
            id = "shk_stutter_steps", name = "Stutter Steps", category = MegaCategory.SHAKES,
            description = "Held jump-cut positions — stop-motion energy.",
            durationMs = 800, keyframes = listOf(
                kf(0),
                kf(120, x = 0.05f, y = 0.02f, c = "HOLD"),
                kf(240, x = -0.04f, y = -0.01f, c = "HOLD"),
                kf(360, x = 0.03f, c = "HOLD"),
                kf(480, x = -0.015f, c = "HOLD"),
                kf(600, x = 0.006f, c = "HOLD"),
                kf(800)
            )
        ),
        MegaPreset(
            id = "shk_double_heartbeat", name = "Double Heartbeat", category = MegaCategory.SHAKES,
            description = "Two quick scale thumps — lub-dub — then calm.",
            durationMs = 700, keyframes = listOf(
                kf(0),
                kf(80, s = 1.16f, c = "OVERSHOOT"),
                kf(200, s = 1.0f, c = "EASE_OUT"),
                kf(300, s = 1.11f, c = "OVERSHOOT"),
                kf(420, s = 1.0f, c = "EASE_OUT"),
                kf(700)
            )
        ),
        MegaPreset(
            id = "shk_whip_pan_left", name = "Whip Pan Left", category = MegaCategory.SHAKES,
            description = "Fast leftward whip with an overshoot settle.",
            durationMs = 450, keyframes = listOf(
                kf(0),
                kf(70, x = -0.22f, c = "EASE_IN"),
                kf(160, x = 0.05f, c = "EASE_OUT"),
                kf(280, x = -0.015f),
                kf(450)
            )
        ),
        MegaPreset(
            id = "shk_whip_pan_right", name = "Whip Pan Right", category = MegaCategory.SHAKES,
            description = "Fast rightward whip with an overshoot settle.",
            durationMs = 450, keyframes = listOf(
                kf(0),
                kf(70, x = 0.22f, c = "EASE_IN"),
                kf(160, x = -0.05f, c = "EASE_OUT"),
                kf(280, x = 0.015f),
                kf(450)
            )
        ),
        MegaPreset(
            id = "shk_punch_zoom", name = "Punch Zoom", category = MegaCategory.SHAKES,
            description = "Aggressive zoom punch that breathes back out.",
            durationMs = 550, keyframes = listOf(
                kf(0),
                kf(80, s = 1.22f, c = "OVERSHOOT"),
                kf(220, s = 1.05f, c = "EASE_OUT"),
                kf(380, s = 1.10f, c = "EASE_OUT"),
                kf(550)
            )
        ),
        MegaPreset(
            id = "shk_wave_roll", name = "Wave Roll", category = MegaCategory.SHAKES,
            description = "A slow figure-eight roll, like surf passing under a boat.",
            durationMs = 1500, keyframes = listOf(
                kf(0),
                kf(250, x = 0.04f, y = 0.03f, r = 2f, c = "EASE_IN_OUT"),
                kf(500, y = 0.05f, c = "EASE_IN_OUT"),
                kf(750, x = -0.04f, y = 0.03f, r = -2f, c = "EASE_IN_OUT"),
                kf(1000, y = 0.01f, c = "EASE_IN_OUT"),
                kf(1500)
            )
        )
    )

    // ---------- CCs / colour grades (44) ----------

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
            b = 0.08f, c = 0.10f, s = -0.02f, h = 0.06f, shadows = 0.04f),
        grade("cc_analog_warm", "Analog Warm", "Gentle film-era warmth with lifted shadows.",
            b = 0.05f, c = 0.02f, s = 0.10f, h = 0.05f, shadows = 0.08f, w = 0.28f, tint = 0.05f),
        grade("cc_chrome_slide", "Chrome Slide", "Punchy slide-film colour with crisp highlights.",
            b = 0.02f, c = 0.18f, s = 0.28f, h = 0.10f, shadows = -0.05f, w = 0.05f),
        grade("cc_desert_heat", "Desert Heat", "Hot, bright and dusty — midday sun looks.",
            b = 0.08f, c = 0.05f, s = 0.18f, h = 0.12f, w = 0.50f, tint = -0.05f),
        grade("cc_arctic_blue", "Arctic Blue", "Icy blue cast with clean pale shadows.",
            b = 0.04f, c = 0.12f, s = -0.10f, h = 0.05f, shadows = 0.10f, w = -0.45f, tint = 0.12f),
        grade("cc_forest_deep", "Forest Deep", "Dark greens and deep shade for woodland footage.",
            b = -0.02f, c = 0.14f, s = 0.12f, h = -0.05f, shadows = -0.10f, w = -0.08f, tint = -0.35f),
        grade("cc_rose_quartz", "Rose Quartz", "Rosy pastel glow for beauty and romance.",
            b = 0.10f, c = -0.05f, s = 0.12f, h = 0.14f, shadows = 0.12f, w = 0.15f, tint = 0.30f),
        grade("cc_neon_district", "Neon District", "Saturated night-city colour with cool shadows.",
            c = 0.22f, s = 0.35f, h = 0.05f, shadows = -0.15f, w = -0.20f, tint = 0.15f),
        grade("cc_western_dust", "Western Dust", "Sun-baked, desaturated frontier tones.",
            b = 0.03f, c = 0.08f, s = -0.02f, h = -0.08f, shadows = 0.05f, w = 0.38f, tint = 0.10f),
        grade("cc_dread_hollow", "Dread Hollow", "Sickly drained grade for horror and dread.",
            b = -0.06f, c = 0.25f, s = -0.35f, h = -0.15f, shadows = -0.30f, w = -0.15f, tint = -0.20f),
        grade("cc_sepia_memory", "Sepia Memory", "Half-drained colour steeped in warm brown.",
            b = 0.06f, c = -0.05f, s = -0.62f, h = 0.05f, shadows = 0.12f, w = 0.30f, tint = 0.18f),
        grade("cc_blueprint_mono", "Blueprint Mono", "Black-and-white pushed cold and technical.",
            c = 0.15f, s = -1.0f, h = 0.0f, shadows = 0.05f, w = -0.35f, tint = 0.25f),
        grade("cc_silver_screen", "Silver Screen", "Near-mono with bright, shining highlights.",
            b = 0.02f, c = 0.30f, s = -0.85f, h = 0.12f, shadows = -0.12f),
        grade("cc_vivid_pop", "Vivid Pop", "Maximum cheerful colour for social clips.",
            b = 0.03f, c = 0.15f, s = 0.50f, h = 0.05f, w = 0.05f),
        grade("cc_powder_fade", "Powder Fade", "Cool powdery fade — soft, matte and pale.",
            b = 0.12f, c = -0.25f, s = -0.15f, h = 0.18f, shadows = 0.22f, w = -0.15f, tint = 0.08f),
        grade("cc_golden_noir", "Golden Noir", "Noir shadows warmed with gold.",
            b = -0.02f, c = 0.30f, s = 0.05f, shadows = -0.28f, w = 0.25f, tint = 0.05f),
        grade("cc_jade_garden", "Jade Garden", "Fresh jade greens for gardens and markets.",
            b = -0.01f, c = 0.10f, s = 0.22f, h = 0.02f, shadows = 0.02f, w = -0.02f, tint = -0.32f),
        grade("cc_peach_soda", "Peach Soda", "Fizzy peach brightness for lifestyle vlogs.",
            b = 0.09f, c = -0.02f, s = 0.25f, h = 0.10f, shadows = 0.08f, w = 0.32f, tint = 0.20f),
        grade("cc_lavender_haze", "Lavender Haze", "Dreamy violet wash over soft contrast.",
            b = 0.07f, c = -0.10f, s = 0.05f, h = 0.12f, shadows = 0.15f, w = -0.05f, tint = 0.35f),
        grade("cc_olive_film", "Olive Film", "Muted olive cast, like aged expedition film.",
            b = 0.01f, c = -0.02f, s = -0.08f, shadows = 0.10f, w = 0.05f, tint = -0.30f),
        grade("cc_rustic_barn", "Rustic Barn", "Warm woody tones with firm shadows.",
            b = 0.04f, c = 0.12f, s = 0.08f, h = -0.05f, shadows = -0.05f, w = 0.30f, tint = 0.12f),
        grade("cc_glacier_mint", "Glacier Mint", "Clean mint-cool freshness for travel clips.",
            b = 0.06f, c = 0.05f, s = -0.05f, h = 0.08f, shadows = 0.10f, w = -0.25f, tint = -0.15f),
        grade("cc_charcoal_soft", "Charcoal Soft", "Soft monochrome with lifted, smoky shadows.",
            b = 0.05f, c = -0.05f, s = -0.70f, h = 0.02f, shadows = 0.15f),
        grade("cc_candy_shop", "Candy Shop", "Sweet saturated colour for kids and celebrations.",
            b = 0.08f, c = 0.02f, s = 0.45f, h = 0.10f, shadows = 0.05f, w = 0.10f, tint = 0.15f),
        grade("cc_deep_ocean", "Deep Ocean", "Dark teal depths for underwater and night sea.",
            b = -0.05f, c = 0.18f, s = 0.15f, h = -0.10f, shadows = -0.20f, w = -0.30f, tint = -0.10f),
        grade("cc_autumn_leaf", "Autumn Leaf", "Russet warmth, softer than a sunset grade.",
            b = 0.03f, c = 0.08f, s = 0.22f, h = -0.02f, w = 0.42f, tint = 0.15f),
        grade("cc_studio_softbox", "Studio Softbox", "Even, gentle studio light for talking heads.",
            b = 0.11f, c = -0.02f, h = 0.12f, shadows = 0.06f, tint = 0.02f),
        grade("cc_mocha_cream", "Mocha Cream", "Coffee-and-cream softness for cozy interiors.",
            b = 0.07f, c = -0.12f, s = 0.02f, h = 0.08f, shadows = 0.14f, w = 0.26f, tint = 0.10f),
        grade("cc_ink_wash", "Ink Wash", "Painterly drained colour with inky shadows.",
            b = -0.03f, c = 0.24f, s = -0.40f, h = 0.08f, shadows = -0.15f, w = -0.05f, tint = 0.10f),
        grade("cc_spring_meadow", "Spring Meadow", "Bright fresh greens for parks and picnics.",
            b = 0.05f, s = 0.28f, h = 0.05f, shadows = 0.05f, w = -0.02f, tint = -0.22f),
        grade("cc_velvet_red", "Velvet Red", "Deep red luxury with crushed shadows.",
            c = 0.22f, s = 0.15f, h = -0.08f, shadows = -0.15f, w = 0.18f, tint = 0.32f),
        grade("cc_fog_morning", "Fog Morning", "Heavy matte fade — everything soft and grey.",
            b = 0.13f, c = -0.32f, s = -0.28f, h = 0.06f, shadows = 0.28f, w = -0.05f),
        grade("cc_ultraviolet", "Ultraviolet", "Electric violet push for parties and stages.",
            c = 0.12f, s = 0.30f, shadows = -0.10f, w = -0.25f, tint = 0.40f)
    )

    // ---------- EFFECTS (44 one-tap combos) ----------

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
        fx("fxp_sparkle_dust", "Sparkle Dust", "Fine sparkle overlay for celebrations and beauty shots.", "sparkle", 0.8f),
        fx("fxp_cinema_grain", "Cinema Grain", "Fine animated film grain over everything.", "film_grain", 0.85f),
        fx("fxp_analog_glitch", "Analog Glitch", "Tearing analogue glitch with tracking errors.", "glitch", 0.9f),
        fx("fxp_pixel_crush", "Pixel Crush", "Chunky pixel blocks for retro-game cuts.", "pixelate", 0.9f),
        fx("fxp_chroma_fringe", "Chroma Fringe", "Colour fringing split around the edges.", "chromatic", 0.85f),
        fx("fxp_crt_scanlines", "CRT Scanlines", "Old-monitor scanline raster.", "scanlines", 0.8f),
        fx("fxp_soft_veil", "Soft Focus Veil", "Dreamy soft focus that fades in.", "soft_blur", 0.75f, "fade_in"),
        fx("fxp_impact_cam", "Impact Cam", "Shader camera shake for hits and drops.", "shake", 0.8f),
        fx("fxp_strobe_flash", "Strobe Flash", "Hard strobe flashing for high-energy cuts.", "strobe", 0.9f),
        fx("fxp_flare_wash", "Lens Flare Wash", "Warm lens flare washing across the frame.", "lens_flare", 0.85f),
        fx("fxp_leak_glow", "Light Leak Glow", "Organic light leak glow in the corners.", "light_leak", 0.85f),
        fx("fxp_anamorphic", "Anamorphic Streak", "Horizontal anamorphic streaks on highlights.", "anamorphic", 0.85f),
        fx("fxp_bokeh_veil", "Bokeh Veil", "Soft bokeh discs floating over the shot.", "bokeh_overlay", 0.8f),
        fx("fxp_sun_beam", "Sun Beam Burst", "Radiant sun beams from the top corner.", "sun_beam", 0.85f),
        fx("fxp_diffuse_glow", "Diffuse Glow", "Pulsing diffuse glow for dreamy B-roll.", "glow_diffuse", 0.8f, "pulse"),
        fx("fxp_bad_tv", "Bad TV Signal", "Rolling bars and snowy interference.", "bad_tv", 0.9f),
        fx("fxp_pixel_sort", "Pixel Sort Melt", "Columns of pixels smear and sort downward.", "pixel_sort", 0.9f),
        fx("fxp_datamosh", "Datamosh Smear", "Compression smearing that drags motion across cuts.", "datamosh", 0.95f),
        fx("fxp_rgb_jitterbug", "RGB Jitterbug", "Jittery RGB channel dancing.", "rgb_jitter", 0.9f),
        fx("fxp_phosphor_crt", "Phosphor CRT", "Green-phosphor terminal glow.", "crt_phosphor", 0.85f),
        fx("fxp_interlaced", "Interlaced Broadcast", "Interlaced field lines like old broadcast TV.", "interlaced", 0.8f),
        fx("fxp_digital_dropout", "Digital Dropout", "Blocky digital dropouts and freezes.", "digital_drop", 0.9f),
        fx("fxp_sepia_grain", "Sepia Grain Film", "Sepia toning with living film grain.", "sepia_grain", 0.85f),
        fx("fxp_dust_scratches", "Dust & Scratches", "Archive dust, hairs and scratches.", "dust_scratches", 0.8f),
        fx("fxp_damaged_reel", "Damaged Reel", "Burns, splices and torn sprocket damage.", "film_damage", 0.85f),
        fx("fxp_bleach_bypass", "Bleach Bypass Look", "Silver-retention contrast, drained colour.", "bleach_bypass", 0.9f),
        fx("fxp_technicolor_pop", "Technicolor Pop", "Saturated three-strip vintage colour.", "technicolor_strip", 0.85f),
        fx("fxp_cross_processed", "Cross Processed", "Cross-processed film colour shifts.", "cross_process", 0.85f),
        fx("fxp_solarize_flash", "Solarize Flash", "Partially inverted solarised tones.", "solarize", 0.9f),
        fx("fxp_radial_spin", "Radial Spin Blur", "Spin blur that ramps up over the clip.", "radial_blur", 0.85f, "ramp_up"),
        fx("fxp_miniature", "Miniature Tilt Shift", "Toy-town tilt-shift miniature look.", "tilt_shift", 0.85f),
        fx("fxp_motion_streaks", "Motion Streaks", "Directional motion streaks on movement.", "motion_streak", 0.85f),
        fx("fxp_spin_vortex", "Spin Blur Vortex", "Circular spin blur around the centre.", "spin_blur", 0.85f)
    )

    // ---------- TRANSITIONS (46) ----------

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
        tr("trn_slide_push", "Slide Push Up", "Incoming shot pushes the old one up.", "slide_up", 450),
        tr("trn_cube_turn", "Cube Turn", "The frame turns like a cube face.", "glpro_cube", 700),
        tr("trn_heart_reveal", "Heart Reveal", "A heart-shaped reveal for romantic cuts.", "glpro_heart", 800),
        tr("trn_pinwheel", "Pinwheel Spin", "Spinning pinwheel blades sweep the cut.", "glpro_pinwheel", 700),
        tr("trn_kaleido_turn", "Kaleido Turn", "Kaleidoscope fold between shots.", "glpro_kaleidoscope", 800),
        tr("trn_morph_melt", "Morph Melt", "One shot morphs and melts into the next.", "glpro_morph", 700),
        tr("trn_ripple_pass", "Ripple Pass", "A water ripple carries the cut.", "glpro_ripple", 700),
        tr("trn_wind_blow", "Wind Blow", "The frame blows away like leaves.", "glpro_wind", 600),
        tr("trn_blinds_sweep", "Blinds Sweep", "Venetian blinds sweep across the cut.", "glpro_windowblinds", 700),
        tr("trn_chessboard", "Chessboard Flip", "Chequered tiles flip the scene over.", "glpro_chessboard", 700),
        tr("trn_perlin_cloud", "Perlin Cloud", "Cloudy noise dissolves the boundary.", "glpro_perlin", 900),
        tr("trn_displacement_warp", "Displacement Warp", "Noise displacement warps one shot into the next.", "glpro_displacement", 600),
        tr("trn_squeeze_push", "Squeeze Push", "The old shot squeezes out sideways.", "glpro_squeeze", 500),
        tr("trn_swap_places", "Swap Places", "Both shots slide past each other and swap.", "glpro_swap", 500),
        tr("trn_burn_away", "Burn Away", "The frame burns away at the edges.", "glpro_burn", 800),
        tr("trn_circle_open", "Circle Open", "A circle opens onto the next shot.", "glpro_circleopen", 600),
        tr("trn_crosshatch", "Crosshatch Wipe", "Crosshatched lines wipe the cut.", "glpro_crosshatch", 600),
        tr("trn_fly_eye", "Fly Eye", "Faceted fly-eye cells flip to the next shot.", "glpro_flyeye", 700),
        tr("trn_hexagon_mosaic", "Hexagon Mosaic", "Hexagonal cells mosaic across the boundary.", "glpro_hexagonalize", 700),
        tr("trn_luma_fade", "Luma Fade", "Brightness-driven luma fade between shots.", "glpro_luma", 600),
        tr("trn_book_flip", "Book Flip", "The frame flips like a book page.", "glpro_BookFlip", 800),
        tr("trn_bounce_in", "Bounce In", "The next shot bounces in over the old.", "glpro_Bounce", 700),
        tr("trn_bow_tie", "Bow Tie", "A bow-tie pinch opens the next shot.", "glpro_BowTieHorizontal", 700),
        tr("trn_circle_crop", "Circle Crop", "A circular crop grows into the next shot.", "glpro_CircleCrop", 600),
        tr("trn_cross_zoom", "Cross Zoom", "Both shots zoom through each other.", "glpro_CrossZoom", 500),
        tr("trn_dreamy_zoom", "Dreamy Zoom", "Slow dreamy zoom dissolve.", "glpro_DreamyZoom", 900),
        tr("trn_film_burn_pass", "Film Burn Pass", "A film burn eats across the cut.", "glpro_FilmBurn", 800),
        tr("trn_paper_fold", "Paper Fold", "The frame folds like paper.", "glpro_Fold", 700),
        tr("trn_grid_flip", "Grid Flip", "A grid of tiles flips to the next shot.", "glpro_GridFlip", 700),
        tr("trn_mosaic_blocks", "Mosaic Blocks", "Blocky mosaic squares resolve the cut.", "glpro_Mosaic", 700),
        tr("trn_polka_curtain", "Polka Curtain", "Polka-dot curtain circles wipe the scene.", "glpro_PolkaDotsCurtain", 800),
        tr("trn_radial_sweep", "Radial Sweep", "A radial fan sweeps around the centre.", "glpro_Radial", 600),
        tr("trn_film_rolls", "Film Rolls", "The frame rolls like a film strip.", "glpro_Rolls", 800),
        tr("trn_star_wipe", "Star Wipe", "A star shape wipes onto the next shot.", "glpro_StarWipe", 700),
        tr("trn_water_drop", "Water Drop", "A water-drop ripple resolves the cut.", "glpro_WaterDrop", 800)
    )

    // ---------- TEXTS (28, styles ship in TextStyleGallery) ----------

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
        txt("txt_candy_bold", "Candy Bold", "Chunky candy letters on a pink pill.", "style_candy_bold"),
        txt("txt_neon_glow", "Neon Glow", "Cyan neon tube glow on a dark stroke.", "style_neon_glow"),
        txt("txt_retro_sunset", "Retro Sunset", "Sunset gradient with a deep purple drop shadow.", "style_retro_sunset"),
        txt("txt_sticker_pop", "Sticker Pop", "Dark letters on a clean white sticker pill.", "style_sticker_pop"),
        txt("txt_editorial", "Editorial", "Quiet italic serif, wide tracking, left aligned.", "style_editorial"),
        txt("txt_chrome", "Chrome", "Metallic silver gradient with a hard outline.", "style_chrome"),
        txt("txt_bubble_candy", "Bubble Candy", "Bubbly letters on a hot-pink pill.", "style_bubble_candy"),
        txt("txt_horror_glow", "Horror Glow", "Sickly glow for horror titles and warnings.", "style_horror_glow"),
        txt("txt_minimal_pill", "Minimal Pill", "Understated small pill for captions and labels.", "style_minimal_pill"),
        txt("txt_gold_luxury", "Gold Luxury", "Champagne gold for premium titles.", "style_gold_luxury"),
        txt("txt_comic_pow", "Comic Pow", "Comic-book impact lettering.", "style_comic_pow"),
        txt("txt_newsprint", "Newsprint", "Inky newspaper headline look.", "style_newsprint"),
        txt("txt_vaporwave", "Vaporwave", "Vapour-drenched retro-future lettering.", "style_vaporwave"),
        txt("txt_broadcast", "Broadcast", "Clean lower-third broadcast style.", "style_broadcast"),
        txt("txt_handwritten", "Handwritten", "Casual hand-written note style.", "style_handwritten"),
        txt("txt_ice_crystal", "Ice Crystal", "Pale crystalline shimmer.", "style_ice_crystal"),
        txt("txt_bold_outline", "Bold Outline", "Heavy outline-first block letters.", "style_bold_outline"),
        txt("txt_sunset_bold", "Sunset Bold", "Bold sunset gradient with a dark stroke.", "style_sunset_bold"),
        txt("txt_mint_fresh", "Mint Fresh", "Deep green letters on a mint pill.", "style_mint_fresh"),
        txt("txt_royal_velvet", "Royal Velvet", "Velvet violet glow with wide royal tracking.", "style_royal_velvet"),
        txt("txt_typewriter", "Typewriter", "Typed ink on a paper label, left aligned.", "style_typewriter")
    )

    // ---------- FRAMES (25 aspect frames) ----------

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
        frm("frm_story", "Story Frame 2:3", "Photo-story portrait frame.", "2:3"),
        frm("frm_photo_3_2", "Photo Frame 3:2", "Classic photo landscape frame.", "3:2"),
        frm("frm_ultrawide", "Ultrawide 21:9", "Phone ultrawide and gaming frame.", "21:9"),
        frm("frm_tall_9_21", "Tall Frame 9:21", "Extra-tall phone frame.", "9:21"),
        frm("frm_cinemascope", "Cinemascope 2.39:1", "Anamorphic cinema frame.", "2.39:1"),
        frm("frm_theatrical", "Theatrical 1.85:1", "Theatrical release frame.", "1.85:1"),
        frm("frm_wide_2_1", "Wide Frame 2:1", "Modern 18:9-style wide frame.", "2:1"),
        frm("frm_tall_1_2", "Tall Frame 1:2", "Slim vertical frame.", "1:2"),
        frm("frm_banner_3_1", "Banner 3:1", "Wide banner frame for headers.", "3:1"),
        frm("frm_banner_4_1", "Banner 4:1", "Extra-wide banner frame.", "4:1"),
        frm("frm_photo_7_5", "Photo Frame 7:5", "Print photo landscape frame.", "7:5"),
        frm("frm_photo_5_7", "Photo Frame 5:7", "Print photo portrait frame.", "5:7"),
        frm("frm_display_8_5", "Display Frame 8:5", "16:10-style display frame.", "8:5"),
        frm("frm_tall_5_8", "Tall Frame 5:8", "Tall display portrait frame.", "5:8"),
        frm("frm_print_6_5", "Print Frame 6:5", "Near-square print frame.", "6:5"),
        frm("frm_print_5_6", "Print Frame 5:6", "Near-square portrait print frame.", "5:6"),
        frm("frm_photo_3_5", "Photo Frame 3:5", "Classic portrait photo frame.", "3:5"),
        frm("frm_photo_5_3", "Photo Frame 5:3", "Classic landscape photo frame.", "5:3")
    )

    // ---------- catalogue ----------

    val presets: List<MegaPreset> = listOf(LakhaVividHdrPack.fieldsPreset, LakhaVividHdrPack.preset, SoftGelPinkHdPack.preset, HdrSmoothScanPack.preset) + PowerfulEditionAePack.presets + HdrReadyPack.presets + SpecialEditionPack.presets + SkinTunePack.presets + shakes + ccs + CcPack.presets + AeCcPack.presets + effects + transitions + texts + frames

    fun byCategory(category: MegaCategory): List<MegaPreset> = presets.filter { it.category == category }

    fun counts(): Map<MegaCategory, Int> = MegaCategory.entries.associateWith { byCategory(it).size }

    fun byId(id: String?): MegaPreset? = presets.firstOrNull { it.id == id }

    fun search(query: String): List<MegaPreset> {
        val q = query.trim().lowercase(java.util.Locale.ROOT)
        if (q.isEmpty()) return presets
        return presets.filter {
            it.name.lowercase(java.util.Locale.ROOT).contains(q) ||
                it.description.lowercase(java.util.Locale.ROOT).contains(q) ||
                CcPack.groupOf(it).lowercase(java.util.Locale.ROOT).contains(q) ||
                it.category.label.lowercase(java.util.Locale.ROOT).contains(q)
        }
    }
}
