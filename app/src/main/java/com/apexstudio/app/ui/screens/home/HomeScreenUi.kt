package com.apexstudio.app.ui.screens.home

import android.app.Activity
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.NotificationsNone
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import coil.compose.AsyncImage
import com.apexstudio.app.data.media.VideoThumbnailExtractor
import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.domain.model.Project
import com.apexstudio.app.ui.screens.settings.LocalCreatorProfile
import com.apexstudio.app.ui.screens.settings.SettingsPreferences
import com.apexstudio.app.ui.theme.ApexThemeTokens
import java.io.IOException
import kotlin.math.absoluteValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Home (and, with [libraryMode], the Library tab) matching the approved
 * Google AI Studio preview: ApexStudio logo + real online/offline pill,
 * 4x2 quick-tools grid, big cyan "New project" button with "Edit photo"
 * and "AutoCut" below, and a clean "Projects" list with real overflow
 * actions (Rename / Duplicate / Export / Delete).
 */
@Composable
internal fun ApexHomeContent(
    projects: List<Project>,
    savedProjectIds: Set<String>,
    searchOpen: Boolean,
    searchText: String,
    showAllProjects: Boolean,
    onSearchOpen: () -> Unit,
    onSearchChange: (String) -> Unit,
    onNotifications: () -> Unit,
    onCreateVideo: () -> Unit,
    onCreatePhoto: () -> Unit,
    onOpenProject: (Project) -> Unit,
    onRenameProject: (Project) -> Unit,
    onDuplicateProject: (Project) -> Unit = {},
    onDeleteProject: (Project) -> Unit,
    onExportProject: (Project) -> Unit = {},
    onImportProject: () -> Unit = {},
    onShowAll: () -> Unit,
    onTool: (HomeTool) -> Unit = {},
    onOpenProjects: () -> Unit = {},
    createRequest: Int = 0,
    onCreateRequestConsumed: () -> Unit = {},
    libraryMode: Boolean = false,
    localProfile: LocalCreatorProfile = LocalCreatorProfile(),
    onSaveLocalProfile: suspend (LocalCreatorProfile) -> Unit = {},
    isOnlineOverride: Boolean? = null
) {
    val focusManager = LocalFocusManager.current
    val listState = rememberLazyListState()
    val isOnline = isOnlineOverride ?: rememberIsOnline()
    var showLocalProfile by remember { mutableStateOf(false) }
    var profileNameDraft by remember { mutableStateOf(localProfile.displayName) }
    var profileAvatarDraft by remember { mutableStateOf(localProfile.avatarId) }
    var isSavingLocalProfile by remember { mutableStateOf(false) }
    var localProfileSaveError by remember { mutableStateOf<String?>(null) }
    val profileSaveScope = rememberCoroutineScope()
    val filteredProjects = remember(projects, searchText) {
        val query = searchText.trim()
        if (query.isEmpty()) projects else projects.filter { project ->
            project.name.contains(query, ignoreCase = true) ||
                project.clips.any { it.name.contains(query, ignoreCase = true) }
        }
    }
    var showCreateChooser by remember { mutableStateOf(false) }
    var showSmartTools by remember { mutableStateOf(false) }
    LaunchedEffect(createRequest) {
        if (createRequest > 0) {
            showCreateChooser = true
            onCreateRequestConsumed()
        }
    }

    HomeLightChromeEffect()

    BoxWithConstraints(
        modifier = Modifier.fillMaxSize().background(HomePalette.background)
    ) {
        val compactPhone = maxWidth < 600.dp
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(horizontal = if (compactPhone) 16.dp else 24.dp),
            contentPadding = PaddingValues(top = 12.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(if (libraryMode) 16.dp else 18.dp)
        ) {
            if (libraryMode) {
                item {
                    LibraryHeader(
                        projectCount = filteredProjects.size,
                        onSearch = onSearchOpen,
                        onNotifications = onNotifications,
                        profile = localProfile,
                        onProfile = {
                            focusManager.clearFocus(force = true)
                            profileNameDraft = localProfile.displayName
                            profileAvatarDraft = localProfile.avatarId
                            localProfileSaveError = null
                            showLocalProfile = true
                        }
                    )
                }
                if (searchOpen) {
                    item {
                        OutlinedTextField(
                            value = searchText,
                            onValueChange = onSearchChange,
                            modifier = Modifier.fillMaxWidth().testTag("home-project-search"),
                            singleLine = true,
                            placeholder = { Text("Search projects", color = HomePalette.inkTertiary) },
                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = HomePalette.violet) },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = HomePalette.ink,
                                unfocusedTextColor = HomePalette.ink,
                                focusedBorderColor = HomePalette.violet,
                                unfocusedBorderColor = HomePalette.border,
                                cursorColor = HomePalette.violet,
                                focusedContainerColor = HomePalette.surface,
                                unfocusedContainerColor = HomePalette.surface
                            )
                        )
                    }
                }
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Explore & Tools",
                                color = HomePalette.ink,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        LibrarySmartToolsRow(onClick = { showSmartTools = true })
                        HomeToolsGrid(onTool = onTool, tools = HOME_LIBRARY_TOOLS)
                    }
                }
            } else {
                item {
                    ApexHomeHeader(isOnline = isOnline)
                }
                item {
                    HomeToolsGrid(onTool = onTool, tools = HOME_TOOLS)
                }
                item {
                    HomeHeroBanner(
                        onCreateVideo = onCreateVideo,
                        compactPhone = compactPhone,
                        onEditPhoto = onCreatePhoto,
                        onAutoCut = {
                            onTool(HOME_TOOLS.first { it.id == "auto-cut" })
                        }
                    )
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        when {
                            searchText.isNotBlank() -> "Search results"
                            libraryMode -> "All projects"
                            else -> "Projects"
                        },
                        color = HomePalette.ink,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            filteredProjects.size.toString(),
                            color = HomePalette.inkTertiary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.testTag("home-projects-count")
                        )
                        if (!libraryMode && filteredProjects.size > 10) {
                            Text(
                                if (showAllProjects) "Show less" else "See all",
                                color = HomePalette.violet,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable(role = Role.Button, onClick = onShowAll)
                                    .padding(horizontal = 6.dp, vertical = 4.dp)
                                    .testTag("home-projects-see-all")
                            )
                        }
                    }
                }
            }

            if (filteredProjects.isEmpty()) {
                item { HomeEmptyProjects(searching = searchText.isNotBlank()) }
            } else {
                items(
                    items = if (libraryMode || showAllProjects) filteredProjects else filteredProjects.take(10),
                    key = { it.id }
                ) { project ->
                    HomePreviewProjectRow(
                        project = project,
                        canManage = project.id in savedProjectIds,
                        onOpen = { onOpenProject(project) },
                        onRename = { onRenameProject(project) },
                        onDuplicate = { onDuplicateProject(project) },
                        onDelete = { onDeleteProject(project) },
                        onExport = { onExportProject(project) }
                    )
                }
            }
        }
    }

    if (showCreateChooser) {
        HomeCreateChooserDialog(
            onDismiss = { showCreateChooser = false },
            onCreateVideo = { showCreateChooser = false; onCreateVideo() },
            onCreatePhoto = { showCreateChooser = false; onCreatePhoto() },
            onImportProject = { showCreateChooser = false; onImportProject() }
        )
    }
    if (showSmartTools) {
        HomeSmartToolsDialog(
            onDismiss = { showSmartTools = false },
            onTool = { tool -> showSmartTools = false; onTool(tool) }
        )
    }

    if (showLocalProfile) {
        LocalCreatorProfileDialog(
            displayName = profileNameDraft,
            onDisplayNameChange = { profileNameDraft = it.take(24) },
            avatarId = profileAvatarDraft,
            onAvatarSelected = { profileAvatarDraft = it },
            isSaving = isSavingLocalProfile,
            saveError = localProfileSaveError,
            onDismiss = { if (!isSavingLocalProfile) showLocalProfile = false },
            onSave = {
                if (!isSavingLocalProfile) {
                    isSavingLocalProfile = true
                    localProfileSaveError = null
                    val profile = localCreatorProfileForSave(profileNameDraft, profileAvatarDraft)
                    profileSaveScope.launch {
                        try {
                            val saved = trySaveLocalCreatorProfile(profile, onSaveLocalProfile)
                            if (isActive) {
                                if (saved) {
                                    showLocalProfile = false
                                } else {
                                    localProfileSaveError = "Couldn't save profile. Please try again."
                                }
                            }
                        } finally {
                            if (isActive) isSavingLocalProfile = false
                        }
                    }
                }
            }
        )
    }
}

