package com.apexstudio.app.data.gl

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

/**
 * 16 distinct real-time GLSL shader families powering Transition Studio.
 * Every catalog transition maps deterministically to one of these modes plus
 * unique sanitized [TransitionParams], so preview and export both render
 * real visual variations with zero dead or duplicate entries.
 */
enum class TransitionShaderMode(val code: Int, val label: String) {
    DISSOLVE(0, "Dissolve"),
    DIP_COLOR(1, "Dip Color"),
    WIPE(2, "Wipe"),
    CLOCK_SWEEP(3, "Radial Sweep"),
    SLIDE(4, "Slide Push"),
    ZOOM_BLUR(5, "Zoom Blur"),
    SPIN_SWIRL(6, "Spin Swirl"),
    GLITCH_RGB(7, "Glitch RGB"),
    LIGHT_LEAK(8, "Light Leak"),
    GAUSSIAN_BLUR(9, "Defocus Blur"),
    IRIS_SHAPE(10, "Iris Shape"),
    FILM_BURN(11, "Film Burn"),
    FLIP_3D(12, "3D Flip"),
    WAVE_RIPPLE(13, "Wave Ripple"),
    SPLIT_PANELS(14, "Split Panels"),
    MOSAIC_GRID(15, "Mosaic Grid");

    companion object {
        fun fromCode(code: Int): TransitionShaderMode =
            entries.firstOrNull { it.code == code } ?: DISSOLVE
    }
}

/**
 * Easing curve identifiers shared between Kotlin preview rendering and GLSL shaders.
 */
enum class TransitionEasing(val id: Int, val label: String) {
    LINEAR(0, "Linear"),
    SMOOTH(1, "Smooth"),
    EASE_IN_OUT_CUBIC(2, "Cubic"),
    SNAP_BACK(3, "Snap"),
    ELASTIC_SOFT(4, "Bounce"),
    BEAT_PULSE(5, "Beat");

    fun apply(rawT: Float): Float {
        val t = if (rawT.isFinite()) rawT.coerceIn(0f, 1f) else 0f
        return when (this) {
            LINEAR -> t
            SMOOTH -> t * t * (3f - 2f * t)
            EASE_IN_OUT_CUBIC -> if (t < 0.5f) {
                4f * t * t * t
            } else {
                1f - ((-2f * t + 2f).pow(3) / 2f)
            }
            SNAP_BACK -> {
                val c1 = 1.35f
                val c3 = c1 + 1f
                val inv = t - 1f
                (1f + c3 * inv * inv * inv + c1 * inv * inv).coerceIn(0f, 1f)
            }
            ELASTIC_SOFT -> {
                val s = sin(t * PI.toFloat() * 0.5f)
                (s + sin(t * PI.toFloat() * 2f) * 0.08f * (1f - t)).coerceIn(0f, 1f)
            }
            BEAT_PULSE -> {
                val smooth = t * t * (3f - 2f * t)
                (smooth + sin(t * PI.toFloat()) * 0.12f).coerceIn(0f, 1f)
            }
        }
    }

    companion object {
        fun fromId(id: Int): TransitionEasing = entries.firstOrNull { it.id == id } ?: SMOOTH
    }
}

/**
 * Safe, finite GPU uniform profile for a transition.
 */
