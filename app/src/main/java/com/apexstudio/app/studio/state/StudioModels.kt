package com.apexstudio.app.studio.state

import androidx.annotation.DrawableRes
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorMatrix
import com.apexstudio.app.R
import kotlin.math.roundToInt

enum class StudioTab(val label: String) {
    VIDEO_EDITOR("Video Editor"),
    EXPORT("Export"),
    PHOTO_EDIT("Photo Edit"),
}

enum class EditorTool(val label: String) {
    SPLIT("Split"),
    TRIM("Trim"),
    TEXT("Text"),
    MUSIC("Music"),
    FILTERS("Filters"),
    STICKERS("Stickers"),
    TRANSITIONS("Transitions"),
}

enum class VideoFilterPreset(val label: String) {
    ORIGINAL("Original"),
    CINEMA("Cinema"),
    VIVID("Vivid"),
    NOIR("Noir"),
    SUNSET("Sunset"),
    COOL("Cool"),
}

enum class TransitionStyle(val label: String) {
    NONE("None"),
    FADE("Fade"),
    DISSOLVE("Dissolve"),
    ZOOM("Zoom"),
}

enum class StickerBadge(val label: String, val tag: String, val accent: Color) {
    LIVE("REC", "● REC", Color(0xFFF43F5E)),
    HD("4K", "4K HDR", Color(0xFF00E5FF)),
    STAR("TOP", "★ PRO", Color(0xFFF59E0B)),
    WAVE("VIBE", "♪ VIBE", Color(0xFF8B5CF6)),
}

@Immutable
data class MediaLibraryClip(
    val id: String,
    val name: String,
    val durationSec: Float,
    @DrawableRes val imageRes: Int,
    val category: String,
    val color: Color,
)

@Immutable
data class TimelineClip(
    val id: String,
    val libraryId: String,
    val name: String,
    @DrawableRes val imageRes: Int,
    val startSec: Float,
    val durationSec: Float,
    val color: Color,
    val opacity: Float = 1f,
    val scale: Float = 1f,
    val rotationDeg: Float = 0f,
    val speed: Float = 1f,
    val filter: VideoFilterPreset = VideoFilterPreset.ORIGINAL,
    val transition: TransitionStyle = TransitionStyle.NONE,
) {
    val endSec: Float get() = startSec + durationSec
}

@Immutable
data class TextOverlayItem(
    val id: String,
    val text: String,
    val startSec: Float,
    val durationSec: Float,
)

@Immutable
data class AudioTrackItem(
    val id: String,
    val title: String,
    val startSec: Float,
    val durationSec: Float,
    val volume: Float = 0.85f,
    val muted: Boolean = false,
)

enum class ExportFormat(val label: String, val extension: String, val multiplier: Float) {
    MP4("MP4", "mp4", 1.0f),
    MOV("MOV", "mov", 1.32f),
    WEBM("WEBM", "webm", 0.78f),
}

enum class ExportResolution(val label: String, val bitrateMbps: Float, val details: String) {
    HD_720("720p", 6.5f, "1280 × 720"),
    FHD_1080("1080p", 12.0f, "1920 × 1080"),
    UHD_4K("4K", 36.0f, "3840 × 2160"),
}

enum class ExportQuality(val label: String, val factor: Float) {
    LOW("Low", 0.58f),
    MEDIUM("Medium", 0.82f),
    HIGH("High", 1.0f),
}

@Immutable
data class ExportConfig(
    val baseName: String = "My_Video",
    val format: ExportFormat = ExportFormat.MP4,
    val resolution: ExportResolution = ExportResolution.FHD_1080,
    val fps: Int = 30,
    val quality: ExportQuality = ExportQuality.HIGH,
    val isExporting: Boolean = false,
    val progress: Float = 0f,
    val statusText: String = "",
    val completed: Boolean = false,
) {
    val fileName: String
        get() {
            val cleaned = baseName.trim().ifEmpty { "My_Video" }
                .substringBeforeLast('.')
                .ifEmpty { "My_Video" }
            return "$cleaned.${format.extension}"
        }

    fun estimatedSizeMb(durationSec: Float): Float {
        val safeDuration = durationSec.coerceAtLeast(1f)
        val fpsFactor = when (fps) {
            24 -> 0.88f
            60 -> 1.48f
            else -> 1.0f
        }
        val mbps = resolution.bitrateMbps * quality.factor * fpsFactor * format.multiplier
        return ((mbps * safeDuration) / 8f).coerceAtLeast(0.4f)
    }
}

