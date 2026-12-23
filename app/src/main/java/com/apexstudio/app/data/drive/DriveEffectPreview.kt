package com.apexstudio.app.data.drive

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import com.apexstudio.app.data.effect.WorkspaceFilterThumbnailGenerator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * CPU mirror of the allowlisted modern-FX families used by the Drive pack.
 * The live preview and export use the shared GLSL shader; this mirror only
 * draws the catalog card from the same numeric parameters at a fixed frame.
 */
internal object DriveEffectPreview {

    suspend fun render(
        context: Context,
        preview: DriveStudioRepository.EffectPreview,
    ): Bitmap = withContext(Dispatchers.Default) {
        val source = WorkspaceFilterThumbnailGenerator.sampleForPreview(context)
        val width = source.width.coerceAtLeast(1)
        val height = source.height.coerceAtLeast(1)
        val input = IntArray(width * height)
        source.getPixels(input, 0, width, 0, 0, width, height)
        val output = IntArray(input.size)
        val amount = 0.88f
        val tintR = preview.tintR
        val tintG = preview.tintG
        val tintB = preview.tintB
        for (y in 0 until height) {
            val fy = y.toFloat() / height
            for (x in 0 until width) {
                val index = y * width + x
                val pixel = input[index]
                val r = Color.red(pixel) / 255f
                val g = Color.green(pixel) / 255f
                val b = Color.blue(pixel) / 255f
                val effected = when (preview.family) {
                    "PRISM" -> {
                        val fringe = 0.012f * preview.a *
                            (0.5f + 0.5f * sin(fy * 9f))
                        val redX = (x + (fringe * width).toInt()).coerceIn(0, width - 1)
                        val blueX = (x - (fringe * width).toInt()).coerceIn(0, width - 1)
                        val red = Color.red(input[y * width + redX]) / 255f
                        val blue = Color.blue(input[y * width + blueX]) / 255f
                        val dx = x.toFloat() / width - 0.5f
                        val dy = fy - 0.5f
                        val edge = smoothstep(0.25f, 0.95f, sqrt(dx * dx + dy * dy) * 1.35f)
                        floatArrayOf(
                            red + tintR * edge * preview.b * preview.c,
                            g + tintG * edge * preview.b * preview.c,
                            blue + tintB * edge * preview.b * preview.c,
                        )
                    }
                    "HALATION" -> {
                        val dx = x.toFloat() / width - preview.a
                        val dy = fy - 0.48f
                        val radial = sqrt(dx * dx + dy * dy)
                        val highlight = maxOf(r, g, b)
                        val glow = exp(-radial * preview.b) *
                            smoothstep(0.35f, 0.92f, highlight) * preview.c
                        floatArrayOf(r + tintR * glow, g + tintG * glow, b + tintB * glow)
                    }
                    "CRT" -> {
                        val scan = 0.84f + 0.16f * sin(
                            y.toFloat() * Math.PI.toFloat() /
                                preview.a.coerceAtLeast(1f) * 3.14159f
                        )
                        val phosphor = 0.90f + 0.10f * sin(x * 0.333f)
                        val dim = scan * phosphor
                        floatArrayOf(
                            r * dim + tintR * preview.c * (1f - scan),
                            g * dim + tintG * preview.c * (1f - scan),
                            b * dim + tintB * preview.c * (1f - scan),
                        )
                    }
                    else -> {
                        val wave = sin(fy * preview.a * 6.28318f)
                        floatArrayOf(
                            (r + tintR * kotlin.math.abs(wave) * 0.12f),
                            (g + tintG * kotlin.math.abs(wave) * 0.12f),
                            (b + tintB * kotlin.math.abs(wave) * 0.12f),
                        )
                    }
                }
                output[index] = Color.argb(
                    255,
                    (mix(r, effected[0], amount) * 255f).toInt().coerceIn(0, 255),
                    (mix(g, effected[1], amount) * 255f).toInt().coerceIn(0, 255),
                    (mix(b, effected[2], amount) * 255f).toInt().coerceIn(0, 255),
                )
            }
        }
        if (!source.isRecycled) source.recycle()
        Bitmap.createBitmap(output, width, height, Bitmap.Config.ARGB_8888)
    }

    private fun mix(a: Float, b: Float, amount: Float): Float =
        (a + (b - a) * amount).coerceIn(0f, 1f)

    private fun smoothstep(edge0: Float, edge1: Float, x: Float): Float {
        val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }
}
