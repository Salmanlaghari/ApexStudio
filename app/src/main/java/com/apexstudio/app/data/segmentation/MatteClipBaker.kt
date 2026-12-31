package com.apexstudio.app.data.segmentation

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ImageFormat
import android.graphics.Matrix
import android.media.Image
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.util.Log
import com.apexstudio.app.data.background.publishBackgroundOutput
import com.apexstudio.app.data.photoedit.PhotoVideoEncoder
import com.apexstudio.app.domain.model.BackgroundRemovalSettings
import com.apexstudio.app.domain.model.BodyEffectMode
import com.apexstudio.app.domain.model.BodyEffectSettings
import com.apexstudio.app.domain.model.sanitized
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import java.util.concurrent.Executors
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.coroutineContext

/**
 * Matte export bake (PR-B): renders one background-removal clip to a
 * new MP4 whose pixels already have the cutout applied, so the
 * existing Media3 Transformer export can treat it as an ordinary
 * source — the same bake-then-export pattern the photo export and
 * the background-replace feature already use.
 *
 * Flow per frame: MediaCodec decode (YUV → Bitmap, rotation
 * normalised) → [MatteProvider.segment] (the SAME seam the preview
 * uses — no second segmentation implementation) →
 * [MatteTemporalSequencer] EMA → [MattePostProcessor.applyMatteToPixels]
 * → [MatteCompositor] flatten over the default solid backdrop →
 * H.264 encode. Audio is copied through packet-wise, untouched.
 *
 * The whole SOURCE is baked (not just the trim): trims, speed,
 * keyframes, transitions and GL effects stay the export pipeline's
 * job and apply to the baked file exactly as they applied to the
 * original, because the baked file has identical duration and
 * timestamps. Only the pixels change.
 *
 * The codec plumbing follows BackgroundReplaceEngine's proven
 * pattern (kept separate so the shipped replace feature is not
 * destabilised; its private segmenter is NOT used). The provider is
 * created and owned by the caller and is never closed here.
 *
 * Failures: decode/encode/mux errors throw with a user-readable
 * message and the partial temp file is deleted — the export fails
 * closed. Per-frame segmentation failures follow
 * [MatteBakeFailurePolicy]: isolated failures encode the raw frame,
 * sustained failure aborts the bake.
 */
object MatteClipBaker {

    /** Maps MediaExtractor sample flags to MediaCodec.BufferInfo flags explicitly. */
    private fun extractorFlagsToCodecFlags(sampleFlags: Int): Int {
        var flags = 0
        if (sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0) {
            flags = flags or MediaCodec.BUFFER_FLAG_KEY_FRAME
        }
        if (sampleFlags and MediaExtractor.SAMPLE_FLAG_PARTIAL_FRAME != 0) {
            flags = flags or MediaCodec.BUFFER_FLAG_PARTIAL_FRAME
        }
        return flags
    }

    private const val TAG = "MatteClipBaker"

    private const val VIDEO_MIME_AVC = MediaFormat.MIMETYPE_VIDEO_AVC
    private const val I_FRAME_INTERVAL_S = 1
    private const val MAX_BITRATE = 40_000_000
    private const val MIN_BITRATE = 2_000_000
    private const val IMAGE_READER_MAX_IMAGES = 4
    private const val DECODER_TIMEOUT_US = 10_000L
    private const val IMAGE_WAIT_TIMEOUT_MS = 200L
    private const val IMAGE_WAIT_DEADLINE_MS = 30_000L
    private const val PROGRESS_EMIT_INTERVAL_MS = 250L

    /**
     * Dedicated single thread for bake runs: a run can take minutes,
     * so it must not starve Dispatchers.Default's shared pool (the
     * provider's inference runs there). App-lifetime; never closed.
     */
    private val bakeDispatcher = Executors.newSingleThreadExecutor { r ->
        Thread(r, "MatteBake").apply { isDaemon = true }
    }.asCoroutineDispatcher()

