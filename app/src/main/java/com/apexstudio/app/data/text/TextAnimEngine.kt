package com.apexstudio.app.data.text

import com.apexstudio.app.domain.model.TextOverlay

/**
 * Shared text-animation math for ApexStudio's pro text tools.
 *
 * A single engine drives BOTH surfaces so preview and export can
 * never drift apart:
 *
 *  - **Editor preview** — [com.apexstudio.app.ui.screens.editor.AnimatedTextOverlayView]
 *    evaluates [compute] at the playhead and applies the state via
 *    `graphicsLayer`.
 *  - **Export** — [com.apexstudio.app.data.effect.TextOverlayGlEffect]
 *    re-rasterises the caption sprite through
 *    [TextSpriteRenderer] whenever [stateKey] changes between frames.
 *
 * Easing curves mirror the app's existing animation system
 * ([com.apexstudio.app.domain.model.KeyframeCurve]): POP_SPRING uses
 * the exact damped-spring settle the keyframe engine uses for
 * CapCut-style "Spring" entrances, and SLIDE_BOUNCE uses its
 * easeOutBack overshoot.
 */
object TextAnimEngine {

    /**
     * Animated appearance of one overlay at a single moment.
     *
     * Translations are fractions of the frame (X of width, Y of
     * height), blur is a fraction of the frame height, rotations are
     * degrees. [charsToShow] == null means the full string is drawn
     * (typewriter is the only preset that truncates).
     */
    data class State(
        val alpha: Float = 1f,
        val scaleX: Float = 1f,
        val scaleY: Float = 1f,
        val transXFrac: Float = 0f,
        val transYFrac: Float = 0f,
        val rotXDeg: Float = 0f,
        val rotYDeg: Float = 0f,
        val rotZDeg: Float = 0f,
        val blurFrac: Float = 0f,
        val charsToShow: Int? = null,
        // Per-word/char stagger global intro progress 0..1;
        // null = whole-text classic draw.
        val staggerProgress: Float? = null
    ) {
        companion object {
            val Identity = State()
        }

        /** Combines an intro/loop state with an outro state. */
        operator fun plus(outro: State): State = State(
            alpha = (alpha * outro.alpha).coerceIn(0f, 1f),
            scaleX = scaleX * outro.scaleX,
            scaleY = scaleY * outro.scaleY,
            transXFrac = transXFrac + outro.transXFrac,
            transYFrac = transYFrac + outro.transYFrac,
            rotXDeg = rotXDeg + outro.rotXDeg,
            rotYDeg = rotYDeg + outro.rotYDeg,
            rotZDeg = rotZDeg + outro.rotZDeg,
            blurFrac = (blurFrac + outro.blurFrac).coerceAtLeast(0f),
            charsToShow = outro.charsToShow ?: charsToShow,
            staggerProgress = staggerProgress
        )
    }

    // ------------------------------------------------------------------
    // Easing — same family as KeyframeCurve so text entrances feel like
    // the rest of the app's animation system.
    // ------------------------------------------------------------------

    private fun easeOutCubic(t: Float): Float {
        val u = 1f - t
        return 1f - u * u * u
    }

    private fun easeInCubic(t: Float): Float = t * t * t

    /** Ease-out with a single overshoot past 1.0 (KeyframeCurve.OVERSHOOT). */
    private fun easeOutBack(t: Float): Float {
        val c1 = 1.70158f
        val c3 = c1 + 1f
        val u = t - 1f
        return 1f + c3 * u * u * u + c1 * u * u
    }

    /** Damped spring oscillation settling at 1.0 (KeyframeCurve.SPRING). */
    private fun springSettle(t: Float): Float {
        if (t <= 0f) return 0f
        if (t >= 1f) return 1f
        return 1f - kotlin.math.exp(-6f * t) * kotlin.math.cos(11f * t)
    }

    // ------------------------------------------------------------------
    // Public API
    // ------------------------------------------------------------------

