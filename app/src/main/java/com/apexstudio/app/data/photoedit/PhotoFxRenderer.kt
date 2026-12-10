package com.apexstudio.app.data.photoedit

import com.apexstudio.app.data.segmentation.BodyEffectCompositor
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Still-photo effects (grouped Effects sheet, Photo group): CPU
 * pixel versions of a curated subset of the video FX presets —
 * the ones whose look is meaningful on a single still frame.
 * Time-based presets (shake, strobe, hue cycle…) are deliberately
 * NOT offered for photos instead of being faked.
 *
 * Pure Kotlin over ARGB pixel arrays: [PhotoEditRenderer.applyEdits]
 * calls this in the shared preview/export pipeline, so a photo
 * effect looks identical in the editor and in the exported MP4,
 * for main-track IMAGE clips and still-image overlays alike.
 * Grain uses a deterministic per-pixel hash (no RNG state), so
 * preview and export frames match bit-for-bit.
 */
object PhotoFxRenderer {

    /** FxPreset ids with a real still-photo implementation here. */
    val SUPPORTED_IDS: List<String> = listOf(
        "vignette", "film_grain", "sepia_grain", "invert_fx", "posterize",
        "pixelate", "chromatic", "solarize", "thermal_vision", "night_vision",
        "bleach_bypass", "technicolor_strip", "cross_process", "soft_blur",
        "halftone", "edge_neon", "comic_dots", "color_isolation",
        "emboss_relief", "oil_paint", "scanlines", "crt_phosphor",
        "sketch_lines", "bloom"
    )

    fun isSupported(fxId: String?): Boolean = fxId != null && fxId in SUPPORTED_IDS

    /**
     * Apply [fxId] at [intensity] (0..1 cross-fade with the original).
     * Unknown ids and zero intensity return an opaque copy unchanged.
     */
    fun apply(pixels: IntArray, width: Int, height: Int, fxId: String?, intensity: Float): IntArray {
        require(width > 0 && height > 0 && pixels.size == width * height) {
            "Pixel buffer does not match dimensions"
        }
        val amount = if (intensity.isFinite()) intensity.coerceIn(0f, 1f) else 0f
        if (fxId == null || amount <= 0f || !isSupported(fxId)) {
            return IntArray(pixels.size) { pixels[it] or (0xFF shl 24) }
        }
        val effected = when (fxId) {
            "vignette" -> vignette(pixels, width, height)
            "film_grain" -> grain(pixels, width, mono = true)
            "sepia_grain" -> grain(mapPixels(pixels) { r, g, b -> sepia(r, g, b) }, width, mono = false)
            "invert_fx" -> mapPixels(pixels) { r, g, b -> rgb(255 - r, 255 - g, 255 - b) }
            "posterize" -> mapPixels(pixels) { r, g, b ->
                rgb(quantize(r, 4), quantize(g, 4), quantize(b, 4))
            }
            "pixelate" -> pixelate(pixels, width, height, block = (minOf(width, height) / 48).coerceIn(2, 32))
            "chromatic" -> chromatic(pixels, width, height, shift = (width / 160).coerceIn(1, 12))
            "solarize" -> mapPixels(pixels) { r, g, b ->
                rgb(solar(r), solar(g), solar(b))
            }
            "thermal_vision" -> mapPixels(pixels) { r, g, b -> thermal(luma(r, g, b)) }
            "night_vision" -> mapPixels(pixels) { r, g, b ->
                val l = luma(r, g, b)
                rgb(l / 4, (l * 1.15f).roundToInt().coerceAtMost(255), l / 4)
            }
            "bleach_bypass" -> mapPixels(pixels) { r, g, b ->
                val l = luma(r, g, b)
                rgb(
                    contrast(lerp(r, l, 0.55f), 1.25f),
                    contrast(lerp(g, l, 0.55f), 1.25f),
                    contrast(lerp(b, l, 0.55f), 1.25f)
                )
            }
            "technicolor_strip" -> mapPixels(pixels) { r, g, b ->
                rgb(
                    contrast((r * 1.15f - g * 0.08f).roundToInt(), 1.12f),
                    contrast((g * 1.12f - b * 0.05f).roundToInt(), 1.12f),
                    contrast((b * 1.18f - r * 0.08f).roundToInt(), 1.12f)
                )
            }
            "cross_process" -> mapPixels(pixels) { r, g, b ->
                rgb(
                    curve(r, lift = 18, gain = 1.12f),
                    curve(g, lift = 6, gain = 1.05f),
                    curve(b, lift = 28, gain = 0.92f)
                )
            }
            "soft_blur" -> BodyEffectCompositor.boxBlur(
                pixels, width, height, (minOf(width, height) / 120).coerceIn(1, 16)
            )
            "bloom" -> bloom(pixels, width, height)
            "halftone", "comic_dots" -> halftone(pixels, width, height, colour = fxId == "comic_dots")
            "edge_neon" -> edgeNeon(pixels, width, height)
            "sketch_lines" -> sketch(pixels, width, height)
            "emboss_relief" -> emboss(pixels, width, height)
            "color_isolation" -> mapPixels(pixels) { r, g, b ->
                // Keep reds, drain everything else to grey.
                if (r > g + 28 && r > b + 28) rgb(r, g, b)
                else luma(r, g, b).let { rgb(it, it, it) }
            }
            "oil_paint" -> {
                val blurred = BodyEffectCompositor.boxBlur(
                    pixels, width, height, (minOf(width, height) / 160).coerceIn(1, 10)
                )
                mapPixels(blurred) { r, g, b -> rgb(quantize(r, 7), quantize(g, 7), quantize(b, 7)) }
            }
            "scanlines" -> scanlines(pixels, width, height)
            "crt_phosphor" -> crt(pixels, width, height)
            else -> IntArray(pixels.size) { pixels[it] or (0xFF shl 24) }
        }
        if (amount >= 1f) return effected
        val a = (amount * 255f).roundToInt()
        return IntArray(pixels.size) { BodyEffectCompositor.blend(effected[it], pixels[it], a) }
    }

