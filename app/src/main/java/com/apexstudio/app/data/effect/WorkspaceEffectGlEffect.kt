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
import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.domain.model.WorkspaceEffect
import com.apexstudio.app.domain.model.WorkspaceEffectPresets
import com.apexstudio.app.domain.model.WorkspaceFilterPresetAdditions
import com.apexstudio.app.domain.model.hasValidParameters
import com.apexstudio.app.domain.model.isActiveAtSourceTime

/**
 * Deterministic ranged visual effect, shared by the ExoPlayer preview and Transformer export.
 * [WorkspaceEffect.startMs]/[WorkspaceEffect.endMs] are absolute source-media timestamps;
 * Preview PTS are source-absolute; export PTS are trim-relative before speed changes.
 * Export callers therefore supply the source trim offset. Windows are start-inclusive/end-exclusive.
 */
@UnstableApi
class WorkspaceEffectGlEffect(
    /** The stack row this stage renders; internal so tests can assert render order. */
    internal val effect: WorkspaceEffect,
    private val sourceTimeOffsetMs: Long = 0L,
    private val frameIntensityProvider: ((Long) -> Float)? = null,
    private val frameEffectProvider: ((Long) -> WorkspaceEffect?)? = null
) : GlEffect {
    init { require(sourceTimeOffsetMs >= 0L) }
    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram =
        WorkspaceShaderProgram(effect, sourceTimeOffsetMs, frameIntensityProvider, frameEffectProvider, useHdr)

    @UnstableApi
    private class WorkspaceShaderProgram(
        private val effect: WorkspaceEffect,
        private val sourceTimeOffsetMs: Long,
        private val frameIntensityProvider: ((Long) -> Float)?,
        private val frameEffectProvider: ((Long) -> WorkspaceEffect?)?,
        useHdr: Boolean
    ) : BaseGlShaderProgram(useHdr, TEXTURE_POOL_CAPACITY) {
        // Reusable uniform buffers: drawFrame runs per frame, so it must not
        // allocate FloatArrays for the preset/texel uniforms.
        private val gainUniform = FloatArray(3)
        private val offsetUniform = FloatArray(3)
        private val toneUniform = FloatArray(3)
        private val texelUniform = FloatArray(2)
        private var width = 1
        private var height = 1
        private val fallbackProgram: Boolean
        private val program: GlProgram

        init {
            val compiled = runCatching { GlProgram(VERTEX_SHADER, fragmentShaderSource()) }
            if (compiled.isSuccess) {
                program = compiled.getOrThrow()
                fallbackProgram = false
                program.setBufferAttribute(
                    "aFramePosition",
                    GlUtil.getNormalizedCoordinateBounds(),
                    GlUtil.HOMOGENEOUS_COORDINATE_VECTOR_SIZE
                )
                program.setFloatsUniform("uTransformationMatrix", GlUtil.create4x4IdentityMatrix())
                program.setFloatsUniform(
                    "uTexTransformationMatrix",
                    floatArrayOf(
                        0.5f, 0f, 0f, 0f,
                        0f, 0.5f, 0f, 0f,
                        0f, 0f, 1f, 0f,
                        0.5f, 0.5f, 0f, 1f
                    )
                )
            } else {
                // Graceful fallback: unsupported devices keep the plain source
                // frame instead of failing preview and export playback.
                program = try {
                    GlProgram(PASSTHROUGH_VERTEX_SHADER, PASSTHROUGH_FRAGMENT_SHADER)
                } catch (e: Exception) {
                    throw VideoFrameProcessingException(
                        "Failed to compile workspace effect shader",
                        compiled.exceptionOrNull() ?: e
                    )
                }
                fallbackProgram = true
                program.setBufferAttribute(
                    "aFramePosition",
                    GlUtil.getNormalizedCoordinateBounds(),
                    GlUtil.HOMOGENEOUS_COORDINATE_VECTOR_SIZE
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
                    program.setSamplerTexIdUniform("uTexSampler", inputTexId, 0)
                    program.bindAttributesAndUniforms()
                    GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
                    return
                }
                val sourceTimeMs = sourceTimeMs(presentationTimeUs, sourceTimeOffsetMs)
                val liveEffect = frameEffectProvider?.invoke(presentationTimeUs)
                    ?.takeIf { it.id == effect.id } ?: effect
                val enabled = liveEffect.isActiveAtSourceTime(sourceTimeMs)
                program.use()
                program.setSamplerTexIdUniform("uTexSampler", inputTexId, 0)
                program.setFloatUniform("uEnabled", if (enabled) 1f else 0f)
                val animatedIntensity = frameIntensityProvider?.invoke(presentationTimeUs)
                program.setFloatUniform("uIntensity", intensityForFrame(liveEffect.intensity, animatedIntensity))
                program.setFloatUniform("uExposure", liveEffect.exposure.takeIf { it.isFinite() }?.coerceIn(-2f, 2f) ?: 0f)
                program.setFloatUniform("uContrast", liveEffect.contrast.takeIf { it.isFinite() }?.coerceIn(0.5f, 1.5f) ?: 1f)
                program.setFloatUniform("uSaturation", liveEffect.saturation.takeIf { it.isFinite() }?.coerceIn(0f, 2f) ?: 1f)
                program.setFloatUniform("uBloom", liveEffect.bloom.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f)
                program.setFloatUniform("uGrain", liveEffect.grain.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f)
                program.setFloatUniform("uTemperature", liveEffect.temperature.takeIf { it.isFinite() }?.coerceIn(-1f, 1f) ?: 0f)
                // Dash Magnifier manual controls; non-finite persisted values
                // fall back to the centred-lens defaults, never to a black frame.
                program.setFloatUniform("uDashFactor", liveEffect.dashFactor.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0.5f)
                program.setFloatUniform("uDashVertical", liveEffect.dashVertical.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0.5f)
                program.setFloatUniform("uDashHorizontal", liveEffect.dashHorizontal.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0.5f)
                program.setFloatUniform("uDashBlur", liveEffect.dashBlur.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0.35f)
                program.setFloatUniform("uKind", kindFor(liveEffect.id).toFloat())
                val presetParameters = WorkspaceFilterPresetAdditions.find(liveEffect.id)?.parameters
                    ?: DownloadedWorkspaceFilters.find(liveEffect.id)?.parameters
                if (presetParameters != null) {
                    gainUniform[0] = presetParameters.gainR
                    gainUniform[1] = presetParameters.gainG
                    gainUniform[2] = presetParameters.gainB
                    offsetUniform[0] = presetParameters.offsetR
                    offsetUniform[1] = presetParameters.offsetG
                    offsetUniform[2] = presetParameters.offsetB
                    toneUniform[0] = presetParameters.contrast
                    toneUniform[1] = presetParameters.saturation
                    toneUniform[2] = presetParameters.gamma
                } else {
                    gainUniform[0] = 1f; gainUniform[1] = 1f; gainUniform[2] = 1f
                    offsetUniform[0] = 0f; offsetUniform[1] = 0f; offsetUniform[2] = 0f
                    toneUniform[0] = 1f; toneUniform[1] = 1f; toneUniform[2] = 1f
                }
                program.setFloatsUniform("uGain", gainUniform)
                program.setFloatsUniform("uOffset", offsetUniform)
                program.setFloatsUniform("uTone", toneUniform)
                val elapsedMs = if (sourceTimeMs >= liveEffect.startMs) sourceTimeMs - liveEffect.startMs else 0L
                program.setFloatUniform("uElapsed", (elapsedMs.coerceAtMost(86_400_000L) / 1_000f))
                texelUniform[0] = 1f / width
                texelUniform[1] = 1f / height
                program.setFloatsUniform("uTexel", texelUniform)
                program.setFloatUniform("uAspect", width.toFloat() / height.toFloat())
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
        private const val TEXTURE_POOL_CAPACITY = 4

        internal fun kindFor(id: String): Int = when (id) {
            WorkspaceEffectPresets.MONO -> 0
            WorkspaceEffectPresets.WARM -> 1
            WorkspaceEffectPresets.PIXELATE -> 2
            WorkspaceEffectPresets.SPLIT_2 -> 3
            WorkspaceEffectPresets.SPLIT_3 -> 4
            WorkspaceEffectPresets.CARTOON -> 5
            WorkspaceEffectPresets.BUBBLE -> 6
            WorkspaceEffectPresets.HEARTS -> 7
            WorkspaceEffectPresets.HEARTBEAT -> 8
            WorkspaceEffectPresets.ICE -> 9
            WorkspaceEffectPresets.FILTER_SOFT_WARM -> 10
            WorkspaceEffectPresets.FILTER_COOL -> 11
            WorkspaceEffectPresets.FILTER_FADED -> 12
            WorkspaceEffectPresets.FILTER_AMBER -> 13
            WorkspaceEffectPresets.FILTER_ROSE -> 14
            WorkspaceEffectPresets.FILTER_MINT -> 15
            WorkspaceEffectPresets.FILTER_TEAL_ORANGE -> 16
            WorkspaceEffectPresets.FILTER_CRISP -> 17
            WorkspaceEffectPresets.FILTER_MATTE -> 18
            WorkspaceEffectPresets.FILTER_BW_CONTRAST -> 19
            WorkspaceEffectPresets.FILTER_SEPIA -> 20
            WorkspaceEffectPresets.FILTER_LAVENDER -> 21
            else -> when {
                id == "filter_lakha_4k_hdr" -> 28
                WorkspaceFilterPresetAdditions.find(id) != null -> 22
                DownloadedWorkspaceFilters.find(id) != null -> 22
                id == "vfx_chromatic_split" -> 23
                id == "vfx_scan_glitch" -> 24
                id == "vfx_light_leak" -> 25
                id == "vfx_vignette" -> 26
                id == "vfx_edge_glow" -> 27
                id == WorkspaceEffectPresets.NEON_GLOW -> 29
                id == WorkspaceEffectPresets.CINEMATIC_FILM -> 30
                id == WorkspaceEffectPresets.SOFT_BOKEH -> 31
                id == WorkspaceEffectPresets.CYBERPUNK_GLOW -> 32
                id == WorkspaceEffectPresets.SMOKE_FOG -> 33
                id == WorkspaceEffectPresets.PORTRAIT_ENHANCE -> 34
                id == WorkspaceEffectPresets.BACKGROUND_BLUR -> 35
                id == WorkspaceEffectPresets.DRAMATIC_LIGHTING -> 36
                id == WorkspaceEffectPresets.CINEMATIC_NOIR -> 37
                id == WorkspaceEffectPresets.RETRO_35MM -> 38
                id == WorkspaceEffectPresets.DREAMY_GLOW -> 39
                id == WorkspaceEffectPresets.COOL_BLUE -> 40
                id == WorkspaceEffectPresets.COLOUR_ADJUST -> 41
                id == WorkspaceEffectPresets.DASH_MAGNIFIER -> 42
                // Prince screenshot design effects: each gets its OWN shader kind
                // (43-49) with a dedicated GLSL branch, so none collides with
                // an existing look (RETRO_35MM=38, VFX_CHROMATIC_SPLIT=23,
                // CYBERPUNK_GLOW=32, SPLIT_2=3, VFX_EDGE_GLOW=27,
                // SMOKE_FOG=33, VFX_SCAN_GLITCH=24). Preview and export share
                // this same pipeline, so each renders its own distinct look.
                id == WorkspaceEffectPresets.FX_1994 -> 43
                id == WorkspaceEffectPresets.FX_3D_GLASSES -> 44
                id == WorkspaceEffectPresets.FX_ACID_BLOTTER -> 45
                id == WorkspaceEffectPresets.FX_APP_WINDOW -> 46
                id == WorkspaceEffectPresets.FX_AURA -> 47
                id == WorkspaceEffectPresets.FX_BLURRED -> 48
                id == WorkspaceEffectPresets.FX_CAMERA_SHAKE -> 49
                else -> -1
            }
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

        private val PASSTHROUGH_VERTEX_SHADER = """
            attribute vec4 aFramePosition;
            varying vec2 vTextureCoord;
            void main() {
                gl_Position = aFramePosition;
                vTextureCoord = aFramePosition.xy * 0.5 + 0.5;
            }
        """.trimIndent()

        private val PASSTHROUGH_FRAGMENT_SHADER = """
            precision mediump float;
            varying vec2 vTextureCoord;
            uniform sampler2D uTexSampler;
            void main() {
                gl_FragColor = texture2D(uTexSampler, vTextureCoord);
            }
        """.trimIndent()

        /** Compiled once; rebuilding this long GLSL string per shader stage caused compile jank. */
        private var cachedFragmentShader: String? = null

        /** Shared GLSL for all workspace-effect users; split variants repeat identical source tiles. */
        @Synchronized
        internal fun fragmentShaderSource(): String {
            cachedFragmentShader?.let { return it }
            val source = """
            precision highp float;
            varying vec2 vTextureCoord;
            uniform sampler2D uTexSampler;
            uniform float uEnabled;
            uniform float uIntensity;
            uniform float uExposure;
            uniform float uContrast;
            uniform float uSaturation;
            uniform float uKind;
            uniform float uElapsed;
            uniform float uAspect;
            uniform vec2 uTexel;
            uniform vec3 uGain;
            uniform vec3 uOffset;
            uniform vec3 uTone;
            uniform float uBloom;
            uniform float uGrain;
            uniform float uTemperature;
            uniform float uDashFactor;
            uniform float uDashVertical;
            uniform float uDashHorizontal;
            uniform float uDashBlur;

            float hash21(vec2 p) {
                p = fract(p * vec2(123.34, 456.21));
                p += dot(p, p + 45.32);
                return fract(p.x * p.y);
            }

            float heartField(vec2 p) {
                p.x = abs(p.x);
                float a = p.x * p.x + p.y * p.y - 1.0;
                return a * a * a - p.x * p.x * p.y * p.y * p.y;
            }

            vec3 addHeart(vec3 base, vec2 uv, vec2 center, float size, vec3 color) {
                vec2 p = vec2((uv.x - center.x) / size, (center.y - uv.y) / size);
                float shape = 1.0 - smoothstep(-0.025, 0.035, heartField(p));
                float shine = 1.0 - smoothstep(0.0, 0.24, length(p - vec2(-0.27, 0.38)));
                return mix(base, min(color * (1.0 + shine * 0.28), vec3(1.0)), shape * 0.92);
            }

            vec3 bubbleLook(vec2 uv) {
                vec2 warped = uv;
                float rim = 0.0;
                float shine = 0.0;
                for (int i = 0; i < 3; i++) {
                    vec2 center = (i == 0)
                        ? vec2(0.27 + 0.035 * sin(uElapsed * 0.65), 0.34 + 0.025 * cos(uElapsed * 0.8))
                        : ((i == 1)
                            ? vec2(0.69 + 0.03 * cos(uElapsed * 0.5 + 1.0), 0.62 + 0.035 * sin(uElapsed * 0.7))
                            : vec2(0.48 + 0.04 * sin(uElapsed * 0.4 + 2.0), 0.22 + 0.025 * cos(uElapsed * 0.6)));
                    vec2 delta = (uv - center) * vec2(uAspect, 1.0);
                    float distanceToCenter = length(delta);
                    float radius = (i == 1) ? 0.145 : 0.105;
                    float inside = 1.0 - smoothstep(radius - 0.012, radius + 0.012, distanceToCenter);
                    float edge = 1.0 - smoothstep(0.014, 0.033, abs(distanceToCenter - radius));
                    vec2 lensOffset = (center - uv) * (inside * 0.18);
                    warped += lensOffset;
                    rim = max(rim, edge);
                    float glint = 1.0 - smoothstep(0.018, 0.045, length(delta - vec2(-radius * 0.36, radius * 0.48)));
                    shine = max(shine, glint * inside);
                }
                vec3 refracted = texture2D(uTexSampler, clamp(warped, vec2(0.001), vec2(0.999))).rgb;
                return mix(refracted, vec3(0.72, 0.91, 1.0), rim * 0.58) + vec3(0.18, 0.28, 0.34) * shine;
            }

            float studioLuma(vec3 c) { return dot(c, vec3(0.299, 0.587, 0.114)); }

            vec3 studioBlur(vec2 uv, float radiusPx) {
                vec2 r = uTexel * radiusPx;
                vec3 sum = texture2D(uTexSampler, clamp(uv, 0.0, 1.0)).rgb * 0.227027;
                sum += texture2D(uTexSampler, clamp(uv + vec2(r.x, 0.0), 0.0, 1.0)).rgb * 0.194595;
                sum += texture2D(uTexSampler, clamp(uv - vec2(r.x, 0.0), 0.0, 1.0)).rgb * 0.194595;
                sum += texture2D(uTexSampler, clamp(uv + vec2(0.0, r.y), 0.0, 1.0)).rgb * 0.121313;
                sum += texture2D(uTexSampler, clamp(uv - vec2(0.0, r.y), 0.0, 1.0)).rgb * 0.121313;
                sum += texture2D(uTexSampler, clamp(uv + r, 0.0, 1.0)).rgb * 0.065116;
                sum += texture2D(uTexSampler, clamp(uv - r, 0.0, 1.0)).rgb * 0.065116;
                sum += texture2D(uTexSampler, clamp(uv + vec2(r.x, -r.y), 0.0, 1.0)).rgb * 0.065116;
                sum += texture2D(uTexSampler, clamp(uv + vec2(-r.x, r.y), 0.0, 1.0)).rgb * 0.065116;
                return sum;
            }

            vec3 studioEdgeGlow(vec2 uv, vec3 base, vec3 glowColor, float strength) {
                vec2 r = uTexel * 2.0;
                float baseLuma = studioLuma(base);
                float edge = abs(studioLuma(texture2D(uTexSampler, clamp(uv + vec2(r.x, 0.0), 0.0, 1.0)).rgb) - baseLuma)
                    + abs(studioLuma(texture2D(uTexSampler, clamp(uv - vec2(r.x, 0.0), 0.0, 1.0)).rgb) - baseLuma)
                    + abs(studioLuma(texture2D(uTexSampler, clamp(uv + vec2(0.0, r.y), 0.0, 1.0)).rgb) - baseLuma)
                    + abs(studioLuma(texture2D(uTexSampler, clamp(uv - vec2(0.0, r.y), 0.0, 1.0)).rgb) - baseLuma);
                return base + glowColor * smoothstep(0.03, 0.45, edge) * strength;
            }

            float studioGrain(vec2 uv, float amount) {
                return (hash21(uv * vec2(1920.0, 1080.0) + fract(uElapsed)) - 0.5) * amount;
            }

            // Dash Magnifier (original): an animated dashed lens. The ring
            // boundary morphs like an elastic blob (angular harmonics over
            // time), the inside is magnified with barrel warp toward the
            // edge, and the outside is blurred for a spotlight look. Every
            // sample is clamped and every divisor is bounded away from
            // zero, so no parameter combination can produce a black frame.
            vec3 dashMagnifierLook(vec2 uv) {
                float factor = clamp(uDashFactor, 0.0, 1.0);
                vec2 center = vec2(
                    mix(0.15, 0.85, clamp(uDashHorizontal, 0.0, 1.0)),
                    mix(0.15, 0.85, clamp(uDashVertical, 0.0, 1.0))
                );
                float aspect = max(uAspect, 0.05);
                // Diameter is a fraction of frame WIDTH in both orientations:
                // in aspect-corrected space the frame is `aspect` wide.
                float radius = aspect * mix(0.10, 0.30, factor);
                float magnification = mix(1.0, 2.0, factor);
                vec2 delta = uv - center;
                vec2 p = delta * vec2(aspect, 1.0);
                float dist = length(p);
                float angle = atan(p.y, p.x);
                // Elastic boundary: 2nd harmonic makes ellipse/dome shapes,
                // 3rd/5th add the wobble. Total amplitude stays under 12%
                // so the ring never folds over itself.
                // Wrapped clock: sin() argument precision stays clean on
                // long segments; preview and export wrap identically.
                float t = mod(uElapsed, 628.3185);
                float wobble = 1.0
                    + 0.045 * sin(2.0 * angle + t * 1.7)
                    + 0.040 * sin(3.0 * angle - t * 2.3)
                    + 0.025 * sin(5.0 * angle + t * 3.1);
                float boundary = max(radius * wobble, 0.001);
                float r = dist / boundary;
                // Inside: sample scale 1/magnification at the centre rising
                // toward ~0.95 at the edge (barrel warp, near-continuous
                // with the outside so the ring hides the seam).
                float warp = pow(clamp(r, 0.0, 1.0), 2.5);
                float sampleScale = mix(1.0 / magnification, 0.95, warp * 0.9);
                vec2 insideUv = clamp(center + delta * sampleScale, vec2(0.001), vec2(0.999));
                vec3 inside = texture2D(uTexSampler, insideUv).rgb;
                // Outside: spotlight blur, sharp inside.
                float blurPx = mix(0.0, 18.0, clamp(uDashBlur, 0.0, 1.0));
                vec3 outside = (blurPx > 0.05)
                    ? studioBlur(uv, blurPx)
                    : texture2D(uTexSampler, clamp(uv, vec2(0.001), vec2(0.999))).rgb;
                vec3 color = mix(inside, outside, smoothstep(0.97, 1.05, r));
                // Soft shadow just outside the ring so the lens lifts off
                // bright backgrounds.
                float shadow = smoothstep(1.0, 1.03, r) * (1.0 - smoothstep(1.03, 1.12, r));
                color *= 1.0 - shadow * 0.22;
                // White dashed ring riding the morphing boundary; dashes
                // travel slowly around it. Ring half-width in r units.
                float ringHalf = 0.026 + 0.010 * factor;
                float ringBand = 1.0 - smoothstep(ringHalf * 0.55, ringHalf, abs(r - 1.0));
                float dashPhase = fract(angle / 6.2831853 * 28.0 + t * 0.06);
                float dash = smoothstep(0.03, 0.10, dashPhase)
                    * (1.0 - smoothstep(0.52, 0.59, dashPhase));
                color = mix(color, vec3(1.0), ringBand * dash * 0.96);
                return color;
            }

            void main() {
                vec4 original = texture2D(uTexSampler, vTextureCoord);
                vec3 effected = original.rgb;
                if (uKind < 0.5) {
                    float gray = dot(original.rgb, vec3(0.299, 0.587, 0.114));
                    effected = vec3(gray);
                } else if (uKind < 1.5) {
                    effected = original.rgb * vec3(1.08, 1.00, 0.86);
                } else if (uKind < 2.5) {
                    float blockPx = mix(32.0, 6.0, uIntensity);
                    vec2 pixel = floor(vTextureCoord / uTexel / blockPx) * blockPx + blockPx * 0.5;
                    effected = texture2D(uTexSampler, pixel * uTexel).rgb;
                } else if (uKind < 4.5) {
                    float count = (uKind < 3.5) ? 2.0 : 3.0;
                    vec2 sourceUv = vec2(fract(vTextureCoord.x * count), vTextureCoord.y);
                    effected = texture2D(uTexSampler, sourceUv).rgb;
                } else if (uKind < 5.5) {
                    vec3 north = texture2D(uTexSampler, vTextureCoord + vec2(0.0, uTexel.y * 2.0)).rgb;
                    vec3 east = texture2D(uTexSampler, vTextureCoord + vec2(uTexel.x * 2.0, 0.0)).rgb;
                    float edge = max(length(original.rgb - north), length(original.rgb - east));
                    float ink = smoothstep(0.12, 0.38, edge);
                    float steps = mix(9.0, 4.0, uIntensity);
                    vec3 poster = floor(original.rgb * steps + 0.5) / steps;
                    effected = poster * mix(vec3(1.0), vec3(0.22, 0.25, 0.31), ink * 0.8);
                } else if (uKind < 6.5) {
                    effected = bubbleLook(vTextureCoord);
                } else if (uKind < 7.5) {
                    float bob = sin(uElapsed * 2.0) * 0.035;
                    effected = addHeart(original.rgb, vTextureCoord, vec2(0.22, 0.28 + bob), 0.095, vec3(1.0, 0.25, 0.40));
                    effected = addHeart(effected, vTextureCoord, vec2(0.53, 0.66 - bob), 0.078, vec3(1.0, 0.48, 0.66));
                    effected = addHeart(effected, vTextureCoord, vec2(0.79, 0.39 + bob), 0.088, vec3(0.98, 0.31, 0.52));
                } else if (uKind < 8.5) {
                    float phase = fract(uElapsed * 1.15);
                    float firstBeat = (phase - 0.09) * 27.0;
                    float secondBeat = (phase - 0.24) * 25.0;
                    float beat = max(exp(-firstBeat * firstBeat), 0.72 * exp(-secondBeat * secondBeat));
                    effected = original.rgb * (vec3(1.0) + vec3(0.14, -0.16, -0.10) * beat) + vec3(0.10, 0.008, 0.018) * beat;
                } else if (uKind < 9.5) {
                    vec2 cell = floor(vTextureCoord * vec2(54.0, 54.0));
                    float frostSpeck = step(0.994, hash21(cell));
                    float vignette = smoothstep(0.0, 0.7, length((vTextureCoord - 0.5) * vec2(uAspect, 1.0)));
                    effected = original.rgb * vec3(0.78, 0.93, 1.17) + vec3(0.05, 0.12, 0.18) * vignette + vec3(0.75, 0.91, 1.0) * frostSpeck * 0.45;
                } else if (uKind < 10.5) {
                    effected = original.rgb * vec3(1.06, 1.01, 0.94) + vec3(0.018, 0.006, -0.012);
                    effected = pow(max(effected, vec3(0.0)), vec3(0.96));
                } else if (uKind < 11.5) {
                    float luma = dot(original.rgb, vec3(0.299, 0.587, 0.114));
                    effected = original.rgb * vec3(0.91, 1.00, 1.10) + vec3(0.008, 0.018, 0.035) * (1.0 - luma);
                } else if (uKind < 12.5) {
                    float luma = dot(original.rgb, vec3(0.299, 0.587, 0.114));
                    vec3 muted = mix(vec3(luma), original.rgb, 0.76);
                    effected = mix(vec3(0.075), muted * 0.86 + vec3(0.10), 0.92);
                } else if (uKind < 13.5) {
                    effected = original.rgb * vec3(1.12, 1.01, 0.83) + vec3(0.035, 0.012, -0.022);
                } else if (uKind < 14.5) {
                    effected = original.rgb * vec3(1.045, 0.94, 1.00) + vec3(0.018, 0.003, 0.021);
                } else if (uKind < 15.5) {
                    effected = original.rgb * vec3(0.91, 1.035, 0.98) + vec3(0.012, 0.025, 0.018);
                } else if (uKind < 16.5) {
                    float luma = dot(original.rgb, vec3(0.299, 0.587, 0.114));
                    float shadows = 1.0 - smoothstep(0.18, 0.72, luma);
                    float highlights = smoothstep(0.24, 0.82, luma);
                    effected = original.rgb + vec3(-0.015, 0.035, 0.055) * shadows + vec3(0.075, 0.018, -0.025) * highlights;
                } else if (uKind < 17.5) {
                    vec3 centered = (original.rgb - 0.5) * 1.12 + 0.5;
                    float luma = dot(centered, vec3(0.299, 0.587, 0.114));
                    effected = mix(vec3(luma), centered, 1.08);
                } else if (uKind < 18.5) {
                    effected = (original.rgb - 0.5) * 0.88 + 0.5;
                    effected = effected * vec3(0.98, 1.00, 1.03) + vec3(0.055, 0.048, 0.045);
                } else if (uKind < 19.5) {
                    float gray = dot(original.rgb, vec3(0.299, 0.587, 0.114));
                    float contrast = clamp((gray - 0.5) * 1.42 + 0.5, 0.0, 1.0);
                    effected = vec3(contrast);
                } else if (uKind < 20.5) {
                    float gray = dot(original.rgb, vec3(0.299, 0.587, 0.114));
                    effected = vec3(gray) * vec3(1.12, 0.91, 0.70) + vec3(0.025, 0.012, 0.0);
                } else if (uKind < 21.5) {
                    effected = original.rgb * vec3(0.98, 0.91, 1.08) + vec3(0.018, 0.012, 0.035);
                } else if (uKind < 22.5) {
                    // Preset controls are intentionally data-driven; order is saturation, contrast,
                    // channel gain/offset, then gamma so tuples remain meaningful and composable.
                    float presetLuma = dot(original.rgb, vec3(0.299, 0.587, 0.114));
                    vec3 preset = mix(vec3(presetLuma), original.rgb, uTone.y);
                    preset = (preset - 0.5) * uTone.x + 0.5;
                    preset = preset * uGain + uOffset;
                    effected = pow(max(preset, vec3(0.0)), vec3(1.0 / max(uTone.z, 0.05)));
                } else if (uKind < 23.5) {
                    vec2 shift = vec2(uTexel.x * (2.0 + 5.0 * uIntensity), 0.0);
                    vec3 split = vec3(texture2D(uTexSampler, clamp(vTextureCoord + shift, 0.0, 1.0)).r,
                        original.g, texture2D(uTexSampler, clamp(vTextureCoord - shift, 0.0, 1.0)).b);
                    effected = split;
                } else if (uKind < 24.5) {
                    float band = step(0.70, fract(vTextureCoord.y * 18.0 + uElapsed * 2.7));
                    float burst = step(0.72, hash21(vec2(floor(uElapsed * 7.0), floor(vTextureCoord.y * 32.0))));
                    float active = band * burst * uIntensity;
                    vec2 displaced = clamp(vTextureCoord + vec2((hash21(vec2(uElapsed, floor(vTextureCoord.y * 32.0))) - 0.5) * 0.10 * active, 0.0), 0.0, 1.0);
                    effected = texture2D(uTexSampler, displaced).rgb;
                    effected.r = mix(effected.r, texture2D(uTexSampler, clamp(displaced + vec2(uTexel.x * 2.0, 0.0), 0.0, 1.0)).r, active * 0.7);
                } else if (uKind < 25.5) {
                    float sweep = 0.5 + 0.5 * sin(uElapsed * 0.42 + vTextureCoord.x * 3.2 - vTextureCoord.y * 1.8);
                    float leak = smoothstep(0.25, 0.95, sweep) * (1.0 - smoothstep(0.15, 0.75, length(vTextureCoord - vec2(0.08, 0.82))));
                    effected = original.rgb + vec3(1.0, 0.42, 0.12) * leak * 0.78;
                } else if (uKind < 26.5) {
                    float radius = length((vTextureCoord - 0.5) * vec2(uAspect, 1.0));
                    float shade = 1.0 - smoothstep(0.22, 0.82, radius);
                    effected = original.rgb * mix(0.35, 1.0, shade);
                } else if (uKind < 27.5) {
                    vec3 north = texture2D(uTexSampler, clamp(vTextureCoord + vec2(0.0, uTexel.y), 0.0, 1.0)).rgb;
                    vec3 east = texture2D(uTexSampler, clamp(vTextureCoord + vec2(uTexel.x, 0.0), 0.0, 1.0)).rgb;
                    vec3 south = texture2D(uTexSampler, clamp(vTextureCoord - vec2(0.0, uTexel.y), 0.0, 1.0)).rgb;
                    vec3 west = texture2D(uTexSampler, clamp(vTextureCoord - vec2(uTexel.x, 0.0), 0.0, 1.0)).rgb;
                    float edge = clamp((length(original.rgb - north) + length(original.rgb - east) + length(original.rgb - south) + length(original.rgb - west)) * 1.8, 0.0, 1.0);
                    effected = original.rgb + vec3(0.22, 0.62, 1.0) * smoothstep(0.10, 0.65, edge) * 0.9;
                } else if (uKind < 28.5) {
                    float sharpen = uGain.x;
                    float clarity = uGain.y;
                    float brilliance = uGain.z;
                    float skyBoost = uOffset.x;
                    vec3 left = texture2D(uTexSampler, clamp(vTextureCoord - vec2(uTexel.x, 0.0), 0.0, 1.0)).rgb;
                    vec3 right = texture2D(uTexSampler, clamp(vTextureCoord + vec2(uTexel.x, 0.0), 0.0, 1.0)).rgb;
                    vec3 up = texture2D(uTexSampler, clamp(vTextureCoord + vec2(0.0, uTexel.y), 0.0, 1.0)).rgb;
                    vec3 down = texture2D(uTexSampler, clamp(vTextureCoord - vec2(0.0, uTexel.y), 0.0, 1.0)).rgb;
                    vec3 blur = (left + right + up + down) * 0.25;
                    vec3 detail = original.rgb - blur;
                    vec3 hdr = clamp(original.rgb + detail * (sharpen * 1.4 + clarity * 0.6), 0.0, 1.0);
                    float hdrLuma = dot(hdr, vec3(0.299, 0.587, 0.114));
                    float shadowLift = (1.0 - smoothstep(0.0, 0.55, hdrLuma)) * brilliance * 0.22;
                    float highlightRecovery = smoothstep(0.65, 1.0, hdrLuma) * brilliance * 0.08;
                    hdr = clamp(hdr + shadowLift - highlightRecovery, 0.0, 1.0);
                    vec3 curve = hdr * hdr * (3.0 - 2.0 * hdr);
                    hdr = mix(hdr, curve, 0.28 + clarity * 0.18);
                    float hdrMax = max(max(hdr.r, hdr.g), hdr.b);
                    float hdrMin = min(min(hdr.r, hdr.g), hdr.b);
                    float chroma = hdrMax - hdrMin;
                    float hue = 0.0;
                    if (chroma > 0.00001) {
                        if (hdrMax == hdr.r) hue = (hdr.g - hdr.b) / chroma + (hdr.g < hdr.b ? 6.0 : 0.0);
                        else if (hdrMax == hdr.g) hue = (hdr.b - hdr.r) / chroma + 2.0;
                        else hue = (hdr.r - hdr.g) / chroma + 4.0;
                        hue /= 6.0;
                    }
                    float skyMask = smoothstep(0.20, 0.30, hue) * (1.0 - smoothstep(0.70, 0.80, hue));
                    float luma = dot(hdr, vec3(0.299, 0.587, 0.114));
                    float saturation = 1.15 + skyMask * (skyBoost * 0.85 - 0.15);
                    effected = mix(vec3(luma), hdr, saturation);
                } else if (uKind < 29.5) {
                    // Neon Glow: saturated grade, cyan/violet edge glow, bright bloom.
                    vec3 c = original.rgb * vec3(1.06, 1.02, 1.10);
                    c = mix(vec3(studioLuma(c)), c, 1.45);
                    c = studioEdgeGlow(vTextureCoord, c, vec3(0.15, 0.85, 1.0), 0.55);
                    c = studioEdgeGlow(vTextureCoord, c, vec3(0.65, 0.25, 1.0), 0.30);
                    c += studioBlur(vTextureCoord, 10.0) * smoothstep(0.55, 1.1, studioLuma(original.rgb)) * 0.65;
                    effected = c;
                } else if (uKind < 30.5) {
                    // Cinematic Film: teal shadows, orange highlights, grain, vignette.
                    float l = studioLuma(original.rgb);
                    vec3 c = mix(original.rgb * vec3(0.82, 0.98, 1.05),
                        original.rgb * vec3(1.10, 0.96, 0.78), smoothstep(0.15, 0.85, l));
                    c = (c - 0.5) * 1.12 + 0.5 + studioGrain(vTextureCoord, 0.10);
                    vec2 d = vTextureCoord - 0.5;
                    effected = c * (1.0 - dot(d, d) * 0.85);
                } else if (uKind < 31.5) {
                    // Soft Bokeh: blur grows with brightness, highlights bloom softly.
                    float l = studioLuma(original.rgb);
                    vec3 c = mix(original.rgb, studioBlur(vTextureCoord, 9.0),
                        0.25 + 0.55 * smoothstep(0.45, 1.0, l));
                    c += studioBlur(vTextureCoord, 14.0) * smoothstep(0.65, 1.2, l) * 0.55;
                    effected = c;
                } else if (uKind < 32.5) {
                    // Cyberpunk Glow: magenta shadows, cyan highlights, neon edges.
                    float l = studioLuma(original.rgb);
                    vec3 c = mix(original.rgb * vec3(1.12, 0.78, 1.05),
                        original.rgb * vec3(0.78, 1.02, 1.12), smoothstep(0.2, 0.8, l));
                    c = mix(vec3(studioLuma(c)), c, 1.35);
                    c = studioEdgeGlow(vTextureCoord, c, vec3(1.0, 0.20, 0.85), 0.35);
                    c = studioEdgeGlow(vTextureCoord, c, vec3(0.10, 0.90, 1.0), 0.35);
                    effected = c;
                } else if (uKind < 33.5) {
                    // Smoke & Fog: animated layered fog, thicker near frame bottom.
                    float t = uElapsed * 0.08;
                    float fog = 0.5 + 0.5 * sin(vTextureCoord.x * 5.0 + t + sin(vTextureCoord.y * 3.0 - t * 0.7));
                    fog *= 0.6 + 0.4 * cos(vTextureCoord.y * 4.0 - t * 0.5 + vTextureCoord.x * 2.0);
                    fog *= 0.35 + 0.65 * (1.0 - vTextureCoord.y);
                    fog += (hash21(floor(vTextureCoord * vec2(24.0, 16.0)) + floor(uElapsed * 0.5)) - 0.5) * 0.25;
                    vec3 c = mix(original.rgb, vec3(studioLuma(original.rgb)), 0.45);
                    c = c * 0.82 + 0.18;
                    effected = mix(c, vec3(0.88, 0.90, 0.92), clamp(fog, 0.0, 1.0) * 0.55);
                } else if (uKind < 34.5) {
                    // Portrait Enhance: deterministic soft-focus grade only.
                    // No face detection and no segmentation is claimed or used.
                    vec3 c = mix(original.rgb, studioBlur(vTextureCoord, 5.0), 0.35);
                    c = mix(c, c * vec3(1.06, 1.0, 0.94), 0.55);
                    c += smoothstep(0.7, 1.1, studioLuma(c)) * 0.10;
                    effected = mix(vec3(studioLuma(c)), c, 1.08);
                } else if (uKind < 35.5) {
                    // Background Blur: radial focus blur, centre stays sharp.
                    // Honestly a focus blur, not person segmentation.
                    vec2 d = (vTextureCoord - 0.5) * vec2(uAspect, 1.0);
                    float dist = clamp(length(d) * 1.6 - 0.25, 0.0, 1.0);
                    effected = mix(original.rgb, studioBlur(vTextureCoord, 2.0 + dist * 14.0), dist * 0.9);
                } else if (uKind < 36.5) {
                    // Dramatic Lighting: S-curve, highlight bloom, dark vignette.
                    vec3 c = original.rgb * original.rgb * (3.0 - 2.0 * original.rgb);
                    c = mix(c, original.rgb, 0.25);
                    c = (c - 0.5) * 1.35 + 0.5;
                    c *= vec3(1.05, 0.98, 0.90);
                    c += studioBlur(vTextureCoord, 10.0) * smoothstep(0.6, 1.1, studioLuma(original.rgb)) * 0.45;
                    vec2 d = vTextureCoord - 0.5;
                    effected = c * (1.0 - dot(d, d) * 1.1);
                } else if (uKind < 37.5) {
                    // Cinematic Noir: monochrome, hard contrast, grain, vignette.
                    float l = studioLuma(original.rgb);
                    vec3 c = vec3(pow(clamp(l, 0.0, 1.0), 1.25)) * 1.08;
                    c += studioGrain(vTextureCoord, 0.12);
                    vec2 d = vTextureCoord - 0.5;
                    effected = c * (1.0 - dot(d, d) * 1.0);
                } else if (uKind < 38.5) {
                    // Retro 35mm: faded warm film, lifted blacks, halation, grain.
                    vec3 c = original.rgb * vec3(1.08, 0.98, 0.82);
                    c = c * 0.82 + vec3(0.10, 0.085, 0.055);
                    c = mix(vec3(studioLuma(c)), c, 0.88);
                    c += studioBlur(vTextureCoord, 8.0) * smoothstep(0.55, 1.1, studioLuma(original.rgb))
                        * vec3(1.0, 0.62, 0.30) * 0.35;
                    c += studioGrain(vTextureCoord, 0.08);
                    vec2 d = vTextureCoord - 0.5;
                    effected = c * (1.0 - dot(d, d) * 0.55);
                } else if (uKind < 39.5) {
                    // Dreamy Glow: soft blur blend, pastel lift, bloom.
                    vec3 c = mix(original.rgb, studioBlur(vTextureCoord, 8.0), 0.45);
                    c = c * 0.90 + vec3(0.07, 0.06, 0.08);
                    c = mix(vec3(studioLuma(c)), c, 0.82);
                    c += studioBlur(vTextureCoord, 12.0) * smoothstep(0.5, 1.1, studioLuma(original.rgb)) * 0.45;
                    effected = c;
                } else if (uKind < 40.5) {
                    // Cool Blue: blue-cyan grade, cool shadows, clean whites.
                    vec3 c = original.rgb * vec3(0.86, 0.98, 1.12);
                    float l = studioLuma(c);
                    c = mix(c * vec3(0.82, 0.98, 1.14), c, smoothstep(0.1, 0.75, l));
                    c = mix(vec3(l), c, 1.12);
                    c += smoothstep(0.85, 1.0, l) * vec3(0.0, 0.02, 0.05);
                    effected = c;
                } else if (uKind < 41.5) {
                    // Colour adjust node: neutral stage, only the grade
                    // params below (exposure/contrast/saturation/
                    // temperature/bloom/grain) change the picture.
                    effected = original.rgb;
                } else if (uKind < 42.5) {
                    // Dash Magnifier: animated dashed lens, magnified sharp
                    // inside, blurred outside. Same branch in preview and
                    // export; uElapsed is seconds since the segment start
                    // in both, so the wobble phase matches frame for frame.
                    effected = dashMagnifierLook(vTextureCoord);
                } else if (uKind < 43.5) {
                    // 1994: vintage camcorder — warm crush, lifted blacks,
                    // soft chroma noise, faint scan-line rolling. Distinct
                    // from RETRO_35MM (38) which keeps cooler blacks.
                    vec3 c1994 = mix(original.rgb, vec3(studioLuma(original.rgb)), 0.18);
                    c1994 = c1994 * vec3(1.10, 1.02, 0.88) + vec3(-0.02, 0.0, 0.05);
                    float grain1994 = hash21(gl_FragCoord.xy + vec2(uElapsed * 61.7)) - 0.5;
                    c1994 += grain1994 * 0.06;
                    float scan = 0.5 + 0.5 * sin(vTextureCoord.y * 900.0 - uElapsed * 6.0);
                    c1994 *= 1.0 - scan * 0.06;
                    effected = c1994;
                } else if (uKind < 44.5) {
                    // 3D Glasses: anaglyph red/cyan chromatic separation —
                    // sample red from one offset, cyan from the other.
                    vec2 anaglyphOff = vec2(0.006, -0.004) * (uAspect < 1.0 ? 1.0 : 0.6);
                    float rCh = texture2D(uTexSampler, vTextureCoord + anaglyphOff).r;
                    float bCh = texture2D(uTexSampler, vTextureCoord - anaglyphOff).b;
                    effected = vec3(rCh, original.g, bCh);
                } else if (uKind < 45.5) {
                    // Acid Blotter: psychedelic saturation with magenta/cyan
                    // edge bloom and a chromatic-wobble edge.
                    vec3 cAcid = original.rgb * vec3(1.35, 0.95, 1.45);
                    float lAcid = studioLuma(cAcid);
                    cAcid = mix(vec3(lAcid), cAcid, 1.5);
                    vec2 acidUv = vTextureCoord + 0.012 * vec2(sin(uElapsed * 3.1), cos(uElapsed * 2.7));
                    // The UV-space corner radius is at most ~0.707, so the
                    // old smoothstep(0.75, 1.0, ...) was 0 everywhere and
                    // the wobble edge never rendered (caught by the host
                    // shader regression). 0.45-0.70 puts the band on the
                    // actual corner falloff, so the edge really shimmers.
                    float acidEdge = smoothstep(0.45, 0.70, length(acidUv - 0.5)) * 0.5;
                    effected = mix(cAcid, vec3(1.0, 0.2, 1.0), acidEdge) + cAcid * 0.25;
                } else if (uKind < 46.5) {
                    // App Window: clip shown inside a browser/app window frame
                    // with a title bar and a side panel, like a live preview.
                    float winBar = smoothstep(0.16, 0.17, vTextureCoord.y) * (1.0 - smoothstep(0.20, 0.21, vTextureCoord.y));
                    float winGap = (1.0 - smoothstep(0.02, 0.05, min(abs(vTextureCoord.x - 0.5), 0.5)))
                        * (1.0 - smoothstep(0.02, 0.05, min(abs(vTextureCoord.y - 0.5), 0.5)));
                    vec3 cWin = original.rgb;
                    cWin = mix(cWin, vec3(0.08, 0.10, 0.16), winBar * 0.85);
                    cWin = mix(cWin, vec3(0.12, 0.14, 0.20), winGap * 0.55);
                    effected = cWin;
                } else if (uKind < 47.5) {
                    // Aura: soft edge glow around shapes with bloom, centre
                    // kept sharp — distinct from VFX_EDGE_GLOW (27) which is
                    // a hard outline.
                    vec2 aUv = vTextureCoord - 0.5;
                    float aR = length(aUv) * uAspect;
                    float aEdge = 1.0 - smoothstep(0.35, 0.75, aR);
                    vec3 aAura = original.rgb + vec3(0.35, 0.20, 0.85) * pow(aEdge, 1.6) * 0.8;
                    aAura += studioBlur(vTextureCoord, 10.0) * 0.25;
                    effected = mix(original.rgb, aAura, 0.85);
                } else if (uKind < 48.5) {
                    // Blurred: layered animated fog, thicker toward the bottom,
                    // soft atmospheric blur — distinct from SMOKE_FOG (33).
                    float fogFall = smoothstep(0.4, 1.0, vTextureCoord.y);
                    vec2 fogUv = vTextureCoord + vec2(sin(uElapsed * 0.8), cos(uElapsed * 0.6)) * 0.03 * fogFall;
                    vec3 fogBlurred = texture2D(uTexSampler, fogUv).rgb;
                    effected = mix(original.rgb, fogBlurred, 0.45 + 0.4 * fogFall);
                } else if (uKind < 49.5) {
                    // Camera Shake: broken-screen glitch lines with displaced
                    // color channels — distinct from VFX_SCAN_GLITCH (24).
                    float shakeAmp = 0.012 * step(0.7, hash21(vec2(floor(uElapsed * 12.0), 3.7)));
                    vec2 shakeVec = vec2(sin(uElapsed * 40.0), cos(uElapsed * 37.0)) * shakeAmp;
                    vec3 cShakeR = texture2D(uTexSampler, vTextureCoord + shakeVec).rgb;
                    vec3 cShakeB = texture2D(uTexSampler, vTextureCoord - shakeVec).rgb;
                    effected = vec3(cShakeR.r, original.g, cShakeB.b);
                    float glitchLines = step(0.965, hash21(vec2(floor(vTextureCoord.y * 220.0), floor(uElapsed * 24.0))));
                    effected = mix(effected, vec3(studioLuma(effected)), glitchLines * 0.7);
                } else {
                    effected = original.rgb;
                }
                vec3 graded = effected * exp2(uExposure);
                graded = (graded - 0.5) * uContrast + 0.5;
                float gradedLuma = dot(graded, vec3(0.299, 0.587, 0.114));
                graded = mix(vec3(gradedLuma), graded, uSaturation);
                // Studio adjustments (manual sliders): temperature, bloom, grain.
                graded *= vec3(1.0 + 0.12 * uTemperature, 1.0, 1.0 - 0.12 * uTemperature);
                graded += studioBlur(vTextureCoord, 8.0)
                    * smoothstep(0.55, 1.1, studioLuma(effected)) * uBloom;
                graded += studioGrain(vTextureCoord, 0.18 * uGrain);
                gl_FragColor = vec4(mix(original.rgb, clamp(graded, 0.0, 1.0), uEnabled * uIntensity), original.a);
            }
            """.trimIndent()
            cachedFragmentShader = source
            return source
        }

        /** The one canonical effect-chain constructor used in preview and both export routes. */
        fun createEffects(
            effects: List<WorkspaceEffect>,
            sourceTimeOffsetMs: Long = 0L,
            frameIntensityProvider: ((Long) -> Float)? = null,
            includeInactiveSlots: Boolean = false,
            frameEffectProvider: ((Int, Long) -> WorkspaceEffect?)? = null
        ): List<GlEffect> = effects.mapIndexedNotNull { index, effect ->
            // A switched-off stack effect renders in neither preview nor export.
            // Preview keeps its (silent) slot so live per-index updates stay aligned
            // when the user flips the switch back on; export drops it entirely.
            if (!effect.hasValidParameters() ||
                (!includeInactiveSlots && (!effect.enabled || effect.intensity <= 0f))) {
                null
            } else {
                val provider: ((Long) -> WorkspaceEffect?)? = frameEffectProvider?.let { latest ->
                    { timeUs: Long -> latest(index, timeUs) }
                }
                val shader = com.apexstudio.app.data.drive.DownloadedShaderStore
                    .find(effect.id)?.takeIf {
                        it.kind == com.apexstudio.app.data.drive.DriveStudioRepository.Kind.FILTER
                    }
                if (shader != null) {
                    GlslShaderGlEffect(effect, shader.source, sourceTimeOffsetMs, provider)
                } else {
                    WorkspaceEffectGlEffect(effect, sourceTimeOffsetMs, frameIntensityProvider, provider)
                }
            }
        }

        internal fun intensityForFrame(baseIntensity: Float, animatedIntensity: Float?): Float {
            val base = baseIntensity.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f
            val animation = animatedIntensity?.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 1f
            return (base * animation).coerceIn(0f, 1f)
        }

        /** Source-clock evaluation happens before any export speed transformation. */
        internal fun sourceTimeMs(presentationTimeUs: Long, offsetMs: Long): Long {
            require(offsetMs >= 0L)
            val relativeMs = presentationTimeUs / 1_000L
            if (presentationTimeUs < 0L) return -1L // Do not enable ranges for decode preroll.
            return if (relativeMs > Long.MAX_VALUE - offsetMs) Long.MAX_VALUE else relativeMs + offsetMs
        }

        fun forClip(clip: MediaClip?): List<GlEffect> = createEffects(clip?.workspaceEffects.orEmpty())
    }
}
