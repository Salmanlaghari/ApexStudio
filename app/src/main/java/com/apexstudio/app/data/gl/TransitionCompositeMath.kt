package com.apexstudio.app.data.gl

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * CPU replica of the builtin branch of [PackedTransitionGlEffect]'s fragment
 * shader, operating on packed ARGB pixel arrays instead of textures.
 *
 * The transition picker uses this to render a real preview of a clip boundary:
 * the outgoing clip's frame and the incoming clip's frame are composited with
 * the same math (same `uType` branch indices, see
 * [PackedTransitionGlEffect.builtinTypeIndex]) the export shader runs, so what
 * the user sees is what the export produces for every builtin transition.
 *
 * Coordinates follow GLSL texture space: u grows right, v grows UP from the
 * bottom row. Pixel arrays are stored top-row-first like Android bitmaps, so
 * sampling flips v.
 *
 * The only intentional deviation is the blur branches (types 2 and 14): the
 * shader applies a 5x5 tap blur whose radius follows sin(pi * p); here the
 * caller supplies pre-blurred pixel arrays and the blend between sharp and
 * blurred follows the same sin(pi * p) envelope. The crossfade weights are
 * unchanged, so the result is visually equivalent.
 */
internal object TransitionCompositeMath {

    private const val CHANNELS = 4

    /**
     * Composites [aPixels] (outgoing frame) and [bPixels] (incoming frame),
     * both [width] x [height] packed ARGB, at [progress] in [0, 1] using the
     * builtin shader branch [typeIndex]. [aspectRatio] is width / height of a
     * single frame (the shader's `uRatio`). [aBlurPixels]/[bBlurPixels] are
     * only consulted by the blur branches (2 and 14).
     */
    fun composite(
        aPixels: IntArray,
        bPixels: IntArray,
        width: Int,
        height: Int,
        typeIndex: Int,
        progress: Float,
        aspectRatio: Float,
        aBlurPixels: IntArray? = null,
        bBlurPixels: IntArray? = null,
        /** 1 = full effect, 0 = outgoing frame only (same as the GL uIntensity). */
        intensity: Float = 1f,
    ): IntArray {
        require(width > 0 && height > 0) { "Frame must have positive dimensions" }
        require(aPixels.size == width * height) { "Outgoing frame size mismatch" }
        require(bPixels.size == width * height) { "Incoming frame size mismatch" }
        val out = IntArray(width * height)
        val p = progress.coerceIn(0f, 1f)
        // Scratch: [0..3] = outgoing RGBA, [4..7] = incoming RGBA (0..255).
        val scratch = FloatArray(CHANNELS * 2)
        for (row in 0 until height) {
            val v = 1f - (row + 0.5f) / height
            for (col in 0 until width) {
                val u = (col + 0.5f) / width
                shade(
                    aPixels, bPixels, aBlurPixels, bBlurPixels,
                    width, height, u, v, typeIndex, p, aspectRatio, scratch,
                )
                val blended = pack(scratch[0], scratch[1], scratch[2])
                val strength = intensity.coerceIn(0f, 1f)
                out[row * width + col] = if (strength == 1f) {
                    blended
                } else {
                    mixArgb(aPixels[row * width + col], blended, strength)
                }
            }
        }
        return out
    }

    /** Separable box blur over packed ARGB pixels; used for the blur branches. */
    fun boxBlur(pixels: IntArray, width: Int, height: Int, radius: Int): IntArray {
        require(pixels.size == width * height) { "Frame size mismatch" }
        if (radius <= 0) return pixels.copyOf()
        val horizontal = blurPass(pixels, width, height, radius, horizontal = true)
        return blurPass(horizontal, width, height, radius, horizontal = false)
    }

