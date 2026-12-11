package com.apexstudio.app.ui.screens.editor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EditorPreviewStageGeometryTest {
    @Test
    fun portraitStageUsesAvailableHeightAndKeepsTheSourceAspectRatio() {
        val fitted = fittedPreviewStageSize(maxWidth = 375f, maxHeight = 300f, aspectRatio = 9f / 16f)

        assertEquals(168.75f, fitted!!.width, 0.001f)
        assertEquals(300f, fitted.height, 0.001f)
        assertEquals(9f / 16f, fitted.width / fitted.height, 0.0001f)
    }

    @Test
    fun landscapeStageUsesAvailableWidthAndKeepsTheSourceAspectRatio() {
        val fitted = fittedPreviewStageSize(maxWidth = 375f, maxHeight = 300f, aspectRatio = 16f / 9f)

        assertEquals(375f, fitted!!.width, 0.001f)
        assertEquals(210.9375f, fitted.height, 0.001f)
        assertEquals(16f / 9f, fitted.width / fitted.height, 0.0001f)
    }

    @Test
    fun containedStageClearsHeaderAndTransportForEveryAspect() {
        // Allocated pane 412x480dp with 24dp horizontal / 16dp
        // vertical reserved: the frame must stay inside the inset
        // box for vertical, landscape, square and 4:5 alike, so it
        // never stretches into the Export row or transport chrome.
        for (aspect in listOf(9f / 16f, 16f / 9f, 1f, 4f / 5f)) {
            val stage = containedPreviewStageSize(
                maxWidth = 412f, maxHeight = 480f, aspectRatio = aspect,
                horizontalInset = 24f, verticalInset = 16f
            )!!
            assertTrue("width $stage aspect $aspect", stage.width <= 412f - 24f + 0.001f)
            assertTrue("height $stage aspect $aspect", stage.height <= 480f - 16f + 0.001f)
            assertEquals(aspect, stage.width / stage.height, 0.0001f)
        }
        // The 9:16 case from the device screenshot: height-limited,
        // with the full vertical margin preserved.
        val vertical = containedPreviewStageSize(412f, 480f, 9f / 16f, 24f, 16f)!!
        assertEquals(464f, vertical.height, 0.001f)
        assertEquals(261f, vertical.width, 0.001f)
    }

    @Test
    fun invalidGeometryDoesNotProduceAnInvalidStage() {
        assertNull(fittedPreviewStageSize(0f, 300f, 9f / 16f))
        assertNull(fittedPreviewStageSize(375f, 300f, Float.NaN))
    }

    @Test
    fun liveSourceRatioWinsAndPersistedProjectRatioPreventsLandscapeFallbackFlash() {
        assertEquals(9f / 16f, editorPreviewStageAspectRatio(null, 9f / 16f, 16f / 9f), 0.0001f)
        assertEquals(16f / 9f, editorPreviewStageAspectRatio(16f / 9f, 9f / 16f, 1f), 0.0001f)
        // Picker and AI-imported media share this resolver: valid decoded source geometry
        // wins over a persisted/export composition ratio.
        assertEquals(4f / 3f, editorPreviewStageAspectRatio(4f / 3f, 16f / 9f, 9f / 16f), 0.0001f)
        assertEquals(16f / 9f, editorPreviewStageAspectRatio(null, null, 16f / 9f), 0.0001f)
    }

    @Test
    fun allocatedPreviewHeightIsNotReducedByDynamicTimelineChrome() {
        assertEquals(640f, previewStageHeightBudget(640f, 380f), 0.001f)
        assertEquals(300f, previewStageHeightBudget(300f, 380f), 0.001f)
        assertEquals(
            MIN_STABLE_PHONE_PREVIEW_HEIGHT_DP,
            previewStageHeightBudget(100f, 380f),
            0.001f,
        )
        assertEquals(0f, previewStageHeightBudget(Float.NaN, 10f), 0.001f)
        assertEquals(0f, previewStageHeightBudget(-1f, 10f), 0.001f)
    }

    @Test
    fun horizontalMobileShellIsChosenFromCompositionAspectNotDeviceOrientation() {
        assertEquals(true, usesHorizontalProjectLayout(16f / 9f))
        assertEquals(false, usesHorizontalProjectLayout(9f / 16f))
        assertEquals(false, usesHorizontalProjectLayout(1f))
        assertEquals(false, usesHorizontalProjectLayout(Float.NaN))
        assertEquals(false, usesHorizontalProjectLayout(null))
    }
}
