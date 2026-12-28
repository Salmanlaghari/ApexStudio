package com.apexstudio.app.data.colormatch

import com.apexstudio.app.domain.model.ColorMatchProfile
import kotlin.math.abs
import kotlin.math.cbrt
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Pure-Kotlin CIELAB colour-match maths.
 *
 * The same transfer runs in the fragment shader
 * ([com.apexstudio.app.data.adjust.AdjustmentsGlEffect]) so what the
 * preview shows is what the export writes. This copy is used to build
 * profiles, to write `.cube` LUT files, and by unit tests.
 *
 * The transfer is a classic mean/std (Reinhard-style) match:
 *
 *     out = refMean + (in - srcMean) * (refStd / srcStd)
 *
 * applied per LAB channel. A skin guard pulls the chroma channels back
 * toward the source for skin-like pixels, so skin does not turn green
 * when the reference is teal or blue.
 */
object ColorMatchMath {

    const val LAB_L_MIN = 0f
    const val LAB_L_MAX = 100f
    /** Cap on how far the transfer can move each pixel (keeps artefacts small). */
    const val CHROMA_LIMIT = 18f
    const val LUMA_LIMIT = 45f
    /** Fraction of the chroma transfer removed for a full skin pixel. */
    const val SKIN_CHROMA_SUPPRESS = 0.88f

    /** LAB statistics of a sampled frame set. */
    class LabStats(
        val mean: FloatArray,
        val std: FloatArray,
        val count: Int
    )

    /** Incremental LAB statistics accumulator (Welford-free sum/sum-of-squares). */
    class Accumulator {
        private var n = 0
        private val sum = DoubleArray(3)
        private val sumSq = DoubleArray(3)

        fun add(r: Float, g: Float, b: Float) {
            val lab = rgbToLab(r, g, b)
            n++
            for (i in 0..2) {
                val v = lab[i].toDouble()
                sum[i] += v
                sumSq[i] += v * v
            }
        }

        fun addRgb(rgb: FloatArray) = add(rgb[0], rgb[1], rgb[2])

        fun addArgb(argb: Int) {
            add(
                ((argb shr 16) and 0xFF) / 255f,
                ((argb shr 8) and 0xFF) / 255f,
                (argb and 0xFF) / 255f
            )
        }

        fun isEmpty(): Boolean = n == 0

        fun toStats(): LabStats {
            val safeN = n.coerceAtLeast(1)
            val mean = FloatArray(3)
            val std = FloatArray(3)
            for (i in 0..2) {
                mean[i] = (sum[i] / safeN).toFloat()
                val variance = (sumSq[i] / safeN) - (sum[i] / safeN) * (sum[i] / safeN)
                std[i] = sqrt(max(variance, 0.0)).toFloat().coerceAtLeast(0.75f)
            }
            return LabStats(mean, std, n)
        }
    }

    /** Statistics over a full ARGB pixel buffer (alpha ignored). */
    fun statsFromPixels(pixels: IntArray): LabStats? {
        if (pixels.isEmpty()) return null
        val acc = Accumulator()
        for (p in pixels) acc.addArgb(p)
        return if (acc.isEmpty()) null else acc.toStats()
    }

    /** Weighted merge of sampled frames: combines means and within/between variance. */
    fun mergeStats(stats: List<LabStats>): LabStats? {
        val usable = stats.filter { it.count > 0 }
        if (usable.isEmpty()) return null
        val total = usable.sumOf { it.count }
        val mean = FloatArray(3)
        val variance = FloatArray(3)
        for (i in 0..2) {
            var m = 0.0
            for (s in usable) m += s.mean[i] * s.count
            m /= total
            var v = 0.0
            for (s in usable) {
                val d = s.mean[i] - m
                v += s.count * (s.std[i] * s.std[i] + d * d)
            }
            mean[i] = m.toFloat()
            variance[i] = (v / total).toFloat()
        }
        val std = FloatArray(3) { sqrt(max(variance[it], 0f)).coerceAtLeast(0.75f) }
        return LabStats(mean, std, total)
    }

