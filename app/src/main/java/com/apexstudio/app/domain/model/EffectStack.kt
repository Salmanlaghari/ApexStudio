package com.apexstudio.app.domain.model

/**
 * The per-clip effect stack shown to the user as "Effects on this clip".
 *
 * A clip's [MediaClip.workspaceEffects] list IS the stack: effects render
 * top to bottom (list order) through the one canonical preview/export
 * renderer (`WorkspaceEffectGlEffect.createEffects`), so reordering the
 * list reorders the render in both places — there is no preview-only path.
 * This file only adds the plain-language catalog and the pure list
 * operations the stack panel needs; it does not add a second effect model.
 *
 * Scope, honestly: the stack covers every effect the shared renderer can
 * apply to one clip (fun effects, glow/glitch effects and colour looks).
 * The whole-video FX tool, body effects and the colour grade panel are
 * separate tools and are not stack rows yet.
 */
object EffectStack {
    /** Same cap the apply boundary and export preflight already enforce. */
    const val MAX_EFFECTS_PER_CLIP = 16

    /** One pickable effect, explained in one plain line. */
    data class CatalogEntry(
        val id: String,
        val label: String,
        val description: String,
        val group: String
    )

    const val GROUP_FUN = "Fun effects"
    const val GROUP_GLOW = "Glow & glitch"
    const val GROUP_COLOUR = "Colour looks"
    const val GROUP_LENS = "Lens"

    private val staticEntries: List<CatalogEntry> = listOf(
        entry(WorkspaceEffectPresets.MONO, GROUP_FUN, "Turns the clip black and white"),
        entry(WorkspaceEffectPresets.WARM, GROUP_FUN, "Adds a warm, sunny colour"),
        entry(WorkspaceEffectPresets.PIXELATE, GROUP_FUN, "Makes the picture blocky, like big pixels"),
        entry(WorkspaceEffectPresets.CARTOON, GROUP_FUN, "Flat colours with drawn outlines, like a cartoon"),
        entry(WorkspaceEffectPresets.BUBBLE, GROUP_FUN, "Floating glass bubbles over the picture"),
        entry(WorkspaceEffectPresets.HEARTS, GROUP_FUN, "Floating hearts over the picture"),
        entry(WorkspaceEffectPresets.HEARTBEAT, GROUP_FUN, "A gentle pulse, like a heartbeat"),
        entry(WorkspaceEffectPresets.ICE, GROUP_FUN, "Cold, frosty blue tint"),
        entry(WorkspaceEffectPresets.SPLIT_2, GROUP_FUN, "Shows the same clip in 2 tiles side by side"),
        entry(WorkspaceEffectPresets.SPLIT_3, GROUP_FUN, "Shows the same clip in 3 tiles side by side"),
        entry(WorkspaceEffectPresets.VFX_CHROMATIC_SPLIT, GROUP_GLOW, "Splits colours apart at the edges"),
        entry(WorkspaceEffectPresets.VFX_SCAN_GLITCH, GROUP_GLOW, "Broken-screen glitch lines"),
        entry(WorkspaceEffectPresets.VFX_LIGHT_LEAK, GROUP_GLOW, "Soft light spilling in, like an old camera"),
        entry(WorkspaceEffectPresets.VFX_VIGNETTE, GROUP_GLOW, "Darkens the corners so the centre stands out"),
        entry(WorkspaceEffectPresets.VFX_EDGE_GLOW, GROUP_GLOW, "Glowing outlines around shapes"),
        entry(WorkspaceEffectPresets.NEON_GLOW, GROUP_GLOW, "Neon cyan-violet edge glow with bright bloom"),
        entry(WorkspaceEffectPresets.CINEMATIC_FILM, GROUP_GLOW, "Teal-orange film look with grain and vignette"),
        entry(WorkspaceEffectPresets.SOFT_BOKEH, GROUP_GLOW, "Soft blurred highlights with a gentle glow"),
        entry(WorkspaceEffectPresets.CYBERPUNK_GLOW, GROUP_GLOW, "Magenta shadows, cyan highlights, neon edges"),
        entry(WorkspaceEffectPresets.SMOKE_FOG, GROUP_GLOW, "Moving fog, thicker near the bottom of the frame"),
        entry(WorkspaceEffectPresets.PORTRAIT_ENHANCE, GROUP_GLOW, "Soft skin-friendly smoothing and gentle highlight lift"),
        entry(WorkspaceEffectPresets.BACKGROUND_BLUR, GROUP_GLOW, "Focus blur: centre sharp, edges soft"),
        entry(WorkspaceEffectPresets.DRAMATIC_LIGHTING, GROUP_GLOW, "Strong contrast lighting with dark vignette"),
        entry(WorkspaceEffectPresets.COLOUR_ADJUST, GROUP_COLOUR, "Sirf colour badlo: roshni, contrast, rang, garam-thanda"),
        entry(WorkspaceEffectPresets.DASH_MAGNIFIER, GROUP_LENS, "Animated dashed lens that magnifies inside and blurs outside"),
        entry(WorkspaceEffectPresets.FX_1994, GROUP_GLOW, "Vintage 90s camcorder look: warm crush, soft grain, muted highlights"),
        entry(WorkspaceEffectPresets.FX_3D_GLASSES, GROUP_GLOW, "Anaglyph chromatic split — red/cyan edge separation like 3D glasses"),
        entry(WorkspaceEffectPresets.FX_ACID_BLOTTER, GROUP_GLOW, "Psychedelic neon saturation with magenta-cyan edge bloom"),
        entry(WorkspaceEffectPresets.FX_APP_WINDOW, GROUP_FUN, "Windowed frame: clip shown in side-by-side tiles like an app preview"),
        entry(WorkspaceEffectPresets.FX_AURA, GROUP_GLOW, "Edge glow around shapes with soft bloom, keeps centre sharp"),
        entry(WorkspaceEffectPresets.FX_BLURRED, GROUP_GLOW, "Animated layered fog, thicker toward the bottom — soft atmospheric blur"),
        entry(WorkspaceEffectPresets.FX_CAMERA_SHAKE, GROUP_GLOW, "Broken-screen glitch lines with displaced color channels")
    )

