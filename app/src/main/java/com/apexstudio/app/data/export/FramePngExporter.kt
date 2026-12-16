package com.apexstudio.app.data.export

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.apexstudio.app.data.engine.VideoFrameRenderer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.time.Instant
import java.util.zip.CRC32
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Real "Save frame as PNG" export (Studio export page).
 *
 * Honest scope: this saves the clean source frame at the requested clip
 * time. Colour looks/effects are baked by the video export route; the PNG
 * is the ungraded frame, and the UI says so next to the button.
 *
 * Scale is a real bitmap resize (50/100/200%), capped so the longest side
 * never exceeds 3840 px (4K) to stay memory-safe. "Include background"
 * letterboxes the frame onto a 16:9 black canvas; off saves the frame
 * exactly as-is. Metadata writes real PNG tEXt chunks (Title, Software,
 * Creation Time) with correct CRCs.
 */
object FramePngExporter {

    private const val MAX_LONGEST_SIDE = 3840

    suspend fun saveFramePng(
        context: Context,
        videoUri: Uri,
        timeMs: Long,
        scalePercent: Int,
        includeBackground: Boolean,
        writeMetadata: Boolean,
        title: String
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val frame = VideoFrameRenderer.extractFrame(context, videoUri, timeMs.coerceAtLeast(0L))
                ?: error("Is clip se frame nahi mila. Doosri clip try karo.")
            var capped = false
            var bitmap = frame
            val scale = scalePercent.coerceIn(10, 400) / 100f
            if (scale != 1f) {
                var targetW = (frame.width * scale).roundToInt().coerceAtLeast(1)
                var targetH = (frame.height * scale).roundToInt().coerceAtLeast(1)
                val longest = max(targetW, targetH)
                if (longest > MAX_LONGEST_SIDE) {
                    val capScale = MAX_LONGEST_SIDE.toFloat() / longest
                    targetW = (targetW * capScale).roundToInt().coerceAtLeast(1)
                    targetH = (targetH * capScale).roundToInt().coerceAtLeast(1)
                    capped = true
                }
                bitmap = Bitmap.createScaledBitmap(frame, targetW, targetH, true)
            }
            if (includeBackground) {
                bitmap = letterbox16x9(bitmap)
            }
            val pngBytes = ByteArrayOutputStream().use { out ->
                check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) {
                    "PNG encode nahi ho saka."
                }
                out.toByteArray()
            }
            val finalBytes = if (writeMetadata) {
                insertTextChunks(
                    pngBytes,
                    listOf(
                        "Title" to title,
                        "Software" to "ApexStudio",
                        "Creation Time" to Instant.now().toString()
                    )
                )
            } else {
                pngBytes
            }
            val displayName = "ApexStudio-frame-${System.currentTimeMillis()}.png"
            // Size recycle se PEHLE note karo (Kilo CRITICAL, 16 Dec 2026).
            val sizeNote = "${bitmap.width}×${bitmap.height}"
            try {
                saveToGallery(context, displayName, finalBytes)
            } finally {
                if (bitmap !== frame) bitmap.recycle()
                frame.recycle()
            }
            if (capped) {
                "$displayName save ho gaya ($sizeNote, 4K cap lagi)"
            } else {
                "$displayName save ho gaya ($sizeNote)"
            }
        }
    }

    private fun letterbox16x9(source: Bitmap): Bitmap {
        val targetW = source.width
        val targetH = (source.width * 9f / 16f).roundToInt().coerceAtLeast(1)
        if (targetH == source.height) return source
        val canvasBitmap = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(canvasBitmap)
        canvas.drawColor(Color.BLACK)
        val scaledH = minOf(source.height, targetH)
        val scaledW = (source.width * scaledH.toFloat() / source.height).roundToInt()
            .coerceIn(1, targetW)
        val scaled = if (scaledW == source.width && scaledH == source.height) {
            source
        } else {
            Bitmap.createScaledBitmap(source, scaledW, scaledH, true)
        }
        canvas.drawBitmap(
            scaled,
            ((targetW - scaledW) / 2f),
            ((targetH - scaledH) / 2f),
            null
        )
        return canvasBitmap
    }

    /** Insert tEXt chunks right after IHDR (first chunk), with valid CRC32. */
    internal fun insertTextChunks(png: ByteArray, entries: List<Pair<String, String>>): ByteArray {
        require(png.size > 8 + 25) { "PNG data incomplete hai." }
        // 8-byte signature + IHDR chunk (4 length + 4 type + 13 data + 4 CRC).
        val ihdrEnd = 8 + 4 + 4 + 13 + 4
        val out = ByteArrayOutputStream(png.size + 256)
        out.write(png, 0, ihdrEnd)
        for ((keyword, value) in entries) {
            val data = keyword.toByteArray(Charsets.ISO_8859_1) + byteArrayOf(0) +
                value.toByteArray(Charsets.ISO_8859_1)
            val type = "tEXt".toByteArray(Charsets.US_ASCII)
            out.write(intBytes(data.size))
            out.write(type)
            out.write(data)
            val crc = CRC32()
            crc.update(type)
            crc.update(data)
            out.write(intBytes(crc.value.toInt()))
        }
        out.write(png, ihdrEnd, png.size - ihdrEnd)
        return out.toByteArray()
    }

    private fun intBytes(value: Int): ByteArray = byteArrayOf(
        (value ushr 24).toByte(),
        (value ushr 16).toByte(),
        (value ushr 8).toByte(),
        value.toByte()
    )

    private fun saveToGallery(context: Context, displayName: String, bytes: ByteArray) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                put(
                    MediaStore.Images.Media.RELATIVE_PATH,
                    Environment.DIRECTORY_PICTURES + "/ApexStudio"
                )
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val uri = context.contentResolver.insert(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values
            ) ?: error("Gallery mein save nahi ho saka.")
            try {
                context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                    ?: error("Gallery mein save nahi ho saka.")
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                context.contentResolver.update(uri, values, null, null)
            } catch (error: Throwable) {
                runCatching { context.contentResolver.delete(uri, null, null) }
                throw error
            }
        } else {
            val baseDir = context.getExternalFilesDir(Environment.DIRECTORY_PICTURES)
                ?: context.filesDir
            val dir = File(baseDir, "ApexStudio")
            check(dir.exists() || dir.mkdirs()) { "Folder nahi ban saka." }
            FileOutputStream(File(dir, displayName)).use { it.write(bytes) }
        }
    }
}
