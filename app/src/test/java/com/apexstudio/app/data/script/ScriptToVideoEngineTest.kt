package com.apexstudio.app.data.script

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.apexstudio.app.data.stock.StockItem
import com.apexstudio.app.data.tts.NarratorVoicePrefs
import com.apexstudio.app.domain.model.AudioTrack
import com.apexstudio.app.domain.model.VideoFitMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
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

        val cap = built.clips[0].textOverlays.single()
        assertEquals("serif", cap.fontFamily)
        assertEquals(0xFFFFFF00L, cap.colorArgb)
        assertEquals(0xFF00E5FFL, cap.highlightColorArgb)
        assertEquals(0.25f, cap.y, 0.001f)
        assertEquals("TYPEWRITER", cap.animationType)
        assertEquals(4, cap.captionWords.size)
        assertEquals("WORD", cap.staggerMode)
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
