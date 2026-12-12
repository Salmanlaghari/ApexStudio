package com.apexstudio.app.ui.screens.editor

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.assertEquals
import org.junit.Test

class EditorLayoutControlTest {

    @Test
    fun clamp_belowCompact_returnsCompact() {
        assertEquals(120f, clampTimelinePaneHeightDp(50f, 800f, 120f), 0.001f)
    }

    @Test
    fun clamp_aboveMax_returnsMax() {
        // max = 800 - 180 - 36 = 584
        assertEquals(584f, clampTimelinePaneHeightDp(900f, 800f, 120f), 0.001f)
    }

    @Test
    fun clamp_normal_returnsRequested() {
        assertEquals(300f, clampTimelinePaneHeightDp(300f, 800f, 120f), 0.001f)
    }

    @Test
    fun clamp_atCompactAndMaxBoundaries() {
        assertEquals(120f, clampTimelinePaneHeightDp(120f, 800f, 120f), 0.001f)
        assertEquals(584f, clampTimelinePaneHeightDp(584f, 800f, 120f), 0.001f)
    }

    @Test
    fun pinchScaleFactor_validRatios() {
        assertEquals(2f, pinchScaleFactor(100f, 200f), 0.001f)
        assertEquals(0.5f, pinchScaleFactor(200f, 100f), 0.001f)
        assertEquals(1f, pinchScaleFactor(100f, 100f), 0.001f)
    }

    @Test
    fun pinchScaleFactor_invalidReturnsOne() {
        assertEquals(1f, pinchScaleFactor(0f, 100f), 0.001f)
        assertEquals(1f, pinchScaleFactor(100f, 0f), 0.001f)
        assertEquals(1f, pinchScaleFactor(-10f, 100f), 0.001f)
        assertEquals(1f, pinchScaleFactor(100f, -10f), 0.001f)
        assertEquals(1f, pinchScaleFactor(Float.NaN, 100f), 0.001f)
        assertEquals(1f, pinchScaleFactor(100f, Float.POSITIVE_INFINITY), 0.001f)
    }

    @Test
    fun normalizeSelectionDeg_cases() {
        assertEquals(0f, normalizeSelectionDeg(0f), 0.001f)
        assertEquals(90f, normalizeSelectionDeg(90f), 0.001f)
        assertEquals(-90f, normalizeSelectionDeg(270f), 0.001f)
        assertEquals(90f, normalizeSelectionDeg(-270f), 0.001f)
        assertEquals(0f, normalizeSelectionDeg(360f), 0.001f)
        assertEquals(-90f, normalizeSelectionDeg(-90f), 0.001f)
        assertEquals(10f, normalizeSelectionDeg(370f), 0.001f)
        assertEquals(-170f, normalizeSelectionDeg(190f), 0.001f)
    }

    @Test
    fun rotateSelectionPoint_zeroDegrees() {
        val result = rotateSelectionPoint(Offset(10f, 20f), Offset(5f, 5f), 0f)
        assertEquals(10f, result.x, 0.001f)
        assertEquals(20f, result.y, 0.001f)
    }

    @Test
    fun rotateSelectionPoint_ninetyDegrees() {
        val result = rotateSelectionPoint(Offset(1f, 0f), Offset(0f, 0f), 90f)
        assertEquals(0f, result.x, 0.001f)
        assertEquals(1f, result.y, 0.001f)
        val result2 = rotateSelectionPoint(Offset(6f, 5f), Offset(5f, 5f), 90f)
        assertEquals(5f, result2.x, 0.001f)
        assertEquals(6f, result2.y, 0.001f)
    }
}
