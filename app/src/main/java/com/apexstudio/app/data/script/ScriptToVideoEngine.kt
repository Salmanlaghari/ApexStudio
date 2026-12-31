package com.apexstudio.app.data.script

import com.apexstudio.app.data.captions.CaptionStyles
import com.apexstudio.app.data.stock.StockItem
import com.apexstudio.app.domain.model.GpuFilterConfig
import com.apexstudio.app.domain.model.AudioTrack
import com.apexstudio.app.domain.model.CaptionWord
import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.domain.model.TextOverlay
import com.apexstudio.app.domain.model.TextOverlayKaraoke
import com.apexstudio.app.domain.model.VideoFitMode
import java.util.UUID
import kotlin.math.roundToLong

enum class ScriptAspectRatio(val label: String, val ratio: Float) {
    LANDSCAPE_16_9("16:9", 16f / 9f),
    PORTRAIT_9_16("9:16", 9f / 16f)
}

enum class ScriptResolution(val value: String, val label: String) {
    HD_1080P("1080P", "1080p"),
    UHD_4K("4K", "4K")
}

enum class ScriptDurationOption(val label: String, val durationMs: Long) {
    SECONDS_15("15 sec", 15_000L),
    SECONDS_30("30 sec", 30_000L),
    SECONDS_60("60 sec", 60_000L),
    SECONDS_90("90 sec", 90_000L)
}

data class ScriptSubtitleStyle(
    val fontFamily: String = "sans",
    val textColorArgb: Long = 0xFFFFFFFFL,
    val highlightColorArgb: Long = 0xFF00E5FFL,
    /** Normalized vertical anchor inside the video frame (0.15 = top .. 0.88 = bottom). */
    val verticalPositionY: Float = 0.78f,
    val animationType: String = "POP_SPRING",
    val sizeScale: Float = 1.0f,
    /** Null until a caption template is explicitly chosen by the user. */
    val captionStyleId: String? = null,
    val customColorsEnabled: Boolean = false,
    val customPositionEnabled: Boolean = false
)

data class ScriptScene(
    val id: String,
    val index: Int,
    val text: String,
    val keyword: String,
    val estimatedDurationMs: Long,
    val matchedClip: StockItem? = null,
    val candidates: List<StockItem> = emptyList(),
    val downloadedClipPath: String? = null,
    val voiceoverPath: String? = null,
    val voiceoverDurationMs: Long = 0L
)

data class ScriptCompositionBuild(
    val clips: List<MediaClip>,
    val audioTracks: List<AudioTrack>,
    val totalDurationMs: Long,
    val aspectRatio: Float,
    val exportAspectLabel: String,
    val resolution: String
)

/**
 * Pure, deterministic Script-to-Video engine. Reuses ApexStudio's real
 * [MediaClip], [AudioTrack], and [TextOverlay] models so preview and export
 * run through the exact same pipeline.
 */
object ScriptToVideoEngine {

    const val MIN_SCENE_DURATION_MS = 2_500L
    const val MAX_SCENE_DURATION_MS = 15_000L
    private const val DEFAULT_WORDS_PER_SECOND = 2.6

    private val KEYWORD_RULES: List<Pair<List<String>, String>> = listOf(
        listOf("waterfall", "falls", "cascade") to "waterfall",
        listOf("beach", "ocean", "sea", "wave", "waves", "coast", "island", "shore", "tide") to "beach",
        listOf("city", "urban", "street", "building", "traffic", "skyscraper", "night") to "city",
        listOf("mountain", "peak", "hill", "snow", "valley", "alps") to "mountains",
        listOf("sunset", "sunrise", "golden", "dusk", "dawn", "sky", "clouds") to "sunset",
        listOf("forest", "tree", "trees", "jungle", "wood", "woods", "leaf", "leaves") to "forest",
        listOf("river", "lake", "stream", "water", "rain") to "river",
        listOf("animal", "animals", "bird", "birds", "dog", "cat", "lion", "wildlife", "bee") to "animals",
        listOf("food", "cook", "cooking", "eat", "meal", "coffee", "kitchen") to "food",
        listOf("space", "galaxy", "star", "stars", "planet", "planets", "moon", "rocket", "astronaut") to "space",
        listOf("car", "cars", "road", "roads", "drive", "driving", "vehicle") to "car",
        listOf("flower", "flowers", "bloom", "garden", "rose", "roses") to "flowers",
        listOf("storm", "lightning", "winter", "fog", "wind") to "weather",
        listOf("music", "song", "songs", "dance", "dancing", "concert", "guitar", "piano") to "music",
        listOf("sport", "sports", "football", "soccer", "cricket", "basketball", "running", "fitness", "gym") to "sports",
        listOf("business", "office", "money", "finance", "meeting", "worker", "team") to "business",
        listOf("travel", "journey", "trip", "adventure", "tour", "tourist") to "travel",
        listOf("technology", "computer", "laptop", "phone", "robot", "digital") to "technology",
        listOf("child", "children", "kids", "family", "baby", "school", "student") to "people",
        listOf("smile", "happy", "friends", "couple", "wedding", "person") to "people"
    )

