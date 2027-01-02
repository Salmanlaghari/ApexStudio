package com.apexstudio.app.domain.model

import kotlinx.serialization.Serializable

/**
 * One of the nine selectable watermark presets shown in the Watermark tool.
 * [kind] tells the renderer whether to draw [text] (default) or an uploaded
 * [logoUri]. [position] and the default [size]/[opacity] are applied when the
 * preset is selected; the user can still override them with the manual controls.
 */
@Serializable
data class WatermarkPreset(
    val id: String,
    val label: String,
    val description: String,
    /** text | png | custom */
    val kind: String = "text",
    /** top-left | top-right | bottom-left | bottom-right | centre */
    val position: String = "centre",
    /** Multiplier over the base watermark size; 0.25 .. 4.0. */
    val defaultSize: Float = 1f,
    /** 0 .. 1 alpha. */
    val defaultOpacity: Float = 0.6f,
    /** Normalised edge padding 0 .. 0.25. */
    val defaultPadding: Float = 0.05f
) {
    fun isNone() = id == WATERMARK_NONE_ID
    fun isLogo() = kind == "png" || kind == "logo"
    fun isText() = kind == "text"
    fun isCustom() = kind == "custom"
}

const val WATERMARK_NONE_ID = "none"
/** Default watermark design: the built-in "ApexStudio" badge PNG, on from the first run. */
const val WATERMARK_DEFAULT_PNG_DESIGN_ID = "png_badge"
/** Default preset paired with the default PNG design (top-right corner). */
const val WATERMARK_DEFAULT_PRESET_ID = "png_top_right"
const val WATERMARK_TEXT_PREFIX = "text_"
const val WATERMARK_LOGO_PREFIX = "logo_"
const val WATERMARK_PNG_PREFIX = "png_"
const val WATERMARK_CUSTOM_PREFIX = "custom_"

/** Text value that must never be forced on the user. Default text is just "ApexStudio". */
const val WATERMARK_DEFAULT_TEXT = "ApexStudio"

/**
 * All user-facing watermark positions. Kept as a sealed list so the position
 * selector and the export renderer share exactly five valid values.
 */
object WatermarkPosition {
    const val TOP_LEFT = "top-left"
    const val TOP_RIGHT = "top-right"
    const val BOTTOM_LEFT = "bottom-left"
    const val BOTTOM_RIGHT = "bottom-right"
    const val CENTRE = "centre"

    val all: List<String> = listOf(TOP_LEFT, TOP_RIGHT, BOTTOM_LEFT, BOTTOM_RIGHT, CENTRE)

    fun label(id: String): String = when (id) {
        TOP_LEFT -> "Top Left"
        TOP_RIGHT -> "Top Right"
        BOTTOM_LEFT -> "Bottom Left"
        BOTTOM_RIGHT -> "Bottom Right"
        CENTRE -> "Centre"
        else -> id
    }
}

/**
 * All watermark kinds the user can choose. None is forced: default is off until
 * the user picks Text "ApexStudio", a PNG variant, or a custom PNG.
 */
object WatermarkKind {
    const val TEXT = "text"
    const val PNG = "png"
    const val CUSTOM = "custom"

    val all: List<String> = listOf(TEXT, PNG, CUSTOM)

    fun label(id: String): String = when (id) {
        TEXT -> "Text · ApexStudio"
        PNG -> "PNG variant"
        CUSTOM -> "Custom PNG (upload)"
        else -> id
    }
}

/** Built-in PNG-style watermark designs, all rendered in-app (no external assets). Every design
 * renders only the text "ApexStudio". [style] describes the visual treatment used by the
 * preview/export renderer: badge | gradient | outline | glass | neon | gold | mono | minimal | rounded | shadow. */
