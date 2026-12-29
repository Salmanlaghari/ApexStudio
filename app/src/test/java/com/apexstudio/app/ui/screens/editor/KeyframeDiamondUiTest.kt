package com.apexstudio.app.ui.screens.editor

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Diamond add/remove state on the timeline keyframe action row. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w375dp-h830dp")
class KeyframeDiamondUiTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun timelineDiamondShowsAddThenRemoveStateAndToggles() {
        var hasKeyframe by mutableStateOf(false)
        var toggles = 0
        compose.setContent {
            Column(Modifier.width(375.dp)) {
                BottomTimelineActionRow(
                    hasKeyframeAtPlayhead = hasKeyframe,
                    timelineZoom = 1f,
                    onToggleKeyframe = { toggles++; hasKeyframe = !hasKeyframe },
                    onPrevKeyframe = {},
                    onNextKeyframe = {},
                    onZoomIn = {},
                    onZoomOut = {}
                )
            }
        }

        compose.onNodeWithTag("timeline-keyframe-toggle-button").assertIsDisplayed()
        compose.onNodeWithContentDescription("Add keyframe at playhead").assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(1, toggles); assertEquals(true, hasKeyframe) }

        compose.onNodeWithContentDescription("Remove keyframe at playhead").assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(2, toggles); assertEquals(false, hasKeyframe) }
        compose.onNodeWithContentDescription("Add keyframe at playhead").assertIsDisplayed()
    }
}