data class TransitionParams(
    val dirX: Float = 1f,
    val dirY: Float = 0f,
    val softness: Float = 0.08f,
    val zoomAmount: Float = 0.35f,
    val blurStrength: Float = 0.45f,
    val rgbSplit: Float = 0.012f,
    val spinTurns: Float = 0.5f,
    val waveFreq: Float = 14f,
    val waveAmp: Float = 0.035f,
    val shapeSides: Int = 0, // 0 = circle, 4 = diamond, 6 = hexagon, 8 = octagon
    val gridCells: Float = 10f,
    val tintArgb: Long = 0xFF000000L,
    val flashPeak: Float = 0.85f,
    val easing: TransitionEasing = TransitionEasing.SMOOTH,
    val intensity: Float = 1.0f,
    val invert: Boolean = false
) {
    fun sanitized(): TransitionParams {
        fun safe(v: Float, fallback: Float, min: Float, max: Float): Float =
            if (v.isFinite()) v.coerceIn(min, max) else fallback

        val dx = safe(dirX, 1f, -1f, 1f)
        val dy = safe(dirY, 0f, -1f, 1f)
        val normLen = kotlin.math.sqrt(dx * dx + dy * dy)
        val ndx = if (normLen > 0.001f) dx / normLen else 1f
        val ndy = if (normLen > 0.001f) dy / normLen else 0f

        return copy(
            dirX = ndx,
            dirY = ndy,
            softness = safe(softness, 0.08f, 0.005f, 0.45f),
            zoomAmount = safe(zoomAmount, 0.35f, 0.05f, 1.5f),
            blurStrength = safe(blurStrength, 0.45f, 0f, 1.5f),
            rgbSplit = safe(rgbSplit, 0.012f, 0f, 0.08f),
            spinTurns = safe(spinTurns, 0.5f, -2.5f, 2.5f),
            waveFreq = safe(waveFreq, 14f, 2f, 48f),
            waveAmp = safe(waveAmp, 0.035f, 0f, 0.16f),
            shapeSides = shapeSides.coerceIn(0, 12),
            gridCells = safe(gridCells, 10f, 2f, 40f),
            flashPeak = safe(flashPeak, 0.85f, 0f, 1f),
            intensity = safe(intensity, 1f, 0.1f, 1.5f)
        )
    }

    val tintR: Float get() = ((tintArgb shr 16) and 0xFF) / 255f
    val tintG: Float get() = ((tintArgb shr 8) and 0xFF) / 255f
    val tintB: Float get() = (tintArgb and 0xFF) / 255f
}

/**
 * High-level studio categories for Transition Studio (14 categories × 40 presets = 560 transitions).
 */
enum class TransitionCatalogCategory(
    val id: String,
    val label: String,
    val defaultMode: TransitionShaderMode,
    val gradientStart: Long,
    val gradientEnd: Long
) {
    DISSOLVE("dissolve", "Dissolve & Fade", TransitionShaderMode.DISSOLVE, 0xFF3B82F6L, 0xFF8B5CF6L),
    WIPE("wipe", "Wipe & Reveal", TransitionShaderMode.WIPE, 0xFF06B6D4L, 0xFF2563EBL),
    SLIDE("slide", "Slide & Push", TransitionShaderMode.SLIDE, 0xFF6366F1L, 0xFF14B8A6L),
    ZOOM("zoom", "Zoom & Optic", TransitionShaderMode.ZOOM_BLUR, 0xFFEC4899L, 0xFF6366F1L),
    SPIN("spin", "Spin & Swirl", TransitionShaderMode.SPIN_SWIRL, 0xFF8B5CF6L, 0xFF06B6D4L),
    GLITCH("glitch", "Glitch & RGB", TransitionShaderMode.GLITCH_RGB, 0xFF00F2FEL, 0xFFEC4899L),
    LIGHT("light", "Light Leaks", TransitionShaderMode.LIGHT_LEAK, 0xFFF59E0BL, 0xFFFB7185L),
    BLUR("blur", "Blur & Defocus", TransitionShaderMode.GAUSSIAN_BLUR, 0xFF38BDF8L, 0xFF818CF8L),
    IRIS("iris", "Iris & Shapes", TransitionShaderMode.IRIS_SHAPE, 0xFF10B981L, 0xFF0EA5E9L),
    FILM("film", "Film & Burn", TransitionShaderMode.FILM_BURN, 0xFFEA580CL, 0xFF78350FL),
    FLIP_3D("flip_3d", "3D & Flip", TransitionShaderMode.FLIP_3D, 0xFF0EA5E9L, 0xFF7C3AEDL),
    WAVE("wave", "Wave & Ripple", TransitionShaderMode.WAVE_RIPPLE, 0xFF06B6D4L, 0xFF10B981L),
    SPLIT("split", "Split & Panels", TransitionShaderMode.SPLIT_PANELS, 0xFFF43F5EL, 0xFF8B5CF6L),
    BEAT("beat", "Beat & Speed", TransitionShaderMode.MOSAIC_GRID, 0xFFFACC15L, 0xFFF97316L)
}

/**
 * Full specification for one real working transition.
 */
