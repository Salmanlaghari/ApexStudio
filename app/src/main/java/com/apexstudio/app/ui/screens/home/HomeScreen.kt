package com.apexstudio.app.ui.screens.home

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import android.content.Intent
import android.provider.Settings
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
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apexstudio.app.data.amimport.AmImportStorage
import com.apexstudio.app.data.amimport.AmProjectImporter
import com.apexstudio.app.data.crashlog.CrashMarker
import com.apexstudio.app.data.picker.MediaMetadata
import com.apexstudio.app.data.picker.MediaPickerHelper
import com.apexstudio.app.data.picker.MediaPickerRequest
import com.apexstudio.app.data.picker.PickerMediaFilter
import com.apexstudio.app.data.picker.PickerMediaTab
import com.apexstudio.app.data.picker.projectAspectRatioFromMedia
import com.apexstudio.app.data.picker.PreviewStartupLatency
import com.apexstudio.app.data.picker.persistPickedMediaToAppStorage
import com.apexstudio.app.ui.screens.picker.CapCutMediaPickerDialog
import com.apexstudio.app.data.repository.CorruptProjectStoreException
import com.apexstudio.app.data.repository.MediaRepository
import com.apexstudio.app.data.repository.ProjectFileIO
import com.apexstudio.app.data.repository.ProjectRepository
import com.apexstudio.app.data.template.ShortsMusicDownloadResult
import com.apexstudio.app.data.template.ShortsMusicProgress
import com.apexstudio.app.data.template.ShortsMusicRepository
import com.apexstudio.app.data.template.ApexTemplate
import com.apexstudio.app.data.template.ApexTemplateCatalog
import com.apexstudio.app.data.template.ApexTemplateProjectFactory
import com.apexstudio.app.data.template.v2.ApexTemplates1000
import com.apexstudio.app.data.template.ShortsTemplateCatalog
import com.apexstudio.app.data.template.ShortsTemplateProjectFactory
import com.apexstudio.app.data.template.TemplateCatalogRepository
import com.apexstudio.app.data.template.TemplateEngine
import com.apexstudio.app.data.template.TemplateSlotMedia
import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.domain.model.Project
import com.apexstudio.app.ui.components.GlassCard
import com.apexstudio.app.ui.screens.settings.LocalCreatorProfile
import com.apexstudio.app.ui.screens.settings.SettingsPreferences
import com.apexstudio.app.util.TimeFormat
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