    /**
     * Full animated state of [overlay] at [timeMs] (clip timeline ms):
     * intro/loop animation from [TextOverlay.animationType] timed at
     * the optional logical animation-window start (or clip start), plus the
     * outro from [TextOverlay.outroAnimationType] timed at its optional end.
     *
     * @param forExport the GL export path can't do true perspective
     *   rotation, so legacy 3D presets degrade to 2D squash/tilt
     *   analogues that preserve the timing and feel.
     */
    fun compute(overlay: TextOverlay, timeMs: Long, forExport: Boolean = false): State {
        // Fit intro+outro inside the visible window: on a short text
        // segment, unfitted durations overlap and their alphas
        // multiply, so the text never becomes fully visible in the
        // middle ("animation lagane se text hide ho jata hai").
        // Preview and export share this, so both stay identical.
        val windowStart = overlay.animationWindowStartMs ?: overlay.startMs
        val windowEnd = overlay.animationWindowEndMs ?: overlay.endMs
        val windowMs = if (windowEnd == Long.MAX_VALUE) Long.MAX_VALUE
            else (windowEnd - windowStart).coerceAtLeast(0L)
        val introType = normalizeIntro(overlay.animationType)
        val (fittedIntroMs, fittedOutroMs) = TextEditorVisibility.fittedDurations(
            windowMs = windowMs,
            introMs = overlay.animationDurationMs,
            outroMs = overlay.outroAnimationDurationMs,
            hasIntro = introType != "NONE" && introType != "PULSE" && introType != "BOUNCE",
            hasOutro = normalizeOutro(overlay.outroAnimationType) != "NONE"
        )
        val intro = computeIntro(overlay, timeMs, forExport, fittedIntroMs)
        val outro = computeOutro(overlay, timeMs, fittedOutroMs)
        // Text & Overlay Fix Pack v1.2 smooth-add: a plain layer with no
        // intro fades in over 250ms instead of hard-cutting at startMs.
        // Caption/karaoke slices are exempt. Same math preview + export.
        val smooth = TextAnimationEngine.smoothAddAlpha(overlay, timeMs)
        var combined = (intro + outro).let {
            if (smooth >= 1f) it else it.copy(alpha = (it.alpha * smooth).coerceIn(0f, 1f))
        }
        // Manual per-text options (persisted with the project): intensity
        // scales the preset's motion and direction flips travel where
        // supported. Applied here so preview (AnimatedTextOverlayView) and
        // export (TextOverlayGlEffect) stay identical — both sample this
        // function on the same overlay.
        combined = applyManualOptions(combined, overlay)
        if (overlay.staggerMode.uppercase() == "WHOLE") return combined
        val dur = if (fittedIntroMs > 0L) fittedIntroMs else overlay.animationDurationMs.coerceAtLeast(200L)
        val start = overlay.animationWindowStartMs ?: overlay.startMs
        val p = ((timeMs - start).toFloat() / dur.toFloat()).coerceIn(0f, 1f)
        return combined.copy(staggerProgress = p)
    }

    /** Applies per-text intensity/direction to an engine state. Intensity 0 = static. */
    private fun applyManualOptions(state: State, overlay: TextOverlay): State {
        val intensity = overlay.animationIntensity.coerceIn(0f, 1f)
        val direction = overlay.animationDirection?.uppercase()
        // For horizontal slides, map LEFT/RIGHT to the documented direction
        // of travel relative to that preset's natural offset. Other presets
        // retain the legacy sign multiplier. Null = natural direction.
        val introType = normalizeIntro(overlay.animationType)
        val naturalSlideSign = when (introType) {
            "SLIDE_LEFT" -> 1f
            "SLIDE_RIGHT" -> -1f
            else -> null
        }
        val hasHorizontalOverride = direction == "LEFT" || direction == "RIGHT"
        val signX = if (naturalSlideSign != null && hasHorizontalOverride) {
            (if (direction == "LEFT") 1f else -1f) / naturalSlideSign
        } else {
            when (direction) { "LEFT" -> -1f; "RIGHT" -> 1f; else -> 1f }
        }
        val signY = when (direction) { "UP" -> 1f; "DOWN" -> -1f; else -> 1f }
        return State(
            alpha = state.alpha,
            scaleX = 1f + (state.scaleX - 1f) * intensity,
            scaleY = 1f + (state.scaleY - 1f) * intensity,
            transXFrac = state.transXFrac * intensity * signX,
            transYFrac = state.transYFrac * intensity * signY,
            rotXDeg = state.rotXDeg * intensity,
            rotYDeg = state.rotYDeg * intensity,
            rotZDeg = state.rotZDeg * intensity,
            blurFrac = state.blurFrac * intensity,
            charsToShow = state.charsToShow,
            staggerProgress = state.staggerProgress
        )
    }

