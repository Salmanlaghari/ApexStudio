package com.apexstudio.app.ui.screens.editor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EffectsPanelHeightTest {
    @Test fun panelStaysPartialHeightSoPreviewFrameStaysVisible() {
        // Prince 19 Dec: 620dp panel covered the video frame on phone.
        // Cap is ~48% of screen, clamped 300..460dp (CapCut-style).
        assertEquals(384f, effectsPanelMaxHeightDp(800f), 0.01f)
        assertEquals(460f, effectsPanelMaxHeightDp(1200f), 0.01f)
        assertEquals(300f, effectsPanelMaxHeightDp(500f), 0.01f)
        assertTrue(effectsPanelMaxHeightDp(800f) < 800f / 2f)
    }
}
