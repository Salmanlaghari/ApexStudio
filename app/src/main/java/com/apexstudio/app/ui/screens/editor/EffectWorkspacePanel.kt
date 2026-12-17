package com.apexstudio.app.ui.screens.editor

import android.net.Uri
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.onClick
import androidx.compose.foundation.Image
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.apexstudio.app.data.engine.RangeTimeOperation
import com.apexstudio.app.data.engine.RangeTimeRenderer
import com.apexstudio.app.data.engine.RangeTimeRenderResult
import com.apexstudio.app.data.effect.WorkspaceFilterThumbnailGenerator
import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.domain.model.ClipTimeMapping
import com.apexstudio.app.domain.model.SourceRangeMs
import com.apexstudio.app.domain.model.WorkspaceEffect
import com.apexstudio.app.domain.model.hasValidParameters
import com.apexstudio.app.domain.model.WorkspaceEffectPresets
import com.apexstudio.app.domain.model.WorkspaceFilterPresets
import com.apexstudio.app.presentation.viewmodel.*
import com.apexstudio.app.ui.theme.EditorPalette
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.io.File

internal enum class WorkspaceCategory(val label: String) {
    STACK("On this clip"), NODE_GRAPH("Node graph"), FEATURED("Featured"), FILTERS("Filters"),
    VISUAL("Visual"), VFX("VFX"), SPLIT("Split screen"),
    TIME("Actions"), TRANSITIONS("Transitions")
}

private data class WorkspacePresetChoice(val id: String, val label: String, val description: String)

/** Converts the live project playhead (or state fallback) to this clip's clamped source time. */
internal fun sourceTimeAtProjectPlayhead(
    clips: List<MediaClip>,
    clip: MediaClip,
    liveProjectTimeMs: Long?,
    fallbackProjectTimeMs: Long,
): Long {
    val projectTimeMs = liveProjectTimeMs?.takeIf { it >= 0L } ?: fallbackProjectTimeMs
    val projectClips = clips.ifEmpty { listOf(clip) }
    return ClipTimeMapping.sourceAtProjectTime(projectClips, clip, projectTimeMs)
        .coerceIn(clip.trimStartMs, clip.trimEndMs)
}