@Composable
fun HomeScreen(
    onProjectOpen: (String) -> Unit,
    // Open the editor on a project with a Home tool entry workspace active.
    onOpenEditorTool: (projectId: String, entryWorkspace: String) -> Unit = { id, _ -> onProjectOpen(id) },
    shortsTemplateRequestId: String? = null,
    onShortsTemplateRequestConsumed: () -> Unit = {},
    apex512TemplateRequestId: String? = null,
    onApex512TemplateRequestConsumed: () -> Unit = {},
    slotTemplateRequestId: String? = null,
    slideshowOptions: com.apexstudio.app.data.template.SlideshowOptions? = null,
    onSlotTemplateRequestConsumed: () -> Unit = {},
    onOpenTemplates: () -> Unit = {},
    onOpenPacks: () -> Unit = {},
    onOpenProjects: () -> Unit = {},
    onOpenPresets: () -> Unit = {},
    onOpenCommunity: () -> Unit = {},
    createRequest: Int = 0,
    onCreateRequestConsumed: () -> Unit = {},
    // Community Use-now with no project: the NEXT newly created
    // project (and only that one) lands on the downloaded preset.
    communityCreatePending: Boolean = false,
    onCommunityCreateSettled: () -> Unit = {},
    libraryMode: Boolean = false
) {
    val context = LocalContext.current
    val repo = remember { MediaRepository }
    val projectRepo = remember { ProjectRepository(context) }
    val localProfileFlow = remember(context.applicationContext) {
        SettingsPreferences.localCreatorProfile(context)
    }
    val localProfile by localProfileFlow.collectAsState(initial = LocalCreatorProfile())
    var projects by remember { mutableStateOf<List<Project>>(emptyList()) }
    var savedProjectIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var projectToRename by remember { mutableStateOf<Project?>(null) }
    var projectToDelete by remember { mutableStateOf<Project?>(null) }
    var renameText by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    var searchOpen by remember { mutableStateOf(false) }
    var searchText by remember { mutableStateOf("") }
    var showAllProjects by remember { mutableStateOf(false) }
    // Entry workspace to activate in the editor once the picked media has
    // become a project (a Home tool tile, or Edit Photo). Null = plain edit.
    var pendingEntryWorkspace by remember { mutableStateOf<String?>(null) }
    // The picker-batch collector below is LaunchedEffect(Unit): read
    // the latest flag through updated state, not the first capture.
    val communityCreatePendingNow by androidx.compose.runtime.rememberUpdatedState(communityCreatePending)
    val onCommunityCreateSettledNow by androidx.compose.runtime.rememberUpdatedState(onCommunityCreateSettled)
    var activeShortsTemplateId by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }
    var activeApex512TemplateId by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }
    var activeSlotTemplateId by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }
    var pendingShortsTemplateId by remember { mutableStateOf<String?>(null) }
    var pendingShortsVideo by remember { mutableStateOf<MediaMetadata?>(null) }
    var isApplyingShortsTemplate by remember { mutableStateOf(false) }
    var shortsDownloadProgress by remember { mutableStateOf<ShortsMusicProgress?>(null) }
    var shortsApplyError by remember { mutableStateOf<String?>(null) }
    var shortsApplyCanRetry by remember { mutableStateOf(false) }
    var projectStoreError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        // DataStore read/JSON decoding must not block the first mobile frame.
        // flowOn only moves upstream work; collect remains on the UI dispatcher,
        // so keep the synchronous legacy fallback off that callback as well.
        projectRepo.loadAll().flowOn(Dispatchers.IO).collect { saved ->
            savedProjectIds = saved.mapTo(mutableSetOf()) { it.id }
            projects = resolveHomeProjects(saved, loadFallback = repo::loadProjects)
        }
    }

    // ---- .apexproj export / import (Beyond-Nova Phase 2) ----
    var pendingExportProject by remember { mutableStateOf<Project?>(null) }
    var projectFileMessage by remember { mutableStateOf<String?>(null) }
    val exportProjectLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        val project = pendingExportProject
        pendingExportProject = null
        if (uri != null && project != null) {
            scope.launch {
                val ok = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openOutputStream(uri)?.use { ProjectFileIO.writeZip(project, it) }
                            ?: error("no stream")
                    }.isSuccess
                }
                projectFileMessage = if (ok) {
                    "Exported '${project.name}' as an .apexproj file. It references " +
                        "${ProjectFileIO.mediaRefsOf(project).size} media file(s) (media is referenced, not embedded)."
                } else {
                    "Export failed — the file could not be written."
                }
            }
        }
    }
    val importProjectLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val result = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openInputStream(uri)?.use { ProjectFileIO.readZip(it) }
                    }.getOrNull() ?: ProjectFileIO.ImportResult.Error("The file could not be read")
                }
                projectFileMessage = when (result) {
                    is ProjectFileIO.ImportResult.Ok -> {
                        val saved = withContext(Dispatchers.IO) {
                            runCatching { projectRepo.saveProject(result.project) }.isSuccess
                        }
                        if (saved) {
                            "Imported '${result.project.name}' as a new project. It references " +
                                "${result.mediaRefs.size} media file(s) — clips whose files are not on this " +
                                "phone will need their media re-added."
                        } else {
                            "Import failed: the project could not be saved."
                        }
                    }
                    is ProjectFileIO.ImportResult.Error -> "Import failed: ${result.reason}"
                }
            }
        }
    }

    // ---- Import a project from another editor (.alight / .xml) ----
    // Free and fully on-device: the file is read here, mapped onto a
    // brand-new project, and an honest report says what came in, what
    // was matched approximately, and what was left out.
    var showImportChooser by remember { mutableStateOf(false) }
    var amImportBusy by remember { mutableStateOf(false) }
    var amImportReport by remember {
        mutableStateOf<Pair<Project, AmProjectImporter.ImportReport>?>(null)
    }
    val importAmProjectLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            amImportBusy = true
            scope.launch {
                val storage = AmImportStorage(context)
                val result = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openInputStream(uri)?.use { stream ->
                            AmProjectImporter.importStream(
                                stream,
                                storage,
                                System.currentTimeMillis()
                            )
                        }
                    }.getOrNull()
                        ?: AmProjectImporter.Result.Error("The file could not be read.")
                }
                amImportBusy = false
                when (result) {
                    is AmProjectImporter.Result.Ok -> {
                        val saved = withContext(Dispatchers.IO) {
                            runCatching { projectRepo.saveProject(result.project) }.isSuccess
                        }
                        if (saved) {
                            amImportReport = result.project to result.report
                        } else {
                            withContext(Dispatchers.IO) { storage.cleanup() }
                            projectFileMessage =
                                "Import failed: the project could not be saved."
                        }
                    }
                    is AmProjectImporter.Result.Error -> {
                        withContext(Dispatchers.IO) { storage.cleanup() }
                        projectFileMessage = "Import failed: ${result.reason}"
                    }
                }
            }
        }
    }

    val mediaPicker = remember { MediaPickerHelper(context) }
    val mediaImportProgress by mediaPicker.importProgress.collectAsState()
    var activePickerRequest by remember { mutableStateOf<MediaPickerRequest?>(null) }
    val cancelMediaSelection: () -> Unit = {
        pendingEntryWorkspace = null
        if (communityCreatePendingNow) onCommunityCreateSettledNow()
        if (activeShortsTemplateId != null) {
            activeShortsTemplateId = null
            onShortsTemplateRequestConsumed()
        }
        if (activeApex512TemplateId != null) {
            activeApex512TemplateId = null
            onApex512TemplateRequestConsumed()
        }
        if (activeSlotTemplateId != null) {
            activeSlotTemplateId = null
            onSlotTemplateRequestConsumed()
        }
    }
    mediaPicker.registerLaunchers(onCancelled = cancelMediaSelection)

    fun applyShortsTemplateToVideo(templateId: String, metadata: MediaMetadata) {
        val template = ShortsTemplateCatalog.byId(templateId)
        if (template == null) {
            shortsApplyError = "This Shorts template is no longer available."
            shortsApplyCanRetry = false
            return
        }
        if (isApplyingShortsTemplate) return
        pendingShortsTemplateId = templateId
        pendingShortsVideo = metadata
        shortsApplyError = null
        shortsDownloadProgress = null
        isApplyingShortsTemplate = true
        scope.launch {
            try {
                when (val result = ShortsMusicRepository.download(context, template.musicAssetId) { progress ->
                    scope.launch { shortsDownloadProgress = progress }
                }) {
                    is ShortsMusicDownloadResult.Success -> {
                        val durableVideoUri = persistPickedMediaToAppStorage(context, metadata.uri, metadata.name)
                        if (metadata.uri.startsWith("content:", ignoreCase = true) && durableVideoUri == metadata.uri) {
                            shortsApplyError = "ApexStudio couldn't make a permanent copy of this video. Choose a locally available video under 500 MB and try again."
                            shortsApplyCanRetry = false
                            return@launch
                        }
                        val videoClip = MediaClip(
                            id = UUID.randomUUID().toString(),
                            name = metadata.name,
                            uri = durableVideoUri,
                            durationMs = metadata.durationMs,
                            trimStartMs = 0L,
                            trimEndMs = metadata.durationMs,
                            thumbnail = null,
                            trackIndex = 0,
                            type = ClipType.VIDEO
                        )
                        val sourceName = metadata.name.substringBeforeLast('.')
                        val baseProject = repo.createProject(
                            name = "${template.name} · $sourceName",
                            clips = listOf(videoClip),
                            videoAspectRatio = metadata.sourceVideoAspectRatio
                        )
                        val readyProject = ShortsTemplateProjectFactory.apply(
                            baseProject,
                            template,
                            result.asset,
                            result.file
                        )
                        withContext(Dispatchers.IO) { projectRepo.saveProject(readyProject) }
                        metadata.selectionResultElapsedRealtimeMs?.let { selectedAt ->
                            PreviewStartupLatency.begin(readyProject.id, videoClip.id, selectedAt)
                        }
                        CrashMarker.mark(context, "HomeScreen: opening Shorts template ${readyProject.id}")
                        pendingShortsTemplateId = null
                        pendingShortsVideo = null
                        onProjectOpen(readyProject.id)
                    }
                    is ShortsMusicDownloadResult.Failed -> {
                        shortsApplyError = result.reason
                        shortsApplyCanRetry = result.canRetry
                    }
                }
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (error: CorruptProjectStoreException) {
                projectStoreError = error.message ?: "Saved projects could not be updated; existing data was preserved."
                pendingShortsTemplateId = null
                pendingShortsVideo = null
            } catch (error: Exception) {
                shortsApplyError = error.localizedMessage ?: "Music could not be verified."
                shortsApplyCanRetry = true
            } finally {
                isApplyingShortsTemplate = false
                shortsDownloadProgress = null
            }
        }
    }

    fun applyApexTemplateV2(template: com.apexstudio.app.data.template.v2.TemplateV2, metadata: MediaMetadata) {
        if (isApplyingShortsTemplate) return
        isApplyingShortsTemplate = true
        shortsApplyError = null
        scope.launch {
            try {
                val durableVideoUri = persistPickedMediaToAppStorage(context, metadata.uri, metadata.name)
                if (metadata.uri.startsWith("content:", ignoreCase = true) && durableVideoUri == metadata.uri) {
                    shortsApplyError = "ApexStudio couldn't make a permanent copy of this video. Choose a locally available video under 500 MB and try again."
                    shortsApplyCanRetry = false
                    return@launch
                }
                val videoClip = MediaClip(
                    id = java.util.UUID.randomUUID().toString(),
                    name = metadata.name,
                    uri = durableVideoUri,
                    durationMs = metadata.durationMs,
                    trimStartMs = 0L,
                    trimEndMs = metadata.durationMs,
                    thumbnail = null,
                    trackIndex = 0,
                    type = ClipType.VIDEO
                )
                val baseProject = repo.createProject(
                    name = template.name,
                    clips = listOf(videoClip),
                    videoAspectRatio = 16f / 9f
                )
                val readyProject = withContext(Dispatchers.IO) {
                    ApexTemplateProjectFactory.buildProjectV2(context, baseProject, videoClip, template)
                }
                withContext(Dispatchers.IO) { projectRepo.saveProject(readyProject) }
                CrashMarker.mark(context, "HomeScreen: opening v2 template ${readyProject.id}")
                onProjectOpen(readyProject.id)
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                shortsApplyError = error.localizedMessage ?: "Template nahi lag saka, dobara try karo."
                shortsApplyCanRetry = false
            } finally {
                isApplyingShortsTemplate = false
            }
        }
    }

    fun applyApex512Template(templateId: String, metadata: MediaMetadata) {
        val v2Template = ApexTemplates1000.ALL.firstOrNull { it.id == templateId }
        if (v2Template != null) { applyApexTemplateV2(v2Template, metadata); return }
        if (isApplyingShortsTemplate) return
        isApplyingShortsTemplate = true
        shortsApplyError = null
        scope.launch {
            try {
                val template = withContext(Dispatchers.IO) {
                    val packages = TemplateCatalogRepository.packages
                    val pkg = if (packages.isEmpty()) {
                        // Ensure the bundled fallback catalog is loaded so gallery
                        // templates can be applied without a Drive catalog URL / network.
                        TemplateCatalogRepository.loadCatalog(context)
                            .firstOrNull { it.id == templateId }
                    } else {
                        packages.firstOrNull { it.id == templateId }
                    }
                    pkg?.let { TemplateCatalogRepository.asApexTemplate(it) }
                }
                if (template == null) {
                    shortsApplyError = "Ye template ab available nahi."
                    shortsApplyCanRetry = false
                    return@launch
                }
                val durableVideoUri = persistPickedMediaToAppStorage(context, metadata.uri, metadata.name)
                if (metadata.uri.startsWith("content:", ignoreCase = true) && durableVideoUri == metadata.uri) {
                    shortsApplyError = "ApexStudio couldn't make a permanent copy of this video. Choose a locally available video under 500 MB and try again."
                    shortsApplyCanRetry = false
                    return@launch
                }
                val videoClip = MediaClip(
                    id = UUID.randomUUID().toString(),
                    name = metadata.name,
                    uri = durableVideoUri,
                    durationMs = metadata.durationMs,
                    trimStartMs = 0L,
                    trimEndMs = metadata.durationMs,
                    thumbnail = null,
                    trackIndex = 0,
                    type = ClipType.VIDEO
                )
                val baseProject = repo.createProject(
                    name = template.name,
                    clips = listOf(videoClip),
                    videoAspectRatio = template.aspectFloat
                )
                // Backdrop/music generation + wallpaper hashing is IO.
                val readyProject = withContext(Dispatchers.IO) {
                    ApexTemplateProjectFactory.buildProject(context, baseProject, videoClip, template)
                        .copy(watermarkEnabled = true)
                }
                withContext(Dispatchers.IO) { projectRepo.saveProject(readyProject) }
                CrashMarker.mark(context, "HomeScreen: opening 512 template ${readyProject.id}")
                onProjectOpen(readyProject.id)
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                shortsApplyError = error.localizedMessage ?: "Template nahi lag saka, dobara try karo."
                shortsApplyCanRetry = false
            } finally {
                isApplyingShortsTemplate = false
            }
        }
    }

    fun applySlotTemplate(templateId: String, metadataList: List<MediaMetadata>) {
        val baseTemplate = TemplateEngine.templates.firstOrNull { it.id == templateId } ?: return
        scope.launch {
            try {
                val videoPrefs = SettingsPreferences.videoSettings(context).first()
                val picked = metadataList.filter { it.type == ClipType.VIDEO || it.type == ClipType.IMAGE }
                val options = slideshowOptions ?: com.apexstudio.app.data.template.SlideshowOptions(
                    photoMs = videoPrefs.slideshowPhotoSec * 1000L,
                    zoom = videoPrefs.slideshowZoom
                )
                // Slideshow: jitni photos chuni, utne full-screen slots (1 bhi chalegi).
                val template = TemplateEngine.withSlideshowOptions(baseTemplate, options, picked.size)
                val media = withContext(Dispatchers.IO) {
                    picked.take(template.slots.size).map { meta ->
                        val durable = persistPickedMediaToAppStorage(context, meta.uri, meta.name)
                        TemplateSlotMedia(
                            uri = durable,
                            name = meta.name,
                            durationMs = meta.durationMs,
                            isImage = meta.type == ClipType.IMAGE,
                            aspect = if (meta.height > 0) {
                                val raw = meta.width.toFloat() / meta.height.toFloat()
                                if (meta.rotationDegrees % 180 != 0) 1f / raw else raw
                            } else template.aspectRatio
                        )
                    }
                }
                if (media.isEmpty()) {
                    shortsApplyError = "Koi photo/video nahi mili — dobara chuno."
                    return@launch
                }
                val blackUri = withContext(Dispatchers.IO) {
                    val dir = java.io.File(context.filesDir, "template-backgrounds").apply { mkdirs() }
                    val file = java.io.File(dir, "black.png")
                    run { // regenerate always: cheap, never reuse a truncated file
                        val bmp = android.graphics.Bitmap.createBitmap(64, 64, android.graphics.Bitmap.Config.ARGB_8888)
                        bmp.eraseColor(android.graphics.Color.BLACK)
                        file.outputStream().use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
                        bmp.recycle()
                    }
                    android.net.Uri.fromFile(file).toString()
                }
                val clips = TemplateEngine.buildClips(template, media, blackUri)
                val project = repo.createProject(
                    name = template.name,
                    clips = clips,
                    videoAspectRatio = template.aspectRatio
                ).copy(durationMs = template.totalDurationMs, watermarkEnabled = true)
                withContext(Dispatchers.IO) { projectRepo.saveProject(project) }
                CrashMarker.mark(context, "HomeScreen: opening slot template ${project.id}")
                if (options.addMusic) onOpenEditorTool(project.id, "music") else onProjectOpen(project.id)
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                shortsApplyError = error.localizedMessage ?: "Template nahi lag saka, dobara try karo."
                shortsApplyCanRetry = false
            }
        }
    }

    shortsApplyError?.let { error ->
        AlertDialog(
            onDismissRequest = { shortsApplyError = null },
            title = { Text("Template") },
            text = { Text(error) },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = { shortsApplyError = null }) { Text("Theek hai") }
            }
        )
    }

    LaunchedEffect(slotTemplateRequestId) {
        val requestedId = slotTemplateRequestId ?: return@LaunchedEffect
        if (TemplateEngine.templates.none { it.id == requestedId }) {
            shortsApplyError = "Ye template ab available nahi."
            shortsApplyCanRetry = false
        } else {
            activeSlotTemplateId = requestedId
            activePickerRequest = MediaPickerRequest(
                filter = PickerMediaFilter.ALL,
                initialTab = PickerMediaTab.VIDEOS
            )
        }
        onSlotTemplateRequestConsumed()
    }

    LaunchedEffect(apex512TemplateRequestId) {
        val requestedId = apex512TemplateRequestId ?: return@LaunchedEffect
        activeApex512TemplateId = requestedId
        activePickerRequest = MediaPickerRequest(
            filter = PickerMediaFilter.VIDEO_ONLY,
            initialTab = PickerMediaTab.VIDEOS,
            maxSelection = 1
        )
        onApex512TemplateRequestConsumed()
    }

    LaunchedEffect(shortsTemplateRequestId) {
        val requestedId = shortsTemplateRequestId ?: return@LaunchedEffect
        if (ShortsTemplateCatalog.byId(requestedId) == null) {
            shortsApplyError = "This Shorts template is no longer available."
            shortsApplyCanRetry = false
        } else {
            activeShortsTemplateId = requestedId
            activePickerRequest = MediaPickerRequest(
                filter = PickerMediaFilter.VIDEO_ONLY,
                initialTab = PickerMediaTab.VIDEOS,
                maxSelection = 1
            )
        }
        onShortsTemplateRequestConsumed()
    }

    var lastHandledPickGeneration by androidx.compose.runtime.saveable.rememberSaveable {
        androidx.compose.runtime.mutableLongStateOf(0L)
    }
    LaunchedEffect(Unit) {
        mediaPicker.pickedMediaBatch.collect { batch ->
            val metadataList = batch.media
            if (metadataList.isEmpty()) {
                // No-op: this is the picker's initial StateFlow value,
                // replayed when HomeScreen composes fresh after the
                // Templates overlay closes. Clearing the pending
                // template here ate the request before the picker
                // returned (Beat Montage: video picked, template never
                // applied, plain project opened). A real picker
                // cancel clears via onCancelled in registerLaunchers.
            } else if (com.apexstudio.app.data.picker.shouldHandlePickedBatch(
                    batch, lastHandledPickGeneration
                )
            ) {
                lastHandledPickGeneration = batch.generation
                val requestedSlotTemplateId = activeSlotTemplateId
                if (requestedSlotTemplateId != null) {
                    activeSlotTemplateId = null
                    onSlotTemplateRequestConsumed()
                    applySlotTemplate(requestedSlotTemplateId, metadataList)
                    return@collect
                }
                val requestedApex512Id = activeApex512TemplateId
                if (requestedApex512Id != null) {
                    activeApex512TemplateId = null
                    onApex512TemplateRequestConsumed()
                    val selectedVideo = metadataList.singleOrNull()?.takeIf { it.type == ClipType.VIDEO }
                    if (selectedVideo == null) {
                        shortsApplyError = "1000+ template ke liye ek video chuno."
                        shortsApplyCanRetry = false
                    } else {
                        applyApex512Template(requestedApex512Id, selectedVideo)
                    }
                    return@collect
                }
                val requestedTemplateId = activeShortsTemplateId
                if (requestedTemplateId != null) {
                    activeShortsTemplateId = null
                    onShortsTemplateRequestConsumed()
                    val selectedVideo = metadataList.singleOrNull()?.takeIf { it.type == ClipType.VIDEO }
                    if (selectedVideo == null) {
                        shortsApplyError = "Choose exactly one video to use this Shorts template."
                        shortsApplyCanRetry = false
                    } else {
                        applyShortsTemplateToVideo(requestedTemplateId, selectedVideo)
                    }
                    return@collect
                }
                val pickedClips = metadataList.map { meta ->
                    meta to MediaClip(
                        id = UUID.randomUUID().toString(),
                        name = meta.name,
                        uri = meta.uri,
                        durationMs = meta.durationMs,
                        trimStartMs = 0L,
                        trimEndMs = meta.durationMs,
                        thumbnail = null,
                        trackIndex = if (meta.type == ClipType.VIDEO || meta.type == ClipType.IMAGE) 0 else 1,
                        type = meta.type
                    )
                }
                val clips = pickedClips.map { it.second }
                val firstSelectedVideo = pickedClips.firstOrNull { it.first.type == ClipType.VIDEO }
                val projectName = metadataList.first().name.substringBeforeLast('.')
                // Normal Add Video and AI Add Video share this project-creation path.
                // Persist source geometry before video decode; still-only projects use the
                // image display aspect so their portrait/landscape shell is correct too.
                val sourceAspect = projectAspectRatioFromMedia(metadataList)
                val newProject = repo.createProject(
                    name = projectName,
                    clips = clips,
                    videoAspectRatio = sourceAspect
                )

                try {
                    projectRepo.saveProject(newProject)
                } catch (error: CorruptProjectStoreException) {
                    projectStoreError = error.message ?: "Saved projects could not be updated; existing data was preserved."
                    pendingEntryWorkspace = null
                    return@collect
                }
                val selectionTimeMs = firstSelectedVideo?.first?.selectionResultElapsedRealtimeMs
                val firstVideoClip = firstSelectedVideo?.second
                if (selectionTimeMs != null && firstVideoClip != null) {
                    PreviewStartupLatency.begin(newProject.id, firstVideoClip.id, selectionTimeMs)
                }
                CrashMarker.mark(context, "HomeScreen: opening project ${newProject.id}")
                val entryWorkspace = pendingEntryWorkspace
                pendingEntryWorkspace = null
                when {
                    entryWorkspace != null -> {
                        if (communityCreatePendingNow) onCommunityCreateSettledNow()
                        onOpenEditorTool(newProject.id, entryWorkspace)
                    }
                    communityCreatePendingNow -> {
                        onCommunityCreateSettledNow()
                        onOpenEditorTool(newProject.id, "community-download")
                    }
                    else -> onProjectOpen(newProject.id)
                }
            }
        }
    }

    fun openEditorFor(mediaType: ClipType) {
        val filter = if (mediaType == ClipType.IMAGE) {
            PickerMediaFilter.PHOTO_ONLY
        } else {
            PickerMediaFilter.ALL
        }
        activePickerRequest = MediaPickerRequest(
            filter = filter,
            initialTab = if (mediaType == ClipType.IMAGE) PickerMediaTab.PHOTOS else PickerMediaTab.VIDEOS
        )
    }

    /**
     * Prince, 11 Dec 2026: New Video / Smart Tools must ALWAYS start
     * fresh — never reopen the recent/draft project. Drafts open only
     * when tapped in the Projects list. So editor tools pick a video
     * first and open their panel on the brand-new project.
     */
    fun openHomeTool(tool: HomeTool) {
        when (tool.action) {
            HomeToolAction.TEMPLATES -> onOpenTemplates()
            HomeToolAction.PACKS -> onOpenPacks()
            HomeToolAction.IMPORT_PROJECT -> showImportChooser = true
            HomeToolAction.PRESETS -> onOpenPresets()
            HomeToolAction.COMMUNITY -> onOpenCommunity()
            HomeToolAction.PHOTO_EDITOR -> {
                pendingEntryWorkspace = "photo-edit"
                openEditorFor(ClipType.IMAGE)
            }
            HomeToolAction.EDITOR_TOOL -> {
                val entryWorkspace = tool.entryWorkspace ?: return
                if (entryWorkspace == "stock") {
                    // Prince bug fix: Free Stock must open the library
                    // directly — no Gallery / project pick first. Start a
                    // fresh empty project and land in the stock library;
                    // downloaded items import straight into the editor.
                    val stockProject = repo.createProject(
                        name = "Free Stock",
                        clips = emptyList(),
                        videoAspectRatio = 9f / 16f
                    )
                    scope.launch {
                        try {
                            projectRepo.saveProject(stockProject)
                            onOpenEditorTool(stockProject.id, "stock")
                        } catch (error: CorruptProjectStoreException) {
                            projectStoreError = error.message
                                ?: "Saved projects could not be updated; existing data was preserved."
                        }
                    }
                    return
                }
                pendingEntryWorkspace = entryWorkspace
                openEditorFor(ClipType.VIDEO)
            }
        }
    }

    ApexHomeContent(
        projects = projects,
        savedProjectIds = savedProjectIds,
        searchOpen = searchOpen,
        searchText = searchText,
        showAllProjects = showAllProjects,
        onSearchOpen = { searchOpen = !searchOpen },
        onSearchChange = { searchText = it; showAllProjects = it.isNotBlank() },
        onNotifications = {
            val settingsIntent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            runCatching { context.startActivity(settingsIntent) }.onFailure {
                context.startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                        .setData(android.net.Uri.fromParts("package", context.packageName, null))
                )
            }
        },
        onCreateVideo = {
            pendingEntryWorkspace = null
            openEditorFor(ClipType.VIDEO)
        },
        onCreatePhoto = {
            // Edit Photo: pick a photo, then land in the editor's real
            // photo-edit panel (crop/adjust/filters) on that photo clip.
            pendingEntryWorkspace = "photo-edit"
            openEditorFor(ClipType.IMAGE)
        },
        onTool = ::openHomeTool,
        onOpenProjects = onOpenProjects,
        createRequest = createRequest,
        onCreateRequestConsumed = onCreateRequestConsumed,
        libraryMode = libraryMode,
        onOpenProject = { onProjectOpen(it.id) },
        onRenameProject = { project ->
            renameText = project.name
            projectToRename = project
        },
        onDuplicateProject = { project ->
            val existingNames = projects.map { it.name }.toSet()
            scope.launch {
                try {
                    val created = withContext(Dispatchers.IO) {
                        val stored = projectRepo.findById(project.id) ?: return@withContext null
                        val copy = duplicateHomeProject(stored, existingNames = existingNames)
                        projectRepo.saveProject(copy)
                        copy
                    }
                    if (created != null) {
                        android.widget.Toast.makeText(
                            context,
                            "Duplicated as \"${created.name}\"",
                            android.widget.Toast.LENGTH_SHORT
                        ).show()
                    }
                } catch (error: CorruptProjectStoreException) {
                    projectStoreError = error.message
                        ?: "Saved projects could not be updated; existing data was preserved."
                }
            }
        },
        onDeleteProject = { projectToDelete = it },
        onExportProject = { project ->
            pendingExportProject = project
            exportProjectLauncher.launch(
                project.name.replace(Regex("[^A-Za-z0-9 _-]"), "").trim().ifBlank { "project" } + ".apexproj"
            )
        },
        onImportProject = { showImportChooser = true },
        onShowAll = { showAllProjects = !showAllProjects },
        localProfile = localProfile,
        onSaveLocalProfile = { profile -> SettingsPreferences.setLocalCreatorProfile(context, profile) }
    )

    if (isApplyingShortsTemplate) {
        val progress = shortsDownloadProgress
        val fraction = progress?.takeIf { it.totalBytes > 0L }
            ?.let { (it.doneBytes.toFloat() / it.totalBytes.toFloat()).coerceIn(0f, 1f) }
        AlertDialog(
            onDismissRequest = {},
            title = { Text("Preparing your Short") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Downloading and verifying the licensed music before adding it to your timeline.")
                    if (fraction == null) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp))
                    } else {
                        LinearProgressIndicator(progress = fraction, modifier = Modifier.fillMaxWidth())
                        Text(
                            "${String.format(java.util.Locale.US, "%.1f", progress!!.doneBytes / (1024f * 1024f))} / " +
                                "${String.format(java.util.Locale.US, "%.1f", progress.totalBytes / (1024f * 1024f))} MB"
                        )
                    }
                }
            },
            confirmButton = {}
        )
    }

    projectStoreError?.let { errorMessage ->
        AlertDialog(
            onDismissRequest = { projectStoreError = null },
            title = { Text("Saved projects were not changed") },
            text = { Text(errorMessage) },
            confirmButton = {
                TextButton(onClick = { projectStoreError = null }) { Text("OK") }
            }
        )
    }

    projectFileMessage?.let { message ->
        AlertDialog(
            onDismissRequest = { projectFileMessage = null },
            title = { Text("Project file") },
            text = { Text(message) },
            confirmButton = {
                TextButton(onClick = { projectFileMessage = null }) { Text("OK") }
            }
        )
    }

    CapCutMediaPickerDialog(
        request = activePickerRequest,
        onDismiss = {
            activePickerRequest = null
            cancelMediaSelection()
        },
        onConfirm = { uris, originalQuality ->
            val req = activePickerRequest ?: return@CapCutMediaPickerDialog
            activePickerRequest = null
            mediaPicker.importSelectedUris(
                ownerScope = scope,
                uris = uris,
                originalQuality = originalQuality,
                filter = req.filter
            )
        },
        onStockFilePicked = { file, _, _ ->
            val req = activePickerRequest ?: return@CapCutMediaPickerDialog
            activePickerRequest = null
            mediaPicker.importSelectedUris(
                ownerScope = scope,
                uris = listOf(android.net.Uri.fromFile(file)),
                originalQuality = true,
                filter = req.filter
            )
        }
    )

    if (mediaImportProgress.running) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text("Importing media") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(mediaImportProgress.text)
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                TextButton(onClick = { mediaPicker.cancelImport() }) { Text("Cancel") }
            }
        )
    }

    if (showImportChooser) {
        AlertDialog(
            onDismissRequest = { showImportChooser = false },
            title = { Text("Import a project") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Which kind of project file do you have?")
                    TextButton(onClick = {
                        showImportChooser = false
                        importProjectLauncher.launch(
                            arrayOf("application/zip", "application/octet-stream")
                        )
                    }) {
                        Text("ApexStudio project (.apexproj)")
                    }
                    TextButton(onClick = {
                        showImportChooser = false
                        importAmProjectLauncher.launch(
                            arrayOf(
                                "application/zip", "application/octet-stream",
                                "application/xml", "text/xml", "text/plain"
                            )
                        )
                    }) {
                        Text("Other editor project (.alight or .xml)")
                    }
                    Text(
                        "Either way it becomes a new project on this phone. " +
                            "Nothing is uploaded and nothing you have is changed."
                    )
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showImportChooser = false }) { Text("Cancel") }
            }
        )
    }

    if (amImportBusy) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text("Bringing in your project") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        "Reading the file on this phone and building a new " +
                            "project from it. Nothing is uploaded."
                    )
                    CircularProgressIndicator(modifier = Modifier.size(24.dp))
                }
            },
            confirmButton = {}
        )
    }

    amImportReport?.let { (project, report) ->
        AmImportReportDialog(
            projectName = project.name,
            report = report,
            onOpenProject = {
                amImportReport = null
                onProjectOpen(project.id)
            },
            onDismiss = { amImportReport = null }
        )
    }

    shortsApplyError?.let { errorMessage ->
        val retryTemplateId = pendingShortsTemplateId
        val retryVideo = pendingShortsVideo
        AlertDialog(
            onDismissRequest = {
                shortsApplyError = null
                pendingShortsTemplateId = null
                pendingShortsVideo = null
            },
            title = { Text("Could not prepare template") },
            text = { Text(errorMessage) },
            confirmButton = {
                if (shortsApplyCanRetry && retryTemplateId != null && retryVideo != null) {
                    TextButton(onClick = {
                        shortsApplyError = null
                        applyShortsTemplateToVideo(retryTemplateId, retryVideo)
                    }) { Text("Retry download") }
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    shortsApplyError = null
                    pendingShortsTemplateId = null
                    pendingShortsVideo = null
                }) { Text("Cancel") }
            }
        )
    }

    projectToRename?.let { project ->
        RenameProjectDialog(
            projectName = renameText,
            onNameChange = { renameText = it },
            onDismiss = { projectToRename = null },
            onConfirm = { enteredName ->
                val newName = renameHomeProject(project, enteredName)?.name
                if (newName != null) {
                    scope.launch {
                        try {
                            withContext(Dispatchers.IO) {
                                projectRepo.findById(project.id)?.let { stored ->
                                    projectRepo.saveProject(stored.copy(name = newName))
                                }
                            }
                            projectToRename = null
                        } catch (error: CorruptProjectStoreException) {
                            projectToRename = null
                            projectStoreError = error.message ?: "Saved projects could not be updated; existing data was preserved."
                        }
                    }
                }
            }
        )
    }
    projectToDelete?.let { project ->
        DeleteProjectDialog(
            projectName = project.name,
            onDismiss = { projectToDelete = null },
            onConfirm = {
                scope.launch {
                    try {
                        withContext(Dispatchers.IO) { projectRepo.deleteProject(project.id) }
                        projectToDelete = null
                    } catch (error: CorruptProjectStoreException) {
                        projectToDelete = null
                        projectStoreError = error.message ?: "Saved projects could not be updated; existing data was preserved."
                    }
                }
            }
        )
    }
}

