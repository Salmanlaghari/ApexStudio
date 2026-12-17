package com.apexstudio.app.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.IosShare
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w375dp-h830dp")
class BottomNavReferenceStyleTest {
    @get:Rule val compose = createComposeRule()

    private val exportItem = BottomNavItem(
        id = "export",
        label = "Export",
        icon = Icons.Default.IosShare,
        selectedColor = Color(0xFF9768FF)
    )

    @Test
    fun selectedAccentColorAloneKeepsTheGlassNavigationStyle() {
        compose.setContent {
            BottomNavBar(
                current = "export",
                onSelect = {},
                items = listOf(exportItem)
            )
        }

        compose.onNodeWithTag("bottom-nav-glass-style").assertIsDisplayed()
    }

    @Test
    fun targetScreensCanExplicitlyUseTheReferenceNavigationStyle() {
        compose.setContent {
            BottomNavBar(
                current = "export",
                onSelect = {},
                items = listOf(exportItem),
                referenceStyle = true
            )
        }

        compose.onNodeWithTag("bottom-nav-reference-style").assertIsDisplayed()
    }

    @Test
    fun navLabelsRemainDisplayedInFixedHeightContainer() {
        // Prince, 17 Dec 2026: bottom nav system navigation bar ke peeche
        // chhup raha tha. BottomNavBar ab navigationBarsPadding() se
        // buttons ko system bar se upar rakhta hai. Robolectric mein
        // public API se asal window insets fake nahi hote, is liye ye
        // test bounded container mein label ka displayed rehna pin
        // karta hai; asal inset device par hi verify hoga.
        compose.setContent {
            Box(Modifier.size(200.dp, 80.dp)) {
                BottomNavBar(
                    current = "export",
                    onSelect = {},
                    items = listOf(exportItem)
                )
            }
        }

        compose.onNodeWithTag("bottom-nav-glass-style").assertIsDisplayed()
        compose.onNodeWithText("Export").assertIsDisplayed()
    }
}
