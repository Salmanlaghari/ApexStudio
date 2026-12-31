package com.apexstudio.app.data.broll

import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.domain.model.TextOverlay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pure-JVM tests for lyric mood/keyword detection and lyric line extraction. */
class LyricBrollPlannerTest {
    @Test
    fun `roman urdu tanhai and raat map to lonely night query`() {
        val match = LyricBrollPlanner.detectMood("Tanhai ki raat mein akela hoon")
        assertEquals("lonely_night", match.moodId)
        assertTrue(match.matchedKeywords.contains("tanhai"))
        assertTrue(match.matchedKeywords.contains("raat"))
        assertTrue(match.matchedKeywords.contains("akela"))
        assertTrue(match.suggestedQuery.contains("night"))
    }

    @Test
    fun `urdu script tanhai and raat are detected`() {
        val match = LyricBrollPlanner.detectMood("تنہائی کی رات")
        assertEquals("lonely_night", match.moodId)
        assertTrue(match.suggestedQuery.isNotBlank())
    }

    @Test
    fun `barish maps to rain query in roman and urdu`() {
        val roman = LyricBrollPlanner.detectMood("Barish ki boondein")
        val urdu = LyricBrollPlanner.detectMood("بارش کی بوندیں")
        assertEquals("rain", roman.moodId)
        assertEquals("rain", urdu.moodId)
        assertTrue(roman.suggestedQuery.contains("rain"))
    }

    @Test
    fun `english keywords are detected`() {
        assertEquals("happiness", LyricBrollPlanner.detectMood("I feel so happy today").moodId)
        assertEquals("flowers", LyricBrollPlanner.detectMood("flowers in the spring").moodId)
        assertEquals("journey", LyricBrollPlanner.detectMood("on the road again, a long journey").moodId)
    }

    @Test
    fun `multiple themes combine into a richer query`() {
        val match = LyricBrollPlanner.detectMood("barish mein tanhai")
        assertEquals("lonely_night", match.moodId)
        assertTrue(match.matchedKeywords.contains("barish"))
        assertTrue(match.suggestedQuery.contains("night"))
        assertTrue(match.suggestedQuery.contains("rain"))
    }

    @Test
    fun `line with no mood keyword returns empty match so the user can type a query`() {
        val match = LyricBrollPlanner.detectMood("la la la oh oh")
        assertFalse(match.hasMood)
        assertEquals("", match.suggestedQuery)
        assertTrue(match.matchedKeywords.isEmpty())
    }

    @Test
    fun `blank line has no mood`() {
        val match = LyricBrollPlanner.detectMood("   ")
        assertFalse(match.hasMood)
        assertEquals("", match.suggestedQuery)
    }

    @Test
    fun `does not match short keyword inside unrelated english words`() {
        // "ma" must not match inside "make" or "mama"; "gul" must not match "regular".
        val match = LyricBrollPlanner.detectMood("make a regular plan today")
        assertFalse(match.hasMood)
    }

    @Test
    fun `extractLyricLines reads caption overlays with project timing`() {
        val first = MediaClip(
            id = "c1", name = "first", uri = "file:///a.mp4", durationMs = 5000L, trimEndMs = 5000L,
            textOverlays = listOf(
                TextOverlay(id = "o1", text = "Tanhai ki raat", startMs = 1000L, endMs = 3000L, presetId = "caption_auto"),
                TextOverlay(id = "o2", text = "Title", startMs = 0L, endMs = 1000L)
            )
        )
        val second = MediaClip(
            id = "c2", name = "second", uri = "file:///b.mp4", durationMs = 4000L, trimEndMs = 4000L,
            textOverlays = listOf(
                TextOverlay(id = "o3", text = "Barish", startMs = 0L, endMs = Long.MAX_VALUE, presetId = "caption_auto")
            )
        )
        val lines = LyricBrollPlanner.extractLyricLines(listOf(first, second))
        assertEquals(2, lines.size)
        assertEquals("Tanhai ki raat", lines[0].text)
        assertEquals(1000L, lines[0].startMs)
        assertEquals(3000L, lines[0].endMs)
        assertEquals("Barish", lines[1].text)
        assertEquals(5000L, lines[1].startMs)
        assertEquals(9000L, lines[1].endMs)
    }

    @Test
    fun `extractLyricLines returns empty list when there are no captions`() {
        val clip = MediaClip(id = "c1", name = "a", uri = "file:///a.mp4", durationMs = 2000L, trimEndMs = 2000L)
        assertTrue(LyricBrollPlanner.extractLyricLines(listOf(clip)).isEmpty())
    }
}
