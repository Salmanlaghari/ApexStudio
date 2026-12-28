package com.apexstudio.app.data.effect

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
import com.apexstudio.app.data.drive.ShaderPackAdapter
import com.apexstudio.app.data.drive.ShaderSettingsStore
import com.apexstudio.app.domain.model.WorkspaceEffect
import com.apexstudio.app.domain.model.isActiveAtSourceTime

/**
 * Workspace filter whose look is a downloaded, hash-verified GLSL fragment shader.
 * Shared by the live preview and export because both build [WorkspaceEffectGlEffect.createEffects].
 */
@UnstableApi
class GlslShaderGlEffect(
    private val effect: WorkspaceEffect,
    private val shaderSource: String,
    private val sourceTimeOffsetMs: Long = 0L,
    private val frameEffectProvider: ((Long) -> WorkspaceEffect?)? = null,
) : GlEffect {
    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram =
        Program(effect, shaderSource, sourceTimeOffsetMs, frameEffectProvider, useHdr)

    @UnstableApi
    private class Program(
        private val effect: WorkspaceEffect,
        shaderSource: String,
        private val sourceTimeOffsetMs: Long,
        private val frameEffectProvider: ((Long) -> WorkspaceEffect?)?,
        useHdr: Boolean,
    ) : BaseGlShaderProgram(useHdr, 4) {
        private val texelUniform = FloatArray(2)
        private val fallbackProgram: Boolean
        private val program: GlProgram
        private val active: Set<String>
        private var width = 1
        private var height = 1

        init {
            val compiled = runCatching { GlProgram(VERTEX_SHADER, ShaderPackAdapter.wrapPack(shaderSource)) }
            if (compiled.isSuccess) {
                program = compiled.getOrThrow()
                fallbackProgram = false
                active = (
                    listOf(
                        "u_strength", "u_time", "u_texel", "u_brightness", "u_contrast",
                        "u_saturation", "u_bypass", "u_size", "u_angle", "u_tint", "u_temp",
                        "u_tintShift", "u_sharpness", "u_vignette", "u_grain", "u_blend",
                    )
                    ).filter { program.getUniformLocation(it) >= 0 }.toSet()
                program.setBufferAttribute(
                    "aFramePosition",
                    GlUtil.getNormalizedCoordinateBounds(),
                    GlUtil.HOMOGENEOUS_COORDINATE_VECTOR_SIZE,
                )
                program.setFloatsUniform("uTransformationMatrix", GlUtil.create4x4IdentityMatrix())
                program.setFloatsUniform(
                    "uTexTransformationMatrix",
                    floatArrayOf(
                        0.5f, 0f, 0f, 0f,
                        0f, 0.5f, 0f, 0f,
                        0f, 0f, 1f, 0f,
                        0.5f, 0.5f, 0f, 1f,
                    ),
                )
            } else {
                // Graceful fallback: a broken downloaded shader leaves the
                // source frame untouched instead of failing playback/export.
                program = try {
                    GlProgram(PASSTHROUGH_VERTEX_SHADER, PASSTHROUGH_FRAGMENT_SHADER)
                } catch (e: Exception) {
                    throw VideoFrameProcessingException(
                        "Failed to compile downloaded filter shader",
                        compiled.exceptionOrNull() ?: e,
                    )
                }
                fallbackProgram = true
                active = emptySet()
                program.setBufferAttribute(
                    "aFramePosition",
                    GlUtil.getNormalizedCoordinateBounds(),
                    GlUtil.HOMOGENEOUS_COORDINATE_VECTOR_SIZE,
                )
            }
        }

        override fun configure(inputWidth: Int, inputHeight: Int): Size {
            width = inputWidth.coerceAtLeast(1)
            height = inputHeight.coerceAtLeast(1)
            return Size(inputWidth, inputHeight)
        }

        override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
            try {
                if (fallbackProgram) {
                    program.use()
                    program.setSamplerTexIdUniform("u_tex", inputTexId, 0)
                    program.bindAttributesAndUniforms()
                    GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
                    return
                }
                val settings = ShaderSettingsStore.get(effect.id)
                val live = frameEffectProvider?.invoke(presentationTimeUs)?.takeIf { it.id == effect.id } ?: effect
                val sourceTimeMs = WorkspaceEffectGlEffect.sourceTimeMs(presentationTimeUs, sourceTimeOffsetMs)
                val activeNow = sourceTimeMs >= 0L && live.isActiveAtSourceTime(sourceTimeMs)
                val strength = (live.intensity.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f) *
                    settings.strength.coerceIn(0f, 1f)
                val elapsedMs = if (sourceTimeMs > live.startMs) sourceTimeMs - live.startMs else 0L
                val seconds = (elapsedMs.coerceAtMost(86_400_000L) / 1_000f) * settings.speed
                program.use()
                program.setSamplerTexIdUniform("u_tex", inputTexId, 0)
                fun f(name: String, value: Float) {
                    if (name in active) program.setFloatUniform(name, value)
                }
                f("u_strength", strength)
                f("u_time", seconds)
                f("u_brightness", settings.brightness)
                f("u_contrast", settings.contrast)
                f("u_saturation", settings.saturation)
                f("u_bypass", if (!activeNow || settings.compareBypass) 1f else 0f)
                f("u_size", settings.size)
                f("u_angle", Math.toRadians(settings.angle.toDouble()).toFloat())
                f("u_temp", settings.temperature)
                f("u_tintShift", settings.tintShift)
                f("u_sharpness", settings.sharpness)
                f("u_vignette", settings.vignette)
                f("u_grain", settings.grain)
                f("u_blend", settings.blendMode.toFloat())
                if ("u_texel" in active) {
                    texelUniform[0] = 1f / width
                    texelUniform[1] = 1f / height
                    program.setFloatsUniform("u_texel", texelUniform)
                }
                if ("u_tint" in active) program.setFloatsUniform("u_tint", settings.tintRgb)
                program.bindAttributesAndUniforms()
                GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
            } catch (e: GlUtil.GlException) {
                throw VideoFrameProcessingException(e, presentationTimeUs)
            }
        }

        override fun release() {
            super.release()
            program.delete()
        }
    }

    companion object {
        private val VERTEX_SHADER = """
            precision mediump float;
            attribute vec4 aFramePosition;
            uniform mat4 uTransformationMatrix;
            uniform mat4 uTexTransformationMatrix;
            varying vec2 v_uv;
            void main() {
                gl_Position = uTransformationMatrix * aFramePosition;
                v_uv = (uTexTransformationMatrix * aFramePosition).xy;
            }
        """.trimIndent()

        private val PASSTHROUGH_VERTEX_SHADER = """
            attribute vec4 aFramePosition;
            varying vec2 v_uv;
            void main() {
                gl_Position = aFramePosition;
                v_uv = aFramePosition.xy * 0.5 + 0.5;
            }
        """.trimIndent()

        private val PASSTHROUGH_FRAGMENT_SHADER = """
            precision mediump float;
            varying vec2 v_uv;
            uniform sampler2D u_tex;
            void main() {
                gl_FragColor = texture2D(u_tex, v_uv);
            }
        """.trimIndent()
    }
}
