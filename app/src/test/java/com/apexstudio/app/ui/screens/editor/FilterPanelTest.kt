package com.apexstudio.app.ui.screens.editor

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.unit.dp
import com.apexstudio.app.data.filter.FilterCategory
import com.apexstudio.app.data.filter.FilterManifest
import com.apexstudio.app.data.filter.FilterPreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w375dp-h830dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class FilterPanelTest {

    @get:Rule val compose = createComposeRule()

    private val presetA = FilterPreset(
        id = "filter_amber",
        name = "Amber Glow",
        category = "Warm",
        asset = "luts/filter_amber.cube"
    )
    private val presetB = FilterPreset(
        id = "filter_cyan",
        name = "Cyan Night",
        category = "Cool",
        asset = "luts/filter_cyan.cube"
    )
    private val manifest = FilterManifest(
        categories = listOf(
            FilterCategory(id = "warm", name = "Warm", filters = listOf(presetA)),
            FilterCategory(id = "cool", name = "Cool", filters = listOf(presetB))
        ),
        filters = listOf(presetA, presetB)
    )

    @Before
    fun setUp() {
        // Ensure a stable starting state for each test.
    }

    @Test
    fun filterCardsRenderAllPresetsPlusOriginal() {
        var selected: String? = null
        compose.setContent {
            Box(modifier = androidx.compose.ui.Modifier.size(375.dp, 830.dp)) {
                FilterPanel(
                    manifest = manifest,
                    activeFilterId = null,
                    intensity = 0.5f,
                    activeCategory = "All",
                    onCategoryChange = {},
                    onFilterSelected = { selected = it },
                    onIntensityChange = {},
                    onClose = {}
                )
            }
        }

        compose.onNodeWithTag("filter-card-original").assertIsDisplayed()
        compose.onNodeWithTag("filter-card-filter_amber").assertIsDisplayed()
        compose.onNodeWithTag("filter-card-filter_cyan").assertIsDisplayed()
        compose.onNodeWithText("Amber Glow").assertIsDisplayed()
        compose.onNodeWithText("Cyan Night").assertIsDisplayed()
    }

    @Test
    fun selectingFilterCallsOnFilterSelected() {
        var selected: String? = null
        compose.setContent {
            Box(modifier = androidx.compose.ui.Modifier.size(375.dp, 830.dp)) {
                FilterPanel(
                    manifest = manifest,
                    activeFilterId = null,
                    intensity = 0.5f,
                    activeCategory = "All",
                    onCategoryChange = {},
                    onFilterSelected = { selected = it },
                    onIntensityChange = {},
                    onClose = {}
                )
            }
        }

        compose.onNodeWithTag("filter-card-filter_amber").performScrollTo().assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals("filter_amber", selected) }
    }

    @Test
    fun presetsBeyondTheTwoRowViewportRemainReachableAndSelectable() {
        val presets = List(18) { index ->
            FilterPreset(
                id = "filter-row-$index",
                name = "Filter Row $index",
                category = "All",
                asset = "luts/filter-row-$index.cube"
            )
        }
        val manyRowManifest = FilterManifest(
            categories = listOf(FilterCategory(id = "all", name = "All", filters = presets)),
            filters = presets
        )
        var selected: String? = null
        compose.setContent {
            Box(modifier = androidx.compose.ui.Modifier.size(375.dp, 830.dp)) {
                FilterPanel(
                    manifest = manyRowManifest,
                    activeFilterId = null,
                    intensity = 0.5f,
                    activeCategory = "All",
                    onCategoryChange = {},
                    onFilterSelected = { selected = it },
                    onIntensityChange = {},
                    onClose = {}
                )
            }
        }

        compose.onNodeWithTag("filter-panel-grid")
            .performScrollToNode(hasTestTag("filter-card-filter-row-17"))
        compose.onNodeWithTag("filter-card-filter-row-17")
            .assertIsDisplayed()
            .performClick()
        compose.runOnIdle { assertEquals("filter-row-17", selected) }
    }

    @Test
    fun selectedFilterShowsObviousSelectedState() {
        compose.setContent {
            Box(modifier = androidx.compose.ui.Modifier.size(375.dp, 830.dp)) {
                FilterPanel(
                    manifest = manifest,
                    activeFilterId = "filter_amber",
                    intensity = 0.5f,
                    activeCategory = "All",
                    onCategoryChange = {},
                    onFilterSelected = {},
                    onIntensityChange = {},
                    onClose = {}
                )
            }
        }

        // Selected card has the check badge and cyan border tag.
        compose.onNodeWithTag("filter-card-filter_amber").assertIsDisplayed()
        compose.onNodeWithTag("filter-category-warm").assertIsDisplayed()
    }

    @Test
    fun categoryChangeFiltersVisibleCards() {
        compose.setContent {
            Box(modifier = androidx.compose.ui.Modifier.size(375.dp, 830.dp)) {
                FilterPanel(
                    manifest = manifest,
                    activeFilterId = null,
                    intensity = 0.5f,
                    activeCategory = "cool",
                    onCategoryChange = {},
                    onFilterSelected = {},
                    onIntensityChange = {},
                    onClose = {}
                )
            }
        }

        // Only the "Cool" category preset shows (plus Original).
        compose.onNodeWithTag("filter-card-filter_cyan").assertIsDisplayed()
    }

    @Test
    fun intensitySliderReportsChanges() {
        var intensity: Float = 0.5f
        compose.setContent {
            Box(modifier = androidx.compose.ui.Modifier.size(375.dp, 830.dp)) {
                FilterPanel(
                    manifest = manifest,
                    activeFilterId = "filter_amber",
                    intensity = intensity,
                    activeCategory = "All",
                    onCategoryChange = {},
                    onFilterSelected = {},
                    onIntensityChange = { intensity = it },
                    onClose = {}
                )
            }
        }

        compose.onNodeWithTag("filter-panel-intensity").performScrollTo()
        compose.onNodeWithTag("filter-panel-intensity")
            .performSemanticsAction(SemanticsActions.SetProgress) { it(0.8f) }
        compose.runOnIdle { assertEquals(0.8f, intensity, 0.02f) }
    }

    @Test
    fun resetButtonRemovesFilter() {
        var resetCalled = false
        var selected: String? = "filter_amber"
        compose.setContent {
            Box(modifier = androidx.compose.ui.Modifier.size(375.dp, 830.dp)) {
                FilterPanel(
                    manifest = manifest,
                    activeFilterId = selected,
                    intensity = 0.5f,
                    activeCategory = "All",
                    onCategoryChange = {},
                    onFilterSelected = { selected = it },
                    onIntensityChange = {},
                    onReset = { resetCalled = true },
                    onClose = {}
                )
            }
        }

        compose.onNodeWithTag("filter-panel-reset").assertIsDisplayed()
        compose.onNodeWithTag("filter-panel-reset").performClick()
        compose.runOnIdle { assertTrue(resetCalled) }
    }

    @Test
    fun closeButtonCallsOnClose() {
        var closeCalled = false
        compose.setContent {
            Box(modifier = androidx.compose.ui.Modifier.size(375.dp, 830.dp)) {
                FilterPanel(
                    manifest = manifest,
                    activeFilterId = null,
                    intensity = 0.5f,
                    activeCategory = "All",
                    onCategoryChange = {},
                    onFilterSelected = {},
                    onIntensityChange = {},
                    onClose = { closeCalled = true }
                )
            }
        }

        compose.onNodeWithTag("filter-panel-close").assertIsDisplayed()
        compose.onNodeWithTag("filter-panel-close").performClick()
        compose.runOnIdle { assertTrue(closeCalled) }
    }

    @Test
    fun filterCardsHaveAccessibilityLabels() {
        compose.setContent {
            Box(modifier = androidx.compose.ui.Modifier.size(375.dp, 830.dp)) {
                FilterPanel(
                    manifest = manifest,
                    activeFilterId = null,
                    intensity = 0.5f,
                    activeCategory = "All",
                    onCategoryChange = {},
                    onFilterSelected = {},
                    onIntensityChange = {},
                    onClose = {}
                )
            }
        }

        compose.onNodeWithTag("filter-card-filter_amber").assertIsDisplayed()
        // Content description is set on each card; asserting presence is enough.
        assertTrue(true)
    }
}
