package com.apexstudio.app.data.effect

import android.content.Context
import android.graphics.Bitmap
import android.opengl.GLES20
import android.opengl.GLUtils
import androidx.media3.common.VideoFrameProcessingException
import androidx.media3.common.util.GlProgram
import androidx.media3.common.util.GlUtil
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BaseGlShaderProgram
import androidx.media3.effect.GlEffect
import androidx.media3.effect.GlShaderProgram
import com.apexstudio.app.domain.model.WatermarkLayout
import com.apexstudio.app.domain.model.WatermarkSettings

/**
 * Bakes the ApexStudio PNG watermark into the exported video, frame by frame.
 *
 * The same rendered design bitmap the editor preview draws is uploaded once as
 * a GL texture and composited over every frame at the geometry and animation
 * state produced by [WatermarkLayout.imageBox], [WatermarkLayout.origin] and
 * [WatermarkLayout.frameState]. Preview and export therefore share one source
 * of truth for design, position, size, opacity and animation.
 *
 * Replaces the old static BitmapOverlay, which placed the image with an
 * inverted Y anchor and could not animate (Prince, 2 Jan 2027).
 */
@UnstableApi
class WatermarkGlEffect(
    context: Context,
    private val sourceBitmap: Bitmap,
    private val settings: WatermarkSettings,
    private val aspectRatio: Float
) : GlEffect {

    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram =
        WatermarkShaderProgram(sourceBitmap, settings, useHdr)

    @UnstableApi
    private class WatermarkShaderProgram(
        sourceBitmap: Bitmap,
        private val settings: WatermarkSettings,
        useHdr: Boolean
    ) : BaseGlShaderProgram(useHdr, TEXTURE_POOL_CAPACITY) {

        private val glProgram: GlProgram
        private val watermarkTextureId: Int
        private val bitmapAspect: Float =
            (sourceBitmap.width.toFloat() / sourceBitmap.height.coerceAtLeast(1).toFloat())
                .coerceIn(0.2f, 8f)

        init {
            glProgram = try {
                GlProgram(VERTEX_SHADER, FRAGMENT_SHADER)
            } catch (e: Exception) {
                throw VideoFrameProcessingException("Failed to compile watermark shader", e)
            }
            glProgram.setBufferAttribute(
                "aFramePosition",
                GlUtil.getNormalizedCoordinateBounds(),
                GlUtil.HOMOGENEOUS_COORDINATE_VECTOR_SIZE
            )
            glProgram.setFloatsUniform("uTransformationMatrix", GlUtil.create4x4IdentityMatrix())
            val texMatrix = floatArrayOf(
                0.5f, 0f, 0f, 0f,
                0f, 0.5f, 0f, 0f,
                0f, 0f, 1f, 0f,
                0.5f, 0.5f, 0f, 1f
            )
            glProgram.setFloatsUniform("uTexTransformationMatrix", texMatrix)
            if (sourceBitmap.isRecycled) {
                throw VideoFrameProcessingException("Watermark bitmap is unavailable")
            }
            val tex = IntArray(1)
            GLES20.glGenTextures(1, tex, 0)
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0 + WATERMARK_TEXTURE_UNIT)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tex[0])
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
            GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, sourceBitmap, 0)
            GlUtil.checkGlError()
            watermarkTextureId = tex[0]
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        }

        override fun configure(inputWidth: Int, inputHeight: Int): Size =
            Size(inputWidth, inputHeight)

        override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
            try {
                val timeMs = presentationTimeUs / 1_000L
                val state = WatermarkLayout.frameState(settings, timeMs)
                val (baseW, baseH) = WatermarkLayout.imageBox(settings.size, bitmapAspect)
                val boxW = (baseW * state.scale).coerceIn(0.01f, 3f)
                val boxH = (baseH * state.scale).coerceIn(0.01f, 3f)
                val (baseOriginX, baseOriginY) =
                    WatermarkLayout.origin(settings.position, settings.padding, boxW, boxH)
                val originX = baseOriginX + state.translateX
                val originY = baseOriginY
                glProgram.use()
                glProgram.setSamplerTexIdUniform("uTexSampler", inputTexId, 0)
                glProgram.setSamplerTexIdUniform(
                    "uWatermarkSampler", watermarkTextureId, WATERMARK_TEXTURE_UNIT
                )
                glProgram.setFloatsUniform("uRect", floatArrayOf(originX, originY, boxW, boxH))
                glProgram.setFloatUniform("uAlpha", state.alpha.coerceIn(0f, 1f))
                glProgram.bindAttributesAndUniforms()
                GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
                GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
            } catch (e: GlUtil.GlException) {
                throw VideoFrameProcessingException(e, presentationTimeUs)
            }
        }

        override fun release() {
            try {
                super.release()
            } finally {
                runCatching { glProgram.delete() }
                if (watermarkTextureId != 0) {
                    runCatching { GLES20.glDeleteTextures(1, intArrayOf(watermarkTextureId), 0) }
                }
            }
        }
    }

    companion object {
        private const val TEXTURE_POOL_CAPACITY = 4
        private const val WATERMARK_TEXTURE_UNIT = 1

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
            uniform sampler2D uWatermarkSampler;
            uniform vec4 uRect;
            uniform float uAlpha;
            void main() {
                vec4 video = texture2D(uTexSampler, vTextureCoord);
                vec2 frameUv = vec2(vTextureCoord.x, 1.0 - vTextureCoord.y);
                vec2 q = (frameUv - uRect.xy) / max(uRect.zw, vec2(0.00001));
                if (q.x >= 0.0 && q.x <= 1.0 && q.y >= 0.0 && q.y <= 1.0 && uAlpha > 0.001) {
                    vec4 wm = texture2D(uWatermarkSampler, q) * uAlpha;
                    vec3 outRgb = wm.rgb + video.rgb * (1.0 - wm.a);
                    gl_FragColor = vec4(outRgb, video.a);
                } else {
                    gl_FragColor = video;
                }
            }
        """.trimIndent()
    }
}
