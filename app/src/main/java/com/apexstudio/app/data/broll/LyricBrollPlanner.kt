package com.apexstudio.app.data.broll

import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.domain.model.SpeedCurveMath

/** One timed lyric / caption line with its project timeline range. */
data class LyricBrollLine(
    val index: Int,
    val text: String,
    val startMs: Long,
    val endMs: Long
) {
    val durationMs: Long get() = (endMs - startMs).coerceAtLeast(1L)
}

/** A mood/theme keyword group: Urdu, Roman Urdu and English keywords → English stock query. */
data class LyricBrollMood(
    val id: String,
    val label: String,
    val query: String,
    val keywords: List<String>
)

data class LyricMoodMatch(
    val moodId: String?,
    val moodLabel: String?,
    val matchedKeywords: List<String>,
    val suggestedQuery: String
) {
    val hasMood: Boolean get() = moodId != null
}

/**
 * Pure lyric-aware B-Roll planner.
 *
 * Detects mood/theme keywords in a lyric line (Urdu script, Roman Urdu and
 * English) and maps them to a simple English free-stock search query. The
 * query is only a suggestion: the user can edit it before searching. Queries
 * include words recognised by the existing [com.apexstudio.app.data.stock.StockMediaApi]
 * video categories so the existing #673 free stock system returns real clips.
 */
object LyricBrollPlanner {
    val MOODS: List<LyricBrollMood> = listOf(
        LyricBrollMood(
            "lonely_night", "Lonely night", "night city",
            listOf("tanhai", "tanhayi", "tanha", "akela", "akeli", "alone", "lonely", "raat", "raatein", "night", "تنہائی", "تناہی", "اکیلا", "اکیلی", "رات", "راتیں")
        ),
        LyricBrollMood(
            "rain", "Rain", "rain river",
            listOf("barish", "baarish", "barsaat", "rain", "raining", "monsoon", "بارش", "برسات")
        ),
        LyricBrollMood(
            "love", "Love", "love people",
            listOf("mohabbat", "muhabbat", "ishq", "pyaar", "pyar", "love", "dil", "محبت", "عشق", "پیار", "دل")
        ),
        LyricBrollMood(
            "heartbreak", "Heartbreak", "sad sunset",
            listOf("dard", "judai", "judaai", "firaq", "breakup", "heartbreak", "sad", "aansu", "ansu", "rona", "درد", "جدائی", "فراق", "آنکھ", "آنسو", "رونا")
        ),
        LyricBrollMood(
            "happiness", "Happiness", "happy people",
            listOf("khushi", "khush", "happy", "smile", "hansi", "khushi", "خوشی", "خوش", "ہنسی", "مسکراہٹ")
        ),
        LyricBrollMood(
            "journey", "Journey", "travel mountains",
            listOf("safar", "safarnama", "raasta", "rasta", "road", "journey", "travel", "safar", "سفر", "راستہ", "سفر")
        ),
        LyricBrollMood(
            "moon", "Moon", "moon sunset",
            listOf("chaand", "chand", "moon", "chandni", "چاند", "چاندنی")
        ),
        LyricBrollMood(
            "sea", "Sea", "ocean beach",
            listOf("samandar", "samundar", "sea", "ocean", "lehar", "beach", "سمندر", "لہر")
        ),
        LyricBrollMood(
            "flowers", "Flowers", "flowers forest",
            listOf("phool", "phul", "flower", "flowers", "gul", "rose", "پھول", "گل", "گلاب")
        ),
        LyricBrollMood(
            "city", "City", "city night",
            listOf("shehar", "shahar", "city", "street", "bazaar", "شہر", "بازار", "گلی")
        ),
        LyricBrollMood(
            "memories", "Memories", "village people",
            listOf("yaadein", "yaad", "yadein", "memory", "memories", "nostalgia", "یادیں", "یاد")
        ),
        LyricBrollMood(
            "dreams", "Dreams", "sky sunset",
            listOf("khwab", "khwaab", "sapna", "dream", "dreams", "خواب", "سپنا")
        ),
        LyricBrollMood(
            "friends", "Friends", "friends people",
            listOf("dost", "dosti", "friends", "friend", "دوست", "دوستی")
        ),
        LyricBrollMood(
            "mother", "Mother", "mother people",
            listOf("maa", "ma", "mother", "ammi", "ماں", "امی")
        ),
        LyricBrollMood(
            "homeland", "Homeland", "village forest",
            listOf("watan", "desh", "hometown", "village", "وطن", "دیس", "گاؤں")
        ),
        LyricBrollMood(
            "life", "Life", "sunrise sunset",
            listOf("zindagi", "zindgi", "life", "sunrise", "زندگی")
        )
    )

