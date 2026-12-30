package com.apexstudio.app.ui.screens.editor

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apexstudio.app.data.media.TimelineThumbnailCache
import com.apexstudio.app.data.filter.GpuFilterConfig
import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.presentation.state.TIMELINE_MAX_ZOOM
import com.apexstudio.app.presentation.state.TIMELINE_MIN_ZOOM
import com.apexstudio.app.ui.theme.EditorPalette
import com.apexstudio.app.ui.components.PremiumGroupedButton
import com.apexstudio.editor.thumbnail.TimelineThumbnailBackfill
import com.apexstudio.editor.thumbnail.TimelineThumbnailSourceKey
import com.apexstudio.editor.thumbnail.TimelineThumbnailRequestPass
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.sample
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

// === 4. CAPCUT-STYLE TIMELINE TRACK AREA ===

/**
 * Filmstrip frame interval: ONE frame per [FILMSTRIP_CELL_DP] of clip
 * width. The ms interval follows zoom (narrow at high zoom, wide at
 * overview zoom), so a 10-minute clip never decodes more frames than
 * the screen can show.
 *
 * Frames are generated LAZILY for the visible window (+1 viewport of
 * buffer), CANCELLED when the window moves away (collectLatest), and
 * cached in memory (LruCache) + on disk (TimelineThumbnailCache, key
 * uri + time + size). Cells render a placeholder until their frame
 * arrives. The old pipeline decoded EVERY second of EVERY clip up
 * front (up to 180 decoder calls per clip) — a 3-minute clip took tens
 * of seconds to fill, so only its first seconds ever showed real
 * frames. Clip block width is ALWAYS duration x pxPerSecond and never
 * derives from how many thumbnails exist.
 */
private const val FILMSTRIP_CELL_DP = 64f

/**
 * State-map cap for the in-memory filmstrip: ~512 frames (≈1.8 MB of
 * 176×132 ARGB bitmaps) is an hour-plus of thumbnails at the default
 * zoom. Beyond this the extraction loop drops the entries farthest
 * from the visible window. Longer content is always recovered from
 * TimelineThumbnailCache (~80 MB LRU + 128 MB disk) on scroll
 */
private const val MAX_STRIP_FRAMES = 512

