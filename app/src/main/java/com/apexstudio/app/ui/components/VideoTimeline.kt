package com.apexstudio.app.ui.components

import android.graphics.Bitmap
import com.apexstudio.app.data.filter.GpuColorProfiles
import com.apexstudio.app.data.filter.GpuFilterConfig
import com.apexstudio.app.data.filter.StylisticEffectType
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Title
import androidx.compose.material.icons.filled.Transform
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import com.apexstudio.app.data.audio.TrackWaveformCache
import com.apexstudio.app.data.stickers.StickerImageCache
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.selected
import com.apexstudio.app.domain.model.AudioTrack
import com.apexstudio.app.data.export.ProjectTextOverlayTimeline
import com.apexstudio.app.data.export.ProjectStickerTimeline
import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.domain.model.ClipTimeMapping
import com.apexstudio.app.domain.model.ClipTransition
import com.apexstudio.app.domain.model.Keyframe
import com.apexstudio.app.domain.model.KeyframeTrack
import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.domain.model.StickerOverlay
import com.apexstudio.app.domain.model.TextOverlay
import com.apexstudio.app.domain.model.VideoAdjustments
import com.apexstudio.app.domain.model.TransitionLibrary
import com.apexstudio.app.domain.model.WorkspaceEffectPresets
import com.apexstudio.app.domain.model.WorkspaceFilterPresets
import com.apexstudio.app.domain.model.timeline.snapTimeMs
import com.apexstudio.app.domain.model.timeline.collectAllTimecodes
import com.apexstudio.app.presentation.viewmodel.AudioTrackPlacement
import com.apexstudio.app.presentation.state.EditorState
import com.apexstudio.app.presentation.state.TIMELINE_MAX_ZOOM
import com.apexstudio.app.presentation.state.TIMELINE_MIN_ZOOM
import com.apexstudio.app.ui.theme.EditorPalette
import com.apexstudio.app.ui.screens.editor.premium.PremiumTokens
import com.apexstudio.app.ui.theme.ApexThemeTokens
import com.apexstudio.app.util.TimeFormat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.sample
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameMillis
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.roundToLong

import com.apexstudio.app.domain.model.timeline.sharedKeyframeTrackFor
internal const val TIMELINE_HEADER_HEIGHT_DP = 40
internal const val TIMELINE_RULER_HEIGHT_DP = 28 // 24 (was 28): preview-space rebalance, Prince 10 Dec 2026
internal const val MAIN_VIDEO_LANE_HEIGHT_DP = 76
/**
 * Round-2 lane-stack redesign (Prince, 10 Dec 2026: "Timeline bhi
 * ajeeb hai dekho"): slim CapCut-proportioned lanes, no per-lane "+"
 * chrome, tight spacing — reclaimed height goes to the preview via
 * compactTimelineHeight. Current values: main lane 76, overlay row
 * 48 (filmstrip/clip 40), text/sticker/FX rows 36, audio row 46
 * (item 40), inter-lane gap 4. Layer heights full rakhi hain
 * (Prince, 15 Dec 2026: layers aadhi dikh rahi theen).
 */
internal const val TIMELINE_LANE_GAP_DP = 4
/** Slim "+ Add audio/text/overlay" row height (reference layout). */
internal const val TIMELINE_ADD_ROW_HEIGHT_DP = 30
/** One row per overlay trackIndex, 48dp tall (4dp pad + 40dp filmstrip + 4dp pad). */
internal const val OVERLAY_LAYER_HEIGHT_DP = 48
internal const val OVERLAY_FILMSTRIP_HEIGHT_DP = 40
internal const val OVERLAY_CLIP_HEIGHT_DP = 40
/** Width of the main-track add tiles (before-start / append, LN-8/LN-9). */
internal const val TIMELINE_ADD_TILE_WIDTH_DP = 40
/** Gap between an add tile and the nearest main-track clip edge. */
internal const val TIMELINE_ADD_TILE_GAP_DP = 6
internal const val AUDIO_LANE_ROW_HEIGHT_DP = 46
internal const val AUDIO_TRACK_ITEM_HEIGHT_DP = 40
/** Full-height text/sticker/FX lane rows (Prince, 15 Dec 2026). */
internal const val TEXT_LANE_ROW_HEIGHT_DP = 36
internal const val STICKER_LANE_ROW_HEIGHT_DP = 36
internal const val FX_LANE_HEIGHT_DP = 36
private const val SOURCE_WAVEFORM_SPACING_DP = 10
private const val TIMELINE_HEADER_PAN_GAP_HEIGHT_DP = 6 // 6 (was 10): preview-space rebalance, Prince 10 Dec 2026
private const val SOURCE_WAVEFORM_HEIGHT_DP = 36
private const val COMPACT_SOURCE_WAVEFORM_SPACING_DP = 6
private const val COMPACT_SOURCE_WAVEFORM_HEIGHT_DP = 20

/** Stable, composition-ordered overlay clips for the single shared timeline lane. */
internal fun overlayTimelineLaneClips(clips: List<MediaClip>): List<MediaClip> =
    clips.withIndex()
        .filter { (_, clip) -> clip.type == ClipType.OVERLAY && clip.trackIndex in 1..9 }
        .sortedWith(compareBy<IndexedValue<MediaClip>> { it.value.trackIndex }.thenBy { it.index })
        .map { it.value }

private fun Modifier.timelineHeaderActionSurface(tint: Color): Modifier {
    val shape = RoundedCornerShape(11.dp)
    return size(40.dp)
        .shadow(3.dp, shape)
        .clip(shape)
        .background(
            Brush.linearGradient(
                listOf(tint.copy(alpha = 0.18f), tint.copy(alpha = 0.07f)),
            ),
        )
        .border(1.dp, tint.copy(alpha = 0.26f), shape)
}

/** Timeline scale is expressed in dp/ms, while pointer drag deltas are physical px. */
internal fun sourceTrimDeltaToPx(sourceDeltaMs: Long, msToDp: Float, density: Float): Float =
    sourceDeltaMs.toFloat() * msToDp * density

internal fun sourceTrimDeltaToMs(deltaPx: Float, msToDp: Float, density: Float): Long {
    val pxPerMs = msToDp * density
    return if (pxPerMs.isFinite() && pxPerMs > 0f && deltaPx.isFinite()) {
        (deltaPx / pxPerMs).roundToLong()
    } else 0L
}

/** Scroll target for the fixed-center playhead, bounded to the scrollable content. */
internal fun centeredTimelineScrollTarget(
    playheadPx: Int,
    viewportWidthPx: Int,
    maxScrollPx: Int,
): Int {
    if (viewportWidthPx <= 0) return 0
    return (playheadPx - viewportWidthPx / 2).coerceIn(0, maxScrollPx.coerceAtLeast(0))
}

/** V1 retains the historical, visually dominant filmstrip height. */
@Suppress("UNUSED_PARAMETER")
internal fun mainVideoLaneHeight(
    availableTimelineHeightDp: Float,
    hasMainVideo: Boolean,
    supportingLanesHeightDp: Float = 0f,
    hasWaveformStrip: Boolean = false,
): Dp = if (hasMainVideo) MAIN_VIDEO_LANE_HEIGHT_DP.dp else 0.dp

/** Content-bounded height for normal editor mode; focused mode may still fill its viewport. */
internal fun compactTimelineHeight(
    state: EditorState,
    compactWaveform: Boolean = true,
): Dp {
    val project = state.project
    val clips = project?.clips.orEmpty()
    val layerIndex = TimelineLayerContentIndex.from(clips)
    val hasMain = layerIndex.videoByLayer[0].orEmpty().any { it.type != ClipType.OVERLAY }
    val additionalVideoLayers = layerIndex.videoByLayer.filter { (layer, layerClips) ->
        layer in 1..9 && layerClips.any { it.type != ClipType.OVERLAY }
    }.size
    val hasOverlayClips = overlayTimelineLaneClips(clips).isNotEmpty()
    // Round-2 (LN-10): no empty overlay add-lane is rendered any more —
    // the lane below V1 exists only when overlay clips populate it. The
    // add affordance moved before the first main clip (see
    // TimelineVideoTrack's prepend tile); overlay adding stays reachable
    // through that tile's add menu and the bottom-bar Overlay tool.
    val hasOverlayLane = hasOverlayClips
    // T4 (LN-5): one row per populated overlay trackIndex.
    val overlayRowCount = overlayLaneRows(clips).size
    val overlayRows = (if (hasOverlayLane) maxOf(overlayRowCount, 1) else 0) + additionalVideoLayers
    val textLayers = mapProjectTextLayers(
        clips,
        clips.flatMap { it.textOverlays },
        layerIndex.textOwnerByOverlayId,
    )
    val textRowCount = timelineLaneRowCount(timelineLaneRowIndices(textLayers.map {
        TimelineLaneSpan(it.startMs, it.endMs)
    }))
    val stickerSpans = ProjectStickerTimeline.segments(clips, project?.stickers.orEmpty()).map { layer ->
        val start = layer.sticker.startMs.coerceAtLeast(0L)
        TimelineLaneSpan(start, if (layer.sticker.endMs == Long.MAX_VALUE) start + 3000L else layer.sticker.endMs)
    }
    val stickerRowCount = timelineLaneRowCount(timelineLaneRowIndices(stickerSpans))
    val hasText = textRowCount > 0
    val hasStickers = stickerRowCount > 0
    val hasFx = !state.activeFilterId.isNullOrBlank() || !state.activeFxId.isNullOrBlank() ||
        adjustmentsSummary(state.adjustments).isNotEmpty()
    // CapCut layer stack (11 Dec 2026): the adjustment lane is a real
    // lane below the main strip; it was missing from this height, so
    // the pane was sized short and the lane clipped into dead space.
    val adjustmentRowCount = adjustmentLaneRowCount(project?.adjustmentLayers.orEmpty())
    val dashRowCount = dashLaneRowCount(
        com.apexstudio.app.domain.model.DashMagnifier.segments(clips)
    )
    val audioLanes = partitionAudioTracksForTimeline(project?.audioTracks.orEmpty())
    val originalAudioRows = audioLanes.originalVideoAudio.size
    val musicRows = audioLanes.music.size
    val voiceRows = audioLanes.voiceAndSfx.size
    val hasWaveform = state.audioWaveform.isNotEmpty() && hasMain && originalAudioRows == 0

    // Keep this estimate in lockstep with the rendered header, ruler, and
    // historical portrait timeline rows below.
    var height = TIMELINE_RULER_HEIGHT_DP
    // The main row always exists: with clips it is the filmstrip, in a
    // clip-less project it is the empty-state add row (LN-10).
    if (hasMain || clips.isEmpty()) {
        height += TIMELINE_HEADER_PAN_GAP_HEIGHT_DP + MAIN_VIDEO_LANE_HEIGHT_DP
    }
    if (hasWaveform) {
        height += if (compactWaveform) {
            COMPACT_SOURCE_WAVEFORM_SPACING_DP + COMPACT_SOURCE_WAVEFORM_HEIGHT_DP
        } else {
            SOURCE_WAVEFORM_SPACING_DP + SOURCE_WAVEFORM_HEIGHT_DP
        }
    }
    // Reference layout (Prince, 10 Dec 2026): slim "+ Add audio /
    // text / overlay" rows sit beneath the main strip and expand into
    // real lanes only when content exists.
    val addRowCount = if (hasMain || clips.isEmpty()) {
        (if (musicRows == 0 && voiceRows == 0) 1 else 0) +
            (if (!hasText) 1 else 0) +
            (if (!hasOverlayLane && additionalVideoLayers == 0) 1 else 0)
    } else 0
    val supportRows = overlayRows + (if (hasText) 1 else 0) +
        (if (hasStickers) 1 else 0) + (if (hasFx) 1 else 0) +
        (if (adjustmentRowCount > 0) 1 else 0) +
        (if (dashRowCount > 0) 1 else 0) +
        (if (originalAudioRows > 0) 1 else 0) +
        (if (musicRows > 0) 1 else 0) + (if (voiceRows > 0) 1 else 0) +
        addRowCount
    if (supportRows > 0) height += TIMELINE_LANE_GAP_DP
    height += addRowCount * (TIMELINE_ADD_ROW_HEIGHT_DP + TIMELINE_LANE_GAP_DP)
    if (hasOverlayLane) {
        height += maxOf(overlayRowCount, 1) * (OVERLAY_LAYER_HEIGHT_DP + TIMELINE_LANE_GAP_DP)
    }
    height += additionalVideoLayers * (OVERLAY_LAYER_HEIGHT_DP + TIMELINE_LANE_GAP_DP)
    if (hasText) height += textRowCount * TEXT_LANE_ROW_HEIGHT_DP + TIMELINE_LANE_GAP_DP
    if (hasStickers) height += stickerRowCount * STICKER_LANE_ROW_HEIGHT_DP + TIMELINE_LANE_GAP_DP
    if (hasFx) height += FX_LANE_HEIGHT_DP + TIMELINE_LANE_GAP_DP
    if (adjustmentRowCount > 0) {
        height += adjustmentRowCount * ADJUSTMENT_LANE_ROW_HEIGHT_DP + 4 + TIMELINE_LANE_GAP_DP
    }
    if (dashRowCount > 0) {
        height += dashRowCount * DASH_LANE_ROW_HEIGHT_DP + 4 + TIMELINE_LANE_GAP_DP
    }
    height += originalAudioRows * AUDIO_LANE_ROW_HEIGHT_DP +
        if (originalAudioRows > 0) TIMELINE_LANE_GAP_DP else 0
    height += musicRows * AUDIO_LANE_ROW_HEIGHT_DP +
        if (musicRows > 0) TIMELINE_LANE_GAP_DP else 0
    height += voiceRows * AUDIO_LANE_ROW_HEIGHT_DP +
        if (voiceRows > 0) TIMELINE_LANE_GAP_DP else 0
    return height.dp
}

internal data class TimelineAudioLanePartition(
    val originalVideoAudio: List<AudioTrack>,
    val music: List<AudioTrack>,
    val voiceAndSfx: List<AudioTrack>,
)

internal fun partitionAudioTracksForTimeline(tracks: List<AudioTrack>): TimelineAudioLanePartition =
    TimelineAudioLanePartition(
        originalVideoAudio = tracks.filter { it.kind == AudioTrack.Kind.ORIGINAL_VIDEO },
        music = tracks.filter { it.kind == AudioTrack.Kind.MUSIC },
        voiceAndSfx = tracks.filter { it.kind == AudioTrack.Kind.SFX },
    )

/** Timeline surfaces come from the active theme palette (EditorPalette.Timeline). */

/** Compact single-row header; all actions remain wired to the existing callbacks. */
@Composable
private fun CompactTimelineHeader(
    durationMs: Long,
    headerKeyframeClip: MediaClip?,
    playheadMs: Long,
    onToggleKeyframe: (String) -> Unit,
    onRevealPlayhead: () -> Unit,
    multiSelectMode: Boolean,
    onToggleMultiSelect: () -> Unit,
    onAddMedia: () -> Unit,
) {
    val hasKeyframe = headerKeyframeClip?.keyframes?.keyframes
        ?.any { abs(it.timeMs - playheadMs) <= 150L } == true
    val tc = EditorPalette.Timeline
    val accent = EditorPalette.Accent
    val accentSecondary = EditorPalette.AccentSecondary
    val onAccent = EditorPalette.OnAccent
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(TIMELINE_HEADER_HEIGHT_DP.dp)
            .background(Brush.verticalGradient(listOf(tc.header, tc.canvas)))
            .padding(horizontal = 8.dp)
            .testTag("timeline-header"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(width = 3.dp, height = 22.dp)
                .background(Brush.verticalGradient(listOf(Color(0xFF43E6DC), Color(0xFF8A74FF))), RoundedCornerShape(2.dp))
        )
        Text(
            text = "Timeline",
            style = TextStyle(
                color = tc.laneText,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
            ),
            maxLines = 1,
            modifier = Modifier.padding(start = 8.dp),
        )
        Text(
            text = TimeFormat.msToShort(durationMs),
            color = tc.rulerText,
            fontSize = 9.sp,
            fontFamily = FontFamily.Monospace,
            maxLines = 1,
            modifier = Modifier.weight(1f).padding(start = 7.dp).testTag("timeline-duration"),
        )
        if (headerKeyframeClip != null) {
            IconButton(
                onClick = { onToggleKeyframe(headerKeyframeClip.id) },
                modifier = Modifier.timelineHeaderActionSurface(accent)
                    .testTag("timeline-header-keyframe"),
            ) {
                Canvas(Modifier.size(19.dp).semantics {
                    contentDescription = if (hasKeyframe) "Remove keyframe" else "Add keyframe"
                }) {
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val radius = size.width / 2f - 2.dp.toPx()
                    val diamond = Path().apply {
                        moveTo(cx, cy - radius)
                        lineTo(cx + radius, cy)
                        lineTo(cx, cy + radius)
                        lineTo(cx - radius, cy)
                        close()
                    }
                    drawPath(diamond, accent.copy(alpha = 0.18f))
                    drawPath(
                        diamond,
                        Brush.linearGradient(listOf(accent, accentSecondary)),
                        style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.dp.toPx()),
                    )
                    val mark = Path().apply {
                        moveTo(cx - 3.dp.toPx(), cy)
                        lineTo(cx + 3.dp.toPx(), cy)
                        if (!hasKeyframe) {
                            moveTo(cx, cy - 3.dp.toPx())
                            lineTo(cx, cy + 3.dp.toPx())
                        }
                    }
                    drawPath(mark, onAccent, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.5.dp.toPx()))
                }
            }
        }
        IconButton(
            onClick = onRevealPlayhead,
            modifier = Modifier.timelineHeaderActionSurface(accent)
                .testTag("timeline-reveal-playhead"),
        ) {
            Icon(Icons.Default.CenterFocusStrong, "Reveal playhead", tint = accent, modifier = Modifier.size(19.dp))
        }
        IconButton(
            onClick = onToggleMultiSelect,
            modifier = Modifier.timelineHeaderActionSurface(
                if (multiSelectMode) accent else EditorPalette.BorderGlass,
            ).testTag("timeline-multiselect"),
        ) {
            Icon(
                Icons.Default.DoneAll,
                if (multiSelectMode) "Exit multi-select" else "Select multiple clips",
                tint = if (multiSelectMode) onAccent else tc.laneText,
                modifier = Modifier.size(19.dp),
            )
        }
        Row(
            modifier = Modifier
                .height(40.dp)
                .widthIn(min = 88.dp)
                .shadow(4.dp, RoundedCornerShape(11.dp))
                .clip(RoundedCornerShape(11.dp))
                .background(Brush.linearGradient(listOf(accent, accentSecondary)))
                .border(1.dp, onAccent.copy(alpha = 0.25f), RoundedCornerShape(11.dp))
                .clickable(onClick = onAddMedia)
                .semantics { contentDescription = "Add media" }
                .testTag("timeline-header-add-media")
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Default.Add, contentDescription = null, tint = onAccent, modifier = Modifier.size(21.dp))
            Text("Add media", color = onAccent, fontSize = 10.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(start = 4.dp), maxLines = 1)
        }
    }
}

/**
 * Modern Multi-Layer Video Timeline Component for ApexStudio.
 *
 * Features:
 * 1. Horizontal Scrolling with synchronized time ruler, playhead, and zoom scaling.
 * 2. Multi-layer Track Visualization:
 *    - Overlay Track (V2: PIP Video, Text Titles, Stickers)
 *    - Main Video Track (V1: Multi-clip Filmstrip, Trim Indicators, Speed Badges)
 *    - FX Track (Visual Effects / LUT Presets)
 *    - Audio Track (A1: Precision Waveforms, Beat Markers, Volume Badges)
 * 3. Drag-and-Drop Reordering for Clips with live elevation, preview drop slots, and animated guide lines.
 * 4. Pinned Left Track Headers for instant track identification, mute/solo, and zoom controls.
 */