    /**
     * True when the overlay's appearance can change over time, i.e.
     * the export path must re-evaluate it per frame instead of
     * baking one static sprite.
     */
    fun isAnimated(overlay: TextOverlay): Boolean {
        if (!normalizeIntro(overlay.animationType).equals("NONE", ignoreCase = true)) return true
        if (!normalizeOutro(overlay.outroAnimationType).equals("NONE", ignoreCase = true)) return true
        if (overlay.staggerMode.uppercase() != "WHOLE") return true
        // Smooth-add fade must re-evaluate per frame during its 250ms.
        if (TextAnimationEngine.isSmoothAdd(overlay)) return true
        if (overlay.keyframes.keyframes.isNotEmpty() || overlay.textKeyframes.isNotEmpty()) return true
        // A keyframed mask (travelling wipe) must re-rasterise per frame
        // too — otherwise the export would bake one static wipe.
        if (overlay.mask != null && overlay.maskKeyframes.isNotEmpty()) return true
        return false
    }

    /**
     * The keyframe contribution to the overlay's state at [timeMs],
     * as a [State] that composes with the intro/outro state via
     * [State.plus] (alphas/scales multiply, offsets/rotations add) —
     * the exact composition the live preview
     * ([AnimatedTextOverlayView]) uses, so export matches it.
     *
     * Keyframe translate is in fractions of the frame, matching
     * [State.transXFrac]/[transYFrac].
     */
    fun keyframeState(overlay: TextOverlay, timeMs: Long): State {
        if (overlay.textKeyframes.isNotEmpty()) {
            val ev = com.apexstudio.app.domain.model.TextKeyframeEvaluator.evaluate(
                overlay, (timeMs - overlay.startMs).coerceAtLeast(0L)
            )
            val baseOpacity = overlay.opacity.takeIf { it > 0.0001f } ?: 1f
            val baseScale = overlay.sizeScale.takeIf { it > 0.0001f } ?: 1f
            return State(
                alpha = (ev.opacity / baseOpacity).coerceIn(0f, 1f),
                scaleX = ev.sizeScale / baseScale,
                scaleY = ev.sizeScale / baseScale,
                transXFrac = ev.x - overlay.x,
                transYFrac = ev.y - overlay.y,
                rotZDeg = ev.rotationDeg - overlay.rotationDeg
            )
        }
        if (overlay.keyframes.keyframes.isEmpty()) return State.Identity
        val kf = overlay.keyframes.interpolateAt(timeMs)
        return State(
            alpha = kf.opacity.coerceIn(0f, 1f),
            scaleX = kf.scale,
            scaleY = kf.scale,
            transXFrac = kf.translateX,
            transYFrac = kf.translateY,
            rotZDeg = kf.rotationDeg
        )
    }

    /**
     * Full animated state (intro/outro + keyframes) at [timeMs].
     */
    fun fullState(overlay: TextOverlay, timeMs: Long, forExport: Boolean = false): State =
        compute(overlay, timeMs, forExport) + keyframeState(overlay, timeMs)