@Composable
fun TimelineTrackArea(
    state: com.apexstudio.app.presentation.state.EditorState,
    onScrub: (Long) -> Unit,
    onScrubActiveChange: (Boolean) -> Unit = {},
    onSelectClip: (String?) -> Unit,
    // Tapping empty timeline space clears the selection (hides the clip
    // action bar). Wired to VideoTimeline's background tap.
    onDeselect: () -> Unit,
    onAddMedia: (ClipType) -> Unit,
    onSplitClip: (clipId: String, atMs: Long) -> Unit,
    onDuplicateClip: (clipId: String) -> Unit,
    onDeleteClip: (clipId: String) -> Unit,
    onDeleteClips: (Set<String>) -> Unit,
    onDuplicateSelectedClips: () -> Unit = {},
    onGroupSelectedClips: () -> Unit = {},
    onNestSelectedClips: () -> Unit = {},
    onApplySpeedToSelectedClips: (Float) -> Unit = {},
    onApplyFilterToSelectedClips: (GpuFilterConfig) -> Unit = {},
    onApplyLutToSelectedClips: (String, Float) -> Unit = { _, _ -> },
    onToggleMultiSelect: () -> Unit,
    onToggleSelectedClip: (String) -> Unit,
    onClearMultiSelection: () -> Unit,
    onReorderClips: (orderedIds: List<String>) -> Unit,
    onSetClipOffset: (clipId: String, offsetMs: Long) -> Unit,
    onTrimClip: (clipId: String, startMs: Long, endMs: Long) -> Unit,
    onToggleKeyframeAtPlayhead: (clipId: String) -> Unit,
    onMoveKeyframe: (clipId: String, keyframeId: String, newTimeMs: Long) -> Unit,
    onSelectKeyframe: (clipId: String, timeMs: Long) -> Unit = { _, _ -> },
    onToggleTextKeyframeAtPlayhead: (clipId: String, overlayId: String) -> Unit,
    onMoveTextKeyframe: (clipId: String, overlayId: String, keyframeId: String, newTimeMs: Long) -> Unit,
    onToggleStickerKeyframeAtPlayhead: (stickerId: String) -> Unit,
    onMoveStickerKeyframe: (stickerId: String, keyframeId: String, newTimeMs: Long) -> Unit,
    onToggleClipStickerKeyframeAtPlayhead: ((ownerClipId: String, stickerId: String) -> Unit)? = null,
    onMoveClipStickerKeyframe: ((ownerClipId: String, stickerId: String, keyframeId: String, projectTimeMs: Long) -> Unit)? = null,
    onToggleTextMaskKeyframeAtPlayhead: (clipId: String, overlayId: String) -> Unit,
    onMoveTextMaskKeyframe: (clipId: String, overlayId: String, keyframeId: String, newTimeMs: Long) -> Unit,
    onSetZoom: (Float) -> Unit,
    onOpenSpeed: () -> Unit,
    onOpenTrim: () -> Unit,
    onOpenFx: () -> Unit,
    onOpenFilter: () -> Unit,
    onOpenAdjust: () -> Unit,
    onSelectTextOverlay: (clipId: String, overlayId: String) -> Unit,
    onSelectSticker: (String?) -> Unit,
    onOpenClipTransition: (fromClipId: String, toClipId: String) -> Unit,
    onSelectAudioTrack: (String) -> Unit,
    onMoveAudioTrack: (trackId: String, startTimeMs: Long) -> Unit = { _, _ -> },
    onTrimAudioTrack: (trackId: String, trimStartMs: Long, trimEndMs: Long, startTimeMs: Long) -> Unit = { _, _, _, _ -> },
    playerPositionFlow: kotlinx.coroutines.flow.StateFlow<Long>? = null,
    modifier: Modifier = Modifier,
    onAddAdjustmentLayer: () -> Unit = {},
    onSelectAdjustmentLayer: (String) -> Unit = {},
    onMoveAdjustmentLayer: (String, Long) -> Unit = { _, _ -> },
    onTrimAdjustmentLayer: (String, Long, Long) -> Unit = { _, _, _ -> },
    onSelectDashMagnifier: (clipId: String, effectIndex: Int) -> Unit = { _, _ -> },
    onMoveDashMagnifier: (clipId: String, effectIndex: Int, deltaSourceMs: Long) -> Unit =
        { _, _, _ -> },
    onTrimDashMagnifier: (clipId: String, effectIndex: Int, startMs: Long, endMs: Long) -> Unit =
        { _, _, _, _ -> },
    onSetTextOverlayRange: ((clipId: String, overlayId: String, startMs: Long, endMs: Long) -> Unit)? = null,
    onReorderTextOverlay: (clipId: String, overlayId: String, direction: Int) -> Unit = { _, _, _ -> },
    onDragSelectTextOverlay: (clipId: String, overlayId: String) -> Unit = { _, _ -> },
    onSetStickerRange: ((stickerId: String, startMs: Long, endMs: Long) -> Unit)? = null,
    onSetClipStickerRange: ((ownerClipId: String, stickerId: String, projectStartMs: Long, projectEndMs: Long) -> Unit)? = null,
    onToggleMagneticSnapping: () -> Unit = {},
    onToggleSnapToBeat: () -> Unit = {},
    onAutoCutSelected: () -> Unit = {},
    onMarkerTap: (String) -> Unit = {},
    onRulerLongPress: (Long) -> Unit = {},
    onOpenMarkerList: () -> Unit = {},
    compactTimeline: Boolean = false,
    showLayerControls: Boolean = false,
    focused: Boolean = false,
    onToggleFocus: () -> Unit = {},
    onToggleRippleEditing: () -> Unit = {},
    // Reference layout: add-row / left-control wiring.
    onAddText: () -> Unit = {},
    onToggleMuteClip: () -> Unit = {},
    onOpenCover: () -> Unit = {},
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val clips = state.project?.clips ?: emptyList()

    // Timeline scroll state, hoisted HERE (not inside VideoTimeline) so
    // opening/closing any bottom sheet can never reset the scroll to
    // 00:00 and strand the playhead off-screen.
    val timelineScrollState = rememberScrollState()
    val timelineVScrollState = rememberScrollState()

    // Filmstrip clips: main video + photo (IMAGE) clips share the V1
    // filmstrip lane, and overlay (OVERLAY) clips get frames too — the
    // overlay rows previously showed no frames because only VIDEO/IMAGE
    // clips were extracted here. Photo clips previously rendered nowhere,
    // leaving the V1 track empty even with a project loaded.
    val filmstripClips = remember(clips) {
        clips.filter {
            it.type == ClipType.VIDEO || it.type == ClipType.IMAGE || it.type == ClipType.OVERLAY
        }
    }

    // ms-per-dp at the current zoom — mirrors VideoTimeline's 54dp/s
    // base scale so extraction windows, cell positions and the ruler agree.
    val msToDp = remember(state.timelineZoom) {
        (54.dp * state.timelineZoom.coerceIn(TIMELINE_MIN_ZOOM, TIMELINE_MAX_ZOOM)).value / 1000f
    }
    // One frame per 64dp of clip width; the ms interval follows zoom.
    val frameIntervalMs = remember(msToDp) {
        (FILMSTRIP_CELL_DP / msToDp).toLong().coerceIn(100L, 5000L)
    }
    // Cell pixel size for extraction (V1 row is 56dp tall; overlay rows
    // reuse the same width at a shorter height — the cache keys on
    // size, so the two don't collide).
    val cellWidthPx = remember(density) {
        (FILMSTRIP_CELL_DP * density.density).roundToInt().coerceAtLeast(32)
    }
    // Decode at the tallest filmstrip lane so V1 thumbnails fill their
    // 76dp row at native pixel density instead of being upscaled from a
    // 48dp tile (the main cause of soft/blurry timeline thumbnails).
    val cellHeightPx = remember(density) {
        (com.apexstudio.app.ui.components.MAIN_VIDEO_LANE_HEIGHT_DP * density.density)
            .roundToInt().coerceAtLeast(24)
    }

    // Visible-window filmstrip frames: (source identity, clip-relative output ms) -> bitmap. Only the visible window (+1 viewport buffer) is ever
    // held: entries outside it are pruned on every window move, so
    // scrolling a 10-minute clip can't accumulate hundreds of bitmaps.
    // The LruCache + disk cache (TimelineThumbnailCache) own
    // longer-term retention, and frames are re-fetched from them.
    val filmstripFrames = remember { mutableStateMapOf<Pair<TimelineThumbnailSourceKey, Long>, Bitmap>() }
    // In-flight extraction keys: touched from up to 4 IO threads at
    // once (launch children remove in finally), so a plain HashSet
    // would corrupt — synchronized set. `add`'s return value is the
    // atomic check-and-claim.
    val inFlightKeys = remember { java.util.Collections.synchronizedSet(mutableSetOf<Pair<TimelineThumbnailSourceKey, Long>>()) }
    val thumbDispatcher = remember { Dispatchers.IO.limitedParallelism(4) }

    // Content start (timeline ms) per clip: V1 clips (track 0) tile
    // cumulatively from 0; every other clip sits at timelineOffsetMs
    // (same layout rule the lanes use).
    val contentStarts = remember(filmstripClips) {
        val starts = mutableMapOf<TimelineThumbnailSourceKey, Long>()
        var acc = 0L
        filmstripClips.forEach { clip ->
            val source = TimelineThumbnailSourceKey.from(clip)
            if (clip.trackIndex == 0 &&
                (clip.type == ClipType.VIDEO || clip.type == ClipType.IMAGE)
            ) {
                starts[source] = acc
                acc += clip.effectiveDurationMs().coerceAtLeast(0L)
            } else {
                starts[source] = clip.timelineOffsetMs
            }
        }
        starts
    }

    val extractionSources = filmstripClips.map { TimelineThumbnailSourceKey.from(it) }
    val latestContentStarts by rememberUpdatedState(contentStarts)
    // URI replacement and speed edits also change the source frame behind
    // a clip-relative key. Canvas movement/opacity do not, and must not
    // cancel in-flight decodes after their backfill cursor has advanced.
    val clipSources = remember { mutableSetOf<TimelineThumbnailSourceKey>() }
    // Persistent full-clip backfill cursor, source identity -> next output ms to scan.
    val backfillCursor = remember { HashMap<TimelineThumbnailSourceKey, Long>() }
    var previousFrameIntervalMs by remember { mutableStateOf(frameIntervalMs) }
    var keyframeSubLanesOpen by remember { mutableStateOf(false) }
    // FULL-LENGTH FILMSTRIP EXTRACTION LOOP. Every pass recomputes the
    // visible window, launches the keys the window needs FIRST, then the
    // rest of each clip (leading/trailing remainder) so the whole video
    // converges to one thumbnail per interval. Jobs run on the IO
    // dispatcher and are never awaited by this coroutine, so a long clip
    // fills in the background while the UI stays responsive.
    LaunchedEffect(extractionSources, frameIntervalMs) {
        if (previousFrameIntervalMs != frameIntervalMs) {
            backfillCursor.clear()
            previousFrameIntervalMs = frameIntervalMs
        }
        val activeSources = filmstripClips.map { TimelineThumbnailSourceKey.from(it) }.toSet()
        (clipSources - activeSources).forEach { source ->
            filmstripFrames.keys.filter { it.first == source }
                .forEach { filmstripFrames.remove(it) }
            backfillCursor.remove(source)
        }
        clipSources.clear()
        clipSources.addAll(activeSources)
        // FULL-LENGTH FILMSTRIP: visible window first, then the REST of
        // every clip. The old implementation wrapped extraction in
        // `snapshotFlow{...}.sample(150).collectLatest { ... }` — every
        // scroll tick CANCELLED the whole in-flight batch, so a batch for
        // a deep window was always restarted before it could finish and
        // long clips stayed stuck on their first seconds (~8s of frames).
        // This loop is never cancelled by scrolling (only by a key
        // change: new/edited clip = new list = restart), re-prioritises
        // the on-screen window every pass, and back-fills the remainder
        // of each clip in the background on the IO dispatcher.
        while (true) {
            val scrollPx = timelineScrollState.value
            val viewportPx = timelineScrollState.viewportSize
            val viewport = if (viewportPx > 0) viewportPx
                else (360 * density.density).roundToInt()
            val winStartPx = (scrollPx - viewport).coerceAtLeast(0)
            val winEndPx = scrollPx + viewport + viewport
            val msToPx = msToDp * density.density
            val requests = TimelineThumbnailRequestPass(inFlightKeys)

            // Keep decoder pressure bounded and reserve capacity for frames
            // the user can currently see. The former 24-job pass also launched
            // full-clip backfill on open, competing with preview startup and
            // delaying useful thumbnails on projects with many layers.
            fun requestKey(
                clip: com.apexstudio.app.domain.model.MediaClip,
                keyMs: Long,
                visible: Boolean = false,
            ) {
                val source = TimelineThumbnailSourceKey.from(clip)
                val key = source to keyMs
                if (!requests.claim(key, cached = filmstripFrames.containsKey(key), visible = visible)) return
                // Immutable captures only: `keyMs` is a moving counter in the
                // caller's loop and `clip` would be re-read on the next pass,
                // so both must be frozen for the job.
                val targetClip = clip
                val frameAtMs = keyMs
                launch(thumbDispatcher) {
                    try {
                        val bmp = TimelineThumbnailCache.frameFor(
                            context, targetClip, frameAtMs,
                            cellWidthPx, cellHeightPx
                        )
                        ensureActive()
                        // Snapshot state map writes must stay on Main:
                        // up to 4 IO threads putting concurrently (while
                        // composition reads/removes) crashed with
                        // IllegalStateException "Reading a state that
                        // was created after the snapshot was taken"
                        // (Prince, 15 Dec 2026). Decode on IO, publish
                        // on Main only.
                        if (bmp != null) {
                            withContext(Dispatchers.Main) {
                                ensureActive()
                                filmstripFrames[key] = bmp
                            }
                        }
                    } finally {
                        inFlightKeys.remove(key)
                    }
                }
            }
            for (clip in filmstripClips) {
                val source = TimelineThumbnailSourceKey.from(clip)
                val startMs = latestContentStarts[source] ?: continue
                val clipDur = clip.effectiveDurationMs().coerceAtLeast(0L)
                val clipStartPx = startMs * msToPx
                val visStartMs = ((winStartPx - clipStartPx) / msToPx)
                    .toLong().coerceAtLeast(0L)
                val visEndMs = ((winEndPx - clipStartPx) / msToPx).toLong()
                val onScreen = !(visEndMs < 0L || visStartMs > clipDur)
                // PRIORITY 1 — the visible window: bounded (a couple of
                // viewports), so the on-screen strip always fills first.
                val winFrom = ((visStartMs / frameIntervalMs) * frameIntervalMs)
                    .coerceIn(0L, clipDur)
                val winTo = visEndMs.coerceIn(0L, clipDur)
                if (onScreen && winFrom <= winTo) {
                    var windowKey = winFrom
                    while (windowKey <= winTo) {
                        requestKey(clip, windowKey, visible = true)
                        windowKey += frameIntervalMs
                    }
                }
                // PRIORITY 2 — one background frame only when no visible
                // frame is missing and no decode is already occupying the
                // bounded worker budget. Cursor advances only for planned work.
                val cursor = backfillCursor[source] ?: 0L
                val backfillKeys = TimelineThumbnailBackfill.batch(
                    cursorMs = cursor,
                    durationMs = clipDur,
                    intervalMs = frameIntervalMs,
                    maxKeys = if (!requests.visibleWorkDispatched && requests.launched == 0 && inFlightKeys.size < 4) 1 else 0,
                    visibleWorkPending = requests.visibleWorkDispatched,
                )
                backfillKeys.forEach { requestKey(clip, it) }
                // A cursor past clipDur means "done"; an empty batch due to a
                // full pass budget keeps the cursor unchanged for next pass.
                val nextCursor = backfillKeys.lastOrNull()
                    ?.plus(frameIntervalMs)
                    ?: cursor
                backfillCursor[source] =
                    if (nextCursor > clipDur) clipDur + frameIntervalMs else nextCursor
            }
            // Bounded memory: only prune when the strip grows past the
            // cap, and then only the entries FARTHEST from the window —
            // scrolling away no longer instantly destroys the frames the
            // user just generated, but a long project still cannot pin
            // hundreds of bitmaps forever.
            if (filmstripFrames.size > MAX_STRIP_FRAMES) {
                val winMid = (winStartPx + winEndPx) / 2.0
                val overflow = filmstripFrames.size - MAX_STRIP_FRAMES
                filmstripFrames.keys
                    .mapNotNull { k ->
                        val s = latestContentStarts[k.first] ?: return@mapNotNull null
                        val px = (s + k.second) * msToPx
                        k to kotlin.math.abs(px - winMid)
                    }
                    .filter { (_, dist) -> dist > viewport * 2.0 }
                    .sortedByDescending { (_, dist) -> dist }
                    .take(overflow)
                    .forEach { (k, _) -> filmstripFrames.remove(k) }
            }
            // Revisit visible demand quickly; deliberate background pacing
            // prevents full-project backfill from monopolizing decoder/I/O.
            delay(requests.pollDelayMs)
        }
    }
    // Drop frames for clips that no longer exist.
    LaunchedEffect(extractionSources) {
        val alive = extractionSources.toSet()
        filmstripFrames.keys.filter { it.first !in alive }
            .forEach { filmstripFrames.remove(it) }
    }

    // Reference layout: no chip bar above the timeline. Snap/Ripple/
    // Markers/Adjustment/Focus live in a floating options menu over
    // the timeline's top-right corner; the 44dp bar height goes to
    // the preview (see EditorLayoutMetrics.TimelineHostExtraHeight).
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(EditorPalette.BgDeep)
    ) {
        // Dedicated header row above the ruler so Snap / Keyframes / Zoom
        // never overlap the 00:00 / 00:02 time labels.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(EditorPalette.Timeline.header)
                .padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            TimelineChromeBar(
                zoomPercent = (state.timelineZoom * 100).roundToInt(),
                magneticSnapOn = state.magneticSnapping,
                onToggleSnap = onToggleMagneticSnapping,
                keyframeSubLanesOpen = keyframeSubLanesOpen,
                onToggleKeyframeSubLanes = { keyframeSubLanesOpen = !keyframeSubLanesOpen },
                onZoomIn = { onSetZoom((state.timelineZoom * 1.25f).coerceAtMost(TIMELINE_MAX_ZOOM)) },
                onZoomOut = { onSetZoom((state.timelineZoom / 1.25f).coerceAtLeast(TIMELINE_MIN_ZOOM)) },
                onZoomReset = { onSetZoom(1.0f) },
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(4.dp))
            if (showLayerControls) {
                TimelineOptionsMenuButton(
                    state = state,
                    focused = focused,
                    onToggleFocus = onToggleFocus,
                    onToggleSnapping = onToggleMagneticSnapping,
                    onToggleRippleEditing = onToggleRippleEditing,
                    onOpenMarkerList = onOpenMarkerList,
                    onAddAdjustmentLayer = onAddAdjustmentLayer
                )
            }
        }
        // Multi-Layer Video Timeline Component: Horizontal Scrolling, Multi-Layer Tracks (Video, Audio, Overlay), Drag-and-Drop Reordering
        com.apexstudio.app.ui.components.VideoTimeline(
            state = state,
            compactTimeline = compactTimeline,
            keyframeSubLanesOpen = keyframeSubLanesOpen,
            onToggleKeyframeSubLanes = { keyframeSubLanesOpen = !keyframeSubLanesOpen },
            onMarkerTap = onMarkerTap,
            onRulerLongPress = onRulerLongPress,
            onScrub = onScrub,
            onScrubActiveChange = onScrubActiveChange,
            onSelectClip = onSelectClip,
            onDeselect = onDeselect,
            onReorderClips = onReorderClips,
            onAddMedia = { type: ClipType -> onAddMedia(type) },
            onAddText = onAddText,
            onToggleMuteClip = onToggleMuteClip,
            onOpenCover = onOpenCover,
            onSplitClip = onSplitClip,
            onOpenSpeed = onOpenSpeed,
            onOpenTrim = onOpenTrim,
            onDuplicateClip = onDuplicateClip,
            onDeleteClip = onDeleteClip,
            onZoomChange = { newZoom: Float ->
                onSetZoom(newZoom)
            },
            onOpenTransition = { fromId: String, toId: String ->
                onOpenClipTransition(fromId, toId)
            },
            filmstripFrames = filmstripFrames,
            frameIntervalMs = frameIntervalMs,
            onTrimClip = onTrimClip,
            onMoveClipOffset = onSetClipOffset,
            onDeleteClips = onDeleteClips,
            onDuplicateSelectedClips = onDuplicateSelectedClips,
            onGroupSelectedClips = onGroupSelectedClips,
            onNestSelectedClips = onNestSelectedClips,
            onAutoCutSelected = onAutoCutSelected,
            onApplySpeedToSelectedClips = onApplySpeedToSelectedClips,
            onApplyFilterToSelectedClips = onApplyFilterToSelectedClips,
            onApplyLutToSelectedClips = onApplyLutToSelectedClips,
            onToggleMultiSelect = onToggleMultiSelect,
            onToggleSelectedClip = onToggleSelectedClip,
            onClearMultiSelection = onClearMultiSelection,
            onToggleKeyframeAtPlayhead = onToggleKeyframeAtPlayhead,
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
            onToggleMagneticSnapping = onToggleMagneticSnapping,
            onToggleSnapToBeat = onToggleSnapToBeat,
            onSelectAudioTrack = onSelectAudioTrack,
            onMoveAudioTrack = onMoveAudioTrack,
            onTrimAudioTrack = onTrimAudioTrack,
            onSelectTextOverlay = onSelectTextOverlay,
            onSelectSticker = onSelectSticker,
            onOpenFilter = onOpenFilter,
            onOpenFxPanel = onOpenFx,
            onOpenAdjust = onOpenAdjust,
            onSelectAdjustmentLayer = onSelectAdjustmentLayer,
            onMoveAdjustmentLayer = onMoveAdjustmentLayer,
            onTrimAdjustmentLayer = onTrimAdjustmentLayer,
            onSelectDashMagnifier = onSelectDashMagnifier,
            onMoveDashMagnifier = onMoveDashMagnifier,
            onTrimDashMagnifier = onTrimDashMagnifier,
            playerPositionFlow = playerPositionFlow,
            scrollState = timelineScrollState,
            vScrollState = timelineVScrollState,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("timeline-video-canvas")
        )
        // Timeline header controls moved above VideoTimeline so the ruler stays clear.
    }
}