@Composable
fun VideoTimeline(
    clips: List<MediaClip>,
    audioTracks: List<AudioTrack> = emptyList(),
    textOverlays: List<TextOverlay> = emptyList(),
    stickers: List<StickerOverlay> = emptyList(),
    activeFxId: String? = null,
    // Project stickers already use project time. Clip-attached stickers are
    // projected from their owning V1 output clock by ProjectStickerTimeline.
    selectedTextOverlayId: String? = null,
    selectedStickerId: String? = null,
    selectedStickerOwnerClipId: String? = null,
    activeFilterId: String? = null,
    filterIntensity: Float = 1f,
    adjustments: VideoAdjustments = VideoAdjustments(),
    // Dedicated adjustment lane (above the video tracks). Empty by default.
    adjustmentLayers: List<com.apexstudio.app.domain.model.AdjustmentLayerClip> = emptyList(),
    hiddenAdjustmentLayers: Set<String> = emptySet(),
    lockedAdjustmentLayers: Set<String> = emptySet(),
    selectedAdjustmentLayerId: String? = null,
    onSelectAdjustmentLayer: (String) -> Unit = {},
    onMoveAdjustmentLayer: (String, Long) -> Unit = { _, _ -> },
    onTrimAdjustmentLayer: (String, Long, Long) -> Unit = { _, _, _ -> },
    // Dash Magnifier purple segment lane (derived from clips' dash rows).
    selectedDashClipId: String? = null,
    selectedDashEffectIndex: Int = -1,
    onSelectDashMagnifier: (clipId: String, effectIndex: Int) -> Unit = { _, _ -> },
    onMoveDashMagnifier: (clipId: String, effectIndex: Int, deltaSourceMs: Long) -> Unit =
        { _, _, _ -> },
    onTrimDashMagnifier: (clipId: String, effectIndex: Int, startMs: Long, endMs: Long) -> Unit =
        { _, _, _, _ -> },
    fxIntensity: Float = 1f,
    onSelectTextOverlay: (clipId: String, overlayId: String) -> Unit = { _, _ -> },
    onSelectSticker: (String?) -> Unit = {},
    onOpenFilter: () -> Unit = {},
    onOpenFxPanel: () -> Unit = {},
    onOpenAdjust: () -> Unit = {},
    totalDurationMs: Long,
    playheadMs: Long,
    timelineZoom: Float = 1.0f,
    /** T1a playhead-centric mapping (padding + playhead-anchored zoom). */
    playheadCentric: Boolean = false,
    selectedClipId: String? = null,
    multiSelectMode: Boolean = false,
    selectedClipIds: Set<String> = emptySet(),
    onToggleMultiSelect: () -> Unit = {},
    onToggleSelectedClip: (String) -> Unit = {},
    onClearMultiSelection: () -> Unit = {},
    selectedAudioTrackId: String? = null,
    onSelectAudioTrack: (String) -> Unit = {},
    // Source trim bounds and project placement are independent audio values.
    onMoveAudioTrack: (trackId: String, startTimeMs: Long) -> Unit = { _, _ -> },
    onTrimAudioTrack: (trackId: String, trimStartMs: Long, trimEndMs: Long, startTimeMs: Long) -> Unit = { _, _, _, _ -> },
    isPlaying: Boolean = false,
    audioWaveform: FloatArray = FloatArray(0),
    beatMarkersMs: List<Long> = emptyList(),
    // Timeline markers (named ruler annotations). Tap = select/edit,
    // long-press on the ruler = add at that position.
    markers: List<com.apexstudio.app.domain.model.TimelineMarker> = emptyList(),
    selectedMarkerId: String? = null,
    onMarkerTap: (String) -> Unit = {},
    onRulerLongPress: (Long) -> Unit = {},
    beatMarkersByTrackUri: Map<String, List<Long>> = emptyMap(),
    snapToBeat: Boolean = false,
    magneticSnapping: Boolean = true,
    snapToMarkersEnabled: Boolean = true,
    sharedSnapTimes: Set<Long> = emptySet(),
    // Snapping actions use the current project's cuts, keyframes, and beats.
    onToggleMagneticSnapping: () -> Unit = {},
    onToggleSnapToBeat: () -> Unit = {},
    // Lazy filmstrip frames: (complete source identity, clip-relative output ms) -> bitmap.
    // Only the visible window is ever held (see TimelineTrackArea);
    // lanes look frames up by exact key with a nearest-earlier fallback.
    filmstripFrames: Map<Pair<com.apexstudio.editor.thumbnail.TimelineThumbnailSourceKey, Long>, Bitmap> = emptyMap(),
    // Ms between filmstrip cells at the current zoom (one frame per
    // 64dp of clip width). Lanes and the extractor share this value.
    frameIntervalMs: Long = 1000L,
    onScrub: (Long) -> Unit = {},
    // Wave 3: ruler gesture lifecycle, so the preview can switch to
    // sync-frame seeks + a 30fps cap only while actually scrubbing.
    onScrubActiveChange: (Boolean) -> Unit = {},
    onSelectClip: (String) -> Unit = {},
    // Tapping empty timeline space (no clip/track consumed the tap)
    // clears the selection (hides the clip action bar).
    onDeselect: () -> Unit = {},
    onReorderClips: (orderedIds: List<String>) -> Unit = {},
    onAddMedia: (ClipType) -> Unit = {},
    onSplitClip: (clipId: String, atMs: Long) -> Unit = { _, _ -> },
    onDuplicateClip: (clipId: String) -> Unit = {},
    onDeleteClip: (clipId: String) -> Unit = {},
    onZoomChange: (Float) -> Unit = {},
    transitions: List<ClipTransition> = emptyList(),
    onOpenTransition: (fromClipId: String, toClipId: String) -> Unit = { _, _ -> },
    // Long-press menu: clip-level Speed and Trim (P2/P3).
    onOpenSpeed: () -> Unit,
    onOpenTrim: () -> Unit,
    modifier: Modifier = Modifier,
    // Pro-timeline interactions (all optional; default no-op keeps legacy behavior).
    onTrimClip: (clipId: String, startMs: Long, endMs: Long) -> Unit = { _, _, _ -> },
    onMoveClipOffset: (clipId: String, offsetMs: Long) -> Unit = { _, _ -> },
    onDeleteClips: (Set<String>) -> Unit = {},
    onDuplicateSelectedClips: () -> Unit = {},
    onGroupSelectedClips: () -> Unit = {},
    onNestSelectedClips: () -> Unit = {},
    onAutoCutSelected: () -> Unit = {},
    autoCutAvailable: Boolean = false,
    onApplySpeedToSelectedClips: (Float) -> Unit = {},
    onApplyFilterToSelectedClips: (GpuFilterConfig) -> Unit = {},
    onApplyLutToSelectedClips: (String, Float) -> Unit = { _, _ -> },
    // Keyframe layer interactions.
    onToggleKeyframeAtPlayhead: (clipId: String) -> Unit = {},
    onMoveKeyframe: (clipId: String, keyframeId: String, newTimeMs: Long) -> Unit = { _, _, _ -> },
    onSelectKeyframe: (clipId: String, timeMs: Long) -> Unit = { _, _ -> },
    onToggleTextKeyframeAtPlayhead: (clipId: String, overlayId: String) -> Unit = { _, _ -> },
    onMoveTextKeyframe: (clipId: String, overlayId: String, keyframeId: String, newTimeMs: Long) -> Unit = { _, _, _, _ -> },
    onToggleStickerKeyframeAtPlayhead: (stickerId: String) -> Unit = {},
    onMoveStickerKeyframe: (stickerId: String, keyframeId: String, newTimeMs: Long) -> Unit = { _, _, _ -> },
    onToggleTextMaskKeyframeAtPlayhead: (clipId: String, overlayId: String) -> Unit = { _, _ -> },
    onMoveTextMaskKeyframe: (clipId: String, overlayId: String, keyframeId: String, newTimeMs: Long) -> Unit = { _, _, _, _ -> },
    onSetTextOverlayRange: ((clipId: String, overlayId: String, startMs: Long, endMs: Long) -> Unit)? = null,
    onReorderTextOverlay: (clipId: String, overlayId: String, direction: Int) -> Unit = { _, _, _ -> },
    onDragSelectTextOverlay: (clipId: String, overlayId: String) -> Unit = onSelectTextOverlay,
    onSetStickerRange: ((stickerId: String, startMs: Long, endMs: Long) -> Unit)? = null,
    onToggleClipStickerKeyframeAtPlayhead: ((ownerClipId: String, stickerId: String) -> Unit)? = null,
    onMoveClipStickerKeyframe: ((ownerClipId: String, stickerId: String, keyframeId: String, projectTimeMs: Long) -> Unit)? = null,
    onSetClipStickerRange: ((ownerClipId: String, stickerId: String, projectStartMs: Long, projectEndMs: Long) -> Unit)? = null,
    // Multi-layer video tracks (CapCut-style, up to 10). Layer 0 = main (V1),
    // layers 1..9 = overlay layers (V2..V10) composited PiP above the main.
    hiddenVideoLayers: Set<Int> = emptySet(),
    lockedVideoLayers: Set<Int> = emptySet(),
    onToggleVideoLayerVisibility: (Int) -> Unit = {},
    onToggleVideoLayerLock: (Int) -> Unit = {},
    /**
     * 60fps-safe playhead stream. When provided, the playhead + ruler
     * collect it in isolated composables so playback ticks do NOT
     * recompose the whole timeline. Falls back to [playheadMs] when null.
     */
    playerPositionFlow: kotlinx.coroutines.flow.StateFlow<Long>? = null,
    /**
     * Hoisted timeline scroll state. Owned by the caller (the editor
     * screen), NOT by this composable's local remember — so opening or
     * closing any bottom sheet (or any timeline recomposition) can never
     * reset the scroll to 00:00 and strand the playhead off-screen.
     * Defaults keep standalone callers working.
     */
    scrollState: ScrollState = rememberScrollState(),
    /** Hoisted vertical scroll state (same ownership as [scrollState]). */
    vScrollState: ScrollState = rememberScrollState(),
    compactTimeline: Boolean = false,
    keyframeSubLanesOpen: Boolean = false,
    onToggleKeyframeSubLanes: () -> Unit = {},
    // Reference layout: slim add rows + left-of-track Mute/Cover.
    onAddText: () -> Unit = {},
    onToggleMuteClip: () -> Unit = {},
    isClipMuted: Boolean = false,
    onOpenCover: () -> Unit = {},
) {
    val density = LocalDensity.current
    val coroutineScope = rememberCoroutineScope()

    val safeDurationMs = totalDurationMs.coerceAtLeast(1000L)
    // Build the per-layer and text-owner indexes once per project update.
    // Previously each overlay row filtered every clip, and each text item
    // searched every clip's text list during composition (O(layers × clips)
    // plus O(text × clips × text-per-clip) on project open).
    val layerContentIndex = remember(clips) { TimelineLayerContentIndex.from(clips) }
    val logicalTextLayers = remember(clips, textOverlays, layerContentIndex) {
        mapProjectTextLayers(clips, textOverlays, layerContentIndex.textOwnerByOverlayId)
    }
    val textLaneRows = remember(logicalTextLayers) {
        timelineLaneRowIndices(
            logicalTextLayers.map { TimelineLaneSpan(it.startMs, it.endMs) },
            stackOrder = true
        )
    }
    val timelineStickerLayers = remember(clips, stickers) {
        ProjectStickerTimeline.segments(clips, stickers)
    }
    val stickerLaneRows = remember(timelineStickerLayers) {
        timelineLaneRowIndices(timelineStickerLayers.map { layer ->
            val start = layer.sticker.startMs.coerceAtLeast(0L)
            TimelineLaneSpan(start, if (layer.sticker.endMs == Long.MAX_VALUE) start + 3000L else layer.sticker.endMs)
        })
    }
    // 60fps playhead isolation: the raw flow drives ONLY the playhead overlay
    // (tiny composable). Everything else uses a 10Hz-sampled snapshot so
    // playback ticks don't recompose tracks/clips/thumbnails every frame.
    var uiPlayheadMs by remember { mutableStateOf(playheadMs.coerceIn(0L, safeDurationMs)) }
    // The duration MUST be a key: this collector captures safeDurationMs
    // from the composition that started it. Without the key it kept the
    // FIRST composition's duration (empty project -> ~1000ms) forever and
    // clamped the playhead to ~00:01 after a video was added — the ruler
    // and auto-scroll froze near 00:00 while the preview timecode (which
    // reads state directly) kept advancing.
    LaunchedEffect(playerPositionFlow, safeDurationMs) {
        val flow = playerPositionFlow
        if (flow != null) {
            flow.sample(100).collect { uiPlayheadMs = it.coerceIn(0L, safeDurationMs) }
        }
    }
    // Keep the snapshot in sync for scrubbing (non-flow path / user seeks).
    LaunchedEffect(playheadMs) {
        if (playerPositionFlow == null) uiPlayheadMs = playheadMs.coerceIn(0L, safeDurationMs)
        else if (kotlin.math.abs(playheadMs - uiPlayheadMs) > 500L) uiPlayheadMs = playheadMs.coerceIn(0L, safeDurationMs)
    }
    val safePlayheadMs = uiPlayheadMs
    val headerKeyframeClip = rememberTimelineKeyframeClip(
        clips, selectedClipId, selectedTextOverlayId, selectedStickerId,
        selectedAudioTrackId, hiddenVideoLayers, safePlayheadMs, safeDurationMs,
    )
    // Playhead provider: reads the 10Hz-sampled position at CALL time
    // (drag end / draw phase), never during composition. Rows receive
    // this stable lambda instead of a Long, so playhead ticks never
    // recompose clip rows / waveform bars — they only re-read on demand.
    // The lambda is remembered once and reads the State object, so its
    // identity never changes across recompositions (rows stay skipped).
    val playheadMsProvider = remember { { uiPlayheadMs } }
    // Snap edges (every clip start/end across all video tracks) —
    // hoisted + remembered: the old inline flatMap at the row call site
    // rebuilt this list on every timeline recomposition (10x/s during
    // playback) for every overlay row.
    val allSnapEdges = remember(clips, sharedSnapTimes) {
        val mainClips = clips.filter {
            it.trackIndex == 0 && (it.type == ClipType.VIDEO || it.type == ClipType.IMAGE)
        }
        val mainCuts = buildList {
            var cursor = 0L
            add(cursor)
            mainClips.forEach { clip ->
                val duration = clip.effectiveDurationMs().coerceAtLeast(0L)
                cursor = if (duration > Long.MAX_VALUE - cursor) Long.MAX_VALUE else cursor + duration
                add(cursor)
            }
        }
        val overlayCuts = clips.filterNot { it in mainClips }.flatMap { clip ->
            val start = clip.timelineOffsetMs.coerceAtLeast(0L)
            val duration = clip.effectiveDurationMs().coerceAtLeast(0L)
            listOf(start, if (duration > Long.MAX_VALUE - start) Long.MAX_VALUE else start + duration)
        }
        (mainCuts + overlayCuts + sharedSnapTimes).distinct()
    }
    val effectiveZoom = timelineZoom.coerceIn(TIMELINE_MIN_ZOOM, TIMELINE_MAX_ZOOM)

    // Scaling: 54dp/sec at 1x; bounds correspond to the supported 5–2000 ms/px range.
    val secondWidthDp = 54.dp * effectiveZoom
    val msToDp = secondWidthDp.value / 1000f
    val msToPx = msToDp * density.density

    // T1a: viewport geometry is view state (never EditorState). Measured
    // via onSizeChanged on the timeline root below; the leading/trailing
    // pads are half the viewport width so t=0 and t=end can sit under the
    // fixed centre playhead (PH-7/PH-8). On a viewport-size change the
    // scroll is re-derived from playheadMs — time is truth, pixels are not.
    var timelineViewportWidthPx by remember { mutableIntStateOf(0) }
    // Round-2: the leading pad never drops below the before-start add
    // tile's footprint (tile + gap), so the tile sitting left of the
    // first clip is reachable by scrolling to the start in BOTH the
    // playhead-centric model (pad = half viewport) and the legacy model
    // (pad was 0, which would have clipped the tile off-content).
    val minLeadingPadPx = with(density) {
        (TIMELINE_ADD_TILE_WIDTH_DP + TIMELINE_ADD_TILE_GAP_DP).dp.roundToPx()
    }
    val leadingPadPx = maxOf(
        if (playheadCentric && timelineViewportWidthPx > 0) {
            timelineViewportWidthPx / 2
        } else 0,
        minLeadingPadPx
    )
    val leadingPadDp = with(density) { leadingPadPx.toDp() }
    val latestPlayheadMs = rememberUpdatedState(safePlayheadMs)
    val latestMsToPx = rememberUpdatedState(msToPx)
    val latestMsToDp = rememberUpdatedState(msToDp)
    val latestLeadingPadPx = rememberUpdatedState(leadingPadPx)
    val latestSafeDurationMs = rememberUpdatedState(safeDurationMs)
    val latestViewportWidthPx = rememberUpdatedState(timelineViewportWidthPx)
    // T2a (TR-4): visible window in LANE-LOCAL px (leading pad excluded —
    // lanes are laid out inside the pad), read at drag time so trim
    // bubbles can be clamped inside the viewport without recomposing
    // lanes on every scroll frame.
    val visibleWindowProvider = remember(scrollState) {
        {
            val start = scrollState.value - latestLeadingPadPx.value
            start to start + latestViewportWidthPx.value
        }
    }

    // T1b scrub/driver arbitration (SC-7): while a user scrub gesture
    // (lane drag/fling or ruler drag) is active it OWNS the scroll —
    // the playback/paused drivers below must not scrollTo against it.
    // driverScrollPx records the last scroll value a driver wrote, so
    // the scroll->time observer never mistakes a driver write for a
    // user scrub (no seek<->scroll feedback loop).
    var scrubGestureActive by remember { mutableStateOf(false) }
    var driverScrollPx by remember { mutableIntStateOf(-1) }

    // Pinch-to-zoom interactive state
    var isPinchZooming by remember { mutableStateOf(false) }
    var activeZoomDisplay by remember { mutableFloatStateOf(effectiveZoom) }
    var showZoomHud by remember { mutableStateOf(false) }
    var hudDismissJob by remember { mutableStateOf<Job?>(null) }
    val latestEffectiveZoom = rememberUpdatedState(effectiveZoom)
    val latestOnZoomChange = rememberUpdatedState(onZoomChange)
    val pinchScrollTargets = remember { Channel<Int>(Channel.CONFLATED) }

    // Pinching can emit a target every pointer frame. Keep only the newest
    // request while a scroll is being applied instead of launching competing
    // scroll coroutines that cancel one another and make the canvas feel jumpy.
    LaunchedEffect(scrollState, pinchScrollTargets) {
        for (target in pinchScrollTargets) {
            scrollState.scrollTo(target)
        }
    }

    LaunchedEffect(timelineZoom) {
        if (!isPinchZooming) {
            activeZoomDisplay = effectiveZoom
        }
    }

    // Total content width calculation. Playhead-centric: leading pad +
    // duration + trailing pad (each pad = half the viewport width); the
    // legacy fixed +280.dp tail is replaced (PH-7/PH-8).
    val timelineWidthDp = if (playheadCentric) {
        maxOf(
            leadingPadDp + (safeDurationMs * msToDp).dp + leadingPadDp,
            800.dp
        )
    } else {
        maxOf(
            leadingPadDp + (safeDurationMs * msToDp).dp + 280.dp,
            800.dp
        )
    }
    val timelineWidthPx = with(density) { timelineWidthDp.toPx() }

    // CapCut-style FIXED-CENTRE playhead: while playing, the timeline
    // scrolls underneath a playhead pinned at the viewport centre.
    // The RAW position flow is collected (not the 10Hz snapshot) so
    // the scroll moves at the same rate the playhead overlay draws —
    // a 10Hz scroll would let the playhead wobble around centre at
    // high zoom. Instant scrollTo (no animation): animateScrollTo on
    // every update caused visible stutter during playback.
    // Scrub ke dauran effect band (Kilo): loop frame par nahi ghumta,
    // scrub khatam hote hi dobara start.
    LaunchedEffect(isPlaying, playerPositionFlow, scrubGestureActive, safeDurationMs, playheadCentric) {
        if (!isPlaying || scrubGestureActive) return@LaunchedEffect
        val flow = playerPositionFlow ?: return@LaunchedEffect
        // Frame-driven smoothing (15 Dec 2026): position flow ~30Hz
        // hai, screen 60/120Hz — har frame target ki taraf lerp se
        // tracks CapCut ki tarah smooth behte hain, step nahi.
        var lastFrameMs = -1L
        while (true) {
            val next = withFrameMillis { frameMs ->
                val dtMs = if (lastFrameMs < 0L) 16L else frameMs - lastFrameMs
                lastFrameMs = frameMs
                val viewportWidth = scrollState.viewportSize
                if (viewportWidth <= 0) return@withFrameMillis null
                val posMs = flow.value
                val target = if (playheadCentric) {
                    scrollPxForPlayhead(
                        posMs.coerceIn(0L, safeDurationMs), latestMsToPx.value, viewportWidth, latestLeadingPadPx.value
                    ).roundToInt().coerceAtMost(scrollState.maxValue)
                } else {
                    val playheadPx = with(density) {
                        (posMs.coerceIn(0L, safeDurationMs) * latestMsToDp.value).dp.toPx()
                    }.roundToInt()
                    centeredTimelineScrollTarget(playheadPx, viewportWidth, scrollState.maxValue)
                }
                TimelineSmoothScrollMath.smoothedScroll(scrollState.value, target, dtMs)
            }
            if (next != null) {
                if (next != scrollState.value) scrollState.scrollTo(next)
                if (playheadCentric) driverScrollPx = next
            }
        }
    }
    // Snapshot-driven centre: no-flow fallback while playing (centre on
    // every snapshot tick), and — while PAUSED — centre only if the
    // playhead is off-screen (a seek/jump). Never while the user drags
    // the ruler: the playhead stays in-viewport under the finger there,
    // so this never fights an active scrub.
    LaunchedEffect(safePlayheadMs) {
        val viewportWidth = scrollState.viewportSize
        if (viewportWidth <= 0) return@LaunchedEffect
        if (playheadCentric) {
            // T1b paused/snapshot driver (PH-1/PH-2): the playhead time
            // is ALWAYS centred — there is no scroll-it-off-screen
            // state. Yields to an active user scrub, to an in-progress
            // native scroll, and to the raw-flow playback driver above
            // while playing (it owns the scroll then; this snapshot is
            // only the no-flow fallback).
            if (!scrubGestureActive && !scrollState.isScrollInProgress &&
                !(isPlaying && playerPositionFlow != null)
            ) {
                val target = scrollPxForPlayhead(
                    safePlayheadMs, msToPx, viewportWidth, leadingPadPx
                ).roundToInt().coerceAtMost(scrollState.maxValue)
                if (target != scrollState.value) {
                    scrollState.scrollTo(target)
                    driverScrollPx = target
                }
            }
            return@LaunchedEffect
        }
        // Content-space playhead position; the leading pad shifts it when
        // the playhead-centric mapping is on.
        val playheadPx = leadingPadPx +
            with(density) { (safePlayheadMs * msToDp).dp.toPx() }.roundToInt()
        val offScreen = playheadPx < scrollState.value ||
            playheadPx > scrollState.value + viewportWidth
        if (isPlaying) {
            if (playerPositionFlow == null) {
                scrollState.scrollTo(
                    centeredTimelineScrollTarget(playheadPx, viewportWidth, scrollState.maxValue)
                )
            }
        } else if (offScreen) {
            scrollState.scrollTo(
                centeredTimelineScrollTarget(playheadPx, viewportWidth, scrollState.maxValue)
            )
        }
    }

    // Restore: when the timeline (re)lays out while playing — e.g. right
    // after a bottom sheet closed and the scroll position was reset by a
    // recomposition — re-center on the playhead the moment the viewport
    // is measured. Keyed on viewportSize so it fires on first layout
    // (0 -> measured) and on rotation. Gated on isPlaying so a paused
    // user's manual scroll is never yanked back to the playhead.
    LaunchedEffect(scrollState.viewportSize) {
        if (isPlaying && scrollState.viewportSize > 0) {
            val playheadX = safePlayheadMs * msToDp
            val playheadPx = leadingPadPx +
                with(density) { playheadX.dp.toPx() }.roundToInt()
            val viewportWidth = scrollState.viewportSize
            if (playheadPx > scrollState.value + viewportWidth || playheadPx < scrollState.value) {
                // Playhead-centric: re-derive through the one mapping
                // (and record it as a driver write); legacy keeps the
                // centred-target helper.
                val targetScroll = if (playheadCentric) {
                    scrollPxForPlayhead(
                        safePlayheadMs, msToPx, viewportWidth, leadingPadPx
                    ).roundToInt().coerceAtMost(scrollState.maxValue)
                } else {
                    centeredTimelineScrollTarget(
                        playheadPx,
                        viewportWidth,
                        scrollState.maxValue,
                    )
                }
                scrollState.scrollTo(targetScroll)
                if (playheadCentric) driverScrollPx = targetScroll
            }
        }
    }

    // T1a: viewport-size (or zoom) change re-derives scroll from the
    // current playheadMs — time is truth, pixels are not. Skipped during
    // a pinch (the pinch path sets its own anchored targets).
    LaunchedEffect(timelineViewportWidthPx, msToPx) {
        if (playheadCentric && !isPinchZooming && !scrubGestureActive && timelineViewportWidthPx > 0) {
            val target = scrollPxForPlayhead(
                latestPlayheadMs.value, msToPx, timelineViewportWidthPx, leadingPadPx
            ).roundToInt().coerceAtMost(scrollState.maxValue)
            scrollState.scrollTo(target)
            // Record the driver write so the lane-scrub observer never
            // mistakes a viewport/zoom re-derive for a user scrub.
            driverScrollPx = target
        }
    }

    // Reveal: when the selection moves to an OVERLAY clip whose chip is
    // off-screen, scroll the timeline so the chip is visible. An overlay
    // added at the playhead sits at timelineOffsetMs — if the viewport
    // is elsewhere, its OVL row looks EMPTY and the overlay cannot be
    // tapped/edited, which reads as "overlay missing from the timeline"
    // even though the clip exists. Overlay-only: V1 chips are laid out
    // cumulatively, not by timelineOffsetMs, so their reveal needs
    // different math (the centre-playhead logic already covers V1).
    LaunchedEffect(selectedClipId) {
        // Playhead-centric: scroll is derived from playheadMs only —
        // a selection reveal would move the viewport without moving
        // time (and selection never seeks, Invariant 3). The centre
        // playhead model supersedes reveal-on-select.
        if (playheadCentric) return@LaunchedEffect
        val clip = clips.firstOrNull { it.id == selectedClipId } ?: return@LaunchedEffect
        if (clip.type != ClipType.OVERLAY) return@LaunchedEffect
        val viewportWidth = scrollState.viewportSize
        if (viewportWidth <= 0) return@LaunchedEffect
        val clipStartPx = leadingPadPx +
            with(density) { (clip.timelineOffsetMs * msToDp).dp.toPx() }.roundToInt()
        val clipEndPx = leadingPadPx + with(density) {
            ((clip.timelineOffsetMs + clip.effectiveDurationMs()) * msToDp).dp.toPx()
        }.roundToInt()
        val scroll = scrollState.value
        if (clipStartPx < scroll || clipEndPx > scroll + viewportWidth) {
            scrollState.scrollTo((clipStartPx - 32).coerceAtLeast(0))
        }
    }

    // Reveal (new-clip appearance): an overlay clip that APPEARS in the
    // project without a selection change (undo/redo restoring it, a
    // paste, a project sync) must also scroll into view — otherwise
    // its OVL row looks empty even though the clip exists. A batch
    // paste reveals the batch's full extent, not just its first
    // clip. Gated on the previously-seen set being non-empty so the
    // initial project load never yanks the scroll: opening a project
    // shows 00:00, not a mid-timeline overlay.
    var seenOverlayIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    LaunchedEffect(clips) {
        // Playhead-centric: same reasoning as the selection reveal
        // above — appearance reveals never move the derived scroll.
        if (playheadCentric) {
            seenOverlayIds = clips.filter { it.type == ClipType.OVERLAY }.map { it.id }.toSet()
            return@LaunchedEffect
        }
        val previousIds = seenOverlayIds
        val currentIds = clips.filter { it.type == ClipType.OVERLAY }.map { it.id }.toSet()
        seenOverlayIds = currentIds
        // Only reveal when a clip appeared mid-session (previous set
        // non-empty): the initial project load must never yank the
        // scroll to a mid-timeline overlay.
        if (previousIds.isEmpty()) return@LaunchedEffect
        val appeared = currentIds - previousIds
        if (appeared.isEmpty()) return@LaunchedEffect
        val appearedClips = clips.filter { it.id in appeared }
        if (appearedClips.isEmpty()) return@LaunchedEffect
        val viewportWidth = scrollState.viewportSize
        if (viewportWidth <= 0) return@LaunchedEffect
        // Batch reveal: a multi-clip paste can drop several overlays
        // at once — revealing only the first leaves the rest
        // off-screen. Scroll so the batch's full extent is visible:
        // if the batch starts left of the viewport (or is wider
        // than the viewport), show its start; if the start is
        // already visible and the whole batch fits, scroll minimally
        // to reveal its end.
        fun clipStartPx(clip: MediaClip) = leadingPadPx + with(density) {
            (clip.timelineOffsetMs * msToDp).dp.toPx()
        }.roundToInt()
        fun clipEndPx(clip: MediaClip) = leadingPadPx + with(density) {
            ((clip.timelineOffsetMs + clip.effectiveDurationMs()) * msToDp).dp.toPx()
        }.roundToInt()
        val scroll = scrollState.value
        if (appearedClips.size == 1) {
            // Single clip: unchanged behaviour — scroll so its start
            // is visible whenever any part of it is off-screen.
            val clip = appearedClips[0]
            val clipStartPx = clipStartPx(clip)
            val clipEndPx = clipEndPx(clip)
            if (clipStartPx < scroll || clipEndPx > scroll + viewportWidth) {
                scrollState.scrollTo((clipStartPx - 32).coerceAtLeast(0))
            }
            return@LaunchedEffect
        }
        val batchStartPx = appearedClips.minOf { clipStartPx(it) }
        val batchEndPx = appearedClips.maxOf { clipEndPx(it) }
        if (batchStartPx < scroll || batchEndPx > scroll + viewportWidth) {
            if (batchStartPx < scroll || batchEndPx - batchStartPx > viewportWidth) {
                scrollState.scrollTo((batchStartPx - 32).coerceAtLeast(0))
            } else {
                scrollState.scrollTo((batchEndPx - viewportWidth + 32).coerceAtLeast(0))
            }
        }
    }

    // Drag-and-drop state for video clips
    // V1 lane: main video clips + photo (IMAGE) clips on layer 0 share the
    // filmstrip lane (photo clips previously rendered nowhere -> empty V1
    // track). Overlay layers (1..9) render in their own rows below.
    val videoClips = remember(layerContentIndex) {
        layerContentIndex.videoByLayer[0].orEmpty().filter { it.type != ClipType.OVERLAY }
    }
    // T4 (LN-5): one visible row per overlay trackIndex — the row order
    // is the compositing order (see overlayLaneRows).
    val overlayRows = remember(clips) { overlayLaneRows(clips) }
    val additionalVideoLayers = remember(layerContentIndex) {
        layerContentIndex.videoByLayer.filter { (layer, layerClips) ->
            layer in 1..9 && layerClips.any { it.type != ClipType.OVERLAY }
        }.keys.sorted()
    }
    // CapCut layer stack (Prince, 11 Dec 2026): overlay/video layers
    // sit DIRECTLY ABOVE the main strip, topmost row = frontmost
    // (highest trackIndex), so screen order reads as stacking order
    // on the video. Overlay clips and additional video layers share
    // the one z-order, merged here by trackIndex descending.
    val aboveMainRows = remember(overlayRows, additionalVideoLayers, layerContentIndex) {
        capCutAboveMainStackOrder(
            overlayRows.map { it.trackIndex } + additionalVideoLayers
        ).map { layer ->
            layer to (
                overlayRows.firstOrNull { it.trackIndex == layer }?.clips.orEmpty() +
                    layerContentIndex.videoByLayer[layer].orEmpty()
                        .filter { it.type != ClipType.OVERLAY }
                )
        }.filter { (_, rowClips) -> rowClips.isNotEmpty() }
    }
    // Round-2 (LN-10): overlay rows render only when populated —
    // there is no empty lane with a "+" any more.
    val hasMainVideo = videoClips.isNotEmpty()
    // Empty state (no clips at all): the main row becomes an add row so
    // a fresh project still shows an obvious add path in the timeline.
    val showEmptyMainAddRow = clips.isEmpty()
    // Overlay row (T4, LN-2): 40dp per track row.
    val overlayLayerHeight = OVERLAY_LAYER_HEIGHT_DP.dp
    var draggingClipId by remember { mutableStateOf<String?>(null) }
    var dragAccumulatedOffsetPx by remember { mutableFloatStateOf(0f) }
    var targetDropIndex by remember { mutableIntStateOf(-1) }

    // T2b (MV-6): snap guide line time, owned HERE so exactly one line is
    // drawn, at the canvas root as a sibling of the playhead overlay.
    // Lanes report their live snap target; null clears the line (drag
    // end / snap loss).
    var snapGuideMs by remember { mutableStateOf<Long?>(null) }
    val snapGuideAction = remember { { ms: Long? -> snapGuideMs = ms } }
    // T2b (MV-6): first haptics in the app (see TimelineHaptics).
    val timelineHaptics = rememberTimelineHaptics()
    val snapTickAction = remember(timelineHaptics) { { timelineHaptics.tick() } }
    val pickupHapticAction = remember(timelineHaptics) { { timelineHaptics.pickup() } }
    // T2b (MV-11): edge auto-scroll session. A lane registers a step
    // handler at drag start; the frame loop below scrolls the shared
    // scroll state while the pointer is inside an edge hot zone and
    // forwards the CONSUMED scroll delta to the handler, which folds it
    // into the drag's accumulated offset (dragOffsetAfterAutoScroll).
    var dragStepHandler by remember { mutableStateOf<((Float) -> Unit)?>(null) }
    var dragPointerViewportX by remember { mutableFloatStateOf(-1f) }
    val dragSessionStartAction = remember {
        { handler: (Float) -> Unit -> dragStepHandler = handler }
    }
    val dragSessionEndAction = remember {
        {
            dragStepHandler = null
            snapGuideMs = null
        }
    }
    // Marker snap targets, gated by the markers toggle (MS-4 family).
    val markersSnapMs = remember(markers, snapToMarkersEnabled) {
        if (snapToMarkersEnabled) markers.map { it.timeMs } else emptyList()
    }

    // T2b (MV-11): the auto-scroll frame loop — runs only while a drag
    // session is registered. dispatchRawDelta returns the delta the
    // scroll state actually consumed (clamped at the content ends), so
    // the lane's bookkeeping matches reality.
    LaunchedEffect(dragStepHandler) {
        val handler = dragStepHandler ?: return@LaunchedEffect
        val zonePx = EDGE_AUTO_SCROLL_ZONE_DP * density.density
        val maxVelocityPxPerSec = EDGE_AUTO_SCROLL_MAX_DP_PER_SEC * density.density
        var lastFrameMs = -1L
        var previousPointerX = -1f
        while (true) {
            withFrameMillis { frameMs ->
                val pointerX = dragPointerViewportX
                // Auto-scroll engages only while the finger is HELD
                // (near-)stationary in the hot zone: a finger still
                // moving is already revealing content through the drag
                // itself, and scrolling then would fight the gesture.
                val fingerHeld = previousPointerX >= 0f &&
                    kotlin.math.abs(pointerX - previousPointerX) <= 2f
                if (fingerHeld && lastFrameMs >= 0L && pointerX >= 0f &&
                    timelineViewportWidthPx > 0
                ) {
                    val dtSec = (frameMs - lastFrameMs) / 1000f
                    val velocity = edgeAutoScrollVelocityPxPerSec(
                        pointerX, timelineViewportWidthPx, zonePx, maxVelocityPxPerSec
                    )
                    if (velocity != 0f && dtSec > 0f) {
                        val consumed = scrollState.dispatchRawDelta(velocity * dtSec)
                        if (consumed != 0f) handler(consumed)
                    }
                }
                previousPointerX = pointerX
                lastFrameMs = frameMs
            }
        }
    }

    // Measured clip bounds in horizontal track space (index -> Pair(leftPx, widthPx))
    val clipLayoutBounds = remember { mutableStateMapOf<Int, Pair<Float, Float>>() }
    LaunchedEffect(videoClips.size) {
        clipLayoutBounds.keys.retainAll(videoClips.indices.toSet())
    }

    // Mute state is real project/track state, never local timeline
    // state: original-video audio follows isClipMuted; music/voice
    // rows follow each track's own isMuted (Kilo, PR #401).

    // Visible-window (content px) for filmstrip cell culling: lanes
    // compose ONLY cells intersecting [scroll - buffer, scroll +
    // viewport + buffer], so a 10-minute clip at 10x zoom never
    // composes ~5000 cells. Sampled (~12/s) — a full viewport of
    // buffer on each side covers the lag during flings. The initial
    // window is generous so cells render before the first scroll
    // emission.
    var visibleWindowPx by remember { mutableStateOf(0 to 8192) }
    LaunchedEffect(scrollState) {
        snapshotFlow { scrollState.value to scrollState.viewportSize }
            .sample(80)
            .collect { (scroll, viewport) ->
                val vp = if (viewport > 0) viewport else 8192
                visibleWindowPx = (scroll - vp).coerceAtLeast(0) to (scroll + viewport + vp)
            }
    }

    // Snap indicator: true when the playhead sits on (or within threshold of) a beat marker
    // while snap-to-beat is enabled — shown as a badge on the playhead.
    val snapThresholdMs = 200L
    val isPlayheadSnapped = snapToBeat &&
        beatMarkersMs.any { kotlin.math.abs(it - safePlayheadMs) <= snapThresholdMs }

    // Shared geometry for the ruler and scrollable canvas. A1 grows with
    // audio track count so every populated row remains tappable.
    // A1 grows with the audio track count (34dp per extra row, capped) so
    // every track stays visible and tappable — never collapsed or hidden.
    val rulerHeight = TIMELINE_RULER_HEIGHT_DP.dp
    // A0/A1/A2 audio lanes: A0 = extracted V1 source audio, A1 = music,
    // A2 = voice/SFX. Each lane grows
    // 46dp per extra audio row so every track stays visible and tappable —
    // never collapsed or hidden; the outer vertical scroll handles overflow.
    // Lane membership is keyed off the persisted AudioTrack.kind
    // (Kilo: the old volume>=0.99f threshold misfiled SFX into the voice lane
    // and broke on any track at exactly the boundary).
    val audioLaneTracks = remember(audioTracks) { partitionAudioTracksForTimeline(audioTracks) }
    val originalVideoAudioTracks = audioLaneTracks.originalVideoAudio
    val musicTracks = audioLaneTracks.music
    val voiceTracks = audioLaneTracks.voiceAndSfx
    // Lane heights grow 46dp per extra row (one AudioTrackLaneRow each) so
    // every track stays visible; the outer vertical scroll handles overflow.
    val a0Height = (originalVideoAudioTracks.size * AUDIO_LANE_ROW_HEIGHT_DP).dp
    val a1Height = (musicTracks.size * AUDIO_LANE_ROW_HEIGHT_DP).dp
    val a2Height = (voiceTracks.size * AUDIO_LANE_ROW_HEIGHT_DP).dp
    // Supporting rows use generous touch-friendly heights beneath the dominant V1 filmstrip.
    val textLaneHeight = timelineLaneRowCount(textLaneRows) * TEXT_LANE_ROW_HEIGHT_DP
    val stickerLaneHeight = timelineLaneRowCount(stickerLaneRows) * STICKER_LANE_ROW_HEIGHT_DP
    val fxLaneHeight = FX_LANE_HEIGHT_DP
    val adjLaneHeight = adjustmentLaneRowCount(adjustmentLayers) *
        ADJUSTMENT_LANE_ROW_HEIGHT_DP + 4
    val adjLaneTotal =
        if (adjustmentLayers.isNotEmpty()) adjLaneHeight + TIMELINE_LANE_GAP_DP else 0
    val dashSegments = remember(clips) {
        com.apexstudio.app.domain.model.DashMagnifier.segments(clips)
    }
    val dashLaneHeight = dashLaneRowCount(dashSegments) * DASH_LANE_ROW_HEIGHT_DP + 4
    val dashLaneTotal =
        if (dashSegments.isNotEmpty()) dashLaneHeight + TIMELINE_LANE_GAP_DP else 0
    // Same "something applied" test the FX lane itself uses for
    // its segments — the lane renders only when this is true.
    val hasFx = !activeFilterId.isNullOrBlank() || !activeFxId.isNullOrBlank() ||
        adjustmentsSummary(adjustments).isNotEmpty()
    val showWaveformStrip = audioWaveform.isNotEmpty() && videoClips.isNotEmpty() &&
        originalVideoAudioTracks.isEmpty()
    val waveformStripHeight = if (compactTimeline) {
        COMPACT_SOURCE_WAVEFORM_HEIGHT_DP
    } else {
        SOURCE_WAVEFORM_HEIGHT_DP
    }
    val waveformStripSpacing = if (compactTimeline) {
        COMPACT_SOURCE_WAVEFORM_SPACING_DP
    } else {
        SOURCE_WAVEFORM_SPACING_DP
    }
    // ALL overlay rows pin above the main strip in descending
    // z-order (V5 > V3 > V2 > Main V1, audio below Main) — Prince,
    // 17 Dec 2026: the old take(2) pin dropped the 3rd overlay lane
    // below the main strip and its audio waveform, reading as a
    // broken stack. compactTimelineHeight already budgets every
    // overlay row, so pinning all of them keeps heights in lockstep.
    val pinnedOverlayRows = aboveMainRows
    val overflowOverlayRows = emptyList<Pair<Int, List<MediaClip>>>()
    val pinnedOverlayRowsTotal =
        pinnedOverlayRows.size * (overlayLayerHeight.value.toInt() + TIMELINE_LANE_GAP_DP)
    val overflowOverlayRowsTotal =
        overflowOverlayRows.size * (overlayLayerHeight.value.toInt() + TIMELINE_LANE_GAP_DP)
    val textLaneTotal = if (textOverlays.isNotEmpty()) textLaneHeight + TIMELINE_LANE_GAP_DP else 0
    val stickerLaneTotal =
        if (timelineStickerLayers.isNotEmpty()) stickerLaneHeight + TIMELINE_LANE_GAP_DP else 0
    val fxLaneTotal = if (hasFx) fxLaneHeight + TIMELINE_LANE_GAP_DP else 0
    val a0Total =
        if (originalVideoAudioTracks.isNotEmpty()) a0Height.value.toInt() + TIMELINE_LANE_GAP_DP else 0
    val a1Total =
        if (musicTracks.isNotEmpty()) a1Height.value.toInt() + TIMELINE_LANE_GAP_DP else 0
    val a2Total =
        if (voiceTracks.isNotEmpty()) a2Height.value.toInt() + TIMELINE_LANE_GAP_DP else 0
    val v1Height = if (hasMainVideo || showEmptyMainAddRow) {
        MAIN_VIDEO_LANE_HEIGHT_DP.dp
    } else 0.dp
    // Keep the ruler, breathing room, and dominant filmstrip together. The actual source waveform is
    // separated slightly below V1; supporting rows scroll beneath this band.
    val fixedHeaderHeight = rulerHeight.value.toInt() +
        (if (hasMainVideo || showEmptyMainAddRow) {
            TIMELINE_HEADER_PAN_GAP_HEIGHT_DP + v1Height.value.toInt()
        } else 0) +
        // Overlay/video layers stack above the main strip inside the
        // pinned header (CapCut order); their height is header height,
        // not scrollable-lane height.
        pinnedOverlayRowsTotal +
        (if (showWaveformStrip) waveformStripSpacing + waveformStripHeight else 0)
    val showAddRows = hasMainVideo || showEmptyMainAddRow
    val showAddAudioRow = showAddRows && musicTracks.isEmpty() && voiceTracks.isEmpty()
    val showAddTextRow = showAddRows && logicalTextLayers.isEmpty()
    val showAddOverlayRow = showAddRows && overlayRows.isEmpty() &&
        additionalVideoLayers.isEmpty()
    val addRowsTotal = listOf(showAddAudioRow, showAddTextRow, showAddOverlayRow)
        .count { it } * (TIMELINE_ADD_ROW_HEIGHT_DP + TIMELINE_LANE_GAP_DP)
    // Keyframe property sub-lanes for the selected text/clip
    // (Nova-style labelled rows under the lane).
    val subLaneKeyframes = textOverlays.firstOrNull { it.id == selectedTextOverlayId }
        ?.keyframes?.keyframes
        ?: videoClips.firstOrNull { it.id == selectedClipId }?.keyframes?.keyframes
        ?: emptyList()
    val subLaneTitle = if (selectedTextOverlayId != null) "Text keyframes" else "Clip keyframes"
    // Prince 16:58: diamond sirf clip par; sub-lanes neeche
    // automatically BILKUL nahi — sirf user ◆ chip se khole to aayein.
    val subLaneHeightDp = if (!keyframeSubLanesOpen || subLaneKeyframes.isEmpty()) 0
        else 26 + maxOf(4, varyingProperties(subLaneKeyframes).size) * 18
    val subLaneTotal = if (subLaneHeightDp == 0) 0 else subLaneHeightDp + TIMELINE_LANE_GAP_DP
    val supportRowsTotal = adjLaneTotal + dashLaneTotal + overflowOverlayRowsTotal + textLaneTotal + stickerLaneTotal +
        fxLaneTotal + a0Total + a1Total + a2Total + addRowsTotal + subLaneTotal
    val timelineTotalDp = fixedHeaderHeight +
        (if (supportRowsTotal > 0) TIMELINE_LANE_GAP_DP else 0) +
        supportRowsTotal
    val scrollableTotalDp = timelineTotalDp - fixedHeaderHeight

    // T1b lane-scrub observer (SC-1/SC-3, PH-10): the lanes already pan
    // the shared scrollState through their native scrollable /
    // horizontalScroll modifiers — clip move/trim handlers consume
    // their drags first, so only EMPTY-lane drags and flings reach the
    // scroll. While that scroll is in progress, derive the playhead
    // time from it through the one mapping and seek the preview live
    // (the same wrapped scrub action the ruler uses: beat snap, then
    // the caller's magnetic snap + seek). On settle, one final seek
    // lands the preview exactly at the fling's rest position.
    val laneScrubAction = rememberUpdatedState<(Long) -> Unit>(
        newValue = { requestedMs ->
            onScrub(snapToBeatTime(requestedMs, beatMarkersMs, snapToBeat, snapThresholdMs))
        }
    )
    val laneScrubActiveAction = rememberUpdatedState(onScrubActiveChange)
    LaunchedEffect(scrollState, playheadCentric) {
        if (!playheadCentric) return@LaunchedEffect
        var wasScrolling = false
        snapshotFlow { scrollState.value to scrollState.isScrollInProgress }
            .distinctUntilChanged()
            .collect { (scrollPx, inProgress) ->
                if (isPinchZooming) return@collect
                if (inProgress) {
                    // A driver write is not a user scrub.
                    if (scrollPx == driverScrollPx) return@collect
                    if (!wasScrolling) {
                        wasScrolling = true
                        scrubGestureActive = true
                        laneScrubActiveAction.value(true)
                    }
                    laneScrubAction.value(
                        scrubMsForScroll(
                            scrollPx.toFloat(),
                            latestMsToPx.value,
                            latestLeadingPadPx.value,
                            latestSafeDurationMs.value
                        )
                    )
                } else if (wasScrolling) {
                    wasScrolling = false
                    laneScrubAction.value(
                        scrubMsForScroll(
                            scrollPx.toFloat(),
                            latestMsToPx.value,
                            latestLeadingPadPx.value,
                            latestSafeDurationMs.value
                        )
                    )
                    scrubGestureActive = false
                    laneScrubActiveAction.value(false)
                }
            }
    }

    // T1b settle: when a scrub gesture ends, centre the final playhead
    // time (the safePlayheadMs driver may have yielded throughout the
    // gesture and its key may not change again afterwards).
    LaunchedEffect(scrubGestureActive, playheadCentric) {
        if (!playheadCentric || scrubGestureActive) return@LaunchedEffect
        val viewportWidth = timelineViewportWidthPx
        if (viewportWidth <= 0) return@LaunchedEffect
        val target = scrollPxForPlayhead(
            latestPlayheadMs.value, latestMsToPx.value, viewportWidth, latestLeadingPadPx.value
        ).roundToInt().coerceAtMost(scrollState.maxValue)
        if (target != scrollState.value) {
            scrollState.scrollTo(target)
            driverScrollPx = target
        }
    }

    // Prince (16 Dec 2026): Mute/Cover apni jagah left gutter mein rahein,
    // layers ke upar overlay na hon. Gutter timeline viewport se BAHAR hai,
    // is liye scroll par thumbnails/clips kabhi in ke neeche nahi aate aur
    // poori tarah visible/tappable rehte hain. Centric model only; legacy
    // model mein gutter nahi banta (mute/cover apne panels mein hain).
    val supportScrollState = rememberScrollState()
    // Main lane hamesha pinned/visible; overlay rows Main ke upar apne
    // scroll area mein, compact height mein area limited (V5>V3>V2>Main
    // order barqarar, V2 audio ke neeche kabhi nahi).
    BoxWithConstraints(
        modifier = modifier.fillMaxWidth().fillMaxHeight()
            .background(EditorPalette.BgBase)
    ) {
        val headerWithoutOverlayDp = fixedHeaderHeight - pinnedOverlayRowsTotal
        val supportReserveDp = if (supportRowsTotal > 0) {
            minOf(scrollableTotalDp, TIMELINE_ADD_ROW_HEIGHT_DP + 2 * TIMELINE_LANE_GAP_DP)
        } else 0
        val availableOverlayDp = if (maxHeight.value.isFinite()) {
            (maxHeight.value - headerWithoutOverlayDp - supportReserveDp)
                .toInt().coerceAtLeast(0)
        } else pinnedOverlayRowsTotal
        val overlayViewportHeightDp = minOf(pinnedOverlayRowsTotal, availableOverlayDp)
        val effectiveHeaderHeightDp = headerWithoutOverlayDp + overlayViewportHeightDp
        Row(modifier = Modifier.fillMaxSize().background(EditorPalette.BgBase)) {
        if (hasMainVideo && playheadCentric) {
            Column(
                modifier = Modifier
                    .width(56.dp)
                    .fillMaxHeight()
                    .background(EditorPalette.BgBase)
                    .padding(
                        top = rulerHeight + TIMELINE_HEADER_PAN_GAP_HEIGHT_DP.dp +
                            overlayViewportHeightDp.dp,
                        start = 4.dp,
                        end = 4.dp
                    )
                    .testTag("timeline-left-gutter"),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                TimelineLeftControl(
                    label = if (isClipMuted) "Unmute" else "Mute",
                    icon = if (isClipMuted) Icons.Default.VolumeOff
                    else Icons.Default.VolumeUp,
                    testTag = "timeline-mute-clip",
                    onClick = onToggleMuteClip
                )
                TimelineLeftControl(
                    label = "Cover",
                    icon = Icons.Default.Image,
                    testTag = "timeline-cover",
                    onClick = onOpenCover
                )
            }
        }
    BoxWithConstraints(
        modifier = Modifier.weight(1f).fillMaxHeight()
            .background(EditorPalette.BgBase)
            // T1a: measure the timeline root so the half-viewport pads
            // (and every scroll derived from them) track the real viewport.
            .onSizeChanged { timelineViewportWidthPx = it.width }
    ) {
        // Compact/narrow height mein bhi Main pinned rehta hai; sirf
        // overlay area (Main ke upar) aur support lanes scroll hoti hain.
        val viewportWidthDp = maxWidth.coerceAtLeast(1.dp)
        val rulerScrubAction = rememberUpdatedState<(Long) -> Unit>(
            newValue = { requestedMs ->
                onScrub(snapToBeatTime(requestedMs, beatMarkersMs, snapToBeat, snapThresholdMs))
            }
        )
        val scrubActiveAction = rememberUpdatedState(onScrubActiveChange)
        val markersState = rememberUpdatedState(markers)
        val markerTapAction = rememberUpdatedState(onMarkerTap)
        val rulerLongPressAction = rememberUpdatedState(onRulerLongPress)
        val rulerDoubleTapAction = rememberUpdatedState<() -> Unit>(
            newValue = {
                val projectWidthDp = safeDurationMs.coerceAtLeast(1L).toFloat() / 1000f * 54f
                val fitZoom = (viewportWidthDp.value / projectWidthDp)
                    .coerceIn(TIMELINE_MIN_ZOOM, TIMELINE_MAX_ZOOM)
                activeZoomDisplay = fitZoom
                onZoomChange(fitZoom)
                showZoomHud = true
                hudDismissJob?.cancel()
                hudDismissJob = coroutineScope.launch {
                    delay(1200)
                    showZoomHud = false
                }
                coroutineScope.launch {
                    // Record before the write so the T1b lane-scrub
                    // observer never mistakes this fit-zoom jump for a
                    // user scrub.
                    driverScrollPx = 0
                    scrollState.scrollTo(0)
                }
            }
        )
    // Staircase auto-scroll (Prince, 12 Dec 2026): template layers
    // land one lane per clip; while playing, the overlay scroll area
    // above the pinned Main strip scrolls so the lane the playhead is
    // currently inside stays visible.
    val staircaseBucketMs = playheadMs / 500L
    LaunchedEffect(isPlaying, staircaseBucketMs, pinnedOverlayRows) {
        if (!isPlaying || pinnedOverlayRows.isEmpty()) return@LaunchedEffect
        val activeRow = pinnedOverlayRows.indexOfFirst { (_, rowClips) ->
            rowClips.any { clip -> clip.isOverlayActiveAt(playheadMs) }
        }
        if (activeRow < 0) return@LaunchedEffect
        val rowPx = with(density) {
            (OVERLAY_LAYER_HEIGHT_DP + TIMELINE_LANE_GAP_DP).dp.roundToPx()
        }
        val target = (activeRow * rowPx).coerceIn(0, vScrollState.maxValue)
        if (kotlin.math.abs(vScrollState.value - target) > rowPx / 2) {
            vScrollState.animateScrollTo(target)
        }
    }
        Column(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxWidth().weight(1f)) {
        // --- TIMELINE VIEWPORT WITH PINCH-TO-ZOOM GESTURE DETECTOR ---
        Box(
            modifier = Modifier
                .fillMaxSize().clipToBounds()
                // Zoom changes on every pinch sample; keeping it out of the
                // pointer-input keys prevents recomposition from restarting
                // the two-finger gesture midway through the pinch.
                .pointerInput(scrollState, density.density) {
                    detectTimelinePinchZoom(
                        onPinchStart = {
                            isPinchZooming = true
                            activeZoomDisplay = latestEffectiveZoom.value
                            hudDismissJob?.cancel()
                            showZoomHud = true
                        },
                        onPinchTransform = { centroidX, previousCentroidX, zoomRatio ->
                            val oldZoom = activeZoomDisplay
                            val targetZoom = (oldZoom * zoomRatio).coerceIn(TIMELINE_MIN_ZOOM, TIMELINE_MAX_ZOOM)
                            if (abs(targetZoom - oldZoom) > 0.003f) {
                                activeZoomDisplay = targetZoom
                                latestOnZoomChange.value(targetZoom)
                            }
                            val desiredScroll = if (playheadCentric) {
                                // ZM-2: zoom anchored on the PLAYHEAD — the
                                // playhead time is invariant across the pinch;
                                // the centroid position no longer anchors.
                                val viewportDp = viewportWidthDp.value.roundToInt()
                                (anchoredZoomScroll(
                                    oldZoom = oldZoom,
                                    newZoom = targetZoom,
                                    playheadMs = latestPlayheadMs.value,
                                    viewportPx = viewportDp,
                                    leadingPadPx = viewportDp / 2
                                ) * density.density).roundToInt()
                                    .coerceAtMost(scrollState.maxValue)
                            } else {
                                // Keep the same timeline time under the moving two-finger centroid.
                                // This equation handles both pinch anchoring and pure two-finger panning.
                                timelineScrollForCentroid(
                                    currentScrollPx = scrollState.value,
                                    previousCentroidX = previousCentroidX,
                                    centroidX = centroidX,
                                    oldZoom = oldZoom,
                                    newZoom = targetZoom,
                                    density = density.density
                                )
                            }
                            pinchScrollTargets.trySend(desiredScroll)
                        },
                        onPinchEnd = {
                            isPinchZooming = false
                            hudDismissJob?.cancel()
                            hudDismissJob = coroutineScope.launch {
                                delay(1200)
                                showZoomHud = false
                            }
                        }
                    )
                }
                // T2b (MV-11): track the pointer's viewport x in the
                // Final pass (never consumes) so the auto-scroll loop
                // knows when a drag sits in an edge hot zone.
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(
                            requireUnconsumed = false,
                            pass = PointerEventPass.Final
                        )
                        dragPointerViewportX = down.position.x
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Final)
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            dragPointerViewportX = change.position.x
                            if (!change.pressed) break
                        }
                    }
                }
                // Deselect only after descendants get a chance to consume an
                // empty-space tap; the ruler's delayed tap must not compete
                // with a parent clickable. This observer never consumes input.
                .pointerInput(onDeselect, rulerHeight) {
                    val rulerBottomPx = rulerHeight.value * density.density
                    val touchSlopPx = viewConfiguration.touchSlop
                    awaitEachGesture {
                        val down = awaitFirstDown(
                            requireUnconsumed = false,
                            pass = PointerEventPass.Final
                        )
                        var movedBeyondSlop = false
                        var hadMultiplePointers = false
                        var consumed = down.isConsumed
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Final)
                            if (event.changes.any { it.id != down.id && it.pressed }) {
                                hadMultiplePointers = true
                            }
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if ((change.position - down.position).getDistance() > touchSlopPx) {
                                movedBeyondSlop = true
                            }
                            if (change.isConsumed) consumed = true
                            if (!change.pressed) {
                                if (!consumed && !movedBeyondSlop && !hadMultiplePointers &&
                                    down.position.y >= rulerBottomPx
                                ) {
                                    onDeselect()
                                }
                                break
                            }
                        }
                    }
                }
                .semantics {
                    onClick(label = "Deselect timeline selection") {
                        onDeselect()
                        true
                    }
                }
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // PINNED HEADER: ruler + (when populated) V1 stay fixed while the other
                // tracks scroll vertically. Horizontally synced with the scrolling content via
                // translationX (no recomposition per scroll frame); clipped above scrolling rows.
                // Keep the visible gap compact; native scrollables on the gap and V1 pan the canvas.
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(effectiveHeaderHeightDp.dp)
                        .clipToBounds()
                        .pointerInput(safeDurationMs, msToDp, scrollState, rulerHeight, leadingPadPx) {
                            val pointerScope = this
                            // The ruler is a translated, unbounded child; receive taps in viewport coordinates.
                            val rulerBottomPx = rulerHeight.value * pointerScope.density
                            val touchSlopPx = pointerScope.viewConfiguration.touchSlop
                            var pendingTapContentPosition: Offset? = null
                            var pendingTapViewportPosition: Offset? = null
                            var pendingTapUpTimeMillis = 0L
                            var pendingTapToken = 0L
                            var pendingTapJob: Job? = null

                            fun contentPosition(position: Offset) = Offset(
                                position.x + scrollState.value,
                                position.y
                            )

                            // Content x → time. With the playhead-centric
                            // pad, t=0 sits leadingPadPx into the content,
                            // so the pad is subtracted exactly here (and in
                            // the marker hit test below) — nowhere else.
                            fun contentMs(contentX: Float): Long =
                                (((contentX - leadingPadPx) / pointerScope.density) / msToDp)
                                    .toLong().coerceIn(0L, safeDurationMs)

                            fun scrubAt(contentPosition: Offset) {
                                rulerScrubAction.value(contentMs(contentPosition.x))
                            }

                            fun flushPendingTap() {
                                val position = pendingTapContentPosition ?: return
                                pendingTapJob?.cancel()
                                pendingTapJob = null
                                pendingTapContentPosition = null
                                pendingTapViewportPosition = null
                                pendingTapToken++
                                scrubAt(position)
                            }

                            try {
                                pointerScope.awaitEachGesture {
                                    val down = awaitFirstDown(
                                        requireUnconsumed = false,
                                        pass = PointerEventPass.Initial
                                    )
                                    if (down.position.y >= rulerBottomPx) {
                                        return@awaitEachGesture
                                    }
                                    scrubActiveAction.value(true)
                                    // T1b: the drivers yield while the
                                    // ruler scrub owns the playhead; the
                                    // settle effect re-centres on release.
                                    scrubGestureActive = true
                                    val downContentPosition = contentPosition(down.position)
                                    var movedBeyondSlop = false
                                    var horizontalDrag = false
                                    var tapCancelled = false
                                    var releasePosition: Offset? = null
                                    var releaseTimeMillis = 0L
                                    var releaseConsumed = false
                                    // Markers take tap priority within a 24dp
                                    // hit slop around their flag.
                                    val hitMarkerId = markersState.value
                                        .map { marker ->
                                            marker.id to abs(
                                                leadingPadPx +
                                                    marker.timeMs * msToDp * pointerScope.density -
                                                    downContentPosition.x
                                            )
                                        }
                                        .filter { (_, distance) -> distance <= 24f * pointerScope.density }
                                        .minByOrNull { (_, distance) -> distance }
                                        ?.first
                                    var longPressFired = false
                                    var lastEventTimeMillis = down.uptimeMillis
                                    val longPressDeadlineMillis =
                                        down.uptimeMillis + pointerScope.viewConfiguration.longPressTimeoutMillis

                                    while (true) {
                                        // Stationary fingers emit no events, so
                                        // long-press needs a timeout race against
                                        // the next pointer event.
                                        val event = if (!movedBeyondSlop && !longPressFired && !tapCancelled) {
                                            val remainingMs =
                                                (longPressDeadlineMillis - lastEventTimeMillis).coerceAtLeast(0L)
                                            val timedEvent = withTimeoutOrNull(remainingMs) {
                                                awaitPointerEvent(pass = PointerEventPass.Initial)
                                            }
                                            if (timedEvent == null) {
                                                longPressFired = true
                                                flushPendingTap()
                                                if (hitMarkerId != null) {
                                                    markerTapAction.value(hitMarkerId)
                                                } else {
                                                    rulerLongPressAction.value(
                                                        contentMs(downContentPosition.x)
                                                    )
                                                }
                                                continue
                                            }
                                            timedEvent
                                        } else {
                                            awaitPointerEvent(pass = PointerEventPass.Initial)
                                        }
                                        event.changes.firstOrNull { it.id == down.id }
                                            ?.let { lastEventTimeMillis = it.uptimeMillis }
                                        if (event.changes.any { it.id != down.id && it.pressed }) {
                                            tapCancelled = true
                                        }
                                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                        if (!change.pressed) {
                                            releaseConsumed = change.isConsumed
                                            if (horizontalDrag) {
                                                change.consume()
                                                scrubAt(contentPosition(change.position))
                                            }
                                            releasePosition = change.position
                                            releaseTimeMillis = change.uptimeMillis
                                            break
                                        }
                                        if (tapCancelled) continue

                                        val deltaX = change.position.x - down.position.x
                                        val deltaY = change.position.y - down.position.y
                                        if (!movedBeyondSlop && hypot(deltaX, deltaY) > touchSlopPx) {
                                            movedBeyondSlop = true
                                            flushPendingTap()
                                            horizontalDrag = abs(deltaX) > abs(deltaY)
                                            if (horizontalDrag) {
                                                change.consume()
                                                scrubAt(contentPosition(change.position))
                                            }
                                        } else if (horizontalDrag) {
                                            change.consume()
                                            scrubAt(contentPosition(change.position))
                                        }
                                    }

                                    if (longPressFired) {
                                        // Long-press already handled this gesture
                                        // (marker edit or marker add); no seek.
                                    } else if (releasePosition == null || tapCancelled || movedBeyondSlop || releaseConsumed) {
                                        flushPendingTap()
                                    } else if (hitMarkerId != null) {
                                        flushPendingTap()
                                        markerTapAction.value(hitMarkerId)
                                    } else {
                                        val previousViewportPosition = pendingTapViewportPosition
                                        val sincePreviousTap = down.uptimeMillis - pendingTapUpTimeMillis
                                        val isDoubleTap = pendingTapContentPosition != null &&
                                            previousViewportPosition != null &&
                                            sincePreviousTap in 0L..pointerScope.viewConfiguration.doubleTapTimeoutMillis &&
                                            (down.position - previousViewportPosition).getDistance() <= touchSlopPx

                                        if (isDoubleTap) {
                                            pendingTapJob?.cancel()
                                            pendingTapJob = null
                                            pendingTapContentPosition = null
                                            pendingTapViewportPosition = null
                                            pendingTapToken++
                                            rulerDoubleTapAction.value()
                                        } else {
                                            flushPendingTap()
                                            pendingTapContentPosition = downContentPosition
                                            pendingTapViewportPosition = down.position
                                            pendingTapUpTimeMillis = releaseTimeMillis
                                            pendingTapToken++
                                            val token = pendingTapToken
                                            pendingTapJob = coroutineScope.launch {
                                                delay(pointerScope.viewConfiguration.doubleTapTimeoutMillis)
                                                if (pendingTapToken == token) {
                                                    val position = pendingTapContentPosition
                                                    pendingTapContentPosition = null
                                                    pendingTapViewportPosition = null
                                                    pendingTapJob = null
                                                    if (position != null) scrubAt(position)
                                                }
                                            }
                                        }
                                    }
                                    scrubActiveAction.value(false)
                                    scrubGestureActive = false
                                }
                            } finally {
                                pendingTapJob?.cancel()
                            }
                        }
                        .testTag("timeline-pinned-header-scroll-target")
                ) {
                    Box(
                        modifier = Modifier
                            // The pinned header is translated, not horizontally scrolled. Release
                            // the viewport constraint BEFORE measuring the full-duration ruler.
                            .wrapContentWidth(Alignment.Start, unbounded = true)
                            .width(timelineWidthDp)
                            .height(effectiveHeaderHeightDp.dp)
                            .graphicsLayer { translationX = -scrollState.value.toFloat() }
                    ) {
                        // T1a: the leading pad is applied ONCE here (and
                        // once in the support-lane root below) so ruler,
                        // V1 and waveform all shift together.
                        Column(modifier = Modifier.fillMaxSize().padding(start = leadingPadDp)) {
                            // TRACK 0: Time Ruler & Beat Markers
                            TimelineTimeRuler(
                                durationMs = safeDurationMs,
                                secondWidthDp = secondWidthDp,
                                msToDp = msToDp,
                                beatMarkersMs = beatMarkersMs,
                                snapToBeat = snapToBeat,
                                markers = markers,
                                selectedMarkerId = selectedMarkerId,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(rulerHeight)
                                    .testTag("timeline-ruler")
                            )

                            if (hasMainVideo || showEmptyMainAddRow) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(TIMELINE_HEADER_PAN_GAP_HEIGHT_DP.dp)
                                        .scrollable(
                                            state = scrollState,
                                            orientation = Orientation.Horizontal,
                                            reverseDirection = true
                                        )
                                        .testTag("timeline-header-scroll-gap")
                                )
                            }

                            // CapCut layer stack (Prince, 11 Dec 2026):
                            // overlay/video layers directly ABOVE the
                            // main strip, topmost = frontmost (highest
                            // trackIndex). One row per populated layer;
                            // empty layers collapse to the slim
                            // "+ Add overlay" row below the main strip.
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(overlayViewportHeightDp.dp)
                                    .clipToBounds()
                                    .then(
                                        if (overlayViewportHeightDp < pinnedOverlayRowsTotal) {
                                            Modifier.verticalScroll(vScrollState)
                                        } else Modifier
                                    )
                                    .testTag("timeline-overlay-scroll-area")
                            ) {
                                Column(modifier = Modifier.fillMaxWidth()) {
                            pinnedOverlayRows.forEach { (layer, rowClips) ->
                                TimelineVideoLayerRow(
                                    layerIndex = layer,
                                    clips = rowClips,
                                    filmstripFrames = filmstripFrames,
                                    frameIntervalMs = frameIntervalMs,
                                    visibleWindowPx = visibleWindowPx,
                                    selectedClipId = selectedClipId,
                                    selectedClipIds = selectedClipIds,
                                    multiSelectMode = multiSelectMode,
                                    onToggleSelectedClip = onToggleSelectedClip,
                                    msToDp = msToDp,
                                    isHidden = layer in hiddenVideoLayers,
                                    isLocked = layer in lockedVideoLayers,
                                    onToggleVisibility = onToggleVideoLayerVisibility,
                                    onToggleLock = onToggleVideoLayerLock,
                                    onSelectClip = onSelectClip,
                                    onMoveClipOffset = onMoveClipOffset,
                                    onDeleteClip = onDeleteClip,
                                    onSeekToKeyframe = onScrub,
                                    onMoveKeyframe = onMoveKeyframe,
                                    onToggleKeyframeAtPlayhead = onToggleKeyframeAtPlayhead,
                                    playheadMsProvider = playheadMsProvider,
                                    snapEdges = allSnapEdges,
                                    magneticSnapping = magneticSnapping,
                                    snapToBeat = snapToBeat,
                                    beatMarkersMs = beatMarkersMs,
                                    markersMs = markersSnapMs,
                                    onPickupHaptic = pickupHapticAction,
                                    onSnapGuideChange = snapGuideAction,
                                    onSnapTick = snapTickAction,
                                    onDragSessionStart = dragSessionStartAction,
                                    onDragSessionEnd = dragSessionEndAction,
                                    onTrimClip = onTrimClip,
                                    visibleWindowProvider = visibleWindowProvider,
                                    onScrub = onScrub,
                                    onScrubActiveChange = onScrubActiveChange,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(overlayLayerHeight)
                                        // Ordinary swipe on the overlay
                                        // row pans the timeline (like V1);
                                        // long-press drag moves the clip.
                                        .scrollable(
                                            state = scrollState,
                                            orientation = Orientation.Horizontal,
                                            reverseDirection = true
                                        )
                                        .semantics {
                                            contentDescription = "Overlay lane V${layer + 1}"
                                        }
                                        .testTag("timeline-overlay-lane-$layer")
                                )
                                Spacer(Modifier.height(TIMELINE_LANE_GAP_DP.dp))
                            }
                                }
                            }

                            // TRACK 1: V1 (Main Video + Photo Filmstrip Track,
                            // layer 0 only). Keep its timing model untouched;
                            // simply don't consume screen space when it has
                            // no clips, so overlay/audio-only workspaces use
                            // the freed height for their real layers.
                            if (hasMainVideo) TimelineVideoTrack(
                                videoClips = videoClips,
                                selectedClipId = selectedClipId,
                                msToDp = msToDp,
                                filmstripFrames = filmstripFrames,
                                frameIntervalMs = frameIntervalMs,
                                visibleWindowPx = visibleWindowPx,
                                draggingClipId = draggingClipId,
                                dragAccumulatedOffsetPx = dragAccumulatedOffsetPx,
                                targetDropIndex = targetDropIndex,
                                transitions = transitions,
                                onOpenTransition = onOpenTransition,
                                onSelectClip = onSelectClip,
                                onSeekToKeyframe = onScrub,
                                onSelectKeyframe = onSelectKeyframe,
                                onClipBoundsMeasured = { idx, leftPx, widthPx ->
                                    clipLayoutBounds[idx] = Pair(leftPx, widthPx)
                                },
                                multiSelectMode = multiSelectMode,
                                multiSelectedIds = selectedClipIds,
                                onToggleMultiSelect = onToggleSelectedClip,
                                snapCandidates = (allSnapEdges + if (snapToBeat) beatMarkersMs else emptyList()).toSet(),
                                snappingEnabled = magneticSnapping || snapToBeat,
                                beatMarkersMs = beatMarkersMs,
                                snapToBeat = snapToBeat,
                                snapThresholdMs = snapThresholdMs,
                                markersMs = markersSnapMs,
                                playheadMsProvider = playheadMsProvider,
                                magneticSnapping = magneticSnapping,
                                onPickupHaptic = pickupHapticAction,
                                onSnapGuideChange = snapGuideAction,
                                onSnapTick = snapTickAction,
                                onDragSessionStart = dragSessionStartAction,
                                onDragSessionEnd = dragSessionEndAction,
                                onTrimClip = onTrimClip,
                                onReorderByDrag = { clipId, deltaX ->
                                    // Direct finger-drag reorder for the selected clip (no long-press needed).
                                    if (draggingClipId == null) {
                                        draggingClipId = clipId
                                        dragAccumulatedOffsetPx = 0f
                                        targetDropIndex = videoClips.indexOfFirst { it.id == clipId }
                                    }
                                    dragAccumulatedOffsetPx += deltaX
                                    val origIdx = videoClips.indexOfFirst { it.id == clipId }
                                    if (origIdx != -1) {
                                        val currentBound = clipLayoutBounds[origIdx]
                                        if (currentBound != null) {
                                            val currentCenterX = currentBound.first + (currentBound.second / 2f) + dragAccumulatedOffsetPx
                                            targetDropIndex = ClipReorderMath.insertionSlotForCenter(
                                                dragCenterX = currentCenterX,
                                                clipCount = videoClips.size,
                                                boundsByIndex = clipLayoutBounds
                                            )
                                        }
                                    }
                                },
                                onReorderByDragEnd = {
                                    val clipId = draggingClipId
                                    val origIdx = videoClips.indexOfFirst { it.id == clipId }
                                    if (clipId != null && origIdx != -1 && targetDropIndex >= 0) {
                                        val reordered = ClipReorderMath.moveToSlot(videoClips, origIdx, targetDropIndex)
                                        if (reordered.map { it.id } != videoClips.map { it.id }) {
                                            onReorderClips(reordered.map { it.id })
                                        }
                                    }
                                    draggingClipId = null
                                    dragAccumulatedOffsetPx = 0f
                                    targetDropIndex = -1
                                },
                                onReorderByDragCancel = {
                                    draggingClipId = null
                                    dragAccumulatedOffsetPx = 0f
                                    targetDropIndex = -1
                                },
                                onScrub = onScrub,
                                onScrubActiveChange = onScrubActiveChange,
                                visibleWindowProvider = visibleWindowProvider,
                                onAppendMedia = { onAddMedia(ClipType.VIDEO) },
                                onPrependMedia = { onAddMedia(ClipType.VIDEO) },
                                onMoveKeyframe = onMoveKeyframe,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(v1Height)
                                    // Use the existing row as the larger native pan target; this
                                    // preserves the visible gap and lets child clip gestures win.
                                    .scrollable(
                                        state = scrollState,
                                        orientation = Orientation.Horizontal,
                                        reverseDirection = true
                                    )
                                    .testTag("timeline-header-pan-target")
                                    // This boundary keeps lane bounds separate from the full-height
                                    // timeline deselect target.
                                    .semantics(mergeDescendants = true) {
                                        contentDescription = "Main video track"
                                    }
                            ) else if (showEmptyMainAddRow) {
                                // Empty state: no clips anywhere — the
                                // main row is an add row (tile + label)
                                // opening the same add menu (Video /
                                // Audio / Overlay) at t=0.
                                TimelineEmptyMainAddRow(
                                    onAddMedia = {
                                        onScrub(0L)
                                        onAddMedia(ClipType.VIDEO)
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(v1Height)
                                        .scrollable(
                                            state = scrollState,
                                            orientation = Orientation.Horizontal,
                                            reverseDirection = true
                                        )
                                        .testTag("timeline-empty-main-row")
                                )
                            }

                            // Separate source-audio waveform lane directly under
                            // V1; it uses decoded samples only, never synthetic
                            // bars, and spans the first clip's duration.
                            if (showWaveformStrip) {
                                Spacer(Modifier.height(waveformStripSpacing.dp))
                                val firstClip = videoClips.first()
                                val stripWidthDp =
                                    (firstClip.effectiveDurationMs() * msToDp).dp
                                Box(
                                modifier = Modifier
                                        .width(stripWidthDp)
                                        .height(waveformStripHeight.dp)
                                        .clip(RoundedCornerShape(7.dp))
                                        .background(EditorPalette.BgElevated)
                                        .border(1.dp, EditorPalette.BorderGlass, RoundedCornerShape(7.dp))
                                        .semantics(mergeDescendants = true) { contentDescription = "Source audio waveform" }
                                ) {
                                    AudioWaveformBars(
                                        samples = audioWaveform,
                                        durationMs = firstClip.effectiveDurationMs(),
                                        playheadMsProvider = playheadMsProvider,
                                        beatMarkersMs = emptyList(),
                                        isMuted = isClipMuted,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            }
                        }
                    }
                }

                // SCROLLABLE TRACKS below the main strip (CapCut
                // order): text, stickers, effects, adjustment, audio,
                // then slim "+ Add ..." rows for empty categories.
                // Overlay/video layers stack ABOVE the main strip in
                // the pinned header. No dead space: every row here is
                // a populated lane or a slim add row.
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .background(EditorPalette.BgSurface)
                        .horizontalScroll(scrollState)
                        .verticalScroll(supportScrollState)
                ) {
                    Box(
                        modifier = Modifier
                            .width(timelineWidthDp)
                            .height(scrollableTotalDp.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                // Round-2: tight 4dp lane gap (was
                                // 10dp) — CapCut lanes stack nearly
                                // flush; reclaimed height goes to
                                // the preview. T1a: leading pad
                                // applied once at this content root.
                                .padding(top = TIMELINE_LANE_GAP_DP.dp, start = leadingPadDp),
                            verticalArrangement = Arrangement.spacedBy(TIMELINE_LANE_GAP_DP.dp)
                        ) {
                            // No overflow overlay rows: every overlay
                            // lane pins above the main strip (see
                            // pinnedOverlayRows). This loop stays as a
                            // no-op guard so the scrollable stack can
                            // never re-acquire an overlay lane below
                            // Main/audio.
                            overflowOverlayRows.forEach { (layer, rowClips) ->
                                TimelineVideoLayerRow(
                                    layerIndex = layer,
                                    clips = rowClips,
                                    filmstripFrames = filmstripFrames,
                                    frameIntervalMs = frameIntervalMs,
                                    visibleWindowPx = visibleWindowPx,
                                    selectedClipId = selectedClipId,
                                    selectedClipIds = selectedClipIds,
                                    multiSelectMode = multiSelectMode,
                                    onToggleSelectedClip = onToggleSelectedClip,
                                    msToDp = msToDp,
                                    isHidden = layer in hiddenVideoLayers,
                                    isLocked = layer in lockedVideoLayers,
                                    onToggleVisibility = onToggleVideoLayerVisibility,
                                    onToggleLock = onToggleVideoLayerLock,
                                    onSelectClip = onSelectClip,
                                    onMoveClipOffset = onMoveClipOffset,
                                    onDeleteClip = onDeleteClip,
                                    onSeekToKeyframe = onScrub,
                                    onMoveKeyframe = onMoveKeyframe,
                                    onToggleKeyframeAtPlayhead = onToggleKeyframeAtPlayhead,
                                    playheadMsProvider = playheadMsProvider,
                                    snapEdges = allSnapEdges,
                                    magneticSnapping = magneticSnapping,
                                    snapToBeat = snapToBeat,
                                    beatMarkersMs = beatMarkersMs,
                                    markersMs = markersSnapMs,
                                    onPickupHaptic = pickupHapticAction,
                                    onSnapGuideChange = snapGuideAction,
                                    onSnapTick = snapTickAction,
                                    onDragSessionStart = dragSessionStartAction,
                                    onDragSessionEnd = dragSessionEndAction,
                                    onTrimClip = onTrimClip,
                                    visibleWindowProvider = visibleWindowProvider,
                                    onScrub = onScrub,
                                    onScrubActiveChange = onScrubActiveChange,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(overlayLayerHeight)
                                        .semantics {
                                            contentDescription = "Overlay lane V${layer + 1}"
                                        }
                                        .testTag("timeline-overlay-lane-$layer")
                                )
                                // No Spacer here: the scrollable
                                // Column's spacedBy already provides
                                // the lane gap (Kilo review).
                            }

                            // TEXT lane — only when text exists. No "+ Add
                            // text" placeholder: text is added from the
                            // bottom bar, which creates this lane.
                            if (textOverlays.isNotEmpty()) {
                                TimelineTextLane(
                                    textLayers = logicalTextLayers,
                                    rowIndices = textLaneRows,
                                    msToDp = msToDp,
                                    timelineDurationMs = totalDurationMs,
                                    selectedTextOverlayId = selectedTextOverlayId,
                                    onSelectTextOverlay = onSelectTextOverlay,
                                    onSeekToKeyframe = onScrub,
                                    onMoveTextKeyframe = onMoveTextKeyframe,
                                    onToggleTextKeyframeAtPlayhead = onToggleTextKeyframeAtPlayhead,
                                    onMoveTextMaskKeyframe = onMoveTextMaskKeyframe,
                                    onToggleTextMaskKeyframeAtPlayhead = onToggleTextMaskKeyframeAtPlayhead,
                                    onSetTextOverlayRange = onSetTextOverlayRange,
                                    onReorderTextOverlay = onReorderTextOverlay,
                                    onDragSelectTextOverlay = onDragSelectTextOverlay,
                                    snapEdges = allSnapEdges,
                                    markersMs = markersSnapMs,
                                    magneticSnapping = magneticSnapping,
                                    snapToBeat = snapToBeat,
                                    beatMarkersMs = beatMarkersMs,
                                    timelineDurationSnapMs = safeDurationMs,
                                    onSnapGuideChange = snapGuideAction,
                                    onSnapTick = snapTickAction,
                                    onDragSessionStart = dragSessionStartAction,
                                    onDragSessionEnd = dragSessionEndAction,
                                    visibleWindowProvider = visibleWindowProvider,
                                    onScrub = onScrub,
                                    onScrubActiveChange = onScrubActiveChange,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(textLaneHeight.dp)
                                        .semantics(mergeDescendants = true) { contentDescription = "Text" }
                                )
                            }

                            if (keyframeSubLanesOpen) KeyframePropertySubLanes(
                                keyframes = subLaneKeyframes,
                                msToDp = msToDp,
                                title = subLaneTitle,
                                onSeek = onScrub,
                                expanded = keyframeSubLanesOpen,
                                onToggle = onToggleKeyframeSubLanes,
                                modifier = Modifier.fillMaxWidth().height(subLaneHeightDp.dp)
                            )

                            // STICKER lane — only when stickers exist. No
                            // "+ Add sticker" placeholder: stickers are
                            // added from the bottom bar.
                            if (timelineStickerLayers.isNotEmpty()) {
                                TimelineStickerLane(
                                    stickerLayers = timelineStickerLayers,
                                    rowIndices = stickerLaneRows,
                                    msToDp = msToDp,
                                    selectedStickerId = selectedStickerId,
                                    selectedStickerOwnerClipId = selectedStickerOwnerClipId,
                                    timelineDurationMs = totalDurationMs,
                                    onSetStickerRange = onSetStickerRange,
                                    onSetClipStickerRange = onSetClipStickerRange,
                                    snapEdges = allSnapEdges,
                                    markersMs = markersSnapMs,
                                    magneticSnapping = magneticSnapping,
                                    snapToBeat = snapToBeat,
                                    beatMarkersMs = beatMarkersMs,
                                    timelineDurationSnapMs = safeDurationMs,
                                    onSnapGuideChange = snapGuideAction,
                                    onSnapTick = snapTickAction,
                                    onDragSessionStart = dragSessionStartAction,
                                    onDragSessionEnd = dragSessionEndAction,
                                    onSelectSticker = onSelectSticker,
                                    onSelectClipSticker = { ownerId, id, start, end ->
                                        // Prince (11 Dec 2026) supersedes
                                        // PH-11: tapping a sticker item
                                        // selects it AND jumps the
                                        // playhead/preview to it (the lane
                                        // seeks via onSeekToKeyframe).
                                        onSelectClip(ownerId)
                                        onSelectSticker(id)
                                    },
                                    onSeekToKeyframe = onScrub,
                                    visibleWindowProvider = visibleWindowProvider,
                                    onScrub = onScrub,
                                    onScrubActiveChange = onScrubActiveChange,
                                    onMoveStickerKeyframe = onMoveStickerKeyframe,
                                    onToggleStickerKeyframeAtPlayhead = onToggleStickerKeyframeAtPlayhead,
                                    onMoveClipStickerKeyframe = onMoveClipStickerKeyframe,
                                    onToggleClipStickerKeyframeAtPlayhead = onToggleClipStickerKeyframeAtPlayhead,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(stickerLaneHeight.dp)
                                        .semantics(mergeDescendants = true) { contentDescription = "Stickers" }
                                )
                            }

                            // TRACK 3: FX lane — only when a filter, FX or
                            // adjustment is applied. No "+ Add FX"
                            // placeholder: FX is added from the bottom
                            // bar, which creates this lane.
                            if (hasFx) {
                                TimelineFxTrack(
                                    activeFxId = activeFxId,
                                    activeFilterId = activeFilterId,
                                    filterIntensity = filterIntensity,
                                    adjustments = adjustments,
                                    fxIntensity = fxIntensity,
                                    durationMs = safeDurationMs,
                                    msToDp = msToDp,
                                    fxKeyframes = videoClips.firstOrNull { it.id == selectedClipId }?.keyframes?.keyframes
                                        ?: emptyList(),
                                    onSeekToKeyframe = onScrub,
                                    onOpenFilter = onOpenFilter,
                                    onOpenFxPanel = onOpenFxPanel,
                                    onOpenAdjust = onOpenAdjust,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(fxLaneHeight.dp)
                                        .semantics(mergeDescendants = true) {
                                            contentDescription = "Effects and filters"
                                        }
                                )
                            }

                            // ADJUSTMENT lane — slim labelled lane
                            // below the main strip with the other
                            // effects lanes; renders only when layers
                            // exist.
                            if (adjustmentLayers.isNotEmpty()) {
                                TimelineAdjustmentLane(
                                    layers = adjustmentLayers,
                                    hiddenLayerIds = hiddenAdjustmentLayers,
                                    lockedLayerIds = lockedAdjustmentLayers,
                                    selectedLayerId = selectedAdjustmentLayerId,
                                    msToDp = msToDp,
                                    onSelectLayer = onSelectAdjustmentLayer,
                                    onMoveLayer = onMoveAdjustmentLayer,
                                    onTrimLayer = onTrimAdjustmentLayer,
                                    visibleWindowProvider = visibleWindowProvider,
                                    onScrub = onScrub,
                                    onScrubActiveChange = onScrubActiveChange,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(adjLaneHeight.dp)
                                        .semantics(mergeDescendants = true) {
                                            contentDescription = "Adjustment layers"
                                        }
                                )
                            }

                            // DASH MAGNIFIER lane — purple trimmable segment
                            // per dash effect row; tap opens its Adjust
                            // inspector. Renders only when a segment exists.
                            if (dashSegments.isNotEmpty()) {
                                TimelineDashMagnifierLane(
                                    segments = dashSegments,
                                    selectedClipId = selectedDashClipId,
                                    selectedEffectIndex = selectedDashEffectIndex,
                                    msToDp = msToDp,
                                    onSelectSegment = onSelectDashMagnifier,
                                    onMoveSegment = onMoveDashMagnifier,
                                    onTrimSegment = onTrimDashMagnifier,
                                    onScrub = onScrub,
                                    onScrubActiveChange = onScrubActiveChange,
                                    visibleWindowProvider = visibleWindowProvider,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(dashLaneHeight.dp)
                                        .semantics(mergeDescendants = true) {
                                            contentDescription = "Dash Magnifier"
                                        }
                                )
                            }

                            // TRACKS A0 (source video audio), A1 (music), A2 (voice/SFX).
                            // Each renders only when it holds tracks.
                            if (originalVideoAudioTracks.isNotEmpty()) {
                                TimelineAudioTrack(
                                    audioTracks = originalVideoAudioTracks,
                                    durationMs = safeDurationMs,
                                    msToDp = msToDp,
                                    laneMuted = isClipMuted,
                                    beatMarkersMs = beatMarkersMs,
                                    beatMarkersByTrackUri = beatMarkersByTrackUri,
                                    snapToBeat = snapToBeat,
                                    snapEdges = allSnapEdges,
                                    markersMs = markersSnapMs,
                                    magneticSnapping = magneticSnapping,
                                    onSnapGuideChange = snapGuideAction,
                                    onSnapTick = snapTickAction,
                                    onDragSessionStart = dragSessionStartAction,
                                    onDragSessionEnd = dragSessionEndAction,
                                    playheadMsProvider = playheadMsProvider,
                                    selectedAudioTrackId = selectedAudioTrackId,
                                    onSelectAudioTrack = onSelectAudioTrack,
                                    onMoveAudioTrack = onMoveAudioTrack,
                                    onTrimAudioTrack = onTrimAudioTrack,
                                    visibleWindowProvider = visibleWindowProvider,
                                    onScrub = onScrub,
                                    onScrubActiveChange = onScrubActiveChange,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(a0Height)
                                        .semantics(mergeDescendants = true) {
                                            contentDescription = "Original video audio (A0)"
                                        }
                                )
                            }
                            if (musicTracks.isNotEmpty()) {
                                TimelineAudioTrack(
                                    audioTracks = musicTracks,
                                    durationMs = safeDurationMs,
                                    msToDp = msToDp,
                                    beatMarkersMs = beatMarkersMs,
                                    beatMarkersByTrackUri = beatMarkersByTrackUri,
                                    snapToBeat = snapToBeat,
                                    snapEdges = allSnapEdges,
                                    markersMs = markersSnapMs,
                                    magneticSnapping = magneticSnapping,
                                    onSnapGuideChange = snapGuideAction,
                                    onSnapTick = snapTickAction,
                                    onDragSessionStart = dragSessionStartAction,
                                    onDragSessionEnd = dragSessionEndAction,
                                    playheadMsProvider = playheadMsProvider,
                                    selectedAudioTrackId = selectedAudioTrackId,
                                    onSelectAudioTrack = onSelectAudioTrack,
                                    onMoveAudioTrack = onMoveAudioTrack,
                                    onTrimAudioTrack = onTrimAudioTrack,
                                    visibleWindowProvider = visibleWindowProvider,
                                    onScrub = onScrub,
                                    onScrubActiveChange = onScrubActiveChange,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(a1Height)
                                        .semantics(mergeDescendants = true) { contentDescription = "Music (A1)" }
                                )
                            }
                            if (voiceTracks.isNotEmpty()) {
                                TimelineAudioTrack(
                                    audioTracks = voiceTracks,
                                    durationMs = safeDurationMs,
                                    msToDp = msToDp,
                                    beatMarkersMs = beatMarkersMs,
                                    beatMarkersByTrackUri = beatMarkersByTrackUri,
                                    snapToBeat = snapToBeat,
                                    snapEdges = allSnapEdges,
                                    markersMs = markersSnapMs,
                                    magneticSnapping = magneticSnapping,
                                    onSnapGuideChange = snapGuideAction,
                                    onSnapTick = snapTickAction,
                                    onDragSessionStart = dragSessionStartAction,
                                    onDragSessionEnd = dragSessionEndAction,
                                    playheadMsProvider = playheadMsProvider,
                                    selectedAudioTrackId = selectedAudioTrackId,
                                    onSelectAudioTrack = onSelectAudioTrack,
                                    onMoveAudioTrack = onMoveAudioTrack,
                                    onTrimAudioTrack = onTrimAudioTrack,
                                    visibleWindowProvider = visibleWindowProvider,
                                    onScrub = onScrub,
                                    onScrubActiveChange = onScrubActiveChange,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(a2Height)
                                        .semantics(mergeDescendants = true) {
                                            contentDescription = "Voice and sound effects (A2)"
                                        }
                                )
                            }

                            // CapCut empty categories: slim
                            // "+ Add ..." rows AFTER the populated
                            // lanes, so real layers sit closest to the
                            // main strip. Each expands into its real
                            // lane when content exists (the row then
                            // disappears). Labels sit in the
                            // leading-pad area so they read at the left
                            // edge when scrolled to the start.
                            if (showAddAudioRow) TimelineAddRow(
                                label = "Add audio",
                                icon = Icons.Default.MusicNote,
                                testTag = "timeline-add-audio-row",
                                labelOffsetDp = -leadingPadDp + if (playheadCentric && hasMainVideo) 60.dp else 8.dp,
                                onClick = { onAddMedia(ClipType.AUDIO) }
                            )
                            if (showAddTextRow) TimelineAddRow(
                                label = "Add text",
                                icon = Icons.Default.Title,
                                testTag = "timeline-add-text-row",
                                labelOffsetDp = -leadingPadDp + if (playheadCentric && hasMainVideo) 60.dp else 8.dp,
                                onClick = onAddText
                            )
                            if (showAddOverlayRow) TimelineAddRow(
                                label = "Add overlay",
                                icon = Icons.Default.Layers,
                                testTag = "timeline-add-overlay-row",
                                labelOffsetDp = -leadingPadDp + if (playheadCentric && hasMainVideo) 60.dp else 8.dp,
                                onClick = { onAddMedia(ClipType.OVERLAY) }
                            )

                        }
                    }
                }
            }

            // --- 3. UNIFIED VERTICAL PLAYHEAD LINE & TIMESTAMP BADGE ---
            // At canvas-root level (not inside the scrolled content) so it
            // spans the full visible height — pinned header included — and
            // its handle never scrolls off-screen. The horizontal scroll
            // offset is subtracted inside the overlay. Clipped so a
            // left-scrolled playhead never draws outside the timeline viewport.
            Box(modifier = Modifier.fillMaxSize().clipToBounds()) {
                TimelinePlayheadOverlay(
                    playerPositionFlow = playerPositionFlow,
                    fallbackMs = safePlayheadMs,
                    durationMs = safeDurationMs,
                    msToDp = msToDp,
                    leadingPadDp = leadingPadDp,
                    brightLine = playheadCentric,
                    centreFixed = playheadCentric,
                    isSnapped = isPlayheadSnapped,
                    // Provider, not a snapshot read: reading
                    // scrollState.value here would recompose the whole
                    // timeline on every scroll frame.
                    scrollOffsetPx = { scrollState.value.toFloat() },
                    modifier = Modifier
                )
            }
            // T2b (MV-6): snap guide line — drawn ONCE here at the
            // canvas root, sibling of the playhead overlay, above the
            // lanes: a bright 2dp line at the live snap target, full
            // height. Its content-space x is shifted by the scroll
            // offset in the layout phase (provider pattern, like the
            // playhead overlay) so scrolling never recomposes it.
            snapGuideMs?.let { guideMs ->
                Box(modifier = Modifier.fillMaxSize().clipToBounds()) {
                    Box(
                        modifier = Modifier.graphicsLayer {
                            translationX = -scrollState.value.toFloat()
                        }
                    ) {
                        Box(
                            modifier = Modifier
                                .offset(x = leadingPadDp + (guideMs * msToDp).dp - 1.dp)
                                .width(2.dp)
                                .fillMaxHeight()
                                .zIndex(190f)
                                .background(Color(0xFFFFC400))
                                .testTag("timeline-snap-guide")
                        )
                    }
                }
            }
            // NOTE: the canvas Box stays open — the Zoom HUD + multi-select
            // overlays below are its children (they use BoxScope align).

        // Floating Zoom HUD & Frame Precision indicator overlay
        if (showZoomHud || isPinchZooming) {
            TimelineZoomHud(
                zoom = activeZoomDisplay,
                onResetZoom = {
                    activeZoomDisplay = 1.0f
                    onZoomChange(1.0f)
                    showZoomHud = true
                    hudDismissJob?.cancel()
                    hudDismissJob = coroutineScope.launch { delay(1200); showZoomHud = false }
                },
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 4.dp)
                    .zIndex(30f)
            )
        }

        // Compact, accessible multi-select action menu. Mutating actions stay
        // in multi-select; delete is the sole action that clears selection.
        if (multiSelectMode) {
            var actionsExpanded by remember { mutableStateOf(false) }
            val canAutoCutSelection = autoCutAvailable && selectedClipIds.size >= 2 &&
                selectedClipIds.all { id -> clips.any { it.id == id && it.type == ClipType.VIDEO && it.trackIndex == 0 } }
            val stylisticChoices = remember { listOf(StylisticEffectType.VIGNETTE, StylisticEffectType.SEPIA, StylisticEffectType.SHARPEN) }
            val lutChoices = remember { GpuColorProfiles.ALL.take(3) }
            Box(
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 6.dp).zIndex(30f)
                    .clip(RoundedCornerShape(20.dp)).background(Color.White.copy(alpha = 0.96f))
                    .border(1.dp, Color(0xFFFFB300), RoundedCornerShape(20.dp))
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("${selectedClipIds.size} selected", color = Color(0xFF111827), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    IconButton(onClick = { actionsExpanded = true }, modifier = Modifier.size(34.dp).testTag("timeline-multiselect-actions")) {
                        Icon(Icons.Default.MoreVert, "Multi-select actions", tint = Color(0xFF334155), modifier = Modifier.size(19.dp))
                    }
                    Text("Done", color = Color(0xFF8A5A00), fontSize = 12.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.clickable { onClearMultiSelection() }.semantics { contentDescription = "Exit multi-select" })
                }
                DropdownMenu(expanded = actionsExpanded, onDismissRequest = { actionsExpanded = false }, modifier = Modifier.widthIn(max = 260.dp)) {
                    DropdownMenuItem(
                        text = { Text("AutoCut to beats") },
                        onClick = { actionsExpanded = false; onAutoCutSelected() },
                        enabled = canAutoCutSelection,
                        modifier = Modifier.testTag("timeline-action-autocut")
                    )
                    DropdownMenuItem(text = { Text("Duplicate selected") }, onClick = { actionsExpanded = false; onDuplicateSelectedClips() }, modifier = Modifier.testTag("timeline-action-duplicate"))
                    DropdownMenuItem(text = { Text("Group selected") }, onClick = { actionsExpanded = false; onGroupSelectedClips() }, modifier = Modifier.testTag("timeline-action-group"))
                    DropdownMenuItem(text = { Text("Nest selected (flatten)") }, onClick = { actionsExpanded = false; onNestSelectedClips() }, modifier = Modifier.testTag("timeline-action-nest"))
                    DropdownMenuItem(text = { Text("Delete selected") }, onClick = { actionsExpanded = false; onDeleteClips(selectedClipIds); onClearMultiSelection() }, modifier = Modifier.testTag("timeline-action-delete"))
                    Text("Speed", color = EditorPalette.TextTertiary, fontSize = 11.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
                    listOf(0.5f, 1f, 1.5f, 2f).forEach { speed ->
                        DropdownMenuItem(text = { Text("${speed}x") }, onClick = { actionsExpanded = false; onApplySpeedToSelectedClips(speed) }, modifier = Modifier.testTag("timeline-action-speed-${speed}x"))
                    }
                    Text("Filters/LUTs", color = EditorPalette.TextTertiary, fontSize = 11.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
                    stylisticChoices.forEach { effect ->
                        DropdownMenuItem(
                            text = { Text("Filter: ${effect.title}") },
                            onClick = {
                                actionsExpanded = false
                                onApplyFilterToSelectedClips(
                                    GpuFilterConfig(
                                        stylisticEffect = effect,
                                        stylisticIntensity = effect.defaultParam.coerceIn(0f, 1f),
                                        effectParam = effect.defaultParam.coerceIn(0f, 1f)
                                    )
                                )
                            },
                            modifier = Modifier.testTag("timeline-action-filter-${effect.name.lowercase()}")
                        )
                    }
                    lutChoices.forEach { profile ->
                        DropdownMenuItem(
                            text = { Text("LUT: ${profile.name}") },
                            onClick = {
                                actionsExpanded = false
                                onApplyLutToSelectedClips(profile.id, 1f)
                            },
                            modifier = Modifier.testTag("timeline-action-lut-${profile.id}")
                        )
                    }
                }
            }
        }
    }
}
    }
    }
    }
    }
}

