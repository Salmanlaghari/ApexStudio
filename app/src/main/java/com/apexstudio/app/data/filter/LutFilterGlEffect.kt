package com.apexstudio.app.data.filter

import android.content.Context
import android.graphics.Bitmap
import android.opengl.GLES20
import android.opengl.GLUtils
import android.util.Log
import androidx.media3.common.VideoFrameProcessingException
import androidx.media3.common.util.GlProgram
import androidx.media3.common.util.GlUtil
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BaseGlShaderProgram
import androidx.media3.effect.GlEffect
import androidx.media3.effect.GlShaderProgram
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

/**
 * Real-time 3D LUT colour filter wired into the Media3 GL pipeline.
 *
 * The 3D LUT (a `.cube` file in `assets/luts/`) is reshaped into a
 * 2D `(size*size) x size` strip and uploaded as a single 2D texture
 * — the same trick `GPUImageLookupFilter` uses. This keeps the shader
 * GLSL ES 2.0 (sampler2D) and works on every device the app supports
 * (minSdk 26) without needing an OpenGL ES 3.0 context.
 *
 * The fragment shader maps each frame through the LUT and mixes the
 * result with the original using an `intensity` uniform so the
 * user's slider gives a smooth 0..100% cross-fade.
 *
 * Used both by ExoPlayer preview (`player.setVideoEffects(...)`) and
 * the hardware-accelerated Media3 Transformer export path.
 */
