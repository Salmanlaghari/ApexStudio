package com.apexstudio.app.data.text

import com.apexstudio.app.domain.model.TextOverlay

/**
 * The text animation engine's single source of truth for presets.
 *
 * Every text animation preset is defined ONCE here (backed by
 * [TextAnimationCatalogue.presets], which this object reads rather than
 * duplicating): id, name, category, in/out/loop phase, default parameters
 * (duration, intensity/strength, direction), and an easing + transform+opacity
 * description derived from the engine id that actually animates.
 *
 * The catalogue UI, the live thumbnail picker, the editor preview and the
 * export all render from this one list through [TextAnimEngine.compute] —
 * there are no duplicated hardcoded lists, and [render] delegates to the same
 * [TextAnimEngine] the export uses, so preview = export by construction.
 */
/** Clamp bounds for text animation parameter values. */
const val MIN_DURATION_MS = 200L
const val MAX_DURATION_MS = 10_000L
const val MIN_INTENSITY = 0f
const val MAX_INTENSITY = 1f

object TextAnimPresetRegistry {

    /** In / out / loop phase of a preset. */
    enum class Phase { INTRO, OUTRO, LOOP, INTRO_OUTRO }

    /** User-editable parameters applied to any preset instance, per text. */
    data class Params(
        /** Entrance/exit duration in ms. */
        val durationMs: Long = 800L,
        /** Strength 0..1; 0 = static (no motion), 1 = the preset's full motion. */
        val intensity: Float = 1f,
        /**
         * Direction override where the preset supports one:
         * "LEFT"/"RIGHT" flip horizontal travel, "UP"/"DOWN" flip vertical
         * travel. Null = the preset's natural direction.
         */
        val direction: String? = null
    ) {
        fun clamped(): Params = copy(
            durationMs = durationMs.coerceIn(MIN_DURATION_MS, MAX_DURATION_MS),
            intensity = intensity.coerceIn(MIN_INTENSITY, MAX_INTENSITY)
        )
    }

    /** Single source of truth: every text animation preset, defined once. */
    val presets: List<TextAnimPreset> = TextAnimationCatalogue.presets

    fun categories(): List<String> = presets.map { it.category }.distinct()
    fun byCategory(cat: String): List<TextAnimPreset> =
        presets.filter { it.category.lowercase().equals(cat.lowercase()) }
    fun find(id: String): TextAnimPreset? =
        presets.firstOrNull { it.id.lowercase().equals(id.lowercase()) }
    fun search(query: String): List<TextAnimPreset> = TextAnimationCatalogue.search(query)

    // ------------------------------------------------------------------
    // Derived per-preset description (defined once from the engine id)
    // ------------------------------------------------------------------

    /** In/out/loop phase derived from the preset's intro + outro. */
    fun phaseOf(preset: TextAnimPreset): Phase {
        val intro = TextAnimEngine.normalizeIntro(preset.intro)
        val outro = TextAnimEngine.normalizeOutro(preset.outro)
        val isLoop = intro == "PULSE" || intro == "BOUNCE"
        return when {
            isLoop -> Phase.LOOP
            intro != "NONE" && outro != "NONE" -> Phase.INTRO_OUTRO
            intro != "NONE" -> Phase.INTRO
            outro != "NONE" -> Phase.OUTRO
            else -> Phase.INTRO
        }
    }

    /** The engine id that actually animates this preset (never "NONE" for a real preset). */
    fun engineIdOf(preset: TextAnimPreset): String {
        val intro = TextAnimEngine.normalizeIntro(preset.intro)
        val outro = TextAnimEngine.normalizeOutro(preset.outro)
        return when {
            intro != "NONE" -> intro
            outro != "NONE" -> outro
            else -> "NONE"
        }
    }

    /** Default user params for a preset: duration from its ms, intensity from stagger. */
    fun defaultParams(preset: TextAnimPreset): Params {
        val intro = TextAnimEngine.normalizeIntro(preset.intro)
        val outro = TextAnimEngine.normalizeOutro(preset.outro)
        val durationMs = if (intro != "NONE") preset.introMs else preset.outroMs.coerceAtLeast(MIN_DURATION_MS)
        return Params(
            durationMs = durationMs.coerceIn(MIN_DURATION_MS, MAX_DURATION_MS),
            intensity = preset.staggerAmount.coerceIn(MIN_INTENSITY, MAX_INTENSITY),
            direction = defaultDirection(engineIdOf(preset))
        )
    }

    private fun defaultDirection(engineId: String): String? = when (engineId) {
        "SLIDE_LEFT" -> "LEFT"
        "SLIDE_RIGHT" -> "RIGHT"
        "SLIDE_UP" -> "UP"
        "SLIDE_DOWN" -> "DOWN"
        "ZOOM_IN" -> "IN"
        "ZOOM_OUT" -> "OUT"
        "DROP_IN" -> "DOWN"
        else -> null
    }

