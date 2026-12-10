package com.apexstudio.app.ui.screens.home

import android.app.Activity
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.NotificationsNone
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.VideoLibrary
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.core.view.WindowCompat
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.apexstudio.app.data.media.VideoThumbnailExtractor
import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.domain.model.Project
import com.apexstudio.app.ui.screens.settings.LocalCreatorProfile
import com.apexstudio.app.ui.screens.settings.SettingsPreferences
import com.apexstudio.app.ui.theme.ApexThemeTokens
import com.apexstudio.app.util.TimeFormat
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Home dashboard (and, with [libraryMode], the Library tab): a light,
 * scannable surface — hero banner, big New Video / Edit Photo cards, a
 * quick-tools grid where every tile opens a real feature, and recent
 * projects as a horizontal thumbnail row. The editor itself stays dark.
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
    onDeleteProject: (Project) -> Unit,
    onExportProject: (Project) -> Unit = {},
    onImportProject: () -> Unit = {},
    onShowAll: () -> Unit,
    onTool: (HomeTool) -> Unit = {},
    libraryMode: Boolean = false,
    localProfile: LocalCreatorProfile = LocalCreatorProfile(),
    onSaveLocalProfile: suspend (LocalCreatorProfile) -> Unit = {}
) {
    val focusManager = LocalFocusManager.current
    val listState = rememberLazyListState()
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
    val showProjectList = libraryMode || showAllProjects || searchText.isNotBlank()

    HomeLightChromeEffect()

    BoxWithConstraints(
        modifier = Modifier.fillMaxSize().background(HomeLightPalette.background)
    ) {
    val compactPhone = maxWidth < 600.dp
    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(horizontal = if (compactPhone) 16.dp else 24.dp),
            contentPadding = PaddingValues(top = 10.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            ApexHomeHeader(
                onSearch = onSearchOpen,
                onNotifications = onNotifications,
                profile = localProfile,
                onProfile = {
                    // Clear dashboard focus before showing the dialog; the name field stays opt-in.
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
                    placeholder = { Text("Search projects", color = HomeLightPalette.inkTertiary) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = HomeLightPalette.violet) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = HomeLightPalette.ink,
                        unfocusedTextColor = HomeLightPalette.ink,
                        focusedBorderColor = HomeLightPalette.violet,
                        unfocusedBorderColor = HomeLightPalette.border,
                        cursorColor = HomeLightPalette.violet,
                        focusedContainerColor = HomeLightPalette.surface,
                        unfocusedContainerColor = HomeLightPalette.surface
                    )
                )
            }
        }
        if (libraryMode) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Library", color = HomeLightPalette.ink, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
                    Text(
                        "${filteredProjects.size} project${if (filteredProjects.size == 1) "" else "s"} on this device",
                        color = HomeLightPalette.inkSecondary,
                        fontSize = 13.sp
                    )
                }
            }
        } else {
            item {
                HomeHeroBanner(
                    onOpenCleanHd = { HOME_TOOLS.firstOrNull { it.id == "clean-hd" }?.let(onTool) },
                    compactPhone = compactPhone
                )
            }
            item {
                HomeStartCards(
                    onCreateVideo = onCreateVideo,
                    onCreatePhoto = onCreatePhoto,
                    compactPhone = compactPhone
                )
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Tools",
                        color = HomeLightPalette.ink,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold
                    )
                    HomeToolsGrid(onTool = onTool)
                }
            }
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        when {
                            searchText.isNotBlank() -> "Search results"
                            libraryMode -> "All projects"
                            else -> "Recent projects"
                        },
                        color = HomeLightPalette.ink,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold
                    )
                    if (searchText.isNotBlank()) {
                        Text("${filteredProjects.size} matching projects", color = HomeLightPalette.inkSecondary, fontSize = 12.sp)
                    }
                }
                TextButton(onClick = onImportProject, modifier = Modifier.testTag("home-import-project")) {
                    Text("Import", color = HomeLightPalette.violet, fontWeight = FontWeight.SemiBold)
                }
                if (!libraryMode && filteredProjects.size > 3 && searchText.isBlank()) {
                    TextButton(onClick = onShowAll, modifier = Modifier.testTag("home-see-all")) {
                        Text(if (showAllProjects) "Show less" else "See all", color = HomeLightPalette.violet, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
        if (filteredProjects.isEmpty()) {
            item {
                HomeEmptyProjects(searching = searchText.isNotBlank())
            }
        } else if (showProjectList) {
            items(filteredProjects, key = { it.id }) { project ->
                HomeProjectCard(
                    project = project,
                    canManage = project.id in savedProjectIds,
                    compactPhone = compactPhone,
                    onOpen = { onOpenProject(project) },
                    onRename = { onRenameProject(project) },
                    onDelete = { onDeleteProject(project) },
                    onExport = { onExportProject(project) }
                )
            }
        } else {
            item {
                LazyRow(
                    modifier = Modifier.fillMaxWidth().testTag("home-recent-row"),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(filteredProjects.take(10), key = { it.id }) { project ->
                        HomeRecentProjectCard(
                            project = project,
                            canManage = project.id in savedProjectIds,
                            onOpen = { onOpenProject(project) },
                            onRename = { onRenameProject(project) },
                            onDelete = { onDeleteProject(project) },
                            onExport = { onExportProject(project) }
                        )
                    }
                }
            }
        }
    }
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

/**
 * Home/Library are light while the rest of the app chrome is dark, so the
 * status bar needs dark icons and a light background while they are shown.
 * Restores the dark chrome on dispose (e.g. entering the editor).
 */
@Composable
private fun HomeLightChromeEffect() {
    val view = LocalView.current
    val darkChrome = ApexThemeTokens.current
    DisposableEffect(view, darkChrome) {
        val window = (view.context as? Activity)?.window
        if (window != null && !view.isInEditMode) {
            val insets = WindowCompat.getInsetsController(window, view)
            window.statusBarColor = HomeLightPalette.background.toArgb()
            insets.isAppearanceLightStatusBars = true
            window.navigationBarColor = Color.White.toArgb()
            insets.isAppearanceLightNavigationBars = true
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

@Composable
private fun ApexHomeHeader(
    onSearch: () -> Unit,
    onNotifications: () -> Unit,
    profile: LocalCreatorProfile,
    onProfile: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().testTag("dashboard-header"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Canvas(Modifier.size(40.dp).testTag("apex-home-mark")) {
            val w = size.width
            val h = size.height
            val mark = Path().apply {
                moveTo(w * .08f, h * .88f)
                lineTo(w * .48f, h * .10f)
                quadraticTo(w * .52f, h * .01f, w * .57f, h * .10f)
                lineTo(w * .96f, h * .88f)
            }
            drawPath(mark, Brush.linearGradient(listOf(HomeLightPalette.violet, HomeLightPalette.violet, HomeLightPalette.violet)), style = androidx.compose.ui.graphics.drawscope.Stroke(width = w * .18f, cap = StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
            drawLine(HomeLightPalette.violet, androidx.compose.ui.geometry.Offset(w * .28f, h * .62f), androidx.compose.ui.geometry.Offset(w * .75f, h * .62f), strokeWidth = w * .14f, cap = StrokeCap.Round)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                buildAnnotatedString {
                    withStyle(SpanStyle(color = HomeLightPalette.ink)) { append("Apex") }
                    withStyle(SpanStyle(color = HomeLightPalette.violet)) { append("Studio") }
                },
                fontSize = 20.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1
            )
            Text("VIDEO & PHOTO EDITOR", color = HomeLightPalette.inkTertiary, fontSize = 9.sp, letterSpacing = 1.2.sp, maxLines = 1)
        }
        HeaderAction(Icons.Default.Search, "Search projects", onSearch, "dashboard-search")
        HeaderAction(Icons.Default.NotificationsNone, "App notification settings", onNotifications, "dashboard-notifications")
        ProfileAvatarAction(profile = profile, onClick = onProfile)
    }
}

@Composable
private fun HeaderAction(icon: androidx.compose.ui.graphics.vector.ImageVector, description: String, onClick: () -> Unit, tag: String) {
    IconButton(
        onClick = onClick,
        modifier = Modifier.size(36.dp).clip(CircleShape).testTag(tag)
    ) {
        Icon(icon, contentDescription = description, tint = HomeLightPalette.ink, modifier = Modifier.size(22.dp))
    }
}


/** Shared project thumbnail: extracted video frame, photo, or brand fallback. */
@Composable
private fun ProjectThumbnail(project: Project, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val clip = remember(project.clips) {
        project.clips.firstOrNull { it.trackIndex == 0 && (it.type == ClipType.VIDEO || it.type == ClipType.IMAGE) }
            ?: project.clips.firstOrNull { it.type == ClipType.VIDEO || it.type == ClipType.IMAGE }
    }
    var extractedFrame by remember(clip?.id, clip?.uri, clip?.trimStartMs) { mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null) }
    LaunchedEffect(clip?.id, clip?.uri, clip?.trimStartMs, clip?.type) {
        extractedFrame = if (clip?.type == ClipType.VIDEO && clip.thumbnail.isNullOrBlank()) {
            VideoThumbnailExtractor.extractFrame(context, clip.uri, clip.trimStartMs.coerceAtLeast(0L))?.asImageBitmap()
        } else null
    }
    val imageModel: Any? = when {
        clip == null -> null
        !clip.thumbnail.isNullOrBlank() -> clip.thumbnail
        clip.type == ClipType.IMAGE -> Uri.parse(clip.uri)
        else -> null
    }
    Box(modifier.background(HomeLightPalette.surfaceMuted), contentAlignment = Alignment.Center) {
        when {
            extractedFrame != null -> androidx.compose.foundation.Image(extractedFrame!!, contentDescription = "Preview of ${project.name}", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            imageModel != null -> AsyncImage(model = imageModel, contentDescription = "Preview of ${project.name}", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            else -> {
                Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(HomeLightPalette.violet, HomeLightPalette.cyanDeep))), contentAlignment = Alignment.Center) {
                    Icon(if (clip?.type == ClipType.IMAGE) Icons.Default.PhotoLibrary else Icons.Default.VideoLibrary, contentDescription = null, tint = Color.White.copy(alpha = .92f), modifier = Modifier.size(29.dp))
                }
            }
        }
        Box(Modifier.align(Alignment.BottomEnd).clip(RoundedCornerShape(topStart = 7.dp)).background(HomeLightPalette.ink.copy(alpha = .82f)).padding(horizontal = 6.dp, vertical = 3.dp)) {
            Text(TimeFormat.msToShort(project.durationMs), color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

/** Rename / Export .apexproj / Delete overflow menu shared by project cards. */
@Composable
private fun ProjectManageMenu(
    project: Project,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    onExport: () -> Unit,
    iconTint: Color = HomeLightPalette.inkSecondary,
    modifier: Modifier = Modifier
) {
    var showMenu by remember(project.id) { mutableStateOf(false) }
    Box(modifier) {
        IconButton(onClick = { showMenu = true }, modifier = Modifier.size(34.dp).testTag("home-project-menu-${project.id}")) {
            Icon(Icons.Default.MoreVert, contentDescription = "More options for ${project.name}", tint = iconTint, modifier = Modifier.size(20.dp))
        }
        DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
            DropdownMenuItem(text = { Text("Rename") }, onClick = { showMenu = false; onRename() }, modifier = Modifier.testTag("home-project-rename-${project.id}"))
            DropdownMenuItem(text = { Text("Export .apexproj") }, onClick = { showMenu = false; onExport() }, modifier = Modifier.testTag("home-project-export-${project.id}"))
            DropdownMenuItem(text = { Text("Delete") }, onClick = { showMenu = false; onDelete() }, modifier = Modifier.testTag("home-project-delete-${project.id}"))
        }
    }
}

/** Recent-projects row card: big thumbnail, name, edited label, manage menu. */
@Composable
private fun HomeRecentProjectCard(
    project: Project,
    canManage: Boolean,
    onOpen: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    onExport: () -> Unit = {}
) {
    Column(
        modifier = Modifier
            .width(152.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(HomeLightPalette.surface)
            .border(1.dp, HomeLightPalette.border, RoundedCornerShape(16.dp))
            .clickable(onClick = onOpen)
            .testTag("home-recent-project-${project.id}")
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Box {
            ProjectThumbnail(
                project = project,
                modifier = Modifier.fillMaxWidth().height(88.dp).clip(RoundedCornerShape(11.dp))
            )
            if (canManage) {
                ProjectManageMenu(
                    project = project,
                    onRename = onRename,
                    onDelete = onDelete,
                    onExport = onExport,
                    iconTint = Color.White,
                    modifier = Modifier.align(Alignment.TopEnd)
                        .clip(CircleShape)
                        .background(HomeLightPalette.ink.copy(alpha = .45f))
                )
            }
        }
        Text(
            project.name,
            color = HomeLightPalette.ink,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            homeEditedLabel(project.lastEditedMs),
            color = HomeLightPalette.inkSecondary,
            fontSize = 11.sp,
            maxLines = 1
        )
    }
}

@Composable
private fun HomeProjectCard(project: Project, canManage: Boolean, compactPhone: Boolean, onOpen: () -> Unit, onRename: () -> Unit, onDelete: () -> Unit, onExport: () -> Unit = {}) {
    Row(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(if (compactPhone) 14.dp else 17.dp))
            .background(HomeLightPalette.surface).border(1.dp, HomeLightPalette.border, RoundedCornerShape(if (compactPhone) 14.dp else 17.dp))
            .clickable(onClick = onOpen).padding(if (compactPhone) 8.dp else 10.dp).testTag("home-recent-project-${project.id}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ProjectThumbnail(
            project = project,
            modifier = Modifier.width(if (compactPhone) 96.dp else 118.dp)
                .height(if (compactPhone) 58.dp else 70.dp)
                .clip(RoundedCornerShape(10.dp))
        )
        Spacer(Modifier.width(11.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(project.name, color = HomeLightPalette.ink, fontSize = if (compactPhone) 12.sp else 14.sp,
                fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Schedule, contentDescription = null, tint = HomeLightPalette.inkTertiary, modifier = Modifier.size(12.dp))
                Spacer(Modifier.width(4.dp))
                Text(homeEditedLabel(project.lastEditedMs), color = HomeLightPalette.inkSecondary, fontSize = if (compactPhone) 9.sp else 10.sp, maxLines = 1)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.horizontalScroll(rememberScrollState())) {
                ProjectMetaChip(project.resolution.uppercase())
                ProjectMetaChip("${project.fps} FPS")
            }
        }
        if (canManage) {
            ProjectManageMenu(project = project, onRename = onRename, onDelete = onDelete, onExport = onExport)
        }
    }
}

@Composable
private fun ProjectMetaChip(label: String) {
    Text(label, color = HomeLightPalette.inkSecondary, fontSize = 9.sp, maxLines = 1,
        modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(HomeLightPalette.surfaceMuted).padding(horizontal = 7.dp, vertical = 4.dp))
}

private fun homeEditedLabel(lastEditedMs: Long): String {
    if (lastEditedMs <= 0L) return "Saved project"
    val elapsed = (System.currentTimeMillis() - lastEditedMs).coerceAtLeast(0L)
    return when {
        elapsed < 60_000L -> "Edited just now"
        elapsed < 3_600_000L -> "Edited ${elapsed / 60_000L} min ago"
        elapsed < 86_400_000L -> "Edited ${elapsed / 3_600_000L} hr ago"
        else -> "Edited ${elapsed / 86_400_000L} days ago"
    }
}

@Composable
private fun HomeEmptyProjects(searching: Boolean) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(HomeLightPalette.surface)
            .border(1.dp, HomeLightPalette.border, RoundedCornerShape(18.dp)).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(if (searching) Icons.Default.Search else Icons.Default.Folder, contentDescription = null, tint = HomeLightPalette.violet)
        Text(if (searching) "No projects found" else "Your next story starts here", color = HomeLightPalette.ink, fontWeight = FontWeight.Bold)
        Text(if (searching) "Try another project or clip name." else "Choose a video or photo to start editing.", color = HomeLightPalette.inkSecondary, fontSize = 12.sp)
    }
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
        containerColor = HomeLightPalette.surface,
        title = { Text("Creator profile", color = HomeLightPalette.ink, fontWeight = FontWeight.Bold) },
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
            color = HomeLightPalette.inkSecondary,
            fontSize = 12.sp
        )
        OutlinedTextField(
            value = displayName,
            onValueChange = onDisplayNameChange,
            modifier = Modifier.fillMaxWidth().testTag("local-profile-name"),
            singleLine = true,
            label = { Text("Display name") },
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = HomeLightPalette.ink,
                unfocusedTextColor = HomeLightPalette.ink,
                focusedBorderColor = HomeLightPalette.violet,
                unfocusedBorderColor = HomeLightPalette.border,
                focusedLabelColor = HomeLightPalette.violet,
                unfocusedLabelColor = HomeLightPalette.inkTertiary,
                cursorColor = HomeLightPalette.violet,
                focusedContainerColor = HomeLightPalette.surfaceMuted,
                unfocusedContainerColor = HomeLightPalette.surfaceMuted
            )
        )
        Text("Avatar color", color = HomeLightPalette.inkSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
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
