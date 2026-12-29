package com.apexstudio.app.data.text

import com.apexstudio.app.domain.model.TextOverlay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Huge text bubble fix: plain-text auto-fit, space-only wrapping, no default box. */
class TextAutoFitTest {

    // Fixed-width fake font: every character is 10px at base size 10, so
    // widths scale linearly and are independent of the platform.
    private val measure: (String) -> Float = { s -> s.length * 10f }
    private val space = 10f

    private fun fit(
        text: String,
        base: Float = 10f,
        maxW: Float = 1000f,
        maxH: Float = 1000f,
        lineHeight: Float = 1.2f
    ) = TextAutoFit.fit(
        text = text,
        baseFontPx = base,
        maxWidthPx = maxW,
        maxHeightPx = maxH,
        lineHeightFactor = lineHeight,
        spaceWidth = space,
        measure = measure
    )

    @Test
    fun `words wrap only at spaces and never split mid-word`() {
        // "hello world" = 110px, "hello world again" = 170px.
        val result = fit("hello world again", base = 10f, maxW = 120f)
        assertEquals(listOf("hello world", "again"), result.lines)
        val words = "hello world again".split(" ")
        assertTrue(result.lines.all { line -> line.split(" ").all { it in words } })
        assertEquals("hello world\nagain", result.wrappedText)
    }

    @Test
    fun `explicit newlines stay hard line breaks`() {
        val result = fit("one\ntwo three", base = 10f, maxW = 200f)
        assertEquals(listOf("one", "two three"), result.lines)
    }

    @Test
    fun `a long single word shrinks the font instead of breaking`() {
        // "Supercalifragilistic" = 20 chars = 200px at base 10; frame 100px.
        val result = fit("Supercalifragilistic", base = 10f, maxW = 100f)
        assertEquals(1, result.lines.size)
        assertEquals("Supercalifragilistic", result.lines.single())
        // Font shrunk just enough for the whole word to fit the 100px frame.
        assertTrue(result.fontPx < 10f)
        assertTrue("word width must fit", 200f * (result.fontPx / 10f) <= 100f)
    }

    @Test
    fun `a tall wrapped block shrinks the font to fit the frame height`() {
        // Five words, each 100px wide, frame width 100px -> five lines.
        // At base 10 with line height 1.0 the block is 50px tall; frame 25px.
        val result = fit(
            "aaaaa bbbbb ccccc ddddd eeeee",
            base = 10f,
            maxW = 100f,
            maxH = 25f,
            lineHeight = 1.0f
        )
        val blockHeight = result.lines.size * result.fontPx * 1.0f
        assertTrue("block must fit the frame height", blockHeight <= 25.01f)
        assertTrue("font must shrink", result.fontPx < 10f)
        // No word is ever broken across lines.
        val words = setOf("aaaaa", "bbbbb", "ccccc", "ddddd", "eeeee")
        assertTrue(result.lines.all { line -> line.split(" ").all { it in words } })
    }

    @Test
    fun `text that already fits keeps the requested font size`() {
        val result = fit("hi", base = 10f, maxW = 100f, maxH = 100f)
        assertEquals(10f, result.fontPx, 0.001f)
        assertEquals(listOf("hi"), result.lines)
    }

    @Test
    fun `default text overlay has no bubble and no background`() {
        val overlay = TextOverlay.of(text = "Your title")
        assertNull(overlay.bubbleShape)
        assertNull(overlay.bgArgb)
    }
}