@UnstableApi
class LutFilterGlEffect(
    private val context: Context,
    private val preset: FilterPreset?,
    private val intensity: Float = 1f,
    private val intensityProvider: (() -> Float)? = null,
    private val preloaded: LutTexture? = null,
    /** Per-rendered-frame intensity source for project/export keyframe sampling. */
    private val presentationTimeIntensityProvider: ((Long) -> Float)? = null,
    /** Half-apply mask (live provider wins over the static value). */
    private val split: SplitApply = SplitApply.FULL,
    private val splitProvider: (() -> SplitApply)? = null
) : GlEffect {

    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram {
        return LutShaderProgram(context, preset, intensity.coerceIn(0f, 1f), intensityProvider, preloaded, presentationTimeIntensityProvider, useHdr, split, splitProvider)
    }

    @UnstableApi
    private class LutShaderProgram(
        context: Context,
        preset: FilterPreset?,
        private val intensity: Float,
        private val intensityProvider: (() -> Float)?,
        preloaded: LutTexture?,
        private val presentationTimeIntensityProvider: ((Long) -> Float)?,
        useHdr: Boolean,
        private val split: SplitApply = SplitApply.FULL,
        private val splitProvider: (() -> SplitApply)? = null
    ) : BaseGlShaderProgram(useHdr, TEXTURE_POOL_CAPACITY) {

        private val glProgram: GlProgram
        private val lutTexId: IntArray = intArrayOf(0)
        private var lutSize: Int = 0

        init {
            glProgram = try {
                GlProgram(VERTEX_SHADER, FRAGMENT_SHADER)
            } catch (e: Exception) {
                throw VideoFrameProcessingException("Failed to compile LUT shader", e)
            }

            glProgram.setBufferAttribute(
                "aFramePosition",
                GlUtil.getNormalizedCoordinateBounds(),
                GlUtil.HOMOGENEOUS_COORDINATE_VECTOR_SIZE
            )

            // uTransformationMatrix: pass-through NDC positions [-1,1]
            val identity = GlUtil.create4x4IdentityMatrix()
            glProgram.setFloatsUniform("uTransformationMatrix", identity)

            // uTexTransformationMatrix: map NDC [-1,1] → UV [0,1]
            // Without this, vTextureCoord is in [-1,1] which causes
            // CLAMP_TO_EDGE to repeat edge pixels across 3/4 of the
            // frame — the exact corruption pattern (colored stripes +
            // partial video in upper-right) seen in the preview.
            val texMatrix = floatArrayOf(
                0.5f, 0f, 0f, 0f,   // col0: x' = 0.5*x
                0f, 0.5f, 0f, 0f,   // col1: y' = 0.5*y
                0f, 0f, 1f, 0f,     // col2: z' = z
                0.5f, 0.5f, 0f, 1f  // col3: +0.5 bias for x,y
            )
            glProgram.setFloatsUniform("uTexTransformationMatrix", texMatrix)
            glProgram.setFloatUniform("uIntensity", intensity)

            if (preloaded != null) {
                // Hot path: caller already parsed + packed the LUT on
                // Dispatchers.Default (see LutBitmapCache). Only the GL
                // texture upload runs here.
                uploadStrip(preloaded.pixels, preloaded.width, preloaded.height, preloaded.size)
            } else if (preset != null) {
                uploadLut(context, preset)
            } else {
                // No preset selected: upload a 1x1 identity LUT so the
                // shader still has a valid texture bound.
                uploadIdentityLut()
            }
        }

        private fun uploadLut(context: Context, preset: FilterPreset) {
            val lut = loadLut(context, preset) ?: run {
                // Never throw here: this runs inside GL shader-program
                // construction, so an exception crashes the whole render
                // pipeline (preview + export) over a single bad filter.
                // A missing/tampered downloaded LUT is a data problem, not
                // a fatal one — log it and fall back to the identity LUT so
                // the frame passes through ungraded. (Fix-forward for
                // PR #231, Kilo CRITICAL 1: the previous code threw
                // IllegalStateException for downloaded LUTs.)
                if (preset.asset.startsWith(DownloadedLutFilterRepository.ASSET_PREFIX)) {
                    Log.e(TAG, "Downloaded LUT ${preset.name} (${preset.id}) is missing or failed integrity validation; using identity LUT. Reinstall its filter pack.")
                } else {
                    Log.w(TAG, "No LUT data for ${preset.id}; using identity")
                }
                uploadIdentityLut()
                return
            }
            val packed = LutBitmapCache.packLut(lut) ?: run {
                Log.w(TAG, "LUT ${preset.id} is not a valid cube; using identity")
                uploadIdentityLut()
                return
            }
            uploadStrip(packed.pixels, packed.width, packed.height, packed.size)
        }

        private fun uploadIdentityLut() {
            val size = 2
            val width = size * size
            val height = size
            val pixels = IntArray(width * height)
            var i = 0
            for (b in 0 until size) {
                for (g in 0 until size) {
                    for (r in 0 until size) {
                        val v = ((i / 3) * 255) / (size - 1)
                        pixels[(r) * width + (b * size + g)] =
                            0xFF000000.toInt() or (v shl 16) or (v shl 8) or v
                        i += 3
                    }
                }
            }
            uploadStrip(pixels, width, height, size)
        }

        private fun uploadStrip(pixels: IntArray, width: Int, height: Int, size: Int) {
            val tex = IntArray(1)
            GLES20.glGenTextures(1, tex, 0)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tex[0])
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
            // Upload through a Bitmap (via GLUtils) rather than packing
            // the IntArray into a ByteBuffer manually: putInt on a
            // little-endian native buffer writes bytes as B,G,R,A, so a
            // raw glTexImage2D would swap every channel (red↔blue) in
            // the LUT and silently distort every filter's colours.
            // Bitmap.createBitmap + GLUtils.texImage2D keeps the ARGB
            // channel order correct on every platform.
            val bitmap = Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
            try {
                GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bitmap, 0)
            } finally {
                bitmap.recycle()
            }
            GlUtil.checkGlError()
            lutTexId[0] = tex[0]
            lutSize = size
        }

        override fun configure(inputWidth: Int, inputHeight: Int): Size {
            return Size(inputWidth, inputHeight)
        }

        override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
            try {
                glProgram.use()
                glProgram.setSamplerTexIdUniform("uTexSampler", inputTexId, 0)
                glProgram.setSamplerTexIdUniform("uLutSampler", lutTexId[0], 1)
                glProgram.setFloatUniform("uLutSize", lutSize.toFloat())
                val currentIntensity = presentationTimeIntensityProvider?.invoke(presentationTimeUs)
                    ?.coerceIn(0f, 1f)
                    ?: intensityProvider?.invoke()?.coerceIn(0f, 1f)
                    ?: intensity
                glProgram.setFloatUniform("uIntensity", currentIntensity)
                glProgram.setSplitUniforms(splitProvider?.invoke() ?: split)
                glProgram.bindAttributesAndUniforms()
                GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
            } catch (e: GlUtil.GlException) {
                throw VideoFrameProcessingException(e, presentationTimeUs)
            }
        }

        override fun release() {
            super.release()
            if (lutTexId[0] != 0) {
                GLES20.glDeleteTextures(1, lutTexId, 0)
                lutTexId[0] = 0
            }
        }
    }

    companion object {
        private const val TAG = "LutFilterGlEffect"
        private const val TEXTURE_POOL_CAPACITY = 4

        private val VERTEX_SHADER = """
            attribute vec4 aFramePosition;
            uniform mat4 uTransformationMatrix;
            uniform mat4 uTexTransformationMatrix;
            varying vec2 vTextureCoord;
            void main() {
                gl_Position = uTransformationMatrix * aFramePosition;
                vTextureCoord = (uTexTransformationMatrix * aFramePosition).xy;
            }
        """.trimIndent()

        // 2D-strip 3D LUT lookup. The LUT texture is (size*size) wide
        // and `size` tall; for each B slice, the (g, r) plane lives at
        // y=r, x=b*size+g. We split the blue channel into floor/ceil
        // slice indices and bilinearly blend the two slices — the
        // same scheme the cyberagent GPUImage library uses.
        //
        // Note: x is divided by (size * size) (the texture width), not
        // by `size`. A previous version divided by `size`, which put
        // the sample coordinate at ~2.0 for a 17-size LUT — way past
        // the texture's right edge — and made the filter read
        // clamped-edge garbage, which is why the preview looked
        // untouched even when a filter was "applied".
        private val FRAGMENT_SHADER = """
            precision highp float;
            varying vec2 vTextureCoord;
            uniform sampler2D uTexSampler;
            uniform sampler2D uLutSampler;
            uniform float uLutSize;
            uniform float uIntensity;
            uniform float uSplitMode;
            uniform float uSplitPosition;
            uniform float uSplitFeather;
            float splitMask(vec2 uv) {
                if (uSplitMode < 0.5) return 1.0;
                float f = max(uSplitFeather, 0.001);
                if (uSplitMode < 1.5) {
                    return 1.0 - smoothstep(uSplitPosition - f, uSplitPosition + f, uv.x);
                } else if (uSplitMode < 2.5) {
                    return smoothstep(uSplitPosition - f, uSplitPosition + f, uv.x);
                } else if (uSplitMode < 3.5) {
                    return smoothstep(uSplitPosition - f, uSplitPosition + f, uv.y);
                } else {
                    return 1.0 - smoothstep(uSplitPosition - f, uSplitPosition + f, uv.y);
                }
            }
            void main() {
                vec4 color = texture2D(uTexSampler, vTextureCoord);
                // 3D LUT lookup via 2D strip texture.
                // Strip layout: width = uLutSize², height = uLutSize.
                // Blue slice b: columns [b*size .. b*size+size), row r.
                float bIdx = color.b * (uLutSize - 1.0);
                float bLow = floor(bIdx);
                float bHigh = min(bLow + 1.0, uLutSize - 1.0);
                float bT = bIdx - bLow;
                float gF = color.g * (uLutSize - 1.0);
                float rF = color.r * (uLutSize - 1.0);
                float widthF = uLutSize * uLutSize;
                // Half-pixel offset (+0.5) so we sample the center
                // of each LUT texel instead of the edge.
                float xLow  = (bLow  * uLutSize + gF + 0.5) / widthF;
                float xHigh = (bHigh * uLutSize + gF + 0.5) / widthF;
                float yCoord = (rF + 0.5) / uLutSize;
                vec3 lo = texture2D(uLutSampler, vec2(xLow, yCoord)).rgb;
                vec3 hi = texture2D(uLutSampler, vec2(xHigh, yCoord)).rgb;
                vec3 graded = mix(lo, hi, bT);
                vec3 outRgb = mix(color.rgb, graded,
                    uIntensity * splitMask(vTextureCoord));
                // Triangular dither at 1/255 breaks gradient banding
                // from the 8-bit LUT strip without visible noise.
                float dither = (fract(sin(dot(gl_FragCoord.xy,
                    vec2(12.9898, 78.233))) * 43758.5453) - 0.5) / 255.0;
                gl_FragColor = vec4(outRgb + dither, color.a);
            }
        """.trimIndent()

        private fun loadLut(context: Context, preset: FilterPreset): FloatArray? =
            LutFilterEngine(context).loadLut(preset)
    }
}