enum class PhotoFilterPreset(val label: String) {
    ORIGINAL("Original"),
    VIVID("Vivid"),
    MONO("Mono"),
    SUNSET("Sunset"),
    FILM("Film"),
    COOL("Cool"),
}

enum class CropRatio(val label: String, val ratio: Float) {
    SQUARE("1:1", 1f),
    PORTRAIT_4_5("4:5", 4f / 5f),
    VERTICAL_9_16("9:16", 9f / 16f),
    LANDSCAPE_16_9("16:9", 16f / 9f),
}

@Immutable
data class PhotoAdjustments(
    val brightness: Float = 0f,   // -1f .. 1f
    val contrast: Float = 0f,     // -1f .. 1f
    val saturation: Float = 0f,   // -1f .. 1f
    val warmth: Float = 0f,       // -1f .. 1f
    val sharpness: Float = 0f,    // 0f .. 1f
    val vignette: Float = 0f,     // 0f .. 1f
    val filter: PhotoFilterPreset = PhotoFilterPreset.ORIGINAL,
    val cropRatio: CropRatio = CropRatio.PORTRAIT_4_5,
    val splitFraction: Float = 0.5f,
    val savedAtLabel: String? = null,
) {
    val isDefault: Boolean
        get() = brightness == 0f && contrast == 0f && saturation == 0f &&
            warmth == 0f && sharpness == 0f && vignette == 0f &&
            filter == PhotoFilterPreset.ORIGINAL && cropRatio == CropRatio.PORTRAIT_4_5
}

@Immutable
data class StudioUiState(
    val activeTab: StudioTab = StudioTab.VIDEO_EDITOR,
    val mediaLibrary: List<MediaLibraryClip> = defaultMediaLibrary(),
    val searchQuery: String = "",
    val clips: List<TimelineClip> = defaultTimelineClips(),
    val selectedClipId: String = "tl_1",
    val playheadSec: Float = 8f,
    val isPlaying: Boolean = false,
    val audioTracks: List<AudioTrackItem> = defaultAudioTracks(),
    val textOverlays: List<TextOverlayItem> = defaultTextOverlays(),
    val activeSticker: StickerBadge? = null,
    val activeTool: EditorTool? = null,
    val editorNotice: String? = null,
    val exportConfig: ExportConfig = ExportConfig(),
    val photoAdjustments: PhotoAdjustments = PhotoAdjustments(),
) {
    val totalDurationSec: Float
        get() = clips.maxOfOrNull { it.endSec }?.coerceAtLeast(10f) ?: 24f

    val selectedClip: TimelineClip?
        get() = clips.firstOrNull { it.id == selectedClipId } ?: clips.firstOrNull()

    val clipAtPlayhead: TimelineClip?
        get() = clips.firstOrNull { playheadSec >= it.startSec && playheadSec < it.endSec }
            ?: selectedClip

    val activeTextAtPlayhead: TextOverlayItem?
        get() = textOverlays.firstOrNull { playheadSec >= it.startSec && playheadSec < it.startSec + it.durationSec }

    val filteredLibrary: List<MediaLibraryClip>
        get() {
            val q = searchQuery.trim()
            if (q.isEmpty()) return mediaLibrary
            return mediaLibrary.filter {
                it.name.contains(q, ignoreCase = true) ||
                    it.category.contains(q, ignoreCase = true)
            }
        }
}

fun defaultMediaLibrary(): List<MediaLibraryClip> = listOf(
    MediaLibraryClip("m1", "Mountain Lake", 24f, R.drawable.img_mountain_lake, "Nature", Color(0xFF7C3AED)),
    MediaLibraryClip("m2", "City Night", 18f, R.drawable.img_city_night, "Urban", Color(0xFF06B6D4)),
    MediaLibraryClip("m3", "Ocean Wave", 15f, R.drawable.img_ocean_wave, "Coastal", Color(0xFF3B82F6)),
    MediaLibraryClip("m4", "Forest Mist", 21f, R.drawable.img_forest_mist, "Nature", Color(0xFF10B981)),
)

fun defaultTimelineClips(): List<TimelineClip> = listOf(
    TimelineClip("tl_1", "m1", "Mountain Lake", R.drawable.img_mountain_lake, 0f, 10f, Color(0xFF7C3AED)),
    TimelineClip("tl_2", "m2", "City Night", R.drawable.img_city_night, 10f, 7f, Color(0xFF06B6D4), transition = TransitionStyle.DISSOLVE),
    TimelineClip("tl_3", "m3", "Ocean Wave", R.drawable.img_ocean_wave, 17f, 7f, Color(0xFF3B82F6), transition = TransitionStyle.FADE),
)