    /** What a completed bake produced; the file itself is the [outputFile] passed in. */
    data class BakedMatteClip(
        val width: Int,
        val height: Int,
        val durationMs: Long
    )

    /**
     * Bakes [sourceUri] into [outputFile] with the matte applied.
     * Writes to a unique temporary sibling and publishes on success,
     * so a cancelled/failed run never leaves a half-written file at
     * the output path.
     *
     * @param provider caller-owned; used but never closed.
     * @param onProgress 0..1, throttled to ~4 emissions/second.
     * @param settings PR-C edge controls; only featherPx /
     *   spillSuppression are read here (whether the clip is enabled
     *   is the coordinator's concern). Sanitized on entry so a
     *   hand-edited project file cannot reach the matte math
     *   out-of-range. The default reproduces the PR-B bake exactly.
     * @throws Exception with a user-readable message on failure.
     */
    suspend fun bake(
        context: Context,
        sourceUri: String,
        provider: MatteProvider,
        outputFile: File,
        onProgress: (Float) -> Unit = {},
        settings: BackgroundRemovalSettings = BackgroundRemovalSettings(),
        bodyEffect: BodyEffectSettings = BodyEffectSettings()
    ): BakedMatteClip = withContext(bakeDispatcher) {
        val edgeSettings = settings.sanitized()
        val bodySettings = bodyEffect.sanitized()
        val appContext = context.applicationContext
        val outputDirectory = outputFile.parentFile
            ?: throw IllegalArgumentException("Output file needs a parent directory.")
        if (!outputDirectory.exists() && !outputDirectory.mkdirs()) {
            throw IllegalStateException("Could not create the matte export directory.")
        }
        val tmp = File.createTempFile("matte-bake-", ".tmp", outputDirectory)

        var extractor: MediaExtractor? = null
        var audioExtractor: MediaExtractor? = null
        var decoder: MediaCodec? = null
        var encoder: MediaCodec? = null
        var muxer: MediaMuxer? = null
        var reader: android.media.ImageReader? = null
        var frameThread: HandlerThread? = null
        var rendered: Bitmap? = null
        try {
            // --- Probe: rotation (baked in; output carries none). ---
            val rotation = readRotation(appContext, sourceUri)

            // --- Video extractor. ---
            val ext = MediaExtractor()
            ext.setDataSource(appContext, Uri.parse(sourceUri), null)
            extractor = ext
            var videoTrack = -1
            var videoFormat: MediaFormat? = null
            for (i in 0 until ext.trackCount) {
                val f = ext.getTrackFormat(i)
                if ((f.getString(MediaFormat.KEY_MIME) ?: "").startsWith("video/")) {
                    videoTrack = i
                    videoFormat = f
                    break
                }
            }
            if (videoTrack == -1 || videoFormat == null) {
                throw IllegalArgumentException("No video track in this clip.")
            }
            val format = videoFormat
            ext.selectTrack(videoTrack)
            val srcW = if (format.containsKey(MediaFormat.KEY_WIDTH)) format.getInteger(MediaFormat.KEY_WIDTH) else 0
            val srcH = if (format.containsKey(MediaFormat.KEY_HEIGHT)) format.getInteger(MediaFormat.KEY_HEIGHT) else 0
            val durationUs = if (format.containsKey(MediaFormat.KEY_DURATION)) {
                format.getLong(MediaFormat.KEY_DURATION)
            } else {
                readDurationUs(appContext, sourceUri)
            }
            if (durationUs <= 0L) throw IllegalStateException("Could not read this video's duration.")
            val fps = if (format.containsKey(MediaFormat.KEY_FRAME_RATE)) format.getInteger(MediaFormat.KEY_FRAME_RATE).coerceIn(1, 120) else 30
            val mime = format.getString(MediaFormat.KEY_MIME)!!

            // YUV→RGB must match the source's colour standard + range;
            // assuming BT.601 limited for everything shifts colours
            // on BT.709 / full-range sources.
            val yuvParams = yuvParamsFor(format)

            val swapped = rotation == 90 || rotation == 270
            val outW = ((if (swapped) srcH else srcW) / 2) * 2
            val outH = ((if (swapped) srcW else srcH) / 2) * 2
            if (outW < 2 || outH < 2) throw IllegalStateException("Video frame too small.")

            // --- Audio extractor (passthrough, never re-encoded). ---
            val aExt = MediaExtractor()
            audioExtractor = aExt
            val audioFormat: MediaFormat? = try {
                aExt.setDataSource(appContext, Uri.parse(sourceUri), null)
                var found: MediaFormat? = null
                for (i in 0 until aExt.trackCount) {
                    val f = aExt.getTrackFormat(i)
                    if ((f.getString(MediaFormat.KEY_MIME) ?: "").startsWith("audio/")) {
                        aExt.selectTrack(i)
                        found = f
                        break
                    }
                }
                found
            } catch (e: Exception) {
                Log.w(TAG, "No audio track (video-only output)", e)
                null
            }

            // --- Decoder → ImageReader (CPU YUV frames). ---
            val imageQueue = LinkedBlockingQueue<Image>()
            val imgReader = android.media.ImageReader.newInstance(
                srcW, srcH, ImageFormat.YUV_420_888, IMAGE_READER_MAX_IMAGES
            )
            reader = imgReader
            val frames = HandlerThread("MatteBakeFrames").apply { start() }
            frameThread = frames
            imgReader.setOnImageAvailableListener(
                { r ->
                    try {
                        r.acquireNextImage()?.let { imageQueue.offer(it) }
                    } catch (e: Exception) {
                        android.util.Log.w(TAG, "Matte decoder image acquisition failed", e)
                    }
                },
                Handler(frames.looper)
            )
            val dec = MediaCodec.createDecoderByType(mime)
            decoder = dec
            dec.configure(format, imgReader.surface, null, 0)
            dec.start()

            // --- Encoder + muxer (~0.15 bpp, clamped — same rule as bg-replace). ---
            val bitrate = (outW.toLong() * outH * fps * 15L / 100L).toInt()
                .coerceIn(MIN_BITRATE, MAX_BITRATE)
            val encFormat = MediaFormat.createVideoFormat(VIDEO_MIME_AVC, outW, outH).apply {
                setInteger(
                    MediaFormat.KEY_COLOR_FORMAT,
                    MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420SemiPlanar
                )
                setInteger(MediaFormat.KEY_BIT_RATE, bitrate)
                setInteger(MediaFormat.KEY_FRAME_RATE, fps)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, I_FRAME_INTERVAL_S)
            }
            val enc = MediaCodec.createEncoderByType(VIDEO_MIME_AVC)
            encoder = enc
            enc.configure(encFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            enc.start()
            val mx = MediaMuxer(tmp.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            muxer = mx

            var videoTrackIndex = -1
            var audioTrackIndex = -1
            var muxerStarted = false
            val audioBuffer = ByteBuffer.allocate(256 * 1024)
            val audioInfo = MediaCodec.BufferInfo()
            var audioEos = false
            var lastProgressEmitMs = 0L

            fun writeAudioUpTo(limitUs: Long) {
                if (audioFormat == null || audioEos || !muxerStarted) return
                val ax = audioExtractor ?: return
                while (true) {
                    val pts = try { ax.sampleTime } catch (_: Exception) { -1L }
                    if (pts < 0L || pts > limitUs) return
                    audioBuffer.clear()
                    val n = try { ax.readSampleData(audioBuffer, 0) } catch (_: Exception) { -1 }
                    if (n < 0) {
                        audioEos = true
                        return
                    }
                    audioInfo.set(0, n, pts, extractorFlagsToCodecFlags(ax.sampleFlags))
                    mx.writeSampleData(audioTrackIndex, audioBuffer, audioInfo)
                    ax.advance()
                }
            }

            /** Drain encoder output into the muxer. Returns true on EOS. */
            fun drainEncoder(endOfStream: Boolean): Boolean {
                var eosWaits = 0
                while (true) {
                    val info = MediaCodec.BufferInfo()
                    val outIndex = enc.dequeueOutputBuffer(
                        info, if (endOfStream) DECODER_TIMEOUT_US else 0L
                    )
                    when {
                        outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            videoTrackIndex = mx.addTrack(enc.outputFormat)
                            if (audioFormat != null) {
                                audioTrackIndex = mx.addTrack(audioFormat)
                            }
                            mx.start()
                            muxerStarted = true
                        }
                        outIndex >= 0 -> {
                            val encoded = enc.getOutputBuffer(outIndex)
                            if (encoded != null) {
                                if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) {
                                    info.size = 0
                                }
                                if (info.size > 0 && muxerStarted) {
                                    writeAudioUpTo(info.presentationTimeUs)
                                    encoded.position(info.offset)
                                    encoded.limit(info.offset + info.size)
                                    mx.writeSampleData(videoTrackIndex, encoded, info)
                                }
                            }
                            enc.releaseOutputBuffer(outIndex, false)
                            if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                                return true
                            }
                        }
                        else -> {
                            if (!endOfStream || ++eosWaits > 10) return false
                        }
                    }
                }
            }

