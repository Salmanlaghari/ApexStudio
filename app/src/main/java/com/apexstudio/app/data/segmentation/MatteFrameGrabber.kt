package com.apexstudio.app.data.segmentation

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build

/**
 * Grabs one frame of a clip at a source timestamp for the preview
 * matte, using the same approach as EditorPausedSourcePreview:
 * [MediaMetadataRetriever] off the main thread, longest side capped
 * at [MAX_FRAME_SIDE_PX] (720) — large enough that the upscaled
 * 256x256 model mask is the quality limit, small enough that a grab
 * + segment cycle stays well inside the preview cadence.
 *
 * A fresh retriever is opened per grab: the preview switches clips
 * and seeks freely, and holding a retriever open across those
 * transitions buys little while adding lifecycle risk.
 * OPTION_CLOSEST gives the exact frame at the playhead — but it is
 * the EXPENSIVE option: the retriever decodes forward from the
 * previous keyframe, which can take far longer than a preview frame
 * interval on a mid-range phone. That is why this grabber is now
 * only the paused/seek path and the playing fallback, always behind
 * the single-flight paced worker in BackgroundRemovalMatteOverlay;
 * while playing, the preview captures the player's own displayed
 * frame instead (MattePreviewFrameSource). Never call this in a
 * launch-per-tick loop: overlapping grabs starve the player.
 */
object MatteFrameGrabber {

    const val MAX_FRAME_SIDE_PX = 720

    fun grabFrame(
        context: Context,
        uriString: String,
        sourceTimeMs: Long,
        maxSidePx: Int = MAX_FRAME_SIDE_PX
    ): Bitmap {
        val retriever = MediaMetadataRetriever()
        try {
            val uri = Uri.parse(uriString)
            when (uri.scheme) {
                null, "" -> retriever.setDataSource(uriString)
                "file" -> retriever.setDataSource(uri.path ?: throw IllegalArgumentException("Invalid video URI"))
                else -> retriever.setDataSource(context, uri)
            }
            val w = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                ?.toIntOrNull() ?: 0
            val h = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                ?.toIntOrNull() ?: 0
            require(w > 0 && h > 0) { "Source dimensions unavailable" }
            val factor = minOf(1f, maxSidePx.coerceAtLeast(1).toFloat() / maxOf(w, h))
            val targetW = (w * factor).toInt().coerceAtLeast(1)
            val targetH = (h * factor).toInt().coerceAtLeast(1)
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                retriever.getScaledFrameAtTime(
                    sourceTimeMs * 1000L,
                    MediaMetadataRetriever.OPTION_CLOSEST,
                    targetW,
                    targetH
                ) ?: throw IllegalStateException("Source frame unavailable")
            } else {
                val full = retriever.getFrameAtTime(
                    sourceTimeMs * 1000L,
                    MediaMetadataRetriever.OPTION_CLOSEST
                ) ?: throw IllegalStateException("Source frame unavailable")
                val scaled = Bitmap.createScaledBitmap(full, targetW, targetH, true)
                if (scaled !== full) full.recycle()
                scaled
            }
        } finally {
            retriever.release()
        }
    }
}