@Serializable
data class WatermarkPngDesign(
    val id: String,
    val label: String,
    val description: String,
    /** Visual treatment: badge | gradient | outline | glass | neon | gold | mono | minimal | rounded | shadow. */
    val style: String,
    /** Default size multiplier 0.25 .. 4.0. */
    val defaultSize: Float = 1f,
    /** Default opacity 0 .. 1. */
    val defaultOpacity: Float = 0.65f,
    /** Default normalised padding 0 .. 0.25. */
    val defaultPadding: Float = 0.05f
) {
    fun styleLabel(): String = when (style) {
        "badge" -> "Badge"
        "gradient" -> "Gradient"
        "outline" -> "Outline"
        "glass" -> "Glass"
        "neon" -> "Neon glow"
        "gold" -> "Gold"
        "mono" -> "Mono"
        "minimal" -> "Minimal"
        "rounded" -> "Rounded"
        "shadow" -> "Shadow"
        else -> style
    }
}

object WatermarkPngDesigns {
    private const val BASE_SIZE = 1f
    private const val BASE_OPACITY = 0.65f
    private const val BASE_PADDING = 0.05f

    /** Exactly 10 built-in PNG-style designs, text only "ApexStudio". */
    val all: List<WatermarkPngDesign> = listOf(
        WatermarkPngDesign(
            id = "png_badge",
            label = "Badge",
            description = "ApexStudio inside a rounded solid badge.",
            style = "badge",
            defaultSize = BASE_SIZE,
            defaultOpacity = BASE_OPACITY,
            defaultPadding = BASE_PADDING
        ),
        WatermarkPngDesign(
            id = "png_gradient",
            label = "Gradient",
            description = "ApexStudio on a gradient-filled chip.",
            style = "gradient",
            defaultSize = BASE_SIZE,
            defaultOpacity = BASE_OPACITY,
            defaultPadding = BASE_PADDING
        ),
        WatermarkPngDesign(
            id = "png_outline",
            label = "Outline",
            description = "ApexStudio with a thick outline, transparent fill.",
            style = "outline",
            defaultSize = BASE_SIZE,
            defaultOpacity = BASE_OPACITY,
            defaultPadding = BASE_PADDING
        ),
        WatermarkPngDesign(
            id = "png_glass",
            label = "Glass",
            description = "Frosted glass ApexStudio chip.",
            style = "glass",
            defaultSize = BASE_SIZE,
            defaultOpacity = 0.55f,
            defaultPadding = BASE_PADDING
        ),
        WatermarkPngDesign(
            id = "png_neon",
            label = "Neon",
            description = "ApexStudio with a glowing neon edge.",
            style = "neon",
            defaultSize = BASE_SIZE,
            defaultOpacity = BASE_OPACITY,
            defaultPadding = BASE_PADDING
        ),
        WatermarkPngDesign(
            id = "png_gold",
            label = "Gold",
            description = "Metallic gold ApexStudio treatment.",
            style = "gold",
            defaultSize = BASE_SIZE,
            defaultOpacity = BASE_OPACITY,
            defaultPadding = BASE_PADDING
        ),
        WatermarkPngDesign(
            id = "png_mono",
            label = "Mono",
            description = "Clean monochrome ApexStudio.",
            style = "mono",
            defaultSize = BASE_SIZE,
            defaultOpacity = 0.7f,
            defaultPadding = BASE_PADDING
        ),
        WatermarkPngDesign(
            id = "png_minimal",
            label = "Minimal",
            description = "Thin-outline minimal ApexStudio.",
            style = "minimal",
            defaultSize = 0.8f,
            defaultOpacity = 0.5f,
            defaultPadding = BASE_PADDING
        ),
        WatermarkPngDesign(
            id = "png_rounded",
            label = "Rounded",
            description = "Pill-shaped rounded ApexStudio chip.",
            style = "rounded",
            defaultSize = BASE_SIZE,
            defaultOpacity = BASE_OPACITY,
            defaultPadding = BASE_PADDING
        ),
        WatermarkPngDesign(
            id = "png_shadow",
            label = "Shadow",
            description = "ApexStudio with a drop shadow.",
            style = "shadow",
            defaultSize = BASE_SIZE,
            defaultOpacity = BASE_OPACITY,
            defaultPadding = BASE_PADDING
        )
    )

