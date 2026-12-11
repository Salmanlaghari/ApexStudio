package com.apexstudio.app.ui.screens.editor

import android.content.Context
import android.graphics.Bitmap
import android.os.SystemClock
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.apexstudio.app.data.segmentation.BodyEffectCompositor
import com.apexstudio.app.data.segmentation.MatteFrameGrabber
import com.apexstudio.app.data.segmentation.MattePostProcessor
import com.apexstudio.app.data.segmentation.MattePreviewFrameSource
import com.apexstudio.app.data.segmentation.MattePreviewPacer
import com.apexstudio.app.data.segmentation.MatteProvider
import com.apexstudio.app.data.segmentation.MediaPipeMatteProvider
import com.apexstudio.app.domain.model.BodyEffectMode
import com.apexstudio.app.domain.model.BodyEffectSettings
import com.apexstudio.app.domain.model.ClipTimeMapping
import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.domain.model.SpeedCurveMath
import com.apexstudio.app.domain.model.sanitized
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.coroutineContext

/**
 * Playhead bucket while playing: a new cutout is requested at most
 * once per bucket. The worker's adaptive pacing
 * ([MattePreviewPacer.paceDelayMs]) is the real rate limiter on slow
 * phones; this bucket just stops request churn on fast ones.
 */
private const val PLAYING_REQUEST_BUCKET_MS = 100L

/** Bounded wait for the worker to finish before closing the segmenter. */
private const val SHUTDOWN_JOIN_TIMEOUT_MS = 5_000L

/** One conflated unit of matte work: always the LATEST playhead state. */
private data class MattePreviewRequest(
    val key: String,
    val clipId: String,
    val clipUri: String,
    val sourceTimeMs: Long,
    val isPlaying: Boolean,
    val featherPx: Float,
    val spillSuppression: Float,
    val bodySettings: BodyEffectSettings
)

/**
 * Single-flight matte worker for one overlay instance.
 *
 * THE BUG THIS FIXES (Prince, 11 Dec 2026): background removal
 * showed the checkerboard cutout, but during playback the picture
 * froze while audio kept playing. The old implementation launched a
 * new `produceState` producer every 120 ms bucket and "cancelled"
 * the previous one — but cancellation cannot stop the blocking
 * MediaMetadataRetriever decode underneath (OPTION_CLOSEST decodes
 * from the previous keyframe; far slower than 120 ms on a mid-range
 * phone), and `runCatching` swallowed the CancellationException, so
 * cancelled grabs kept running as zombies. Many retrievers decoded
 * at once, starving the preview player of CPU and hardware codec
 * instances: cutout updates stalled (frozen picture) while the
 * cheap audio track played on. Zombie producers also raced on the
 * shared temporal state and recycled each other's published bitmaps.
 *
 * This worker guarantees instead:
 * - at most ONE grab/segment cycle runs at a time;
 * - requests are conflated — a newer playhead position REPLACES the
 *   pending request, nothing ever queues;
 * - while playing, the frame is captured from the player's own
 *   TextureView ([MattePreviewFrameSource]) — no second decoder —
 *   with a paced retriever grab only as fallback (capture missing
 *   or black) and for exact paused/seek frames;
 * - cycles are adaptively paced ([MattePreviewPacer]) so the worker
 *   leaves the player clear air on slow phones;
 * - the segmenter is created off the main thread, temporal state is
 *   only ever touched by this one worker, and a published bitmap is
 *   recycled only after its successor has replaced it on screen.
 */