data class TransitionSpec(
    val id: String,
    val name: String,
    val category: TransitionCatalogCategory,
    val shaderMode: TransitionShaderMode,
    val params: TransitionParams,
    val description: String,
    val defaultDurationMs: Long = 500L,
    val badgeText: String,
    val tag: String? = null,
    val gradientStartArgb: Long = category.gradientStart,
    val gradientEndArgb: Long = category.gradientEnd
)

/**
 * Master Transition Studio Catalog — 560 unique, parameterized, real working transitions.
 * Preserves all 14 legacy ApexStudio transition IDs verbatim for backwards compatibility.
 */
object TransitionCatalog {

    val all: List<TransitionSpec> by lazy { buildCatalog() }

    private val byIdMap: Map<String, TransitionSpec> by lazy {
        all.associateBy { it.id.lowercase() }
    }

    private val legacyAliases = mapOf(
        "cross" to "cross_dissolve",
        "dissolve" to "cross_dissolve",
        "wipe" to "wipe_left",
        "zoom" to "zoom_blur",
        "zoom_push" to "zoom_blur",
        "slide" to "slide_left",
        "dip_black" to "fade_black",
        "dip_white" to "fade_white",
        "flash" to "fade_white",
        "radial_wipe" to "clock_wipe"
    )

    val totalCount: Int get() = all.size

    fun byId(id: String?): TransitionSpec? {
        if (id.isNullOrBlank()) return null
        val key = id.trim().lowercase()
        byIdMap[key]?.let { return it }
        val alias = legacyAliases[key] ?: return null
        return byIdMap[alias]
    }

    fun resolveOrDefault(id: String?): TransitionSpec =
        byId(id) ?: all.first()

    fun byCategory(category: TransitionCatalogCategory?): List<TransitionSpec> =
        if (category == null) all else all.filter { it.category == category }

    fun search(query: String, category: TransitionCatalogCategory? = null): List<TransitionSpec> {
        val base = byCategory(category)
        val q = query.trim().lowercase()
        if (q.isEmpty()) return base
        return base.filter { spec ->
            spec.name.lowercase().contains(q) ||
                spec.id.lowercase().contains(q) ||
                spec.category.label.lowercase().contains(q) ||
                spec.shaderMode.label.lowercase().contains(q) ||
                (spec.tag?.lowercase()?.contains(q) == true) ||
                spec.badgeText.lowercase().contains(q)
        }
    }

    private data class ColorPair(val label: String, val argb: Long, val start: Long, val end: Long)
    private data class DirVariant(val label: String, val short: String, val dx: Float, val dy: Float)

    private val paletteTints = listOf(
        ColorPair("Obsidian", 0xFF05070BL, 0xFF1F2937L, 0xFF020617L),
        ColorPair("Pure White", 0xFFFFFFFFL, 0xFFF59E0BL, 0xFFFFFFFFL),
        ColorPair("Amber", 0xFFFF9E44L, 0xFFF59E0BL, 0xFFFB923CL),
        ColorPair("Cyan", 0xFF00E5FFL, 0xFF06B6D4L, 0xFF3B82F6L),
        ColorPair("Magenta", 0xFFFF2E93L, 0xFFEC4899L, 0xFF8B5CF6L),
        ColorPair("Emerald", 0xFF10B981L, 0xFF059669L, 0xFF06B6D4L),
        ColorPair("Crimson", 0xFFEF4444L, 0xFFDC2626L, 0xFF7F1D1DL),
        ColorPair("Solar Gold", 0xFFFDE047L, 0xFFFACC15L, 0xFFEA580CL)
    )

    private val dir8 = listOf(
        DirVariant("Left", "L", -1f, 0f),
        DirVariant("Right", "R", 1f, 0f),
        DirVariant("Up", "U", 0f, -1f),
        DirVariant("Down", "D", 0f, 1f),
        DirVariant("Top-Left", "TL", -0.71f, -0.71f),
        DirVariant("Top-Right", "TR", 0.71f, -0.71f),
        DirVariant("Bottom-Left", "BL", -0.71f, 0.71f),
        DirVariant("Bottom-Right", "BR", 0.71f, 0.71f)
    )

