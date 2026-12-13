package com.apexstudio.app.data.text

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import com.apexstudio.app.domain.model.TextOverlay
import org.junit.Assert.assertTrue
import org.junit.Test

class TextEditorVisibilityTest {

    private val overlay = TextOverlay(
        id = "t",
        startMs = 3000L,
        endMs = 7000L,
        rangeEndExclusive = true
    )

    @Test
    fun `isInWindow uses overlay active range`() {
        assertFalse(TextEditorVisibility.isInWindow(overlay, 2999L))
        assertTrue(TextEditorVisibility.isInWindow(overlay, 3000L))
        assertTrue(TextEditorVisibility.isInWindow(overlay, 5000L))
        assertFalse(TextEditorVisibility.isInWindow(overlay, 7000L))
        assertFalse(TextEditorVisibility.isInWindow(overlay, 7001L))
    }

    @Test
    fun `unselected outside window does not render`() {
        assertFalse(
            TextEditorVisibility.shouldRenderInEditor(
                overlay = overlay,
                timeMs = 1000L,
                isSelected = false,
                isEditing = false
            )
        )
        assertFalse(
            TextEditorVisibility.shouldRenderInEditor(
                overlay = overlay,
                timeMs = 8000L,
                isSelected = false,
                isEditing = false
            )
        )
    }

    @Test
    fun `unselected in window renders`() {
        assertTrue(
            TextEditorVisibility.shouldRenderInEditor(
                overlay = overlay,
                timeMs = 5000L,
                isSelected = false,
                isEditing = false
            )
        )
    }

    @Test
    fun `selected outside window renders`() {
        assertTrue(
            TextEditorVisibility.shouldRenderInEditor(
                overlay = overlay,
                timeMs = 1000L,
                isSelected = true,
                isEditing = false
            )
        )
    }

    @Test
    fun `editing outside window renders`() {
        assertTrue(
            TextEditorVisibility.shouldRenderInEditor(
                overlay = overlay,
                timeMs = 1000L,
                isSelected = false,
                isEditing = true
            )
        )
    }

    @Test
    fun `selected outside window alpha floor is 0_45`() {
        val alpha = TextEditorVisibility.editorAlphaFloor(
            animAlpha = 0f,
            isSelected = true,
            isEditing = false,
            inWindow = false
        )
        assertEquals(0.45f, alpha, 0.0001f)
        assertEquals(
            0.45f,
            TextEditorVisibility.editorAlphaFloor(0.1f, true, false, false),
            0.0001f
        )
        assertEquals(
            0.8f,
            TextEditorVisibility.editorAlphaFloor(0.8f, true, false, false),
            0.0001f
        )
    }

    @Test
    fun `selected in window with low anim alpha is floored`() {
        assertEquals(
            0.45f,
            TextEditorVisibility.editorAlphaFloor(0f, true, false, true),
            0.0001f
        )
    }

    @Test
    fun `editing alpha floor is 0_9`() {
        assertEquals(
            0.9f,
            TextEditorVisibility.editorAlphaFloor(0f, false, true, false),
            0.0001f
        )
        assertEquals(
            0.9f,
            TextEditorVisibility.editorAlphaFloor(0.2f, true, true, true),
            0.0001f
        )
        assertEquals(
            1f,
            TextEditorVisibility.editorAlphaFloor(1f, true, true, true),
            0.0001f
        )
    }

    @Test
    fun `unselected in window alpha coerced unchanged`() {
        assertEquals(
            0.3f,
            TextEditorVisibility.editorAlphaFloor(0.3f, false, false, true),
            0.0001f
        )
        assertEquals(
            0f,
            TextEditorVisibility.editorAlphaFloor(-0.5f, false, false, true),
            0.0001f
        )
        assertEquals(
            1f,
            TextEditorVisibility.editorAlphaFloor(1.5f, false, false, true),
            0.0001f
        )
    }

