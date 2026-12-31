package com.apexstudio.app.data.script

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SadSongAutoVideoEngineTest {

    @Test
    fun testSadSongCompositionBuildsClipsAndKaraokeSubtitles() {
        val lyrics = "ہم دیکھیں گے\nلازم ہے کہ ہم بھی دیکھیں گے"
        val audioPath = "file:///android_asset/sample.mp3"
        val result = SadSongAutoVideoEngine.buildComposition(
            lyrics = lyrics,
            audioPath = audioPath,
            audioDurationMs = 8000L,
            selectedStockItems = emptyList(),
            aspectRatio = ScriptAspectRatio.PORTRAIT_9_16,
            resolution = ScriptResolution.HD_1080P,
            watermarkSettings = null,
            subtitleStyle = ScriptSubtitleStyle()
        )

        assertEquals(2, result.clips.size)
        assertEquals(1, result.audioTracks.size)
        assertEquals(audioPath, result.audioTracks.first().uri)
        assertEquals(8000L, result.totalDurationMs)
        assertEquals(9f / 16f, result.aspectRatio)
        assertEquals("9:16", result.exportAspectLabel)
        assertEquals("1080P", result.resolution)
        assertTrue(result.clips.all { it.textOverlays.isNotEmpty() })
        assertNotNull(result.suggestedTitle)
        assertTrue(result.suggestedHashtags.isNotEmpty())
    }
}
