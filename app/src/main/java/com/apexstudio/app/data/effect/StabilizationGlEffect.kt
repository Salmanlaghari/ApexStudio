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
import com.apexstudio.app.data.stabilization.StabilizationCache
import com.apexstudio.app.data.stabilization.StabilizationTrack
import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.domain.model.MediaClip

/**
 * Media3 [GlEffect] applying gyro-stabilization correction transforms:
 * per frame it looks up the correction for the frame's source timestamp
 * and inverse-maps the output frame through rotation (roll), translation
 * (pitch/yaw) and the track's auto-zoom crop.
 *
 * The preview IS the corrected, cropped view — the same shader and the
 * same track run in export, so there is no framing surprise.
 *
 * Timestamp conventions mirror [FaceCropRenderConfig] exactly:
 * preview PTS are source-absolute; export PTS are clipped source time
 * (before speed effects) and need [StabilizationRenderConfig.trimStartMs]
 * added.
 */
@UnstableApi
class StabilizationGlEffect private constructor(
    private val config: StabilizationRenderConfig
) : GlEffect {

    override fun toGlShaderProgram(context: android.content.Context, useHdr: Boolean): GlShaderProgram =
        StabilizationShaderProgram(config, useHdr)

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
            uniform float uRotationRad;
            uniform vec2 uTranslate;
            uniform float uZoom;
            void main() {
                vec2 centered = vTextureCoord - vec2(0.5);
                vec2 shifted = centered / max(uZoom, 1.0) - uTranslate;
                float c = cos(uRotationRad);
                float s = sin(uRotationRad);
                vec2 rotated = mat2(c, -s, s, c) * shifted;
                vec2 srcUv = rotated + vec2(0.5);
                vec3 black = vec3(0.0);
                vec3 sampled = texture2D(uTexSampler, clamp(srcUv, 0.0, 1.0)).rgb;
                float inside = step(0.0, srcUv.x) * step(srcUv.x, 1.0) *
                               step(0.0, srcUv.y) * step(srcUv.y, 1.0);
                gl_FragColor = vec4(mix(black, sampled, inside), 1.0);
            }
        """.trimIndent()

        @JvmStatic
        fun forPreview(config: StabilizationRenderConfig): StabilizationGlEffect =
            StabilizationGlEffect(config.previewConfig())

        @JvmStatic
        fun forExport(config: StabilizationRenderConfig): StabilizationGlEffect =
            StabilizationGlEffect(config.exportConfig())
    }

    @UnstableApi
    private class StabilizationShaderProgram(
        private val config: StabilizationRenderConfig,
        useHdr: Boolean
    ) : BaseGlShaderProgram(useHdr, STAB_TEXTURE_POOL_CAPACITY) {

        private val glProgram: GlProgram = try {
            GlProgram(VERTEX_SHADER, FRAGMENT_SHADER)
        } catch (e: Exception) {
            throw VideoFrameProcessingException("Failed to compile stabilization shader", e)
        }

        init {
            glProgram.setBufferAttribute(
                "aFramePosition",
                GlUtil.getNormalizedCoordinateBounds(),
                GlUtil.HOMOGENEOUS_COORDINATE_VECTOR_SIZE
            )
            glProgram.setFloatsUniform("uTransformationMatrix", GlUtil.create4x4IdentityMatrix())
            glProgram.setFloatsUniform("uTexTransformationMatrix", STAB_TEX_MATRIX)
        }

        override fun configure(inputWidth: Int, inputHeight: Int): Size {
            // Zoom is internal sampling; output size is unchanged so
            // downstream stages see the geometry they expect.
            return Size(inputWidth, inputHeight)
        }

        override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
            try {
                val k = config.track.transformAt(config.sourceTimestampMs(presentationTimeUs))
                glProgram.use()
                glProgram.setSamplerTexIdUniform("uTexSampler", inputTexId, 0)
                // The shader's mat2(c, -s, s, c) applies R(-theta):
                // inverse sampling of the +theta correction rotation.
                val rad = k.rotationDeg * Math.PI.toFloat() / 180f
                glProgram.setFloatUniform("uRotationRad", rad)
                glProgram.setFloatsUniform("uTranslate", floatArrayOf(k.translateX, k.translateY))
                glProgram.setFloatUniform("uZoom", config.track.zoom)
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

/**
 * Shared clip-selection and timestamp contract for stabilization,
 * mirroring [FaceCropRenderConfig].
 */
@UnstableApi
data class StabilizationRenderConfig(
    val track: StabilizationTrack,
    val trimStartMs: Long = 0L,
    val trimEndMs: Long = 0L,
    /** true for preview source-absolute PTS; false for clipped source PTS BEFORE export speed. */
    val ptsAreSourceAbsolute: Boolean = false
) {
    init {
        require(trimStartMs >= 0L)
        require(trimEndMs == 0L || trimEndMs >= trimStartMs)
    }

    fun sourceTimestampMs(presentationTimeUs: Long): Long {
        val ptsMs = presentationTimeUs.coerceAtLeast(0L) / 1_000L
        if (ptsAreSourceAbsolute) return ptsMs
        val maxOffset = if (trimEndMs > trimStartMs) trimEndMs - trimStartMs else Long.MAX_VALUE - trimStartMs
        return trimStartMs + ptsMs.coerceAtMost(maxOffset)
    }

    fun previewConfig(): StabilizationRenderConfig = copy(ptsAreSourceAbsolute = true)
    fun exportConfig(): StabilizationRenderConfig = copy(ptsAreSourceAbsolute = false)

    companion object {
        /** Main-track video only, stabilization enabled, track available in cache. */
        @JvmStatic
        fun forMainVideo(clip: MediaClip?): StabilizationRenderConfig? {
            val target = clip?.takeIf {
                it.type == ClipType.VIDEO && it.trackIndex == 0 && it.stabilization.enabled
            } ?: return null
            val track = StabilizationCache.trackFor(
                target.id, target.uri, target.stabilization.smoothness,
                target.stabilization.mode
            ) ?: return null
            if (track.isIdentity) return null
            return StabilizationRenderConfig(track, target.trimStartMs, target.trimEndMs)
        }
    }
}

/**
 * Single construction point for the stabilization effect (the
 * BeautyGlEffectFactory pattern): preview and both export paths build
 * the effect through here, so parity is by construction. Returns null
 * — no effect node, zero cost — unless the clip has stabilization
 * enabled AND an analyzed, non-identity track is cached.
 */
@UnstableApi
object StabilizationGlEffectFactory {
    fun createForPreview(clip: MediaClip?): GlEffect? =
        StabilizationRenderConfig.forMainVideo(clip)?.let { StabilizationGlEffect.forPreview(it) }

    fun createForExport(clip: MediaClip?): GlEffect? =
        StabilizationRenderConfig.forMainVideo(clip)?.let { StabilizationGlEffect.forExport(it) }

    /** Selected-clip export variant: the flat ExportConfig carries settings + clip id, not the clip. */
    fun createForExport(
        settings: com.apexstudio.app.domain.model.StabilizationSettings,
        clipId: String?,
        sourceKey: String,
        trimStartMs: Long,
        trimEndMs: Long
    ): GlEffect? {
        if (!settings.enabled || clipId == null) return null
        val track = StabilizationCache.trackFor(
            clipId, sourceKey, settings.smoothness, settings.mode
        ) ?: return null
        if (track.isIdentity) return null
        return StabilizationGlEffect.forExport(
            StabilizationRenderConfig(track, trimStartMs, trimEndMs)
        )
    }
}

private const val STAB_TEXTURE_POOL_CAPACITY = 4

private val STAB_TEX_MATRIX = floatArrayOf(
    0.5f, 0f, 0f, 0f,
    0f, 0.5f, 0f, 0f,
    0f, 0f, 1f, 0f,
    0.5f, 0.5f, 0f, 1f
)
