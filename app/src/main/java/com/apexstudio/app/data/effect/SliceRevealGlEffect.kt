package com.apexstudio.app.data.effect

import android.opengl.GLES20
import androidx.media3.common.VideoFrameProcessingException
import androidx.media3.common.util.GlProgram
import androidx.media3.common.util.GlUtil
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BaseGlShaderProgram
import androidx.media3.effect.GlEffect
import androidx.media3.effect.GlShaderProgram
import com.apexstudio.app.domain.model.SliceRevealSettings

/**
 * Slice Reveal intro (Ember-generated shader/math, coordinator-adapted
 * to this codebase's Media3 pattern, same as PinSwayGlEffect): the
 * clip reveals in vertical columns, staircase-staggered, against a
 * solid background. The preview overlay resolves the same
 * [com.apexstudio.app.domain.model.SliceRevealMath] numbers, so
 * preview and export match. [localMsAtPresentationTimeUs] maps the
 * frame clock into clip-local output time; callers own that mapping.
 */
@UnstableApi
class SliceRevealGlEffect private constructor(
    private val settings: SliceRevealSettings,
    private val localMsAtPresentationTimeUs: (Long) -> Long
) : GlEffect {

    override fun toGlShaderProgram(
        context: android.content.Context,
        useHdr: Boolean
    ): GlShaderProgram = SliceRevealShaderProgram(settings, localMsAtPresentationTimeUs, useHdr)

    companion object {
        private const val TEXTURE_POOL_CAPACITY = 4

        fun fromSettings(
            settings: SliceRevealSettings?,
            localMsAtPresentationTimeUs: (Long) -> Long = { it / 1_000L }
        ): SliceRevealGlEffect? {
            if (settings == null || !settings.enabled) return null
            return SliceRevealGlEffect(settings.sanitized(), localMsAtPresentationTimeUs)
        }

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

        // p is top-left origin (y=0 top), matching SliceRevealMath and
        // the preview overlay. DROP reveals downward from the top,
        // RISE upward from the bottom, STAND fades the whole frame in.
        private val FRAGMENT_SHADER = """
            precision highp float;
            varying vec2 vTextureCoord;
            uniform sampler2D uTexSampler;
            uniform float uColumns;
            uniform float uDirection;
            uniform float uProgressMs;
            uniform float uDurationMs;
            uniform vec3 uBg;
            void main() {
                vec4 video = texture2D(uTexSampler, vTextureCoord);
                if (uProgressMs >= uDurationMs) {
                    gl_FragColor = video;
                    return;
                }
                vec2 p = vec2(vTextureCoord.x, 1.0 - vTextureCoord.y);
                if (uDirection > 1.5) {
                    float frac = smoothstep(0.0, uDurationMs, uProgressMs);
                    gl_FragColor = mix(vec4(uBg, 1.0), video, frac);
                    return;
                }
                float column = floor(clamp(p.x, 0.0, 0.9999) * uColumns);
                float stagger = uColumns > 1.0 ? column / (uColumns - 1.0) : 0.0;
                float start = uDurationMs * 0.55 * stagger;
                float frac = smoothstep(start, start + uDurationMs * 0.45, uProgressMs);
                bool revealed = uDirection < 0.5 ? (p.y < frac) : (p.y > 1.0 - frac);
                gl_FragColor = revealed ? video : vec4(uBg, 1.0);
            }
        """.trimIndent()
    }

    @UnstableApi
    private class SliceRevealShaderProgram(
        private val settings: SliceRevealSettings,
        private val localMsAtPresentationTimeUs: (Long) -> Long,
        useHdr: Boolean
    ) : BaseGlShaderProgram(useHdr, TEXTURE_POOL_CAPACITY) {

        private val glProgram: GlProgram

        init {
            glProgram = try {
                GlProgram(VERTEX_SHADER, FRAGMENT_SHADER)
            } catch (e: Exception) {
                throw VideoFrameProcessingException("Failed to compile slice reveal shader", e)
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
            setUniforms(0L)
        }

        private fun setUniforms(localMs: Long) {
            val argb = settings.backgroundArgb
            glProgram.setFloatUniform("uColumns", settings.columns.toFloat())
            glProgram.setFloatUniform("uDirection", settings.direction.ordinal.toFloat())
            glProgram.setFloatUniform("uProgressMs", localMs.coerceAtLeast(0L).toFloat())
            glProgram.setFloatUniform("uDurationMs", settings.durationMs.toFloat())
            glProgram.setFloatsUniform(
                "uBg",
                floatArrayOf(
                    ((argb shr 16) and 0xFF) / 255f,
                    ((argb shr 8) and 0xFF) / 255f,
                    (argb and 0xFF) / 255f
                )
            )
        }

        override fun configure(inputWidth: Int, inputHeight: Int): Size =
            Size(inputWidth, inputHeight)

        override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
            try {
                glProgram.use()
                setUniforms(localMsAtPresentationTimeUs(presentationTimeUs))
                glProgram.setSamplerTexIdUniform("uTexSampler", inputTexId, 0)
                glProgram.bindAttributesAndUniforms()
                GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
            } catch (e: GlUtil.GlException) {
                throw VideoFrameProcessingException(e, presentationTimeUs)
            }
        }

        override fun release() {
            super.release()
            try {
                glProgram.delete()
            } catch (_: Exception) {
            }
        }
    }
}