    /** Build a profile from the graded clip's stats and the reference's stats. */
    fun buildProfile(
        source: LabStats,
        reference: LabStats,
        referenceLabel: String,
        swatches: List<Int>,
        id: String,
        name: String,
        createdAtMs: Long = System.currentTimeMillis(),
        skinProtect: Float = 1f
    ): ColorMatchProfile = ColorMatchProfile(
        id = id,
        name = name,
        referenceLabel = referenceLabel,
        sourceMean = source.mean.toList(),
        sourceStd = source.std.toList(),
        referenceMean = reference.mean.toList(),
        referenceStd = reference.std.toList(),
        skinProtect = skinProtect.coerceIn(0f, 1f),
        swatches = swatches.take(8),
        createdAtMs = createdAtMs
    ).sanitized()

    /**
     * Apply the profile's mean/std transfer to one linear sRGB triple
     * (0..1). [intensity] 0 returns the input unchanged (blend in LAB).
     */
    fun applyTransfer(
        rgb: FloatArray,
        profile: ColorMatchProfile,
        intensity: Float,
        skinProtect: Float = profile.skinProtect
    ): FloatArray {
        val strength = if (intensity.isFinite()) intensity.coerceIn(0f, 1f) else 1f
        if (strength <= 0f || !profile.isUsable) return rgb.copyOf()
        val safe = profile.sanitized()
        val lab = rgbToLab(rgb[0], rgb[1], rgb[2])
        val target = transferLab(lab, safe, skinProtect)
        val blended = FloatArray(3) { lab[it] + (target[it] - lab[it]) * strength }
        return labToRgb(blended[0], blended[1], blended[2])
    }

    /**
     * Precomputed transfer constants for repeated pixel work (photo CPU
     * pipeline). Mirrors [applyTransfer] exactly, without per-pixel profile
     * sanitising.
     */
    class TransferPlan internal constructor(
        profile: ColorMatchProfile,
        intensity: Float
    ) {
        private val strengths = intensity
        private val safe = profile.sanitized()
        private val ratioL = (safe.referenceStd[0] / safe.sourceStd[0].coerceAtLeast(0.75f))
            .coerceIn(0.2f, 5f)
        private val ratioA = (safe.referenceStd[1] / safe.sourceStd[1].coerceAtLeast(0.75f))
            .coerceIn(0.2f, 5f)
        private val ratioB = (safe.referenceStd[2] / safe.sourceStd[2].coerceAtLeast(0.75f))
            .coerceIn(0.2f, 5f)
        private val skinProtect = safe.skinProtect.coerceIn(0f, 1f)

        fun applyTo(r: Float, g: Float, b: Float, out: FloatArray) {
            val lab = rgbToLab(r, g, b)
            val targetL = (safe.referenceMean[0] + (lab[0] - safe.sourceMean[0]) * ratioL)
                .let { it.coerceIn(lab[0] - LUMA_LIMIT, lab[0] + LUMA_LIMIT) }
            val targetA = safe.referenceMean[1] + (lab[1] - safe.sourceMean[1]) * ratioA
            val targetB = safe.referenceMean[2] + (lab[2] - safe.sourceMean[2]) * ratioB
            var deltaA = targetA - lab[1]
            var deltaB = targetB - lab[2]
            val shift = sqrt(deltaA * deltaA + deltaB * deltaB)
            if (shift > CHROMA_LIMIT) {
                val scale = CHROMA_LIMIT / shift
                deltaA *= scale
                deltaB *= scale
            }
            var outA = lab[1] + deltaA
            var outB = lab[2] + deltaB
            val skin = skinWeight(labToRgb(lab[0], lab[1], lab[2])) * skinProtect
            if (skin > 0f) {
                val keep = (skin * SKIN_CHROMA_SUPPRESS).coerceIn(0f, 0.95f)
                outA += (lab[1] - outA) * keep
                outB += (lab[2] - outB) * keep
            }
            val targetLClamped = targetL.coerceIn(LAB_L_MIN, LAB_L_MAX)
            val blendedL = lab[0] + (targetLClamped - lab[0]) * strengths
            val blendedA = lab[1] + (outA - lab[1]) * strengths
            val blendedB = lab[2] + (outB - lab[2]) * strengths
            val rgb = labToRgb(blendedL, blendedA, blendedB)
            out[0] = rgb[0]
            out[1] = rgb[1]
            out[2] = rgb[2]
        }
    }