    @Test
    fun `blur cap for selected and editing`() {
        assertEquals(
            0.008f,
            TextEditorVisibility.editorBlurFrac(0.05f, true, false),
            0.0001f
        )
        assertEquals(
            0.004f,
            TextEditorVisibility.editorBlurFrac(0.004f, true, false),
            0.0001f
        )
        assertEquals(
            0f,
            TextEditorVisibility.editorBlurFrac(0.05f, true, true),
            0.0001f
        )
        assertEquals(
            0f,
            TextEditorVisibility.editorBlurFrac(0.05f, false, true),
            0.0001f
        )
        assertEquals(
            0.05f,
            TextEditorVisibility.editorBlurFrac(0.05f, false, false),
            0.0001f
        )
    }

    @Test
    fun `centre snap escape via raw accumulation in small steps`() {
        var rawX = 0.5f
        var rawY = 0.5f
        // Small drag steps away from centre must accumulate on the raw
        // anchor instead of being snapped back to 0.5 on each step.
        repeat(10) {
            val next = TextEditorVisibility.accumulateRawAnchor(
                rawX = rawX,
                rawY = rawY,
                deltaX = 0.01f,
                deltaY = 0.005f
            )
            rawX = next.first
            rawY = next.second
        }
        assertEquals(0.6f, rawX, 0.0001f)
        assertEquals(0.55f, rawY, 0.0001f)
        assertTrue(rawX > 0.59f)
        assertTrue(rawY > 0.54f)
    }

    @Test
    fun `accumulateRawAnchor clamps to bounds`() {
        val (x, y) = TextEditorVisibility.accumulateRawAnchor(
            rawX = 0.97f,
            rawY = 0.03f,
            deltaX = 0.5f,
            deltaY = -0.5f
        )
        assertEquals(0.98f, x, 0.0001f)
        assertEquals(0.02f, y, 0.0001f)
    }

    @Test
    fun `fitted durations short window leaves mid visible`() {
        val (intro, outro) = TextEditorVisibility.fittedDurations(
            windowMs = 4000L,
            introMs = 2500L,
            outroMs = 2500L,
            hasIntro = true,
            hasOutro = true
        )
        assertTrue(intro + outro <= 2800L)
        assertTrue(intro >= 200L)
        assertTrue(outro >= 150L)
        assertTrue(kotlin.math.abs(intro - outro) <= 1L)
    }

    @Test
    fun `fitted durations tiny window`() {
        val (intro, outro) = TextEditorVisibility.fittedDurations(
            windowMs = 300L,
            introMs = 2500L,
            outroMs = 2500L,
            hasIntro = true,
            hasOutro = true
        )
        assertTrue(intro <= 100L)
        assertTrue(outro <= 100L)
        assertTrue(intro >= 50L)
        assertTrue(outro >= 50L)
        assertTrue(intro + outro <= 210L)
    }

    @Test
    fun `fitted durations fits unchanged`() {
        val (intro, outro) = TextEditorVisibility.fittedDurations(
            windowMs = 10000L,
            introMs = 1000L,
            outroMs = 1000L,
            hasIntro = true,
            hasOutro = true
        )
        assertEquals(1000L, intro)
        assertEquals(1000L, outro)
    }

    @Test
    fun `fitted durations whole clip unchanged`() {
        val (intro, outro) = TextEditorVisibility.fittedDurations(
            windowMs = Long.MAX_VALUE,
            introMs = 2500L,
            outroMs = 2500L,
            hasIntro = true,
            hasOutro = true
        )
        assertEquals(2500L, intro)
        assertEquals(2500L, outro)
    }

    @Test
    fun `fitted durations absent intro excluded`() {
        val (intro, outro) = TextEditorVisibility.fittedDurations(
            windowMs = 4000L,
            introMs = 2500L,
            outroMs = 2500L,
            hasIntro = false,
            hasOutro = true
        )
        assertEquals(0L, intro)
        assertEquals(2500L, outro)
    }
}
