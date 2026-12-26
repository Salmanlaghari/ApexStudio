package com.apexstudio.app.data.script

import com.apexstudio.app.data.stock.StockItem
import com.apexstudio.app.domain.model.AudioTrack
import com.apexstudio.app.domain.model.CaptionWord
import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.domain.model.TextOverlay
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

data class ScriptSubtitleStyle(
    val fontFamily: String = "sans",
    val textColorArgb: Long = 0xFFFFFFFFL,
    val highlightColorArgb: Long = 0xFF00E5FFL,
    /** Normalized vertical anchor inside the video frame (0.15 = top .. 0.88 = bottom). */
    val verticalPositionY: Float = 0.78f,
    val animationType: String = "POP_SPRING",
    val sizeScale: Float = 1.0f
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
 * [MediaClip], [AudioTrack], and [TextOverlay.captionWords] models so preview
 * and export run through the exact same pipeline.
 */
object ScriptToVideoEngine {

    const val MIN_SCENE_DURATION_MS = 2_500L
    const val MAX_SCENE_DURATION_MS = 15_000L
    private const val DEFAULT_WORDS_PER_SECOND = 2.6

    private val KEYWORD_RULES: List<Pair<List<String>, String>> = listOf(
        listOf("waterfall", "falls", "cascade") to "waterfall",
        listOf("beach", "ocean", "sea", "wave", "waves", "coast", "island") to "beach",
        listOf("city", "urban", "street", "building", "traffic", "skyscraper", "night") to "city",
        listOf("mountain", "peak", "hill", "snow", "valley", "alps") to "mountains",
        listOf("sunset", "sunrise", "golden", "dusk", "dawn", "sky", "clouds") to "sunset",
        listOf("forest", "tree", "trees", "jungle", "wood", "woods", "leaf", "leaves") to "forest",
        listOf("river", "lake", "stream", "water", "rain") to "river",
        listOf("animal", "animals", "bird", "birds", "dog", "cat", "lion", "wildlife", "bee") to "animals",
        listOf("food", "cook", "cooking", "eat", "meal", "coffee", "kitchen") to "food"
    )

    /** Picks a stock-video search keyword matching [sceneText] (falls back to "nature"). */
    fun extractSceneKeyword(sceneText: String): String {
        val tokens = sceneText.lowercase().split(Regex("[^a-z0-9]+")).filter { it.isNotBlank() }.toSet()
        for ((words, category) in KEYWORD_RULES) {
            if (words.any { it in tokens }) return category
        }
        return "nature"
    }

    /** Estimates spoken duration for [text] clamped to [MIN_SCENE_DURATION_MS..MAX_SCENE_DURATION_MS]. */
    fun estimateDurationMs(text: String, wordsPerSecond: Double = DEFAULT_WORDS_PER_SECOND): Long {
        val words = text.trim().split(Regex("\\s+")).count { it.isNotBlank() }
        if (words <= 0) return MIN_SCENE_DURATION_MS
        val rawMs = ((words / wordsPerSecond.coerceAtLeast(1.0)) * 1000.0).roundToLong()
        return rawMs.coerceIn(MIN_SCENE_DURATION_MS, MAX_SCENE_DURATION_MS)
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
        resolution: ScriptResolution
    ): ScriptCompositionBuild {
        val clips = mutableListOf<MediaClip>()
        val audioTracks = mutableListOf<AudioTrack>()
        var cursorMs = 0L
        val safeY = subtitleStyle.verticalPositionY.coerceIn(0.15f, 0.88f)

        scenes.forEachIndexed { idx, scene ->
            val clipPath = scene.downloadedClipPath
                ?: error("Scene ${idx + 1} (${scene.text}) has no downloaded clip path — it cannot be composed into the video.")
            val durMs = maxOf(
                scene.voiceoverDurationMs,
                scene.estimatedDurationMs,
                MIN_SCENE_DURATION_MS
            )
            val clipId = UUID.randomUUID().toString()
            val captionWords = buildCaptionWords(scene.text, 0L, durMs)
            val overlay = TextOverlay(
                id = "s2v_cap_${idx}_${clipId.take(6)}",
                text = scene.text,
                x = 0.5f,
                y = safeY,
                sizeScale = subtitleStyle.sizeScale.coerceIn(0.6f, 2.0f),
                colorArgb = subtitleStyle.textColorArgb,
                bgArgb = 0x88000000L,
                strokeColorArgb = 0xFF000000L,
                fontFamily = subtitleStyle.fontFamily,
                isBold = true,
                presetId = "caption_script",
                startMs = 0L,
                endMs = durMs,
                animationType = subtitleStyle.animationType,
                animationDurationMs = 350L,
                highlightColorArgb = subtitleStyle.highlightColorArgb,
                captionStyleId = "script_word_highlight",
                staggerMode = "WORD",
                captionWords = captionWords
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
                    textOverlays = listOf(overlay)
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
