package com.apexstudio.app.data.capcutux

import com.apexstudio.app.data.text.TextPreset
import kotlin.math.abs

/**
 * Deterministic **on-device** prompt-to-[TextPreset] composer ("AI Text FX").
 *
 * Same prompt + style key + seed colors always produces the exact same valid,
 * opaque ARGB [TextPreset] with zero network calls, zero login, and zero
 * paywall. Uses only shared TextPreset fields so it compiles on all branches.
 */
data class AiTextFxStyleChip(
    val key: String,
    val label: String,
    val startArgb: Long,
    val endArgb: Long,
    val bgArgb: Long? = null,
    val fontFamily: String = "poppins",
    val letterSpacingEm: Float = 0.04f,
    val useGlow: Boolean = true,
    val useStroke: Boolean = false
)

object ApexAiTextFx {

    /** 16 curated style chips for the on-device AI Text FX composer. */
    val styleChips: List<AiTextFxStyleChip> = listOf(
        AiTextFxStyleChip("neon", "Neon", 0xFFE0FFFFL, 0xFF00E5FFL, 0xAA00171FL, "orbitron", 0.08f, useGlow = true),
        AiTextFxStyleChip("gold", "Gold", 0xFFFFEA70L, 0xFFC58B16L, 0xCC1A1000L, "cinzel", 0.12f, useGlow = true, useStroke = true),
        AiTextFxStyleChip("fire", "Fire", 0xFFFFFF8DL, 0xFFFF3D00L, 0xCC210700L, "bungee", 0.04f, useGlow = true, useStroke = true),
        AiTextFxStyleChip("ice", "Ice", 0xFFE3F9FFL, 0xFF38BDF8L, 0xBB041424L, "orbitron", 0.08f, useGlow = true),
        AiTextFxStyleChip("cinema", "Cinema", 0xFFFDF8EEL, 0xFF94A3B8L, 0xCC0A0A0CL, "bebas", 0.16f, useGlow = false),
        AiTextFxStyleChip("retro", "Retro", 0xFFFF75C3L, 0xFF00F5D4L, 0xDD1A0033L, "righteous", 0.06f, useGlow = true),
        AiTextFxStyleChip("pastel", "Pastel", 0xFFFFE4E6L, 0xFFC4B5FDL, 0x991E1B4BL, "poppins", 0.03f, useGlow = false),
        AiTextFxStyleChip("cyber", "Cyber", 0xFF7DFFFFL, 0xFF7C4DFFL, 0xDD041219L, "orbitron", 0.10f, useGlow = true, useStroke = true),
        AiTextFxStyleChip("luxury", "Luxury", 0xFFFFF1D0L, 0xFFC79D55L, 0xCC18130BL, "playfair", 0.10f, useGlow = true),
        AiTextFxStyleChip("minimal", "Minimal", 0xFFFFFFFFL, 0xFFCBD5E1L, null, "inter", 0.04f, useGlow = false),
        AiTextFxStyleChip("pop", "Pop", 0xFFFFEB3BL, 0xFFFF4081L, 0xFF1F2937L, "montserrat", 0.02f, useGlow = true, useStroke = true),
        AiTextFxStyleChip("sunset", "Sunset", 0xFFFFD180L, 0xFFFF4081L, 0xCC260A12L, "poppins", 0.04f, useGlow = true),
        AiTextFxStyleChip("ocean", "Ocean", 0xFFA7FFEBL, 0xFF0284C7L, 0xBB021B2EL, "bebas", 0.06f, useGlow = true),
        AiTextFxStyleChip("emerald", "Emerald", 0xFFB2FF59L, 0xFF10B981L, 0xCC031B12L, "montserrat", 0.05f, useGlow = true),
        AiTextFxStyleChip("chrome", "Chrome", 0xFFFFFFFFL, 0xFF64748BL, 0xCC0B0E14L, "anton", 0.06f, useGlow = false, useStroke = true),
        AiTextFxStyleChip("candy", "Candy", 0xFFFFD1DCL, 0xFF38BDF8L, 0xBB1E0B24L, "pacifico", 0.02f, useGlow = true)
    )

