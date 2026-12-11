package com.apexstudio.app.data.megapack

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlin.math.abs
import kotlin.math.sqrt

object AePresetImporter {

    const val MAX_FILE_BYTES = 4 * 1024 * 1024

    data class Conversion(
        val fileName: String,
        val preset: MegaPreset?,
        val converted: List<String>,
        val approximated: List<String>,
        val leftOut: List<String>,
        val error: String?
    )

    private const val MAX_LIST = 12

    // normalized key -> grade field name (canonical)
    private val KEY_MAP: Map<String, String> = mapOf(
        "brightness" to "brightness",
        "exposure" to "brightness",
        "contrast" to "contrast",
        "saturation" to "saturation",
        "highlights" to "highlights",
        "highlight" to "highlights",
        "shadows" to "shadows",
        "shadow" to "shadows",
        "temperature" to "warmth",
        "temp" to "warmth",
        "warmth" to "warmth",
        "tint" to "tint",
        "clarity" to "clarity",
        "sharpness" to "sharpness",
        "sharpen" to "sharpness",
        "sharpening" to "sharpness",
        "vignette" to "vignette",
        "vignetting" to "vignette",
        "vibrance" to "vibrance",
        "blacks" to "blacks",
        "black" to "blacks"
    )

    private val FIELD_DISPLAY: Map<String, String> = mapOf(
        "brightness" to "Brightness",
        "contrast" to "Contrast",
        "saturation" to "Saturation",
        "highlights" to "Highlights",
        "shadows" to "Shadows",
        "warmth" to "Warmth",
        "tint" to "Tint",
        "clarity" to "Clarity",
        "sharpness" to "Sharpness",
        "vignette" to "Vignette",
        "vibrance" to "Vibrance",
        "blacks" to "Blacks"
    )

    // lowercase substring -> display name (colour effects)
    private val COLOUR_EFFECTS: List<Pair<String, String>> = listOf(
        "adbe curvescustom" to "Curves",
        "adbe hue saturation" to "Hue/Saturation",
        "hue/saturation" to "Hue/Saturation",
        "hue saturation" to "Hue/Saturation",
        "adbe brightness & contrast" to "Brightness & Contrast",
        "brightness & contrast" to "Brightness & Contrast",
        "brightness and contrast" to "Brightness & Contrast",
        "adbe color balance" to "Color Balance",
        "color balance" to "Color Balance",
        "adbe levels" to "Levels",
        "adbe vibrance" to "Vibrance",
        "adbe sharpen" to "Sharpen",
        "adbe glow" to "Glow",
        "adbe tint" to "Tint",
        "adbe photo filter" to "Photo Filter",
        "photo filter" to "Photo Filter",
        "adbe lumetri" to "Lumetri",
        "lumetri" to "Lumetri",
        "curves" to "Curves",
        "levels" to "Levels",
        "vibrance" to "Vibrance",
        "sharpen" to "Sharpen",
        "glow" to "Glow"
    )

    private val NON_COLOUR_EFFECTS: List<Pair<String, String>> = listOf(
        "adbe fast blur" to "Fast Blur",
        "adbe gaussian blur" to "Gaussian Blur",
        "adbe transform" to "Transform",
        "adbe drop shadow" to "Drop Shadow",
        "fast blur" to "Fast Blur",
        "gaussian blur" to "Gaussian Blur"
    )

    fun convert(fileName: String, bytes: ByteArray): Conversion {
        return try {
            convertInternal(fileName, bytes)
        } catch (e: Exception) {
            Conversion(
                fileName = fileName,
                preset = null,
                converted = emptyList(),
                approximated = emptyList(),
                leftOut = emptyList(),
                error = "This file could not be read as an After Effects colour preset. Please try a different preset file."
            )
        }
    }

    private fun convertInternal(fileName: String, bytes: ByteArray): Conversion {
        if (bytes.isEmpty()) {
            return failure(fileName, "This file is empty. Please choose a preset file with content.")
        }
        if (bytes.size > MAX_FILE_BYTES) {
            return failure(fileName, "This file is too large. Please choose a preset under 4 MB.")
        }

        val id = presetId(fileName)
        val name = humanizedName(fileName)

        val text = try {
            String(bytes, Charsets.UTF_8)
        } catch (e: Exception) {
            ""
        }
        val trimmed = text.trimStart('﻿', ' ', '\n', '\r', '\t')

        return if (trimmed.startsWith("{") || trimmed.startsWith("[")) {
            convertJson(fileName, trimmed, id, name)
        } else {
            convertFfx(fileName, bytes, id, name)
        }
    }

