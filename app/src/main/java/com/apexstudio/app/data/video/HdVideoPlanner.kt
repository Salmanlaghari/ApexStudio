package com.apexstudio.app.data.video

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import com.apexstudio.app.domain.model.ExportResolution
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** How an "HD Video" export will enhance the selected source. */
enum class HdVideoMode { UPSCALE_AND_COLOR, COLOR_ONLY }

/** Facts about a source file, read by [HdVideoPlanner.probe]; plain values so planning stays JVM-testable. */
data class HdSourceProbe(
    val width: Int,
    val height: Int,
    val rotation: Int = 0,
    val durationMs: Long,
    val frameRate: Int = 0, // 0 = unknown; the upscale engine re-validates while rendering
    val audioMime: String? = null, // null = no audio track
    val audioTrackCount: Int = 0
)

/** The enhancement decision for one source, with the honest user-facing explanation. */
data class HdVideoPlan(
    val mode: HdVideoMode,
    val note: String,
    val outputWidth: Int = 0, // display-oriented ×3 size; 0 in COLOR_ONLY mode
    val outputHeight: Int = 0
)

/**
 * Decides how the export-sheet "HD Video" option enhances a source: the existing on-device
 * ESPCN ×3 upscale ([VideoUpscaleEngine]) plus the deterministic colour lift
 * ([ProjectVideoPresets.COLOR_LIFT_EFFECT_ID]) when the source is inside the upscale
 * envelope, or the colour lift alone — with the reason stated, never a silent fake
 * upscale — when it is not. Pure planning only; rendering stays in the existing engines.
 */
object HdVideoPlanner {

    /** Mirrors [VideoUpscaleEngine.validateSource]'s frame check, in either orientation. */
    fun isWithinUpscaleEnvelope(width: Int, height: Int, durationMs: Long): Boolean {
        if (width < 2 || height < 2 || width % 2 != 0 || height % 2 != 0) return false
        val landscape = width <= VideoUpscaleEngine.MAX_INPUT_WIDTH && height <= VideoUpscaleEngine.MAX_INPUT_HEIGHT
        val portrait = width <= VideoUpscaleEngine.MAX_INPUT_HEIGHT && height <= VideoUpscaleEngine.MAX_INPUT_WIDTH
        if (!landscape && !portrait) return false
        if (durationMs !in 1..VideoUpscaleEngine.MAX_DURATION_MS) return false
        // The 9,000-frame cap at the 30 fps ceiling, matching the engine's own check.
        if ((durationMs * VideoUpscaleEngine.MAX_FPS + 999L) / 1000L > 9_000L) return false
        return true
    }

    fun planFor(probe: HdSourceProbe): HdVideoPlan {
        val colorOnly = { reason: String ->
            HdVideoPlan(HdVideoMode.COLOR_ONLY, "$reason Colour enhance only was applied — no upscale.")
        }
        if (probe.width <= 0 || probe.height <= 0 || probe.durationMs <= 0L) {
            return colorOnly("This video's size couldn't be read.")
        }
        if (!isWithinUpscaleEnvelope(probe.width, probe.height, probe.durationMs)) {
            val dimsFit = (probe.width <= VideoUpscaleEngine.MAX_INPUT_WIDTH && probe.height <= VideoUpscaleEngine.MAX_INPUT_HEIGHT) ||
                (probe.width <= VideoUpscaleEngine.MAX_INPUT_HEIGHT && probe.height <= VideoUpscaleEngine.MAX_INPUT_WIDTH)
            return colorOnly(
                if (!dimsFit) "This video is ${probe.width}×${probe.height}, larger than the AI upscale limit of 640×360 (portrait 360×640)."
                else "This video is longer than the AI upscale limit of 5 minutes."
            )
        }
        // Faster than 30 fps is processed at 30 fps (frame drop),
        // not rejected.
        if (probe.audioTrackCount > 1) {
            return colorOnly("This video has more than one audio track, which AI upscale can't carry.")
        }
        if (probe.audioMime != null && probe.audioMime != MediaFormat.MIMETYPE_AUDIO_AAC) {
            return colorOnly("This video's audio isn't AAC, which AI upscale needs to carry the sound.")
        }
        val swapped = probe.rotation == 90 || probe.rotation == 270
        val displayWidth = if (swapped) probe.height else probe.width
        val displayHeight = if (swapped) probe.width else probe.height
        val outWidth = displayWidth * VideoUpscaleEngine.SCALE
        val outHeight = displayHeight * VideoUpscaleEngine.SCALE
        return HdVideoPlan(
            mode = HdVideoMode.UPSCALE_AND_COLOR,
            note = "AI-upscaled ×3 to ${outWidth}×${outHeight} with colour enhance, on-device." +
                if (probe.frameRate > VideoUpscaleEngine.MAX_FPS) " Processed at 30 fps." else "",
            outputWidth = outWidth,
            outputHeight = outHeight
        )
    }

    /** HD Video exports never render above 1080p; a lower user choice is kept as-is. */
    fun capResolutionAt1080(resolution: String): String =
        when (ExportResolution.canonical(resolution)) {
            "720P" -> "720P"
            else -> "1080P"
        }

    /** Reads the same track facts [VideoUpscaleEngine] validates, without opening a model session. */
    suspend fun probe(context: Context, sourceUri: String): HdSourceProbe = withContext(Dispatchers.IO) {
        val app = context.applicationContext
        val uri = Uri.parse(sourceUri)
        val extractor = MediaExtractor()
        val retriever = MediaMetadataRetriever()
        try {
            extractor.setDataSource(app, uri, null)
            var videoFormat: MediaFormat? = null
            var audioMime: String? = null
            var audioTracks = 0
            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME) ?: continue
                when {
                    mime.startsWith("video/") && videoFormat == null -> videoFormat = format
                    mime.startsWith("audio/") -> {
                        audioTracks++
                        if (audioMime == null) audioMime = mime
                    }
                }
            }
            val format = videoFormat ?: return@withContext HdSourceProbe(0, 0, durationMs = 0L)
            val durationUs = if (format.containsKey(MediaFormat.KEY_DURATION)) format.getLong(MediaFormat.KEY_DURATION) else 0L
            val rotation = try {
                retriever.setDataSource(app, uri)
                val raw = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
                ((raw % 360) + 360) % 360
            } catch (_: Exception) { 0 }
            HdSourceProbe(
                width = if (format.containsKey(MediaFormat.KEY_WIDTH)) {
                    if (android.os.Build.VERSION.SDK_INT >= 29) {
                        format.getInteger(MediaFormat.KEY_WIDTH)
                    } else 0
                } else 0,
                height = if (format.containsKey(MediaFormat.KEY_HEIGHT)) {
                    if (android.os.Build.VERSION.SDK_INT >= 29) {
                        format.getInteger(MediaFormat.KEY_HEIGHT)
                    } else 0
                } else 0,
                rotation = rotation,
                durationMs = (durationUs + 999L) / 1000L,
                frameRate = if (format.containsKey(MediaFormat.KEY_FRAME_RATE)) {
                    if (android.os.Build.VERSION.SDK_INT >= 29) {
                        format.getInteger(MediaFormat.KEY_FRAME_RATE)
                    } else 0
                } else 0,
                audioMime = audioMime,
                audioTrackCount = audioTracks
            )
        } finally {
            extractor.release()
            try { retriever.release() } catch (_: Exception) { }
        }
    }
}