    /**
     * The picker catalog: the static entries plus every filter-look preset,
     * de-duplicated by id (several colour looks are declared in both places,
     * so the first description wins). The resulting id set is exactly
     * [WorkspaceEffectPresets.all]; the test pins that, so a new preset that
     * is missing from the catalog fails CI rather than hiding from the grid.
     */
    val catalog: List<CatalogEntry> = (staticEntries + WorkspaceFilterPresets.all.map {
        CatalogEntry(it.id, it.label, it.description, GROUP_COLOUR)
    }).distinctBy { it.id }

    private fun entry(id: String, group: String, description: String) =
        CatalogEntry(id, WorkspaceEffectPresets.label(id), description, group)

    fun catalogEntry(id: String): CatalogEntry? = catalog.firstOrNull { it.id == id }

    /** Plain one-line explanation for a stack row; never empty. */
    fun describe(id: String): String =
        catalogEntry(id)?.description ?: "Effect on this clip"

    fun canAdd(stack: List<WorkspaceEffect>): Boolean = stack.size < MAX_EFFECTS_PER_CLIP

    /**
     * Append [id] as a new bottom row covering [startMs]..[endMs].
     * Returns the stack unchanged when full or when [id] is not a real
     * stackable effect, so the UI can never build an unrenderable row.
     * When [durationMs] (the source length) is known, [endMs] is clamped
     * to it — callers pass the raw trim end, which can be the
     * `Long.MAX_VALUE` "to end of source" sentinel, and a row ending past
     * the source fails `hasValidParameters(durationMs)` and would block
     * Apply/export while enabled.
     */
    fun added(
        stack: List<WorkspaceEffect>,
        id: String,
        startMs: Long,
        endMs: Long,
        durationMs: Long? = null
    ): List<WorkspaceEffect> {
        val effectiveEndMs = if (durationMs != null && durationMs > 0L) {
            endMs.coerceAtMost(durationMs)
        } else endMs
        if (!canAdd(stack) || id !in WorkspaceEffectPresets.all || startMs < 0L ||
            effectiveEndMs <= startMs
        ) return stack
        return stack + WorkspaceEffect(id = id, startMs = startMs, endMs = effectiveEndMs)
    }

    fun removedAt(stack: List<WorkspaceEffect>, index: Int): List<WorkspaceEffect> =
        if (index in stack.indices) stack.filterIndexed { i, _ -> i != index } else stack

    /** Move the row at [from] to [to]; out-of-range moves change nothing. */
    fun moved(stack: List<WorkspaceEffect>, from: Int, to: Int): List<WorkspaceEffect> {
        if (from !in stack.indices || to !in stack.indices || from == to) return stack
        val next = stack.toMutableList()
        next.add(to, next.removeAt(from))
        return next
    }

    fun withEnabled(
        stack: List<WorkspaceEffect>,
        index: Int,
        enabled: Boolean
    ): List<WorkspaceEffect> =
        if (index in stack.indices) {
            stack.mapIndexed { i, effect -> if (i == index) effect.copy(enabled = enabled) else effect }
        } else stack

    /** Strength 0..1; non-finite input keeps the previous strength. */
    fun withIntensity(
        stack: List<WorkspaceEffect>,
        index: Int,
        intensity: Float
    ): List<WorkspaceEffect> {
        if (index !in stack.indices || !intensity.isFinite()) return stack
        return stack.mapIndexed { i, effect ->
            if (i == index) effect.copy(intensity = intensity.coerceIn(0f, 1f)) else effect
        }
    }
}
