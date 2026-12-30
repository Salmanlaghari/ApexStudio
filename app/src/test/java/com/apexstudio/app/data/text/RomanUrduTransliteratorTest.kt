package com.apexstudio.app.data.text

import com.apexstudio.app.domain.model.TextOverlay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RomanUrduTransliteratorTest {

    @Test
    fun testDictionaryUrduWords() {
        val urdu = "ہم دیکھیں گے"
        val roman = RomanUrduTransliterator.transliterate(urdu)
        assertEquals("hum dekhein ge", roman)
    }

    @Test
    fun testPhoneticFallbackUrdu() {
        val urdu = "پاکستان زندہ باد"
        val roman = RomanUrduTransliterator.transliterate(urdu)
        assertTrue(roman.contains("pakistan", ignoreCase = true))
        assertTrue(roman.contains("zinda", ignoreCase = true))
    }

    @Test
    fun testTokenMappingParity() {
        val urdu = "دل دل پاکستان"
        val mapping = RomanUrduTransliterator.tokenizeWithMapping(urdu)
        assertEquals(3, mapping.size)
        assertEquals("دل", mapping[0].urdu)
        assertEquals("dil", mapping[0].roman)
        assertEquals("دل", mapping[1].urdu)
        assertEquals("dil", mapping[1].roman)
        assertEquals("پاکستان", mapping[2].urdu)
        assertEquals("pakistan", mapping[2].roman)
    }

    @Test
    fun testConvertCaptionHighlightShift() {
        val urdu = "ہم دیکھیں گے"
        // Highlight on \"دیکھیں\" (indices 3..9)
        val origOverlay = TextOverlay.of(text = urdu).copy(
            captionLanguage = "ur",
            highlightStartUtf16 = 3,
            highlightEndUtf16 = 9,
            highlightColorArgb = 0xFFFFFF00L
        )
        val converted = RomanUrduTransliterator.convertCaption(origOverlay, toRomanUrdu = true)
        assertEquals("hum dekhein ge", converted.text)
        assertEquals("ur-Latn", converted.captionLanguage)
        // \"dekhein\" starts at index 4, length 7 -> 4..11
        assertEquals(4, converted.highlightStartUtf16)
        assertEquals(11, converted.highlightEndUtf16)

        // Convert back
        val reversed = RomanUrduTransliterator.convertCaption(converted, toRomanUrdu = false)
        assertEquals("ہم دیکھیں گے", reversed.text)
        assertEquals("ur", reversed.captionLanguage)
        assertEquals(3, reversed.highlightStartUtf16)
        assertEquals(9, reversed.highlightEndUtf16)
    }

    @Test
    fun testReverseTransliterationHasNoDevanagariOrSindhi() {
        val inputs = listOf("u", "ai", "ee", "oo", "th", "ph", "bh", "chh", "dd", "ny", "ng", "bb", "jj")
        val sindhiExtensions = setOf(
            'ٻ', 'ڄ', 'ڃ', 'ڏ', 'ڌ', 'ڊ', 'ڍ', 'ڙ', 'ڦ', 'ڪ', 'ڳ', 'ڱ', 'ڻ', 'ٿ', 'ٺ', 'ٽ'
        )
        for (input in inputs) {
            val output = RomanUrduTransliterator.transliterateToUrdu(input)
            assertTrue("Expected Urdu script for '$input', got '$output'", output.any { it in '\u0600'..'\u06FF' })
            assertTrue("Devanagari leaked for '$input': '$output'", output.none { it in '\u0900'..'\u097F' })
            assertTrue("Sindhi char leaked for '$input': '$output'", output.none { it in sindhiExtensions })
            assertFalse("Latin passthrough for '$input': '$output'", output.any { it in 'a'..'z' || it in 'A'..'Z' })
        }
    }

    @Test
    fun testScriptDetection() {
        assertTrue(RomanUrduTransliterator.isUrduOrArabicScript("ہم دیکھیں گے"))
        assertFalse(RomanUrduTransliterator.isUrduOrArabicScript("hum dekhein ge"))
    }
}