/**
 * State-driven convenience overload for easy drop-in usage across screens.
 */
@Composable
fun VideoTimeline(
    state: EditorState,
    onScrub: (Long) -> Unit,
    onScrubActiveChange: (Boolean) -> Unit = {},
    onSelectClip: (String?) -> Unit,
    // Tapping empty timeline space clears the selection (hides the clip
    // action bar). No-op default keeps standalone callers working.
    onDeselect: () -> Unit = {},
    onReorderClips: (orderedIds: List<String>) -> Unit,
    onAddMedia: (ClipType) -> Unit,
    onSplitClip: (clipId: String, atMs: Long) -> Unit,
    onDuplicateClip: (clipId: String) -> Unit,
    onDeleteClip: (clipId: String) -> Unit,
    onZoomChange: (Float) -> Unit,
    filmstripFrames: Map<Pair<com.apexstudio.editor.thumbnail.TimelineThumbnailSourceKey, Long>, Bitmap> = emptyMap(),
    frameIntervalMs: Long = 1000L,
    transitions: List<ClipTransition> = state.project?.transitions ?: emptyList(),
    onOpenTransition: (fromClipId: String, toClipId: String) -> Unit = { _, _ -> },
    onOpenSpeed: () -> Unit,
    onOpenTrim: () -> Unit,
    modifier: Modifier = Modifier,
    onTrimClip: (clipId: String, startMs: Long, endMs: Long) -> Unit = { _, _, _ -> },
    onMoveClipOffset: (clipId: String, offsetMs: Long) -> Unit = { _, _ -> },
    onDeleteClips: (Set<String>) -> Unit = {},
    onDuplicateSelectedClips: () -> Unit = {},
    onGroupSelectedClips: () -> Unit = {},
    onNestSelectedClips: () -> Unit = {},
    onApplySpeedToSelectedClips: (Float) -> Unit = {},
    onApplyFilterToSelectedClips: (GpuFilterConfig) -> Unit = {},
    onApplyLutToSelectedClips: (String, Float) -> Unit = { _, _ -> },
    onToggleMultiSelect: () -> Unit = {},
    onToggleSelectedClip: (String) -> Unit = {},
    onClearMultiSelection: () -> Unit = {},
    onToggleKeyframeAtPlayhead: (clipId: String) -> Unit = {},
    onMoveKeyframe: (clipId: String, keyframeId: String, newTimeMs: Long) -> Unit = { _, _, _ -> },
    onSelectKeyframe: (clipId: String, timeMs: Long) -> Unit = { _, _ -> },
    onToggleTextKeyframeAtPlayhead: (clipId: String, overlayId: String) -> Unit = { _, _ -> },
    onMoveTextKeyframe: (clipId: String, overlayId: String, keyframeId: String, newTimeMs: Long) -> Unit = { _, _, _, _ -> },
    onToggleStickerKeyframeAtPlayhead: (stickerId: String) -> Unit = {},
    onMoveStickerKeyframe: (stickerId: String, keyframeId: String, newTimeMs: Long) -> Unit = { _, _, _ -> },
    onToggleTextMaskKeyframeAtPlayhead: (clipId: String, overlayId: String) -> Unit = { _, _ -> },
    onMoveTextMaskKeyframe: (clipId: String, overlayId: String, keyframeId: String, newTimeMs: Long) -> Unit = { _, _, _, _ -> },
    onSelectAudioTrack: (String) -> Unit = {},
    onMoveAudioTrack: (trackId: String, startTimeMs: Long) -> Unit = { _, _ -> },
    onTrimAudioTrack: (trackId: String, trimStartMs: Long, trimEndMs: Long, startTimeMs: Long) -> Unit = { _, _, _, _ -> },
    // Multi-layer controls (wired by the editor screen).
    hiddenVideoLayers: Set<Int> = state.hiddenVideoLayers,
    lockedVideoLayers: Set<Int> = state.lockedVideoLayers,
    onToggleVideoLayerVisibility: (Int) -> Unit = {},
    onToggleVideoLayerLock: (Int) -> Unit = {},
    playerPositionFlow: kotlinx.coroutines.flow.StateFlow<Long>? = null,
    activeFilterId: String? = state.activeFilterId,
    filterIntensity: Float = state.filterIntensity,
    adjustments: com.apexstudio.app.domain.model.VideoAdjustments = state.adjustments,
    fxIntensity: Float = state.fxIntensity,
    selectedTextOverlayId: String? = state.selectedTextOverlayId,
    selectedStickerId: String? = state.selectedStickerId,
    onSelectTextOverlay: (clipId: String, overlayId: String) -> Unit = { _, _ -> },
    onSelectSticker: (String?) -> Unit = {},
    onOpenFilter: () -> Unit = {},
    onOpenFxPanel: () -> Unit = {},
    onOpenAdjust: () -> Unit = {},
    // Hoisted scroll state (see the full overload): owned by the caller
    // so sheet open/close can never reset the timeline scroll.
    scrollState: ScrollState = rememberScrollState(),
    vScrollState: ScrollState = rememberScrollState(),
    onSetTextOverlayRange: ((clipId: String, overlayId: String, startMs: Long, endMs: Long) -> Unit)? = null,
    onReorderTextOverlay: (clipId: String, overlayId: String, direction: Int) -> Unit = { _, _, _ -> },
    onDragSelectTextOverlay: (clipId: String, overlayId: String) -> Unit = onSelectTextOverlay,
    onSetStickerRange: ((stickerId: String, startMs: Long, endMs: Long) -> Unit)? = null,
    onToggleClipStickerKeyframeAtPlayhead: ((ownerClipId: String, stickerId: String) -> Unit)? = null,
    onMoveClipStickerKeyframe: ((ownerClipId: String, stickerId: String, keyframeId: String, projectTimeMs: Long) -> Unit)? = null,
    onSetClipStickerRange: ((ownerClipId: String, stickerId: String, projectStartMs: Long, projectEndMs: Long) -> Unit)? = null,
    onToggleMagneticSnapping: () -> Unit = {},
    onToggleSnapToBeat: () -> Unit = {},
    onAutoCutSelected: () -> Unit = {},
    compactTimeline: Boolean = false,
    keyframeSubLanesOpen: Boolean = false,
    onToggleKeyframeSubLanes: () -> Unit = {},
    onAddText: () -> Unit = {},
    onToggleMuteClip: () -> Unit = {},
    onOpenCover: () -> Unit = {},
    onMarkerTap: (String) -> Unit = {},
    onRulerLongPress: (Long) -> Unit = {},
    // Adjustment lane wiring (defaults keep standalone callers working).
    onSelectAdjustmentLayer: (String) -> Unit = {},
    onMoveAdjustmentLayer: (String, Long) -> Unit = { _, _ -> },
    onTrimAdjustmentLayer: (String, Long, Long) -> Unit = { _, _, _ -> },
    onSelectDashMagnifier: (clipId: String, effectIndex: Int) -> Unit = { _, _ -> },
    onMoveDashMagnifier: (clipId: String, effectIndex: Int, deltaSourceMs: Long) -> Unit =
        { _, _, _ -> },
    onTrimDashMagnifier: (clipId: String, effectIndex: Int, startMs: Long, endMs: Long) -> Unit =
        { _, _, _, _ -> },
) {
    val project = state.project
    val autoCutAvailable = state.selectedAudioTrackId?.let { trackId ->
        val beatTrack = project?.audioTracks?.firstOrNull { it.id == trackId }
        beatTrack != null && beatTrack.kind == AudioTrack.Kind.MUSIC &&
            state.beatMarkersByTrackUri[beatTrack.uri].orEmpty().size >= 2
    } == true
    val sharedSnapTimes = remember(project?.timeline) { project?.timeline?.collectAllTimecodes().orEmpty() }
    val clips = project?.clips.orEmpty().map { clip ->
        val sharedTrack: KeyframeTrack? = project?.sharedKeyframeTrackFor(clip.id, clip.keyframes)
        if (sharedTrack == null || sharedTrack == clip.keyframes) clip else clip.copy(keyframes = sharedTrack)
    }
    val audioTracks = state.project?.audioTracks ?: emptyList()
    val textOverlays = clips.flatMap { it.textOverlays }
    // Project-level stickers stay project-clock; the full overload also maps
    // legacy clip-attached stickers into this lane.
    val stickers = state.project?.stickers ?: emptyList()
    val selectedStickerOwnerClipId = when {
        project?.stickers.orEmpty().any { it.id == selectedStickerId } -> null
        else -> clips.firstOrNull { clip ->
            clip.id == state.selectedClipId && clip.stickers.any { it.id == selectedStickerId }
        }?.id
    }

    VideoTimeline(
        clips = clips,
        audioTracks = audioTracks,
        textOverlays = textOverlays,
        stickers = stickers,
        activeFxId = state.activeFxId,
        selectedTextOverlayId = selectedTextOverlayId,
        selectedStickerId = selectedStickerId,
        selectedStickerOwnerClipId = selectedStickerOwnerClipId,
        activeFilterId = activeFilterId,
        filterIntensity = filterIntensity,
        adjustments = adjustments,
        adjustmentLayers = project?.adjustmentLayers ?: emptyList(),
        hiddenAdjustmentLayers = project?.hiddenAdjustmentLayers ?: emptySet(),
        lockedAdjustmentLayers = project?.lockedAdjustmentLayers ?: emptySet(),
        selectedAdjustmentLayerId = state.selectedAdjustmentLayerId,
        onSelectAdjustmentLayer = onSelectAdjustmentLayer,
        onMoveAdjustmentLayer = onMoveAdjustmentLayer,
        onTrimAdjustmentLayer = onTrimAdjustmentLayer,
        selectedDashClipId = state.selectedDashClipId,
        selectedDashEffectIndex = state.selectedDashEffectIndex,
        onSelectDashMagnifier = onSelectDashMagnifier,
        onMoveDashMagnifier = onMoveDashMagnifier,
        onTrimDashMagnifier = onTrimDashMagnifier,
        fxIntensity = fxIntensity,
        onSelectTextOverlay = onSelectTextOverlay,
        onSelectSticker = onSelectSticker,
        filmstripFrames = filmstripFrames,
        frameIntervalMs = frameIntervalMs,
        onOpenFilter = onOpenFilter,
        onOpenFxPanel = onOpenFxPanel,
        onOpenAdjust = onOpenAdjust,
        totalDurationMs = state.durationMs,
        playheadMs = state.playerPositionMs,
        timelineZoom = state.timelineZoom,
        playheadCentric = state.timelinePlayheadCentric,
        selectedClipId = state.selectedClipId,
        multiSelectMode = state.multiSelectMode,
        selectedClipIds = state.selectedClipIds,
        onToggleMultiSelect = onToggleMultiSelect,
        onToggleSelectedClip = onToggleSelectedClip,
        onClearMultiSelection = onClearMultiSelection,
        isPlaying = state.isPlaying,
        audioWaveform = state.audioWaveform,
        beatMarkersMs = state.beatMarkersMs,
        beatMarkersByTrackUri = state.beatMarkersByTrackUri,
        markers = state.project?.markers.orEmpty(),
        selectedMarkerId = state.selectedMarkerId,
        onMarkerTap = onMarkerTap,
        onRulerLongPress = onRulerLongPress,
        snapToBeat = state.snapToBeat,
        magneticSnapping = state.magneticSnapping,
        snapToMarkersEnabled = state.snapToMarkersEnabled,
        sharedSnapTimes = sharedSnapTimes,
        onToggleMagneticSnapping = onToggleMagneticSnapping,
        onToggleSnapToBeat = onToggleSnapToBeat,
        onAutoCutSelected = onAutoCutSelected,
        autoCutAvailable = autoCutAvailable,
        onScrub = onScrub,
        onScrubActiveChange = onScrubActiveChange,
        onSelectClip = { onSelectClip(it) },
        onDeselect = onDeselect,
        onReorderClips = onReorderClips,
        onAddMedia = onAddMedia,
        onSplitClip = onSplitClip,
        onDuplicateClip = onDuplicateClip,
        onDeleteClip = onDeleteClip,
        onZoomChange = onZoomChange,
        transitions = transitions,
        onOpenTransition = onOpenTransition,
        modifier = modifier,
        onTrimClip = onTrimClip,
        onMoveClipOffset = onMoveClipOffset,
        onDeleteClips = onDeleteClips,
        onDuplicateSelectedClips = onDuplicateSelectedClips,
        onGroupSelectedClips = onGroupSelectedClips,
        onNestSelectedClips = onNestSelectedClips,
        onApplySpeedToSelectedClips = onApplySpeedToSelectedClips,
        onApplyFilterToSelectedClips = onApplyFilterToSelectedClips,
        onApplyLutToSelectedClips = onApplyLutToSelectedClips,
        onToggleKeyframeAtPlayhead = onToggleKeyframeAtPlayhead,
        onOpenSpeed = onOpenSpeed,
        onOpenTrim = onOpenTrim,
        onMoveKeyframe = onMoveKeyframe,
        onSelectKeyframe = onSelectKeyframe,
        onToggleTextKeyframeAtPlayhead = onToggleTextKeyframeAtPlayhead,
        onMoveTextKeyframe = onMoveTextKeyframe,
        onToggleStickerKeyframeAtPlayhead = onToggleStickerKeyframeAtPlayhead,
        onMoveStickerKeyframe = onMoveStickerKeyframe,
        onToggleClipStickerKeyframeAtPlayhead = onToggleClipStickerKeyframeAtPlayhead,
        onMoveClipStickerKeyframe = onMoveClipStickerKeyframe,
        onToggleTextMaskKeyframeAtPlayhead = onToggleTextMaskKeyframeAtPlayhead,
        onMoveTextMaskKeyframe = onMoveTextMaskKeyframe,
        onSetTextOverlayRange = onSetTextOverlayRange,
        onReorderTextOverlay = onReorderTextOverlay,
        onDragSelectTextOverlay = onDragSelectTextOverlay,
        onSetStickerRange = onSetStickerRange,
        onSetClipStickerRange = onSetClipStickerRange,
        selectedAudioTrackId = state.selectedAudioTrackId,
        onSelectAudioTrack = onSelectAudioTrack,
        onMoveAudioTrack = onMoveAudioTrack,
        onTrimAudioTrack = onTrimAudioTrack,
        hiddenVideoLayers = hiddenVideoLayers,
        lockedVideoLayers = lockedVideoLayers,
        onToggleVideoLayerVisibility = onToggleVideoLayerVisibility,
        onToggleVideoLayerLock = onToggleVideoLayerLock,
        playerPositionFlow = playerPositionFlow,
        scrollState = scrollState,
        vScrollState = vScrollState,
        compactTimeline = compactTimeline,
        keyframeSubLanesOpen = keyframeSubLanesOpen,
        onToggleKeyframeSubLanes = onToggleKeyframeSubLanes,
        onAddText = onAddText,
        onToggleMuteClip = onToggleMuteClip,
        isClipMuted = state.project?.originalVideoMuted ?: false,
        onOpenCover = onOpenCover
    )
}