    private fun failure(fileName: String, error: String): Conversion = Conversion(
        fileName = fileName,
        preset = null,
        converted = emptyList(),
        approximated = emptyList(),
        leftOut = emptyList(),
        error = error
    )

    private fun makePreset(id: String, name: String, grade: MegaGrade): MegaPreset = MegaPreset(
        id = id,
        name = name,
        category = MegaCategory.CCS,
        description = "Imported from an After Effects preset. Colour values were converted to an Apex colour look.",
        group = "My Presets",
        grade = grade,
        isUserImported = true
    )

    // ---------- JSON ----------

    private fun convertJson(
        fileName: String,
        text: String,
        id: String,
        name: String
    ): Conversion {
        val root: JsonElement = try {
            Json { ignoreUnknownKeys = true }.parseToJsonElement(text)
        } catch (e: Exception) {
            return failure(
                fileName,
                "This JSON file could not be read. Please make sure it is a valid After Effects preset export."
            )
        }

        val values = mutableMapOf<String, MutableList<Double>>()
        val converted = mutableListOf<String>()
        val approximated = mutableListOf<String>()
        val leftOut = mutableListOf<String>()

        walkJson(root, values, converted, approximated, leftOut)

        if (values.isEmpty()) {
            if (approximated.isNotEmpty()) {
                addDistinct(approximated, "Values approximated with a dark glossy AE-style grade")
                val preset = makePreset(id, name, defaultGrade(1.0f))
                return Conversion(
                    fileName = fileName,
                    preset = preset,
                    converted = converted.toList(),
                    approximated = approximated.take(MAX_LIST),
                    leftOut = leftOut.take(MAX_LIST),
                    error = null
                )
            }
            return Conversion(
                fileName = fileName,
                preset = null,
                converted = converted.toList(),
                approximated = approximated.take(MAX_LIST),
                leftOut = leftOut.take(MAX_LIST),
                error = "No colour settings were found in this file. It may not be a colour preset."
            )
        }

        val grade = gradeFromValues(values)
        return Conversion(
            fileName = fileName,
            preset = makePreset(id, name, grade),
            converted = converted.take(MAX_LIST),
            approximated = approximated.take(MAX_LIST),
            leftOut = leftOut.take(MAX_LIST),
            error = null
        )
    }

    private fun walkJson(
        element: JsonElement,
        values: MutableMap<String, MutableList<Double>>,
        converted: MutableList<String>,
        approximated: MutableList<String>,
        leftOut: MutableList<String>
    ) {
        when (element) {
            is JsonObject -> {
                for ((key, value) in element.entries) {
                    val normalizedKey = normalizeKey(key)
                    // Key itself may be an effect name, e.g. "Curves": {...}
                    detectColourEffect(key, approximated)
                    detectColourEffect(key, leftOut, nonColour = true)

                    if (value is JsonPrimitive && value.isString) {
                        val s = value.contentOrNull ?: ""
                        if (s.isNotBlank()) {
                            val before = approximated.size
                            detectColourEffect(s, approximated)
                            detectColourEffect(s, leftOut, nonColour = true)
                            val isEffectLikeKey = normalizedKey.contains("effect") ||
                                normalizedKey.contains("name") ||
                                normalizedKey.contains("type") ||
                                normalizedKey.contains("matchname") ||
                                normalizedKey.contains("match")
                            val looksLikeEffect = looksLikeEffectName(s)
                            if (approximated.size == before && !isRecognisedColour(s) && (isEffectLikeKey || looksLikeEffect)) {
                                addDistinct(leftOut, s.trim())
                            }
                        }
                    }
                    if (value is JsonPrimitive && !value.isString) {
                        val num = value.doubleOrNull
                        val field = KEY_MAP[normalizedKey]
                        if (num != null && field != null && num.isFinite()) {
                            values.getOrPut(field) { mutableListOf() }.add(normalizeNumeric(num))
                            val display = FIELD_DISPLAY[field] ?: field
                            addDistinct(converted, display)
                        }
                    }
                    walkJson(value, values, converted, approximated, leftOut)
                }
            }
            is JsonArray -> {
                for (item in element) {
                    if (item is JsonPrimitive && item.isString) {
                        val s = item.contentOrNull ?: ""
                        if (s.isNotBlank()) {
                            if (isRecognisedColour(s)) {
                                detectColourEffect(s, approximated)
                            } else if (looksLikeEffectName(s)) {
                                detectColourEffect(s, leftOut, nonColour = true)
                                if (!isRecognisedNonColour(s)) addDistinct(leftOut, s.trim())
                            }
                        }
                    }
                    walkJson(item, values, converted, approximated, leftOut)
                }
            }
            is JsonPrimitive -> {
                if (element.isString) {
                    val s = element.contentOrNull ?: ""
                    if (s.isNotBlank() && isRecognisedColour(s)) {
                        detectColourEffect(s, approximated)
                    }
                }
            }
        }
    }