/** Match system bar colors to the black Home/Library surface. */
@Composable
private fun HomeLightChromeEffect() {
    val view = LocalView.current
    val darkChrome = ApexThemeTokens.current
    DisposableEffect(view, darkChrome) {
        val window = (view.context as? Activity)?.window
        if (window != null && !view.isInEditMode) {
            val insets = WindowCompat.getInsetsController(window, view)
            window.statusBarColor = HomePalette.background.toArgb()
            insets.isAppearanceLightStatusBars = false
            window.navigationBarColor = HomePalette.background.toArgb()
            insets.isAppearanceLightNavigationBars = false
        }
        onDispose {
            if (window != null && !view.isInEditMode) {
                val insets = WindowCompat.getInsetsController(window, view)
                window.statusBarColor = darkChrome.bgBase.toArgb()
                insets.isAppearanceLightStatusBars = false
                window.navigationBarColor = darkChrome.bgBase.toArgb()
                insets.isAppearanceLightNavigationBars = false
            }
        }
    }
}

/**
 * Approved Home top bar: white rounded-square scissors mark + "ApexStudio"
 * on the left, and a real connectivity status pill on the right.
 */
@Composable
internal fun ApexHomeHeader(isOnline: Boolean) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("dashboard-header"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(Color.White)
                .testTag("apex-home-mark"),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Default.ContentCut,
                contentDescription = "ApexStudio",
                tint = Color.Black,
                modifier = Modifier.size(18.dp)
            )
        }
        Text(
            "ApexStudio",
            color = HomePalette.ink,
            fontSize = 18.sp,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1,
            modifier = Modifier.weight(1f)
        )
        HomeStatusBadge(isOnline = isOnline)
    }
}