// ==========================================
// SUB-COMPONENTS
// ==========================================

/**
 * Time Ruler with scale tick marks and beat diamond markers.
 */
@Composable
private fun TimelineTimeRuler(
    durationMs: Long,
    secondWidthDp: Dp,
    msToDp: Float,
    beatMarkersMs: List<Long>,
    snapToBeat: Boolean,
    markers: List<com.apexstudio.app.domain.model.TimelineMarker> = emptyList(),
    selectedMarkerId: String? = null,
    modifier: Modifier = Modifier
) {
    val theme = ApexThemeTokens.current
    val tc = EditorPalette.Timeline
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp))
            .background(EditorPalette.Timeline.ruler)
    ) {
        val totalSec = (durationMs / 1000L).toInt().coerceAtLeast(1)
        val labelStyle = remember {
            TextStyle(fontSize = 9.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold)
        }
        val textMeasurer = rememberTextMeasurer()
        val widestTimeLabel = remember(durationMs) { TimeFormat.msToShort(durationMs.coerceAtLeast(0L)) }
        val labelWidthPx = remember(textMeasurer, widestTimeLabel, labelStyle) {
            textMeasurer.measure(
                text = AnnotatedString(widestTimeLabel),
                style = labelStyle,
                softWrap = false,
                maxLines = 1
            ).size.width.toFloat()
        }
        val labelWidthDp = with(LocalDensity.current) { labelWidthPx.toDp().value }
        val stepSec = timelineRulerLabelStepSeconds(secondWidthDp.value, labelWidthDp)

        Canvas(modifier = Modifier.fillMaxSize()) {
            val h = size.height

            // Render frame-level, sub-second and second tick marks
            for (sec in 0..totalSec + 2) {
                val secStartMs = sec * 1000L
                val secXPx = (secStartMs * msToDp).dp.toPx()

                // High zoom: 30fps individual frame ticks (every ~33.3ms)
                if (secondWidthDp >= 320.dp) {
                    for (f in 1..29) {
                        if (f % 5 != 0) {
                            val fMs = secStartMs + (f * 33.33f).toLong()
                            val fXPx = (fMs * msToDp).dp.toPx()
                            drawLine(
                                color = tc.tick.copy(alpha = 0.55f),
                                start = Offset(fXPx, h - 3f),
                                end = Offset(fXPx, h),
                                strokeWidth = 1f
                            )
                        }
                    }
                }

                // Medium-high zoom: 5-frame ticks (every ~166.7ms)
                if (secondWidthDp >= 140.dp) {
                    for (f5 in 1..5) {
                        if (f5 != 3) { // 3 is half-second (15 frames)
                            val fMs = secStartMs + (f5 * 166.7f).toLong()
                            val fXPx = (fMs * msToDp).dp.toPx()
                            drawLine(
                                color = tc.tick,
                                start = Offset(fXPx, h - 5.5f),
                                end = Offset(fXPx, h),
                                strokeWidth = 1f
                            )
                        }
                    }
                }

                // Half-second tick (15 frames at 30fps)
                val halfXPx = ((secStartMs + 500L) * msToDp).dp.toPx()
                drawLine(
                    color = if (secondWidthDp >= 180.dp) theme.primary.copy(alpha = 0.8f) else tc.tick,
                    start = Offset(halfXPx, h - if (secondWidthDp >= 180.dp) 8f else 6f),
                    end = Offset(halfXPx, h),
                    strokeWidth = if (secondWidthDp >= 180.dp) 1.5f else 1f
                )

                // Full second tick
                drawLine(
                    color = tc.tick,
                    start = Offset(secXPx, h - 12f),
                    end = Offset(secXPx, h),
                    strokeWidth = 1.5f
                )
            }

            // Neutral baseline keeps timing separate from clip selection accents.
            drawLine(
                color = tc.tick,
                start = Offset(0f, h - 0.75f),
                end = Offset(size.width, h - 0.75f),
                strokeWidth = 1.5f
            )

            // Beat Markers (Cyan diamonds on ruler)
            if (snapToBeat && beatMarkersMs.isNotEmpty()) {
                beatMarkersMs.forEach { beatMs ->
                    val beatXPx = (beatMs * msToDp).dp.toPx()
                    val diamond = Path().apply {
                        moveTo(beatXPx, h - 10f)
                        lineTo(beatXPx + 3.5f, h - 6f)
                        lineTo(beatXPx, h - 2f)
                        lineTo(beatXPx - 3.5f, h - 6f)
                        close()
                    }
                    drawPath(diamond, color = theme.primary)
                }
            }

            // Timeline markers: stem + downward flag at the top of the
            // ruler. Markers beyond the ruler range are not drawn (the
            // marker list still shows them).
            markers.forEach { marker ->
                if (marker.timeMs < 0L || marker.timeMs > durationMs) return@forEach
                val markerXPx = (marker.timeMs * msToDp).dp.toPx()
                val isSelected = marker.id == selectedMarkerId
                val markerColor = Color(marker.colorArgb)
                    .copy(alpha = if (isSelected) 1f else 0.8f)
                val flagWidthPx = (if (isSelected) 9.dp else 7.dp).toPx()
                val flagHeightPx = (if (isSelected) 11.dp else 9.dp).toPx()
                drawLine(
                    color = markerColor,
                    start = Offset(markerXPx, flagHeightPx * 0.6f),
                    end = Offset(markerXPx, h),
                    strokeWidth = if (isSelected) 2.5f else 1.5f
                )
                val flag = Path().apply {
                    moveTo(markerXPx, 1f)
                    lineTo(markerXPx + flagWidthPx, 1f + flagHeightPx / 2f)
                    lineTo(markerXPx, 1f + flagHeightPx)
                    close()
                }
                drawPath(flag, color = markerColor)
            }
        }

        // Keep the 2s normal-zoom / 1s frame-level cadence, widening labels
        // at lower zoom so their measured text does not overlap.
        // Time labels: laid out in a Box (NOT a Row) so each label's
        // offset(x) is ABSOLUTE from the ruler origin, matching the
        // Canvas ticks and the playhead. In a Row, offsets are relative
        // to each child's sequential position, so every label's text
        // width accumulated and pushed all later labels right — the
        // ruler read progressively "behind" the playhead (00:20 on the
        // preview vs ~00:16 on the ruler, drift growing with time).
        Box(
            modifier = Modifier.fillMaxSize()
        ) {
            for (sec in 0..totalSec step stepSec) {
                val secOffsetDp = (sec * 1000L * msToDp).dp
                Box(
                    modifier = Modifier
                        .offset(x = secOffsetDp)
                        .padding(start = 2.dp, top = 2.dp)
                ) {
                    Text(
                        // CapCut-style: compact MM:SS majors at every step.
                        text = TimeFormat.msToShort(sec * 1000L),
                        color = EditorPalette.Timeline.rulerText,
                        style = labelStyle,
                        modifier = Modifier.testTag("timeline-ruler-label-$sec")
                    )
                }
                if (stepSec == 1 && sec < totalSec) {
                    Box(
                        modifier = Modifier
                            .offset(x = ((sec * 1000L + 500L) * msToDp).dp)
                            .padding(top = 6.dp)
                            .size(3.dp)
                            .clip(CircleShape)
                            .background(EditorPalette.Timeline.tick)
                            .testTag("timeline-ruler-dot-$sec")
                    )
                }
            }

            // RU-3: at frame-level zoom (≥320 dp/s, reachable since the
            // T1a zoom-cap raise) add sub-second labels at the half-second
            // ticks so precision editing has a numeric readout.
            if (secondWidthDp >= 320.dp) {
                for (sec in 0..totalSec) {
                    val halfMs = sec * 1000L + 500L
                    if (halfMs > durationMs) break
                    Box(
                        modifier = Modifier
                            .offset(x = (halfMs * msToDp).dp)
                            .padding(start = 2.dp, top = 14.dp)
                    ) {
                        Text(
                            text = "${TimeFormat.msToShort(halfMs)}.5",
                            color = EditorPalette.Timeline.rulerText.copy(alpha = 0.75f),
                            style = labelStyle,
                            modifier = Modifier.testTag("timeline-ruler-label-half-$sec")
                        )
                    }
                }
            }

            // Marker name labels beside their flags. Collision rule: when
            // markers are too close together only the first (or the
            // selected) label is drawn; every flag still renders.
            val markerLabelStyle = remember {
                TextStyle(fontSize = 9.sp, fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold)
            }
            var nextFreeLabelXD = 0f
            markers
                .filter { it.timeMs in 0L..durationMs }
                .sortedWith(compareBy({ it.timeMs }, { it.id }))
                .forEach { marker ->
                    val markerXD = (marker.timeMs * msToDp).toFloat()
                    val isSelected = marker.id == selectedMarkerId
                    if (!isSelected && markerXD < nextFreeLabelXD) return@forEach
                    val labelWidthDp = with(LocalDensity.current) {
                        textMeasurer.measure(
                            text = AnnotatedString(marker.name),
                            style = markerLabelStyle,
                            softWrap = false,
                            maxLines = 1
                        ).size.width.toDp().value
                    }
                    nextFreeLabelXD = markerXD + 10f + labelWidthDp + 4f
                    Box(
                        modifier = Modifier
                            .offset(x = (markerXD + 9f).dp)
                            .padding(top = 1.dp)
                            .semantics {
                                contentDescription =
                                    "Marker ${marker.name} at ${TimeFormat.msToShort(marker.timeMs)}"
                            }
                            .testTag("timeline-marker-label-${marker.id}")
                    ) {
                        Text(
                            text = marker.name,
                            color = Color(marker.colorArgb),
                            style = markerLabelStyle,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.widthIn(max = 96.dp)
                        )
                    }
                }
        }
    }
}

/**
 * Overlay Track (V2: Picture-in-Picture videos, text titles, and stickers).
 *
 * Pro layout with two lanes:
 * - Lane 1: overlay clips positioned by timelineOffsetMs (absolute), finger-drag to move,
 *   each with a keyframe diamond strip (tap = seek, drag = move, "+" = toggle at playhead).
 * - Lane 2: text overlays positioned by startMs, each with its own keyframe lane.
 */
/**
 * Filmstrip cells for ONE clip: dp-interval frames culled to the
 * visible window.
 *
 * - Clip width is ALWAYS duration x pxPerSecond (set by the caller);
 *   cells never size the clip — a long clip renders its full width
 *   whether or not its frames have arrived yet.
 * - Only cells intersecting [clipStartPx, clipEndPx] ∩ visibleWindow
 *   are composed, so a 10-minute clip at 10x zoom never composes
 *   ~5000 cells (it composes the ~40–60 on screen).
 * - A cell shows its exact frame when present, else the nearest
 *   EARLIER frame (e.g. right after a zoom change, when the new
 *   interval's keys haven't arrived yet), else the placeholder.
 * - Cell positions derive from TIME (cell index x interval x msToDp),
 *   never from accumulated cell widths, so rounding can't drift the
 *   frames away from their true timeline positions.
 */
@Composable
private fun FilmstripCells(
    sourceKey: com.apexstudio.editor.thumbnail.TimelineThumbnailSourceKey,
    clipStartMs: Long,
    clipDurMs: Long,
    msToDp: Float,
    frameIntervalMs: Long,
    visibleWindowPx: Pair<Int, Int>,
    filmstripFrames: Map<Pair<com.apexstudio.editor.thumbnail.TimelineThumbnailSourceKey, Long>, Bitmap>,
    placeholderIconSize: Dp = 14.dp,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val msToPx = msToDp * density.density
    val clipStartPx = clipStartMs * msToPx
    val cellPx = frameIntervalMs * msToPx
    val cellWidthDp = (frameIntervalMs * msToDp).dp
    val cellCount = kotlin.math.ceil(clipDurMs / frameIntervalMs.toFloat())
        .toInt().coerceAtLeast(1)
    // Sorted keys for this clip (nearest-earlier fallback).
    val clipKeys = remember(filmstripFrames, sourceKey) {
        filmstripFrames.keys.filter { it.first == sourceKey }.map { it.second }.sorted()
    }
    Box(modifier = modifier) {
        if (cellPx <= 0f) return@Box
        val firstCell = maxOf(
            0,
            kotlin.math.floor((visibleWindowPx.first - clipStartPx) / cellPx).toInt()
        )
        val lastCell = minOf(
            cellCount - 1,
            kotlin.math.ceil((visibleWindowPx.second - clipStartPx) / cellPx).toInt()
        )
        for (cell in firstCell..lastCell) {
            val keyMs = cell * frameIntervalMs
            val frameBmp = filmstripFrames[sourceKey to keyMs] ?: run {
                val idx = clipKeys.binarySearch(keyMs)
                val earlier = if (idx >= 0) idx - 1 else -idx - 2
                if (earlier >= 0) filmstripFrames[sourceKey to clipKeys[earlier]] else null
            }
            Box(
                modifier = Modifier
                    .offset(x = (cell * frameIntervalMs * msToDp).dp)
                    .width(cellWidthDp)
                    .fillMaxHeight()
                    .background(Color(0xFF101A2B))
            ) {
                if (frameBmp != null) {
                    val cachedImg = remember(frameBmp) { frameBmp.asImageBitmap() }
                    Image(
                        bitmap = cachedImg,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Default.Movie,
                            contentDescription = null,
                            tint = Color(0xFF62748F),
                            modifier = Modifier.size(placeholderIconSize)
                        )
                    }
                }
            }
        }
    }
}

/**
 * T2a (TR-4): live duration bubble shown above the dragged trim edge.
 * Shows the clip's NEW duration and the signed delta from the duration at
 * drag start, e.g. "3.5s (+0.5s)". Rendered by the lane that owns the drag,
 * anchored to the dragged edge so it stays on screen while that edge is
 * under the finger.
 */
@Composable
internal fun TrimDurationBubble(
    durationMs: Long,
    deltaMs: Long,
    modifier: Modifier = Modifier,
    // When true the bubble extends LEFT from the anchor point (its right
    // edge sits at the anchor), keeping it inside the viewport when the
    // dragged edge is in the viewport's right half (see
    // trimBubbleAnchorLeft).
    anchorLeft: Boolean = false
) {
    Box(
        modifier = modifier
            .then(
                if (anchorLeft) Modifier.layout { measurable, constraints ->
                    val placeable = measurable.measure(constraints)
                    layout(placeable.width, placeable.height) {
                        placeable.placeRelative(-placeable.width, 0)
                    }
                } else Modifier
            )
            .clip(RoundedCornerShape(6.dp))
            .background(Color(0xF2FFFFFF))
            .border(1.dp, Color(0xFF111827), RoundedCornerShape(6.dp))
            .testTag("timeline-trim-readout")
            .padding(horizontal = 6.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = "${formatTrimDuration(durationMs)} (${formatTrimDelta(deltaMs)})",
            color = Color(0xFF111827),
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false
        )
    }
}

/**
 * T2a (TR-4): lane-level trim bubble state, hoisted out of the clip
 * segments (several lanes clip their own bounds, which would cut a
 * bubble rendered inside a segment). [topYDp] is the bubble's y offset
 * within the lane root.
 */
internal data class LaneTrimBubble(
    val durationMs: Long,
    val deltaMs: Long,
    val isStartEdge: Boolean,
    val edgeMs: Long,
    val topYDp: Int
)

/**
 * Reference layout slim add row ("+ Add audio" etc.): one thin row
 * beneath the main strip, replaced by the real lane once content
 * exists. The whole row is the tap target.
 */
@Composable
private fun TimelineAddRow(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    testTag: String,
    labelOffsetDp: Dp,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(TIMELINE_ADD_ROW_HEIGHT_DP.dp)
            // No clip(): the label is offset into the leading-pad area
            // and clipping hid it entirely (invisible add-rows).
            .background(EditorPalette.Timeline.addRow, RoundedCornerShape(4.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.CenterStart
    ) {
        Row(
            modifier = Modifier.offset(x = labelOffsetDp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = EditorPalette.TextSecondary,
                modifier = Modifier.size(14.dp)
            )
            Icon(
                Icons.Default.Add,
                contentDescription = null,
                tint = EditorPalette.TextSecondary,
                modifier = Modifier.size(12.dp)
            )
            Text(
                text = label,
                color = EditorPalette.TextSecondary,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1
            )
        }
    }
}

/** Left-of-track control (Mute clip / Cover) in the reference layout. */
@Composable
private fun TimelineLeftControl(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    testTag: String,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .width(48.dp)
            .height(48.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(EditorPalette.Timeline.addTile)
            .clickable(onClick = onClick)
            .testTag(testTag)
            .semantics { contentDescription = label }
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = EditorPalette.Timeline.laneText,
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = label,
            color = EditorPalette.Timeline.laneText,
            fontSize = 9.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1
        )
    }
}

/**
 * Round-2 (LN-8/LN-9): the main track's add tile — one visual for the
 * before-start tile, the track-end append tile and the empty-state row.
 * CapCut placement: "+" sits BEFORE the first clip and after the last
 * clip, never in a lane below the main track.
 */
@Composable
private fun TimelineAddTile(
    contentDescription: String,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .width(TIMELINE_ADD_TILE_WIDTH_DP.dp)
            .fillMaxHeight()
            .padding(vertical = 6.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(EditorPalette.Timeline.addTile)
            .border(1.dp, EditorPalette.BorderGlass, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            Icons.Default.Add,
            contentDescription = null,
            tint = EditorPalette.Accent,
            modifier = Modifier.size(20.dp)
        )
    }
}

/**
 * Round-2 empty state (LN-10): a clip-less project keeps its main row
 * as an add row — tile at t=0 plus a label — so the timeline itself
 * always shows an obvious add path. The tile opens the add menu
 * (Video / Audio / Overlay) with the playhead at 0.
 */
@Composable
private fun TimelineEmptyMainAddRow(
    onAddMedia: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.background(EditorPalette.Timeline.canvas),
        contentAlignment = Alignment.CenterStart
    ) {
        TimelineAddTile(
            contentDescription = "Add media",
            testTag = "timeline-empty-add-tile",
            onClick = onAddMedia
        )
        Text(
            text = "Add media",
            color = EditorPalette.TextSecondary,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(
                start = (TIMELINE_ADD_TILE_WIDTH_DP + TIMELINE_ADD_TILE_GAP_DP + 4).dp
            )
        )
    }
}

/**
 * One overlay/video layer row (T4, LN-5): exactly one row per
 * trackIndex, derived by [overlayLaneRows]. Every chip is positioned by
 * [MediaClip.timelineOffsetMs] with a filmstrip and keyframe strip.
 * Same-lane move/trim drags hard-clamp at neighbour edges (MV-7) via
 * [clampOverlayMove] / [clampOverlayTrimEdge].
 */
