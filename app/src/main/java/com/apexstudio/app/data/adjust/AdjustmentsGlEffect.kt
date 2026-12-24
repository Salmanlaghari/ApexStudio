package com.apexstudio.app.data.adjust

import android.content.Context
import androidx.media3.common.VideoFrameProcessingException
import androidx.media3.common.util.GlProgram
import androidx.media3.common.util.GlUtil
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BaseGlShaderProgram
import androidx.media3.effect.GlEffect
import androidx.media3.effect.GlShaderProgram
import com.apexstudio.app.domain.model.HslColorRange
import com.apexstudio.app.domain.model.HslAreaMask
import com.apexstudio.app.domain.model.SelectiveHslAdjustments
import com.apexstudio.app.domain.model.VideoAdjustments
import com.apexstudio.app.data.filter.setSplitUniforms

/**
 * Real-time video adjustments wired into the Media3 GL pipeline.
 *
 * Applies the same Brightness / Contrast / Saturation / Exposure /
 * Temperature / Tint / Highlights / Shadows maths that
 * [com.apexstudio.app.data.filter.FilterColorMatrix] applies to the
 * CPU side for thumbnails, but as a fragment shader on the GPU so it
 * works on the live preview (`ExoPlayer.setVideoEffects`) AND on the
 * Media3 Transformer export path.
 *
 * The math mirrors the Android ColorMatrix used by FilterColorMatrix
 * (lines 426..471) so what the user sees in the preview matches what
 * is baked into the exported MP4.
 *
 * Slider drag is smooth: each value is read on every frame via
 * [intensityProvider]-style lambdas — no need to rebuild the effect
 * when the user drags a slider.
 *
 * Used by both the preview ExoPlayer and the export pipeline.
 */
