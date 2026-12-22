package com.apexstudio.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.IosShare
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import com.apexstudio.app.ui.components.BottomNavBar
import com.apexstudio.app.ui.theme.ApexTheme
import com.apexstudio.app.ui.theme.ApexThemeOption
import com.apexstudio.app.ui.components.BottomNavItem
import com.apexstudio.app.ui.components.defaultNavItems
import com.apexstudio.app.ui.components.NeonGradientBackground
import com.apexstudio.app.camerakit.CameraKitDeliveryRoute
import com.apexstudio.app.ui.screens.diagnostics.CrashDiagnosticsScreen
import com.apexstudio.app.ui.screens.editor.EditorScreen
import com.apexstudio.app.ui.screens.export.ExportScreen
import com.apexstudio.app.ui.screens.home.HomeScreen
import com.apexstudio.app.ui.screens.packs.PacksScreen
import com.apexstudio.app.ui.screens.ailab.AiLabScreen
import com.apexstudio.app.ui.screens.community.CommunityScreen
import com.apexstudio.app.ui.screens.presets.PresetsScreen
import com.apexstudio.app.ui.screens.settings.SettingsScreen
import com.apexstudio.app.ui.screens.templates.ApexTemplatesScreen
import com.apexstudio.app.ui.screens.templates.ShortsTemplatesScreen

/** Select a workspace; editor-owned workspaces release preview codecs before exporting. */
internal fun apexContentTab(currentTab: String, showExportSettings: Boolean): String =
    if (showExportSettings) "export" else currentTab

