package com.apexstudio.app.data.transition

import com.apexstudio.app.data.gl.PackedTransitionGlEffect
import com.apexstudio.app.domain.model.CustomTransitionPreset

/**
 * Categories used by the unified transition engine. This is the single
 * vocabulary shared by the picker, the preview and the export plan.
 */
enum class TransitionEngineCategory(val label: String) {
    DISSOLVE("Dissolve & Fade"),
    WIPE("Wipe & Reveal"),
    MOTION("Motion & Slide"),
    EFFECTS("Glitch & FX"),
    GL_PRO("GL Pro")
}

/** Which renderer produces the frames for a preset. */
enum class TransitionRenderer { BUILTIN, GL_PRO }

/** A user-adjustable numeric parameter of a preset. */
data class TransitionParameterSpec(
    val key: String,
    val label: String,
    val min: Float,
    val max: Float,
    val step: Float,
    val defaultValue: Float,
    val unit: String = ""
)

/** Everything the picker hands to the ViewModel for one junction. */
data class TransitionApplyOptions(
    val type: String,
    val durationMs: Long,
    val intensity: Float,
    val direction: String?,
    val customPresetId: String? = null
)

/** Which side of the selected clip the picker edits. */
enum class TransitionSide { START, FINISH }

/**
 * One real transition definition.
 *
 * A builtin preset is rendered by the packed builtin shader branch
 * ([PackedTransitionGlEffect.builtinTypeIndex]) and its CPU replica in
 * [com.apexstudio.app.data.gl.TransitionCompositeMath]. A GL_PRO preset is a
 * bundled gl-transitions shader rendered by
 * [com.apexstudio.app.data.gl.PackedTransitionGlEffect] / the picker GL
 * renderer. Every preset here has a real renderer; there are no static or
 * placeholder entries.
 */
data class TransitionPreset(
    val id: String,
    val name: String,
    val category: TransitionEngineCategory,
    val description: String,
    val renderer: TransitionRenderer,
    /** gl-transitions shader id without the `glpro_` prefix, for GL_PRO. */
    val shaderId: String? = null,
    val defaultDurationMs: Long,
    val tags: List<String> = emptyList(),
    /** Legacy ids/aliases that resolve to this preset. */
    val aliases: List<String> = emptyList(),
    val supportsIntensity: Boolean = true,
    val supportsDirection: Boolean = false,
    /** Easing metadata for the preset (the packed builtin branches use their own curve). */
    val easing: String = "Smooth",
    /** Directional presets only: direction key -> real preset id variant. */
    val directionVariants: Map<String, String> = emptyMap(),
    /** Extra shader parameters (GL_PRO); informational, defaults come from manifest. */
    val parameters: List<TransitionParameterSpec> = emptyList()
) {
    val builtinTypeIndex: Int?
        get() = if (renderer == TransitionRenderer.BUILTIN) {
            PackedTransitionGlEffect.builtinTypeIndex(id)
        } else {
            null
        }

    fun label(): String = name
}

/**
 * A transition after resolution: the effective preset (including any
 * direction variant), the clamped values, and enough metadata for the
 * preview and the export plan to agree exactly.
 */
data class ResolvedTransition(
    val preset: TransitionPreset,
    /** Preset id the junction stored before direction resolution. */
    val requestedTypeId: String?,
    /** Preset id used for export/preview (direction variant already applied). */
    val effectiveTypeId: String,
    val basePresetId: String,
    val durationMs: Long,
    val intensity: Float,
    val direction: String?,
    val easing: String?,
    val customPresetId: String?,
    val isCustom: Boolean,
    /** True when an old/unknown id was replaced by the safe fallback. */
    val legacyMapped: Boolean
) {
    /** The id stored on [com.apexstudio.app.domain.model.ClipTransition.type]. */
    val exportTypeId: String get() = effectiveTypeId
}

/** Everything preview and export need for one boundary at one progress. */
data class TransitionRenderRequest(
    val presetId: String,
    val glShaderId: String?,
    val builtinTypeIndex: Int?,
    val durationMs: Long,
    val intensity: Float,
    val width: Int,
    val height: Int
)

object TransitionEngine {
    const val MIN_DURATION_MS = 80L
    const val MAX_DURATION_MS = 3_000L
    const val MIN_INTENSITY = 0f
    const val MAX_INTENSITY = 1f
    const val DEFAULT_INTENSITY = 1f

