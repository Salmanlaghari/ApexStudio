package com.apexstudio.app.ui.screens.community

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w375dp-h830dp")
class OfficialPacksVerticalTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun officialPacksSection_rendersVerticallyFullWidth() {
        composeRule.setContent {
            MaterialTheme {
                LazyColumn(Modifier.fillMaxSize()) {
                    item {
                        OfficialPacksSection(
                            requireSignIn = { action -> action() },
                            onUseNow = {},
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }

        composeRule.waitForIdle()

        val megaNode = composeRule.onNodeWithTag("official-pack-mega")
        megaNode.assertIsDisplayed()
        // Capture both bounds before any scrolling: the whole section is one
        // LazyColumn item, so every card is composed and its bounds are the
        // real vertical positions (scrolling first would move mega up).
        val megaBounds = megaNode.fetchSemanticsNode().boundsInRoot
        val stickersNode = composeRule.onNodeWithTag("official-pack-stickers")
        val stickersBounds = stickersNode.fetchSemanticsNode().boundsInRoot
        stickersNode.performScrollTo()
        stickersNode.assertIsDisplayed()

        // Verify vertical stacking: stickers top >= mega bottom (within 2px tolerance)
        assertTrue("Stickers card should be below mega card vertically",
            stickersBounds.top >= megaBounds.bottom - 2f)

        // Verify full-width alignment: left edges aligned (within 2px), widths nearly equal (within 10%)
        assertTrue("Left edges should align for full-width cards",
            Math.abs(stickersBounds.left - megaBounds.left) <= 2f)
        assertTrue("Widths should be nearly equal (full-width)",
            stickersBounds.width() >= megaBounds.width() * 0.9f)

        // Verify "See all 717 items — download one by one" text is displayed
        composeRule.onNodeWithTag("official-pack-mega").performScrollTo()
        composeRule.onNodeWithText("See all 717 items — download one by one", substring = true)
            .assertIsDisplayed()

        // Verify download-all text is the optional variant, not primary "Download all (20 MB)"
        composeRule.onNodeWithText("Download all (20 MB) — optional, zaroori nahi", substring = true)
            .assertIsDisplayed()
    }
}
