package com.apexstudio.app.ui.screens.editor

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apexstudio.app.data.export.ProjectTransitionTimeline
import com.apexstudio.app.data.export.TransitionStillPreview
import com.apexstudio.app.data.export.buildBoundedTransitionPreviewSample
import com.apexstudio.app.data.export.loadTransitionStillPreview
import com.apexstudio.app.data.transition.TransitionApplyOptions
import com.apexstudio.app.data.transition.TransitionEngine
import com.apexstudio.app.data.transition.TransitionPreset
import com.apexstudio.app.data.transition.TransitionPresetLibrary
import com.apexstudio.app.data.transition.TransitionSide
import com.apexstudio.app.domain.model.ClipTransition
import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.domain.model.CustomTransitionPreset
import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.ui.theme.EditorPalette as ApexPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext

/**
 * Unified transition picker.
 *
 * Layout (Prince, 2 Jan 2027): the sheet is at most ~46% of the screen,
 * header + Start/Finish tabs + compact preview + two compact sliders +
 * one search row are fixed, and the whole transition catalogue lives in
 * the weighted grid BELOW them. The old fixed 58% sheet had ~600dp of
 * non-scrollable chrome, so the weighted grid collapsed to zero height
 * and only the selected preview card (Cross Dissolve) ever showed.
 *
 * Start/Finish tabs edit the selected clip's incoming and outgoing
 * boundaries independently; only the chosen junction is written. Both
 * tabs stay visible and tappable so the full effect list can be browsed
 * on either side. When the sheet is opened by tapping a junction marker,
 * [junction] carries that tapped pair A→B: the same junction IS A's Finish
 * and B's Start, so BOTH tabs are live and edit it — "sirf Finish dikhta
 * hai, Start nahi" (Prince, 2 Jan 2027) can no longer happen.
 */