    fun find(id: String): WatermarkPngDesign? = all.firstOrNull { it.id == id }
    val ids: Set<String> = all.map { it.id }.toSet()
}

/**
 * Watermark animation the user can select. Preview animates in real time. Export bakes the
 * design statically (Media3 static overlays don't support per-frame animation) — see
 * [WatermarkSettings] docs / README for the honest limitation.
 */
enum class WatermarkAnimation {
    NONE, FADE, SLIDE, PULSE, SHIMMER, BOUNCE;

    fun label(): String = when (this) {
        NONE -> "None"
        FADE -> "Fade"
        SLIDE -> "Slide In"
        PULSE -> "Pulse"
        SHIMMER -> "Shimmer / Glow"
        BOUNCE -> "Bounce / Scale"
    }
}

/**
 * The nine selectable watermark choices. Exactly nine are ever shown; the
 * first is "None / Off" so the user can disable the layer without removing it.
 */
object WatermarkPresets {
    private const val BASE_SIZE = 1f
    private const val BASE_OPACITY = 0.6f
    private const val BASE_PADDING = 0.05f

    val all: List<WatermarkPreset> = listOf(
        WatermarkPreset(
            id = WATERMARK_NONE_ID,
            label = "None",
            description = "No watermark layer (off). Default until the user picks one.",
            kind = WatermarkKind.TEXT,
            position = WatermarkPosition.CENTRE,
            defaultSize = 0f,
            defaultOpacity = 0f,
            defaultPadding = 0f
        ),
        WatermarkPreset(
            id = "text_top_left",
            label = "Text · Top Left",
            description = "Text 'ApexStudio' watermark in the top-left corner.",
            kind = WatermarkKind.TEXT,
            position = WatermarkPosition.TOP_LEFT,
            defaultSize = BASE_SIZE,
            defaultOpacity = BASE_OPACITY,
            defaultPadding = BASE_PADDING
        ),
        WatermarkPreset(
            id = "text_top_right",
            label = "Text · Top Right",
            description = "Text 'ApexStudio' watermark in the top-right corner.",
            kind = WatermarkKind.TEXT,
            position = WatermarkPosition.TOP_RIGHT,
            defaultSize = BASE_SIZE,
            defaultOpacity = BASE_OPACITY,
            defaultPadding = BASE_PADDING
        ),
        WatermarkPreset(
            id = "text_bottom_left",
            label = "Text · Bottom Left",
            description = "Text 'ApexStudio' watermark in the bottom-left corner.",
            kind = WatermarkKind.TEXT,
            position = WatermarkPosition.BOTTOM_LEFT,
            defaultSize = BASE_SIZE,
            defaultOpacity = BASE_OPACITY,
            defaultPadding = BASE_PADDING
        ),
        WatermarkPreset(
            id = "text_bottom_right",
            label = "Text · Bottom Right",
            description = "Text 'ApexStudio' watermark in the bottom-right corner.",
            kind = WatermarkKind.TEXT,
            position = WatermarkPosition.BOTTOM_RIGHT,
            defaultSize = BASE_SIZE,
            defaultOpacity = BASE_OPACITY,
            defaultPadding = BASE_PADDING
        ),
        WatermarkPreset(
            id = "text_centre",
            label = "Text · Centre",
            description = "Text 'ApexStudio' watermark centred on the frame.",
            kind = WatermarkKind.TEXT,
            position = WatermarkPosition.CENTRE,
            defaultSize = BASE_SIZE,
            defaultOpacity = BASE_OPACITY,
            defaultPadding = 0f
        ),
        WatermarkPreset(
            id = "png_top_right",
            label = "PNG · Top Right",
            description = "Built-in PNG-style 'ApexStudio' badge, top-right.",
            kind = WatermarkKind.PNG,
            position = WatermarkPosition.TOP_RIGHT,
            defaultSize = BASE_SIZE,
            defaultOpacity = BASE_OPACITY,
            defaultPadding = BASE_PADDING
        ),
        WatermarkPreset(
            id = "png_bottom_right",
            label = "PNG · Bottom Right",
            description = "Built-in PNG-style 'ApexStudio' badge, bottom-right.",
            kind = WatermarkKind.PNG,
            position = WatermarkPosition.BOTTOM_RIGHT,
            defaultSize = BASE_SIZE,
            defaultOpacity = BASE_OPACITY,
            defaultPadding = BASE_PADDING
        ),
        WatermarkPreset(
            id = "png_centre",
            label = "PNG · Centre",
            description = "Built-in PNG-style 'ApexStudio' badge, centred.",
            kind = WatermarkKind.PNG,
            position = WatermarkPosition.CENTRE,
            defaultSize = BASE_SIZE,
            defaultOpacity = BASE_OPACITY,
            defaultPadding = 0f
        )
    )

