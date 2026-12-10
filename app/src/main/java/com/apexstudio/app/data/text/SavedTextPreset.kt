package com.apexstudio.app.data.text

import android.content.Context
import com.apexstudio.app.domain.model.TextOverlay
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

/**
 * A user-saved text look: font, colour, stroke/shadow/glow/pill,
 * gradient, intro/outro animation and bubble, captured from one text
 * item and re-applied to any other (round-2 device feedback, Prince
 * 10 Dec 2026: the "presets" tab). Words, position and timing are
 * deliberately NOT part of a preset — applying one keeps the target
 * item's text and place on the timeline.
 */
@Serializable
data class SavedTextPreset(
    val id: String,
    val name: String,
    /** True for the shipped starter set; starters cannot be deleted/renamed. */
    val isStarter: Boolean = false,
    val fontFamily: String = "sans",
    val isBold: Boolean = true,
    val isItalic: Boolean = false,
    val colorArgb: Long = 0xFFFFFFFFL,
    val bgArgb: Long? = null,
    val strokeColorArgb: Long? = null,
    val strokeWidthScale: Float = 1f,
    val shadowColorArgb: Long? = null,
    val shadowAngleDeg: Float = 45f,
    val shadowDistanceScale: Float = 1f,
    val shadowBlurScale: Float = 1f,
    val shadowOpacity: Float = 1f,
    val glowColorArgb: Long? = null,
    val glowBlurScale: Float = 1f,
    val bgPaddingScale: Float = 1f,
    val bgCornerRadiusScale: Float = 1f,
    val bgOpacity: Float = 1f,
    val gradientStartArgb: Long? = null,
    val gradientEndArgb: Long? = null,
    val letterSpacingEm: Float = 0f,
    val textAlign: String = "CENTER",
    val animationType: String = "NONE",
    val animationDurationMs: Long = 800L,
    val outroAnimationType: String = "NONE",
    val outroAnimationDurationMs: Long = 600L,
    val bubbleShape: String? = null,
    val bubbleColorArgb: Long? = null,
    val bubbleOutlineArgb: Long? = null,
    val bubbleTail: String = TextBubble.Tail.BOTTOM_LEFT.id
) {
    /** This look on [overlay]; words/position/timing/identity stay. */
    fun applyTo(overlay: TextOverlay): TextOverlay = overlay.copy(
        presetId = id,
        fontFamily = fontFamily,
        isBold = isBold,
        isItalic = isItalic,
        colorArgb = colorArgb,
        bgArgb = bgArgb,
        strokeColorArgb = strokeColorArgb,
        strokeWidthScale = strokeWidthScale.coerceIn(0.1f, 4f),
        shadowColorArgb = shadowColorArgb,
        shadowAngleDeg = shadowAngleDeg,
        shadowDistanceScale = shadowDistanceScale.coerceIn(0f, 4f),
        shadowBlurScale = shadowBlurScale.coerceIn(0f, 4f),
        shadowOpacity = shadowOpacity.coerceIn(0f, 1f),
        glowColorArgb = glowColorArgb,
        glowBlurScale = glowBlurScale.coerceIn(0f, 4f),
        bgPaddingScale = bgPaddingScale.coerceIn(0f, 3f),
        bgCornerRadiusScale = bgCornerRadiusScale.coerceIn(0f, 3f),
        bgOpacity = bgOpacity.coerceIn(0f, 1f),
        gradientStartArgb = gradientStartArgb,
        gradientEndArgb = gradientEndArgb,
        letterSpacingEm = letterSpacingEm.coerceIn(-0.2f, 1f),
        textAlign = textAlign,
        animationType = animationType,
        animationDurationMs = animationDurationMs.coerceIn(100L, 10_000L),
        outroAnimationType = outroAnimationType,
        outroAnimationDurationMs = outroAnimationDurationMs.coerceIn(100L, 10_000L),
        bubbleShape = TextBubble.Shape.fromId(bubbleShape)?.id,
        bubbleColorArgb = bubbleColorArgb,
        bubbleOutlineArgb = bubbleOutlineArgb,
        bubbleTail = TextBubble.Tail.fromId(bubbleTail).id
    )

    companion object {
        /** Capture the look of [overlay] under [name]. */
        fun capture(id: String, name: String, overlay: TextOverlay): SavedTextPreset =
            SavedTextPreset(
                id = id,
                name = name.trim(),
                fontFamily = overlay.fontFamily,
                isBold = overlay.isBold,
                isItalic = overlay.isItalic,
                colorArgb = overlay.colorArgb,
                bgArgb = overlay.bgArgb,
                strokeColorArgb = overlay.strokeColorArgb,
                strokeWidthScale = overlay.strokeWidthScale,
                shadowColorArgb = overlay.shadowColorArgb,
                shadowAngleDeg = overlay.shadowAngleDeg,
                shadowDistanceScale = overlay.shadowDistanceScale,
                shadowBlurScale = overlay.shadowBlurScale,
                shadowOpacity = overlay.shadowOpacity,
                glowColorArgb = overlay.glowColorArgb,
                glowBlurScale = overlay.glowBlurScale,
                bgPaddingScale = overlay.bgPaddingScale,
                bgCornerRadiusScale = overlay.bgCornerRadiusScale,
                bgOpacity = overlay.bgOpacity,
                gradientStartArgb = overlay.gradientStartArgb,
                gradientEndArgb = overlay.gradientEndArgb,
                letterSpacingEm = overlay.letterSpacingEm,
                textAlign = overlay.textAlign,
                animationType = overlay.animationType,
                animationDurationMs = overlay.animationDurationMs,
                outroAnimationType = overlay.outroAnimationType,
                outroAnimationDurationMs = overlay.outroAnimationDurationMs,
                bubbleShape = overlay.bubbleShape,
                bubbleColorArgb = overlay.bubbleColorArgb,
                bubbleOutlineArgb = overlay.bubbleOutlineArgb,
                bubbleTail = overlay.bubbleTail
            )

        /**
         * Original starter looks so the Presets tab is useful on first
         * open. Deterministic style+animation combos, honest names.
         */
        val starters: List<SavedTextPreset> = listOf(
            SavedTextPreset(
                id = "starter_clean_title", name = "Clean Title", isStarter = true,
                colorArgb = 0xFFFFFFFFL, shadowColorArgb = 0xAA000000L,
                animationType = "FADE_IN"
            ),
            SavedTextPreset(
                id = "starter_gold_premiere", name = "Gold Premiere", isStarter = true,
                colorArgb = 0xFFFFD700L, gradientStartArgb = 0xFFFFEA8AL,
                gradientEndArgb = 0xFFB8860BL, shadowColorArgb = 0xAA2A1A00L,
                animationType = "ZOOM_IN", outroAnimationType = "FADE_OUT"
            ),
            SavedTextPreset(
                id = "starter_neon_pop", name = "Neon Pop", isStarter = true,
                colorArgb = 0xFFFFFFFFL, glowColorArgb = 0xFF00E5FFL,
                strokeColorArgb = 0xFF003A4DL, animationType = "POP_SPRING"
            ),
            SavedTextPreset(
                id = "starter_caption_pill", name = "Caption Pill", isStarter = true,
                colorArgb = 0xFFFFFFFFL, bgArgb = 0xCC000000L,
                animationType = "SLIDE_UP"
            ),
            SavedTextPreset(
                id = "starter_comic_burst", name = "Comic Burst", isStarter = true,
                colorArgb = 0xFF3A2A00L, bubbleShape = TextBubble.Shape.BURST.id,
                bubbleColorArgb = 0xFFFFD93DL, bubbleOutlineArgb = 0xFF3A2A00L,
                bubbleTail = TextBubble.Tail.NONE.id, animationType = "POP_SPRING"
            ),
            SavedTextPreset(
                id = "starter_speech", name = "Speech Bubble", isStarter = true,
                colorArgb = 0xFF14181FL, bubbleShape = TextBubble.Shape.ROUND.id,
                bubbleColorArgb = 0xFFFFFFFFL, bubbleOutlineArgb = 0xFF14181FL,
                animationType = "FADE_IN"
            ),
            SavedTextPreset(
                id = "starter_typewriter", name = "Typewriter Note", isStarter = true,
                colorArgb = 0xFFFFFFFFL, bgArgb = 0xCC14181FL,
                animationType = "TYPEWRITER", animationDurationMs = 1600L
            ),
            SavedTextPreset(
                id = "starter_soft_glow", name = "Soft Glow", isStarter = true,
                colorArgb = 0xFFFFFFFFL, glowColorArgb = 0xFFFF8FC7L,
                animationType = "BLUR_IN", outroAnimationType = "BLUR_OUT"
            )
        )
    }
}