@Composable
private fun TimelineVideoLayerRow(
    layerIndex: Int,
    clips: List<MediaClip>,
    filmstripFrames: Map<Pair<com.apexstudio.editor.thumbnail.TimelineThumbnailSourceKey, Long>, Bitmap>,
    frameIntervalMs: Long,
    visibleWindowPx: Pair<Int, Int>,
    selectedClipId: String?,
    selectedClipIds: Set<String> = emptySet(),
    multiSelectMode: Boolean = false,
    onToggleSelectedClip: (String) -> Unit = {},
    msToDp: Float,
    isHidden: Boolean,
    isLocked: Boolean,
    onToggleVisibility: (Int) -> Unit = {},
    onToggleLock: (Int) -> Unit = {},
    onSelectClip: (String) -> Unit,
    onMoveClipOffset: (clipId: String, offsetMs: Long) -> Unit,
    onDeleteClip: (String) -> Unit,
    onSeekToKeyframe: (Long) -> Unit,
    onMoveKeyframe: (clipId: String, keyframeId: String, newTimeMs: Long) -> Unit,
    onToggleKeyframeAtPlayhead: (String) -> Unit,
    modifier: Modifier = Modifier,
    // Playhead provider + every clip edge in the project: drag-to-move
    // snaps the overlay's start/end to the nearest of these (200ms
    // window). The playhead is a PROVIDER (read at drag end only), not
    // a ticking Long — passing a Long recomposed this row on every
    // playhead tick just to recompute a remember nobody reads unless
    // a drag is in flight.
    playheadMsProvider: () -> Long = { 0L },
    snapEdges: List<Long> = emptyList(),
    magneticSnapping: Boolean = true,
    snapToBeat: Boolean = false,
    beatMarkersMs: List<Long> = emptyList(),
    // T2b (MV-5/MV-6/MV-11): live snap plumbing.
    markersMs: List<Long> = emptyList(),
    onSnapGuideChange: (Long?) -> Unit = {},
    onSnapTick: () -> Unit = {},
    onPickupHaptic: () -> Unit = {},
    onDragSessionStart: ((Float) -> Unit) -> Unit = {},
    onDragSessionEnd: () -> Unit = {},
    // Trim commit (called ONCE at drag end — the trim handles keep
    // local state during the drag so a trim never spams undo entries).
    onTrimClip: (clipId: String, startMs: Long, endMs: Long) -> Unit = { _, _, _ -> },
    // T2a (TR-3): trim drags seek the preview to the dragged edge's
    // PROJECT time through the caller's scrub pipeline, and toggle scrub
    // mode for the duration of the drag.
    onScrub: (Long) -> Unit = {},
    onScrubActiveChange: (Boolean) -> Unit = {},
    // T2a (TR-4): visible window (lane-local px) for bubble clamping.
    visibleWindowProvider: () -> Pair<Int, Int> = { 0 to 0 }
) {
    val visibleClips = clips
    val laneDensity = LocalDensity.current
    // T2a (TR-4): bubble hoisted to the lane root (Kilo re-review, PR
    // #373) — same LaneTrimBubble pattern as the text/sticker/audio
    // lanes, rendered outside the lane's column.
    var laneTrimBubble by remember { mutableStateOf<LaneTrimBubble?>(null) }
    // Y of the filmstrip's top within the lane: column padding (4).
    val bubbleTopYDp = 4 - 20
    Box(modifier = modifier) {
    Row(
        modifier = Modifier
            .align(Alignment.TopEnd)
            .padding(end = 4.dp, top = 2.dp)
            .zIndex(200f)
            .background(EditorPalette.ToolbarSurface.copy(alpha = 0.8f), RoundedCornerShape(6.dp))
            .padding(horizontal = 1.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(
            onClick = { onToggleVisibility(layerIndex) },
            modifier = Modifier.size(24.dp).testTag("timeline-layer-visibility-$layerIndex").semantics { role = Role.Checkbox }
        ) {
            Icon(
                if (isHidden) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                contentDescription = if (isHidden) "Show layer V${layerIndex + 1}" else "Hide layer V${layerIndex + 1}",
                tint = if (isHidden) EditorPalette.Warning else EditorPalette.TextPrimary,
                modifier = Modifier.size(14.dp)
            )
        }
        IconButton(
            onClick = { onToggleLock(layerIndex) },
            modifier = Modifier.size(24.dp).testTag("timeline-layer-lock-$layerIndex").semantics { role = Role.Checkbox }
        ) {
            Icon(
                if (isLocked) Icons.Default.Lock else Icons.Default.LockOpen,
                contentDescription = if (isLocked) "Unlock layer V${layerIndex + 1}" else "Lock layer V${layerIndex + 1}",
                tint = if (isLocked) EditorPalette.Warning else EditorPalette.TextPrimary,
                modifier = Modifier.size(14.dp)
            )
        }
    }
    // Readable filmstrip with a source name and keyframe strip. T4: no
    // in-lane header row and no identity chip — lane identity is conveyed
    // by row order plus the first clip's label (LN-1/LN-4).
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(EditorPalette.Timeline.textLane)
            .padding(vertical = 4.dp)
    ) {
        if (isHidden) {
            Text(
                "Layer OVL$layerIndex hidden",
                color = EditorPalette.TextTertiary,
                fontSize = 10.sp,
                modifier = Modifier.padding(start = 8.dp, top = 2.dp)
            )
            return@Column
        }

        // Filmstrip plus keyframe strip, sharing the lane rail geometry.
        if (visibleClips.isNotEmpty()) Box(modifier = Modifier.fillMaxWidth().height(OVERLAY_FILMSTRIP_HEIGHT_DP.dp)) {
            visibleClips.forEach { clip ->
                val isSelected = clip.id == selectedClipId
                val isMultiSelected = clip.id in selectedClipIds
                val clipLayerIndex = layerIndex
                val clipStartMs = clip.timelineOffsetMs
                val clipEndMs = clipStartMs + clip.effectiveDurationMs().coerceAtLeast(1L)
                val clipIsLocked = isLocked
                // T4 (MV-7): same-lane neighbour intervals for the
                // move/trim hard clamps (this row IS one lane now).
                val laneNeighbours = visibleClips.filter { it.id != clip.id }.map { other ->
                    val otherStart = other.timelineOffsetMs.coerceAtLeast(0L)
                    LaneInterval(otherStart, otherStart + other.effectiveDurationMs().coerceAtLeast(1L))
                }
                // Speed-ramped clips occupy their OUTPUT length.
                // T2a (TR-5): no >=500ms display coercion — rendered width
                // is the true duration above the 100ms trim floor.
                val clipDur = clip.effectiveDurationMs().coerceAtLeast(1L)
                // T4 (ZM-9): rendered width is the TRUE duration width
                // (56dp forced minimum deleted) so edges align to the
                // ruler at every zoom; the per-clip container below is
                // at least 48dp wide as an invisible touch target.
                val clipWidthDp = (clipDur * msToDp).dp
                val clipOffsetDp = (clip.timelineOffsetMs * msToDp).dp
                var dragDx by remember(clip.id) { mutableFloatStateOf(0f) }
                // T2b: the move drag's RAW finger accumulator — dragDx
                // (the rendered translation) is derived from it through
                // the snap resolver on every event, so the preview is
                // the SNAPPED position live, not at release.
                var dragRawDx by remember(clip.id) { mutableFloatStateOf(0f) }
                var moveSnappedOffsetMs by remember(clip.id) { mutableStateOf(clip.timelineOffsetMs) }
                val moveSnapTracker = remember(clip.id) { SnapHapticTracker() }
                val trimSnapTracker = remember(clip.id) { SnapHapticTracker() }
                // T2b (TR-11): trim-edge snap for this clip. Playhead
                // excluded (trim seeks move it onto the edge); project
                // bounds arrive via the root's edge list (it contains
                // t=0 and the project end as clip edges).
                // T2b Kilo fix: snap targets are a pure function of the
                // drag's static inputs — build them ONCE (remembered,
                // like the audio lane) instead of rebuilding the list on
                // every drag event.
                val overlayTrimSnapTargets = remember(
                    snapEdges, markersMs, beatMarkersMs, magneticSnapping,
                    snapToBeat, clip.timelineOffsetMs, clipDur
                ) {
                    when {
                        magneticSnapping -> buildSnapTargets(
                            edges = snapEdges.filter {
                                it != clip.timelineOffsetMs &&
                                    it != clip.timelineOffsetMs + clipDur
                            },
                            playheadMs = 0L,
                            markersMs = markersMs,
                            beatsMs = beatMarkersMs,
                            includeBeats = snapToBeat,
                            durationMs = 0L,
                            includePlayhead = false,
                            includeProjectBounds = false
                        )
                        snapToBeat -> buildSnapTargets(
                            edges = emptyList(),
                            playheadMs = 0L,
                            markersMs = emptyList(),
                            beatsMs = beatMarkersMs,
                            includeBeats = true,
                            durationMs = 0L,
                            includePlayhead = false,
                            includeProjectBounds = false
                        )
                        else -> emptyList()
                    }
                }
                // The trim pointerInput blocks are keyed without the
                // snap inputs, so they capture this fun stale — read the
                // targets through rememberUpdatedState (Kilo re-review
                // fix; same pattern as the move lane and audio lane).
                val latestOverlayTrimSnapTargets by rememberUpdatedState(overlayTrimSnapTargets)
                fun overlayTrimSnap(rawEdgeMs: Long): SnapResult? {
                    val targets = latestOverlayTrimSnapTargets
                    return if (targets.isEmpty()) null else {
                        resolveSnap(rawEdgeMs, targets, snapThresholdMsFromDp(msToDp))
                    }
                }
                // T2b Kilo fix: the MOVE drag's targets are likewise
                // built once per drag, not per pointer event. The
                // playhead is captured at drag start (move drags never
                // seek, and the audio lane already freezes its playhead
                // target the same way via dragPlayheadMs).
                var moveDragPlayheadMs by remember(clip.id) { mutableStateOf(0L) }
                val moveSnapTargets = remember(
                    snapEdges, markersMs, beatMarkersMs, magneticSnapping,
                    snapToBeat, clip.timelineOffsetMs, clipDur, moveDragPlayheadMs
                ) {
                    when {
                        magneticSnapping -> buildSnapTargets(
                            edges = snapEdges.filter {
                                it != clip.timelineOffsetMs &&
                                    it != clip.timelineOffsetMs + clipDur
                            },
                            playheadMs = moveDragPlayheadMs,
                            markersMs = markersMs,
                            beatsMs = beatMarkersMs,
                            includeBeats = snapToBeat,
                            durationMs = 0L,
                            includeProjectBounds = false
                        )
                        snapToBeat -> buildSnapTargets(
                            edges = emptyList(),
                            playheadMs = 0L,
                            markersMs = emptyList(),
                            beatsMs = beatMarkersMs,
                            includeBeats = true,
                            durationMs = 0L,
                            includePlayhead = false,
                            includeProjectBounds = false
                        )
                        else -> emptyList()
                    }
                }
                val latestMoveSnapTargets by rememberUpdatedState(moveSnapTargets)
                var isDragging by remember(clip.id) { mutableStateOf(false) }
                // Trim-handle drag state (pixels, local until commit).
                var trimStartDxPx by remember(clip.id) { mutableFloatStateOf(0f) }
                var trimEndDxPx by remember(clip.id) { mutableFloatStateOf(0f) }
                // Preserve the physical pointer delta separately from the rendered offset: the
                // preview is rounded through output milliseconds, so feeding it back into the
                // next event accumulates drift on speed-ramped clips.
                var trimStartRequestedDxPx by remember(clip.id) { mutableFloatStateOf(0f) }
                var trimEndRequestedDxPx by remember(clip.id) { mutableFloatStateOf(0f) }
                val trimScrubAction by rememberUpdatedState(onScrub)
                val trimScrubActiveAction by rememberUpdatedState(onScrubActiveChange)
                val density = LocalDensity.current
                // Snap targets are computed at drag END (the only place
                // they're read) from the live playhead — never
                // remembered during composition.
                // Live chip width while a trim handle is dragging.
                val liveChipWidthDp = clipWidthDp -
                    with(density) { trimStartDxPx.toDp() } +
                    with(density) { trimEndDxPx.toDp() }

                Box(
                    modifier = Modifier
                        .offset(x = clipOffsetDp)
                        // Round-2 (SEL-3): selected overlay draws
                        // above same-lane neighbours.
                        .zIndex(
                            when {
                                isDragging -> 100f
                                isSelected || isMultiSelected -> 2f
                                else -> 1f
                            }
                        )
                        // T4 (ZM-9): invisible hit area — at least
                        // 48dp wide even when the true rendered width
                        // is a sliver at low zoom.
                        .width(maxOf(clipWidthDp, 48.dp))
                        .height(OVERLAY_FILMSTRIP_HEIGHT_DP.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .offset {
                                IntOffset(trimStartDxPx.roundToInt(), 0)
                            }
                            .width(liveChipWidthDp.coerceAtLeast(2.dp))
                            .height(OVERLAY_CLIP_HEIGHT_DP.dp)
                            .testTag("timeline-overlay-clip-${clip.id}")
                            .graphicsLayer {
                                translationX = dragDx
                                // T2a (SEL-9/MV-1): unified long-press pickup
                                // lift visual — overlays lift like main clips.
                                if (isDragging) {
                                    scaleX = 1.05f
                                    scaleY = 1.05f
                                    shadowElevation = 16f
                                    alpha = 0.92f
                                }
                            }
                            .clip(RoundedCornerShape(7.dp))
                            .background(
                                if (isMultiSelected) Color(0xFF28231B)
                                else if (isSelected) Color(0xFF124554)
                                else if (isDragging) Color(0xFF145363)
                                else Color(0xFF0D2A3A)
                            )
                            // Round-2 (SEL-2): white selection border,
                            // matching the main track; no chip/accent.
                            .border(
                                width = if (isSelected || isMultiSelected || isDragging) 2.5.dp else 1.dp,
                                color = if (isMultiSelected) EditorPalette.NeonAmber
                                else if (isSelected) Color.White
                                else if (isDragging) EditorPalette.NeonCyan
                                else EditorPalette.NeonCyan.copy(alpha = 0.5f),
                                shape = RoundedCornerShape(7.dp)
                            )
                            .pointerInput(clip, clipIsLocked, msToDp, density.density) {
                                if (!clipIsLocked) {
                                    // T2b (MV-5): LIVE move snapping. One
                                    // shared application path for finger
                                    // events and edge auto-scroll steps:
                                    // resolve the raw offset through the
                                    // snap resolver and render the
                                    // SNAPPED position on every event.
                                    fun applyMoveDrag() {
                                        val deltaMs = (dragRawDx / (msToDp * density.density)).toLong()
                                        val rawOffset =
                                            (clip.timelineOffsetMs + deltaMs).coerceAtLeast(0L)
                                        val snapTargets = latestMoveSnapTargets
                                        val moveResult = if (snapTargets.isEmpty()) null else {
                                            resolveMoveSnap(
                                                rawOffset, clipDur, snapTargets,
                                                snapThresholdMsFromDp(msToDp)
                                            )
                                        }
                                        onSnapGuideChange(moveResult?.target?.timeMs)
                                        if (moveSnapTracker.onMoveSnapResult(moveResult)) {
                                            onSnapTick()
                                        }
                                        val snappedOffset = moveResult?.snappedStartMs ?: rawOffset
                                        // T4 (MV-7): hard clamp AFTER
                                        // snapping — the clip stops at
                                        // same-lane neighbour edges and
                                        // never passes through them.
                                        val resolvedOffset = clampOverlayMove(
                                            snappedOffset, clip.timelineOffsetMs, clipDur, laneNeighbours
                                        )
                                        moveSnappedOffsetMs = resolvedOffset
                                        dragDx =
                                            (resolvedOffset - clip.timelineOffsetMs) *
                                                msToDp * density.density
                                    }
                                    // Let ordinary horizontal swipes pan the
                                    // timeline; moving an overlay is an explicit
                                    // long-press drag so the two gestures do not
                                    // compete for the same pointer stream.
                                    detectDragGesturesAfterLongPress(
                                        onDragStart = {
                                            isDragging = true
                                            dragRawDx = 0f
                                            moveSnappedOffsetMs = clip.timelineOffsetMs
                                            moveDragPlayheadMs = playheadMsProvider()
                                            moveSnapTracker.reset()
                                            onPickupHaptic()
                                            onDragSessionStart { step ->
                                                dragRawDx = dragOffsetAfterAutoScroll(dragRawDx, step)
                                                applyMoveDrag()
                                            }
                                        },
                                        onDrag = { change, dragAmount ->
                                            change.consume()
                                            dragRawDx += dragAmount.x
                                            applyMoveDrag()
                                        },
                                        onDragEnd = {
                                            onDragSessionEnd()
                                            moveSnapTracker.reset()
                                            dragDx = 0f
                                            dragRawDx = 0f
                                            isDragging = false
                                            if (moveSnappedOffsetMs != clip.timelineOffsetMs) {
                                                onMoveClipOffset(clip.id, moveSnappedOffsetMs)
                                            }
                                        },
                                        onDragCancel = {
                                            onDragSessionEnd()
                                            moveSnapTracker.reset()
                                            dragDx = 0f
                                            dragRawDx = 0f
                                            isDragging = false
                                        }
                                    )
                                }
                            }
                            .clickable { if (multiSelectMode) onToggleSelectedClip(clip.id) else onSelectClip(clip.id) }
                            .semantics {
                                contentDescription = "V${clipLayerIndex + 1} overlay"
                                selected = isSelected || isMultiSelected
                            }
                    ) {
                        // Filmstrip thumbnails inside the PiP block:
                        // dp-interval cells, culled to the visible
                        // window. Clip width is ALWAYS duration x
                        // pxPerSecond; cells never size the clip.
                        FilmstripCells(
                            sourceKey = com.apexstudio.editor.thumbnail.TimelineThumbnailSourceKey.from(clip),
                            clipStartMs = clip.timelineOffsetMs,
                            clipDurMs = clipDur,
                            msToDp = msToDp,
                            frameIntervalMs = frameIntervalMs,
                            visibleWindowPx = visibleWindowPx,
                            filmstripFrames = filmstripFrames,
                            placeholderIconSize = 10.dp,
                            modifier = Modifier.fillMaxSize()
                        )
                        Box(Modifier.fillMaxSize().background(Color(0xFF00C7D9).copy(alpha = 0.16f)))
                        Text(
                            // Lane identity first (Prince, 17 Dec 2026:
                            // "main clip neeche, overlay upar kiyun?" —
                            // CapCut stack: overlay lane sits above the
                            // main lane because it composites above it
                            // on the video; label says so plainly).
                            "Overlay · V${clipLayerIndex + 1} · ${clip.name}",
                            color = Color.White,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.align(Alignment.BottomStart).padding(start = 13.dp, bottom = 2.dp)
                                .background(Color(0xBB111B28), RoundedCornerShape(3.dp)).padding(horizontal = 3.dp))
                        if (clip.speedPoints.size >= 2) {
                            Box(
                                modifier = Modifier.align(Alignment.TopStart).padding(2.dp)
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(Color(0xFFFFD166).copy(alpha = 0.95f))
                                    .padding(horizontal = 4.dp, vertical = 1.dp)
                            ) {
                                Text("Graphs", color = Color.Black, fontSize = 8.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                            }
                        }
                        if (clipIsLocked) {
                            Icon(
                                Icons.Default.Lock,
                                contentDescription = "Locked",
                                tint = Color(0xFFFBBF24),
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(2.dp)
                                    .size(10.dp)
                            )
                        }
                        // Trim handles (both edges): drag to trim, commit
                        // once at drag end. Children win the gesture over
                        // the chip's move-drag (they consume the drag).
                        // Minimum trimmed span is 100ms (matches
                        // trimClip's own enforcement).
                        // T2a (TR-1): overlay trim strips are gated on
                        // selection like the main track — they used to show
                        // on every clip at all times.
                        if (!clipIsLocked && isSelected && !multiSelectMode) {
                            // Left edge → trimStartMs.
                            Box(
                                modifier = Modifier
                                    .align(Alignment.CenterStart)
                                    .width(20.dp)
                                    .fillMaxHeight()
                                    .background(Color.White.copy(alpha = 0.12f))
                                    .testTag("timeline-overlay-trim-start-${clip.id}")
                                    .pointerInput(clip, msToDp, density.density) {
                                        // T2b: shared application path for
                                        // finger events and auto-scroll
                                        // steps (identical math both ways).
                                        fun applyStartTrim() {
                                            var newStart = timelineTrimStartForOutputDeltaMs(
                                                clip,
                                                sourceTrimDeltaToMs(trimStartRequestedDxPx, msToDp, density.density)
                                            )
                                            // Keep the live chip edge under the pointer using the
                                            // actual output-duration change after curve renormalization.
                                            var newDurationMs = clip.copy(trimStartMs = newStart).effectiveDurationMs()
                                            var outputShiftMs = clip.effectiveDurationMs() - newDurationMs
                                            // T2b (TR-11): live snap of the
                                            // start edge's project time.
                                            val snapResult = overlayTrimSnap(
                                                clip.timelineOffsetMs + outputShiftMs
                                            )
                                            onSnapGuideChange(snapResult?.snappedMs)
                                            if (trimSnapTracker.onSnapResult(snapResult)) {
                                                onSnapTick()
                                            }
                                            if (snapResult != null) {
                                                newStart = timelineTrimStartForOutputDeltaMs(
                                                    clip,
                                                    snapResult.snappedMs - clip.timelineOffsetMs
                                                )
                                                newDurationMs = clip.copy(trimStartMs = newStart).effectiveDurationMs()
                                                outputShiftMs = clip.effectiveDurationMs() - newDurationMs
                                            }
                                            // T4 (MV-7): hard clamp — the start
                                            // edge stops at the previous
                                            // same-lane neighbour's end.
                                            val clampedStartEdge = clampOverlayTrimEdge(
                                                clip.timelineOffsetMs + outputShiftMs, true,
                                                clip.timelineOffsetMs, clipEndMs, laneNeighbours
                                            )
                                            if (clampedStartEdge != clip.timelineOffsetMs + outputShiftMs) {
                                                newStart = timelineTrimStartForOutputDeltaMs(
                                                    clip, clampedStartEdge - clip.timelineOffsetMs
                                                )
                                                newDurationMs = clip.copy(trimStartMs = newStart).effectiveDurationMs()
                                                outputShiftMs = clip.effectiveDurationMs() - newDurationMs
                                            }
                                            trimStartDxPx = sourceTrimDeltaToPx(outputShiftMs, msToDp, density.density)
                                            // T2a (TR-3): seek the preview to the dragged
                                            // edge's PROJECT time (head trim shifts the
                                            // clip's project start by the output shift).
                                            trimScrubAction(clip.timelineOffsetMs + outputShiftMs)
                                            laneTrimBubble = LaneTrimBubble(
                                                newDurationMs,
                                                newDurationMs - clip.effectiveDurationMs(),
                                                true,
                                                clip.timelineOffsetMs + outputShiftMs,
                                                bubbleTopYDp
                                            )
                                        }
                                        detectDragGestures(
                                            onDragStart = {
                                                trimScrubActiveAction(true)
                                                trimSnapTracker.reset()
                                                onDragSessionStart { step ->
                                                    trimStartRequestedDxPx =
                                                        dragOffsetAfterAutoScroll(trimStartRequestedDxPx, step)
                                                    applyStartTrim()
                                                }
                                            },
                                            onDrag = { change, dragAmount ->
                                                change.consume()
                                                trimStartRequestedDxPx += dragAmount.x
                                                applyStartTrim()
                                            },
                                            onDragEnd = {
                                                // T2b: commit the SNAPPED
                                                // value (the preview was
                                                // snapped live during drag).
                                                val rawNewStart = timelineTrimStartForOutputDeltaMs(
                                                    clip,
                                                    sourceTrimDeltaToMs(trimStartRequestedDxPx, msToDp, density.density)
                                                )
                                                val rawStartShiftMs = clip.effectiveDurationMs() -
                                                    clip.copy(trimStartMs = rawNewStart).effectiveDurationMs()
                                                val startSnap = overlayTrimSnap(
                                                    clip.timelineOffsetMs + rawStartShiftMs
                                                )
                                                var newStart = if (startSnap != null) {
                                                    timelineTrimStartForOutputDeltaMs(
                                                        clip,
                                                        startSnap.snappedMs - clip.timelineOffsetMs
                                                    )
                                                } else {
                                                    rawNewStart
                                                }
                                                // T4 (MV-7): commit obeys the
                                                // same hard clamp as the preview.
                                                val rawStartEdge = clip.timelineOffsetMs +
                                                    (clip.effectiveDurationMs() -
                                                        clip.copy(trimStartMs = newStart).effectiveDurationMs())
                                                val clampedCommitStart = clampOverlayTrimEdge(
                                                    rawStartEdge, true,
                                                    clip.timelineOffsetMs, clipEndMs, laneNeighbours
                                                )
                                                if (clampedCommitStart != rawStartEdge) {
                                                    newStart = timelineTrimStartForOutputDeltaMs(
                                                        clip, clampedCommitStart - clip.timelineOffsetMs
                                                    )
                                                }
                                                val outputShiftMs = clip.effectiveDurationMs() -
                                                    clip.copy(trimStartMs = newStart).effectiveDurationMs()
                                                // Final seek to the edge, then exit scrub mode.
                                                trimScrubAction(clip.timelineOffsetMs + outputShiftMs)
                                                trimScrubActiveAction(false)
                                                onDragSessionEnd()
                                                trimSnapTracker.reset()
                                                laneTrimBubble = null
                                                trimStartRequestedDxPx = 0f
                                                trimStartDxPx = 0f
                                                if (newStart != clip.trimStartMs) {
                                                    onTrimClip(clip.id, newStart, clip.trimEndMs)
                                                }
                                            },
                                            onDragCancel = {
                                                trimScrubActiveAction(false)
                                                onDragSessionEnd()
                                                trimSnapTracker.reset()
                                                laneTrimBubble = null
                                                trimStartRequestedDxPx = 0f
                                                trimStartDxPx = 0f
                                            }
                                        )
                                    }
                            )
                            // Right edge → trimEndMs.
                            Box(
                                modifier = Modifier
                                    .align(Alignment.CenterEnd)
                                    .width(20.dp)
                                    .fillMaxHeight()
                                    .background(Color.White.copy(alpha = 0.12f))
                                    .testTag("timeline-overlay-trim-end-${clip.id}")
                                    .pointerInput(clip, msToDp, density.density) {
                                        // T2b: shared application path for
                                        // finger events and auto-scroll
                                        // steps (identical math both ways).
                                        fun applyEndTrim() {
                                            var newEnd = timelineTrimEndForOutputDeltaMs(
                                                clip,
                                                sourceTrimDeltaToMs(trimEndRequestedDxPx, msToDp, density.density)
                                            )
                                            var newDurationMs = clip.copy(trimEndMs = newEnd).effectiveDurationMs()
                                            // T2b (TR-11): live snap of the
                                            // end edge's project time.
                                            val snapResult = overlayTrimSnap(
                                                clip.timelineOffsetMs + newDurationMs
                                            )
                                            onSnapGuideChange(snapResult?.snappedMs)
                                            if (trimSnapTracker.onSnapResult(snapResult)) {
                                                onSnapTick()
                                            }
                                            if (snapResult != null) {
                                                newEnd = timelineTrimEndForOutputDeltaMs(
                                                    clip,
                                                    (snapResult.snappedMs - clip.timelineOffsetMs) -
                                                        clip.effectiveDurationMs()
                                                )
                                                newDurationMs = clip.copy(trimEndMs = newEnd).effectiveDurationMs()
                                            }
                                            // T4 (MV-7): hard clamp — the end
                                            // edge stops at the next same-lane
                                            // neighbour's start.
                                            val clampedEndEdge = clampOverlayTrimEdge(
                                                clip.timelineOffsetMs + newDurationMs, false,
                                                clip.timelineOffsetMs, clipEndMs, laneNeighbours
                                            )
                                            if (clampedEndEdge != clip.timelineOffsetMs + newDurationMs) {
                                                newEnd = timelineTrimEndForOutputDeltaMs(
                                                    clip,
                                                    (clampedEndEdge - clip.timelineOffsetMs) -
                                                        clip.effectiveDurationMs()
                                                )
                                                newDurationMs = clip.copy(trimEndMs = newEnd).effectiveDurationMs()
                                            }
                                            val outputShiftMs = newDurationMs - clip.effectiveDurationMs()
                                            trimEndDxPx = sourceTrimDeltaToPx(outputShiftMs, msToDp, density.density)
                                            // T2a (TR-3): end edge's project time =
                                            // clip project start + new output duration.
                                            trimScrubAction(clip.timelineOffsetMs + newDurationMs)
                                            laneTrimBubble = LaneTrimBubble(
                                                newDurationMs,
                                                newDurationMs - clip.effectiveDurationMs(),
                                                false,
                                                clip.timelineOffsetMs + newDurationMs,
                                                bubbleTopYDp
                                            )
                                        }
                                        detectDragGestures(
                                            onDragStart = {
                                                trimScrubActiveAction(true)
                                                trimSnapTracker.reset()
                                                onDragSessionStart { step ->
                                                    trimEndRequestedDxPx =
                                                        dragOffsetAfterAutoScroll(trimEndRequestedDxPx, step)
                                                    applyEndTrim()
                                                }
                                            },
                                            onDrag = { change, dragAmount ->
                                                change.consume()
                                                trimEndRequestedDxPx += dragAmount.x
                                                applyEndTrim()
                                            },
                                            onDragEnd = {
                                                // T2b: commit the SNAPPED
                                                // value (the preview was
                                                // snapped live during drag).
                                                val rawNewEnd = timelineTrimEndForOutputDeltaMs(
                                                    clip,
                                                    sourceTrimDeltaToMs(trimEndRequestedDxPx, msToDp, density.density)
                                                )
                                                val endSnap = overlayTrimSnap(
                                                    clip.timelineOffsetMs +
                                                        clip.copy(trimEndMs = rawNewEnd).effectiveDurationMs()
                                                )
                                                var newEnd = if (endSnap != null) {
                                                    timelineTrimEndForOutputDeltaMs(
                                                        clip,
                                                        (endSnap.snappedMs - clip.timelineOffsetMs) -
                                                            clip.effectiveDurationMs()
                                                    )
                                                } else {
                                                    rawNewEnd
                                                }
                                                // T4 (MV-7): commit obeys the
                                                // same hard clamp as the preview.
                                                val rawEndEdge = clip.timelineOffsetMs +
                                                    clip.copy(trimEndMs = newEnd).effectiveDurationMs()
                                                val clampedCommitEnd = clampOverlayTrimEdge(
                                                    rawEndEdge, false,
                                                    clip.timelineOffsetMs, clipEndMs, laneNeighbours
                                                )
                                                if (clampedCommitEnd != rawEndEdge) {
                                                    newEnd = timelineTrimEndForOutputDeltaMs(
                                                        clip,
                                                        (clampedCommitEnd - clip.timelineOffsetMs) -
                                                            clip.effectiveDurationMs()
                                                    )
                                                }
                                                val newDurationMs = clip.copy(trimEndMs = newEnd).effectiveDurationMs()
                                                trimScrubAction(clip.timelineOffsetMs + newDurationMs)
                                                trimScrubActiveAction(false)
                                                onDragSessionEnd()
                                                trimSnapTracker.reset()
                                                laneTrimBubble = null
                                                trimEndRequestedDxPx = 0f
                                                trimEndDxPx = 0f
                                                if (newEnd != clip.trimEndMs) {
                                                    onTrimClip(clip.id, clip.trimStartMs, newEnd)
                                                }
                                            },
                                            onDragCancel = {
                                                trimScrubActiveAction(false)
                                                onDragSessionEnd()
                                                trimSnapTracker.reset()
                                                laneTrimBubble = null
                                                trimEndRequestedDxPx = 0f
                                                trimEndDxPx = 0f
                                            }
                                        )
                                    }
                            )
                        }
                    }

                    // Keyframe diamond strip for this layer clip.
                    KeyframeDiamondStrip(
                        keyframes = clip.keyframes.keyframes,
                        spanStartMs = clip.timelineOffsetMs,
                        spanDurationMs = clipDur,
                        stripWidthDp = clipWidthDp,
                        msToDp = msToDp,
                        onSeekToKeyframe = onSeekToKeyframe,
                        onMoveKeyframe = { id, time -> onMoveKeyframe(clip.id, id, time) },
                        accentColor = EditorPalette.NeonCyan,
                        showLaneBackground = false,
                        markerTagPrefix = "overlay-${clip.id}",
                        snapCandidates = (snapEdges + clip.keyframes.keyframes.map(Keyframe::timeMs) +
                            if (snapToBeat) beatMarkersMs else emptyList()).toSet(),
                        snappingEnabled = magneticSnapping || snapToBeat,
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("timeline-keyframe-layer-overlay-${clip.id}")
                    )
                }
            }
            // Round-2: NO per-lane "+" (Prince, 10 Dec 2026).
            // Overlay adding lives in the bottom-bar Overlay tool
            // (Add Image / Add Video) and the main-track add tiles'
            // menu — CapCut has no lane-end add buttons (LN-8).
        }
    }
    // T2a (TR-4): duration bubble above the dragged edge, at lane level.
    laneTrimBubble?.let { bubble ->
        TrimDurationBubble(
            durationMs = bubble.durationMs,
            deltaMs = bubble.deltaMs,
            anchorLeft = trimBubbleAnchorLeft(
                bubble.edgeMs * msToDp * laneDensity.density,
                visibleWindowProvider(),
                isStartEdge = bubble.isStartEdge
            ),
            modifier = Modifier
                .offset(x = (bubble.edgeMs * msToDp).dp, y = bubble.topYDp.dp)
                .zIndex(50f)
        )
    }
    }
}
/**
 * Text overlays lane — rendered ONLY when text exists (the caller
 * gates on it): every text element appears here as a tappable layer
 * segment positioned by startMs, each with its own keyframe diamond
 * strip. Tapping selects the overlay (white border) and arms the text
 * quick actions below the timeline.
 */
internal data class MappedTimelineTextLayer(
    val overlay: TextOverlay,
    val ownerClipId: String?,
    val startMs: Long,
    val endMs: Long
)

internal fun mapProjectTextLayers(
    clips: List<MediaClip>,
    overlays: List<TextOverlay>,
    ownerByOverlayId: Map<String, String>
): List<MappedTimelineTextLayer> {
    // IDs in older projects are not necessarily globally unique. Resolve the
    // actual source-list owner, and coalesce only explicitly linked segments.
    val owners = java.util.IdentityHashMap<TextOverlay, java.util.ArrayDeque<String>>()
    clips.forEach { clip -> clip.textOverlays.forEach { overlay ->
        owners.getOrPut(overlay) { java.util.ArrayDeque() }.addLast(clip.id)
    } }
    val seenGroups = mutableSetOf<String>()
    return overlays.mapNotNull { overlay ->
        val owner = owners[overlay]?.pollFirst() ?: ownerByOverlayId[overlay.id]
        val group = overlay.projectTextLayerId
        if (group != null && !seenGroups.add(group)) return@mapNotNull null
        val range = ProjectTextOverlayTimeline.range(clips, overlay.id, owner)
        val start = range?.startMs ?: overlay.startMs.coerceAtLeast(0L)
        val end = range?.endMs ?: overlay.endMs
        MappedTimelineTextLayer(overlay.copy(startMs = start, endMs = end), owner, start, end)
    }
}

@Composable
private fun TimelineTextLane(
    textLayers: List<MappedTimelineTextLayer>,
    rowIndices: List<Int>,
    msToDp: Float,
    timelineDurationMs: Long,
    selectedTextOverlayId: String? = null,
    onSelectTextOverlay: (clipId: String, overlayId: String) -> Unit = { _, _ -> },
    onSeekToKeyframe: (Long) -> Unit = {},
    onMoveTextKeyframe: (clipId: String, overlayId: String, keyframeId: String, newTimeMs: Long) -> Unit = { _, _, _, _ -> },
    onToggleTextKeyframeAtPlayhead: (clipId: String, overlayId: String) -> Unit = { _, _ -> },
    onMoveTextMaskKeyframe: (clipId: String, overlayId: String, keyframeId: String, newTimeMs: Long) -> Unit = { _, _, _, _ -> },
    onToggleTextMaskKeyframeAtPlayhead: (clipId: String, overlayId: String) -> Unit = { _, _ -> },
    onSetTextOverlayRange: ((clipId: String, overlayId: String, startMs: Long, endMs: Long) -> Unit)? = null,
    onReorderTextOverlay: (clipId: String, overlayId: String, direction: Int) -> Unit = { _, _, _ -> },
    onDragSelectTextOverlay: (clipId: String, overlayId: String) -> Unit = onSelectTextOverlay,
    // T2a (TR-3): range-handle drags seek the preview to the dragged edge.
    onScrub: (Long) -> Unit = {},
    onScrubActiveChange: (Boolean) -> Unit = {},
    // T2a (TR-4): visible window (lane-local px) for bubble clamping.
    visibleWindowProvider: () -> Pair<Int, Int> = { 0 to 0 },
    // T2b (TR-11/MV-5/MV-11): live snap + auto-scroll plumbing.
    snapEdges: List<Long> = emptyList(),
    markersMs: List<Long> = emptyList(),
    magneticSnapping: Boolean = true,
    snapToBeat: Boolean = false,
    beatMarkersMs: List<Long> = emptyList(),
    timelineDurationSnapMs: Long = 0L,
    onSnapGuideChange: (Long?) -> Unit = {},
    onSnapTick: () -> Unit = {},
    onDragSessionStart: ((Float) -> Unit) -> Unit = {},
    onDragSessionEnd: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current.density
    // T2a (TR-4): bubble hoisted to the lane root — the lane's content
    // box clips its bounds, which would cut a bubble rendered inside a
    // segment (Kilo review, PR #373).
    var laneTrimBubble by remember { mutableStateOf<LaneTrimBubble?>(null) }
    Box(modifier = modifier.fillMaxWidth()) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(4.dp))
            .background(EditorPalette.Timeline.textLane)
            // Overlapping segments occupy separate slim subrows.
    ) {
        textLayers.forEachIndexed { itemIndex, layer ->
            val textOverlay = layer.overlay
            val ownerClipId = layer.ownerClipId
            val timelineEndMs = timelineDurationMs.coerceAtLeast(1L)
            val baseStartMs = layer.startMs.coerceIn(0L, timelineEndMs - 1L)
            val baseEndMs = (if (layer.endMs == Long.MAX_VALUE) baseStartMs + 3000L else layer.endMs)
                .coerceIn(baseStartMs + 1L, timelineEndMs)
            var previewStartMs by remember(textOverlay.id, baseStartMs, baseEndMs) { mutableStateOf(baseStartMs) }
            var previewEndMs by remember(textOverlay.id, baseStartMs, baseEndMs) { mutableStateOf(baseEndMs) }
            var dragBaseStartMs by remember(textOverlay.id) { mutableStateOf(baseStartMs) }
            var dragBaseEndMs by remember(textOverlay.id) { mutableStateOf(baseEndMs) }
            var dragAccumulatedPx by remember(textOverlay.id) { mutableFloatStateOf(0f) }
            val trimScrubAction by rememberUpdatedState(onScrub)
            val trimScrubActiveAction by rememberUpdatedState(onScrubActiveChange)
            // T2b (TR-11): range-edge snap for this text layer (playhead
            // excluded — range drags seek it onto the edge each event).
            val textSnapTracker = remember(textOverlay.id) { SnapHapticTracker() }
            // T2b Kilo fix: build the target list once (remembered),
            // not on every drag event.
            val textSnapTargets = remember(
                snapEdges, baseStartMs, baseEndMs, markersMs, beatMarkersMs,
                magneticSnapping, snapToBeat, timelineDurationSnapMs
            ) {
                when {
                    magneticSnapping -> buildSnapTargets(
                        edges = snapEdges.filter { it != baseStartMs && it != baseEndMs },
                        playheadMs = 0L,
                        markersMs = markersMs,
                        beatsMs = beatMarkersMs,
                        includeBeats = snapToBeat,
                        durationMs = timelineDurationSnapMs,
                        includePlayhead = false
                    )
                    snapToBeat -> buildSnapTargets(
                        edges = emptyList(),
                        playheadMs = 0L,
                        markersMs = emptyList(),
                        beatsMs = beatMarkersMs,
                        includeBeats = true,
                        durationMs = 0L,
                        includePlayhead = false,
                        includeProjectBounds = false
                    )
                    else -> emptyList()
                }
            }
            // Read through rememberUpdatedState: the range
            // pointerInput blocks are keyed without the snap inputs
            // and would otherwise capture this fun stale (Kilo fix).
            val latestTextSnapTargets by rememberUpdatedState(textSnapTargets)
            fun textRangeSnap(rawEdgeMs: Long): SnapResult? {
                val targets = latestTextSnapTargets
                return if (targets.isEmpty()) null else {
                    resolveSnap(rawEdgeMs, targets, snapThresholdMsFromDp(msToDp))
                }
            }
            val ovStartMs = previewStartMs.coerceIn(0L, timelineEndMs - 1L)
            val ovEndMs = previewEndMs.coerceIn(ovStartMs + 1L, timelineEndMs)
            val ovDur = (ovEndMs - ovStartMs).coerceAtLeast(1L)
            val ovWidthDp = (ovDur * msToDp).dp
            val ovOffsetDp = (ovStartMs * msToDp).dp

            val isSelected = textOverlay.id == selectedTextOverlayId
            val animationLabel = textLayerAnimationLabel(
                textOverlay.animationType, textOverlay.outroAnimationType
            )
            // Body-drag move state (CapCut: drag the segment in time;
            // edge handles trim). Separate from the trim accumulators.
            var bodyDragAccumPx by remember(textOverlay.id) { mutableFloatStateOf(0f) }
            // Vertical drag = layer reorder (Prince, 14 Dec 2026):
            // upar drag bring forward, neeche send backward.
            var bodyDragAccumYPx by remember(textOverlay.id) { mutableFloatStateOf(0f) }
            var bodyDragOffsetYPx by remember(textOverlay.id) { mutableFloatStateOf(0f) }
            var netReorderSwaps by remember(textOverlay.id) { mutableStateOf(0) }
            var bodyBaseStartMs by remember(textOverlay.id) { mutableStateOf(baseStartMs) }
            var bodyBaseEndMs by remember(textOverlay.id) { mutableStateOf(baseEndMs) }
            Box(
                modifier = Modifier
                    .offset(x = ovOffsetDp)
                    .offset(y = ((rowIndices.getOrElse(itemIndex) { 0 }) * TEXT_LANE_ROW_HEIGHT_DP).dp)
                    .offset(y = with(androidx.compose.ui.platform.LocalDensity.current) { bodyDragOffsetYPx.toDp() })
                    .width(ovWidthDp)
                    // Leave clearance for the rotated mask diamond at the row edge.
                    .height(TEXT_LANE_ROW_HEIGHT_DP.dp)
                    .testTag("timeline-keyframe-layer-text-${textOverlay.id}")
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .width(ovWidthDp)
                        .height(32.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .background(Brush.horizontalGradient(listOf(EditorPalette.Timeline.chip, EditorPalette.Timeline.chipSecondary)))
                        .border(
                            width = if (isSelected) 1.5.dp else 1.dp,
                            color = if (isSelected) EditorPalette.Timeline.chipText else EditorPalette.Timeline.chipText.copy(alpha = 0.85f),
                            shape = RoundedCornerShape(7.dp)
                        )
                        .pointerInput(textOverlay.id, ovWidthDp, density) {
                            // Prince (16 Dec 2026): beech mein tap = edit
                            // khule (barqarar), lekin left/right edge
                            // (20dp handle zone) par touch edit NA khole —
                            // wahan se duration extend/shrink hota hai.
                            detectTapGestures { offset ->
                                val edgePx = 20.dp.toPx()
                                val widthPx = ovWidthDp.toPx()
                                val inEdgeZone = offset.x <= edgePx ||
                                    offset.x >= widthPx - edgePx
                                if (!inEdgeZone && ownerClipId != null) {
                                    onSelectTextOverlay(ownerClipId, textOverlay.id)
                                    // Prince (11 Dec 2026): tapping the
                                    // item jumps the playhead/preview to
                                    // where the title sits, so its place
                                    // in the video is never a guess.
                                    onSeekToKeyframe(ovStartMs)
                                }
                            }
                        }
                        .then(
                            if (ownerClipId != null && onSetTextOverlayRange != null) {
                                Modifier.pointerInput(
                                    // Range in keys: a repeat drag must
                                    // base itself on the CURRENT range,
                                    // not the first-launch capture (Kilo).
                                    textOverlay.id, msToDp, density, timelineEndMs,
                                    baseStartMs, baseEndMs
                                ) {
                                    // CapCut segment move: drag the body
                                    // in time, duration preserved, start
                                    // edge snaps like the trim handles.
                                    fun applyBodyDrag() {
                                        val deltaMs = sourceTrimDeltaToMs(
                                            bodyDragAccumPx, msToDp, density
                                        )
                                        val spanMs = bodyBaseEndMs - bodyBaseStartMs
                                        var newStart = (bodyBaseStartMs + deltaMs)
                                            .coerceIn(0L, (timelineEndMs - spanMs).coerceAtLeast(0L))
                                        val snapResult = textRangeSnap(newStart)
                                        onSnapGuideChange(snapResult?.snappedMs)
                                        if (textSnapTracker.onSnapResult(snapResult)) {
                                            onSnapTick()
                                        }
                                        if (snapResult != null) {
                                            newStart = snapResult.snappedMs
                                                .coerceIn(0L, (timelineEndMs - spanMs).coerceAtLeast(0L))
                                        }
                                        previewStartMs = newStart
                                        previewEndMs = newStart + spanMs
                                    }
                                    detectDragGestures(
                                        onDragStart = {
                                            bodyDragAccumPx = 0f
                                            bodyDragAccumYPx = 0f
                                            bodyDragOffsetYPx = 0f
                                            netReorderSwaps = 0
                                            bodyBaseStartMs = ovStartMs
                                            bodyBaseEndMs = ovEndMs
                                            textSnapTracker.reset()
                                            // Drag start = select only;
                                            // tap-to-edit panel tap par
                                            // khulta hai, drag par nahi.
                                            onDragSelectTextOverlay(ownerClipId, textOverlay.id)
                                            onDragSessionStart { step ->
                                                bodyDragAccumPx =
                                                    dragOffsetAfterAutoScroll(bodyDragAccumPx, step)
                                                applyBodyDrag()
                                            }
                                        },
                                        onDrag = { change, dragAmount ->
                                            change.consume()
                                            bodyDragAccumPx += dragAmount.x
                                            bodyDragAccumYPx += dragAmount.y
                                            bodyDragOffsetYPx = bodyDragAccumYPx
                                            // One row crossed = one
                                            // stacking swap. Up =
                                            // forward, down = backward.
                                            val rowPx = TEXT_LANE_ROW_HEIGHT_DP * density
                                            while (bodyDragAccumYPx <= -rowPx) {
                                                onReorderTextOverlay(ownerClipId, textOverlay.id, +1)
                                                netReorderSwaps += 1
                                                bodyDragAccumYPx += rowPx
                                            }
                                            while (bodyDragAccumYPx >= rowPx) {
                                                onReorderTextOverlay(ownerClipId, textOverlay.id, -1)
                                                netReorderSwaps -= 1
                                                bodyDragAccumYPx -= rowPx
                                            }
                                            bodyDragOffsetYPx = bodyDragAccumYPx
                                            applyBodyDrag()
                                        },
                                        onDragEnd = {
                                            onDragSessionEnd()
                                            textSnapTracker.reset()
                                            bodyDragAccumPx = 0f
                                            bodyDragAccumYPx = 0f
                                            bodyDragOffsetYPx = 0f
                                            // Direction 0 = reorder commit
                                            // (ek hi save, sirf jab reorder
                                            // asal mein hua ho).
                                            if (netReorderSwaps != 0) {
                                                onReorderTextOverlay(ownerClipId, textOverlay.id, 0)
                                            }
                                            netReorderSwaps = 0
                                            if (previewStartMs != baseStartMs ||
                                                previewEndMs != baseEndMs
                                            ) {
                                                onSetTextOverlayRange(
                                                    ownerClipId, textOverlay.id,
                                                    previewStartMs, previewEndMs
                                                )
                                            }
                                        },
                                        onDragCancel = {
                                            onDragSessionEnd()
                                            textSnapTracker.reset()
                                            bodyDragAccumPx = 0f
                                            bodyDragAccumYPx = 0f
                                            bodyDragOffsetYPx = 0f
                                            // Cancel (direction 2): VM
                                            // purani order wapas kar deta hai.
                                            if (netReorderSwaps != 0) {
                                                onReorderTextOverlay(ownerClipId, textOverlay.id, 2)
                                            }
                                            netReorderSwaps = 0
                                            previewStartMs = baseStartMs
                                            previewEndMs = baseEndMs
                                        }
                                    )
                                }
                            } else Modifier
                        )
                        // mergeDescendants: segment apna alag semantics
                        // node rahe, lane ke merge mein ghul kar bounds
                        // poori lane jitne na ho jayein.
                        .semantics(mergeDescendants = true) {
                            contentDescription = "Text overlay ${textOverlay.text.ifEmpty { "Title" }}" +
                                (animationLabel?.let { ", animation $it" } ?: "")
                            selected = isSelected
                            // Accessibility click = centre tap (edit);
                            // asal touch detectTapGestures se edge guard
                            // ke saath jata hai (Prince, 16 Dec 2026).
                            onClick {
                                if (ownerClipId != null) {
                                    onSelectTextOverlay(ownerClipId, textOverlay.id)
                                    onSeekToKeyframe(ovStartMs)
                                }
                                true
                            }
                        }
                        .padding(horizontal = 6.dp),
                    // CapCut: the segment's own text reads from its
                    // left edge — never a centred anonymous purple bar.
                    contentAlignment = Alignment.CenterStart
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.Default.Title, contentDescription = null, tint = EditorPalette.NeonPink, modifier = Modifier.size(13.dp))
                        Text(
                            textOverlay.text.ifEmpty { "Title" },
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Text(
                            laneTimeRangeLabel(ovStartMs, ovEndMs),
                            color = Color.White.copy(alpha = 0.85f),
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(Color.Black.copy(alpha = 0.35f))
                                .padding(horizontal = 4.dp, vertical = 1.dp)
                        )
                        if (animationLabel != null) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(Color.Black.copy(alpha = 0.35f))
                                    .padding(horizontal = 4.dp, vertical = 1.dp)
                            ) {
                                Icon(
                                    Icons.Default.AutoAwesome,
                                    contentDescription = null,
                                    tint = Color(0xFFFFD166),
                                    modifier = Modifier.size(10.dp)
                                )
                                Text(
                                    animationLabel,
                                    color = Color(0xFFFFD166),
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
                KeyframeDiamondStrip(
                    keyframes = textOverlay.keyframes.keyframes,
                    spanStartMs = ovStartMs,
                    spanDurationMs = ovDur,
                    stripWidthDp = ovWidthDp,
                    msToDp = msToDp,
                    onSeekToKeyframe = onSeekToKeyframe,
                    onMoveKeyframe = { kfId, newTimeMs ->
                        if (ownerClipId != null) onMoveTextKeyframe(ownerClipId, textOverlay.id, kfId, newTimeMs)
                    },
                    accentColor = EditorPalette.NeonPink,
                    showLaneBackground = false,
                    markerTagPrefix = "text-${textOverlay.id}",
                    modifier = Modifier
                        .fillMaxWidth()
                        // With a mask, the mask diamonds ride a
                        // sub-lane at the row bottom; keep this strip
                        // at its original 16dp so the two diamond rows
                        // never overlap and steal each other's drags.
                        .height(if (textOverlay.mask != null) 16.dp else 22.dp)
                        .align(Alignment.TopStart)
                        .testTag("timeline-keyframe-layer-text-markers-${textOverlay.id}")
                )
                // Mask keyframe strip (gold) — only when the text has
                // a mask. Mask keyframes carry (id, timeMs) only, so
                // they ride the shared strip as lightweight Keyframes
                // with the same tap/drag/+ UX.
                if (textOverlay.mask != null) {
                    KeyframeDiamondStrip(
                        keyframes = textOverlay.maskKeyframes.map {
                            Keyframe(id = it.id, timeMs = it.timeMs)
                        },
                        spanStartMs = ovStartMs,
                        spanDurationMs = ovDur,
                        stripWidthDp = ovWidthDp,
                        msToDp = msToDp,
                        onSeekToKeyframe = onSeekToKeyframe,
                        onMoveKeyframe = { kfId, newTimeMs ->
                            if (ownerClipId != null) onMoveTextMaskKeyframe(ownerClipId, textOverlay.id, kfId, newTimeMs)
                        },
                        accentColor = Color(0xFFFFC107),
                        showLaneBackground = false,
                        markerTagPrefix = "text-mask-${textOverlay.id}",
                        modifier = Modifier
                        .height(14.dp)
                            .align(Alignment.BottomStart)
                            .testTag("timeline-keyframe-layer-text-mask-${textOverlay.id}")
                    )
                }
                if (ownerClipId != null && onSetTextOverlayRange != null) {
                    val latestHandler by rememberUpdatedState(onSetTextOverlayRange)
                    @Composable
                    fun handle(isStart: Boolean) {
                        Box(
                            Modifier
                                .align(if (isStart) Alignment.CenterStart else Alignment.CenterEnd)
                                // Touch target >= 48dp wide so a finger
                                // reliably grabs it instead of the lane
                                // body / timeline scroll. Visual grip stays
                                // a slim 6dp bar centred inside, clearly
                                // visible with a grip affordance.
                                .width(48.dp)
                                .height(32.dp)
                                .semantics {
                                    contentDescription = if (isStart) {
                                        "Drag to change text start time"
                                    } else {
                                        "Drag to change text end time"
                                    }
                                }
                                .pointerInput(textOverlay.id, isStart, msToDp, density, timelineEndMs, baseStartMs, baseEndMs) {
                                    // T2b: shared application path for
                                    // finger events and auto-scroll steps.
                                    fun applyTextDrag() {
                                        val deltaMs = sourceTrimDeltaToMs(dragAccumulatedPx, msToDp, density)
                                        if (isStart) {
                                            previewStartMs = (dragBaseStartMs + deltaMs).coerceIn(0L, dragBaseEndMs - 1L)
                                        } else {
                                            previewEndMs = (dragBaseEndMs + deltaMs).coerceIn(dragBaseStartMs + 1L, timelineEndMs)
                                        }
                                        // T2b (TR-11): live snap of the
                                        // dragged range edge.
                                        val snapResult = textRangeSnap(
                                            if (isStart) previewStartMs else previewEndMs
                                        )
                                        onSnapGuideChange(snapResult?.snappedMs)
                                        if (textSnapTracker.onSnapResult(snapResult)) {
                                            onSnapTick()
                                        }
                                        if (snapResult != null) {
                                            if (isStart) {
                                                previewStartMs = snapResult.snappedMs.coerceIn(0L, dragBaseEndMs - 1L)
                                            } else {
                                                previewEndMs = snapResult.snappedMs.coerceIn(dragBaseStartMs + 1L, timelineEndMs)
                                            }
                                        }
                                        // T2a (TR-3/4): seek to the dragged
                                        // edge + live duration readout. Text
                                        // ranges are already project time.
                                        val edgeMs = if (isStart) previewStartMs else previewEndMs
                                        trimScrubAction(edgeMs)
                                        val newDurationMs = previewEndMs - previewStartMs
                                        laneTrimBubble = LaneTrimBubble(
                                            newDurationMs,
                                            newDurationMs - (dragBaseEndMs - dragBaseStartMs),
                                            isStart,
                                            edgeMs,
                                            rowIndices.getOrElse(itemIndex) { 0 } * 28 - 20
                                        )
                                    }
                                    detectDragGestures(
                                        onDragStart = {
                                            dragAccumulatedPx = 0f
                                            dragBaseStartMs = ovStartMs
                                            dragBaseEndMs = ovEndMs
                                            // Edge drag = sirf select,
                                            // edit panel NAHI khulega
                                            // (Prince, 16 Dec 2026).
                                            onDragSelectTextOverlay(ownerClipId, textOverlay.id)
                                            textSnapTracker.reset()
                                            trimScrubActiveAction(true)
                                            onDragSessionStart { step ->
                                                dragAccumulatedPx =
                                                    dragOffsetAfterAutoScroll(dragAccumulatedPx, step)
                                                applyTextDrag()
                                            }
                                        },
                                        onDrag = { change, dragAmount ->
                                            change.consume()
                                            dragAccumulatedPx += dragAmount.x
                                            applyTextDrag()
                                        },
                                        onDragEnd = {
                                            val finalStart = previewStartMs.coerceIn(0L, timelineEndMs - 1L)
                                            val finalEnd = previewEndMs.coerceIn(finalStart + 1L, timelineEndMs)
                                            // Final seek to the edge, then exit scrub mode.
                                            trimScrubAction(if (isStart) finalStart else finalEnd)
                                            trimScrubActiveAction(false)
                                            onDragSessionEnd()
                                            textSnapTracker.reset()
                                            laneTrimBubble = null
                                            dragAccumulatedPx = 0f
                                            if (finalStart != baseStartMs || finalEnd != baseEndMs) {
                                                latestHandler?.invoke(ownerClipId, textOverlay.id, finalStart, finalEnd)
                                            }
                                        },
                                        onDragCancel = {
                                            trimScrubActiveAction(false)
                                            onDragSessionEnd()
                                            textSnapTracker.reset()
                                            laneTrimBubble = null
                                            dragAccumulatedPx = 0f
                                            previewStartMs = baseStartMs
                                            previewEndMs = baseEndMs
                                        }
                                    )
                                }
                                .testTag("timeline-text-range-handle-${if (isStart) "start" else "end"}-${textOverlay.id}")
                        ) {
                            // Visual grip affordance centred inside the
                            // 48dp touch target, clearly visible.
                            Box(
                                Modifier
                                    .align(Alignment.Center)
                                    .width(6.dp)
                                    .height(20.dp)
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(
                                        if (isSelected) Color.White
                                        else Color.White.copy(alpha = 0.7f)
                                    )
                            )
                        }
                    }
                    handle(isStart = true)
                    handle(isStart = false)
                }
            }
        }
        }
    // T2a (TR-4): duration bubble above the dragged edge, at lane level
    // (outside the lane's clipped content box).
    laneTrimBubble?.let { bubble ->
        TrimDurationBubble(
            durationMs = bubble.durationMs,
            deltaMs = bubble.deltaMs,
            anchorLeft = trimBubbleAnchorLeft(
                bubble.edgeMs * msToDp * density,
                visibleWindowProvider(),
                isStartEdge = bubble.isStartEdge
            ),
            modifier = Modifier
                .offset(x = (bubble.edgeMs * msToDp).dp, y = bubble.topYDp.dp)
                .zIndex(50f)
        )
    }
    }
}