@UnstableApi
class AdjustmentsGlEffect(
    private val adjustments: VideoAdjustments = VideoAdjustments(),
    private val brightnessProvider: (() -> Float)? = null,
    private val contrastProvider: (() -> Float)? = null,
    private val saturationProvider: (() -> Float)? = null,
    /**
     * Per-frame saturation factor by TIMELINE time in ms — the
     * keyframed-saturation hook for export (same time convention as
     * [com.apexstudio.app.data.animation.KeyframeAnimationEffect]:
     * presentationTimeUs is the frame's timeline time). Sampled after
     * [saturationProvider] so the keyframed factor wins when both are
     * set, and it MULTIPLIES the base saturation (1f = no change).
     */
    private val saturationAt: ((Long) -> Float)? = null,
    private val exposureProvider: (() -> Float)? = null,
    private val temperatureProvider: (() -> Float)? = null,
    private val tintProvider: (() -> Float)? = null,
    private val highlightsProvider: (() -> Float)? = null,
    private val shadowsProvider: (() -> Float)? = null,
    private val hdrProvider: (() -> Float)? = null,
    private val brillianceProvider: (() -> Float)? = null,
    // Video Adjustments v2 (photo-editor parity) — live per-frame providers
    private val lightnessProvider: (() -> Float)? = null,
    private val whitesProvider: (() -> Float)? = null,
    private val blacksProvider: (() -> Float)? = null,
    private val hueProvider: (() -> Float)? = null,
    private val vignetteProvider: (() -> Float)? = null,
    private val grainProvider: (() -> Float)? = null,
    private val clarityProvider: (() -> Float)? = null,
    private val denoiseProvider: (() -> Float)? = null,
    private val sharpnessProvider: (() -> Float)? = null,
    private val fadeProvider: (() -> Float)? = null,
    private val vibranceProvider: (() -> Float)? = null,
    private val selectiveHslProvider: (() -> SelectiveHslAdjustments)? = null,
    private val hslAreaProvider: (() -> HslAreaMask)? = null,
    /** Live Colour Match look + intensity (slider drag without rebuilding). */
    private val colorMatchProvider: (() -> com.apexstudio.app.domain.model.ColorMatchProfile?)? = null,
    private val colorMatchIntensityProvider: (() -> Float)? = null,
    /** Half-apply mask; defaults to the adjustments' own split fields. */
    private val splitProvider: (() -> com.apexstudio.app.data.filter.SplitApply)? = null
) : GlEffect {

    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram {
        return AdjustmentsShaderProgram(
            adjustments = adjustments,
            brightnessProvider = brightnessProvider,
            contrastProvider = contrastProvider,
            saturationProvider = saturationProvider,
            saturationAt = saturationAt,
            exposureProvider = exposureProvider,
            temperatureProvider = temperatureProvider,
            tintProvider = tintProvider,
            highlightsProvider = highlightsProvider,
            shadowsProvider = shadowsProvider,
            hdrProvider = hdrProvider,
            brillianceProvider = brillianceProvider,
            lightnessProvider = lightnessProvider,
            whitesProvider = whitesProvider,
            blacksProvider = blacksProvider,
            hueProvider = hueProvider,
            vignetteProvider = vignetteProvider,
            grainProvider = grainProvider,
            clarityProvider = clarityProvider,
            denoiseProvider = denoiseProvider,
            sharpnessProvider = sharpnessProvider,
            fadeProvider = fadeProvider,
            vibranceProvider = vibranceProvider,
            selectiveHslProvider = selectiveHslProvider,
            hslAreaProvider = hslAreaProvider,
            colorMatchProvider = colorMatchProvider,
            colorMatchIntensityProvider = colorMatchIntensityProvider,
            splitProvider = splitProvider,
            useHdr = useHdr
        )
    }

    @UnstableApi
    private class AdjustmentsShaderProgram(
        adjustments: VideoAdjustments,
        private val brightnessProvider: (() -> Float)?,
        private val contrastProvider: (() -> Float)?,
        private val saturationProvider: (() -> Float)?,
        private val saturationAt: ((Long) -> Float)?,
        private val exposureProvider: (() -> Float)?,
        private val temperatureProvider: (() -> Float)?,
        private val tintProvider: (() -> Float)?,
        private val highlightsProvider: (() -> Float)?,
        private val shadowsProvider: (() -> Float)?,
        private val hdrProvider: (() -> Float)?,
        private val brillianceProvider: (() -> Float)?,
        private val lightnessProvider: (() -> Float)?,
        private val whitesProvider: (() -> Float)?,
        private val blacksProvider: (() -> Float)?,
        private val hueProvider: (() -> Float)?,
        private val vignetteProvider: (() -> Float)?,
        private val grainProvider: (() -> Float)?,
        private val clarityProvider: (() -> Float)?,
        private val denoiseProvider: (() -> Float)?,
        private val sharpnessProvider: (() -> Float)?,
        private val fadeProvider: (() -> Float)?,
        private val vibranceProvider: (() -> Float)?,
        private val selectiveHslProvider: (() -> SelectiveHslAdjustments)?,
        private val hslAreaProvider: (() -> HslAreaMask)? = null,
        private val colorMatchProvider: (() -> com.apexstudio.app.domain.model.ColorMatchProfile?)? = null,
        private val colorMatchIntensityProvider: (() -> Float)? = null,
        private val splitProvider: (() -> com.apexstudio.app.data.filter.SplitApply)? = null,
        useHdr: Boolean
    ) : BaseGlShaderProgram(useHdr, TEXTURE_POOL_CAPACITY) {

        private val glProgram: GlProgram

        // Snapshot of the slider values; refreshed on every frame
        // by reading the *Provider lambdas (if set), so live slider
        // drag is smooth without rebuilding this effect.
        private var hdr: Float = adjustments.hdr
        private var brilliance: Float = adjustments.brilliance
        private var brightness: Float = adjustments.brightness
        private var contrast: Float = adjustments.contrast
        private var saturation: Float = adjustments.saturation
        private var exposure: Float = adjustments.exposure
        private var temperature: Float = adjustments.temperature
        private var tint: Float = adjustments.tint
        private var highlights: Float = adjustments.highlights
        private var shadows: Float = adjustments.shadows
        // Video Adjustments v2
        private var lightness: Float = adjustments.lightness
        private var whites: Float = adjustments.whites
        private var blacks: Float = adjustments.blacks
        private var hue: Float = adjustments.hue
        private var vignette: Float = adjustments.vignette
        private var grain: Float = adjustments.grain
        private var clarity: Float = adjustments.clarity
        private var denoise: Float = adjustments.denoise
        private var sharpness: Float = adjustments.sharpness
        private var fade: Float = adjustments.fade
        private var vibrance: Float = adjustments.vibrance
        private var selectiveHsl: SelectiveHslAdjustments = adjustments.selectiveHsl
        private var hslArea: HslAreaMask = adjustments.hslArea
        private var colorMatch: com.apexstudio.app.domain.model.ColorMatchProfile? = adjustments.colorMatch
        private var colorMatchIntensity: Float = adjustments.colorMatchIntensity
        private val staticSplit =
            com.apexstudio.app.data.filter.SplitApply(
                adjustments.splitMode, adjustments.splitPosition, adjustments.splitFeather
            ).sanitized()
        private val hslRanges = HslColorRange.values()
        private val hslUniformBuffers = Array(hslRanges.size) { FloatArray(4) }
        private var texelWidth: Float = 0f
        private var texelHeight: Float = 0f
        // Actual input resolution for the grain pattern (>= 1, guarded
        // in configure() — never hardcoded to 1920x1080).
        private var inputResW: Float = 1f
        private var inputResH: Float = 1f

        init {
            glProgram = try {
                GlProgram(VERTEX_SHADER, FRAGMENT_SHADER)
            } catch (e: Exception) {
                throw VideoFrameProcessingException("Failed to compile Adjustments shader", e)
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
            // Guard against zero dimensions: a zero texel would collapse
            // every denoise/sharpness tap onto the center pixel. The
            // spatial strengths are zeroed in drawFrame() when the texel
            // is invalid, so the failure mode is explicit, not silent.
            texelWidth = if (inputWidth > 0) 1f / inputWidth else 0f
            texelHeight = if (inputHeight > 0) 1f / inputHeight else 0f
            inputResW = inputWidth.coerceAtLeast(1).toFloat()
            inputResH = inputHeight.coerceAtLeast(1).toFloat()
            return Size(inputWidth, inputHeight)
        }

        override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
            try {
                // Refresh from live providers on every frame.
                brightnessProvider?.let { brightness = it() }
                contrastProvider?.let { contrast = it() }
                saturationProvider?.let { saturation = it() }
                // Keyframed saturation: multiplies the base saturation
                // by the interpolated factor at this frame's timeline
                // time (same convention as KeyframeAnimationEffect).
                saturationAt?.let { saturation *= it(presentationTimeUs / 1000L) }
                exposureProvider?.let { exposure = it() }
                temperatureProvider?.let { temperature = it() }
                tintProvider?.let { tint = it() }
                highlightsProvider?.let { highlights = it() }
                shadowsProvider?.let { shadows = it() }
                hdrProvider?.let { hdr = it() }
                brillianceProvider?.let { brilliance = it() }
                lightnessProvider?.let { lightness = it() }
                whitesProvider?.let { whites = it() }
                blacksProvider?.let { blacks = it() }
                hueProvider?.let { hue = it() }
                vignetteProvider?.let { vignette = it() }
                grainProvider?.let { grain = it() }
                clarityProvider?.let { clarity = it() }
                denoiseProvider?.let { denoise = it() }
                sharpnessProvider?.let { sharpness = it() }
                fadeProvider?.let { fade = it() }
                vibranceProvider?.let { vibrance = it() }
                selectiveHslProvider?.let { selectiveHsl = it() }
                hslAreaProvider?.let { hslArea = it() }
                colorMatchProvider?.let { colorMatch = it() }
                colorMatchIntensityProvider?.let { colorMatchIntensity = it() }

                // A zero input dimension yields a zero texel (see
                // configure()); disable the spatial ops explicitly rather
                // than letting every tap collapse onto the center pixel.
                val spatialValid = texelWidth > 0f && texelHeight > 0f

                glProgram.use()
                glProgram.setSamplerTexIdUniform("uTexSampler", inputTexId, 0)
                glProgram.setFloatUniform("uBrightness", brightness)
                glProgram.setFloatUniform("uContrast", contrast)
                glProgram.setFloatUniform("uSaturation", saturation)
                glProgram.setFloatUniform("uExposure", exposure)
                glProgram.setFloatUniform("uTemperature", temperature)
                glProgram.setFloatUniform("uTint", tint)
                glProgram.setFloatUniform("uHighlights", highlights)
                glProgram.setFloatUniform("uShadows", shadows)
                glProgram.setFloatUniform("uHdr", hdr)
                glProgram.setFloatUniform("uBrilliance", brilliance)
                glProgram.setFloatUniform("uLightness", lightness)
                glProgram.setFloatUniform("uWhites", whites)
                glProgram.setFloatUniform("uBlacks", blacks)
                glProgram.setFloatUniform("uHue", hue)
                glProgram.setFloatUniform("uVignette", vignette)
                glProgram.setFloatUniform("uGrain", grain)
                glProgram.setFloatUniform("uClarity", clarity)
                glProgram.setFloatUniform("uDenoise", if (spatialValid) denoise else 0f)
                glProgram.setFloatUniform("uSharpness", if (spatialValid) sharpness else 0f)
                glProgram.setFloatUniform("uFade", fade)
                glProgram.setFloatUniform("uVibrance", vibrance)
                for (index in hslRanges.indices) {
                    val range = hslRanges[index]
                    val band = selectiveHsl.forRange(range)
                    val uniform = hslUniformBuffers[index]
                    uniform[0] = band.hueShift.coerceIn(-180f, 180f)
                    uniform[1] = band.saturation.coerceIn(-1f, 1f)
                    uniform[2] = band.lightness.coerceIn(-1f, 1f)
                    uniform[3] = range.centerDegrees
                    glProgram.setFloatsUniform(range.shaderUniformName, uniform)
                }
                val area = hslArea.sanitized()
                glProgram.setFloatsUniform(
                    "uHslArea",
                    floatArrayOf(area.centerX, area.centerY, area.width, area.height)
                )
                glProgram.setFloatsUniform(
                    "uHslAreaParams",
                    floatArrayOf(
                        if (area.enabled) 1f else 0f, area.feather,
                        area.shape.toFloat(), if (area.invert) 1f else 0f
                    )
                )
                glProgram.setFloatUniform("uHslAreaStrength", area.strength)
                val match = colorMatch?.sanitized()
                glProgram.setFloatsUniform(
                    "uMatchMeanSrc",
                    match?.sourceMean?.toFloatArray() ?: NEUTRAL_MEAN
                )
                glProgram.setFloatsUniform(
                    "uMatchStdSrc",
                    match?.sourceStd?.toFloatArray() ?: NEUTRAL_STD
                )
                glProgram.setFloatsUniform(
                    "uMatchMeanRef",
                    match?.referenceMean?.toFloatArray() ?: NEUTRAL_MEAN
                )
                glProgram.setFloatsUniform(
                    "uMatchStdRef",
                    match?.referenceStd?.toFloatArray() ?: NEUTRAL_STD
                )
                glProgram.setFloatUniform(
                    "uMatchIntensity",
                    if (match != null) colorMatchIntensity.coerceIn(0f, 1f) else 0f
                )
                glProgram.setFloatUniform("uMatchSkin", match?.skinProtect ?: 1f)
                glProgram.setFloatsUniform("uTexelSize", floatArrayOf(texelWidth, texelHeight))
                glProgram.setSplitUniforms(splitProvider?.invoke() ?: staticSplit)
                glProgram.setFloatsUniform("uResolution", floatArrayOf(inputResW, inputResH))
                glProgram.bindAttributesAndUniforms()
                android.opengl.GLES20.glDrawArrays(
                    android.opengl.GLES20.GL_TRIANGLE_STRIP, 0, 4
                )
            } catch (e: GlUtil.GlException) {
                throw VideoFrameProcessingException(e, presentationTimeUs)
            }
        }

        override fun release() {
            try {
                super.release()
            } finally {
                try {
                    glProgram.delete()
                } catch (_: Exception) {
                }
            }
        }
    }

    companion object {
        private const val TEXTURE_POOL_CAPACITY = 4
        private val NEUTRAL_MEAN = floatArrayOf(50f, 0f, 0f)
        private val NEUTRAL_STD = floatArrayOf(20f, 0f, 0f)

        // GLSL ES 1.00 — matches what LutFilterGlEffect and
        // FxGlEffect use (compatible with minSdk 26, no GLES3 needed).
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

        /**
         * Adjustments fragment shader. Each uniform is a normalised
         * slider value:
         *  - uBrightness: -1..1 additive (multiplied by 255 inside)
         *  - uContrast: 0..3 multiplicative
         *  - uSaturation: 0..2 editor slider range (1 = no change)
         *  - uExposure: -2..2 in stops (2^stops multiplier)
         *  - uTemperature: -1..1 (positive = warmer, scales R↑ B↓)
         *  - uTint: -1..1 (positive = green↑)
         *  - uHighlights: -1..1 (lifts/compresses bright pixels)
         *  - uShadows: -1..1 (lifts/compresses dark pixels)
         *  - uLightness: -1..1 (midtone lift, distinct from brightness)
         *  - uWhites: -1..1 (white-point expand/compress)
         *  - uBlacks: -1..1 (black-point crush/lift)
         *  - uHue: -180..180 degrees rotation
         *  - uVignette: 0..1 border shading
         *  - uGrain: 0..1 film grain
         *  - uClarity: -1..1 midtone-localised contrast
         *  - uDenoise: 0..1 (4-tap soft blend; every tap runs through the
         *    adjusted color chain — see applyColorChain)
         *  - uSharpness: 0..1 (4-tap unsharp mask, same adjusted taps)
         *  - uGrain: 0..1 film grain (hash scaled by uResolution)
         *  - uFade: 0..1 (washed film look)
         *  - uTexelSize: 1/inputWidth, 1/inputHeight (0,0 when invalid —
         *    spatial ops are then disabled from Kotlin, see drawFrame)
         *  - uResolution: actual input resolution driving the grain hash
         *    (never hardcoded)
         *  - uVibrance: -1..1 (smart saturation)
         */
        private val FRAGMENT_SHADER = """
            precision highp float;
            varying vec2 vTextureCoord;
            uniform sampler2D uTexSampler;
            uniform float uBrightness;
            uniform float uContrast;
            uniform float uSaturation;
            uniform float uExposure;
            uniform float uTemperature;
            uniform float uTint;
            uniform float uHighlights;
            uniform float uShadows;
            uniform float uHdr;
            uniform float uBrilliance;
            uniform float uLightness;
            uniform float uWhites;
            uniform float uBlacks;
            uniform float uHue;
            uniform float uVignette;
            uniform float uGrain;
            uniform float uClarity;
            uniform float uDenoise;
            uniform float uSharpness;
            uniform float uFade;
            uniform float uVibrance;
            uniform vec4 uHslAll;
            uniform vec4 uHslRed;
            uniform vec4 uHslYellow;
            uniform vec4 uHslGreen;
            uniform vec4 uHslCyan;
            uniform vec4 uHslBlue;
            uniform vec4 uHslMagenta;
            uniform vec4 uHslArea;
            uniform vec4 uHslAreaParams;
            uniform float uHslAreaStrength;
            uniform vec3 uMatchMeanSrc;
            uniform vec3 uMatchStdSrc;
            uniform vec3 uMatchMeanRef;
            uniform vec3 uMatchStdRef;
            uniform float uMatchIntensity;
            uniform float uMatchSkin;
            uniform vec2 uTexelSize;
            uniform vec2 uResolution;
            uniform float uSplitMode;
            uniform float uSplitPosition;
            uniform float uSplitFeather;
            float splitMask(vec2 uv) {
                if (uSplitMode < 0.5) return 1.0;
                float f = max(uSplitFeather, 0.001);
                if (uSplitMode < 1.5) {
                    return 1.0 - smoothstep(uSplitPosition - f, uSplitPosition + f, uv.x);
                } else if (uSplitMode < 2.5) {
                    return smoothstep(uSplitPosition - f, uSplitPosition + f, uv.x);
                } else if (uSplitMode < 3.5) {
                    return smoothstep(uSplitPosition - f, uSplitPosition + f, uv.y);
                } else {
                    return 1.0 - smoothstep(uSplitPosition - f, uSplitPosition + f, uv.y);
                }
            }

            // Manual HSL area: 1 inside the user-selected area, 0
            // outside, feathered edge. Disabled = whole frame.
            float hslAreaMask(vec2 uv) {
                if (uHslAreaParams.x < 0.5) return 1.0;
                vec2 d = (uv - uHslArea.xy) / max(uHslArea.zw * 0.5, vec2(0.001));
                float dist = uHslAreaParams.z < 0.5
                    ? length(d)
                    : max(abs(d.x), abs(d.y));
                float f = max(uHslAreaParams.y, 0.001);
                float m = 1.0 - smoothstep(1.0 - f, 1.0 + f, dist);
                // Halka low level: strength scales the whole area
                // effect so rang ulta heavy nahi hota.
                return (uHslAreaParams.w > 0.5 ? 1.0 - m : m)
                    * clamp(uHslAreaStrength, 0.0, 1.0);
            }

            vec3 applyContrast(vec3 c, float k) {
                // Same formula as Android ColorMatrix contrast: scale
                // around 0.5 so neutral grey stays neutral.
                return (c - 0.5) * k + 0.5;
            }

            vec3 applySaturation(vec3 c, float s) {
                float luma = dot(c, vec3(0.2126, 0.7152, 0.0722));
                return mix(vec3(luma), c, s);
            }

            vec3 applyHighlightsShadows(vec3 c, float hi, float sh) {
                // Lift / crush: hi > 0 lifts highlights, hi < 0 crushes
                // them. The curve is a soft lerp toward white/black.
                float luma = dot(c, vec3(0.2126, 0.7152, 0.0722));
                float hiFactor = smoothstep(0.5, 1.0, luma);
                float shFactor = 1.0 - smoothstep(0.0, 0.5, luma);
                vec3 lifted = c + vec3(hi) * hiFactor + vec3(sh) * shFactor;
                return clamp(lifted, 0.0, 1.0);
            }

            float hash12(vec2 p) {
                vec3 p3 = fract(vec3(p.xyx) * 0.1031);
                p3 += dot(p3, p3.yzx + 33.33);
                return fract((p3.x + p3.y) * p3.z);
            }

            vec3 applyHue(vec3 c, float degrees) {
                // Standard YIQ hue-rotation, written as explicit dot
                // products (avoids GLSL column-major confusion).
                float a = radians(degrees);
                float cosA = cos(a);
                float sinA = sin(a);
                vec3 r = vec3(0.299 + 0.701 * cosA + 0.168 * sinA,
                              0.587 - 0.587 * cosA + 0.330 * sinA,
                              0.114 - 0.114 * cosA - 0.497 * sinA);
                vec3 g = vec3(0.299 - 0.299 * cosA - 0.328 * sinA,
                              0.587 + 0.413 * cosA + 0.035 * sinA,
                              0.114 - 0.114 * cosA + 0.292 * sinA);
                vec3 b = vec3(0.299 - 0.299 * cosA + 1.250 * sinA,
                              0.587 - 0.587 * cosA - 1.050 * sinA,
                              0.114 + 0.886 * cosA - 0.203 * sinA);
                return vec3(dot(c, r), dot(c, g), dot(c, b));
            }

            float hslRangeWeight(float hueDegrees, float centerDegrees) {
                // Matches SelectiveHslMath: full weight at the center, zero at 60°.
                float distanceDegrees = abs(hueDegrees - centerDegrees);
                distanceDegrees = min(distanceDegrees, 360.0 - distanceDegrees);
                return 1.0 - smoothstep(0.0, 60.0, distanceDegrees);
            }

            vec3 rgbToHsl(vec3 color) {
                float maximum = max(max(color.r, color.g), color.b);
                float minimum = min(min(color.r, color.g), color.b);
                float delta = maximum - minimum;
                float lightness = (maximum + minimum) * 0.5;
                float saturation = delta <= 0.00001 ? 0.0 : delta / max(1.0 - abs(2.0 * lightness - 1.0), 0.00001);
                float hue = 0.0;
                if (delta > 0.00001) {
                    if (maximum == color.r) {
                        hue = 60.0 * mod((color.g - color.b) / delta, 6.0);
                    } else if (maximum == color.g) {
                        hue = 60.0 * ((color.b - color.r) / delta + 2.0);
                    } else {
                        hue = 60.0 * ((color.r - color.g) / delta + 4.0);
                    }
                    if (hue < 0.0) hue += 360.0;
                }
                return vec3(hue, clamp(saturation, 0.0, 1.0), clamp(lightness, 0.0, 1.0));
            }

            vec3 hslToRgb(vec3 hsl) {
                float chroma = (1.0 - abs(2.0 * hsl.z - 1.0)) * hsl.y;
                float hueSector = mod(hsl.x, 360.0) / 60.0;
                float secondary = chroma * (1.0 - abs(mod(hueSector, 2.0) - 1.0));
                vec3 rgb1;
                if (hueSector < 1.0) rgb1 = vec3(chroma, secondary, 0.0);
                else if (hueSector < 2.0) rgb1 = vec3(secondary, chroma, 0.0);
                else if (hueSector < 3.0) rgb1 = vec3(0.0, chroma, secondary);
                else if (hueSector < 4.0) rgb1 = vec3(0.0, secondary, chroma);
                else if (hueSector < 5.0) rgb1 = vec3(secondary, 0.0, chroma);
                else rgb1 = vec3(chroma, 0.0, secondary);
                return rgb1 + vec3(hsl.z - chroma * 0.5);
            }

            vec3 applySelectiveHsl(vec3 color) {
                float active = dot(abs(uHslAll.xyz), vec3(1.0)) +
                    dot(abs(uHslRed.xyz), vec3(1.0)) +
                    dot(abs(uHslYellow.xyz), vec3(1.0)) +
                    dot(abs(uHslGreen.xyz), vec3(1.0)) +
                    dot(abs(uHslCyan.xyz), vec3(1.0)) +
                    dot(abs(uHslBlue.xyz), vec3(1.0)) +
                    dot(abs(uHslMagenta.xyz), vec3(1.0));
                if (active < 0.000001) return color;

                vec3 hsl = rgbToHsl(clamp(color, 0.0, 1.0));
                if (hsl.y <= 0.00001) return color;
                float hueShift = 0.0;
                float saturationShift = 0.0;
                float lightnessShift = 0.0;
                // Sab rang (All): weight 1 har pixel par.
                hueShift += uHslAll.x;
                saturationShift += uHslAll.y;
                lightnessShift += uHslAll.z;
                float weight = hslRangeWeight(hsl.x, uHslRed.w);
                hueShift += uHslRed.x * weight;
                saturationShift += uHslRed.y * weight;
                lightnessShift += uHslRed.z * weight;
                weight = hslRangeWeight(hsl.x, uHslYellow.w);
                hueShift += uHslYellow.x * weight;
                saturationShift += uHslYellow.y * weight;
                lightnessShift += uHslYellow.z * weight;
                weight = hslRangeWeight(hsl.x, uHslGreen.w);
                hueShift += uHslGreen.x * weight;
                saturationShift += uHslGreen.y * weight;
                lightnessShift += uHslGreen.z * weight;
                weight = hslRangeWeight(hsl.x, uHslCyan.w);
                hueShift += uHslCyan.x * weight;
                saturationShift += uHslCyan.y * weight;
                lightnessShift += uHslCyan.z * weight;
                weight = hslRangeWeight(hsl.x, uHslBlue.w);
                hueShift += uHslBlue.x * weight;
                saturationShift += uHslBlue.y * weight;
                lightnessShift += uHslBlue.z * weight;
                weight = hslRangeWeight(hsl.x, uHslMagenta.w);
                hueShift += uHslMagenta.x * weight;
                saturationShift += uHslMagenta.y * weight;
                lightnessShift += uHslMagenta.z * weight;

                hsl.x = mod(hsl.x + hueShift + 360.0, 360.0);
                hsl.y = clamp(hsl.y + saturationShift, 0.0, 1.0);
                hsl.z = clamp(hsl.z + lightnessShift, 0.0, 1.0);
                return hslToRgb(hsl);
            }

            // ---- Colour Match (LAB mean/std transfer) ----
            // Same maths as ColorMatchMath.kt, so the preview, the
            // exported MP4 and the saved .cube LUT agree.
            vec3 srgbToLinear3(vec3 c) {
                vec3 low = c / 12.92;
                vec3 high = pow((c + 0.055) / 1.055, vec3(2.4));
                return mix(low, high, step(vec3(0.04045), c));
            }

            vec3 linearToSrgb3(vec3 c) {
                c = clamp(c, 0.0, 1.0);
                vec3 low = c * 12.92;
                vec3 high = 1.055 * pow(c, vec3(0.4166667)) - 0.055;
                return mix(low, high, step(vec3(0.0031308), c));
            }

            float labF(float t) {
                return t > 0.008856 ? pow(t, 0.3333333) : (7.787 * t + 0.1379310);
            }

            float labFInv(float t) {
                float t3 = t * t * t;
                return t3 > 0.008856 ? t3 : (t - 0.1379310) / 7.787;
            }

            vec3 rgbToLab(vec3 c) {
                vec3 lin = srgbToLinear3(clamp(c, 0.0, 1.0));
                float x = (0.4124564 * lin.r + 0.3575761 * lin.g + 0.1804375 * lin.b) / 0.95047;
                float y = 0.2126729 * lin.r + 0.7151522 * lin.g + 0.0721750 * lin.b;
                float z = (0.0193339 * lin.r + 0.1191920 * lin.g + 0.9503041 * lin.b) / 1.08883;
                float fx = labF(x);
                float fy = labF(y);
                float fz = labF(z);
                return vec3(116.0 * fy - 16.0, 500.0 * (fx - fy), 200.0 * (fy - fz));
            }

            vec3 labToRgb(vec3 lab) {
                float fy = (lab.x + 16.0) / 116.0;
                float fx = fy + lab.y / 500.0;
                float fz = fy - lab.z / 200.0;
                float x = labFInv(fx) * 0.95047;
                float y = labFInv(fy);
                float z = labFInv(fz) * 1.08883;
                float lr = 3.2404542 * x - 1.5371385 * y - 0.4985314 * z;
                float lg = -0.9692660 * x + 1.8760108 * y + 0.0415560 * z;
                float lb = 0.0556434 * x - 0.2040259 * y + 1.0572252 * z;
                return linearToSrgb3(vec3(lr, lg, lb));
            }

            float skinBand(float x, float a, float b, float c, float d) {
                return smoothstep(a, b, x) * (1.0 - smoothstep(c, d, x));
            }

            // Skin likelihood 0..1 (YCbCr), mirrored by ColorMatchMath.skinWeight.
            float skinWeight(vec3 c) {
                vec3 rgb = clamp(c, 0.0, 1.0);
                float cb = -0.168736 * rgb.r - 0.331264 * rgb.g + 0.5 * rgb.b + 0.5;
                float cr = 0.5 * rgb.r - 0.418688 * rgb.g - 0.081312 * rgb.b + 0.5;
                float y = 0.299 * rgb.r + 0.587 * rgb.g + 0.114 * rgb.b;
                return skinBand(cb, 0.30, 0.34, 0.50, 0.54) *
                    skinBand(cr, 0.52, 0.56, 0.68, 0.72) *
                    skinBand(y, 0.08, 0.14, 0.90, 0.97);
            }

            vec3 applyColorMatch(vec3 c) {
                if (uMatchIntensity <= 0.0001) return c;
                vec3 base = clamp(c, 0.0, 1.0);
                vec3 lab = rgbToLab(base);
                vec3 ratio = clamp(
                    uMatchStdRef / max(uMatchStdSrc, vec3(0.75)),
                    vec3(0.2), vec3(5.0)
                );
                vec3 target = uMatchMeanRef + (lab - uMatchMeanSrc) * ratio;
                target.x = clamp(target.x, lab.x - 45.0, lab.x + 45.0);
                // Chroma is a 2D vector: cap its length to keep the
                // reference hue direction (mirrors ColorMatchMath).
                vec2 chromaDelta = target.yz - lab.yz;
                float chromaShift = length(chromaDelta);
                if (chromaShift > 18.0) chromaDelta *= 18.0 / chromaShift;
                target.yz = lab.yz + chromaDelta;
                // Skin guard: keep skin chroma close to the source; tone may move.
                float keep = clamp(skinWeight(base) * uMatchSkin * 0.88, 0.0, 0.95);
                target.yz = mix(target.yz, lab.yz, keep);
                target.x = clamp(target.x, 0.0, 100.0);
                return mix(c, labToRgb(target), uMatchIntensity);
            }

            // Full per-pixel color chain (steps 1-11, then 15-17 below).
            // Denoise and sharpness run every neighbour tap through this
            // same function, so the spatial ops sample the GRADED image
            // rather than the raw texture (single-pass correct — no extra
            // FBO needed).
            //
            // Performance note: this is 5x the color chain per pixel, but
            // ONLY while denoise/sharpness are active (both sliders are
            // opt-in, default 0, and the whole block is skipped otherwise).
            // Each stage also early-outs on default uniform values, so the
            // common case (a few sliders moved) stays far below the worst
            // case. The alternative — a two-pass FBO — would halve the ALU
            // but adds framebuffer management inside Media3's drawFrame;
            // revisit if 4K60 profiling shows this stage is hot.
            vec3 applyColorChain(vec3 c) {

                // 1. Exposure (multiplicative, in stops)
                float expScale = pow(2.0, clamp(uExposure, -3.0, 3.0));
                c *= expScale;

                // 2. Brightness (additive, normalised -1..1)
                c += vec3(uBrightness);

                // 3. Lightness (midtone lift — distinct from brightness)
                float lumaL = dot(c, vec3(0.2126, 0.7152, 0.0722));
                float midWL = clamp(1.0 - abs(lumaL - 0.5) * 2.0, 0.0, 1.0);
                c += vec3(uLightness * 0.4 * midWL);

                // 4. Contrast (multiplicative around 0.5)
                c = applyContrast(c, uContrast);

                // 5. Whites / Blacks (levels remap). When whites+blacks
                // collapse the input range the mapping is degenerate:
                // bypass the remap instead of dividing by a tiny epsilon
                // (which would amplify noise ~1000x before the clamp).
                float bIn = max(uBlacks, 0.0) * 0.3;
                float bOut = max(-uBlacks, 0.0) * 0.3;
                float wIn = 1.0 - max(uWhites, 0.0) * 0.3;
                float wOut = 1.0 + min(uWhites, 0.0) * 0.3;
                if (wIn - bIn > 0.0001) {
                    c = (c - vec3(bIn)) / (wIn - bIn);
                    c = vec3(bOut) + c * (wOut - bOut);
                }

                // 6. Highlights / Shadows
                c = applyHighlightsShadows(c, uHighlights, uShadows);

                // 7. Clarity (midtone-localised contrast)
                float lumaC = dot(c, vec3(0.2126, 0.7152, 0.0722));
                float midWC = clamp(1.0 - abs(lumaC - 0.5) * 2.0, 0.0, 1.0);
                vec3 clarityC = (c - 0.5) * (1.0 + uClarity * 0.7) + 0.5;
                c = mix(c, clarityC, midWC * 0.9);

                // 8. Saturation
                c = applySaturation(c, uSaturation);

                // 8b. Vibrance (smart saturation: boosts muted colors more).
                // Mirrors the CPU thumbnail path (ColorGradingProcessor):
                // saturation is normalized to 0..1 so post-exposure values
                // can't invert the effect, with the same 0.5 response scale.
                if (uVibrance != 0.0) {
                    float maxV = max(max(c.r, c.g), c.b);
                    float minV = min(min(c.r, c.g), c.b);
                    float satV = maxV > 0.0 ? clamp((maxV - minV) / maxV, 0.0, 1.0) : 0.0;
                    float vibAmt = uVibrance * (1.0 - satV) * 0.5;
                    c = applySaturation(c, 1.0 + vibAmt);
                }

                // 9. Hue rotation
                if (uHue != 0.0) {
                    c = applyHue(c, uHue);
                }

                // 10. Temperature & Tint
                float rGain = 1.0 + uTemperature * 0.2;
                float bGain = 1.0 - uTemperature * 0.2;
                float gGain = 1.0 - uTint * 0.2;
                c.r *= rGain;
                c.g *= gGain;
                c.b *= bGain;

                // 11. Vignette (border shading toward black)
                if (uVignette > 0.0) {
                    float d = distance(vTextureCoord, vec2(0.5));
                    c *= 1.0 - uVignette * smoothstep(0.25, 0.85, d);
                }

                // 15. Fade (washed film look: lift blacks, slight desat)
                if (uFade > 0.0) {
                    float lumaF = dot(c, vec3(0.2126, 0.7152, 0.0722));
                    c = mix(c, vec3(lumaF), uFade * 0.25);
                    c = c * (1.0 - uFade * 0.22) + vec3(uFade * 0.16);
                }

                // 16. SDR tone-map look; this does not create HDR output.
                if (uHdr > 0.0) {
                    vec3 toneMapped = c / (c + vec3(1.0));
                    vec3 boosted = mix(c, toneMapped * 1.8, uHdr * 0.7);
                    c = mix(c, boosted, uHdr);
                }

                // 17. Brilliance midtone expansion
                if (uBrilliance != 0.0) {
                    float luma = dot(c, vec3(0.2126, 0.7152, 0.0722));
                    float midtoneWeight = 1.0 - abs(luma - 0.5) * 2.0;
                    c += vec3(uBrilliance * 0.25 * midtoneWeight);
                }

                // Selective HSL is part of the shared Adjust grade chain, so
                // the same result is used by preview and Transformer export.
                // The WHOLE grade (not just selective HSL) is gated by the
                // area mask + invert at the end of main(), so a box with
                // Invert ON grades outside and Invert OFF grades inside;
                // skin outside the chosen area stays natural. preview =
                // export because ColorGradingProcessor mirrors this mask.
                float areaMask = hslAreaMask(vTextureCoord);
                c = applySelectiveHsl(c);
                // Colour Match runs last so it targets the fully graded palette.
                c = applyColorMatch(c);

                return c;
            }

            void main() {
                vec4 src = texture2D(uTexSampler, vTextureCoord);
                // Area mask + invert gate for the WHOLE Adjust grade
                // (invert ON grades outside the box, OFF grades inside;
                // feather softens). areaMask = 1.0 when area disabled.
                float areaMask = hslAreaMask(vTextureCoord);

                // 12/13. Denoise (soft 4-tap blend) + sharpness (4-tap
                // unsharp mask). Every tap runs through applyColorChain,
                // so both ops work on the ADJUSTED color — never on the
                // raw texture. This mirrors the GPUImage engine, where
                // each filter stage samples the previous stage's output.
                vec3 c;
                if (uDenoise > 0.0 || uSharpness > 0.0) {
                    vec3 t0 = applyColorChain(src.rgb);
                    vec3 t1 = applyColorChain(texture2D(uTexSampler, vTextureCoord + vec2(uTexelSize.x, 0.0)).rgb);
                    vec3 t2 = applyColorChain(texture2D(uTexSampler, vTextureCoord - vec2(uTexelSize.x, 0.0)).rgb);
                    vec3 t3 = applyColorChain(texture2D(uTexSampler, vTextureCoord + vec2(0.0, uTexelSize.y)).rgb);
                    vec3 t4 = applyColorChain(texture2D(uTexSampler, vTextureCoord - vec2(0.0, uTexelSize.y)).rgb);
                    vec3 soft = t0 * 0.4 + (t1 + t2 + t3 + t4) * 0.15;
                    c = t0;
                    if (uDenoise > 0.0) {
                        // Edge-aware bilateral blend over the SAME four
                        // taps (no extra texture reads, so preview cost
                        // on low-end GPUs is unchanged): neighbours whose
                        // colour differs strongly from the centre — real
                        // edges — get near-zero weight, flat noisy areas
                        // average out. Identical shader in preview and
                        // export, so the result matches exactly.
                        float rangeSigma = mix(0.02, 0.12, uDenoise);
                        float invSigma2 = 1.0 / (rangeSigma * rangeSigma);
                        float w0 = 0.4;
                        float w1 = 0.15 * exp(-dot(t1 - t0, t1 - t0) * invSigma2);
                        float w2 = 0.15 * exp(-dot(t2 - t0, t2 - t0) * invSigma2);
                        float w3 = 0.15 * exp(-dot(t3 - t0, t3 - t0) * invSigma2);
                        float w4 = 0.15 * exp(-dot(t4 - t0, t4 - t0) * invSigma2);
                        vec3 bilateral = (t0 * w0 + t1 * w1 + t2 * w2 + t3 * w3 + t4 * w4)
                            / (w0 + w1 + w2 + w3 + w4);
                        c = mix(c, bilateral, uDenoise * 0.85);
                    }
                    if (uSharpness > 0.0) {
                        c = c + (c - soft) * (uSharpness * 1.6);
                    }
                } else {
                    c = applyColorChain(src.rgb);
                }

                // 14. Film grain, hashed at the actual input resolution.
                if (uGrain > 0.0) {
                    float g = hash12(vTextureCoord * uResolution) - 0.5;
                    c += vec3(g * uGrain * 0.28);
                }

                gl_FragColor = vec4(
                    // Gate the whole Adjust grade by the area mask +
                    // invert (splitMask is the separate before/after split
                    // blend). When area is disabled areaMask = 1.0 so
                    // existing split behaviour is unchanged.
                    mix(src.rgb, clamp(c, 0.0, 1.0), splitMask(vTextureCoord) * areaMask),
                    src.a);
            }
        """.trimIndent()
    }
}