    fun find(id: String): WatermarkPreset? = all.firstOrNull { it.id == id }

    /** The preset ids that render a PNG/logo image (built-in design or custom upload). */
    val logoPresetIds: Set<String> = all.filter { it.isLogo() }.map { it.id }.toSet()
}

/**
 * Persisted user watermark state. Stored on [Project.watermark] and read by
 * both the preview renderer and the export engine so preview == export.
 * All geometry is normalised (0..1) against the frame so it is resolution
 * independent.
 *
 * Default (Prince order, 2 Jan 2027): the built-in "ApexStudio" PNG badge is
 * already selected and ON (top-right, animated fade), so every template
 * export carries it without extra steps. The user can switch it off, pick
 * any other PNG design, or change position/size/opacity/animation in
 * Settings. Sharing through Android's share sheet removes it for that export.
 */
@Serializable
data class WatermarkSettings(
    /** Master on/off switch. When false nothing is rendered or exported. */
    val enabled: Boolean = true,
    /** Id of the selected preset from [WatermarkPresets.all], or [WATERMARK_NONE_ID]. */
    val presetId: String = WATERMARK_DEFAULT_PRESET_ID,
    /** Custom watermark text (used by text presets). Default "ApexStudio". */
    val text: String = WATERMARK_DEFAULT_TEXT,
    /** App-private file URI of an uploaded custom PNG (used by custom kind). */
    val customPngUri: String? = null,
    /** Built-in PNG design id (used by png kind). */
    val pngDesignId: String? = WATERMARK_DEFAULT_PNG_DESIGN_ID,
    /** Watermark kind: text | png | custom. */
    val kind: String = WatermarkKind.PNG,
    /** Size multiplier 0.25 .. 4.0 over the preset/design base size. */
    val size: Float = 1f,
    /** Opacity 0 .. 1 (shown as 0-100% in the UI). */
    val opacity: Float = 0.85f,
    /** Corner / centre position. */
    val position: String = WatermarkPosition.TOP_RIGHT,
    /** Normalised edge padding 0 .. 0.25. */
    val padding: Float = 0.05f,
    /** Animation: none | fade | slide | pulse | shimmer | bounce. Default fade. */
    val animation: String = WatermarkAnimation.FADE.name.lowercase(),
    /** Animation duration in ms. Default 1200 ms. */
    val animationDurationMs: Long = 1200L,
    /** Animation speed multiplier. Default 1f. */
    val animationSpeed: Float = 1f
) {
    companion object {
        const val SIZE_MIN = 0.25f
        const val SIZE_MAX = 4f
        const val OPACITY_MIN = 0f
        const val OPACITY_MAX = 1f
        const val PADDING_MIN = 0f
        const val PADDING_MAX = 0.25f
        const val ANIMATION_DURATION_MIN_MS = 300L
        const val ANIMATION_DURATION_MAX_MS = 5000L
        const val ANIMATION_SPEED_MIN = 0.25f
        const val ANIMATION_SPEED_MAX = 4f
    }

    fun sanitized(): WatermarkSettings {
        val nextKind = when (kind) {
            WatermarkKind.TEXT, WatermarkKind.PNG, WatermarkKind.CUSTOM -> kind
            else -> WatermarkKind.PNG
        }
        val nextDesign = pngDesignId?.takeIf { WatermarkPngDesigns.ids.contains(it) }
            ?: WATERMARK_DEFAULT_PNG_DESIGN_ID.takeIf { nextKind == WatermarkKind.PNG }
        return copy(
            size = size.coerceIn(SIZE_MIN, SIZE_MAX),
            opacity = opacity.coerceIn(OPACITY_MIN, OPACITY_MAX),
            padding = padding.coerceIn(PADDING_MIN, PADDING_MAX),
            animationDurationMs = animationDurationMs.coerceIn(ANIMATION_DURATION_MIN_MS, ANIMATION_DURATION_MAX_MS),
            animationSpeed = animationSpeed.coerceIn(ANIMATION_SPEED_MIN, ANIMATION_SPEED_MAX),
            position = when (position) {
                WatermarkPosition.TOP_LEFT, WatermarkPosition.TOP_RIGHT,
                WatermarkPosition.BOTTOM_LEFT, WatermarkPosition.BOTTOM_RIGHT,
                WatermarkPosition.CENTRE -> position
                else -> WatermarkPosition.TOP_RIGHT
            },
            kind = nextKind,
            animation = runCatching { WatermarkAnimation.valueOf(animation.uppercase()) }
                .getOrDefault(WatermarkAnimation.FADE).name.lowercase(),
            presetId = if (WatermarkPresets.find(presetId) == null) WATERMARK_DEFAULT_PRESET_ID else presetId,
            pngDesignId = nextDesign
        )
    }

    /** Effective position: None presets render nowhere; otherwise the chosen position. */
    fun effectivePosition(): String? =
        if (!enabled || presetId == WATERMARK_NONE_ID) null else position

    /** Whether this selection renders a PNG/image design (built-in or custom). */
    fun isImageKind(): Boolean = kind == WatermarkKind.PNG || kind == WatermarkKind.CUSTOM

    /** The design to render for image kinds; null when not a PNG/custom image. */
    fun selectedPngDesign(): WatermarkPngDesign? =
        if (kind == WatermarkKind.PNG) pngDesignId?.let { WatermarkPngDesigns.find(it) } else null

    /** Whether an animation is actually active (not None and layer enabled). */
    fun isAnimated(): Boolean = enabled && animation != WatermarkAnimation.NONE.name.lowercase()
}