/**
 * Shared keyframe diamond strip: shows diamond markers for [keyframes] positioned
 * within [spanStartMs, spanStartMs + spanDurationMs].
 * - Tap a diamond: seek to that keyframe.
 * - Drag a diamond: move the keyframe (committed on release via [onMoveKeyframe]).
 * - Tap the "+" chip: toggle a keyframe at the current playhead position.
 */
@Composable
private fun KeyframeDiamondStrip(
    keyframes: List<Keyframe>,
    spanStartMs: Long,
    spanDurationMs: Long,
    stripWidthDp: Dp,
    msToDp: Float,
    onSeekToKeyframe: (Long) -> Unit,
    onSelectKeyframe: (Long) -> Unit = {},
    onMoveKeyframe: (keyframeId: String, newTimeMs: Long) -> Unit,
    accentColor: Color,
    showLaneBackground: Boolean = true,
    markerTagPrefix: String? = null,
    snapCandidates: Set<Long> = emptySet(),
    snappingEnabled: Boolean = false,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current.density
    Box(
        modifier = modifier
            .width(stripWidthDp)
            .then(if (showLaneBackground) Modifier.background(EditorPalette.Timeline.textLane) else Modifier)
    ) {
        val spanDur = spanDurationMs.coerceAtLeast(1L)
        keyframes.forEach { kf ->
            // Keep the gesture coroutine alive across marker updates, but make
            // each event/release observe the latest timeline data and callbacks.
            val currentKeyframe by rememberUpdatedState(kf)
            val currentSpanStartMs by rememberUpdatedState(spanStartMs)
            val currentSpanDurationMs by rememberUpdatedState(spanDur)
            val currentOnSeekToKeyframe by rememberUpdatedState(onSeekToKeyframe)
            val currentOnSelectKeyframe by rememberUpdatedState(onSelectKeyframe)
            val currentOnMoveKeyframe by rememberUpdatedState(onMoveKeyframe)
            val currentSnapCandidates by rememberUpdatedState(snapCandidates)
            val currentSnappingEnabled by rememberUpdatedState(snappingEnabled)
            val frac = ((kf.timeMs - spanStartMs).toFloat() / spanDur.toFloat()).coerceIn(0f, 1f)
            var dragDx by remember(kf.id) { mutableFloatStateOf(0f) }
            var isDragging by remember(kf.id) { mutableStateOf(false) }
            var markerCoordinates by remember(kf.id) { mutableStateOf<LayoutCoordinates?>(null) }
            val diamondXdp = (frac * stripWidthDp.value).dp - 5.dp

            Box(
                modifier = Modifier
                    .offset(x = diamondXdp)
                    .size(10.dp)
                    .align(Alignment.CenterStart)
                    .graphicsLayer {
                        translationX = dragDx
                        rotationZ = 45f
                    }
                    .background(
                        if (isDragging) Color.White else accentColor,
                        RoundedCornerShape(2.dp)
                    )
                    .border(1.dp, Color.White.copy(alpha = 0.7f), RoundedCornerShape(2.dp))
                    .onGloballyPositioned { markerCoordinates = it }
                    .pointerInput(kf.id, msToDp, density) {
                        awaitEachGesture {
                            // Marker gestures are more specific than either
                            // horizontal timeline scroller. Claim the down in
                            // Main pass so the parent cannot consume the first
                            // drag delta (which used to shorten physical drags
                            // or cancel markers in horizontally-scrolled rows).
                            val down = awaitFirstDown(
                                requireUnconsumed = false,
                                pass = PointerEventPass.Initial,
                            )
                            down.consume()
                            var previousRootX = markerCoordinates
                                ?.localToRoot(down.position)?.x ?: down.position.x
                            var totalDx = 0f
                            var dragged = false
                            var released = false
                            while (!released) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                // Use root-space coordinates: the marker and
                                // its scrollable ancestors may translate during
                                // the gesture, but finger movement must remain
                                // measured in physical screen pixels.
                                val pointerRootX = markerCoordinates
                                    ?.localToRoot(change.position)?.x ?: change.position.x
                                val deltaX = pointerRootX - previousRootX
                                previousRootX = pointerRootX
                                if (change.pressed) {
                                    totalDx += deltaX
                                    if (!dragged && abs(totalDx) > viewConfiguration.touchSlop) {
                                        dragged = true
                                        isDragging = true
                                    }
                                    if (dragged) {
                                        change.consume()
                                        dragDx += deltaX
                                    }
                                } else {
                                    change.consume()
                                    released = true
                                }
                            }
                            if (dragged) {
                                val deltaMs = sourceTrimDeltaToMs(totalDx, msToDp, density)
                                val latestKeyframe = currentKeyframe
                                val latestSpanStartMs = currentSpanStartMs
                                val latestSpanDurationMs = currentSpanDurationMs
                                val rawTimeMs = (latestKeyframe.timeMs + deltaMs)
                                    .coerceIn(latestSpanStartMs, latestSpanStartMs + latestSpanDurationMs)
                                val pixelsPerMs = msToDp * density
                                val newTimeMs = if (currentSnappingEnabled && pixelsPerMs > 0f) {
                                    snapTimeMs(
                                        rawTimeMs,
                                        currentSnapCandidates.filterNot { it == latestKeyframe.timeMs },
                                        thresholdPx = 8f,
                                        msPerPx = 1f / pixelsPerMs
                                    ).coerceIn(latestSpanStartMs, latestSpanStartMs + latestSpanDurationMs)
                                } else rawTimeMs
                                dragDx = 0f
                                isDragging = false
                                if (newTimeMs != latestKeyframe.timeMs) {
                                    currentOnMoveKeyframe(latestKeyframe.id, newTimeMs)
                                }
                            } else {
                                currentOnSeekToKeyframe(currentKeyframe.timeMs)
                                currentOnSelectKeyframe(currentKeyframe.timeMs)
                            }
                        }
                    }
                    .then(markerTagPrefix?.let { Modifier.testTag("timeline-keyframe-marker-$it-${kf.id}") } ?: Modifier)
                    .semantics {
                        onClick(label = "Seek to keyframe") {
                            onSeekToKeyframe(kf.timeMs)
                            onSelectKeyframe(kf.timeMs)
                            true
                        }
                    }
            ) {}
        }

        // Round-2: no per-clip keyframe "+" chip (Prince, 10 Dec
        // 2026 — the pink "+" on every text lane). Diamonds are
        // indicators (tap = seek, drag = move); adding a keyframe
        // lives in the transport diamond button (video), the text /
        // sticker contextual bars, and the Animation panel (MS-6).
    }
}

/**
 * Main Video Track (V1) supporting Drag-and-Drop Reordering, multi-clip filmstrip slices, and trim handles.
 */
