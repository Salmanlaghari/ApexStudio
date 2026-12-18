package com.apexstudio.app.domain.model

import kotlinx.serialization.Serializable

@Serializable
data class CaptionWord(
    val word: String,
    val startMs: Long,
    val endMs: Long,
)

enum class TextAnim21(val engineId: String, val label: String) {
    NONE("NONE", "None"),
    FADE_IN("FADE_IN", "Fade In"),
    SLIDE_UP("SLIDE_UP", "Slide Up"),
    SLIDE_LEFT("SLIDE_LEFT", "Slide Left"),
    SLIDE_RIGHT("SLIDE_RIGHT", "Slide Right"),
    SLIDE_BOUNCE("SLIDE_BOUNCE", "Slide Bounce"),
    TYPEWRITER("TYPEWRITER", "Typewriter"),
    POP_SPRING("POP_SPRING", "Pop Spring"),
    BLUR_IN("BLUR_IN", "Blur In"),
    ZOOM_IN("ZOOM_IN", "Zoom In"),
    DROP_IN("DROP_IN", "Drop In"),
    PULSE("PULSE", "Pulse"),
    BOUNCE("BOUNCE", "Bounce"),
    SPIN_IN("SPIN_IN", "Spin In"),
    GLITCH_IN("GLITCH_IN", "Glitch In"),
    WAVE_IN("WAVE_IN", "Wave In"),
    FLIP_3D_X("3D_FLIP_X", "Flip 3D X"),
    ROTATE_3D_Y("3D_ROTATE_Y", "Rotate 3D Y"),
    DEPTH_WARP("3D_DEPTH_WARP", "Depth Warp"),
    SWING_3D("3D_SWING", "Swing 3D"),
    TUMBLE_3D("3D_TUMBLE", "Tumble 3D"),
    ISOMETRIC_3D("3D_ISOMETRIC", "Isometric 3D");

    companion object {
        fun fromEngineId(id: String): TextAnim21? =
            values().firstOrNull { it.engineId == id || it.name == id }
    }
}

data class TextStyleSpec(
    val fontFamily: String,
    val sizeScale: Float,
    val colorArgb: Long,
    val bgArgb: Long?,
    val strokeColorArgb: Long?,
    val shadowColorArgb: Long?,
    val isBold: Boolean,
    val isItalic: Boolean,
    val textAlign: String,
    val letterSpacingEm: Float,
    val gradientStartArgb: Long?,
    val gradientEndArgb: Long?,
) {
    companion object {
        fun from(overlay: TextOverlay): TextStyleSpec = TextStyleSpec(
            fontFamily = overlay.fontFamily,
            sizeScale = overlay.sizeScale,
            colorArgb = overlay.colorArgb,
            bgArgb = overlay.bgArgb,
            strokeColorArgb = overlay.strokeColorArgb,
            shadowColorArgb = overlay.shadowColorArgb,
            isBold = overlay.isBold,
            isItalic = overlay.isItalic,
            textAlign = overlay.textAlign,
            letterSpacingEm = overlay.letterSpacingEm,
            gradientStartArgb = overlay.gradientStartArgb,
            gradientEndArgb = overlay.gradientEndArgb,
        )
    }
}

enum class OverlayKind { TEXT, STICKER, CAPTION }

data class SafeAreaSpec(
    val leftFrac: Float = 0.05f,
    val topFrac: Float = 0.05f,
    val rightFrac: Float = 0.95f,
    val bottomFrac: Float = 0.95f,
) {
    fun clampX(x: Float): Float = x.coerceIn(leftFrac, rightFrac)
    fun clampY(y: Float): Float = y.coerceIn(topFrac, bottomFrac)
}