    /**
     * Cache key for the export path: re-rasterise the sprite only
     * when this changes. Looping animations quantise time to ~40ms
     * buckets so a pulse doesn't force more than ~25 texture uploads
     * per second.
     */
    fun stateKey(overlay: TextOverlay, timeMs: Long): Any {
        val type = normalizeIntro(overlay.animationType)
        val t = if (type == "PULSE" || type == "BOUNCE") {
            val animationStartMs = overlay.animationWindowStartMs ?: overlay.startMs
            animationStartMs + ((timeMs - animationStartMs) / 40L) * 40L
        } else {
            timeMs
        }
        val s = compute(overlay, t, forExport = true)
        return listOf(
            (s.alpha * 255f).toInt(),
            (s.scaleX * 1000f).toInt(),
            (s.scaleY * 1000f).toInt(),
            (s.transXFrac * 10000f).toInt(),
            (s.transYFrac * 10000f).toInt(),
            (s.rotXDeg * 10f).toInt(),
            (s.rotYDeg * 10f).toInt(),
            (s.rotZDeg * 10f).toInt(),
            (s.blurFrac * 10000f).toInt(),
            s.charsToShow ?: -1,
            ((s.staggerProgress ?: -1f) * 1000f).toInt()
        )
    }

    /**
     * [stateKey] plus the keyframe contribution, evaluated at the EXACT
     * frame time. Keyframe time is deliberately NOT quantised: the old
     * 40ms buckets made ~2.4 frames share one sprite at 60fps export,
     * producing visible stutter on fast keyframed text movement. The
     * value-level quantisation below (x10000 / x1000 / x10 casts) still
     * collapses sub-pixel jitter, so the sprite only re-rasterises when
     * the text visibly moved — smooth motion now bakes per-frame into
     * the MP4 at the cost of more texture uploads while text is moving.
     */
    fun stateKeyFull(overlay: TextOverlay, timeMs: Long): Any {
        val base = stateKey(overlay, timeMs)
        val mask = overlay.effectiveMaskAt(timeMs)
        val maskKey = mask?.let {
            listOf(
                it.shape.name,
                (it.centerX * 10000f).toInt(),
                (it.centerY * 10000f).toInt(),
                (it.sizeX * 10000f).toInt(),
                (it.sizeY * 10000f).toInt(),
                (it.feather * 1000f).toInt(),
                (it.opacity * 255f).toInt(),
                it.invert
            )
        }
        if (overlay.textKeyframes.isNotEmpty()) {
            val ev = com.apexstudio.app.domain.model.TextKeyframeEvaluator.evaluate(
                overlay, (timeMs - overlay.startMs).coerceAtLeast(0L)
            )
            return listOf(
                base,
                (ev.x * 10000f).toInt(),
                (ev.y * 10000f).toInt(),
                (ev.sizeScale * 1000f).toInt(),
                (ev.rotationDeg * 10f).toInt(),
                (ev.opacity * 255f).toInt(),
                ev.fontFamily,
                ev.isBold,
                ev.isItalic,
                ev.colorArgb,
                maskKey
            )
        }
        if (overlay.keyframes.keyframes.isEmpty() && maskKey == null) return base
        val kf = overlay.keyframes.interpolateAt(timeMs)
        return listOf(
            base,
            (kf.translateX * 10000f).toInt(),
            (kf.translateY * 10000f).toInt(),
            (kf.scale * 1000f).toInt(),
            (kf.rotationDeg * 10f).toInt(),
            (kf.opacity * 255f).toInt(),
            maskKey
        )
    }

    // ------------------------------------------------------------------
    // Intro / loop
    // ------------------------------------------------------------------

    /** Canonical intro ids; legacy ids from older panels map here. */
    fun normalizeIntro(type: String): String = when (legacyMap(type).uppercase()) {
        "FADE" -> "FADE_IN"
        "POP" -> "POP_SPRING"
        else -> legacyMap(type).uppercase()
    }

    fun normalizeOutro(type: String): String = legacyMap(type).uppercase()