/**
 * Pre-built LUT pixel buffer ready for `GLUtils.texImage2D`. Pixel
 * layout matches the 2D-strip convention used by
 * [LutFilterGlEffect]'s fragment shader (width = size*size, height =
 * size). Constructed off the main thread by [LutBitmapCache].
 */
data class LutTexture(
    val pixels: IntArray,
    val width: Int,
    val height: Int,
    val size: Int
)

/**
 * Process-scoped cache of parsed + pixel-packed LUTs.
 *
 * Each entry holds the full ARGB pixel buffer ready for upload to a
 * 2D GL texture. Loading happens on [Dispatchers.Default] so the
 * asset read + parsing + bitmap-sized IntArray allocation never runs
 * on the Android Main thread. Repeated taps on the same preset are a
 * map hit, not a re-parse.
 */
object LutBitmapCache {
    private data class CachedLut(val fingerprint: String, val texture: LutTexture)
    private val cache = ConcurrentHashMap<String, CachedLut>()

    private fun fingerprint(preset: FilterPreset): String {
        // Downloaded and bundled LUTs live in separate cache namespaces so a
        // downloaded preset can never collide with a bundled entry. Downloaded
        // presets must carry their pinned integrity metadata: a missing hash
        // or size is encoded with explicit sentinels ("missing-sha256" / -1)
        // instead of "" / 0, which could alias a real fingerprint.
        // (Fix-forward for PR #231, Kilo WARNING 5.)
        return if (preset.asset.startsWith(DownloadedLutFilterRepository.ASSET_PREFIX)) {
            "downloaded|${preset.asset}|${preset.assetSha256?.lowercase() ?: "missing-sha256"}|${preset.assetSizeBytes ?: -1L}"
        } else {
            "bundled|${preset.asset}|${preset.assetSha256.orEmpty()}|${preset.assetSizeBytes ?: 0L}"
        }
    }