/**
 * Bottom timeline action row: TIMELINE-ONLY tools. Everything that
 * also exists in the bottom bars was removed from here (duplicates):
 * - Overlay / Effects / Adjust -> main bottom bar (ContextualBottomToolbar)
 * - Transition -> main bottom bar (nearest V1 junction to playhead)
 * - Split -> clip bar (VIDEO clips)
 * - Curves (Keyframe Studio) -> clip bar "Animation" (keyframes belong
 *   to a selected clip; the no-selection shortcut was not a distinct
 *   function, so nothing is lost)
 * - Move <-/-> -> same operation as drag-reorder on the timeline
 *   (reorderClips), which remains
 * - Undo/redo were NEVER added here: they live in the transport row
 *   above the timeline (PlaybackControlBar); duplicating them here
 *   would create the duplicate this cleanup removes.
 *
 * Kept: keyframe nav (prev / +/-KF / next) + timeline zoom — these
 * exist nowhere else. Controls are balanced into two groups so they remain
 * fully visible on narrow screens.
 */
@Composable
fun BottomTimelineActionRow(
    hasKeyframeAtPlayhead: Boolean,
    timelineZoom: Float,
    onToggleKeyframe: () -> Unit,
    onPrevKeyframe: () -> Unit,
    onNextKeyframe: () -> Unit,
    onZoomIn: () -> Unit,
    onZoomOut: () -> Unit,
    modifier: Modifier = Modifier,
    canEditKeyframe: Boolean = true
) {
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(EditorLayoutMetrics.TimelineActionHeight)
            .clip(RoundedCornerShape(12.dp))
            .background(EditorPalette.BgSurface)
    ) {
        val viewportWidth = maxWidth
        Row(
            modifier = Modifier
                .fillMaxSize()
                .horizontalScroll(rememberScrollState())
                .widthIn(min = viewportWidth)
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            // Keyframe navigation stays grouped on the left.
            Row(verticalAlignment = Alignment.CenterVertically) {
                TimelinePrecisionButton(
                    icon = Icons.Default.FastRewind,
                    description = "Previous keyframe",
                    enabled = canEditKeyframe,
                    onClick = onPrevKeyframe
                )
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (!canEditKeyframe) EditorPalette.BgElevated else if (hasKeyframeAtPlayhead) EditorPalette.NeonCyan.copy(alpha = 0.18f) else EditorPalette.BgElevated)
                        .border(1.dp, if (hasKeyframeAtPlayhead && canEditKeyframe) EditorPalette.NeonCyan else EditorPalette.BorderGlass, RoundedCornerShape(10.dp))
                        .clickable(enabled = canEditKeyframe, onClick = onToggleKeyframe, role = Role.Button)
                        .testTag("timeline-keyframe-toggle-button")
                        .semantics { contentDescription = if (!canEditKeyframe) "Keyframe editing unavailable" else if (hasKeyframeAtPlayhead) "Remove keyframe at playhead" else "Add keyframe at playhead" },
                    contentAlignment = Alignment.Center
                ) {
                    // CapCut-style diamond: filled with a minus when a keyframe exists at the playhead,
                    // outlined with a plus when tapping will add one.
                    val diamondColor = if (!canEditKeyframe) EditorPalette.TextMuted else EditorPalette.NeonCyan
                    Canvas(Modifier.size(20.dp)) {
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        val r = size.width * 0.40f
                        val diamond = Path().apply {
                            moveTo(cx, cy - r)
                            lineTo(cx + r, cy)
                            lineTo(cx, cy + r)
                            lineTo(cx - r, cy)
                            close()
                        }
                        val arm = r * 0.38f
                        if (hasKeyframeAtPlayhead && canEditKeyframe) {
                            drawPath(diamond, diamondColor)
                            drawLine(Color.Black.copy(alpha = 0.85f), Offset(cx - arm, cy), Offset(cx + arm, cy), 2f, cap = StrokeCap.Round)
                        } else {
                            drawPath(diamond, color = diamondColor, style = Stroke(width = 1.8f, join = StrokeJoin.Round))
                            drawLine(diamondColor, Offset(cx - arm, cy), Offset(cx + arm, cy), 1.6f, cap = StrokeCap.Round)
                            if (canEditKeyframe) drawLine(diamondColor, Offset(cx, cy - arm), Offset(cx, cy + r), 1.6f, cap = StrokeCap.Round)
                        }
                    }
                }
                TimelinePrecisionButton(
                    icon = Icons.Default.FastForward,
                    description = "Next keyframe",
                    enabled = canEditKeyframe,
                    onClick = onNextKeyframe
                )
            }
            // Zoom controls and current zoom remain grouped on the right.
            Row(verticalAlignment = Alignment.CenterVertically) {
                TimelinePrecisionButton(
                    icon = Icons.Default.ZoomOut,
                    description = "Zoom timeline out",
                    onClick = onZoomOut
                )
                Text(
                    text = String.format(
                        java.util.Locale.US,
                        if (timelineZoom < 0.1f) "%.2fx" else "%.1fx",
                        timelineZoom
                    ),
                    color = EditorPalette.TextPrimary,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.widthIn(min = 34.dp).padding(horizontal = 2.dp)
                )
                TimelinePrecisionButton(
                    icon = Icons.Default.ZoomIn,
                    description = "Zoom timeline in",
                    onClick = onZoomIn
                )
            }
        }
    }
}

@Composable
private fun TimelinePrecisionButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    enabled: Boolean = true,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    PremiumGroupedButton(
        icon = icon,
        label = "",
        onClick = onClick,
        enabled = enabled,
        height = 40.dp,
        modifier = modifier,
        contentDescription = if (enabled) description else "Keyframe editing unavailable"
    )
}