private const val PROJECTS_SECTION_INDEX = 4

@Composable
internal fun DashboardHeader(onOpenSettings: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().testTag("dashboard-header"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("YOUR CREATIVE WORKSPACE", color = MaterialTheme.colorScheme.primary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            Text("ApexStudio", color = MaterialTheme.colorScheme.onSurface, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold)
            Text("Make every frame yours.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
        }
        IconButton(
            onClick = onOpenSettings,
            modifier = Modifier.size(48.dp).clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant).testTag("dashboard-settings")
        ) {
            Icon(Icons.Default.Settings, contentDescription = "Settings", tint = MaterialTheme.colorScheme.onSurface)
        }
    }
}

/**
 * Prefer persisted projects, falling back to bundled/demo projects for first run.
 * [loadFallback] is synchronous and may do work, so always execute it off the
 * caller (HomeScreen's collector) dispatcher.
 */
internal suspend fun resolveHomeProjects(
    savedProjects: List<Project>,
    ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    loadFallback: () -> List<Project>,
): List<Project> = if (savedProjects.isNotEmpty()) {
    savedProjects
} else {
    withContext(ioDispatcher) { loadFallback() }
}

/** Choose the most recently edited saved main-track video project for Home's AI entry. */
internal fun latestSavedVideoProjectId(projects: List<Project>, savedProjectIds: Set<String>): String? =
    projects.asSequence()
        .filter { it.id in savedProjectIds }
        .filter { project -> project.clips.any { clip ->
            clip.type == ClipType.VIDEO && clip.trackIndex == 0 && clip.uri.isNotBlank()
        } }
        .maxByOrNull { it.lastEditedMs }
        ?.id

