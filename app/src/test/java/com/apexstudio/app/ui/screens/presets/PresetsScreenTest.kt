package com.apexstudio.app.ui.screens.presets

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import com.apexstudio.app.data.megapack.MegaCategory
import com.apexstudio.app.data.megapack.MegaPack
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Presets home (Prince, 15 Dec 2026): counts are the real catalogue,
 * search really filters, every card is a real destination.
 */
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PresetsScreenTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun cardCountsMatchRealCatalogue() {
        val cards = presetHomeCards(MegaPack.presets, savedCount = 3, communityCount = 8)
        assertEquals(
            listOf("Shakes", "Transitions", "Effects", "Frames", "CCs", "Text", "Saved", "Community"),
            cards.map { it.label }
        )
        for (card in cards) {
            val category = card.category ?: continue
            assertEquals(
                "${card.label} count must be the real catalogue count",
                MegaPack.byCategory(category).size, card.count
            )
            assertTrue("${card.label} must not be empty", card.count > 0)
        }
        assertEquals(3, cards.first { it.id == "saved" }.count)
        assertEquals(8, cards.first { it.id == "community" }.count)
        // Category cards together are the whole shipped catalogue.
        assertEquals(
            MegaPack.presets.size,
            cards.filter { it.category != null }.sumOf { it.count }
        )
    }

    @Test
    fun searchFiltersByNameAndCategory() {
        val all = searchPresetsHome(MegaPack.presets, "")
        assertEquals(MegaPack.presets.size, all.size)
        val shakes = searchPresetsHome(MegaPack.presets, "shakes")
        assertTrue(shakes.isNotEmpty())
        assertTrue(shakes.all {
            it.category == MegaCategory.SHAKES ||
                it.name.contains("shake", ignoreCase = true) ||
                it.description.contains("shake", ignoreCase = true)
        })
        assertTrue(searchPresetsHome(MegaPack.presets, "zzz-no-such-preset").isEmpty())
    }

    @Test
    fun todaysPickIsDeterministicAndReal() {
        val a = todaysPick(MegaPack.presets, 349)
        val b = todaysPick(MegaPack.presets, 349)
        assertEquals(a?.id, b?.id)
        assertTrue(a != null && MegaPack.byId(a.id) != null)
        assertEquals(null, todaysPick(emptyList(), 1))
    }

    @Test
    fun homeShowsCardsSearchAndCommunityDispatches() {
        var community = 0
        compose.setContent {
            Box(Modifier.requiredSize(375.dp, 800.dp)) {
                PresetsScreen(
                    onUsePreset = {},
                    onOpenCommunity = { community++ },
                    onOpenProfile = {}
                )
            }
        }
        compose.onNodeWithText("Presets").assertIsDisplayed()
        compose.onNodeWithTag("presets-search").assertIsDisplayed()
        compose.onNodeWithTag("preset-card-SHAKES").assertIsDisplayed()
        compose.onNodeWithTag("preset-card-TRANSITIONS").assertIsDisplayed()
        compose.onNodeWithTag("preset-card-EFFECTS").assertIsDisplayed()
        compose.onNodeWithTag("preset-card-community").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(1, community) }
    }

    @Test
    fun categoryTapOpensRealListAndPresetTapDispatches() {
        var used: String? = null
        compose.setContent {
            Box(Modifier.requiredSize(375.dp, 800.dp)) {
                PresetsScreen(
                    onUsePreset = { used = it },
                    onOpenCommunity = {},
                    onOpenProfile = {}
                )
            }
        }
        compose.onNodeWithTag("preset-card-SHAKES").performClick()
        val firstShake = MegaPack.byCategory(MegaCategory.SHAKES).first()
        compose.onNodeWithTag("preset-row-${firstShake.id}").assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(firstShake.id, used) }
    }
}
