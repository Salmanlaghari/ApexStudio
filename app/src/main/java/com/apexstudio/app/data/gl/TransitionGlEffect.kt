package com.apexstudio.app.data.gl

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
 * Media3 [GlEffect] adapter that integrates transitions and dynamic visual effects
 * directly into the Media3 pipeline for both ExoPlayer preview and Transformer export.
 */
@UnstableApi
class TransitionGlEffect(
    private val transitionType: TransitionEngine.Companion.TransitionType = TransitionEngine.Companion.TransitionType.CROSS_DISSOLVE,
    private val durationUs: Long = 1_000_000L,
    private val startUs: Long = 0L
) : GlEffect {

    constructor(
        spec: TransitionSpec,
        durationUs: Long = spec.defaultDurationMs * 1000L,
        startUs: Long = 0L
    ) : this(
        transitionType = legacyTypeForSpec(spec),
        durationUs = durationUs.coerceAtLeast(1L),
        startUs = startUs.coerceAtLeast(0L)
    )

    constructor(
        transitionId: String?,
        durationUs: Long = 500_000L,
        startUs: Long = 0L
    ) : this(
        transitionType = legacyTypeForId(transitionId)
            ?: legacyTypeForSpec(TransitionCatalog.resolveOrDefault(transitionId)),
        durationUs = durationUs,
        startUs = startUs
    )

    companion object {
        internal fun legacyTypeForId(id: String?): TransitionEngine.Companion.TransitionType? =
            when (id?.trim()?.lowercase()) {
                "ghost_dissolve", "ghost" -> TransitionEngine.Companion.TransitionType.GHOST_DISSOLVE
                "diamond_wipe", "tr_wip_diamond", "diamond" ->
                    TransitionEngine.Companion.TransitionType.DIAMOND_WIPE
                else -> null
            }

        internal fun legacyTypeForSpec(spec: TransitionSpec): TransitionEngine.Companion.TransitionType {
            val direct = when (spec.id.lowercase()) {
                "ghost_dissolve", "ghost" -> TransitionEngine.Companion.TransitionType.GHOST_DISSOLVE
                "diamond_wipe", "tr_wip_diamond", "diamond" ->
                    TransitionEngine.Companion.TransitionType.DIAMOND_WIPE
                "fade_black" -> TransitionEngine.Companion.TransitionType.FADE_BLACK
                "fade_white" -> TransitionEngine.Companion.TransitionType.FADE_WHITE
                "wipe_right" -> TransitionEngine.Companion.TransitionType.WIPE_RIGHT
                "wipe_up" -> TransitionEngine.Companion.TransitionType.WIPE_UP
                "wipe_down" -> TransitionEngine.Companion.TransitionType.WIPE_DOWN
                "clock_wipe" -> TransitionEngine.Companion.TransitionType.CLOCK_WIPE
                "slide_right" -> TransitionEngine.Companion.TransitionType.SLIDE_RIGHT
                "slide_up" -> TransitionEngine.Companion.TransitionType.SLIDE_UP
                else -> null
            }
            if (direct != null) return direct
            return when (spec.shaderMode) {
                TransitionShaderMode.DISSOLVE -> TransitionEngine.Companion.TransitionType.CROSS_DISSOLVE
                TransitionShaderMode.DIP_COLOR -> if (spec.params.tintArgb == 0xFFFFFFFFL) {
                    TransitionEngine.Companion.TransitionType.FADE_WHITE
                } else {
                    TransitionEngine.Companion.TransitionType.FADE_BLACK
                }
                TransitionShaderMode.WIPE -> TransitionEngine.Companion.TransitionType.WIPE
                TransitionShaderMode.CLOCK_SWEEP -> TransitionEngine.Companion.TransitionType.CLOCK_WIPE
                TransitionShaderMode.SLIDE -> TransitionEngine.Companion.TransitionType.SLIDE
                TransitionShaderMode.ZOOM_BLUR,
                TransitionShaderMode.SPIN_SWIRL -> TransitionEngine.Companion.TransitionType.ZOOM_BLUR
                TransitionShaderMode.GLITCH_RGB -> TransitionEngine.Companion.TransitionType.GLITCH
                TransitionShaderMode.LIGHT_LEAK,
                TransitionShaderMode.FILM_BURN -> TransitionEngine.Companion.TransitionType.LIGHT_LEAK
                TransitionShaderMode.GAUSSIAN_BLUR -> TransitionEngine.Companion.TransitionType.CROSS_BLUR
                TransitionShaderMode.IRIS_SHAPE,
                TransitionShaderMode.FLIP_3D,
                TransitionShaderMode.SPLIT_PANELS -> TransitionEngine.Companion.TransitionType.DOORWAY
                TransitionShaderMode.WAVE_RIPPLE -> TransitionEngine.Companion.TransitionType.CROSSWARP
                TransitionShaderMode.MOSAIC_GRID -> TransitionEngine.Companion.TransitionType.PIXELIZE
            }
        }

        internal fun legacyShaderTypeCode(
            type: TransitionEngine.Companion.TransitionType
        ): Int = when (type) {
            TransitionEngine.Companion.TransitionType.CROSS_DISSOLVE -> 0
            TransitionEngine.Companion.TransitionType.WIPE,
            TransitionEngine.Companion.TransitionType.WIPE_RIGHT,
            TransitionEngine.Companion.TransitionType.WIPE_UP,
            TransitionEngine.Companion.TransitionType.WIPE_DOWN,
            TransitionEngine.Companion.TransitionType.CLOCK_WIPE -> 1
            TransitionEngine.Companion.TransitionType.ZOOM_BLUR -> 2
            TransitionEngine.Companion.TransitionType.SLIDE,
            TransitionEngine.Companion.TransitionType.SLIDE_RIGHT,
            TransitionEngine.Companion.TransitionType.SLIDE_UP -> 3
            TransitionEngine.Companion.TransitionType.GLITCH -> 4
            TransitionEngine.Companion.TransitionType.FADE_BLACK -> 5
            TransitionEngine.Companion.TransitionType.FADE_WHITE -> 6
            TransitionEngine.Companion.TransitionType.LIGHT_LEAK -> 7
            TransitionEngine.Companion.TransitionType.CROSS_BLUR -> 8
            TransitionEngine.Companion.TransitionType.DOORWAY -> 9
            TransitionEngine.Companion.TransitionType.PIXELIZE -> 10
            TransitionEngine.Companion.TransitionType.CROSSWARP -> 11
            TransitionEngine.Companion.TransitionType.GHOST_DISSOLVE -> 18
            TransitionEngine.Companion.TransitionType.DIAMOND_WIPE -> 19
        }
    }

    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram {
        return TransitionShaderProgram(transitionType, durationUs, startUs, useHdr)
    }

    @UnstableApi
    private class TransitionShaderProgram(
        private val transitionType: TransitionEngine.Companion.TransitionType,
        private val durationUs: Long,
        private val startUs: Long,
        useHdr: Boolean
    ) : BaseGlShaderProgram(useHdr, 1) {

        private val glProgram: GlProgram

        init {
            glProgram = try {
                GlProgram(VERTEX_SHADER, FRAGMENT_SHADER)
            } catch (e: Exception) {
                throw VideoFrameProcessingException("Failed to compile TransitionGlEffect shader", e)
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
            return Size(inputWidth, inputHeight)
        }

        override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
            try {
                glProgram.use()
                glProgram.setSamplerTexIdUniform("uTexSampler", inputTexId, 0)

                // Outside the transition window the frame passes
                // through untouched. Clamping progress at 1 forever
                // exported black after the window (dissolve/fade
                // shaders are black at p=1) — Prince, 15 Dec 2026.
                val active = TransitionWindowMath.isActive(
                    presentationTimeUs, startUs, durationUs
                )
                val progress = TransitionWindowMath.progress(
                    presentationTimeUs, startUs, durationUs
                )
                glProgram.setFloatUniform("uProgress", progress)
                glProgram.setFloatUniform("uEnabled", if (active) 1f else 0f)
                val typeCode = legacyShaderTypeCode(transitionType)
                glProgram.setFloatUniform("uType", typeCode.toFloat())
                glProgram.bindAttributesAndUniforms()
                GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
            } catch (e: GlUtil.GlException) {
                throw VideoFrameProcessingException(e, presentationTimeUs)
            }
        }

        override fun release() {
            try {
                super.release()
            } finally {
                // BaseGlShaderProgram owns its texture pool, not this linked shader program.
                try {
                    glProgram.delete()
                } catch (e: GlUtil.GlException) {
                    throw VideoFrameProcessingException(e)
                }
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

            private val FRAGMENT_SHADER = """
                precision highp float;
                varying vec2 vTextureCoord;
                uniform sampler2D uTexSampler;
                uniform float uProgress;
                uniform float uType;
                uniform float uEnabled;

                void main() {
                    vec2 uv = vTextureCoord;
                    vec4 col = texture2D(uTexSampler, uv);
                    if (uEnabled < 0.5) {
                        gl_FragColor = col;
                        return;
                    }
                    float p = uProgress;

                    if (uType < 0.5) {
                        // Dissolve fade to black/next
                        float alpha = 1.0 - smoothstep(0.0, 1.0, p);
                        gl_FragColor = vec4(col.rgb * alpha, col.a);
                    } else if (uType < 1.5) {
                        // Directional wipe
                        float edge = 1.0 - p;
                        float val = step(uv.x, edge);
                        gl_FragColor = vec4(col.rgb * val, col.a);
                    } else if (uType < 2.5) {
                        // Zoom Blur effect
                        vec2 center = vec2(0.5, 0.5);
                        vec2 dir = (uv - center) * p * 0.15;
                        vec4 accum = vec4(0.0);
                        accum += texture2D(uTexSampler, clamp(uv - dir * 2.0, 0.0, 1.0));
                        accum += texture2D(uTexSampler, clamp(uv - dir, 0.0, 1.0));
                        accum += texture2D(uTexSampler, clamp(uv, 0.0, 1.0));
                        accum += texture2D(uTexSampler, clamp(uv + dir, 0.0, 1.0));
                        accum += texture2D(uTexSampler, clamp(uv + dir * 2.0, 0.0, 1.0));
                        gl_FragColor = accum / 5.0;
                    } else if (uType < 3.5) {
                        // Slide push
                        vec2 slideUv = uv + vec2(p, 0.0);
                        if (slideUv.x > 1.0) {
                            gl_FragColor = vec4(0.0, 0.0, 0.0, 1.0);
                        } else {
                            gl_FragColor = texture2D(uTexSampler, slideUv);
                        }
                    } else if (uType < 4.5) {
                        // Glitch
                        float slice = floor(uv.y * 32.0);
                        float displace = sin(slice * 13.0 + p * 10.0) * 0.04 * p;
                        vec4 gCol = texture2D(uTexSampler, clamp(uv + vec2(displace, 0.0), 0.0, 1.0));
                        gl_FragColor = gCol;
                    } else if (uType < 5.5) {
                        // Fade to black
                        float alpha = 1.0 - smoothstep(0.0, 1.0, p);
                        gl_FragColor = vec4(col.rgb * alpha, col.a);
                    } else if (uType < 6.5) {
                        // Fade to white / flash
                        vec3 white = vec3(1.0, 1.0, 1.0);
                        float flash = sin(p * 3.14159265);
                        gl_FragColor = vec4(mix(col.rgb, white, flash), col.a);
                    } else if (uType < 7.5) {
                        // Light leak
                        float flare = sin(p * 3.14159265);
                        vec3 flareCol = vec3(1.0, 0.75, 0.4) * flare * 0.8;
                        gl_FragColor = vec4(col.rgb + flareCol, col.a);
                    } else if (uType < 8.5) {
                        // Cross blur (single-texture): defocus peaks mid-transition
                        float blurAmt = sin(p * 3.14159265) * 0.02;
                        vec4 bAcc = vec4(0.0);
                        bAcc += texture2D(uTexSampler, uv + vec2(blurAmt, 0.0));
                        bAcc += texture2D(uTexSampler, uv - vec2(blurAmt, 0.0));
                        bAcc += texture2D(uTexSampler, uv + vec2(0.0, blurAmt));
                        bAcc += texture2D(uTexSampler, uv - vec2(0.0, blurAmt));
                        bAcc += texture2D(uTexSampler, uv);
                        gl_FragColor = bAcc / 5.0;
                    } else if (uType < 9.5) {
                        // Doorway (single-texture): frame shrinks toward center
                        float openAmt = smoothstep(0.0, 1.0, p);
                        float dScale = max(1.0 - openAmt * 0.9, 0.05);
                        vec2 dUv = (uv - vec2(0.5)) / dScale + vec2(0.5);
                        vec4 dCol = texture2D(uTexSampler, clamp(dUv, 0.0, 1.0));
                        dCol.rgb *= mix(1.0, 0.5, openAmt);
                        gl_FragColor = dCol;
                    } else if (uType < 10.5) {
                        // Pixelize (single-texture): mosaic peaks mid-transition
                        float cells = mix(120.0, 12.0, sin(p * 3.14159265));
                        vec2 grid = vec2(cells, cells * 9.0 / 16.0);
                        vec2 pUv = (floor(uv * grid) + 0.5) / grid;
                        gl_FragColor = texture2D(uTexSampler, clamp(pUv, 0.0, 1.0));
                    } else if (uType < 11.5) {
                        // Crosswarp (single-texture): bow + horizontal sweep
                        float bow = sin(p * 3.14159265) * 0.1 * (uv.y - 0.5) * 2.0;
                        vec2 wUv = uv + vec2(bow + p * 0.2, 0.0);
                        vec4 wCol = texture2D(uTexSampler, clamp(wUv, 0.0, 1.0));
                        if (wUv.x < 0.0 || wUv.x > 1.0) {
                            wCol = vec4(0.0, 0.0, 0.0, 1.0);
                        }
                        gl_FragColor = wCol;
                    } else if (uType < 18.5 && uType > 17.5) {
                        // Ghost dissolve (single-texture): echo the frame as it fades out.
                        float echo = sin(p * 3.14159265);
                        vec2 offset = vec2(echo * 0.032, -echo * 0.012);
                        vec4 ghost = texture2D(uTexSampler, clamp(uv - offset, 0.0, 1.0));
                        vec3 ghostRgb = mix(col.rgb, ghost.rgb, 0.38 * echo);
                        gl_FragColor = vec4(ghostRgb * (1.0 - p), col.a);
                    } else if (uType < 19.5 && uType > 18.5) {
                        // Diamond wipe (single-texture): reveal black from the center outward.
                        float distanceFromCenter = abs(uv.x - 0.5) + abs(uv.y - 0.5);
                        float softness = 0.04;
                        float radius = p * (1.0 + softness * 2.0) - softness;
                        float mask = smoothstep(radius - softness, radius + softness, distanceFromCenter);
                        gl_FragColor = vec4(col.rgb * mask, col.a);
                    } else {
                        gl_FragColor = col;
                    }
                }
            """.trimIndent()
        }
    }
}