    private fun gradeFromValues(values: Map<String, List<Double>>): MegaGrade {
        fun field(name: String, default: Float): Float {
            val list = values[name] ?: return default
            if (list.isEmpty()) return default
            var avg = 0.0
            for (v in list) avg += v
            avg /= list.size.toDouble()
            return avg.toFloat()
        }

        fun clamped(name: String, default: Float): Float =
            field(name, default).coerceIn(-0.6f, 0.6f)

        val vignette = clamped("vignette", 0f).coerceIn(0f, 0.6f)
        val sharpness = clamped("sharpness", 0f).coerceIn(0f, 0.6f)

        return MegaGrade(
            brightness = clamped("brightness", 0f),
            contrast = clamped("contrast", 0f),
            saturation = clamped("saturation", 0f),
            highlights = clamped("highlights", 0f),
            shadows = clamped("shadows", 0f),
            warmth = clamped("warmth", 0f),
            tint = clamped("tint", 0f),
            clarity = clamped("clarity", 0f),
            sharpness = sharpness,
            vignette = vignette,
            vibrance = clamped("vibrance", 0f),
            blacks = clamped("blacks", 0f)
        )
    }

    private fun normalizeNumeric(value: Double): Double {
        var v = value
        if (abs(v) > 2.0) v /= 100.0
        return v
    }

    // ---------- FFX ----------

    private fun convertFfx(
        fileName: String,
        bytes: ByteArray,
        id: String,
        name: String
    ): Conversion {
        val strings = extractAsciiStrings(bytes)
        val approximated = mutableListOf<String>()
        val leftOut = mutableListOf<String>()

        for (s in strings) {
            detectColourEffect(s, approximated)
            detectColourEffect(s, leftOut, nonColour = true)
        }

        if (approximated.isEmpty()) {
            return Conversion(
                fileName = fileName,
                preset = null,
                converted = emptyList(),
                approximated = emptyList(),
                leftOut = leftOut.take(MAX_LIST),
                error = "No colour effects were found in this file. It may be a motion, blur or shape preset rather than a colour preset."
            )
        }

        val hint = floatHint(bytes)
        val grade = scaledDefaultGrade(hint)
        addDistinct(
            approximated,
            "Exact AE values could not be read from the binary preset, so a matching dark glossy grade was approximated"
        )

        return Conversion(
            fileName = fileName,
            preset = makePreset(id, name, grade),
            converted = emptyList(),
            approximated = approximated.take(MAX_LIST),
            leftOut = leftOut.take(MAX_LIST),
            error = null
        )
    }

    private fun extractAsciiStrings(bytes: ByteArray): List<String> {
        val result = mutableListOf<String>()
        val sb = StringBuilder()
        for (b in bytes) {
            val code = b.toInt() and 0xFF
            if (code in 32..126) {
                sb.append(code.toChar())
            } else {
                if (sb.length >= 4) result.add(sb.toString())
                sb.setLength(0)
            }
        }
        if (sb.length >= 4) result.add(sb.toString())
        return result
    }

    private fun floatHint(bytes: ByteArray): Float {
        var sumAbs = 0.0
        var count = 0
        var i = 0
        while (i + 4 <= bytes.size) {
            val bits = ((bytes[i].toInt() and 0xFF) shl 24) or
                ((bytes[i + 1].toInt() and 0xFF) shl 16) or
                ((bytes[i + 2].toInt() and 0xFF) shl 8) or
                (bytes[i + 3].toInt() and 0xFF)
            val f = java.lang.Float.intBitsToFloat(bits)
            if (f.isFinite() && abs(f) > 0.001f && abs(f) <= 100f) {
                sumAbs += abs(f.toDouble())
                count++
            }
            i += 4
        }
        if (count == 0) return 1.0f
        val meanAbs = sumAbs / count.toDouble()
        // Weak hint only: scale around 1.0 based on typical magnitude.
        val hint = (meanAbs / 50.0).coerceIn(0.85, 1.15)
        return hint.toFloat()
    }