    fun clampDurationMs(requestedMs: Long): Long {
        if (requestedMs < MIN_DURATION_MS) return 0L
        return requestedMs.coerceAtMost(MAX_DURATION_MS)
    }

    fun clampIntensity(requested: Float): Float {
        if (!requested.isFinite()) return DEFAULT_INTENSITY
        return requested.coerceIn(MIN_INTENSITY, MAX_INTENSITY)
    }

    private fun normalizedDirection(preset: TransitionPreset, direction: String?): String? =
        direction?.trim()?.lowercase()
            ?.takeIf { preset.supportsDirection && it in preset.directionVariants }

    fun resolveDirection(preset: TransitionPreset, direction: String?): TransitionPreset {
        val key = normalizedDirection(preset, direction) ?: return preset
        val variantId = preset.directionVariants[key] ?: return preset
        return byIdOrNull(variantId) ?: preset
    }

    /**
     * Canonical base preset + direction for a stored type. Directional
     * variants (e.g. a legacy "wipe_right" id, or a base+direction pair)
     * normalize to the family base ("wipe_left") plus the direction key
     * that selects the effective variant, so junctions always store the
     * same representation and the picker highlights the effective preset.
     */
    fun canonicalBaseAndDirection(type: String, direction: String?): Pair<String, String?> {
        val preset = byIdOrNull(type) ?: return type to direction
        val dir = normalizedDirection(preset, direction)
        val effective = if (dir == null) preset else resolveDirection(preset, dir)
        val family = familyBaseFor(effective.id)
        return if (family != null) family else preset.id to if (preset.directionVariants.containsKey(dir)) dir else null
    }

    /** First builtin in catalogue order whose direction map produces [variantId]. */
    private fun familyBaseFor(variantId: String): Pair<String, String>? {
        for (base in builtins()) {
            if (!base.supportsDirection) continue
            for ((key, variant) in base.directionVariants) {
                if (variant == variantId) return base.id to key
            }
        }
        return null
    }

    /**
     * Resolve a junction (or custom preset) into a [ResolvedTransition].
     * Returns null for "none"/blank. Unknown ids fall back to
     * [cross_dissolve] and set [ResolvedTransition.legacyMapped] so callers
     * can still render and persist a valid transition.
     */
    fun resolve(
        type: String?,
        durationMs: Long,
        intensity: Float,
        direction: String?,
        easing: String?,
        customPresets: List<CustomTransitionPreset> = emptyList()
    ): ResolvedTransition? {
        if (type.isNullOrBlank() || type.equals("none", ignoreCase = true)) return null
        val custom = customPresets.firstOrNull { it.id == type }
        val baseId = custom?.basePresetId ?: type
        val preset = byIdOrNull(baseId) ?: byIdOrNull(type) ?: crossDissolve()
        val effectiveDuration = if (custom != null) custom.durationMs else durationMs
        val effectiveIntensity = if (custom != null) custom.intensity else intensity
        val requestedDirection = if (custom != null) custom.direction else direction
        val effectiveDirection = normalizedDirection(preset, requestedDirection)
        val effectiveEasing = if (custom != null) null else easing
        val effectivePreset = resolveDirection(preset, effectiveDirection)
        return ResolvedTransition(
            preset = effectivePreset,
            requestedTypeId = type,
            effectiveTypeId = effectivePreset.id,
            basePresetId = preset.id,
            durationMs = clampDurationMs(effectiveDuration),
            intensity = if (preset.supportsIntensity) clampIntensity(effectiveIntensity) else DEFAULT_INTENSITY,
            direction = effectiveDirection?.takeIf { it.isNotBlank() },
            easing = effectiveEasing ?: effectivePreset.easing,
            customPresetId = custom?.id,
            isCustom = custom != null,
            legacyMapped = preset.id == crossDissolve().id &&
                type !in knownIds() &&
                custom == null
        )
    }

    fun resolveOrFallback(
        type: String?,
        durationMs: Long,
        intensity: Float,
        direction: String?,
        easing: String?,
        customPresets: List<CustomTransitionPreset> = emptyList()
    ): ResolvedTransition = resolve(
        type, durationMs, intensity, direction, easing, customPresets
    ) ?: resolve(
        crossDissolve().id, durationMs, intensity, direction, easing, customPresets
    )!!

    /** Pure preview/export request derived only from [ResolvedTransition]. */
    fun renderRequest(resolved: ResolvedTransition, width: Int, height: Int): TransitionRenderRequest {
        val preset = resolved.preset
        return TransitionRenderRequest(
            presetId = preset.id,
            glShaderId = preset.shaderId,
            builtinTypeIndex = preset.builtinTypeIndex,
            durationMs = resolved.durationMs,
            intensity = resolved.intensity,
            width = width.coerceAtLeast(1),
            height = height.coerceAtLeast(1)
        )
    }

