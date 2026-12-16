package com.apexstudio.app.ui.screens.editor

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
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
    var durationMs by remember(currentTransition) {
        mutableStateOf(currentTransition?.durationMs ?: 500L)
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

    // The picker keeps a local draft; only the existing Apply callbacks persist it.
    val pickerPreview = remember(fromClip, toClip, selectedTypeId, durationMs) {
        if (selectedTypeId == "none") null else
            com.apexstudio.app.data.export.buildBoundedTransitionPreviewSample(
                fromClip ?: return@remember null,
                toClip ?: return@remember null,
                selectedTypeId,
                durationMs
            )
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
            .background(ApexPalette.BgSurface)
            .border(1.dp, ApexPalette.BorderGlass, RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
            .padding(top = 14.dp, start = 16.dp, end = 16.dp, bottom = 20.dp)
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
            fromClip = fromClip,
            toClip = toClip,
            selectedType = selectedTypeId,
            durationMs = durationMs,
            sample = pickerPreview,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(Modifier.height(12.dp))

        // Category Filter Chips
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
            }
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

                        // Icon
                        Icon(
                            imageVector = trans.icon,
                            contentDescription = trans.name,
                            tint = if (isSelected) ApexPalette.TextPrimary else ApexPalette.NeonCyan,
                            modifier = Modifier.size(28.dp)
                        )

                        // Name
                        Text(
                            text = trans.name,
                            color = ApexPalette.TextPrimary,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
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
                Text(
                    TransitionLibrary.formatDuration(durationMs),
                    color = ApexPalette.NeonCyan,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Slider(
                value = durationMs.toFloat(),
                onValueChange = { durationMs = it.toLong() },
                valueRange = 100f..2000f,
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
                            .clickable { durationMs = presetMs }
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

        // Bottom Action Buttons
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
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
                enabled = canApplySelectedTransition,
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
                Text("Apply", fontSize = 13.sp, fontWeight = FontWeight.Bold)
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
    fromClip: MediaClip?,
    toClip: MediaClip?,
    selectedType: String,
    durationMs: Long,
    sample: com.apexstudio.app.data.export.TransitionPreviewSample?,
    modifier: Modifier,
) {
    val context = LocalContext.current
    val builtinIndex = remember(selectedType) {
        com.apexstudio.app.data.gl.PackedTransitionGlEffect.builtinTypeIndex(selectedType)
    }
    // Real preview for builtin transitions: the boundary frames are decoded
    // once and composited on the CPU with the exact math of the export
    // shader (TransitionCompositeMath). The previous implementation tried to
    // spin up a full Media3 CompositionPlayer inside this sheet; any failure
    // in that chain silently degraded the panel to the illustrative fallback
    // below, which was also called without source frames.
    var stillPreview by remember {
        mutableStateOf<com.apexstudio.app.data.export.TransitionStillPreview?>(null)
    }
    var framesFailed by remember { mutableStateOf(false) }
    // Keyed ONLY by sample: switching transition type must not reload or
    // release the still preview while its last frame is on screen
    // (recycled-bitmap crash / black preview, 13 Dec 2026).
    // NOTE: currentFrame is deliberately NOT cleared here — the loading
    // state keeps drawing the last good (non-black) frame until a valid
    // replacement exists, instead of flashing/blacking out.
    LaunchedEffect(sample) {
        stillPreview = null
        framesFailed = false
        if (sample != null) {
            val loaded = com.apexstudio.app.data.export.loadTransitionStillPreview(
                context.applicationContext, sample
            )
            // loadTransitionStillPreview now refuses all-black source frames,
            // so a non-null preview can still only be trusted after the
            // per-frame black check below; a null load is a labelled failure.
            if (loaded != null) stillPreview = loaded else framesFailed = true
        }
    }
    DisposableEffect(stillPreview) {
        val preview = stillPreview
        onDispose { preview?.release() }
    }
    var progress by remember(selectedType) { mutableStateOf(0f) }
    var scrubbing by remember(selectedType) { mutableStateOf(false) }
    LaunchedEffect(stillPreview, selectedType, durationMs, scrubbing) {
        if (stillPreview == null || scrubbing) return@LaunchedEffect
        val animMs = (durationMs * 2L).coerceIn(900L, 2200L)
        val cycleMs = animMs + 500L
        val startMs = withFrameMillis { it }
        while (true) {
            val nowMs = withFrameMillis { it }
            progress = (((nowMs - startMs) % cycleMs).toFloat() / animMs.toFloat()).coerceAtMost(1f)
        }
    }
    var currentFrame by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    LaunchedEffect(stillPreview, builtinIndex, progress) {
        val preview = stillPreview
        val index = builtinIndex
        if (preview != null && index != null) {
            val rendered = withContext(Dispatchers.Default) { preview.frameAt(index, progress) }
            // Keep the last good frame until a valid new one exists —
            // never clear to black on a type switch, and never install an
            // all-black frame. Sole exception: fade/dip-to-black (type 5)
            // at its midpoint, where black is the transition's actual
            // output (alpha is still opaque) rather than a decode failure.
            val intentionalBlack = index == 5 && progress in 0.35f..0.65f
            if (!rendered.isRecycled && (intentionalBlack || !isAllBlackPreviewFrame(rendered))) {
                currentFrame = rendered
            } else if (!intentionalBlack) {
                // An all-black render means the decoded sources were bad;
                // treat exactly like a load failure (labelled sample), and
                // keep the previous good frame on screen if there is one.
                if (currentFrame == null || currentFrame?.isRecycled == true ||
                    isAllBlackPreviewFrame(currentFrame!!)
                ) {
                    framesFailed = true
                }
            }
        }
    }
    Column(modifier) {
        Box(
            Modifier.fillMaxWidth().height(110.dp)
                .clip(RoundedCornerShape(14.dp)).background(ApexPalette.BgDeep)
                .border(1.dp, ApexPalette.BorderGlass, RoundedCornerShape(14.dp))
        ) {
            when {
                selectedType == "none" -> {
                    Row(Modifier.fillMaxSize()) {
                        Box(Modifier.weight(1f).fillMaxHeight().background(Brush.linearGradient(listOf(Color(0xFF1E1B4B), Color(0xFF312E81)))))
                        Box(Modifier.weight(1f).fillMaxHeight().background(Brush.linearGradient(listOf(Color(0xFF065F46), Color(0xFF047857), Color(0xFF0E7490)))))
                    }
                    Text("No transition · straight cut", color = ApexPalette.TextPrimary, fontSize = 10.sp, modifier = Modifier.align(Alignment.BottomCenter).padding(6.dp))
                }
                builtinIndex != null -> {
                    val intentionalBlack = builtinIndex == 5 && progress in 0.35f..0.65f
                    val frame = currentFrame?.takeIf {
                        !it.isRecycled && (intentionalBlack || !isAllBlackPreviewFrame(it))
                    }
                    when {
                        frame != null -> {
                            androidx.compose.foundation.Image(
                                bitmap = frame.asImageBitmap(),
                                contentDescription = "Transition preview",
                                modifier = Modifier.fillMaxSize(),
                                contentScale = androidx.compose.ui.layout.ContentScale.Fit
                            )
                            TransitionPreviewLabels(progress)
                        }
                        // All-black currentFrame (or a failed load) -> labelled
                        // illustrative fallback, NEVER a black box.
                        framesFailed || (currentFrame != null && !intentionalBlack &&
                            (currentFrame!!.isRecycled || isAllBlackPreviewFrame(currentFrame!!))) -> {
                            IllustrativeTransitionFallback(selectedType, 0.5f, null, null, Modifier.fillMaxSize())
                            Text("Couldn't load these clips — showing a sample instead", color = ApexPalette.Warning, fontSize = 9.sp, modifier = Modifier.align(Alignment.TopStart).padding(6.dp))
                        }
                        else -> Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .65f)), contentAlignment = Alignment.Center) {
                            // Only reached with no frame ever loaded (currentFrame
                            // == null and not failed): the translucent scrim over
                            // the panel bg + spinner, with no bitmap drawn.
                            // Once a good frame exists it is kept above instead
                            // of falling through to this loading state.
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                CircularProgressIndicator(Modifier.size(22.dp), color = ApexPalette.NeonCyan, strokeWidth = 2.dp)
                                Text("Loading preview…", color = ApexPalette.TextPrimary, fontSize = 10.sp)
                            }
                        }
                    }
                }
                else -> {
                    // Pack (glpro_) shaders have no CPU replica; keep the
                    // explicitly labelled illustrative fallback for those.
                    IllustrativeTransitionFallback(selectedType, 0.5f, null, null, Modifier.fillMaxSize())
                    Text("Sample preview — your clips will look different", color = ApexPalette.Warning, fontSize = 9.sp, modifier = Modifier.align(Alignment.TopStart).padding(6.dp))
                }
            }
        }
        if (builtinIndex != null && stillPreview != null) {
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

/** Explicitly labelled illustrative fallback used only when real shader playback is unavailable. */
@Composable
private fun IllustrativeTransitionFallback(
    selectedType: String,
    progress: Float,
    clipABitmap: android.graphics.Bitmap?,
    clipBBitmap: android.graphics.Bitmap?,
    modifier: Modifier = Modifier
) {
    val theme = ApexThemeTokens.current
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(ApexPalette.BgDeep)
            .border(1.dp, ApexPalette.BorderGlass, RoundedCornerShape(14.dp))
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val p = progress.coerceIn(0f, 1f)

            // Optional source frames make the fallback understandable; this is not the export shader.
            val clipAImage = clipABitmap?.asImageBitmap()
            val clipBImage = clipBBitmap?.asImageBitmap()
            val clipABrush = Brush.linearGradient(
                listOf(Color(0xFF1E1B4B), Color(0xFF312E81)),
                start = Offset.Zero,
                end = Offset(w, h)
            )
            val clipBBrush = Brush.linearGradient(
                listOf(Color(0xFF065F46), Color(0xFF047857), Color(0xFF0E7490)),
                start = Offset.Zero,
                end = Offset(w, h)
            )

            fun drawClipA(alpha: Float = 1f, topLeft: Offset = Offset.Zero, size: Size = Size(w, h)) {
                if (clipAImage != null) {
                    drawImage(
                        image = clipAImage,
                        dstOffset = IntOffset(topLeft.x.toInt(), topLeft.y.toInt()),
                        dstSize = IntSize(size.width.toInt(), size.height.toInt()),
                        alpha = alpha
                    )
                } else {
                    drawRect(brush = clipABrush, alpha = alpha, topLeft = topLeft, size = size)
                }
            }
            fun drawClipB(alpha: Float = 1f, topLeft: Offset = Offset.Zero, size: Size = Size(w, h)) {
                if (clipBImage != null) {
                    drawImage(
                        image = clipBImage,
                        dstOffset = IntOffset(topLeft.x.toInt(), topLeft.y.toInt()),
                        dstSize = IntSize(size.width.toInt(), size.height.toInt()),
                        alpha = alpha
                    )
                } else {
                    drawRect(brush = clipBBrush, alpha = alpha, topLeft = topLeft, size = size)
                }
            }

            when (selectedType) {
                "cross_dissolve", "cross" -> {
                    drawClipA()
                    drawClipB(alpha = p)
                }

                "fade_black" -> {
                    if (p < 0.5f) {
                        val fadeOut = 1f - (p * 2f)
                        drawClipA(alpha = fadeOut)
                    } else {
                        val fadeIn = (p - 0.5f) * 2f
                        drawClipB(alpha = fadeIn)
                    }
                }

                "fade_white" -> {
                    if (p < 0.5f) {
                        val flash = p * 2f
                        drawClipA()
                        drawRect(color = theme.textPrimary, alpha = flash)
                    } else {
                        val flash = (1f - (p - 0.5f) * 2f)
                        drawClipB()
                        drawRect(color = theme.textPrimary, alpha = flash)
                    }
                }

                "wipe_left", "wipe" -> {
                    drawClipA()
                    val splitX = w * (1f - p)
                    clipRect(left = splitX, top = 0f, right = w, bottom = h) {
                        drawClipB()
                    }
                    drawLine(
                        color = Color(0xFF38BDF8),
                        start = Offset(splitX, 0f),
                        end = Offset(splitX, h),
                        strokeWidth = 3f
                    )
                }

                "wipe_right" -> {
                    drawClipA()
                    val splitX = w * p
                    clipRect(left = 0f, top = 0f, right = splitX, bottom = h) {
                        drawClipB()
                    }
                    drawLine(
                        color = Color(0xFF38BDF8),
                        start = Offset(splitX, 0f),
                        end = Offset(splitX, h),
                        strokeWidth = 3f
                    )
                }

                "wipe_up" -> {
                    drawClipA()
                    val splitY = h * (1f - p)
                    clipRect(left = 0f, top = splitY, right = w, bottom = h) {
                        drawClipB()
                    }
                    drawLine(
                        color = Color(0xFFEC4899),
                        start = Offset(0f, splitY),
                        end = Offset(w, splitY),
                        strokeWidth = 3f
                    )
                }

                "wipe_down" -> {
                    drawClipA()
                    val splitY = h * p
                    clipRect(left = 0f, top = 0f, right = w, bottom = splitY) {
                        drawClipB()
                    }
                    drawLine(
                        color = Color(0xFFEC4899),
                        start = Offset(0f, splitY),
                        end = Offset(w, splitY),
                        strokeWidth = 3f
                    )
                }

                "clock_wipe" -> {
                    drawClipA()
                    val sweepAngle = p * 360f
                    // Clip the real Clip B frame to the sweeping arc
                    clipPath(
                        Path().apply {
                            moveTo(w / 2f, h / 2f)
                            arcTo(
                                rect = Rect(
                                    offset = Offset(-w * 0.25f, -h * 0.25f),
                                    size = Size(w * 1.5f, h * 1.5f)
                                ),
                                startAngleDegrees = -90f,
                                sweepAngleDegrees = sweepAngle,
                                forceMoveTo = false
                            )
                            close()
                        }
                    ) {
                        drawClipB()
                    }
                }

                "zoom_blur", "zoom" -> {
                    val scaleA = 1f + p * 0.5f
                    val scaleB = 1.5f - (1f - p) * 0.5f
                    drawClipA(alpha = (1f - p))
                    drawClipB(alpha = p)
                }

                "slide_left", "slide" -> {
                    val offsetAX = -w * p
                    val offsetBX = w * (1f - p)
                    clipRect(left = 0f, top = 0f, right = w, bottom = h) {
                        drawClipA(topLeft = Offset(offsetAX, 0f), size = Size(w, h))
                        drawClipB(topLeft = Offset(offsetBX, 0f), size = Size(w, h))
                    }
                }

                "slide_right" -> {
                    val offsetAX = w * p
                    val offsetBX = -w * (1f - p)
                    clipRect(left = 0f, top = 0f, right = w, bottom = h) {
                        drawClipA(topLeft = Offset(offsetAX, 0f), size = Size(w, h))
                        drawClipB(topLeft = Offset(offsetBX, 0f), size = Size(w, h))
                    }
                }

                "slide_up" -> {
                    val offsetAY = -h * p
                    val offsetBY = h * (1f - p)
                    clipRect(left = 0f, top = 0f, right = w, bottom = h) {
                        drawClipA(topLeft = Offset(0f, offsetAY), size = Size(w, h))
                        drawClipB(topLeft = Offset(0f, offsetBY), size = Size(w, h))
                    }
                }

                "glitch" -> {
                    drawClipA()
                    if (p > 0.1f) {
                        // Render glitch scanlines & RGB offsets
                        val sliceH = h / 8f
                        for (i in 0 until 8) {
                            val sliceY = i * sliceH
                            val shift = ((i % 3) - 1) * 20f * (1f - kotlin.math.abs(p - 0.5f) * 2f)
                            clipRect(left = 0f, top = sliceY, right = w, bottom = sliceY + sliceH) {
                                if (i % 2 == 0) {
                                    drawClipB(topLeft = Offset(shift, 0f), size = Size(w, h))
                                } else {
                                    drawClipA(topLeft = Offset(-shift, 0f), size = Size(w, h))
                                }
                            }
                        }
                    }
                    if (p > 0.6f) {
                        drawClipB(alpha = (p - 0.6f) * 2.5f)
                    }
                }

                "light_leak" -> {
                    drawClipA()
                    drawClipB(alpha = p)
                    val flare = kotlin.math.sin(p * PI.toFloat())
                    drawCircle(
                        brush = Brush.radialGradient(
                            listOf(Color(0xFFFDE047).copy(alpha = 0.9f * flare), Color.Transparent),
                            center = Offset(w * p, h * 0.5f),
                            radius = w * 0.6f
                        ),
                        radius = w * 0.6f,
                        center = Offset(w * p, h * 0.5f)
                    )
                }

                "cross_blur" -> {
                    // Defocus blend: crossfade + horizontal streaks suggesting blur
                    drawClipA(alpha = 1f - p)
                    drawClipB(alpha = p)
                    val blurAmt = kotlin.math.sin(p * PI.toFloat())
                    if (blurAmt > 0.05f) {
                        for (i in 0 until 7) {
                            val y = h * (i + 1) / 8f
                            drawLine(
                                color = theme.textPrimary.copy(alpha = 0.08f * blurAmt),
                                start = Offset(0f, y),
                                end = Offset(w, y),
                                strokeWidth = 2f + 6f * blurAmt
                            )
                        }
                    }
                }

                "doorway" -> {
                    // B pushes in from behind, A shrinks toward center
                    val openAmt = p.coerceIn(0f, 1f)
                    val bScale = 1.3f - 0.3f * openAmt
                    val bw = w * bScale
                    val bh = h * bScale
                    drawClipB(
                        topLeft = Offset((w - bw) / 2f, (h - bh) / 2f),
                        size = Size(bw, bh)
                    )
                    val aScale = (1f - openAmt * 0.94f).coerceAtLeast(0.02f)
                    val aw = w * aScale
                    val ah = h * aScale
                    clipRect(left = 0f, top = 0f, right = w, bottom = h) {
                        drawClipA(
                            alpha = 1f - openAmt * openAmt,
                            topLeft = Offset((w - aw) / 2f, (h - ah) / 2f),
                            size = Size(aw, ah)
                        )
                    }
                }

                "pixelize" -> {
                    // Mosaic: draw A/B then overlay a growing grid
                    if (p < 0.5f) drawClipA() else drawClipB()
                    val cells = (3 + (1f - kotlin.math.abs(p - 0.5f) * 2f) * 9).toInt()
                    val cw = w / cells
                    val ch = h / cells
                    for (gx in 0 until cells) {
                        drawLine(
                            color = Color.Black.copy(alpha = 0.25f),
                            start = Offset(gx * cw, 0f),
                            end = Offset(gx * cw, h),
                            strokeWidth = 1f
                        )
                    }
                    for (gy in 0 until cells) {
                        drawLine(
                            color = Color.Black.copy(alpha = 0.25f),
                            start = Offset(0f, gy * ch),
                            end = Offset(w, gy * ch),
                            strokeWidth = 1f
                        )
                    }
                }

                "crosswarp" -> {
                    // Warp sweep: A slides right bowing, B enters from left
                    val bow = kotlin.math.sin(p * PI.toFloat()) * h * 0.08f
                    val sweep = w * p
                    clipRect(left = 0f, top = 0f, right = w, bottom = h) {
                        drawClipA(topLeft = Offset(sweep * 0.9f, bow * (1f - p)), size = Size(w, h))
                        drawClipB(topLeft = Offset(-w * (1f - p) * 0.9f, -bow * p), size = Size(w, h))
                    }
                    // warp seam glow
                    val seamX = w * (1f - p)
                    drawLine(
                        color = Color(0xFFF472B6).copy(alpha = 0.5f * kotlin.math.sin(p * PI.toFloat())),
                        start = Offset(seamX, 0f),
                        end = Offset(seamX, h),
                        strokeWidth = 4f
                    )
                }

                else -> {
                    // Phase 4: GL Pro shaders — generic dip-through-black with
                    // a push-zoom approximation (the export runs the real GLSL).
                    if (selectedType.startsWith("glpro_")) {
                        val dip = kotlin.math.sin(p * kotlin.math.PI).toFloat()
                        val zoom = 1f + 0.12f * dip
                        val dw = w * zoom
                        val dh = h * zoom
                        val off = Offset((w - dw) / 2f, (h - dh) / 2f)
                        if (p < 0.5f) {
                            drawClipA(
                                alpha = 1f - dip,
                                topLeft = off,
                                size = Size(dw, dh)
                            )
                        } else {
                            drawClipB(
                                alpha = dip,
                                topLeft = off,
                                size = Size(dw, dh)
                            )
                        }
                        // Black dip overlay at mid-transition.
                        drawRect(color = Color.Black, alpha = dip * 0.55f)
                    } else {
                        // Default cut
                        if (p < 0.5f) drawClipA()
                        else drawClipB()
                    }
                }
            }
        }

        TransitionPreviewLabels(progress)
    }
}
