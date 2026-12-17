package com.apexstudio.app.data.ar

import android.content.Context
import android.opengl.GLES20
import androidx.media3.common.util.GlProgram
import androidx.media3.common.util.GlUtil
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BaseGlShaderProgram
import androidx.media3.effect.GlEffect
import androidx.media3.effect.GlShaderProgram

/**
 * Bakes the AR Face filter *graded look* into the exported MP4 via the
 * Media3 Transformer GL pipeline — the export counterpart of
 * [com.apexstudio.app.ui.screens.editor.ArFaceFilterOverlay] (preview).
 *
 * Design note: the live preview renders landmark-pinned graphics on a
 * Compose Canvas above the player (eye sparkles, visor rects, temple
 * bells, diya lamps) using ML Kit face landmarks. The GPU export
 * pipeline has no landmark stream, so each preset is approximated here
 * as a full-frame GLSL look that captures the preset's colour /
 * atmosphere / motion character (warmth, glow, grain, pulse, flicker).
 * Preview and export therefore agree on the *feel* of the filter even
 * though the landmark-pinned decorations are preview-only.
 *
 * The fragment shader takes the frame plus three uniforms:
 *
 *  - `uIntensity` — 0..1 opacity of the effect (the AR panel slider)
 *  - `uTime` — seconds since playback start, drives animated presets
 *    (visor sweep, diya flicker, zoom pulse)
 *  - `uTexel` — 1/width, 1/height of the frame
 *
 * Unknown filter ids fall back to a no-op passthrough so a stale id can
 * never break an export.
 */
