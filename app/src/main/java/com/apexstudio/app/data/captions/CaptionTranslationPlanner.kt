package com.apexstudio.app.data.captions

import com.apexstudio.app.domain.model.TextOverlay
import java.util.UUID

/**
 * Pure decision + mapping logic for on-device caption translation
 * (ML Kit Translate). No Android or ML Kit imports — everything here is
 * JVM-unit-testable; [CaptionTranslationEngine] is the only file that
 * touches ML Kit.
 *
 * Model: captions live on a clip as [TextOverlay]s. The original lane is
 * `presetId == "caption_auto"`; the translated lane produced here is
 * `presetId == [TRANSLATED_PRESET_ID]`. Rendering/export draw every
 * non-blank overlay generically, so a translated lane needs no render
 * changes — but it also means a clip must never carry two translated
 * lanes at once (they would double-render). The controller guarantees
 * that by replacing the whole translated lane on every apply.
 */
object CaptionTranslationPlanner {

    const val TRANSLATED_PRESET_ID = "caption_translated"
    const val ORIGINAL_PRESET_ID = "caption_auto"

    /** The Whisper UI's "auto" (detect) setting; see [resolveSource]. */
    const val SOURCE_AUTO = "auto"

    /** Default source when the caption language was auto-detected. */
    const val DEFAULT_SOURCE = "en"

    data class Language(val code: String, val name: String)

    /**
     * Languages offered for source and target. A curated subset of the
     * languages ML Kit Translate supports on-device — the Whisper-offered
     * set (en/ur/hi) first so caption round-trips always work. Single
     * source of truth: UI chips and engine validation both derive from it.
     */
    val supportedLanguages: List<Language> = listOf(
        Language("en", "English"),
        Language("ur", "Urdu"),
        Language("hi", "Hindi"),
        Language("ar", "Arabic"),
        Language("bn", "Bengali"),
        Language("fa", "Persian"),
        Language("es", "Spanish"),
        Language("fr", "French"),
        Language("de", "German"),
        Language("pt", "Portuguese"),
        Language("tr", "Turkish"),
        Language("ru", "Russian"),
        Language("id", "Indonesian"),
        Language("ms", "Malay"),
        Language("it", "Italian"),
        Language("nl", "Dutch"),
        Language("pl", "Polish"),
        Language("uk", "Ukrainian"),
        Language("ja", "Japanese"),
        Language("ko", "Korean"),
        // ML Kit's tag for Simplified Chinese is the full "zh-CN" form.
        Language("zh-CN", "Chinese (Simplified)")
    )

    private val supportedCodes: Set<String> = supportedLanguages.map { it.code }.toSet()

    fun isSupported(code: String): Boolean = code in supportedCodes

    fun nameFor(code: String?): String? =
        supportedLanguages.firstOrNull { it.code == code }?.name

    /** Outcome of resolving the user's source-language selection. */
    sealed interface SourceDecision {
        /** [assumed] is true when "auto" fell back to [DEFAULT_SOURCE]. */
        data class Resolved(val code: String, val assumed: Boolean) : SourceDecision
        data object Unsupported : SourceDecision
    }

    /**
     * Whisper transcription does not surface the detected language, so an
     * "auto" caption run has no recorded source language. Defaulting to
     * English silently would mistranslate Urdu/Hindi auto-captions, so the
     * decision is explicit: the UI shows the assumption and lets the user
     * override the source before translating.
     */
    fun resolveSource(requested: String): SourceDecision = when {
        requested == SOURCE_AUTO -> SourceDecision.Resolved(DEFAULT_SOURCE, assumed = true)
        isSupported(requested) -> SourceDecision.Resolved(requested, assumed = false)
        else -> SourceDecision.Unsupported
    }

    enum class PlanDecision {
        READY,
        NEEDS_DOWNLOAD_CONFIRM,
        SAME_LANGUAGE,
        UNSUPPORTED_SOURCE,
        UNSUPPORTED_TARGET
    }

    /**
     * What tapping "Translate captions" should do next. A download may
     * only ever start from [PlanDecision.NEEDS_DOWNLOAD_CONFIRM] plus an
     * explicit user confirmation — never silently.
     */
    fun plan(source: String, target: String, alreadyDownloaded: Boolean): PlanDecision = when {
        !isSupported(source) -> PlanDecision.UNSUPPORTED_SOURCE
        !isSupported(target) -> PlanDecision.UNSUPPORTED_TARGET
        source == target -> PlanDecision.SAME_LANGUAGE
        alreadyDownloaded -> PlanDecision.READY
        else -> PlanDecision.NEEDS_DOWNLOAD_CONFIRM
    }

    /**
     * A unit of text to translate: one or more source overlays whose
     * combined window the single translated overlay will occupy.
     * [endMsExclusive] is the half-open end of the window.
     */
    data class TranslationGroup(
        val template: TextOverlay,
        val sourceText: String,
        val startMs: Long,
        val endMsExclusive: Long
    )

    /** Half-open end of an overlay, honouring its range convention. */
    internal fun endExclusive(overlay: TextOverlay): Long = when {
        overlay.rangeEndExclusive -> overlay.endMs
        overlay.endMs == Long.MAX_VALUE -> Long.MAX_VALUE
        else -> overlay.endMs + 1L
    }