/**
 * On-device store for user text presets, following the
 * `.apexpreset` user-store pattern (UserPresetRepository): app-private
 * JSON, atomic temp-file + rename writes, dedupe and validation on
 * load. Presets persist across projects; starters ship in code and
 * are never written to the store.
 */
class SavedTextPresetStore(context: Context) {

    private val file = File(File(context.filesDir, "text_presets"), "user_text_presets.json")

    fun loadUserPresets(): List<SavedTextPreset> = readUserPresets() ?: emptyList()

    /**
     * Null when a store file exists but cannot be read or decoded.
     * Mutations must refuse to write in that state: treating an
     * unreadable store as "empty" and then saving would silently
     * destroy every preset the user had saved.
     */
    private fun readUserPresets(): List<SavedTextPreset>? {
        if (!file.exists()) return emptyList()
        val text = runCatching { file.readText() }
            .onFailure { e ->
                android.util.Log.e("SavedTextPresetStore", "Failed to read presets", e)
            }
            .getOrNull() ?: return null
        if (text.isBlank()) return emptyList()
        return decodeOrNull(text).also {
            if (it == null) {
                android.util.Log.e("SavedTextPresetStore", "Preset store is unreadable; keeping it untouched")
            }
        }
    }

    /** Starters first, then the user's own (a user id never shadows a starter). */
    fun loadAll(): List<SavedTextPreset> = merged(loadUserPresets())

