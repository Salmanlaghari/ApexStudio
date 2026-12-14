package com.apexstudio.app.data.script

/**
 * Data-only After Effects expression presets and import review.
 *
 * This file never executes, evaluates, or loads any script code. It only
 * stores preset expression strings and scans text for known patterns so an
 * import can be reviewed by the user.
 */
enum class AeScriptPreset(
    val label: String,
    val description: String,
    val expression: String
) {
    WIGGLE(
        "Wiggle",
        "Natural shake",
        "wiggle(2, 30)"
    ),
    WIGGLE_SOFT(
        "Wiggle Soft",
        "Subtle shake",
        "wiggle(1, 10)"
    ),
    LOOP_OUT(
        "Loop Out",
        "Loop expression out",
        "loopOut(\"cycle\")"
    ),
    BOUNCE(
        "Bounce",
        "Bouncing motion",
        "[position[0], position[1] - Math.abs(Math.sin(time * 4)) * 50 * Math.exp(-Math.max(0, time - inPoint) * 3)]"
    ),
    FADE_IN(
        "Fade In",
        "Fade in from transparent",
        "linear(time, inPoint, inPoint + 0.5, 0, 100)"
    ),
    FADE_OUT(
        "Fade Out",
        "Fade out to transparent",
        "linear(time, outPoint - 0.5, outPoint, 100, 0)"
    ),
    TYPEWRITER(
        "Typewriter",
        "Reveal text character by character",
        "const s = text.sourceText;\n" +
            "const n = Math.floor(linear(time, inPoint, inPoint + 1, 0, s.length));\n" +
            "s.substring(0, n);"
    ),
    SPIN(
        "Spin",
        "Continuous rotation",
        "time * 90"
    ),
    PULSE(
        "Pulse",
        "Gentle scale pulsing",
        "const s = 100 + Math.sin(time * 6) * 8;\n[s, s]"
    ),
    FLOAT(
        "Float",
        "Gentle up-down movement",
        "[position[0], position[1] + Math.sin(time * 2) * 20]"
    ),
    SLIDE_IN(
        "Slide In",
        "Slide in from the left",
        "[position[0] + easeOut(time, inPoint, inPoint + 0.8, -800, 0), position[1]]"
    ),
    ZOOM_POP(
        "Zoom Pop",
        "Pop-in scale animation",
        "const k = easeOut(time, inPoint, inPoint + 0.5, 0, 100);\n[k, k]"
    ),
    KEN_BURNS(
        "Ken Burns",
        "Slow pan and zoom across the frame",
        "const p = linear(time, inPoint, outPoint, 0, 1);\n" +
            "const s = 100 + easeOut(p, 0, 1, 0, 25);\n" +
            "[position[0] + linear(p, 0, 1, -40, 40), position[1] - linear(p, 0, 1, 20, -20)];\n[s, s]"
    ),
    SLIDESHOW_ZOOM(
        "Slideshow Zoom",
        "Steady zoom for slideshow photos",
        "const p = linear(time, inPoint, outPoint, 0, 1);\n" +
            "const s = 100 + easeOut(p, 0, 1, 0, 18);\n[s, s]"
    ),
    TITLE_REVEAL(
        "Title Reveal",
        "Scale and fade reveal for titles",
        "const k = easeOut(time, inPoint, inPoint + 0.6, 80, 100);\n" +
            "const o = linear(time, inPoint, inPoint + 0.6, 0, 100);\n[k, k]"
    ),
    GLITCH_SHAKE(
        "Glitch Shake",
        "Short jittery shake bursts",
        "const g = time * 24;\n" +
            "[position[0] + Math.sin(g * 3.1) * 12 * Math.sin(g), position[1] + Math.cos(g * 2.3) * 10 * Math.cos(g * 0.7)]"
    ),
    HEARTBEAT_ZOOM(
        "Heartbeat Zoom",
        "Double-pulse zoom rhythm",
        "const s = 100 + (Math.pow(Math.max(0, Math.sin(time * 7)), 3) * 7) + (Math.pow(Math.max(0, Math.sin(time * 7 - 0.9)), 3) * 5);\n[s, s]"
    ),
    SLOW_PUSH(
        "Slow Push",
        "Very slow push-in over the clip",
        "const p = linear(time, inPoint, outPoint, 0, 1);\n" +
            "const s = 100 + p * 12;\n[s + p * 4, s]"
    )
}

