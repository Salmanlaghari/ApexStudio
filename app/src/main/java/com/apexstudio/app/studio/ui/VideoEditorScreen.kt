package com.apexstudio.app.studio.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.apexstudio.app.studio.state.EditorTool
import com.apexstudio.app.studio.state.MediaLibraryClip
import com.apexstudio.app.studio.state.StickerBadge
import com.apexstudio.app.studio.state.StudioUiState
import com.apexstudio.app.studio.state.StudioViewModel
import com.apexstudio.app.studio.state.TimelineClip
import com.apexstudio.app.studio.state.TransitionStyle
import com.apexstudio.app.studio.state.VideoFilterPreset
import com.apexstudio.app.studio.state.buildVideoFilterColorMatrix
import com.apexstudio.app.studio.state.formatTimeSec
import com.apexstudio.app.studio.theme.BodyFontFamily
import com.apexstudio.app.studio.theme.DisplayFontFamily
import com.apexstudio.app.studio.theme.MonoFontFamily
import com.apexstudio.app.studio.theme.StudioColors
import kotlin.math.roundToInt

/**
 * Interactive Video Editor screen:
 * - Adaptive 3-column desktop/tablet layout (Media Library | 9:16 Preview | Properties)
 * - Clean stacked compact phone layout with Clips / Properties tab switcher
 * - Full interactive bottom multi-track timeline + working tool drawers
 */
@Composable
fun VideoEditorScreen(
    state: StudioUiState,
    vm: StudioViewModel,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(StudioColors.Background)
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            val isWide = maxWidth >= 780.dp
            if (isWide) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    MediaLibraryPanel(
                        clips = state.filteredLibrary,
                        searchQuery = state.searchQuery,
                        onSearchChange = vm::updateSearchQuery,
                        onClipClick = vm::addClipFromLibrary,
                        modifier = Modifier
                            .width(236.dp)
                            .fillMaxHeight(),
                    )
                    CenterVideoPreviewPane(
                        state = state,
                        onTogglePlay = vm::togglePlayPause,
                        onSeek = vm::seekTo,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    )
                    PropertiesInspectorPanel(
                        clip = state.selectedClip,
                        state = state,
                        vm = vm,
                        modifier = Modifier
                            .width(248.dp)
                            .fillMaxHeight(),
                    )
                }
            } else {
                var compactPanel by remember { mutableIntStateOf(1) } // 0 = Clips, 1 = Properties
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CenterVideoPreviewPane(
                        state = state,
                        onTogglePlay = vm::togglePlayPause,
                        onSeek = vm::seekTo,
                        modifier = Modifier
                            .weight(1.1f)
                            .fillMaxWidth(),
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(StudioColors.Panel)
                            .border(1.dp, StudioColors.Border, RoundedCornerShape(10.dp))
                            .padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        listOf("Media Library", "Properties").forEachIndexed { idx, label ->
                            val active = compactPanel == idx
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (active) StudioColors.PanelElevated else Color.Transparent)
                                    .border(
                                        1.dp,
                                        if (active) StudioColors.Violet else Color.Transparent,
                                        RoundedCornerShape(8.dp),
                                    )
                                    .clickable { compactPanel = idx }
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = label,
                                    fontFamily = DisplayFontFamily,
                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                    fontSize = 12.sp,
                                    color = if (active) StudioColors.Cyan else StudioColors.TextSecondary,
                                )
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .weight(0.9f)
                            .fillMaxWidth()
                    ) {
                        if (compactPanel == 0) {
                            MediaLibraryPanel(
                                clips = state.filteredLibrary,
                                searchQuery = state.searchQuery,
                                onSearchChange = vm::updateSearchQuery,
                                onClipClick = vm::addClipFromLibrary,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            PropertiesInspectorPanel(
                                clip = state.selectedClip,
                                state = state,
                                vm = vm,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                }
            }
        }

        // Inline active tool drawer (Trim, Text, Music, Filters, Stickers, Transitions)
        AnimatedVisibility(visible = state.activeTool != null) {
            state.activeTool?.let { tool ->
                ActiveToolDrawer(
                    tool = tool,
                    state = state,
                    vm = vm,
                    onClose = vm::dismissToolDrawer,
                )
            }
        }

        // Toast-like transient notice for split/add actions
        AnimatedVisibility(visible = state.editorNotice != null) {
            state.editorNotice?.let { msg ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = msg,
                        fontFamily = BodyFontFamily,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = StudioColors.Cyan,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(StudioColors.PanelElevated)
                            .border(1.dp, StudioColors.Cyan.copy(alpha = 0.4f), RoundedCornerShape(8.dp))
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }
        }

        VideoTimelineSection(
            state = state,
            onSelectClip = vm::selectClip,
            onSeek = vm::seekTo,
            onToolClick = vm::toggleTool,
        )
    }
}

