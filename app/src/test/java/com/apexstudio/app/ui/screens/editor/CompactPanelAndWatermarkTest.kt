package com.apexstudio.app.ui.screens.editor

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.dp
import com.apexstudio.app.domain.model.APEX_WATERMARK_DEFAULT_TEXT
import com.apexstudio.app.domain.model.WATERMARK_NONE_ID
import com.apexstudio.app.domain.model.WatermarkPosition
import com.apexstudio.app.domain.model.WatermarkSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Device-reported UI contract (design PR #669 vs actual device):
 *  - The baked/preview ApexStudio corner watermark default copy is exactly
 *    "ApexStudio" — no legacy "A " prefix and no output-resolution suffix
 *    ("4K") baked into 1080p/720p exports.
 *  - The watermark / beat sync / object tracking / lyric B-roll sheets render
 *    as compact bottom sheets (not full-screen overlays) so they never cover
 *    the preview, timeline or dock.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w375dp-h830dp")
class CompactPanelAndWatermarkTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun apexWatermarkDefaultIsPlainApexStudio() {
        assertEquals("ApexStudio", APEX_WATERMARK_DEFAULT_TEXT)
        // The legacy padded spelling must not leak into the default.
        assertNotEquals("A ApexStudio 4K", APEX_WATERMARK_DEFAULT_TEXT)
        assertNotEquals("ApexStudio 4K", APEX_WATERMARK_DEFAULT_TEXT)
    }

    @Test
    fun watermarkSettingsDefaultIsApexStudioPngBadge() {
        val settings = WatermarkSettings()
        assertEquals("ApexStudio", settings.text)
        // Prince order (2 Jan 2027): first run already has a PNG design selected and ON.
        assertEquals("png_top_right", settings.presetId)
        assertEquals("png_badge", settings.pngDesignId)
        assertEquals("png", settings.kind)
        assertTrue(settings.enabled)
    }

    @Test
    fun compactSheetIsDisplayedAndDismissable() {
        var dismissed = false
        compose.setContent {
            Box(Modifier.size(375.dp, 830.dp)) {
                EditorCompactBottomSheet(onDismiss = { dismissed = true }) {
                    EditorCompactActionButton(
                        label = "OK",
                        onClick = { }
                    )
                }
            }
        }
        // Sheet content is displayed inside the bounded bottom sheet. Include
        // measured bounds if the device viewport clips the card unexpectedly.
        val card = compose.onNodeWithTag("compact_sheet_card", useUnmergedTree = true)
        val cardNode = card.fetchSemanticsNode()
        val outsideTag = "compact_sheet_tap_outside"
        val outsideNode = compose.onNodeWithTag(outsideTag, useUnmergedTree = true).fetchSemanticsNode()
        try {
            card.assertIsDisplayed()
        } catch (failure: AssertionError) {
            throw AssertionError(
                "Compact sheet card bounds=${cardNode.boundsInRoot}, placed=${cardNode.layoutInfo.isPlaced}; " +
                    "outside bounds=${outsideNode.boundsInRoot}, placed=${outsideNode.layoutInfo.isPlaced}",
                failure
            )
        }
        compose.onNodeWithText("OK").assertIsDisplayed()
        // Tapping in the empty area ABOVE the compact card dismisses it
        // (tap-outside path) while leaving the preview/timeline reachable.
        compose.onNodeWithTag(outsideTag, useUnmergedTree = true).performTouchInput {
            click(Offset(180f, 40f))
        }
        compose.runOnIdle { assertTrue(dismissed) }
    }

    @Test
    fun watermarkNonePresetRendersNowhere() {
        val s = WatermarkSettings(presetId = WATERMARK_NONE_ID)
        assertEquals(null, s.effectivePosition())
        // A text preset uses the plain default copy.
        val t = WatermarkSettings().copy(presetId = "text_default")
        assertEquals("ApexStudio", t.text)
        assertEquals(WatermarkPosition.TOP_RIGHT, t.position)
    }
}