@Composable
fun TransitionPickerSheet(
    clip: MediaClip?,
    side: TransitionSide,
    previousClip: MediaClip?,
    nextClip: MediaClip?,
    allTransitions: List<ClipTransition>,
    customPresets: List<CustomTransitionPreset>,
    onApply: (fromClipId: String, toClipId: String, options: TransitionApplyOptions) -> Unit,
    onApplyToAll: (TransitionApplyOptions) -> Unit,
    onRemove: (fromClipId: String, toClipId: String) -> Unit,
    onSaveCustomPreset: (
        name: String,
        basePresetId: String,
        durationMs: Long,
        intensity: Float,
        direction: String?
    ) -> String?,
    onDeleteCustomPreset: (id: String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    /** The tapped junction A→B when the picker was opened from a junction marker. */
    junction: Pair<MediaClip, MediaClip>? = null,
) {
    val context = LocalContext.current
    var selectedSide by remember(clip?.id, side) { mutableStateOf(side) }
    var selectedCustomId by remember(clip?.id) { mutableStateOf<String?>(null) }
    var selectedBaseId by remember(clip?.id) { mutableStateOf("cross_dissolve") }
    var durationMs by remember(clip?.id) { mutableStateOf(500L) }
    var intensity by remember(clip?.id) { mutableStateOf(1f) }
    var direction by remember(clip?.id) { mutableStateOf<String?>(null) }
    var category by remember { mutableStateOf<com.apexstudio.app.data.transition.TransitionEngineCategory?>(null) }
    var query by remember { mutableStateOf("") }
    var saveDialogOpen by remember { mutableStateOf(false) }
    var customName by remember { mutableStateOf("") }
    var presets by remember { mutableStateOf(TransitionPresetLibrary.allPresets()) }

    // Register GL Pro shaders on first open (idempotent, IO thread).
    // Publish the list on Main after registration so every GL Pro preset
    // reaches the grid even when the picker opens before registration.
    LaunchedEffect(Unit) {
        val registered = withContext(Dispatchers.IO) {
            TransitionPresetLibrary.ensureRegistered(context.applicationContext)
            TransitionPresetLibrary.allPresets()
        }
        presets = registered
    }

    val selectedClip = clip
    // A tapped junction A→B is a real boundary in BOTH directions: it is the
    // outgoing (Finish) boundary of A and the incoming (Start) boundary of B.
    val startBoundary: Pair<MediaClip, MediaClip>? =
        junction ?: if (selectedClip != null && previousClip != null) previousClip to selectedClip else null
    val finishBoundary: Pair<MediaClip, MediaClip>? =
        junction ?: if (selectedClip != null && nextClip != null) selectedClip to nextClip else null
    // Open on the side that actually has a neighbour when the caller's side
    // has none (first clip opened on Finish, last clip opened on Start).
    LaunchedEffect(clip?.id, previousClip?.id, nextClip?.id, side, junction) {
        selectedSide = when {
            side == TransitionSide.START && startBoundary == null && finishBoundary != null ->
                TransitionSide.FINISH
            side == TransitionSide.FINISH && finishBoundary == null && startBoundary != null ->
                TransitionSide.START
            else -> side
        }
    }
    val activeBoundary: Pair<MediaClip, MediaClip>? =
        if (selectedSide == TransitionSide.START) startBoundary else finishBoundary
    val boundaryFrom = activeBoundary?.first
    val boundaryTo = activeBoundary?.second
    val boundaryKey = "${boundaryFrom?.id ?: "none"}->${boundaryTo?.id ?: "none"}"

    val activeTransition: ClipTransition? = remember(
        boundaryFrom?.id, boundaryTo?.id, allTransitions
    ) {
        if (boundaryFrom == null || boundaryTo == null) null
        else allTransitions.firstOrNull {
            it.fromClipId == boundaryFrom.id && it.toClipId == boundaryTo.id
        }
    }

    // When the boundary changes (Start/Finish tab or clip), reload the
    // selection from the junction that actually exists on that boundary.
    LaunchedEffect(boundaryKey, activeTransition?.id) {
        val current = activeTransition
        selectedCustomId = current?.customPresetId
        val restored = if (current != null) {
            val custom = current.customPresetId?.let { id -> customPresets.firstOrNull { it.id == id } }
            if (custom != null) {
                TransitionEngine.canonicalBaseAndDirection(custom.basePresetId, custom.direction)
            } else {
                TransitionEngine.canonicalBaseAndDirection(current.type, current.direction)
            }
        } else {
            "cross_dissolve" to null
        }
        selectedBaseId = restored.first
        direction = restored.second
        durationMs = (current?.durationMs ?: 500L).coerceIn(80L, 3_000L)
        intensity = current?.intensity ?: 1f
    }

    val activeCustom = remember(selectedCustomId, customPresets) {
        selectedCustomId?.let { id -> customPresets.firstOrNull { it.id == id } }
    }
    val basePreset = remember(selectedBaseId, activeCustom) {
        TransitionPresetLibrary.byIdOrNull(selectedBaseId) ?: TransitionEngine.crossDissolve()
    }
    val effectivePreset = remember(basePreset, direction) {
        TransitionEngine.resolveDirection(basePreset, direction)
    }
    val canUseDirection = basePreset.supportsDirection
    val availableDirections = remember(basePreset) {
        basePreset.directionVariants.keys.sorted()
    }

    val options = remember(
        basePreset, durationMs, intensity, direction, activeCustom
    ) {
        TransitionApplyOptions(
            type = basePreset.id,
            durationMs = durationMs.coerceIn(80L, 3_000L),
            intensity = if (basePreset.supportsIntensity) intensity.coerceIn(0f, 1f) else 1f,
            direction = if (canUseDirection) direction?.lowercase() else null,
            customPresetId = activeCustom?.id
        )
    }
    val applyAllOptions = if (selectedBaseId == "none" && activeCustom == null) {
        options.copy(type = "none", customPresetId = null)
    } else options

    val isRemoval = selectedBaseId == "none" && activeCustom == null
    val fromClip = boundaryFrom
    val toClip = boundaryTo
    val isVideoJunction = fromClip != null && toClip != null &&
        fromClip.type == ClipType.VIDEO && toClip.type == ClipType.VIDEO
    val hasOverlap = if (fromClip != null && toClip != null) {
        val probe = ClipTransition(
            fromClipId = fromClip.id,
            toClipId = toClip.id,
            type = if (isRemoval) "none" else options.type,
            durationMs = options.durationMs
        )
        ProjectTransitionTimeline.plannedDurationMs(listOf(fromClip, toClip), probe) > 0L
    } else false
    val canApplyBoundary = isRemoval || (isVideoJunction && hasOverlap)

    // Boundary frames: only A tail / B head are decoded. The sample is
    // keyed by the boundary only, so dragging duration or switching
    // presets does not re-decode; the selected engine preset is rendered
    // on those same A/B frames.
    val sample = remember(boundaryFrom?.id, boundaryTo?.id) {
        if (boundaryFrom != null && boundaryTo != null) {
            buildBoundedTransitionPreviewSample(
                boundaryFrom,
                boundaryTo,
                "cross_dissolve",
                500L
            )
        } else null
    }
    var stillPreview by remember { mutableStateOf<TransitionStillPreview?>(null) }
    var previewFailed by remember { mutableStateOf(false) }
    // The preview is NEVER an empty black box (Prince, 2 Jan 2027: "preview
    // poora black"): real A/B boundary frames when they decode, otherwise the
    // bright built-in demo pair, on which the SELECTED transition still
    // renders for real through the same engine/renderer export uses.
    // [usingDemoFrames] drives the honest caption under the grid.
    LaunchedEffect(sample, boundaryKey) {
        stillPreview = null
        previewFailed = false
        val loaded = sample?.let {
            withContext(Dispatchers.IO) { loadTransitionStillPreview(context.applicationContext, it) }
        }
        stillPreview = loaded ?: withContext(Dispatchers.Default) { TransitionStillPreview.demo() }
        previewFailed = loaded == null
    }
    DisposableEffect(stillPreview) {
        onDispose { stillPreview?.release() }
    }

    // Order by the engine's featured grid (None is the card before the
    // grid): Cross Dissolve, Fade to Black, Flash to White, Wipe Up,
    // Clock Wipe, then the rest of the real catalogue. GL Pro shaders
    // follow the built-ins in the same order the picker cards use.
    val catalog = remember(presets) {
        val ordered = TransitionEngine.gridPresets()
        val known = ordered.map { it.id }.toSet()
        ordered + presets.filter { it.id !in known }
    }
    val filteredPresets = remember(catalog, category, query) {
        val q = query.trim().lowercase()
        catalog.filter { preset ->
            (category == null || preset.category == category) &&
                (q.isEmpty() || preset.name.lowercase().contains(q) ||
                    preset.id.lowercase().contains(q) ||
                    preset.description.lowercase().contains(q) ||
                    preset.tags.any { it.lowercase().contains(q) } ||
                    preset.aliases.any { it.lowercase().contains(q) })
        }
    }
    val gridEntries = remember(filteredPresets) {
        listOf(PickerGridEntry(null, "none")) +
            filteredPresets.map { PickerGridEntry(it, it.id) }
    }

    val configuration = LocalConfiguration.current
    // Compact: never more than half the screen, preview always visible.
    val sheetHeight = (configuration.screenHeightDp * 0.48f).dp

    Column(
        modifier = modifier
            .fillMaxWidth()
            .height(sheetHeight)
            .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
            .background(ApexPalette.BgSurface)
            .border(1.dp, ApexPalette.BorderGlass, RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
            .padding(top = 8.dp, start = 12.dp, end = 12.dp, bottom = 8.dp)
    ) {
        // Compact header: title + Clip/Start/Finish caption on one line.
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.Star,
                contentDescription = null,
                tint = ApexPalette.NeonCyan,
                modifier = Modifier.size(16.dp)
            )
            Spacer(Modifier.width(5.dp))
            Text(
                "Transitions",
                color = ApexPalette.TextPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = if (selectedClip != null) {
                    "${selectedClip.name.ifEmpty { "Clip" }} · " +
                        if (selectedSide == TransitionSide.START) "Start" else "Finish"
                } else {
                    "Select a clip on the timeline"
                },
                color = ApexPalette.TextSecondary,
                fontSize = 10.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            TextButton(
                onClick = onClose,
                modifier = Modifier.height(28.dp),
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
            ) {
                Text("Close", color = ApexPalette.TextSecondary, fontSize = 11.sp)
            }
        }

        Spacer(Modifier.height(4.dp))

        // Start / Finish tabs: both always visible and selectable. The
        // previous build disabled Start when previousClip was null, which
        // read as "Start is missing" (Prince, 2 Jan 2027).
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(30.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(ApexPalette.BgElevated),
            verticalAlignment = Alignment.CenterVertically
        ) {
            listOf(
                TransitionSide.START to "Start",
                TransitionSide.FINISH to "Finish"
            ).forEach { (tab, label) ->
                val selected = selectedSide == tab
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (selected) ApexPalette.NeonCyan.copy(alpha = 0.18f) else Color.Transparent)
                        .clickable { selectedSide = tab },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        label,
                        color = if (selected) ApexPalette.NeonCyan else ApexPalette.TextSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
        Text(
            text = when {
                activeBoundary == null && selectedClip == null ->
                    "No clip selected — choose a clip on the timeline to edit its transition."
                activeBoundary == null ->
                    if (selectedSide == TransitionSide.START) "No previous clip for Start."
                    else "Next clip is not on the main track for Finish."
                else -> {
                    val fromName = boundaryFrom?.name?.ifEmpty { "Clip" } ?: "Clip"
                    val toName = boundaryTo?.name?.ifEmpty { "Clip" } ?: "Clip"
                    "${if (selectedSide == TransitionSide.START) "Start" else "Finish"}: $fromName → $toName"
                }
            },
            color = ApexPalette.TextSecondary,
            fontSize = 9.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 2.dp, bottom = 4.dp)
        )

        // Live preview of the SELECTED transition. Real A/B boundary frames
        // when they decode; otherwise the built-in demo pair — in BOTH cases
        // the frame is produced by the same engine/renderer the export uses,
        // so the preview is never an empty black panel.
        val previewModifier = Modifier
            .fillMaxWidth()
            .height(68.dp)
            .clip(RoundedCornerShape(12.dp))
            .border(0.5.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(12.dp))
        Box(previewModifier) {
            PickerTransitionPreview(
                preset = effectivePreset,
                intensity = if (basePreset.supportsIntensity) intensity else 1f,
                durationMs = durationMs,
                stillPreview = stillPreview,
                isNone = selectedBaseId == "none",
                modifier = Modifier.fillMaxSize()
            )
            if (sample == null || previewFailed) {
                Text(
                    text = if (sample == null) {
                        "Demo frames · needs two adjacent video clips with overlap"
                    } else {
                        "Demo frames · this clip's frames could not be decoded"
                    },
                    color = Color.White,
                    fontSize = 8.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(4.dp))
                        .padding(horizontal = 5.dp, vertical = 1.dp)
                )
            }
        }

        if (boundaryFrom != null && boundaryTo != null && !canApplyBoundary && !isRemoval) {
            Text(
                if (!isVideoJunction) "Transitions need two video clips."
                else "Not enough clip overlap for this duration.",
                color = ApexPalette.TextSecondary,
                fontSize = 9.sp,
                modifier = Modifier.padding(top = 2.dp)
            )
        }

        // Compact controls on one row: Duration + Strength side by side.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Duration", color = ApexPalette.TextPrimary, fontSize = 10.sp)
                    Spacer(Modifier.weight(1f))
                    Text(
                        "%.2fs".format(durationMs / 1000f),
                        color = ApexPalette.NeonCyan,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                CompactSlider(
                    value = durationMs.toFloat(),
                    onValueChange = { durationMs = it.toLong().coerceIn(80L, 3_000L) },
                    valueRange = 80f..3_000f,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (basePreset.supportsIntensity) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Strength", color = ApexPalette.TextPrimary, fontSize = 10.sp)
                        Spacer(Modifier.weight(1f))
                        Text(
                            "${(intensity * 100f).toInt()}%",
                            color = ApexPalette.NeonCyan,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    CompactSlider(
                        value = intensity,
                        onValueChange = { intensity = it.coerceIn(0f, 1f) },
                        valueRange = 0f..1f,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            } else {
                Text(
                    "Shader defaults",
                    color = ApexPalette.TextSecondary,
                    fontSize = 9.sp,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        if (canUseDirection) {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(top = 2.dp)
            ) {
                items(availableDirections) { dir ->
                    val label = when (dir) {
                        "left" -> "Left"
                        "right" -> "Right"
                        "up" -> "Up"
                        "down" -> "Down"
                        else -> dir.replaceFirstChar { it.uppercase() }
                    }
                    val active = direction?.equals(dir, ignoreCase = true) == true
                    Box(
                        modifier = Modifier
                            .height(24.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (active) ApexPalette.NeonCyan.copy(alpha = 0.2f) else ApexPalette.BgElevated)
                            .clickable {
                                val (baseId, dirValue) = TransitionEngine.canonicalBaseAndDirection(
                                    basePreset.id, dir
                                )
                                selectedBaseId = baseId
                                direction = dirValue
                            }
                            .padding(horizontal = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            label,
                            color = if (active) ApexPalette.NeonCyan else ApexPalette.TextSecondary,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }

        // The full catalogue: weighted grid that ALWAYS gets the remaining
        // height so every built-in + GL Pro card is reachable. Search,
        // Save-as-custom and custom presets scroll INSIDE the grid, so the
        // fixed header + preview + sliders stay well under half the screen.
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(top = 4.dp)
        ) {
            item(key = "picker_search", span = { GridItemSpan(maxLineSpan) }) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        textStyle = androidx.compose.ui.text.TextStyle(fontSize = 11.sp),
                        placeholder = {
                            Text(
                                "Search ${filteredPresets.size} transitions" +
                                    if (customPresets.isNotEmpty()) " · ${customPresets.size} custom" else "",
                                fontSize = 10.sp
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(38.dp)
                    )
                    TextButton(
                        onClick = {
                            customName = ""
                            saveDialogOpen = true
                        },
                        modifier = Modifier.height(32.dp),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                    ) {
                        Icon(Icons.Default.Save, contentDescription = "Save as custom preset", modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(3.dp))
                        Text("Save", fontSize = 10.sp)
                    }
                }
            }
            if (previewFailed && sample != null) {
                item(key = "picker_preview_failed", span = { GridItemSpan(maxLineSpan) }) {
                    Text(
                        "Preview frames unavailable — showing the built-in demo pair.",
                        color = ApexPalette.TextSecondary,
                        fontSize = 9.sp
                    )
                }
            }
            if (customPresets.isNotEmpty()) {
                items(customPresets, key = { "custom_${it.id}" }) { custom ->
                    TransitionPresetCard(
                        preset = TransitionPresetLibrary.byIdOrNull(custom.basePresetId)
                            ?: TransitionEngine.crossDissolve(),
                        displayName = custom.normalizedName(),
                        badge = "Custom",
                        selected = selectedCustomId == custom.id,
                        onClick = {
                            val (baseId, dir) = TransitionEngine.canonicalBaseAndDirection(
                                custom.basePresetId, custom.direction
                            )
                            selectedCustomId = custom.id
                            selectedBaseId = baseId
                            durationMs = custom.durationMs.coerceIn(80L, 3_000L)
                            intensity = custom.intensity
                            direction = dir
                        },
                        onDelete = {
                            onDeleteCustomPreset(custom.id)
                            if (selectedCustomId == custom.id) {
                                val (baseId, dir) = TransitionEngine.canonicalBaseAndDirection(
                                    custom.basePresetId, custom.direction
                                )
                                selectedCustomId = null
                                selectedBaseId = baseId
                                durationMs = custom.durationMs.coerceIn(80L, 3_000L)
                                intensity = custom.intensity
                                direction = dir
                            }
                        },
                        stillPreview = stillPreview,
                        boundaryKey = boundaryKey,
                        intensity = custom.intensity,
                        direction = custom.direction
                    )
                }
            }
            items(gridEntries, key = { it.key }) { entry ->
                val preset = entry.preset
                if (preset == null) {
                    TransitionNoneCard(
                        selected = selectedBaseId == "none" && selectedCustomId == null,
                        onClick = {
                            selectedBaseId = "none"
                            selectedCustomId = null
                            intensity = 1f
                            direction = null
                        },
                        stillPreview = stillPreview
                    )
                } else {
                    TransitionPresetCard(
                        preset = preset,
                        displayName = preset.name,
                        badge = preset.tags.firstOrNull(),
                        selected = selectedCustomId == null && effectivePreset.id == preset.id,
                        onClick = {
                            selectedCustomId = null
                            val (baseId, dir) = TransitionEngine.canonicalBaseAndDirection(preset.id, null)
                            selectedBaseId = baseId
                            direction = dir
                            intensity = 1f
                            durationMs = preset.defaultDurationMs.coerceIn(80L, 3_000L)
                        },
                        onDelete = null,
                        stillPreview = stillPreview,
                        boundaryKey = boundaryKey,
                        intensity = 1f,
                        direction = null
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(
                onClick = onClose,
                modifier = Modifier.height(36.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
            ) {
                Text("Cancel", color = ApexPalette.TextSecondary, fontSize = 11.sp)
            }
            OutlinedButton(
                onClick = {
                    if (selectedBaseId == "none" && activeCustom == null) {
                        if (boundaryFrom != null && boundaryTo != null) {
                            onRemove(boundaryFrom.id, boundaryTo.id)
                        }
                    } else {
                        onApplyToAll(applyAllOptions)
                    }
                    onClose()
                },
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, ApexPalette.NeonCyan.copy(alpha = 0.7f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = ApexPalette.NeonCyan),
                enabled = canApplyBoundary,
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(36.dp)
            ) {
                Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(3.dp))
                Text("Apply to All", fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
            }
            Button(
                onClick = {
                    if (selectedBaseId == "none" && activeCustom == null) {
                        if (boundaryFrom != null && boundaryTo != null) {
                            onRemove(boundaryFrom.id, boundaryTo.id)
                        }
                    } else if (boundaryFrom != null && boundaryTo != null) {
                        onApply(boundaryFrom.id, boundaryTo.id, options)
                    }
                    onClose()
                },
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = ApexPalette.NeonCyan,
                    contentColor = Color.Black
                ),
                enabled = canApplyBoundary,
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(36.dp)
            ) {
                Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(3.dp))
                Text(
                    if (selectedBaseId == "none" && activeCustom == null) "Remove" else "Apply",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }

    if (saveDialogOpen) {
        AlertDialog(
            onDismissRequest = { saveDialogOpen = false },
            title = { Text("Save custom transition", fontSize = 16.sp) },
            text = {
                Column {
                    Text(
                        "Base: ${basePreset.name} · ${"%.2fs".format(durationMs / 1000f)} · " +
                            "${(intensity * 100f).toInt()}%${if (canUseDirection) " · ${direction ?: "default"}" else ""}",
                        color = ApexPalette.TextSecondary,
                        fontSize = 11.sp
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = customName,
                        onValueChange = { customName = it },
                        singleLine = true,
                        label = { Text("Preset name", fontSize = 12.sp) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val id = onSaveCustomPreset(
                            customName,
                            basePreset.id,
                            durationMs.coerceIn(80L, 3_000L),
                            if (basePreset.supportsIntensity) intensity.coerceIn(0f, 1f) else 1f,
                            if (canUseDirection) direction?.lowercase() else null
                        )
                        if (!id.isNullOrBlank()) {
                            selectedCustomId = id
                            selectedBaseId = basePreset.id
                        }
                        saveDialogOpen = false
                    },
                    enabled = customName.isNotBlank()
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { saveDialogOpen = false }) { Text("Cancel") }
            }
        )
    }
}

private data class PickerGridEntry(
    val preset: TransitionPreset?,
    val key: String
)

/**
 * Thin, compact slider (22dp tall) for the picker controls. Material3's
 * Slider enforces a 48dp touch target and made Duration/Strength look
 * oversized and pushed the effect grid off the sheet (Prince, 2 Jan 2027).
 */
@Composable
private fun CompactSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    modifier: Modifier = Modifier
) {
    val span = valueRange.endInclusive - valueRange.start
    val fraction = if (span > 0f) ((value - valueRange.start) / span).coerceIn(0f, 1f) else 0f
    val activeColor = ApexPalette.NeonCyan
    Canvas(
        modifier = modifier
            .height(22.dp)
            .pointerInput(valueRange) {
                detectTapGestures { position ->
                    if (size.width > 0) {
                        val f = (position.x / size.width.toFloat()).coerceIn(0f, 1f)
                        onValueChange(valueRange.start + f * span)
                    }
                }
            }
            .pointerInput(valueRange) {
                detectHorizontalDragGestures { change, _ ->
                    change.consume()
                    if (size.width > 0) {
                        val f = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                        onValueChange(valueRange.start + f * span)
                    }
                }
            }
    ) {
        val cy = this.size.height / 2f
        val trackH = 4.dp.toPx()
        val thumbR = 6.dp.toPx()
        val usable = (this.size.width - thumbR * 2f).coerceAtLeast(1f)
        val startX = thumbR
        val cx = startX + usable * fraction
        drawRoundRect(
            color = Color(0xFF2A3542),
            topLeft = Offset(startX, cy - trackH / 2f),
            size = Size(usable, trackH),
            cornerRadius = CornerRadius(trackH / 2f)
        )
        drawRoundRect(
            color = activeColor,
            topLeft = Offset(startX, cy - trackH / 2f),
            size = Size(usable * fraction, trackH),
            cornerRadius = CornerRadius(trackH / 2f)
        )
        drawCircle(color = Color.White, radius = thumbR, center = Offset(cx, cy))
    }
}

/** None / straight-cut card: the first grid entry. */
@Composable
private fun TransitionNoneCard(
    selected: Boolean,
    onClick: () -> Unit,
    stillPreview: TransitionStillPreview?
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF111827))
                .clickable(onClick = onClick)
        ) {
            val from = stillPreview?.fromBitmap
            val to = stillPreview?.toBitmap
            if (from != null && to != null && !from.isRecycled && !to.isRecycled) {
                Row(Modifier.fillMaxSize()) {
                    Image(
                        bitmap = from.asImageBitmap(),
                        contentDescription = null,
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        contentScale = androidx.compose.ui.layout.ContentScale.Crop
                    )
                    Box(
                        Modifier
                            .width(1.5.dp)
                            .fillMaxHeight()
                            .background(Color.White.copy(alpha = 0.7f))
                    )
                    Image(
                        bitmap = to.asImageBitmap(),
                        contentDescription = null,
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        contentScale = androidx.compose.ui.layout.ContentScale.Crop
                    )
                }
            } else {
                Box(Modifier.fillMaxSize().background(BrushGradientPlaceholder()))
            }
            Text(
                "Straight cut",
                color = Color.White,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .align(Alignment.Center)
                    .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(4.dp))
                    .padding(horizontal = 5.dp, vertical = 1.dp)
            )
        }
        Text(
            text = if (selected) "None ✓" else "None · straight cut",
            color = if (selected) ApexPalette.NeonCyan else ApexPalette.TextSecondary,
            fontSize = 9.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 2.dp)
        )
    }
}

/** Real transition card: animated thumbnail from the boundary frames. */
@Composable
private fun TransitionPresetCard(
    preset: TransitionPreset,
    displayName: String,
    badge: String?,
    selected: Boolean,
    onClick: () -> Unit,
    onDelete: (() -> Unit)?,
    stillPreview: TransitionStillPreview?,
    boundaryKey: String,
    intensity: Float,
    direction: String?
) {
    val context = LocalContext.current
    val effective = remember(preset, direction) {
        com.apexstudio.app.data.transition.TransitionEngine.resolveDirection(preset, direction)
    }
    var step by remember(preset.id, boundaryKey) { mutableIntStateOf(0) }
    var thumbnail by remember(preset.id, boundaryKey) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(preset.id, boundaryKey, stillPreview) {
        while (isActive) {
            val progress = step / 7f
            val rendered = withContext(Dispatchers.Default) {
                stillPreview?.frameAtSafe(
                    context.applicationContext,
                    effective.builtinTypeIndex,
                    effective.shaderId,
                    progress,
                    intensity
                )
            }
            thumbnail = rendered
            delay(240L)
            step = (step + 1) % 8
        }
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF0B1220))
                .clickable(onClick = onClick)
        ) {
            val bitmap = thumbnail
            if (bitmap != null && !bitmap.isRecycled) {
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = "$displayName transition preview",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop
                )
            } else {
                Box(Modifier.fillMaxSize().background(BrushGradientPlaceholder()))
            }
            if (selected) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .background(ApexPalette.NeonCyan, CircleShape)
                        .padding(2.dp)
                ) {
                    Icon(Icons.Default.Check, contentDescription = "Selected", tint = Color.Black, modifier = Modifier.size(11.dp))
                }
            }
            if (onDelete != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(22.dp)
                        .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(5.dp))
                        .clickable(onClick = onDelete)
                ) {
                    Icon(Icons.Default.Delete, contentDescription = "Delete custom preset", tint = Color.White, modifier = Modifier.size(13.dp).align(Alignment.Center))
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = displayName,
                color = if (selected) ApexPalette.NeonCyan else ApexPalette.TextPrimary,
                fontSize = 9.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (badge != null) {
                Text(
                    text = badge,
                    color = ApexPalette.TextSecondary,
                    fontSize = 8.sp,
                    maxLines = 1
                )
            }
        }
    }
}

