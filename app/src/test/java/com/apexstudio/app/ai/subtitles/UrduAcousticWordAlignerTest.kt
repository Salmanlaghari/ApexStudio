package com.apexstudio.app.ai.subtitles

import com.apexstudio.app.data.captions.WhisperCaptionEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UrduAcousticWordAlignerTest {

    @Test
    fun testWordCuesGenerationWithAudio() {
        val phrase = "تیری آنکھوں کے دریا کا اترنا بھی ضروری تھا"
        val sampleRate = 16000
        val durationSec = 4.0
        val totalSamples = (sampleRate * durationSec).toInt()
        val pcm = FloatArray(totalSamples)

        val burstSamples = totalSamples / 8
        for (i in 0 until totalSamples) {
            val burstIdx = i / burstSamples
            if (burstIdx % 2 == 0) {
                pcm[i] = (kotlin.math.sin(2.0 * Math.PI * 250.0 * i / sampleRate) * 0.8).toFloat()
            } else {
                pcm[i] = 0f
            }
        }

        val segments = listOf(
            WhisperCaptionEngine.CaptionSegment(
                text = phrase,
                startMs = 0L,
                endMs = 3000L
            )
        )

        val cues = UrduAcousticWordAligner.alignPcm(
            fullPcm = pcm,
            segments = segments,
            trimStartMs = 1000L,
            trimEndMs = 4000L
        )

        val words = phrase.split(Regex("\\s+")).filter { it.isNotBlank() }
        assertEquals(words.size, cues.size)

        for (i in 0 until cues.size) {
            val cue = cues[i]
            assertEquals(words[i], cue.text)
            assertEquals(TimingPrecision.CTC_FORCED_WORD_ALIGNMENT, cue.precision)
            assertTrue("Start should be >= 0L", cue.startMs >= 0L)
            assertTrue("End should be <= 3000L", cue.endMs <= 3000L)
            assertTrue("End should be > start", cue.endMs > cue.startMs)
            if (i > 0) {
                assertTrue("Subsequent word should not overlap predecessor", cue.startMs >= cues[i - 1].endMs)
            }
        }
    }

    @Test
    fun testWordCuesFallbackEmptyPcm() {
        val phrase = "محبت رنگ لائے گی"
        val segments = listOf(
            WhisperCaptionEngine.CaptionSegment(
                text = phrase,
                startMs = 0L,
                endMs = 2000L
            )
        )

        val cues = UrduAcousticWordAligner.alignPcm(
            fullPcm = FloatArray(0),
            segments = segments,
            trimStartMs = 0L,
            trimEndMs = 2000L
        )

        assertEquals(4, cues.size)
        assertEquals("محبت", cues[0].text)
        assertEquals("رنگ", cues[1].text)
        assertEquals("لائے", cues[2].text)
        assertEquals("گی", cues[3].text)
        assertEquals(0L, cues[0].startMs)
        assertEquals(2000L, cues[3].endMs)
        assertTrue(cues.all { it.endMs > it.startMs })
        assertTrue(cues.zipWithNext().all { (a, b) -> a.endMs <= b.startMs })
    }

    @Test
    fun testWordCuesFallbackInsufficientPcm() {
        val segments = listOf(
            WhisperCaptionEngine.CaptionSegment("محبت رنگ لائے گی", 250L, 2250L)
        )
        val cues = UrduAcousticWordAligner.alignPcm(
            fullPcm = FloatArray(64),
            segments = segments,
            trimStartMs = 0L,
            trimEndMs = 2500L
        )

        assertEquals(listOf("محبت", "رنگ", "لائے", "گی"), cues.map { it.text })
        assertEquals(250L, cues.first().startMs)
        assertEquals(2250L, cues.last().endMs)
        assertTrue(cues.all { it.endMs > it.startMs })
        assertTrue(cues.zipWithNext().all { (a, b) -> a.endMs <= b.startMs })
    }

    @Test
    fun testRomanUrduTokenization() {
        val romanPhrase = "dil dil pakistan jaan jaan pakistan"
        val segments = listOf(
            WhisperCaptionEngine.CaptionSegment(
                text = romanPhrase,
                startMs = 500L,
                endMs = 3500L
            )
        )

        val cues = UrduAcousticWordAligner.alignPcm(
            fullPcm = FloatArray(0),
            segments = segments,
            trimStartMs = 500L,
            trimEndMs = 3500L
        )
        assertEquals(6, cues.size)
        assertEquals("dil", cues[0].text)
        assertEquals("pakistan", cues[5].text)
    }
}
