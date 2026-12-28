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
import com.apexstudio.app.domain.model.CameraTrackingMath
import com.apexstudio.app.domain.model.CameraTrackingSettings

/**
 * Single shared GL stage for Camera Tracking (smooth virtual camera pan/zoom)
 * and synchronized Face Effects (Face Tracking, Studio Flash, Electric Scan,
 * Sound Wave, Glow Blur, Electricity, Lightening, Electric Flame).
 *
 * Runs identically in live preview AND both export paths (project composition
 * and single-clip export) so preview == export by construction.
 */
@UnstableApi
class CameraTrackingGlEffect(
    private val settingsProvider: () -> CameraTrackingSettings,
    private val clipLocalMsAtPresentationTimeUs: (Long) -> Long,
) : GlEffect {

    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram =
        CameraTrackingShaderProgram(settingsProvider, clipLocalMsAtPresentationTimeUs, useHdr)

    companion object {
        fun fromSettings(
            settings: CameraTrackingSettings?,
            clipLocalMsAtPresentationTimeUs: (Long) -> Long,
        ): CameraTrackingGlEffect? {
            if (settings == null || !settings.isActive) return null
            val snapshot = settings.sanitized()
            return CameraTrackingGlEffect({ snapshot }, clipLocalMsAtPresentationTimeUs)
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

        // Pure GLSL ES 2.0 (works cleanly across Android GPUs and SwiftShader/Mesa).
        private val FRAGMENT_SHADER = """
            precision highp float;
            varying vec2 vTextureCoord;
            uniform sampler2D uTexSampler;
            uniform vec4 uCropWindow;
            uniform vec2 uSubjectCenter;
            uniform vec2 uSubjectHalfSize;
            uniform float uTimeSec;
            uniform float uAspect;
            uniform float uEffectId;
            uniform float uEffectIntensity;
            uniform float uSubjectVisible;

            float hash21(vec2 p) {
                p = fract(p * vec2(123.34, 456.21));
                p += dot(p, p + 45.32);
                return fract(p.x * p.y);
            }

            float noise(vec2 p) {
                vec2 i = floor(p);
                vec2 f = fract(p);
                f = f * f * (3.0 - 2.0 * f);
                float a = hash21(i);
                float b = hash21(i + vec2(1.0, 0.0));
                float c = hash21(i + vec2(0.0, 1.0));
                float d = hash21(i + vec2(1.0, 1.0));
                return mix(mix(a, b, f.x), mix(c, d, f.x), f.y);
            }

            float fbm(vec2 p) {
                float v = 0.0;
                float a = 0.5;
                for (int i = 0; i < 4; i++) {
                    v += a * noise(p);
                    p *= 2.03;
                    a *= 0.5;
                }
                return v;
            }

            vec2 cropSampleUv(vec2 uv) {
                return vec2(
                    uCropWindow.x + uv.x * (uCropWindow.z - uCropWindow.x),
                    uCropWindow.y + uv.y * (uCropWindow.w - uCropWindow.y)
                );
            }

            vec3 sampleGlowBlur(vec2 uv, float amount) {
                float rx = 0.009 * amount;
                float ry = rx * max(uAspect, 0.5);
                vec3 acc = texture2D(uTexSampler, cropSampleUv(uv)).rgb * 0.24;
                acc += texture2D(uTexSampler, cropSampleUv(clamp(uv + vec2(rx, 0.0), 0.0, 1.0))).rgb * 0.11;
                acc += texture2D(uTexSampler, cropSampleUv(clamp(uv - vec2(rx, 0.0), 0.0, 1.0))).rgb * 0.11;
                acc += texture2D(uTexSampler, cropSampleUv(clamp(uv + vec2(0.0, ry), 0.0, 1.0))).rgb * 0.11;
                acc += texture2D(uTexSampler, cropSampleUv(clamp(uv - vec2(0.0, ry), 0.0, 1.0))).rgb * 0.11;
                acc += texture2D(uTexSampler, cropSampleUv(clamp(uv + vec2(rx * 0.72, ry * 0.72), 0.0, 1.0))).rgb * 0.08;
                acc += texture2D(uTexSampler, cropSampleUv(clamp(uv + vec2(-rx * 0.72, ry * 0.72), 0.0, 1.0))).rgb * 0.08;
                acc += texture2D(uTexSampler, cropSampleUv(clamp(uv + vec2(rx * 0.72, -ry * 0.72), 0.0, 1.0))).rgb * 0.08;
                acc += texture2D(uTexSampler, cropSampleUv(clamp(uv + vec2(-rx * 0.72, -ry * 0.72), 0.0, 1.0))).rgb * 0.08;
                return acc;
            }

            void main() {
                vec2 uv = vTextureCoord;
                vec2 srcUv = cropSampleUv(uv);
                vec4 baseSample = texture2D(uTexSampler, srcUv);
                vec3 color = baseSample.rgb;

                float strength = clamp(uEffectIntensity, 0.0, 1.0) * clamp(uSubjectVisible, 0.0, 1.0);
                if (strength <= 0.002) {
                    gl_FragColor = vec4(color, baseSample.a);
                    return;
                }

                // Aspect-corrected coordinates relative to the tracked subject center.
                vec2 rel = uv - uSubjectCenter;
                vec2 aspRel = vec2(rel.x * uAspect, rel.y);
                vec2 boxHalf = vec2(max(uSubjectHalfSize.x, 0.03), max(uSubjectHalfSize.y, 0.04));
                vec2 nRel = rel / boxHalf;
                float ellipDist = length(nRel);
                vec2 absBox = abs(rel) - boxHalf;
                float rectDist = max(absBox.x, absBox.y);

                vec3 cyan = vec3(0.0, 0.90, 0.87);
                vec3 electricBlue = vec3(0.18, 0.65, 1.0);
                vec3 violet = vec3(0.62, 0.30, 1.0);
                vec3 warmWhite = vec3(1.0, 0.97, 0.90);

                if (uEffectId < 0.5) {
                    // 0: Face Tracking — crisp glowing corner brackets + micro crosshair reticle
                    float pad = 0.18;
                    vec2 bh = boxHalf * (1.0 + pad);
                    vec2 p = abs(rel);
                    float edgeX = abs(p.x - bh.x);
                    float edgeY = abs(p.y - bh.y);
                    float cornerLenX = bh.x * 0.36;
                    float cornerLenY = bh.y * 0.36;
                    float thickness = 0.0045;
                    float inVertCorner = step(edgeX, thickness) * step(bh.y - cornerLenY, p.y) * step(p.y, bh.y + thickness);
                    float inHorzCorner = step(edgeY, thickness) * step(bh.x - cornerLenX, p.x) * step(p.x, bh.x + thickness);
                    float bracket = max(inVertCorner, inHorzCorner);
                    float glow = exp(-abs(max(p.x - bh.x, p.y - bh.y)) * 45.0) * 0.22 *
                        step(p.x, bh.x + 0.04) * step(p.y, bh.y + 0.04);
                    // Subtle animated lock-on center tick
                    float tick = exp(-abs(length(aspRel) - 0.015) * 180.0) * (0.45 + 0.35 * sin(uTimeSec * 4.5));
                    // Inner box outline very faint
                    float outline = exp(-abs(max(p.x - bh.x, p.y - bh.y)) * 220.0) * 0.28 *
                        step(p.x, bh.x + 0.01) * step(p.y, bh.y + 0.01);
                    color += cyan * (bracket * 1.15 + glow + tick * 0.45 + outline) * strength;
                } else if (uEffectId < 1.5) {
                    // 1: Studio Flash — luminous key-light burst + subtle rim polish on subject
                    float pulse = 0.65 + 0.35 * pow(max(0.5 + 0.5 * sin(uTimeSec * 3.8), 0.0001), 2.5);
                    float key = exp(-dot(nRel * 0.72, nRel * 0.72));
                    float halo = exp(-max(ellipDist - 0.7, 0.0) * max(ellipDist - 0.7, 0.0) * 4.2) * 0.55;
                    float vignette = smoothstep(2.4, 0.9, ellipDist);
                    color = mix(color * (0.86 + 0.14 * vignette), color * 1.18 + warmWhite * 0.22, key * pulse * strength * 0.55);
                    color += mix(warmWhite, cyan, 0.25) * halo * pulse * strength * 0.42;
                } else if (uEffectId < 2.5) {
                    // 2: Electric Scan — horizontal laser scanline sweeping across tracked subject
                    float sweep = fract(uTimeSec * 0.65);
                    float scanY = mix(-1.12, 1.12, sweep);
                    float dy = abs(nRel.y - scanY);
                    float insideX = smoothstep(1.22, 0.98, abs(nRel.x));
                    float insideY = smoothstep(1.25, 0.95, abs(nRel.y));
                    float line = exp(-dy * 24.0) * insideX * insideY;
                    float trail = smoothstep(0.45, 0.0, nRel.y - scanY) * step(scanY, nRel.y) * 0.30 * insideX * insideY;
                    float grid = (0.5 + 0.5 * sin(nRel.y * 42.0)) * 0.08 * insideX * insideY;
                    float frame = exp(-abs(rectDist) * 140.0) * 0.35;
                    color += cyan * (line * 1.35 + trail + grid + frame) * strength;
                    color += warmWhite * exp(-dy * 75.0) * insideX * insideY * strength * 0.65;
                } else if (uEffectId < 3.5) {
                    // 3: Sound Wave — expanding concentric pulsing rings synced around subject
                    float d = length(vec2(nRel.x, nRel.y * 0.88));
                    float wave = 0.0;
                    for (int i = 0; i < 3; i++) {
                        float fi = float(i);
                        float radius = 0.72 + fract(uTimeSec * 0.58 + fi * 0.333) * 1.45;
                        float fade = 1.0 - smoothstep(0.72, 2.15, radius);
                        float ring = exp(-abs(d - radius) * 26.0) * fade;
                        wave += ring;
                    }
                    vec3 ringColor = mix(cyan, violet, smoothstep(0.8, 2.0, d));
                    color += ringColor * wave * strength * 1.05;
                    color += warmWhite * wave * wave * strength * 0.32;
                } else if (uEffectId < 4.5) {
                    // 4: Glow Blur — genuine dreamy radial blur outside subject + luminous halo
                    float blurMask = smoothstep(0.85, 1.48, ellipDist);
                    vec3 blurred = sampleGlowBlur(uv, 1.0);
                    color = mix(color, blurred, blurMask * strength * 0.88);
                    float halo = exp(-(ellipDist - 1.02) * (ellipDist - 1.02) * 9.0);
                    color += mix(cyan, warmWhite, 0.55) * halo * strength * 0.34;
                } else if (uEffectId < 5.5) {
                    // 5: Electricity — crackling electric arcs hugging the tracked subject perimeter
                    float ang = atan(nRel.y, nRel.x);
                    float t = uTimeSec * 7.5;
                    float jitter1 = (fbm(vec2(ang * 4.5 + t, floor(t * 2.0) * 0.37)) - 0.5) * 0.42;
                    float jitter2 = (fbm(vec2(ang * 8.0 - t * 1.3, 1.7 + floor(t * 3.0) * 0.21)) - 0.5) * 0.28;
                    float r1 = 1.08 + jitter1;
                    float r2 = 1.24 + jitter2;
                    float arc1 = exp(-abs(ellipDist - r1) * 34.0);
                    float arc2 = exp(-abs(ellipDist - r2) * 44.0) * 0.85;
                    float sparks = smoothstep(0.76, 0.96, noise(vec2(ang * 14.0, t * 2.5))) *
                        exp(-abs(ellipDist - 1.15) * 10.0);
                    color += electricBlue * (arc1 * 1.15 + arc2 * 0.95 + sparks * 0.7) * strength;
                    color += warmWhite * pow(max(max(arc1, arc2), 0.0001), 2.2) * strength * 0.95;
                } else if (uEffectId < 6.5) {
                    // 6: Lightening — crisp jagged lightning bolts striking across the subject frame
                    float flashPeriod = fract(uTimeSec * 0.85);
                    float burst = exp(-flashPeriod * 4.5) * 0.85 + 0.32;
                    float bolt = 0.0;
                    for (int b = 0; b < 2; b++) {
                        float fb = float(b);
                        float side = (b == 0) ? -1.0 : 1.0;
                        float seed = floor(uTimeSec * 9.0) * 1.7 + fb * 13.1;
                        float yPos = nRel.y;
                        float targetX = side * 0.82 + (fbm(vec2(yPos * 3.8 + seed, seed * 0.4)) - 0.5) * 0.95;
                        float dx = abs(nRel.x - targetX);
                        float inRange = smoothstep(1.9, 1.2, abs(yPos));
                        bolt += exp(-dx * 48.0) * inRange;
                    }
                    float rim = exp(-abs(ellipDist - 1.05) * 16.0) * 0.35 * burst;
                    color += mix(electricBlue, violet, 0.35) * (bolt * 1.2 + rim) * strength;
                    color += warmWhite * pow(max(min(bolt, 1.0), 0.0001), 1.8) * strength * 1.05;
                    color += electricBlue * 0.09 * burst * smoothstep(2.0, 0.2, ellipDist) * strength;
                } else {
                    // 7: Electric Flame — rising cyan-to-violet plasma flame aura around subject
                    float rise = uTimeSec * 3.2;
                    // Flames stretch slightly upward around the contour.
                    vec2 flameCoord = vec2(nRel.x * 1.3, (nRel.y + 0.25) * 1.15);
                    float f1 = fbm(vec2(flameCoord.x * 3.2, flameCoord.y * 2.2 - rise));
                    float f2 = fbm(vec2(flameCoord.x * 5.4 + 2.1, flameCoord.y * 3.6 - rise * 1.45));
                    float flameNoise = f1 * 0.65 + f2 * 0.35;
                    float band = smoothstep(0.65, 1.05, ellipDist) * smoothstep(1.85, 0.92, ellipDist);
                    float tongue = smoothstep(0.30, 0.72, flameNoise + (1.35 - ellipDist) * 0.36);
                    float intensity = band * tongue;
                    // Upper edge burns hotter than lower edge (GL bottom-left UV: +y is up).
                    vec3 flameCol = mix(violet, cyan, smoothstep(0.15, 0.68, intensity));
                    flameCol = mix(flameCol, warmWhite, smoothstep(0.68, 0.95, intensity));
                    color += flameCol * intensity * strength * 1.35;
                }

                gl_FragColor = vec4(clamp(color, 0.0, 1.0), baseSample.a);
            }
        """.trimIndent()
    }

    @UnstableApi
    private class CameraTrackingShaderProgram(
        private val settingsProvider: () -> CameraTrackingSettings,
        private val clipLocalMsAtPresentationTimeUs: (Long) -> Long,
        useHdr: Boolean,
    ) : BaseGlShaderProgram(useHdr, 4) {

        private val glProgram = try {
            GlProgram(VERTEX_SHADER, FRAGMENT_SHADER)
        } catch (e: Exception) {
            throw VideoFrameProcessingException("Failed to compile camera tracking shader", e)
        }

        private var outputAspect: Float = 16f / 9f

        init {
            glProgram.setBufferAttribute(
                "aFramePosition",
                GlUtil.getNormalizedCoordinateBounds(),
                GlUtil.HOMOGENEOUS_COORDINATE_VECTOR_SIZE,
            )
            glProgram.setFloatsUniform("uTransformationMatrix", GlUtil.create4x4IdentityMatrix())
            glProgram.setFloatsUniform(
                "uTexTransformationMatrix",
                floatArrayOf(
                    0.5f, 0f, 0f, 0f,
                    0f, 0.5f, 0f, 0f,
                    0f, 0f, 1f, 0f,
                    0.5f, 0.5f, 0f, 1f,
                ),
            )
        }

        override fun configure(inputWidth: Int, inputHeight: Int): Size {
            outputAspect = if (inputHeight > 0) inputWidth.toFloat() / inputHeight.toFloat() else 16f / 9f
            return Size(inputWidth.coerceAtLeast(1), inputHeight.coerceAtLeast(1))
        }

        override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
            try {
                val settings = settingsProvider().sanitized()
                val clipLocalMs = clipLocalMsAtPresentationTimeUs(presentationTimeUs).coerceAtLeast(0L)
                val frame = CameraTrackingMath.interpolateAt(settings, clipLocalMs)

                glProgram.use()
                glProgram.setSamplerTexIdUniform("uTexSampler", inputTexId, 0)

                val crop = if (settings.isActive) frame.cropWindow else CameraTrackingMath.cropWindowFor(0.5f, 0.5f, 1f)
                // Domain uses top-left origin; GL texture v has bottom-left origin.
                glProgram.setFloatsUniform(
                    "uCropWindow",
                    floatArrayOf(crop.left, 1f - crop.bottom, crop.right, 1f - crop.top),
                )
                glProgram.setFloatsUniform(
                    "uSubjectCenter",
                    floatArrayOf(frame.outputSubjectCenterX, 1f - frame.outputSubjectCenterY),
                )
                glProgram.setFloatsUniform(
                    "uSubjectHalfSize",
                    floatArrayOf(frame.outputSubjectHalfW, frame.outputSubjectHalfH),
                )
                glProgram.setFloatUniform("uTimeSec", clipLocalMs / 1000f)
                glProgram.setFloatUniform("uAspect", outputAspect.coerceIn(0.3f, 3.5f))
                glProgram.setFloatUniform("uEffectId", settings.effectStyle.shaderIndex.toFloat())
                glProgram.setFloatUniform(
                    "uEffectIntensity",
                    if (settings.isActive) settings.effectIntensity else 0f,
                )
                glProgram.setFloatUniform(
                    "uSubjectVisible",
                    if (settings.isActive && frame.subjectVisible) 1f else 0f,
                )
                glProgram.bindAttributesAndUniforms()
                GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
            } catch (e: GlUtil.GlException) {
                throw VideoFrameProcessingException(e, presentationTimeUs)
            }
        }

        override fun release() {
            super.release()
            glProgram.delete()
        }
    }
}
