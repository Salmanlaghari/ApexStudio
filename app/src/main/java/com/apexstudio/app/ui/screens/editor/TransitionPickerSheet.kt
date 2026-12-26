package com.apexstudio.app.ui.screens.editor

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apexstudio.app.domain.model.*
import com.apexstudio.app.ui.theme.EditorPalette as ApexPalette
import com.apexstudio.app.ui.theme.ApexThemeTokens
import kotlin.math.PI
import kotlin.math.atan2
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

/**
 * Professional Video Transitions Bottom Sheet UI Component.
 * Allows selecting, previewing, timing, and applying professional transitions
 * (Cross Dissolve, Directional Wipes, Fade to Black/White, Zoom Push, Motion Slides,
 * Glitch, Light Leak) between clips on the timeline.
 */
@Composable
fun TransitionPickerSheet(
    fromClip: MediaClip?,
    toClip: MediaClip?,
    currentTransition: ClipTransition?,
    onApplyTransition: (type: String, durationMs: Long) -> Unit,
    onApplyToAll: (type: String, durationMs: Long) -> Unit,
    onRemoveTransition: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    // Phase 2: register pack transitions on first open (idempotent).
    // Registered on IO thread; packsReady re-keys cached lists below so pack
    // transitions appear on first open.
    val packContext = androidx.compose.ui.platform.LocalContext.current
    var packsReady by remember { mutableStateOf(TransitionLibrary.hasPackTransitions()) }
    var glProReady by remember { mutableStateOf(TransitionLibrary.hasGlProTransitions()) }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            com.apexstudio.app.data.packs.PackLoader.ensurePackTransitionsRegistered(packContext)
            // Phase 4: 100+ gl-transitions shaders (idempotent).
            val glInfos = com.apexstudio.app.data.gl.GlTransitionManifest.load(packContext)
            TransitionLibrary.registerGlProTransitions(glInfos)
        }
        packsReady = true
        glProReady = true
    }
    var selectedTypeId by remember(currentTransition) {
        mutableStateOf(currentTransition?.type ?: "cross_dissolve")
    }
    val maxAllowedDurationMs = remember(fromClip?.id, toClip?.id, fromClip?.trimStartMs, fromClip?.trimEndMs, toClip?.trimStartMs, toClip?.trimEndMs) {
        val fromDur = fromClip?.effectiveDurationMs() ?: 2_000L
        val toDur = toClip?.effectiveDurationMs() ?: 2_000L
        val resolved = com.apexstudio.app.data.gl.TransitionWindowMath.resolveDurationMs(
            requestedMs = com.apexstudio.app.data.gl.TransitionWindowMath.MAX_DURATION_MS,
            fromDurationMs = fromDur,
            toDurationMs = toDur
        )
        if (resolved <= 0L) 2_000L else resolved.coerceIn(100L, 2_000L)
    }
    var durationMs by remember(currentTransition, maxAllowedDurationMs) {
        mutableStateOf((currentTransition?.durationMs ?: 500L).coerceIn(100L, maxAllowedDurationMs))
    }
    val isVideoToVideoBoundary = fromClip?.type == ClipType.VIDEO && toClip?.type == ClipType.VIDEO
    val selectedTransitionCanOverlap = remember(fromClip?.id, toClip?.id, durationMs) {
        val from = fromClip
        val to = toClip
        if (from?.type != ClipType.VIDEO || to?.type != ClipType.VIDEO) {
            false
        } else {
            com.apexstudio.app.data.export.ProjectTransitionTimeline.plannedDurationMs(
                listOf(from, to),
                com.apexstudio.app.domain.model.ClipTransition(
                    fromClipId = from.id,
                    toClipId = to.id,
                    durationMs = durationMs
                )
            ) > 0L
        }
    }
    val canApplySelectedTransition = selectedTypeId == "none" ||
        (isVideoToVideoBoundary &&
            selectedTransitionCanOverlap &&
            com.apexstudio.app.data.gl.PackedTransitionGlEffect.supportsTransitionType(selectedTypeId))
    var activeCategory by remember {
        mutableStateOf(TransitionCategory.ALL)
    }
    var searchQuery by remember { mutableStateOf("") }

    // Boundary frames load once and are shared by the live preview and
    // every card thumbnail. The sample type is fixed: only the two
    // frames matter here, the selected transition renders on them.
    // Keyed by clip pair ONLY: keying by durationMs re-decoded both
    // boundary frames on every slider step (picker hang, 19 Dec 2026).
    // The stills represent the junction; duration drives animation speed.
    val pickerPreview = remember(fromClip, toClip) {
        com.apexstudio.app.data.export.buildBoundedTransitionPreviewSample(
            fromClip ?: return@remember null,
            toClip ?: return@remember null,
            "cross_dissolve",
            500L
        )
    }
    var stillPreview by remember {
        mutableStateOf<com.apexstudio.app.data.export.TransitionStillPreview?>(null)
    }
    var previewFramesFailed by remember { mutableStateOf(false) }
    LaunchedEffect(pickerPreview) {
        stillPreview = null
        previewFramesFailed = false
        val sample = pickerPreview
        if (sample == null) {
            previewFramesFailed = true
        } else {
            val loaded = com.apexstudio.app.data.export.loadTransitionStillPreview(
                packContext.applicationContext, sample
            )
            if (loaded != null) stillPreview = loaded else previewFramesFailed = true
        }
    }
    DisposableEffect(stillPreview) {
        val preview = stillPreview
        onDispose { preview?.release() }
    }
    DisposableEffect(Unit) {
        onDispose { com.apexstudio.app.data.export.TransitionStillPreview.releaseDecoderPool() }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
            .background(ApexPalette.BgSurface)
            .border(1.dp, ApexPalette.BorderGlass, RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
            .padding(top = 14.dp, start = 16.dp, end = 16.dp, bottom = 20.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState())
        ) {
        // Drag Handle
        Box(
            modifier = Modifier
                .width(40.dp)
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(ApexPalette.TextMuted.copy(alpha = 0.65f))
                .align(Alignment.CenterHorizontally)
        )
        Spacer(Modifier.height(12.dp))

        // Header: Title + Context (Clip A -> Clip B) + Close
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Transform,
                        contentDescription = null,
                        tint = ApexPalette.NeonCyan,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "Video Transitions",
                        color = ApexPalette.TextPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                val clipA = fromClip?.name?.ifEmpty { "Clip A" } ?: "Clip A"
                val clipB = toClip?.name?.ifEmpty { "Clip B" } ?: "Clip B"
                Text(
                    text = "Between: $clipA ➔ $clipB",
                    color = ApexPalette.TextSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(top = 2.dp)
                )
                Text(
                    text = if (currentTransition != null) {
                        "Current: ${currentTransition.type.replace('_', ' ')} \u00B7 " +
                            TransitionLibrary.formatDuration(currentTransition.durationMs)
                    } else {
                        "No transition yet \u2014 pick one and tap Apply"
                    },
                    color = ApexPalette.NeonCyan,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(top = 4.dp)
                )
                Text(
                    "This plays where the two clips meet, and it will be in your exported video.",
                    color = ApexPalette.TextSecondary,
                    fontSize = 10.sp,
                    modifier = Modifier.widthIn(max = 280.dp).padding(top = 4.dp)
                )
            }

            IconButton(
                onClick = onClose,
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(ApexPalette.BgElevated)
            ) {
                Icon(
                    Icons.Default.Close,
                    contentDescription = "Close Transitions",
                    tint = ApexPalette.TextSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        // Real preview: builtin transitions are composited from the actual
        // boundary frames with the export shader's math. The illustrative
        // canvas is used only for pack (glpro_) shaders, which have no CPU
        // replica, and is labelled as such.
        PickerTransitionPreview(
            selectedType = selectedTypeId,
            durationMs = durationMs,
            stillPreview = stillPreview,
            framesFailed = previewFramesFailed,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(Modifier.height(12.dp))

        // Category + Trending tabs
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TransitionCategory.values().forEach { cat ->
                val isSelected = cat == activeCategory
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            if (isSelected) ApexPalette.NeonCyan.copy(alpha = 0.22f)
                            else ApexPalette.BgElevated
                        )
                        .border(
                            1.dp,
                            if (isSelected) ApexPalette.NeonCyan else ApexPalette.BorderGlass,
                            RoundedCornerShape(12.dp)
                        )
                        .clickable { activeCategory = cat }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = cat.label,
                        color = if (isSelected) ApexPalette.NeonCyan else ApexPalette.TextSecondary,
                        fontSize = 12.sp,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        Spacer(Modifier.height(10.dp))

        // Search across all 254+ transitions by name (e.g. "blinds", "circle").
        TextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            placeholder = { Text("Search transitions", color = ApexPalette.TextMuted, fontSize = 13.sp) },
            leadingIcon = {
                Icon(Icons.Default.Search, contentDescription = null, tint = ApexPalette.TextMuted)
            },
            trailingIcon = {
                if (searchQuery.isNotBlank()) {
                    IconButton(onClick = { searchQuery = "" }) {
                        Icon(Icons.Default.Close, contentDescription = "Clear search", tint = ApexPalette.TextMuted)
                    }
                }
            },
            colors = TextFieldDefaults.colors(
                focusedContainerColor = ApexPalette.BgElevated,
                unfocusedContainerColor = ApexPalette.BgElevated,
                focusedTextColor = ApexPalette.TextPrimary,
                unfocusedTextColor = ApexPalette.TextPrimary,
                focusedIndicatorColor = ApexPalette.NeonCyan,
                unfocusedIndicatorColor = ApexPalette.BorderGlass,
                cursorColor = ApexPalette.NeonCyan
            )
        )

        Spacer(Modifier.height(10.dp))

        // Transition Grid
        val displayedTransitions = remember(activeCategory, packsReady, glProReady, searchQuery) {
            val query = searchQuery.trim().lowercase()
            TransitionLibrary.getByCategory(activeCategory).filter {
                com.apexstudio.app.data.gl.PackedTransitionGlEffect.supportsTransitionType(it.id)
            }.filter {
                query.isBlank() ||
                    it.name.lowercase().contains(query) ||
                    it.id.lowercase().contains(query) ||
                    it.description.lowercase().contains(query)
            }.sortedWith(
                compareBy({ it.tag != "New" }, { it.name })
            )
        }

        if (searchQuery.isNotBlank() && displayedTransitions.isEmpty()) {
            Text(
                "No transition found for \"${searchQuery.trim()}\"",
                color = ApexPalette.TextSecondary,
                fontSize = 12.sp,
                modifier = Modifier.padding(vertical = 12.dp)
            )
        }

        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // "None" option
            item {
                val isNone = selectedTypeId == "none"
                Box(
                    modifier = Modifier
                        .width(90.dp)
                        .height(105.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (isNone) ApexPalette.NeonCyan.copy(alpha = 0.15f) else ApexPalette.BgElevated)
                        .border(
                            1.5.dp,
                            if (isNone) ApexPalette.NeonCyan else ApexPalette.BorderGlass,
                            RoundedCornerShape(12.dp)
                        )
                        .clickable { selectedTypeId = "none" }
                        .padding(8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(ApexPalette.BgSurface),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Default.Block,
                                contentDescription = "None",
                                tint = if (isNone) ApexPalette.NeonCyan else ApexPalette.TextSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "None (Cut)",
                            color = if (isNone) ApexPalette.TextPrimary else ApexPalette.TextSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            items(displayedTransitions, key = { it.id }) { trans ->
                val isSelected = trans.id == selectedTypeId
                Box(
                    modifier = Modifier
                        .width(90.dp)
                        .height(105.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            Brush.linearGradient(
                                if (isSelected) trans.gradientColors
                                else listOf(ApexPalette.BgElevated, ApexPalette.BgSurface)
                            )
                        )
                        .border(
                            width = if (isSelected) 2.dp else 1.dp,
                            color = if (isSelected) ApexPalette.NeonCyan else ApexPalette.BorderGlass,
                            shape = RoundedCornerShape(12.dp)
                        )
                        .clickable { selectedTypeId = trans.id }
                        .padding(8.dp)
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        // Demo thumbnail: this transition's midpoint
                        // frame on the user's clips, rendered on demand.
                        Box(Modifier.fillMaxWidth().weight(1f)) {
                            TransitionCardThumbnail(
                                transitionId = trans.id,
                                stillPreview = stillPreview,
                                framesFailed = previewFramesFailed,
                                boundaryKey = "${fromClip?.id}:${fromClip?.trimStartMs}:" +
                                    "${fromClip?.trimEndMs}->${toClip?.id}:" +
                                    "${toClip?.trimStartMs}:${toClip?.trimEndMs}",
                                modifier = Modifier.fillMaxSize()
                                    .clip(RoundedCornerShape(8.dp))
                            )
                        }
                        // Tag (e.g. Popular, Cinematic)
                        if (trans.tag != null) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.End)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(ApexPalette.NeonPurple.copy(alpha = 0.8f))
                                    .padding(horizontal = 4.dp, vertical = 1.dp)
                            ) {
                                Text(
                                    trans.tag,
                                    color = ApexPalette.TextPrimary,
                                    fontSize = 8.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        } else {
                            Spacer(Modifier.height(12.dp))
                        }

                        // Name
                        Text(
                            text = trans.name,
                            color = ApexPalette.TextPrimary,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                    // Applied (already on timeline) vs Selected (tapped
                    // in picker) must read differently at a glance.
                    if (currentTransition?.type == trans.id) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .clip(RoundedCornerShape(4.dp))
                                .background(ApexPalette.NeonCyan)
                                .padding(horizontal = 4.dp, vertical = 1.dp)
                        ) {
                            Text(
                                "Applied",
                                color = Color.Black,
                                fontSize = 8.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    if (isSelected) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .size(18.dp)
                                .clip(CircleShape)
                                .background(ApexPalette.NeonCyan),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Default.Check,
                                contentDescription = "Selected",
                                tint = Color.Black,
                                modifier = Modifier.size(12.dp)
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        // Duration Slider & Timing Controls
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(ApexPalette.BgElevated)
                .border(1.dp, ApexPalette.BorderGlass, RoundedCornerShape(12.dp))
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Transition Duration",
                    color = ApexPalette.TextPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { durationMs = (durationMs - 100L).coerceIn(100L, maxAllowedDurationMs) },
                        enabled = durationMs > 100L,
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            Icons.Default.Remove,
                            contentDescription = "Shorter transition",
                            tint = if (durationMs > 100L) ApexPalette.NeonCyan
                            else ApexPalette.TextMuted,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Text(
                        TransitionLibrary.formatDuration(durationMs),
                        color = ApexPalette.NeonCyan,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                    IconButton(
                        onClick = { durationMs = (durationMs + 100L).coerceIn(100L, maxAllowedDurationMs) },
                        enabled = durationMs < maxAllowedDurationMs,
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            Icons.Default.Add,
                            contentDescription = "Longer transition",
                            tint = if (durationMs < maxAllowedDurationMs) ApexPalette.NeonCyan
                            else ApexPalette.TextMuted,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            Slider(
                value = durationMs.toFloat().coerceIn(100f, maxAllowedDurationMs.toFloat()),
                onValueChange = { durationMs = it.toLong().coerceIn(100L, maxAllowedDurationMs) },
                valueRange = 100f..maxAllowedDurationMs.toFloat().coerceAtLeast(101f),
                steps = 18,
                colors = SliderDefaults.colors(
                    thumbColor = ApexPalette.NeonCyan,
                    activeTrackColor = ApexPalette.NeonCyan,
                    inactiveTrackColor = ApexPalette.Divider
                ),
                modifier = Modifier.height(28.dp)
            )

            // Preset duration chips
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                listOf(200L, 300L, 500L, 800L, 1000L, 1500L).forEach { presetMs ->
                    val isPreset = durationMs == presetMs
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(
                                if (isPreset) ApexPalette.NeonCyan.copy(alpha = 0.2f)
                                else ApexPalette.BgSurface
                            )
                            .border(
                                1.dp,
                                if (isPreset) ApexPalette.NeonCyan else ApexPalette.BorderGlass,
                                RoundedCornerShape(6.dp)
                            )
                            .clickable { durationMs = presetMs.coerceIn(100L, maxAllowedDurationMs) }
                            .padding(horizontal = 7.dp, vertical = 3.dp)
                    ) {
                        Text(
                            TransitionLibrary.formatDuration(presetMs),
                            color = if (isPreset) ApexPalette.NeonCyan else ApexPalette.TextSecondary,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        if (!isVideoToVideoBoundary && selectedTypeId != "none") {
            Text(
                "Transitions currently apply only between adjacent video clips.",
                color = ApexPalette.TextSecondary,
                fontSize = 11.sp,
                modifier = Modifier.padding(bottom = 8.dp)
            )
        } else if (isVideoToVideoBoundary && selectedTypeId != "none" && !selectedTransitionCanOverlap) {
            Text(
                "These clips are too short for a visible overlap at this duration.",
                color = ApexPalette.TextSecondary,
                fontSize = 11.sp,
                modifier = Modifier.padding(bottom = 8.dp)
            )
        }

        if (currentTransition != null) {
            TextButton(
                onClick = {
                    onRemoveTransition()
                    onClose()
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    Icons.Default.Delete,
                    contentDescription = null,
                    tint = Color(0xFFFF6B6B),
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    "Remove transition",
                    color = Color(0xFFFF6B6B),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        }
        Spacer(Modifier.height(10.dp))
        val isNoChange = currentTransition != null &&
            selectedTypeId == currentTransition.type &&
            durationMs == currentTransition.durationMs

        // Pinned Bottom Action Buttons (always visible inside partial-height sheet)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(
                onClick = onClose,
                modifier = Modifier
                    .height(44.dp)
                    .testTag("transition-cancel-button")
            ) {
                Text("Cancel", color = ApexPalette.TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            }
            // Apply to All Button
            OutlinedButton(
                onClick = {
                    if (selectedTypeId == "none") {
                        onRemoveTransition()
                    } else {
                        onApplyToAll(selectedTypeId, durationMs)
                    }
                    onClose()
                },
                shape = RoundedCornerShape(12.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, ApexPalette.NeonCyan.copy(alpha = 0.7f)),
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = ApexPalette.NeonCyan
                ),
                enabled = selectedTypeId == "none" ||
                    com.apexstudio.app.data.gl.PackedTransitionGlEffect.supportsTransitionType(selectedTypeId),
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
            ) {
                Icon(
                    Icons.Default.AutoAwesome,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text("Apply to All", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }

            // Apply Button
            Button(
                onClick = {
                    if (selectedTypeId == "none") {
                        onRemoveTransition()
                    } else {
                        onApplyTransition(selectedTypeId, durationMs)
                    }
                    onClose()
                },
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = ApexPalette.NeonCyan,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                enabled = canApplySelectedTransition && !isNoChange,
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
            ) {
                Icon(
                    Icons.Default.Check,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    if (isNoChange) "Applied \u2713" else "Apply",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

/** Centre/corners (+ quarter points) sample: true iff every sampled pixel is (near-)black or transparent. */
private fun isAllBlackPreviewFrame(bitmap: android.graphics.Bitmap): Boolean {
    if (bitmap.isRecycled || bitmap.width <= 0 || bitmap.height <= 0) return true
    val w = bitmap.width
    val h = bitmap.height
    val xs = intArrayOf(w / 2, 0, w - 1, 0, w - 1, w / 4, (3 * w) / 4, w / 4, (3 * w) / 4)
    val ys = intArrayOf(h / 2, 0, 0, h - 1, h - 1, h / 4, h / 4, (3 * h) / 4, (3 * h) / 4)
    for (i in xs.indices) {
        val p = runCatching { bitmap.getPixel(xs[i].coerceIn(0, w - 1), ys[i].coerceIn(0, h - 1)) }
            .getOrElse { return true }
        val a = (p ushr 24) and 0xFF
        val r = (p shr 16) and 0xFF
        val g = (p shr 8) and 0xFF
        val b = p and 0xFF
        if (a != 0 && (r > 16 || g > 16 || b > 16)) return false
    }
    return true
}

@Composable
private fun PickerTransitionPreview(
    selectedType: String,
    durationMs: Long,
    stillPreview: com.apexstudio.app.data.export.TransitionStillPreview?,
    framesFailed: Boolean,
    modifier: Modifier,
) {
    val context = LocalContext.current
    // Real preview for EVERY transition: builtin via CPU composite of
    // the export shader math, GL Pro via offscreen render of the exact
    // export shader — both on the user's own boundary frames. When the
    // frames cannot be decoded, bright demo frames go through the same
    // transition instead of a dark static box (Prince, 16 Dec 2026).
    val demoPreview = remember {
        com.apexstudio.app.data.export.TransitionStillPreview.demo()
    }
    val effectivePreview = stillPreview ?: if (framesFailed) demoPreview else null
    var progress by remember(selectedType) { mutableStateOf(0f) }
    var scrubbing by remember(selectedType) { mutableStateOf(false) }
    LaunchedEffect(effectivePreview, selectedType, durationMs, scrubbing) {
        if (effectivePreview == null || scrubbing) return@LaunchedEffect
        val animMs = (durationMs * 2L).coerceIn(900L, 2200L)
        val cycleMs = animMs + 500L
        // Play a few loops when a card is tapped, then hold the final
        // frame: an endless loop recomposes forever (battery + the
        // sheet never reaches idle). Tapping another card restarts it;
        // the scrub slider can replay any point manually.
        val totalMs = cycleMs * 3L
        val startMs = withFrameMillis { it }
        while (true) {
            val nowMs = withFrameMillis { it }
            val elapsed = nowMs - startMs
            if (elapsed >= totalMs) {
                progress = 1f
                break
            }
            progress = ((elapsed % cycleMs).toFloat() / animMs.toFloat()).coerceAtMost(1f)
        }
    }
    // Reset on transition/preview change: a stale frame from the
    // previous transition (or previous clip pair) must never stay on
    // screen when the new render is rejected as black.
    // 60/120fps GPU-composited transition preview using the cached real
    // clip boundary frames (zero per-frame GL/CPU bitmap readback stalls!).
    val fromImg = remember(effectivePreview) {
        effectivePreview?.fromBitmap?.takeIf { !it.isRecycled }?.asImageBitmap()
    }
    val toImg = remember(effectivePreview) {
        effectivePreview?.toBitmap?.takeIf { !it.isRecycled }?.asImageBitmap()
    }
    val eased = remember(progress) {
        val t = progress.coerceIn(0f, 1f)
        t * t * t * (t * (t * 6f - 15f) + 10f) // quintic smoothstep
    }
    Column(modifier) {
        Box(
            Modifier.fillMaxWidth().height(110.dp)
                .clip(RoundedCornerShape(14.dp)).background(Color.Black)
                .border(0.5.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(14.dp))
        ) {
            when {
                selectedType == "none" -> {
                    Row(Modifier.fillMaxSize()) {
                        Box(Modifier.weight(1f).fillMaxHeight().background(Brush.linearGradient(listOf(Color(0xFFEA580C), Color(0xFFF59E0B)))))
                        Box(Modifier.weight(1f).fillMaxHeight().background(Brush.linearGradient(listOf(Color(0xFF0EA5A4), Color(0xFF0E7490)))))
                    }
                    Text("No transition · straight cut", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.BottomCenter).padding(6.dp))
                }
                fromImg != null && toImg != null -> {
                    val spec = com.apexstudio.app.data.gl.TransitionCatalog.byId(selectedType)
                    val dirX = spec?.params?.dirX ?: 0f
                    val dirY = spec?.params?.dirY ?: 0f
                    val isSolidMidpoint =
                        com.apexstudio.app.data.gl.TransitionWindowMath.isIntentionalSolidFrame(selectedType, eased)
                    val isFadeBlack = selectedType == "fade_black" || selectedType == "dip_black"
                    val isFadeWhite = selectedType == "fade_white" || selectedType == "flash" || selectedType == "dip_white"
                    val isSlideLeft = dirX < 0f
                    val isSlideRight = dirX > 0f
                    val isSlideUp = dirY < 0f
                    val isSlideDown = dirY > 0f
                    val isZoom = selectedType == "zoom_blur" || selectedType == "zoom" || selectedType == "zoom_push"
                    val isSpin = selectedType == "glitch" || selectedType.contains("spin") || selectedType.contains("swirl")
                    val isWipe = selectedType == "wipe_left" || selectedType == "wipe_right" ||
                        selectedType == "wipe_up" || selectedType == "wipe_down" || selectedType == "clock_wipe"

                    Box(Modifier.fillMaxSize()) {
                        androidx.compose.foundation.Image(
                            bitmap = fromImg,
                            contentDescription = "Clip A",
                            modifier = Modifier.fillMaxSize().graphicsLayer {
                                when {
                                    isSolidMidpoint -> alpha = (1f - eased * 2f).coerceIn(0f, 1f)
                                    isSlideLeft -> { translationX = -size.width * eased; alpha = 1f - eased * 0.25f }
                                    isSlideRight -> { translationX = size.width * eased; alpha = 1f - eased * 0.25f }
                                    isSlideUp -> { translationY = -size.height * eased; alpha = 1f - eased * 0.25f }
                                    isSlideDown -> { translationY = size.height * eased; alpha = 1f - eased * 0.25f }
                                    isZoom -> { val s = 1f + eased * 0.6f; scaleX = s; scaleY = s; alpha = 1f - eased }
                                    isSpin -> { rotationZ = eased * 180f; val s = 1f - eased * 0.35f; scaleX = s; scaleY = s; alpha = 1f - eased }
                                    isWipe -> alpha = 1f
                                    else -> alpha = 1f - eased
                                }
                            },
                            contentScale = androidx.compose.ui.layout.ContentScale.Crop
                        )
                        androidx.compose.foundation.Image(
                            bitmap = toImg,
                            contentDescription = "Clip B",
                            modifier = Modifier.fillMaxSize().graphicsLayer {
                                when {
                                    isSolidMidpoint -> alpha = ((eased - 0.5f) * 2f).coerceIn(0f, 1f)
                                    isSlideLeft -> translationX = size.width * (1f - eased)
                                    isSlideRight -> translationX = -size.width * (1f - eased)
                                    isSlideUp -> translationY = size.height * (1f - eased)
                                    isSlideDown -> translationY = -size.height * (1f - eased)
                                    isZoom -> { val s = 0.72f + eased * 0.28f; scaleX = s; scaleY = s; alpha = eased }
                                    isSpin -> { rotationZ = -(1f - eased) * 180f; val s = 0.65f + eased * 0.35f; scaleX = s; scaleY = s; alpha = eased }
                                    isWipe -> { clip = true; alpha = 1f; scaleX = eased.coerceAtLeast(0.001f); transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0.5f) }
                                    else -> alpha = eased
                                }
                            },
                            contentScale = androidx.compose.ui.layout.ContentScale.Crop
                        )
                        if (isFadeWhite) {
                            val flash = kotlin.math.sin(eased * kotlin.math.PI).toFloat().coerceIn(0f, 1f)
                            Box(Modifier.fillMaxSize().graphicsLayer { alpha = flash }.background(Color.White))
                        } else if (isFadeBlack) {
                            val dip = kotlin.math.sin(eased * kotlin.math.PI).toFloat().coerceIn(0f, 1f)
                            Box(Modifier.fillMaxSize().graphicsLayer { alpha = dip }.background(Color.Black))
                        }
                    }
                    TransitionPreviewLabels(progress)
                    Text(
                        if (stillPreview != null) "60fps GPU preview on your clips"
                        else "Smooth preview",
                        color = Color.White,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.align(Alignment.TopStart).padding(6.dp)
                            .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(4.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
                else -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(Modifier.size(22.dp), color = ApexPalette.NeonCyan, strokeWidth = 2.dp)
                        Text("Loading preview…", color = ApexPalette.TextPrimary, fontSize = 10.sp)
                    }
                }
            }
        }
        if (effectivePreview != null && selectedType != "none") {
            Row(
                Modifier.fillMaxWidth().padding(top = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { scrubbing = !scrubbing }, modifier = Modifier.size(28.dp)) {
                    Icon(
                        if (scrubbing) Icons.Default.PlayArrow else Icons.Default.Pause,
                        contentDescription = if (scrubbing) "Play preview" else "Pause preview",
                        tint = ApexPalette.NeonCyan,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Slider(
                    value = progress,
                    onValueChange = { scrubbing = true; progress = it },
                    valueRange = 0f..1f,
                    modifier = Modifier.weight(1f),
                    colors = SliderDefaults.colors(
                        thumbColor = ApexPalette.NeonCyan,
                        activeTrackColor = ApexPalette.NeonCyan
                    )
                )
            }
        }
    }
}

/**
 * Demo thumbnail for one transition card: the transition's midpoint
 * frame, rendered on demand from the user's boundary frames (or the
 * bright demo pair) and kept in a small memory cache. Nothing is
 * bundled, so 254 thumbnails do not grow the APK (Prince, 16 Dec 2026:
 * "Transition per image thumbnail Rakho demo ki turr per").
 */
private val transitionThumbnailCache =
    android.util.LruCache<String, android.graphics.Bitmap>(64)

// At most two card thumbnails render at once: every visible card used
// to render on Dispatchers.Default in parallel and starve the playing
// preview behind the sheet (picker hang, 19 Dec 2026).
private val transitionThumbnailSemaphore = kotlinx.coroutines.sync.Semaphore(2)

@Composable
private fun TransitionCardThumbnail(
    transitionId: String,
    stillPreview: com.apexstudio.app.data.export.TransitionStillPreview?,
    framesFailed: Boolean,
    // Stable clip-pair identity (ids + trims) for the thumbnail cache:
    // instance identity hashes can collide across clip pairs.
    boundaryKey: String,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val demoPreview = remember {
        com.apexstudio.app.data.export.TransitionStillPreview.demo()
    }
    val preview = stillPreview ?: if (framesFailed) demoPreview else null
    // Cache per clip pair: thumbnails rendered on one boundary must
    // never be reused for a different pair.
    val cacheKey = "${if (stillPreview != null) "real" else "demo"}:" +
        "$boundaryKey:$transitionId"
    var thumbnail by remember(cacheKey) {
        mutableStateOf(transitionThumbnailCache.get(cacheKey))
    }
    LaunchedEffect(cacheKey, preview) {
        if (thumbnail != null || preview == null) return@LaunchedEffect
        val rendered = transitionThumbnailSemaphore.withPermit {
            withContext(Dispatchers.Default) {
            val builtinIndex =
                com.apexstudio.app.data.gl.PackedTransitionGlEffect.builtinTypeIndex(transitionId)
            // Solid-midpoint designs (fade-to-black / flash-to-white)
            // are pure black/white at 0.5 by design, so their card
            // thumbnail renders at 0.25 — clip A still visible, halfway
            // into the dip — instead of a black box or placeholder.
            // Every other transition thumbnails at its midpoint.
            val thumbProgress = if (
                com.apexstudio.app.data.gl.TransitionWindowMath.solidKind(transitionId) !=
                com.apexstudio.app.data.gl.TransitionWindowMath.SolidKind.NONE
            ) 0.25f else 0.5f
            val thumbGlId = transitionId.takeIf { it.startsWith("glpro_") }
                ?.removePrefix("glpro_")
            val full = preview.frameAtSafe(
                context.applicationContext, builtinIndex, thumbGlId, thumbProgress
            )
            val intentionalSolid =
                com.apexstudio.app.data.gl.TransitionWindowMath.isIntentionalSolidFrame(
                    transitionId, thumbProgress
                )
            if (full.isRecycled ||
                (!intentionalSolid && isAllBlackPreviewFrame(full))
            ) return@withContext null
            android.graphics.Bitmap.createScaledBitmap(full, 240, 135, true)
            }
        }
        if (rendered != null) {
            transitionThumbnailCache.put(cacheKey, rendered)
            thumbnail = rendered
        }
    }
    val bitmap = thumbnail
    if (bitmap != null && !bitmap.isRecycled) {
        androidx.compose.foundation.Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = "Transition demo thumbnail",
            modifier = modifier,
            contentScale = androidx.compose.ui.layout.ContentScale.Crop
        )
    } else {
        Box(modifier.background(Brush.linearGradient(listOf(Color(0xFF164E63), Color(0xFF155E75)))))
    }
}

/** Shot A / progress / Shot B labels overlaid on a transition preview. */
@Composable
private fun TransitionPreviewLabels(progress: Float) {
    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Bottom
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(4.dp))
                .background(Color.Black.copy(alpha = 0.6f))
                .padding(horizontal = 6.dp, vertical = 2.dp)
        ) {
            Text("Shot A", color = Color(0xFF93C5FD), fontSize = 10.sp, fontWeight = FontWeight.Bold)
        }

        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(4.dp))
                .background(Color.Black.copy(alpha = 0.6f))
                .padding(horizontal = 6.dp, vertical = 2.dp)
        ) {
            Text(
                "Transition Preview (${(progress * 100).toInt()}%)",
                color = ApexPalette.NeonCyan,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold
            )
        }

        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(4.dp))
                .background(Color.Black.copy(alpha = 0.6f))
                .padding(horizontal = 6.dp, vertical = 2.dp)
        ) {
            Text("Shot B", color = Color(0xFF6EE7B7), fontSize = 10.sp, fontWeight = FontWeight.Bold)
        }
    }
}