private class MattePreviewWorker(
    private val appContext: Context,
    private val frameSource: MattePreviewFrameSource?
) {
    val cutoutState = mutableStateOf<Bitmap?>(null)

    private val latestRequest = AtomicReference<MattePreviewRequest?>(null)
    private val signal = Channel<Unit>(Channel.CONFLATED)
    private val onErrorRef = AtomicReference<(String) -> Unit>({})

    @Volatile private var job: Job? = null

    // Everything below is only touched by the worker coroutine,
    // except cleanup which runs after the worker has been joined.
    private var provider: MatteProvider? = null
    private var providerFailedForClipId: String? = null
    private var temporalClipId: String? = null
    private var smoothedMask: FloatArray? = null
    private var lastTimestampMs: Long? = null
    private var errorReportedForClipId: String? = null
    private var retiredBitmap: Bitmap? = null

    fun setOnError(onError: (String) -> Unit) {
        onErrorRef.set(onError)
    }

    /** Offers the newest playhead state; replaces any pending request. */
    fun request(request: MattePreviewRequest) {
        val previous = latestRequest.get()
        if (previous?.key == request.key) return
        latestRequest.set(request)
        signal.trySend(Unit)
    }

    fun start(scope: CoroutineScope) {
        if (job?.isActive == true) return
        job = scope.launch(Dispatchers.Default) { runLoop() }
    }

    @Volatile private var shutdownStarted = false

    /** Cancels the worker, waits for it, then releases native resources. */
    fun shutdown() {
        if (shutdownStarted) return
        shutdownStarted = true
        val workerJob = job
        job = null
        // Detached scope: the composition scope is already going away,
        // but the segmenter must not be closed under a running
        // inference, so join first, then close. The join is bounded:
        // a worker stuck in a blocking native call must not leak the
        // cleanup forever — after the timeout we close anyway (the
        // provider's own closed flag makes later calls fail safe).
        CoroutineScope(Dispatchers.IO).launch {
            workerJob?.cancel()
            if (workerJob != null) {
                withTimeoutOrNull(SHUTDOWN_JOIN_TIMEOUT_MS) { workerJob.join() }
            }
            provider?.close()
            provider = null
            retiredBitmap?.let { if (!it.isRecycled) it.recycle() }
            retiredBitmap = null
            cutoutState.value?.let { if (!it.isRecycled) it.recycle() }
        }
    }

    private suspend fun runLoop() {
        var lastProcessedKey: String? = null
        while (coroutineContext.isActive) {
            val request = latestRequest.get()
            if (request == null || request.key == lastProcessedKey) {
                signal.receive()
                continue
            }
            val startedAt = SystemClock.uptimeMillis()
            process(request)
            lastProcessedKey = request.key
            val paceMs = MattePreviewPacer.paceDelayMs(
                cycleDurationMs = SystemClock.uptimeMillis() - startedAt,
                isPlaying = request.isPlaying
            )
            if (paceMs > 0L) {
                // Wait out the pace, but wake immediately for a
                // paused/seek request — the user is waiting on that
                // exact frame. Playing requests that arrive during
                // the wait simply replace the pending one (conflated).
                val deadline = SystemClock.uptimeMillis() + paceMs
                while (coroutineContext.isActive) {
                    val remaining = deadline - SystemClock.uptimeMillis()
                    if (remaining <= 0L) break
                    val pending = latestRequest.get()
                    if (pending != null && !pending.isPlaying &&
                        pending.key != lastProcessedKey
                    ) break
                    withTimeoutOrNull(remaining) { signal.receive() } ?: break
                }
            }
        }
    }

    private fun reportErrorOnce(clipId: String) {
        if (errorReportedForClipId != clipId) {
            errorReportedForClipId = clipId
            onErrorRef.get()("Background removal doesn't work on this phone.")
        }
    }

    private fun obtainProvider(clipId: String): MatteProvider? {
        provider?.let { return it }
        if (providerFailedForClipId == clipId) return null
        val created = runCatching { MediaPipeMatteProvider.create(appContext) }.getOrNull()
        if (created == null) {
            providerFailedForClipId = clipId
            reportErrorOnce(clipId)
        } else {
            provider = created
            providerFailedForClipId = null
        }
        return created
    }

    private suspend fun process(request: MattePreviewRequest) {
        val activeProvider = obtainProvider(request.clipId)
        if (activeProvider == null) {
            publish(null)
            return
        }
        try {
            val bitmap = withContext(Dispatchers.IO) {
                buildCutout(activeProvider, request)
            }
            publish(bitmap)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // Fall back to the raw player underneath (publish null)
            // and explain once per clip; the next playhead bucket
            // retries, so a transient failure self-heals.
            reportErrorOnce(request.clipId)
            publish(null)
        }
    }

    /**
     * Blocking grab/capture + segment + composite. Runs on IO, one
     * cycle at a time, and is never "cancelled" into a zombie: the
     * loop above awaits it before starting anything else.
     */
    private suspend fun buildCutout(
        activeProvider: MatteProvider,
        request: MattePreviewRequest
    ): Bitmap {
        var frame: Bitmap? = null
        try {
            var pixels: IntArray? = null
            if (request.isPlaying) {
                // Fast path: the frame the player is already showing.
                // No second decoder competing with playback.
                val captured = frameSource?.capture(
                    MattePreviewPacer.PLAYING_CAPTURE_MAX_SIDE_PX
                )
                if (captured != null) {
                    val capturedPixels = IntArray(captured.width * captured.height)
                    captured.getPixels(
                        capturedPixels, 0, captured.width, 0, 0,
                        captured.width, captured.height
                    )
                    if (MattePreviewPacer.isMostlyBlack(capturedPixels)) {
                        // Empty/black surface capture on this device:
                        // fall through to the retriever for this cycle.
                        captured.recycle()
                    } else {
                        frame = captured
                        pixels = capturedPixels
                    }
                }
            }
            if (frame == null) {
                // Paused/seek exact frame, or playing fallback. Lower
                // resolution while playing: the mask is 256px anyway.
                frame = MatteFrameGrabber.grabFrame(
                    appContext,
                    request.clipUri,
                    request.sourceTimeMs,
                    maxSidePx = if (request.isPlaying) {
                        MattePreviewPacer.PLAYING_FALLBACK_MAX_SIDE_PX
                    } else {
                        MatteFrameGrabber.MAX_FRAME_SIDE_PX
                    }
                )
            }
            val activeFrame = frame
            val matte = activeProvider.segment(activeFrame, request.sourceTimeMs)
                .getOrThrow()
            val reset = temporalClipId != request.clipId ||
                MattePostProcessor.shouldResetTemporal(lastTimestampMs, request.sourceTimeMs)
            val smoothed = MattePostProcessor.smoothTemporal(
                if (reset) null else smoothedMask,
                matte.confidence
            )
            temporalClipId = request.clipId
            smoothedMask = smoothed
            lastTimestampMs = request.sourceTimeMs
            val framePixels = pixels ?: IntArray(activeFrame.width * activeFrame.height).also {
                activeFrame.getPixels(
                    it, 0, activeFrame.width, 0, 0, activeFrame.width, activeFrame.height
                )
            }
            val cutPixels = MattePostProcessor.applyMatteToPixels(
                framePixels, activeFrame.width, activeFrame.height,
                smoothed, matte.maskWidth, matte.maskHeight,
                featherPx = request.featherPx,
                spillSuppression = request.spillSuppression
            )
            // Body effect: composite the finished look here (same
            // compositor as the export bake) instead of showing the
            // raw cutout over the checkerboard.
            val displayPixels = if (request.bodySettings.mode != BodyEffectMode.NONE) {
                BodyEffectCompositor.compose(
                    framePixels, cutPixels,
                    activeFrame.width, activeFrame.height, request.bodySettings
                )
            } else {
                cutPixels
            }
            return Bitmap.createBitmap(
                displayPixels, activeFrame.width, activeFrame.height,
                Bitmap.Config.ARGB_8888
            )
        } finally {
            frame?.let { if (!it.isRecycled) it.recycle() }
        }
    }

    private fun publish(bitmap: Bitmap?) {
        val previous = cutoutState.value
        cutoutState.value = bitmap
        // Recycle the bitmap before the previous one only: the
        // previous frame may still be in a recorded draw list.
        retiredBitmap?.let { if (!it.isRecycled && it !== bitmap) it.recycle() }
        retiredBitmap = previous?.takeIf { it !== bitmap }
    }
}