            fun feedEncoder(yuv: ByteArray, ptsUs: Long) {
                var attempts = 0
                while (true) {
                    coroutineContext.ensureActive()
                    val inIndex = enc.dequeueInputBuffer(DECODER_TIMEOUT_US)
                    if (inIndex >= 0) {
                        val input = enc.getInputBuffer(inIndex)
                            ?: throw IllegalStateException("Video encoder input buffer is null.")
                        if (input.capacity() < yuv.size) {
                            throw IllegalStateException("Video encoder input buffer too small.")
                        }
                        input.clear()
                        input.put(yuv)
                        enc.queueInputBuffer(inIndex, 0, yuv.size, ptsUs, 0)
                        return
                    }
                    if (++attempts > 100) {
                        throw IllegalStateException("Video encoder is not accepting input.")
                    }
                }
            }

            // --- Main loop: decode → segment → composite → encode. ---
            val sequencer = MatteTemporalSequencer()
            val failurePolicy = MatteBakeFailurePolicy()
            val outBitmap = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
            rendered = outBitmap
            val outCanvas = Canvas(outBitmap)
            val sourcePixels = IntArray(outW * outH)
            var inputEos = false
            var decoderEos = false
            val decInfo = MediaCodec.BufferInfo()
            while (!decoderEos) {
                coroutineContext.ensureActive()
                if (!inputEos) {
                    val inIndex = dec.dequeueInputBuffer(DECODER_TIMEOUT_US)
                    if (inIndex >= 0) {
                        val input = dec.getInputBuffer(inIndex)
                        if (input != null) {
                            val n = ext.readSampleData(input, 0)
                            if (n < 0) {
                                dec.queueInputBuffer(
                                    inIndex, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM
                                )
                                inputEos = true
                            } else {
                                dec.queueInputBuffer(inIndex, 0, n, ext.sampleTime, 0)
                                ext.advance()
                            }
                        }
                    }
                }
                val outIndex = dec.dequeueOutputBuffer(decInfo, DECODER_TIMEOUT_US)
                when {
                    outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> Unit
                    outIndex >= 0 -> {
                        val isEos = decInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                        if (isEos) {
                            dec.releaseOutputBuffer(outIndex, false)
                            decoderEos = true
                        } else {
                            dec.releaseOutputBuffer(outIndex, true)
                            val image = waitForImage(imageQueue, coroutineContext)
                                ?: throw IllegalStateException("Decoder produced no frame.")
                            try {
                                val frame = yuv420ToBitmap(image, yuvParams)
                                try {
                                    val oriented = rotateBitmapIfNeeded(frame, rotation, outW, outH)
                                    // Odd-dimension sources: outW/outH are
                                    // rounded down to even (H.264/NV12 need
                                    // even dims), so crop the working frame
                                    // to match — segmentation and pixel reads
                                    // must see the same cropped frame, not the
                                    // full odd frame vs a top-left pixel crop.
                                    val working = if (oriented.width != outW || oriented.height != outH) {
                                        Bitmap.createBitmap(oriented, 0, 0, outW, outH)
                                    } else {
                                        oriented
                                    }
                                    try {
                                        val sourceTimestampMs = decInfo.presentationTimeUs / 1000L
                                        val matte = provider.segment(working, sourceTimestampMs)
                                        matte.fold(
                                            onSuccess = { result ->
                                                failurePolicy.onSegmentSuccess()
                                                val smoothed = sequencer.accept(
                                                    result.confidence, result.sourceTimestampMs
                                                )
                                                working.getPixels(sourcePixels, 0, outW, 0, 0, outW, outH)
                                                val cutout = MattePostProcessor.applyMatteToPixels(
                                                    sourcePixels, outW, outH,
                                                    smoothed, result.maskWidth, result.maskHeight,
                                                    featherPx = edgeSettings.featherPx,
                                                    spillSuppression = edgeSettings.spillSuppression
                                                )
                                                // Body effect wins over the plain
                                                // cutout backdrop when set; the
                                                // compositor is the same one the
                                                // preview overlay calls.
                                                val flat = if (bodySettings.mode != BodyEffectMode.NONE) {
                                                    BodyEffectCompositor.compose(
                                                        sourcePixels, cutout, outW, outH, bodySettings
                                                    )
                                                } else {
                                                    MatteCompositor.compositeOverSolid(
                                                        cutout, MatteCompositor.DEFAULT_BACKDROP_ARGB
                                                    )
                                                }
                                                outBitmap.setPixels(flat, 0, outW, 0, 0, outW, outH)
                                            },
                                            onFailure = {
                                                when (failurePolicy.onSegmentFailure()) {
                                                    MatteFrameFailureAction.ABORT_BAKE ->
                                                        throw IllegalStateException(
                                                            "Background removal failed repeatedly while " +
                                                                "preparing the export. Nothing was exported."
                                                        )
                                                    MatteFrameFailureAction.FALLBACK_TO_RAW_FRAME ->
                                                        outCanvas.drawBitmap(working, 0f, 0f, null)
                                                }
                                            }
                                        )
                                    } finally {
                                        if (working !== oriented) {
                                            try { working.recycle() } catch (_: Exception) {}
                                        }
                                        if (oriented !== frame) {
                                            try { oriented.recycle() } catch (_: Exception) {}
                                        }
                                    }
                                } finally {
                                    try { frame.recycle() } catch (_: Exception) {}
                                }
                                val yuv = PhotoVideoEncoder.argbToNv12(outBitmap, outW, outH)
                                feedEncoder(yuv, decInfo.presentationTimeUs)
                                drainEncoder(endOfStream = false)
                                val now = SystemClock.elapsedRealtime()
                                if (now - lastProgressEmitMs >= PROGRESS_EMIT_INTERVAL_MS) {
                                    lastProgressEmitMs = now
                                    onProgress(
                                        (decInfo.presentationTimeUs.toFloat() / durationUs)
                                            .coerceIn(0f, 1f)
                                    )
                                }
                            } finally {
                                image.close()
                            }
                        }
                    }
                    else -> Unit // TRY_AGAIN_LATER: keep looping
                }
            }

