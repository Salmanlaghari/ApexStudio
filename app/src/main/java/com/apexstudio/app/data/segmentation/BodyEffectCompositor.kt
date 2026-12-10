package com.apexstudio.app.data.segmentation

import com.apexstudio.app.domain.model.BodyEffectMode
import com.apexstudio.app.domain.model.BodyEffectSettings
import com.apexstudio.app.domain.model.sanitized
import kotlin.math.roundToInt

/**
 * Pure pixel compositing for body effects (grouped Effects sheet).
 *
 * Input is the same pair both render paths already produce:
 * [sourcePixels] (the untouched frame, opaque) and [cutoutPixels]
 * (the frame with the person matte in its alpha channel, from
 * [MattePostProcessor.applyMatteToPixels]). The preview overlay
 * (720px-capped grabbed frame) and the export bake (full-res decoded
 * frame) call this exact function, so preview == export by
 * construction; only the working resolution differs, which is the
 * Helio-class performance guardrail (preview never segments or
 * composites above [MatteFrameGrabber.MAX_FRAME_SIDE_PX]).
 *
 * Every mode is deterministic classical image processing on the
 * matte — no generative model, no network. Output is always a NEW
 * fully-opaque array; inputs are never mutated.
 *
 * Costs are O(w*h) with small constants: separable box blur via
 * prefix sums for BG_BLUR / the glow halo, single passes elsewhere.
 * No per-pixel allocation.
 */
object BodyEffectCompositor {

    /**
     * Compose [settings] over the frame. [BodyEffectMode.NONE]
     * returns an opaque copy of the source (callers normally skip
     * the matte entirely in that case).
     */
    fun compose(
        sourcePixels: IntArray,
        cutoutPixels: IntArray,
        width: Int,
        height: Int,
        settings: BodyEffectSettings
    ): IntArray {
        require(width > 0 && height > 0 && sourcePixels.size == width * height &&
            cutoutPixels.size == width * height) { "Pixel buffers do not match dimensions" }
        val s = settings.sanitized()
        return when (s.mode) {
            BodyEffectMode.NONE -> opaqueCopy(sourcePixels)
            BodyEffectMode.BG_COLOUR -> overBackdrop(sourcePixels, cutoutPixels, width, height) { _, _ ->
                s.colourArgb.toInt()
            }
            BodyEffectMode.BG_GRADIENT -> {
                val top = s.colourArgb.toInt()
                val bottom = gradientBottom(top)
                overBackdrop(sourcePixels, cutoutPixels, width, height) { _, y ->
                    val t = if (height <= 1) 0f else y.toFloat() / (height - 1)
                    lerpColour(top, bottom, t)
                }
            }
            BodyEffectMode.BG_BLUR -> {
                // Radius scales with frame size so preview (720px) and
                // export (1080p+) show the same relative blur.
                val radius = (minOf(width, height) * (0.01f + 0.05f * s.intensity))
                    .roundToInt().coerceIn(1, 64)
                val blurred = boxBlur(sourcePixels, width, height, radius)
                overBackdrop(sourcePixels, cutoutPixels, width, height) { x, y ->
                    blurred[y * width + x]
                }
            }
            BodyEffectMode.OUTLINE_GLOW -> outlineGlow(sourcePixels, cutoutPixels, width, height, s)
            BodyEffectMode.CLONE_ECHO -> cloneEcho(sourcePixels, cutoutPixels, width, height, s)
        }
    }

    /** Gradient bottom: the top colour darkened toward deep navy. */
    internal fun gradientBottom(topArgb: Int): Int {
        val r = ((topArgb ushr 16) and 0xFF) / 4
        val g = ((topArgb ushr 8) and 0xFF) / 4
        val b = ((topArgb and 0xFF) / 2 + 24).coerceAtMost(255)
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }

    private fun opaqueCopy(pixels: IntArray): IntArray =
        IntArray(pixels.size) { pixels[it] or (0xFF shl 24) }