    /**
     * Save [preset]. Saving under a name the user already has replaces
     * that preset (dedupe by name, case-insensitive) instead of
     * piling up copies. Returns the stored list, or null when the
     * preset is invalid (blank name/id).
     */
    fun save(preset: SavedTextPreset): List<SavedTextPreset>? {
        val clean = validated(preset) ?: return null
        val stored = readUserPresets() ?: return null
        val current = stored.filterNot {
            it.id == clean.id || it.name.equals(clean.name, ignoreCase = true)
        }
        val next = current + clean.copy(isStarter = false)
        write(next)
        return merged(next)
    }

    fun delete(id: String): List<SavedTextPreset> {
        val stored = readUserPresets() ?: return loadAll()
        val next = stored.filterNot { it.id == id }
        write(next)
        return merged(next)
    }

    fun rename(id: String, newName: String): List<SavedTextPreset>? {
        val name = newName.trim()
        if (name.isEmpty()) return null
        val current = readUserPresets() ?: return null
        if (current.none { it.id == id }) return null
        if (current.any { it.id != id && it.name.equals(name, ignoreCase = true) }) return null
        val next = current.map { if (it.id == id) it.copy(name = name) else it }
        write(next)
        return merged(next)
    }

    private fun write(presets: List<SavedTextPreset>) {
        file.parentFile?.mkdirs()
        // Temp file + rename: a crash mid-write must never leave a
        // truncated store behind (same pattern as UserPresetRepository).
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.writeText(encode(presets))
        if (!tmp.renameTo(file)) {
            // Same-directory rename should not fail; if it does, move
            // via NIO replace instead of rewriting the live file in
            // place (a failed in-place write would truncate the
            // store). The temp file is only removed once the move
            // has succeeded.
            java.nio.file.Files.move(
                tmp.toPath(), file.toPath(),
                java.nio.file.StandardCopyOption.REPLACE_EXISTING
            )
        }
    }

    companion object {
        private val json = Json { ignoreUnknownKeys = true; isLenient = true; encodeDefaults = true }

        fun encode(presets: List<SavedTextPreset>): String =
            json.encodeToString(
                kotlinx.serialization.builtins.ListSerializer(SavedTextPreset.serializer()),
                presets
            )

        /** Lenient decode: malformed entries drop out, the rest survive. */
        fun decode(text: String): List<SavedTextPreset> = decodeOrNull(text) ?: emptyList()

        /** Null when [text] is not a preset list at all (corrupt store). */
        fun decodeOrNull(text: String): List<SavedTextPreset>? {
            if (text.isBlank()) return emptyList()
            val parsed = try {
                json.decodeFromString(
                    kotlinx.serialization.builtins.ListSerializer(SavedTextPreset.serializer()),
                    text
                )
            } catch (e: Exception) {
                return null
            }
            return parsed.mapNotNull { validated(it)?.copy(isStarter = false) }
                .distinctBy { it.id }
        }

        fun merged(user: List<SavedTextPreset>): List<SavedTextPreset> {
            val starterIds = SavedTextPreset.starters.mapTo(HashSet()) { it.id }
            return SavedTextPreset.starters + user.filter { it.id !in starterIds }
        }

        /** Null when unusable; otherwise a clamped, trimmed copy. */
        fun validated(preset: SavedTextPreset): SavedTextPreset? {
            if (preset.id.isBlank() || preset.name.isBlank()) return null
            return preset.copy(
                name = preset.name.trim().take(48),
                strokeWidthScale = preset.strokeWidthScale.coerceIn(0.1f, 4f),
                shadowOpacity = preset.shadowOpacity.coerceIn(0f, 1f),
                bgOpacity = preset.bgOpacity.coerceIn(0f, 1f),
                letterSpacingEm = preset.letterSpacingEm.coerceIn(-0.2f, 1f),
                animationDurationMs = preset.animationDurationMs.coerceIn(100L, 10_000L),
                outroAnimationDurationMs = preset.outroAnimationDurationMs.coerceIn(100L, 10_000L),
                bubbleShape = TextBubble.Shape.fromId(preset.bubbleShape)?.id,
                bubbleTail = TextBubble.Tail.fromId(preset.bubbleTail).id
            )
        }
    }
}