    private val chipMap: Map<String, AiTextFxStyleChip> = styleChips.associateBy { it.key }

    fun findChip(key: String): AiTextFxStyleChip =
        chipMap[key.trim().lowercase()] ?: styleChips.first()

    /** Ensures an ARGB long is fully opaque (alpha = 0xFF) and masked to 32 bits. */
    private fun ensureOpaque(argb: Long): Long = (argb and 0x00FFFFFFL) or 0xFF000000L

    private fun stableHash(input: String): Int {
        var h = 17
        for (ch in input) {
            h = h * 31 + ch.code
        }
        return if (h == Int.MIN_VALUE) 0 else abs(h)
    }

    /**
     * Composes a deterministic [TextPreset] from user [prompt], [styleKey], and
     * optional theme seed colors. Keyword hints gently tune typography/glow.
     */
    fun compose(
        prompt: String,
        styleKey: String = "neon",
        startArgb: Long? = null,
        endArgb: Long? = null
    ): TextPreset {
        val cleanPrompt = prompt.trim().ifEmpty { "Apex Title" }
        val lower = cleanPrompt.lowercase()
        val chip = findChip(styleKey)
        val hash = stableHash("$lower|${chip.key}|${startArgb ?: 0L}|${endArgb ?: 0L}")

        val resolvedStart = ensureOpaque(startArgb ?: chip.startArgb)
        val resolvedEnd = ensureOpaque(endArgb ?: chip.endArgb)

        val bold = !lower.contains("thin") && !lower.contains("soft")
        val italic = lower.contains("italic") || lower.contains("speed") ||
            lower.contains("fast") || lower.contains("drift")
        val wantsBox = lower.contains("box") || lower.contains("pill") ||
            lower.contains("badge") || lower.contains("card")
        val wantsGlow = chip.useGlow || lower.contains("glow") || lower.contains("neon") ||
            lower.contains("fire") || lower.contains("electric")
        val wantsStroke = chip.useStroke || lower.contains("outline") ||
            lower.contains("bold") || lower.contains("comic")

        val baseSize = when {
            lower.contains("big") || lower.contains("huge") || lower.contains("title") -> 1.14f
            lower.contains("small") || lower.contains("subtle") || lower.contains("caption") -> 0.94f
            else -> 1.00f + (hash % 12) * 0.01f
        }
        val spacing = when {
            lower.contains("wide") || lower.contains("cinema") || lower.contains("trailer") -> 0.14f
            lower.contains("tight") -> 0.0f
            else -> chip.letterSpacingEm
        }

        val bgArgb = when {
            wantsBox -> chip.bgArgb ?: 0xCC0F172AL
            lower.contains("clean") || lower.contains("transparent") -> null
            else -> chip.bgArgb
        }

        val idSuffix = (hash % 99999).toString().padStart(5, '0')
        return TextPreset(
            id = "ai_fx_${chip.key}_$idSuffix",
            name = "${chip.label} FX",
            category = "AI Text FX",
            colorArgb = resolvedStart,
            bgArgb = bgArgb,
            strokeColorArgb = if (wantsStroke) 0xFF0B0E14L else null,
            shadowColorArgb = if (!wantsGlow && bgArgb == null) 0xAA000000L else null,
            fontFamily = chip.fontFamily,
            isBold = bold,
            isItalic = italic,
            sizeScale = baseSize.coerceIn(0.85f, 1.30f),
            letterSpacingEm = spacing.coerceIn(0f, 0.25f),
            gradientStartArgb = resolvedStart,
            gradientEndArgb = resolvedEnd,
            glowColorArgb = if (wantsGlow) resolvedEnd else null
        )
    }
}
