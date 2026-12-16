package com.apexstudio.app.data.captions

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class SubtitleFileTest {

    @Test
    fun `srt parse strips tags and keeps multiline text`() {
        val cues = SubtitleFile.parse(
            "1\n00:00:01,500 --> 00:00:04,000\nHello <b>world</b>\n\n" +
                "2\n00:00:05,000 --> 00:00:08,000\nLine 1\nLine 2\n"
        )
        assertEquals(2, cues.size)
        assertEquals(SubtitleCue(1500, 4000, "Hello world"), cues[0])
        assertEquals(SubtitleCue(5000, 8000, "Line 1\nLine 2"), cues[1])
    }

    @Test
    fun `srt roundtrip is exact`() {
        val cues = listOf(
            SubtitleCue(1500, 4000, "Hello, world"),
            SubtitleCue(5000, 8000, "Line 1\nLine 2")
        )
        assertEquals(cues, SubtitleFile.parse(SubtitleFile.write(cues, SubtitleFormat.SRT)))
    }

    @Test
    fun `vtt parse skips notes settings and decodes entities`() {
        val cues = SubtitleFile.parse(
            "WEBVTT\n\nNOTE This is a comment\n\ncue-1\n" +
                "00:00:01.500 --> 00:00:04.000 align:start\nHello &amp; <i>world</i>\n\n" +
                "00:05.000 --> 00:08.000\nSecond\n"
        )
        assertEquals(2, cues.size)
        assertEquals(SubtitleCue(1500, 4000, "Hello & world"), cues[0])
        assertEquals(SubtitleCue(5000, 8000, "Second"), cues[1])
    }

    @Test
    fun `vtt roundtrip escapes and restores text`() {
        val cues = listOf(SubtitleCue(1000, 4000, "A & B <tag> &lt;literal&gt;"))
        assertEquals(cues, SubtitleFile.parse(SubtitleFile.write(cues, SubtitleFormat.VTT)))
    }

    @Test
    fun `ass parse honours format order commas and newline escapes`() {
        val cues = SubtitleFile.parse(
            "[Script Info]\nTitle: Test\nScriptType: v4.00+\n\n[Events]\n" +
                "Format: Start, End, Text, Style\n" +
                "Dialogue: 0:00:01.50,0:00:04.00,Hello, with comma,Default\n" +
                "Dialogue: 0:00:05.00,0:00:08.00,Line 1\\NLine 2,Default\n"
        )
        assertEquals(2, cues.size)
        assertEquals(SubtitleCue(1500, 4000, "Hello, with comma"), cues[0])
        assertEquals(SubtitleCue(5000, 8000, "Line 1\nLine 2"), cues[1])
    }

    @Test
    fun `ass roundtrip at centisecond precision`() {
        val cues = listOf(
            SubtitleCue(1010, 4000, "Hello, world"),
            SubtitleCue(5000, 8020, "Line 1\nLine 2")
        )
        assertEquals(cues, SubtitleFile.parse(SubtitleFile.write(cues, SubtitleFormat.ASS)))
    }

    @Test
    fun `rejects blank garbage and end before start`() {
        assertThrows(IllegalArgumentException::class.java) { SubtitleFile.parse("") }
        assertThrows(IllegalArgumentException::class.java) {
            SubtitleFile.parse("This is not a subtitle file")
        }
        assertThrows(IllegalArgumentException::class.java) {
            SubtitleFile.parse("1\n00:00:05,000 --> 00:00:01,000\nBad\n")
        }
        assertThrows(IllegalArgumentException::class.java) {
            SubtitleFile.write(emptyList(), SubtitleFormat.SRT)
        }
    }

    @Test
    fun `cues are sorted and short mm ss times parse`() {
        val cues = SubtitleFile.parse(
            "1\n01:30 --> 02:00\nSecond\n\n2\n00:00:01,000 --> 00:00:04,000\nFirst\n"
        )
        assertEquals("First", cues[0].text)
        assertEquals(SubtitleCue(90_000, 120_000, "Second"), cues[1])
    }
}
