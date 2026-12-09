package com.apexstudio.app.data.tts

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TtsTextValidatorTest {

    @Test
    fun `blank text is invalid`() {
        assertEquals(
            TtsTextValidator.Result.Invalid(TtsTextValidator.InvalidReason.Empty),
            TtsTextValidator.validate("")
        )
    }

    @Test
    fun `whitespace only text is invalid`() {
        assertEquals(
            TtsTextValidator.Result.Invalid(TtsTextValidator.InvalidReason.Empty),
            TtsTextValidator.validate("   \n\t ")
        )
    }

    @Test
    fun `valid text is trimmed`() {
        val result = TtsTextValidator.validate("  hello world  ")
        assertTrue(result is TtsTextValidator.Result.Valid)
        assertEquals("hello world", (result as TtsTextValidator.Result.Valid).text)
    }

    @Test
    fun `exactly max length is valid`() {
        val text = "a".repeat(TtsTextValidator.MAX_TEXT_LENGTH)
        assertTrue(TtsTextValidator.validate(text) is TtsTextValidator.Result.Valid)
    }

    @Test
    fun `over max length is invalid`() {
        val text = "a".repeat(TtsTextValidator.MAX_TEXT_LENGTH + 1)
        assertEquals(
            TtsTextValidator.Result.Invalid(TtsTextValidator.InvalidReason.TooLong),
            TtsTextValidator.validate(text)
        )
    }
}