    /**
     * Return the cached [LutTexture] for [preset], loading + packing
     * it on [Dispatchers.Default] on the first call. Returns null if
     * the .cube asset is missing or malformed.
     */
    suspend fun getOrLoad(context: Context, preset: FilterPreset): LutTexture? {
        val fingerprint = fingerprint(preset)
        val downloaded = preset.asset.startsWith(DownloadedLutFilterRepository.ASSET_PREFIX)
        // Downloaded LUTs are only cacheable/loadable with their pinned
        // integrity metadata; without it there is nothing trustworthy to
        // verify the file against, so refuse instead of caching under a
        // degenerate fingerprint. (PR #231 fix-forward, Kilo WARNING 5.)
        if (downloaded && (preset.assetSha256.isNullOrBlank() || preset.assetSizeBytes == null)) {
            Log.w("LutBitmapCache", "Downloaded LUT ${preset.id} lacks pinned sha256/size metadata; refusing to load")
            return null
        }
        if (!downloaded) cache[preset.id]?.takeIf { it.fingerprint == fingerprint }?.let { return it.texture }
        return withContext(Dispatchers.Default) {
            // Re-check after dispatch: a concurrent caller may have
            // populated the cache while we were waiting for the
            // dispatcher.
            cache[preset.id]?.takeIf { it.fingerprint == fingerprint }?.let { cached ->
                if (!downloaded || DownloadedLutFilterRepository.loadVerifiedLut(context, preset) != null) {
                    return@withContext cached.texture
                }
                cache.remove(preset.id, cached)
                return@withContext null
            }
            val lut = readLutFromAssets(context, preset) ?: return@withContext null
            val packed = packLut(lut) ?: return@withContext null
            cache[preset.id] = CachedLut(fingerprint, packed)
            packed
        }
    }

