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
import com.apexstudio.app.domain.model.BeautySettings

/**
 * Face geometry for [BeautyGlEffect], in GL UV space (origin bottom-left,
 * Y flipped relative to image pixel coordinates).
 *
 * [bounds] is (left, bottom, right, top); [leftEye]/[rightEye] are (x, y)
 * points. When [present] is false the shader is a pure passthrough.
 */
data class BeautyFaceUniforms(
    val present: Boolean,
    val bounds: FloatArray,
    val leftEye: FloatArray,
    val rightEye: FloatArray
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is BeautyFaceUniforms) return false
        return present == other.present &&
            bounds.contentEquals(other.bounds) &&
            leftEye.contentEquals(other.leftEye) &&
            rightEye.contentEquals(other.rightEye)
    }

    override fun hashCode(): Int {
        var result = present.hashCode()
        result = 31 * result + bounds.contentHashCode()
        result = 31 * result + leftEye.contentHashCode()
        result = 31 * result + rightEye.contentHashCode()
        return result
    }

    companion object {
        /** No face: the shader short-circuits to a passthrough. */
        val ABSENT = BeautyFaceUniforms(
            present = false,
            bounds = floatArrayOf(0f, 0f, 1f, 1f),
            leftEye = floatArrayOf(0.38f, 0.6f),
            rightEye = floatArrayOf(0.62f, 0.6f)
        )
    }
}

/**
 * Beauty filter for the Media3 GL pipeline (preview + both export paths use
 * this exact effect via [BeautyGlEffectFactory], so preview/export parity is
 * by construction).
 *
 * Single-pass shader: an elliptical face mask multiplied by a YCbCr skin
 * chroma mask gates a 3x3 bilateral skin smoothing and a masked whitening
 * lift; a small unsharp mask sharpens inside ellipses around the eyes.
 * Face geometry comes from one representative frame per clip (see
 * `BeautyFaceCache`) — there is no per-frame tracking and no reshaping.
 */