    private fun blurPass(
        src: IntArray,
        width: Int,
        height: Int,
        radius: Int,
        horizontal: Boolean,
    ): IntArray {
        val out = IntArray(src.size)
        val count = radius * 2 + 1
        for (y in 0 until height) {
            for (x in 0 until width) {
                var r = 0
                var g = 0
                var b = 0
                for (k in -radius..radius) {
                    val sx = if (horizontal) (x + k).coerceIn(0, width - 1) else x
                    val sy = if (horizontal) y else (y + k).coerceIn(0, height - 1)
                    val px = src[sy * width + sx]
                    r += (px shr 16) and 0xFF
                    g += (px shr 8) and 0xFF
                    b += px and 0xFF
                }
                out[y * width + x] = pack(
                    r.toFloat() / count, g.toFloat() / count, b.toFloat() / count,
                )
            }
        }
        return out
    }

    private fun shade(
        aPixels: IntArray,
        bPixels: IntArray,
        aBlurPixels: IntArray?,
        bBlurPixels: IntArray?,
        width: Int,
        height: Int,
        u: Float,
        v: Float,
        typeIndex: Int,
        p: Float,
        aspectRatio: Float,
        scratch: FloatArray,
    ) {
        // Default sampling: both frames at this pixel (shader's a and b).
        sample(aPixels, width, height, u, v, scratch, 0)
        sample(bPixels, width, height, u, v, scratch, CHANNELS)
        when (typeIndex) {
            0 -> mixInto(scratch, p)
            1, 7, 8, 9 -> {
                val axis = if (typeIndex == 1 || typeIndex == 7) u else v
                val directed = if (typeIndex == 7 || typeIndex == 9) 1f - axis else axis
                val edge = p * 1.12f - 0.06f
                val reveal = smoothstep(edge - 0.04f, edge + 0.04f, 1f - directed)
                mixInto(scratch, reveal)
            }
            2, 14 -> {
                val blurMix = sin(p * PI.toFloat())
                if (aBlurPixels != null) {
                    sample(aBlurPixels, width, height, u, v, scratch, 0)
                    blendSample(scratch, 0, aPixels, width, height, u, v, blurMix)
                }
                if (bBlurPixels != null) {
                    sample(bBlurPixels, width, height, u, v, scratch, CHANNELS)
                    blendSample(scratch, CHANNELS, bPixels, width, height, u, v, blurMix)
                }
                mixInto(scratch, smoothstep(0.25f, 0.75f, p))
            }
            3, 11, 12 -> {
                val offsetX: Float
                val offsetY: Float
                val uvBX: Float
                val uvBY: Float
                val useA: Boolean
                if (typeIndex == 12) {
                    offsetX = 0f
                    offsetY = p
                    uvBX = u
                    uvBY = v - (1f - p)
                    useA = v < 1f - p
                } else {
                    val dir = if (typeIndex == 11) 1f else -1f
                    offsetX = dir * p
                    offsetY = 0f
                    uvBX = u - dir * (1f - p)
                    uvBY = v
                    useA = if (typeIndex == 11) u > p else u < 1f - p
                }
                if (useA) {
                    sample(aPixels, width, height, u - offsetX, v - offsetY, scratch, 0)
                    copySample(scratch, 0)
                } else {
                    sample(bPixels, width, height, uvBX, uvBY, scratch, 0)
                }
            }
            4 -> {
                val slice = floor(v * 24f)
                val rnd = hash21(slice, floor(p * 15f))
                val displacement = (rnd - 0.5f) * 0.15f * sin(p * PI.toFloat())
                val gu = u + displacement
                sample(aPixels, width, height, gu, v, scratch, 0)
                sample(bPixels, width, height, gu, v, scratch, CHANNELS)
                mixInto(scratch, p)
                if (abs(displacement) > 0.03f) {
                    // Chromatic fringe on the red/blue channels, as in the shader.
                    val rA = channel(aPixels, width, height, gu + 0.01f, v, 0)
                    val rB = channel(bPixels, width, height, gu + 0.01f, v, 0)
                    val bA = channel(aPixels, width, height, gu - 0.01f, v, 2)
                    val bB = channel(bPixels, width, height, gu - 0.01f, v, 2)
                    scratch[0] = rA + (rB - rA) * p
                    scratch[2] = bA + (bB - bA) * p
                }
            }
            5, 6 -> {
                val flash = if (typeIndex == 5) 0f else 255f
                if (p < 0.5f) {
                    val t = p * 2f
                    for (c in 0 until 3) scratch[c] += (flash - scratch[c]) * t
                } else {
                    val t = (p - 0.5f) * 2f
                    for (c in 0 until 3) scratch[c] = flash + (scratch[CHANNELS + c] - flash) * t
                }
            }
            10 -> {
                val dx = u - 0.5f
                val dy = v - 0.5f
                var angle = atan2(dy, dx).toDouble() + 2.0 * PI
                angle %= 2.0 * PI
                if (angle / (2.0 * PI) <= p) copySample(scratch, CHANNELS)
            }
            13 -> {
                mixInto(scratch, p)
                val flare = sin(p * PI.toFloat()) * 0.85f
                scratch[0] += 255f * flare
                scratch[1] += 191.25f * flare
                scratch[2] += 102f * flare
            }
            15 -> {
                val openAmt = smoothstep(0f, 1f, p)
                val bScale = 1.3f + (1.0f - 1.3f) * openAmt
                sample(
                    bPixels, width, height,
                    (u - 0.5f) / bScale + 0.5f, (v - 0.5f) / bScale + 0.5f,
                    scratch, 0,
                )
                val aScale = maxOf(1f - openAmt * 0.94f, 0.02f)
                val halfSize = 0.5f * aScale
                val inside = abs(u - 0.5f) <= halfSize && abs(v - 0.5f) <= halfSize
                if (inside) {
                    sample(
                        aPixels, width, height,
                        (u - 0.5f) / aScale + 0.5f, (v - 0.5f) / aScale + 0.5f,
                        scratch, CHANNELS,
                    )
                    val darken = 1f + (0.55f - 1f) * openAmt
                    for (c in 0 until 3) scratch[CHANNELS + c] *= darken
                    val t = 1f - smoothstep(0.9f, 1.0f, openAmt)
                    for (c in 0 until 3) {
                        scratch[c] += (scratch[CHANNELS + c] - scratch[c]) * t
                    }
                }
            }
            16 -> {
                val cells = 140f + (10f - 140f) * sin(p * PI.toFloat())
                val gridX = cells
                val gridY = cells / maxOf(aspectRatio, 0.1f)
                val pu = (floor(u * gridX) + 0.5f) / gridX
                val pv = (floor(v * gridY) + 0.5f) / gridY
                sample(aPixels, width, height, pu, pv, scratch, 0)
                sample(bPixels, width, height, pu, pv, scratch, CHANNELS)
                mixInto(scratch, smoothstep(0.35f, 0.65f, p))
            }
            17 -> {
                val c = sin(p * PI.toFloat())
                val bow = c * 0.16f * (v - 0.5f) * 2f
                sample(aPixels, width, height, u + bow * (1f - p) + p * 0.85f, v, scratch, 0)
                sample(bPixels, width, height, u - bow * p - (1f - p) * 0.85f, v, scratch, CHANNELS)
                mixInto(scratch, smoothstep(0.15f, 0.85f, p))
            }
            18 -> {
                val echo = sin(p * PI.toFloat())
                val ox = echo * 0.032f
                val oy = -echo * 0.012f
                val echoW = 0.38f * echo
                blendSample(scratch, 0, aPixels, width, height, u - ox, v - oy, 1f - echoW)
                blendSample(scratch, CHANNELS, bPixels, width, height, u + ox, v + oy, 1f - echoW)
                mixInto(scratch, smoothstep(0.1f, 0.9f, p))
            }
            19 -> {
                val d = abs(u - 0.5f) + abs(v - 0.5f)
                val softness = 0.04f
                val radius = p * (1f + softness * 2f) - softness
                val mask = smoothstep(radius - softness, radius + softness, d)
                // mix(b, a, mask)
                mixInto(scratch, 1f - mask)
            }
            else -> mixInto(scratch, p)
        }
    }