    /** Null when the profile or intensity cannot change a pixel. */
    fun transferPlan(profile: ColorMatchProfile?, intensity: Float): TransferPlan? {
        if (profile == null || !profile.isUsable) return null
        val strength = if (intensity.isFinite()) intensity.coerceIn(0f, 1f) else 1f
        if (strength <= 0f) return null
        return TransferPlan(profile, strength)
    }

    /**
     * Apply the match to an ARGB pixel buffer with the same maths as
     * [applyTransfer] (used by the photo preview/export CPU pipeline).
     * Returns the input array unchanged when nothing applies.
     */
    fun applyTransferToArgbPixels(
        pixels: IntArray,
        profile: ColorMatchProfile?,
        intensity: Float
    ): IntArray {
        val plan = transferPlan(profile, intensity) ?: return pixels
        val out = IntArray(pixels.size)
        val rgb = FloatArray(3)
        for (i in pixels.indices) {
            val p = pixels[i]
            plan.applyTo(
                ((p shr 16) and 0xFF) / 255f,
                ((p shr 8) and 0xFF) / 255f,
                (p and 0xFF) / 255f,
                rgb
            )
            val r = (rgb[0].coerceIn(0f, 1f) * 255f + 0.5f).toInt().coerceIn(0, 255)
            val g = (rgb[1].coerceIn(0f, 1f) * 255f + 0.5f).toInt().coerceIn(0, 255)
            val b = (rgb[2].coerceIn(0f, 1f) * 255f + 0.5f).toInt().coerceIn(0, 255)
            out[i] = (p and 0xFF000000.toInt()) or (r shl 16) or (g shl 8) or b
        }
        return out
    }

    /** The un-blended LAB target for a LAB input. */
    fun transferLab(
        labIn: FloatArray,
        profile: ColorMatchProfile,
        skinProtect: Float = profile.skinProtect
    ): FloatArray {
        val safe = profile.sanitized()
        val out = FloatArray(3)
        // Lightness moves on its own, capped so the clip keeps its exposure.
        run {
            val ratio = (safe.referenceStd[0] / safe.sourceStd[0].coerceAtLeast(0.75f))
                .coerceIn(0.2f, 5f)
            val value = safe.referenceMean[0] + (labIn[0] - safe.sourceMean[0]) * ratio
            val delta = (value - labIn[0]).coerceIn(-LUMA_LIMIT, LUMA_LIMIT)
            out[0] = labIn[0] + delta
        }
        // Chroma is one 2D vector, not two independent channels: cap its
        // length so a strong palette shift keeps the reference's hue
        // direction instead of rotating it (clamping a and b separately
        // bends teal toward green or blue).
        val targetA = transferChromaTarget(labIn[1], 1, safe)
        val targetB = transferChromaTarget(labIn[2], 2, safe)
        var deltaA = targetA - labIn[1]
        var deltaB = targetB - labIn[2]
        val shift = sqrt(deltaA * deltaA + deltaB * deltaB)
        if (shift > CHROMA_LIMIT) {
            val scale = CHROMA_LIMIT / shift
            deltaA *= scale
            deltaB *= scale
        }
        out[1] = labIn[1] + deltaA
        out[2] = labIn[2] + deltaB
        // Skin guard: keep skin chroma near the original; only tone may move.
        val skin = skinWeight(
            labToRgb(labIn[0], labIn[1], labIn[2])
        ) * skinProtect.coerceIn(0f, 1f)
        if (skin > 0f) {
            val keep = (skin * SKIN_CHROMA_SUPPRESS).coerceIn(0f, 0.95f)
            out[1] += (labIn[1] - out[1]) * keep
            out[2] += (labIn[2] - out[2]) * keep
        }
        out[0] = out[0].coerceIn(LAB_L_MIN, LAB_L_MAX)
        return out
    }