    /**
     * Drop the cached entry for [preset]. Useful when the editor
     * unloads a project so a subsequent re-load doesn't see stale
     * pixels.
     */
    fun evict(presetId: String) {
        cache.remove(presetId)
    }

    fun clear() {
        cache.clear()
    }

    /**
     * Synchronous peek at the cached [LutTexture] for [presetId].
     * Returns null if the LUT hasn't been loaded yet (e.g. thumbnails
     * not generated). Used by the live preview overlay to derive a
     * real-LUT-based grade without blocking the UI thread.
     */
    fun peek(presetId: String): LutTexture? = cache[presetId]?.texture

    /**
     * Trilinear sample of a single RGB color through the LUT.
     * Returns FloatArray(r, g, b) in 0..1. Uses the same split +
     * half-texel math as the GL shader and [applyToBitmap].
     */
    fun sample(texture: LutTexture, r: Float, g: Float, b: Float): FloatArray {
        val s = texture.size
        val sMax = (s - 1).toFloat()
        val strip = texture.pixels
        val sw = texture.width // = s*s

        fun tapPixel(x: Int, y: Int): Int = strip[y * sw + x]

        val rF = r.coerceIn(0f, 1f) * sMax
        val gF = g.coerceIn(0f, 1f) * sMax
        val bIdx = b.coerceIn(0f, 1f) * sMax
        val bLow = kotlin.math.floor(bIdx).toInt().coerceIn(0, s - 1)
        val bHigh = (bLow + 1).coerceAtMost(s - 1)
        val bT = bIdx - bLow
        val yLo = rF.toInt().coerceIn(0, s - 1)
        val yHi = (yLo + 1).coerceAtMost(s - 1)
        val yT = rF - yLo
        val gLo = gF.toInt().coerceIn(0, s - 1)
        val gHi = (gLo + 1).coerceAtMost(s - 1)
        val gT = gF - gLo

        fun lerpC(c0: Int, c1: Int, t: Float): FloatArray {
            val r0 = ((c0 ushr 16) and 0xff) / 255f
            val g0 = ((c0 ushr 8) and 0xff) / 255f
            val b0 = (c0 and 0xff) / 255f
            val r1 = ((c1 ushr 16) and 0xff) / 255f
            val g1 = ((c1 ushr 8) and 0xff) / 255f
            val b1 = (c1 and 0xff) / 255f
            return floatArrayOf(
                r0 + (r1 - r0) * t,
                g0 + (g1 - g0) * t,
                b0 + (b1 - b0) * t
            )
        }

        fun tap(bOff: Int, xLo: Int, xHi: Int, yIdx: Int): FloatArray {
            val p00 = tapPixel(bOff + xLo, yIdx)
            val p01 = tapPixel(bOff + xHi, yIdx)
            val p10 = tapPixel(bOff + xLo, (yIdx + 1).coerceAtMost(s - 1))
            val p11 = tapPixel(bOff + xHi, (yIdx + 1).coerceAtMost(s - 1))
            val gBlend0 = lerpC(p00, p01, gT)
            val gBlend1 = lerpC(p10, p11, gT)
            return floatArrayOf(
                gBlend0[0] + (gBlend1[0] - gBlend0[0]) * yT,
                gBlend0[1] + (gBlend1[1] - gBlend0[1]) * yT,
                gBlend0[2] + (gBlend1[2] - gBlend0[2]) * yT
            )
        }

        val baseLo = bLow * s
        val baseHi = bHigh * s
        val lowB = tap(baseLo, gLo, gHi, yLo)
        val highB = tap(baseHi, gLo, gHi, yLo)
        return floatArrayOf(
            lowB[0] + (highB[0] - lowB[0]) * bT,
            lowB[1] + (highB[1] - lowB[1]) * bT,
            lowB[2] + (highB[2] - lowB[2]) * bT
        )
    }