    /** Expanded title words that count as a real match for one scene keyword/token. */
    private val TOPIC_SYNONYMS: Map<String, Set<String>> = buildMap<String, MutableSet<String>> {
        KEYWORD_RULES.forEach { (words, category) ->
            val group = (words + category).toSet()
            group.forEach { token -> getOrPut(token) { mutableSetOf() }.addAll(group) }
        }
    }

    private val STOP_WORDS: Set<String> = setOf(
        "the", "and", "for", "are", "but", "not", "you", "all", "any", "can", "had", "her",
        "was", "one", "our", "out", "has", "his", "how", "its", "may", "new", "now", "old",
        "see", "two", "way", "who", "did", "get", "got", "let", "put", "say", "she", "too",
        "use", "with", "from", "this", "that", "these", "those", "there", "here", "then",
        "than", "them", "they", "their", "your", "yours", "about", "above", "under", "over",
        "into", "onto", "after", "before", "between", "through", "during", "while", "where",
        "when", "what", "which", "whom", "why", "also", "just", "will", "been", "being",
        "have", "does", "doing", "done", "very", "much", "many", "some", "every", "each",
        "other", "another", "more", "most", "first", "last", "like", "only", "own", "same",
        "such", "both", "few", "least", "video", "videos", "footage", "clip", "clips",
        "scene", "scenes", "stock", "free", "watch", "today", "world", "life", "time",
        "story", "thing", "things", "make", "made", "people", "welcome", "hello", "documentary"
    )

    private fun rawTokens(text: String): List<String> =
        text.lowercase().split(Regex("[^a-z0-9]+")).filter { it.isNotBlank() }

    private fun normalizeToken(token: String): String =
        if (token.length > 3 && token.endsWith("s") && !token.endsWith("ss")) {
            token.dropLast(1)
        } else token

    private fun contentTokens(text: String): List<String> =
        rawTokens(text)
            .filter { it.length >= 3 && it !in STOP_WORDS }
            .distinct()

    private fun knownKeyword(sceneText: String): String? {
        val tokens = rawTokens(sceneText).map(::normalizeToken).toSet()
        for ((words, category) in KEYWORD_RULES) {
            if (words.any { normalizeToken(it) in tokens }) return category
        }
        return null
    }

    /** Picks a stock-video search keyword matching [sceneText]. Never invents "nature" for unrelated text. */
    fun extractSceneKeyword(sceneText: String): String {
        knownKeyword(sceneText)?.let { return it }
        return contentTokens(sceneText).firstOrNull() ?: ""
    }

    /**
     * Builds a free-stock search query from the scene text itself. A known
     * topic drives the Wikimedia category; otherwise the scene's own content
     * words are used so results stay tied to the script.
     */
    fun stockSearchQuery(sceneText: String): String {
        knownKeyword(sceneText)?.let { return it }
        val terms = contentTokens(sceneText).take(4)
        return if (terms.isNotEmpty()) terms.joinToString(" ") else sceneText.trim().take(60)
    }

    private fun titleHasToken(titleTokens: Set<String>, token: String): Boolean =
        token in titleTokens || (token.length >= 4 && titleTokens.any { it.length >= 4 && (it.contains(token) || token.contains(it)) })