    /**
     * Engine ids the renderer actually implements (canonical plus the
     * legacy aliases normalizeIntro/Outro accept). Used by the preset
     * registry's backward-compat pass-through check.
     */
    private val KNOWN_ENGINE_IDS = setOf(
        "NONE", "FADE_IN", "SLIDE_UP", "SLIDE_DOWN", "SLIDE_LEFT", "SLIDE_RIGHT",
        "SLIDE_BOUNCE", "TYPEWRITER", "POP_SPRING", "BLUR_IN", "ZOOM_IN", "DROP_IN",
        "PULSE", "BOUNCE", "SPIN_IN", "GLITCH_IN", "WAVE_IN",
        "3D_FLIP_X", "FLIP_3D_X", "3D_ROTATE_Y", "ROTATE_3D_Y",
        "3D_DEPTH_WARP", "DEPTH_WARP", "3D_SWING", "SWING_3D",
        "3D_TUMBLE", "TUMBLE_3D", "3D_ISOMETRIC", "ISOMETRIC_3D",
        "SLIDE_LEFT_OUT", "SLIDE_UP_OUT", "SHRINK", "ZOOM_OUT", "BLUR_OUT", "FADE_OUT"
    )

    /** True when [id] is an engine id this renderer can animate. */
    fun isKnownEngineId(id: String): Boolean = id in KNOWN_ENGINE_IDS

    /**
     * Maps legacy animation ids (older projects / template slots) to current
     * engine ids. Unknown ids pass through (uppercased); already-valid engine
     * ids return unchanged.
     */
    fun legacyMap(oldId: String): String = com.apexstudio.app.data.text.TextAnimPresetRegistry.legacyMap(oldId)

