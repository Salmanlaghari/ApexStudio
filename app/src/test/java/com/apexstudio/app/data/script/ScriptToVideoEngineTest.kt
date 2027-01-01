package com.apexstudio.app.data.script

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.apexstudio.app.data.captions.CaptionStyles
import com.apexstudio.app.data.stock.StockItem
import com.apexstudio.app.data.tts.NarratorVoicePrefs
import com.apexstudio.app.domain.model.AudioTrack
import com.apexstudio.app.domain.model.GpuFilterConfig
import com.apexstudio.app.domain.model.TextOverlayKaraoke
import com.apexstudio.app.domain.model.VideoFitMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ScriptToVideoEngineTest {

    private fun stock(id: String, title: String) = StockItem(
        id = id,
        title = title,
        thumbUrl = "https://example.com/$id.jpg",
        downloadUrl = "https://example.com/$id.webm",
        isVideo = true,
        creator = "Creator",
        license = "CC BY 4.0",
        source = "Wikimedia Commons"
    )

    @Test
    fun splitScriptIntoScenes_splitsSentencesAndAssignsKeywords() {
        val scenes = ScriptToVideoEngine.splitScriptIntoScenes(
            "Waves crash on the beach at sunset! Towering mountain peaks rise above the clouds.\nA quiet forest river flows fast."
        )
        assertEquals(3, scenes.size)
        assertEquals("beach", scenes[0].keyword)
        assertEquals("mountains", scenes[1].keyword)
        assertEquals("forest", scenes[2].keyword)
        assertTrue(scenes.all { it.estimatedDurationMs in ScriptToVideoEngine.MIN_SCENE_DURATION_MS..ScriptToVideoEngine.MAX_SCENE_DURATION_MS })
    }

    @Test
    fun splitScriptIntoScenes_mergesTinyFragmentAndHandlesBlank() {
        assertTrue(ScriptToVideoEngine.splitScriptIntoScenes("   ").isEmpty())
        val scenes = ScriptToVideoEngine.splitScriptIntoScenes("Hello! Welcome to the ocean documentary.")
        assertEquals(1, scenes.size)
        assertEquals("beach", scenes[0].keyword)
    }

    @Test
    fun buildCaptionWords_spansExactWindowMonotonically() {
        val words = ScriptToVideoEngine.buildCaptionWords("One short documentary", startMs = 0L, durationMs = 3_000L)
        assertEquals(3, words.size)
        assertEquals(0L, words.first().startMs)
        assertEquals(3_000L, words.last().endMs)
        assertEquals(words[0].endMs, words[1].startMs)
        assertEquals(words[1].endMs, words[2].startMs)
    }

    @Test
    fun stockSearchQuery_usesSceneTopicInsteadOfRandomNatureFallback() {
        assertEquals("forest", ScriptToVideoEngine.stockSearchQuery("A quiet forest river flows fast."))
        val unknown = ScriptToVideoEngine.stockSearchQuery("Quantum blockchain startup launches today")
        assertTrue(unknown.contains("quantum"))
        assertFalse(unknown.contains("nature"))
    }

    @Test
    fun splitScriptIntoScenes_unknownTopicDoesNotBecomeNature() {
        val scenes = ScriptToVideoEngine.splitScriptIntoScenes("Quantum blockchain startup launches today.")
        assertEquals(1, scenes.size)
        assertNotEquals("nature", scenes[0].keyword)
    }

    @Test
    fun rankStockMatches_returnsOnlyRelevantClipsInBestOrder() {
        val items = listOf(
            stock("1", "Random city skyline at night"),
            stock("2", "Ocean waves on the beach"),
            stock("3", "Mountain river valley")
        )
        val ranked = ScriptToVideoEngine.rankStockMatches("Huge ocean waves crash on the beach", items)
        assertEquals("2", ranked.first().id)
        assertTrue(ranked.none { it.id == "1" })
        assertTrue(ranked.none { it.id == "3" })
        assertTrue(ScriptToVideoEngine.rankStockMatches("Quantum blockchain startup", items).isEmpty())
    }

    @Test
    fun matchesScene_rejectsStaleClipAfterTextEdit() {
        assertTrue(ScriptToVideoEngine.matchesScene("Waves crash on the beach", "Waves at Hikkaduwa beach"))
        assertFalse(ScriptToVideoEngine.matchesScene("Quantum blockchain startup", "Waves at Hikkaduwa beach"))
    }

    @Test
    fun distributeSceneDurations_hitsRequestedTotalWhenFeasibleAndNeverShortensVoiceover() {
        val scenes = listOf(
            ScriptScene("one", 0, "Ocean at sunset", "beach", 3_000L, voiceoverDurationMs = 4_000L),
            ScriptScene("two", 1, "Quiet mountain lake", "mountains", 3_000L, voiceoverDurationMs = 2_000L)
        )

        val feasible = ScriptToVideoEngine.distributeSceneDurations(scenes, 12_000L)
        assertEquals(12_000L, feasible.sumOf { it.estimatedDurationMs })
        assertTrue(feasible[0].estimatedDurationMs >= scenes[0].voiceoverDurationMs)

        val infeasible = ScriptToVideoEngine.distributeSceneDurations(scenes, 5_000L)
        assertEquals(7_000L, infeasible.sumOf { it.estimatedDurationMs })
        assertTrue(infeasible.zip(scenes).all { (planned, source) -> planned.estimatedDurationMs >= source.voiceoverDurationMs })
    }

    @Test
    fun replaceSceneClip_swapsOnlyTargetSceneAndClearsDownloadedPath() {
        val original = ScriptScene(
            id = "s1",
            index = 0,
            text = "Ocean waves",
            keyword = "beach",
            estimatedDurationMs = 3_000L,
            matchedClip = stock("1", "Old.webm"),
            downloadedClipPath = "/tmp/old.webm"
        )
        val other = ScriptScene(
            id = "s2",
            index = 1,
            text = "City lights",
            keyword = "city",
            estimatedDurationMs = 3_000L,
            matchedClip = stock("2", "City.webm"),
            downloadedClipPath = "/tmp/city.webm"
        )
        val updated = ScriptToVideoEngine.replaceSceneClip(listOf(original, other), "s1", stock("3", "New.webm"))
        assertEquals("3", updated[0].matchedClip?.id)
        assertNull(updated[0].downloadedClipPath)
        assertEquals("2", updated[1].matchedClip?.id)
        assertEquals("/tmp/city.webm", updated[1].downloadedClipPath)
    }

    @Test
    fun buildComposition_appliesFormatResolutionVoiceAndWordLevelSubtitles() {
        val scenes = listOf(
            ScriptScene(
                id = "s1",
                index = 0,
                text = "Golden sunset over ocean",
                keyword = "beach",
                estimatedDurationMs = 3_500L,
                matchedClip = stock("1", "Sunset.webm"),
                downloadedClipPath = "/tmp/sunset.webm",
                voiceoverPath = "/tmp/vo1.wav",
                voiceoverDurationMs = 4_200L
            ),
            ScriptScene(
                id = "s2",
                index = 1,
                text = "Calm mountain lake",
                keyword = "mountains",
                estimatedDurationMs = 3_000L,
                matchedClip = stock("2", "Lake.webm"),
                downloadedClipPath = "/tmp/lake.webm"
            )
        )
        val style = ScriptSubtitleStyle(
            fontFamily = "serif",
            textColorArgb = 0xFFFFFF00L,
            highlightColorArgb = 0xFF00E5FFL,
            verticalPositionY = 0.25f,
            animationType = "TYPEWRITER"
        )
        val built = ScriptToVideoEngine.buildComposition(
            scenes = scenes,
            subtitleStyle = style,
            aspectRatio = ScriptAspectRatio.PORTRAIT_9_16,
            resolution = ScriptResolution.UHD_4K
        )
        assertEquals(2, built.clips.size)
        assertEquals(7_200L, built.totalDurationMs) // max(4200,3500) + 3000
        assertEquals(9f / 16f, built.aspectRatio, 0.001f)
        assertEquals("9:16", built.exportAspectLabel)
        assertEquals("4K", built.resolution)
        assertEquals(VideoFitMode.COVER, built.clips[0].videoFitMode)
        assertEquals(1, built.audioTracks.size)
        assertEquals(AudioTrack.Kind.SFX, built.audioTracks[0].kind)

        // Real word-level subtitles: one timed overlay per spoken word on the
        // same phrase, each carrying a verified highlight range for preview/export.
        val overlays = built.clips[0].textOverlays
        assertEquals(4, overlays.size)
        assertEquals(0L, overlays.first().startMs)
        assertEquals(4_199L, overlays.last().endMs)
        assertEquals(overlays[0].endMs + 1L, overlays[1].startMs)
        assertTrue(overlays.all { it.presetId == "caption_script" })
        assertTrue(overlays.all { it.captionStyleId == CaptionStyles.KARAOKE_FILL_ID })
        assertTrue(overlays.all { TextOverlayKaraoke.validRange(it) != null })
        assertTrue(overlays.all { it.karaokePhraseGroupId == overlays.first().karaokePhraseGroupId })
        assertTrue(overlays.all { it.startMs in 0L..4_199L && it.endMs in it.startMs..4_199L })
        val cap = overlays.first()
        assertEquals("serif", cap.fontFamily)
        assertEquals(0xFFFFFF00L, cap.colorArgb)
        assertEquals(0xFF00E5FFL, cap.highlightColorArgb)
        assertEquals(0.25f, cap.y, 0.001f)
        assertEquals("TYPEWRITER", cap.animationType)
        assertEquals("WHOLE", cap.staggerMode)
        assertEquals(
            "Golden",
            cap.text.substring(cap.highlightStartUtf16!!, cap.highlightEndUtf16!!)
        )
        assertEquals(
            "ocean",
            overlays.last().text.substring(
                overlays.last().highlightStartUtf16!!,
                overlays.last().highlightEndUtf16!!
            )
        )
    }

    @Test
    fun buildComposition_appliesSelectedCaptionTemplateFilterAndRequestedDuration() {
        val scenes = listOf(
            ScriptScene(
                id = "s1",
                index = 0,
                text = "Ocean waves at sunset",
                keyword = "beach",
                estimatedDurationMs = 3_000L,
                matchedClip = stock("ocean", "Ocean sunset.webm"),
                downloadedClipPath = "/tmp/ocean.webm",
                voiceoverPath = "/tmp/ocean.wav",
                voiceoverDurationMs = 4_000L
            ),
            ScriptScene(
                id = "s2",
                index = 1,
                text = "Mountains meet the clouds",
                keyword = "mountains",
                estimatedDurationMs = 3_000L,
                matchedClip = stock("mountains", "Mountain clouds.webm"),
                downloadedClipPath = "/tmp/mountains.webm"
            )
        )
        val selectedFilter = GpuFilterConfig(contrast = 1.2f, activeProfileId = "profile_cinematic")
        val built = ScriptToVideoEngine.buildComposition(
            scenes = scenes,
            subtitleStyle = ScriptSubtitleStyle(captionStyleId = CaptionStyles.WORD_POP_ID),
            aspectRatio = ScriptAspectRatio.LANDSCAPE_16_9,
            resolution = ScriptResolution.HD_1080P,
            targetDurationMs = 12_000L,
            filterConfig = selectedFilter
        )

        assertEquals(12_000L, built.totalDurationMs)
        assertEquals(0L, built.clips.first().timelineOffsetMs)
        assertEquals(built.clips.first().durationMs, built.clips.last().timelineOffsetMs)
        assertTrue(built.clips.all { it.gpuFilterConfig == selectedFilter })
        assertTrue(built.clips.flatMap { it.textOverlays }.all { it.captionStyleId == CaptionStyles.WORD_POP_ID })
        assertTrue(built.clips.flatMap { it.textOverlays }.all { it.highlightColorArgb == 0xFF58E6FFL })
        assertTrue(built.clips.flatMap { it.textOverlays }.all { it.y == 0.80f })
    }

    @Test
    fun narratorVoicePrefs_persistsVoiceAcrossSessions() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        NarratorVoicePrefs.clear(ctx)
        assertNull(NarratorVoicePrefs.getSavedVoiceId(ctx))
        NarratorVoicePrefs.saveVoiceId(ctx, "en-us-x-sfg-local")
        assertEquals("en-us-x-sfg-local", NarratorVoicePrefs.getSavedVoiceId(ctx))
        assertNotNull(NarratorVoicePrefs.getSavedVoiceId(ctx))
    }
}