    private fun transferChromaTarget(value: Float, index: Int, profile: ColorMatchProfile): Float {
        val ratio = (profile.referenceStd[index] / profile.sourceStd[index].coerceAtLeast(0.75f))
            .coerceIn(0.2f, 5f)
        return profile.referenceMean[index] + (value - profile.sourceMean[index]) * ratio
    }

    /**
     * Skin likelihood 0..1 from YCbCr chroma (BT.601 ranges with soft
     * edges). Mirrored by `skinWeight()` in the Adjustments shader.
     */
    fun skinWeight(rgb: FloatArray): Float {
        val r = rgb[0].coerceIn(0f, 1f)
        val g = rgb[1].coerceIn(0f, 1f)
        val b = rgb[2].coerceIn(0f, 1f)
        val cb = -0.168736f * r - 0.331264f * g + 0.5f * b + 0.5f
        val cr = 0.5f * r - 0.418688f * g - 0.081312f * b + 0.5f
        val cbWeight = smoothBand(cb, 0.30f, 0.34f, 0.50f, 0.54f)
        val crWeight = smoothBand(cr, 0.52f, 0.56f, 0.68f, 0.72f)
        val y = 0.299f * r + 0.587f * g + 0.114f * b
        // Very dark or near-white pixels are not judged as skin.
        val lumaWeight = smoothBand(y, 0.08f, 0.14f, 0.90f, 0.97f)
        return (cbWeight * crWeight * lumaWeight).coerceIn(0f, 1f)
    }

    private fun smoothBand(x: Float, a: Float, b: Float, c: Float, d: Float): Float {
        if (x <= a || x >= d) return 0f
        if (x >= b && x <= c) return 1f
        return if (x < b) (x - a) / (b - a) else (d - x) / (d - c)
    }

    /** Representative colours: the most populated 5-bit RGB buckets, averaged. */
    fun paletteFromPixels(pixels: IntArray, maxColors: Int = 6): List<Int> {
        if (pixels.isEmpty()) return emptyList()
        class Bucket { var count = 0; var r = 0L; var g = 0L; var b = 0L }
        val buckets = HashMap<Int, Bucket>()
        for (p in pixels) {
            val r = (p shr 16) and 0xFF
            val g = (p shr 8) and 0xFF
            val b = p and 0xFF
            // Skip extreme black/white: they carry little palette information.
            val luma = (r + g + b) / 3
            if (luma < 8 || luma > 247) continue
            val key = ((r shr 3) shl 10) or ((g shr 3) shl 5) or (b shr 3)
            val bucket = buckets.getOrPut(key) { Bucket() }
            bucket.count++
            bucket.r += r; bucket.g += g; bucket.b += b
        }
        return buckets.values
            .sortedByDescending { it.count }
            .take(maxColors)
            .map { bucket ->
                val n = bucket.count.coerceAtLeast(1)
                val r = (bucket.r / n).toInt().coerceIn(0, 255)
                val g = (bucket.g / n).toInt().coerceIn(0, 255)
                val b = (bucket.b / n).toInt().coerceIn(0, 255)
                (0xFF shl 24) or (r shl 16) or (g shl 8) or b
            }
    }

    // ---------- sRGB <-> CIELAB (D65) ----------