            // --- Flush encoder + remaining audio. ---
            val eosIndex = enc.dequeueInputBuffer(DECODER_TIMEOUT_US)
            if (eosIndex >= 0) {
                enc.queueInputBuffer(
                    eosIndex, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM
                )
            }
            drainEncoder(endOfStream = true)
            if (!muxerStarted) throw IllegalStateException("No video frames were encoded.")
            writeAudioUpTo(Long.MAX_VALUE)
            onProgress(1f)

            // --- Finish: stop muxer, publish temp → output. ---
            try { mx.stop() } catch (e: Exception) { Log.w(TAG, "Muxer stop failed", e) }
            if (!tmp.exists() || tmp.length() == 0L) {
                throw IllegalStateException("Encoding produced an empty file.")
            }
            coroutineContext.ensureActive()
            publishBackgroundOutput(tmp, outputFile)
            BakedMatteClip(outW, outH, durationUs / 1000L)
        } catch (e: Exception) {
            // Never leave a half-written temp file behind.
            try { tmp.delete() } catch (_: Exception) {}
            throw e
        } finally {
            try { rendered?.recycle() } catch (_: Exception) {}
            try { decoder?.stop() } catch (_: Exception) {}
            try { decoder?.release() } catch (_: Exception) {}
            try { encoder?.stop() } catch (_: Exception) {}
            try { encoder?.release() } catch (_: Exception) {}
            try { muxer?.release() } catch (_: Exception) {}
            try { reader?.close() } catch (_: Exception) {}
            try { frameThread?.quitSafely() } catch (_: Exception) {}
            try { extractor?.release() } catch (_: Exception) {}
            try { audioExtractor?.release() } catch (_: Exception) {}
        }
    }

    /**
     * Wait for the next decoded [Image] from the reader queue.
     * Returns null after a generous deadline (decoder stall).
     */
    private fun waitForImage(queue: LinkedBlockingQueue<Image>, context: CoroutineContext): Image? {
        val deadline = SystemClock.elapsedRealtime() + IMAGE_WAIT_DEADLINE_MS
        while (SystemClock.elapsedRealtime() < deadline) {
            context.ensureActive()
            val img = queue.poll(IMAGE_WAIT_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            if (img != null) return img
        }
        return null
    }

    /**
     * Integer YUV→RGB coefficients (×256, from the BT.601 / BT.709 /
     * BT.2020 matrices). Chosen per source in [yuvParamsFor]: assuming
     * BT.601 limited-range for every clip shifts colours on BT.709 or
     * full-range sources. Unknown metadata falls back to BT.601
     * limited — the historical default for phone clips. (Same table
     * as BackgroundReplaceEngine's; kept local so that engine stays
     * untouched.)
     */
    internal data class YuvParams(
        val yOffset: Int,
        val yScale: Int,
        val rV: Int,
        val gU: Int,
        val gV: Int,
        val bU: Int
    ) {
        companion object {
            val BT601_LIMITED = YuvParams(16, 298, 409, -100, -208, 516)
            val BT601_FULL = YuvParams(0, 256, 359, -88, -183, 454)
            val BT709_LIMITED = YuvParams(16, 298, 459, -55, -136, 541)
            val BT709_FULL = YuvParams(0, 256, 403, -48, -120, 475)
            val BT2020_LIMITED = YuvParams(16, 298, 430, -48, -166, 548)
            val BT2020_FULL = YuvParams(0, 256, 377, -42, -146, 482)
        }
    }

    internal fun yuvParamsFor(format: MediaFormat): YuvParams {
        val standard = if (format.containsKey(MediaFormat.KEY_COLOR_STANDARD)) format.getInteger(MediaFormat.KEY_COLOR_STANDARD) else 0
        val fullRange = if (format.containsKey(MediaFormat.KEY_COLOR_RANGE)) format.getInteger(MediaFormat.KEY_COLOR_RANGE) == MediaFormat.COLOR_RANGE_FULL else false
        return when (standard) {
            MediaFormat.COLOR_STANDARD_BT709 ->
                if (fullRange) YuvParams.BT709_FULL else YuvParams.BT709_LIMITED
            MediaFormat.COLOR_STANDARD_BT2020 ->
                if (fullRange) YuvParams.BT2020_FULL else YuvParams.BT2020_LIMITED
            else -> if (fullRange) YuvParams.BT601_FULL else YuvParams.BT601_LIMITED
        }
    }

    /** YUV_420_888 [Image] → ARGB bitmap (integer math; coefficients from [params]). */
    private fun yuv420ToBitmap(image: Image, params: YuvParams): Bitmap {
        val w = image.width
        val h = image.height
        val planes = image.planes
        val yPlane = planes[0]
        val uPlane = planes[1]
        val vPlane = planes[2]
        val yBuf = yPlane.buffer
        val uBuf = uPlane.buffer
        val vBuf = vPlane.buffer
        val yRowStride = yPlane.rowStride
        val uRowStride = uPlane.rowStride
        val vRowStride = vPlane.rowStride
        val uPixelStride = uPlane.pixelStride
        val vPixelStride = vPlane.pixelStride
        val argb = IntArray(w * h)
        for (y in 0 until h) {
            val yRow = yRowStride * y
            val uvRow = y / 2
            val uRow = uRowStride * uvRow
            val vRow = vRowStride * uvRow
            for (x in 0 until w) {
                val yy = yBuf.get(yRow + x).toInt() and 0xff
                val u = (uBuf.get(uRow + (x / 2) * uPixelStride).toInt() and 0xff) - 128
                val v = (vBuf.get(vRow + (x / 2) * vPixelStride).toInt() and 0xff) - 128
                val c = yy - params.yOffset
                var r = (params.yScale * c + params.rV * v + 128) shr 8
                var g = (params.yScale * c + params.gU * u + params.gV * v + 128) shr 8
                var b = (params.yScale * c + params.bU * u + 128) shr 8
                r = r.coerceIn(0, 255)
                g = g.coerceIn(0, 255)
                b = b.coerceIn(0, 255)
                argb[y * w + x] = (0xff shl 24) or (r shl 16) or (g shl 8) or b
            }
        }
        return Bitmap.createBitmap(argb, w, h, Bitmap.Config.ARGB_8888)
    }

    /**
     * Rotate [frame] by [rotation] degrees into the output
     * orientation. Returns [frame] itself when no rotation is
     * needed; otherwise a new bitmap (caller recycles it, not the
     * input).
     */
    private fun rotateBitmapIfNeeded(
        frame: Bitmap,
        rotation: Int,
        outW: Int,
        outH: Int
    ): Bitmap {
        if (rotation == 0) return frame
        val matrix = Matrix().apply { postRotate(rotation.toFloat()) }
        return Bitmap.createBitmap(frame, 0, 0, frame.width, frame.height, matrix, true)
            .also {
                check(it.width == outW && it.height == outH) {
                    "Rotated frame ${it.width}×${it.height} != expected ${outW}×${outH}"
                }
            }
    }

    internal fun parseRotationMetadata(value: String?): Int {
        if (value == null) return 0
        val rotation = value.toIntOrNull()
            ?: throw IllegalArgumentException("Video rotation metadata is not an integer.")
        require(rotation == 0 || rotation == 90 || rotation == 180 || rotation == 270) {
            "Unsupported video rotation metadata: $rotation degrees."
        }
        return rotation
    }

    private fun readRotation(context: Context, uri: String): Int {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, Uri.parse(uri))
            val value = retriever.extractMetadata(
                MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION
            )
            return parseRotationMetadata(value)
        } catch (e: Exception) {
            throw IllegalStateException("Could not verify this video's rotation metadata.", e)
        } finally {
            try { retriever.release() } catch (_: Exception) {}
        }
    }

    private fun readDurationUs(context: Context, uri: String): Long {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, Uri.parse(uri))
            val ms = retriever.extractMetadata(
                MediaMetadataRetriever.METADATA_KEY_DURATION
            )?.toLongOrNull() ?: return -1L
            return ms * 1000L
        } catch (_: Exception) {
            return -1L
        } finally {
            try { retriever.release() } catch (_: Exception) {}
        }
    }
}