@Composable
internal fun DashboardEditorEntries(
    onImageEditing: () -> Unit,
    onVideoEditor: () -> Unit
) {
    val fontScale = LocalDensity.current.fontScale.coerceAtLeast(1f)
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        if (maxWidth < 380.dp * fontScale) {
            Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DashboardEditorEntry(
                    title = "Image Editing Session",
                    subtitle = "Choose a photo to edit",
                    icon = Icons.Default.Image,
                    testTag = "dashboard-image-editing-session",
                    modifier = Modifier.fillMaxWidth(),
                    onClick = onImageEditing
                )
                DashboardEditorEntry(
                    title = "Video Editor",
                    subtitle = "Choose a video to edit",
                    icon = Icons.Default.Movie,
                    testTag = "dashboard-video-editor",
                    modifier = Modifier.fillMaxWidth(),
                    onClick = onVideoEditor
                )
            }
        } else {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                DashboardEditorEntry(
                    title = "Image Editing Session",
                    subtitle = "Choose a photo to edit",
                    icon = Icons.Default.Image,
                    testTag = "dashboard-image-editing-session",
                    modifier = Modifier.weight(1f),
                    onClick = onImageEditing
                )
                DashboardEditorEntry(
                    title = "Video Editor",
                    subtitle = "Choose a video to edit",
                    icon = Icons.Default.Movie,
                    testTag = "dashboard-video-editor",
                    modifier = Modifier.weight(1f),
                    onClick = onVideoEditor
                )
            }
        }
    }
}

