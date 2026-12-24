package com.apexstudio.app.data.drive

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** The 15 user settings from filter-library-settings.ts, plus strength. */
data class ShaderSettings(
    val strength: Float = 1f,
    val speed: Float = 1f,
    val size: Float = 1f,
    val angle: Float = 0f,
    val tintHex: String = "#ffffff",
    val blendMode: Int = 0,
    val brightness: Float = 0f,
    val contrast: Float = 1f,
    val saturation: Float = 1f,
    val temperature: Float = 0f,
    val tintShift: Float = 0f,
    val sharpness: Float = 0f,
    val vignette: Float = 0f,
    val grain: Float = 0f,
    val compareBypass: Boolean = false,
) {
    val tintRgb: FloatArray
        get() {
            val h = tintHex.removePrefix("#")
            val full = if (h.length == 3) h.map { "$it$it" }.joinToString("") else h
            val n = full.toLongOrNull(16) ?: 0xFFFFFFL
            return floatArrayOf(
                ((n shr 16) and 255) / 255f,
                ((n shr 8) and 255) / 255f,
                (n and 255) / 255f,
            )
        }
}

object ShaderBlendModes {
    val names = listOf("normal", "screen", "multiply", "overlay", "soft-light", "difference")
}

/** Live per-item settings shared by preview, export and thumbnails. */
object ShaderSettingsStore {
    private val _settings = MutableStateFlow<Map<String, ShaderSettings>>(emptyMap())
    val settings: StateFlow<Map<String, ShaderSettings>> = _settings.asStateFlow()

    fun get(id: String): ShaderSettings = _settings.value[id] ?: ShaderSettings()

    fun update(id: String, settings: ShaderSettings) {
        _settings.value = _settings.value + (id to settings)
    }

    fun reset(id: String) {
        _settings.value = _settings.value - id
    }

    fun resetForTesting() {
        _settings.value = emptyMap()
    }
}

object ShaderSourceValidator {
    val ALLOWED = setOf(
        "u_tex", "u_texel", "u_strength", "u_time",
        "u_brightness", "u_contrast", "u_saturation", "u_bypass",
    )
    const val MAX_BYTES = 1024L * 1024L
    private val UNIFORM = Regex("""uniform\s+\w+\s+(u_\w+)\s*;""")
    private val FORBIDDEN = Regex("""#version|#extension|#include|TODO|placeholder|\.\.\.""", RegexOption.IGNORE_CASE)

    /** Returns null when the shader is valid, or a short reason when it must be rejected. */
    fun reject(source: String): String? {
        val bytes = source.toByteArray(Charsets.UTF_8).size
        if (bytes == 0 || bytes > MAX_BYTES) return "Shader file size is not allowed"
        if (!source.contains("void main()")) return "Shader has no main()"
        if (!source.contains("gl_FragColor")) return "Shader has no output"
        if (!source.contains("v_uv")) return "Shader uses the wrong texture coordinate"
        if (FORBIDDEN.containsMatchIn(source)) return "Shader contains a forbidden directive or placeholder"
        if (source.count { it == '{' } != source.count { it == '}' }) return "Shader has unbalanced braces"
        if (source.count { it == '(' } != source.count { it == ')' }) return "Shader has unbalanced parentheses"
        UNIFORM.findAll(source).forEach { match ->
            if (match.groupValues[1] !in ALLOWED) return "Shader uses a disallowed uniform"
        }
        if (source.count { it == '`' } != 0) return "Shader contains an invalid character"
        return null
    }

    fun isValid(source: String): Boolean = reject(source) == null
}

/** Adapts a FlowMusic pack shader (u_tex / v_uv contract) to the app GL hosts. */
object ShaderPackAdapter {
    private const val HOST_UNIFORMS = """
uniform float u_size;
uniform float u_angle;
uniform vec3 u_tint;
uniform float u_temp;
uniform float u_tintShift;
uniform float u_sharpness;
uniform float u_vignette;
uniform float u_grain;
uniform float u_blend;
"""