    private fun buildCatalog(): List<TransitionSpec> {
        val out = ArrayList<TransitionSpec>(560)
        // 1. Core legacy IDs first so default lookups and existing projects match identically
        out += coreLegacySpecs()
        // 2. Complete all 14 categories to 40 unique transitions each (total 560)
        val perCategory = 40
        TransitionCatalogCategory.entries.forEach { cat ->
            val existingCount = out.count { it.category == cat }
            val needed = (perCategory - existingCount).coerceAtLeast(0)
            for (i in 0 until needed) {
                out += generateVariant(cat, i, existingCount + i + 1)
            }
        }
        return out
    }

    private fun coreLegacySpecs(): List<TransitionSpec> = listOf(
        TransitionSpec(
            id = "cross_dissolve",
            name = "Cross Dissolve",
            category = TransitionCatalogCategory.DISSOLVE,
            shaderMode = TransitionShaderMode.DISSOLVE,
            params = TransitionParams(softness = 0.25f, easing = TransitionEasing.SMOOTH).sanitized(),
            description = "Classic smooth film dissolve blending shots seamlessly.",
            defaultDurationMs = 600L,
            badgeText = "DISSOLVE",
            tag = "Popular"
        ),
        TransitionSpec(
            id = "fade_black",
            name = "Fade to Black",
            category = TransitionCatalogCategory.DISSOLVE,
            shaderMode = TransitionShaderMode.DIP_COLOR,
            params = TransitionParams(tintArgb = 0xFF000000L, flashPeak = 1f, easing = TransitionEasing.SMOOTH).sanitized(),
            description = "Dips smoothly through deep black for dramatic chapter cuts.",
            defaultDurationMs = 700L,
            badgeText = "DIP BLK",
            tag = "Cinematic",
            gradientStartArgb = 0xFF1F2937L,
            gradientEndArgb = 0xFF000000L
        ),
        TransitionSpec(
            id = "fade_white",
            name = "Flash to White",
            category = TransitionCatalogCategory.LIGHT,
            shaderMode = TransitionShaderMode.DIP_COLOR,
            params = TransitionParams(tintArgb = 0xFFFFFFFFL, flashPeak = 1f, easing = TransitionEasing.BEAT_PULSE).sanitized(),
            description = "High-energy white flash cut synced for drops and action edits.",
            defaultDurationMs = 400L,
            badgeText = "FLASH",
            tag = "Trending",
            gradientStartArgb = 0xFFF59E0BL,
            gradientEndArgb = 0xFFFFFFFFL
        ),
        TransitionSpec(
            id = "wipe_left",
            name = "Wipe Left",
            category = TransitionCatalogCategory.WIPE,
            shaderMode = TransitionShaderMode.WIPE,
            params = TransitionParams(dirX = -1f, dirY = 0f, softness = 0.08f).sanitized(),
            description = "Horizontal soft-feathered wipe sweeping right to left.",
            defaultDurationMs = 500L,
            badgeText = "WIPE L"
        ),
        TransitionSpec(
            id = "wipe_right",
            name = "Wipe Right",
            category = TransitionCatalogCategory.WIPE,
            shaderMode = TransitionShaderMode.WIPE,
            params = TransitionParams(dirX = 1f, dirY = 0f, softness = 0.08f).sanitized(),
            description = "Horizontal soft-feathered wipe sweeping left to right.",
            defaultDurationMs = 500L,
            badgeText = "WIPE R"
        ),
        TransitionSpec(
            id = "wipe_up",
            name = "Wipe Up",
            category = TransitionCatalogCategory.WIPE,
            shaderMode = TransitionShaderMode.WIPE,
            params = TransitionParams(dirX = 0f, dirY = -1f, softness = 0.08f).sanitized(),
            description = "Vertical curtain reveal rising from bottom to top.",
            defaultDurationMs = 500L,
            badgeText = "WIPE UP"
        ),
        TransitionSpec(
            id = "wipe_down",
            name = "Wipe Down",
            category = TransitionCatalogCategory.WIPE,
            shaderMode = TransitionShaderMode.WIPE,
            params = TransitionParams(dirX = 0f, dirY = 1f, softness = 0.08f).sanitized(),
            description = "Vertical curtain reveal sweeping from top to bottom.",
            defaultDurationMs = 500L,
            badgeText = "WIPE DN"
        ),
        TransitionSpec(
            id = "clock_wipe",
            name = "Clock Wipe",
            category = TransitionCatalogCategory.IRIS,
            shaderMode = TransitionShaderMode.CLOCK_SWEEP,
            params = TransitionParams(softness = 0.04f, spinTurns = 1f).sanitized(),
            description = "360-degree radial clock-hand sweep revealing the next shot.",
            defaultDurationMs = 600L,
            badgeText = "CLOCK",
            tag = "Creative"
        ),
        TransitionSpec(
            id = "zoom_blur",
            name = "Zoom Push",
            category = TransitionCatalogCategory.ZOOM,
            shaderMode = TransitionShaderMode.ZOOM_BLUR,
            params = TransitionParams(zoomAmount = 0.55f, blurStrength = 0.85f, easing = TransitionEasing.EASE_IN_OUT_CUBIC).sanitized(),
            description = "Kinetic optical zoom punch with smooth radial motion blur.",
            defaultDurationMs = 450L,
            badgeText = "ZOOM",
            tag = "Trending"
        ),
        TransitionSpec(
            id = "slide_left",
            name = "Slide Left",
            category = TransitionCatalogCategory.SLIDE,
            shaderMode = TransitionShaderMode.SLIDE,
            params = TransitionParams(dirX = -1f, dirY = 0f, blurStrength = 0.25f, easing = TransitionEasing.SNAP_BACK).sanitized(),
            description = "Whip push carrying the outgoing clip left with momentum.",
            defaultDurationMs = 450L,
            badgeText = "SLIDE L"
        ),
        TransitionSpec(
            id = "slide_right",
            name = "Slide Right",
            category = TransitionCatalogCategory.SLIDE,
            shaderMode = TransitionShaderMode.SLIDE,
            params = TransitionParams(dirX = 1f, dirY = 0f, blurStrength = 0.25f, easing = TransitionEasing.SNAP_BACK).sanitized(),
            description = "Whip push carrying the outgoing clip right with momentum.",
            defaultDurationMs = 450L,
            badgeText = "SLIDE R"
        ),
        TransitionSpec(
            id = "slide_up",
            name = "Slide Up",
            category = TransitionCatalogCategory.SLIDE,
            shaderMode = TransitionShaderMode.SLIDE,
            params = TransitionParams(dirX = 0f, dirY = -1f, blurStrength = 0.25f, easing = TransitionEasing.SNAP_BACK).sanitized(),
            description = "Vertical elastic push scrolling up into the incoming scene.",
            defaultDurationMs = 450L,
            badgeText = "SLIDE UP"
        ),
        TransitionSpec(
            id = "glitch",
            name = "Digital Glitch",
            category = TransitionCatalogCategory.GLITCH,
            shaderMode = TransitionShaderMode.GLITCH_RGB,
            params = TransitionParams(rgbSplit = 0.025f, gridCells = 24f, waveAmp = 0.08f, easing = TransitionEasing.BEAT_PULSE).sanitized(),
            description = "Cyberpunk horizontal scanline tear with chromatic RGB split.",
            defaultDurationMs = 400L,
            badgeText = "GLITCH",
            tag = "Cyber"
        ),
        TransitionSpec(
            id = "light_leak",
            name = "Light Leak",
            category = TransitionCatalogCategory.LIGHT,
            shaderMode = TransitionShaderMode.LIGHT_LEAK,
            params = TransitionParams(tintArgb = 0xFFFFAE42L, flashPeak = 0.9f, dirX = 1f, dirY = 0.2f).sanitized(),
            description = "Warm anamorphic lens flare sweep bleeding through the cut.",
            defaultDurationMs = 650L,
            badgeText = "LEAK",
            tag = "Film"
        )
    )