data class AeImportReview(
    val converted: List<String>,
    val approximately: List<String>,
    val leftOut: List<String>
)

object AeScriptParser {

    const val MAX_BYTES: Int = 256 * 1024

    fun isSafeSize(bytes: Int): Boolean = bytes in 0..MAX_BYTES

    fun review(scriptText: String): AeImportReview {
        if (scriptText.isEmpty()) {
            return AeImportReview(emptyList(), emptyList(), emptyList())
        }

        fun contains(pattern: String): Boolean =
            scriptText.contains(pattern, ignoreCase = true)

        val converted = mutableSetOf<String>()
        val approximately = mutableSetOf<String>()
        val leftOut = mutableSetOf<String>()

        // Converted: patterns with a direct, supported equivalent.
        if (contains("wiggle(")) converted.add("wiggle")
        if (contains("loopOut(")) converted.add("loopOut")
        if (contains("loopIn(")) converted.add("loopIn")
        if (contains("opacity")) converted.add("opacity")
        if (contains("rotation")) converted.add("rotation")
        if (contains("scale")) converted.add("scale")
        if (contains("position")) converted.add("position")
        if (contains("linear(")) converted.add("linear")
        if (contains("ease(")) converted.add("ease")
        if (contains("easeIn(")) converted.add("easeIn")
        if (contains("easeOut(")) converted.add("easeOut")
        if (contains("clamp(")) converted.add("clamp")

        // Approximately: patterns that can be approximated, not converted exactly.
        if (contains("Math.sin")) approximately.add("Math.sin")
        if (contains("Math.cos")) approximately.add("Math.cos")
        if (contains("random(")) approximately.add("random")
        if (contains("seedRandom")) approximately.add("seedRandom")
        if (contains("posterizeTime")) approximately.add("posterizeTime")
        if (contains("time")) approximately.add("time")
        if (contains("sourceText")) approximately.add("sourceText")

        // Left out: everything else detected, including unsupported APIs and
        // script-only features that have no supported equivalent.
        if (contains("valueAtTime")) leftOut.add("valueAtTime")
        if (contains("toComp")) leftOut.add("toComp")
        if (contains("fromComp")) leftOut.add("fromComp")
        if (contains("Math.abs")) leftOut.add("Math.abs")
        if (contains("Math.pow")) leftOut.add("Math.pow")
        if (contains("app.")) leftOut.add("app.")
        if (contains("thisComp")) leftOut.add("thisComp")
        if (contains("layer(")) leftOut.add("layer(")
        if (contains("effect(")) leftOut.add("effect(")
        if (contains("mask(")) leftOut.add("mask(")
        if (contains("camera")) leftOut.add("camera")
        if (contains("null")) leftOut.add("null")
        if (contains("File(")) leftOut.add("File(")
        if (contains("system.")) leftOut.add("system.")
        if (contains("alert(")) leftOut.add("alert(")
        if (scriptText.contains("$")) leftOut.add("$")

        return AeImportReview(
            converted = converted.sorted(),
            approximately = approximately.sorted(),
            leftOut = leftOut.sorted()
        )
    }

    fun presetFor(scriptText: String): AeScriptPreset? {
        if (scriptText.isEmpty()) return null

        fun contains(pattern: String): Boolean =
            scriptText.contains(pattern, ignoreCase = true)

        return when {
            contains("wiggle(") -> AeScriptPreset.WIGGLE
            contains("loopOut(") -> AeScriptPreset.LOOP_OUT
            contains("sourceText") -> AeScriptPreset.TYPEWRITER
            contains("kenBurns") || contains("slideshow") -> AeScriptPreset.KEN_BURNS
            contains("Math.sin") -> AeScriptPreset.FLOAT
            contains("rotation") && contains("time") -> AeScriptPreset.SPIN
            else -> null
        }
    }
}
