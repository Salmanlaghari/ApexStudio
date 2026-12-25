package com.apexstudio.app.ui.screens.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PersonOutline
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.apexstudio.app.domain.model.Project
import com.apexstudio.app.ui.components.BottomNavBar
import com.apexstudio.app.ui.components.BottomNavItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Pins the approved Home/Library wiring: every Home 4x2 tile, Library tool,
 * CTA button, header status badge, and 5-item bottom-nav entry must resolve
 * to a real destination with no dead or placeholder entries.
 */
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class HomeDashboardWiringTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun everyToolTileResolvesToARealDestination() {
        val allTools = HOME_TOOLS + HOME_LIBRARY_TOOLS
        assertEquals(8, HOME_TOOLS.size)
        assertEquals(allTools.size, allTools.map { it.id }.toSet().size)
        assertEquals(allTools.size, allTools.map { it.testTag }.toSet().size)
        for (tool in allTools) {
            assertTrue("blank label for ${tool.id}", tool.label.isNotBlank())
            // Only the approved on-device "AI UHD" tile may use "AI" in its label;
            // no cloud/generative AI entries belong on Home or Library tools.
            assertTrue(
                "Unexpected AI label on Home/Library: ${tool.label}",
                !tool.label.contains("AI", ignoreCase = true) || tool.id == "hd-enhance"
            )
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
        // Every handled editor entry is reachable from Home or Library,
        // apart from photo-edit which Photo editor / Edit photo own.
        val tileEntries = allTools.mapNotNull { it.entryWorkspace }.toSet()
        assertEquals(HOME_EDITOR_ENTRY_WORKSPACES - "photo-edit", tileEntries)
    }

    @Test
    fun everyToolTileIsClickableAndDispatches() {
        val clicked = mutableListOf<String>()
        compose.setContent {
            Box(Modifier.requiredSize(375.dp, 700.dp)) {
                HomeToolsGrid(onTool = { clicked += it.id }, tools = HOME_TOOLS)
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
    fun heroAndSecondaryButtonsDispatchRealDestinations() {
        var videos = 0
        var photos = 0
        var autoCut = 0
        compose.setContent {
            Box(Modifier.requiredSize(375.dp, 260.dp)) {
                Column {
                    HomeHeroBanner(
                        onCreateVideo = { videos++ },
                        compactPhone = true,
                        onEditPhoto = { photos++ },
                        onAutoCut = { autoCut++ }
                    )
                }
            }
        }
        compose.onNodeWithTag("home-hero-new-video").assertIsDisplayed().performClick()
        compose.onNodeWithTag("home-action-edit-photo").assertIsDisplayed().performClick()
        compose.onNodeWithTag("home-action-auto-cut").assertIsDisplayed().performClick()
        compose.runOnIdle {
            assertEquals(1, videos)
            assertEquals(1, photos)
            assertEquals(1, autoCut)
        }
    }

    @Test
    fun statusBadgeReflectsRealConnectivityState() {
        assertFalse(isDeviceOnline(null))
        assertEquals("FREE · OFFLINE", homeStatusBadgeLabel(false))
        assertEquals("FREE · ONLINE", homeStatusBadgeLabel(true))
    }

    @Test
    fun projectMetaLineUsesRealProjectData() {
        val project = Project(
            id = "meta-1", name = "Meta", durationMs = 10_000L,
            resolution = "1080p", fps = 30, videoAspectRatio = 9f / 16f
        )
        assertEquals("9:16 · 1080p · 30fps", homeProjectMetaLine(project))
        assertEquals("16:9", homeAspectLabel(null))
        assertEquals("1:1", homeAspectLabel(1f))
    }

    @Test
    fun libraryModeShowsProjectListAndMovedFeatures() {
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
                    libraryMode = true,
                    isOnlineOverride = false
                )
            }
        }
        compose.onNodeWithText("Library").assertExists()
        compose.onNodeWithTag("home-smart-tools").assertExists()
        compose.onNodeWithTag("home-tool-free-stock").assertExists()
        compose.onNodeWithTag("home-tool-presets").assertExists()
        compose.onNodeWithTag("home-tool-community").assertExists()
        compose.onNodeWithTag("home-tool-community").assertTextEquals("Community").assertIsDisplayed()
        compose.onNodeWithTag("home-recent-project-lib-1").assertExists()
        compose.onNodeWithTag("home-hero-new-video").assertDoesNotExist()
    }

    @Test
    fun fiveItemBottomNavShowsAllLabelsAndDispatches() {
        var selected: String? = null
        compose.setContent {
            Box(Modifier.requiredSize(360.dp, 84.dp)) {
                BottomNavBar(
                    current = "home",
                    onSelect = { selected = it },
                    items = listOf(
                        BottomNavItem("home", "Edit", Icons.Default.Movie),
                        BottomNavItem("templates", "Templates", Icons.Default.GridView),
                        BottomNavItem("ai-lab", "AI Lab", Icons.Default.AutoAwesome),
                        BottomNavItem("library", "Library", Icons.Default.FolderOpen),
                        BottomNavItem("me", "Me", Icons.Default.PersonOutline)
                    ),
                    referenceStyle = true,
                    lightStyle = false
                )
            }
        }
        compose.onNodeWithTag("bottom-nav-cell-home").assertTextEquals("Edit").assertIsDisplayed()
        compose.onNodeWithTag("bottom-nav-cell-templates").assertTextEquals("Templates").assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals("templates", selected) }
        compose.onNodeWithTag("bottom-nav-cell-ai-lab").assertTextEquals("AI Lab").assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals("ai-lab", selected) }
        compose.onNodeWithTag("bottom-nav-cell-library").assertTextEquals("Library").assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals("library", selected) }
        compose.onNodeWithTag("bottom-nav-cell-me").assertTextEquals("Me").assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals("me", selected) }
    }

    @Test
    @Config(sdk = [34], qualifiers = "w412dp-h915dp")
    fun homeRendersNewProjectAndBottomNavLabelsFullyVisible() {
        val project = Project(id = "home-1", name = "My project", durationMs = 5_000L)
        compose.setContent {
            Column(Modifier.requiredSize(375.dp, 760.dp)) {
                // Mirror ApexRoot: the screen content gets weight(1f) so the
                // bottom nav keeps its own height. Without the weight,
                // ApexHomeContent's fillMaxSize consumes the whole column and
                // the nav is laid out at 0dp (not displayed).
                // The 412x915dp qualifier on this test is a real phone
                // viewport. Robolectric's default window is 320x470dp: a
                // 375x760 frame overflows it, gets centered at y=-145dp,
                // and pushes the nav (y=545..613dp) below the window, so
                // assertIsDisplayed fails even though the nav is laid out.
                Box(Modifier.weight(1f)) {
                    ApexHomeContent(
                        projects = listOf(project),
                        savedProjectIds = setOf("home-1"),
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
                        isOnlineOverride = false
                    )
                }
                BottomNavBar(
                    current = "home",
                    onSelect = {},
                    items = listOf(
                        BottomNavItem("home", "Edit", Icons.Default.Movie),
                        BottomNavItem("templates", "Templates", Icons.Default.GridView),
                        BottomNavItem("ai-lab", "AI Lab", Icons.Default.AutoAwesome),
                        BottomNavItem("library", "Library", Icons.Default.FolderOpen),
                        BottomNavItem("me", "Me", Icons.Default.PersonOutline)
                    ),
                    referenceStyle = true,
                    lightStyle = false
                )
            }
        }
        compose.onNodeWithTag("home-hero-new-video").assertTextEquals("New project").assertIsDisplayed()
        compose.onNodeWithTag("bottom-nav-cell-home").assertTextEquals("Edit").assertIsDisplayed()
        compose.onNodeWithTag("bottom-nav-cell-templates").assertTextEquals("Templates").assertIsDisplayed()
        compose.onNodeWithTag("bottom-nav-cell-ai-lab").assertTextEquals("AI Lab").assertIsDisplayed()
        compose.onNodeWithTag("bottom-nav-cell-library").assertTextEquals("Library").assertIsDisplayed()
        compose.onNodeWithTag("bottom-nav-cell-me").assertTextEquals("Me").assertIsDisplayed()
    }
}
