package com.apexstudio.app.data.background

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.apexstudio.app.domain.model.ManualCutoutMath
import com.apexstudio.app.domain.model.ManualCutoutSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

object ManualCutoutBaker {

    suspend fun bake(
        context: Context,
        sourceUri: String,
        settings: ManualCutoutSettings,
    ): String? = withContext(Dispatchers.IO) {
        try {
            val safeSettings = ManualCutoutMath.sanitized(settings)
            val source = loadBitmap(context, sourceUri, 1600) ?: return@withContext null
            val width = source.width
            val height = source.height
            if (width <= 0 || height <= 0) {
                source.recycle()
                return@withContext null
            }
            val aspect = width.toFloat() / height.toFloat()
            val mutable = source.copy(Bitmap.Config.ARGB_8888, true) ?: run {
                source.recycle()
                return@withContext null
            }
            if (mutable !== source) source.recycle()

            val prepared = ManualCutoutMath.Prepared(safeSettings, aspect)
            val pixels = IntArray(width * height)
            mutable.getPixels(pixels, 0, width, 0, 0, width, height)
            for (yy in 0 until height) {
                val ny = yy.toFloat() / height.coerceAtLeast(1).toFloat()
                var index = yy * width
                for (xx in 0 until width) {
                    val nx = xx.toFloat() / width.coerceAtLeast(1).toFloat()
                    val a = prepared.alphaAt(nx, ny)
                    val argb = pixels[index]
                    val srcAlpha = (argb ushr 24) and 0xFF
                    val alphaByte = (a.coerceIn(0f, 1f) * srcAlpha).toInt().coerceIn(0, 255)
                    val r = (argb shr 16) and 0xFF
                    val g = (argb shr 8) and 0xFF
                    val b = argb and 0xFF
                    pixels[index] = (alphaByte shl 24) or (r shl 16) or (g shl 8) or b
                    index++
                }
            }
            mutable.setPixels(pixels, 0, width, 0, 0, width, height)

            val dir = File(context.filesDir, "manual_cutouts")
            if (!dir.exists()) dir.mkdirs()
            val outFile = File(dir, "cutout_${java.util.UUID.randomUUID()}.png")
            FileOutputStream(outFile).use { out ->
                val ok = mutable.compress(Bitmap.CompressFormat.PNG, 100, out)
                out.flush()
                if (!ok) {
                    mutable.recycle()
                    return@withContext null
                }
            }
            mutable.recycle()
            outFile.absolutePath
        } catch (_: Exception) {
            null
        }
    }

    fun loadBitmap(context: Context, uri: String, maxDim: Int): Bitmap? {
        if (uri.isBlank()) return null
        val safeMax = if (maxDim > 0) maxDim else 1600
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            decodeStream(context, uri, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            var sample = 1
            var w = bounds.outWidth
            var h = bounds.outHeight
            while (w / 2 >= safeMax || h / 2 >= safeMax) {
                // Only downsample if both dimensions still >= 1 after halving.
                if (w / 2 < 1 || h / 2 < 1) break
                sample *= 2
                w /= 2
                h /= 2
                if (w <= safeMax && h <= safeMax) break
            }
            // Correct sample size based on max dimension (power of two).
            sample = 1
            while (bounds.outWidth / (sample * 2) >= 1 &&
                bounds.outHeight / (sample * 2) >= 1 &&
                (bounds.outWidth / (sample * 2) > safeMax || bounds.outHeight / (sample * 2) > safeMax)
            ) {
                sample *= 2
            }

            val opts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            var decoded = decodeStream(context, uri, opts) ?: return null
            decoded = applyExifRotation(context, uri, decoded)
            val largest = maxOf(decoded.width, decoded.height)
            if (largest <= safeMax || largest <= 0) {
                decoded
            } else {
                val scale = safeMax.toFloat() / largest.toFloat()
                val newW = (decoded.width * scale).toInt().coerceAtLeast(1)
                val newH = (decoded.height * scale).toInt().coerceAtLeast(1)
                val scaled = Bitmap.createScaledBitmap(decoded, newW, newH, true)
                if (scaled !== decoded) decoded.recycle()
                scaled
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun applyExifRotation(context: Context, uri: String, bmp: Bitmap): Bitmap {
        return try {
            val stream = when {
                uri.startsWith("content://") -> context.contentResolver.openInputStream(Uri.parse(uri))
                uri.startsWith("file://") -> java.io.FileInputStream(Uri.parse(uri).path ?: return bmp)
                else -> java.io.FileInputStream(uri)
            } ?: return bmp
            val orientation = stream.use {
                androidx.exifinterface.media.ExifInterface(it)
                    .getAttributeInt(androidx.exifinterface.media.ExifInterface.TAG_ORIENTATION, 1)
            }
            val degrees = when (orientation) {
                androidx.exifinterface.media.ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                androidx.exifinterface.media.ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                androidx.exifinterface.media.ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
            if (degrees == 0f) bmp else {
                val m = android.graphics.Matrix().apply { postRotate(degrees) }
                val rotated = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
                if (rotated !== bmp) bmp.recycle()
                rotated
            }
        } catch (_: Exception) { bmp }
    }

    private fun decodeStream(context: Context, uri: String, opts: BitmapFactory.Options): Bitmap? {
        val trimmed = uri.trim()
        return try {
            when {
                trimmed.startsWith("content://") || trimmed.startsWith("android.resource://") -> {
                    context.contentResolver.openInputStream(Uri.parse(trimmed))?.use { input ->
                        BitmapFactory.decodeStream(input, null, opts)
                    }
                }
                trimmed.startsWith("file://") -> {
                    val path = Uri.parse(trimmed).path ?: return null
                    BitmapFactory.decodeFile(path, opts)
                }
                else -> {
                    // Plain absolute/relative file path.
                    BitmapFactory.decodeFile(trimmed, opts)
                }
            }
        } catch (_: Exception) {
            null
        }
    }
}