    private const val HOST_MAIN = """
void main() {
    apexShaderMain();
    vec4 apexResult = gl_FragColor;
    vec4 apexOriginal = texture2D(u_tex, v_uv);
    vec3 c = apexResult.rgb;
    if (u_sharpness > 0.001) {
        vec3 blur = (texture2D(u_tex, clamp(v_uv + vec2(u_texel.x, 0.0), 0.0, 1.0)).rgb
            + texture2D(u_tex, clamp(v_uv - vec2(u_texel.x, 0.0), 0.0, 1.0)).rgb
            + texture2D(u_tex, clamp(v_uv + vec2(0.0, u_texel.y), 0.0, 1.0)).rgb
            + texture2D(u_tex, clamp(v_uv - vec2(0.0, u_texel.y), 0.0, 1.0)).rgb) * 0.25;
        c += (c - blur) * u_sharpness;
    }
    c *= vec3(1.0 + 0.12 * u_temp, 1.0, 1.0 - 0.12 * u_temp);
    c += vec3(-0.04, 0.06, -0.04) * u_tintShift;
    float apexDist = distance(v_uv, vec2(0.5));
    c *= mix(1.0, smoothstep(0.85, 0.25, apexDist), clamp(u_vignette, 0.0, 1.0));
    if (u_grain > 0.001) {
        float apexNoise = fract(sin(dot(v_uv * vec2(437.0, 517.0) + u_time,
            vec2(12.9898, 78.233))) * 43758.5453) - 0.5;
        c += apexNoise * 0.25 * u_grain;
    }
    vec3 base = apexOriginal.rgb;
    if (u_blend > 0.5 && u_blend < 1.5) c = 1.0 - (1.0 - base) * (1.0 - c);
    else if (u_blend > 1.5 && u_blend < 2.5) c = base * c;
    else if (u_blend > 2.5 && u_blend < 3.5) c = mix(2.0 * base * c, 1.0 - 2.0 * (1.0 - base) * (1.0 - c), step(0.5, base));
    else if (u_blend > 3.5 && u_blend < 4.5) c = (1.0 - 2.0 * c) * base * base + 2.0 * c * base;
    else if (u_blend > 4.5) c = abs(base - c);
    gl_FragColor = vec4(clamp(c, 0.0, 1.0), apexResult.a);
}
"""

    /** Pack contract source with template tokens and host post-pass, still in u_tex / v_uv names. */
    fun wrapPack(source: String): String {
        val tokens = source
            .replace("__SIZE__", "u_size")
            .replace("__ANGLE__", "u_angle")
            .replace("__TINT__", "u_tint")
            .replace("__TEMP__", "u_temp")
            .replace("__TINT_SHIFT__", "u_tintShift")
        val withUniforms = tokens.replaceFirst("varying vec2 v_uv;", "varying vec2 v_uv;\n$HOST_UNIFORMS")
        val renamedMain = withUniforms.replaceFirst("void main()", "void apexShaderMain()")
        return renamedMain + "\n" + HOST_MAIN
    }

    /** Source for FxGlEffect: same wrapper, renamed to uTexSampler / vTextureCoord. */
    fun toFxGlsl(source: String): String {
        val wrapped = wrapPack(source)
        // AE Laghari pack shaders use the u_uv / u_progress / u_time
        // contract; rewrite them to the FxGlEffect host contract.
        return if (source.contains("varying vec2 u_uv")) {
            wrapped
                .replace(Regex("""\bu_uv\b"""), "vTextureCoord")
                .replace(Regex("""\bu_tex\b"""), "uTexSampler")
                .replace(Regex("""\bu_progress\b"""), "uProgress")
                .replace(Regex("""\bu_time\b"""), "uTime")
        } else {
            wrapped
                .replace(Regex("""\bv_uv\b"""), "vTextureCoord")
                .replace(Regex("""\bu_tex\b"""), "uTexSampler")
        }
    }
}