@Composable
private fun TimelineVideoTrack(
    videoClips: List<MediaClip>,
    selectedClipId: String?,
    msToDp: Float,
    filmstripFrames: Map<Pair<com.apexstudio.editor.thumbnail.TimelineThumbnailSourceKey, Long>, Bitmap>,
    frameIntervalMs: Long,
    visibleWindowPx: Pair<Int, Int>,
    draggingClipId: String?,
    dragAccumulatedOffsetPx: Float,
    targetDropIndex: Int,
    transitions: List<ClipTransition> = emptyList(),
    onOpenTransition: (fromClipId: String, toClipId: String) -> Unit = { _, _ -> },
    onSelectClip: (String) -> Unit,
    onSeekToKeyframe: ((Long) -> Unit)? = null,
    onSelectKeyframe: (clipId: String, timeMs: Long) -> Unit = { _, _ -> },
    onClipBoundsMeasured: (index: Int, leftPx: Float, widthPx: Float) -> Unit,
    multiSelectMode: Boolean = false,
    multiSelectedIds: Set<String> = emptySet(),
    onToggleMultiSelect: (String) -> Unit = {},
    snapCandidates: Set<Long> = emptySet(),
    snappingEnabled: Boolean = false,
    beatMarkersMs: List<Long> = emptyList(),
    snapToBeat: Boolean = false,
    snapThresholdMs: Long = 200L,
    onTrimClip: (clipId: String, startMs: Long, endMs: Long) -> Unit = { _, _, _ -> },
    onReorderByDrag: (clipId: String, deltaX: Float) -> Unit = { _, _ -> },
    onReorderByDragEnd: () -> Unit = {},
    onReorderByDragCancel: () -> Unit = {},
    onMoveKeyframe: (clipId: String, keyframeId: String, newTimeMs: Long) -> Unit = { _, _, _ -> },
    // T2b (MV-5/TR-11/MS-4): live snap inputs for trim drags + the
    // long-press reorder. Playhead is a provider (read in drag
    // callbacks only, never during composition).
    markersMs: List<Long> = emptyList(),
    playheadMsProvider: () -> Long = { 0L },
    magneticSnapping: Boolean = true,
    onSnapGuideChange: (Long?) -> Unit = {},
    onSnapTick: () -> Unit = {},
    onPickupHaptic: () -> Unit = {},
    onDragSessionStart: ((Float) -> Unit) -> Unit = {},
    onDragSessionEnd: () -> Unit = {},
    // T2a (TR-3): trim-grip drags seek the preview to the dragged edge's
    // PROJECT time through the caller's scrub pipeline.
    onScrub: (Long) -> Unit = {},
    onScrubActiveChange: (Boolean) -> Unit = {},
    // T2a (TR-4): visible window (lane-local px) for bubble clamping.
    visibleWindowProvider: () -> Pair<Int, Int> = { 0 to 0 },
    // T3 (LN-9): trailing "+" append tile after the last main clip.
    onAppendMedia: () -> Unit = {},
    // Round-2 (LN-8): leading "+" tile BEFORE the first main clip
    // (CapCut placement, Prince 10 Dec 2026) — replaces the empty
    // overlay lane's "+" below V1.
    onPrependMedia: () -> Unit = {},
    modifier: Modifier = Modifier
) {

    val density = LocalDensity.current.density
    // Timeline-global start offset for each V1 clip (keyframes are timeline-global).
    val transitionPlan = remember(videoClips, transitions) {
        com.apexstudio.app.data.export.ProjectTransitionTimeline.build(videoClips, transitions)
    }
    val clipTimelineStarts = remember(transitionPlan, videoClips) {
        val startsById = transitionPlan.entries.associate { it.clip.id to it.timelineStartMs }
        var fallbackCursor = 0L
        videoClips.map { clip ->
            val start = startsById[clip.id] ?: fallbackCursor
            fallbackCursor = maxOf(fallbackCursor, start + clip.effectiveDurationMs())
            start
        }
    }
    val junctionTimesMs = remember(videoClips, transitions, transitionPlan, clipTimelineStarts) {
        videoClips.zipWithNext().mapIndexed { index, (fromClip, toClip) ->
            val planned = transitionPlan.transitions.firstOrNull {
                it.from.clip.id == fromClip.id && it.to.clip.id == toClip.id
            }
            planned?.let { it.startMs + it.durationMs / 2L }
                ?: transitionPlan.entries.firstOrNull { it.clip.id == fromClip.id }?.timelineEndMs
                ?: (clipTimelineStarts.getOrElse(index) { 0L } + fromClip.effectiveDurationMs())
        }
    }
    val junctionBadgeWidthsDp = remember(videoClips, transitions) {
        videoClips.zipWithNext().map { (fromClip, toClip) ->
            // Small chip (Prince, 17 Dec 2026): 48dp covered the clip
            // thumbnails at the junction.
            34f
        }
    }
    val junctionBadgeLayouts = remember(junctionTimesMs, junctionBadgeWidthsDp, msToDp) {
        timelineTransitionBadgeLayouts(junctionTimesMs, junctionBadgeWidthsDp, msToDp)
    }

    // CapCut-style flat filmstrip: no border, radius or padding —
    // the clips run edge to edge, with the transition junction badge
    // as the boundary marker between them.
    Box(
        modifier = modifier
            .background(EditorPalette.Timeline.canvas)
    ) {
            if (videoClips.isNotEmpty()) {
                // Round-2 (LN-8): leading "+" tile BEFORE the first
                // clip, inside the leading pad (the pad never drops
                // below the tile's footprint, so scrolling to the
                // start always reveals it). Tapping it first seeks
                // the playhead to 0 — so the insert-at-playhead model
                // inserts the pick BEFORE the first clip, rippling
                // the rest right — then opens the add menu (Video /
                // Audio / Overlay, so overlay adding stays reachable
                // from here; an overlay pick lands at t=0).
                TimelineAddTile(
                    contentDescription = "Add media before first clip",
                    testTag = "timeline-prepend-tile",
                    onClick = {
                        onScrub(0L)
                        onPrependMedia()
                    },
                    modifier = Modifier.offset(
                        x = -(TIMELINE_ADD_TILE_WIDTH_DP + TIMELINE_ADD_TILE_GAP_DP).dp
                    )
                )
                // T3 (LN-9): trailing "+" tile after the last main
                // clip. It sits inside the trailing pad area (T1
                // padding makes the project end reachable at centre).
                // Tapping it first seeks the playhead to the project
                // end — so the insert-at-playhead model degenerates
                // to a plain append for this pick — then opens the
                // media picker route.
                val mainEndMs = (clipTimelineStarts.lastOrNull() ?: 0L) +
                    (videoClips.lastOrNull()?.effectiveDurationMs() ?: 0L)
                TimelineAddTile(
                    contentDescription = "Append media at end",
                    testTag = "timeline-append-tile",
                    onClick = {
                        onScrub(mainEndMs)
                        onAppendMedia()
                    },
                    modifier = Modifier.offset(
                        x = (mainEndMs * msToDp).dp + TIMELINE_ADD_TILE_GAP_DP.dp
                    )
                )
            }
            videoClips.forEachIndexed { index, clip ->
                val isSelected = clip.id == selectedClipId
                val isBeingDragged = clip.id == draggingClipId
                val isMultiSelected = clip.id in multiSelectedIds
                // Live trim preview (updated during grip drag, committed on release).
                var trimPreviewStart by remember(clip) { mutableStateOf<Long?>(null) }
                var trimPreviewEnd by remember(clip) { mutableStateOf<Long?>(null) }
                val effTrimStart = trimPreviewStart ?: clip.trimStartMs
                val effTrimEnd = trimPreviewEnd ?: clip.trimEndMs
                // Speed-ramped clips occupy their OUTPUT length; during a
                // live trim drag the preview trims define the span.
                // T2a (TR-5): no >=500ms display coercion — rendered width
                // is the true duration above the 100ms trim floor.
                val clipDur = if (trimPreviewStart != null || trimPreviewEnd != null) {
                    clip.copy(trimStartMs = effTrimStart, trimEndMs = effTrimEnd)
                        .effectiveDurationMs().coerceAtLeast(1L)
                } else {
                    clip.effectiveDurationMs().coerceAtLeast(1L)
                }
                // T2a (TR-4): which edge is being trimmed (true = start).
                var trimDragIsStart by remember(clip.id) { mutableStateOf(true) }
                val trimScrubAction by rememberUpdatedState(onScrub)
                val trimScrubActiveAction by rememberUpdatedState(onScrubActiveChange)
                // T4 (ZM-9): true rendered width (64dp forced minimum
                // deleted) — edges align to the ruler at all zooms. The
                // trim grips keep their 16dp inward hit zones, and the
                // row's drop/measure bounds now use the true width too.
                val clipWidth = (clipDur * msToDp).dp
                val clipStartDp = (clipTimelineStarts.getOrElse(index) { 0L } * msToDp).dp

                // Drop target indicator before this clip
                if (draggingClipId != null && targetDropIndex == index && targetDropIndex != videoClips.indexOfFirst { it.id == draggingClipId }) {
                    Box(
                        modifier = Modifier
                            .offset(x = clipStartDp)
                            .width(4.dp)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(2.dp))
                            .background(EditorPalette.NeonCyan)
                    )
                }

                // Video Clip Item with Drag-and-Drop gestures
                Box(
                    modifier = Modifier
                        .offset(x = clipStartDp)
                        .width(clipWidth)
                        .fillMaxHeight()
                        .testTag("timeline-clip-${clip.id}")
                        .semantics {
                            contentDescription = "Main-track clip ${clip.name}, V1"
                            selected = isSelected || isMultiSelected
                        }
                        .onGloballyPositioned { coords ->
                            val pos = coords.positionInParent()
                            val width = coords.size.width.toFloat()
                            onClipBoundsMeasured(index, pos.x, width)
                        }
                        // Round-2 (SEL-3): the selected clip draws
                        // above its neighbours so its border is never
                        // covered by an adjacent clip's edge.
                        .zIndex(
                            when {
                                isBeingDragged -> 100f
                                isSelected || isMultiSelected -> 2f
                                else -> 1f
                            }
                        )
                        .shadow(if (isSelected || isMultiSelected) 7.dp else 0.dp, RoundedCornerShape(7.dp))
                        .graphicsLayer {
                            if (isBeingDragged) {
                                translationX = dragAccumulatedOffsetPx
                                scaleX = 1.05f
                                scaleY = 1.05f
                                shadowElevation = 16f
                                alpha = 0.92f
                            } else if (draggingClipId != null && targetDropIndex >= 0) {
                                val draggedIdx = videoClips.indexOfFirst { it.id == draggingClipId }
                                val draggedDur = videoClips.getOrNull(draggedIdx)?.effectiveDurationMs() ?: 0L
                                val draggedWidthPx = (draggedDur * msToDp).dp.toPx()
                                translationX = ClipReorderMath.visualShiftPx(
                                    index = index,
                                    origIndex = draggedIdx,
                                    targetSlot = targetDropIndex,
                                    draggedWidthPx = draggedWidthPx
                                )
                            }
                        }
                        .clip(RoundedCornerShape(7.dp))
                        .background(
                            if (isMultiSelected) Color(0xFF28231B)
                            else if (isSelected) Color(0xFF103442)
                            else Color(0xFF0D2636)
                        )
                        // Round-2 (SEL-2): CapCut selection treatment —
                        // a thick WHITE border on all four edges, no
                        // SELECTED chip and no top accent bar. The
                        // trim grips remain the edge affordance.
                        .border(
                            width = if (isBeingDragged) 2.5.dp else if (isSelected || isMultiSelected) 2.5.dp else 1.dp,
                            color = if (isBeingDragged) EditorPalette.NeonCyan
                            else if (isMultiSelected) EditorPalette.NeonAmber
                            else if (isSelected) Color.White
                            else Color(0xFF178B9B).copy(alpha = 0.75f),
                            shape = RoundedCornerShape(7.dp)
                        )
                        .pointerInput(clip.id) {
                            detectTapGestures(
                                onTap = {
                                    if (multiSelectMode) onToggleMultiSelect(clip.id)
                                    else onSelectClip(clip.id)
                                }
                            )
                        }
                        .pointerInput(clip.id, multiSelectMode) {
                            // T2a (SEL-9/MV-1): unified pickup — long-press
                            // picks the clip up and drags to reorder, on the
                            // main track exactly like overlays. The old
                            // long-press popup menu is deleted, and the old
                            // selected-clip body drag is gone (it fought the
                            // lane scrub). Ordinary body drags fall through
                            // to the shared timeline scroll/scrub.
                            // One V1 clip cannot be reordered; let the
                            // shared timeline scroll own its swipe instead.
                            if (!multiSelectMode && videoClips.size > 1) {
                                detectDragGesturesAfterLongPress(
                                    onDragStart = {
                                        onSelectClip(clip.id)
                                        // T2b (MV-1): pickup haptic +
                                        // edge auto-scroll session — the
                                        // step handler folds consumed
                                        // scroll into the reorder drag.
                                        onPickupHaptic()
                                        onDragSessionStart { step ->
                                            onReorderByDrag(clip.id, step)
                                        }
                                    },
                                    onDrag = { change, dragAmount ->
                                        change.consume()
                                        onReorderByDrag(clip.id, dragAmount.x)
                                    },
                                    onDragEnd = {
                                        onDragSessionEnd()
                                        onReorderByDragEnd()
                                    },
                                    onDragCancel = {
                                        onDragSessionEnd()
                                        onReorderByDragCancel()
                                    }
                                )
                            }
                        }
                ) {
                    // Filmstrip: dp-interval cells (one frame per
                    // 64dp of clip width), culled to the visible
                    // window. Clip width is ALWAYS duration x
                    // pxPerSecond; cells never size the clip.
                    FilmstripCells(
                        sourceKey = com.apexstudio.editor.thumbnail.TimelineThumbnailSourceKey.from(clip),
                        clipStartMs = clipTimelineStarts.getOrElse(index) { 0L },
                        clipDurMs = clipDur,
                        msToDp = msToDp,
                        frameIntervalMs = frameIntervalMs,
                        visibleWindowPx = visibleWindowPx,
                        filmstripFrames = filmstripFrames,
                        placeholderIconSize = 14.dp,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        Modifier.fillMaxSize().background(
                            Brush.horizontalGradient(
                                listOf(Color(0xFF00C7D9).copy(alpha = 0.14f), Color(0xFF123D59).copy(alpha = 0.08f))
                            )
                        )
                    )

                    // Persisted source-time looks are visible as colored, labeled range
                    // bands on the clip itself. The strip is decorative and leaves the
                    // established clip selection/trim gestures untouched.
                    if (clip.workspaceEffects.isNotEmpty() && effTrimEnd > effTrimStart) {
                        BoxWithConstraints(Modifier.fillMaxSize().clipToBounds()) {
                            val displayedClip = clip.copy(trimStartMs = effTrimStart, trimEndMs = effTrimEnd)
                            val outputSpan = ClipTimeMapping.mainClipDurationMs(displayedClip).toFloat().coerceAtLeast(1f)
                            clip.workspaceEffects.forEachIndexed { effectIndex, effect ->
                                val visibleStart = maxOf(effect.startMs, effTrimStart)
                                val visibleEnd = minOf(effect.endMs, effTrimEnd)
                                if (effect.id in WorkspaceEffectPresets.all &&
                                    effect.id != WorkspaceEffectPresets.DASH_MAGNIFIER &&
                                    visibleEnd > visibleStart
                                ) {
                                    val left = (ClipTimeMapping.mainOutputOffsetAtSourceMs(displayedClip, visibleStart) / outputSpan).coerceIn(0f, 1f)
                                    val right = (ClipTimeMapping.mainOutputOffsetAtSourceMs(displayedClip, visibleEnd) / outputSpan).coerceIn(left, 1f)
                                    val bandWidth = (maxWidth * (right - left)).coerceAtLeast(18.dp)
                                    val row = effectIndex % 3
                                    val preset = WorkspaceFilterPresets.find(effect.id)
                                    val tint = Color(preset?.swatchArgb ?: 0xFF5E91CA)
                                    Box(
                                        Modifier.offset(x = maxWidth * left, y = maxHeight - (14 + row * 12).dp)
                                            .width(bandWidth).height(11.dp).clip(RoundedCornerShape(3.dp))
                                            // A switched-off stack effect stays visible but dimmed,
                                            // so the timeline never promises a look that will not render.
                                            .background(tint.copy(alpha = if (effect.enabled && effect.intensity > 0f) 0.93f else 0.35f))
                                            .border(0.5.dp, Color.White.copy(alpha = 0.8f), RoundedCornerShape(3.dp)),
                                        contentAlignment = Alignment.CenterStart
                                    ) {
                                        Text(
                                            WorkspaceEffectPresets.label(effect.id) +
                                                if (effect.enabled && effect.intensity > 0f) "" else " (off)",
                                            color = Color(0xFF10141B), fontSize = 7.sp, fontWeight = FontWeight.Bold,
                                            maxLines = 1, overflow = TextOverflow.Clip,
                                            modifier = Modifier.padding(horizontal = 3.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Text("Main · V1 · ${clip.name}", color = Color.White, fontSize = 9.sp, maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.align(Alignment.BottomStart).padding(start = 10.dp, bottom = 4.dp)
                            .background(Color(0xBB111B28), RoundedCornerShape(3.dp)).padding(horizontal = 5.dp, vertical = 1.dp))

                    // Mask badge (Mask tool): shown when a shape mask is
                    // attached to the clip.
                    if (clip.mask != null) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(4.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(Color(0xFF00E5FF).copy(alpha = 0.92f))
                                .padding(horizontal = 5.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "Mask: ${clip.mask?.shape?.label ?: ""}",
                                color = Color.Black,
                                fontSize = 8.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    if (clip.speedPoints.size >= 2) {
                        Box(
                            modifier = Modifier.align(Alignment.BottomEnd).padding(end = 14.dp, bottom = 4.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(Color(0xFFFFD166).copy(alpha = 0.95f))
                                .padding(horizontal = 5.dp, vertical = 2.dp)
                        ) {
                            Text("Graphs", color = Color.Black, fontSize = 8.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                    }

                    // Trim Grips on active clip — draggable to trim start/end.
                    if (isSelected && !multiSelectMode) {
                        var trimDragAccumX by remember(clip, msToDp, density) { mutableFloatStateOf(0f) }
                        // T2b (MV-6): snap engagement tracker for the
                        // end-edge drag (haptic tick on engage / change /
                        // disengage only).
                        val trimSnapTracker = remember(clip.id) { SnapHapticTracker() }
                        // T2b Kilo fix: the end-trim target list is a
                        // pure function of static inputs — build it once
                        // (remembered), not on every drag event.
                        val mainTrimSnapTargets = remember(
                            snapCandidates, markersMs, beatMarkersMs,
                            magneticSnapping, snapToBeat,
                            transitionPlan.durationMs, clipTimelineStarts,
                            index, clip
                        ) {
                            val cs = clipTimelineStarts.getOrElse(index) { 0L }
                            when {
                                magneticSnapping -> buildSnapTargets(
                                    edges = snapCandidates.filter {
                                        it != cs &&
                                            it != cs + clip.effectiveDurationMs()
                                    },
                                    playheadMs = 0L,
                                    markersMs = markersMs,
                                    beatsMs = beatMarkersMs,
                                    includeBeats = snapToBeat,
                                    durationMs = transitionPlan.durationMs,
                                    includePlayhead = false
                                )
                                snapToBeat -> buildSnapTargets(
                                    edges = emptyList(),
                                    playheadMs = 0L,
                                    markersMs = emptyList(),
                                    beatsMs = beatMarkersMs,
                                    includeBeats = true,
                                    durationMs = 0L,
                                    includePlayhead = false,
                                    includeProjectBounds = false
                                )
                                else -> emptyList()
                            }
                        }
                        // Read through rememberUpdatedState: the trim
                        // pointerInput blocks are keyed without the full
                        // snap inputs and would otherwise capture this
                        // fun stale (Kilo re-review fix).
                        val latestMainTrimSnapTargets by rememberUpdatedState(mainTrimSnapTargets)
                        // T2b: one shared application path for finger
                        // events AND edge auto-scroll steps, so both run
                        // the exact same trim math + snap + seek.
                        fun applyMainTrimDrag(isStart: Boolean) {
                            val deltaMs = sourceTrimDeltaToMs(trimDragAccumX, msToDp, density)
                            val clipStartMs = clipTimelineStarts.getOrElse(index) { 0L }
                            if (isStart) {
                                // Main-track START edge is position-fixed
                                // by the gapless layout (the clip start is
                                // the previous clip's end) — there is no
                                // free position to snap; the head content
                                // shifts under a fixed edge.
                                val end = trimPreviewEnd ?: clip.trimEndMs
                                trimPreviewStart = timelineTrimStartForOutputDeltaMs(
                                    clip.copy(trimEndMs = end), deltaMs
                                )
                                val previewClip = clip.copy(
                                    trimStartMs = trimPreviewStart ?: clip.trimStartMs,
                                    trimEndMs = end
                                )
                                trimScrubAction(
                                    clipStartMs +
                                        com.apexstudio.app.domain.model.ClipTimeMapping
                                            .mainOutputOffsetAtSourceMs(previewClip, previewClip.trimStartMs)
                                )
                            } else {
                                val start = trimPreviewStart ?: clip.trimStartMs
                                val baseClip = clip.copy(trimStartMs = start)
                                val requestedEnd = timelineTrimEndForOutputDeltaMs(baseClip, deltaMs)
                                // T2b (TR-11/MV-5): LIVE snap of the end
                                // edge's PROJECT time through the
                                // resolver — this replaces (folds in) the
                                // old beat-only snapVideoTrimEndToBeat
                                // path. Playhead target excluded: the
                                // trim seek moves the playhead onto the
                                // edge on every event (see
                                // buildSnapTargets).
                                val rawEdgeMs = clipStartMs +
                                    baseClip.copy(trimEndMs = requestedEnd).effectiveDurationMs()
                                val snapTargets = latestMainTrimSnapTargets
                                val snapResult = if (snapTargets.isEmpty()) null else {
                                    resolveSnap(rawEdgeMs, snapTargets, snapThresholdMsFromDp(msToDp))
                                }
                                onSnapGuideChange(snapResult?.snappedMs)
                                if (trimSnapTracker.onSnapResult(snapResult)) onSnapTick()
                                trimPreviewEnd = if (snapResult != null) {
                                    timelineTrimEndForOutputDeltaMs(
                                        baseClip,
                                        (snapResult.snappedMs - clipStartMs) -
                                            baseClip.effectiveDurationMs()
                                    )
                                } else {
                                    requestedEnd
                                }
                                val previewClip = clip.copy(
                                    trimStartMs = start,
                                    trimEndMs = trimPreviewEnd ?: clip.trimEndMs
                                )
                                trimScrubAction(
                                    clipStartMs +
                                        com.apexstudio.app.domain.model.ClipTimeMapping
                                            .mainClipDurationMs(previewClip)
                                )
                            }
                        }
                        // Left grip: trim start
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterStart)
                                .width(16.dp).fillMaxHeight()
                                .testTag("timeline-trim-start-${clip.id}")
                                .pointerInput(clip, msToDp, density) {
                                    detectDragGestures(
                                        onDragStart = {
                                            trimDragAccumX = 0f
                                            trimPreviewStart = clip.trimStartMs
                                            trimDragIsStart = true
                                            trimScrubActiveAction(true)
                                            onDragSessionStart { step ->
                                                trimDragAccumX = dragOffsetAfterAutoScroll(trimDragAccumX, step)
                                                applyMainTrimDrag(true)
                                            }
                                        },
                                        onDrag = { change, dragAmount ->
                                            change.consume()
                                            trimDragAccumX += dragAmount.x
                                            applyMainTrimDrag(true)
                                        },
                                        onDragEnd = {
                                            val s = trimPreviewStart ?: clip.trimStartMs
                                            val e = trimPreviewEnd ?: clip.trimEndMs
                                            // Final seek to the edge, then exit scrub mode.
                                            val previewClip = clip.copy(trimStartMs = s, trimEndMs = e)
                                            trimScrubAction(
                                                clipTimelineStarts.getOrElse(index) { 0L } +
                                                    com.apexstudio.app.domain.model.ClipTimeMapping
                                                        .mainOutputOffsetAtSourceMs(previewClip, s)
                                            )
                                            trimScrubActiveAction(false)
                                            onDragSessionEnd()
                                            trimPreviewStart = null
                                            trimPreviewEnd = null
                                            if (s != clip.trimStartMs || e != clip.trimEndMs) {
                                                onTrimClip(clip.id, s, e)
                                            }
                                        },
                                        onDragCancel = {
                                            trimScrubActiveAction(false)
                                            onDragSessionEnd()
                                            trimPreviewStart = null
                                            trimPreviewEnd = null
                                        }
                                    )
                                },
                            contentAlignment = Alignment.CenterStart
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(width = 6.dp, height = 30.dp)
                                    .background(Brush.verticalGradient(listOf(EditorPalette.Timeline.chip, EditorPalette.Timeline.trimGripEnd)), RoundedCornerShape(3.dp))
                            )
                        }
                        // Right grip: trim end
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .width(16.dp).fillMaxHeight()
                                .testTag("timeline-trim-end-${clip.id}")
                                .pointerInput(clip, msToDp, density, snapToBeat, beatMarkersMs) {
                                    detectDragGestures(
                                        onDragStart = {
                                            trimDragAccumX = 0f
                                            trimPreviewEnd = clip.trimEndMs
                                            trimDragIsStart = false
                                            trimSnapTracker.reset()
                                            trimScrubActiveAction(true)
                                            onDragSessionStart { step ->
                                                trimDragAccumX = dragOffsetAfterAutoScroll(trimDragAccumX, step)
                                                applyMainTrimDrag(false)
                                            }
                                        },
                                        onDrag = { change, dragAmount ->
                                            change.consume()
                                            trimDragAccumX += dragAmount.x
                                            applyMainTrimDrag(false)
                                        },
                                        onDragEnd = {
                                            val s = trimPreviewStart ?: clip.trimStartMs
                                            val e = trimPreviewEnd ?: clip.trimEndMs
                                            // Final seek to the edge, then exit scrub mode.
                                            val previewClip = clip.copy(trimStartMs = s, trimEndMs = e)
                                            trimScrubAction(
                                                clipTimelineStarts.getOrElse(index) { 0L } +
                                                    com.apexstudio.app.domain.model.ClipTimeMapping
                                                        .mainClipDurationMs(previewClip)
                                            )
                                            trimScrubActiveAction(false)
                                            onDragSessionEnd()
                                            trimSnapTracker.reset()
                                            trimPreviewStart = null
                                            trimPreviewEnd = null
                                            if (s != clip.trimStartMs || e != clip.trimEndMs) {
                                                onTrimClip(clip.id, s, e)
                                            }
                                        },
                                        onDragCancel = {
                                            trimScrubActiveAction(false)
                                            onDragSessionEnd()
                                            trimSnapTracker.reset()
                                            trimPreviewStart = null
                                            trimPreviewEnd = null
                                        }
                                    )
                                },
                            contentAlignment = Alignment.CenterEnd
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(width = 6.dp, height = 30.dp)
                                    .background(Brush.verticalGradient(listOf(EditorPalette.Timeline.chip, EditorPalette.Timeline.trimGripEnd)), RoundedCornerShape(3.dp))
                            )
                        }
                    }

                    // Multi-select checkmark badge
                    if (isMultiSelected) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(4.dp)
                                .size(18.dp)
                                .clip(CircleShape)
                                .background(Color(0xFFFFB300)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("✓", color = Color.Black, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    // Drag Indicator Glow Pill when dragging
                    if (isBeingDragged) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .clip(RoundedCornerShape(4.dp))
                                .background(EditorPalette.NeonCyan.copy(alpha = 0.9f))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text("REORDER", color = Color.Black, fontSize = 8.sp, fontWeight = FontWeight.Black)
                        }
                    }

                    // Keyframe Diamond Markers Strip along bottom of clip.
                    // Keyframes are timeline-global; position relative to this clip's timeline start.
                    val clipKeyframes = clip.keyframes.keyframes
                    if (clipKeyframes.isNotEmpty()) {
                        val clipStartMs = clipTimelineStarts.getOrElse(index) { 0L }
                        KeyframeDiamondStrip(
                            keyframes = clipKeyframes,
                            spanStartMs = clipStartMs,
                            spanDurationMs = clipDur,
                            stripWidthDp = clipWidth,
                            msToDp = msToDp,
                            onSeekToKeyframe = { ms -> onSeekToKeyframe?.invoke(ms) },
                            onSelectKeyframe = { ms -> onSelectKeyframe(clip.id, ms) },
                            onMoveKeyframe = { kfId, newTimeMs -> onMoveKeyframe(clip.id, kfId, newTimeMs) },
                            snapCandidates = snapCandidates + clipKeyframes.map(Keyframe::timeMs),
                            snappingEnabled = snappingEnabled,
                        accentColor = Color(0xFFFFD700),
                        showLaneBackground = false,
                        markerTagPrefix = "main-${clip.id}",
                        modifier = Modifier
                                .fillMaxSize()
                                .align(Alignment.Center)
                                .testTag("timeline-keyframe-layer-main-${clip.id}")
                        )
                    }

                    // T2a (SEL-9): the long-press popup menu that used to
                    // live here is deleted — long-press now picks the clip
                    // up (see the clip's pointerInput above); Split /
                    // Duplicate / Speed / Trim / Delete live in the
                    // contextual bottom bar.
                }

                // T2a (TR-4): duration bubble above the dragged edge,
                // rendered at track level (the clip's own Box clips its
                // children to the clip bounds).
                if (trimPreviewStart != null || trimPreviewEnd != null) {
                    val previewClip = clip.copy(trimStartMs = effTrimStart, trimEndMs = effTrimEnd)
                    val newDurationMs = previewClip.effectiveDurationMs()
                    val edgeOffsetDp = if (trimDragIsStart) {
                        clipStartDp + (com.apexstudio.app.domain.model.ClipTimeMapping
                            .mainOutputOffsetAtSourceMs(previewClip, effTrimStart) * msToDp).dp
                    } else {
                        clipStartDp + clipWidth
                    }
                    TrimDurationBubble(
                        durationMs = newDurationMs,
                        deltaMs = newDurationMs - clip.effectiveDurationMs(),
                        anchorLeft = trimBubbleAnchorLeft(
                            edgeOffsetDp.value * density,
                            visibleWindowProvider(),
                            isStartEdge = trimDragIsStart
                        ),
                        modifier = Modifier
                            .offset(x = edgeOffsetDp, y = (-20).dp)
                            .zIndex(50f)
                    )
                }

                // Transition Junction between this clip and the next clip
                if (index < videoClips.size - 1) {
                    val nextClip = videoClips[index + 1]
                    val junctionTransition = transitions.firstOrNull {
                        it.fromClipId == clip.id && it.toClipId == nextClip.id
                    }
                    val plannedTransition = transitionPlan.transitions.firstOrNull {
                        it.from.clip.id == clip.id && it.to.clip.id == nextClip.id
                    }
                    val junctionTimeMs = plannedTransition?.let { it.startMs + it.durationMs / 2L }
                        ?: transitionPlan.entries.firstOrNull { it.clip.id == clip.id }?.timelineEndMs
                        ?: (clipTimelineStarts.getOrElse(index) { 0L } + clipDur)
                    val badgeLayout = junctionBadgeLayouts.getOrElse(index) {
                        TimelineTransitionBadgeLayout(compact = false, verticalLane = 1)
                    }
                    // 48dp touch target (visual badge stays compact inside).
                    val badgeWidthDp = 48.dp
                    val badgeVerticalOffset = when (badgeLayout.verticalLane) {
                        0 -> (-18).dp
                        2 -> 18.dp
                        else -> 0.dp
                    }
                    TimelineTransitionJunctionBadge(
                        transition = junctionTransition,
                        enabled = (clip.type == com.apexstudio.app.domain.model.ClipType.VIDEO ||
                            clip.type == com.apexstudio.app.domain.model.ClipType.IMAGE) &&
                            (nextClip.type == com.apexstudio.app.domain.model.ClipType.VIDEO ||
                            nextClip.type == com.apexstudio.app.domain.model.ClipType.IMAGE),
                        compact = badgeLayout.compact,
                        onClick = { onOpenTransition(clip.id, nextClip.id) },
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .offset(
                                x = (junctionTimeMs * msToDp).dp - badgeWidthDp / 2,
                                y = badgeVerticalOffset,
                            )
                            .zIndex(10f)
                    )
                }
            }

            // Drop target indicator at the very end of list
            if (draggingClipId != null && targetDropIndex >= videoClips.size) {
                Box(
                    modifier = Modifier
                        .offset(x = (transitionPlan.durationMs * msToDp).dp)
                        .width(4.dp)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(2.dp))
                        .background(EditorPalette.NeonCyan)
                )
            }
    }
}

/**
 * Sticker lane — rendered ONLY when stickers exist (the caller gates
 * on it): every project sticker appears as a tappable segment
 * positioned by its startMs. Tapping selects the sticker (white
 * border) and arms the sticker quick actions below the timeline.
 */
@Composable
private fun TimelineStickerLane(
    stickerLayers: List<ProjectStickerTimeline.Segment>,
    rowIndices: List<Int>,
    msToDp: Float,
    timelineDurationMs: Long,
    selectedStickerId: String? = null,
    selectedStickerOwnerClipId: String? = null,
    onSetStickerRange: ((stickerId: String, startMs: Long, endMs: Long) -> Unit)? = null,
    onSetClipStickerRange: ((ownerClipId: String, stickerId: String, projectStartMs: Long, projectEndMs: Long) -> Unit)? = null,
    onSelectSticker: (String?) -> Unit = {},
    onSelectClipSticker: ((ownerClipId: String, stickerId: String, startMs: Long, endMs: Long) -> Unit)? = null,
    onSeekToKeyframe: (Long) -> Unit = {},
    onMoveStickerKeyframe: (stickerId: String, keyframeId: String, newTimeMs: Long) -> Unit = { _, _, _ -> },
    onToggleStickerKeyframeAtPlayhead: (stickerId: String) -> Unit = {},
    onMoveClipStickerKeyframe: ((ownerClipId: String, stickerId: String, keyframeId: String, projectTimeMs: Long) -> Unit)? = null,
    onToggleClipStickerKeyframeAtPlayhead: ((ownerClipId: String, stickerId: String) -> Unit)? = null,
    // T2a (TR-3): range-handle drags seek the preview to the dragged edge.
    onScrub: (Long) -> Unit = {},
    onScrubActiveChange: (Boolean) -> Unit = {},
    // T2a (TR-4): visible window (lane-local px) for bubble clamping.
    visibleWindowProvider: () -> Pair<Int, Int> = { 0 to 0 },
    // T2b (TR-11/MV-5/MV-11): live snap + auto-scroll plumbing.
    snapEdges: List<Long> = emptyList(),
    markersMs: List<Long> = emptyList(),
    magneticSnapping: Boolean = true,
    snapToBeat: Boolean = false,
    beatMarkersMs: List<Long> = emptyList(),
    timelineDurationSnapMs: Long = 0L,
    onSnapGuideChange: (Long?) -> Unit = {},
    onSnapTick: () -> Unit = {},
    onDragSessionStart: ((Float) -> Unit) -> Unit = {},
    onDragSessionEnd: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val imageCache = remember(context) { StickerImageCache(context.applicationContext) }
    // T2a (TR-4): bubble hoisted to the lane root, outside the clipped
    // content box (Kilo review, PR #373).
    var laneTrimBubble by remember { mutableStateOf<LaneTrimBubble?>(null) }
    Box(modifier = modifier.fillMaxWidth()) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(4.dp))
            .background(EditorPalette.Timeline.textLane)
    ) {
        stickerLayers.forEachIndexed { itemIndex, layer ->
            val sticker = layer.sticker
            val ownerClipId = layer.ownerClipId
            val itemKey = ownerClipId?.let { "$it:${sticker.id}" } ?: sticker.id
            val testSuffix = ownerClipId?.let { "clip-$it-${sticker.id}" } ?: sticker.id
            val previewBitmap by produceState<Bitmap?>(initialValue = null, key1 = sticker.assetPath) {
                val path = sticker.assetPath ?: return@produceState
                value = withContext(Dispatchers.IO) { imageCache.get(path) }
            }
            val timelineEnd = timelineDurationMs.coerceAtLeast(1L)
            val start = sticker.startMs.coerceIn(0L, timelineEnd - 1L)
            val rawEnd = if (sticker.endMs == Long.MAX_VALUE) {
                (start + 3000L).coerceAtMost(timelineEnd)
            } else sticker.endMs.coerceIn(start + 1L, timelineEnd)
            var previewStart by remember(itemKey, start, rawEnd) { mutableStateOf(start) }
            var previewEnd by remember(itemKey, start, rawEnd) { mutableStateOf(rawEnd) }
            var dragBaseStart by remember(itemKey) { mutableStateOf(start) }
            var dragBaseEnd by remember(itemKey) { mutableStateOf(rawEnd) }
            var dragAccumulatedPx by remember(itemKey) { mutableFloatStateOf(0f) }
            var bodyDragAccumPx by remember(itemKey) { mutableFloatStateOf(0f) }
            var bodyBaseStart by remember(itemKey) { mutableStateOf(start) }
            var bodyBaseEnd by remember(itemKey) { mutableStateOf(rawEnd) }
            val canSetRangeBody =
                if (ownerClipId == null) onSetStickerRange != null
                else onSetClipStickerRange != null
            val trimScrubAction by rememberUpdatedState(onScrub)
            val trimScrubActiveAction by rememberUpdatedState(onScrubActiveChange)
            // T2b (TR-11): range-edge snap for this sticker (playhead
            // excluded — range drags seek it onto the edge each event).
            val stickerSnapTracker = remember(itemKey) { SnapHapticTracker() }
            // T2b Kilo fix: build the target list once (remembered),
            // not on every drag event.
            val stickerSnapTargets = remember(
                snapEdges, start, rawEnd, markersMs, beatMarkersMs,
                magneticSnapping, snapToBeat, timelineDurationSnapMs
            ) {
                when {
                    magneticSnapping -> buildSnapTargets(
                        edges = snapEdges.filter { it != start && it != rawEnd },
                        playheadMs = 0L,
                        markersMs = markersMs,
                        beatsMs = beatMarkersMs,
                        includeBeats = snapToBeat,
                        durationMs = timelineDurationSnapMs,
                        includePlayhead = false
                    )
                    snapToBeat -> buildSnapTargets(
                        edges = emptyList(),
                        playheadMs = 0L,
                        markersMs = emptyList(),
                        beatsMs = beatMarkersMs,
                        includeBeats = true,
                        durationMs = 0L,
                        includePlayhead = false,
                        includeProjectBounds = false
                    )
                    else -> emptyList()
                }
            }
            // Read through rememberUpdatedState: the range
            // pointerInput blocks are keyed without the snap inputs
            // and would otherwise capture this fun stale (Kilo fix).
            val latestStickerSnapTargets by rememberUpdatedState(stickerSnapTargets)
            fun stickerRangeSnap(rawEdgeMs: Long): SnapResult? {
                val targets = latestStickerSnapTargets
                return if (targets.isEmpty()) null else {
                    resolveSnap(rawEdgeMs, targets, snapThresholdMsFromDp(msToDp))
                }
            }
            val rangeStart = previewStart.coerceIn(0L, timelineEnd - 1L)
            val rangeEnd = previewEnd.coerceIn(rangeStart + 1L, timelineEnd)
            val dur = (rangeEnd - rangeStart).coerceAtLeast(1L)
            val isSelected = sticker.id == selectedStickerId && ownerClipId == selectedStickerOwnerClipId
            val assetName = sticker.assetPath?.substringAfterLast("/")?.substringBeforeLast(".")
            val label = when {
                sticker.name.isNotBlank() -> sticker.name
                !assetName.isNullOrBlank() -> assetName
                else -> sticker.symbolOrUri.take(12)
            }
            val segWidthDp = (dur * msToDp).dp
            val clipKeyframeEditingAvailable = ownerClipId == null ||
                (onMoveClipStickerKeyframe != null && onToggleClipStickerKeyframeAtPlayhead != null)
            val hasKeyframeLane = clipKeyframeEditingAvailable &&
                (isSelected || sticker.keyframes.keyframes.isNotEmpty())
            Box(
                modifier = Modifier
                    .offset(x = (rangeStart * msToDp).dp)
                    .offset(y = ((rowIndices.getOrElse(itemIndex) { 0 }) * STICKER_LANE_ROW_HEIGHT_DP).dp)
                    .width(segWidthDp)
                    .height(STICKER_LANE_ROW_HEIGHT_DP.dp)
                    .testTag("timeline-keyframe-layer-sticker-$testSuffix")
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .width(segWidthDp)
                        .height(32.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .background(
                            Brush.horizontalGradient(
                                if (isSelected) listOf(Color(0xFF5434BD), Color(0xFF7251DB))
                                else listOf(Color(0xFF292460), Color(0xFF49328F))
                            )
                        )
                        .border(
                            width = if (isSelected) 1.5.dp else 1.dp,
                            color = if (isSelected) Color.White else Color(0xFF45D5C5).copy(alpha = 0.75f),
                            shape = RoundedCornerShape(7.dp)
                        )
                        .clickable {
                            if (ownerClipId != null && onSelectClipSticker != null) {
                                onSelectClipSticker(ownerClipId, sticker.id, rangeStart, rangeEnd)
                            } else {
                                onSelectSticker(sticker.id)
                            }
                            // Same as text: tap jumps playhead/preview
                            // to where the item sits.
                            onSeekToKeyframe(rangeStart)
                        }
                        .then(
                            if (canSetRangeBody) {
                                Modifier.pointerInput(
                                    itemKey, msToDp, density.density, timelineEnd,
                                    start, rawEnd
                                ) {
                                    // CapCut segment move: drag the body
                                    // in time, duration preserved.
                                    fun applyBodyDrag() {
                                        val deltaMs = sourceTrimDeltaToMs(
                                            bodyDragAccumPx, msToDp, density.density
                                        )
                                        val spanMs = bodyBaseEnd - bodyBaseStart
                                        var newStart = (bodyBaseStart + deltaMs)
                                            .coerceIn(0L, (timelineEnd - spanMs).coerceAtLeast(0L))
                                        val snapResult = stickerRangeSnap(newStart)
                                        onSnapGuideChange(snapResult?.snappedMs)
                                        if (stickerSnapTracker.onSnapResult(snapResult)) {
                                            onSnapTick()
                                        }
                                        if (snapResult != null) {
                                            newStart = snapResult.snappedMs
                                                .coerceIn(0L, (timelineEnd - spanMs).coerceAtLeast(0L))
                                        }
                                        previewStart = newStart
                                        previewEnd = newStart + spanMs
                                    }
                                    detectDragGestures(
                                        onDragStart = {
                                            bodyDragAccumPx = 0f
                                            bodyBaseStart = rangeStart
                                            bodyBaseEnd = rangeEnd
                                            stickerSnapTracker.reset()
                                            if (ownerClipId != null && onSelectClipSticker != null) {
                                                onSelectClipSticker(
                                                    ownerClipId, sticker.id, rangeStart, rangeEnd
                                                )
                                            } else {
                                                onSelectSticker(sticker.id)
                                            }
                                            onDragSessionStart { step ->
                                                bodyDragAccumPx =
                                                    dragOffsetAfterAutoScroll(bodyDragAccumPx, step)
                                                applyBodyDrag()
                                            }
                                        },
                                        onDrag = { change, dragAmount ->
                                            change.consume()
                                            bodyDragAccumPx += dragAmount.x
                                            applyBodyDrag()
                                        },
                                        onDragEnd = {
                                            onDragSessionEnd()
                                            stickerSnapTracker.reset()
                                            bodyDragAccumPx = 0f
                                            if (previewStart != start || previewEnd != rawEnd) {
                                                if (ownerClipId != null) {
                                                    onSetClipStickerRange?.invoke(
                                                        ownerClipId, sticker.id,
                                                        previewStart, previewEnd
                                                    )
                                                } else {
                                                    onSetStickerRange?.invoke(
                                                        sticker.id, previewStart, previewEnd
                                                    )
                                                }
                                            }
                                        },
                                        onDragCancel = {
                                            onDragSessionEnd()
                                            stickerSnapTracker.reset()
                                            bodyDragAccumPx = 0f
                                            previewStart = start
                                            previewEnd = rawEnd
                                        }
                                    )
                                }
                            } else Modifier
                        )
                        .semantics {
                            contentDescription = "Sticker $label"
                            selected = isSelected
                        }
                        .padding(horizontal = 6.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (previewBitmap != null) {
                            Image(
                                bitmap = previewBitmap!!.asImageBitmap(),
                                contentDescription = null,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.size(16.dp)
                            )
                        } else if (sticker.symbolOrUri.isNotBlank()) {
                            Text(sticker.symbolOrUri, fontSize = 10.sp, maxLines = 1)
                        }
                        Text(
                            text = label,
                            color = Color(0xFFFCE7FF),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Text(
                            laneTimeRangeLabel(rangeStart, rangeEnd),
                            color = Color.White.copy(alpha = 0.85f),
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(Color.Black.copy(alpha = 0.35f))
                                .padding(horizontal = 4.dp, vertical = 1.dp)
                        )
                    }
                }
                // Position keyframe strip (same UX as text keyframes:
                // tap diamond = seek, drag = move, "+" = add at playhead).
                // Always shown for the selected sticker; for others it
                // appears once they have keyframes — a static sticker
                // stays a clean single row.
                if (hasKeyframeLane) {
                    KeyframeDiamondStrip(
                        keyframes = sticker.keyframes.keyframes,
                        spanStartMs = rangeStart,
                        spanDurationMs = dur,
                        stripWidthDp = segWidthDp,
                        msToDp = msToDp,
                        onSeekToKeyframe = { timeMs ->
                            if (ownerClipId != null && onSelectClipSticker != null) {
                                onSelectClipSticker(ownerClipId, sticker.id, rangeStart, rangeEnd)
                            } else {
                                onSelectSticker(sticker.id)
                            }
                            onSeekToKeyframe(timeMs)
                        },
                        onMoveKeyframe = { kfId, newTimeMs ->
                            if (ownerClipId != null) {
                                onMoveClipStickerKeyframe?.invoke(ownerClipId, sticker.id, kfId, newTimeMs)
                            } else {
                                onMoveStickerKeyframe(sticker.id, kfId, newTimeMs)
                            }
                        },
                        accentColor = Color(0xFF45D5C5),
                        showLaneBackground = false,
                        markerTagPrefix = "sticker-$testSuffix",
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("timeline-keyframe-layer-sticker-markers-$testSuffix")
                    )
                }
                val canSetRange = canSetRangeBody
                if (canSetRange) {
                    @Composable
                    fun rangeHandle(isStart: Boolean) {
                        Box(
                            Modifier
                                .align(if (isStart) Alignment.CenterStart else Alignment.CenterEnd)
                                .width(12.dp)
                                .height(22.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(
                                    if (isSelected) Color.White
                                    else Color.White.copy(alpha = 0.35f)
                                )
                                .semantics {
                                    contentDescription = if (isStart) {
                                        "Drag to change sticker start time"
                                    } else {
                                        "Drag to change sticker end time"
                                    }
                                }
                                .pointerInput(itemKey, isStart, msToDp, density.density, timelineEnd, start, rawEnd) {
                                    // T2b: shared application path for
                                    // finger events and auto-scroll steps.
                                    fun applyStickerDrag() {
                                        val deltaMs = sourceTrimDeltaToMs(dragAccumulatedPx, msToDp, density.density)
                                        if (isStart) {
                                            previewStart = (dragBaseStart + deltaMs).coerceIn(0L, dragBaseEnd - 1L)
                                        } else {
                                            previewEnd = (dragBaseEnd + deltaMs).coerceIn(dragBaseStart + 1L, timelineEnd)
                                        }
                                        // T2b (TR-11): live snap of the
                                        // dragged range edge.
                                        val snapResult = stickerRangeSnap(
                                            if (isStart) previewStart else previewEnd
                                        )
                                        onSnapGuideChange(snapResult?.snappedMs)
                                        if (stickerSnapTracker.onSnapResult(snapResult)) {
                                            onSnapTick()
                                        }
                                        if (snapResult != null) {
                                            if (isStart) {
                                                previewStart = snapResult.snappedMs.coerceIn(0L, dragBaseEnd - 1L)
                                            } else {
                                                previewEnd = snapResult.snappedMs.coerceIn(dragBaseStart + 1L, timelineEnd)
                                            }
                                        }
                                        // T2a (TR-3/4): seek to the dragged
                                        // edge (sticker ranges are project
                                        // time) + live duration readout.
                                        trimScrubAction(if (isStart) previewStart else previewEnd)
                                        val newDurationMs = previewEnd - previewStart
                                        laneTrimBubble = LaneTrimBubble(
                                            newDurationMs,
                                            newDurationMs - (dragBaseEnd - dragBaseStart),
                                            isStart,
                                            if (isStart) previewStart else previewEnd,
                                            rowIndices.getOrElse(itemIndex) { 0 } * 28 - 20
                                        )
                                    }
                                    detectDragGestures(
                                        onDragStart = {
                                            dragAccumulatedPx = 0f
                                            dragBaseStart = rangeStart
                                            dragBaseEnd = rangeEnd
                                            if (ownerClipId != null && onSelectClipSticker != null) {
                                                onSelectClipSticker(
                                                    ownerClipId, sticker.id, rangeStart, rangeEnd
                                                )
                                            } else {
                                                onSelectSticker(sticker.id)
                                            }
                                            stickerSnapTracker.reset()
                                            trimScrubActiveAction(true)
                                            onDragSessionStart { step ->
                                                dragAccumulatedPx =
                                                    dragOffsetAfterAutoScroll(dragAccumulatedPx, step)
                                                applyStickerDrag()
                                            }
                                        },
                                        onDrag = { change, dragAmount ->
                                            change.consume()
                                            dragAccumulatedPx += dragAmount.x
                                            applyStickerDrag()
                                        },
                                        onDragEnd = {
                                            val finalStart = previewStart.coerceIn(0L, timelineEnd - 1L)
                                            val finalEnd = previewEnd.coerceIn(finalStart + 1L, timelineEnd)
                                            // Final seek to the edge, then exit scrub mode.
                                            trimScrubAction(if (isStart) finalStart else finalEnd)
                                            trimScrubActiveAction(false)
                                            onDragSessionEnd()
                                            stickerSnapTracker.reset()
                                            laneTrimBubble = null
                                            dragAccumulatedPx = 0f
                                            if (finalStart != start || finalEnd != rawEnd) {
                                                if (ownerClipId != null) {
                                                    onSetClipStickerRange?.invoke(ownerClipId, sticker.id, finalStart, finalEnd)
                                                } else {
                                                    onSetStickerRange?.invoke(sticker.id, finalStart, finalEnd)
                                                }
                                            }
                                        },
                                        onDragCancel = {
                                            trimScrubActiveAction(false)
                                            onDragSessionEnd()
                                            stickerSnapTracker.reset()
                                            laneTrimBubble = null
                                            dragAccumulatedPx = 0f
                                            previewStart = start
                                            previewEnd = rawEnd
                                        }
                                    )
                                }
                                .testTag("timeline-sticker-range-handle-${if (isStart) "start" else "end"}-$testSuffix")
                        )
                    }
                    rangeHandle(isStart = true)
                    rangeHandle(isStart = false)
                }
            }
        }
    }
    // T2a (TR-4): duration bubble above the dragged edge, at lane level
    // (outside the lane's clipped content box).
    laneTrimBubble?.let { bubble ->
        TrimDurationBubble(
            durationMs = bubble.durationMs,
            deltaMs = bubble.deltaMs,
            anchorLeft = trimBubbleAnchorLeft(
                bubble.edgeMs * msToDp * density.density,
                visibleWindowProvider(),
                isStartEdge = bubble.isStartEdge
            ),
            modifier = Modifier
                .offset(x = (bubble.edgeMs * msToDp).dp, y = bubble.topYDp.dp)
                .zIndex(50f)
        )
    }
    }
}

/**
 * FX lane (mockup): one tappable segment per applied filter / FX /
 * adjustment — e.g. "Bright −5 · Contrast · 14 FX". Tapping a segment
 * opens the matching panel. The caller renders this lane ONLY when
 * something is applied, so there is no empty branch.
 */
@Composable
private fun TimelineFxTrack(
    activeFxId: String?,
    activeFilterId: String?,
    filterIntensity: Float,
    adjustments: VideoAdjustments,
    fxIntensity: Float,
    durationMs: Long,
    msToDp: Float,
    fxKeyframes: List<Keyframe> = emptyList(),
    onSeekToKeyframe: (Long) -> Unit = {},
    onOpenFilter: () -> Unit = {},
    onOpenFxPanel: () -> Unit = {},
    onOpenAdjust: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val adjSummary = remember(adjustments) { adjustmentsSummary(adjustments) }
    val hasAdjustments = adjSummary.isNotEmpty()
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(4.dp))
            .background(EditorPalette.Timeline.canvas)
            .padding(horizontal = 4.dp, vertical = 2.dp)
    ) {
        Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {

                if (!activeFilterId.isNullOrBlank()) {
                    FxSegment(
                        text = "${prettifyId(activeFilterId)} ${(filterIntensity.coerceIn(0f, 1f) * 100).toInt()}%",
                        onClick = onOpenFilter,
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                }
                if (!activeFxId.isNullOrBlank()) {
                    FxSegment(
                        text = "${prettifyId(activeFxId)} ${(fxIntensity.coerceIn(0f, 1f) * 100).toInt()}%",
                        onClick = onOpenFxPanel,
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                }
                if (hasAdjustments) {
                    FxSegment(
                        text = adjSummary,
                        onClick = onOpenAdjust,
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                }
                // Round-2: no "+" / "x" chips on the FX lane
                // (Prince, 10 Dec 2026). Adding FX lives in the
                // bottom-bar FX / Filters tools; tapping a segment
                // still opens its panel, where "Original" clears
                // FX/filter and Adjust has its own reset.
            }

            // Keyframe lane for the selected clip (drives filter/effect
            // intensity). Diamonds are indicators: tap to seek. Adding
            // a keyframe lives in the transport diamond button.
            if (fxKeyframes.isNotEmpty()) {
                val trackWidthDp = (durationMs * msToDp).dp
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .background(EditorPalette.Timeline.textLane)
                ) {
                    fxKeyframes.forEach { kf ->
                        val frac = (kf.timeMs.toFloat() / durationMs.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
                        val diamondXdp = (frac * trackWidthDp.value).dp - 4.dp
                        Box(
                            modifier = Modifier
                                .offset(x = diamondXdp)
                                .size(8.dp)
                                .graphicsLayer { rotationZ = 45f }
                                .background(EditorPalette.NeonAmber, RoundedCornerShape(1.dp))
                                .border(0.5.dp, Color.White.copy(alpha = 0.7f), RoundedCornerShape(1.dp))
                                .clickable { onSeekToKeyframe(kf.timeMs) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FxSegment(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(7.dp))
            .background(
                Brush.horizontalGradient(
                    listOf(
                        Color(0xFF5124A8).copy(alpha = 0.88f),
                        Color(0xFF147B84).copy(alpha = 0.72f)
                    )
                )
            )
            .clickable(onClick = onClick)
            .semantics { contentDescription = "Effect $text" }
            .padding(horizontal = 8.dp, vertical = 2.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                Icons.Default.AutoAwesome,
                contentDescription = null,
                tint = Color(0xFFFFD166),
                modifier = Modifier.size(12.dp)
            )
            Text(
                text = text,
                color = Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private fun prettifyId(id: String): String =
    id.replace("_", " ").replaceFirstChar { it.uppercase() }

private fun formatAdjValue(v: Float): String {
    val pct = (v * 100).toInt()
    return if (pct > 0) "+$pct" else "$pct"
}

/**
 * Compact "Bright −5 · Contrast · 14 FX"-style summary of every non-default
 * adjustment, for the FX lane segment (mockup).
 */
private fun adjustmentsSummary(a: VideoAdjustments): String {
    val parts = mutableListOf<String>()
    if (a.brightness != 0f) parts += "Bright ${formatAdjValue(a.brightness)}"
    if (a.contrast != 1f) parts += "Contrast"
    if (a.saturation != 1f) parts += "Sat"
    if (a.exposure != 0f) parts += "Exp ${formatAdjValue(a.exposure)}"
    if (a.highlights != 0f) parts += "High ${formatAdjValue(a.highlights)}"
    if (a.shadows != 0f) parts += "Shad ${formatAdjValue(a.shadows)}"
    if (a.temperature != 0f) parts += "Temp ${formatAdjValue(a.temperature)}"
    if (a.tint != 0f) parts += "Tint ${formatAdjValue(a.tint)}"
    if (a.hdr != 0f) parts += "HDR"
    if (a.brilliance != 0f) parts += "Brill ${formatAdjValue(a.brilliance)}"
    if (a.sharpness != 0f) parts += "Sharp ${formatAdjValue(a.sharpness)}"
    if (a.vignette != 0f) parts += "Vig ${formatAdjValue(a.vignette)}"
    if (a.grain != 0f) parts += "Grain"
    if (a.fade != 0f) parts += "Fade"
    if (a.lightness != 0f) parts += "Light ${formatAdjValue(a.lightness)}"
    if (a.whites != 0f) parts += "Whites ${formatAdjValue(a.whites)}"
    if (a.blacks != 0f) parts += "Blacks ${formatAdjValue(a.blacks)}"
    if (a.hue != 0f) parts += "Hue ${formatAdjValue(a.hue)}"
    if (a.clarity != 0f) parts += "Clarity"
    if (a.denoise != 0f) parts += "Denoise"
    if (a.vibrance != 0f) parts += "Vibrance"
    if (parts.isEmpty()) return ""
    val shown = parts.take(3).joinToString(" · ")
    val suffix = if (parts.size > 3) " · +${parts.size - 3}" else " · ${parts.size} FX"
    return shown + suffix
}

/**
 * A1/A2 audio lane — rendered ONLY when it holds tracks (the caller
 * gates on it). Waveforms appear only after actual PCM analysis is available. Every
 * audio track gets its own row so added audio is actually present
 * and manageable in the timeline.
 */
/**
 * Phase 4: per-track waveform. Decodes the track's own audio (real PCM via
 * MediaAnalyzer, cached) instead of reusing the video clip's waveform.
 * Remains blank until this track's own PCM decode lands — never synthetic.
 */
@Composable
private fun rememberTrackWaveform(track: AudioTrack, fallback: FloatArray): FloatArray {
    val context = LocalContext.current
    var samples by remember(track.uri, track.trimStartMs, track.trimEndMs) {
        mutableStateOf(
            TrackWaveformCache.peek(track.uri, track.trimStartMs, track.trimEndMs) ?: fallback
        )
    }
    LaunchedEffect(track.uri, track.trimStartMs, track.trimEndMs) {
        TrackWaveformCache.get(context, track.uri, track.trimStartMs, track.trimEndMs)
            ?.let { samples = it }
    }
    return samples
}

@Composable
private fun TimelineAudioTrack(
    audioTracks: List<AudioTrack>,
    durationMs: Long,
    msToDp: Float,
    // Lane-level mute (original-video A0 only); per-track mute is
    // combined with this inside each row.
    laneMuted: Boolean = false,
    beatMarkersMs: List<Long>,
    beatMarkersByTrackUri: Map<String, List<Long>> = emptyMap(),
    snapToBeat: Boolean,
    // T2b (MV-5/MV-11): live snap + auto-scroll plumbing, forwarded to rows.
    snapEdges: List<Long> = emptyList(),
    markersMs: List<Long> = emptyList(),
    magneticSnapping: Boolean = true,
    onSnapGuideChange: (Long?) -> Unit = {},
    onSnapTick: () -> Unit = {},
    onDragSessionStart: ((Float) -> Unit) -> Unit = {},
    onDragSessionEnd: () -> Unit = {},
    // Playhead provider (read in draw phase only): passing the ticking
    // Long recomposed every audio row on every playhead tick just to
    // re-tint 120 waveform boxes.
    playheadMsProvider: () -> Long = { 0L },
    selectedAudioTrackId: String? = null,
    onSelectAudioTrack: (String) -> Unit = {},
    onMoveAudioTrack: (trackId: String, startTimeMs: Long) -> Unit = { _, _ -> },
    onTrimAudioTrack: (trackId: String, trimStartMs: Long, trimEndMs: Long, startTimeMs: Long) -> Unit = { _, _, _, _ -> },
    // T2a (TR-3): edge-trim drags seek the preview to the dragged edge.
    onScrub: (Long) -> Unit = {},
    onScrubActiveChange: (Boolean) -> Unit = {},
    // T2a (TR-4): visible window (lane-local px) for bubble clamping.
    visibleWindowProvider: () -> Pair<Int, Int> = { 0 to 0 },
    modifier: Modifier = Modifier
) {
    val samples = FloatArray(0)
    val density = LocalDensity.current.density
    // A track is selected only after a user tap. Highlighting the first row
    // without updating EditorState made the UI look selected while its
    // contextual actions still targeted the global tools.
    val effectiveSelectedId = selectedAudioTrackId
    // T2a (TR-4): bubble hoisted to the lane root, outside the clipped
    // lane column (Kilo review, PR #373).
    var laneTrimBubble by remember { mutableStateOf<LaneTrimBubble?>(null) }

    Box(modifier = modifier) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(4.dp))
            .background(EditorPalette.Timeline.audioLane)
            .padding(vertical = 3.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {

        audioTracks.forEachIndexed { trackIndex, track ->
            val isSelected = track.id == effectiveSelectedId
            // Phase 4: each track paints its OWN decoded waveform
            // (falls back to the shared clip waveform while decoding).
            val trackSamples = rememberTrackWaveform(track, samples)
            val sourceStartMs = track.trimStartMs.coerceAtLeast(0L)
            val sourceEndMs = track.trimEndMs.takeIf { it > sourceStartMs } ?: track.sourceEndMs
            val trackBeatMarkersMs = beatMarkersByTrackUri[track.uri].orEmpty()
                .filter { it >= sourceStartMs && it < sourceEndMs }
                .map { it - sourceStartMs }
            AudioTrackLaneRow(
                track = track,
                isSelected = isSelected,
                samples = trackSamples,
                durationMs = durationMs,
                playheadMsProvider = playheadMsProvider,
                beatMarkersMs = trackBeatMarkersMs,
                snapToBeat = snapToBeat,
                snapCandidatesMs = beatMarkersMs,
                snapEdges = snapEdges,
                markersMs = markersMs,
                magneticSnapping = magneticSnapping,
                onSnapGuideChange = onSnapGuideChange,
                onSnapTick = onSnapTick,
                onDragSessionStart = onDragSessionStart,
                onDragSessionEnd = onDragSessionEnd,
                isMuted = laneMuted || track.isMuted,
                onSelect = { onSelectAudioTrack(track.id) },
                msToDp = msToDp,
                onMove = onMoveAudioTrack,
                onTrim = onTrimAudioTrack,
                onScrub = onScrub,
                onScrubActiveChange = onScrubActiveChange,
                onTrimBubble = { bubble ->
                    laneTrimBubble = bubble?.copy(
                        topYDp = 3 + trackIndex * (AUDIO_TRACK_ITEM_HEIGHT_DP + 3) - 20
                    )
                },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
    // T2a (TR-4): duration bubble above the dragged edge, at lane level.
    laneTrimBubble?.let { bubble ->
        TrimDurationBubble(
            durationMs = bubble.durationMs,
            deltaMs = bubble.deltaMs,
            anchorLeft = trimBubbleAnchorLeft(
                bubble.edgeMs * msToDp * density,
                visibleWindowProvider(),
                isStartEdge = bubble.isStartEdge
            ),
            modifier = Modifier
                .offset(x = (bubble.edgeMs * msToDp).dp, y = bubble.topYDp.dp)
                .zIndex(50f)
        )
    }
    }
}

/**
 * One audio-track row inside the A1 lane: kind colour strip, name,
 * mini waveform, mute badge. Tapping selects the track (white border),
 * switching the quick actions to the audio tools for that track.
 */
@Composable
private fun AudioTrackLaneRow(
    track: AudioTrack,
    isSelected: Boolean,
    samples: FloatArray,
    durationMs: Long,
    playheadMsProvider: () -> Long = { 0L },
    beatMarkersMs: List<Long>,
    snapToBeat: Boolean,
    snapCandidatesMs: List<Long>,
    // T2b (MV-5/MV-6/MV-11): live snap + guide/haptics + auto-scroll.
    snapEdges: List<Long> = emptyList(),
    markersMs: List<Long> = emptyList(),
    magneticSnapping: Boolean = true,
    onSnapGuideChange: (Long?) -> Unit = {},
    onSnapTick: () -> Unit = {},
    onDragSessionStart: ((Float) -> Unit) -> Unit = {},
    onDragSessionEnd: () -> Unit = {},
    isMuted: Boolean,
    onSelect: () -> Unit,
    msToDp: Float,
    onMove: (trackId: String, startTimeMs: Long) -> Unit,
    onTrim: (trackId: String, trimStartMs: Long, trimEndMs: Long, startTimeMs: Long) -> Unit,
    // T2a (TR-3): edge-trim drags seek the preview to the dragged edge's
    // project time; body (MOVE) drags do not seek.
    onScrub: (Long) -> Unit = {},
    onScrubActiveChange: (Boolean) -> Unit = {},
    // T2a (TR-4): bubble state is hoisted to the lane (null clears it);
    // topYDp is filled in by the lane, which knows the row index.
    onTrimBubble: (LaneTrimBubble?) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val accent = if (track.kind != AudioTrack.Kind.MUSIC) Color(0xFF26D7C8) else Color(0xFFA17AFF)
    val density = LocalDensity.current
    var transientDxPx by remember(track.id) { mutableFloatStateOf(0f) }
    var gestureMode by remember(track.id) { mutableStateOf(AudioBlockGesture.NONE) }
    // T2b: playhead captured at drag start (provider read in the drag
    // callback, never during composition) + snap haptic tracker.
    var dragPlayheadMs by remember(track.id) { mutableStateOf(0L) }
    val audioSnapTracker = remember(track.id) { SnapHapticTracker() }
    val trimScrubAction by rememberUpdatedState(onScrub)
    val trimScrubActiveAction by rememberUpdatedState(onScrubActiveChange)
    val sourceEnd = track.sourceEndMs.coerceAtLeast(1L)
    val initialTrimStart = track.trimStartMs.coerceIn(0L, sourceEnd - 1L)
    val initialTrimEnd = track.trimEndMs.coerceIn(initialTrimStart + 1L, sourceEnd)
    val initialStart = track.startTimeMs.coerceAtLeast(0L)
    val deltaMs = (transientDxPx / (msToDp * density.density)).roundToInt().toLong()
    // T2b (MV-5/TR-11): ALL audio snap paths now go through the shared
    // resolver with a zoom-scaled 12dp threshold — replacing the
    // beat-only snapToBeatTime / snapAudioMoveStart application. The
    // full target set (magnetic on) is clip edges + markers + playhead
    // + beats (if enabled) + project bounds; beat-only when magnetic is
    // off; empty (bypass) when both toggles are off (MS-4).
    val snapThresholdMs = snapThresholdMsFromDp(msToDp)
    val initialSpanMs = initialTrimEnd - initialTrimStart
    val audioSnapTargets = remember(
        snapEdges, markersMs, snapCandidatesMs, snapToBeat, magneticSnapping,
        dragPlayheadMs, durationMs, initialStart, initialSpanMs
    ) {
        when {
            magneticSnapping -> buildSnapTargets(
                edges = snapEdges.filter { it != initialStart && it != initialStart + initialSpanMs },
                playheadMs = dragPlayheadMs,
                markersMs = markersMs,
                beatsMs = snapCandidatesMs,
                includeBeats = snapToBeat,
                durationMs = durationMs
            )
            snapToBeat -> buildSnapTargets(
                edges = emptyList(),
                playheadMs = 0L,
                markersMs = emptyList(),
                beatsMs = snapCandidatesMs,
                includeBeats = true,
                durationMs = 0L,
                includePlayhead = false,
                includeProjectBounds = false
            )
            else -> emptyList()
        }
    }
    val audioTrimTargets = remember(audioSnapTargets) {
        audioSnapTargets.filter { it.kind != SnapTargetKind.PLAYHEAD }
    }
    val latestAudioSnapTargets by rememberUpdatedState(audioSnapTargets)
    val latestAudioTrimTargets by rememberUpdatedState(audioTrimTargets)
    val requestedHeadRaw = (initialTrimStart + deltaMs).coerceIn(0L, (initialTrimEnd - 250L).coerceAtLeast(0L))
    val rawHeadTimelineStart = AudioTrackPlacement.timelineStartAfterHeadTrim(track, requestedHeadRaw)
    // Trim resolutions exclude the playhead target (the trim seek moves
    // it onto the edge every event — see buildSnapTargets).
    val leftSnapResult = if (gestureMode == AudioBlockGesture.LEFT) {
        resolveSnap(rawHeadTimelineStart, audioTrimTargets, snapThresholdMs)
    } else null
    val requestedHead = if (gestureMode == AudioBlockGesture.LEFT) {
        val snappedTimelineStart = leftSnapResult?.snappedMs ?: rawHeadTimelineStart
        (requestedHeadRaw + snappedTimelineStart - rawHeadTimelineStart)
            .coerceIn(0L, (initialTrimEnd - 250L).coerceAtLeast(0L))
    } else requestedHeadRaw
    val headPreview = if (gestureMode == AudioBlockGesture.LEFT) AudioTrackPlacement.trimmed(
        track, requestedHead, initialTrimEnd, AudioTrackPlacement.timelineStartAfterHeadTrim(track, requestedHead)
    ) else null
    val rawMoveStart = (initialStart + deltaMs).coerceAtLeast(0L)
    val moveSnapResult = if (gestureMode == AudioBlockGesture.MOVE) {
        resolveMoveSnap(rawMoveStart, initialSpanMs, audioSnapTargets, snapThresholdMs)
    } else null
    val previewStart = when (gestureMode) {
        AudioBlockGesture.MOVE -> moveSnapResult?.snappedStartMs ?: rawMoveStart
        AudioBlockGesture.LEFT -> headPreview!!.startTimeMs
        else -> initialStart
    }
    val previewTrimStart = if (gestureMode == AudioBlockGesture.LEFT) {
        headPreview!!.trimStartMs
    } else initialTrimStart
    val rawPreviewTrimEnd = (initialTrimEnd + deltaMs)
        .coerceIn(previewTrimStart + 250L, sourceEnd.coerceAtLeast(previewTrimStart + 250L))
    val rawRightTimelineEnd = initialStart + (rawPreviewTrimEnd - initialTrimStart)
    val rightSnapResult = if (gestureMode == AudioBlockGesture.RIGHT) {
        resolveSnap(rawRightTimelineEnd, audioTrimTargets, snapThresholdMs)
    } else null
    val previewTrimEnd = if (gestureMode == AudioBlockGesture.RIGHT) {
        val snappedTimelineEnd = rightSnapResult?.snappedMs ?: rawRightTimelineEnd
        (rawPreviewTrimEnd + snappedTimelineEnd - rawRightTimelineEnd)
            .coerceIn(previewTrimStart + 250L, sourceEnd.coerceAtLeast(previewTrimStart + 250L))
    } else initialTrimEnd
    // T2b (MV-6): guide line + haptic tick as a side effect of the
    // composition-computed snap, only while a drag is active.
    val activeSnapTarget = moveSnapResult?.target ?: leftSnapResult?.target ?: rightSnapResult?.target
    LaunchedEffect(gestureMode, activeSnapTarget?.key) {
        if (gestureMode == AudioBlockGesture.NONE) return@LaunchedEffect
        onSnapGuideChange(activeSnapTarget?.timeMs)
        val asResult = activeSnapTarget?.let { SnapResult(it.timeMs, it) }
        if (audioSnapTracker.onSnapResult(asResult)) onSnapTick()
    }
    val latestPreviewStart by rememberUpdatedState(previewStart)
    val latestDisplayedSpanForSeek by rememberUpdatedState((previewTrimEnd - previewTrimStart).coerceAtLeast(250L))
    val displayedSpanMs = (previewTrimEnd - previewTrimStart).coerceAtLeast(250L)
    val displayedWidth = (displayedSpanMs * msToDp).dp
    val visibleBeatMarkersMs = remember(beatMarkersMs, previewTrimStart, initialTrimStart, displayedSpanMs) {
        val trimShiftMs = previewTrimStart - initialTrimStart
        beatMarkersMs.map { it - trimShiftMs }.filter { it in 0L..displayedSpanMs }
    }

    Box(modifier = modifier.height(AUDIO_TRACK_ITEM_HEIGHT_DP.dp)) {
        Box(
            modifier = Modifier
                .offset(x = (previewStart * msToDp).dp)
                .width(displayedWidth)
                .fillMaxHeight()
                .padding(vertical = 3.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(if (isSelected) Color(0xFF102A35) else Color(0xFF101D2B))
                .border(if (isSelected) 1.5.dp else 1.dp, if (isSelected) EditorPalette.NeonCyan else accent.copy(alpha = 0.55f), RoundedCornerShape(6.dp))
                .testTag("timeline-audio-track-${track.id}")
                .semantics { selected = isSelected }
                .clickable(onClick = onSelect)
                .pointerInput(track, msToDp, snapToBeat, snapCandidatesMs) {
                    detectDragGestures(
                        onDragStart = { down ->
                            onSelect()
                            val edgePx = 14.dp.toPx()
                            gestureMode = when {
                                down.x <= edgePx -> AudioBlockGesture.LEFT
                                down.x >= size.width - edgePx -> AudioBlockGesture.RIGHT
                                else -> AudioBlockGesture.MOVE
                            }
                            transientDxPx = 0f
                            // T2b: capture the playhead for move-snap
                            // targets + start the edge auto-scroll
                            // session (the step folds consumed scroll
                            // into transientDxPx; the composition-derived
                            // preview follows automatically).
                            dragPlayheadMs = playheadMsProvider()
                            audioSnapTracker.reset()
                            onDragSessionStart { step ->
                                transientDxPx = dragOffsetAfterAutoScroll(transientDxPx, step)
                            }
                            // T2a (TR-3): only EDGE trims enter scrub mode.
                            if (gestureMode != AudioBlockGesture.MOVE) {
                                trimScrubActiveAction(true)
                            }
                        },
                        onDrag = { change, amount ->
                            change.consume()
                            transientDxPx += amount.x
                            // T2a (TR-3) + T2b: live seek to the dragged
                            // edge's project time, read from the latest
                            // SNAPPED composition preview (one event of
                            // lag at most): head edge = preview start,
                            // tail edge = preview start + preview span.
                            when (gestureMode) {
                                AudioBlockGesture.LEFT -> {
                                    trimScrubAction(latestPreviewStart)
                                    onTrimBubble(
                                        LaneTrimBubble(
                                            latestDisplayedSpanForSeek,
                                            latestDisplayedSpanForSeek - (initialTrimEnd - initialTrimStart),
                                            true,
                                            latestPreviewStart,
                                            0
                                        )
                                    )
                                }
                                AudioBlockGesture.RIGHT -> {
                                    val edge = latestPreviewStart + latestDisplayedSpanForSeek
                                    trimScrubAction(edge)
                                    onTrimBubble(
                                        LaneTrimBubble(
                                            latestDisplayedSpanForSeek,
                                            latestDisplayedSpanForSeek - (initialTrimEnd - initialTrimStart),
                                            false,
                                            edge,
                                            0
                                        )
                                    )
                                }
                                else -> Unit
                            }
                        },
                        onDragEnd = {
                            // T2b: commit recomputed fresh from the
                            // accumulated offset through the resolver
                            // (latest target lists via rememberUpdatedState).
                            val changeMs = (transientDxPx / (msToDp * density.density)).roundToInt().toLong()
                            val commitThresholdMs = snapThresholdMsFromDp(msToDp)
                            var commitEdgeMs: Long? = null
                            when (gestureMode) {
                                AudioBlockGesture.MOVE -> onMove(
                                    track.id,
                                    resolveMoveSnap(
                                        (initialStart + changeMs).coerceAtLeast(0L),
                                        initialTrimEnd - initialTrimStart,
                                        latestAudioSnapTargets,
                                        commitThresholdMs
                                    )?.snappedStartMs
                                        ?: (initialStart + changeMs).coerceAtLeast(0L)
                                )
                                AudioBlockGesture.LEFT -> {
                                    val rawSourceStart = (initialTrimStart + changeMs).coerceIn(0L, (initialTrimEnd - 250L).coerceAtLeast(0L))
                                    val rawTimelineStart = AudioTrackPlacement.timelineStartAfterHeadTrim(track, rawSourceStart)
                                    val snappedTimelineStart = resolveSnap(rawTimelineStart, latestAudioTrimTargets, commitThresholdMs)?.snappedMs ?: rawTimelineStart
                                    val sourceStart = (rawSourceStart + snappedTimelineStart - rawTimelineStart)
                                        .coerceIn(0L, (initialTrimEnd - 250L).coerceAtLeast(0L))
                                    val timelineStart = AudioTrackPlacement.timelineStartAfterHeadTrim(track, sourceStart)
                                    commitEdgeMs = timelineStart
                                    onTrim(track.id, sourceStart, initialTrimEnd, timelineStart)
                                }
                                AudioBlockGesture.RIGHT -> {
                                    val rawSourceEnd = (initialTrimEnd + changeMs).coerceIn(initialTrimStart + 250L, sourceEnd.coerceAtLeast(initialTrimStart + 250L))
                                    val rawTimelineEnd = initialStart + (rawSourceEnd - initialTrimStart)
                                    val snappedTimelineEnd = resolveSnap(rawTimelineEnd, latestAudioTrimTargets, commitThresholdMs)?.snappedMs ?: rawTimelineEnd
                                    val sourceEndMs = (rawSourceEnd + snappedTimelineEnd - rawTimelineEnd)
                                        .coerceIn(initialTrimStart + 250L, sourceEnd.coerceAtLeast(initialTrimStart + 250L))
                                    commitEdgeMs = initialStart + (sourceEndMs - initialTrimStart)
                                    onTrim(track.id, initialTrimStart, sourceEndMs, initialStart)
                                }
                                AudioBlockGesture.NONE -> Unit
                            }
                            // T2a (TR-3): final seek to the committed
                            // (snapped) edge, then exit scrub mode.
                            commitEdgeMs?.let { trimScrubAction(it) }
                            if (gestureMode == AudioBlockGesture.LEFT ||
                                gestureMode == AudioBlockGesture.RIGHT
                            ) {
                                trimScrubActiveAction(false)
                            }
                            onDragSessionEnd()
                            audioSnapTracker.reset()
                            onTrimBubble(null)
                            transientDxPx = 0f
                            gestureMode = AudioBlockGesture.NONE
                        },
                        onDragCancel = {
                            if (gestureMode == AudioBlockGesture.LEFT ||
                                gestureMode == AudioBlockGesture.RIGHT
                            ) {
                                trimScrubActiveAction(false)
                            }
                            onDragSessionEnd()
                            audioSnapTracker.reset()
                            onTrimBubble(null)
                            transientDxPx = 0f
                            gestureMode = AudioBlockGesture.NONE
                        }
                    )
                }
        ) {
            AudioWaveformBars(
                samples = samples,
                durationMs = displayedSpanMs,
                playheadMsProvider = { (playheadMsProvider() - previewStart).coerceAtLeast(0L) },
                beatMarkersMs = visibleBeatMarkersMs,
                isMuted = isMuted,
                barColor = accent,
                modifier = Modifier.fillMaxSize().padding(horizontal = 6.dp, vertical = 4.dp)
            )
            Row(
                modifier = Modifier.align(Alignment.CenterStart).padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(Icons.Default.MusicNote, contentDescription = null, tint = accent, modifier = Modifier.size(12.dp))
                Text(track.name.ifBlank { "Audio" }, color = EditorPalette.Timeline.laneText, fontSize = 10.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 110.dp))
                if (track.isMuted) Icon(Icons.Default.VolumeOff, contentDescription = "Muted", tint = EditorPalette.TextTertiary, modifier = Modifier.size(12.dp))
            }
            Box(Modifier.align(Alignment.CenterStart).width(14.dp).fillMaxHeight().background(accent.copy(alpha = 0.65f)))
            Box(Modifier.align(Alignment.CenterEnd).width(14.dp).fillMaxHeight().background(accent.copy(alpha = 0.65f)))
        }

    }
}

private enum class AudioBlockGesture { NONE, MOVE, LEFT, RIGHT }

/** Snap whichever edge of a moved audio clip is closest to a beat. */
private fun snapAudioMoveStart(
    rawStartMs: Long,
    clipSpanMs: Long,
    beatsMs: List<Long>,
    enabled: Boolean,
    thresholdMs: Long
): Long {
    if (!enabled || beatsMs.isEmpty()) return rawStartMs
    val rawEndMs = rawStartMs + clipSpanMs
    var bestStart = rawStartMs
    var bestDistance = thresholdMs
    var found = false
    for (beatMs in beatsMs) {
        if (beatMs < 0L) continue
        val startDistance = if (beatMs >= rawStartMs) beatMs - rawStartMs else rawStartMs - beatMs
        if (startDistance <= bestDistance && (!found || startDistance < bestDistance)) {
            bestStart = beatMs
            bestDistance = startDistance
            found = true
        }
        val endDistance = if (beatMs >= rawEndMs) beatMs - rawEndMs else rawEndMs - beatMs
        if (endDistance <= bestDistance && (!found || endDistance < bestDistance)) {
            bestStart = (beatMs - clipSpanMs).coerceAtLeast(0L)
            bestDistance = endDistance
            found = true
        }
    }
    return bestStart.coerceAtLeast(0L)
}

/**
 * Shared waveform bar renderer used by the A1 lane rows: full-width bars
 * with played-progress tinting and beat-marker highlights.
 *
 * Drawn in ONE Canvas (draw phase), not 120 Box composables: the old
 * Row-of-Boxes recomposed 120 composables on every playhead tick per
 * audio row (1200+ compositions/sec), and the per-bar beat scan was
 * O(bars × markers) inside composition. The playhead is read in the
 * draw phase (redraw on ticks, never recomposition); beat bars are
 * precomputed once per marker set.
 */
@Composable
private fun AudioWaveformBars(
    samples: FloatArray,
    durationMs: Long,
    playheadMsProvider: () -> Long = { 0L },
    beatMarkersMs: List<Long>,
    isMuted: Boolean,
    barColor: Color = EditorPalette.NeonCyan,
    modifier: Modifier = Modifier
) {
    val theme = ApexThemeTokens.current
    // Beat bars: the old per-bar window check (±1.2 bar widths) lit up
    // to ~3 bars per marker — precompute the same set once here.
    val beatBars = remember(beatMarkersMs, durationMs) {
        val count = 120
        val out = mutableSetOf<Int>()
        for (beatMs in beatMarkersMs) {
            val center = (beatMs.toFloat() / durationMs.toFloat().coerceAtLeast(1f) * count).toInt()
            for (d in -1..1) out.add((center + d).coerceIn(0, count - 1))
        }
        out
    }
    val beatFractions = remember(beatMarkersMs, durationMs) {
        val safeDuration = durationMs.coerceAtLeast(1L)
        beatMarkersMs.filter { it in 0L..safeDuration }
            .map { it.toFloat() / safeDuration.toFloat() }
    }
    Canvas(modifier = modifier) {
        val barCount = 120
        // Draw-phase read: re-draws on playhead ticks, never recomposes.
        val progress = (playheadMsProvider().toFloat() / durationMs.toFloat().coerceAtLeast(1f))
            .coerceIn(0f, 1f)
        val slotW = size.width / barCount
        val barW = 2.dp.toPx()
        val radius = 1.dp.toPx()
        if (samples.isNotEmpty()) {
            for (i in 0 until barCount) {
                val barFrac = i.toFloat() / barCount.toFloat()
                val sampleIdx = (barFrac * (samples.size - 1)).toInt().coerceIn(samples.indices)
                val amp = samples[sampleIdx].coerceIn(0f, 1.0f)
                val barH = size.height * amp
                val x = i * slotW + (slotW - barW) / 2f
                val color = when {
                    isMuted -> Color(0xFF64748B)
                    i in beatBars -> theme.primary
                    barFrac <= progress -> Color(0xFF225E65)
                    else -> Color(0xFF26D7C8).copy(alpha = 0.9f)
                }
                drawRoundRect(
                    color = color,
                    topLeft = Offset(x, (size.height - barH) / 2f),
                    size = Size(barW, barH),
                    cornerRadius = CornerRadius(radius, radius)
                )
            }
        }
        val dotRadius = 2.5.dp.toPx().coerceAtMost(size.height / 4f)
        val dotY = 3.5.dp.toPx().coerceAtMost(size.height / 2f)
        beatFractions.forEach { fraction ->
            drawCircle(
                color = Color(0xFF7AF3FF).copy(alpha = 0.35f),
                radius = dotRadius * 1.65f,
                center = Offset(fraction * size.width, dotY)
            )
            drawCircle(
                color = Color(0xFFBDFBFF),
                radius = dotRadius,
                center = Offset(fraction * size.width, dotY)
            )
        }
    }
}

/**
 * Unified Vertical Playhead line with Floating Timecode Badge.
 */
@Composable
private fun TimelinePlayhead(
    playheadX: Dp,
    playheadMs: Long,
    onScrub: (Long) -> Unit,
    msToDp: Float,
    isSnapped: Boolean = false,
    brightLine: Boolean = false,
    modifier: Modifier = Modifier
) {
    // A fine white cursor with a cyan locator cap; seeking stays on the ruler.
    // Playhead-centric (PH-4/RU-7): bright white full-height line with a
    // proper ruler-band cap, so the line is visible on the dark canvas.
    Box(
        modifier = modifier
            .offset(x = playheadX - 1.dp)
            .width(PremiumTokens.V2PlayheadWidth)
            .fillMaxHeight()
            .zIndex(200f)
            .background(
                if (isSnapped) Color(0xFF00A99D) else Color.White
            )
    ) {
        Box(Modifier.align(Alignment.TopCenter)
            .size(if (brightLine) 12.dp else 8.dp, if (brightLine) 8.dp else 5.dp)
            .background(
                if (brightLine && !isSnapped) Color.White else Color(0xFF00A99D),
                RoundedCornerShape(bottomStart = 2.dp, bottomEnd = 2.dp)))
    }
}

/**
 * 60fps playhead overlay — collects the raw position flow in THIS tiny
 * composable only, so the playhead glides smoothly during playback
 * without recomposing the tracks, clips or thumbnails above.
 */
@Composable
private fun TimelinePlayheadOverlay(
    playerPositionFlow: kotlinx.coroutines.flow.StateFlow<Long>?,
    fallbackMs: Long,
    durationMs: Long,
    msToDp: Float,
    leadingPadDp: Dp = 0.dp,
    brightLine: Boolean = false,
    centreFixed: Boolean = false,
    isSnapped: Boolean = false,
    // Horizontal scroll offset (px) provider of the canvas. The overlay
    // sits at canvas-root level (not inside the scrolled content), so
    // the offset shifts the playhead to keep it glued to the playhead
    // position. A provider (read inside graphicsLayer, i.e. the
    // layout/draw phase) instead of a plain Float: reading
    // scrollState.value during composition would recompose the whole
    // VideoTimeline on every scroll frame.
    scrollOffsetPx: () -> Float = { 0f },
    modifier: Modifier = Modifier
) {
    // The flow can stall (e.g. its collector was cancelled while a sheet
    // opened) while state keeps advancing — the preview timecode reads
    // state directly, so a stalled flow showed a frozen playhead next to
    // a moving timecode. fallbackMs comes straight from the state-driven
    // playheadMs param (via the snap sync above), so never let the
    // rendered playhead fall BEHIND the authoritative state position.
    val flowMs = if (playerPositionFlow != null) {
        playerPositionFlow.collectAsStateWithLifecycle().value
    } else {
        fallbackMs
    }
    val liveMs = maxOf(flowMs, fallbackMs)
    val posMs = liveMs.coerceIn(0L, durationMs.coerceAtLeast(1L))
    if (centreFixed) {
        // T1b (PH-1): the playhead is a FIXED centre line — paused,
        // playing or scrubbing. The world scrolls beneath it; the line
        // itself never translates and can never leave the screen.
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            TimelinePlayhead(
                playheadX = maxWidth / 2,
                playheadMs = posMs,
                onScrub = {},
                msToDp = msToDp,
                isSnapped = isSnapped,
                brightLine = brightLine,
                modifier = modifier
            )
        }
        return
    }
    // Content-space X (unscrolled); the scroll shift is applied as a
    // layer translation below, so scrolling never recomposes this.
    Box(modifier = Modifier.graphicsLayer { translationX = -scrollOffsetPx() }) {
        TimelinePlayhead(
            // Content-space X: with the T1a pad, t=0 sits leadingPadDp
            // into the content; legacy callers pass 0.
            playheadX = leadingPadDp + (posMs * msToDp).dp,
            playheadMs = posMs,
            onScrub = {},
            msToDp = msToDp,
            isSnapped = isSnapped,
            brightLine = brightLine,
            modifier = modifier
        )
    }
}

/**
 * Dedicated Pinch-to-Zoom gesture detector for the VideoTimeline viewport.
 *
 * Uses [PointerEventPass.Initial] to detect 2-pointer multi-touch pinch gestures before
 * single-finger child gestures (such as clip dragging, trimming, or ruler scrubbing) consume them.
 *
 * Automatically computes centroid X position and pinch zoom ratio, consuming the multi-touch
 * pointers to guarantee smooth scaling and anchoring without triggering unwanted child taps/drags.
 */
private suspend fun androidx.compose.ui.input.pointer.PointerInputScope.detectTimelinePinchZoom(
    onPinchStart: () -> Unit,
    onPinchTransform: (centroidX: Float, previousCentroidX: Float, zoomRatio: Float) -> Unit,
    onPinchEnd: () -> Unit
) {
    awaitEachGesture {
        var isPinching = false
        var previousDistance = 0f
        var previousCentroidX = 0f

        while (true) {
            val event = awaitPointerEvent(pass = PointerEventPass.Initial)
            val activePointers = event.changes.filter { it.pressed }

            if (activePointers.size >= 2) {
                val p1 = activePointers[0].position
                val p2 = activePointers[1].position
                val currentDistance = hypot(p1.x - p2.x, p1.y - p2.y)
                val centroidX = (p1.x + p2.x) / 2f

                if (!isPinching) {
                    if (currentDistance > 15f) {
                        isPinching = true
                        previousDistance = currentDistance
                        previousCentroidX = centroidX
                        onPinchStart()
                        activePointers.forEach { it.consume() }
                    }
                } else {
                    if (previousDistance > 0f) {
                        val zoomRatio = currentDistance / previousDistance
                        onPinchTransform(centroidX, previousCentroidX, zoomRatio)
                    }
                    previousDistance = currentDistance
                    previousCentroidX = centroidX
                    activePointers.forEach { it.consume() }
                }
            } else {
                if (isPinching) {
                    isPinching = false
                    previousDistance = 0f
                    previousCentroidX = 0f
                    onPinchEnd()
                }
            }

            if (activePointers.isEmpty()) {
                if (isPinching) {
                    isPinching = false
                    previousDistance = 0f
                    previousCentroidX = 0f
                    onPinchEnd()
                }
                break
            }
        }
    }
}

/**
 * Floating Zoom HUD badge displaying current scale and frame editing precision level.
 */
@Composable
private fun TimelineZoomHud(
    zoom: Float,
    onResetZoom: () -> Unit,
    modifier: Modifier = Modifier
) {
    val precisionLabel = when {
        zoom >= 6.0f -> "Frame Precision (30fps)"
        zoom >= 3.0f -> "Fine Sub-Second"
        zoom >= 1.5f -> "Detailed View"
        zoom <= 0.8f -> "Overview"
        else -> "Standard View"
    }

    Surface(
        modifier = modifier
            .shadow(elevation = 8.dp, shape = RoundedCornerShape(16.dp))
            .clip(RoundedCornerShape(16.dp)),
        color = Color(0xF00F131D),
        border = BorderStroke(1.dp, EditorPalette.NeonCyan.copy(alpha = 0.5f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(EditorPalette.NeonCyan)
            )

            Text(
                text = "${String.format(java.util.Locale.US, "%.1f", zoom)}x",
                color = Color(0xFF111827),
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace
            )

            Text(
                text = precisionLabel,
                color = Color(0xFF007F76),
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium
            )

            if (abs(zoom - 1.0f) > 0.05f) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color(0xFFE9EDF2))
                        .clickable(onClick = onResetZoom)
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "1.0x",
                        color = Color(0xFF374151),
                        fontSize = 9.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

internal data class TimelineTransitionBadgeLayout(
    val compact: Boolean,
    /** 0 = upper lane, 1 = centered lane, 2 = lower lane. */
    val verticalLane: Int,
)

/** Prevent adjacent transition badges from hiding each other's label or tap target. */
internal fun timelineTransitionBadgeLayouts(
    junctionTimesMs: List<Long>,
    normalBadgeWidthsDp: List<Float>,
    dpPerMs: Float,
    minimumGapDp: Float = 4f,
): List<TimelineTransitionBadgeLayout> {
    require(junctionTimesMs.size == normalBadgeWidthsDp.size) {
        "Each transition junction needs one badge width"
    }
    if (junctionTimesMs.isEmpty()) return emptyList()

    val safeScale = dpPerMs.takeIf { it.isFinite() && it > 0f } ?: 0f
    val centersDp = junctionTimesMs.map { it.toDouble() * safeScale.toDouble() }
    val compact = BooleanArray(junctionTimesMs.size)
    for (left in junctionTimesMs.indices) {
        for (right in left + 1 until junctionTimesMs.size) {
            val distanceDp = kotlin.math.abs(centersDp[right] - centersDp[left]).toFloat()
            val requiredGapDp = (normalBadgeWidthsDp[left] + normalBadgeWidthsDp[right]) / 2f + minimumGapDp
            if (distanceDp < requiredGapDp) {
                compact[left] = true
                compact[right] = true
            }
        }
    }

    val occupiedLanes = List(3) { mutableListOf<Pair<Double, Float>>() }
    return junctionTimesMs.indices.map { index ->
        val badgeIsCompact = compact[index]
        val widthDp = if (badgeIsCompact) 24f else normalBadgeWidthsDp[index]
        val laneCandidates = if (badgeIsCompact) listOf(0, 2, 1) else listOf(1)
        val lane = laneCandidates.firstOrNull { candidate ->
            occupiedLanes[candidate].none { (otherCenterDp, otherWidthDp) ->
                kotlin.math.abs(centersDp[index] - otherCenterDp) <
                    (widthDp + otherWidthDp) / 2f + minimumGapDp
            }
        } ?: 1
        occupiedLanes[lane].add(centersDp[index] to widthDp)
        TimelineTransitionBadgeLayout(compact = badgeIsCompact, verticalLane = lane)
    }
}

/**
 * Interactive Transition Junction Button between adjacent video clips on the timeline.
 */
@Composable
private fun TimelineTransitionJunctionBadge(
    transition: ClipTransition?,
    onClick: () -> Unit,
    enabled: Boolean = true,
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    val hasTransition = transition != null
    val transDef = remember(transition?.type) {
        TransitionLibrary.getById(transition?.type)
    }

    // CapCut-style boundary badge: a small WHITE square at the clip
    // boundary when no transition is set (tap = add transition); a
    // dark pill with the transition icon + label when one is set.
    // Outer 48dp touch target; inner visual badge keeps its compact
    // CapCut size centered on the junction (Kilo PR #550 warning fix).
    Box(
        modifier = modifier
            .size(48.dp)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
      Box(
        modifier = Modifier
            .size(
                width = if (compact) 26.dp else 34.dp,
                height = if (compact) 24.dp else 30.dp
            )
            .graphicsLayer { alpha = if (enabled) 1f else 0.42f }
            .clip(RoundedCornerShape(6.dp))
            .background(
                if (hasTransition) Color(0xFF141822)
                else Color(0xFF1F2430)
            )
            .border(
                width = if (hasTransition) 1.5.dp else 1.dp,
                color = if (hasTransition) Color(0xFF00E5FF) else Color(0xAAFFFFFF),
                shape = RoundedCornerShape(6.dp)
            )
            .padding(horizontal = 2.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center
      ) {
        if (compact) {
            Icon(
                imageVector = if (hasTransition) transDef?.icon ?: Icons.Default.Transform else Icons.Default.Transform,
                contentDescription = if (hasTransition) transDef?.name ?: "Transition" else "Add Transition",
                tint = if (hasTransition) Color(0xFF00E5FF) else Color.White,
                modifier = Modifier.size(15.dp)
            )
        } else if (hasTransition) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = transDef?.icon ?: Icons.Default.Transform,
                    contentDescription = transDef?.name ?: "Transition",
                    tint = Color(0xFF00E5FF),
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = transDef?.badgeText?.take(4) ?: "TRN",
                    color = Color.White,
                    fontSize = 7.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }
        } else {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    "+",
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
      }
    }
}

/**
 * One row of the timeline overflow menu with an on/off state.
 *
 * The label carries the state ("On"/"Off") instead of a separate switch so the
 * row stays a 12.sp single-line target inside the narrow menu.
 */
@Composable
private fun TimelineToggleRow(
    label: String,
    enabled: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .testTag(testTag)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, color = Color(0xFFE4EDF7), fontSize = 12.sp, modifier = Modifier.weight(1f))
        Text(
            if (enabled) "On" else "Off",
            color = if (enabled) EditorPalette.NeonCyan else Color(0xFF7C8AA0),
            fontSize = 11.sp
        )
    }
}