    private fun readLutFromAssets(context: Context, preset: FilterPreset): FloatArray? {
        return LutFilterEngine(context).loadLut(preset)
    }

    /**
     * Generates a 3D LUT cube from a 4x5 color matrix.
     */
    fun generateLutFromMatrix(matrix: FloatArray, size: Int = 16): FloatArray {
        val total = size * size * size
        val lut = FloatArray(total * 3)
        var idx = 0
        val step = 1f / (size - 1)
        for (b in 0 until size) {
            val bVal = b * step
            for (g in 0 until size) {
                val gVal = g * step
                for (r in 0 until size) {
                    val rVal = r * step
                    val outR = (matrix[0] * rVal + matrix[1] * gVal + matrix[2] * bVal + matrix[4] / 255f).coerceIn(0f, 1f)
                    val outG = (matrix[5] * rVal + matrix[6] * gVal + matrix[7] * bVal + matrix[9] / 255f).coerceIn(0f, 1f)
                    val outB = (matrix[10] * rVal + matrix[11] * gVal + matrix[12] * bVal + matrix[14] / 255f).coerceIn(0f, 1f)
                    lut[idx++] = outR
                    lut[idx++] = outG
                    lut[idx++] = outB
                }
            }
        }
        return lut
    }

    /**
     * Pack a flat float[size³·3] LUT into the 2D-strip IntArray
     * layout the shader expects (width = size², height = size).
     * Pure CPU — safe to call off the GL thread.
     */
    fun packLut(lut: FloatArray): LutTexture? {
        val entries = lut.size / 3
        val size = Math.cbrt(entries.toDouble()).toInt()
        if (size * size * size != entries) return null
        val width = size * size
        val height = size
        val pixels = IntArray(width * height)
        var idx = 0
        for (b in 0 until size) {
            for (g in 0 until size) {
                for (r in 0 until size) {
                    // Round, don't truncate: truncation biases every
                    // texel dark and steps gradients (banding).
                    val rr = kotlin.math.round(lut[idx].coerceIn(0f, 1f) * 255f).toInt()
                    val gg = kotlin.math.round(lut[idx + 1].coerceIn(0f, 1f) * 255f).toInt()
                    val bb = kotlin.math.round(lut[idx + 2].coerceIn(0f, 1f) * 255f).toInt()
                    val x = b * size + g
                    val y = r
                    pixels[y * width + x] = 0xFF000000.toInt() or (rr shl 16) or (gg shl 8) or bb
                    idx += 3
                }
            }
        }
        return LutTexture(pixels, width, height, size)
    }

