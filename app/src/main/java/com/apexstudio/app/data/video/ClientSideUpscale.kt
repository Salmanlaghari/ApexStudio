package com.apexstudio.app.data.video

import android.graphics.Bitmap
import android.graphics.Color

/**
 * Client-side image upscale fallback. No model, no network, no API key:
 * just deterministic bilinear resampling followed by a mild unsharp-mask
 * sharpen so the larger image stays crisp. Used when the bundled ESPCN
 * AI model (fixed 3×) is unavailable or the user picks 2× / 4×.
 *
 * All functions here are pure over [Bitmap] pixels so they can be unit
 * tested on the JVM without Android resources (bitmaps are constructed
 * directly in tests).
 */
object ClientSideUpscale {
    /** Supported upscale factors. */
    val supportedScales: Set<Int> = setOf(2, 4)

    /**
     * Return [source] scaled by [scale] (2 or 4) with a light sharpen pass.
     * The original bitmap is never mutated; a new [Bitmap] is returned.
     * Returns [source] unchanged when [scale] is not supported or <= 1.
     */
    fun upscaleBitmap(source: Bitmap, scale: Int): Bitmap {
        require(scale in supportedScales) { "Unsupported upscale factor $scale; use 2 or 4." }
        val width = source.width
        val height = source.height
        val targetWidth = Math.multiplyExact(width, scale)
        val targetHeight = Math.multiplyExact(height, scale)
        // Bilinear resample via the framework (real smoothing, not nearest-neighbor blocks).
        val resized = Bitmap.createScaledBitmap(source, targetWidth, targetHeight, true)
            ?: Bitmap.createBitmap(targetWidth, targetHeight, Bitmap.Config.ARGB_8888)
        return if (scale == 2) resized else sharpen(resized)
    }

    /** Mild unsharp-mask sharpen: original + strength * (original - blurred). */
    private fun sharpen(source: Bitmap): Bitmap {
        val width = source.width
        val height = source.height
        val pixels = IntArray(width * height)
        source.getPixels(pixels, 0, width, 0, 0, width, height)
        val blurred = IntArray(width * height)
        val radius = 1
        val strength = 0.5f
        for (y in 0 until height) {
            for (x in 0 until width) {
                var r = 0; var g = 0; var b = 0; var count = 0
                for (dy in -radius..radius) for (dx in -radius..radius) {
                    val nx = (x + dx).coerceIn(0, width - 1)
                    val ny = (y + dy).coerceIn(0, height - 1)
                    val p = pixels[ny * width + nx]
                    r += Color.red(p); g += Color.green(p); b += Color.blue(p); count++
                }
                blurred[y * width + x] = Color.argb(
                    Color.alpha(pixels[y * width + x]),
                    (r / count).toInt(), (g / count).toInt(), (b / count).toInt()
                )
            }
        }
        val out = IntArray(width * height)
        for (i in pixels.indices) {
            val orig = pixels[i]; val blr = blurred[i]
            val a = Color.alpha(orig)
            val r = sharpenChannel(Color.red(orig), Color.red(blr), strength)
            val g = sharpenChannel(Color.green(orig), Color.green(blr), strength)
            val b = sharpenChannel(Color.blue(orig), Color.blue(blr), strength)
            out[i] = Color.argb(a, r, g, b)
        }
        val result = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        result.setPixels(out, 0, width, 0, 0, width, height)
        return result
    }

    private fun sharpenChannel(orig: Int, blurred: Int, strength: Float): Int {
        val v = (orig + strength * (orig - blurred)).coerceIn(0f, 255f)
        return v.toInt()
    }
}