@Composable
private fun HomeStatusBadge(isOnline: Boolean) {
    val dotColor = if (isOnline) HomePalette.onlineDot else HomePalette.violet
    val label = homeStatusBadgeLabel(isOnline)
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(Color(0xFF0E1418))
            .border(1.dp, Color(0xFF212D34), RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 5.dp)
            .testTag("home-status-badge"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(dotColor)
        )
        Text(
            label,
            color = Color(0xFFD5DCE4),
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.6.sp,
            maxLines = 1
        )
    }
}

@Composable
private fun LibraryHeader(
    projectCount: Int,
    onSearch: () -> Unit,
    onNotifications: () -> Unit,
    profile: LocalCreatorProfile,
    onProfile: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().testTag("library-header"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("Library", color = HomePalette.ink, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
            Text(
                "$projectCount project${if (projectCount == 1) "" else "s"} on this device",
                color = HomePalette.inkSecondary,
                fontSize = 12.sp
            )
        }
        HeaderAction(Icons.Default.Search, "Search projects", onSearch, "dashboard-search")
        HeaderAction(Icons.Default.NotificationsNone, "App notification settings", onNotifications, "dashboard-notifications")
        ProfileAvatarAction(profile = profile, onClick = onProfile)
    }
}

@Composable
private fun LibrarySmartToolsRow(onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(HomePalette.surface)
            .border(1.dp, HomePalette.border, RoundedCornerShape(14.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .testTag("home-smart-tools")
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF1A1D24)),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Default.AutoFixHigh, contentDescription = null, tint = HomePalette.violet, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text("Smart Tools", color = HomePalette.ink, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Text(
                "Remove BG, HD enhance, captions, voiceover & more",
                color = HomePalette.inkSecondary,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Icon(Icons.Default.ChevronRight, contentDescription = null, tint = HomePalette.inkTertiary, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun HeaderAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    onClick: () -> Unit,
    tag: String
) {
    IconButton(
        onClick = onClick,
        modifier = Modifier.clip(CircleShape).testTag(tag)
    ) {
        Icon(icon, contentDescription = description, tint = HomePalette.ink, modifier = Modifier.size(22.dp))
    }
}

private val PROJECT_FALLBACK_GRADIENTS: List<List<Color>> = listOf(
    listOf(Color(0xFF0B3A42), Color(0xFF135E6B)),
    listOf(Color(0xFF28204B), Color(0xFF3E3173)),
    listOf(Color(0xFF421C2A), Color(0xFF6B2940)),
    listOf(Color(0xFF1D334A), Color(0xFF2B4D6F))
)

/** Square thumbnail: extracted video frame, photo, or dark tinted play tile. */
@Composable
private fun ProjectThumbnail(project: Project, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val clip = remember(project.clips) {
        fun isTemplateBackground(clip: com.apexstudio.app.domain.model.MediaClip): Boolean =
            clip.id.endsWith("-bg") || clip.name == "Template background"
        project.clips
            .filter { it.type == ClipType.VIDEO && !isTemplateBackground(it) }
            .minByOrNull { it.timelineOffsetMs }
            ?: project.clips
                .filter { it.type == ClipType.IMAGE && !isTemplateBackground(it) }
                .minByOrNull { it.timelineOffsetMs }
            ?: project.clips.firstOrNull { it.type == ClipType.VIDEO || it.type == ClipType.IMAGE }
    }
    var extractedFrame by remember(clip?.id, clip?.uri, clip?.trimStartMs) {
        mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null)
    }
    LaunchedEffect(clip?.id, clip?.uri, clip?.trimStartMs, clip?.type) {
        extractedFrame = if (clip?.type == ClipType.VIDEO && clip.thumbnail.isNullOrBlank()) {
            VideoThumbnailExtractor.extractFrame(context, clip.uri, clip.trimStartMs.coerceAtLeast(0L))
                ?.asImageBitmap()
        } else null
    }
    val imageModel: Any? = when {
        clip == null -> null
        !clip.thumbnail.isNullOrBlank() -> clip.thumbnail
        clip.type == ClipType.IMAGE -> Uri.parse(clip.uri)
        else -> null
    }
    val fallback = PROJECT_FALLBACK_GRADIENTS[project.id.hashCode().absoluteValue % PROJECT_FALLBACK_GRADIENTS.size]
    Box(modifier.background(Brush.linearGradient(fallback)), contentAlignment = Alignment.Center) {
        when {
            extractedFrame != null -> androidx.compose.foundation.Image(
                extractedFrame!!,
                contentDescription = "Preview of ${project.name}",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            imageModel != null -> AsyncImage(
                model = imageModel,
                contentDescription = "Preview of ${project.name}",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            else -> Icon(
                Icons.Default.PlayArrow,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.92f),
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

/** Rename / Duplicate / Export .apexproj / Delete overflow menu. */
@Composable
private fun ProjectManageMenu(
    project: Project,
    onRename: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
    onExport: () -> Unit,
    iconTint: Color = HomePalette.inkSecondary,
    modifier: Modifier = Modifier
) {
    var showMenu by remember(project.id) { mutableStateOf(false) }
    Box(modifier) {
        IconButton(
            onClick = { showMenu = true },
            modifier = Modifier.testTag("home-project-menu-${project.id}")
        ) {
            Icon(
                Icons.Default.MoreHoriz,
                contentDescription = "More options for ${project.name}",
                tint = iconTint,
                modifier = Modifier.size(20.dp)
            )
        }
        DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
            DropdownMenuItem(
                text = { Text("Rename") },
                onClick = { showMenu = false; onRename() },
                modifier = Modifier.testTag("home-project-rename-${project.id}")
            )
            DropdownMenuItem(
                text = { Text("Duplicate") },
                onClick = { showMenu = false; onDuplicate() },
                modifier = Modifier.testTag("home-project-duplicate-${project.id}")
            )
            DropdownMenuItem(
                text = { Text("Export .apexproj") },
                onClick = { showMenu = false; onExport() },
                modifier = Modifier.testTag("home-project-export-${project.id}")
            )
            DropdownMenuItem(
                text = { Text("Delete") },
                onClick = { showMenu = false; onDelete() },
                modifier = Modifier.testTag("home-project-delete-${project.id}")
            )
        }
    }
}

/** Preview-matched project row: square thumbnail, name, "Local project · Tap to edit", "...". */
@Composable
internal fun HomePreviewProjectRow(
    project: Project,
    canManage: Boolean,
    onOpen: () -> Unit,
    onRename: () -> Unit,
    onDuplicate: () -> Unit = {},
    onDelete: () -> Unit,
    onExport: () -> Unit = {}
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onOpen)
            .testTag("home-recent-project-${project.id}")
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ProjectThumbnail(
            project = project,
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(12.dp))
        )
        Spacer(Modifier.width(14.dp))
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                project.name,
                color = HomePalette.ink,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                "Local project · Tap to edit",
                color = HomePalette.inkTertiary,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (canManage) {
            ProjectManageMenu(
                project = project,
                onRename = onRename,
                onDuplicate = onDuplicate,
                onDelete = onDelete,
                onExport = onExport
            )
        }
    }
}

@Composable
private fun HomeEmptyProjects(searching: Boolean) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(HomePalette.surface)
            .border(1.dp, HomePalette.border, RoundedCornerShape(16.dp))
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            if (searching) Icons.Default.Search else Icons.Default.Folder,
            contentDescription = null,
            tint = HomePalette.violet
        )
        Text(
            if (searching) "No projects found" else "Your next story starts here",
            color = HomePalette.ink,
            fontWeight = FontWeight.Bold
        )
        Text(
            if (searching) "Try another project or clip name."
            else "Tap New project above to pick a video or photo.",
            color = HomePalette.inkSecondary,
            fontSize = 12.sp
        )
    }
}