    /** Relevance score of a stock clip title for [sceneText]. Zero = unrelated. */
    fun relevanceScore(sceneText: String, clipTitle: String): Int {
        val content = contentTokens(sceneText)
        if (content.isEmpty()) return 0
        val titleTokens = rawTokens(clipTitle).map(::normalizeToken).toSet()
        if (titleTokens.isEmpty()) return 0
        var score = 0
        for (token in content) {
            val norm = normalizeToken(token)
            if (titleHasToken(titleTokens, norm)) {
                score += 5
                continue
            }
            val synonyms = TOPIC_SYNONYMS[token] ?: TOPIC_SYNONYMS[norm].orEmpty()
            if (synonyms.any { syn ->
                    val normalizedSyn = normalizeToken(syn)
                    normalizedSyn != norm && titleHasToken(titleTokens, normalizedSyn)
                }
            ) {
                score += 2
            }
        }
        return score
    }

    /** True only when [clipTitle] genuinely matches the scene's words/topic. */
    fun matchesScene(sceneText: String, clipTitle: String): Boolean =
        relevanceScore(sceneText, clipTitle) > 0

    /**
     * Ranks free stock videos by real relevance to the scene text. Unrelated
     * clips are rejected (never returned as a random fallback).
     */
    fun rankStockMatches(
        sceneText: String,
        items: List<StockItem>,
        limit: Int = 12,
        excludedIds: Set<String> = emptySet()
    ): List<StockItem> {
        if (contentTokens(sceneText).isEmpty() || limit <= 0) return emptyList()
        return items.withIndex()
            .asSequence()
            .filter { (_, item) -> item.isVideo && item.id !in excludedIds && item.downloadUrl.isNotBlank() }
            .mapNotNull { (index, item) ->
                val score = relevanceScore(sceneText, item.title)
                if (score > 0) Triple(item, score, index) else null
            }
            .sortedWith(
                compareByDescending<Triple<StockItem, Int, Int>> { it.second }
                    .thenBy { it.third }
            )
            .map { it.first }
            .distinctBy { it.id }
            .take(limit)
            .toList()
    }

    /** Estimates spoken duration for [text] clamped to [MIN_SCENE_DURATION_MS..MAX_SCENE_DURATION_MS]. */
    fun estimateDurationMs(text: String, wordsPerSecond: Double = DEFAULT_WORDS_PER_SECOND): Long {
        val words = text.trim().split(Regex("\\s+")).count { it.isNotBlank() }
        if (words <= 0) return MIN_SCENE_DURATION_MS
        val rawMs = ((words / wordsPerSecond.coerceAtLeast(1.0)) * 1000.0).roundToLong()
        return rawMs.coerceIn(MIN_SCENE_DURATION_MS, MAX_SCENE_DURATION_MS)
    }

    /**
     * Allocates a requested total duration across scenes without cutting off
     * estimated narration or an already-generated voice track. Any extra time
     * is distributed by word count, so scene estimates sum to the target when
     * that target is feasible.
     */
    fun distributeSceneDurations(
        scenes: List<ScriptScene>,
        targetDurationMs: Long
    ): List<ScriptScene> {
        if (scenes.isEmpty() || targetDurationMs <= 0L) return scenes
        val minimums = scenes.map { scene ->
            maxOf(MIN_SCENE_DURATION_MS, scene.estimatedDurationMs, scene.voiceoverDurationMs)
        }
        val minimumTotal = minimums.sum()
        var remaining = maxOf(targetDurationMs, minimumTotal) - minimumTotal
        var remainingWeight = scenes.sumOf { scene ->
            scene.text.trim().split(Regex("\\s+")).count { it.isNotBlank() }.coerceAtLeast(1)
        }
        return scenes.mapIndexed { index, scene ->
            val weight = scene.text.trim().split(Regex("\\s+")).count { it.isNotBlank() }.coerceAtLeast(1)
            val extra = if (index == scenes.lastIndex) {
                remaining
            } else {
                ((remaining.toDouble() * weight) / remainingWeight).toLong().coerceIn(0L, remaining)
            }
            remaining -= extra
            remainingWeight -= weight
            scene.copy(estimatedDurationMs = minimums[index] + extra)
        }
    }

