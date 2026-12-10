package com.apexstudio.app.ui.screens.editor

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.apexstudio.app.data.segmentation.BodyEffectCompositor
import com.apexstudio.app.data.segmentation.MatteFrameGrabber
import com.apexstudio.app.data.segmentation.MattePostProcessor
import com.apexstudio.app.data.segmentation.MatteProvider
import com.apexstudio.app.data.segmentation.MediaPipeMatteProvider
import com.apexstudio.app.domain.model.ClipTimeMapping
import com.apexstudio.app.domain.model.BodyEffectMode
import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.domain.model.sanitized
import com.apexstudio.app.domain.model.SpeedCurveMath
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Grab cadence while playing; paused frames re-grab on every seek. */
private const val PLAYING_GRAB_INTERVAL_MS = 120L

/** Mutable temporal state for one overlay instance (not Compose state). */
private class MatteTemporalState {
    var clipId: String? = null
    var smoothedMask: FloatArray? = null
    var lastTimestampMs: Long? = null
    var publishedBitmap: Bitmap? = null
    var errorReportedForClipId: String? = null
}

/**
 * Live preview matte for the per-clip Background Removal toggle
 * (PR-A, preview only).
 *
 * The preview player in this app has no GL compositor
 * (`ExoPlayer.setVideoEffects` is never called on it), so the matte
 * is a Compose layer in the same spirit as
 * [EditorPausedSourcePreview]: the current frame is grabbed with
 * MediaMetadataRetriever at the playhead's source position,
 * segmented on-device by a [MatteProvider], temporally smoothed by
 * [MattePostProcessor], and drawn as a cutout bitmap over a
 * checkerboard backdrop. The raw player keeps running underneath —
 * it owns audio and the playhead clock, and it is what the user
 * sees again the moment segmentation fails or the toggle goes off.
 *
 * While playing, grabs are throttled to one per
 * [PLAYING_GRAB_INTERVAL_MS] bucket and coalesced by produceState
 * (a slow grab simply skips buckets; nothing queues). While paused,
 * every seek re-grabs immediately. Results are keyed by source
 * timestamp; a mask whose playhead has since jumped more than
 * [MattePostProcessor.TEMPORAL_RESET_GAP_MS] restarts the temporal
 * smoothing instead of blending across the cut.
 */
@Composable
fun BackgroundRemovalMatteOverlay(
    clip: MediaClip,
    clips: List<MediaClip>,
    playheadMs: Long,
    isPlaying: Boolean,
    onError: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val temporal = remember { MatteTemporalState() }

    val provider = remember {
        runCatching { MediaPipeMatteProvider.create(context) }.getOrNull()
    }
    DisposableEffect(provider) {
        onDispose { provider?.close() }
    }

    val localOutputTime = (playheadMs - SpeedCurveMath.timelineStartMsForClip(clips, clip))
        .coerceAtLeast(0L)
    val sourceTimeMs = clip.trimStartMs + ClipTimeMapping.mainSourceOffsetAtOutputMs(clip, localOutputTime)
    val grabKey = if (isPlaying) sourceTimeMs / PLAYING_GRAB_INTERVAL_MS else sourceTimeMs

    // PR-C: edge controls ride along with the clip's settings; a
    // slider change updates the clip, recomposes this overlay, and
    // the new values apply to the next grabbed frame — the same
    // floats the export bake uses (MatteClipBaker), so preview and
    // export edges match by construction.
    val edgeSettings = clip.backgroundRemoval.sanitized()
    val bodySettings = clip.bodyEffect.sanitized()
    val cutout by produceState<Bitmap?>(
        null, clip.id, clip.uri, grabKey, provider, edgeSettings.featherPx,
        edgeSettings.spillSuppression, bodySettings
    ) {
        val activeProvider = provider
        if (activeProvider == null) {
            if (temporal.errorReportedForClipId != clip.id) {
                temporal.errorReportedForClipId = clip.id
                onError("Background removal is unavailable on this device.")
            }
            value = null
            return@produceState
        }
        val result = withContext(Dispatchers.IO) {
            runCatching {
                val frame = MatteFrameGrabber.grabFrame(context, clip.uri, sourceTimeMs)
                try {
                    val matte = activeProvider.segment(frame, sourceTimeMs).getOrThrow()
                    val reset = temporal.clipId != clip.id ||
                        MattePostProcessor.shouldResetTemporal(temporal.lastTimestampMs, sourceTimeMs)
                    val smoothed = MattePostProcessor.smoothTemporal(
                        if (reset) null else temporal.smoothedMask,
                        matte.confidence
                    )
                    temporal.clipId = clip.id
                    temporal.smoothedMask = smoothed
                    temporal.lastTimestampMs = sourceTimeMs
                    val pixels = IntArray(frame.width * frame.height)
                    frame.getPixels(pixels, 0, frame.width, 0, 0, frame.width, frame.height)
                    val cutPixels = MattePostProcessor.applyMatteToPixels(
                        pixels, frame.width, frame.height,
                        smoothed, matte.maskWidth, matte.maskHeight,
                        featherPx = edgeSettings.featherPx,
                        spillSuppression = edgeSettings.spillSuppression
                    )
                    // Body effect: composite the finished look here
                    // (same compositor as the export bake) instead of
                    // showing the raw cutout over the checkerboard.
                    val displayPixels = if (bodySettings.mode != BodyEffectMode.NONE) {
                        BodyEffectCompositor.compose(
                            pixels, cutPixels, frame.width, frame.height, bodySettings
                        )
                    } else {
                        cutPixels
                    }
                    Bitmap.createBitmap(displayPixels, frame.width, frame.height, Bitmap.Config.ARGB_8888)
                } finally {
                    if (!frame.isRecycled) frame.recycle()
                }
            }
        }
        result.fold(
            onSuccess = { bitmap ->
                val old = temporal.publishedBitmap
                temporal.publishedBitmap = bitmap
                value = bitmap
                if (old != null && old !== bitmap && !old.isRecycled) old.recycle()
            },
            onFailure = {
                if (temporal.errorReportedForClipId != clip.id) {
                    temporal.errorReportedForClipId = clip.id
                    onError("Background removal is unavailable on this device.")
                }
                value = null
            }
        )
    }

    Box(modifier = modifier.fillMaxSize()) {
        if (cutout != null) {
            // Checkerboard means "transparent here" — only for the
            // plain cutout; body-effect composites are opaque.
            if (bodySettings.mode == BodyEffectMode.NONE) Canvas(modifier = Modifier.fillMaxSize()) {
                val cell = 24.dp.toPx()
                val light = Color(0xFF3A3F4E)
                val dark = Color(0xFF232733)
                var row = 0
                var y = 0f
                while (y < size.height) {
                    var col = row % 2
                    var x = 0f
                    while (x < size.width) {
                        drawRect(
                            color = if (col % 2 == 0) light else dark,
                            topLeft = Offset(x, y),
                            size = Size(minOf(cell, size.width - x), minOf(cell, size.height - y))
                        )
                        x += cell
                        col++
                    }
                    y += cell
                    row++
                }
            }
            Image(
                bitmap = cutout!!.asImageBitmap(),
                contentDescription = "Background removed preview",
                contentScale = ContentScale.FillBounds,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}
