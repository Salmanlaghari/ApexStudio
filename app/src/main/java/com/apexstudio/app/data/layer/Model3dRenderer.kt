package com.apexstudio.app.data.layer

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import com.apexstudio.app.data.photoedit.PhotoVideoEncoder
import java.io.File
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Original on-device 3D model layer: shaded low-poly model rendered
 * frame by frame (software 3D, painter's algorithm) and encoded to a
 * real MP4 overlay clip — rotating in preview and export alike.
 * Transparent background is approximated with a dark backdrop baked
 * into the clip; blend Screen/Normal in overlay editor as needed.
 */
object Model3dRenderer {
    private const val SIZE = 512
    private const val FPS = 24
    private const val FRAMES = 96 // 4 seconds, full turn

    fun renderFrame(kind: Model3dKind, colorArgb: Int, yawDeg: Float): Bitmap {
        val bmp = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(0xFF101018.toInt())
        val rotated = Model3dMath.vertices(kind).map { Model3dMath.rotate(it, yawDeg, 18f) }
        val faces = Model3dMath.faces(kind)
            .sortedByDescending { Model3dMath.faceDepth(it, rotated) }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeWidth = 3f; color = 0xCCFFFFFF.toInt()
        }
        for (face in faces) {
            val path = Path()
            face.indices.forEachIndexed { i, idx ->
                val (x, y) = Model3dMath.project(rotated[idx], SIZE / 2f, SIZE / 2f, SIZE * 0.34f)
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            path.close()
            paint.color = shade(colorArgb, face.shade)
            canvas.drawPath(path, paint)
            canvas.drawPath(path, edge)
        }
        return bmp
    }

    private fun shade(colorArgb: Int, shade: Float): Int {
        val s = shade.coerceIn(0.2f, 1f)
        return Color.rgb(
            (Color.red(colorArgb) * s).toInt().coerceIn(0, 255),
            (Color.green(colorArgb) * s).toInt().coerceIn(0, 255),
            (Color.blue(colorArgb) * s).toInt().coerceIn(0, 255)
        )
    }

    suspend fun renderRotatingClip(
        context: Context, kind: Model3dKind, colorArgb: Int,
        onProgress: (Float) -> Unit = {}
    ): File = withContext(Dispatchers.Default) {
        val dir = File(context.filesDir, "nova_layers").apply { mkdirs() }
        val out = File(dir, "model3d-${kind.name.lowercase()}-${UUID.randomUUID()}.mp4")
        val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, SIZE, SIZE).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420SemiPlanar)
            setInteger(MediaFormat.KEY_BIT_RATE, 4_000_000)
            setInteger(MediaFormat.KEY_FRAME_RATE, FPS)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        }
        val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        val muxer = MediaMuxer(out.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var track = -1
        var started = false
        try {
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            codec.start()
            val info = MediaCodec.BufferInfo()
            fun drain(end: Boolean) {
                while (true) {
                    val ix = codec.dequeueOutputBuffer(info, if (end) 10_000 else 0)
                    if (ix == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        track = muxer.addTrack(codec.outputFormat); muxer.start(); started = true
                    } else if (ix >= 0) {
                        val buf = codec.getOutputBuffer(ix)
                        if (buf != null && info.size > 0 && started &&
                            info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0) {
                            buf.position(info.offset); buf.limit(info.offset + info.size)
                            muxer.writeSampleData(track, buf, info)
                        }
                        val eos = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                        codec.releaseOutputBuffer(ix, false)
                        if (eos) return
                    } else return
                }
            }
            for (f in 0 until FRAMES) {
                val bmp = renderFrame(kind, colorArgb, f * 360f / FRAMES)
                val nv12 = PhotoVideoEncoder.argbToNv12(bmp, SIZE, SIZE)
                bmp.recycle()
                var inputIx = codec.dequeueInputBuffer(10_000)
                while (inputIx < 0) { drain(false); inputIx = codec.dequeueInputBuffer(10_000) }
                val input = codec.getInputBuffer(inputIx)!!
                input.clear(); input.put(nv12)
                codec.queueInputBuffer(inputIx, 0, nv12.size, f * 1_000_000L / FPS, 0)
                drain(false)
                onProgress((f + 1).toFloat() / FRAMES)
            }
            var inputIx = codec.dequeueInputBuffer(10_000)
            while (inputIx < 0) { drain(false); inputIx = codec.dequeueInputBuffer(10_000) }
            codec.queueInputBuffer(inputIx, 0, 0, FRAMES * 1_000_000L / FPS,
                MediaCodec.BUFFER_FLAG_END_OF_STREAM)
            drain(true)
        } finally {
            runCatching { codec.stop() }; codec.release()
            if (started) runCatching { muxer.stop() }
            muxer.release()
        }
        out
    }
}