@Composable
private fun DashboardEditorEntry(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    testTag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    GlassCard(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag(testTag),
        cornerRadius = 20.dp,
        contentPadding = PaddingValues(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(title, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun NewProjectHero(enabled: Boolean, onCreate: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 164.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(
                Brush.linearGradient(
                    listOf(
                        MaterialTheme.colorScheme.background,
                        MaterialTheme.colorScheme.secondary.copy(alpha = 0.58f),
                        MaterialTheme.colorScheme.surface
                    )
                )
            )
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
                shape = RoundedCornerShape(24.dp)
            )
            .clickable(enabled = enabled, onClick = onCreate)
            .testTag("dashboard-new-project")
            .padding(20.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.3f),
                                Color.Transparent
                            )
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(
                                listOf(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.secondary)
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Default.Add,
                        null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "Create New Project",
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 22.sp
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    "CREATE • EDIT • SHARE",
                    color = MaterialTheme.colorScheme.primary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    "Start with video, photos, or both.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp
                )
            }
            Icon(
                Icons.Default.ChevronRight,
                null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        fontWeight = FontWeight.Bold,
        fontSize = 13.sp,
        modifier = Modifier.padding(start = 4.dp, top = 4.dp)
    )
}

@Composable
internal fun ProjectsShortcut(projectCount: Int, onClick: () -> Unit) {
    GlassCard(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).testTag("dashboard-projects-shortcut"),
        cornerRadius = 16.dp,
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(Icons.Default.FolderOpen, null, tint = MaterialTheme.colorScheme.primary)
            Column(Modifier.weight(1f)) {
                Text("Your Projects", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Text("$projectCount projects available", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
            }
            Text("View", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            Icon(Icons.Default.ChevronRight, null, tint = MaterialTheme.colorScheme.primary)
        }
    }
}

internal fun renameHomeProject(project: Project, enteredName: String): Project? =
    enteredName.trim().takeIf(String::isNotEmpty)?.let { project.copy(name = it) }

internal fun duplicateHomeProject(
    project: Project,
    newId: String = UUID.randomUUID().toString(),
    nowMs: Long = System.currentTimeMillis(),
    existingNames: Set<String> = emptySet()
): Project {
    val stripped = project.name.trim()
        .replace(Regex("\\s+Copy(?:\\s+\\d+)?$"), "")
        .trim()
        .ifBlank { "Project" }
    val normalizedExisting = existingNames.map { it.trim().lowercase() }.toSet()
    var candidate = "$stripped Copy"
    var index = 2
    while (candidate.lowercase() in normalizedExisting) {
        candidate = "$stripped Copy $index"
        index++
    }
    return project.copy(
        id = newId,
        name = candidate,
        lastEditedMs = nowMs
    )
}

@Composable
internal fun RenameProjectDialog(
    projectName: String,
    onNameChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    AlertDialog(
        modifier = Modifier.testTag("home-rename-project-dialog"),
        onDismissRequest = onDismiss,
        title = { Text("Rename project") },
        text = {
            OutlinedTextField(
                value = TextFieldValue(
                    text = projectName,
                    selection = TextRange(projectName.length)
                ),
                onValueChange = { onNameChange(it.text) },
                label = { Text("Project name") },
                singleLine = true
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(projectName) }, enabled = projectName.trim().isNotEmpty()) {
                Text("Save name")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
internal fun DeleteProjectDialog(
    projectName: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        modifier = Modifier.testTag("home-delete-project-dialog"),
        onDismissRequest = onDismiss,
        title = { Text("Delete project?") },
        text = { Text("\"$projectName\" and its saved editing data will be deleted. This cannot be undone.") },
        confirmButton = { TextButton(onClick = onConfirm) { Text("Delete project") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
internal fun ProjectRow(
    project: Project,
    onOpen: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    canManage: Boolean = true
) {
    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen),
        cornerRadius = 16.dp,
        contentPadding = PaddingValues(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(MaterialTheme.colorScheme.secondary, MaterialTheme.colorScheme.primary)
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Default.Movie,
                    null,
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(24.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    project.name,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(3.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Default.Schedule,
                        null,
                        tint = MaterialTheme.colorScheme.outline,
                        modifier = Modifier.size(11.dp)
                    )
                    Spacer(Modifier.width(3.dp))
                    Text(
                        TimeFormat.msToShort(project.durationMs),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 10.sp
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .border(
                            1.dp,
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.4f),
                            RoundedCornerShape(6.dp)
                        )
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        project.resolution,
                        color = MaterialTheme.colorScheme.primary,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(Modifier.height(3.dp))
                Text(
                    "${project.fps}fps",
                    color = MaterialTheme.colorScheme.tertiary,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold
                )
                if (canManage) {
                    Row {
                        IconButton(
                            onClick = onRename,
                            modifier = Modifier.size(40.dp).testTag("home-project-rename-${project.id}")
                        ) {
                            Icon(Icons.Default.Edit, contentDescription = "Rename ${project.name}", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(
                            onClick = onDelete,
                            modifier = Modifier.size(40.dp).testTag("home-project-delete-${project.id}")
                        ) {
                            Icon(Icons.Default.DeleteOutline, contentDescription = "Delete ${project.name}", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}