    /**
     * Splits a pasted script into editable scenes on paragraph/sentence
     * boundaries, keeping each scene readable and balanced for narration.
     */
    fun splitScriptIntoScenes(script: String): List<ScriptScene> {
        val normalized = script.replace("\r\n", "\n").trim()
        if (normalized.isEmpty()) return emptyList()

        val rawSentences = normalized
            .split(Regex("\\n+"))
            .flatMap { para ->
                para.trim()
                    .split(Regex("(?<=[.!?।])\\s+"))
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
            }

        // Merge ultra-short fragments (< 3 words) with the next sentence when possible.
        val merged = mutableListOf<String>()
        var buffer = ""
        for (sentence in rawSentences) {
            val candidate = if (buffer.isEmpty()) sentence else "$buffer $sentence"
            val wordCount = candidate.split(Regex("\\s+")).count { it.isNotBlank() }
            if (wordCount < 3) {
                buffer = candidate
            } else {
                merged.add(candidate)
                buffer = ""
            }
        }
        if (buffer.isNotEmpty()) {
            if (merged.isNotEmpty()) {
                merged[merged.lastIndex] = "${merged.last()} $buffer"
            } else {
                merged.add(buffer)
            }
        }

        return merged.mapIndexed { idx, line ->
            ScriptScene(
                id = "scene_${idx + 1}_${UUID.randomUUID().toString().take(8)}",
                index = idx,
                text = line,
                keyword = extractSceneKeyword(line),
                estimatedDurationMs = estimateDurationMs(line)
            )
        }
    }

    /**
     * Builds proportional word-level karaoke timings spanning `[startMs, startMs + durationMs]`.
     * Longer words receive slightly more screen time for natural reading rhythm.
     */
    fun buildCaptionWords(text: String, startMs: Long, durationMs: Long): List<CaptionWord> {
        val words = text.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        if (words.isEmpty() || durationMs <= 0L) return emptyList()
        val weights = words.map { it.length.coerceAtLeast(2).toDouble() }
        val totalWeight = weights.sum()
        var cursor = startMs
        return words.mapIndexed { idx, word ->
            val wordEnd = if (idx == words.lastIndex) {
                startMs + durationMs
            } else {
                val slice = (durationMs * (weights[idx] / totalWeight)).roundToLong().coerceAtLeast(1L)
                (cursor + slice).coerceAtMost(startMs + durationMs)
            }
            val item = CaptionWord(word = word, startMs = cursor, endMs = wordEnd.coerceAtLeast(cursor))
            cursor = item.endMs
            item
        }
    }

    /**
     * Builds real word-level subtitle overlays for one scene. Each spoken word
     * gets its own timed overlay on the same phrase with a verified highlight
     * range, using the existing karaoke caption renderer shared by the live
     * preview and MP4 export.
     */
    fun buildWordCaptionOverlays(
        text: String,
        startMs: Long,
        durationMs: Long,
        style: ScriptSubtitleStyle,
        idPrefix: String
    ): List<TextOverlay> {
        val phrase = text.trim()
        if (phrase.isEmpty() || durationMs <= 0L) return emptyList()
        val words = buildCaptionWords(phrase, startMs, durationMs)
        val matches = Regex("\\S+").findAll(phrase).toList()
        if (words.isEmpty() || words.size != matches.size) return emptyList()

        val fingerprint = TextOverlayKaraoke.fingerprint(phrase)
        val groupId = "s2v_phrase_$idPrefix"
        val safeY = style.verticalPositionY.coerceIn(0.15f, 0.88f)
        return words.mapIndexedNotNull { idx, word ->
            val range = matches[idx].range
            val endExclusive = word.endMs
            if (endExclusive <= word.startMs) return@mapIndexedNotNull null
            val overlay = TextOverlay(
                id = "s2v_cap_${idPrefix}_$idx",
                text = phrase,
                x = 0.5f,
                y = safeY,
                sizeScale = style.sizeScale.coerceIn(0.6f, 2.0f),
                colorArgb = style.textColorArgb,
                bgArgb = 0x88000000L,
                strokeColorArgb = 0xFF000000L,
                fontFamily = style.fontFamily,
                isBold = true,
                presetId = "caption_script",
                // Inclusive end matches the existing word-caption convention:
                // adjacent slices cover [word.startMs, word.endMs) with no overlap.
                startMs = maxOf(startMs, word.startMs),
                endMs = (endExclusive - 1L).coerceAtLeast(word.startMs),
                animationType = style.animationType,
                animationDurationMs = 350L,
                highlightStartUtf16 = range.first,
                highlightEndUtf16 = range.last + 1,
                highlightSourceFingerprint = fingerprint,
                highlightColorArgb = style.highlightColorArgb,
                captionStyleId = CaptionStyles.KARAOKE_FILL_ID,
                staggerMode = "WHOLE",
                karaokePhraseGroupId = groupId
            )
            val template = style.captionStyleId?.let { CaptionStyles.find(it) }
            template?.applyTo(overlay)?.copy(
                fontFamily = style.fontFamily,
                colorArgb = if (style.customColorsEnabled) style.textColorArgb else template.textColorArgb,
                highlightColorArgb = if (style.customColorsEnabled) style.highlightColorArgb else template.highlightColorArgb,
                y = if (style.customPositionEnabled) safeY else template.positionY,
                animationType = style.animationType
            ) ?: overlay
        }
    }

