package com.apexstudio.app.data.effects

import com.apexstudio.app.data.fx.FxPreset

/**
 * Data-driven Effects Engine: ONE registry for every effect preset that
 * actually renders in preview AND export. The list, categories, favourites /
 * recent ids, custom presets and the apply path all read from here.
 *
 * Each entry wraps the real renderer reference that already drives both
 * preview (FxGlEffect via manualFxOverride) and export (ExportVideoEffectLayers
 * reads the same ProjectFxSettings). Presets with no real renderer are never
 * listed, so the count is honest.
 */
enum class EffectCategory(val id: String, val label: String) {
    COLOUR("colour", "Colour"),
    LIGHT("light", "Light & Optics"),
    GLITCH("glitch", "Glitch & Digital"),
    RETRO("retro", "Retro & Film"),
    MOTION("motion", "Blur & Motion"),
    STYLIZE("stylize", "Stylize & Art"),
    ANIMATED("animated", "Animated"),
    PARTICLES("particles", "Particles"),
    CREATOR("creator", "Creator Pack")
}

data class EffectParameter(
    val key: String,
    val label: String,
    val min: Float,
    val max: Float,
    val default: Float
) {
    val isValid: Boolean get() = min < max && default in min..max
    fun clamp(value: Float): Float = value.coerceIn(min, max)
}

/** Which download pack owns an effect. [NONE] means always available. */
enum class EffectPack(val id: String, val label: String) {
    NONE("none", "Built-in"),
    PRINCE_LIBRARY("prince_library", "1632 Effects Library"),
    CREATOR("creator", "Creator Pack")
}

/** Render implementation reference shared by preview and export. */
enum class EffectRenderer(val id: String) {
    /** FxGlEffect shader program (preview) + Media3 export overlay. */
    FX_GL_EFFECT("fx_gl_effect"),
    /** Pack GLSL program from PackEffectsRegistry. */
    PACK_GLSL("pack_glsl")
}

data class EffectDefinition(
    val id: String,
    val name: String,
    val category: EffectCategory,
    val parameters: List<EffectParameter>,
    val pack: EffectPack,
    val renderer: EffectRenderer,
    val fxPreset: FxPreset? = null,
    val tags: List<String> = emptyList(),
    /** True only when the renderer exists in BOTH preview and export paths. */
    val rendersInPreviewAndExport: Boolean = true
) {
    val primaryParameter: EffectParameter get() = parameters.first()

    companion object {
        fun intensityRange(default: Float = 0.85f): List<EffectParameter> = listOf(
            EffectParameter("intensity", "Intensity", 0f, 1f, default),
            EffectParameter("speed", "Speed", 0.25f, 3f, 1f)
        )
    }
}

object EffectsEngine {
    /** Stable mapping from the existing FX category names to engine categories. */
    private fun categoryFor(preset: FxPreset): EffectCategory = when (preset.category) {
        "Light & Optics" -> EffectCategory.LIGHT
        "Glitch & Digital" -> EffectCategory.GLITCH
        "Retro & Film" -> EffectCategory.RETRO
        "Blur & Motion" -> EffectCategory.MOTION
        "Stylize & Art" -> EffectCategory.STYLIZE
        "Animated" -> EffectCategory.ANIMATED
        "Particles" -> EffectCategory.PARTICLES
        "Creator Pack" -> EffectCategory.CREATOR
        else -> EffectCategory.COLOUR
    }

    /**
     * Every FxPreset is a real fragment shader rendered by FxGlEffect in
     * preview and baked by the same effect in export, so all of them migrate.
     */
    val definitions: List<EffectDefinition> = FxPreset.values().map { preset ->
        val pack = if (preset.category == "Creator Pack") EffectPack.CREATOR else EffectPack.NONE
        EffectDefinition(
            id = preset.id,
            name = preset.label,
            category = categoryFor(preset),
            parameters = EffectDefinition.intensityRange(),
            pack = pack,
            renderer = EffectRenderer.FX_GL_EFFECT,
            fxPreset = preset,
            tags = listOf(preset.category.lowercase())
        )
    }

    val migratedCount: Int get() = definitions.size

    fun byId(id: String?): EffectDefinition? =
        if (id == null) null else definitions.firstOrNull { it.id == id }

    fun byCategory(category: EffectCategory?): List<EffectDefinition> =
        if (category == null) definitions else definitions.filter { it.category == category }

    fun search(query: String, category: EffectCategory? = null): List<EffectDefinition> {
        val base = byCategory(category)
        val q = query.trim().lowercase()
        if (q.isEmpty()) return base
        return base.filter { def ->
            def.name.lowercase().contains(q) ||
                def.id.lowercase().contains(q) ||
                def.tags.any { it.contains(q) }
        }
    }

    fun categoriesPresent(): List<EffectCategory> =
        EffectCategory.values().filter { cat -> definitions.any { it.category == cat } }

    /** Ids of downloadable pack effects that are not yet available offline. */
    fun requiresDownload(def: EffectDefinition, downloadedPackIds: Set<String>): Boolean =
        def.pack != EffectPack.NONE && def.pack.id !in downloadedPackIds

    /** Guard so an unavailable pack effect can never be fake-applied. */
    fun canApply(id: String?, downloadedPackIds: Set<String>): Boolean {
        val def = byId(id) ?: return false
        return def.rendersInPreviewAndExport && !requiresDownload(def, downloadedPackIds)
    }

    /** Clamp user parameters to registry ranges before applying. */
    fun normalizedParameters(def: EffectDefinition, values: Map<String, Float>): Map<String, Float> =
        def.parameters.associate { p -> p.key to p.clamp(values[p.key] ?: p.default) }
}

/** A user-saved effect + parameter set. Persisted through CustomEffectPresetStore. */
data class CustomEffectPreset(
    val id: String,
    val name: String,
    val effectId: String,
    val parameters: Map<String, Float>,
    val createdAtMs: Long = 0L
) {
    fun isValid(): Boolean = name.isNotBlank() && EffectsEngine.byId(effectId) != null
}
