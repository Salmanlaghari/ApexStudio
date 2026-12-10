package com.apexstudio.app.ui.screens.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.apexstudio.app.domain.model.Project
import com.apexstudio.app.ui.components.BottomNavBar
import com.apexstudio.app.ui.components.BottomNavItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Pins the Home dashboard wiring: every tool tile and bottom-nav item must
 * resolve to a real destination — no dead or placeholder entries.
 */
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class HomeDashboardWiringTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun everyToolTileResolvesToARealDestination() {
        assertEquals(HOME_TOOLS.size, HOME_TOOLS.map { it.id }.toSet().size)
        assertEquals(HOME_TOOLS.size, HOME_TOOLS.map { it.testTag }.toSet().size)
        for (tool in HOME_TOOLS) {
            assertTrue("blank label for ${tool.id}", tool.label.isNotBlank())
            // No generative-AI entries on Home; deterministic tools only.
            assertTrue("AI entry leaked onto Home: ${tool.label}", !tool.label.contains("AI"))
            when (tool.action) {
                HomeToolAction.EDITOR_TOOL -> assertTrue(
                    "${tool.id} entry ${tool.entryWorkspace} is not a handled editor workspace",
                    tool.entryWorkspace in HOME_EDITOR_ENTRY_WORKSPACES
                )
                else -> assertEquals(
                    "${tool.id} must not carry an editor entry workspace",
                    null,
                    tool.entryWorkspace
                )
            }
        }
        // Every handled editor entry is reachable from Home (no orphan wiring),
        // apart from photo-edit which the Edit Photo card owns.
        val tileEntries = HOME_TOOLS.mapNotNull { it.entryWorkspace }.toSet()
        assertEquals(HOME_EDITOR_ENTRY_WORKSPACES - "photo-edit", tileEntries)
    }

    @Test
    fun everyToolTileIsClickableAndDispatches() {
        val clicked = mutableListOf<String>()
        compose.setContent {
            Box(Modifier.requiredSize(375.dp, 700.dp)) {
                HomeToolsGrid(onTool = { clicked += it.id })
            }
        }
        for (tool in HOME_TOOLS) {
            compose.onNodeWithTag(tool.testTag).performClick()
        }
        compose.runOnIdle {
            assertEquals(HOME_TOOLS.map { it.id }, clicked)
        }
    }

    @Test
    fun startCardsDispatchCreateVideoAndEditPhoto() {
        var videos = 0
        var photos = 0
        compose.setContent {
            Box(Modifier.requiredSize(375.dp, 200.dp)) {
                HomeStartCards(
                    onCreateVideo = { videos++ },
                    onCreatePhoto = { photos++ },
                    compactPhone = true
                )
            }
        }
        compose.onNodeWithTag("home-new-video").assertIsDisplayed().performClick()
        compose.onNodeWithTag("home-edit-photo").assertIsDisplayed().performClick()
        compose.runOnIdle {
            assertEquals(1, videos)
            assertEquals(1, photos)
        }
    }

    @Test
    fun libraryModeShowsProjectListWithoutDashboardTools() {
        val project = Project(id = "lib-1", name = "Library project", durationMs = 5_000L)
        compose.setContent {
            Box(Modifier.requiredSize(375.dp, 830.dp)) {
                ApexHomeContent(
                    projects = listOf(project),
                    savedProjectIds = setOf("lib-1"),
                    searchOpen = false,
                    searchText = "",
                    showAllProjects = false,
                    onSearchOpen = {},
                    onSearchChange = {},
                    onNotifications = {},
                    onCreateVideo = {},
                    onCreatePhoto = {},
                    onOpenProject = {},
                    onRenameProject = {},
                    onDeleteProject = {},
                    onShowAll = {},
                    libraryMode = true
                )
            }
        }
        compose.onNodeWithText("Library").assertIsDisplayed()
        compose.onNodeWithTag("home-recent-project-lib-1").assertIsDisplayed()
        compose.onNodeWithTag("home-tools-grid").assertDoesNotExist()
        compose.onNodeWithTag("home-new-video").assertDoesNotExist()
    }

    @Test
    fun lightBottomNavShowsRealDestinationsAndDispatches() {
        var selected: String? = null
        compose.setContent {
            BottomNavBar(
                current = "home",
                onSelect = { selected = it },
                items = listOf(
                    BottomNavItem("home", "Edit", Icons.Default.ContentCut),
                    BottomNavItem("templates", "Templates", Icons.Default.PlayArrow),
                    BottomNavItem("library", "Library", Icons.Default.VideoLibrary),
                    BottomNavItem("me", "Me", Icons.Default.Person)
                ),
                referenceStyle = true,
                lightStyle = true
            )
        }
        compose.onNodeWithText("Edit").assertIsDisplayed()
        compose.onNodeWithText("Templates").assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals("templates", selected) }
        compose.onNodeWithText("Library").assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals("library", selected) }
        compose.onNodeWithText("Me").assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals("me", selected) }
    }
}
