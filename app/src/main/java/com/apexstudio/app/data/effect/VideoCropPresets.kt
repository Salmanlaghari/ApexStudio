package com.apexstudio.app.data.effect

import com.apexstudio.app.domain.model.VideoCropSettings

/** Twenty-six crop choices; ratio values are displayed output width / height. */
enum class VideoCropPreset(val id: String, val label: String, val aspectRatio: Float?) {
    FREE("free", "Free", null),
    SQUARE("1:1", "1:1", 1f),
    PORTRAIT_4_5("4:5", "4:5", 4f / 5f),
    PORTRAIT_3_4("3:4", "3:4", 3f / 4f),
    PORTRAIT_2_3("2:3", "2:3", 2f / 3f),
    PORTRAIT_9_16("9:16", "9:16", 9f / 16f),
    LANDSCAPE_5_4("5:4", "5:4", 5f / 4f),
    LANDSCAPE_4_3("4:3", "4:3", 4f / 3f),
    LANDSCAPE_3_2("3:2", "3:2", 3f / 2f),
    LANDSCAPE_16_9("16:9", "16:9", 16f / 9f),
    ULTRAWIDE_21_9("21:9", "21:9", 21f / 9f),
    TALL_9_21("9:21", "9:21", 9f / 21f),
    CINEMASCOPE_239("2.39:1", "2.39:1", 239f / 100f),
    THEATRICAL_185("1.85:1", "1.85:1", 185f / 100f),
    WIDE_2_1("2:1", "2:1", 2f),
    TALL_1_2("1:2", "1:2", 1f / 2f),
    BANNER_3_1("3:1", "3:1", 3f),
    BANNER_4_1("4:1", "4:1", 4f),
    PHOTO_7_5("7:5", "7:5", 7f / 5f),
    PHOTO_5_7("5:7", "5:7", 5f / 7f),
    DISPLAY_8_5("8:5", "8:5", 8f / 5f),
    TALL_5_8("5:8", "5:8", 5f / 8f),
    PRINT_6_5("6:5", "6:5", 6f / 5f),
    PRINT_5_6("5:6", "5:6", 5f / 6f),
    PHOTO_3_5("3:5", "3:5", 3f / 5f),
    PHOTO_5_3("5:3", "5:3", 5f / 3f);

    /** Largest centered normalized window with this output aspect. */
    fun centeredWindow(sourceAspect: Float): VideoCropSettings {
        val ratio = aspectRatio ?: return VideoCropSettings(presetId = id)
        val source = sourceAspect.takeIf { it.isFinite() && it > 0f } ?: ratio
        val (w, h) = if (ratio >= source) {
            1f to (source / ratio).coerceIn(0.01f, 1f)
        } else {
            (ratio / source).coerceIn(0.01f, 1f) to 1f
        }
        val left = (1f - w) / 2f
        val top = (1f - h) / 2f
        return VideoCropSettings(
            left = left,
            top = top,
            right = left + w,
            bottom = top + h,
            presetId = id
        )
    }

    companion object {
        val all: List<VideoCropPreset> = entries
        fun byId(id: String?): VideoCropPreset? = entries.firstOrNull { it.id == id }
    }
}