@UnstableApi
class BeautyGlEffect(
    private val settings: BeautySettings,
    private val face: BeautyFaceUniforms,
    // Live slider values for preview: read per frame so dragging
    // Glow/Lips/Teeth/Warmth updates the picture without reinstalling
    // the GL chain (which stop/re-prepares the decoder). Export passes
    // no provider and renders the fixed [settings] snapshot.
    private val settingsProvider: (() -> BeautySettings)? = null
) : GlEffect {

    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram {
        return BeautyShaderProgram(settings, face, useHdr, settingsProvider)
    }

    @UnstableApi
    private class BeautyShaderProgram(
        private val settings: BeautySettings,
        private val face: BeautyFaceUniforms,
        useHdr: Boolean,
        private val settingsProvider: (() -> BeautySettings)? = null
    ) : BaseGlShaderProgram(useHdr, TEXTURE_POOL_CAPACITY) {

        private val glProgram: GlProgram
        private var texelX: Float = 0f
        private var texelY: Float = 0f

        init {
            glProgram = try {
                GlProgram(VERTEX_SHADER, FRAGMENT_SHADER)
            } catch (e: Exception) {
                throw VideoFrameProcessingException("Failed to compile BeautyGlEffect shader", e)
            }

            glProgram.setBufferAttribute(
                "aFramePosition",
                GlUtil.getNormalizedCoordinateBounds(),
                GlUtil.HOMOGENEOUS_COORDINATE_VECTOR_SIZE
            )
            val identity = GlUtil.create4x4IdentityMatrix()
            glProgram.setFloatsUniform("uTransformationMatrix", identity)
            // NDC [-1,1] -> UV [0,1]; same mapping ColorMatrixGlEffect uses.
            val texMatrix = floatArrayOf(
                0.5f, 0f, 0f, 0f,
                0f, 0.5f, 0f, 0f,
                0f, 0f, 1f, 0f,
                0.5f, 0.5f, 0f, 1f
            )
            glProgram.setFloatsUniform("uTexTransformationMatrix", texMatrix)
        }

        override fun configure(inputWidth: Int, inputHeight: Int): Size {
            if (inputWidth > 0 && inputHeight > 0) {
                texelX = 1f / inputWidth
                texelY = 1f / inputHeight
            }
            return Size(inputWidth, inputHeight)
        }

        override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
            try {
                glProgram.use()
                glProgram.setSamplerTexIdUniform("uTexSampler", inputTexId, 0)
                val live = settingsProvider?.invoke() ?: settings
                glProgram.setFloatUniform("uSkinSmooth", live.skinSmooth.coerceIn(0f, 1f))
                glProgram.setFloatUniform("uWhiten", live.whiten.coerceIn(0f, 1f))
                glProgram.setFloatUniform("uEyeSharpen", live.eyeSharpen.coerceIn(0f, 1f))
                glProgram.setFloatUniform("uGlow", live.glow.coerceIn(0f, 1f))
                glProgram.setFloatUniform("uLips", live.lips.coerceIn(0f, 1f))
                glProgram.setFloatUniform("uTeeth", live.teeth.coerceIn(0f, 1f))
                glProgram.setFloatUniform("uWarmth", live.warmth.coerceIn(0f, 1f))
                glProgram.setFloatUniform("uPortraitBlur", live.portraitBlur.coerceIn(0f, 1f))
                glProgram.setFloatUniform("uFacePresent", if (face.present) 1f else 0f)
                glProgram.setFloatsUniform("uFaceBounds", face.bounds)
                glProgram.setFloatsUniform("uLeftEye", face.leftEye)
                glProgram.setFloatsUniform("uRightEye", face.rightEye)
                glProgram.setFloatsUniform("uTexel", floatArrayOf(texelX, texelY))
                glProgram.bindAttributesAndUniforms()
                GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
            } catch (e: GlUtil.GlException) {
                throw VideoFrameProcessingException(e, presentationTimeUs)
            }
        }
    }

    companion object {
        private const val TEXTURE_POOL_CAPACITY = 4

        const val VERTEX_SHADER = """
            attribute vec4 aFramePosition;
            uniform mat4 uTransformationMatrix;
            uniform mat4 uTexTransformationMatrix;
            varying vec2 vTextureCoord;
            void main() {
                gl_Position = uTransformationMatrix * aFramePosition;
                vTextureCoord = (uTexTransformationMatrix * aFramePosition).xy;
            }
        """

        const val FRAGMENT_SHADER = """
            precision mediump float;
            varying vec2 vTextureCoord;
            uniform sampler2D uTexSampler;
            uniform float uSkinSmooth;
            uniform float uWhiten;
            uniform float uEyeSharpen;
            uniform float uGlow;
            uniform float uLips;
            uniform float uTeeth;
            uniform float uWarmth;
            uniform float uPortraitBlur;
            uniform float uFacePresent;
            uniform vec4 uFaceBounds;
            uniform vec2 uLeftEye;
            uniform vec2 uRightEye;
            uniform vec2 uTexel;

            float luma(vec3 c) {
                return dot(c, vec3(0.299, 0.587, 0.114));
            }

            // Bilateral weights: spatial falloff exp(-d^2 * SPATIAL_FALLOFF)
            // gives a 1-texel neighbour ~0.45 weight; the range term
            // exp(-dc^2 / RANGE_DENOM) uses 2*sigma_r^2 with sigma_r = 0.12,
            // so taps differing by more than ~0.12 in RGB contribute almost
            // nothing — that is what preserves edges while smoothing skin.
            const float SPATIAL_FALLOFF = 0.8;
            const float RANGE_DENOM = 0.0288;

            void main() {
                vec4 src = texture2D(uTexSampler, vTextureCoord);
                if (uFacePresent < 0.5) {
                    gl_FragColor = src;
                    return;
                }
                vec3 color = src.rgb;

                // Elliptical face mask from the detected bounds.
                vec2 faceCenter = vec2(
                    (uFaceBounds.x + uFaceBounds.z) * 0.5,
                    (uFaceBounds.y + uFaceBounds.w) * 0.5
                );
                vec2 faceRadii = vec2(
                    max((uFaceBounds.z - uFaceBounds.x) * 0.5, 0.001),
                    max((uFaceBounds.w - uFaceBounds.y) * 0.5, 0.001)
                );
                float faceDist = length((vTextureCoord - faceCenter) / faceRadii);
                // Written as 1.0 - smoothstep(lo, hi, x): smoothstep with
                // edge0 > edge1 is undefined behaviour in GLSL ES.
                float faceMask = 1.0 - smoothstep(0.8, 1.05, faceDist);

                // Prince Portrait background bokeh: an expanded subject
                // ellipse (face widened for hair/shoulders, centre shifted
                // down in GL y-up space) stays sharp; everything outside
                // it gets a wide disc blur. This is face-ellipse portrait
                // blur, NOT person segmentation: arms or a second person
                // far from the face ellipse will blur too. Same shader in
                // preview and export, so the result matches by construction.
                if (uPortraitBlur > 0.001) {
                    vec2 subjectCenter = vec2(faceCenter.x, faceCenter.y - faceRadii.y * 0.55);
                    vec2 subjectRadii = vec2(
                        max(faceRadii.x * 2.1, 0.10),
                        max(faceRadii.y * 2.0, 0.12)
                    );
                    float subjectDist = length((vTextureCoord - subjectCenter) / subjectRadii);
                    float subjectMask = 1.0 - smoothstep(0.82, 1.12, subjectDist);
                    float blurMix = (1.0 - subjectMask) * uPortraitBlur;
                    if (blurMix > 0.001) {
                        // Perf: 8 taps only for fragments outside the
                        // subject ellipse and only while portraitBlur > 0;
                        // subject/interior fragments skip it via blurMix.
                        // 8-tap disc: two rings (4 + 4) at radii scaled by
                        // strength. Radius in UV so it is resolution
                        // independent; ~0.028 UV at full strength is a
                        // strong daylight bokeh on a portrait frame.
                        float radius = 0.006 + 0.022 * uPortraitBlur;
                        vec3 blurred = src.rgb;
                        float wsum = 1.0;
                        for (int i = 0; i < 4; i++) {
                            float a = float(i) * 1.5707963 + 0.3926991;
                            vec2 dir = vec2(cos(a), sin(a));
                            blurred += texture2D(uTexSampler, vTextureCoord + dir * radius).rgb;
                            blurred += texture2D(uTexSampler, vTextureCoord + dir * radius * 0.55).rgb;
                            wsum += 2.0;
                        }
                        blurred /= wsum;
                        // Bokeh lift: blurred background slightly brighter
                        // and more saturated, like bright daylight behind
                        // the subject; subject pixels are untouched.
                        float bl = luma(blurred);
                        blurred = clamp(mix(vec3(bl), blurred, 1.18) * 1.06 + 0.015, 0.0, 1.0);
                        color = mix(color, blurred, clamp(blurMix, 0.0, 1.0));
                    }
                }

                // Skin chroma mask so hair and background inside the ellipse
                // are never smoothed. The box is a feathered hull around the
                // widely used YCbCr skin-tone cluster (Cb ~0.30..0.50,
                // Cr ~0.52..0.68 in normalized, 0.5-centred coordinates):
                // fully inside at Cb 0.31..0.43 / Cr 0.54..0.68, feathered
                // ~0.05 beyond the cluster on each side.
                float y = luma(color);
                float cb = 0.564 * (color.b - y) + 0.5;
                float cr = 0.713 * (color.r - y) + 0.5;
                float skinCb = smoothstep(0.26, 0.31, cb) * (1.0 - smoothstep(0.43, 0.48, cb));
                float skinCr = smoothstep(0.50, 0.54, cr) * (1.0 - smoothstep(0.68, 0.73, cr));
                float mask = faceMask * skinCb * skinCr;

                // 3x3 bilateral smoothing: spatial gaussian x range gaussian
                // keeps strong edges (jaw line, lips, brows) intact.
                vec3 sum = vec3(0.0);
                float wsum = 0.0;
                for (int i = -1; i <= 1; i++) {
                    for (int j = -1; j <= 1; j++) {
                        vec2 off = vec2(float(i), float(j));
                        vec3 tap = texture2D(uTexSampler, vTextureCoord + off * uTexel).rgb;
                        float ws = exp(-dot(off, off) * SPATIAL_FALLOFF);
                        float dc = distance(tap, color);
                        float wr = exp(-(dc * dc) / RANGE_DENOM);
                        float w = ws * wr;
                        sum += tap * w;
                        wsum += w;
                    }
                }
                vec3 bilateral = sum / max(wsum, 0.0001);
                float edgeFactor = clamp(1.0 - abs(luma(bilateral) - y) * 3.0, 0.0, 1.0);
                color = mix(color, bilateral, clamp(mask * uSkinSmooth * edgeFactor, 0.0, 1.0));

                // Whiten: lift masked skin toward white, slight desaturation.
                // The 1.15x gain + 0.06 bias brightens mid-tone skin without
                // clipping highlights; the 15% desaturation counteracts the
                // saturated orange cast a pure lift would produce.
                vec3 lifted = clamp(color * 1.15 + 0.06, 0.0, 1.0);
                color = mix(color, lifted, clamp(mask * uWhiten, 0.0, 1.0));
                color = mix(color, vec3(luma(color)), clamp(0.15 * uWhiten * mask, 0.0, 1.0));

                // Eye sharpen: unsharp mask inside small ellipses at the
                // eyes. The blur is a 4-tap cross at a 2-texel offset — a
                // cheap approximation of a small blur kernel; strength 1.5
                // balances visible detail against haloing; the ellipse
                // radius (10% of face width) covers eye + lashes. Written
                // as 1.0 - smoothstep(lo, hi, x): smoothstep with
                // edge0 > edge1 is undefined behaviour in GLSL ES.
                vec3 blur = (
                    texture2D(uTexSampler, vTextureCoord + vec2(uTexel.x * 2.0, 0.0)).rgb +
                    texture2D(uTexSampler, vTextureCoord - vec2(uTexel.x * 2.0, 0.0)).rgb +
                    texture2D(uTexSampler, vTextureCoord + vec2(0.0, uTexel.y * 2.0)).rgb +
                    texture2D(uTexSampler, vTextureCoord - vec2(0.0, uTexel.y * 2.0)).rgb
                ) * 0.25;
                float faceW = max(uFaceBounds.z - uFaceBounds.x, 0.001);
                vec2 eyeRadii = vec2(0.10 * faceW, 0.10 * faceW * (uTexel.x / max(uTexel.y, 0.000001)));
                float dl = length((vTextureCoord - uLeftEye) / eyeRadii);
                float dr = length((vTextureCoord - uRightEye) / eyeRadii);
                float eyeMask = max(1.0 - smoothstep(0.4, 1.0, dl), 1.0 - smoothstep(0.4, 1.0, dr));
                color = clamp(color + (color - blur) * (1.5 * uEyeSharpen * eyeMask), 0.0, 1.0);

                // Beauty Glow: dewy brightening on skin mask.
                vec3 dewy = clamp(color * 1.12 + vec3(0.05, 0.035, 0.02), 0.0, 1.0);
                color = mix(color, dewy, clamp(mask * uGlow * 0.8, 0.0, 1.0));
                // Warm tone + halki saturation, face area only.
                vec3 warm = clamp(color * vec3(1.0 + 0.10 * uWarmth, 1.0 + 0.02 * uWarmth, 1.0 - 0.10 * uWarmth), 0.0, 1.0);
                warm = mix(vec3(luma(warm)), warm, 1.0 + 0.12 * uWarmth);
                color = mix(color, clamp(warm, 0.0, 1.0), clamp(faceMask * uWarmth, 0.0, 1.0));
                // Lips: soft rose-red where lower-face pixels are already
                // red-dominant (no shape change, no mask drawn).
                float mouthY = faceCenter.y - faceRadii.y * 0.45;
                float mouthBand = (1.0 - smoothstep(0.10, 0.28, abs(vTextureCoord.y - mouthY) / max(faceRadii.y, 0.001)))
                    * (1.0 - smoothstep(0.35, 0.65, abs(vTextureCoord.x - faceCenter.x) / max(faceRadii.x, 0.001)));
                float redDom = smoothstep(0.02, 0.14, color.r - max(color.g, color.b));
                vec3 rose = clamp(vec3(color.r * 1.18 + 0.06, color.g * 0.82, color.b * 0.88), 0.0, 1.0);
                color = mix(color, rose, clamp(mouthBand * redDom * uLips * 0.85, 0.0, 1.0));
                // Teeth: subtle whitening of bright low-saturation pixels
                // in the mouth band only.
                float bright = smoothstep(0.55, 0.8, luma(color));
                float lowSat = 1.0 - smoothstep(0.08, 0.22, max(color.r, max(color.g, color.b)) - min(color.r, min(color.g, color.b)));
                vec3 white = clamp(color * 1.10 + 0.05, 0.0, 1.0);
                color = mix(color, white, clamp(mouthBand * bright * lowSat * uTeeth * 0.7, 0.0, 1.0));

                gl_FragColor = vec4(color, src.a);
            }
        """
    }
}