@Composable
private fun MediaLibraryPanel(
    clips: List<MediaLibraryClip>,
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    onClipClick: (MediaLibraryClip) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(StudioColors.Panel)
            .border(1.dp, StudioColors.Border, RoundedCornerShape(16.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = "Media Library",
            fontFamily = DisplayFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 14.sp,
            color = StudioColors.TextPrimary,
        )

        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchChange,
            placeholder = {
                Text(
                    "Search clips…",
                    fontSize = 12.sp,
                    color = StudioColors.TextMuted,
                )
            },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    tint = StudioColors.TextMuted,
                    modifier = Modifier.size(16.dp),
                )
            },
            singleLine = true,
            shape = RoundedCornerShape(10.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = StudioColors.Cyan,
                unfocusedBorderColor = StudioColors.Border,
                focusedContainerColor = StudioColors.InputBg,
                unfocusedContainerColor = StudioColors.InputBg,
                focusedTextColor = StudioColors.TextPrimary,
                unfocusedTextColor = StudioColors.TextPrimary,
                cursorColor = StudioColors.Cyan,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("media_search_input"),
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (clips.isEmpty()) {
                Text(
                    text = "No clips match \"$searchQuery\"",
                    fontFamily = BodyFontFamily,
                    fontSize = 12.sp,
                    color = StudioColors.TextMuted,
                    modifier = Modifier.padding(vertical = 12.dp),
                )
            }
            clips.forEach { item ->
                val previewPainter = if (LocalInspectionMode.current) painterResource(item.imageRes) else null
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(11.dp))
                        .background(StudioColors.PanelElevated)
                        .border(1.dp, StudioColors.Border, RoundedCornerShape(11.dp))
                        .clickable { onClipClick(item) }
                        .padding(7.dp)
                        .testTag("library_clip_${item.id}"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(9.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = 62.dp, height = 44.dp)
                            .clip(RoundedCornerShape(7.dp))
                    ) {
                        AsyncImage(
                            model = item.imageRes,
                            contentDescription = item.name,
                            placeholder = previewPainter,
                            error = previewPainter,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(3.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(Color.Black.copy(alpha = 0.72f))
                                .padding(horizontal = 4.dp, vertical = 1.dp)
                        ) {
                            Text(
                                text = formatTimeSec(item.durationSec),
                                fontFamily = MonoFontFamily,
                                fontSize = 8.5.sp,
                                color = Color.White,
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = item.name,
                            fontFamily = BodyFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.sp,
                            color = StudioColors.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "${item.category} · ${formatTimeSec(item.durationSec)}",
                            fontFamily = BodyFontFamily,
                            fontSize = 10.5.sp,
                            color = StudioColors.TextSecondary,
                            maxLines = 1,
                        )
                    }
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "Add ${item.name} to timeline",
                        tint = StudioColors.Cyan,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun CenterVideoPreviewPane(
    state: StudioUiState,
    onTogglePlay: () -> Unit,
    onSeek: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val activeClip = state.clipAtPlayhead
    val totalSec = state.totalDurationSec.coerceAtLeast(1f)
    val filterMatrix = activeClip?.let { buildVideoFilterColorMatrix(it.filter) }
    val activeText = state.activeTextAtPlayhead
    val edgeTransition = activeClip != null && activeClip.transition != TransitionStyle.NONE &&
        (state.playheadSec - activeClip.startSec) < 1.0f
    val transitionAlpha = if (edgeTransition && activeClip != null) {
        ((state.playheadSec - activeClip.startSec) / 1.0f).coerceIn(0.35f, 1f)
    } else 1f

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(StudioColors.Panel)
            .border(1.dp, StudioColors.Border, RoundedCornerShape(16.dp))
            .padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // 9:16 video preview frame
        Box(
            modifier = Modifier
                .weight(1f)
                .aspectRatio(9f / 16f, matchHeightConstraintsFirst = true)
                .clip(RoundedCornerShape(14.dp))
                .background(Color.Black)
                .border(1.dp, StudioColors.BorderStrong, RoundedCornerShape(14.dp)),
            contentAlignment = Alignment.Center,
        ) {
            if (activeClip != null) {
                val previewPainter = if (LocalInspectionMode.current) painterResource(activeClip.imageRes) else null
                AsyncImage(
                    model = activeClip.imageRes,
                    contentDescription = "Video preview: ${activeClip.name}",
                    placeholder = previewPainter,
                    error = previewPainter,
                    contentScale = ContentScale.Crop,
                    colorFilter = filterMatrix?.let { ColorFilter.colorMatrix(it) },
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            alpha = activeClip.opacity * transitionAlpha
                            scaleX = activeClip.scale
                            scaleY = activeClip.scale
                            rotationZ = activeClip.rotationDeg
                        },
                )
            }

            // Active clip label top-left
            if (activeClip != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .background(Color.Black.copy(alpha = 0.58f))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = activeClip.name,
                        fontFamily = BodyFontFamily,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color.White,
                        maxLines = 1,
                    )
                }
            }

            // Sticker overlay badge top-right
            state.activeSticker?.let { badge ->
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .background(badge.accent.copy(alpha = 0.9f))
                        .padding(horizontal = 7.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = badge.tag,
                        fontFamily = DisplayFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 9.5.sp,
                        color = Color.White,
                    )
                }
            }

            // Active text overlay
            if (activeText != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 12.dp, vertical = 18.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color.Black.copy(alpha = 0.45f))
                        .border(1.dp, StudioColors.Cyan.copy(alpha = 0.4f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = activeText.text,
                        fontFamily = DisplayFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        // Playback controls + progress bar + time display (00:08 / 00:24)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(StudioColors.AccentGradient)
                    .clickable(onClick = onTogglePlay)
                    .testTag("play_pause_button"),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (state.isPlaying) "Pause" else "Play",
                    tint = StudioColors.Background,
                    modifier = Modifier.size(22.dp),
                )
            }

            Slider(
                value = state.playheadSec.coerceIn(0f, totalSec),
                onValueChange = onSeek,
                valueRange = 0f..totalSec,
                colors = SliderDefaults.colors(
                    thumbColor = StudioColors.Cyan,
                    activeTrackColor = StudioColors.Cyan,
                    inactiveTrackColor = StudioColors.BorderStrong,
                ),
                modifier = Modifier
                    .weight(1f)
                    .testTag("playback_progress_slider"),
            )

            Text(
                text = "${formatTimeSec(state.playheadSec)} / ${formatTimeSec(totalSec)}",
                fontFamily = MonoFontFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 11.5.sp,
                color = StudioColors.TextPrimary,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun PropertiesInspectorPanel(
    clip: TimelineClip?,
    state: StudioUiState,
    vm: StudioViewModel,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(StudioColors.Panel)
            .border(1.dp, StudioColors.Border, RoundedCornerShape(16.dp))
            .padding(12.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "Properties",
                fontFamily = DisplayFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp,
                color = StudioColors.TextPrimary,
            )
            clip?.let {
                Text(
                    text = it.name,
                    fontFamily = BodyFontFamily,
                    fontSize = 11.sp,
                    color = StudioColors.Cyan,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        if (clip == null) {
            Text(
                text = "Select a clip on the timeline to adjust its properties.",
                fontFamily = BodyFontFamily,
                fontSize = 12.sp,
                color = StudioColors.TextMuted,
            )
            return@Column
        }

        StudioSlider(
            label = "Opacity",
            value = clip.opacity,
            range = 0.1f..1f,
            valueLabel = "${(clip.opacity * 100).roundToInt()}%",
            testTag = "prop_opacity_slider",
            onValueChange = vm::setClipOpacity,
        )

        StudioSlider(
            label = "Scale",
            value = clip.scale,
            range = 0.5f..2.0f,
            valueLabel = "${(clip.scale * 100).roundToInt()}%",
            testTag = "prop_scale_slider",
            onValueChange = vm::setClipScale,
        )

        StudioSlider(
            label = "Rotation",
            value = clip.rotationDeg,
            range = -180f..180f,
            valueLabel = "${clip.rotationDeg.roundToInt()}°",
            testTag = "prop_rotation_slider",
            onValueChange = vm::setClipRotation,
        )

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "Speed",
                fontFamily = BodyFontFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 12.sp,
                color = StudioColors.TextSecondary,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                listOf(0.5f to "0.5x", 1f to "1x", 2f to "2x").forEach { (speedVal, label) ->
                    val active = clip.speed == speedVal
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(9.dp))
                            .then(
                                if (active) Modifier.background(StudioColors.AccentGradient)
                                else Modifier.background(StudioColors.PanelElevated)
                            )
                            .border(
                                1.dp,
                                if (active) Color.Transparent else StudioColors.Border,
                                RoundedCornerShape(9.dp),
                            )
                            .clickable { vm.setClipSpeed(speedVal) }
                            .padding(vertical = 8.dp)
                            .testTag("speed_${label}"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = label,
                            fontFamily = MonoFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 11.5.sp,
                            color = if (active) StudioColors.Background else StudioColors.TextPrimary,
                        )
                    }
                }
            }
        }

        // Quick readout for active filter/transition/audio
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(StudioColors.InputBg)
                .border(1.dp, StudioColors.Border, RoundedCornerShape(10.dp))
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column {
                Text("Filter", fontSize = 10.sp, color = StudioColors.TextMuted)
                Text(clip.filter.label, fontSize = 11.5.sp, color = StudioColors.TextPrimary, fontWeight = FontWeight.Medium)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("Transition", fontSize = 10.sp, color = StudioColors.TextMuted)
                Text(clip.transition.label, fontSize = 11.5.sp, color = StudioColors.Cyan, fontWeight = FontWeight.Medium)
            }
        }
    }
}