/** Aspect label for a project card, e.g. "16:9". Null ratio = not detected yet. */
internal fun homeAspectLabel(videoAspectRatio: Float?): String {
    val ratio = videoAspectRatio?.takeIf { it > 0f } ?: return "16:9"
    val known = listOf(
        16f / 9f to "16:9", 9f / 16f to "9:16", 1f to "1:1",
        4f / 5f to "4:5", 5f / 4f to "5:4", 4f / 3f to "4:3", 3f / 4f to "3:4"
    )
    return known.minByOrNull { kotlin.math.abs(it.first - ratio) }
        ?.takeIf { kotlin.math.abs(it.first - ratio) < 0.06f }?.second
        ?: "16:9"
}

/** Meta line helper retained for compatibility/tests: "9:16 · 1080p · 30fps". */
internal fun homeProjectMetaLine(project: Project): String =
    "${homeAspectLabel(project.videoAspectRatio)} · ${project.resolution.lowercase()} · ${project.fps}fps"

/** Create chooser dialog opened from the centre/external create trigger. */
@Composable
private fun HomeCreateChooserDialog(
    onDismiss: () -> Unit,
    onCreateVideo: () -> Unit,
    onCreatePhoto: () -> Unit,
    onImportProject: () -> Unit
) {
    AlertDialog(
        modifier = Modifier.testTag("home-create-chooser"),
        onDismissRequest = onDismiss,
        containerColor = HomePalette.surface,
        title = { Text("Create", color = HomePalette.ink, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                HomeChooserRow("New video", "Pick clips and start editing", "home-create-video", onCreateVideo)
                HomeChooserRow("Edit photo", "Crop, adjust and filters", "home-create-photo", onCreatePhoto)
                HomeChooserRow("Import project", "Open a .apexproj or .alight/.xml file", "home-create-import", onImportProject)
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = HomePalette.inkSecondary) }
        }
    )
}

