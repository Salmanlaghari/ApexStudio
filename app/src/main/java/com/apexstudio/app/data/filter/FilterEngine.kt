package com.apexstudio.app.data.filter

/**
 * Data-driven Filter Engine: one registry for every filter preset that
 * actually renders in preview AND export. LUT filters render through
 * LutFilterGlEffect in preview and the same LUT in export; adjustment
 * filters render through the shared color-matrix path. Presets without a
 * real renderer are never listed, so the count stays honest.
 */
enum class FilterEngineCategory(val id: String, val label: String) {
    GENERAL("general", "General"),
    CINEMATIC("cinematic", "Cinematic"),
    VINTAGE("vintage", "Vintage"),
    WARM("warm", "Warm"),
    COOL("cool", "Cool"),
    BLACK_WHITE("bw", "Black & White"),
    CREATOR("creator", "Creator Essentials"),
    ADJUSTMENT("adjustment", "Adjustments")
}

data class FilterParameter(
    val key: String,
    val label: String,
    val min: Float,
    val max: Float,
    val default: Float
) {
    val isValid: Boolean get() = min.isFinite() && max.isFinite() && default.isFinite() && min < max && default in min..max
    fun clamp(value: Float): Float {
        if (!value.isFinite()) return default
        val safeMin = if (min <= max) min else max
        val safeMax = if (min <= max) max else min
        return value.coerceIn(safeMin, safeMax)
    }
}

enum class FilterPack(val id: String, val label: String) {
    NONE("none", "Bundled"),
    DOWNLOADED("downloaded", "Downloaded")
}

enum class FilterRenderer(val id: String) {
    LUT_GL_EFFECT("lut_gl_effect"),
    COLOR_MATRIX("color_matrix")
}

data class FilterDefinition(
    val id: String,
    val name: String,
    val category: FilterEngineCategory,
    val parameters: List<FilterParameter>,
    val pack: FilterPack,
    val renderer: FilterRenderer,
    val filterPreset: FilterPreset? = null,
    val rendersInPreviewAndExport: Boolean = true
) {
    companion object {
        fun intensityParam(default: Float = 0.85f): FilterParameter =
            FilterParameter("intensity", "Intensity", 0f, 1f, default)
    }
}

object FilterEngine {
    // Definitions depend only on the preset list. Cache the last mapping so
    // repeated lookups (byId/search/byCategory) do not rebuild it.
    private var cachedInput: List<FilterPreset>? = null
    private var cachedDefinitions: List<FilterDefinition> = emptyList()

    private fun categoryFor(name: String): FilterEngineCategory = when (name.lowercase()) {
        "cinematic" -> FilterEngineCategory.CINEMATIC
        "vintage" -> FilterEngineCategory.VINTAGE
        "warm" -> FilterEngineCategory.WARM
        "cool" -> FilterEngineCategory.COOL
        "black & white" -> FilterEngineCategory.BLACK_WHITE
        "creator essentials" -> FilterEngineCategory.CREATOR
        else -> FilterEngineCategory.GENERAL
    }

    @Synchronized
    fun definitions(presets: List<FilterPreset>): List<FilterDefinition> {
        val cached = cachedInput
        if (cached != null && cached == presets) return cachedDefinitions
        // Duplicate ids are dropped (first one wins) so every definition id is unique.
        val built = presets.distinctBy { it.id }.map { preset ->
            val pack = if (preset.asset.startsWith("downloaded-lut://", ignoreCase = true)) {
                FilterPack.DOWNLOADED
            } else {
                FilterPack.NONE
            }
            FilterDefinition(
                id = preset.id,
                name = preset.name,
                category = categoryFor(preset.category),
                parameters = listOf(FilterDefinition.intensityParam()),
                pack = pack,
                renderer = FilterRenderer.LUT_GL_EFFECT,
                filterPreset = preset
            )
        }
        cachedInput = presets.toList()
        cachedDefinitions = built
        return built
    }

    fun byId(id: String?, presets: List<FilterPreset>): FilterDefinition? =
        if (id == null) null else definitions(presets).firstOrNull { it.id == id }

    fun byCategory(category: FilterEngineCategory?, presets: List<FilterPreset>): List<FilterDefinition> {
        val base = definitions(presets)
        return if (category == null) base else base.filter { it.category == category }
    }

    fun search(
        query: String?,
        presets: List<FilterPreset>,
        category: FilterEngineCategory? = null
    ): List<FilterDefinition> {
        val base = byCategory(category, presets)
        val q = query?.trim()?.lowercase().orEmpty()
        if (q.isEmpty()) return base
        return base.filter { def ->
            def.name.lowercase().contains(q) || def.id.lowercase().contains(q)
        }
    }

    fun requiresDownload(def: FilterDefinition, downloadedIds: Set<String>): Boolean =
        def.pack == FilterPack.DOWNLOADED && def.id !in downloadedIds

    fun canApply(id: String?, presets: List<FilterPreset>, downloadedIds: Set<String>): Boolean {
        val def = byId(id, presets) ?: return false
        return def.rendersInPreviewAndExport && !requiresDownload(def, downloadedIds)
    }

    fun normalizedIntensity(def: FilterDefinition, value: Float): Float {
        val parameter = def.parameters.firstOrNull() ?: return value.coerceIn(0f, 1f)
        return parameter.clamp(value)
    }
}