/**
 * Live preview matte for the per-clip Background Removal toggle.
 *
 * The preview player has no GL matte compositor, so the cutout is a
 * Compose layer over the player: frames are segmented on-device by
 * a [MatteProvider], temporally smoothed by [MattePostProcessor],
 * and drawn over a checkerboard backdrop. The raw player keeps
 * running underneath — it owns audio and the playhead clock, and it
 * is what the user sees again the moment segmentation fails or the
 * toggle goes off.
 *
 * All work runs in [MattePreviewWorker]: single-flight, conflated,
 * adaptively paced, capturing the player's displayed frame while
 * playing (see the worker's doc for the frozen-playback bug this
 * structure fixes). Edge/body settings ride along with each request,
 * so a slider change applies to the next frame — the same floats
 * the export bake uses (MatteClipBaker), so preview and export
 * edges match by construction.
 */
@Composable
fun BackgroundRemovalMatteOverlay(
    clip: MediaClip,
    clips: List<MediaClip>,
    playheadMs: Long,
    isPlaying: Boolean,
    onError: (String) -> Unit,
    modifier: Modifier = Modifier,
    frameSource: MattePreviewFrameSource? = null
) {
    val context = LocalContext.current
    val worker = remember(frameSource) {
        MattePreviewWorker(context.applicationContext, frameSource)
    }
    LaunchedEffect(worker) { worker.start(this) }
    DisposableEffect(worker) {
        onDispose { worker.shutdown() }
    }
    SideEffect { worker.setOnError(onError) }

    val localOutputTime = (playheadMs - SpeedCurveMath.timelineStartMsForClip(clips, clip))
        .coerceAtLeast(0L)
    val sourceTimeMs = clip.trimStartMs +
        ClipTimeMapping.mainSourceOffsetAtOutputMs(clip, localOutputTime)
    val edgeSettings = clip.backgroundRemoval.sanitized()
    val bodySettings = clip.bodyEffect.sanitized()
    val requestKey = listOf(
        clip.id,
        clip.uri,
        if (isPlaying) sourceTimeMs / PLAYING_REQUEST_BUCKET_MS else sourceTimeMs,
        isPlaying,
        edgeSettings.featherPx,
        edgeSettings.spillSuppression,
        // Explicit fields, not BodyEffectSettings.toString(), so the
        // dedupe key can never silently miss a settings change.
        bodySettings.mode,
        bodySettings.intensity,
        bodySettings.colourArgb
    ).joinToString("|")
    SideEffect {
        worker.request(
            MattePreviewRequest(
                key = requestKey,
                clipId = clip.id,
                clipUri = clip.uri,
                sourceTimeMs = sourceTimeMs,
                isPlaying = isPlaying,
                featherPx = edgeSettings.featherPx,
                spillSuppression = edgeSettings.spillSuppression,
                bodySettings = bodySettings
            )
        )
    }

    val cutout by worker.cutoutState
    Box(modifier = modifier.fillMaxSize()) {
        if (cutout != null) {
            // Checkerboard means "transparent here" — only for the
            // plain cutout; body-effect composites are opaque.
            if (bodySettings.mode == BodyEffectMode.NONE) {
                // Checkerboard paths are built once per size in
                // drawWithCache, not re-issued as hundreds of rects
                // on every playhead recomposition.
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .drawWithCache {
                            val cell = 24.dp.toPx()
                            val lightPath = Path()
                            val darkPath = Path()
                            var row = 0
                            var y = 0f
                            while (y < size.height) {
                                var col = 0
                                var x = 0f
                                while (x < size.width) {
                                    val path = if ((row + col) % 2 == 0) {
                                        lightPath
                                    } else {
                                        darkPath
                                    }
                                    path.addRect(
                                        androidx.compose.ui.geometry.Rect(
                                            Offset(x, y),
                                            Size(
                                                minOf(cell, size.width - x),
                                                minOf(cell, size.height - y)
                                            )
                                        )
                                    )
                                    x += cell
                                    col++
                                }
                                y += cell
                                row++
                            }
                            onDrawBehind {
                                drawPath(lightPath, Color(0xFF3A3F4E))
                                drawPath(darkPath, Color(0xFF232733))
                            }
                        }
                )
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