@Composable
private fun HomeChooserRow(title: String, subtitle: String, tag: String, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .testTag(tag)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(title, color = HomePalette.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        Text(subtitle, color = HomePalette.inkSecondary, fontSize = 12.sp)
    }
}

/** Smart Tools dialog reachable from Library: all real on-device tools. */
@Composable
private fun HomeSmartToolsDialog(onDismiss: () -> Unit, onTool: (HomeTool) -> Unit) {
    val allTools = HOME_TOOLS + HOME_LIBRARY_TOOLS
    val smartToolIds = listOf("auto-cut", "bg-removal", "hd-enhance", "auto-captions", "voiceover", "clean-hd", "beauty", "magic")
    AlertDialog(
        modifier = Modifier.testTag("home-smart-tools-dialog"),
        onDismissRequest = onDismiss,
        containerColor = HomePalette.surface,
        title = { Text("Smart Tools", color = HomePalette.ink, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    "Real tools that run on your phone — tap one, pick a video, and it opens straight in the editor.",
                    color = HomePalette.inkSecondary,
                    fontSize = 12.sp
                )
                smartToolIds.mapNotNull { id -> allTools.firstOrNull { it.id == id } }
                    .forEach { tool ->
                        HomeChooserRow(
                            title = tool.label,
                            subtitle = smartToolSubtitle(tool.id),
                            tag = "home-smart-tool-${tool.id}",
                            onClick = { onTool(tool) }
                        )
                    }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close", color = HomePalette.inkSecondary) }
        }
    )
}

private fun smartToolSubtitle(toolId: String): String = when (toolId) {
    "auto-cut" -> "Auto-cut clips into a beat-synced edit"
    "bg-removal" -> "Remove the background from a clip"
    "hd-enhance" -> "Sharpen and upscale a video on device"
    "auto-captions" -> "Captions from voice, on your phone"
    "voiceover" -> "Record or type a voiceover for your video"
    "clean-hd" -> "Clean, clear colour looks in one tap"
    "beauty" -> "Soft, natural skin retouching"
    "magic" -> "Live Magic shader looks and enhancements"
    else -> "Open in your project"
}