private fun BrushGradientPlaceholder(): Brush =
    Brush.linearGradient(
        listOf(Color(0xFF164E63), Color(0xFF155E75))
    )

/**
 * Live preview on the real boundary frames. The frame is produced on
 * Dispatchers.Default by the same engine/renderer used by export; the
 * composition only draws the cached bitmap, so the sheet stays responsive.
 * Loops continuously (never parks on the last frame) and never paints a
 * black panel while the first frame is being rendered.
 */
@Composable
private fun PickerTransitionPreview(
    preset: com.apexstudio.app.data.transition.TransitionPreset,
    intensity: Float,
    durationMs: Long,
    stillPreview: TransitionStillPreview?,
    isNone: Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var progress by remember(preset.id, durationMs) { mutableFloatStateOf(0f) }
    var frame by remember(preset.id, durationMs) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(preset.id, durationMs, stillPreview, isNone) {
        frame = null
        progress = 0f
        if (isNone || stillPreview == null) return@LaunchedEffect
        while (isActive) {
            val animMs = (durationMs * 2L).coerceIn(900L, 2_200L)
            val cycle = animMs + 500L
            val elapsed = withFrameMillis { it }
            val startedAt = elapsed
            while (isActive) {
                val now = withFrameMillis { it }
                val raw = (((now - startedAt) % cycle).toFloat() / animMs.toFloat()).coerceIn(0f, 1f)
                progress = raw
                // GL Pro shaders are expensive: quantize to 8 cached steps.
                val renderProgress = if (preset.shaderId != null) {
                    (kotlin.math.round(raw * 7f) / 7f)
                } else raw
                val rendered = withContext(Dispatchers.Default) {
                    stillPreview.frameAtSafe(
                        context.applicationContext,
                        preset.builtinTypeIndex,
                        preset.shaderId,
                        renderProgress,
                        intensity
                    )
                }
                if (rendered != null) frame = rendered
                delay(16L)
            }
        }
    }

    Box(modifier = modifier.background(BrushGradientPlaceholder())) {
        when {
            isNone -> {
                val from = stillPreview?.fromBitmap
                val to = stillPreview?.toBitmap
                if (from != null && to != null && !from.isRecycled && !to.isRecycled) {
                    Row(Modifier.fillMaxSize()) {
                        Image(
                            bitmap = from.asImageBitmap(),
                            contentDescription = "Clip A",
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                            contentScale = androidx.compose.ui.layout.ContentScale.Crop
                        )
                        Box(
                            Modifier
                                .width(1.5.dp)
                                .fillMaxHeight()
                                .background(Color.White.copy(alpha = 0.7f))
                        )
                        Image(
                            bitmap = to.asImageBitmap(),
                            contentDescription = "Clip B",
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                            contentScale = androidx.compose.ui.layout.ContentScale.Crop
                        )
                    }
                } else {
                    Text("No transition · straight cut", color = Color.White, fontSize = 10.sp, modifier = Modifier.align(Alignment.Center))
                }
            }
            frame != null -> {
                Image(
                    bitmap = frame!!.asImageBitmap(),
                    contentDescription = "${preset.name} transition preview",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop
                )
                Text(
                    text = "${preset.name} · ${(progress * 100f).toInt()}%",
                    color = Color.White,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(4.dp))
                        .padding(horizontal = 5.dp, vertical = 1.dp)
                )
            }
            else -> {
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    CircularProgressIndicator(Modifier.size(18.dp), color = ApexPalette.NeonCyan, strokeWidth = 2.dp)
                    Text("Loading preview…", color = Color.White, fontSize = 9.sp)
                }
            }
        }
    }
}