@UnstableApi
class ArFaceGlEffect(
    private val arFilterId: String,
    private val intensity: Float,
    /** Detected face geometry (GL UV space) for landmark-pinned
     *  presets such as Sunglasses; null = centred default anchor,
     *  exactly what the preview overlay falls back to. */
    private val face: com.apexstudio.app.data.filter.BeautyFaceUniforms? = null,
    /** AI/AR 644 pack spec; when set, the generic pack shader renders
     *  this effect's mode/variant/accent (same params as preview). */
    private val packSpec: ArEffectSpec? = null,
    /** Lens Browser 1632 spec; its own GLSL renders in export. */
    private val lensSpec: com.apexstudio.app.data.lens.LensSpec? = null
) : GlEffect {

    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram {
        return ArFaceShaderProgram(
            arFilterId, intensity.coerceIn(0f, 1f), useHdr, face, packSpec, lensSpec
        )
    }

    @UnstableApi
    private class ArFaceShaderProgram(
        private val arFilterId: String,
        private val intensity: Float,
        useHdr: Boolean,
        private val face: com.apexstudio.app.data.filter.BeautyFaceUniforms? = null,
        private val packSpec: ArEffectSpec? = null,
        private val lensSpec: com.apexstudio.app.data.lens.LensSpec? = null
    ) : BaseGlShaderProgram(useHdr, TEXTURE_POOL_CAPACITY) {

        private val glProgram: GlProgram
        private var inputWidth: Int = 0
        private var inputHeight: Int = 0

        init {
            glProgram = try {
                GlProgram(VERTEX_SHADER, fragmentFor(arFilterId, packSpec, lensSpec))
            } catch (e: Exception) {
                throw androidx.media3.common.VideoFrameProcessingException(
                    "Failed to compile AR face shader for $arFilterId", e
                )
            }
            glProgram.setBufferAttribute(
                "aFramePosition",
                GlUtil.getNormalizedCoordinateBounds(),
                GlUtil.HOMOGENEOUS_COORDINATE_VECTOR_SIZE
            )
            val identity = GlUtil.create4x4IdentityMatrix()
            glProgram.setFloatsUniform("uTransformationMatrix", identity)
            // NDC [-1,1] → UV [0,1]; same mapping the FX effect uses.
            val texMatrix = floatArrayOf(
                0.5f, 0f, 0f, 0f,
                0f, 0.5f, 0f, 0f,
                0f, 0f, 1f, 0f,
                0.5f, 0.5f, 0f, 1f
            )
            glProgram.setFloatsUniform("uTexTransformationMatrix", texMatrix)
        }

        override fun configure(inputWidth: Int, inputHeight: Int): Size {
            this.inputWidth = inputWidth
            this.inputHeight = inputHeight
            return Size(inputWidth, inputHeight)
        }

        override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
            try {
                glProgram.use()
                glProgram.setSamplerTexIdUniform("uTexSampler", inputTexId, 0)
                glProgram.setFloatUniform("uIntensity", intensity)
                glProgram.setFloatUniform("uTime", presentationTimeUs / 1_000_000f)
                // Face anchor for landmark presets (Sunglasses). The
                // preview overlay uses the same detected geometry;
                // without a detection both fall back to the centred
                // default eyes (0.38/0.62 across, 0.40 down = 0.60 up).
                val leftEye = face?.takeIf { it.present }?.leftEye
                    ?: floatArrayOf(0.38f, 0.60f)
                val rightEye = face?.takeIf { it.present }?.rightEye
                    ?: floatArrayOf(0.62f, 0.60f)
                runCatching {
                    glProgram.setFloatsUniform("uLeftEye", leftEye)
                    glProgram.setFloatsUniform("uRightEye", rightEye)
                    glProgram.setFloatUniform(
                        "uAspect",
                        inputWidth.coerceAtLeast(1).toFloat() /
                            inputHeight.coerceAtLeast(1).toFloat()
                    )
                    // AI/AR 644 pack params + face bounds (GL UV space).
                    // Lens Browser uniforms (same names the pack GLSL uses).
                    lensSpec?.let { lens ->
                        val t = presentationTimeUs / 1_000_000f
                        glProgram.setFloatUniform("uProgress", (t % 4f) / 4f)
                        glProgram.setFloatUniform(
                            "uRatio",
                            inputWidth.coerceAtLeast(1).toFloat() /
                                inputHeight.coerceAtLeast(1).toFloat()
                        )
                        glProgram.setFloatUniform("uAudio", 0f)
                        lens.params.forEach { param ->
                            glProgram.setFloatUniform(
                                param.name,
                                param.default.coerceIn(param.min, param.max)
                            )
                        }
                    }
                    val params = packSpec?.let { AiArRenderMapper.paramsFor(it) }
                    glProgram.setFloatUniform("uMode", params?.mode?.shaderValue ?: -1f)
                    glProgram.setFloatUniform("uVariant", params?.variant?.toFloat() ?: 0f)
                    glProgram.setFloatUniform("uGlow", params?.glow ?: 0.6f)
                    glProgram.setFloatUniform(
                        "uBlend",
                        when (packSpec?.blend) {
                            ArBlend.ADD -> 1f
                            ArBlend.SCREEN -> 2f
                            ArBlend.MULTIPLY -> 3f
                            else -> 0f
                        }
                    )
                    glProgram.setFloatsUniform(
                        "uAccent",
                        floatArrayOf(
                            params?.accentR ?: 1f,
                            params?.accentG ?: 0.8f,
                            params?.accentB ?: 0.3f
                        )
                    )
                    glProgram.setFloatsUniform(
                        "uFace",
                        face?.takeIf { it.present }?.bounds
                            ?: floatArrayOf(0.2f, 0.15f, 0.8f, 0.85f)
                    )
                }
                glProgram.setFloatsUniform(
                    "uTexel",
                    floatArrayOf(
                        1f / inputWidth.coerceAtLeast(1),
                        1f / inputHeight.coerceAtLeast(1)
                    )
                )
                glProgram.bindAttributesAndUniforms()
                GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
            } catch (e: GlUtil.GlException) {
                throw androidx.media3.common.VideoFrameProcessingException(e, presentationTimeUs)
            }
        }

        override fun release() {
            super.release()
        }
    }

    companion object {
        private const val TEXTURE_POOL_CAPACITY = 4

        /** True when [id] maps to a real AR filter shader (not the passthrough). */
        fun isKnownFilter(id: String?): Boolean = id != null && id in KNOWN_IDS

        private val KNOWN_IDS: Set<String> = setOf(
            "ar_beauty_smooth",
            "ar_skin_retouch",
            "ar_face_slimming",
            "ar_big_eyes",
            "ar_cartoon_anime",
            "ar_cyber_visor",
            "ar_bokeh_blur",
            "ar_retro_grain",
            "ar_ganesh_chaturthi",
            "ar_diya_flower",
            "ar_temple_lotus",
            "ar_warm_glow",
            "ar_face_zoom_pulse",
            "ar_sunglasses"
        )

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

        private fun fragmentFor(
            arFilterId: String,
            packSpec: ArEffectSpec? = null,
            lensSpec: com.apexstudio.app.data.lens.LensSpec? = null
        ): String = if (lensSpec != null) {
            com.apexstudio.app.data.lens.LensGlsl.toEs100(lensSpec.glsl)
        } else if (packSpec != null) {
            aiArPackShader()
        } else when (arFilterId) {
            "ar_beauty_smooth" -> beautySmoothShader()
            "ar_skin_retouch" -> skinRetouchShader()
            "ar_face_slimming" -> faceSlimmingShader()
            "ar_big_eyes" -> bigEyesShader()
            "ar_cartoon_anime" -> cartoonAnimeShader()
            "ar_cyber_visor" -> cyberVisorShader()
            "ar_bokeh_blur" -> bokehBlurShader()
            "ar_retro_grain" -> retroGrainShader()
            "ar_ganesh_chaturthi" -> ganeshChaturthiShader()
            "ar_diya_flower" -> diyaFlowerShader()
            "ar_temple_lotus" -> templeLotusShader()
            "ar_warm_glow" -> warmGlowShader()
            "ar_face_zoom_pulse" -> faceZoomPulseShader()
            "ar_sunglasses" -> sunglassesShader()
            else -> identityShader()
        }

        /** Shared precision / varyings / uniforms for the AR shaders. */
        private val HEADER = """
            precision highp float;
            varying vec2 vTextureCoord;
            uniform sampler2D uTexSampler;
            uniform float uIntensity;
            uniform float uTime;
            uniform vec2 uTexel;
            uniform vec2 uLeftEye;
            uniform vec2 uRightEye;
            uniform float uAspect;
            uniform float uMode;
            uniform float uVariant;
            uniform float uGlow;
            uniform float uBlend;
            uniform vec3 uAccent;
            uniform vec4 uFace;
        """.trimIndent()

        private fun identityShader(): String = """
            precision highp float;
            varying vec2 vTextureCoord;
            uniform sampler2D uTexSampler;
            void main() {
                gl_FragColor = texture2D(uTexSampler, vTextureCoord);
            }
        """.trimIndent()

        // Porcelain Smooth: soft glow lift, like a light diffusion filter.
        private fun beautySmoothShader(): String = """
            $HEADER
            void main() {
                vec4 orig = texture2D(uTexSampler, vTextureCoord);
                vec2 o = uTexel * 2.0;
                vec4 blur = (texture2D(uTexSampler, vTextureCoord + vec2(o.x, 0.0))
                           + texture2D(uTexSampler, vTextureCoord - vec2(o.x, 0.0))
                           + texture2D(uTexSampler, vTextureCoord + vec2(0.0, o.y))
                           + texture2D(uTexSampler, vTextureCoord - vec2(0.0, o.y))) / 4.0;
                vec3 soft = mix(orig.rgb, blur.rgb, 0.5) * 1.04 + vec3(0.02, 0.015, 0.015);
                gl_FragColor = vec4(mix(orig.rgb, soft, uIntensity), orig.a);
            }
        """.trimIndent()

        // Radiant Retouch: warm peach grade.
        private fun skinRetouchShader(): String = """
            $HEADER
            void main() {
                vec4 orig = texture2D(uTexSampler, vTextureCoord);
                vec3 warm = orig.rgb * vec3(1.06, 1.0, 0.94) + vec3(0.03, 0.015, 0.0);
                gl_FragColor = vec4(mix(orig.rgb, warm, uIntensity), orig.a);
            }
        """.trimIndent()

        // V-Line Slimming: gentle contour shading, darker toward the edges.
        private fun faceSlimmingShader(): String = """
            $HEADER
            void main() {
                vec4 orig = texture2D(uTexSampler, vTextureCoord);
                float d = distance(vTextureCoord, vec2(0.5, 0.42));
                float shade = smoothstep(0.25, 0.75, d);
                vec3 res = orig.rgb * (1.0 - shade * 0.18 * uIntensity);
                gl_FragColor = vec4(res, orig.a);
            }
        """.trimIndent()

        // Anime Sparkle Eyes: twinkling sparkles on bright areas.
        private fun bigEyesShader(): String = """
            $HEADER
            void main() {
                vec4 orig = texture2D(uTexSampler, vTextureCoord);
                float lum = dot(orig.rgb, vec3(0.299, 0.587, 0.114));
                vec2 px = vTextureCoord / uTexel;
                float tw = sin(px.x * 0.08 + uTime * 5.0) * sin(px.y * 0.08 - uTime * 4.0);
                float sparkle = smoothstep(0.75, 0.95, lum) * max(tw, 0.0);
                vec3 res = orig.rgb + vec3(0.9, 0.98, 1.0) * sparkle * 0.6 * uIntensity;
                gl_FragColor = vec4(res, orig.a);
            }
        """.trimIndent()

        // Manga Anime: punchy saturation pop.
        private fun cartoonAnimeShader(): String = """
            $HEADER
            void main() {
                vec4 orig = texture2D(uTexSampler, vTextureCoord);
                float lum = dot(orig.rgb, vec3(0.299, 0.587, 0.114));
                vec3 sat = mix(vec3(lum), orig.rgb, 1.35);
                gl_FragColor = vec4(mix(orig.rgb, sat, uIntensity), orig.a);
            }
        """.trimIndent()

        // Cyber HUD Visor: cyan scan band sweeping down + faint scanlines.
        private fun cyberVisorShader(): String = """
            $HEADER
            void main() {
                vec4 orig = texture2D(uTexSampler, vTextureCoord);
                float bandY = fract(uTime * 0.35);
                float band = 1.0 - smoothstep(0.0, 0.06, abs(vTextureCoord.y - bandY));
                vec3 res = orig.rgb + vec3(0.0, 0.9, 1.0) * band * 0.5 * uIntensity;
                float scan = 0.94 + 0.06 * sin(vTextureCoord.y / uTexel.y * 1.4);
                gl_FragColor = vec4(res * mix(1.0, scan, uIntensity), orig.a);
            }
        """.trimIndent()

        // Portrait Bokeh: optical-feel radial focus dim outside the centre.
        private fun bokehBlurShader(): String = """
            $HEADER
            void main() {
                vec4 orig = texture2D(uTexSampler, vTextureCoord);
                float d = distance(vTextureCoord * vec2(1.0, 0.75), vec2(0.5, 0.375));
                float dim = smoothstep(0.25, 0.62, d);
                vec3 res = orig.rgb * (1.0 - dim * 0.45 * uIntensity);
                gl_FragColor = vec4(res, orig.a);
            }
        """.trimIndent()

        // Vintage 35mm: animated grain + vignette.
        private fun retroGrainShader(): String = """
            $HEADER
            void main() {
                vec4 orig = texture2D(uTexSampler, vTextureCoord);
                vec2 px = vTextureCoord / uTexel;
                float n = fract(sin(dot(vec2(px.x + fract(uTime * 12.0) * 173.0, px.y),
                                        vec2(12.9898, 78.233))) * 43758.5453);
                vec3 res = orig.rgb + (n - 0.5) * 0.16 * uIntensity;
                float d = distance(vTextureCoord, vec2(0.5, 0.5));
                res *= 1.0 - smoothstep(0.45, 0.85, d) * 0.35 * uIntensity;
                gl_FragColor = vec4(res, orig.a);
            }
        """.trimIndent()

        // Ganesh Chaturthi: golden temple-arch glow top and bottom.
        private fun ganeshChaturthiShader(): String = """
            $HEADER
            void main() {
                vec4 orig = texture2D(uTexSampler, vTextureCoord);
                float topGlow = 1.0 - smoothstep(0.0, 0.16, vTextureCoord.y);
                float botGlow = smoothstep(0.84, 1.0, vTextureCoord.y);
                vec3 gold = vec3(1.0, 0.72, 0.25);
                vec3 res = orig.rgb + gold * (topGlow * 0.35 + botGlow * 0.30) * uIntensity;
                res = res * vec3(1.03, 1.0, 0.96);
                gl_FragColor = vec4(mix(orig.rgb, res, uIntensity), orig.a);
            }
        """.trimIndent()

        // Diya & Floral: warm flickering glow rising from the bottom corners.
        private fun diyaFlowerShader(): String = """
            $HEADER
            void main() {
                vec4 orig = texture2D(uTexSampler, vTextureCoord);
                float flick = 0.85 + 0.15 * sin(uTime * 9.0 + vTextureCoord.x * 20.0);
                float d1 = distance(vTextureCoord, vec2(0.08, 0.95));
                float d2 = distance(vTextureCoord, vec2(0.92, 0.95));
                float glow = ((1.0 - smoothstep(0.0, 0.45, d1)) + (1.0 - smoothstep(0.0, 0.45, d2))) * flick;
                vec3 res = orig.rgb + vec3(1.0, 0.55, 0.15) * glow * 0.55 * uIntensity;
                gl_FragColor = vec4(res, orig.a);
            }
        """.trimIndent()

        // Temple & Lotus: golden sacred aura blooming from the upper centre.
        private fun templeLotusShader(): String = """
            $HEADER
            void main() {
                vec4 orig = texture2D(uTexSampler, vTextureCoord);
                float d = distance(vTextureCoord, vec2(0.5, 0.38));
                float aura = 1.0 - smoothstep(0.05, 0.42, d);
                vec3 res = orig.rgb + vec3(1.0, 0.75, 0.3) * aura * 0.35 * uIntensity;
                gl_FragColor = vec4(mix(orig.rgb, res, uIntensity), orig.a);
            }
        """.trimIndent()

        // Golden Warm Glow: soft warm bloom + gentle warm grade.
        private fun warmGlowShader(): String = """
            $HEADER
            void main() {
                vec4 orig = texture2D(uTexSampler, vTextureCoord);
                vec2 o = uTexel * 3.0;
                vec4 glow = (texture2D(uTexSampler, vTextureCoord + vec2(o.x, 0.0))
                           + texture2D(uTexSampler, vTextureCoord - vec2(o.x, 0.0))
                           + texture2D(uTexSampler, vTextureCoord + vec2(0.0, o.y))
                           + texture2D(uTexSampler, vTextureCoord - vec2(0.0, o.y))) / 4.0;
                vec3 warm = mix(orig.rgb, glow.rgb, 0.35) * vec3(1.05, 1.0, 0.92)
                          + vec3(0.035, 0.02, 0.0);
                gl_FragColor = vec4(mix(orig.rgb, warm, uIntensity), orig.a);
            }
        """.trimIndent()

        // Face Zoom Pulse: beat-synced zoom pulse (the export actually moves
        // the frame; the preview visualises it with pulse rings).
        private fun faceZoomPulseShader(): String = """
            $HEADER
            void main() {
                vec4 orig = texture2D(uTexSampler, vTextureCoord);
                float pulse = pow(max(0.0, sin(uTime * 4.5)), 6.0) * 0.10 * uIntensity;
                vec2 anchor = vec2(0.5, 0.45);
                vec2 uv = (vTextureCoord - anchor) * (1.0 - pulse) + anchor;
                vec4 zoomed = texture2D(uTexSampler, clamp(uv, 0.0, 1.0));
                gl_FragColor = mix(orig, zoomed, uIntensity);
            }
        """.trimIndent()

        /**
         * Generic AI/AR 644 pack shader: one parametrized renderer for
         * all 644 effects. Mode/variant/accent/glow come from
         * [AiArRenderMapper] (same params the preview overlay draws),
         * face geometry from the same detected anchor as preview.
         * Drafted with the free agent chain, then corrected by hand:
         * GLSL ES 1.00 array constructors removed, reversed smoothstep
         * edges fixed, eye magnification direction and lens sizing
         * fixed, chrome variant aligned with the mapper.
         */
        private fun aiArPackShader(): String = """
            $HEADER
            float arHash1(float n) { return fract(sin(n * 127.1) * 43758.5453); }
            vec2 arRotate(vec2 p, float a) {
                float s = sin(a); float c = cos(a);
                return vec2(c * p.x - s * p.y, s * p.x + c * p.y);
            }
            float arBox(vec2 p, vec2 halfSize, float radius) {
                vec2 q = abs(p) - halfSize + radius;
                return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - radius;
            }
            vec4 arSample(vec2 uv) {
                return texture2D(uTexSampler, clamp(uv, 0.0, 1.0));
            }
            float arLuma(vec3 c) { return dot(c, vec3(0.299, 0.587, 0.114)); }
            // Falloff 1 at x<=0 to 0 at x>=edge (spec-safe smoothstep).
            float arFall(float edge, float x) {
                return 1.0 - smoothstep(0.0, edge, x);
            }
            void main() {
                vec2 uv = vTextureCoord;
                vec4 base = arSample(uv);
                float inten = uIntensity;
                vec3 accent = uAccent;
                float variant = uVariant;
                vec2 faceCenter = (uFace.xy + uFace.zw) * 0.5;
                vec2 faceSize = max(uFace.zw - uFace.xy, vec2(0.05));
                // Aspect-corrected space for round shapes.
                vec2 auv = vec2(uv.x * uAspect, uv.y);
                vec2 ale = vec2(uLeftEye.x * uAspect, uLeftEye.y);
                vec2 are = vec2(uRightEye.x * uAspect, uRightEye.y);
                float eyeDist = max(distance(ale, are), 0.05);
                vec3 col = base.rgb;
                int mode = int(uMode + 0.5);

                if (mode == 0) {
                    // Glasses pinned to the eye line; variant = frame style.
                    vec2 halfLens = vec2(eyeDist * 0.46, eyeDist * 0.32);
                    float sdf;
                    if (variant < 0.5) {
                        sdf = min(arBox(auv - ale, halfLens, halfLens.y * 0.7),
                                  arBox(auv - are, halfLens, halfLens.y * 0.7));
                    } else if (variant < 1.5) {
                        sdf = min(length(auv - ale) - eyeDist * 0.34,
                                  length(auv - are) - eyeDist * 0.34);
                    } else if (variant < 2.5) {
                        sdf = min(arBox(auv - ale, halfLens, halfLens.y * 0.15),
                                  arBox(auv - are, halfLens, halfLens.y * 0.15));
                    } else if (variant < 3.5) {
                        vec2 c = (ale + are) * 0.5;
                        sdf = arBox(auv - c, vec2(eyeDist * 0.95, eyeDist * 0.30),
                                    eyeDist * 0.22);
                    } else if (variant < 4.5) {
                        vec2 c = (ale + are) * 0.5;
                        sdf = arBox(auv - c, vec2(eyeDist * 0.90, eyeDist * 0.42),
                                    eyeDist * 0.30);
                    } else if (variant < 5.5) {
                        sdf = min(abs(length(auv - ale) - eyeDist * 0.36),
                                  abs(length(auv - are) - eyeDist * 0.36)) - 0.006;
                    } else if (variant < 6.5) {
                        sdf = min(
                            arBox(arRotate(auv - ale, -0.28),
                                  vec2(halfLens.x, halfLens.y * 0.8), halfLens.y * 0.4),
                            arBox(arRotate(auv - are, 0.28),
                                  vec2(halfLens.x, halfLens.y * 0.8), halfLens.y * 0.4));
                    } else {
                        sdf = min(
                            min(length(auv - ale - vec2(-eyeDist * 0.14, eyeDist * 0.10)),
                                length(auv - ale - vec2(eyeDist * 0.14, -eyeDist * 0.10))),
                            min(length(auv - are - vec2(-eyeDist * 0.14, eyeDist * 0.10)),
                                length(auv - are - vec2(eyeDist * 0.14, -eyeDist * 0.10))))
                            - eyeDist * 0.30;
                    }
                    if (variant > 3.5 && variant < 4.5) {
                        // shield already covers the bridge
                    } else if (variant < 2.5 || variant > 5.5) {
                        vec2 bridgeC = (ale + are) * 0.5 + vec2(0.0, halfLens.y * 0.35);
                        sdf = min(sdf, arBox(auv - bridgeC,
                            vec2(eyeDist * 0.30, eyeDist * 0.045), eyeDist * 0.04));
                    }
                    float mask = (1.0 - smoothstep(-0.004, 0.004, sdf));
                    vec3 glass = mix(vec3(0.04, 0.05, 0.08), accent, 0.35);
                    if (variant > 4.5 && variant < 5.5) glass = accent;
                    col = mix(col, glass, mask * 0.88 * inten);
                    float shine = mask * arFall(0.05,
                        abs((auv.x - ale.x) * 0.7 + (auv.y - ale.y) - eyeDist * 0.05));
                    col += vec3(1.0) * shine * 0.30 * inten;
                    col = mix(col, col * (0.92 + accent * 0.16), 0.35 * inten);
                } else if (mode == 1) {
                    // Natural / Beauty & Glow: soft blur, accent grade, bloom.
                    vec2 o = uTexel * 3.0;
                    vec3 blur = (arSample(uv + vec2(o.x, 0.0)).rgb
                               + arSample(uv - vec2(o.x, 0.0)).rgb
                               + arSample(uv + vec2(0.0, o.y)).rgb
                               + arSample(uv - vec2(0.0, o.y)).rgb) * 0.25;
                    vec3 soft = mix(base.rgb, blur, 0.55);
                    float lum = arLuma(soft);
                    vec3 graded = mix(soft, soft * (0.85 + accent * 0.35), 0.45);
                    graded += accent * uGlow * 0.18 * smoothstep(0.55, 1.0, lum);
                    graded = mix(vec3(lum), graded, 1.08);
                    float d = distance(uv, faceCenter);
                    graded *= 1.0 - smoothstep(0.45, 0.95, d) * 0.18;
                    col = mix(base.rgb, graded, inten);
                } else if (mode == 2) {
                    // Big Eyes: magnify around each detected eye + iris ring.
                    vec2 warped = uv;
                    float rad = eyeDist * (0.42 + variant * 0.045);
                    for (int i = 0; i < 2; i++) {
                        vec2 ec = (i == 0) ? uLeftEye : uRightEye;
                        vec2 aec = (i == 0) ? ale : are;
                        float d = distance(auv, aec);
                        float fall = (1.0 - smoothstep(rad * 0.25, rad, d));
                        warped = mix(warped, ec + (uv - ec) * (0.72 - variant * 0.03), fall * inten);
                    }
                    col = arSample(warped).rgb;
                    float ring = 0.0;
                    for (int i = 0; i < 2; i++) {
                        vec2 aec = (i == 0) ? ale : are;
                        ring += arFall(0.012,
                            abs(distance(auv, aec) - eyeDist * 0.20));
                    }
                    col += accent * ring * 0.55 * inten;
                    float sp = sin(uTime * 5.0 + uv.x * 90.0)
                             * sin(uTime * 4.0 + uv.y * 90.0);
                    col += vec3(1.0) * smoothstep(0.92, 1.0, sp) * 0.35 * inten;
                } else if (mode == 3) {
                    // Face & Eyes: iris ring, liner arc, under-eye glow.
                    for (int i = 0; i < 2; i++) {
                        vec2 aec = (i == 0) ? ale : are;
                        float ring = arFall(0.010,
                            abs(distance(auv, aec) - eyeDist * (0.14 + variant * 0.012)));
                        col += accent * ring * 0.65 * inten;
                        vec2 rel = auv - aec;
                        float liner = arFall(0.012,
                            abs(length(rel) - eyeDist * 0.24))
                            * smoothstep(0.0, eyeDist * 0.08, rel.y);
                        col = mix(col, accent * 0.35, liner * 0.8 * inten);
                        vec2 ug = aec + vec2(0.0, -eyeDist * 0.30);
                        float d = length((auv - ug) / vec2(eyeDist * 0.34, eyeDist * 0.16));
                        col += accent * arFall(1.0, d) * 0.30 * uGlow * inten;
                    }
                } else if (mode == 4) {
                    // Festival: garland, diya corner glows, frame glow.
                    for (int i = 0; i < 14; i++) {
                        float x = (float(i) + 0.5) / 14.0;
                        float dotScale = 0.75 + variant * 0.09;
                        float y = 0.955 + sin(uTime * 2.0 + float(i) * 0.9) * 0.006;
                        float d = distance(auv, vec2(x * uAspect, y));
                        float m = (1.0 - smoothstep(0.012 * dotScale, 0.028 * dotScale, d));
                        vec3 c = (mod(float(i), 2.0) < 1.0)
                            ? accent : vec3(1.0, 0.78, 0.25);
                        col += c * m * 0.85 * inten;
                    }
                    for (int i = 0; i < 2; i++) {
                        vec2 c = (i == 0) ? vec2(0.09, 0.07) : vec2(0.91, 0.07);
                        float flick = 0.85 + 0.15 * sin(uTime * 9.0 + float(i) * 3.1);
                        float d = distance(uv, c);
                        col += vec3(1.0, 0.55, 0.15)
                            * arFall(0.42, d) * 0.55 * flick * inten;
                    }
                    float edge = min(min(uv.x, uv.y), min(1.0 - uv.x, 1.0 - uv.y));
                    col += accent * arFall(0.06, edge) * 0.45 * inten;
                    col = mix(col, col * (0.90 + accent * 0.25), 0.40 * inten);
                } else if (mode == 5) {
                    // Masks & Morph: posterize, mesh grid on the face,
                    // chrome variant desaturates with contrast.
                    vec3 c = floor(base.rgb * 6.0) / 6.0;
                    float lum = arLuma(c);
                    if (variant > 0.5 && variant < 1.5) {
                        c = mix(vec3(lum), c, 0.15);
                        c = (c - 0.5) * 1.45 + 0.5;
                    } else {
                        c = mix(vec3(lum), c, 1.35);
                        c = mix(c, c * (0.80 + accent * 0.45), 0.55);
                    }
                    vec2 nuv = (uv - faceCenter) / (faceSize * 0.5);
                    float inFace = (1.0 - smoothstep(0.85, 1.05, length(nuv)));
                    vec2 g = abs(fract(nuv * 4.0) - 0.5);
                    float grid = smoothstep(0.46, 0.5, max(g.x, g.y));
                    c = mix(c, accent, grid * inFace * 0.45);
                    col = mix(base.rgb, c, inten);
                } else if (mode == 6) {
                    // Hair & Makeup: blush, lip tint, hair tint band.
                    for (int i = 0; i < 2; i++) {
                        float side = (i == 0) ? -1.0 : 1.0;
                        vec2 cheek = faceCenter
                            + vec2(side * faceSize.x * 0.28, -faceSize.y * 0.08);
                        float d = length((uv - cheek)
                            / vec2(faceSize.x * 0.22, faceSize.y * 0.14));
                        col = mix(col, accent, arFall(1.0, d) * (variant > 0.5 && variant < 1.5 ? 0.55 : 0.34) * inten);
                    }
                    vec2 lipC = faceCenter + vec2(0.0, -faceSize.y * 0.32);
                    float lipD = length((uv - lipC)
                        / vec2(faceSize.x * 0.17, faceSize.y * 0.055));
                    col = mix(col, accent * vec3(1.0, 0.45, 0.5),
                        (1.0 - smoothstep(0.2, 1.0, lipD)) * (variant < 0.5 ? 0.80 : 0.55) * inten);
                    float hair = smoothstep(uFace.w - 0.02, uFace.w + 0.10, uv.y)
                        * (1.0 - smoothstep(uFace.w + 0.12, uFace.w + 0.34, uv.y));
                    col = mix(col, accent, hair * (variant > 1.5 && variant < 2.5 ? 0.48 : 0.28) * inten);
                    float sideShade = smoothstep(faceSize.x * 0.30, faceSize.x * 0.52,
                        abs(uv.x - faceCenter.x));
                    col *= 1.0 - sideShade * 0.14 * inten;
                } else if (mode == 7) {
                    // 3D & Depth: chromatic offset, floating ring, bokeh.
                    vec2 off = (uv - faceCenter) * (0.018 + variant * 0.006) * inten;
                    col.r = arSample(uv + off).r;
                    col.g = base.g;
                    col.b = arSample(uv - off).b;
                    float ringR = faceSize.x * uAspect * (0.50 + variant * 0.045)
                        * (1.0 + 0.06 * sin(uTime * 2.0));
                    float ring = arFall(0.012,
                        abs(distance(auv, vec2(faceCenter.x * uAspect, faceCenter.y))
                            - ringR));
                    col += accent * ring * 0.65 * inten;
                    for (int i = 0; i < 12; i++) {
                        vec2 p = vec2(arHash1(float(i) * 12.34),
                                      arHash1(float(i) * 56.78));
                        float sz = 0.02 + 0.035 * arHash1(float(i) * 99.99);
                        float d = distance(uv, p) / sz;
                        col += accent * arFall(1.0, d) * 0.22 * inten;
                    }
                } else if (mode == 8) {
                    // Distortion Fun: variant picks the warp.
                    vec2 v = uv - faceCenter;
                    float d = length(v);
                    vec2 nv = v;
                    int vi = int(variant + 0.5);
                    if (vi == 0) {
                        nv = v * (1.0 - 0.45 * inten * arFall(0.55, d));
                    } else if (vi == 1) {
                        nv = v * (1.0 + 0.55 * inten * arFall(0.55, d));
                    } else if (vi == 2) {
                        nv = arRotate(v, inten * 1.6 * arFall(0.6, d)
                            + 0.15 * sin(uTime * 2.0));
                    } else if (vi == 3) {
                        nv.x += sin(v.y * 42.0 + uTime * 5.0) * 0.012 * inten;
                    } else if (vi == 4) {
                        nv.y += sin(v.x * 30.0 + uTime * 3.0) * 0.018 * inten;
                    } else if (vi == 5) {
                        nv.x = mix(v.x, -v.x, inten);
                    } else if (vi == 6) {
                        float slice = 0.785398;
                        float aa = mod(atan(v.y, v.x) + 3.14159, slice * 2.0) - slice;
                        nv = mix(v, vec2(cos(aa), sin(aa)) * d, inten);
                    } else {
                        float f = 1.0 - 0.38 * inten * arFall(0.75, d);
                        nv = v * f;
                    }
                    col = arSample(faceCenter + nv).rgb;
                    col = mix(col, col * (0.90 + accent * 0.22), 0.30 * inten);
                } else if (mode == 9) {
                    // AR Overlay: falling particles, variant = shape.
                    for (int i = 0; i < 22; i++) {
                        float seed = arHash1(float(i) * 1.23);
                        float speed = 0.05 + 0.10 * arHash1(float(i) * 7.89);
                        float y = 1.0 - fract(seed + uTime * speed);
                        float x = arHash1(float(i) * 4.56)
                            + 0.015 * sin(uTime * 2.0 + float(i));
                        vec2 p = vec2(x * uAspect, y);
                        float sz = 0.014 + 0.016 * arHash1(float(i) * 3.21);
                        vec2 rel = auv - p;
                        float m = 0.0;
                        if (variant < 0.5) {
                            m = (1.0 - smoothstep(sz * 0.4, sz, length(rel)));
                        } else if (variant < 1.5) {
                            m = arFall(0.008, abs(length(rel) - sz));
                        } else if (variant < 2.5) {
                            float ang = atan(rel.y, rel.x);
                            float starR = sz * (0.55 + 0.45 * cos(ang * 5.0));
                            m = (1.0 - smoothstep(starR * 0.5, starR, length(rel)));
                        } else if (variant < 3.5) {
                            m = (1.0 - smoothstep(sz * 0.5, sz,
                                max(abs(rel.x), abs(rel.y) * 1.8)));
                        } else if (variant < 4.5) {
                            m = (1.0 - smoothstep(0.0, sz * 0.8, length(rel)));
                        } else {
                            m = (1.0 - smoothstep(sz * 0.3, sz,
                                abs(rel.x) + abs(rel.y)));
                        }
                        vec3 pc = (mod(float(i), 3.0) < 1.0)
                            ? vec3(1.0) : accent;
                        col += pc * m * 0.85 * inten;
                    }
                } else if (mode == 10) {
                    // Motion Control: pulsing ring + burst. No per-frame
                    // face tracking exists in the editor yet, so the
                    // trigger pattern is time-based per motion variant.
                    float pulse = 0.5 + 0.5 * sin(uTime * (2.0 + variant * 0.7));
                    float ringR = faceSize.x * uAspect * (0.58 + 0.14 * pulse);
                    float ring = arFall(0.014,
                        abs(distance(auv, vec2(faceCenter.x * uAspect, faceCenter.y))
                            - ringR));
                    col += accent * ring * (0.35 + 0.55 * pulse) * inten;
                    float burst = fract(uTime * 0.45 + variant * 0.13);
                    for (int i = 0; i < 16; i++) {
                        float ang = float(i) * 0.3927 + variant;
                        vec2 p = faceCenter + vec2(cos(ang) / uAspect, sin(ang))
                            * faceSize.x * (0.35 + burst * 0.75);
                        float d = distance(auv, vec2(p.x * uAspect, p.y));
                        col += accent * arFall(0.030, d)
                            * (1.0 - burst) * inten;
                    }
                    col += accent * smoothstep(0.85, 1.0, pulse) * 0.16 * inten;
                }
                // Spec blend: 0 normal, 1 add, 2 screen, 3 multiply.
                if (uBlend > 0.5 && uBlend < 1.5) {
                    col = base.rgb + col * inten * 0.6;
                } else if (uBlend > 1.5 && uBlend < 2.5) {
                    col = 1.0 - (1.0 - base.rgb) * (1.0 - col * inten);
                } else if (uBlend > 2.5) {
                    col = mix(base.rgb, base.rgb * col * 1.6, inten);
                }
                gl_FragColor = vec4(clamp(col, 0.0, 1.0), base.a);
            }
        """.trimIndent()

        // Sunglasses: dark rounded lenses + bridge pinned to the eye
        // line (same geometry the preview overlay draws). Aspect-
        // corrected SDF so lenses stay round on any frame shape.
        private fun sunglassesShader(): String = """
            $HEADER
            float roundedBox(vec2 p, vec2 halfSize, float radius) {
                vec2 q = abs(p) - halfSize + radius;
                return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - radius;
            }
            void main() {
                vec4 orig = texture2D(uTexSampler, vTextureCoord);
                vec2 uv = vec2(vTextureCoord.x * uAspect, vTextureCoord.y);
                vec2 le = vec2(uLeftEye.x * uAspect, uLeftEye.y);
                vec2 re = vec2(uRightEye.x * uAspect, uRightEye.y);
                float eyeDist = max(distance(le, re), 0.05);
                vec2 halfLens = vec2(eyeDist * 0.46, eyeDist * 0.31);
                float dLeft = roundedBox(uv - le, halfLens, halfLens.y * 0.75);
                float dRight = roundedBox(uv - re, halfLens, halfLens.y * 0.75);
                float lens = 1.0 - smoothstep(-0.004, 0.004, min(dLeft, dRight));
                // Bridge between the lenses.
                vec2 bridgeC = (le + re) * 0.5 + vec2(0.0, halfLens.y * 0.36);
                float dBridge = roundedBox(
                    uv - bridgeC, vec2(eyeDist * 0.30, eyeDist * 0.045), eyeDist * 0.04);
                float bridge = 1.0 - smoothstep(-0.004, 0.004, dBridge);
                float shade = max(lens, bridge) * uIntensity;
                vec3 glass = mix(vec3(0.10, 0.13, 0.18), vec3(0.01, 0.02, 0.04),
                    clamp((vTextureCoord.y - (uLeftEye.y - halfLens.y)) /
                        max(halfLens.y * 2.0, 0.001), 0.0, 1.0));
                // Diagonal shine streak inside each lens.
                float shine = lens * (1.0 - smoothstep(0.0, 0.05,
                    abs((uv.x - le.x) * 0.7 + (uv.y - le.y) - eyeDist * 0.05))) * 0.35
                    + lens * (1.0 - smoothstep(0.0, 0.05,
                    abs((uv.x - re.x) * 0.7 + (uv.y - re.y) - eyeDist * 0.05))) * 0.35;
                vec3 res = mix(orig.rgb, glass, shade * 0.94);
                res += vec3(1.0) * shine * uIntensity;
                // Slight cool grade so the look reads as one filter.
                res = mix(res, res * vec3(0.96, 1.0, 1.08), 0.35 * uIntensity);
                gl_FragColor = vec4(res, orig.a);
            }
        """.trimIndent()
    }
}