    private const val WORD_MERGE_GAP_MS = 1200L
    private const val WORD_MERGE_MAX_CHARS = 84
    private const val WORD_MERGE_MAX_SPAN_MS = 6000L
    private const val WORD_MODE_MIN_SINGLE_TOKEN_RATIO = 0.8

    private fun tokenCount(text: String): Int =
        text.trim().split(Regex("\\s+")).count { it.isNotEmpty() }

    /**
     * Groups a caption lane's overlays into translation units:
     *
     *  - Karaoke tracks: overlays sharing a `karaokePhraseGroupId` are
     *    slices of ONE phrase (each repeats the full phrase text), so they
     *    collapse into a single group spanning the whole phrase window.
     *  - Word-timed tracks (>= 80% single-token overlays): consecutive
     *    words merge into phrase-sized groups — translating word-by-word
     *    would produce nonsense. Merging stops at a > [WORD_MERGE_GAP_MS]
     *    pause, a sentence end, or the char/span caps, so dense speech
     *    cannot collapse into one giant caption.
     *  - Phrase tracks: one overlay = one group, timings untouched.
     *
     * Blank or non-positive-window overlays are dropped. Input order does
     * not matter; output is sorted by start time and deterministic.
     */
    fun buildGroups(overlays: List<TextOverlay>): List<TranslationGroup> {
        val valid = overlays
            .filter { it.text.isNotBlank() && endExclusive(it) > it.startMs }
            .sortedWith(compareBy({ it.startMs }, { endExclusive(it) }, { it.id }))
        if (valid.isEmpty()) return emptyList()

        val groups = ArrayList<TranslationGroup>()

        // 1. Karaoke phrase groups claim their members first (a one-word
        //    karaoke phrase must not be mistaken for word-mode input).
        val karaoke = valid.filter { it.karaokePhraseGroupId != null }
        karaoke.groupBy { it.karaokePhraseGroupId!! }.values.forEach { members ->
            val ordered = members.sortedWith(
                compareBy({ it.startMs }, { endExclusive(it) }, { it.id })
            )
            groups += TranslationGroup(
                template = ordered.first(),
                // Members repeat the full phrase; if they ever disagree,
                // the longest text is the most complete copy.
                sourceText = ordered.maxByOrNull { it.text.length }!!.text.trim(),
                startMs = ordered.minOf { it.startMs },
                endMsExclusive = ordered.maxOf { endExclusive(it) }
            )
        }

        val rest = valid.filter { it.karaokePhraseGroupId == null }
        if (rest.isNotEmpty()) {
            val singleTokenRatio =
                rest.count { tokenCount(it.text) == 1 }.toFloat() / rest.size
            if (singleTokenRatio >= WORD_MODE_MIN_SINGLE_TOKEN_RATIO) {
                groups += mergeWordGroups(rest)
            } else {
                rest.forEach { overlay ->
                    groups += TranslationGroup(
                        template = overlay,
                        sourceText = overlay.text.trim(),
                        startMs = overlay.startMs,
                        endMsExclusive = endExclusive(overlay)
                    )
                }
            }
        }

        return groups.sortedWith(compareBy({ it.startMs }, { it.endMsExclusive }))
    }

    private fun mergeWordGroups(words: List<TextOverlay>): List<TranslationGroup> {
        val groups = ArrayList<TranslationGroup>()
        var current = ArrayList<TextOverlay>()

        fun flush() {
            if (current.isEmpty()) return
            groups += TranslationGroup(
                template = current.first(),
                sourceText = current.joinToString(" ") { it.text.trim() },
                startMs = current.first().startMs,
                endMsExclusive = endExclusive(current.last())
            )
            current = ArrayList()
        }

        for (word in words) {
            val prev = current.lastOrNull()
            if (prev != null) {
                val gap = word.startMs - endExclusive(prev)
                val joinedLength = current.sumOf { it.text.trim().length } +
                    (current.size) + word.text.trim().length // spaces between tokens
                val span = endExclusive(word) - current.first().startMs
                val lastChar = prev.text.trim().lastOrNull()
                val sentenceEnded = lastChar == '.' || lastChar == '?' || lastChar == '!'
                if (gap > WORD_MERGE_GAP_MS || joinedLength > WORD_MERGE_MAX_CHARS ||
                    span > WORD_MERGE_MAX_SPAN_MS || sentenceEnded
                ) {
                    flush()
                }
            }
            current += word
        }
        flush()
        return groups
    }

    /**
     * Builds the translated overlay for [group], or null when the
     * translation failed / came back blank (the caller counts it as a
     * failed segment and keeps the rest). The overlay is a copy of the
     * group's template — style, position and size carry over verbatim —
     * with identity, text and window replaced and every word-alignment /
     * phrase-linkage field cleared: word timing cannot map across
     * languages, so the translated lane reuses phrase-level timing only.
     * The input overlays are never mutated.
     */
    fun mapGroup(group: TranslationGroup, translatedText: String?, target: String): TextOverlay? {
        val text = translatedText?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return group.template.copy(
            id = UUID.randomUUID().toString(),
            presetId = TRANSLATED_PRESET_ID,
            text = text,
            startMs = group.startMs,
            endMs = group.endMsExclusive,
            rangeEndExclusive = true,
            highlightStartUtf16 = null,
            highlightEndUtf16 = null,
            highlightSourceFingerprint = null,
            karaokePhraseGroupId = null,
            animationWindowStartMs = null,
            animationWindowEndMs = null,
            projectTextLayerId = null,
            captionLanguage = target
        )
    }
}
