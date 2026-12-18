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
import com.apexstudio.app.domain.model.PinSwayMath
import com.apexstudio.app.domain.model.PinSwaySettings

/**
 * Pin & Sway warp: each pin pulls the picture around it with a smooth
 * falloff, so the area near a pin follows it and the rest of the frame
 * eases back to rest. A "Still" pin (zero pull) dilutes its
 * neighbours' pull, holding its part of the picture steady.
 *
 * This ONE effect runs in the live preview and in both export paths —
 * preview/export parity is by construction, not by matching two
 * implementations. Pin positions come from [PinSwayMath], the same
 * pure maths the editor canvas uses to draw the pin markers.
 *
 * [settingsProvider] is read every frame so dragging a pin or tapping
 * a sway style updates the preview without rebuilding the player's
 * effect chain. [clipLocalMsAtPresentationTimeUs] maps the frame clock
 * (which differs between preview, project export and single-clip
 * export) into clip-local output time; callers own that mapping, the
 * same split the mask effect uses.
 */
@UnstableApi
class PinSwayGlEffect(
    private val settingsProvider: () -> PinSwaySettings,
    private val clipLocalMsAtPresentationTimeUs: (Long) -> Long
) : GlEffect {

    override fun toGlShaderProgram(
        context: android.content.Context,
        useHdr: Boolean
    ): GlShaderProgram = PinSwayShaderProgram(
        settingsProvider, clipLocalMsAtPresentationTimeUs, useHdr
    )

    companion object {
        private const val TEXTURE_POOL_CAPACITY = 4

        // Must match GLSL array sizes and PinSwaySettings.MAX_PINS.
        private const val MAX_PINS = PinSwaySettings.MAX_PINS

        /**
         * Build the effect, or null when it would move nothing (no
         * pins, or every pin Still with no remembered spots) — a
         * no-op node in the chain would only cost a full-frame pass.
         */
        fun fromSettings(
            settings: PinSwaySettings?,
            clipLocalMsAtPresentationTimeUs: (Long) -> Long
        ): PinSwayGlEffect? {
            if (settings == null || !settings.hasMovement) return null
            return PinSwayGlEffect({ settings }, clipLocalMsAtPresentationTimeUs)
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

        // Inverse warp: for each output pixel, blend every pin's pull
        // by a gaussian falloff around the pin's current spot, then
        // sample the source shifted back by that pull — so picture
        // content moves WITH the pin. Distances are aspect-corrected
        // (frame-height units) so the falloff is round on any frame.
        //
        // The +0.30 in the denominator is what makes Still pins hold:
        // far from every pin the pull fades to zero, and a zero-pull
        // pin adds weight without pull, steadying its neighbourhood.
        // The 1.3 factor restores full pull at a lone pin's centre
        // (1 / (1 + 0.30) * 1.3 = 1).
        private val FRAGMENT_SHADER = """
            precision highp float;
            varying vec2 vTextureCoord;
            uniform sampler2D uTexSampler;
            uniform float uAspect;
            uniform float uPinN;
            // Float arrays, not vec2[]: GlProgram sets float arrays
            // with glUniform1fv (same constraint as MaskGlEffect).
            uniform float uPinX[$MAX_PINS];
            uniform float uPinY[$MAX_PINS];
            uniform float uPinDx[$MAX_PINS];
            uniform float uPinDy[$MAX_PINS];

            void main() {
                // Top-left origin, matching the editor canvas.
                vec2 p = vec2(vTextureCoord.x, 1.0 - vTextureCoord.y);
                vec2 pull = vec2(0.0);
                float weight = 0.0;
                float radius = 0.38;
                for (int i = 0; i < $MAX_PINS; i++) {
                    if (float(i) >= uPinN) break;
                    vec2 d = (p - vec2(uPinX[i], uPinY[i])) * vec2(uAspect, 1.0);
                    float w = exp(-dot(d, d) / (2.0 * radius * radius));
                    pull += w * vec2(uPinDx[i], uPinDy[i]);
                    weight += w;
                }
                vec2 disp = pull / (weight + 0.30) * 1.3;
                vec2 src = clamp(p - disp, vec2(0.0), vec2(1.0));
                gl_FragColor = texture2D(uTexSampler, vec2(src.x, 1.0 - src.y));
            }
        """.trimIndent()
    }

    @UnstableApi
    private class PinSwayShaderProgram(
        private val settingsProvider: () -> PinSwaySettings,
        private val clipLocalMsAtPresentationTimeUs: (Long) -> Long,
        useHdr: Boolean
    ) : BaseGlShaderProgram(useHdr, TEXTURE_POOL_CAPACITY) {

        private val glProgram: GlProgram
        private var aspect: Float = 16f / 9f

        init {
            glProgram = try {
                GlProgram(VERTEX_SHADER, FRAGMENT_SHADER)
            } catch (e: Exception) {
                throw VideoFrameProcessingException("Failed to compile pin sway shader", e)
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
            setPinUniforms(0L)
        }

        private fun setPinUniforms(clipLocalMs: Long) {
            val frames = PinSwayMath.framesAt(settingsProvider(), clipLocalMs)
            val count = minOf(frames.size, MAX_PINS)
            val xs = FloatArray(MAX_PINS)
            val ys = FloatArray(MAX_PINS)
            val dxs = FloatArray(MAX_PINS)
            val dys = FloatArray(MAX_PINS)
            for (i in 0 until count) {
                xs[i] = frames[i].x
                ys[i] = frames[i].y
                dxs[i] = frames[i].dx
                dys[i] = frames[i].dy
            }
            glProgram.setFloatsUniform("uPinX", xs)
            glProgram.setFloatsUniform("uPinY", ys)
            glProgram.setFloatsUniform("uPinDx", dxs)
            glProgram.setFloatsUniform("uPinDy", dys)
            glProgram.setFloatUniform("uPinN", count.toFloat())
            glProgram.setFloatUniform("uAspect", aspect)
        }

        override fun configure(inputWidth: Int, inputHeight: Int): Size {
            aspect = if (inputHeight > 0) inputWidth.toFloat() / inputHeight.toFloat() else 16f / 9f
            try {
                glProgram.use()
                glProgram.setFloatUniform("uAspect", aspect)
            } catch (e: Exception) {
                android.util.Log.w("PinSwayGlEffect", "PinSway GL configure failed; aspect uniform not applied", e)
            }
            return Size(inputWidth, inputHeight)
        }

        override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
            try {
                glProgram.use()
                setPinUniforms(
                    clipLocalMsAtPresentationTimeUs(presentationTimeUs).coerceAtLeast(0L)
                )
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