    fun rgbToLab(r: Float, g: Float, b: Float): FloatArray {
        val lr = srgbToLinear(r.coerceIn(0f, 1f))
        val lg = srgbToLinear(g.coerceIn(0f, 1f))
        val lb = srgbToLinear(b.coerceIn(0f, 1f))
        val x = (0.4124564f * lr + 0.3575761f * lg + 0.1804375f * lb) / 0.95047f
        val y = (0.2126729f * lr + 0.7151522f * lg + 0.0721750f * lb) / 1.0f
        val z = (0.0193339f * lr + 0.1191920f * lg + 0.9503041f * lb) / 1.08883f
        val fx = labF(x)
        val fy = labF(y)
        val fz = labF(z)
        return floatArrayOf(116f * fy - 16f, 500f * (fx - fy), 200f * (fy - fz))
    }

    fun labToRgb(l: Float, a: Float, b: Float): FloatArray {
        val fy = (l + 16f) / 116f
        val fx = fy + a / 500f
        val fz = fy - b / 200f
        val x = labFInv(fx) * 0.95047f
        val y = labFInv(fy)
        val z = labFInv(fz) * 1.08883f
        val lr = 3.2404542f * x - 1.5371385f * y - 0.4985314f * z
        val lg = -0.9692660f * x + 1.8760108f * y + 0.0415560f * z
        val lb = 0.0556434f * x - 0.2040259f * y + 1.0572252f * z
        return floatArrayOf(linearToSrgb(lr), linearToSrgb(lg), linearToSrgb(lb))
    }

    private fun srgbToLinear(c: Float): Float =
        if (c <= 0.04045f) c / 12.92f else ((c + 0.055f) / 1.055f).pow(2.4f)

    private fun linearToSrgb(c: Float): Float {
        val v = c.coerceIn(0f, 1f)
        return if (v <= 0.0031308f) v * 12.92f else 1.055f * v.pow(1f / 2.4f) - 0.055f
    }

    private fun labF(t: Float): Float =
        if (t > 0.008856f) cbrt(t.toDouble()).toFloat() else (7.787f * t + 16f / 116f)

    private fun labFInv(t: Float): Float {
        val t3 = t * t * t
        return if (t3 > 0.008856f) t3 else (t - 16f / 116f) / 7.787f
    }

    /**
     * A real `.cube` 3D LUT of this profile, at the current intensity.
     * Size 17 keeps the file small while staying smooth for video.
     */
    fun buildCube(profile: ColorMatchProfile, intensity: Float, size: Int = 17): String {
        val safe = profile.sanitized()
        val n = size.coerceIn(2, 33)
        val sb = StringBuilder()
        sb.append("# ApexStudio Colour Match LUT\n")
        sb.append("TITLE \"").append(safe.name.replace('"', '\'').take(60)).append("\"\n")
        sb.append("LUT_3D_SIZE ").append(n).append("\n")
        sb.append("DOMAIN_MIN 0.0 0.0 0.0\n")
        sb.append("DOMAIN_MAX 1.0 1.0 1.0\n")
        val step = 1f / (n - 1)
        for (bi in 0 until n) {
            for (gi in 0 until n) {
                for (ri in 0 until n) {
                    val out = applyTransfer(
                        floatArrayOf(ri * step, gi * step, bi * step),
                        safe,
                        intensity
                    )
                    sb.append(fmt(out[0])).append(' ')
                        .append(fmt(out[1])).append(' ')
                        .append(fmt(out[2])).append('\n')
                }
            }
        }
        return sb.toString()
    }

    private fun fmt(v: Float): String {
        val clamped = v.coerceIn(0f, 1f)
        return "%.6f".format(java.util.Locale.US, clamped)
    }

    /** Small helper used by tests and the panel to describe a profile. */
    fun isNeutral(profile: ColorMatchProfile): Boolean {
        if (!profile.isUsable) return true
        for (i in 0..2) {
            if (abs(profile.referenceMean[i] - profile.sourceMean[i]) > 0.01f) return false
            if (abs(profile.referenceStd[i] - profile.sourceStd[i]) > 0.01f) return false
        }
        return true
    }
}
