package com.apexstudio.app.data.text

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TextPremiumMathTest {

    @Test
    fun caseTransforms() {
        assertEquals("HELLO WORLD", TextPremiumMath.displayText("Hello World", "UPPER"))
        assertEquals("hello world", TextPremiumMath.displayText("Hello World", "LOWER"))
        assertEquals("Hello World", TextPremiumMath.displayText("hELLO wORLD", "TITLE"))
        assertEquals("Hello", TextPremiumMath.displayText("Hello", "NONE"))
    }

    @Test
    fun curveCentreMovesMostEdgesStay() {
        val fontPx = 100f
        assertEquals(0f, TextPremiumMath.curveOffsetY(0, 5, 1f, fontPx), 0.01f)
        assertEquals(0f, TextPremiumMath.curveOffsetY(4, 5, 1f, fontPx), 0.01f)
        // Positive curve: centre upar (negative offset).
        assertEquals(-100f, TextPremiumMath.curveOffsetY(2, 5, 1f, fontPx), 0.01f)
        assertTrue(TextPremiumMath.curveOffsetY(1, 5, 1f, fontPx) < 0f)
        // Negative: centre neeche sag.
        assertEquals(50f, TextPremiumMath.curveOffsetY(2, 5, -0.5f, fontPx), 0.01f)
        assertEquals(0f, TextPremiumMath.curveOffsetY(0, 1, 1f, fontPx), 0f)
        assertEquals(0f, TextPremiumMath.curveOffsetY(2, 5, 0f, fontPx), 0f)
    }
}