@Composable
private fun ActiveToolDrawer(
    tool: EditorTool,
    state: StudioUiState,
    vm: StudioViewModel,
    onClose: () -> Unit,
) {
    val clip = state.selectedClip
    var draftText by remember { mutableStateOf("GOLDEN HOUR") }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(StudioColors.PanelElevated)
            .border(1.dp, StudioColors.Border)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = tool.label,
            fontFamily = DisplayFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 12.5.sp,
            color = StudioColors.Cyan,
        )

        Row(
            modifier = Modifier
                .weight(1f)
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            when (tool) {
                EditorTool.TRIM -> {
                    SmallToolChip("-2s Shorter") { vm.trimSelectedClip(-2f) }
                    SmallToolChip("-1s") { vm.trimSelectedClip(-1f) }
                    SmallToolChip("+1s") { vm.trimSelectedClip(1f) }
                    SmallToolChip("+2s Longer") { vm.trimSelectedClip(2f) }
                }
                EditorTool.TEXT -> {
                    OutlinedTextField(
                        value = draftText,
                        onValueChange = { draftText = it },
                        singleLine = true,
                        modifier = Modifier.width(150.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = StudioColors.Cyan,
                            unfocusedBorderColor = StudioColors.Border,
                            focusedTextColor = StudioColors.TextPrimary,
                            unfocusedTextColor = StudioColors.TextPrimary,
                        ),
                    )
                    SmallToolChip("Add Text", accent = true) { vm.addTextOverlay(draftText) }
                }
                EditorTool.MUSIC -> {
                    val muted = state.audioTracks.firstOrNull()?.muted == true
                    SmallToolChip(if (muted) "Unmute" else "Mute", accent = !muted) { vm.toggleMusicMute() }
                    listOf("Ambient Horizon.wav", "Neon Drift.wav", "Lo-Fi Sunset.wav").forEach { title ->
                        SmallToolChip(title.substringBefore('.')) { vm.addMusicBed(title) }
                    }
                }
                EditorTool.FILTERS -> {
                    VideoFilterPreset.entries.forEach { preset ->
                        SmallToolChip(preset.label, accent = clip?.filter == preset) {
                            vm.setClipFilter(preset)
                        }
                    }
                }
                EditorTool.STICKERS -> {
                    StickerBadge.entries.forEach { badge ->
                        SmallToolChip(badge.tag, accent = state.activeSticker == badge) {
                            vm.setSticker(badge)
                        }
                    }
                }
                EditorTool.TRANSITIONS -> {
                    TransitionStyle.entries.forEach { tr ->
                        SmallToolChip(tr.label, accent = clip?.transition == tr) {
                            vm.setClipTransition(tr)
                        }
                    }
                }
                EditorTool.SPLIT -> Unit
            }
        }

        IconButton(onClick = onClose) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = "Close ${tool.label} controls",
                tint = StudioColors.TextSecondary,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun SmallToolChip(
    label: String,
    accent: Boolean = false,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(8.dp))
            .background(if (accent) StudioColors.Violet.copy(alpha = 0.28f) else StudioColors.Panel)
            .border(1.dp, if (accent) StudioColors.Cyan else StudioColors.Border, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            fontFamily = BodyFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 11.5.sp,
            color = if (accent) StudioColors.Cyan else StudioColors.TextPrimary,
            maxLines = 1,
        )
    }
}

@Composable
fun StudioSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    valueLabel: String,
    testTag: String,
    onValueChange: (Float) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                fontFamily = BodyFontFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 12.sp,
                color = StudioColors.TextSecondary,
            )
            Text(
                text = valueLabel,
                fontFamily = MonoFontFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 11.sp,
                color = StudioColors.Cyan,
            )
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = StudioColors.Cyan,
                activeTrackColor = StudioColors.Violet,
                inactiveTrackColor = StudioColors.BorderStrong,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(28.dp)
                .testTag(testTag),
        )
    }
}