    // ---- helpers -------------------------------------------------

    private fun rgb(r: Int, g: Int, b: Int): Int =
        (0xFF shl 24) or (r.coerceIn(0, 255) shl 16) or
            (g.coerceIn(0, 255) shl 8) or b.coerceIn(0, 255)

    private fun luma(r: Int, g: Int, b: Int): Int =
        (0.2126f * r + 0.7152f * g + 0.0722f * b).roundToInt().coerceIn(0, 255)

    private fun lerp(a: Int, b: Int, t: Float): Int = (a + (b - a) * t).roundToInt()

    private fun contrast(v: Int, factor: Float): Int =
        ((v - 128) * factor + 128).roundToInt().coerceIn(0, 255)

    private fun curve(v: Int, lift: Int, gain: Float): Int =
        (v * gain + lift * (1f - v / 255f)).roundToInt().coerceIn(0, 255)

    private fun quantize(v: Int, levels: Int): Int {
        val step = 255f / (levels - 1)
        return ((v / step).roundToInt() * step).roundToInt().coerceIn(0, 255)
    }

    private fun solar(v: Int): Int = if (v < 128) v * 2 else 255 - (v - 128) * 2

    private fun sepia(r: Int, g: Int, b: Int): Int = rgb(
        (0.393f * r + 0.769f * g + 0.189f * b).roundToInt(),
        (0.349f * r + 0.686f * g + 0.168f * b).roundToInt(),
        (0.272f * r + 0.534f * g + 0.131f * b).roundToInt()
    )

    private fun thermal(l: Int): Int = when {
        l < 64 -> rgb(0, 0, l * 4)
        l < 128 -> rgb(0, (l - 64) * 4, 255 - (l - 64) * 4)
        l < 192 -> rgb((l - 128) * 4, 255, 0)
        else -> rgb(255, 255 - (l - 192) * 2, (l - 192) * 4)
    }

    private inline fun mapPixels(pixels: IntArray, f: (Int, Int, Int) -> Int): IntArray =
        IntArray(pixels.size) { i ->
            val px = pixels[i]
            f((px ushr 16) and 0xFF, (px ushr 8) and 0xFF, px and 0xFF)
        }