@Composable
fun ApexRoot() {
    var currentTab by remember { mutableStateOf("home") }
    var projectId by remember { mutableStateOf<String?>(null) }
    var editorEntryWorkspace by remember { mutableStateOf("edit") }
    var overlay by remember { mutableStateOf<Overlay?>(null) }
    var showExportSettings by remember { mutableStateOf(false) }
    var pendingShortsTemplateId by remember { mutableStateOf<String?>(null) }
    var pendingApex512TemplateId by remember { mutableStateOf<String?>(null) }
    var pendingSlotTemplateId by remember { mutableStateOf<String?>(null) }
    var pendingSlideshowOptions by remember { mutableStateOf<com.apexstudio.app.data.template.SlideshowOptions?>(null) }
    var packsReturnToSettings by remember { mutableStateOf(false) }
    var createRequest by remember { mutableStateOf(0) }
    var communityPresetId by remember { mutableStateOf<String?>(null) }
    var communityCreatePending by remember { mutableStateOf(false) }
    var communityAutoSignIn by remember { mutableStateOf(false) }

    // System back / gesture returns to the previous screen — same
    // destination as each overlay's on-screen back button. Without
    // this, back on Community/Settings/Packs/Templates/Diagnostics
    // closed the whole app (no BackHandler existed for overlays).
    BackHandler(enabled = overlay != null) {
        overlay = when (overlay) {
            is Overlay.Packs -> if (packsReturnToSettings) Overlay.Settings else null
            is Overlay.Apex512Templates -> Overlay.ShortTemplates
            else -> null
        }
    }
    BackHandler(enabled = overlay == null && currentTab in setOf("lenses", "library", "presets", "community", "ai-lab")) {
        currentTab = "home"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Box(modifier = Modifier.weight(1f)) {
            NeonGradientBackground(modifier = Modifier.fillMaxSize()) {
                when (overlay) {
                    is Overlay.Settings -> SettingsScreen(
                        onBack = { overlay = null },
                        onOpenDiagnostics = { overlay = Overlay.Diagnostics },
                        onOpenPacks = {
                            packsReturnToSettings = true
                            overlay = Overlay.Packs
                        }
                    )
                    is Overlay.Diagnostics -> CrashDiagnosticsScreen(
                        onBack = { overlay = null }
                    )
                    is Overlay.Packs -> PacksScreen(
                        onBack = { overlay = if (packsReturnToSettings) Overlay.Settings else null }
                    )
                    is Overlay.Community -> CommunityScreen(
                        onBack = { overlay = null; currentTab = "presets" },
                        onUseApexTemplate = { templateId ->
                            pendingApex512TemplateId = templateId
                            overlay = null
                            currentTab = "home"
                        },
                        onUseDownloaded = { presetId ->
                            // Downloaded preset front-and-centre
                            // (Prince, 11 Dec 2026): editor opens the
                            // most recent project with Mega Pack
                            // filtered to this preset, previewing live.
                            // No project yet: new-project picker first,
                            // preset lands when the project opens.
                            communityPresetId = presetId
                            overlay = null
                            if (projectId != null) {
                                editorEntryWorkspace = "community-download"
                                currentTab = "edit"
                            } else {
                                communityCreatePending = true
                                currentTab = "home"
                                createRequest++
                            }
                        }
                    )
                    is Overlay.ShortTemplates -> ShortsTemplatesScreen(
                        onBack = { overlay = null },
                        onUseTemplate = { templateId ->
                            pendingShortsTemplateId = templateId
                            overlay = null
                        },
                        onUseSlotTemplate = { templateId, options ->
                            pendingSlotTemplateId = templateId
                            pendingSlideshowOptions = options
                            overlay = null
                        },
                        onOpen512Gallery = { overlay = Overlay.Apex512Templates }
                    )
                    is Overlay.Apex512Templates -> ApexTemplatesScreen(
                        onBack = { overlay = Overlay.ShortTemplates },
                        onUseTemplate = { templateId ->
                            pendingApex512TemplateId = templateId
                            overlay = null
                        }
                    )
                    else -> when (apexContentTab(currentTab, showExportSettings)) {
                        "home", "library" -> HomeScreen(
                            onProjectOpen = { id ->
                                // Projects-list taps always open plainly;
                                // a stale community preset never hijacks.
                                projectId = id
                                editorEntryWorkspace = "edit"
                                communityPresetId = null
                                communityCreatePending = false
                                currentTab = "edit"
                            },
                            communityCreatePending = communityCreatePending,
                            onCommunityCreateSettled = { communityCreatePending = false },
                            onOpenEditorTool = { id, entryWorkspace ->
                                projectId = id
                                editorEntryWorkspace = entryWorkspace
                                currentTab = "edit"
                            },
                            onOpenShortsTemplates = { overlay = Overlay.ShortTemplates },
                            onOpenPacks = {
                                packsReturnToSettings = false
                                overlay = Overlay.Packs
                            },
                            shortsTemplateRequestId = pendingShortsTemplateId,
                            onShortsTemplateRequestConsumed = { pendingShortsTemplateId = null },
                            apex512TemplateRequestId = pendingApex512TemplateId,
                            onApex512TemplateRequestConsumed = { pendingApex512TemplateId = null },
                            slotTemplateRequestId = pendingSlotTemplateId,
                            slideshowOptions = pendingSlideshowOptions,
                            onSlotTemplateRequestConsumed = { pendingSlotTemplateId = null },
                            onOpenProjects = { currentTab = "library" },
                            createRequest = createRequest,
                            onCreateRequestConsumed = { createRequest = 0 },
                            libraryMode = currentTab == "library"
                        )
                        "edit", "color", "audio" -> ApexTheme(option = ApexThemeOption.LIGHT) {
                            EditorScreen(
                                projectId = projectId ?: "p1",
                                onBack = { editorEntryWorkspace = "edit"; communityPresetId = null; currentTab = "home" },
                                onExport = { showExportSettings = true },
                                onColor = { currentTab = "color" },
                                onAudio = { currentTab = "audio" },
                                entryWorkspace = when {
                                    showExportSettings -> "export"
                                    currentTab == "color" || currentTab == "audio" -> currentTab
                                    else -> editorEntryWorkspace
                                },
                                focusPresetId = communityPresetId,
                                onCloseWorkspace = {
                                    showExportSettings = false
                                    editorEntryWorkspace = "edit"
                                    communityPresetId = null
                                    currentTab = "edit"
                                }
                            )
                        }
                        // Keep export as its own page. Leaving EditorScreen here disposes
                        // its preview/overlay players before the encoder starts, while the
                        // shared project-keyed ViewModel keeps export settings and state.
                        "export" -> ExportScreen(
                            projectId = projectId ?: "p1",
                            onBack = { showExportSettings = false },
                            onExport = { showExportSettings = false },
                            onSettings = { overlay = Overlay.Settings },
                            onOpenChromaKey = {
                                showExportSettings = false
                                editorEntryWorkspace = "edit"
                                currentTab = "edit"
                            }
                        )
                        "presets" -> PresetsScreen(
                            onUsePreset = { presetId ->
                                // Same landing as a Community download:
                                // editor opens with this preset front-and-
                                // centre, live preview running.
                                communityPresetId = presetId
                                if (projectId != null) {
                                    editorEntryWorkspace = "community-download"
                                    currentTab = "edit"
                                } else {
                                    communityCreatePending = true
                                    currentTab = "home"
                                    createRequest++
                                }
                            },
                            onOpenCommunity = {
                                communityAutoSignIn = false
                                currentTab = "community"
                            },
                            onOpenProfile = { overlay = Overlay.Settings },
                            onOpenCommunitySignIn = {
                                communityAutoSignIn = true
                                currentTab = "community"
                            }
                        )
                        // Presets alag, Community alag (Prince, 15 Dec
                        // 2026): dono bottom bar mein apni jagah.
                        "community" -> CommunityScreen(
                            onBack = { currentTab = "home" },
                            autoShowSignIn = communityAutoSignIn,
                            onUseApexTemplate = { templateId ->
                                pendingApex512TemplateId = templateId
                                communityAutoSignIn = false
                                currentTab = "home"
                            },
                            onUseDownloaded = { presetId ->
                                communityPresetId = presetId
                                communityAutoSignIn = false
                                if (projectId != null) {
                                    editorEntryWorkspace = "community-download"
                                    currentTab = "edit"
                                } else {
                                    communityCreatePending = true
                                    currentTab = "home"
                                    createRequest++
                                }
                            }
                        )
                        // AI Lab (Prince, 21 Dec 2026): honest home for the
                        // 21 on-device AI features already in the repo.
                        // Open routes to the real editor entry workspace.
                        "ai-lab" -> AiLabScreen(
                            onBack = { currentTab = "home" },
                            onOpenWorkspace = { workspace ->
                                editorEntryWorkspace = workspace
                                currentTab = "edit"
                            }
                        )
                        "lenses" -> CameraKitDeliveryRoute(
                            onBack = { currentTab = "home" }
                        )
                    }
                }
            }
        }

        val navItems = when {
            showExportSettings -> listOf(
                BottomNavItem("home", "Home", Icons.Default.Home),
                BottomNavItem("edit", "Edit", Icons.Default.Tune),
                BottomNavItem("export", "Export", Icons.Default.IosShare),
                BottomNavItem("library", "Library", Icons.Default.VideoLibrary)
            )
            currentTab == "home" || currentTab == "library" || currentTab == "presets" || currentTab == "community" || currentTab == "ai-lab" -> listOf(
                BottomNavItem("home", "Home", Icons.Default.Home),
                BottomNavItem("library", "Projects", Icons.Default.Folder),
                BottomNavItem("create", "Create", Icons.Default.Add, centreAction = true),
                BottomNavItem("ai-lab", "AI Lab", Icons.Default.AutoAwesome),
                BottomNavItem("presets", "Presets", Icons.Default.Storefront),
                BottomNavItem("community", "Community", Icons.Default.Groups),
                BottomNavItem("me", "Me", Icons.Default.Person)
            )
            else -> defaultNavItems(currentTab)
        }
        if (overlay == null && (showExportSettings || currentTab !in setOf("export", "edit", "color", "audio"))) {
            BottomNavBar(
                current = if (showExportSettings) "export" else currentTab,
                items = navItems,
                referenceStyle = currentTab == "home" || currentTab == "library" || currentTab == "presets" || currentTab == "community" || currentTab == "ai-lab" || showExportSettings,
                lightStyle = false,
                onSelect = { tab ->
                    when (tab) {
                        "create" -> {
                            showExportSettings = false
                            currentTab = "home"
                            createRequest++
                        }
                        "templates" -> overlay = Overlay.ShortTemplates
                        "community" -> {
                            showExportSettings = false
                            communityAutoSignIn = false
                            currentTab = "community"
                        }
                        "me", "settings" -> overlay = Overlay.Settings
                        "export" -> {
                            showExportSettings = true
                            currentTab = "edit"
                        }
                        "library" -> {
                            showExportSettings = false
                            currentTab = "library"
                        }
                        else -> {
                            showExportSettings = false
                            currentTab = tab
                        }
                    }
                }
            )
        }
    }
}

private sealed class Overlay {
    data object Settings : Overlay()
    data object Diagnostics : Overlay()
    data object Packs : Overlay()
    data object ShortTemplates : Overlay()
    data object Apex512Templates : Overlay()
    data object Community : Overlay()
}