    /**
     * Apply [texture] (a 2D-strip packed LUT, see [packLut]) to every
     * pixel of [source] using trilinear interpolation, cross-faded
     * with the original pixel by [intensity] (0..1, 1 = full LUT).
     *
     * Mirrors the math in [LutFilterGlEffect]'s fragment shader so
     * the CPU-rendered thumbnail matches the GPU-rendered preview.
     * Returns a new bitmap; [source] is left untouched.
     *
     * Pure CPU — safe to call off the GL thread, intended to be
     * invoked from a `Dispatchers.Default` coroutine in the filter
     * thumbnail generator.
     */
    fun applyToBitmap(source: Bitmap, texture: LutTexture, intensity: Float): Bitmap {
        val w = source.width
        val h = source.height
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val srcPixels = IntArray(w * h)
        source.getPixels(srcPixels, 0, w, 0, 0, w, h)
        val dstPixels = IntArray(w * h)
        val s = texture.size
        val sMax = (s - 1).toFloat()
        val alpha = intensity.coerceIn(0f, 1f)
        val strip = texture.pixels
        val sw = texture.width // = s*s
        for (i in srcPixels.indices) {
            val c = srcPixels[i]
            val a = (c ushr 24) and 0xff
            val rr0 = (c ushr 16) and 0xff
            val gg0 = (c ushr 8) and 0xff
            val bb0 = c and 0xff
            // Sample the LUT with the same split + half-texel math the
            // GL shader uses (see LutFilterGlEffect.FRAGMENT_SHADER).
            val rF = rr0 / 255f * sMax
            val gF = gg0 / 255f * sMax
            val bIdx = bb0 / 255f * sMax
            val bLow = kotlin.math.floor(bIdx).toInt().coerceIn(0, s - 1)
            val bHigh = (bLow + 1).coerceAtMost(s - 1)
            val bT = bIdx - bLow
            // Strip layout: width = s*s, height = s. For B slice b,
            // columns [b*s .. b*s+s) hold G, rows hold R.
            val yLo = rF.toInt().coerceIn(0, s - 1)
            val yHi = (yLo + 1).coerceAtMost(s - 1)
            val yT = rF - yLo
            val gLo = gF.toInt().coerceIn(0, s - 1)
            val gHi = (gLo + 1).coerceAtMost(s - 1)
            val gT = gF - gLo
            // Four taps along G+R, on each of two B slices.
            val baseLo = bLow * s
            val baseHi = bHigh * s
            fun tap(bOff: Int, xLo: Int, xHi: Int, yIdx: Int): Int {
                // Linear blend along G, then along R.
                val p00 = strip[yIdx * sw + (bOff + xLo)]
                val p01 = strip[yIdx * sw + (bOff + xHi)]
                val p10 = strip[(yIdx + 1).coerceAtMost(s - 1) * sw + (bOff + xLo)]
                val p11 = strip[(yIdx + 1).coerceAtMost(s - 1) * sw + (bOff + xHi)]
                val gBlend0 = lerpArgb(p00, p01, gT)
                val gBlend1 = lerpArgb(p10, p11, gT)
                return lerpArgb(gBlend0, gBlend1, yT)
            }
            val lowB = tap(baseLo, gLo, gHi, yLo)
            val highB = tap(baseHi, gLo, gHi, yLo)
            val graded = lerpArgb(lowB, highB, bT)
            // Cross-fade with the original at the requested intensity.
            val r = lerpByte(rr0, (graded ushr 16) and 0xff, alpha)
            val g = lerpByte(gg0, (graded ushr 8) and 0xff, alpha)
            val b = lerpByte(bb0, graded and 0xff, alpha)
            dstPixels[i] = (a shl 24) or (r shl 16) or (g shl 8) or b
        }
        out.setPixels(dstPixels, 0, w, 0, 0, w, h)
        return out
    }

    private fun lerpArgb(c0: Int, c1: Int, t: Float): Int {
        val a0 = (c0 ushr 24) and 0xff
        val r0 = (c0 ushr 16) and 0xff
        val g0 = (c0 ushr 8) and 0xff
        val b0 = c0 and 0xff
        val a1 = (c1 ushr 24) and 0xff
        val r1 = (c1 ushr 16) and 0xff
        val g1 = (c1 ushr 8) and 0xff
        val b1 = c1 and 0xff
        val a = lerpByte(a0, a1, t)
        val r = lerpByte(r0, r1, t)
        val g = lerpByte(g0, g1, t)
        val bl = lerpByte(b0, b1, t)
        return (a shl 24) or (r shl 16) or (g shl 8) or bl
    }

    private fun lerpByte(v0: Int, v1: Int, t: Float): Int {
        return (v0 + (v1 - v0) * t).toInt().coerceIn(0, 255)
    }
}