    /** Replaces the stock clip on one scene cleanly and clears any stale local download path. */
    fun replaceSceneClip(
        scenes: List<ScriptScene>,
        sceneId: String,
        replacement: StockItem
    ): List<ScriptScene> = scenes.map { scene ->
        if (scene.id == sceneId) {
            scene.copy(matchedClip = replacement, downloadedClipPath = null)
        } else {
            scene
        }
    }

    /**
     * Assembles the final main-track video clips, A2 narrator audio tracks,
     * and word-level karaoke [TextOverlay]s for the shared preview/export pipeline.
     */
    fun buildComposition(
        scenes: List<ScriptScene>,
        subtitleStyle: ScriptSubtitleStyle,
        aspectRatio: ScriptAspectRatio,
        resolution: ScriptResolution,
        targetDurationMs: Long? = null,
        filterConfig: GpuFilterConfig = GpuFilterConfig()
    ): ScriptCompositionBuild {
        val clips = mutableListOf<MediaClip>()
        val audioTracks = mutableListOf<AudioTrack>()
        var cursorMs = 0L
        val timedScenes = targetDurationMs?.let { distributeSceneDurations(scenes, it) } ?: scenes

        timedScenes.forEachIndexed { idx, scene ->
            val clipPath = scene.downloadedClipPath
                ?: error("Scene ${idx + 1} (${scene.text}) has no downloaded clip path — it cannot be composed into the video.")
            val durMs = maxOf(
                scene.voiceoverDurationMs,
                scene.estimatedDurationMs,
                MIN_SCENE_DURATION_MS
            )
            val clipId = UUID.randomUUID().toString()
            val captionOverlays = buildWordCaptionOverlays(
                text = scene.text,
                startMs = 0L,
                durationMs = durMs,
                style = subtitleStyle,
                idPrefix = "${idx}_${clipId.take(6)}"
            )
            clips.add(
                MediaClip(
                    id = clipId,
                    name = "Scene ${idx + 1}: ${scene.matchedClip?.title?.removePrefix("File:")?.substringBeforeLast('.').orEmpty().ifBlank { scene.keyword }}",
                    uri = clipPath,
                    durationMs = durMs,
                    trimStartMs = 0L,
                    trimEndMs = durMs,
                    trackIndex = 0,
                    type = if (scene.matchedClip?.isVideo == false) ClipType.IMAGE else ClipType.VIDEO,
                    timelineOffsetMs = cursorMs,
                    videoFitMode = VideoFitMode.COVER,
                    textOverlays = captionOverlays,
                    gpuFilterConfig = filterConfig
                )
            )
            val voPath = scene.voiceoverPath
            if (!voPath.isNullOrBlank()) {
                val voDur = scene.voiceoverDurationMs.coerceAtLeast(1L).coerceAtMost(durMs)
                audioTracks.add(
                    AudioTrack(
                        id = "s2v_vo_${idx}_${clipId.take(6)}",
                        name = "Narrator · Scene ${idx + 1}",
                        uri = voPath,
                        volume = 1.0f,
                        trimStartMs = 0L,
                        trimEndMs = voDur,
                        startTimeMs = cursorMs,
                        sourceDurationMs = voDur,
                        kind = AudioTrack.Kind.SFX
                    )
                )
            }
            cursorMs += durMs
        }

        return ScriptCompositionBuild(
            clips = clips,
            audioTracks = audioTracks,
            totalDurationMs = cursorMs,
            aspectRatio = aspectRatio.ratio,
            exportAspectLabel = aspectRatio.label,
            resolution = resolution.value
        )
    }
}