    /** Preview request: same fields, same source, as export. */
    fun previewRequest(resolved: ResolvedTransition, width: Int, height: Int): TransitionRenderRequest =
        renderRequest(resolved, width, height)

    /** Export request: same fields, same source, as preview. */
    fun exportRequest(resolved: ResolvedTransition, width: Int, height: Int): TransitionRenderRequest =
        renderRequest(resolved, width, height)

    fun crossDissolve(): TransitionPreset = builtins().first { it.id == "cross_dissolve" }

    fun byIdOrNull(id: String?): TransitionPreset? = TransitionPresetLibrary.byIdOrNull(id)

    fun knownIds(): Set<String> = builtins().flatMap { listOf(it.id) + it.aliases }.toSet()

    fun builtins(): List<TransitionPreset> = BuiltinPresets.ALL

    fun glProPresets(): List<TransitionPreset> = TransitionPresetLibrary.glProPresets()

    fun allPresets(): List<TransitionPreset> = TransitionPresetLibrary.allPresets()

    /** Featured order required by the picker: Dissolve, Fade Black, Fade White, Wipe Vertical, Wipe Radial. */
    fun featuredIds(): List<String> = listOf(
        "cross_dissolve",
        "fade_black",
        "fade_white",
        "wipe_up",
        "clock_wipe"
    )

    fun gridPresets(customPresets: List<CustomTransitionPreset> = emptyList()): List<TransitionPreset> {
        val featuredOrder = featuredIds()
        val featuredIds = featuredOrder.toSet()
        val featured = featuredOrder.mapNotNull { byIdOrNull(it) }
        val rest = allPresets().filter { preset ->
            preset.id !in featuredIds &&
                (familyBaseFor(preset.id)?.first?.let { it == preset.id } ?: true)
        }
        return featured + rest
    }
}

/**
 * The 20 built-in transitions that have both a packed GLSL branch and a CPU
 * replica. These are the real catalogue behind the picker; the old generated
 * 560-entry catalogue is not exposed because its variants do not have
 * packed shader branches.
 */
internal object BuiltinPresets {
    private val wipeDirections = mapOf(
        "left" to "wipe_left",
        "right" to "wipe_right",
        "up" to "wipe_up",
        "down" to "wipe_down"
    )
    private val slideDirections = mapOf(
        "left" to "slide_left",
        "right" to "slide_right",
        "up" to "slide_up"
    )

    private fun preset(
        id: String,
        name: String,
        category: TransitionEngineCategory,
        description: String,
        durationMs: Long,
        tags: List<String> = emptyList(),
        aliases: List<String> = emptyList(),
        supportsDirection: Boolean = false,
        variants: Map<String, String> = emptyMap()
    ) = TransitionPreset(
        id = id,
        name = name,
        category = category,
        description = description,
        renderer = TransitionRenderer.BUILTIN,
        defaultDurationMs = durationMs,
        tags = tags,
        aliases = aliases,
        supportsDirection = supportsDirection,
        directionVariants = variants
    )

    private val easingOverrides = mapOf(
        "fade_white" to "Beat",
        "zoom_blur" to "Cubic",
        "slide_left" to "Snap",
        "slide_right" to "Snap",
        "slide_up" to "Snap",
        "glitch" to "Beat",
        "light_leak" to "Beat",
        "cross_blur" to "Smooth",
        "doorway" to "Cubic",
        "pixelize" to "Smooth",
        "crosswarp" to "Cubic"
    )