/** Pure maths for laying out a watermark inside a frame (unit-tested). */
object WatermarkLayout {
    /**
     * Returns the normalised (0..1) top-left origin of the watermark box inside
     * the frame, accounting for [position], [padding] and the box's own
     * normalised [boxWidth] / [boxHeight].
     */
    fun origin(
        position: String,
        padding: Float,
        boxWidth: Float,
        boxHeight: Float
    ): Pair<Float, Float> {
        val p = padding.coerceIn(0f, 0.25f)
        val bw = boxWidth.coerceIn(0.01f, 0.99f)
        val bh = boxHeight.coerceIn(0.01f, 0.99f)
        val x = when (position) {
            WatermarkPosition.TOP_LEFT, WatermarkPosition.BOTTOM_LEFT -> p
            WatermarkPosition.TOP_RIGHT, WatermarkPosition.BOTTOM_RIGHT -> 1f - bw - p
            WatermarkPosition.CENTRE -> (1f - bw) / 2f
            else -> (1f - bw) / 2f
        }
        val y = when (position) {
            WatermarkPosition.TOP_LEFT, WatermarkPosition.TOP_RIGHT -> p
            WatermarkPosition.BOTTOM_LEFT, WatermarkPosition.BOTTOM_RIGHT -> 1f - bh - p
            WatermarkPosition.CENTRE -> (1f - bh) / 2f
            else -> (1f - bh) / 2f
        }
        return x.coerceIn(0f, 1f - bw) to y.coerceIn(0f, 1f - bh)
    }

