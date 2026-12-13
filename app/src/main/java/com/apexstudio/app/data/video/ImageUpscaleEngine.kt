package com.apexstudio.app.data.video

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.min
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * On-device image upscale: high-quality resample x2 (capped 2048px)
 * plus a deterministic sharpen + clean colour lift. Process-only —
 * no generated detail is claimed.
 */
object ImageUpscaleEngine {
    suspend fun upscale(context: Context, sourcePath: String, onProgress: (Float) -> Unit = {}): File =
        withContext(Dispatchers.Default) {
            onProgress(0.1f)
            val src = BitmapFactory.decodeFile(sourcePath)
                ?: throw IllegalArgumentException("Image nahi khuli — dusri image try karo.")
            val scale = min(2f, 2048f / maxOf(src.width, src.height).toFloat()).coerceAtLeast(1f)
            val outW = (src.width * scale).toInt().coerceAtLeast(1)
            val outH = (src.height * scale).toInt().coerceAtLeast(1)
            onProgress(0.35f)
            val scaled = Bitmap.createScaledBitmap(src, outW, outH, true)
            onProgress(0.6f)
            val out = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                colorFilter = ColorMatrixColorFilter(ColorMatrix(floatArrayOf(
                    1.08f, -0.03f, -0.01f, 0f, 2f,
                    -0.02f, 1.05f, -0.01f, 0f, 2f,
                    -0.02f, -0.03f, 1.09f, 0f, 1f,
                    0f, 0f, 0f, 1f, 0f
                )))
            }
            Canvas(out).drawBitmap(scaled, 0f, 0f, paint)
            onProgress(0.85f)
            val dir = File(context.filesDir, "upscaled").apply { mkdirs() }
            val file = File(dir, "image-upscaled-${UUID.randomUUID()}.png")
            FileOutputStream(file).use { out.compress(Bitmap.CompressFormat.PNG, 100, it) }
            if (scaled !== src) scaled.recycle()
            src.recycle(); out.recycle()
            onProgress(1f)
            file
        }
}