    /** Human easing + transform/opacity description for an engine id. */
    data class EngineDescription(val easing: String, val transformOpacity: String)

    fun engineDescription(engineId: String): EngineDescription =
        when (engineId) {
            "FADE_IN" -> EngineDescription("Ease-out cubic", "Fade alpha 0 -> 1, no transform.")
            "SLIDE_UP" -> EngineDescription("Ease-out cubic", "Fade 0 -> 1, rise 8% of frame height.")
            "SLIDE_DOWN" -> EngineDescription("Ease-in cubic", "Fade 1 -> 0, sink 8% of frame height.")
            "SLIDE_LEFT" -> EngineDescription("Ease-out cubic", "Fade 0 -> 1, enter from the right (10% width).")
            "SLIDE_RIGHT" -> EngineDescription("Ease-out cubic", "Fade 0 -> 1, enter from the left (10% width).")
            "SLIDE_BOUNCE" -> EngineDescription("Ease-out back (overshoot)", "Rise from below with a slight overshoot, then settle.")
            "TYPEWRITER" -> EngineDescription("Ease-out cubic", "Characters reveal left-to-right (visibleChars).")
            "POP_SPRING" -> EngineDescription("Damped spring settle", "Scale 0.3 -> 1 with a spring oscillation; fades in.")
            "BLUR_IN" -> EngineDescription("Ease-out cubic", "Blur 3.5% -> 0, scale 0.92 -> 1, fade.")
            "ZOOM_IN" -> EngineDescription("Ease-out cubic", "Scale 0.6 -> 1, fade 0 -> 1.")
            "DROP_IN" -> EngineDescription("Ease-out back (overshoot)", "Drop from above (12% height), fade 0 -> 1.")
            "PULSE" -> EngineDescription("Sine loop", "Scale pulses 1 +/- 5% for the whole window.")
            "BOUNCE" -> EngineDescription("Sine loop", "Vertical bob +/- 2% of frame height for the whole window.")
            "SPIN_IN" -> EngineDescription("Linear / ease-out", "Rotate 360 deg -> 0, scale 0.5 -> 1, fade 0 -> 1.")
            "GLITCH_IN" -> EngineDescription("Deterministic frame jitter", "Jitter translate/rotate that decays to 0, fade 0 -> 1.")
            "WAVE_IN" -> EngineDescription("Ease-out cubic + sine", "Staggered per-character sine dip, fade 0 -> 1.")
            "3D_FLIP_X" -> EngineDescription("Linear", "Preview: rotate X 90 deg -> 0. Export: scaleY squash 0.01 -> 1, fade.")
            "3D_ROTATE_Y" -> EngineDescription("Linear", "Preview: rotate Y 90 deg -> 0. Export: scaleX squash 0.01 -> 1, fade.")
            "3D_DEPTH_WARP" -> EngineDescription("Ease quadratic", "Scale 0.15 -> 1 with X/Y rotation preview; export scales only.")
            "3D_SWING" -> EngineDescription("Sine", "Preview: swing rotate Y +/- 45 deg. Export: rotate Z +/- 15 deg.")
            "3D_TUMBLE" -> EngineDescription("Linear", "Rotate 120 deg -> 0, scale 0.4 -> 1, fade 0 -> 1.")
            "3D_ISOMETRIC" -> EngineDescription("Linear", "Fixed isometric rotate X 25 / Y -25 deg, scale 0.7 -> 1, fade.")
            "SLIDE_LEFT_OUT" -> EngineDescription("Ease-in cubic", "Fade 1 -> 0, exit to the left (10% width).")
            "SLIDE_UP_OUT" -> EngineDescription("Ease-in cubic", "Fade 1 -> 0, sink 8% of frame height.")
            "SHRINK" -> EngineDescription("Ease-in cubic", "Fade 1 -> 0, scale to 8%.")
            "ZOOM_OUT" -> EngineDescription("Ease-in cubic", "Fade 1 -> 0, scale up 1.4x.")
            "BLUR_OUT" -> EngineDescription("Ease-in cubic", "Fade 1 -> 0, blur 0 -> 3.5%.")
            "FADE_OUT" -> EngineDescription("Ease-in cubic", "Fade alpha 1 -> 0, no transform.")
            "NONE" -> EngineDescription("None", "Static (plain text fades in via smooth-add over 250 ms).")
            else -> EngineDescription("Linear", "Renders through the shared text engine (transform + opacity).")
        }

    // ------------------------------------------------------------------
    // Backward compatibility: old animation ids -> current engine ids
    // ------------------------------------------------------------------