    private fun computeIntro(overlay: TextOverlay, timeMs: Long, forExport: Boolean, fittedDurationMs: Long): State {
        val type = normalizeIntro(overlay.animationType)
        if (type == "NONE") return State.Identity
        // Loop intros keep their period (duration = speed); fitted
        // duration only shrinks non-loop entrances on short windows.
        val dur = if (type == "PULSE" || type == "BOUNCE") {
            overlay.animationDurationMs.coerceAtLeast(200L)
        } else {
            fittedDurationMs.coerceAtLeast(50L)
        }
        val animationStartMs = overlay.animationWindowStartMs ?: overlay.startMs
        val elapsed = (timeMs - animationStartMs).coerceAtLeast(0L)
        val p = (elapsed.toFloat() / dur.toFloat()).coerceIn(0f, 1f)
        return when (type) {
            "FADE_IN" -> State(alpha = easeOutCubic(p))
            "SLIDE_UP" -> State(
                alpha = easeOutCubic(p),
                transYFrac = (1f - easeOutCubic(p)) * 0.08f
            )
            "TYPEWRITER" -> {
                val total = overlay.text.length
                val chars = (total * easeOutCubic(p)).toInt().coerceIn(0, total)
                State(charsToShow = chars)
            }
            "POP_SPRING" -> {
                val s = springSettle(p)
                State(
                    alpha = p.coerceIn(0f, 1f),
                    scaleX = 0.3f + 0.7f * s,
                    scaleY = 0.3f + 0.7f * s
                )
            }
            "BLUR_IN" -> State(
                alpha = easeOutCubic(p),
                blurFrac = (1f - easeOutCubic(p)) * 0.035f,
                scaleX = 0.92f + 0.08f * p,
                scaleY = 0.92f + 0.08f * p
            )
            // Enters moving leftwards: starts offset to the RIGHT of
            // its resting point and slides left into place.
            "SLIDE_LEFT" -> State(
                alpha = easeOutCubic(p),
                transXFrac = (1f - easeOutCubic(p)) * 0.10f
            )
            // Enters moving rightwards: starts offset to the LEFT.
            "SLIDE_RIGHT" -> State(
                alpha = easeOutCubic(p),
                transXFrac = -(1f - easeOutCubic(p)) * 0.10f
            )
            "ZOOM_IN" -> {
                val e = easeOutCubic(p)
                State(
                    alpha = e,
                    scaleX = 0.6f + 0.4f * e,
                    scaleY = 0.6f + 0.4f * e
                )
            }
            // Drops from above with the same easeOutBack overshoot
            // family as SLIDE_BOUNCE, on the vertical axis.
            "DROP_IN" -> {
                val settle = easeOutBack(p).coerceIn(-0.2f, 1.2f)
                State(
                    alpha = p.coerceIn(0f, 1f),
                    transYFrac = -(1f - settle) * 0.12f
                )
            }
            "SLIDE_BOUNCE" -> {
                // Rises from below with an easeOutBack overshoot so it
                // pops slightly past its resting point, then settles.
                val settle = easeOutBack(p).coerceIn(-0.2f, 1.2f)
                State(
                    alpha = p.coerceIn(0f, 1f),
                    transYFrac = (1f - settle) * 0.12f
                )
            }
            // Looping accents — run for the whole visible window.
            // The intro duration slider sets the loop period via
            // TextAnimationAssist.loopPeriodMs: the historical
            // default duration (800ms) maps to the original fixed
            // periods (PULSE 1200ms, BOUNCE 900ms), so existing
            // projects render identically and the slider now
            // honestly controls loop speed in preview AND export.
            "PULSE" -> {
                val periodMs = TextAnimationAssist.loopPeriodMs(
                    TextAnimationAssist.Candidate(type, "NONE", dur, 0L)
                ).toFloat()
                val loop = kotlin.math.sin(
                    (timeMs - animationStartMs).toFloat() / periodMs * 2f * kotlin.math.PI.toFloat()
                )
                val s = 1f + 0.05f * loop
                State(scaleX = s, scaleY = s)
            }
            "BOUNCE" -> {
                val periodMs = TextAnimationAssist.loopPeriodMs(
                    TextAnimationAssist.Candidate(type, "NONE", dur, 0L)
                ).toFloat()
                val loop = kotlin.math.abs(
                    kotlin.math.sin(
                        (timeMs - animationStartMs).toFloat() / periodMs * kotlin.math.PI.toFloat()
                    )
                )
                State(transYFrac = -0.02f * loop)
            }
            // Text & Overlay Fix Pack v1.2 additions (21 animations total).
            "SPIN_IN" -> State(
                alpha = p,
                rotZDeg = (1f - easeOutCubic(p)) * 360f,
                scaleX = 0.5f + 0.5f * easeOutCubic(p),
                scaleY = 0.5f + 0.5f * easeOutCubic(p)
            )
            "GLITCH_IN" -> {
                // Deterministic frame-seeded jitter (never random), so
                // preview and export produce identical frames.
                val seed = ((timeMs / 40L) % 7L).toFloat()
                val decay = 1f - p
                State(
                    alpha = p,
                    transXFrac = (seed - 3f) * 0.004f * decay,
                    transYFrac = (3f - seed) * 0.002f * decay,
                    rotZDeg = (seed - 3f) * 1.5f * decay
                )
            }
            "WAVE_IN" -> State(
                alpha = easeOutCubic(p),
                transYFrac = kotlin.math.sin(p * kotlin.math.PI.toFloat()) * -0.03f,
                staggerProgress = p
            )
            // Legacy 3D presets: full perspective rotation in the
            // Compose preview; 2D squash/tilt analogues in export so
            // the MP4 still visibly animates with the same timing.
            "3D_FLIP_X", "FLIP_3D_X" -> if (forExport) State(
                alpha = p,
                scaleY = kotlin.math.sin(p * kotlin.math.PI.toFloat() / 2f).coerceIn(0.01f, 1f),
                scaleX = 0.7f + 0.3f * p
            ) else State(
                alpha = p,
                rotXDeg = (1f - p) * 90f,
                scaleX = 0.6f + 0.4f * p,
                scaleY = 0.6f + 0.4f * p
            )
            "3D_ROTATE_Y", "ROTATE_3D_Y" -> if (forExport) State(
                alpha = p,
                scaleX = kotlin.math.sin(p * kotlin.math.PI.toFloat() / 2f).coerceIn(0.01f, 1f),
                scaleY = 0.7f + 0.3f * p
            ) else State(
                alpha = p,
                rotYDeg = (1f - p) * 90f,
                scaleX = 0.6f + 0.4f * p,
                scaleY = 0.6f + 0.4f * p
            )
            "3D_DEPTH_WARP", "DEPTH_WARP" -> {
                val w = p * p
                if (forExport) State(alpha = p, scaleX = 0.15f + 0.85f * w, scaleY = 0.15f + 0.85f * w)
                else State(
                    alpha = p,
                    scaleX = 0.15f + 0.85f * w,
                    scaleY = 0.15f + 0.85f * w,
                    rotXDeg = (1f - p) * 35f,
                    rotYDeg = (1f - p) * -25f
                )
            }
            "3D_SWING", "SWING_3D" -> {
                val swing = kotlin.math.sin(p * kotlin.math.PI.toFloat() * 2.5f) * (1f - p)
                if (forExport) State(rotZDeg = swing * 15f)
                else State(rotYDeg = swing * 45f, rotZDeg = swing * 15f)
            }
            "3D_TUMBLE", "TUMBLE_3D" -> if (forExport) State(
                alpha = p,
                rotZDeg = (1f - p) * 120f,
                scaleX = 0.4f + 0.6f * p,
                scaleY = 0.4f + 0.6f * p
            ) else State(
                alpha = p,
                rotXDeg = (1f - p) * 120f,
                rotYDeg = (1f - p) * 120f,
                scaleX = 0.4f + 0.6f * p,
                scaleY = 0.4f + 0.6f * p
            )
            "3D_ISOMETRIC", "ISOMETRIC_3D" -> if (forExport) State(
                alpha = p,
                rotZDeg = -8f,
                scaleX = 0.7f + 0.3f * p,
                scaleY = 0.7f + 0.3f * p
            ) else State(
                alpha = p,
                rotXDeg = 25f,
                rotYDeg = -25f,
                scaleX = 0.7f + 0.3f * p,
                scaleY = 0.7f + 0.3f * p
            )
            else -> State.Identity
        }
    }