    // ---------- Shared helpers ----------

    private fun defaultGrade(scale: Float): MegaGrade = scaledDefaultGrade(scale)

    private fun scaledDefaultGrade(scale: Float): MegaGrade {
        fun s(v: Float): Float = (v * scale).coerceIn(-0.6f, 0.6f)
        return MegaGrade(
            brightness = s(-0.08f),
            contrast = s(0.30f),
            saturation = s(0.28f),
            highlights = s(0.05f),
            shadows = s(-0.25f),
            warmth = s(0.12f),
            tint = s(0.05f),
            clarity = s(0.25f),
            sharpness = s(0.18f).coerceIn(0f, 0.6f),
            vignette = s(0.20f).coerceIn(0f, 0.6f),
            vibrance = s(0.20f),
            blacks = s(-0.22f)
        )
    }

    private fun normalizeKey(key: String): String =
        key.lowercase().filter { it.isLetterOrDigit() }

    private fun isRecognisedColour(text: String): Boolean {
        val lower = text.lowercase()
        return COLOUR_EFFECTS.any { lower.contains(it.first) }
    }

    private fun isRecognisedNonColour(text: String): Boolean {
        val lower = text.lowercase()
        return NON_COLOUR_EFFECTS.any { lower.contains(it.first) }
    }

    private fun detectColourEffect(text: String, out: MutableList<String>, nonColour: Boolean = false) {
        val lower = text.lowercase()
        val table = if (nonColour) NON_COLOUR_EFFECTS else COLOUR_EFFECTS
        for ((needle, display) in table) {
            if (lower.contains(needle)) {
                addDistinct(out, display)
            }
        }
        if (!nonColour) {
            // Plain single-word names that may appear as whole strings
            val trimmed = text.trim()
            val plain = mapOf(
                "tint" to "Tint",
                "blur" to "Blur"
            )
            val key = trimmed.lowercase()
            if (plain.containsKey(key) && key == "tint") {
                addDistinct(out, plain.getValue(key))
            }
        }
    }

    private fun looksLikeEffectName(s: String): Boolean {
        val t = s.trim()
        if (t.length < 4 || t.length > 80) return false
        if (!t.any { it.isLetter() }) return false
        val lower = t.lowercase()
        val hints = listOf(
            "effect", "blur", "transform", "shadow", "glow", "curves",
            "levels", "sharpen", "vibrance", "tint", "filter", "lumetri",
            "color", "colour", "saturation", "brightness", "contrast"
        )
        if (hints.any { lower.contains(it) }) return true
        // Title-like strings with a space are plausible effect display names.
        return t.contains(' ') && t.all { it.isLetterOrDigit() || it == ' ' || it == '/' || it == '&' || it == '-' || it == '.' }
    }

    private fun addDistinct(list: MutableList<String>, value: String) {
        if (value.isBlank()) return
        if (list.size >= MAX_LIST) return
        if (!list.contains(value)) list.add(value)
    }

    private fun baseName(fileName: String): String {
        val clean = fileName.substringAfterLast('/').substringAfterLast('\\')
        val dot = clean.lastIndexOf('.')
        return if (dot > 0) clean.substring(0, dot) else clean
    }

    private fun presetId(fileName: String): String {
        val base = baseName(fileName).lowercase()
        val sb = StringBuilder()
        for (c in base) {
            if (c.isLetterOrDigit()) sb.append(c) else sb.append('_')
        }
        var sanitized = sb.toString().trim('_')
        while (sanitized.contains("__")) sanitized = sanitized.replace("__", "_")
        sanitized = sanitized.trim('_')
        if (sanitized.length > 40) sanitized = sanitized.substring(0, 40).trim('_')
        if (sanitized.isEmpty()) sanitized = "preset"
        return "ae_" + sanitized
    }

    private fun humanizedName(fileName: String): String {
        val base = baseName(fileName).replace('_', ' ').replace('-', ' ')
            .filter { it.isLetterOrDigit() || it == ' ' }
        val words = base.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        if (words.isEmpty()) return "Imported Preset"
        val title = words.joinToString(" ") { w ->
            w.lowercase().replaceFirstChar { c ->
                if (c.isLowerCase()) c.titlecase() else c.toString()
            }
        }
        return title.take(60)
    }

    // Keep sqrt import referenced intentionally for future distance helpers if needed.
    @Suppress("unused")
    private fun distanceHint(a: Float, b: Float): Float = sqrt((a - b) * (a - b))
}
