package com.apexstudio.app.ui.screens.editor

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.apexstudio.app.presentation.state.EditorState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w320dp-h640dp")
class ProfessionalTimelineToolbarTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun optionsMenuReplacesChipBarAndKeepsTogglesFunctional() {
        // Reference layout (Prince, 10 Dec 2026): no Snap/Ripple chip
        // bar; toggles live in the floating options menu with state.
        compose.setContent {
            var state by remember {
                mutableStateOf(EditorState(playerPositionMs = 1_234L, magneticSnapping = true, rippleEditing = true))
            }
            var focused by remember { mutableStateOf(false) }
            Box(Modifier.requiredSize(320.dp, 200.dp).testTag("toolbar-test-root")) {
                TimelineOptionsMenuButton(
                    state = state,
                    focused = focused,
                    onToggleFocus = { focused = !focused },
                    onToggleSnapping = { state = state.copy(magneticSnapping = !state.magneticSnapping) },
                    onToggleRippleEditing = { state = state.copy(rippleEditing = !state.rippleEditing) },
                )
            }
        }

        compose.onNodeWithTag("timeline-layer-controls").assertDoesNotExist()
        compose.onAllNodesWithTag("timeline-snap-toggle").assertCountEquals(0)
        val button = compose.onNodeWithTag("timeline-options-button").assertIsDisplayed()
        val buttonBounds = button.fetchSemanticsNode().boundsInRoot
        assertEquals("Compact 32dp menu button, not a 44dp bar", 32f, buttonBounds.height, 1f)
        assertTrue(buttonBounds.width <= 32f)

        button.performClick()
        compose.onNodeWithText("Snap: On").assertIsDisplayed()
        compose.onNodeWithContentDescription("Magnetic snapping enabled").performClick()
        compose.onNodeWithText("Snap: Off").assertIsDisplayed()
        compose.onNodeWithContentDescription("Ripple editing enabled").performClick()
        compose.onNodeWithText("Ripple: Off").assertIsDisplayed()
        compose.onNodeWithContentDescription("Ripple editing disabled").performClick()
        compose.onNodeWithText("Ripple: On").assertIsDisplayed()
        compose.onNodeWithText("Markers (0)").assertIsDisplayed()
        compose.onNodeWithText("Add adjustment layer").assertIsDisplayed()
        compose.onNodeWithContentDescription("Expand timeline to full height").performClick()
        // Focus item closes the menu; reopening shows the restore state.
        compose.onNodeWithTag("timeline-options-button").performClick()
        compose.onNodeWithContentDescription("Restore preview and normal timeline layout")
            .assertIsDisplayed()
    }
}
