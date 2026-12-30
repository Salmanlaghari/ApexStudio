package com.apexstudio.app.data.script

import com.apexstudio.app.data.captions.CaptionStyles
import com.apexstudio.app.data.stock.StockItem
import com.apexstudio.app.data.text.CaptionRtl
import com.apexstudio.app.data.text.RomanUrduTransliterator
import com.apexstudio.app.domain.model.AudioTrack
import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.domain.model.TextOverlay
import com.apexstudio.app.domain.model.TextOverlayKaraoke
import com.apexstudio.app.domain.model.WatermarkSettings
import java.util.UUID

data class SadSongBuildResult(
    val clips: List<MediaClip>,
    val audioTracks: List<AudioTrack>,
    val totalDurationMs: Long,
    val aspectRatio: Float,
    val exportAspectLabel: String,
    val resolution: String,
    val suggestedTitle: String,
    val suggestedHashtags: List<String>
)

object SadSongAutoVideoEngine {

    fun buildComposition(
        lyrics: String,
        audioPath: String,
        audioDurationMs: Long,
        selectedStockItems: List<StockItem>,
        aspectRatio: ScriptAspectRatio,
        resolution: ScriptResolution,
        watermarkSettings: WatermarkSettings?,
        subtitleStyle: ScriptSubtitleStyle
    ): SadSongBuildResult {
        val lines = lyrics.split('\n').map { it.trim() }.filter { it.isNotBlank() }
        val totalDur = if (audioDurationMs > 2000L) audioDurationMs else (lines.size.coerceAtLeast(1) * 4000L).toLong()
        val numScenes = lines.size.coerceAtLeast(1)
        val sceneDurationMs = (totalDur / numScenes).coerceIn(2500L, 12000L)

        val stockPool = if (selectedStockItems.isNotEmpty()) {
            selectedStockItems
        } else {
            // Default serene nature clips without people
            listOf(
                StockItem(
                    id = "sad-nature-1",
                    title = "Serene Forest River",
                    thumbUrl = "https://upload.wikimedia.org/wikipedia/commons/3/3d/Risang_Waterfall_%28Terang_Toikalai%29_%2C_Khagrachari_%2C_Chittagong.webm.jpg",
                    downloadUrl = "https://upload.wikimedia.org/wikipedia/commons/3/3d/Risang_Waterfall_%28Terang_Toikalai%29_%2C_Khagrachari_%2C_Chittagong.webm",
                    isVideo = true,
                    creator = "ApexStudio Nature",
                    license = "CC0",
                    source = "Wikimedia Commons"
                ),
                StockItem(
                    id = "sad-nature-2",
                    title = "Calm Waves at Sunset",
                    thumbUrl = "https://upload.wikimedia.org/wikipedia/commons/5/59/Sunset_Sky_Minggir.webm.jpg",
                    downloadUrl = "https://upload.wikimedia.org/wikipedia/commons/5/59/Sunset_Sky_Minggir.webm",
                    isVideo = true,
                    creator = "ApexStudio Nature",
                    license = "CC0",
                    source = "Wikimedia Commons"
                )
            )
        }

        val builtClips = mutableListOf<MediaClip>()
        var cursorMs = 0L

        lines.forEachIndexed { index, lineText ->
            val stock = stockPool[index % stockPool.size]
            val clipId = UUID.randomUUID().toString()
            val startMs = cursorMs
            val endMs = (cursorMs + sceneDurationMs).coerceAtMost(totalDur)
            val sceneDurMs = (endMs - startMs).coerceAtLeast(1000L)

            // Timed karaoke subtitles for each line, clip-local (0..sceneDurMs).
            val tokens = RomanUrduTransliterator.findWordTokenMatches(lineText)
            val wordCount = tokens.size.coerceAtLeast(1)
            val groupId = UUID.randomUUID().toString()
            val fingerprint = TextOverlayKaraoke.fingerprint(lineText)
            val isRtl = CaptionRtl.containsRtlScript(lineText)
            val fontFam = if (isRtl) "urdu_nastaliq" else subtitleStyle.fontFamily

            val captionOverlays = tokens.mapIndexedNotNull { wordIdx, token ->
                val wStart = (sceneDurMs * wordIdx) / wordCount
                val wEnd = (sceneDurMs * (wordIdx + 1)) / wordCount
                if (wStart >= sceneDurMs) {
                    null
                } else {
                    TextOverlay.of(
                        text = lineText,
                        x = 0.5f,
                        y = subtitleStyle.verticalPositionY,
                        sizeScale = subtitleStyle.sizeScale,
                        colorArgb = subtitleStyle.textColorArgb,
                        bgArgb = 0xB3000000L,
                        isBold = true,
                        presetId = "caption_auto"
                    ).copy(
                        startMs = wStart,
                        endMs = (wEnd - 1L).coerceAtLeast(wStart),
                        fontFamily = fontFam,
                        captionLanguage = if (isRtl) "ur" else "en",
                        highlightStartUtf16 = token.range.first,
                        highlightEndUtf16 = token.range.last + 1,
                        highlightSourceFingerprint = fingerprint,
                        karaokePhraseGroupId = groupId,
                        highlightColorArgb = subtitleStyle.highlightColorArgb,
                        captionStyleId = CaptionStyles.KARAOKE_FILL_ID,
                        rangeEndExclusive = false
                    )
                }
            }

            val mediaClip = MediaClip(
                id = clipId,
                name = stock.title,
                uri = stock.downloadUrl,
                type = ClipType.VIDEO,
                trackIndex = 0,
                trimStartMs = 0L,
                trimEndMs = sceneDurMs,
                durationMs = sceneDurMs,
                timelineOffsetMs = startMs,
                textOverlays = captionOverlays
            )
            builtClips.add(mediaClip)

            cursorMs = endMs
        }

        // Add user audio track
        val audioTrack = AudioTrack(
            id = UUID.randomUUID().toString(),
            name = "Sad Song Audio",
            uri = audioPath,
            volume = 1f,
            trimStartMs = 0L,
            trimEndMs = totalDur,
            startTimeMs = 0L,
            sourceDurationMs = totalDur,
            kind = AudioTrack.Kind.MUSIC
        )

        val aspectVal = aspectRatio.ratio
        val suggestedTitle = "Sad Emotional Lofi - Poetry & Melancholy"
        val suggestedHashtags = listOf("#SadSongs", "#UrduPoetry", "#Emotional", "#Melancholy", "#LoFi")

        return SadSongBuildResult(
            clips = builtClips,
            audioTracks = listOf(audioTrack),
            totalDurationMs = totalDur,
            aspectRatio = aspectVal,
            exportAspectLabel = aspectRatio.label,
            resolution = resolution.value,
            suggestedTitle = suggestedTitle,
            suggestedHashtags = suggestedHashtags
        )
    }
}