    /** Base box size (normalised) implied by the size multiplier. */
    fun baseBox(size: Float): Float = size.coerceIn(WatermarkSettings.SIZE_MIN, WatermarkSettings.SIZE_MAX) * 0.18f

    /**
     * Normalised (frame-width/height) box for an image watermark of [aspect]
     * (width / height). Shared by the Compose preview and the export GL effect
     * so the PNG design has the same size and position in both.
     */
    fun imageBox(size: Float, aspect: Float): Pair<Float, Float> {
        val a = aspect.takeIf { it.isFinite() && it > 0f }?.coerceIn(0.2f, 8f) ?: 4f
        var w = baseBox(size)
        var h = w / a
        if (h > 0.35f) {
            h = 0.35f
            w = h * a
        }
        return w to h
    }

    /** Animation state for one instant; preview and export call this same function. */
    data class FrameState(val alpha: Float, val scale: Float, val translateX: Float)

    fun animationOf(settings: WatermarkSettings): WatermarkAnimation =
        runCatching { WatermarkAnimation.valueOf(settings.animation.uppercase()) }
            .getOrDefault(WatermarkAnimation.NONE)

    fun frameState(settings: WatermarkSettings, timeMs: Long): FrameState {
        val opacity = settings.opacity.coerceIn(WatermarkSettings.OPACITY_MIN, WatermarkSettings.OPACITY_MAX)
        val anim = animationOf(settings)
        if (anim == WatermarkAnimation.NONE) return FrameState(opacity, 1f, 0f)
        val duration = settings.animationDurationMs.coerceAtLeast(1L)
        val cycle = (timeMs.coerceAtLeast(0L) % duration).toFloat() / duration.toFloat()
        val speed = settings.animationSpeed.coerceIn(
            WatermarkSettings.ANIMATION_SPEED_MIN, WatermarkSettings.ANIMATION_SPEED_MAX
        )
        val phase = ((cycle * speed).let { it - kotlin.math.floor(it) }).coerceIn(0f, 1f)
        val twoPi = (2.0 * Math.PI).toFloat()
        return when (anim) {
            WatermarkAnimation.FADE -> {
                val fade = (0.5f - 0.5f * kotlin.math.cos(phase * twoPi)).coerceIn(0f, 1f)
                FrameState(opacity * (0.25f + 0.75f * fade), 1f, 0f)
            }
            WatermarkAnimation.SLIDE -> {
                val dir = when (settings.position) {
                    WatermarkPosition.TOP_LEFT, WatermarkPosition.BOTTOM_LEFT -> -1f
                    WatermarkPosition.CENTRE -> 0f
                    else -> 1f
                }
                FrameState(opacity * (0.35f + 0.65f * phase), 1f, dir * (1f - phase) * 0.35f)
            }
            WatermarkAnimation.PULSE ->
                FrameState(opacity, 1f + 0.08f * kotlin.math.sin(phase * twoPi), 0f)
            WatermarkAnimation.SHIMMER -> {
                val shimmer = 0.5f + 0.5f * kotlin.math.sin(phase * twoPi * 2f)
                FrameState(opacity * (0.55f + 0.45f * shimmer), 1f, 0f)
            }
            WatermarkAnimation.BOUNCE -> {
                val bounce = kotlin.math.abs(kotlin.math.sin(phase * Math.PI.toFloat()))
                FrameState(opacity, 1f + 0.12f * bounce, 0f)
            }
            WatermarkAnimation.NONE -> FrameState(opacity, 1f, 0f)
        }
    }
}
