package com.apexstudio.app.data.text

import com.apexstudio.app.domain.model.CaptionWord
import com.apexstudio.app.domain.model.TextAnim21
import com.apexstudio.app.domain.model.TextOverlay
import com.apexstudio.app.domain.model.TextStyleSpec
import kotlin.math.PI
import kotlin.math.sin

/**
 * Text & Overlay Fix Pack v1.2 (adapted): per-frame TEXT_OVERLAY state.
 *
 * The pack assumed `Clip.Text` + a `RenderGraph` TEXT_OVERLAY step that do
 * not exist here; the real renderer already samples [TextAnimEngine]
 * every frame in preview (AnimatedTextOverlayView) and export
 * (TextOverlayGlEffect). This file is the pack's resolve/params contract
 * on top of that single engine, so preview = export by construction:
 * style, alpha, dx/dy, scale, rotation, blur, visibleChars, karaoke
 * activeWord and per-char dy/alpha for the 21 animations.
 */
data class TextFrameState(
    val alpha: Float,
    val dxFrac: Float,
    val dyFrac: Float,
    val scaleX: Float,
    val scaleY: Float,
    val rotationDeg: Float,
    val blurFrac: Float,
    val visibleChars: Int,
    val activeWord: Int,
    val perCharDyFrac: List<Float>,
    val perCharAlpha: List<Float>,
    val style: TextStyleSpec
) {
    /** Flat params for a renderer step (pack wiring contract). */
    fun params(): Map<String, Float> {
        val out = linkedMapOf(
            "alpha" to alpha,
            "dx" to dxFrac,
            "dy" to dyFrac,
            "scaleX" to scaleX,
            "scaleY" to scaleY,
            "rotationZ" to rotationDeg,
            "blur" to blurFrac,
            "visibleChars" to visibleChars.toFloat(),
            "activeWord" to activeWord.toFloat()
        )
        perCharDyFrac.forEachIndexed { i, v -> out["c${i}_dy"] = v }
        perCharAlpha.forEachIndexed { i, v -> out["c${i}_a"] = v }
        return out
    }
}

object TextAnimationEngine {

    /** Split [text] into karaoke words, timed proportionally to length. */
    fun splitIntoWords(text: String, startMs: Long, totalMs: Long): List<CaptionWord> {
        if (totalMs <= 0L) return emptyList()
        val parts = text.split(' ', '\t', '\n').filter { it.isNotEmpty() }
        if (parts.isEmpty()) return emptyList()
        val weights = parts.map { it.length.coerceAtLeast(1).toLong() }
        val totalWeight = weights.sum()
        val out = ArrayList<CaptionWord>(parts.size)
        var cursor = startMs
        for (i in parts.indices) {
            val end = if (i == parts.lastIndex) startMs + totalMs
            else cursor + totalMs * weights[i] / totalWeight
            out += CaptionWord(parts[i], cursor, end.coerceAtLeast(cursor))
            cursor = end
        }
        return out
    }

    /** Index of the karaoke word active at [timeMs], or -1 before the first. */
    fun wordAt(words: List<CaptionWord>, timeMs: Long): Int {
        if (words.isEmpty() || timeMs < words.first().startMs) return -1
        val idx = words.indexOfFirst { timeMs < it.endMs }
        return if (idx >= 0) idx else words.lastIndex
    }

    /**
     * Smooth-add fade for a plain text layer with no intro animation:
     * hard-cutting in at startMs is the "text smoothly add nahi hote"
     * complaint. Caption/karaoke slices are exempt (each slice fading
     * would flicker), as is any layer that already has an intro.
     * [TextAnimEngine.compute] applies this, so preview and export match.
     */
    fun smoothAddAlpha(overlay: TextOverlay, timeMs: Long, smoothMs: Long = 250L): Float {
        // The ApexStudio export watermark must stay pixel-identical on every
        // frame, including still-image exports; never fade it in.
        if (overlay.id == com.apexstudio.app.domain.model.APEX_WATERMARK_OVERLAY_ID) return 1f
        if (TextAnimEngine.normalizeIntro(overlay.animationType) != "NONE" ||
            overlay.captionStyleId != null ||
            overlay.karaokePhraseGroupId != null
        ) return 1f
        if (timeMs < overlay.startMs) return 0f
        val t = ((timeMs - overlay.startMs).toFloat() / smoothMs.coerceAtLeast(1L))
            .coerceIn(0f, 1f)
        return 1f - (1f - t) * (1f - t)
    }

