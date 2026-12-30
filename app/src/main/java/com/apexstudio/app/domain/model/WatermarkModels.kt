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
    fun isNone() = id == NONE_ID
    fun isLogo() = kind == "png" || kind == "logo"
    fun isText() = kind == "text"
    fun isCustom() = kind == "custom"
}

const val WATERMARK_NONE_ID = "none"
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
 * Default = off / None, so no watermark is forced or auto-applied. The user
 * chooses Text "ApexStudio", a built-in PNG variant, or a custom PNG.
 */
@Serializable
data class WatermarkSettings(
    /** Master on/off switch. When false nothing is rendered or exported. */
    val enabled: Boolean = false,
    /** Id of the selected preset from [WatermarkPresets.all], or [WATERMARK_NONE_ID]. */
    val presetId: String = WATERMARK_NONE_ID,
    /** Custom watermark text (used by text presets). Default "ApexStudio". */
    val text: String = WATERMARK_DEFAULT_TEXT,
    /** App-private file URI of an uploaded custom PNG (used by custom kind). */
    val customPngUri: String? = null,
    /** Built-in PNG design id (used by png kind). */
    val pngDesignId: String? = null,
    /** Watermark kind: text | png | custom. */
    val kind: String = WatermarkKind.TEXT,
    /** Size multiplier 0.25 .. 4.0 over the preset/design base size. */
    val size: Float = 1f,
    /** Opacity 0 .. 1 (shown as 0-100% in the UI). */
    val opacity: Float = 0.6f,
    /** Corner / centre position. */
    val position: String = WatermarkPosition.CENTRE,
    /** Normalised edge padding 0 .. 0.25. */
    val padding: Float = 0.05f,
    /** Animation: none | fade | slide | pulse | shimmer | bounce. Default none. */
    val animation: String = WatermarkAnimation.NONE.name.lowercase(),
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

    fun sanitized(): WatermarkSettings = copy(
        size = size.coerceIn(SIZE_MIN, SIZE_MAX),
        opacity = opacity.coerceIn(OPACITY_MIN, OPACITY_MAX),
        padding = padding.coerceIn(PADDING_MIN, PADDING_MAX),
        animationDurationMs = animationDurationMs.coerceIn(ANIMATION_DURATION_MIN_MS, ANIMATION_DURATION_MAX_MS),
        animationSpeed = animationSpeed.coerceIn(ANIMATION_SPEED_MIN, ANIMATION_SPEED_MAX),
        position = when (position) {
            WatermarkPosition.TOP_LEFT, WatermarkPosition.TOP_RIGHT,
            WatermarkPosition.BOTTOM_LEFT, WatermarkPosition.BOTTOM_RIGHT,
            WatermarkPosition.CENTRE -> position
            else -> WatermarkPosition.CENTRE
        },
        kind = when (kind) {
            WatermarkKind.TEXT, WatermarkKind.PNG, WatermarkKind.CUSTOM -> kind
            else -> WatermarkKind.TEXT
        },
        animation = when (val a = WatermarkAnimation.valueOf(animation.uppercase())) {
            WatermarkAnimation.NONE, WatermarkAnimation.FADE, WatermarkAnimation.SLIDE,
            WatermarkAnimation.PULSE, WatermarkAnimation.SHIMMER, WatermarkAnimation.BOUNCE -> a.name.lowercase()
        },
        presetId = if (WatermarkPresets.find(presetId) == null) WATERMARK_NONE_ID else presetId,
        pngDesignId = pngDesignId.takeIf { WatermarkPngDesigns.ids.contains(it) }
    )

    /** Effective position: None presets render nowhere; otherwise the chosen position. */
    fun effectivePosition(): String? =
        if (!enabled || presetId == WATERMARK_NONE_ID) null else position

    /** Whether this selection renders a PNG/image design (built-in or custom). */
    fun isImageKind(): Boolean = kind == WatermarkKind.PNG || kind == WatermarkKind.CUSTOM

    /** The design to render for image kinds; null when not a PNG/custom image. */
    fun selectedPngDesign(): WatermarkPngDesign? =
        if (kind == WatermarkKind.PNG) WatermarkPngDesigns.find(pngDesignId) else null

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
}
