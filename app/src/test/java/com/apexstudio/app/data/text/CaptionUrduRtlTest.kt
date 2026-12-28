package com.apexstudio.app.data.text

import com.apexstudio.app.data.captions.WhisperCaptionEngine
import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.domain.model.TextOverlay
import com.apexstudio.app.presentation.viewmodel.captionOverlaysFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Auto-caption Urdu RTL: script detection, persisted language and shared preview/export direction. */
class CaptionUrduRtlTest {
    private val clip = MediaClip(
        id = "clip", name = "Video", uri = "file:///video.mp4",
        durationMs = 20_000L, trimStartMs = 5_000L, trimEndMs = 15_000L
    )

    @Test fun `urdu language code is right to left`() {
        assertTrue(CaptionRtl.isRtlLanguage("ur"))
        assertTrue(CaptionRtl.isRtlLanguage("ur-PK"))
        assertTrue(CaptionRtl.isRtlLanguage("AR"))
        assertFalse(CaptionRtl.isRtlLanguage("en"))
        assertFalse(CaptionRtl.isRtlLanguage("hi"))
        assertFalse(CaptionRtl.isRtlLanguage(null))
    }

    @Test fun `urdu script is detected without a language tag`() {
        assertTrue(CaptionRtl.containsRtlScript("السلام علیکم"))
        assertFalse(CaptionRtl.containsRtlScript("Hello world"))
        val overlay = TextOverlay.of(text = "آپ کیسے ہیں؟", presetId = "caption_auto")
        assertTrue(CaptionRtl.isRtl(overlay))
        assertEquals("ur", CaptionRtl.localeTag(overlay))
    }

    @Test fun `left to right caption stays left to right`() {
        val overlay = TextOverlay.of(text = "Hello world", presetId = "caption_auto")
        assertFalse(CaptionRtl.isRtl(overlay))
    }

    @Test fun `urdu auto captions persist their language for reopen`() {
        val cues = captionOverlaysFor(
            clip,
            listOf(
                WhisperCaptionEngine.CaptionSegment("السلام علیکم", 1_000L, 3_000L),
                WhisperCaptionEngine.CaptionSegment("آپ کیسے ہیں؟", 3_500L, 5_000L),
            ),
            captionLanguage = "ur",
        )
        assertEquals(2, cues.size)
        assertTrue(cues.all { it.captionLanguage == "ur" })
        assertTrue(cues.all { CaptionRtl.isRtl(it) })
        assertEquals(1_000L, cues.first().startMs)
        assertEquals(3_000L, cues.first().endMs)
        assertEquals("السلام علیکم", cues.first().text)
    }

    @Test fun `auto detected captions keep no fixed language`() {
        val cues = captionOverlaysFor(
            clip,
            listOf(WhisperCaptionEngine.CaptionSegment("السلام علیکم", 1_000L, 3_000L)),
            captionLanguage = WhisperCaptionEngine.LANG_AUTO,
        )
        assertNull(cues.single().captionLanguage)
    }
}