    private fun vignette(pixels: IntArray, width: Int, height: Int): IntArray {
        val out = IntArray(pixels.size)
        val cx = width / 2f
        val cy = height / 2f
        val maxDist = sqrt(cx * cx + cy * cy).coerceAtLeast(1f)
        for (y in 0 until height) {
            for (x in 0 until width) {
                val dx = x - cx
                val dy = y - cy
                val d = sqrt(dx * dx + dy * dy) / maxDist
                val factor = (1f - 0.75f * d * d).coerceIn(0.15f, 1f)
                val i = y * width + x
                val px = pixels[i]
                out[i] = rgb(
                    (((px ushr 16) and 0xFF) * factor).roundToInt(),
                    (((px ushr 8) and 0xFF) * factor).roundToInt(),
                    ((px and 0xFF) * factor).roundToInt()
                )
            }
        }
        return out
    }

    /** Deterministic hash grain: same pixels in, same grain out. */
    private fun grain(pixels: IntArray, width: Int, mono: Boolean): IntArray {
        val out = IntArray(pixels.size)
        for (i in pixels.indices) {
            val x = i % width
            val y = i / width
            var h = (x * 374761393 + y * 668265263) xor (x * y * 1274126177)
            h = (h xor (h ushr 13)) * 1274126177
            val noise = ((h ushr 16) and 0x3F) - 32
            val px = pixels[i]
            out[i] = if (mono) {
                rgb(
                    ((px ushr 16) and 0xFF) + noise,
                    ((px ushr 8) and 0xFF) + noise,
                    (px and 0xFF) + noise
                )
            } else {
                rgb(
                    ((px ushr 16) and 0xFF) + noise,
                    ((px ushr 8) and 0xFF) + noise / 2,
                    (px and 0xFF) - noise / 2
                )
            }
        }
        return out
    }

    private fun pixelate(pixels: IntArray, width: Int, height: Int, block: Int): IntArray {
        val out = IntArray(pixels.size)
        for (y in 0 until height) {
            val by = (y / block) * block + block / 2
            for (x in 0 until width) {
                val bx = (x / block) * block + block / 2
                out[y * width + x] =
                    pixels[by.coerceAtMost(height - 1) * width + bx.coerceAtMost(width - 1)] or (0xFF shl 24)
            }
        }
        return out
    }

    private fun chromatic(pixels: IntArray, width: Int, height: Int, shift: Int): IntArray {
        val out = IntArray(pixels.size)
        for (y in 0 until height) {
            val row = y * width
            for (x in 0 until width) {
                val r = (pixels[row + (x - shift).coerceAtLeast(0)] ushr 16) and 0xFF
                val g = (pixels[row + x] ushr 8) and 0xFF
                val b = pixels[row + (x + shift).coerceAtMost(width - 1)] and 0xFF
                out[row + x] = rgb(r, g, b)
            }
        }
        return out
    }

    private fun bloom(pixels: IntArray, width: Int, height: Int): IntArray {
        val blurred = BodyEffectCompositor.boxBlur(
            pixels, width, height, (minOf(width, height) / 90).coerceIn(1, 20)
        )
        return IntArray(pixels.size) { i ->
            val px = pixels[i]
            val bl = blurred[i]
            fun screen(a: Int, b: Int): Int = 255 - (255 - a) * (255 - b) / 255
            rgb(
                screen((px ushr 16) and 0xFF, ((bl ushr 16) and 0xFF) / 2),
                screen((px ushr 8) and 0xFF, ((bl ushr 8) and 0xFF) / 2),
                screen(px and 0xFF, (bl and 0xFF) / 2)
            )
        }
    }

    private fun halftone(pixels: IntArray, width: Int, height: Int, colour: Boolean): IntArray {
        val cell = (minOf(width, height) / 90).coerceIn(3, 14)
        val out = IntArray(pixels.size)
        for (y in 0 until height) {
            for (x in 0 until width) {
                val cx = (x / cell) * cell + cell / 2
                val cy = (y / cell) * cell + cell / 2
                val centre = pixels[cy.coerceAtMost(height - 1) * width + cx.coerceAtMost(width - 1)]
                val l = luma((centre ushr 16) and 0xFF, (centre ushr 8) and 0xFF, centre and 0xFF)
                val radius = (1f - l / 255f) * cell * 0.62f
                val dx = x - cx
                val dy = y - cy
                val inside = sqrt((dx * dx + dy * dy).toFloat()) <= radius
                out[y * width + x] = when {
                    !inside -> rgb(245, 242, 235)
                    colour -> centre or (0xFF shl 24)
                    else -> rgb(24, 24, 28)
                }
            }
        }
        return out
    }