    private fun latinTokens(text: String): Set<String> =
        text.lowercase()
            .split(Regex("[^a-z0-9]+"))
            .filter { it.isNotBlank() }
            .map { token -> if (token.length > 4 && token.endsWith("s")) token.dropLast(1) else token }
            .toSet()

    /** Detects all mood keywords in [line] and suggests an English stock query. */
    fun detectMood(line: String): LyricMoodMatch {
        val raw = line.trim()
        if (raw.isBlank()) return LyricMoodMatch(null, null, emptyList(), "")
        val lower = raw.lowercase()
        val tokens = latinTokens(raw)
        val matches = ArrayList<Pair<LyricBrollMood, List<String>>>()
        for (mood in MOODS) {
            val found = mood.keywords.filter { keyword ->
                val k = keyword.lowercase()
                if (k.any { it.code > 127 }) lower.contains(k)
                else {
                    val stem = if (k.length > 4 && k.endsWith("s")) k.dropLast(1) else k
                    stem in tokens || lower.contains(" $k ") || lower.startsWith("$k ") || lower.endsWith(" $k")
                }
            }.distinct()
            if (found.isNotEmpty()) matches += mood to found
        }
        if (matches.isEmpty()) return LyricMoodMatch(null, null, emptyList(), "")
        val primary = matches.first()
        val queryParts = linkedSetOf<String>()
        matches.take(2).forEach { (mood, _) ->
            mood.query.split(' ').forEach { queryParts += it }
        }
        return LyricMoodMatch(
            moodId = primary.first.id,
            moodLabel = primary.first.label,
            matchedKeywords = matches.flatMap { it.second }.distinct(),
            suggestedQuery = queryParts.joinToString(" ").ifBlank { primary.first.query }
        )
    }

    /**
     * Collects timed lyric/caption lines from the project's existing caption
     * overlays (the same data the caption engine writes), mapped to project time.
     */
    fun extractLyricLines(clips: List<MediaClip>): List<LyricBrollLine> {
        data class Row(val clipStartMs: Long, val localStartMs: Long, val text: String, val projectStartMs: Long, val projectEndMs: Long)
        val rows = ArrayList<Row>()
        for (clip in clips) {
            val clipDurationMs = clip.effectiveDurationMs().coerceAtLeast(0L)
            if (clipDurationMs <= 0L) continue
            val clipStartMs = if (clip.isOverlayLayerClip) {
                clip.timelineOffsetMs.coerceAtLeast(0L)
            } else {
                SpeedCurveMath.timelineStartMsForClip(clips, clip).coerceAtLeast(0L)
            }
            for (overlay in clip.textOverlays) {
                val text = overlay.text.trim()
                if (text.isBlank()) continue
                if (overlay.presetId != "caption_auto" && overlay.presetId != "caption_translated") continue
                val localStart = overlay.startMs.coerceIn(0L, clipDurationMs)
                val localEnd = if (overlay.endMs == Long.MAX_VALUE) clipDurationMs else overlay.endMs.coerceIn(localStart, clipDurationMs)
                if (localEnd <= localStart) continue
                rows += Row(clipStartMs, localStart, text, clipStartMs + localStart, clipStartMs + localEnd)
            }
        }
        return rows.sortedWith(compareBy<Row> { it.projectStartMs }.thenBy { it.clipStartMs }.thenBy { it.localStartMs })
            .mapIndexed { index, row ->
                LyricBrollLine(index = index, text = row.text, startMs = row.projectStartMs, endMs = row.projectEndMs)
            }
    }
}