    /** result = mix(outgoing, incoming, t) written back into the outgoing slot. */
    private fun mixInto(scratch: FloatArray, t: Float) {
        for (c in 0 until 3) {
            scratch[c] += (scratch[CHANNELS + c] - scratch[c]) * t
        }
    }

    private fun copySample(scratch: FloatArray, fromOffset: Int) {
        for (c in 0 until 3) scratch[c] = scratch[fromOffset + c]
    }

    /** Blends the sample currently in the slot toward a fresh sample of [pixels]. */
    private fun blendSample(
        scratch: FloatArray,
        offset: Int,
        pixels: IntArray,
        width: Int,
        height: Int,
        u: Float,
        v: Float,
        keepCurrent: Float,
    ) {
        val before = FloatArray(3) { scratch[offset + it] }
        sample(pixels, width, height, u, v, scratch, offset)
        for (c in 0 until 3) {
            scratch[offset + c] = before[c] + (scratch[offset + c] - before[c]) * (1f - keepCurrent)
        }
    }

    /** Bilinear sample of [pixels] at GL uv ([u], [v]); writes RGB into [out] at [offset]. */
    private fun sample(
        pixels: IntArray,
        width: Int,
        height: Int,
        u: Float,
        v: Float,
        out: FloatArray,
        offset: Int,
    ) {
        val cu = u.coerceIn(0f, 1f)
        val cv = v.coerceIn(0f, 1f)
        val fx = (cu * width - 0.5f).coerceIn(0f, (width - 1).toFloat())
        val fy = ((1f - cv) * height - 0.5f).coerceIn(0f, (height - 1).toFloat())
        val x0 = floor(fx).toInt()
        val y0 = floor(fy).toInt()
        val x1 = minOf(x0 + 1, width - 1)
        val y1 = minOf(y0 + 1, height - 1)
        val tx = fx - x0
        val ty = fy - y0
        for (c in 0 until 3) {
            val shift = 16 - c * 8
            val top = lerp(
                ((pixels[y0 * width + x0] shr shift) and 0xFF).toFloat(),
                ((pixels[y0 * width + x1] shr shift) and 0xFF).toFloat(),
                tx,
            )
            val bottom = lerp(
                ((pixels[y1 * width + x0] shr shift) and 0xFF).toFloat(),
                ((pixels[y1 * width + x1] shr shift) and 0xFF).toFloat(),
                tx,
            )
            out[offset + c] = lerp(top, bottom, ty)
        }
    }