    fun isSmoothAdd(overlay: TextOverlay): Boolean =
        overlay.id != com.apexstudio.app.domain.model.APEX_WATERMARK_OVERLAY_ID &&
            TextAnimEngine.normalizeIntro(overlay.animationType) == "NONE" &&
            overlay.captionStyleId == null && overlay.karaokePhraseGroupId == null

    /**
     * Full per-frame state. Alpha already includes smooth-add (inside
     * [TextAnimEngine.compute]) and keyframes; only the layer's own
     * [TextOverlay.opacity] is multiplied here.
     */
    fun resolve(overlay: TextOverlay, timeMs: Long, forExport: Boolean = false): TextFrameState {
        val state = TextAnimEngine.fullState(overlay, timeMs, forExport)
        val textLen = overlay.text.length
        val windowMs = when {
            overlay.endMs != Long.MAX_VALUE ->
                (overlay.endMs - overlay.startMs).coerceAtLeast(0L)
            overlay.animationWindowStartMs != null && overlay.animationWindowEndMs != null ->
                (overlay.animationWindowEndMs - overlay.animationWindowStartMs).coerceAtLeast(0L)
            // Open-ended layer with no real window: no karaoke schedule
            // is invented (activeWord stays -1 until words are persisted).
            else -> 0L
        }
        val words = overlay.captionWords.ifEmpty {
            splitIntoWords(overlay.text, overlay.startMs, windowMs)
        }
        val wave = TextAnimEngine.normalizeIntro(overlay.animationType) ==
            TextAnim21.WAVE_IN.engineId || state.staggerProgress != null
        val stagger = state.staggerProgress ?: 1f
        val perCharDy = ArrayList<Float>(textLen)
        val perCharAlpha = ArrayList<Float>(textLen)
        for (i in 0 until textLen) {
            if (wave && textLen > 1) {
                val p = (stagger * textLen - i).coerceIn(0f, 1f)
                perCharDy += sin(p * PI.toFloat()) * 0.02f
                perCharAlpha += (0.35f + 0.65f * p).coerceIn(0f, 1f)
            } else {
                perCharDy += 0f
                perCharAlpha += 1f
            }
        }
        return TextFrameState(
            alpha = (state.alpha * overlay.opacity).coerceIn(0f, 1f),
            dxFrac = state.transXFrac,
            dyFrac = state.transYFrac,
            scaleX = state.scaleX,
            scaleY = state.scaleY,
            rotationDeg = state.rotZDeg,
            blurFrac = state.blurFrac,
            visibleChars = (state.charsToShow ?: textLen).coerceIn(0, textLen),
            activeWord = wordAt(words, timeMs),
            perCharDyFrac = perCharDy,
            perCharAlpha = perCharAlpha,
            style = TextStyleSpec.from(overlay)
        )
    }

    /**
     * Tolerant karaoke-word reader for imported/legacy JSON shapes.
     * (Persisted projects carry [TextOverlay.captionWords] directly via
     * kotlinx-serialization — the pack's serializer-loss fix.)
     */
    fun readCaptionWords(raw: List<Map<String, Any?>>?): List<CaptionWord> {
        if (raw == null) return emptyList()
        return raw.mapNotNull { m ->
            val word = m["word"] as? String ?: return@mapNotNull null
            val start = (m["startMs"] as? Number)?.toLong() ?: return@mapNotNull null
            val end = (m["endMs"] as? Number)?.toLong() ?: return@mapNotNull null
            if (word.isBlank() || end < start) null else CaptionWord(word, start, end)
        }.sortedBy { it.startMs }
    }
}
