package com.apexstudio.app.data.engine

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import com.apexstudio.app.data.adjust.SelectiveHslMath
import com.apexstudio.app.domain.model.HslAreaMask
import com.apexstudio.app.domain.model.SelectiveHslAdjustments
import kotlin.math.*

/**
 * 13-factor photographic color grading engine:
 * Brightness, Contrast (S-curve), Exposure (2^EV), Highlights, Shadows,
 * Saturation, Vibrance, Warmth (Kelvin shift), Tint (Green-Magenta),
 * Sharpness (Laplacian convolution), Fade, Hue Shift, Selective HSL.
 */
object ColorGradingProcessor {

    data class ColorParams(
        val brightness: Float = 0f,    // -1..1
        val contrast: Float = 1f,      // 0..2
        val exposure: Float = 0f,      // -2..2 EV
        val highlights: Float = 0f,    // -1..1
        val shadows: Float = 0f,       // -1..1
        val saturation: Float = 1f,    // 0..2
        val vibrance: Float = 0f,      // -1..1
        val warmth: Float = 0f,        // -1..1
        val tint: Float = 0f,          // -1..1
        val sharpness: Float = 0f,     // 0..1
        val fade: Float = 0f,          // 0..1
        val hueShift: Float = 0f,      // -180..180 degrees, matching the GPU control
        val selectiveHsl: SelectiveHslAdjustments = SelectiveHslAdjustments(),
        val hslArea: HslAreaMask = HslAreaMask()
    )

    fun process(source: Bitmap, params: ColorParams): Bitmap {
        val w = source.width
        val h = source.height
        val output = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val pixels = IntArray(w * h)
        source.getPixels(pixels, 0, w, 0, 0, w, h)

        val expFactor = 2f.pow(params.exposure)
        val satFactor = params.saturation.coerceAtLeast(0f)
        val hueRadians = params.hueShift * (PI.toFloat() / 180f)
        val hueCos = cos(hueRadians)
        val hueSin = sin(hueRadians)
        val hslOutput = FloatArray(3)
        val hslArea = params.hslArea.sanitized()

        for (i in pixels.indices) {
            val p = pixels[i]
            // Source before any adjustment — the whole Adjust grade
            // (exposure, brightness, contrast, saturation, Pixel HD Look,
            // selective HSL, …) is gated by the area mask + invert below,
            // so a box with Invert ON grades only outside and Invert OFF
            // grades only inside; skin outside the chosen area stays natural.
            val sr = AndroidColor.red(p) / 255f
            val sg = AndroidColor.green(p) / 255f
            val sb = AndroidColor.blue(p) / 255f
            var r = sr * expFactor + params.brightness
            var g = sg * expFactor + params.brightness
            var b = sb * expFactor + params.brightness

            // Contrast with S-Curve midpoint at 0.5
            r = (r - 0.5f) * params.contrast + 0.5f
            g = (g - 0.5f) * params.contrast + 0.5f
            b = (b - 0.5f) * params.contrast + 0.5f

            // Luminance
            val lum = 0.299f * r + 0.587f * g + 0.114f * b

            // Highlights & Shadows
            if (lum > 0.5f) {
                val weight = (lum - 0.5f) * 2f
                r += params.highlights * weight * 0.2f
                g += params.highlights * weight * 0.2f
                b += params.highlights * weight * 0.2f
            } else {
                val weight = (0.5f - lum) * 2f
                r += params.shadows * weight * 0.2f
                g += params.shadows * weight * 0.2f
                b += params.shadows * weight * 0.2f
            }

            // Warmth & Tint
            r += params.warmth * 0.15f
            b -= params.warmth * 0.15f
            g += params.tint * 0.15f

            // Saturation
            r = lum + (r - lum) * satFactor
            g = lum + (g - lum) * satFactor
            b = lum + (b - lum) * satFactor

            // Vibrance: boosts less saturated colors more
            val maxC = max(r, max(g, b))
            val minC = min(r, min(g, b))
            val sat = if (maxC > 0f) (maxC - minC) / maxC else 0f
            val vibBoost = params.vibrance * (1f - sat) * 0.5f
            r = lum + (r - lum) * (1f + vibBoost)
            g = lum + (g - lum) * (1f + vibBoost)
            b = lum + (b - lum) * (1f + vibBoost)

            // Same YIQ hue-rotation matrix as applyHue() in AdjustmentsGlEffect.
            if (params.hueShift != 0f) {
                val sourceR = r
                val sourceG = g
                val sourceB = b
                r = sourceR * (0.299f + 0.701f * hueCos + 0.168f * hueSin) +
                    sourceG * (0.587f - 0.587f * hueCos + 0.330f * hueSin) +
                    sourceB * (0.114f - 0.114f * hueCos - 0.497f * hueSin)
                g = sourceR * (0.299f - 0.299f * hueCos - 0.328f * hueSin) +
                    sourceG * (0.587f + 0.413f * hueCos + 0.035f * hueSin) +
                    sourceB * (0.114f - 0.114f * hueCos + 0.292f * hueSin)
                b = sourceR * (0.299f - 0.299f * hueCos + 1.250f * hueSin) +
                    sourceG * (0.587f - 0.587f * hueCos - 1.050f * hueSin) +
                    sourceB * (0.114f + 0.886f * hueCos - 0.203f * hueSin)
            }

            // Fade (lift blacks)
            r = r * (1f - params.fade) + params.fade * 0.2f
            g = g * (1f - params.fade) + params.fade * 0.2f
            b = b * (1f - params.fade) + params.fade * 0.2f

            SelectiveHslMath.apply(r, g, b, params.selectiveHsl, hslOutput)
            r = hslOutput[0]
            g = hslOutput[1]
            b = hslOutput[2]
            // Manual area: gate the WHOLE Adjust grade (not just selective
            // HSL) by the box + invert. Invert OFF grades inside the box,
            // Invert ON grades outside; feather softens the edge.
            val areaMask = hslAreaMask(hslArea, (i % w + 0.5f) / w, 1f - (i / w + 0.5f) / h)
            r = sr + (r - sr) * areaMask
            g = sg + (g - sg) * areaMask
            b = sb + (b - sb) * areaMask

            val ir = (r.coerceIn(0f, 1f) * 255f).toInt()
            val ig = (g.coerceIn(0f, 1f) * 255f).toInt()
            val ib = (b.coerceIn(0f, 1f) * 255f).toInt()
            pixels[i] = AndroidColor.argb(AndroidColor.alpha(p), ir, ig, ib)
        }

        output.setPixels(pixels, 0, w, 0, 0, w, h)
        return output
    }

    /** Mirrors hslAreaMask() in AdjustmentsGlEffect's shader. */
    internal fun hslAreaMask(area: HslAreaMask, uvX: Float, uvY: Float): Float {
        val a = area
        if (!a.enabled) return 1f
        val dx = (uvX - a.centerX) / max(a.width * 0.5f, 0.001f)
        val dy = (uvY - a.centerY) / max(a.height * 0.5f, 0.001f)
        val dist = if (a.shape == 0) sqrt(dx * dx + dy * dy) else max(abs(dx), abs(dy))
        val f = max(a.feather, 0.001f)
        val t = ((dist - (1f - f)) / (2f * f)).coerceIn(0f, 1f)
        val smooth = t * t * (3f - 2f * t)
        val m = 1f - smooth
        val strength = a.strength.coerceIn(0f, 1f)
        return (if (a.invert) 1f - m else m) * strength
    }
}