    /**
     * Maps legacy text animation ids (older projects / template slots such as
     * `fade_in`, `pop_bounce`, `scale_pop`, `shake_text`, `fade_up`,
     * `bounce_in`, `3d_flip`, ...) to current engine ids so existing
     * projects still load and render. Unknown ids pass through; already
     * valid engine ids are returned unchanged.
     */
    fun legacyMap(oldId: String): String {
        val key = oldId.lowercase()
        return when (key) {
            "fade_in", "fade", "fadein" -> "FADE_IN"
            "fade_out", "fadeout" -> "FADE_OUT"
            "pop", "pop_bounce", "scale_pop" -> "POP_SPRING"
            "slide_up", "fade_up" -> "SLIDE_UP"
            "slide_down" -> "SLIDE_DOWN"
            "slide_left" -> "SLIDE_LEFT"
            "slide_right" -> "SLIDE_RIGHT"
            "zoom_in" -> "ZOOM_IN"
            "zoom_out" -> "ZOOM_OUT"
            "bounce_in", "bounce" -> "BOUNCE"
            "shake_text", "shake" -> "GLITCH_IN"
            "typewriter" -> "TYPEWRITER"
            "blur_in" -> "BLUR_IN"
            "blur_out" -> "BLUR_OUT"
            "drop_in" -> "DROP_IN"
            "wave", "wave_in" -> "WAVE_IN"
            "glitch" -> "GLITCH_IN"
            "spin", "spin_in" -> "SPIN_IN"
            "3d_flip", "flip_3d", "flip" -> "3D_FLIP_X"
            "3d_rotate", "rotate_3d" -> "3D_ROTATE_Y"
            "depth_warp", "3d_depth_warp" -> "3D_DEPTH_WARP"
            "swing", "3d_swing" -> "3D_SWING"
            "tumble", "3d_tumble" -> "3D_TUMBLE"
            "isometric", "3d_isometric" -> "3D_ISOMETRIC"
            "none" -> "NONE"
            else -> {
                val upper = oldId.uppercase()
                // Already a valid engine id (or a TextAnim21 name): pass through.
                if (TextAnimEngine.isKnownEngineId(upper)) upper else upper
            }
        }
    }

    // ------------------------------------------------------------------
    // Rendering: one frame from preset + params. Delegates to TextAnimEngine
    // so picker thumbnail, editor preview and export are identical.
    // ------------------------------------------------------------------

    /**
     * Renders the per-frame [TextAnimEngine.State] for [preset] with user
     * [params] at [timeMs] (clip-timeline ms), using [overlay]'s transform,
     * style and window. [forExport] is retained for API compatibility; the
     * engine now produces the same true-3D state for preview and export,
     * so the result is identical in the picker thumbnail, the canvas
     * preview and the MP4 export because all three sample the same engine.
     */
    fun render(
        preset: TextAnimPreset,
        params: Params,
        overlay: TextOverlay,
        timeMs: Long,
        forExport: Boolean = false
    ): TextAnimEngine.State {
        val p = params.clamped()
        val phase = phaseOf(preset)
        // Intro and outro are independent engines: a preset can enter with one
        // motion and exit with another (e.g. POP_SPRING in, FADE_OUT out).
        val introEngine = TextAnimEngine.normalizeIntro(preset.intro)
        val outroEngine = TextAnimEngine.normalizeOutro(preset.outro)
        val intro = when {
            phase == Phase.OUTRO -> "NONE"
            else -> introEngine
        }
        val outro = when {
            phase == Phase.INTRO -> "NONE"
            else -> outroEngine
        }
        val sample = overlay.copy(
            animationType = intro,
            animationDurationMs = p.durationMs,
            animationIntensity = p.intensity,
            animationDirection = p.direction,
            outroAnimationType = outro,
            outroAnimationDurationMs = p.durationMs,
            staggerMode = "WHOLE",
            staggerAmount = p.intensity.coerceIn(0f, 1f),
        )
        return TextAnimEngine.compute(sample, timeMs, forExport)
    }
}

/** Extension sugar: read a preset's derived engine description directly. */
val TextAnimPreset.phase: TextAnimPresetRegistry.Phase
    get() = TextAnimPresetRegistry.phaseOf(this)

/** The engine id that actually animates this preset. */
val TextAnimPreset.engineId: String
    get() = TextAnimPresetRegistry.engineIdOf(this)

/** Default user params (duration, intensity, direction) for this preset. */
val TextAnimPreset.defaultParams: TextAnimPresetRegistry.Params
    get() = TextAnimPresetRegistry.defaultParams(this)

/** Human easing description for this preset's engine. */
val TextAnimPreset.easing: String
    get() = TextAnimPresetRegistry.engineDescription(engineId).easing

/** Human transform+opacity description for this preset's engine. */
val TextAnimPreset.transformOpacity: String
    get() = TextAnimPresetRegistry.engineDescription(engineId).transformOpacity