    private fun channel(
        pixels: IntArray,
        width: Int,
        height: Int,
        u: Float,
        v: Float,
        channelIndex: Int,
    ): Float {
        val tmp = FloatArray(3)
        sample(pixels, width, height, u, v, tmp, 0)
        return tmp[channelIndex]
    }

    private fun hash21(x: Float, y: Float): Float {
        var px = fract(x * 123.34f)
        var py = fract(y * 456.21f)
        val dot = px * (px + 45.32f) + py * (py + 45.32f)
        px += dot
        py += dot
        return fract(px * py)
    }

    private fun fract(value: Float): Float = value - floor(value)

    private fun smoothstep(edge0: Float, edge1: Float, x: Float): Float {
        val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    private fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t

    private fun mixArgb(outgoing: Int, incoming: Int, t: Float): Int {
        val s = t.coerceIn(0f, 1f)
        val r = lerp((outgoing shr 16 and 0xFF).toFloat(), (incoming shr 16 and 0xFF).toFloat(), s)
        val g = lerp((outgoing shr 8 and 0xFF).toFloat(), (incoming shr 8 and 0xFF).toFloat(), s)
        val b = lerp((outgoing and 0xFF).toFloat(), (incoming and 0xFF).toFloat(), s)
        return pack(r, g, b)
    }

    private fun pack(r: Float, g: Float, b: Float): Int {
        val ri = r.coerceIn(0f, 255f).roundToInt()
        val gi = g.coerceIn(0f, 255f).roundToInt()
        val bi = b.coerceIn(0f, 255f).roundToInt()
        return (0xFF shl 24) or (ri shl 16) or (gi shl 8) or bi
    }
}