    private fun generateVariant(cat: TransitionCatalogCategory, index: Int, number: Int): TransitionSpec {
        val dir = dir8[index % dir8.size]
        val tint = paletteTints[index % paletteTints.size]
        val easing = TransitionEasing.entries[index % TransitionEasing.entries.size]
        val softSet = floatArrayOf(0.015f, 0.045f, 0.09f, 0.16f, 0.26f)
        val softness = softSet[(index / 2) % softSet.size]
        val durSet = longArrayOf(300L, 400L, 500L, 650L, 800L, 1000L, 1200L)
        val duration = durSet[index % durSet.size]
        val tag = when {
            index == 0 -> "Pro"
            index == 1 -> "New"
            index == 3 -> "Trending"
            index % 11 == 0 -> "Creator"
            index % 13 == 0 -> "Cinematic"
            else -> null
        }

        val (prefix, mode, params) = when (cat) {
            TransitionCatalogCategory.DISSOLVE -> {
                val styles = listOf("Velvet", "Silk", "Mist", "Dream", "Fade", "Dip", "Luma", "Ghost")
                val style = styles[index / 5 % styles.size]
                val useDip = index % 3 == 0
                val p = TransitionParams(
                    tintArgb = tint.argb,
                    softness = softness,
                    blurStrength = 0.15f + (index % 5) * 0.12f,
                    flashPeak = 0.65f + (index % 4) * 0.11f,
                    easing = easing,
                    intensity = 0.85f + (index % 4) * 0.12f
                )
                Triple("$style ${if (useDip) tint.label else easing.label} $number", if (useDip) TransitionShaderMode.DIP_COLOR else TransitionShaderMode.DISSOLVE, p)
            }

            TransitionCatalogCategory.WIPE -> {
                val styles = listOf("Razor", "Feather", "Linear", "Diagonal", "Curtain", "Prism", "Blade", "Soft")
                val style = styles[index / 5 % styles.size]
                val p = TransitionParams(
                    dirX = dir.dx,
                    dirY = dir.dy,
                    softness = if (style == "Razor" || style == "Blade") 0.01f else softness,
                    rgbSplit = if (style == "Prism") 0.014f else 0f,
                    tintArgb = tint.argb,
                    easing = easing,
                    invert = index % 2 == 1
                )
                Triple("$style Wipe ${dir.label} $number", TransitionShaderMode.WIPE, p)
            }

            TransitionCatalogCategory.SLIDE -> {
                val styles = listOf("Whip", "Push", "Glide", "Elastic", "Jet", "Drift", "Snap", "Flow")
                val style = styles[index / 5 % styles.size]
                val p = TransitionParams(
                    dirX = dir.dx,
                    dirY = dir.dy,
                    blurStrength = 0.15f + (index % 5) * 0.2f,
                    rgbSplit = if (style == "Whip" || style == "Jet") 0.012f else 0f,
                    easing = easing,
                    intensity = 0.9f + (index % 3) * 0.15f
                )
                Triple("$style Push ${dir.label} $number", TransitionShaderMode.SLIDE, p)
            }

            TransitionCatalogCategory.ZOOM -> {
                val styles = listOf("Hyper", "Warp", "Punch", "Crash", "Tunnel", "Optic", "Dolly", "Vortex")
                val style = styles[index / 5 % styles.size]
                val invert = index % 2 == 1
                val p = TransitionParams(
                    zoomAmount = 0.22f + (index % 7) * 0.16f,
                    blurStrength = 0.35f + (index % 5) * 0.2f,
                    rgbSplit = if (index % 3 == 0) 0.016f else 0.004f,
                    spinTurns = if (style == "Vortex") (if (invert) -0.25f else 0.25f) else 0f,
                    easing = easing,
                    invert = invert
                )
                Triple("$style Zoom ${if (invert) "Out" else "In"} $number", TransitionShaderMode.ZOOM_BLUR, p)
            }

            TransitionCatalogCategory.SPIN -> {
                val styles = listOf("Swirl", "Orbit", "Twister", "Spiral", "Whip Spin", "Gyro", "Barrel", "Cyclone")
                val style = styles[index / 5 % styles.size]
                val turns = (0.25f + (index % 5) * 0.3f) * (if (index % 2 == 0) 1f else -1f)
                val p = TransitionParams(
                    spinTurns = turns,
                    zoomAmount = 0.18f + (index % 4) * 0.12f,
                    blurStrength = 0.35f + (index % 4) * 0.18f,
                    easing = easing,
                    invert = index % 2 == 1
                )
                Triple("$style ${if (turns > 0) "CW" else "CCW"} $number", TransitionShaderMode.SPIN_SWIRL, p)
            }

            TransitionCatalogCategory.GLITCH -> {
                val styles = listOf("Cyber", "RGB", "Static", "Signal", "Noise", "Scan", "Chroma", "Byte")
                val style = styles[index / 5 % styles.size]
                val p = TransitionParams(
                    rgbSplit = 0.01f + (index % 6) * 0.009f,
                    gridCells = 8f + (index % 7) * 5f,
                    waveAmp = 0.02f + (index % 5) * 0.022f,
                    waveFreq = 10f + (index % 6) * 6f,
                    tintArgb = tint.argb,
                    easing = easing
                )
                Triple("$style Glitch ${tint.label} $number", TransitionShaderMode.GLITCH_RGB, p)
            }

            TransitionCatalogCategory.LIGHT -> {
                val styles = listOf("Flare", "Prism Leak", "Sunbeam", "Halo", "Glow", "Pulse", "Cinema", "Aurora")
                val style = styles[index / 5 % styles.size]
                val p = TransitionParams(
                    dirX = dir.dx,
                    dirY = dir.dy,
                    tintArgb = tint.argb,
                    flashPeak = 0.55f + (index % 5) * 0.11f,
                    blurStrength = 0.3f + (index % 4) * 0.2f,
                    easing = easing
                )
                Triple("$style ${tint.label} $number", TransitionShaderMode.LIGHT_LEAK, p)
            }

            TransitionCatalogCategory.BLUR -> {
                val styles = listOf("Bokeh", "Defocus", "Lens", "Tilt", "Motion", "Dream", "Glass", "Frost")
                val style = styles[index / 5 % styles.size]
                val p = TransitionParams(
                    dirX = dir.dx,
                    dirY = dir.dy,
                    blurStrength = 0.35f + (index % 6) * 0.2f,
                    zoomAmount = 0.08f + (index % 4) * 0.08f,
                    softness = softness,
                    easing = easing
                )
                Triple("$style Blur ${dir.short} $number", TransitionShaderMode.GAUSSIAN_BLUR, p)
            }

            TransitionCatalogCategory.IRIS -> {
                val shapes = listOf(0 to "Circle", 4 to "Diamond", 6 to "Hex", 8 to "Octa", 3 to "Triangle")
                val (sides, shapeName) = shapes[index % shapes.size]
                val useClock = index % 4 == 0
                val p = TransitionParams(
                    shapeSides = sides,
                    softness = softness,
                    spinTurns = if (useClock) (if (index % 8 == 0) 1f else -1f) else (index % 3) * 0.25f,
                    zoomAmount = 0.2f + (index % 4) * 0.12f,
                    easing = easing,
                    invert = index % 2 == 1
                )
                Triple(
                    "$shapeName ${if (useClock) "Sweep" else if (p.invert) "Close" else "Open"} $number",
                    if (useClock) TransitionShaderMode.CLOCK_SWEEP else TransitionShaderMode.IRIS_SHAPE,
                    p
                )
            }

            TransitionCatalogCategory.FILM -> {
                val styles = listOf("Super8", "Celluloid", "Burn", "Ember", "Kodak", "Reel", "Sepia", "Sprocket")
                val style = styles[index / 5 % styles.size]
                val p = TransitionParams(
                    tintArgb = listOf(0xFFFF7A18L, 0xFFFFAE42L, 0xFFEF4444L, 0xFFD97706L, 0xFFFDE047L)[index % 5],
                    flashPeak = 0.65f + (index % 4) * 0.1f,
                    waveFreq = 6f + (index % 6) * 3f,
                    softness = softness,
                    dirX = dir.dx,
                    dirY = dir.dy,
                    easing = easing
                )
                Triple("$style Burn ${tint.label} $number", TransitionShaderMode.FILM_BURN, p)
            }

            TransitionCatalogCategory.FLIP_3D -> {
                val styles = listOf("Cube", "Card", "Fold", "Hinge", "Turn", "Tile", "Door", "Perspective")
                val style = styles[index / 5 % styles.size]
                val vertical = index % 2 == 1
                val p = TransitionParams(
                    dirX = if (vertical) 0f else if (index % 4 == 0) 1f else -1f,
                    dirY = if (vertical) (if (index % 4 == 1) 1f else -1f) else 0f,
                    zoomAmount = 0.2f + (index % 5) * 0.1f,
                    blurStrength = 0.25f + (index % 4) * 0.12f,
                    easing = easing,
                    invert = index % 3 == 0
                )
                Triple("$style ${if (vertical) "Flip V" else "Flip H"} $number", TransitionShaderMode.FLIP_3D, p)
            }

            TransitionCatalogCategory.WAVE -> {
                val styles = listOf("Liquid", "Ripple", "Water", "Heat", "Shock", "Sine", "Echo", "Sonar")
                val style = styles[index / 5 % styles.size]
                val p = TransitionParams(
                    waveFreq = 8f + (index % 8) * 4f,
                    waveAmp = 0.015f + (index % 6) * 0.015f,
                    dirX = dir.dx,
                    dirY = dir.dy,
                    rgbSplit = if (index % 4 == 0) 0.008f else 0f,
                    easing = easing
                )
                Triple("$style Wave ${dir.short} $number", TransitionShaderMode.WAVE_RIPPLE, p)
            }

            TransitionCatalogCategory.SPLIT -> {
                val styles = listOf("Blinds", "Doors", "Shutter", "Slices", "Columns", "Bands", "Curtains", "Louvers")
                val style = styles[index / 5 % styles.size]
                val p = TransitionParams(
                    dirX = if (index % 2 == 0) 1f else 0f,
                    dirY = if (index % 2 == 1) 1f else 0f,
                    gridCells = 2f + (index % 8) * 2f,
                    softness = softness * 0.5f,
                    easing = easing,
                    invert = index % 3 == 0
                )
                Triple("$style Split ${(p.gridCells).toInt()}x $number", TransitionShaderMode.SPLIT_PANELS, p)
            }

            TransitionCatalogCategory.BEAT -> {
                val styles = listOf("Mosaic", "Pixel", "Strobe", "Drop", "Pulse", "Tile", "Grid", "Flashbox")
                val style = styles[index / 5 % styles.size]
                val p = TransitionParams(
                    gridCells = 4f + (index % 9) * 3f,
                    flashPeak = 0.25f + (index % 5) * 0.14f,
                    rgbSplit = 0.005f + (index % 4) * 0.006f,
                    zoomAmount = 0.15f + (index % 4) * 0.12f,
                    tintArgb = tint.argb,
                    easing = TransitionEasing.BEAT_PULSE
                )
                Triple("$style Beat ${(p.gridCells).toInt()} $number", TransitionShaderMode.MOSAIC_GRID, p)
            }
        }

        val slug = "${cat.id}_${prefix.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_')}"
        val gradPair = if (cat == TransitionCatalogCategory.LIGHT || cat == TransitionCatalogCategory.DISSOLVE) {
            tint.start to tint.end
        } else {
            val shift = (index % 3)
            val s = when (shift) {
                0 -> cat.gradientStart
                1 -> tint.start
                else -> cat.gradientEnd
            }
            val e = when (shift) {
                0 -> cat.gradientEnd
                1 -> cat.gradientStart
                else -> tint.end
            }
            s to e
        }

        return TransitionSpec(
            id = slug,
            name = prefix,
            category = cat,
            shaderMode = mode,
            params = params.sanitized(),
            description = "${mode.label} transition (${params.easing.label.lowercase()} curve, ${"%.1f".format(java.util.Locale.US, duration / 1000f)}s) with real parameterized GLSL shader rendering.",
            defaultDurationMs = duration,
            badgeText = mode.label.uppercase().take(8),
            tag = tag,
            gradientStartArgb = gradPair.first,
            gradientEndArgb = gradPair.second
        )
    }

    /** Convenience vector angle helper for UI canvas renderers. */
    fun angleDegrees(params: TransitionParams): Float =
        (kotlin.math.atan2(params.dirY.toDouble(), params.dirX.toDouble()) * 180.0 / PI).toFloat()

    /** Convenience directional offset pair at eased progress [e]. */
    fun directionalOffset(params: TransitionParams, e: Float): Pair<Float, Float> {
        val len = kotlin.math.sqrt(params.dirX * params.dirX + params.dirY * params.dirY).coerceAtLeast(0.001f)
        return (params.dirX / len) * e to (params.dirY / len) * e
    }
}