    private fun greyAt(pixels: IntArray, width: Int, height: Int, x: Int, y: Int): Int {
        val px = pixels[y.coerceIn(0, height - 1) * width + x.coerceIn(0, width - 1)]
        return luma((px ushr 16) and 0xFF, (px ushr 8) and 0xFF, px and 0xFF)
    }

    private fun sobel(pixels: IntArray, width: Int, height: Int, x: Int, y: Int): Int {
        val gx = -greyAt(pixels, width, height, x - 1, y - 1) -
            2 * greyAt(pixels, width, height, x - 1, y) -
            greyAt(pixels, width, height, x - 1, y + 1) +
            greyAt(pixels, width, height, x + 1, y - 1) +
            2 * greyAt(pixels, width, height, x + 1, y) +
            greyAt(pixels, width, height, x + 1, y + 1)
        val gy = -greyAt(pixels, width, height, x - 1, y - 1) -
            2 * greyAt(pixels, width, height, x, y - 1) -
            greyAt(pixels, width, height, x + 1, y - 1) +
            greyAt(pixels, width, height, x - 1, y + 1) +
            2 * greyAt(pixels, width, height, x, y + 1) +
            greyAt(pixels, width, height, x + 1, y + 1)
        return (abs(gx) + abs(gy)).coerceAtMost(1020) / 4
    }

    private fun edgeNeon(pixels: IntArray, width: Int, height: Int): IntArray {
        val out = IntArray(pixels.size)
        for (y in 0 until height) {
            for (x in 0 until width) {
                val e = sobel(pixels, width, height, x, y)
                out[y * width + x] = rgb(e / 3, e, e)
            }
        }
        return out
    }

    private fun sketch(pixels: IntArray, width: Int, height: Int): IntArray {
        val out = IntArray(pixels.size)
        for (y in 0 until height) {
            for (x in 0 until width) {
                val e = sobel(pixels, width, height, x, y)
                val v = (248 - e * 2).coerceIn(30, 248)
                out[y * width + x] = rgb(v, v, (v - 6).coerceAtLeast(0))
            }
        }
        return out
    }

    private fun emboss(pixels: IntArray, width: Int, height: Int): IntArray {
        val out = IntArray(pixels.size)
        for (y in 0 until height) {
            for (x in 0 until width) {
                val v = 128 +
                    greyAt(pixels, width, height, x - 1, y - 1) -
                    greyAt(pixels, width, height, x + 1, y + 1)
                out[y * width + x] = rgb(v, v, v)
            }
        }
        return out
    }

    private fun scanlines(pixels: IntArray, width: Int, height: Int): IntArray {
        val out = IntArray(pixels.size)
        for (y in 0 until height) {
            val factor = if (y % 3 == 2) 0.55f else 1f
            for (x in 0 until width) {
                val px = pixels[y * width + x]
                out[y * width + x] = rgb(
                    (((px ushr 16) and 0xFF) * factor).roundToInt(),
                    (((px ushr 8) and 0xFF) * factor).roundToInt(),
                    ((px and 0xFF) * factor).roundToInt()
                )
            }
        }
        return out
    }

    private fun crt(pixels: IntArray, width: Int, height: Int): IntArray {
        val out = IntArray(pixels.size)
        for (y in 0 until height) {
            val rowFactor = if (y % 3 == 2) 0.7f else 1f
            for (x in 0 until width) {
                val px = pixels[y * width + x]
                val l = luma((px ushr 16) and 0xFF, (px ushr 8) and 0xFF, px and 0xFF)
                val v = (l * rowFactor).roundToInt()
                out[y * width + x] = rgb(v / 4, v, v / 3)
            }
        }
        return out
    }
}