    val ALL: List<TransitionPreset> = listOf(
        preset(
            "ghost_dissolve", "Ghost Dissolve", TransitionEngineCategory.DISSOLVE,
            "Smooth dissolve with a staggered ghost echo trail.", 600L,
            tags = listOf("New"), aliases = listOf("ghost"),
            supportsDirection = false
        ),
        preset(
            "diamond_wipe", "Diamond Mask Wipe", TransitionEngineCategory.WIPE,
            "Feathered geometric diamond wipe opening from the center.", 700L,
            tags = listOf("New"), aliases = listOf("diamond", "tr_wip_diamond"),
            supportsDirection = false
        ),
        preset(
            "cross_dissolve", "Cross Dissolve", TransitionEngineCategory.DISSOLVE,
            "Timeless cinematic blend mixing outgoing and incoming frames.", 600L,
            tags = listOf("Popular"), aliases = listOf("cross", "dissolve")
        ),
        preset(
            "fade_black", "Fade to Black", TransitionEngineCategory.DISSOLVE,
            "Dips to complete black between shots for scene changes and chapters.", 700L,
            tags = listOf("Cinematic"), aliases = listOf("dip_black")
        ),
        preset(
            "fade_white", "Flash to White", TransitionEngineCategory.DISSOLVE,
            "High-energy white flash cut for beat drops and action edits.", 400L,
            tags = listOf("Energetic", "Trending"), aliases = listOf("flash", "dip_white")
        ),
        preset(
            "wipe_left", "Wipe Left", TransitionEngineCategory.WIPE,
            "Horizontal feathered wipe from right to left.", 500L,
            aliases = listOf("wipe"), supportsDirection = true, variants = wipeDirections
        ),
        preset(
            "wipe_right", "Wipe Right", TransitionEngineCategory.WIPE,
            "Horizontal feathered wipe from left to right.", 500L,
            supportsDirection = true, variants = wipeDirections
        ),
        preset(
            "wipe_up", "Wipe Up", TransitionEngineCategory.WIPE,
            "Vertical curtain reveal from bottom to top.", 500L,
            supportsDirection = true, variants = wipeDirections
        ),
        preset(
            "wipe_down", "Wipe Down", TransitionEngineCategory.WIPE,
            "Vertical curtain reveal from top to bottom.", 500L,
            supportsDirection = true, variants = wipeDirections
        ),
        preset(
            "clock_wipe", "Clock Wipe", TransitionEngineCategory.WIPE,
            "Radial clock-hand sweep revealing the incoming shot in a 360-degree arc.", 600L,
            tags = listOf("Creative"), aliases = listOf("radial_wipe", "circle")
        ),
        preset(
            "zoom_blur", "Zoom Push", TransitionEngineCategory.MOTION,
            "Kinetic optical zoom with radial blur blending the transition.", 450L,
            tags = listOf("Trending"), aliases = listOf("zoom", "zoom_push")
        ),
        preset(
            "slide_left", "Slide Left", TransitionEngineCategory.MOTION,
            "Kinetic push slide carrying the outgoing clip left.", 450L,
            aliases = listOf("slide"),
            supportsDirection = true, variants = slideDirections
        ),
        preset(
            "slide_right", "Slide Right", TransitionEngineCategory.MOTION,
            "Kinetic push slide carrying the outgoing clip right.", 450L,
            supportsDirection = true, variants = slideDirections
        ),
        preset(
            "slide_up", "Slide Up", TransitionEngineCategory.MOTION,
            "Vertical push slide with elastic momentum.", 450L,
            supportsDirection = true, variants = slideDirections
        ),
        preset(
            "glitch", "Digital Glitch", TransitionEngineCategory.EFFECTS,
            "Cyberpunk glitch with scanline displacement and RGB split.", 400L,
            tags = listOf("Cyberpunk")
        ),
        preset(
            "light_leak", "Light Leak", TransitionEngineCategory.EFFECTS,
            "Warm anamorphic lens flare bleeding through the cut.", 650L,
            tags = listOf("Vintage", "Film")
        ),
        preset(
            "cross_blur", "Cross Blur", TransitionEngineCategory.DISSOLVE,
            "Dreamy defocus blend where both shots melt together.", 600L,
            tags = listOf("New"), aliases = listOf("blur")
        ),
        preset(
            "doorway", "Doorway", TransitionEngineCategory.MOTION,
            "3D doorway swing opening onto the next scene.", 700L,
            tags = listOf("New")
        ),
        preset(
            "pixelize", "Pixelize", TransitionEngineCategory.EFFECTS,
            "Retro mosaic dissolve that breaks into pixels and reforms.", 600L,
            tags = listOf("New")
        ),
        preset(
            "crosswarp", "Cross Warp", TransitionEngineCategory.EFFECTS,
            "Warp-speed sweep where both shots bow past each other.", 650L,
            tags = listOf("New")
        )
    ).map { it.copy(easing = easingOverrides[it.id] ?: "Smooth") }

    fun byId(id: String?): TransitionPreset? =
        ALL.firstOrNull { it.id.equals(id, ignoreCase = true) }
            ?: ALL.firstOrNull { it.aliases.any { alias -> alias.equals(id, ignoreCase = true) } }
}
