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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.IosShare
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PersonOutline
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
import com.apexstudio.app.ui.screens.picker.ProvideMediaPickerHost
import com.apexstudio.app.ui.screens.templates.ApexTemplatesScreen
import com.apexstudio.app.data.repository.MediaRepository
import com.apexstudio.app.data.repository.ProjectRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
    val rootContext = LocalContext.current
    val rootScope = rememberCoroutineScope()
    val rootProjectRepo = remember(rootContext) { ProjectRepository(rootContext) }

    // System back / gesture returns to the previous screen — same
    // destination as each overlay's on-screen back button. Without
    // this, back on Community/Settings/Packs/Templates/Diagnostics
    // closed the whole app (no BackHandler existed for overlays).
    BackHandler(enabled = overlay != null) {
        overlay = when (overlay) {
            is Overlay.Packs -> if (packsReturnToSettings) Overlay.Settings else null
            is Overlay.Apex512Templates -> null
            else -> null
        }
    }
    BackHandler(enabled = overlay == null && currentTab in setOf("lenses", "library", "presets", "community", "ai-lab")) {
        currentTab = "home"
    }

    ProvideMediaPickerHost {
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
                    is Overlay.Apex512Templates -> ApexTemplatesScreen(
                        onBack = { overlay = null },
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
                            onOpenTemplates = { overlay = Overlay.Apex512Templates },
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
                            onOpenPresets = {
                                communityAutoSignIn = false
                                currentTab = "presets"
                            },
                            onOpenCommunity = {
                                communityAutoSignIn = false
                                currentTab = "community"
                            },
                            createRequest = createRequest,
                            onCreateRequestConsumed = { createRequest = 0 },
                            libraryMode = currentTab == "library"
                        )
                        "edit", "color", "audio" -> ApexTheme(option = ApexThemeOption.NEON) {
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
                                if (workspace == "script-to-video") {
                                    // Script to Video starts from a script paste screen,
                                    // never an empty editor timeline. Create a fresh
                                    // project first, then open the editor with the
                                    // script-to-video workspace so the overlay shows.
                                    val scriptProject = MediaRepository.createProject(
                                        name = "Script to Video",
                                        clips = emptyList(),
                                        videoAspectRatio = 9f / 16f
                                    )
                                    rootScope.launch {
                                        val saved = withContext(Dispatchers.IO) {
                                            runCatching { rootProjectRepo.saveProject(scriptProject) }.isSuccess
                                        }
                                        if (!saved) android.widget.Toast.makeText(rootContext, "Could not create Script to Video project. Please try again.", android.widget.Toast.LENGTH_LONG).show() else if (saved) {
                                            projectId = scriptProject.id
                                            editorEntryWorkspace = "script-to-video"
                                            currentTab = "edit"
                                        }
                                    }
                                } else {
                                    editorEntryWorkspace = workspace
                                    currentTab = "edit"
                                }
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
                BottomNavItem("home", "Edit", Icons.Default.Movie),
                BottomNavItem("templates", "Templates", Icons.Default.GridView),
                BottomNavItem("ai-lab", "AI Lab", Icons.Default.AutoAwesome),
                BottomNavItem("library", "Library", Icons.Default.FolderOpen),
                BottomNavItem("me", "Me", Icons.Default.PersonOutline)
            )
            else -> defaultNavItems(currentTab)
        }
        if (overlay == null && (showExportSettings || currentTab !in setOf("export", "edit", "color", "audio"))) {
            BottomNavBar(
                current = when {
                    showExportSettings -> "export"
                    currentTab == "presets" || currentTab == "community" -> "library"
                    else -> currentTab
                },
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
                        "templates" -> overlay = Overlay.Apex512Templates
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
}

private sealed class Overlay {
    data object Settings : Overlay()
    data object Diagnostics : Overlay()
    data object Packs : Overlay()
    data object Apex512Templates : Overlay()
    data object Community : Overlay()
}
