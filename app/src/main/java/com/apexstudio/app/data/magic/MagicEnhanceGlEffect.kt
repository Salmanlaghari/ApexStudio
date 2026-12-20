package com.apexstudio.app.data.magic

import android.content.Context
import android.opengl.GLES20
import androidx.media3.common.VideoFrameProcessingException
import androidx.media3.common.util.GlProgram
import androidx.media3.common.util.GlUtil
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BaseGlShaderProgram
import androidx.media3.effect.GlEffect
import androidx.media3.effect.GlShaderProgram

/**
 * Hardware-accelerated GLSL ES 1.00 shader implementing Magic Studio's pixel-level
 * video enhancement pipeline inside Media3 Transformer / ExportEngine:
 *
 *  1. Edge-preserving 5-tap cross bilateral denoise (pixel-to-pixel cleaning
 *     that removes grain/compression noise while keeping sharp edges intact).
 *  2. Luminance-weighted unsharp mask sharpening + micro-contrast clarity.
 *  3. Filmic ACES-inspired HDR tone mapping (shadow lift + highlight recovery).
 *  4. Skin-safe vibrance, warmth balance, and subtle premium color grade tint.
 */
@UnstableApi
class MagicEnhanceGlEffect(
    private val configProvider: () -> MagicEnhanceConfig,
    // Preview Before/After split: 0 = full Magic frame (export),
    // otherwise pixels left of the split pass through ungraded so
    // compare is real shader output, not a Compose overlay guess.
    private val compareSplitProvider: () -> Float = { 0f }
) : GlEffect {

    constructor(config: MagicEnhanceConfig) : this({ config })

    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram {
        return MagicEnhanceShaderProgram(configProvider, compareSplitProvider, useHdr)
    }

    @UnstableApi
    private class MagicEnhanceShaderProgram(
        private val configProvider: () -> MagicEnhanceConfig,
        private val compareSplitProvider: () -> Float,
        useHdr: Boolean
    ) : BaseGlShaderProgram(useHdr, 4) {

        private val glProgram: GlProgram
        private var texelW = 1f / 1080f
        private var texelH = 1f / 1920f

        init {
            glProgram = try {
                GlProgram(VERTEX_SHADER, FRAGMENT_SHADER)
            } catch (e: Exception) {
                throw VideoFrameProcessingException("Failed to compile MagicEnhanceGlEffect shader", e)
            }

            glProgram.setBufferAttribute(
                "aFramePosition",
                GlUtil.getNormalizedCoordinateBounds(),
                GlUtil.HOMOGENEOUS_COORDINATE_VECTOR_SIZE
            )
            glProgram.setFloatsUniform("uTransformationMatrix", GlUtil.create4x4IdentityMatrix())
            glProgram.setFloatsUniform(
                "uTexTransformationMatrix",
                floatArrayOf(
                    0.5f, 0f, 0f, 0f,
                    0f, 0.5f, 0f, 0f,
                    0f, 0f, 1f, 0f,
                    0.5f, 0.5f, 0f, 1f
                )
            )
        }

        override fun configure(inputWidth: Int, inputHeight: Int): Size {
            val w = inputWidth.coerceAtLeast(1)
            val h = inputHeight.coerceAtLeast(1)
            texelW = 1f / w.toFloat()
            texelH = 1f / h.toFloat()
            return Size(w, h)
        }

        override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
            try {
                val cfg = configProvider().sanitized()
                glProgram.use()
                glProgram.setSamplerTexIdUniform("uTexSampler", inputTexId, 0)
                glProgram.setFloatsUniform("uTexelSize", floatArrayOf(texelW, texelH))

                val sharpBoost = if (cfg.motionClarity) (cfg.sharpness + 0.14f).coerceAtMost(1f) else cfg.sharpness
                glProgram.setFloatUniform("uEnabled", if (cfg.isActive) 1f else 0f)
                val split = compareSplitProvider()
                glProgram.setFloatUniform(
                    "uCompareSplit",
                    if (split.isFinite()) split.coerceIn(0f, 0.92f) else 0f
                )
                glProgram.setFloatUniform("uHdrStrength", cfg.hdrStrength)
                glProgram.setFloatUniform("uPixelClean", cfg.pixelClean)
                glProgram.setFloatUniform("uSharpness", sharpBoost)
                glProgram.setFloatUniform("uClarity", cfg.clarity)
                glProgram.setFloatUniform("uVibrance", cfg.vibrance)
                glProgram.setFloatUniform("uShadowLift", cfg.shadowLift)
                glProgram.setFloatUniform("uHighlightRecover", cfg.highlightRecover)
                glProgram.setFloatUniform("uWarmth", cfg.warmth)
                glProgram.setFloatsUniform(
                    "uGradeTint",
                    floatArrayOf(cfg.gradeTintR, cfg.gradeTintG, cfg.gradeTintB)
                )

                glProgram.bindAttributesAndUniforms()
                GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
            } catch (e: GlUtil.GlException) {
                throw VideoFrameProcessingException(e, presentationTimeUs)
            }
        }

        override fun release() {
            try {
                glProgram.delete()
            } catch (_: Exception) {
            }
            super.release()
        }

        companion object {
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

            private val FRAGMENT_SHADER = """
                precision mediump float;
                varying vec2 vTextureCoord;
                uniform sampler2D uTexSampler;
                uniform vec2 uTexelSize;
                uniform float uEnabled;
                uniform float uHdrStrength;
                uniform float uPixelClean;
                uniform float uSharpness;
                uniform float uClarity;
                uniform float uVibrance;
                uniform float uShadowLift;
                uniform float uHighlightRecover;
                uniform float uWarmth;
                uniform vec3 uGradeTint;
                uniform float uCompareSplit;

                float luma(vec3 c) {
                    return dot(c, vec3(0.2126, 0.7152, 0.0722));
                }

                // Filmic ACES-inspired S-curve (safe on mediump, zero NaN/div0)
                vec3 filmicToneMap(vec3 x) {
                    vec3 a = x * (2.51 * x + 0.03);
                    vec3 b = x * (2.43 * x + 0.59) + 0.14;
                    return clamp(a / max(b, vec3(0.0001)), 0.0, 1.0);
                }

                void main() {
                    vec2 uv = clamp(vTextureCoord, vec2(0.0), vec2(1.0));
                    vec4 src = texture2D(uTexSampler, uv);
                    if (uEnabled < 0.5 || (uCompareSplit > 0.001 && uv.x < uCompareSplit)) {
                        gl_FragColor = src;
                        return;
                    }

                    vec3 center = clamp(src.rgb, 0.0, 1.0);

                    // 4-neighbor cross samples for pixel-to-pixel cleaning & unsharp mask
                    vec2 dx = vec2(uTexelSize.x, 0.0);
                    vec2 dy = vec2(0.0, uTexelSize.y);
                    vec3 nL = texture2D(uTexSampler, clamp(uv - dx, 0.0, 1.0)).rgb;
                    vec3 nR = texture2D(uTexSampler, clamp(uv + dx, 0.0, 1.0)).rgb;
                    vec3 nU = texture2D(uTexSampler, clamp(uv - dy, 0.0, 1.0)).rgb;
                    vec3 nD = texture2D(uTexSampler, clamp(uv + dy, 0.0, 1.0)).rgb;

                    // 1. Edge-preserving cross bilateral denoise (pixel-to-pixel clean)
                    vec3 color = center;
                    if (uPixelClean > 0.001) {
                        float invSigma = 1.0 / (0.045 + uPixelClean * 0.14);
                        float wL = exp(-length(nL - center) * invSigma);
                        float wR = exp(-length(nR - center) * invSigma);
                        float wU = exp(-length(nU - center) * invSigma);
                        float wD = exp(-length(nD - center) * invSigma);
                        float wSum = 1.0 + wL + wR + wU + wD;
                        vec3 denoised = (center + nL * wL + nR * wR + nU * wU + nD * wD) / max(wSum, 0.0001);
                        color = mix(center, denoised, clamp(uPixelClean * 0.85, 0.0, 0.85));
                    }

                    // 2. Luminance-weighted unsharp mask (HD crispness without color halos)
                    vec3 avgN = (nL + nR + nU + nD) * 0.25;
                    float cY = luma(color);
                    float nY = luma(avgN);
                    float detail = (cY - nY);
                    float sharpAmt = uSharpness * 1.45;
                    float clarityAmt = uClarity * 0.55;
                    float edgeBoost = detail * (sharpAmt + clarityAmt);
                    color = clamp(color + vec3(edgeBoost), 0.0, 1.0);

                    // 3. Shadow lift & highlight recovery
                    float y = luma(color);
                    float shadowMask = pow(clamp(1.0 - y, 0.0, 1.0), 2.1);
                    float hiMask = pow(clamp(y, 0.0, 1.0), 2.0);
                    color += shadowMask * uShadowLift * 0.24;
                    color -= hiMask * uHighlightRecover * 0.18;
                    color = clamp(color, 0.0, 1.0);

                    // 4. Filmic HDR dynamic range punch
                    if (uHdrStrength > 0.001) {
                        vec3 exposed = clamp(color * (1.0 + uHdrStrength * 0.28), 0.0, 2.0);
                        vec3 mapped = filmicToneMap(exposed);
                        // Midtone micro-contrast lift
                        vec3 contrasted = clamp((mapped - 0.5) * (1.0 + uClarity * 0.24) + 0.5, 0.0, 1.0);
                        color = mix(color, contrasted, uHdrStrength * 0.85);
                    }

                    // 5. Warmth & premium color grade tint
                    color.r += uWarmth * 0.06;
                    color.b -= uWarmth * 0.06;
                    color *= uGradeTint;
                    color = clamp(color, 0.0, 1.0);

                    // 6. Skin-safe vibrance (boosts muted colors more than already saturated tones)
                    if (uVibrance > 0.001) {
                        float mx = max(color.r, max(color.g, color.b));
                        float mn = min(color.r, min(color.g, color.b));
                        float sat = mx - mn;
                        float lum = luma(color);
                        float vibScale = uVibrance * (1.0 - clamp(sat * 1.4, 0.0, 1.0)) * 0.65;
                        color = clamp(mix(vec3(lum), color, 1.0 + vibScale), 0.0, 1.0);
                    }

                    gl_FragColor = vec4(clamp(color, 0.0, 1.0), src.a);
                }
            """.trimIndent()
        }
    }
}