/** A contextual bottom workspace, not a replacement for the established editor layout. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
internal fun EffectWorkspacePanel(
    projectId: String,
    originalClip: MediaClip,
    vm: EditorViewModel,
    isPlaying: Boolean,
    onPreviewClip: (MediaClip) -> Unit,
    onSeekSource: (Long) -> Unit,
    onTogglePlayback: () -> Unit,
    onDismiss: () -> Unit,
    openTimeActions: Boolean = false,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val thumbnails by vm.thumbnails.collectAsStateWithLifecycle()
    var effectSamples by remember(originalClip.id) { mutableStateOf<Map<String, ImageBitmap>>(emptyMap()) }
    val filterSampleSource = thumbnails[originalClip.id]?.firstOrNull()?.second
    val sampleIds = remember {
        listOf(
            WorkspaceEffectPresets.MONO, WorkspaceEffectPresets.WARM, WorkspaceEffectPresets.PIXELATE,
            WorkspaceEffectPresets.CARTOON, WorkspaceEffectPresets.BUBBLE, WorkspaceEffectPresets.HEARTS,
            WorkspaceEffectPresets.HEARTBEAT, WorkspaceEffectPresets.ICE, WorkspaceEffectPresets.SPLIT_2,
            WorkspaceEffectPresets.SPLIT_3, WorkspaceEffectPresets.VFX_CHROMATIC_SPLIT,
            WorkspaceEffectPresets.VFX_SCAN_GLITCH, WorkspaceEffectPresets.VFX_LIGHT_LEAK,
            WorkspaceEffectPresets.VFX_VIGNETTE, WorkspaceEffectPresets.VFX_EDGE_GLOW,
            WorkspaceEffectPresets.DASH_MAGNIFIER
        ) + WorkspaceFilterPresets.all.map { it.id }
    }
    LaunchedEffect(originalClip.id, filterSampleSource) {
        effectSamples = WorkspaceFilterThumbnailGenerator.generate(context, filterSampleSource, sampleIds)
    }
    val editorState by vm.state.collectAsStateWithLifecycle()
    val targetReason = workspaceApplyTargetReason(projectId, editorState.project, editorState.selectedClipId, originalClip)
    val livePlayerPositionMs by vm.playerPositionFlow.collectAsStateWithLifecycle(
        initialValue = editorState.currentTimeMs,
    )
    var category by remember(originalClip.id, openTimeActions) {
        mutableStateOf(if (openTimeActions) WorkspaceCategory.TIME else WorkspaceCategory.VISUAL)
    }
    var range by remember(originalClip) { mutableStateOf(WorkspaceRange.full(originalClip)) }
    var playbackRangeStart by remember(originalClip.id) { mutableStateOf<Long?>(null) }
    var heldEffectStart by remember { mutableStateOf<Long?>(null) }
    var beforeHold by remember { mutableStateOf<Pair<String?, WorkspaceRange>?>(null) }
    var visualId by remember { mutableStateOf<String?>(null) }
    // Draft of the clip's effect stack ("Effects on this clip"). Hoisted here so
    // switching tabs never loses it, and the Visual tab previews/applies on top
    // of the same list — one stack, one commit boundary.
    var stackDraft by remember(originalClip) { mutableStateOf(originalClip.workspaceEffects) }
    // Dash Magnifier manual controls for the Visual-tab draft preview.
    var dashDraft by remember(originalClip.id) {
        mutableStateOf(
            originalClip.workspaceEffects.firstOrNull {
                it.id == WorkspaceEffectPresets.DASH_MAGNIFIER
            } ?: WorkspaceEffect(WorkspaceEffectPresets.DASH_MAGNIFIER, 0L, 1L)
        )
    }
    // Draft of the clip mask, edited as the mask node in the node graph.
    // Hoisted beside stackDraft so tab switches keep one preview truth.
    var maskDraft by remember(originalClip) { mutableStateOf(originalClip.mask) }
    var intensity by remember(originalClip.id) { mutableFloatStateOf(1f) }
    var rendered by remember { mutableStateOf<RangeTimeRenderResult?>(null) }
    var timeOperation by remember { mutableStateOf<RangeTimeOperation?>(null) }
    var renderJob by remember { mutableStateOf<Job?>(null) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    val ownedFiles = remember { mutableSetOf<String>() }
    DisposableEffect(Unit) {
        onDispose {
            renderJob?.cancel()
            // Only unpublished temporary outputs created by THIS workspace are removed.
            ownedFiles.forEach { uri -> Uri.parse(uri).path?.let { File(it).delete() } }
        }
    }

    fun visualPreview(
        id: String? = visualId,
        previewRange: WorkspaceRange = range,
        previewIntensity: Float = intensity
    ): MediaClip = id?.let { selectedId ->
        // Never preview a 17th effect that Apply/export would reject.
        if (stackDraft.size >= com.apexstudio.app.domain.model.EffectStack.MAX_EFFECTS_PER_CLIP) {
            return originalClip.copy(workspaceEffects = stackDraft, mask = maskDraft)
        }
        originalClip.copy(mask = maskDraft, workspaceEffects = stackDraft + WorkspaceEffect(
            id = selectedId,
            startMs = previewRange.startMs,
            endMs = previewRange.endMs,
            intensity = if (selectedId == WorkspaceEffectPresets.DASH_MAGNIFIER) {
                1f
            } else {
                previewIntensity
            },
            dashFactor = dashDraft.dashFactor,
            dashVertical = dashDraft.dashVertical,
            dashHorizontal = dashDraft.dashHorizontal,
            dashBlur = dashDraft.dashBlur
        ))
    } ?: originalClip.copy(workspaceEffects = stackDraft, mask = maskDraft)

    fun resetPreview() {
        vm.setPlaying(false)
        visualId = null
        playbackRangeStart = null
        heldEffectStart = null
        beforeHold = null
        range = WorkspaceRange.full(originalClip)
        stackDraft = originalClip.workspaceEffects
        maskDraft = originalClip.mask
        rendered = null
        timeOperation = null
        message = null
        onPreviewClip(originalClip)
        onSeekSource(originalClip.trimStartMs)
    }

    fun sourceTimeAtPlayhead(): Long {
        val clips = editorState.project?.clips.orEmpty().ifEmpty { listOf(originalClip) }
        return sourceTimeAtProjectPlayhead(
            clips = clips,
            clip = originalClip,
            liveProjectTimeMs = livePlayerPositionMs,
            fallbackProjectTimeMs = editorState.currentTimeMs,
        )
    }

    fun selectVisual(id: String) {
        // Same live-preview rule as filters: play through the range
        // so the effect is seen on moving video, not a stale frame.
        vm.setPlaying(true)
        playbackRangeStart = null
        if (id == WorkspaceEffectPresets.DASH_MAGNIFIER) {
            // Segment at the playhead, a few seconds, user-trimmable —
            // never a forced full-clip default.
            val (startMs, endMs) = com.apexstudio.app.domain.model.DashMagnifier
                .rangeAtPlayhead(originalClip, sourceTimeAtPlayhead())
            range = WorkspaceRange(startMs, endMs)
        }
        visualId = id
        rendered = null
        timeOperation = null
        message = if (stackDraft.size >= com.apexstudio.app.domain.model.EffectStack.MAX_EFFECTS_PER_CLIP) {
            "This clip already has 16 effects. Remove one in 'On this clip' to add another."
        } else "Preview only · Apply saves this range effect"
        onPreviewClip(visualPreview(id = id))
        onSeekSource(range.startMs)
    }

    fun startHeldEffect(id: String) {
        if (busy || rendered != null) return
        val start = sourceTimeAtPlayhead().coerceAtMost(originalClip.trimEndMs - 1L)
        beforeHold = visualId to range
        heldEffectStart = start
        visualId = id
        playbackRangeStart = null
        val heldRange = WorkspaceRange(start, originalClip.trimEndMs)
        range = heldRange
        onPreviewClip(visualPreview(id = id, previewRange = heldRange))
        onSeekSource(start)
        vm.setPlaying(true)
        message = "Recording effect range · release to finish; Apply saves it"
    }

    fun finishHeldEffect(released: Boolean) {
        val start = heldEffectStart ?: return
        val end = sourceTimeAtPlayhead()
        heldEffectStart = null
        vm.setPlaying(false)
        val previous = beforeHold
        val nextRange: WorkspaceRange
        val nextVisualId: String?
        if (released) {
            nextRange = WorkspaceRange.fromPlaybackMarks(originalClip, start, end)
            nextVisualId = visualId
            message = "Held range ${nextRange.startMs}–${nextRange.endMs}ms · Apply saves it"
        } else {
            nextVisualId = previous?.first ?: visualId
            nextRange = previous?.second ?: range
            message = "Hold cancelled · previous draft restored"
        }
        visualId = nextVisualId
        range = nextRange
        beforeHold = null
        onPreviewClip(visualPreview(id = nextVisualId, previewRange = nextRange))
        onSeekSource(nextRange.startMs)
    }

    fun markPlaybackRange() {
        val markedAt = sourceTimeAtPlayhead()
        val start = playbackRangeStart
        if (start == null) {
            playbackRangeStart = markedAt
            message = "Range start marked at ${markedAt}ms · play, then hold Play again to mark the end"
        } else {
            val selectedRange = WorkspaceRange.fromPlaybackMarks(originalClip, start, markedAt)
            range = selectedRange
            playbackRangeStart = null
            vm.setPlaying(false)
            rendered = null
            timeOperation = null
            if (visualId != null) onPreviewClip(visualPreview(previewRange = selectedRange))
            message = "Playback range selected: ${selectedRange.startMs}–${selectedRange.endMs}ms"
            onSeekSource(selectedRange.startMs)
        }
    }

    fun renderTime(operation: RangeTimeOperation) {
        vm.setPlaying(false)
        val selectedRange = SourceRangeMs(range.startMs - originalClip.trimStartMs, range.endMs - originalClip.trimStartMs)
        val eligibility = vm.rangeTimeEligibility(projectId, originalClip, selectedRange, operation)
        if (!eligibility.isEligible) {
            message = eligibility.reason
            return
        }
        visualId = null
        rendered = null
        timeOperation = null
        onPreviewClip(originalClip)
        busy = true
        message = "Rendering on this device; nothing is uploaded"
        renderJob = scope.launch {
            try {
                val output = RangeTimeRenderer.render(context, originalClip, range.startMs, range.endMs, operation)
                ownedFiles.add(output.uri)
                rendered = output
                timeOperation = operation
                val clip = originalClip.copy(uri = output.uri, durationMs = output.durationMs,
                    trimStartMs = 0L, trimEndMs = output.durationMs, thumbnail = null)
                onPreviewClip(clip)
                onSeekSource(0L)
                message = "Local rendered preview ready · Apply keeps it; Cancel keeps the original"
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                message = error.message ?: "This device could not render the effect. No edit was applied."
            } finally {
                busy = false
            }
        }
    }

    val background = EditorPalette.BgDeep
    val foreground = EditorPalette.TextPrimary
    val visualPresets = remember {
        listOf(
            WorkspacePresetChoice(
                WorkspaceEffectPresets.DASH_MAGNIFIER, "Dash Magnifier",
                "Animated dashed lens: magnified inside, blurred outside"
            ),
            WorkspacePresetChoice(WorkspaceEffectPresets.MONO, "Monochrome", "Black-and-white tonal treatment"),
            WorkspacePresetChoice(WorkspaceEffectPresets.WARM, "Warm", "Warm highlights and softer color"),
            WorkspacePresetChoice(WorkspaceEffectPresets.PIXELATE, "Pixelate", "Blocky pixel mosaic"),
            WorkspacePresetChoice(WorkspaceEffectPresets.CARTOON, "Cartoon", "Posterized color with drawn edges"),
            WorkspacePresetChoice(WorkspaceEffectPresets.BUBBLE, "Bubble", "Animated glass-lens bubbles"),
            WorkspacePresetChoice(WorkspaceEffectPresets.HEARTS, "Hearts", "Animated heart overlays"),
            WorkspacePresetChoice(WorkspaceEffectPresets.HEARTBEAT, "Pulse", "Animated heartbeat color pulse"),
            WorkspacePresetChoice(WorkspaceEffectPresets.ICE, "Ice", "Cool frost and ice highlights"),
        ) + WorkspaceFilterPresets.all.map { WorkspacePresetChoice(it.id, it.label, it.description) }
    }
    val mainTrackClips = editorState.project?.clips.orEmpty().filter {
        it.trackIndex == 0 && (it.type == com.apexstudio.app.domain.model.ClipType.VIDEO ||
            it.type == com.apexstudio.app.domain.model.ClipType.IMAGE)
    }
    val selectedMainIndex = mainTrackClips.indexOfFirst { it.id == originalClip.id }
    val nextMainClip = mainTrackClips.getOrNull(selectedMainIndex + 1).takeIf { selectedMainIndex >= 0 }
    val galleryStartPx = ((292f + 10f) * context.resources.displayMetrics.density).toInt()
    val effectGalleryScroll = rememberScrollState(initial = galleryStartPx)
    val effectGalleryVerticalScroll = rememberScrollState()
    val panelMaxHeight = if (
        category == WorkspaceCategory.STACK ||
        category == WorkspaceCategory.NODE_GRAPH ||
        category == WorkspaceCategory.FEATURED ||
        category == WorkspaceCategory.FILTERS
    ) 460.dp else 230.dp
    Surface(
        color = background,
        contentColor = foreground,
        shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp),
        modifier = Modifier.fillMaxWidth().heightIn(max = panelMaxHeight).testTag("workspace-panel")
    ) {
        Column(Modifier.fillMaxWidth().heightIn(max = panelMaxHeight).padding(horizontal = 12.dp, vertical = 4.dp)) {
            BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
            val horizontalCardsFit = maxWidth >= 892.dp
            Column(Modifier.fillMaxSize()) {
            // The title stays pinned while compact card content scrolls vertically.
            Row(Modifier.fillMaxWidth().height(32.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(when (category) {
                    WorkspaceCategory.STACK -> "Effects on this clip"
                    WorkspaceCategory.NODE_GRAPH -> "Node graph"
                    WorkspaceCategory.FEATURED -> "Effects"
                    WorkspaceCategory.FILTERS -> "Edit Photo · Filters"
                    WorkspaceCategory.TIME -> "Motion actions"
                    WorkspaceCategory.TRANSITIONS -> "Transitions"
                    else -> "Effects · ${WorkspaceEffectPresets.all.size}"
                },
                    fontSize = 16.sp, modifier = Modifier.weight(1f))
                Text(when (category) {
                    WorkspaceCategory.STACK ->
                        // Count only rows the renderer actually draws:
                        // enabled, strength above 0, and valid parameters
                        // (preview/export drop invalid rows silently).
                        "${stackDraft.count { it.enabled && it.intensity > 0f && it.hasValidParameters(originalClip.durationMs) }} on · ${stackDraft.size} in the list"
                    WorkspaceCategory.NODE_GRAPH -> "Clip se Output tak juday nodes · preview + export"
                    WorkspaceCategory.FEATURED -> "Featured + Smart Effects · preview + export"
                    WorkspaceCategory.FILTERS -> "Filters Collection · preview + export"
                    WorkspaceCategory.TIME -> "Render & apply"
                    WorkspaceCategory.TRANSITIONS -> "Real timeline/export transitions"
                    else -> "100+ real looks · preview + export"
                },
                    fontSize = 11.sp, color = EditorPalette.TextSecondary)
            }

            if (
                category == WorkspaceCategory.STACK ||
                category == WorkspaceCategory.NODE_GRAPH ||
                category == WorkspaceCategory.FEATURED ||
                category == WorkspaceCategory.FILTERS
            ) {
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    WorkspaceCategory.entries.forEach { item ->
                        FilterChip(
                            selected = category == item,
                            onClick = {
                                if (!busy) {
                                    category = item
                                    visualId = null
                                    onPreviewClip(originalClip.copy(workspaceEffects = stackDraft, mask = maskDraft))
                                }
                            },
                            label = { Text(when (item) {
                                WorkspaceCategory.STACK -> "On this clip (${stackDraft.size})"
                                WorkspaceCategory.NODE_GRAPH -> "Node graph"
                                WorkspaceCategory.FEATURED -> "Featured 🔥"
                                WorkspaceCategory.FILTERS -> "Filters"
                                WorkspaceCategory.VISUAL -> "Visual ${visualPresets.size}"
                                WorkspaceCategory.VFX -> "VFX 5"
                                WorkspaceCategory.SPLIT -> "Split screen"
                                WorkspaceCategory.TIME -> "Actions"
                                WorkspaceCategory.TRANSITIONS -> "Transition preview"
                            }, color = foreground, fontSize = 10.sp, maxLines = 1) },
                            modifier = Modifier.testTag("workspace-category-${item.name}")
                        )
                    }
                }
                if (category == WorkspaceCategory.FEATURED) {
                    FeaturedEffectsPanel(
                        originalClip = originalClip,
                        draft = stackDraft,
                        onDraftChange = { next ->
                            stackDraft = next
                            visualId = null
                            onPreviewClip(originalClip.copy(workspaceEffects = next, mask = maskDraft))
                        },
                        onApply = {
                            vm.setPlaying(false)
                            val applied = vm.applyNodeGraph(projectId, originalClip, stackDraft, maskDraft)
                            if (applied) onDismiss()
                            applied
                        },
                        onCancel = {
                            stackDraft = originalClip.workspaceEffects
                            maskDraft = originalClip.mask
                            onPreviewClip(originalClip)
                            onDismiss()
                        },
                        modifier = Modifier.weight(1f),
                        playheadSourceMs = { sourceTimeAtPlayhead() }
                    )
                } else if (category == WorkspaceCategory.FILTERS) {
                    FiltersCollectionPanel(
                        originalClip = originalClip,
                        draft = stackDraft,
                        onDraftChange = { next ->
                            stackDraft = next
                            visualId = null
                            onPreviewClip(originalClip.copy(workspaceEffects = next, mask = maskDraft))
                        },
                        onApply = {
                            vm.setPlaying(false)
                            val applied = vm.applyNodeGraph(projectId, originalClip, stackDraft, maskDraft)
                            if (applied) onDismiss()
                            applied
                        },
                        onCancel = {
                            stackDraft = originalClip.workspaceEffects
                            maskDraft = originalClip.mask
                            onPreviewClip(originalClip)
                            onDismiss()
                        },
                        modifier = Modifier.weight(1f)
                    )
                } else if (category == WorkspaceCategory.NODE_GRAPH) {
                    NodeGraphPanel(
                        originalClip = originalClip,
                        draftEffects = stackDraft,
                        draftMask = maskDraft,
                        targetReason = targetReason,
                        onDraftChange = { nextEffects, nextMask ->
                            stackDraft = nextEffects
                            maskDraft = nextMask
                            visualId = null
                            onPreviewClip(
                                originalClip.copy(workspaceEffects = nextEffects, mask = nextMask)
                            )
                        },
                        onApply = {
                            vm.setPlaying(false)
                            val applied = vm.applyNodeGraph(projectId, originalClip, stackDraft, maskDraft)
                            if (applied) onDismiss()
                            applied
                        },
                        onCancel = {
                            stackDraft = originalClip.workspaceEffects
                            maskDraft = originalClip.mask
                            onPreviewClip(originalClip)
                            onDismiss()
                        },
                        modifier = Modifier.weight(1f)
                    )
                } else EffectStackPanel(
                    originalClip = originalClip,
                    draft = stackDraft,
                    targetReason = targetReason,
                    onDraftChange = { next ->
                        stackDraft = next
                        visualId = null
                        onPreviewClip(originalClip.copy(workspaceEffects = next, mask = maskDraft))
                    },
                    onApply = {
                        vm.setPlaying(false)
                        val applied = vm.applyNodeGraph(projectId, originalClip, stackDraft, maskDraft)
                        if (applied) onDismiss()
                        applied
                    },
                    onCancel = {
                        stackDraft = originalClip.workspaceEffects
                        maskDraft = originalClip.mask
                        onPreviewClip(originalClip)
                        onDismiss()
                    },
                    modifier = Modifier.weight(1f),
                    playheadSourceMs = { sourceTimeAtPlayhead() }
                )
            } else FlowRow(
                Modifier.weight(1f).fillMaxWidth().then(
                    if (horizontalCardsFit) Modifier.horizontalScroll(effectGalleryScroll)
                    else Modifier.verticalScroll(effectGalleryVerticalScroll)
                ),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Card(
                    modifier = Modifier.then(
                        if (horizontalCardsFit) Modifier.width(292.dp).fillMaxHeight()
                        else Modifier.fillMaxWidth().wrapContentHeight()
                    ).testTag("workspace-source-card"),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = EditorPalette.BgSurface)
                ) {
                    Column(
                        Modifier.fillMaxWidth()
                            .then(if (horizontalCardsFit) Modifier.fillMaxHeight() else Modifier.wrapContentHeight())
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text("Source range", fontSize = 13.sp, modifier = Modifier.weight(1f))
                            Box(Modifier.size(36.dp).combinedClickable(
                                enabled = !busy,
                                onClick = {
                                    if (!isPlaying) onSeekSource(if (rendered != null) 0L else range.startMs)
                                    onTogglePlayback()
                                },
                                onLongClick = ::markPlaybackRange,
                                onLongClickLabel = "Mark playback range start or end"
                            ).testTag("workspace-play-range-control"), contentAlignment = Alignment.Center) {
                                Icon(if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                    contentDescription = if (isPlaying) "Pause effect preview · hold to mark range" else "Play effect preview · hold to mark range",
                                    tint = foreground)
                            }
                            IconButton(onClick = ::resetPreview, enabled = !busy &&
                                (visualId != null || rendered != null || playbackRangeStart != null || range != WorkspaceRange.full(originalClip))) {
                                Icon(Icons.Default.Undo, contentDescription = "Undo effect preview", tint = foreground)
                            }
                        }
                        val frames = thumbnails[originalClip.id].orEmpty()
                        if (frames.isNotEmpty()) {
                            Row(Modifier.fillMaxWidth().height(32.dp).clip(RoundedCornerShape(4.dp))) {
                                frames.take(10).forEach { (_, bitmap) ->
                                    Image(bitmap.asImageBitmap(), contentDescription = null,
                                        contentScale = ContentScale.Crop, modifier = Modifier.weight(1f).fillMaxHeight())
                                }
                            }
                        }
                        Text("${range.startMs}–${range.endMs} ms", fontSize = 11.sp, color = EditorPalette.TextSecondary)
                        val span = (originalClip.trimEndMs - originalClip.trimStartMs).coerceAtLeast(1L).toFloat()
                        RangeSlider(
                            value = ((range.startMs - originalClip.trimStartMs) / span)..((range.endMs - originalClip.trimStartMs) / span),
                            onValueChange = { fractions ->
                                vm.setPlaying(false)
                                playbackRangeStart = null
                                val selectedRange = WorkspaceRange.fromFractions(originalClip, fractions.start, fractions.endInclusive)
                                range = selectedRange
                                if (rendered != null) {
                                    rendered = null
                                    timeOperation = null
                                    onPreviewClip(originalClip)
                                    message = "Range changed · tap a time preset to render again"
                                } else if (visualId != null) {
                                    onPreviewClip(visualPreview(previewRange = selectedRange))
                                }
                            },
                            onValueChangeFinished = { onSeekSource(range.startMs) },
                            enabled = !busy,
                            modifier = Modifier.fillMaxWidth().height(40.dp).semantics { contentDescription = "Selected source range" }.testTag("workspace-source-range")
                        )
                        if (playbackRangeStart != null) Text("Range start marked · play and hold again for end", fontSize = 10.sp, color = EditorPalette.NeonCyan)
                    }
                }

                Card(
                    modifier = Modifier.then(
                        if (horizontalCardsFit) Modifier.width(330.dp).fillMaxHeight()
                        else Modifier.fillMaxWidth().wrapContentHeight()
                    ).testTag("workspace-presets-card"),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = EditorPalette.BgSurface)
                ) {
                    Column(
                        Modifier.fillMaxWidth()
                            .then(if (horizontalCardsFit) Modifier.fillMaxHeight() else Modifier.wrapContentHeight())
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("Presets", fontSize = 13.sp)
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                            WorkspaceCategory.entries.forEach { item ->
                                val categoryLabel = when (item) {
                                    WorkspaceCategory.STACK -> "On this clip (${stackDraft.size})"
                                    WorkspaceCategory.NODE_GRAPH -> "Node graph"
                                    WorkspaceCategory.FEATURED -> "Featured 🔥"
                                    WorkspaceCategory.FILTERS -> "Filters"
                                    WorkspaceCategory.VISUAL -> "Visual ${visualPresets.size}"
                                    WorkspaceCategory.VFX -> "VFX 5"
                    WorkspaceCategory.SPLIT -> "Split screen"
                                    WorkspaceCategory.TIME -> "Actions"
                                    WorkspaceCategory.TRANSITIONS -> "Transition preview"
                                }
                                FilterChip(
                                    selected = category == item,
                                    onClick = {
                                        if (!busy) {
                                            category = item
                                            if (item == WorkspaceCategory.STACK ||
                                                item == WorkspaceCategory.NODE_GRAPH) {
                                                // Show the stack itself, not a Visual-tab draft on top of it.
                                                visualId = null
                                                onPreviewClip(originalClip.copy(workspaceEffects = stackDraft, mask = maskDraft))
                                            }
                                        }
                                    },
                                    label = { Text(categoryLabel, color = foreground, fontSize = 10.sp, maxLines = 1) },
                                    modifier = Modifier.testTag("workspace-category-${item.name}")
                                )
                            }
                        }
                            when (category) {
                            // STACK/FEATURED/FILTERS render their own panels above.
                            WorkspaceCategory.STACK -> {}
                            WorkspaceCategory.NODE_GRAPH -> {}
                            WorkspaceCategory.FEATURED -> {}
                            WorkspaceCategory.FILTERS -> {}
                            WorkspaceCategory.VISUAL -> LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth().height(82.dp)) {
                                items(visualPresets, key = { it.id }) { preset ->
                                    WorkspacePresetCard(preset.label, preset.description, visualId == preset.id, !busy,
                                        sampleImage = effectSamples[preset.id], id = preset.id,
                                        onHoldStart = { startHeldEffect(preset.id) }, onHoldEnd = ::finishHeldEffect) {
                                        selectVisual(preset.id)
                                    }
                                }
                            }
                            WorkspaceCategory.VFX -> LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth().height(82.dp)) {
                                items(listOf(
                                    WorkspaceEffectPresets.VFX_CHROMATIC_SPLIT to "RGB Split",
                                    WorkspaceEffectPresets.VFX_SCAN_GLITCH to "Scan Glitch",
                                    WorkspaceEffectPresets.VFX_LIGHT_LEAK to "Light Leak",
                                    WorkspaceEffectPresets.VFX_VIGNETTE to "Vignette",
                                    WorkspaceEffectPresets.VFX_EDGE_GLOW to "Edge Glow"
                                )) { (id, label) ->
                                    WorkspacePresetCard(label, WorkspaceEffectPresets.label(id), visualId == id, !busy,
                                        sampleImage = effectSamples[id], id = id, onHoldStart = { startHeldEffect(id) }, onHoldEnd = ::finishHeldEffect) { selectVisual(id) }
                                }
                            }
                            WorkspaceCategory.SPLIT -> LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth().height(82.dp)) {
                                items(listOf(WorkspaceEffectPresets.SPLIT_2 to "2 tiles", WorkspaceEffectPresets.SPLIT_3 to "3 tiles")) { (id, label) ->
                                    WorkspacePresetCard(label, "Repeats the same source in $label", visualId == id, !busy,
                                        sampleImage = effectSamples[id], id = id, onHoldStart = { startHeldEffect(id) }, onHoldEnd = ::finishHeldEffect) { selectVisual(id) }
                                }
                            }
                            WorkspaceCategory.TIME -> LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth().height(82.dp)) {
                                items(listOf(RangeTimeOperation.SLOW to "Slow 0.5×", RangeTimeOperation.REPEAT to "Repeat ×2", RangeTimeOperation.REVERSE to "Reverse")) { (operation, label) ->
                                    WorkspacePresetCard(label, "Render selected range: $label", timeOperation == operation, !busy) { renderTime(operation) }
                                }
                            }
                            WorkspaceCategory.TRANSITIONS -> {
                                Column(Modifier.fillMaxWidth().heightIn(min = 80.dp), horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center) {
                                    if (nextMainClip == null) {
                                        Text("Add another main-track clip after this one to create a transition.",
                                            fontSize = 11.sp, color = EditorPalette.TextSecondary)
                                    } else {
                                        Text("${originalClip.name}  →  ${nextMainClip.name}",
                                            fontSize = 10.sp, color = EditorPalette.TextSecondary, maxLines = 1)
                                        Button(onClick = {
                                            vm.setPlaying(false)
                                            onPreviewClip(originalClip)
                                            onDismiss()
                                            vm.openTransitionPicker(originalClip.id, nextMainClip.id)
                                        }, modifier = Modifier.height(36.dp).testTag("workspace-open-transitions")) {
                                            Text("Open transition picker", fontSize = 12.sp)
                                        }
                                        Text("Transitions are real clip-boundary timeline/export effects. The picker uses the real shader when ready.",
                                            fontSize = 9.sp, color = EditorPalette.Warning, maxLines = 2)
                                    }
                                }
                            }
                        }
                    }
                }

                Card(
                    modifier = Modifier.then(
                        if (horizontalCardsFit) Modifier.width(250.dp).fillMaxHeight()
                        else Modifier.fillMaxWidth().wrapContentHeight()
                    ).testTag("workspace-tuning-card"),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = EditorPalette.BgSurface)
                ) {
                    Column(
                        Modifier.fillMaxWidth()
                            .then(if (horizontalCardsFit) Modifier.fillMaxHeight() else Modifier.wrapContentHeight())
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Text(if (category == WorkspaceCategory.TIME) "Render status" else "Tuning & actions", fontSize = 13.sp)
                        if (category != WorkspaceCategory.TIME &&
                            visualId == WorkspaceEffectPresets.DASH_MAGNIFIER
                        ) {
                            Text("Dash Magnifier — Adjust", fontSize = 12.sp)
                            DashMagnifierSliders(
                                effect = dashDraft,
                                onEffectChange = { next ->
                                    dashDraft = next
                                    onPreviewClip(visualPreview())
                                }
                            )
                        } else if (category != WorkspaceCategory.TIME) {
                            Text("Intensity  ${(intensity * 100).toInt()}%", fontSize = 11.sp)
                            Slider(
                                value = intensity,
                                onValueChange = { changed ->
                                    intensity = changed
                                    if (visualId != null) onPreviewClip(visualPreview(previewIntensity = changed))
                                },
                                valueRange = 0f..1f,
                                enabled = !busy && visualId != null && rendered == null,
                                modifier = Modifier.fillMaxWidth().height(36.dp).testTag("workspace-effect-intensity")
                            )
                        }
                        Text(message ?: when (category) {
                            WorkspaceCategory.STACK -> "Effects on this clip apply top to bottom."
                            WorkspaceCategory.NODE_GRAPH -> "Nodes clip se output tak juday hain; node tap karo, settings badlo, preview foran badlega."
                            WorkspaceCategory.FEATURED -> "Featured aur Smart Effects live preview ke saath; Apply se save."
                            WorkspaceCategory.FILTERS -> "Filters Collection live preview ke saath; Apply Filter se save."
                            WorkspaceCategory.TIME -> "Local render: plain single-video projects ≤60s; range ≤10s. Reverse ≤5s / 720p / 150 frames."
                            WorkspaceCategory.SPLIT -> "Repeats the same source in side-by-side tiles; not multi-camera composition."
                            WorkspaceCategory.VFX -> "Source-video GLSL processing with the same range, strength and renderer in preview and export. Not generated media."
                            WorkspaceCategory.VISUAL -> "Tap a preset for the selected range, or hold a preset during playback and release to mark its range. Procedural GLSL, not AI."
                            WorkspaceCategory.TRANSITIONS -> "Transitions are chosen at clip junctions. The transition picker discloses current playback/export limits."
                        }, fontSize = 10.sp, lineHeight = 13.sp, color = EditorPalette.TextSecondary)
                        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                    }
                }
            }
            }
            }

            // Cancel and Apply remain pinned while compact cards scroll vertically.
            // The stack panel carries its own pinned row instead.
            if (
                category != WorkspaceCategory.STACK &&
                category != WorkspaceCategory.NODE_GRAPH &&
                category != WorkspaceCategory.FEATURED &&
                category != WorkspaceCategory.FILTERS
            ) {
            targetReason?.let { Text(it, color = EditorPalette.Warning, fontSize = 10.sp, maxLines = 2) }
                ?: editorState.playerError?.let { Text("Preview isn't playing, so Apply is paused for now.", color = EditorPalette.Warning, fontSize = 10.sp, maxLines = 2) }
                ?: editorState.previewOnlyError?.let { Text(it, color = EditorPalette.Warning, fontSize = 10.sp, maxLines = 2) }
            Row(Modifier.fillMaxWidth().height(42.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { renderJob?.cancel(); resetPreview(); onDismiss() }, modifier = Modifier.testTag("workspace-cancel")) { Text("Cancel", color = foreground) }
                // At the 16-effect cap the picked Visual preset is not in
                // the preview stack, so Apply would silently save the
                // unchanged draft as if the pick had been applied.
                // Disable it (the cap message explains why) unless a
                // rendered time operation is what Apply would commit.
                val visualBlockedByCap = visualId != null && rendered == null &&
                    stackDraft.size >= com.apexstudio.app.domain.model.EffectStack.MAX_EFFECTS_PER_CLIP
                Button(enabled = targetReason == null && editorState.playerError == null && !busy && heldEffectStart == null && !visualBlockedByCap && (visualId != null || rendered != null), onClick = {
                    vm.setPlaying(false)
                    val output = rendered
                    val operation = timeOperation
                    val applied = if (output != null && operation != null) {
                        when (val result = vm.applyRangeTimeRender(projectId, originalClip,
                            SourceRangeMs(range.startMs - originalClip.trimStartMs, range.endMs - originalClip.trimStartMs), operation,
                            output)) {
                            is RangeTimeApplyResult.Applied -> { ownedFiles.remove(output.uri); true }
                            is RangeTimeApplyResult.Rejected -> { message = result.eligibility.reason; false }
                        }
                    } else vm.applyNodeGraph(projectId, originalClip, visualPreview().workspaceEffects, maskDraft)
                    if (applied) onDismiss() else if (message == null) message = "The project changed. Close this workspace and select the video again."
                }, modifier = Modifier.testTag("workspace-apply")) { Text("Apply") }
            }
            }
        }
    }
}

@Composable
private fun WorkspacePresetCard(label: String, description: String, selected: Boolean, enabled: Boolean,
    sampleImage: ImageBitmap? = null, id: String = label,
    onHoldStart: (() -> Unit)? = null, onHoldEnd: ((Boolean) -> Unit)? = null, onClick: () -> Unit) {
    val currentClick by rememberUpdatedState(onClick)
    val currentStart by rememberUpdatedState(onHoldStart)
    val currentEnd by rememberUpdatedState(onHoldEnd)
    val interaction = if (onHoldStart == null) Modifier.clickable(enabled = enabled, onClick = onClick)
    else Modifier.pointerInput(enabled) {
        if (enabled) {
            var holding = false
            detectTapGestures(
                onTap = { currentClick() },
                onLongPress = { holding = true; currentStart?.invoke() },
                onPress = {
                    val released = tryAwaitRelease()
                    if (holding) { holding = false; currentEnd?.invoke(released) }
                }
            )
        }
    }.semantics {
        if (enabled) onClick { currentClick(); true }
    }
    Column(Modifier.width(88.dp).clip(RoundedCornerShape(10.dp))
        .background(if (selected) EditorPalette.BgElevated else EditorPalette.BgSurface)
        .border(if (selected) 2.dp else 1.dp, if (selected) EditorPalette.NeonCyan else EditorPalette.BorderGlass, RoundedCornerShape(10.dp))
        .then(interaction)
        .testTag("workspace-preset-$id")
        .semantics(mergeDescendants = true) {
            contentDescription = description
            this.selected = selected
        }.padding(horizontal = 4.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        if (sampleImage != null) {
            Image(sampleImage, contentDescription = "$label sample preview", contentScale = ContentScale.Crop,
                modifier = Modifier.width(76.dp).height(42.dp).clip(RoundedCornerShape(6.dp))
                    .testTag("workspace-effect-sample-$id"))
        } else {
            Icon(Icons.Default.MovieFilter, contentDescription = null, tint = EditorPalette.TextPrimary, modifier = Modifier.size(24.dp))
        }
        Text(label, color = EditorPalette.TextPrimary, fontSize = 10.sp, maxLines = 1)
    }
}