@Composable
internal fun ProfileAvatarAction(profile: LocalCreatorProfile, onClick: () -> Unit) {
    val accent = profileAvatarColor(profile.avatarId)
    Box(
        // Primary dashboard action keeps a generous touch target; utility icons remain compact.
        modifier = Modifier.size(48.dp)
            .clip(CircleShape)
            .background(accent.copy(alpha = 0.18f))
            .border(1.dp, accent.copy(alpha = 0.8f), CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = "Open local creator profile" }
            .testTag("dashboard-profile"),
        contentAlignment = Alignment.Center
    ) {
        Text(
            profile.displayName.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "C",
            color = accent,
            fontSize = 14.sp,
            fontWeight = FontWeight.ExtraBold
        )
    }
}

@Composable
internal fun LocalCreatorProfileDialog(
    displayName: String,
    onDisplayNameChange: (String) -> Unit,
    avatarId: String,
    onAvatarSelected: (String) -> Unit,
    isSaving: Boolean,
    saveError: String?,
    onDismiss: () -> Unit,
    onSave: () -> Unit
) {
    AlertDialog(
        modifier = Modifier.testTag("local-profile-dialog"),
        onDismissRequest = { if (!isSaving) onDismiss() },
        containerColor = HomePalette.surface,
        title = { Text("Creator profile", color = HomePalette.ink, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                LocalCreatorProfileForm(
                    displayName = displayName,
                    onDisplayNameChange = onDisplayNameChange,
                    avatarId = avatarId,
                    onAvatarSelected = onAvatarSelected
                )
                saveError?.let { message ->
                    Text(
                        message,
                        color = Color(0xFFC62828),
                        fontSize = 12.sp,
                        modifier = Modifier.testTag("local-profile-save-error")
                    )
                }
            }
        },
        confirmButton = {
            LocalCreatorProfileSaveAction(
                enabled = !isSaving,
                label = if (isSaving) "Saving…" else "Save profile",
                onSave = onSave
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isSaving) { Text("Cancel") }
        }
    )
}

@Composable
internal fun LocalCreatorProfileForm(
    displayName: String,
    onDisplayNameChange: (String) -> Unit,
    avatarId: String,
    onAvatarSelected: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            "This profile is stored locally and is not synced by ApexStudio. Android backup or transfer settings may move app data to another device.",
            color = HomePalette.inkSecondary,
            fontSize = 12.sp
        )
        OutlinedTextField(
            value = displayName,
            onValueChange = onDisplayNameChange,
            modifier = Modifier.fillMaxWidth().testTag("local-profile-name"),
            singleLine = true,
            label = { Text("Display name") },
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = HomePalette.ink,
                unfocusedTextColor = HomePalette.ink,
                focusedBorderColor = HomePalette.violet,
                unfocusedBorderColor = HomePalette.border,
                focusedLabelColor = HomePalette.violet,
                unfocusedLabelColor = HomePalette.inkTertiary,
                cursorColor = HomePalette.violet,
                focusedContainerColor = HomePalette.surfaceMuted,
                unfocusedContainerColor = HomePalette.surfaceMuted
            )
        )
        Text("Avatar color", color = HomePalette.inkSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("violet" to "Violet", "cyan" to "Cyan", "amber" to "Amber").forEach { (id, label) ->
                FilterChip(
                    selected = avatarId == id,
                    onClick = { onAvatarSelected(id) },
                    modifier = Modifier.testTag("profile-avatar-$id"),
                    label = { Text(label, fontSize = 10.sp) }
                )
            }
        }
    }
}

@Composable
internal fun LocalCreatorProfileSaveAction(
    enabled: Boolean = true,
    label: String = "Save profile",
    onSave: () -> Unit
) {
    TextButton(onClick = onSave, enabled = enabled) { Text(label) }
}

internal fun localCreatorProfileForSave(displayName: String, avatarId: String): LocalCreatorProfile =
    SettingsPreferences.normalizeLocalCreatorProfile(LocalCreatorProfile(displayName, avatarId))

internal suspend fun trySaveLocalCreatorProfile(
    profile: LocalCreatorProfile,
    onSave: suspend (LocalCreatorProfile) -> Unit
): Boolean = try {
    onSave(profile)
    true
} catch (cancelled: CancellationException) {
    throw cancelled
} catch (_: IOException) {
    false
}

private fun profileAvatarColor(avatarId: String): Color = when (avatarId) {
    "cyan" -> Color(0xFF0E6E8C)
    "amber" -> Color(0xFFB25E00)
    else -> Color(0xFF5B2EE5)
}