    /** Cutout over a per-pixel backdrop colour. */
    private inline fun overBackdrop(
        sourcePixels: IntArray,
        cutoutPixels: IntArray,
        width: Int,
        height: Int,
        backdrop: (x: Int, y: Int) -> Int
    ): IntArray {
        val out = IntArray(sourcePixels.size)
        for (y in 0 until height) {
            val row = y * width
            for (x in 0 until width) {
                val i = row + x
                val a = (cutoutPixels[i] ushr 24) and 0xFF
                out[i] = when (a) {
                    0xFF -> sourcePixels[i] or (0xFF shl 24)
                    0 -> backdrop(x, y) or (0xFF shl 24)
                    else -> blend(sourcePixels[i], backdrop(x, y), a)
                }
            }
        }
        return out
    }

    /**
     * Person over the original frame with a coloured halo: the matte
     * alpha is box-blurred (dilation approximation) and the ring
     * where blurred alpha exceeds the matte alpha is painted with
     * the glow colour, strongest at the silhouette edge.
     */
    private fun outlineGlow(
        sourcePixels: IntArray,
        cutoutPixels: IntArray,
        width: Int,
        height: Int,
        s: BodyEffectSettings
    ): IntArray {
        val radius = (minOf(width, height) * (0.004f + 0.02f * s.intensity))
            .roundToInt().coerceIn(2, 40)
        val alpha = IntArray(cutoutPixels.size) { (cutoutPixels[it] ushr 24) and 0xFF }
        val halo = boxBlurAlpha(alpha, width, height, radius)
        val glow = s.colourArgb.toInt()
        val strength = 0.35f + 0.65f * s.intensity
        val out = IntArray(sourcePixels.size)
        for (i in sourcePixels.indices) {
            val a = alpha[i]
            // Ring amount: blurred coverage the person does not own.
            val ring = ((halo[i] - a).coerceAtLeast(0) * strength).roundToInt().coerceIn(0, 255)
            val withGlow = if (ring == 0) sourcePixels[i] else blend(glow, sourcePixels[i], ring)
            out[i] = when (a) {
                0xFF -> sourcePixels[i] or (0xFF shl 24)
                0 -> withGlow or (0xFF shl 24)
                else -> blend(sourcePixels[i], withGlow, a)
            }
        }
        return out
    }

    /**
     * Two faded, tinted copies of the person offset left/right over
     * the original frame, main cutout on top — a deterministic
     * single-frame clone/trail look (no temporal state, so preview
     * scrubbing and export frames agree exactly).
     */
    private fun cloneEcho(
        sourcePixels: IntArray,
        cutoutPixels: IntArray,
        width: Int,
        height: Int,
        s: BodyEffectSettings
    ): IntArray {
        val out = opaqueCopy(sourcePixels)
        val dx = (width * (0.03f + 0.09f * s.intensity)).roundToInt().coerceAtLeast(1)
        val tint = s.colourArgb.toInt()
        // Far echo first (more transparent), then near echo.
        stampEcho(out, cutoutPixels, width, height, -dx, tint, alphaScale = 0.35f)
        stampEcho(out, cutoutPixels, width, height, dx, tint, alphaScale = 0.55f)
        for (i in out.indices) {
            val a = (cutoutPixels[i] ushr 24) and 0xFF
            if (a == 0xFF) out[i] = sourcePixels[i] or (0xFF shl 24)
            else if (a > 0) out[i] = blend(sourcePixels[i], out[i], a)
        }
        return out
    }

    private fun stampEcho(
        out: IntArray,
        cutoutPixels: IntArray,
        width: Int,
        height: Int,
        dx: Int,
        tintArgb: Int,
        alphaScale: Float
    ) {
        for (y in 0 until height) {
            val row = y * width
            for (x in 0 until width) {
                val srcX = x - dx
                if (srcX !in 0 until width) continue
                val src = cutoutPixels[row + srcX]
                val a = (((src ushr 24) and 0xFF) * alphaScale).roundToInt()
                if (a <= 0) continue
                // Echo keeps the person's colours, washed toward the tint.
                val washed = blend(tintArgb, src, 96)
                out[row + x] = blend(washed, out[row + x], a)
            }
        }
    }

    /** out = fg*a/255 + bg*(255-a)/255 per channel, alpha forced opaque. */
    internal fun blend(fg: Int, bg: Int, a: Int): Int {
        val inv = 255 - a
        val r = (((fg ushr 16) and 0xFF) * a + ((bg ushr 16) and 0xFF) * inv) / 255
        val g = (((fg ushr 8) and 0xFF) * a + ((bg ushr 8) and 0xFF) * inv) / 255
        val b = ((fg and 0xFF) * a + (bg and 0xFF) * inv) / 255
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }

    internal fun lerpColour(from: Int, to: Int, t: Float): Int {
        val clamped = t.coerceIn(0f, 1f)
        fun ch(shift: Int): Int {
            val a = (from ushr shift) and 0xFF
            val b = (to ushr shift) and 0xFF
            return (a + (b - a) * clamped).roundToInt().coerceIn(0, 255)
        }
        return (0xFF shl 24) or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
    }

    /** Separable box blur over RGB (alpha forced opaque), prefix-sum based. */
    internal fun boxBlur(pixels: IntArray, width: Int, height: Int, radius: Int): IntArray {
        if (radius <= 0) return opaqueCopy(pixels)
        val tmp = IntArray(pixels.size)
        val out = IntArray(pixels.size)
        // Horizontal pass.
        for (y in 0 until height) {
            val row = y * width
            var sumR = 0; var sumG = 0; var sumB = 0
            for (x in -radius..radius) {
                val px = pixels[row + x.coerceIn(0, width - 1)]
                sumR += (px ushr 16) and 0xFF; sumG += (px ushr 8) and 0xFF; sumB += px and 0xFF
            }
            val count = radius * 2 + 1
            for (x in 0 until width) {
                tmp[row + x] = (0xFF shl 24) or ((sumR / count) shl 16) or
                    ((sumG / count) shl 8) or (sumB / count)
                val leave = pixels[row + (x - radius).coerceIn(0, width - 1)]
                val enter = pixels[row + (x + radius + 1).coerceIn(0, width - 1)]
                sumR += ((enter ushr 16) and 0xFF) - ((leave ushr 16) and 0xFF)
                sumG += ((enter ushr 8) and 0xFF) - ((leave ushr 8) and 0xFF)
                sumB += (enter and 0xFF) - (leave and 0xFF)
            }
        }
        // Vertical pass.
        for (x in 0 until width) {
            var sumR = 0; var sumG = 0; var sumB = 0
            for (y in -radius..radius) {
                val px = tmp[y.coerceIn(0, height - 1) * width + x]
                sumR += (px ushr 16) and 0xFF; sumG += (px ushr 8) and 0xFF; sumB += px and 0xFF
            }
            val count = radius * 2 + 1
            for (y in 0 until height) {
                out[y * width + x] = (0xFF shl 24) or ((sumR / count) shl 16) or
                    ((sumG / count) shl 8) or (sumB / count)
                val leave = tmp[(y - radius).coerceIn(0, height - 1) * width + x]
                val enter = tmp[(y + radius + 1).coerceIn(0, height - 1) * width + x]
                sumR += ((enter ushr 16) and 0xFF) - ((leave ushr 16) and 0xFF)
                sumG += ((enter ushr 8) and 0xFF) - ((leave ushr 8) and 0xFF)
                sumB += (enter and 0xFF) - (leave and 0xFF)
            }
        }
        return out
    }

    /** Separable box blur over a single alpha channel (0..255 values). */
    internal fun boxBlurAlpha(alpha: IntArray, width: Int, height: Int, radius: Int): IntArray {
        if (radius <= 0) return alpha.copyOf()
        val tmp = IntArray(alpha.size)
        val out = IntArray(alpha.size)
        val count = radius * 2 + 1
        for (y in 0 until height) {
            val row = y * width
            var sum = 0
            for (x in -radius..radius) sum += alpha[row + x.coerceIn(0, width - 1)]
            for (x in 0 until width) {
                tmp[row + x] = sum / count
                sum += alpha[row + (x + radius + 1).coerceIn(0, width - 1)] -
                    alpha[row + (x - radius).coerceIn(0, width - 1)]
            }
        }
        for (x in 0 until width) {
            var sum = 0
            for (y in -radius..radius) sum += tmp[y.coerceIn(0, height - 1) * width + x]
            for (y in 0 until height) {
                out[y * width + x] = sum / count
                sum += tmp[(y + radius + 1).coerceIn(0, height - 1) * width + x] -
                    tmp[(y - radius).coerceIn(0, height - 1) * width + x]
            }
        }
        return out
    }
}