fun defaultAudioTracks(): List<AudioTrackItem> = listOf(
    AudioTrackItem("a1", "Ambient Horizon.wav", 0f, 24f, volume = 0.85f),
)

fun defaultTextOverlays(): List<TextOverlayItem> = listOf(
    TextOverlayItem("txt_1", "ALPINE ECHOES", 2f, 8f),
)

fun formatTimeSec(seconds: Float): String {
    val total = seconds.coerceAtLeast(0f).roundToInt()
    val m = total / 60
    val s = total % 60
    return "%02d:%02d".format(m, s)
}

/** Build a real Compose [ColorMatrix] combining preset + user sliders + sharpness punch. */
fun buildPhotoColorMatrix(adj: PhotoAdjustments): ColorMatrix {
    val presetMatrix = buildPresetColorMatrix(adj.filter)

    // Contrast (with subtle clarity/sharpness contrast kick)
    val c = (1f + adj.contrast * 0.72f + adj.sharpness * 0.24f).coerceIn(0.25f, 2.2f)
    val brightnessOffset = (adj.brightness * 90f) + 128f * (1f - c)
    val bcMatrix = ColorMatrix(
        floatArrayOf(
            c, 0f, 0f, 0f, brightnessOffset,
            0f, c, 0f, 0f, brightnessOffset,
            0f, 0f, c, 0f, brightnessOffset,
            0f, 0f, 0f, 1f, 0f,
        )
    )

    // Saturation
    val sat = (1f + adj.saturation + adj.sharpness * 0.12f).coerceIn(0f, 2.4f)
    val satMatrix = ColorMatrix().apply { setToSaturation(sat) }

    // Warmth (shifts red/blue balance smoothly)
    val w = adj.warmth * 28f
    val warmMatrix = ColorMatrix(
        floatArrayOf(
            1f, 0f, 0f, 0f, w,
            0f, 1f, 0f, 0f, w * 0.25f,
            0f, 0f, 1f, 0f, -w,
            0f, 0f, 0f, 1f, 0f,
        )
    )

    return ColorMatrix().apply {
        timesAssign(presetMatrix)
        timesAssign(satMatrix)
        timesAssign(warmMatrix)
        timesAssign(bcMatrix)
    }
}

fun buildPresetColorMatrix(preset: PhotoFilterPreset): ColorMatrix = when (preset) {
    PhotoFilterPreset.ORIGINAL -> ColorMatrix()
    PhotoFilterPreset.VIVID -> ColorMatrix().apply { setToSaturation(1.42f) }
    PhotoFilterPreset.MONO -> ColorMatrix().apply { setToSaturation(0f) }
    PhotoFilterPreset.SUNSET -> ColorMatrix(
        floatArrayOf(
            1.16f, 0.05f, 0f, 0f, 18f,
            0f, 1.0f, 0f, 0f, 6f,
            0f, 0f, 0.84f, 0f, -12f,
            0f, 0f, 0f, 1f, 0f,
        )
    )
    PhotoFilterPreset.FILM -> ColorMatrix(
        floatArrayOf(
            0.94f, 0.06f, 0.02f, 0f, 12f,
            0.03f, 0.96f, 0.03f, 0f, 8f,
            0.02f, 0.04f, 0.88f, 0f, 10f,
            0f, 0f, 0f, 1f, 0f,
        )
    )
    PhotoFilterPreset.COOL -> ColorMatrix(
        floatArrayOf(
            0.88f, 0f, 0.04f, 0f, -6f,
            0f, 0.98f, 0.05f, 0f, 2f,
            0.04f, 0.06f, 1.18f, 0f, 16f,
            0f, 0f, 0f, 1f, 0f,
        )
    )
}

fun buildVideoFilterColorMatrix(preset: VideoFilterPreset): ColorMatrix = when (preset) {
    VideoFilterPreset.ORIGINAL -> ColorMatrix()
    VideoFilterPreset.CINEMA -> ColorMatrix(
        floatArrayOf(
            1.08f, 0.02f, 0f, 0f, -8f,
            0f, 1.02f, 0.02f, 0f, -4f,
            0f, 0.04f, 1.12f, 0f, 8f,
            0f, 0f, 0f, 1f, 0f,
        )
    )
    VideoFilterPreset.VIVID -> ColorMatrix().apply { setToSaturation(1.48f) }
    VideoFilterPreset.NOIR -> ColorMatrix().apply { setToSaturation(0f) }
    VideoFilterPreset.SUNSET -> buildPresetColorMatrix(PhotoFilterPreset.SUNSET)
    VideoFilterPreset.COOL -> buildPresetColorMatrix(PhotoFilterPreset.COOL)
}
