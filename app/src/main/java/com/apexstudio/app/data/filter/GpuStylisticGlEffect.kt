package com.apexstudio.app.data.filter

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
import com.apexstudio.app.domain.model.StylisticEffectType

/**
 * Media3 export renderer for the GPU stylistic effects + gamma that
 * the editor preview applies through GPUImage
 * ([GpuVideoFilterEngine.buildStylisticFilter]).
 *
 * Prince, 16 Dec: export stopped with "This GPU filter edit is not
 * supported for export" — every stylistic kind except
 * vignette/sepia/sharpen, any gamma, and any non-one-tap colour
 * profile blocked the whole export. This shader renders every
 * [StylisticEffectType] kind (same parameters the preview passes to
 * GPUImage) plus gamma, so preview = export and no filter blocks
 * export. Multi-pass GPUImage kinds (kuwahara, smooth toon, blur)
 * use single-pass approximations with the same visual character.
 */
@UnstableApi
class GpuStylisticGlEffect(
    private val config: GpuFilterConfig,
    // Live uniform providers for the PREVIEW chain: when supplied, the
    // shader reads intensity/param/gamma per frame from these instead of
    // the construction-time config, so slider drags update uniforms
    // without reinstalling the whole GL chain. Export passes none and
    // keeps the immutable config snapshot behaviour.
    private val intensityProvider: (() -> Float)? = null,
    private val paramProvider: (() -> Float)? = null,
    private val gammaProvider: (() -> Float)? = null
) : GlEffect {

    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram =
        // ShaderProgram is a nested (non-inner) class, so the live
        // providers are passed through explicitly.
        ShaderProgram(config, useHdr, intensityProvider, paramProvider, gammaProvider)

    companion object {
        /** True when [config] needs this stage (stylistic kind or gamma). */
        fun isNeeded(config: GpuFilterConfig): Boolean =
            (config.stylisticEffect != StylisticEffectType.NONE &&
                config.stylisticIntensity > 0f) || config.gamma != 1f

        /**
         * Kinds whose look is ALREADY baked into the shared adjustments
         * mapping ([com.apexstudio.app.domain.model.toVideoAdjustments] /
         * toProjectExportAdjustments fold their intensity into vignette /
         * temperature / tint / saturation / sharpness). Rendering the full
         * stylistic shader for them as well double-applied the effect at
         * export while preview applied it once.
         */
        val BAKED_INTO_ADJUSTMENT_KINDS: Set<StylisticEffectType> = setOf(
            StylisticEffectType.VIGNETTE,
            StylisticEffectType.SEPIA,
            StylisticEffectType.SHARPEN
        )

        /**
         * The config this stage should actually render, or null when the
         * stage is not needed. Baked kinds are reduced to gamma-only (their
         * look already rides the adjustments stage); every other kind and
         * gamma pass through unchanged. Preview and export share this, so
         * both apply each effect exactly once.
         */
        fun effectiveConfig(config: GpuFilterConfig): GpuFilterConfig? {
            val effective = if (config.stylisticEffect in BAKED_INTO_ADJUSTMENT_KINDS) {
                config.copy(stylisticEffect = StylisticEffectType.NONE)
            } else {
                config
            }
            return effective.takeIf { isNeeded(it) }
        }

        /** Every stylistic kind the preview offers is export-rendered. */
        val SUPPORTED_KINDS: Set<StylisticEffectType> =
            StylisticEffectType.entries.toSet()
    }

    @UnstableApi
    private class ShaderProgram(
        private val config: GpuFilterConfig,
        useHdr: Boolean,
        private val intensityProvider: (() -> Float)? = null,
        private val paramProvider: (() -> Float)? = null,
        private val gammaProvider: (() -> Float)? = null
    ) : BaseGlShaderProgram(useHdr, 4) {

        private val glProgram: GlProgram
        private var inputWidth = 1
        private var inputHeight = 1

        init {
            glProgram = try {
                GlProgram(VERTEX_SHADER, FRAGMENT_SHADER)
            } catch (e: Exception) {
                throw VideoFrameProcessingException(
                    "Failed to compile GpuStylisticGlEffect shader", e
                )
            }
            glProgram.setBufferAttribute(
                "aFramePosition",
                GlUtil.getNormalizedCoordinateBounds(),
                GlUtil.HOMOGENEOUS_COORDINATE_VECTOR_SIZE
            )
            val identity = GlUtil.create4x4IdentityMatrix()
            glProgram.setFloatsUniform("uTransformationMatrix", identity)
            val texMatrix = floatArrayOf(
                0.5f, 0f, 0f, 0f,
                0f, 0.5f, 0f, 0f,
                0f, 0f, 1f, 0f,
                0.5f, 0.5f, 0f, 1f
            )
            glProgram.setFloatsUniform("uTexTransformationMatrix", texMatrix)
        }

        override fun configure(inputWidth: Int, inputHeight: Int): Size {
            this.inputWidth = inputWidth.coerceAtLeast(1)
            this.inputHeight = inputHeight.coerceAtLeast(1)
            return Size(inputWidth, inputHeight)
        }

        override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
            try {
                glProgram.use()
                glProgram.setSamplerTexIdUniform("uTexSampler", inputTexId, 0)
                if (config.stylisticEffect == StylisticEffectType.NONE) {
                    glProgram.setIntUniform("uKind", 0)
                    glProgram.setFloatUniform("uIntensity", 0f)
                    glProgram.setFloatUniform("uParam", 0f)
                } else {
                    glProgram.setIntUniform("uKind", config.stylisticEffect.ordinal)
                    glProgram.setFloatUniform(
                        "uIntensity",
                        (intensityProvider?.invoke() ?: config.stylisticIntensity)
                            .coerceIn(0f, 1f)
                    )
                    glProgram.setFloatUniform(
                        "uParam",
                        (paramProvider?.invoke() ?: config.effectParam)
                            .coerceIn(0f, 1f)
                    )
                }
                glProgram.setFloatUniform(
                    "uGamma",
                    (gammaProvider?.invoke() ?: config.gamma).coerceIn(0.2f, 3f)
                )
                glProgram.setFloatsUniform(
                    "uTexelSize",
                    floatArrayOf(1f / inputWidth, 1f / inputHeight)
                )
                glProgram.bindAttributesAndUniforms()
                GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
            } catch (e: GlUtil.GlException) {
                throw VideoFrameProcessingException(e, presentationTimeUs)
            }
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

            // Kind ordinals mirror StylisticEffectType declaration order:
            // 0 NONE, 1 VIGNETTE, 2 HALFTONE, 3 TOON, 4 SMOOTH_TOON,
            // 5 SKETCH, 6 PIXELATION, 7 EMBOSS, 8 SWIRL, 9 BULGE,
            // 10 GLASS_SPHERE, 11 KUWAHARA, 12 POSTERIZE, 13 CROSSHATCH,
            // 14 SOLARIZE, 15 GAUSSIAN_BLUR, 16 SHARPEN, 17 SEPIA, 18 INVERT
            private val FRAGMENT_SHADER = """
                precision mediump float;
                varying vec2 vTextureCoord;
                uniform sampler2D uTexSampler;
                uniform int uKind;
                uniform float uIntensity;
                uniform float uParam;
                uniform float uGamma;
                uniform vec2 uTexelSize;

                float luma(vec3 c) { return dot(c, vec3(0.299, 0.587, 0.114)); }
                vec3 sampleAt(vec2 uv) { return texture2D(uTexSampler, clamp(uv, 0.001, 0.999)).rgb; }

                void main() {
                    vec2 uv = vTextureCoord;
                    vec3 src = sampleAt(uv);
                    vec3 col = src;

                    if (uKind == 1) { // VIGNETTE
                        float start = max(0.85 - uIntensity * 0.45, 0.1);
                        float end = clamp(1.5 - uIntensity * 0.5, start + 0.1, 1.0);
                        float d = distance(uv, vec2(0.5)) * 1.4142;
                        col = src * (1.0 - smoothstep(start, end, d));
                    } else if (uKind == 2) { // HALFTONE
                        float cell = 0.005 + uParam * 0.035;
                        vec2 g = fract(uv / cell) - 0.5;
                        float radius = (1.0 - luma(src)) * 0.5;
                        float dotMask = smoothstep(radius, radius - 0.08, length(g));
                        col = mix(vec3(1.0), vec3(0.0), dotMask);
                        col = mix(src, col, uIntensity);
                    } else if (uKind == 3 || uKind == 4) { // TOON / SMOOTH_TOON
                        vec3 base = src;
                        if (uKind == 4) {
                            vec2 t = uTexelSize * (1.0 + uIntensity * 2.0);
                            base = (sampleAt(uv) + sampleAt(uv + vec2(t.x, 0.0)) +
                                sampleAt(uv - vec2(t.x, 0.0)) + sampleAt(uv + vec2(0.0, t.y)) +
                                sampleAt(uv - vec2(0.0, t.y))) / 5.0;
                        }
                        float levels = 4.0 + (1.0 - uParam) * 6.0;
                        vec3 q = floor(base * levels + 0.5) / levels;
                        vec2 t = uTexelSize * 1.5;
                        float edge = abs(luma(sampleAt(uv + vec2(t.x, 0.0))) -
                            luma(sampleAt(uv - vec2(t.x, 0.0)))) +
                            abs(luma(sampleAt(uv + vec2(0.0, t.y))) -
                            luma(sampleAt(uv - vec2(0.0, t.y))));
                        float threshold = 0.2 + uParam * 0.5;
                        col = mix(q, vec3(0.0), smoothstep(threshold * 0.4, threshold, edge));
                        col = mix(src, col, max(uIntensity, 0.35));
                    } else if (uKind == 5) { // SKETCH
                        vec2 t = uTexelSize * 1.5;
                        float gx = luma(sampleAt(uv + vec2(t.x, 0.0))) -
                            luma(sampleAt(uv - vec2(t.x, 0.0)));
                        float gy = luma(sampleAt(uv + vec2(0.0, t.y))) -
                            luma(sampleAt(uv - vec2(0.0, t.y)));
                        float edge = clamp(length(vec2(gx, gy)) * 3.0, 0.0, 1.0);
                        col = vec3(1.0 - edge);
                        col = mix(src, col, max(uIntensity, 0.5));
                    } else if (uKind == 6) { // PIXELATION
                        float pixel = 4.0 + uParam * 40.0;
                        vec2 grid = vec2(pixel) * uTexelSize;
                        vec2 puv = (floor(uv / grid) + 0.5) * grid;
                        col = mix(src, sampleAt(puv), max(uIntensity, 0.5));
                    } else if (uKind == 7) { // EMBOSS
                        vec2 t = uTexelSize * 1.5;
                        float d = luma(sampleAt(uv + t)) - luma(sampleAt(uv - t));
                        col = vec3(0.5 + d * uIntensity * 2.5);
                        col = mix(src, col, max(uIntensity, 0.5));
                    } else if (uKind == 8) { // SWIRL
                        vec2 c = uv - 0.5;
                        float r = length(c);
                        float angle = (1.0 + uParam * 4.0) * max(0.0, 0.55 - r) / 0.55;
                        float s = sin(angle); float co = cos(angle);
                        vec2 ruv = vec2(co * c.x - s * c.y, s * c.x + co * c.y) + 0.5;
                        col = mix(src, sampleAt(ruv), max(uIntensity, 0.5));
                    } else if (uKind == 9) { // BULGE
                        vec2 c = uv - 0.5;
                        float r = length(c);
                        float scale = uParam * 1.2 - 0.4;
                        float factor = 1.0 - scale * max(0.0, 0.55 - r);
                        col = mix(src, sampleAt(c * factor + 0.5), max(uIntensity, 0.5));
                    } else if (uKind == 10) { // GLASS_SPHERE
                        vec2 c = (uv - 0.5) / 0.42;
                        float r2 = dot(c, c);
                        if (r2 < 1.0) {
                            float z = sqrt(1.0 - r2);
                            float refr = 1.0 + uParam * 0.65;
                            vec2 ruv = 0.5 + c * 0.42 * (2.0 - refr * z) / max(z, 0.2) * 0.5;
                            col = mix(src, sampleAt(ruv), max(uIntensity, 0.5));
                        }
                    } else if (uKind == 11) { // KUWAHARA (quadrant-mean approx)
                        float rad = 2.0 + uParam * 6.0;
                        vec2 t = uTexelSize * rad;
                        vec3 q0 = (sampleAt(uv) + sampleAt(uv + vec2(-t.x, -t.y)) +
                            sampleAt(uv + vec2(-t.x, 0.0)) + sampleAt(uv + vec2(0.0, -t.y))) / 4.0;
                        vec3 q1 = (sampleAt(uv) + sampleAt(uv + vec2(t.x, -t.y)) +
                            sampleAt(uv + vec2(t.x, 0.0)) + sampleAt(uv + vec2(0.0, -t.y))) / 4.0;
                        vec3 q2 = (sampleAt(uv) + sampleAt(uv + vec2(-t.x, t.y)) +
                            sampleAt(uv + vec2(-t.x, 0.0)) + sampleAt(uv + vec2(0.0, t.y))) / 4.0;
                        vec3 q3 = (sampleAt(uv) + sampleAt(uv + vec2(t.x, t.y)) +
                            sampleAt(uv + vec2(t.x, 0.0)) + sampleAt(uv + vec2(0.0, t.y))) / 4.0;
                        vec3 mean = (q0 + q1 + q2 + q3) / 4.0;
                        col = mix(src, mean, max(uIntensity, 0.5));
                    } else if (uKind == 12) { // POSTERIZE
                        float levels = clamp(3.0 + uParam * 8.0, 2.0, 10.0);
                        col = floor(src * levels + 0.5) / levels;
                        col = mix(src, col, max(uIntensity, 0.5));
                    } else if (uKind == 13) { // CROSSHATCH
                        float spacing = 0.015 + uParam * 0.035;
                        float lum = luma(src);
                        float hatch = 0.0;
                        if (lum < 0.85) hatch = max(hatch, step(fract((uv.x + uv.y) / spacing), 0.25));
                        if (lum < 0.6) hatch = max(hatch, step(fract((uv.x - uv.y) / spacing), 0.25));
                        if (lum < 0.35) hatch = max(hatch, step(fract(uv.x / spacing), 0.25));
                        col = mix(vec3(1.0), vec3(0.0), hatch);
                        col = mix(src, col, max(uIntensity, 0.5));
                    } else if (uKind == 14) { // SOLARIZE
                        float threshold = 0.2 + uParam * 0.6;
                        col = mix(src, 1.0 - src, step(threshold, luma(src)));
                        col = mix(src, col, max(uIntensity, 0.5));
                    } else if (uKind == 15) { // GAUSSIAN_BLUR
                        vec2 t = uTexelSize * (1.0 + uIntensity * 3.5);
                        vec3 acc = src * 4.0;
                        acc += (sampleAt(uv + vec2(t.x, 0.0)) + sampleAt(uv - vec2(t.x, 0.0)) +
                            sampleAt(uv + vec2(0.0, t.y)) + sampleAt(uv - vec2(0.0, t.y))) * 2.0;
                        acc += sampleAt(uv + t) + sampleAt(uv - t) +
                            sampleAt(uv + vec2(t.x, -t.y)) + sampleAt(uv + vec2(-t.x, t.y));
                        col = acc / 16.0;
                    } else if (uKind == 16) { // SHARPEN
                        vec2 t = uTexelSize;
                        vec3 blur = (sampleAt(uv + vec2(t.x, 0.0)) + sampleAt(uv - vec2(t.x, 0.0)) +
                            sampleAt(uv + vec2(0.0, t.y)) + sampleAt(uv - vec2(0.0, t.y))) / 4.0;
                        col = src + (src - blur) * uIntensity * 3.0;
                    } else if (uKind == 17) { // SEPIA
                        vec3 sepia = vec3(
                            dot(src, vec3(0.393, 0.769, 0.189)),
                            dot(src, vec3(0.349, 0.686, 0.168)),
                            dot(src, vec3(0.272, 0.534, 0.131)));
                        col = mix(src, sepia, uIntensity);
                    } else if (uKind == 18) { // INVERT
                        col = mix(src, 1.0 - src, max(uIntensity, 0.5));
                    }

                    if (uGamma != 1.0) {
                        col = pow(clamp(col, 0.0, 1.0), vec3(uGamma));
                    }
                    gl_FragColor = vec4(clamp(col, 0.0, 1.0), 1.0);
                }
            """.trimIndent()
        }
    }
}