    // ------------------------------------------------------------------
    // Outro — timed at the END of the overlay's window.
    // ------------------------------------------------------------------

    private fun computeOutro(overlay: TextOverlay, timeMs: Long, fittedDurationMs: Long): State {
        val type = normalizeOutro(overlay.outroAnimationType)
        if (type == "NONE") return State.Identity
        val animationEndMs = overlay.animationWindowEndMs ?: overlay.endMs
        if (animationEndMs == Long.MAX_VALUE) return State.Identity
        val dur = fittedDurationMs.coerceAtLeast(50L)
        val outroStart = animationEndMs - dur
        if (timeMs < outroStart) return State.Identity
        val q = ((timeMs - outroStart).toFloat() / dur.toFloat()).coerceIn(0f, 1f)
        return when (type) {
            "FADE_OUT" -> State(alpha = 1f - easeInCubic(q))
            "SLIDE_DOWN" -> State(
                alpha = 1f - q,
                transYFrac = easeInCubic(q) * 0.08f
            )
            "SHRINK" -> {
                val s = (1f - easeInCubic(q) * 0.92f).coerceIn(0.08f, 1f)
                State(alpha = 1f - q, scaleX = s, scaleY = s)
            }
            "SLIDE_UP" -> State(
                alpha = 1f - q,
                transYFrac = -easeInCubic(q) * 0.08f
            )
            // Exits moving leftwards: resting point -> offset LEFT.
            "SLIDE_LEFT_OUT" -> State(
                alpha = 1f - q,
                transXFrac = -easeInCubic(q) * 0.10f
            )
            "ZOOM_OUT" -> {
                val e = easeInCubic(q)
                State(
                    alpha = 1f - q,
                    scaleX = 1f + 0.4f * e,
                    scaleY = 1f + 0.4f * e
                )
            }
            "BLUR_OUT" -> State(
                alpha = 1f - easeInCubic(q),
                blurFrac = easeInCubic(q) * 0.035f
            )
            else -> State.Identity
        }
    }
}
